import Foundation

/// A trace that **doesn't exist** in the release binary.
///
/// There used to be 34 `print()` calls that were always active. `print` writes to stdout and to the
/// system log in release builds too, and one of them dumped the Login Flow v2 URL **with its token**
/// in the query; others said whether the password field was empty and which user was
/// authenticating. None of that should leave a user's device in a crash report.
///
/// `#if DEBUG` makes the body compile to nothing in release, and `@autoclosure` avoids even
/// building the string (interpolating the URL would already be work, and in release it isn't
/// evaluated at all).
///
/// Rule: `print(...)` is not used in `iosApp/`; use this instead.
@inlinable
func debugLog(_ message: @autoclosure () -> String) {
    #if DEBUG
    print(message())
    #endif
}
