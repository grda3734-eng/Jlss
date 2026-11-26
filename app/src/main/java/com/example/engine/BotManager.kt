package com.example.engine

import com.example.audio.SoundEngine
import com.example.model.BotDifficulty
import com.example.model.ColliderBox
import com.example.model.GameConstants
import com.example.model.GameMode
import com.example.model.LootKind
import com.example.model.MeleeId
import com.example.model.Team
import com.example.model.WeaponId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

enum class BotAiRole {
    CAMPER,
    DEFENDER,
    FLANKER,
    RUSHER
}

enum class BotDeathStyle {
    NORMAL,
    DIAMOND
}

data class BotAgent(
    val id: String,
    val name: String,
    val team: Team,
    val aiRole: BotAiRole,
    val position: Vec3,
    val prevPosition: Vec3,
    val velocity: Vec3 = Vec3(),
    var yaw: Float,
    var health: Float = 100f,
    val maxHealth: Float = 100f,
    var alive: Boolean = true,
    var respawnTimer: Float = 0f,
    var kills: Int = 0,
    var deaths: Int = 0,
    var weapon: WeaponId,
    var meleeId: MeleeId,
    var holdingMelee: Boolean = false,
    var meleeSwingTimer: Float = 0f,
    var ammoInMag: Int,
    var reloadTimer: Float = 0f,
    var targetWaypoint: Vec3,
    var camperSpotTimer: Float = 0f,
    var campLookYaw: Float = yaw,
    var campSecondaryYaw: Float = yaw,
    var campSweepPhase: Float = 0f,
    var campKillsHere: Int = 0,
    var strafeDir: Float = 1f,
    var strafeTimer: Float = 1.2f,
    var fireCooldown: Float = 0.5f,
    var burstRemaining: Int = 5,
    var burstPauseTimer: Float = 0f,
    var flashTimer: Float = 0f,
    var walkPhase: Float = 0f,
    var walkWeight: Float = 0f,
    var reactionTimer: Float = 0.3f,
    var takingCoverTimer: Float = 0f,
    var alertTimer: Float = 0f,
    var lastKnownEnemyPos: Vec3? = null,
    var personalAmbushPos: Vec3? = null,
    var personalAmbushHits: Int = 0,
    var personalAmbushTime: Float = -100f,
    var preAimPos: Vec3? = null,
    var counterFlankTarget: Vec3? = null,
    var counterFlankTimer: Float = 0f,
    var crouchAmount: Float = 0f,
    var crouchTimer: Float = 0f,
    var slideTimer: Float = 0f,
    var slideCooldown: Float = 0f,
    val slideDir: Vec3 = Vec3(0f, 0f, 1f),
    var stuckTimer: Float = 0f,
    val lastCheckPos: Vec3 = position.clone(),
    var deathElapsed: Float = 0f,
    var deathDir: Float = 1f,
    var deathSideRoll: Float = 0f,
    var deathStyle: BotDeathStyle = BotDeathStyle.NORMAL,
    var crystalStage: Int = 0,
    var badgeVisible: Boolean = true,
    var badgeRevision: Int = 1
)

data class BotHitTestResult(
    val bot: BotAgent,
    val distance: Float,
    val isHeadshot: Boolean,
    val point: Vec3,
    val normal: Vec3
)

class BotManager {
    private data class CampAnchor(
        val pos: Vec3,
        val primaryYaw: Float,
        val secondaryYaw: Float,
        val sightScore: Float,
        val avgSightRange: Float,
        val hasNearbyCover: Boolean,
        val isElevated: Boolean
    )

    private data class ThreatZone(
        val attackerPos: Vec3,
        val victimPos: Vec3,
        val threatenedTeam: Team,
        val attackerId: String,
        var dangerCount: Int,
        var lastSeenTime: Float
    )

    val bots = ArrayList<BotAgent>()
    private var difficulty: BotDifficulty = BotDifficulty.NORMAL
    private val rng = Random(System.nanoTime())

    private val campAnchors = ArrayList<CampAnchor>()
    private val threatZones = ArrayList<ThreatZone>()

    private val eyePos = Vec3()
    private val targetHead = Vec3()
    private val targetChest = Vec3()
    private val probeFrom = Vec3()
    private val probeTo = Vec3()
    private val muzzleWorld = Vec3()
    private val rayDir = Vec3()
    private val shotEnd = Vec3()
    private val leadPos = Vec3()
    private val flankGoal = Vec3()
    private val tmpNormal = Vec3()
    private val tmpHitNormal = Vec3()
    private val tmpRight = Vec3()
    private val tmpUp = Vec3()
    private val tmpFwd = Vec3()

    private var elapsedClock = 0f

    fun setDifficulty(difficulty: BotDifficulty) {
        this.difficulty = difficulty
    }

    fun getDifficulty(): BotDifficulty = difficulty

    fun findBot(id: String): BotAgent? = bots.firstOrNull { it.id == id }

    fun spawnMatchBots(
        mode: GameMode,
        map: MapBuildResult,
        diff: BotDifficulty = this.difficulty
    ) {
        this.difficulty = diff
        bots.clear()
        threatZones.clear()
        elapsedClock = 0f
        buildCampAnchors(map)

        val diffCfg = GameConstants.BOT_DIFFICULTY_CONFIGS.getValue(diff)
        val weapons = listOf(
            WeaponId.M4A1,
            WeaponId.AK47,
            WeaponId.MP5,
            WeaponId.P90,
            WeaponId.SHOTGUN,
            WeaponId.AWP,
            WeaponId.DEAGLE
        )
        val isKnifeMode = mode == GameMode.KNIVES

        data class SpawnSpec(
            val id: String,
            val name: String,
            val team: Team,
            val weapon: WeaponId,
            val meleeId: MeleeId
        )

        val specs = ArrayList<SpawnSpec>()
        if (mode == GameMode.TDM || mode == GameMode.KNIVES) {
            GameConstants.BOT_NAMES_BLUE.forEachIndexed { idx, name ->
                specs.add(
                    SpawnSpec(
                        "blue_$idx",
                        name,
                        Team.BLUE,
                        weapons[idx % weapons.size],
                        GameConstants.MELEE_ORDER[idx % GameConstants.MELEE_ORDER.size]
                    )
                )
            }
            GameConstants.BOT_NAMES_RED.forEachIndexed { idx, name ->
                specs.add(
                    SpawnSpec(
                        "red_$idx",
                        name,
                        Team.RED,
                        weapons[(idx + 1) % weapons.size],
                        GameConstants.MELEE_ORDER[(idx + 1) % GameConstants.MELEE_ORDER.size]
                    )
                )
            }
        } else {
            GameConstants.BOT_NAMES_FFA.forEachIndexed { idx, name ->
                specs.add(
                    SpawnSpec(
                        "ffa_$idx",
                        name,
                        Team.FFA,
                        weapons[idx % weapons.size],
                        GameConstants.MELEE_ORDER[idx % GameConstants.MELEE_ORDER.size]
                    )
                )
            }
        }

        val roles = listOf(BotAiRole.RUSHER, BotAiRole.FLANKER, BotAiRole.DEFENDER, BotAiRole.CAMPER)
        specs.forEachIndexed { idx, cfg ->
            val pool = when (cfg.team) {
                Team.BLUE -> map.blueSpawns
                Team.RED -> map.redSpawns
                Team.FFA -> map.ffaSpawns
            }
            val spawn = pool[idx % pool.size].clone()
            spawn.x += (rng.nextFloat() - 0.5f) * 1.1f
            spawn.z += (rng.nextFloat() - 0.5f) * 1.1f
            val spawnGround = Math3D.resolveCircleMovement(spawn, 0.45f, 1.8f, map.colliders, map.worldBounds)
            spawn.y = spawnGround

            val role = if (isKnifeMode) {
                if (idx % 2 == 0) BotAiRole.RUSHER else BotAiRole.FLANKER
            } else {
                roles[idx % roles.size]
            }
            val initYaw = if (cfg.team == Team.BLUE) -PI.toFloat() / 2f else PI.toFloat() / 2f
            val wp = if (role == BotAiRole.CAMPER && campAnchors.isNotEmpty() && diff != BotDifficulty.EASY) {
                campAnchors[idx % campAnchors.size].pos.clone()
            } else {
                map.waypoints[rng.nextInt(map.waypoints.size)].clone()
            }

            bots.add(
                BotAgent(
                    id = cfg.id,
                    name = cfg.name,
                    team = cfg.team,
                    aiRole = role,
                    position = spawn.clone(),
                    prevPosition = spawn.clone(),
                    yaw = initYaw,
                    weapon = cfg.weapon,
                    meleeId = cfg.meleeId,
                    holdingMelee = isKnifeMode,
                    ammoInMag = GameConstants.WEAPONS.getValue(cfg.weapon).magSize,
                    targetWaypoint = wp,
                    campLookYaw = initYaw,
                    campSecondaryYaw = initYaw + 0.5f,
                    campSweepPhase = rng.nextFloat() * 6.28f,
                    strafeDir = if (rng.nextBoolean()) 1f else -1f,
                    strafeTimer = 0.9f + rng.nextFloat() * 1.4f,
                    fireCooldown = 0.35f + rng.nextFloat() * 0.45f,
                    burstRemaining = diffCfg.burstMax,
                    walkPhase = rng.nextFloat() * 6f,
                    reactionTimer = diffCfg.reactionTime
                )
            )
        }
    }

