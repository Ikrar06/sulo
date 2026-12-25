import Shared
import SwiftUI
import UIKit

private var motion: CelebrationMotion { CelebrationMotion.shared }

/// Which sky it is: the hour, the shape of the window, and the look of the phone.
struct Way: Equatable {
    let hour: SkyMood
    let wide: Bool
    let dark: Bool

    /// From this width on the pictures are the wide ones.
    static let wideFrom: CGFloat = 600
    /// And from here on a picture and its words stand side by side.
    static let halvesFrom: CGFloat = 1000

    private var name: String {
        switch hour {
        case .morning: "Morning"
        case .noon: "Noon"
        case .afternoon: "Afternoon"
        default: "Night"
        }
    }

    var sky: String {
        guard wide, hour == .noon else { return "Sky" + shape + name }
        return dark ? "SkyTopWideNoonDark" : "SkyWideNoon"
    }

    /// Under it on the way up: a deck of cloud, and the sky the files set off from.
    var under: [String] { ["Deck" + shape + name, "Start" + shape + name] }

    private var shape: String { wide ? "Wide" : "Full" }

    func picture(_ name: String) -> UIImage {
        UIImage(named: name, in: nil, compatibleWith: UITraitCollection(userInterfaceStyle: dark ? .dark : .light)) ?? UIImage()
    }
}

/// Large pictures, kept only while they are seen.
@MainActor
final class WayPictures {
    private var way: Way?
    private var sky = UIImage()
    private var under: [UIImage] = []

    /// While the files are being sent: read only at the landing, they would hold up its first frames.
    func load(_ way: Way) async {
        guard self.way != way else { return }
        var ready: [UIImage] = []
        for name in [way.sky] + way.under {
            let picture = way.picture(name)
            ready.append(await picture.byPreparingForDisplay() ?? picture)
        }
        guard !Task.isCancelled else { return }
        self.way = way
        sky = ready[0]
        under = Array(ready.dropFirst())
    }

    /// The highest first. `rises`: the two below it are needed too.
    func pictures(_ way: Way, rises: Bool) -> [UIImage] {
        if self.way != way {
            self.way = way
            sky = way.picture(way.sky)
            under = []
        }
        if !rises { under = [] } else if under.isEmpty { under = way.under.map(way.picture) }
        return [sky] + under
    }

    func empty() {
        way = nil
        sky = UIImage()
        under = []
    }
}

/// Who tells how far the way up has come.
@MainActor
protocol ClimbClock: AnyObject {
    /// A moment of `CelebrationMotion`.
    var climb: Double { get }
    /// The world still comes down.
    var rises: Bool { get }
    /// How much of the sky shows.
    var shown: Double { get }
    /// Something went out of sight at the top and leaves a glint there.
    var glints: Bool { get }
}

extension StageClock: ClimbClock {
    var climb: Double { ms }
    var shown: Double { rises ? motion.sky(ms: ms) : 1 }
    var glints: Bool { true }
}

/// The sky, the way up to it, the wind, and the glint the files leave where they went out of sight.
struct SkyClimb: View {
    let clock: any ClimbClock
    let pictures: WayPictures
    let way: Way
    let size: CGSize
    let top: CGFloat

    var body: some View {
        let rises = clock.rises
        // Once it has come down it is one still picture.
        let ms = rises ? clock.climb : motion.REST_MS
        ZStack(alignment: .topLeading) {
            SkyStrip(pictures: pictures.pictures(way, rises: rises), tops: motion.skies(ms: ms).map(\.doubleValue), size: size)
            if rises { Wind(clock: clock, top: top) }
        }
        .frame(width: size.width, height: size.height, alignment: .topLeading)
        .clipped()
        .opacity(clock.shown)
        .accessibilityHidden(true)
        .allowsHitTesting(false)
    }

}

/// The highest picture fills the screen with its middle once it has come down; the others hang on under its foot.
struct SkyStrip: View {
    let pictures: [UIImage]
    let tops: [Double]
    let size: CGSize

