package com.example.engine

import android.content.Context
import android.content.SharedPreferences
import com.example.audio.SoundEngine
import com.example.model.BotDifficulty
import com.example.model.GameConstants
import com.example.model.GameMode
import com.example.model.GamePhase
import com.example.model.GameSettings
import com.example.model.GraphicsQuality
import com.example.model.HitmarkerEvent
import com.example.model.HudControlId
import com.example.model.HudControlPlacement
import com.example.model.HudLayoutConfig
import com.example.model.HudSnapshot
import com.example.model.KillFeedEntry
import com.example.model.LootKind
import com.example.model.MapId
import com.example.model.MeleeId
import com.example.model.RadarEntity
import com.example.model.ScoreboardEntry
import com.example.model.SkinId
import com.example.model.Team
import com.example.model.UiBannerEvent
import com.example.model.WeaponId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

data class LobbyUiState(
    val lobbyViewMode: String = "main", // "main" | "loadout"
    val activeLobbySlot: Int = 0, // 0 or 1
    val loadoutWeapons: Pair<WeaponId, WeaponId> = WeaponId.M4A1 to WeaponId.AWP,
    val selectedWeapon: WeaponId = WeaponId.M4A1,
    val selectedMelee: MeleeId = MeleeId.KNIFE,
    val lobbyShowcaseMode: String = "gun", // "gun" | "melee"
    val selectedSkin: SkinId = SkinId.MATTE_BLACK,
    val selectedMap: MapId = MapId.NUKETOWN,
    val selectedMode: GameMode = GameMode.TDM
)

data class VictoryUiState(
    val victory: Boolean = true,
    val snapshot: HudSnapshot = HudSnapshot()
)

data class ViewModelAnimState(
    val visible: Boolean = false,
    val slot: Int = 0,
    val weaponId: WeaponId = WeaponId.M4A1,
    val meleeId: MeleeId = MeleeId.KNIFE,
    val posX: Float = 0.2f,
    val posY: Float = -0.185f,
    val posZ: Float = -0.44f,
    val rotX: Float = 0f,
    val rotY: Float = 0f,
    val rotZ: Float = 0f,
    val magVisible: Boolean = true,
    val magX: Float = 0f,
    val magY: Float = 0f,
    val magZ: Float = 0f,
    val magRotX: Float = 0f,
    val magRotY: Float = 0f,
    val magRotZ: Float = 0f,
    val chargingHandleZ: Float = 0f,
    val leftHandX: Float = -0.022f,
    val leftHandY: Float = -0.036f,
    val leftHandZ: Float = -0.22f,
    val shellVisible: Boolean = false,
    val shellX: Float = 0f,
    val shellY: Float = 0f,
    val shellZ: Float = 0f,
    val shellRotX: Float = 0f
)

data class WeaponMountSpec(
    val hipOffset: Vec3,
    val adsOffset: Vec3,
    val muzzleLocal: Vec3,
    val ejectLocal: Vec3,
    val magRestPos: Vec3,
    val chargingRestZ: Float,
    val chargingHandOffset: Vec3,
    val leftHandRestPos: Vec3,
    val rightGripPos: Vec3,
    val idleRot: Vec3 = Vec3()
)

class GameEngine(context: Context) {
    companion object {
        private const val PREFS_NAME = "strikezone_prefs"
        private const val SETTINGS_STORAGE_KEY = "strikezone_settings_v1"
        private const val HUD_LAYOUT_STORAGE_KEY = "strikezone_hud_layout_v1"
        private const val LOADOUT_STORAGE_KEY = "strikezone_loadout_v1"

        val WEAPON_MOUNTS: Map<WeaponId, WeaponMountSpec> = mapOf(
            WeaponId.M4A1 to WeaponMountSpec(
                hipOffset = Vec3(0.20f, -0.185f, -0.44f),
                adsOffset = Vec3(0f, -0.074f, -0.25f),
                muzzleLocal = Vec3(0f, 0.01f, -0.71f),
                ejectLocal = Vec3(0.034f, 0.016f, -0.02f),
                magRestPos = Vec3(0f, -0.045f, -0.082f),
                chargingRestZ = 0.132f,
                chargingHandOffset = Vec3(-0.045f, 0.036f, 0.145f),
                leftHandRestPos = Vec3(-0.022f, -0.036f, -0.22f),
                rightGripPos = Vec3(0.01f, -0.058f, 0.088f)
            ),
            WeaponId.AK47 to WeaponMountSpec(
                hipOffset = Vec3(0.20f, -0.185f, -0.44f),
                adsOffset = Vec3(0f, -0.068f, -0.24f),
                muzzleLocal = Vec3(0f, 0.006f, -0.68f),
                ejectLocal = Vec3(0.032f, 0.018f, -0.015f),
                magRestPos = Vec3(0f, -0.042f, -0.085f),
                chargingRestZ = -0.025f,
                chargingHandOffset = Vec3(0.042f, 0.022f, -0.015f),
                leftHandRestPos = Vec3(-0.022f, -0.036f, -0.22f),
                rightGripPos = Vec3(0.01f, -0.058f, 0.088f)
            ),
            WeaponId.AK47_MYTHIC to WeaponMountSpec(
                hipOffset = Vec3(0.20f, -0.185f, -0.44f),
                adsOffset = Vec3(0f, -0.069f, -0.24f),
                muzzleLocal = Vec3(0f, 0.005f, -0.71f),
                ejectLocal = Vec3(0.032f, 0.018f, -0.015f),
                magRestPos = Vec3(0f, -0.044f, -0.085f),
                chargingRestZ = -0.03f,
                chargingHandOffset = Vec3(0.044f, 0.022f, -0.015f),
                leftHandRestPos = Vec3(-0.022f, -0.036f, -0.22f),
                rightGripPos = Vec3(0.01f, -0.058f, 0.088f)
            ),
            WeaponId.P90 to WeaponMountSpec(
                hipOffset = Vec3(0.19f, -0.18f, -0.42f),
                adsOffset = Vec3(0f, -0.095f, -0.21f),
                muzzleLocal = Vec3(0f, 0.026f, -0.44f),
                ejectLocal = Vec3(0.01f, -0.055f, 0.1f),
                magRestPos = Vec3(0f, 0.052f, 0.08f),
                chargingRestZ = -0.14f,
                chargingHandOffset = Vec3(-0.045f, 0.034f, -0.13f),
                leftHandRestPos = Vec3(-0.022f, -0.046f, -0.17f),
                rightGripPos = Vec3(0.01f, -0.058f, 0.015f)
            ),
            WeaponId.SHOTGUN to WeaponMountSpec(
                hipOffset = Vec3(0.20f, -0.19f, -0.45f),
                adsOffset = Vec3(0f, -0.056f, -0.26f),
                muzzleLocal = Vec3(0f, 0.018f, -0.64f),
                ejectLocal = Vec3(0.035f, 0.016f, -0.02f),
                magRestPos = Vec3(-0.03f, 0.006f, 0.0f),
                chargingRestZ = -0.32f,
                chargingHandOffset = Vec3(-0.022f, -0.036f, -0.31f),
                leftHandRestPos = Vec3(-0.022f, -0.036f, -0.31f),
                rightGripPos = Vec3(0.01f, -0.058f, 0.1f)
            ),
            WeaponId.AWP to WeaponMountSpec(
                hipOffset = Vec3(0.21f, -0.19f, -0.43f),
                adsOffset = Vec3(0f, -0.086f, -0.18f),
                muzzleLocal = Vec3(0f, 0.024f, -0.8f),
                ejectLocal = Vec3(0.035f, 0.028f, 0f),
                magRestPos = Vec3(0f, -0.05f, -0.065f),
                chargingRestZ = 0.06f,
                chargingHandOffset = Vec3(0.048f, 0.025f, 0.07f),
                leftHandRestPos = Vec3(-0.022f, -0.034f, -0.21f),
                rightGripPos = Vec3(0.01f, -0.058f, 0.13f)
            ),
            WeaponId.DEAGLE to WeaponMountSpec(
                hipOffset = Vec3(0.17f, -0.17f, -0.42f),
                adsOffset = Vec3(0f, -0.052f, -0.29f),
                muzzleLocal = Vec3(0f, 0.028f, -0.17f),
                ejectLocal = Vec3(0.024f, 0.036f, -0.02f),
                magRestPos = Vec3(0f, -0.066f, 0.058f),
                chargingRestZ = 0f,
                chargingHandOffset = Vec3(-0.028f, 0.036f, 0.025f),
                leftHandRestPos = Vec3(-0.018f, -0.068f, 0.036f),
                rightGripPos = Vec3(0.01f, -0.054f, 0.042f)
            ),
            WeaponId.MP5 to WeaponMountSpec(
                hipOffset = Vec3(0.195f, -0.18f, -0.43f),
                adsOffset = Vec3(0f, -0.074f, -0.21f),
                muzzleLocal = Vec3(0f, 0.008f, -0.45f),
                ejectLocal = Vec3(0.03f, 0.016f, -0.02f),
                magRestPos = Vec3(0f, -0.045f, -0.072f),
                chargingRestZ = -0.2f,
                chargingHandOffset = Vec3(-0.04f, 0.038f, -0.18f),
                leftHandRestPos = Vec3(-0.022f, -0.036f, -0.17f),
                rightGripPos = Vec3(0.01f, -0.058f, 0.068f)
            )
        )

        val MELEE_MOUNTS: Map<MeleeId, WeaponMountSpec> = mapOf(
            MeleeId.KNIFE to WeaponMountSpec(
                hipOffset = Vec3(0.20f, -0.155f, -0.42f),
                adsOffset = Vec3(0.20f, -0.155f, -0.42f),
                muzzleLocal = Vec3(0f, 0f, -0.35f),
                ejectLocal = Vec3(),
                magRestPos = Vec3(),
                chargingRestZ = 0f,
                chargingHandOffset = Vec3(),
                leftHandRestPos = Vec3(-0.22f, -0.06f, -0.11f),
                rightGripPos = Vec3(0.014f, -0.030f, 0.01f),
                idleRot = Vec3(0.24f, 0.36f, 0.38f)
            ),
            MeleeId.WRENCH to WeaponMountSpec(
                hipOffset = Vec3(0.23f, -0.175f, -0.44f),
                adsOffset = Vec3(0.23f, -0.175f, -0.44f),
                muzzleLocal = Vec3(0f, 0f, -0.35f),
                ejectLocal = Vec3(),
                magRestPos = Vec3(),
                chargingRestZ = 0f,
                chargingHandOffset = Vec3(),
                leftHandRestPos = Vec3(-0.24f, -0.085f, -0.14f),
                rightGripPos = Vec3(0.018f, -0.036f, 0.09f),
                idleRot = Vec3(0.92f, -0.14f, 0.16f)
            ),
            MeleeId.KATANA to WeaponMountSpec(
                hipOffset = Vec3(0.19f, -0.17f, -0.45f),
                adsOffset = Vec3(0.19f, -0.17f, -0.45f),
                muzzleLocal = Vec3(0f, 0f, -0.35f),
                ejectLocal = Vec3(),
                magRestPos = Vec3(),
                chargingRestZ = 0f,
                chargingHandOffset = Vec3(),
                leftHandRestPos = Vec3(-0.018f, -0.048f, 0.085f),
                rightGripPos = Vec3(0.015f, -0.025f, 0.00f),
                idleRot = Vec3(0.58f, 0.52f, -0.48f)
            )
        )

        val MEDKIT_HIP_OFFSET = Vec3(0f, -0.21f, -0.44f)
    }

    private data class WeaponAmmoState(var mag: Int, var reserve: Int)

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val rng = Random(System.nanoTime())

    val stateLock = Any()
    val sound = SoundEngine()
    val botManager = BotManager()
    val supplyDrops = SupplyDropManager()
    val vfx = VFXManager()

    var currentMap: MapBuildResult? = null
        private set
    var mapRevision: Int = 0
        private set

    // UI StateFlows
    private val _phase = MutableStateFlow(GamePhase.LOBBY)
    val phase: StateFlow<GamePhase> = _phase.asStateFlow()

    private val _hudSnapshot = MutableStateFlow(HudSnapshot())
    val hudSnapshot: StateFlow<HudSnapshot> = _hudSnapshot.asStateFlow()

    private val _lobbyUiState = MutableStateFlow(LobbyUiState())
    val lobbyUiState: StateFlow<LobbyUiState> = _lobbyUiState.asStateFlow()

    private val _settings = MutableStateFlow(loadSavedSettings())
    val settings: StateFlow<GameSettings> = _settings.asStateFlow()

    private val _hudLayout = MutableStateFlow(loadSavedHudLayout())
    val hudLayout: StateFlow<HudLayoutConfig> = _hudLayout.asStateFlow()

    private val _muted = MutableStateFlow(false)
    val muted: StateFlow<Boolean> = _muted.asStateFlow()

    private val _scoreboardVisible = MutableStateFlow(false)
    val scoreboardVisible: StateFlow<Boolean> = _scoreboardVisible.asStateFlow()

    private val _hitmarkerEvent = MutableStateFlow<HitmarkerEvent?>(null)
    val hitmarkerEvent: StateFlow<HitmarkerEvent?> = _hitmarkerEvent.asStateFlow()

    private val _bannerEvent = MutableStateFlow<UiBannerEvent?>(null)
    val bannerEvent: StateFlow<UiBannerEvent?> = _bannerEvent.asStateFlow()

    private val _damageFlashCount = MutableStateFlow(0L)
    val damageFlashCount: StateFlow<Long> = _damageFlashCount.asStateFlow()

    private val _victoryState = MutableStateFlow<VictoryUiState?>(null)
    val victoryState: StateFlow<VictoryUiState?> = _victoryState.asStateFlow()

    // Core match & loadout state
    var gamePhase: GamePhase = GamePhase.LOBBY
        private set
    private var savedLoadoutWeapons: Pair<WeaponId, WeaponId> = WeaponId.M4A1 to WeaponId.AWP
    var loadoutWeapons: Pair<WeaponId, WeaponId> = WeaponId.M4A1 to WeaponId.AWP
        private set
    var activeLobbySlot: Int = 0
        private set
    var selectedWeapon: WeaponId = WeaponId.M4A1
        private set
    var selectedMelee: MeleeId = MeleeId.KNIFE
        private set
    var lobbyShowcaseMode: String = "gun"
        private set
    var selectedSkin: SkinId = SkinId.MATTE_BLACK
        private set
    var selectedMap: MapId = MapId.NUKETOWN
        private set
    var selectedMode: GameMode = GameMode.TDM
        private set
    var lobbyViewMode: String = "main"
        private set

    // Camera & Lobby showcase transforms (read on GL thread)
    val cameraPos = Vec3(22f, 7.5f, 0f)
    var cameraPitch = 0f
        private set
    var cameraYaw = 0f
        private set
    var cameraRoll = 0f
        private set
    var cameraFov = 72f
        private set

    var lobbyOrbitAngle = 0f
        private set
    var lobbyIdleTime = 0f
        private set
    var lobbyDragYaw = 0.14f
        private set
    var lobbyAnchorYaw = 0.14f
        private set
    var lobbyWeaponSpinY = 0f
        private set
    var lobbyWeaponBobY = 0f
        private set

    var viewModelState = ViewModelAnimState()
        private set

    // Player physics state
    private val playerPos = Vec3()
    private val prevPlayerPos = Vec3()
    private val playerVelocity = Vec3()
    private val airVel = Vec3()
    private var playerVelY = 0f
    private var isGrounded = true
    private var coyoteTimer = 0f
    private var jumpBufferTimer = 0f
    private var jumpTakeoffSpring = 0f
    private var isCrouching = false
    private var slideTimer = 0f
    private var slideCooldown = 0f
    private val slideDir = Vec3(0f, 0f, -1f)
    private var currentEyeHeight = GameConstants.PLAYER_EYE_HEIGHT
    private var yaw = 0f
    private var pitch = 0f
    private var recoilPitch = 0f
    private var recoilYaw = 0f
    private var cameraShake = 0f
    private var lookSwayX = 0f
    private var lookSwayY = 0f

    private var playerHealth = 100f
    private val playerMaxHealth = 100f
    private var playerAlive = true
    private var playerRespawnTimer = 0f
    private var playerKills = 0
    private var playerDeaths = 0
    private val playerName = "YOU (GHOST)"

