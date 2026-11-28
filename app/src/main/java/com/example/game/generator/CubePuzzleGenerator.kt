package com.example.game.generator

import com.example.game.model.ArrowPiece
import com.example.game.model.CubeCell
import com.example.game.model.CubePuzzle
import com.example.game.model.CubeTopology
import com.example.game.model.FaceId
import com.example.game.model.LevelConfig
import com.example.game.model.LocalDir
import com.example.ui.theme.ArrowEnamelPalette
import kotlin.math.min
import kotlin.random.Random

/**
 * Dynamic, deterministic, 100%-guaranteed-solvable 3D Cube Arrow Puzzle Generator.
 *
 * Uses Reverse-Extraction Construction with optional fixed [X] obstacle blocks on Level 4+:
 * Every arrow added has a 100% unobstructed forward ray against all fixed obstacles AND all
 * previously placed arrows, so the reverse placement order is ALWAYS a guaranteed complete solution.
 */
object CubePuzzleGenerator {

    fun configForLevel(level: Int): LevelConfig {
        val lvl = level.coerceAtLeast(1)
        return when {
            lvl == 1 -> LevelConfig(
                levelNumber = lvl,
                gridSize = 3,
                targetArrows = 9,
                minLength = 2,
                maxLength = 3,
                obstacleCount = 0,
                crossFaceWeight = 2.6f,
                bendWeight = 0.8f,
                blockBonusWeight = 1.6f,
                tierName = "Warm-Up"
            )
            lvl in 2..3 -> LevelConfig(
                levelNumber = lvl,
                gridSize = 3,
                targetArrows = 11 + (lvl - 2) * 2,
                minLength = 2,
                maxLength = 4,
                obstacleCount = 0,
                crossFaceWeight = 3.2f,
                bendWeight = 1.3f,
                blockBonusWeight = 2.5f,
                tierName = "Warm-Up"
            )
            lvl in 4..6 -> LevelConfig(
                levelNumber = lvl,
                gridSize = 4,
                targetArrows = 18 + (lvl - 4) * 3,
                minLength = 2,
                maxLength = 5,
                obstacleCount = 2,
                crossFaceWeight = 3.8f,
                bendWeight = 1.8f,
                blockBonusWeight = 3.2f,
                tierName = "Interlock"
            )
            lvl in 7..11 -> LevelConfig(
                levelNumber = lvl,
                gridSize = 4,
                targetArrows = 24 + min(lvl - 7, 4) * 2,
                minLength = 3,
                maxLength = 6,
                obstacleCount = 3,
                crossFaceWeight = 4.5f,
                bendWeight = 2.2f,
                blockBonusWeight = 4.0f,
                tierName = "Cross-Wrap"
            )
            lvl in 12..18 -> LevelConfig(
                levelNumber = lvl,
                gridSize = 5,
                targetArrows = 32 + min(lvl - 12, 6) * 2,
                minLength = 3,
                maxLength = 7,
                obstacleCount = 4,
                crossFaceWeight = 5.0f,
                bendWeight = 2.5f,
                blockBonusWeight = 4.6f,
                tierName = "Cube Weaver"
            )
            lvl in 19..24 -> LevelConfig(
                levelNumber = lvl,
                gridSize = 5,
                targetArrows = 42 + min(lvl - 19, 5),
                minLength = 3,
                maxLength = 8,
                obstacleCount = 5,
                crossFaceWeight = 5.4f,
                bendWeight = 2.8f,
                blockBonusWeight = 5.2f,
                tierName = "Master Fold"
            )
            else -> LevelConfig(
                levelNumber = lvl,
                gridSize = 6,
                targetArrows = min(54 + (lvl - 25) * 2, 74),
                minLength = 3,
                maxLength = 8,
                obstacleCount = 6,
                crossFaceWeight = 5.8f,
                bendWeight = 3.0f,
                blockBonusWeight = 5.6f,
                tierName = "Grandmaster"
            )
        }
    }

