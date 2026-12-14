import SwiftUI
import AVFoundation

/// Full-screen QR code scanner.
///
/// Twin of `QrLoginScanner.android.kt`: CameraX + ZXing there, `AVCaptureMetadataOutput` here, which
/// already decodes the QR by itself and needs no library.
///
/// `onScanned` is called **only once**. The code stays in front of the camera long after it has
/// been read, and without the latch there would be thirty reads per second.
struct QRScannerView: View {
    let onScanned: (String) -> Void
    let onDismiss: () -> Void

    @State private var permission: CameraPermission = .undetermined

    enum CameraPermission {
        case undetermined, granted, denied
    }

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()

            switch permission {
            case .granted:
                CameraPreview(onScanned: onScanned)
                    .ignoresSafeArea()
                scannerOverlay
            case .denied:
                permissionDeniedMessage
            case .undetermined:
                // The system dialog is on top; nothing needs to be drawn.
                EmptyView()
            }

            VStack {
                HStack {
                    Button(action: onDismiss) {
                        Image(systemName: "xmark")
                            .font(.title3.weight(.semibold))
                            .foregroundStyle(.white)
                            .padding(12)
                            .background(Circle().fill(.black.opacity(0.35)))
                    }
                    .accessibilityLabel("Close scanner")
                    Spacer()
                }
                Spacer()
            }
            .padding(16)
        }
        .task { await requestPermissionIfNeeded() }
    }

    private var scannerOverlay: some View {
        VStack(spacing: 24) {
            RoundedRectangle(cornerRadius: 24)
                .fill(.white.opacity(0.06))
                .frame(width: 240, height: 240)

            Text("Point the camera at the QR code from\nSettings → Security → Create new app password")
                .font(.subheadline)
                .foregroundStyle(.white)
                .multilineTextAlignment(.center)
                .padding(.horizontal, 32)
        }
    }

    private var permissionDeniedMessage: some View {
        VStack(spacing: 24) {
            Text("Camera access is needed to scan the login code. You can grant it in iOS Settings → Apps for Nextcloud → Camera, or sign in with your server address instead.")
                .font(.body)
                .foregroundStyle(.white)
                .multilineTextAlignment(.center)

            Button("Back to login", action: onDismiss)
                .buttonStyle(.borderedProminent)
        }
        .padding(32)
    }

    private func requestPermissionIfNeeded() async {
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized:
            permission = .granted
        case .notDetermined:
            permission = await AVCaptureDevice.requestAccess(for: .video) ? .granted : .denied
        default:
            permission = .denied
        }
    }
}

// MARK: - Camera preview

private struct CameraPreview: UIViewControllerRepresentable {
    let onScanned: (String) -> Void

    func makeUIViewController(context: Context) -> ScannerViewController {
        let controller = ScannerViewController()
        controller.onScanned = onScanned
        return controller
    }

    func updateUIViewController(_ uiViewController: ScannerViewController, context: Context) {}

    static func dismantleUIViewController(_ uiViewController: ScannerViewController, coordinator: ()) {
        uiViewController.stop()
    }
}

/// The capture session lives in a `UIViewController` and not in the SwiftUI `View`: the preview
/// layer must follow the `bounds` of a UIKit view, and starting/stopping has to hook into the real
/// lifecycle of the screen.
final class ScannerViewController: UIViewController, AVCaptureMetadataOutputObjectsDelegate {

    var onScanned: ((String) -> Void)?

    private let session = AVCaptureSession()
    private var previewLayer: AVCaptureVideoPreviewLayer?
    private var alreadyScanned = false

    /// `startRunning()` blocks. On the main thread it freezes the UI for a good half second, and iOS
    /// also warns in the console that it must not be done there.
    private let sessionQueue = DispatchQueue(label: "qr-scanner-session")

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .black
        configureSession()
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        previewLayer?.frame = view.bounds
    }

    override func viewWillAppear(_ animated: Bool) {
        super.viewWillAppear(animated)
        sessionQueue.async { [weak self] in
            guard let self, !self.session.isRunning else { return }
            self.session.startRunning()
        }
    }

    override func viewWillDisappear(_ animated: Bool) {
        super.viewWillDisappear(animated)
        stop()
    }

    func stop() {
        sessionQueue.async { [weak self] in
            guard let self, self.session.isRunning else { return }
            self.session.stopRunning()
        }
    }

    private func configureSession() {
        guard
            let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back),
            let input = try? AVCaptureDeviceInput(device: device),
            session.canAddInput(input)
        else {
            debugLog("🍎 [QRScanner] No back camera available")
            return
        }

        session.beginConfiguration()
        session.addInput(input)

        let output = AVCaptureMetadataOutput()
        guard session.canAddOutput(output) else {
            session.commitConfiguration()
            return
        }
        session.addOutput(output)
        output.setMetadataObjectsDelegate(self, queue: .main)
        // The type is assigned AFTER adding the output to the session: before that,
        // `availableMetadataObjectTypes` is empty and assigning `.qr` crashes with an Objective-C
        // exception.
        output.metadataObjectTypes = [.qr]

        session.commitConfiguration()

        let layer = AVCaptureVideoPreviewLayer(session: session)
        layer.videoGravity = .resizeAspectFill
        layer.frame = view.bounds
        view.layer.addSublayer(layer)
        previewLayer = layer
    }

    func metadataOutput(
        _ output: AVCaptureMetadataOutput,
        didOutput metadataObjects: [AVMetadataObject],
        from connection: AVCaptureConnection
    ) {
        guard !alreadyScanned else { return }
        guard
            let object = metadataObjects.first as? AVMetadataMachineReadableCodeObject,
            object.type == .qr,
            let value = object.stringValue
        else { return }

        alreadyScanned = true
        UINotificationFeedbackGenerator().notificationOccurred(.success)
        stop()
        onScanned?(value)
    }
}
