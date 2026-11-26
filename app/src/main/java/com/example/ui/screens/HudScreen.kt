package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.GameConstants
import com.example.model.GameMode
import com.example.model.HitmarkerEvent
import com.example.model.HudControlId
import com.example.model.HudControlPlacement
import com.example.model.HudLayoutConfig
import com.example.model.HudSnapshot
import com.example.model.SupplyDropState
import com.example.model.Team
import com.example.model.UiBannerEvent
import com.example.model.WeaponId
import com.example.ui.components.MedkitSilhouetteIcon
import com.example.ui.components.MeleeSilhouetteIcon
import com.example.ui.components.WeaponSilhouetteIcon
import com.example.ui.theme.OrbitronFontFamily
import com.example.ui.theme.RajdhaniFontFamily
import com.example.ui.theme.StrikeZoneColors
import com.example.ui.theme.VazirmatnFontFamily
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun HudScreen(
    snapshot: HudSnapshot,
    hudLayout: HudLayoutConfig,
    muted: Boolean,
    hitmarkerEvent: HitmarkerEvent?,
    bannerEvent: UiBannerEvent?,
    damageFlashCount: Long,
    onMoveStick: (Float, Float) -> Unit,
    onLookDrag: (Float, Float) -> Unit,
    onFireChanged: (Boolean) -> Unit,
    onToggleAds: () -> Unit,
    onJump: () -> Unit,
    onCrouchSlide: () -> Unit,
    onReload: () -> Unit,
    onHeal: () -> Unit,
    onInteract: () -> Unit,
    onSelectSlot: (Int) -> Unit,
    onToggleMute: () -> Unit,
    onToggleScoreboard: () -> Unit,
    onPause: () -> Unit
) {
    BackHandler { onPause() }

    // Damage flash alpha animation
    val damageAlpha = remember { Animatable(0f) }
    LaunchedEffect(damageFlashCount) {
        if (damageFlashCount > 0L) {
            damageAlpha.snapTo(0.75f)
            damageAlpha.animateTo(0f, tween(340))
        }
    }

    // Transient Hitmarker visibility
    var activeHitmarker by remember { mutableStateOf<HitmarkerEvent?>(null) }
    LaunchedEffect(hitmarkerEvent?.id) {
        if (hitmarkerEvent != null) {
            activeHitmarker = hitmarkerEvent
            delay(175L)
            activeHitmarker = null
        }
    }

    // Transient Banner visibility
    var visibleBanner by remember { mutableStateOf<UiBannerEvent?>(null) }
    LaunchedEffect(bannerEvent?.id) {
        if (bannerEvent != null) {
            visibleBanner = bannerEvent
            delay(2100L)
            visibleBanner = null
        }
    }

    val isScopeOverlay = snapshot.activeSlot < 2 &&
        snapshot.activeWeapon == WeaponId.AWP &&
        snapshot.adsBlend > 0.78f &&
        !snapshot.isDead

    val currentLookDrag by rememberUpdatedState(onLookDrag)
    val lowHpPulseTransition = rememberInfiniteTransition(label = "low_hp_pulse")
    val lowHpPulse by lowHpPulseTransition.animateFloat(
        initialValue = 0.14f,
        targetValue = 0.36f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520),
            repeatMode = RepeatMode.Reverse
        ),
        label = "low_hp_alpha"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Full-screen Multi-Touch Look Region (behind controls)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        val lastPos = HashMap<Long, Offset>()
                        while (true) {
                            val event = awaitPointerEvent()
                            for (change in event.changes) {
                                val pid = change.id.value
                                if (!change.pressed || change.changedToUpIgnoreConsumed()) {
                                    lastPos.remove(pid)
                                } else if (change.pressed && !change.previousPressed) {
                                    if (!change.isConsumed) {
                                        lastPos[pid] = change.position
                                    }
                                } else if (change.pressed) {
                                    val prev = lastPos[pid]
                                    if (prev != null && !change.isConsumed) {
                                        val delta = change.position - prev
                                        if (delta.x != 0f || delta.y != 0f) {
                                            currentLookDrag(delta.x, delta.y)
                                            change.consume()
                                        }
                                        lastPos[pid] = change.position
                                    } else if (prev == null && !change.isConsumed) {
                                        lastPos[pid] = change.position
                                    }
                                }
                            }
                        }
                    }
                }
                .testTag("hud_look_area")
        )

        // 2. AWP Sniper Precision Scope Overlay
        if (isScopeOverlay) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val radius = size.minDimension * 0.41f

                // Outer black mask around scope lens
                val path = Path().apply {
                    addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
                    addOval(androidx.compose.ui.geometry.Rect(cx - radius, cy - radius, cx + radius, cy + radius))
                    fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
                }
                drawPath(path, Color(0xF5020408))
                drawCircle(Color(0xFF1F2937), radius, Offset(cx, cy), style = Stroke(width = 8f))
                drawLine(Color(0xCC000000), Offset(cx - radius, cy), Offset(cx + radius, cy), strokeWidth = 2.5f)
                drawLine(Color(0xCC000000), Offset(cx, cy - radius), Offset(cx, cy + radius), strokeWidth = 2.5f)

                // Mil-dots
                for (m in -3..3) {
                    if (m == 0) continue
                    val d = m * (radius * 0.22f)
                    drawCircle(Color(0xFFEF4444), 3.5f, Offset(cx + d, cy))
                    drawCircle(Color(0xFFEF4444), 3.5f, Offset(cx, cy + d))
                }
                drawCircle(Color(0xFF22FF66), 4.5f, Offset(cx, cy))
            }
        } else if (!snapshot.isDead) {
            // 3. Dynamic Tactical Crosshair
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val gap = snapshot.crosshairSpread.dp.toPx() * 0.55f
                val len = 9.dp.toPx()
                val col = Color(0xEEF8FAFC)
                drawLine(col, Offset(cx - gap - len, cy), Offset(cx - gap, cy), strokeWidth = 2.4f, cap = StrokeCap.Round)
                drawLine(col, Offset(cx + gap, cy), Offset(cx + gap + len, cy), strokeWidth = 2.4f, cap = StrokeCap.Round)
                drawLine(col, Offset(cx, cy - gap - len), Offset(cx, cy - gap), strokeWidth = 2.4f, cap = StrokeCap.Round)
                drawLine(col, Offset(cx, cy + gap), Offset(cx, cy + gap + len), strokeWidth = 2.4f, cap = StrokeCap.Round)
                drawCircle(StrikeZoneColors.Gold, 2.2f, Offset(cx, cy))
            }
        }

        // 4. Hitmarker X
        activeHitmarker?.let { hm ->
            val hmColor = when {
                hm.killed -> StrikeZoneColors.TeamRed
                hm.headshot -> StrikeZoneColors.Gold
                else -> Color.White
            }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val inner = 6.dp.toPx()
                val outer = 16.dp.toPx()
                val stroke = if (hm.killed) 4.2f else 3f
                drawLine(hmColor, Offset(cx - outer, cy - outer), Offset(cx - inner, cy - inner), stroke, StrokeCap.Round)
                drawLine(hmColor, Offset(cx + inner, cy - inner), Offset(cx + outer, cy - outer), stroke, StrokeCap.Round)
                drawLine(hmColor, Offset(cx - outer, cy + outer), Offset(cx - inner, cy + inner), stroke, StrokeCap.Round)
                drawLine(hmColor, Offset(cx + inner, cy + inner), Offset(cx + outer, cy + outer), stroke, StrokeCap.Round)
            }
        }

        // 5. Damage Flash + Low-HP Heartbeat Vignette
        val vignetteAlpha = maxOf(
            damageAlpha.value * 0.65f,
            if (!snapshot.isDead && snapshot.health < 35f) lowHpPulse else 0f
        )
        if (vignetteAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color.Transparent, Color.Red.copy(alpha = vignetteAlpha))
                        )
                    )
            )
        }

        // 6. Top HUD Bar + Minimap + Kill Feed
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            // Left: Rotating Radar Minimap + Kill Feed
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TacticalRadarMinimap(snapshot = snapshot)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    snapshot.killFeed.takeLast(4).forEach { entry ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xB80A1019))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = entry.killerName,
                                fontFamily = RajdhaniFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = if (entry.killerTeam == Team.BLUE) StrikeZoneColors.TeamBlue else StrikeZoneColors.TeamRed
                            )
                            Text(
                                text = if (entry.headshot) "🎯" else "•",
                                fontSize = 10.sp
                            )
                            Text(
                                text = entry.weaponName,
                                fontFamily = RajdhaniFontFamily,
                                fontSize = 10.sp,
                                color = StrikeZoneColors.Gold
                            )
                            Text(
                                text = entry.victimName,
                                fontFamily = RajdhaniFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = if (entry.victimTeam == Team.BLUE) StrikeZoneColors.TeamBlue else StrikeZoneColors.TeamRed
                            )
                        }
                    }
                }
            }

            // Center: Match Scoreboard Pill + Timer + Dynamic Banner
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xD90A1019))
                        .border(1.dp, StrikeZoneColors.PanelBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 14.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "${snapshot.blueScore}",
                        fontFamily = OrbitronFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        color = StrikeZoneColors.TeamBlue
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val mins = (snapshot.timeRemaining.toInt()) / 60
                        val secs = (snapshot.timeRemaining.toInt()) % 60
                        Text(
                            text = "%02d:%02d".format(mins, secs),
                            fontFamily = OrbitronFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = StrikeZoneColors.TextPrimary
                        )
                        Text(
                            text = if (snapshot.gameMode == GameMode.DEATHMATCH) "FFA • ${snapshot.targetScore}" else "TARGET ${snapshot.targetScore}",
                            fontFamily = RajdhaniFontFamily,
                            fontSize = 10.sp,
                            color = StrikeZoneColors.Gold
                        )
                    }
                    Text(
                        text = "${snapshot.redScore}",
                        fontFamily = OrbitronFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        color = StrikeZoneColors.TeamRed
                    )
                }

                AnimatedVisibility(
                    visible = visibleBanner != null,
                    enter = fadeIn(tween(150)),
                    exit = fadeOut(tween(250))
                ) {
                    visibleBanner?.let { b ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (b.highlight) Color(0xE63D124F) else Color(0xDE0B121E))
                                .border(1.dp, if (b.highlight) StrikeZoneColors.MythicPurple else StrikeZoneColors.Gold, RoundedCornerShape(999.dp))
                                .padding(horizontal = 14.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(b.text, fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
                            if (b.points > 0) {
                                Text("+${b.points}", fontFamily = OrbitronFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = StrikeZoneColors.Gold)
                            }
                        }
                    }
                }
            }

            // Right: FPS + Sound + Scoreboard + Pause
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${snapshot.currentFps} FPS",
                    fontFamily = OrbitronFontFamily,
                    fontSize = 11.sp,
                    color = StrikeZoneColors.HealGreen,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xB80A1019))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
                HudTopIconButton(
                    onClick = onToggleMute,
                    testTag = "hud_mute_button"
                ) {
                    Icon(
                        imageVector = if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Audio",
                        tint = if (muted) StrikeZoneColors.TeamRed else StrikeZoneColors.Cyan
                    )
                }
                HudTopIconButton(
                    onClick = onToggleScoreboard,
                    testTag = "hud_scoreboard_button"
                ) {
                    Icon(Icons.Filled.EmojiEvents, contentDescription = "Scoreboard", tint = StrikeZoneColors.Gold)
                }
                HudTopIconButton(
                    onClick = onPause,
                    testTag = "hud_pause_button"
                ) {
                    Icon(Icons.Filled.Pause, contentDescription = "Pause", tint = Color.White)
                }
            }
        }

        // 7. Customizable Touch Controls Layer
        if (!snapshot.isDead) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val maxW = maxWidth
                val maxH = maxHeight

                // Left Movement Joystick
                val stickP = hudLayout[HudControlId.STICK] ?: GameConstants.DEFAULT_HUD_LAYOUT.getValue(HudControlId.STICK)
                PlacedHudControl(maxW, maxH, stickP, 134.dp) {
                    VirtualMoveJoystick(
                        onMove = onMoveStick,
                        modifier = Modifier.testTag("hud_stick")
                    )
                }

                // FIRE Button (also supports simultaneous aim-dragging while holding!)
                val fireP = hudLayout[HudControlId.FIRE] ?: GameConstants.DEFAULT_HUD_LAYOUT.getValue(HudControlId.FIRE)
                PlacedHudControl(maxW, maxH, fireP, 90.dp) {
                    FireActionButton(
                        isMelee = snapshot.isMeleeEquipped,
                        isSniperReleaseFire = snapshot.isSniperReleaseFire,
                        onFireChanged = onFireChanged,
                        onLookDrag = onLookDrag,
                        modifier = Modifier.testTag("hud_fire")
                    )
                }

                // ADS / Heavy Melee Button
                if (!snapshot.isMedkitEquipped) {
                    val adsP = hudLayout[HudControlId.ADS] ?: GameConstants.DEFAULT_HUD_LAYOUT.getValue(HudControlId.ADS)
                    PlacedHudControl(maxW, maxH, adsP, 62.dp) {
                        TacticalCircleButton(
                            size = 62.dp,
                            active = snapshot.isAds,
                            accent = if (snapshot.isMeleeEquipped) StrikeZoneColors.TeamRed else StrikeZoneColors.Cyan,
                            label = if (snapshot.isMeleeEquipped) "HEAVY" else "ADS",
                            onClick = onToggleAds,
                            onLookDrag = onLookDrag,
                            testTag = "hud_ads"
                        ) {
                            Icon(Icons.Filled.GpsFixed, contentDescription = "Aim", tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                    }
                }

                // JUMP Button
                val jumpP = hudLayout[HudControlId.JUMP] ?: GameConstants.DEFAULT_HUD_LAYOUT.getValue(HudControlId.JUMP)
                PlacedHudControl(maxW, maxH, jumpP, 62.dp) {
                    TacticalCircleButton(
                        size = 62.dp,
                        active = false,
                        accent = StrikeZoneColors.Gold,
                        label = "JUMP",
                        onClick = onJump,
                        onLookDrag = onLookDrag,
                        testTag = "hud_jump"
                    ) {
                        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Jump", tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                }

                // CROUCH / SLIDE Button
                val crouchP = hudLayout[HudControlId.CROUCH] ?: GameConstants.DEFAULT_HUD_LAYOUT.getValue(HudControlId.CROUCH)
                PlacedHudControl(maxW, maxH, crouchP, 58.dp) {
                    TacticalCircleButton(
                        size = 58.dp,
                        active = snapshot.isSliding,
                        accent = StrikeZoneColors.GoldOrange,
                        label = if (snapshot.isSliding) "SLIDE" else "CROUCH",
                        onClick = onCrouchSlide,
                        onLookDrag = onLookDrag,
                        testTag = "hud_crouch"
                    ) {
                        Text("⏷", fontSize = 18.sp, color = Color.White)
                    }
                }

                // RELOAD Button (shown when holding gun)
                if (snapshot.activeSlot < 2) {
                    val reloadP = hudLayout[HudControlId.RELOAD] ?: GameConstants.DEFAULT_HUD_LAYOUT.getValue(HudControlId.RELOAD)
                    PlacedHudControl(maxW, maxH, reloadP, 56.dp) {
                        TacticalCircleButton(
                            size = 56.dp,
                            active = snapshot.isReloading,
                            accent = StrikeZoneColors.Gold,
                            label = if (snapshot.isReloading) "${(snapshot.reloadProgress * 100).roundToInt()}%" else "RELOAD",
                            onClick = onReload,
                            onLookDrag = onLookDrag,
                            testTag = "hud_reload"
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Reload", tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                    }
                }

                // HEAL Button (shown when holding medkits or actively healing)
                if (snapshot.medkitCount > 0 || snapshot.isHealing) {
                    val healP = hudLayout[HudControlId.HEAL] ?: GameConstants.DEFAULT_HUD_LAYOUT.getValue(HudControlId.HEAL)
                    PlacedHudControl(maxW, maxH, healP, 62.dp) {
                        TacticalCircleButton(
                            size = 62.dp,
                            active = snapshot.isHealing,
                            accent = StrikeZoneColors.HealGreen,
                            label = if (snapshot.isHealing) "${(snapshot.healProgress * 100).roundToInt()}%" else "HEAL x${snapshot.medkitCount}",
                            onClick = onHeal,
                            onLookDrag = onLookDrag,
                            testTag = "hud_heal"
                        ) {
                            Icon(Icons.Filled.LocalHospital, contentDescription = "Heal", tint = StrikeZoneColors.HealGreen, modifier = Modifier.size(24.dp))
                        }
                    }
                }

                // INTERACT Button (shown near supply crate or ground loot)
                snapshot.nearbyInteractPrompt?.let { prompt ->
                    val interP = hudLayout[HudControlId.INTERACT] ?: GameConstants.DEFAULT_HUD_LAYOUT.getValue(HudControlId.INTERACT)
                    val currentInteract by rememberUpdatedState(onInteract)
                    val currentInterLook by rememberUpdatedState(onLookDrag)
                    PlacedHudControl(maxW, maxH, interP, 230.dp, 52.dp) {
                        Row(
                            modifier = Modifier
                                .size(230.dp, 50.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xEB101B2D))
                                .border(1.5.dp, StrikeZoneColors.Gold, RoundedCornerShape(10.dp))
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        down.consume()
                                        currentInteract()
                                        var prev = down.position
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val ch = event.changes.firstOrNull { it.id == down.id }
                                            if (ch == null || !ch.pressed || ch.changedToUpIgnoreConsumed()) break
                                            ch.consume()
                                            val d = ch.position - prev
                                            if (d.x != 0f || d.y != 0f) {
                                                currentInterLook(d.x, d.y)
                                            }
                                            prev = ch.position
                                        }
                                    }
                                }
                                .padding(horizontal = 12.dp)
                                .testTag("hud_interact"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Inventory2, contentDescription = "Interact", tint = StrikeZoneColors.Gold, modifier = Modifier.size(20.dp))
                            Text(
                                text = prompt,
                                fontFamily = RajdhaniFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }

                // BOTTOM SLOTS + AMMO + HP BAR
                val slotsP = hudLayout[HudControlId.SLOTS] ?: GameConstants.DEFAULT_HUD_LAYOUT.getValue(HudControlId.SLOTS)
                PlacedHudControl(maxW, maxH, slotsP, 440.dp, 86.dp) {
                    BottomWeaponAndHealthDock(
                        snapshot = snapshot,
                        onSelectSlot = onSelectSlot
                    )
                }
            }
        }

        // 8. Respawn Overlay when Player is Dead
        if (snapshot.isDead) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x99060910)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xEB0E1522))
                        .border(1.5.dp, StrikeZoneColors.TeamRed, RoundedCornerShape(12.dp))
                        .padding(horizontal = 28.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "ELIMINATED",
                        fontFamily = OrbitronFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 20.sp,
                        color = StrikeZoneColors.TeamRed
                    )
                    Text(
                        text = "REDEPLOYING IN %.1fs...".format(snapshot.respawnTimer),
                        fontFamily = RajdhaniFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = StrikeZoneColors.TextPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun PlacedHudControl(
    maxW: Dp,
    maxH: Dp,
    placement: HudControlPlacement,
    width: Dp,
    height: Dp = width,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val xPx = with(density) { (maxW * (placement.xPct / 100f) - width * 0.5f).roundToPx() }
    val yPx = with(density) { (maxH * (placement.yPct / 100f) - height * 0.5f).roundToPx() }
    Box(
        modifier = Modifier
            .offset { IntOffset(xPx, yPx) }
            .size(width, height)
            .scale(placement.scale),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun VirtualMoveJoystick(
    onMove: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var knobX by remember { mutableFloatStateOf(0f) }
    var knobY by remember { mutableFloatStateOf(0f) }
    var sprinting by remember { mutableStateOf(false) }
    val currentOnMove by rememberUpdatedState(onMove)

    Box(
        modifier = modifier
            .size(134.dp)
            .pointerInput(Unit) {
                val maxRadius = size.width * 0.36f
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val center = Offset(size.width * 0.5f, size.height * 0.5f)
                    fun updateFromPos(p: Offset) {
                        var dx = p.x - center.x
                        var dy = p.y - center.y
                        val dist = hypot(dx, dy)
                        if (dist > maxRadius && dist > 1e-3f) {
                            dx = dx / dist * maxRadius
                            dy = dy / dist * maxRadius
                        }
                        knobX = dx
                        knobY = dy
                        val nx = (dx / maxRadius).coerceIn(-1f, 1f)
                        val ny = (dy / maxRadius).coerceIn(-1f, 1f)
                        sprinting = ny < -0.75f
                        currentOnMove(nx, ny)
                    }
                    updateFromPos(down.position)

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed || change.changedToUpIgnoreConsumed()) {
                            break
                        }
                        change.consume()
                        updateFromPos(change.position)
                    }
                    knobX = 0f
                    knobY = 0f
                    sprinting = false
                    currentOnMove(0f, 0f)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension * 0.44f
            val c = Offset(size.width * 0.5f, size.height * 0.5f)
            drawCircle(Color(0x440D1522), r, c)
            drawCircle(if (sprinting) StrikeZoneColors.Gold else Color(0x44FFFFFF), r, c, style = Stroke(width = 2.5f))
            drawCircle(
                color = if (sprinting) StrikeZoneColors.Gold else Color(0xCCFFFFFF),
                radius = r * 0.42f,
                center = Offset(c.x + knobX, c.y + knobY)
            )
        }
        if (sprinting) {
            Text(
                text = "SPRINT",
                fontFamily = OrbitronFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                color = StrikeZoneColors.Gold,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 2.dp)
            )
        }
    }
}

