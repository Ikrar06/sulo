import Shared
import SwiftUI

struct Facts: View {
    let task: TaskDetail
    /// Kept free beside the name for the round button; the figures under it use the whole width.
    var besideName: CGFloat = 0

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(task.name).font(Face.title).tracking(-1.1).foregroundStyle(Palette.text)
                .lineSpacing(-3)
                .accessibilityAddTraits(.isHeader)
                .padding(.trailing, besideName)
            Text(task.course).font(Face.count).foregroundStyle(Palette.muted).padding(.top, 6)
            ViewThatFits(in: .horizontal) {
                HStack(alignment: .top, spacing: 22) { figures }
                VStack(alignment: .leading, spacing: 8) { figures }
            }
            .padding(.top, 16)
            if !task.dueLine.isEmpty { Text(task.dueLine).font(Face.caption).foregroundStyle(Palette.muted).padding(.top, 4) }
        }
    }

    private var figures: some View {
        ForEach(task.figures, id: \.label) { figure in
            VStack(alignment: .leading, spacing: 0) {
                Text(figure.label).font(Face.caption).foregroundStyle(Palette.muted)
                Text(figure.value).font(Face.figure).tracking(-0.6).foregroundStyle(Palette.text)
            }
            .accessibilityElement(children: .combine)
        }
    }
}

struct Heading: View {
    let text: String

    var body: some View {
        Text(text).font(Face.heading).foregroundStyle(Palette.text).accessibilityAddTraits(.isHeader)
    }
}

struct TwoLines: View {
    let title: String
    let hint: String

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(title).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text)
            Text(hint).font(Face.caption).foregroundStyle(Palette.muted)
        }
        .multilineTextAlignment(.leading)
        .accessibilityElement(children: .combine)
    }
}

struct Instructions: View {
    let task: TaskDetail
    /// Beside another column its heading stands on the same line as the one there.
    let wide: Bool

    /// The lecturer's words, their links to be tapped.
    private var written: AttributedString {
        var text = AttributedString(task.instructions)
        for link in task.links {
            let range = NSRange(location: Int(link.start), length: Int(link.end - link.start))
            guard let url = URL(string: link.url), let place = Range(range, in: task.instructions), let at = Range(place, in: text) else { continue }
            text[at].link = url
            text[at].underlineStyle = .single
        }
        return text
    }

    var body: some View {
        if !task.instructions.isEmpty {
            VStack(alignment: .leading, spacing: 5) {
                Heading(text: Texts.shared.INSTRUCTIONS)
                Text(written).font(Face.body).lineSpacing(3.2).foregroundStyle(Palette.body)
            }
            .padding(.top, wide ? 18 : 15)
        }
    }
}

/// A file with its name and one line under it.
/// Without a title it follows another file under the same one.
struct FileLine<End: View>: View {
    let title: String?
    let file: TaskFile
    let line: String
    @ViewBuilder var end: End

    var body: some View {
        VStack(alignment: .leading, spacing: 11) {
            if let title { Heading(text: title) }
            HStack(spacing: 0) {
                HStack(spacing: 14) {
                    FileIcon(name: file.look.icon)
                    VStack(alignment: .leading, spacing: 0) {
                        Text(file.name).font(Face.heading).foregroundStyle(Palette.text).lineLimit(2).truncationMode(.middle)
                        Text(line).font(Face.caption).foregroundStyle(Palette.muted)
                    }
                    Spacer(minLength: 0)
                }
                .accessibilityElement(children: .combine)
                end
            }
        }
        .padding(.top, title == nil ? 11 : 15)
    }
}

/// The grey card, with a pill at its end when `button` is not empty.
struct InfoCard<Content: View>: View {
    let button: String
    let action: () -> Void
    @ViewBuilder let content: Content

