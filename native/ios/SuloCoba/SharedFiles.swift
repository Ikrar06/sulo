import Foundation
import Network

/// The app's side of `Handover`. What comes in is treated as a stranger's: any app can call Sulo's address, so names and sizes have
/// their limits, files are kept under a number, and nothing goes on before the student has seen them and tapped Kirim.
enum SharedFiles {
    /// Here until the next share or the next start. The phone makes no backup of it.
    private static let folder = FileManager.default.temporaryDirectory.appending(path: "bagikan", directoryHint: .isDirectory)
    /// Longer than this without a single byte, and the extension is gone.
    private static let patience: TimeInterval = 10

    /// Where the file with this number lies.
    static func path(_ number: Int) -> String { folder.appending(path: "\(number)").path }

    static func empty() { try? FileManager.default.removeItem(at: folder) }

    /// All of them or none: a file that got lost on the way must never go unnoticed.
    static func take(port: UInt16, key: String) async throws -> [SharedItem] {
        guard let port = NWEndpoint.Port(rawValue: port) else { throw HandoverError.cutOff }
        let door = NWConnection(host: "127.0.0.1", port: port, using: .tcp)
        // On the phone itself waiting means that nobody is there.
        door.stateUpdateHandler = { if case .waiting = $0 { door.cancel() } }
        door.start(queue: DispatchQueue(label: "sulo.share.take"))
        let watch = Watch(patience) { door.cancel() }
        defer {
            watch.stop()
            door.cancel()
        }
        return try await withTaskCancellationHandler { try await take(from: door, key, watch) } onCancel: { door.cancel() }
    }

    private static func take(from door: NWConnection, _ key: String, _ watch: Watch) async throws -> [SharedItem] {
        try await door.give(Data(key.utf8))
        let length = try await door.take(exactly: 4).reduce(0) { $0 << 8 | Int($1) }
        guard length <= Handover.mostHead else { throw HandoverError.tooMuch }
        let items = try JSONDecoder().decode([SharedItem].self, from: await door.take(exactly: length))
        guard items.count <= Handover.mostFiles, items.allSatisfy(\.holds) else { throw HandoverError.tooMuch }
        empty()
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true, attributes: [.protectionKey: FileProtectionType.complete])
        for (i, item) in items.enumerated() where item.follows > 0 {
            let place = folder.appending(path: "\(i)")
            guard FileManager.default.createFile(atPath: place.path(), contents: nil, attributes: [.protectionKey: FileProtectionType.complete]) else { throw HandoverError.cutOff }
            let writer = try FileHandle(forWritingTo: place)
            defer { try? writer.close() }
            var left = item.follows
            while left > 0 {
                let part = try await door.take(upTo: min(left, Handover.part))
                try writer.write(contentsOf: part)
                left -= part.count
                watch.heard()
            }
        }
        try await door.give(Data([1]))
        return items
    }
}

private extension SharedItem {
    /// Whether it can be true at all.
    var holds: Bool { !name.isEmpty && name.utf8.count <= 1_024 && (bytes ?? 0) >= 0 && (follows == 0 || follows == bytes) && follows <= Handover.mostBytes }
}

/// Gives up after a silence.
private final class Watch: @unchecked Sendable {
    private let lock = NSLock()
    private let patience: TimeInterval
    private let giveUp: @Sendable () -> Void
    private var last = Date()
    private var over = false

    init(_ patience: TimeInterval, giveUp: @escaping @Sendable () -> Void) {
        self.patience = patience
        self.giveUp = giveUp
        look()
    }

    func heard() { lock.withLock { last = Date() } }
    func stop() { lock.withLock { over = true } }

    private func look() {
        DispatchQueue.global().asyncAfter(deadline: .now() + 1) { [self] in
            let (done, silent) = lock.withLock { (over, Date().timeIntervalSince(last) > patience) }
            if done { return }
            if silent { giveUp() } else { look() }
        }
    }
}