@Composable
private fun FireActionButton(
    isMelee: Boolean,
    isSniperReleaseFire: Boolean,
    onFireChanged: (Boolean) -> Unit,
    onLookDrag: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val currentFireChanged by rememberUpdatedState(onFireChanged)
    val currentLookDrag by rememberUpdatedState(onLookDrag)

    Box(
        modifier = modifier
            .size(90.dp)
            .clip(CircleShape)
            .background(if (pressed) Color(0xD9F5B82E) else Color(0x99DC2626))
            .border(2.5.dp, if (pressed) Color.White else StrikeZoneColors.Gold, CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    currentFireChanged(true)
                    var prev = down.position
                    while (true) {
                        val event = awaitPointerEvent()
                        val ch = event.changes.firstOrNull { it.id == down.id }
                        if (ch == null || !ch.pressed || ch.changedToUpIgnoreConsumed()) break
                        ch.consume()
                        val d = ch.position - prev
                        if (d.x != 0f || d.y != 0f) {
                            currentLookDrag(d.x, d.y)
                        }
                        prev = ch.position
                    }
                    pressed = false
                    currentFireChanged(false)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val primaryLabel = when {
            isMelee -> "SLASH"
            isSniperReleaseFire && pressed -> "AIMING"
            isSniperReleaseFire -> "SCOPE"
            else -> "FIRE"
        }
        val secondaryLabel = when {
            isMelee -> "STRIKE"
            isSniperReleaseFire && pressed -> "RELEASE"
            isSniperReleaseFire -> "REL FIRE"
            else -> "HOLD"
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = primaryLabel,
                fontFamily = OrbitronFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp,
                color = if (pressed) Color(0xFF090D14) else Color.White
            )
            Text(
                text = secondaryLabel,
                fontFamily = RajdhaniFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = if (pressed) Color(0xFF090D14) else Color(0xFFE2E8F0)
            )
        }
    }
}

