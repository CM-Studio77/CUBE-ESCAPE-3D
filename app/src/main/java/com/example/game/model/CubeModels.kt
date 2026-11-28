package com.example.game.model

import com.example.game.math.Vec3
import kotlin.math.abs
import kotlin.math.floor

enum class FaceId(
    val label: String,
    val normal: Vec3,
    val uAxis: Vec3, // Local +col (left -> right)
    val vAxis: Vec3  // Local +row (top -> bottom)
) {
    FRONT(
        label = "Front",
        normal = Vec3(0f, 0f, 1f),
        uAxis = Vec3(1f, 0f, 0f),
        vAxis = Vec3(0f, -1f, 0f)
    ),
    BACK(
        label = "Back",
        normal = Vec3(0f, 0f, -1f),
        uAxis = Vec3(-1f, 0f, 0f),
        vAxis = Vec3(0f, -1f, 0f)
    ),
    RIGHT(
        label = "Right",
        normal = Vec3(1f, 0f, 0f),
        uAxis = Vec3(0f, 0f, -1f),
        vAxis = Vec3(0f, -1f, 0f)
    ),
    LEFT(
        label = "Left",
        normal = Vec3(-1f, 0f, 0f),
        uAxis = Vec3(0f, 0f, 1f),
        vAxis = Vec3(0f, -1f, 0f)
    ),
    TOP(
        label = "Top",
        normal = Vec3(0f, 1f, 0f),
        uAxis = Vec3(1f, 0f, 0f),
        vAxis = Vec3(0f, 0f, 1f)
    ),
    BOTTOM(
        label = "Bottom",
        normal = Vec3(0f, -1f, 0f),
        uAxis = Vec3(1f, 0f, 0f),
        vAxis = Vec3(0f, 0f, -1f)
    );

    fun worldDir(dir: LocalDir): Vec3 =
        uAxis * dir.dCol.toFloat() + vAxis * dir.dRow.toFloat()

    fun localDirForWorld(worldVec: Vec3): LocalDir {
        val du = worldVec.dot(uAxis)
        val dv = worldVec.dot(vAxis)
        return if (abs(du) >= abs(dv)) {
            if (du > 0f) LocalDir.RIGHT else LocalDir.LEFT
        } else {
            if (dv > 0f) LocalDir.DOWN else LocalDir.UP
        }
    }

    companion object {
        fun fromNormal(n: Vec3): FaceId = entries.maxBy { it.normal.dot(n) }
    }
}

enum class LocalDir(val dCol: Int, val dRow: Int) {
    UP(0, -1),
    RIGHT(1, 0),
    DOWN(0, 1),
    LEFT(-1, 0);

    fun opposite(): LocalDir = when (this) {
        UP -> DOWN
        RIGHT -> LEFT
        DOWN -> UP
        LEFT -> RIGHT
    }
}

/**
 * Exact grid position on one of the 6 cube faces.
 */
data class CubeCell(
    val face: FaceId,
    val col: Int,
    val row: Int
)

/**
 * Represents a physical seam where an arrow body crosses from one cube face to an adjacent face.
 */
data class EdgeConnection(
    val fromCell: CubeCell,
    val toCell: CubeCell
) {
    val fromFace: FaceId get() = fromCell.face
    val toFace: FaceId get() = toCell.face
}

/**
 * Represents a single arrow puzzle piece with:
 *  - [cells]: ordered path from tail (index 0) to head (last index)
 *  - [position] / [headCell]: primary escape head position on the cube
 *  - [direction] / [headDir]: escape travel direction on [headCell.face]
 *  - [isConnectedAcrossFaces] & [faceConnections]: explicit cross-face connected state
 */
