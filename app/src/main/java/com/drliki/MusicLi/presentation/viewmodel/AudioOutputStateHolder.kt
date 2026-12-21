package com.drliki.MusicLi.presentation.viewmodel

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.service.player.DualPlayerEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
private const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"

internal fun streamVolumeRatio(current: Int, max: Int): Float =
    if (max <= 0) 0f else (current.toFloat() / max.toFloat()).coerceIn(0f, 1f)

internal fun streamVolumeTargetIndex(percent: Float, max: Int): Int {
    if (max <= 0) return 0
    return (percent.coerceIn(0f, 1f) * max).roundToInt().coerceIn(0, max)
}

/** Kind of local audio output, used for icons and labels in the output picker. */
enum class AudioOutputKind { PhoneSpeaker, Wired, Usb, Bluetooth, HearingAid, Other }

data class AudioOutputDevice(
    val id: Int,
    val name: String,
    val kind: AudioOutputKind,
    /** Where playback is currently heard (explicit choice or the system's route). */
    val isActive: Boolean,
)

data class PairedBluetoothAudioDevice(
    val address: String,
    val name: String,
    val isAudioCandidate: Boolean = true,
)

/**
 * Lists the audio outputs currently connected to the phone and lets the user send playback
 * to one of them without leaving the app.
 *
 * Routing uses ExoPlayer's preferred audio device (applied to both crossfade players and to
 * rebuilt players by [DualPlayerEngine]), so it only affects this app, like the per-app output
 * picker in the system media controls. Picking the device Android would route to anyway clears
 * the preference, so the app keeps following the system (e.g. when headphones reconnect).
 * Connecting devices that are paired but not connected is left to the system output switcher
 * or Bluetooth settings, which the picker links to.
 */
