package com.recall.android.feature.decks

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.components.RecallGlassIconButton
import com.recall.android.designsystem.components.RecallPrimaryButton
import com.recall.android.designsystem.components.RecallSecondaryButton
import com.recall.android.designsystem.glass.LiquidGlassPill
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallRadii
import com.recall.android.designsystem.tokens.RecallSpacing
import com.recall.android.designsystem.tokens.RecallTypography
import com.recall.android.domain.scheduling.IntervalFormatter
import com.recall.android.domain.scheduling.Scheduler
import com.recall.android.domain.scheduling.SchedulerConfig
import com.recall.android.domain.scheduling.SchedulerConfigField
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/**
 * Schema-driven algorithm settings form generated directly from [Scheduler.configSchema].
 *
 * Renders:
 * - [SchedulerConfigField.Kind.Number]: interactive slider (when range is compact) + `-`/`+` steppers + direct numeric input
 * - [SchedulerConfigField.Kind.Duration]: quick duration chips + custom duration input parsed via [IntervalFormatter.parseShort]
 * - [SchedulerConfigField.Kind.DurationList]: removable step chips + quick-add chips + custom step field
 *
 * Preserves unknown keys in [config] (such as `defaultReverseCards`) and validates every field
 * against schema bounds before emitting [onSave].
 */
