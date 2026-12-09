import SwiftUI
import ComposeApp

struct CardItemView: View {
    @Environment(\.colorScheme) private var colorScheme

    /// La URL de la tarjeta, si lleva alguna y se puede abrir.
    ///
    /// Sólo `http`/`https`: el título de una tarjeta lo escribe cualquiera con acceso al tablero,
    /// así que un esquema de otra app no puede llegar a `openURL`. Es el mismo guard que el
    /// `openUrl` compartido de `core/common` (O5-P0-3), que desde Swift no se ve — el framework
    /// no exporta `core/common`.
    private var cardLinkURL: URL? {
        guard let link = CardReferenceKt.cardLinkOf(card: card),
              let url = URL(string: link),
              let scheme = url.scheme?.lowercased(),
              scheme == "http" || scheme == "https" else { return nil }
        return url
    }

    /// El título con la marca de enlace **dentro del texto**, y esa marca es pulsable.
    ///
    /// Como icono aparte al lado del ⋯ reservaba una columna para todo el alto del título: cuatro
    /// líneas de título perdían tres líneas de ancho por un icono que ocupa una. En línea no
    /// reserva nada.
    ///
    /// Por qué no el símbolo SF que usa Android: en SwiftUI un `Text(Image(...))` no admite acción,
    /// y `AttributedString` —que sí admite `.link` por tramos— no sabe pintar símbolos SF. La marca
    /// tiene que ser un **carácter** para poder ser botón sin salirse del flujo del texto.
    ///
    /// Y por eso NO es el 🔗: un emoji no admite tinte, así que se saltaba el azul con el que iOS
    /// dice «esto se toca» y quedaba de adorno. Probado en el simulador (2026-08-13): `\u{FE0E}`
    /// —el selector de presentación de texto— **no** funciona sobre el 🔗 (U+1F517), que sigue
    /// saliendo en color; sí funciona sobre ⛓ y no hace falta en ⚭ (U+26AD), que no es emoji. Se
    /// usa ⚭ porque son dos anillos entrelazados, que es lo más parecido al icono de Android; ⛓ es
    /// una cadena vertical y a este tamaño queda sucia.
    ///
    /// Al ser un carácter de texto normal **hereda el azul del enlace**, y con eso basta: en iOS el
    /// azul ya es la señal de «esto se toca», que es justo lo que le faltaba al emoji. Se probó
    /// también con un `backgroundColor` tonal, como la pastilla de Android, y se descartó: parecía
    /// texto resaltado más que un control, y con varias tarjetas de enlace seguidas ensuciaba la
    /// columna. Por eso la marca no es igual en las dos plataformas.
    ///
    /// Pega: VoiceOver lo lee por su nombre Unicode.
    private var cardTitleText: AttributedString {
        let title = AttributedString(CardReferenceKt.displayTitleOf(card: card))
        guard let url = cardLinkURL else { return title }

        var mark = AttributedString("⚭")
        mark.link = url

        // Espacio que no parte (U+00A0): con uno normal, un título de una sola palabra larga bajaba
        // entero a la segunda línea y dejaba la marca sola arriba.
        return mark + AttributedString("\u{00A0}") + title
    }

    let card: Card
    let boardColor: String
    let boardId: Int32
    let authHeader: String
    let serverUrl: String
    let showImages: Bool
    let onTap: () -> Void
    let onAction: (CardMenuAction) -> Void

    // Get image attachments for preview
    private var imageAttachments: [Attachment] {
        guard let attachments = card.attachments else { return [] }
        return AttachmentUtils.getPreviewImages(Array(attachments), maxCount: 3)
    }

    private var hasImages: Bool {
        !imageAttachments.isEmpty
    }

    private var shouldShowImagePreview: Bool {
        showImages && hasImages && boardId != 0
    }

    // Per-card colour (Deck 1.18.0+). Kept in sync with the Android `CardItem`.
    private static let colorTintAlpha: Double = 0.10
    private static let colorStripWidth: CGFloat = 8

    private var cardColor: Color? {
        guard let hex = card.color, !hex.isEmpty else { return nil }
        return Color(hex: hex)
    }

