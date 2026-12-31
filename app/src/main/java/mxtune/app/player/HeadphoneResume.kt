package mxtune.app.player

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler

internal class HeadphoneResume(
    context: Context,
    private val handler: Handler,
    private val resume: () -> Unit,
) : AudioDeviceCallback() {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val connected = mutableSetOf<Int>()
    private var pending: Int? = null
    private val checkConnection = Runnable {
        val id = pending
        pending = null
        if (enabled && id != null && audio?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.any {
                it.id == id && it.isHeadphone()
            } == true
        ) resume()
    }

    var enabled = false
        set(value) {
            if (field == value || audio == null) return
            field = value
            if (value) {
                audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { it.isHeadphone() }.mapTo(connected) { it.id }
                audio.registerAudioDeviceCallback(this, handler)
            } else {
                audio.unregisterAudioDeviceCallback(this)
                cancel()
                connected.clear()
            }
        }

    override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
        if (!enabled) return
        for (device in addedDevices) {
            if (!device.isHeadphone() || !connected.add(device.id)) continue
            cancel()
            pending = device.id
            handler.postDelayed(checkConnection, 400L)
        }
    }

    override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
        for (device in removedDevices) {
            connected.remove(device.id)
            if (pending == device.id) cancel()
        }
    }

    fun cancel() {
        handler.removeCallbacks(checkConnection)
        pending = null
    }

    private fun AudioDeviceInfo.isHeadphone() = isSink && when (type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_HEARING_AID -> true
        else -> false
    }
}
