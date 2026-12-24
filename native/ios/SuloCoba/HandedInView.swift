import Shared
import SwiftUI

private var motion: CelebrationMotion { CelebrationMotion.shared }

/// "Terkumpul": the whole screen, under the sky of this hour. What happens when is told in the core's `CelebrationMotion`;
/// here it is only drawn, back to front: the sky and its wind, the ticket and all there is to read, and the files over them.
struct HandedInView: View {
    let submit: SubmitModel
    let receipt: Receipt
    let hour: SkyMood
    @State private var clock: StageClock
    @State private var leaving = false
    @State private var missing: String?
    @Environment(\.accessibilityReduceMotion) private var still
    @Environment(\.colorScheme) private var scheme

    /// On an iPad the ticket is drawn 1.28 times as large, the mascot 1.65 times.
    private let wideTicket: CGFloat = 1.28
    private let wideArt: CGFloat = 1.65

    init(submit: SubmitModel, receipt: Receipt, hour: SkyMood) {
        self.submit = submit
        self.receipt = receipt
        self.hour = hour
        _clock = State(initialValue: StageClock(files: receipt.files.count))
    }

    var body: some View {
        GeometryReader { space in
            let size = space.size
            let edges = space.safeAreaInsets
            let full = CGSize(width: size.width + edges.leading + edges.trailing, height: size.height + edges.top + edges.bottom)
            let wide = full.width >= Way.wideFrom
            ZStack {
                SkyClimb(clock: clock, pictures: submit.pictures, way: Way(hour: hour, wide: wide, dark: scheme == .dark), size: full, top: edges.top)
                    .ignoresSafeArea()
                ScrollView {
                    Group {
                        if size.width >= 840 { sideBySide(size, full.height) } else { stacked(size, full.height) }
                    }
                    .frame(maxWidth: .infinity, minHeight: size.height)
                }
                .scrollBounceBehavior(.basedOnSize)
                // What falls in from above must not be cut off under the status bar.
                .scrollClipDisabled()
                if clock.flying {
                    FlyingFiles(clock: clock, files: Array(receipt.files.prefix(Int(TakeOff.shared.MOST))), icons: submit.icons, size: full, scale: wide ? wideTicket : 1)
                        .ignoresSafeArea()
                }
                if clock.early { skipping }
            }
            .onChange(of: size.width >= 840, initial: true) { _, beside in clock.hides = !beside }
        }
        .opacity(leaving ? 0 : 1)
        .allowsHitTesting(!leaving)
        .onAppear { clock.start(still: still, sound: submit.sound) }
        .onDisappear { clock.stop() }
        .sensoryFeedback(.impact(weight: .light), trigger: clock.leapt)
        .sensoryFeedback(.success, trigger: clock.landed)
        .alert("\(missing ?? "") belum ada di percobaan ini.", isPresented: Binding(get: { missing != nil }, set: { if !$0 { missing = nil } })) {
            Button("Oke") {}
        }
    }

    /// Over everything while it lasts: nobody opens a page with the touch that was meant to skip.
    private var skipping: some View {
        Color.clear.contentShape(.rect).ignoresSafeArea()
            .gesture(DragGesture(minimumDistance: 0).onChanged { _ in clock.skip() })
            .accessibilityHidden(true)
    }

    /// The page underneath changes first; then this one fades.
    private func leave(_ next: String?) {
        guard !leaving else { return }
        withoutAnimation { submit.onLeave(next) }
        withAnimation(.easeOut(duration: 0.22)) { leaving = true } completion: { submit.leaveReceipt() }
    }

    private func stacked(_ size: CGSize, _ screen: CGFloat) -> some View {
        let scale = size.width >= Way.wideFrom ? wideTicket : 1
        let width = min(size.width - 44, (size.width >= Way.wideFrom ? 346 : 420) * scale)
        return VStack(spacing: 0) {
            ZStack(alignment: .top) {
                Stars(clock: clock, scale: scale)
                // Behind the ticket until it has jumped out from there, before it from then on.
                if clock.behind { Sulo(clock: clock, scale: scale, hides: true) }
                VStack(spacing: 18 * scale) { cards(scale, screen) }.frame(width: width).padding(.top, 226 * scale)
                if !clock.behind { Sulo(clock: clock, scale: scale, hides: true) }
            }
            Spacer(minLength: 24)
            home(scale).frame(width: width)
        }
        .padding(.top, 8)
        .padding(.bottom, 12)
    }

