import Shared
import SwiftUI

/// What the IPK would become. Nothing chosen here is kept.
struct SimulationScreen: View {
    let model: StudyModel

    var body: some View {
        let simulation = model.state.simulation
        let texts = StudyTexts.shared
        UnderTallSky(title: texts.SIMULATION, hidden: model.state.covered, onEye: model.toggle) {
            Text(texts.SIMULATED).font(Face.courseLine).accessibilityAddTraits(.isHeader)
            GradeHero(value: simulation.average, spoken: "\(texts.SIMULATED) \(simulation.average.isEmpty ? "disembunyikan" : simulation.average)")
            if !simulation.change.isEmpty { Text(simulation.change).font(Face.courseLine).padding(.top, 8) }
        } sheet: {
            SectionLine(title: texts.THIS_SEMESTER, end: simulation.credits).padding(.bottom, 2)
            SimulatedCourses(model: model, wide: false)
            Text(simulation.note).font(Face.caption).lineSpacing(2).foregroundStyle(Palette.muted).fixedSize(horizontal: false, vertical: true).padding(.top, 14)
        }
    }
}

/// The courses with their letters, and the ways to change the list.
struct SimulatedCourses: View {
    let model: StudyModel
    let wide: Bool
    @State private var picking: String?
    @State private var adding = false

    var body: some View {
        let simulation = model.state.simulation
        VStack(spacing: 0) {
            ForEach(simulation.courses, id: \.id) { course in row(course, last: course.id == simulation.courses.last?.id) }
            SoftButton(label: StudyTexts.shared.ADD, icon: "add", height: 52) { adding = true }.padding(.top, 10)
            if simulation.changed { PlainButton(label: StudyTexts.shared.RESET, action: model.reset).padding(.top, 4) }
        }
        .sheet(isPresented: Binding(get: { picking != nil }, set: { if !$0 { picking = nil } })) {
            if let course = simulation.courses.first(where: { $0.id == picking }) { LetterSheet(model: model, course: course) }
        }
        .sheet(isPresented: $adding) { AddCourseSheet(model: model) }
    }

    private func row(_ course: SimulatedCourse, last: Bool) -> some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 2) {
                Text(course.name).font(wide ? Face.body : Face.row).tracking(wide ? 0 : -0.3).foregroundStyle(Palette.text).lineLimit(2)
                if !wide { Text(course.credits).font(Face.caption).foregroundStyle(Palette.muted) }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            Button { picking = course.id } label: {
                HStack(spacing: 8) {
                    Text(course.letter ?? StudyTexts.shared.CHOOSE).font(course.letter == nil ? Face.timeDone : Face.button)
                        .foregroundStyle(course.letter == nil ? Palette.muted : Palette.text)
                    Image("down").resizable().frame(width: 16, height: 16).foregroundStyle(Palette.text)
                }
                .lineLimit(1).fixedSize()
                .padding(.leading, 18).padding(.trailing, 14)
                .frame(minWidth: 95, minHeight: 44)
                .background(Palette.card, in: .capsule)
            }
            .buttonStyle(PressStyle())
            .accessibilityLabel(StudyTexts.shared.choose(course: course))
        }
        .padding(.vertical, 4)
        .frame(minHeight: wide ? 52 : 64)
        .ruled(!last && !wide)
    }
}

/// The iPad's result under the courses.
struct EstimateBox: View {
    let simulation: SimulationState

    var body: some View {
        HStack {
            VStack(alignment: .leading, spacing: 0) {
                Text(StudyTexts.shared.ESTIMATE).font(Face.fact)
                if !simulation.change.isEmpty { Text(simulation.change).font(Face.dayName) }
            }
            .foregroundStyle(Palette.muted)
            Spacer(minLength: 8)
            Text(simulation.average.isEmpty ? " " : simulation.average).font(Face.estimate).tracking(-0.7).foregroundStyle(Palette.text).lineLimit(1)
                .overlay(alignment: .trailing) { if simulation.average.isEmpty { Dots(count: 3, size: 8, gap: 5, ink: Palette.text) } }
        }
        .padding(.horizontal, 16).padding(.vertical, 8)
        .frame(minHeight: 53)
        .background(Palette.card, in: .rect(cornerRadius: 20, style: .continuous))
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(StudyTexts.shared.ESTIMATE) \(simulation.average.isEmpty ? "disembunyikan" : simulation.average). \(simulation.change)")
    }
}