data class ArrowPiece(
    val id: Int,
    val cells: List<CubeCell>,
    val headDir: LocalDir,
    val colorIndex: Int
) {
    val tailCell: CubeCell get() = cells.first()
    val headCell: CubeCell get() = cells.last()
    val position: CubeCell get() = headCell
    val direction: LocalDir get() = headDir

    val distinctFaces: Set<FaceId> get() = cells.mapTo(mutableSetOf()) { it.face }
    val spansMultipleFaces: Boolean get() = distinctFaces.size > 1
    val isConnectedAcrossFaces: Boolean get() = spansMultipleFaces

    /** All edge seams where this arrow bridges two distinct faces of the 3D cube. */
    val faceConnections: List<EdgeConnection>
        get() = buildList {
            for (i in 0 until cells.lastIndex) {
                val a = cells[i]
                val b = cells[i + 1]
                if (a.face != b.face) {
                    add(EdgeConnection(fromCell = a, toCell = b))
                }
            }
        }
}

/**
 * Data representation of one distinct grid face on the 6-face 3D cube.
 */
data class CubeFaceGrid(
    val face: FaceId,
    val gridSize: Int,
    val cellArrowMap: Map<CubeCell, Int>,
    val obstacleCells: Set<CubeCell>,
    val edgeConnectedCells: Set<CubeCell>
) {
    fun arrowIdAt(col: Int, row: Int): Int? = cellArrowMap[CubeCell(face, col, row)]
    fun isObstacleAt(col: Int, row: Int): Boolean = CubeCell(face, col, row) in obstacleCells
    fun isCrossFaceSeamAt(col: Int, row: Int): Boolean = CubeCell(face, col, row) in edgeConnectedCells
}

/**
 * Detailed result of running a forward-ray collision check on an arrow across its face grid.
 */
sealed class CollisionCheckResult {
    data class Unblocked(
        val arrowId: Int,
        val clearPath: List<CubeCell>
    ) : CollisionCheckResult()

    data class Blocked(
        val arrowId: Int,
        val blockerCell: CubeCell,
        val blockingArrowId: Int?,
        val isObstacle: Boolean
    ) : CollisionCheckResult()

    data class NotFound(val arrowId: Int) : CollisionCheckResult()
}

/**
 * Result of tapping an arrow on the 3D cube model.
 */
sealed class ExtractionResult {
    data class Extracted(
        val arrow: ArrowPiece,
        val updatedModel: CubeModel
    ) : ExtractionResult()

    data class Blocked(
        val arrow: ArrowPiece,
        val blockerCell: CubeCell
    ) : ExtractionResult()

    data object NotFound : ExtractionResult()
}

/**
 * Complete 6-face 3D Cube puzzle state model mapping every [ArrowPiece] to grid coordinates
 * across all 6 faces (FRONT, BACK, LEFT, RIGHT, TOP, BOTTOM) with collision checks and extraction logic.
 */
