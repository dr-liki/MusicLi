package com.drliki.MusicLi.ui.glancewidget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import com.drliki.MusicLi.MainActivity
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.model.PlayerInfo

class GridWidget2x2 : GlanceAppWidget() {

    override val sizeMode = SizeMode.Exact
    override val stateDefinition = PlayerInfoStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val playerInfo = currentState<PlayerInfo>()
            GlanceTheme {
                GridWidget2x2Content(playerInfo = playerInfo, context = context)
            }
        }
    }

    @Composable
    private fun GridWidget2x2Content(
        playerInfo: PlayerInfo,
        context: Context
    ) {
        val isPlaying = playerInfo.isPlaying
        val albumArtBitmapData = playerInfo.albumArtBitmapData
        val albumArtUri = playerInfo.albumArtUri

        val colors = playerInfo.getWidgetColors()

        val widgetCornerRadius = 28.dp
        val itemCornerRadius = 16.dp

        val size = LocalSize.current
        val minSide = min(size.width, size.height)
        
        val dynamicIconSize = (minSide.value * 0.14f).dp
        val dynamicPlayIconSize = (minSide.value * 0.16f).dp
        val albumArtSize = (minSide.value * 0.40f).dp

        Box(
            modifier = GlanceModifier
                .clickable(actionStartActivity<MainActivity>()),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = GlanceModifier
                    .size(minSide)
                    .background(colors.surface)
                    .cornerRadius(widgetCornerRadius)
                    .padding(16.dp)
            ) {
                Column(
                    modifier = GlanceModifier.fillMaxSize()
                ) {
                    Row(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .fillMaxWidth()
                    ) {
                        Box(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .fillMaxHeight(),
                            contentAlignment = Alignment.BottomStart,
                        ) {
                            AlbumArtImage(
                                modifier = GlanceModifier.fillMaxSize(),
                                bitmapData = albumArtBitmapData,
                                albumArtUri = albumArtUri,
                                size = albumArtSize,
                                context = context,
                                cornerRadius = itemCornerRadius
                            )
                            if (playerInfo.songTitle.isNotEmpty() && playerInfo.queueSourceName.isNotBlank()) {
                                Box(
                                    modifier = GlanceModifier
                                        .padding(4.dp)
                                        .size(22.dp)
                                        .background(colors.prevNextBackground)
                                        .cornerRadius(99.dp)
                                        .clickable(openQueueSwitcherGlanceAction(context)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Image(
                                        provider = ImageProvider(queueSourceDrawableRes(playerInfo.queueSourceType)),
                                        contentDescription = context.getString(R.string.widget_switch_queue_cd),
                                        modifier = GlanceModifier.size(13.dp),
                                        colorFilter = ColorFilter.tint(colors.prevNextIcon),
                                    )
                                }
                            }
                        }

                        Spacer(GlanceModifier.width(6.dp))

                        PlayPauseButton(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .fillMaxHeight(),
                            isPlaying = isPlaying,
                            backgroundColor = colors.playPauseBackground,
                            iconColor = colors.playPauseIcon,
                            cornerRadius = itemCornerRadius,
                            iconSize = dynamicPlayIconSize
                        )
                    }

                    Spacer(GlanceModifier.height(6.dp))

                    Row(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .fillMaxWidth()
                    ) {
                        PreviousButton(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .fillMaxHeight(),
                            backgroundColor = colors.prevNextBackground,
                            iconColor = colors.prevNextIcon,
                            cornerRadius = itemCornerRadius,
                            iconSize = dynamicIconSize
                        )

                        Spacer(GlanceModifier.width(6.dp))

                        NextButton(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .fillMaxHeight(),
                            backgroundColor = colors.prevNextBackground,
                            iconColor = colors.prevNextIcon,
                            cornerRadius = itemCornerRadius,
                            iconSize = dynamicIconSize
                        )
                    }
                }
            }
        }
    }
}
