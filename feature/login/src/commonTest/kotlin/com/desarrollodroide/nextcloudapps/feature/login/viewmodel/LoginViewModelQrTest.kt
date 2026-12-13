package com.desarrollodroide.nextcloudapps.feature.login.viewmodel

import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.LoginUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.login.model.LoginUiState
import com.desarrollodroide.nextcloudapps.model.OneTimeCodeAlreadyUsedException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Login por QR. El parser ya se prueba aparte (`NextcloudLoginLinkTest`); aquí lo que se comprueba
 * es lo que hace el ViewModel con el resultado: que un QR bueno entra de verdad y que uno malo NO
 * llega a la red.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelQrTest {

    private lateinit var authRepo: FakeAuthRepository
    private lateinit var loginUseCase: LoginUseCase
    private lateinit var sessionUseCase: SessionUseCase

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        authRepo = FakeAuthRepository()
        loginUseCase = LoginUseCase(authRepo)
        sessionUseCase = SessionUseCase(authRepo, MinimalFakeBoardRepository(), MinimalFakeNewsRepository(), clearWebViewCookies = {})
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() = LoginViewModel(loginUseCase, sessionUseCase)

    @Test
    fun `un QR valido entra y guarda la sesion`() = runTest {
        val viewModel = createViewModel()

        viewModel.loginWithScannedLink(
            "nc://login/user:antonio&password:abcde-12345&server:https://cloud.example.com"
        )

        assertIs<LoginUiState.Success>(viewModel.uiState.value)
        val saved = authRepo.saveSessionCalls.single()
        assertEquals("antonio", saved.username)
        assertEquals("https://cloud.example.com", saved.serverUrl)
    }

    @Test
    fun `la contrasena de un nc login se usa tal cual y NO se canjea`() = runTest {
        // Un `nc://login/` ya trae una contraseña de aplicación. Pasarla por `getapppassword`
        // —lo que hace el login manual— devuelve 403 «ya estás usando una contraseña de
        // aplicación», y la app lo traducía a «esta cuenta necesita 2FA».
        val viewModel = createViewModel()

        viewModel.loginWithScannedLink(
            "nc://login/user:antonio&password:YA-ES-APP-PASSWORD&server:https://cloud.example.com"
        )

        assertTrue(authRepo.loginDirectCalls.isEmpty(), "el QR no puede pasar por getapppassword")
        assertTrue(authRepo.exchangeOneTimeCalls.isEmpty(), "un nc://login NO se canjea, ya es la buena")
        assertEquals("YA-ES-APP-PASSWORD", authRepo.createAccountCalls.single().appPassword)
        assertEquals("YA-ES-APP-PASSWORD", authRepo.saveSessionCalls.single().appPassword)
    }

    @Test
    fun `un onetime-login se canjea primero y se entra con la contrasena nueva`() = runTest {
        // El fallo de verdad, el que costó dos vueltas. El `password` de un `nc://onetime-login/`
        // NO es una contraseña de aplicación: es un token de un solo uso que sólo vale para
        // `GET /ocs/v2.php/core/getapppassword-onetime`. Usándolo directo, TODA petición rebota —
        // el «Session validation: invalid» sobre un código recién generado.
        authRepo.exchangeOneTimeResult = Result.success("LA-PERMANENTE")
        val viewModel = createViewModel()

        viewModel.loginWithScannedLink(
            "nc://onetime-login/user:Marta&password:EL-DE-UN-SOLO-USO&server:https://nube.example.ts.net:8086"
        )

        assertEquals(
            Triple("https://nube.example.ts.net:8086", "Marta", "EL-DE-UN-SOLO-USO"),
            authRepo.exchangeOneTimeCalls.single(),
            "hay que canjear el token antes de nada"
        )
        // Y lo que se guarda es la PERMANENTE, no la del QR.
        assertEquals("LA-PERMANENTE", authRepo.saveSessionCalls.single().appPassword)
        assertIs<LoginUiState.Success>(viewModel.uiState.value)
    }

    @Test
    fun `un onetime-login ya gastado lo dice sin dejar sesion a medias`() = runTest {
        authRepo.exchangeOneTimeResult = Result.failure(OneTimeCodeAlreadyUsedException())
        val viewModel = createViewModel()

        viewModel.loginWithScannedLink(
            "nc://onetime-login/user:Marta&password:GASTADO&server:https://cloud.example.com"
        )

        val error = assertIs<LoginUiState.Error>(viewModel.uiState.value)
        assertTrue(
            error.message.contains("already been used", ignoreCase = true),
            "el mensaje tiene que apuntar al código: ${error.message}"
        )
        assertTrue(authRepo.saveSessionCalls.isEmpty(), "no puede haber guardado nada")
        assertTrue(authRepo.createAccountCalls.isEmpty(), "ni haber construido una cuenta")
    }

    @Test
    fun `un QR ya usado o revocado no te mete en la app`() = runTest {
        // `createAccountFromPollResponse` NO comprueba nada: si el servidor rechaza las
        // credenciales se traga el fallo y devuelve una cuenta igual. Sin la validación posterior,
        // entrabas «bien» y todo lo de dentro fallaba sin explicación.
        authRepo.validateSessionResult = false
        val viewModel = createViewModel()

        viewModel.loginWithScannedLink(
            "nc://login/user:antonio&password:YA-REVOCADA&server:https://cloud.example.com"
        )

        val error = assertIs<LoginUiState.Error>(viewModel.uiState.value)
        assertTrue(
            error.message.contains("already been used", ignoreCase = true),
            "el mensaje tiene que apuntar al código, no a la cuenta: ${error.message}"
        )
        assertEquals(1, authRepo.clearPersistedSessionCalls.size, "no puede quedarse la sesión mala guardada")
    }

    @Test
    fun `el servidor y el usuario del QR quedan en el formulario`() = runTest {
        // Si el login falla, el usuario tiene que ver de qué cuenta se trataba para corregir a
        // mano; volver a escanear a ciegas no le dice nada.
        authRepo.validateSessionResult = false
        val viewModel = createViewModel()

        viewModel.loginWithScannedLink(
            "nc://login/user:antonio&password:revocada&server:https://cloud.example.com"
        )

        assertEquals("https://cloud.example.com", viewModel.loginFormState.value.serverUrl)
        assertEquals("antonio", viewModel.manualLoginState.value.username)
        assertIs<LoginUiState.Error>(viewModel.uiState.value)
    }

    @Test
    fun `la contrasena escaneada no se vuelca al formulario`() = runTest {
        // El `LoginFormState` acaba en los logs cuando algo va mal, y el campo de contraseña se
        // pinta en pantalla. La contraseña del QR se usa y se tira.
        val viewModel = createViewModel()

        viewModel.loginWithScannedLink(
            "nc://login/user:antonio&password:NO-DEBE-QUEDARSE&server:https://cloud.example.com"
        )

        assertEquals("", viewModel.manualLoginState.value.password)
    }

    @Test
    fun `un QR que no es de Nextcloud ni siquiera toca la red`() = runTest {
        val viewModel = createViewModel()

        // Un QR de wifi, de los que la gente tiene pegados en la nevera.
        viewModel.loginWithScannedLink("WIFI:S:MiRed;T:WPA;P:1234;;")

        assertTrue(authRepo.createAccountCalls.isEmpty(), "no se puede llamar al servidor con esto")
        val error = assertIs<LoginUiState.Error>(viewModel.uiState.value)
        assertTrue(
            error.message.contains("app password", ignoreCase = true),
            "el mensaje debe decir dónde se saca el código bueno: ${error.message}"
        )
    }

    @Test
    fun `un enlace de Nextcloud roto se distingue de uno que no es de Nextcloud`() = runTest {
        val viewModel = createViewModel()

        viewModel.loginWithScannedLink("nc://login/user:antonio&server:https://cloud.example.com")

        assertTrue(authRepo.createAccountCalls.isEmpty())
        val error = assertIs<LoginUiState.Error>(viewModel.uiState.value)
        assertTrue(
            error.message.contains("incomplete", ignoreCase = true),
            "aquí el QR sí es de Nextcloud, el mensaje no puede ser el mismo: ${error.message}"
        )
    }

    @Test
    fun `un servidor con javascript en el QR no llega a la capa de red`() = runTest {
        val viewModel = createViewModel()

        viewModel.loginWithScannedLink("nc://login/user:a&password:b&server:javascript:alert(1)")

        assertTrue(authRepo.createAccountCalls.isEmpty())
        assertIs<LoginUiState.Error>(viewModel.uiState.value)
    }

    @Test
    fun `si la sesion no se puede guardar no se dice que ha entrado`() = runTest {
        // DATA-44 otra vez, por la puerta del QR: sin sesión guardada, todo lo de dentro falla.
        authRepo.saveSessionResult = Result.failure(IllegalStateException("disco lleno"))
        val viewModel = createViewModel()

        viewModel.loginWithScannedLink(
            "nc://login/user:antonio&password:abcde&server:https://cloud.example.com"
        )

        assertIs<LoginUiState.Error>(viewModel.uiState.value)
    }

    @Test
    fun `recordar sesion guarda servidor y usuario pero nunca la contrasena`() = runTest {
        val viewModel = createViewModel()
        viewModel.updateRememberSession(true)

        viewModel.loginWithScannedLink(
            "nc://login/user:antonio&password:SECRETO&server:https://cloud.example.com"
        )

        val saved = authRepo.saveCredentialsCalls.single()
        assertEquals("antonio", saved.username)
        assertEquals("https://cloud.example.com", saved.serverUrl)
        assertEquals("", saved.password, "COMMON-17: la contraseña no se guarda nunca")
    }

    @Test
    fun `sin recordar sesion no se guarda nada del QR`() = runTest {
        val viewModel = createViewModel()

        viewModel.loginWithScannedLink(
            "nc://login/user:antonio&password:abcde&server:https://cloud.example.com"
        )

        assertTrue(authRepo.saveCredentialsCalls.isEmpty())
    }
}
