import Shared
import SwiftUI

/// Draws what the core works out for a moment: the outline is sharp at any size, the soft colours are bent along with it.
extension GraphicsContext {
    /// `foot` is where its foot stands; `unit` is how many points one drawn pixel is.
    func mascot(_ moment: MascotMoment, foot: CGPoint, unit: CGFloat) {
        let drawn = Mascot.shared.draw(pose: moment.pose, eyes: moment.eyes)
        var at = self
        at.translateBy(x: foot.x, y: foot.y)
        at.scaleBy(x: unit * Mascot.shared.DRAWN, y: unit * Mascot.shared.DRAWN)
        at.rotate(by: .degrees(moment.tilt))
        var body = at
        body.clip(to: Self.curves(drawn.outline))
        body.withCGContext { FlameSkin.lay($0, mesh: drawn.mesh, pose: moment.pose) }
        for eye in drawn.eyes { at.eye(eye) }
        for groove in drawn.grooves { at.groove(groove) }
    }

    /// A hole in the flame, lit from its own outline.
    private func eye(_ eye: MascotEye) {
        let hole = Self.rounded(eye.points)
        // The ledge under it catches the light: the same outline, a few times, each a little lower.
        for i in (1 ... 5).reversed() {
            var lower = self
            lower.translateBy(x: 0, y: CGFloat(i) * (0.55 + 1.35 * CGFloat(eye.thick)))
            lower.fill(hole, with: .color(Flame.ledge.opacity(0.13)))
        }
        let rim = Gradient(stops: [.init(color: Flame.rim.opacity(0.12), location: 0), .init(color: Flame.rim.opacity(0.35), location: 0.5), .init(color: Flame.lip.opacity(0.95), location: 1)])
        stroke(hole, with: .linearGradient(rim, startPoint: CGPoint(x: 0, y: CGFloat(eye.top)), endPoint: CGPoint(x: 0, y: CGFloat(eye.bottom))), style: StrokeStyle(lineWidth: 5, lineJoin: .round))
        fill(hole, with: .color(Flame.deep))
        var inside = self
        inside.clip(to: hole)
        inside.glow(eye, 0.95 * eye.open, middle: -0.7, squeeze: 1, from: 0.55, to: 1.65)
        inside.glow(eye, 0.95 * eye.star, middle: -0.7, squeeze: 1, from: 0.35, to: 1.65)
        inside.glow(eye, 0.9 * eye.happy, middle: 1.25, squeeze: 1, from: 1.75, to: 1)
        inside.glow(eye, 0.9 * eye.sleep, middle: -1, squeeze: 1.25, from: 1.2, to: 2)
    }

    /// Its floor glows along the lower lip: rings around a point above it, or below it for a smile, whose lip bends the other way.
    private func glow(_ eye: MascotEye, _ alpha: Float, middle: CGFloat, squeeze: CGFloat, from: Float, to: Float) {
        guard alpha >= 0.01 else { return }
        let reach = max(from, to)
        let stops = (0 ... 16).map { i in
            let at = Float(i) / 16
            let much = to > from ? MascotKt.smoothly(from: from, to: to, at: at * reach) : 1 - MascotKt.smoothly(from: to, to: from, at: at * reach)
            return Gradient.Stop(color: Flame.floor.opacity(Double(min(1, max(0, alpha * much)))), location: CGFloat(at))
        }
        var at = self
        at.translateBy(x: CGFloat(eye.left + eye.right) / 2, y: CGFloat(eye.top + eye.bottom) / 2)
        at.scaleBy(x: max(0.01, CGFloat(eye.right - eye.left) / 2 / squeeze), y: max(0.01, CGFloat(eye.bottom - eye.top) / 2))
        at.fill(
            Path(CGRect(x: -4, y: -4, width: 8, height: 8)),
            with: .radialGradient(Gradient(stops: stops), center: CGPoint(x: 0, y: middle), startRadius: 0, endRadius: CGFloat(reach))
        )
    }

