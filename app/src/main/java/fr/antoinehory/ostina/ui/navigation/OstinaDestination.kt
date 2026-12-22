package fr.antoinehory.ostina.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.ui.graphics.vector.ImageVector
import fr.antoinehory.ostina.R

/**
 * Navigation basse épurée à **3 onglets max** (alignée `UI_UX_SPEC.md` §2.1).
 * Le lecteur `ScoreReaderScreen` s'ouvre plein écran par-dessus ces onglets.
 */
enum class OstinaTab(
    @param:StringRes val labelRes: Int,
    val icon: ImageVector
) {
    LIBRARY(R.string.nav_library, Icons.Rounded.LibraryMusic),
    PLAYLISTS(R.string.nav_playlists, Icons.AutoMirrored.Rounded.QueueMusic),
    NEARBY(R.string.nav_nearby, Icons.Rounded.WifiTethering)
}
