import SwiftUI
import UIKit

/// Should the iPad interface (sidebar + detail pane) or the iPhone one be used?
///
/// `horizontalSizeClass == .regular` is not enough: an iPhone Plus or Pro Max in landscape also
/// reports `.regular`. Rotating the phone would then move the open section from the Home
/// `NavigationStack` to a `fullScreenCover` with a `NavigationSplitView`, whose back button leads
/// to Home and not to the section's list.
///
/// Both conditions are required:
///
/// - `userInterfaceIdiom == .pad`: an iPhone never uses the two-pane interface, however it is rotated.
/// - `horizontalSizeClass == .regular`: an iPad uses the one-pane interface in a narrow Split View
///   or Slide Over window, where two panes do not fit.
func isPadLayout(_ horizontalSizeClass: UserInterfaceSizeClass?) -> Bool {
    UIDevice.current.userInterfaceIdiom == .pad && horizontalSizeClass == .regular
}
