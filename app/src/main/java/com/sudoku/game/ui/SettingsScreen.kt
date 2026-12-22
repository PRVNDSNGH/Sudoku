@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.sudoku.game.ui

import java.time.format.FormatStyle
import java.time.format.DateTimeFormatter
import java.time.LocalTime
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.TimeInput
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.os.Build
import android.Manifest
import com.sudoku.game.game.Reminders
import com.sudoku.game.game.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sudoku.game.game.GameUiState
import com.sudoku.game.game.GameViewModel
import com.sudoku.game.game.Palette
import com.sudoku.game.game.ThemeMode

@Composable
fun SettingsScreen(state: GameUiState, vm: GameViewModel) {
    val settings = state.settings
    var buying by remember { mutableStateOf<Palette?>(null) }
    Column(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = vm::closeSettings) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Settings", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            CoinCount(state.coins)
        }
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Section("Appearance") {
                Text("Colours", style = MaterialTheme.typography.bodyLarge)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 12.dp)) {
                    Palette.entries.forEach { p ->
                        PaletteSwatch(p, isDark(settings.copy(palette = p)), settings.palette == p, state.owns(p)) {
                            if (state.owns(p)) vm.choosePalette(p) else buying = p
                        }
                    }
                }
                Text("Theme", style = MaterialTheme.typography.bodyLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    ThemeMode.entries.forEachIndexed { i, mode ->
                        SegmentedButton(
                            selected = settings.themeMode == mode,
                            onClick = { vm.updateSettings { it.copy(themeMode = mode) } },
                            shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                        ) { Text(mode.label) }
                    }
                }
                if (settings.palette == Palette.AMOLED || settings.palette == Palette.PAPER) {
                    Text(
                        "${settings.palette.label} looks the same day and night.",
                        Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                SwitchRow("Show timer", settings.showTimer) { v -> vm.updateSettings { it.copy(showTimer = v) } }
            }
            LocalPlayGames.current?.let { games -> Section("Google Play Games") { PlayGamesSettings(state, games) } }
            Section("Sound and vibration") {
                SwitchRow("Sound effects", settings.sound) { v -> vm.updateSettings { it.copy(sound = v) } }
                SwitchRow("Vibration", settings.haptics) { v -> vm.updateSettings { it.copy(haptics = v) } }
            }
            Section("Reminders") { ReminderSettings(settings, vm) }
            Section("Gameplay") {
                SwitchRow("Limit mistakes to 3", settings.mistakeLimit) { v -> vm.updateSettings { it.copy(mistakeLimit = v) } }
                SwitchRow("Mark wrong numbers", settings.showWrong) { v -> vm.updateSettings { it.copy(showWrong = v) } }
                SwitchRow("Highlight row, column and box", settings.highlightPeers) { v -> vm.updateSettings { it.copy(highlightPeers = v) } }
                SwitchRow("Highlight matching numbers", settings.highlightSame) { v -> vm.updateSettings { it.copy(highlightSame = v) } }
                SwitchRow("Auto-remove pencil notes", settings.autoRemoveNotes) { v -> vm.updateSettings { it.copy(autoRemoveNotes = v) } }
            }
        }
    }

    buying?.let { p ->
        val short = p.cost - state.coins
        AlertDialog(
            onDismissRequest = { buying = null },
            title = { Text("Unlock ${p.label}?") },
            text = {
                Text(
                    if (short > 0) "It costs ${p.cost} coins. You need $short more. Finish puzzles and missions to earn them."
                    else "It costs ${p.cost} of your ${state.coins} coins.",
                )
            },
            confirmButton = {
                TextButton(enabled = short <= 0, onClick = { buying = null; vm.choosePalette(p) }) { Text("Unlock") }
            },
            dismissButton = { TextButton(onClick = { buying = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PaletteSwatch(p: Palette, dark: Boolean, selected: Boolean, owned: Boolean, onClick: () -> Unit) {
    val scheme = paletteColors(p, dark)
    val outline = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Column(
        Modifier.widthIn(min = 68.dp).selectable(selected, role = Role.RadioButton, onClick = onClick).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(scheme.background).border(if (selected) 3.dp else 1.dp, outline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(24.dp).clip(CircleShape).background(scheme.primary), contentAlignment = Alignment.Center) {
                if (!owned) Icon(Icons.Filled.Lock, contentDescription = "Locked", tint = scheme.onPrimary, modifier = Modifier.size(14.dp))
            }
        }
        Text(p.label, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1)
        if (!owned) {
            Text("${p.cost} coins", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
        )
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(2.dp),
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) { content() }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** Asks for notification permission the first time a reminder is switched on. */
@Composable
private fun ReminderSettings(settings: Settings, vm: GameViewModel) {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<((Settings) -> Settings)?>(null) }
    var refused by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refused = !granted
        if (granted) pending?.let(vm::updateSettings)
        pending = null
    }
    fun change(on: Boolean, update: (Settings) -> Settings) {
        if (!on || Reminders.canNotify(context)) {
            refused = false
            vm.updateSettings(update)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pending = update
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    SwitchRow("Daily challenge", settings.dailyReminder) { on -> change(on) { it.copy(dailyReminder = on) } }
    if (settings.dailyReminder) TimeRow(settings.dailyReminderAt) { at -> vm.updateSettings { it.copy(dailyReminderAt = at) } }
    SwitchRow("Streak at risk", settings.streakReminder) { on -> change(on) { it.copy(streakReminder = on) } }
    if (settings.streakReminder) TimeRow(settings.streakReminderAt) { at -> vm.updateSettings { it.copy(streakReminderAt = at) } }
    Text(
        if (refused) "Allow notifications for Sudoku in your phone's settings to get reminders."
        else "You are only reminded when the challenge or your streak still needs you.",
        Modifier.padding(bottom = 6.dp),
        style = MaterialTheme.typography.bodySmall,
        color = if (refused) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun TimeRow(minutes: Int, onChange: (Int) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    val format = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Time", Modifier.weight(1f).padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = { editing = true }) { Text(LocalTime.of(minutes / 60, minutes % 60).format(format)) }
    }
    if (editing) {
        val picker = rememberTimePickerState(minutes / 60, minutes % 60)
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Reminder time") },
            text = { TimeInput(picker) },
            confirmButton = {
                TextButton(onClick = { editing = false; onChange(picker.hour * 60 + picker.minute) }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } },
        )
    }
}
