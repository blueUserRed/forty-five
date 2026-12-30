package com.microwavestudios.fortyfive.audio

import com.badlogic.gdx.utils.Disposable
import com.microwavestudios.fortyfive.FortyFive
import com.microwavestudios.fortyfive.resources.ResourceBorrower
import com.microwavestudios.fortyfive.utils.between
import java.io.File
import kotlin.reflect.KClass
import kotlin.reflect.cast

object Themes {

    val TITLE: () -> Theme = { SimpleTheme("Title", "main_theme") }
    val MAP: () -> Theme = { MapTheme() }
    val BATTLE_QUICK_DRAW: () -> Theme = { BattleTheme(false) }
    val BATTLE_SALOON_FIGHT: () -> Theme = { BattleTheme(true) }

}

interface Theme : Disposable {

    val name: String

    fun init(audioInterface: AudioInterface)
    fun start()
    fun update(data: ThemeData)
    fun end()
    fun setVolume(volume: Float)

}

abstract class BaseTheme : Theme {

    override fun equals(other: Any?): Boolean = other is Theme && name == other.name

    override fun hashCode(): Int = name.hashCode()
}

class SilentTheme : BaseTheme() {

    override val name: String = "silent"

    override fun init(audioInterface: AudioInterface) {
    }

    override fun start() {
    }

    override fun update(data: ThemeData) {
    }

    override fun setVolume(volume: Float) {
    }

    override fun end() {
    }

    override fun dispose() {
    }
}

class SimpleTheme(
    override val name: String,
    private val musicHandle: String
) : BaseTheme(), ResourceBorrower {

    private val file =
        FortyFive.resourceManager.forceGet<File>(this, FortyFive.gameLifetime, musicHandle)

    private lateinit var streamable: LoopableStreamableAudio

    override fun init(audioInterface: AudioInterface) {
        streamable = audioInterface.createStreamableAudio(file)
    }

    override fun start() {
        streamable.looping = true
        streamable.play()
    }

    override fun update(data: ThemeData) {
        streamable.update()
    }

    override fun setVolume(volume: Float) {
        streamable.setVolume(volume)
    }

    override fun end() {
        streamable.stop()
    }

    override fun dispose() {
        streamable.dispose()
    }

}

class MapTheme : BaseTheme(), ResourceBorrower {

    override val name: String = "Map"

    private val bassFile =
        FortyFive.resourceManager.forceGet<File>(this, FortyFive.gameLifetime, "map_theme_bass")
    private val guitarFile =
        FortyFive.resourceManager.forceGet<File>(this, FortyFive.gameLifetime, "map_theme_guitar")
    private val harmonicaFile =
        FortyFive.resourceManager.forceGet<File>(this, FortyFive.gameLifetime, "map_theme_harmonica")

    private lateinit var streamable: LoopableStreamableAudio

    override fun init(audioInterface: AudioInterface) {
        streamable = audioInterface.createSynchronizedAudioStream(
            listOf(guitarFile, bassFile, harmonicaFile)
        )
    }

    override fun start() {
        streamable.looping = true
        streamable.play()
    }

    override fun update(data: ThemeData) {
        streamable.update()
    }

    override fun setVolume(volume: Float) {
        streamable.setVolume(volume)
    }

    override fun end() {
        streamable.stop()
    }

    override fun dispose() {
        streamable.dispose()
    }

}

class BattleTheme(saloonFight: Boolean) : BaseTheme(), ResourceBorrower {

    override val name: String = "Battle"

    private val mainHandle = if (saloonFight) "saloon_fight_theme_main" else "quick_draw_theme_main"
    private val lowHpHandle = if (saloonFight) "saloon_fight_theme_low_hp" else "quick_draw_theme_low_hp"
    private val pauseHandle = if (saloonFight) "saloon_fight_theme_pause" else "quick_draw_theme_pause"

    private val mainFile =
        FortyFive.resourceManager.forceGet<File>(this, FortyFive.gameLifetime, mainHandle)
    private val pauseFile =
        FortyFive.resourceManager.forceGet<File>(this, FortyFive.gameLifetime, pauseHandle)
    private val lowHpFile =
        FortyFive.resourceManager.forceGet<File>(this, FortyFive.gameLifetime, lowHpHandle)