data class CubeModel(
    val gridSize: Int,
    val arrows: List<ArrowPiece>,
    val obstacleCells: Set<CubeCell>,
    val faces: Map<FaceId, CubeFaceGrid>,
    val cellOwnerMap: Map<CubeCell, Int>
) {
    fun faceGrid(face: FaceId): CubeFaceGrid =
        faces[face] ?: CubeFaceGrid(face, gridSize, emptyMap(), emptySet(), emptySet())

    fun arrowById(arrowId: Int): ArrowPiece? = arrows.firstOrNull { it.id == arrowId }

    /** All active arrows that occupy at least one coordinate on [face]. */
    fun arrowsOnFace(face: FaceId): List<ArrowPiece> =
        arrows.filter { arrow -> arrow.cells.any { it.face == face } }

    /**
     * Runs a forward collision check along the escape path of [arrowId] from its head cell
     * to the boundary of its head face, detecting both fixed obstacles and blocking arrows.
     */
    fun checkArrowCollision(arrowId: Int): CollisionCheckResult {
        val arrow = arrowById(arrowId) ?: return CollisionCheckResult.NotFound(arrowId)
        return CubeTopology.checkCollision(arrow, cellOwnerMap, gridSize, obstacleCells)
    }

    fun isArrowUnblocked(arrowId: Int): Boolean =
        checkArrowCollision(arrowId) is CollisionCheckResult.Unblocked

    /** Identifies every currently unblocked arrow across all 6 faces of the cube. */
    fun getUnblockedArrows(): List<ArrowPiece> =
        arrows.filter { CubeTopology.isArrowFree(it, cellOwnerMap, gridSize, obstacleCells) }

    /** Identifies every currently blocked arrow across all 6 faces of the cube. */
    fun getBlockedArrows(): List<ArrowPiece> =
        arrows.filterNot { CubeTopology.isArrowFree(it, cellOwnerMap, gridSize, obstacleCells) }

    /**
     * Attempts to extract [arrowId] from the cube. If its forward path to the face edge is clear,
     * returns [ExtractionResult.Extracted] with the new immutable [CubeModel]; otherwise returns
     * [ExtractionResult.Blocked] with the exact blocking [CubeCell].
     */
    fun tryExtractArrow(arrowId: Int): ExtractionResult {
        val arrow = arrowById(arrowId) ?: return ExtractionResult.NotFound
        return when (val check = checkArrowCollision(arrowId)) {
            is CollisionCheckResult.Unblocked -> {
                val remaining = arrows.filterNot { it.id == arrowId }
                ExtractionResult.Extracted(
                    arrow = arrow,
                    updatedModel = fromArrows(gridSize, remaining, obstacleCells)
                )
            }
            is CollisionCheckResult.Blocked -> {
                ExtractionResult.Blocked(arrow = arrow, blockerCell = check.blockerCell)
            }
            is CollisionCheckResult.NotFound -> ExtractionResult.NotFound
        }
    }

    fun restoreArrow(arrow: ArrowPiece): CubeModel {
        if (arrows.any { it.id == arrow.id }) return this
        return fromArrows(gridSize, arrows + arrow, obstacleCells)
    }

    companion object {
        fun fromArrows(
            gridSize: Int,
            arrows: List<ArrowPiece>,
            obstacleCells: Set<CubeCell> = emptySet()
        ): CubeModel {
            val ownerMap = HashMap<CubeCell, Int>(arrows.size * 4)
            val seamCells = HashSet<CubeCell>()
            for (arrow in arrows) {
                for (cell in arrow.cells) {
                    ownerMap[cell] = arrow.id
                }
                for (conn in arrow.faceConnections) {
                    seamCells.add(conn.fromCell)
                    seamCells.add(conn.toCell)
                }
            }

            val faceGrids = FaceId.entries.associateWith { face ->
                val faceCells = ownerMap.filterKeys { it.face == face }
                val faceObstacles = obstacleCells.filterTo(HashSet()) { it.face == face }
                val faceSeams = seamCells.filterTo(HashSet()) { it.face == face }
                CubeFaceGrid(
                    face = face,
                    gridSize = gridSize,
                    cellArrowMap = faceCells,
                    obstacleCells = faceObstacles,
                    edgeConnectedCells = faceSeams
                )
            }

            return CubeModel(
                gridSize = gridSize,
                arrows = arrows,
                obstacleCells = obstacleCells,
                faces = faceGrids,
                cellOwnerMap = ownerMap
            )
        }
    }
}

data class LevelConfig(
    val levelNumber: Int,
    val gridSize: Int,
    val targetArrows: Int,
    val minLength: Int,
    val maxLength: Int,
    val obstacleCount: Int,
    val crossFaceWeight: Float,
    val bendWeight: Float,
    val blockBonusWeight: Float,
    val tierName: String
)

data class CubePuzzle(
    val levelNumber: Int,
    val gridSize: Int,
    val tierName: String,
    val arrows: List<ArrowPiece>,
    val obstacleCells: Set<CubeCell> = emptySet(),
    val crossFaceCount: Int,
    val dependencyDepth: Int
)

data class RibbonNode(
    val pos: Vec3,
    val normal: Vec3,
    val face: FaceId?, // null indicates an edge crease bridge between two faces
    val bridgeFaceA: FaceId? = null,
    val bridgeFaceB: FaceId? = null,
    val dist: Float
)

/**
 * Exact 3D surface topology for a 6-face unit cube [-1, 1]^3 subdivided into gridSize x gridSize
 * tiles per face. All cross-face transitions are derived directly from orthonormal 3D vectors.
 */
object CubeTopology {

