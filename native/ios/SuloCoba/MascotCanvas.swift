import Shared
import SwiftUI

/// Draws what the core works out for a moment. Everything is a path at the screen's own size, so nothing is ever soft.
extension GraphicsContext {
    /// `foot` is where its foot stands; `unit` is how many points one drawn pixel is.
    func mascot(_ moment: MascotMoment, foot: CGPoint, unit: CGFloat) {
        let drawn = Mascot.shared.draw(pose: moment.pose, eyes: moment.eyes)
        var at = self
        at.translateBy(x: foot.x, y: foot.y)
        at.scaleBy(x: unit, y: unit)
        at.rotate(by: .degrees(moment.tilt))
        at.fill(Self.curves(drawn.back), with: Flame.back)
        at.fill(Self.curves(drawn.front), with: Flame.front)
        at.fill(Self.curves(drawn.face), with: Flame.face)
        for eye in [drawn.leftEye, drawn.rightEye] {
            let shape = Self.curves(eye)
            at.fill(shape, with: .color(.white))
            if drawn.eyeRound > 0 {
                at.stroke(shape, with: .color(.white), style: StrokeStyle(lineWidth: CGFloat(drawn.eyeRound), lineJoin: .round))
            }
        }
    }

    /// `origin` is where the core's zero lies.
    func stars(_ sparks: [Spark], origin: CGPoint, unit: CGFloat) {
        for spark in sparks where spark.shown > 0 && spark.size > 0 {
            var at = self
            at.translateBy(x: origin.x + spark.x * unit, y: origin.y + spark.y * unit)
            at.rotate(by: .degrees(spark.turn))
            // The star is drawn 22 across, from its corner.
            let size = spark.size * unit / 22
            at.scaleBy(x: size, y: size)
            at.translateBy(x: -11, y: -11)
            at.opacity = min(1, spark.shown)
            at.fill(Flame.star, with: .color(tone(spark.tone)))
        }
    }

    private func tone(_ tone: StarTone) -> Color {
        switch tone {
        case .gold: Palette.starGold
        case .orange: Palette.starOrange
        default: .white
        }
    }

    static func curves(_ points: KotlinFloatArray) -> Path {
        func at(_ i: Int32) -> CGPoint { CGPoint(x: CGFloat(points.get(index: i)), y: CGFloat(points.get(index: i + 1))) }
        return Path {
            $0.move(to: at(0))
            for i in stride(from: Int32(2), to: points.size, by: 6) { $0.addCurve(to: at(i + 4), control1: at(i), control2: at(i + 2)) }
            $0.closeSubpath()
        }
    }
}

private enum Flame {
    private static let yellow = Color(red: 1, green: 0xD2 / 255, blue: 0x4A / 255)
    private static let orange = Color(red: 1, green: 0x9A / 255, blue: 0x1F / 255)
    private static let red = Color(red: 1, green: 0x4F / 255, blue: 0x33 / 255)
    static let face = GraphicsContext.Shading.color(Color(red: 0x0B / 255, green: 0x0B / 255, blue: 0x10 / 255))
    static let back = GraphicsContext.Shading.linearGradient(
        Gradient(colors: [yellow, orange]), startPoint: CGPoint(x: 47.7, y: -166.2), endPoint: CGPoint(x: -29.3, y: -19.8)
    )
    static let front = GraphicsContext.Shading.linearGradient(
        Gradient(colors: [yellow, orange, red]), startPoint: CGPoint(x: 45.6, y: -196.9), endPoint: CGPoint(x: -60.1, y: 0.6)
    )

    /// One of the stars around the mascot, in a frame of 22 by 22.
    static let star = Path {
        $0.move(to: CGPoint(x: 12.7191, y: 1.25037))
        $0.addCurve(to: CGPoint(x: 20.7496, y: 12.7191), control1: CGPoint(x: 12.7647, y: 7.96021), control2: CGPoint(x: 14.46, y: 10.3814))
        $0.addCurve(to: CGPoint(x: 9.28091, y: 20.7496), control1: CGPoint(x: 14.0398, y: 12.7646), control2: CGPoint(x: 11.6186, y: 14.4599))
        $0.addCurve(to: CGPoint(x: 1.25043, y: 9.28085), control1: CGPoint(x: 9.23537, y: 14.0397), control2: CGPoint(x: 7.54004, y: 11.6185))
        $0.addCurve(to: CGPoint(x: 12.7191, y: 1.25037), control1: CGPoint(x: 7.96027, y: 9.23531), control2: CGPoint(x: 10.3814, y: 7.53998))
        $0.closeSubpath()
    }
}