    fun generateLevel(levelNumber: Int): CubePuzzle {
        val config = configForLevel(levelNumber)
        val seed = (levelNumber.toLong() * 2654435761L) xor 0x5A17C0BEL
        val rng = Random(seed)

        val gridSize = config.gridSize
        val occupied = HashMap<CubeCell, Int>(gridSize * gridSize * 6)
        val obstacles = LinkedHashSet<CubeCell>()
        val arrows = ArrayList<ArrowPiece>(config.targetArrows)
        val faceCellCounts = IntArray(FaceId.entries.size)
        val paletteCount = ArrowEnamelPalette.size

        // Place fixed [X] obstacle blocks on distinct faces for Level 4+
        if (config.obstacleCount > 0) {
            val facesShuffled = FaceId.entries.shuffled(rng)
            for (i in 0 until config.obstacleCount) {
                val face = facesShuffled[i % facesShuffled.size]
                // Prefer corners or inner cells so they create neat routing puzzles without sealing a face
                val col = rng.nextInt(gridSize)
                val row = rng.nextInt(gridSize)
                val cell = CubeCell(face, col, row)
                if (obstacles.add(cell)) {
                    occupied[cell] = -1
                    faceCellCounts[face.ordinal]++
                }
            }
        }

        val existingRayCells = HashMap<CubeCell, Int>()

        val allCells = ArrayList<CubeCell>(6 * gridSize * gridSize)
        for (face in FaceId.entries) {
            for (r in 0 until gridSize) {
                for (c in 0 until gridSize) {
                    allCells.add(CubeCell(face, c, r))
                }
            }
        }

        var nextId = 1
        var consecutiveMisses = 0
        val maxConsecutiveMisses = 45

        while (arrows.size < config.targetArrows && consecutiveMisses < maxConsecutiveMisses) {
            val candidate = findBestArrowCandidate(
                config = config,
                allCells = allCells,
                occupied = occupied,
                existingRayCells = existingRayCells,
                faceCellCounts = faceCellCounts,
                rng = rng,
                arrowId = nextId,
                colorIndex = (nextId - 1 + rng.nextInt(paletteCount)) % paletteCount
            )

            if (candidate != null) {
                arrows.add(candidate)
                for (cell in candidate.cells) {
                    occupied[cell] = candidate.id
                    faceCellCounts[cell.face.ordinal]++
                }
                val ray = CubeTopology.forwardRayOnHeadFace(
                    candidate.headCell,
                    candidate.headDir,
                    gridSize
                )
                for (rayCell in ray) {
                    existingRayCells[rayCell] = (existingRayCells[rayCell] ?: 0) + 1
                }
                nextId++
                consecutiveMisses = 0
            } else {
                consecutiveMisses++
            }
        }

        val recolored = assignHighContrastColors(arrows, gridSize, rng)
        val crossFaceCount = recolored.count { it.spansMultipleFaces }
        val depth = computeDependencyDepth(recolored, gridSize, obstacles)

        return CubePuzzle(
            levelNumber = config.levelNumber,
            gridSize = gridSize,
            tierName = config.tierName,
            arrows = recolored,
            obstacleCells = obstacles,
            crossFaceCount = crossFaceCount,
            dependencyDepth = depth
        )
    }

    private fun findBestArrowCandidate(
        config: LevelConfig,
        allCells: List<CubeCell>,
        occupied: Map<CubeCell, Int>,
        existingRayCells: Map<CubeCell, Int>,
        faceCellCounts: IntArray,
        rng: Random,
        arrowId: Int,
        colorIndex: Int
    ): ArrowPiece? {
        val gridSize = config.gridSize
        val minFaceCount = faceCellCounts.min()

        val validHeads = ArrayList<Pair<CubeCell, LocalDir>>(40)
        val samplePool = allCells.shuffled(rng)
        for (cell in samplePool) {
            if (cell in occupied) continue
            val dirs = LocalDir.entries.shuffled(rng)
            for (dir in dirs) {
                val ray = CubeTopology.forwardRayOnHeadFace(cell, dir, gridSize)
                // Because obstacles are already in `occupied`, no arrow will ever be permanently
                // blocked by an obstacle!
                val rayClear = ray.none { it in occupied }
                if (rayClear) {
                    val (neckCell, _) = CubeTopology.step(cell, dir.opposite(), gridSize)
                    if (neckCell !in occupied && neckCell != cell && neckCell !in ray) {
                        validHeads.add(cell to dir)
                        break
                    }
                }
            }
            if (validHeads.size >= 28) break
        }

        if (validHeads.isEmpty()) return null

        var bestArrow: ArrowPiece? = null
        var bestScore = Float.NEGATIVE_INFINITY

        for ((head, headDir) in validHeads) {
            val raySet = CubeTopology.forwardRayOnHeadFace(head, headDir, gridSize).toHashSet()
            val desiredLen = rng.nextInt(config.minLength, config.maxLength + 1)

            val built = growArrowBackward(
                head = head,
                headDir = headDir,
                desiredLen = desiredLen,
                raySet = raySet,
                occupied = occupied,
                existingRayCells = existingRayCells,
                faceCellCounts = faceCellCounts,
                config = config,
                rng = rng
            ) ?: continue

            val arrow = ArrowPiece(
                id = arrowId,
                cells = built.reversed(),
                headDir = headDir,
                colorIndex = colorIndex
            )

            var score = rng.nextFloat() * 1.4f
            val facesTouched = arrow.distinctFaces
            if (facesTouched.size >= 2) {
                score += config.crossFaceWeight * (facesTouched.size - 1)
            }
            val headFaceSlack = (minFaceCount + 2 - faceCellCounts[head.face.ordinal]).coerceAtLeast(0)
            score += headFaceSlack * 1.2f

            var blocksSameFace = 0
            var blocksCrossFace = 0
            for (c in arrow.cells) {
                val hits = existingRayCells[c] ?: 0
                if (hits > 0) {
                    if (c.face == head.face) blocksSameFace++ else blocksCrossFace++
                }
            }
            score += blocksSameFace * (config.blockBonusWeight * 0.65f)
            score += blocksCrossFace * (config.blockBonusWeight * 1.35f)
            score += (arrow.cells.size - config.minLength) * 0.4f

            if (score > bestScore) {
                bestScore = score
                bestArrow = arrow
            }
        }

        return bestArrow
    }

