import Shared
import SwiftUI

private extension AutoStep {
    /// An iPad has the form in a window, as its other forms.
    @MainActor var isPage: Bool { ![.none, .way, .which].contains(self) && !(onPad && self == .form) }
    @MainActor var isSheet: Bool { self == .way || self == .which || (onPad && self == .form) }
}

/// Everything of "Masuk otomatis" that stands over whichever page is open.
struct AutoLayer: ViewModifier {
    let model: TaskListModel
    @Environment(\.still) private var still
    @State private var sheet: AutoSheet?
    /// What the sheet's button does, once the sheet is out of the way of what comes next.
    @State private var act: (() -> Void)?
    private var auto: AutoModel { model.auto }

    func body(content: Content) -> some View {
        let state = auto.state
        content
            .overlay {
                ZStack {
                    // Handed over by value: the page that leaves stays as it was.
                    if state.step.isPage { AutoPages(state: state, store: auto.store).transition(still ? .opacity : .move(edge: .bottom)) }
                }
                .animation(.easeInOut(duration: 0.34), value: state.step.isPage)
            }
            .onChange(of: state.step, initial: true) { _, step in sheet = step.isSheet ? AutoSheet(step: step, account: state.account) : nil }
            .sheet(item: $sheet, onDismiss: dismissed) { AutoSheetView(sheet: $0, model: model) { act = $0 } }
            .sheet(item: Binding(get: { auto.turningOff }, set: { auto.turningOff = $0 })) { OffSheet(account: $0, auto: auto) }
    }

    private func dismissed() {
        let next = act
        act = nil
        if let next { return next() }
        // Pulled down, and not closed because the next step has come.
        if auto.state.step.isSheet, sheet == nil { auto.store.close() }
    }
}

struct AutoSheet: Identifiable {
    let step: AutoStep
    let account: Account
    var id: String { "\(step.name) \(account.name)" }
}

// The pages

private struct AutoPages: View {
    let state: AutoState
    let store: AutoStore
    @Environment(SkyModel.self) private var sky

    var body: some View {
        ZStack {
            Palette.page.ignoresSafeArea()
            if state.step == .form {
                HeadPage(title: AutoTexts.shared.formTitle(account: state.account), onBack: { store.close() }) {
                    // "SIPAKAMASE-mu" would break at its hyphen.
                    YouTitle(text: AutoTexts.shared.formTitle(account: state.account)).lineLimit(1).minimumScaleFactor(0.7)
                    AutoForm(state: state, store: store)
                }
                .transition(.opacity)
            } else {
                // Each of them begins its own way.
                AutoSky(state: state, store: store).id(state.step).transition(.opacity)
            }
        }
        .animation(.easeOut(duration: 0.2), value: state.step)
        .accessibilityAddTraits(.isModal)
        .onAppear { sky.entryLight = sky.night }
        .onDisappear { sky.entryLight = nil }
    }
}

/// Under the whole sky: the offer, and how it goes.
private struct AutoSky: View {
    let state: AutoState
    let store: AutoStore
    @State private var clock = PageClock()

    var body: some View {
        let texts = AutoTexts.shared
        let account = state.account
        ZStack {
            GeometryReader { space in Sky(shape: space.size.width >= Way.wideFrom ? .wide : .full) }.ignoresSafeArea()
            SkyPage { _ in
                if state.step == .offer { OfferPicture(clock: clock) } else { LiveSulo(clock: clock, scale: 0.98, moment: moment).padding(.top, 26) }
            } title: {
                SkyTitle(title: title, line: line).padding(.top, -2).minimumScaleFactor(0.8)
            } content: {
                switch state.step {
                case .offer:
                    VStack(spacing: 13) {
                        reason("lock", texts.lockedHere(phone: .here))
                        reason("received", texts.sentOnlyTo(account: account))
                    }
                    .padding(.top, 30)
                case .on: StandsCard(account: account, line: texts.ON_LINE) { DayTick() }
                case .trying: StandsCard(account: account, line: texts.TRYING_LINE) { ProgressView().tint(Palette.text) }
                default: EmptyView()
                }
            } buttons: {
                switch state.step {
                case .offer: two(texts.TURN_ON) { store.open(account: account) }
                case .on: EmberButton(label: texts.DONE) { store.close() }
                case .away, .odd: two(texts.AGAIN) { store.again() }
                default: PlainButton(label: texts.CANCEL) { store.close() }
                }
            }
        }
        .runs(clock, lives: true)
        .onAppear { UIAccessibility.post(notification: .screenChanged, argument: title) }
    }

