import Shared
import SwiftUI

/// Every change counts at once, so "Selesai" only closes.
struct CourseSettingsSheet: View {
    let model: CourseModel
    let id: String
    let onSikola: () -> Void
    @Environment(\.dismiss) private var dismiss
    /// What is typed keeps its spaces here; the store tidies its own copy.
    @State private var nickname: String

    init(model: CourseModel, id: String, onSikola: @escaping () -> Void) {
        self.model = model
        self.id = id
        self.onSikola = onSikola
        _nickname = State(initialValue: model.settings(id)?.nickname ?? "")
    }

    var body: some View {
        let texts = CourseTexts.shared
        SheetBody(title: texts.SETTINGS) {
            if let course = model.settings(id) {
                VStack(alignment: .leading, spacing: 16) {
                    VStack(alignment: .leading, spacing: 6) {
                        Labelled(label: texts.NICKNAME) { field(course) }
                        if !course.nickname.isEmpty { Text("Di SIKOLA: \(course.name)").font(Face.caption).foregroundStyle(Palette.muted).lineLimit(2) }
                    }
                    Labelled(label: texts.COLOR) { swatches(course) }
                }
                Toggle(isOn: Binding(get: { course.followed }, set: { model.follow(id, $0) })) {
                    RowWords(title: texts.FOLLOW, line: texts.FOLLOW_HINT)
                }
                .toggleStyle(SuloSwitch())
                .padding(.top, 14)
                SoftButton(label: texts.FINISHED, ground: Palette.sheetCard) { dismiss() }.padding(.top, 16)
                PlainButton(label: Texts.shared.OPEN_SIKOLA) {
                    onSikola()
                    dismiss()
                }
                .padding(.top, 4)
            }
        }
    }

    private func field(_ course: CourseSettings) -> some View {
        TextField(CourseTexts.shared.NICKNAME, text: $nickname, prompt: Text(course.name).foregroundStyle(Palette.muted))
            .accessibilityLabel(CourseTexts.shared.NICKNAME)
            .font(Face.input)
            .foregroundStyle(Palette.text)
            .tint(Palette.text)
            .submitLabel(.done)
            .padding(.trailing, 16)
            .fieldGround()
            .onChange(of: nickname) { _, next in
                nickname = String(next.prefix(Int(Limits.shared.TITLE)))
                model.rename(id, nickname)
            }
    }

    private func swatches(_ course: CourseSettings) -> some View {
        LazyVGrid(columns: [GridItem(.adaptive(minimum: 48, maximum: 48), spacing: 12)], alignment: .leading, spacing: 10) {
            swatch(nil, chosen: course.color == nil)
            ForEach(CourseColor.entries, id: \.self) { swatch($0, chosen: $0 == course.color) }
        }
        .sensoryFeedback(.selection, trigger: course.color)
    }

    private func swatch(_ color: CourseColor?, chosen: Bool) -> some View {
        Button { model.recolor(id, color) } label: {
            ZStack {
                if let color { Palette.tile(color) } else { Palette.sheetCard }
                if chosen {
                    Image("check").resizable().frame(width: 20, height: 20).foregroundStyle(color == nil ? Palette.text : .white)
                } else if color == nil {
                    Text(CourseTexts.shared.COLOR_AUTO).font(Face.ringNumber).foregroundStyle(Palette.text)
                }
            }
            .frame(width: 48, height: 48)
            .clipShape(.rect(cornerRadius: 15, style: .continuous))
        }
        .buttonStyle(PressStyle())
        .accessibilityLabel(CourseTexts.shared.color(color: color))
        .accessibilityAddTraits(chosen ? .isSelected : [])
    }
}
