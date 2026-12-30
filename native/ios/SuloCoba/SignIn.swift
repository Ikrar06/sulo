import Shared
import SwiftUI

/// Everything about signing in that lies over the pages: what Sulo will read, the official page, another student's account,
/// and the lock that is offered once NEOSIA is connected.
struct SignIn: ViewModifier {
    let entry: EntryModel
    let lock: LockModel
    @State private var consent: Account?
    @State private var official: Account?
    @State private var agreed = false
    @State private var other = false
    @State private var uses = false
    @State private var offer = false
    @State private var turnsOn = false

    func body(content: Content) -> some View {
        content
            .onChange(of: entry.state.signIn, initial: true) { _, account in
                if entry.overSheet { return }
                // Of the two that are optional it is said first what is read. SIKOLA's own page comes at once.
                if account == .sikola || account == nil { official = account } else { consent = account }
            }
            .onChange(of: entry.state.other, initial: true) {
                guard entry.overSheet, entry.state.other else { return other = entry.state.other }
                Task {
                    // Two sheets are still sliding away, and one that opens during that would be dropped.
                    try? await Task.sleep(for: .milliseconds(1_200))
                    entry.leftSheet()
                    other = entry.state.other
                }
            }
            .onChange(of: entry.offersLock && entry.state.open && official == nil && entry.opening.over, initial: true) { _, now in if now { offer = true } }
            .sheet(item: $consent, onDismiss: {
                if agreed { official = entry.state.signIn } else { entry.closeSignIn() }
                agreed = false
            }) { account in Consent(account: account) { agreed = true } }
            .fullScreenCover(item: $official, onDismiss: { if entry.state.signIn != nil { entry.closeSignIn() } }) { OfficialSignIn(account: $0, entry: entry) }
            .sheet(isPresented: $other, onDismiss: {
                if uses { entry.useOther() } else { entry.keepOld() }
                uses = false
            }) { OtherAccount { uses = true } }
            .sheet(isPresented: $offer, onDismiss: {
                entry.offersLock = false
                if turnsOn { lock.turn(true) }
                turnsOn = false
            }) { LockOffer { turnsOn = true } }
            .alert(EntryTexts.shared.lockFirst(phone: .here), isPresented: Binding(get: { lock.lacksPasscode }, set: { lock.lacksPasscode = $0 })) { Button("Oke") {} }
    }
}

extension Account: @retroactive Identifiable {
    public var id: String { name }
}

private struct Consent: View {
    let account: Account
    let onAgree: () -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let texts = EntryTexts.shared
        SheetBody(title: account.title) {
            YouWords(text: texts.consentLine(account: account)).padding(.bottom, 16)
            IconPoints(points: texts.consentPoints(account: account, phone: .here))
            EmberButton(label: texts.signInAt(account: account)) {
                onAgree()
                dismiss()
            }
            .padding(.top, 20)
            PlainButton(label: texts.LATER) { dismiss() }.padding(.top, 6)
        }
    }
}

struct OfficialSignIn: View {
    let account: Account
    let entry: EntryModel

    var body: some View {
        switch account {
        case .sikola where sulo != nil: SitePage(account: account, page: sulo!.page, entry: entry)
        case .neosia where sulo != nil: NeosiaPages(neosia: sulo!.neosia, entry: entry)
        case .sipakamase where sulo != nil: SitePage(account: account, page: sulo!.sipakamase, entry: entry)
        default: SamplePage(account: account, entry: entry)
        }
    }
}

/// The address the page is on, always in sight, and the way out of it.
struct AddressBar: View {
    let address: String
    var isEncrypted = true
    let onClose: () -> Void

    var body: some View {
        HStack(spacing: 10) {
            RoundButton(icon: "close", label: EntryTexts.shared.CLOSE, action: onClose)
            HStack(spacing: 8) {
                if isEncrypted { Image("lock").resizable().frame(width: 17, height: 17).foregroundStyle(Palette.onTime).accessibilityHidden(true) }
                Text(address).font(Face.time).foregroundStyle(Palette.text).lineLimit(1)
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 14)
            .frame(minHeight: 44)
            .background(Palette.card, in: .capsule)
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 6)
    }
}

