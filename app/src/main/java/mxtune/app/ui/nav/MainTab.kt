package mxtune.app.ui.nav

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import mxtune.app.R

enum class MainTab(
    @param:StringRes val labelRes: Int,
    @param:DrawableRes val iconRes: Int,
    val inNav: Boolean = true,
) {
    Home(R.string.nav_home, R.drawable.ic_nav_home),
    Playlists(R.string.nav_playlists, R.drawable.ic_nav_playlists),
    Search(R.string.nav_search, R.drawable.ic_nav_search),
    Settings(R.string.nav_settings, R.drawable.ic_nav_settings, inNav = false),
}
