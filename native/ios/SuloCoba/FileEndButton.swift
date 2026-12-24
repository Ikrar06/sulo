import Shared
import SwiftUI

/// One pill for the whole way of a file: "Simpan", a ring with a stop in it, then the tick.
/// The ring only turns: SIKOLA does not always say how large a file is, and a made-up share would be a lie.
struct FileEndButton: View {
    let end: FileEnd
    let name: String
    let onSave: () -> Void
    let onCancel: () -> Void

    var body: some View {
        let label = CourseTexts.shared.button(end: end)
        if end == .saved {
            pill.accessibilityElement(children: .ignore).accessibilityLabel(label)
        } else {
            pill.accessibilityElement(children: .ignore)
                .accessibilityLabel("\(label), \(name)")
                .accessibilityAddTraits(.isButton)
        }
    }

    // The same button in every state, so that SwiftUI changes it instead of putting another one in its place.
    private var pill: some View {
        Button { if end == .cancel { onCancel() } else { onSave() } } label: {
            ZStack {
                switch end {
                case .saved: saved
                case .cancel: Ring()
                default: word
                }
            }
            .background(end == .saved ? Palette.goodGround : Palette.card, in: .capsule)
            .opacity(end == .wait ? 0.45 : 1)
            .padding(.vertical, 1)
            .frame(minHeight: 44)
            .contentShape(.rect)
            .animation(.smooth(duration: 0.3), value: end)
        }
        .buttonStyle(PressStyle())
        .fixedSize(horizontal: true, vertical: false)
        .allowsHitTesting(end == .save || end == .cancel)
        .disabled(end == .wait)
        .sensoryFeedback(.success, trigger: end == .saved)
    }

    private var word: some View {
        // While waiting the word is still "Simpan", only fainter.
        Text(CourseTexts.shared.button(end: .save)).font(Face.small).tracking(-0.2).foregroundStyle(Palette.text).lineLimit(1)
            .padding(.horizontal, 17)
            .frame(minWidth: 88, minHeight: 42)
            .transition(.opacity)
    }

    private var saved: some View {
        HStack(spacing: 5) {
            Image("check").resizable().frame(width: 14, height: 14).transition(.scale(scale: 0.25).combined(with: .opacity))
            Text(CourseTexts.shared.button(end: .saved)).font(Face.mark).lineLimit(1)
        }
        .foregroundStyle(Palette.goodInk)
        .padding(.horizontal, 11)
        .frame(minHeight: 29)
        .transition(.opacity)
    }
}

private struct Ring: View {
    @Environment(\.accessibilityReduceMotion) private var still
    @State private var turned = false

    var body: some View {
        ZStack {
            Circle().stroke(Palette.track, lineWidth: 3)
            Circle().trim(from: 0, to: 0.3).stroke(Palette.tick, style: StrokeStyle(lineWidth: 3, lineCap: .round))
                .rotationEffect(.degrees(turned ? 360 : 0))
            RoundedRectangle(cornerRadius: 2.5, style: .continuous).fill(Palette.text).frame(width: 9, height: 9)
        }
        .frame(width: 23, height: 23)
        .frame(width: 42, height: 42)
        .onAppear {
            guard !still else { return }
            withAnimation(.linear(duration: 0.9).repeatForever(autoreverses: false)) { turned = true }
        }
        .transition(.opacity)
    }
}
