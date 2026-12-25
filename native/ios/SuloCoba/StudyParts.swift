import Shared
import SwiftUI

/// The large number on the sky, or three dots as tall as it.
struct GradeHero: View {
    let value: String
    let spoken: String

    var body: some View {
        Text(value.isEmpty ? " " : value).font(Face.gradeHero).tracking(-3).foregroundStyle(Palette.text).lineLimit(1)
            // Figma sets the line as tall as the letters; the font asks for 13 points more.
            .padding(.vertical, -6.5)
            .overlay(alignment: .leading) { if value.isEmpty { Dots(count: 3, size: 12, gap: 8.4, ink: Palette.text) } }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(spoken)
    }
}

extension View {
    /// A hairline under a row, but not under the last one.
    func ruled(_ on: Bool) -> some View {
        overlay(alignment: .bottom) { if on { Rectangle().fill(Palette.rule).frame(height: 1) } }
    }
}

/// One semester's courses, in two columns on an iPad.
struct GradesOf: View {
    let semester: SemesterGrades
    var columns = 1

    var body: some View {
        let half = max((semester.rows.count + columns - 1) / columns, 1)
        VStack(alignment: .leading, spacing: 4) {
            SectionLine(title: semester.title, end: columns == 1 ? semester.line : semester.count)
            HStack(alignment: .top, spacing: 34) {
                ForEach(Array(stride(from: 0, to: semester.rows.count, by: half)), id: \.self) { from in
                    let rows = Array(semester.rows[from ..< min(from + half, semester.rows.count)])
                    VStack(spacing: 0) {
                        ForEach(rows, id: \.id) { GradeRow(row: $0, last: $0.id == rows.last?.id) }
                    }
                    .frame(maxWidth: .infinity)
                }
            }
        }
    }
}

private struct GradeRow: View {
    let row: CourseGrade
    let last: Bool

    var body: some View {
        let ink = row.counted ? Palette.text : Palette.muted
        HStack(spacing: 0) {
            VStack(alignment: .leading, spacing: 0) {
                Text(row.name).font(Face.input).foregroundStyle(ink).lineLimit(2)
                if !row.note.isEmpty { Text(row.note).font(Face.caption).foregroundStyle(Palette.muted) }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            Text(row.credits).font(Face.timeDone).foregroundStyle(Palette.muted).lineLimit(1).fixedSize().padding(.leading, 12)
            Text(row.letter.isEmpty ? " " : row.letter).font(Face.heading).foregroundStyle(ink).lineLimit(1)
                .frame(width: 44, alignment: .trailing)
                .overlay(alignment: .trailing) { if row.letter.isEmpty { Dots(count: 2, size: 6, gap: 4.2, ink: ink) } }
        }
        .padding(.vertical, 8)
        .frame(minHeight: 46)
        .ruled(!last)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(row.spoken)
    }
}

struct MkpkView: View {
    let part: MkpkPart
    let adviser: String
    /// On an iPad the ring already says SKS, and a narrow sheet has no room to say it on every line.
    var wide = false
    let onOffers: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            SectionLine(title: StudyTexts.shared.MKPK, end: part.load)
            HStack(spacing: wide ? 18 : 22) {
                CreditRing(part: part)
                VStack(spacing: 0) {
                    ForEach(part.lines, id: \.label) { line in
                        ValueLine(label: line.label, value: wide ? line.value.split(separator: " ").first.map(String.init) ?? line.value : line.value, tall: false)
                    }
                }
            }
            .padding(.top, 14).padding(.bottom, 8)
            if !part.offered.isEmpty {
                Button(action: onOffers) {
                    HStack(spacing: 8) {
                        Text(StudyTexts.shared.OFFERED).font(Face.fact).foregroundStyle(Palette.muted).frame(maxWidth: .infinity, alignment: .leading)
                        Text(part.offered).font(Face.small).foregroundStyle(Palette.text)
                        Onward()
                    }
                    .frame(minHeight: 48)
                    .contentShape(.rect)
                }
                .buttonStyle(.plain)
            }
            if !adviser.isEmpty { ValueLine(label: StudyTexts.shared.ADVISER, value: adviser, tall: true) }
        }
    }
}

