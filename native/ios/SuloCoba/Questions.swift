import Shared
import SwiftUI

/// The questions, one to a page: which one it is stands over them and stays while they go by.
struct Questions: View {
    let model: TaskListModel
    @Environment(\.still) private var still
    /// Its own last step stays drawn while the page is on its way out.
    @State private var shown: EntryStep?

    var body: some View {
        let state = model.entry.state
        let step = state.of > 0 ? state.step : shown ?? state.step
        GeometryReader { space in
            let wide = space.size.width >= Way.wideFrom
            ZStack(alignment: .top) {
                if wide {
                    // One white sheet in the middle, the sky on both sides of it.
                    pages(step, onSky: false, width: 500)
                        .padding(.top, 14)
                        .frame(maxWidth: 500, maxHeight: 860)
                        .background(Palette.page)
                        .clipShape(.rect(cornerRadius: 32))
                        .padding(.vertical, 14)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                } else {
                    Palette.page.ignoresSafeArea()
                    SkyHead(gap: 0) { Color.clear.frame(height: 142) } controls: { EmptyView() }
                    pages(step, onSky: true, width: space.size.width).padding(.top, 4)
                }
            }
        }
        .onChange(of: state.step, initial: true) { if state.of > 0 { shown = state.step } }
    }

    private func pages(_ step: EntryStep, onSky: Bool, width: CGFloat) -> some View {
        VStack(spacing: 0) {
            if onSky { bar.onSky() } else { bar }
            ZStack { question(step, onSky).id(step).transition(passing(width)) }.frame(maxHeight: .infinity)
        }
    }

    private func passing(_ width: CGFloat) -> AnyTransition {
        guard !still else { return .opacity }
        let on: CGFloat = model.entry.forward ? 1 : -1
        return .asymmetric(insertion: .offset(x: on * width).combined(with: .opacity), removal: .offset(x: -on * width).combined(with: .opacity))
    }

    private var bar: some View {
        let state = model.entry.state
        return HStack(spacing: 12) {
            if state.canBack { GlassButton(icon: "back", label: EntryTexts.shared.BACK) { model.entry.back() } }
            HStack(spacing: 6) {
                ForEach(0 ..< Int(max(1, state.of)), id: \.self) { i in Capsule().fill(Palette.text.opacity(i <= Int(state.at) ? 1 : 0.18)).frame(height: 5) }
            }
            .accessibilityElement()
            .accessibilityLabel("Langkah \(state.at + 1) dari \(state.of)")
        }
        .frame(minHeight: 48)
        .padding(.horizontal, 22)
    }

    @ViewBuilder private func question(_ step: EntryStep, _ onSky: Bool) -> some View {
        switch step {
        case .courses: Courses(entry: model.entry, onSky: onSky)
        case .nickname: Nickname(entry: model.entry, you: model.you, onSky: onSky)
        case .letters: Letters(entry: model.entry, you: model.you, onSky: onSky)
        default: Reminding(entry: model.entry, you: model.you, onSky: onSky) { await model.askForNotices() }
        }
    }
}

private struct Asked<Content: View, Buttons: View>: View {
    let title: String
    let line: String
    let onSky: Bool
    @ViewBuilder let content: Content
    @ViewBuilder let buttons: Buttons

    var body: some View {
        VStack(spacing: 0) {
            if onSky { words.onSky() } else { words }
            ScrollView {
                VStack(alignment: .leading, spacing: 0) { content }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, 22)
                    .padding(.top, 8)
                    .padding(.bottom, 16)
            }
            .scrollBounceBehavior(.basedOnSize)
            .scrollDismissesKeyboard(.interactively)
            VStack(spacing: 6) { buttons }.padding(.horizontal, 22).padding(.top, 8).padding(.bottom, 12)
        }
    }

    private var words: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(title).font(Face.question).tracking(-1.8).accessibilityAddTraits(.isHeader)
            Text(line).font(Face.emptyHint)
        }
        .foregroundStyle(Palette.text)
        .fixedSize(horizontal: false, vertical: true)
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 22)
        .padding(.top, 6)
        .padding(.bottom, 14)
    }
}

private struct Courses: View {
    let entry: EntryModel
    let onSky: Bool
    @State private var clock = PageClock()

