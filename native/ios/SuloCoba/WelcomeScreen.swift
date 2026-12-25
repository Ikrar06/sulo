import Shared
import SwiftUI

/// "Selamat datang kembali", over Sulo and under the lock. `seen`: nothing covers it, so Sulo may wake.
struct WelcomeScreen: View {
    let state: WelcomeState
    let seen: Bool
    let onSeen: () -> Void
    let onLeave: (WelcomeAct?) -> Void
    @State private var clock = PageClock()
    @State private var toldAt: Double?

    var body: some View {
        let words = WelcomeTexts.shared
        let glad = state.look == .glad
        ZStack {
            GeometryReader { space in Sky(shape: space.size.width >= Way.wideFrom ? .wide : .full) }.ignoresSafeArea()
            SkyPage { wide in
                LiveSulo(clock: clock, scale: 0.86) { ms in WelcomeMotion.shared.mascot(ms: ms, since: toldAt.map { ms - $0 } ?? -1, glad: glad) }
                    // The Sulo of the opening goes first: never two of them.
                    .opacity(seen ? 1 : 0)
                    .animation(.easeOut(duration: 0.2), value: seen)
                    .padding(.top, wide ? 0 : 112)
            } title: {
                SkyTitle(title: words.TITLE)
                VStack(spacing: 2) {
                    Text(state.line)
                    if !state.late.isEmpty { Text(state.late) }
                }
                .font(Face.courseLine)
                .foregroundStyle(Palette.text)
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
                .accessibilityElement(children: .combine)
                .padding(.top, 6)
                .id(state.line)
                .transition(.opacity)
            } content: {
                EmptyView()
            } buttons: {
                ZStack {
                    if let act = state.act {
                        EmberButton(label: act.label) { onLeave(act) }.transition(.opacity)
                    } else {
                        ProgressView().controlSize(.large).tint(Palette.text).accessibilityLabel(words.READING).transition(.opacity)
                    }
                }
                .frame(maxWidth: .infinity, minHeight: 55)
            }
            .animation(.easeOut(duration: 0.24), value: state.line)
        }
        .overlay(alignment: .topTrailing) {
            GlassButton(icon: "close", label: words.CLOSE) { onLeave(nil) }.padding(.trailing, 16).padding(.top, 8).onSky()
        }
        .contentShape(.rect)
        .accessibilityAddTraits(.isModal)
        .accessibilityAction(.escape) { onLeave(nil) }
        .runs(clock, seen, lives: true)
        .onChange(of: seen, initial: true) { if seen { onSeen() } }
        .onChange(of: state.look) {
            guard toldAt == nil, state.look != .reading else { return }
            toldAt = clock.ms
            AccessibilityNotification.Announcement(state.line).post()
        }
        .sensoryFeedback(.success, trigger: glad) { _, now in now }
    }
}