    private var activeSlot: Int = 0
    private var prevSlotBeforeMedkit: Int = 0
    private var activeWeapon: WeaponId = WeaponId.M4A1
    private val ammoState = HashMap<WeaponId, WeaponAmmoState>()
    private var medkitCount = 0
    private var isHealing = false
    private var healTimer = 0f
    private var nearbyCrate: SupplyCrate? = null
    private var nearbyLoot: GroundLootItem? = null

    private var fireCooldown = 0f
    private var isReloading = false
    private var reloadTimer = 0f
    private var shotgunReloadStage = 0 // 0=none, 1=cant, 2=insert shell, 3=pump
    private var shotgunStageTimer = 0f
    private var shotgunStageDuration = 0.24f
    private var shotgunInterruptToFire = false
    private var isSwapping = false
    private var swapTimer = 0f
    private val swapDuration = 0.68f
    private var swapTargetSlot = 0
    private var swapSwitched = false
    private var meleeAttackTimer = 0f
    private var meleeAttackDuration = 0.3f
    private var meleeAttackHeavy = false
    private var meleeHitEvaluated = false
    private var isAds = false
    private var autoAdsHoldTimer = 0f
    private var adsBlend = 0f
    private var weaponKickZ = 0f
    private var weaponKickRotX = 0f
    private var walkBobTime = 0f
    private var walkWeight = 0f
    private var sprintBlend = 0f
    private var isCurrentlySprinting = false
    private var lastStepSin = 0f
    private var landingDip = 0f
    var idleBreathTime = 0f
        private set
    private var playerStamina = 1f
    private var breathCooldown = 0f
    private var postSprintBreaths = 0
    private var heartbeatTimer = 0f
    private var deathElapsed = 0f
    private var deathStartEye = GameConstants.PLAYER_EYE_HEIGHT
    private var deathRollDir = 1f

    // Dynamic Muzzle Light (read on GL thread)
    val muzzleLightPos = Vec3()
    var muzzleLightIntensity = 0f
        private set
    var muzzleLightMythic = false
        private set

    // Match tracking
    private var blueScore = 0
    private var redScore = 0
    private var timeRemaining = GameConstants.MATCH_DURATION_SECONDS
    private var killFeed = ArrayList<KillFeedEntry>()
    private var killFeedSeq = 1
    private var eventSeq = 1L

    // Touch inputs
    private var touchMoveX = 0f
    private var touchMoveY = 0f
    private var firingHeld = false
    private var fireJustPressed = false
    private var fireJustReleased = false
    private var sniperAimPendingFire = false

    // FPS & HUD throttle
    private var fpsFrames = 0
    private var fpsAccum = 0f
    private var currentFps = 60
    private var hudThrottle = 0f

    // Reusable scratch vectors
    private val tmpForward = Vec3()
    private val tmpRight = Vec3()
    private val tmpUp = Vec3(0f, 1f, 0f)
    private val tmpTarget = Vec3()
    private val tmpRayDir = Vec3()
    private val tmpMuzzlePos = Vec3()
    private val tmpEjectPos = Vec3()
    private val tmpNormal = Vec3()
    private val tmpMapNormal = Vec3()
    private val tmpMagGrab = Vec3()

    init {
        for (id in GameConstants.WEAPON_ORDER) {
            val cfg = GameConstants.WEAPONS.getValue(id)
            ammoState[id] = WeaponAmmoState(cfg.magSize, cfg.reserveAmmo)
        }
        loadSavedLoadoutState()
        botManager.setDifficulty(_settings.value.botDifficulty)
        loadMapInternal(selectedMap)
        publishLobbyUi()
        emitHud()
    }

    // ==================== LOBBY & LOADOUT CONTROLS ====================

    fun setLobbySlot(slot: Int) = synchronized(stateLock) {
        activeLobbySlot = if (slot == 1) 1 else 0
        lobbyShowcaseMode = "gun"
        selectedWeapon = if (activeLobbySlot == 0) loadoutWeapons.first else loadoutWeapons.second
        saveLoadoutState()
        publishLobbyUi()
    }

    fun setLoadoutWeapon(weaponId: WeaponId, slot: Int = activeLobbySlot) = synchronized(stateLock) {
        val targetSlot = if (slot == 1) 1 else 0
        val currentFirst = loadoutWeapons.first
        val currentSecond = loadoutWeapons.second
        loadoutWeapons = if (targetSlot == 0) {
            if (currentSecond == weaponId) {
                weaponId to currentFirst
            } else {
                weaponId to currentSecond
            }
        } else {
            if (currentFirst == weaponId) {
                currentSecond to weaponId
            } else {
                currentFirst to weaponId
            }
        }
        savedLoadoutWeapons = loadoutWeapons
        selectedWeapon = weaponId
        lobbyShowcaseMode = "gun"
        activeWeapon = if (activeLobbySlot == 0) loadoutWeapons.first else loadoutWeapons.second
        if (gamePhase != GamePhase.LOBBY) {
            switchToSlotInternal(targetSlot, immediate = true)
        }
        saveLoadoutState()
        publishLobbyUi()
        emitHud()
    }

    fun setMelee(meleeId: MeleeId) = synchronized(stateLock) {
        selectedMelee = meleeId
        lobbyShowcaseMode = "melee"
        if (gamePhase != GamePhase.LOBBY && activeSlot == 2) {
            switchToSlotInternal(2, immediate = true)
        }
        saveLoadoutState()
        publishLobbyUi()
        emitHud()
    }

    fun setSkin(skinId: SkinId) = synchronized(stateLock) {
        selectedSkin = skinId
        saveLoadoutState()
        publishLobbyUi()
    }

    fun setMap(mapId: MapId) = synchronized(stateLock) {
        if (selectedMap != mapId || currentMap == null) {
            selectedMap = mapId
            loadMapInternal(mapId)
        }
        saveLoadoutState()
        publishLobbyUi()
        emitHud()
    }

    fun setMode(mode: GameMode) = synchronized(stateLock) {
        selectedMode = mode
        saveLoadoutState()
        publishLobbyUi()
        emitHud()
    }

    fun setLobbyViewMode(mode: String) = synchronized(stateLock) {
        lobbyViewMode = if (mode == "loadout") "loadout" else "main"
        lobbyDragYaw = if (lobbyViewMode == "main") 0.14f else 0f
        lobbyAnchorYaw = lobbyDragYaw
        lobbyWeaponSpinY = 0f
        publishLobbyUi()
    }

    fun addLobbyDragYaw(dx: Float) = synchronized(stateLock) {
        if (gamePhase != GamePhase.LOBBY) return@synchronized
        lobbyDragYaw += dx * 0.0085f
    }

    fun toggleMute(): Boolean = synchronized(stateLock) {
        val nowMuted = sound.toggleMute()
        _muted.value = nowMuted
        saveLoadoutState()
        nowMuted
    }

    fun toggleScoreboard(visible: Boolean? = null) {
        val next = visible ?: !_scoreboardVisible.value
        _scoreboardVisible.value = next
    }

    // ==================== MATCH LIFECYCLE ====================

    fun deployMatch() = synchronized(stateLock) {
        val map = currentMap ?: return@synchronized
        sound.start()
        sound.playDeploy()

        gamePhase = GamePhase.PLAYING
        _phase.value = GamePhase.PLAYING
        _scoreboardVisible.value = false
        _victoryState.value = null

        blueScore = 0
        redScore = 0
        playerKills = 0
        playerDeaths = 0
        timeRemaining = GameConstants.MATCH_DURATION_SECONDS
        killFeed.clear()
        vfx.clear()
        supplyDrops.reset()

        for (id in GameConstants.WEAPON_ORDER) {
            val cfg = GameConstants.WEAPONS.getValue(id)
            ammoState[id] = WeaponAmmoState(cfg.magSize, cfg.reserveAmmo)
        }
        medkitCount = 0
        isHealing = false
        healTimer = 0f
        autoAdsHoldTimer = 0f
        nearbyCrate = null
        nearbyLoot = null
        isSwapping = false
        isReloading = false
        shotgunReloadStage = 0
        shotgunStageTimer = 0f
        shotgunInterruptToFire = false
        meleeAttackTimer = 0f
        meleeHitEvaluated = false
        fireJustPressed = false
        fireJustReleased = false
        sniperAimPendingFire = false
        loadoutWeapons = savedLoadoutWeapons
        activeWeapon = loadoutWeapons.first

        if (selectedMode == GameMode.KNIVES) {
            prevSlotBeforeMedkit = 2
            switchToSlotInternal(2, immediate = true)
        } else {
            prevSlotBeforeMedkit = 0
            switchToSlotInternal(0, immediate = true)
        }

        spawnPlayer(map)
        botManager.spawnMatchBots(selectedMode, map, _settings.value.botDifficulty)
        updateViewModelState(0f)
        emitHud()
    }

    fun pauseGame() = synchronized(stateLock) {
        if (gamePhase != GamePhase.PLAYING) return@synchronized
        gamePhase = GamePhase.PAUSED
        isAds = false
        autoAdsHoldTimer = 0f
        firingHeld = false
        fireJustPressed = false
        fireJustReleased = false
        sniperAimPendingFire = false
        touchMoveX = 0f
        touchMoveY = 0f
        _phase.value = GamePhase.PAUSED
        emitHud()
    }

    fun resumeGame() = synchronized(stateLock) {
        if (gamePhase != GamePhase.PAUSED) return@synchronized
        gamePhase = GamePhase.PLAYING
        _phase.value = GamePhase.PLAYING
    }

    fun returnToLobby() = synchronized(stateLock) {
        gamePhase = GamePhase.LOBBY
        lobbyViewMode = "main"
        lobbyDragYaw = 0.14f
        lobbyAnchorYaw = lobbyDragYaw
        lobbyWeaponSpinY = 0f
        firingHeld = false
        fireJustPressed = false
        fireJustReleased = false
        sniperAimPendingFire = false
        touchMoveX = 0f
        touchMoveY = 0f
        _scoreboardVisible.value = false
        _victoryState.value = null
        _phase.value = GamePhase.LOBBY

        botManager.clear()
        supplyDrops.reset()
        vfx.clear()
        medkitCount = 0
        isHealing = false
        healTimer = 0f
        isAds = false
        autoAdsHoldTimer = 0f
        loadoutWeapons = savedLoadoutWeapons
        selectedWeapon = if (activeLobbySlot == 0) loadoutWeapons.first else loadoutWeapons.second
        activeWeapon = loadoutWeapons.first
        cameraFov = 72f
        viewModelState = viewModelState.copy(visible = false)
        publishLobbyUi()
        emitHud()
    }

    // ==================== PLAYER TOUCH INPUT HOOKS ====================

    fun setTouchMove(nx: Float, ny: Float) = synchronized(stateLock) {
        touchMoveX = Math3D.clamp(nx, -1f, 1f)
        touchMoveY = Math3D.clamp(ny, -1f, 1f)
    }

    fun addTouchLook(dx: Float, dy: Float) = synchronized(stateLock) {
        if (gamePhase != GamePhase.PLAYING || !playerAlive) return@synchronized
        val effectiveAds = isAds || (_settings.value.autoAdsOnFire && autoAdsHoldTimer > 0f)
        val zoomScale = if (effectiveAds) {
            if (activeWeapon == WeaponId.AWP) 0.36f else 0.65f
        } else {
            1.0f
        }
        val sens = (_settings.value.sensitivity * 0.001f) * 1.85f * zoomScale
        yaw -= dx * sens
        pitch = Math3D.clamp(pitch - dy * sens, -1.42f, 1.42f)
        val swayScale = if (effectiveAds) 0.25f else 1.0f
        lookSwayX = Math3D.clamp(lookSwayX - dx * sens * 0.12f * swayScale, -0.038f, 0.038f)
        lookSwayY = Math3D.clamp(lookSwayY + dy * sens * 0.10f * swayScale, -0.030f, 0.030f)
    }

    fun setTouchFire(active: Boolean) = synchronized(stateLock) {
        if (active && !firingHeld) {
            fireJustPressed = true
        } else if (!active && firingHeld) {
            fireJustReleased = true
        }
        firingHeld = active
    }

    fun setTouchAds(active: Boolean) = synchronized(stateLock) {
        if (gamePhase != GamePhase.PLAYING) return@synchronized
        if (activeSlot == 2) {
            isAds = false
            if (active) triggerMeleeAttackInternal(true)
            return@synchronized
        }
        if (activeSlot == 3) {
            isAds = false
            return@synchronized
        }
        if (active && !isReloading) isAds = true
        else if (!active) isAds = false
    }

    fun toggleTouchAds() = synchronized(stateLock) {
        if (gamePhase != GamePhase.PLAYING) return@synchronized
        if (activeSlot == 2) {
            isAds = false
            triggerMeleeAttackInternal(true)
            return@synchronized
        }
        if (activeSlot == 3) {
            isAds = false
            return@synchronized
        }
        isAds = !isAds
    }

    fun triggerJump() = synchronized(stateLock) {
        if (gamePhase == GamePhase.PLAYING && playerAlive) {
            jumpBufferTimer = 0.13f
        }
    }

    fun triggerCrouchOrSlide() = synchronized(stateLock) {
        if (gamePhase != GamePhase.PLAYING || !playerAlive) return@synchronized
        val movingForward = touchMoveY < -0.35f
        val sprintingOrFast = touchMoveY < -0.75f
        if (isGrounded && slideTimer <= 0f && slideCooldown <= 0f && (sprintingOrFast || movingForward)) {
            slideTimer = GameConstants.PLAYER_SLIDE_DURATION
            slideCooldown = 0.72f
            isCrouching = false
            playerStamina = max(0f, playerStamina - 0.14f)
            val f = -touchMoveY
            val r = touchMoveX
            tmpForward.set(-sin(yaw), 0f, -cos(yaw))
            tmpRight.set(cos(yaw), 0f, -sin(yaw))
            slideDir.set(0f, 0f, 0f).addScaled(tmpForward, f).addScaled(tmpRight, r)
            if (slideDir.lengthSq() < 0.01f) {
                slideDir.copyFrom(tmpForward)
            } else {
                slideDir.normalize()
            }
            sound.playSlide()
            return@synchronized
        }
        isCrouching = !isCrouching
    }

    fun triggerReload() = synchronized(stateLock) {
        triggerReloadInternal()
    }

    fun triggerInteract() = synchronized(stateLock) {
        val map = currentMap ?: return@synchronized
        if (gamePhase != GamePhase.PLAYING || !playerAlive) return@synchronized
        val crate = nearbyCrate
        if (crate != null) {
            supplyDrops.openCrate(crate, map, selectedMode, loadoutWeapons, sound)
            nearbyCrate = null
            emitBanner("SUPPLY CRATE OPENED!", 0, true)
            emitHud()
            return@synchronized
        }
        val loot = nearbyLoot
        if (loot != null) {
            pickupLootInternal(loot)
            nearbyLoot = null
            emitHud()
        }
    }

    fun triggerHeal() = synchronized(stateLock) {
        if (gamePhase != GamePhase.PLAYING || !playerAlive || medkitCount <= 0 || isHealing) {
            return@synchronized
        }
        if (playerHealth >= playerMaxHealth) {
            emitBanner("HEALTH ALREADY FULL (100 HP)", 0, false)
            return@synchronized
        }
        if (activeSlot != 3) {
            switchToSlotInternal(3, immediate = true)
        }
        isHealing = true
        healTimer = GameConstants.MEDKIT_USE_DURATION
        isAds = false
        autoAdsHoldTimer = 0f
        sniperAimPendingFire = false
        sound.playMedkitHeal()
        emitHud()
    }

    fun switchToSlot(slot: Int, immediate: Boolean = false) = synchronized(stateLock) {
        switchToSlotInternal(slot, immediate)
        emitHud()
    }

    // ==================== SETTINGS & HUD LAYOUT PERSISTENCE ====================

    fun updateSettings(
        graphicsQuality: GraphicsQuality? = null,
        targetFps: Int? = null,
        sensitivity: Float? = null,
        botDifficulty: BotDifficulty? = null,
        autoAdsOnFire: Boolean? = null
    ) = synchronized(stateLock) {
        val cur = _settings.value
        val next = cur.copy(
            graphicsQuality = graphicsQuality ?: cur.graphicsQuality,
            targetFps = targetFps ?: cur.targetFps,
            sensitivity = sensitivity?.let { Math3D.clamp(it, 1f, 10f) } ?: cur.sensitivity,
            botDifficulty = botDifficulty ?: cur.botDifficulty,
            autoAdsOnFire = autoAdsOnFire ?: cur.autoAdsOnFire
        )
        _settings.value = next
        if (botDifficulty != null) {
            botManager.setDifficulty(botDifficulty)
        }
        saveSettings(next)
    }

