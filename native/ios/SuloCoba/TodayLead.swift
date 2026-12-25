import Shared
import SwiftUI

extension TodayIcon {
    var art: String {
        switch self {
        case .attendance: "attendance-glass"
        case .material: "material-glass"
        case .task: "tasks-glass"
        case .clock: "clock-glass"
        case .calendar: "calendar-glass"
        case .survey: "survey-glass"
        case .activity: "activity-glass"
        case .grade: "grade-glass"
        case .sulo: "mascot"
        case .app: "app-tile"
        default: "notice-glass"
        }
    }
}

extension DynamicTypeSize {
    /// From here on two buttons no longer fit side by side.
    var large: Bool { self >= .xxxLarge }
}

/// `scale`: an iPad draws all of this a quarter larger.
struct HeroWords: View {
    let hero: Hero
    let scale: CGFloat

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: 7 * scale) {
                if hero.progress != nil {
                    Circle().fill(Palette.live).frame(width: 9 * scale, height: 9 * scale)
                        .padding(4 * scale)
                        .background(Palette.live.opacity(0.22), in: .circle)
                }
                Text(hero.chip).font(Face.of(14.5 * scale, .semibold, .subheadline)).foregroundStyle(Palette.text)
            }
            .padding(.horizontal, 12 * scale)
            .frame(minHeight: 32 * scale)
            .background(Palette.glass, in: .capsule)
            .overlay { Capsule().strokeBorder(.white.opacity(0.4), lineWidth: 1) }
            Text(hero.title).font(Face.of(43 * scale, .semibold, .largeTitle)).tracking(-2.2 * scale).foregroundStyle(Palette.text)
                .lineLimit(2).minimumScaleFactor(0.8)
                .fixedSize(horizontal: false, vertical: true)
                .padding(.top, 8 * scale)
                .accessibilityAddTraits(.isHeader)
            if !hero.line.isEmpty {
                Text(hero.line).font(Face.of(17 * scale, .medium, .body)).foregroundStyle(Palette.text).lineLimit(2).padding(.top, 2 * scale)
            }
            if let progress = hero.progress { ClassBar(progress: CGFloat(progress.floatValue), from: hero.from, left: hero.left, scale: scale) }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

private struct ClassBar: View {
    let progress: CGFloat
    let from: String
    let left: String
    let scale: CGFloat
    @Environment(\.dynamicTypeSize) private var size

    var body: some View {
        VStack(spacing: 7 * scale) {
            // The words under it say the same, so VoiceOver skips the bar.
            GeometryReader { space in
                Capsule().fill(Palette.skyTrack)
                // In the ink of the words: white on a bright sky could hardly be seen.
                Capsule().fill(Palette.text).frame(width: max(space.size.height, space.size.width * progress))
            }
            .frame(height: 8 * scale)
            .accessibilityHidden(true)
            HStack {
                // In large letters only what is left fits; the start is known by now.
                if !size.large {
                    Text(from)
                    Spacer(minLength: 8)
                }
                Text(left).frame(maxWidth: size.large ? .infinity : nil, alignment: .leading)
            }
            .font(Face.of(14.5 * scale, .semibold, .subheadline))
            .foregroundStyle(Palette.text)
        }
        .padding(.top, 16 * scale)
    }
}

struct HeroCard: View {
    let card: TodayCard
    let calls: TodayCalls
    let scale: CGFloat
    @Environment(\.dynamicTypeSize) private var size

    var body: some View {
        if let open = card.open { Button { calls.press(open) } label: { whole }.buttonStyle(PressStyle()) } else { whole }
    }

    private var whole: some View {
        let shape = RoundedRectangle(cornerRadius: 28 * scale, style: .continuous)
        return VStack(alignment: .leading, spacing: 13 * scale) {
            HStack(spacing: 13 * scale) {
                Image(card.icon.art).resizable().scaledToFit().frame(width: 46 * scale, height: 46 * scale).accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 1) {
                    Text(card.title).font(Face.of(17 * scale, .semibold, .body)).tracking(-0.3).foregroundStyle(Palette.text).lineLimit(2)
                    if !card.line.isEmpty { Text(card.line).font(Face.of(14.5 * scale, .medium, .subheadline)).foregroundStyle(Palette.cardHint).lineLimit(2) }
                }
                Spacer(minLength: 0)
                if card.open != nil { Image("next").resizable().frame(width: 18 * scale, height: 18 * scale).foregroundStyle(Palette.text).padding(.trailing, 4 * scale) }
            }
            .accessibilityElement(children: .combine)
            if let button = card.notice {
                if button.main {
                    EmberButton(label: button.label, scale: scale, height: 50) { calls.press(button) }
                } else {
                    SoftButton(label: button.label, ground: Palette.softGlass, scale: scale, height: 50) { calls.press(button) }
                }
            }
            if let main = card.main {
                let row = size.large ? AnyLayout(VStackLayout(spacing: 9 * scale)) : AnyLayout(HStackLayout(spacing: 9 * scale))
                row {
                    EmberButton(label: main.label, icon: main.action == .scan ? "scan" : nil, scale: scale, height: 50) { calls.press(main) }
                    if let other = card.other { SoftButton(label: other.label, ground: Palette.softGlass, scale: scale, height: 50) { calls.press(other) } }
                }
            }
        }
        .padding(14 * scale)
        .background(Palette.cardGlass, in: shape)
        .background(.ultraThinMaterial.opacity(0.35), in: shape)
        .overlay { shape.strokeBorder(Palette.momentLine, lineWidth: 1) }
    }
}

/// The words and the card while nothing has been read yet.
struct LeadBones: View {
    let edge: CGFloat
    var scale: CGFloat = 1

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Group {
                bone(150, 32)
                bone(262, 34).padding(.top, 16 * scale)
                bone(92, 13).padding(.top, 14 * scale)
            }
            .padding(.horizontal, edge)
            VStack(alignment: .leading, spacing: 13 * scale) {
                HStack(spacing: 13 * scale) {
                    bone(46, 46, 14)
                    VStack(alignment: .leading, spacing: 8 * scale) {
                        bone(164, 13)
                        bone(196, 11)
                    }
                }
                HStack(spacing: 9 * scale) {
                    bone(150, 50)
                    bone(150, 50)
                }
            }
            .padding(14 * scale)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Palette.cardGlass, in: .rect(cornerRadius: 28 * scale))
            .padding(.horizontal, max(edge - 8, 0))
            .padding(.top, 27 * scale)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityHidden(true)
    }

    private func bone(_ width: CGFloat, _ height: CGFloat, _ radius: CGFloat? = nil) -> Bone {
        Bone(width: width * scale, height: height * scale, tone: Palette.boneSky, light: Palette.boneSkyLight, radius: radius.map { $0 * scale })
    }
}
