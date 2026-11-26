package com.example.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

enum class TracerStyle {
    PLAYER,
    ENEMY,
    MYTHIC
}

enum class ParticleKind {
    CASING,
    SPARK,
    BLOOD,
    SMOKE
}

data class TracerItem(
    var active: Boolean = false,
    var age: Float = 0f,
    var maxAge: Float = 0.08f,
    val start: Vec3 = Vec3(),
    val end: Vec3 = Vec3(),
    var style: TracerStyle = TracerStyle.PLAYER
)

data class ParticleItem(
    var active: Boolean = false,
    var age: Float = 0f,
    var maxAge: Float = 0.6f,
    var gravity: Float = 9.8f,
    var kind: ParticleKind = ParticleKind.SPARK,
    var isMythic: Boolean = false,
    val pos: Vec3 = Vec3(),
    val vel: Vec3 = Vec3(),
    val rot: Vec3 = Vec3(),
    val rotVel: Vec3 = Vec3(),
    var startScale: Float = 1f,
    var endScale: Float = 1f,
    var currentScale: Float = 1f,
    var alpha: Float = 1f,
    var hasBounced: Boolean = false
)

data class MuzzleBlastItem(
    var active: Boolean = false,
    var age: Float = 0f,
    var maxAge: Float = 0.085f,
    var isMythic: Boolean = false,
    val pos: Vec3 = Vec3(),
    val rot: Vec3 = Vec3(),
    var baseScale: Float = 1f,
    var currentScale: Float = 1f,
    var ringScale: Float = 0.6f,
    var alpha: Float = 1f
)

data class DiamondShardItem(
    var active: Boolean = false,
    var age: Float = 0f,
    var maxAge: Float = 1.35f,
    var baseScale: Float = 1f,
    var currentScale: Float = 1f,
    var colorVariant: Int = 0, // 0=cyan, 1=violet, 2=magenta
    var isSpike: Boolean = false,
    var alpha: Float = 0.96f,
    var emissivePulse: Float = 1f,
    val pos: Vec3 = Vec3(),
    val vel: Vec3 = Vec3(),
    val rot: Vec3 = Vec3(),
    val rotVel: Vec3 = Vec3()
)

class VFXManager {
    val tracers = Array(36) { TracerItem() }
    val particles = Array(140) { idx ->
        ParticleItem(
            kind = when {
                idx < 24 -> ParticleKind.CASING
                idx >= 104 -> ParticleKind.SMOKE
                else -> ParticleKind.SPARK
            }
        )
    }
    val blasts = Array(8) { MuzzleBlastItem() }
    val diamondShards = Array(84) { idx ->
        DiamondShardItem(
            colorVariant = idx % 3,
            isSpike = idx % 2 != 0
        )
    }

    private val rng = Random(System.nanoTime())
    private val tmpMid = Vec3()
    private val tmpFwd = Vec3()
    private val tmpUp = Vec3(0f, 1f, 0f)

    fun spawnMuzzleFlash(worldPos: Vec3, dir: Vec3?, mythic: Boolean = false) {
        val slot = blasts.firstOrNull { !it.active } ?: blasts[0]
        slot.active = true
        slot.age = 0f
        slot.maxAge = if (mythic) 0.11f else 0.085f
        slot.isMythic = mythic
        slot.pos.copyFrom(worldPos)
        slot.rot.set(
            rng.nextFloat() * PI.toFloat(),
            rng.nextFloat() * PI.toFloat(),
            rng.nextFloat() * PI.toFloat()
        )
        slot.baseScale = (if (mythic) 1.08f else 0.85f) + rng.nextFloat() * 0.35f
        slot.currentScale = slot.baseScale
        slot.ringScale = 0.6f
        slot.alpha = 1f

        if (dir != null) {
            tmpFwd.copyFrom(dir).normalize()
        } else {
            tmpFwd.set(0f, 0f, -1f)
        }

        spawnBurstSparks(worldPos, tmpFwd, if (mythic) 12 else 10, if (mythic) 7.2f else 6.5f, 0.14f, mythic)
        spawnSmokePuff(worldPos, tmpFwd, 3, 0.35f, 0.55f)
    }

