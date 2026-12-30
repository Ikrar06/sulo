import Shared
import SwiftUI

struct YouPageOf: View {
    let page: YouPage
    let calls: YouCalls
    private var you: YouModel { calls.you }
    private var state: YouState { you.state }
    private var texts: YouTexts { YouTexts.shared }

    var body: some View {
        YouTitle(text: page.title)
        switch page {
        case .reminders: reminders
        case .lock: lock
        case .auto: AutoSettings(calls: calls)
        case .send: send
        case .campus: campus
        case .more: more
        case .help: HelpPage(calls: calls)
        case .about: about
        case .privacy: privacy
        case .sikola: account(.sikola)
        case .neosia: account(.neosia)
        case .sipakamase: account(.sipakamase)
        }
    }

    private func section(_ title: String, _ top: CGFloat = 26) -> some View { SectionLine(title: title).padding(.top, top) }

    @ViewBuilder private var reminders: some View {
        let by = state.settings.reminders
        if state.noticesOff {
            StatusCard(title: texts.NOTICES_OFF, line: texts.NOTICES_OFF_LINE, button: texts.TURN_ON, amber: true) { Task { await calls.model.allowNotices() } }
                .padding(.bottom, 14)
        }
        SwitchCard(title: texts.REMIND_ME, on: by.on, onChange: you.remind)
        if by.on {
            section(texts.WHEN, 20)
            StageChips(chosen: by.stages, onToggle: you.toggleStage)
        }
        section(texts.NEWS)
        SwitchLine(title: texts.WATCH, line: state.watchLine, on: state.settings.watch, onWords: { calls.ask(.watch) }, onChange: you.watch)
        OpenLine(title: texts.KINDS, line: state.kindsLine) { calls.ask(.kinds) }
        SwitchLine(title: texts.CLASS_LIVE, line: texts.CLASS_LIVE_LINE, on: calls.model.classLive.isOn) { calls.model.classLive.turn($0, calls.model.classNow) }
        section(texts.TIMES)
        SwitchLine(title: texts.MORNING, line: state.morningLine, on: state.settings.morningSummary, onWords: { calls.ask(.morning) }, onChange: you.morningSummary)
        SwitchLine(title: texts.QUIET, line: state.quietLine, on: by.quiet, onWords: { calls.ask(.quiet) }, onChange: you.quiet)
        if by.quiet { SwitchLine(title: texts.AT_NIGHT, line: texts.AT_NIGHT_LINE, on: by.lastAtNight, onChange: you.lastAtNight) }
        OpenLine(title: texts.SOUND, line: state.settings.sound.label) { calls.ask(.sound) }
    }

    @ViewBuilder private var lock: some View {
        SwitchLine(title: texts.APP_LOCK, line: texts.lockLine(way: LockWay.here), on: state.settings.lock, onChange: calls.model.lock.turn)
        SwitchLine(title: texts.SHOW_GRADES, line: texts.SHOW_GRADES_LINE, on: state.settings.showsGrades, onChange: you.showGrades)
        SwitchLine(title: texts.PRIVACY_MODE, line: texts.PRIVACY_MODE_LINE, on: state.settings.privacy, onChange: you.privacy)
        if calls.model.auto.state.isThere { ValueRow(title: AutoTexts.shared.TITLE) { calls.open(.auto) } }
        section(texts.DATA_HERE)
        ValueRow(title: texts.POLICY) { calls.open(.privacy) }
        RedLine(text: texts.LEAVE_AND_ERASE) { calls.ask(.leave) }
    }

    @ViewBuilder private var send: some View {
        YouWords(text: texts.SEND_INTRO)
        section(texts.ALWAYS, 20)
        TellLine(title: texts.HAND_IN, line: texts.HAND_IN_LINE)
        TellLine(title: texts.ATTEND, line: texts.ATTEND_LINE)
        if state.canTick || state.canOwn { section(texts.ALSO, 16) }
        if state.canTick { SwitchLine(title: texts.TICKS, line: texts.TICKS_LINE, on: state.settings.ticksOnSikola, onChange: you.ticksOnSikola) }
        if state.canOwn { SwitchLine(title: texts.OWN, line: texts.OWN_LINE, on: state.settings.ownOnSikola, onChange: you.ownOnSikola) }
    }