    private fun growArrowBackward(
        head: CubeCell,
        headDir: LocalDir,
        desiredLen: Int,
        raySet: Set<CubeCell>,
        occupied: Map<CubeCell, Int>,
        existingRayCells: Map<CubeCell, Int>,
        faceCellCounts: IntArray,
        config: LevelConfig,
        rng: Random
    ): List<CubeCell>? {
        val gridSize = config.gridSize
        val (neckCell, neckDir) = CubeTopology.step(head, headDir.opposite(), gridSize)
        if (neckCell in occupied || neckCell in raySet || neckCell == head) return null

        val path = ArrayList<CubeCell>(desiredLen)
        path.add(head)
        path.add(neckCell)
        val used = hashSetOf(head, neckCell)

        var currentCell = neckCell
        var currentBackDir = neckDir

        while (path.size < desiredLen) {
            var bestNext: Pair<CubeCell, LocalDir>? = null
            var bestStepScore = Float.NEGATIVE_INFINITY

            for (dir in LocalDir.entries) {
                val (nextCell, nextDir) = CubeTopology.step(currentCell, dir, gridSize)
                if (nextCell in occupied || nextCell in used || nextCell in raySet) continue

                var stepScore = rng.nextFloat() * 1.2f
                val crossesEdge = nextCell.face != currentCell.face
                if (crossesEdge) {
                    stepScore += config.crossFaceWeight * 0.9f
                    if (faceCellCounts[nextCell.face.ordinal] <= faceCellCounts[currentCell.face.ordinal]) {
                        stepScore += 1.0f
                    }
                }
                val isBend = dir != currentBackDir
                stepScore += if (isBend) config.bendWeight * 0.65f else 0.75f

                if ((existingRayCells[nextCell] ?: 0) > 0) {
                    stepScore += config.blockBonusWeight
                }

                if (stepScore > bestStepScore) {
                    bestStepScore = stepScore
                    bestNext = nextCell to nextDir
                }
            }

            if (bestNext == null) break
            path.add(bestNext.first)
            used.add(bestNext.first)
            currentCell = bestNext.first
            currentBackDir = bestNext.second
        }

        return if (path.size >= config.minLength) path else null
    }

    private fun assignHighContrastColors(
        arrows: List<ArrowPiece>,
        gridSize: Int,
        rng: Random
    ): List<ArrowPiece> {
        val cellOwner = HashMap<CubeCell, Int>()
        for (a in arrows) {
            for (c in a.cells) cellOwner[c] = a.id
        }
        val assigned = HashMap<Int, Int>()
        val paletteSize = ArrowEnamelPalette.size

        return arrows.map { arrow ->
            val neighborColors = HashSet<Int>()
            for (cell in arrow.cells) {
                for (dir in LocalDir.entries) {
                    val (nb, _) = CubeTopology.step(cell, dir, gridSize)
                    val nbId = cellOwner[nb]
                    if (nbId != null && nbId != arrow.id) {
                        assigned[nbId]?.let { neighborColors.add(it) }
                    }
                }
            }
            val candidates = (0 until paletteSize).filter { it !in neighborColors }
            val chosen = if (candidates.isNotEmpty()) {
                candidates[rng.nextInt(candidates.size)]
            } else {
                rng.nextInt(paletteSize)
            }
            assigned[arrow.id] = chosen
            arrow.copy(colorIndex = chosen)
        }
    }

    fun computeDependencyDepth(
        arrows: List<ArrowPiece>,
        gridSize: Int,
        obstacleCells: Set<CubeCell> = emptySet()
    ): Int {
        val remaining = arrows.toMutableList()
        var waves = 0
        while (remaining.isNotEmpty()) {
            val map = HashMap<CubeCell, Int>(remaining.size * 4)
            for (a in remaining) {
                for (c in a.cells) map[c] = a.id
            }
            val freeWave = remaining.filter {
                CubeTopology.isArrowFree(it, map, gridSize, obstacleCells)
            }
            if (freeWave.isEmpty()) return -1
            remaining.removeAll(freeWave.toSet())
            waves++
        }
        return waves
    }
}
