package com.sudoku.game.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.sudoku.game.game.Cell
import com.sudoku.game.game.Layout

/** Draws any board: the grid, Killer cages, shaded diagonals, numbers and notes. Notes of [highlight] stand out. */
@Composable
internal fun Board(
    layout: Layout,
    cells: List<Cell>,
    modifier: Modifier,
    background: (Int) -> Color,
    wrong: (Int) -> Boolean = { false },
    highlight: Int = 0,
    onSelect: ((Int) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val thick = colors.onSurface
    val thin = colors.outlineVariant
    val size = layout.size
    val sums = layout.cages.associate { it.cells.min() to it.sum }
    val complete = remember(cells, layout) { completeCells(layout, cells) }

    BoxWithConstraints(
        modifier
            .background(colors.surface)
            .border(2.dp, thick)
            .drawWithContent { // cages go under the sums, grid lines over everything
                drawCages(layout, this.size.width / size, colors.onSurfaceVariant)
                drawContent()
                val step = this.size.width / size
                for (i in 1 until size) {
                    val p = i * step
                    fun line(isBox: Boolean, from: Offset, to: Offset) =
                        drawLine(if (isBox) thick else thin, from, to, (if (isBox) 2.dp else 1.dp).toPx())
                    line(i % layout.boxCols == 0, Offset(p, 0f), Offset(p, this.size.height))
                    line(i % layout.boxRows == 0, Offset(0f, p), Offset(this.size.width, p))
                }
            },
    ) {
        val cellSize = maxWidth / size
        val density = LocalDensity.current
        val valueSize = with(density) { (cellSize * 0.58f).toSp() }
        val noteSize = with(density) { (cellSize * if (sums.isEmpty()) 0.24f else 0.19f).toSp() }
        val sumSize = with(density) { (cellSize * 0.21f).toSp() }

        Column(Modifier.fillMaxSize()) {
            for (r in 0 until size) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    for (c in 0 until size) {
                        val i = r * size + c
                        val cell = cells[i]
                        val tap = if (onSelect == null) Modifier else Modifier.clickable { onSelect(i) }
                        val shade = layout.diagonal && layout.diagonals.any { i in it.cells }
                        val fill by animateColorAsState(background(i), tween(160), label = "fill")
                        val isWrong = wrong(i)
                        val pop = remember { Animatable(1f) }
                        val shake = remember { Animatable(0f) }
                        val flash = remember { Animatable(0f) }
                        var seenValue by remember { mutableStateOf(cell.value) }
                        var wasWrong by remember { mutableStateOf(isWrong) }
                        var wasComplete by remember { mutableStateOf(i in complete) }
                        LaunchedEffect(cell.value) {
                            if (cell.value != 0 && cell.value != seenValue && !cell.given) {
                                pop.snapTo(0.4f)
                                pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
                            }
                            seenValue = cell.value
                        }
                        LaunchedEffect(isWrong) {
                            if (isWrong && !wasWrong) {
                                for (x in listOf(-1f, 1f, -0.6f, 0.6f, 0f)) shake.animateTo(x, tween(45))
                            }
                            wasWrong = isWrong
                        }
                        val done = i in complete
                        LaunchedEffect(done) {
                            if (done && !wasComplete) {
                                delay(((r + c) * 35).toLong()) // a ripple across the finished row, column or box
                                flash.animateTo(1f, tween(140))
                                flash.animateTo(0f, tween(420))
                            }
                            wasComplete = done
                        }
                        Box(
                            Modifier.weight(1f).fillMaxHeight()
                                .graphicsLayer {
                                    val f = flash.value
                                    scaleX = 1f + 0.12f * f
                                    scaleY = 1f + 0.12f * f
                                    translationX = shake.value * 4.dp.toPx()
                                }
                                .background(if (shade) colors.onSurface.copy(alpha = 0.09f) else Color.Transparent)
                                .background(fill)
                                .drawBehind { drawRect(Gold, alpha = 0.55f * flash.value) }
                                .then(tap),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (cell.value != 0) {
                                Text(
                                    cell.value.toString(),
                                    Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = pop.value.coerceIn(0f, 1f) },
                                    fontSize = valueSize,
                                    lineHeight = valueSize,
                                    fontWeight = if (cell.given) FontWeight.SemiBold else FontWeight.Normal,
                                    color = when {
                                        cell.given -> colors.onSurface
                                        isWrong -> colors.error
                                        else -> colors.primary
                                    },
                                )
                            } else if (cell.notes != 0) {
                                NotesGrid(cell.notes, noteSize, highlight, if (sums.isEmpty()) Modifier.padding(1.dp) else Modifier.padding(cellSize * 0.11f, cellSize * 0.23f, cellSize * 0.11f, cellSize * 0.09f))
                            }
                            sums[i]?.let {
                                Text(
                                    "$it", Modifier.align(Alignment.TopStart).padding(start = 1.dp, top = 1.dp).background(colors.surface).padding(horizontal = 1.dp),
                                    fontSize = sumSize, lineHeight = sumSize, fontWeight = FontWeight.Bold, color = colors.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A dashed outline just inside the edges of each cage. */
private fun DrawScope.drawCages(layout: Layout, step: Float, color: Color) {
    val inset = 3.dp.toPx()
    val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
    for (cage in layout.cages) for (i in cage.cells) {
        val r = layout.row(i)
        val c = layout.col(i)
        fun inside(dr: Int, dc: Int) = r + dr in 0 until layout.size && c + dc in 0 until layout.size && (r + dr) * layout.size + c + dc in cage.cells
        val left = c * step + if (inside(0, -1)) 0f else inset
        val right = (c + 1) * step - if (inside(0, 1)) 0f else inset
        val top = r * step + if (inside(-1, 0)) 0f else inset
        val bottom = (r + 1) * step - if (inside(1, 0)) 0f else inset
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color, Offset(x1, y1), Offset(x2, y2), 1.dp.toPx(), pathEffect = dash)
        if (!inside(-1, 0)) line(left, top, right, top)
        if (!inside(1, 0)) line(left, bottom, right, bottom)
        if (!inside(0, -1)) line(left, top, left, bottom)
        if (!inside(0, 1)) line(right, top, right, bottom)
    }
}

@Composable
private fun NotesGrid(notes: Int, size: TextUnit, highlight: Int, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxSize()) {
        for (r in 0..2) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                for (c in 0..2) {
                    val n = r * 3 + c + 1
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        if ((notes and (1 shl n)) != 0) {
                            Text(
                                n.toString(),
                                fontSize = size,
                                lineHeight = size,
                                color = if (n == highlight) colors.primary else colors.onSurfaceVariant,
                                fontWeight = if (n == highlight) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Cells whose row, column or box is completely filled with different numbers. */
private fun completeCells(layout: Layout, cells: List<Cell>): Set<Int> {
    val n = layout.size
    val out = HashSet<Int>()
    fun check(unit: List<Int>) {
        val seen = HashSet<Int>()
        if (unit.all { cells[it].value != 0 && seen.add(cells[it].value) }) out.addAll(unit)
    }
    for (a in 0 until n) {
        check(List(n) { a * n + it })
        check(List(n) { it * n + a })
    }
    for (br in 0 until n step layout.boxRows) for (bc in 0 until n step layout.boxCols) {
        check(buildList { for (r in br until br + layout.boxRows) for (c in bc until bc + layout.boxCols) add(r * n + c) })
    }
    return out
}
