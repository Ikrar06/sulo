import Observation
import QuartzCore
import Shared
import SwiftUI

private var flight: ScanFlight { ScanFlight.shared }

/// From the taken code to "Presensi berhasil": the whole screen, under the sky of this hour. What happens when is told in
/// the core's `ScanFlight`; here it is only drawn.
struct ScanMomentView: View {
    let moment: ScanMoment
    let hour: SkyMood
    let pictures: WayPictures
    let sound: StageSound
    let onClose: () -> Void
    @State private var clock = FlightClock()
    /// What the card said while it waited, until it is out of sight.
    @State private var waited = ""
    @Environment(\.still) private var still
    @Environment(\.colorScheme) private var scheme

    /// The room it is drawn for, from the mascot's stars to the button.
    private let drawnHigh: CGFloat = 590

    var body: some View {
        GeometryReader { space in
            let size = space.size
            let edges = space.safeAreaInsets
            let full = CGSize(width: size.width + edges.leading + edges.trailing, height: size.height + edges.top + edges.bottom)
            let wide = full.width >= Way.wideFrom
            let scale = min(wide ? 1.28 : 1, size.height / drawnHigh)
            ZStack {
                // The camera's own dark until the sky has come: the page under both must not shine through.
                Palette.lensGround.ignoresSafeArea()
                SkyClimb(clock: clock, pictures: pictures, way: Way(hour: hour, wide: wide, dark: scheme == .dark), size: full, top: edges.top).ignoresSafeArea()
                Shaken(clock: clock, scale: scale).ignoresSafeArea()
                if clock.flying { skipping }
                // Apart from the sky: next to it they would be laid out over the whole screen as well.
                ZStack {
                    ZStack(alignment: .top) {
                        FlightArt(clock: clock, scale: scale, front: false)
                        MomentCard(moment: moment, waited: waited, wide: wide, clock: clock, screen: full.height, scale: scale)
                            .frame(width: min(size.width - 44, 346 * scale))
                            .padding(.top, 226 * scale)
                        FlightArt(clock: clock, scale: scale, front: true)
                    }
                    .padding(.bottom, 40)
                    .allowsHitTesting(!clock.flying)
                    if clock.landed { home(wide) }
                    if !moment.done { close }
                }
                .frame(width: size.width, height: size.height)
            }
            .frame(width: size.width, height: size.height)
        }
        // The night looks the same in light mode, so its card and words are the dark ones.
        .environment(\.colorScheme, hour == .night ? .dark : scheme)
        .accessibilityAddTraits(.isModal)
        .accessibilityAction(.escape, onClose)
        .onAppear {
            clock.start(still: still, sound: sound)
            waited = moment.title
            if moment.done { clock.answer() }
            UIAccessibility.post(notification: .screenChanged, argument: nil)
        }
        .onDisappear { clock.stop() }
        .onChange(of: moment.title) { _, title in
            if !moment.done { waited = title }
            UIAccessibility.post(notification: .announcement, argument: title)
        }
        .onChange(of: moment.done) { _, done in if done { clock.answer() } }
        .sensoryFeedback(.impact(weight: .light), trigger: clock.launched)
        .sensoryFeedback(.success, trigger: clock.landed)
        .sensoryFeedback(.impact(weight: .heavy), trigger: clock.stamped)
    }

    private var skipping: some View {
        Color.clear.contentShape(.rect).ignoresSafeArea()
            .gesture(DragGesture(minimumDistance: 0).onChanged { _ in clock.skip() })
            .accessibilityHidden(true)
    }

    private func home(_ wide: Bool) -> some View {
        EmberButton(label: ScanTexts.shared.DONE, action: onClose)
            .frame(maxWidth: 420)
            .padding(.horizontal, 22)
            .padding(.bottom, wide ? 24 : 12)
            .modifier(Appearing(clock: clock))
            .frame(maxHeight: .infinity, alignment: .bottom)
    }

    private var close: some View {
        Button(action: onClose) {
            Image("close").resizable().frame(width: 20, height: 20).foregroundStyle(.white)
                .frame(width: 44, height: 44).background(Palette.lensGlass, in: .circle).contentShape(.circle)
        }
        .buttonStyle(PressStyle())
        .accessibilityLabel(ScanTexts.shared.CLOSE)
        .padding(.leading, 24)
        .padding(.top, 6)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
    }
}

private struct Appearing: ViewModifier {
    let clock: FlightClock
    func body(content: Content) -> some View { content.opacity(flight.home(since: clock.since)) }
}

/// Stars that stay behind on the way up.
private struct Shaken: View {
    let clock: FlightClock
    let scale: CGFloat

