package com.example.render

import android.opengl.GLES30
import com.example.engine.GameEngine
import com.example.model.MeleeId
import com.example.model.WeaponId
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

enum class PrimitiveShape {
    CUBE,
    CHAMFER_CUBE,
    WEDGE,
    CYLINDER,
    OCTAHEDRON,
    SPHERE,
    QUAD,
    RING,
    BLADE_CLIP_POINT,
    BLADE_KATANA,
    TAPERED_LIMB,
    ARMOR_PLATE,
    TAC_HEAD,
    TAC_HELMET
}

enum class PartMaterialRole {
    SKIN,
    DARK_STEEL,
    BRUSHED_STEEL,
    CHROME_STEEL,
    DAMASCUS_STEEL,
    PARACORD_WRAP,
    CARBON_FIBER,
    OPTIC_COATED,
    BRASS_ROUND,
    POLYMER,
    WALNUT,
    BRASS,
    TITANIUM,
    OBSIDIAN,
    VIOLET_PLASMA,
    CYAN_ENERGY,
    MAGMA_TIP,
    CRYSTAL_MAG,
    CRYSTAL_CORE,
    RETICLE,
    OPTIC_GLASS,
    SHELL_RED,
    AMBER_MAG,
    MEDKIT_WHITE,
    MEDKIT_RED,
    MEDKIT_BIO
}

enum class PartAttachGroup {
    BASE,
    MAG,
    CHARGING
}

data class ModelPart(
    val shape: PrimitiveShape,
    val role: PartMaterialRole,
    val group: PartAttachGroup = PartAttachGroup.BASE,
    val sx: Float,
    val sy: Float,
    val sz: Float,
    val px: Float,
    val py: Float,
    val pz: Float,
    val rx: Float = 0f,
    val ry: Float = 0f,
    val rz: Float = 0f,
    val additive: Boolean = false
)

class MeshVbo(vertices: FloatArray) {
    val vboId: Int
    val vertexCount: Int = vertices.size / 8 // x,y,z, nx,ny,nz, u,v

