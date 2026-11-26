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
    val bots = ArrayList<BotAgent>()
    private var difficulty: BotDifficulty = BotDifficulty.NORMAL
    private val rng = Random(System.nanoTime())

    private val eyePos = Vec3()
    private val targetEye = Vec3()
    private val probeFrom = Vec3()
    private val probeTo = Vec3()
    private val muzzleWorld = Vec3()
    private val shotEnd = Vec3()
    private val leadPos = Vec3()
    private val flankGoal = Vec3()
    private val tmpNormal = Vec3()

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
            spawn.x += (rng.nextFloat() - 0.5f) * 1.4f
            spawn.z += (rng.nextFloat() - 0.5f) * 1.4f

            val role = if (isKnifeMode) {
                if (idx % 2 == 0) BotAiRole.RUSHER else BotAiRole.FLANKER
            } else {
                roles[idx % roles.size]
            }
            val wp = if (role == BotAiRole.CAMPER && map.coverPoints.isNotEmpty()) {
                map.coverPoints[idx % map.coverPoints.size].clone()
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
                    yaw = if (cfg.team == Team.BLUE) -PI.toFloat() / 2f else PI.toFloat() / 2f,
                    weapon = cfg.weapon,
                    meleeId = cfg.meleeId,
                    holdingMelee = isKnifeMode,
                    ammoInMag = GameConstants.WEAPONS.getValue(cfg.weapon).magSize,
                    targetWaypoint = wp,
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

    fun notifyBotDamaged(bot: BotAgent, attackerPos: Vec3) {
        if (!bot.alive) return
        val diffCfg = GameConstants.BOT_DIFFICULTY_CONFIGS.getValue(difficulty)
        bot.lastKnownEnemyPos = attackerPos.clone()
        bot.alertTimer = diffCfg.memoryDuration
        bot.camperSpotTimer = 0f
        bot.reactionTimer = min(bot.reactionTimer, diffCfg.reactionTime * 0.5f)

        if (bot.slideTimer <= 0f && bot.slideCooldown <= 0f && rng.nextFloat() < diffCfg.slideChance) {
            startTacticalSlide(bot, attackerPos)
        } else if (rng.nextFloat() < diffCfg.crouchPeekChance) {
            bot.crouchTimer = 0.8f + rng.nextFloat() * 0.7f
        }

        val coverThreshold = if (bot.aiRole == BotAiRole.DEFENDER) 62f else 42f
        if (bot.health < coverThreshold && rng.nextFloat() < diffCfg.evadeChance) {
            bot.takingCoverTimer = 1.9f + rng.nextFloat() * 0.9f
        }
    }

    fun damageBot(
        bot: BotAgent,
        amount: Float,
        attackerPos: Vec3? = null,
        deathStyle: BotDeathStyle = BotDeathStyle.NORMAL
    ): Boolean {
        if (!bot.alive) return false
        bot.health = max(0f, bot.health - amount)
        bot.badgeRevision++

        if (bot.health > 0f) {
            if (attackerPos != null) {
                notifyBotDamaged(bot, attackerPos)
            } else if (bot.health < 45f) {
                bot.takingCoverTimer = 2.1f
            }
            return false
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
        return true
    }

    /**
     * Exact raycast against live bot head & body hitboxes transformed into each bot's facing frame.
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

            // Quick broadphase sphere check (center at +0.9m, radius 1.4m)
            val bx = bot.position.x - ox
            val by = (bot.position.y + 0.95f) - oy
            val bz = bot.position.z - oz
            val proj = bx * dx + by * dy + bz * dz
            if (proj < -1.2f || proj > closestDist + 1.2f) continue

            // Transform ray into bot's local Y-rotated frame
            val cosY = cos(-bot.yaw)
            val sinY = sin(-bot.yaw)
            val relOx = ox - bot.position.x
            val relOy = oy - bot.position.y
            val relOz = oz - bot.position.z
            val lox = relOx * cosY + relOz * sinY
            val loz = -relOx * sinY + relOz * cosY
            val ldx = dx * cosY + dz * sinY
            val ldz = -dx * sinY + dz * cosY

            val dropY = when {
                bot.slideTimer > 0f -> 0.42f
                bot.crouchAmount > 0.1f -> bot.crouchAmount * 0.28f
                else -> 0f
            }

            // Head hitbox
            val headMinY = 1.46f - dropY
            val headMaxY = 1.82f - dropY
            val headDist = Math3D.raycastAABB(
                lox, relOy, loz,
                ldx, dy, ldz,
                minDist, closestDist,
                -0.17f, 0.17f, headMinY, headMaxY, -0.17f, 0.17f,
                tmpNormal
            )
            if (headDist in minDist..closestDist) {
                closestDist = headDist
                best = BotHitTestResult(
                    bot = bot,
                    distance = headDist,
                    isHeadshot = true,
                    point = Vec3(ox + dx * headDist, oy + dy * headDist, oz + dz * headDist),
                    normal = tmpNormal.clone()
                )
            }

            // Torso & legs hitbox
            val bodyMaxY = 1.47f - dropY
            val bodyDist = Math3D.raycastAABB(
                lox, relOy, loz,
                ldx, dy, ldz,
                minDist, closestDist,
                -0.28f, 0.28f, 0.0f, bodyMaxY, -0.22f, 0.22f,
                tmpNormal
            )
            if (bodyDist in minDist..closestDist) {
                closestDist = bodyDist
                best = BotHitTestResult(
                    bot = bot,
                    distance = bodyDist,
                    isHeadshot = false,
                    point = Vec3(ox + dx * bodyDist, oy + dy * bodyDist, oz + dz * bodyDist),
                    normal = tmpNormal.clone()
                )
            }
        }
        return best
    }

    fun update(
        dt: Float,
        map: MapBuildResult,
        playerEyePos: Vec3,
        playerVelocity: Vec3,
        playerAlive: Boolean,
        playerTeam: Team,
        mode: GameMode,
        playerLoadout: Pair<WeaponId, WeaponId>,
        supplyDrops: SupplyDropManager,
        vfx: VFXManager,
        sound: SoundEngine,
        onDamagePlayer: (Float, BotAgent) -> Unit,
        onBotKilledBot: (BotAgent, BotAgent) -> Unit
    ) {
        elapsedClock += dt
        val diffCfg = GameConstants.BOT_DIFFICULTY_CONFIGS.getValue(difficulty)
        val isKnifeMode = mode == GameMode.KNIVES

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
            if (bot.camperSpotTimer > 0f) bot.camperSpotTimer -= dt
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

            // 1. Target Acquisition
            eyePos.set(bot.position.x, bot.position.y + 1.52f, bot.position.z)
            var bestTargetIsPlayer = false
            var bestTargetBot: BotAgent? = null
            var bestScore = Float.POSITIVE_INFINITY
            var bestDist = diffCfg.visionRange

            val playerIsEnemy = mode == GameMode.DEATHMATCH || playerTeam != bot.team
            if (playerAlive && playerIsEnemy) {
                val d = eyePos.distanceTo(playerEyePos)
                if (d < diffCfg.visionRange) {
                    targetEye.set(playerEyePos.x, playerEyePos.y - 0.14f, playerEyePos.z)
                    if (Math3D.hasLineOfSight(eyePos, targetEye, map.colliders)) {
                        val score = d * 0.92f
                        if (score < bestScore) {
                            bestScore = score
                            bestDist = d
                            bestTargetIsPlayer = true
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
                    targetEye.set(other.position.x, other.position.y + 1.38f, other.position.z)
                    if (Math3D.hasLineOfSight(eyePos, targetEye, map.colliders)) {
                        if (d < bestScore) {
                            bestScore = d
                            bestDist = d
                            bestTargetIsPlayer = false
                            bestTargetBot = other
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
                bot.camperSpotTimer = 0f

                if (bot.holdingMelee) {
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
                                onDamagePlayer(meleeDmg, bot)
                            } else if (bestTargetBot != null) {
                                val killed = damageBot(bestTargetBot, meleeDmg, bot.position)
                                if (distToPlayer < 22f) sound.playMeleeHit(bot.meleeId, "flesh")
                                if (killed) {
                                    bot.kills += 1
                                    sound.playDeathGroan(bestTargetBot.position.distanceTo(playerEyePos))
                                    onBotKilledBot(bot, bestTargetBot)
                                }
                            }
                        }
                    }
                } else {
                    val leadTime = (bestDist / 52f) * diffCfg.leadTarget
                    leadPos.set(
                        targetPos.x + targetVel.x * leadTime,
                        targetPos.y,
                        targetPos.z + targetVel.z * leadTime
                    )
                    val desiredYaw = atan2(leadPos.x - bot.position.x, leadPos.z - bot.position.z)
                    bot.yaw = Math3D.lerpAngle(bot.yaw, desiredYaw, min(1f, dt * diffCfg.turnSpeed))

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
                    val strafeWeight = if (bot.aiRole == BotAiRole.CAMPER) 0.42f else 0.85f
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

                    bot.reactionTimer -= dt
                    if (bot.fireCooldown <= 0f && bot.reactionTimer <= 0f && bot.burstPauseTimer <= 0f && bot.ammoInMag > 0) {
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
                        val barrelLocalY = 1.29f - (if (bot.crouchTimer > 0f) 0.26f else 0f)
                        val barrelLocalZ = 0.90f
                        muzzleWorld.set(
                            bot.position.x + barrelLocalX * cos(bot.yaw) + barrelLocalZ * sin(bot.yaw),
                            bot.position.y + barrelLocalY,
                            bot.position.z - barrelLocalX * sin(bot.yaw) + barrelLocalZ * cos(bot.yaw)
                        )

                        val targetY = if (bestTargetIsPlayer) {
                            playerEyePos.y - 0.18f
                        } else {
                            val b2 = bestTargetBot!!
                            b2.position.y + when {
                                b2.slideTimer > 0f -> 0.65f
                                b2.crouchAmount > 0.4f -> 0.95f
                                else -> 1.32f
                            }
                        }
                        val distFactor = max(0.22f, 1f - bestDist / (diffCfg.visionRange + 8f))
                        val spread = ((1f - distFactor) * 1.15f + 0.14f) * diffCfg.aimSpreadMult
                        shotEnd.set(
                            leadPos.x + (rng.nextFloat() - 0.5f) * spread,
                            targetY + (rng.nextFloat() - 0.5f) * spread,
                            leadPos.z + (rng.nextFloat() - 0.5f) * spread
                        )
                        vfx.spawnTracer(muzzleWorld, shotEnd, TracerStyle.ENEMY)
                        val distToPlayer = bot.position.distanceTo(playerEyePos)
                        if (distToPlayer < 36f) {
                            val flashDir = Vec3(shotEnd.x - muzzleWorld.x, shotEnd.y - muzzleWorld.y, shotEnd.z - muzzleWorld.z).normalize()
                            vfx.spawnMuzzleFlash(muzzleWorld, flashDir, mythic = false)
                        }
                        sound.playBotShot(bot.weapon, distToPlayer)

                        val baseHit = when (bot.weapon) {
                            WeaponId.AWP -> 0.36f
                            WeaponId.SHOTGUN -> if (bestDist < 13f) 0.42f else 0.10f
                            WeaponId.DEAGLE -> 0.30f
                            WeaponId.AK47, WeaponId.AK47_MYTHIC -> 0.30f
                            WeaponId.M4A1 -> 0.32f
                            WeaponId.MP5, WeaponId.P90 -> 0.28f
                        }
                        val hitChance = min(0.82f, baseHit * distFactor * diffCfg.hitAccuracyMult)
                        if (rng.nextFloat() < hitChance) {
                            val dmg = when (bot.weapon) {
                                WeaponId.AWP -> 32f
                                WeaponId.SHOTGUN -> if (bestDist < 11f) 22f else 8f
                                WeaponId.DEAGLE -> 18f
                                WeaponId.AK47, WeaponId.AK47_MYTHIC -> 13f
                                WeaponId.M4A1 -> 11f
                                WeaponId.MP5, WeaponId.P90 -> 8f
                            }
                            if (bestTargetIsPlayer) {
                                onDamagePlayer(dmg, bot)
                            } else if (bestTargetBot != null) {
                                val killed = damageBot(bestTargetBot, dmg, bot.position)
                                if (killed) {
                                    bot.kills += 1
                                    sound.playDeathGroan(bestTargetBot.position.distanceTo(playerEyePos))
                                    onBotKilledBot(bot, bestTargetBot)
                                }
                            }
                        }
                    }
                }
            } else {
                bot.reactionTimer = diffCfg.reactionTime
                val goal: Vec3 = when {
                    aiObjective != null -> aiObjective.position
                    bot.takingCoverTimer > 0f && map.coverPoints.isNotEmpty() ->
                        nearestCoverAwayFromThreat(bot.position, map.coverPoints, bot.lastKnownEnemyPos ?: playerEyePos)
                    bot.alertTimer > 0f && bot.lastKnownEnemyPos != null -> {
                        val lastPos = bot.lastKnownEnemyPos!!
                        if (bot.aiRole == BotAiRole.FLANKER) {
                            val toDx = lastPos.x - bot.position.x
                            val toDz = lastPos.z - bot.position.z
                            val toLen = max(1e-4f, hypot(toDx, toDz))
                            val px = (-toDz / toLen) * bot.strafeDir * 6.5f
                            val pz = (toDx / toLen) * bot.strafeDir * 6.5f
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
                    } else if (bot.aiRole == BotAiRole.CAMPER && bot.camperSpotTimer <= 0f && rng.nextFloat() < 0.7f) {
                        bot.camperSpotTimer = 2.4f + rng.nextFloat() * 2.2f
                        bot.crouchTimer = max(bot.crouchTimer, 2.0f)
                    } else if (bot.camperSpotTimer > 0f) {
                        moving = false
                        bot.yaw += sin(elapsedClock * 1.2f + i) * dt * 0.45f
                    } else {
                        if (bot.alertTimer > 0f && bot.lastKnownEnemyPos != null && goal === bot.lastKnownEnemyPos) {
                            bot.alertTimer = 0f
                            bot.lastKnownEnemyPos = null
                        }
                        bot.targetWaypoint = pickSmartWaypoint(bot, map)
                    }
                } else {
                    val dirX = dx / dist
                    val dirZ = dz / dist
                    val (sx, sz) = steerAroundObstacles(bot.position, dirX, dirZ, map.colliders)
                    val desiredYaw = atan2(sx, sz)
                    bot.yaw = Math3D.lerpAngle(bot.yaw, desiredYaw, min(1f, dt * diffCfg.turnSpeed * 0.78f))

                    val baseSpeed = when {
                        bot.takingCoverTimer > 0f -> 5.6f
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
        if (bot.aiRole == BotAiRole.CAMPER && map.coverPoints.isNotEmpty() && rng.nextFloat() < 0.72f) {
            val coverCands = map.coverPoints.filter { it.distanceToSquared(bot.position) > 6f }
            if (coverCands.isNotEmpty()) {
                return coverCands[rng.nextInt(coverCands.size)].clone()
            }
        }
        val candidates = map.waypoints.filter { it.distanceToSquared(bot.position) > 9f }
        val pool = if (candidates.isNotEmpty()) candidates else map.waypoints
        return pool[rng.nextInt(pool.size)].clone()
    }

    private fun nearestCoverAwayFromThreat(from: Vec3, coverPoints: List<Vec3>, threatPos: Vec3): Vec3 {
        var best = coverPoints[0]
        var bestScore = Float.POSITIVE_INFINITY
        for (i in coverPoints.indices) {
            val c = coverPoints[i]
            val score = from.distanceTo(c) - threatPos.distanceTo(c) * 0.45f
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
        bot.position.x += (rng.nextFloat() - 0.5f) * 1.2f
        bot.position.z += (rng.nextFloat() - 0.5f) * 1.2f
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
        bot.badgeRevision++
    }

    fun clear() {
        bots.clear()
    }
}
