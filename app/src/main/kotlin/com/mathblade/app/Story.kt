package com.mathblade.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.mathblade.R
import com.mathblade.core.Encounter

private data class Episode(val brief: Int, val rule: Int, val victory: Int)

private val campaign = mapOf(
    Encounter.WATCHER to Episode(R.string.story_watch, R.string.rule_watch, R.string.win_watch),
    Encounter.SENTINEL to Episode(R.string.story_sentinel, R.string.rule_sentinel, R.string.win_sentinel),
    Encounter.TITAN to Episode(R.string.story_titan, R.string.rule_titan, R.string.win_titan),
    Encounter.ASTRAL to Episode(R.string.story_astral, R.string.rule_astral, R.string.win_astral),
    Encounter.ARCHIVE to Episode(R.string.story_archive, R.string.rule_archive, R.string.win_archive),
)

@Composable internal fun Encounter.storyBrief() = stringResource(campaign.getValue(this).brief)
@Composable internal fun Encounter.bossRule() = stringResource(campaign.getValue(this).rule)
@Composable internal fun Encounter.storyWin() = stringResource(campaign.getValue(this).victory)
