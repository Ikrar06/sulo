import Shared
import SwiftUI

private var motion: CelebrationMotion { CelebrationMotion.shared }

/// A rounded card with a bite out of each side, `tear` points down.
private struct TicketShape: InsettableShape {
    var tear: CGFloat
    let scale: CGFloat
    /// How far the bites are open, 0 to 1.
    var open: CGFloat = 1
    var inset: CGFloat = 0

    func path(in rect: CGRect) -> Path {
        let card = RoundedRectangle(cornerRadius: 30 * scale, style: .continuous).inset(by: inset).path(in: rect)
        guard open > 0 else { return card }
        let bite = 11 * scale * open + inset
        var bites = Path()
        for x in [rect.minX, rect.maxX] {
            bites.addEllipse(in: CGRect(x: x - bite, y: rect.minY + tear - bite, width: bite * 2, height: bite * 2))
        }
        return card.subtracting(bites)
    }

    func inset(by amount: CGFloat) -> TicketShape {
        var next = self
        next.inset += amount
        return next
    }
}

private struct TearLine: Shape {
    let tear: CGFloat
    let ends: CGFloat

    func path(in rect: CGRect) -> Path {
        Path {
            $0.move(to: CGPoint(x: rect.minX + ends, y: tear))
            $0.addLine(to: CGPoint(x: rect.maxX - ends, y: tear))
        }
    }
}

/// The paper alone, which tears open once it has been caught.
private struct Paper: View {
    let clock: StageClock
    let tear: CGFloat
    let scale: CGFloat

    var body: some View {
        let open = motion.tear(ms: clock.entrance)
        TicketShape(tear: tear, scale: scale, open: open).fill(Palette.page)
            .overlay {
                TearLine(tear: tear, ends: 24 * scale)
                    .stroke(Palette.dash, style: StrokeStyle(lineWidth: 2 * scale, dash: [5 * scale, 5 * scale]))
                    // Uncovered from the middle, so the dashes themselves stand still.
                    .mask { Rectangle().scaleEffect(x: open, y: 1) }
            }
            .shade(TicketShape(tear: tear, scale: scale), Palette.paperShade, 0.22, y: 22 * scale, blur: 52 * scale, spread: 0)
            .allowsHitTesting(false)
            .accessibilityHidden(true)
    }
}

/// It falls out of the sky as one piece, with everything that is written on it.
private struct Falling: ViewModifier {
    let clock: StageClock
    let scale: CGFloat
    let screen: CGFloat

    func body(content: Content) -> some View {
        let ms = clock.entrance
        content
            .rotationEffect(.degrees(motion.ticketTilt(ms: ms)))
            .offset(y: motion.ticketDip(ms: ms) * scale - motion.ticketAbove(ms: ms) * screen)
    }
}

/// One line for them all, so the ticket is as large as for one: up to three icons in a fan.
private struct FileStack: View {
    let files: [TaskFile]
    let scale: CGFloat

    var body: some View {
        ZStack(alignment: .leading) {
            ForEach(Array(files.prefix(3).enumerated()).reversed(), id: \.offset) { i, file in
                FileIcon(name: file.look.icon, size: 44 * scale).rotationEffect(.degrees(8 * Double(i))).offset(x: 9 * CGFloat(i) * scale, y: -2 * CGFloat(i) * scale)
            }
        }
        .frame(width: (files.count == 1 ? 44 : files.count == 2 ? 54 : 60) * scale, alignment: .leading)
    }
}

struct Ticket: View {
    let receipt: Receipt
    let scale: CGFloat
    let clock: StageClock
    /// How high the screen is: it comes from above it.
    let screen: CGFloat
    let onMissing: (String) -> Void
    @Environment(\.openURL) private var openURL
    /// Follows the words above it, so large text moves the tear instead of crossing it.
    @State private var tear: CGFloat = 0

    var body: some View {
        VStack(spacing: 0) {
            VStack(spacing: 9 * scale) {
                Text(SubmitTexts.shared.DONE).font(Face.of(42 * scale, .semibold, .largeTitle)).tracking(-2.1 * scale).foregroundStyle(Palette.text)
                    .accessibilityAddTraits(.isHeader)
                Text(receipt.received).font(Face.of(16 * scale, .medium, .body)).foregroundStyle(Palette.muted)
            }
            .multilineTextAlignment(.center)
            .padding(.top, 27 * scale)
            .padding(.bottom, 26 * scale)
            .frame(maxWidth: .infinity, minHeight: 126 * scale, alignment: .top)
            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { tear = $0 }
            VStack(spacing: 0) {
                file
                facts
            }
            .padding(.top, 15 * scale)
            .padding(.bottom, 8 * scale)
        }
        .padding(.horizontal, 22 * scale)
        .background { Paper(clock: clock, tear: tear == 0 ? 126 * scale : tear, scale: scale) }
        .modifier(Falling(clock: clock, scale: scale, screen: screen))
    }