    init {
        val ids = IntArray(1)
        GLES30.glGenBuffers(1, ids, 0)
        vboId = ids[0]
        val buf: FloatBuffer = ByteBuffer.allocateDirect(vertices.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        buf.put(vertices).position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertices.size * 4, buf, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    fun release() {
        GLES30.glDeleteBuffers(1, intArrayOf(vboId), 0)
    }
}

class PrimitiveLibrary {
    lateinit var cube: MeshVbo
        private set
    lateinit var chamferCube: MeshVbo
        private set
    lateinit var wedge: MeshVbo
        private set
    lateinit var cylinder: MeshVbo
        private set
    lateinit var octahedron: MeshVbo
        private set
    lateinit var sphere: MeshVbo
        private set
    lateinit var quad: MeshVbo
        private set
    lateinit var ring: MeshVbo
        private set
    lateinit var bladeClipPoint: MeshVbo
        private set
    lateinit var bladeKatana: MeshVbo
        private set
    lateinit var taperedLimb: MeshVbo
        private set
    lateinit var armorPlate: MeshVbo
        private set
    lateinit var tacHead: MeshVbo
        private set
    lateinit var tacHelmet: MeshVbo
        private set

    private var initialized = false

    fun isInitialized(): Boolean = initialized

    fun resetState() {
        initialized = false
    }

    fun init() {
        if (initialized) return
        cube = MeshVbo(buildUnitCube())
        chamferCube = MeshVbo(buildBeveledCube(0.14f))
        wedge = MeshVbo(buildUnitWedge())
        cylinder = MeshVbo(buildUnitCylinder(20))
        octahedron = MeshVbo(buildUnitOctahedron())
        sphere = MeshVbo(buildUnitSphere(12, 16))
        quad = MeshVbo(buildUnitQuad())
        ring = MeshVbo(buildUnitRing(20, 10))
        bladeClipPoint = MeshVbo(buildClipPointBlade())
        bladeKatana = MeshVbo(buildKatanaBlade())
        taperedLimb = MeshVbo(buildTaperedLimb(14))
        armorPlate = MeshVbo(buildArmorPlate())
        tacHead = MeshVbo(buildTacHead(16, 12))
        tacHelmet = MeshVbo(buildTacHelmet(16))
        initialized = true
    }

    fun get(shape: PrimitiveShape): MeshVbo = when (shape) {
        PrimitiveShape.CUBE -> cube
        PrimitiveShape.CHAMFER_CUBE -> chamferCube
        PrimitiveShape.WEDGE -> wedge
        PrimitiveShape.CYLINDER -> cylinder
        PrimitiveShape.OCTAHEDRON -> octahedron
        PrimitiveShape.SPHERE -> sphere
        PrimitiveShape.QUAD -> quad
        PrimitiveShape.RING -> ring
        PrimitiveShape.BLADE_CLIP_POINT -> bladeClipPoint
        PrimitiveShape.BLADE_KATANA -> bladeKatana
        PrimitiveShape.TAPERED_LIMB -> taperedLimb
        PrimitiveShape.ARMOR_PLATE -> armorPlate
        PrimitiveShape.TAC_HEAD -> tacHead
        PrimitiveShape.TAC_HELMET -> tacHelmet
    }

    fun release() {
        if (!initialized) return
        initialized = false
        cube.release()
        chamferCube.release()
        wedge.release()
        cylinder.release()
        octahedron.release()
        sphere.release()
        quad.release()
        ring.release()
        bladeClipPoint.release()
        bladeKatana.release()
        taperedLimb.release()
        armorPlate.release()
        tacHead.release()
        tacHelmet.release()
    }

    companion object {
        fun buildUnitCube(): FloatArray {
            val d = FloatArray(36 * 8)
            var idx = 0
            fun v(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, vv: Float) {
                d[idx++] = x; d[idx++] = y; d[idx++] = z
                d[idx++] = nx; d[idx++] = ny; d[idx++] = nz
                d[idx++] = u; d[idx++] = vv
            }
            fun face(
                x0: Float, y0: Float, z0: Float,
                x1: Float, y1: Float, z1: Float,
                x2: Float, y2: Float, z2: Float,
                x3: Float, y3: Float, z3: Float,
                nx: Float, ny: Float, nz: Float
            ) {
                v(x0, y0, z0, nx, ny, nz, 0f, 1f)
                v(x1, y1, z1, nx, ny, nz, 1f, 1f)
                v(x2, y2, z2, nx, ny, nz, 1f, 0f)
                v(x0, y0, z0, nx, ny, nz, 0f, 1f)
                v(x2, y2, z2, nx, ny, nz, 1f, 0f)
                v(x3, y3, z3, nx, ny, nz, 0f, 0f)
            }
            val h = 0.5f
            face(-h, -h, h, h, -h, h, h, h, h, -h, h, h, 0f, 0f, 1f)
            face(h, -h, -h, -h, -h, -h, -h, h, -h, h, h, -h, 0f, 0f, -1f)
            face(h, -h, h, h, -h, -h, h, h, -h, h, h, h, 1f, 0f, 0f)
            face(-h, -h, -h, -h, -h, h, -h, h, h, -h, h, -h, -1f, 0f, 0f)
            face(-h, h, h, h, h, h, h, h, -h, -h, h, -h, 0f, 1f, 0f)
            face(-h, -h, -h, h, -h, -h, h, -h, h, -h, -h, h, 0f, -1f, 0f)
            return d
        }

        /**
         * Unit wedge in [-0.5, +0.5]^3:
         * - High vertical back at z = -0.5 (y from -0.5 to +0.5)
         * - Sloping down toward toe at z = +0.5 (y = -0.5)
         * 24 vertices * 8 floats = 192 floats.
         */
        fun buildUnitWedge(): FloatArray {
            val d = FloatArray(24 * 8)
            var idx = 0
            fun v(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, vv: Float) {
                d[idx++] = x; d[idx++] = y; d[idx++] = z
                d[idx++] = nx; d[idx++] = ny; d[idx++] = nz
                d[idx++] = u; d[idx++] = vv
            }
            fun quad(
                x0: Float, y0: Float, z0: Float,
                x1: Float, y1: Float, z1: Float,
                x2: Float, y2: Float, z2: Float,
                x3: Float, y3: Float, z3: Float,
                nx: Float, ny: Float, nz: Float
            ) {
                v(x0, y0, z0, nx, ny, nz, 0f, 1f)
                v(x1, y1, z1, nx, ny, nz, 1f, 1f)
                v(x2, y2, z2, nx, ny, nz, 1f, 0f)
                v(x0, y0, z0, nx, ny, nz, 0f, 1f)
                v(x2, y2, z2, nx, ny, nz, 1f, 0f)
                v(x3, y3, z3, nx, ny, nz, 0f, 0f)
            }
            val h = 0.5f
            val sn = 0.70710677f
            // Bottom (-Y)
            quad(-h, -h, -h, h, -h, -h, h, -h, h, -h, -h, h, 0f, -1f, 0f)
            // Back (-Z)
            quad(h, -h, -h, -h, -h, -h, -h, h, -h, h, h, -h, 0f, 0f, -1f)
            // Sloped Top (+Y/+Z)
            quad(-h, -h, h, h, -h, h, h, h, -h, -h, h, -h, 0f, sn, sn)
            // Left triangle (-X)
            v(-h, -h, -h, -1f, 0f, 0f, 0f, 1f)
            v(-h, -h, h, -1f, 0f, 0f, 1f, 1f)
            v(-h, h, -h, -1f, 0f, 0f, 0f, 0f)
            // Right triangle (+X)
            v(h, -h, h, 1f, 0f, 0f, 0f, 1f)
            v(h, -h, -h, 1f, 0f, 0f, 1f, 1f)
            v(h, h, -h, 1f, 0f, 0f, 1f, 0f)
            return d
        }

        /**
         * Beveled/chamfered unit cube with 6 main faces, 12 edge chamfers, and 8 corner facets (132 vertices).
         */
        fun buildBeveledCube(bevel: Float = 0.14f): FloatArray {
            val h = 0.5f
            val c = (h - bevel).coerceIn(0.1f, 0.48f)
            val list = ArrayList<Float>(132 * 8)

            fun emitTriOutward(
                ax: Float, ay: Float, az: Float, au: Float, av: Float,
                bx: Float, by: Float, bz: Float, bu: Float, bv: Float,
                cx: Float, cy: Float, cz: Float, cu: Float, cv: Float
            ) {
                val ux = bx - ax; val uy = by - ay; val uz = bz - az
                val vx = cx - ax; val vy = cy - ay; val vz = cz - az
                var nx = uy * vz - uz * vy
                var ny = uz * vx - ux * vz
                var nz = ux * vy - uy * vx
                val len = max(1e-6f, sqrt(nx * nx + ny * ny + nz * nz))
                nx /= len; ny /= len; nz /= len
                val mx = (ax + bx + cx) / 3f
                val my = (ay + by + cy) / 3f
                val mz = (az + bz + cz) / 3f
                if (nx * mx + ny * my + nz * mz < 0f) {
                    nx = -nx; ny = -ny; nz = -nz
                    list.add(ax); list.add(ay); list.add(az); list.add(nx); list.add(ny); list.add(nz); list.add(au); list.add(av)
                    list.add(cx); list.add(cy); list.add(cz); list.add(nx); list.add(ny); list.add(nz); list.add(cu); list.add(cv)
                    list.add(bx); list.add(by); list.add(bz); list.add(nx); list.add(ny); list.add(nz); list.add(bu); list.add(bv)
                } else {
                    list.add(ax); list.add(ay); list.add(az); list.add(nx); list.add(ny); list.add(nz); list.add(au); list.add(av)
                    list.add(bx); list.add(by); list.add(bz); list.add(nx); list.add(ny); list.add(nz); list.add(bu); list.add(bv)
                    list.add(cx); list.add(cy); list.add(cz); list.add(nx); list.add(ny); list.add(nz); list.add(cu); list.add(cv)
                }
            }

            fun quad(p0: FloatArray, p1: FloatArray, p2: FloatArray, p3: FloatArray) {
                emitTriOutward(
                    p0[0], p0[1], p0[2], 0f, 1f,
                    p1[0], p1[1], p1[2], 1f, 1f,
                    p2[0], p2[1], p2[2], 1f, 0f
                )
                emitTriOutward(
                    p0[0], p0[1], p0[2], 0f, 1f,
                    p2[0], p2[1], p2[2], 1f, 0f,
                    p3[0], p3[1], p3[2], 0f, 0f
                )
            }

            // 6 Main faces
            quad(floatArrayOf(-c, -c, h), floatArrayOf(c, -c, h), floatArrayOf(c, c, h), floatArrayOf(-c, c, h))       // +Z
            quad(floatArrayOf(c, -c, -h), floatArrayOf(-c, -c, -h), floatArrayOf(-c, c, -h), floatArrayOf(c, c, -h))    // -Z
            quad(floatArrayOf(h, -c, c), floatArrayOf(h, -c, -c), floatArrayOf(h, c, -c), floatArrayOf(h, c, c))        // +X
            quad(floatArrayOf(-h, -c, -c), floatArrayOf(-h, -c, c), floatArrayOf(-h, c, c), floatArrayOf(-h, c, -c))    // -X
            quad(floatArrayOf(-c, h, c), floatArrayOf(c, h, c), floatArrayOf(c, h, -c), floatArrayOf(-c, h, -c))        // +Y
            quad(floatArrayOf(-c, -h, -c), floatArrayOf(c, -h, -c), floatArrayOf(c, -h, c), floatArrayOf(-c, -h, c))    // -Y

            // 4 Horizontal Y-Z edge chamfers (varying X in [-c, c])
            for (sy in floatArrayOf(-1f, 1f)) {
                for (sz in floatArrayOf(-1f, 1f)) {
                    quad(
                        floatArrayOf(-c, sy * c, sz * h),
                        floatArrayOf(c, sy * c, sz * h),
                        floatArrayOf(c, sy * h, sz * c),
                        floatArrayOf(-c, sy * h, sz * c)
                    )
                }
            }
            // 4 Horizontal X-Y edge chamfers (varying Z in [-c, c])
            for (sx in floatArrayOf(-1f, 1f)) {
                for (sy in floatArrayOf(-1f, 1f)) {
                    quad(
                        floatArrayOf(sx * h, sy * c, -c),
                        floatArrayOf(sx * h, sy * c, c),
                        floatArrayOf(sx * c, sy * h, c),
                        floatArrayOf(sx * c, sy * h, -c)
                    )
                }
            }
            // 4 Vertical X-Z edge chamfers (varying Y in [-c, c])
            for (sx in floatArrayOf(-1f, 1f)) {
                for (sz in floatArrayOf(-1f, 1f)) {
                    quad(
                        floatArrayOf(sx * c, -c, sz * h),
                        floatArrayOf(sx * h, -c, sz * c),
                        floatArrayOf(sx * h, c, sz * c),
                        floatArrayOf(sx * c, c, sz * h)
                    )
                }
            }

            // 8 Corner chamfer triangles
            for (sx in floatArrayOf(-1f, 1f)) {
                for (sy in floatArrayOf(-1f, 1f)) {
                    for (sz in floatArrayOf(-1f, 1f)) {
                        emitTriOutward(
                            sx * h, sy * c, sz * c, 0f, 0f,
                            sx * c, sy * h, sz * c, 1f, 0f,
                            sx * c, sy * c, sz * h, 0.5f, 1f
                        )
                    }
                }
            }

            return list.toFloatArray()
        }

        fun buildUnitCylinder(segments: Int): FloatArray {
            val d = FloatArray(segments * 12 * 8)
            var idx = 0
            fun v(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, vv: Float) {
                d[idx++] = x; d[idx++] = y; d[idx++] = z
                d[idx++] = nx; d[idx++] = ny; d[idx++] = nz
                d[idx++] = u; d[idx++] = vv
            }
            val r = 0.5f
            val hh = 0.5f
            for (i in 0 until segments) {
                val a0 = (i.toFloat() / segments) * (2f * PI.toFloat())
                val a1 = ((i + 1).toFloat() / segments) * (2f * PI.toFloat())
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)
                val u0 = i.toFloat() / segments
                val u1 = (i + 1).toFloat() / segments

                v(c0 * r, -hh, s0 * r, c0, 0f, s0, u0, 1f)
                v(c1 * r, -hh, s1 * r, c1, 0f, s1, u1, 1f)
                v(c1 * r, hh, s1 * r, c1, 0f, s1, u1, 0f)
                v(c0 * r, -hh, s0 * r, c0, 0f, s0, u0, 1f)
                v(c1 * r, hh, s1 * r, c1, 0f, s1, u1, 0f)
                v(c0 * r, hh, s0 * r, c0, 0f, s0, u0, 0f)

                v(0f, hh, 0f, 0f, 1f, 0f, 0.5f, 0.5f)
                v(c1 * r, hh, s1 * r, 0f, 1f, 0f, c1 * 0.5f + 0.5f, s1 * 0.5f + 0.5f)
                v(c0 * r, hh, s0 * r, 0f, 1f, 0f, c0 * 0.5f + 0.5f, s0 * 0.5f + 0.5f)

                v(0f, -hh, 0f, 0f, -1f, 0f, 0.5f, 0.5f)
                v(c0 * r, -hh, s0 * r, 0f, -1f, 0f, c0 * 0.5f + 0.5f, s0 * 0.5f + 0.5f)
                v(c1 * r, -hh, s1 * r, 0f, -1f, 0f, c1 * 0.5f + 0.5f, s1 * 0.5f + 0.5f)
            }
            return d
        }

        fun buildUnitRing(majorSegs: Int = 20, minorSegs: Int = 10): FloatArray {
            val majorR = 0.37f
            val minorR = 0.13f
            val d = FloatArray(majorSegs * minorSegs * 6 * 8)
            var idx = 0
            fun v(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, vv: Float) {
                d[idx++] = x; d[idx++] = y; d[idx++] = z
                d[idx++] = nx; d[idx++] = ny; d[idx++] = nz
                d[idx++] = u; d[idx++] = vv
            }
            for (i in 0 until majorSegs) {
                val u0 = i.toFloat() / majorSegs
                val u1 = (i + 1).toFloat() / majorSegs
                val t0 = u0 * 2f * PI.toFloat()
                val t1 = u1 * 2f * PI.toFloat()
                val ct0 = cos(t0); val st0 = sin(t0)
                val ct1 = cos(t1); val st1 = sin(t1)
                for (j in 0 until minorSegs) {
                    val v0 = j.toFloat() / minorSegs
                    val v1 = (j + 1).toFloat() / minorSegs
                    val p0 = v0 * 2f * PI.toFloat()
                    val p1 = v1 * 2f * PI.toFloat()
                    val cp0 = cos(p0); val sp0 = sin(p0)
                    val cp1 = cos(p1); val sp1 = sin(p1)

                    fun emitPoint(ct: Float, st: Float, cp: Float, sp: Float, uu: Float, vv: Float) {
                        val rad = majorR + minorR * cp
                        v(ct * rad, st * rad, minorR * sp, ct * cp, st * cp, sp, uu, vv)
                    }
                    emitPoint(ct0, st0, cp0, sp0, u0, v0)
                    emitPoint(ct1, st1, cp0, sp0, u1, v0)
                    emitPoint(ct1, st1, cp1, sp1, u1, v1)
                    emitPoint(ct0, st0, cp0, sp0, u0, v0)
                    emitPoint(ct1, st1, cp1, sp1, u1, v1)
                    emitPoint(ct0, st0, cp1, sp1, u0, v1)
                }
            }
            return d
        }

        private data class BladeSection(
            val z: Float,
            val spineY: Float,
            val ridgeY: Float,
            val edgeY: Float,
            val halfThickSpine: Float,
            val halfThickRidge: Float
        )

        private fun buildSweptBlade(sections: List<BladeSection>, tipPoint: FloatArray): FloatArray {
            val list = ArrayList<Float>(sections.size * 64 * 8)

            fun emitTri(p0: FloatArray, uv0: Pair<Float, Float>, p1: FloatArray, uv1: Pair<Float, Float>, p2: FloatArray, uv2: Pair<Float, Float>) {
                val ux = p1[0] - p0[0]; val uy = p1[1] - p0[1]; val uz = p1[2] - p0[2]
                val vx = p2[0] - p0[0]; val vy = p2[1] - p0[1]; val vz = p2[2] - p0[2]
                var nx = uy * vz - uz * vy
                var ny = uz * vx - ux * vz
                var nz = ux * vy - uy * vx
                val len = max(1e-6f, sqrt(nx * nx + ny * ny + nz * nz))
                nx /= len; ny /= len; nz /= len
                val pts = arrayOf(p0, p1, p2)
                val uvs = arrayOf(uv0, uv1, uv2)
                for (k in 0..2) {
                    list.add(pts[k][0]); list.add(pts[k][1]); list.add(pts[k][2])
                    list.add(nx); list.add(ny); list.add(nz)
                    list.add(uvs[k].first); list.add(uvs[k].second)
                }
            }

            fun emitQuad(
                p0: FloatArray, uv0: Pair<Float, Float>,
                p1: FloatArray, uv1: Pair<Float, Float>,
                p2: FloatArray, uv2: Pair<Float, Float>,
                p3: FloatArray, uv3: Pair<Float, Float>
            ) {
                emitTri(p0, uv0, p1, uv1, p2, uv2)
                emitTri(p0, uv0, p2, uv2, p3, uv3)
            }

            fun ringOf(s: BladeSection): Array<FloatArray> = arrayOf(
                floatArrayOf( s.halfThickSpine, s.spineY, s.z), // 0: spine R
                floatArrayOf( s.halfThickRidge, s.ridgeY, s.z), // 1: ridge R
                floatArrayOf( 0f,               s.edgeY,  s.z), // 2: edge
                floatArrayOf(-s.halfThickRidge, s.ridgeY, s.z), // 3: ridge L
                floatArrayOf(-s.halfThickSpine, s.spineY, s.z)  // 4: spine L
            )
            val vCoords = floatArrayOf(0f, 0.55f, 1.0f, 0.55f, 0f)

            // Base cap at sections[0] (facing +Z)
            val b = ringOf(sections.first())
            emitTri(b[4], 0f to 0f, b[3], 0f to 0.55f, b[1], 0f to 0.55f)
            emitTri(b[4], 0f to 0f, b[1], 0f to 0.55f, b[0], 0f to 0f)
            emitTri(b[3], 0f to 0.55f, b[2], 0f to 1f, b[1], 0f to 0.55f)

            // Swept segments toward -Z
            for (i in 0 until sections.size - 1) {
                val u0 = i.toFloat() / sections.size
                val u1 = (i + 1).toFloat() / sections.size
                val r0 = ringOf(sections[i])
                val r1 = ringOf(sections[i + 1])
                // Spine top (4 -> 0)
                emitQuad(r0[4], u0 to 0f, r0[0], u0 to 0f, r1[0], u1 to 0f, r1[4], u1 to 0f)
                // Side panels (0->1, 1->2, 2->3, 3->4)
                for (k in 0 until 4) {
                    val kn = k + 1
                    emitQuad(
                        r0[k], u0 to vCoords[k],
                        r0[kn], u0 to vCoords[kn],
                        r1[kn], u1 to vCoords[kn],
                        r1[k], u1 to vCoords[k]
                    )
                }
            }

            // Converge last ring to sharp point at -Z
            val last = ringOf(sections.last())
            val uLast = (sections.size - 1).toFloat() / sections.size
            emitTri(last[4], uLast to 0f, last[0], uLast to 0f, tipPoint, 1f to 0.5f)
            for (k in 0 until 4) {
                emitTri(last[k], uLast to vCoords[k], last[k + 1], uLast to vCoords[k + 1], tipPoint, 1f to 0.7f)
            }

            return list.toFloatArray()
        }

        /**
         * Tactical Bowie clip-point blade in [-0.5, +0.5]^3, base at +Z (+0.5), tip at -Z (-0.5).
         */
        fun buildClipPointBlade(): FloatArray {
            val sections = listOf(
                BladeSection(z =  0.50f, spineY = 0.42f, ridgeY = 0.06f, edgeY = -0.45f, halfThickSpine = 0.50f, halfThickRidge = 0.48f),
                BladeSection(z =  0.15f, spineY = 0.44f, ridgeY = 0.08f, edgeY = -0.48f, halfThickSpine = 0.46f, halfThickRidge = 0.45f),
                BladeSection(z = -0.18f, spineY = 0.42f, ridgeY = 0.06f, edgeY = -0.42f, halfThickSpine = 0.36f, halfThickRidge = 0.35f),
                BladeSection(z = -0.34f, spineY = 0.24f, ridgeY = 0.02f, edgeY = -0.24f, halfThickSpine = 0.20f, halfThickRidge = 0.22f)
            )
            return buildSweptBlade(sections, floatArrayOf(0f, 0.08f, -0.50f))
        }

        /**
         * Curved Shinogi-zukuri Samurai Katana blade in [-0.5, +0.5]^3, base at +Z (+0.5), kissaki tip at -Z (-0.5).
         */
        fun buildKatanaBlade(): FloatArray {
            val sections = listOf(
                BladeSection(z =  0.50f, spineY = 0.16f, ridgeY = -0.02f, edgeY = -0.50f, halfThickSpine = 0.48f, halfThickRidge = 0.50f),
                BladeSection(z =  0.22f, spineY = 0.22f, ridgeY =  0.04f, edgeY = -0.42f, halfThickSpine = 0.45f, halfThickRidge = 0.48f),
                BladeSection(z = -0.05f, spineY = 0.32f, ridgeY =  0.14f, edgeY = -0.28f, halfThickSpine = 0.40f, halfThickRidge = 0.44f),
                BladeSection(z = -0.28f, spineY = 0.42f, ridgeY =  0.26f, edgeY = -0.12f, halfThickSpine = 0.32f, halfThickRidge = 0.36f),
                BladeSection(z = -0.42f, spineY = 0.48f, ridgeY =  0.34f, edgeY =  0.10f, halfThickSpine = 0.16f, halfThickRidge = 0.20f)
            )
            return buildSweptBlade(sections, floatArrayOf(0f, 0.46f, -0.50f))
        }

        fun buildUnitOctahedron(): FloatArray {
            val top = floatArrayOf(0f, 0.5f, 0f)
            val bot = floatArrayOf(0f, -0.5f, 0f)
            val p0 = floatArrayOf(0.5f, 0f, 0f)
            val p1 = floatArrayOf(0f, 0f, 0.5f)
            val p2 = floatArrayOf(-0.5f, 0f, 0f)
            val p3 = floatArrayOf(0f, 0f, -0.5f)
            val tris = listOf(
                Triple(top, p1, p0), Triple(top, p0, p3), Triple(top, p3, p2), Triple(top, p2, p1),
                Triple(bot, p0, p1), Triple(bot, p3, p0), Triple(bot, p2, p3), Triple(bot, p1, p2)
            )
            val d = FloatArray(tris.size * 3 * 8)
            var idx = 0
            for ((a, b, c) in tris) {
                val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]
                val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
                var nx = uy * vz - uz * vy
                var ny = uz * vx - ux * vz
                var nz = ux * vy - uy * vx
                val len = max(1e-5f, sqrt(nx * nx + ny * ny + nz * nz))
                nx /= len; ny /= len; nz /= len
                val uvs = arrayOf(0.5f to 0f, 0f to 1f, 1f to 1f)
                val pts = arrayOf(a, b, c)
                for (k in 0..2) {
                    d[idx++] = pts[k][0]; d[idx++] = pts[k][1]; d[idx++] = pts[k][2]
                    d[idx++] = nx; d[idx++] = ny; d[idx++] = nz
                    d[idx++] = uvs[k].first; d[idx++] = uvs[k].second
                }
            }
            return d
        }

        fun buildUnitSphere(stacks: Int, slices: Int): FloatArray {
            val d = FloatArray(stacks * slices * 6 * 8)
            var idx = 0
            fun v(x: Float, y: Float, z: Float, u: Float, vv: Float) {
                d[idx++] = x * 0.5f; d[idx++] = y * 0.5f; d[idx++] = z * 0.5f
                d[idx++] = x; d[idx++] = y; d[idx++] = z
                d[idx++] = u; d[idx++] = vv
            }
            for (i in 0 until stacks) {
                val phi0 = PI.toFloat() * i / stacks
                val phi1 = PI.toFloat() * (i + 1) / stacks
                val y0 = cos(phi0); val r0 = sin(phi0)
                val y1 = cos(phi1); val r1 = sin(phi1)
                for (j in 0 until slices) {
                    val th0 = 2f * PI.toFloat() * j / slices
                    val th1 = 2f * PI.toFloat() * (j + 1) / slices
                    val x00 = r0 * cos(th0); val z00 = r0 * sin(th0)
                    val x01 = r0 * cos(th1); val z01 = r0 * sin(th1)
                    val x10 = r1 * cos(th0); val z10 = r1 * sin(th0)
                    val x11 = r1 * cos(th1); val z11 = r1 * sin(th1)
                    val u0 = j.toFloat() / slices; val u1 = (j + 1).toFloat() / slices
                    val v0 = i.toFloat() / stacks; val v1 = (i + 1).toFloat() / stacks
                    v(x00, y0, z00, u0, v0)
                    v(x10, y1, z10, u0, v1)
                    v(x11, y1, z11, u1, v1)
                    v(x00, y0, z00, u0, v0)
                    v(x11, y1, z11, u1, v1)
                    v(x01, y0, z01, u1, v0)
                }
            }
            return d
        }

        fun buildUnitQuad(): FloatArray {
            return floatArrayOf(
                -0.5f, -0.5f, 0f, 0f, 0f, 1f, 0f, 1f,
                 0.5f, -0.5f, 0f, 0f, 0f, 1f, 1f, 1f,
                 0.5f,  0.5f, 0f, 0f, 0f, 1f, 1f, 0f,
                -0.5f, -0.5f, 0f, 0f, 0f, 1f, 0f, 1f,
                 0.5f,  0.5f, 0f, 0f, 0f, 1f, 1f, 0f,
                -0.5f,  0.5f, 0f, 0f, 0f, 1f, 0f, 0f
            )
        }

        /**
         * Organic tapered anatomical limb capsule in [-0.5, +0.5]^3 along Y.
         * Fuller muscular contour in upper-mid section (+0.15) tapering toward ankle/wrist (-0.5).
         */
        fun buildTaperedLimb(slices: Int = 14): FloatArray {
            val ys = floatArrayOf(-0.50f, -0.46f, -0.34f, -0.06f, 0.18f, 0.38f, 0.47f, 0.50f)
            val rx = floatArrayOf( 0.00f,  0.30f,  0.38f,  0.43f, 0.49f, 0.48f, 0.34f, 0.00f)
            val rz = floatArrayOf( 0.00f,  0.31f,  0.40f,  0.45f, 0.50f, 0.49f, 0.35f, 0.00f)
            val stacks = ys.size - 1
            val list = ArrayList<Float>(stacks * slices * 6 * 8)

            fun emitVert(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, v: Float) {
                val len = max(1e-5f, sqrt(nx * nx + ny * ny + nz * nz))
                list.add(x); list.add(y); list.add(z)
                list.add(nx / len); list.add(ny / len); list.add(nz / len)
                list.add(u); list.add(v)
            }

            fun ringPt(stack: Int, slice: Int): FloatArray {
                val th = (slice.toFloat() / slices) * 2f * PI.toFloat()
                val ct = cos(th); val st = sin(th)
                val x = rx[stack] * ct
                val y = ys[stack]
                val z = rz[stack] * st
                val ny = when (stack) {
                    0 -> -1f
                    ys.lastIndex -> 1f
                    1 -> -0.55f
                    ys.lastIndex - 1 -> 0.55f
                    else -> 0f
                }
                val nx = if (rx[stack] > 0.01f) ct else 0f
                val nz = if (rz[stack] > 0.01f) st else 0f
                return floatArrayOf(x, y, z, nx, ny, nz)
            }

            for (s in 0 until stacks) {
                val v0 = 1f - (ys[s] + 0.5f)
                val v1 = 1f - (ys[s + 1] + 0.5f)
                for (j in 0 until slices) {
                    val u0 = j.toFloat() / slices
                    val u1 = (j + 1).toFloat() / slices
                    val p00 = ringPt(s, j)
                    val p10 = ringPt(s, j + 1)
                    val p11 = ringPt(s + 1, j + 1)
                    val p01 = ringPt(s + 1, j)
                    emitVert(p00[0], p00[1], p00[2], p00[3], p00[4], p00[5], u0, v0)
                    emitVert(p11[0], p11[1], p11[2], p11[3], p11[4], p11[5], u1, v1)
                    emitVert(p10[0], p10[1], p10[2], p10[3], p10[4], p10[5], u1, v0)
                    emitVert(p00[0], p00[1], p00[2], p00[3], p00[4], p00[5], u0, v0)
                    emitVert(p01[0], p01[1], p01[2], p01[3], p01[4], p01[5], u0, v1)
                    emitVert(p11[0], p11[1], p11[2], p11[3], p11[4], p11[5], u1, v1)
                }
            }
            return list.toFloatArray()
        }

        /**
         * Sculpted athletic V-taper torso / SAPI plate carrier shell in [-0.5, +0.5]^3.
         * Narrower waist at bottom, broad chest/pecs & shoulders at upper chest, beveled collarbone taper.
         */
        fun buildArmorPlate(): FloatArray {
            data class Ring(val y: Float, val w: Float, val df: Float, val db: Float, val bevelF: Float)
            val rings = listOf(
                Ring(-0.50f, 0.36f, 0.34f, 0.34f, 0.24f),
                Ring(-0.22f, 0.40f, 0.42f, 0.40f, 0.30f),
                Ring( 0.08f, 0.47f, 0.49f, 0.45f, 0.34f),
                Ring( 0.30f, 0.50f, 0.50f, 0.46f, 0.35f),
                Ring( 0.44f, 0.44f, 0.42f, 0.42f, 0.28f),
                Ring( 0.50f, 0.30f, 0.30f, 0.30f, 0.20f)
            )
            fun perimeter(r: Ring): Array<FloatArray> {
                val w = r.w; val m = r.w * 0.72f; val df = r.df; val db = r.db; val bf = r.bevelF
                return arrayOf(
                    floatArrayOf( 0f, r.y,  df),          // 0 front center chest
                    floatArrayOf( m,  r.y,  bf),          // 1 front right pec
                    floatArrayOf( w,  r.y,  0.14f),       // 2 right front rib
                    floatArrayOf( w,  r.y, -0.16f),       // 3 right back lat
                    floatArrayOf( m,  r.y, -db * 0.85f),  // 4 back right shoulder
                    floatArrayOf( 0f, r.y, -db),          // 5 spine center
                    floatArrayOf(-m,  r.y, -db * 0.85f),  // 6 back left shoulder
                    floatArrayOf(-w,  r.y, -0.16f),       // 7 left back lat
                    floatArrayOf(-w,  r.y,  0.14f),       // 8 left front rib
                    floatArrayOf(-m,  r.y,  bf)           // 9 front left pec
                )
            }

            val list = ArrayList<Float>(1024)
            fun emitTri(p0: FloatArray, u0: Float, v0: Float, p1: FloatArray, u1: Float, v1: Float, p2: FloatArray, u2: Float, v2: Float) {
                val ux = p1[0] - p0[0]; val uy = p1[1] - p0[1]; val uz = p1[2] - p0[2]
                val vx = p2[0] - p0[0]; val vy = p2[1] - p0[1]; val vz = p2[2] - p0[2]
                var nx = uy * vz - uz * vy
                var ny = uz * vx - ux * vz
                var nz = ux * vy - uy * vx
                val len = max(1e-6f, sqrt(nx * nx + ny * ny + nz * nz))
                nx /= len; ny /= len; nz /= len
                val pts = arrayOf(p0, p1, p2)
                val uvs = floatArrayOf(u0, v0, u1, v1, u2, v2)
                for (k in 0..2) {
                    list.add(pts[k][0]); list.add(pts[k][1]); list.add(pts[k][2])
                    list.add(nx); list.add(ny); list.add(nz)
                    list.add(uvs[k * 2]); list.add(uvs[k * 2 + 1])
                }
            }

            val nSeg = 10
            for (s in 0 until rings.size - 1) {
                val r0 = perimeter(rings[s])
                val r1 = perimeter(rings[s + 1])
                val v0 = 1f - (rings[s].y + 0.5f)
                val v1 = 1f - (rings[s + 1].y + 0.5f)
                for (j in 0 until nSeg) {
                    val jn = (j + 1) % nSeg
                    val u0 = j.toFloat() / nSeg
                    val u1 = (j + 1).toFloat() / nSeg
                    // Counter-clockwise outward winding
                    emitTri(r0[j], u0, v0, r0[jn], u1, v0, r1[jn], u1, v1)
                    emitTri(r0[j], u0, v0, r1[jn], u1, v1, r1[j], u0, v1)
                }
            }
            // Bottom cap (-Y) & Top cap (+Y)
            val bot = perimeter(rings.first())
            val top = perimeter(rings.last())
            val botCenter = floatArrayOf(0f, rings.first().y, 0f)
            val topCenter = floatArrayOf(0f, rings.last().y, 0f)
            for (j in 0 until nSeg) {
                val jn = (j + 1) % nSeg
                emitTri(botCenter, 0.5f, 0.5f, bot[jn], 0.9f, 0.1f, bot[j], 0.1f, 0.1f)
                emitTri(topCenter, 0.5f, 0.5f, top[j], 0.1f, 0.9f, top[jn], 0.9f, 0.9f)
            }
            return list.toFloatArray()
        }

        /**
         * Sculpted human head + jawline + subtle brow/nose ridge in [-0.5, +0.5]^3.
         * Maps front face (+Z) cleanly to [0..1] UVs so skullMaskTex/faceMaskTex project sharply onto the face.
         */
        fun buildTacHead(slices: Int = 16, stacks: Int = 12): FloatArray {
            val d = FloatArray(stacks * slices * 6 * 8)
            var idx = 0
            fun evalPos(phi: Float, theta: Float): FloatArray {
                val y = cos(phi) * 0.50f
                val r = sin(phi)
                var x = r * sin(theta) * 0.45f
                var z = r * cos(theta) * 0.48f
                // Jaw taper on lower front half
                if (y < 0.02f) {
                    val jawT = ((-y + 0.02f) / 0.52f).coerceIn(0f, 1f)
                    x *= (1f - 0.34f * jawT)
                    if (z > 0f) {
                        z *= (1f - 0.10f * jawT)
                        // Subtle chin prominence
                        if (abs(sin(theta)) < 0.45f && y < -0.18f) z += 0.03f
                    } else {
                        z *= (1f - 0.25f * jawT)
                    }
                }
                // Subtle brow & nose bridge contour on front (+Z)
                if (z > 0.15f && abs(sin(theta)) < 0.32f && y in -0.14f..0.14f) {
                    val bridge = (1f - abs(sin(theta)) / 0.32f) * (1f - abs(y) / 0.14f)
                    z += bridge * 0.045f
                }
                return floatArrayOf(x, y, z)
            }

            fun emit(p: FloatArray) {
                val len = max(1e-5f, sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2]))
                val u: Float
                val v: Float
                if (p[2] > -0.02f) {
                    u = (0.50f + p[0] * 1.18f).coerceIn(0.05f, 0.95f)
                    v = (0.48f - p[1] * 1.04f).coerceIn(0.04f, 0.96f)
                } else {
                    // Back/top of balaclava samples corner solid knit region
                    u = 0.03f
                    v = 0.03f
                }
                d[idx++] = p[0]; d[idx++] = p[1]; d[idx++] = p[2]
                d[idx++] = p[0] / len; d[idx++] = p[1] / len; d[idx++] = p[2] / len
                d[idx++] = u; d[idx++] = v
            }

