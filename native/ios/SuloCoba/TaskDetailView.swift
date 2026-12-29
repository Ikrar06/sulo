import Shared
import SwiftUI

/// The detail alone on an iPhone: papers on the sky, the facts on a sheet over it.
struct TaskDetailScreen: View {
    let model: TaskListModel
    let id: String
    let onMissing: (String) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var picking = false
    @State private var replacing: TaskFile?
    @State private var sheet: DetailSheet?
    @State private var asked: TaskAction?
    /// Removed only once this page is gone, so it never stands empty while it slides away.
    @State private var removing = false
    @State private var covered = false

    /// From the status bar's lower edge to the sheet, and how far the sky goes on behind it.
    private let skyBelowBar: CGFloat = 271
    private let skyBehindSheet: CGFloat = 152

    var body: some View {
        if let task = model.detail(id) {
            let parts = DetailBlocks(model: model, task: task, wide: false, sheet: $sheet, picking: $picking, replacing: $replacing, onMissing: onMissing)
            GeometryReader { space in
                let sheetTop = space.safeAreaInsets.top + skyBelowBar
                ScrollView {
                    ZStack(alignment: .top) {
                        Sky(shape: .tall).frame(height: sheetTop + skyBehindSheet)
                        Papers(kind: task.files.first?.kind).frame(height: sheetTop)
                        page(task, parts).coversSky(space.safeAreaInsets.top, $covered).padding(.top, sheetTop)
                    }
                }
                .scrollDismissesKeyboard(.interactively)
                .ignoresSafeArea(edges: .top)
            }
            .background(Palette.page)
            .background(SwipeBack())
            .overlay(alignment: .top) {
                PageBar(title: task.name, more: Texts.shared.MORE, covered: covered, onBack: { dismiss() }, onMore: { sheet = .menu })
            }
            // What was taken back or removed is said here, where it happened. Undoing a tick stays with the list.
            .overlay(alignment: .bottom) { NoticeBar(words: model.state.canUndo ? "" : model.state.notice, onUndo: nil).padding(20) }
            .modifier(DetailSheets(model: model, task: task, wide: false, sheet: $sheet, asked: $asked, onRemove: {
                removing = true
                dismiss()
            }, onSikola: parts.toSikola))
            .modifier(Submitting(submit: model.submit, taskId: id, picking: $picking, replacing: replacing, onSikola: parts.toSikola))
            .modifier(HandsIn(model: model, taskId: id, go: parts.handIn))
            .onDisappear { if removing { model.removeOwn(id) } }
        }
    }

    private func page(_ task: TaskDetail, _ parts: DetailBlocks) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            VStack(alignment: .leading, spacing: 0) {
                Facts(task: task)
                parts.given
                parts.mine
                parts.note
                parts.explanation
            }
            .padding(.horizontal, 2)
            Group {
                if task.main == .onlyTick {
                    SoftButton(label: Texts.shared.tick(done: task.done)) { model.toggle(task.id) }
                } else {
                    parts.mainButton
                    PlainButton(label: parts.lastLabel, action: parts.last).padding(.top, 4)
                }
            }
            .padding(.top, task.main == .onlyTick ? 26 : 0)
        }
        .padding(.horizontal, 22)
        .padding(.top, 26)
        .padding(.bottom, 12)
        .frame(maxWidth: .infinity, minHeight: skyBehindSheet, alignment: .topLeading)
        .background(Palette.page, in: .rect(topLeadingRadius: 36, topTrailingRadius: 36, style: .continuous))
        .sensoryFeedback(.impact(weight: .light), trigger: task.done)
    }
}

/// The iPad's right panel: no sky of its own, the actions right under the facts, the rest in two columns.
struct TaskDetailPanel: View {
    let model: TaskListModel
    let id: String
    let onRemoved: () -> Void
    let onMissing: (String) -> Void
    @State private var sheet: DetailSheet?
    @State private var asked: TaskAction?
    @State private var menu = false
    @State private var picking = false
    @State private var replacing: TaskFile?
    @State private var picked: TaskAction?