    fun setHudLayout(layout: HudLayoutConfig) = synchronized(stateLock) {
        val sanitized = HashMap<HudControlId, HudControlPlacement>()
        for (id in HudControlId.entries) {
            val p = layout[id] ?: GameConstants.DEFAULT_HUD_LAYOUT.getValue(id)
            sanitized[id] = HudControlPlacement(
                xPct = Math3D.clamp(p.xPct, 4f, 96f),
                yPct = Math3D.clamp(p.yPct, 8f, 95f),
                scale = Math3D.clamp(p.scale, 0.65f, 1.5f)
            )
        }
        _hudLayout.value = sanitized
        saveHudLayout(sanitized)
    }

    fun resetHudLayout(): HudLayoutConfig = synchronized(stateLock) {
        val fresh = GameConstants.DEFAULT_HUD_LAYOUT.mapValues { it.value.copy() }
        _hudLayout.value = fresh
        saveHudLayout(fresh)
        fresh
    }

    // ==================== SIMULATION STEP (CALLED FROM GL THREAD) ====================

    fun stepSimulation(rawDt: Float) = synchronized(stateLock) {
        val dt = Math3D.clamp(rawDt, 0.001f, 0.05f)
        fpsFrames++
        fpsAccum += rawDt
        if (fpsAccum >= 0.4f) {
            currentFps = (fpsFrames / max(0.01f, fpsAccum)).roundToInt()
            fpsFrames = 0
            fpsAccum = 0f
        }

        if (gamePhase == GamePhase.LOBBY) {
            updateLobby(dt)
            return@synchronized
        }
        if (gamePhase != GamePhase.PLAYING) {
            return@synchronized
        }

        timeRemaining = max(0f, timeRemaining - dt)
        if (timeRemaining <= 0f) {
            finishMatchInternal()
            return@synchronized
        }

        if (!playerAlive) {
            playerVelocity.set(0f, 0f, 0f)
            updatePlayerDeath(dt)
            playerRespawnTimer -= dt
            if (playerRespawnTimer <= 0f) {
                currentMap?.let { spawnPlayer(it) }
            }
        } else {
            prevPlayerPos.copyFrom(playerPos)
            updatePlayerMovement(dt)
            if (dt > 0.001f) {
                playerVelocity.set(
                    (playerPos.x - prevPlayerPos.x) / dt,
                    0f,
                    (playerPos.z - prevPlayerPos.z) / dt
                )
            }
            updateWeaponSystem(dt)
        }

        val map = currentMap
        if (map != null) {
            supplyDrops.update(dt, map, sound) { msg ->
                emitBanner(msg, 0, true)
            }

            if (playerAlive) {
                nearbyCrate = supplyDrops.getNearestUnopenedCrate(playerPos, 3.2f)
                nearbyLoot = supplyDrops.getNearestLoot(playerPos, 2.2f)

                val loot = nearbyLoot
                if (loot != null && nearbyCrate == null) {
                    val dx = loot.position.x - playerPos.x
                    val dz = loot.position.z - playerPos.z
                    if (dx * dx + dz * dz < 1.55f * 1.55f) {
                        if (loot.kind == LootKind.MEDKIT && medkitCount < GameConstants.MAX_MEDKITS) {
                            pickupLootInternal(loot)
                            nearbyLoot = null
                        } else if (selectedMode != GameMode.KNIVES &&
                            loot.kind == LootKind.AMMO &&
                            loot.weaponId != null &&
                            (loadoutWeapons.first == loot.weaponId || loadoutWeapons.second == loot.weaponId)
                        ) {
                            pickupLootInternal(loot)
                            nearbyLoot = null
                        }
                    }
                }
            } else {
                nearbyCrate = null
                nearbyLoot = null
            }

            val isTeamMode = selectedMode == GameMode.TDM || selectedMode == GameMode.KNIVES
            val playerTeam = if (isTeamMode) Team.BLUE else Team.FFA
            tmpTarget.set(playerPos.x, playerPos.y + currentEyeHeight, playerPos.z)
            botManager.update(
                dt = dt,
                map = map,
                playerBasePos = playerPos,
                playerEyePos = tmpTarget,
                playerEyeHeight = currentEyeHeight,
                playerYaw = yaw,
                playerVelocity = playerVelocity,
                playerAlive = playerAlive,
                playerTeam = playerTeam,
                mode = selectedMode,
                playerLoadout = loadoutWeapons,
                supplyDrops = supplyDrops,
                vfx = vfx,
                sound = sound,
                onDamagePlayer = { dmg, attacker, headshot -> applyPlayerDamage(dmg, attacker, headshot) },
                onBotKilledBot = { killer, victim, headshot -> handleBotKilledBot(killer, victim, headshot) }
            )
        }

        vfx.update(dt) {
            if (playerAlive && activeSlot < 2) {
                sound.playCasingClink()
            }
        }
        if (muzzleLightIntensity > 0f) {
            muzzleLightIntensity = max(0f, muzzleLightIntensity - dt * 14f)
        }

        val nowMs = System.currentTimeMillis()
        if (killFeed.isNotEmpty() && nowMs - killFeed[0].timestampMs > 6500L) {
            killFeed = ArrayList(killFeed.filter { nowMs - it.timestampMs <= 6500L })
        }

        hudThrottle += dt
        if (hudThrottle >= 0.05f) {
            hudThrottle = 0f
            emitHud()
        }
    }

    // ==================== INTERNAL GAMEPLAY IMPLEMENTATION ====================

    private fun loadMapInternal(mapId: MapId) {
        currentMap = MapBuilder.buildMap(mapId)
        mapRevision++
    }

    private fun publishLobbyUi() {
        _lobbyUiState.value = LobbyUiState(
            lobbyViewMode = lobbyViewMode,
            activeLobbySlot = activeLobbySlot,
            loadoutWeapons = loadoutWeapons,
            selectedWeapon = selectedWeapon,
            selectedMelee = selectedMelee,
            lobbyShowcaseMode = lobbyShowcaseMode,
            selectedSkin = selectedSkin,
            selectedMap = selectedMap,
            selectedMode = selectedMode
        )
    }

    private fun emitBanner(text: String, points: Int, highlight: Boolean) {
        _bannerEvent.value = UiBannerEvent(eventSeq++, text, points, highlight)
    }

    private fun emitHitmarker(headshot: Boolean, killed: Boolean) {
        _hitmarkerEvent.value = HitmarkerEvent(eventSeq++, headshot, killed)
    }

    private fun updateLobby(dt: Float) {
        lobbyOrbitAngle += dt * 0.14f
        lobbyIdleTime += dt
        val radius = 22f
        val camX = cos(lobbyOrbitAngle) * radius
        val camY = 7.5f
        val camZ = sin(lobbyOrbitAngle) * radius
        cameraPos.set(camX, camY, camZ)

        // Compute lookAt(0, 2.2, 0) yaw & pitch matching YXZ camera convention (forward = (-sin(yaw), 0, -cos(yaw)))
        val dx = -camX
        val dy = 2.2f - camY
        val dz = -camZ
        val horiz = hypot(dx, dz)
        cameraYaw = kotlin.math.atan2(-dx, -dz)
        cameraPitch = kotlin.math.atan2(dy, max(0.001f, horiz))
        cameraRoll = 0f
        cameraFov = 72f

        lobbyAnchorYaw = Math3D.damp(lobbyAnchorYaw, lobbyDragYaw, 10f, dt)
        if (lobbyViewMode == "main") {
            lobbyWeaponSpinY = 0f
            lobbyWeaponBobY = 0f
        } else {
            lobbyWeaponSpinY += dt * 0.55f
            lobbyWeaponBobY = sin(lobbyIdleTime * 2.1f) * 0.015f
        }
    }

    private fun spawnPlayer(map: MapBuildResult) {
        val isTeamMode = selectedMode == GameMode.TDM || selectedMode == GameMode.KNIVES
        val pool = if (isTeamMode) map.blueSpawns else map.ffaSpawns
        val spawn = pool[rng.nextInt(pool.size)]
        playerPos.copyFrom(spawn)
        prevPlayerPos.copyFrom(spawn)
        playerVelocity.set(0f, 0f, 0f)
        airVel.set(0f, 0f, 0f)
        playerVelY = 0f
        isGrounded = true
        coyoteTimer = 0f
        jumpBufferTimer = 0f
        jumpTakeoffSpring = 0f
        isCrouching = false
        slideTimer = 0f
        walkWeight = 0f
        sprintBlend = 0f
        adsBlend = 0f
        autoAdsHoldTimer = 0f
        isHealing = false
        healTimer = 0f
        cameraRoll = 0f
        landingDip = 0f
        deathElapsed = 0f
        currentEyeHeight = GameConstants.PLAYER_EYE_HEIGHT
        cameraFov = 72f
        playerHealth = playerMaxHealth
        playerStamina = 1f
        breathCooldown = 0f
        postSprintBreaths = 0
        heartbeatTimer = 0f
        muzzleLightIntensity = 0f
        playerAlive = true
        yaw = if (spawn.x < 0f) -PI.toFloat() / 2f else PI.toFloat() / 2f
        pitch = 0f
        recoilPitch = 0f
        recoilYaw = 0f
        lookSwayX = 0f
        lookSwayY = 0f
        cameraPos.set(playerPos.x, playerPos.y + currentEyeHeight, playerPos.z)
        cameraPitch = pitch
        cameraYaw = yaw
    }

    private fun updatePlayerDeath(dt: Float) {
        deathElapsed += dt
        val t = min(1f, deathElapsed / 0.56f)
        val ease = 1f - (1f - t).pow(2.5f)
        val bounce = if (t > 0.7f) sin(((t - 0.7f) / 0.3f) * PI.toFloat()) * 0.07f else 0f

        currentEyeHeight = Math3D.lerp(deathStartEye, GameConstants.PLAYER_DEATH_EYE_HEIGHT, ease) + bounce
        cameraShake = Math3D.damp(cameraShake, 0f, 10f, dt)
        cameraPos.set(playerPos.x, playerPos.y + currentEyeHeight, playerPos.z)
        cameraPitch = Math3D.clamp(pitch + 0.36f * ease, -1.48f, 1.48f)
        cameraYaw = yaw + deathRollDir * 0.22f * ease
        cameraRoll = deathRollDir * 0.88f * ease
        cameraFov = Math3D.damp(cameraFov, 72f, 8f, dt)

        viewModelState = viewModelState.copy(
            visible = true,
            posY = -0.45f * ease,
            rotX = 0.45f * ease,
            rotZ = deathRollDir * 0.75f * ease
        )
    }

    private fun updatePlayerMovement(dt: Float) {
        val map = currentMap ?: return
        if (slideCooldown > 0f) slideCooldown -= dt
        if (coyoteTimer > 0f) coyoteTimer = max(0f, coyoteTimer - dt)
        if (jumpBufferTimer > 0f) jumpBufferTimer = max(0f, jumpBufferTimer - dt)

        val moveSpeedMult = when (activeSlot) {
            2 -> GameConstants.MELEES.getValue(selectedMelee).moveSpeedMult
            3 -> 1.12f
            else -> GameConstants.WEAPONS.getValue(activeWeapon).moveSpeedMult
        }

        var sliding = slideTimer > 0f
        val sprinting = !sliding && !isCrouching && touchMoveY < -0.75f
        isCurrentlySprinting = sprinting

        var inputF = -touchMoveY
        var inputR = touchMoveX
        val len = hypot(inputF, inputR)
        if (len > 1f) {
            inputF /= len
            inputR /= len
        }

        tmpForward.set(-sin(yaw), 0f, -cos(yaw))
        tmpRight.set(cos(yaw), 0f, -sin(yaw))

        val baseSpeed = when {
            isCrouching -> GameConstants.PLAYER_CROUCH_SPEED
            sprinting -> GameConstants.PLAYER_SPRINT_SPEED
            else -> GameConstants.PLAYER_WALK_SPEED
        }
        val effectiveAds = isAds || (_settings.value.autoAdsOnFire && autoAdsHoldTimer > 0f)
        val groundSpeed = baseSpeed * moveSpeedMult * (if (effectiveAds) 0.78f else 1.0f)

        if (jumpBufferTimer > 0f && (isGrounded || coyoteTimer > 0f)) {
            jumpBufferTimer = 0f
            coyoteTimer = 0f
            playerVelY = GameConstants.PLAYER_JUMP_VELOCITY
            isGrounded = false
            isCrouching = false
            jumpTakeoffSpring = -0.058f
            playerStamina = max(0f, playerStamina - 0.10f)
            sound.playJumpTakeoff()

            if (sliding) {
                val t = max(0f, slideTimer / GameConstants.PLAYER_SLIDE_DURATION)
                val slideSpeed = Math3D.lerp(GameConstants.PLAYER_WALK_SPEED * 0.9f, GameConstants.PLAYER_SLIDE_SPEED, t * t)
                airVel.copyFrom(slideDir).set(slideDir.x * slideSpeed * 0.94f, 0f, slideDir.z * slideSpeed * 0.94f)
                slideTimer = 0f
                sliding = false
            } else {
                airVel.set(0f, 0f, 0f)
                    .addScaled(tmpForward, inputF * groundSpeed)
                    .addScaled(tmpRight, inputR * groundSpeed)
            }
        }

        if (sliding) {
            slideTimer -= dt
            val t = max(0f, slideTimer / GameConstants.PLAYER_SLIDE_DURATION)
            val slideSpeed = Math3D.lerp(GameConstants.PLAYER_WALK_SPEED * 0.9f, GameConstants.PLAYER_SLIDE_SPEED, t * t)
            playerPos.addScaled(slideDir, slideSpeed * dt)
            playerPos.addScaled(tmpRight, inputR * 2.2f * dt)
        } else if (isGrounded) {
            playerPos.addScaled(tmpForward, inputF * groundSpeed * dt)
            playerPos.addScaled(tmpRight, inputR * groundSpeed * dt)
            airVel.set(0f, 0f, 0f)
                .addScaled(tmpForward, inputF * groundSpeed)
                .addScaled(tmpRight, inputR * groundSpeed)
        } else {
            val drag = kotlin.math.exp(-1.15f * dt)
            airVel.x *= drag
            airVel.z *= drag
            tmpTarget.set(0f, 0f, 0f).addScaled(tmpForward, inputF).addScaled(tmpRight, inputR)
            if (tmpTarget.lengthSq() > 0.001f) {
                tmpTarget.normalize()
                val curAirLen = airVel.length()
                val maxAirSpeed = max(GameConstants.PLAYER_SPRINT_SPEED * 1.12f, curAirLen)
                airVel.addScaled(tmpTarget, 13.5f * dt)
                val newLen = airVel.length()
                if (newLen > maxAirSpeed && newLen > 1e-4f) {
                    val s = maxAirSpeed / newLen
                    airVel.x *= s; airVel.y *= s; airVel.z *= s
                }
            }
            playerPos.addScaled(airVel, dt)
        }

        val wasGrounded = isGrounded
        val prevVelY = playerVelY
        playerVelY -= GameConstants.GRAVITY * dt
        playerPos.y += playerVelY * dt

        val bodyH = when {
            sliding -> GameConstants.PLAYER_SLIDE_HEIGHT + 0.25f
            isCrouching -> GameConstants.PLAYER_CROUCH_HEIGHT + 0.25f
            else -> GameConstants.PLAYER_EYE_HEIGHT + 0.15f
        }
        val groundY = Math3D.resolveCircleMovement(
            playerPos,
            GameConstants.PLAYER_RADIUS,
            bodyH,
            map.colliders,
            map.worldBounds
        )
        if (playerPos.y <= groundY) {
            playerPos.y = groundY
            playerVelY = 0f
            isGrounded = true
            coyoteTimer = 0.12f
            if (!wasGrounded && prevVelY < -3.0f) {
                val impactSpeed = abs(prevVelY)
                landingDip = -min(0.16f, impactSpeed * 0.016f)
                sound.playLandImpact(impactSpeed)
            }
        } else {
            isGrounded = false
        }

        landingDip = Math3D.damp(landingDip, 0f, 12f, dt)
        jumpTakeoffSpring = Math3D.damp(jumpTakeoffSpring, 0f, 15f, dt)

        val targetEye = when {
            sliding -> GameConstants.PLAYER_SLIDE_HEIGHT
            isCrouching -> GameConstants.PLAYER_CROUCH_HEIGHT
            else -> GameConstants.PLAYER_EYE_HEIGHT
        }
        currentEyeHeight = Math3D.damp(currentEyeHeight, targetEye, 16f, dt)

        recoilPitch = Math3D.damp(recoilPitch, 0f, 12f, dt)
        recoilYaw = Math3D.damp(recoilYaw, 0f, 12f, dt)
        cameraShake = Math3D.damp(cameraShake, 0f, 16f, dt)

        val moving = len > 0.1f && isGrounded && !sliding
        walkWeight = Math3D.damp(walkWeight, if (moving) 1f else 0f, 11f, dt)
        idleBreathTime += dt

        // Stamina & realistic breathing / low-HP heartbeat
        if (sprinting && moving) {
            playerStamina = max(0f, playerStamina - dt * 0.20f)
            if (playerStamina < 0.55f) {
                postSprintBreaths = max(postSprintBreaths, 2)
            }
        } else {
            val recoverRate = if (moving) 0.14f else 0.24f
            playerStamina = min(1f, playerStamina + dt * recoverRate)
        }

        if (breathCooldown > 0f) breathCooldown -= dt
        if (breathCooldown <= 0f) {
            when {
                playerStamina < 0.28f || (playerHealth < 35f && (sprinting || moving)) -> {
                    sound.playPlayerBreath(heavy = true, volume = 0.58f)
                    breathCooldown = 0.78f
                }
                (sprinting && playerStamina < 0.72f) || postSprintBreaths > 0 -> {
                    sound.playPlayerBreath(heavy = playerStamina < 0.45f, volume = 0.44f)
                    if (!sprinting && postSprintBreaths > 0) postSprintBreaths--
                    breathCooldown = 0.92f
                }
            }
        }

        if (playerHealth < 35f && playerAlive) {
            heartbeatTimer -= dt
            if (heartbeatTimer <= 0f) {
                val urgency = (35f - playerHealth) / 35f
                sound.playLowHpHeartbeat(0.45f + urgency * 0.35f)
                heartbeatTimer = Math3D.lerp(1.05f, 0.58f, urgency)
            }
        } else {
            heartbeatTimer = 0f
        }

        if (moving) {
            val strideFreq = when {
                sprinting -> 13.8f
                isCrouching -> 7.6f
                else -> 10.0f
            }
            walkBobTime += dt * strideFreq
            val stepSin = sin(walkBobTime)
            if ((lastStepSin < 0f && stepSin >= 0f) || (lastStepSin > 0f && stepSin <= 0f)) {
                sound.playFootstep(sprinting)
            }
            lastStepSin = stepSin
        }

        val bobAtten = walkWeight * (1f - adsBlend * 0.82f)
        val bobVertAmp = if (sprinting) 0.095f else if (isCrouching) 0.038f else 0.064f
        val bobVert = (abs(sin(walkBobTime)) - 0.5f) * bobVertAmp * bobAtten
        val bobHoriz = cos(walkBobTime) * (if (sprinting) 0.044f else 0.024f) * bobAtten
        val stepRoll = sin(walkBobTime) * (if (sprinting) 0.017f else 0.0085f) * bobAtten
        val stepPitch = cos(walkBobTime * 2f) * (if (sprinting) 0.0085f else 0.004f) * bobAtten
        val strafeRoll = -inputR * 0.016f * (1f - adsBlend * 0.65f)

        val targetRoll = if (sliding) -0.075f else stepRoll + strafeRoll
        cameraRoll = Math3D.damp(cameraRoll, targetRoll, 14f, dt)

        val shakeX = (rng.nextFloat() - 0.5f) * cameraShake
        val shakeY = (rng.nextFloat() - 0.5f) * cameraShake

        cameraPos.set(
            playerPos.x + tmpRight.x * bobHoriz,
            playerPos.y + currentEyeHeight + landingDip + jumpTakeoffSpring + bobVert,
            playerPos.z + tmpRight.z * bobHoriz
        )
        cameraPitch = Math3D.clamp(pitch + recoilPitch + stepPitch + shakeY, -1.48f, 1.48f)
        cameraYaw = yaw + recoilYaw + shakeX
    }

