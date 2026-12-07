package com.aditv.remote.data.remote

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aditv.remote.data.model.AppShortcut
import com.aditv.remote.data.model.MacroStep
import com.aditv.remote.data.model.RemoteDirection
import com.aditv.remote.data.model.RemoteKeyCode
import com.aditv.remote.data.model.RemoteMacro
import com.aditv.remote.data.model.TvDevice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.remoteDataStore: DataStore<Preferences> by preferencesDataStore(name = "adi_tv_remote_prefs")

interface PairedDevicePersistence {
    val savedDevices: Flow<List<TvDevice>>
    val lastActiveDeviceId: Flow<String?>
    val appShortcuts: Flow<List<AppShortcut>>
    val macros: Flow<List<RemoteMacro>>
    val autoReconnectEnabled: Flow<Boolean>

    suspend fun savePairedDevice(device: TvDevice)
    suspend fun removeDevice(deviceId: String)

    suspend fun getPinnedFingerprint(deviceId: String, host: String): String?
    suspend fun savePinnedFingerprint(deviceId: String, host: String, fingerprint: String)
    suspend fun clearPinnedFingerprint(deviceId: String, host: String)

    suspend fun addAppShortcut(shortcut: AppShortcut)
    suspend fun removeAppShortcut(shortcutId: String)

    suspend fun saveMacro(macro: RemoteMacro)
    suspend fun removeMacro(macroId: String)

    suspend fun setAutoReconnectEnabled(enabled: Boolean)
}

/**
 * Persists paired Android TV devices, per-host SHA-256 certificate pins, and Quick App
 * shortcuts in DataStore Preferences.
 */
class SavedDevicesStore(private val context: Context) : PairedDevicePersistence {

    override val savedDevices: Flow<List<TvDevice>> = context.remoteDataStore.data.map { prefs ->
        decodeDevices(prefs[KEY_SAVED_DEVICES])
    }

    override val lastActiveDeviceId: Flow<String?> = context.remoteDataStore.data.map { prefs ->
        prefs[KEY_LAST_DEVICE_ID]
    }

    override val appShortcuts: Flow<List<AppShortcut>> = context.remoteDataStore.data.map { prefs ->
        val raw = prefs[KEY_APP_SHORTCUTS]
        if (raw == null) AppShortcut.DEFAULT_SHORTCUTS else decodeShortcuts(raw)
    }

    override val macros: Flow<List<RemoteMacro>> = context.remoteDataStore.data.map { prefs ->
        val raw = prefs[KEY_MACROS]
        if (raw == null) RemoteMacro.DEFAULT_PRESETS else decodeMacros(raw)
    }

    override val autoReconnectEnabled: Flow<Boolean> = context.remoteDataStore.data.map { prefs ->
        prefs[KEY_AUTO_RECONNECT] ?: true
    }

    override suspend fun savePairedDevice(device: TvDevice) {
        val paired = device.copy(isPaired = true)
        context.remoteDataStore.edit { prefs ->
            val current = decodeDevices(prefs[KEY_SAVED_DEVICES]).toMutableList()
            current.removeAll { it.host == paired.host && it.port == paired.port }
            current.add(0, paired)
            prefs[KEY_SAVED_DEVICES] = encodeDevices(current)
            prefs[KEY_LAST_DEVICE_ID] = paired.id
        }
    }

    override suspend fun removeDevice(deviceId: String) {
        context.remoteDataStore.edit { prefs ->
            val current = decodeDevices(prefs[KEY_SAVED_DEVICES])
            val removed = current.firstOrNull { it.id == deviceId }
            val remaining = current.filterNot { it.id == deviceId }
            prefs[KEY_SAVED_DEVICES] = encodeDevices(remaining)
            if (prefs[KEY_LAST_DEVICE_ID] == deviceId) {
                prefs.remove(KEY_LAST_DEVICE_ID)
            }
            val pins = decodePins(prefs[KEY_PINNED_FINGERPRINTS]).toMutableMap()
            pins.remove(deviceId)
            removed?.let { pins.remove(it.host) }
            prefs[KEY_PINNED_FINGERPRINTS] = encodePins(pins)
        }
    }