    @ViewBuilder private var campus: some View {
        YouWords(text: texts.CAMPUS_INTRO).padding(.bottom, 8)
        ForEach(CampusGroup.entries, id: \.self) { group in
            SwitchLine(title: group.title, line: group.hint, on: state.settings.campus.contains(group)) { you.campus(group, $0) }
        }
        section(texts.IN_CALENDAR)
        OpenLine(title: texts.SUBSCRIBE, line: texts.SUBSCRIBE_LINE) { calls.ask(.subscribe) }
    }

    @ViewBuilder private var more: some View {
        section(texts.DUE_STYLE, 4)
        SlidingTabs(labels: texts.dueStyles, chosen: state.settings.countdown ? 1 : 0) { you.countdown($0 == 1) }.padding(.top, 10)
        section(texts.MOTION)
        ChoiceTabs(all: MotionChoice.entries, chosen: state.settings.motion, label: \.label, onChoose: you.motion)
        YouWords(text: texts.MOTION_HINT).padding(.top, 10).padding(.bottom, 8)
        SwitchLine(title: texts.APP_SOUNDS, line: texts.APP_SOUNDS_LINE, on: state.settings.appSounds, onChange: you.appSounds)
        section(texts.SAVED)
        StatusCard(title: state.savedLine, line: "", button: state.hasSaved ? texts.ERASE : "") { calls.ask(.eraseSaved) }.padding(.top, 10)
    }

    @ViewBuilder private func account(_ account: Account) -> some View {
        let row = state.row(account: account)
        let connected = row.status != .notConnected
        StatusCard(title: row.head, line: row.headLine, button: row.headButton, ember: row.status != .connected) { calls.press(row) }
        if connected {
            AutoLines(account: account, calls: calls)
            switch account {
            case .sikola:
                SwitchLine(title: texts.WATCH, line: texts.WATCH_ACCOUNT_LINE, on: state.settings.watch, onChange: you.watch)
            case .neosia:
                // Not both: with "Masuk otomatis" Sulo reads NEOSIA by itself.
                if !calls.model.auto.state.row(account: account).isAllowed {
                    SwitchLine(title: texts.NEOSIA_AUTO, line: texts.NEOSIA_AUTO_LINE, on: state.settings.neosiaAuto) { if $0 { calls.ask(.neosiaAuto) } else { you.neosiaAuto(false) } }
                }
                section(texts.FOR_STUDY, 16)
                ValueRow(title: texts.TARGET, value: texts.credits(count: state.settings.creditsAll)) { calls.ask(.target) }
                ValueRow(title: texts.LOAD, value: texts.load(load: state.settings.mkpkLoad)) { calls.ask(.load) }
            default:
                SwitchLine(title: texts.MKPK_REMINDERS, line: texts.MKPK_REMINDERS_LINE, on: state.settings.mkpkReminders, onChange: you.mkpkReminders)
            }
        }
        section(texts.WHAT_IS_READ, connected ? 16 : 26)
        YouWords(text: texts.whatIsRead(account: account)).padding(.top, 8)
        if connected {
            RedLine(text: texts.disconnect(account: account)) { calls.ask(account == .sikola ? .leave : account == .neosia ? .dropNeosia : .dropSipakamase) }
        }
    }