            for (i in 0 until stacks) {
                val phi0 = PI.toFloat() * i / stacks
                val phi1 = PI.toFloat() * (i + 1) / stacks
                for (j in 0 until slices) {
                    val th0 = 2f * PI.toFloat() * j / slices
                    val th1 = 2f * PI.toFloat() * (j + 1) / slices
                    val p00 = evalPos(phi0, th0)
                    val p10 = evalPos(phi1, th0)
                    val p11 = evalPos(phi1, th1)
                    val p01 = evalPos(phi0, th1)
                    // Counter-clockwise outward winding for x=r*sin(th), z=r*cos(th)
                    emit(p00); emit(p10); emit(p11)
                    emit(p00); emit(p11); emit(p01)
                }
            }
            return d
        }

        /**
         * Sculpted Ops-Core FAST high-cut tactical ballistic helmet shell in [-0.5, +0.5]^3.
         * Thick closed shell with brow lip (+Z), high-cut ear cutouts (±X), and lower rear nape guard (-Z).
         */
        fun buildTacHelmet(slices: Int = 16): FloatArray {
            val stacks = 5
            val list = ArrayList<Float>(stacks * slices * 12 * 8)

            fun rimY(theta: Float): Float {
                val cz = cos(theta) // +1 front, -1 back
                val ax = abs(sin(theta)) // 1 sides (ears)
                // Brow around -0.02, high-cut above ears (+0.08), nape drops to -0.34 at back
                val earCut = ax * ax * 0.13f
                val napeDrop = if (cz < 0f) (-cz) * 0.30f else 0f
                return (-0.03f + earCut - napeDrop).coerceIn(-0.36f, 0.14f)
            }

            fun shellPt(stackFrac: Float, theta: Float, inner: Boolean): FloatArray {
                val bottomY = rimY(theta)
                val topY = if (inner) 0.44f else 0.50f
                val y = bottomY + (topY - bottomY) * stackFrac
                val phi = (1f - stackFrac) * (PI.toFloat() * 0.52f)
                val radScale = if (inner) 0.87f else 1.0f
                val r = sin(phi) * 0.50f * radScale
                val x = r * sin(theta) * 0.94f
                val z = r * cos(theta) * 1.04f - (1f - stackFrac) * 0.02f
                val nx = (if (inner) -1f else 1f) * sin(phi) * sin(theta)
                val ny = (if (inner) -1f else 1f) * cos(phi)
                val nz = (if (inner) -1f else 1f) * sin(phi) * cos(theta)
                return floatArrayOf(x, y, z, nx, ny, nz)
            }

            fun emitVert(p: FloatArray, u: Float, v: Float) {
                val len = max(1e-5f, sqrt(p[3] * p[3] + p[4] * p[4] + p[5] * p[5]))
                list.add(p[0]); list.add(p[1]); list.add(p[2])
                list.add(p[3] / len); list.add(p[4] / len); list.add(p[5] / len)
                list.add(u); list.add(v)
            }

            for (s in 0 until stacks) {
                val f0 = s.toFloat() / stacks
                val f1 = (s + 1).toFloat() / stacks
                for (j in 0 until slices) {
                    val th0 = 2f * PI.toFloat() * j / slices
                    val th1 = 2f * PI.toFloat() * (j + 1) / slices
                    val u0 = j.toFloat() / slices; val u1 = (j + 1).toFloat() / slices
                    // Outer dome
                    val o00 = shellPt(f0, th0, false); val o10 = shellPt(f1, th0, false)
                    val o11 = shellPt(f1, th1, false); val o01 = shellPt(f0, th1, false)
                    emitVert(o00, u0, f0); emitVert(o01, u1, f0); emitVert(o11, u1, f1)
                    emitVert(o00, u0, f0); emitVert(o11, u1, f1); emitVert(o10, u0, f1)

                    // Inner dome (reversed winding)
                    val i00 = shellPt(f0, th0, true); val i10 = shellPt(f1, th0, true)
                    val i11 = shellPt(f1, th1, true); val i01 = shellPt(f0, th1, true)
                    emitVert(i00, u0, f0); emitVert(i11, u1, f1); emitVert(i01, u1, f0)
                    emitVert(i00, u0, f0); emitVert(i10, u0, f1); emitVert(i11, u1, f1)
                }
            }

            // Bottom rim seal connecting outer(f=0) and inner(f=0)
            for (j in 0 until slices) {
                val th0 = 2f * PI.toFloat() * j / slices
                val th1 = 2f * PI.toFloat() * (j + 1) / slices
                val o0 = shellPt(0f, th0, false); val o1 = shellPt(0f, th1, false)
                val i0 = shellPt(0f, th0, true); val i1 = shellPt(0f, th1, true)
                o0[3] = 0f; o0[4] = -1f; o0[5] = 0f
                o1[3] = 0f; o1[4] = -1f; o1[5] = 0f
                i0[3] = 0f; i0[4] = -1f; i0[5] = 0f
                i1[3] = 0f; i1[4] = -1f; i1[5] = 0f
                emitVert(o0, 0.2f, 0.2f); emitVert(i0, 0.2f, 0.8f); emitVert(i1, 0.8f, 0.8f)
                emitVert(o0, 0.2f, 0.2f); emitVert(i1, 0.8f, 0.8f); emitVert(o1, 0.8f, 0.2f)
            }
            return list.toFloatArray()
        }
    }
}

