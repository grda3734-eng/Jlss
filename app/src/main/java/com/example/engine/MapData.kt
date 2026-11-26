package com.example.engine

import com.example.model.ColliderBox
import com.example.model.MapId
import com.example.model.WorldBounds
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class MatTag {
    ASPHALT,
    GRASS,
    CURB,
    BLUE_STUCCO,
    YELLOW_STUCCO,
    PLASTER,
    OAK_FLOOR,
    BRICK,
    ROOF,
    WOOD,
    TRIM_WHITE,
    WINDOW,
    BARREL_RED,
    BARREL_BLUE,
    BARREL_HAZARD,
    DOCK_CONCRETE,
    CONTAINER_RED,
    CONTAINER_BLUE,
    CONTAINER_YELLOW,
    CONTAINER_GREEN,
    STEEL,
    TREADPLATE,
    HAZARD,
    CONCRETE_WALL,
    TILE,
    WATER,
    SANDSTONE,
    TERRACOTTA,
    AWNING_BLUE,
    AWNING_RED,
    TARGET_RED,
    NUKETOWN_SIGN,
    BUS_YELLOW,
    CAR_TEAL,
    CAR_RED,
    MILITARY_GREEN,
    TIRE_BLACK,
    GLASS_DARK,
    STRIPE_GOLD,
    CHROME,
    CAR_GRILLE,
    HEADLIGHT,
    TAILLIGHT,
    WHEEL_RIM,
    WOOD_CRATE,
    SANDBAG,
    STONE_PAVING,
    DOOR_WOOD,
    METAL_SHUTTER,
    AC_UNIT,
    CANVAS_OLIVE
}

enum class MapShape {
    BOX,
    WEDGE
}

data class VisualBox(
    val w: Float,
    val h: Float,
    val d: Float,
    val cx: Float,
    val cy: Float,
    val cz: Float,
    val mat: MatTag,
    val rotX: Float = 0f,
    val rotY: Float = 0f,
    val rotZ: Float = 0f,
    val shape: MapShape = MapShape.BOX
)

data class VisualCylinder(
    val radius: Float,
    val height: Float,
    val cx: Float,
    val cy: Float,
    val cz: Float,
    val mat: MatTag,
    val rotX: Float = 0f,
    val rotY: Float = 0f,
    val rotZ: Float = 0f
)

data class MapBuildResult(
    val mapId: MapId,
    val boxes: List<VisualBox>,
    val cylinders: List<VisualCylinder>,
    val colliders: List<ColliderBox>,
    val blueSpawns: List<Vec3>,
    val redSpawns: List<Vec3>,
    val ffaSpawns: List<Vec3>,
    val waypoints: List<Vec3>,
    val coverPoints: List<Vec3>,
    val worldBounds: WorldBounds
)

object MapBuilder {

    private class Builder {
        val boxes = ArrayList<VisualBox>(900)
        val cylinders = ArrayList<VisualCylinder>(256)
        val colliders = ArrayList<ColliderBox>(320)

        fun addBox(
            w: Float, h: Float, d: Float,
            x: Float, yBottom: Float, z: Float,
            mat: MatTag,
            collide: Boolean = true,
            shape: MapShape = MapShape.BOX
        ) {
            boxes.add(VisualBox(w, h, d, x, yBottom + h * 0.5f, z, mat, shape = shape))
            if (collide) {
                colliders.add(
                    ColliderBox(
                        minX = x - w * 0.5f,
                        maxX = x + w * 0.5f,
                        minY = yBottom,
                        maxY = yBottom + h,
                        minZ = z - d * 0.5f,
                        maxZ = z + d * 0.5f
                    )
                )
            }
        }

        fun addRotatedBox(
            w: Float, h: Float, d: Float,
            cx: Float, cy: Float, cz: Float,
            mat: MatTag,
            rotX: Float = 0f, rotY: Float = 0f, rotZ: Float = 0f,
            shape: MapShape = MapShape.BOX
        ) {
            boxes.add(VisualBox(w, h, d, cx, cy, cz, mat, rotX, rotY, rotZ, shape))
        }

        data class OpeningSpec(val start: Float, val end: Float, val bottomY: Float, val topY: Float)

        fun addWallWithOpenings(
            axis: Char,
            fixedCoord: Float,
            spanStart: Float,
            spanEnd: Float,
            yBottom: Float,
            height: Float,
            thickness: Float,
            openings: List<OpeningSpec>,
            mat: MatTag,
            trimMat: MatTag? = null,
            addGlassInWindows: Boolean = false
        ) {
            val sorted = openings.sortedBy { it.start }
            var cursor = spanStart

            fun emitSegment(s0: Float, s1: Float, segY: Float, segH: Float) {
                val len = s1 - s0
                if (len < 0.05f || segH < 0.05f) return
                val mid = (s0 + s1) * 0.5f
                if (axis == 'z') {
                    addBox(thickness, segH, len, fixedCoord, segY, mid, mat, true)
                } else {
                    addBox(len, segH, thickness, mid, segY, fixedCoord, mat, true)
                }
            }

            for (op in sorted) {
                if (op.start > cursor) emitSegment(cursor, op.start, yBottom, height)
                if (op.bottomY > yBottom) emitSegment(op.start, op.end, yBottom, op.bottomY - yBottom)
                val wallTop = yBottom + height
                if (op.topY < wallTop) emitSegment(op.start, op.end, op.topY, wallTop - op.topY)

                // Architectural frame trim & optional window pane (non-colliding so sightlines/bullets pass)
                val opLen = op.end - op.start
                val opMid = (op.start + op.end) * 0.5f
                val isWindow = op.bottomY > yBottom + 0.35f
                if (trimMat != null) {
                    val fThick = thickness + 0.08f
                    if (axis == 'z') {
                        addBox(fThick, 0.08f, opLen + 0.12f, fixedCoord, op.topY - 0.04f, opMid, trimMat, false)
                        addBox(fThick, 0.07f, 0.07f, fixedCoord, op.bottomY, op.start + 0.03f, trimMat, false)
                        addBox(fThick, 0.07f, 0.07f, fixedCoord, op.bottomY, op.end - 0.03f, trimMat, false)
                        if (isWindow) {
                            addBox(fThick + 0.06f, 0.09f, opLen + 0.16f, fixedCoord, op.bottomY - 0.04f, opMid, trimMat, false)
                            addBox(fThick, op.topY - op.bottomY, 0.06f, fixedCoord, op.bottomY, op.start + 0.03f, trimMat, false)
                            addBox(fThick, op.topY - op.bottomY, 0.06f, fixedCoord, op.bottomY, op.end - 0.03f, trimMat, false)
                        } else {
                            addBox(fThick, op.topY - op.bottomY, 0.07f, fixedCoord, op.bottomY, op.start + 0.03f, trimMat, false)
                            addBox(fThick, op.topY - op.bottomY, 0.07f, fixedCoord, op.bottomY, op.end - 0.03f, trimMat, false)
                        }
                    } else {
                        addBox(opLen + 0.12f, 0.08f, fThick, opMid, op.topY - 0.04f, fixedCoord, trimMat, false)
                        if (isWindow) {
                            addBox(opLen + 0.16f, 0.09f, fThick + 0.06f, opMid, op.bottomY - 0.04f, fixedCoord, trimMat, false)
                            addBox(0.06f, op.topY - op.bottomY, fThick, op.start + 0.03f, op.bottomY, fixedCoord, trimMat, false)
                            addBox(0.06f, op.topY - op.bottomY, fThick, op.end - 0.03f, op.bottomY, fixedCoord, trimMat, false)
                        } else {
                            addBox(0.07f, op.topY - op.bottomY, fThick, op.start + 0.03f, op.bottomY, fixedCoord, trimMat, false)
                            addBox(0.07f, op.topY - op.bottomY, fThick, op.end - 0.03f, op.bottomY, fixedCoord, trimMat, false)
                        }
                    }
                }
                if (addGlassInWindows && isWindow) {
                    val paneH = op.topY - op.bottomY - 0.08f
                    if (axis == 'z') {
                        addBox(0.03f, paneH, opLen - 0.08f, fixedCoord, op.bottomY + 0.04f, opMid, MatTag.WINDOW, false)
                    } else {
                        addBox(opLen - 0.08f, paneH, 0.03f, opMid, op.bottomY + 0.04f, fixedCoord, MatTag.WINDOW, false)
                    }
                }

                cursor = max(cursor, op.end)
            }
            if (cursor < spanEnd) emitSegment(cursor, spanEnd, yBottom, height)
        }

        fun addRamp(
            w: Float, h: Float, d: Float,
            x: Float, yBottom: Float, z: Float,
            axis: Char, slope: Int,
            mat: MatTag, trimMat: MatTag? = null
        ) {
            val steps = 14
            val stepH = h / steps
            for (i in 0 until steps) {
                val t = (i + 0.5f) / steps
                val fillH = (i + 1) * stepH
                if (axis == 'z') {
                    val sz = z - d * 0.5f + (if (slope == 1) t else 1f - t) * d
                    addBox(w, fillH, d / steps + 0.03f, x, yBottom, sz, mat, false)
                } else {
                    val sx = x - w * 0.5f + (if (slope == 1) t else 1f - t) * w
                    addBox(w / steps + 0.03f, fillH, d, sx, yBottom, z, mat, false)
                }
            }
            if (trimMat != null) {
                if (axis == 'z') {
                    for (ox in floatArrayOf(-w * 0.5f + 0.06f, w * 0.5f - 0.06f)) {
                        addBox(0.1f, h * 0.45f + 0.35f, 0.14f, x + ox, yBottom, z - d * 0.5f + 0.1f, trimMat, false)
                        addBox(0.1f, h * 0.45f + 0.35f, 0.14f, x + ox, yBottom, z + d * 0.5f - 0.1f, trimMat, false)
                    }
                } else {
                    for (oz in floatArrayOf(-d * 0.5f + 0.06f, d * 0.5f - 0.06f)) {
                        addBox(0.14f, h * 0.45f + 0.35f, 0.1f, x - w * 0.5f + 0.1f, yBottom, z + oz, trimMat, false)
                        addBox(0.14f, h * 0.45f + 0.35f, 0.1f, x + w * 0.5f - 0.1f, yBottom, z + oz, trimMat, false)
                    }
                }
            }
            colliders.add(
                ColliderBox(
                    minX = x - w * 0.5f,
                    maxX = x + w * 0.5f,
                    minY = yBottom,
                    maxY = yBottom + h,
                    minZ = z - d * 0.5f,
                    maxZ = z + d * 0.5f,
                    isRamp = true,
                    rampAxis = axis,
                    rampSlope = slope,
                    hollowUnder = false
                )
            )
        }