    private func groove(_ groove: MascotGroove) {
        let points = groove.points
        func point(_ i: Int32) -> CGPoint { CGPoint(x: CGFloat(points.get(index: i)), y: CGFloat(points.get(index: i + 1))) }
        let line = Path {
            $0.move(to: point(0))
            for i in stride(from: Int32(2), to: points.size, by: 2) { $0.addLine(to: point(i)) }
        }
        let width = CGFloat(groove.width)
        for i in (1 ... 4).reversed() {
            var lower = self
            lower.translateBy(x: 0, y: CGFloat(i) * 1.5)
            lower.stroke(line, with: .color(Flame.ledge.opacity(0.2)), style: StrokeStyle(lineWidth: width + 1, lineCap: .round, lineJoin: .round))
        }
        let fades = Gradient(stops: [.init(color: Flame.deep, location: 0), .init(color: Color(hex: 0x1E0907), location: 0.45), .init(color: Color(hex: 0x4A130D), location: 1)])
        stroke(
            line, with: .linearGradient(fades, startPoint: CGPoint(x: 0, y: CGFloat(groove.top)), endPoint: CGPoint(x: 0, y: CGFloat(groove.bottom))),
            style: StrokeStyle(lineWidth: width, lineCap: .round, lineJoin: .round)
        )
    }

