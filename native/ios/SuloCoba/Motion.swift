import Shared
import SwiftUI

/// Where one piece stands at one moment.
struct Pose {
    var alpha = 1.0
    var y: CGFloat = 0
    var x: CGFloat = 0
    var scale: CGFloat = 1
    var anchor = UnitPoint.center
}

/// Draws a piece as `pose` says for this moment of the clock; the core's CelebrationMotion says what a moment means.
struct Staged: ViewModifier {
    let clock: StageClock
    let pose: (Double) -> Pose

    func body(content: Content) -> some View {
        let now = pose(clock.entrance)
        content.scaleEffect(now.scale, anchor: now.anchor).offset(x: now.x, y: now.y).opacity(now.alpha)
    }
}

/// Bones give way to what they stood for. Any other change of what is inside shows at once.
struct Arriving<Bones: View, Content: View>: View {
    let loading: Bool
    var alignment = Alignment.topLeading
    @ViewBuilder let bones: Bones
    @ViewBuilder let content: Content

    var body: some View {
        ZStack(alignment: alignment) {
            if loading { bones.transition(.opacity) } else { content.transition(.opacity) }
        }
        .animation(.easeOut(duration: 0.24), value: loading)
    }
}

/// Goes from 0 to 1 the first time `key` is shown and is 1 ever after: a ring that fills on every visit soon feels slow.
/// Without a key it is 1 from the start.
struct FillOnce<Content: View>: View {
    @MainActor private static var filled: Set<String> { get { Filled.keys } set { Filled.keys = newValue } }
    private let key: String?
    private let content: (CGFloat) -> Content
    @Environment(\.accessibilityReduceMotion) private var still
    @State private var fill: CGFloat

    init(_ key: String?, @ViewBuilder content: @escaping (CGFloat) -> Content) {
        self.key = key
        self.content = content
        _fill = State(initialValue: key.map(Self.filled.contains) ?? true ? 1 : 0)
    }

    var body: some View {
        content(still ? 1 : fill)
            .onAppear {
                guard let key else { return }
                Self.filled.insert(key)
                guard fill == 0 else { return }
                withAnimation(.easeOut(duration: 0.7).delay(0.08)) { fill = 1 }
            }
    }
}

@MainActor
private enum Filled {
    static var keys: Set<String> = []
}