    var body: some View {
        if clock.flying {
            let at = clock.climb
            Canvas { context, size in
                context.stars(TakeOff.shared.sparks(ms: at, height: size.height / scale), origin: CGPoint(x: size.width / 2, y: 0), unit: scale)
            }
            .allowsHitTesting(false)
            .accessibilityHidden(true)
        }
    }
}

/// What moves around the card: behind it the rings, the embers and the far squares; before it Sulo and the near ones.
private struct FlightArt: View {
    let clock: FlightClock
    let scale: CGFloat
    let front: Bool
    /// How far things fly out of the frame.
    private let side: CGFloat = 120
    private let above: CGFloat = 640
    private let below: CGFloat = 200

    var body: some View {
        let (ms, since) = (clock.ms, clock.since)
        let art = Celebration.shared
        Color.clear.frame(width: art.WIDTH * scale, height: art.HEIGHT * scale)
            .overlay(alignment: .topLeading) {
                Canvas { context, _ in
                    context.translateBy(x: side * scale, y: above * scale)
                    if front {
                        let foot = CGPoint(x: (art.MASCOT_X + Mascot.shared.FOOT_X) * scale, y: (art.MASCOT_Y + Mascot.shared.FOOT_Y) * scale)
                        let now = flight.mascot(ms: ms, since: since)
                        context.mascot(now, foot: CGPoint(x: foot.x + now.x * scale, y: foot.y + now.y * scale), unit: scale)
                    } else {
                        for wave in flight.waves(since: since) { ring(wave, context) }
                    }
                    for bit in flight.bits(ms: ms, since: since, front: front) where bit.shown > 0 { square(bit, context) }
                    if !front { context.embers(flight.embers(since: since), middle: CGPoint(x: Landing.shared.HEART_X * scale, y: Landing.shared.EMBERS_Y * scale), unit: scale) }
                }
                .frame(width: (art.WIDTH + 2 * side) * scale, height: (art.HEIGHT + above + below) * scale)
                .offset(x: -side * scale, y: -above * scale)
            }
            .allowsHitTesting(false)
            .accessibilityHidden(true)
    }

    private func ring(_ wave: Wave, _ context: GraphicsContext) {
        let across = wave.radius * scale
        let high = across * 0.42
        let middle = CGPoint(x: Landing.shared.HEART_X * scale, y: Celebration.shared.HEIGHT * scale)
        let path = Path(ellipseIn: CGRect(x: middle.x - across, y: middle.y - high, width: 2 * across, height: 2 * high))
        context.stroke(path, with: .color(.white.opacity(wave.shown)), lineWidth: wave.thick * scale)
    }

    private func square(_ bit: Bit, _ context: GraphicsContext) {
        var at = context
        at.translateBy(x: bit.x * scale, y: bit.y * scale)
        at.rotate(by: .degrees(bit.turn))
        let size = bit.size * scale
        let ink: Color = switch bit.tone {
        case .gold: Palette.starGold
        case .orange: Palette.starOrange
        default: .white
        }
        at.fill(Path(roundedRect: CGRect(x: -size / 2, y: -size / 2, width: size, height: size), cornerRadius: size * 0.24), with: .color(ink.opacity(min(1, bit.shown))))
    }
}

/// One card, as large as its answer from the start; what it says changes while it is out of sight.
private struct MomentCard: View {
    let moment: ScanMoment
    let waited: String
    let wide: Bool
    let clock: FlightClock
    let screen: CGFloat
    let scale: CGFloat

    var body: some View {
        let told = clock.told
        VStack(spacing: 5) {
            Image("attendance-glass").resizable().frame(width: 64, height: 64).modifier(Stamped(clock: clock)).padding(.bottom, 9).accessibilityHidden(true)
            Text(moment.done ? moment.title : " ").font(wide ? Face.panelTitle : Face.title).tracking(-1.1).foregroundStyle(Palette.text).accessibilityAddTraits(.isHeader)
            Text(moment.course.isEmpty ? " " : moment.course).font(Face.courseLine).foregroundStyle(Palette.text).lineLimit(2)
            Text(moment.line.isEmpty ? " " : moment.line).font(Face.emptyHint).foregroundStyle(Palette.muted)
        }
        .multilineTextAlignment(.center)
        .frame(maxWidth: .infinity)
        .opacity(told ? 1 : 0)
        .accessibilityHidden(!told)
        .overlay {
            if !told { Text(waited).font(wide ? Face.panelTitle : Face.title).tracking(-1.1).foregroundStyle(Palette.text).multilineTextAlignment(.center) }
        }
        .padding(.horizontal, 22)
        .padding(.top, 24)
        .padding(.bottom, 28)
        .frame(maxWidth: .infinity)
        .background {
            let shape = RoundedRectangle(cornerRadius: 30, style: .continuous)
            shape.fill(Palette.page).shade(shape, Palette.paperShade, 0.22, y: 22, blur: 52, spread: 0)
        }
        .modifier(Carried(clock: clock, screen: screen, scale: scale))
    }
}

