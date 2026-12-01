package com.microwavestudios.fortyfive.audio

import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound
import com.badlogic.gdx.utils.TimeUtils
import com.microwavestudios.fortyfive.FortyFive
import com.microwavestudios.fortyfive.config.ConfigFileManager
import com.microwavestudios.fortyfive.resources.ResourceBorrower
import com.microwavestudios.fortyfive.resources.ResourceHandle
import com.microwavestudios.fortyfive.screen.IScreen
import com.microwavestudios.fortyfive.utils.*
import onj.value.OnjArray
import onj.value.OnjObject
import onj.value.OnjValue
import kotlin.collections.component1
import kotlin.collections.component2
import kotlin.collections.set
import kotlin.ranges.random

/**
 * handles music, volume control and playing sound
 *
 * the [changeTheme] function can be used to change the background music
 *
 * Sound effects are usually handled by calling the [situation] function. The name parameter is usually
 * something descriptive, e.g. 'revolver_rotation'. The SoundPlayer then looks the situation up in
 * the `assets/config/sounds.onj` file and plays the associated sound.
 * Sounds can also be played manually using [playSoundOnce] or [streamAudioOnce].
 *
 * Also handles ambient sounds.
 */
interface ISoundPlayer {

    var masterVolume: Float
    var musicVolume: Float
    var soundEffectVolume: Float

    fun init()
    fun changeTheme(themeCreator: () -> Theme, transitionDuration: Int = 3_000)
    fun situation(name: String, screen: IScreen)
    fun playSoundOnce(soundHandle: ResourceHandle, screen: IScreen, keepCached: Lifetime = screen.lifetime)
    fun update(screen: IScreen, playAmbientSounds: Boolean)
    fun streamAudioOnce(handle: ResourceHandle, screen: IScreen)
    fun <T : Any> createThemeEntry(dataPoint: ThemeDataPoint<T>): ThemeDataEntry<T>
    fun end()
}
