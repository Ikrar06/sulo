import UIKit
import UniformTypeIdentifiers

/// "Sulo" in the share menu. It only carries the files over and opens the app; which task they are for is asked there.
@objc(ShareController)
final class ShareController: UIViewController {
    private let words = UILabel()
    private let hint = UILabel()
    private let spinner = UIActivityIndicatorView(style: .medium)
    private let button = UIButton(type: .system)
    private var door: ShareDoor?
    private var folder: URL?
    private var visited = false
    private var ended = false
    /// Held until the files are over: the phone may otherwise put this extension to sleep once the app is in front.
    private let handedOver = DispatchSemaphore(value: 0)

    override func viewDidLoad() {
        super.viewDidLoad()
        draw()
        Task { await handOver() }
    }

    override func viewDidDisappear(_ animated: Bool) {
        super.viewDidDisappear(animated)
        // Pulled down while the files were still being opened.
        if !visited { end() }
    }

    private func handOver() async {
        let place = FileManager.default.temporaryDirectory.appending(path: UUID().uuidString, directoryHint: .isDirectory)
        folder = place
        try? FileManager.default.createDirectory(at: place, withIntermediateDirectories: true)
        let given = (extensionContext?.inputItems as? [NSExtensionItem] ?? []).flatMap { $0.attachments ?? [] }.prefix(Handover.mostFiles)
        var files: [(item: SharedItem, place: URL?)] = []
        for (i, provider) in given.enumerated() { files.append(await take(provider, into: place.appending(path: "\(i)"))) }
        guard !ended else { return }
        let door = ShareDoor(files) { [weak self] in
            Task { @MainActor in self?.visited = true }
        } onDone: { [weak self] _ in
            Task { @MainActor in self?.end() }
        }
        self.door = door
        guard let port = await door.open(), let address = Handover.address(port: port, key: door.key), !ended else { return stayed() }
        stayAwake()
        guard open(address) else { return stayed() }
        try? await Task.sleep(for: .seconds(6))
        if !visited { stayed() }
    }

    /// A copy of our own, because the system takes its own back at once.
    private func take(_ provider: NSItemProvider, into place: URL) async -> (item: SharedItem, place: URL?) {
        let unread = SharedItem(name: provider.suggestedName ?? "File", bytes: nil, follows: 0)
        return await withCheckedContinuation { done in
            _ = provider.loadFileRepresentation(forTypeIdentifier: UTType.data.identifier) { url, _ in
                guard let url, let size = try? url.resourceValues(forKeys: [.fileSizeKey]).fileSize else { return done.resume(returning: (unread, nil)) }
                let name = url.lastPathComponent
                guard size <= Handover.mostBytes else { return done.resume(returning: (SharedItem(name: name, bytes: size, follows: 0), nil)) }
                do {
                    try FileManager.default.copyItem(at: url, to: place)
                    done.resume(returning: (SharedItem(name: name, bytes: size, follows: size), place))
                } catch {
                    done.resume(returning: (unread, nil))
                }
            }
        }
    }

    /// There is no official way for a share extension to open its app. This one works, and `stayed` is there for when it does not.
    private func open(_ address: URL) -> Bool {
        var next: UIResponder? = self
        while let one = next {
            if let app = one as? UIApplication {
                app.open(address, options: [:])
                return true
            }
            next = one.next
        }
        return false
    }

    private func stayAwake() {
        let handedOver = handedOver
        ProcessInfo.processInfo.performExpiringActivity(withReason: "Menyerahkan file ke Sulo") { expired in
            // Called a second time when the phone wants it to stop.
            if expired { handedOver.signal() } else { _ = handedOver.wait(timeout: .now() + 60) }
        }
    }

    private func end() {
        guard !ended else { return }
        ended = true
        door?.close()
        handedOver.signal()
        if let folder { try? FileManager.default.removeItem(at: folder) }
        extensionContext?.completeRequest(returningItems: nil)
    }

    /// Sulo did not open: say what does work instead of turning for ever.
    private func stayed() {
        guard !ended else { return }
        spinner.stopAnimating()
        words.text = "Sulo belum terbuka"
        hint.text = "Buka tugasnya di Sulo, lalu pilih filenya di sana, ya."
        hint.isHidden = false
        button.setTitle("Tutup", for: .normal)
        UIAccessibility.post(notification: .screenChanged, argument: words)
    }

    private func draw() {
        view.backgroundColor = UIColor { $0.userInterfaceStyle == .dark ? UIColor(red: 0.102, green: 0.153, blue: 0.267, alpha: 1) : .white }
        let ink = UIColor { $0.userInterfaceStyle == .dark ? UIColor(red: 0.945, green: 0.961, blue: 0.996, alpha: 1) : UIColor(red: 0.059, green: 0.145, blue: 0.278, alpha: 1) }
        words.text = "Membuka Sulo"
        words.font = .preferredFont(forTextStyle: .headline)
        words.textColor = ink
        hint.font = .preferredFont(forTextStyle: .subheadline)
        hint.textColor = ink.withAlphaComponent(0.72)
        hint.isHidden = true
        for label in [words, hint] {
            label.numberOfLines = 0
            label.textAlignment = .center
            label.adjustsFontForContentSizeCategory = true
        }
        button.setTitle("Batal", for: .normal)
        button.titleLabel?.font = .preferredFont(forTextStyle: .headline)
        button.tintColor = ink
        button.addAction(UIAction { [weak self] _ in self?.end() }, for: .touchUpInside)
        spinner.color = ink
        spinner.startAnimating()
        let stack = UIStackView(arrangedSubviews: [spinner, words, hint, button])
        stack.axis = .vertical
        stack.alignment = .center
        stack.spacing = 12
        stack.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(stack)
        NSLayoutConstraint.activate([
            stack.centerYAnchor.constraint(equalTo: view.centerYAnchor),
            stack.leadingAnchor.constraint(equalTo: view.layoutMarginsGuide.leadingAnchor, constant: 16),
            stack.trailingAnchor.constraint(equalTo: view.layoutMarginsGuide.trailingAnchor, constant: -16),
            button.heightAnchor.constraint(greaterThanOrEqualToConstant: 44),
            button.widthAnchor.constraint(greaterThanOrEqualToConstant: 88),
        ])
    }
}
