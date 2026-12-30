import CryptoKit
import Network
import Shared
import SwiftUI
import WidgetKit

/// Hands the widgets what they may show, while Sulo is on the screen and for a few seconds after.
@MainActor
final class WidgetDesk {
    private var key = WidgetKey.read()
    private var pack: WidgetPack?
    private var door: NWListener?
    private var waiting: Task<Void, Never>?

    init() {
        ConnectWidgets.connect = { [weak self] key in
            WidgetKey.keep(key)
            self?.key = key
            self?.mark = nil
            self?.open()
        }
    }

    /// What the widgets took last, so that they are not woken for nothing. It tells nothing without the key.
    private var mark: String? {
        get { UserDefaults.standard.string(forKey: "widget-terakhir") }
        set { UserDefaults.standard.set(newValue, forKey: "widget-terakhir") }
    }

    private func mark(of pack: WidgetPack, _ key: Data) -> String? {
        let writer = JSONEncoder()
        writer.outputFormatting = .sortedKeys
        return (try? writer.encode(pack)).map { Data(HMAC<SHA256>.authenticationCode(for: $0, using: SymmetricKey(data: key))).base64EncodedString() }
    }

    /// Several things change at once while SIKOLA is being read.
    func show(_ next: WidgetPack, atOnce: Bool = false) {
        pack = next
        waiting?.cancel()
        guard !atOnce else { return open() }
        waiting = Task {
            try? await Task.sleep(for: .milliseconds(800))
            if !Task.isCancelled { open() }
        }
    }

    private func open() {
        waiting = nil
        guard let pack, let key, let now = mark(of: pack, key), now != mark, let letter = WidgetSeal.close(pack, key) else { return }
        door?.cancel()
        let how = NWParameters.tcp
        how.requiredLocalEndpoint = .hostPort(host: "127.0.0.1", port: WidgetSeal.port)
        how.allowLocalEndpointReuse = true
        guard let door = try? NWListener(using: how) else { return }
        self.door = door
        door.newConnectionHandler = { visitor in
            visitor.start(queue: .main)
            visitor.send(content: letter, contentContext: .finalMessage, isComplete: true, completion: .contentProcessed { [weak self] error in
                guard error == nil else { return visitor.cancel() }
                MainActor.assumeIsolated { self?.mark = now }
            })
            DispatchQueue.main.asyncAfter(deadline: .now() + 3) { visitor.cancel() }
        }
        door.stateUpdateHandler = { if case .ready = $0 { WidgetCenter.shared.reloadAllTimelines() } }
        door.start(queue: .main)
    }

    /// Something ticked just before leaving still arrives. Then the door closes: a sleeping app would keep the widgets waiting.
    func leave() {
        let held = UIApplication.shared.beginBackgroundTask()
        if waiting != nil { waiting?.cancel(); open() }
        Task {
            try? await Task.sleep(for: .seconds(4))
            if UIApplication.shared.applicationState == .background { close() }
            UIApplication.shared.endBackgroundTask(held)
        }
    }

    /// After a look in the background.
    func deliver(_ next: WidgetPack) async {
        show(next, atOnce: true)
        guard door != nil else { return }
        try? await Task.sleep(for: .seconds(4))
        if UIApplication.shared.applicationState == .background { close() }
    }

    private func close() {
        door?.cancel()
        door = nil
    }
}

extension WidgetPack {
    init(_ facts: WidgetFacts) {
        self.init(
            kind: .facts, hasTimetable: facts.hasTimetable, scan: facts.scan, openTasks: Int(facts.openTasks),
            days: facts.days.map { day in
                Day(
                    key: day.key, week: day.week, holiday: day.holiday, start: Date(timeIntervalSince1970: Double(day.start)),
                    number: Int(day.number), deadlines: Int(day.deadlines), exam: day.exam,
                    classes: day.classes.map {
                        Meeting(
                            title: $0.title, initials: $0.initials, room: $0.room, from: $0.from, until: $0.until, course: $0.course, color: Int($0.color.ordinal),
                            start: Date(timeIntervalSince1970: Double($0.start)), end: Date(timeIntervalSince1970: Double($0.end))
                        )
                    }
                )
            },
            tasks: facts.tasks.map {
                Job(id: $0.id, name: $0.name, course: $0.course, clock: $0.clock, color: $0.color.map { Int($0.ordinal) }, due: $0.due.map { Date(timeIntervalSince1970: $0.doubleValue) })
            }
        )
    }
}

struct FeedsWidgets: ViewModifier {
    let model: TaskListModel

    func body(content: Content) -> some View {
        content
            .onChange(of: model.today.state, initial: true) { hand() }
            .onChange(of: model.calendar.state) { hand() }
            .onChange(of: model.you.state.settings.lock) { hand() }
    }

    private func hand() { if let pack = model.widgetPack { model.widgets.show(pack) } }
}
