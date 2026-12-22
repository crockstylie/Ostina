package fr.antoinehory.ostinati.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.ui.graphics.vector.ImageVector
import fr.antoinehory.ostinati.R

/**
 * Navigation basse à **4 onglets** : Bibliothèque, Setlists, Partage, Nearby.
 * Les écrans `SettingsScreen`, `InfoScreen` et `ScoreReaderScreen` s'ouvrent par-dessus.
 */
enum class OstinatiTab(
    @param:StringRes val labelRes: Int,
    val icon: ImageVector
) {
    LIBRARY(R.string.nav_library, Icons.Rounded.LibraryMusic),
    PLAYLISTS(R.string.nav_playlists, Icons.AutoMirrored.Rounded.QueueMusic),
    SHARE(R.string.nav_share, Icons.Rounded.Share),
    NEARBY(R.string.nav_nearby, Icons.Rounded.WifiTethering)
}