    /// The mascot on the left, the ticket on the right, as large as the window allows.
    private func sideBySide(_ size: CGSize, _ screen: CGFloat) -> some View {
        let fit = max(0.72, min(1, size.width / 1280, size.height / 740))
        let scale = wideTicket * fit
        return HStack(spacing: 0) {
            ZStack {
                Stars(clock: clock, scale: wideArt * fit)
                Sulo(clock: clock, scale: wideArt * fit, hides: false)
            }
            VStack(spacing: 18 * scale) {
                cards(scale, screen)
                home(scale).padding(.top, 14 * scale)
            }
            .frame(width: 346 * scale)
            .padding(.vertical, 16)
        }
    }

    @ViewBuilder
    private func cards(_ scale: CGFloat, _ screen: CGFloat) -> some View {
        Ticket(receipt: receipt, scale: scale, clock: clock, screen: screen) { missing = $0 }.zIndex(1)
        if let next = receipt.next {
            NextCard(next: next, scale: scale) { leave(next.id) }
                .modifier(Staged(clock: clock) { Pose(alpha: motion.next(ms: $0), y: 12 * scale * (1 - motion.next(ms: $0))) })
        }
    }

    private func home(_ scale: CGFloat) -> some View {
        EmberButton(label: SubmitTexts.shared.HOME, scale: scale) { leave(nil) }
            .modifier(Staged(clock: clock) { Pose(alpha: motion.home(ms: $0)) })
    }
}

private func withoutAnimation(_ change: () -> Void) {
    var plain = Transaction()
    plain.disablesAnimations = true
    withTransaction(plain, change)
}

/// The frame everything around the mascot is placed in. What is drawn may reach outside it without taking any room.
private struct ArtFrame<Art: View>: View {
    let scale: CGFloat
    @ViewBuilder let art: Art

    var body: some View {
        Color.clear.frame(width: Celebration.shared.WIDTH * scale, height: Celebration.shared.HEIGHT * scale)
            .overlay(alignment: .topLeading) { art }
            .allowsHitTesting(false)
            .accessibilityHidden(true)
    }
}

/// Behind the ticket, so that no star ever lies on something to read.
private struct Stars: View {
    let clock: StageClock
    let scale: CGFloat
    /// How far the burst is flung out of the frame.
    private let side: CGFloat = 70
    private let above: CGFloat = 110
    private let below: CGFloat = 170

    var body: some View {
        let ms = clock.ms
        let art = Celebration.shared
        ArtFrame(scale: scale) {
            Canvas { context, _ in
                let origin = CGPoint(x: side * scale, y: above * scale)
                context.stars(art.stars.indices.map { Landing.shared.star(i: Int32($0), ms: ms) }, origin: origin, unit: scale)
                context.stars(Landing.shared.burst(ms: ms), origin: origin, unit: scale)
            }
            .frame(width: (art.WIDTH + 2 * side) * scale, height: (art.HEIGHT + above + below) * scale)
            .offset(x: -side * scale, y: -above * scale)
        }
    }
}

/// Sulo itself. `hides`: there is a ticket to come out from behind; without one it jumps up from under the edge of the screen.
private struct Sulo: View {
    let clock: StageClock
    let scale: CGFloat
    let hides: Bool
    /// How far under its place it is out of sight, in drawn pixels.
    private var deep: Double { hides ? 230 : 700 }
    /// Room for leaning, stretching and landing flat.
    private let room: CGFloat = 60

    var body: some View {
        let ms = clock.ms
        let art = Celebration.shared
        ArtFrame(scale: scale) {
            if ms >= motion.TICKET_MS {
                let now = Landing.shared.mascot(ms: ms, deep: deep, hides: hides)
                Canvas { context, _ in
                    let foot = CGPoint(x: (room + Mascot.shared.FOOT_X) * scale, y: (room + Mascot.shared.FOOT_Y) * scale)
                    context.mascot(now, foot: foot, unit: scale)
                }
                .frame(width: (art.MASCOT_WIDTH + 2 * room) * scale, height: (art.MASCOT_HEIGHT + 2 * room) * scale)
                .offset(x: (art.MASCOT_X - room + now.x) * scale, y: (art.MASCOT_Y - room + now.y) * scale)
            }
        }
    }
}
