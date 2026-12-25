import Shared
import SwiftUI

/// One course on an iPhone: name and class on the sky, the four tabs on a sheet over it.
struct CourseScreen: View {
    let model: TaskListModel
    let id: String
    /// What it opens on, when something led straight there.
    var first = CourseTab.materials
    let onTask: (String) -> Void
    let onMissing: (String) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var setting = false
    @State private var covered = false

    /// How much of the sky lies behind the sheet's round corners.
    private let round: CGFloat = 34

    var body: some View {
        if let course = model.study.detail(id) {
            GeometryReader { space in
                ScrollView {
                    VStack(spacing: 0) {
                        CourseHead(course: course)
                            .padding(.horizontal, 24)
                            .padding(.top, space.safeAreaInsets.top + 82)
                            .padding(.bottom, 10 + round)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .onSky()
                            .background { Sky(shape: .tall) }
                        page(course).coversSky(space.safeAreaInsets.top, $covered).padding(.top, -round)
                    }
                }
                .ignoresSafeArea(edges: .top)
            }
            .background(Palette.page)
            .background(SwipeBack())
            .overlay(alignment: .top) {
                PageBar(title: course.name, more: CourseTexts.shared.SETTINGS, covered: covered, onBack: { dismiss() }, onMore: { setting = true })
            }
            .overlay(alignment: .bottom) { CourseNotice(model: model).padding(.horizontal, 22).padding(.bottom, 14) }
            .modifier(CourseAsks(model: model.study, course: course, setting: $setting, onMissing: onMissing))
        }
    }

    private func page(_ course: CourseDetail) -> some View {
        let shape = UnevenRoundedRectangle(topLeadingRadius: round, topTrailingRadius: round, style: .continuous)
        return CourseBody(model: model, course: course, first: first, onTask: onTask, onMissing: onMissing)
            .padding(.horizontal, 22)
            .padding(.top, 20)
            .padding(.bottom, 24)
            .background(Palette.page, in: shape)
            .shade(shape, Palette.pageShade, 0.4, y: -18, blur: 40, spread: -22)
    }
}

/// The iPad's right panel: no sky of its own.
struct CoursePanel: View {
    let model: TaskListModel
    let id: String
    var first = CourseTab.materials
    let onTask: (String) -> Void
    let onMissing: (String) -> Void
    @State private var setting = false

    var body: some View {
        if let course = model.study.detail(id) {
            ScrollView {
                VStack(alignment: .leading, spacing: 26) {
                    CourseHead(course: course).padding(.trailing, 60)
                    CourseBody(model: model, course: course, first: first, onTask: onTask, onMissing: onMissing)
                }
                .padding(.horizontal, 32)
                .padding(.top, 31)
                .padding(.bottom, 24)
            }
            .background(Palette.page)
            .overlay(alignment: .topTrailing) {
                RoundButton(icon: "more", label: CourseTexts.shared.SETTINGS) { setting = true }.padding(.top, 24).padding(.trailing, 32)
            }
            .overlay(alignment: .bottom) { CourseNotice(model: model).padding(20) }
            .modifier(CourseAsks(model: model.study, course: course, setting: $setting, onMissing: onMissing))
        }
    }
}

private struct CourseHead: View {
    let course: CourseDetail

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            let long = CutMiddleKt.isLongTitle(name: course.name)
            Text(course.name).font(long ? Face.title : Face.course).tracking(long ? -1.1 : -2).lineSpacing(long ? 0 : -8)
                // Figma sets the line as tall as the letters; the font asks for 8 points more.
                .padding(.vertical, long ? 0 : -4)
                .accessibilityAddTraits(.isHeader)
            if !course.line.isEmpty { Text(course.line).font(Face.courseLine).padding(.top, 8) }
            if !course.lecturer.isEmpty { Text(course.lecturer).font(Face.fact).opacity(0.85).padding(.top, 2) }
        }
        .foregroundStyle(Palette.text)
    }
}

/// One message at a time: a ticked task's can be undone, so it goes first.
private struct CourseNotice: View {
    let model: TaskListModel

    var body: some View {
        let list = model.state
        NoticeBar(words: list.notice.isEmpty ? model.study.state.notice : list.notice, onUndo: list.canUndo ? { model.undo() } : nil)
    }
}

/// The settings sheet, and the question before a large file.
private struct CourseAsks: ViewModifier {
    let model: CourseModel
    let course: CourseDetail
    @Binding var setting: Bool
    let onMissing: (String) -> Void
    /// Opened only once the sheet is gone: an alert cannot appear over a sheet that is leaving.
    @State private var toSikola = false

    func body(content: Content) -> some View {
        let question = model.state.question
        content
            .sheet(isPresented: $setting, onDismiss: {
                guard toSikola else { return }
                toSikola = false
                openOnSikola(course.link, onMissing)
            }) {
                CourseSettingsSheet(model: model, id: course.id) { toSikola = true }
            }
            .alert(question?.title ?? "", isPresented: Binding(get: { model.state.question != nil }, set: { _ in })) {
                Button(CourseTexts.shared.SAVE_ANYWAY) { model.confirmSave() }
                Button(Texts.shared.CANCEL, role: .cancel) { model.dismissQuestion() }
            } message: {
                Text(question?.hint ?? "")
            }
    }
}