    var body: some View {
        let sky = pictures[0].size
        let fit = max(size.width / max(1, sky.width), size.height / max(1, sky.height))
        let wide = sky.width * fit
        let tall = sky.height * fit
        ZStack(alignment: .topLeading) {
            ForEach(Array(pictures.enumerated()), id: \.offset) { i, picture in
                Image(uiImage: picture).resizable()
                    // One more than it is high, or a join would show as a line now and then.
                    .frame(width: wide, height: tall + 1)
                    .offset(x: (size.width - wide) / 2, y: (size.height - tall) / 2 + tops[i] * tall)
            }
        }
    }
}

private struct Wind: View {
    let clock: any ClimbClock
    let top: CGFloat

    var body: some View {
        let ms = clock.climb
        let glints = clock.glints
        Canvas { context, size in
            for wind in TakeOff.shared.wind(ms: ms) {
                let x = wind.x * size.width
                let from = wind.y * size.height
                let long = wind.length * size.height
                let half = 2.6 * (0.5 + wind.strength)
                // To a point at both ends, widest where it is going.
                let streak = Path {
                    $0.move(to: CGPoint(x: x, y: from))
                    $0.addQuadCurve(to: CGPoint(x: x, y: from + long), control: CGPoint(x: x + half, y: from + long * 0.75))
                    $0.addQuadCurve(to: CGPoint(x: x, y: from), control: CGPoint(x: x - half, y: from + long * 0.75))
                }
                context.fill(streak, with: .color(.white.opacity(0.85 * wind.strength)))
            }
            guard glints else { return }
            let glint = Spark(x: 0, y: 0, size: 64 * TakeOff.shared.glint(ms: ms), turn: TakeOff.shared.glintTurn(ms: ms), shown: 1, tone: .white)
            context.stars([glint], origin: CGPoint(x: size.width / 2 + 14, y: top + 44), unit: 1)
        }
    }
}

/// The files on their way out of the sheet and into the sky, over everything else, stars falling from them.
struct FlyingFiles: View {
    let clock: StageClock
    let files: [TaskFile]
    /// The middle of each file's icon in the sheet, by its place in the list.
    let icons: [Int: CGPoint]
    let size: CGSize
    let scale: CGFloat
    private var off: TakeOff { TakeOff.shared }

    var body: some View {
        let ms = clock.ms
        ZStack(alignment: .topLeading) {
            Canvas { context, size in
                context.stars(off.sparks(ms: ms, height: size.height / scale), origin: CGPoint(x: size.width / 2, y: 0), unit: scale)
            }
            // The first one last, so that it is over the others.
            ForEach(Array(files.enumerated()).reversed(), id: \.offset) { i, file in fly(i, file, ms) }
        }
        .frame(width: size.width, height: size.height)
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }

    private func fly(_ i: Int, _ file: TaskFile, _ ms: Double) -> some View {
        let count = Int32(files.count)
        let now = off.file(i: Int32(i), count: count, ms: ms, height: size.height / scale)
        let taken = off.taken(i: Int32(i), ms: ms)
        // Laid out at its largest, so it is drawn sharp.
        let large = off.FILE_SCALE * now.size * scale
        let grown = (1 + (large - 1) * taken) / large
        // On its way from its own line in the sheet to where it flies.
        let there = CGPoint(x: size.width / 2 + now.x * scale, y: now.y * scale)
        let from = icons[i] ?? there
        return Image(file.look.icon).resizable().frame(width: 44 * large, height: 44 * large)
            .shadow(color: Palette.shade.opacity(0.24), radius: 5 * large, y: 5 * large)
            .scaleEffect(x: grown * (1 - 0.7 * now.stretch), y: grown * (1 + now.stretch))
            .rotationEffect(.degrees(now.tilt))
            .position(x: from.x + (there.x - from.x) * taken, y: from.y + (there.y - from.y) * taken)
    }
}