    var body: some View {
        HStack(spacing: 12) {
            content.padding(.vertical, 13)
            Spacer(minLength: 0)
            if !button.isEmpty {
                Button(action: action) {
                    Text(button).font(Face.time).foregroundStyle(Palette.text)
                        .padding(.horizontal, 16)
                        .frame(minHeight: 41)
                        .background(Palette.pill, in: .capsule)
                        // 41 to look at, 45 to touch.
                        .padding(.vertical, 2)
                        .contentShape(.rect)
                }
                .buttonStyle(PressStyle())
            }
        }
        .padding(.leading, 16)
        .padding(.trailing, 12)
        .frame(minHeight: 65)
        .background(Palette.card, in: .rect(cornerRadius: 20))
    }
}

/// A headed card: "Pengingat", "Tenggat pribadi".
struct CardSection: View {
    let title: String
    let card: TaskCard
    let action: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Heading(text: title)
            InfoCard(button: card.button, action: action) { TwoLines(title: card.title, hint: card.hint) }
        }
        .padding(.top, 18)
    }
}

/// Hidden each time the page opens: shown only for as long as someone chose to look.
struct GradeCard: View {
    let grade: String
    @State private var shown = false
    @Environment(YouModel.self) private var you

    var body: some View {
        InfoCard(button: shown ? Texts.shared.GRADE_HIDE : Texts.shared.GRADE_SHOW, action: { shown.toggle() }) {
            HStack(spacing: 12) {
                Image("grade-glass").accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 2) {
                    Text(Texts.shared.GRADE).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text)
                    if shown {
                        Text(grade).font(Face.figure).tracking(-0.6).foregroundStyle(Palette.text)
                    } else {
                        Text(Texts.shared.GRADE_HIDDEN).font(Face.caption).foregroundStyle(Palette.muted)
                    }
                }
                .accessibilityElement(children: .combine)
            }
        }
        .padding(.top, 18)
        .onChange(of: you.opensGrades, initial: true) { shown = you.opensGrades }
        .onDisappear { shown = you.opensGrades }
    }
}

struct CommentLine: View {
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack {
                TwoLines(title: Texts.shared.COMMENT, hint: Texts.shared.COMMENT_HINT)
                Spacer(minLength: 12)
                Image("external").resizable().frame(width: 20, height: 20).foregroundStyle(Palette.muted).accessibilityHidden(true)
            }
            .padding(.vertical, 8)
            .contentShape(.rect)
        }
        .buttonStyle(PressStyle())
        .padding(.top, 8)
    }
}

struct Steps: View {
    let model: TaskListModel
    let task: TaskDetail

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .lastTextBaseline) {
                Heading(text: Texts.shared.STEPS)
                Spacer(minLength: 8)
                if !task.stepCount.isEmpty { Text(task.stepCount).font(Face.caption).foregroundStyle(Palette.muted) }
            }
            .padding(.bottom, 4)
            ForEach(task.steps, id: \.id) { step in
                StepLine(step: step, onToggle: { model.toggleStep(task.id, step.id) }, onRemove: { model.removeStep(task.id, step.id) })
            }
            if task.canAddStep { NewStep { model.addStep(task.id, $0) } }
        }
        .padding(.top, 18)
        .animation(.snappy(duration: 0.25), value: task.steps)
    }
}

private struct StepLine: View {
    let step: TaskStep
    let onToggle: () -> Void
    let onRemove: () -> Void

    var body: some View {
        HStack(spacing: 0) {
            Button(action: onToggle) {
                HStack(spacing: 12) {
                    let box = RoundedRectangle(cornerRadius: 7, style: .continuous)
                    box.fill(step.done ? Palette.tick : .clear)
                        .overlay { box.strokeBorder(step.done ? Palette.tick : Palette.ring, lineWidth: 2) }
                        .overlay { if step.done { Image("check").resizable().frame(width: 14, height: 14).foregroundStyle(.white) } }
                        .frame(width: 22, height: 22)
                    Text(step.text).font(Face.input)
                        .strikethrough(step.done)
                        .foregroundStyle(step.done ? Palette.muted : Palette.text)
                        .multilineTextAlignment(.leading)
                    Spacer(minLength: 0)
                }
                .padding(.vertical, 6)
                .frame(minHeight: 40)
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
            .accessibilityLabel(step.text)
            .accessibilityAddTraits(.isToggle)
            .accessibilityValue(step.done ? "Selesai" : "Belum selesai")
            .sensoryFeedback(.selection, trigger: step.done)
            Button(action: onRemove) {
                Image("close").resizable().frame(width: 16, height: 16).foregroundStyle(Palette.muted)
                    .frame(width: 44, height: 40, alignment: .trailing)
                    .contentShape(.rect)
            }
            .buttonStyle(.plain)
            .accessibilityLabel("\(Texts.shared.STEP_REMOVE): \(step.text)")
        }
    }
}

/// A row that turns into a field in its own place; Done adds the step and leaves the field open for the next.
private struct NewStep: View {
    let onAdd: (String) -> Void
    @State private var writing = false
    @State private var text = ""
    @State private var taken: String?
    @FocusState private var typing: Bool

