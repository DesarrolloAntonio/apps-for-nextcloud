import SwiftUI
import ComposeApp

/// Why the server cannot be used, and what to do about it.
struct UnavailableView: View {
    let availability: TripbookAvailability
    let isChecking: Bool
    let onCheckAgain: () -> Void

    var body: some View {
        AppUnavailableView(
            app: .tripbook,
            title: title,
            text: text,
            offersStore: availability != .appTooOld,
            isChecking: isChecking,
            onCheckAgain: onCheckAgain
        )
        .accessibilityIdentifier("tb_unavailable")
    }

    private var title: LocalizedStringKey {
        switch availability {
        case .serverTooOld: return "Update Tripbook on your server"
        case .appTooOld: return "Update the app"
        default: return "Tripbook isn't on your server"
        }
    }

    private var text: LocalizedStringKey {
        switch availability {
        case .serverTooOld:
            return "The version on your server is too old for this app. Ask your administrator to update it."
        case .appTooOld:
            return "Your server has a newer Tripbook than this version of the app understands."
        default:
            return "Ask your administrator to install Tripbook from the Nextcloud app store. It needs Nextcloud 35."
        }
    }
}
