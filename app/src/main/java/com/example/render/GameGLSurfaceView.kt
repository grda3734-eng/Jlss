package com.example.render

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.engine.BotDeathStyle
import com.example.engine.GameEngine
import com.example.engine.MapBuildResult
import com.example.engine.MapShape
import com.example.engine.MatTag
import com.example.engine.ParticleKind
import com.example.engine.TracerStyle
import com.example.engine.ViewModelAnimState
import com.example.engine.VisualBox
import com.example.engine.VisualCylinder
import com.example.model.GameConstants
import com.example.model.GamePhase
import com.example.model.GameSettings
import com.example.model.GraphicsQuality
import com.example.model.LootKind
import com.example.model.MapId
import com.example.model.MeleeId
import com.example.model.SkinId
import com.example.model.SupplyDropState
import com.example.model.Team
import com.example.model.WeaponId
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

class GameGLSurfaceView(
    context: Context,
    private val engine: GameEngine
) : GLSurfaceView(context) {

    private val rendererImpl: StrikeZoneRenderer

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 8, 24, 0)
        preserveEGLContextOnPause = true
        rendererImpl = StrikeZoneRenderer(engine)
        setRenderer(rendererImpl)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun onDetachedFromWindow() {
        queueEvent { rendererImpl.release() }
        super.onDetachedFromWindow()
    }
}

