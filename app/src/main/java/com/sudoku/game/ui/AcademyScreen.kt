package com.sudoku.game.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sudoku.game.R
import com.sudoku.game.game.Cell
import com.sudoku.game.game.GameUiState
import com.sudoku.game.game.GameViewModel
import com.sudoku.game.game.Layout
import com.sudoku.game.game.StepFinder
import com.sudoku.game.game.Technique

/** Techniques that have a lesson. Cages only exist in Killer, which explains them itself. */
internal val LESSONS: List<Technique> = Technique.entries - Technique.CAGE

private val CHAPTERS = listOf(
    "Beginner" to Technique.LAST_CELL..Technique.NAKED_SINGLE,
    "Intermediate" to Technique.LOCKED..Technique.HIDDEN_PAIR,
    "Advanced" to Technique.NAKED_TRIPLE..Technique.NAKED_QUAD,
    "Expert" to Technique.XYZ_WING..Technique.COLOURING,
)

/** A position where the technique works. The first of each lesson is the worked example. */
internal class Exercise(val cells: List<Cell>, technique: Technique) {
    val steps = StepFinder(
        Layout.STANDARD, IntArray(81) { cells[it].value }, IntArray(81) { cells[it].notes },
    ).all(technique).toList()
}

/** Reads the positions in res/raw/lessons.txt: the technique, 81 numbers, then the notes of each cell as three hex digits. */
internal fun loadExercises(text: String): Map<Technique, List<Exercise>> = text.lines().filter { it.isNotBlank() }.map { line ->
    val (name, data) = line.trim().split(" ")
    val technique = Technique.valueOf(name)
    technique to Exercise(
        List(81) { i -> Cell(data[i].digitToInt(), given = data[i] != '0', notes = data.substring(81 + i * 3, 84 + i * 3).toInt(16)) }, technique,
    )
}.groupBy({ it.first }, { it.second })

@Composable
internal fun AcademyScreen(state: GameUiState, vm: GameViewModel) {
    val lesson = state.lesson
    val context = LocalContext.current
    val exercises = remember { loadExercises(context.resources.openRawResource(R.raw.lessons).bufferedReader().use { it.readText() }) }
    Column(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = vm::closeAcademy) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(lesson?.label ?: "Academy", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        if (lesson == null) LessonList(state.lessonsDone, vm::openLesson) else Lesson(lesson, exercises.getValue(lesson), vm)
    }
}

@Composable
private fun LessonList(done: Set<Technique>, onOpen: (Technique) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for ((title, range) in CHAPTERS) {
            Text(title.uppercase(), Modifier.padding(start = 4.dp, top = 8.dp), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            LESSONS.filter { it in range }.forEach { t ->
                Card(
                    onClick = { onOpen(t) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    elevation = CardDefaults.cardElevation(2.dp),
                ) {
                    Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(t.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        if (t in done) Icon(Icons.Filled.CheckCircle, contentDescription = "Done", tint = difficultyColor(1))
                    }
                }
            }
        }
    }
}

/** A worked example, then positions where the player has to find the step. */
@Composable
private fun Lesson(technique: Technique, exercises: List<Exercise>, vm: GameViewModel) {
    val colors = MaterialTheme.colorScheme
    var page by rememberSaveable(technique) { mutableIntStateOf(0) }
    var selected by rememberSaveable(technique, page) { mutableIntStateOf(-1) }
    var solved by rememberSaveable(technique, page) { mutableStateOf(false) }
    var revealed by rememberSaveable(technique, page) { mutableStateOf(false) }
    var tried by rememberSaveable(technique, page) { mutableStateOf("") }
    val exercise = exercises[page]
    val example = page == 0
    val places = exercise.steps.first().place != null
    // After a right answer, explain the step the player actually found.
    var found by rememberSaveable(technique, page) { mutableIntStateOf(0) }
    val step = exercise.steps[found]
    val explain = example || solved || revealed
    val targets = step.answers.map { it.first }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        Text(
            when {
                example -> technique.summary
                places -> "Practice $page of ${exercises.size - 1}. Tap a cell this technique fills, then its number."
                else -> "Practice $page of ${exercises.size - 1}. Tap a cell that loses a note, then the number to remove."
            },
            Modifier.padding(bottom = 10.dp), style = MaterialTheme.typography.bodyLarge,
        )
        Board(
            Layout.STANDARD, exercise.cells, Modifier.fillMaxWidth().aspectRatio(1f),
            background = { i ->
                when {
                    explain && i in targets -> colors.primary.copy(alpha = 0.40f)
                    explain && i in step.evidence -> Gold.copy(alpha = 0.40f)
                    !explain && i == selected -> colors.primary.copy(alpha = 0.40f)
                    else -> Color.Transparent
                }
            },
            onSelect = if (explain) null else { i -> selected = i; tried = "" },
        )
        if (explain) {
            if (solved) Text("Correct!", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.primary)
            Text(step.text, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyLarge)
            Text(
                removalText(Layout.STANDARD, step) ?: step.place!!.let { (i, n) -> "So $n goes in ${Layout.STANDARD.cellName(i)}." },
                Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
            )
            val last = page == exercises.lastIndex
            Button(
                onClick = {
                    if (last) {
                        vm.lessonDone(technique)
                        vm.closeAcademy()
                    } else {
                        page++
                    }
                },
                Modifier.fillMaxWidth().padding(top = 12.dp),
            ) { Text(if (example) "Practise it" else if (last) "Finish lesson" else "Next") }
        } else {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                for (n in 1..9) NumberKey(n, colors.primary, true) {
                    if (selected < 0) {
                        tried = "Tap a cell first."
                    } else {
                        val hit = exercise.steps.indexOfFirst { s -> (selected to n) in s.answers }
                        if (hit >= 0) { found = hit; solved = true } else tried = "This technique does not settle $n there. Try another cell or number."
                    }
                }
            }
            if (tried.isNotEmpty()) Text(tried, style = MaterialTheme.typography.bodyMedium, color = colors.error)
            TextButton(onClick = { revealed = true }) { Text("Show me") }
        }
    }
}
