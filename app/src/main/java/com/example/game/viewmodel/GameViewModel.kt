package com.example.game.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.GamePreferencesRepository
import com.example.data.PlayerProgress
import com.example.game.audio.SoundEffectsPlayer
import com.example.game.generator.CubePuzzleGenerator
import com.example.game.math.Quat
import com.example.game.model.ArrowPiece
import com.example.game.model.CubeCell
import com.example.game.model.CubeModel
import com.example.game.model.CubePuzzle
import com.example.game.model.CubeTopology
import com.example.game.model.ExtractionResult
import com.example.game.model.FaceId
import com.example.game.model.RibbonNode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HapticCue {
    LAUNCH,
    BLOCKED,
    HINT,
    VICTORY
}

data class LaunchingArrowAnim(
    val arrow: ArrowPiece,
    val ribbon: List<RibbonNode>,
    val startTimeNanos: Long,
    val durationNanos: Long = 520_000_000L
)

data class BlockedFeedback(
    val arrowId: Int,
    val blockerCell: CubeCell,
    val startTimeNanos: Long,
    val durationNanos: Long = 460_000_000L
)

sealed class CameraCommand(val id: Long) {
    class Absolute(id: Long, val targetRotation: Quat) : CameraCommand(id)
    class Flip180(id: Long) : CameraCommand(id)
}

data class GameUiState(
    val isOnHomeScreen: Boolean = true,
    val puzzle: CubePuzzle = CubePuzzleGenerator.generateLevel(1),
    val cubeModel: CubeModel = CubeModel.fromArrows(3, emptyList()),
    val undoStack: List<ArrowPiece> = emptyList(),
    val arrowRibbons: Map<Int, List<RibbonNode>> = emptyMap(),
    val launchingArrows: List<LaunchingArrowAnim> = emptyList(),
    val blockedFeedback: BlockedFeedback? = null,
    val showBlockedBanner: Boolean = false,
    val hintedArrowId: Int? = null,
    val isXRayMode: Boolean = false,
    val isPaused: Boolean = false,
    val cameraCommand: CameraCommand? = null,
    val hearts: Int = 3,
    val maxHearts: Int = 3,
    val mistakes: Int = 0,
    val movesCount: Int = 0,
    val elapsedSeconds: Int = 0,
    val hintsRemaining: Int = 3,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val isVictory: Boolean = false,
    val earnedStars: Int = 3,
    val isOutOfHearts: Boolean = false,
    val progress: PlayerProgress = PlayerProgress(),
    val victoryBurstTimeNanos: Long = 0L
) {
    val activeArrows: List<ArrowPiece> get() = cubeModel.arrows
    val cellOwnerMap: Map<CubeCell, Int> get() = cubeModel.cellOwnerMap
    val totalArrows: Int get() = puzzle.arrows.size
    val clearedArrows: Int get() = (totalArrows - activeArrows.size).coerceAtLeast(0)
    val remainingCrossFaceCount: Int get() = activeArrows.count { it.isConnectedAcrossFaces }
    val obstacleCount: Int get() = puzzle.obstacleCells.size
    val canUndo: Boolean get() = undoStack.isNotEmpty() && !isVictory

    /** Count of remaining active arrows touching each of the 6 cube faces. */
    fun arrowCountOnFace(face: FaceId): Int =
        activeArrows.count { arrow -> arrow.cells.any { it.face == face } }
}

