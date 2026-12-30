extension String {
    /// Whether there is nothing written in it. As `isBlank` in Kotlin.
    var isBlank: Bool { allSatisfy(\.isWhitespace) }
}
