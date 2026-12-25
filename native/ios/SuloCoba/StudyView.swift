import Shared
import SwiftUI

/// "Nilai dan studi" on an iPhone: the IPK on the sky, everything behind it on the sheet.
struct StudyScreen: View {
    let model: StudyModel
    let onSimulate: () -> Void
    let onMissing: (String) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var sheet: StudySheet?

    var body: some View {
        let state = model.state
        let texts = StudyTexts.shared
        if state.shows == .noneYet {
            NoGrades(onBack: { dismiss() }) { onMissing(texts.OPEN_NEOSIA) }
        } else {
            UnderTallSky(title: texts.TITLE, hidden: state.covered, onEye: model.toggle) {
                Text(texts.GPA).font(Face.courseLine).accessibilityAddTraits(.isHeader)
                GradeHero(value: state.average, spoken: state.spokenAverage)
                Arriving(loading: state.shows == .loading) {
                    VStack(alignment: .leading, spacing: 3) {
                        CountSkeleton(width: 168)
                        CountSkeleton(width: 204)
                    }
                } content: {
                    VStack(alignment: .leading, spacing: 0) {
                        Text(state.credits)
                        if !state.left.isEmpty { Text(state.left) }
                    }
                    .font(Face.courseLine)
                }
                .padding(.top, 8)
            } sheet: {
                Arriving(loading: state.shows == .loading) { StudyBones() } content: { page(state) }
            }
            .modifier(StudySheets(model: model, sheet: $sheet))
        }
    }

    private func page(_ state: StudyState) -> some View {
        let texts = StudyTexts.shared
        return VStack(alignment: .leading, spacing: 24) {
            VStack(alignment: .leading, spacing: 0) {
                SectionLine(title: texts.CHART, end: state.dated).padding(.bottom, state.covered ? 14 : 0)
                GradeChart(state: state, wide: false, onChoose: model.choose, onShow: model.toggle)
                if !state.chartNote.isEmpty { Text(state.chartNote).font(Face.caption).foregroundStyle(Palette.muted).padding(.top, 10) }
            }
            if let open = state.open { GradesOf(semester: open) }
            if let loose = state.loose { GradesOf(semester: loose) }
            VStack(alignment: .leading, spacing: 0) {
                if let mkpk = state.mkpk { MkpkView(part: mkpk, adviser: state.adviser) { sheet = .offers } }
                SourceLines(source: state.source) { onMissing(texts.OPEN_NEOSIA) }
            }
            VStack(alignment: .leading, spacing: 0) {
                SectionLine(title: texts.TOOLS).padding(.bottom, 4)
                ToolRow(art: "simulation-glass", title: texts.SIMULATION, hint: texts.SIMULATION_HINT, action: onSimulate)
                ToolRow(art: "improve-glass", title: texts.IMPROVABLE, hint: texts.IMPROVABLE_HINT) { sheet = .improvable }
            }
        }
    }
}

private struct NoGrades: View {
    let onBack: () -> Void
    let onOpen: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            SkyHead(gap: 14) {
                VStack(alignment: .leading, spacing: 14) {
                    GlassButton(icon: "back", label: "Kembali", action: onBack)
                    Text(StudyTexts.shared.TITLE).font(Face.large).tracking(-2).foregroundStyle(Palette.text).accessibilityAddTraits(.isHeader)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, 24)
                .padding(.top, -4)
            } controls: {}
            GeometryReader { space in
                ScrollView { NoGradesWords(onOpen: onOpen).padding(.bottom, 60).frame(maxWidth: .infinity, minHeight: space.size.height) }
                    .scrollBounceBehavior(.basedOnSize)
            }
        }
        .background(Palette.page)
        .background(SwipeBack())
    }
}

struct NoGradesWords: View {
    let onOpen: () -> Void

    var body: some View {
        EmptyWords(art: "grade-glass", title: StudyTexts.shared.NONE_TITLE, hint: StudyTexts.shared.NONE_HINT) {
            EmberButton(label: StudyTexts.shared.OPEN_NEOSIA, height: 47, action: onOpen).fixedSize().padding(.top, 4)
        }
    }
}

/// Words on a tall sky, back and the eye over it, and one sheet that slides over all of it.
struct UnderTallSky<Head: View, Sheet: View>: View {
    /// The sky's height below the status bar, however little stands on it.
    let least: CGFloat
    /// Of the sheet's words.
    let edge: CGFloat
    let bar: (_ covered: Bool, _ onBack: @escaping () -> Void) -> PageBar
    @ViewBuilder let head: Head
    @ViewBuilder let sheet: Sheet
    @Environment(\.dismiss) private var dismiss
    @State private var covered = false

    /// How much of the sky lies behind the sheet's round corners.
    private let round: CGFloat = 34

    var body: some View {
        let shape = UnevenRoundedRectangle(topLeadingRadius: round, topTrailingRadius: round, style: .continuous)
        GeometryReader { space in
            let inset = space.safeAreaInsets.top
            ScrollView {
                VStack(spacing: 0) {
                    VStack(alignment: .leading, spacing: 0) { head }
                        .foregroundStyle(Palette.text)
                        .padding(.horizontal, 24)
                        .padding(.top, inset + 68)
                        .padding(.bottom, 16 + round)
                        .frame(maxWidth: .infinity, minHeight: inset + least + round, alignment: .topLeading)
                        .onSky()
                        .background { Sky(shape: .tall) }
                    VStack(alignment: .leading, spacing: 0) { sheet }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, edge)
                        .padding(.top, 20)
                        .padding(.bottom, 24)
                        .background(Palette.page, in: shape)
                        .shade(shape, Palette.pageShade, 0.4, y: -18, blur: 40, spread: -22)
                        .coversSky(inset, $covered)
                        .padding(.top, -round)
                }
            }
            .ignoresSafeArea(edges: .top)
        }
        .background(Palette.page)
        .background(SwipeBack())
        .overlay(alignment: .top) {
            bar(covered) { dismiss() }
        }
    }
}

extension UnderTallSky {
    /// With the eye that covers and uncovers the grades.
    init(title: String, hidden: Bool, onEye: @escaping () -> Void, @ViewBuilder head: () -> Head, @ViewBuilder sheet: () -> Sheet) {
        self.init(least: 244, edge: 22, bar: { covered, onBack in
            PageBar(title: title, more: hidden ? StudyTexts.shared.SHOW : StudyTexts.shared.HIDE, icon: hidden ? "hide" : "show", covered: covered, onBack: onBack, onMore: onEye)
        }, head: head, sheet: sheet)
    }
}
