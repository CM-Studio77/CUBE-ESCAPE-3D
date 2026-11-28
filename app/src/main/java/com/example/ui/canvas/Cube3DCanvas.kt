package com.example.ui.canvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.game.math.CubeRotationEngine
import com.example.game.math.Quat
import com.example.game.math.Vec3
import com.example.game.math.intersectRayUnitCube
import com.example.game.model.ArrowPiece
import com.example.game.model.CubeCell
import com.example.game.model.CubeTopology
import com.example.game.model.FaceId
import com.example.game.model.LocalDir
import com.example.game.viewmodel.BlockedFeedback
import com.example.game.viewmodel.CameraCommand
import com.example.game.viewmodel.GameUiState
import com.example.game.viewmodel.LaunchingArrowAnim
import com.example.ui.theme.ArrowEnamelPalette
import com.example.ui.theme.HeartFullColor
import com.example.ui.theme.HintGlowColor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// Tuned architectural perspective: bold 82-86% viewport cube fill with crisp non-distorted proportions
private const val CAMERA_DISTANCE = 5.45f
private const val FOCAL_FACTOR_GAME = 1.54f
private const val FOCAL_FACTOR_PREVIEW = 1.38f
private const val EXTRUSION_HEIGHT = 0.064f
private const val OBSTACLE_HEIGHT = 0.044f
private const val SHADOW_LIFT = 0.003f

private val STUDIO_KEY_LIGHT = Vec3(-0.30f, 0.80f, 0.52f).normalized()
private val BLOCKED_FLASH_RED = Color(0xFFE53935)
private val BLOCKED_FLASH_SIDE = Color(0xFFA01919)

private data class ProjectedPoint(val x: Float, val y: Float, val z: Float, val scale: Float)

