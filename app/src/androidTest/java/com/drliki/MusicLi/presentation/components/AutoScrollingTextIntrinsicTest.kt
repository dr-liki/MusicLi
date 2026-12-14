package com.drliki.MusicLi.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.drliki.MusicLi.data.preferences.PlayNextMode
import com.drliki.MusicLi.data.preferences.ScrollingTextConfig
import com.drliki.MusicLi.data.preferences.ScrollingTextScope
import com.drliki.MusicLi.ui.theme.LocalPlayNextMode
import com.drliki.MusicLi.ui.theme.LocalScrollingTextConfig
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AutoScrollingTextIntrinsicTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun autoScrollingTextAndPlayNextButtonSurviveIntrinsicSizeMinInsidePagerLazyColumn() {
        var modeState by mutableStateOf(PlayNextMode.TAP_OR_LONG_PRESS)
        val overflowingTitle = "A very long song title that overflows inside an intrinsic row"

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(
                    LocalScrollingTextConfig provides ScrollingTextConfig(
                        scope = ScrollingTextScope.EVERYWHERE,
                        systemAnimatorsEnabled = true
                    ),
                    LocalPlayNextMode provides modeState
                ) {
                    val pagerState = rememberPagerState(pageCount = { 2 })
                    Box(
                        modifier = Modifier
                            .width(240.dp)
                            .background(Color.White)
                    ) {
                        HorizontalPager(state = pagerState) { page ->
                            if (page == 0) {
                                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                                    item {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(IntrinsicSize.Min),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            FilledTonalButton(
                                                modifier = Modifier
                                                    .weight(0.6f)
                                                    .heightIn(min = 66.dp),
                                                shape = CircleShape,
                                                onClick = {}
                                            ) {
                                                Text("Add to queue")
                                            }
                                            PlayNextActionButton(
                                                onPlayNext = {},
                                                mode = modeState,
                                                shape = CircleShape,
                                                contentPadding = PaddingValues(horizontal = 8.dp),
                                                modifier = Modifier
                                                    .weight(0.4f)
                                                    .heightIn(min = 66.dp)
                                            )
                                        }
                                    }
                                    item {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(IntrinsicSize.Min)
                                        ) {
                                            AutoScrollingText(
                                                text = overflowingTitle,
                                                style = MaterialTheme.typography.bodyLarge,
                                                role = ScrollingTextRole.FOCUS,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(3_000)
        composeRule.onNodeWithText(overflowingTitle).assertIsDisplayed()
        composeRule.onNodeWithText("Next").assertIsDisplayed()

        composeRule.runOnUiThread { modeState = PlayNextMode.SEQUENTIAL }
        composeRule.mainClock.advanceTimeBy(3_000)
        composeRule.onNodeWithText(overflowingTitle).assertIsDisplayed()
        composeRule.onNodeWithText("Next").assertIsDisplayed()
    }
}