    var body: some View {
        if let task = model.detail(id) {
            let parts = DetailBlocks(model: model, task: task, wide: true, sheet: $sheet, picking: $picking, replacing: $replacing, onMissing: onMissing)
            GeometryReader { space in
                let inside = space.size.width - 2 * DetailPanel.shared.EDGE
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        Facts(task: task, besideName: 60)
                        actions(task, parts, inside).padding(.top, 21)
                        if hasMine(task), inside >= DetailPanel.shared.TWO_COLUMNS { columns(task, parts, inside) } else { stacked(parts) }
                    }
                    .padding(.horizontal, 32)
                    .padding(.vertical, 24)
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .scrollDismissesKeyboard(.interactively)
            }
            .background(Palette.page)
            .overlay(alignment: .topTrailing) { more(task).padding(.top, 24).padding(.trailing, 32) }
            .modifier(DetailSheets(model: model, task: task, wide: true, sheet: $sheet, asked: $asked, onRemove: {
                onRemoved()
                model.removeOwn(id)
            }, onSikola: parts.toSikola))
            .modifier(Submitting(submit: model.submit, taskId: id, picking: $picking, replacing: replacing, onSikola: parts.toSikola))
            .modifier(HandsIn(model: model, taskId: id, go: parts.handIn))
            .sensoryFeedback(.impact(weight: .light), trigger: task.done)
        }
    }

    /// A finished task has nothing of the student's own to put in the second column.
    private func hasMine(_ task: TaskDetail) -> Bool {
        task.personalDue != nil || task.reminder != nil || task.showsSteps || !task.explanation.isEmpty
    }

    /// Two equal columns, each right under its own button. A file with "Ganti" and a cross needs more room for its name.
    private func columns(_ task: TaskDetail, _ parts: DetailBlocks, _ inside: CGFloat) -> some View {
        let first = task.canRemoveFile ? (inside - DetailPanel.shared.GAP) * 0.574 : DetailPanel.shared.column(inside: inside)
        return HStack(alignment: .top, spacing: DetailPanel.shared.GAP) {
            VStack(alignment: .leading, spacing: 0) { parts.given; parts.note }.frame(width: first, alignment: .leading)
            VStack(alignment: .leading, spacing: 0) { parts.mine; parts.explanation }.frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(.top, 2)
    }

    @ViewBuilder
    private func stacked(_ parts: DetailBlocks) -> some View {
        parts.given
        parts.mine
        parts.note
        parts.explanation
    }

    /// The menu hangs from its button; what it was asked waits until it has closed.
    private func more(_ task: TaskDetail) -> some View {
        RoundButton(icon: "more", label: Texts.shared.MORE) { menu = true }
            .popover(isPresented: $menu, arrowEdge: .top) {
                MenuRows(task: task, wide: true) {
                    picked = $0
                    menu = false
                }
                .padding(.horizontal, 24)
                .padding(.vertical, 18)
                .frame(width: 388)
                .presentationBackground(Palette.sheet)
                .onDisappear {
                    asked = picked
                    picked = nil
                }
            }
    }

    /// Beside each other where every word fits, else under one another; always as wide as the cards below.
    private func actions(_ task: TaskDetail, _ parts: DetailBlocks, _ inside: CGFloat) -> some View {
        let count: Int32 = (task.main == .onlyTick ? 1 : 2) + (task.main == .finish || task.canAddFile ? 1 : 0)
        let panel = DetailPanel.shared
        let row = panel.beside(inside: inside, buttons: count) ? AnyLayout(HStackLayout(spacing: panel.GAP)) : AnyLayout(VStackLayout(spacing: panel.STACKED_GAP))
        return row {
            parts.mainButton
            SoftButton(label: parts.lastLabel, action: parts.last)
        }
    }
}

/// The blocks of a detail; the page and the panel only put them in a different order.
/// "Kumpulkan" on a notification, not before the lock is open.
private struct HandsIn: ViewModifier {
    let model: TaskListModel
    let taskId: String
    let go: () -> Void

    func body(content: Content) -> some View {
        content.onChange(of: model.handsIn == taskId && model.lock.state.shows == .open, initial: true) { _, isAsked in
            guard isAsked else { return }
            model.handsIn = nil
            go()
        }
    }
}