        fun addRailing(
            axis: Char,
            fixedCoord: Float,
            spanStart: Float,
            spanEnd: Float,
            yBottom: Float,
            height: Float,
            mat: MatTag
        ) {
            val len = spanEnd - spanStart
            val mid = (spanStart + spanEnd) * 0.5f
            val posts = max(2, Math.round(len / 1.6f) + 1)
            if (axis == 'x') {
                addBox(len, 0.09f, 0.1f, mid, yBottom + height - 0.09f, fixedCoord, mat, false)
                addBox(len, 0.06f, 0.06f, mid, yBottom + height * 0.48f, fixedCoord, mat, false)
                for (i in 0 until posts) {
                    val px = spanStart + (i.toFloat() / (posts - 1)) * len
                    addBox(0.08f, height, 0.08f, px, yBottom, fixedCoord, mat, false)
                }
                // Movement blocker keeps players on balconies without blocking bullets through gaps
                colliders.add(
                    ColliderBox(
                        minX = spanStart, maxX = spanEnd,
                        minY = yBottom, maxY = yBottom + height,
                        minZ = fixedCoord - 0.08f, maxZ = fixedCoord + 0.08f,
                        blocksMovement = true, blocksBullets = false
                    )
                )
                // Actual solid rails block bullets accurately
                colliders.add(
                    ColliderBox(
                        minX = spanStart, maxX = spanEnd,
                        minY = yBottom + height - 0.09f, maxY = yBottom + height,
                        minZ = fixedCoord - 0.05f, maxZ = fixedCoord + 0.05f,
                        blocksMovement = false, blocksBullets = true
                    )
                )
                colliders.add(
                    ColliderBox(
                        minX = spanStart, maxX = spanEnd,
                        minY = yBottom + height * 0.48f, maxY = yBottom + height * 0.48f + 0.06f,
                        minZ = fixedCoord - 0.03f, maxZ = fixedCoord + 0.03f,
                        blocksMovement = false, blocksBullets = true
                    )
                )
            } else {
                addBox(0.1f, 0.09f, len, fixedCoord, yBottom + height - 0.09f, mid, mat, false)
                addBox(0.06f, 0.06f, len, fixedCoord, yBottom + height * 0.48f, mid, mat, false)
                for (i in 0 until posts) {
                    val pz = spanStart + (i.toFloat() / (posts - 1)) * len
                    addBox(0.08f, height, 0.08f, fixedCoord, yBottom, pz, mat, false)
                }
                colliders.add(
                    ColliderBox(
                        minX = fixedCoord - 0.08f, maxX = fixedCoord + 0.08f,
                        minY = yBottom, maxY = yBottom + height,
                        minZ = spanStart, maxZ = spanEnd,
                        blocksMovement = true, blocksBullets = false
                    )
                )
                colliders.add(
                    ColliderBox(
                        minX = fixedCoord - 0.05f, maxX = fixedCoord + 0.05f,
                        minY = yBottom + height - 0.09f, maxY = yBottom + height,
                        minZ = spanStart, maxZ = spanEnd,
                        blocksMovement = false, blocksBullets = true
                    )
                )
                colliders.add(
                    ColliderBox(
                        minX = fixedCoord - 0.03f, maxX = fixedCoord + 0.03f,
                        minY = yBottom + height * 0.48f, maxY = yBottom + height * 0.48f + 0.06f,
                        minZ = spanStart, maxZ = spanEnd,
                        blocksMovement = false, blocksBullets = true
                    )
                )
            }
        }

        fun addCylinderCollider(
            cx: Float,
            cz: Float,
            radius: Float,
            minY: Float,
            maxY: Float,
            blocksMovement: Boolean = true,
            blocksBullets: Boolean = true
        ) {
            colliders.add(
                ColliderBox(
                    minX = cx - radius,
                    maxX = cx + radius,
                    minY = minY,
                    maxY = maxY,
                    minZ = cz - radius,
                    maxZ = cz + radius,
                    isCylinder = true,
                    cx = cx,
                    cz = cz,
                    radius = radius,
                    blocksMovement = blocksMovement,
                    blocksBullets = blocksBullets
                )
            )
        }

        fun addObbCollider(
            cx: Float,
            cz: Float,
            rotY: Float,
            halfX: Float,
            halfZ: Float,
            minY: Float,
            maxY: Float,
            blocksMovement: Boolean = true,
            blocksBullets: Boolean = true
        ) {
            val cosY = cos(rotY)
            val sinY = sin(rotY)
            val cAbs = kotlin.math.abs(cosY)
            val sAbs = kotlin.math.abs(sinY)
            val ex = halfX * cAbs + halfZ * sAbs
            val ez = halfX * sAbs + halfZ * cAbs
            colliders.add(
                ColliderBox(
                    minX = cx - ex,
                    maxX = cx + ex,
                    minY = minY,
                    maxY = maxY,
                    minZ = cz - ez,
                    maxZ = cz + ez,
                    rotY = rotY,
                    cx = cx,
                    cz = cz,
                    halfW = halfX,
                    halfD = halfZ,
                    cosY = cosY,
                    sinY = sinY,
                    blocksMovement = blocksMovement,
                    blocksBullets = blocksBullets
                )
            )
        }

        private fun addVehicleLocalCollider(
            x: Float, z: Float, rotY: Float,
            lx: Float, lz: Float,
            halfW: Float, halfD: Float,
            minY: Float, maxY: Float,
            blocksMovement: Boolean = true,
            blocksBullets: Boolean = true
        ) {
            val cosY = cos(rotY)
            val sinY = sin(rotY)
            val wx = x + lx * cosY + lz * sinY
            val wz = z - lx * sinY + lz * cosY
            addObbCollider(wx, wz, rotY, halfW, halfD, minY, maxY, blocksMovement, blocksBullets)
        }

        fun addDetailedBarrel(bx: Float, by: Float, bz: Float, mat: MatTag, collide: Boolean = true) {
            cylinders.add(VisualCylinder(0.41f, 1.14f, bx, by + 0.57f, bz, mat))
            cylinders.add(VisualCylinder(0.435f, 0.055f, bx, by + 0.36f, bz, MatTag.STEEL))
            cylinders.add(VisualCylinder(0.435f, 0.055f, bx, by + 0.78f, bz, MatTag.STEEL))
            cylinders.add(VisualCylinder(0.43f, 0.045f, bx, by + 1.12f, bz, MatTag.STEEL))
            cylinders.add(VisualCylinder(0.06f, 0.04f, bx + 0.2f, by + 1.15f, bz + 0.14f, MatTag.CHROME))
            if (collide) {
                addCylinderCollider(bx, bz, 0.435f, by, by + 1.15f)
            }
        }

        fun addDetailedCrate(cx: Float, cy: Float, cz: Float, w: Float, h: Float, d: Float, rotY: Float = 0f, collide: Boolean = true) {
            if (rotY == 0f) {
                addBox(w, h, d, cx, cy, cz, MatTag.WOOD_CRATE, collide)
                addBox(w + 0.04f, 0.09f, d + 0.04f, cx, cy + h - 0.09f, cz, MatTag.WOOD, false)
                addBox(w + 0.04f, 0.09f, d + 0.04f, cx, cy, cz, MatTag.WOOD, false)
            } else {
                addRotatedBox(w, h, d, cx, cy + h * 0.5f, cz, MatTag.WOOD_CRATE, rotY = rotY)
                addRotatedBox(w + 0.04f, 0.09f, d + 0.04f, cx, cy + h - 0.045f, cz, MatTag.WOOD, rotY = rotY)
                addRotatedBox(w + 0.04f, 0.09f, d + 0.04f, cx, cy + 0.045f, cz, MatTag.WOOD, rotY = rotY)
                if (collide) {
                    addObbCollider(cx, cz, rotY, w * 0.5f, d * 0.5f, cy, cy + h)
                }
            }
        }

        fun addJerseyBarrier(cx: Float, cy: Float, cz: Float, length: Float, axis: Char) {
            if (axis == 'x') {
                addBox(length, 0.42f, 0.78f, cx, cy, cz, MatTag.CONCRETE_WALL, false)
                addBox(length, 0.72f, 0.34f, cx, cy + 0.42f, cz, MatTag.CONCRETE_WALL, false)
                addRotatedBox(length, 0.48f, 0.22f, cx, cy + 0.62f, cz + 0.28f, MatTag.CONCRETE_WALL, shape = MapShape.WEDGE)
                addRotatedBox(length, 0.48f, 0.22f, cx, cy + 0.62f, cz - 0.28f, MatTag.CONCRETE_WALL, rotY = PI.toFloat(), shape = MapShape.WEDGE)
                addBox(length, 0.08f, 0.36f, cx, cy + 1.07f, cz, MatTag.STRIPE_GOLD, false)
                colliders.add(ColliderBox(cx - length * 0.5f, cx + length * 0.5f, cy, cy + 1.15f, cz - 0.4f, cz + 0.4f))
            } else {
                addBox(0.78f, 0.42f, length, cx, cy, cz, MatTag.CONCRETE_WALL, false)
                addBox(0.34f, 0.72f, length, cx, cy + 0.42f, cz, MatTag.CONCRETE_WALL, false)
                addRotatedBox(length, 0.48f, 0.22f, cx + 0.28f, cy + 0.62f, cz, MatTag.CONCRETE_WALL, rotY = PI.toFloat() * 0.5f, shape = MapShape.WEDGE)
                addRotatedBox(length, 0.48f, 0.22f, cx - 0.28f, cy + 0.62f, cz, MatTag.CONCRETE_WALL, rotY = -PI.toFloat() * 0.5f, shape = MapShape.WEDGE)
                addBox(0.36f, 0.08f, length, cx, cy + 1.07f, cz, MatTag.STRIPE_GOLD, false)
                colliders.add(ColliderBox(cx - 0.4f, cx + 0.4f, cy, cy + 1.15f, cz - length * 0.5f, cz + length * 0.5f))
            }
        }

        fun addSandbagWall(cx: Float, cy: Float, cz: Float, length: Float, axis: Char) {
            val rows = 3
            val bagH = 0.28f
            val cols = max(2, (length / 0.72f).toInt())
            val step = length / cols
            for (r in 0 until rows) {
                val y = cy + r * bagH
                for (c in 0 until cols) {
                    val off = -length * 0.5f + (c + 0.5f) * step
                    val stagger = if (r % 2 == 1) 0.06f else -0.04f
                    if (axis == 'x') {
                        addBox(step * 0.94f, bagH * 0.96f, 0.58f - r * 0.06f, cx + off, y, cz + stagger, MatTag.SANDBAG, false)
                    } else {
                        addBox(0.58f - r * 0.06f, bagH * 0.96f, step * 0.94f, cx + stagger, y, cz + off, MatTag.SANDBAG, false)
                    }
                }
            }
            if (axis == 'x') {
                colliders.add(ColliderBox(cx - length * 0.5f, cx + length * 0.5f, cy, cy + rows * bagH, cz - 0.34f, cz + 0.34f))
            } else {
                colliders.add(ColliderBox(cx - 0.34f, cx + 0.34f, cy, cy + rows * bagH, cz - length * 0.5f, cz + length * 0.5f))
            }
        }

        fun addLightPole(x: Float, z: Float, rotY: Float = 0f) {
            cylinders.add(VisualCylinder(0.11f, 5.2f, x, 2.6f, z, MatTag.STEEL))
            cylinders.add(VisualCylinder(0.22f, 0.32f, x, 0.16f, z, MatTag.CONCRETE_WALL))
            val armDx = sin(rotY) * 0.85f
            val armDz = cos(rotY) * 0.85f
            addRotatedBox(0.12f, 0.12f, 1.6f, x + armDx * 0.7f, 5.15f, z + armDz * 0.7f, MatTag.STEEL, rotY = rotY)
            addRotatedBox(0.46f, 0.12f, 0.64f, x + armDx * 1.45f, 5.05f, z + armDz * 1.45f, MatTag.HEADLIGHT, rotY = rotY)
            colliders.add(ColliderBox(x - 0.2f, x + 0.2f, 0f, 5.2f, z - 0.2f, z + 0.2f))
        }

        fun addAcUnit(cx: Float, yBottom: Float, cz: Float, rotY: Float = 0f) {
            addRotatedBox(1.45f, 0.95f, 1.05f, cx, yBottom + 0.475f, cz, MatTag.AC_UNIT, rotY = rotY)
            addRotatedBox(1.52f, 0.08f, 1.12f, cx, yBottom + 0.98f, cz, MatTag.STEEL, rotY = rotY)
        }

        fun createPerimeterWalls(bounds: WorldBounds, height: Float, mat: MatTag) {
            val t = 1.6f
            val w = bounds.maxX - bounds.minX + t * 2f
            val d = bounds.maxZ - bounds.minZ + t * 2f
            addBox(w, height, t, (bounds.minX + bounds.maxX) * 0.5f, 0f, bounds.minZ - t * 0.5f, mat)
            addBox(w, height, t, (bounds.minX + bounds.maxX) * 0.5f, 0f, bounds.maxZ + t * 0.5f, mat)
            addBox(t, height, d, bounds.minX - t * 0.5f, 0f, (bounds.minZ + bounds.maxZ) * 0.5f, mat)
            addBox(t, height, d, bounds.maxX + t * 0.5f, 0f, (bounds.minZ + bounds.maxZ) * 0.5f, mat)
        }