private struct SitePage: View {
    let account: Account
    let entry: EntryModel
    @State private var web: WebPageModel

    init(account: Account, page: Shared.OfficialPage, entry: EntryModel) {
        self.account = account
        self.entry = entry
        _web = State(initialValue: WebPageModel(page: page, name: EntryTexts.shared.address(account: account)))
    }

    var body: some View {
        VStack(spacing: 0) {
            AddressBar(address: web.address, isEncrypted: web.isEncrypted) { entry.closeSignIn() }
            WebPage(model: web) { entry.arrived(account, $0) }
                // Over the page, so that its own error page or the one after signing in is not looked at.
                .overlay { if web.failed || web.loading || entry.arriving { PageCover(failed: web.failed) { web.again() } } }
        }
        .background(Palette.page)
        .interactiveDismissDisabled()
    }
}

/// While a page is on its way, or when it did not come.
struct PageCover: View {
    let failed: Bool
    var text = ""
    let onAgain: () -> Void

    var body: some View {
        VStack(spacing: 10) {
            if failed {
                Text(EntryTexts.shared.NO_PAGE).font(Face.emptyHint).foregroundStyle(Palette.muted).multilineTextAlignment(.center)
                PlainButton(label: EntryTexts.shared.AGAIN, action: onAgain)
            } else {
                ProgressView()
                if !text.isEmpty { Text(text).font(Face.emptyHint).foregroundStyle(Palette.muted).multilineTextAlignment(.center).padding(.top, 6) }
            }
        }
        .padding(22)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(Palette.page)
    }
}

/// Where the official page will stand. The trial opens none: it only shows the frame around it, and never anything to type
/// into, so that nobody writes their password here.
private struct SamplePage: View {
    let account: Account
    let entry: EntryModel

    var body: some View {
        let texts = EntryTexts.shared
        VStack(spacing: 0) {
            AddressBar(address: texts.address(account: account)) { entry.closeSignIn() }
            GeometryReader { space in
                ScrollView {
                    VStack(spacing: 0) {
                        AccountTile(account: account)
                        Text(texts.officialPage(account: account)).font(Face.emptyTitle).tracking(-0.6).foregroundStyle(Palette.text).accessibilityAddTraits(.isHeader).padding(.top, 18)
                        Text(texts.SAMPLE_PAGE).font(Face.emptyHint).foregroundStyle(Palette.muted).padding(.top, 6)
                        VStack(spacing: 6) {
                            EmberButton(label: texts.SAMPLE_SIGN_IN) { entry.signedIn(account, sameStudent: true) }
                            // Only who has data here already can find another's in its place.
                            if entry.state.open, account == .sikola { PlainButton(label: texts.SAMPLE_OTHER) { entry.signedIn(account, sameStudent: false) } }
                        }
                        .frame(maxWidth: 346)
                        .padding(.top, 26)
                    }
                    .multilineTextAlignment(.center)
                    .padding(22)
                    .frame(maxWidth: .infinity, minHeight: space.size.height)
                }
                .scrollBounceBehavior(.basedOnSize)
            }
        }
        .background(Palette.page)
    }
}

private struct OtherAccount: View {
    let onUse: () -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let texts = EntryTexts.shared
        SheetBody(title: texts.OTHER) {
            YouWords(text: texts.otherLine(phone: .here))
            SoftButton(label: texts.USE_OTHER, ground: Palette.erase, ink: .white) {
                onUse()
                dismiss()
            }
            .padding(.top, 18)
            PlainButton(label: texts.CANCEL) { dismiss() }.padding(.top, 6)
        }
    }
}

/// Once, right after NEOSIA was connected: from now on there are grades here.
private struct LockOffer: View {
    let onTurnOn: () -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let texts = EntryTexts.shared
        SheetBody(title: texts.OFFER) {
            YouWords(text: texts.offerLine(phone: .here))
            EmberButton(label: texts.OFFER_ON) {
                onTurnOn()
                dismiss()
            }
            .padding(.top, 20)
            PlainButton(label: texts.LATER) { dismiss() }.padding(.top, 6)
        }
    }
}
