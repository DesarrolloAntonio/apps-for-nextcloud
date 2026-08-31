import SwiftUI

/// Una fila de propiedad de la tarjeta: icono + nombre a la izquierda, valor a la derecha.
///
/// Sustituye a la caja que tenía cada atributo (etiquetas, personas, fechas, color). Aquellas
/// ocupaban ~110 pt **aunque estuvieran vacías**, así que media pantalla la llenaban cinco cajas
/// que no decían nada y la descripción — lo único que de verdad se lee — caía por debajo del
/// pliegue. Una fila ocupa 46 pt y enseña el valor puesto, sin abrir nada.
///
/// La fila es sólo maquetación: quien la usa decide si la envuelve en un `Menu`, un `Button` o
/// nada. Así el mismo aspecto sirve para las etiquetas (menú de selección múltiple), para las
/// fechas (hoja con el calendario) y para el color (popover con la paleta).
struct CardPropertyRow<Value: View>: View {
    let icon: String
    let title: String
    /// El acento del icono. Por defecto gris: el color se reserva para el valor.
    var iconTint: Color = .secondary
    var showsChevron: Bool = true
    @ViewBuilder var value: Value

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: icon)
                .font(.system(size: 15))
                .foregroundStyle(iconTint)
                .frame(width: 22)

            Text(title)
                .font(.subheadline)
                .foregroundStyle(.primary)
                .lineLimit(1)
                .layoutPriority(1)

            Spacer(minLength: 8)

            value
                .font(.subheadline)
                .lineLimit(1)

            if showsChevron {
                Image(systemName: "chevron.right")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(.tertiary)
            }
        }
        .cardPropertyRowPadding()
    }
}

/// El «sin valor» de una fila. Gris y en cursiva: se distingue de un valor puesto de un vistazo.
struct CardPropertyPlaceholder: View {
    let text: String

    init(_ text: String) { self.text = text }

    var body: some View {
        Text(text)
            .foregroundStyle(.secondary)
    }
}

/// El contenedor de las filas: un único bloque redondeado, como una `List` agrupada de iOS.
struct CardPropertyGroup<Content: View>: View {
    @ViewBuilder let content: Content

    var body: some View {
        VStack(spacing: 0) {
            content
        }
        .background(Color(.secondarySystemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 14))
    }
}

/// Separador entre filas, sangrado hasta el texto como manda iOS.
struct CardPropertyDivider: View {
    var body: some View {
        Divider()
            .padding(.leading, 48)
    }
}

extension View {
    /// Métrica única de las filas: 46 pt de alto mínimo, el objetivo táctil de iOS con holgura.
    func cardPropertyRowPadding() -> some View {
        self
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .frame(minHeight: 46)
            .contentShape(Rectangle())
    }
}