    private fun buildCampAnchors(map: MapBuildResult) {
        campAnchors.clear()
        val from = Vec3()
        val to = Vec3()

        for (cp in map.coverPoints) {
            from.set(cp.x, cp.y + 1.32f, cp.z)
            var bestScore = -1f
            var bestYaw = atan2(-cp.x, -cp.z)
            var secondScore = -1f
            var secondYaw = bestYaw + 0.6f
            var totalDist = 0f
            var visibleCount = 0

            for (wp in map.waypoints) {
                val dx = wp.x - cp.x
                val dz = wp.z - cp.z
                val d = hypot(dx, dz)
                if (d < 4.5f) continue
                to.set(wp.x, wp.y + 1.35f, wp.z)
                if (Math3D.hasLineOfSight(from, to, map.colliders)) {
                    visibleCount++
                    totalDist += d
                    // Central & mid-range sightlines score higher than edge corners
                    val centerBias = max(0.35f, 1.4f - hypot(wp.x, wp.z) / 36f)
                    val score = d * centerBias
                    val yaw = atan2(dx, dz)
                    if (score > bestScore) {
                        if (bestScore > 0f && abs(angleDiff(yaw, bestYaw)) > 0.42f) {
                            secondScore = bestScore
                            secondYaw = bestYaw
                        }
                        bestScore = score
                        bestYaw = yaw
                    } else if (score > secondScore && abs(angleDiff(yaw, bestYaw)) > 0.42f) {
                        secondScore = score
                        secondYaw = yaw
                    }
                }
            }

            if (secondScore < 0f) {
                secondYaw = bestYaw + (if (cp.x < 0f) 0.52f else -0.52f)
            }

            // Check nearby chest-high cover protection around coverPoint
            var blockedDirs = 0
            for (k in 0 until 8) {
                val ang = k * (PI.toFloat() * 0.25f)
                to.set(cp.x + sin(ang) * 1.65f, cp.y + 1.05f, cp.z + cos(ang) * 1.65f)
                if (!Math3D.hasLineOfSight(from, to, map.colliders)) {
                    blockedDirs++
                }
            }

            val avgRange = if (visibleCount > 0) totalDist / visibleCount else 10f
            val sightScore = visibleCount * 2.2f + (if (cp.y > 1.5f) 3.5f else 0f) + (if (blockedDirs in 1..4) 2.5f else 0f)
            campAnchors.add(
                CampAnchor(
                    pos = cp.clone(),
                    primaryYaw = bestYaw,
                    secondaryYaw = secondYaw,
                    sightScore = sightScore,
                    avgSightRange = avgRange,
                    hasNearbyCover = blockedDirs in 1..5,
                    isElevated = cp.y > 1.5f
                )
            )
        }
    }

    private fun recordThreatZone(
        attackerPos: Vec3,
        attackerId: String,
        victim: BotAgent,
        isKill: Boolean
    ) {
        if (difficulty == BotDifficulty.EASY) return
        val existing = threatZones.firstOrNull {
            it.threatenedTeam == victim.team &&
                (victim.team != Team.FFA || it.attackerId == attackerId) &&
                it.attackerPos.distanceToSquared(attackerPos) < 42f
        }
        if (existing != null) {
            existing.dangerCount += if (isKill) 2 else 1
            existing.attackerPos.copyFrom(attackerPos)
            existing.victimPos.copyFrom(victim.position)
            existing.lastSeenTime = elapsedClock
        } else {
            if (threatZones.size >= 18) {
                threatZones.removeAt(0)
            }
            threatZones.add(
                ThreatZone(
                    attackerPos = attackerPos.clone(),
                    victimPos = victim.position.clone(),
                    threatenedTeam = victim.team,
                    attackerId = attackerId,
                    dangerCount = if (isKill) 2 else 1,
                    lastSeenTime = elapsedClock
                )
            )
        }
    }

    fun notifyBotDamaged(
        bot: BotAgent,
        attackerPos: Vec3,
        attackerId: String = "enemy"
    ) {
        if (!bot.alive) return
        val diffCfg = GameConstants.BOT_DIFFICULTY_CONFIGS.getValue(difficulty)

        // Check if this hit came from a blind/ambush angle
        val toAttackerX = attackerPos.x - bot.position.x
        val toAttackerZ = attackerPos.z - bot.position.z
        val distToAttacker = max(1e-4f, hypot(toAttackerX, toAttackerZ))
        val forwardDot = (sin(bot.yaw) * toAttackerX + cos(bot.yaw) * toAttackerZ) / distToAttacker
        val wasAmbushed = forwardDot < 0.45f || bot.reactionTimer > 0f || distToAttacker > 13f

        bot.lastKnownEnemyPos = attackerPos.clone()
        bot.alertTimer = diffCfg.memoryDuration

        if (difficulty != BotDifficulty.EASY) {
            val prev = bot.personalAmbushPos
            if (prev != null && prev.distanceToSquared(attackerPos) < 42f) {
                bot.personalAmbushHits += 1
            } else {
                bot.personalAmbushPos = attackerPos.clone()
                bot.personalAmbushHits = if (wasAmbushed) 1 else 0
            }
            bot.personalAmbushTime = elapsedClock
            if (wasAmbushed) {
                recordThreatZone(attackerPos, attackerId, bot, isKill = false)
            }
        }

        // If a camper is getting hit from behind/flank or hard ambush, leave compromised camp spot
        if (bot.camperSpotTimer > 0f && (forwardDot < 0.2f || bot.health < 65f)) {
            bot.camperSpotTimer = 0f
            bot.campKillsHere = 0
        }

        bot.reactionTimer = min(bot.reactionTimer, diffCfg.reactionTime * 0.45f)

        if (bot.slideTimer <= 0f && bot.slideCooldown <= 0f && rng.nextFloat() < diffCfg.slideChance) {
            startTacticalSlide(bot, attackerPos)
        } else if (rng.nextFloat() < diffCfg.crouchPeekChance) {
            bot.crouchTimer = 0.8f + rng.nextFloat() * 0.7f
        }

        val coverThreshold = when {
            difficulty == BotDifficulty.VETERAN && bot.aiRole != BotAiRole.RUSHER -> 70f
            bot.aiRole == BotAiRole.DEFENDER || bot.aiRole == BotAiRole.CAMPER -> 62f
            else -> 42f
        }
        if (bot.health < coverThreshold && rng.nextFloat() < diffCfg.evadeChance) {
            bot.takingCoverTimer = 1.9f + rng.nextFloat() * 1.1f
        }
    }

    fun damageBot(
        bot: BotAgent,
        amount: Float,
        attackerPos: Vec3? = null,
        deathStyle: BotDeathStyle = BotDeathStyle.NORMAL,
        attackerId: String = "enemy"
    ): Boolean {
        if (!bot.alive) return false
        bot.health = max(0f, bot.health - amount)
        bot.badgeRevision++

        if (bot.health > 0f) {
            if (attackerPos != null) {
                notifyBotDamaged(bot, attackerPos, attackerId)
            } else if (bot.health < 45f) {
                bot.takingCoverTimer = 2.1f
            }
            return false
        }

        if (attackerPos != null) {
            recordThreatZone(attackerPos, attackerId, bot, isKill = true)
            val prev = bot.personalAmbushPos
            if (prev != null && prev.distanceToSquared(attackerPos) < 42f) {
                bot.personalAmbushHits += 1
            } else {
                bot.personalAmbushPos = attackerPos.clone()
                bot.personalAmbushHits = 1
            }
            bot.personalAmbushTime = elapsedClock
        }

        bot.alive = false
        bot.deaths += 1
        bot.respawnTimer = if (deathStyle == BotDeathStyle.DIAMOND) 3.5f else 3.2f
        bot.deathElapsed = 0f
        bot.deathDir = if (rng.nextFloat() > 0.35f) -1f else 1f
        bot.deathSideRoll = (rng.nextFloat() - 0.5f) * 0.55f
        bot.deathStyle = deathStyle
        bot.crystalStage = 0
        bot.flashTimer = 0f
        bot.camperSpotTimer = 0f
        bot.campKillsHere = 0
        return true
    }

