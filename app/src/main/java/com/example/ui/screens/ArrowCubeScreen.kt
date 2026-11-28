package com.example.ui.screens

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.game.model.FaceId
import com.example.game.viewmodel.GameUiState
import com.example.game.viewmodel.GameViewModel
import com.example.game.viewmodel.HapticCue
import com.example.ui.canvas.Cube3DCanvas
import com.example.ui.components.LevelSelectorSheet
import com.example.ui.components.OutOfHeartsOverlayCard
import com.example.ui.components.PausedOverlayCard
import com.example.ui.components.StudioSettingsSheet
import com.example.ui.components.VictoryOverlayCard
import com.example.ui.theme.GoldStarColor
import com.example.ui.theme.HeartFullColor
import com.example.ui.theme.ObsidianDeepBg
import com.example.ui.theme.ObsidianMidBg
import com.example.ui.theme.StudioAccentSecondary

private val StudioAlabasterTop = Color(0xFFF8F4EB)
private val StudioAlabasterBottom = Color(0xFFF2ECE0)
private val SoftCobaltTint = Color(0xFFE3EEFF)
private val SoftCobaltBorder = Color(0xFF93B4FA)
private val SoftAmberTint = Color(0xFFFFF5DC)
private val SoftAmberBorder = Color(0xFFF5A623)

@Composable
fun ArrowCubeScreen(
    viewModel: GameViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val darkTheme = state.progress.darkTheme

    var showLevelSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val composeHaptic = LocalHapticFeedback.current

    LaunchedEffect(viewModel) {
        viewModel.hapticCues.collect { cue ->
            triggerTactileFeedback(context, composeHaptic, cue)
        }
    }

    // System Back: resume if paused, otherwise return cleanly to Home Screen
    BackHandler(enabled = !state.isOnHomeScreen && !showLevelSheet && !showSettingsSheet) {
        if (state.isPaused) {
            viewModel.resumeGame()
        } else {
            viewModel.navigateToHome()
        }
    }

    val backdropBrush = remember(darkTheme) {
        if (darkTheme) {
            Brush.verticalGradient(colors = listOf(ObsidianMidBg, ObsidianDeepBg))
        } else {
            Brush.verticalGradient(colors = listOf(StudioAlabasterTop, StudioAlabasterBottom))
        }
    }
    val dotGridColor = if (darkTheme) {
        Color(0xFFFFFFFF).copy(alpha = 0.055f)
    } else {
        Color(0xFFD6CEC0).copy(alpha = 0.55f)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backdropBrush)
            .drawBehind {
                // Subtle architectural studio dot-grid across the alabaster / obsidian backdrop
                val spacing = 22.dp.toPx()
                val dotRadius = 1.15.dp.toPx()
                var y = spacing * 0.5f
                while (y < size.height) {
                    var x = spacing * 0.5f
                    while (x < size.width) {
                        drawCircle(
                            color = dotGridColor,
                            radius = dotRadius,
                            center = Offset(x, y)
                        )
                        x += spacing
                    }
                    y += spacing
                }
            }
    ) {
        AnimatedContent(
            targetState = state.isOnHomeScreen,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "home_to_game_transition"
        ) { onHome ->
            if (onHome) {
                HomeScreenContent(
                    state = state,
                    darkTheme = darkTheme,
                    onPlayClick = viewModel::startPlayingCurrentLevel,
                    onOpenLevels = { showLevelSheet = true },
                    onOpenSettings = { showSettingsSheet = true }
                )
            } else {
                GameplayContent(
                    state = state,
                    darkTheme = darkTheme,
                    onBackHome = viewModel::navigateToHome,
                    onOpenLevels = { showLevelSheet = true },
                    onTogglePause = viewModel::togglePause,
                    onOpenSettings = { showSettingsSheet = true },
                    onFocusFace = viewModel::focusOnFace,
                    onFlip180 = viewModel::flipCube180,
                    onArrowTap = viewModel::onArrowTapped,
                    onRestart = viewModel::restartLevel,
                    onUndo = viewModel::undoLastMove,
                    onHint = viewModel::requestHint,
                    onToggleXRay = viewModel::toggleXRayMode,
                    onRecenter = viewModel::resetCameraView
                )
            }
        }

        // Pause Overlay
        AnimatedVisibility(
            visible = !state.isOnHomeScreen && state.isPaused && !state.isVictory && !state.isOutOfHearts,
            enter = fadeIn() + scaleIn(initialScale = 0.94f),
            exit = fadeOut()
        ) {
            PausedOverlayCard(
                levelNumber = state.puzzle.levelNumber,
                elapsedSeconds = state.elapsedSeconds,
                movesCount = state.movesCount,
                onResume = viewModel::resumeGame,
                onRestart = viewModel::restartLevel,
                onHome = viewModel::navigateToHome
            )
        }

        // Victory Celebration Overlay
        AnimatedVisibility(
            visible = !state.isOnHomeScreen && state.isVictory,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut()
        ) {
            VictoryOverlayCard(
                state = state,
                onNextLevel = viewModel::nextLevel,
                onReplay = viewModel::restartLevel
            )
        }

        // Out of Hearts Overlay
        AnimatedVisibility(
            visible = !state.isOnHomeScreen && state.isOutOfHearts && !state.isVictory,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut()
        ) {
            OutOfHeartsOverlayCard(
                canUndo = state.canUndo,
                onRecover = viewModel::recoverFromOutOfHearts,
                onRetry = viewModel::restartLevel
            )
        }

        if (showLevelSheet) {
            LevelSelectorSheet(
                currentLevel = state.puzzle.levelNumber,
                highestUnlocked = state.progress.highestUnlockedLevel,
                levelStars = state.progress.levelStars,
                onSelectLevel = { lvl -> viewModel.loadLevel(lvl, resetCamera = true, openGame = true) },
                onDismiss = { showLevelSheet = false }
            )
        }

        if (showSettingsSheet) {
            StudioSettingsSheet(
                darkTheme = darkTheme,
                hapticsEnabled = state.progress.hapticsEnabled,
                soundEnabled = state.progress.soundEnabled,
                onToggleDarkTheme = viewModel::setDarkTheme,
                onToggleHaptics = viewModel::setHapticsEnabled,
                onToggleSound = viewModel::setSoundEnabled,
                onDismiss = { showSettingsSheet = false }
            )
        }
    }
}

