import Shared
import SwiftUI

/// Narrower than this, the second sheet goes under the first.
private let twoSheetsFrom: CGFloat = 900
private let round: CGFloat = 32

/// The whole space under the iPad's tabs: the grades on one sheet, what can be done with them on another.
struct StudyBeside: View {
    let model: StudyModel
    let onBack: () -> Void
    let onMissing: (String) -> Void
    @State private var sheet: StudySheet?
    private var state: StudyState { model.state }
    private var loading: Bool { state.shows == .loading }

    var body: some View {
        VStack(spacing: 11) {
            titleLine.onSky()
            if state.shows == .noneYet {
                NoGradesWords { onMissing(StudyTexts.shared.OPEN_NEOSIA) }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .background(Palette.page, in: .rect(cornerRadius: round, style: .continuous))
            } else {
                GeometryReader { space in
                    if space.size.width >= twoSheetsFrom { sideBySide } else { stacked }
                }
            }
        }
        .modifier(StudySheets(model: model, sheet: $sheet))
    }

    private var titleLine: some View {
        HStack(spacing: 12) {
            GlassButton(icon: "back", label: "Kembali", action: onBack)
            VStack(alignment: .leading, spacing: 0) {
                Text(StudyTexts.shared.TITLE).font(Face.pageTitle).tracking(-1.1).accessibilityAddTraits(.isHeader)
                if !state.count.isEmpty { Text(state.count).font(Face.timeDone) }
            }
            .foregroundStyle(Palette.text)
            .frame(maxWidth: .infinity, alignment: .leading)
            if state.shows == .ready {
                GlassButton(icon: state.covered ? "hide" : "show", label: state.covered ? StudyTexts.shared.SHOW : StudyTexts.shared.HIDE, action: model.toggle)
            }
        }
        .padding(.horizontal, 12)
        .frame(minHeight: 65)
    }

    private var sideBySide: some View {
        HStack(spacing: 16) {
            ScrollView { grades.padding(28) }.background(Palette.page).clipShape(.rect(cornerRadius: round, style: .continuous))
            ScrollView {
                Arriving(loading: loading) { SideBones() } content: {
                    VStack(alignment: .leading, spacing: 26) {
                        simulation
                        plan
                    }
                }
                .padding(.horizontal, 18).padding(.vertical, 22)
            }
            .frame(width: 326)
            .background(Palette.page)
            .clipShape(.rect(cornerRadius: round, style: .continuous))
        }
    }

    private var stacked: some View {
        ScrollView {
            VStack(spacing: 16) {
                grades.padding(28).background(Palette.page, in: .rect(cornerRadius: round, style: .continuous))
                if !loading {
                    HStack(alignment: .top, spacing: 34) {
                        simulation.frame(maxWidth: .infinity)
                        plan.frame(maxWidth: .infinity)
                    }
                    .padding(.horizontal, 28).padding(.vertical, 24)
                    .background(Palette.page, in: .rect(cornerRadius: round, style: .continuous))
                }
            }
        }
        .clipShape(.rect(cornerRadius: round, style: .continuous))
    }

    private var grades: some View {
        Arriving(loading: loading) { StudyBones() } content: {
            VStack(alignment: .leading, spacing: 24) {
                VStack(alignment: .leading, spacing: 0) {
                    summary.padding(.bottom, state.covered ? 18 : 6)
                    GradeChart(state: state, wide: true, onChoose: model.choose, onShow: model.toggle)
                    if !state.chartNote.isEmpty { Text(state.chartNote).font(Face.caption).foregroundStyle(Palette.muted).padding(.top, 10) }
                }
                if let open = state.open { GradesOf(semester: open, columns: 2) }
                if let loose = state.loose { GradesOf(semester: loose, columns: 2) }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private var summary: some View {
        HStack(alignment: .bottom, spacing: 28) {
            VStack(alignment: .leading, spacing: 2) {
                Text(StudyTexts.shared.GPA).font(Face.caption).foregroundStyle(Palette.muted)
                GradeHero(value: state.average, spoken: state.spokenAverage)
            }
            Spacer(minLength: 0)
            if !state.left.isEmpty {
                VStack(alignment: .trailing, spacing: 3) {
                    Text(state.left).font(Face.caption).foregroundStyle(Palette.text)
                    if !state.leftMore.isEmpty { Text(state.leftMore).font(Face.axis).foregroundStyle(Palette.muted) }
                }
                .padding(.bottom, 6)
            }
            VStack(alignment: .trailing, spacing: 9) {
                Text(state.credits).font(Face.caption).foregroundStyle(Palette.text)
                // The words above it say the same.
                GeometryReader { space in
                    Capsule().fill(Palette.track)
                    if state.creditShare > 0 { Capsule().fill(Palette.radio).frame(width: max(space.size.height, space.size.width * CGFloat(state.creditShare))) }
                }
                .frame(height: 6.6)
                .accessibilityHidden(true)
            }
            .frame(width: 200)
            .padding(.bottom, 6)
        }
    }

    private var simulation: some View {
        VStack(alignment: .leading, spacing: 0) {
            SectionLine(title: StudyTexts.shared.SIMULATION, end: state.simulation.credits)
            Text(StudyTexts.shared.SIMULATION_HINT).font(Face.caption).foregroundStyle(Palette.muted).padding(.top, 2).padding(.bottom, 6)
            SimulatedCourses(model: model, wide: true)
            EstimateBox(simulation: state.simulation).padding(.vertical, 10)
            Text(state.simulation.note).font(Face.dayName).foregroundStyle(Palette.muted).fixedSize(horizontal: false, vertical: true)
        }
    }

    private var plan: some View {
        VStack(alignment: .leading, spacing: 0) {
            if let mkpk = state.mkpk { MkpkView(part: mkpk, adviser: state.adviser, wide: true) { sheet = .offers } }
            SourceLines(source: state.source) { onMissing(StudyTexts.shared.OPEN_NEOSIA) }
            SectionLine(title: StudyTexts.shared.IMPROVABLE, end: state.improvableCount).padding(.top, 10).padding(.bottom, 4)
            ImprovableRows(state: state, onShow: model.toggle)
        }
    }
}
