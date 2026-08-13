package com.desarrollodroide.nextcloudapps.feature.login.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * QA 2026-08-13: esto decía **«Remember me»** a secas, y Antonio lo dio por roto —«el pass no lo
 * recuerda»—. No estaba roto: desde `COMMON-17` la contraseña **no se guarda a propósito** (la
 * sesión ya va con un app-password revocable; la primaria abre el correo, los ficheros y los
 * ajustes del usuario). El fallo era la etiqueta, que prometía más de lo que hace.
 *
 * Ahora dice lo que de verdad recuerda, y explica quién se ocupa de la contraseña: el gestor del
 * sistema. Los campos llevan `ContentType.Username`/`Password`, así que Android ofrece guardarla y
 * rellenarla; en iOS lo hace el llavero con los `textContentType` equivalentes.
 */
@Composable
fun RememberSessionSection(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(
                checkedColor = MaterialTheme.colorScheme.primary,
                uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        )
        Column(modifier = Modifier.padding(start = 8.dp)) {
            Text(
                text = "Remember username and server",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                // Ojo con prometer de más otra vez: la contraseña la guarda el gestor del sistema
                // **si el usuario acepta** cuando se lo ofrezca, no la app.
                text = "Your password is never saved here — your device's password manager can store it",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
