import Shared
import SwiftUI

enum DetailSheet: String, Identifiable {
    case menu, snooze, personalDue, edit, add, event
    var id: String { rawValue }
}

/// Everything that opens over a detail, the same for the iPhone's page and the iPad's panel.
struct DetailSheets: ViewModifier {
    let model: TaskListModel
    let task: TaskDetail
    let wide: Bool
    @Binding var sheet: DetailSheet?
    /// What the menu was asked to do. It waits until the menu is gone: two sheets cannot be open at once.
    @Binding var asked: TaskAction?
    let onRemove: () -> Void
    let onSikola: () -> Void
    /// "Kalender HP" was tapped: the system's screen follows once the sheet that asked is gone.
    @State private var filling = false
    @State private var removing = false

    func body(content: Content) -> some View {
        content
            .sheet(item: $sheet, onDismiss: closed) { open in
                switch open {
                case .menu: MenuSheet(task: task) { asked = $0 }
                case .snooze: SnoozeSheet(model: model, task: task)
                case .personalDue: PersonalDueSheet(model: model, task: task)
                case .edit: OwnTaskSheet(model: model, id: task.id) { removing = true }
                case .add: if let question = model.addQuestion(task.id) { AddSheet(question: question) { filling = true } }
                case .event: if let event = model.calendarEvent(task.id) { CalendarSheet(event: event).ignoresSafeArea() }
                }
            }
            // The iPad's menu is no sheet, so nothing above tells when it has closed.
            .onChange(of: asked) { _, next in if wide, next != nil { closed() } }
    }

    private func closed() {
        if removing {
            removing = false
            onRemove()
        }
        if filling {
            filling = false
            sheet = .event
        }
        guard let action = asked else { return }
        asked = nil
        switch action {
        case .openSikola: onSikola()
        case .edit: sheet = .edit
        case .calendar: sheet = .add
        case .snooze: sheet = .snooze
        default: break
        }
    }
}

private struct MenuSheet: View {
    let task: TaskDetail
    let onAsk: (TaskAction) -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        SheetBody(title: Texts.shared.MORE) {
            MenuRows(task: task, wide: false) {
                onAsk($0)
                dismiss()
            }
            PlainButton(label: Texts.shared.CLOSE) { dismiss() }.padding(.top, 12)
        }
    }
}

struct MenuRows: View {
    let task: TaskDetail
    let wide: Bool
    let onAsk: (TaskAction) -> Void

    var body: some View {
        VStack(spacing: 8) {
            ForEach(task.menu, id: \.self) { action in
                Button { onAsk(action) } label: {
                    HStack(spacing: 14) {
                        Image(icon(action)).resizable().frame(width: 20, height: 20).foregroundStyle(Palette.text)
                            .frame(width: 44, height: 44)
                            .background(Palette.sheetCard, in: .circle)
                            .accessibilityHidden(true)
                        TwoLines(title: Texts.shared.action(action: action), hint: Texts.shared.actionHint(action: action, wide: wide))
                        Spacer(minLength: 0)
                    }
                    .frame(minHeight: 52)
                    .contentShape(.rect)
                }
                .buttonStyle(PressStyle())
            }
        }
    }

    private func icon(_ action: TaskAction) -> String {
        switch action {
        case .edit: "edit"
        case .calendar: "calendar-add"
        case .snooze: "clock"
        default: "external"
        }
    }
}

private struct SnoozeSheet: View {
    let model: TaskListModel
    let task: TaskDetail
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        SheetBody(title: Texts.shared.SNOOZE) {
            Text(model.snoozeQuestion(task.id)).font(Face.emptyHint).lineSpacing(3).foregroundStyle(Palette.muted)
            VStack(spacing: 10) {
                ForEach(model.snoozeOptions(task.id), id: \.until) { option in
                    SoftButton(label: option.label, ground: Palette.sheetCard) { choose(option.until) }
                }
                if task.snoozed { SoftButton(label: Texts.shared.SNOOZE_CANCEL, ground: Palette.sheetCard) { choose(nil) } }
            }
            .padding(.top, 16)
            PlainButton(label: Texts.shared.CANCEL) { dismiss() }.padding(.top, 12)
        }
    }

    private func choose(_ until: Int64?) {
        model.snooze(task.id, until: until)
        dismiss()
    }
}

private struct PersonalDueSheet: View {
    let model: TaskListModel
    let task: TaskDetail
    @Environment(\.dismiss) private var dismiss
    @State private var due: Int64?
    private let saved: Int64?

    init(model: TaskListModel, task: TaskDetail) {
        self.model = model
        self.task = task
        saved = task.dueAt?.int64Value
        _due = State(initialValue: saved)
    }

    var body: some View {
        SheetBody(title: Texts.shared.PERSONAL_DUE) {
            DueFields(due: $due)
            Text(Texts.shared.personalHint(wide: onPad)).font(Face.emptyHint).lineSpacing(3).foregroundStyle(Palette.muted)
                .padding(.top, 16)
            EmberButton(label: Texts.shared.SAVE) { save(due) }.disabled(due == saved).padding(.top, 16)
            if saved != nil {
                PlainButton(label: Texts.shared.PERSONAL_DUE_REMOVE, color: Palette.late) { save(nil) }.padding(.top, 6)
            }
            PlainButton(label: Texts.shared.CANCEL) { dismiss() }.padding(.top, 4)
        }
    }

    private func save(_ at: Int64?) {
        model.setPersonalDue(task.id, at)
        dismiss()
    }
}
