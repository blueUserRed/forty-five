package com.microwavestudios.fortyfive.profile

import com.badlogic.gdx.Gdx
import com.microwavestudios.fortyfive.FortyFive
import com.microwavestudios.fortyfive.plugin.Plugin
import com.microwavestudios.fortyfive.profile.GlobalSave.PluginSaveData
import onj.builder.buildOnjObject
import onj.parser.OnjParser
import onj.parser.OnjParserException
import onj.parser.OnjSchemaParser
import onj.schema.OnjSchema
import onj.value.OnjArray
import onj.value.OnjObject
import java.io.File
import java.io.IOException
import kotlin.reflect.KMutableProperty
import kotlin.reflect.KProperty


interface IGlobalSave {

    var soundEffectVolume: Float
    var musicVolume: Float
    var masterVolume: Float
    var enableScreenShake: Boolean
    var reduceEffects: Boolean
    var disableRtModifiers: Boolean
    var skipIntroScreen: Boolean
    var lastUsedProfile: String?
    var useBorderlessWindowFullscreen: Boolean
    var fullscreen: Boolean

    // not stored in the savefile but still important to persist between screens
    var currentControllerUid: String?

    var enableControllerVibration: Boolean



    fun readFromDisk()
    fun write()
    fun verifyPluginSaveData(plugin: Plugin)
    fun getPluginSaveData(name: String): PluginSaveData
    fun setPluginActivation(name: String, active: Boolean)
    fun setPluginAgreement(name: String, agreed: Boolean)
    fun setToCorrectWindowMode()
}


class GlobalSave : IGlobalSave {

    private var dirty: Boolean = false

    private var data: GlobalSaveData = GlobalSaveData(
        soundEffectVolume = 1f,
        musicVolume = 1f,
        masterVolume = 0.5f,
        enableScreenShake = true,
        reduceEffects = false,
        disableRtModifiers = false,
        skipIntroScreen = false,
        lastUsedProfile = null,
        useBorderlessWindowFullscreen = false,
        fullscreen = true,
        enableControllerVibration = true,
        pluginConfig = mutableListOf()
    )

    override var soundEffectVolume: Float by DataDelegate(
        GlobalSaveData::soundEffectVolume,
        onSet = { FortyFive.soundPlayer.soundEffectVolume = it }
    )

    override var musicVolume: Float by DataDelegate(
        GlobalSaveData::musicVolume,
        onSet = { FortyFive.soundPlayer.musicVolume = it }
    )

    override var masterVolume: Float by DataDelegate(
        GlobalSaveData::masterVolume,
        onSet = { FortyFive.soundPlayer.masterVolume = it }
    )

    override var enableScreenShake: Boolean by DataDelegate(GlobalSaveData::enableScreenShake)
    override var reduceEffects: Boolean by DataDelegate(GlobalSaveData::reduceEffects)
    override var disableRtModifiers: Boolean by DataDelegate(GlobalSaveData::disableRtModifiers)
    override var skipIntroScreen: Boolean by DataDelegate(GlobalSaveData::skipIntroScreen)
    override var lastUsedProfile: String? by DataDelegate(GlobalSaveData::lastUsedProfile)

    override var useBorderlessWindowFullscreen: Boolean by DataDelegate(
        GlobalSaveData::useBorderlessWindowFullscreen,
        onSet = { setToCorrectWindowMode() }
    )
    override var fullscreen: Boolean by DataDelegate(
        GlobalSaveData::fullscreen,
        onSet = { setToCorrectWindowMode() }
    )

    // not stored in the savefile but still important to persist between screens
    override var currentControllerUid: String? = null

    override var enableControllerVibration: Boolean by DataDelegate(
        GlobalSaveData::enableControllerVibration
    )

    private fun dirty() {
        dirty = true
    }

    override fun readFromDisk() {
        var didMigration = false
        try {
            val file = File(savePath)
            var onj = OnjParser.parseFile(file)
            onj as OnjObject
            val readVersion = onj.getOr<Long?>("version", null)?.toInt()
            if (readVersion == null) {
                FortyFive.logger.warn(logTag, "global save misses version")
                return
            }
            if (readVersion != currentVersion) {
                FortyFive.logger.warn(logTag, "global save version mismatch: $readVersion != $currentVersion")
                val migration = GlobalSaveMigration.findMigration(readVersion, currentVersion)
                if (migration == null) {
                    FortyFive.logger.warn(logTag, "no migration found")
                    return
                }
                FortyFive.logger.warn(logTag, "Found possible migration")
                didMigration = true
                onj = migration.migrate(onj)
            }
            val result = globalSaveSchema.check(onj)
            if (result != null) {
                FortyFive.logger.warn(logTag, "global save doesn't match schema:\n$result")
                throw IOException()
            }
            data = GlobalSaveData.fromOnj(onj)
            FortyFive.soundPlayer.soundEffectVolume = soundEffectVolume
            FortyFive.soundPlayer.musicVolume = musicVolume
            FortyFive.soundPlayer.masterVolume = masterVolume
        } catch (e: Exception) {
            FortyFive.logger.warn(logTag, "Read of global save file failed")
            FortyFive.logger.stackTrace(e)
        }
        dirty = didMigration
    }

    override fun write() {
        if (!dirty) return
        val onj = data.asOnj()
        try {
            val saveFile = File(savePath)
            if (!saveFile.exists()) saveFile.createNewFile()
            saveFile.writeText(onj.toString())
        } catch (e: IOException) {
            FortyFive.logger.warn(logTag, "Write of global save file failed")
            FortyFive.logger.stackTrace(e)
        }
        dirty = false
    }

