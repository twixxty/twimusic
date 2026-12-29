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

    @Volatile
    private var sharedEngineProvider: (() -> HttpClientEngine)? = null

    private val fallbackEngine: HttpClientEngine by lazy {
        OkHttp.create()
    }

    fun useSharedEngine(engine: HttpClientEngine) {
        sharedEngine = engine
        sharedEngineProvider = null
    }

    fun useSharedEngine(provider: () -> HttpClientEngine) {
        sharedEngine = null
        sharedEngineProvider = provider
    }

    private fun resolveEngine(): HttpClientEngine {
        sharedEngine?.let { return it }
        val provider = sharedEngineProvider ?: return fallbackEngine
        return synchronized(this) {
            sharedEngine ?: provider().also { sharedEngine = it }
        }
    }

    fun ktorClient(block: HttpClientConfig<*>.() -> Unit = {}): HttpClient =
        HttpClient(resolveEngine(), block)
}