    /**
     * Exact raycast against a single live bot using the exact skeletal kinematics of drawBotsOpaque.
     * Supports head ellipsoid (millimeter/1cm faithful), torso chest/waist OBB, and articulated legs.
     */
    fun raycastSingleBot(
        bot: BotAgent,
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        minDist: Float,
        maxDist: Float
    ): BotHitTestResult? {
        if (!bot.alive) return null

        // Broadphase sphere check around bot body center
        val bx = bot.position.x - ox
        val by = (bot.position.y + 0.95f) - oy
        val bz = bot.position.z - oz
        val proj = bx * dx + by * dy + bz * dz
        if (proj < -1.4f || proj > maxDist + 1.4f) return null

        // Transform world ray into bot local Y-rotated space (+Z forward, +Y up)
        val botCos = cos(bot.yaw)
        val botSin = sin(bot.yaw)
        val relOx = ox - bot.position.x
        val relOy = oy - bot.position.y
        val relOz = oz - bot.position.z
        val lox = relOx * botCos - relOz * botSin
        val loz = relOx * botSin + relOz * botCos
        val ldx = dx * botCos - dz * botSin
        val ldz = dx * botSin + dz * botCos

        var bestDist = maxDist
        var hitAny = false
        var bestHeadshot = false
        var bestNx = 0f
        var bestNy = 1f
        var bestNz = 0f

        if (bot.slideTimer > 0f) {
            // Sliding pose: mBody translated by y = -0.34f and rotated around X by bodyRotX = -0.78f
            val bodyY = -0.34f
            val cX = cos(-0.78f)
            val sX = sin(-0.78f)
            val py0 = relOy - bodyY
            val pox = lox
            val poy = py0 * cX + loz * sX
            val poz = -py0 * sX + loz * cX
            val pdx = ldx
            val pdy = dy * cX + ldz * sX
            val pdz = -dy * sX + ldz * cX

            // 1. Sliding Head Ellipsoid
            val headD = Math3D.raycastEllipsoid(
                pox, poy, poz, pdx, pdy, pdz,
                minDist, bestDist,
                0f, 1.66f, 0.015f,
                0.135f, 0.145f, 0.140f,
                tmpNormal
            )
            if (headD in minDist..bestDist) {
                bestDist = headD
                hitAny = true
                bestHeadshot = true
                val ny1 = tmpNormal.y * cX - tmpNormal.z * sX
                val nz1 = tmpNormal.y * sX + tmpNormal.z * cX
                bestNx = tmpNormal.x * botCos + nz1 * botSin
                bestNy = ny1
                bestNz = -tmpNormal.x * botSin + nz1 * botCos
            }

            // 2. Sliding Torso
            val torsoD = Math3D.raycastAABB(
                pox, poy, poz, pdx, pdy, pdz,
                minDist, bestDist,
                -0.25f, 0.25f, 0.84f, 1.52f, -0.20f, 0.19f,
                tmpNormal
            )
            if (torsoD in minDist..bestDist) {
                bestDist = torsoD
                hitAny = true
                bestHeadshot = false
                val ny1 = tmpNormal.y * cX - tmpNormal.z * sX
                val nz1 = tmpNormal.y * sX + tmpNormal.z * cX
                bestNx = tmpNormal.x * botCos + nz1 * botSin
                bestNy = ny1
                bestNz = -tmpNormal.x * botSin + nz1 * botCos
            }

            // 3. Sliding Legs
            val legsD = Math3D.raycastAABB(
                pox, poy, poz, pdx, pdy, pdz,
                minDist, bestDist,
                -0.22f, 0.22f, 0.05f, 0.88f, -0.16f, 0.38f,
                tmpNormal
            )
            if (legsD in minDist..bestDist) {
                bestDist = legsD
                hitAny = true
                bestHeadshot = false
                val ny1 = tmpNormal.y * cX - tmpNormal.z * sX
                val nz1 = tmpNormal.y * sX + tmpNormal.z * cX
                bestNx = tmpNormal.x * botCos + nz1 * botSin
                bestNy = ny1
                bestNz = -tmpNormal.x * botSin + nz1 * botCos
            }
        } else {
            // Standing or Crouching pose matching drawBotsOpaque kinematics
            val walkW = bot.walkWeight
            val bob = abs(sin(bot.walkPhase)) * 0.052f * walkW - bot.crouchAmount * 0.04f
            val bodyY = -bot.crouchAmount * 0.24f
            val waistY = bodyY + 0.98f + bob
            val upperRotY = cos(bot.walkPhase) * 0.06f * walkW
            val upperRotX = 0.07f * walkW + bot.crouchAmount * 0.22f

            // Transform into mWaist local frame (undo waistY, upperRotY, upperRotX)
            val cy = cos(upperRotY)
            val sy = sin(upperRotY)
            val cx = cos(upperRotX)
            val sx = sin(upperRotX)

            val wy0 = relOy - waistY
            val wx1 = lox * cy - loz * sy
            val wz1 = lox * sy + loz * cy
            val wox = wx1
            val woy = wy0 * cx + wz1 * sx
            val woz = -wy0 * sx + wz1 * cx

            val wdx1 = ldx * cy - ldz * sy
            val wdz1 = ldx * sy + ldz * cy
            val wdx = wdx1
            val wdy = dy * cx + wdz1 * sx
            val wdz = -dy * sx + wdz1 * cx

            // 1. Exact Head Ellipsoid (skull + visor + helmet silhouette)
            val headD = Math3D.raycastEllipsoid(
                wox, woy, woz, wdx, wdy, wdz,
                minDist, bestDist,
                0f, 0.695f, 0.012f,
                0.135f, 0.145f, 0.142f,
                tmpNormal
            )
            if (headD in minDist..bestDist) {
                bestDist = headD
                hitAny = true
                bestHeadshot = true
                // Rotate normal from mWaist back to world
                val ny1 = tmpNormal.y * cx - tmpNormal.z * sx
                val nz1 = tmpNormal.y * sx + tmpNormal.z * cx
                val nx2 = tmpNormal.x * cy + nz1 * sy
                val nz2 = -tmpNormal.x * sy + nz1 * cy
                bestNx = nx2 * botCos + nz2 * botSin
                bestNy = ny1
                bestNz = -nx2 * botSin + nz2 * botCos
            }

            // 2. Torso & Pelvis OBB (chest rig + shoulders + waist belt)
            val torsoD = Math3D.raycastAABB(
                wox, woy, woz, wdx, wdy, wdz,
                minDist, bestDist,
                -0.255f, 0.255f, -0.14f, 0.56f, -0.22f, 0.19f,
                tmpNormal
            )
            if (torsoD in minDist..bestDist) {
                bestDist = torsoD
                hitAny = true
                bestHeadshot = false
                val ny1 = tmpNormal.y * cx - tmpNormal.z * sx
                val nz1 = tmpNormal.y * sx + tmpNormal.z * cx
                val nx2 = tmpNormal.x * cy + nz1 * sy
                val nz2 = -tmpNormal.x * sy + nz1 * cy
                bestNx = nx2 * botCos + nz2 * botSin
                bestNy = ny1
                bestNz = -nx2 * botSin + nz2 * botCos
            }

            // 3. Articulated Legs AABB (accounts for crouch knee bend forward)
            val legsTopY = max(0.32f, 0.90f + bodyY + bob)
            val legsFrontZ = 0.16f + bot.crouchAmount * 0.22f
            val legsD = Math3D.raycastAABB(
                lox, relOy, loz, ldx, dy, ldz,
                minDist, bestDist,
                -0.22f, 0.22f, 0.0f, legsTopY, -0.16f, legsFrontZ,
                tmpNormal
            )
            if (legsD in minDist..bestDist) {
                bestDist = legsD
                hitAny = true
                bestHeadshot = false
                bestNx = tmpNormal.x * botCos + tmpNormal.z * botSin
                bestNy = tmpNormal.y
                bestNz = -tmpNormal.x * botSin + tmpNormal.z * botCos
            }
        }

        if (!hitAny) return null
        return BotHitTestResult(
            bot = bot,
            distance = bestDist,
            isHeadshot = bestHeadshot,
            point = Vec3(ox + dx * bestDist, oy + dy * bestDist, oz + dz * bestDist),
            normal = Vec3(bestNx, bestNy, bestNz)
        )
    }

    /**
     * Exact raycast against all living enemy bots.
     */
    fun raycastBots(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        minDist: Float,
        maxDist: Float,
        playerTeam: Team,
        isTeamMode: Boolean
    ): BotHitTestResult? {
        var best: BotHitTestResult? = null
        var closestDist = maxDist

        for (i in bots.indices) {
            val bot = bots[i]
            if (!bot.alive) continue
            if (isTeamMode && bot.team == playerTeam) continue

            val hit = raycastSingleBot(bot, ox, oy, oz, dx, dy, dz, minDist, closestDist)
            if (hit != null && hit.distance <= closestDist) {
                closestDist = hit.distance
                best = hit
            }
        }
        return best
    }

    /**
     * Exact live player hitbox check (standing, crouched, sliding) returning (distance, isHeadshot) or null.
     */
    private fun raycastPlayerHitbox(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        minDist: Float, maxDist: Float,
        playerBasePos: Vec3,
        playerEyeHeight: Float,
        playerYaw: Float
    ): Pair<Float, Boolean>? {
        val eyeY = playerBasePos.y + playerEyeHeight
        var bestDist = maxDist
        var hit = false
        var isHead = false

        // 1. Live Player Head Ellipsoid (1cm faithful to crouch/slide/stand eye height)
        val headCenterY = eyeY - 0.015f
        val headD = Math3D.raycastEllipsoid(
            ox, oy, oz, dx, dy, dz,
            minDist, bestDist,
            playerBasePos.x, headCenterY, playerBasePos.z,
            0.135f, 0.140f, 0.135f,
            null
        )
        if (headD in minDist..bestDist) {
            bestDist = headD
            hit = true
            isHead = true
        }

        // 2. Live Player Torso & Legs rotated around player's facing yaw
        val cosP = cos(playerYaw)
        val sinP = sin(playerYaw)
        val rx = ox - playerBasePos.x
        val ry = oy - playerBasePos.y
        val rz = oz - playerBasePos.z
        val lox = rx * cosP - rz * sinP
        val loz = rx * sinP + rz * cosP
        val ldx = dx * cosP - dz * sinP
        val ldz = dx * sinP + dz * cosP
        val bodyTopY = max(0.35f, playerEyeHeight - 0.15f)
        val bodyD = Math3D.raycastAABB(
            lox, ry, loz, ldx, dy, ldz,
            minDist, bestDist,
            -0.24f, 0.24f, 0f, bodyTopY, -0.18f, 0.18f,
            null
        )
        if (bodyD in minDist..bestDist) {
            bestDist = bodyD
            hit = true
            isHead = false
        }

        return if (hit) bestDist to isHead else null
    }

    private fun computeBotHeadCenterY(bot: BotAgent): Float {
        if (bot.slideTimer > 0f) {
            val cX = cos(-0.78f)
            return bot.position.y - 0.34f + 1.66f * cX
        }
        val bob = abs(sin(bot.walkPhase)) * 0.052f * bot.walkWeight - bot.crouchAmount * 0.04f
        val bodyY = -bot.crouchAmount * 0.24f
        val waistY = bodyY + 0.98f + bob
        val upperRotX = 0.07f * bot.walkWeight + bot.crouchAmount * 0.22f
        return bot.position.y + waistY + 0.695f * cos(upperRotX)
    }

    private fun computeBotChestY(bot: BotAgent): Float {
        if (bot.slideTimer > 0f) return bot.position.y + 0.62f
        return bot.position.y + 1.24f - bot.crouchAmount * 0.26f
    }

