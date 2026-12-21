package com.drliki.MusicLi.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.preferences.HomePlayQueueDisplayMode

@Composable
fun HomeOptionsBottomSheet(
    onNavigateToMashup: () -> Unit,
    showHomePlayQueue: Boolean = true,
    onToggleShowHomePlayQueue: (Boolean) -> Unit = {},
    homePlayQueueDisplayMode: HomePlayQueueDisplayMode = HomePlayQueueDisplayMode.default,
    onSelectHomePlayQueueDisplayMode: (HomePlayQueueDisplayMode) -> Unit = {},
    showHomeResumeQueues: Boolean = true,
    onToggleShowHomeResumeQueues: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(modifier.padding(bottom = 32.dp)) {
        ListItem(
            headlineContent = { Text(stringResource(R.string.setcat_home_play_queue_title)) },
            supportingContent = { Text(stringResource(R.string.setcat_home_play_queue_subtitle)) },
            leadingContent = {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = stringResource(R.string.setcat_home_play_queue_title)
                )
            },
            trailingContent = {
                Switch(
                    checked = showHomePlayQueue,
                    onCheckedChange = onToggleShowHomePlayQueue
                )
            },
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(18.dp))
                .clickable { onToggleShowHomePlayQueue(!showHomePlayQueue) }
        )
        AnimatedVisibility(
            visible = showHomePlayQueue,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            val modeLabels = listOf(
                HomePlayQueueDisplayMode.COMPACT_SQUARE to R.string.home_play_queue_style_compact_square,
                HomePlayQueueDisplayMode.CARD to R.string.home_play_queue_style_card,
                HomePlayQueueDisplayMode.M3_MULTI_BROWSE to R.string.home_play_queue_style_m3_multi_browse,
                HomePlayQueueDisplayMode.M3_HERO to R.string.home_play_queue_style_m3_hero,
                HomePlayQueueDisplayMode.PICK_CARDS to R.string.home_play_queue_style_pick_cards,
                HomePlayQueueDisplayMode.CARD_CLASSIC to R.string.home_play_queue_style_card_classic,
                HomePlayQueueDisplayMode.UNCONTAINED to R.string.home_play_queue_style_uncontained,
                HomePlayQueueDisplayMode.LIST to R.string.home_play_queue_style_list,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                modeLabels.forEach { (mode, labelRes) ->
                    FilterChip(
                        selected = homePlayQueueDisplayMode == mode,
                        onClick = { onSelectHomePlayQueueDisplayMode(mode) },
                        label = { Text(stringResource(labelRes)) }
                    )
                }
            }
        }
        ListItem(
            headlineContent = { Text(stringResource(R.string.setcat_home_resume_queues_title)) },
            supportingContent = { Text(stringResource(R.string.setcat_home_resume_queues_subtitle)) },
            leadingContent = {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = stringResource(R.string.setcat_home_resume_queues_title)
                )
            },
            trailingContent = {
                Switch(
                    checked = showHomeResumeQueues,
                    onCheckedChange = onToggleShowHomeResumeQueues
                )
            },
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(18.dp))
                .clickable { onToggleShowHomeResumeQueues(!showHomeResumeQueues) }
        )
        ListItem(
            content = { Text(stringResource(R.string.home_option_dj_mashup)) },
            leadingContent = {
                Icon(
                    painter = painterResource(id = R.drawable.rounded_instant_mix_24),
                    contentDescription = stringResource(R.string.home_option_dj_mashup)
                )
            },
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onNavigateToMashup)
        )
    }
}