    override fun verifyPluginSaveData(plugin: Plugin) {
        var pluginData = data.pluginConfig.find { it.name == plugin.name }
        if (pluginData != null && pluginData.jarFileHash != plugin.jarFileHash) {
            data.pluginConfig.remove(pluginData)
            pluginData = null
        }
        if (pluginData == null) {
            val enable = plugin.trustedPluginData?.enableByDefault ?: false
            val newPluginData = PluginSaveData(
                plugin.name, !enable, plugin.isTrusted,
                plugin.jarFileHash, plugin.configFileHash
            )
            data.pluginConfig.add(newPluginData)
            dirty()
        }
    }

    override fun getPluginSaveData(name: String): PluginSaveData {
        val data = data.pluginConfig.find { it.name == name }
        requireNotNull(data) { "unknown plugin: '$name'" }
        return data
    }

    override fun setPluginActivation(name: String, active: Boolean) {
        val pluginData = getPluginSaveData(name)
        val newPluginData = pluginData.copy(isDisabled = !active)
        data.pluginConfig.remove(pluginData)
        data.pluginConfig.add(newPluginData)
        dirty()
    }

    override fun setPluginAgreement(name: String, agreed: Boolean) {
        val pluginData = getPluginSaveData(name)
        val newPluginData = pluginData.copy(agreedToRisk = agreed)
        data.pluginConfig.remove(pluginData)
        data.pluginConfig.add(newPluginData)
        dirty()
    }

    override fun setToCorrectWindowMode() {
        if (!fullscreen) {
            Gdx.graphics.setUndecorated(false)
            Gdx.graphics.setWindowedMode(1600, 900)
            return
        }
        if (useBorderlessWindowFullscreen) {
            Gdx.graphics.setUndecorated(true)
            val display = Gdx.graphics.displayMode
            Gdx.graphics.setWindowedMode(display.width, display.height)
        } else {
            Gdx.graphics.setUndecorated(false)
            Gdx.graphics.setFullscreenMode(Gdx.graphics.displayMode)
        }
    }

    data class GlobalSaveData(
        var soundEffectVolume: Float,
        var musicVolume: Float,
        var masterVolume: Float,
        var enableScreenShake: Boolean,
        var reduceEffects: Boolean,
        var disableRtModifiers: Boolean,
        var skipIntroScreen: Boolean,
        var lastUsedProfile: String?,
        var useBorderlessWindowFullscreen: Boolean,
        var fullscreen: Boolean,
        var enableControllerVibration: Boolean,
        var pluginConfig: MutableList<PluginSaveData>
    ) {

        fun asOnj(): OnjObject = buildOnjObject {
            "version" with currentVersion
            "soundEffectVolume" with soundEffectVolume
            "musicVolume" with musicVolume
            "masterVolume" with masterVolume
            "enableScreenShake" with enableScreenShake
            "reduceEffects" with reduceEffects
            "disableRtModifiers" with disableRtModifiers
            "skipIntroScreen" with skipIntroScreen
            "lastUsedProfile" with lastUsedProfile
            "useBorderlessWindowFullscreen" with useBorderlessWindowFullscreen
            "fullscreen" with fullscreen
            "enableControllerVibration" with enableControllerVibration
            "pluginConfig" with pluginConfig.map { it.asOnj() }
        }

        companion object {

            fun fromOnj(onj: OnjObject): GlobalSaveData = GlobalSaveData(
                onj.get<Double>("soundEffectVolume").toFloat(),
                onj.get<Double>("musicVolume").toFloat(),
                onj.get<Double>("masterVolume").toFloat(),
                onj.get<Boolean>("enableScreenShake"),
                onj.get<Boolean>("reduceEffects"),
                onj.get<Boolean>("disableRtModifiers"),
                onj.get<Boolean>("skipIntroScreen"),
                onj.get<String?>("lastUsedProfile"),
                onj.get<Boolean>("useBorderlessWindowFullscreen"),
                onj.get<Boolean>("fullscreen"),
                onj.get<Boolean>("enableControllerVibration"),
                onj.get<OnjArray>("pluginConfig").value.map { PluginSaveData.fromOnj(it as OnjObject) }.toMutableList(),
            )
        }
    }

    data class PluginSaveData(
        val name: String,
        val isDisabled: Boolean,
        val agreedToRisk: Boolean,
        val jarFileHash: String?,
        val configFileHash: String?,
    ) {
        fun asOnj(): OnjObject = buildOnjObject {
            "name" with name
            "isDisabled" with isDisabled
            "agreedToRisk" with agreedToRisk
            "jarFileHash" with jarFileHash
            "configFileHash" with configFileHash
        }

        companion object {
            fun fromOnj(onj: OnjObject): PluginSaveData = PluginSaveData(
                onj.get<String>("name"),
                onj.get<Boolean>("isDisabled"),
                onj.get<Boolean>("agreedToRisk"),
                onj.get<String?>("jarFileHash"),
                onj.get<String?>("configFileHash"),
            )
        }
    }

    private inner class DataDelegate<T>(
        val property: KMutableProperty<T>,
        val onGet: ((T) -> Unit)? = null,
        val onSet: ((T) -> Unit)? = null
    ) {

        operator fun getValue(thisRef: Any?, p: KProperty<*>): T {
            return property.getter.call(data).also { onGet?.invoke(it) }
        }

        operator fun setValue(thisRef: Any?, p: KProperty<*>, value: T) {
            val old = getValue(thisRef, p)
            if (old === value) return
            property.setter.call(data, value)
            onSet?.invoke(value)
            dirty()
        }
    }

    companion object {
        const val currentVersion: Int = 1

        const val savePath: String = "profiles/global_save.onj"
        private const val logTag = "GlobalSave"

        private val globalSaveSchema: OnjSchema by lazy {
            OnjSchemaParser.parseFile(Gdx.files.internal("onjschemas/global_save.onjschema").file())
        }
    }
}