    fun cellCenter3D(cell: CubeCell, gridSize: Int, surfaceLift: Float = 0.022f): Vec3 {
        val s = -1f + (2f * cell.col + 1f) / gridSize
        val t = -1f + (2f * cell.row + 1f) / gridSize
        return cell.face.normal * (1f + surfaceLift) +
            cell.face.uAxis * s +
            cell.face.vAxis * t
    }

    fun surfacePoint3D(face: FaceId, s: Float, t: Float, surfaceLift: Float = 0f): Vec3 {
        return face.normal * (1f + surfaceLift) + face.uAxis * s + face.vAxis * t
    }

    fun step(cell: CubeCell, dir: LocalDir, gridSize: Int): Pair<CubeCell, LocalDir> {
        val nextCol = cell.col + dir.dCol
        val nextRow = cell.row + dir.dRow
        if (nextCol in 0 until gridSize && nextRow in 0 until gridSize) {
            return CubeCell(cell.face, nextCol, nextRow) to dir
        }

        val s = -1f + (2f * cell.col + 1f) / gridSize
        val t = -1f + (2f * cell.row + 1f) / gridSize

        val worldStep = cell.face.worldDir(dir)
        val newFace = FaceId.fromNormal(worldStep)
        val newWorldDir = -cell.face.normal

        val edgeS = if (dir.dCol != 0) dir.dCol.toFloat() else s
        val edgeT = if (dir.dRow != 0) dir.dRow.toFloat() else t
        val edgePoint = cell.face.normal + cell.face.uAxis * edgeS + cell.face.vAxis * edgeT

        val nextCenter = edgePoint + newWorldDir * (1f / gridSize)
        val nextS = nextCenter.dot(newFace.uAxis)
        val nextT = nextCenter.dot(newFace.vAxis)

        val newCol = floor((nextS + 1f) * gridSize / 2f).toInt().coerceIn(0, gridSize - 1)
        val newRow = floor((nextT + 1f) * gridSize / 2f).toInt().coerceIn(0, gridSize - 1)
        val newDir = newFace.localDirForWorld(newWorldDir)

        return CubeCell(newFace, newCol, newRow) to newDir
    }

    fun edgeCrease3D(a: CubeCell, b: CubeCell, gridSize: Int, surfaceLift: Float = 0.024f): Vec3 {
        val pa = cellCenter3D(a, gridSize, 0f)
        val pb = cellCenter3D(b, gridSize, 0f)
        val mid = (pa + pb) * 0.5f
        val na = a.face.normal
        val nb = b.face.normal
        val crease = mid + na * (1f - mid.dot(na)) + nb * (1f - mid.dot(nb))
        val creaseNormal = (na + nb).normalized()
        return crease + creaseNormal * surfaceLift
    }

    fun forwardRayOnHeadFace(head: CubeCell, dir: LocalDir, gridSize: Int): List<CubeCell> {
        val result = ArrayList<CubeCell>(gridSize)
        var c = head.col + dir.dCol
        var r = head.row + dir.dRow
        while (c in 0 until gridSize && r in 0 until gridSize) {
            result.add(CubeCell(head.face, c, r))
            c += dir.dCol
            r += dir.dRow
        }
        return result
    }

    /**
     * Scans the forward grid cells from [arrow.headCell] in [arrow.headDir] up to the face border.
     * Detects fixed obstacle blocks, other arrows, or self-intersecting body cells along the ray.
     */
    fun checkCollision(
        arrow: ArrowPiece,
        cellToArrowId: Map<CubeCell, Int>,
        gridSize: Int,
        obstacleCells: Set<CubeCell> = emptySet()
    ): CollisionCheckResult {
        val ray = forwardRayOnHeadFace(arrow.headCell, arrow.headDir, gridSize)
        for (cell in ray) {
            if (cell in obstacleCells) {
                return CollisionCheckResult.Blocked(
                    arrowId = arrow.id,
                    blockerCell = cell,
                    blockingArrowId = null,
                    isObstacle = true
                )
            }
            val occupant = cellToArrowId[cell]
            if (occupant != null) {
                return CollisionCheckResult.Blocked(
                    arrowId = arrow.id,
                    blockerCell = cell,
                    blockingArrowId = occupant,
                    isObstacle = false
                )
            }
        }
        return CollisionCheckResult.Unblocked(arrowId = arrow.id, clearPath = ray)
    }