    private fun spawnBurstSparks(
        pos: Vec3,
        normal: Vec3,
        count: Int,
        speed: Float,
        life: Float,
        mythic: Boolean
    ) {
        var spawned = 0
        for (i in particles.indices) {
            if (spawned >= count) break
            val p = particles[i]
            if (p.kind != ParticleKind.SPARK && p.kind != ParticleKind.BLOOD) continue
            if (p.active) continue
            p.kind = ParticleKind.SPARK
            p.isMythic = mythic
            p.active = true
            p.age = 0f
            p.maxAge = life * (0.75f + rng.nextFloat() * 0.5f)
            p.gravity = 9.0f
            p.startScale = 0.85f
            p.endScale = 0.15f
            p.currentScale = 0.9f
            p.alpha = 0.96f
            p.pos.copyFrom(pos)
            p.vel.set(
                normal.x * speed + (rng.nextFloat() - 0.5f) * speed * 0.85f,
                normal.y * speed + (rng.nextFloat() - 0.3f) * speed * 0.85f,
                normal.z * speed + (rng.nextFloat() - 0.5f) * speed * 0.85f
            )
            p.rot.set(rng.nextFloat() * 3f, rng.nextFloat() * 3f, rng.nextFloat() * 3f)
            p.rotVel.set(0f, 0f, 0f)
            spawned++
        }
    }

    private fun spawnSmokePuff(
        pos: Vec3,
        normal: Vec3,
        count: Int,
        startScale: Float,
        endScale: Float
    ) {
        var spawned = 0
        for (i in particles.indices) {
            if (spawned >= count) break
            val p = particles[i]
            if (p.kind != ParticleKind.SMOKE || p.active) continue
            p.active = true
            p.age = 0f
            p.maxAge = 0.38f + rng.nextFloat() * 0.24f
            p.gravity = -1.2f
            p.startScale = startScale
            p.endScale = endScale + rng.nextFloat() * 0.35f
            p.currentScale = startScale
            p.alpha = 0.42f
            val push = 0.08f + rng.nextFloat() * 0.14f
            p.pos.set(pos.x + normal.x * push, pos.y + normal.y * push, pos.z + normal.z * push)
            p.rot.set(0f, 0f, rng.nextFloat() * PI.toFloat() * 2f)
            p.vel.set(
                normal.x * 1.1f + (rng.nextFloat() - 0.5f) * 0.7f,
                0.45f + rng.nextFloat() * 0.6f,
                normal.z * 1.1f + (rng.nextFloat() - 0.5f) * 0.7f
            )
            p.rotVel.set(0f, 0f, (rng.nextFloat() - 0.5f) * 3.0f)
            spawned++
        }
    }

    fun spawnTracer(start: Vec3, end: Vec3, style: TracerStyle) {
        val len = start.distanceTo(end)
        if (len < 0.1f) return
        val slot = tracers.firstOrNull { !it.active } ?: tracers[0]
        slot.active = true
        slot.age = 0f
        slot.maxAge = if (style == TracerStyle.MYTHIC) 0.11f else 0.075f
        slot.start.copyFrom(start)
        slot.end.copyFrom(end)
        slot.style = style
    }

    fun spawnShellCasing(worldPos: Vec3, rightDir: Vec3, upDir: Vec3) {
        val slot = particles.firstOrNull { it.kind == ParticleKind.CASING && !it.active } ?: return
        slot.active = true
        slot.age = 0f
        slot.maxAge = 1.1f
        slot.gravity = 12.5f
        slot.startScale = 1f
        slot.endScale = 1f
        slot.currentScale = 1f
        slot.alpha = 1f
        slot.hasBounced = false
        slot.pos.copyFrom(worldPos)
        slot.rot.set(rng.nextFloat() * 3f, rng.nextFloat() * 3f, rng.nextFloat() * 3f)
        val rSpeed = 1.8f + rng.nextFloat() * 0.9f
        val uSpeed = 1.4f + rng.nextFloat() * 0.6f
        slot.vel.set(
            rightDir.x * rSpeed + upDir.x * uSpeed,
            rightDir.y * rSpeed + upDir.y * uSpeed,
            rightDir.z * rSpeed + upDir.z * uSpeed
        )
        slot.rotVel.set(18f + rng.nextFloat() * 14f, 14f + rng.nextFloat() * 12f, 20f)
    }

    fun spawnImpact(point: Vec3, normal: Vec3, isBodyHit: Boolean, mythic: Boolean = false) {
        if (isBodyHit) {
            var spawned = 0
            for (i in particles.indices) {
                if (spawned >= 8) break
                val p = particles[i]
                if ((p.kind != ParticleKind.SPARK && p.kind != ParticleKind.BLOOD) || p.active) continue
                p.kind = if (mythic) ParticleKind.SPARK else ParticleKind.BLOOD
                p.isMythic = mythic
                p.active = true
                p.age = 0f
                p.maxAge = 0.28f
                p.gravity = 10f
                p.startScale = 1.25f
                p.endScale = 0.4f
                p.currentScale = 1.2f
                p.alpha = 0.92f
                p.pos.copyFrom(point)
                p.vel.set(
                    normal.x * 2.5f + (rng.nextFloat() - 0.5f) * 4.0f,
                    normal.y * 2.5f + rng.nextFloat() * 3.0f,
                    normal.z * 2.5f + (rng.nextFloat() - 0.5f) * 4.0f
                )
                p.rotVel.set(8f, 8f, 8f)
                spawned++
            }
            return
        }

        spawnBurstSparks(point, normal, if (mythic) 11 else 8, 4.4f, 0.24f, mythic)
        spawnSmokePuff(point, normal, 2, 0.55f, 1.35f)
    }