@Composable
private fun TacticalCircleButton(
    size: Dp,
    active: Boolean,
    accent: Color,
    label: String,
    onClick: () -> Unit,
    onLookDrag: (Float, Float) -> Unit,
    testTag: String,
    icon: @Composable () -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLookDrag by rememberUpdatedState(onLookDrag)

    Box(
        modifier = Modifier
            .size(size)
            .scale(if (pressed) 0.92f else 1f)
            .clip(CircleShape)
            .background(
                when {
                    pressed -> accent.copy(alpha = 0.62f)
                    active -> accent.copy(alpha = 0.42f)
                    else -> Color(0x9E0D1420)
                }
            )
            .border(1.8.dp, if (active || pressed) accent else Color(0x44FFFFFF), CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    currentOnClick()
                    var prev = down.position
                    while (true) {
                        val event = awaitPointerEvent()
                        val ch = event.changes.firstOrNull { it.id == down.id }
                        if (ch == null || !ch.pressed || ch.changedToUpIgnoreConsumed()) break
                        ch.consume()
                        val d = ch.position - prev
                        if (d.x != 0f || d.y != 0f) {
                            currentOnLookDrag(d.x, d.y)
                        }
                        prev = ch.position
                    }
                    pressed = false
                }
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            icon()
            Text(
                text = label,
                fontFamily = RajdhaniFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                color = Color.White
            )
        }
    }
}

