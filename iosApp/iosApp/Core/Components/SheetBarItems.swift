import SwiftUI

/// The cross of a sheet, where the system puts it.
struct SheetCloseItem: ToolbarContent {
    let onClose: () -> Void

    var body: some ToolbarContent {
        ToolbarItem(placement: .cancellationAction) {
            Button(role: .close, action: onClose) { Image(systemName: "xmark") }
                .accessibilityLabel("Close")
        }
    }
}

/// The tick of a sheet that saves something.
struct SheetSaveItem: ToolbarContent {
    let label: LocalizedStringKey
    var isEnabled = true
    let identifier: String
    let onSave: () -> Void

    var body: some ToolbarContent {
        ToolbarItem(placement: .confirmationAction) {
            Button(role: .confirm, action: onSave) {
                // The system reads a tick as "selected".
                Image(systemName: "checkmark").accessibilityHidden(true)
            }
            .disabled(!isEnabled)
            .accessibilityLabel(label)
            .accessibilityIdentifier(identifier)
        }
    }
}
