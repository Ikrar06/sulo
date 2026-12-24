import Shared
import SwiftUI

/// What the calendar asks in a sheet.
enum CalendarQuestion: Identifiable, Hashable {
    /// The campus's own dates, as a subscription.
    case academic
    /// One deadline, by its task.
    case add(String)
    /// The system's own "new event" screen for that deadline.
    case event(String)
    /// Which SIKOLA course a class is.
    case link(String)

    var id: Self { self }
}

struct CalendarSheets: ViewModifier {
    let model: CalendarModel
    let tasks: TaskListModel
    @Binding var asked: CalendarQuestion?
    /// Waits until the open sheet is gone: two cannot be open at once.
    @State private var then: CalendarQuestion?

    func body(content: Content) -> some View {
        content.sheet(item: $asked, onDismiss: {
            asked = then
            then = nil
        }) { question in
            switch question {
            case .academic: AcademicSheet(state: model.state)
            case .add(let id): if let question = tasks.addQuestion(id) { AddSheet(question: question) { then = .event(id) } }
            case .event(let id): if let event = tasks.calendarEvent(id) { CalendarSheet(event: event).ignoresSafeArea() }
            case .link(let id): LinkSheet(model: model, classId: id)
            }
        }
    }
}

/// The same sheet from the calendar and from a task's menu. `onDevice` is told just before the sheet leaves.
struct AddSheet: View {
    let question: AddQuestion
    let onDevice: () -> Void
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL

    var body: some View {
        SheetBody(title: CalendarTexts.shared.ADD) {
            HStack(spacing: 12) {
                Image("clock-glass").resizable().frame(width: 46, height: 46).accessibilityHidden(true)
                TwoLines(title: question.name, hint: question.due)
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .frame(minHeight: 74)
            .background(Palette.input, in: .rect(cornerRadius: 22))
            VStack(spacing: 0) {
                SheetRow(icon: "calendar", title: CalendarTexts.shared.device(wide: onPad)) {
                    onDevice()
                    dismiss()
                }
                SheetRow(icon: "external", title: CalendarTexts.shared.GOOGLE) {
                    if let url = URL(string: question.event.google) { openURL(url) }
                    dismiss()
                }
            }
            .padding(.top, 14)
            Text(CalendarTexts.shared.ADD_NOTE).font(Face.caption).foregroundStyle(Palette.muted).padding(.top, 10)
            PlainButton(label: Texts.shared.CANCEL) { dismiss() }.padding(.top, 12)
        }
    }
}

private struct SheetRow: View {
    let icon: String
    let title: String
    var hint = ""
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 14) {
                Image(icon).resizable().frame(width: 20, height: 20).foregroundStyle(Palette.text)
                    .frame(width: 40, height: 40)
                    .background(Palette.sheetCard, in: .circle)
                    .accessibilityHidden(true)
                if hint.isEmpty {
                    Text(title).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text)
                } else {
                    TwoLines(title: title, hint: hint).padding(.vertical, 6)
                }
                Spacer(minLength: 0)
                Image("next").resizable().frame(width: 17, height: 17).foregroundStyle(Palette.muted).accessibilityHidden(true)
            }
            .frame(minHeight: 60)
            .contentShape(.rect)
        }
        .buttonStyle(PressStyle())
    }
}

/// Sulo only opens the subscription's address. The calendar app reads it, and asks before it adds anything.
private struct AcademicSheet: View {
    let state: CalendarState
    @State private var chosen = AcademicFeed.lectures
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL

    var body: some View {
        SheetBody(title: CalendarTexts.shared.ACADEMIC) {
            Text(CalendarTexts.shared.ACADEMIC_HINT).font(Face.emptyHint).lineSpacing(3).foregroundStyle(Palette.muted)
            VStack(spacing: 0) { ForEach(AcademicFeed.entries, id: \.self) { row($0) } }.padding(.top, 10)
            EmberButton(label: CalendarTexts.shared.ADD_GOOGLE) { leave(for: chosen.google) }.padding(.top, 14)
            PlainButton(label: CalendarTexts.shared.OTHER_APP) { leave(for: chosen.webcal) }.padding(.top, 6)
            if !state.source.isEmpty {
                Button { leave(for: state.official) } label: {
                    HStack(spacing: 6) {
                        Text(state.source).font(Face.caption)
                        Image("external").resizable().frame(width: 16, height: 16).accessibilityHidden(true)
                    }
                    .foregroundStyle(Palette.muted)
                    .frame(maxWidth: .infinity, minHeight: 44)
                    .contentShape(.rect)
                }
                .buttonStyle(PressStyle())
            }
        }
    }

    private func row(_ feed: AcademicFeed) -> some View {
        Button { chosen = feed } label: {
            HStack(spacing: 12) {
                TwoLines(title: CalendarTexts.shared.title(feed: feed), hint: CalendarTexts.shared.hint(feed: feed)).padding(.vertical, 8)
                Spacer(minLength: 0)
                if feed == chosen {
                    Mark(label: CalendarTexts.shared.CHOSEN, ground: Palette.goodGround, ink: Palette.goodInk, ticked: true)
                } else {
                    Text(CalendarTexts.shared.CHOOSE).font(Face.time).foregroundStyle(Palette.text)
                        .padding(.horizontal, 16)
                        .frame(minHeight: 42)
                        .background(Palette.sheetCard, in: .capsule)
                }
            }
            .frame(minHeight: 66)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(feed == chosen ? .isSelected : [])
        .sensoryFeedback(.selection, trigger: chosen)
    }

    private func leave(for link: String) {
        if let url = URL(string: link) { openURL(url) }
        dismiss()
    }
}

private struct LinkSheet: View {
    let model: CalendarModel
    /// Kept while the sheet leaves: by then the class has already found its course.
    @State private var question: LinkQuestion?
    @Environment(\.dismiss) private var dismiss

    init(model: CalendarModel, classId: String) {
        self.model = model
        _question = State(initialValue: model.linkQuestion(classId))
    }

    var body: some View {
        if let question {
            SheetBody(title: question.title) {
                Text(question.line).font(Face.emptyHint).lineSpacing(3).foregroundStyle(Palette.muted)
                Text(CalendarTexts.shared.LINK_HINT).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text).padding(.top, 14)
                VStack(spacing: 0) {
                    ForEach(question.choices, id: \.courseId) { choice in
                        SheetRow(icon: "courses", title: choice.name, hint: choice.line) { link(question, choice.courseId) }
                    }
                }
                .padding(.top, 6)
                PlainButton(label: CalendarTexts.shared.LINK_NONE) { link(question, nil) }.padding(.top, 12)
            }
        }
    }

    private func link(_ question: LinkQuestion, _ course: String?) {
        model.link(question.classId, to: course)
        dismiss()
    }
}