    private fun updateWeaponSystem(dt: Float) {
        if (isSwapping) {
            swapTimer -= dt
            val swapProgress = Math3D.clamp(1f - swapTimer / swapDuration, 0f, 1f)
            if (swapProgress >= 0.34f && !swapSwitched) {
                swapSwitched = true
                activeSlot = swapTargetSlot
                if (activeSlot == 0 || activeSlot == 1) {
                    activeWeapon = if (activeSlot == 0) loadoutWeapons.first else loadoutWeapons.second
                }
                sound.playWeaponEquip()
            }
            if (swapTimer <= 0f) {
                isSwapping = false
                swapTimer = 0f
            }
        }

        if (fireCooldown > 0f) fireCooldown -= dt

        // SLOT 4: MEDKIT
        if (activeSlot == 3) {
            isAds = false
            autoAdsHoldTimer = 0f
            sniperAimPendingFire = false
            fireJustReleased = false
            adsBlend = Math3D.damp(adsBlend, 0f, 14f, dt)
            cameraFov = Math3D.damp(cameraFov, 72f, 12f, dt)

            if (fireJustPressed) {
                fireJustPressed = false
                if (!isHealing && medkitCount > 0 && playerHealth < playerMaxHealth) {
                    isHealing = true
                    healTimer = GameConstants.MEDKIT_USE_DURATION
                    sound.playMedkitHeal()
                } else if (playerHealth >= playerMaxHealth) {
                    emitBanner("HEALTH ALREADY FULL (100 HP)", 0, false)
                }
            }

            if (isHealing) {
                healTimer -= dt
                if (healTimer <= 0f) {
                    isHealing = false
                    healTimer = 0f
                    playerHealth = min(playerMaxHealth, playerHealth + GameConstants.MEDKIT_HEAL_AMOUNT)
                    medkitCount = max(0, medkitCount - 1)
                    sound.playLootPickup()
                    emitBanner("RESTORED +${GameConstants.MEDKIT_HEAL_AMOUNT.toInt()} HP", 0, true)
                    if (medkitCount <= 0) {
                        val backSlot = if (selectedMode == GameMode.KNIVES) 2 else prevSlotBeforeMedkit
                        switchToSlotInternal(backSlot, immediate = false)
                    }
                }
            }

            updateViewModelState(dt)
            return
        }

        // SLOT 3: MELEE
        if (activeSlot == 2) {
            isAds = false
            autoAdsHoldTimer = 0f
            sniperAimPendingFire = false
            adsBlend = Math3D.damp(adsBlend, 0f, 14f, dt)
            cameraFov = Math3D.damp(cameraFov, 72f, 12f, dt)
            weaponKickZ = Math3D.damp(weaponKickZ, 0f, 16f, dt)
            weaponKickRotX = Math3D.damp(weaponKickRotX, 0f, 14f, dt)

            val wantsLightSwing = fireJustPressed || firingHeld
            fireJustPressed = false
            fireJustReleased = false
            if (wantsLightSwing && !isSwapping && fireCooldown <= 0f && meleeAttackTimer <= 0f) {
                triggerMeleeAttackInternal(false)
            }

            if (meleeAttackTimer > 0f) {
                meleeAttackTimer -= dt
                val swingP = Math3D.clamp(1f - meleeAttackTimer / max(0.01f, meleeAttackDuration), 0f, 1f)
                if (swingP >= 0.28f && !meleeHitEvaluated) {
                    meleeHitEvaluated = true
                    evaluateMeleeHit()
                }
                if (meleeAttackTimer <= 0f) meleeAttackTimer = 0f
            }

            val wantsTacSprint = isCurrentlySprinting && walkWeight > 0.35f && !isSwapping && meleeAttackTimer <= 0f
            sprintBlend = Math3D.damp(sprintBlend, if (wantsTacSprint) 1f else 0f, 10f, dt)
            updateViewModelState(dt)
            return
        }

        // SLOT 1 / 2: FIREARM
        val cfg = GameConstants.WEAPONS.getValue(activeWeapon)
        val ammo = ammoState.getValue(activeWeapon)

        val justPressed = fireJustPressed
        val justReleased = fireJustReleased
        fireJustPressed = false
        fireJustReleased = false

        val isSniperReleaseMode = cfg.isSniperScope && _settings.value.autoAdsOnFire
        if (!isSniperReleaseMode) {
            sniperAimPendingFire = false
        }
        val wantsFire = when {
            isSniperReleaseMode -> false
            cfg.automatic -> firingHeld
            else -> justPressed
        }

        if (isReloading) {
            if (activeWeapon == WeaponId.SHOTGUN) {
                if ((wantsFire || firingHeld) && ammo.mag > 0 && shotgunReloadStage < 3) {
                    shotgunInterruptToFire = true
                    if (shotgunReloadStage == 1) {
                        shotgunReloadStage = 3
                        shotgunStageDuration = 0.20f
                        shotgunStageTimer = 0.20f
                    }
                }
                shotgunStageTimer -= dt
                if (shotgunStageTimer <= 0f) {
                    when (shotgunReloadStage) {
                        1 -> {
                            shotgunReloadStage = 2
                            shotgunStageDuration = 0.36f
                            shotgunStageTimer = 0.36f
                            sound.playShotgunShellInsert()
                        }
                        2 -> {
                            if (ammo.mag < cfg.magSize && ammo.reserve > 0) {
                                ammo.mag++
                                ammo.reserve--
                            }
                            if (shotgunInterruptToFire || ammo.mag >= cfg.magSize || ammo.reserve <= 0) {
                                shotgunReloadStage = 3
                                shotgunStageDuration = 0.40f
                                shotgunStageTimer = 0.40f
                                sound.playShotgunPump()
                            } else {
                                shotgunStageDuration = 0.36f
                                shotgunStageTimer = 0.36f
                                sound.playShotgunShellInsert()
                            }
                        }
                        else -> {
                            isReloading = false
                            shotgunReloadStage = 0
                            shotgunStageTimer = 0f
                            reloadTimer = 0f
                            if (shotgunInterruptToFire && ammo.mag > 0) {
                                shotgunInterruptToFire = false
                                firePlayerWeapon(effectiveAds = false)
                            }
                            shotgunInterruptToFire = false
                        }
                    }
                }
            } else {
                reloadTimer -= dt
                if (reloadTimer <= 0f) {
                    val needed = cfg.magSize - ammo.mag
                    val transfer = min(needed, ammo.reserve)
                    ammo.mag += transfer
                    ammo.reserve -= transfer
                    isReloading = false
                }
            }
        }

        if (isSniperReleaseMode) {
            if (justPressed && !isReloading && !isSwapping) {
                if (ammo.mag > 0) {
                    sniperAimPendingFire = true
                    autoAdsHoldTimer = 0.20f
                } else if (fireCooldown <= 0f) {
                    fireCooldown = 0.35f
                    sound.playEmptyClick()
                    if (ammo.reserve > 0) triggerReloadInternal()
                }
            }
            if (sniperAimPendingFire && firingHeld && !isReloading && !isSwapping) {
                autoAdsHoldTimer = 0.20f
            }
            if (justReleased && sniperAimPendingFire) {
                sniperAimPendingFire = false
                if (!isReloading && !isSwapping && fireCooldown <= 0f) {
                    if (ammo.mag > 0) {
                        autoAdsHoldTimer = 0.24f
                        firePlayerWeapon(effectiveAds = isAds || adsBlend >= 0.35f)
                    } else {
                        fireCooldown = 0.35f
                        sound.playEmptyClick()
                        if (ammo.reserve > 0) triggerReloadInternal()
                    }
                }
            }
        } else if (_settings.value.autoAdsOnFire && !isReloading && !isSwapping) {
            if (wantsFire || (firingHeld && !cfg.automatic)) {
                autoAdsHoldTimer = if (cfg.automatic) 0.16f else 0.34f
            }
        }
        if (autoAdsHoldTimer > 0f) {
            autoAdsHoldTimer = max(0f, autoAdsHoldTimer - dt)
        }

        val allowAds = (isAds || (_settings.value.autoAdsOnFire && autoAdsHoldTimer > 0f)) && !isReloading && !isSwapping

        if (!isSniperReleaseMode && wantsFire && !isReloading && !isSwapping && fireCooldown <= 0f) {
            if (ammo.mag > 0) {
                firePlayerWeapon(allowAds)
            } else {
                fireCooldown = 0.35f
                sound.playEmptyClick()
                if (ammo.reserve > 0) triggerReloadInternal()
            }
        }

        adsBlend = Math3D.damp(adsBlend, if (allowAds) 1f else 0f, cfg.adsSpeed, dt)
        val adsEase = adsBlend * adsBlend * (3f - 2f * adsBlend)
        val sprintFovBoost = if (isCurrentlySprinting && walkWeight > 0.35f && !allowAds) 4.2f else if (slideTimer > 0f && !allowAds) 5.5f else 0f
        cameraFov = Math3D.damp(cameraFov, Math3D.lerp(72f + sprintFovBoost, cfg.adsFov, adsEase), 12f, dt)

        weaponKickZ = Math3D.damp(weaponKickZ, 0f, 16f, dt)
        weaponKickRotX = Math3D.damp(weaponKickRotX, 0f, 14f, dt)

        val wantsTacSprint = isCurrentlySprinting && walkWeight > 0.35f && !firingHeld && !allowAds && !isReloading && !isSwapping && fireCooldown <= 0f
        sprintBlend = Math3D.damp(sprintBlend, if (wantsTacSprint) 1f else 0f, 10f, dt)

        updateViewModelState(dt)
    }

