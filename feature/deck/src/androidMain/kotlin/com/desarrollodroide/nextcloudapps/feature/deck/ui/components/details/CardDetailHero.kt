package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.asShape
import com.desarrollodroide.nextcloudapps.model.deck.Card

/**
 * Cabecera del detalle de una tarjeta, del lienzo de Claude Design (*04 — Card*).
 *
 * Sustituye a un `TopAppBar` que metía el título en una sola línea y lo cortaba a media palabra.
 * Aquí el título es lo que manda: ocupa varias líneas si hace falta, y debajo van sus etiquetas,
 * que antes había que ir a buscar dentro de la pestaña.
 *
 * **El fondo lo tiñe [Card.color]**, el color que el usuario le pone a la tarjeta y que ya
 * colorea su fila en el tablero: la cabecera *es* la tarjeta, así que lleva su color. Va mezclado
 * sobre `surfaceContainer` y no a pelo, porque el hex puede ser cualquiera y a plena saturación
 * se comería el texto. Sin color, se queda en `surfaceContainer` a secas.
 *
 * El título sigue siendo editable en el sitio, como antes: es un `BasicTextField`, no un `Text`.
 */
@Composable
fun CardDetailHero(
    card: Card,
    title: String,
    onTitleChange: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * «Tablero › Lista». Opcional porque el detalle no siempre tiene a mano esos títulos —
     * `CardDetailsPaneContent` sólo recibe el `boardId`. Cuando falta, no se pinta la miga.
     */
    boardTitle: String? = null,
    stackTitle: String? = null,
    readOnly: Boolean = false,
    /**
     * Hay una escritura en vuelo contra el servidor.
     *
     * Toda modificación —una etiqueta, una fecha, el color— va al servidor y tarda lo que tarde la
     * red. Hasta ahora la pantalla no decía nada mientras tanto: tocabas y no pasaba nada visible
     * durante segundos, que es indistinguible de que se haya colgado.
     */
    isSaving: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val focusManager = LocalFocusManager.current
    // La cabecera va NEUTRA. El color de la tarjeta se enseña como acento —una forma pequeña
    // junto al título—, no tiñendo la superficie entera.
    //
    // El lienzo la lavaba con `Card.color` al 22%. Sobre un área tan grande ese color, que el
    // usuario eligió para una tarjeta pequeña, queda embarrado: no se lee como el color de la
    // tarjeta ni como una superficie del tema, y encima cambia el contraste del texto según qué
    // hex tocase. Es además lo que ya decidimos para el tablero: el color LLENA una forma, no
    // tiñe un fondo.
    val background = MaterialTheme.colorScheme.surfaceContainer
    val accent = card.color
        ?.takeIf { it.isNotBlank() }
        ?.let { ColorUtils.parseColorString(it) }

    Box(modifier = modifier.fillMaxWidth()) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp))
            .background(background)
            // El inset va DENTRO del fondo, no fuera: así el color de la tarjeta llega hasta
            // arriba del todo y la barra de estado queda sobre él. Fuera, quedaba una franja del
            // fondo de la pantalla por encima. Y sin él, la flecha de volver se metía debajo del
            // reloj — visto en el emulador.
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(bottom = 22.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Box(modifier = Modifier.weight(1f))
            actions()
        }

        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            if (boardTitle != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 8.dp),
                ) {
                    Text(
                        text = boardTitle.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (stackTitle != null) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stackTitle.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.Top) {
                if (accent != null) {
                    // El acento, con la misma forma de trébol que lleva la tarjeta en el tablero.
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp, end = 14.dp)
                            .size(22.dp)
                            .clip(ExpressiveShape.Clover.asShape())
                            .background(accent)
                    )
                }
            // Editable en el sitio, como en la barra que sustituye. A este tamaño el título
            // cabe entero: era lo que se perdía al meterlo en una sola línea del `TopAppBar`.
            BasicTextField(
                value = title,
                // F5 (QA 2026-11-13): el campo es multilínea para que un título largo se vea entero,
                // pero un Intro no es parte del título: cierra la edición. Lo que traiga saltos
                // (un pegado) se queda en una línea.
                onValueChange = { nuevo ->
                    if (!readOnly) {
                        if (nuevo.contains('\n') || nuevo.contains('\r')) focusManager.clearFocus()
                        onTitleChange(nuevo.replace(Regex("[\\r\\n]+$"), "").replace(Regex("[\\r\\n]+"), " "))
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                readOnly = readOnly,
                textStyle = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth(),
            )
            }

            val labels = card.labels.orEmpty()
            if (labels.isNotEmpty()) {
                Row(
                    modifier = Modifier.padding(top = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // Sólo las tres primeras: la cabecera no es el sitio para gestionarlas —eso
                    // es la pestaña Details— sino para reconocer la tarjeta de un vistazo.
                    labels.take(3).forEach { label ->
                        val chip = ColorUtils.parseColorString(label.color)
                        Text(
                            text = label.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = contentColorOn(chip),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(chip)
                                .padding(horizontal = 13.dp, vertical = 5.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (labels.size > 3) {
                        Text(
                            text = "+${labels.size - 3}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }

        // La barra va SUPERPUESTA al borde de abajo de la cabecera, no dentro del flujo: metida
        // entre el título y las etiquetas empujaba todo hacia abajo al aparecer y lo devolvía al
        // desaparecer, y un salto de layout cada vez que guardas es peor que no avisar.
        AnimatedVisibility(
            visible = isSaving,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 20.dp, vertical = 10.dp),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(50)),
            )
        }
    }
}

/** Negro o blanco según la luminancia: el color de una etiqueta lo elige el usuario. */
private fun contentColorOn(background: Color): Color =
    if (background.luminance() > 0.45f) Color(0xFF231917) else Color.White