    fun update(
        dt: Float,
        map: MapBuildResult,
        playerBasePos: Vec3,
        playerEyePos: Vec3,
        playerEyeHeight: Float,
        playerYaw: Float,
        playerVelocity: Vec3,
        playerAlive: Boolean,
        playerTeam: Team,
        mode: GameMode,
        playerLoadout: Pair<WeaponId, WeaponId>,
        supplyDrops: SupplyDropManager,
        vfx: VFXManager,
        sound: SoundEngine,
        onDamagePlayer: (Float, BotAgent, Boolean) -> Unit,
        onBotKilledBot: (BotAgent, BotAgent, Boolean) -> Unit
    ) {
        elapsedClock += dt
        val diffCfg = GameConstants.BOT_DIFFICULTY_CONFIGS.getValue(difficulty)
        val isKnifeMode = mode == GameMode.KNIVES

        // Prune expired threat zones
        if (threatZones.isNotEmpty()) {
            val maxAge = when (difficulty) {
                BotDifficulty.VETERAN -> 40f
                BotDifficulty.HARD -> 28f
                BotDifficulty.NORMAL -> 18f
                BotDifficulty.EASY -> 8f
            }
            for (zIdx in threatZones.size - 1 downTo 0) {
                if (elapsedClock - threatZones[zIdx].lastSeenTime > maxAge) {
                    threatZones.removeAt(zIdx)
                }
            }
        }

        for (i in bots.indices) {
            val bot = bots[i]

            if (bot.flashTimer > 0f) {
                bot.flashTimer -= dt
            }

            if (!bot.alive) {
                bot.deathElapsed += dt
                if (bot.deathStyle == BotDeathStyle.DIAMOND) {
                    val distToPlayer = bot.position.distanceTo(playerEyePos)
                    if (bot.deathElapsed >= 0.50f && bot.crystalStage == 0) {
                        bot.crystalStage = 1
                        vfx.spawnCrystalCrackSparks(bot.position, bot.crouchAmount, bot.slideTimer > 0f)
                        if (distToPlayer < 45f) {
                            sound.playCrystalCrack(distToPlayer)
                        }
                    }
                    if (bot.deathElapsed >= 0.95f && bot.crystalStage == 1) {
                        bot.crystalStage = 2
                        vfx.spawnDiamondShatter(bot.position, bot.crouchAmount, bot.slideTimer > 0f)
                        if (distToPlayer < 45f) {
                            sound.playCrystalShatter(distToPlayer)
                        }
                    }
                }
                bot.respawnTimer -= dt
                if (bot.respawnTimer <= 0f) {
                    respawnBot(bot, map, playerEyePos, mode)
                }
                continue
            }

            bot.prevPosition.copyFrom(bot.position)

            if (bot.fireCooldown > 0f) bot.fireCooldown -= dt
            if (bot.meleeSwingTimer > 0f) bot.meleeSwingTimer = max(0f, bot.meleeSwingTimer - dt)
            if (bot.takingCoverTimer > 0f) bot.takingCoverTimer -= dt
            if (bot.camperSpotTimer > 0f) {
                bot.camperSpotTimer -= dt
                bot.campSweepPhase += dt
            }
            if (bot.counterFlankTimer > 0f) {
                bot.counterFlankTimer -= dt
                if (bot.counterFlankTimer <= 0f) bot.counterFlankTarget = null
            }
            if (bot.alertTimer > 0f) {
                bot.alertTimer -= dt
                if (bot.alertTimer <= 0f) bot.lastKnownEnemyPos = null
            }
            if (bot.crouchTimer > 0f) bot.crouchTimer -= dt
            if (bot.slideCooldown > 0f) bot.slideCooldown -= dt
            if (bot.burstPauseTimer > 0f) {
                bot.burstPauseTimer -= dt
                if (bot.burstPauseTimer <= 0f) {
                    bot.burstRemaining = max(1, (diffCfg.burstMax * (0.65f + rng.nextFloat() * 0.5f)).roundToInt())
                }
            }

            if (!isKnifeMode) {
                if (bot.reloadTimer > 0f) {
                    bot.reloadTimer -= dt
                    if (bot.reloadTimer <= 0f) {
                        bot.ammoInMag = GameConstants.WEAPONS.getValue(bot.weapon).magSize
                        bot.burstRemaining = diffCfg.burstMax
                    }
                } else if (bot.ammoInMag <= 0) {
                    val rt = GameConstants.WEAPONS.getValue(bot.weapon).reloadTime
                    bot.reloadTimer = rt
                    bot.takingCoverTimer = max(bot.takingCoverTimer, rt * 0.9f)
                }
            } else {
                bot.reloadTimer = 0f
            }

            bot.strafeTimer -= dt
            if (bot.strafeTimer <= 0f) {
                bot.strafeDir *= -1f
                bot.strafeTimer = 0.75f + rng.nextFloat() * 1.15f
            }

            // Crate & Loot Interaction
            val nearCrate = supplyDrops.getNearestUnopenedCrate(bot.position, 2.45f)
            if (nearCrate != null) {
                supplyDrops.openCrate(nearCrate, map, mode, playerLoadout, sound)
            }
            val nearLoot = supplyDrops.getNearestLoot(bot.position, 1.85f)
            if (nearLoot != null) {
                var consumed = false
                if (nearLoot.kind == LootKind.MEDKIT && bot.health < bot.maxHealth - 4f) {
                    bot.health = min(bot.maxHealth, bot.health + (nearLoot.healAmount ?: GameConstants.MEDKIT_HEAL_AMOUNT))
                    bot.badgeRevision++
                    consumed = true
                } else if (!isKnifeMode && nearLoot.kind == LootKind.WEAPON && nearLoot.weaponId != null) {
                    bot.weapon = nearLoot.weaponId
                    bot.ammoInMag = GameConstants.WEAPONS.getValue(bot.weapon).magSize
                    bot.reloadTimer = 0f
                    consumed = true
                } else if (!isKnifeMode && nearLoot.kind == LootKind.AMMO) {
                    bot.ammoInMag = GameConstants.WEAPONS.getValue(bot.weapon).magSize
                    bot.reloadTimer = 0f
                    consumed = true
                }
                if (consumed) {
                    supplyDrops.removeLootItem(nearLoot)
                    if (bot.position.distanceTo(playerEyePos) < 18f) {
                        sound.playLootPickup()
                    }
                }
            }

            // 1. Target Acquisition (checks both head & chest LOS so exposed heads or torsos are detected accurately)
            val botEyeH = if (bot.slideTimer > 0f) 0.85f else (1.56f - bot.crouchAmount * 0.28f)
            eyePos.set(bot.position.x, bot.position.y + botEyeH, bot.position.z)
            var bestTargetIsPlayer = false
            var bestTargetBot: BotAgent? = null
            var bestTargetExposedHeadOnly = false
            var bestScore = Float.POSITIVE_INFINITY
            var bestDist = diffCfg.visionRange

            val playerIsEnemy = mode == GameMode.DEATHMATCH || playerTeam != bot.team
            if (playerAlive && playerIsEnemy) {
                val d = eyePos.distanceTo(playerEyePos)
                if (d < diffCfg.visionRange) {
                    targetHead.set(playerBasePos.x, playerEyePos.y, playerBasePos.z)
                    targetChest.set(playerBasePos.x, playerBasePos.y + max(0.35f, playerEyeHeight * 0.72f), playerBasePos.z)
                    val seeChest = Math3D.hasLineOfSight(eyePos, targetChest, map.colliders)
                    val seeHead = seeChest || Math3D.hasLineOfSight(eyePos, targetHead, map.colliders)
                    if (seeHead) {
                        val score = d * 0.92f
                        if (score < bestScore) {
                            bestScore = score
                            bestDist = d
                            bestTargetIsPlayer = true
                            bestTargetExposedHeadOnly = !seeChest
                        }
                    }
                }
            }

            for (j in bots.indices) {
                if (i == j) continue
                val other = bots[j]
                if (!other.alive) continue
                val isEnemy = mode == GameMode.DEATHMATCH || other.team != bot.team
                if (!isEnemy) continue
                val d = bot.position.distanceTo(other.position)
                if (d < diffCfg.visionRange) {
                    targetChest.set(other.position.x, computeBotChestY(other), other.position.z)
                    targetHead.set(other.position.x, computeBotHeadCenterY(other), other.position.z)
                    val seeChest = Math3D.hasLineOfSight(eyePos, targetChest, map.colliders)
                    val seeHead = seeChest || Math3D.hasLineOfSight(eyePos, targetHead, map.colliders)
                    if (seeHead) {
                        if (d < bestScore) {
                            bestScore = d
                            bestDist = d
                            bestTargetIsPlayer = false
                            bestTargetBot = other
                            bestTargetExposedHeadOnly = !seeChest
                        }
                    }
                }
            }

            val hasTarget = bestTargetIsPlayer || bestTargetBot != null
            bot.holdingMelee = isKnifeMode || (hasTarget && (bestDist <= 2.35f || (bot.reloadTimer > 0f && bestDist <= 3.3f)))

            val aiObjective = supplyDrops.getBestAiObjective(bot.position, bot.health, isKnifeMode)
            val prioritizeSupplyGoal = aiObjective != null &&
                ((bot.health < 66f && aiObjective is AiSupplyObjective.LootObjective && aiObjective.item.kind == LootKind.MEDKIT) || !hasTarget)

            // 2. Movement & Combat
            var moving = false
            val sliding = bot.slideTimer > 0f
            val wepMoveMult = if (bot.holdingMelee) {
                GameConstants.MELEES.getValue(bot.meleeId).moveSpeedMult
            } else {
                GameConstants.WEAPONS.getValue(bot.weapon).moveSpeedMult
            }

            if (sliding) {
                bot.slideTimer -= dt
                val slideT = max(0f, bot.slideTimer / 0.48f)
                val slideSpeed = Math3D.lerp(4.2f, 10.6f, slideT * slideT) * diffCfg.moveSpeedMult
                bot.position.x += bot.slideDir.x * slideSpeed * dt
                bot.position.z += bot.slideDir.z * slideSpeed * dt

                if (hasTarget) {
                    val tx = if (bestTargetIsPlayer) playerEyePos.x else bestTargetBot!!.position.x
                    val tz = if (bestTargetIsPlayer) playerEyePos.z else bestTargetBot!!.position.z
                    val desiredYaw = atan2(tx - bot.position.x, tz - bot.position.z)
                    bot.yaw = Math3D.lerpAngle(bot.yaw, desiredYaw, min(1f, dt * diffCfg.turnSpeed))
                }
            } else if (hasTarget && !prioritizeSupplyGoal && (bot.holdingMelee || (bot.takingCoverTimer <= 0f && bot.reloadTimer <= 0f))) {
                val targetPos = if (bestTargetIsPlayer) playerEyePos else bestTargetBot!!.position
                val targetVel = if (bestTargetIsPlayer) playerVelocity else bestTargetBot!!.velocity

                bot.lastKnownEnemyPos = targetPos.clone()
                bot.alertTimer = diffCfg.memoryDuration

                if (bot.holdingMelee) {
                    bot.camperSpotTimer = 0f
                    val meleeCfg = GameConstants.MELEES.getValue(bot.meleeId)
                    val desiredYaw = atan2(targetPos.x - bot.position.x, targetPos.z - bot.position.z)
                    bot.yaw = Math3D.lerpAngle(bot.yaw, desiredYaw, min(1f, dt * diffCfg.turnSpeed * 1.15f))

                    val fwdX = sin(bot.yaw)
                    val fwdZ = cos(bot.yaw)
                    val rightX = cos(bot.yaw)
                    val rightZ = -sin(bot.yaw)
                    val weave = if (bestDist > 2.6f) 0.42f else 0.2f
                    var moveX = fwdX + rightX * bot.strafeDir * weave
                    var moveZ = fwdZ + rightZ * bot.strafeDir * weave
                    val mLen = max(1e-4f, hypot(moveX, moveZ))
                    moveX /= mLen; moveZ /= mLen

                    if (bestDist > meleeCfg.reach * 0.72f) {
                        val (sx, sz) = steerAroundObstacles(bot.position, moveX, moveZ, map.colliders)
                        val rushSpeed = 5.15f * wepMoveMult * diffCfg.moveSpeedMult
                        bot.position.x += sx * rushSpeed * dt
                        bot.position.z += sz * rushSpeed * dt
                        moving = true
                    }

                    if (bestDist in 4.0f..10.5f && bot.slideCooldown <= 0f && rng.nextFloat() < diffCfg.slideChance * dt * 0.55f) {
                        startTacticalSlide(bot, targetPos)
                    }

                    bot.reactionTimer -= dt
                    if (bestDist <= meleeCfg.reach + 0.12f && bot.fireCooldown <= 0f && bot.reactionTimer <= 0f) {
                        bot.meleeSwingTimer = 0.34f
                        bot.fireCooldown = meleeCfg.cooldown * 1.15f
                        val distToPlayer = bot.position.distanceTo(playerEyePos)
                        if (distToPlayer < 22f) {
                            sound.playMeleeSwing(bot.meleeId, false)
                        }
                        if (bestDist <= meleeCfg.reach + 0.08f) {
                            val meleeDmg = max(18f, (meleeCfg.damage * (0.48f + diffCfg.hitAccuracyMult * 0.24f)).roundToInt().toFloat())
                            if (bestTargetIsPlayer) {
                                onDamagePlayer(meleeDmg, bot, false)
                            } else if (bestTargetBot != null) {
                                val killed = damageBot(bestTargetBot, meleeDmg, bot.position, attackerId = bot.id)
                                if (distToPlayer < 22f) sound.playMeleeHit(bot.meleeId, "flesh")
                                if (killed) {
                                    bot.kills += 1
                                    sound.playDeathGroan(bestTargetBot.position.distanceTo(playerEyePos))
                                    onBotKilledBot(bot, bestTargetBot, false)
                                }
                            }
                        }
                    }
                } else {
                    val isAnchoredCamper = bot.camperSpotTimer > 0f &&
                        (bot.aiRole == BotAiRole.CAMPER || (difficulty >= BotDifficulty.HARD && bot.aiRole == BotAiRole.DEFENDER))
                    if (!isAnchoredCamper) {
                        bot.camperSpotTimer = 0f
                    }

                    val leadTime = (bestDist / 56f) * diffCfg.leadTarget
                    leadPos.set(
                        targetPos.x + targetVel.x * leadTime,
                        targetPos.y,
                        targetPos.z + targetVel.z * leadTime
                    )
                    val desiredYaw = atan2(leadPos.x - bot.position.x, leadPos.z - bot.position.z)
                    bot.yaw = Math3D.lerpAngle(bot.yaw, desiredYaw, min(1f, dt * diffCfg.turnSpeed))

                    if (isAnchoredCamper) {
                        // Anchored tactical hold: crouch-peek & subtle micro-strafe without walking off cover
                        val microStrafe = if (difficulty >= BotDifficulty.HARD && bot.burstPauseTimer > 0f) 0.25f else 0f
                        if (microStrafe > 0f) {
                            val rightX = cos(bot.yaw)
                            val rightZ = -sin(bot.yaw)
                            val sp = 2.0f * wepMoveMult * diffCfg.moveSpeedMult
                            bot.position.x += rightX * bot.strafeDir * sp * dt
                            bot.position.z += rightZ * bot.strafeDir * sp * dt
                            moving = true
                        }
                        if (bot.burstPauseTimer > 0f) {
                            bot.crouchTimer = max(bot.crouchTimer, 0.35f)
                        } else if (bestTargetExposedHeadOnly && bot.crouchTimer > 0f) {
                            bot.crouchTimer = 0f // Stand up slightly to clear chest-high cover when firing
                        }
                    } else {
                        val baseWeaponDist = when (bot.weapon) {
                            WeaponId.AWP -> 22f
                            WeaponId.SHOTGUN -> 6.2f
                            WeaponId.MP5, WeaponId.P90 -> 8.0f
                            WeaponId.DEAGLE -> 11.5f
                            else -> 13.5f
                        }
                        val roleMult = when (bot.aiRole) {
                            BotAiRole.CAMPER -> 1.25f
                            BotAiRole.RUSHER -> 0.72f
                            else -> 1.0f
                        }
                        val desiredDist = baseWeaponDist * roleMult

                        val fwdX = sin(bot.yaw)
                        val fwdZ = cos(bot.yaw)
                        val rightX = cos(bot.yaw)
                        val rightZ = -sin(bot.yaw)
                        val fwdWeight = when {
                            bestDist > desiredDist + 3.2f -> 0.68f
                            bestDist < desiredDist - 2.8f -> -0.52f
                            bot.aiRole == BotAiRole.CAMPER -> 0f
                            else -> 0.08f
                        }
                        val strafeWeight = if (bot.aiRole == BotAiRole.CAMPER) 0.35f else 0.85f
                        var moveX = fwdX * fwdWeight + rightX * bot.strafeDir * strafeWeight
                        var moveZ = fwdZ * fwdWeight + rightZ * bot.strafeDir * strafeWeight
                        val mLen = max(1e-4f, hypot(moveX, moveZ))
                        moveX /= mLen; moveZ /= mLen

                        val (sx, sz) = steerAroundObstacles(bot.position, moveX, moveZ, map.colliders)
                        val combatSpeed = (if (bot.crouchTimer > 0f) 2.6f else 4.15f) * wepMoveMult * diffCfg.moveSpeedMult
                        bot.position.x += sx * combatSpeed * dt
                        bot.position.z += sz * combatSpeed * dt
                        moving = true

                        val crouchProb = if (bot.aiRole == BotAiRole.CAMPER) diffCfg.crouchPeekChance * 1.4f else diffCfg.crouchPeekChance
                        if (bot.crouchTimer <= 0f && rng.nextFloat() < crouchProb * dt * 0.65f) {
                            bot.crouchTimer = 0.8f + rng.nextFloat() * 0.75f
                        }
                        val isRushGun = bot.aiRole == BotAiRole.RUSHER || bot.weapon == WeaponId.MP5 || bot.weapon == WeaponId.P90 || bot.weapon == WeaponId.SHOTGUN
                        if (isRushGun && bestDist in 6.5f..16f && bot.slideCooldown <= 0f && rng.nextFloat() < diffCfg.slideChance * dt * 0.45f) {
                            startTacticalSlide(bot, targetPos)
                        }
                    }

                    // Physical Raycast Gunfire!
                    bot.reactionTimer -= dt
                    if (bot.fireCooldown <= 0f && bot.reactionTimer <= 0f && bot.burstPauseTimer <= 0f && bot.ammoInMag > 0) {
                        fireBotPhysicalShot(
                            bot = bot,
                            map = map,
                            bestDist = bestDist,
                            bestTargetIsPlayer = bestTargetIsPlayer,
                            bestTargetBot = bestTargetBot,
                            targetExposedHeadOnly = bestTargetExposedHeadOnly,
                            playerBasePos = playerBasePos,
                            playerEyePos = playerEyePos,
                            playerEyeHeight = playerEyeHeight,
                            playerYaw = playerYaw,
                            vfx = vfx,
                            sound = sound,
                            onDamagePlayer = onDamagePlayer,
                            onBotKilledBot = onBotKilledBot
                        )
                    }
                }
            } else {
                // Out-of-LOS Patrol / Search / Camp / Counter-Flank / Cover
                bot.reactionTimer = diffCfg.reactionTime
                val activeThreat = findRelevantThreat(bot)

                // Check if bot is entering or near a known ambush spot -> set caution / counter-flank
                var cautiousPreAim = false
                if (activeThreat != null) {
                    val distToKillzone = bot.position.distanceTo(activeThreat.victimPos)
                    val distToAttacker = bot.position.distanceTo(activeThreat.attackerPos)
                    val cautionDist = when (difficulty) {
                        BotDifficulty.VETERAN -> 26f
                        BotDifficulty.HARD -> 21f
                        BotDifficulty.NORMAL -> 15f
                        BotDifficulty.EASY -> 0f
                    }
                    if (distToAttacker < cautionDist || distToKillzone < 12f) {
                        bot.preAimPos = activeThreat.attackerPos
                        cautiousPreAim = true
                    } else {
                        bot.preAimPos = null
                    }

                    // Veteran bots actively plot wide counter-flanks against repeated ambush positions
                    if (difficulty == BotDifficulty.VETERAN &&
                        activeThreat.dangerCount >= 2 &&
                        (bot.aiRole == BotAiRole.FLANKER || bot.aiRole == BotAiRole.RUSHER) &&
                        bot.counterFlankTarget == null &&
                        bot.takingCoverTimer <= 0f &&
                        aiObjective == null
                    ) {
                        bot.counterFlankTarget = computeCounterFlankPoint(bot, activeThreat, map)
                        bot.counterFlankTimer = 7.5f
                    }
                } else {
                    bot.preAimPos = null
                }

                val goal: Vec3 = when {
                    aiObjective != null -> aiObjective.position
                    bot.takingCoverTimer > 0f && map.coverPoints.isNotEmpty() ->
                        pickTacticalCoverPoint(bot, map, bot.lastKnownEnemyPos ?: playerEyePos)
                    bot.counterFlankTarget != null -> bot.counterFlankTarget!!
                    bot.alertTimer > 0f && bot.lastKnownEnemyPos != null -> {
                        val lastPos = bot.lastKnownEnemyPos!!
                        if (bot.aiRole == BotAiRole.FLANKER || (difficulty >= BotDifficulty.HARD && bot.personalAmbushHits >= 2)) {
                            val toDx = lastPos.x - bot.position.x
                            val toDz = lastPos.z - bot.position.z
                            val toLen = max(1e-4f, hypot(toDx, toDz))
                            val px = (-toDz / toLen) * bot.strafeDir * 7.2f
                            val pz = (toDx / toLen) * bot.strafeDir * 7.2f
                            flankGoal.set(
                                Math3D.clamp(lastPos.x + px, map.worldBounds.minX + 2f, map.worldBounds.maxX - 2f),
                                lastPos.y,
                                Math3D.clamp(lastPos.z + pz, map.worldBounds.minZ + 2f, map.worldBounds.maxZ - 2f)
                            )
                            flankGoal
                        } else {
                            lastPos
                        }
                    }
                    else -> bot.targetWaypoint
                }

                val dx = goal.x - bot.position.x
                val dz = goal.z - bot.position.z
                val dist = hypot(dx, dz)

                if (dist < 1.35f) {
                    if (aiObjective != null) {
                        moving = false
                    } else if (bot.counterFlankTarget != null && goal === bot.counterFlankTarget) {
                        // Arrived at flank angle — alert toward ambush source!
                        if (activeThreat != null) {
                            bot.lastKnownEnemyPos = activeThreat.attackerPos.clone()
                            bot.alertTimer = diffCfg.memoryDuration * 1.15f
                        }
                        bot.counterFlankTarget = null
                        bot.counterFlankTimer = 0f
                    } else {
                        val wantsCamp = shouldStartCamping(bot)
                        if (wantsCamp && bot.camperSpotTimer <= 0f) {
                            val anchor = findNearestCampAnchor(bot.position)
                            val holdBase = when (difficulty) {
                                BotDifficulty.EASY -> 1.8f
                                BotDifficulty.NORMAL -> 3.8f
                                BotDifficulty.HARD -> 5.6f
                                BotDifficulty.VETERAN -> 7.2f
                            }
                            bot.camperSpotTimer = holdBase + rng.nextFloat() * 2.5f
                            bot.campKillsHere = 0
                            if (anchor != null) {
                                bot.campLookYaw = anchor.primaryYaw
                                bot.campSecondaryYaw = anchor.secondaryYaw
                            } else {
                                bot.campLookYaw = atan2(-bot.position.x, -bot.position.z)
                                bot.campSecondaryYaw = bot.campLookYaw + 0.55f
                            }
                            if (difficulty >= BotDifficulty.NORMAL) {
                                bot.crouchTimer = max(bot.crouchTimer, bot.camperSpotTimer * 0.72f)
                            }
                        } else if (bot.camperSpotTimer > 0f) {
                            moving = false
                            // Watch real tactical sightlines smoothly instead of spinning randomly
                            val sweepT = (sin(bot.campSweepPhase * 0.85f) + 1f) * 0.5f
                            val desiredWatchYaw = if (bot.preAimPos != null && difficulty >= BotDifficulty.HARD) {
                                atan2(bot.preAimPos!!.x - bot.position.x, bot.preAimPos!!.z - bot.position.z)
                            } else {
                                Math3D.lerpAngle(bot.campLookYaw, bot.campSecondaryYaw, sweepT)
                            }
                            bot.yaw = Math3D.lerpAngle(bot.yaw, desiredWatchYaw, min(1f, dt * diffCfg.turnSpeed * 0.48f))
                            if (difficulty >= BotDifficulty.HARD && (bot.campSweepPhase % 3.2f) < 0.25f) {
                                // Occasional crouch-peek check behind cover
                                bot.crouchTimer = max(bot.crouchTimer, 1.4f)
                            }
                        } else {
                            if (bot.alertTimer > 0f && bot.lastKnownEnemyPos != null && goal === bot.lastKnownEnemyPos) {
                                bot.alertTimer = 0f
                                bot.lastKnownEnemyPos = null
                            }
                            bot.targetWaypoint = pickSmartWaypoint(bot, map)
                        }
                    }
                } else {
                    val dirX = dx / dist
                    val dirZ = dz / dist
                    val (sx, sz) = steerAroundObstacles(bot.position, dirX, dirZ, map.colliders)

                    // Pre-aim known ambush/last-known angle on Hard/Veteran while approaching cautiously
                    val lookTarget = when {
                        cautiousPreAim && difficulty >= BotDifficulty.NORMAL && bot.preAimPos != null -> bot.preAimPos
                        bot.alertTimer > 0f && bot.lastKnownEnemyPos != null && dist < 12f -> bot.lastKnownEnemyPos
                        else -> null
                    }
                    val desiredYaw = if (lookTarget != null && difficulty >= BotDifficulty.HARD) {
                        atan2(lookTarget.x - bot.position.x, lookTarget.z - bot.position.z)
                    } else {
                        atan2(sx, sz)
                    }
                    bot.yaw = Math3D.lerpAngle(bot.yaw, desiredYaw, min(1f, dt * diffCfg.turnSpeed * 0.78f))

                    // Hard/Veteran slide-peek or crouch-peek when crossing into a known trap line-of-sight
                    if (cautiousPreAim && activeThreat != null && difficulty >= BotDifficulty.HARD && dist < 11f) {
                        if (difficulty == BotDifficulty.VETERAN && bot.slideCooldown <= 0f && rng.nextFloat() < 0.25f * dt * 2f) {
                            startTacticalSlide(bot, activeThreat.attackerPos)
                        } else if (bot.crouchTimer <= 0f && rng.nextFloat() < 0.45f * dt * 2f) {
                            bot.crouchTimer = 0.75f
                        }
                    }

                    val baseSpeed = when {
                        bot.takingCoverTimer > 0f -> 5.6f
                        cautiousPreAim && difficulty >= BotDifficulty.HARD -> 3.65f
                        aiObjective != null -> 5.2f
                        bot.alertTimer > 0f -> 5.0f
                        else -> 4.4f
                    }
                    val speed = baseSpeed * wepMoveMult * diffCfg.moveSpeedMult
                    bot.position.x += sx * speed * dt
                    bot.position.z += sz * speed * dt
                    moving = true
                }

                bot.stuckTimer += dt
                if (bot.stuckTimer >= 0.85f) {
                    val movedSq = bot.position.distanceToSquared(bot.lastCheckPos)
                    if (movedSq < 0.25f && moving) {
                        bot.targetWaypoint = pickSmartWaypoint(bot, map)
                        bot.alertTimer = 0f
                        bot.lastKnownEnemyPos = null
                        bot.counterFlankTarget = null
                        bot.strafeDir *= -1f
                    }
                    bot.lastCheckPos.copyFrom(bot.position)
                    bot.stuckTimer = 0f
                }
            }

            // World Collision & Ground Height
            val bodyH = if (sliding) 1.05f else if (bot.crouchTimer > 0f) 1.32f else 1.8f
            val groundY = Math3D.resolveCircleMovement(bot.position, 0.45f, bodyH, map.colliders, map.worldBounds)
            bot.position.y = groundY

            if (dt > 0.001f) {
                val vx = (bot.position.x - bot.prevPosition.x) / dt
                val vz = (bot.position.z - bot.prevPosition.z) / dt
                bot.velocity.x = Math3D.damp(bot.velocity.x, vx, 10f, dt)
                bot.velocity.z = Math3D.damp(bot.velocity.z, vz, 10f, dt)
            }

            bot.badgeVisible = if ((mode == GameMode.TDM || mode == GameMode.KNIVES) && bot.team == playerTeam) {
                true
            } else {
                bot.position.distanceTo(playerEyePos) < 58f
            }

            val targetCrouch = if (bot.crouchTimer > 0f && !sliding) 1f else 0f
            bot.crouchAmount = Math3D.damp(bot.crouchAmount, targetCrouch, 12f, dt)

            val speedScale = if (bot.takingCoverTimer > 0f) 1.25f else if (hasTarget) 0.94f else 1.06f
            bot.walkWeight = Math3D.damp(bot.walkWeight, if (moving && !sliding) 1f else 0f, 12f, dt)
            if (bot.walkWeight > 0.01f && !sliding) {
                bot.walkPhase += dt * 10.2f * speedScale
            }
        }
    }

