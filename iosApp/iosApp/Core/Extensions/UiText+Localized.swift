import ComposeApp
import Foundation

extension UiText {
    /// The text in the language of the device. The words are in `Messages.xcstrings`, by the name of the message.
    var localized: String {
        switch self {
        case let raw as UiText.Raw:
            return raw.value
        case let several as UiText.Lines:
            return several.lines.map { $0.localized }.joined(separator: "\n")
        case let own as UiText.Of:
            let format = Bundle.main.localizedString(forKey: own.message.name, value: nil, table: "Messages")
            let number: [CVarArg] = own.count.map { [$0.intValue] } ?? []
            let gaps: [CVarArg] = number + own.args.map { $0.localized }
            return gaps.isEmpty ? format : String(format: format, locale: .current, arguments: gaps)
        default:
            return ""
        }
    }
}

extension Error {
    /// What to tell the user. For a failure of shared code, the text that shared code chooses for it, as on Android: the
    /// app's own message, or what the server answered.
    var userMessage: String {
        let failure = (self as NSError).kotlinException as? KotlinThrowable
        return failure?.uiText()?.localized ?? localizedDescription
    }
}