@Composable
fun Cube3DCanvas(
    state: GameUiState,
    darkTheme: Boolean,
    contentDesc: String,
    isPreviewMode: Boolean = false,
    onArrowTap: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val latestState by rememberUpdatedState(state)
    val latestOnArrowTap by rememberUpdatedState(onArrowTap)
    val latestPreview by rememberUpdatedState(isPreviewMode)

    val engine = remember { CubeRotationEngine(CubeRotationEngine.DEFAULT_HERO_ORIENTATION) }
    var rotation by remember { mutableStateOf(engine.orientation) }
    var zoom by remember { mutableFloatStateOf(1.0f) }
    var lastHandledCmdId by remember { mutableLongStateOf(-1L) }

    var canvasWidth by remember { mutableFloatStateOf(1f) }
    var canvasHeight by remember { mutableFloatStateOf(1f) }
    var frameNanos by remember { mutableLongStateOf(System.nanoTime()) }

    val touchSlopPx = with(LocalDensity.current) { 11.dp.toPx() }

    LaunchedEffect(state.cameraCommand?.id, isPreviewMode) {
        if (isPreviewMode) return@LaunchedEffect
        val cmd: CameraCommand = state.cameraCommand ?: return@LaunchedEffect
        if (cmd.id != lastHandledCmdId) {
            lastHandledCmdId = cmd.id
            when (cmd) {
                is CameraCommand.Absolute -> {
                    if (cmd.targetRotation == Quat.HERO_VIEW) {
                        engine.resetToHero()
                    } else {
                        engine.animateTo(cmd.targetRotation)
                    }
                }
                is CameraCommand.Flip180 -> {
                    engine.flip180()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        var prevNanos = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (prevNanos == 0L) 0.016f else ((now - prevNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                prevNanos = now
                frameNanos = now
                val elapsedSec = now * 1e-9f

                rotation = when {
                    latestPreview -> engine.stepIdleTurntable(
                        dtSeconds = dt,
                        elapsedSeconds = elapsedSec,
                        yawRadPerSec = 0.44f,
                        pitchWaveRadPerSec = 0.14f,
                        pitchWaveFreq = 0.75f
                    )
                    latestState.isVictory -> engine.stepIdleTurntable(
                        dtSeconds = dt,
                        elapsedSeconds = elapsedSec,
                        yawRadPerSec = 0.85f,
                        pitchWaveRadPerSec = 0.16f,
                        pitchWaveFreq = 1.4f
                    )
                    else -> engine.stepFrame(
                        dtSeconds = dt,
                        allowMomentum = !latestState.isPaused
                    )
                }
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .testTag(if (isPreviewMode) "home_preview_cube" else "cube_3d_canvas")
            .semantics { contentDescription = contentDesc }
            .pointerInput(isPreviewMode) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    engine.beginDrag()

                    val downPos = down.position
                    var totalMove = 0f
                    var multiTouchUsed = false
                    var prevPinchDist = 0f
                    var lastMoveNanos = System.nanoTime()

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        if (pressed.size >= 2 && !latestPreview) {
                            multiTouchUsed = true
                            val p0 = pressed[0].position
                            val p1 = pressed[1].position
                            val dist = hypot(p1.x - p0.x, p1.y - p0.y)
                            if (prevPinchDist > 1f && dist > 1f) {
                                val factor = dist / prevPinchDist
                                zoom = (zoom * factor).coerceIn(0.80f, 1.25f)
                            }
                            prevPinchDist = dist
                            pressed.forEach { if (it.positionChanged()) it.consume() }
                        } else {
                            prevPinchDist = 0f
                            val change = pressed[0]
                            val delta = change.position - change.previousPosition
                            val stepDist = hypot(delta.x, delta.y)
                            totalMove += stepDist

                            if (totalMove > touchSlopPx) {
                                val nowMove = System.nanoTime()
                                val moveDt = ((nowMove - lastMoveNanos) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
                                lastMoveNanos = nowMove
                                engine.applyDragDelta(
                                    dx = delta.x,
                                    dy = delta.y,
                                    viewportMinPx = min(canvasWidth, canvasHeight),
                                    zoom = zoom,
                                    dtSeconds = moveDt
                                )
                                rotation = engine.orientation
                                change.consume()
                            }
                        }
                    }

                    engine.endDrag()

                    if (!latestPreview && !multiTouchUsed && totalMove <= touchSlopPx) {
                        val tappedArrowId = pickArrowAtScreenPoint(
                            tap = downPos,
                            width = canvasWidth,
                            height = canvasHeight,
                            zoom = zoom,
                            rotation = rotation,
                            gridSize = latestState.puzzle.gridSize,
                            cellOwnerMap = latestState.cellOwnerMap
                        )
                        if (tappedArrowId != null) {
                            latestOnArrowTap(tappedArrowId)
                        }
                    }
                }
            }
    ) {
        canvasWidth = size.width
        canvasHeight = size.height
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val baseDim = min(size.width, size.height)
        val focal = baseDim * (if (isPreviewMode) FOCAL_FACTOR_PREVIEW else FOCAL_FACTOR_GAME) * zoom
        val now = frameNanos
        val xray = state.isXRayMode && !isPreviewMode

        // 1. Soft studio contact shadow underneath the bold 3D cube
        val shadowRadiusX = baseDim * 0.34f * zoom
        val shadowRadiusY = shadowRadiusX * 0.22f
        val shadowCenterY = cy + baseDim * 0.43f * zoom
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    if (darkTheme) Color.Black.copy(alpha = 0.48f) else Color(0xFF423A30).copy(alpha = 0.14f),
                    Color.Transparent
                ),
                center = Offset(cx, shadowCenterY),
                radius = shadowRadiusX
            ),
            topLeft = Offset(cx - shadowRadiusX, shadowCenterY - shadowRadiusY),
            size = androidx.compose.ui.geometry.Size(shadowRadiusX * 2f, shadowRadiusY * 2f)
        )

        // 2. Partition all 6 cube faces into front vs back using exact perspective view vector
        val faceVisible = BooleanArray(FaceId.entries.size)
        val faceNormalsWorld = Array(FaceId.entries.size) { Vec3.ZERO }
        val frontFaces = ArrayList<FaceId>(3)
        val backFaces = ArrayList<FaceId>(3)

        for (face in FaceId.entries) {
            val nRot = rotation.rotate(face.normal)
            faceNormalsWorld[face.ordinal] = nRot
            val centerRot = rotation.rotate(face.normal)
            val viewVec = Vec3(0f, 0f, CAMERA_DISTANCE) - centerRot
            if (nRot.dot(viewVec) > 0.001f) {
                faceVisible[face.ordinal] = true
                frontFaces.add(face)
            } else {
                backFaces.add(face)
            }
        }

        fun project(localPt: Vec3): ProjectedPoint {
            val p = rotation.rotate(localPt)
            val denom = (CAMERA_DISTANCE - p.z).coerceAtLeast(0.4f)
            val s = focal / denom
            return ProjectedPoint(cx + p.x * s, cy - p.y * s, p.z, s)
        }

        val gridSize = state.puzzle.gridSize
        val blocked = if (isPreviewMode) null else state.blockedFeedback
        val hintPulse = (0.5f + 0.5f * sin(now * 6.5e-9f)).toFloat()

        // 3. X-Ray Back Pass
        if (xray) {
            for (face in backFaces) {
                drawArchitecturalFace3D(
                    face = face,
                    nRot = faceNormalsWorld[face.ordinal],
                    gridSize = gridSize,
                    obstacleCells = state.puzzle.obstacleCells,
                    darkTheme = darkTheme,
                    faceAlpha = 0.14f,
                    dotAlpha = 0.15f,
                    edgeAlpha = 0.28f,
                    rotation = rotation,
                    project = ::project
                )
            }
            val backMask = BooleanArray(FaceId.entries.size) { !faceVisible[it] }
            for (arrow in state.activeArrows) {
                drawExtrudedArrow3D(
                    arrow = arrow,
                    gridSize = gridSize,
                    faceMask = backMask,
                    faceNormalsWorld = faceNormalsWorld,
                    rotation = rotation,
                    recoilOffset = Vec3.ZERO,
                    isBlockedFlash = false,
                    isHinted = state.hintedArrowId == arrow.id,
                    hintPulse = hintPulse,
                    alphaScale = 0.30f,
                    drawShadowsAndWalls = false,
                    project = ::project
                )
            }
        }

        // 4. Back pass for launching arrows behind cube
        if (!isPreviewMode) {
            for (anim in state.launchingArrows) {
                drawLaunchingExtrudedArrow3D(
                    anim = anim,
                    gridSize = gridSize,
                    nowNanos = now,
                    faceVisible = faceVisible,
                    rotation = rotation,
                    project = ::project,
                    drawFrontPass = false
                )
            }
        }

        // 5. Render visible front ceramic cube faces with architectural double-bevel border,
        //    perspective-tilted dot pins, and 3D extruded dark-slate [X] obstacle blocks
        for (face in frontFaces) {
            drawArchitecturalFace3D(
                face = face,
                nRot = faceNormalsWorld[face.ordinal],
                gridSize = gridSize,
                obstacleCells = state.puzzle.obstacleCells,
                darkTheme = darkTheme,
                faceAlpha = if (xray) 0.25f else 1.0f,
                dotAlpha = if (xray) 0.32f else 0.78f,
                edgeAlpha = if (xray) 0.68f else 0.96f,
                rotation = rotation,
                project = ::project
            )
        }

        // 6. Render True 3D Extruded Perspective Arrows with camera-culled side walls & glossy top highlights
        for (arrow in state.activeArrows) {
            val isBlockedNow = blocked != null && blocked.arrowId == arrow.id
            val recoilOffset = computeRecoilOffset(arrow, blocked, gridSize, now)
            val isHinted = !isPreviewMode && state.hintedArrowId == arrow.id

            drawExtrudedArrow3D(
                arrow = arrow,
                gridSize = gridSize,
                faceMask = faceVisible,
                faceNormalsWorld = faceNormalsWorld,
                rotation = rotation,
                recoilOffset = recoilOffset,
                isBlockedFlash = isBlockedNow,
                isHinted = isHinted,
                hintPulse = hintPulse,
                alphaScale = 1.0f,
                drawShadowsAndWalls = true,
                project = ::project
            )
        }

        // 7. Blocker warning pulse on the exact blocking cell
        if (blocked != null && faceVisible[blocked.blockerCell.face.ordinal]) {
            val elapsed = ((now - blocked.startTimeNanos).toFloat() / blocked.durationNanos).coerceIn(0f, 1f)
            drawBlockerPulse(
                cell = blocked.blockerCell,
                gridSize = gridSize,
                progress = elapsed,
                project = ::project
            )
        }

        // 8. Front pass for launching arrows gliding around edges & lifting off into 3D space
        if (!isPreviewMode) {
            for (anim in state.launchingArrows) {
                drawLaunchingExtrudedArrow3D(
                    anim = anim,
                    gridSize = gridSize,
                    nowNanos = now,
                    faceVisible = faceVisible,
                    rotation = rotation,
                    project = ::project,
                    drawFrontPass = true
                )
            }
        }

        // 9. Victory burst particles
        if (!isPreviewMode && state.isVictory && state.victoryBurstTimeNanos > 0L) {
            val elapsedSec = ((now - state.victoryBurstTimeNanos) / 1_000_000_000f).coerceAtLeast(0f)
            if (elapsedSec < 2.2f) {
                drawVictoryParticles(cx, cy, baseDim * 0.45f, elapsedSec)
            }
        }
    }
}