    private fun fireBotPhysicalShot(
        bot: BotAgent,
        map: MapBuildResult,
        bestDist: Float,
        bestTargetIsPlayer: Boolean,
        bestTargetBot: BotAgent?,
        targetExposedHeadOnly: Boolean,
        playerBasePos: Vec3,
        playerEyePos: Vec3,
        playerEyeHeight: Float,
        playerYaw: Float,
        vfx: VFXManager,
        sound: SoundEngine,
        onDamagePlayer: (Float, BotAgent, Boolean) -> Unit,
        onBotKilledBot: (BotAgent, BotAgent, Boolean) -> Unit
    ) {
        val diffCfg = GameConstants.BOT_DIFFICULTY_CONFIGS.getValue(difficulty)
        val wepCfg = GameConstants.WEAPONS.getValue(bot.weapon)
        val interval = when (bot.weapon) {
            WeaponId.AWP -> 1.48f
            WeaponId.SHOTGUN -> 0.92f
            WeaponId.DEAGLE -> 0.46f
            WeaponId.P90 -> 0.10f
            WeaponId.MP5 -> 0.12f
            WeaponId.AK47, WeaponId.AK47_MYTHIC -> 0.22f
            WeaponId.M4A1 -> 0.19f
        }
        bot.fireCooldown = interval + rng.nextFloat() * 0.08f
        bot.ammoInMag -= 1
        bot.burstRemaining -= 1
        if (bot.burstRemaining <= 0 && bot.weapon != WeaponId.AWP && bot.weapon != WeaponId.SHOTGUN && bot.weapon != WeaponId.DEAGLE) {
            bot.burstPauseTimer = 0.26f + (1f - diffCfg.hitAccuracyMult * 0.4f) * 0.25f
        }

        bot.flashTimer = 0.05f
        val barrelLocalX = -0.08f
        val barrelLocalY = if (bot.slideTimer > 0f) 0.86f else (1.29f - bot.crouchAmount * 0.26f)
        val barrelLocalZ = 0.90f
        muzzleWorld.set(
            bot.position.x + barrelLocalX * cos(bot.yaw) + barrelLocalZ * sin(bot.yaw),
            bot.position.y + barrelLocalY,
            bot.position.z - barrelLocalX * sin(bot.yaw) + barrelLocalZ * cos(bot.yaw)
        )

        // Aim at exposed head if target is head-glitching behind cover, otherwise upper chest
        val aimY = if (bestTargetIsPlayer) {
            if (targetExposedHeadOnly) {
                playerEyePos.y - 0.01f
            } else {
                playerBasePos.y + max(0.32f, playerEyeHeight * 0.78f)
            }
        } else {
            val b2 = bestTargetBot!!
            if (targetExposedHeadOnly) {
                computeBotHeadCenterY(b2)
            } else {
                computeBotChestY(b2)
            }
        }

        // Base vector from muzzle to aimed point on target
        tmpFwd.set(leadPos.x - muzzleWorld.x, aimY - muzzleWorld.y, leadPos.z - muzzleWorld.z)
        val dirLen = max(1e-4f, tmpFwd.length())
        tmpFwd.x /= dirLen; tmpFwd.y /= dirLen; tmpFwd.z /= dirLen

        // Orthonormal basis around aim ray for physical angular spread
        tmpRight.set(tmpFwd.z, 0f, -tmpFwd.x)
        if (tmpRight.lengthSq() < 1e-4f) tmpRight.set(1f, 0f, 0f) else tmpRight.normalize()
        // up = right x fwd
        tmpUp.set(
            tmpRight.y * tmpFwd.z - tmpRight.z * tmpFwd.y,
            tmpRight.z * tmpFwd.x - tmpRight.x * tmpFwd.z,
            tmpRight.x * tmpFwd.y - tmpRight.y * tmpFwd.x
        ).normalize()

        // Physical angular spread in radians (scaled by difficulty & weapon)
        val weaponSpreadRad = when (bot.weapon) {
            WeaponId.AWP -> 0.012f
            WeaponId.DEAGLE -> 0.020f
            WeaponId.M4A1 -> 0.024f
            WeaponId.AK47, WeaponId.AK47_MYTHIC -> 0.028f
            WeaponId.MP5, WeaponId.P90 -> 0.032f
            WeaponId.SHOTGUN -> 0.068f
        }
        val crouchStability = if (bot.crouchAmount > 0.5f) 0.76f else 1.0f
        val angularSpread = weaponSpreadRad * diffCfg.aimSpreadMult * crouchStability
        val pelletCount = if (bot.weapon == WeaponId.SHOTGUN) 5 else 1

        val distToPlayer = bot.position.distanceTo(playerEyePos)
        if (distToPlayer < 36f) {
            vfx.spawnMuzzleFlash(muzzleWorld, tmpFwd, mythic = false)
        }
        sound.playBotShot(bot.weapon, distToPlayer)

        val baseDmgPerHit = when (bot.weapon) {
            WeaponId.AWP -> 36f
            WeaponId.SHOTGUN -> if (bestDist < 12f) 9f else 3f
            WeaponId.DEAGLE -> 20f
            WeaponId.AK47, WeaponId.AK47_MYTHIC -> 14f
            WeaponId.M4A1 -> 12f
            WeaponId.MP5, WeaponId.P90 -> 9f
        }

        var playerTotalDmg = 0f
        var playerAnyHead = false
        var botTotalDmg = 0f
        var botAnyHead = false

        for (p in 0 until pelletCount) {
            val spreadX = (rng.nextFloat() - 0.5f) * 2f * angularSpread
            val spreadY = (rng.nextFloat() - 0.5f) * 2f * angularSpread
            rayDir.set(
                tmpFwd.x + tmpRight.x * spreadX + tmpUp.x * spreadY,
                tmpFwd.y + tmpRight.y * spreadX + tmpUp.y * spreadY,
                tmpFwd.z + tmpRight.z * spreadX + tmpUp.z * spreadY
            ).normalize()

            // Check exact world obstacle occlusion FIRST (cylinder barrels, vehicle OBBs, walls)
            val hitMapDist = Math3D.raycastWorld(
                muzzleWorld.x, muzzleWorld.y, muzzleWorld.z,
                rayDir.x, rayDir.y, rayDir.z,
                0.05f, wepCfg.range,
                map.colliders,
                tmpHitNormal
            )
            val effectiveMaxDist = if (hitMapDist > 0f) hitMapDist else wepCfg.range

            if (bestTargetIsPlayer) {
                val playerHit = raycastPlayerHitbox(
                    muzzleWorld.x, muzzleWorld.y, muzzleWorld.z,
                    rayDir.x, rayDir.y, rayDir.z,
                    0.05f, effectiveMaxDist,
                    playerBasePos, playerEyeHeight, playerYaw
                )
                if (playerHit != null) {
                    val (pDist, isHead) = playerHit
                    shotEnd.set(
                        muzzleWorld.x + rayDir.x * pDist,
                        muzzleWorld.y + rayDir.y * pDist,
                        muzzleWorld.z + rayDir.z * pDist
                    )
                    if (p == 0 || p % 2 == 0) {
                        vfx.spawnTracer(muzzleWorld, shotEnd, TracerStyle.ENEMY)
                    }
                    playerTotalDmg += baseDmgPerHit * (if (isHead) 1.35f else 1f)
                    if (isHead) playerAnyHead = true
                } else if (hitMapDist > 0f) {
                    shotEnd.set(
                        muzzleWorld.x + rayDir.x * hitMapDist,
                        muzzleWorld.y + rayDir.y * hitMapDist,
                        muzzleWorld.z + rayDir.z * hitMapDist
                    )
                    if (p == 0 || p % 2 == 0) {
                        vfx.spawnTracer(muzzleWorld, shotEnd, TracerStyle.ENEMY)
                    }
                    if (p == 0 && distToPlayer < 32f) {
                        vfx.spawnImpact(shotEnd, tmpHitNormal, isBodyHit = false)
                    }
                } else {
                    shotEnd.set(
                        muzzleWorld.x + rayDir.x * 50f,
                        muzzleWorld.y + rayDir.y * 50f,
                        muzzleWorld.z + rayDir.z * 50f
                    )
                    if (p == 0) vfx.spawnTracer(muzzleWorld, shotEnd, TracerStyle.ENEMY)
                }
            } else if (bestTargetBot != null) {
                val bHit = raycastSingleBot(
                    bestTargetBot,
                    muzzleWorld.x, muzzleWorld.y, muzzleWorld.z,
                    rayDir.x, rayDir.y, rayDir.z,
                    0.05f, effectiveMaxDist
                )
                if (bHit != null) {
                    if (p == 0 || p % 2 == 0) {
                        vfx.spawnTracer(muzzleWorld, bHit.point, TracerStyle.ENEMY)
                    }
                    if (p == 0 && distToPlayer < 32f) {
                        vfx.spawnImpact(bHit.point, bHit.normal, isBodyHit = true)
                    }
                    botTotalDmg += baseDmgPerHit * (if (bHit.isHeadshot) 1.45f else 1f)
                    if (bHit.isHeadshot) botAnyHead = true
                } else if (hitMapDist > 0f) {
                    shotEnd.set(
                        muzzleWorld.x + rayDir.x * hitMapDist,
                        muzzleWorld.y + rayDir.y * hitMapDist,
                        muzzleWorld.z + rayDir.z * hitMapDist
                    )
                    if (p == 0) {
                        vfx.spawnTracer(muzzleWorld, shotEnd, TracerStyle.ENEMY)
                        if (distToPlayer < 32f) vfx.spawnImpact(shotEnd, tmpHitNormal, isBodyHit = false)
                    }
                } else {
                    shotEnd.set(
                        muzzleWorld.x + rayDir.x * 50f,
                        muzzleWorld.y + rayDir.y * 50f,
                        muzzleWorld.z + rayDir.z * 50f
                    )
                    if (p == 0) vfx.spawnTracer(muzzleWorld, shotEnd, TracerStyle.ENEMY)
                }
            }
        }

        if (playerTotalDmg > 0f) {
            onDamagePlayer(playerTotalDmg, bot, playerAnyHead)
        } else if (botTotalDmg > 0f && bestTargetBot != null && bestTargetBot.alive) {
            val killed = damageBot(bestTargetBot, botTotalDmg, bot.position, attackerId = bot.id)
            if (killed) {
                bot.kills += 1
                if (bot.camperSpotTimer > 0f) {
                    bot.campKillsHere += 1
                    val relocateCap = if (difficulty == BotDifficulty.VETERAN) 1 else 2
                    if (bot.campKillsHere >= relocateCap) {
                        bot.camperSpotTimer = 0f
                        bot.campKillsHere = 0
                        bot.targetWaypoint = pickSmartWaypoint(bot, map)
                    }
                }
                sound.playDeathGroan(bestTargetBot.position.distanceTo(playerEyePos))
                onBotKilledBot(bot, bestTargetBot, botAnyHead)
            }
        }
    }

