import SwiftUI
import ComposeApp

// MARK: - Category Picker Sheet

/// Sheet for picking a category for a note (existing or new).
struct CategoryPickerSheet: View {
    @Environment(\.dismiss) private var dismiss
    let categories: [String]
    let initialCategory: String
    let onSelect: (String) -> Void

    @State private var newCategory: String

    init(categories: [String], initialCategory: String, onSelect: @escaping (String) -> Void) {
        self.categories = categories
        self.initialCategory = initialCategory
        self.onSelect = onSelect
        _newCategory = State(initialValue: initialCategory)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("Existing categories") {
                    if categories.isEmpty {
                        Text("No categories yet")
                            .foregroundStyle(.secondary)
                    } else {
                        ForEach(categories, id: \.self) { category in
                            Button {
                                onSelect(category)
                                dismiss()
                            } label: {
                                HStack {
                                    Image(systemName: "tag.fill")
                                        .foregroundStyle(Color.nextcloudBlue)
                                    Text(category)
                                        .foregroundStyle(.primary)
                                    Spacer()
                                    if category == initialCategory {
                                        Image(systemName: "checkmark")
                                            .foregroundStyle(Color.nextcloudBlue)
                                    }
                                }
                            }
                        }
                    }

                    Button {
                        onSelect("")
                        dismiss()
                    } label: {
                        HStack {
                            Image(systemName: "minus.circle")
                            Text("No category")
                        }
                        .foregroundStyle(.secondary)
                    }
                }

                Section("New category") {
                    HStack {
                        TextField("Category name", text: $newCategory)
                            .autocapitalization(.sentences)
                        Button("Use") {
                            let trimmed = newCategory.trimmingCharacters(in: .whitespacesAndNewlines)
                            if !trimmed.isEmpty {
                                onSelect(trimmed)
                                dismiss()
                            }
                        }
                        .disabled(newCategory.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                    }
                }
            }
            .navigationTitle("Category")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
            }
        }
    }
}
