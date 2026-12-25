import Shared
import SwiftUI

enum StudySheet: String, Identifiable {
    case improvable, offers
    var id: String { rawValue }
}

struct StudySheets: ViewModifier {
    let model: StudyModel
    @Binding var sheet: StudySheet?

    func body(content: Content) -> some View {
        content.sheet(item: $sheet) { sheet in
            SheetBody(title: sheet == .offers ? StudyTexts.shared.OFFERED : StudyTexts.shared.IMPROVABLE) {
                if sheet == .offers { offers } else { ImprovableRows(state: model.state, onShow: model.toggle) }
                PlainButton(label: StudyTexts.shared.CLOSE) { self.sheet = nil }.padding(.top, 6)
            }
        }
    }

    private var offers: some View {
        let rows = model.state.mkpk?.offers ?? []
        return ForEach(Array(rows.enumerated()), id: \.offset) { i, row in
            HStack(spacing: 12) {
                Text(row.label).font(Face.input).foregroundStyle(Palette.text).lineLimit(2).frame(maxWidth: .infinity, alignment: .leading)
                Text(row.value).font(Face.timeDone).foregroundStyle(Palette.muted).lineLimit(1).fixedSize()
            }
            .padding(.vertical, 8)
            .frame(minHeight: 46)
            .ruled(i < rows.count - 1)
            .accessibilityElement(children: .combine)
        }
    }
}

/// Covered like the letters themselves: being on this list says enough.
struct ImprovableRows: View {
    let state: StudyState
    let onShow: () -> Void

    var body: some View {
        if state.covered {
            VStack(alignment: .leading, spacing: 14) {
                Text(StudyTexts.shared.COVERED_HINT).font(Face.body).foregroundStyle(Palette.body)
                ShowButton(action: onShow)
            }
        } else if state.improvable.isEmpty {
            Text(StudyTexts.shared.IMPROVABLE_NONE).font(Face.body).foregroundStyle(Palette.body)
        } else {
            VStack(alignment: .leading, spacing: 0) {
                ForEach(state.improvable, id: \.id) { row in
                    HStack(spacing: 12) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(row.name).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text).lineLimit(2)
                            Text(row.credits).font(Face.caption).foregroundStyle(Palette.muted)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        Text(row.letter).font(Face.heading).foregroundStyle(Palette.text)
                    }
                    .padding(.vertical, 8)
                    .frame(minHeight: 58)
                    .ruled(row.id != state.improvable.last?.id)
                    .accessibilityElement(children: .combine)
                }
                Text(StudyTexts.shared.IMPROVABLE_NOTE).font(Face.caption).foregroundStyle(Palette.muted).padding(.top, 10)
            }
        }
    }
}

struct LetterSheet: View {
    let model: StudyModel
    let course: SimulatedCourse
    @Environment(\.dismiss) private var dismiss
    @State private var letter: String?

    init(model: StudyModel, course: SimulatedCourse) {
        self.model = model
        self.course = course
        _letter = State(initialValue: course.letter)
    }

    var body: some View {
        SheetBody(title: course.name) {
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 9), count: 3), spacing: 8) {
                ForEach(StudyTexts.shared.letters, id: \.self) { item in
                    let on = item == letter
                    Button { letter = item } label: {
                        Text(item).font(Face.button).foregroundStyle(on ? Palette.onChosen : Palette.text)
                            .frame(maxWidth: .infinity, minHeight: 52)
                            .background(on ? Palette.chosen : Palette.sheetCard, in: .capsule)
                            .contentShape(.capsule)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(StudyTexts.shared.spoken(letter: item))
                    .accessibilityAddTraits(on ? .isSelected : [])
                }
            }
            EmberButton(label: StudyTexts.shared.USE) {
                if let letter { model.grade(course.id, letter) }
                dismiss()
            }
            .disabled(letter == nil)
            .padding(.top, 18)
            PlainButton(label: StudyTexts.shared.REMOVE) {
                dismiss()
                model.remove(course.id)
            }
            .padding(.top, 4)
        }
        .sensoryFeedback(.selection, trigger: letter)
    }
}

/// A course that is not on the list yet, or one from the transcript a second time.
struct AddCourseSheet: View {
    let model: StudyModel
    @Environment(\.dismiss) private var dismiss
    @State private var name = ""
    @State private var credits = 3

    var body: some View {
        let texts = StudyTexts.shared
        let repeats = model.state.simulation.repeats
        SheetBody(title: texts.ADD) {
            VStack(alignment: .leading, spacing: 16) {
                Labelled(label: texts.NAME) {
                    TextField(texts.NAME, text: $name, prompt: Text(""))
                        .accessibilityLabel(texts.NAME)
                        .font(Face.input).foregroundStyle(Palette.text).tint(Palette.text)
                        .textInputAutocapitalization(.words)
                        .submitLabel(.done)
                        .padding(.trailing, 16)
                        .fieldGround()
                        .onChange(of: name) { _, next in name = String(next.prefix(Int(Limits.shared.TITLE))) }
                }
                Labelled(label: texts.HOW_MANY) {
                    Flow(spacing: 8) {
                        ForEach(texts.creditChoices.map(\.intValue), id: \.self) { number in Chip(name: "\(number)", on: number == credits) { credits = number } }
                    }
                }
            }
            EmberButton(label: texts.ADD_THIS) {
                model.add(name, credits)
                dismiss()
            }
            .padding(.top, 20)
            if !model.state.covered, !repeats.isEmpty {
                Text(texts.REPEAT).font(Face.time).foregroundStyle(Palette.text).padding(.top, 22)
                ForEach(repeats, id: \.id) { row in
                    Button {
                        model.again(row.id)
                        dismiss()
                    } label: {
                        HStack(spacing: 12) {
                            Text(row.name).font(Face.input).foregroundStyle(Palette.text).lineLimit(2).multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
                            Text(row.credits).font(Face.timeDone).foregroundStyle(Palette.muted).fixedSize()
                            Text(row.letter ?? "").font(Face.heading).foregroundStyle(Palette.text)
                        }
                        .padding(.vertical, 8)
                        .frame(minHeight: 54)
                        .contentShape(.rect)
                        .ruled(row.id != repeats.last?.id)
                    }
                    .buttonStyle(.plain)
                }
            }
            PlainButton(label: texts.CLOSE) { dismiss() }.padding(.top, 4)
        }
        .sensoryFeedback(.selection, trigger: credits)
    }
}
