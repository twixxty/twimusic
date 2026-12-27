package app.vitune.android.utils

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Shared OkHttp pool + Ktor engine so all API, lyrics, canvas, and WebSocket clients reuse one
 * connection pool, dispatcher, and TLS session cache instead of spawning ~20 separate engines.
 */
object SharedHttp {
    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(10, 5, TimeUnit.MINUTES))
            .dispatcher(Dispatcher())
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    /**
     * Shared Ktor engine backed by [okHttpClient]. Never close derived [HttpClient] instances
     * directly because closing a shared engine shuts down the shared OkHttp dispatcher.
     */
    val ktorEngine: HttpClientEngine by lazy {
        OkHttp.create { preconfigured = okHttpClient }
    }

    fun ktorClient(block: HttpClientConfig<*>.() -> Unit = {}): HttpClient =
        HttpClient(ktorEngine, block)
}
