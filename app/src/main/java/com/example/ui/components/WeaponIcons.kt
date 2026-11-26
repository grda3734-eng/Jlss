package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.model.MeleeId
import com.example.model.WeaponId
import com.example.ui.theme.StrikeZoneColors

@Composable
fun WeaponSilhouetteIcon(
    weaponId: WeaponId,
    modifier: Modifier = Modifier,
    tint: Color = Color(0xFFE2E8F0)
) {
    val isMythic = weaponId == WeaponId.AK47_MYTHIC
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val accent = if (isMythic) StrikeZoneColors.MythicCyan else tint

        when (weaponId) {
            WeaponId.M4A1 -> {
                // Stock
                drawRoundRect(tint, Offset(w * 0.06f, h * 0.36f), Size(w * 0.18f, h * 0.22f), CornerRadius(3f))
                // Receiver
                drawRoundRect(tint, Offset(w * 0.24f, h * 0.34f), Size(w * 0.26f, h * 0.18f), CornerRadius(3f))
                // Handguard + Barrel
                drawRect(tint, Offset(w * 0.50f, h * 0.35f), Size(w * 0.24f, h * 0.13f))
                drawRect(tint, Offset(w * 0.74f, h * 0.39f), Size(w * 0.20f, h * 0.05f))
                // Holo sight
                drawRect(tint, Offset(w * 0.34f, h * 0.22f), Size(w * 0.11f, h * 0.11f))
                // Curved mag & pistol grip
                val mag = Path().apply {
                    moveTo(w * 0.38f, h * 0.52f)
                    lineTo(w * 0.45f, h * 0.52f)
                    lineTo(w * 0.49f, h * 0.80f)
                    lineTo(w * 0.41f, h * 0.80f)
                    close()
                }
                drawPath(mag, tint)
                val grip = Path().apply {
                    moveTo(w * 0.25f, h * 0.52f)
                    lineTo(w * 0.31f, h * 0.52f)
                    lineTo(w * 0.27f, h * 0.74f)
                    lineTo(w * 0.21f, h * 0.74f)
                    close()
                }
                drawPath(grip, tint)
            }

            WeaponId.AK47, WeaponId.AK47_MYTHIC -> {
                val baseTint = if (isMythic) Color(0xFFC084FC) else tint
                // Stock
                val stock = Path().apply {
                    moveTo(w * 0.06f, h * 0.38f)
                    lineTo(w * 0.26f, h * 0.35f)
                    lineTo(w * 0.26f, h * 0.50f)
                    lineTo(w * 0.06f, h * 0.58f)
                    close()
                }
                drawPath(stock, baseTint)
                // Receiver + Plasma core
                drawRoundRect(baseTint, Offset(w * 0.26f, h * 0.33f), Size(w * 0.26f, h * 0.17f), CornerRadius(3f))
                if (isMythic) {
                    drawRect(accent, Offset(w * 0.30f, h * 0.38f), Size(w * 0.36f, h * 0.06f))
                }
                // Handguard + Barrel
                drawRect(baseTint, Offset(w * 0.52f, h * 0.34f), Size(w * 0.19f, h * 0.14f))
                drawRect(baseTint, Offset(w * 0.71f, h * 0.37f), Size(w * 0.23f, h * 0.06f))
                // Banana Mag
                val mag = Path().apply {
                    moveTo(w * 0.41f, h * 0.50f)
                    lineTo(w * 0.48f, h * 0.50f)
                    quadraticTo(w * 0.53f, h * 0.68f, w * 0.56f, h * 0.82f)
                    lineTo(w * 0.47f, h * 0.84f)
                    quadraticTo(w * 0.43f, h * 0.68f, w * 0.41f, h * 0.50f)
                    close()
                }
                drawPath(mag, if (isMythic) StrikeZoneColors.MythicCyan else tint)
                // Grip
                drawRect(baseTint, Offset(w * 0.27f, h * 0.50f), Size(w * 0.06f, h * 0.22f))
            }

            WeaponId.MP5 -> {
                drawLine(tint, Offset(w * 0.08f, h * 0.41f), Offset(w * 0.26f, h * 0.41f), strokeWidth = h * 0.08f)
                drawRoundRect(tint, Offset(w * 0.26f, h * 0.33f), Size(w * 0.32f, h * 0.18f), CornerRadius(4f))
                // Suppressor
                drawRoundRect(tint, Offset(w * 0.58f, h * 0.35f), Size(w * 0.28f, h * 0.13f), CornerRadius(3f))
                // Curved SMG mag
                val mag = Path().apply {
                    moveTo(w * 0.46f, h * 0.51f)
                    lineTo(w * 0.53f, h * 0.51f)
                    lineTo(w * 0.57f, h * 0.80f)
                    lineTo(w * 0.49f, h * 0.80f)
                    close()
                }
                drawPath(mag, tint)
                drawRect(tint, Offset(w * 0.30f, h * 0.51f), Size(w * 0.07f, h * 0.22f))
            }

            WeaponId.P90 -> {
                drawRoundRect(tint, Offset(w * 0.14f, h * 0.34f), Size(w * 0.56f, h * 0.28f), CornerRadius(8f))
                drawRect(Color(0xFF0A0E14), Offset(w * 0.25f, h * 0.46f), Size(w * 0.12f, h * 0.10f))
                drawRect(Color(0xFFF59E0B), Offset(w * 0.32f, h * 0.28f), Size(w * 0.30f, h * 0.07f))
                drawRect(tint, Offset(w * 0.70f, h * 0.40f), Size(w * 0.20f, h * 0.10f))
            }

            WeaponId.SHOTGUN -> {
                val stock = Path().apply {
                    moveTo(w * 0.06f, h * 0.48f)
                    lineTo(w * 0.28f, h * 0.38f)
                    lineTo(w * 0.28f, h * 0.54f)
                    lineTo(w * 0.08f, h * 0.65f)
                    close()
                }
                drawPath(stock, tint)
                drawRect(tint, Offset(w * 0.28f, h * 0.37f), Size(w * 0.24f, h * 0.16f))
                drawRect(tint, Offset(w * 0.52f, h * 0.38f), Size(w * 0.42f, h * 0.07f))
                drawRect(tint, Offset(w * 0.52f, h * 0.47f), Size(w * 0.34f, h * 0.06f))
                drawRoundRect(tint, Offset(w * 0.58f, h * 0.45f), Size(w * 0.16f, h * 0.11f), CornerRadius(2f))
            }

            WeaponId.AWP -> {
                drawRoundRect(tint, Offset(w * 0.04f, h * 0.39f), Size(w * 0.22f, h * 0.20f), CornerRadius(3f))
                drawRoundRect(tint, Offset(w * 0.26f, h * 0.38f), Size(w * 0.28f, h * 0.15f), CornerRadius(2f))
                // Long Barrel
                drawRect(tint, Offset(w * 0.54f, h * 0.39f), Size(w * 0.42f, h * 0.055f))
                // Precision Scope
                drawRoundRect(tint, Offset(w * 0.30f, h * 0.22f), Size(w * 0.26f, h * 0.10f), CornerRadius(3f))
                drawRect(tint, Offset(w * 0.34f, h * 0.32f), Size(w * 0.04f, h * 0.06f))
                drawRect(tint, Offset(w * 0.48f, h * 0.32f), Size(w * 0.04f, h * 0.06f))
                // Mag
                drawRect(tint, Offset(w * 0.38f, h * 0.53f), Size(w * 0.08f, h * 0.18f))
            }

            WeaponId.DEAGLE -> {
                drawRoundRect(tint, Offset(w * 0.24f, h * 0.28f), Size(w * 0.52f, h * 0.18f), CornerRadius(3f))
                val grip = Path().apply {
                    moveTo(w * 0.26f, h * 0.46f)
                    lineTo(w * 0.40f, h * 0.46f)
                    lineTo(w * 0.34f, h * 0.78f)
                    lineTo(w * 0.21f, h * 0.78f)
                    close()
                }
                drawPath(grip, tint)
                drawCircle(tint, w * 0.05f, Offset(w * 0.44f, h * 0.51f), style = Stroke(width = 3f))
            }
        }
    }
}

