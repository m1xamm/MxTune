package mxtune.app.player

import java.util.function.LongSupplier

object AudioLevels {
    internal val buffer = AudioLevelBuffer(System::nanoTime)

    var levels: FloatArray
        get() = buffer.levels
        set(value) {
            buffer.levels = value
        }
}

internal class AudioLevelBuffer(private val clock: LongSupplier) {
    private companion object {
        const val ActiveIntervalNs = 250_000_000L
    }

    @Volatile
    private var lastReadNs = clock.asLong - ActiveIntervalNs

    @Volatile
    var levels = FloatArray(VisualizerAudioProcessor.BandCount) { 0.12f }
        get() {
            lastReadNs = clock.asLong
            return field
        }

    val requested: Boolean
        get() {
            val read = lastReadNs
            return clock.asLong - read in 0L until ActiveIntervalNs
        }
}
