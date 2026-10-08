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
///
/// **La espera no se corta con la cancelación de quien llama.** SwiftUI cancela la tarea del
/// `.refreshable` a los pocos milisegundos de empezar en estas pantallas (medido en el iPhone el
/// 2026-10-07 con red lenta simulada: `Task.isCancelled == true` a los 7 ms), y el bucle salía en
/// cuanto lo veía: el indicador se iba al soltar el dedo aunque la recarga durase 9 s más, en las
/// cuatro features. Por eso el sondeo corre en una tarea propia y aquí sólo se espera su resultado;
/// los dos topes de abajo siguen garantizando que acaba.
@MainActor
func awaitLoadingFinished(
    timeout: TimeInterval = 30,
    startGrace: TimeInterval = 0.3,
    isLoading: @escaping @MainActor () -> Bool
) async {
    let poll = Task { @MainActor in
        await pollUntilLoadingFinished(timeout: timeout, startGrace: startGrace, isLoading: isLoading)
    }
    await poll.value
}

@MainActor
private func pollUntilLoadingFinished(
    timeout: TimeInterval = 30,
    startGrace: TimeInterval = 0.3,
    isLoading: () -> Bool
) async {
    let step: UInt64 = 50_000_000  // 50 ms

    // 1. Dar un momento a que la carga arranque: el estado se actualiza de forma asíncrona y sin
    //    esto veríamos `false` en la primera vuelta y volveríamos enseguida.
    var waitedForStart: TimeInterval = 0
    while !isLoading() && waitedForStart < startGrace {
        try? await Task.sleep(nanoseconds: step)
        waitedForStart += 0.05
    }

    // 2. Y ahora sí: esperar a que acabe. El tope evita que un flag que se quede pegado deje el
    //    indicador girando para siempre.
    var waited: TimeInterval = 0
    while isLoading() && waited < timeout {
        try? await Task.sleep(nanoseconds: step)
        waited += 0.05
    }
}