@Composable
fun MeleeSilhouetteIcon(
    meleeId: MeleeId,
    modifier: Modifier = Modifier,
    tint: Color = Color(0xFFE2E8F0)
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        when (meleeId) {
            MeleeId.KNIFE -> {
                drawLine(tint, Offset(w * 0.18f, h * 0.74f), Offset(w * 0.38f, h * 0.56f), strokeWidth = h * 0.13f, cap = StrokeCap.Round)
                drawLine(StrikeZoneColors.Gold, Offset(w * 0.34f, h * 0.46f), Offset(w * 0.46f, h * 0.62f), strokeWidth = h * 0.08f, cap = StrokeCap.Round)
                val blade = Path().apply {
                    moveTo(w * 0.40f, h * 0.54f)
                    lineTo(w * 0.80f, h * 0.20f)
                    lineTo(w * 0.66f, h * 0.46f)
                    lineTo(w * 0.46f, h * 0.60f)
                    close()
                }
                drawPath(blade, tint)
            }
            MeleeId.WRENCH -> {
                drawLine(tint, Offset(w * 0.16f, h * 0.76f), Offset(w * 0.66f, h * 0.30f), strokeWidth = h * 0.14f, cap = StrokeCap.Round)
                drawCircle(tint, w * 0.16f, Offset(w * 0.72f, h * 0.25f), style = Stroke(width = h * 0.12f))
            }
            MeleeId.KATANA -> {
                drawLine(StrikeZoneColors.Gold, Offset(w * 0.14f, h * 0.78f), Offset(w * 0.34f, h * 0.60f), strokeWidth = h * 0.10f, cap = StrokeCap.Round)
                drawLine(StrikeZoneColors.Gold, Offset(w * 0.30f, h * 0.50f), Offset(w * 0.42f, h * 0.66f), strokeWidth = h * 0.07f, cap = StrokeCap.Round)
                val blade = Path().apply {
                    moveTo(w * 0.36f, h * 0.58f)
                    quadraticTo(w * 0.62f, h * 0.38f, w * 0.88f, h * 0.14f)
                    lineTo(w * 0.84f, h * 0.24f)
                    quadraticTo(w * 0.60f, h * 0.45f, w * 0.40f, h * 0.62f)
                    close()
                }
                drawPath(blade, tint)
            }
        }
    }
}

@Composable
fun MedkitSilhouetteIcon(
    modifier: Modifier = Modifier,
    boxTint: Color = Color(0xFFF1F5F9),
    crossTint: Color = Color(0xFFEF4444)
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(boxTint, Offset(w * 0.16f, h * 0.26f), Size(w * 0.68f, h * 0.54f), CornerRadius(6f))
        drawRoundRect(boxTint, Offset(w * 0.36f, h * 0.14f), Size(w * 0.28f, h * 0.14f), CornerRadius(4f), style = Stroke(width = 3f))
        drawRect(crossTint, Offset(w * 0.45f, h * 0.36f), Size(w * 0.10f, h * 0.34f))
        drawRect(crossTint, Offset(w * 0.33f, h * 0.48f), Size(w * 0.34f, h * 0.10f))
    }
}