    private lateinit var streamable: SynchronizedStreamableAudio

    private val mainIndex = 0
    private val pauseIndex = 1
    private val lowHpIndex = 2

    private var paused: Boolean = false

    override fun init(audioInterface: AudioInterface) {
        streamable = audioInterface.createSynchronizedAudioStream(
            listOf(mainFile, pauseFile, lowHpFile)
        )
        streamable.setVolumeFor(pauseIndex, 0f)
        streamable.setVolumeFor(lowHpIndex, 0f)
    }

    override fun start() {
        streamable.looping = true
        streamable.play()
    }

    override fun update(data: ThemeData) {
        streamable.update()
        val newPaused = data.getData(ThemeDataPoints.PAUSED) ?: false
        when {
            paused == newPaused -> {}
            newPaused -> {
                paused = true
                streamable.setVolumeFor(mainIndex, 0f)
                streamable.setVolumeFor(pauseIndex, 1f)
            }
            !newPaused -> {
                paused = false
                streamable.setVolumeFor(mainIndex, 1f)
                streamable.setVolumeFor(pauseIndex, 0f)
            }
        }
        val healthRatio = data.getData(ThemeDataPoints.HEALTH_RATIO) ?: 1f
        if (healthRatio <= lowHealthFadeBegin) {
            val adjRatio = healthRatio - lowHealthFadeStop
            var volume = adjRatio / (lowHealthFadeBegin - lowHealthFadeStop)
            volume = 1f - volume
            volume = volume.between(0f, 1f)
            streamable.setVolumeFor(lowHpIndex, volume * 1.3f)
        }
    }

    override fun setVolume(volume: Float) {
        streamable.setVolume(volume)
    }

    override fun end() {
        streamable.stop()
    }

    override fun dispose() {
        streamable.dispose()
    }

    companion object {
        private const val lowHealthFadeBegin: Float = 0.4f
        private const val lowHealthFadeStop: Float = 0.2f
    }
}


data class ThemeDataPoint<T : Any>(
    val name: String,
    val dataClass: KClass<T>,
    val initialValue: T
) {

    override fun equals(other: Any?): Boolean = this === other

    override fun hashCode(): Int = name.hashCode() * dataClass.hashCode()

    override fun toString(): String = name
}

interface ThemeDataEntry<T : Any> {
    fun set(value: T)
    fun reset()

    companion object {

        fun <T : Any> create(
            dataPoint: ThemeDataPoint<T>,
            audioThread: AudioThread
        ) = object : ThemeDataEntry<T> {

            override fun set(value: T) {
                audioThread.sendMessage(AudioThreadMessage.ThemeDataPointChanged(dataPoint, value))
            }

            override fun reset() {
                set(dataPoint.initialValue)
            }
        }
    }
}

class ThemeData {

    private val data: MutableMap<ThemeDataPoint<*>, Any> = mutableMapOf()

    fun setData(dataPoint: ThemeDataPoint<*>, value: Any) {
        data.putIfAbsent(dataPoint, dataPoint.initialValue)
        require(dataPoint.dataClass.isInstance(value)) {
            "Cant set value '$value' for dataPoint '$dataPoint', expected class: ${dataPoint.dataClass.simpleName}" +
                    " is: ${value::class.simpleName}"
        }
        data[dataPoint] = value
    }

    inline fun <reified T : Any> getData(dataPoint: ThemeDataPoint<T>): T? = getData(dataPoint, T::class)

    fun <T : Any> getData(dataPoint: ThemeDataPoint<T>, genericClass: KClass<T>): T? {
        val value = data[dataPoint] ?: return null
        require(dataPoint.dataClass.isInstance(value)) {
            "Cant get dataPoint '$dataPoint' with type ${genericClass.simpleName}, " +
                    "required: ${dataPoint.dataClass.simpleName}"
        }
        return dataPoint.dataClass.cast(value)
    }
}


object ThemeDataPoints {

    val PAUSED = ThemeDataPoint("paused", Boolean::class, false)
    val HEALTH_RATIO = ThemeDataPoint("health_ratio", Float::class, 1f)

}
