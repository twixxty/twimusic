package app.vitune.android.utils

import android.os.Parcelable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.parcelize.Parcelize

@Stable
class SynchronizedLyrics(
    val sentences: ImmutableMap<Long, String>,
    private val positionProvider: () -> Long
) {
    private val timestamps: LongArray = LongArray(sentences.size).also { array ->
        var i = 0
        for (key in sentences.keys) {
            array[i++] = key
        }
    }

    var index by mutableIntStateOf(currentIndex)
        private set

    private val currentIndex: Int
        get() {
            if (timestamps.isEmpty()) return 0
            val pos = positionProvider()
            var low = 0
            var high = timestamps.size - 1
            var result = -1
            while (low <= high) {
                val mid = (low + high) ushr 1
                if (timestamps[mid] < pos) {
                    result = mid
                    low = mid + 1
                } else {
                    high = mid - 1
                }
            }
            return if (result == -1) 0 else result
        }

    fun update(): Boolean {
        val newIndex = currentIndex
        return if (newIndex != index) {
            index = newIndex
            true
        } else false
    }
}

@Parcelize
@Immutable
data class SynchronizedLyricsState(
    val sentences: Map<Long, String>?,
    val offset: Long
) : Parcelable
