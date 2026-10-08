import XCTest

/// Utilidad de QA, no un test: gira el simulador desde la línea de órdenes, que `simctl` no sabe
/// hacer. No lanza la app; la orientación se queda puesta al acabar.
///
///     xcodebuild test … -only-testing:iosAppUITests/QADeviceOrientationHelper/testLandscape
final class QADeviceOrientationHelper: XCTestCase {
    func testLandscape() {
        XCUIDevice.shared.orientation = .landscapeLeft
        sleep(2)
    }

    func testPortrait() {
        XCUIDevice.shared.orientation = .portrait
        sleep(2)
    }
}