    private fun shouldStartCamping(bot: BotAgent): Boolean {
        return when (bot.aiRole) {
            BotAiRole.CAMPER -> when (difficulty) {
                BotDifficulty.EASY -> rng.nextFloat() < 0.28f
                BotDifficulty.NORMAL -> rng.nextFloat() < 0.72f
                BotDifficulty.HARD -> rng.nextFloat() < 0.86f
                BotDifficulty.VETERAN -> rng.nextFloat() < 0.92f
            }
            BotAiRole.DEFENDER -> when (difficulty) {
                BotDifficulty.HARD -> rng.nextFloat() < 0.35f
                BotDifficulty.VETERAN -> rng.nextFloat() < 0.45f
                else -> false
            }
            else -> false
        }
    }

    private fun findNearestCampAnchor(pos: Vec3): CampAnchor? {
        var best: CampAnchor? = null
        var bestDist = 4.5f * 4.5f
        for (a in campAnchors) {
            val d = a.pos.distanceToSquared(pos)
            if (d < bestDist) {
                bestDist = d
                best = a
            }
        }
        return best
    }

    private fun findRelevantThreat(bot: BotAgent): ThreatZone? {
        if (difficulty == BotDifficulty.EASY) return null
        if (difficulty == BotDifficulty.NORMAL) {
            val p = bot.personalAmbushPos
            return if (p != null && bot.personalAmbushHits >= 2 && (elapsedClock - bot.personalAmbushTime) < 20f) {
                ThreatZone(p, bot.position, bot.team, "personal", bot.personalAmbushHits, bot.personalAmbushTime)
            } else null
        }

        // Hard & Veteran share team trap awareness
        val minDanger = if (difficulty == BotDifficulty.VETERAN) 1 else 2
        var best: ThreatZone? = null
        var bestScore = -1f
        for (z in threatZones) {
            if (z.threatenedTeam != bot.team) continue
            if (z.dangerCount < minDanger) continue
            val recency = max(0f, 1f - (elapsedClock - z.lastSeenTime) / 35f)
            val score = z.dangerCount * 2.5f + recency * 3f
            if (score > bestScore) {
                bestScore = score
                best = z
            }
        }
        if (best != null) return best

        val p = bot.personalAmbushPos
        return if (p != null && bot.personalAmbushHits >= minDanger && (elapsedClock - bot.personalAmbushTime) < 26f) {
            ThreatZone(p, bot.position, bot.team, "personal", bot.personalAmbushHits, bot.personalAmbushTime)
        } else null
    }

