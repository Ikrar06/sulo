import Shared
import SwiftUI

/// "Tidak dipantau": the courses left out, each with a switch to bring it back.
struct OthersScreen: View {
    let model: CourseModel

    var body: some View { HeadPage(title: CourseTexts.shared.OTHERS) { Others(model: model) } }
}

struct OthersPanel: View {
    let model: CourseModel

    var body: some View {
        SidePage { Others(model: model) }
    }
}

private struct Others: View {
    let model: CourseModel

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(CourseTexts.shared.OTHERS).font(Face.large).tracking(-2).foregroundStyle(Palette.text)
                .padding(.vertical, -4.5)
                .accessibilityAddTraits(.isHeader)
            Text(CourseTexts.shared.OTHERS_HINT).font(Face.emptyHint).lineSpacing(3).foregroundStyle(Palette.muted)
                .padding(.top, 12)
                .padding(.bottom, 10)
            ForEach(model.state.others, id: \.id) { course in
                Toggle(isOn: Binding(get: { course.followed }, set: { model.follow(course.id, $0) })) {
                    HStack(spacing: 13) {
                        PlainTile(initials: course.initials)
                        RowWords(title: course.name, line: course.line)
                    }
                }
                .toggleStyle(SuloSwitch())
                .frame(minHeight: 64)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .onAppear { model.openOthers() }
        .onDisappear { model.closeOthers() }
    }
}