private struct Stamped: ViewModifier {
    let clock: FlightClock
    func body(content: Content) -> some View { content.scaleEffect(flight.stamp(since: clock.since)).opacity(flight.stampShown(since: clock.since)) }
}

private struct Carried: ViewModifier {
    let clock: FlightClock
    let screen: CGFloat
    let scale: CGFloat

    func body(content: Content) -> some View {
        let (ms, since) = (clock.ms, clock.since)
        content.rotationEffect(.degrees(flight.cardTilt(since: since)))
            .offset(y: flight.cardDip(ms: ms, since: since) * scale + flight.cardBelow(ms: ms, since: since) * screen)
    }
}

/// Counts from the taken code, and again from SIKOLA's answer. Whoever reads `ms` is drawn again on every frame; the rest
/// follows the few switches, which change once.
@MainActor
@Observable
final class FlightClock: ClimbClock {
    private(set) var ms = 0.0
    private(set) var since = ScanFlight.shared.WAITING
    private(set) var rises = true
    private(set) var told = false
    private(set) var launched = false
    private(set) var landed = false
    private(set) var stamped = false
    /// Between SIKOLA's answer and the landing.
    private(set) var flying = false

    @ObservationIgnored private var answered = false
    @ObservationIgnored private var still = false
    @ObservationIgnored private var link: CADisplayLink?
    @ObservationIgnored private var last: CFTimeInterval = 0
    @ObservationIgnored private var sound: StageSound?
    /// Started with "-lambat 8" the trial plays it eight times as slow.
    @ObservationIgnored private let slowness = max(1, UserDefaults.standard.double(forKey: "lambat"))

    var climb: Double { flight.climb(since: since) }
    var shown: Double { flight.fade(ms: ms) }
    var glints: Bool { false }

    func start(still: Bool, sound: StageSound) {
        guard link == nil else { return }
        self.still = still
        guard !still else {
            ms = flight.CALM_MS
            return
        }
        self.sound = sound
        let link = CADisplayLink(target: FlightBeat(self), selector: #selector(FlightBeat.tick))
        link.preferredFrameRateRange = CAFrameRateRange(minimum: 60, maximum: 120, preferred: 120)
        link.add(to: .main, forMode: .common)
        self.link = link
    }

    func stop() {
        link?.invalidate()
        link = nil
    }

    func answer() {
        guard !answered else { return }
        answered = true
        // Less motion: it stands at its end.
        if still { go(to: flight.REST_MS) }
    }

    /// The best of it is still to be seen.
    func skip() {
        guard flying else { return }
        sound?.hush()
        go(to: flight.LAND_MS)
        sound?.play(ScanCue.done.file)
    }

    /// A frame that takes too long slows it down rather than tearing a hole in it.
    fileprivate func beat(_ link: CADisplayLink) {
        defer { last = link.targetTimestamp }
        guard last > 0 else { return }
        let step = min((link.targetTimestamp - last) * 1000, 50) / slowness
        let (msBefore, before) = (ms, since)
        ms += step
        if answered { go(to: since < 0 ? 0 : since + step) }
        for cue in ScanCue.companion.passed(ms: msBefore, since: before, msNow: ms, sinceNow: since) { sound?.play(cue.file) }
    }

    private func go(to next: Double) {
        since = min(next, flight.REST_MS)
        if !launched, since >= flight.LAUNCH_MS { launched = true }
        if !landed, since >= flight.LAND_MS { landed = true }
        if !stamped, since >= flight.STAMP_MS { stamped = true }
        if !told, flight.told(since: since) { told = true }
        if rises, !CelebrationMotion.shared.rises(ms: climb) { rises = false }
        if flying != !landed { flying = !landed }
        if since >= flight.REST_MS { stop() }
    }
}

/// The display link holds on to its target, so that must not be the clock itself.
@MainActor
private final class FlightBeat: NSObject {
    private weak var clock: FlightClock?

    init(_ clock: FlightClock) { self.clock = clock }

    @objc func tick(_ link: CADisplayLink) {
        guard let clock else { return link.invalidate() }
        clock.beat(link)
    }
}