    override suspend fun getPinnedFingerprint(deviceId: String, host: String): String? {
        val prefs = context.remoteDataStore.data.first()
        val pins = decodePins(prefs[KEY_PINNED_FINGERPRINTS])
        return pins[deviceId] ?: pins[host]
    }

    override suspend fun savePinnedFingerprint(deviceId: String, host: String, fingerprint: String) {
        context.remoteDataStore.edit { prefs ->
            val pins = decodePins(prefs[KEY_PINNED_FINGERPRINTS]).toMutableMap()
            pins[deviceId] = fingerprint
            pins[host] = fingerprint
            prefs[KEY_PINNED_FINGERPRINTS] = encodePins(pins)
        }
    }

    override suspend fun clearPinnedFingerprint(deviceId: String, host: String) {
        context.remoteDataStore.edit { prefs ->
            val pins = decodePins(prefs[KEY_PINNED_FINGERPRINTS]).toMutableMap()
            pins.remove(deviceId)
            pins.remove(host)
            prefs[KEY_PINNED_FINGERPRINTS] = encodePins(pins)
        }
    }

    override suspend fun addAppShortcut(shortcut: AppShortcut) {
        context.remoteDataStore.edit { prefs ->
            val base = prefs[KEY_APP_SHORTCUTS]?.let(::decodeShortcuts) ?: AppShortcut.DEFAULT_SHORTCUTS
            val updated = base.filterNot { it.id == shortcut.id } + shortcut
            prefs[KEY_APP_SHORTCUTS] = encodeShortcuts(updated)
        }
    }

    override suspend fun removeAppShortcut(shortcutId: String) {
        context.remoteDataStore.edit { prefs ->
            val base = prefs[KEY_APP_SHORTCUTS]?.let(::decodeShortcuts) ?: AppShortcut.DEFAULT_SHORTCUTS
            val updated = base.filterNot { it.id == shortcutId }
            prefs[KEY_APP_SHORTCUTS] = encodeShortcuts(updated)
        }
    }

    override suspend fun saveMacro(macro: RemoteMacro) {
        context.remoteDataStore.edit { prefs ->
            val base = prefs[KEY_MACROS]?.let(::decodeMacros) ?: RemoteMacro.DEFAULT_PRESETS
            val existingIdx = base.indexOfFirst { it.id == macro.id }
            val updated = if (existingIdx >= 0) {
                base.toMutableList().apply { set(existingIdx, macro) }
            } else {
                base + macro
            }
            prefs[KEY_MACROS] = encodeMacros(updated)
        }
    }

    override suspend fun removeMacro(macroId: String) {
        context.remoteDataStore.edit { prefs ->
            val base = prefs[KEY_MACROS]?.let(::decodeMacros) ?: RemoteMacro.DEFAULT_PRESETS
            val updated = base.filterNot { it.id == macroId }
            prefs[KEY_MACROS] = encodeMacros(updated)
        }
    }

    override suspend fun setAutoReconnectEnabled(enabled: Boolean) {
        context.remoteDataStore.edit { prefs ->
            prefs[KEY_AUTO_RECONNECT] = enabled
        }
    }

    private fun encodeDevices(devices: List<TvDevice>): String {
        val array = JSONArray()
        devices.forEach { d ->
            array.put(
                JSONObject().apply {
                    put("id", d.id)
                    put("name", d.name)
                    put("host", d.host)
                    put("port", d.port)
                    put("pairingPort", d.pairingPort)
                    put("isPaired", d.isPaired)
                    put("isSimulated", d.isSimulated)
                },
            )
        }
        return array.toString()
    }

    private fun decodeDevices(raw: String?): List<TvDevice> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        TvDevice(
                            id = obj.getString("id"),
                            name = obj.getString("name"),
                            host = obj.getString("host"),
                            port = obj.optInt("port", TvDevice.DEFAULT_REMOTE_PORT),
                            pairingPort = obj.optInt("pairingPort", TvDevice.DEFAULT_PAIRING_PORT),
                            isPaired = obj.optBoolean("isPaired", true),
                            isSimulated = obj.optBoolean("isSimulated", false),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodePins(pins: Map<String, String>): String {
        val obj = JSONObject()
        pins.forEach { (key, value) -> obj.put(key, value) }
        return obj.toString()
    }

    private fun decodePins(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    put(k, obj.getString(k))
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun encodeShortcuts(shortcuts: List<AppShortcut>): String {
        val array = JSONArray()
        shortcuts.forEach { s ->
            array.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("label", s.label)
                    put("target", s.target)
                    put("isDefault", s.isDefault)
                },
            )
        }
        return array.toString()
    }