    private fun updateViewModelState(dt: Float) {
        if (dt > 0f) {
            lookSwayX = Math3D.damp(lookSwayX, 0f, 12f, dt)
            lookSwayY = Math3D.damp(lookSwayY, 0f, 12f, dt)
        }
        val swayAtten = 1f - adsBlend * 0.78f

        if (activeSlot == 3) {
            val wAmp = walkWeight
            val swayX = cos(walkBobTime) * 0.016f * wAmp
            val swayY = abs(sin(walkBobTime)) * 0.02f * wAmp
            val breathY = sin(idleBreathTime * 1.9f) * 0.0025f
            val healBob = if (isHealing) {
                val hpProgress = Math3D.clamp(1f - healTimer / GameConstants.MEDKIT_USE_DURATION, 0f, 1f)
                sin(hpProgress * PI.toFloat() * 3f) * 0.018f
            } else 0f

            viewModelState = ViewModelAnimState(
                visible = true,
                slot = 3,
                weaponId = activeWeapon,
                meleeId = selectedMelee,
                posX = MEDKIT_HIP_OFFSET.x + swayX + lookSwayX * 0.55f,
                posY = MEDKIT_HIP_OFFSET.y - (swayY + breathY - landingDip * 0.25f - healBob) + (if (isHealing) 0.025f else 0f) + lookSwayY * 0.55f,
                posZ = MEDKIT_HIP_OFFSET.z + (if (isHealing) 0.04f else 0f),
                rotX = (if (isHealing) 0.14f else 0f) - lookSwayY * 0.7f,
                rotY = (if (isHealing) sin(idleBreathTime * 6f) * 0.05f else 0f) + lookSwayX * 0.9f,
                rotZ = sin(walkBobTime) * 0.03f * wAmp - lookSwayX * 0.6f
            )
            return
        }

        if (activeSlot == 2) {
            val mount = MELEE_MOUNTS.getValue(selectedMelee)
            val wAmp = walkWeight
            val swayX = cos(walkBobTime) * (0.02f + sprintBlend * 0.024f) * wAmp
            val swayY = abs(sin(walkBobTime)) * (0.024f + sprintBlend * 0.026f) * wAmp
            val breathY = sin(idleBreathTime * 1.9f) * 0.0028f

            var px = mount.hipOffset.x + swayX - 0.04f * sprintBlend
            var py = mount.hipOffset.y - (swayY + breathY + 0.02f * sprintBlend - landingDip * 0.28f)
            var pz = mount.hipOffset.z + 0.02f * sprintBlend

            val slideCant = if (slideTimer > 0f) 0.32f else 0f
            val walkRoll = sin(walkBobTime) * 0.044f * wAmp
            val walkPitch = cos(walkBobTime * 2f) * 0.026f * wAmp

            var extraRotX = 0f
            var extraRotY = 0f
            var extraRotZ = 0f

            if (isSwapping) {
                val sp = Math3D.clamp(1f - swapTimer / swapDuration, 0f, 1f)
                if (sp < 0.34f) {
                    val down = sp / 0.34f
                    val easeDown = down * down
                    py -= 0.34f * easeDown
                    extraRotX = -0.62f * easeDown
                    extraRotZ = 0.28f * easeDown
                } else {
                    val up = (sp - 0.34f) / 0.66f
                    val easeLift = 1f - (1f - min(1f, up / 0.48f)).pow(3f)
                    py -= 0.34f * (1f - easeLift)
                    extraRotX = -0.48f * (1f - easeLift) + sin(up * PI.toFloat()) * 0.14f
                    extraRotZ = 0.35f * sin(up * PI.toFloat())
                }
            } else if (meleeAttackTimer > 0f) {
                val swingP = Math3D.clamp(1f - meleeAttackTimer / max(0.01f, meleeAttackDuration), 0f, 1f)
                val lunge = if (swingP < 0.3f) swingP / 0.3f else 1f - (swingP - 0.3f) / 0.7f
                val easeStrike = when {
                    swingP < 0.18f -> -sin((swingP / 0.18f) * PI.toFloat() * 0.5f) * 0.42f
                    swingP < 0.40f -> Math3D.lerp(-0.42f, 1.0f, (swingP - 0.18f) / 0.22f)
                    else -> 1.0f - (swingP - 0.40f) / 0.60f
                }

                when (selectedMelee) {
                    MeleeId.KNIFE -> if (meleeAttackHeavy) {
                        // Aggressive forward plunge / rip
                        pz -= 0.22f * lunge
                        px -= 0.08f * max(0f, easeStrike)
                        py += 0.06f * max(0f, -easeStrike) - 0.06f * max(0f, easeStrike)
                        extraRotX = -0.95f * easeStrike
                        extraRotY = 0.28f * easeStrike
                        extraRotZ = 0.45f * easeStrike
                    } else {
                        // Snappy CQB diagonal slash
                        pz -= 0.14f * lunge
                        px -= 0.19f * easeStrike
                        py -= 0.05f * max(0f, easeStrike)
                        extraRotX = -0.32f * easeStrike
                        extraRotY = 1.05f * easeStrike
                        extraRotZ = 0.95f * easeStrike
                    }
                    MeleeId.WRENCH -> if (meleeAttackHeavy) {
                        // High overhead wind-up -> crushing vertical pipe-wrench slam
                        val windup = if (swingP < 0.24f) swingP / 0.24f else 1f - min(1f, (swingP - 0.24f) / 0.18f)
                        val smash = max(0f, easeStrike)
                        pz -= 0.16f * lunge
                        px -= 0.10f * smash
                        py += 0.14f * windup - 0.18f * smash
                        extraRotX = 0.55f * windup - 1.65f * smash
                        extraRotY = 0.32f * smash
                        extraRotZ = 0.36f * smash
                    } else {
                        // Heavy horizontal cross-body bash
                        pz -= 0.14f * lunge
                        px -= 0.22f * easeStrike
                        py -= 0.04f * max(0f, easeStrike)
                        extraRotX = -0.45f * easeStrike
                        extraRotY = 0.85f * easeStrike
                        extraRotZ = 1.15f * easeStrike
                    }
                    MeleeId.KATANA -> if (meleeAttackHeavy) {
                        // Jodan overhead draw -> deep vertical iaido cleave
                        val overhead = if (swingP < 0.25f) swingP / 0.25f else 1f - min(1f, (swingP - 0.25f) / 0.18f)
                        val cleave = max(0f, easeStrike)
                        pz -= 0.24f * lunge
                        px -= 0.12f * overhead - 0.06f * cleave
                        py += 0.16f * overhead - 0.22f * cleave
                        extraRotX = 0.72f * overhead - 1.75f * cleave
                        extraRotY = 0.42f * cleave
                        extraRotZ = 0.48f * overhead + 0.38f * cleave
                    } else {
                        // Wide diagonal kesa-giri sweep
                        pz -= 0.16f * lunge
                        px -= 0.26f * easeStrike
                        py -= 0.08f * max(0f, easeStrike)
                        extraRotX = -0.45f * easeStrike
                        extraRotY = 1.35f * easeStrike
                        extraRotZ = 1.15f * easeStrike
                    }
                }
            }

            viewModelState = ViewModelAnimState(
                visible = true,
                slot = 2,
                weaponId = activeWeapon,
                meleeId = selectedMelee,
                posX = px + lookSwayX * 0.65f,
                posY = py + lookSwayY * 0.65f,
                posZ = pz,
                rotX = mount.idleRot.x + extraRotX + walkPitch + 0.12f * sprintBlend - lookSwayY * 0.85f,
                rotY = mount.idleRot.y + extraRotY + 0.32f * sprintBlend + lookSwayX * 1.15f,
                rotZ = mount.idleRot.z + extraRotZ + slideCant + walkRoll - 0.16f * sprintBlend - lookSwayX * 0.75f,
                leftHandX = mount.leftHandRestPos.x,
                leftHandY = mount.leftHandRestPos.y,
                leftHandZ = mount.leftHandRestPos.z
            )
            return
        }

        // FIREARM (SLOT 0 / 1)
        val cfg = GameConstants.WEAPONS.getValue(activeWeapon)
        val mount = WEAPON_MOUNTS.getValue(activeWeapon)
        val hideForScope = cfg.isSniperScope && adsBlend > 0.78f && !isSwapping

        val wAmp = walkWeight * (1f - adsBlend * 0.88f)
        val swayX = cos(walkBobTime) * (0.019f + sprintBlend * 0.025f) * wAmp
        val swayY = abs(sin(walkBobTime)) * (0.022f + sprintBlend * 0.026f) * wAmp
        val breathY = sin(idleBreathTime * 1.9f) * 0.0026f * (1f - adsBlend * 0.75f)
        val airLagY = if (!isGrounded) Math3D.clamp(-playerVelY * 0.0038f, -0.028f, 0.022f) * (1f - adsBlend * 0.7f) else 0f

        var px = Math3D.lerp(mount.hipOffset.x, mount.adsOffset.x, adsBlend) + swayX - 0.055f * sprintBlend
        var py = Math3D.lerp(mount.hipOffset.y, mount.adsOffset.y, adsBlend) - (swayY + breathY + 0.034f * sprintBlend - landingDip * 0.28f - airLagY)
        var pz = Math3D.lerp(mount.hipOffset.z, mount.adsOffset.z, adsBlend) + weaponKickZ + 0.024f * sprintBlend

        val allowAds = (isAds || (_settings.value.autoAdsOnFire && autoAdsHoldTimer > 0f)) && !isReloading && !isSwapping
        val slideCant = if (slideTimer > 0f && !allowAds) 0.34f else 0f
        val walkRoll = sin(walkBobTime) * 0.042f * wAmp
        val walkPitch = cos(walkBobTime * 2f) * 0.025f * wAmp

        var extraRotX = 0f
        var extraRotY = 0f
        var extraRotZ = 0f
        var magVisible = true
        var magX = mount.magRestPos.x
        var magY = mount.magRestPos.y
        var magZ = mount.magRestPos.z
        var magRotX = 0f
        var magRotY = 0f
        var magRotZ = 0f
        var chZ = mount.chargingRestZ
        var lhX = mount.leftHandRestPos.x
        var lhY = mount.leftHandRestPos.y
        var lhZ = mount.leftHandRestPos.z
        var shellVisible = false
        var shellX = 0f
        var shellY = 0f
        var shellZ = 0f
        var shellRotX = 0f

        if (isSwapping) {
            val sp = Math3D.clamp(1f - swapTimer / swapDuration, 0f, 1f)
            if (sp < 0.34f) {
                val down = sp / 0.34f
                val easeDown = down * down
                py -= 0.34f * easeDown
                pz += 0.06f * easeDown
                extraRotX = -0.62f * easeDown
                extraRotZ = 0.25f * easeDown
            } else {
                val up = (sp - 0.34f) / 0.66f
                val lift = min(1f, up / 0.36f)
                val easeLift = 1f - (1f - lift).pow(3f)
                py -= 0.34f * (1f - easeLift)
                extraRotX = -0.45f * (1f - easeLift) + sin(up * PI.toFloat()) * 0.08f
                extraRotY = 0.22f * sin(up * PI.toFloat())
                extraRotZ = 0.32f * sin(up * PI.toFloat())

                when {
                    up < 0.28f -> {
                        val k = up / 0.28f
                        lhX = Math3D.lerp(mount.leftHandRestPos.x, mount.chargingHandOffset.x, k)
                        lhY = Math3D.lerp(mount.leftHandRestPos.y, mount.chargingHandOffset.y, k)
                        lhZ = Math3D.lerp(mount.leftHandRestPos.z, mount.chargingHandOffset.z, k)
                    }
                    up < 0.56f -> {
                        val pull = (up - 0.28f) / 0.28f
                        val pullZ = pull * 0.056f
                        chZ = mount.chargingRestZ + pullZ
                        lhX = mount.chargingHandOffset.x
                        lhY = mount.chargingHandOffset.y
                        lhZ = mount.chargingHandOffset.z + pullZ
                    }
                    up < 0.72f -> {
                        val snap = 1f - (up - 0.56f) / 0.16f
                        val pullZ = snap * 0.056f
                        chZ = mount.chargingRestZ + pullZ
                        lhX = mount.chargingHandOffset.x
                        lhY = mount.chargingHandOffset.y
                        lhZ = mount.chargingHandOffset.z + pullZ * 0.6f
                    }
                    else -> {
                        val ret = (up - 0.72f) / 0.28f
                        lhX = Math3D.lerp(mount.chargingHandOffset.x, mount.leftHandRestPos.x, ret)
                        lhY = Math3D.lerp(mount.chargingHandOffset.y, mount.leftHandRestPos.y, ret)
                        lhZ = Math3D.lerp(mount.chargingHandOffset.z, mount.leftHandRestPos.z, ret)
                    }
                }
            }
        } else if (isReloading) {
            if (activeWeapon == WeaponId.SHOTGUN) {
                val sp = Math3D.clamp(1f - shotgunStageTimer / max(0.01f, shotgunStageDuration), 0f, 1f)
                when (shotgunReloadStage) {
                    1 -> {
                        // Cant shotgun sideways/upward to expose bottom tubular loading gate
                        val e = sp * sp * (3f - 2f * sp)
                        px -= 0.045f * e
                        py += 0.025f * e
                        extraRotX = 0.24f * e
                        extraRotY = 0.28f * e
                        extraRotZ = 0.56f * e
                        lhX = Math3D.lerp(mount.leftHandRestPos.x, 0.015f, e)
                        lhY = Math3D.lerp(mount.leftHandRestPos.y, -0.22f, e)
                        lhZ = Math3D.lerp(mount.leftHandRestPos.z, -0.02f, e)
                    }
                    2 -> {
                        // Shell-by-shell feed from below into bottom receiver port
                        val feedKick = if (sp > 0.55f) sin(((sp - 0.55f) / 0.45f) * PI.toFloat()) * 0.014f else 0f
                        px -= 0.045f
                        py += 0.025f + feedKick
                        extraRotX = 0.24f + feedKick * 1.4f
                        extraRotY = 0.28f
                        extraRotZ = 0.56f

                        val handUp = if (sp < 0.68f) {
                            val t = sp / 0.68f
                            1f - (1f - t).pow(2f)
                        } else {
                            1f - (sp - 0.68f) / 0.32f
                        }
                        lhX = Math3D.lerp(0.015f, 0.0f, handUp)
                        lhY = Math3D.lerp(-0.22f, -0.055f, handUp)
                        lhZ = Math3D.lerp(-0.02f, -0.042f, handUp)

                        shellVisible = sp < 0.72f
                        val sLift = min(1f, sp / 0.68f)
                        val sEase = 1f - (1f - sLift).pow(2.2f)
                        shellX = 0f
                        shellY = Math3D.lerp(-0.18f, -0.018f, sEase)
                        shellZ = Math3D.lerp(-0.015f, -0.048f, sEase)
                        shellRotX = Math3D.lerp(0.75f, 1.48f, sEase)
                    }
                    else -> {
                        // Stage 3: Level back & rack pump forend backward then slam forward
                        val levelOut = min(1f, sp / 0.35f)
                        val cantRemain = 1f - levelOut * levelOut
                        px -= 0.045f * cantRemain
                        py += 0.025f * cantRemain
                        extraRotX = 0.24f * cantRemain
                        extraRotY = 0.28f * cantRemain
                        extraRotZ = 0.56f * cantRemain

                        val pumpSlide = when {
                            sp < 0.25f -> 0f
                            sp < 0.58f -> ((sp - 0.25f) / 0.33f) * 0.078f
                            sp < 0.85f -> (1f - (sp - 0.58f) / 0.27f) * 0.078f
                            else -> 0f
                        }
                        chZ = mount.chargingRestZ + pumpSlide
                        if (sp < 0.25f) {
                            val k = sp / 0.25f
                            lhX = Math3D.lerp(0.015f, mount.leftHandRestPos.x, k)
                            lhY = Math3D.lerp(-0.22f, mount.leftHandRestPos.y, k)
                            lhZ = Math3D.lerp(-0.02f, mount.leftHandRestPos.z, k)
                        } else {
                            lhX = mount.leftHandRestPos.x
                            lhY = mount.leftHandRestPos.y
                            lhZ = mount.leftHandRestPos.z + pumpSlide
                        }
                    }
                }
            } else {
                val p = Math3D.clamp(1f - reloadTimer / cfg.reloadTime, 0f, 1f)
                val cant = sin(p * PI.toFloat())
                when (activeWeapon) {
                    WeaponId.P90 -> {
                        // Top-mounted transparent mag lifts UPWARD (+Y) off top rail, swaps, snaps down, then side-charges
                        px -= 0.025f * cant
                        py -= 0.022f * cant
                        extraRotX = 0.14f * cant
                        extraRotY = 0.26f * cant
                        extraRotZ = 0.24f * cant
                        tmpMagGrab.set(mount.magRestPos.x - 0.016f, mount.magRestPos.y + 0.022f, mount.magRestPos.z - 0.02f)
                        val magOutY = mount.magRestPos.y + 0.18f
                        when {
                            p < 0.16f -> {
                                val k = p / 0.16f
                                lhX = Math3D.lerp(mount.leftHandRestPos.x, tmpMagGrab.x, k)
                                lhY = Math3D.lerp(mount.leftHandRestPos.y, tmpMagGrab.y, k)
                                lhZ = Math3D.lerp(mount.leftHandRestPos.z, tmpMagGrab.z, k)
                            }
                            p < 0.44f -> {
                                val k = (p - 0.16f) / 0.28f
                                val lift = k * k
                                magVisible = p < 0.40f
                                magY = Math3D.lerp(mount.magRestPos.y, magOutY, lift)
                                magZ = Math3D.lerp(mount.magRestPos.z, mount.magRestPos.z - 0.03f, lift)
                                magRotX = -0.26f * lift
                                lhX = tmpMagGrab.x
                                lhY = Math3D.lerp(tmpMagGrab.y, magOutY + 0.03f, lift)
                                lhZ = tmpMagGrab.z
                            }
                            p < 0.70f -> {
                                val k = (p - 0.44f) / 0.26f
                                val seat = 1f - (1f - k).pow(2.5f)
                                magVisible = p > 0.46f
                                magY = Math3D.lerp(magOutY, mount.magRestPos.y, seat)
                                magZ = Math3D.lerp(mount.magRestPos.z - 0.03f, mount.magRestPos.z, seat)
                                magRotX = -0.26f * (1f - seat)
                                lhX = tmpMagGrab.x
                                lhY = Math3D.lerp(magOutY + 0.03f, tmpMagGrab.y, seat)
                                lhZ = tmpMagGrab.z
                            }
                            p < 0.88f -> {
                                val r = (p - 0.70f) / 0.18f
                                when {
                                    r < 0.36f -> {
                                        val k = r / 0.36f
                                        lhX = Math3D.lerp(tmpMagGrab.x, mount.chargingHandOffset.x, k)
                                        lhY = Math3D.lerp(tmpMagGrab.y, mount.chargingHandOffset.y, k)
                                        lhZ = Math3D.lerp(tmpMagGrab.z, mount.chargingHandOffset.z, k)
                                    }
                                    r < 0.72f -> {
                                        val pull = ((r - 0.36f) / 0.36f) * 0.048f
                                        chZ = mount.chargingRestZ + pull
                                        lhX = mount.chargingHandOffset.x
                                        lhY = mount.chargingHandOffset.y
                                        lhZ = mount.chargingHandOffset.z + pull
                                    }
                                    else -> {
                                        val snap = (1f - (r - 0.72f) / 0.28f) * 0.048f
                                        chZ = mount.chargingRestZ + snap
                                        lhX = mount.chargingHandOffset.x
                                        lhY = mount.chargingHandOffset.y
                                        lhZ = mount.chargingHandOffset.z + snap * 0.5f
                                    }
                                }
                            }
                            else -> {
                                val k = (p - 0.88f) / 0.12f
                                lhX = Math3D.lerp(mount.chargingHandOffset.x, mount.leftHandRestPos.x, k)
                                lhY = Math3D.lerp(mount.chargingHandOffset.y, mount.leftHandRestPos.y, k)
                                lhZ = Math3D.lerp(mount.chargingHandOffset.z, mount.leftHandRestPos.z, k)
                            }
                        }
                    }
                    WeaponId.DEAGLE -> {
                        // Sidearm cants sideways, chrome mag drops down-back along grip angle, then full slide racks
                        px -= 0.035f * cant
                        py += 0.015f * cant
                        extraRotX = 0.22f * cant
                        extraRotY = 0.24f * cant
                        extraRotZ = 0.48f * cant
                        tmpMagGrab.set(mount.magRestPos.x - 0.012f, mount.magRestPos.y - 0.048f, mount.magRestPos.z + 0.012f)
                        when {
                            p < 0.14f -> {
                                val k = p / 0.14f
                                lhX = Math3D.lerp(mount.leftHandRestPos.x, tmpMagGrab.x, k)
                                lhY = Math3D.lerp(mount.leftHandRestPos.y, tmpMagGrab.y, k)
                                lhZ = Math3D.lerp(mount.leftHandRestPos.z, tmpMagGrab.z, k)
                            }
                            p < 0.42f -> {
                                val k = (p - 0.14f) / 0.28f
                                val drop = k * k
                                magVisible = p < 0.37f
                                magY = mount.magRestPos.y - 0.20f * drop
                                magZ = mount.magRestPos.z + 0.055f * drop
                                magRotX = -0.26f
                                lhX = tmpMagGrab.x
                                lhY = tmpMagGrab.y - 0.18f * drop
                                lhZ = tmpMagGrab.z + 0.048f * drop
                            }
                            p < 0.68f -> {
                                val k = (p - 0.42f) / 0.26f
                                val ease = 1f - (1f - k).pow(2.5f)
                                magVisible = p > 0.45f
                                magY = Math3D.lerp(mount.magRestPos.y - 0.20f, mount.magRestPos.y, ease)
                                magZ = Math3D.lerp(mount.magRestPos.z + 0.055f, mount.magRestPos.z, ease)
                                magRotX = -0.26f * (1f - ease)
                                lhX = tmpMagGrab.x
                                lhY = Math3D.lerp(tmpMagGrab.y - 0.18f, tmpMagGrab.y, ease)
                                lhZ = Math3D.lerp(tmpMagGrab.z + 0.048f, tmpMagGrab.z, ease)
                            }
                            p < 0.88f -> {
                                val r = (p - 0.68f) / 0.20f
                                when {
                                    r < 0.35f -> {
                                        val k = r / 0.35f
                                        lhX = Math3D.lerp(tmpMagGrab.x, mount.chargingHandOffset.x, k)
                                        lhY = Math3D.lerp(tmpMagGrab.y, mount.chargingHandOffset.y, k)
                                        lhZ = Math3D.lerp(tmpMagGrab.z, mount.chargingHandOffset.z, k)
                                    }
                                    r < 0.70f -> {
                                        val pull = ((r - 0.35f) / 0.35f) * 0.052f
                                        chZ = mount.chargingRestZ + pull
                                        lhX = mount.chargingHandOffset.x
                                        lhY = mount.chargingHandOffset.y
                                        lhZ = mount.chargingHandOffset.z + pull
                                    }
                                    else -> {
                                        val snap = (1f - (r - 0.70f) / 0.30f) * 0.052f
                                        chZ = mount.chargingRestZ + snap
                                        lhX = mount.chargingHandOffset.x
                                        lhY = mount.chargingHandOffset.y
                                        lhZ = mount.chargingHandOffset.z + snap * 0.5f
                                    }
                                }
                            }
                            else -> {
                                val k = (p - 0.88f) / 0.12f
                                lhX = Math3D.lerp(mount.chargingHandOffset.x, mount.leftHandRestPos.x, k)
                                lhY = Math3D.lerp(mount.chargingHandOffset.y, mount.leftHandRestPos.y, k)
                                lhZ = Math3D.lerp(mount.chargingHandOffset.z, mount.leftHandRestPos.z, k)
                            }
                        }
                    }
                    WeaponId.AK47, WeaponId.AK47_MYTHIC -> {
                        // Rock-and-lock curved mag tilt (+X pitch swings bottom forward) + right-side bolt cycle
                        px -= 0.032f * cant
                        py -= 0.016f * cant
                        extraRotX = 0.20f * cant
                        extraRotY = 0.34f * cant
                        extraRotZ = 0.38f * cant
                        tmpMagGrab.set(mount.magRestPos.x - 0.018f, mount.magRestPos.y - 0.072f, mount.magRestPos.z - 0.012f)
                        val magOutY = mount.magRestPos.y - 0.19f
                        when {
                            p < 0.15f -> {
                                val k = p / 0.15f
                                lhX = Math3D.lerp(mount.leftHandRestPos.x, tmpMagGrab.x, k)
                                lhY = Math3D.lerp(mount.leftHandRestPos.y, tmpMagGrab.y, k)
                                lhZ = Math3D.lerp(mount.leftHandRestPos.z, tmpMagGrab.z, k)
                            }
                            p < 0.42f -> {
                                val k = (p - 0.15f) / 0.27f
                                val drop = k * k
                                magVisible = p < 0.38f
                                magRotX = 0.58f * min(1f, k * 1.4f)
                                magY = Math3D.lerp(mount.magRestPos.y, magOutY, drop)
                                magZ = Math3D.lerp(mount.magRestPos.z, mount.magRestPos.z - 0.045f, drop)
                                lhX = tmpMagGrab.x
                                lhY = Math3D.lerp(tmpMagGrab.y, magOutY - 0.055f, drop)
                                lhZ = Math3D.lerp(tmpMagGrab.z, tmpMagGrab.z - 0.04f, drop)
                            }
                            p < 0.68f -> {
                                val k = (p - 0.42f) / 0.26f
                                val ease = 1f - (1f - k).pow(2.4f)
                                magVisible = p > 0.45f
                                magRotX = 0.52f * (1f - ease)
                                magY = Math3D.lerp(magOutY, mount.magRestPos.y, ease)
                                magZ = Math3D.lerp(mount.magRestPos.z - 0.045f, mount.magRestPos.z, ease)
                                lhX = tmpMagGrab.x
                                lhY = Math3D.lerp(magOutY - 0.055f, tmpMagGrab.y, ease)
                                lhZ = Math3D.lerp(tmpMagGrab.z - 0.04f, tmpMagGrab.z, ease)
                            }
                            p < 0.88f -> {
                                val r = (p - 0.68f) / 0.20f
                                when {
                                    r < 0.38f -> {
                                        val k = r / 0.38f
                                        lhX = Math3D.lerp(tmpMagGrab.x, mount.chargingHandOffset.x, k)
                                        lhY = Math3D.lerp(tmpMagGrab.y, mount.chargingHandOffset.y, k)
                                        lhZ = Math3D.lerp(tmpMagGrab.z, mount.chargingHandOffset.z, k)
                                    }
                                    r < 0.72f -> {
                                        val pull = ((r - 0.38f) / 0.34f) * 0.062f
                                        chZ = mount.chargingRestZ + pull
                                        lhX = mount.chargingHandOffset.x
                                        lhY = mount.chargingHandOffset.y
                                        lhZ = mount.chargingHandOffset.z + pull
                                    }
                                    else -> {
                                        val snap = (1f - (r - 0.72f) / 0.28f) * 0.062f
                                        chZ = mount.chargingRestZ + snap
                                        lhX = mount.chargingHandOffset.x
                                        lhY = mount.chargingHandOffset.y
                                        lhZ = mount.chargingHandOffset.z + snap * 0.4f
                                    }
                                }
                            }
                            else -> {
                                val k = (p - 0.88f) / 0.12f
                                lhX = Math3D.lerp(mount.chargingHandOffset.x, mount.leftHandRestPos.x, k)
                                lhY = Math3D.lerp(mount.chargingHandOffset.y, mount.leftHandRestPos.y, k)
                                lhZ = Math3D.lerp(mount.chargingHandOffset.z, mount.leftHandRestPos.z, k)
                            }
                        }
                    }
                    WeaponId.MP5 -> {
                        // Curved mag drop + authentic forward cocking-tube HK Slap!
                        px -= 0.03f * cant
                        py -= 0.015f * cant
                        extraRotX = 0.16f * cant
                        extraRotY = 0.30f * cant
                        extraRotZ = 0.36f * cant
                        tmpMagGrab.set(mount.magRestPos.x - 0.016f, mount.magRestPos.y - 0.064f, mount.magRestPos.z)
                        val magOutY = mount.magRestPos.y - 0.18f
                        when {
                            p < 0.16f -> {
                                val k = p / 0.16f
                                lhX = Math3D.lerp(mount.leftHandRestPos.x, tmpMagGrab.x, k)
                                lhY = Math3D.lerp(mount.leftHandRestPos.y, tmpMagGrab.y, k)
                                lhZ = Math3D.lerp(mount.leftHandRestPos.z, tmpMagGrab.z, k)
                            }
                            p < 0.42f -> {
                                val k = (p - 0.16f) / 0.26f
                                val drop = k * k
                                magVisible = p < 0.38f
                                magRotX = 0.22f * drop
                                magY = Math3D.lerp(mount.magRestPos.y, magOutY, drop)
                                lhX = tmpMagGrab.x
                                lhY = Math3D.lerp(tmpMagGrab.y, magOutY - 0.05f, drop)
                                lhZ = tmpMagGrab.z
                            }
                            p < 0.66f -> {
                                val k = (p - 0.42f) / 0.24f
                                val ease = 1f - (1f - k).pow(2.5f)
                                magVisible = p > 0.45f
                                magRotX = 0.22f * (1f - ease)
                                magY = Math3D.lerp(magOutY, mount.magRestPos.y, ease)
                                lhX = tmpMagGrab.x
                                lhY = Math3D.lerp(magOutY - 0.05f, tmpMagGrab.y, ease)
                                lhZ = tmpMagGrab.z
                            }
                            p < 0.88f -> {
                                // HK Slap: reach forward-up, smack cocking handle forward!
                                val r = (p - 0.66f) / 0.22f
                                when {
                                    r < 0.40f -> {
                                        val k = r / 0.40f
                                        chZ = mount.chargingRestZ + 0.038f
                                        lhX = Math3D.lerp(tmpMagGrab.x, mount.chargingHandOffset.x - 0.025f, k)
                                        lhY = Math3D.lerp(tmpMagGrab.y, mount.chargingHandOffset.y + 0.045f, k)
                                        lhZ = Math3D.lerp(tmpMagGrab.z, mount.chargingHandOffset.z + 0.035f, k)
                                    }
                                    r < 0.68f -> {
                                        val slap = (r - 0.40f) / 0.28f
                                        chZ = mount.chargingRestZ + (1f - slap) * 0.038f
                                        extraRotZ -= 0.12f * sin(slap * PI.toFloat())
                                        py -= 0.012f * sin(slap * PI.toFloat())
                                        lhX = Math3D.lerp(mount.chargingHandOffset.x - 0.025f, mount.chargingHandOffset.x, slap)
                                        lhY = Math3D.lerp(mount.chargingHandOffset.y + 0.045f, mount.chargingHandOffset.y - 0.01f, slap)
                                        lhZ = mount.chargingHandOffset.z + (1f - slap) * 0.035f
                                    }
                                    else -> {
                                        val ret = (r - 0.68f) / 0.32f
                                        lhX = Math3D.lerp(mount.chargingHandOffset.x, mount.leftHandRestPos.x, ret)
                                        lhY = Math3D.lerp(mount.chargingHandOffset.y, mount.leftHandRestPos.y, ret)
                                        lhZ = Math3D.lerp(mount.chargingHandOffset.z, mount.leftHandRestPos.z, ret)
                                    }
                                }
                            }
                            else -> {
                                lhX = mount.leftHandRestPos.x
                                lhY = mount.leftHandRestPos.y
                                lhZ = mount.leftHandRestPos.z
                            }
                        }
                    }
                    else -> {
                        // M4A1 & AWP: Vertical box/PMAG drop + T-handle / heavy bolt action cycle
                        px -= 0.03f * cant
                        py -= 0.015f * cant
                        extraRotX = (if (activeWeapon == WeaponId.AWP) 0.22f else 0.18f) * cant
                        extraRotY = 0.32f * cant
                        extraRotZ = 0.36f * cant

                        tmpMagGrab.set(mount.magRestPos.x - 0.018f, mount.magRestPos.y - 0.068f, mount.magRestPos.z)
                        val magOutY = mount.magRestPos.y - 0.19f
                        val boltPull = if (activeWeapon == WeaponId.AWP) 0.072f else 0.056f

                        when {
                            p < 0.16f -> {
                                val k = p / 0.16f
                                lhX = Math3D.lerp(mount.leftHandRestPos.x, tmpMagGrab.x, k)
                                lhY = Math3D.lerp(mount.leftHandRestPos.y, tmpMagGrab.y, k)
                                lhZ = Math3D.lerp(mount.leftHandRestPos.z, tmpMagGrab.z, k)
                            }
                            p < 0.42f -> {
                                val k = (p - 0.16f) / 0.26f
                                val drop = k * k
                                magVisible = p < 0.38f
                                magY = Math3D.lerp(mount.magRestPos.y, magOutY, drop)
                                lhX = tmpMagGrab.x
                                lhY = Math3D.lerp(tmpMagGrab.y, magOutY - 0.055f, drop)
                                lhZ = tmpMagGrab.z
                            }
                            p < 0.68f -> {
                                val k = (p - 0.42f) / 0.26f
                                val ease = 1f - (1f - k).pow(2.5f)
                                magVisible = p > 0.45f
                                magY = Math3D.lerp(magOutY, mount.magRestPos.y, ease)
                                lhX = tmpMagGrab.x
                                lhY = Math3D.lerp(magOutY - 0.055f, tmpMagGrab.y, ease)
                                lhZ = tmpMagGrab.z
                            }
                            p < 0.88f -> {
                                val r = (p - 0.68f) / 0.2f
                                when {
                                    r < 0.38f -> {
                                        val k = r / 0.38f
                                        lhX = Math3D.lerp(tmpMagGrab.x, mount.chargingHandOffset.x, k)
                                        lhY = Math3D.lerp(tmpMagGrab.y, mount.chargingHandOffset.y, k)
                                        lhZ = Math3D.lerp(tmpMagGrab.z, mount.chargingHandOffset.z, k)
                                    }
                                    r < 0.72f -> {
                                        val pull = (r - 0.38f) / 0.34f
                                        val pullZ = pull * boltPull
                                        chZ = mount.chargingRestZ + pullZ
                                        lhX = mount.chargingHandOffset.x
                                        lhY = mount.chargingHandOffset.y
                                        lhZ = mount.chargingHandOffset.z + pullZ
                                    }
                                    else -> {
                                        val snap = 1f - (r - 0.72f) / 0.28f
                                        val pullZ = snap * boltPull
                                        chZ = mount.chargingRestZ + pullZ
                                        lhX = mount.chargingHandOffset.x
                                        lhY = mount.chargingHandOffset.y
                                        lhZ = mount.chargingHandOffset.z + pullZ * 0.5f
                                    }
                                }
                            }
                            else -> {
                                val k = (p - 0.88f) / 0.12f
                                lhX = Math3D.lerp(mount.chargingHandOffset.x, mount.leftHandRestPos.x, k)
                                lhY = Math3D.lerp(mount.chargingHandOffset.y, mount.leftHandRestPos.y, k)
                                lhZ = Math3D.lerp(mount.chargingHandOffset.z, mount.leftHandRestPos.z, k)
                            }
                        }
                    }
                }
            }
        }

        viewModelState = ViewModelAnimState(
            visible = !hideForScope,
            slot = activeSlot,
            weaponId = activeWeapon,
            meleeId = selectedMelee,
            posX = px + lookSwayX * 0.45f * swayAtten,
            posY = py + lookSwayY * 0.45f * swayAtten,
            posZ = pz,
            rotX = weaponKickRotX + extraRotX + walkPitch + 0.12f * sprintBlend - lookSwayY * 0.75f * swayAtten,
            rotY = extraRotY + 0.44f * sprintBlend + lookSwayX * 0.95f * swayAtten,
            rotZ = extraRotZ + slideCant + walkRoll - 0.22f * sprintBlend - lookSwayX * 0.65f * swayAtten,
            magVisible = magVisible,
            magX = magX,
            magY = magY,
            magZ = magZ,
            magRotX = magRotX,
            magRotY = magRotY,
            magRotZ = magRotZ,
            chargingHandleZ = chZ,
            leftHandX = lhX,
            leftHandY = lhY,
            leftHandZ = lhZ,
            shellVisible = shellVisible,
            shellX = shellX,
            shellY = shellY,
            shellZ = shellZ,
            shellRotX = shellRotX
        )
    }