    var body: some View {
        // NOTE: Using onTapGesture instead of Button to avoid expanded touch
        // targets conflicting with .draggable() gesture recognizers, which caused
        // long-pressing cards above the image card to drag the image card instead.
        VStack(alignment: .leading, spacing: 0) {
            // Image preview section
            if shouldShowImagePreview {
                imagePreviewSection
            }

            // Card content
            VStack(alignment: .leading, spacing: 6) {
                // Title row with menu
                HStack(alignment: .top) {
                    // Si el título es sólo una URL y el servidor ha resuelto el enlace, se enseña
                    // el título de la página — como la web. Lo que se edita sigue siendo el título
                    // de verdad; esto es sólo lo que se pinta. El 🔗 delante abre el enlace.
                    Text(cardTitleText)
                        .font(.subheadline)
                        .fontWeight(.medium)
                        // Mismo tope que Android: el título resuelto de una web puede ser larguísimo
                        // y se comería la columna. El completo está en el detalle.
                        .lineLimit(4)
                        .foregroundStyle(card.archived ? .secondary : .primary)
                        .multilineTextAlignment(.leading)

                    Spacer()

                    cardMenu
                }

                // Tarjeta hecha: check verde + cuándo se hizo. Va ANTES de las etiquetas, igual
                // que en Android (`CardIndicators.kt`), y con el mismo verde. `done` es un
                // ISO-8601, no un booleano: hecha = no vacío.
                if let done = card.done, !done.isEmpty {
                    HStack(spacing: 4) {
                        Image(systemName: "checkmark.circle")
                        Text(DateUtils.formatDueDate(done))
                    }
                    .font(.caption2)
                    .fontWeight(.medium)
                    .foregroundStyle(Color(red: 0.30, green: 0.69, blue: 0.31))
                }

                // Labels - FlowLayout like Android
                if let labels = card.labels, !labels.isEmpty {
                    CardFlowLayout(spacing: 4) {
                        ForEach(Array(labels), id: \.id) { label in
                            LabelBadgeView(label: label)
                        }
                    }
                }

                // Footer row: due date, attachments, description, comments, spacer, avatars
                HStack(spacing: 8) {
                    // Fecha de vencimiento. Va la PRIMERA, como en la web y como en Android
                    // (`CardIndicators.kt`), y se oculta si la tarjeta está hecha — mismo criterio
                    // que allí. `done` es un ISO-8601, no un booleano: hecha = no vacío.
                    if card.done?.isEmpty != false, let dueDate = card.duedate, !dueDate.isEmpty {
                        dueDateBadge(dueDate: dueDate)
                    }

                    // Attachments count
                    if let attachmentCount = card.attachmentCount?.int32Value, attachmentCount > 0 {
                        HStack(spacing: 2) {
                            Image(systemName: "paperclip")
                            Text("\(attachmentCount)")
                        }
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                    }

                    // Description indicator (icon only, no text)
                    if let description = card.description_, !description.isEmpty {
                        Image(systemName: "text.alignleft")
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }

                    // Contador «3/5» de la lista de tareas de la descripción, igual que la web.
                    // El parser es el mismo que usa Android (`core/model`), así que las dos
                    // plataformas cuentan exactamente lo mismo.
                    if let checklist = CardChecklistKt.checklistProgressOf(description: card.description_) {
                        HStack(spacing: 2) {
                            Image(systemName: checklist.isComplete ? "checkmark.square" : "checklist")
                            Text("\(checklist.done)/\(checklist.total)")
                        }
                        .font(.caption2)
                        .foregroundStyle(checklist.isComplete ? Color.green : Color.secondary)
                    }

                    // Comments count
                    if card.commentsCount > 0 {
                        HStack(spacing: 2) {
                            Image(systemName: "bubble.left")
                            Text("\(card.commentsCount)")
                        }
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                    }

                    Spacer()

                    // Assigned users avatars
                    if let assignedUsers = card.assignedUsers, !assignedUsers.isEmpty {
                        let usersArray = Array(assignedUsers)
                        HStack(spacing: -6) {
                            ForEach(Array(usersArray.prefix(3)), id: \.participant.uid) { assignment in
                                UserAvatarView(user: assignment.participant, size: 22)
                            }
                            if usersArray.count > 3 {
                                Text("+\(usersArray.count - 3)")
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                            }
                        }
                    }
                }
            }
            .padding(14)
        }
        // Cristal de Mist. El color propio de la tarjeta pasa de ser una franja lateral a teñir la
        // superficie entera y el borde, como en el lienzo: la franja competía con el cuadrado de
        // color del tablero y a 4 pt casi no se veía.
        .background {
            let shape = RoundedRectangle(cornerRadius: 22, style: .continuous)
            let mist = MistScheme.current(colorScheme)
            shape
                .fill(.ultraThinMaterial)
                .overlay { shape.fill(mist.cardTint) }
                .overlay {
                    if let colour = cardColor {
                        shape.fill(colour.opacity(mist.isDark ? 0.22 : 0.16))
                    }
                }
        }
        .overlay {
            RoundedRectangle(cornerRadius: 22, style: .continuous)
                .strokeBorder(cardColor?.opacity(0.45) ?? MistScheme.current(colorScheme).cardRim,
                              lineWidth: 0.5)
        }
        .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
        .shadow(color: MistScheme.current(colorScheme).shadows[0].color,
                radius: 10, y: 6)
        .contentShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
        .onTapGesture { onTap() }
    }

