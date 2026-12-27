import SwiftUI
import ComposeApp

/// Why the server cannot be used, and what to do about it.
struct UnavailableView: View {
    @Environment(\.colorScheme) private var colorScheme
    let availability: TripbookAvailability
    let isChecking: Bool
    let onCheckAgain: () -> Void

    private static let appStore = "https://apps.nextcloud.com/apps/tripbook"

    var body: some View {
        let s = MistScheme.current(colorScheme)
        ScrollView {
            VStack(spacing: 12) {
                MistAppMark(
                    palette: NextcloudApp.tripbook.mistPalette, systemImage: NextcloudApp.tripbook.icon, size: 104
                )
                .accessibilityHidden(true)
                Text(title)
                    .font(.title2.bold())
                    .foregroundStyle(s.label)
                    .padding(.top, 12)
                    .accessibilityAddTraits(.isHeader)
                Text(text)
                    .font(.callout)
                    .foregroundStyle(s.secondary)
                Button(action: onCheckAgain) {
                    Text("Check again").font(.headline).frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .buttonBorderShape(.capsule)
                .controlSize(.large)
                .disabled(isChecking)
                .padding(.top, 12)
                if availability != .appTooOld {
                    Button("See Tripbook in the app store") { URLUtils.open(Self.appStore) }
                        .frame(minHeight: 44)
                }
            }
            .multilineTextAlignment(.center)
            .padding(.horizontal, 24)
            .padding(.top, 36)
            .padding(.bottom, 26)
            .frame(maxWidth: 480)
            .mistCard(radius: MistScheme.cardRadius)
            .padding(.horizontal, MistScheme.pad)
            .containerRelativeFrame(.vertical, alignment: .center) { height, _ in height * 0.85 }
        }
        .scrollBounceBehavior(.basedOnSize)
        .frame(maxWidth: .infinity)
        .background { MistBackground() }
        .navigationTitle("Tripbook")
        .navigationBarTitleDisplayMode(.inline)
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
