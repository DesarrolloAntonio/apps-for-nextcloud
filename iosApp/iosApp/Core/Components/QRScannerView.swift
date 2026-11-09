import SwiftUI
import AVFoundation

/// Lector de códigos QR a pantalla completa.
///
/// Gemelo de `QrLoginScanner.android.kt`: allí CameraX + ZXing, aquí `AVCaptureMetadataOutput`,
/// que ya descodifica el QR por su cuenta y no necesita ninguna librería.
///
/// `onScanned` se llama **una sola vez**. El código se queda delante de la cámara mucho después de
/// haberlo leído, y sin el pestillo saldrían treinta lecturas por segundo.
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
                // El diálogo del sistema está encima; no hace falta pintar nada.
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

// MARK: - Vista previa de la cámara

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

/// La sesión de captura vive en un `UIViewController` y no en la `View` de SwiftUI: la capa de
/// vista previa necesita seguir al `bounds` de una vista de UIKit, y arrancar/parar tiene que
/// engancharse al ciclo de vida real de la pantalla.
final class ScannerViewController: UIViewController, AVCaptureMetadataOutputObjectsDelegate {

    var onScanned: ((String) -> Void)?

    private let session = AVCaptureSession()
    private var previewLayer: AVCaptureVideoPreviewLayer?
    private var alreadyScanned = false

    /// `startRunning()` bloquea. En el hilo principal congela la interfaz medio segundo largo, y
    /// además iOS avisa por consola de que no se hace ahí.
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
            debugLog("🍎 [QRScanner] No hay cámara trasera disponible")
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
        // El tipo se asigna DESPUÉS de añadir la salida a la sesión: antes, `availableMetadataObjectTypes`
        // viene vacío y asignar `.qr` revienta con una excepción de Objective-C.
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