@Composable
private fun GameplayContent(
    state: GameUiState,
    darkTheme: Boolean,
    onBackHome: () -> Unit,
    onOpenLevels: () -> Unit,
    onTogglePause: () -> Unit,
    onOpenSettings: () -> Unit,
    onFocusFace: (FaceId) -> Unit,
    onFlip180: () -> Unit,
    onArrowTap: (Int) -> Unit,
    onRestart: () -> Unit,
    onUndo: () -> Unit,
    onHint: () -> Unit,
    onToggleXRay: () -> Unit,
    onRecenter: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 4-Row Architectural Top HUD
        TopGameHud(
            state = state,
            darkTheme = darkTheme,
            onBackHome = onBackHome,
            onOpenLevels = onOpenLevels,
            onTogglePause = onTogglePause,
            onOpenSettings = onOpenSettings,
            onFocusFace = onFocusFace,
            onFlip180 = onFlip180
        )

        // Full-bleed Center Stage: Commanding Interactive 3D Extruded Cube
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Cube3DCanvas(
                state = state,
                darkTheme = darkTheme,
                contentDesc = stringResource(R.string.cd_cube_canvas),
                isPreviewMode = false,
                onArrowTap = onArrowTap,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Contextual Info Nudge / Blocked / X-Ray Banner directly above dock
        ContextualStatusBanner(
            state = state,
            darkTheme = darkTheme
        )

        Spacer(modifier = Modifier.height(10.dp))

        // 5-Button Floating White Pill Dock with live Undo & Hint counter badges
        FiveActionStudioDock(
            undoCount = state.undoStack.size,
            canUndo = state.canUndo,
            hintsRemaining = state.hintsRemaining,
            isXRayActive = state.isXRayMode,
            darkTheme = darkTheme,
            onRestart = onRestart,
            onUndo = onUndo,
            onHint = onHint,
            onToggleXRay = onToggleXRay,
            onRecenter = onRecenter
        )
    }
}