        private fun addRotatedColliderFromLocal(
            cx: Float, cz: Float, rotY: Float,
            halfX: Float, halfZ: Float, minY: Float, maxY: Float
        ) {
            addObbCollider(cx, cz, rotY, halfX, halfZ, minY, maxY)
        }

        // Helper to transform local (lx, ly, lz) by rotY around (x, z)
        private fun emitVehicleBox(
            x: Float, z: Float, rotY: Float,
            lx: Float, ly: Float, lz: Float,
            w: Float, h: Float, d: Float,
            mat: MatTag,
            localRotX: Float = 0f, localRotY: Float = 0f, localRotZ: Float = 0f,
            shape: MapShape = MapShape.BOX
        ) {
            val wx = x + lx * cos(rotY) + lz * sin(rotY)
            val wz = z - lx * sin(rotY) + lz * cos(rotY)
            addRotatedBox(w, h, d, wx, ly, wz, mat, rotX = localRotX, rotY = rotY + localRotY, rotZ = localRotZ, shape = shape)
        }

        private fun emitVehicleWheel(
            x: Float, z: Float, rotY: Float,
            lx: Float, lz: Float,
            radius: Float, width: Float
        ) {
            val px = x + lx * cos(rotY) + lz * sin(rotY)
            val pz = z - lx * sin(rotY) + lz * cos(rotY)
            // Outer rubber tread tire
            cylinders.add(VisualCylinder(radius, width, px, radius, pz, MatTag.TIRE_BLACK, rotZ = (PI / 2).toFloat(), rotY = rotY))
            // Alloy rim + hubcap
            cylinders.add(VisualCylinder(radius * 0.62f, width + 0.025f, px, radius, pz, MatTag.WHEEL_RIM, rotZ = (PI / 2).toFloat(), rotY = rotY))
            cylinders.add(VisualCylinder(radius * 0.22f, width + 0.045f, px, radius, pz, MatTag.CHROME, rotZ = (PI / 2).toFloat(), rotY = rotY))
        }

        fun addSchoolBus(x: Float, z: Float, rotY: Float) {
            // Heavy steel frame & bumpers
            emitVehicleBox(x, z, rotY, 0f, 0.46f, 0f, 2.52f, 0.34f, 10.35f, MatTag.STEEL)
            emitVehicleBox(x, z, rotY, 0f, 0.50f, 5.45f, 2.58f, 0.30f, 0.28f, MatTag.CHROME)
            emitVehicleBox(x, z, rotY, 0f, 0.50f, -4.42f, 2.58f, 0.30f, 0.28f, MatTag.CHROME)
            // Main passenger lower + upper body
            emitVehicleBox(x, z, rotY, 0f, 1.02f, 0.05f, 2.55f, 0.92f, 8.65f, MatTag.BUS_YELLOW)
            emitVehicleBox(x, z, rotY, 0f, 2.24f, 0.05f, 2.50f, 0.42f, 8.60f, MatTag.BUS_YELLOW)
            // Recessed tinted window belt + structural window pillars
            emitVehicleBox(x, z, rotY, 0f, 1.78f, 0.05f, 2.40f, 0.66f, 8.35f, MatTag.GLASS_DARK)
            for (pz in floatArrayOf(-3.6f, -2.4f, -1.2f, 0f, 1.2f, 2.4f, 3.6f)) {
                emitVehicleBox(x, z, rotY, 0f, 1.78f, pz, 2.53f, 0.68f, 0.14f, MatTag.BUS_YELLOW)
            }
            // Sloped front windshield + white curved roof crown + roof hatches
            emitVehicleBox(x, z, rotY, 0f, 1.84f, 4.18f, 2.42f, 0.66f, 0.42f, MatTag.GLASS_DARK, shape = MapShape.WEDGE)
            emitVehicleBox(x, z, rotY, 0f, 2.54f, 0.05f, 2.38f, 0.24f, 8.35f, MatTag.TRIM_WHITE)
            emitVehicleBox(x, z, rotY, 0f, 2.70f, -1.6f, 0.88f, 0.10f, 0.88f, MatTag.TRIM_WHITE)
            emitVehicleBox(x, z, rotY, 0f, 2.70f, 1.8f, 0.88f, 0.10f, 0.88f, MatTag.TRIM_WHITE)
            // Sloped engine hood + chrome radiator grille + headlights + marker lights
            emitVehicleBox(x, z, rotY, 0f, 1.02f, 4.82f, 2.22f, 0.78f, 1.55f, MatTag.BUS_YELLOW)
            emitVehicleBox(x, z, rotY, 0f, 1.46f, 4.86f, 2.16f, 0.22f, 1.45f, MatTag.BUS_YELLOW, shape = MapShape.WEDGE)
            emitVehicleBox(x, z, rotY, 0f, 1.04f, 5.60f, 1.25f, 0.56f, 0.08f, MatTag.CAR_GRILLE)
            emitVehicleBox(x, z, rotY, -0.85f, 0.98f, 5.60f, 0.28f, 0.22f, 0.08f, MatTag.HEADLIGHT)
            emitVehicleBox(x, z, rotY, 0.85f, 0.98f, 5.60f, 0.28f, 0.22f, 0.08f, MatTag.HEADLIGHT)
            // Rear emergency door + taillights
            emitVehicleBox(x, z, rotY, 0f, 1.46f, -4.30f, 0.96f, 1.55f, 0.08f, MatTag.STEEL)
            emitVehicleBox(x, z, rotY, -0.98f, 1.04f, -4.30f, 0.30f, 0.20f, 0.08f, MatTag.TAILLIGHT)
            emitVehicleBox(x, z, rotY, 0.98f, 1.04f, -4.30f, 0.30f, 0.20f, 0.08f, MatTag.TAILLIGHT)
            // Side mirrors
            emitVehicleBox(x, z, rotY, -1.38f, 1.72f, 4.15f, 0.14f, 0.34f, 0.18f, MatTag.CHROME)
            emitVehicleBox(x, z, rotY, 1.38f, 1.72f, 4.15f, 0.14f, 0.34f, 0.18f, MatTag.CHROME)
            // Detailed wheels
            for (wz in floatArrayOf(-3.1f, 3.3f)) {
                for (wx in floatArrayOf(-1.18f, 1.18f)) {
                    emitVehicleWheel(x, z, rotY, wx, wz, 0.46f, 0.36f)
                }
            }
            // Multi-tier OBB colliders matching real bus passenger cabin & sloped hood
            addVehicleLocalCollider(x, z, rotY, 0f, 0.05f, 1.28f, 4.35f, 0f, 2.66f)
            addVehicleLocalCollider(x, z, rotY, 0f, 4.92f, 1.12f, 0.72f, 0f, 1.54f)
        }

        fun addMilitaryTruck(x: Float, z: Float, rotY: Float, colorMat: MatTag = MatTag.MILITARY_GREEN) {
            // Heavy frame + bullbar front bumper + rear bumper
            emitVehicleBox(x, z, rotY, 0f, 0.48f, 0f, 2.46f, 0.34f, 6.55f, MatTag.STEEL)
            emitVehicleBox(x, z, rotY, 0f, 0.62f, 3.32f, 2.48f, 0.36f, 0.24f, MatTag.STEEL)
            // Armored cab + sloped armored windshield + cab roof
            emitVehicleBox(x, z, rotY, 0f, 1.24f, 1.92f, 2.34f, 1.22f, 2.05f, colorMat)
            emitVehicleBox(x, z, rotY, 0f, 1.88f, 1.55f, 2.32f, 0.42f, 1.45f, colorMat)
            emitVehicleBox(x, z, rotY, 0f, 1.78f, 2.45f, 2.08f, 0.56f, 0.42f, MatTag.GLASS_DARK, shape = MapShape.WEDGE)
            // Hood + grille + headlights
            emitVehicleBox(x, z, rotY, 0f, 1.24f, 2.86f, 2.18f, 0.64f, 1.02f, colorMat)
            emitVehicleBox(x, z, rotY, 0f, 1.18f, 3.38f, 1.36f, 0.50f, 0.08f, MatTag.CAR_GRILLE)
            emitVehicleBox(x, z, rotY, -0.84f, 1.15f, 3.38f, 0.28f, 0.22f, 0.08f, MatTag.HEADLIGHT)
            emitVehicleBox(x, z, rotY, 0.84f, 1.15f, 3.38f, 0.28f, 0.22f, 0.08f, MatTag.HEADLIGHT)
            // Exhaust stack & side mirrors
            emitVehicleBox(x, z, rotY, -1.24f, 1.95f, 1.05f, 0.14f, 1.45f, 0.14f, MatTag.CHROME)
            emitVehicleBox(x, z, rotY, -1.30f, 1.68f, 2.15f, 0.12f, 0.32f, 0.16f, MatTag.STEEL)
            emitVehicleBox(x, z, rotY, 1.30f, 1.68f, 2.15f, 0.12f, 0.32f, 0.16f, MatTag.STEEL)
            // Rear cargo bed + canvas arched troop canopy + taillights
            emitVehicleBox(x, z, rotY, 0f, 1.12f, -1.25f, 2.48f, 0.88f, 4.05f, colorMat)
            emitVehicleBox(x, z, rotY, 0f, 1.98f, -1.25f, 2.38f, 0.92f, 3.92f, MatTag.CANVAS_OLIVE)
            emitVehicleBox(x, z, rotY, -0.92f, 0.85f, -3.28f, 0.32f, 0.18f, 0.08f, MatTag.TAILLIGHT)
            emitVehicleBox(x, z, rotY, 0.92f, 0.85f, -3.28f, 0.32f, 0.18f, 0.08f, MatTag.TAILLIGHT)
            // 6 heavy off-road wheels
            for (wz in floatArrayOf(-2.25f, -0.55f, 2.05f)) {
                for (wx in floatArrayOf(-1.15f, 1.15f)) {
                    emitVehicleWheel(x, z, rotY, wx, wz, 0.48f, 0.38f)
                }
            }
            // Multi-tier OBB colliders: cargo bed+canopy, cab, hood
            addVehicleLocalCollider(x, z, rotY, 0f, -1.25f, 1.24f, 2.04f, 0f, 2.44f)
            addVehicleLocalCollider(x, z, rotY, 0f, 1.65f, 1.18f, 0.88f, 0f, 2.12f)
            addVehicleLocalCollider(x, z, rotY, 0f, 2.94f, 1.12f, 0.48f, 0f, 1.58f)
        }

