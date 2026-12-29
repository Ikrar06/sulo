@preconcurrency import Shared
import SwiftUI
@preconcurrency import UserNotifications

private enum Said {
    static let own = "own", print = "print", to = "to", id = "id", task = "task", news = "news"
}

/// Sulo's notifications on iPhone and iPad. iOS wakes no app at a set time, so it is given everything ahead and shows it by itself.
@MainActor
final class NoticeDesk: NSObject {
    static let one = NoticeDesk()

    var isOpen = false
    private let center = UNUserNotificationCenter.current()
    /// One change at a time, in the order they were asked for.
    private var last: Task<Void, Never>?
    private var cards: [String: Data] = [:]

    /// Before the app has finished starting: a tap that starts it is told right after.
    func start() {
        guard let sulo else { return }
        center.delegate = self
        sulo.remindOn(board: self)
    }

    func isAllowed() async -> Bool {
        [.authorized, .provisional, .ephemeral].contains(await center.notificationSettings().authorizationStatus)
    }

    /// iOS asks once; after that only its own settings can change the answer. False when it did not ask.
    func ask() async -> Bool {
        guard await center.notificationSettings().authorizationStatus == .notDetermined else { return false }
        _ = try? await center.requestAuthorization(options: [.alert, .sound])
        return true
    }

    @discardableResult
    private func inTurn(_ work: @escaping @MainActor () async -> Void) -> Task<Void, Never> {
        let before = last
        let next = Task {
            await before?.value
            await work()
        }
        last = next
        return next
    }

    private func lay(_ notices: [PlannedNotice]) async {
        let sound = sulo?.settings().sound ?? .one
        let wanted = Dictionary(notices.map { ("\($0.notice.id)@\($0.at)", $0) }) { first, _ in first }
        let waiting = await center.pendingNotificationRequests()
        // What stays as it was is left alone: a tick on one task would draw every picture anew otherwise.
        let kept = Set(waiting.filter { ask in
            wanted[ask.identifier].map { ask.content.userInfo[Said.print] as? String == printOf($0.notice, sound) } ?? false
        }.map(\.identifier))
        center.removePendingNotificationRequests(withIdentifiers: waiting.map(\.identifier).filter { !kept.contains($0) })
        let new = wanted.filter { !kept.contains($0.key) }
        await know(new.values.map(\.notice))
        for (id, planned) in new {
            let wait = max(1, Double(planned.at) - Date().timeIntervalSince1970)
            try? await center.add(UNNotificationRequest(
                identifier: id, content: content(planned.notice, sound), trigger: UNTimeIntervalNotificationTrigger(timeInterval: wait, repeats: false)
            ))
        }
        cards = [:]
    }

    private func printOf(_ notice: PhoneNotice, _ sound: NoticeSound) -> String {
        [notice.title, notice.body, notice.covered, kindOf(notice), notice.card.map { nameOf($0) } ?? "", sound.name].joined(separator: "\n")
    }

    private func isSounded(_ notice: PhoneNotice) -> Bool { notice.channel == .due || notice.channel == .news }

    private func content(_ notice: PhoneNotice, _ sound: NoticeSound) -> UNNotificationContent {
        let all = UNMutableNotificationContent()
        all.title = notice.title
        all.body = notice.body
        // Of one task they lie on each other, the newest on top.
        all.threadIdentifier = notice.taskId.map { "task.\($0)" } ?? "sulo.\(notice.channel.name)"
        all.categoryIdentifier = kindOf(notice)
        all.interruptionLevel = isSounded(notice) ? .active : .passive
        if isSounded(notice) { all.sound = soundOf(sound) }
        all.userInfo = [
            Said.own: notice.id, Said.print: printOf(notice, sound), Said.to: notice.tap.to.name, Said.id: notice.tap.id,
            Said.task: notice.taskId ?? "", Said.news: notice.channel == .news,
        ]
        if let card = notice.card, let picture = attachment(card) { all.attachments = [picture] }
        return all
    }

    private func soundOf(_ sound: NoticeSound) -> UNNotificationSound? {
        switch sound {
        case .silent: nil
        case .device: .default
        default: UNNotificationSound(named: UNNotificationSoundName("\(sound.file).caf"))
        }
    }

    // What a locked phone shows, and the buttons

    private func kindOf(_ notice: PhoneNotice) -> String { ([notice.covered] + notice.acts.map(\.name)).joined(separator: "|") }

    private func know(_ notices: [PhoneNotice]) async {
        let known = await center.notificationCategories()
        let names = Set(known.map(\.identifier))
        let new = Dictionary(notices.map { (kindOf($0), $0) }) { first, _ in first }.filter { !names.contains($0.key) }
        guard !new.isEmpty else { return }
        center.setNotificationCategories(known.union(new.map { name, notice in
            UNNotificationCategory(
                identifier: name,
                // "Kumpulkan" only opens the page; nothing is ever sent from a notification.
                actions: notice.acts.map { UNNotificationAction(identifier: $0.name, title: $0.label, options: $0 == .submit ? .foreground : []) },
                intentIdentifiers: [], hiddenPreviewsBodyPlaceholder: notice.covered
            )
        }))
    }

    // The picture

    private func nameOf(_ card: NoticeSky) -> String { [card.sky.name, card.mood.name, card.clock, card.day].joined(separator: ",") }