    private fun computeCounterFlankPoint(bot: BotAgent, threat: ThreatZone, map: MapBuildResult): Vec3 {
        val dx = threat.attackerPos.x - bot.position.x
        val dz = threat.attackerPos.z - bot.position.z
        val len = max(1e-4f, hypot(dx, dz))
        val side = if (rng.nextBoolean()) 1f else -1f
        val perpX = (-dz / len) * side
        val perpZ = (dx / len) * side
        val candidate = Vec3(
            Math3D.clamp(threat.attackerPos.x + perpX * 10.5f - (dx / len) * 4f, map.worldBounds.minX + 2.5f, map.worldBounds.maxX - 2.5f),
            0f,
            Math3D.clamp(threat.attackerPos.z + perpZ * 10.5f - (dz / len) * 4f, map.worldBounds.minZ + 2.5f, map.worldBounds.maxZ - 2.5f)
        )
        candidate.y = Math3D.sampleSurfaceHeight(candidate.x, candidate.z, map.colliders, 4f)
        Math3D.resolveCircleMovement(candidate, 0.45f, 1.8f, map.colliders, map.worldBounds)
        return candidate
    }

    private fun angleDiff(a: Float, b: Float): Float {
        var diff = ((b - a + PI.toFloat()) % (2f * PI.toFloat())) - PI.toFloat()
        if (diff < -PI.toFloat()) diff += 2f * PI.toFloat()
        return diff
    }

