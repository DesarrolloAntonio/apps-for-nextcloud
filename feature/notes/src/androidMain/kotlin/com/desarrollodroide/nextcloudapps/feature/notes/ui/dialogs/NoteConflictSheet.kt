package com.desarrollodroide.nextcloudapps.feature.notes.ui.dialogs

import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflict
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflictResolution

/**
 * Bandeja de resolución de los 412 diferidos (offline-first F2).
 *
 * Es la **única pantalla de la app que puede destruir texto del usuario**: dos de las tres opciones
 * escriben en el servidor. Por eso, desde el 2026-09-02:
 *
 * - **Enseña las dos versiones.** Antes sólo se veía el título de la nota, así que se elegía a
 *   ciegas cuál conservar.
 * - **Hace scroll** (`LazyColumn`). Era un `Column` pelado dentro del `ModalBottomSheet`: con tres
 *   o cuatro conflictos las últimas filas quedaban fuera de la pantalla, sin forma de llegar.
 * - **Dice que está trabajando.** Resolver es una llamada de red de 20-30 s (medido el 2026-08-21);
 *   pulsabas «Keep server» y la hoja se quedaba idéntica, así que volvías a pulsar. iOS ya lo hacía.
 * - **Los botones se envuelven** (`FlowRow`). En 411 dp los tres en una fila no caben y «Keep both»
 *   partía en dos líneas dentro de su propia píldora.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteConflictSheet(
    conflicts: List<NoteConflict>,
    onResolve: (noteId: Int, resolution: NoteConflictResolution) -> Unit,
    /**
     * Qué nota está resolviéndose, según el ViewModel.
     *
     * Antes lo llevaba la hoja: se ponía al pulsar y se daba por hecho que «al terminar, esa nota
     * sale de `conflicts`». Eso sólo pasa **si va bien**. Si la resolución falla —una nota que no
     * tienes permiso para escribir, por ejemplo— la fila sigue en la lista y el «Resolving…» se
     * quedaba girando para siempre.
     */
    resolvingId: Int? = null,
    /** Por qué falló el último intento. Va dentro de la hoja: el snackbar queda debajo de ella. */
    resolveError: String? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            item {
                Text(
                    text = "Sync conflicts",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "These notes changed on the server and on this device. " +
                        "Choose which version to keep for each.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(20.dp))
            }

            items(conflicts, key = { it.id }) { conflict ->
                ConflictRow(
                    conflict = conflict,
                    isResolving = resolvingId == conflict.id,
                    error = resolveError.takeIf { resolvingId == null },
                    onResolve = { resolution -> onResolve(conflict.id, resolution) }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
            }

            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConflictRow(
    conflict: NoteConflict,
    isResolving: Boolean,
    error: String? = null,
    onResolve: (NoteConflictResolution) -> Unit
) {
    Text(
        text = conflict.title.ifBlank { "Untitled note" },
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Medium
    )
    Spacer(Modifier.height(12.dp))

    VersionPreview(label = "Yours", body = conflict.localContent)
    Spacer(Modifier.height(8.dp))
    VersionPreview(label = "Server", body = conflict.remoteContent)

    Spacer(Modifier.height(12.dp))

    if (isResolving) {
        // Sin esto la hoja no cambiaba nada al pulsar y parecía que el botón no funcionaba.
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Resolving…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        if (error != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Spacer(Modifier.height(12.dp))
        }
        // QA-A2-03: «Keep mine» y «Keep server» **tiran una versión para siempre** y lo hacían al
        // primer toque, decidiendo sobre una vista previa de cuatro líneas. Ahora piden confirmar
        // en la propia fila —un diálogo encima de la hoja tapa justo lo que hay que leer— y dicen
        // qué se pierde. «Keep both», que no destruye nada, sigue a un toque.
        var porConfirmar by remember { mutableStateOf<NoteConflictResolution?>(null) }
        when (val pendiente = porConfirmar) {
            null -> FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = { porConfirmar = NoteConflictResolution.KEEP_LOCAL }) {
                    Text("Keep mine")
                }
                OutlinedButton(onClick = { porConfirmar = NoteConflictResolution.KEEP_REMOTE }) {
                    Text("Keep server")
                }
                // "Keep both" es la opción no destructiva, y por eso es la resaltada.
                Button(onClick = { onResolve(NoteConflictResolution.KEEP_BOTH) }) {
                    Text("Keep both")
                }
            }
            else -> Column {
                Text(
                    text = if (pendiente == NoteConflictResolution.KEEP_LOCAL) {
                        "Keeping yours deletes the server version. This can't be undone."
                    } else {
                        "Keeping the server version deletes yours. This can't be undone."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { porConfirmar = null; onResolve(pendiente) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    ) {
                        Text(if (pendiente == NoteConflictResolution.KEEP_LOCAL) "Delete server version" else "Delete mine")
                    }
                    OutlinedButton(onClick = { porConfirmar = null }) { Text("Cancel") }
                }
            }
        }
    }
}

/** Un vistazo a una de las dos versiones. Recortado: aquí se decide, no se lee la nota entera. */
@Composable
private fun VersionPreview(label: String, body: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = body.ifBlank { "(empty)" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Preview(showBackground = true, heightDp = 720)
@Composable
private fun NoteConflictSheetPreview() {
    MaterialTheme {
        // Sin el `ModalBottomSheet`, que no se renderiza en una preview.
        Column(modifier = Modifier.padding(20.dp)) {
            ConflictRow(
                conflict = NoteConflict(
                    note = Note(
                        id = 1,
                        title = "Lista de la compra",
                        content = "- Pan\n- Leche\n- Café del bueno"
                    ),
                    remoteContent = "- Pan\n- Leche\n- Té"
                ),
                isResolving = false,
                onResolve = {}
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
            ConflictRow(
                conflict = NoteConflict(
                    note = Note(id = 2, title = "Reunión", content = "Local"),
                    remoteContent = "Servidor"
                ),
                isResolving = true,
                onResolve = {}
            )
        }
    }
}
