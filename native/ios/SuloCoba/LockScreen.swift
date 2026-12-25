import Shared
import SwiftUI

/// Over everything until the phone has said yes.
struct LockScreen: View {
    let lock: LockModel
    /// The opening is over, so the question may come.
    let asks: Bool
    let onLeave: () -> Void
    @State private var clock = PageClock()

    var body: some View {
        let shows = lock.state.shows
        ZStack {
            Color("opening")
            GeometryReader { space in Sky(shape: space.size.width >= Way.wideFrom ? .wide : .full) }
            // Only passing by: nothing to read, nothing to press.
            if shows == .locked || shows == .noLock { words(gone: shows == .noLock) }
        }
        .ignoresSafeArea()
        .contentShape(.rect)
        .accessibilityAddTraits(.isModal)
        .onChange(of: Asking(asks: asks, locked: shows == .locked, count: lock.state.asks), initial: true) { _, now in if now.asks, now.locked { lock.open() } }
    }

    private struct Asking: Equatable {
        let asks: Bool
        let locked: Bool
        let count: Int32
    }

    private func words(gone: Bool) -> some View {
        let texts = EntryTexts.shared
        return SkyPage { wide in
            LockArt(clock: clock).padding(.top, wide ? 0 : 116)
        } title: {
            if gone { SkyTitle(title: texts.lockGone(phone: .here), line: texts.lockGoneLine(phone: .here)) } else { SkyTitle(title: texts.LOCKED, line: texts.openWith(way: .here, phone: .here)) }
        } content: {
            EmptyView()
        } buttons: {
            EmberButton(label: gone ? texts.OPEN_SETTINGS : YouTexts.shared.OPEN) { if gone { openLink(UIApplication.openSettingsURLString) } else { lock.again() } }
            if gone { PlainButton(label: YouTexts.shared.LEAVE_AND_ERASE, action: onLeave).padding(.top, 6) }
        }
        .runs(clock, asks, lives: false)
    }
}

/// The lock falls in and clicks shut.
struct LockArt: View {
    let clock: PageClock
    var unit: CGFloat = 1

    var body: some View {
        let motion = EntryMotion.shared
        Image("lock-glass").resizable().frame(width: 132 * unit, height: 132 * unit)
            .arrives(clock, unit: unit) { motion.lock(ms: $0) }
            .background {
                Canvas { context, size in
                    for wave in motion.rings(ms: clock.coming) {
                        let far = wave.radius * unit
                        let ring = Path(ellipseIn: CGRect(x: size.width / 2 - far, y: size.height / 2 + 8 * unit - far, width: 2 * far, height: 2 * far))
                        context.stroke(ring, with: .color(.white.opacity(wave.shown)), lineWidth: wave.thick * unit)
                    }
                }
                .frame(width: 440 * unit, height: 440 * unit)
            }
            .allowsHitTesting(false)
            .accessibilityHidden(true)
    }
}
