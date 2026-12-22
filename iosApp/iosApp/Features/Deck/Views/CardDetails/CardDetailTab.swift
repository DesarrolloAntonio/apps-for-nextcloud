import SwiftUI

enum CardDetailTab: String, CaseIterable {
    case details
    case attachments
    case comments
    case activity

    var title: String {
        switch self {
        case .details: return String(localized: "Details")
        case .attachments: return String(localized: "Files")
        case .comments: return String(localized: "Comments")
        case .activity: return String(localized: "Activity")
        }
    }
}