    fun spawnCrystalFreezeBurst(worldPos: Vec3) {
        tmpMid.set(worldPos.x, worldPos.y + 1.05f, worldPos.z)
        spawnBurstSparks(tmpMid, tmpUp, count = 12, speed = 3.8f, life = 0.34f, mythic = true)
    }

    fun spawnCrystalCrackSparks(
        worldPos: Vec3,
        crouchAmount: Float = 0f,
        isSliding: Boolean = false
    ) {
        val coreY = when {
            isSliding -> worldPos.y + 0.68f
            crouchAmount > 0.1f -> worldPos.y + (1.05f - crouchAmount * 0.22f)
            else -> worldPos.y + 1.05f
        }
        tmpMid.set(worldPos.x, coreY, worldPos.z)
        spawnMuzzleFlash(tmpMid, tmpUp, mythic = true)
        spawnBurstSparks(tmpMid, tmpUp, count = 16, speed = 5.2f, life = 0.38f, mythic = true)

        // Launch a few early fracture splinters radially out from the cracking chest/shoulders
        var splinters = 0
        for (i in diamondShards.indices) {
            if (splinters >= 7) break
            val shard = diamondShards[i]
            if (shard.active) continue
            shard.active = true
            shard.age = 0f
            shard.maxAge = 0.68f + rng.nextFloat() * 0.25f
            shard.baseScale = 0.42f + rng.nextFloat() * 0.34f
            shard.currentScale = shard.baseScale
            shard.alpha = 0.96f
            shard.emissivePulse = 2.2f

            val ang = rng.nextFloat() * PI.toFloat() * 2f
            val rOff = 0.18f + rng.nextFloat() * 0.16f
            shard.pos.set(
                worldPos.x + cos(ang) * rOff,
                coreY + (rng.nextFloat() - 0.35f) * 0.55f,
                worldPos.z + sin(ang) * rOff
            )
            shard.rot.set(
                rng.nextFloat() * PI.toFloat() * 2f,
                rng.nextFloat() * PI.toFloat() * 2f,
                rng.nextFloat() * PI.toFloat() * 2f
            )
            val spd = 3.2f + rng.nextFloat() * 2.8f
            shard.vel.set(cos(ang) * spd, 1.2f + rng.nextFloat() * 2.2f, sin(ang) * spd)
            shard.rotVel.set(
                (rng.nextFloat() - 0.5f) * 20f,
                (rng.nextFloat() - 0.5f) * 20f,
                (rng.nextFloat() - 0.5f) * 20f
            )
            splinters++
        }
    }

    fun spawnDiamondShatter(
        worldPos: Vec3,
        crouchAmount: Float = 0f,
        isSliding: Boolean = false
    ) {
        val maxBodyH = when {
            isSliding -> 0.98f
            crouchAmount > 0.1f -> 1.62f - crouchAmount * 0.28f
            else -> 1.62f
        }
        val coreY = worldPos.y + maxBodyH * 0.58f
        tmpMid.set(worldPos.x, coreY, worldPos.z)
        spawnMuzzleFlash(tmpMid, tmpUp, mythic = true)
        spawnBurstSparks(tmpMid, tmpUp, count = 20, speed = 6.4f, life = 0.42f, mythic = true)

        var spawned = 0
        for (i in diamondShards.indices) {
            if (spawned >= 44) break
            val shard = diamondShards[i]
            if (shard.active) continue
            shard.active = true
            shard.age = 0f
            shard.maxAge = 1.25f + rng.nextFloat() * 0.55f
            shard.baseScale = 0.65f + rng.nextFloat() * 0.92f
            shard.currentScale = shard.baseScale
            shard.alpha = 0.98f
            shard.emissivePulse = 2.15f

            val heightFrac = rng.nextFloat()
            val bodyY = worldPos.y + 0.14f + heightFrac * maxBodyH
            val spreadR = if (heightFrac > 0.78f) 0.18f else 0.34f
            val angle = rng.nextFloat() * PI.toFloat() * 2f
            shard.pos.set(
                worldPos.x + cos(angle) * rng.nextFloat() * spreadR,
                bodyY,
                worldPos.z + sin(angle) * rng.nextFloat() * spreadR
            )
            shard.rot.set(
                rng.nextFloat() * PI.toFloat() * 2f,
                rng.nextFloat() * PI.toFloat() * 2f,
                rng.nextFloat() * PI.toFloat() * 2f
            )
            val horizSpeed = 1.4f + rng.nextFloat() * 3.8f
            val upBurst = (0.8f + heightFrac * 2.4f) + rng.nextFloat() * 2.6f
            shard.vel.set(
                cos(angle) * horizSpeed,
                upBurst,
                sin(angle) * horizSpeed
            )
            shard.rotVel.set(
                (rng.nextFloat() - 0.5f) * 18f,
                (rng.nextFloat() - 0.5f) * 18f,
                (rng.nextFloat() - 0.5f) * 18f
            )
            spawned++
        }
    }

