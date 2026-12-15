import Foundation

/// A trace that doesn't exist in the release binary.
///
/// `print` writes to stdout and to the system log in release builds too, and these traces can
/// carry sensitive data, such as a login URL with its token. `#if DEBUG` makes the body compile to
/// nothing in release, and `@autoclosure` avoids even building the string.
///
/// Rule: `print(...)` is not used in `iosApp/`; use this instead.
@inlinable
func debugLog(_ message: @autoclosure () -> String) {
    #if DEBUG
    print(message())
    #endif
}
