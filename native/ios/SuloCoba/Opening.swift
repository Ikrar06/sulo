import Observation
import Shared
import SwiftUI

/// Counts through `OpeningFilm`, once for every start of the app.
@MainActor
@Observable
final class OpeningClock: ClimbClock {
    let film: OpeningFilm
    private(set) var ms = 0.0
    /// Gone from the screen for good.
    private(set) var over = false
    /// The page under it may begin.
    private(set) var onHand = false
    private(set) var landed = false
    private(set) var leapt = false
    /// The phone's own clock still stands on the plain colour.
    private(set) var covers = true
    private(set) var rises: Bool
    @ObservationIgnored private var ticker: Ticker?
    /// How much is left of the launch screen's plain colour.
    private(set) var plain = 1.0
    @ObservationIgnored private var dawn: Ticker?
    @ObservationIgnored private var since = 0.0
    @ObservationIgnored private var quick = 0
    @ObservationIgnored private var waited = 0.0

    private static let longestFrame = 40.0
    private static let quickFrame = 26.0
    private static let longEnough = 500.0

    init(film: OpeningFilm) {
        self.film = film
        rises = !film.brief
    }

    var climb: Double { film.climb(ms: ms) }
    var shown: Double { 1 }
    var glints: Bool { false }

    /// The sky comes at once, however long the pages under it still take.
    func brighten(still: Bool) {
        guard !film.brief, dawn == nil, plain > 0 else { return }
        guard !still else { return clear(to: OpeningFilm.companion.PLAIN_MS) }
        let dawn = Ticker { [weak self] passed in
            guard let self else { return }
            clear(to: since + min(passed, Self.longestFrame) / Ticker.slowness)
        }
        self.dawn = dawn
        dawn.start()
    }

    private func clear(to next: Double) {
        since = next
        fade()
        guard since >= OpeningFilm.companion.PLAIN_MS else { return }
        dawn?.stop()
        dawn = nil
    }

    private func fade() {
        plain = film.plain(since: since, ms: ms)
        if covers, plain <= 0.5 { covers = false }
    }

    func run(still: Bool) {
        guard !over, ticker == nil else { return }
        guard !still else {
            Task {
                if !film.brief {
                    ms = film.standMs
                    try? await Task.sleep(for: .milliseconds(900))
                }
                end()
            }
            return
        }
        let ticker = Ticker { [weak self] in self?.beat($0) }
        self.ticker = ticker
        ticker.start()
    }

    /// A touch goes straight to the leap: what leads to the first page is still to be seen.
    func skip() {
        if ticker != nil, !film.brief, ms < film.leapMs - 200 { go(to: film.leapMs - 200) }
    }

    private func beat(_ passed: Double) {
        // The page under this is still being built, and nobody sees a picture that stands still wait. So it moves once frames come quickly.
        if quick < 2 {
            waited += passed
            quick = waited > Self.longEnough ? 2 : passed < Self.quickFrame ? quick + 1 : 0
            return
        }
        // A frame that takes too long slows it down rather than tearing a hole in it.
        go(to: ms + min(passed, Self.longestFrame) / Ticker.slowness)
    }

    private func go(to next: Double) {
        ms = next
        if plain > 0 { fade() }
        if !landed, ms >= film.landMs { landed = true }
        if !leapt, ms >= film.leapMs { leapt = true }
        if !onHand, ms >= film.handMs { onHand = true }
        if rises, !CelebrationMotion.shared.rises(ms: climb) { rises = false }
        if ms >= film.endMs { end() }
    }

    private func end() {
        ticker?.stop()
        ticker = nil
        dawn?.stop()
        dawn = nil
        ms = film.endMs
        (covers, rises, onHand, over) = (false, false, true, true)
    }
}

/// What the launch screen began with, carried on: its plain colour, which gives way to what comes after, and Sulo before it.
struct Opening: View {
    let clock: OpeningClock
    /// As the launch screen had it, whatever is chosen in Sulo.
    let phoneDark: Bool
    let hour: SkyMood
    @Environment(\.colorScheme) private var scheme
    @Environment(\.still) private var still
    @State private var sky = LowestSky()

    /// An iPad's logo stands larger.
    private static let wideLogo = 1.5

    var body: some View {
        if !clock.over {
            GeometryReader { space in
                let scale = min(space.size.width, space.size.height) >= Way.wideFrom ? Self.wideLogo : min(1, space.size.height / 420)
                let way = Way(hour: hour, wide: space.size.width >= Way.wideFrom, dark: scheme == .dark)
                let dark = hour == .night || scheme == .dark
                let ink = dark ? Color.white : Palette.nameInk
                ZStack(alignment: .bottom) {
                    if clock.film.ground(ms: clock.ms) {
                        SkyStrip(pictures: [sky.picture(way)], tops: [0], size: space.size)
                            .frame(width: space.size.width, height: space.size.height, alignment: .topLeading)
                            .clipped()
                    }
                    Color("opening").environment(\.colorScheme, phoneDark ? .dark : .light).opacity(clock.plain)
                    Canvas { context, size in draw(context, CGPoint(x: size.width / 2, y: size.height / 2), scale, ink) }
                    if !clock.film.brief {
                        Text(YouTexts.shared.UNOFFICIAL).font(Face.caption).foregroundStyle(ink).padding(.bottom, 46).opacity(clock.film.line(ms: clock.ms))
                    }
                }
            }
            .ignoresSafeArea()
            .onAppear { clock.brighten(still: still) }
            .contentShape(.rect)
            .gesture(DragGesture(minimumDistance: 0).onChanged { _ in clock.skip() })
            .accessibilityElement()
            .accessibilityLabel("Sulo")
            .sensoryFeedback(trigger: clock.landed) { _, _ in clock.film.brief ? nil : .impact(weight: .medium) }
            .sensoryFeedback(trigger: clock.leapt) { _, _ in clock.film.brief ? nil : .impact(weight: .light) }
        }
    }

    private func draw(_ context: GraphicsContext, _ middle: CGPoint, _ scale: CGFloat, _ ink: Color) {
        let (film, ms) = (clock.film, clock.ms)
        for (glyph, letter) in zip(Name.letters, film.letters(ms: ms)) where letter.shown > 0 {
            var at = context
            at.translateBy(x: middle.x + (glyph.place.x + letter.x) * scale, y: middle.y + (glyph.place.y + letter.y) * scale)
            at.rotate(by: .degrees(letter.turn))
            at.scaleBy(x: scale * letter.size, y: scale * letter.size)
            at.opacity = letter.shown
            at.fill(glyph.path, with: .color(ink), style: FillStyle(eoFill: true))
        }
        guard let mascot = film.mascot(ms: ms) else { return }
        let stands = film.standing(ms: ms, scale: scale)
        let foot = CGPoint(x: middle.x + stands.x + mascot.x * stands.size, y: middle.y + stands.y + mascot.y * stands.size)
        context.mascot(mascot, foot: foot, unit: stands.size)
    }
}

/// The picture the way up begins with.
@MainActor
private final class LowestSky {
    private var way: Way?
    private var held = UIImage()

    func picture(_ way: Way) -> UIImage {
        if self.way != way { (self.way, held) = (way, way.picture(way.under[1])) }
        return held
    }
}

@MainActor
private enum Name {
    static let letters: [(place: CGPoint, path: Path)] = Wordmark.shared.letters.map { glyph in
        var path = Path()
        for outline in glyph.outlines { path.addPath(GraphicsContext.curves(outline)) }
        return (CGPoint(x: CGFloat(glyph.x), y: CGFloat(glyph.y)), path)
    }
}
