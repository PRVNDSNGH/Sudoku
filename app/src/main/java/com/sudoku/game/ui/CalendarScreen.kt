package com.sudoku.game.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sudoku.game.game.DailyStatus
import com.sudoku.game.game.GameUiState
import com.sudoku.game.game.GameViewModel
import com.sudoku.game.game.bestDayStreak
import com.sudoku.game.game.completedDailies
import com.sudoku.game.game.currentDayStreak
import com.sudoku.game.game.dailyDifficulty
import com.sudoku.game.game.dailyStatus
import com.sudoku.game.game.streakDays
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import java.util.Locale

private val DoneColor = Color(0xFF2E7D32)

@Composable
fun CalendarScreen(state: GameUiState, vm: GameViewModel) {
    val colors = MaterialTheme.colorScheme
    val completed = remember(state.history) { completedDailies(state.history) }
    val days = remember(state.history) { streakDays(state.history) }
    val thisMonth = YearMonth.from(LocalDate.ofEpochDay(state.today))
    val firstMonth = YearMonth.from(LocalDate.ofEpochDay(state.dailySince))
    val monthsAvailable = ChronoUnit.MONTHS.between(firstMonth, thisMonth).toInt().coerceAtLeast(0)
    var monthsBack by rememberSaveable { mutableIntStateOf(0) }
    val month = thisMonth.minusMonths(monthsBack.toLong())

    Column(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = vm::closeCalendar) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Daily challenges", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StreakCard("Day streak", currentDayStreak(days, state.today), Modifier.weight(1f))
                StreakCard("Best streak", bestDayStreak(days), Modifier.weight(1f))
            }
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                elevation = CardDefaults.cardElevation(2.dp),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { monthsBack++ }, enabled = monthsBack < monthsAvailable) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
                        }
                        Text(
                            month.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        IconButton(onClick = { monthsBack-- }, enabled = monthsBack > 0) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
                        }
                    }
                    MonthGrid(month) { date ->
                        DayCell(date, dailyStatus(date.toEpochDay(), state.today, state.dailySince, completed))
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = DoneColor, modifier = Modifier.size(18.dp))
                Text(" Completed", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.width(20.dp))
                Icon(Icons.Filled.Close, contentDescription = null, tint = colors.error, modifier = Modifier.size(18.dp))
                Text(" Missed", style = MaterialTheme.typography.bodyMedium)
            }
            if (state.today !in completed) {
                Button(
                    onClick = vm::playDaily,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    shape = RoundedCornerShape(18.dp),
                ) { Text("Play today's challenge  ·  ${dailyDifficulty(state.today).label}") }
            }
            Text(
                "Finish any puzzle to keep your day streak going.",
                Modifier.fillMaxWidth().padding(bottom = 16.dp),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun StreakCard(label: String, count: Int, modifier: Modifier) {
    Card(
        modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(2.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(dayCount(count), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Lays a month out in weeks that start on the day the phone's language uses. */
@Composable
private fun MonthGrid(month: YearMonth, day: @Composable (LocalDate) -> Unit) {
    val locale = Locale.getDefault()
    val firstWeekday = WeekFields.of(locale).firstDayOfWeek
    val blanks = Math.floorMod(month.atDay(1).dayOfWeek.value - firstWeekday.value, 7)
    Row(Modifier.fillMaxWidth()) {
        for (i in 0L..6L) {
            Text(
                firstWeekday.plus(i).getDisplayName(TextStyle.NARROW, locale),
                Modifier.weight(1f).clearAndSetSemantics {},
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
    for (week in 0 until (blanks + month.lengthOfMonth() + 6) / 7) {
        Row(Modifier.fillMaxWidth()) {
            for (column in 0..6) {
                val number = week * 7 + column - blanks + 1
                Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp)) {
                    if (number in 1..month.lengthOfMonth()) day(month.atDay(number))
                }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, status: DailyStatus) {
    val colors = MaterialTheme.colorScheme
    val description = date.format(DateTimeFormatter.ofPattern("d MMMM")) + when (status) {
        DailyStatus.COMPLETED -> ", completed"
        DailyStatus.MISSED -> ", missed"
        DailyStatus.TODAY -> ", today, not completed yet"
        DailyStatus.UPCOMING, DailyStatus.BEFORE_START -> ""
    }
    val shape = when (status) {
        DailyStatus.COMPLETED -> Modifier.background(DoneColor)
        DailyStatus.MISSED -> Modifier.background(colors.error.copy(alpha = 0.12f))
        DailyStatus.TODAY -> Modifier.border(2.dp, colors.primary, CircleShape)
        else -> Modifier
    }
    Column(
        Modifier.fillMaxSize().clip(CircleShape).then(shape).clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            date.dayOfMonth.toString(),
            style = MaterialTheme.typography.labelLarge,
            color = when (status) {
                DailyStatus.COMPLETED -> Color.White
                DailyStatus.TODAY -> colors.primary
                DailyStatus.MISSED -> colors.onSurface
                else -> colors.onSurfaceVariant.copy(alpha = 0.6f)
            },
        )
        when (status) {
            DailyStatus.COMPLETED -> Icon(Icons.Filled.Check, null, Modifier.size(12.dp), tint = Color.White)
            DailyStatus.MISSED -> Icon(Icons.Filled.Close, null, Modifier.size(12.dp), tint = colors.error)
            else -> Unit
        }
    }
}

internal fun dayCount(n: Int) = if (n == 1) "1 day" else "$n days"
