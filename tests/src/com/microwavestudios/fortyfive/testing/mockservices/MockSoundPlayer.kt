package com.microwavestudios.fortyfive.testing.mockservices

import com.microwavestudios.fortyfive.resources.ResourceHandle
import com.microwavestudios.fortyfive.screen.IScreen
import com.microwavestudios.fortyfive.audio.ISoundPlayer
import com.microwavestudios.fortyfive.audio.Theme
import com.microwavestudios.fortyfive.audio.ThemeDataEntry
import com.microwavestudios.fortyfive.audio.ThemeDataPoint
import com.microwavestudios.fortyfive.utils.Lifetime

class MockSoundPlayer : ISoundPlayer {

    override var masterVolume: Float = 1f
    override var musicVolume: Float = 1f
    override var soundEffectVolume: Float = 1f

    override fun init() {
    }

    override fun changeTheme(
        themeCreator: () -> Theme,
        transitionDuration: Int
    ) {
    }

    override fun situation(name: String, screen: IScreen) {
    }

    override fun playSoundOnce(
        soundHandle: ResourceHandle,
        screen: IScreen,
        keepCached: Lifetime
    ) {
    }

    override fun update(screen: IScreen, playAmbientSounds: Boolean) {
    }

    override fun streamAudioOnce(
        handle: ResourceHandle,
        screen: IScreen
    ) {
    }

    override fun <T : Any> createThemeEntry(dataPoint: ThemeDataPoint<T>): ThemeDataEntry<T> = object : ThemeDataEntry<T> {
        override fun set(value: T) {
        }

        override fun reset() {
        }
    }

    override fun end() {
    }

}
