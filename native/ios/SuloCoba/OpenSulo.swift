import Foundation
import Network
import Shared

/// Sulo with the real sites behind it, one for the whole app. Nil in the trial, which talks to nobody.
@MainActor let sulo: PhoneSulo? = openSulo()

#if LATIHAN
/// The three sites' practice twins on the home network. This build never reaches the campus.
private final class PracticeTwins: CorePracticeAddresses {
    private let twins: [(campus: String, practice: String)]

    init(_ twins: [(campus: String, practice: String)]) {
        self.twins = twins
        for twin in twins { precondition(Self.isHome(URL(string: twin.practice)?.host()), "not on the home network") }
    }

    private static func isHome(_ host: String?) -> Bool {
        let parts = (host ?? "").split(separator: ".").compactMap { UInt8($0) }
        guard parts.count == 4 else { return false }
        return parts[0] == 10 || parts[0] == 127 || (parts[0] == 192 && parts[1] == 168) || (parts[0] == 172 && (16...31).contains(parts[1]))
    }

    func outgoing(url: String) -> String {
        guard let twin = twins.first(where: { url.hasPrefix($0.campus + "/") }) else {
            precondition(URL(string: url)?.host()?.hasSuffix("unhas.ac.id") == false, "no practice twin")
            return url
        }
        return twin.practice + url.dropFirst(twin.campus.count)
    }

    /// Plain, as JSON, and as JSON inside JSON, which is how a batch with the token answers.
    func incoming(text: String) -> String {
        twins.reduce(text) { all, twin in
            ["/", "\\/", "\\\\\\/"].reduce(all) { words, slash in
                words.replacingOccurrences(of: twin.practice.replacingOccurrences(of: "/", with: slash), with: twin.campus.replacingOccurrences(of: "/", with: slash))
            }
        }
    }
}

/// Whether the way out is one that nobody counts.
private final class Line: @unchecked Sendable {
    private let monitor = NWPathMonitor()
    init() { monitor.start(queue: .global(qos: .utility)) }
    var isUnmetered: Bool { monitor.currentPath.status == .satisfied && !monitor.currentPath.isExpensive && !monitor.currentPath.isConstrained }
}

@MainActor private func openSulo() -> PhoneSulo? {
    func said(_ key: String) -> String { Bundle.main.object(forInfoDictionaryKey: "SuloUji" + key) as? String ?? "" }
    guard let file = Bundle.main.url(forResource: "2026-2027", withExtension: "json"), let calendar = try? String(contentsOf: file, encoding: .utf8) else { fatalError("no calendar") }
    let line = Line()
    return PhoneSulo.companion.open(parts: PhoneSuloParts(
        keychain: SuloKeychain(), isUnmetered: { KotlinBoolean(bool: line.isUnmetered) },
        versionName: Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "",
        versionCode: Int32(Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String ?? "") ?? 1,
        calendar: calendar, neosiaClient: KotlinPair(first: "0", second: "latihan"),
        practice: PracticeTwins([
            ("https://sikola-v2.unhas.ac.id", said("SIKOLA")), ("https://api.neosia.unhas.ac.id", said("NEOSIA_API")), ("https://sipakamase.unhas.ac.id", said("SIPAKAMASE")),
        ]),
        practiceSites: [.sikola: said("SIKOLA"), .neosia: said("NEOSIA"), .sipakamase: said("SIPAKAMASE")]
    ))
}
#else
@MainActor private func openSulo() -> PhoneSulo? { nil }
#endif
