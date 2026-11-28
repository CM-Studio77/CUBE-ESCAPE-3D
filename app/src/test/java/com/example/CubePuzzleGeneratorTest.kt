package com.example

import com.example.game.generator.CubePuzzleGenerator
import com.example.game.math.CubeRotationEngine
import com.example.game.math.Quat
import com.example.game.model.ArrowPiece
import com.example.game.model.CollisionCheckResult
import com.example.game.model.CubeCell
import com.example.game.model.CubeModel
import com.example.game.model.CubeTopology
import com.example.game.model.FaceId
import com.example.game.model.LocalDir
import kotlin.math.abs
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CubePuzzleGeneratorTest {

    @Test
    fun cubeTopologyStepIsReversibleAcrossAllFacesAndEdges() {
        for (gridSize in listOf(3, 4, 5, 6)) {
            for (face in FaceId.entries) {
                for (row in 0 until gridSize) {
                    for (col in 0 until gridSize) {
                        val origin = CubeCell(face, col, row)
                        for (dir in LocalDir.entries) {
                            val (next, nextDir) = CubeTopology.step(origin, dir, gridSize)
                            val (back, backDir) = CubeTopology.step(next, nextDir.opposite(), gridSize)
                            assertEquals(
                                "Step reversibility failed for $origin -> $dir (grid=$gridSize)",
                                origin,
                                back
                            )
                            assertEquals(
                                "Direction reversibility failed for $origin -> $dir (grid=$gridSize)",
                                dir.opposite(),
                                backDir
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun generatedLevels1Through30AreAlwaysSolvableAndScaleDifficulty() {
        var level1Arrows = 0
        var level25Arrows = 0

        for (lvl in 1..30) {
            val puzzle = CubePuzzleGenerator.generateLevel(lvl)
            assertTrue("Level $lvl must have arrows", puzzle.arrows.isNotEmpty())

            // Verify zero overlapping cells across all arrows and fixed obstacle blocks
            val seenCells = HashSet<CubeCell>(puzzle.obstacleCells)
            for (arrow in puzzle.arrows) {
                assertTrue("Arrow length >= 2 on level $lvl", arrow.cells.size >= 2)
                for (c in arrow.cells) {
                    assertTrue("Duplicate or obstacle cell $c on level $lvl", seenCells.add(c))
                }
            }

            // Verify 100% mathematical solvability including obstacle blocks
            val depth = CubePuzzleGenerator.computeDependencyDepth(
                puzzle.arrows,
                puzzle.gridSize,
                puzzle.obstacleCells
            )
            assertTrue("Level $lvl must be solvable (depth=$depth)", depth >= 1)

            // Verify cross-face connected arrows exist
            assertTrue(
                "Level $lvl should contain cross-face wrapped arrows",
                puzzle.crossFaceCount > 0
            )

            if (lvl == 1) level1Arrows = puzzle.arrows.size
            if (lvl == 25) level25Arrows = puzzle.arrows.size
        }

        assertTrue(
            "Higher levels should have more arrows ($level1Arrows -> $level25Arrows)",
            level25Arrows > level1Arrows
        )
    }

    @Test
    fun cubeModelSixFaceGridsAndExtractionLogicWorkCorrectly() {
        val puzzle = CubePuzzleGenerator.generateLevel(4)
        var model = com.example.game.model.CubeModel.fromArrows(
            gridSize = puzzle.gridSize,
            arrows = puzzle.arrows,
            obstacleCells = puzzle.obstacleCells
        )

        // Verify all 6 distinct face grid containers exist
        assertEquals(6, model.faces.size)
        for (face in FaceId.entries) {
            assertEquals(face, model.faceGrid(face).face)
            assertEquals(puzzle.gridSize, model.faceGrid(face).gridSize)
        }

        // Verify cross-face connected arrows explicitly expose EdgeConnections
        val connectedArrows = model.arrows.filter { it.isConnectedAcrossFaces }
        assertTrue("Expected cross-face connected arrows", connectedArrows.isNotEmpty())
        for (arrow in connectedArrows) {
            assertTrue("Connected arrow must expose faceConnections", arrow.faceConnections.isNotEmpty())
            for (conn in arrow.faceConnections) {
                assertTrue("EdgeConnection must span two distinct faces", conn.fromFace != conn.toFace)
            }
        }

        // Verify extracting every unblocked arrow eventually clears the entire 6-face cube
        var steps = 0
        val maxSteps = model.arrows.size + 2
        while (model.arrows.isNotEmpty() && steps < maxSteps) {
            val freeArrow = model.arrows.first { model.isArrowUnblocked(it.id) }
            val result = model.tryExtractArrow(freeArrow.id)
            assertTrue(
                "Unblocked arrow ${freeArrow.id} must extract cleanly",
                result is com.example.game.model.ExtractionResult.Extracted
            )
            model = (result as com.example.game.model.ExtractionResult.Extracted).updatedModel
            steps++
        }
        assertTrue("CubeModel should be completely cleared after extracting all free arrows", model.arrows.isEmpty())
    }

    @Test
    fun quaternionRotationEngineSupportsContinuousGimbalLockFreeRotationAndSlerp() {
        val engine = CubeRotationEngine()

        // 1. Apply 200 continuous multi-axis drag steps past +/-90 deg poles without gimbal lock or drift
        engine.beginDrag()
        repeat(200) { i ->
            engine.applyDragDelta(
                dx = if (i % 2 == 0) 18f else -9f,
                dy = 22f,
                viewportMinPx = 1000f,
                zoom = 1f,
                dtSeconds = 1f / 60f
            )
            val q = engine.orientation
            val norm = sqrt(q.w * q.w + q.x * q.x + q.y * q.y + q.z * q.z)
            assertTrue("Quaternion must remain unit-length (norm=$norm)", abs(norm - 1f) < 1e-4f)
        }
        engine.endDrag()

        // 2. Momentum glides smoothly after release and eventually damps to rest
        val beforeCoast = engine.orientation
        repeat(15) { engine.stepFrame(1f / 60f) }
        assertTrue("Cube should continue rotating smoothly due to momentum", engine.orientation != beforeCoast)

        // 3. SLERP brings every one of the 6 cube faces cleanly to the front (+Z)
        for (face in FaceId.entries) {
            engine.focusOnFace(face, durationSec = 0.30f)
            repeat(25) { engine.stepFrame(0.02f) }
            assertFalse("SLERP should finish after duration", engine.isAnimatingTransition)
            assertTrue(
                "Face $face should be front-facing after focusOnFace SLERP (nz=${engine.worldNormal(face).z})",
                engine.worldNormal(face).z > 0.85f
            )
        }

        // 4. Flip 180 turns the front face to the back
        engine.focusOnFace(FaceId.FRONT, durationSec = 0.20f)
        repeat(15) { engine.stepFrame(0.02f) }
        val frontNormalBefore = engine.worldNormal(FaceId.FRONT)
        engine.flip180(durationSec = 0.20f)
        repeat(15) { engine.stepFrame(0.02f) }
        val frontNormalAfter = engine.worldNormal(FaceId.FRONT)
        assertTrue(
            "Flip 180 should invert front face Z visibility (${frontNormalBefore.z} -> ${frontNormalAfter.z})",
            frontNormalBefore.z > 0.8f && frontNormalAfter.z < -0.8f
        )
    }

    @Test
    fun collisionCheckIdentifiesUnblockedBlockedAndObstacleArrowsAcrossAllSixFaces() {
        // Construct a 4x4 cube with arrows mapped across FRONT, RIGHT, BACK, LEFT, TOP, BOTTOM
        val arrow1 = ArrowPiece(
            id = 1,
            cells = listOf(CubeCell(FaceId.FRONT, 0, 1), CubeCell(FaceId.FRONT, 1, 1)),
            headDir = LocalDir.RIGHT, // Blocked by arrow2 at (2, 1)
            colorIndex = 0
        )
        val arrow2 = ArrowPiece(
            id = 2,
            cells = listOf(CubeCell(FaceId.TOP, 2, 3), CubeCell(FaceId.FRONT, 2, 0), CubeCell(FaceId.FRONT, 2, 1)),
            headDir = LocalDir.DOWN, // Clear to bottom edge of FRONT
            colorIndex = 1
        )
        val arrow3 = ArrowPiece(
            id = 3,
            cells = listOf(CubeCell(FaceId.BACK, 1, 2), CubeCell(FaceId.BACK, 2, 2)),
            headDir = LocalDir.RIGHT, // Blocked by obstacle at BACK (3, 2)
            colorIndex = 2
        )
        val arrow4 = ArrowPiece(
            id = 4,
            cells = listOf(CubeCell(FaceId.LEFT, 3, 0), CubeCell(FaceId.RIGHT, 0, 0)),
            headDir = LocalDir.UP, // Clear to top edge of RIGHT
            colorIndex = 3
        )
        val arrow5 = ArrowPiece(
            id = 5,
            cells = listOf(CubeCell(FaceId.BOTTOM, 1, 1), CubeCell(FaceId.BOTTOM, 1, 2)),
            headDir = LocalDir.DOWN, // Clear to bottom edge of BOTTOM
            colorIndex = 4
        )
        val obstacle = CubeCell(FaceId.BACK, 3, 2)

        val model = CubeModel.fromArrows(
            gridSize = 4,
            arrows = listOf(arrow1, arrow2, arrow3, arrow4, arrow5),
            obstacleCells = setOf(obstacle)
        )

        // Check arrow1 is blocked by arrow2 at FRONT (2, 1)
        val check1 = model.checkArrowCollision(1)
        assertTrue(check1 is CollisionCheckResult.Blocked)
        check1 as CollisionCheckResult.Blocked
        assertEquals(CubeCell(FaceId.FRONT, 2, 1), check1.blockerCell)
        assertEquals(2, check1.blockingArrowId)
        assertFalse(check1.isObstacle)

        // Check arrow3 is blocked by fixed obstacle at BACK (3, 2)
        val check3 = model.checkArrowCollision(3)
        assertTrue(check3 is CollisionCheckResult.Blocked)
        check3 as CollisionCheckResult.Blocked
        assertEquals(obstacle, check3.blockerCell)
        assertEquals(null, check3.blockingArrowId)
        assertTrue(check3.isObstacle)

        // Check unblocked arrow detection across all 6 faces
        val unblockedIds = model.getUnblockedArrows().map { it.id }.toSet()
        assertEquals(setOf(2, 4, 5), unblockedIds)

        // Extracting arrow2 unblocks arrow1
        val afterExtract = (model.tryExtractArrow(2) as com.example.game.model.ExtractionResult.Extracted).updatedModel
        assertTrue(afterExtract.isArrowUnblocked(1))
        assertTrue(afterExtract.checkArrowCollision(1) is CollisionCheckResult.Unblocked)
    }
}
