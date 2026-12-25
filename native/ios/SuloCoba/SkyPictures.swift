import Shared
import UIKit

/// Another sky's pictures, read from a folder of the app's own. Without one, or where one cannot be read, the ordinary sky stands.
@MainActor
final class SkyPictures {
    private let folder: URL?
    private let theme: SkyTheme
    private let read = NSCache<NSString, UIImage>()

    init(folder: URL?) {
        self.folder = folder
        let files = folder.flatMap { try? FileManager.default.contentsOfDirectory(at: $0, includingPropertiesForKeys: nil) } ?? []
        theme = SkyTheme(pictures: Set(files.filter { $0.pathExtension == "webp" }.map { $0.deletingPathExtension().lastPathComponent }))
        read.countLimit = 2
    }

    func of(_ surface: SkySurface, _ mood: SkyMood) -> (name: String, image: UIImage)? {
        guard let folder, let name = theme.picture(surface: surface, mood: mood) else { return nil }
        if let known = read.object(forKey: name as NSString) { return (name, known) }
        guard let image = UIImage(contentsOfFile: folder.appending(path: "\(name).webp").path) else { return nil }
        read.setObject(image, forKey: name as NSString)
        return (name, image)
    }

    /// "-tema merdeka": the folder of that name in Documents/tema.
    static var sample: SkyPictures {
        let name = UserDefaults.standard.string(forKey: "tema").flatMap { $0.wholeMatch(of: /[a-z0-9-]+/) == nil ? nil : $0 }
        return SkyPictures(folder: name.map { URL.documentsDirectory.appending(path: "tema/\($0)") })
    }
}