    private fun triggerReloadInternal() {
        if (gamePhase != GamePhase.PLAYING || !playerAlive || activeSlot == 2 || activeSlot == 3 || isReloading || isSwapping) {
            return
        }
        val cfg = GameConstants.WEAPONS.getValue(activeWeapon)
        val ammo = ammoState.getValue(activeWeapon)
        if (ammo.mag >= cfg.magSize || ammo.reserve <= 0) return
        isReloading = true
        isAds = false
        sniperAimPendingFire = false
        if (activeWeapon == WeaponId.SHOTGUN) {
            shotgunInterruptToFire = false
            shotgunReloadStage = 1
            shotgunStageDuration = 0.22f
            shotgunStageTimer = 0.22f
            reloadTimer = 0.22f
        } else {
            reloadTimer = cfg.reloadTime
            sound.playReload(activeWeapon)
        }
    }

    private fun switchToSlotInternal(slot: Int, immediate: Boolean) {
        if (selectedMode == GameMode.KNIVES && (slot == 0 || slot == 1)) return
        if (slot == 3 && medkitCount <= 0) return
        if (!immediate && slot == activeSlot && !isSwapping) return
        if (!immediate && isSwapping && slot == swapTargetSlot) return

        if (isReloading) {
            isReloading = false
            reloadTimer = 0f
            shotgunReloadStage = 0
            shotgunStageTimer = 0f
            shotgunInterruptToFire = false
        }
        if (isHealing) {
            isHealing = false
            healTimer = 0f
        }
        isAds = false
        autoAdsHoldTimer = 0f
        sniperAimPendingFire = false
        fireJustPressed = false
        fireJustReleased = false
        meleeAttackTimer = 0f
        meleeHitEvaluated = false

        if (slot != 3) {
            prevSlotBeforeMedkit = slot
        }

        if (immediate) {
            isSwapping = false
            swapTimer = 0f
            swapSwitched = true
            activeSlot = slot
            if (slot == 0 || slot == 1) {
                activeWeapon = if (slot == 0) loadoutWeapons.first else loadoutWeapons.second
            }
            fireCooldown = 0.15f
            return
        }

        isSwapping = true
        swapTimer = swapDuration
        swapTargetSlot = slot
        swapSwitched = false
        fireCooldown = 0.25f
    }

