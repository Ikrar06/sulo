import Shared
import SwiftUI

/// The pages behind "Kamu".
enum YouPage: String, CaseIterable, Hashable {
    case reminders, lock, auto, send, campus, more, help, about, privacy, sikola, neosia, sipakamase

    init(_ account: Account) {
        switch account {
        case .sikola: self = .sikola
        case .neosia: self = .neosia
        default: self = .sipakamase
        }
    }

    var title: String {
        let texts = YouTexts.shared
        return switch self {
        case .reminders: texts.REMINDERS_TITLE
        case .lock: texts.LOCK
        case .auto: AutoTexts.shared.TITLE
        case .send: texts.SEND
        case .campus: texts.CAMPUS
        case .more: texts.MORE
        case .help: texts.HELP_SECTION
        case .about: texts.ABOUT
        case .privacy: texts.POLICY
        case .sikola: Account.sikola.title
        case .neosia: Account.neosia.title
        case .sipakamase: Account.sipakamase.title
        }
    }
}

/// What a row or a button does, the same on every one of these pages.
@MainActor
struct YouCalls {
    let model: TaskListModel
    let open: (YouPage) -> Void
    let ask: (YouSheet) -> Void
    let missing: (String) -> Void
    var you: YouModel { model.you }

    /// The card's button of an account: SIKOLA is read right here, the others need their own page.
    func press(_ row: AccountRow) {
        if row.status == .connected, row.account == .sikola { you.refresh() } else { model.entry.signIn(row.account) }
    }
}

/// The sheets of these pages stand here, so each page only has to name one.
private struct WithSheets<Content: View>: View {
    let model: TaskListModel
    let onOpen: (YouPage) -> Void
    let onMissing: (String) -> Void
    @ViewBuilder let content: (YouCalls) -> Content
    @State private var sheet: YouSheet?

    var body: some View {
        let calls = YouCalls(model: model, open: onOpen, ask: { sheet = $0 }, missing: onMissing)
        content(calls).sheet(item: $sheet) { YouSheetView(sheet: $0, calls: calls) }
    }
}

struct YouScreen: View {
    let model: TaskListModel
    let onOpen: (YouPage) -> Void
    let onMissing: (String) -> Void

    var body: some View {
        WithSheets(model: model, onOpen: onOpen, onMissing: onMissing) { calls in
            let state = model.you.state
            // The sheet starts at 224 as drawn.
            UnderTallSky(least: 193, edge: 0, bar: { covered, onBack in PageBar(title: state.name, more: "", covered: covered, onBack: onBack, onMore: nil) }) {
                YouHead(state: state, calls: calls)
            } sheet: {
                YouRows(state: state, calls: calls, edge: 22, chosen: nil)
            }
            .overlay(alignment: .bottom) { NoticeBar(words: state.notice, onUndo: nil).padding(.horizontal, 22).padding(.bottom, 14) }
        }
    }
}

struct YouPageScreen: View {
    let model: TaskListModel
    let page: YouPage
    let onOpen: (YouPage) -> Void
    let onMissing: (String) -> Void

    var body: some View {
        WithSheets(model: model, onOpen: onOpen, onMissing: onMissing) { calls in HeadPage(title: page.title) { YouPageOf(page: page, calls: calls) } }
    }
}

/// iPad: everything one can open at the left, the open page beside it.
struct YouBeside: View {
    let model: TaskListModel
    let listWidth: CGFloat
    @Binding var page: YouPage
    let onMissing: (String) -> Void

    var body: some View {
        WithSheets(model: model, onOpen: { page = $0 }, onMissing: onMissing) { calls in
            let state = model.you.state
            TwoSheets(listWidth: listWidth, alone: false) {
                YouHead(state: state, calls: calls).foregroundStyle(Palette.text).padding(.horizontal, 12).frame(minHeight: 70)
            } list: {
                ScrollView { YouRows(state: state, calls: calls, edge: 24, chosen: page).padding(.top, 28).padding(.bottom, 16) }
                    .background(Palette.page)
                    .overlay(alignment: .bottom) { NoticeBar(words: state.notice, onUndo: nil).padding(20) }
            } page: {
                // Each page starts at its own top.
                SidePage { YouPageOf(page: page, calls: calls) }.id(page)
            }
        }
    }
}

private struct YouHead: View {
    let state: YouState
    let calls: YouCalls

