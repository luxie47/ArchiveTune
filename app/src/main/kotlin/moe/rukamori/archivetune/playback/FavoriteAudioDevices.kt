/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.playback

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import moe.rukamori.archivetune.models.PlayerOutputDevice

@Immutable
@Serializable
data class FavoriteAudioDevice(
    val id: String,
    val name: String,
    val address: String? = null,
    val isBluetooth: Boolean = true,
)

@Immutable
data class AvailableAudioDevice(
    val id: String,
    val name: String,
    val address: String? = null,
    val type: PlayerOutputDevice,
    val isConnected: Boolean,
) {
    fun toFavorite(): FavoriteAudioDevice =
        FavoriteAudioDevice(
            id = id,
            name = name,
            address = address,
            isBluetooth = type == PlayerOutputDevice.Bluetooth,
        )
}

object FavoriteAudioDevices {
    private const val PREFS_NAME = "audio_output_favorites_prefs"
    private const val KEY_FAVORITES_JSON = "favoritesJson"

    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    private val lock = Any()

    @Volatile
    private var favoritesFlow: MutableStateFlow<List<FavoriteAudioDevice>>? = null

    fun observe(context: Context): StateFlow<List<FavoriteAudioDevice>> {
        favoritesFlow?.let { return it.asStateFlow() }
        return synchronized(lock) {
            favoritesFlow?.asStateFlow()
                ?: MutableStateFlow(readLocked(prefs(context))).also { favoritesFlow = it }.asStateFlow()
        }
    }

    fun getFavorites(context: Context): List<FavoriteAudioDevice> = observe(context).value

    fun toggleFavorite(
        context: Context,
        device: FavoriteAudioDevice,
    ): Boolean {
        val ctx = context.applicationContext ?: context
        synchronized(lock) {
            val prefs = prefs(ctx)
            val current = readLocked(prefs)
            val exists = current.any { matches(it, device.id, device.name, device.address) }
            val updated =
                if (exists) {
                    current.filterNot { matches(it, device.id, device.name, device.address) }
                } else {
                    listOf(device) + current
                }
            persistLocked(prefs, updated)
            return !exists
        }
    }

    fun removeFavorite(
        context: Context,
        deviceId: String,
    ) {
        val ctx = context.applicationContext ?: context
        synchronized(lock) {
            val prefs = prefs(ctx)
            val current = readLocked(prefs)
            val updated = current.filterNot { it.id == deviceId }
            if (updated.size != current.size) {
                persistLocked(prefs, updated)
            }
        }
    }

    fun isFavorite(
        favorites: List<FavoriteAudioDevice>,
        device: AvailableAudioDevice,
    ): Boolean = favorites.any { matches(it, device.id, device.name, device.address) }

    fun findMatchingFavorite(
        favorites: List<FavoriteAudioDevice>,
        deviceInfo: AudioDeviceInfo,
    ): FavoriteAudioDevice? {
        if (favorites.isEmpty()) return null
        val type = PlayerOutputDevice.from(deviceInfo)
        val rawName = deviceInfo.productName?.toString()?.trim().orEmpty()
        if (rawName.isBlank() && type == PlayerOutputDevice.BuiltinSpeaker) return null
        val address =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching { deviceInfo.address }.getOrNull()?.takeIf { it.isNotBlank() }
            } else {
                null
            }
        val id = deviceIdFor(name = rawName.ifBlank { type.defaultName }, address = address, type = type)
        return favorites.firstOrNull { matches(it, id, rawName, address) }
    }

    fun hasBluetoothConnectPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun listAvailableDevices(
        context: Context,
        audioManager: AudioManager?,
    ): List<AvailableAudioDevice> {
        val results = LinkedHashMap<String, AvailableAudioDevice>()
        val connectedNames = HashSet<String>()
        val connectedAddresses = HashSet<String>()

        audioManager
            ?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            ?.filter { it.isSink }
            ?.forEach { info ->
                val type = PlayerOutputDevice.from(info)
                if (type == PlayerOutputDevice.BuiltinSpeaker || type == PlayerOutputDevice.Unknown) return@forEach
                val name =
                    info.productName?.toString()?.trim()?.takeIf { it.isNotBlank() }
                        ?: type.defaultName
                val address =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        runCatching { info.address }.getOrNull()?.takeIf { it.isNotBlank() && it != "02:00:00:00:00:00" }
                    } else {
                        null
                    }
                val id = deviceIdFor(name = name, address = address, type = type)
                connectedNames.add(name.lowercase())
                address?.lowercase()?.let(connectedAddresses::add)
                results[id] =
                    AvailableAudioDevice(
                        id = id,
                        name = name,
                        address = address,
                        type = type,
                        isConnected = true,
                    )
            }

        if (hasBluetoothConnectPermission(context)) {
            val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val bonded = runCatching { bluetoothManager?.adapter?.bondedDevices }.getOrNull().orEmpty()
            bonded.forEach { device ->
                val name = runCatching { device.name }.getOrNull()?.trim().orEmpty()
                val address = runCatching { device.address }.getOrNull()?.trim()?.takeIf { it.isNotBlank() }
                if (name.isBlank() && address.isNullOrBlank()) return@forEach
                val displayName = name.ifBlank { address.orEmpty() }
                val id = deviceIdFor(name = displayName, address = address, type = PlayerOutputDevice.Bluetooth)
                val alreadyConnected =
                    (address != null && address.lowercase() in connectedAddresses) ||
                        displayName.lowercase() in connectedNames
                if (!alreadyConnected && !results.containsKey(id)) {
                    results[id] =
                        AvailableAudioDevice(
                            id = id,
                            name = displayName,
                            address = address,
                            type = PlayerOutputDevice.Bluetooth,
                            isConnected = false,
                        )
                }
            }
        }

        return results.values.sortedWith(
            compareByDescending<AvailableAudioDevice> { it.isConnected }
                .thenBy { it.name.lowercase() },
        )
    }

    private fun deviceIdFor(
        name: String,
        address: String?,
        type: PlayerOutputDevice,
    ): String {
        val cleanAddress = address?.trim()?.lowercase()?.takeIf { it.isNotEmpty() && it != "02:00:00:00:00:00" }
        return if (cleanAddress != null) {
            "addr:$cleanAddress"
        } else {
            "${type.name.lowercase()}:${name.trim().lowercase()}"
        }
    }

    private fun matches(
        favorite: FavoriteAudioDevice,
        id: String,
        name: String,
        address: String?,
    ): Boolean {
        if (favorite.id == id) return true
        val favAddr = favorite.address?.trim()?.lowercase()
        val targetAddr = address?.trim()?.lowercase()
        if (!favAddr.isNullOrEmpty() && !targetAddr.isNullOrEmpty() && favAddr == targetAddr) return true
        return name.isNotBlank() && favorite.name.trim().equals(name.trim(), ignoreCase = true)
    }

    private fun readLocked(prefs: SharedPreferences): List<FavoriteAudioDevice> {
        val raw = prefs.getString(KEY_FAVORITES_JSON, null)
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<FavoriteAudioDevice>>(raw) }
            .getOrNull()
            .orEmpty()
            .filter { it.id.isNotBlank() && it.name.isNotBlank() }
            .distinctBy { it.id }
    }

    private fun persistLocked(
        prefs: SharedPreferences,
        favorites: List<FavoriteAudioDevice>,
    ) {
        prefs
            .edit()
            .putString(KEY_FAVORITES_JSON, json.encodeToString(favorites))
            .apply()
        favoritesFlow?.value = favorites
    }

    private fun prefs(context: Context): SharedPreferences =
        (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
