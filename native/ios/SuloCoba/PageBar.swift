import SwiftUI

/// Back and more over a page's sky. Once the sheet has covered the sky, the bar gets the page's own ground and its
/// name, so that the text scrolling by never runs through the clock and the buttons.
struct PageBar: View {
    let title: String
    let more: String
    let covered: Bool
    let onBack: () -> Void
    let onMore: () -> Void

    /// Below the status bar: the buttons with 7 above and below them.
    static let height: CGFloat = 58

    var body: some View {
        HStack(spacing: 12) {
            GlassButton(icon: "back", label: "Kembali", action: onBack)
            // The page's heading already says the name to VoiceOver.
            Text(title).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text).lineLimit(1)
                .frame(maxWidth: .infinity)
                .opacity(covered ? 1 : 0)
                .accessibilityHidden(true)
            GlassButton(icon: "more", label: more, action: onMore)
        }
        .padding(.leading, 24)
        .padding(.trailing, 20)
        .padding(.vertical, 7)
        .background { Palette.page.opacity(covered ? 1 : 0).ignoresSafeArea(edges: .top) }
        .animation(.easeOut(duration: 0.14), value: covered)
    }
}

extension View {
    /// On a page's sheet: says when its upper edge has reached the bar. `inset` is the status bar's height.
    func coversSky(_ inset: CGFloat, _ covered: Binding<Bool>) -> some View {
        onGeometryChange(for: Bool.self) { $0.frame(in: .global).minY < inset + PageBar.height } action: { covered.wrappedValue = $0 }
    }
}
