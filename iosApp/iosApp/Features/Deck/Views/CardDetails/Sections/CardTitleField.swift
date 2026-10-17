import SwiftUI
import ComposeApp

/// El título de la tarjeta, **editable en el sitio**.
///
/// Hasta ahora el título sólo vivía en la barra de navegación, así que desde el detalle de la
/// tarjeta se podía cambiar el color, la fecha y las etiquetas… pero no lo único que casi siempre
/// se quiere cambiar: cómo se llama. Renombrar obligaba a volver al tablero y buscar el ⋯ de la
/// tarjeta.
///
/// Guarda al pulsar «done» en el teclado, al perder el foco y al salir de la pantalla — nunca en
/// cada pulsación: cada guardado es un PUT contra el servidor.
struct CardTitleField: View {
    /// El título **en crudo**. No el resuelto: guardar el título resuelto de una tarjeta-enlace se
    /// cargaría la URL.
    let title: String
    /// Lo que se enseña cuando no se puede editar (tarjeta-enlace o archivada).
    let resolvedTitle: String
    let isEditable: Bool
    let onCommit: (String) -> Void

    @State private var draft: String = ""
    @FocusState private var isFocused: Bool

    var body: some View {
        Group {
            if isEditable {
                // `axis: .vertical`: un título largo se parte en varias líneas. Con el `TextField` de
                // una línea se cortaba y había que ir con el cursor para leerlo entero.
                TextField("Card title", text: $draft, axis: .vertical)
                    .font(.title3.weight(.semibold))
                    .textInputAutocapitalization(.sentences)
                    .submitLabel(.done)
                    .focused($isFocused)
                    // Con `axis: .vertical` el Intro no dispara `onSubmit`: mete un salto de línea.
                    // Un título no lleva saltos, así que el Intro se trata como «hecho» — quitar el
                    // foco ya guarda (ver `onChange(of: isFocused)`). También vale para un texto
                    // pegado con saltos.
                    .onChange(of: draft) { _, newDraft in
                        guard newDraft.contains(where: \.isNewline) else { return }
                        // Por espacios, no borrados: «uno⏎dos» pegado no debe quedar «unodos». El espacio
                        // que deja el Intro al final lo recorta `commit()`.
                        draft = String(newDraft.map { $0.isNewline ? " " : $0 })
                        isFocused = false
                    }
                    .padding(.horizontal, 10)
                    .padding(.vertical, 8)
                    .background(
                        RoundedRectangle(cornerRadius: 10)
                            .fill(isFocused ? Color(.secondarySystemBackground) : Color.clear)
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: 10)
                            .stroke(Color.accentColor.opacity(isFocused ? 0.6 : 0), lineWidth: 1)
                    )
                    .animation(.easeInOut(duration: 0.15), value: isFocused)
                    .padding(.horizontal, -10)
            } else {
                Text(resolvedTitle)
                    .font(.title3.weight(.semibold))
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .onAppear { draft = title }
        // Si la tarjeta cambia por fuera (sync, otra pantalla) se refresca — salvo mientras se
        // escribe, que pisaría lo tecleado.
        .onChange(of: title) { _, newTitle in
            if !isFocused { draft = newTitle }
        }
        .onChange(of: isFocused) { _, focused in
            if !focused { commit() }
        }
        // El «atrás» del sistema no quita el foco antes de desmontar la vista: sin esto, salir con
        // el teclado abierto se comía el cambio.
        .onDisappear { commit() }
    }

    private func commit() {
        let trimmed = draft.trimmingCharacters(in: .whitespacesAndNewlines)
        // Un título vacío no lo acepta el servidor: se vuelve al que había.
        guard !trimmed.isEmpty else {
            draft = title
            return
        }
        guard trimmed != title else {
            draft = trimmed
            return
        }
        onCommit(trimmed)
    }
}
