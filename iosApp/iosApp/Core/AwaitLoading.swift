import Foundation

/// IOS-19: esperar a que la carga **termine de verdad**, en vez de dormir medio segundo.
///
/// Los cuatro `refresh()` de los wrappers hacían `viewModel.loadX()` y luego
/// `Task.sleep(500 ms)`. El indicador de "tirar para refrescar" desaparecía a los 500 ms pasara lo
/// que pasara: con el NAS lento, la lista se quedaba con los datos viejos y sin ninguna señal de
/// que seguía trabajando; y si la carga era instantánea, medio segundo de espera regalada.
///
/// Esto espera al estado real del ViewModel, con dos topes para que nunca se quede colgado:
/// una gracia corta por si la carga aún no ha arrancado, y un límite total.
///
/// - Parameter isLoading: se consulta en cada vuelta; devuelve el flag de carga del ViewModel.
@MainActor
func awaitLoadingFinished(
    timeout: TimeInterval = 30,
    startGrace: TimeInterval = 0.3,
    isLoading: () -> Bool
) async {
    let step: UInt64 = 50_000_000  // 50 ms

    // 1. Dar un momento a que la carga arranque: el estado se actualiza de forma asíncrona y sin
    //    esto veríamos `false` en la primera vuelta y volveríamos enseguida.
    var waitedForStart: TimeInterval = 0
    while !isLoading() && waitedForStart < startGrace {
        if Task.isCancelled { return }
        try? await Task.sleep(nanoseconds: step)
        waitedForStart += 0.05
    }

    // 2. Y ahora sí: esperar a que acabe. El tope evita que un flag que se quede pegado deje el
    //    indicador girando para siempre.
    var waited: TimeInterval = 0
    while isLoading() && waited < timeout {
        if Task.isCancelled { return }
        try? await Task.sleep(nanoseconds: step)
        waited += 0.05
    }
}