private fun DrawScope.drawArchitecturalFace3D(
    face: FaceId,
    nRot: Vec3,
    gridSize: Int,
    obstacleCells: Set<CubeCell>,
    darkTheme: Boolean,
    faceAlpha: Float,
    dotAlpha: Float,
    edgeAlpha: Float,
    rotation: Quat,
    project: (Vec3) -> ProjectedPoint
) {
    val diffuse = nRot.dot(STUDIO_KEY_LIGHT).coerceIn(0f, 1f)
    val shade = if (darkTheme) (0.68f + 0.34f * diffuse) else (0.87f + 0.13f * diffuse)

    val baseColor = if (darkTheme) {
        Color(
            red = (0.15f * shade).coerceIn(0f, 1f),
            green = (0.19f * shade).coerceIn(0f, 1f),
            blue = (0.27f * shade).coerceIn(0f, 1f),
            alpha = faceAlpha
        )
    } else {
        Color(
            red = (1.0f * shade).coerceIn(0f, 1f),
            green = (0.996f * shade).coerceIn(0f, 1f),
            blue = (0.988f * shade).coerceIn(0f, 1f),
            alpha = faceAlpha
        )
    }

    val c0 = project(CubeTopology.surfacePoint3D(face, -1f, -1f))
    val c1 = project(CubeTopology.surfacePoint3D(face, 1f, -1f))
    val c2 = project(CubeTopology.surfacePoint3D(face, 1f, 1f))
    val c3 = project(CubeTopology.surfacePoint3D(face, -1f, 1f))

    val facePath = Path().apply {
        moveTo(c0.x, c0.y); lineTo(c1.x, c1.y); lineTo(c2.x, c2.y); lineTo(c3.x, c3.y); close()
    }
    drawPath(path = facePath, color = baseColor)

    // Crisp recessed inner mitered architectural groove (matches the clean double-bevel edge in screenshot!)
    val inset = 0.945f
    val i0 = project(CubeTopology.surfacePoint3D(face, -inset, -inset, 0.001f))
    val i1 = project(CubeTopology.surfacePoint3D(face, inset, -inset, 0.001f))
    val i2 = project(CubeTopology.surfacePoint3D(face, inset, inset, 0.001f))
    val i3 = project(CubeTopology.surfacePoint3D(face, -inset, inset, 0.001f))
    val groovePath = Path().apply {
        moveTo(i0.x, i0.y); lineTo(i1.x, i1.y); lineTo(i2.x, i2.y); lineTo(i3.x, i3.y); close()
    }
    val grooveColor = if (darkTheme) Color(0xFF3E4C6B) else Color(0xFFDCD6CC)
    drawPath(
        path = groovePath,
        color = grooveColor.copy(alpha = 0.72f * faceAlpha),
        style = Stroke(width = 2.0f, join = StrokeJoin.Round)
    )

    // True perspective-foreshortened 3D circular dot pegs & 3D extruded dark-slate [X] obstacle tiles
    val dotColor = if (darkTheme) Color(0xFF56668A).copy(alpha = dotAlpha) else Color(0xFFC8C2B7).copy(alpha = dotAlpha)
    val dotRadius3D = (2f / gridSize) * 0.088f

    for (r in 0 until gridSize) {
        for (c in 0 until gridSize) {
            val cell = CubeCell(face, c, r)
            if (cell in obstacleCells) {
                drawExtrudedObstacle3D(cell, gridSize, darkTheme, faceAlpha, rotation, project)
            } else {
                drawPerspectiveDot3D(
                    center = CubeTopology.cellCenter3D(cell, gridSize, 0.002f),
                    uAxis = face.uAxis,
                    vAxis = face.vAxis,
                    radius3D = dotRadius3D,
                    color = dotColor,
                    project = project
                )
            }
        }
    }

    // Crisp warm-grey outer frame edge matching the clean sculpted cube outline
    val outerEdge = if (darkTheme) Color(0xFF4E5F84) else Color(0xFFA09A90)
    drawPath(
        path = facePath,
        color = outerEdge.copy(alpha = edgeAlpha),
        style = Stroke(width = 3.2f, join = StrokeJoin.Round)
    )
}

/**
 * Projects a small 10-gon circle lying flat in the face's 3D (U, V) plane so grid dots naturally
 * foreshorten into crisp perspective ellipses as the cube rotates.
 */
