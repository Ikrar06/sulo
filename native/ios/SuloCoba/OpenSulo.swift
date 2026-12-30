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

/// The script knows only the campus's own address, so here it is told of the twin's instead.
private func practiceScript(_ script: String, twin: String) -> String {
    let rule = /(\w+)\.protocol!==`https:`\|\|\1\.hostname!==`api\.neosia\.unhas\.ac\.id`/
    guard let twin = URL(string: twin), let scheme = twin.scheme, let host = twin.host(), script.matches(of: rule).count == 1 else { fatalError("the page script changed") }
    let authority = twin.port.map { "\(host):\($0)" } ?? host
    return script.replacing(rule) { found in "\(found.1).protocol!==`\(scheme):`||\(found.1).host!==`\(authority)`" }
}

#endif

#if LATIHAN || !DEBUG
/// Whether the way out is one that nobody counts.
private final class Line: @unchecked Sendable {
    private let monitor = NWPathMonitor()
    init() { monitor.start(queue: .global(qos: .utility)) }
    var isUnmetered: Bool { monitor.currentPath.status == .satisfied && !monitor.currentPath.isExpensive && !monitor.currentPath.isConstrained }
}

private func file(_ name: String, _ kind: String) -> String {
    guard let file = Bundle.main.url(forResource: name, withExtension: kind), let text = try? String(contentsOf: file, encoding: .utf8) else { fatalError("no \(name)") }
    return text
}

@MainActor private func open(client: (String, String), script: String, practice: (any CorePracticeAddresses)?, sites: [Account: String]) -> PhoneSulo {
    let line = Line()
    return PhoneSulo.companion.open(parts: PhoneSuloParts(
        keychain: SuloKeychain(), isUnmetered: { KotlinBoolean(bool: line.isUnmetered) },
        versionName: Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "",
        versionCode: Int32(Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String ?? "") ?? 1,
        calendar: file("2026-2027", "json"), neosiaClient: KotlinPair(first: client.0 as NSString, second: client.1 as NSString),
        neosiaScript: script, practice: practice, practiceSites: sites
    ))
}
#endif

#if LATIHAN
@MainActor private func openSulo() -> PhoneSulo? {
    func said(_ key: String) -> String { Bundle.main.object(forInfoDictionaryKey: "SuloUji" + key) as? String ?? "" }
    return open(
        client: ("0", "latihan"),
        script: practiceScript(file("neosia-main", "js"), twin: said("NEOSIA_API")),
        practice: PracticeTwins([
            ("https://sikola-v2.unhas.ac.id", said("SIKOLA")), ("https://api.neosia.unhas.ac.id", said("NEOSIA_API")), ("https://sipakamase.unhas.ac.id", said("SIPAKAMASE")),
        ]),
        sites: [.sikola: said("SIKOLA"), .neosia: said("NEOSIA"), .sipakamase: said("SIPAKAMASE")]
    )
}
#elseif DEBUG
@MainActor private func openSulo() -> PhoneSulo? { nil }
#else
/// NEOSIA's own app names itself with these two when it signs in. Without them "Masuk otomatis" leaves NEOSIA out.
private func neosiaClient() -> (String, String) {
    guard let file = Bundle.main.url(forResource: "neosia-client", withExtension: "txt"), let text = try? String(contentsOf: file, encoding: .utf8) else { return ("", "") }
    let lines = text.split(separator: "\n").map(String.init)
    return lines.count == 2 ? (lines[0], lines[1]) : ("", "")
}

/// The campus itself.
@MainActor private func openSulo() -> PhoneSulo? { open(client: neosiaClient(), script: file("neosia-main", "js"), practice: nil, sites: [:]) }
#endif
