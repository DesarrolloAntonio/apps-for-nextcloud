package com.desarrollodroide.nextcloudapps.network.dav

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import io.ktor.client.HttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.HttpURLConnection
import java.util.concurrent.TimeUnit

/**
 * With OkHttp, which the map brings anyway. Not as the engine of the shared client: with two engines in the app, each
 * client that does not say which one it wants would take whichever comes first.
 */
private class OkHttpDavClient(private val onUnauthorized: (authHeader: String) -> Unit) : DavClient {

    private val client by lazy {
        OkHttpClient.Builder().readTimeout(TIMEOUT_S, TimeUnit.SECONDS).connectTimeout(CONNECT_S, TimeUnit.SECONDS).build()
    }

    override suspend fun propfind(url: String, authHeader: String, body: String): String {
        val request = Request.Builder().url(url)
            .header("Authorization", authHeader)
            .header("Depth", "1")
            .method("PROPFIND", body.toRequestBody("application/xml".toMediaType()))
            .build()
        return runInterruptible(Dispatchers.IO) {
            client.newCall(request).execute().use { response ->
                if (response.code == HttpURLConnection.HTTP_UNAUTHORIZED) onUnauthorized(authHeader)
                if (!response.isSuccessful) throw HttpException(response.code, "PROPFIND: ${response.code}")
                response.body?.string().orEmpty()
            }
        }
    }

    private companion object {
        const val TIMEOUT_S = 60L
        const val CONNECT_S = 10L
    }
}

internal actual fun createDavClient(httpClient: HttpClient, session: NextcloudNetworkSession): DavClient =
    OkHttpDavClient(session::reportUnauthorized)