    private fun triggerMeleeAttackInternal(heavy: Boolean) {
        if (gamePhase != GamePhase.PLAYING || !playerAlive || activeSlot != 2 || isSwapping || fireCooldown > 0f || meleeAttackTimer > 0f) {
            return
        }
        val cfg = GameConstants.MELEES.getValue(selectedMelee)
        meleeAttackHeavy = heavy
        meleeAttackDuration = when (selectedMelee) {
            MeleeId.KNIFE -> if (heavy) 0.40f else 0.26f
            MeleeId.WRENCH -> if (heavy) 0.48f else 0.33f
            MeleeId.KATANA -> if (heavy) 0.46f else 0.30f
        }
        meleeAttackTimer = meleeAttackDuration
        fireCooldown = if (heavy) cfg.heavyCooldown else cfg.cooldown
        meleeHitEvaluated = false
        sound.playMeleeSwing(selectedMelee, heavy)
    }

    private fun evaluateMeleeHit() {
        val map = currentMap ?: return
        val cfg = GameConstants.MELEES.getValue(selectedMelee)
        Math3D.rotateYXZ(0f, 0f, -1f, cameraPitch, cameraYaw, cameraRoll, tmpRayDir)
        tmpRayDir.normalize()

        val isTeamMode = selectedMode == GameMode.TDM || selectedMode == GameMode.KNIVES
        val playerTeam = if (isTeamMode) Team.BLUE else Team.FFA

        // Nearest map surface within reach (using exact barrel cylinders, vehicle OBBs, and bullet flags)
        val rawMapDist = Math3D.raycastWorld(
            cameraPos.x, cameraPos.y, cameraPos.z,
            tmpRayDir.x, tmpRayDir.y, tmpRayDir.z,
            0.05f, cfg.reach,
            map.colliders,
            tmpMapNormal
        )
        val hitMap = rawMapDist in 0.05f..cfg.reach
        val mapDist = if (hitMap) rawMapDist else cfg.reach

        val botHit = botManager.raycastBots(
            cameraPos.x, cameraPos.y, cameraPos.z,
            tmpRayDir.x, tmpRayDir.y, tmpRayDir.z,
            0.05f, mapDist,
            playerTeam, isTeamMode
        )

        if (botHit != null) {
            val bot = botHit.bot
            val headshot = botHit.isHeadshot
            val baseDmg = if (meleeAttackHeavy) cfg.heavyDamage else cfg.damage
            val dmg = (baseDmg * (if (headshot) cfg.headshotMultiplier else 1f)).roundToInt().toFloat()
            vfx.spawnImpact(botHit.point, botHit.normal, isBodyHit = true)
            val killed = botManager.damageBot(bot, dmg, playerPos, BotDeathStyle.NORMAL, attackerId = "player")
            sound.playMeleeHit(selectedMelee, if (headshot) "head" else "flesh")
            sound.playHitmarker(headshot, killed)
            emitHitmarker(headshot, killed)
            cameraShake = if (meleeAttackHeavy) 0.022f else 0.012f

            if (killed) {
                playerKills++
                sound.playDeathGroan(bot.position.distanceTo(cameraPos))
                if (isTeamMode) blueScore++ else blueScore = max(blueScore, playerKills)
                pushKillFeed(playerName, playerTeam, bot.name, bot.team, cfg.name, headshot)
                emitBanner(if (headshot) "${cfg.name} HEADSHOT!" else "${cfg.name} KILL", if (headshot) 160 else 125, headshot)
                checkScoreVictory()
            }
            return
        }

        if (hitMap) {
            val pt = Vec3(
                cameraPos.x + tmpRayDir.x * mapDist,
                cameraPos.y + tmpRayDir.y * mapDist,
                cameraPos.z + tmpRayDir.z * mapDist
            )
            vfx.spawnImpact(pt, tmpMapNormal, isBodyHit = false)
            sound.playMeleeHit(selectedMelee, "wall")
            cameraShake = 0.006f
        }
    }

    private fun firePlayerWeapon(effectiveAds: Boolean) {
        val map = currentMap ?: return
        val cfg = GameConstants.WEAPONS.getValue(activeWeapon)
        val ammo = ammoState.getValue(activeWeapon)
        val mount = WEAPON_MOUNTS.getValue(activeWeapon)

        ammo.mag = max(0, ammo.mag - 1)
        fireCooldown = 60f / cfg.rpm

        recoilPitch += cfg.recoilPitch * (if (effectiveAds) 0.65f else 1.0f)
        recoilYaw += (rng.nextFloat() - 0.5f) * cfg.recoilYaw
        val isMythic = activeWeapon == WeaponId.AK47_MYTHIC
        val heavyKick = activeWeapon == WeaponId.AWP || activeWeapon == WeaponId.SHOTGUN
        val medKick = activeWeapon == WeaponId.DEAGLE || activeWeapon == WeaponId.AK47 || isMythic
        weaponKickZ = if (heavyKick) 0.11f else if (medKick) 0.072f else 0.044f
        weaponKickRotX = if (heavyKick) 0.18f else if (medKick) 0.12f else 0.062f
        cameraShake = if (heavyKick) 0.025f else if (medKick) 0.015f else 0.0075f

        sound.playShot(activeWeapon, 1.0f)

        // Compute world muzzle & ejection positions from viewmodel offset + camera rotation
        val vm = viewModelState
        val localMuzX = vm.posX + mount.muzzleLocal.x
        val localMuzY = vm.posY + mount.muzzleLocal.y
        val localMuzZ = vm.posZ + mount.muzzleLocal.z
        Math3D.rotateYXZ(localMuzX, localMuzY, localMuzZ, cameraPitch, cameraYaw, cameraRoll, tmpMuzzlePos)
        tmpMuzzlePos.x += cameraPos.x; tmpMuzzlePos.y += cameraPos.y; tmpMuzzlePos.z += cameraPos.z

        if (!cfg.isSniperScope || adsBlend < 0.78f) {
            Math3D.rotateYXZ(0f, 0f, -1f, cameraPitch, cameraYaw, cameraRoll, tmpForward)
            vfx.spawnMuzzleFlash(tmpMuzzlePos, tmpForward, mythic = isMythic)
            muzzleLightPos.copyFrom(tmpMuzzlePos)
            muzzleLightIntensity = 1.0f
            muzzleLightMythic = isMythic
        }

        val localEjX = vm.posX + mount.ejectLocal.x
        val localEjY = vm.posY + mount.ejectLocal.y
        val localEjZ = vm.posZ + mount.ejectLocal.z
        Math3D.rotateYXZ(localEjX, localEjY, localEjZ, cameraPitch, cameraYaw, cameraRoll, tmpEjectPos)
        tmpEjectPos.x += cameraPos.x; tmpEjectPos.y += cameraPos.y; tmpEjectPos.z += cameraPos.z
        Math3D.rotateYXZ(1f, 0f, 0f, cameraPitch, cameraYaw, cameraRoll, tmpRight)
        Math3D.rotateYXZ(0f, 1f, 0f, cameraPitch, cameraYaw, cameraRoll, tmpUp)
        vfx.spawnShellCasing(tmpEjectPos, tmpRight, tmpUp)

        val spread = if (effectiveAds) cfg.adsSpread else cfg.hipSpread
        val pellets = cfg.pellets
        val isTeamMode = selectedMode == GameMode.TDM || selectedMode == GameMode.KNIVES
        val playerTeam = if (isTeamMode) Team.BLUE else Team.FFA

        val botDmgTotals = LinkedHashMap<BotAgent, Pair<Int, Boolean>>()

        for (p in 0 until pellets) {
            val sx = (rng.nextFloat() - 0.5f) * spread
            val sy = (rng.nextFloat() - 0.5f) * spread
            Math3D.rotateYXZ(sx, sy, -1f, cameraPitch, cameraYaw, cameraRoll, tmpRayDir)
            tmpRayDir.normalize()

            val rawMapDist = Math3D.raycastWorld(
                cameraPos.x, cameraPos.y, cameraPos.z,
                tmpRayDir.x, tmpRayDir.y, tmpRayDir.z,
                0.1f, cfg.range,
                map.colliders,
                tmpMapNormal
            )
            val hitMap = rawMapDist in 0.1f..cfg.range
            val mapDist = if (hitMap) rawMapDist else cfg.range

            val botHit = botManager.raycastBots(
                cameraPos.x, cameraPos.y, cameraPos.z,
                tmpRayDir.x, tmpRayDir.y, tmpRayDir.z,
                0.1f, mapDist,
                playerTeam, isTeamMode
            )

            val tracerStyle = if (isMythic) TracerStyle.MYTHIC else TracerStyle.PLAYER
            if (botHit != null) {
                vfx.spawnTracer(tmpMuzzlePos, botHit.point, tracerStyle)
                vfx.spawnImpact(botHit.point, botHit.normal, isBodyHit = true, mythic = isMythic)
                val dmg = (cfg.damage * (if (botHit.isHeadshot) cfg.headshotMultiplier else 1f)).roundToInt()
                val prev = botDmgTotals[botHit.bot]
                botDmgTotals[botHit.bot] = if (prev == null) {
                    dmg to botHit.isHeadshot
                } else {
                    (prev.first + dmg) to (prev.second || botHit.isHeadshot)
                }
            } else if (hitMap) {
                val hitPt = Vec3(
                    cameraPos.x + tmpRayDir.x * mapDist,
                    cameraPos.y + tmpRayDir.y * mapDist,
                    cameraPos.z + tmpRayDir.z * mapDist
                )
                vfx.spawnTracer(tmpMuzzlePos, hitPt, tracerStyle)
                vfx.spawnImpact(hitPt, tmpMapNormal, isBodyHit = false, mythic = isMythic)
            } else {
                val farEnd = Vec3(
                    cameraPos.x + tmpRayDir.x * 60f,
                    cameraPos.y + tmpRayDir.y * 60f,
                    cameraPos.z + tmpRayDir.z * 60f
                )
                vfx.spawnTracer(tmpMuzzlePos, farEnd, tracerStyle)
            }
        }

        if (botDmgTotals.isNotEmpty()) {
            var anyHeadshot = false
            var anyKilled = false
            for ((bot, info) in botDmgTotals) {
                if (!bot.alive) continue
                val killed = botManager.damageBot(
                    bot,
                    info.first.toFloat(),
                    playerPos,
                    if (isMythic) BotDeathStyle.DIAMOND else BotDeathStyle.NORMAL,
                    attackerId = "player"
                )
                if (info.second) anyHeadshot = true
                if (killed) {
                    anyKilled = true
                    playerKills++
                    if (isMythic) {
                        vfx.spawnCrystalFreezeBurst(bot.position)
                        sound.playCrystalFreeze()
                    } else {
                        sound.playDeathGroan(bot.position.distanceTo(cameraPos))
                    }
                    if (isTeamMode) blueScore++ else blueScore = max(blueScore, playerKills)
                    pushKillFeed(playerName, playerTeam, bot.name, bot.team, cfg.name, info.second)
                    emitBanner(
                        when {
                            isMythic && info.second -> "💎 MYTHIC HEADSHOT SHATTER!"
                            isMythic -> "💎 CRYSTAL SHATTER KILL!"
                            info.second -> "HEADSHOT KILL!"
                            else -> "ELIMINATED ${bot.name}"
                        },
                        if (info.second) 150 else 100,
                        info.second
                    )
                }
            }
            sound.playBulletBodyImpact(anyHeadshot)
            sound.playHitmarker(anyHeadshot, anyKilled)
            emitHitmarker(anyHeadshot, anyKilled)
            if (anyKilled) checkScoreVictory()
        }
    }

