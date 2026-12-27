package app.vitune.android.service

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.graphics.applyCanvas
import androidx.core.graphics.createBitmap
import app.vitune.android.utils.thumbnail
import coil3.imageLoader
import coil3.request.Disposable
import coil3.request.ImageRequest
import coil3.request.allowHardware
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
        lastLoadedUri = null
        lastBitmap = null

        if (uri == null) {
            onDone(bitmap)
            return
        }

        val targetData = uri.thumbnail(512)
        val appContext = context.applicationContext
        currentTask = appContext.imageLoader.enqueue(
            ImageRequest.Builder(appContext)
                .data(targetData)
                .allowHardware(false)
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
                                    .allowHardware(false)
                                    .listener(
                                        onError = { _, _ ->
                                            if (lastUri != uri) return@listener
                                            lastLoadedUri = null
                                            lastBitmap = null
                                            onDone(bitmap)
                                        },
                                        onSuccess = { _, result ->
                                            if (lastUri != uri) return@listener
                                            lastLoadedUri = uri
                                            lastBitmap = result.image.run { toBitmap(width, height) }
                                            onDone(bitmap)
                                        }
                                    )
                                    .build()
                            )
                        }
                    },
                    onSuccess = { _, result ->
                        if (lastUri != uri) return@listener
                        lastLoadedUri = uri
                        lastBitmap = result.image.run { toBitmap(width, height) }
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
