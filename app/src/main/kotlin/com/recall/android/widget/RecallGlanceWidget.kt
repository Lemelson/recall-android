package com.recall.android.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.recall.android.MainActivity
import com.recall.android.RecallApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Jetpack Glance Home Screen Widget displaying today's due card count,
 * study streak flame, and a one-tap launch straight into Recall Study.
 */
class RecallGlanceWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = loadWidgetSnapshot(context)
        val studyIntent = Intent(context, MainActivity::class.java).apply {
            action = MainActivity.ACTION_STUDY_FROM_WIDGET
            putExtra(MainActivity.EXTRA_START_TAB, MainActivity.TAB_STUDY)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        provideContent {
            GlanceTheme {
                RecallWidgetContent(
                    snapshot = snapshot,
                    studyIntent = studyIntent,
                )
            }
        }
    }

    private suspend fun loadWidgetSnapshot(context: Context): WidgetSnapshot =
        withContext(Dispatchers.IO) {
            runCatching {
                val app = context.applicationContext as? RecallApplication
                    ?: return@runCatching WidgetSnapshot()
                val container = app.container
                container.seedInitialDataIfNeeded()
                val settings = container.settingsRepository.getSettings()
                val activeDecks = container.deckRepository
                    .observeDecks(includeArchived = false)
                    .first()
                var totalDue = 0
                for (deck in activeDecks) {
                    val stats = container.studySchedulingService.deckStatistics(deck.id)
                    totalDue += stats.todayTotal
                }
                val streak = container.statsRepository
                    .observeStreak(availableFreezes = settings.streakFreezesAvailable)
                    .first()
                WidgetSnapshot(
                    dueToday = totalDue,
                    streakDays = streak.current,
                    activeDecks = activeDecks.size,
                )
            }.getOrDefault(WidgetSnapshot())
        }
}

class RecallGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RecallGlanceWidget()
}

suspend fun updateRecallWidgets(context: Context) {
    runCatching {
        RecallGlanceWidget().updateAll(context.applicationContext)
    }
}

private data class WidgetSnapshot(
    val dueToday: Int = 0,
    val streakDays: Int = 0,
    val activeDecks: Int = 0,
)

@Composable
private fun RecallWidgetContent(
    snapshot: WidgetSnapshot,
    studyIntent: Intent,
) {
    val surfaceBg = ColorProvider(
        day = Color(0xF0F5F7FC),
        night = Color(0xF0151822),
    )
    val badgeBg = ColorProvider(
        day = Color(0x24F59E0B),
        night = Color(0x33F59E0B),
    )
    val accentBg = ColorProvider(
        day = Color(0xFF2E75F5),
        night = Color(0xFF619EFF),
    )
    val primaryText = ColorProvider(
        day = Color(0xE0000000),
        night = Color(0xF2FFFFFF),
    )
    val secondaryText = ColorProvider(
        day = Color(0x8C000000),
        night = Color(0x94FFFFFF),
    )
    val streakText = ColorProvider(
        day = Color(0xFFD97706),
        night = Color(0xFFFBBF24),
    )
    val onAccentText = ColorProvider(
        day = Color.White,
        night = Color(0xFF0A0D14),
    )

    val launchStudyAction = actionStartActivity(studyIntent)

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(24.dp)
            .background(surfaceBg)
            .clickable(launchStudyAction)
            .padding(16.dp),
    ) {
        Column(
            modifier = GlanceModifier.fillMaxSize(),
            verticalAlignment = Alignment.Vertical.Top,
        ) {
            // Top header: Recall label + streak flame pill
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.Vertical.CenterVertically,
            ) {
                Text(
                    text = "RECALL",
                    style = TextStyle(
                        color = secondaryText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(modifier = GlanceModifier.defaultWeight())
                Row(
                    modifier = GlanceModifier
                        .cornerRadius(999.dp)
                        .background(badgeBg)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.Vertical.CenterVertically,
                ) {
                    Text(
                        text = "\uD83D\uDD25 ${snapshot.streakDays}d",
                        style = TextStyle(
                            color = streakText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }

            Spacer(modifier = GlanceModifier.height(8.dp))

            // Main Due Today hero number + Study pill CTA
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.Vertical.Bottom,
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = snapshot.dueToday.toString(),
                        style = TextStyle(
                            color = primaryText,
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Text(
                        text = when {
                            snapshot.dueToday == 0 -> "All caught up"
                            snapshot.dueToday == 1 -> "card due today"
                            else -> "cards due today"
                        },
                        style = TextStyle(
                            color = secondaryText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                }

                Spacer(modifier = GlanceModifier.width(8.dp))

                Box(
                    modifier = GlanceModifier
                        .cornerRadius(999.dp)
                        .background(accentBg)
                        .clickable(launchStudyAction)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (snapshot.dueToday > 0) "Study" else "Open",
                        style = TextStyle(
                            color = onAccentText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }
        }
    }
}