    private fun pickupLootInternal(item: GroundLootItem) {
        when (item.kind) {
            LootKind.MEDKIT -> {
                if (medkitCount >= GameConstants.MAX_MEDKITS) {
                    emitBanner("MEDKIT CAPACITY FULL (${GameConstants.MAX_MEDKITS}/${GameConstants.MAX_MEDKITS})", 0, false)
                    return
                }
                medkitCount++
                sound.playLootPickup()
                supplyDrops.removeLootItem(item)
                emitBanner("PICKED UP MEDKIT [+1]", 0, true)
            }
            LootKind.AMMO -> {
                if (selectedMode == GameMode.KNIVES || item.weaponId == null) return
                val amt = item.ammoAmount ?: 30
                val st = ammoState.getValue(item.weaponId)
                st.reserve += amt
                sound.playLootPickup()
                supplyDrops.removeLootItem(item)
                emitBanner("AMMO PICKUP: ${GameConstants.WEAPONS.getValue(item.weaponId).name} (+$amt)", 0, false)
            }
            LootKind.WEAPON -> {
                if (selectedMode == GameMode.KNIVES || item.weaponId == null) return
                val wId = item.weaponId
                val cfg = GameConstants.WEAPONS.getValue(wId)
                when {
                    loadoutWeapons.first == wId -> {
                        ammoState.getValue(wId).reserve += cfg.magSize * 2
                        switchToSlotInternal(0, immediate = true)
                    }
                    loadoutWeapons.second == wId -> {
                        ammoState.getValue(wId).reserve += cfg.magSize * 2
                        switchToSlotInternal(1, immediate = true)
                    }
                    else -> {
                        val targetSlot = if (activeSlot == 1) 1 else 0
                        loadoutWeapons = if (targetSlot == 0) wId to loadoutWeapons.second else loadoutWeapons.first to wId
                        val st = ammoState.getValue(wId)
                        st.mag = cfg.magSize
                        st.reserve = max(st.reserve, cfg.magSize * 3)
                        switchToSlotInternal(targetSlot, immediate = true)
                        publishLobbyUi()
                    }
                }
                sound.playLootPickup()
                supplyDrops.removeLootItem(item)
                emitBanner("EQUIPPED ${cfg.name}", 0, true)
            }
        }
    }

    private fun applyPlayerDamage(amount: Float, attacker: BotAgent, headshot: Boolean = false) {
        if (!playerAlive || gamePhase != GamePhase.PLAYING) return
        playerHealth = max(0f, playerHealth - amount)
        cameraShake = if (headshot) 0.032f else 0.022f
        sound.playHurt()
        _damageFlashCount.value = _damageFlashCount.value + 1

        if (playerHealth <= 0f) {
            playerAlive = false
            playerDeaths++
            playerRespawnTimer = 3.0f
            deathElapsed = 0f
            deathStartEye = currentEyeHeight
            deathRollDir = if (rng.nextBoolean()) 1f else -1f
            isAds = false
            autoAdsHoldTimer = 0f
            isReloading = false
            shotgunReloadStage = 0
            shotgunInterruptToFire = false
            isHealing = false
            healTimer = 0f
            firingHeld = false
            fireJustPressed = false
            fireJustReleased = false
            sniperAimPendingFire = false
            sound.playDeathGroan(0f)
            attacker.kills++

            val isTeamMode = selectedMode == GameMode.TDM || selectedMode == GameMode.KNIVES
            if (isTeamMode) redScore++
            val attackerWeaponName = if (attacker.holdingMelee) {
                GameConstants.MELEES.getValue(attacker.meleeId).name
            } else {
                GameConstants.WEAPONS.getValue(attacker.weapon).name
            }
            pushKillFeed(
                attacker.name,
                attacker.team,
                playerName,
                if (isTeamMode) Team.BLUE else Team.FFA,
                attackerWeaponName,
                headshot
            )
            checkScoreVictory()
        }
    }

    private fun handleBotKilledBot(killer: BotAgent, victim: BotAgent, headshot: Boolean = false) {
        val isTeamMode = selectedMode == GameMode.TDM || selectedMode == GameMode.KNIVES
        if (isTeamMode) {
            if (killer.team == Team.BLUE) blueScore++
            else if (killer.team == Team.RED) redScore++
        } else {
            redScore = max(redScore, killer.kills)
        }
        val weaponName = if (killer.holdingMelee) {
            GameConstants.MELEES.getValue(killer.meleeId).name
        } else {
            GameConstants.WEAPONS.getValue(killer.weapon).name
        }
        pushKillFeed(killer.name, killer.team, victim.name, victim.team, weaponName, headshot)
        checkScoreVictory()
    }

    private fun pushKillFeed(
        killerName: String,
        killerTeam: Team,
        victimName: String,
        victimTeam: Team,
        weaponName: String,
        headshot: Boolean
    ) {
        killFeed.add(
            KillFeedEntry(
                id = killFeedSeq++,
                killerName = killerName,
                killerTeam = killerTeam,
                victimName = victimName,
                victimTeam = victimTeam,
                weaponName = weaponName,
                headshot = headshot,
                timestampMs = System.currentTimeMillis()
            )
        )
        if (killFeed.size > 5) killFeed.removeAt(0)
    }

    private fun checkScoreVictory() {
        val target = GameConstants.GAME_MODES.getValue(selectedMode).targetScore
        val isTeamMode = selectedMode == GameMode.TDM || selectedMode == GameMode.KNIVES
        if (isTeamMode) {
            if (blueScore >= target || redScore >= target) {
                finishMatchInternal()
            }
        } else {
            val topBotKills = botManager.bots.maxOfOrNull { it.kills } ?: 0
            if (playerKills >= target || topBotKills >= target) {
                finishMatchInternal()
            }
        }
    }

    private fun finishMatchInternal() {
        if (gamePhase == GamePhase.GAMEOVER) return
        gamePhase = GamePhase.GAMEOVER
        isAds = false
        autoAdsHoldTimer = 0f
        isHealing = false
        firingHeld = false
        fireJustPressed = false
        fireJustReleased = false
        sniperAimPendingFire = false
        touchMoveX = 0f
        touchMoveY = 0f
        _scoreboardVisible.value = false

        val isTeamMode = selectedMode == GameMode.TDM || selectedMode == GameMode.KNIVES
        val victory = if (isTeamMode) {
            blueScore >= redScore
        } else {
            val topBot = botManager.bots.maxOfOrNull { it.kills } ?: 0
            playerKills >= topBot
        }

        sound.playMatchEnd(victory)
        val snap = buildSnapshot()
        _hudSnapshot.value = snap
        _phase.value = GamePhase.GAMEOVER
        _victoryState.value = VictoryUiState(victory, snap)
    }

    private fun buildSnapshot(): HudSnapshot {
        val cfg = GameConstants.WEAPONS.getValue(activeWeapon)
        val ammo = ammoState.getValue(activeWeapon)
        val modeCfg = GameConstants.GAME_MODES.getValue(selectedMode)
        val isTeamMode = selectedMode == GameMode.TDM || selectedMode == GameMode.KNIVES

        val scoreboard = ArrayList<ScoreboardEntry>(botManager.bots.size + 1)
        scoreboard.add(
            ScoreboardEntry(
                id = "player",
                name = playerName,
                team = if (isTeamMode) Team.BLUE else Team.FFA,
                kills = playerKills,
                deaths = playerDeaths,
                isPlayer = true
            )
        )
        for (b in botManager.bots) {
            scoreboard.add(
                ScoreboardEntry(
                    id = b.id,
                    name = b.name,
                    team = b.team,
                    kills = b.kills,
                    deaths = b.deaths,
                    isPlayer = false
                )
            )
        }
        scoreboard.sortWith(compareByDescending<ScoreboardEntry> { it.kills }.thenBy { it.deaths })

        val topFfaBot = botManager.bots.maxOfOrNull { it.kills } ?: 0

        var nearbyPrompt: String? = null
        var nearbyKind: String? = null
        val c = nearbyCrate
        val l = nearbyLoot
        if (c != null) {
            nearbyPrompt = "OPEN SUPPLY CRATE"
            nearbyKind = "crate"
        } else if (l != null) {
            nearbyPrompt = "PICK UP • ${l.labelFa}"
            nearbyKind = l.kind.name.lowercase()
        }

        val effectiveAds = isAds || (_settings.value.autoAdsOnFire && autoAdsHoldTimer > 0f)
        val spreadPx = when (activeSlot) {
            2 -> if (meleeAttackTimer > 0f) 20f else 8f
            3 -> 6f
            else -> if (effectiveAds) 4f else if (firingHeld) 24f else 12f
        }

        val reloadProg = if (!isReloading) {
            0f
        } else if (activeWeapon == WeaponId.SHOTGUN) {
            Math3D.clamp(ammo.mag.toFloat() / max(1, cfg.magSize), 0.05f, 1f)
        } else {
            Math3D.clamp(1f - reloadTimer / cfg.reloadTime, 0f, 1f)
        }

        return HudSnapshot(
            health = playerHealth,
            maxHealth = playerMaxHealth,
            ammoInMag = ammo.mag,
            ammoReserve = ammo.reserve,
            isReloading = isReloading,
            reloadProgress = reloadProg,
            isSwapping = isSwapping,
            activeSlot = activeSlot,
            activeWeapon = activeWeapon,
            activeMelee = selectedMelee,
            isMeleeEquipped = activeSlot == 2,
            isMedkitEquipped = activeSlot == 3,
            medkitCount = medkitCount,
            maxMedkits = GameConstants.MAX_MEDKITS,
            isHealing = isHealing,
            healProgress = if (isHealing) Math3D.clamp(1f - healTimer / GameConstants.MEDKIT_USE_DURATION, 0f, 1f) else 0f,
            meleeReachMeters = GameConstants.MELEES.getValue(selectedMelee).reach,
            loadoutWeapons = loadoutWeapons,
            isAds = effectiveAds,
            adsBlend = adsBlend,
            isSniperReleaseFire = activeSlot < 2 && cfg.isSniperScope && _settings.value.autoAdsOnFire,
            isSliding = slideTimer > 0f,
            stamina = playerStamina,
            currentFps = currentFps,
            blueScore = if (isTeamMode) blueScore else playerKills,
            redScore = if (isTeamMode) redScore else topFfaBot,
            targetScore = modeCfg.targetScore,
            timeRemaining = timeRemaining,
            gameMode = selectedMode,
            playerKills = playerKills,
            playerDeaths = playerDeaths,
            playerName = playerName,
            isDead = !playerAlive,
            respawnTimer = max(0f, playerRespawnTimer),
            crosshairSpread = spreadPx,
            nearbyInteractPrompt = nearbyPrompt,
            nearbyInteractKind = nearbyKind,
            playerX = playerPos.x,
            playerZ = playerPos.z,
            playerYaw = yaw,
            radarEntities = botManager.bots.filter { it.alive }.map { b ->
                RadarEntity(
                    x = b.position.x,
                    z = b.position.z,
                    yaw = b.yaw,
                    team = b.team,
                    isFriendly = isTeamMode && b.team == Team.BLUE
                )
            },
            supplyDropsOnRadar = supplyDrops.getRadarMarkers(),
            killFeed = killFeed.toList(),
            scoreboard = scoreboard
        )
    }

    private fun emitHud() {
        _hudSnapshot.value = buildSnapshot()
    }

    private fun loadSavedSettings(): GameSettings {
        val raw = prefs.getString(SETTINGS_STORAGE_KEY, null) ?: return GameSettings()
        return try {
            val obj = JSONObject(raw)
            val gqId = obj.optString("graphicsQuality", "high")
            val diffId = obj.optString("botDifficulty", "normal")
            GameSettings(
                graphicsQuality = GraphicsQuality.entries.firstOrNull { it.id == gqId } ?: GraphicsQuality.HIGH,
                targetFps = obj.optInt("targetFps", 60).takeIf { it in GameConstants.FPS_OPTIONS } ?: 60,
                sensitivity = Math3D.clamp(obj.optDouble("sensitivity", 4.8).toFloat(), 1f, 10f),
                botDifficulty = BotDifficulty.entries.firstOrNull { it.id == diffId } ?: BotDifficulty.NORMAL,
                autoAdsOnFire = obj.optBoolean("autoAdsOnFire", false)
            )
        } catch (_: Throwable) {
            GameSettings()
        }
    }

    private fun saveSettings(s: GameSettings) {
        try {
            val obj = JSONObject()
                .put("graphicsQuality", s.graphicsQuality.id)
                .put("targetFps", s.targetFps)
                .put("sensitivity", s.sensitivity.toDouble())
                .put("botDifficulty", s.botDifficulty.id)
                .put("autoAdsOnFire", s.autoAdsOnFire)
            prefs.edit().putString(SETTINGS_STORAGE_KEY, obj.toString()).commit()
        } catch (_: Throwable) {
        }
    }

    private fun loadSavedHudLayout(): HudLayoutConfig {
        val base = GameConstants.DEFAULT_HUD_LAYOUT.mapValues { it.value.copy() }.toMutableMap()
        val raw = prefs.getString(HUD_LAYOUT_STORAGE_KEY, null) ?: return base
        return try {
            val obj = JSONObject(raw)
            for (id in HudControlId.entries) {
                val pObj = obj.optJSONObject(id.id) ?: continue
                base[id] = HudControlPlacement(
                    xPct = Math3D.clamp(pObj.optDouble("xPct", base.getValue(id).xPct.toDouble()).toFloat(), 4f, 96f),
                    yPct = Math3D.clamp(pObj.optDouble("yPct", base.getValue(id).yPct.toDouble()).toFloat(), 8f, 95f),
                    scale = Math3D.clamp(pObj.optDouble("scale", 1.0).toFloat(), 0.65f, 1.5f)
                )
            }
            base
        } catch (_: Throwable) {
            base
        }
    }

    private fun saveHudLayout(layout: HudLayoutConfig) {
        try {
            val root = JSONObject()
            for ((id, p) in layout) {
                root.put(
                    id.id,
                    JSONObject()
                        .put("xPct", p.xPct.toDouble())
                        .put("yPct", p.yPct.toDouble())
                        .put("scale", p.scale.toDouble())
                )
            }
            prefs.edit().putString(HUD_LAYOUT_STORAGE_KEY, root.toString()).commit()
        } catch (_: Throwable) {
        }
    }

    private fun loadSavedLoadoutState() {
        val raw = prefs.getString(LOADOUT_STORAGE_KEY, null) ?: return
        try {
            val obj = JSONObject(raw)
            val s0Id = obj.optString("slot0Weapon", WeaponId.M4A1.id)
            val s1Id = obj.optString("slot1Weapon", WeaponId.AWP.id)
            var slot0 = WeaponId.entries.firstOrNull { it.id == s0Id } ?: WeaponId.M4A1
            var slot1 = WeaponId.entries.firstOrNull { it.id == s1Id } ?: WeaponId.AWP
            if (slot0 == slot1) {
                slot1 = if (slot0 == WeaponId.AWP) WeaponId.M4A1 else WeaponId.AWP
            }
            savedLoadoutWeapons = slot0 to slot1
            loadoutWeapons = savedLoadoutWeapons
            activeLobbySlot = if (obj.optInt("activeLobbySlot", 0) == 1) 1 else 0
            val selWepId = obj.optString("selectedWeapon", "")
            selectedWeapon = WeaponId.entries.firstOrNull { it.id == selWepId }
                ?: if (activeLobbySlot == 0) loadoutWeapons.first else loadoutWeapons.second
            val meleeId = obj.optString("selectedMelee", MeleeId.KNIFE.id)
            selectedMelee = MeleeId.entries.firstOrNull { it.id == meleeId } ?: MeleeId.KNIFE
            lobbyShowcaseMode = if (obj.optString("lobbyShowcaseMode", "gun") == "melee") "melee" else "gun"
            val skinId = obj.optString("selectedSkin", SkinId.MATTE_BLACK.id)
            selectedSkin = SkinId.entries.firstOrNull { it.id == skinId } ?: SkinId.MATTE_BLACK
            val mapId = obj.optString("selectedMap", MapId.NUKETOWN.id)
            selectedMap = MapId.entries.firstOrNull { it.id == mapId } ?: MapId.NUKETOWN
            val modeId = obj.optString("selectedMode", GameMode.TDM.id)
            selectedMode = GameMode.entries.firstOrNull { it.id == modeId } ?: GameMode.TDM
            val isMuted = obj.optBoolean("muted", false)
            _muted.value = isMuted
            sound.setMuted(isMuted)
            activeWeapon = if (activeLobbySlot == 0) loadoutWeapons.first else loadoutWeapons.second
        } catch (_: Throwable) {
        }
    }

    private fun saveLoadoutState() {
        try {
            val obj = JSONObject()
                .put("slot0Weapon", savedLoadoutWeapons.first.id)
                .put("slot1Weapon", savedLoadoutWeapons.second.id)
                .put("activeLobbySlot", activeLobbySlot)
                .put("selectedWeapon", selectedWeapon.id)
                .put("selectedMelee", selectedMelee.id)
                .put("lobbyShowcaseMode", lobbyShowcaseMode)
                .put("selectedSkin", selectedSkin.id)
                .put("selectedMap", selectedMap.id)
                .put("selectedMode", selectedMode.id)
                .put("muted", _muted.value)
            prefs.edit().putString(LOADOUT_STORAGE_KEY, obj.toString()).commit()
        } catch (_: Throwable) {
        }
    }

    fun release() {
        sound.release()
    }
}
