package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.LobbyUiState
import com.example.model.GameConstants
import com.example.model.MeleeId
import com.example.model.SkinId
import com.example.model.WeaponId
import com.example.ui.components.MeleeSilhouetteIcon
import com.example.ui.components.WeaponSilhouetteIcon
import com.example.ui.theme.OrbitronFontFamily
import com.example.ui.theme.RajdhaniFontFamily
import com.example.ui.theme.StrikeZoneColors
import com.example.ui.theme.VazirmatnFontFamily

@Composable
fun LoadoutScreen(
    lobbyState: LobbyUiState,
    onBack: () -> Unit,
    onDeploy: () -> Unit,
    onSelectSlot: (Int) -> Unit,
    onSelectWeapon: (WeaponId) -> Unit,
    onSelectMelee: (MeleeId) -> Unit,
    onSelectSkin: (SkinId) -> Unit,
    onRotateStage: (Float) -> Unit
) {
    BackHandler { onBack() }

    val showingMelee = lobbyState.lobbyShowcaseMode == "melee"
    val weaponCfg = GameConstants.WEAPONS.getValue(lobbyState.selectedWeapon)
    val meleeCfg = GameConstants.MELEES.getValue(lobbyState.selectedMelee)
    val skinCfg = GameConstants.SKINS.getValue(lobbyState.selectedSkin)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xC2090D16),
                        Color(0x18090D16),
                        Color(0xC2090D16)
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                HeaderIconPill(
                    label = stringResource(R.string.action_back_lobby),
                    icon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back_lobby),
                            tint = StrikeZoneColors.Cyan,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = onBack,
                    testTag = "loadout_back_button",
                    accentBorder = Color(0x7338BDF8)
                )

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "LOADOUT ARMORY",
                        fontFamily = OrbitronFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        color = StrikeZoneColors.Gold
                    )
                    Text(
                        text = "3D WEAPON & MELEE CUSTOMIZATION",
                        fontFamily = RajdhaniFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        color = StrikeZoneColors.TextSecondary
                    )
                }

                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Brush.linearGradient(listOf(StrikeZoneColors.Gold, StrikeZoneColors.GoldOrange)))
                        .border(1.dp, Color(0xFFFFE28A), RoundedCornerShape(8.dp))
                        .clickable(onClick = onDeploy)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("loadout_deploy_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.action_deploy).uppercase(),
                        fontFamily = OrbitronFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 13.sp,
                        color = Color(0xFF090D14)
                    )
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.action_deploy),
                        tint = Color(0xFF090D14),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // 3-column Body
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Left Armory List
                Column(
                    modifier = Modifier
                        .widthIn(min = 230.dp, max = 290.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xD90B1019))
                        .border(1.dp, StrikeZoneColors.PanelBorder, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Slot 1 & Slot 2 tabs
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SlotTabButton(
                            modifier = Modifier.weight(1f).testTag("slot_0_tab"),
                            slotNumber = 1,
                            weaponName = GameConstants.WEAPONS.getValue(lobbyState.loadoutWeapons.first).name,
                            active = !showingMelee && lobbyState.activeLobbySlot == 0,
                            onClick = { onSelectSlot(0) }
                        )
                        SlotTabButton(
                            modifier = Modifier.weight(1f).testTag("slot_1_tab"),
                            slotNumber = 2,
                            weaponName = GameConstants.WEAPONS.getValue(lobbyState.loadoutWeapons.second).name,
                            active = !showingMelee && lobbyState.activeLobbySlot == 1,
                            onClick = { onSelectSlot(1) }
                        )
                    }

                    // Scrollable Weapons + Melees + Skins
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item {
                            Text(
                                text = "FIREARMS (SLOTS 1 & 2)",
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = StrikeZoneColors.Cyan
                            )
                        }
                        items(GameConstants.WEAPON_ORDER) { wId ->
                            val cfg = GameConstants.WEAPONS.getValue(wId)
                            val selected = !showingMelee && lobbyState.selectedWeapon == wId
                            val equippedSlot = when (wId) {
                                lobbyState.loadoutWeapons.first -> 1
                                lobbyState.loadoutWeapons.second -> 2
                                else -> null
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        when {
                                            cfg.isMythic && selected -> Color(0x44A21CAF)
                                            selected -> Color(0x33F5B82E)
                                            else -> Color(0xFF111927)
                                        }
                                    )
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = when {
                                            cfg.isMythic -> StrikeZoneColors.MythicPurple
                                            selected -> StrikeZoneColors.Gold
                                            else -> Color(0x22FFFFFF)
                                        },
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable { onSelectWeapon(wId) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("weapon_card_${wId.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                WeaponSilhouetteIcon(
                                    weaponId = wId,
                                    modifier = Modifier.size(width = 56.dp, height = 30.dp),
                                    tint = if (cfg.isMythic) StrikeZoneColors.MythicCyan else Color(0xFFE2E8F0)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = cfg.name,
                                            fontFamily = RajdhaniFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = if (cfg.isMythic) StrikeZoneColors.MythicCyan else StrikeZoneColors.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (cfg.isMythic) {
                                            Text(
                                                text = "MYTHIC",
                                                fontFamily = OrbitronFontFamily,
                                                fontSize = 8.sp,
                                                color = Color(0xFF090D14),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(StrikeZoneColors.MythicPurple)
                                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = cfg.categoryFa,
                                        fontFamily = RajdhaniFontFamily,
                                        fontSize = 11.sp,
                                        color = StrikeZoneColors.TextSecondary,
                                        maxLines = 1
                                    )
                                }
                                if (equippedSlot != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) StrikeZoneColors.Gold else Color(0xFF233044)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "$equippedSlot",
                                            fontFamily = OrbitronFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            color = if (selected) Color(0xFF090D14) else StrikeZoneColors.TextPrimary
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "MELEE (SLOT 3)",
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = StrikeZoneColors.Gold
                            )
                        }

                        items(GameConstants.MELEE_ORDER) { mId ->
                            val cfg = GameConstants.MELEES.getValue(mId)
                            val selected = lobbyState.selectedMelee == mId
                            val showcased = showingMelee && selected
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (showcased) Color(0x33F5B82E) else Color(0xFF111927))
                                    .border(
                                        width = if (showcased) 1.5.dp else 1.dp,
                                        color = if (selected) StrikeZoneColors.Gold else Color(0x22FFFFFF),
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable { onSelectMelee(mId) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("melee_card_${mId.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MeleeSilhouetteIcon(
                                    meleeId = mId,
                                    modifier = Modifier.size(width = 48.dp, height = 28.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = cfg.name,
                                        fontFamily = RajdhaniFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = StrikeZoneColors.TextPrimary
                                    )
                                    Text(
                                        text = "${cfg.categoryFa} • ${cfg.reach}m",
                                        fontFamily = RajdhaniFontFamily,
                                        fontSize = 11.sp,
                                        color = StrikeZoneColors.TextSecondary
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Equipped",
                                        tint = StrikeZoneColors.Gold,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "CAMO FINISHES",
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = StrikeZoneColors.TextSecondary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GameConstants.SKIN_ORDER.forEach { sId ->
                                    val sCfg = GameConstants.SKINS.getValue(sId)
                                    val active = lobbyState.selectedSkin == sId
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(sCfg.swatchColor))
                                            .border(
                                                width = if (active) 2.5.dp else 1.dp,
                                                color = if (active) StrikeZoneColors.Gold else Color(0x55FFFFFF),
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .clickable { onSelectSkin(sId) }
                                            .testTag("skin_swatch_${sId.id}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(Color(sCfg.accentColor))
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Center Transparent 3D Stage Drag Area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures { change, dragAmount ->
                                change.consume()
                                onRotateStage(dragAmount)
                            }
                        }
                        .testTag("loadout_stage_drag"),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xB80A0F18),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x29FFFFFF)),
                        modifier = Modifier.padding(bottom = 6.dp)
                    ) {
                        Text(
                            text = "↔ DRAG TO INSPECT 3D MODEL • ${skinCfg.nameEn.uppercase()}",
                            fontFamily = RajdhaniFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            color = Color(0xFFCBD5E1),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }

                // Right Weapon Specs Panel
                Column(
                    modifier = Modifier
                        .widthIn(min = 200.dp, max = 250.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xD90B1019))
                        .border(1.dp, StrikeZoneColors.PanelBorder, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!showingMelee) {
                        Text(
                            text = weaponCfg.name,
                            fontFamily = OrbitronFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            color = if (weaponCfg.isMythic) StrikeZoneColors.MythicCyan else StrikeZoneColors.Gold
                        )
                        Text(
                            text = weaponCfg.categoryFa,
                            fontFamily = RajdhaniFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = StrikeZoneColors.Cyan
                        )
                        Text(
                            text = weaponCfg.descriptionFa,
                            fontFamily = RajdhaniFontFamily,
                            fontSize = 12.sp,
                            color = StrikeZoneColors.TextSecondary,
                            lineHeight = 16.sp
                        )

                        if (weaponCfg.isMythic) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0x33D946EF))
                                    .border(1.dp, StrikeZoneColors.MythicPurple, RoundedCornerShape(8.dp))
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = "Mythic Perk",
                                    tint = StrikeZoneColors.MythicCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "MYTHIC FX: Crystalline plasma core & radiant shatter eliminations!",
                                    fontFamily = RajdhaniFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp,
                                    color = StrikeZoneColors.TextPrimary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.weight(1f))
                        StatBarRow("DAMAGE (DMG)", weaponCfg.stats.damage, StrikeZoneColors.TeamRed)
                        StatBarRow("FIRE RATE", weaponCfg.stats.fireRate, StrikeZoneColors.Gold)
                        StatBarRow("ACCURACY", weaponCfg.stats.accuracy, StrikeZoneColors.Cyan)
                        StatBarRow("MOBILITY", weaponCfg.stats.mobility, StrikeZoneColors.HealGreen)
                    } else {
                        Text(
                            text = meleeCfg.name,
                            fontFamily = OrbitronFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            color = StrikeZoneColors.Gold
                        )
                        Text(
                            text = meleeCfg.categoryFa,
                            fontFamily = RajdhaniFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = StrikeZoneColors.Cyan
                        )
                        Text(
                            text = meleeCfg.descriptionFa,
                            fontFamily = RajdhaniFontFamily,
                            fontSize = 12.sp,
                            color = StrikeZoneColors.TextSecondary,
                            lineHeight = 16.sp
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        StatBarRow("DAMAGE (DMG)", meleeCfg.stats.damage, StrikeZoneColors.TeamRed)
                        StatBarRow("SWING SPEED", meleeCfg.stats.speed, StrikeZoneColors.Gold)
                        StatBarRow("STRIKE REACH", meleeCfg.stats.reach, StrikeZoneColors.Cyan)
                        StatBarRow("MOBILITY", meleeCfg.stats.mobility, StrikeZoneColors.HealGreen)
                    }
                }
            }
        }
    }
}

@Composable
private fun SlotTabButton(
    modifier: Modifier = Modifier,
    slotNumber: Int,
    weaponName: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) Color(0x33F5B82E) else Color(0xFF141D2B))
            .border(
                width = if (active) 1.5.dp else 1.dp,
                color = if (active) StrikeZoneColors.Gold else Color(0x22FFFFFF),
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(
            text = "SLOT $slotNumber",
            fontFamily = OrbitronFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            color = if (active) StrikeZoneColors.Gold else StrikeZoneColors.TextSecondary
        )
        Text(
            text = weaponName,
            fontFamily = RajdhaniFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = StrikeZoneColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StatBarRow(label: String, value: Int, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                fontFamily = RajdhaniFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = StrikeZoneColors.TextSecondary
            )
            Text(
                text = "$value",
                fontFamily = OrbitronFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = StrikeZoneColors.TextPrimary
            )
        }
        LinearProgressIndicator(
            progress = { (value / 100f).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = color,
            trackColor = Color(0x22FFFFFF)
        )
    }
}