        fun addSedan(x: Float, z: Float, rotY: Float, mat: MatTag) {
            // Lower chassis + sculpted wheel-arch fenders
            emitVehicleBox(x, z, rotY, 0f, 0.56f, 0f, 1.92f, 0.54f, 4.38f, mat)
            emitVehicleBox(x, z, rotY, 0f, 0.28f, 0f, 1.88f, 0.16f, 4.28f, MatTag.STEEL)
            // Sloped sporty hood + trunk deck
            emitVehicleBox(x, z, rotY, 0f, 0.90f, 1.48f, 1.78f, 0.18f, 1.35f, mat, shape = MapShape.WEDGE)
            emitVehicleBox(x, z, rotY, 0f, 0.90f, -1.62f, 1.76f, 0.16f, 1.05f, mat, localRotY = PI.toFloat(), shape = MapShape.WEDGE)
            // Greenhouse cabin: roof, sloped windshield, sloped rear glass, side glass & B-pillar
            emitVehicleBox(x, z, rotY, 0f, 1.42f, -0.18f, 1.54f, 0.12f, 1.32f, mat)
            emitVehicleBox(x, z, rotY, 0f, 1.14f, 0.72f, 1.56f, 0.54f, 0.58f, MatTag.GLASS_DARK, shape = MapShape.WEDGE)
            emitVehicleBox(x, z, rotY, 0f, 1.14f, -1.04f, 1.54f, 0.54f, 0.54f, MatTag.GLASS_DARK, localRotY = PI.toFloat(), shape = MapShape.WEDGE)
            emitVehicleBox(x, z, rotY, 0f, 1.16f, -0.18f, 1.58f, 0.44f, 1.28f, MatTag.GLASS_DARK)
            emitVehicleBox(x, z, rotY, 0f, 1.18f, -0.18f, 1.62f, 0.48f, 0.14f, mat)
            // Chrome front & rear bumpers, radiator grille, headlights, taillights, mirrors, exhaust
            emitVehicleBox(x, z, rotY, 0f, 0.36f, 2.22f, 1.94f, 0.22f, 0.18f, MatTag.CHROME)
            emitVehicleBox(x, z, rotY, 0f, 0.36f, -2.22f, 1.94f, 0.22f, 0.18f, MatTag.CHROME)
            emitVehicleBox(x, z, rotY, 0f, 0.64f, 2.20f, 0.96f, 0.26f, 0.06f, MatTag.CAR_GRILLE)
            emitVehicleBox(x, z, rotY, -0.70f, 0.66f, 2.20f, 0.34f, 0.20f, 0.06f, MatTag.HEADLIGHT)
            emitVehicleBox(x, z, rotY, 0.70f, 0.66f, 2.20f, 0.34f, 0.20f, 0.06f, MatTag.HEADLIGHT)
            emitVehicleBox(x, z, rotY, -0.68f, 0.68f, -2.20f, 0.38f, 0.18f, 0.06f, MatTag.TAILLIGHT)
            emitVehicleBox(x, z, rotY, 0.68f, 0.68f, -2.20f, 0.38f, 0.18f, 0.06f, MatTag.TAILLIGHT)
            emitVehicleBox(x, z, rotY, -0.96f, 0.96f, 0.45f, 0.16f, 0.11f, 0.12f, mat)
            emitVehicleBox(x, z, rotY, 0.96f, 0.96f, 0.45f, 0.16f, 0.11f, 0.12f, mat)
            emitVehicleBox(x, z, rotY, 0.58f, 0.24f, -2.28f, 0.10f, 0.10f, 0.22f, MatTag.CHROME)
            // 4 alloy-rim wheels
            for (wz in floatArrayOf(-1.35f, 1.35f)) {
                for (wx in floatArrayOf(-0.88f, 0.88f)) {
                    emitVehicleWheel(x, z, rotY, wx, wz, 0.34f, 0.24f)
                }
            }
            // Multi-tier OBB colliders: sculpted lower chassis + greenhouse cabin
            addVehicleLocalCollider(x, z, rotY, 0f, 0f, 0.96f, 2.22f, 0f, 0.88f)
            addVehicleLocalCollider(x, z, rotY, 0f, -0.18f, 0.80f, 1.05f, 0.88f, 1.48f)
        }

        fun addForklift(x: Float, z: Float, rotY: Float) {
            emitVehicleBox(x, z, rotY, 0f, 0.56f, -0.1f, 1.36f, 0.72f, 2.05f, MatTag.CONTAINER_YELLOW)
            emitVehicleBox(x, z, rotY, 0f, 0.92f, -0.82f, 1.30f, 0.48f, 0.75f, MatTag.CONTAINER_YELLOW, localRotY = PI.toFloat(), shape = MapShape.WEDGE)
            // Roll cage pillars & roof guard + amber warning beacon
            emitVehicleBox(x, z, rotY, -0.54f, 1.52f, -0.45f, 0.09f, 1.25f, 0.09f, MatTag.STEEL)
            emitVehicleBox(x, z, rotY, 0.54f, 1.52f, -0.45f, 0.09f, 1.25f, 0.09f, MatTag.STEEL)
            emitVehicleBox(x, z, rotY, -0.54f, 1.52f, 0.58f, 0.09f, 1.25f, 0.09f, MatTag.STEEL)
            emitVehicleBox(x, z, rotY, 0.54f, 1.52f, 0.58f, 0.09f, 1.25f, 0.09f, MatTag.STEEL)
            emitVehicleBox(x, z, rotY, 0f, 2.16f, 0.06f, 1.20f, 0.08f, 1.22f, MatTag.STEEL)
            emitVehicleBox(x, z, rotY, 0f, 2.27f, -0.35f, 0.16f, 0.14f, 0.16f, MatTag.HEADLIGHT)
            // Seat & steering wheel
            emitVehicleBox(x, z, rotY, 0f, 1.10f, -0.15f, 0.52f, 0.42f, 0.48f, MatTag.TIRE_BLACK)
            // Hydraulic twin mast & steel forks carrying wooden crate
            emitVehicleBox(x, z, rotY, -0.42f, 1.35f, 1.15f, 0.16f, 2.45f, 0.18f, MatTag.STEEL)
            emitVehicleBox(x, z, rotY, 0.42f, 1.35f, 1.15f, 0.16f, 2.45f, 0.18f, MatTag.STEEL)
            emitVehicleBox(x, z, rotY, -0.32f, 0.28f, 1.65f, 0.12f, 0.07f, 1.10f, MatTag.CHROME)
            emitVehicleBox(x, z, rotY, 0.32f, 0.28f, 1.65f, 0.12f, 0.07f, 1.10f, MatTag.CHROME)
            emitVehicleBox(x, z, rotY, 0f, 0.65f, 1.72f, 0.92f, 0.68f, 0.92f, MatTag.WOOD_CRATE)
            for (wz in floatArrayOf(-0.68f, 0.62f)) {
                for (wx in floatArrayOf(-0.64f, 0.64f)) {
                    emitVehicleWheel(x, z, rotY, wx, wz, 0.32f, 0.24f)
                }
            }
            // Multi-tier OBB colliders: chassis/roll-cage, front mast, carried crate
            addVehicleLocalCollider(x, z, rotY, 0f, -0.10f, 0.69f, 1.04f, 0f, 2.22f)
            addVehicleLocalCollider(x, z, rotY, 0f, 1.15f, 0.50f, 0.14f, 0f, 2.45f)
            addVehicleLocalCollider(x, z, rotY, 0f, 1.72f, 0.48f, 0.48f, 0f, 1.02f)
        }

        fun addHumvee(x: Float, z: Float, rotY: Float, desertTan: Boolean) {
            val mat = if (desertTan) MatTag.SANDSTONE else MatTag.MILITARY_GREEN
            // Armored chassis + sloped armored hood + grille + heavy bullbar
            emitVehicleBox(x, z, rotY, 0f, 0.78f, 0f, 2.24f, 0.72f, 4.65f, mat)
            emitVehicleBox(x, z, rotY, 0f, 1.22f, 1.52f, 2.02f, 0.22f, 1.55f, mat, shape = MapShape.WEDGE)
            emitVehicleBox(x, z, rotY, 0f, 0.82f, 2.38f, 2.18f, 0.42f, 0.20f, MatTag.STEEL)
            emitVehicleBox(x, z, rotY, 0f, 0.98f, 2.34f, 1.24f, 0.36f, 0.06f, MatTag.CAR_GRILLE)
            emitVehicleBox(x, z, rotY, -0.82f, 0.96f, 2.34f, 0.26f, 0.20f, 0.06f, MatTag.HEADLIGHT)
            emitVehicleBox(x, z, rotY, 0.82f, 0.96f, 2.34f, 0.26f, 0.20f, 0.06f, MatTag.HEADLIGHT)
            // Armored cabin + angled windshield + slantback cargo + gunner roof turret ring
            emitVehicleBox(x, z, rotY, 0f, 1.66f, -0.25f, 1.98f, 0.26f, 2.15f, mat)
            emitVehicleBox(x, z, rotY, 0f, 1.44f, 0.76f, 1.88f, 0.48f, 0.42f, MatTag.GLASS_DARK, shape = MapShape.WEDGE)
            emitVehicleBox(x, z, rotY, 0f, 1.42f, -0.35f, 1.96f, 0.46f, 1.95f, MatTag.GLASS_DARK)
            emitVehicleBox(x, z, rotY, 0f, 1.42f, -0.35f, 2.02f, 0.50f, 0.16f, mat)
            emitVehicleBox(x, z, rotY, 0f, 1.38f, -1.78f, 1.98f, 0.54f, 1.08f, mat, localRotY = PI.toFloat(), shape = MapShape.WEDGE)
            // Roof turret cupola
            val tx = x - sin(rotY) * 0.2f
            val tz = z - cos(rotY) * 0.2f
            cylinders.add(VisualCylinder(0.46f, 0.22f, tx, 1.88f, tz, MatTag.STEEL))
            emitVehicleBox(x, z, rotY, -0.88f, 0.88f, -2.34f, 0.28f, 0.18f, 0.06f, MatTag.TAILLIGHT)
            emitVehicleBox(x, z, rotY, 0.88f, 0.88f, -2.34f, 0.28f, 0.18f, 0.06f, MatTag.TAILLIGHT)
            for (wz in floatArrayOf(-1.52f, 1.52f)) {
                for (wx in floatArrayOf(-1.05f, 1.05f)) {
                    emitVehicleWheel(x, z, rotY, wx, wz, 0.45f, 0.36f)
                }
            }
            // Multi-tier OBB colliders: armored hull + cabin roof/turret ring
            addVehicleLocalCollider(x, z, rotY, 0f, 0f, 1.14f, 2.36f, 0f, 1.16f)
            addVehicleLocalCollider(x, z, rotY, 0f, -0.45f, 1.02f, 1.48f, 1.16f, 1.98f)
        }
    }

    fun buildMap(mapId: MapId): MapBuildResult {
        return when (mapId) {
            MapId.NUKETOWN -> buildNuketown()
            MapId.CARGO -> buildCargo()
            MapId.KILLHOUSE -> buildKillhouse()
            MapId.BAZAAR -> buildBazaar()
        }
    }