    private func attachment(_ card: NoticeSky) -> UNNotificationAttachment? {
        let name = nameOf(card)
        if cards[name] == nil {
            let drawing = ImageRenderer(content: NoticePicture(card: card))
            drawing.isOpaque = true
            cards[name] = drawing.uiImage?.jpegData(compressionQuality: 0.9)
        }
        // iOS takes the file away, so each notification needs one of its own.
        let file = FileManager.default.temporaryDirectory.appending(path: "\(UUID().uuidString).jpg")
        guard let data = cards[name], (try? data.write(to: file)) != nil else { return nil }
        // Small beside the text only Sulo is seen, who stands at the right, or in the middle without a time.
        let seen = CGRect(x: card.clock.isEmpty ? 0.27 : 0.53, y: 0, width: 0.46, height: 1)
        return try? UNNotificationAttachment(identifier: name, url: file, options: [UNNotificationAttachmentOptionsThumbnailClippingRectKey: seen.dictionaryRepresentation])
    }
}

extension NoticeDesk: @preconcurrency PlanningBoard {
    func show(notice: PhoneNotice) async throws {
        guard await isAllowed() else { return }
        let sound = sulo?.settings().sound ?? .one
        await inTurn { [self] in
            await know([notice])
            try? await center.add(UNNotificationRequest(identifier: notice.id, content: content(notice, sound), trigger: nil))
        }.value
    }

    func plan(notices: [PlannedNotice]) async throws -> KotlinBoolean {
        let isTaken = await isAllowed()
        await inTurn { [self] in await lay(isTaken ? notices : []) }.value
        return KotlinBoolean(bool: isTaken)
    }

    /// Never called: everything is planned.
    func wakeAt(at: KotlinLong?) {}

    func remove(isOver: @escaping (String) -> KotlinBoolean) {
        inTurn { [self] in
            let over = await center.deliveredNotifications().map(\.request).filter { ask in
                (ask.content.userInfo[Said.own] as? String).map { isOver($0).boolValue } ?? false
            }
            center.removeDeliveredNotifications(withIdentifiers: over.map(\.identifier))
        }
    }
}

extension NoticeDesk: UNUserNotificationCenterDelegate {
    /// News is seen in Sulo itself while it is open.
    nonisolated func userNotificationCenter(_: UNUserNotificationCenter, willPresent notice: UNNotification, withCompletionHandler show: @escaping (UNNotificationPresentationOptions) -> Void) {
        show(notice.request.content.userInfo[Said.news] as? Bool == true ? [] : [.banner, .list, .sound])
    }

    nonisolated func userNotificationCenter(_: UNUserNotificationCenter, didReceive answer: UNNotificationResponse, withCompletionHandler done: @escaping () -> Void) {
        let said = answer.notification.request.content.userInfo
        func word(_ key: String) -> String { said[key] as? String ?? "" }
        let (act, to, id, task) = (answer.actionIdentifier, word(Said.to), word(Said.id), Int64(word(Said.task)))
        nonisolated(unsafe) let done = done
        Task { @MainActor in
            await Self.one.answered(act, to: to, id: id, task: task)
            done()
        }
    }

    private func answered(_ act: String, to: String, id: String, task: Int64?) async {
        switch (act, task) {
        case (PhoneNoticeAct.snooze.name, let task?): try? await sulo?.snooze(taskId: task)
        case (PhoneNoticeAct.done.name, let task?): try? await sulo?.tick(taskId: task)
        case (UNNotificationDismissActionIdentifier, _): break
        default:
            guard let place = NoticePlace.entries.first(where: { $0.name == to }) else { return }
            SuloCobaApp.model.follow(NoticeTap(to: place, id: id), handsIn: act == PhoneNoticeAct.submit.name)
        }
    }
}

/// The sky of the hour with Sulo in it, and for a deadline its time. Measured as on Android.
private struct NoticePicture: View {
    static let wide: CGFloat = 1032
    static let high: CGFloat = 480
    let card: NoticeSky

    private var sky: ImageResource {
        switch card.sky {
        case .morning, .morningDark: .skyDetailMorning
        case .noon, .noonDark: .skyDetailNoon
        case .afternoon, .afternoonDark: .skyDetailAfternoon
        default: .skyDetailNight
        }
    }

    var body: some View {
        let (wide, high) = (Self.wide, Self.high)
        let isAlone = card.clock.isEmpty
        Canvas { context, _ in
            let picture = context.resolve(Image(sky))
            let tall = wide * picture.size.height / picture.size.width
            // The strip of the tall sky where the clouds begin.
            context.draw(picture, in: CGRect(x: 0, y: -tall * 0.46, width: wide, height: tall))
            let foot = CGPoint(x: wide * (isAlone ? 0.5 : 0.79), y: high * 0.93)
            context.mascot(MascotMoodKt.still(mood: card.mood), foot: foot, unit: high * 0.78 / CGFloat(Mascot.shared.TALL))
            guard !isAlone else { return }
            let ink = card.sky.dark ? Color.white : Palette.nameInk
            func letters(_ words: String, _ size: CGFloat, _ tight: CGFloat) -> Text {
                Text(words).font(.custom("Instrument Sans", fixedSize: size).weight(.bold)).tracking(size * tight).foregroundStyle(ink)
            }
            func write(_ words: Text, x: CGFloat, line: CGFloat) {
                let words = context.resolve(words)
                let size = words.measure(in: CGSize(width: wide, height: high))
                context.draw(words, at: CGPoint(x: x, y: line - words.firstBaseline(in: size)), anchor: .topLeading)
            }
            write(letters(card.clock, high * 0.32, -0.04), x: wide * 0.055, line: high * 0.72)
            write(letters(card.day, high * 0.105, 0), x: wide * 0.058, line: high * 0.89)
        }
        .frame(width: wide, height: high)
    }
}