    var body: some View {
        HStack(spacing: 15) {
            Text(state.initial).font(Font.custom("Instrument Sans", fixedSize: 28).weight(.semibold)).foregroundStyle(.white)
                .frame(width: 66, height: 66)
                .background(Palette.avatar, in: .circle)
                .topLight(Circle(), 0.45, 1.5)
                .background { Circle().inset(by: -2).fill(.white.opacity(0.75)) }
                .shade(Circle(), Palette.avatarShade, 0.6, y: 12, blur: 24, spread: -10)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 0) {
                Text(state.name).font(Face.youName).tracking(-1.44).lineLimit(1).accessibilityAddTraits(.isHeader)
                if !state.updated.isEmpty { Text(state.updated).font(Face.emptyHint) }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            GlassButton(icon: "edit", label: YouTexts.shared.EDIT) { calls.ask(.profile) }
        }
    }
}

/// On an iPad the settings come before the looks, so the row of the open page is in sight.
private struct YouRows: View {
    let state: YouState
    let calls: YouCalls
    let edge: CGFloat
    let chosen: YouPage?

    var body: some View {
        let texts = YouTexts.shared
        VStack(alignment: .leading, spacing: 0) {
            SectionLine(title: texts.ACCOUNTS).padding(.horizontal, edge)
            ForEach(state.accounts, id: \.account) { row in
                AccountLine(row: row, edge: edge, chosen: chosen == YouPage(row.account), onOpen: { calls.open(YouPage(row.account)) }) { calls.press(row) }
            }
            if chosen == nil {
                looks
                pages
            } else {
                pages
                looks
            }
            SectionLine(title: texts.HELP_SECTION).padding(.horizontal, edge).padding(.top, 26)
            PictureRow(title: texts.HELP, edge: edge, chosen: chosen == .help) { calls.open(.help) } picture: { GlassPicture(art: "help-glass") }
            PictureRow(title: texts.FEEDBACK, edge: edge) { openLink(texts.LINK_FEEDBACK) } picture: { GlassPicture(art: "feedback-glass") }
            PictureRow(title: texts.ABOUT, line: texts.VERSION_LINE, edge: edge, chosen: chosen == .about || chosen == .privacy) { calls.open(.about) } picture: { SuloTile() }
            SoftButton(label: texts.LEAVE, ink: Palette.late, height: 52) { calls.ask(.leave) }.padding(.horizontal, edge).padding(.top, 14)
            Text(texts.UNOFFICIAL).font(Face.note).foregroundStyle(Palette.muted).frame(maxWidth: .infinity).padding(.horizontal, edge).padding(.top, 12)
        }
    }

    private var looks: some View {
        let texts = YouTexts.shared
        return VStack(alignment: .leading, spacing: 0) {
            SectionLine(title: texts.LOOK).padding(.top, 26)
            ChoiceTabs(all: ThemeChoice.entries, chosen: state.settings.theme, label: \.label, onChoose: calls.you.theme)
            ValueRow(title: texts.TEXT_SIZE, value: state.settings.textSize.label) { calls.ask(.textSize) }.padding(.top, 8)
            SectionLine(title: texts.LANGUAGE).padding(.top, 18)
            ChoiceTabs(all: LanguageChoice.entries, chosen: state.settings.language, label: \.label) {
                if $0 == .english { calls.missing("Bahasa Inggris") } else { calls.you.language($0) }
            }
        }
        .padding(.horizontal, edge)
    }

    private var pages: some View {
        let texts = YouTexts.shared
        return VStack(alignment: .leading, spacing: 0) {
            SectionLine(title: texts.SETTINGS).padding(.horizontal, edge).padding(.top, 26).padding(.bottom, chosen == nil ? 0 : 6)
            row(.reminders, texts.REMINDERS, state.remindersLine, "reminder-glass")
            row(.lock, texts.LOCK, state.lockLine, "lock-glass")
            row(.send, texts.SEND, texts.SEND_LINE, "send-glass")
            row(.campus, texts.CAMPUS, texts.CAMPUS_LINE, "calendar-glass")
            row(.more, texts.MORE, texts.MORE_LINE, "settings-glass")
        }
    }

    private func row(_ page: YouPage, _ title: String, _ line: String, _ art: String) -> some View {
        PictureRow(title: title, line: line, edge: edge, chosen: chosen == page) { calls.open(page) } picture: { GlassPicture(art: art) }
    }
}

/// One pill that travels between a few words of one kind.
struct ChoiceTabs<T: Equatable>: View {
    let all: [T]
    let chosen: T
    let label: KeyPath<T, String>
    let onChoose: (T) -> Void

    var body: some View {
        SlidingTabs(labels: all.map { $0[keyPath: label] }, chosen: all.firstIndex(of: chosen) ?? 0) { onChoose(all[$0]) }.padding(.top, 10)
    }
}