    private fun buildNuketown(): MapBuildResult {
        val b = Builder()
        val wb = WorldBounds(-38f, 38f, -24f, 24f)

        // Road, Sidewalks & Lawns
        b.addBox(112f, 0.1f, 82f, 0f, -0.1f, 0f, MatTag.ASPHALT, false)
        b.addBox(23f, 0.05f, 50f, -27.5f, 0f, 0f, MatTag.GRASS, false)
        b.addBox(23f, 0.05f, 50f, 27.5f, 0f, 0f, MatTag.GRASS, false)
        b.addBox(1.1f, 0.07f, 48f, -16.2f, 0f, 0f, MatTag.CURB, false)
        b.addBox(1.1f, 0.07f, 48f, 16.2f, 0f, 0f, MatTag.CURB, false)
        for (z in -20..20 step 4) {
            b.addBox(0.28f, 0.02f, 2.2f, 0f, 0f, z.toFloat(), MatTag.STRIPE_GOLD, false)
        }

        b.createPerimeterWalls(wb, 6.2f, MatTag.BRICK)

        // Detailed Center Street Vehicles (widened central corridor + rotated OBB precision)
        b.addSchoolBus(-3.35f, -2.25f, 0.22f)
        b.addMilitaryTruck(4.45f, 3.35f, -0.28f)
        b.addSedan(-9.5f, 12.5f, 0.42f, MatTag.CAR_TEAL)
        b.addSedan(9.6f, -12.4f, -0.45f, MatTag.CAR_RED)

        // Welcome Sign + Concrete Base
        b.addBox(4.0f, 0.35f, 0.85f, 0f, 0f, -17.5f, MatTag.CURB)
        b.addBox(0.25f, 3.4f, 0.25f, -1.6f, 0f, -17.5f, MatTag.WOOD)
        b.addBox(0.25f, 3.4f, 0.25f, 1.6f, 0f, -17.5f, MatTag.WOOD)
        b.addBox(3.8f, 1.9f, 0.16f, 0f, 1.8f, -17.5f, MatTag.NUKETOWN_SIGN)

        // Streetlights along the road
        b.addLightPole(-15.5f, -14.5f, PI.toFloat() * 0.5f)
        b.addLightPole(15.5f, 14.5f, -PI.toFloat() * 0.5f)

        fun buildEnterableHouse(isBlue: Boolean) {
            val sign = if (isBlue) -1f else 1f
            val extMat = if (isBlue) MatTag.BLUE_STUCCO else MatTag.YELLOW_STUCCO
            val xInner = sign * 17f
            val xOuter = sign * 29f
            val xMid = sign * 23f
            val xMin = min(xInner, xOuter)
            val xMax = max(xInner, xOuter)

            b.addBox(12.2f, 0.08f, 18f, (xInner + xOuter) * 0.5f, 0f, 0f, MatTag.OAK_FLOOR, false)
            b.addBox(2.8f, 0.12f, 8f, xInner - sign * 1.4f, 0f, 0f, MatTag.CURB, false)
            // Stone foundation plinth skirt around house exterior
            b.addBox(12.4f, 0.24f, 18.2f, xMid, 0f, 0f, MatTag.CURB, false)

            b.addWallWithOpenings(
                'z', xInner, -9f, 9f, 0f, 3.25f, 0.42f,
                listOf(
                    Builder.OpeningSpec(-6.4f, -3.2f, 1.0f, 2.4f),
                    Builder.OpeningSpec(-1.6f, 1.6f, 0f, 2.55f),
                    Builder.OpeningSpec(3.2f, 6.4f, 1.0f, 2.4f)
                ),
                extMat,
                trimMat = MatTag.TRIM_WHITE,
                addGlassInWindows = true
            )
            b.addWallWithOpenings(
                'z', xOuter, -9f, 9f, 0f, 3.25f, 0.42f,
                listOf(
                    Builder.OpeningSpec(-1.7f, 1.7f, 0f, 2.55f),
                    Builder.OpeningSpec(3.4f, 6.4f, 1.0f, 2.4f)
                ),
                extMat,
                trimMat = MatTag.TRIM_WHITE,
                addGlassInWindows = true
            )
            b.addWallWithOpenings(
                'x', -9f, xMin + 0.2f, xMax - 0.2f, 0f, 3.25f, 0.42f,
                if (isBlue) listOf(Builder.OpeningSpec(-24.5f, -21.5f, 0f, 2.55f))
                else listOf(Builder.OpeningSpec(21.5f, 24.5f, 1.0f, 2.4f)),
                extMat,
                trimMat = MatTag.TRIM_WHITE,
                addGlassInWindows = true
            )
            b.addWallWithOpenings(
                'x', 9f, xMin + 0.2f, xMax - 0.2f, 0f, 3.25f, 0.42f,
                if (isBlue) listOf(Builder.OpeningSpec(-24.5f, -21.5f, 1.0f, 2.4f))
                else listOf(Builder.OpeningSpec(21.5f, 24.5f, 0f, 2.55f)),
                extMat,
                trimMat = MatTag.TRIM_WHITE,
                addGlassInWindows = true
            )
            b.addWallWithOpenings(
                'z', xMid, -8.6f, 8.6f, 0f, 3.25f, 0.34f,
                listOf(
                    Builder.OpeningSpec(-6.5f, -4.2f, 0f, 2.55f),
                    Builder.OpeningSpec(-1.8f, 1.8f, 0f, 2.6f)
                ),
                MatTag.PLASTER,
                trimMat = MatTag.DOOR_WOOD
            )

            // Interior Cover (detailed crates + furniture)
            b.addDetailedCrate(sign * 20f, 0f, -4.5f, 2.2f, 0.88f, 1.3f)
            b.addDetailedCrate(sign * 20.2f, 0f, 4.8f, 1.5f, 1.15f, 1.5f)
            b.addBox(2.0f, 0.95f, 1.2f, sign * 25.4f, 0f, -5.0f, MatTag.OAK_FLOOR)

            // 2nd Floor Slab & Stairwell
            val stairWellZ0 = if (isBlue) 1.5f else -8.5f
            val stairWellZ1 = if (isBlue) 8.5f else -1.5f
            b.addBox(6.2f, 0.24f, 18.2f, (xInner + xMid) * 0.5f, 3.24f, 0f, MatTag.OAK_FLOOR)
            val slabCenterZ = if (isBlue) -3.75f else 3.75f
            b.addBox(6.0f, 0.24f, 10.5f, (xMid + xOuter) * 0.5f, 3.24f, slabCenterZ, MatTag.OAK_FLOOR)
            b.addBox(3.1f, 0.24f, 7.2f, sign * 24.5f, 3.24f, (stairWellZ0 + stairWellZ1) * 0.5f, MatTag.OAK_FLOOR)

            b.addRamp(2.4f, 3.48f, 6.8f, sign * 27.35f, 0f, (stairWellZ0 + stairWellZ1) * 0.5f, 'z', if (isBlue) -1 else 1, MatTag.OAK_FLOOR, MatTag.WOOD)

            // Exterior Balcony & Porch Columns
            val extBalconyZ = if (isBlue) 10.6f else -10.6f
            val extStairZ = if (isBlue) 14.9f else -14.9f
            b.addBox(5.2f, 0.24f, 3.4f, xMid, 3.24f, extBalconyZ, MatTag.WOOD)
            b.addRamp(3.2f, 3.48f, 5.4f, xMid, 0f, extStairZ, 'z', if (isBlue) -1 else 1, MatTag.WOOD, MatTag.BRICK)
            b.addRailing('z', xMid - 2.5f, extBalconyZ - 1.6f, extBalconyZ + 1.6f, 3.48f, 0.95f, MatTag.TRIM_WHITE)
            b.addRailing('z', xMid + 2.5f, extBalconyZ - 1.6f, extBalconyZ + 1.6f, 3.48f, 0.95f, MatTag.TRIM_WHITE)

            // Front Sniper Balcony + White Support Pillars
            val frontBalcX = xInner - sign * 1.45f
            b.addBox(2.9f, 0.24f, 11.4f, frontBalcX, 3.24f, 0f, MatTag.WOOD)
            b.addBox(0.22f, 3.24f, 0.22f, xInner - sign * 2.65f, 0f, -5.2f, MatTag.TRIM_WHITE)
            b.addBox(0.22f, 3.24f, 0.22f, xInner - sign * 2.65f, 0f, 5.2f, MatTag.TRIM_WHITE)
            b.addRailing('z', xInner - sign * 2.8f, -5.6f, 5.6f, 3.48f, 0.96f, MatTag.TRIM_WHITE)
            b.addRailing('x', -5.6f, min(xInner, frontBalcX - sign * 1.4f), max(xInner, frontBalcX - sign * 1.4f), 3.48f, 0.96f, MatTag.TRIM_WHITE)
            b.addRailing('x', 5.6f, min(xInner, frontBalcX - sign * 1.4f), max(xInner, frontBalcX - sign * 1.4f), 3.48f, 0.96f, MatTag.TRIM_WHITE)

            // 2nd Floor Walls
            b.addWallWithOpenings(
                'z', xInner, -9f, 9f, 3.48f, 3.1f, 0.38f,
                listOf(
                    Builder.OpeningSpec(-5.2f, -2.6f, 4.35f, 5.8f),
                    Builder.OpeningSpec(-1.5f, 1.5f, 3.48f, 6.0f),
                    Builder.OpeningSpec(2.6f, 5.2f, 4.35f, 5.8f)
                ),
                extMat,
                trimMat = MatTag.TRIM_WHITE,
                addGlassInWindows = true
            )
            b.addWallWithOpenings(
                'z', xOuter, -9f, 9f, 3.48f, 3.1f, 0.38f,
                listOf(Builder.OpeningSpec(-4.2f, -1.4f, 4.35f, 5.8f)),
                extMat,
                trimMat = MatTag.TRIM_WHITE,
                addGlassInWindows = true
            )
            b.addWallWithOpenings(
                'x', -9f, xMin + 0.2f, xMax - 0.2f, 3.48f, 3.1f, 0.38f,
                if (!isBlue) listOf(Builder.OpeningSpec(21.4f, 24.6f, 3.48f, 6.0f)) else emptyList(),
                extMat,
                trimMat = MatTag.TRIM_WHITE
            )
            b.addWallWithOpenings(
                'x', 9f, xMin + 0.2f, xMax - 0.2f, 3.48f, 3.1f, 0.38f,
                if (isBlue) listOf(Builder.OpeningSpec(-24.6f, -21.4f, 3.48f, 6.0f)) else emptyList(),
                extMat,
                trimMat = MatTag.TRIM_WHITE
            )

            // Pitched Roofs + Gables + Brick Chimney
            b.addRotatedBox(7.4f, 0.24f, 19.6f, xMid - 3.1f, 7.6f, 0f, MatTag.ROOF, rotZ = 0.34f)
            b.addRotatedBox(7.4f, 0.24f, 19.6f, xMid + 3.1f, 7.6f, 0f, MatTag.ROOF, rotZ = -0.34f)
            b.addBox(12.6f, 0.24f, 18.6f, xMid, 6.55f, 0f, MatTag.TRIM_WHITE)
            // Gable end triangles at z = -8.9 and z = +8.9
            for (gz in floatArrayOf(-8.85f, 8.85f)) {
                b.addRotatedBox(0.32f, 2.15f, 6.1f, xMid - 3.05f, 7.62f, gz, extMat, rotY = -PI.toFloat() * 0.5f, shape = MapShape.WEDGE)
                b.addRotatedBox(0.32f, 2.15f, 6.1f, xMid + 3.05f, 7.62f, gz, extMat, rotY = PI.toFloat() * 0.5f, shape = MapShape.WEDGE)
            }
            // Brick Chimney
            b.addBox(1.1f, 2.6f, 1.1f, xOuter - sign * 2.2f, 7.2f, -3.5f, MatTag.BRICK, false)
            b.addBox(1.3f, 0.16f, 1.3f, xOuter - sign * 2.2f, 9.8f, -3.5f, MatTag.CURB, false)
        }

        buildEnterableHouse(true)
        buildEnterableHouse(false)

        b.addDetailedCrate(-11.5f, 0f, -5.5f, 1.2f, 1.3f, 1.2f)
        b.addDetailedCrate(-11.5f, 0f, -4.1f, 1.2f, 1.3f, 1.2f)
        b.addDetailedCrate(11.5f, 0f, 5.5f, 1.2f, 1.3f, 1.2f)
        b.addDetailedCrate(11.5f, 0f, 4.1f, 1.2f, 1.3f, 1.2f)

        // Tactical Jersey Barriers & Sandbag Cover
        b.addJerseyBarrier(-7.2f, 0f, -8.5f, 2.8f, 'z')
        b.addJerseyBarrier(7.2f, 0f, 8.5f, 2.8f, 'z')

        b.addDetailedBarrel(-13.8f, 0f, 6.5f, MatTag.BARREL_RED)
        b.addDetailedBarrel(-14.6f, 0f, 7.3f, MatTag.BARREL_HAZARD)
        b.addDetailedBarrel(13.8f, 0f, -6.5f, MatTag.BARREL_BLUE)
        b.addDetailedBarrel(14.6f, 0f, -7.3f, MatTag.BARREL_RED)
        b.addDetailedBarrel(0.6f, 0f, 9.2f, MatTag.BARREL_HAZARD)
        b.addDetailedBarrel(-0.8f, 0f, -9.2f, MatTag.BARREL_RED)

        // White backyard privacy fences
        b.addBox(0.28f, 1.75f, 11f, -33.2f, 0f, -14.5f, MatTag.WOOD)
        b.addBox(0.28f, 1.75f, 11f, -33.2f, 0f, 14.5f, MatTag.WOOD)
        b.addBox(0.28f, 1.75f, 11f, 33.2f, 0f, -14.5f, MatTag.WOOD)
        b.addBox(0.28f, 1.75f, 11f, 33.2f, 0f, 14.5f, MatTag.WOOD)

        return MapBuildResult(
            mapId = MapId.NUKETOWN,
            boxes = b.boxes,
            cylinders = b.cylinders,
            colliders = b.colliders,
            blueSpawns = listOf(Vec3(-34f, 0f, -4f), Vec3(-34f, 0f, 4f), Vec3(-31f, 0f, -14f), Vec3(-31f, 0f, 14f)),
            redSpawns = listOf(Vec3(34f, 0f, 4f), Vec3(34f, 0f, -4f), Vec3(31f, 0f, 14f), Vec3(31f, 0f, -14f)),
            ffaSpawns = listOf(Vec3(-34f, 0f, -16f), Vec3(34f, 0f, 16f), Vec3(-34f, 0f, 16f), Vec3(34f, 0f, -16f), Vec3(0f, 0f, -20f), Vec3(0f, 0f, 20f)),
            waypoints = listOf(
                Vec3(0f, 0f, -13f), Vec3(0f, 0f, 13f), Vec3(-9f, 0f, 0f), Vec3(9f, 0f, 0f),
                Vec3(-19.5f, 0f, 0f), Vec3(-25f, 0f, -4f), Vec3(19.5f, 0f, 0f), Vec3(25f, 0f, 4f),
                Vec3(-23f, 3.48f, 10.6f), Vec3(-15.5f, 3.48f, 0f), Vec3(23f, 3.48f, -10.6f), Vec3(15.5f, 3.48f, 0f),
                Vec3(-13f, 0f, -15f), Vec3(13f, 0f, 15f)
            ),
            coverPoints = listOf(
                Vec3(-11.5f, 0f, -6.95f), Vec3(11.5f, 0f, 6.95f), Vec3(-6.2f, 0f, 5.8f), Vec3(6.2f, 0f, -5.8f),
                Vec3(-21.6f, 0f, -4.5f), Vec3(21.6f, 0f, 4.5f), Vec3(-15.5f, 3.48f, 3.2f), Vec3(15.5f, 3.48f, -3.2f)
            ),
            worldBounds = wb
        )
    }

