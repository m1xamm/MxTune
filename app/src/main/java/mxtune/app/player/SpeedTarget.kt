package mxtune.app.player

interface SpeedTarget {
    val speed: Float
    val changeTone: Boolean

    fun changeSpeed(value: Float)

    fun updateChangeTone(enabled: Boolean)
}
