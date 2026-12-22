package com.sudoku.game.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sudoku.game.game.GameUiState
import com.sudoku.game.game.Period
import com.sudoku.game.game.activity
import com.sudoku.game.game.monthlyTrend
import com.sudoku.game.game.weekStart
import com.sudoku.game.game.weeklyTrend
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val DAY = DateTimeFormatter.ofPattern("d MMM")
private val MONTH = DateTimeFormatter.ofPattern("MMM")
private val LONG_MONTH = DateTimeFormatter.ofPattern("MMMM yyyy")

/** Three small charts, one measure each, over the same weeks or months. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun ProgressCharts(state: GameUiState) {
    var monthly by rememberSaveable { mutableStateOf(false) }
    val periods = remember(state.history, state.today, monthly) {
        if (monthly) monthlyTrend(state.history, state.today) else weeklyTrend(state.history, state.today)
    }
    val axis = { p: Period -> p.start.format(if (monthly) MONTH else DAY) }
    val name = { p: Period -> if (monthly) p.start.format(LONG_MONTH) else "Week of ${p.start.format(DAY)}" }
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        listOf(false to "Weeks", true to "Months").forEachIndexed { i, (value, label) ->
            SegmentedButton(selected = monthly == value, onClick = { monthly = value }, shape = SegmentedButtonDefaults.itemShape(i, 2)) {
                Text(label)
            }
        }
    }
    BarChart("Puzzles finished", periods, axis, name, { it.won.toFloat() }) { "${it.won}" }
    BarChart("Average time", periods, axis, name, { it.averageSeconds?.toFloat() }) { formatTime(it.averageSeconds ?: 0) }
    BarChart("Accuracy", periods, axis, name, { it.accuracy?.toFloat() }, max = 100f) { "${it.accuracy}%" }
}

/** One bar per period. The latest is selected at first; tapping a bar shows its value in the header. */
@Composable
private fun BarChart(
    title: String,
    periods: List<Period>,
    axis: (Period) -> String,
    name: (Period) -> String,
    value: (Period) -> Float?,
    max: Float? = null,
    text: (Period) -> String,
) {
    val colors = MaterialTheme.colorScheme
    var selected by remember(periods) { mutableIntStateOf(periods.lastIndex) }
    val top = (max ?: periods.maxOf { value(it) ?: 0f }).coerceAtLeast(1f)
    ChartCard {
        Text(title, style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant)
        val current = periods[selected]
        Text(
            if (value(current) == null) "No games" else text(current),
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
        )
        Text(name(current), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().padding(top = 12.dp).height(110.dp)) {
            periods.forEachIndexed { i, p ->
                val v = value(p)
                val label = "${name(p)}: " + if (v == null) "no games" else text(p)
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .clickable(remember { MutableInteractionSource() }, indication = null) { selected = i }
                        .clearAndSetSemantics { contentDescription = "$title, $label" },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    if (v != null && v > 0) {
                        Box(
                            Modifier.padding(horizontal = 3.dp).widthIn(max = 24.dp).fillMaxWidth().fillMaxHeight((v / top).coerceIn(0.03f, 1f))
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(if (i == selected) colors.primary else colors.primary.copy(alpha = 0.45f)),
                        )
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.outlineVariant))
        // Labels under the first and last bar are enough to read the range.
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            for (p in listOf(periods.first(), periods.last())) {
                Text(axis(p), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

private const val HEATMAP_WEEKS = 16

/** One square per day, a column per week from Monday to Sunday. Darker means more puzzles. */
@Composable
internal fun ActivityHeatmap(state: GameUiState) {
    val colors = MaterialTheme.colorScheme
    val counts = remember(state.history) { activity(state.history) }
    var selected by remember(state.today) { mutableLongStateOf(state.today) }
    val first = weekStart(state.today) - (HEATMAP_WEEKS - 1) * 7L
    val shade = { n: Int ->
        val alpha = when (n) { 0 -> 0f; 1 -> 0.35f; 2 -> 0.6f; 3 -> 0.8f; else -> 1f }
        if (n == 0) colors.surfaceVariant else colors.primary.copy(alpha = alpha).compositeOver(colors.surface)
    }
    val puzzles = { n: Int -> if (n == 1) "1 puzzle" else "$n puzzles" }
    ChartCard {
        Text("Daily activity", style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant)
        Text(
            "${LocalDate.ofEpochDay(selected).format(DAY)}: ${puzzles(counts[selected] ?: 0)}",
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
        )
        Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            for (week in 0 until HEATMAP_WEEKS) {
                Column(Modifier.weight(1f)) {
                    for (weekday in 0..6) {
                        val day = first + week * 7 + weekday
                        val n = counts[day] ?: 0
                        val square = Modifier.fillMaxWidth().aspectRatio(1f)
                        if (day > state.today) {
                            Spacer(square)
                        } else {
                            Box(
                                square
                                    .clickable(remember { MutableInteractionSource() }, indication = null) { selected = day }
                                    .clearAndSetSemantics { contentDescription = "${LocalDate.ofEpochDay(day).format(DAY)}: ${puzzles(n)}" }
                                    .padding(1.dp).clip(RoundedCornerShape(3.dp)).background(shade(n))
                                    .then(if (day == selected) Modifier.border(2.dp, colors.onSurface, RoundedCornerShape(3.dp)) else Modifier),
                            )
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Since ${LocalDate.ofEpochDay(first).format(DAY)}", Modifier.weight(1f),
                style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
            )
            Text("0 ", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            for (n in 0..4) Box(Modifier.padding(1.dp).size(12.dp).clip(RoundedCornerShape(3.dp)).background(shade(n)))
            Text(" 4+", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun ChartCard(content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(2.dp),
    ) { Column(Modifier.padding(16.dp)) { content() } }
}
