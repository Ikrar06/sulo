import Shared
import UIKit

/// Two ways of looking at "Terkumpul" that a screen recording cannot give. Both only answer to a launch argument.
/// "-ukur YES" writes down how long every frame took; "-bingkai YES" saves each sixtieth of a second as a picture.
@MainActor
final class StageTrial {
    static let measures = UserDefaults.standard.bool(forKey: "ukur")
    static let films = UserDefaults.standard.bool(forKey: "bingkai")
    static let step = 1000.0 / 60

    private var gaps: [Double] = []
    private var told = false
    private var cues: [String] = []

    func heard(_ cue: CelebrationCue, _ played: Bool, ms: Double) {
        guard Self.measures else { return }
        cues.append("\(cue.file) \(Int(ms)) \(played ? "berbunyi" : "DIAM")")
        try? cues.joined(separator: "\n").write(to: .temporaryDirectory.appending(path: "bunyi.txt"), atomically: true, encoding: .utf8)
    }

    func beat(_ gap: Double, ms: Double) {
        guard Self.measures, !told else { return }
        gaps.append(gap)
        guard ms >= CelebrationMotion.shared.ALIVE_MS else { return }
        told = true
        let text = gaps.map { String(format: "%.1f", $0) }.joined(separator: "\n")
        try? text.write(to: .temporaryDirectory.appending(path: "ukur.txt"), atomically: true, encoding: .utf8)
    }

    private static var frames = 0
    private static var longest = 0.0
    private static var late: [String] = []
    private static let began = CACurrentMediaTime()

    /// How many frames the clocks counted, and each that took longer than three should.
    static func frame(_ gap: Double) {
        guard measures else { return }
        frames += 1
        longest = max(longest, gap)
        if gap > 50 { late.append(String(format: "%.2f s: %.0f ms (frame %d)", CACurrentMediaTime() - began, gap, frames)) }
        guard gap > 50 || frames % 60 == 0 else { return }
        let text = (late + [String(format: "%d frames, longest %.0f ms", frames, longest)]).joined(separator: "\n")
        try? text.write(to: .temporaryDirectory.appending(path: "lambat.txt"), atomically: true, encoding: .utf8)
    }

    /// The clock only goes on once the picture is saved, so not one is missing however long it takes.
    static func film(until end: Double, show: @escaping (Double) -> Void) {
        let folder = URL.temporaryDirectory.appending(path: "bingkai")
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        Task {
            var number = 0
            while Double(number) * step < end {
                show(Double(number) * step)
                try? await Task.sleep(for: .milliseconds(20))
                let file = folder.appending(path: String(format: "%04d.jpg", number))
                try? picture()?.write(to: file)
                number += 1
            }
            try? Data().write(to: folder.appending(path: "selesai"))
        }
    }

    private static func picture() -> Data? {
        let scene = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first
        guard let windows = scene?.windows.filter({ !$0.isHidden }).sorted(by: { $0.windowLevel < $1.windowLevel }), let first = windows.first else { return nil }
        let format = UIGraphicsImageRendererFormat()
        format.scale = 2
        return UIGraphicsImageRenderer(bounds: first.bounds, format: format).jpegData(withCompressionQuality: 0.92) { _ in
            for window in windows { window.drawHierarchy(in: window.bounds, afterScreenUpdates: true) }
        }
    }
}
