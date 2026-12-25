import Shared
import SwiftUI

/// "Tambah tugas" when `id` is nil, "Ubah tugas" otherwise.
struct OwnTaskSheet: View {
    let model: TaskListModel
    let id: String?
    var onRemove: () -> Void = {}
    @Environment(\.dismiss) private var dismiss
    @State private var title: String
    @State private var course: String
    @State private var due: Int64?
    @State private var asking = false

    init(model: TaskListModel, id: String?, onRemove: @escaping () -> Void = {}) {
        self.model = model
        self.id = id
        self.onRemove = onRemove
        let start = model.draft(id)
        _title = State(initialValue: start.title)
        _course = State(initialValue: start.course)
        _due = State(initialValue: start.dueAt?.int64Value)
    }

    private var draft: OwnTaskDraft { OwnTaskDraft(title: title, course: course, dueAt: due.map { KotlinLong(value: $0) }) }

    var body: some View {
        let texts = Texts.shared
        SheetBody(title: id == nil ? texts.ADD_TASK : texts.EDIT_TASK) {
            VStack(alignment: .leading, spacing: 16) {
                Labelled(label: texts.TITLE) {
                    TextField(texts.TITLE, text: $title, prompt: Text(texts.TITLE_EXAMPLE).foregroundStyle(Palette.muted))
                        .accessibilityLabel(texts.TITLE)
                        .font(Face.input)
                        .foregroundStyle(Palette.text)
                        .tint(Palette.text)
                        .submitLabel(.done)
                        .padding(.trailing, 16)
                        .fieldGround()
                        .onChange(of: title) { _, next in title = String(next.prefix(Int(Limits.shared.TITLE))) }
                }
                Labelled(label: texts.COURSE) { courseMenu }
                DueFields(due: $due)
                Text(texts.ownHint(wide: onPad)).font(Face.emptyHint).lineSpacing(3).foregroundStyle(Palette.muted)
            }
            EmberButton(label: texts.SAVE) {
                model.saveOwn(id, draft)
                dismiss()
            }
            .disabled(!draft.ready)
            .padding(.top, 16)
            if id != nil { PlainButton(label: texts.REMOVE_TASK, color: Palette.late) { asking = true }.padding(.top, 6) }
            PlainButton(label: texts.CANCEL) { dismiss() }.padding(.top, 4)
        }
        .alert(texts.REMOVE_QUESTION, isPresented: $asking) {
            Button(texts.REMOVE_TASK, role: .destructive) {
                onRemove()
                dismiss()
            }
            Button(texts.CANCEL, role: .cancel) {}
        } message: {
            Text(texts.REMOVE_HINT)
        }
    }

    private var courseMenu: some View {
        // A course that is no longer followed stays choosable for the task that has it.
        let known = model.courses()
        let all = course.isEmpty || known.contains(course) ? known : known + [course]
        return Menu {
            Picker(Texts.shared.COURSE, selection: $course) {
                Text(Texts.shared.NO_COURSE).tag("")
                ForEach(all, id: \.self) { Text($0).tag($0) }
            }
        } label: {
            HStack(spacing: 12) {
                Text(course.isEmpty ? Texts.shared.NO_COURSE : course).font(Face.input).foregroundStyle(Palette.text).lineLimit(2)
                    .multilineTextAlignment(.leading)
                Spacer(minLength: 0)
                Image("down").resizable().frame(width: 20, height: 20).foregroundStyle(Palette.muted)
            }
            .padding(.trailing, 16)
            .fieldGround()
            .contentShape(.rect)
        }
        .accessibilityLabel("\(Texts.shared.COURSE), \(course.isEmpty ? Texts.shared.NO_COURSE : course)")
    }
}
