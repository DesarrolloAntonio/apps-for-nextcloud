import SwiftUI
import UIKit

/// Should the iPad interface (sidebar + detail pane) or the iPhone one be used?
///
/// **`horizontalSizeClass == .regular` is not enough.** An iPhone Plus or Pro Max **in landscape**
/// also reports `.regular`, and the whole app used to change shape when the phone was rotated: the
/// section went from being stacked in the Home `NavigationStack` to being presented in a
/// `fullScreenCover` with a `NavigationSplitView`. The visible symptom was that, in landscape, the
/// back button of a section did not return to that section's list but to the app Home,
/// because that button closes the cover, which in landscape was the whole section.
///
/// **Both** conditions are required:
///
/// - `userInterfaceIdiom == .pad`: an iPhone never uses the two-pane interface, however it is rotated.
/// - `horizontalSizeClass == .regular`: an iPad **does** go back to the one-pane one when the app is
///   in a narrow Split View or Slide Over window, which is correct: it does not fit there.
func isPadLayout(_ horizontalSizeClass: UserInterfaceSizeClass?) -> Bool {
    UIDevice.current.userInterfaceIdiom == .pad && horizontalSizeClass == .regular
}
