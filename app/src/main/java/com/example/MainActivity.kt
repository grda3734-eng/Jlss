package com.example

import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.engine.GameEngine
import com.example.model.GamePhase
import com.example.render.GameGLSurfaceView
import com.example.ui.screens.GameOverModal
import com.example.ui.screens.HudLayoutEditor
import com.example.ui.screens.HudScreen
import com.example.ui.screens.LoadingScreen
import com.example.ui.screens.LoadoutScreen
import com.example.ui.screens.LobbyScreen
import com.example.ui.screens.MapSelectModal
import com.example.ui.screens.ModeSelectModal
import com.example.ui.screens.PauseModal
import com.example.ui.screens.ScoreboardModal
import com.example.ui.screens.SettingsModal
import com.example.ui.theme.StrikeZoneTheme

class MainActivity : ComponentActivity() {
    private lateinit var engine: GameEngine
    private var glView: GameGLSurfaceView? = null

    private var insetsController: WindowInsetsControllerCompat? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enforceLandscapeOrientation()
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        insetsController = WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        engine = GameEngine(applicationContext)

        setContent {
            StrikeZoneTheme {
                StrikeZoneApp(
                    engine = engine,
                    onGlViewReady = { glView = it }
                )
            }
        }
    }

    private fun enforceLandscapeOrientation() {
        if (requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            insetsController?.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onResume() {
        super.onResume()
        glView?.onResume()
        engine.sound.start()
    }

    override fun onPause() {
        super.onPause()
        engine.pauseGame()
        glView?.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        engine.release()
    }
}

@Composable
private fun StrikeZoneApp(
    engine: GameEngine,
    onGlViewReady: (GameGLSurfaceView) -> Unit
) {
    val phase by engine.phase.collectAsState()
    val lobbyState by engine.lobbyUiState.collectAsState()
    val hudSnapshot by engine.hudSnapshot.collectAsState()
    val settings by engine.settings.collectAsState()
    val hudLayout by engine.hudLayout.collectAsState()
    val muted by engine.muted.collectAsState()
    val scoreboardVisible by engine.scoreboardVisible.collectAsState()
    val hitmarkerEvent by engine.hitmarkerEvent.collectAsState()
    val bannerEvent by engine.bannerEvent.collectAsState()
    val damageFlashCount by engine.damageFlashCount.collectAsState()
    val victoryState by engine.victoryState.collectAsState()

    var loadingComplete by remember { mutableStateOf(false) }
    var showMapModal by remember { mutableStateOf(false) }
    var showModeModal by remember { mutableStateOf(false) }
    var showSettingsModal by remember { mutableStateOf(false) }
    var showHudEditor by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        // Always-live OpenGL ES 3.0 3D Viewport
        AndroidView(
            factory = { ctx ->
                GameGLSurfaceView(ctx, engine).also(onGlViewReady)
            },
            modifier = Modifier.fillMaxSize()
        )

        when (phase) {
            GamePhase.LOBBY -> {
                if (lobbyState.lobbyViewMode == "loadout") {
                    LoadoutScreen(
                        lobbyState = lobbyState,
                        onBack = { engine.setLobbyViewMode("main") },
                        onDeploy = { engine.deployMatch() },
                        onSelectSlot = { engine.setLobbySlot(it) },
                        onSelectWeapon = { engine.setLoadoutWeapon(it) },
                        onSelectMelee = { engine.setMelee(it) },
                        onSelectSkin = { engine.setSkin(it) },
                        onRotateStage = { engine.addLobbyDragYaw(it) }
                    )
                } else {
                    LobbyScreen(
                        lobbyState = lobbyState,
                        settings = settings,
                        muted = muted,
                        onRotateStage = { engine.addLobbyDragYaw(it) },
                        onOpenLoadout = { engine.setLobbyViewMode("loadout") },
                        onOpenMapModal = { showMapModal = true },
                        onOpenModeModal = { showModeModal = true },
                        onOpenSettings = { showSettingsModal = true },
                        onToggleMute = { engine.toggleMute() },
                        onDeploy = { engine.deployMatch() }
                    )
                }

                if (showMapModal) {
                    MapSelectModal(
                        selectedMap = lobbyState.selectedMap,
                        onSelectMap = { engine.setMap(it) },
                        onClose = { showMapModal = false }
                    )
                }
                if (showModeModal) {
                    ModeSelectModal(
                        selectedMode = lobbyState.selectedMode,
                        selectedDifficulty = settings.botDifficulty,
                        onSelectMode = { engine.setMode(it) },
                        onSelectDifficulty = { engine.updateSettings(botDifficulty = it) },
                        onClose = { showModeModal = false }
                    )
                }
            }

            GamePhase.PLAYING, GamePhase.PAUSED -> {
                if (showHudEditor) {
                    HudLayoutEditor(
                        initialLayout = hudLayout,
                        onSave = {
                            engine.setHudLayout(it)
                            showHudEditor = false
                        },
                        onReset = { engine.resetHudLayout() },
                        onCancel = { showHudEditor = false }
                    )
                } else {
                    HudScreen(
                        snapshot = hudSnapshot,
                        hudLayout = hudLayout,
                        muted = muted,
                        hitmarkerEvent = hitmarkerEvent,
                        bannerEvent = bannerEvent,
                        damageFlashCount = damageFlashCount,
                        onMoveStick = { x, y -> engine.setTouchMove(x, y) },
                        onLookDrag = { dx, dy -> engine.addTouchLook(dx, dy) },
                        onFireChanged = { engine.setTouchFire(it) },
                        onToggleAds = { engine.toggleTouchAds() },
                        onJump = { engine.triggerJump() },
                        onCrouchSlide = { engine.triggerCrouchOrSlide() },
                        onReload = { engine.triggerReload() },
                        onHeal = { engine.triggerHeal() },
                        onInteract = { engine.triggerInteract() },
                        onSelectSlot = { engine.switchToSlot(it) },
                        onToggleMute = { engine.toggleMute() },
                        onToggleScoreboard = { engine.toggleScoreboard() },
                        onPause = { engine.pauseGame() }
                    )
                }

                if (scoreboardVisible && !showHudEditor) {
                    ScoreboardModal(
                        snapshot = hudSnapshot,
                        onClose = { engine.toggleScoreboard(false) }
                    )
                }

                if (phase == GamePhase.PAUSED && !showSettingsModal && !showHudEditor) {
                    PauseModal(
                        settings = settings,
                        onResume = { engine.resumeGame() },
                        onOpenSettings = { showSettingsModal = true },
                        onUpdateSensitivity = { engine.updateSettings(sensitivity = it) },
                        onReturnLobby = { engine.returnToLobby() }
                    )
                }
            }

            GamePhase.GAMEOVER -> {
                victoryState?.let { vs ->
                    GameOverModal(
                        victoryState = vs,
                        onPlayAgain = { engine.deployMatch() },
                        onReturnLobby = { engine.returnToLobby() }
                    )
                }
            }
        }

        if (showSettingsModal) {
            SettingsModal(
                settings = settings,
                showHudEditorOption = phase == GamePhase.PLAYING || phase == GamePhase.PAUSED,
                onUpdateSettings = { gfx, fps, sens, diff, autoAds ->
                    engine.updateSettings(
                        graphicsQuality = gfx,
                        targetFps = fps,
                        sensitivity = sens,
                        botDifficulty = diff,
                        autoAdsOnFire = autoAds
                    )
                },
                onOpenHudEditor = {
                    showSettingsModal = false
                    showHudEditor = true
                },
                onClose = { showSettingsModal = false }
            )
        }

        if (!loadingComplete) {
            LoadingScreen(onFinished = { loadingComplete = true })
        }
    }
}
