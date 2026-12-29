import Observation
import Shared
import UIKit

/// The same bridge as `TaskListModel`, for trouble, new versions and messages from Sulo.
@MainActor
@Observable
final class NoticeModel {
    private(set) var state: NoticeState
    @ObservationIgnored let store: NoticeStore
    @ObservationIgnored private var subscription: Subscription?

    init(tasks: TaskListStore, news: NewsStore, clock: SuloClock) {
        // "-sulo gangguan" starts with a message from Sulo, and so on: see SampleNotice.
        let start = SampleNotice.companion.of(word: UserDefaults.standard.string(forKey: "sulo"))
        let store = sulo?.notices(phone: .here) ?? NoticeStore.companion.sample(tasks: tasks, news: news, phone: .here, clock: clock, start: start)
        self.store = store
        self.state = store.current()
        // The store lives on the main thread and calls back there.
        subscription = store.observe { [weak self] next in
            MainActor.assumeIsolated { self?.state = next }
        }
    }

    func look() { store.look() }
    func leave() { store.leave() }
    func close(_ row: NoticeRow) { store.closeRow(row: row) }
}

extension TaskListModel {
    /// What any of these buttons does: the store's part first, then whatever leaves the page.
    func press(_ button: NoticeButton) {
        let link = notices.state.updateLink
        // Handed on over whatever is open, which is still there afterwards.
        if button.act == .sendLink { return handOn(link) }
        notices.store.press(button: button)
        switch button.act {
        case .openSikola: openLink(NoticeTexts.shared.SIKOLA_LINK)
        case .signIn: entry.openSignIn(.sikola)
        case .download: openLink(link)
        case .showHow: openLink(NoticeTexts.shared.GUIDE_LINK)
        case .openForm: openLink(YouTexts.shared.LINK_FEEDBACK)
        case .openAllNew: openLink(YouTexts.shared.LINK_NEW)
        default: break
        }
    }

    /// The system's own sheet, over the frontmost of Sulo's windows.
    private func handOn(_ link: String) {
        let scene = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first { $0.activationState == .foregroundActive }
        let window = scene?.windows.filter { !$0.isHidden && $0.isUserInteractionEnabled }.max { $0.windowLevel < $1.windowLevel }
        guard let url = URL(string: link), var top = window?.rootViewController else { return }
        while let next = top.presentedViewController, !next.isBeingDismissed { top = next }
        let sheet = UIActivityViewController(activityItems: [url], applicationActivities: nil)
        if let popover = sheet.popoverPresentationController {
            popover.sourceView = top.view
            popover.sourceRect = CGRect(x: top.view.bounds.midX, y: top.view.bounds.midY, width: 1, height: 1)
            popover.permittedArrowDirections = []
        }
        top.present(sheet, animated: true)
    }
}