@Composable
private fun BottomWeaponAndHealthDock(
    snapshot: HudSnapshot,
    onSelectSlot: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .width(430.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xC80A1019))
            .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // HP + Stamina Bar + Current Weapon Ammo Readout
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${snapshot.health.roundToInt()}",
                        fontFamily = OrbitronFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        color = if (snapshot.health < 35f) StrikeZoneColors.TeamRed else StrikeZoneColors.HealGreen
                    )
                    LinearProgressIndicator(
                        progress = { (snapshot.health / snapshot.maxHealth).coerceIn(0f, 1f) },
                        modifier = Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(4.dp)),
                        color = if (snapshot.health < 35f) StrikeZoneColors.TeamRed else StrikeZoneColors.HealGreen,
                        trackColor = Color(0x26FFFFFF)
                    )
                }
                LinearProgressIndicator(
                    progress = { snapshot.stamina.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                    color = if (snapshot.stamina < 0.25f) StrikeZoneColors.GoldOrange else StrikeZoneColors.Cyan,
                    trackColor = Color(0x18FFFFFF)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            if (snapshot.activeSlot < 2) {
                Text(
                    text = "${snapshot.ammoInMag} / ${snapshot.ammoReserve}",
                    fontFamily = OrbitronFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = if (snapshot.ammoInMag <= 4) StrikeZoneColors.TeamRed else StrikeZoneColors.Gold
                )
            } else if (snapshot.isMeleeEquipped) {
                Text(
                    text = "MELEE • ${snapshot.meleeReachMeters}m",
                    fontFamily = RajdhaniFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = StrikeZoneColors.Cyan
                )
            } else {
                Text(
                    text = "MEDKIT x${snapshot.medkitCount}",
                    fontFamily = RajdhaniFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = StrikeZoneColors.HealGreen
                )
            }
        }

        // 4 Slots Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (snapshot.gameMode != GameMode.KNIVES) {
                SlotDockChip(
                    modifier = Modifier.weight(1f).testTag("hud_slot_0"),
                    active = snapshot.activeSlot == 0,
                    label = GameConstants.WEAPONS.getValue(snapshot.loadoutWeapons.first).name,
                    onClick = { onSelectSlot(0) }
                ) {
                    WeaponSilhouetteIcon(snapshot.loadoutWeapons.first, Modifier.size(44.dp, 22.dp))
                }
                SlotDockChip(
                    modifier = Modifier.weight(1f).testTag("hud_slot_1"),
                    active = snapshot.activeSlot == 1,
                    label = GameConstants.WEAPONS.getValue(snapshot.loadoutWeapons.second).name,
                    onClick = { onSelectSlot(1) }
                ) {
                    WeaponSilhouetteIcon(snapshot.loadoutWeapons.second, Modifier.size(44.dp, 22.dp))
                }
            }
            SlotDockChip(
                modifier = Modifier.weight(0.85f).testTag("hud_slot_2"),
                active = snapshot.activeSlot == 2,
                label = GameConstants.MELEES.getValue(snapshot.activeMelee).nameFa,
                onClick = { onSelectSlot(2) }
            ) {
                MeleeSilhouetteIcon(snapshot.activeMelee, Modifier.size(34.dp, 22.dp))
            }
            if (snapshot.medkitCount > 0) {
                SlotDockChip(
                    modifier = Modifier.weight(0.75f).testTag("hud_slot_3"),
                    active = snapshot.activeSlot == 3,
                    label = "x${snapshot.medkitCount}",
                    onClick = { onSelectSlot(3) }
                ) {
                    MedkitSilhouetteIcon(Modifier.size(26.dp, 22.dp))
                }
            }
        }
    }
}

