package mxtune.app.sharing

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import mxtune.app.MainActivity
import mxtune.app.R

class PlaylistSharingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sharing by lazy { PlaylistSharing.get(this) }
    private var updates: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!canNotify(this)) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        ServiceCompat.startForeground(
            this,
            NotificationId,
            notification(sharing.publications.value.size, sharing.connection.value),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
        )
        sharing.serviceStarted()
        if (updates == null) {
            updates = scope.launch {
                val manager = getSystemService(NotificationManager::class.java)
                combine(sharing.publications, sharing.connection) { shares, connection ->
                    notification(shares.size, connection)
                }.collect { manager.notify(NotificationId, it) }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        sharing.serviceStopped()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun notification(count: Int, connection: PlaylistSharingConnection): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            NotificationId,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val message = when (connection) {
            PlaylistSharingConnection.Offline -> getString(R.string.playlist_share_offline)
            PlaylistSharingConnection.Idle, PlaylistSharingConnection.Connecting -> getString(R.string.playlist_share_connecting)
            is PlaylistSharingConnection.Ready -> resources.getQuantityString(R.plurals.playlist_share_hosting_count, count, count)
        }
        return NotificationCompat.Builder(this, ChannelId)
            .setSmallIcon(R.drawable.ic_share)
            .setContentTitle(getString(R.string.playlist_share_notification))
            .setContentText(message)
            .setContentIntent(openApp)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    internal companion object {
        private const val ChannelId = "playlist_sharing"
        private const val NotificationId = 240

        fun canNotify(context: Context): Boolean {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(ChannelId, context.getString(R.string.playlist_share_notification), NotificationManager.IMPORTANCE_LOW),
            )
            return manager.areNotificationsEnabled() &&
                manager.getNotificationChannel(ChannelId)?.importance != NotificationManager.IMPORTANCE_NONE
        }
    }
}
