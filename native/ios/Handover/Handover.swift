import Foundation
import Network

/// How files get from the share extension to the app. The two may not read each other's folders: that takes an App Group, which
/// is gone after Sideloadly signs the app. So the extension opens a door on 127.0.0.1, which only this phone can reach, tells the app its
/// number and a key made for this one time, and hands the files over there. Nothing leaves the phone.
enum Handover {
    static let scheme = "sulocoba"
    static let host = "bagikan"
    static let mostFiles = 20
    /// No task takes more than this through Sulo, so a larger file comes with its name and size only. The same as SULO_MAX_BYTES.
    static let mostBytes = 50 * 1_024 * 1_024
    static let part = 256 * 1_024
    static let keyLength = 64
    /// The list of names, with room to spare.
    static let mostHead = 64 * 1_024

    static func address(port: UInt16, key: String) -> URL? { URL(string: "\(scheme)://\(host)?p=\(port)&k=\(key)") }

    /// Nil for any address that is not this one.
    static func read(_ url: URL) -> (port: UInt16, key: String)? {
        guard url.scheme == scheme, url.host() == host, let items = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems,
              let port = items.first(where: { $0.name == "p" })?.value.flatMap(UInt16.init), port >= 1_024,
              let key = items.first(where: { $0.name == "k" })?.value, key.utf8.count == keyLength else { return nil }
        return (port, key)
    }
}

/// One file as the extension announces it.
struct SharedItem: Codable, Sendable {
    let name: String
    /// Nil when it could not be read.
    let bytes: Int?
    /// How much of it follows: all, or nothing.
    let follows: Int
}

enum HandoverError: Error { case tooMuch, cutOff }

extension NWConnection {
    func give(_ data: Data) async throws {
        try await withCheckedThrowingContinuation { (done: CheckedContinuation<Void, Error>) in
            send(content: data, completion: .contentProcessed { error in
                if let error { done.resume(throwing: error) } else { done.resume() }
            })
        }
    }

    /// At least one byte, at most `most`.
    func take(upTo most: Int) async throws -> Data {
        try await withCheckedThrowingContinuation { done in
            receive(minimumIncompleteLength: 1, maximumLength: most) { data, _, _, error in
                if let data, !data.isEmpty { done.resume(returning: data) } else { done.resume(throwing: error ?? HandoverError.cutOff) }
            }
        }
    }

    func take(exactly count: Int) async throws -> Data {
        var all = Data()
        while all.count < count { all.append(try await take(upTo: count - all.count)) }
        return all
    }
}
