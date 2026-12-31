package mxtune.app.sharing

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal class PlaylistShareNetwork(context: Context) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val current = MutableStateFlow<SharingNetwork?>(null)
    val state = current.asStateFlow()

    init {
        connectivity.activeNetwork?.let { network ->
            current.value = SharingNetwork(network).withCapabilities(connectivity.getNetworkCapabilities(network))
        }
        connectivity.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                current.update { if (it?.network == network) it else SharingNetwork(network) }
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                current.update { if (it?.network == network) it.withCapabilities(capabilities) else it }
            }

            override fun onLost(network: Network) {
                current.update { if (it?.network == network) null else it }
            }
        })
    }
}

internal data class SharingNetwork(
    val network: Network,
    val internet: Boolean = false,
) {
    fun withCapabilities(capabilities: NetworkCapabilities?): SharingNetwork = copy(
        internet = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
    )
}
