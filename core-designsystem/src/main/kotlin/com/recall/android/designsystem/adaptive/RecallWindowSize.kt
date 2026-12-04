package com.recall.android.designsystem.adaptive

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp

/**
 * Width-driven layout mode. Tuned for foldables such as the Galaxy Z Fold, where one app runs on
 * two very different canvases: a narrow cover display and a square-ish inner display.
 */
enum class RecallLayoutMode {
    /** Folded cover screen and other narrow windows (< 390dp): tighter gutters, no clipping. */
    COMPACT_COVER,

    /** Regular phones (390..599dp): the baseline single-column layout with a floating tab bar. */
    STANDARD_PHONE,

    /** Unfolded inner screen / small tablets (>= 600dp): navigation rail and two-column content. */
    FOLD_UNFOLDED;

    companion object {
        val CompactMaxWidth: Dp = 390.dp
        val UnfoldedMinWidth: Dp = 600.dp

        fun fromWidth(width: Dp): RecallLayoutMode = when {
            width < CompactMaxWidth -> COMPACT_COVER
            width < UnfoldedMinWidth -> STANDARD_PHONE
            else -> FOLD_UNFOLDED
        }
    }
}

/**
 * Current app window size plus the layout decisions derived from it, so screens ask
 * "how many columns?" instead of re-deriving breakpoints.
 */
@Immutable
data class RecallWindowSize(
    val width: Dp,
    val height: Dp,
) {
    val mode: RecallLayoutMode = RecallLayoutMode.fromWidth(width)

    val isCompactCover: Boolean get() = mode == RecallLayoutMode.COMPACT_COVER
    val isUnfolded: Boolean get() = mode == RecallLayoutMode.FOLD_UNFOLDED

    /** Horizontal screen gutter. */
    val screenPadding: Dp
        get() = when (mode) {
            RecallLayoutMode.COMPACT_COVER -> 12.dp
            RecallLayoutMode.STANDARD_PHONE -> 16.dp
            RecallLayoutMode.FOLD_UNFOLDED -> 24.dp
        }

    /** Gap between sibling cards / grid cells. */
    val gridSpacing: Dp
        get() = when (mode) {
            RecallLayoutMode.COMPACT_COVER -> 10.dp
            RecallLayoutMode.STANDARD_PHONE -> 12.dp
            RecallLayoutMode.FOLD_UNFOLDED -> 16.dp
        }

    /** Column count for card collections (decks, library catalogs). */
    val gridColumns: Int get() = if (isUnfolded) 2 else 1

    /** Max width for single-column reading content (study card, settings, forms). */
    val readingMaxWidth: Dp get() = 560.dp

    /** Max width for a centred single-column list such as Settings. */
    val listMaxWidth: Dp get() = 680.dp
}

/**
 * Optional override for previews, tests, or a host that knows the real window bounds better
 * than [LocalConfiguration]. When null, [rememberRecallWindowSize] reads the configuration.
 */
val LocalRecallWindowSize = compositionLocalOf<RecallWindowSize?> { null }

/**
 * The current [RecallWindowSize]. `screenWidthDp` tracks the app window, so this reacts to
 * fold/unfold, split-screen and pop-up view without extra dependencies.
 */
@Composable
fun rememberRecallWindowSize(): RecallWindowSize {
    LocalRecallWindowSize.current?.let { return it }
    val configuration = LocalConfiguration.current
    val widthDp = configuration.screenWidthDp
    val heightDp = configuration.screenHeightDp
    return remember(widthDp, heightDp) { RecallWindowSize(widthDp.dp, heightDp.dp) }
}

/** Shorthand for `rememberRecallWindowSize().mode`. */
@Composable
fun rememberRecallLayoutMode(): RecallLayoutMode = rememberRecallWindowSize().mode

/** Fixed metrics of the floating navigation chrome, shared by the bar, the rail and screens. */
object RecallChromeDefaults {
    val TabBarHeight: Dp = 64.dp
    val TabBarBottomMargin: Dp = 8.dp
    val RailWidth: Dp = 76.dp
    val RailStartMargin: Dp = 16.dp

    /** Clear space kept between the last piece of content and the chrome or screen edge. */
    val ContentBreathing: Dp = 16.dp
}

/**
 * Space the app's floating navigation takes from screen content, *excluding* system bars.
 * The app root provides the real value; the default matches the phone floating tab bar so a
 * tab screen hosted on its own still clears it.
 */
@Immutable
data class RecallChromeInsets(
    val start: Dp = 0.dp,
    val bottom: Dp = 0.dp,
) {
    companion object {
        val None = RecallChromeInsets()
        val FloatingTabBar = RecallChromeInsets(
            bottom = RecallChromeDefaults.TabBarHeight + RecallChromeDefaults.TabBarBottomMargin,
        )
        val NavigationRail = RecallChromeInsets(
            start = RecallChromeDefaults.RailWidth + RecallChromeDefaults.RailStartMargin,
        )
    }
}

val LocalRecallChromeInsets = compositionLocalOf { RecallChromeInsets.FloatingTabBar }

/**
 * Resolved padding a root tab screen applies to its scrolling content.
 *
 * @property start gutter on the leading side (rail + gutter when a rail is shown)
 * @property end gutter on the trailing side
 * @property bottom system navigation bar + floating chrome + breathing room, so the last item
 * rests just above the tab bar: never hidden behind it, never stranded far above it
 * @property floatingBottom where a floating element (snackbar, FAB) should sit
 */
@Immutable
data class RecallScreenInsets(
    val start: Dp,
    val end: Dp,
    val bottom: Dp,
    val floatingBottom: Dp,
)

@Composable
fun rememberRecallScreenInsets(
    windowSize: RecallWindowSize = rememberRecallWindowSize(),
): RecallScreenInsets {
    val chrome = LocalRecallChromeInsets.current
    val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return remember(chrome, navigationBar, windowSize) {
        val gutter = windowSize.screenPadding
        val chromeTop = navigationBar + chrome.bottom
        RecallScreenInsets(
            start = chrome.start + gutter,
            end = gutter,
            bottom = chromeTop + RecallChromeDefaults.ContentBreathing,
            floatingBottom = chromeTop + 12.dp,
        )
    }
}

/**
 * Symmetric extra horizontal padding that centres a column of at most [maxWidth] inside
 * [available] width. Returns 0 when the content already fits.
 */
fun centeredGutter(available: Dp, maxWidth: Dp): Dp = ((available - maxWidth) / 2).coerceAtLeast(0.dp)
