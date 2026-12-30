import Foundation
import Network
import WidgetKit

struct PackEntry: TimelineEntry {
    enum Content { case facts(WidgetPack), connect(Data), locked, open }

    let date: Date
    let content: Content
}

/// Every widget with facts asks here: Sulo's door if it is open, else what was kept the last time.
struct PackSource: TimelineProvider {
    /// After so long without Sulo nobody knows what is new.
    private static let stale: TimeInterval = 14 * 86_400

    func placeholder(in _: Context) -> PackEntry { PackEntry(date: .now, content: .facts(.example)) }

    func getSnapshot(in context: Context, completion: @escaping (PackEntry) -> Void) {
        // The gallery shows an example, never the student's own.
        if context.isPreview { return completion(PackEntry(date: .now, content: .facts(.example))) }
        let done = Handover(completion)
        Task { done.give(PackEntry(date: .now, content: await Self.content())) }
    }

    func getTimeline(in _: Context, completion: @escaping (Timeline<PackEntry>) -> Void) {
        let done = Handover(completion)
        Task {
            let content = await Self.content()
            guard case let .facts(pack) = content else { return done.give(Timeline(entries: [PackEntry(date: .now, content: content)], policy: .after(.now + 21_600))) }
            let dates = pack.moments(after: .now)
            done.give(Timeline(entries: ([.now] + dates).map { PackEntry(date: $0, content: content) }, policy: .after(dates.last ?? .now + 3_600)))
        }
    }

    private static func content() async -> PackEntry.Content {
        guard let key = WidgetKey.own() else { return .open }
        if let sealed = await Knock.fetch(), let letter = WidgetSeal.open(sealed, key), letter.made > (kept(key)?.made ?? .distantPast) {
            // Kept as it came, sealed.
            try? sealed.write(to: drawer, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
        }
        guard let letter = kept(key) else { return .connect(key) }
        return switch letter.pack.kind {
        case .locked: .locked
        case .empty: .open
        case .facts: letter.made < .now - stale ? .open : .facts(letter.pack)
        }
    }

    private static var drawer: URL { URL.applicationSupportDirectory.appending(path: "isi") }

    private static func kept(_ key: Data) -> (made: Date, pack: WidgetPack)? {
        try? FileManager.default.createDirectory(at: .applicationSupportDirectory, withIntermediateDirectories: true)
        return (try? Data(contentsOf: drawer)).flatMap { WidgetSeal.open($0, key) }
    }
}

/// WidgetKit's answer may be given from any thread.
private struct Handover<Value>: @unchecked Sendable {
    let give: (Value) -> Void
    init(_ give: @escaping (Value) -> Void) { self.give = give }
}

private enum Knock {
    private static let most = 262_144

    /// Nil at once when the door is closed, and after a second when nobody answers.
    static func fetch() async -> Data? {
        let line = NWConnection(host: "127.0.0.1", port: WidgetSeal.port, using: .tcp)
        line.stateUpdateHandler = { if case .waiting = $0 { line.cancel() } }
        line.start(queue: .global())
        DispatchQueue.global().asyncAfter(deadline: .now() + 1) { line.cancel() }
        defer { line.cancel() }
        var all = Data()
        while all.count < most {
            let (part, isLast) = await withCheckedContinuation { (done: CheckedContinuation<(Data?, Bool), Never>) in
                line.receive(minimumIncompleteLength: 1, maximumLength: 65_536) { data, _, isComplete, error in done.resume(returning: (data, isComplete || error != nil)) }
            }
            if let part { all.append(part) }
            if isLast || part == nil { break }
        }
        return all.isEmpty ? nil : all
    }
}

extension WidgetPack {
    /// When something on a widget changes: a class begins or ends, a deadline comes an hour nearer, a new day.
    func moments(after now: Date) -> [Date] {
        let classes = days.flatMap(\.classes).flatMap { [$0.start - 600, $0.start, $0.end] }
        let dues = tasks.compactMap(\.due).filter { $0 > now }.prefix(3).flatMap { due in (0...48).map { due - Double($0) * 3_600 + 1 } }
        let all = Set(classes + dues + days.map(\.start)).filter { $0 > now && $0 < now + 7 * 86_400 }
        return Array(all.sorted().prefix(80))
    }

