package com.example.engine

import com.example.model.ColliderBox
import com.example.model.WorldBounds
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f) {
    fun set(nx: Float, ny: Float, nz: Float): Vec3 {
        x = nx; y = ny; z = nz
        return this
    }

    fun copyFrom(o: Vec3): Vec3 {
        x = o.x; y = o.y; z = o.z
        return this
    }

    fun clone(): Vec3 = Vec3(x, y, z)

    fun addScaled(dir: Vec3, scale: Float): Vec3 {
        x += dir.x * scale
        y += dir.y * scale
        z += dir.z * scale
        return this
    }

    fun length(): Float = sqrt(x * x + y * y + z * z)
    fun lengthSq(): Float = x * x + y * y + z * z

    fun normalize(): Vec3 {
        val l = length()
        if (l > 1e-6f) {
            x /= l; y /= l; z /= l
        }
        return this
    }

    fun distanceTo(o: Vec3): Float {
        val dx = x - o.x
        val dy = y - o.y
        val dz = z - o.z
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    fun distanceToSquared(o: Vec3): Float {
        val dx = x - o.x
        val dy = y - o.y
        val dz = z - o.z
        return dx * dx + dy * dy + dz * dz
    }
}

object Math3D {
    fun clamp(v: Float, lo: Float, hi: Float): Float = if (v < lo) lo else if (v > hi) hi else v
    fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
    fun damp(a: Float, b: Float, lambda: Float, dt: Float): Float =
        lerp(a, b, 1f - exp(-lambda * dt))

    fun lerpAngle(a: Float, b: Float, t: Float): Float {
        var diff = ((b - a + PI.toFloat()) % (2f * PI.toFloat())) - PI.toFloat()
        if (diff < -PI.toFloat()) diff += 2f * PI.toFloat()
        return a + diff * t
    }

    /**
     * Rotates vector (vx, vy, vz) by Euler YXZ (pitch around X, yaw around Y, roll around Z).
     */
    fun rotateYXZ(vx: Float, vy: Float, vz: Float, pitch: Float, yaw: Float, roll: Float, out: Vec3) {
        // 1. Roll around Z
        val cz = cos(roll); val sz = sin(roll)
        val x1 = vx * cz - vy * sz
        val y1 = vx * sz + vy * cz
        val z1 = vz
        // 2. Pitch around X
        val cx = cos(pitch); val sx = sin(pitch)
        val x2 = x1
        val y2 = y1 * cx - z1 * sx
        val z2 = y1 * sx + z1 * cx
        // 3. Yaw around Y
        val cy = cos(yaw); val sy = sin(yaw)
        out.x = x2 * cy + z2 * sy
        out.y = y2
        out.z = -x2 * sy + z2 * cy
    }

    fun resolveCircleMovement(
        pos: Vec3,
        radius: Float,
        bodyHeight: Float,
        colliders: List<ColliderBox>,
        bounds: WorldBounds
    ): Float {
        var groundY = 0f
        pos.x = clamp(pos.x, bounds.minX + radius, bounds.maxX - radius)
        pos.z = clamp(pos.z, bounds.minZ + radius, bounds.maxZ - radius)
        val stepTolerance = 0.56f

        for (pass in 0 until 2) {
            for (i in colliders.indices) {
                val c = colliders[i]
                if (pos.x + radius <= c.minX || pos.x - radius >= c.maxX) continue
                if (pos.z + radius <= c.minZ || pos.z - radius >= c.maxZ) continue

                if (c.isRamp) {
                    var t = if (c.rampAxis == 'z') {
                        (pos.z - c.minZ) / max(0.001f, c.maxZ - c.minZ)
                    } else {
                        (pos.x - c.minX) / max(0.001f, c.maxX - c.minX)
                    }
                    t = clamp(if (c.rampSlope == 1) t else 1f - t, 0f, 1f)
                    val rampY = c.minY + t * (c.maxY - c.minY)
                    if (pos.y >= rampY - 0.72f && pos.y <= c.maxY + 0.35f) {
                        if (rampY > groundY) groundY = rampY
                        continue
                    }
                    if (!c.hollowUnder && pos.y + bodyHeight > c.minY && pos.y < rampY - 0.72f) {
                        pushOutHorizontal(pos, radius, c)
                    }
                    continue
                }

                if (pos.y >= c.maxY - stepTolerance && pos.y <= c.maxY + 0.35f) {
                    if (c.maxY > groundY) groundY = c.maxY
                    continue
                }

                if (pos.y >= c.maxY || pos.y + bodyHeight <= c.minY) continue
                pushOutHorizontal(pos, radius, c)
            }
        }
        return groundY
    }

    private fun pushOutHorizontal(pos: Vec3, radius: Float, c: ColliderBox) {
        val closestX = clamp(pos.x, c.minX, c.maxX)
        val closestZ = clamp(pos.z, c.minZ, c.maxZ)
        val dx = pos.x - closestX
        val dz = pos.z - closestZ
        val distSq = dx * dx + dz * dz

        if (distSq < radius * radius) {
            if (distSq > 1e-5f) {
                val dist = sqrt(distSq)
                val push = radius - dist
                pos.x += (dx / dist) * push
                pos.z += (dz / dist) * push
            } else {
                val penLeft = abs(pos.x - c.minX)
                val penRight = abs(c.maxX - pos.x)
                val penFront = abs(pos.z - c.minZ)
                val penBack = abs(c.maxZ - pos.z)
                val minPen = min(min(penLeft, penRight), min(penFront, penBack))
                when (minPen) {
                    penLeft -> pos.x = c.minX - radius
                    penRight -> pos.x = c.maxX + radius
                    penFront -> pos.z = c.minZ - radius
                    else -> pos.z = c.maxZ + radius
                }
            }
        }
    }

    fun hasLineOfSight(from: Vec3, to: Vec3, colliders: List<ColliderBox>): Boolean {
        val dx = to.x - from.x
        val dy = to.y - from.y
        val dz = to.z - from.z

        for (i in colliders.indices) {
            val b = colliders[i]
            if (b.isRamp) continue
            var tmin = 0f
            var tmax = 1f

            if (abs(dx) < 1e-6f) {
                if (from.x < b.minX || from.x > b.maxX) continue
            } else {
                val inv = 1f / dx
                var t1 = (b.minX - from.x) * inv
                var t2 = (b.maxX - from.x) * inv
                if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
                tmin = max(tmin, t1)
                tmax = min(tmax, t2)
                if (tmin > tmax) continue
            }

            if (abs(dy) < 1e-6f) {
                if (from.y < b.minY || from.y > b.maxY) continue
            } else {
                val inv = 1f / dy
                var t1 = (b.minY - from.y) * inv
                var t2 = (b.maxY - from.y) * inv
                if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
                tmin = max(tmin, t1)
                tmax = min(tmax, t2)
                if (tmin > tmax) continue
            }

            if (abs(dz) < 1e-6f) {
                if (from.z < b.minZ || from.z > b.maxZ) continue
            } else {
                val inv = 1f / dz
                var t1 = (b.minZ - from.z) * inv
                var t2 = (b.maxZ - from.z) * inv
                if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
                tmin = max(tmin, t1)
                tmax = min(tmax, t2)
                if (tmin > tmax) continue
            }

            if (tmin > 0.01f && tmin < 0.99f) return false
        }
        return true
    }

    /**
     * Ray vs AABB intersection returning hit distance in [minDist, maxDist], or -1f if no hit.
     * Also outputs hit normal into [outNormal] if non-null.
     */
    fun raycastAABB(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        minDist: Float, maxDist: Float,
        minX: Float, maxX: Float,
        minY: Float, maxY: Float,
        minZ: Float, maxZ: Float,
        outNormal: Vec3? = null
    ): Float {
        var tmin = minDist
        var tmax = maxDist
        var hitAxis = 0
        var hitSign = 1f

        // X
        if (abs(dx) < 1e-6f) {
            if (ox < minX || ox > maxX) return -1f
        } else {
            val inv = 1f / dx
            var t1 = (minX - ox) * inv
            var t2 = (maxX - ox) * inv
            var s = -1f
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp; s = 1f }
            if (t1 > tmin) { tmin = t1; hitAxis = 0; hitSign = s }
            tmax = min(tmax, t2)
            if (tmin > tmax) return -1f
        }

        // Y
        if (abs(dy) < 1e-6f) {
            if (oy < minY || oy > maxY) return -1f
        } else {
            val inv = 1f / dy
            var t1 = (minY - oy) * inv
            var t2 = (maxY - oy) * inv
            var s = -1f
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp; s = 1f }
            if (t1 > tmin) { tmin = t1; hitAxis = 1; hitSign = s }
            tmax = min(tmax, t2)
            if (tmin > tmax) return -1f
        }

        // Z
        if (abs(dz) < 1e-6f) {
            if (oz < minZ || oz > maxZ) return -1f
        } else {
            val inv = 1f / dz
            var t1 = (minZ - oz) * inv
            var t2 = (maxZ - oz) * inv
            var s = -1f
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp; s = 1f }
            if (t1 > tmin) { tmin = t1; hitAxis = 2; hitSign = s }
            tmax = min(tmax, t2)
            if (tmin > tmax) return -1f
        }

        if (tmin < minDist || tmin > maxDist) return -1f
        if (outNormal != null) {
            outNormal.set(
                if (hitAxis == 0) hitSign else 0f,
                if (hitAxis == 1) hitSign else 0f,
                if (hitAxis == 2) hitSign else 0f
            )
        }
        return tmin
    }

    fun sampleSurfaceHeight(
        x: Float,
        z: Float,
        colliders: List<ColliderBox>,
        maxCeilingY: Float = 8f
    ): Float {
        var y = 0f
        for (i in colliders.indices) {
            val c = colliders[i]
            if (x < c.minX || x > c.maxX || z < c.minZ || z > c.maxZ) continue
            if (c.isRamp) {
                var t = if (c.rampAxis == 'z') {
                    (z - c.minZ) / max(0.001f, c.maxZ - c.minZ)
                } else {
                    (x - c.minX) / max(0.001f, c.maxX - c.minX)
                }
                t = clamp(if (c.rampSlope == 1) t else 1f - t, 0f, 1f)
                val ry = c.minY + t * (c.maxY - c.minY)
                if (ry <= maxCeilingY && ry > y) y = ry
                continue
            }
            if (c.maxY <= maxCeilingY && c.maxY > y) {
                y = c.maxY
            }
        }
        return y
    }

    fun hasOverheadCoverOrObstacle(
        x: Float,
        z: Float,
        colliders: List<ColliderBox>,
        radius: Float = 1.15f
    ): Boolean {
        for (i in colliders.indices) {
            val c = colliders[i]
            if (x + radius <= c.minX || x - radius >= c.maxX) continue
            if (z + radius <= c.minZ || z - radius >= c.maxZ) continue
            if (c.maxY > 0.65f) return true
        }
        return false
    }
}