    fun findFirstBlocker(
        arrow: ArrowPiece,
        cellToArrowId: Map<CubeCell, Int>,
        gridSize: Int,
        obstacleCells: Set<CubeCell> = emptySet()
    ): CubeCell? = when (val res = checkCollision(arrow, cellToArrowId, gridSize, obstacleCells)) {
        is CollisionCheckResult.Blocked -> res.blockerCell
        else -> null
    }

    fun isArrowFree(
        arrow: ArrowPiece,
        cellToArrowId: Map<CubeCell, Int>,
        gridSize: Int,
        obstacleCells: Set<CubeCell> = emptySet()
    ): Boolean = checkCollision(arrow, cellToArrowId, gridSize, obstacleCells) is CollisionCheckResult.Unblocked

    fun buildArrowRibbon(arrow: ArrowPiece, gridSize: Int, surfaceLift: Float = 0.022f): List<RibbonNode> {
        val cells = arrow.cells
        if (cells.isEmpty()) return emptyList()

        data class Waypoint(
            val pos: Vec3,
            val normal: Vec3,
            val face: FaceId?,
            val bridgeA: FaceId? = null,
            val bridgeB: FaceId? = null,
            val isSameFaceCorner: Boolean = false
        )

        val waypoints = ArrayList<Waypoint>(cells.size * 2)
        for (i in cells.indices) {
            val c = cells[i]
            val center = cellCenter3D(c, gridSize, surfaceLift)
            val isCorner = i in 1 until cells.lastIndex &&
                cells[i - 1].face == c.face &&
                cells[i + 1].face == c.face &&
                (cells[i - 1].col != cells[i + 1].col && cells[i - 1].row != cells[i + 1].row)

            waypoints.add(
                Waypoint(
                    pos = center,
                    normal = c.face.normal,
                    face = c.face,
                    isSameFaceCorner = isCorner
                )
            )
            if (i < cells.lastIndex && c.face != cells[i + 1].face) {
                val creasePos = edgeCrease3D(c, cells[i + 1], gridSize, surfaceLift * 1.15f)
                val creaseNormal = (c.face.normal + cells[i + 1].face.normal).normalized()
                waypoints.add(
                    Waypoint(
                        pos = creasePos,
                        normal = creaseNormal,
                        face = null,
                        bridgeA = c.face,
                        bridgeB = cells[i + 1].face
                    )
                )
            }
        }

        val refined = ArrayList<Waypoint>(waypoints.size * 3)
        val cellStep = 2f / gridSize
        val cornerRadius = cellStep * 0.22f

        for (i in waypoints.indices) {
            val wp = waypoints[i]
            if (wp.isSameFaceCorner && i > 0 && i < waypoints.lastIndex) {
                val prev = waypoints[i - 1].pos
                val next = waypoints[i + 1].pos
                val dirIn = (wp.pos - prev).normalized()
                val dirOut = (next - wp.pos).normalized()
                val p0 = wp.pos - dirIn * cornerRadius
                val p2 = wp.pos + dirOut * cornerRadius
                val p1 = wp.pos
                val steps = 3
                for (s in 0..steps) {
                    val u = s.toFloat() / steps
                    val inv = 1f - u
                    val pt = p0 * (inv * inv) + p1 * (2f * inv * u) + p2 * (u * u)
                    refined.add(Waypoint(pt, wp.normal, wp.face))
                }
            } else {
                refined.add(wp)
            }
        }

        val nodes = ArrayList<RibbonNode>(refined.size)
        var accDist = 0f
        for (i in refined.indices) {
            val wp = refined[i]
            if (i > 0) {
                accDist += (wp.pos - refined[i - 1].pos).length()
            }
            nodes.add(
                RibbonNode(
                    pos = wp.pos,
                    normal = wp.normal,
                    face = wp.face,
                    bridgeFaceA = wp.bridgeA,
                    bridgeFaceB = wp.bridgeB,
                    dist = accDist
                )
            )
        }
        return nodes
    }
}
