package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.ui.Modifier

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
 * En iOS no existe el concepto: `accessibilityIdentifier` ya es visible para XCUITest, así que la
 * implementación no hace nada.
 *
 * Aplícalo en el contenido de cualquier Popup, menú o diálogo que quieras poder seleccionar.
 */
expect fun Modifier.exposeTestTags(): Modifier