    private var title: String {
        let texts = AutoTexts.shared
        return switch state.step {
        case .offer: texts.OFFER
        case .on: texts.ON
        case .away: texts.away(account: state.account)
        case .odd: texts.ODD
        default: texts.TRYING
        }
    }

    private var line: String {
        let texts = AutoTexts.shared
        return switch state.step {
        case .offer: texts.OFFER_LINE
        case .away: texts.AWAY_LINE
        case .odd: texts.oddLine(account: state.account)
        default: ""
        }
    }

    private func moment(_ ms: Double) -> MascotMoment {
        let motion = EntryMotion.shared
        return switch state.step {
        case .away, .odd: motion.sad(ms: ms)
        case .on: motion.ready(ms: ms)
        default: motion.sulo(ms: ms)
        }
    }

    @ViewBuilder private func two(_ first: String, _ action: @escaping () -> Void) -> some View {
        EmberButton(label: first, action: action)
        PlainButton(label: AutoTexts.shared.LATER) { store.close() }.padding(.top, 6)
    }

    private func reason(_ icon: String, _ text: String) -> some View {
        HStack(spacing: 12) {
            Image(icon).resizable().frame(width: 20, height: 20).foregroundStyle(Palette.link).accessibilityHidden(true)
            Text(text).font(Face.emptyHint).foregroundStyle(Palette.text).fixedSize(horizontal: false, vertical: true).frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(.horizontal, 12)
    }
}

/// Everything above its lower edge, however far beside or over it.
private struct AboveEdge: Shape {
    func path(in rect: CGRect) -> Path { Path(CGRect(x: -900, y: -900, width: rect.width + 1_800, height: rect.height + 900)) }
}

/// Sulo looks out from behind what stays open all week.
private struct OfferPicture: View {
    let clock: PageClock

    var body: some View {
        let texts = AutoTexts.shared
        VStack(spacing: 0) {
            // The card lets the sky through, but not Sulo: it is drawn down to the edge of the card and no further.
            LiveSulo(clock: clock, scale: 0.8) { EntryMotion.shared.sulo(ms: $0) }.offset(y: 16).clipShape(AboveEdge())
            VStack(spacing: 14) {
                HStack(spacing: 12) {
                    AccountTile(account: .neosia)
                    VStack(alignment: .leading, spacing: 0) {
                        Text(Account.neosia.title).font(Face.cardTitle).foregroundStyle(Palette.text)
                        Text(texts.OFFER_GIVES).font(Face.caption).foregroundStyle(Palette.cardHint).lineLimit(1).minimumScaleFactor(0.75)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    Mark(label: texts.CONNECTED, ground: Palette.goodGround, ink: Palette.goodInk)
                }
                HStack(spacing: 0) {
                    ForEach(texts.days, id: \.self) { day in
                        VStack(spacing: 7) {
                            Text(day).font(Face.dayName).foregroundStyle(Palette.cardHint).lineLimit(1).minimumScaleFactor(0.7)
                            DayTick()
                        }
                        .frame(maxWidth: .infinity)
                    }
                }
                .accessibilityHidden(true)
            }
            .padding(EdgeInsets(top: 14, leading: 16, bottom: 16, trailing: 16))
            .background(Palette.page.opacity(0.86), in: .rect(cornerRadius: 26))
        }
    }
}

private struct DayTick: View {
    var body: some View {
        Circle().fill(Palette.goodGround).frame(width: 28, height: 28)
            .overlay { Image("check").resizable().frame(width: 14, height: 14).foregroundStyle(Palette.goodInk) }
            .accessibilityHidden(true)
    }
}

private struct StandsCard<End: View>: View {
    let account: Account
    let line: String
    @ViewBuilder let end: End