    private var file: some View {
        HStack(spacing: 15 * scale) {
            FileStack(files: receipt.files, scale: scale)
            VStack(alignment: .leading, spacing: 2) {
                Text(receipt.fileTitle).font(Face.of(16.5 * scale, .semibold, .body)).tracking(-0.3).foregroundStyle(Palette.text)
                    .lineLimit(2)
                    .truncationMode(.middle)
                    .fixedSize(horizontal: false, vertical: true)
                Text(receipt.fileLine).font(Face.of(14 * scale, .medium, .subheadline)).foregroundStyle(Palette.muted).lineLimit(2)
            }
            .accessibilityElement(children: .combine)
            Spacer(minLength: 0)
            Image("received").resizable().frame(width: 26 * scale, height: 26 * scale).foregroundStyle(Palette.received)
                // Stamped when the ticket tears open.
                .modifier(Staged(clock: clock) { Pose(alpha: motion.tear(ms: $0), scale: 0.5 + 0.5 * motion.tear(ms: $0)) })
                .accessibilityHidden(true)
        }
    }

    private var facts: some View {
        VStack(spacing: 0) {
            VStack(spacing: 12 * scale) {
                fact("Tugas", receipt.name)
                fact(Texts.shared.COURSE, receipt.course)
                fact(Texts.shared.DUE, receipt.due, receipt.onTime ? Palette.onTime : Palette.text)
            }
            .padding(.top, 19 * scale)
            Button(action: see) {
                Text(SubmitTexts.shared.SEE).font(Face.of(16 * scale, .semibold, .body)).foregroundStyle(Palette.link)
                    .frame(maxWidth: .infinity, minHeight: 48 * scale)
                    .contentShape(.rect)
            }
            .buttonStyle(PressStyle())
            .padding(.top, 6 * scale)
        }
    }

    private func fact(_ label: String, _ value: String, _ ink: Color = Palette.text) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 16 * scale) {
            Text(label).font(Face.of(15 * scale, .medium, .subheadline)).foregroundStyle(Palette.muted)
            Text(value).font(Face.of(15 * scale, .semibold, .subheadline)).tracking(-0.2).foregroundStyle(ink)
                .multilineTextAlignment(.trailing)
                .lineLimit(2)
                .fixedSize(horizontal: false, vertical: true)
                .frame(maxWidth: .infinity, alignment: .trailing)
        }
        .accessibilityElement(children: .combine)
    }

    private func see() {
        guard !receipt.link.isEmpty, let url = URL(string: receipt.link) else { return onMissing(SubmitTexts.shared.SEE) }
        openURL(url)
    }
}

struct NextCard: View {
    let next: NextTask
    let scale: CGFloat
    let action: () -> Void

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 24 * scale, style: .continuous)
        Button(action: action) {
            HStack(spacing: 12 * scale) {
                Image("clock-glass").resizable().frame(width: 46 * scale, height: 46 * scale).accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 1) {
                    Text(SubmitTexts.shared.NEXT).font(Face.of(13.5 * scale, .medium, .subheadline)).foregroundStyle(Palette.momentHint)
                    Text(next.line).font(Face.of(16 * scale, .semibold, .body)).foregroundStyle(Palette.text).lineLimit(2)
                        // Always as high as its words need. Without this it may be cut to one line, and while the card
                        // moves in it was: one line and two in turn, frame after frame.
                        .fixedSize(horizontal: false, vertical: true)
                }
                .multilineTextAlignment(.leading)
                Spacer(minLength: 0)
                Image("next").resizable().frame(width: 18 * scale, height: 18 * scale).foregroundStyle(Palette.text).accessibilityHidden(true)
            }
            .padding(.leading, 12 * scale)
            .padding(.trailing, 14 * scale)
            .padding(.vertical, 10 * scale)
            .frame(maxWidth: .infinity, minHeight: 66 * scale)
            .background(Palette.momentGlass, in: shape)
            .overlay { shape.strokeBorder(Palette.momentLine, lineWidth: 1) }
            .contentShape(shape)
        }
        .buttonStyle(PressStyle())
    }
}
