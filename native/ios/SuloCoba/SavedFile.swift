import QuickLook
import Shared
import UIKit

/// A saved material, shown by iOS itself on top of Sulo. The file stays where it is; sharing it is up to the student.
@MainActor
final class SavedFile: NSObject, QLPreviewControllerDataSource, QLPreviewControllerDelegate {
    private final class Item: NSObject, QLPreviewItem, @unchecked Sendable {
        let previewItemURL: URL?
        let previewItemTitle: String?
        init(_ url: URL, _ title: String) { previewItemURL = url; previewItemTitle = title }
    }

    /// The controller itself holds on to nobody.
    private static var shown: SavedFile?
    private let item: Item

    private init(_ item: Item) { self.item = item }

    /// False when iOS has no way to show it.
    static func open(path: String, name: String) -> Bool {
        let item = Item(URL(fileURLWithPath: path), name)
        guard QLPreviewController.canPreview(item), let top = UIApplication.shared.topController else { return false }
        let source = SavedFile(item)
        let page = QLPreviewController()
        page.dataSource = source
        page.delegate = source
        shown = source
        top.present(page, animated: true)
        return true
    }

    nonisolated func numberOfPreviewItems(in controller: QLPreviewController) -> Int { 1 }
    nonisolated func previewController(_ controller: QLPreviewController, previewItemAt index: Int) -> any QLPreviewItem { MainActor.assumeIsolated { item } }
    nonisolated func previewControllerDidDismiss(_ controller: QLPreviewController) { MainActor.assumeIsolated { Self.shown = nil } }
}

private extension UIApplication {
    /// The page or sheet that is on top now.
    var topController: UIViewController? {
        let window = connectedScenes.compactMap { ($0 as? UIWindowScene)?.windows.first { $0.isKeyWindow } }.first
        var top = window?.rootViewController
        while let next = top?.presentedViewController { top = next }
        return top
    }
}