@Composable
fun AlgorithmConfigForm(
    scheduler: Scheduler,
    config: SchedulerConfig,
    onSave: (SchedulerConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRecallColors.current
    val schema = scheduler.configSchema

    // Empty stored config means scheduler defaults; preserve unknown keys otherwise.
    val initialConfig = remember(scheduler.identifier, config) {
        if (config.values.isEmpty() && config.intervals.isEmpty()) {
            scheduler.defaultConfig
        } else {
            config
        }
    }

    val fieldTexts = remember(scheduler.identifier, config) {
        mutableStateMapOf<String, String>().apply {
            putAll(initialFieldTexts(scheduler, initialConfig))
        }
    }
    var errorMessage by remember(scheduler.identifier, config) { mutableStateOf<String?>(null) }
    var saved by remember(scheduler.identifier, config) { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(RecallSpacing.m),
    ) {
        if (schema.fields.isEmpty()) {
            Text(
                text = "This algorithm has no adjustable settings.",
                style = RecallTypography.body,
                color = palette.textSecondary,
            )
            return@Column
        }

        schema.fields.forEach { field ->
            when (val kind = field.kind) {
                is SchedulerConfigField.Kind.Number -> {
                    NumberConfigFieldRow(
                        field = field,
                        min = kind.min,
                        max = kind.max,
                        step = kind.step,
                        text = fieldTexts[field.key].orEmpty(),
                        onTextChange = { updated ->
                            fieldTexts[field.key] = updated
                            saved = false
                            errorMessage = null
                        },
                    )
                }

                SchedulerConfigField.Kind.Duration -> {
                    DurationConfigFieldRow(
                        field = field,
                        text = fieldTexts[field.key].orEmpty(),
                        onTextChange = { updated ->
                            fieldTexts[field.key] = updated
                            saved = false
                            errorMessage = null
                        },
                    )
                }

                SchedulerConfigField.Kind.DurationList -> {
                    DurationListConfigFieldRow(
                        field = field,
                        text = fieldTexts[field.key].orEmpty(),
                        onTextChange = { updated ->
                            fieldTexts[field.key] = updated
                            saved = false
                            errorMessage = null
                        },
                    )
                }
            }
        }

        AnimatedVisibility(visible = errorMessage != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        palette.error.copy(alpha = if (palette.isDark) 0.18f else 0.10f),
                        RoundedCornerShape(RecallRadii.small),
                    )
                    .padding(RecallSpacing.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = palette.error,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = errorMessage.orEmpty(),
                    style = RecallTypography.caption,
                    color = palette.error,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RecallPrimaryButton(
                text = if (saved) "Saved" else "Save settings",
                icon = if (saved) Icons.Rounded.Check else Icons.Rounded.Save,
                tint = if (saved) palette.success else palette.accent,
                modifier = Modifier.weight(1f),
                onClick = {
                    val result = validateConfig(
                        schemaFields = schema.fields,
                        initial = initialConfig,
                        texts = fieldTexts,
                    )
                    result.fold(
                        onSuccess = { validConfig ->
                            errorMessage = null
                            saved = true
                            onSave(validConfig)
                        },
                        onFailure = { err ->
                            errorMessage = err.message ?: "Check the values and try again."
                        },
                    )
                },
            )
            RecallSecondaryButton(
                text = "Reset",
                icon = Icons.Rounded.RestartAlt,
                tint = palette.textSecondary,
                contentPadding = PaddingValues(horizontal = RecallSpacing.m, vertical = RecallSpacing.s),
                onClick = {
                    val defaults = initialFieldTexts(scheduler, scheduler.defaultConfig)
                    fieldTexts.clear()
                    fieldTexts.putAll(defaults)
                    errorMessage = null
                    saved = false
                },
            )
        }
    }
}

@Composable
private fun NumberConfigFieldRow(
    field: SchedulerConfigField,
    min: Double,
    max: Double,
    step: Double,
    text: String,
    onTextChange: (String) -> Unit,
) {
    val palette = LocalRecallColors.current
    val parsed = parseNumber(text)
    val clampedForSlider = (parsed ?: min).coerceIn(min, max)
    // Show a slider whenever the range is human-draggable (not 30..36500)
    val showSlider = (max - min) <= 500.0 && step > 0.0

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(RecallSpacing.xxs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = field.displayName,
                    style = RecallTypography.body,
                    color = palette.textPrimary,
                )
                Text(
                    text = "${formatNumber(min)}–${formatNumber(max)}",
                    style = RecallTypography.caption,
                    color = palette.textTertiary,
                )
            }

            RecallGlassIconButton(
                icon = Icons.Rounded.Remove,
                contentDescription = "Decrease ${field.displayName}",
                size = 36.dp,
                onClick = {
                    val current = parseNumber(text) ?: min
                    val next = snapToStep(max(min, current - step), min, step).coerceIn(min, max)
                    onTextChange(formatNumber(next))
                },
            )

            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                singleLine = true,
                textStyle = RecallTypography.subheadline.copy(color = palette.textPrimary),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done,
                ),
                shape = RoundedCornerShape(RecallRadii.small),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.separator,
                    focusedContainerColor = palette.surfaceElevated.copy(alpha = 0.65f),
                    unfocusedContainerColor = palette.surfaceElevated.copy(alpha = 0.45f),
                ),
                modifier = Modifier.width(86.dp),
            )

            RecallGlassIconButton(
                icon = Icons.Rounded.Add,
                contentDescription = "Increase ${field.displayName}",
                size = 36.dp,
                onClick = {
                    val current = parseNumber(text) ?: min
                    val next = snapToStep(min(max, current + step), min, step).coerceIn(min, max)
                    onTextChange(formatNumber(next))
                },
            )
        }

        if (showSlider) {
            Slider(
                value = clampedForSlider.toFloat(),
                onValueChange = { raw ->
                    val snapped = snapToStep(raw.toDouble(), min, step).coerceIn(min, max)
                    onTextChange(formatNumber(snapped))
                },
                valueRange = min.toFloat()..max.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = palette.accent,
                    activeTrackColor = palette.accent,
                    inactiveTrackColor = palette.surfaceElevated,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DurationConfigFieldRow(
    field: SchedulerConfigField,
    text: String,
    onTextChange: (String) -> Unit,
) {
    val palette = LocalRecallColors.current
    val presets = remember { listOf("1m", "5m", "10m", "15m", "1h", "1d", "4d") }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
    ) {
        Text(
            text = field.displayName,
            style = RecallTypography.body,
            color = palette.textPrimary,
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
        ) {
            presets.forEach { preset ->
                val selected = text.trim().equals(preset, ignoreCase = true)
                LiquidGlassPill(
                    tint = if (selected) {
                        palette.accent.copy(alpha = if (palette.isDark) 0.28f else 0.16f)
                    } else {
                        palette.surfaceElevated.copy(alpha = 0.7f)
                    },
                    contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 6.dp),
                    onClick = { onTextChange(preset) },
                ) {
                    Text(
                        text = preset,
                        style = RecallTypography.caption.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (selected) palette.accent else palette.textPrimary,
                    )
                }
            }
        }

        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            singleLine = true,
            placeholder = { Text("e.g. 10m, 2h, 4d", color = palette.textTertiary) },
            textStyle = RecallTypography.body.copy(color = palette.textPrimary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            shape = RoundedCornerShape(RecallRadii.small),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = palette.accent,
                unfocusedBorderColor = palette.separator,
                focusedContainerColor = palette.surfaceElevated.copy(alpha = 0.65f),
                unfocusedContainerColor = palette.surfaceElevated.copy(alpha = 0.45f),
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        Text(
            text = "Duration like \"10m\", \"2h\", or \"4d\". Plain numbers are minutes.",
            style = RecallTypography.caption,
            color = palette.textTertiary,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DurationListConfigFieldRow(
    field: SchedulerConfigField,
    text: String,
    onTextChange: (String) -> Unit,
) {
    val palette = LocalRecallColors.current
    var newStepInput by remember { mutableStateOf("") }
    val steps = remember(text) {
        text.split(' ', ',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }
    val quickPresets = remember { listOf("1m", "10m", "15m", "30m", "1h", "1d") }

    fun appendStep(raw: String) {
        val cleaned = raw.trim()
        val parsed = IntervalFormatter.parseShort(cleaned) ?: return
        if (parsed <= 0.0) return
        val formatted = formatExactDuration(parsed)
        val updated = (steps + formatted).joinToString(" ")
        onTextChange(updated)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
    ) {
        Text(
            text = field.displayName,
            style = RecallTypography.body,
            color = palette.textPrimary,
        )

        if (steps.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
            ) {
                steps.forEachIndexed { idx, stepToken ->
                    val isValid = (IntervalFormatter.parseShort(stepToken) ?: 0.0) > 0.0
                    val chipColor = if (isValid) palette.accent else palette.error
                    LiquidGlassPill(
                        tint = chipColor.copy(alpha = if (palette.isDark) 0.24f else 0.14f),
                        contentPadding = PaddingValues(horizontal = RecallSpacing.s, vertical = 6.dp),
                        onClick = {
                            val remaining = steps.filterIndexed { i, _ -> i != idx }
                            onTextChange(remaining.joinToString(" "))
                        },
                    ) {
                        Text(
                            text = stepToken,
                            style = RecallTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                            color = chipColor,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove step $stepToken",
                            tint = chipColor,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }

        // Quick-add duration chips
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xxs),
            verticalArrangement = Arrangement.spacedBy(RecallSpacing.xxs),
        ) {
            quickPresets.forEach { preset ->
                LiquidGlassPill(
                    tint = palette.surfaceElevated.copy(alpha = 0.65f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                    onClick = { appendStep(preset) },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = preset,
                        style = RecallTypography.caption,
                        color = palette.textSecondary,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RecallSpacing.xs),
        ) {
            OutlinedTextField(
                value = newStepInput,
                onValueChange = { newStepInput = it },
                singleLine = true,
                placeholder = { Text("Add step (e.g. 15m, 1h)", color = palette.textTertiary) },
                textStyle = RecallTypography.body.copy(color = palette.textPrimary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (newStepInput.isNotBlank()) {
                            appendStep(newStepInput)
                            newStepInput = ""
                        }
                    },
                ),
                shape = RoundedCornerShape(RecallRadii.small),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.separator,
                    focusedContainerColor = palette.surfaceElevated.copy(alpha = 0.65f),
                    unfocusedContainerColor = palette.surfaceElevated.copy(alpha = 0.45f),
                ),
                modifier = Modifier.weight(1f),
            )
            RecallGlassIconButton(
                icon = Icons.Rounded.Add,
                contentDescription = "Add duration step",
                tint = palette.accent,
                enabled = (IntervalFormatter.parseShort(newStepInput) ?: 0.0) > 0.0,
                onClick = {
                    appendStep(newStepInput)
                    newStepInput = ""
                },
            )
        }

        Text(
            text = "Tap a chip to remove it, or add steps like \"1m 15m\". Plain numbers are minutes.",
            style = RecallTypography.caption,
            color = palette.textTertiary,
        )
    }
}

private fun initialFieldTexts(scheduler: Scheduler, config: SchedulerConfig): Map<String, String> {
    val defaults = scheduler.defaultConfig
    val map = LinkedHashMap<String, String>()
    for (field in scheduler.configSchema.fields) {
        map[field.key] = when (field.kind) {
            is SchedulerConfigField.Kind.Number -> {
                val value = config.values[field.key] ?: defaults.values[field.key] ?: 0.0
                formatNumber(value)
            }

            SchedulerConfigField.Kind.Duration -> {
                val value = config.values[field.key] ?: defaults.values[field.key] ?: 60.0
                formatExactDuration(value)
            }

            SchedulerConfigField.Kind.DurationList -> {
                val list = config.list(field.key, defaults.intervals[field.key] ?: listOf(60.0))
                list.joinToString(" ") { formatExactDuration(it) }
            }
        }
    }
    return map
}

private fun validateConfig(
    schemaFields: List<SchedulerConfigField>,
    initial: SchedulerConfig,
    texts: Map<String, String>,
): Result<SchedulerConfig> {
    val values = initial.values.toMutableMap()
    val intervals = initial.intervals.toMutableMap()

    for (field in schemaFields) {
        val raw = texts[field.key].orEmpty()
        when (val kind = field.kind) {
            is SchedulerConfigField.Kind.Number -> {
                val parsed = parseNumber(raw)
                    ?: return Result.failure(IllegalArgumentException("\"${field.displayName}\" must be a number."))
                if (!parsed.isFinite() || parsed < kind.min || parsed > kind.max) {
                    return Result.failure(
                        IllegalArgumentException(
                            "\"${field.displayName}\" must be between ${formatNumber(kind.min)} and ${formatNumber(kind.max)}.",
                        ),
                    )
                }
                values[field.key] = parsed
            }

            SchedulerConfigField.Kind.Duration -> {
                val seconds = IntervalFormatter.parseShort(raw)
                if (seconds == null || !seconds.isFinite() || seconds <= 0.0) {
                    return Result.failure(
                        IllegalArgumentException("\"${field.displayName}\" must be a duration like \"10m\" or \"4d\"."),
                    )
                }
                values[field.key] = seconds
            }

            SchedulerConfigField.Kind.DurationList -> {
                val parts = raw.split(' ', ',').map { it.trim() }.filter { it.isNotEmpty() }
                val seconds = parts.mapNotNull(IntervalFormatter::parseShort)
                if (parts.isEmpty() || seconds.size != parts.size || seconds.any { !it.isFinite() || it <= 0.0 }) {
                    return Result.failure(
                        IllegalArgumentException("\"${field.displayName}\" needs at least one step like \"1m 15m\"."),
                    )
                }
                intervals[field.key] = seconds
            }
        }
    }

    return Result.success(SchedulerConfig(values = values, intervals = intervals))
}

internal fun formatExactDuration(seconds: Double): String {
    val whole = round(seconds).toLong().coerceAtLeast(1L)
    val units = listOf("d" to 86_400L, "h" to 3_600L, "m" to 60L)
    for ((suffix, size) in units) {
        if (whole >= size && whole % size == 0L) {
            return "${whole / size}$suffix"
        }
    }
    return "${whole}s"
}

private fun formatNumber(value: Double): String {
    val rounded = round(value)
    return if (abs(value - rounded) < 1e-6) {
        rounded.toLong().toString()
    } else {
        String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
    }
}

private fun parseNumber(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()

private fun snapToStep(value: Double, min: Double, step: Double): Double {
    if (step <= 0.0) return value
    val steps = round((value - min) / step)
    return min + steps * step
}