    var body: some View {
        let state = entry.state
        Asked(title: EntryTexts.shared.COURSES, line: state.coursesLine, onSky: onSky) {
            ForEach(Array(state.courses.enumerated()), id: \.element.id) { i, course in
                row(course).arrives(clock) { EntryMotion.shared.rise(i: Int32(min(i, 8)), ms: $0) }
            }
            if !state.older.isEmpty { SectionLine(title: EntryTexts.shared.OLDER).padding(.top, 18).padding(.bottom, 6) }
            ForEach(state.older, id: \.id, content: row)
        } buttons: {
            EmberButton(label: state.coursesButton) { entry.next() }.disabled(!state.canGoOn)
        }
        .runs(clock, lives: false)
    }

    private func row(_ course: EntryCourse) -> some View {
        Button { entry.toggleCourse(course.id) } label: {
            HStack(spacing: 13) {
                CourseTile(initials: course.initials, color: course.color)
                VStack(alignment: .leading, spacing: 1) {
                    Text(course.name).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text).lineLimit(2)
                    if !course.line.isEmpty { Text(course.line).font(Face.caption).foregroundStyle(Palette.muted) }
                }
                .multilineTextAlignment(.leading)
                .padding(.vertical, 8)
                .frame(maxWidth: .infinity, alignment: .leading)
                Tick(on: course.chosen)
            }
            .frame(minHeight: 64)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(course.chosen ? .isSelected : [])
        .sensoryFeedback(.selection, trigger: course.chosen)
    }
}

private struct Nickname: View {
    let entry: EntryModel
    let you: YouModel
    let onSky: Bool
    @State private var name: String
    @FocusState private var writes: Bool

    init(entry: EntryModel, you: YouModel, onSky: Bool) {
        (self.entry, self.you, self.onSky) = (entry, you, onSky)
        _name = State(initialValue: you.state.settings.nickname)
    }

    var body: some View {
        let texts = EntryTexts.shared
        Asked(title: texts.NICKNAME, line: texts.nicknameLine(phone: .here), onSky: onSky) {
            Labelled(label: YouTexts.shared.NAME) {
                TextField(YouTexts.shared.NAME, text: $name, prompt: Text(you.state.name).foregroundStyle(Palette.muted))
                    .font(Face.input).foregroundStyle(Palette.text).tint(Palette.text)
                    .textInputAutocapitalization(.words)
                    .submitLabel(.done)
                    .focused($writes)
                    .padding(.trailing, 16)
                    .fieldGround()
                    .onChange(of: name) { _, next in name = String(next.prefix(Int(YouStore.companion.MOST_NAME))) }
            }
            .padding(.top, 8)
        } buttons: {
            EmberButton(label: texts.NEXT) {
                writes = false
                you.saveProfile(name, you.state.settings.year?.intValue)
                entry.next()
            }
            PlainButton(label: texts.SKIP) {
                writes = false
                entry.skip()
            }
        }
    }
}

/// Every tap counts at once, in the sample, on this page and everywhere after it.
private struct Letters: View {
    let entry: EntryModel
    let you: YouModel
    let onSky: Bool

    var body: some View {
        Asked(title: EntryTexts.shared.LETTERS, line: EntryTexts.shared.LETTERS_LINE, onSky: onSky) {
            TextSizeChoice(you: you, ground: Palette.card).padding(.top, 8)
        } buttons: {
            EmberButton(label: EntryTexts.shared.NEXT) { entry.next() }
        }
    }
}

private struct Reminding: View {
    let entry: EntryModel
    let you: YouModel
    let onSky: Bool
    let ask: () async -> Void
    @State private var clock = PageClock()
    @State private var watch = false

    var body: some View {
        let texts = EntryTexts.shared
        let state = you.state
        Asked(title: texts.REMINDERS, line: texts.REMINDERS_LINE, onSky: onSky) {
            NoticeCard(title: texts.example.title, line: texts.example.line, art: "reminder-glass", ground: Palette.card).arrives(clock) { EntryMotion.shared.notice(i: 0, ms: $0) }
            SectionLine(title: texts.BEFORE).padding(.top, 26)
            StageChips(chosen: state.settings.reminders.stages, onToggle: you.toggleStage)
            SwitchLine(title: YouTexts.shared.WATCH, line: state.watchLine, on: state.settings.watch, onWords: { watch = true }, onChange: you.watch).padding(.top, 14)
        } buttons: {
            EmberButton(label: texts.ALLOW) {
                you.remind(true)
                Task {
                    await ask()
                    entry.next()
                }
            }
            PlainButton(label: texts.LATER) { entry.skip() }
        }
        .runs(clock, lives: false)
        .sheet(isPresented: $watch) { WatchSheet() }
    }
}
