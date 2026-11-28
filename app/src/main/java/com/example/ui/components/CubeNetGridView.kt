package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.model.ArrowPiece
import com.example.game.model.CubeCell
import com.example.game.model.CubeFaceGrid
import com.example.game.model.CubeTopology
import com.example.game.model.FaceId
import com.example.game.model.LocalDir
import com.example.game.viewmodel.GameUiState
import com.example.ui.theme.ArrowEnamelPalette
import com.example.ui.theme.HeartFullColor
import com.example.ui.theme.HintGlowColor
import kotlin.math.floor
import kotlin.math.pow

/**
 * Unfolded 6-face Compose Cube Net displaying six distinct interactive [CubeFaceGridContainer]
 * boards (TOP, LEFT, FRONT, RIGHT, BACK, BOTTOM) where every cell and arrow can be inspected,
 * tapped, and animated off the grid in sync with the 3D cube state.
 */
@Composable
fun CubeNetGridView(
    state: GameUiState,
    darkTheme: Boolean,
    onArrowTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var frameNanos by remember { mutableLongStateOf(System.nanoTime()) }

    LaunchedEffect(state.launchingArrows.isNotEmpty(), state.blockedFeedback != null) {
        if (state.launchingArrows.isEmpty() && state.blockedFeedback == null) return@LaunchedEffect
        while (true) {
            withFrameNanos { frameNanos = it }
        }
    }

    val cubeModel = state.cubeModel

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("cube_net_6face_view"),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Row 1: TOP face centered above FRONT
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Spacer(modifier = Modifier.weight(1f))
            CubeFaceGridContainer(
                faceGrid = cubeModel.faceGrid(FaceId.TOP),
                state = state,
                darkTheme = darkTheme,
                nowNanos = frameNanos,
                onArrowTap = onArrowTap,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Row 2: LEFT • FRONT • RIGHT • BACK
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (face in listOf(FaceId.LEFT, FaceId.FRONT, FaceId.RIGHT, FaceId.BACK)) {
                CubeFaceGridContainer(
                    faceGrid = cubeModel.faceGrid(face),
                    state = state,
                    darkTheme = darkTheme,
                    nowNanos = frameNanos,
                    onArrowTap = onArrowTap,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Row 3: BOTTOM face aligned beneath FRONT
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Spacer(modifier = Modifier.weight(1f))
            CubeFaceGridContainer(
                faceGrid = cubeModel.faceGrid(FaceId.BOTTOM),
                state = state,
                darkTheme = darkTheme,
                nowNanos = frameNanos,
                onArrowTap = onArrowTap,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

/**
 * Individual Compose grid container for one of the 6 distinct faces of the 3D cube.
 */
@Composable
fun CubeFaceGridContainer(
    faceGrid: CubeFaceGrid,
    state: GameUiState,
    darkTheme: Boolean,
    nowNanos: Long,
    onArrowTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val gridSize = faceGrid.gridSize
    val face = faceGrid.face
    val faceBg = if (darkTheme) Color(0xFF1F2739) else Color(0xFFFFFDF9)
    val borderColor = if (darkTheme) Color(0xFF3E4B68) else Color(0xFFD5CFC4)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = face.label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(2.dp))
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .testTag("face_grid_${face.name.lowercase()}"),
            shape = RoundedCornerShape(12.dp),
            color = faceBg,
            border = BorderStroke(1.2.dp, borderColor),
            shadowElevation = 2.dp
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(5.dp)
                        .pointerInput(faceGrid, gridSize) {
                            detectTapGestures { offset ->
                                val cellW = size.width / gridSize.toFloat()
                                val cellH = size.height / gridSize.toFloat()
                                if (cellW <= 0f || cellH <= 0f) return@detectTapGestures
                                val col = floor(offset.x / cellW).toInt().coerceIn(0, gridSize - 1)
                                val row = floor(offset.y / cellH).toInt().coerceIn(0, gridSize - 1)
                                faceGrid.arrowIdAt(col, row)?.let(onArrowTap)
                            }
                        }
                ) {
                    val cellW = size.width / gridSize
                    val cellH = size.height / gridSize
                    val dotColor = if (darkTheme) Color(0xFF56668A) else Color(0xFFC9C2B8)

                    // 1. Grid dots & fixed [X] obstacles
                    for (r in 0 until gridSize) {
                        for (c in 0 until gridSize) {
                            val cx = (c + 0.5f) * cellW
                            val cy = (r + 0.5f) * cellH
                            if (faceGrid.isObstacleAt(c, r)) {
                                val pad = cellW * 0.14f
                                drawRoundRect(
                                    color = if (darkTheme) Color(0xFF3A445C) else Color(0xFF9EA8B8),
                                    topLeft = Offset(c * cellW + pad, r * cellH + pad),
                                    size = Size(cellW - pad * 2f, cellH - pad * 2f),
                                    cornerRadius = CornerRadius(4f, 4f)
                                )
                            } else {
                                drawCircle(
                                    color = dotColor,
                                    radius = (cellW * 0.08f).coerceIn(1.5f, 3.2f),
                                    center = Offset(cx, cy)
                                )
                            }
                        }
                    }

                    // 2. Render active arrows occupying cells on this face
                    val arrowsOnFace = state.activeArrows.filter { arrow ->
                        arrow.cells.any { it.face == face }
                    }
                    for (arrow in arrowsOnFace) {
                        val isBlocked = state.blockedFeedback?.arrowId == arrow.id
                        val isHinted = state.hintedArrowId == arrow.id
                        drawFaceArrow2D(
                            arrow = arrow,
                            face = face,
                            gridSize = gridSize,
                            cellW = cellW,
                            cellH = cellH,
                            slideOffsetCells = Offset.Zero,
                            alpha = 1f,
                            isBlocked = isBlocked,
                            isHinted = isHinted
                        )
                    }

                    // 3. Render test removal slide-out animation for launching arrows on this face
                    for (anim in state.launchingArrows) {
                        if (anim.arrow.cells.none { it.face == face }) continue
                        val t = ((nowNanos - anim.startTimeNanos).toFloat() / anim.durationNanos).coerceIn(0f, 1f)
                        val eased = t.pow(1.4f)
                        val slideDist = eased * (gridSize + 1.5f)
                        val dir = if (anim.arrow.headCell.face == face) anim.arrow.headDir else LocalDir.UP
                        drawFaceArrow2D(
                            arrow = anim.arrow,
                            face = face,
                            gridSize = gridSize,
                            cellW = cellW,
                            cellH = cellH,
                            slideOffsetCells = Offset(dir.dCol * slideDist, dir.dRow * slideDist),
                            alpha = (1f - t).coerceIn(0f, 1f),
                            isBlocked = false,
                            isHinted = false
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawFaceArrow2D(
    arrow: ArrowPiece,
    face: FaceId,
    gridSize: Int,
    cellW: Float,
    cellH: Float,
    slideOffsetCells: Offset,
    alpha: Float,
    isBlocked: Boolean,
    isHinted: Boolean
) {
    val style = ArrowEnamelPalette[arrow.colorIndex % ArrowEnamelPalette.size]
    val col = (if (isBlocked) HeartFullColor else style.fill).copy(alpha = alpha)
    val strokeW = (cellW * 0.34f).coerceIn(4f, 16f)
    val offX = slideOffsetCells.x * cellW
    val offY = slideOffsetCells.y * cellH

    fun cellPt(c: CubeCell) = Offset((c.col + 0.5f) * cellW + offX, (c.row + 0.5f) * cellH + offY)

    // Draw contiguous segments lying on `face`, extending cleanly to the face edge when connected across faces
    val cells = arrow.cells
    for (i in cells.indices) {
        val c = cells[i]
        if (c.face != face) continue
        val p = cellPt(c)

        if (isHinted) {
            drawCircle(HintGlowColor.copy(alpha = 0.45f * alpha), radius = strokeW * 0.9f, center = p)
        }

        if (i < cells.lastIndex) {
            val next = cells[i + 1]
            val endPt = if (next.face == face) {
                cellPt(next)
            } else {
                val exitDir = localExitDir(c, next, gridSize)
                Offset(p.x + exitDir.dCol * cellW * 0.52f, p.y + exitDir.dRow * cellH * 0.52f)
            }
            drawLine(col, p, endPt, strokeWidth = strokeW, cap = StrokeCap.Round)
        }

        if (i > 0 && cells[i - 1].face != face) {
            val entryDir = localExitDir(c, cells[i - 1], gridSize)
            val edgePt = Offset(p.x + entryDir.dCol * cellW * 0.52f, p.y + entryDir.dRow * cellH * 0.52f)
            drawLine(col, edgePt, p, strokeWidth = strokeW, cap = StrokeCap.Round)
        }
    }

    // Draw arrowhead if head sits on this face
    if (arrow.headCell.face == face) {
        val center = cellPt(arrow.headCell)
        val dx = arrow.headDir.dCol.toFloat()
        val dy = arrow.headDir.dRow.toFloat()
        val px = -dy
        val py = dx

        val tip = Offset(center.x + dx * cellW * 0.42f, center.y + dy * cellH * 0.42f)
        val left = Offset(center.x - dx * cellW * 0.16f + px * cellW * 0.34f, center.y - dy * cellH * 0.16f + py * cellH * 0.34f)
        val right = Offset(center.x - dx * cellW * 0.16f - px * cellW * 0.34f, center.y - dy * cellH * 0.16f - py * cellH * 0.34f)
        val path = Path().apply {
            moveTo(tip.x, tip.y)
            lineTo(left.x, left.y)
            lineTo(right.x, right.y)
            close()
        }
        drawPath(path = path, color = col)
        drawPath(path = path, color = col, style = Stroke(width = 1.5f, join = StrokeJoin.Round))
    }
}

private fun localExitDir(from: CubeCell, to: CubeCell, gridSize: Int): LocalDir {
    for (dir in LocalDir.entries) {
        val (stepped, _) = CubeTopology.step(from, dir, gridSize)
        if (stepped == to) return dir
    }
    return LocalDir.UP
}