    var body: some View {
        HStack(spacing: 13) {
            AccountTile(account: account)
            VStack(alignment: .leading, spacing: 0) {
                Text(account.title).font(Face.cardTitle).foregroundStyle(Palette.text)
                Text(line).font(Face.caption).foregroundStyle(Palette.cardHint)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            end
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .frame(minHeight: 72)
        .background(Palette.softGlass, in: .rect(cornerRadius: 26))
        .padding(.top, 28)
    }
}

// The sheets

private struct AutoSheetView: View {
    let sheet: AutoSheet
    let model: TaskListModel
    let onDone: (@escaping () -> Void) -> Void
    @State private var isFirst = true
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let texts = AutoTexts.shared
        let account = sheet.account
        let store = model.auto.store
        switch sheet.step {
        case .way:
            choice(texts.again(account: account), "", texts.GO_ON) {
                Choosable(title: texts.TITLE, line: texts.AUTO_LINE, account: account, on: isFirst) { isFirst = true }
                Choosable(title: texts.ONCE, line: texts.onceLine(account: account), account: account, on: !isFirst) { isFirst = false }
            } then: {
                if isFirst { return store.open(account: account) }
                store.close()
                model.entry.openSignIn(account)
            }
        case .which:
            choice(texts.WHICH, texts.WHICH_LINE, texts.TURN_ON) {
                Choosable(title: texts.WITH_NEOSIA, line: texts.WITH_NEOSIA_LINE, account: .neosia, on: isFirst) { isFirst = true }
                Choosable(title: texts.WITH_OWN, line: texts.WITH_OWN_LINE, account: .sipakamase, on: !isFirst) { isFirst = false }
            } then: { store.which(withNeosia: isFirst) }
        default: SheetBody(title: texts.formTitle(account: account)) { AutoForm(state: model.auto.state, store: store) }
        }
    }

    private func choice(_ title: String, _ line: String, _ button: String, @ViewBuilder _ two: () -> some View, then: @escaping () -> Void) -> some View {
        SheetBody(title: title) {
            if !line.isEmpty { YouWords(text: line).padding(.bottom, 16) }
            VStack(spacing: 10) { two() }.sensoryFeedback(.selection, trigger: isFirst)
            EmberButton(label: button) {
                onDone(then)
                dismiss()
            }
            .padding(.top, 18)
            PlainButton(label: AutoTexts.shared.LATER) { dismiss() }.padding(.top, 6)
        }
    }
}

private struct Choosable: View {
    let title: String
    let line: String
    let account: Account
    let on: Bool
    let action: () -> Void

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 20, style: .continuous)
        Button(action: action) {
            HStack(spacing: 13) {
                AccountTile(account: account)
                VStack(alignment: .leading, spacing: 1) {
                    Text(title).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text)
                    Text(line).font(Face.caption).foregroundStyle(Palette.muted)
                }
                .multilineTextAlignment(.leading)
                .frame(maxWidth: .infinity, alignment: .leading)
                Circle().fill(on ? Palette.tick : Palette.radio).frame(width: 24, height: 24)
                    .overlay { Circle().fill(on ? .white : Palette.sheetCard).frame(width: on ? 10 : 20, height: on ? 10 : 20) }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .frame(minHeight: 70)
            .background(on ? Palette.rowChosen : Palette.sheetCard, in: shape)
            .overlay { if on { shape.strokeBorder(Palette.tick, lineWidth: 2) } }
            .contentShape(shape)
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}

private struct OffSheet: View {
    let account: Account
    let auto: AutoModel

    var body: some View {
        let texts = AutoTexts.shared
        let takes = auto.state.takesSipakamase
        EraseSheet(
            title: texts.OFF_ASK,
            line: account == .sipakamase && takes ? texts.offNeosiasLine() : texts.offLine(account: account, phone: .here, takesSipakamase: account == .neosia && takes),
            button: texts.TURN_OFF
        ) { auto.store.turnOff(account: account) }
    }
}
