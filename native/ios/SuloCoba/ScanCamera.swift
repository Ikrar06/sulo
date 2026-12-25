@preconcurrency import AVFoundation
import Observation
import Shared
import SwiftUI

/// The back camera, looking for QR codes and nothing else. No picture is ever kept.
@MainActor
@Observable
final class Lens: NSObject {
    private(set) var torch = false
    private(set) var hasTorch = false
    private(set) var zoom: CGFloat = 1
    /// How far this phone's own camera reaches.
    private(set) var most: CGFloat = 1
    @ObservationIgnored let session = AVCaptureSession()
    @ObservationIgnored private(set) var camera: AVCaptureDevice?
    @ObservationIgnored private var onRead: (String) -> Void = { _ in }
    @ObservationIgnored private var closed = false
    /// Starting and stopping take a moment each, and must not overtake one another.
    @ObservationIgnored private let queue = DispatchQueue(label: "sulo.camera")

    /// Asks for the camera at the first scan, then opens it.
    func open(onRead: @escaping (String) -> Void, refused: () -> Void, none: () -> Void) async {
        self.onRead = onRead
        // Where there is a telephoto lens the phone changes to it by itself as the zoom goes up: sharper than enlarging.
        guard let camera = AVCaptureDevice.default(.builtInDualCamera, for: .video, position: .back)
            ?? AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back) else { return none() }
        guard await AVCaptureDevice.requestAccess(for: .video) else { return refused() }
        // Closed while the phone was asking.
        guard !closed, self.camera == nil else { return }
        let found = AVCaptureMetadataOutput()
        guard let input = try? AVCaptureDeviceInput(device: camera), session.canAddInput(input), session.canAddOutput(found) else { return none() }
        session.beginConfiguration()
        session.addInput(input)
        session.addOutput(found)
        // Codes are read from a seat, off the screen at the front of a hall: as sharp as this camera can.
        if let sharpest = [AVCaptureSession.Preset.hd4K3840x2160, .hd1920x1080].first(where: session.canSetSessionPreset) { session.sessionPreset = sharpest }
        session.commitConfiguration()
        guard found.availableMetadataObjectTypes.contains(.qr) else { return none() }
        found.metadataObjectTypes = [.qr]
        found.setMetadataObjectsDelegate(self, queue: .main)
        self.camera = camera
        most = min(camera.activeFormat.videoMaxZoomFactor, CGFloat(ScanZoom.shared.MOST))
        hasTorch = camera.hasTorch
        queue.async { [session] in session.startRunning() }
    }

    func close() {
        closed = true
        onRead = { _ in }
        if torch { toggleTorch() }
        queue.async { [session] in if session.isRunning { session.stopRunning() } }
    }

    func toggleTorch() {
        change { $0.torchMode = torch ? .off : .on }
        torch = camera?.torchMode == .on
    }

    /// The trial shows the zoom on a machine without a camera too.
    func pretend() { most = CGFloat(ScanZoom.shared.MOST) }

    func zoom(to factor: CGFloat) {
        let next = min(max(factor, 1), most)
        change { $0.videoZoomFactor = next }
        zoom = next
    }

    private func change(_ act: (AVCaptureDevice) -> Void) {
        guard let camera, (try? camera.lockForConfiguration()) != nil else { return }
        act(camera)
        camera.unlockForConfiguration()
    }
}

extension Lens: AVCaptureMetadataOutputObjectsDelegate {
    nonisolated func metadataOutput(_ output: AVCaptureMetadataOutput, didOutput objects: [AVMetadataObject], from connection: AVCaptureConnection) {
        guard let text = objects.lazy.compactMap({ ($0 as? AVMetadataMachineReadableCodeObject)?.stringValue }).first else { return }
        // The delegate was given the main queue.
        MainActor.assumeIsolated { onRead(text) }
    }
}

/// The live picture. It stays upright however an iPad is turned.
struct LivePicture: UIViewRepresentable {
    let lens: Lens
    /// Known once the camera is open.
    let camera: AVCaptureDevice?

    func makeUIView(context: Context) -> PictureView {
        let view = PictureView()
        view.picture.session = lens.session
        view.picture.videoGravity = .resizeAspectFill
        return view
    }

    func updateUIView(_ view: PictureView, context: Context) { view.follow(camera) }
}

final class PictureView: UIView {
    override class var layerClass: AnyClass { AVCaptureVideoPreviewLayer.self }
    var picture: AVCaptureVideoPreviewLayer { layer as! AVCaptureVideoPreviewLayer }
    private var turning: AVCaptureDevice.RotationCoordinator?
    private var watching: NSKeyValueObservation?

    func follow(_ camera: AVCaptureDevice?) {
        guard let camera, turning == nil else { return }
        let turning = AVCaptureDevice.RotationCoordinator(device: camera, previewLayer: picture)
        self.turning = turning
        watching = turning.observe(\.videoRotationAngleForHorizonLevelPreview, options: [.initial, .new]) { [weak self] _, change in
            guard let angle = change.newValue else { return }
            Task { @MainActor in self?.turn(angle) }
        }
    }

    private func turn(_ angle: CGFloat) {
        if let connection = picture.connection, connection.isVideoRotationAngleSupported(angle) { connection.videoRotationAngle = angle }
    }
}
