package app.vitune.android.models

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.PrimaryKey

@Immutable
@Entity
data class FavouritePartLoop(
    @PrimaryKey val mediaId: String,
    val title: String = "",
    val artist: String = "",
    val startMs: Long,
    val endMs: Long,
    val crossfadeEnabled: Boolean = true,
    val crossfadeDurationSec: Float = 2f,
    val updatedAt: Long = System.currentTimeMillis()
)
