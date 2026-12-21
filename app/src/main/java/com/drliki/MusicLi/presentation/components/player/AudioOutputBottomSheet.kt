package com.drliki.MusicLi.presentation.components.player

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drliki.MusicLi.R
import com.drliki.MusicLi.presentation.viewmodel.AudioOutputDevice
import com.drliki.MusicLi.presentation.viewmodel.AudioOutputKind
import com.drliki.MusicLi.presentation.viewmodel.AudioOutputViewModel
import com.drliki.MusicLi.presentation.viewmodel.PairedBluetoothAudioDevice
import com.drliki.MusicLi.ui.theme.RoundedSans
import android.widget.Toast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.painterResource
import timber.log.Timber

/** Lets the user pick which connected output (speaker, wired, USB, Bluetooth) plays the app's audio. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AudioOutputBottomSheet(
    sheetState: SheetState,
    onDismiss: () -> Unit,
    viewModel: AudioOutputViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val outputs by viewModel.outputs.collectAsStateWithLifecycle()
    val hasBluetoothPermission by viewModel.hasBluetoothPermission.collectAsStateWithLifecycle()
    val isBluetoothEnabled by viewModel.isBluetoothEnabled.collectAsStateWithLifecycle()
    val pairedBluetoothDevices by viewModel.pairedBluetoothDevices.collectAsStateWithLifecycle()
    val chromecastEnabled by viewModel.chromecastEnabled.collectAsStateWithLifecycle()
    val castRoutes by viewModel.castRoutes.collectAsStateWithLifecycle()
    val selectedCastRoute by viewModel.selectedCastRoute.collectAsStateWithLifecycle()
    val isRemotePlaybackActive by viewModel.isRemotePlaybackActive.collectAsStateWithLifecycle()
    val isCastConnecting by viewModel.isCastConnecting.collectAsStateWithLifecycle()
    val isRefreshingCastRoutes by viewModel.isRefreshingCastRoutes.collectAsStateWithLifecycle()
    val castVolume by viewModel.castVolume.collectAsStateWithLifecycle()
    val deviceVolume by viewModel.deviceVolume.collectAsStateWithLifecycle()

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshOutputs()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshOutputs()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(viewModel, context) {
        viewModel.toastMessages.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    DisposableEffect(viewModel) {
        viewModel.setPickerActive(true)
        onDispose { viewModel.setPickerActive(false) }
    }

    val colorScheme = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
            )
        },
        containerColor = colorScheme.surfaceContainerHigh,
        tonalElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.player_audio_output_title),
                style = MaterialTheme.typography.headlineMedium,
                fontFamily = RoundedSans,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )

            if (!isRemotePlaybackActive) {
                SoundStrengthSliderCard(
                    volumeRatio = deviceVolume,
                    onVolumeChange = viewModel::setDeviceVolume
                )
            }

            if (chromecastEnabled) {
                Text(
                    text = stringResource(R.string.player_audio_output_section_local),
                    style = MaterialTheme.typography.labelLarge,
                    color = colorScheme.onSurfaceVariant
                )
            }

            AudioOutputList(
                outputs = outputs.map {
                    if (isRemotePlaybackActive) it.copy(isActive = false) else it
                },
                onSelectOutput = viewModel::selectOutput
            )

            if (!isRemotePlaybackActive) {
                SoundStrengthSliderCard(
                    volumeRatio = deviceVolume,
                    onVolumeChange = viewModel::setDeviceVolume
                )
            }

            if (chromecastEnabled) {
                CastSpeakersSection(
                    routes = castRoutes.filter { !it.isDefault },
                    selectedRoute = selectedCastRoute,
                    isRemotePlaybackActive = isRemotePlaybackActive,
                    isCastConnecting = isCastConnecting,
                    isRefreshingRoutes = isRefreshingCastRoutes,
                    routeVolume = castVolume,
                    onRefresh = viewModel::refreshCastRoutes,
                    onSelectRoute = viewModel::selectCastRoute,
                    onDisconnect = viewModel::disconnectCast,
                    onVolumeChange = viewModel::setCastVolume
                )
            }

            BluetoothDevicesInlineSection(
                hasPermission = hasBluetoothPermission,
                isBluetoothEnabled = isBluetoothEnabled,
                pairedDevices = pairedBluetoothDevices,
                onRequestPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    } else {
                        viewModel.refreshOutputs()
                    }
                },
                onOpenBluetoothSettings = { openBluetoothSettings(context) }
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SoundStrengthSliderCard(
    volumeRatio: Float,
    onVolumeChange: (Float) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val percent = (volumeRatio.coerceIn(0f, 1f) * 100f).toInt()
    val icon = when {
        percent <= 0 -> Icons.AutoMirrored.Rounded.VolumeOff
        percent < 50 -> Icons.AutoMirrored.Rounded.VolumeDown
        else -> Icons.AutoMirrored.Rounded.VolumeUp
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(colors.surfaceContainer)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = stringResource(R.string.player_audio_output_volume_title),
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.player_audio_output_volume_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface
                )
            }
            Text(
                text = stringResource(R.string.player_audio_output_volume_percent, percent),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.primary
            )
        }
        Slider(
            value = volumeRatio.coerceIn(0f, 1f),
            onValueChange = onVolumeChange,
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = colors.primary,
                activeTrackColor = colors.primary,
                inactiveTrackColor = colors.surfaceContainerHighest
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun CastSpeakersSection(
    routes: List<androidx.mediarouter.media.MediaRouter.RouteInfo>,
    selectedRoute: androidx.mediarouter.media.MediaRouter.RouteInfo?,
    isRemotePlaybackActive: Boolean,
    isCastConnecting: Boolean,
    isRefreshingRoutes: Boolean,
    routeVolume: Int,
    onRefresh: () -> Unit,
    onSelectRoute: (androidx.mediarouter.media.MediaRouter.RouteInfo) -> Unit,
    onDisconnect: () -> Unit,
    onVolumeChange: (Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.player_audio_output_section_cast),
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant
            )
            IconButton(
                onClick = onRefresh,
                modifier = Modifier.size(32.dp)
            ) {
                if (isRefreshingRoutes) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.player_audio_output_cast_scanning),
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier.clip(RoundedCornerShape(24.dp)),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (routes.isEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.surfaceContainer)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.rounded_cast_24),
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(
                            if (isRefreshingRoutes) {
                                R.string.player_audio_output_cast_scanning
                            } else {
                                R.string.player_audio_output_cast_empty
                            }
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                routes.forEach { route ->
                    val isSelected = selectedRoute?.id == route.id &&
                        (isRemotePlaybackActive || isCastConnecting)
                    val containerColor by animateColorAsState(
                        targetValue = if (isSelected) colors.secondaryContainer else colors.surfaceContainer,
                        label = "castRouteRowContainer"
                    )
                    val contentColor = if (isSelected) colors.onSecondaryContainer else colors.onSurface
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(containerColor)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = isSelected,
                                    role = Role.RadioButton,
                                    onClick = { onSelectRoute(route) }
                                )
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CastConnected,
                                contentDescription = null,
                                tint = if (isSelected) colors.onSecondaryContainer else colors.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = route.name,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = contentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isSelected) {
                                    Text(
                                        text = stringResource(
                                            if (isCastConnecting && !isRemotePlaybackActive) {
                                                R.string.player_audio_output_cast_connecting
                                            } else {
                                                R.string.player_audio_output_cast_connected
                                            }
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = contentColor.copy(alpha = 0.8f)
                                    )
                                }
                            }
                            if (isSelected && isCastConnecting && !isRemotePlaybackActive) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = contentColor
                                )
                            } else if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = stringResource(R.string.presentation_batch_g_cd_selected),
                                    tint = contentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        if (isSelected && isRemotePlaybackActive) {
                            val maxVol = route.volumeMax.coerceAtLeast(1)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.player_audio_output_cast_volume),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = contentColor.copy(alpha = 0.85f)
                                    )
                                    Slider(
                                        value = routeVolume.coerceIn(0, maxVol).toFloat(),
                                        onValueChange = { onVolumeChange(it.toInt()) },
                                        valueRange = 0f..maxVol.toFloat(),
                                        colors = SliderDefaults.colors(
                                            thumbColor = contentColor,
                                            activeTrackColor = contentColor,
                                            inactiveTrackColor = contentColor.copy(alpha = 0.28f)
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                OutlinedButton(
                                    onClick = onDisconnect,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(stringResource(R.string.player_audio_output_cast_disconnect))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioOutputList(
    outputs: List<AudioOutputDevice>,
    onSelectOutput: (Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.clip(RoundedCornerShape(24.dp)),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        outputs.forEach { output ->
            val containerColor by animateColorAsState(
                targetValue = if (output.isActive) colors.secondaryContainer else colors.surfaceContainer,
                label = "audioOutputRowContainer"
            )
            val contentColor = if (output.isActive) colors.onSecondaryContainer else colors.onSurface
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(containerColor)
                    .selectable(
                        selected = output.isActive,
                        role = Role.RadioButton,
                        onClick = { onSelectOutput(output.id) }
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    imageVector = output.kind.icon(),
                    contentDescription = null,
                    tint = if (output.isActive) colors.onSecondaryContainer else colors.primary
                )
                com.drliki.MusicLi.presentation.components.AutoScrollingText(
                    text = output.name,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = if (output.isActive) FontWeight.SemiBold else FontWeight.Normal,
                        color = contentColor
                    ),
                    role = com.drliki.MusicLi.presentation.components.ScrollingTextRole.FOCUS,
                    gradientWidth = 14.dp,
                    modifier = Modifier.weight(1f)
                )
                if (output.isActive) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.presentation_batch_g_cd_selected),
                        tint = contentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BluetoothDevicesInlineSection(
    hasPermission: Boolean,
    isBluetoothEnabled: Boolean,
    pairedDevices: List<PairedBluetoothAudioDevice>,
    onRequestPermission: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.player_audio_output_section_bluetooth),
            style = MaterialTheme.typography.labelLarge,
            color = colors.onSurfaceVariant
        )
        Column(
            modifier = Modifier.clip(RoundedCornerShape(24.dp)),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            when {
                !hasPermission -> {
                    BluetoothInlineActionRow(
                        icon = Icons.Rounded.Bluetooth,
                        title = stringResource(R.string.player_audio_output_bt_permission_title),
                        subtitle = stringResource(R.string.player_audio_output_bt_permission_subtitle),
                        trailingIcon = null,
                        onClick = onRequestPermission,
                    )
                }
                !isBluetoothEnabled -> {
                    BluetoothInlineActionRow(
                        icon = Icons.Rounded.BluetoothDisabled,
                        title = stringResource(R.string.player_audio_output_bt_off_title),
                        subtitle = stringResource(R.string.player_audio_output_bt_off_subtitle),
                        trailingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                        onClick = onOpenBluetoothSettings,
                    )
                }
                else -> {
                    pairedDevices.forEach { device ->
                        BluetoothInlineActionRow(
                            icon = Icons.Rounded.Bluetooth,
                            title = device.name,
                            subtitle = stringResource(R.string.player_audio_output_bt_paired_subtitle),
                            trailingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                            onClick = onOpenBluetoothSettings,
                        )
                    }
                }
            }

            BluetoothInlineActionRow(
                icon = Icons.Rounded.BluetoothSearching,
                title = stringResource(R.string.player_audio_output_pair_new_device),
                subtitle = stringResource(R.string.player_audio_output_pair_new_device_subtitle),
                trailingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                highlightIcon = true,
                onClick = onOpenBluetoothSettings,
            )
        }
    }
}

@Composable
private fun BluetoothInlineActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    trailingIcon: ImageVector?,
    highlightIcon: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(colors.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(
                    if (highlightIcon) colors.tertiaryContainer else colors.surfaceContainerHigh,
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlightIcon) colors.onTertiaryContainer else colors.primary,
                modifier = Modifier.size(19.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            com.drliki.MusicLi.presentation.components.AutoScrollingText(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface
                ),
                role = com.drliki.MusicLi.presentation.components.ScrollingTextRole.FOCUS,
                gradientWidth = 14.dp,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailingIcon != null) {
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun openBluetoothSettings(context: Context) {
    try {
        context.startActivity(
            Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (e: ActivityNotFoundException) {
        Timber.w(e, "No Bluetooth settings activity available")
    }
}

private fun AudioOutputKind.icon(): ImageVector = when (this) {
    AudioOutputKind.PhoneSpeaker -> Icons.Rounded.PhoneAndroid
    AudioOutputKind.Wired -> Icons.Rounded.Headphones
    AudioOutputKind.Usb -> Icons.Rounded.Usb
    AudioOutputKind.Bluetooth -> Icons.Rounded.Bluetooth
    AudioOutputKind.HearingAid -> Icons.Rounded.Hearing
    AudioOutputKind.Other -> Icons.Rounded.Speaker
}