private class StrikeZoneRenderer(
    private val engine: GameEngine
) : GLSurfaceView.Renderer {

    private data class MapBatch(
        val matTag: MatTag,
        val vbo: MeshVbo,
        val isTranslucent: Boolean
    )

    private data class CachedBadge(
        var revision: Int = -1,
        var texId: Int = 0
    )

    private data class PbrParams(
        val metallic: Float,
        val roughness: Float,
        val envReflect: Float,
        val bumpScale: Float = 1.0f
    )

    private class SnapBot {
        var id = ""
        var name = ""
        var team = Team.BLUE
        var posX = 0f; var posY = 0f; var posZ = 0f
        var yaw = 0f
        var health = 100f
        var maxHealth = 100f
        var alive = true
        var holdingMelee = false
        var meleeSwingTimer = 0f
        var flashTimer = 0f
        var walkPhase = 0f
        var walkWeight = 0f
        var crouchAmount = 0f
        var crouchTimer = 0f
        var slideTimer = 0f
        var deathElapsed = 0f
        var deathDir = 1f
        var deathSideRoll = 0f
        var deathStyle = BotDeathStyle.NORMAL
        var badgeVisible = false
        var badgeRevision = 0
    }

    private class SnapCrate {
        var posX = 0f; var posY = 0f; var posZ = 0f
        var targetGroundY = 0f
        var state = SupplyDropState.FALLING
        var openAnim = 0f
        var openedTimer = 0f
        var swayX = 0f
        var swayZ = 0f
        var flareScale = 1f
        var labelY = 1.45f
        var labelText = ""
    }

    private class SnapLoot {
        var kind = LootKind.MEDKIT
        var weaponId: WeaponId? = null
        var labelFa = ""
        var borderColorArgb = 0
        var renderPosX = 0f; var renderPosY = 0f; var renderPosZ = 0f
        var hopTimer = 0f
        var spinYaw = 0f
        var hoverOffsetY = 0.22f
    }

    private class SnapTracer {
        var sx = 0f; var sy = 0f; var sz = 0f
        var ex = 0f; var ey = 0f; var ez = 0f
        var age = 0f; var maxAge = 0.08f
        var style = TracerStyle.PLAYER
    }

    private class SnapParticle {
        var kind = ParticleKind.SPARK
        var isMythic = false
        var px = 0f; var py = 0f; var pz = 0f
        var rx = 0f; var ry = 0f; var rz = 0f
        var currentScale = 1f
        var alpha = 1f
    }

    private class SnapBlast {
        var isMythic = false
        var px = 0f; var py = 0f; var pz = 0f
        var rotZ = 0f
        var currentScale = 1f
        var alpha = 1f
    }

    private class SnapShard {
        var isSpike = false
        var colorVariant = 0
        var px = 0f; var py = 0f; var pz = 0f
        var rx = 0f; var ry = 0f; var rz = 0f
        var currentScale = 1f
        var alpha = 1f
    }

    private val textures = TextureStore()
    private val primitives = PrimitiveLibrary()
    private val mapBatches = ArrayList<MapBatch>()
    private var lastMapRevision = -1

    private val botBadges = HashMap<String, CachedBadge>()
    private val labelTextures = HashMap<String, Int>()

    private var skyQuadVbo = 0
    private var skyProgram = 0
    private var litProgram = 0
    private var unlitProgram = 0
    private var shadowProgram = 0

    // Shadow Map FBO resources
    private var shadowFbo = 0
    private var shadowDepthTex = 0
    private var shadowMapSize = 0
    private var shadowsReady = false
    private var isSoftwareGl = false
    private var dynamicPerfTier = 0 // 0=full, 1=balanced, 2=fast

    // Snapshot state copied quickly under engine.stateLock
    private var snapSettings = GameSettings()
    private var snapPhase = GamePhase.LOBBY
    private var snapSelectedMap = MapId.NUKETOWN
    private var snapSelectedWeapon = WeaponId.M4A1
    private var snapSelectedMelee = MeleeId.KNIFE
    private var snapSelectedSkin = SkinId.MATTE_BLACK
    private var snapMapRevision = -1
    private var snapMap: MapBuildResult? = null
    private var snapCamX = 0f; private var snapCamY = 0f; private var snapCamZ = 0f
    private var snapCamYaw = 0f; private var snapCamPitch = 0f; private var snapCamRoll = 0f
    private var snapCamFov = 72f
    private var snapMuzzleX = 0f; private var snapMuzzleY = 0f; private var snapMuzzleZ = 0f
    private var snapMuzzleIntensity = 0f
    private var snapMuzzleMythic = false
    private var snapViewModel = ViewModelAnimState()
    private var snapLobbyViewMode = "main"
    private var snapLobbyAnchorYaw = 0.14f
    private var snapLobbyWeaponBobY = 0f
    private var snapLobbyWeaponSpinY = 0f
    private var snapLobbyShowcaseMode = "gun"
    private var snapLobbyIdleTime = 0f

    private val snapBots = ArrayList<SnapBot>(16)
    private var snapBotCount = 0
    private val snapCrates = ArrayList<SnapCrate>(8)
    private var snapCrateCount = 0
    private val snapLoot = ArrayList<SnapLoot>(24)
    private var snapLootCount = 0
    private val snapTracers = ArrayList<SnapTracer>(36)
    private var snapTracerCount = 0
    private val snapParticles = ArrayList<SnapParticle>(140)
    private var snapParticleCount = 0
    private val snapBlasts = ArrayList<SnapBlast>(8)
    private var snapBlastCount = 0
    private val snapShards = ArrayList<SnapShard>(84)
    private var snapShardCount = 0

    // Sky uniforms
    private var uSkyTopLoc = 0
    private var uSkyBottomLoc = 0
    private var uSkyFogColorLoc = 0
    private var uSkySunDirLoc = 0
    private var uSkyCamFwdLoc = 0
    private var uSkyCamRightLoc = 0
    private var uSkyCamUpLoc = 0
    private var uSkyTanHalfFovLoc = 0
    private var uSkyAspectLoc = 0
    private var uSkyTimeLoc = 0
    private var uSkyCloudOctavesLoc = 0

    // Shadow pass uniforms
    private var uShadowLightMvpLoc = 0

    // Lit uniforms
    private var uLitMvpLoc = 0
    private var uLitModelLoc = 0
    private var uLitNormalMatLoc = 0
    private var uLitLightVpLoc = 0
    private var uLitTexLoc = 0
    private var uLitShadowMapLoc = 0
    private var uLitTintLoc = 0
    private var uLitEmissiveLoc = 0
    private var uLitFogColorLoc = 0
    private var uLitFogDensityLoc = 0
    private var uLitCamPosLoc = 0
    private var uLitSunDirLoc = 0
    private var uLitSunColorLoc = 0
    private var uLitAmbientSkyLoc = 0
    private var uLitAmbientGroundLoc = 0
    private var uLitMuzzlePosLoc = 0
    private var uLitMuzzleColorLoc = 0
    private var uLitWorldAoLoc = 0
    private var uLitMatPropsLoc = 0 // vec3(metallic, roughness, envReflect)
    private var uLitBumpScaleLoc = 0
    private var uLitShadowStrengthLoc = 0
    private var uLitShadowTexelLoc = 0
    private var uLitShadowSamplesLoc = 0
    private var uLitShadowsEnabledLoc = 0
    private var uLitTimeLoc = 0
    private var uLitIsWaterLoc = 0
    private var uLitCrystalFxLoc = 0

    // Unlit uniforms
    private var uUnlitMvpLoc = 0
    private var uUnlitTexLoc = 0
    private var uUnlitColorLoc = 0

    private var viewportWidth = 1280
    private var viewportHeight = 720
    private var aspect = 16f / 9f
    private var lastFrameNs = 0L
    private var elapsedClock = 0f

    // Reusable matrix scratchpad
    private val projMatrix = FloatArray(16)
    private val camWorldMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val viewProjMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val invTempMatrix = FloatArray(16)
    private val normalMat3 = FloatArray(9)

    private val lightViewMatrix = FloatArray(16)
    private val lightProjMatrix = FloatArray(16)
    private val lightViewProjMatrix = FloatArray(16)
    private val lightMvpMatrix = FloatArray(16)

    private val mRoot = FloatArray(16)
    private val mBody = FloatArray(16)
    private val mWaist = FloatArray(16)
    private val mSub = FloatArray(16)
    private val mSub2 = FloatArray(16)
    private val mPart = FloatArray(16)
    private val mPartLocal = FloatArray(16)

    private val tmpCamFwd = FloatArray(3)
    private val tmpCamRight = FloatArray(3)
    private val tmpCamUp = FloatArray(3)
    private val tmpVec4 = FloatArray(4)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        val rendererStr = GLES30.glGetString(GLES30.GL_RENDERER).orEmpty()
        isSoftwareGl = rendererStr.contains("swiftshader", ignoreCase = true) ||
            rendererStr.contains("llvmpipe", ignoreCase = true) ||
            rendererStr.contains("softpipe", ignoreCase = true)
        dynamicPerfTier = if (isSoftwareGl) 1 else 0

        textures.initAll()
        primitives.init()
        initShaders()
        initSkyQuad()
        ensureShadowMapSize(if (isSoftwareGl) 768 else 1024)
        lastMapRevision = -1
        botBadges.clear()
        labelTextures.clear()
        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportWidth = max(1, width)
        viewportHeight = max(1, height)
        aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        GLES30.glViewport(0, 0, viewportWidth, viewportHeight)
    }

    private fun captureFrameSnapshot() {
        synchronized(engine.stateLock) {
            snapSettings = engine.settings.value
            snapPhase = engine.gamePhase
            snapSelectedMap = engine.selectedMap
            snapSelectedWeapon = engine.selectedWeapon
            snapSelectedMelee = engine.selectedMelee
            snapSelectedSkin = engine.selectedSkin
            snapMapRevision = engine.mapRevision
            snapMap = engine.currentMap

            snapCamX = engine.cameraPos.x
            snapCamY = engine.cameraPos.y
            snapCamZ = engine.cameraPos.z
            snapCamYaw = engine.cameraYaw
            snapCamPitch = engine.cameraPitch
            snapCamRoll = engine.cameraRoll
            snapCamFov = engine.cameraFov

            snapMuzzleX = engine.muzzleLightPos.x
            snapMuzzleY = engine.muzzleLightPos.y
            snapMuzzleZ = engine.muzzleLightPos.z
            snapMuzzleIntensity = engine.muzzleLightIntensity
            snapMuzzleMythic = engine.muzzleLightMythic
            snapViewModel = engine.viewModelState

            snapLobbyViewMode = engine.lobbyViewMode
            snapLobbyAnchorYaw = engine.lobbyAnchorYaw
            snapLobbyWeaponBobY = engine.lobbyWeaponBobY
            snapLobbyWeaponSpinY = engine.lobbyWeaponSpinY
            snapLobbyShowcaseMode = engine.lobbyShowcaseMode
            snapLobbyIdleTime = engine.lobbyIdleTime

            if (snapPhase == GamePhase.LOBBY) {
                snapBotCount = 0
                snapCrateCount = 0
                snapLootCount = 0
                snapTracerCount = 0
                snapParticleCount = 0
                snapBlastCount = 0
                snapShardCount = 0
                return@synchronized
            }

            val bots = engine.botManager.bots
            snapBotCount = bots.size
            for (i in bots.indices) {
                val b = bots[i]
                val sb = if (i < snapBots.size) snapBots[i] else SnapBot().also { snapBots.add(it) }
                sb.id = b.id
                sb.name = b.name
                sb.team = b.team
                sb.posX = b.position.x; sb.posY = b.position.y; sb.posZ = b.position.z
                sb.yaw = b.yaw
                sb.health = b.health
                sb.maxHealth = b.maxHealth
                sb.alive = b.alive
                sb.holdingMelee = b.holdingMelee
                sb.meleeSwingTimer = b.meleeSwingTimer
                sb.flashTimer = b.flashTimer
                sb.walkPhase = b.walkPhase
                sb.walkWeight = b.walkWeight
                sb.crouchAmount = b.crouchAmount
                sb.crouchTimer = b.crouchTimer
                sb.slideTimer = b.slideTimer
                sb.deathElapsed = b.deathElapsed
                sb.deathDir = b.deathDir
                sb.deathSideRoll = b.deathSideRoll
                sb.deathStyle = b.deathStyle
                sb.badgeVisible = b.badgeVisible
                sb.badgeRevision = b.badgeRevision
            }

            val crates = engine.supplyDrops.crates
            snapCrateCount = crates.size
            for (i in crates.indices) {
                val c = crates[i]
                val sc = if (i < snapCrates.size) snapCrates[i] else SnapCrate().also { snapCrates.add(it) }
                sc.posX = c.position.x; sc.posY = c.position.y; sc.posZ = c.position.z
                sc.targetGroundY = c.targetGroundY
                sc.state = c.state
                sc.openAnim = c.openAnim
                sc.openedTimer = c.openedTimer
                sc.swayX = c.swayX; sc.swayZ = c.swayZ
                sc.flareScale = c.flareScale
                sc.labelY = c.labelY
                sc.labelText = c.labelText
            }

            val loots = engine.supplyDrops.lootItems
            snapLootCount = loots.size
            for (i in loots.indices) {
                val it = loots[i]
                val sl = if (i < snapLoot.size) snapLoot[i] else SnapLoot().also { snapLoot.add(it) }
                sl.kind = it.kind
                sl.weaponId = it.weaponId
                sl.labelFa = it.labelFa
                sl.borderColorArgb = it.borderColorArgb
                sl.renderPosX = it.renderPos.x; sl.renderPosY = it.renderPos.y; sl.renderPosZ = it.renderPos.z
                sl.hopTimer = it.hopTimer
                sl.spinYaw = it.spinYaw
                sl.hoverOffsetY = it.hoverOffsetY
            }

            var tc = 0
            for (t in engine.vfx.tracers) {
                if (!t.active) continue
                val st = if (tc < snapTracers.size) snapTracers[tc] else SnapTracer().also { snapTracers.add(it) }
                st.sx = t.start.x; st.sy = t.start.y; st.sz = t.start.z
                st.ex = t.end.x; st.ey = t.end.y; st.ez = t.end.z
                st.age = t.age; st.maxAge = t.maxAge
                st.style = t.style
                tc++
            }
            snapTracerCount = tc

            var pc = 0
            for (p in engine.vfx.particles) {
                if (!p.active) continue
                val sp = if (pc < snapParticles.size) snapParticles[pc] else SnapParticle().also { snapParticles.add(it) }
                sp.kind = p.kind
                sp.isMythic = p.isMythic
                sp.px = p.pos.x; sp.py = p.pos.y; sp.pz = p.pos.z
                sp.rx = p.rot.x; sp.ry = p.rot.y; sp.rz = p.rot.z
                sp.currentScale = p.currentScale
                sp.alpha = p.alpha
                pc++
            }
            snapParticleCount = pc

            var bc = 0
            for (b in engine.vfx.blasts) {
                if (!b.active) continue
                val sb = if (bc < snapBlasts.size) snapBlasts[bc] else SnapBlast().also { snapBlasts.add(it) }
                sb.isMythic = b.isMythic
                sb.px = b.pos.x; sb.py = b.pos.y; sb.pz = b.pos.z
                sb.rotZ = b.rot.z
                sb.currentScale = b.currentScale
                sb.alpha = b.alpha
                bc++
            }
            snapBlastCount = bc

            var scCount = 0
            for (s in engine.vfx.diamondShards) {
                if (!s.active) continue
                val ss = if (scCount < snapShards.size) snapShards[scCount] else SnapShard().also { snapShards.add(it) }
                ss.isSpike = s.isSpike
                ss.colorVariant = s.colorVariant
                ss.px = s.pos.x; ss.py = s.pos.y; ss.pz = s.pos.z
                ss.rx = s.rot.x; ss.ry = s.rot.y; ss.rz = s.rot.z
                ss.currentScale = s.currentScale
                ss.alpha = s.alpha
                scCount++
            }
            snapShardCount = scCount
        }
    }

    private fun effectiveQuality(requested: GraphicsQuality): GraphicsQuality {
        if (dynamicPerfTier >= 2) {
            return when (requested) {
                GraphicsQuality.ULTRA -> GraphicsQuality.MEDIUM
                GraphicsQuality.HIGH -> GraphicsQuality.LOW
                else -> GraphicsQuality.LOW
            }
        }
        if (dynamicPerfTier == 1) {
            return when (requested) {
                GraphicsQuality.ULTRA -> GraphicsQuality.HIGH
                GraphicsQuality.HIGH -> GraphicsQuality.MEDIUM
                else -> requested
            }
        }
        return requested
    }

    override fun onDrawFrame(gl: GL10?) {
        val nowNs = System.nanoTime()
        val rawDt = if (lastFrameNs == 0L) 1f / 60f else ((nowNs - lastFrameNs) / 1_000_000_000.0).toFloat()
        lastFrameNs = nowNs
        elapsedClock += min(0.05f, max(0.001f, rawDt))

        engine.stepSimulation(rawDt)
        captureFrameSnapshot()

        val effQuality = effectiveQuality(snapSettings.graphicsQuality)
        val mapCfg = GameConstants.MAPS.getValue(snapSelectedMap)
        val desiredShadowRes = when (effQuality) {
            GraphicsQuality.LOW -> 512
            GraphicsQuality.MEDIUM -> 768
            GraphicsQuality.HIGH -> 1024
            GraphicsQuality.ULTRA -> 1536
        }
        if (desiredShadowRes != shadowMapSize) {
            ensureShadowMapSize(desiredShadowRes)
        }

        if (lastMapRevision != snapMapRevision) {
            rebuildMapBatches(snapMap)
            lastMapRevision = snapMapRevision
        }

        val fov = snapCamFov.coerceIn(18f, 95f)
        Matrix.perspectiveM(projMatrix, 0, fov, aspect, 0.05f, 380f)

        Matrix.setIdentityM(camWorldMatrix, 0)
        Matrix.translateM(camWorldMatrix, 0, snapCamX, snapCamY, snapCamZ)
        Matrix.rotateM(camWorldMatrix, 0, radToDeg(snapCamYaw), 0f, 1f, 0f)
        Matrix.rotateM(camWorldMatrix, 0, radToDeg(snapCamPitch), 1f, 0f, 0f)
        Matrix.rotateM(camWorldMatrix, 0, radToDeg(snapCamRoll), 0f, 0f, 1f)
        Matrix.invertM(viewMatrix, 0, camWorldMatrix, 0)
        Matrix.multiplyMM(viewProjMatrix, 0, projMatrix, 0, viewMatrix, 0)

        tmpCamRight[0] = camWorldMatrix[0]; tmpCamRight[1] = camWorldMatrix[1]; tmpCamRight[2] = camWorldMatrix[2]
        tmpCamUp[0] = camWorldMatrix[4]; tmpCamUp[1] = camWorldMatrix[5]; tmpCamUp[2] = camWorldMatrix[6]
        tmpCamFwd[0] = -camWorldMatrix[8]; tmpCamFwd[1] = -camWorldMatrix[9]; tmpCamFwd[2] = -camWorldMatrix[10]

        val sunX = mapCfg.sunPosition.first
        val sunY = mapCfg.sunPosition.second
        val sunZ = mapCfg.sunPosition.third
        val sunLen = max(0.001f, sqrt(sunX * sunX + sunY * sunY + sunZ * sunZ))
        val sdx = sunX / sunLen
        val sdy = sunY / sunLen
        val sdz = sunZ / sunLen

        // 0. Directional Sun Shadow Depth Pass
        if (shadowsReady) {
            renderDirectionalShadowPass(sdx, sdy, sdz)
        }

        // Restore main screen framebuffer & viewport
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, viewportWidth, viewportHeight)
        GLES30.glClearColor(
            redF(mapCfg.fogColor),
            greenF(mapCfg.fogColor),
            blueF(mapCfg.fogColor),
            1f
        )
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        // 1. Sky Dome + Volumetric Procedural Clouds
        drawSkyDome(mapCfg, fov, sdx, sdy, sdz, effQuality)

        // 2. Lit Opaque World Pass (with Directional Shadows + PBR Lighting)
        beginLitPass(
            mapCfg = mapCfg,
            sdx = sdx,
            sdy = sdy,
            sdz = sdz,
            worldAo = 1f,
            shadowStrength = if (shadowsReady) 1.0f else 0f,
            quality = effQuality
        )

        Matrix.setIdentityM(mRoot, 0)
        setLitModelAndNormal(mRoot)
        for (batch in mapBatches) {
            if (batch.isTranslucent) continue
            val tex = textures.mapTextures[batch.matTag] ?: textures.whiteTex
            val tint = mapMatTint(batch.matTag)
            val pbr = mapMatPbr(batch.matTag)
            val em = mapMatEmissive(batch.matTag)
            GLES30.glUniform4f(uLitTintLoc, tint[0], tint[1], tint[2], 1f)
            GLES30.glUniform3f(uLitEmissiveLoc, em[0], em[1], em[2])
            setPbrUniforms(pbr)
            GLES30.glUniform1f(uLitIsWaterLoc, 0f)
            bindTexture2D(tex)
            drawVbo(batch.vbo)
        }

        if (snapPhase != GamePhase.LOBBY) {
            drawBotsOpaque()
            drawSupplyCratesOpaque()
            drawGroundLootOpaque()
            drawVfxOpaque()
        }

        // 3. Translucent World Pass (Windows, Animated Water, VFX, Badges, Labels)
        GLES30.glDepthMask(false)
        beginLitPass(
            mapCfg = mapCfg,
            sdx = sdx,
            sdy = sdy,
            sdz = sdz,
            worldAo = 1f,
            shadowStrength = if (shadowsReady) 0.72f else 0f,
            quality = effQuality
        )
        Matrix.setIdentityM(mRoot, 0)
        setLitModelAndNormal(mRoot)
        GLES30.glUniform3f(uLitEmissiveLoc, 0f, 0f, 0f)
        for (batch in mapBatches) {
            if (!batch.isTranslucent) continue
            val tex = textures.mapTextures[batch.matTag] ?: textures.whiteTex
            val isWater = batch.matTag == MatTag.WATER
            val alpha = if (isWater) 0.84f else 0.66f
            GLES30.glUniform4f(uLitTintLoc, 1f, 1f, 1f, alpha)
            setPbrUniforms(mapMatPbr(batch.matTag))
            GLES30.glUniform1f(uLitIsWaterLoc, if (isWater) 1f else 0f)
            bindTexture2D(tex)
            drawVbo(batch.vbo)
        }
        GLES30.glUniform1f(uLitIsWaterLoc, 0f)

        if (snapPhase != GamePhase.LOBBY) {
            drawWorldTranslucentEntities()
        }
        GLES30.glDepthMask(true)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        // 4. Camera-Space Layer (Clear Depth so ViewModel & Lobby Showcase never clip into walls)
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
        if (snapPhase == GamePhase.LOBBY) {
            drawLobbyShowcase(mapCfg, sdx, sdy, sdz, effQuality)
        } else if (snapViewModel.visible) {
            drawFirstPersonViewModel(mapCfg, sdx, sdy, sdz, effQuality)
        }

        val spentNs = System.nanoTime() - nowNs
        val spentMs = spentNs / 1_000_000f
        if (spentMs > 120f && dynamicPerfTier < 2) {
            dynamicPerfTier++
        }

        val targetFps = snapSettings.targetFps.coerceIn(30, 120)
        val targetFrameNs = 1_000_000_000L / targetFps
        val remainMs = (targetFrameNs - spentNs) / 1_000_000L
        if (remainMs in 1..25) {
            try {
                Thread.sleep(remainMs)
            } catch (_: InterruptedException) {
            }
        }
    }

    // ==================== DIRECTIONAL SUN SHADOW PASS ====================

    private fun ensureShadowMapSize(size: Int) {
        if (shadowFbo != 0) {
            GLES30.glDeleteFramebuffers(1, intArrayOf(shadowFbo), 0)
            shadowFbo = 0
        }
        if (shadowDepthTex != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(shadowDepthTex), 0)
            shadowDepthTex = 0
        }
        shadowMapSize = size
        shadowsReady = false

        val texIds = IntArray(1)
        GLES30.glGenTextures(1, texIds, 0)
        shadowDepthTex = texIds[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowDepthTex)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24,
            size, size, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_MODE, GLES30.GL_COMPARE_REF_TO_TEXTURE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_FUNC, GLES30.GL_LEQUAL)

        val fboIds = IntArray(1)
        GLES30.glGenFramebuffers(1, fboIds, 0)
        shadowFbo = fboIds[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT,
            GLES30.GL_TEXTURE_2D, shadowDepthTex, 0
        )
        GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0)
        GLES30.glReadBuffer(GLES30.GL_NONE)

        var status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        if (status != GLES30.GL_FRAMEBUFFER_COMPLETE) {
            // Fallback to 16-bit depth component if 24-bit depth texture FBO isn't supported
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowDepthTex)
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT16,
                size, size, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_SHORT, null
            )
            status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        }
        shadowsReady = (status == GLES30.GL_FRAMEBUFFER_COMPLETE)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
    }

    private fun renderDirectionalShadowPass(sdx: Float, sdy: Float, sdz: Float) {
        val focusX: Float
        val focusZ: Float
        val orthoExtent: Float
        if (snapPhase == GamePhase.LOBBY) {
            focusX = 0f
            focusZ = 0f
            orthoExtent = 44f
        } else {
            focusX = snapCamX + tmpCamFwd[0] * 14f
            focusZ = snapCamZ + tmpCamFwd[2] * 14f
            orthoExtent = 38f
        }

        Matrix.setLookAtM(
            lightViewMatrix, 0,
            focusX + sdx * 95f, 1.5f + sdy * 95f, focusZ + sdz * 95f,
            focusX, 1.5f, focusZ,
            0f, 1f, 0f
        )
        Matrix.orthoM(
            lightProjMatrix, 0,
            -orthoExtent, orthoExtent,
            -orthoExtent, orthoExtent,
            10f, 200f
        )
        Matrix.multiplyMM(lightViewProjMatrix, 0, lightProjMatrix, 0, lightViewMatrix, 0)

        // Texel-snap light projection origin to eliminate shadow edge shimmering
        tmpVec4[0] = 0f; tmpVec4[1] = 0f; tmpVec4[2] = 0f; tmpVec4[3] = 1f
        Matrix.multiplyMV(tmpVec4, 0, lightViewProjMatrix, 0, tmpVec4, 0)
        val halfRes = shadowMapSize * 0.5f
        val tx = tmpVec4[0] * halfRes
        val ty = tmpVec4[1] * halfRes
        val roundOffX = (floor(tx + 0.5f) - tx) / halfRes
        val roundOffY = (floor(ty + 0.5f) - ty) / halfRes
        lightProjMatrix[12] += roundOffX
        lightProjMatrix[13] += roundOffY
        Matrix.multiplyMM(lightViewProjMatrix, 0, lightProjMatrix, 0, lightViewMatrix, 0)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
        GLES30.glViewport(0, 0, shadowMapSize, shadowMapSize)
        GLES30.glColorMask(false, false, false, false)
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glPolygonOffset(2.2f, 4.0f)

        GLES30.glUseProgram(shadowProgram)

        // Static opaque map batches (skip translucent WINDOW/WATER so sunlight beams through windows!)
        GLES30.glUniformMatrix4fv(uShadowLightMvpLoc, 1, false, lightViewProjMatrix, 0)
        for (batch in mapBatches) {
            if (batch.isTranslucent) continue
            drawShadowVbo(batch.vbo)
        }

        if (snapPhase != GamePhase.LOBBY) {
            drawBotsShadow()
            drawSupplyCratesShadow()
            drawGroundLootShadow()
        }

        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glColorMask(true, true, true, true)
    }

    private fun drawShadowShape(
        parentMatrix: FloatArray,
        shape: PrimitiveShape,
        px: Float, py: Float, pz: Float,
        rx: Float, ry: Float, rz: Float,
        sx: Float, sy: Float, sz: Float
    ) {
        Matrix.setIdentityM(mPartLocal, 0)
        Matrix.translateM(mPartLocal, 0, px, py, pz)
        applyEulerXYZ(mPartLocal, rx, ry, rz)
        Matrix.scaleM(mPartLocal, 0, sx, sy, sz)
        Matrix.multiplyMM(mPart, 0, parentMatrix, 0, mPartLocal, 0)
        Matrix.multiplyMM(lightMvpMatrix, 0, lightViewProjMatrix, 0, mPart, 0)
        GLES30.glUniformMatrix4fv(uShadowLightMvpLoc, 1, false, lightMvpMatrix, 0)
        drawShadowVbo(primitives.get(shape))
    }

    private fun drawShadowModelParts(parentMatrix: FloatArray, parts: List<ModelPart>) {
        for (p in parts) {
            if (p.additive || p.role == PartMaterialRole.RETICLE) continue
            Matrix.setIdentityM(mPartLocal, 0)
            Matrix.translateM(mPartLocal, 0, p.px, p.py, p.pz)
            applyEulerXYZ(mPartLocal, p.rx, p.ry, p.rz)
            Matrix.scaleM(mPartLocal, 0, p.sx, p.sy, p.sz)
            Matrix.multiplyMM(mPart, 0, parentMatrix, 0, mPartLocal, 0)
            Matrix.multiplyMM(lightMvpMatrix, 0, lightViewProjMatrix, 0, mPart, 0)
            GLES30.glUniformMatrix4fv(uShadowLightMvpLoc, 1, false, lightMvpMatrix, 0)
            drawShadowVbo(primitives.get(p.shape))
        }
    }

    private fun drawShadowVbo(vbo: MeshVbo) {
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo.vboId)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 8 * 4, 0)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, vbo.vertexCount)
        GLES30.glDisableVertexAttribArray(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    // ==================== LOBBY SHOWCASE ====================

    private fun drawLobbyShowcase(
        mapCfg: com.example.model.MapConfig,
        sdx: Float,
        sdy: Float,
        sdz: Float,
        quality: GraphicsQuality
    ) {
        if (snapLobbyViewMode == "main") {
            Matrix.setIdentityM(mRoot, 0)
            Matrix.multiplyMM(mRoot, 0, camWorldMatrix, 0, identityTranslated(0f, -0.82f, -2.55f), 0)
            Matrix.rotateM(mRoot, 0, radToDeg(snapLobbyAnchorYaw), 0f, 1f, 0f)

            GLES30.glDepthMask(false)
            Matrix.setIdentityM(mSub, 0)
            Matrix.translateM(mSub, 0, mRoot, 0, 0f, 0.018f, 0f)
            Matrix.rotateM(mSub, 0, -90f, 1f, 0f, 0f)
            Matrix.scaleM(mSub, 0, 1.32f, 1.32f, 1f)
            drawUnlitQuad(mSub, textures.contactShadowTex, 1f, 1f, 1f, 0.62f, additive = false)
            GLES30.glDepthMask(true)

            beginLitPass(mapCfg, sdx, sdy, sdz, worldAo = 0f, shadowStrength = 0f, quality = quality)
            setPbrUniforms(PbrParams(0.15f, 0.45f, 0.25f, 0.9f))
            drawLitShape(mRoot, PrimitiveShape.CYLINDER, textures.polymerTex, 0x1A2230, 0x000000, 0f, -0.02f, 0f, 0f, 0f, 0f, 1.24f, 0.04f, 1.24f)
            setPbrUniforms(PbrParams(0.92f, 0.22f, 0.85f, 0.4f))
            drawLitShape(mRoot, PrimitiveShape.CYLINDER, textures.brassTex, 0xF5B82E, 0x996B0A, 0f, 0.002f, 0f, 0f, 0f, 0f, 1.27f, 0.012f, 1.27f)

            drawLobbyOperatorRig()
        } else {
            Matrix.setIdentityM(mRoot, 0)
            Matrix.multiplyMM(mRoot, 0, camWorldMatrix, 0, identityTranslated(0.04f, -0.02f, -0.94f), 0)
            Matrix.rotateM(mRoot, 0, radToDeg(snapLobbyAnchorYaw), 0f, 1f, 0f)

            beginLitPass(mapCfg, sdx, sdy, sdz, worldAo = 0f, shadowStrength = 0f, quality = quality)
            setPbrUniforms(PbrParams(0.15f, 0.45f, 0.25f, 0.9f))
            drawLitShape(mRoot, PrimitiveShape.CYLINDER, textures.polymerTex, 0x151D2B, 0x000000, 0f, -0.19f, 0f, 0f, 0f, 0f, 0.69f, 0.024f, 0.69f)
            setPbrUniforms(PbrParams(0.92f, 0.22f, 0.85f, 0.4f))
            drawLitShape(mRoot, PrimitiveShape.CYLINDER, textures.brassTex, 0xF5B82E, 0xB88212, 0f, -0.175f, 0f, 0f, 0f, 0f, 0.71f, 0.008f, 0.71f)

            Matrix.setIdentityM(mBody, 0)
            Matrix.translateM(mBody, 0, mRoot, 0, 0f, snapLobbyWeaponBobY, 0f)
            val baseRotY = (PI.toFloat() / 2.2f) + snapLobbyWeaponSpinY
            Matrix.rotateM(mBody, 0, radToDeg(baseRotY), 0f, 1f, 0f)

            if (snapLobbyShowcaseMode == "melee") {
                val mId = snapSelectedMelee
                val sc = when (mId) {
                    MeleeId.KATANA -> 0.68f
                    MeleeId.WRENCH -> 1.15f
                    MeleeId.KNIFE -> 1.32f
                }
                Matrix.rotateM(mBody, 0, radToDeg(-0.22f), 1f, 0f, 0f)
                Matrix.rotateM(mBody, 0, radToDeg(0.18f), 0f, 0f, 1f)
                Matrix.scaleM(mBody, 0, sc, sc, sc)
                drawModelParts(mBody, WeaponBlueprintFactory.meleeParts.getValue(mId), snapSelectedSkin, null, 0f, 0f, 0f, 0f, true)
            } else {
                val wId = snapSelectedWeapon
                val sc = when (wId) {
                    WeaponId.DEAGLE -> 1.38f
                    WeaponId.MP5, WeaponId.P90 -> 1.06f
                    WeaponId.AWP -> 0.78f
                    WeaponId.SHOTGUN -> 0.88f
                    else -> 0.95f
                }
                Matrix.scaleM(mBody, 0, sc, sc, sc)
                val mount = GameEngine.WEAPON_MOUNTS.getValue(wId)
                drawModelParts(
                    parentMatrix = mBody,
                    parts = WeaponBlueprintFactory.weaponParts.getValue(wId),
                    skinId = snapSelectedSkin,
                    mount = mount,
                    magX = 0f,
                    magY = 0f,
                    magZ = 0f,
                    chargingZ = 0f,
                    magVisible = true
                )
            }
        }
    }

    private fun drawLobbyOperatorRig() {
        val elapsed = snapLobbyIdleTime
        val clothCol = 0x51606E
        val armorCol = 0x1E3A5F
        val goldCol = 0xF5B82E
        val gearCol = 0x151921
        val visorCol = 0x38BDF8

        for (side in intArrayOf(-1, 1)) {
            val strideZ = if (side < 0) 0.06f else -0.06f
            val rotX = if (side < 0) -0.08f else 0.06f
            Matrix.setIdentityM(mBody, 0)
            Matrix.translateM(mBody, 0, mRoot, 0, side * 0.145f, 0.89f, strideZ)
            applyEulerXYZ(mBody, rotX, side * -0.1f, side * 0.03f)
            setPbrUniforms(PbrParams(0.05f, 0.84f, 0.08f, 1.1f))
            drawLitShape(mBody, PrimitiveShape.CHAMFER_CUBE, textures.sleeveTex, clothCol, 0, 0f, -0.21f, 0f, 0f, 0f, 0f, 0.185f, 0.43f, 0.21f)
            setPbrUniforms(PbrParams(0.18f, 0.56f, 0.2f, 0.9f))
            drawLitShape(mBody, PrimitiveShape.CHAMFER_CUBE, textures.polymerTex, gearCol, 0, side * 0.1f, -0.19f, 0.01f, 0f, 0f, 0f, 0.05f, 0.2f, 0.14f)

            Matrix.setIdentityM(mSub, 0)
            Matrix.translateM(mSub, 0, mBody, 0, 0f, -0.43f, 0f)
            Matrix.rotateM(mSub, 0, radToDeg(if (strideZ > 0f) 0.12f else 0.06f), 1f, 0f, 0f)
            drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.polymerTex, gearCol, 0, 0f, -0.02f, 0.015f, 0f, 0f, 0f, 0.195f, 0.125f, 0.23f)
            setPbrUniforms(PbrParams(0.05f, 0.84f, 0.08f, 1.1f))
            drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.sleeveTex, clothCol, 0, 0f, -0.2f, 0f, 0f, 0f, 0f, 0.165f, 0.34f, 0.19f)
            setPbrUniforms(PbrParams(0.18f, 0.56f, 0.2f, 0.9f))
            drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.polymerTex, gearCol, 0, 0f, -0.39f, 0.035f, 0f, 0f, 0f, 0.175f, 0.145f, 0.27f)
        }

        drawLitShape(mRoot, PrimitiveShape.CHAMFER_CUBE, textures.polymerTex, gearCol, 0, 0f, 0.92f, 0f, 0f, 0f, 0f, 0.43f, 0.16f, 0.26f)
        setPbrUniforms(PbrParams(0.9f, 0.22f, 0.78f, 0.4f))
        drawLitShape(mRoot, PrimitiveShape.CHAMFER_CUBE, textures.brassTex, goldCol, 0x664400, 0f, 0.94f, 0.13f, 0f, 0f, 0f, 0.1f, 0.07f, 0.04f)

        Matrix.setIdentityM(mWaist, 0)
        Matrix.translateM(mWaist, 0, mRoot, 0, 0f, 0.98f + sin(elapsed * 1.8f) * 0.008f, 0f)
        applyEulerXYZ(mWaist, sin(elapsed * 1.8f) * 0.014f, -0.18f, 0f)

        setPbrUniforms(PbrParams(0.05f, 0.84f, 0.08f, 1.1f))
        drawLitShape(mWaist, PrimitiveShape.CHAMFER_CUBE, textures.sleeveTex, clothCol, 0, 0f, 0.26f, 0f, 0f, 0f, 0f, 0.49f, 0.55f, 0.29f)
        setPbrUniforms(PbrParams(0.68f, 0.38f, 0.45f, 0.8f))
        drawLitShape(mWaist, PrimitiveShape.CHAMFER_CUBE, textures.gunMetalTex, armorCol, 0, 0f, 0.27f, 0f, 0f, 0f, 0f, 0.52f, 0.43f, 0.33f)
        setPbrUniforms(PbrParams(0.9f, 0.22f, 0.78f, 0.4f))
        drawLitShape(mWaist, PrimitiveShape.CHAMFER_CUBE, textures.brassTex, goldCol, 0x664400, 0f, 0.38f, 0.165f, 0f, 0f, 0f, 0.18f, 0.045f, 0.03f)
        setPbrUniforms(PbrParams(0.18f, 0.56f, 0.2f, 0.9f))
        drawLitShape(mWaist, PrimitiveShape.CHAMFER_CUBE, textures.polymerTex, gearCol, 0, 0f, 0.16f, 0.175f, 0f, 0f, 0f, 0.38f, 0.145f, 0.065f)
        drawLitShape(mWaist, PrimitiveShape.CHAMFER_CUBE, textures.polymerTex, gearCol, 0, 0f, 0.29f, -0.2f, 0f, 0f, 0f, 0.34f, 0.36f, 0.15f)

        Matrix.setIdentityM(mSub, 0)
        Matrix.translateM(mSub, 0, mWaist, 0, 0f, 0.65f, 0f)
        applyEulerXYZ(mSub, sin(elapsed * 1.1f) * 0.025f, 0.16f, 0f)
        drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.polymerTex, gearCol, 0, 0f, 0f, 0f, 0f, 0f, 0f, 0.24f, 0.25f, 0.25f)
        setPbrUniforms(PbrParams(0.68f, 0.38f, 0.45f, 0.8f))
        drawLitShape(mSub, PrimitiveShape.SPHERE, textures.gunMetalTex, armorCol, 0, 0f, 0.055f, -0.01f, 0f, 0f, 0f, 0.336f, 0.302f, 0.363f)
        setPbrUniforms(PbrParams(0.9f, 0.22f, 0.78f, 0.4f))
        drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.brassTex, goldCol, 0x553A00, 0f, 0.1f, 0.145f, 0f, 0f, 0f, 0.065f, 0.055f, 0.04f)
        setPbrUniforms(PbrParams(0.15f, 0.12f, 0.9f, 0.1f))
        drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.opticLensTex, visorCol, 0x00D9FF, 0f, 0.015f, 0.125f, 0f, 0f, 0f, 0.22f, 0.075f, 0.06f)

        // Arms
        Matrix.setIdentityM(mSub, 0)
        Matrix.translateM(mSub, 0, mWaist, 0, -0.31f, 0.46f, 0f)
        setPbrUniforms(PbrParams(0.68f, 0.38f, 0.45f, 0.8f))
        drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.gunMetalTex, armorCol, 0, 0f, 0f, 0f, 0f, 0f, 0f, 0.15f, 0.14f, 0.19f)
        setPbrUniforms(PbrParams(0.05f, 0.84f, 0.08f, 1.1f))
        drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.sleeveTex, clothCol, 0, 0.11f, -0.17f, 0.2f, -1.02f, 0f, -0.45f, 0.13f, 0.44f, 0.13f)
        setPbrUniforms(PbrParams(0.18f, 0.56f, 0.2f, 0.9f))
        drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.gloveTex, gearCol, 0, 0.21f, -0.25f, 0.34f, 0f, 0f, 0f, 0.09f, 0.09f, 0.11f)

        Matrix.setIdentityM(mSub, 0)
        Matrix.translateM(mSub, 0, mWaist, 0, 0.31f, 0.46f, 0f)
        setPbrUniforms(PbrParams(0.68f, 0.38f, 0.45f, 0.8f))
        drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.gunMetalTex, armorCol, 0, 0f, 0f, 0f, 0f, 0f, 0f, 0.15f, 0.14f, 0.19f)
        setPbrUniforms(PbrParams(0.05f, 0.84f, 0.08f, 1.1f))
        drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.sleeveTex, clothCol, 0, -0.08f, -0.18f, 0.18f, -1.08f, 0f, 0.25f, 0.13f, 0.44f, 0.13f)
        setPbrUniforms(PbrParams(0.18f, 0.56f, 0.2f, 0.9f))
        drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.gloveTex, gearCol, 0, -0.12f, -0.26f, 0.29f, 0f, 0f, 0f, 0.09f, 0.09f, 0.11f)

        Matrix.setIdentityM(mSub, 0)
        Matrix.translateM(mSub, 0, mWaist, 0, 0.02f, 0.21f, 0.32f)
        applyEulerXYZ(mSub, 0.08f, 1.72f, -0.06f)

        if (snapLobbyShowcaseMode == "melee") {
            val mId = snapSelectedMelee
            val sc = when (mId) {
                MeleeId.KATANA -> 0.62f
                MeleeId.WRENCH -> 0.88f
                MeleeId.KNIFE -> 0.95f
            }
            applyEulerXYZ(mSub, -0.35f, -0.55f, -0.35f)
            Matrix.scaleM(mSub, 0, sc, sc, sc)
            drawModelParts(mSub, WeaponBlueprintFactory.meleeParts.getValue(mId), snapSelectedSkin, null, 0f, 0f, 0f, 0f, true)
        } else {
            val wId = snapSelectedWeapon
            val sc = when (wId) {
                WeaponId.DEAGLE -> 1.05f
                WeaponId.AWP -> 0.72f
                WeaponId.SHOTGUN -> 0.82f
                else -> 0.88f
            }
            Matrix.scaleM(mSub, 0, sc, sc, sc)
            val mount = GameEngine.WEAPON_MOUNTS.getValue(wId)
            drawModelParts(mSub, WeaponBlueprintFactory.weaponParts.getValue(wId), snapSelectedSkin, mount, 0f, 0f, 0f, 0f, true)
        }
    }

    // ==================== FIRST-PERSON VIEWMODEL ====================

    private fun drawFirstPersonViewModel(
        mapCfg: com.example.model.MapConfig,
        sdx: Float,
        sdy: Float,
        sdz: Float,
        quality: GraphicsQuality
    ) {
        val vm = snapViewModel
        Matrix.setIdentityM(mRoot, 0)
        Matrix.multiplyMM(mRoot, 0, camWorldMatrix, 0, identityTranslated(vm.posX, vm.posY, vm.posZ), 0)
        Matrix.rotateM(mRoot, 0, radToDeg(vm.rotY), 0f, 1f, 0f)
        Matrix.rotateM(mRoot, 0, radToDeg(vm.rotX), 1f, 0f, 0f)
        Matrix.rotateM(mRoot, 0, radToDeg(vm.rotZ), 0f, 0f, 1f)

        // Viewmodel receives directional building shadows at 68% intensity so stepping inside/outside casts shade on your rifle!
        beginLitPass(
            mapCfg = mapCfg,
            sdx = sdx,
            sdy = sdy,
            sdz = sdz,
            worldAo = 0f,
            shadowStrength = if (shadowsReady) 0.68f else 0f,
            quality = quality
        )

        when (vm.slot) {
            2 -> {
                drawModelParts(mRoot, WeaponBlueprintFactory.meleeParts.getValue(vm.meleeId), snapSelectedSkin, null, 0f, 0f, 0f, 0f, true)
                val mount = GameEngine.MELEE_MOUNTS.getValue(vm.meleeId)
                drawFirstPersonArms(mRoot, mount.rightGripPos.x, mount.rightGripPos.y, mount.rightGripPos.z, vm.leftHandX, vm.leftHandY, vm.leftHandZ, isMedkit = false)
            }
            3 -> {
                drawModelParts(mRoot, WeaponBlueprintFactory.medkitParts, snapSelectedSkin, null, 0f, 0f, 0f, 0f, true)
                drawFirstPersonArms(mRoot, 0.11f, -0.02f, 0.04f, -0.11f, -0.02f, 0.04f, isMedkit = true)
            }
            else -> {
                val mount = GameEngine.WEAPON_MOUNTS.getValue(vm.weaponId)
                drawModelParts(
                    parentMatrix = mRoot,
                    parts = WeaponBlueprintFactory.weaponParts.getValue(vm.weaponId),
                    skinId = snapSelectedSkin,
                    mount = mount,
                    magX = vm.magX,
                    magY = vm.magY,
                    magZ = vm.magZ,
                    chargingZ = vm.chargingHandleZ,
                    magVisible = vm.magVisible,
                    magRotX = vm.magRotX,
                    magRotY = vm.magRotY,
                    magRotZ = vm.magRotZ
                )
                if (vm.shellVisible) {
                    Matrix.setIdentityM(mSub, 0)
                    Matrix.translateM(mSub, 0, mRoot, 0, vm.shellX, vm.shellY, vm.shellZ)
                    Matrix.rotateM(mSub, 0, radToDeg(vm.shellRotX), 1f, 0f, 0f)
                    drawModelParts(mSub, WeaponBlueprintFactory.shotgunShellParts, snapSelectedSkin, null, 0f, 0f, 0f, 0f, true)
                }
                drawFirstPersonArms(
                    mRoot,
                    mount.rightGripPos.x, mount.rightGripPos.y, mount.rightGripPos.z,
                    vm.leftHandX, vm.leftHandY, vm.leftHandZ,
                    isMedkit = false
                )
            }
        }
    }

    private fun drawFirstPersonArms(
        rootMat: FloatArray,
        rgX: Float, rgY: Float, rgZ: Float,
        lhX: Float, lhY: Float, lhZ: Float,
        isMedkit: Boolean
    ) {
        drawArmLimb(rootMat, 0.25f, -0.15f, 0.44f, rgX, rgY, rgZ, isLeftArm = false, isMedkit = isMedkit)
        drawArmLimb(rootMat, -0.25f, -0.15f, 0.44f, lhX, lhY, lhZ, isLeftArm = true, isMedkit = isMedkit)
    }

    private fun drawArmLimb(
        rootMat: FloatArray,
        shoulderX: Float, shoulderY: Float, shoulderZ: Float,
        handX: Float, handY: Float, handZ: Float,
        isLeftArm: Boolean,
        isMedkit: Boolean
    ) {
        val dx = handX - shoulderX
        val dy = handY - shoulderY
        val dz = handZ - shoulderZ
        val len = max(0.05f, sqrt(dx * dx + dy * dy + dz * dz))
        val nx = dx / len
        val ny = dy / len
        val nz = dz / len

        val yawDeg = radToDeg(atan2(-nx, -nz))
        val pitchDeg = radToDeg(kotlin.math.asin(ny.coerceIn(-1f, 1f)))

        Matrix.setIdentityM(mSub, 0)
        Matrix.translateM(mSub, 0, rootMat, 0, handX, handY, handZ)
        Matrix.rotateM(mSub, 0, yawDeg, 0f, 1f, 0f)
        Matrix.rotateM(mSub, 0, pitchDeg, 1f, 0f, 0f)

        // Tactical Glove Palm + Carbon Fiber Knuckle Plate + Articulated Fingers
        setPbrUniforms(PbrParams(0.14f, 0.58f, 0.16f, 0.9f))
        drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.gloveTex, 0x3D444E, 0, 0f, 0f, 0f, 0f, 0f, 0f, 0.068f, 0.054f, 0.088f)
        setPbrUniforms(PbrParams(0.32f, 0.34f, 0.45f, 0.6f))
        drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.carbonFiberTex, 0x262B32, 0, 0f, 0.026f, -0.014f, 0f, 0f, 0f, 0.064f, 0.012f, 0.032f)
        // Exposed fingertips + thumb
        setPbrUniforms(PbrParams(0.02f, 0.72f, 0.05f, 0.4f))
        drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.fleshTex, 0xE3B9A3, 0, 0f, 0.005f, -0.048f, 0.18f, 0f, 0f, 0.060f, 0.034f, 0.024f)
        val thumbSide = if (isLeftArm) 0.036f else -0.036f
        setPbrUniforms(PbrParams(0.14f, 0.58f, 0.16f, 0.9f))
        drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.gloveTex, 0x363D46, 0, thumbSide, 0.014f, -0.022f, 0f, 0f, if (isLeftArm) -0.3f else 0.3f, 0.020f, 0.022f, 0.044f)

        // Velcro wrist strap
        setPbrUniforms(PbrParams(0.10f, 0.72f, 0.12f, 0.8f))
        drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.polymerTex, 0x22262C, 0, 0f, 0f, 0.046f, 0f, 0f, 0f, 0.072f, 0.058f, 0.026f)

        // Tactical MultiCam Forearm Sleeve
        val armCenterZ = len * 0.48f
        setPbrUniforms(PbrParams(0.04f, 0.86f, 0.06f, 1.15f))
        drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.sleeveTex, 0xA8B0A6, 0, 0f, 0f, armCenterZ, 0f, 0f, 0f, 0.084f, 0.082f, len * 0.90f)

        // Tactical Smartwatch on Left Wrist
        if (isLeftArm && !isMedkit) {
            setPbrUniforms(PbrParams(0.65f, 0.25f, 0.6f, 0.4f))
            drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.gunMetalTex, 0x242A32, 0, 0f, 0.040f, 0.095f, 0f, 0f, 0f, 0.048f, 0.012f, 0.046f)
            setPbrUniforms(PbrParams(0.1f, 0.15f, 0.85f, 0.1f))
            drawLitShape(mSub, PrimitiveShape.CUBE, textures.watchDialTex, 0x38BDF8, 0x164E63, 0f, 0.047f, 0.095f, 0f, 0f, 0f, 0.038f, 0.004f, 0.038f)
        }
    }

    // ==================== BOTS RENDERING (MAIN + SHADOW) ====================

    private fun drawBotsOpaque() {
        for (i in 0 until snapBotCount) {
            val bot = snapBots[i]
            val isCrystalDeath = !bot.alive && bot.deathStyle == BotDeathStyle.DIAMOND
            if (isCrystalDeath && bot.deathElapsed >= 0.95f) continue

            val crystalAmount = if (isCrystalDeath) {
                val t = min(1f, max(0f, bot.deathElapsed / 0.28f))
                t * t * (3f - 2f * t)
            } else 0f
            val crackAmount = if (isCrystalDeath && bot.deathElapsed > 0.50f) {
                val t = min(1f, max(0f, (bot.deathElapsed - 0.50f) / 0.45f))
                t * t * (3f - 2f * t)
            } else 0f
            val innerLight = if (isCrystalDeath && bot.deathElapsed > 0.50f) {
                0.42f + 2.45f * crackAmount.pow(1.25f)
            } else 0f

            val jitterAmp = if (isCrystalDeath && crackAmount > 0f) crackAmount * crackAmount * 0.018f else 0f
            val jx = if (jitterAmp > 0f) sin(elapsedClock * 68f + i * 2.1f) * jitterAmp else 0f
            val jz = if (jitterAmp > 0f) cos(elapsedClock * 61f + i * 1.7f) * jitterAmp else 0f

            Matrix.setIdentityM(mRoot, 0)
            Matrix.translateM(mRoot, 0, bot.posX + jx, bot.posY, bot.posZ + jz)
            Matrix.rotateM(mRoot, 0, radToDeg(bot.yaw), 0f, 1f, 0f)

            val armorCol = when (bot.team) {
                Team.BLUE -> 0x1D4F8C
                Team.RED -> 0x8C1E24
                Team.FFA -> 0x6E3A8C
            }
            val clothCol = when (bot.team) {
                Team.BLUE -> 0x29384D
                Team.RED -> 0x3B2A2D
                Team.FFA -> 0x363042
            }
            val visorCol = when (bot.team) {
                Team.BLUE -> 0x00D9FF
                Team.RED -> 0xFF4B2B
                Team.FFA -> 0xFFAA00
            }
            val gearCol = 0x17191C

            var bodyY = 0f
            var bodyRotX = 0f
            var bodyRotZ = 0f
            val bodyScale = 1f

            if (!bot.alive && !isCrystalDeath) {
                val t = min(1f, bot.deathElapsed / 0.44f)
                val ease = 1f - (1f - t).pow(2.5f)
                bodyRotX = bot.deathDir * 1.48f * ease
                bodyRotZ = bot.deathSideRoll * ease
                bodyY = 0.14f * ease
            } else if (bot.slideTimer > 0f) {
                bodyRotX = -0.78f
                bodyY = -0.34f
            } else if (bot.crouchAmount > 0.01f) {
                bodyY = -bot.crouchAmount * 0.24f
            }

            Matrix.setIdentityM(mBody, 0)
            Matrix.translateM(mBody, 0, mRoot, 0, 0f, bodyY, 0f)
            if (!bot.alive && !isCrystalDeath) {
                applyEulerXYZ(mBody, bodyRotX, 0f, bodyRotZ)
                Matrix.scaleM(mBody, 0, bodyScale, bodyScale, bodyScale)
            } else if (bot.slideTimer > 0f) {
                Matrix.rotateM(mBody, 0, radToDeg(bodyRotX), 1f, 0f, 0f)
            }

            GLES30.glUniform4f(uLitCrystalFxLoc, crystalAmount, crackAmount, innerLight, bot.posY)

            val preservePose = bot.alive || isCrystalDeath
            val walkW = if (preservePose) bot.walkWeight else 0f
            val stride = sin(bot.walkPhase) * 0.62f * walkW
            val lKnee = max(0f, sin(bot.walkPhase + 0.55f)) * 0.92f * walkW
            val rKnee = max(0f, -sin(bot.walkPhase + 0.55f)) * 0.92f * walkW
            val crouchHip = if (preservePose && bot.slideTimer <= 0f) bot.crouchAmount * 0.58f else 0f
            val crouchKnee = if (preservePose && bot.slideTimer <= 0f) bot.crouchAmount * 1.05f else 0f
            val bob = if (preservePose && bot.slideTimer <= 0f) {
                abs(sin(bot.walkPhase)) * 0.052f * walkW - bot.crouchAmount * 0.04f
            } else 0f

            for (side in intArrayOf(-1, 1)) {
                val hipAngle = if (!preservePose) 0f else if (bot.slideTimer > 0f) (if (side < 0) 0.35f else 0.12f) else ((if (side < 0) stride else -stride) - crouchHip)
                val kneeAngle = if (!preservePose) 0f else if (bot.slideTimer > 0f) (if (side < 0) 0.45f else 1.25f) else ((if (side < 0) lKnee else rKnee) + crouchKnee)

                Matrix.setIdentityM(mSub, 0)
                Matrix.translateM(mSub, 0, mBody, 0, side * 0.13f, 0.88f, 0f)
                Matrix.rotateM(mSub, 0, radToDeg(hipAngle), 1f, 0f, 0f)
                setPbrUniforms(PbrParams(0.04f, 0.85f, 0.08f, 1.1f))
                drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.sleeveTex, clothCol, 0, 0f, -0.21f, 0f, 0f, 0f, 0f, 0.18f, 0.42f, 0.2f)

                Matrix.setIdentityM(mSub2, 0)
                Matrix.translateM(mSub2, 0, mSub, 0, 0f, -0.42f, 0f)
                Matrix.rotateM(mSub2, 0, radToDeg(kneeAngle), 1f, 0f, 0f)
                setPbrUniforms(PbrParams(0.18f, 0.52f, 0.2f, 0.9f))
                drawLitShape(mSub2, PrimitiveShape.CHAMFER_CUBE, textures.polymerTex, gearCol, 0, 0f, -0.02f, 0.015f, 0f, 0f, 0f, 0.19f, 0.12f, 0.22f)
                setPbrUniforms(PbrParams(0.04f, 0.85f, 0.08f, 1.1f))
                drawLitShape(mSub2, PrimitiveShape.CHAMFER_CUBE, textures.sleeveTex, clothCol, 0, 0f, -0.2f, 0f, 0f, 0f, 0f, 0.16f, 0.34f, 0.18f)
                setPbrUniforms(PbrParams(0.18f, 0.52f, 0.2f, 0.9f))
                drawLitShape(mSub2, PrimitiveShape.CHAMFER_CUBE, textures.polymerTex, gearCol, 0, 0f, -0.39f, 0.03f, 0f, 0f, 0f, 0.17f, 0.14f, 0.26f)
            }

            setPbrUniforms(PbrParams(0.18f, 0.52f, 0.2f, 0.9f))
            drawLitShape(mBody, PrimitiveShape.CHAMFER_CUBE, textures.polymerTex, gearCol, 0, 0f, 0.92f + bob, 0f, 0f, 0f, 0f, 0.42f, 0.16f, 0.25f)

            val upperRotY = if (preservePose && bot.slideTimer <= 0f) cos(bot.walkPhase) * 0.06f * walkW else 0f
            val upperRotX = if (preservePose && bot.slideTimer <= 0f) 0.07f * walkW + bot.crouchAmount * 0.22f else 0f
            Matrix.setIdentityM(mWaist, 0)
            Matrix.translateM(mWaist, 0, mBody, 0, 0f, 0.98f + bob, 0f)
            Matrix.rotateM(mWaist, 0, radToDeg(upperRotY), 0f, 1f, 0f)
            Matrix.rotateM(mWaist, 0, radToDeg(upperRotX), 1f, 0f, 0f)

            setPbrUniforms(PbrParams(0.04f, 0.85f, 0.08f, 1.1f))
            drawLitShape(mWaist, PrimitiveShape.CHAMFER_CUBE, textures.sleeveTex, clothCol, 0, 0f, 0.26f, 0f, 0f, 0f, 0f, 0.48f, 0.54f, 0.28f)
            setPbrUniforms(PbrParams(0.68f, 0.36f, 0.45f, 0.8f))
            drawLitShape(mWaist, PrimitiveShape.CHAMFER_CUBE, textures.gunMetalTex, armorCol, 0, 0f, 0.27f, 0f, 0f, 0f, 0f, 0.51f, 0.42f, 0.32f)
            setPbrUniforms(PbrParams(0.18f, 0.52f, 0.2f, 0.9f))
            drawLitShape(mWaist, PrimitiveShape.CHAMFER_CUBE, textures.polymerTex, gearCol, 0, 0f, 0.16f, 0.17f, 0f, 0f, 0f, 0.36f, 0.14f, 0.06f)
            drawLitShape(mWaist, PrimitiveShape.CHAMFER_CUBE, textures.polymerTex, gearCol, 0, 0f, 0.29f, -0.19f, 0f, 0f, 0f, 0.32f, 0.34f, 0.14f)

            // Head + FAST Helmet + NVG Shroud + Glowing Visor
            Matrix.setIdentityM(mSub, 0)
            Matrix.translateM(mSub, 0, mWaist, 0, 0f, 0.64f, 0f)
            drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.polymerTex, gearCol, 0, 0f, 0f, 0f, 0f, 0f, 0f, 0.24f, 0.25f, 0.25f)
            setPbrUniforms(PbrParams(0.68f, 0.36f, 0.45f, 0.8f))
            drawLitShape(mSub, PrimitiveShape.SPHERE, textures.gunMetalTex, armorCol, 0, 0f, 0.05f, -0.01f, 0f, 0f, 0f, 0.33f, 0.297f, 0.356f)
            drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.gunMetalTex, gearCol, 0, 0f, 0.11f, 0.15f, 0f, 0f, 0f, 0.06f, 0.05f, 0.04f)
            val visorGlow = when {
                crackAmount > 0.2f -> 0xE0FCFF
                isCrystalDeath -> 0xA855F7
                else -> visorCol
            }
            setPbrUniforms(PbrParams(0.15f, 0.12f, 0.9f, 0.1f))
            drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.opticLensTex, visorGlow, visorGlow, 0f, 0.015f, 0.12f, 0f, 0f, 0f, 0.21f, 0.075f, 0.06f)

            // Arms + Multi-Part Detailed Weapon
            val meleeSwingPhase = if (bot.meleeSwingTimer > 0f) sin((bot.meleeSwingTimer / 0.34f) * PI.toFloat()) else 0f
            val lArmRotX = if (bot.holdingMelee) 0.18f - meleeSwingPhase * 0.35f else -0.05f * walkW
            val rArmRotX = if (bot.holdingMelee) -0.25f + meleeSwingPhase * 1.35f else (if (bot.flashTimer > 0f) -0.08f else 0f)
            val rArmRotY = if (bot.holdingMelee) meleeSwingPhase * 0.55f else 0f
            val rArmRotZ = if (bot.holdingMelee) meleeSwingPhase * 0.35f else 0f

            Matrix.setIdentityM(mSub, 0)
            Matrix.translateM(mSub, 0, mWaist, 0, -0.31f, 0.46f, 0f)
            Matrix.rotateM(mSub, 0, radToDeg(lArmRotX), 1f, 0f, 0f)
            setPbrUniforms(PbrParams(0.68f, 0.36f, 0.45f, 0.8f))
            drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.gunMetalTex, armorCol, 0, 0f, 0f, 0f, 0f, 0f, 0f, 0.14f, 0.14f, 0.18f)
            setPbrUniforms(PbrParams(0.04f, 0.85f, 0.08f, 1.1f))
            drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.sleeveTex, clothCol, 0, 0.05f, -0.16f, 0.18f, -0.95f, 0f, 0f, 0.13f, 0.44f, 0.13f)

            Matrix.setIdentityM(mSub, 0)
            Matrix.translateM(mSub, 0, mWaist, 0, 0.31f, 0.46f, 0f)
            applyEulerXYZ(mSub, rArmRotX, rArmRotY, rArmRotZ)
            setPbrUniforms(PbrParams(0.68f, 0.36f, 0.45f, 0.8f))
            drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.gunMetalTex, armorCol, 0, 0f, 0f, 0f, 0f, 0f, 0f, 0.14f, 0.14f, 0.18f)
            setPbrUniforms(PbrParams(0.04f, 0.85f, 0.08f, 1.1f))
            drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.sleeveTex, clothCol, 0, -0.04f, -0.16f, 0.16f, -1.05f, 0f, 0f, 0.13f, 0.44f, 0.13f)

            if (bot.holdingMelee) {
                Matrix.setIdentityM(mSub2, 0)
                Matrix.translateM(mSub2, 0, mSub, 0, -0.06f, -0.18f, 0.34f)
                Matrix.rotateM(mSub2, 0, 180f, 0f, 1f, 0f)
                Matrix.rotateM(mSub2, 0, radToDeg(0.65f), 1f, 0f, 0f)
                Matrix.scaleM(mSub2, 0, 1.35f, 1.35f, 1.35f)
                drawModelParts(mSub2, WeaponBlueprintFactory.meleeParts.getValue(MeleeId.KNIFE), SkinId.MATTE_BLACK, null, 0f, 0f, 0f, 0f, true)
            } else {
                Matrix.setIdentityM(mSub2, 0)
                Matrix.translateM(mSub2, 0, mSub, 0, -0.08f, -0.16f, 0.36f)
                Matrix.rotateM(mSub2, 0, 180f, 0f, 1f, 0f)
                Matrix.scaleM(mSub2, 0, 0.92f, 0.92f, 0.92f)
                val botSkin = if (bot.team == Team.RED) SkinId.RED_TIGER else SkinId.MATTE_BLACK
                drawModelParts(mSub2, WeaponBlueprintFactory.weaponParts.getValue(WeaponId.M4A1), botSkin, GameEngine.WEAPON_MOUNTS.getValue(WeaponId.M4A1), 0f, 0f, 0f, 0f, true)
            }

            if (isCrystalDeath && crystalAmount > 0.05f) {
                val grow = min(1f, bot.deathElapsed / 0.30f)
                val expand = 1f + crackAmount * 0.16f
                setPbrUniforms(PbrParams(0.25f, 0.08f, 0.95f, 0.2f))
                val spikeEmissive = if (crackAmount > 0f) 0x67E8F9 else 0x4C1D95
                // Encasing crystal clusters erupting from shoulders, chest, back, and helmet
                drawLitShape(mWaist, PrimitiveShape.OCTAHEDRON, textures.whiteTex, 0x67E8F9, spikeEmissive, -0.25f * expand, 0.48f, -0.02f, 0.28f, 0.4f, 0.72f, 0.16f * grow, 0.38f * grow, 0.16f * grow)
                drawLitShape(mWaist, PrimitiveShape.OCTAHEDRON, textures.whiteTex, 0xC084FC, spikeEmissive, 0.25f * expand, 0.46f, 0.04f, -0.22f, -0.5f, -0.68f, 0.15f * grow, 0.36f * grow, 0.15f * grow)
                drawLitShape(mWaist, PrimitiveShape.OCTAHEDRON, textures.whiteTex, 0x38BDF8, spikeEmissive, 0.06f, 0.32f, 0.16f * expand, 1.05f, 0.2f, -0.25f, 0.14f * grow, 0.32f * grow, 0.14f * grow)
                drawLitShape(mWaist, PrimitiveShape.OCTAHEDRON, textures.whiteTex, 0xA855F7, spikeEmissive, -0.10f, 0.40f, -0.18f * expand, -0.88f, -0.3f, 0.35f, 0.16f * grow, 0.40f * grow, 0.16f * grow)
                drawLitShape(mWaist, PrimitiveShape.OCTAHEDRON, textures.whiteTex, 0x67E8F9, spikeEmissive, 0.04f, 0.80f, -0.04f, -0.20f, 0.6f, 0.18f, 0.13f * grow, 0.30f * grow, 0.13f * grow)
                drawLitShape(mBody, PrimitiveShape.OCTAHEDRON, textures.whiteTex, 0xC084FC, spikeEmissive, -0.16f * expand, 0.52f, 0.08f, 0.55f, 0.3f, 0.45f, 0.13f * grow, 0.30f * grow, 0.13f * grow)
                drawLitShape(mBody, PrimitiveShape.OCTAHEDRON, textures.whiteTex, 0x38BDF8, spikeEmissive, 0.16f * expand, 0.42f, -0.06f, -0.45f, -0.4f, -0.40f, 0.12f * grow, 0.28f * grow, 0.12f * grow)
            }

            GLES30.glUniform4f(uLitCrystalFxLoc, 0f, 0f, 0f, 0f)
        }
    }

    private fun drawBotsShadow() {
        for (i in 0 until snapBotCount) {
            val bot = snapBots[i]
            val isCrystalDeath = !bot.alive && bot.deathStyle == BotDeathStyle.DIAMOND
            if (isCrystalDeath && bot.deathElapsed >= 0.95f) continue
            Matrix.setIdentityM(mRoot, 0)
            Matrix.translateM(mRoot, 0, bot.posX, bot.posY, bot.posZ)
            Matrix.rotateM(mRoot, 0, radToDeg(bot.yaw), 0f, 1f, 0f)

            var bodyY = 0f
            var bodyRotX = 0f
            var bodyRotZ = 0f
            val bodyScale = 1f
            if (!bot.alive && !isCrystalDeath) {
                val t = min(1f, bot.deathElapsed / 0.44f)
                val ease = 1f - (1f - t).pow(2.5f)
                bodyRotX = bot.deathDir * 1.48f * ease
                bodyRotZ = bot.deathSideRoll * ease
                bodyY = 0.14f * ease
            } else if (bot.slideTimer > 0f) {
                bodyRotX = -0.78f
                bodyY = -0.34f
            } else if (bot.crouchAmount > 0.01f) {
                bodyY = -bot.crouchAmount * 0.24f
            }

            Matrix.setIdentityM(mBody, 0)
            Matrix.translateM(mBody, 0, mRoot, 0, 0f, bodyY, 0f)
            if (!bot.alive && !isCrystalDeath) {
                applyEulerXYZ(mBody, bodyRotX, 0f, bodyRotZ)
                Matrix.scaleM(mBody, 0, bodyScale, bodyScale, bodyScale)
            } else if (bot.slideTimer > 0f) {
                Matrix.rotateM(mBody, 0, radToDeg(bodyRotX), 1f, 0f, 0f)
            }

            // Shadow-caster simplified silhouette (legs, torso, helmet, arms, gun)
            drawShadowShape(mBody, PrimitiveShape.CUBE, -0.13f, 0.45f, 0f, 0f, 0f, 0f, 0.18f, 0.86f, 0.20f)
            drawShadowShape(mBody, PrimitiveShape.CUBE, 0.13f, 0.45f, 0f, 0f, 0f, 0f, 0.18f, 0.86f, 0.20f)
            drawShadowShape(mBody, PrimitiveShape.CUBE, 0f, 1.24f, 0f, 0f, 0f, 0f, 0.51f, 0.56f, 0.32f)
            drawShadowShape(mBody, PrimitiveShape.SPHERE, 0f, 1.66f, 0f, 0f, 0f, 0f, 0.33f, 0.32f, 0.35f)
            if (!bot.holdingMelee) {
                drawShadowShape(mBody, PrimitiveShape.CUBE, 0.23f, 1.28f, 0.36f, 0f, 0f, 0f, 0.08f, 0.10f, 0.78f)
            }
        }
    }

    // ==================== SUPPLY CRATES & GROUND LOOT ====================

    private fun drawSupplyCratesOpaque() {
        for (i in 0 until snapCrateCount) {
            val c = snapCrates[i]
            val fadeAlpha = if (c.state == SupplyDropState.OPENED) {
                max(0f, 1f - max(0f, c.openedTimer - 11f) / 3f)
            } else 1f
            if (fadeAlpha <= 0.05f) continue

            Matrix.setIdentityM(mRoot, 0)
            Matrix.translateM(mRoot, 0, c.posX, c.posY, c.posZ)
            applyEulerXYZ(mRoot, c.swayX, 0f, c.swayZ)

            setPbrUniforms(PbrParams(0.30f, 0.62f, 0.25f, 1.0f))
            drawLitShape(mRoot, PrimitiveShape.CHAMFER_CUBE, textures.mapTextures[MatTag.MILITARY_GREEN] ?: textures.whiteTex, 0x2F4636, 0, 0f, 0.45f, 0f, 0f, 0f, 0f, 1.18f, 0.84f, 1.18f)
            setPbrUniforms(PbrParams(0.85f, 0.28f, 0.7f, 0.5f))
            drawLitShape(mRoot, PrimitiveShape.CHAMFER_CUBE, textures.brassTex, 0xF5B82E, 0x664400, -0.34f, 0.45f, 0f, 0f, 0f, 0f, 0.12f, 0.87f, 1.21f)
            drawLitShape(mRoot, PrimitiveShape.CHAMFER_CUBE, textures.brassTex, 0xF5B82E, 0x664400, 0.34f, 0.45f, 0f, 0f, 0f, 0f, 0.12f, 0.87f, 1.21f)
            drawLitShape(mRoot, PrimitiveShape.CUBE, textures.whiteTex, 0x0EA5E9, 0x0088CC, 0f, 0.56f, 0.605f, 0f, 0f, 0f, 0.52f, 0.11f, 0.02f)

            Matrix.setIdentityM(mSub, 0)
            Matrix.translateM(mSub, 0, mRoot, 0, 0f, 0.87f, -0.59f)
            Matrix.rotateM(mSub, 0, radToDeg(-c.openAnim * 1.45f), 1f, 0f, 0f)
            setPbrUniforms(PbrParams(0.20f, 0.55f, 0.2f, 0.9f))
            drawLitShape(mSub, PrimitiveShape.CHAMFER_CUBE, textures.polymerTex, 0x1F2D27, 0, 0f, 0.07f, 0.59f, 0f, 0f, 0f, 1.24f, 0.14f, 1.24f)

            if (c.state == SupplyDropState.FALLING) {
                setPbrUniforms(PbrParams(0.02f, 0.88f, 0.05f, 0.4f))
                drawLitShape(mRoot, PrimitiveShape.SPHERE, textures.mapTextures[MatTag.CANVAS_OLIVE] ?: textures.whiteTex, 0xF8FAFC, 0, 0f, 4.15f, 0f, 0f, 0f, 0f, 3.8f, 1.9f, 3.8f)
                drawLitShape(mRoot, PrimitiveShape.CYLINDER, textures.whiteTex, 0xE2E8F0, 0, -0.7f, 2.35f, -0.7f, -0.38f, 0f, 0.32f, 0.03f, 2.9f, 0.03f)
                drawLitShape(mRoot, PrimitiveShape.CYLINDER, textures.whiteTex, 0xE2E8F0, 0, 0.7f, 2.35f, -0.7f, -0.38f, 0f, -0.32f, 0.03f, 2.9f, 0.03f)
                drawLitShape(mRoot, PrimitiveShape.CYLINDER, textures.whiteTex, 0xE2E8F0, 0, -0.7f, 2.35f, 0.7f, 0.38f, 0f, 0.32f, 0.03f, 2.9f, 0.03f)
                drawLitShape(mRoot, PrimitiveShape.CYLINDER, textures.whiteTex, 0xE2E8F0, 0, 0.7f, 2.35f, 0.7f, 0.38f, 0f, -0.32f, 0.03f, 2.9f, 0.03f)
            }
        }
    }

    private fun drawSupplyCratesShadow() {
        for (i in 0 until snapCrateCount) {
            val c = snapCrates[i]
            if (c.state == SupplyDropState.OPENED && c.openedTimer > 13.5f) continue
            Matrix.setIdentityM(mRoot, 0)
            Matrix.translateM(mRoot, 0, c.posX, c.posY, c.posZ)
            applyEulerXYZ(mRoot, c.swayX, 0f, c.swayZ)
            drawShadowShape(mRoot, PrimitiveShape.CUBE, 0f, 0.48f, 0f, 0f, 0f, 0f, 1.24f, 0.96f, 1.24f)
            if (c.state == SupplyDropState.FALLING) {
                drawShadowShape(mRoot, PrimitiveShape.SPHERE, 0f, 4.15f, 0f, 0f, 0f, 0f, 3.8f, 1.9f, 3.8f)
            }
        }
    }

    private fun drawGroundLootOpaque() {
        for (i in 0 until snapLootCount) {
            val item = snapLoot[i]
            Matrix.setIdentityM(mRoot, 0)
            Matrix.translateM(mRoot, 0, item.renderPosX, item.renderPosY + item.hoverOffsetY, item.renderPosZ)
            Matrix.rotateM(mRoot, 0, radToDeg(item.spinYaw), 0f, 1f, 0f)

            when (item.kind) {
                LootKind.MEDKIT -> {
                    Matrix.scaleM(mRoot, 0, 1.35f, 1.35f, 1.35f)
                    drawModelParts(mRoot, WeaponBlueprintFactory.medkitParts, SkinId.MATTE_BLACK, null, 0f, 0f, 0f, 0f, true)
                }
                LootKind.AMMO -> {
                    setPbrUniforms(PbrParams(0.25f, 0.52f, 0.25f, 0.9f))
                    drawLitShape(mRoot, PrimitiveShape.CHAMFER_CUBE, textures.polymerTex, 0x1E293B, 0, 0f, 0f, 0f, 0f, 0f, 0f, 0.36f, 0.22f, 0.24f)
                    drawLitShape(mRoot, PrimitiveShape.CUBE, textures.whiteTex, 0x38BDF8, 0x0EA5E9, 0f, 0.05f, 0f, 0f, 0f, 0f, 0.37f, 0.05f, 0.25f)
                    setPbrUniforms(PbrParams(0.92f, 0.25f, 0.8f, 0.4f))
                    drawLitShape(mRoot, PrimitiveShape.CHAMFER_CUBE, textures.brassTex, 0xF5B82E, 0x854D0E, 0f, 0.115f, 0f, 0f, 0f, 0f, 0.18f, 0.02f, 0.14f)
                }
                LootKind.WEAPON -> {
                    val wId = item.weaponId ?: WeaponId.M4A1
                    val sc = when (wId) {
                        WeaponId.AWP -> 0.85f
                        WeaponId.DEAGLE -> 1.35f
                        else -> 1.12f
                    }
                    Matrix.scaleM(mRoot, 0, sc, sc, sc)
                    val mount = GameEngine.WEAPON_MOUNTS.getValue(wId)
                    val skin = if (wId == WeaponId.AK47_MYTHIC) SkinId.MATTE_BLACK else SkinId.GOLD
                    drawModelParts(mRoot, WeaponBlueprintFactory.weaponParts.getValue(wId), skin, mount, 0f, 0f, 0f, 0f, true)
                }
            }
        }
    }

    private fun drawGroundLootShadow() {
        for (i in 0 until snapLootCount) {
            val item = snapLoot[i]
            Matrix.setIdentityM(mRoot, 0)
            Matrix.translateM(mRoot, 0, item.renderPosX, item.renderPosY + item.hoverOffsetY, item.renderPosZ)
            Matrix.rotateM(mRoot, 0, radToDeg(item.spinYaw), 0f, 1f, 0f)
            when (item.kind) {
                LootKind.MEDKIT -> drawShadowShape(mRoot, PrimitiveShape.CUBE, 0f, 0f, 0f, 0f, 0f, 0f, 0.28f, 0.14f, 0.22f)
                LootKind.AMMO -> drawShadowShape(mRoot, PrimitiveShape.CUBE, 0f, 0f, 0f, 0f, 0f, 0f, 0.36f, 0.22f, 0.24f)
                LootKind.WEAPON -> {
                    val wId = item.weaponId ?: WeaponId.M4A1
                    val sc = when (wId) {
                        WeaponId.AWP -> 0.85f
                        WeaponId.DEAGLE -> 1.35f
                        else -> 1.12f
                    }
                    Matrix.scaleM(mRoot, 0, sc, sc, sc)
                    drawShadowModelParts(mRoot, WeaponBlueprintFactory.weaponParts.getValue(wId))
                }
            }
        }
    }

    private fun drawVfxOpaque() {
        setPbrUniforms(PbrParams(0.95f, 0.20f, 0.8f, 0.2f))
        for (i in 0 until snapParticleCount) {
            val p = snapParticles[i]
            if (p.kind != ParticleKind.CASING) continue
            Matrix.setIdentityM(mRoot, 0)
            Matrix.translateM(mRoot, 0, p.px, p.py, p.pz)
            applyEulerXYZ(mRoot, p.rx, p.ry, p.rz)
            drawLitShape(mRoot, PrimitiveShape.CYLINDER, textures.brassTex, 0xE5C158, 0, 0f, 0f, 0f, 0f, 0f, 0f, 0.009f, 0.024f, 0.009f)
        }
    }

    // ==================== TRANSLUCENT / ADDITIVE / BILLBOARDS ====================

    private fun drawWorldTranslucentEntities() {
        for (i in 0 until snapBotCount) {
            val bot = snapBots[i]
            val isCrystalStatue = !bot.alive && bot.deathStyle == BotDeathStyle.DIAMOND && bot.deathElapsed < 0.95f
            if (!bot.alive && !isCrystalStatue) continue
            Matrix.setIdentityM(mRoot, 0)
            Matrix.translateM(mRoot, 0, bot.posX, bot.posY + 0.03f, bot.posZ)
            Matrix.rotateM(mRoot, 0, -90f, 1f, 0f, 0f)
            Matrix.scaleM(mRoot, 0, 1.15f, 1.15f, 1f)
            drawUnlitQuad(mRoot, textures.contactShadowTex, 1f, 1f, 1f, 0.42f, additive = false)
        }

        // Mythic Crystal Freeze Aura + Stage 2 Cracking Volumetric Inner Light Rays
        for (i in 0 until snapBotCount) {
            val bot = snapBots[i]
            if (bot.alive || bot.deathStyle != BotDeathStyle.DIAMOND || bot.deathElapsed >= 0.95f) continue

            val t = bot.deathElapsed
            val crackP = if (t > 0.50f) min(1f, (t - 0.50f) / 0.45f) else 0f
            val freezeRing = min(1f, t / 0.22f)

            // Ground frost & mythic energy ring under crystal statue
            Matrix.setIdentityM(mRoot, 0)
            Matrix.translateM(mRoot, 0, bot.posX, bot.posY + 0.045f, bot.posZ)
            Matrix.rotateM(mRoot, 0, -90f, 1f, 0f, 0f)
            val ringScale = 1.25f * freezeRing + crackP * 0.55f
            Matrix.scaleM(mRoot, 0, ringScale, ringScale, 1f)
            val ringAlpha = 0.55f + crackP * 0.42f
            drawUnlitQuad(mRoot, textures.contactShadowTex, 0.35f + crackP * 0.35f, 0.72f, 1.0f, ringAlpha, additive = true)

            if (crackP > 0f) {
                val coreY = bot.posY + when {
                    bot.slideTimer > 0f -> 0.68f
                    bot.crouchAmount > 0.05f -> 1.08f - bot.crouchAmount * 0.22f
                    else -> 1.08f
                }
                val headY = coreY + 0.48f
                val pulse = 0.85f + 0.22f * sin(elapsedClock * 34f + i)
                val coreScale = (0.55f + crackP * 1.15f) * pulse

                // Inner white-cyan-violet bloom erupting from inside the cracked chest & head
                buildBillboardMatrix(mRoot, bot.posX, coreY, bot.posZ, coreScale, coreScale, elapsedClock * 2.4f)
                drawUnlitQuad(mRoot, textures.muzzleFlashTex, 0.55f + crackP * 0.45f, 0.92f, 1.0f, 0.52f + crackP * 0.48f, additive = true)

                buildBillboardMatrix(mRoot, bot.posX, headY, bot.posZ, coreScale * 0.62f, coreScale * 0.62f, -elapsedClock * 3.1f)
                drawUnlitQuad(mRoot, textures.muzzleFlashTex, 0.72f, 0.48f + crackP * 0.48f, 1.0f, 0.42f + crackP * 0.52f, additive = true)

                // Volumetric 3D additive light shafts beaming outward through crystal fissures
                val rayCount = 10
                val rayLenBase = 0.42f + crackP * 1.85f
                val rayWidth = 0.048f + crackP * 0.078f
                for (r in 0 until rayCount) {
                    val azim = bot.yaw + r * 2.39996f + crackP * 0.35f
                    val elev = -0.38f + (r % 5) * 0.24f
                    val ce = cos(elev)
                    val dx = cos(azim) * ce
                    val dy = sin(elev)
                    val dz = sin(azim) * ce
                    val originY = if (r >= 7) headY else coreY + ((r % 3) - 1) * 0.16f
                    val rLen = rayLenBase * (0.72f + (r % 3) * 0.24f) * pulse
                    val sx = bot.posX + dx * 0.12f
                    val sy = originY + dy * 0.12f
                    val sz = bot.posZ + dz * 0.12f
                    val ex = bot.posX + dx * rLen
                    val ey = originY + dy * rLen
                    val ez = bot.posZ + dz * rLen
                    val isCyan = r % 2 == 0
                    val rr = if (isCyan) 0.55f + crackP * 0.45f else 0.78f + crackP * 0.22f
                    val gg = if (isCyan) 0.95f else 0.52f + crackP * 0.48f
                    val bb = 1.0f
                    drawBeamBillboard(sx, sy, sz, ex, ey, ez, rayWidth, rr, gg, bb, 0.42f + crackP * 0.55f)
                }
            }
        }

        for (i in 0 until snapCrateCount) {
            val c = snapCrates[i]
            if (c.state == SupplyDropState.OPENED) continue
            val isLanded = c.state == SupplyDropState.LANDED
            val pulse = 0.72f + sin(elapsedClock * 5.2f) * 0.25f

            Matrix.setIdentityM(mRoot, 0)
            Matrix.translateM(mRoot, 0, c.posX, c.targetGroundY + 0.04f, c.posZ)
            Matrix.rotateM(mRoot, 0, -90f, 1f, 0f, 0f)
            val ringScale = if (isLanded) 1.55f + sin(elapsedClock * 4f) * 0.15f else 1.8f
            Matrix.scaleM(mRoot, 0, ringScale, ringScale, 1f)
            drawUnlitQuad(mRoot, textures.contactShadowTex, 0.98f, 0.72f, 0.18f, 0.65f * pulse, additive = true)

            if (isLanded) {
                drawBeamBillboard(
                    c.posX, c.posY + 0.8f, c.posZ,
                    c.posX, c.posY + 24f, c.posZ,
                    0.22f * c.flareScale, 0.22f, 0.75f, 0.98f, 0.34f * pulse
                )
            }
        }

        for (i in 0 until snapTracerCount) {
            val t = snapTracers[i]
            val alpha = max(0f, 1f - t.age / t.maxAge)
            val width = when (t.style) {
                TracerStyle.MYTHIC -> 0.075f
                TracerStyle.ENEMY -> 0.048f
                TracerStyle.PLAYER -> 0.055f
            }
            val (r, g, b) = when (t.style) {
                TracerStyle.MYTHIC -> Triple(0.85f, 0.35f, 1.0f)
                TracerStyle.ENEMY -> Triple(1.0f, 0.38f, 0.18f)
                TracerStyle.PLAYER -> Triple(1.0f, 0.90f, 0.55f)
            }
            drawBeamBillboard(t.sx, t.sy, t.sz, t.ex, t.ey, t.ez, width, r, g, b, alpha)
        }

        for (i in 0 until snapBlastCount) {
            val b = snapBlasts[i]
            buildBillboardMatrix(mRoot, b.px, b.py, b.pz, b.currentScale * 0.45f, b.currentScale * 0.45f, b.rotZ)
            if (b.isMythic) {
                drawUnlitQuad(mRoot, textures.muzzleFlashTex, 0.88f, 0.38f, 1.0f, b.alpha, additive = true)
            } else {
                drawUnlitQuad(mRoot, textures.muzzleFlashTex, 1.0f, 0.85f, 0.45f, b.alpha, additive = true)
            }
        }

        for (i in 0 until snapBotCount) {
            val bot = snapBots[i]
            if (!bot.alive || bot.flashTimer <= 0f || bot.holdingMelee) continue
            val bx = -0.08f
            val by = 1.29f - (if (bot.crouchTimer > 0f) 0.26f else 0f)
            val bz = 0.90f
            val wx = bot.posX + bx * cos(bot.yaw) + bz * sin(bot.yaw)
            val wy = bot.posY + by
            val wz = bot.posZ - bx * sin(bot.yaw) + bz * cos(bot.yaw)
            buildBillboardMatrix(mRoot, wx, wy, wz, 0.36f, 0.36f, elapsedClock * 17f)
            drawUnlitQuad(mRoot, textures.muzzleFlashTex, 1.0f, 0.8f, 0.35f, 0.9f, additive = true)
        }

        for (i in 0 until snapParticleCount) {
            val p = snapParticles[i]
            if (p.kind == ParticleKind.CASING) continue
            when (p.kind) {
                ParticleKind.SMOKE -> {
                    buildBillboardMatrix(mRoot, p.px, p.py, p.pz, p.currentScale * 0.42f, p.currentScale * 0.42f, p.rz)
                    drawUnlitQuad(mRoot, textures.smokePuffTex, 0.82f, 0.86f, 0.92f, p.alpha, additive = false)
                }
                ParticleKind.BLOOD -> {
                    buildBillboardMatrix(mRoot, p.px, p.py, p.pz, p.currentScale * 0.06f, p.currentScale * 0.06f, p.rz)
                    drawUnlitQuad(mRoot, textures.whiteTex, 0.85f, 0.08f, 0.1f, p.alpha, additive = false)
                }
                ParticleKind.SPARK -> {
                    buildBillboardMatrix(mRoot, p.px, p.py, p.pz, p.currentScale * 0.055f, p.currentScale * 0.055f, p.rz)
                    if (p.isMythic) {
                        drawUnlitQuad(mRoot, textures.muzzleFlashTex, 0.42f, 0.92f, 1.0f, p.alpha, additive = true)
                    } else {
                        drawUnlitQuad(mRoot, textures.muzzleFlashTex, 1.0f, 0.78f, 0.28f, p.alpha, additive = true)
                    }
                }
                ParticleKind.CASING -> Unit
            }
        }

        for (i in 0 until snapShardCount) {
            val s = snapShards[i]
            Matrix.setIdentityM(mRoot, 0)
            Matrix.translateM(mRoot, 0, s.px, s.py, s.pz)
            applyEulerXYZ(mRoot, s.rx, s.ry, s.rz)
            val sx = if (s.isSpike) s.currentScale * 0.07f else s.currentScale * 0.11f
            val sy = if (s.isSpike) s.currentScale * 0.24f else s.currentScale * 0.14f
            Matrix.scaleM(mRoot, 0, sx, sy, sx)
            Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, mRoot, 0)
            GLES30.glUseProgram(unlitProgram)
            GLES30.glUniformMatrix4fv(uUnlitMvpLoc, 1, false, mvpMatrix, 0)
            bindTexture2D(textures.whiteTex)
            when (s.colorVariant) {
                0 -> GLES30.glUniform4f(uUnlitColorLoc, 0.13f, 0.83f, 0.93f, s.alpha)
                1 -> GLES30.glUniform4f(uUnlitColorLoc, 0.66f, 0.33f, 0.97f, s.alpha)
                else -> GLES30.glUniform4f(uUnlitColorLoc, 0.96f, 0.45f, 0.71f, s.alpha)
            }
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
            drawVbo(primitives.octahedron)
        }
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        for (i in 0 until snapBotCount) {
            val bot = snapBots[i]
            if (!bot.alive || !bot.badgeVisible) continue
            val badge = botBadges.getOrPut(bot.id) { CachedBadge() }
            if (badge.revision != bot.badgeRevision || badge.texId == 0) {
                val bmp = textures.createBotBadgeBitmap(bot.name, (bot.health / bot.maxHealth) * 100f, bot.team)
                badge.texId = textures.updateDynamicTexture(badge.texId, bmp)
                badge.revision = bot.badgeRevision
            }
            val dropY = if (bot.slideTimer > 0f) 0.42f else bot.crouchAmount * 0.25f
            buildBillboardMatrix(mRoot, bot.posX, bot.posY + 2.02f - dropY, bot.posZ, 0.95f, 0.24f, 0f)
            drawUnlitQuad(mRoot, badge.texId, 1f, 1f, 1f, 1f, additive = false)
        }

        for (i in 0 until snapCrateCount) {
            val c = snapCrates[i]
            if (c.state != SupplyDropState.LANDED) continue
            val dx = c.posX - snapCamX
            val dy = c.posY - snapCamY
            val dz = c.posZ - snapCamZ
            if (dx * dx + dy * dy + dz * dz > 36f * 36f) continue
            val texId = getOrCreateLabelTex("crate_${c.labelText}", c.labelText, 0xFFF5B82E.toInt())
            buildBillboardMatrix(mRoot, c.posX, c.posY + c.labelY, c.posZ, 1.65f, 0.31f, 0f)
            drawUnlitQuad(mRoot, texId, 1f, 1f, 1f, 0.96f, additive = false)
        }
        for (i in 0 until snapLootCount) {
            val item = snapLoot[i]
            if (item.hopTimer < 0.35f) continue
            val dx = item.renderPosX - snapCamX
            val dy = item.renderPosY - snapCamY
            val dz = item.renderPosZ - snapCamZ
            if (dx * dx + dy * dy + dz * dz > 16f * 16f) continue
            val texId = getOrCreateLabelTex("loot_${item.labelFa}_${item.borderColorArgb}", item.labelFa, item.borderColorArgb)
            buildBillboardMatrix(mRoot, item.renderPosX, item.renderPosY + item.hoverOffsetY + 0.54f, item.renderPosZ, 1.38f, 0.26f, 0f)
            drawUnlitQuad(mRoot, texId, 1f, 1f, 1f, 0.94f, additive = false)
        }
    }

    private fun getOrCreateLabelTex(key: String, text: String, borderArgb: Int): Int {
        val existing = labelTextures[key]
        if (existing != null) return existing
        val tex = textures.uploadBitmap(textures.createLabelPillBitmap(text, borderArgb), repeat = false)
        labelTextures[key] = tex
        return tex
    }

    // ==================== WEAPON PARTS RENDERER ====================

    private fun drawModelParts(
        parentMatrix: FloatArray,
        parts: List<ModelPart>,
        skinId: SkinId,
        mount: com.example.engine.WeaponMountSpec?,
        magX: Float,
        magY: Float,
        magZ: Float,
        chargingZ: Float,
        magVisible: Boolean,
        magRotX: Float = 0f,
        magRotY: Float = 0f,
        magRotZ: Float = 0f
    ) {
        val skinTex = textures.getSkinTex(skinId)
        for (p in parts) {
            if (p.group == PartAttachGroup.MAG && !magVisible) continue

            if (p.group == PartAttachGroup.MAG && mount != null && (magRotX != 0f || magRotY != 0f || magRotZ != 0f)) {
                Matrix.setIdentityM(mPartLocal, 0)
                Matrix.translateM(mPartLocal, 0, magX, magY, magZ)
                applyEulerXYZ(mPartLocal, magRotX, magRotY, magRotZ)
                Matrix.translateM(mPartLocal, 0, p.px, p.py, p.pz)
                applyEulerXYZ(mPartLocal, p.rx, p.ry, p.rz)
                Matrix.scaleM(mPartLocal, 0, p.sx, p.sy, p.sz)
                Matrix.multiplyMM(mPart, 0, parentMatrix, 0, mPartLocal, 0)
            } else {
                var offX = p.px
                var offY = p.py
                var offZ = p.pz
                if (p.group == PartAttachGroup.MAG && mount != null) {
                    offX += magX
                    offY += magY
                    offZ += magZ
                } else if (p.group == PartAttachGroup.CHARGING && mount != null) {
                    offZ += chargingZ
                }

                Matrix.setIdentityM(mPartLocal, 0)
                Matrix.translateM(mPartLocal, 0, offX, offY, offZ)
                applyEulerXYZ(mPartLocal, p.rx, p.ry, p.rz)
                Matrix.scaleM(mPartLocal, 0, p.sx, p.sy, p.sz)
                Matrix.multiplyMM(mPart, 0, parentMatrix, 0, mPartLocal, 0)
            }

            val app = resolvePartAppearance(p.role, skinTex, skinId, p.additive)
            if (p.additive || p.role == PartMaterialRole.RETICLE) {
                Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, mPart, 0)
                GLES30.glUseProgram(unlitProgram)
                GLES30.glUniformMatrix4fv(uUnlitMvpLoc, 1, false, mvpMatrix, 0)
                bindTexture2D(textures.whiteTex)
                GLES30.glUniform4f(uUnlitColorLoc, redF(app.tintHex), greenF(app.tintHex), blueF(app.tintHex), app.alpha)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
                drawVbo(primitives.get(p.shape))
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                GLES30.glUseProgram(litProgram)
            } else {
                setLitModelAndNormal(mPart)
                GLES30.glUniform4f(uLitTintLoc, redF(app.tintHex), greenF(app.tintHex), blueF(app.tintHex), app.alpha)
                GLES30.glUniform3f(
                    uLitEmissiveLoc,
                    redF(app.emissiveHex) * app.emissiveBoost,
                    greenF(app.emissiveHex) * app.emissiveBoost,
                    blueF(app.emissiveHex) * app.emissiveBoost
                )
                setPbrUniforms(app.pbr)
                GLES30.glUniform1f(uLitIsWaterLoc, 0f)
                bindTexture2D(app.tex)
                drawVbo(primitives.get(p.shape))
            }
        }
    }

    private data class PartVisual(
        val tex: Int,
        val tintHex: Int,
        val emissiveHex: Int,
        val alpha: Float,
        val pbr: PbrParams,
        val emissiveBoost: Float = 1.0f
    )

    private fun resolvePartAppearance(role: PartMaterialRole, skinTex: Int, skinId: SkinId, additive: Boolean = false): PartVisual {
        val cyanPulse = 1.45f + 0.55f * sin(elapsedClock * 4.6f)
        val violetPulse = 1.40f + 0.55f * cos(elapsedClock * 4.2f)
        val auraAlpha = 0.34f + 0.16f * sin(elapsedClock * 5.0f)
        return when (role) {
            PartMaterialRole.SKIN -> {
                val emissive = if (skinId == SkinId.CYBER_NEON) 0x0A3D52 else 0x000000
                val pbr = when (skinId) {
                    SkinId.GOLD -> PbrParams(0.95f, 0.22f, 0.88f, 0.5f)
                    SkinId.CYBER_NEON -> PbrParams(0.45f, 0.28f, 0.65f, 0.8f)
                    SkinId.RED_TIGER -> PbrParams(0.32f, 0.36f, 0.45f, 0.8f)
                    SkinId.MATTE_BLACK -> PbrParams(0.42f, 0.40f, 0.40f, 0.9f)
                }
                PartVisual(skinTex, 0xFFFFFF, emissive, 1f, pbr)
            }
            PartMaterialRole.DARK_STEEL -> PartVisual(textures.gunMetalTex, 0x454D57, 0, 1f, PbrParams(0.82f, 0.34f, 0.55f, 0.85f))
            PartMaterialRole.BRUSHED_STEEL -> PartVisual(textures.gunMetalTex, 0x9EA8B5, 0, 1f, PbrParams(0.92f, 0.24f, 0.72f, 0.75f))
            PartMaterialRole.CHROME_STEEL -> PartVisual(textures.chromeSteelTex, 0xE8EEF5, 0, 1f, PbrParams(0.98f, 0.14f, 0.94f, 0.35f))
            PartMaterialRole.DAMASCUS_STEEL -> PartVisual(textures.damascusBladeTex, 0xF2F6FA, 0, 1f, PbrParams(0.96f, 0.18f, 0.88f, 0.55f))
            PartMaterialRole.PARACORD_WRAP -> PartVisual(textures.paracordWrapTex, 0xDCE3EB, 0, 1f, PbrParams(0.05f, 0.82f, 0.08f, 1.35f))
            PartMaterialRole.CARBON_FIBER -> PartVisual(textures.carbonFiberTex, 0xCFD6DF, 0, 1f, PbrParams(0.28f, 0.32f, 0.45f, 1.0f))
            PartMaterialRole.OPTIC_COATED -> PartVisual(textures.opticLensTex, 0xD8F8FF, 0x063448, 0.78f, PbrParams(0.20f, 0.08f, 0.96f, 0.05f))
            PartMaterialRole.BRASS_ROUND -> PartVisual(textures.brassTex, 0xF5D26B, 0x291E04, 1f, PbrParams(0.96f, 0.19f, 0.86f, 0.45f))
            PartMaterialRole.POLYMER -> PartVisual(textures.polymerTex, 0x4E5561, 0, 1f, PbrParams(0.08f, 0.62f, 0.15f, 1.2f))
            PartMaterialRole.WALNUT -> PartVisual(textures.woodOakTex, 0xB57B4C, 0, 1f, PbrParams(0.04f, 0.52f, 0.22f, 1.0f))
            PartMaterialRole.BRASS -> PartVisual(textures.brassTex, 0xDFB844, 0x3B2B08, 1f, PbrParams(0.92f, 0.22f, 0.80f, 0.5f))
            PartMaterialRole.TITANIUM -> PartVisual(textures.gunMetalTex, 0x525C6E, 0, 1f, PbrParams(0.90f, 0.24f, 0.72f, 0.7f))
            PartMaterialRole.OBSIDIAN -> PartVisual(textures.carbonFiberTex, 0x222532, 0, 1f, PbrParams(0.45f, 0.28f, 0.55f, 0.9f))
            PartMaterialRole.VIOLET_PLASMA -> PartVisual(textures.whiteTex, 0xB35CFF, 0x9333EA, if (additive) auraAlpha else 1f, PbrParams(0.2f, 0.2f, 0.5f, 0.1f), emissiveBoost = violetPulse)
            PartMaterialRole.CYAN_ENERGY -> PartVisual(textures.whiteTex, 0x38E8FF, 0x00F0FF, if (additive) auraAlpha else 1f, PbrParams(0.2f, 0.2f, 0.5f, 0.1f), emissiveBoost = cyanPulse)
            PartMaterialRole.MAGMA_TIP -> PartVisual(textures.whiteTex, 0xFF7B3B, 0xFF4500, if (additive) auraAlpha * 1.1f else 1f, PbrParams(0.2f, 0.2f, 0.4f, 0.1f), emissiveBoost = cyanPulse)
            PartMaterialRole.CRYSTAL_MAG -> PartVisual(textures.whiteTex, 0xC084FC, 0x8B5CF6, 0.90f, PbrParams(0.2f, 0.12f, 0.85f, 0.2f), emissiveBoost = violetPulse * 0.9f)
            PartMaterialRole.CRYSTAL_CORE -> PartVisual(textures.whiteTex, 0x67E8F9, 0x06B6D4, 1f, PbrParams(0.2f, 0.12f, 0.85f, 0.2f), emissiveBoost = cyanPulse * 1.15f)
            PartMaterialRole.RETICLE -> PartVisual(textures.whiteTex, 0x22FF66, 0x22FF66, 1f, PbrParams(0f, 0.5f, 0f, 0f))
            PartMaterialRole.OPTIC_GLASS -> PartVisual(textures.opticLensTex, 0x254B78, 0x0C4A6E, 0.82f, PbrParams(0.20f, 0.08f, 0.96f, 0.05f))
            PartMaterialRole.SHELL_RED -> PartVisual(textures.polymerTex, 0xC82020, 0, 1f, PbrParams(0.10f, 0.46f, 0.28f, 0.8f))
            PartMaterialRole.AMBER_MAG -> PartVisual(textures.polymerTex, 0xB45309, 0x451A03, 0.84f, PbrParams(0.12f, 0.25f, 0.65f, 0.4f))
            PartMaterialRole.MEDKIT_WHITE -> PartVisual(textures.whiteTex, 0xF1F5F9, 0, 1f, PbrParams(0.05f, 0.48f, 0.25f, 0.2f))
            PartMaterialRole.MEDKIT_RED -> PartVisual(textures.whiteTex, 0xDC2626, 0x7F1D1D, 1f, PbrParams(0.05f, 0.42f, 0.30f, 0.2f))
            PartMaterialRole.MEDKIT_BIO -> PartVisual(textures.whiteTex, 0x22C55E, 0x15803D, 1f, PbrParams(0.05f, 0.35f, 0.35f, 0.2f))
        }
    }

    // ==================== SHADER & PRIMITIVE DRAW HELPERS ====================

    private fun beginLitPass(
        mapCfg: com.example.model.MapConfig,
        sdx: Float,
        sdy: Float,
        sdz: Float,
        worldAo: Float,
        shadowStrength: Float,
        quality: GraphicsQuality
    ) {
        GLES30.glUseProgram(litProgram)
        GLES30.glUniform3f(uLitFogColorLoc, redF(mapCfg.fogColor), greenF(mapCfg.fogColor), blueF(mapCfg.fogColor))
        GLES30.glUniform1f(uLitFogDensityLoc, mapCfg.fogDensity)
        GLES30.glUniform3f(uLitCamPosLoc, snapCamX, snapCamY, snapCamZ)
        GLES30.glUniform3f(uLitSunDirLoc, sdx, sdy, sdz)
        GLES30.glUniform3f(
            uLitSunColorLoc,
            redF(mapCfg.sunColor) * (mapCfg.sunIntensity * 0.56f),
            greenF(mapCfg.sunColor) * (mapCfg.sunIntensity * 0.56f),
            blueF(mapCfg.sunColor) * (mapCfg.sunIntensity * 0.56f)
        )
        GLES30.glUniform3f(uLitAmbientSkyLoc, redF(mapCfg.ambientSky) * 0.66f, greenF(mapCfg.ambientSky) * 0.66f, blueF(mapCfg.ambientSky) * 0.66f)
        GLES30.glUniform3f(uLitAmbientGroundLoc, redF(mapCfg.ambientGround) * 0.56f, greenF(mapCfg.ambientGround) * 0.56f, blueF(mapCfg.ambientGround) * 0.56f)
        val mInt = snapMuzzleIntensity
        GLES30.glUniform3f(uLitMuzzlePosLoc, snapMuzzleX, snapMuzzleY, snapMuzzleZ)
        if (snapMuzzleMythic) {
            GLES30.glUniform3f(uLitMuzzleColorLoc, 0.72f * mInt * 2.4f, 0.34f * mInt * 2.4f, 1.0f * mInt * 2.4f)
        } else {
            GLES30.glUniform3f(uLitMuzzleColorLoc, 1.0f * mInt * 2.2f, 0.68f * mInt * 2.2f, 0.28f * mInt * 2.2f)
        }
        GLES30.glUniform1f(uLitWorldAoLoc, worldAo)
        GLES30.glUniform1f(uLitTimeLoc, elapsedClock)
        GLES30.glUniform4f(uLitCrystalFxLoc, 0f, 0f, 0f, 0f)
        GLES30.glUniformMatrix4fv(uLitLightVpLoc, 1, false, lightViewProjMatrix, 0)
        GLES30.glUniform1f(uLitShadowStrengthLoc, shadowStrength)
        GLES30.glUniform1f(uLitShadowTexelLoc, 1f / max(1, shadowMapSize).toFloat())
        val taps = when (quality) {
            GraphicsQuality.LOW -> 1
            GraphicsQuality.MEDIUM -> 4
            GraphicsQuality.HIGH -> 4
            GraphicsQuality.ULTRA -> 9
        }
        GLES30.glUniform1i(uLitShadowSamplesLoc, taps)
        GLES30.glUniform1i(uLitShadowsEnabledLoc, if (shadowsReady && shadowStrength > 0.01f) 1 else 0)

        if (shadowsReady) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowDepthTex)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        }
    }

    private fun setPbrUniforms(pbr: PbrParams) {
        GLES30.glUniform3f(uLitMatPropsLoc, pbr.metallic, pbr.roughness, pbr.envReflect)
        GLES30.glUniform1f(uLitBumpScaleLoc, pbr.bumpScale)
    }

    private fun drawLitShape(
        parentMatrix: FloatArray,
        shape: PrimitiveShape,
        texId: Int,
        tintHex: Int,
        emissiveHex: Int,
        px: Float, py: Float, pz: Float,
        rx: Float, ry: Float, rz: Float,
        sx: Float, sy: Float, sz: Float
    ) {
        Matrix.setIdentityM(mPartLocal, 0)
        Matrix.translateM(mPartLocal, 0, px, py, pz)
        applyEulerXYZ(mPartLocal, rx, ry, rz)
        Matrix.scaleM(mPartLocal, 0, sx, sy, sz)
        Matrix.multiplyMM(mPart, 0, parentMatrix, 0, mPartLocal, 0)

        setLitModelAndNormal(mPart)
        GLES30.glUniform4f(uLitTintLoc, redF(tintHex), greenF(tintHex), blueF(tintHex), 1f)
        GLES30.glUniform3f(uLitEmissiveLoc, redF(emissiveHex), greenF(emissiveHex), blueF(emissiveHex))
        GLES30.glUniform1f(uLitIsWaterLoc, 0f)
        bindTexture2D(texId)
        drawVbo(primitives.get(shape))
    }

    private fun setLitModelAndNormal(modelMatrix: FloatArray) {
        Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(uLitMvpLoc, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(uLitModelLoc, 1, false, modelMatrix, 0)

        if (Matrix.invertM(invTempMatrix, 0, modelMatrix, 0)) {
            normalMat3[0] = invTempMatrix[0]; normalMat3[1] = invTempMatrix[4]; normalMat3[2] = invTempMatrix[8]
            normalMat3[3] = invTempMatrix[1]; normalMat3[4] = invTempMatrix[5]; normalMat3[5] = invTempMatrix[9]
            normalMat3[6] = invTempMatrix[2]; normalMat3[7] = invTempMatrix[6]; normalMat3[8] = invTempMatrix[10]
        } else {
            normalMat3[0] = 1f; normalMat3[1] = 0f; normalMat3[2] = 0f
            normalMat3[3] = 0f; normalMat3[4] = 1f; normalMat3[5] = 0f
            normalMat3[6] = 0f; normalMat3[7] = 0f; normalMat3[8] = 1f
        }
        GLES30.glUniformMatrix3fv(uLitNormalMatLoc, 1, false, normalMat3, 0)
    }

    private fun drawUnlitQuad(
        modelMatrix: FloatArray,
        texId: Int,
        r: Float, g: Float, b: Float, a: Float,
        additive: Boolean
    ) {
        Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, modelMatrix, 0)
        GLES30.glUseProgram(unlitProgram)
        GLES30.glUniformMatrix4fv(uUnlitMvpLoc, 1, false, mvpMatrix, 0)
        GLES30.glUniform4f(uUnlitColorLoc, r, g, b, a)
        bindTexture2D(texId)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        if (additive) {
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        } else {
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        }
        drawVbo(primitives.quad)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    private fun buildBillboardMatrix(
        out: FloatArray,
        x: Float, y: Float, z: Float,
        w: Float, h: Float,
        rollRad: Float
    ) {
        Matrix.setIdentityM(out, 0)
        Matrix.translateM(out, 0, x, y, z)
        out[0] = tmpCamRight[0]; out[1] = tmpCamRight[1]; out[2] = tmpCamRight[2]
        out[4] = tmpCamUp[0]; out[5] = tmpCamUp[1]; out[6] = tmpCamUp[2]
        out[8] = -tmpCamFwd[0]; out[9] = -tmpCamFwd[1]; out[10] = -tmpCamFwd[2]
        if (rollRad != 0f) {
            Matrix.rotateM(out, 0, radToDeg(rollRad), 0f, 0f, 1f)
        }
        Matrix.scaleM(out, 0, w, h, 1f)
    }

    private fun drawBeamBillboard(
        sx: Float, sy: Float, sz: Float,
        ex: Float, ey: Float, ez: Float,
        width: Float,
        r: Float, g: Float, b: Float, a: Float
    ) {
        val mx = (sx + ex) * 0.5f
        val my = (sy + ey) * 0.5f
        val mz = (sz + ez) * 0.5f
        val dx = ex - sx
        val dy = ey - sy
        val dz = ez - sz
        val len = sqrt(dx * dx + dy * dy + dz * dz)
        if (len < 0.05f) return
        val ux = dx / len; val uy = dy / len; val uz = dz / len

        val toCamX = snapCamX - mx
        val toCamY = snapCamY - my
        val toCamZ = snapCamZ - mz
        var sideX = uy * toCamZ - uz * toCamY
        var sideY = uz * toCamX - ux * toCamZ
        var sideZ = ux * toCamY - uy * toCamX
        val sideLen = sqrt(sideX * sideX + sideY * sideY + sideZ * sideZ)
        if (sideLen < 1e-4f) {
            sideX = 1f; sideY = 0f; sideZ = 0f
        } else {
            sideX /= sideLen; sideY /= sideLen; sideZ /= sideLen
        }
        val normX = sideY * uz - sideZ * uy
        val normY = sideZ * ux - sideX * uz
        val normZ = sideX * uy - sideY * ux

        Matrix.setIdentityM(mRoot, 0)
        mRoot[0] = sideX * width; mRoot[1] = sideY * width; mRoot[2] = sideZ * width
        mRoot[4] = ux * len; mRoot[5] = uy * len; mRoot[6] = uz * len
        mRoot[8] = normX; mRoot[9] = normY; mRoot[10] = normZ
        mRoot[12] = mx; mRoot[13] = my; mRoot[14] = mz

        drawUnlitQuad(mRoot, textures.whiteTex, r, g, b, a, additive = true)
    }

    private fun drawSkyDome(
        mapCfg: com.example.model.MapConfig,
        fovDeg: Float,
        sdx: Float,
        sdy: Float,
        sdz: Float,
        quality: GraphicsQuality
    ) {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        GLES30.glUseProgram(skyProgram)
        GLES30.glUniform3f(uSkyTopLoc, redF(mapCfg.skyTop), greenF(mapCfg.skyTop), blueF(mapCfg.skyTop))
        GLES30.glUniform3f(uSkyBottomLoc, redF(mapCfg.skyBottom), greenF(mapCfg.skyBottom), blueF(mapCfg.skyBottom))
        GLES30.glUniform3f(uSkyFogColorLoc, redF(mapCfg.fogColor), greenF(mapCfg.fogColor), blueF(mapCfg.fogColor))
        GLES30.glUniform3f(uSkySunDirLoc, sdx, sdy, sdz)
        GLES30.glUniform3f(uSkyCamFwdLoc, tmpCamFwd[0], tmpCamFwd[1], tmpCamFwd[2])
        GLES30.glUniform3f(uSkyCamRightLoc, tmpCamRight[0], tmpCamRight[1], tmpCamRight[2])
        GLES30.glUniform3f(uSkyCamUpLoc, tmpCamUp[0], tmpCamUp[1], tmpCamUp[2])
        GLES30.glUniform1f(uSkyTanHalfFovLoc, tan(Math.toRadians((fovDeg * 0.5f).toDouble())).toFloat())
        GLES30.glUniform1f(uSkyAspectLoc, aspect)
        GLES30.glUniform1f(uSkyTimeLoc, elapsedClock)
        val octaves = when (quality) {
            GraphicsQuality.LOW -> 1
            GraphicsQuality.MEDIUM -> 2
            GraphicsQuality.HIGH -> 3
            GraphicsQuality.ULTRA -> 4
        }
        GLES30.glUniform1i(uSkyCloudOctavesLoc, octaves)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, skyQuadVbo)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
        GLES30.glDisableVertexAttribArray(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)

        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }

    private fun drawVbo(vbo: MeshVbo) {
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo.vboId)
        val stride = 8 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, vbo.vertexCount)
        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
        GLES30.glDisableVertexAttribArray(2)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    private fun bindTexture2D(texId: Int) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
    }

    // ==================== BATCHED MAP VBO BUILDER ====================

    private fun rebuildMapBatches(map: MapBuildResult?) {
        for (b in mapBatches) b.vbo.release()
        mapBatches.clear()

        if (map == null) return
        val groupedBoxes = HashMap<MatTag, MutableList<VisualBox>>()
        val groupedCyls = HashMap<MatTag, MutableList<VisualCylinder>>()

        for (box in map.boxes) {
            groupedBoxes.getOrPut(box.mat) { ArrayList() }.add(box)
        }
        for (cyl in map.cylinders) {
            groupedCyls.getOrPut(cyl.mat) { ArrayList() }.add(cyl)
        }

        val allTags = (groupedBoxes.keys + groupedCyls.keys).toSet()
        val unitCube = PrimitiveLibrary.buildUnitCube()
        val unitWedge = PrimitiveLibrary.buildUnitWedge()
        val unitCyl = PrimitiveLibrary.buildUnitCylinder(16)
        val m = FloatArray(16)

        for (tag in allTags) {
            val boxes = groupedBoxes[tag].orEmpty()
            val cyls = groupedCyls[tag].orEmpty()
            var boxVerts = 0
            for (b in boxes) {
                boxVerts += if (b.shape == MapShape.WEDGE) 24 else 36
            }
            val cylVertsPer = unitCyl.size / 8
            val totalFloats = (boxVerts + cyls.size * cylVertsPer) * 8
            if (totalFloats == 0) continue

            val data = FloatArray(totalFloats)
            var outIdx = 0
            val uvFreq = mapUvFrequency(tag)

            for (b in boxes) {
                val src = if (b.shape == MapShape.WEDGE) unitWedge else unitCube
                val vertCount = src.size / 8
                val invW = 1f / max(0.01f, b.w)
                val invH = 1f / max(0.01f, b.h)
                val invD = 1f / max(0.01f, b.d)
                val uFreqW = b.w * uvFreq
                val uFreqD = b.d * uvFreq
                val vFreqD = b.d * uvFreq
                val vFreqH = b.h * uvFreq

                if (b.rotX == 0f && b.rotY == 0f && b.rotZ == 0f) {
                    for (v in 0 until vertCount) {
                        val base = v * 8
                        data[outIdx++] = b.cx + src[base] * b.w
                        data[outIdx++] = b.cy + src[base + 1] * b.h
                        data[outIdx++] = b.cz + src[base + 2] * b.d

                        val nx = src[base + 3]
                        val ny = src[base + 4]
                        val nz = src[base + 5]
                        if (b.shape == MapShape.WEDGE) {
                            val lnx = nx * invW
                            val lny = ny * invH
                            val lnz = nz * invD
                            val invLen = 1f / max(1e-5f, sqrt(lnx * lnx + lny * lny + lnz * lnz))
                            data[outIdx++] = lnx * invLen
                            data[outIdx++] = lny * invLen
                            data[outIdx++] = lnz * invLen
                        } else {
                            data[outIdx++] = nx
                            data[outIdx++] = ny
                            data[outIdx++] = nz
                        }

                        val rawU = src[base + 6]
                        val rawV = src[base + 7]
                        if (uvFreq <= 0f) {
                            data[outIdx++] = rawU
                            data[outIdx++] = rawV
                        } else if (abs(ny) > 0.5f) {
                            data[outIdx++] = rawU * uFreqW
                            data[outIdx++] = rawV * vFreqD
                        } else if (abs(nx) > 0.5f) {
                            data[outIdx++] = rawU * uFreqD
                            data[outIdx++] = rawV * vFreqH
                        } else {
                            data[outIdx++] = rawU * uFreqW
                            data[outIdx++] = rawV * vFreqH
                        }
                    }
                } else {
                    Matrix.setIdentityM(m, 0)
                    applyEulerXYZ(m, b.rotX, b.rotY, b.rotZ)
                    val r00 = m[0]; val r01 = m[4]; val r02 = m[8]
                    val r10 = m[1]; val r11 = m[5]; val r12 = m[9]
                    val r20 = m[2]; val r21 = m[6]; val r22 = m[10]

                    for (v in 0 until vertCount) {
                        val base = v * 8
                        val lx = src[base] * b.w
                        val ly = src[base + 1] * b.h
                        val lz = src[base + 2] * b.d
                        data[outIdx++] = b.cx + r00 * lx + r01 * ly + r02 * lz
                        data[outIdx++] = b.cy + r10 * lx + r11 * ly + r12 * lz
                        data[outIdx++] = b.cz + r20 * lx + r21 * ly + r22 * lz

                        val nx = src[base + 3]
                        val ny = src[base + 4]
                        val nz = src[base + 5]
                        var lnx = nx * invW
                        var lny = ny * invH
                        var lnz = nz * invD
                        val invLen = 1f / max(1e-5f, sqrt(lnx * lnx + lny * lny + lnz * lnz))
                        lnx *= invLen; lny *= invLen; lnz *= invLen
                        data[outIdx++] = r00 * lnx + r01 * lny + r02 * lnz
                        data[outIdx++] = r10 * lnx + r11 * lny + r12 * lnz
                        data[outIdx++] = r20 * lnx + r21 * lny + r22 * lnz

                        val rawU = src[base + 6]
                        val rawV = src[base + 7]
                        if (uvFreq <= 0f) {
                            data[outIdx++] = rawU
                            data[outIdx++] = rawV
                        } else if (abs(ny) > 0.5f) {
                            data[outIdx++] = rawU * uFreqW
                            data[outIdx++] = rawV * vFreqD
                        } else if (abs(nx) > 0.5f) {
                            data[outIdx++] = rawU * uFreqD
                            data[outIdx++] = rawV * vFreqH
                        } else {
                            data[outIdx++] = rawU * uFreqW
                            data[outIdx++] = rawV * vFreqH
                        }
                    }
                }
            }

            for (c in cyls) {
                val diam = c.radius * 2f
                if (c.rotX == 0f && c.rotY == 0f && c.rotZ == 0f) {
                    for (v in 0 until cylVertsPer) {
                        val base = v * 8
                        data[outIdx++] = c.cx + unitCyl[base] * diam
                        data[outIdx++] = c.cy + unitCyl[base + 1] * c.height
                        data[outIdx++] = c.cz + unitCyl[base + 2] * diam
                        data[outIdx++] = unitCyl[base + 3]
                        data[outIdx++] = unitCyl[base + 4]
                        data[outIdx++] = unitCyl[base + 5]
                        data[outIdx++] = unitCyl[base + 6]
                        data[outIdx++] = unitCyl[base + 7]
                    }
                } else {
                    Matrix.setIdentityM(m, 0)
                    applyEulerXYZ(m, c.rotX, c.rotY, c.rotZ)
                    val r00 = m[0]; val r01 = m[4]; val r02 = m[8]
                    val r10 = m[1]; val r11 = m[5]; val r12 = m[9]
                    val r20 = m[2]; val r21 = m[6]; val r22 = m[10]
                    for (v in 0 until cylVertsPer) {
                        val base = v * 8
                        val lx = unitCyl[base] * diam
                        val ly = unitCyl[base + 1] * c.height
                        val lz = unitCyl[base + 2] * diam
                        data[outIdx++] = c.cx + r00 * lx + r01 * ly + r02 * lz
                        data[outIdx++] = c.cy + r10 * lx + r11 * ly + r12 * lz
                        data[outIdx++] = c.cz + r20 * lx + r21 * ly + r22 * lz

                        val nx = unitCyl[base + 3]
                        val ny = unitCyl[base + 4]
                        val nz = unitCyl[base + 5]
                        data[outIdx++] = r00 * nx + r01 * ny + r02 * nz
                        data[outIdx++] = r10 * nx + r11 * ny + r12 * nz
                        data[outIdx++] = r20 * nx + r21 * ny + r22 * nz

                        data[outIdx++] = unitCyl[base + 6]
                        data[outIdx++] = unitCyl[base + 7]
                    }
                }
            }

            val isTrans = tag == MatTag.WINDOW || tag == MatTag.WATER
            mapBatches.add(MapBatch(tag, MeshVbo(data), isTrans))
        }
    }

    private fun mapUvFrequency(tag: MatTag): Float = when (tag) {
        MatTag.WINDOW,
        MatTag.TARGET_RED,
        MatTag.NUKETOWN_SIGN,
        MatTag.BARREL_RED,
        MatTag.BARREL_BLUE,
        MatTag.GLASS_DARK,
        MatTag.HEADLIGHT,
        MatTag.TAILLIGHT,
        MatTag.WHEEL_RIM,
        MatTag.WOOD_CRATE,
        MatTag.DOOR_WOOD,
        MatTag.AC_UNIT -> 0f
        MatTag.ASPHALT, MatTag.GRASS, MatTag.DOCK_CONCRETE, MatTag.TILE, MatTag.STONE_PAVING -> 0.42f
        MatTag.BRICK, MatTag.CONTAINER_RED, MatTag.CONTAINER_BLUE,
        MatTag.CONTAINER_YELLOW, MatTag.CONTAINER_GREEN, MatTag.SANDBAG -> 0.48f
        else -> 0.36f
    }

    private fun mapMatTint(tag: MatTag): FloatArray = when (tag) {
        MatTag.BLUE_STUCCO -> floatArrayOf(0.88f, 0.94f, 1.0f)
        MatTag.YELLOW_STUCCO -> floatArrayOf(1.0f, 0.95f, 0.85f)
        else -> floatArrayOf(1f, 1f, 1f)
    }

    private fun mapMatEmissive(tag: MatTag): FloatArray = when (tag) {
        MatTag.HEADLIGHT -> floatArrayOf(0.85f, 0.82f, 0.72f)
        MatTag.TAILLIGHT -> floatArrayOf(0.75f, 0.10f, 0.08f)
        else -> floatArrayOf(0f, 0f, 0f)
    }

    private fun mapMatPbr(tag: MatTag): PbrParams = when (tag) {
        MatTag.CHROME -> PbrParams(0.98f, 0.14f, 0.94f, 0.35f)
        MatTag.WHEEL_RIM -> PbrParams(0.92f, 0.22f, 0.80f, 0.7f)
        MatTag.STEEL, MatTag.TREADPLATE, MatTag.METAL_SHUTTER, MatTag.CAR_GRILLE -> PbrParams(0.82f, 0.36f, 0.56f, 1.0f)
        MatTag.CAR_TEAL, MatTag.CAR_RED, MatTag.BUS_YELLOW -> PbrParams(0.28f, 0.16f, 0.72f, 0.45f)
        MatTag.GLASS_DARK, MatTag.WINDOW -> PbrParams(0.18f, 0.08f, 0.92f, 0.15f)
        MatTag.WATER -> PbrParams(0.10f, 0.06f, 0.96f, 0.8f)
        MatTag.HEADLIGHT, MatTag.TAILLIGHT -> PbrParams(0.15f, 0.12f, 0.75f, 0.2f)
        MatTag.CONTAINER_RED, MatTag.CONTAINER_BLUE, MatTag.CONTAINER_YELLOW, MatTag.CONTAINER_GREEN,
        MatTag.BARREL_RED, MatTag.BARREL_BLUE, MatTag.BARREL_HAZARD, MatTag.ROOF, MatTag.AC_UNIT -> PbrParams(0.55f, 0.45f, 0.38f, 1.0f)
        MatTag.MILITARY_GREEN -> PbrParams(0.32f, 0.54f, 0.25f, 0.95f)
        MatTag.TIRE_BLACK -> PbrParams(0.04f, 0.76f, 0.12f, 1.25f)
        MatTag.ASPHALT, MatTag.DOCK_CONCRETE, MatTag.CONCRETE_WALL, MatTag.STONE_PAVING -> PbrParams(0.02f, 0.82f, 0.12f, 1.25f)
        MatTag.TILE -> PbrParams(0.04f, 0.48f, 0.24f, 0.95f)
        MatTag.GRASS, MatTag.SANDBAG, MatTag.CANVAS_OLIVE -> PbrParams(0.02f, 0.92f, 0.04f, 1.30f)
        else -> PbrParams(0.04f, 0.74f, 0.12f, 1.05f)
    }

    // ==================== SHADER COMPILATION ====================

    private fun initSkyQuad() {
        val verts = floatArrayOf(
            -1f, -1f, 1f, -1f, 1f, 1f,
            -1f, -1f, 1f, 1f, -1f, 1f
        )
        val ids = IntArray(1)
        GLES30.glGenBuffers(1, ids, 0)
        skyQuadVbo = ids[0]
        val buf: FloatBuffer = ByteBuffer.allocateDirect(verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        buf.put(verts).position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, skyQuadVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, verts.size * 4, buf, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    private fun initShaders() {
        val skyVs = """#version 300 es
            layout(location = 0) in vec2 aPos;
            out vec2 vNdc;
            void main() {
                vNdc = aPos;
                gl_Position = vec4(aPos, 0.9999, 1.0);
            }
        """.trimIndent()

        val skyFs = """#version 300 es
            precision highp float;
            in vec2 vNdc;
            uniform vec3 uSkyTop;
            uniform vec3 uSkyBottom;
            uniform vec3 uFogColor;
            uniform vec3 uSunDir;
            uniform vec3 uCamFwd;
            uniform vec3 uCamRight;
            uniform vec3 uCamUp;
            uniform float uTanHalfFov;
            uniform float uAspect;
            uniform float uTime;
            uniform int uCloudOctaves;
            out vec4 fragColor;

            float hash(vec2 p) {
                return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
            }

            float noise2d(vec2 p) {
                vec2 i = floor(p);
                vec2 f = fract(p);
                f = f * f * (3.0 - 2.0 * f);
                float a = hash(i);
                float b = hash(i + vec2(1.0, 0.0));
                float c = hash(i + vec2(0.0, 1.0));
                float d = hash(i + vec2(1.0, 1.0));
                return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
            }

            float fbm(vec2 p, int octs) {
                float v = 0.0;
                float amp = 0.5;
                for (int i = 0; i < 4; i++) {
                    if (i >= octs) break;
                    v += amp * noise2d(p);
                    p = p * 2.04 + vec2(1.7, 9.2);
                    amp *= 0.5;
                }
                return v;
            }

            void main() {
                vec3 rayDir = normalize(uCamFwd + vNdc.x * uAspect * uTanHalfFov * uCamRight + vNdc.y * uTanHalfFov * uCamUp);
                float h = clamp(rayDir.y, -0.25, 1.0);
                vec3 sky = mix(uSkyBottom, uSkyTop, pow(clamp(h * 1.15, 0.0, 1.0), 0.72));

                float horizon = exp(-abs(rayDir.y) * 7.2);
                sky = mix(sky, uFogColor, horizon * 0.62);

                vec3 sunD = normalize(uSunDir);
                float sunDot = max(dot(rayDir, sunD), 0.0);
                sky += vec3(1.0, 0.86, 0.62) * pow(sunDot, 10.0) * 0.34;
                sky += vec3(1.0, 0.96, 0.86) * smoothstep(0.9955, 0.9994, sunDot) * 1.35;

                if (uCloudOctaves > 0 && rayDir.y > 0.02) {
                    vec2 cloudUv = rayDir.xz / (rayDir.y + 0.14) * 1.32 + vec2(uTime * 0.015, uTime * 0.007);
                    float c = fbm(cloudUv, uCloudOctaves);
                    float cLit = fbm(cloudUv + sunD.xz * 0.08, max(1, uCloudOctaves - 1));
                    float density = smoothstep(0.46, 0.78, c) * smoothstep(0.02, 0.22, rayDir.y);
                    float selfShade = clamp(0.65 + (c - cLit) * 2.2, 0.35, 1.05);
                    vec3 cloudBase = mix(vec3(0.76, 0.83, 0.92), vec3(1.0, 0.96, 0.88), pow(sunDot, 2.6) * 0.75 + selfShade * 0.25);
                    sky = mix(sky, cloudBase, density * 0.68);
                }

                fragColor = vec4(sky, 1.0);
            }
        """.trimIndent()

        val shadowVs = """#version 300 es
            layout(location = 0) in vec3 aPos;
            uniform mat4 uLightMVP;
            void main() {
                gl_Position = uLightMVP * vec4(aPos, 1.0);
            }
        """.trimIndent()

        val shadowFs = """#version 300 es
            precision mediump float;
            void main() { }
        """.trimIndent()

        val litVs = """#version 300 es
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec3 aNormal;
            layout(location = 2) in vec2 aUv;
            uniform mat4 uMVP;
            uniform mat4 uModel;
            uniform mat3 uNormalMat;
            uniform mat4 uLightVP;
            out vec3 vWorldPos;
            out vec3 vWorldNormal;
            out vec2 vUv;
            out vec4 vLightSpacePos;
            void main() {
                vec4 wp = uModel * vec4(aPos, 1.0);
                vWorldPos = wp.xyz;
                vWorldNormal = normalize(uNormalMat * aNormal);
                vUv = aUv;
                vLightSpacePos = uLightVP * wp;
                gl_Position = uMVP * vec4(aPos, 1.0);
            }
        """.trimIndent()

        val litFs = """#version 300 es
            precision highp float;
            in vec3 vWorldPos;
            in vec3 vWorldNormal;
            in vec2 vUv;
            in vec4 vLightSpacePos;
            uniform sampler2D uTex;
            uniform highp sampler2DShadow uShadowMap;
            uniform vec4 uTint;
            uniform vec3 uEmissive;
            uniform vec3 uFogColor;
            uniform float uFogDensity;
            uniform vec3 uCamPos;
            uniform vec3 uSunDir;
            uniform vec3 uSunColor;
            uniform vec3 uAmbientSky;
            uniform vec3 uAmbientGround;
            uniform vec3 uMuzzlePos;
            uniform vec3 uMuzzleColor;
            uniform float uWorldAo;
            uniform vec3 uMatProps; // x=metallic, y=roughness, z=envReflect
            uniform float uBumpScale;
            uniform float uShadowStrength;
            uniform float uShadowTexelSize;
            uniform int uShadowSamples;
            uniform int uShadowsEnabled;
            uniform float uTime;
            uniform float uIsWater;
            uniform vec4 uCrystalFx; // x=crystalAmount, y=crackAmount, z=innerLight, w=botBaseY
            out vec4 fragColor;

            vec3 crystalHash3(vec3 p) {
                p = vec3(
                    dot(p, vec3(127.1, 311.7, 74.7)),
                    dot(p, vec3(269.5, 183.3, 246.1)),
                    dot(p, vec3(113.5, 271.9, 124.6))
                );
                return fract(sin(p) * 43758.5453);
            }

            // Returns vec3(f1, edgeDist = f2 - f1, cellId)
            vec3 crystalVoronoi3D(vec3 x) {
                vec3 n = floor(x);
                vec3 f = fract(x);
                float f1 = 8.0;
                float f2 = 8.0;
                float cellId = 0.0;
                for (int k = 0; k <= 1; k++) {
                    for (int j = 0; j <= 1; j++) {
                        for (int i = 0; i <= 1; i++) {
                            vec3 g = vec3(float(i), float(j), float(k)) - 0.5;
                            vec3 o = crystalHash3(n + g);
                            vec3 r = g + o - f;
                            float d = dot(r, r);
                            if (d < f1) {
                                f2 = f1;
                                f1 = d;
                                cellId = o.x;
                            } else if (d < f2) {
                                f2 = d;
                            }
                        }
                    }
                }
                return vec3(sqrt(f1), sqrt(f2) - sqrt(f1), cellId);
            }

            vec3 sampleEnvironment(vec3 reflDir, vec3 sunDir, vec3 skyCol, vec3 groundCol, vec3 sunCol) {
                float upFactor = clamp(reflDir.y * 0.5 + 0.5, 0.0, 1.0);
                vec3 env = mix(groundCol * 0.95, skyCol * 1.15, smoothstep(0.15, 0.88, upFactor));
                float horizonGlow = exp(-abs(reflDir.y) * 6.0);
                env = mix(env, uFogColor * 1.05, horizonGlow * 0.45);
                float sunSpec = pow(max(dot(reflDir, sunDir), 0.0), 48.0);
                env += sunCol * sunSpec * 0.9;
                return env;
            }

            float computeDirectionalShadow(vec3 geomN, vec3 sunDir) {
                if (uShadowsEnabled == 0) return 1.0;
                vec3 proj = vLightSpacePos.xyz / max(vLightSpacePos.w, 0.0001);
                proj = proj * 0.5 + 0.5;
                if (proj.z >= 1.0 || proj.z <= 0.0) return 1.0;
                vec2 edgeDist = abs(proj.xy - 0.5) * 2.0;
                float frustumEdge = max(edgeDist.x, edgeDist.y);
                if (frustumEdge >= 1.0) return 1.0;

                float ndl = max(dot(geomN, sunDir), 0.0);
                float bias = max(0.0006, 0.0022 * (1.0 - ndl));
                float cmpDepth = proj.z - bias;

                float vis = 0.0;
                if (uShadowSamples <= 1) {
                    vis = texture(uShadowMap, vec3(proj.xy, cmpDepth));
                } else if (uShadowSamples <= 4) {
                    float r = uShadowTexelSize * 1.35;
                    vis += texture(uShadowMap, vec3(proj.xy + vec2(-r, -r), cmpDepth));
                    vis += texture(uShadowMap, vec3(proj.xy + vec2( r, -r), cmpDepth));
                    vis += texture(uShadowMap, vec3(proj.xy + vec2(-r,  r), cmpDepth));
                    vis += texture(uShadowMap, vec3(proj.xy + vec2( r,  r), cmpDepth));
                    vis *= 0.25;
                } else {
                    float angle = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) * 6.2831853;
                    float ca = cos(angle);
                    float sa = sin(angle);
                    mat2 rot = mat2(ca, -sa, sa, ca);
                    float spread = uShadowTexelSize * 1.85;
                    vec2 poisson[9] = vec2[9](
                        vec2(0.0, 0.0),
                        vec2(0.9558, -0.1816),
                        vec2(0.5015, -0.7850),
                        vec2(-0.3418, -0.8920),
                        vec2(-0.9210, -0.2562),
                        vec2(-0.6844, 0.6540),
                        vec2(0.1120, 0.9420),
                        vec2(0.7520, 0.5910),
                        vec2(-0.1800, 0.3400)
                    );
                    for (int i = 0; i < 9; i++) {
                        vec2 offset = (rot * poisson[i]) * spread;
                        vis += texture(uShadowMap, vec3(proj.xy + offset, cmpDepth));
                    }
                    vis /= 9.0;
                }

                float edgeFade = smoothstep(0.84, 0.99, frustumEdge);
                float rawShadow = mix(vis, 1.0, edgeFade);
                return mix(1.0, rawShadow, uShadowStrength);
            }

            vec3 acesToneMap(vec3 x) {
                return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
            }

            void main() {
                vec2 uv = vUv;
                if (uIsWater > 0.5) {
                    uv += vec2(sin(vWorldPos.z * 1.4 + uTime * 2.1) * 0.035, cos(vWorldPos.x * 1.6 + uTime * 1.8) * 0.035);
                }
                vec4 texel = texture(uTex, uv);
                float alpha = texel.a * uTint.a;
                if (alpha < 0.04) discard;
                vec3 albedo = texel.rgb * uTint.rgb;
                float luma = dot(texel.rgb, vec3(0.299, 0.587, 0.114));

                vec3 geomN = normalize(vWorldNormal);
                vec3 n = geomN;
                if (uIsWater > 0.5) {
                    float w1 = sin(vWorldPos.x * 3.8 + uTime * 3.2) * 0.07;
                    float w2 = cos(vWorldPos.z * 4.1 - uTime * 2.7) * 0.07;
                    n = normalize(geomN + vec3(w1, 0.0, w2));
                } else {
                    vec3 dPdx = dFdx(vWorldPos);
                    vec3 dPdy = dFdy(vWorldPos);
                    float dLdx = dFdx(luma);
                    float dLdy = dFdy(luma);
                    vec3 surfGrad = dPdx * dLdx + dPdy * dLdy;
                    float gradLen = length(surfGrad);
                    if (gradLen > 0.0001) {
                        vec3 bump = normalize(n - clamp(surfGrad * (2.6 * uBumpScale), vec3(-0.40), vec3(0.40)));
                        n = normalize(mix(n, bump, clamp(0.45 * uBumpScale, 0.0, 0.65)));
                    }
                }

                float metallic = clamp(uMatProps.x, 0.0, 1.0);
                float roughness = clamp(uMatProps.y, 0.05, 1.0);
                float envReflect = clamp(uMatProps.z, 0.0, 1.0);

                float crystalAmt = clamp(uCrystalFx.x, 0.0, 1.0);
                float crackAmt = clamp(uCrystalFx.y, 0.0, 1.0);
                float innerLightAmt = max(uCrystalFx.z, 0.0);
                vec3 crystalEmissive = vec3(0.0);

                if (crystalAmt > 0.001) {
                    vec3 cPos = vec3(vWorldPos.x, vWorldPos.y - uCrystalFx.w, vWorldPos.z) * 5.6;
                    vec3 cell = crystalVoronoi3D(cPos);
                    vec3 macroCell = crystalVoronoi3D(cPos * 0.44 + vec3(2.3, -0.8, 1.7));

                    // Faceted crystalline surface normal perturbation
                    vec3 facetN = normalize(n + (crystalHash3(floor(cPos * 1.4)) - 0.5) * (0.72 * crystalAmt));
                    n = normalize(mix(n, facetN, crystalAmt * 0.85));

                    vec3 crystalCyan = vec3(0.30, 0.88, 1.0);
                    vec3 crystalViolet = vec3(0.68, 0.34, 1.0);
                    vec3 crystalCol = mix(crystalCyan, crystalViolet, cell.z);
                    float edgeSparkle = 1.0 - smoothstep(0.0, 0.14, cell.y);
                    crystalCol += vec3(0.28, 0.36, 0.45) * edgeSparkle;

                    albedo = mix(albedo, crystalCol, crystalAmt * 0.90);
                    metallic = mix(metallic, 0.22, crystalAmt);
                    roughness = mix(roughness, 0.11, crystalAmt);
                    envReflect = mix(envReflect, 0.96, crystalAmt);

                    float cRim = pow(1.0 - max(dot(n, normalize(uCamPos - vWorldPos)), 0.0), 2.3);
                    crystalEmissive += mix(crystalViolet, crystalCyan, cRim) * (0.28 + 0.55 * cRim) * crystalAmt;

                    if (crackAmt > 0.001) {
                        float relY = vWorldPos.y - uCrystalFx.w;
                        float coreDist = abs(relY - 1.02);
                        float wave = clamp(crackAmt * 1.55 - coreDist * 0.42, 0.0, 1.0);
                        float mainCrack = 1.0 - smoothstep(0.012, 0.048 + wave * 0.125, macroCell.y);
                        float branchCrack = 1.0 - smoothstep(0.010, 0.036 + wave * 0.075, cell.y);
                        float crackMask = clamp(mainCrack + branchCrack * 0.65, 0.0, 1.0) * smoothstep(0.0, 0.20, wave);

                        float crackHalo = (1.0 - smoothstep(0.02, 0.34, macroCell.y)) * wave;
                        vec3 lightCoreCol = mix(vec3(0.45, 0.94, 1.0), vec3(1.0, 0.98, 1.0), clamp(innerLightAmt * 0.45, 0.0, 1.0));
                        vec3 haloCol = mix(vec3(0.68, 0.28, 1.0), vec3(0.22, 0.92, 1.0), cell.z);

                        albedo = mix(albedo, vec3(0.95, 0.99, 1.0), crackMask * 0.85);
                        crystalEmissive += lightCoreCol * crackMask * (1.85 * innerLightAmt + 0.65);
                        crystalEmissive += haloCol * crackHalo * (0.75 * innerLightAmt);
                    }
                }

                vec3 sunDir = normalize(uSunDir);
                vec3 viewDir = normalize(uCamPos - vWorldPos);
                vec3 halfDir = normalize(sunDir + viewDir);
                vec3 reflDir = reflect(-viewDir, n);

                float shadow = computeDirectionalShadow(geomN, sunDir);

                // Hemispheric sky/ground ambient + contact floor AO
                vec3 hemi = mix(uAmbientGround, uAmbientSky, n.y * 0.5 + 0.5);
                float groundAo = mix(1.0, 0.78 + 0.22 * smoothstep(0.0, 0.60, vWorldPos.y), uWorldAo);

                float ndl = max(dot(n, sunDir), 0.0);
                float wrapNdl = max(dot(n, sunDir) * 0.76 + 0.24, 0.0);

                // PBR Specular + Schlick Fresnel + Environment Sky Reflection
                float shininess = mix(190.0, 12.0, roughness);
                float ndh = max(dot(n, halfDir), 0.0);
                float specNorm = (shininess + 8.0) * 0.0398;
                float specPower = pow(ndh, shininess) * specNorm * mix(0.28, 1.35, 1.0 - roughness);

                vec3 f0 = mix(vec3(0.04), albedo, metallic);
                float ndv = max(dot(n, viewDir), 0.0);
                vec3 fresnel = f0 + (1.0 - f0) * pow(1.0 - ndv, 4.0);

                vec3 envCol = sampleEnvironment(reflDir, sunDir, uAmbientSky, uAmbientGround, uSunColor);
                float envMask = envReflect * (1.0 - roughness * 0.75) * mix(0.35, 1.0, shadow * 0.6 + 0.4);

                // Dynamic Muzzle-Flash Point Light
                vec3 toMuzzle = uMuzzlePos - vWorldPos;
                float mDist = length(toMuzzle);
                float mAtten = 1.0 / (1.0 + 0.20 * mDist * mDist);
                float mNdl = max(dot(n, toMuzzle / max(mDist, 0.001)), 0.0);
                vec3 muzzleLight = uMuzzleColor * (mAtten * (0.35 + 0.65 * mNdl));

                vec3 diffTint = albedo * (1.0 - metallic * 0.68);
                vec3 directLight = uSunColor * ((ndl * 0.88 + wrapNdl * 0.12) * shadow);
                vec3 indirectLight = hemi * groundAo;

                vec3 color = diffTint * (indirectLight + directLight + muzzleLight)
                           + uSunColor * specPower * fresnel * shadow
                           + envCol * fresnel * envMask
                           + uEmissive
                           + crystalEmissive;

                color = acesToneMap(color);

                float dist = length(uCamPos - vWorldPos);
                float fogFactor = 1.0 - exp(-pow(dist * uFogDensity, 2.0));
                color = mix(color, uFogColor, clamp(fogFactor, 0.0, 0.92));

                fragColor = vec4(color, alpha);
            }
        """.trimIndent()

        val unlitVs = """#version 300 es
            layout(location = 0) in vec3 aPos;
            layout(location = 2) in vec2 aUv;
            uniform mat4 uMVP;
            out vec2 vUv;
            void main() {
                vUv = aUv;
                gl_Position = uMVP * vec4(aPos, 1.0);
            }
        """.trimIndent()

        val unlitFs = """#version 300 es
            precision mediump float;
            in vec2 vUv;
            uniform sampler2D uTex;
            uniform vec4 uColor;
            out vec4 fragColor;
            void main() {
                vec4 texel = texture(uTex, vUv) * uColor;
                if (texel.a < 0.02) discard;
                fragColor = texel;
            }
        """.trimIndent()

        skyProgram = linkProgram(skyVs, skyFs)
        shadowProgram = linkProgram(shadowVs, shadowFs)
        litProgram = linkProgram(litVs, litFs)
        unlitProgram = linkProgram(unlitVs, unlitFs)

        uSkyTopLoc = GLES30.glGetUniformLocation(skyProgram, "uSkyTop")
        uSkyBottomLoc = GLES30.glGetUniformLocation(skyProgram, "uSkyBottom")
        uSkyFogColorLoc = GLES30.glGetUniformLocation(skyProgram, "uFogColor")
        uSkySunDirLoc = GLES30.glGetUniformLocation(skyProgram, "uSunDir")
        uSkyCamFwdLoc = GLES30.glGetUniformLocation(skyProgram, "uCamFwd")
        uSkyCamRightLoc = GLES30.glGetUniformLocation(skyProgram, "uCamRight")
        uSkyCamUpLoc = GLES30.glGetUniformLocation(skyProgram, "uCamUp")
        uSkyTanHalfFovLoc = GLES30.glGetUniformLocation(skyProgram, "uTanHalfFov")
        uSkyAspectLoc = GLES30.glGetUniformLocation(skyProgram, "uAspect")
        uSkyTimeLoc = GLES30.glGetUniformLocation(skyProgram, "uTime")
        uSkyCloudOctavesLoc = GLES30.glGetUniformLocation(skyProgram, "uCloudOctaves")

        uShadowLightMvpLoc = GLES30.glGetUniformLocation(shadowProgram, "uLightMVP")

        uLitMvpLoc = GLES30.glGetUniformLocation(litProgram, "uMVP")
        uLitModelLoc = GLES30.glGetUniformLocation(litProgram, "uModel")
        uLitNormalMatLoc = GLES30.glGetUniformLocation(litProgram, "uNormalMat")
        uLitLightVpLoc = GLES30.glGetUniformLocation(litProgram, "uLightVP")
        uLitTexLoc = GLES30.glGetUniformLocation(litProgram, "uTex")
        uLitShadowMapLoc = GLES30.glGetUniformLocation(litProgram, "uShadowMap")
        uLitTintLoc = GLES30.glGetUniformLocation(litProgram, "uTint")
        uLitEmissiveLoc = GLES30.glGetUniformLocation(litProgram, "uEmissive")
        uLitFogColorLoc = GLES30.glGetUniformLocation(litProgram, "uFogColor")
        uLitFogDensityLoc = GLES30.glGetUniformLocation(litProgram, "uFogDensity")
        uLitCamPosLoc = GLES30.glGetUniformLocation(litProgram, "uCamPos")
        uLitSunDirLoc = GLES30.glGetUniformLocation(litProgram, "uSunDir")
        uLitSunColorLoc = GLES30.glGetUniformLocation(litProgram, "uSunColor")
        uLitAmbientSkyLoc = GLES30.glGetUniformLocation(litProgram, "uAmbientSky")
        uLitAmbientGroundLoc = GLES30.glGetUniformLocation(litProgram, "uAmbientGround")
        uLitMuzzlePosLoc = GLES30.glGetUniformLocation(litProgram, "uMuzzlePos")
        uLitMuzzleColorLoc = GLES30.glGetUniformLocation(litProgram, "uMuzzleColor")
        uLitWorldAoLoc = GLES30.glGetUniformLocation(litProgram, "uWorldAo")
        uLitMatPropsLoc = GLES30.glGetUniformLocation(litProgram, "uMatProps")
        uLitBumpScaleLoc = GLES30.glGetUniformLocation(litProgram, "uBumpScale")
        uLitShadowStrengthLoc = GLES30.glGetUniformLocation(litProgram, "uShadowStrength")
        uLitShadowTexelLoc = GLES30.glGetUniformLocation(litProgram, "uShadowTexelSize")
        uLitShadowSamplesLoc = GLES30.glGetUniformLocation(litProgram, "uShadowSamples")
        uLitShadowsEnabledLoc = GLES30.glGetUniformLocation(litProgram, "uShadowsEnabled")
        uLitTimeLoc = GLES30.glGetUniformLocation(litProgram, "uTime")
        uLitIsWaterLoc = GLES30.glGetUniformLocation(litProgram, "uIsWater")
        uLitCrystalFxLoc = GLES30.glGetUniformLocation(litProgram, "uCrystalFx")
        GLES30.glUseProgram(litProgram)
        GLES30.glUniform1i(uLitTexLoc, 0)
        GLES30.glUniform1i(uLitShadowMapLoc, 1)

        uUnlitMvpLoc = GLES30.glGetUniformLocation(unlitProgram, "uMVP")
        uUnlitTexLoc = GLES30.glGetUniformLocation(unlitProgram, "uTex")
        uUnlitColorLoc = GLES30.glGetUniformLocation(unlitProgram, "uColor")
        GLES30.glUseProgram(unlitProgram)
        GLES30.glUniform1i(uUnlitTexLoc, 0)
    }

    private fun linkProgram(vsSrc: String, fsSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vsSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fsSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val s = GLES30.glCreateShader(type)
        GLES30.glShaderSource(s, src)
        GLES30.glCompileShader(s)
        return s
    }

    private fun applyEulerXYZ(m: FloatArray, rx: Float, ry: Float, rz: Float) {
        if (rx != 0f) Matrix.rotateM(m, 0, radToDeg(rx), 1f, 0f, 0f)
        if (ry != 0f) Matrix.rotateM(m, 0, radToDeg(ry), 0f, 1f, 0f)
        if (rz != 0f) Matrix.rotateM(m, 0, radToDeg(rz), 0f, 0f, 1f)
    }

    private val tempIdTrans = FloatArray(16)
    private fun identityTranslated(x: Float, y: Float, z: Float): FloatArray {
        Matrix.setIdentityM(tempIdTrans, 0)
        Matrix.translateM(tempIdTrans, 0, x, y, z)
        return tempIdTrans
    }

    private fun radToDeg(rad: Float): Float = (rad * (180.0 / PI)).toFloat()
    private fun redF(rgb: Int): Float = ((rgb shr 16) and 0xFF) / 255f
    private fun greenF(rgb: Int): Float = ((rgb shr 8) and 0xFF) / 255f
    private fun blueF(rgb: Int): Float = (rgb and 0xFF) / 255f

    fun release() {
        for (b in mapBatches) b.vbo.release()
        mapBatches.clear()
        if (shadowFbo != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(shadowFbo), 0)
        if (shadowDepthTex != 0) GLES30.glDeleteTextures(1, intArrayOf(shadowDepthTex), 0)
        if (skyQuadVbo != 0) GLES30.glDeleteBuffers(1, intArrayOf(skyQuadVbo), 0)
        if (skyProgram != 0) GLES30.glDeleteProgram(skyProgram)
        if (shadowProgram != 0) GLES30.glDeleteProgram(shadowProgram)
        if (litProgram != 0) GLES30.glDeleteProgram(litProgram)
        if (unlitProgram != 0) GLES30.glDeleteProgram(unlitProgram)
        primitives.release()
        textures.release()
    }
}