    fun update(dt: Float, onCasingBounce: (() -> Unit)? = null) {
        for (i in blasts.indices) {
            val b = blasts[i]
            if (!b.active) continue
            b.age += dt
            if (b.age >= b.maxAge) {
                b.active = false
                continue
            }
            val t = b.age / b.maxAge
            val fade = 1f - t
            b.currentScale = b.baseScale * (1f + t * 0.45f)
            b.ringScale = 0.6f + t * 2.8f
            b.alpha = fade
        }

        for (i in tracers.indices) {
            val t = tracers[i]
            if (!t.active) continue
            t.age += dt
            if (t.age >= t.maxAge) {
                t.active = false
            }
        }

        for (i in particles.indices) {
            val p = particles[i]
            if (!p.active) continue
            p.age += dt
            if (p.age >= p.maxAge) {
                p.active = false
                continue
            }
            val t = p.age / p.maxAge
            p.vel.y -= p.gravity * dt
            p.pos.addScaled(p.vel, dt)

            when (p.kind) {
                ParticleKind.SMOKE -> {
                    p.rot.z += p.rotVel.z * dt
                    p.currentScale = Math3D.lerp(p.startScale, p.endScale, t)
                    p.alpha = (1f - t) * 0.42f
                }
                ParticleKind.SPARK, ParticleKind.BLOOD -> {
                    p.rot.x += p.rotVel.x * dt
                    p.rot.y += p.rotVel.y * dt
                    p.currentScale = Math3D.lerp(p.startScale, p.endScale, t)
                    p.alpha = (1f - t * 0.5f)
                }
                ParticleKind.CASING -> {
                    p.rot.x += p.rotVel.x * dt
                    p.rot.y += p.rotVel.y * dt
                    p.rot.z += p.rotVel.z * dt
                    if (p.pos.y < 0.03f) {
                        p.pos.y = 0.03f
                        if (!p.hasBounced) {
                            p.hasBounced = true
                            onCasingBounce?.invoke()
                        }
                        p.vel.y = abs(p.vel.y) * 0.35f
                        p.vel.x *= 0.6f
                        p.vel.z *= 0.6f
                    }
                }
            }
        }

        for (i in diamondShards.indices) {
            val s = diamondShards[i]
            if (!s.active) continue
            s.age += dt
            if (s.age >= s.maxAge) {
                s.active = false
                continue
            }
            val t = s.age / s.maxAge
            s.vel.y -= 18.5f * dt
            s.pos.addScaled(s.vel, dt)
            s.rot.x += s.rotVel.x * dt
            s.rot.y += s.rotVel.y * dt
            s.rot.z += s.rotVel.z * dt
            if (s.pos.y < 0.06f) {
                s.pos.y = 0.06f
                s.vel.y = abs(s.vel.y) * 0.42f
                s.vel.x *= 0.72f
                s.vel.z *= 0.72f
                s.rotVel.set(s.rotVel.x * 0.75f, s.rotVel.y * 0.75f, s.rotVel.z * 0.75f)
            }
            val fadeOut = if (t > 0.65f) max(0f, 1f - (t - 0.65f) / 0.35f) else 1f
            s.alpha = 0.96f * fadeOut
            s.emissivePulse = (1.65f + sin(s.age * 16f + i) * 0.45f) * fadeOut
            s.currentScale = s.baseScale * (0.25f + 0.75f * fadeOut)
        }
    }

    fun clear() {
        for (b in blasts) b.active = false
        for (t in tracers) t.active = false
        for (p in particles) p.active = false
        for (s in diamondShards) s.active = false
    }
}
