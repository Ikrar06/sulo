import Foundation
import Network

/// The extension's side: open to one visitor who knows the key, once, and only from this phone.
final class ShareDoor: @unchecked Sendable {
    let key = (0..<Handover.keyLength / 2).map { _ in String(format: "%02x", UInt8.random(in: .min ... .max)) }.joined()
    private let files: [(item: SharedItem, place: URL?)]
    private let onVisit: @Sendable () -> Void
    private let onDone: @Sendable (Bool) -> Void
    private let queue = DispatchQueue(label: "sulo.share.door")
    private var listener: NWListener?

    /// `onVisit`: the app has come for them. `onDone`: it has them all, or it went away before that.
    init(_ files: [(item: SharedItem, place: URL?)], onVisit: @escaping @Sendable () -> Void, onDone: @escaping @Sendable (Bool) -> Void) {
        self.files = files
        self.onVisit = onVisit
        self.onDone = onDone
    }

    /// The door's number, or nil when the phone gives none.
    func open() async -> UInt16? {
        let how = NWParameters.tcp
        how.requiredLocalEndpoint = .hostPort(host: "127.0.0.1", port: .any)
        guard let listener = try? NWListener(using: how) else { return nil }
        self.listener = listener
        listener.newConnectionHandler = { [weak self] visitor in
            guard let self else { return visitor.cancel() }
            visitor.start(queue: self.queue)
            Task { await self.serve(visitor) }
        }
        return await withCheckedContinuation { answer in
            // Only touched on the queue.
            nonisolated(unsafe) var told = false
            listener.stateUpdateHandler = { state in
                let port: UInt16?
                switch state {
                case .ready: port = listener.port?.rawValue
                case .failed, .cancelled: port = nil
                default: return
                }
                guard !told else { return }
                told = true
                answer.resume(returning: port)
            }
            listener.start(queue: queue)
        }
    }

    func close() { listener?.cancel() }

    private func serve(_ visitor: NWConnection) async {
        defer { visitor.cancel() }
        guard let shown = try? await visitor.take(exactly: Handover.keyLength), shown == Data(key.utf8) else { return }
        close()
        onVisit()
        do {
            let head = try JSONEncoder().encode(files.map(\.item))
            try await visitor.give(withUnsafeBytes(of: UInt32(head.count).bigEndian) { Data($0) } + head)
            for file in files where file.item.follows > 0 {
                guard let place = file.place else { continue }
                let reader = try FileHandle(forReadingFrom: place)
                defer { try? reader.close() }
                while let part = try reader.read(upToCount: Handover.part), !part.isEmpty { try await visitor.give(part) }
            }
            // One byte back: everything has been kept.
            _ = try await visitor.take(exactly: 1)
            onDone(true)
        } catch {
            onDone(false)
        }
    }
}