    /// Bits of fire: round while they float, a drop while they fly. `middle`: of Sulo's box.
    func embers(_ embers: [Ember], middle: CGPoint, unit: CGFloat) {
        for ember in embers where ember.r > 0 {
            let r = ember.r * unit
            let back = max(r, ember.tail * unit)
            let drop = min(1, (back / r - 1) / 1.5)
            let (cx, cy) = (-(r + (back * 0.7 - r) * drop), r * (0.552 + (0.2 - 0.552) * drop))
            var at = self
            at.translateBy(x: middle.x + ember.x * unit, y: middle.y + ember.y * unit)
            at.rotate(by: .degrees(ember.turn))
            let shape = Path {
                $0.move(to: CGPoint(x: 0, y: -r))
                $0.addCurve(to: CGPoint(x: r, y: 0), control1: CGPoint(x: r * 0.552, y: -r), control2: CGPoint(x: r, y: -r * 0.552))
                $0.addCurve(to: CGPoint(x: 0, y: r), control1: CGPoint(x: r, y: r * 0.552), control2: CGPoint(x: r * 0.552, y: r))
                $0.addCurve(to: CGPoint(x: -back, y: 0), control1: CGPoint(x: -r * 0.552, y: r), control2: CGPoint(x: cx, y: cy))
                $0.addCurve(to: CGPoint(x: 0, y: -r), control1: CGPoint(x: cx, y: -cy), control2: CGPoint(x: -r * 0.552, y: -r))
                $0.closeSubpath()
            }
            at.fill(shape, with: .linearGradient(Flame.embers[Int(ember.colour)], startPoint: CGPoint(x: -back, y: 0), endPoint: CGPoint(x: r, y: 0)))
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

    /// Through the middles between the points, which bend it there.
    private static func rounded(_ points: KotlinFloatArray) -> Path {
        let n = Int(points.size) / 2
        let all = (0 ..< n).map { CGPoint(x: CGFloat(points.get(index: Int32(2 * $0))), y: CGFloat(points.get(index: Int32(2 * $0 + 1)))) }
        func middle(_ i: Int) -> CGPoint { CGPoint(x: (all[i % n].x + all[(i + 1) % n].x) / 2, y: (all[i % n].y + all[(i + 1) % n].y) / 2) }
        return Path {
            $0.move(to: middle(0))
            for i in 1 ... n { $0.addQuadCurve(to: middle(i), control: all[i % n]) }
            $0.closeSubpath()
        }
    }
}

/// Sulo standing still, at `scale` of the size it is drawn in.
struct StillSulo: View {
    let mood: MascotMood
    let scale: CGFloat

    var body: some View {
        let moment = MascotMoodKt.still(mood: mood)
        Canvas { context, _ in
            context.mascot(moment, foot: CGPoint(x: Mascot.shared.FOOT_X * scale, y: Mascot.shared.FOOT_Y * scale), unit: scale)
        }
        .frame(width: Celebration.shared.MASCOT_WIDTH * scale, height: Celebration.shared.MASCOT_HEIGHT * scale)
        .accessibilityHidden(true)
    }
}

/// The colours of the flame, one small picture for each shade, cut into the cells that the core bends. iOS cannot bend a picture itself.
private enum FlameSkin {
    private struct Cell {
        let picture: CGImage
        /// Its place, where the cell itself is 0 to 1 both ways. A little more, so no seam shows between two.
        let room: CGRect
    }

    private static let columns = Int(Mascot.shared.COLUMNS)
    private static let rows = Int(Mascot.shared.ROWS)
    private static let shades = ["flame-normal", "flame-bright", "flame-alarm", "flame-dim", "flame-blue"].map(cells)

    private static func cells(_ name: String) -> [Cell] {
        guard let whole = UIImage(named: name)?.cgImage else { return [] }
        let (wide, high) = (CGFloat(whole.width) / CGFloat(columns), CGFloat(whole.height) / CGFloat(rows))
        let all = CGRect(x: 0, y: 0, width: whole.width, height: whole.height)
        return (0 ..< rows * columns).compactMap { i in
            let own = CGRect(x: CGFloat(i % columns) * wide, y: CGFloat(i / columns) * high, width: wide, height: high)
            let cut = own.insetBy(dx: -1, dy: -1).integral.intersection(all)
            return whole.cropping(to: cut).map {
                Cell(picture: $0, room: CGRect(x: (cut.minX - own.minX) / wide, y: (cut.minY - own.minY) / high, width: cut.width / wide, height: cut.height / high))
            }
        }
    }

    /// The other shades melt over the first one, each as a whole; what one covers entirely is not drawn.
    static func lay(_ context: CGContext, mesh: KotlinFloatArray, pose: MascotPose) {
        let much = [1, pose.bright, pose.alarm, pose.dim, pose.blue]
        let first = much.lastIndex { $0 >= 0.996 } ?? 0
        let corners = (0 ..< (columns + 1) * (rows + 1)).map { CGPoint(x: CGFloat(mesh.get(index: Int32(2 * $0))), y: CGFloat(mesh.get(index: Int32(2 * $0 + 1)))) }
        context.interpolationQuality = .medium
        for i in first ..< much.count where much[i] >= 0.004 && shades[i].count == rows * columns {
            context.saveGState()
            context.setAlpha(min(1, much[i]))
            if i > first { context.beginTransparencyLayer(auxiliaryInfo: nil) }
            for (cell, at) in shades[i].enumerated() { draw(at, cell, corners, context) }
            if i > first { context.endTransparencyLayer() }
            context.restoreGState()
        }
    }

    private static func draw(_ cell: Cell, _ index: Int, _ corners: [CGPoint], _ context: CGContext) {
        let at = index / columns * (columns + 1) + index % columns
        let (a, b, c, d) = (corners[at], corners[at + 1], corners[at + columns + 1], corners[at + columns + 2])
        let across = CGVector(dx: (b.x - a.x + d.x - c.x) / 2, dy: (b.y - a.y + d.y - c.y) / 2)
        let down = CGVector(dx: (c.x - a.x + d.x - b.x) / 2, dy: (c.y - a.y + d.y - b.y) / 2)
        let start = CGPoint(x: (a.x + b.x + c.x + d.x) / 4 - (across.dx + down.dx) / 2, y: (a.y + b.y + c.y + d.y) / 4 - (across.dy + down.dy) / 2)
        context.saveGState()
        context.concatenate(CGAffineTransform(a: across.dx, b: across.dy, c: down.dx, d: down.dy, tx: start.x, ty: start.y))
        // Core Graphics stands a picture on its lower edge, and here y goes down.
        context.translateBy(x: cell.room.minX, y: cell.room.maxY)
        context.scaleBy(x: cell.room.width, y: -cell.room.height)
        context.draw(cell.picture, in: CGRect(x: 0, y: 0, width: 1, height: 1))
        context.restoreGState()
    }
}

private enum Flame {
    static let deep = Color(hex: 0x160706)
    static let floor = Color(hex: 0x5E1A11)
    static let ledge = Color(hex: 0xFFD0A4)
    static let rim = Color(hex: 0xFFC48C)
    static let lip = Color(hex: 0xFFD9B4)
    /// Deep at the tail, light at the head.
    static let embers = [(0xFFB52E, 0xFFE08A), (0xFF8A3D, 0xFFC765), (0xF2602E, 0xFFAC63)].map { Gradient(colors: [Color(hex: $0.0), Color(hex: $0.1)]) }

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

private extension Color {
    init(hex: Int) { self.init(red: Double(hex >> 16 & 0xFF) / 255, green: Double(hex >> 8 & 0xFF) / 255, blue: Double(hex & 0xFF) / 255) }
}
