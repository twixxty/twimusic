package app.vitune.providers.utils

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp

/**
 * Shared OkHttp-backed Ktor engine for JVM provider modules, allowing the host app to plug in
 * its single shared [HttpClientEngine] so all modules reuse one connection pool and dispatcher.
 */
object ProviderHttp {
    @Volatile
    private var sharedEngine: HttpClientEngine? = null

    private val fallbackEngine: HttpClientEngine by lazy {
        OkHttp.create()
    }

    fun useSharedEngine(engine: HttpClientEngine) {
        sharedEngine = engine
    }

    fun ktorClient(block: HttpClientConfig<*>.() -> Unit = {}): HttpClient =
        HttpClient(sharedEngine ?: fallbackEngine, block)
}