@Composable
private fun SlotDockChip(
    modifier: Modifier = Modifier,
    active: Boolean,
    label: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) Color(0x40F5B82E) else Color(0xFF151E2E))
            .border(1.dp, if (active) StrikeZoneColors.Gold else Color(0x22FFFFFF), RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        icon()
        Text(
            text = label,
            fontFamily = RajdhaniFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
            color = if (active) StrikeZoneColors.Gold else StrikeZoneColors.TextSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun TacticalRadarMinimap(snapshot: HudSnapshot) {
    Canvas(
        modifier = Modifier
            .size(106.dp)
            .clip(CircleShape)
            .background(Color(0xC4080E18))
            .border(1.5.dp, Color(0x6638BDF8), CircleShape)
    ) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val radiusPx = size.minDimension * 0.48f
        val radarRangeMeters = 42f
        val scale = radiusPx / radarRangeMeters

        drawCircle(Color(0x2238BDF8), radiusPx * 0.5f, Offset(cx, cy), style = Stroke(1.2f))
        drawLine(Color(0x22FFFFFF), Offset(cx - radiusPx, cy), Offset(cx + radiusPx, cy), 1f)
        drawLine(Color(0x22FFFFFF), Offset(cx, cy - radiusPx), Offset(cx, cy + radiusPx), 1f)

        val cosY = cos(snapshot.playerYaw)
        val sinY = sin(snapshot.playerYaw)

        fun worldToRadar(wx: Float, wz: Float): Offset {
            val dx = wx - snapshot.playerX
            val dz = wz - snapshot.playerZ
            val localRight = dx * cosY - dz * sinY
            val localForward = -dx * sinY - dz * cosY
            var px = localRight * scale
            var py = -localForward * scale
            val d = hypot(px, py)
            if (d > radiusPx - 5f && d > 1e-3f) {
                val k = (radiusPx - 5f) / d
                px *= k; py *= k
            }
            return Offset(cx + px, cy + py)
        }

        // Supply drops (gold diamonds)
        snapshot.supplyDropsOnRadar.forEach { m ->
            val p = worldToRadar(m.x, m.z)
            val col = if (m.state == SupplyDropState.FALLING) StrikeZoneColors.Cyan else StrikeZoneColors.Gold
            val diamond = Path().apply {
                moveTo(p.x, p.y - 5f)
                lineTo(p.x + 5f, p.y)
                lineTo(p.x, p.y + 5f)
                lineTo(p.x - 5f, p.y)
                close()
            }
            drawPath(diamond, col)
        }

        // Bots
        snapshot.radarEntities.forEach { e ->
            val p = worldToRadar(e.x, e.z)
            val col = if (e.isFriendly) StrikeZoneColors.TeamBlue else StrikeZoneColors.TeamRed
            drawCircle(col, 4.2f, p)
        }

        // Player triangle at center
        val tri = Path().apply {
            moveTo(cx, cy - 7f)
            lineTo(cx + 5.5f, cy + 5.5f)
            lineTo(cx, cy + 2.5f)
            lineTo(cx - 5.5f, cy + 5.5f)
            close()
        }
        drawPath(tri, Color.White)
    }
}

@Composable
private fun HudTopIconButton(
    onClick: () -> Unit,
    testTag: String,
    icon: @Composable () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xC80A1019))
            .border(1.dp, StrikeZoneColors.PanelBorder, RoundedCornerShape(8.dp))
            .testTag(testTag)
    ) {
        icon()
    }
}
