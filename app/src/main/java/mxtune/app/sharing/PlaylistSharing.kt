package mxtune.app.sharing

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Network
import androidx.core.content.ContextCompat
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal sealed interface PlaylistSharingConnection {
    data object Idle : PlaylistSharingConnection
    data object Connecting : PlaylistSharingConnection
    data object Offline : PlaylistSharingConnection
    data class Ready(val endpointId: String) : PlaylistSharingConnection
}

internal class PlaylistSharing private constructor(private val app: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val settings = app.getSharedPreferences("playlist_sharing_settings", Context.MODE_PRIVATE)
    private val network = PlaylistShareNetwork(app).state
    private val activityVisible = MutableStateFlow(false)
    private val serviceActive = MutableStateFlow(false)
    private val catalog = LocalPlaylistShares(app) {
        (activityVisible.value || serviceActive.value) && network.value?.internet == true
    }
    private val hasIdentity = MutableStateFlow(catalog.hasIdentity())
    private val revisions = MutableStateFlow(0)
    private val operations = Mutex()
    private val publicationRefresh = Mutex()
    private val mutablePublications = MutableStateFlow<List<HostedPlaylistShare>>(emptyList())
    private val mutableConnection = MutableStateFlow<PlaylistSharingConnection>(PlaylistSharingConnection.Idle)
    private val publicationChanges = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        revisions.update { it + 1 }
    }

    val publications = mutablePublications.asStateFlow()
    val connection = mutableConnection.asStateFlow()

    init {
        catalog.observePublications(publicationChanges)
        scope.launch {
            revisions.collectLatest { refreshPublications() }
        }
        scope.launch {
            combine(activityVisible, serviceActive, hasIdentity, network) { visible, service, known, net ->
                when {
                    !service && !(visible && known) -> PlaylistHostingPlan.Idle
                    net?.internet != true -> PlaylistHostingPlan.Offline
                    else -> PlaylistHostingPlan.Listen(net.network)
                }
            }.distinctUntilChanged().collectLatest { plan ->
                when (plan) {
                    PlaylistHostingPlan.Idle -> mutableConnection.value = PlaylistSharingConnection.Idle
                    PlaylistHostingPlan.Offline -> mutableConnection.value = PlaylistSharingConnection.Offline
                    is PlaylistHostingPlan.Listen -> listen()
                }
            }
        }
    }

    fun lastNickname(): String = settings.getString("nickname", "").orEmpty()

    fun notificationsAvailable(): Boolean = PlaylistSharingService.canNotify(app)

    fun activityStarted() {
        activityVisible.value = true
        scope.launch {
            refreshPublications()
            if (activityVisible.value && publications.value.isNotEmpty() && !serviceActive.value && notificationsAvailable()) {
                runCatching { startService() }
            }
        }
    }

    fun activityStopped() {
        activityVisible.value = false
    }

    fun serviceStarted() {
        serviceActive.value = true
        scope.launch { refreshPublications() }
    }

    fun serviceStopped() {
        serviceActive.value = false
    }

    suspend fun publish(playlistId: String, nickname: String) = withContext(NonCancellable) {
        operations.withLock {
            if (!notificationsAvailable()) throw IOException("Sharing notifications are disabled")
            val exists = publications.value.any { it.playlistId == playlistId }
            val share = catalog.publish(playlistId, nickname)
            try {
                refreshPublications()
                startService()
                settings.edit().putString("nickname", share.nickname).apply()
            } catch (error: Exception) {
                if (!exists) {
                    catalog.revoke(share.id)
                    refreshPublications()
                }
                throw error
            }
        }
    }

    suspend fun revoke(shareId: UUID) = operations.withLock {
        catalog.revoke(shareId)
        refreshPublications()
    }

    private suspend fun refreshPublications(): Unit = publicationRefresh.withLock {
        mutablePublications.value = withContext(Dispatchers.IO) { catalog.publications() }
        if (mutablePublications.value.isEmpty() && serviceActive.value) {
            app.stopService(Intent(app, PlaylistSharingService::class.java))
        }
    }

    private fun startService() {
        ContextCompat.startForegroundService(app, Intent(app, PlaylistSharingService::class.java))
    }

    private suspend fun listen() {
        mutableConnection.value = PlaylistSharingConnection.Connecting
        while (currentCoroutineContext().isActive) {
            try {
                val transport = catalog.bind()
                try {
                    hasIdentity.value = true
                    coroutineScope {
                        launch { transport.serve(catalog) }
                        transport.awaitRelay()
                        mutableConnection.value = PlaylistSharingConnection.Ready(transport.endpointId)
                        awaitCancellation()
                    }
                } finally {
                    runCatching { transport.shutdown() }
                }
            } catch (_: TimeoutCancellationException) {
                mutableConnection.value = PlaylistSharingConnection.Connecting
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                mutableConnection.value = PlaylistSharingConnection.Connecting
            }
            delay(5_000)
        }
    }

    companion object {
        @Volatile private var instance: PlaylistSharing? = null

        fun get(context: Context): PlaylistSharing = instance ?: synchronized(this) {
            instance ?: PlaylistSharing(context.applicationContext).also { instance = it }
        }
    }
}

private sealed interface PlaylistHostingPlan {
    data object Idle : PlaylistHostingPlan
    data object Offline : PlaylistHostingPlan
    data class Listen(val network: Network) : PlaylistHostingPlan
}