@Composable
private fun TopGameHud(
    state: GameUiState,
    darkTheme: Boolean,
    onBackHome: () -> Unit,
    onOpenLevels: () -> Unit,
    onTogglePause: () -> Unit,
    onOpenSettings: () -> Unit,
    onFocusFace: (FaceId) -> Unit,
    onFlip180: () -> Unit
) {
    val progressFraction by animateFloatAsState(
        targetValue = if (state.totalArrows > 0) {
            state.clearedArrows.toFloat() / state.totalArrows.toFloat()
        } else {
            0f
        },
        animationSpec = spring(stiffness = 280f),
        label = "arrow_progress"
    )

    val pillSurface = if (darkTheme) {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
    } else {
        Color(0xFFFFFFFF).copy(alpha = 0.96f)
    }
    val subtleBorder = MaterialTheme.colorScheme.outline.copy(alpha = if (darkTheme) 0.45f else 0.42f)

    Column(
        modifier = Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .padding(top = 6.dp, bottom = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        // ROW 1: Back • 2-Tier Level & Progress Pill • Pause (Blue Ring) • Settings
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Back circle
            Surface(
                shape = CircleShape,
                color = pillSurface,
                border = BorderStroke(1.dp, subtleBorder),
                shadowElevation = 3.dp
            ) {
                IconButton(
                    onClick = onBackHome,
                    modifier = Modifier
                        .size(46.dp)
                        .testTag("back_home_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back_home),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Wide frosted Level + Progress Pill
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .clip(RoundedCornerShape(25.dp))
                    .clickable(onClick = onOpenLevels)
                    .testTag("level_selector_pill"),
                shape = RoundedCornerShape(25.dp),
                color = pillSurface,
                border = BorderStroke(1.dp, subtleBorder),
                shadowElevation = 3.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 13.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.level_header, state.puzzle.levelNumber),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (darkTheme) 0.7f else 0.75f)
                        ) {
                            Text(
                                text = "${state.puzzle.gridSize}×${state.puzzle.gridSize}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                maxLines = 1
                            )
                        }
                        Text(
                            text = stringResource(R.string.left_count, state.activeArrows.size),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        if (state.remainingCrossFaceCount > 0) {
                            Text(
                                text = "·",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (state.remainingCrossFaceCount == 1) {
                                    stringResource(R.string.wrap_singular)
                                } else {
                                    stringResource(R.string.wraps_count, state.remainingCrossFaceCount)
                                },
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = StudioAccentSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(50)),
                        color = StudioAccentSecondary,
                        trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.30f),
                        strokeCap = StrokeCap.Round
                    )
                }
            }

            // Blue-ringed Pause circle
            Surface(
                shape = CircleShape,
                color = pillSurface,
                border = BorderStroke(1.3.dp, SoftCobaltBorder.copy(alpha = if (darkTheme) 0.65f else 0.85f)),
                shadowElevation = 3.dp
            ) {
                IconButton(
                    onClick = onTogglePause,
                    modifier = Modifier
                        .size(46.dp)
                        .testTag("pause_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Pause,
                        contentDescription = stringResource(R.string.cd_pause),
                        tint = StudioAccentSecondary,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            // Settings circle
            Surface(
                shape = CircleShape,
                color = pillSurface,
                border = BorderStroke(1.dp, subtleBorder),
                shadowElevation = 3.dp
            ) {
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(46.dp)
                        .testTag("settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.cd_settings),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // ROW 2: Hearts Pill • Live Stopwatch Timer Pill • Moves Counter Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Hearts Pill
            Surface(
                shape = RoundedCornerShape(50),
                color = pillSurface,
                border = BorderStroke(1.dp, subtleBorder),
                shadowElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (i in 1..state.maxHearts) {
                        val alive = i <= state.hearts
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = if (alive) {
                                stringResource(R.string.cd_heart_full)
                            } else {
                                stringResource(R.string.cd_heart_empty)
                            },
                            tint = if (alive) HeartFullColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Live Stopwatch Timer Pill with mini segmented progress capsule
            val mins = state.elapsedSeconds / 60
            val secs = state.elapsedSeconds % 60
            val timeLabel = "$mins:${secs.toString().padStart(2, '0')}"
            Surface(
                shape = RoundedCornerShape(50),
                color = pillSurface,
                border = BorderStroke(1.dp, subtleBorder),
                shadowElevation = 2.dp,
                modifier = Modifier.testTag("timer_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    // Sleek mini level-progress indicator pill inside timer
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .height(5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(StudioAccentSecondary)
                        )
                        Box(
                            modifier = Modifier
                                .width(14.dp)
                                .height(5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (progressFraction >= 0.5f) StudioAccentSecondary
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                )
                        )
                        Box(
                            modifier = Modifier
                                .size(4.5.dp)
                                .clip(CircleShape)
                                .background(
                                    if (progressFraction >= 0.85f) StudioAccentSecondary
                                    else StudioAccentSecondary.copy(alpha = 0.7f)
                                )
                        )
                    }
                }
            }

            // Blue-outlined Moves Counter Pill
            Surface(
                shape = RoundedCornerShape(50),
                color = pillSurface,
                border = BorderStroke(1.2.dp, SoftCobaltBorder.copy(alpha = if (darkTheme) 0.65f else 0.85f)),
                shadowElevation = 2.dp,
                modifier = Modifier.testTag("moves_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = null,
                        tint = StudioAccentSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (state.movesCount == 1) {
                            stringResource(R.string.move_singular)
                        } else {
                            stringResource(R.string.moves_count, state.movesCount)
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }
        }

        // ROW 3: Streak Pill • Obstacle Block Count Pill
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val streakActive = state.streak > 0
            Surface(
                shape = RoundedCornerShape(50),
                color = when {
                    darkTheme && streakActive -> Color(0xFF1D3564)
                    darkTheme -> MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                    streakActive -> SoftCobaltTint
                    else -> SoftCobaltTint.copy(alpha = 0.68f)
                },
                border = BorderStroke(
                    1.1.dp,
                    if (streakActive) SoftCobaltBorder else SoftCobaltBorder.copy(alpha = 0.55f)
                ),
                shadowElevation = 1.dp,
                modifier = Modifier.testTag("streak_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = StudioAccentSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.streak_pill_label, state.streak),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = StudioAccentSecondary,
                        maxLines = 1
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = pillSurface,
                border = BorderStroke(1.dp, subtleBorder),
                shadowElevation = 2.dp,
                modifier = Modifier.testTag("obstacles_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Block,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "${state.obstacleCount}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }

        // ROW 4: Interactive 6-Face Live Arrow Count Pill (F R B L T Bo) • Flip 180° Pill
        val faceEntries = remember {
            listOf(
                FaceId.FRONT to "F",
                FaceId.RIGHT to "R",
                FaceId.BACK to "B",
                FaceId.LEFT to "L",
                FaceId.TOP to "T",
                FaceId.BOTTOM to "Bo"
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = pillSurface,
                border = BorderStroke(1.dp, subtleBorder),
                shadowElevation = 2.dp,
                modifier = Modifier.testTag("six_face_nav_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for ((face, code) in faceEntries) {
                        val count = state.arrowCountOnFace(face)
                        val hasArrows = count > 0
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    when {
                                        darkTheme && hasArrows -> Color(0xFF1F3666)
                                        darkTheme -> Color(0xFF283044)
                                        hasArrows -> SoftCobaltTint
                                        else -> Color(0xFFF0EFEA)
                                    }
                                )
                                .clickable { onFocusFace(face) }
                                .padding(horizontal = 6.5.dp, vertical = 3.5.dp)
                                .testTag("face_chip_${face.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = code,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (hasArrows) StudioAccentSecondary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "$count",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = if (hasArrows) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = pillSurface,
                border = BorderStroke(1.dp, subtleBorder),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onFlip180)
                    .testTag("flip_180_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cached,
                        contentDescription = stringResource(R.string.cd_flip_180),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.flip_180_action),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ContextualStatusBanner(
    state: GameUiState,
    darkTheme: Boolean
) {
    val isBlocked = state.showBlockedBanner
    val isXRay = state.isXRayMode && !isBlocked

    val containerColor = when {
        isBlocked -> if (darkTheme) Color(0xFF471C1F) else Color(0xFFFDECEC)
        isXRay -> if (darkTheme) Color(0xFF1A2D4F) else Color(0xFFE3EEFF)
        else -> if (darkTheme) Color(0xFF1B2740) else Color(0xFFE9EFFA)
    }
    val borderColor = when {
        isBlocked -> HeartFullColor.copy(alpha = 0.55f)
        isXRay -> StudioAccentSecondary.copy(alpha = 0.65f)
        else -> SoftCobaltBorder.copy(alpha = if (darkTheme) 0.45f else 0.78f)
    }
    val iconTint = when {
        isBlocked -> HeartFullColor
        else -> StudioAccentSecondary
    }
    val textColor = when {
        isBlocked -> if (darkTheme) Color(0xFFFFB4B4) else Color(0xFF9F1D1D)
        else -> MaterialTheme.colorScheme.onSurface
    }
    val icon = when {
        isBlocked -> Icons.Rounded.ErrorOutline
        isXRay -> Icons.Rounded.Visibility
        else -> Icons.Rounded.Info
    }
    val message = when {
        isBlocked -> stringResource(R.string.blocked_banner)
        isXRay -> stringResource(R.string.xray_banner)
        else -> stringResource(R.string.nudge_banner)
    }

    Surface(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .testTag("status_banner"),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.2.dp, borderColor),
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.sp,
                    fontWeight = if (isBlocked) FontWeight.SemiBold else FontWeight.Medium,
                    lineHeight = 18.sp
                ),
                color = textColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FiveActionStudioDock(
    undoCount: Int,
    canUndo: Boolean,
    hintsRemaining: Int,
    isXRayActive: Boolean,
    darkTheme: Boolean,
    onRestart: () -> Unit,
    onUndo: () -> Unit,
    onHint: () -> Unit,
    onToggleXRay: () -> Unit,
    onRecenter: () -> Unit
) {
    Surface(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .padding(bottom = 12.dp)
            .widthIn(max = 520.dp)
            .fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = if (darkTheme) MaterialTheme.colorScheme.surface.copy(alpha = 0.96f) else Color.White,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioDockButton(
                icon = Icons.Rounded.Refresh,
                label = stringResource(R.string.restart_action),
                contentDesc = stringResource(R.string.cd_restart),
                enabled = true,
                highlighted = false,
                highlightColor = MaterialTheme.colorScheme.onSurface,
                circleFill = null,
                badgeCount = null,
                badgeColor = StudioAccentSecondary,
                onClick = onRestart,
                testTag = "restart_button",
                modifier = Modifier.weight(1f)
            )
            StudioDockButton(
                icon = Icons.AutoMirrored.Rounded.Undo,
                label = stringResource(R.string.undo_action),
                contentDesc = stringResource(R.string.cd_undo),
                enabled = canUndo,
                highlighted = canUndo,
                highlightColor = StudioAccentSecondary,
                circleFill = if (darkTheme) Color(0xFF1D3564) else SoftCobaltTint,
                badgeCount = if (undoCount > 0) undoCount else null,
                badgeColor = StudioAccentSecondary,
                onClick = onUndo,
                testTag = "undo_button",
                modifier = Modifier.weight(1f)
            )
            StudioDockButton(
                icon = Icons.Rounded.Lightbulb,
                label = stringResource(R.string.hint_action),
                contentDesc = stringResource(R.string.cd_hint),
                enabled = true,
                highlighted = true,
                highlightColor = GoldStarColor,
                circleFill = if (darkTheme) Color(0xFF473612) else SoftAmberTint,
                badgeCount = hintsRemaining,
                badgeColor = SoftAmberBorder,
                onClick = onHint,
                testTag = "hint_button",
                modifier = Modifier.weight(1f)
            )
            StudioDockButton(
                icon = if (isXRayActive) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                label = stringResource(R.string.xray_action),
                contentDesc = stringResource(R.string.cd_xray),
                enabled = true,
                highlighted = isXRayActive,
                highlightColor = StudioAccentSecondary,
                circleFill = if (isXRayActive) {
                    if (darkTheme) Color(0xFF1D3564) else SoftCobaltTint
                } else null,
                badgeCount = null,
                badgeColor = StudioAccentSecondary,
                onClick = onToggleXRay,
                testTag = "xray_button",
                modifier = Modifier.weight(1f)
            )
            StudioDockButton(
                icon = Icons.Rounded.ViewInAr,
                label = stringResource(R.string.recenter_action),
                contentDesc = stringResource(R.string.cd_reset_view),
                enabled = true,
                highlighted = false,
                highlightColor = MaterialTheme.colorScheme.onSurface,
                circleFill = null,
                badgeCount = null,
                badgeColor = StudioAccentSecondary,
                onClick = onRecenter,
                testTag = "reset_view_button",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun StudioDockButton(
    icon: ImageVector,
    label: String,
    contentDesc: String,
    enabled: Boolean,
    highlighted: Boolean,
    highlightColor: Color,
    circleFill: Color?,
    badgeCount: Int?,
    badgeColor: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val activeTint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
        highlighted -> highlightColor
        else -> MaterialTheme.colorScheme.onSurface
    }
    val circleBg = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        highlighted && circleFill != null -> circleFill
        highlighted -> highlightColor.copy(alpha = 0.16f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 3.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.Center) {
            Surface(
                shape = CircleShape,
                color = circleBg,
                border = if (highlighted && enabled) BorderStroke(1.6.dp, highlightColor.copy(alpha = 0.78f)) else null,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = contentDesc,
                        tint = activeTint,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            if (badgeCount != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 3.dp, y = (-3).dp)
                        .size(19.dp)
                        .clip(CircleShape)
                        .background(badgeColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (badgeCount > 99) "99" else "$badgeCount",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = if (highlighted && enabled) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (enabled) {
                if (highlighted) highlightColor else MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
            },
            maxLines = 1
        )
    }
}

private fun triggerTactileFeedback(
    context: Context,
    composeHaptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
    cue: HapticCue
) {
    try {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

        if (vibrator != null && vibrator.hasVibrator() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val effect = when (cue) {
                HapticCue.LAUNCH -> VibrationEffect.createOneShot(18L, 110)
                HapticCue.HINT -> VibrationEffect.createOneShot(24L, 90)
                HapticCue.BLOCKED -> VibrationEffect.createWaveform(longArrayOf(0, 32, 40, 32), intArrayOf(0, 170, 0, 130), -1)
                HapticCue.VICTORY -> VibrationEffect.createWaveform(longArrayOf(0, 26, 45, 34, 45, 55), intArrayOf(0, 110, 0, 150, 0, 210), -1)
            }
            vibrator.vibrate(effect)
        } else {
            composeHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    } catch (_: Throwable) {
        // Ignore on headless devices without vibrator
    }
}
