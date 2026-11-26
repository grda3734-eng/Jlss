package com.example.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.opengl.GLES30
import android.opengl.GLUtils
import com.example.engine.MatTag
import com.example.model.SkinId
import com.example.model.Team
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class TextureStore {
    val mapTextures = HashMap<MatTag, Int>()
    val skinTextures = HashMap<SkinId, Int>()

    var gunMetalTex = 0
    var chromeSteelTex = 0
    var damascusBladeTex = 0
    var paracordWrapTex = 0
    var opticLensTex = 0
    var carbonFiberTex = 0
    var brassTex = 0
    var polymerTex = 0
    var woodOakTex = 0
    var sleeveTex = 0
    var gloveTex = 0
    var fleshTex = 0
    var forearmSkinTex = 0
    var multicamTex = 0
    var urbanCamoTex = 0
    var molleVestTex = 0
    var skullMaskTex = 0
    var halfMaskTex = 0
    var visorReflectTex = 0
    var combatBootTex = 0
    var watchDialTex = 0
    var whiteTex = 0
    var contactShadowTex = 0
    var muzzleFlashTex = 0
    var smokePuffTex = 0

    private val allOwnedTextures = ArrayList<Int>()

    private var noiseLut: ByteArray? = null

    fun resetState() {
        mapTextures.clear()
        skinTextures.clear()
        allOwnedTextures.clear()
        gunMetalTex = 0
        chromeSteelTex = 0
        damascusBladeTex = 0
        paracordWrapTex = 0
        opticLensTex = 0
        carbonFiberTex = 0
        brassTex = 0
        polymerTex = 0
        woodOakTex = 0
        sleeveTex = 0
        gloveTex = 0
        fleshTex = 0
        forearmSkinTex = 0
        multicamTex = 0
        urbanCamoTex = 0
        molleVestTex = 0
        skullMaskTex = 0
        halfMaskTex = 0
        visorReflectTex = 0
        combatBootTex = 0
        watchDialTex = 0
        whiteTex = 0
        contactShadowTex = 0
        muzzleFlashTex = 0
        smokePuffTex = 0
    }

    fun initMinimal() {
        if (whiteTex == 0) {
            whiteTex = createSolidTexture(0xFFFFFFFF.toInt())
        }
    }

    fun initWeaponTextures() {
        initMinimal()
        ensureNoiseLut()
        gunMetalTex = uploadBitmap(genBrushedMetal(256, base = 0xFF4F5762.toInt()), repeat = true)
        chromeSteelTex = uploadBitmap(genChromeSteel(256), repeat = true)
        damascusBladeTex = uploadBitmap(genDamascusSteel(256), repeat = false)
        paracordWrapTex = uploadBitmap(genParacordWrap(128), repeat = true)
        opticLensTex = uploadBitmap(genOpticLens(128), repeat = false, generateMipmaps = false)
        carbonFiberTex = uploadBitmap(genCarbonWeave(128), repeat = true)
        brassTex = uploadBitmap(genMachinedBrass(128), repeat = true)
        polymerTex = uploadBitmap(genPolymerGrip(128), repeat = true)
        woodOakTex = uploadBitmap(genWood(256, 0xFF7D502F.toInt(), 0xFF472711.toInt()), repeat = true)

        skinTextures[SkinId.MATTE_BLACK] = carbonFiberTex
        skinTextures[SkinId.GOLD] = uploadBitmap(genGoldCamo(256), repeat = true)
        skinTextures[SkinId.RED_TIGER] = uploadBitmap(genRedTiger(256), repeat = true)
        skinTextures[SkinId.CYBER_NEON] = uploadBitmap(genCyberNeon(256), repeat = true)
    }

    fun initCharacterAndVfxTextures() {
        initMinimal()
        ensureNoiseLut()
        multicamTex = uploadBitmap(genMulticamUniform(256), repeat = true)
        urbanCamoTex = uploadBitmap(genUrbanDigitalCamo(256), repeat = true)
        molleVestTex = uploadBitmap(genMolleVest(256), repeat = true)
        skullMaskTex = uploadBitmap(genGhostSkullBalaclava(256), repeat = false)
        halfMaskTex = uploadBitmap(genTacticalHalfMask(256), repeat = false)
        visorReflectTex = uploadBitmap(genBallisticVisor(128), repeat = false, generateMipmaps = false)
        combatBootTex = uploadBitmap(genCombatBoot(128), repeat = true)
        forearmSkinTex = uploadBitmap(genForearmSkin(128), repeat = true)
        sleeveTex = multicamTex
        gloveTex = uploadBitmap(genTacticalGlove(128), repeat = true)
        fleshTex = forearmSkinTex
        watchDialTex = uploadBitmap(genWatchDial(128), repeat = false, generateMipmaps = false)
        contactShadowTex = uploadBitmap(genRadialShadow(128), repeat = false, generateMipmaps = false)
        muzzleFlashTex = uploadBitmap(genStarburstFlash(128), repeat = false, generateMipmaps = false)
        smokePuffTex = uploadBitmap(genSmokePuff(128), repeat = false, generateMipmaps = false)
    }

    fun ensureMapTexturesFor(tags: Collection<MatTag>) {
        if (tags.isEmpty()) return
        ensureNoiseLut()
        for (tag in tags) {
            if (mapTextures.containsKey(tag)) continue
            val texId = when (tag) {
                MatTag.ASPHALT -> uploadBitmap(genAsphalt(256), repeat = true)
                MatTag.GRASS -> uploadBitmap(genGrass(256), repeat = true)
                MatTag.CURB -> uploadBitmap(genConcrete(256, 0xFF7A8087.toInt(), 18), repeat = true)
                MatTag.BLUE_STUCCO -> uploadBitmap(genStucco(256, 0xFF3E8BC2.toInt(), 18), repeat = true)
                MatTag.YELLOW_STUCCO -> uploadBitmap(genStucco(256, 0xFFD9AE48.toInt(), 18), repeat = true)
                MatTag.PLASTER -> uploadBitmap(genStucco(256, 0xFFE0DBD2.toInt(), 14), repeat = true)
                MatTag.OAK_FLOOR, MatTag.WOOD -> {
                    if (woodOakTex == 0) woodOakTex = uploadBitmap(genWood(256, 0xFF7D502F.toInt(), 0xFF472711.toInt()), repeat = true)
                    woodOakTex
                }
                MatTag.BRICK -> uploadBitmap(genBrick(256), repeat = true)
                MatTag.ROOF -> uploadBitmap(genCorrugatedRoof(256, 0xFF4F5864.toInt()), repeat = true)
                MatTag.TRIM_WHITE -> uploadBitmap(genStucco(128, 0xFFEBF0F5.toInt(), 8), repeat = true)
                MatTag.WINDOW -> uploadBitmap(genWindowGlass(128), repeat = false, generateMipmaps = false)
                MatTag.BARREL_RED -> uploadBitmap(genBarrel(128, 0xFFB92626.toInt(), 0xFFF3F6FA.toInt()), repeat = false)
                MatTag.BARREL_BLUE -> uploadBitmap(genBarrel(128, 0xFF2163A5.toInt(), 0xFFF3F6FA.toInt()), repeat = false)
                MatTag.BARREL_HAZARD, MatTag.HAZARD, MatTag.STRIPE_GOLD -> {
                    val haz = mapTextures[MatTag.BARREL_HAZARD] ?: uploadBitmap(genHazard(128), repeat = true).also {
                        mapTextures[MatTag.BARREL_HAZARD] = it
                    }
                    haz
                }
                MatTag.DOCK_CONCRETE -> uploadBitmap(genConcrete(256, 0xFF5D646D.toInt(), 22), repeat = true)
                MatTag.CONTAINER_RED -> uploadBitmap(genContainer(256, 0xFFA82C26.toInt()), repeat = true)
                MatTag.CONTAINER_BLUE -> uploadBitmap(genContainer(256, 0xFF255992.toInt()), repeat = true)
                MatTag.CONTAINER_YELLOW -> uploadBitmap(genContainer(256, 0xFFC89122.toInt()), repeat = true)
                MatTag.CONTAINER_GREEN -> uploadBitmap(genContainer(256, 0xFF2D764A.toInt()), repeat = true)
                MatTag.STEEL -> uploadBitmap(genBrushedMetal(256, base = 0xFF66707C.toInt()), repeat = true)
                MatTag.TREADPLATE -> uploadBitmap(genTreadplate(256), repeat = true)
                MatTag.CONCRETE_WALL -> uploadBitmap(genConcrete(256, 0xFF8C8F8D.toInt(), 20), repeat = true)
                MatTag.TILE -> uploadBitmap(genTile(256), repeat = true)
                MatTag.WATER -> uploadBitmap(genWater(128), repeat = true)
                MatTag.SANDSTONE -> uploadBitmap(genSandstone(256), repeat = true)
                MatTag.TERRACOTTA -> uploadBitmap(genStucco(256, 0xFFB86A4B.toInt(), 22), repeat = true)
                MatTag.AWNING_BLUE -> uploadBitmap(genAwning(128, 0xFF2563EB.toInt()), repeat = true)
                MatTag.AWNING_RED -> uploadBitmap(genAwning(128, 0xFFDC2626.toInt()), repeat = true)
                MatTag.TARGET_RED -> uploadBitmap(genTarget(128), repeat = false, generateMipmaps = false)
                MatTag.NUKETOWN_SIGN -> uploadBitmap(genNuketownSign(256, 128), repeat = false, generateMipmaps = false)
                MatTag.BUS_YELLOW -> uploadBitmap(genSchoolBusPanel(256), repeat = true)
                MatTag.CAR_TEAL -> uploadBitmap(genCarBodyPaint(256, 0xFF1D8394.toInt(), 0xFF39AEC0.toInt()), repeat = true)
                MatTag.CAR_RED -> uploadBitmap(genCarBodyPaint(256, 0xFFB4242A.toInt(), 0xFFDC454B.toInt()), repeat = true)
                MatTag.MILITARY_GREEN -> uploadBitmap(genMilitaryArmor(256), repeat = true)
                MatTag.TIRE_BLACK -> uploadBitmap(genTireTread(128), repeat = true)
                MatTag.GLASS_DARK -> uploadBitmap(genTintedWindshield(128), repeat = false, generateMipmaps = false)
                MatTag.CHROME -> {
                    if (chromeSteelTex == 0) chromeSteelTex = uploadBitmap(genChromeSteel(256), repeat = true)
                    chromeSteelTex
                }
                MatTag.CAR_GRILLE -> uploadBitmap(genCarGrille(128), repeat = true)
                MatTag.HEADLIGHT -> uploadBitmap(genHeadlight(128), repeat = false, generateMipmaps = false)
                MatTag.TAILLIGHT -> uploadBitmap(genTaillight(128), repeat = false, generateMipmaps = false)
                MatTag.WHEEL_RIM -> uploadBitmap(genAlloyWheelRim(128), repeat = false, generateMipmaps = false)
                MatTag.WOOD_CRATE -> uploadBitmap(genWoodCrate(256), repeat = false)
                MatTag.SANDBAG -> uploadBitmap(genSandbag(128), repeat = true)
                MatTag.STONE_PAVING -> uploadBitmap(genStonePaving(256), repeat = true)
                MatTag.DOOR_WOOD -> uploadBitmap(genWoodDoor(128), repeat = false)
                MatTag.METAL_SHUTTER -> uploadBitmap(genMetalShutter(128), repeat = true)
                MatTag.AC_UNIT -> uploadBitmap(genAcUnit(128), repeat = false, generateMipmaps = false)
                MatTag.CANVAS_OLIVE -> uploadBitmap(genCanvasOlive(128), repeat = true)
            }
            mapTextures[tag] = texId
        }
    }

    fun initAll() {
        initWeaponTextures()
        initCharacterAndVfxTextures()
        ensureMapTexturesFor(MatTag.entries)
        noiseLut = null
    }

    fun getSkinTex(skinId: SkinId): Int = skinTextures[skinId] ?: whiteTex

    fun createSolidTexture(argb: Int): Int {
        val bmp = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(argb)
        return uploadBitmap(bmp, repeat = true, generateMipmaps = false)
    }

    fun uploadBitmap(bmp: Bitmap, repeat: Boolean, generateMipmaps: Boolean = true): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val texId = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        val wrap = if (repeat) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap)
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_MIN_FILTER,
            if (generateMipmaps) GLES30.GL_LINEAR_MIPMAP_LINEAR else GLES30.GL_LINEAR
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        if (generateMipmaps) {
            GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        }
        bmp.recycle()
        allOwnedTextures.add(texId)
        return texId
    }

    fun updateDynamicTexture(existingTexId: Int, bmp: Bitmap): Int {
        val texId = if (existingTexId == 0) {
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            allOwnedTextures.add(ids[0])
            ids[0]
        } else {
            existingTexId
        }
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        bmp.recycle()
        return texId
    }

    fun createBotBadgeBitmap(name: String, hpPct: Float, team: Team): Bitmap {
        val bmp = Bitmap.createBitmap(256, 64, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.TRANSPARENT)

        val clamped = hpPct.coerceIn(0f, 100f) / 100f
        val fillColor = when {
            team == Team.BLUE -> 0xFF38BDF8.toInt()
            clamped > 0.5f -> 0xFFEF4444.toInt()
            clamped > 0.25f -> 0xFFF97316.toInt()
            else -> 0xFFFBBF24.toInt()
        }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 20f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        textPaint.style = Paint.Style.STROKE
        textPaint.strokeWidth = 4.5f
        textPaint.color = 0xDE05080C.toInt()
        c.drawText(name, 128f, 25f, textPaint)

        textPaint.style = Paint.Style.FILL
        textPaint.color = if (team == Team.BLUE) 0xFFBAE6FD.toInt() else 0xFFF8FAFC.toInt()
        c.drawText(name, 128f, 25f, textPaint)

        val barX = 28f
        val barY = 34f
        val barW = 200f
        val barH = 12f
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        barPaint.color = 0xDC080C12.toInt()
        c.drawRect(barX - 2f, barY - 2f, barX + barW + 2f, barY + barH + 2f, barPaint)
        barPaint.color = 0x29FFFFFF
        c.drawRect(barX, barY, barX + barW, barY + barH, barPaint)
        barPaint.color = fillColor
        c.drawRect(barX, barY, barX + barW * clamped, barY + barH, barPaint)
        if (clamped > 0.01f) {
            barPaint.color = 0x59FFFFFF
            c.drawRect(barX, barY, barX + barW * clamped, barY + 2.5f, barPaint)
        }
        return bmp
    }

    fun createLabelPillBitmap(text: String, borderColorArgb: Int): Bitmap {
        val bmp = Bitmap.createBitmap(384, 72, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.TRANSPARENT)

        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xD90A1019.toInt()
            style = Paint.Style.FILL
        }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderColorArgb
            style = Paint.Style.STROKE
            strokeWidth = 3.5f
        }
        val rect = RectF(6f, 8f, 378f, 64f)
        c.drawRoundRect(rect, 14f, 14f, bg)
        c.drawRoundRect(rect, 14f, 14f, stroke)

        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF8FAFC.toInt()
            textSize = 23f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        c.drawText(text, 192f, 44f, tp)
        return bmp
    }

    fun release() {
        if (allOwnedTextures.isNotEmpty()) {
            val arr = allOwnedTextures.toIntArray()
            GLES30.glDeleteTextures(arr.size, arr, 0)
            allOwnedTextures.clear()
        }
    }

    // ==================== PROCEDURAL BITMAP GENERATORS ====================

    private fun ensureNoiseLut(): ByteArray {
        val existing = noiseLut
        if (existing != null) return existing
        val arr = ByteArray(16384)
        var s = 0x243F6A88
        for (i in arr.indices) {
            s = s xor (s shl 13)
            s = s xor (s ushr 17)
            s = s xor (s shl 5)
            arr[i] = ((s and 0xFF) - 128).toByte()
        }
        noiseLut = arr
        return arr
    }

    private fun genNoiseTint(size: Int, baseColor: Int, variance: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val lut = ensureNoiseLut()
        val lutMask = lut.size - 1
        val seedOff = ((baseColor ushr 8) xor baseColor) and lutMask
        val r0 = (baseColor shr 16) and 0xFF
        val g0 = (baseColor shr 8) and 0xFF
        val b0 = baseColor and 0xFF
        val px = IntArray(size * size)
        for (i in px.indices) {
            val n = (lut[(i + seedOff) and lutMask].toInt() * variance) shr 7
            val r = (r0 + n).coerceIn(0, 255)
            val g = (g0 + n).coerceIn(0, 255)
            val b = (b0 + n).coerceIn(0, 255)
            px[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        bmp.setPixels(px, 0, size, 0, 0, size, size)
        return bmp
    }

    private fun genAsphalt(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFF282D35.toInt(), 22)
        val c = Canvas(bmp)
        val rng = Random(101)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0..24) {
            p.color = if (rng.nextBoolean()) 0x160B0D10 else 0x143D444E
            c.drawCircle(rng.nextFloat() * size, rng.nextFloat() * size, 22f + rng.nextFloat() * 44f, p)
        }
        for (i in 0..1600) {
            val x = rng.nextFloat() * size
            val y = rng.nextFloat() * size
            p.color = if (rng.nextInt(4) == 0) 0x3BDCE3EC else 0x4E121519
            c.drawCircle(x, y, 0.7f + rng.nextFloat() * 1.5f, p)
        }
        p.style = Paint.Style.STROKE
        p.color = 0x62101318
        p.strokeWidth = 2.4f
        for (k in 0..6) {
            val path = Path()
            var cx = rng.nextFloat() * size
            var cy = rng.nextFloat() * size
            path.moveTo(cx, cy)
            for (s in 0..7) {
                cx += (rng.nextFloat() - 0.5f) * (size * 0.22f)
                cy += (rng.nextFloat() - 0.5f) * (size * 0.22f)
                path.lineTo(cx, cy)
            }
            c.drawPath(path, p)
        }
        return bmp
    }

    private fun genGrass(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFF38662F.toInt(), 24)
        val c = Canvas(bmp)
        val rng = Random(202)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0..34) {
            p.color = if (rng.nextBoolean()) 0x2A23431C else 0x245C8E4B
            c.drawCircle(rng.nextFloat() * size, rng.nextFloat() * size, 16f + rng.nextFloat() * 38f, p)
        }
        p.strokeWidth = 2.2f
        for (i in 0..1150) {
            val x = rng.nextFloat() * size
            val y = rng.nextFloat() * size
            p.color = when (rng.nextInt(4)) {
                0 -> 0xFF5D964C.toInt()
                1 -> 0xFF264820.toInt()
                2 -> 0xFF4B7C3B.toInt()
                else -> 0xFF70A456.toInt()
            }
            c.drawLine(x, y, x + (rng.nextFloat() - 0.5f) * 7f, y + 4f + rng.nextFloat() * 7f, p)
        }
        return bmp
    }

    private fun genConcrete(size: Int, base: Int, variance: Int): Bitmap {
        val bmp = genNoiseTint(size, base, variance)
        val c = Canvas(bmp)
        val rng = Random(base + 17)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0..56) {
            p.color = if (rng.nextBoolean()) 0x18000000 else 0x16FFFFFF
            c.drawCircle(rng.nextFloat() * size, rng.nextFloat() * size, 12f + rng.nextFloat() * 32f, p)
        }
        p.style = Paint.Style.STROKE
        p.color = 0x4C000000
        p.strokeWidth = 3f
        c.drawRect(1.5f, 1.5f, size - 1.5f, size - 1.5f, p)
        c.drawLine(0f, size * 0.5f, size.toFloat(), size * 0.5f, p)
        c.drawLine(size * 0.5f, 0f, size * 0.5f, size.toFloat(), p)
        p.color = 0x26FFFFFF
        p.strokeWidth = 1.6f
        c.drawLine(0f, size * 0.5f + 3f, size.toFloat(), size * 0.5f + 3f, p)
        c.drawLine(size * 0.5f + 3f, 0f, size * 0.5f + 3f, size.toFloat(), p)
        p.style = Paint.Style.FILL
        p.color = 0x5610141A
        for (rx in floatArrayOf(size * 0.12f, size * 0.38f, size * 0.62f, size * 0.88f)) {
            for (ry in floatArrayOf(size * 0.14f, size * 0.64f)) {
                c.drawCircle(rx, ry, 3.2f, p)
            }
        }
        return bmp
    }

    private fun genStucco(size: Int, base: Int, variance: Int): Bitmap {
        val bmp = genNoiseTint(size, base, variance)
        val c = Canvas(bmp)
        val rng = Random(base + 99)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0..110) {
            p.color = if (rng.nextBoolean()) 0x14FFFFFF else 0x16000000
            val cx = rng.nextFloat() * size
            val cy = rng.nextFloat() * size
            c.drawOval(cx - 18f, cy - 9f, cx + 18f, cy + 9f, p)
        }
        p.strokeWidth = 2.6f
        for (i in 0..24) {
            val x = rng.nextFloat() * size
            p.color = 0x18000000
            c.drawLine(x, 0f, x + (rng.nextFloat() - 0.5f) * 8f, size.toFloat(), p)
        }
        return bmp
    }

    private fun genSandstone(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFFCDB184.toInt(), 20)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val rng = Random(701)
        val rows = 8
        val rowH = size.toFloat() / rows
        for (r in 0 until rows) {
            val cols = 4
            val colW = size.toFloat() / cols
            val offset = if (r % 2 == 0) 0f else colW * 0.5f
            for (col in -1..cols) {
                val x = col * colW + offset
                val y = r * rowH
                val shade = rng.nextInt(-18, 19)
                p.style = Paint.Style.FILL
                p.color = Color.rgb((205 + shade).coerceIn(0, 255), (177 + shade).coerceIn(0, 255), (132 + shade).coerceIn(0, 255))
                c.drawRect(x + 2f, y + 2f, x + colW - 2f, y + rowH - 2f, p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 3f
                p.color = 0x4261492C
                c.drawRect(x + 1f, y + 1f, x + colW - 1f, y + rowH - 1f, p)
                p.color = 0x24FFF5DF
                p.strokeWidth = 1.5f
                c.drawLine(x + 3f, y + 3f, x + colW - 3f, y + 3f, p)
            }
        }
        return bmp
    }

    private fun genStonePaving(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFF7B7366.toInt(), 18)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val rng = Random(911)
        val rows = 8
        val cols = 6
        val rowH = size.toFloat() / rows
        val colW = size.toFloat() / cols
        for (r in 0 until rows) {
            val off = if (r % 2 == 0) 0f else colW * 0.5f
            for (col in -1..cols) {
                val x = col * colW + off + 3f
                val y = r * rowH + 3f
                val w = colW - 6f
                val h = rowH - 6f
                val v = rng.nextInt(-22, 22)
                p.style = Paint.Style.FILL
                p.color = Color.rgb((156 + v).coerceIn(0, 255), (144 + v).coerceIn(0, 255), (124 + v).coerceIn(0, 255))
                c.drawRoundRect(RectF(x, y, x + w, y + h), 6f, 6f, p)
                p.style = Paint.Style.STROKE
                p.color = 0x482B251D
                p.strokeWidth = 2.5f
                c.drawRoundRect(RectF(x, y, x + w, y + h), 6f, 6f, p)
                p.color = 0x26FFF4DF
                p.strokeWidth = 1.5f
                c.drawLine(x + 4f, y + 2f, x + w - 4f, y + 2f, p)
            }
        }
        return bmp
    }

    private fun genBrick(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFA9A296.toInt())
        val rows = 10
        val cols = 5
        val rowH = size.toFloat() / rows
        val colW = size.toFloat() / cols
        val rng = Random(303)
        val p = Paint()
        val hi = Paint().apply { color = 0x2AFFFFFF; strokeWidth = 2f }
        val sh = Paint().apply { color = 0x48000000; strokeWidth = 2.5f }
        for (r in 0 until rows) {
            val offset = if (r % 2 == 0) 0f else colW * 0.5f
            for (col in -1..cols) {
                val x = col * colW + offset + 3f
                val y = r * rowH + 3f
                val bw = colW - 6f
                val bh = rowH - 6f
                val red = rng.nextInt(114, 174)
                val grn = rng.nextInt(46, 76)
                val blu = rng.nextInt(34, 56)
                p.color = Color.rgb(red, grn, blu)
                c.drawRect(x, y, x + bw, y + bh, p)
                c.drawLine(x, y + 1f, x + bw, y + 1f, hi)
                c.drawLine(x, y + bh, x + bw, y + bh, sh)
                if (rng.nextInt(3) == 0) {
                    p.color = 0x281B1410
                    c.drawRect(x + rng.nextFloat() * bw * 0.4f, y, x + bw * 0.85f, y + bh, p)
                }
            }
        }
        return bmp
    }

    private fun genWood(size: Int, base: Int, dark: Int): Bitmap {
        val bmp = genNoiseTint(size, base, 14)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val rng = Random(77)
        for (y in 0 until size step 5) {
            p.color = dark
            p.alpha = rng.nextInt(55, 145)
            p.strokeWidth = 1.6f
            val path = Path()
            path.moveTo(0f, y.toFloat())
            path.cubicTo(
                size * 0.33f, y + sin(y * 0.14f) * 6f,
                size * 0.66f, y - cos(y * 0.11f) * 6f,
                size.toFloat(), (y + 1).toFloat()
            )
            c.drawPath(path, p)
        }
        val plankStep = size / 6
        for (y in 0 until size step plankStep) {
            p.color = 0xB8211107.toInt()
            p.strokeWidth = 3.2f
            c.drawLine(0f, y.toFloat(), size.toFloat(), y.toFloat(), p)
            p.color = 0x2BFFE5C2
            p.strokeWidth = 1.5f
            c.drawLine(0f, y + 3f, size.toFloat(), y + 3f, p)
        }
        return bmp
    }

    private fun genWoodCrate(size: Int): Bitmap {
        val bmp = genWood(size, 0xFF9C7245.toInt(), 0xFF64401E.toInt())
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val rim = size * 0.11f
        p.color = 0xFF6B4824.toInt()
        c.drawRect(0f, 0f, size.toFloat(), rim, p)
        c.drawRect(0f, size - rim, size.toFloat(), size.toFloat(), p)
        c.drawRect(0f, 0f, rim, size.toFloat(), p)
        c.drawRect(size - rim, 0f, size.toFloat(), size.toFloat(), p)

        // Diagonal cross-brace
        p.strokeWidth = rim * 0.9f
        p.color = 0xFF775029.toInt()
        c.drawLine(rim * 0.5f, rim * 0.5f, size - rim * 0.5f, size - rim * 0.5f, p)

        // Bevel shadows & nail heads
        p.style = Paint.Style.STROKE
        p.strokeWidth = 4f
        p.color = 0x551F1105
        c.drawRect(rim, rim, size - rim, size - rim, p)
        p.style = Paint.Style.FILL
        p.color = 0xFF282D34.toInt()
        for (nx in floatArrayOf(rim * 0.5f, size - rim * 0.5f)) {
            for (ny in floatArrayOf(rim * 0.5f, size * 0.5f, size - rim * 0.5f)) {
                c.drawCircle(nx, ny, 4.5f, p)
            }
        }
        return bmp
    }

    private fun genWoodDoor(size: Int): Bitmap {
        val bmp = genWood(size, 0xFF6A4024.toInt(), 0xFF3E2210.toInt())
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 6f
        p.color = 0x80211005.toInt()
        c.drawRect(14f, 14f, size - 14f, size * 0.45f, p)
        c.drawRect(14f, size * 0.52f, size - 14f, size - 14f, p)
        // Brass door knob & lock plate
        p.style = Paint.Style.FILL
        p.color = 0xFFD4AF37.toInt()
        c.drawRoundRect(RectF(size * 0.78f, size * 0.46f, size * 0.89f, size * 0.62f), 5f, 5f, p)
        p.color = 0xFFFDE68A.toInt()
        c.drawCircle(size * 0.835f, size * 0.52f, 9f, p)
        return bmp
    }

    private fun genCorrugatedRoof(size: Int, base: Int): Bitmap {
        val bmp = genNoiseTint(size, base, 14)
        val c = Canvas(bmp)
        val p = Paint()
        for (x in 0 until size step 16) {
            p.color = 0x48000000
            c.drawRect(x.toFloat(), 0f, x + 5f, size.toFloat(), p)
            p.color = 0x34FFFFFF
            c.drawRect(x + 5f, 0f, x + 9f, size.toFloat(), p)
        }
        return bmp
    }

    private fun genContainer(size: Int, base: Int): Bitmap {
        val bmp = genNoiseTint(size, base, 14)
        val c = Canvas(bmp)
        val p = Paint()
        val ribStep = 24
        for (x in 0 until size step ribStep) {
            p.color = 0x58000000
            c.drawRect(x.toFloat(), 0f, x + 7f, size.toFloat(), p)
            p.color = 0x34FFFFFF
            c.drawRect(x + 7f, 0f, x + 13f, size.toFloat(), p)
            p.color = 0x1F000000
            c.drawRect(x + 13f, 0f, x + 17f, size.toFloat(), p)
        }
        val rng = Random(base + 31)
        for (i in 0..26) {
            val rx = rng.nextFloat() * size
            val ry = rng.nextFloat() * size
            p.color = 0x305C2A14
            c.drawRect(rx, ry, rx + 5f + rng.nextFloat() * 14f, ry + 18f + rng.nextFloat() * 44f, p)
        }
        p.style = Paint.Style.STROKE
        p.strokeWidth = 16f
        p.color = 0x720B0F14
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), p)
        p.strokeWidth = 3f
        p.color = 0x3EFFFFFF
        c.drawRect(10f, 10f, size - 10f, size - 10f, p)
        return bmp
    }

    private fun genTile(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFFC5B398.toInt(), 12)
        val c = Canvas(bmp)
        val p = Paint().apply { style = Paint.Style.STROKE }
        val step = size / 6f
        for (i in 0..6) {
            p.color = 0x5C3E3122; p.strokeWidth = 4f
            c.drawLine(i * step, 0f, i * step, size.toFloat(), p)
            c.drawLine(0f, i * step, size.toFloat(), i * step, p)
            p.color = 0x2CFFF7E8; p.strokeWidth = 1.5f
            c.drawLine(i * step + 3f, 0f, i * step + 3f, size.toFloat(), p)
            c.drawLine(0f, i * step + 3f, size.toFloat(), i * step + 3f, p)
        }
        return bmp
    }

    private fun genWater(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFF14567C.toInt(), 16)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        for (y in 6 until size step 16) {
            p.color = 0x5598E6FF
            p.strokeWidth = 2.4f
            val path = Path()
            path.moveTo(0f, y.toFloat())
            path.cubicTo(size * 0.3f, y - 5f, size * 0.7f, y + 6f, size.toFloat(), y.toFloat())
            c.drawPath(path, p)
        }
        return bmp
    }

    private fun genAwning(size: Int, stripeColor: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint()
        val stripeW = size / 6f
        for (i in 0 until 6) {
            p.color = if (i % 2 == 0) stripeColor else 0xFFF3F6FA.toInt()
            c.drawRect(i * stripeW, 0f, (i + 1) * stripeW, size.toFloat(), p)
        }
        p.color = 0x1C000000
        for (y in 0 until size step 6) {
            c.drawLine(0f, y.toFloat(), size.toFloat(), y.toFloat(), p)
        }
        return bmp
    }

    private fun genHazard(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFE5A11A.toInt())
        val p = Paint().apply { color = 0xFF1A1E24.toInt(); strokeWidth = size * 0.14f }
        val step = (size * 0.28f).toInt().coerceAtLeast(16)
        for (i in -size..size * 2 step step) {
            c.drawLine(i.toFloat(), 0f, (i - size).toFloat(), size.toFloat(), p)
        }
        val rng = Random(44)
        val sc = Paint()
        for (k in 0..80) {
            sc.color = 0x22000000
            c.drawCircle(rng.nextFloat() * size, rng.nextFloat() * size, 2f + rng.nextFloat() * 5f, sc)
        }
        return bmp
    }

    private fun genBarrel(size: Int, bodyColor: Int, bandColor: Int): Bitmap {
        val bmp = genNoiseTint(size, bodyColor, 14)
        val c = Canvas(bmp)
        val p = Paint().apply { color = bandColor }
        c.drawRect(0f, size * 0.42f, size.toFloat(), size * 0.58f, p)
        p.color = 0x72000000
        c.drawRect(0f, size * 0.24f, size.toFloat(), size * 0.275f, p)
        c.drawRect(0f, size * 0.72f, size.toFloat(), size * 0.755f, p)
        p.color = 0x38FFFFFF
        c.drawRect(0f, size * 0.225f, size.toFloat(), size * 0.24f, p)
        c.drawRect(0f, size * 0.705f, size.toFloat(), size * 0.72f, p)
        return bmp
    }

    private fun genWindowGlass(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint().apply {
            shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), 0xFF79B8DE.toInt(), 0xFF1B3347.toInt(), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), p)
        p.shader = null
        p.color = 0x42FFFFFF
        val glint = Path().apply {
            moveTo(size * 0.15f, 0f); lineTo(size * 0.36f, 0f)
            lineTo(size * 0.10f, size.toFloat()); lineTo(0f, size.toFloat()); close()
        }
        c.drawPath(glint, p)
        p.color = 0xFF18222E.toInt()
        p.style = Paint.Style.STROKE
        p.strokeWidth = size * 0.055f
        c.drawRect(p.strokeWidth * 0.5f, p.strokeWidth * 0.5f, size - p.strokeWidth * 0.5f, size - p.strokeWidth * 0.5f, p)
        c.drawLine(size * 0.5f, 0f, size * 0.5f, size.toFloat(), p)
        c.drawLine(0f, size * 0.5f, size.toFloat(), size * 0.5f, p)
        return bmp
    }

    private fun genTarget(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFF3EFE6.toInt())
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = 0xFFDC2626.toInt()
        c.drawCircle(size * 0.5f, size * 0.5f, size * 0.42f, p)
        p.color = 0xFFF3EFE6.toInt()
        c.drawCircle(size * 0.5f, size * 0.5f, size * 0.28f, p)
        p.color = 0xFFDC2626.toInt()
        c.drawCircle(size * 0.5f, size * 0.5f, size * 0.14f, p)
        return bmp
    }

    private fun genNuketownSign(w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bg = Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h.toFloat(), 0xFF234775.toInt(), 0xFF122742.toInt(), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
        val border = Paint().apply { color = 0xFFF5B82E.toInt(); style = Paint.Style.STROKE; strokeWidth = 10f }
        c.drawRect(8f, 8f, w - 8f, h - 8f, border)
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = h * 0.28f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        c.drawText("NUKETOWN", w * 0.5f, h * 0.58f, tp)
        return bmp
    }

    private fun genTreadplate(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFF4F5660.toInt(), 14)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
        val step = 24
        for (y in 12 until size step step) {
            for (x in 12 until size step step) {
                val diag = ((x + y) / step) % 2 == 0
                p.color = 0x58000000; p.strokeWidth = 5f
                if (diag) c.drawLine(x - 5f, y - 4f, x + 6f, y + 7f, p)
                else c.drawLine(x - 5f, y + 6f, x + 6f, y - 5f, p)
                p.color = 0x60FFFFFF; p.strokeWidth = 3f
                if (diag) c.drawLine(x - 6f, y - 6f, x + 5f, y + 5f, p)
                else c.drawLine(x - 6f, y + 5f, x + 5f, y - 6f, p)
            }
        }
        return bmp
    }

    private fun genBrushedMetal(size: Int, base: Int = 0xFF565E68.toInt()): Bitmap {
        val bmp = genNoiseTint(size, base, 12)
        val c = Canvas(bmp)
        val p = Paint().apply { strokeWidth = 1.4f }
        val rng = Random(404)
        for (y in 0 until size) {
            val alpha = rng.nextInt(10, 34)
            p.color = if (rng.nextBoolean()) Color.argb(alpha, 255, 255, 255) else Color.argb(alpha, 0, 0, 0)
            c.drawLine(0f, y.toFloat(), size.toFloat(), y.toFloat(), p)
        }
        p.color = 0x3E000000
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2.2f
        c.drawRect(2f, 2f, size - 2f, size - 2f, p)
        c.drawLine(0f, size * 0.5f, size.toFloat(), size * 0.5f, p)
        p.color = 0x22FFFFFF
        p.strokeWidth = 1.2f
        c.drawLine(0f, size * 0.5f + 2f, size.toFloat(), size * 0.5f + 2f, p)
        p.style = Paint.Style.FILL
        p.color = 0x52101418
        for (rx in floatArrayOf(18f, size - 18f)) {
            for (ry in floatArrayOf(18f, size - 18f)) {
                c.drawCircle(rx, ry, 4.5f, p)
            }
        }
        return bmp
    }

    private fun genChromeSteel(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val grad = Paint().apply {
            shader = LinearGradient(
                0f, 0f, size.toFloat(), size * 0.6f,
                intArrayOf(0xFFE5ECF4.toInt(), 0xFFB8C4D0.toInt(), 0xFFF4F8FC.toInt(), 0xFF9EAAB8.toInt()),
                floatArrayOf(0f, 0.38f, 0.72f, 1f),
                Shader.TileMode.MIRROR
            )
        }
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), grad)
        val p = Paint().apply { strokeWidth = 1.2f }
        val rng = Random(409)
        for (y in 0 until size step 2) {
            p.color = if (rng.nextBoolean()) 0x16FFFFFF else 0x12000000
            c.drawLine(0f, y.toFloat(), size.toFloat(), y.toFloat(), p)
        }
        return bmp
    }

    private fun genDamascusSteel(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val px = IntArray(size * size)
        for (y in 0 until size) {
            val v = y.toFloat() / size
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val wave = sin(u * 26f + sin(v * 14f) * 2.2f) + cos(v * 34f + sin(u * 12f) * 1.8f) * 0.65f
                val band = ((sin(wave * PI.toFloat() * 1.4f) + 1f) * 0.5f)
                var shade = (145 + band * 75).toInt()
                // Bright honed mirror edge along bottom V
                if (v > 0.80f) {
                    val edgeT = ((v - 0.80f) / 0.20f).coerceIn(0f, 1f)
                    shade = (shade * (1f - edgeT) + 245 * edgeT).toInt()
                }
                val r = (shade - 6).coerceIn(0, 255)
                val g = shade.coerceIn(0, 255)
                val b = (shade + 10).coerceIn(0, 255)
                px[y * size + x] = Color.rgb(r, g, b)
            }
        }
        bmp.setPixels(px, 0, size, 0, 0, size, size)
        return bmp
    }

    private fun genParacordWrap(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFF20252C.toInt(), 10)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 10f }
        val step = 28
        for (i in -size..size * 2 step step) {
            p.color = 0xFF39424E.toInt()
            c.drawLine(i.toFloat(), 0f, (i + size).toFloat(), size.toFloat(), p)
            p.color = 0xFF13171D.toInt()
            c.drawLine(i.toFloat(), size.toFloat(), (i + size).toFloat(), 0f, p)
        }
        return bmp
    }

    private fun genOpticLens(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = size * 0.5f
        val cy = size * 0.5f
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx * 0.82f, cy * 0.82f, size * 0.56f,
                intArrayOf(0xFF34D399.toInt(), 0xFF0E7490.toInt(), 0xFF0B2545.toInt(), 0xFF050A14.toInt()),
                floatArrayOf(0f, 0.35f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bg)
        val glint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66FFFFFF }
        c.drawCircle(size * 0.34f, size * 0.32f, size * 0.08f, glint)
        return bmp
    }

    private fun genMachinedBrass(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFFD4AC3E.toInt(), 10)
        val c = Canvas(bmp)
        val p = Paint().apply { strokeWidth = 1.4f }
        val rng = Random(819)
        for (y in 0 until size step 2) {
            p.color = if (rng.nextBoolean()) 0x1AFFF5C0 else 0x165E4208
            c.drawLine(0f, y.toFloat(), size.toFloat(), y.toFloat(), p)
        }
        return bmp
    }

    private fun genPolymerGrip(size: Int, base: Int = 0xFF282D34.toInt()): Bitmap {
        val bmp = genNoiseTint(size, base, 10)
        val c = Canvas(bmp)
        val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x4A000000 }
        val light = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x26FFFFFF }
        val step = 10
        for (y in 5 until size step step) {
            val xOff = if ((y / step) % 2 == 0) 0 else step / 2
            for (x in 5 until size step step) {
                val px = (x + xOff).toFloat()
                c.drawCircle(px, y.toFloat(), 2.4f, dark)
                c.drawCircle(px - 0.7f, y - 0.7f, 1.2f, light)
            }
        }
        return bmp
    }

    private fun genTacticalCamoFabric(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFF35403B.toInt(), 10)
        val c = Canvas(bmp)
        val rng = Random(612)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0..38) {
            p.color = when (rng.nextInt(4)) {
                0 -> 0x42222925
                1 -> 0x384B5744
                2 -> 0x305F543D
                else -> 0x2E1A2026
            }
            val cx = rng.nextFloat() * size
            val cy = rng.nextFloat() * size
            c.drawOval(cx - 32f, cy - 18f, cx + 38f, cy + 22f, p)
        }
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.6f
        p.color = 0x280D1114
        for (i in 0 until size step 8) {
            c.drawLine(i.toFloat(), 0f, i.toFloat(), size.toFloat(), p)
            c.drawLine(0f, i.toFloat(), size.toFloat(), i.toFloat(), p)
        }
        p.color = 0x24FFFFFF
        p.strokeWidth = 2.2f
        for (i in 0 until size step 32) {
            c.drawLine(i.toFloat(), 0f, i.toFloat(), size.toFloat(), p)
            c.drawLine(0f, i.toFloat(), size.toFloat(), i.toFloat(), p)
        }
        return bmp
    }

    private fun genTacticalGlove(size: Int): Bitmap {
        val bmp = genPolymerGrip(size, base = 0xFF2D333C.toInt())
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f; color = 0x45000000 }
        c.drawLine(0f, size * 0.45f, size.toFloat(), size * 0.45f, p)
        c.drawLine(0f, size * 0.72f, size.toFloat(), size * 0.72f, p)
        return bmp
    }

    private fun genSchoolBusPanel(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFFE5A91A.toInt(), 8)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = 0xFF1A1E24.toInt()
        c.drawRect(0f, size * 0.39f, size.toFloat(), size * 0.47f, p)
        c.drawRect(0f, size * 0.67f, size.toFloat(), size * 0.74f, p)
        p.color = 0x36FFFFFF
        c.drawRect(0f, size * 0.38f, size.toFloat(), size * 0.39f, p)
        p.color = 0x4E000000
        p.strokeWidth = 3f
        c.drawLine(size * 0.5f, 0f, size * 0.5f, size.toFloat(), p)
        for (y in 16 until size step 28) {
            c.drawCircle(size * 0.5f - 8f, y.toFloat(), 2.6f, p)
            c.drawCircle(size * 0.5f + 8f, y.toFloat(), 2.6f, p)
        }
        return bmp
    }

    private fun genCarBodyPaint(size: Int, baseColor: Int, highlightColor: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val grad = Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, size.toFloat(), highlightColor, baseColor, Shader.TileMode.MIRROR)
        }
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), grad)
        val rng = Random(baseColor)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0..520) {
            p.color = if (rng.nextBoolean()) 0x1AFFFFFF else 0x12000000
            c.drawPoint(rng.nextFloat() * size, rng.nextFloat() * size, p)
        }
        p.style = Paint.Style.STROKE
        p.strokeWidth = 4f
        p.color = 0x520A0D12
        c.drawRect(2f, 2f, size - 2f, size - 2f, p)
        p.color = 0x2EFFFFFF
        p.strokeWidth = 2f
        c.drawLine(0f, size * 0.36f, size.toFloat(), size * 0.36f, p)
        return bmp
    }

    private fun genCarGrille(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFF101317.toInt())
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF9AA4B2.toInt(); strokeWidth = 5f }
        for (y in 16 until size step 24) {
            c.drawLine(8f, y.toFloat(), size - 8f, y.toFloat(), p)
        }
        p.strokeWidth = 4f
        p.color = 0xFF47505C.toInt()
        for (x in 18 until size step 28) {
            c.drawLine(x.toFloat(), 6f, x.toFloat(), size - 6f, p)
        }
        p.style = Paint.Style.STROKE
        p.strokeWidth = 10f
        p.color = 0xFFD1D8E0.toInt()
        c.drawRect(5f, 5f, size - 5f, size - 5f, p)
        return bmp
    }

    private fun genHeadlight(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFF1C232D.toInt())
        val cx = size * 0.5f
        val cy = size * 0.5f
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, size * 0.45f,
                intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFF7D6.toInt(), 0xFF93C5FD.toInt(), 0xFF1E293B.toInt()),
                floatArrayOf(0f, 0.35f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawCircle(cx, cy, size * 0.44f, glow)
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = 0xFFE0F2FE.toInt()
        }
        c.drawCircle(cx, cy, size * 0.36f, ring)
        return bmp
    }

    private fun genTaillight(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFF2B090C.toInt())
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = 0xFFEF4444.toInt()
        c.drawRoundRect(RectF(12f, 14f, size - 12f, size * 0.64f), 10f, 10f, p)
        p.color = 0xFFFCA5A5.toInt()
        c.drawRoundRect(RectF(20f, 22f, size - 20f, size * 0.40f), 6f, 6f, p)
        p.color = 0xFFF59E0B.toInt()
        c.drawRoundRect(RectF(12f, size * 0.70f, size - 12f, size - 14f), 8f, 8f, p)
        return bmp
    }

    private fun genAlloyWheelRim(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFF181C22.toInt())
        val cx = size * 0.5f
        val cy = size * 0.5f
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // Outer silver rim lip
        p.style = Paint.Style.STROKE
        p.strokeWidth = 12f
        p.color = 0xFFD0D8E2.toInt()
        c.drawCircle(cx, cy, size * 0.44f, p)
        // 5 metallic spokes
        p.strokeWidth = 18f
        p.color = 0xFF9AA6B4.toInt()
        for (i in 0 until 5) {
            val a = i * (2.0 * PI / 5.0)
            c.drawLine(cx, cy, cx + cos(a).toFloat() * size * 0.42f, cy + sin(a).toFloat() * size * 0.42f, p)
        }
        // Center hub & lug bolts
        p.style = Paint.Style.FILL
        p.color = 0xFFE2E8F0.toInt()
        c.drawCircle(cx, cy, size * 0.14f, p)
        p.color = 0xFF1F2937.toInt()
        for (i in 0 until 5) {
            val a = i * (2.0 * PI / 5.0) + 0.3
            c.drawCircle(cx + cos(a).toFloat() * size * 0.08f, cy + sin(a).toFloat() * size * 0.08f, 4f, p)
        }
        return bmp
    }

    private fun genMilitaryArmor(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFF47573B.toInt(), 14)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val rng = Random(808)
        for (i in 0..18) {
            p.color = if (rng.nextBoolean()) 0x26323E29 else 0x205A6B4A
            c.drawOval(
                rng.nextFloat() * size - 30f,
                rng.nextFloat() * size - 20f,
                rng.nextFloat() * size + 50f,
                rng.nextFloat() * size + 40f,
                p
            )
        }
        p.style = Paint.Style.STROKE
        p.strokeWidth = 4f
        p.color = 0x52141A10
        c.drawRect(4f, 4f, size - 4f, size - 4f, p)
        c.drawLine(0f, size * 0.5f, size.toFloat(), size * 0.5f, p)
        p.style = Paint.Style.FILL
        p.color = 0x6A1A2016
        for (bx in floatArrayOf(16f, size * 0.5f - 14f, size * 0.5f + 14f, size - 16f)) {
            for (by in floatArrayOf(16f, size - 16f)) {
                c.drawCircle(bx, by, 4.5f, p)
            }
        }
        return bmp
    }

    private fun genTireTread(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFF171A1F.toInt(), 8)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 10f; strokeCap = Paint.Cap.SQUARE }
        for (y in -size..size * 2 step 26) {
            p.color = 0xFF080A0D.toInt()
            c.drawLine(0f, y.toFloat(), size * 0.5f, (y + 24).toFloat(), p)
            c.drawLine(size.toFloat(), y.toFloat(), size * 0.5f, (y + 24).toFloat(), p)
            p.color = 0x26FFFFFF
            p.strokeWidth = 2.5f
            c.drawLine(0f, (y - 5).toFloat(), size * 0.5f, (y + 19).toFloat(), p)
            c.drawLine(size.toFloat(), (y - 5).toFloat(), size * 0.5f, (y + 19).toFloat(), p)
            p.strokeWidth = 10f
        }
        return bmp
    }

    private fun genTintedWindshield(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint().apply {
            shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), 0xFF426785.toInt(), 0xFF0E1824.toInt(), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), p)
        p.shader = null
        p.color = 0x42BAE6FD
        val streak = Path().apply {
            moveTo(size * 0.16f, 0f); lineTo(size * 0.34f, 0f)
            lineTo(size * 0.12f, size.toFloat()); lineTo(0f, size.toFloat()); close()
        }
        c.drawPath(streak, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 8f
        p.color = 0xFF0D1117.toInt()
        c.drawRect(4f, 4f, size - 4f, size - 4f, p)
        return bmp
    }

    private fun genSandbag(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFF9F8962.toInt(), 18)
        val c = Canvas(bmp)
        val p = Paint().apply { strokeWidth = 1.6f }
        for (i in 0 until size step 6) {
            p.color = 0x1A42341E
            c.drawLine(i.toFloat(), 0f, i.toFloat(), size.toFloat(), p)
            c.drawLine(0f, i.toFloat(), size.toFloat(), i.toFloat(), p)
        }
        p.style = Paint.Style.STROKE
        p.strokeWidth = 5f
        p.color = 0x553B2C17
        c.drawRoundRect(RectF(4f, 4f, size - 4f, size - 4f), 14f, 14f, p)
        return bmp
    }

    private fun genMetalShutter(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFF5A6470.toInt(), 12)
        val c = Canvas(bmp)
        val p = Paint()
        for (y in 0 until size step 18) {
            p.color = 0x50000000
            c.drawRect(0f, y.toFloat(), size.toFloat(), y + 5f, p)
            p.color = 0x2EFFFFFF
            c.drawRect(0f, y + 5f, size.toFloat(), y + 8f, p)
        }
        p.color = 0xFF1F242C.toInt()
        c.drawRect(0f, size - 14f, size.toFloat(), size.toFloat(), p)
        return bmp
    }

    private fun genAcUnit(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFFB8C0C8.toInt(), 10)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = 0xFF1E242B.toInt()
        c.drawCircle(size * 0.42f, size * 0.5f, size * 0.34f, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3f
        p.color = 0xFF6B7480.toInt()
        for (r in 1..4) {
            c.drawCircle(size * 0.42f, size * 0.5f, size * 0.08f * r, p)
        }
        for (i in 0 until 6) {
            val a = i * (PI / 3.0)
            c.drawLine(
                size * 0.42f, size * 0.5f,
                size * 0.42f + cos(a).toFloat() * size * 0.34f,
                size * 0.5f + sin(a).toFloat() * size * 0.34f,
                p
            )
        }
        p.style = Paint.Style.FILL
        p.color = 0xFF3E4652.toInt()
        for (y in 24 until size - 24 step 18) {
            c.drawRect(size * 0.80f, y.toFloat(), size * 0.92f, y + 8f, p)
        }
        return bmp
    }

    private fun genCanvasOlive(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFF4C5B3D.toInt(), 14)
        val c = Canvas(bmp)
        val p = Paint()
        for (x in 0 until size step 32) {
            p.color = 0x26000000
            c.drawRect(x.toFloat(), 0f, x + 6f, size.toFloat(), p)
            p.color = 0x1AFFFFFF
            c.drawRect(x + 6f, 0f, x + 12f, size.toFloat(), p)
        }
        return bmp
    }

    private fun genCarbonWeave(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFF181C23.toInt())
        val pLight = Paint().apply { color = 0xFF303846.toInt() }
        val pDark = Paint().apply { color = 0xFF1C212A.toInt() }
        val pHi = Paint().apply { color = 0x26FFFFFF; strokeWidth = 1.5f }
        val step = 16
        for (y in 0 until size step step) {
            val rowIdx = y / step
            for (x in 0 until size step step) {
                val odd = ((x / step) + rowIdx) % 2 == 0
                c.drawRect(x.toFloat(), y.toFloat(), (x + step - 1).toFloat(), (y + step - 1).toFloat(), if (odd) pLight else pDark)
                if (odd) {
                    c.drawLine(x.toFloat(), (y + 1).toFloat(), (x + step - 2).toFloat(), (y + 1).toFloat(), pHi)
                }
            }
        }
        return bmp
    }

    private fun genGoldCamo(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), 0xFFFFEE9F.toInt(), 0xFFB87F12.toInt(), Shader.TileMode.MIRROR)
        }
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), p)
        p.shader = null
        p.color = 0x55FFF9DB
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3f
        for (i in -size..size * 2 step 28) {
            c.drawLine(i.toFloat(), 0f, i + size * 0.45f, size.toFloat(), p)
        }
        p.color = 0x447C4D00
        p.strokeWidth = 2.5f
        for (y in 32 until size step 64) {
            for (x in 32 until size step 64) {
                val d = Path().apply {
                    moveTo(x.toFloat(), y - 16f); lineTo(x + 16f, y.toFloat())
                    lineTo(x.toFloat(), y + 16f); lineTo(x - 16f, y.toFloat()); close()
                }
                c.drawPath(d, p)
            }
        }
        return bmp
    }

    private fun genRedTiger(size: Int): Bitmap {
        val bmp = genCarbonWeave(size)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        val rng = Random(505)
        for (i in 0..24) {
            val y0 = rng.nextFloat() * size
            val path = Path().apply {
                moveTo(0f, y0)
                cubicTo(
                    size * 0.33f, y0 + rng.nextFloat() * 90f - 45f,
                    size * 0.66f, y0 + rng.nextFloat() * 90f - 45f,
                    size.toFloat(), y0 + rng.nextFloat() * 60f - 30f
                )
            }
            p.color = 0xCC7F0D18.toInt(); p.strokeWidth = 22f
            c.drawPath(path, p)
            p.color = if (i % 2 == 0) 0xFFEF233C.toInt() else 0xFFC1121F.toInt()
            p.strokeWidth = 12f
            c.drawPath(path, p)
        }
        return bmp
    }

    private fun genCyberNeon(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFF071320.toInt())
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        for (i in 0 until size step 48) {
            p.color = 0xFF00E5FF.toInt(); p.strokeWidth = 4f
            c.drawLine(0f, i.toFloat(), size.toFloat(), i.toFloat(), p)
            p.color = 0xFF9D4EDD.toInt(); p.strokeWidth = 3f
            c.drawLine(i.toFloat(), 0f, i + 36f, size.toFloat(), p)
        }
        p.style = Paint.Style.FILL
        p.color = 0xFF67E8F9.toInt()
        for (y in 48 until size step 96) {
            for (x in 48 until size step 96) {
                c.drawCircle(x.toFloat(), y.toFloat(), 6f, p)
            }
        }
        return bmp
    }

    private fun genWatchDial(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFF061322.toInt())
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF38BDF8.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 7f
        }
        val cx = size * 0.5f
        val cy = size * 0.5f
        c.drawCircle(cx, cy, size * 0.42f, p)
        p.strokeWidth = 3f
        p.color = 0x8838BDF8.toInt()
        for (i in 0 until 12) {
            val a = i * (PI / 6.0)
            c.drawLine(
                cx + cos(a).toFloat() * size * 0.34f,
                cy + sin(a).toFloat() * size * 0.34f,
                cx + cos(a).toFloat() * size * 0.40f,
                cy + sin(a).toFloat() * size * 0.40f,
                p
            )
        }
        p.style = Paint.Style.FILL
        p.color = 0xFF38BDF8.toInt()
        p.textSize = size * 0.20f
        p.textAlign = Paint.Align.CENTER
        p.isFakeBoldText = true
        c.drawText("14:30", cx, cy + size * 0.07f, p)
        return bmp
    }

    private fun genRadialShadow(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                size * 0.5f, size * 0.5f, size * 0.48f,
                intArrayOf(0xB0000000.toInt(), 0x55000000, 0x00000000),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawCircle(size * 0.5f, size * 0.5f, size * 0.48f, p)
        return bmp
    }

    private fun genStarburstFlash(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.TRANSPARENT)
        val cx = size * 0.5f
        val cy = size * 0.5f
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, size * 0.48f,
                intArrayOf(0xFFFFFFFF.toInt(), 0xCCFFD984.toInt(), 0x55FF7B1C, 0x00000000),
                floatArrayOf(0f, 0.25f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawCircle(cx, cy, size * 0.48f, glow)
        val spike = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xEEFFF5D0.toInt()
            strokeWidth = 3.5f
        }
        for (i in 0 until 8) {
            val a = i * Math.PI / 4.0
            val r = if (i % 2 == 0) size * 0.46f else size * 0.30f
            c.drawLine(cx, cy, cx + cos(a).toFloat() * r, cy + sin(a).toFloat() * r, spike)
        }
        return bmp
    }

    private fun genSmokePuff(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.TRANSPARENT)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                size * 0.5f, size * 0.5f, size * 0.48f,
                intArrayOf(0x88CFD8E3.toInt(), 0x44A0ACB8, 0x00000000),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawCircle(size * 0.5f, size * 0.5f, size * 0.48f, p)
        return bmp
    }

    private fun genMulticamUniform(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFF9C9682.toInt(), 11)
        val c = Canvas(bmp)
        val rng = Random(701)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // Organic MultiCam blotches (olive, coyote earth, light khaki, dark shadow brown)
        val palette = intArrayOf(0x8A5D6249.toInt(), 0x7A7C6A50.toInt(), 0x70B7B096.toInt(), 0x663B3D32.toInt())
        for (i in 0..56) {
            p.color = palette[i % palette.size]
            val cx = rng.nextFloat() * size
            val cy = rng.nextFloat() * size
            val rx = 18f + rng.nextFloat() * 34f
            val ry = 10f + rng.nextFloat() * 22f
            c.save()
            c.rotate(rng.nextFloat() * 180f, cx, cy)
            c.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, p)
            c.restore()
        }
        // Ripstop crosshatch grid
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.1f
        p.color = 0x20151812
        for (i in 0 until size step 6) {
            c.drawLine(i.toFloat(), 0f, i.toFloat(), size.toFloat(), p)
            c.drawLine(0f, i.toFloat(), size.toFloat(), i.toFloat(), p)
        }
        // Stitched tactical pocket & seam lines
        p.color = 0x451A1C16
        p.strokeWidth = 2.2f
        c.drawLine(0f, size * 0.48f, size.toFloat(), size * 0.48f, p)
        c.drawLine(size * 0.5f, 0f, size * 0.5f, size.toFloat(), p)
        p.color = 0x20FFFFFF
        p.strokeWidth = 1.3f
        c.drawLine(0f, size * 0.49f, size.toFloat(), size * 0.49f, p)
        return bmp
    }

    private fun genUrbanDigitalCamo(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFF7D8590.toInt(), 10)
        val c = Canvas(bmp)
        val rng = Random(811)
        val p = Paint()
        val colors = intArrayOf(0x90434C58.toInt(), 0x80272E38.toInt(), 0x78A8B2BF.toInt(), 0x70586473.toInt())
        val block = 14f
        for (i in 0..95) {
            p.color = colors[rng.nextInt(colors.size)]
            val x = (rng.nextInt(size / 14) * block)
            val y = (rng.nextInt(size / 14) * block)
            val w = (1 + rng.nextInt(3)) * block
            val h = (1 + rng.nextInt(2)) * block
            c.drawRect(x, y, x + w, y + h, p)
        }
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.2f
        p.color = 0x220D1117
        for (i in 0 until size step 6) {
            c.drawLine(i.toFloat(), 0f, i.toFloat(), size.toFloat(), p)
            c.drawLine(0f, i.toFloat(), size.toFloat(), i.toFloat(), p)
        }
        return bmp
    }

    private fun genMolleVest(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFF8A8579.toInt(), 12)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // Heavy Cordura weave
        p.strokeWidth = 1.5f
        for (i in 0 until size step 4) {
            p.color = if (i % 8 == 0) 0x1E000000 else 0x16FFFFFF
            c.drawLine(0f, i.toFloat(), size.toFloat(), i.toFloat(), p)
            c.drawLine(i.toFloat(), 0f, i.toFloat(), size.toFloat(), p)
        }
        // Horizontal MOLLE PALS webbing straps + shadow gap + vertical bar-tack stitching
        val rowStep = size / 6f
        for (row in 1..5) {
            val y = row * rowStep
            p.style = Paint.Style.FILL
            p.color = 0x6215181C
            c.drawRect(0f, y - 9f, size.toFloat(), y + 9f, p)
            p.color = 0x35FFFFFF
            c.drawRect(0f, y - 9f, size.toFloat(), y - 6f, p)
            p.color = 0x700A0C10
            c.drawRect(0f, y + 7f, size.toFloat(), y + 11f, p)
            // Vertical bar-tack stitches every 36px
            p.color = 0x8512151A.toInt()
            p.strokeWidth = 3f
            for (x in 18 until size step 36) {
                c.drawLine(x.toFloat(), y - 9f, x.toFloat(), y + 9f, p)
            }
        }
        return bmp
    }

    private fun genGhostSkullBalaclava(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFF22272E.toInt(), 8)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        // Subtle knit balaclava fabric lines
        p.strokeWidth = 1.4f
        for (y in 0 until size step 4) {
            p.color = if (y % 8 == 0) 0x1C000000 else 0x12FFFFFF
            c.drawLine(0f, y.toFloat(), size.toFloat(), y.toFloat(), p)
        }

        val cx = size * 0.50f
        // Deep shadowed eye sockets (behind sunglasses / brow)
        p.color = 0xFF0E1116.toInt()
        c.drawOval(cx - size * 0.21f, size * 0.27f, cx - size * 0.04f, size * 0.42f, p)
        c.drawOval(cx + size * 0.04f, size * 0.27f, cx + size * 0.21f, size * 0.42f, p)

        // Painted distressed bone-white tactical skull jaw & cheekbones (CoD Ghost style)
        val skullPath = Path().apply {
            moveTo(cx - size * 0.24f, size * 0.44f)
            lineTo(cx - size * 0.14f, size * 0.42f)
            lineTo(cx - size * 0.05f, size * 0.46f)
            lineTo(cx, size * 0.41f)
            lineTo(cx + size * 0.05f, size * 0.46f)
            lineTo(cx + size * 0.14f, size * 0.42f)
            lineTo(cx + size * 0.24f, size * 0.44f)
            lineTo(cx + size * 0.26f, size * 0.59f)
            lineTo(cx + size * 0.19f, size * 0.72f)
            lineTo(cx + size * 0.12f, size * 0.87f)
            lineTo(cx, size * 0.90f)
            lineTo(cx - size * 0.12f, size * 0.87f)
            lineTo(cx - size * 0.19f, size * 0.72f)
            lineTo(cx - size * 0.26f, size * 0.59f)
            close()
        }
        p.color = 0xFFD9D5C8.toInt()
        c.drawPath(skullPath, p)

        // Cheekbone hollow shadow accents
        p.color = 0xFF282D34.toInt()
        val leftCheek = Path().apply {
            moveTo(cx - size * 0.23f, size * 0.56f)
            lineTo(cx - size * 0.14f, size * 0.62f)
            lineTo(cx - size * 0.18f, size * 0.72f)
            close()
        }
        val rightCheek = Path().apply {
            moveTo(cx + size * 0.23f, size * 0.56f)
            lineTo(cx + size * 0.14f, size * 0.62f)
            lineTo(cx + size * 0.18f, size * 0.72f)
            close()
        }
        c.drawPath(leftCheek, p)
        c.drawPath(rightCheek, p)

        // Nasal bone cavity (inverted heart/triangle)
        p.color = 0xFF101318.toInt()
        val nose = Path().apply {
            moveTo(cx, size * 0.47f)
            lineTo(cx + size * 0.048f, size * 0.60f)
            lineTo(cx + size * 0.014f, size * 0.61f)
            lineTo(cx, size * 0.57f)
            lineTo(cx - size * 0.014f, size * 0.61f)
            lineTo(cx - size * 0.048f, size * 0.60f)
            close()
        }
        c.drawPath(nose, p)

        // Dark mouth opening + crisp skull teeth rows
        p.color = 0xFF14181E.toInt()
        c.drawRoundRect(RectF(cx - size * 0.145f, size * 0.65f, cx + size * 0.145f, size * 0.80f), 8f, 8f, p)

        // Individual upper & lower skull teeth
        p.color = 0xFFECE8DC.toInt()
        val teethCount = 6
        val teethW = size * 0.25f
        val startX = cx - teethW * 0.5f
        val toothW = teethW / teethCount
        for (t in 0 until teethCount) {
            val tx0 = startX + t * toothW + 2.2f
            val tx1 = startX + (t + 1) * toothW - 2.2f
            // Upper tooth
            c.drawRoundRect(RectF(tx0, size * 0.64f, tx1, size * 0.715f), 3f, 3f, p)
            // Lower tooth
            c.drawRoundRect(RectF(tx0, size * 0.73f, tx1, size * 0.805f), 3f, 3f, p)
        }

        // Distressed battle paint wear / fabric grain over skull
        val rng = Random(919)
        for (i in 0..140) {
            p.color = if (rng.nextBoolean()) 0x2A1A1E24 else 0x1FFFFFFF
            val px = cx + (rng.nextFloat() - 0.5f) * size * 0.52f
            val py = size * 0.42f + rng.nextFloat() * size * 0.48f
            c.drawCircle(px, py, 1.5f + rng.nextFloat() * 3.5f, p)
        }
        return bmp
    }

    private fun genTacticalHalfMask(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFF232830.toInt(), 8)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val cx = size * 0.5f
        // Upper tactical skin strip across eye/bridge area
        p.color = 0xFFD0A084.toInt()
        c.drawRect(size * 0.18f, size * 0.26f, size * 0.82f, size * 0.48f, p)
        // Brow shadow
        p.color = 0x55281C14
        c.drawRect(size * 0.22f, size * 0.28f, size * 0.78f, size * 0.34f, p)
        // Lower ballistic mesh respirator mask
        p.color = 0xFF1A1E24.toInt()
        c.drawRect(0f, size * 0.47f, size.toFloat(), size.toFloat(), p)
        // Hex/mesh vent lines over nose & mouth
        p.color = 0xFF333B46.toInt()
        p.strokeWidth = 2.5f
        for (y in (size * 0.54f).toInt() until (size * 0.84f).toInt() step 8) {
            c.drawLine(cx - size * 0.15f, y.toFloat(), cx + size * 0.15f, y.toFloat(), p)
        }
        // Respirator side valve detail
        p.color = 0xFF0E1217.toInt()
        c.drawCircle(cx, size * 0.67f, size * 0.065f, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3f
        p.color = 0xFF475569.toInt()
        c.drawCircle(cx, size * 0.67f, size * 0.065f, p)
        return bmp
    }

    private fun genBallisticVisor(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, size.toFloat(), size.toFloat(),
                intArrayOf(0xFF475569.toInt(), 0xFF0F172A.toInt(), 0xFF020617.toInt()),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), p)
        p.shader = null
        // Crisp diagonal lens reflection
        p.color = 0x48FFFFFF
        val glint = Path().apply {
            moveTo(size * 0.12f, 0f)
            lineTo(size * 0.34f, 0f)
            lineTo(size * 0.08f, size.toFloat())
            lineTo(0f, size.toFloat())
            close()
        }
        c.drawPath(glint, p)
        p.color = 0x24FFFFFF
        c.drawLine(0f, size * 0.14f, size.toFloat(), size * 0.06f, p)
        return bmp
    }

    private fun genCombatBoot(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFF2B241E.toInt(), 10)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // Cordura upper weave
        p.color = 0x26000000
        for (y in 0 until size step 5) {
            c.drawLine(0f, y.toFloat(), size.toFloat(), y.toFloat(), p)
        }
        // Sole & leather welt stitching near bottom
        p.color = 0xFF141619.toInt()
        c.drawRect(0f, size * 0.78f, size.toFloat(), size.toFloat(), p)
        p.color = 0xFF9E7B4F.toInt()
        p.strokeWidth = 2.5f
        c.drawLine(0f, size * 0.76f, size.toFloat(), size * 0.76f, p)
        return bmp
    }

    private fun genForearmSkin(size: Int): Bitmap {
        val bmp = genNoiseTint(size, 0xFFD9A686.toInt(), 8)
        val c = Canvas(bmp)
        val p = Paint().apply {
            shader = LinearGradient(
                0f, 0f, size.toFloat(), 0f,
                intArrayOf(0x225A3422, 0x00FFFFFF, 0x1E4A2A1A),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), p)
        return bmp
    }
}