    // MARK: - Image Preview Section

    private var imagePreviewSection: some View {
        let imageHeight: CGFloat = 90
        let cornerRadius: CGFloat = 11 // Slightly less than card's 12 to account for border

        return HStack(spacing: 2) {
            ForEach(imageAttachments, id: \.id) { attachment in
                let imageUrl = AttachmentUtils.buildAttachmentPreviewUrl(
                    serverUrl: serverUrl,
                    boardId: boardId,
                    stackId: card.stackId,
                    cardId: card.id,
                    attachmentId: attachment.id,
                    attachment: attachment,
                    width: imageAttachments.count == 1 ? 1024 : (imageAttachments.count == 2 ? 512 : 340),
                    height: 0
                )

                ZStack {
                    // Placeholder background
                    Color(.systemGray5)

                    AuthenticatedAsyncImage(
                        url: imageUrl,
                        authHeader: authHeader,
                        contentMode: .fill,
                        showLoadingIndicator: false,
                        showErrorIcon: false
                    )
                }
                .frame(maxWidth: .infinity)
                .frame(height: imageHeight)
            }
        }
        .frame(height: imageHeight)
        .clipShape(UnevenRoundedRectangle(topLeadingRadius: cornerRadius, topTrailingRadius: cornerRadius))
    }

    private var cardMenu: some View {
        Menu {
            Button {
                onAction(.viewDetails)
            } label: {
                Label("Card details", systemImage: "doc.text")
            }

            Button {
                onAction(.editTitle)
            } label: {
                Label("Edit title", systemImage: "pencil")
            }

            // Assign/Unassign self
            if isCurrentUserAssigned {
                Button {
                    onAction(.unassignSelf)
                } label: {
                    Label("Unassign from me", systemImage: "person.badge.minus")
                }
            } else {
                Button {
                    onAction(.assignSelf)
                } label: {
                    Label("Assign to me", systemImage: "person.badge.plus")
                }
            }

            Button {
                onAction(.toggleDone)
            } label: {
                Label(
                    card.done?.isEmpty == false ? "Mark as not done" : "Mark as done",
                    systemImage: card.done?.isEmpty == false ? "xmark.circle" : "checkmark.circle"
                )
            }

            Divider()

            Button {
                onAction(.moveCopy)
            } label: {
                Label("Move/copy card", systemImage: "rectangle.portrait.and.arrow.right")
            }

            if card.archived {
                Button {
                    onAction(.unarchive)
                } label: {
                    Label("Unarchive card", systemImage: "tray.and.arrow.up")
                }
            } else {
                Button {
                    onAction(.archive)
                } label: {
                    Label("Archive card", systemImage: "archivebox")
                }
            }

            Button(role: .destructive) {
                onAction(.delete)
            } label: {
                Label("Delete card", systemImage: "trash")
            }
        } label: {
            Image(systemName: "ellipsis")
                .font(.caption)
                .foregroundStyle(.secondary)
                .frame(width: 24, height: 24)
        }
        .accessibilityIdentifier("card_menu_\(card.id)")
    }

    /// Check if current user is assigned to this card
    private var isCurrentUserAssigned: Bool {
        guard let assignedUsers = card.assignedUsers else { return false }
        let currentUserId = KoinIOSHelperKt.koinHelper.getSessionInfo().username
        return assignedUsers.contains { $0.participant.uid == currentUserId }
    }

    /// QA 2026-08-12: vencida, esto era una **cápsula roja rellena con el texto en blanco**,
    /// mientras que Android y la web ponen sólo el texto en rojo. Se alinea con esos dos: la web
    /// es el árbitro y ahí no hay pastilla, sólo el icono y la fecha en rojo.
    private func dueDateBadge(dueDate: String) -> some View {
        let isOverdue = isDueDateOverdue(dueDate)
        return HStack(spacing: 2) {
            Image(systemName: "calendar")
            Text(formatDueDate(dueDate))
        }
        .font(.caption2)
        .fontWeight(isOverdue ? .medium : .regular)
        .foregroundStyle(isOverdue ? Color.red : Color.secondary)
    }

    private func isDueDateOverdue(_ dueDate: String) -> Bool {
        DateUtils.isOverdue(dueDate)
    }

    /// Mismo formato que Android (`feature.deck.utils.DateUtils.formatDueDate`): si vence hoy,
    /// sólo la hora (`14:30`); cualquier otro día, `dd/MM`. Antes esto devolvía los 10 primeros
    /// caracteres del ISO (`2026-06-23`), que no es lo que pinta la otra plataforma.
    private func formatDueDate(_ dueDate: String) -> String {
        DateUtils.formatDueDate(dueDate)
    }
}
