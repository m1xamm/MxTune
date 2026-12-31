package mxtune.app.sharing

import android.net.Uri
import java.util.Base64
import java.util.UUID

internal const val ShareNicknameMaxBytes = 1500
private val EndpointPattern = Regex("[0-9a-f]{64}")
private val ShareIdPattern = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

internal data class PlaylistInvitation(val target: PlaylistShareTarget, val nickname: String)

internal fun playlistShareLink(host: String, target: PlaylistShareTarget, nickname: String): Uri {
    val encodedNickname = Base64.getUrlEncoder().withoutPadding().encodeToString(nickname.encodeToByteArray())
    val payload = Uri.Builder()
        .appendQueryParameter("a", target.endpointId)
        .appendQueryParameter("p", target.shareId.toString())
        .appendQueryParameter("n", encodedNickname)
        .build()
        .encodedQuery
    return Uri.Builder()
        .scheme("https")
        .authority(host)
        .appendPath("mxtune")
        .appendPath("playlist")
        .encodedFragment(payload)
        .build()
}

internal fun parsePlaylistInvitation(uri: Uri, host: String): PlaylistInvitation? {
    if (uri.scheme != "https" || uri.encodedAuthority != host ||
        uri.encodedPath != "/mxtune/playlist" || uri.encodedQuery != null
    ) return null
    val fragment = uri.encodedFragment ?: return null
    if (fragment.length > 2110) return null
    val parts = fragment.split('&')
    if (parts.size != 3) return null
    val fields = parts.associate { it.substringBefore('=') to it.substringAfter('=', "") }
    val endpoint = fields["a"]?.takeIf(EndpointPattern::matches) ?: return null
    val shareId = fields["p"]?.takeIf(ShareIdPattern::matches) ?: return null
    val encodedNickname = fields["n"] ?: return null
    val bytes = try {
        Base64.getUrlDecoder().decode(encodedNickname)
    } catch (_: IllegalArgumentException) {
        return null
    }
    if (bytes.size > ShareNicknameMaxBytes) return null
    val nickname = bytes.decodeToString()
    if (nickname.isBlank() ||
        Base64.getUrlEncoder().withoutPadding().encodeToString(nickname.encodeToByteArray()) != encodedNickname
    ) return null
    return PlaylistInvitation(PlaylistShareTarget(endpoint, UUID.fromString(shareId)), nickname)
}