class GameViewModel(
    private val repository: GamePreferencesRepository,
    private val soundPlayer: SoundEffectsPlayer = SoundEffectsPlayer()
) : ViewModel() {

    private val _uiState = MutableStateFlow(GameUiState())
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    private val _hapticCues = MutableSharedFlow<HapticCue>(extraBufferCapacity = 8)
    val hapticCues: SharedFlow<HapticCue> = _hapticCues.asSharedFlow()

    private var cameraRequestCounter = 0L
    private var blockedBannerJob: Job? = null

    init {
        viewModelScope.launch {
            val initialProgress = repository.progressFlow.first()
            _uiState.update { it.copy(progress = initialProgress) }
            loadLevel(initialProgress.currentLevel, resetCamera = true, openGame = false)

            repository.progressFlow.collect { latest ->
                _uiState.update { it.copy(progress = latest) }
            }
        }

        // Live gameplay stopwatch (ticks only while actively playing)
        viewModelScope.launch {
            while (true) {
                delay(1000L)
                val s = _uiState.value
                if (!s.isOnHomeScreen && !s.isPaused && !s.isVictory && !s.isOutOfHearts) {
                    _uiState.update { it.copy(elapsedSeconds = it.elapsedSeconds + 1) }
                }
            }
        }
    }

    fun startPlayingCurrentLevel() {
        _uiState.update {
            it.copy(
                isOnHomeScreen = false,
                isPaused = false,
                cameraCommand = CameraCommand.Absolute(++cameraRequestCounter, Quat.HERO_VIEW)
            )
        }
    }

    fun navigateToHome() {
        _uiState.update {
            it.copy(
                isOnHomeScreen = true,
                isPaused = false,
                isXRayMode = false,
                showBlockedBanner = false
            )
        }
    }

    fun togglePause() {
        _uiState.update { cur ->
            if (cur.isOnHomeScreen || cur.isVictory || cur.isOutOfHearts) cur
            else cur.copy(isPaused = !cur.isPaused)
        }
    }

    fun resumeGame() {
        _uiState.update { it.copy(isPaused = false) }
    }

    fun loadLevel(levelNumber: Int, resetCamera: Boolean = true, openGame: Boolean = true) {
        val safeLevel = levelNumber.coerceAtLeast(1)
        val puzzle = CubePuzzleGenerator.generateLevel(safeLevel)
        val cubeModel = CubeModel.fromArrows(
            gridSize = puzzle.gridSize,
            arrows = puzzle.arrows,
            obstacleCells = puzzle.obstacleCells
        )
        val ribbons = puzzle.arrows.associate { arrow ->
            arrow.id to CubeTopology.buildArrowRibbon(arrow, puzzle.gridSize)
        }
        blockedBannerJob?.cancel()

        viewModelScope.launch {
            repository.setCurrentLevel(safeLevel)
        }

        _uiState.update { state ->
            state.copy(
                isOnHomeScreen = if (openGame) false else state.isOnHomeScreen,
                puzzle = puzzle,
                cubeModel = cubeModel,
                undoStack = emptyList(),
                arrowRibbons = ribbons,
                launchingArrows = emptyList(),
                blockedFeedback = null,
                showBlockedBanner = false,
                hintedArrowId = null,
                isXRayMode = false,
                isPaused = false,
                cameraCommand = if (resetCamera) {
                    CameraCommand.Absolute(++cameraRequestCounter, Quat.HERO_VIEW)
                } else {
                    state.cameraCommand
                },
                hearts = state.maxHearts,
                mistakes = 0,
                movesCount = 0,
                elapsedSeconds = 0,
                hintsRemaining = 3,
                streak = 0,
                bestStreak = 0,
                isVictory = false,
                isOutOfHearts = false,
                victoryBurstTimeNanos = 0L
            )
        }
    }

    fun onArrowTapped(arrowId: Int) {
        val state = _uiState.value
        if (state.isOnHomeScreen || state.isPaused || state.isVictory || state.isOutOfHearts) return
        val now = System.nanoTime()

        when (val result = state.cubeModel.tryExtractArrow(arrowId)) {
            is ExtractionResult.Extracted -> {
                val arrow = result.arrow
                val updatedModel = result.updatedModel
                val newStreak = state.streak + 1
                val newBestStreak = maxOf(state.bestStreak, newStreak)
                val ribbon = state.arrowRibbons[arrowId]
                    ?: CubeTopology.buildArrowRibbon(arrow, state.puzzle.gridSize)

                val launchAnim = LaunchingArrowAnim(
                    arrow = arrow,
                    ribbon = ribbon,
                    startTimeNanos = now
                )

                val clearedAll = updatedModel.arrows.isEmpty()
                val stars = when {
                    state.mistakes == 0 -> 3
                    state.mistakes == 1 -> 2
                    else -> 1
                }

                if (state.progress.soundEnabled) {
                    if (clearedAll) soundPlayer.playVictory() else soundPlayer.playLaunch(newStreak)
                }
                emitHaptic(if (clearedAll) HapticCue.VICTORY else HapticCue.LAUNCH)

                blockedBannerJob?.cancel()
                _uiState.update { cur ->
                    cur.copy(
                        cubeModel = updatedModel,
                        undoStack = cur.undoStack + arrow,
                        launchingArrows = cur.launchingArrows + launchAnim,
                        blockedFeedback = null,
                        showBlockedBanner = false,
                        hintedArrowId = if (cur.hintedArrowId == arrowId) null else cur.hintedArrowId,
                        movesCount = cur.movesCount + 1,
                        streak = newStreak,
                        bestStreak = newBestStreak,
                        isVictory = clearedAll,
                        earnedStars = stars,
                        victoryBurstTimeNanos = if (clearedAll) now else cur.victoryBurstTimeNanos
                    )
                }

                if (clearedAll) {
                    viewModelScope.launch {
                        repository.recordLevelComplete(state.puzzle.levelNumber, stars)
                    }
                }

                viewModelScope.launch {
                    delay(600L)
                    _uiState.update { cur ->
                        cur.copy(launchingArrows = cur.launchingArrows.filterNot { it.arrow.id == arrowId })
                    }
                }
            }

            is ExtractionResult.Blocked -> {
                val newHearts = (state.hearts - 1).coerceAtLeast(0)
                val outOfHearts = newHearts == 0

                if (state.progress.soundEnabled) {
                    soundPlayer.playBlocked()
                }
                emitHaptic(HapticCue.BLOCKED)

                val feedback = BlockedFeedback(
                    arrowId = arrowId,
                    blockerCell = result.blockerCell,
                    startTimeNanos = now
                )

                _uiState.update { cur ->
                    cur.copy(
                        blockedFeedback = feedback,
                        showBlockedBanner = true,
                        hearts = newHearts,
                        mistakes = cur.mistakes + 1,
                        movesCount = cur.movesCount + 1,
                        streak = 0,
                        isOutOfHearts = outOfHearts
                    )
                }

                viewModelScope.launch {
                    delay(500L)
                    _uiState.update { cur ->
                        if (cur.blockedFeedback?.startTimeNanos == now) {
                            cur.copy(blockedFeedback = null)
                        } else {
                            cur
                        }
                    }
                }

                blockedBannerJob?.cancel()
                blockedBannerJob = viewModelScope.launch {
                    delay(2800L)
                    _uiState.update { it.copy(showBlockedBanner = false) }
                }
            }

            ExtractionResult.NotFound -> Unit
        }
    }

    fun undoLastMove() {
        val state = _uiState.value
        if (state.isVictory || state.isPaused) return
        val lastArrow = state.undoStack.lastOrNull() ?: return
        val newStack = state.undoStack.dropLast(1)
        val restoredModel = state.cubeModel.restoreArrow(lastArrow)

        emitHaptic(HapticCue.HINT)
        _uiState.update { cur ->
            cur.copy(
                cubeModel = restoredModel,
                undoStack = newStack,
                launchingArrows = cur.launchingArrows.filterNot { it.arrow.id == lastArrow.id },
                blockedFeedback = null,
                showBlockedBanner = false,
                isOutOfHearts = false,
                hearts = if (cur.isOutOfHearts) cur.maxHearts else cur.hearts,
                streak = 0
            )
        }
    }

    fun toggleXRayMode() {
        emitHaptic(HapticCue.HINT)
        _uiState.update { it.copy(isXRayMode = !it.isXRayMode) }
    }

    fun focusOnFace(face: FaceId) {
        emitHaptic(HapticCue.HINT)
        _uiState.update { cur ->
            cur.copy(
                cameraCommand = CameraCommand.Absolute(++cameraRequestCounter, Quat.focusOnFace(face))
            )
        }
    }

    fun flipCube180() {
        emitHaptic(HapticCue.HINT)
        _uiState.update { cur ->
            cur.copy(
                cameraCommand = CameraCommand.Flip180(++cameraRequestCounter)
            )
        }
    }

    fun requestHint() {
        val state = _uiState.value
        if (state.isPaused || state.isVictory || state.isOutOfHearts || state.activeArrows.isEmpty()) return

        val freeArrows = state.activeArrows.filter { state.cubeModel.isArrowUnblocked(it.id) }
        val chosen = freeArrows.firstOrNull { it.isConnectedAcrossFaces }
            ?: freeArrows.firstOrNull()
            ?: return

        if (state.progress.soundEnabled) {
            soundPlayer.playHint()
        }
        emitHaptic(HapticCue.HINT)

        val focusQuat = Quat.focusOnFace(chosen.headCell.face)
        _uiState.update { cur ->
            cur.copy(
                hintedArrowId = chosen.id,
                hintsRemaining = (cur.hintsRemaining - 1).coerceAtLeast(0),
                showBlockedBanner = false,
                cameraCommand = CameraCommand.Absolute(++cameraRequestCounter, focusQuat)
            )
        }
    }

    fun resetCameraView() {
        _uiState.update { cur ->
            cur.copy(
                cameraCommand = CameraCommand.Absolute(++cameraRequestCounter, Quat.HERO_VIEW)
            )
        }
    }

    fun restartLevel() {
        loadLevel(_uiState.value.puzzle.levelNumber, resetCamera = true, openGame = true)
    }

    fun nextLevel() {
        loadLevel(_uiState.value.puzzle.levelNumber + 1, resetCamera = true, openGame = true)
    }

    fun recoverFromOutOfHearts() {
        val state = _uiState.value
        if (state.undoStack.isNotEmpty()) {
            undoLastMove()
        } else {
            _uiState.update { cur ->
                cur.copy(
                    hearts = cur.maxHearts,
                    isOutOfHearts = false,
                    blockedFeedback = null,
                    showBlockedBanner = false
                )
            }
        }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { repository.setDarkTheme(enabled) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setHapticsEnabled(enabled) }
    }

    fun setSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setSoundEnabled(enabled) }
    }

    private fun emitHaptic(cue: HapticCue) {
        if (_uiState.value.progress.hapticsEnabled) {
            _hapticCues.tryEmit(cue)
        }
    }
}

class GameViewModelFactory(
    private val repository: GamePreferencesRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(GameViewModel::class.java)) {
            return GameViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