    private fun buildCargo(): MapBuildResult {
        val b = Builder()
        val wb = WorldBounds(-40f, 40f, -26f, 26f)

        b.addBox(118f, 0.1f, 86f, 0f, -0.1f, 0f, MatTag.DOCK_CONCRETE, false)
        b.addBox(240f, 0.1f, 120f, 0f, -0.45f, -88f, MatTag.WATER, false)

        // Moored Cargo Ship & Gantry Crane
        b.addBox(46f, 5.4f, 13f, 0f, -0.4f, -36.5f, MatTag.STEEL, false)
        b.addBox(47f, 0.45f, 13.4f, 0f, 4.95f, -36.5f, MatTag.STRIPE_GOLD, false)
        b.addBox(12f, 8.2f, 8f, -14f, 5.0f, -36.5f, MatTag.CONTAINER_BLUE, false)
        b.addBox(10f, 4.0f, 6f, 12f, 5.0f, -36.5f, MatTag.CONTAINER_RED, false)
        b.addBox(1.5f, 16f, 1.5f, -18f, 0f, -28.5f, MatTag.CONTAINER_YELLOW, false)
        b.addBox(1.5f, 16f, 1.5f, 18f, 0f, -28.5f, MatTag.CONTAINER_YELLOW, false)
        b.addBox(42f, 1.8f, 2.2f, 0f, 15.2f, -28.5f, MatTag.CONTAINER_YELLOW, false)
        b.addBox(4.2f, 2.4f, 3.4f, 4f, 12.8f, -28.5f, MatTag.GLASS_DARK, false)

        b.createPerimeterWalls(wb, 6.2f, MatTag.STEEL)

        fun addWalkThroughContainer(cx: Float, cy: Float, cz: Float, length: Float, axis: Char, mat: MatTag) {
            val w = 3.0f; val h = 3.05f; val t = 0.18f
            if (axis == 'z') {
                b.addBox(t, h, length, cx - w * 0.5f, cy, cz, mat)
                b.addBox(t, h, length, cx + w * 0.5f, cy, cz, mat)
                b.addBox(w + 0.15f, 0.22f, length, cx, cy + h - 0.22f, cz, mat)
                b.addBox(w - 0.2f, 0.08f, length, cx, cy, cz, MatTag.TREADPLATE, false)
                // Steel corner frame posts
                b.addBox(0.24f, h, 0.24f, cx - w * 0.5f, cy, cz - length * 0.5f, MatTag.STEEL, false)
                b.addBox(0.24f, h, 0.24f, cx + w * 0.5f, cy, cz - length * 0.5f, MatTag.STEEL, false)
                b.addBox(0.24f, h, 0.24f, cx - w * 0.5f, cy, cz + length * 0.5f, MatTag.STEEL, false)
                b.addBox(0.24f, h, 0.24f, cx + w * 0.5f, cy, cz + length * 0.5f, MatTag.STEEL, false)
            } else {
                b.addBox(length, h, t, cx, cy, cz - w * 0.5f, mat)
                b.addBox(length, h, t, cx, cy, cz + w * 0.5f, mat)
                b.addBox(length, 0.22f, w + 0.15f, cx, cy + h - 0.22f, cz, mat)
                b.addBox(length, 0.08f, w - 0.2f, cx, cy, cz, MatTag.TREADPLATE, false)
                b.addBox(0.24f, h, 0.24f, cx - length * 0.5f, cy, cz - w * 0.5f, MatTag.STEEL, false)
                b.addBox(0.24f, h, 0.24f, cx + length * 0.5f, cy, cz - w * 0.5f, MatTag.STEEL, false)
                b.addBox(0.24f, h, 0.24f, cx - length * 0.5f, cy, cz + w * 0.5f, MatTag.STEEL, false)
                b.addBox(0.24f, h, 0.24f, cx + length * 0.5f, cy, cz + w * 0.5f, MatTag.STEEL, false)
            }
        }

        addWalkThroughContainer(-14.5f, 0f, 4.5f, 8.6f, 'x', MatTag.CONTAINER_RED)
        addWalkThroughContainer(14.5f, 0f, -4.5f, 8.6f, 'x', MatTag.CONTAINER_BLUE)
        addWalkThroughContainer(0f, 0f, -14.5f, 8.2f, 'z', MatTag.CONTAINER_GREEN)
        addWalkThroughContainer(0f, 0f, 14.5f, 8.2f, 'z', MatTag.CONTAINER_YELLOW)

        b.addBox(3.1f, 3.05f, 8.6f, -24f, 0f, 10f, MatTag.CONTAINER_YELLOW)
        b.addBox(3.1f, 3.05f, 8.6f, -24f, 3.05f, 10f, MatTag.CONTAINER_GREEN)
        b.addBox(3.1f, 3.05f, 8.6f, 24f, 0f, -10f, MatTag.CONTAINER_RED)
        b.addBox(3.1f, 3.05f, 8.6f, 24f, 3.05f, -10f, MatTag.CONTAINER_YELLOW)
        b.addBox(8.6f, 3.05f, 3.1f, -18f, 0f, -16f, MatTag.CONTAINER_BLUE)
        b.addBox(8.6f, 3.05f, 3.1f, 18f, 0f, 16f, MatTag.CONTAINER_GREEN)

        // Central Catwalk & Ramps
        b.addBox(11.0f, 0.26f, 8.4f, 0f, 2.8f, 0f, MatTag.TREADPLATE)
        b.addRamp(5.0f, 3.06f, 2.8f, -8.0f, 0f, 0f, 'x', 1, MatTag.TREADPLATE, MatTag.HAZARD)
        b.addRamp(5.0f, 3.06f, 2.8f, 8.0f, 0f, 0f, 'x', -1, MatTag.TREADPLATE, MatTag.HAZARD)
        b.addRailing('x', -4.1f, -5.3f, 5.3f, 3.06f, 0.96f, MatTag.HAZARD)
        b.addRailing('x', 4.1f, -5.3f, 5.3f, 3.06f, 0.96f, MatTag.HAZARD)
        b.addDetailedCrate(-1.8f, 3.06f, -1.6f, 1.5f, 1.1f, 1.5f)
        b.addDetailedCrate(1.8f, 3.06f, 1.6f, 1.5f, 1.1f, 1.5f)

        // West Harbor Dispatch Warehouse + Rooftop HVAC
        b.addBox(12.2f, 0.08f, 10.2f, -28f, 0f, -9f, MatTag.TILE, false)
        b.addWallWithOpenings('z', -22f, -14f, -4f, 0f, 3.3f, 0.4f, listOf(Builder.OpeningSpec(-10.6f, -7.4f, 0f, 2.55f)), MatTag.CONCRETE_WALL, trimMat = MatTag.STEEL)
        b.addWallWithOpenings('z', -34f, -14f, -4f, 0f, 3.3f, 0.4f, listOf(Builder.OpeningSpec(-10.5f, -7.5f, 0f, 2.55f)), MatTag.CONCRETE_WALL, trimMat = MatTag.STEEL)
        b.addWallWithOpenings('x', -4f, -34f, -22f, 0f, 3.3f, 0.4f, listOf(Builder.OpeningSpec(-29.5f, -26.5f, 0f, 2.55f)), MatTag.CONCRETE_WALL, trimMat = MatTag.STEEL)
        b.addWallWithOpenings('x', -14f, -34f, -22f, 0f, 3.3f, 0.4f, listOf(Builder.OpeningSpec(-29.5f, -26.5f, 0.95f, 2.35f)), MatTag.CONCRETE_WALL, trimMat = MatTag.STEEL, addGlassInWindows = true)
        b.addBox(12.4f, 0.24f, 10.4f, -28f, 3.3f, -9f, MatTag.TREADPLATE)
        b.addAcUnit(-31f, 3.54f, -11f)
        b.addDetailedCrate(-25.8f, 0f, -6.8f, 1.4f, 0.95f, 1.1f)
        b.addRamp(5.0f, 3.54f, 2.8f, -19.5f, 0f, -9f, 'x', -1, MatTag.TREADPLATE, MatTag.HAZARD)
        b.addRailing('x', -4.0f, -33.6f, -22.4f, 3.54f, 0.92f, MatTag.HAZARD)

        // East Customs Office + Rooftop HVAC
        b.addBox(12.2f, 0.08f, 10.2f, 28f, 0f, 9f, MatTag.TILE, false)
        b.addWallWithOpenings('z', 22f, 4f, 14f, 0f, 3.3f, 0.4f, listOf(Builder.OpeningSpec(7.4f, 10.6f, 0f, 2.55f)), MatTag.CONCRETE_WALL, trimMat = MatTag.STEEL)
        b.addWallWithOpenings('z', 34f, 4f, 14f, 0f, 3.3f, 0.4f, listOf(Builder.OpeningSpec(7.4f, 10.6f, 0f, 2.55f)), MatTag.CONCRETE_WALL, trimMat = MatTag.STEEL)
        b.addWallWithOpenings('x', 4f, 22f, 34f, 0f, 3.3f, 0.4f, listOf(Builder.OpeningSpec(26.5f, 29.5f, 0f, 2.55f)), MatTag.CONCRETE_WALL, trimMat = MatTag.STEEL)
        b.addWallWithOpenings('x', 14f, 22f, 34f, 0f, 3.3f, 0.4f, listOf(Builder.OpeningSpec(26.5f, 29.5f, 0.95f, 2.35f)), MatTag.CONCRETE_WALL, trimMat = MatTag.STEEL, addGlassInWindows = true)
        b.addBox(12.4f, 0.24f, 10.4f, 28f, 3.3f, 9f, MatTag.TREADPLATE)
        b.addAcUnit(31f, 3.54f, 11f)
        b.addDetailedCrate(25.8f, 0f, 6.8f, 1.4f, 0.95f, 1.1f)
        b.addRamp(5.0f, 3.54f, 2.8f, 19.5f, 0f, 9f, 'x', 1, MatTag.TREADPLATE, MatTag.HAZARD)
        b.addRailing('x', 4.0f, 22.4f, 33.6f, 3.54f, 0.92f, MatTag.HAZARD)

        b.addForklift(-11.5f, -6.5f, 0.5f)
        b.addForklift(11.5f, 6.5f, -2.6f)
        b.addMilitaryTruck(28f, -20f, 1.57f, MatTag.STEEL)
        b.addLightPole(-22f, 20f, PI.toFloat())
        b.addLightPole(22f, -20f, 0f)
        b.addJerseyBarrier(-7f, 0f, 19f, 3.2f, 'x')
        b.addJerseyBarrier(7f, 0f, -19f, 3.2f, 'x')

        b.addDetailedCrate(-12f, 0f, 16f, 1.4f, 1.35f, 1.4f)
        b.addDetailedCrate(12f, 0f, -16f, 1.4f, 1.35f, 1.4f)
        b.addDetailedBarrel(-5.5f, 0f, -7.2f, MatTag.BARREL_RED)
        b.addDetailedBarrel(-6.4f, 0f, -6.4f, MatTag.BARREL_HAZARD)
        b.addDetailedBarrel(5.5f, 0f, 7.2f, MatTag.BARREL_BLUE)
        b.addDetailedBarrel(6.4f, 0f, 6.4f, MatTag.BARREL_RED)
        b.addDetailedBarrel(-17f, 0f, 0f, MatTag.BARREL_HAZARD)
        b.addDetailedBarrel(17f, 0f, 0f, MatTag.BARREL_BLUE)

        return MapBuildResult(
            mapId = MapId.CARGO,
            boxes = b.boxes,
            cylinders = b.cylinders,
            colliders = b.colliders,
            blueSpawns = listOf(Vec3(-36f, 0f, 16f), Vec3(-36f, 0f, 0f), Vec3(-35f, 0f, -19f), Vec3(-30f, 0f, 19f)),
            redSpawns = listOf(Vec3(36f, 0f, -14f), Vec3(36f, 0f, 0f), Vec3(35f, 0f, 19f), Vec3(34.5f, 0f, -10.5f)),
            ffaSpawns = listOf(Vec3(-35f, 0f, -19f), Vec3(35f, 0f, 19f), Vec3(-35f, 0f, 19f), Vec3(35f, 0f, -14f), Vec3(0f, 0f, -21f), Vec3(0f, 0f, 21f)),
            waypoints = listOf(
                Vec3(0f, 3.06f, 0f), Vec3(-14.5f, 0f, 4.5f), Vec3(14.5f, 0f, -4.5f), Vec3(0f, 0f, -14.5f),
                Vec3(0f, 0f, 14.5f), Vec3(-28f, 0f, -9f), Vec3(-28f, 3.54f, -9f), Vec3(28f, 0f, 9f),
                Vec3(28f, 3.54f, 9f), Vec3(-14f, 0f, -10f), Vec3(14f, 0f, 10f), Vec3(-14f, 0f, 14f), Vec3(14f, 0f, -14f)
            ),
            coverPoints = listOf(
                Vec3(-14.5f, 0f, 4.5f), Vec3(14.5f, 0f, -4.5f), Vec3(-28f, 0f, -9f), Vec3(28f, 0f, 9f),
                Vec3(-12f, 0f, 14.3f), Vec3(12f, 0f, -14.3f), Vec3(-1.8f, 3.06f, -3.0f), Vec3(1.8f, 3.06f, 3.0f)
            ),
            worldBounds = wb
        )
    }

