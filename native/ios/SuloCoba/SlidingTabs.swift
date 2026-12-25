import SwiftUI

/// Two or more places side by side with one pill that travels between them.
struct SlidingTabs: View {
    let labels: [String]
    let chosen: Int
    let onSelect: (Int) -> Void
    @Namespace private var places
    @Environment(\.still) private var still

    var body: some View {
        HStack(spacing: 0) {
            ForEach(labels.indices, id: \.self) { i in
                Button { onSelect(i) } label: {
                    Text(labels[i]).font(Face.tab).lineLimit(1).minimumScaleFactor(0.7)
                        .padding(.horizontal, 8)
                        .foregroundStyle(i == chosen ? Palette.text : Palette.muted)
                        .frame(maxWidth: .infinity, minHeight: 36)
                        .matchedGeometryEffect(id: i, in: places)
                        .padding(.vertical, 4)
                        .contentShape(.rect)
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(i == chosen ? .isSelected : [])
            }
        }
        // One pill that travels; what stands under the tabs changes at once, so nobody waits for it.
        .background { ground.matchedGeometryEffect(id: chosen, in: places, isSource: false) }
        .animation(still ? nil : .smooth(duration: 0.32), value: chosen)
        .padding(.horizontal, 4)
        .background(Palette.card, in: .rect(cornerRadius: 22))
        .sensoryFeedback(.selection, trigger: chosen)
    }

    private var ground: some View {
        let shape = RoundedRectangle(cornerRadius: 18, style: .continuous)
        return shape.fill(Palette.pill).shade(shape, Palette.shade, 0.35, y: 4, blur: 10, spread: -4)
    }
}

/// One filter in a row of them.
struct FilterPill: View {
    let label: String
    let chosen: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(label)
                .font(Face.pill)
                .foregroundStyle(chosen ? Palette.onChosen : Palette.text)
                .padding(.horizontal, 12)
                .frame(minHeight: 36)
                .background(chosen ? Palette.chosen : Palette.card, in: .capsule)
                // 36 to look at, 44 to touch.
                .padding(.vertical, 4)
                .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(chosen ? .isSelected : [])
    }
}