/// The quiet arrow at the end of a row that opens something.
struct Onward: View {
    var body: some View { Image("next").resizable().frame(width: 16, height: 16).foregroundStyle(Palette.muted).accessibilityHidden(true) }
}

private struct ValueLine: View {
    let label: String
    let value: String
    let tall: Bool

    var body: some View {
        HStack(spacing: 12) {
            // A number keeps its own width; a long name takes what its label leaves.
            if tall {
                Text(label).font(Face.fact).foregroundStyle(Palette.muted).fixedSize()
                Text(value).font(Face.small).foregroundStyle(Palette.text).lineLimit(2).multilineTextAlignment(.trailing).frame(maxWidth: .infinity, alignment: .trailing)
            } else {
                Text(label).font(Face.fact).foregroundStyle(Palette.muted).fixedSize(horizontal: false, vertical: true).frame(maxWidth: .infinity, alignment: .leading)
                Text(value).font(Face.cardTitle).tracking(-0.3).foregroundStyle(Palette.text).lineLimit(1).fixedSize()
            }
        }
        .frame(minHeight: tall ? 42 : 29)
        .accessibilityElement(children: .combine)
    }
}

private struct CreditRing: View {
    let part: MkpkPart

    var body: some View {
        ZStack {
            Circle().inset(by: 5).stroke(Palette.track, lineWidth: 10)
            FillOnce("mkpk") { fill in
                Circle().inset(by: 5).trim(from: 0, to: fill * CGFloat(part.share)).stroke(Palette.point, lineWidth: 10).rotationEffect(.degrees(-90))
            }
            VStack(spacing: 0) {
                Text(part.done).font(Face.ringValue).tracking(-1.2).foregroundStyle(Palette.text).padding(.vertical, -3)
                Text(StudyTexts.shared.CREDITS).font(Face.ringUnit).foregroundStyle(Palette.muted)
            }
        }
        .frame(width: 104, height: 104)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(part.done) SKS di transkrip, \(part.load)")
    }
}

/// Where it comes from and whom to ask, with the way to a newer reading right under it.
struct SourceLines: View {
    let source: String
    let onUpdate: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(source).font(Face.caption).lineSpacing(2).foregroundStyle(Palette.muted).fixedSize(horizontal: false, vertical: true).padding(.top, 8)
            Button(action: onUpdate) { Text(StudyTexts.shared.UPDATE).font(Face.small).foregroundStyle(Palette.link).frame(minHeight: 48).contentShape(.rect) }
                .buttonStyle(.plain)
        }
    }
}

struct ToolRow: View {
    let art: String
    let title: String
    let hint: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 13) {
                Image(art).resizable().frame(width: 46, height: 46).accessibilityHidden(true)
                TwoLines(title: title, hint: hint).frame(maxWidth: .infinity, alignment: .leading)
                Onward()
            }
            .frame(minHeight: 66)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
    }
}

/// The page's own shape while the grades are read from the phone.
struct StudyBones: View {
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            bone(150, 13).padding(.vertical, 5)
            bone(1200, 200, 22).padding(.top, 22)
            HStack(spacing: 8) { ForEach(0 ..< 4, id: \.self) { _ in bone(400, 68, 18) } }.padding(.top, 14).padding(.bottom, 24)
            ForEach([150, 118, 176, 132, 160], id: \.self) { width in
                HStack {
                    bone(CGFloat(width), 12)
                    Spacer()
                    bone(62, 12)
                }
                .frame(height: 46)
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(StudyTexts.shared.LOADING)
    }

}

/// The second sheet on an iPad, silent because the first one already says it is loading.
struct SideBones: View {
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            bone(118, 13).padding(.vertical, 5).padding(.bottom, 14)
            ForEach([112, 138, 90, 126], id: \.self) { width in
                HStack {
                    bone(CGFloat(width), 12)
                    Spacer()
                    Bone(width: 95, height: 44, tone: Palette.bone, light: Palette.boneLight)
                }
                .frame(height: 52)
            }
            bone(1200, 52, 26).padding(.top, 10)
        }
        .accessibilityHidden(true)
    }
}

@MainActor private func bone(_ width: CGFloat, _ height: CGFloat, _ radius: CGFloat? = nil) -> some View {
    Bone(width: width, height: height, tone: Palette.bone, light: Palette.boneLight, radius: radius, gives: radius != nil)
}