    private fun decodeShortcuts(raw: String): List<AppShortcut> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        AppShortcut(
                            id = obj.getString("id"),
                            label = obj.getString("label"),
                            target = obj.getString("target"),
                            isDefault = obj.optBoolean("isDefault", false),
                        ),
                    )
                }
            }
        }.getOrDefault(AppShortcut.DEFAULT_SHORTCUTS)
    }

    private fun encodeMacros(macros: List<RemoteMacro>): String {
        val array = JSONArray()
        macros.forEach { macro ->
            val stepsArr = JSONArray()
            macro.steps.forEach { step ->
                val stepObj = JSONObject()
                when (step) {
                    is MacroStep.KeyStep -> {
                        stepObj.put("type", "key")
                        stepObj.put("keyCode", step.keyCode.name)
                        stepObj.put("direction", step.direction.name)
                        stepObj.put("repeatCount", step.repeatCount)
                    }
                    is MacroStep.AppLinkStep -> {
                        stepObj.put("type", "app")
                        stepObj.put("target", step.target)
                        stepObj.put("label", step.label)
                    }
                    is MacroStep.DelayStep -> {
                        stepObj.put("type", "delay")
                        stepObj.put("durationMs", step.durationMs)
                    }
                }
                stepsArr.put(stepObj)
            }
            array.put(
                JSONObject().apply {
                    put("id", macro.id)
                    put("name", macro.name)
                    put("isWakeCapable", macro.isWakeCapable)
                    put("isPreset", macro.isPreset)
                    put("steps", stepsArr)
                },
            )
        }
        return array.toString()
    }

    private fun decodeMacros(raw: String): List<RemoteMacro> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val stepsArr = obj.optJSONArray("steps") ?: JSONArray()
                    val steps = buildList(stepsArr.length()) {
                        for (j in 0 until stepsArr.length()) {
                            val s = stepsArr.getJSONObject(j)
                            when (s.optString("type")) {
                                "key" -> {
                                    val key = runCatching {
                                        RemoteKeyCode.valueOf(s.getString("keyCode"))
                                    }.getOrNull() ?: continue
                                    val dir = runCatching {
                                        RemoteDirection.valueOf(s.optString("direction", RemoteDirection.SHORT.name))
                                    }.getOrDefault(RemoteDirection.SHORT)
                                    val repeat = s.optInt("repeatCount", 1).coerceIn(1, 20)
                                    add(MacroStep.KeyStep(keyCode = key, direction = dir, repeatCount = repeat))
                                }
                                "app" -> {
                                    val target = s.optString("target")
                                    if (target.isNotBlank()) {
                                        add(MacroStep.AppLinkStep(target = target, label = s.optString("label")))
                                    }
                                }
                                "delay" -> {
                                    val ms = s.optLong("durationMs", 250L).coerceIn(50L, 10_000L)
                                    add(MacroStep.DelayStep(ms))
                                }
                            }
                        }
                    }
                    if (steps.isNotEmpty()) {
                        add(
                            RemoteMacro(
                                id = obj.getString("id"),
                                name = obj.getString("name"),
                                steps = steps,
                                isWakeCapable = obj.optBoolean("isWakeCapable", false),
                                isPreset = obj.optBoolean("isPreset", false),
                            ),
                        )
                    }
                }
            }
        }.getOrDefault(RemoteMacro.DEFAULT_PRESETS)
    }

    private companion object {
        val KEY_SAVED_DEVICES = stringPreferencesKey("saved_devices_json")
        val KEY_LAST_DEVICE_ID = stringPreferencesKey("last_device_id")
        val KEY_PINNED_FINGERPRINTS = stringPreferencesKey("pinned_cert_fingerprints_json")
        val KEY_APP_SHORTCUTS = stringPreferencesKey("app_shortcuts_json")
        val KEY_MACROS = stringPreferencesKey("remote_macros_json")
        val KEY_AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect_enabled")
    }
}
