import SwiftUI
import ComposeApp

/// La vista previa del enlace que la tarjeta lleva en el título, como la de la web en la cabecera
/// del diálogo de detalle: miniatura, título de la página, descripción y dominio. Al tocarla, abre.
///
/// No pinta nada si la tarjeta no lleva enlace resuelto — que es la mayoría.
///
/// **La miniatura la sirve Nextcloud, no la web enlazada**: `thumb` viene como
/// `…/index.php/core/references/preview/<hash>`, o sea que va con la sesión y necesita la cabecera
/// de autenticación, igual que los adjuntos. Por eso `AuthenticatedAsyncImage`.
struct CardLinkPreview: View {
    let card: Card

    @Environment(\.openURL) private var openURL

    /// Alto de la tira y ancho de la miniatura, en paridad con Android (`CardLinkPreview.kt`).
    /// Tiene que dar para dos líneas de título + dos de descripción + el dominio: con 104 SwiftUI
    /// no las mete y recorta el título a media palabra en lugar de pasar a la segunda línea.
    private static let height: CGFloat = 124
    private static let thumbWidth: CGFloat = 124

    private var reference: CardReference? {
        CardReferenceKt.cardReferenceOf(referenceData: card.referenceData)
    }

    /// Sólo `http`/`https`: mismo guard que en la tarjeta del tablero (O5-P0-3).
    private var url: URL? {
        guard let link = reference?.link,
              let url = URL(string: link),
              let scheme = url.scheme?.lowercased(),
              scheme == "http" || scheme == "https" else { return nil }
        return url
    }

    var body: some View {
        if let reference, let url {
            Button {
                openURL(url)
            } label: {
                preview(reference)
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Open link: \(reference.title)")
            // Dentro y no en quien lo llama: si no hay enlace esto no pinta nada, y unos márgenes
            // puestos fuera dejarían el hueco igual.
            .padding(.horizontal, 16)
            .padding(.bottom, 8)
        }
    }

    @ViewBuilder
    private func preview(_ reference: CardReference) -> some View {
        HStack(spacing: 0) {
            if let thumb = reference.imageUrl {
                AuthenticatedAsyncImage(
                    url: thumb,
                    authHeader: KoinIOSHelperKt.koinHelper.getSessionInfo().authHeader,
                    contentMode: .fill,
                    // Sin ruido mientras carga: la tira ya tiene su hueco, y un aspa de error donde
                    // debería ir una miniatura queda peor que un espacio en blanco.
                    showLoadingIndicator: false,
                    showErrorIcon: false
                )
                .frame(width: Self.thumbWidth, height: Self.height)
                .clipped()
            }

            VStack(alignment: .leading, spacing: 2) {
                Text(reference.title)
                    .font(.subheadline)
                    .fontWeight(.semibold)
                    .foregroundStyle(.primary)
                    .lineLimit(2)

                // OJO: `description_`, con guión bajo. El `description` de Kotlin choca con el de
                // NSObject, así que Kotlin/Native lo renombra. Escribir `reference.description`
                // COMPILA y devuelve el `toString()` del objeto — un valor equivocado en silencio.
                if let summary = reference.description_ {
                    Text(summary)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(2)
                }

                Text(url?.host?.replacingOccurrences(of: "www.", with: "") ?? reference.link)
                    .font(.caption2)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 10)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .frame(height: Self.height)
        .background(Color(.secondarySystemGroupedBackground))
        .clipShape(RoundedRectangle(cornerRadius: 12))
        .overlay(
            RoundedRectangle(cornerRadius: 12)
                .stroke(Color(.separator), lineWidth: 1)
        )
    }
}
