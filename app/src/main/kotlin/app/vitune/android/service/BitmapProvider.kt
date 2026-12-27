package app.vitune.android.service

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import androidx.core.graphics.applyCanvas
import androidx.core.graphics.createBitmap
import app.vitune.android.utils.thumbnail
import coil3.imageLoader
import coil3.request.Disposable
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap

class BitmapProvider(
    private val getBitmapSize: () -> Int,
    private val getColor: (isDark: Boolean) -> Int,
    private val context: Context
) {
    @Volatile
    @set:Synchronized
    var lastUri: Uri? = null
        private set

    @Volatile
    @set:Synchronized
    var lastLoadedUri: Uri? = null
        private set

    val bitmapState = kotlinx.coroutines.flow.MutableStateFlow<Bitmap?>(null)

    @set:Synchronized
    private var lastBitmap: Bitmap? = null
        get() = field?.takeUnless { it.isRecycled }
        set(value) {
            field = value
            bitmapState.value = value
            listener?.invoke(value)
        }
    private var lastIsSystemInDarkMode = false
    private var currentTask: Disposable? = null
    private var preloadUri: Uri? = null
    private var preloadTask: Disposable? = null
    private val preloadedBitmaps = LruCache<Uri, Bitmap>(4)

    private lateinit var defaultBitmap: Bitmap
    val bitmap get() = lastBitmap ?: defaultBitmap

    private var listener: ((Bitmap?) -> Unit)? = null

    init {
        setDefaultBitmap()
    }

    fun setDefaultBitmap(): Boolean {
        val isSystemInDarkMode = context.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

        var oldBitmap: Bitmap? = null
        if (::defaultBitmap.isInitialized) {
            if (isSystemInDarkMode == lastIsSystemInDarkMode) return false
            oldBitmap = defaultBitmap
        }

        lastIsSystemInDarkMode = isSystemInDarkMode

        val size = getBitmapSize().coerceAtMost(128)
        defaultBitmap = createBitmap(size, size).applyCanvas {
            drawColor(getColor(isSystemInDarkMode))
        }
        oldBitmap?.recycle()

        return lastBitmap == null
    }

    private fun targetBitmapSize(): Int = getBitmapSize().coerceIn(128, 512)

    private fun getPreloaded(uri: Uri): Bitmap? = synchronized(preloadedBitmaps) {
        preloadedBitmaps.get(uri)?.takeUnless { it.isRecycled } ?: run {
            preloadedBitmaps.remove(uri)
            null
        }
    }

    private fun putPreloaded(uri: Uri, bmp: Bitmap) {
        if (bmp.isRecycled) return
        synchronized(preloadedBitmaps) {
            preloadedBitmaps.put(uri, bmp)
        }
    }

    fun preload(uri: Uri?) {
        if (uri == null || uri == lastUri || uri == lastLoadedUri || getPreloaded(uri) != null || uri == preloadUri) return

        preloadTask?.dispose()
        preloadUri = uri
        val targetSize = targetBitmapSize()
        val targetData = uri.thumbnail(targetSize)
        val appContext = context.applicationContext

        preloadTask = appContext.imageLoader.enqueue(
            ImageRequest.Builder(appContext)
                .data(targetData)
                .size(targetSize)
                .allowHardware(false)
                .crossfade(false)
                .listener(
                    onError = { _, _ ->
                        if (preloadUri != uri) return@listener
                        if (targetData == uri) {
                            preloadUri = null
                            preloadTask = null
                        } else {
                            preloadTask = appContext.imageLoader.enqueue(
                                ImageRequest.Builder(appContext)
                                    .data(uri)
                                    .size(targetSize)
                                    .allowHardware(false)
                                    .crossfade(false)
                                    .listener(
                                        onError = { _, _ ->
                                            if (preloadUri == uri) {
                                                preloadUri = null
                                                preloadTask = null
                                            }
                                        },
                                        onSuccess = { _, result ->
                                            if (preloadUri != uri) return@listener
                                            preloadUri = null
                                            preloadTask = null
                                            val bmp = result.image.run {
                                                toBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1))
                                            }
                                            putPreloaded(uri, bmp)
                                        }
                                    )
                                    .build()
                            )
                        }
                    },
                    onSuccess = { _, result ->
                        if (preloadUri != uri) return@listener
                        preloadUri = null
                        preloadTask = null
                        val bmp = result.image.run {
                            toBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1))
                        }
                        putPreloaded(uri, bmp)
                    }
                )
                .build()
        )
    }

    fun load(
        uri: Uri?,
        onDone: (Bitmap) -> Unit = { }
    ) {
        if (lastUri == uri && (uri == null || (lastLoadedUri == uri && lastBitmap != null))) {
            listener?.invoke(lastBitmap)
            return
        }

        val oldTask = currentTask
        currentTask = null
        oldTask?.dispose()

        lastUri = uri

        if (uri == null) {
            lastLoadedUri = null
            lastBitmap = null
            onDone(bitmap)
            return
        }

        getPreloaded(uri)?.let { cached ->
            lastLoadedUri = uri
            lastBitmap = cached
            onDone(cached)
            return
        }

        lastLoadedUri = null
        lastBitmap = null

        val targetSize = targetBitmapSize()
        val targetData = uri.thumbnail(targetSize)
        val appContext = context.applicationContext
        currentTask = appContext.imageLoader.enqueue(
            ImageRequest.Builder(appContext)
                .data(targetData)
                .size(targetSize)
                .allowHardware(false)
                .crossfade(false)
                .listener(
                    onError = { _, _ ->
                        if (lastUri != uri) return@listener
                        if (targetData == uri) {
                            lastLoadedUri = null
                            lastBitmap = null
                            onDone(bitmap)
                        } else {
                            // Try raw URI as fallback before giving up.
                            currentTask = appContext.imageLoader.enqueue(
                                ImageRequest.Builder(appContext)
                                    .data(uri)
                                    .size(targetSize)
                                    .allowHardware(false)
                                    .crossfade(false)
                                    .listener(
                                        onError = { _, _ ->
                                            if (lastUri != uri) return@listener
                                            lastLoadedUri = null
                                            lastBitmap = null
                                            onDone(bitmap)
                                        },
                                        onSuccess = { _, result ->
                                            if (lastUri != uri) return@listener
                                            val bmp = result.image.run {
                                                toBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1))
                                            }
                                            putPreloaded(uri, bmp)
                                            lastLoadedUri = uri
                                            lastBitmap = bmp
                                            onDone(bitmap)
                                        }
                                    )
                                    .build()
                            )
                        }
                    },
                    onSuccess = { _, result ->
                        if (lastUri != uri) return@listener
                        val bmp = result.image.run {
                            toBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1))
                        }
                        putPreloaded(uri, bmp)
                        lastLoadedUri = uri
                        lastBitmap = bmp
                        onDone(bitmap)
                    }
                )
                .build()
        )
    }

    fun clear() {
        currentTask?.dispose()
        currentTask = null
        lastUri = null
        lastLoadedUri = null
        lastBitmap = null
    }

    fun setListener(callback: ((Bitmap?) -> Unit)?) {
        listener = callback
        listener?.invoke(lastBitmap)
    }
}