    private fun buildKillhouse(): MapBuildResult {
        val b = Builder()
        val wb = WorldBounds(-36f, 36f, -26f, 26f)

        b.addBox(110f, 0.1f, 84f, 0f, -0.1f, 0f, MatTag.ASPHALT, false)
        b.createPerimeterWalls(wb, 6.2f, MatTag.CONCRETE_WALL)

        b.addBox(20.2f, 0.08f, 18.2f, 0f, 0f, 0f, MatTag.TILE, false)
        b.addWallWithOpenings('z', -10f, -9f, 9f, 0f, 3.2f, 0.38f, listOf(Builder.OpeningSpec(-6.5f, -3.5f, 0f, 2.5f), Builder.OpeningSpec(3.5f, 6.5f, 0f, 2.5f)), MatTag.WOOD, trimMat = MatTag.STEEL)
        b.addWallWithOpenings('z', 10f, -9f, 9f, 0f, 3.2f, 0.38f, listOf(Builder.OpeningSpec(-6.5f, -3.5f, 0f, 2.5f), Builder.OpeningSpec(3.5f, 6.5f, 0f, 2.5f)), MatTag.WOOD, trimMat = MatTag.STEEL)
        b.addWallWithOpenings('x', -9f, -10f, 10f, 0f, 3.2f, 0.38f, listOf(Builder.OpeningSpec(-2.2f, 2.2f, 0f, 2.5f), Builder.OpeningSpec(4.5f, 7.8f, 1.0f, 2.35f)), MatTag.CONCRETE_WALL, trimMat = MatTag.HAZARD)
        b.addWallWithOpenings('x', 9f, -10f, 10f, 0f, 3.2f, 0.38f, listOf(Builder.OpeningSpec(-2.2f, 2.2f, 0f, 2.5f), Builder.OpeningSpec(-7.8f, -4.5f, 1.0f, 2.35f)), MatTag.CONCRETE_WALL, trimMat = MatTag.HAZARD)
        b.addWallWithOpenings('x', 0f, -9.6f, 9.6f, 0f, 3.2f, 0.32f, listOf(Builder.OpeningSpec(-7.2f, -4.2f, 0f, 2.55f), Builder.OpeningSpec(4.2f, 7.2f, 0f, 2.55f)), MatTag.WOOD, trimMat = MatTag.STEEL)
        b.addWallWithOpenings('z', 0f, -8.6f, 8.6f, 0f, 3.2f, 0.32f, listOf(Builder.OpeningSpec(-6.8f, -3.8f, 0f, 2.55f), Builder.OpeningSpec(3.8f, 6.8f, 0f, 2.55f)), MatTag.WOOD, trimMat = MatTag.STEEL)

        // 2nd Story Overwatch Gallery
        b.addBox(20.4f, 0.24f, 6.6f, 0f, 3.0f, -5.8f, MatTag.TREADPLATE)
        b.addBox(20.4f, 0.24f, 6.6f, 0f, 3.0f, 5.8f, MatTag.TREADPLATE)
        b.addBox(6.6f, 0.24f, 5.2f, -6.8f, 3.0f, 0f, MatTag.TREADPLATE)
        b.addBox(6.6f, 0.24f, 5.2f, 6.8f, 3.0f, 0f, MatTag.TREADPLATE)
        b.addRamp(2.8f, 3.24f, 5.2f, 0f, 0f, -11.6f, 'z', 1, MatTag.TREADPLATE, MatTag.HAZARD)
        b.addRamp(2.8f, 3.24f, 5.2f, 0f, 0f, 11.6f, 'z', -1, MatTag.TREADPLATE, MatTag.HAZARD)

        b.addRailing('x', -9.0f, -10.0f, -1.6f, 3.24f, 0.96f, MatTag.HAZARD)
        b.addRailing('x', -9.0f, 1.6f, 10.0f, 3.24f, 0.96f, MatTag.HAZARD)
        b.addRailing('x', 9.0f, -10.0f, -1.6f, 3.24f, 0.96f, MatTag.HAZARD)
        b.addRailing('x', 9.0f, 1.6f, 10.0f, 3.24f, 0.96f, MatTag.HAZARD)
        b.addRailing('z', -10.0f, -9.0f, 9.0f, 3.24f, 0.96f, MatTag.HAZARD)
        b.addRailing('z', 10.0f, -9.0f, 9.0f, 3.24f, 0.96f, MatTag.HAZARD)

        // West Watchtower
        b.addBox(6.5f, 0.28f, 6.5f, -24f, 2.82f, -13f, MatTag.TREADPLATE)
        b.addBox(0.4f, 3.0f, 0.4f, -27f, 0f, -16f, MatTag.CONCRETE_WALL)
        b.addBox(0.4f, 3.0f, 0.4f, -21f, 0f, -16f, MatTag.CONCRETE_WALL)
        b.addBox(0.4f, 3.0f, 0.4f, -27f, 0f, -10f, MatTag.CONCRETE_WALL)
        b.addBox(0.4f, 3.0f, 0.4f, -21f, 0f, -10f, MatTag.CONCRETE_WALL)
        b.addRamp(2.8f, 3.1f, 5.6f, -24f, 0f, -7.0f, 'z', -1, MatTag.TREADPLATE, MatTag.HAZARD)
        b.addRailing('x', -16.1f, -27.1f, -20.9f, 3.1f, 0.95f, MatTag.HAZARD)
        b.addRailing('z', -20.8f, -16.1f, -9.9f, 3.1f, 0.95f, MatTag.HAZARD)

        // East Watchtower
        b.addBox(6.5f, 0.28f, 6.5f, 24f, 2.82f, 13f, MatTag.TREADPLATE)
        b.addBox(0.4f, 3.0f, 0.4f, 27f, 0f, 16f, MatTag.CONCRETE_WALL)
        b.addBox(0.4f, 3.0f, 0.4f, 21f, 0f, 16f, MatTag.CONCRETE_WALL)
        b.addBox(0.4f, 3.0f, 0.4f, 27f, 0f, 10f, MatTag.CONCRETE_WALL)
        b.addBox(0.4f, 3.0f, 0.4f, 21f, 0f, 10f, MatTag.CONCRETE_WALL)
        b.addRamp(2.8f, 3.1f, 5.6f, 24f, 0f, 7.0f, 'z', 1, MatTag.TREADPLATE, MatTag.HAZARD)
        b.addRailing('x', 16.1f, 20.9f, 27.1f, 3.1f, 0.95f, MatTag.HAZARD)
        b.addRailing('z', 20.8f, 9.9f, 16.1f, 3.1f, 0.95f, MatTag.HAZARD)

        b.addBox(0.35f, 2.5f, 7.5f, -18f, 0f, 10f, MatTag.WOOD)
        b.addBox(5.5f, 2.5f, 0.35f, -20.5f, 0f, 14f, MatTag.WOOD)
        b.addBox(0.35f, 2.5f, 7.5f, 18f, 0f, -10f, MatTag.WOOD)
        b.addBox(5.5f, 2.5f, 0.35f, 20.5f, 0f, -14f, MatTag.WOOD)

        for ((tx, tz) in listOf(-15f to 13f, 15f to -13f, -4.5f to -5.5f, 4.5f to 5.5f)) {
            b.addBox(0.65f, 1.55f, 0.08f, tx, 0f, tz, MatTag.TARGET_RED, false)
            b.addBox(0.85f, 0.14f, 0.45f, tx, 0f, tz, MatTag.WOOD, false)
        }

        b.addHumvee(-22f, 1.5f, 0.4f, false)
        b.addForklift(22f, -1.5f, -2.7f)
        b.addSandbagWall(-14f, 0f, -17f, 2.8f, 'x')
        b.addSandbagWall(14f, 0f, 17f, 2.8f, 'x')
        b.addJerseyBarrier(-12.5f, 0f, 0f, 3.2f, 'z')
        b.addJerseyBarrier(12.5f, 0f, 0f, 3.2f, 'z')
        b.addLightPole(-28f, 17f, -PI.toFloat() * 0.75f)
        b.addLightPole(28f, -17f, PI.toFloat() * 0.25f)

        b.addDetailedBarrel(-13.5f, 0f, -4.5f, MatTag.BARREL_HAZARD)
        b.addDetailedBarrel(-14.2f, 0f, -3.5f, MatTag.BARREL_RED)
        b.addDetailedBarrel(13.5f, 0f, 4.5f, MatTag.BARREL_HAZARD)
        b.addDetailedBarrel(14.2f, 0f, 3.5f, MatTag.BARREL_RED)

        return MapBuildResult(
            mapId = MapId.KILLHOUSE,
            boxes = b.boxes,
            cylinders = b.cylinders,
            colliders = b.colliders,
            blueSpawns = listOf(Vec3(-32f, 0f, -6f), Vec3(-32f, 0f, 6f), Vec3(-29f, 0f, -19f), Vec3(-29f, 0f, 19f)),
            redSpawns = listOf(Vec3(32f, 0f, 6f), Vec3(32f, 0f, -6f), Vec3(29f, 0f, 19f), Vec3(29f, 0f, -19f)),
            ffaSpawns = listOf(Vec3(-32f, 0f, -20f), Vec3(32f, 0f, 20f), Vec3(-32f, 0f, 20f), Vec3(32f, 0f, -20f), Vec3(0f, 0f, -22f), Vec3(0f, 0f, 22f)),
            waypoints = listOf(
                Vec3(-5f, 0f, -4.5f), Vec3(5f, 0f, -4.5f), Vec3(-5f, 0f, 4.5f), Vec3(5f, 0f, 4.5f),
                Vec3(0f, 3.24f, -6f), Vec3(0f, 3.24f, 6f), Vec3(-24f, 3.1f, -13f), Vec3(24f, 3.1f, 13f),
                Vec3(-15f, 0f, 8f), Vec3(15f, 0f, -8f), Vec3(-14f, 0f, -14f), Vec3(14f, 0f, 14f)
            ),
            coverPoints = listOf(
                Vec3(-4.5f, 0f, -5f), Vec3(4.5f, 0f, 5f), Vec3(-19.5f, 0f, 11.2f), Vec3(19.5f, 0f, -11.2f),
                Vec3(-14f, 0f, -18.3f), Vec3(14f, 0f, 18.3f), Vec3(-7f, 3.24f, 0f), Vec3(7f, 3.24f, 0f)
            ),
            worldBounds = wb
        )
    }

