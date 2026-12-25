import Observation
import QuartzCore
import Shared
import SwiftUI

/// Tells how many milliseconds went by since the frame before, for as long as it runs.
@MainActor
final class Ticker {
    private let beat: (Double) -> Void
    private var link: CADisplayLink?
    private var last: CFTimeInterval = 0
    /// Started with "-lambat 8" the trial plays everything eight times as slow.
    static let slowness = max(1, UserDefaults.standard.double(forKey: "lambat"))

    init(_ beat: @escaping (Double) -> Void) { self.beat = beat }

    var runs: Bool { link != nil }

    func start() {
        guard link == nil else { return }
        last = 0
        let link = CADisplayLink(target: Relay(self), selector: #selector(Relay.tick))
        link.preferredFrameRateRange = CAFrameRateRange(minimum: 60, maximum: 120, preferred: 120)
        link.add(to: .main, forMode: .common)
        self.link = link
    }

    func stop() {
        link?.invalidate()
        link = nil
    }

    fileprivate func tick(_ link: CADisplayLink) {
        defer { last = link.targetTimestamp }
        guard last > 0 else { return }
        let gap = (link.targetTimestamp - last) * 1000
        StageTrial.frame(gap)
        beat(gap)
    }

    /// The display link holds on to its target, so that must not be the ticker itself.
    @MainActor
    private final class Relay: NSObject {
        private weak var ticker: Ticker?
        init(_ ticker: Ticker) { self.ticker = ticker }

        @objc func tick(_ link: CADisplayLink) {
            guard let ticker else { return link.invalidate() }
            ticker.tick(link)
        }
    }
}

/// The milliseconds of one page, from when it first runs. What arrives arrives once: turning the phone or coming back shows it
/// in its place.
@MainActor
@Observable
final class PageClock {
    /// For Sulo, who never stops moving while it is seen.
    private(set) var ms = 0.0
    /// For everything that only arrives: it no longer changes once all of it has.
    private(set) var coming = 0.0
    private(set) var beaten = false
    @ObservationIgnored private var ticker: Ticker?
    private static let longestFrame = 50.0

    /// `beat`: when the phone taps back.
    func start(still: Bool, lives: Bool, beat: Double = .infinity) {
        guard ticker?.runs != true else { return }
        let there = EntryMotion.shared.THERE_MS
        guard !still else {
            (ms, coming) = (there, there)
            return
        }
        guard lives || ms < there else { return }
        let ticker = Ticker { [weak self] passed in
            guard let self else { return }
            ms += min(passed, Self.longestFrame) / Ticker.slowness
            if coming < there { coming = min(ms, there) }
            if !beaten, ms >= beat { beaten = true }
            if !lives, ms >= there { self.ticker?.stop() }
        }
        self.ticker = ticker
        ticker.start()
    }

    func stop() { ticker?.stop() }
}

private struct Arrives: ViewModifier {
    let clock: PageClock
    let unit: CGFloat
    let how: (Double) -> Arrival

    func body(content: Content) -> some View {
        let at = how(clock.coming)
        content.scaleEffect(at.size).rotationEffect(.degrees(at.turn)).offset(x: at.x * unit, y: at.y * unit).opacity(at.shown)
    }
}

private struct Runs: ViewModifier {
    let clock: PageClock
    let running: Bool
    let lives: Bool
    let beat: Double
    @Environment(\.still) private var still

    func body(content: Content) -> some View {
        content
            .onChange(of: running, initial: true) { if running { clock.start(still: still, lives: lives, beat: beat) } else { clock.stop() } }
            .onDisappear { clock.stop() }
    }
}

extension View {
    func arrives(_ clock: PageClock, unit: CGFloat = 1, _ how: @escaping (Double) -> Arrival) -> some View { modifier(Arrives(clock: clock, unit: unit, how: how)) }

    /// Counts for as long as this is seen and `running`.
    func runs(_ clock: PageClock, _ running: Bool = true, lives: Bool, beat: Double = .infinity) -> some View { modifier(Runs(clock: clock, running: running, lives: lives, beat: beat)) }
}

/// Sulo at `scale` of the size it is drawn in. It comes from outside its own room, so there is more to draw on around it.
struct LiveSulo: View {
    let clock: PageClock
    let scale: CGFloat
    let moment: (Double) -> MascotMoment

    var body: some View {
        let art = Celebration.shared
        let (wide, high) = (art.MASCOT_WIDTH * scale, art.MASCOT_HEIGHT * scale)
        let there = clock.coming >= EntryMotion.shared.THERE_MS
        let around: CGFloat = there ? 60 : 860
        Color.clear.frame(width: wide, height: high)
            .overlay {
                Canvas { context, _ in
                    let now = moment(clock.ms)
                    let foot = CGPoint(x: 60 + (Mascot.shared.FOOT_X + now.x) * scale, y: around + (Mascot.shared.FOOT_Y + now.y) * scale)
                    context.mascot(now, foot: foot, unit: scale)
                }
                .frame(width: wide + 120, height: high + 2 * around)
            }
            .allowsHitTesting(false)
            .accessibilityHidden(true)
    }
}