    @ViewBuilder private var about: some View {
        if let newer = calls.model.notices.state.newer, let button = newer.button {
            StatusCard(title: newer.title, line: newer.line, button: button.label, ember: true, action: { calls.model.press(button) })
        } else {
            StatusCard(title: texts.VERSION_LINE, line: texts.NEWEST)
        }
        section(texts.WHAT_IS, 22)
        YouWords(text: texts.WHAT_IS_TEXT).padding(.top, 8)
        section(texts.MORE_ABOUT)
        ValueRow(title: texts.WHATS_NEW) { calls.ask(.whatsNew) }
        ValueRow(title: texts.POLICY) { calls.open(.privacy) }
        ValueRow(title: texts.SOURCE) { openLink(texts.LINK_SOURCE) }
        ValueRow(title: texts.TREAT) { openLink(texts.LINK_TREAT) }
        ValueRow(title: texts.MAKER, value: texts.MAKER_NAME) { openLink(texts.LINK_MAKER) }
    }

    @ViewBuilder private var privacy: some View {
        PrivacyWords()
    }
}

/// Also read on the way in, before anyone signs in.
struct PrivacyWords: View {
    var body: some View {
        let texts = YouTexts.shared
        IconPoints(points: texts.privacyPoints).padding(.top, 4)
        ForEach(texts.privacyParts, id: \.first) { part in
            SectionLine(title: (part.first ?? "") as String).padding(.top, 26)
            YouWords(text: (part.second ?? "") as String).padding(.top, 8)
        }
    }
}

/// Questions with short answers, one open at a time.
private struct HelpPage: View {
    let calls: YouCalls
    @State private var query = ""
    @State private var open = ""

    var body: some View {
        let texts = HelpTexts.shared
        let groups = texts.find(query: query, phone: .here)
        search
        if groups.isEmpty {
            SectionLine(title: texts.NO_MATCH).padding(.top, 26)
            YouWords(text: texts.NO_MATCH_LINE).padding(.top, 6)
        }
        ForEach(groups, id: \.title) { group in
            SectionLine(title: group.title).padding(.top, 26)
            ForEach(group.entries, id: \.id) { entry in question(entry, last: entry.id == group.entries.last?.id) }
        }
        SoftButton(label: texts.ASK, icon: "external") { openLink(YouTexts.shared.LINK_ASK) }.padding(.top, 26)
        PlainButton(label: YouTexts.shared.REPORT) { calls.ask(.report) }.padding(.top, 6)
    }

    private var search: some View {
        let texts = HelpTexts.shared
        return HStack(spacing: 10) {
            Image("search").resizable().frame(width: 20, height: 20).foregroundStyle(Palette.muted).accessibilityHidden(true)
            TextField(texts.SEARCH, text: $query, prompt: Text(texts.SEARCH).foregroundStyle(Palette.muted))
                .font(Face.input).foregroundStyle(Palette.text).tint(Palette.text).submitLabel(.search).autocorrectionDisabled()
            if !query.isEmpty {
                Button { query = "" } label: { Image("close").resizable().frame(width: 16, height: 16).foregroundStyle(Palette.muted).frame(width: 44, height: 44).contentShape(.rect) }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Hapus pencarian")
            }
        }
        .padding(.leading, 16)
        .frame(minHeight: 48)
        .background(Palette.card, in: .capsule)
    }

    private func question(_ entry: HelpEntry, last: Bool) -> some View {
        let shown = open == entry.id
        return Button { withAnimation(.snappy(duration: 0.25)) { open = shown ? "" : entry.id } } label: {
            VStack(alignment: .leading, spacing: 0) {
                HStack(spacing: 12) {
                    Text(entry.question).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text).frame(maxWidth: .infinity, alignment: .leading)
                    Image("down").resizable().frame(width: 18, height: 18).foregroundStyle(Palette.muted).rotationEffect(.degrees(shown ? 180 : 0)).accessibilityHidden(true)
                }
                .padding(.vertical, 10)
                .frame(minHeight: 52)
                if shown { YouWords(text: entry.answer).padding(.trailing, 30).padding(.bottom, 14).transition(.opacity) }
            }
            .multilineTextAlignment(.leading)
            .ruled(!last)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityValue(shown ? "Terbuka" : "Tertutup")
    }
}