object WeaponBlueprintFactory {
    private val halfPi = PI.toFloat() / 2f

    val weaponParts: Map<WeaponId, List<ModelPart>> = WeaponId.entries.associateWith { buildFirearmParts(it) }
    val meleeParts: Map<MeleeId, List<ModelPart>> = MeleeId.entries.associateWith { buildMeleeParts(it) }
    val medkitParts: List<ModelPart> = buildMedkitParts()
    val shotgunShellParts: List<ModelPart> = listOf(
        ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.SHELL_RED, sx = 0.019f, sy = 0.044f, sz = 0.019f, px = 0f, py = 0.008f, pz = 0f),
        ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.BRASS_ROUND, sx = 0.0205f, sy = 0.018f, sz = 0.0205f, px = 0f, py = -0.020f, pz = 0f),
        ModelPart(PrimitiveShape.SPHERE, PartMaterialRole.SHELL_RED, sx = 0.018f, sy = 0.012f, sz = 0.018f, px = 0f, py = 0.030f, pz = 0f)
    )

    private fun buildFirearmParts(id: WeaponId): List<ModelPart> {
        val parts = ArrayList<ModelPart>()
        val mount = GameEngine.WEAPON_MOUNTS.getValue(id)
        when (id) {
            WeaponId.M4A1 -> {
                // Sculpted Chamfered Upper + Lower Receiver + Brass Deflector + Dust Cover
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.SKIN, sx = 0.052f, sy = 0.064f, sz = 0.27f, px = 0f, py = 0.002f, pz = 0.002f)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.042f, sy = 0.255f, sz = 0.042f, px = 0f, py = 0.024f, pz = -0.005f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.CHROME_STEEL, sx = 0.054f, sy = 0.020f, sz = 0.072f, px = 0.005f, py = 0.016f, pz = -0.022f)
                // Brass deflector & forward assist plunger
                parts += ModelPart(PrimitiveShape.WEDGE, PartMaterialRole.DARK_STEEL, sx = 0.018f, sy = 0.022f, sz = 0.028f, px = 0.028f, py = 0.022f, pz = 0.032f, ry = -halfPi)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.014f, sy = 0.034f, sz = 0.014f, px = 0.028f, py = 0.018f, pz = 0.068f, rx = halfPi, ry = -0.35f)
                // Fire selector switch
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.BRUSHED_STEEL, sx = 0.006f, sy = 0.008f, sz = 0.024f, px = -0.028f, py = -0.008f, pz = 0.068f, rx = 0.5f)
                // Full-length notched Picatinny top rail
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.026f, sy = 0.008f, sz = 0.44f, px = 0f, py = 0.042f, pz = -0.105f)
                for (i in 0 until 12) {
                    parts += ModelPart(PrimitiveShape.CUBE, PartMaterialRole.BRUSHED_STEEL, sx = 0.027f, sy = 0.003f, sz = 0.008f, px = 0f, py = 0.046f, pz = 0.08f - i * 0.033f)
                }
                // Charging Handle + T-latch
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, PartAttachGroup.CHARGING, sx = 0.018f, sy = 0.01f, sz = 0.068f, px = 0f, py = 0.035f, pz = -0.02f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.BRUSHED_STEEL, PartAttachGroup.CHARGING, sx = 0.056f, sy = 0.013f, sz = 0.018f, px = 0f, py = 0.035f, pz = 0.012f)
                // M-LOK Handguard + Quad Rail Covers + Gas Block + A2 Front Sight Post
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.SKIN, sx = 0.054f, sy = 0.056f, sz = 0.25f, px = 0f, py = 0.010f, pz = -0.255f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.CARBON_FIBER, sx = 0.012f, sy = 0.024f, sz = 0.18f, px = -0.029f, py = 0.010f, pz = -0.255f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.CARBON_FIBER, sx = 0.012f, sy = 0.024f, sz = 0.18f, px = 0.029f, py = 0.010f, pz = -0.255f)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.038f, sy = 0.018f, sz = 0.038f, px = 0f, py = 0.010f, pz = -0.39f, rx = halfPi)
                // Heavy Barrel + Gas Tube + Birdcage Flash Hider
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.024f, sy = 0.30f, sz = 0.024f, px = 0f, py = 0.010f, pz = -0.50f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.CHROME_STEEL, sx = 0.008f, sy = 0.24f, sz = 0.008f, px = 0f, py = 0.028f, pz = -0.27f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.034f, sy = 0.058f, sz = 0.034f, px = 0f, py = 0.010f, pz = -0.672f, rx = halfPi)
                // Trigger Guard Ring + Curved Trigger
                parts += ModelPart(PrimitiveShape.RING, PartMaterialRole.DARK_STEEL, sx = 0.038f, sy = 0.032f, sz = 0.012f, px = 0f, py = -0.034f, pz = 0.048f, ry = halfPi)
                parts += ModelPart(PrimitiveShape.WEDGE, PartMaterialRole.BRUSHED_STEEL, sx = 0.006f, sy = 0.022f, sz = 0.014f, px = 0f, py = -0.032f, pz = 0.048f, rx = 0.25f)
                // Angled Foregrip & Ergonomic Pistol Grip
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.POLYMER, sx = 0.032f, sy = 0.072f, sz = 0.046f, px = 0f, py = -0.052f, pz = -0.24f, rx = 0.25f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.POLYMER, sx = 0.034f, sy = 0.106f, sz = 0.044f, px = 0f, py = -0.074f, pz = 0.095f, rx = -0.32f)
                // Curved Windowed PMAG + Visible 5.56 Brass Rounds
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.SKIN, PartAttachGroup.MAG, sx = 0.029f, sy = 0.108f, sz = 0.058f, px = 0f, py = -0.034f, pz = 0f, rx = 0.12f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.SKIN, PartAttachGroup.MAG, sx = 0.029f, sy = 0.086f, sz = 0.056f, px = 0f, py = -0.108f, pz = -0.016f, rx = 0.28f)
                parts += ModelPart(PrimitiveShape.CUBE, PartMaterialRole.BRASS_ROUND, PartAttachGroup.MAG, sx = 0.030f, sy = 0.048f, sz = 0.016f, px = 0f, py = -0.076f, pz = -0.008f, rx = 0.20f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, PartAttachGroup.MAG, sx = 0.033f, sy = 0.015f, sz = 0.068f, px = 0f, py = -0.145f, pz = -0.027f, rx = -0.18f)
                // Buffer Tube + Castle Nut + Crane Stock + Rubber Buttpad
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.038f, sy = 0.19f, sz = 0.038f, px = 0f, py = 0.008f, pz = 0.21f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.BRUSHED_STEEL, sx = 0.044f, sy = 0.016f, sz = 0.044f, px = 0f, py = 0.008f, pz = 0.135f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.SKIN, sx = 0.048f, sy = 0.088f, sz = 0.155f, px = 0f, py = -0.018f, pz = 0.292f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.POLYMER, sx = 0.050f, sy = 0.106f, sz = 0.026f, px = 0f, py = -0.028f, pz = 0.376f)
                // EOTech EXPS3 Holo Sight (chamfered protective hood + multi-coated glass + reticle)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.044f, sy = 0.009f, sz = 0.082f, px = 0f, py = 0.048f, pz = -0.01f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.005f, sy = 0.042f, sz = 0.074f, px = -0.021f, py = 0.073f, pz = -0.01f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.005f, sy = 0.042f, sz = 0.074f, px = 0.021f, py = 0.073f, pz = -0.01f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.047f, sy = 0.005f, sz = 0.074f, px = 0f, py = 0.094f, pz = -0.01f)
                parts += ModelPart(PrimitiveShape.QUAD, PartMaterialRole.OPTIC_COATED, sx = 0.036f, sy = 0.036f, sz = 0.002f, px = 0f, py = 0.074f, pz = -0.028f)
                parts += ModelPart(PrimitiveShape.SPHERE, PartMaterialRole.RETICLE, sx = 0.0036f, sy = 0.0036f, sz = 0.0036f, px = 0f, py = 0.074f, pz = -0.01f, additive = true)
            }
            WeaponId.AK47 -> {
                // Stamped AKM Receiver + Ribbed Dust Cover + Bolt Carrier
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.SKIN, sx = 0.048f, sy = 0.056f, sz = 0.265f, px = 0f, py = 0.004f, pz = 0f)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.042f, sy = 0.245f, sz = 0.042f, px = 0f, py = 0.022f, pz = 0f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.CHROME_STEEL, sx = 0.012f, sy = 0.018f, sz = 0.078f, px = 0.024f, py = 0.015f, pz = -0.015f)
                // Swept Charging Handle
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.CHROME_STEEL, PartAttachGroup.CHARGING, sx = 0.014f, sy = 0.028f, sz = 0.014f, px = 0.032f, py = 0.016f, pz = 0f, rz = halfPi)
                parts += ModelPart(PrimitiveShape.SPHERE, PartMaterialRole.CHROME_STEEL, PartAttachGroup.CHARGING, sx = 0.016f, sy = 0.016f, sz = 0.016f, px = 0.046f, py = 0.016f, pz = 0f)
                // Oiled Walnut Upper & Lower Handguards + Steel Barrel Bands
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.WALNUT, sx = 0.046f, sy = 0.042f, sz = 0.185f, px = 0f, py = -0.002f, pz = -0.235f)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.WALNUT, sx = 0.035f, sy = 0.165f, sz = 0.035f, px = 0f, py = 0.025f, pz = -0.235f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.046f, sy = 0.018f, sz = 0.046f, px = 0f, py = 0.008f, pz = -0.325f, rx = halfPi)
                // Barrel + Gas Tube + Cleaning Rod + Slant Compensator
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.024f, sy = 0.34f, sz = 0.024f, px = 0f, py = 0.006f, pz = -0.49f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.008f, sy = 0.28f, sz = 0.008f, px = 0f, py = -0.014f, pz = -0.44f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.018f, sy = 0.12f, sz = 0.018f, px = 0f, py = 0.028f, pz = -0.37f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.WEDGE, PartMaterialRole.DARK_STEEL, sx = 0.016f, sy = 0.034f, sz = 0.024f, px = 0f, py = 0.026f, pz = -0.58f)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.030f, sy = 0.044f, sz = 0.030f, px = 0f, py = 0.006f, pz = -0.665f, rx = halfPi)
                // Trigger Guard + Trigger
                parts += ModelPart(PrimitiveShape.RING, PartMaterialRole.DARK_STEEL, sx = 0.036f, sy = 0.032f, sz = 0.012f, px = 0f, py = -0.032f, pz = 0.048f, ry = halfPi)
                parts += ModelPart(PrimitiveShape.WEDGE, PartMaterialRole.BRUSHED_STEEL, sx = 0.006f, sy = 0.022f, sz = 0.014f, px = 0f, py = -0.030f, pz = 0.048f, rx = 0.28f)
                // Classic Walnut Stock + Steel Buttplate + Bakelite Pistol Grip
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.WALNUT, sx = 0.038f, sy = 0.078f, sz = 0.22f, px = 0f, py = -0.026f, pz = 0.24f, rx = 0.16f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.040f, sy = 0.095f, sz = 0.014f, px = 0f, py = -0.042f, pz = 0.352f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.POLYMER, sx = 0.032f, sy = 0.102f, sz = 0.04f, px = 0f, py = -0.068f, pz = 0.092f, rx = -0.30f)
                // Banana Mag with Ribbed Spine
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.SKIN, PartAttachGroup.MAG, sx = 0.027f, sy = 0.10f, sz = 0.056f, px = 0f, py = -0.032f, pz = 0f, rx = 0.14f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.SKIN, PartAttachGroup.MAG, sx = 0.027f, sy = 0.096f, sz = 0.054f, px = 0f, py = -0.108f, pz = -0.028f, rx = 0.42f)
                // Open-Frame Kobra Reflex Sight
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.012f, sy = 0.022f, sz = 0.09f, px = -0.026f, py = 0.028f, pz = 0.02f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.042f, sy = 0.008f, sz = 0.068f, px = 0f, py = 0.047f, pz = 0f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.004f, sy = 0.038f, sz = 0.058f, px = -0.019f, py = 0.069f, pz = -0.002f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.004f, sy = 0.038f, sz = 0.058f, px = 0.019f, py = 0.069f, pz = -0.002f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.042f, sy = 0.004f, sz = 0.05f, px = 0f, py = 0.088f, pz = -0.002f)
                parts += ModelPart(PrimitiveShape.SPHERE, PartMaterialRole.RETICLE, sx = 0.0036f, sy = 0.0036f, sz = 0.0036f, px = 0f, py = 0.068f, pz = -0.006f, additive = true)
            }
            WeaponId.AK47_MYTHIC -> {
                // Sculpted Obsidian Armor Receiver + Exposed Glowing Plasma Core Spine
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.OBSIDIAN, sx = 0.052f, sy = 0.058f, sz = 0.295f, px = 0f, py = 0.004f, pz = 0f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.TITANIUM, sx = 0.009f, sy = 0.028f, sz = 0.53f, px = -0.024f, py = 0.028f, pz = -0.145f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.TITANIUM, sx = 0.009f, sy = 0.028f, sz = 0.53f, px = 0.024f, py = 0.028f, pz = -0.145f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.VIOLET_PLASMA, sx = 0.032f, sy = 0.026f, sz = 0.48f, px = 0f, py = 0.025f, pz = -0.15f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.VIOLET_PLASMA, sx = 0.038f, sy = 0.034f, sz = 0.46f, px = 0f, py = 0.025f, pz = -0.15f, additive = true)
                // Illuminated Cyan Energy Ribs + Levitating Obsidian & Crystal Spine Fins
                for (rib in 0 until 9) {
                    val rz = 0.06f - rib * 0.054f
                    parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.CYAN_ENERGY, sx = 0.042f, sy = 0.015f, sz = 0.015f, px = 0f, py = 0.026f, pz = rz)
                    parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.CYAN_ENERGY, sx = 0.048f, sy = 0.020f, sz = 0.019f, px = 0f, py = 0.026f, pz = rz, additive = true)
                }
                for (fin in 0 until 3) {
                    val fz = -0.14f - fin * 0.095f
                    parts += ModelPart(PrimitiveShape.WEDGE, PartMaterialRole.OBSIDIAN, sx = 0.012f, sy = 0.024f, sz = 0.048f, px = -0.029f, py = 0.042f, pz = fz, rx = 0.16f, rz = 0.36f)
                    parts += ModelPart(PrimitiveShape.WEDGE, PartMaterialRole.OBSIDIAN, sx = 0.012f, sy = 0.024f, sz = 0.048f, px = 0.029f, py = 0.042f, pz = fz, rx = 0.16f, rz = -0.36f)
                    parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.CYAN_ENERGY, sx = 0.008f, sy = 0.008f, sz = 0.044f, px = -0.028f, py = 0.036f, pz = fz, rz = 0.36f, additive = true)
                    parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.CYAN_ENERGY, sx = 0.008f, sy = 0.008f, sz = 0.044f, px = 0.028f, py = 0.036f, pz = fz, rz = -0.36f, additive = true)
                }
                // Dual Glowing Side Reactor Crystals + Additive Aura
                parts += ModelPart(PrimitiveShape.OCTAHEDRON, PartMaterialRole.CRYSTAL_CORE, sx = 0.034f, sy = 0.034f, sz = 0.034f, px = 0.026f, py = 0.006f, pz = -0.04f)
                parts += ModelPart(PrimitiveShape.OCTAHEDRON, PartMaterialRole.CRYSTAL_CORE, sx = 0.034f, sy = 0.034f, sz = 0.034f, px = -0.026f, py = 0.006f, pz = -0.04f)
                parts += ModelPart(PrimitiveShape.OCTAHEDRON, PartMaterialRole.CYAN_ENERGY, sx = 0.046f, sy = 0.046f, sz = 0.046f, px = 0.026f, py = 0.006f, pz = -0.04f, additive = true)
                parts += ModelPart(PrimitiveShape.OCTAHEDRON, PartMaterialRole.CYAN_ENERGY, sx = 0.046f, sy = 0.046f, sz = 0.046f, px = -0.026f, py = 0.006f, pz = -0.04f, additive = true)
                // Glowing Side Plasma Conduits along Receiver
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.CYAN_ENERGY, sx = 0.008f, sy = 0.24f, sz = 0.008f, px = -0.028f, py = -0.004f, pz = -0.18f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.CYAN_ENERGY, sx = 0.008f, sy = 0.24f, sz = 0.008f, px = 0.028f, py = -0.004f, pz = -0.18f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.CYAN_ENERGY, sx = 0.013f, sy = 0.245f, sz = 0.013f, px = -0.028f, py = -0.004f, pz = -0.18f, rx = halfPi, additive = true)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.CYAN_ENERGY, sx = 0.013f, sy = 0.245f, sz = 0.013f, px = 0.028f, py = -0.004f, pz = -0.18f, rx = halfPi, additive = true)
                // Glowing Charging Handle
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.TITANIUM, PartAttachGroup.CHARGING, sx = 0.026f, sy = 0.011f, sz = 0.014f, px = 0.032f, py = 0.015f, pz = 0f)
                parts += ModelPart(PrimitiveShape.OCTAHEDRON, PartMaterialRole.CYAN_ENERGY, PartAttachGroup.CHARGING, sx = 0.016f, sy = 0.018f, sz = 0.018f, px = 0.049f, py = 0.015f, pz = 0f)
                parts += ModelPart(PrimitiveShape.OCTAHEDRON, PartMaterialRole.CYAN_ENERGY, PartAttachGroup.CHARGING, sx = 0.024f, sy = 0.026f, sz = 0.026f, px = 0.049f, py = 0.015f, pz = 0f, additive = true)
                // Handguard + Barrel + Plasma Containment Rings + Winged Magma Muzzle Brake
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.OBSIDIAN, sx = 0.046f, sy = 0.038f, sz = 0.28f, px = 0f, py = -0.004f, pz = -0.255f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.CYAN_ENERGY, sx = 0.022f, sy = 0.007f, sz = 0.25f, px = 0f, py = -0.024f, pz = -0.255f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.CYAN_ENERGY, sx = 0.028f, sy = 0.011f, sz = 0.255f, px = 0f, py = -0.024f, pz = -0.255f, additive = true)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.TITANIUM, sx = 0.024f, sy = 0.37f, sz = 0.024f, px = 0f, py = 0.005f, pz = -0.52f, rx = halfPi)
                for (ringIdx in 0 until 3) {
                    val rPosZ = -0.43f - ringIdx * 0.075f
                    parts += ModelPart(PrimitiveShape.RING, PartMaterialRole.CYAN_ENERGY, sx = 0.044f, sy = 0.044f, sz = 0.012f, px = 0f, py = 0.005f, pz = rPosZ)
                    parts += ModelPart(PrimitiveShape.RING, PartMaterialRole.VIOLET_PLASMA, sx = 0.052f, sy = 0.052f, sz = 0.016f, px = 0f, py = 0.005f, pz = rPosZ, additive = true)
                }
                parts += ModelPart(PrimitiveShape.WEDGE, PartMaterialRole.TITANIUM, sx = 0.032f, sy = 0.034f, sz = 0.09f, px = 0f, py = 0.024f, pz = -0.64f, rx = -0.18f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.MAGMA_TIP, sx = 0.026f, sy = 0.011f, sz = 0.056f, px = 0f, py = 0.014f, pz = -0.655f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.MAGMA_TIP, sx = 0.034f, sy = 0.016f, sz = 0.062f, px = 0f, py = 0.014f, pz = -0.655f, additive = true)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.CYAN_ENERGY, sx = 0.018f, sy = 0.014f, sz = 0.036f, px = 0f, py = 0.002f, pz = -0.682f, additive = true)
                // Trigger Guard, Glowing Stock Core & Grip
                parts += ModelPart(PrimitiveShape.RING, PartMaterialRole.TITANIUM, sx = 0.036f, sy = 0.032f, sz = 0.012f, px = 0f, py = -0.032f, pz = 0.048f, ry = halfPi)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.OBSIDIAN, sx = 0.034f, sy = 0.052f, sz = 0.22f, px = 0f, py = -0.02f, pz = 0.24f, rx = 0.14f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.VIOLET_PLASMA, sx = 0.016f, sy = 0.024f, sz = 0.165f, px = 0f, py = -0.016f, pz = 0.24f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.VIOLET_PLASMA, sx = 0.022f, sy = 0.030f, sz = 0.17f, px = 0f, py = -0.016f, pz = 0.24f, additive = true)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.TITANIUM, sx = 0.038f, sy = 0.105f, sz = 0.018f, px = 0f, py = -0.044f, pz = 0.355f)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.TITANIUM, sx = 0.01f, sy = 0.21f, sz = 0.01f, px = 0f, py = 0.024f, pz = 0.24f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.POLYMER, sx = 0.032f, sy = 0.10f, sz = 0.04f, px = 0f, py = -0.068f, pz = 0.095f, rx = -0.3f)
                // Radiant Crystalline Banana Mag + Inner Glowing Plasma Veins
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.CRYSTAL_MAG, PartAttachGroup.MAG, sx = 0.03f, sy = 0.10f, sz = 0.058f, px = 0f, py = -0.032f, pz = 0f, rx = 0.14f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.CRYSTAL_MAG, PartAttachGroup.MAG, sx = 0.03f, sy = 0.10f, sz = 0.056f, px = 0f, py = -0.11f, pz = -0.03f, rx = 0.42f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.CRYSTAL_CORE, PartAttachGroup.MAG, sx = 0.018f, sy = 0.125f, sz = 0.032f, px = 0f, py = -0.08f, pz = -0.02f, rx = 0.32f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.CYAN_ENERGY, PartAttachGroup.MAG, sx = 0.024f, sy = 0.13f, sz = 0.038f, px = 0f, py = -0.08f, pz = -0.02f, rx = 0.32f, additive = true)
                for (c in 0 until 4) {
                    parts += ModelPart(
                        PrimitiveShape.OCTAHEDRON, PartMaterialRole.CRYSTAL_MAG, PartAttachGroup.MAG,
                        sx = 0.030f, sy = 0.050f, sz = 0.034f,
                        px = 0f, py = -0.018f - c * 0.034f, pz = -0.036f - c * 0.014f,
                        rx = 0.35f + c * 0.12f, ry = 0.4f * c, rz = 0.2f
                    )
                    parts += ModelPart(
                        PrimitiveShape.OCTAHEDRON, PartMaterialRole.VIOLET_PLASMA, PartAttachGroup.MAG,
                        sx = 0.038f, sy = 0.058f, sz = 0.042f,
                        px = 0f, py = -0.018f - c * 0.034f, pz = -0.036f - c * 0.014f,
                        rx = 0.35f + c * 0.12f, ry = 0.4f * c, rz = 0.2f, additive = true
                    )
                }
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.TITANIUM, PartAttachGroup.MAG, sx = 0.034f, sy = 0.016f, sz = 0.068f, px = 0f, py = -0.16f, pz = -0.062f, rx = -0.35f)
                // Mythic Holo Sight with Cyan Edge Rails
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.TITANIUM, sx = 0.044f, sy = 0.008f, sz = 0.072f, px = 0f, py = 0.048f, pz = 0f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.OBSIDIAN, sx = 0.0045f, sy = 0.038f, sz = 0.062f, px = -0.02f, py = 0.07f, pz = -0.002f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.OBSIDIAN, sx = 0.0045f, sy = 0.038f, sz = 0.062f, px = 0.02f, py = 0.07f, pz = -0.002f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.CYAN_ENERGY, sx = 0.003f, sy = 0.003f, sz = 0.058f, px = -0.0205f, py = 0.088f, pz = -0.002f, additive = true)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.CYAN_ENERGY, sx = 0.003f, sy = 0.003f, sz = 0.058f, px = 0.0205f, py = 0.088f, pz = -0.002f, additive = true)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.TITANIUM, sx = 0.045f, sy = 0.0045f, sz = 0.052f, px = 0f, py = 0.089f, pz = -0.002f)
                parts += ModelPart(PrimitiveShape.SPHERE, PartMaterialRole.RETICLE, sx = 0.0036f, sy = 0.0036f, sz = 0.0036f, px = 0f, py = 0.069f, pz = -0.006f, additive = true)
            }
            WeaponId.P90 -> {
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.SKIN, sx = 0.054f, sy = 0.095f, sz = 0.44f, px = 0f, py = -0.008f, pz = 0.015f)
                parts += ModelPart(PrimitiveShape.WEDGE, PartMaterialRole.SKIN, sx = 0.052f, sy = 0.054f, sz = 0.09f, px = 0f, py = 0.004f, pz = -0.22f, ry = PI.toFloat())
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.POLYMER, sx = 0.036f, sy = 0.078f, sz = 0.042f, px = 0f, py = -0.038f, pz = 0.01f)
                parts += ModelPart(PrimitiveShape.RING, PartMaterialRole.POLYMER, sx = 0.034f, sy = 0.032f, sz = 0.014f, px = 0f, py = -0.032f, pz = -0.048f, ry = halfPi)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.POLYMER, sx = 0.056f, sy = 0.095f, sz = 0.022f, px = 0f, py = -0.012f, pz = 0.225f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.038f, sy = 0.028f, sz = 0.165f, px = 0f, py = 0.058f, pz = -0.12f)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.CHROME_STEEL, PartAttachGroup.CHARGING, sx = 0.012f, sy = 0.024f, sz = 0.012f, px = -0.028f, py = 0.032f, pz = 0f, rz = halfPi)
                // Top Translucent P90 Mag with Visible Stacked Brass 5.7mm Rounds
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.AMBER_MAG, PartAttachGroup.MAG, sx = 0.046f, sy = 0.026f, sz = 0.24f, px = 0f, py = 0f, pz = 0f)
                for (r in 0 until 8) {
                    parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.BRASS_ROUND, PartAttachGroup.MAG, sx = 0.008f, sy = 0.032f, sz = 0.008f, px = 0f, py = 0f, pz = -0.085f + r * 0.022f, rz = halfPi)
                }
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.SKIN, PartAttachGroup.MAG, sx = 0.048f, sy = 0.028f, sz = 0.032f, px = 0f, py = 0.002f, pz = 0.11f)
                // Suppressor + Collar
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.042f, sy = 0.165f, sz = 0.042f, px = 0f, py = 0.026f, pz = -0.35f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.BRUSHED_STEEL, sx = 0.046f, sy = 0.02f, sz = 0.046f, px = 0f, py = 0.026f, pz = -0.275f, rx = halfPi)
                // Micro Reflex
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.036f, sy = 0.007f, sz = 0.054f, px = 0f, py = 0.078f, pz = -0.12f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.0038f, sy = 0.03f, sz = 0.036f, px = -0.0165f, py = 0.095f, pz = -0.12f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.0038f, sy = 0.03f, sz = 0.036f, px = 0.0165f, py = 0.095f, pz = -0.12f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.0368f, sy = 0.0038f, sz = 0.036f, px = 0f, py = 0.11f, pz = -0.12f)
                parts += ModelPart(PrimitiveShape.QUAD, PartMaterialRole.OPTIC_COATED, sx = 0.028f, sy = 0.026f, sz = 0.002f, px = 0f, py = 0.095f, pz = -0.132f)
                parts += ModelPart(PrimitiveShape.SPHERE, PartMaterialRole.RETICLE, sx = 0.0036f, sy = 0.0036f, sz = 0.0036f, px = 0f, py = 0.095f, pz = -0.12f, additive = true)
            }
            WeaponId.SHOTGUN -> {
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.SKIN, sx = 0.052f, sy = 0.058f, sz = 0.25f, px = 0f, py = 0.004f, pz = 0f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.CHROME_STEEL, sx = 0.054f, sy = 0.022f, sz = 0.068f, px = 0.005f, py = 0.014f, pz = -0.02f)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.030f, sy = 0.51f, sz = 0.030f, px = 0f, py = 0.018f, pz = -0.38f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.026f, sy = 0.43f, sz = 0.026f, px = 0f, py = -0.014f, pz = -0.34f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.BRUSHED_STEEL, sx = 0.032f, sy = 0.052f, sz = 0.022f, px = 0f, py = 0.002f, pz = -0.52f)
                // Ribbed Tactical Pump Forend
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.POLYMER, PartAttachGroup.CHARGING, sx = 0.050f, sy = 0.165f, sz = 0.050f, px = 0f, py = -0.015f, pz = 0f, rx = halfPi)
                for (rib in 0..4) {
                    parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, PartAttachGroup.CHARGING, sx = 0.053f, sy = 0.008f, sz = 0.053f, px = 0f, py = -0.015f, pz = -0.05f + rib * 0.025f, rx = halfPi)
                }
                // Trigger Guard + Stock + Grip
                parts += ModelPart(PrimitiveShape.RING, PartMaterialRole.DARK_STEEL, sx = 0.036f, sy = 0.030f, sz = 0.012f, px = 0f, py = -0.032f, pz = 0.055f, ry = halfPi)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.SKIN, sx = 0.042f, sy = 0.072f, sz = 0.24f, px = 0f, py = -0.035f, pz = 0.25f, rx = 0.25f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.POLYMER, sx = 0.044f, sy = 0.088f, sz = 0.03f, px = 0f, py = -0.068f, pz = 0.37f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.POLYMER, sx = 0.034f, sy = 0.095f, sz = 0.042f, px = 0f, py = -0.065f, pz = 0.1f, rx = -0.3f)
                // Ghost Ring Rear Sight & Fiber Bead
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.024f, sy = 0.006f, sz = 0.16f, px = 0f, py = 0.038f, pz = 0.01f)
                parts += ModelPart(PrimitiveShape.RING, PartMaterialRole.DARK_STEEL, sx = 0.028f, sy = 0.028f, sz = 0.009f, px = 0f, py = 0.054f, pz = 0.06f)
                parts += ModelPart(PrimitiveShape.SPHERE, PartMaterialRole.RETICLE, sx = 0.0055f, sy = 0.0055f, sz = 0.0055f, px = 0f, py = 0.049f, pz = -0.59f, additive = true)
                // Side Shell Caddy with Brass Rims
                for (s in 0 until 4) {
                    parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.SHELL_RED, PartAttachGroup.MAG, sx = 0.018f, sy = 0.052f, sz = 0.018f, px = 0f, py = 0f, pz = -0.035f + s * 0.023f)
                    parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.BRASS_ROUND, PartAttachGroup.MAG, sx = 0.019f, sy = 0.016f, sz = 0.019f, px = 0f, py = -0.022f, pz = -0.035f + s * 0.023f)
                }
            }
            WeaponId.AWP -> {
                // Accuracy International Sculpted Chassis + Sloped Cheek Rest
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.SKIN, sx = 0.052f, sy = 0.054f, sz = 0.39f, px = 0f, py = -0.008f, pz = 0.04f)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.048f, sy = 0.265f, sz = 0.048f, px = 0f, py = 0.026f, pz = 0f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.CHROME_STEEL, sx = 0.020f, sy = 0.016f, sz = 0.088f, px = 0.017f, py = 0.030f, pz = -0.01f)
                // Bolt Handle + Oversized Bolt Knob
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.CHROME_STEEL, PartAttachGroup.CHARGING, sx = 0.012f, sy = 0.052f, sz = 0.012f, px = 0.032f, py = 0.02f, pz = 0f, rz = 1.2f)
                parts += ModelPart(PrimitiveShape.SPHERE, PartMaterialRole.DARK_STEEL, PartAttachGroup.CHARGING, sx = 0.028f, sy = 0.028f, sz = 0.028f, px = 0.054f, py = 0.008f, pz = 0.005f)
                // Heavy Barrel + Baffled Muzzle Brake
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.032f, sy = 0.56f, sz = 0.032f, px = 0f, py = 0.024f, pz = -0.43f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.046f, sy = 0.038f, sz = 0.082f, px = 0f, py = 0.024f, pz = -0.75f)
                parts += ModelPart(PrimitiveShape.CUBE, PartMaterialRole.BRUSHED_STEEL, sx = 0.048f, sy = 0.014f, sz = 0.012f, px = 0f, py = 0.024f, pz = -0.73f)
                parts += ModelPart(PrimitiveShape.CUBE, PartMaterialRole.BRUSHED_STEEL, sx = 0.048f, sy = 0.014f, sz = 0.012f, px = 0f, py = 0.024f, pz = -0.76f)
                // Folding Bipod with Rubber Feet
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.018f, sy = 0.16f, sz = 0.018f, px = -0.028f, py = -0.036f, pz = -0.34f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.018f, sy = 0.16f, sz = 0.018f, px = 0.028f, py = -0.036f, pz = -0.34f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.POLYMER, sx = 0.026f, sy = 0.024f, sz = 0.026f, px = -0.028f, py = -0.036f, pz = -0.42f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.POLYMER, sx = 0.026f, sy = 0.024f, sz = 0.026f, px = 0.028f, py = -0.036f, pz = -0.42f, rx = halfPi)
                // Stock + Adjustable Cheekpiece + Trigger Guard + Mag
                parts += ModelPart(PrimitiveShape.RING, PartMaterialRole.DARK_STEEL, sx = 0.038f, sy = 0.032f, sz = 0.012f, px = 0f, py = -0.038f, pz = 0.085f, ry = halfPi)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.SKIN, sx = 0.046f, sy = 0.068f, sz = 0.24f, px = 0f, py = -0.018f, pz = 0.29f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.POLYMER, sx = 0.042f, sy = 0.028f, sz = 0.105f, px = 0f, py = 0.028f, pz = 0.28f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.POLYMER, sx = 0.048f, sy = 0.105f, sz = 0.024f, px = 0f, py = -0.024f, pz = 0.415f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.POLYMER, sx = 0.034f, sy = 0.10f, sz = 0.042f, px = 0f, py = -0.065f, pz = 0.13f, rx = -0.22f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, PartAttachGroup.MAG, sx = 0.036f, sy = 0.082f, sz = 0.074f, px = 0f, py = -0.02f, pz = 0f)
                // Precision Sniper Scope (Rail + Twin Rings + Turrets + Flared Bell + Coated Emerald Lens)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.024f, sy = 0.008f, sz = 0.185f, px = 0f, py = 0.056f, pz = -0.01f)
                parts += ModelPart(PrimitiveShape.RING, PartMaterialRole.DARK_STEEL, sx = 0.056f, sy = 0.056f, sz = 0.022f, px = 0f, py = 0.086f, pz = 0.05f)
                parts += ModelPart(PrimitiveShape.RING, PartMaterialRole.DARK_STEEL, sx = 0.056f, sy = 0.056f, sz = 0.022f, px = 0f, py = 0.086f, pz = -0.07f)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.038f, sy = 0.26f, sz = 0.038f, px = 0f, py = 0.086f, pz = -0.01f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.BRUSHED_STEEL, sx = 0.022f, sy = 0.020f, sz = 0.022f, px = 0f, py = 0.112f, pz = -0.01f)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.BRUSHED_STEEL, sx = 0.020f, sy = 0.020f, sz = 0.020f, px = 0.024f, py = 0.086f, pz = -0.01f, rz = halfPi)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.064f, sy = 0.09f, sz = 0.064f, px = 0f, py = 0.086f, pz = -0.19f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.OPTIC_COATED, sx = 0.048f, sy = 0.004f, sz = 0.048f, px = 0f, py = 0.086f, pz = 0.131f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.OPTIC_COATED, sx = 0.056f, sy = 0.004f, sz = 0.056f, px = 0f, py = 0.086f, pz = -0.236f, rx = halfPi)
            }
            WeaponId.DEAGLE -> {
                // Machined Frame + Under-Barrel Picatinny Rail
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.038f, sy = 0.028f, sz = 0.24f, px = 0f, py = 0f, pz = -0.035f)
                parts += ModelPart(PrimitiveShape.RING, PartMaterialRole.DARK_STEEL, sx = 0.032f, sy = 0.026f, sz = 0.012f, px = 0f, py = -0.028f, pz = 0.006f, ry = halfPi)
                // Iconic Triangular Slide + Chrome Exposed Barrel + Tritium Sights
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.SKIN, PartAttachGroup.CHARGING, sx = 0.036f, sy = 0.032f, sz = 0.22f, px = 0f, py = 0.028f, pz = -0.04f)
                parts += ModelPart(PrimitiveShape.WEDGE, PartMaterialRole.SKIN, PartAttachGroup.CHARGING, sx = 0.034f, sy = 0.026f, sz = 0.045f, px = 0f, py = 0.026f, pz = -0.155f, ry = PI.toFloat())
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.CHROME_STEEL, PartAttachGroup.CHARGING, sx = 0.021f, sy = 0.105f, sz = 0.021f, px = 0f, py = 0.034f, pz = -0.03f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, PartAttachGroup.CHARGING, sx = 0.007f, sy = 0.011f, sz = 0.014f, px = -0.0085f, py = 0.052f, pz = 0.054f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, PartAttachGroup.CHARGING, sx = 0.007f, sy = 0.011f, sz = 0.014f, px = 0.0085f, py = 0.052f, pz = 0.054f)
                parts += ModelPart(PrimitiveShape.SPHERE, PartMaterialRole.RETICLE, PartAttachGroup.CHARGING, sx = 0.0028f, sy = 0.0028f, sz = 0.0028f, px = -0.0085f, py = 0.053f, pz = 0.062f, additive = true)
                parts += ModelPart(PrimitiveShape.SPHERE, PartMaterialRole.RETICLE, PartAttachGroup.CHARGING, sx = 0.0028f, sy = 0.0028f, sz = 0.0028f, px = 0.0085f, py = 0.053f, pz = 0.062f, additive = true)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, PartAttachGroup.CHARGING, sx = 0.0045f, sy = 0.011f, sz = 0.012f, px = 0f, py = 0.050f, pz = -0.14f)
                parts += ModelPart(PrimitiveShape.SPHERE, PartMaterialRole.RETICLE, PartAttachGroup.CHARGING, sx = 0.0036f, sy = 0.0036f, sz = 0.0036f, px = 0f, py = 0.052f, pz = -0.133f, additive = true)
                // Grip & Chrome Mag
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.POLYMER, sx = 0.036f, sy = 0.11f, sz = 0.05f, px = 0f, py = -0.062f, pz = 0.044f, rx = -0.26f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.CHROME_STEEL, PartAttachGroup.MAG, sx = 0.022f, sy = 0.11f, sz = 0.04f, px = 0f, py = 0f, pz = 0f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.POLYMER, PartAttachGroup.MAG, sx = 0.034f, sy = 0.014f, sz = 0.048f, px = 0f, py = -0.062f, pz = 0.008f)
            }
            WeaponId.MP5 -> {
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.SKIN, sx = 0.046f, sy = 0.052f, sz = 0.25f, px = 0f, py = 0.004f, pz = -0.01f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.CHROME_STEEL, sx = 0.050f, sy = 0.018f, sz = 0.052f, px = 0.005f, py = 0.012f, pz = -0.02f)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.030f, sy = 0.25f, sz = 0.030f, px = 0f, py = 0.034f, pz = -0.11f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.POLYMER, PartAttachGroup.CHARGING, sx = 0.013f, sy = 0.026f, sz = 0.013f, px = -0.034f, py = 0.042f, pz = 0f, rz = halfPi)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.POLYMER, sx = 0.048f, sy = 0.046f, sz = 0.165f, px = 0f, py = 0.002f, pz = -0.19f)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.042f, sy = 0.19f, sz = 0.042f, px = 0f, py = 0.008f, pz = -0.35f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.BRUSHED_STEEL, sx = 0.045f, sy = 0.018f, sz = 0.045f, px = 0f, py = 0.008f, pz = -0.27f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.RING, PartMaterialRole.POLYMER, sx = 0.032f, sy = 0.028f, sz = 0.012f, px = 0f, py = -0.030f, pz = 0.032f, ry = halfPi)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.POLYMER, sx = 0.034f, sy = 0.098f, sz = 0.04f, px = 0f, py = -0.066f, pz = 0.072f, rx = -0.25f)
                // Stock Rails + Buttpad
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.007f, sy = 0.011f, sz = 0.18f, px = -0.023f, py = 0.006f, pz = 0.18f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.007f, sy = 0.011f, sz = 0.18f, px = 0.023f, py = 0.006f, pz = 0.18f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.SKIN, sx = 0.042f, sy = 0.092f, sz = 0.024f, px = 0f, py = -0.01f, pz = 0.27f)
                // Curved MP5 Mag
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.SKIN, PartAttachGroup.MAG, sx = 0.024f, sy = 0.095f, sz = 0.04f, px = 0f, py = -0.02f, pz = 0f, rx = 0.15f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.SKIN, PartAttachGroup.MAG, sx = 0.024f, sy = 0.09f, sz = 0.038f, px = 0f, py = -0.10f, pz = -0.026f, rx = 0.36f)
                // Hollow Red Dot
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.022f, sy = 0.008f, sz = 0.07f, px = 0f, py = 0.054f, pz = 0.005f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.004f, sy = 0.034f, sz = 0.052f, px = -0.018f, py = 0.074f, pz = 0f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.004f, sy = 0.034f, sz = 0.052f, px = 0.018f, py = 0.074f, pz = 0f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.04f, sy = 0.004f, sz = 0.052f, px = 0f, py = 0.092f, pz = 0f)
                parts += ModelPart(PrimitiveShape.QUAD, PartMaterialRole.OPTIC_COATED, sx = 0.030f, sy = 0.030f, sz = 0.002f, px = 0f, py = 0.074f, pz = -0.018f)
                parts += ModelPart(PrimitiveShape.SPHERE, PartMaterialRole.RETICLE, sx = 0.0036f, sy = 0.0036f, sz = 0.0036f, px = 0f, py = 0.074f, pz = -0.002f, additive = true)
            }
        }
        if (mount.chargingRestZ > 999f) parts.clear()
        return parts
    }

    private fun buildMeleeParts(id: MeleeId): List<ModelPart> {
        val parts = ArrayList<ModelPart>()
        when (id) {
            MeleeId.KNIFE -> {
                // Tactical Paracord-Wrapped Handle + Skull-Crusher Pommel + Lanyard Ring
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.PARACORD_WRAP, sx = 0.024f, sy = 0.031f, sz = 0.128f, px = 0f, py = 0f, pz = 0f)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.DARK_STEEL, sx = 0.028f, sy = 0.018f, sz = 0.028f, px = 0f, py = 0f, pz = 0.072f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.RING, PartMaterialRole.CHROME_STEEL, sx = 0.020f, sy = 0.020f, sz = 0.008f, px = 0f, py = 0f, pz = 0.090f, ry = halfPi)
                // Dual-Quillon Tactical Guard Bolster
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.020f, sy = 0.074f, sz = 0.017f, px = 0f, py = 0.004f, pz = -0.064f)
                parts += ModelPart(PrimitiveShape.WEDGE, PartMaterialRole.CHROME_STEEL, sx = 0.015f, sy = 0.019f, sz = 0.024f, px = 0f, py = -0.026f, pz = -0.064f, ry = PI.toFloat())
                parts += ModelPart(PrimitiveShape.WEDGE, PartMaterialRole.CHROME_STEEL, sx = 0.015f, sy = 0.015f, sz = 0.020f, px = 0f, py = 0.032f, pz = -0.064f, ry = PI.toFloat())
                // Swept Bowie Clip-Point Damascus Blade + Recessed Fuller + Spine Serrations
                parts += ModelPart(PrimitiveShape.BLADE_CLIP_POINT, PartMaterialRole.DAMASCUS_STEEL, sx = 0.0095f, sy = 0.044f, sz = 0.275f, px = 0f, py = 0.005f, pz = -0.208f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.0105f, sy = 0.006f, sz = 0.135f, px = 0f, py = 0.011f, pz = -0.160f)
                for (tooth in 0..4) {
                    parts += ModelPart(PrimitiveShape.WEDGE, PartMaterialRole.CHROME_STEEL, sx = 0.007f, sy = 0.0055f, sz = 0.012f, px = 0f, py = 0.026f, pz = -0.096f - tooth * 0.019f)
                }
            }
            MeleeId.WRENCH -> {
                // Forged I-Beam Handle + Textured Red/Polymer Grip + Lanyard Loop
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.CHROME_STEEL, sx = 0.020f, sy = 0.032f, sz = 0.28f, px = 0f, py = 0f, pz = 0.015f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.024f, sy = 0.014f, sz = 0.13f, px = 0f, py = 0f, pz = -0.035f)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.SHELL_RED, sx = 0.038f, sy = 0.135f, sz = 0.038f, px = 0f, py = 0f, pz = 0.095f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.POLYMER, sx = 0.040f, sy = 0.024f, sz = 0.040f, px = 0f, py = 0f, pz = 0.042f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.RING, PartMaterialRole.CHROME_STEEL, sx = 0.030f, sy = 0.030f, sz = 0.012f, px = 0f, py = 0f, pz = 0.172f, ry = halfPi)
                // Open Two-Jaw C-Shaped Heavy Pipe Wrench Head (Clear Jaw Gap + Serrated Teeth + Brass Worm Nut)
                // Jaw Collar / Back Spine
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.030f, sy = 0.072f, sz = 0.046f, px = 0f, py = 0.016f, pz = -0.145f)
                // Knurled Brass Worm-Gear Adjustment Wheel nestled in Jaw Collar
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.BRASS_ROUND, sx = 0.034f, sy = 0.028f, sz = 0.034f, px = 0f, py = 0.008f, pz = -0.145f, rx = halfPi)
                // Lower Fixed Heel Jaw protruding forward
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.BRUSHED_STEEL, sx = 0.026f, sy = 0.022f, sz = 0.074f, px = 0f, py = -0.018f, pz = -0.190f)
                // Upper Adjustable Hook Jaw Arm + Curved Downward Tip (leaves bold open C-gap from y=-0.006 to +0.030)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.BRUSHED_STEEL, sx = 0.026f, sy = 0.022f, sz = 0.092f, px = 0f, py = 0.044f, pz = -0.200f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.CHROME_STEEL, sx = 0.025f, sy = 0.032f, sz = 0.024f, px = 0f, py = 0.026f, pz = -0.236f, rx = 0.18f)
                // Serrated Gripping Teeth on both inner jaw faces
                for (t in 0..2) {
                    val tz = -0.182f - t * 0.018f
                    parts += ModelPart(PrimitiveShape.WEDGE, PartMaterialRole.DARK_STEEL, sx = 0.022f, sy = 0.008f, sz = 0.012f, px = 0f, py = -0.004f, pz = tz)
                    parts += ModelPart(PrimitiveShape.WEDGE, PartMaterialRole.DARK_STEEL, sx = 0.022f, sy = 0.008f, sz = 0.012f, px = 0f, py = 0.030f, pz = tz, rx = PI.toFloat())
                }
            }
            MeleeId.KATANA -> {
                // Braided Tsuka-ito Grip + Diamond Wraps + Brass Menuki + Kashira Pommel
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.PARACORD_WRAP, sx = 0.030f, sy = 0.23f, sz = 0.030f, px = 0f, py = 0f, pz = 0.04f, rx = halfPi)
                for (w in -2..5) {
                    val wz = w * 0.024f
                    parts += ModelPart(PrimitiveShape.RING, PartMaterialRole.SKIN, sx = 0.033f, sy = 0.033f, sz = 0.010f, px = 0f, py = 0f, pz = wz)
                }
                parts += ModelPart(PrimitiveShape.OCTAHEDRON, PartMaterialRole.BRASS_ROUND, sx = 0.010f, sy = 0.012f, sz = 0.018f, px = -0.015f, py = 0.002f, pz = 0.025f)
                parts += ModelPart(PrimitiveShape.OCTAHEDRON, PartMaterialRole.BRASS_ROUND, sx = 0.010f, sy = 0.012f, sz = 0.018f, px = 0.015f, py = 0.002f, pz = 0.065f)
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.BRASS_ROUND, sx = 0.032f, sy = 0.018f, sz = 0.032f, px = 0f, py = 0f, pz = 0.168f, rx = halfPi)
                // Ornate Tsuba Handguard + Brass Habaki Collar
                parts += ModelPart(PrimitiveShape.CYLINDER, PartMaterialRole.BRASS_ROUND, sx = 0.094f, sy = 0.008f, sz = 0.094f, px = 0f, py = 0f, pz = -0.082f, rx = halfPi)
                parts += ModelPart(PrimitiveShape.RING, PartMaterialRole.DARK_STEEL, sx = 0.098f, sy = 0.098f, sz = 0.010f, px = 0f, py = 0f, pz = -0.082f)
                parts += ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.BRASS_ROUND, sx = 0.015f, sy = 0.032f, sz = 0.030f, px = 0f, py = 0.006f, pz = -0.104f)
                // Swept Shinogi-zukuri Damascus Blade + Chrome Hamon Spine Accent
                parts += ModelPart(PrimitiveShape.BLADE_KATANA, PartMaterialRole.DAMASCUS_STEEL, sx = 0.009f, sy = 0.038f, sz = 0.68f, px = 0f, py = 0.025f, pz = -0.45f, rx = -0.045f)
                parts += ModelPart(PrimitiveShape.BLADE_KATANA, PartMaterialRole.CHROME_STEEL, sx = 0.0045f, sy = 0.022f, sz = 0.66f, px = 0f, py = 0.018f, pz = -0.445f, rx = -0.045f)
            }
        }
        return parts
    }

    private fun buildMedkitParts(): List<ModelPart> = listOf(
        ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.MEDKIT_WHITE, sx = 0.21f, sy = 0.095f, sz = 0.16f, px = 0f, py = 0f, pz = 0f, rx = -0.42f, ry = 0.08f, rz = 0.06f),
        ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.DARK_STEEL, sx = 0.216f, sy = 0.014f, sz = 0.168f, px = 0f, py = 0f, pz = 0f, rx = -0.42f, ry = 0.08f, rz = 0.06f),
        ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.MEDKIT_RED, sx = 0.026f, sy = 0.008f, sz = 0.076f, px = 0f, py = 0.05f, pz = -0.018f, rx = -0.42f, ry = 0.08f, rz = 0.06f),
        ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.MEDKIT_RED, sx = 0.076f, sy = 0.008f, sz = 0.026f, px = 0f, py = 0.05f, pz = -0.018f, rx = -0.42f, ry = 0.08f, rz = 0.06f),
        ModelPart(PrimitiveShape.CHAMFER_CUBE, PartMaterialRole.MEDKIT_BIO, sx = 0.062f, sy = 0.008f, sz = 0.01f, px = 0f, py = 0.025f, pz = 0.048f, rx = -0.42f, ry = 0.08f, rz = 0.06f)
    )
}
