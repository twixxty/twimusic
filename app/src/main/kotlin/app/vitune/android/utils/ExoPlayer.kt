@file:OptIn(UnstableApi::class)

package app.vitune.android.utils

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import kotlinx.coroutines.CancellationException
import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.EOFException
import java.net.ConnectException
import java.net.Inet4Address
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.pow

class RangeHandlerDataSourceFactory(private val parent: DataSource.Factory) : DataSource.Factory {
    class Source(private val parent: DataSource) : DataSource by parent {
        override fun open(dataSpec: DataSpec) = runCatching {
            parent.open(dataSpec)
        }.getOrElse { e ->
            if (
                e.findCause<EOFException>() != null ||
                e.findCause<InvalidResponseCodeException>()?.responseCode == 416
            ) {
                runCatching { parent.close() }
                parent.open(
                    dataSpec
                        .buildUpon()
                        .setHttpRequestHeaders(
                            dataSpec.httpRequestHeaders.filterNot {
                                it.key.equals("range", ignoreCase = true)
                            }
                        )
                        .setLength(C.LENGTH_UNSET.toLong())
                        .build()
                )
            } else throw e
        }

        override fun getResponseHeaders(): Map<String, List<String>> = parent.responseHeaders
    }

    override fun createDataSource() = Source(parent.createDataSource())
}

class CatchingDataSourceFactory(
    private val parent: DataSource.Factory,
    private val onError: ((Throwable) -> Unit)?
) : DataSource.Factory {
    inner class Source(private val parent: DataSource) : DataSource by parent {
        override fun open(dataSpec: DataSpec) = runCatching {
            parent.open(dataSpec)
        }.getOrElse { ex ->
            runCatching { parent.close() }
            ex.printStackTrace()
            // Plain-text causes survive R8 renaming; this is what tells a 403 from a timeout.
            Log.e(
                "TwiStream",
                "open failed pos=${dataSpec.position} len=${dataSpec.length}: " +
                    generateSequence(ex) { it.cause }.take(6).joinToString(" <- ") {
                        "${it.javaClass.simpleName}(${it.message})"
                    }
            )

            if (ex is PlaybackException) throw ex
            else throw PlaybackException(
                /* message = */ generateSequence(ex) { it.cause }.take(8).lastOrNull()?.let { root ->
                    "${root.javaClass.simpleName}: ${root.message ?: "no details"}"
                } ?: "Unknown playback error",
                /* cause = */ ex,
                /* errorCode = */ PlaybackException.ERROR_CODE_UNSPECIFIED
            ).also { onError?.invoke(it) }
        }

        override fun getResponseHeaders(): Map<String, List<String>> = parent.responseHeaders
    }

    override fun createDataSource() = Source(parent.createDataSource())
}

fun DataSource.Factory.handleRangeErrors(): DataSource.Factory = RangeHandlerDataSourceFactory(this)
fun DataSource.Factory.handleUnknownErrors(
    onError: ((Throwable) -> Unit)? = null
): DataSource.Factory = CatchingDataSourceFactory(
    parent = this,
    onError = onError
)

class FallbackDataSourceFactory(
    private val upstream: DataSource.Factory,
    private val fallback: DataSource.Factory
) : DataSource.Factory {
    inner class Source(private val parent: DataSource) : DataSource by parent {
        override fun open(dataSpec: DataSpec) = runCatching {
            parent.open(dataSpec)
        }.getOrElse { ex ->
            ex.printStackTrace()

            runCatching {
                fallback.createDataSource().open(dataSpec)
            }.getOrElse { fallbackEx ->
                fallbackEx.printStackTrace()

                throw ex
            }
        }

        override fun getResponseHeaders(): Map<String, List<String>> = parent.responseHeaders
    }

    override fun createDataSource() = Source(upstream.createDataSource())
}

fun DataSource.Factory.withFallback(
    fallbackFactory: DataSource.Factory
): DataSource.Factory = FallbackDataSourceFactory(this, fallbackFactory)