    private fun startTacticalSlide(bot: BotAgent, threatPos: Vec3) {
        val toThreatX = threatPos.x - bot.position.x
        val toThreatZ = threatPos.z - bot.position.z
        val len = max(1e-4f, hypot(toThreatX, toThreatZ))
        val perpX = -toThreatZ / len
        val perpZ = toThreatX / len
        val rushBias = if (bot.holdingMelee || bot.weapon == WeaponId.MP5 || bot.weapon == WeaponId.P90 || bot.weapon == WeaponId.SHOTGUN) 0.45f else -0.15f
        bot.slideDir.set(
            perpX * bot.strafeDir + (toThreatX / len) * rushBias,
            0f,
            perpZ * bot.strafeDir + (toThreatZ / len) * rushBias
        ).normalize()
        bot.slideTimer = 0.48f
        bot.slideCooldown = 2.8f + rng.nextFloat() * 1.4f
        bot.crouchTimer = 0f
    }

    private fun steerAroundObstacles(
        pos: Vec3,
        dirX: Float,
        dirZ: Float,
        colliders: List<ColliderBox>
    ): Pair<Float, Float> {
        val probeDist = 2.2f
        probeFrom.set(pos.x, pos.y + 0.92f, pos.z)
        probeTo.set(pos.x + dirX * probeDist, pos.y + 0.92f, pos.z + dirZ * probeDist)
        if (Math3D.hasLineOfSight(probeFrom, probeTo, colliders)) {
            return dirX to dirZ
        }
        val angles = floatArrayOf(0.74f, -0.74f, 1.38f, -1.38f)
        for (ang in angles) {
            val c = cos(ang)
            val s = sin(ang)
            val rx = dirX * c - dirZ * s
            val rz = dirX * s + dirZ * c
            probeTo.set(pos.x + rx * probeDist, pos.y + 0.92f, pos.z + rz * probeDist)
            if (Math3D.hasLineOfSight(probeFrom, probeTo, colliders)) {
                return rx to rz
            }
        }
        return -dirZ to dirX
    }

    private fun pickSmartWaypoint(bot: BotAgent, map: MapBuildResult): Vec3 {
        val threat = findRelevantThreat(bot)

        // Campers & Hard/Veteran Defenders pick scored CampAnchors that avoid known traps
        if ((bot.aiRole == BotAiRole.CAMPER || (difficulty >= BotDifficulty.HARD && bot.aiRole == BotAiRole.DEFENDER)) &&
            campAnchors.isNotEmpty() &&
            rng.nextFloat() < (if (bot.aiRole == BotAiRole.CAMPER) 0.80f else 0.45f)
        ) {
            var bestAnchor: CampAnchor? = null
            var bestScore = Float.NEGATIVE_INFINITY
            val prefersLong = bot.weapon == WeaponId.AWP || bot.weapon == WeaponId.AK47 || bot.weapon == WeaponId.M4A1 || bot.weapon == WeaponId.AK47_MYTHIC

            for (a in campAnchors) {
                if (a.pos.distanceToSquared(bot.position) < 6f) continue
                var score = a.sightScore + rng.nextFloat() * 2.5f
                if (prefersLong && (a.avgSightRange > 14f || a.isElevated)) score += 3.0f
                if (!prefersLong && a.avgSightRange < 15f) score += 2.2f
                if (a.hasNearbyCover) score += 1.8f

                if (threat != null) {
                    val attackerEye = Vec3(threat.attackerPos.x, threat.attackerPos.y + 1.4f, threat.attackerPos.z)
                    val anchorEye = Vec3(a.pos.x, a.pos.y + 1.3f, a.pos.z)
                    if (Math3D.hasLineOfSight(anchorEye, attackerEye, map.colliders) && a.pos.distanceTo(threat.victimPos) < 8f) {
                        score -= 12f // Don't camp in a spot that just got farmed!
                    }
                }
                if (score > bestScore) {
                    bestScore = score
                    bestAnchor = a
                }
            }
            if (bestAnchor != null) {
                return bestAnchor.pos.clone()
            }
        }

        val candidates = map.waypoints.filter { it.distanceToSquared(bot.position) > 9f }
        val pool = if (candidates.isNotEmpty()) candidates else map.waypoints

        if (threat == null || difficulty == BotDifficulty.EASY) {
            return pool[rng.nextInt(pool.size)].clone()
        }

        // Hard/Veteran/Normal avoid repeatedly walking into known ambush killzones
        var chosen = pool[0]
        var bestScore = Float.NEGATIVE_INFINITY
        val attackerEye = Vec3(threat.attackerPos.x, threat.attackerPos.y + 1.45f, threat.attackerPos.z)
        for (wp in pool) {
            var score = rng.nextFloat() * 6f
            val distToKillzone = wp.distanceTo(threat.victimPos)
            if (distToKillzone < 8f) {
                val wpEye = Vec3(wp.x, wp.y + 1.45f, wp.z)
                if (Math3D.hasLineOfSight(wpEye, attackerEye, map.colliders)) {
                    score -= (if (difficulty == BotDifficulty.NORMAL) 7f else 18f)
                }
            }
            if (score > bestScore) {
                bestScore = score
                chosen = wp
            }
        }
        return chosen.clone()
    }

    private fun pickTacticalCoverPoint(bot: BotAgent, map: MapBuildResult, threatPos: Vec3): Vec3 {
        val coverPoints = map.coverPoints
        var best = coverPoints[0]
        var bestScore = Float.POSITIVE_INFINITY
        val threatEye = Vec3(threatPos.x, threatPos.y + 1.4f, threatPos.z)
        val coverEye = Vec3()

        for (i in coverPoints.indices) {
            val c = coverPoints[i]
            var score = bot.position.distanceTo(c) - threatPos.distanceTo(c) * 0.45f
            if (difficulty != BotDifficulty.EASY) {
                coverEye.set(c.x, c.y + 1.15f, c.z)
                val breaksLos = !Math3D.hasLineOfSight(coverEye, threatEye, map.colliders)
                if (breaksLos) score -= 14f // Strongly prefer actual physical cover!
            }
            if (score < bestScore) {
                bestScore = score
                best = c
            }
        }
        return best
    }

    private fun respawnBot(bot: BotAgent, map: MapBuildResult, playerPos: Vec3, mode: GameMode) {
        val pool = when (bot.team) {
            Team.BLUE -> map.blueSpawns
            Team.RED -> map.redSpawns
            Team.FFA -> map.ffaSpawns
        }
        var chosen = pool[0]
        var bestDist = -1f
        for (s in pool) {
            val d = s.distanceToSquared(playerPos)
            if (d > bestDist) {
                bestDist = d
                chosen = s
            }
        }
        bot.position.copyFrom(chosen)
        bot.position.x += (rng.nextFloat() - 0.5f) * 1.1f
        bot.position.z += (rng.nextFloat() - 0.5f) * 1.1f
        val groundY = Math3D.resolveCircleMovement(bot.position, 0.45f, 1.8f, map.colliders, map.worldBounds)
        bot.position.y = groundY

        bot.prevPosition.copyFrom(bot.position)
        bot.velocity.set(0f, 0f, 0f)
        bot.lastCheckPos.copyFrom(bot.position)
        bot.health = bot.maxHealth
        bot.ammoInMag = GameConstants.WEAPONS.getValue(bot.weapon).magSize
        bot.reloadTimer = 0f
        bot.holdingMelee = mode == GameMode.KNIVES
        bot.meleeSwingTimer = 0f
        bot.alive = true
        bot.takingCoverTimer = 0f
        bot.camperSpotTimer = 0f
        bot.campKillsHere = 0
        bot.counterFlankTarget = null
        bot.counterFlankTimer = 0f
        bot.preAimPos = null
        bot.alertTimer = 0f
        bot.lastKnownEnemyPos = null
        bot.crouchAmount = 0f
        bot.crouchTimer = 0f
        bot.slideTimer = 0f
        bot.slideCooldown = 0f
        bot.stuckTimer = 0f
        bot.deathElapsed = 0f
        bot.deathStyle = BotDeathStyle.NORMAL
        bot.crystalStage = 0
        bot.walkWeight = 0f
        bot.targetWaypoint = pickSmartWaypoint(bot, map)
        bot.badgeRevision++
    }

    fun clear() {
        bots.clear()
        threatZones.clear()
        campAnchors.clear()
    }
}