    var body: some View {
        HStack(spacing: 12) {
            Image("add").resizable().frame(width: 20, height: 20).foregroundStyle(Palette.muted)
                .frame(width: 22)
                .accessibilityHidden(true)
            if writing { field } else {
                Button { writing = true } label: {
                    Text(Texts.shared.STEP_ADD).font(Face.row).tracking(-0.3).foregroundStyle(Palette.muted)
                        .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading)
                        .contentShape(.rect)
                }
                .buttonStyle(.plain)
            }
        }
        .frame(minHeight: 44)
    }

    /// Upright on purpose: a one-line field gives the keyboard away at every Done, this one only hands over a line break.
    private var field: some View {
        TextField(Texts.shared.STEP_ADD, text: Binding { text } set: { typed($0) }, prompt: Text(Texts.shared.STEP_EXAMPLE).foregroundStyle(Palette.muted), axis: .vertical)
            .accessibilityLabel(Texts.shared.STEP_ADD)
            .font(Face.input)
            .foregroundStyle(Palette.text)
            .tint(Palette.text)
            .submitLabel(.done)
            .focused($typing)
            .onAppear { typing = true }
            .onChange(of: text) { _, next in text = String(next.prefix(Int(Limits.shared.STEP))) }
            .onChange(of: typing) { _, now in if !now { leave() } }
    }

    /// Told of every key itself: `onChange` may put two of them together, and a Done typed quickly was lost that way.
    /// iOS hands over the same line twice, though, so one that was just taken is not taken again.
    private func typed(_ next: String) {
        guard next.contains(where: \.isNewline) else {
            taken = nil
            return text = next
        }
        guard next != taken else { return text = "" }
        taken = next
        let line = next.split(whereSeparator: \.isNewline).joined(separator: " ")
        text = ""
        if line.allSatisfy(\.isWhitespace) { typing = false } else { onAdd(line) }
    }

    /// What was typed is kept when the field is left by tapping elsewhere.
    private func leave() {
        onAdd(text)
        text = ""
        writing = false
    }
}

/// Saved with every letter: there is no button to forget.
struct NoteField: View {
    let saved: String
    let onChange: (String) -> Void
    @State private var text: String

    init(saved: String, onChange: @escaping (String) -> Void) {
        self.saved = saved
        self.onChange = onChange
        _text = State(initialValue: saved)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Heading(text: Texts.shared.NOTE)
            TextField(Texts.shared.NOTE, text: $text, prompt: Text(Texts.shared.NOTE_EXAMPLE).foregroundStyle(Palette.muted), axis: .vertical)
                .accessibilityLabel(Texts.shared.NOTE)
                .font(Face.emptyHint)
                .lineSpacing(3)
                .foregroundStyle(Palette.text)
                .tint(Palette.text)
                .padding(.horizontal, 16)
                .padding(.vertical, 14)
                .frame(maxWidth: .infinity, minHeight: 74, alignment: .topLeading)
                .background(Palette.card, in: .rect(cornerRadius: 20))
                .onChange(of: text) { _, next in
                    text = String(next.prefix(Int(Limits.shared.NOTE)))
                    onChange(text)
                }
        }
        .padding(.top, 18)
    }
}