@MainActor
struct DetailBlocks {
    let model: TaskListModel
    let task: TaskDetail
    let wide: Bool
    @Binding var sheet: DetailSheet?
    @Binding var picking: Bool
    @Binding var replacing: TaskFile?
    let onMissing: (String) -> Void

    func handIn() {
        let samples = model.submit.sample(more: false)
        replacing = nil
        if samples.isEmpty { picking = true } else { model.submit.pick(task.id, samples) }
    }

    func toSikola() {
        guard let url = URL(string: task.link), !task.link.isEmpty else { return onMissing(Texts.shared.OPEN_SIKOLA) }
        UIApplication.shared.open(url)
    }

    /// From SIKOLA: the grade, the instructions and the files.
    @ViewBuilder var given: some View {
        if let grade = task.grade { GradeCard(grade: grade) }
        Instructions(task: task, wide: wide)
        ForEach(Array(task.files.enumerated()), id: \.offset) { i, file in
            FileLine(title: i == 0 ? Texts.shared.ATTACHMENT : nil, file: file, line: Texts.shared.saved(file: file, wide: wide)) {}
        }
        ForEach(Array(task.handedInFiles.enumerated()), id: \.offset) { i, file in
            FileLine(title: i == 0 ? task.filesTitle : nil, file: file, line: Texts.shared.size(file: file)) { if task.canChange { changes(file) } }
        }
        if task.grade != nil { CommentLine(action: toSikola) }
    }

    /// "Ganti", and a cross where others stay.
    private func changes(_ file: TaskFile) -> some View {
        // The words end where the column does, not the ground around them that is pressed.
        HStack(spacing: 0) {
            ChangeEnd(says: TakeBackTexts.shared.replace(file: file)) { replace(file) }
            if task.canRemoveFile { CrossEnd(says: TakeBackTexts.shared.remove(file: file)) { model.submit.removeHandedIn(task.id, file) } }
        }
        .padding(.trailing, -12)
    }

    private func replace(_ file: TaskFile) {
        let samples = model.submit.sample(more: false)
        guard samples.isEmpty else { return model.submit.replace(task.id, file, samples) }
        replacing = file
        picking = true
    }

    /// The student's own: deadline, reminder, steps.
    @ViewBuilder var mine: some View {
        if let card = task.personalDue { CardSection(title: Texts.shared.PERSONAL_DUE, card: card) { sheet = .personalDue } }
        if let card = task.reminder { CardSection(title: Texts.shared.REMINDER, card: card) { sheet = .snooze } }
        if task.showsSteps { Steps(model: model, task: task) }
    }

    @ViewBuilder var note: some View {
        if task.showsNote { NoteField(saved: task.note) { model.setNote(task.id, $0) } }
    }

    @ViewBuilder var explanation: some View {
        if !task.explanation.isEmpty {
            Text(task.explanation).font(Face.emptyHint).lineSpacing(3).foregroundStyle(Palette.muted).padding(.top, 18)
        }
    }

    @ViewBuilder var mainButton: some View {
        let label = Texts.shared.main(action: task.main)
        switch task.main {
        case .submit: EmberButton(label: label, action: handIn).padding(.top, wide ? 0 : 26)
        case .finish:
            let gap: CGFloat = wide ? 0 : 26
            EmberButton(label: label) { model.submit.finish(task.id) }.padding(.top, gap)
        case .handInOnSikola: EmberButton(label: label, icon: "external", action: toSikola).padding(.top, wide ? 0 : 26)
        case .openOnSikola: SoftButton(label: label, icon: "external", action: toSikola).padding(.top, wide ? 0 : 26)
        default: EmptyView()
        }
        if task.main == .finish || task.canAddFile {
            SoftButton(label: SubmitTexts.shared.ADD, icon: "add", action: handIn).padding(.top, wide ? 0 : 10)
        }
    }

    /// A tick cannot undo what SIKOLA holds; taking it back can.
    var lastLabel: String { task.canChange ? TakeBackTexts.shared.OPEN : Texts.shared.tick(done: task.done) }
    func last() { if task.canChange { model.submit.askTakeBack(task.id) } else { model.toggle(task.id) } }
}
