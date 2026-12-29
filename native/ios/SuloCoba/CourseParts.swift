import Shared
import SwiftUI

/// Square at one corner only, like the folded sheet of Sulo's icons.
/// The initials only decorate: the whole name always stands beside them, so VoiceOver skips them.
struct CourseTile: View {
    let initials: String
    let color: CourseColor
    private let shape = UnevenRoundedRectangle(topLeadingRadius: 15, bottomLeadingRadius: 15, bottomTrailingRadius: 15, topTrailingRadius: 5, style: .continuous)

    var body: some View {
        Text(initials).font(Face.tile).foregroundStyle(.white)
            .frame(width: 42, height: 42)
            .background(Palette.tile(color), in: shape)
            .topLight(shape, 0.5, 1.5)
            .shade(shape, Palette.shade, 0.5, y: 8, blur: 14, spread: -7)
            .accessibilityHidden(true)
    }
}

/// The quiet tile of a course that is not followed.
struct PlainTile: View {
    let initials: String

    var body: some View {
        Text(initials).font(Face.tilePlain).foregroundStyle(Palette.muted)
            .frame(width: 42, height: 42)
            .background(Palette.card, in: .rect(cornerRadius: 13))
            .accessibilityHidden(true)
    }
}

struct PercentRing: View {
    let id: String
    let percent: Int

    var body: some View {
        ZStack {
            Circle().inset(by: 2.5).stroke(Palette.track, lineWidth: 5)
            FillOnce("ring \(id)") { fill in
                Circle().inset(by: 2.5).trim(from: 0, to: fill * CGFloat(min(max(percent, 0), 100)) / 100)
                    .stroke(Palette.point, lineWidth: 5)
                    .rotationEffect(.degrees(-90))
            }
            Text("\(percent)").font(Face.ringNumber).foregroundStyle(Palette.text)
        }
        .frame(width: 44, height: 44)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Presensi \(percent) persen")
    }
}

/// A small word in a pill: "Baru", "Tersimpan", "Hadir".
struct Mark: View {
    let label: String
    let ground: Color
    let ink: Color
    var ticked = false

    var body: some View {
        HStack(spacing: 5) {
            if ticked { Image("check").resizable().frame(width: 14, height: 14).accessibilityHidden(true) }
            Text(label).font(Face.mark).lineLimit(1)
        }
        .foregroundStyle(ink)
        .padding(.horizontal, 11)
        .frame(minHeight: 29)
        .background(ground, in: .capsule)
        .fixedSize(horizontal: true, vertical: false)
    }
}

extension MeetingStatus {
    /// Ground and ink of the pill.
    var mark: (ground: Color, ink: Color) {
        switch self {
        case .present: (Palette.goodGround, Palette.goodInk)
        case .late: (Palette.lateGround, Palette.lateInk)
        case .absent: (Palette.badGround, Palette.badInk)
        case .excused: (Palette.card, Palette.link)
        default: (Palette.card, Palette.muted)
        }
    }

    /// One piece of the attendance bar. Its words stand in the legend under it.
    var piece: Color {
        switch self {
        case .present: Palette.present
        case .late: Palette.lateMeeting
        case .absent: Palette.absent
        case .excused: Palette.point
        default: Palette.ring
        }
    }
}

/// The switch as drawn, a little larger than the system's own; the words beside it belong to the touch area.
struct SuloSwitch: ToggleStyle {
    /// Only the switch itself: its words stand beside it and lead somewhere of their own.
    var bare = false

    func makeBody(configuration: Configuration) -> some View {
        Button { configuration.isOn.toggle() } label: {
            HStack(spacing: 13) {
                if !bare { configuration.label.frame(maxWidth: .infinity, alignment: .leading) }
                Capsule().fill(configuration.isOn ? Palette.tick : Palette.switchOff)
                    .frame(width: 52, height: 32)
                    .overlay(alignment: configuration.isOn ? .trailing : .leading) {
                        Circle().fill(.white).frame(width: 26, height: 26).padding(3)
                            .shadow(color: Color(red: 10 / 255, green: 30 / 255, blue: 70 / 255).opacity(0.3), radius: 2.5, y: 2)
                    }
            }
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .animation(.snappy(duration: 0.2), value: configuration.isOn)
        .sensoryFeedback(.selection, trigger: configuration.isOn)
        .accessibilityRepresentation { Toggle(isOn: configuration.$isOn) { configuration.label } }
    }
}

/// A heading with a quiet word at its end.
struct SectionLine: View {
    let title: String
    var end = ""

    var body: some View {
        HStack(spacing: 12) {
            Text(title).font(Face.section).tracking(-0.4).foregroundStyle(Palette.text).fixedSize(horizontal: false, vertical: true).accessibilityAddTraits(.isHeader)
            Spacer(minLength: 0)
            if !end.isEmpty { Text(end).font(Face.timeDone).foregroundStyle(Palette.muted).multilineTextAlignment(.trailing).fixedSize(horizontal: false, vertical: true) }
        }
    }
}

/// Two lines of a row: the name, and what there is to know about it.
struct RowWords: View {
    let title: String
    let line: String
    var lines = 2

    var body: some View {
        VStack(alignment: .leading, spacing: 1) {
            Text(title).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text).lineLimit(lines)
            if !line.isEmpty { Text(line).font(Face.caption).foregroundStyle(Palette.muted).lineLimit(lines) }
        }
        .multilineTextAlignment(.leading)
        .padding(.vertical, 8)
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// `courseId`: the course whose page they stand on; empty in the list, where the class going on is meant.
struct ScanButtons: View {
    var courseId = ""
    @Environment(ScanModel.self) private var scan
    @Environment(\.dynamicTypeSize) private var size

    var body: some View {
        let row = size.large ? AnyLayout(VStackLayout(spacing: 10)) : AnyLayout(HStackLayout(spacing: 10))
        row {
            button(CourseTexts.shared.SCAN, "scan") { scan.scan(courseId) }
            button(CourseTexts.shared.CODE, "code") { scan.code(courseId) }
        }
        .fixedSize(horizontal: false, vertical: true)
    }

    private func button(_ label: String, _ icon: String, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 8) {
                Image(icon).resizable().frame(width: 20, height: 20).accessibilityHidden(true)
                Text(label).font(Face.small).tracking(-0.2)
            }
            .foregroundStyle(Palette.text)
            .padding(8)
            .frame(maxWidth: .infinity, minHeight: 55, maxHeight: .infinity)
            .background(Palette.card, in: .rect(cornerRadius: 26))
        }
        .buttonStyle(PressStyle())
    }
}

/// The large words where a list or a tab has nothing to show.
struct EmptyWords<Action: View>: View {
    let art: String
    let title: String
    let hint: String
    /// Narrower where the last line would hold a word or two alone.
    var hintWidth: CGFloat = 300
    @ViewBuilder let action: Action

    var body: some View {
        VStack(spacing: 8) {
            Image(art).resizable().frame(width: 92, height: 92).accessibilityHidden(true)
            Text(title).font(Face.emptyTitle).tracking(-0.7).foregroundStyle(Palette.text).accessibilityAddTraits(.isHeader)
            Text(hint).font(Face.emptyHint).lineSpacing(3).foregroundStyle(Palette.muted).frame(maxWidth: hintWidth)
            action
        }
        .multilineTextAlignment(.center)
        .frame(maxWidth: 300)
    }
}

extension FileKind {
    var icon: String {
        switch self {
        case .pdf: "file"
        case .slides: "file-slides"
        case .spreadsheet: "file-spreadsheet"
        case .document: "file-document"
        case .picture: "file-picture"
        default: "file-other"
        }
    }
}
