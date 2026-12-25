import Observation
import QuartzCore
import Shared
import UIKit

private var motion: CelebrationMotion { CelebrationMotion.shared }

/// Counts the milliseconds of "Terkumpul". Whoever reads `ms` is drawn again on every frame, so only the pieces that move
/// do that; the rest follows the few switches, which change once.
@MainActor
@Observable
final class StageClock {
    private(set) var ms = 0.0
    /// Until Sulo has landed a touch anywhere jumps there.
    private(set) var early = true
    /// There are still files in the air.
    private(set) var flying = true
    /// The world still comes down past them.
    private(set) var rises = true
    /// The ticket is in front of Sulo.
    private(set) var behind = true
    private(set) var leapt = false
    private(set) var landed = false
    /// What there is to read stands still from here on.
    private(set) var settled = false

    /// Where no ticket stands in front of Sulo it does not peep over one.
    @ObservationIgnored var hides = true
    @ObservationIgnored private let gone: Double
    @ObservationIgnored private var sound: StageSound?
    @ObservationIgnored private var link: CADisplayLink?
    @ObservationIgnored private var last: CFTimeInterval = 0
    /// Started with "-lambat 8" the trial plays it eight times as slow, to look at every moment.
    @ObservationIgnored private let slowness = max(1, UserDefaults.standard.double(forKey: "lambat"))
    @ObservationIgnored private let trial = StageTrial()
    private static let longestFrame = 50.0

    init(files: Int) {
        gone = TakeOff.shared.gone(count: Int32(files))
    }

    /// For what does not live on after it has arrived.
    var entrance: Double { settled ? motion.REST_MS : ms }

    /// Less motion: everything stands where it belongs from the start.
    func start(still: Bool, sound: StageSound) {
        guard link == nil, ms == 0 else { return }
        guard !still else { return go(to: motion.REST_MS) }
        if StageTrial.films { return StageTrial.film(until: motion.LAND_MS + 3500) { self.go(to: $0) } }
        self.sound = sound
        sound.load(CelebrationCue.entries.map(\.file))
        let link = CADisplayLink(target: Beat(self), selector: #selector(Beat.tick))
        link.preferredFrameRateRange = CAFrameRateRange(minimum: 60, maximum: 120, preferred: 120)
        link.add(to: .main, forMode: .common)
        self.link = link
    }

    func stop() {
        link?.invalidate()
        link = nil
    }

    /// Everything is there at once, and the best of it is still to be seen.
    func skip() {
        guard early else { return }
        go(to: motion.LAND_MS)
        sound?.hush()
        sound?.play(CelebrationCue.land.file)
    }

    /// A frame that takes too long slows it down rather than tearing a hole in it.
    fileprivate func beat(_ link: CADisplayLink) {
        defer { last = link.targetTimestamp }
        guard last > 0 else { return }
        trial.beat((link.targetTimestamp - last) * 1000, ms: ms)
        let before = ms
        go(to: ms + min((link.targetTimestamp - last) * 1000, Self.longestFrame) / slowness)
        guard !settled else { return }
        for cue in CelebrationCue.companion.passed(from: before, to: ms, hides: hides) { trial.heard(cue, sound?.play(cue.file) == true, ms: ms) }
    }

    private func go(to next: Double) {
        ms = min(next, motion.REST_MS)
        if !leapt, ms >= motion.LEAP_MS { leapt = true }
        if early, ms >= motion.LAND_MS { early = false }
        if !landed, ms >= motion.LAND_MS { landed = true }
        if flying, ms >= gone { flying = false }
        if rises, !motion.rises(ms: ms) { rises = false }
        if behind, !Landing.shared.behind(ms: ms) { behind = false }
        if !settled, ms >= motion.ALIVE_MS {
            settled = true
            // Breathing needs no more than this.
            link?.preferredFrameRateRange = CAFrameRateRange(minimum: 30, maximum: 60, preferred: 60)
        }
        if ms >= motion.REST_MS { stop() }
    }
}

/// The display link holds on to its target, so that must not be the clock itself.
@MainActor
private final class Beat: NSObject {
    private weak var clock: StageClock?

    init(_ clock: StageClock) { self.clock = clock }

    @objc func tick(_ link: CADisplayLink) {
        guard let clock else { return link.invalidate() }
        clock.beat(link)
    }
}