fun DataSource.Factory.withFallback(
    context: Context,
    resolver: ResolvingDataSource.Resolver
) = withFallback(ResolvingDataSource.Factory(DefaultDataSource.Factory(context), resolver))

class RetryingDataSourceFactory(
    private val parent: DataSource.Factory,
    private val maxRetries: Int,
    private val printStackTrace: Boolean,
    private val exponential: Boolean,
    private val predicate: (Throwable) -> Boolean
) : DataSource.Factory {
    inner class Source(private val parent: DataSource) : DataSource by parent {
        override fun open(dataSpec: DataSpec): Long {
            var lastException: Throwable? = null
            var retries = 0
            while (retries < maxRetries) {
                if (retries > 0) Log.d(TAG, "Retry $retries of $maxRetries fetching datasource")

                @Suppress("TooGenericExceptionCaught")
                return try {
                    parent.open(dataSpec)
                } catch (ex: Throwable) {
                    runCatching { parent.close() }
                    lastException = ex
                    if (printStackTrace) Log.e(
                        /* tag = */ TAG,
                        /* msg = */ "Exception caught by retry mechanism",
                        /* tr = */ ex
                    )
                    if (predicate(ex)) {
                        val time = if (exponential) 1000L * 2.0.pow(retries).toLong() else 2500L
                        Log.d(TAG, "Retry policy accepted retry, sleeping for $time milliseconds")
                        Thread.sleep(time)
                        retries++
                        continue
                    }
                    Log.e(
                        TAG,
                        "Retry policy declined retry, throwing the last exception..."
                    )
                    throw ex
                }
            }
            Log.e(
                TAG,
                "Max retries $maxRetries exceeded, throwing the last exception..."
            )
            throw lastException!!
        }

        override fun getResponseHeaders(): Map<String, List<String>> = parent.responseHeaders
    }

    override fun createDataSource() = Source(parent.createDataSource())
}

inline fun <reified T : Throwable> DataSource.Factory.retryIf(
    maxRetries: Int = 5,
    printStackTrace: Boolean = false,
    exponential: Boolean = true
) = retryIf(maxRetries, printStackTrace, exponential) { ex ->
    val cause = ex.findCause<T>()
    cause != null && cause !is CancellationException
}

private const val TAG = "DataSource.Factory"

fun DataSource.Factory.retryIf(
    maxRetries: Int = 5,
    printStackTrace: Boolean = false,
    exponential: Boolean = true,
    predicate: (Throwable) -> Boolean
): DataSource.Factory =
    RetryingDataSourceFactory(this, maxRetries, printStackTrace, exponential, predicate)

val Cache.asDataSource: CacheDataSource.Factory get() = CacheDataSource.Factory().setCache(this)

private const val DEAD_NODE_TTL_MS = 5 * 60 * 1000L
private val GOOGLEVIDEO_HOST_REGEX = Regex("""^([^.]+---)(sn-[^.]+)(\.googlevideo\.com)$""")
private val deadGoogleVideoNodes = ConcurrentHashMap<String, Long>()

private fun isNodeDead(node: String, now: Long): Boolean {
    val expiresAt = deadGoogleVideoNodes[node] ?: return false
    if (now >= expiresAt) {
        deadGoogleVideoNodes.remove(node, expiresAt)
        return false
    }
    return true
}

/**
 * When an ISP's local Google Global Cache (GGC) node is unreachable (e.g. IPv6-only dead subnet),
 * `SocketTimeoutException` hits every retry against the same `rr*---sn-*.googlevideo.com` host.
 * GoogleVideo URLs carry backup mirror nodes in the `mn=` query parameter (signed identically),
 * so on connect timeout/refusal we fail over to the next mirror and remember the dead node briefly.
 */
private class GoogleVideoMirrorFailoverInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()
        val originalUrl = originalRequest.url
        val hostMatch = GOOGLEVIDEO_HOST_REGEX.matchEntire(originalUrl.host)
            ?: return chain.proceed(originalRequest)

        val prefix = hostMatch.groupValues[1]
        val primaryNode = hostMatch.groupValues[2]
        val suffix = hostMatch.groupValues[3]

        val mirrorNodes = originalUrl.queryParameter("mn")
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.startsWith("sn-") }
            ?.distinct()
            .orEmpty()

        if (mirrorNodes.none { it != primaryNode }) {
            return chain.proceed(originalRequest)
        }

        val allNodes = buildList {
            add(primaryNode)
            mirrorNodes.forEach { if (it != primaryNode) add(it) }
        }

        val now = System.currentTimeMillis()
        val orderedNodes = buildList {
            val healthy = allNodes.filterNot { isNodeDead(it, now) }
            val dead = allNodes.filter { isNodeDead(it, now) }
            addAll(healthy)
            addAll(dead)
        }

        val baseFallbackCount = originalUrl.queryParameter("fallback_count")?.toIntOrNull() ?: 0
        var lastException: Exception? = null

        orderedNodes.forEachIndexed { index, node ->
            val targetHost = "$prefix$node$suffix"
            val request = if (node == primaryNode && index == 0) {
                originalRequest
            } else {
                val updatedUrl = originalUrl.newBuilder()
                    .host(targetHost)
                    .setQueryParameter("fallback_count", (baseFallbackCount + index).toString())
                    .build()
                originalRequest.newBuilder()
                    .url(updatedUrl)
                    .removeHeader("Host")
                    .build()
            }

            try {
                if (node != primaryNode) {
                    Log.i("TwiStream", "Failing over googlevideo host ${originalUrl.host} -> $targetHost")
                }
                return chain.proceed(request)
            } catch (e: SocketTimeoutException) {
                deadGoogleVideoNodes[node] = System.currentTimeMillis() + DEAD_NODE_TTL_MS
                Log.w("TwiStream", "Timeout connecting to $targetHost; marking node dead for 5m")
                lastException = e
            } catch (e: ConnectException) {
                deadGoogleVideoNodes[node] = System.currentTimeMillis() + DEAD_NODE_TTL_MS
                Log.w("TwiStream", "Connect error on $targetHost; marking node dead for 5m")
                lastException = e
            }
        }

        throw lastException ?: SocketTimeoutException("All googlevideo mirrors failed for ${originalUrl.host}")
    }
}

private class RangeNotSatisfiableRetryInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)
        if (response.code != 416) return response

        val reqRange = request.header("Range")
        val queryRange = request.url.queryParameter("range")
        val respContentRange = response.header("Content-Range")
        Log.w(
            "TwiStream",
            "HTTP 416 on ${request.url.host} reqRange=$reqRange queryRange=$queryRange respContentRange=$respContentRange; retrying without Range"
        )

        if (reqRange == null && queryRange == null) return response

        response.close()
        val retryBuilder = request.newBuilder().removeHeader("Range")
        if (queryRange != null) {
            retryBuilder.url(
                request.url.newBuilder()
                    .removeAllQueryParameters("range")
                    .build()
            )
        }
        return chain.proceed(retryBuilder.build())
    }
}

private val streamingOkHttpClient: OkHttpClient by lazy {
    SharedHttp.okHttpClient.newBuilder()
        .addInterceptor(RangeNotSatisfiableRetryInterceptor())
        .addInterceptor(GoogleVideoMirrorFailoverInterceptor())
        .dns(
            Dns { hostname ->
                // Prefer IPv4 addresses first so broken carrier IPv6 routes to googlevideo.com
                // don't stall for the full connect timeout while still falling back to IPv6.
                Dns.SYSTEM.lookup(hostname).sortedBy { if (it is Inet4Address) 0 else 1 }
            }
        )
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
}

val Context.defaultDataSource
    get() = DefaultDataSource.Factory(
        this,
        OkHttpDataSource.Factory(streamingOkHttpClient)
            .setUserAgent("Mozilla/5.0 (Windows NT 10.0; rv:91.0) Gecko/20100101 Firefox/91.0")
    )
