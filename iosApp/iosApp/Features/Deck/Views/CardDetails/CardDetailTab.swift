import SwiftUI

enum CardDetailTab: String, CaseIterable {
    case details
    case attachments
    case comments
    case activity

    var title: String {
        switch self {
        case .details: return "Details"
        case .attachments: return "Files"
        case .comments: return "Comments"
        case .activity: return "Activity"
        }
    }
}