    func day(_ now: Date) -> Day? { days.last { $0.start <= now } }

    /// The class that is on or about to begin, else the next one.
    func meeting(_ now: Date) -> Meeting? { days.flatMap(\.classes).filter { $0.end > now }.min { $0.start < $1.start } }

    /// "Hari ini", "Besok", "Senin", "4 Jan"
    func name(of date: Date, _ now: Date) -> String {
        let away = Calendar.current.dateComponents([.day], from: Calendar.current.startOfDay(for: now), to: Calendar.current.startOfDay(for: date)).day ?? 0
        return switch away {
        case 0: "Hari ini"
        case 1: "Besok"
        case 2...6: Names.days[(Calendar.current.component(.weekday, from: date) + 5) % 7]
        default: "\(Calendar.current.component(.day, from: date)) \(Names.months[Calendar.current.component(.month, from: date) - 1].prefix(3))"
        }
    }

    /// Made up, for the gallery.
    static var example: WidgetPack {
        let today = Calendar.current.startOfDay(for: .now)
        let hour = Calendar.current.component(.hour, from: .now)
        func at(_ day: Int, _ minutes: Int) -> Date { today + Double(day) * 86_400 + Double(minutes) * 60 }
        func clock(_ minutes: Int) -> String { String(format: "%02d.%02d", minutes / 60 % 24, minutes % 60) }
        func meeting(_ day: Int, _ title: String, _ initials: String, _ color: Int, _ start: Int) -> Meeting {
            Meeting(title: title, initials: initials, room: "Ruang 105", from: clock(start), until: clock(start + 100), course: "", color: color, start: at(day, start), end: at(day, start + 100))
        }
        func usual(_ n: Int, _ weekday: Int) -> [Meeting] {
            switch weekday {
            case 0: [meeting(n, "Etika Profesi", "EP", 2, 450)]
            case 1: [meeting(n, "Perencanaan Wilayah", "PW", 5, 620)]
            case 3: [meeting(n, "Praktikum Lapangan", "PL", 1, 780)]
            case 4: [meeting(n, "Hidrologi Terapan", "HT", 4, 470)]
            default: []
            }
        }
        let monday = -((Calendar.current.component(.weekday, from: .now) + 5) % 7)
        let first = 1 - Calendar.current.component(.day, from: .now)
        return WidgetPack(
            kind: .facts, hasTimetable: true, scan: true, openTasks: 3,
            days: (min(monday, first)...45).map { n in
                let classes = n == 0 ? [meeting(0, "Mekanika Fluida", "MF", 0, hour * 60)] : n < monday || n > 14 ? [] : usual(n, (n - monday) % 7)
                return Day(key: "", week: "Pekan ke-12", holiday: "", start: at(n, 0), number: Calendar.current.component(.day, from: at(n, 0)), deadlines: [0, 2, 9].contains(n) ? 1 : 0, exam: false, classes: classes)
            },
            tasks: [
                Job(id: "1", name: "Logbook pekan 3", course: "Praktikum Lapangan", clock: "23.30", color: 1, due: .now + 3 * 3_600 + 60),
                Job(id: "2", name: "Laporan aliran pipa", course: "Mekanika Fluida", clock: "20.40", color: 0, due: at(1, 1_240)),
                Job(id: "3", name: "Kuis pekan 5", course: "Perencanaan Wilayah", clock: "23.59", color: 5, due: at(2, 1_439)),
            ]
        )
    }
}

enum Names {
    static let days = ["Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu"]
    static let months = ["Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember"]
}