private fun DrawScope.drawPerspectiveDot3D(
    center: Vec3,
    uAxis: Vec3,
    vAxis: Vec3,
    radius3D: Float,
    color: Color,
    project: (Vec3) -> ProjectedPoint
) {
    val sides = 10
    val path = Path()
    for (k in 0 until sides) {
        val a = (k * 2.0 * PI / sides).toFloat()
        val p = project(center + uAxis * (cos(a) * radius3D) + vAxis * (sin(a) * radius3D))
        if (k == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    path.close()
    drawPath(path = path, color = color)
}

/**
 * Renders a 3D extruded dark-slate [X] obstacle block sitting physically on the cube face.
 */
private fun DrawScope.drawExtrudedObstacle3D(
    cell: CubeCell,
    gridSize: Int,
    darkTheme: Boolean,
    alpha: Float,
    rotation: Quat,
    project: (Vec3) -> ProjectedPoint
) {
    val face = cell.face
    val n = face.normal
    val center = CubeTopology.cellCenter3D(cell, gridSize, 0f)
    val half = (1f / gridSize) * 0.64f

    val b0 = center - face.uAxis * half - face.vAxis * half + n * SHADOW_LIFT
    val b1 = center + face.uAxis * half - face.vAxis * half + n * SHADOW_LIFT
    val b2 = center + face.uAxis * half + face.vAxis * half + n * SHADOW_LIFT
    val b3 = center - face.uAxis * half + face.vAxis * half + n * SHADOW_LIFT

    val t0 = b0 + n * OBSTACLE_HEIGHT
    val t1 = b1 + n * OBSTACLE_HEIGHT
    val t2 = b2 + n * OBSTACLE_HEIGHT
    val t3 = b3 + n * OBSTACLE_HEIGHT

    val topFill = if (darkTheme) Color(0xFF475569) else Color(0xFF515E73)
    val sideFill = if (darkTheme) Color(0xFF283141) else Color(0xFF333D4D)
    val xStroke = Color(0xFFE2E8F0)

    // Cast shadow
    val sh = (face.uAxis * 0.022f + face.vAxis * 0.026f) * (3f / gridSize)
    drawQuad3D(b0 + sh, b1 + sh, b2 + sh, b3 + sh, Color.Black.copy(alpha = 0.14f * alpha), project)

    // Camera-facing 3D extruded side walls
    drawCameraCulledSideWalls(b0, b1, b2, b3, t0, t1, t2, t3, n, sideFill.copy(alpha = alpha), rotation, project)

    // Lit top cap
    drawQuad3D(t0, t1, t2, t3, topFill.copy(alpha = alpha), project)

    // Crisp engraved white X
    val xHalf = half * 0.42f
    val topCenter = center + n * (SHADOW_LIFT + OBSTACLE_HEIGHT + 0.002f)
    val x0 = project(topCenter - face.uAxis * xHalf - face.vAxis * xHalf)
    val x1 = project(topCenter + face.uAxis * xHalf + face.vAxis * xHalf)
    val x2 = project(topCenter + face.uAxis * xHalf - face.vAxis * xHalf)
    val x3 = project(topCenter - face.uAxis * xHalf + face.vAxis * xHalf)
    drawLine(xStroke.copy(alpha = 0.90f * alpha), Offset(x0.x, x0.y), Offset(x1.x, x1.y), strokeWidth = 3.2f, cap = StrokeCap.Round)
    drawLine(xStroke.copy(alpha = 0.90f * alpha), Offset(x2.x, x2.y), Offset(x3.x, x3.y), strokeWidth = 3.2f, cap = StrokeCap.Round)
}

/**
 * Draws a chunky, glossy, physically extruded 3D arrow prism with camera-culled shaded side walls,
 * specular top bevel ridge, solid 90-degree edge wrap bridges, and a sharp flared 3D arrowhead.
 */
private fun DrawScope.drawExtrudedArrow3D(
    arrow: ArrowPiece,
    gridSize: Int,
    faceMask: BooleanArray,
    faceNormalsWorld: Array<Vec3>,
    rotation: Quat,
    recoilOffset: Vec3,
    isBlockedFlash: Boolean,
    isHinted: Boolean,
    hintPulse: Float,
    alphaScale: Float,
    drawShadowsAndWalls: Boolean,
    project: (Vec3) -> ProjectedPoint
) {
    val cells = arrow.cells
    if (cells.isEmpty()) return

    val baseStyle = ArrowEnamelPalette[arrow.colorIndex % ArrowEnamelPalette.size]
    val rawTopColor = if (isBlockedFlash) BLOCKED_FLASH_RED else baseStyle.fill
    val rawSideColor = if (isBlockedFlash) BLOCKED_FLASH_SIDE else darkenColor(baseStyle.fill, 0.68f)
    val rawHighlight = if (isBlockedFlash) Color(0xFFFFCDD2) else baseStyle.highlight
    val cellStep = 2f / gridSize
    val halfW = cellStep * 0.148f

    data class ExtrudedBoxSpec(
        val face: FaceId,
        val b0: Vec3, val b1: Vec3, val b2: Vec3, val b3: Vec3,
        val t0: Vec3, val t1: Vec3, val t2: Vec3, val t3: Vec3,
        val centerTopA: Vec3, val centerTopB: Vec3,
        val topColor: Color,
        val sideColor: Color
    )

    val boxSpecs = ArrayList<ExtrudedBoxSpec>(cells.size * 3)

    fun addFaceBox(
        face: FaceId,
        center: Vec3,
        dirA: Vec3,
        dirB: Vec3,
        extA0: Float,
        extA1: Float,
        extB0: Float,
        extB1: Float,
        topColor: Color,
        sideColor: Color
    ) {
        val n = face.normal
        val b0 = center + dirA * extA0 + dirB * extB0 + n * SHADOW_LIFT + recoilOffset
        val b1 = center + dirA * extA1 + dirB * extB0 + n * SHADOW_LIFT + recoilOffset
        val b2 = center + dirA * extA1 + dirB * extB1 + n * SHADOW_LIFT + recoilOffset
        val b3 = center + dirA * extA0 + dirB * extB1 + n * SHADOW_LIFT + recoilOffset
        val hVec = n * EXTRUSION_HEIGHT
        val midB = (extB0 + extB1) * 0.5f
        boxSpecs.add(
            ExtrudedBoxSpec(
                face = face,
                b0 = b0, b1 = b1, b2 = b2, b3 = b3,
                t0 = b0 + hVec, t1 = b1 + hVec, t2 = b2 + hVec, t3 = b3 + hVec,
                centerTopA = center + dirA * extA0 + dirB * midB + n * (SHADOW_LIFT + EXTRUSION_HEIGHT) + recoilOffset,
                centerTopB = center + dirA * extA1 + dirB * midB + n * (SHADOW_LIFT + EXTRUSION_HEIGHT) + recoilOffset,
                topColor = topColor,
                sideColor = sideColor
            )
        )
    }

    for (i in cells.indices) {
        val cell = cells[i]
        val face = cell.face
        if (!faceMask[face.ordinal]) continue

        val nRot = faceNormalsWorld[face.ordinal]
        val diffuse = nRot.dot(STUDIO_KEY_LIGHT).coerceIn(0f, 1f)
        val faceLight = 0.88f + 0.14f * diffuse
        val litTop = scaleColorBrightness(rawTopColor, faceLight)
        val litSide = scaleColorBrightness(rawSideColor, faceLight)

        val cellCenter = CubeTopology.cellCenter3D(cell, gridSize, 0f)
        val isHead = i == cells.lastIndex

        if (!isHead) {
            addFaceBox(
                face = face,
                center = cellCenter,
                dirA = face.uAxis,
                dirB = face.vAxis,
                extA0 = -halfW,
                extA1 = halfW,
                extB0 = -halfW,
                extB1 = halfW,
                topColor = litTop,
                sideColor = litSide
            )
        }

        if (i > 0) {
            val prev = cells[i - 1]
            val dirToPrev = localDirBetween(cell, prev, gridSize)
            if (dirToPrev != null) {
                val fwd = face.worldDir(dirToPrev)
                val side = face.normal.cross(fwd).normalized()
                addFaceBox(
                    face = face,
                    center = cellCenter,
                    dirA = fwd,
                    dirB = side,
                    extA0 = if (isHead) -halfW * 0.25f else 0f,
                    extA1 = cellStep * 0.5f,
                    extB0 = -halfW,
                    extB1 = halfW,
                    topColor = litTop,
                    sideColor = litSide
                )
            }
        }

        if (i < cells.lastIndex) {
            val next = cells[i + 1]
            val dirToNext = localDirBetween(cell, next, gridSize)
            if (dirToNext != null) {
                val fwd = face.worldDir(dirToNext)
                val side = face.normal.cross(fwd).normalized()
                addFaceBox(
                    face = face,
                    center = cellCenter,
                    dirA = fwd,
                    dirB = side,
                    extA0 = 0f,
                    extA1 = cellStep * 0.5f,
                    extB0 = -halfW,
                    extB1 = halfW,
                    topColor = litTop,
                    sideColor = litSide
                )
            }
        }
    }

    // Pass 1: Soft cast shadows on white ceramic faces
    if (drawShadowsAndWalls && alphaScale > 0.7f) {
        val shadowScale = 3f / gridSize
        for (box in boxSpecs) {
            val shOff = (box.face.uAxis * 0.022f + box.face.vAxis * 0.028f) * shadowScale
            drawQuad3D(
                box.b0 + shOff, box.b1 + shOff, box.b2 + shOff, box.b3 + shOff,
                Color.Black.copy(alpha = 0.11f * alphaScale),
                project
            )
        }
    }

    // Pass 2: Camera-culled 3D extruded side walls (crisp solid depth!)
    if (drawShadowsAndWalls && alphaScale > 0.7f) {
        for (box in boxSpecs) {
            drawCameraCulledSideWalls(
                box.b0, box.b1, box.b2, box.b3,
                box.t0, box.t1, box.t2, box.t3,
                box.face.normal,
                box.sideColor.copy(alpha = alphaScale),
                rotation,
                project
            )
        }
    }

    // Optional Golden Hint Glow
    if (isHinted && drawShadowsAndWalls) {
        val glowColor = HintGlowColor.copy(alpha = (0.36f + 0.42f * hintPulse) * alphaScale)
        for (box in boxSpecs) {
            val g0 = project(box.t0); val g1 = project(box.t1)
            val g2 = project(box.t2); val g3 = project(box.t3)
            val glowPath = Path().apply {
                moveTo(g0.x, g0.y); lineTo(g1.x, g1.y); lineTo(g2.x, g2.y); lineTo(g3.x, g3.y); close()
            }
            drawPath(path = glowPath, color = glowColor, style = Stroke(width = 13f, join = StrokeJoin.Round))
        }
    }

    // Pass 3: Continuous seamless lit 3D top surfaces + subtle glossy center bevel highlight
    for (box in boxSpecs) {
        drawQuad3D(box.t0, box.t1, box.t2, box.t3, box.topColor.copy(alpha = alphaScale), project)
    }
    if (alphaScale > 0.7f) {
        for (box in boxSpecs) {
            val pA = project(box.centerTopA)
            val pB = project(box.centerTopB)
            val hiW = (halfW * pA.scale * 0.42f).coerceIn(1.5f, 5.0f)
            drawLine(
                color = rawHighlight.copy(alpha = 0.34f * alphaScale),
                start = Offset(pA.x, pA.y),
                end = Offset(pB.x, pB.y),
                strokeWidth = hiW,
                cap = StrokeCap.Round
            )
        }
    }

    // Pass 4: Watertight 3D Corner-Wrap Bevel Bridges over visible 90-degree cube edges
    for (i in 0 until cells.lastIndex) {
        val a = cells[i]
        val b = cells[i + 1]
        if (a.face != b.face && (faceMask[a.face.ordinal] || faceMask[b.face.ordinal])) {
            val creaseBase = CubeTopology.edgeCrease3D(a, b, gridSize, 0f) + recoilOffset
            val edgeAxis = a.face.normal.cross(b.face.normal).normalized()
            val pA0 = creaseBase - edgeAxis * halfW + a.face.normal * (SHADOW_LIFT + EXTRUSION_HEIGHT)
            val pA1 = creaseBase + edgeAxis * halfW + a.face.normal * (SHADOW_LIFT + EXTRUSION_HEIGHT)
            val pB0 = creaseBase - edgeAxis * halfW + b.face.normal * (SHADOW_LIFT + EXTRUSION_HEIGHT)
            val pB1 = creaseBase + edgeAxis * halfW + b.face.normal * (SHADOW_LIFT + EXTRUSION_HEIGHT)
            val b0 = creaseBase - edgeAxis * halfW
            val b1 = creaseBase + edgeAxis * halfW

            // Close the two triangular corner side walls for watertight 3D thickness around the cube edge
            if (drawShadowsAndWalls && alphaScale > 0.7f) {
                drawTri3D(b0, pA0, pB0, rawSideColor.copy(alpha = alphaScale), project)
                drawTri3D(b1, pA1, pB1, rawSideColor.copy(alpha = alphaScale), project)
            }
            drawQuad3D(pA0, pA1, pB1, pB0, rawTopColor.copy(alpha = alphaScale), project)
        }
    }

    // Pass 5: Sharp Flared 3D Extruded Arrowhead Prism on headCell.face
    val headFace = arrow.headCell.face
    if (faceMask[headFace.ordinal]) {
        val nRot = faceNormalsWorld[headFace.ordinal]
        val diffuse = nRot.dot(STUDIO_KEY_LIGHT).coerceIn(0f, 1f)
        val faceLight = 0.88f + 0.14f * diffuse
        val litTop = scaleColorBrightness(rawTopColor, faceLight)
        val litSide = scaleColorBrightness(rawSideColor, faceLight)

        val headCenter = CubeTopology.cellCenter3D(arrow.headCell, gridSize, 0f) + recoilOffset
        val fwd = headFace.worldDir(arrow.headDir)
        val side = headFace.normal.cross(fwd).normalized()

        drawExtrudedArrowhead3D(
            baseCenter = headCenter,
            normal = headFace.normal,
            fwd = fwd,
            side = side,
            cellStep = cellStep,
            topColor = litTop,
            sideColor = litSide,
            highlightColor = rawHighlight,
            alpha = alphaScale,
            isHinted = isHinted && drawShadowsAndWalls,
            hintPulse = hintPulse,
            drawShadowsAndWalls = drawShadowsAndWalls,
            project = project
        )
    }
}

private fun DrawScope.drawCameraCulledSideWalls(
    b0: Vec3, b1: Vec3, b2: Vec3, b3: Vec3,
    t0: Vec3, t1: Vec3, t2: Vec3, t3: Vec3,
    faceNormal: Vec3,
    wallColor: Color,
    rotation: Quat,
    project: (Vec3) -> ProjectedPoint
) {
    fun drawWallIfFacing(pA: Vec3, pB: Vec3, pC: Vec3, pD: Vec3) {
        val mid = (pA + pB + pC + pD) * 0.25f
        val edge1 = pB - pA
        val edge2 = pD - pA
        val wallNormal = edge1.cross(edge2).normalized()
        // Ensure wall normal points outward from box center
        val boxCenter = (b0 + b2) * 0.5f + faceNormal * (EXTRUSION_HEIGHT * 0.5f)
        val outward = if (wallNormal.dot(mid - boxCenter) >= 0f) wallNormal else -wallNormal
        val rotOut = rotation.rotate(outward)
        val rotMid = rotation.rotate(mid)
        val viewVec = Vec3(0f, 0f, CAMERA_DISTANCE) - rotMid
        if (rotOut.dot(viewVec) > -0.02f) {
            val shade = 0.78f + 0.22f * rotOut.dot(STUDIO_KEY_LIGHT).coerceIn(0f, 1f)
            drawQuad3D(pA, pB, pC, pD, scaleColorBrightness(wallColor, shade), project)
        }
    }

    drawWallIfFacing(b0, b1, t1, t0)
    drawWallIfFacing(b1, b2, t2, t1)
    drawWallIfFacing(b2, b3, t3, t2)
    drawWallIfFacing(b3, b0, t0, t3)
}

private fun localDirBetween(from: CubeCell, to: CubeCell, gridSize: Int): LocalDir? {
    for (dir in LocalDir.entries) {
        val (stepped, _) = CubeTopology.step(from, dir, gridSize)
        if (stepped == to) return dir
    }
    return null
}

private fun DrawScope.drawExtrudedArrowhead3D(
    baseCenter: Vec3,
    normal: Vec3,
    fwd: Vec3,
    side: Vec3,
    cellStep: Float,
    topColor: Color,
    sideColor: Color,
    highlightColor: Color,
    alpha: Float,
    isHinted: Boolean,
    hintPulse: Float,
    drawShadowsAndWalls: Boolean,
    project: (Vec3) -> ProjectedPoint
) {
    val bTip = baseCenter + fwd * (cellStep * 0.46f) + normal * SHADOW_LIFT
    val bLeft = baseCenter - fwd * (cellStep * 0.16f) + side * (cellStep * 0.37f) + normal * SHADOW_LIFT
    val bRight = baseCenter - fwd * (cellStep * 0.16f) - side * (cellStep * 0.37f) + normal * SHADOW_LIFT
    val bNotch = baseCenter - fwd * (cellStep * 0.06f) + normal * SHADOW_LIFT

    val hVec = normal * EXTRUSION_HEIGHT
    val tTip = bTip + hVec
    val tLeft = bLeft + hVec
    val tRight = bRight + hVec
    val tNotch = bNotch + hVec

    if (drawShadowsAndWalls && alpha > 0.7f) {
        val shOff = (fwd * 0.018f - side * 0.018f)
        drawQuad3D(bTip + shOff, bLeft + shOff, bNotch + shOff, bRight + shOff, Color.Black.copy(alpha = 0.13f * alpha), project)
        val wall = sideColor.copy(alpha = alpha)
        drawQuad3D(bTip, bLeft, tLeft, tTip, wall, project)
        drawQuad3D(bLeft, bNotch, tNotch, tLeft, wall, project)
        drawQuad3D(bNotch, bRight, tRight, tNotch, wall, project)
        drawQuad3D(bRight, bTip, tTip, tRight, wall, project)
    }

    if (isHinted) {
        val p0 = project(tTip); val p1 = project(tLeft)
        val p2 = project(tNotch); val p3 = project(tRight)
        val path = Path().apply {
            moveTo(p0.x, p0.y); lineTo(p1.x, p1.y); lineTo(p2.x, p2.y); lineTo(p3.x, p3.y); close()
        }
        drawPath(
            path = path,
            color = HintGlowColor.copy(alpha = (0.40f + 0.42f * hintPulse) * alpha),
            style = Stroke(width = 14f, join = StrokeJoin.Round)
        )
    }

    drawQuad3D(tTip, tLeft, tNotch, tRight, topColor.copy(alpha = alpha), project)

    // Subtle specular accent along center of arrowhead
    if (alpha > 0.7f) {
        val hiStart = project(tNotch.lerp(tTip, 0.25f))
        val hiEnd = project(tNotch.lerp(tTip, 0.72f))
        drawLine(
            color = highlightColor.copy(alpha = 0.36f * alpha),
            start = Offset(hiStart.x, hiStart.y),
            end = Offset(hiEnd.x, hiEnd.y),
            strokeWidth = 3.0f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawLaunchingExtrudedArrow3D(
    anim: LaunchingArrowAnim,
    gridSize: Int,
    nowNanos: Long,
    faceVisible: BooleanArray,
    rotation: Quat,
    project: (Vec3) -> ProjectedPoint,
    drawFrontPass: Boolean
) {
    val rawT = ((nowNanos - anim.startTimeNanos).toFloat() / anim.durationNanos).coerceIn(0f, 1f)
    if (rawT >= 1f) return

    val ribbon = anim.ribbon
    if (ribbon.size < 2) return

    val style = ArrowEnamelPalette[anim.arrow.colorIndex % ArrowEnamelPalette.size]
    val sideColor = darkenColor(style.fill, 0.68f)
    val ribbonLen = ribbon.last().dist.coerceAtLeast(0.01f)
    val headFace = anim.arrow.headCell.face
    val fwd = headFace.worldDir(anim.arrow.headDir)
    val normal = headFace.normal
    val headOrigin = ribbon.last().pos + normal * (EXTRUSION_HEIGHT * 0.6f)
    val cellStep = 2f / gridSize
    val halfW = cellStep * 0.148f * (1f - rawT * 0.18f)

    val eased = rawT.pow(1.42f)
    val totalTravel = ribbonLen + 2.50f
    val headDist = ribbonLen + eased * totalTravel
    val tailDist = headDist - ribbonLen

    data class TrackSample(val pos: Vec3, val norm: Vec3, val visible: Boolean)

    fun sampleTrack(d: Float): TrackSample {
        if (d <= ribbonLen) {
            val clamped = d.coerceAtLeast(0f)
            var idx = 0
            while (idx < ribbon.lastIndex - 1 && ribbon[idx + 1].dist < clamped) {
                idx++
            }
            val a = ribbon[idx]
            val b = ribbon[idx + 1]
            val span = (b.dist - a.dist).coerceAtLeast(1e-5f)
            val u = ((clamped - a.dist) / span).coerceIn(0f, 1f)
            val n = a.normal.lerp(b.normal, u).normalized()
            val pos = a.pos.lerp(b.pos, u) + n * (EXTRUSION_HEIGHT * 0.6f)
            val visA = a.face?.let { faceVisible[it.ordinal] }
                ?: ((a.bridgeFaceA?.let { faceVisible[it.ordinal] } == true) ||
                    (a.bridgeFaceB?.let { faceVisible[it.ordinal] } == true))
            val visB = b.face?.let { faceVisible[it.ordinal] }
                ?: ((b.bridgeFaceA?.let { faceVisible[it.ordinal] } == true) ||
                    (b.bridgeFaceB?.let { faceVisible[it.ordinal] } == true))
            return TrackSample(pos, n, visA || visB)
        } else {
            val extra = d - ribbonLen
            val lift = 0.28f * extra + 0.30f * extra * extra
            val pos = headOrigin + fwd * extra + normal * lift
            return TrackSample(pos, normal, true)
        }
    }

    val samples = 22
    val pts = ArrayList<TrackSample>(samples + 1)
    var airborneCount = 0
    var avgZ = 0f

    for (i in 0..samples) {
        val d = tailDist + (ribbonLen * i / samples)
        val s = sampleTrack(d)
        pts.add(s)
        if (d > ribbonLen) airborneCount++
        avgZ += project(s.pos).z
    }
    avgZ /= (samples + 1)

    val isFront = avgZ >= -0.15f || airborneCount > samples / 2
    if (isFront != drawFrontPass) return

    val alpha = ((1f - rawT) / 0.36f).coerceIn(0f, 1f)
    val fillCol = style.fill.copy(alpha = alpha)

    for (i in 0 until samples) {
        val s0 = pts[i]
        val s1 = pts[i + 1]
        if (!s0.visible && !s1.visible) continue
        val segDir = (s1.pos - s0.pos).normalized()
        if (segDir.lengthSquared() < 1e-6f) continue
        val avgN = (s0.norm + s1.norm).normalized()
        val side = avgN.cross(segDir).normalized()
        if (side.lengthSquared() < 1e-6f) continue

        val q0 = s0.pos - side * halfW
        val q1 = s0.pos + side * halfW
        val q2 = s1.pos + side * halfW
        val q3 = s1.pos - side * halfW
        drawQuad3D(q0, q1, q2, q3, fillCol, project)
    }

    val tipSample = sampleTrack(headDist)
    val prevSample = sampleTrack(headDist - 0.08f)
    val flightTangent = (tipSample.pos - prevSample.pos).normalized()
    val sideVec = tipSample.norm.cross(flightTangent).normalized()
    if (sideVec.lengthSquared() > 1e-6f) {
        drawExtrudedArrowhead3D(
            baseCenter = tipSample.pos - tipSample.norm * EXTRUSION_HEIGHT,
            normal = tipSample.norm,
            fwd = flightTangent,
            side = sideVec,
            cellStep = cellStep * (1f - rawT * 0.14f),
            topColor = style.fill,
            sideColor = sideColor,
            highlightColor = style.highlight,
            alpha = alpha,
            isHinted = false,
            hintPulse = 0f,
            drawShadowsAndWalls = true,
            project = project
        )
    }

    if (drawFrontPass) {
        val sparkCount = 7
        for (s in 0 until sparkCount) {
            val angle = (s * 2.39996f) + anim.arrow.id * 1.1f
            val spread = 0.22f * rawT * (0.6f + 0.4f * (s % 3))
            val spark3d = tipSample.pos -
                flightTangent * (0.14f + 0.08f * (s % 4)) +
                sideVec * (cos(angle) * spread) +
                tipSample.norm * (sin(angle) * spread * 0.7f + 0.06f * rawT)
            val sp = project(spark3d)
            val radius = (cellStep * sp.scale * 0.068f * (1f - rawT)).coerceAtLeast(1.5f)
            drawCircle(
                color = style.particle.copy(alpha = (1f - rawT) * 0.85f),
                radius = radius,
                center = Offset(sp.x, sp.y)
            )
        }
    }
}

private fun DrawScope.drawQuad3D(
    v0: Vec3, v1: Vec3, v2: Vec3, v3: Vec3,
    color: Color,
    project: (Vec3) -> ProjectedPoint
) {
    val p0 = project(v0); val p1 = project(v1)
    val p2 = project(v2); val p3 = project(v3)
    val path = Path().apply {
        moveTo(p0.x, p0.y); lineTo(p1.x, p1.y); lineTo(p2.x, p2.y); lineTo(p3.x, p3.y); close()
    }
    drawPath(path = path, color = color)
}

private fun DrawScope.drawTri3D(
    v0: Vec3, v1: Vec3, v2: Vec3,
    color: Color,
    project: (Vec3) -> ProjectedPoint
) {
    val p0 = project(v0); val p1 = project(v1); val p2 = project(v2)
    val path = Path().apply {
        moveTo(p0.x, p0.y); lineTo(p1.x, p1.y); lineTo(p2.x, p2.y); close()
    }
    drawPath(path = path, color = color)
}

private fun darkenColor(c: Color, factor: Float): Color = Color(
    red = (c.red * factor).coerceIn(0f, 1f),
    green = (c.green * factor).coerceIn(0f, 1f),
    blue = (c.blue * factor).coerceIn(0f, 1f),
    alpha = c.alpha
)

private fun scaleColorBrightness(c: Color, factor: Float): Color = Color(
    red = (c.red * factor).coerceIn(0f, 1f),
    green = (c.green * factor).coerceIn(0f, 1f),
    blue = (c.blue * factor).coerceIn(0f, 1f),
    alpha = c.alpha
)

private fun computeRecoilOffset(
    arrow: ArrowPiece,
    blocked: BlockedFeedback?,
    gridSize: Int,
    nowNanos: Long
): Vec3 {
    if (blocked == null || blocked.arrowId != arrow.id) return Vec3.ZERO
    val t = ((nowNanos - blocked.startTimeNanos).toFloat() / blocked.durationNanos).coerceIn(0f, 1f)
    val cellStep = 2f / gridSize
    val kick = sin(t * PI.toFloat() * 3f) * (1f - t) * cellStep * 0.22f
    return arrow.headCell.face.worldDir(arrow.headDir) * kick
}

private fun DrawScope.drawBlockerPulse(
    cell: CubeCell,
    gridSize: Int,
    progress: Float,
    project: (Vec3) -> ProjectedPoint
) {
    val alpha = (1f - progress).coerceIn(0f, 1f)
    val center = CubeTopology.cellCenter3D(cell, gridSize, EXTRUSION_HEIGHT + 0.015f)
    val cellHalf = (1f / gridSize) * (0.62f + 0.42f * progress)
    val face = cell.face

    val p0 = project(center - face.uAxis * cellHalf - face.vAxis * cellHalf)
    val p1 = project(center + face.uAxis * cellHalf - face.vAxis * cellHalf)
    val p2 = project(center + face.uAxis * cellHalf + face.vAxis * cellHalf)
    val p3 = project(center - face.uAxis * cellHalf + face.vAxis * cellHalf)

    val ringPath = Path().apply {
        moveTo(p0.x, p0.y); lineTo(p1.x, p1.y); lineTo(p2.x, p2.y); lineTo(p3.x, p3.y); close()
    }
    drawPath(path = ringPath, color = HeartFullColor.copy(alpha = alpha * 0.24f))
    drawPath(path = ringPath, color = HeartFullColor.copy(alpha = alpha * 0.92f), style = Stroke(width = 5.5f, join = StrokeJoin.Round))
}

private fun DrawScope.drawVictoryParticles(
    cx: Float,
    cy: Float,
    maxRadius: Float,
    elapsedSec: Float
) {
    val t = (elapsedSec / 2.2f).coerceIn(0f, 1f)
    val alpha = (1f - t).pow(1.4f)
    val count = 34
    for (i in 0 until count) {
        val angle = i * (2f * PI.toFloat() / count) + (i % 3) * 0.14f
        val speed = 0.55f + (i % 5) * 0.16f
        val r = maxRadius * speed * (1f - (1f - t).pow(2.4f))
        val gravity = 110f * t * t
        val px = cx + cos(angle) * r
        val py = cy + sin(angle) * r + gravity
        val color = ArrowEnamelPalette[i % ArrowEnamelPalette.size].fill.copy(alpha = alpha)
        val dotR = (7.5f - 3.5f * t).coerceAtLeast(2f)
        drawCircle(color = color, radius = dotR, center = Offset(px, py))
    }
}

private fun pickArrowAtScreenPoint(
    tap: Offset,
    width: Float,
    height: Float,
    zoom: Float,
    rotation: Quat,
    gridSize: Int,
    cellOwnerMap: Map<CubeCell, Int>
): Int? {
    val cx = width * 0.5f
    val cy = height * 0.5f
    val focal = min(width, height) * FOCAL_FACTOR_GAME * zoom
    if (focal <= 1f) return null

    val rayOriginWorld = Vec3(0f, 0f, CAMERA_DISTANCE)
    val rayDirWorld = Vec3(
        (tap.x - cx) / focal,
        -(tap.y - cy) / focal,
        -1f
    ).normalized()

    val invRot = rotation.conjugate()
    val originLocal = invRot.rotate(rayOriginWorld)
    val dirLocal = invRot.rotate(rayDirWorld)

    // Intersect with slightly raised arrow surface plane first (accounts for EXTRUSION_HEIGHT cleanly!)
    val scale = 1f / (1f + EXTRUSION_HEIGHT * 0.65f)
    val hit = intersectRayUnitCube(originLocal * scale, dirLocal)
        ?: intersectRayUnitCube(originLocal, dirLocal)
        ?: return null

    val colF = (hit.s + 1f) * gridSize * 0.5f
    val rowF = (hit.t + 1f) * gridSize * 0.5f
    val col = floor(colF).toInt().coerceIn(0, gridSize - 1)
    val row = floor(rowF).toInt().coerceIn(0, gridSize - 1)

    cellOwnerMap[CubeCell(hit.face, col, row)]?.let { return it }

    var bestId: Int? = null
    var bestDistSq = 0.72f * 0.72f
    for (dr in -1..1) {
        for (dc in -1..1) {
            val nc = col + dc
            val nr = row + dr
            if (nc in 0 until gridSize && nr in 0 until gridSize) {
                val id = cellOwnerMap[CubeCell(hit.face, nc, nr)] ?: continue
                val dx = colF - (nc + 0.5f)
                val dy = rowF - (nr + 0.5f)
                val dSq = dx * dx + dy * dy
                if (dSq < bestDistSq) {
                    bestDistSq = dSq
                    bestId = id
                }
            }
        }
    }
    return bestId
}
