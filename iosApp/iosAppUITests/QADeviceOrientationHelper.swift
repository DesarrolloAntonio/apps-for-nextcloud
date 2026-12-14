import XCTest

/// QA utility, not a test: rotates the simulator from the command line, which `simctl` cannot
/// do. It does not launch the app; the orientation stays set when it finishes.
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
