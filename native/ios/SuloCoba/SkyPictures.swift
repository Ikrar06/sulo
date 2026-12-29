import Shared
import UIKit

/// Another sky's pictures, by name, from files of the app's own. Without one, or where one cannot be read, the ordinary sky stands.
@MainActor
final class SkyPictures {
    let files: [String: String]
    private let theme: SkyTheme
    private let read = NSCache<NSString, UIImage>()

    init(files: [String: String]) {
        self.files = files
        theme = SkyTheme(pictures: Set(files.keys))
        read.countLimit = 2
    }

    func of(_ surface: SkySurface, _ mood: SkyMood) -> (name: String, image: UIImage)? {
        guard let name = theme.picture(surface: surface, mood: mood) else { return nil }
        if let known = read.object(forKey: name as NSString) { return (name, known) }
        guard let image = files[name].flatMap(UIImage.init(contentsOfFile:)) else { return nil }
        read.setObject(image, forKey: name as NSString)
        return (name, image)
    }

    /// "-tema merdeka": the folder of that name in Documents/tema.
    static var sample: SkyPictures {
        let name = UserDefaults.standard.string(forKey: "tema").flatMap { $0.wholeMatch(of: /[a-z0-9-]+/) == nil ? nil : $0 }
        let all = name.flatMap { try? FileManager.default.contentsOfDirectory(at: .documentsDirectory.appending(path: "tema/\($0)"), includingPropertiesForKeys: nil) } ?? []
        let pictures = all.filter { $0.pathExtension == "webp" }.map { ($0.deletingPathExtension().lastPathComponent, $0.path) }
        return SkyPictures(files: Dictionary(pictures) { $1 })
    }
}
