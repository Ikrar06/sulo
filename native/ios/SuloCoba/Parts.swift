import SwiftUI

extension View {
    /// A shadow in Figma's own four numbers. SwiftUI has no spread, so a smaller shape is blurred behind.
    func shade(_ shape: some InsettableShape, _ color: Color, _ alpha: Double, y: CGFloat, blur: CGFloat, spread: CGFloat) -> some View {
        background {
            shape.inset(by: -spread).fill(color.opacity(alpha)).blur(radius: blur / 2).offset(y: y)
        }
    }

    /// The thin light along the top edge of a raised button.
    func topLight(_ shape: some InsettableShape, _ alpha: Double, _ width: CGFloat) -> some View {
        overlay {
            shape.fill(.white.opacity(alpha))
                .mask { shape.overlay { shape.offset(y: width).blendMode(.destinationOut) }.compositingGroup() }
                .allowsHitTesting(false)
        }
    }
}

/// Presses in a little, like a real button.
struct PressStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.96 : 1)
            .animation(.snappy(duration: 0.15), value: configuration.isPressed)
    }
}

/// Round button on the sky: what is behind it blurs, then the white of Figma on top.
struct GlassButton: View {
    let icon: String
    let label: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(icon).resizable().frame(width: 20, height: 20).foregroundStyle(Palette.text)
                .frame(width: 44, height: 44)
                .background(Palette.glass, in: .circle)
                .background(.ultraThinMaterial.opacity(0.35), in: .circle)
                .overlay { Circle().strokeBorder(.white.opacity(0.55), lineWidth: 1) }
                .contentShape(.circle)
        }
        .buttonStyle(PressStyle())
        .accessibilityLabel(label)
    }
}

struct RoundButton: View {
    let icon: String
    let label: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(icon).resizable().frame(width: 20, height: 20).foregroundStyle(Palette.text)
                .frame(width: 44, height: 44)
                .background(Palette.card, in: .circle)
                .contentShape(.circle)
        }
        .buttonStyle(PressStyle())
        .accessibilityLabel(label)
    }
}

struct Avatar: View {
    let initial: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(initial).font(Face.avatar).foregroundStyle(.white)
                .frame(width: 44, height: 44)
                .background(Palette.avatar, in: .circle)
                .topLight(Circle(), 0.45, 1)
                .background { Circle().inset(by: -2).fill(.white.opacity(0.75)) }
                .shade(Circle(), Palette.avatarShade, 0.6, y: 8, blur: 16, spread: -8)
        }
        .buttonStyle(PressStyle())
        .accessibilityLabel("Kamu")
    }
}

struct AddButton: View {
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image("add").foregroundStyle(.white)
                .frame(width: 58, height: 58)
                .background(Palette.ember, in: .circle)
                .topLight(Circle(), 0.5, 1.5)
                .shade(Circle(), Palette.emberShade, 0.75, y: 14, blur: 24, spread: -8)
        }
        .buttonStyle(PressStyle())
        .accessibilityLabel("Tambah tugas")
    }
}

/// The words of a wide button, with an icon before them when it leads out of Sulo.
private struct ButtonLabel: View {
    let label: String
    let icon: String?
    var scale: CGFloat = 1
    var height: CGFloat = 55
    @Environment(\.dynamicTypeSize) private var size

    var body: some View {
        HStack(spacing: 8) {
            if let icon { Image(icon).resizable().frame(width: 20, height: 20).accessibilityHidden(true) }
            // Two buttons side by side on a narrow phone: a little smaller reads better than a name broken in two.
            Text(label).font(scale == 1 ? Face.button : Face.of(16.5 * scale, .semibold, .body)).multilineTextAlignment(.center).lineLimit(size.large ? 2 : 1).minimumScaleFactor(0.75)
        }
        .padding(.horizontal, 16).padding(.vertical, 8)
        .frame(maxWidth: .infinity, minHeight: height * scale)
    }
}

struct EmberButton: View {
    let label: String
    var icon: String?
    var scale: CGFloat = 1
    var height: CGFloat = 55
    let action: () -> Void
    @Environment(\.isEnabled) private var enabled
    private var shape: RoundedRectangle { RoundedRectangle(cornerRadius: 26 * scale, style: .continuous) }

    var body: some View {
        Button(action: action) {
            ButtonLabel(label: label, icon: icon, scale: scale, height: height).foregroundStyle(.white)
                .background(Palette.ember, in: shape)
                .topLight(shape, 0.5, 1.5)
                .shade(shape, Palette.emberShade, 0.8, y: 12, blur: 20, spread: -10)
                .opacity(enabled ? 1 : 0.45)
        }
        .buttonStyle(PressStyle())
    }
}

struct SoftButton: View {
    let label: String
    var icon: String?
    var ground = Palette.card
    var ink = Palette.text
    var scale: CGFloat = 1
    var height: CGFloat = 55
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            ButtonLabel(label: label, icon: icon, scale: scale, height: height).foregroundStyle(ink)
                .background(ground, in: .rect(cornerRadius: 27.5 * scale))
        }
        .buttonStyle(PressStyle())
    }
}

/// Stands at the end of a row or a card, with words as small as those of a mark: 13.5 of 16.5.
struct SmallButton: View {
    let label: String
    let ember: Bool
    var ground = Palette.card
    let action: () -> Void
    private let scale: CGFloat = 13.5 / 16.5

    var body: some View {
        Group {
            if ember { EmberButton(label: label, scale: scale, height: 42, action: action) } else { SoftButton(label: label, ground: ground, scale: scale, height: 42, action: action) }
        }
        .fixedSize()
    }
}

/// The two sheets of paper above the detail, placed by their centres as drawn.
struct Papers: View {
    let kind: String?

    var body: some View {
        ZStack(alignment: .bottom) {
            Color.clear
            Paper(kind: nil).opacity(0.96).rotationEffect(.degrees(-13)).offset(x: -36.5, y: -24.5)
            Paper(kind: kind).rotationEffect(.degrees(8)).offset(x: 43, y: -41.5)
        }
        .accessibilityHidden(true)
    }
}

private struct Paper: View {
    let kind: String?
    private let shape = RoundedRectangle(cornerRadius: 18, style: .continuous)

    var body: some View {
        ZStack(alignment: .topLeading) {
            shape.fill(Palette.paper)
            shape.strokeBorder(.white, lineWidth: 1)
            let first: CGFloat = kind == nil ? 26 : 66
            let widths: [CGFloat] = kind == nil ? [96, 96, 96, 53] : [96, 96, 53]
            ForEach(widths.indices, id: \.self) { i in
                Capsule().fill(Palette.paperLine).frame(width: widths[i], height: 7).offset(x: 18, y: first + 18 * CGFloat(i))
            }
            if let kind {
                Text(kind).font(Face.tag).foregroundStyle(.white)
                    .frame(width: 46, height: 26)
                    .background(Palette.tag, in: .rect(cornerRadius: 7))
                    .offset(x: 18, y: 26)
            }
        }
        .frame(width: 132, height: 170)
        .shade(shape, Palette.paperShade, 0.45, y: 30, blur: 40, spread: -16)
    }
}

struct FileIcon: View {
    var name = "file"
    var size: CGFloat = 44

    var body: some View {
        Image(name).resizable().frame(width: size, height: size).shadow(color: Palette.shade.opacity(0.24), radius: 5, y: 5).accessibilityHidden(true)
    }
}