@Singleton
class AudioOutputStateHolder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val engine: DualPlayerEngine,
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager

    private val _outputs = MutableStateFlow<List<AudioOutputDevice>>(emptyList())
    val outputs: StateFlow<List<AudioOutputDevice>> = _outputs.asStateFlow()

    private val _hasBluetoothPermission = MutableStateFlow(hasBluetoothConnectPermission())
    val hasBluetoothPermission: StateFlow<Boolean> = _hasBluetoothPermission.asStateFlow()

    private val _isBluetoothEnabled = MutableStateFlow(false)
    val isBluetoothEnabled: StateFlow<Boolean> = _isBluetoothEnabled.asStateFlow()

    private val _pairedBluetoothDevices = MutableStateFlow<List<PairedBluetoothAudioDevice>>(emptyList())
    val pairedBluetoothDevices: StateFlow<List<PairedBluetoothAudioDevice>> = _pairedBluetoothDevices.asStateFlow()

    private val _deviceVolume = MutableStateFlow(readSystemMediaVolumeRatio())
    val deviceVolume: StateFlow<Float> = _deviceVolume.asStateFlow()

    private var preferredDeviceId: Int? = null
    private var pickerActive = false
    private var callbackRegistered = false
    private var volumeReceiverRegistered = false

    private val volumeChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_VOLUME_CHANGED) return
            val streamType = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, -1)
            if (streamType == -1 || streamType == AudioManager.STREAM_MUSIC) {
                _deviceVolume.value = readSystemMediaVolumeRatio()
            }
        }
    }

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = refresh()

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            // A chosen output that goes away (headphones unplugged, BT off) hands playback
            // back to the system route instead of pointing at a dead device.
            if (removedDevices?.any { it.id == preferredDeviceId } == true) {
                clearPreferredDevice()
            }
            refresh()
        }
    }

    /** Starts tracking devices while the picker is open; cheap to call repeatedly. */
    fun start() {
        pickerActive = true
        updateDeviceCallback()
        updateVolumeReceiver()
        refresh()
    }

    fun stop() {
        pickerActive = false
        updateDeviceCallback()
        updateVolumeReceiver()
    }

    fun setDeviceVolume(percent: Float) {
        val clamped = percent.coerceIn(0f, 1f)
        runCatching {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val target = streamVolumeTargetIndex(clamped, max)
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
            _deviceVolume.value = clamped
        }
    }

    private fun readSystemMediaVolumeRatio(): Float = runCatching {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        streamVolumeRatio(current, max)
    }.getOrDefault(0.5f)

    private fun updateVolumeReceiver() {
        if (pickerActive && !volumeReceiverRegistered) {
            runCatching {
                ContextCompat.registerReceiver(
                    context,
                    volumeChangeReceiver,
                    IntentFilter(ACTION_VOLUME_CHANGED),
                    ContextCompat.RECEIVER_EXPORTED
                )
                volumeReceiverRegistered = true
            }
        } else if (!pickerActive && volumeReceiverRegistered) {
            runCatching { context.unregisterReceiver(volumeChangeReceiver) }
            volumeReceiverRegistered = false
        }
    }

    fun select(deviceId: Int) {
        val device = mediaOutputs().firstOrNull { it.id == deviceId } ?: return
        val systemRoute = systemMediaRoute()
        if (systemRoute != null && sameEndpoint(systemRoute, device)) {
            clearPreferredDevice()
        } else {
            preferredDeviceId = device.id
            engine.setPreferredAudioDevice(device)
            updateDeviceCallback()
        }
        refresh()
    }

    fun refresh() {
        val devices = mediaOutputs()
        val preferred = devices.firstOrNull { it.id == preferredDeviceId }
        if (preferredDeviceId != null && preferred == null) {
            clearPreferredDevice()
        }
        val active = preferred
            ?: systemMediaRoute()?.let { route -> devices.firstOrNull { sameEndpoint(it, route) } }
            ?: devices.maxByOrNull { it.routePriority() }
        val resolvedOutputs = devices
            .distinctBy { endpointKey(it) }
            .sortedWith(
                compareByDescending<AudioDeviceInfo> { it.routePriority() }
                    .thenBy { it.productName.toString() }
            )
            .map { device ->
                AudioOutputDevice(
                    id = device.id,
                    name = displayName(device),
                    kind = device.kind(),
                    isActive = active != null && sameEndpoint(device, active),
                )
            }
        _outputs.value = resolvedOutputs
        _deviceVolume.value = readSystemMediaVolumeRatio()
        refreshBluetoothBondedState(devices, resolvedOutputs)
    }

    @SuppressLint("MissingPermission")
    private fun refreshBluetoothBondedState(
        connectedSinkDevices: List<AudioDeviceInfo>,
        resolvedOutputs: List<AudioOutputDevice>,
    ) {
        val hasPermission = hasBluetoothConnectPermission()
        _hasBluetoothPermission.value = hasPermission
        if (!hasPermission) {
            _isBluetoothEnabled.value = false
            _pairedBluetoothDevices.value = emptyList()
            return
        }

        val adapter = runCatching { bluetoothManager?.adapter }.getOrNull()
        val enabled = runCatching { adapter?.isEnabled == true }.getOrDefault(false)
        _isBluetoothEnabled.value = enabled
        if (!enabled || adapter == null) {
            _pairedBluetoothDevices.value = emptyList()
            return
        }

        val connectedAddresses = buildSet {
            connectedSinkDevices
                .filter { it.kind() == AudioOutputKind.Bluetooth || it.kind() == AudioOutputKind.HearingAid }
                .mapNotNull { it.address?.trim()?.takeIf(String::isNotBlank) }
                .forEach { add(it.lowercase()) }
            runCatching { bluetoothManager?.getConnectedDevices(BluetoothProfile.A2DP).orEmpty() }
                .getOrDefault(emptyList())
                .mapNotNull { it.address?.trim()?.takeIf(String::isNotBlank) }
                .forEach { add(it.lowercase()) }
            runCatching { bluetoothManager?.getConnectedDevices(BluetoothProfile.HEADSET).orEmpty() }
                .getOrDefault(emptyList())
                .mapNotNull { it.address?.trim()?.takeIf(String::isNotBlank) }
                .forEach { add(it.lowercase()) }
        }
        val connectedNames = resolvedOutputs
            .filter { it.kind == AudioOutputKind.Bluetooth || it.kind == AudioOutputKind.HearingAid }
            .map { it.name.trim().lowercase() }
            .toSet()

        val bondedCandidates = runCatching { adapter.bondedDevices.orEmpty() }
            .getOrDefault(emptySet())
            .mapNotNull { device ->
                val name = runCatching { device.name?.trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
                    ?: return@mapNotNull null
                val address = runCatching { device.address?.trim() }.getOrNull().orEmpty()
                val cls = runCatching { device.bluetoothClass }.getOrNull()
                val isAudio = cls == null ||
                    cls.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO ||
                    cls.hasService(BluetoothClass.Service.RENDER)
                PairedBluetoothAudioDevice(
                    address = address,
                    name = name,
                    isAudioCandidate = isAudio,
                )
            }

        _pairedBluetoothDevices.value = filterDisconnectedBondedBluetoothDevices(
            bondedDevices = bondedCandidates,
            connectedAddresses = connectedAddresses,
            connectedNames = connectedNames,
        )
    }

    private fun hasBluetoothConnectPermission(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
    }

    private fun clearPreferredDevice() {
        if (preferredDeviceId == null) return
        preferredDeviceId = null
        engine.setPreferredAudioDevice(null)
        updateDeviceCallback()
    }

    /**
     * Devices are watched while the picker is open, and for as long as a chosen output is in
     * effect so its disconnection hands playback back to the system route.
     */
    private fun updateDeviceCallback() {
        val shouldListen = pickerActive || preferredDeviceId != null
        if (shouldListen && !callbackRegistered) {
            audioManager.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
            callbackRegistered = true
        } else if (!shouldListen && callbackRegistered) {
            runCatching { audioManager.unregisterAudioDeviceCallback(deviceCallback) }
            callbackRegistered = false
        }
    }

    private fun mediaOutputs(): List<AudioDeviceInfo> =
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter { it.isSink && it.type in MEDIA_OUTPUT_TYPES }

    /** Where Android would route media right now, if the platform can tell us (API 33+). */
    private fun systemMediaRoute(): AudioDeviceInfo? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val attributes = android.media.AudioAttributes.Builder()
            .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val route = runCatching { audioManager.getAudioDevicesForAttributes(attributes) }
            .getOrNull()
            ?.firstOrNull()
            ?: return null
        return mediaOutputs().firstOrNull { it.type == route.type && it.address == route.address }
    }

    private fun displayName(device: AudioDeviceInfo): String = when (device.kind()) {
        AudioOutputKind.PhoneSpeaker -> context.getString(R.string.player_audio_output_this_phone)
        AudioOutputKind.Wired -> context.getString(R.string.player_audio_output_wired)
        else -> device.productName?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            ?: context.getString(R.string.player_audio_output_unknown_device)
    }

    private fun sameEndpoint(a: AudioDeviceInfo, b: AudioDeviceInfo): Boolean = endpointKey(a) == endpointKey(b)

    // Bluetooth devices can show up once per profile (A2DP + LE); address identifies the
    // physical device, type the built-in / wired ones that have no address.
    private fun endpointKey(device: AudioDeviceInfo): String =
        device.address?.takeIf { it.isNotBlank() }?.let { "${device.kind()}:$it" }
            ?: "${device.type}:${device.productName}"

    private fun AudioDeviceInfo.kind(): AudioOutputKind = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> AudioOutputKind.PhoneSpeaker
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_LINE_ANALOG -> AudioOutputKind.Wired
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_ACCESSORY,
        AudioDeviceInfo.TYPE_LINE_DIGITAL,
        AudioDeviceInfo.TYPE_DOCK -> AudioOutputKind.Usb
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER -> AudioOutputKind.Bluetooth
        AudioDeviceInfo.TYPE_HEARING_AID -> AudioOutputKind.HearingAid
        else -> AudioOutputKind.Other
    }

    /** Mirrors Android's usual preference: the most recently attached personal output wins. */
    private fun AudioDeviceInfo.routePriority(): Int = when (kind()) {
        AudioOutputKind.Bluetooth, AudioOutputKind.HearingAid -> 4
        AudioOutputKind.Usb -> 3
        AudioOutputKind.Wired -> 2
        AudioOutputKind.Other -> 1
        AudioOutputKind.PhoneSpeaker -> 0
    }

    internal companion object {
        internal fun filterDisconnectedBondedBluetoothDevices(
            bondedDevices: List<PairedBluetoothAudioDevice>,
            connectedAddresses: Set<String>,
            connectedNames: Set<String>,
        ): List<PairedBluetoothAudioDevice> {
            return bondedDevices
                .asSequence()
                .filter { it.isAudioCandidate && it.name.isNotBlank() }
                .filterNot { device ->
                    val normalizedAddress = device.address.trim().lowercase()
                    val normalizedName = device.name.trim().lowercase()
                    (normalizedAddress.isNotEmpty() && normalizedAddress in connectedAddresses) ||
                        normalizedName in connectedNames
                }
                .distinctBy { device ->
                    device.address.trim().lowercase().ifBlank { device.name.trim().lowercase() }
                }
                .sortedBy { it.name.lowercase() }
                .toList()
        }

        val MEDIA_OUTPUT_TYPES = setOf(
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_LINE_ANALOG,
            AudioDeviceInfo.TYPE_LINE_DIGITAL,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_ACCESSORY,
            AudioDeviceInfo.TYPE_DOCK,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_HEARING_AID,
        )
    }
}
