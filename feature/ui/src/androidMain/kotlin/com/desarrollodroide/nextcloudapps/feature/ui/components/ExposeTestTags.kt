package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId

/**
 * Hace visibles los `testTag` de este subárbol para las herramientas de UI del sistema.
 *
 * **Por qué hace falta y dónde.** En Android, UiAutomator no ve un `Modifier.testTag` a menos que
 * algún ancestro declare `semantics { testTagsAsResourceId = true }`; `MainActivity` lo pone en el
 * Box raíz de la app y con eso basta… para lo que cuelga de ese Box. Pero un **`Popup`** —y por
 * tanto todo `DropdownMenu`, y los diálogos que usan Popup— **abre su propia raíz de composición**,
 * así que la propiedad del Box no llega. Los `testTag` siguen ahí, la pantalla se ve bien, y sin
 * embargo **todos** los `By.res` de dentro del menú fallan a la vez, exactamente igual que si
 * faltara la propiedad global. Es un fallo caro de diagnosticar: pasó el 2026-08-14 con el menú de
 * tarjeta de Deck, y la captura del test enseñaba el menú abierto y correcto.
 *
 * Era un `expect/actual` con un `actual` vacío en iOS. Al bajar todo el Compose a androidMain dejó
 * de tener sentido: iOS no pinta Compose, así que no hay nada que implementar allí.
 *
 * Aplícalo en el contenido de cualquier Popup, menú o diálogo que quieras poder seleccionar.
 */
fun Modifier.exposeTestTags(): Modifier =
    this.semantics { testTagsAsResourceId = true }