    private fun buildBazaar(): MapBuildResult {
        val b = Builder()
        val wb = WorldBounds(-38f, 38f, -26f, 26f)

        b.addBox(114f, 0.1f, 84f, 0f, -0.1f, 0f, MatTag.STONE_PAVING, false)
        b.createPerimeterWalls(wb, 6.4f, MatTag.SANDSTONE)

        // Central Ornate Fountain with Water Basin
        b.addBox(5.2f, 0.72f, 5.2f, 0f, 0f, 0f, MatTag.SANDSTONE)
        b.addBox(4.4f, 0.12f, 4.4f, 0f, 0.64f, 0f, MatTag.WATER, false)
        b.addBox(1.8f, 2.2f, 1.8f, 0f, 0.72f, 0f, MatTag.TERRACOTTA)
        b.addBox(2.2f, 0.24f, 2.2f, 0f, 2.75f, 0f, MatTag.SANDSTONE, false)

        fun addStall(sx: Float, sz: Float, canopyMat: MatTag) {
            b.addBox(3.4f, 0.95f, 1.4f, sx, 0f, sz, MatTag.WOOD)
            b.addBox(0.16f, 3.1f, 0.16f, sx - 1.5f, 0f, sz - 0.6f, MatTag.WOOD)
            b.addBox(0.16f, 3.1f, 0.16f, sx + 1.5f, 0f, sz - 0.6f, MatTag.WOOD)
            b.addBox(0.16f, 3.1f, 0.16f, sx - 1.5f, 0f, sz + 0.6f, MatTag.WOOD)
            b.addBox(0.16f, 3.1f, 0.16f, sx + 1.5f, 0f, sz + 0.6f, MatTag.WOOD)
            b.addRotatedBox(4.0f, 0.14f, 2.5f, sx, 3.16f, sz, canopyMat, rotX = if (sz < 0) 0.14f else -0.14f)
            // Goods crates on the stall counter
            b.addBox(0.75f, 0.35f, 0.65f, sx - 0.85f, 0.95f, sz, MatTag.WOOD_CRATE, false)
            b.addBox(0.65f, 0.32f, 0.65f, sx + 0.85f, 0.95f, sz, MatTag.TERRACOTTA, false)
        }
        addStall(-6.5f, -4.5f, MatTag.AWNING_RED)
        addStall(6.5f, 4.5f, MatTag.AWNING_BLUE)
        addStall(-6.5f, 4.5f, MatTag.AWNING_BLUE)
        addStall(6.5f, -4.5f, MatTag.AWNING_RED)

        fun buildKasbah(zSide: Int) {
            val zNear = zSide * 11.5f
            val zFar = zSide * 21.5f
            val zMid = zSide * 16.5f
            b.addBox(24.2f, 0.08f, 10.2f, 0f, 0f, zMid, MatTag.TILE, false)
            b.addWallWithOpenings('x', zNear, -12f, 12f, 0f, 3.2f, 0.45f, listOf(Builder.OpeningSpec(-8.6f, -5.4f, 0f, 2.55f), Builder.OpeningSpec(-1.6f, 1.6f, 0f, 2.55f), Builder.OpeningSpec(5.4f, 8.6f, 0f, 2.55f)), MatTag.SANDSTONE, trimMat = MatTag.DOOR_WOOD)
            b.addWallWithOpenings('x', zFar, -12f, 12f, 0f, 3.2f, 0.45f, listOf(Builder.OpeningSpec(-7.5f, -4.5f, 1.0f, 2.35f), Builder.OpeningSpec(-1.6f, 1.6f, 0f, 2.55f), Builder.OpeningSpec(4.5f, 7.5f, 1.0f, 2.35f)), MatTag.SANDSTONE, trimMat = MatTag.DOOR_WOOD)
            b.addWallWithOpenings('z', -12f, min(zNear, zFar), max(zNear, zFar), 0f, 3.2f, 0.45f, listOf(Builder.OpeningSpec(zMid - 1.6f, zMid + 1.6f, 0f, 2.55f)), MatTag.SANDSTONE, trimMat = MatTag.DOOR_WOOD)
            b.addWallWithOpenings('z', 12f, min(zNear, zFar), max(zNear, zFar), 0f, 3.2f, 0.45f, listOf(Builder.OpeningSpec(zMid - 1.6f, zMid + 1.6f, 0f, 2.55f)), MatTag.SANDSTONE, trimMat = MatTag.DOOR_WOOD)
            b.addWallWithOpenings('z', 0f, min(zNear, zFar) + 0.3f, max(zNear, zFar) - 0.3f, 0f, 3.2f, 0.34f, listOf(Builder.OpeningSpec(zMid - 1.6f, zMid + 1.6f, 0f, 2.55f)), MatTag.TERRACOTTA, trimMat = MatTag.DOOR_WOOD)
            b.addDetailedCrate(-5.5f, 0f, zMid, 1.8f, 1.05f, 1.2f)
            b.addDetailedCrate(5.5f, 0f, zMid, 1.8f, 1.05f, 1.2f)

            b.addBox(24.4f, 0.24f, 10.4f, 0f, 2.96f, zMid, MatTag.SANDSTONE)
            b.addRamp(5.6f, 3.2f, 3.2f, -14.8f, 0f, zMid, 'x', 1, MatTag.SANDSTONE, MatTag.TERRACOTTA)
            b.addRamp(5.6f, 3.2f, 3.2f, 14.8f, 0f, zMid, 'x', -1, MatTag.SANDSTONE, MatTag.TERRACOTTA)
            b.addRailing('x', zNear - zSide * 0.2f, -11.6f, 11.6f, 3.2f, 0.96f, MatTag.TERRACOTTA)
            b.addRailing('x', zFar + zSide * 0.2f, -11.6f, 11.6f, 3.2f, 0.96f, MatTag.TERRACOTTA)
            b.addAcUnit(0f, 3.2f, zMid + zSide * 2.2f)
        }
        buildKasbah(-1)
        buildKasbah(1)

        fun addAlleyShop(xSign: Int) {
            val xC = xSign * 24.5f
            b.addBox(7.2f, 0.08f, 13.0f, xC, 0f, 0f, MatTag.TILE, false)
            b.addWallWithOpenings('z', xC - xSign * 3.5f, -6.5f, 6.5f, 0f, 3.2f, 0.4f, listOf(Builder.OpeningSpec(-1.6f, 1.6f, 0f, 2.55f)), MatTag.TERRACOTTA, trimMat = MatTag.DOOR_WOOD)
            b.addWallWithOpenings('z', xC + xSign * 3.5f, -6.5f, 6.5f, 0f, 3.2f, 0.4f, listOf(Builder.OpeningSpec(-1.6f, 1.6f, 0f, 2.55f)), MatTag.TERRACOTTA, trimMat = MatTag.DOOR_WOOD)
            b.addWallWithOpenings('x', -6.5f, xC - 3.3f, xC + 3.3f, 0f, 3.2f, 0.4f, listOf(Builder.OpeningSpec(xC - 1.5f, xC + 1.5f, 0f, 2.55f)), MatTag.SANDSTONE, trimMat = MatTag.DOOR_WOOD)
            b.addWallWithOpenings('x', 6.5f, xC - 3.3f, xC + 3.3f, 0f, 3.2f, 0.4f, listOf(Builder.OpeningSpec(xC - 1.5f, xC + 1.5f, 0f, 2.55f)), MatTag.SANDSTONE, trimMat = MatTag.DOOR_WOOD)
            b.addBox(7.4f, 0.24f, 13.2f, xC, 3.2f, 0f, MatTag.SANDSTONE)
            b.addBox(0.16f, 2.2f, 3.1f, xC - xSign * 3.7f, 0.8f, 4.1f, MatTag.METAL_SHUTTER, false)
            b.addDetailedCrate(xC, 0f, 2.5f, 1.5f, 1.0f, 1.5f)
        }
        addAlleyShop(-1)
        addAlleyShop(1)

        b.addHumvee(-14.5f, 5.2f, 0.6f, true)
        b.addMilitaryTruck(14.5f, -5.2f, -2.5f, MatTag.SANDSTONE)
        b.addSandbagWall(-17.5f, 0f, -6.5f, 2.8f, 'z')
        b.addSandbagWall(17.5f, 0f, 6.5f, 2.8f, 'z')
        b.addDetailedBarrel(-11.5f, 0f, -2.5f, MatTag.BARREL_HAZARD)
        b.addDetailedBarrel(-12.2f, 0f, -1.6f, MatTag.BARREL_RED)
        b.addDetailedBarrel(11.5f, 0f, 2.5f, MatTag.BARREL_HAZARD)
        b.addDetailedBarrel(12.2f, 0f, 1.6f, MatTag.BARREL_RED)
        b.addDetailedCrate(-2.5f, 0f, -7.2f, 1.5f, 1.2f, 1.5f)
        b.addDetailedCrate(2.5f, 0f, 7.2f, 1.5f, 1.2f, 1.5f)

        return MapBuildResult(
            mapId = MapId.BAZAAR,
            boxes = b.boxes,
            cylinders = b.cylinders,
            colliders = b.colliders,
            blueSpawns = listOf(Vec3(-34f, 0f, -8f), Vec3(-34f, 0f, 8f), Vec3(-32f, 0f, -18f), Vec3(-32f, 0f, 18f)),
            redSpawns = listOf(Vec3(34f, 0f, 8f), Vec3(34f, 0f, -8f), Vec3(32f, 0f, 18f), Vec3(32f, 0f, -18f)),
            ffaSpawns = listOf(Vec3(-34f, 0f, -19f), Vec3(34f, 0f, 19f), Vec3(-34f, 0f, 19f), Vec3(34f, 0f, -19f), Vec3(0f, 0f, -24f), Vec3(0f, 0f, 24f)),
            waypoints = listOf(
                Vec3(-3.5f, 0f, 0f), Vec3(3.5f, 0f, 0f), Vec3(0f, 0f, -6f), Vec3(0f, 0f, 6f),
                Vec3(0f, 0f, -16.5f), Vec3(0f, 0f, 16.5f), Vec3(0f, 3.2f, -16.5f), Vec3(0f, 3.2f, 16.5f),
                Vec3(-24.5f, 0f, 0f), Vec3(24.5f, 0f, 0f), Vec3(-12f, 0f, -8f), Vec3(12f, 0f, 8f)
            ),
            coverPoints = listOf(
                Vec3(-6.5f, 0f, -6.5f), Vec3(6.5f, 0f, 6.5f), Vec3(-3.8f, 0f, 3.8f), Vec3(3.8f, 0f, -3.8f),
                Vec3(-24.5f, 0f, -1.2f), Vec3(24.5f, 0f, -1.2f), Vec3(-5f, 3.2f, -14f), Vec3(5f, 3.2f, 14f)
            ),
            worldBounds = wb
        )
    }
}
