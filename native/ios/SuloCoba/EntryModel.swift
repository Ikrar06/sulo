import Observation
import Shared
import SwiftUI

/// The bridge to the way in: from the opening to "Semua siap", and signing in again later.
@MainActor
@Observable
final class EntryModel {
    private(set) var state: EntryState
    /// Which way the pages go by. Settled before a page changes, because the one that leaves goes the way it was last drawn with.
    private(set) var forward = true
    let opening: OpeningClock
    /// Sulo is asking the site who signed in.
    private(set) var arriving = false
    /// "Mau kunci Sulo juga?" waits for the pages.
    var offersLock = false
    /// The official page comes over an open sheet, which stays under it. The pages then leave showing it to that sheet.
    private(set) var overSheet = false
    /// Sulo's own setting and the phone's, as the pages last had it.
    @ObservationIgnored var still = false
    @ObservationIgnored let store: EntryStore
    @ObservationIgnored private let you: YouModel
    /// Comes right after this one.
    @ObservationIgnored var auto: AutoModel!
    @ObservationIgnored private var subscription: Subscription?

    init(stores: SuloStores, you: YouModel, clock: SuloClock, start: SampleStart) {
        // "-tempat masuk-courses" starts at that step, and so on.
        let asked = UserDefaults.standard.string(forKey: "tempat")
        let at = EntryStep.entries.first { "masuk-\($0.name.lowercased())" == asked }
        let store = sulo.map { $0.live.entry(stores: stores, you: you.store, isKnown: $0.isKnown()) } ?? EntryStore.companion.sample(stores: stores, you: you.store, clock: clock, start: start, at: at)
        self.store = store
        self.you = you
        let state = store.current()
        self.state = state
        // The whole film only at the very first start; after that the short one.
        opening = OpeningClock(film: OpeningFilm(brief: state.step != .opening))
        // The store lives on the main thread and calls back there.
        subscription = store.observe { [weak self] _ in
            MainActor.assumeIsolated { self?.show() }
        }
    }

    private func show() {
        let next = store.current()
        guard next.step != state.step else { return state = next }
        let on = next.step.ordinal > state.step.ordinal
        guard on != forward else { return change() }
        forward = on
        Task { change() }
    }

    private func change() {
        withAnimation(still ? nil : .easeInOut(duration: 0.34)) { state = store.current() }
    }

    func next() { store.next() }
    func skip() { store.skip() }
    func back() { _ = store.back() }
    func page(_ index: Int) { store.page(index: Int32(index)) }
    func openSignIn(_ account: Account) { store.openSignIn(account: account) }
    /// "Masuk lagi": once on the site's own page, or from now on by Sulo. The first time it is always the page.
    func signIn(_ account: Account) {
        let comesBack = state.open && you.state.row(account: account).status != .notConnected
        if !comesBack || !auto.store.signInAgain(account: account) { openSignIn(account) }
    }

    /// NEOSIA was just connected. Then comes "Mau kunci Sulo juga?", but not after "Nanti saja".
    private func offerAuto() {
        auto.store.lookAndOffer { [weak self] in
            MainActor.assumeIsolated {
                guard let self else { return }
                let row = self.auto.store.current().row(account: .neosia)
                if row.on || !row.isAllowed, !self.you.state.settings.lock { self.offersLock = true }
            }
        }
    }

    func openSignInOverSheet() {
        overSheet = true
        openSignIn(.sikola)
    }
    func leftSheet() { overSheet = false }
    func closeSignIn() { if !arriving { store.closeSignIn(note: .cancelled) } }

    /// The official page let someone in, and it held `cookies`.
    func arrived(_ account: Account, _ cookies: String) {
        guard let sulo, !arriving else { return }
        arriving = true
        Task {
            let result = try? await account == .sipakamase ? sulo.arrivedAtSipakamase(webCookies: cookies) : sulo.arrived(webCookies: cookies)
            arriving = false
            switch result {
            case .ready:
                let comesBack = state.open
                store.signedIn(name: "", sameStudent: true)
                if comesBack, account == .sikola { try? await sulo.opened() }
            case .otherAccount: store.signedIn(name: "", sameStudent: false)
            case .again: store.closeSignIn(note: .cancelled)
            default: store.closeSignIn(note: .offline)
            }
        }
    }

    /// "Pakai akun ini": the data of the one before is gone before the new one's is read.
    func useOther() {
        guard let sulo else { return store.useOther(name: EntryStore.companion.SAMPLE_NAME) }
        Task {
            if (try? await sulo.useOther())?.boolValue == true {
                store.useOther(name: "")
            } else if sulo.isKnown() {
                keepOld()
            } else {
                // Half of it is gone, and what was to go must not stay.
                leave()
            }
        }
    }

    /// "Batal": the other student's session does not stay on this phone.
    func keepOld() {
        store.keepOld()
        guard let sulo else { return }
        Task { _ = try? await sulo.keepEarlier() }
    }

    /// Everything goes, so there is nothing to come back to either.
    @ObservationIgnored var leave: () -> Void = {}
    func again() { store.again() }
    func withoutData() { store.withoutData() }
    func toggleCourse(_ id: String) { store.toggleCourse(id: id) }

    /// NEOSIA's pages were read, or left halfway.
    func neosiaRead() {
        store.signedIn(name: "", sameStudent: true)
        offerAuto()
    }

    func signedIn(_ account: Account, sameStudent: Bool) {
        store.signedIn(name: EntryStore.companion.SAMPLE_NAME, sameStudent: sameStudent)
        if account == .neosia { offerAuto() } else { auto.store.look() }
    }
}
