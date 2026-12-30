import AppIntents
import CryptoKit
import Foundation
import Network
import Security

/// All that a widget holds. Never grades, attendance, or who the student is.
struct WidgetPack: Codable, Equatable, Sendable {
    enum Kind: String, Codable { case facts, locked, empty }

    struct Meeting: Codable, Equatable, Hashable, Sendable {
        var title, initials, room, from, until, course: String
        var color: Int
        var start, end: Date
    }

    struct Day: Codable, Equatable, Sendable {
        var key, week, holiday: String
        var start: Date
        var number, deadlines: Int
        var exam: Bool
        var classes: [Meeting]
    }

    struct Job: Codable, Equatable, Hashable, Sendable {
        var id, name, course, clock: String
        var color: Int?
        var due: Date?
    }

    var kind: Kind
    var hasTimetable = false
    var scan = false
    var openTasks = 0
    var days: [Day] = []
    var tasks: [Job] = []
}

/// The way from Sulo to its widgets. Without App Groups they share nothing, so Sulo opens a door inside the phone and the
/// widget knocks. Another app can knock too, or pretend to be the door. Hence the seal, with a key that only the two have.
enum WidgetSeal {
    static let port: NWEndpoint.Port = 47_812
    private static let name = Data("sulo-widget-1".utf8)

    private struct Letter: Codable { let made: Date; let pack: WidgetPack }

    static func close(_ pack: WidgetPack, _ key: Data, made: Date = .now) -> Data? {
        guard let text = try? JSONEncoder().encode(Letter(made: made, pack: pack)) else { return nil }
        return try? AES.GCM.seal(text, using: SymmetricKey(data: key), authenticating: name).combined
    }

    static func open(_ sealed: Data, _ key: Data) -> (made: Date, pack: WidgetPack)? {
        guard let box = try? AES.GCM.SealedBox(combined: sealed),
              let text = try? AES.GCM.open(box, using: SymmetricKey(data: key), authenticating: name),
              let letter = try? JSONDecoder().decode(Letter.self, from: text) else { return nil }
        return (letter.made, letter.pack)
    }
}

/// Each side keeps the key in its own Keychain, for this device only. They do not share one.
enum WidgetKey {
    private static var query: [CFString: Any] {
        [
            kSecClass: kSecClassGenericPassword, kSecAttrService: (Bundle.main.bundleIdentifier ?? "dev.ikrar.sulo") + ".kunci-widget",
            kSecAttrAccount: "kunci", kSecAttrSynchronizable: false, kSecUseDataProtectionKeychain: true,
        ]
    }

    static func read() -> Data? {
        var found: CFTypeRef?
        let asked = query.merging([kSecReturnData: true, kSecMatchLimit: kSecMatchLimitOne]) { $1 }
        guard SecItemCopyMatching(asked as CFDictionary, &found) == errSecSuccess, let key = found as? Data, key.count == 32 else { return nil }
        return key
    }

    @discardableResult
    static func keep(_ key: Data) -> Bool {
        guard key.count == 32 else { return false }
        let content: [CFString: Any] = [kSecValueData: key, kSecAttrAccessible: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly]
        let status = SecItemUpdate(query as CFDictionary, content as CFDictionary)
        guard status == errSecItemNotFound else { return status == errSecSuccess }
        return SecItemAdd(query.merging(content) { $1 } as CFDictionary, nil) == errSecSuccess
    }

    /// For the widget, which makes it.
    static func own() -> Data? {
        if let key = read() { return key }
        let key = SymmetricKey(size: .bits256).withUnsafeBytes { Data($0) }
        return keep(key) ? key : nil
    }
}

/// "Sambungkan" on a widget. The system carries the key to Sulo: no address that another app could open or read.
struct ConnectWidgets: AppIntent {
    static let title: LocalizedStringResource = "Sambungkan widget"
    static let openAppWhenRun = true
    static let isDiscoverable = false

    @Parameter(title: "Kunci") var key: String

    init() {}
    init(key: Data) { self.key = key.base64EncodedString() }

    /// What the app does about it.
    @MainActor static var connect: (Data) -> Void = { _ in }

    @MainActor func perform() async throws -> some IntentResult {
        if let key = Data(base64Encoded: key), key.count == 32 { ConnectWidgets.connect(key) }
        return .result()
    }
}

/// Where a tap on a widget leads. Anyone may open such an address, so it only names a page and what to look for there.
enum WidgetLink {
    enum Place: String { case task = "tugas", tasks = "daftar", course = "kuliah", calendar = "kalender", today = "hari-ini", neosia }

    static func to(_ place: Place, _ id: String = "") -> URL {
        var parts = URLComponents()
        parts.scheme = "sulocoba"
        parts.host = place.rawValue
        if !id.isEmpty { parts.queryItems = [URLQueryItem(name: "id", value: id)] }
        return parts.url ?? URL(string: "sulocoba://hari-ini")!
    }

    static func read(_ url: URL) -> (Place, String)? {
        guard url.scheme == "sulocoba", let place = url.host().flatMap(Place.init) else { return nil }
        let id = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems?.first { $0.name == "id" }?.value ?? ""
        return id.count <= 80 ? (place, id) : nil
    }
}
