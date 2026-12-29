import Foundation
import Shared
import UniformTypeIdentifiers

/// The files the student picked, as copies of Sulo's own: the picker's permission ends with the picker, and a file goes up later.
/// On the phone itself a copy takes no extra room. Here until Sulo starts again, because a file that did not arrive can be sent once more.
enum PickedFiles {
    private static let folder = FileManager.default.temporaryDirectory.appending(path: "pilihan", directoryHint: .isDirectory)

    static func empty() { try? FileManager.default.removeItem(at: folder) }

    /// What the network is told, by the file's name; empty when iOS does not know it, and SIKOLA goes by the name.
    static func type(of name: String) -> String { UTType(filenameExtension: (name as NSString).pathExtension)?.preferredMIMEType ?? "" }

    /// Off the main thread: a file in iCloud may have to be fetched first. Without a size it cannot be read.
    fileprivate static func copy(_ url: URL) -> (bytes: Int64?, path: String) {
        let allowed = url.startAccessingSecurityScopedResource()
        defer { if allowed { url.stopAccessingSecurityScopedResource() } }
        let place = folder.appending(path: UUID().uuidString)
        var trouble: NSError?
        var bytes: Int64?
        NSFileCoordinator().coordinate(readingItemAt: url, options: [], error: &trouble) { source in
            do {
                try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true, attributes: [.protectionKey: FileProtectionType.completeUntilFirstUserAuthentication])
                try FileManager.default.copyItem(at: source, to: place)
                bytes = try place.resourceValues(forKeys: [.fileSizeKey]).fileSize.map(Int64.init)
            } catch {
                bytes = nil
            }
        }
        return (bytes, place.path)
    }
}

/// What the picker gave, in the order it was chosen.
func read(_ urls: [URL]) async -> [PickedFile] {
    var files: [PickedFile] = []
    for url in urls {
        let copy = await Task.detached { PickedFiles.copy(url) }.value
        files.append(PickedFile(name: url.lastPathComponent, bytes: copy.bytes.map { KotlinLong(value: $0) }, type: PickedFiles.type(of: url.lastPathComponent), source: copy.path))
    }
    return files
}
