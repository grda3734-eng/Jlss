package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.LobbyUiState
import com.example.model.GameConstants
import com.example.model.GameSettings
import com.example.ui.theme.OrbitronFontFamily
import com.example.ui.theme.RajdhaniFontFamily
import com.example.ui.theme.StrikeZoneColors
import com.example.ui.theme.VazirmatnFontFamily

@Composable
fun LobbyScreen(
    lobbyState: LobbyUiState,
    settings: GameSettings,
    muted: Boolean,
    onRotateStage: (Float) -> Unit,
    onOpenLoadout: () -> Unit,
    onOpenMapModal: () -> Unit,
    onOpenModeModal: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleMute: () -> Unit,
    onDeploy: () -> Unit
) {
    val slot1Cfg = GameConstants.WEAPONS.getValue(lobbyState.loadoutWeapons.first)
    val slot2Cfg = GameConstants.WEAPONS.getValue(lobbyState.loadoutWeapons.second)
    val meleeCfg = GameConstants.MELEES.getValue(lobbyState.selectedMelee)
    val mapCfg = GameConstants.MAPS.getValue(lobbyState.selectedMap)
    val modeCfg = GameConstants.GAME_MODES.getValue(lobbyState.selectedMode)
    val diffCfg = GameConstants.BOT_DIFFICULTY_CONFIGS.getValue(settings.botDifficulty)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0x14080C14),
                        Color(0x66080C14),
                        Color(0xD6080C14)
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(topEnd = 10.dp, bottomEnd = 4.dp))
                        .background(StrikeZoneColors.PanelDark)
                        .border(1.dp, Color(0x59F5B82E), RoundedCornerShape(topEnd = 10.dp, bottomEnd = 4.dp))
                        .padding(start = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(44.dp)
                            .background(StrikeZoneColors.Gold)
                    )
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = StrikeZoneColors.TextPrimary)) { append("STRIKEZONE ") }
                                withStyle(SpanStyle(color = StrikeZoneColors.Gold)) { append("OPS") }
                            },
                            fontFamily = OrbitronFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            letterSpacing = 1.2.sp
                        )
                        Text(
                            text = stringResource(R.string.brand_subtitle),
                            fontFamily = RajdhaniFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            color = StrikeZoneColors.TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HeaderIconPill(
                        label = stringResource(R.string.action_settings),
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = stringResource(R.string.action_settings),
                                tint = StrikeZoneColors.Gold,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = onOpenSettings,
                        testTag = "lobby_settings_button"
                    )

                    HeaderIconPill(
                        label = if (muted) "Muted" else stringResource(R.string.action_sound),
                        icon = {
                            Icon(
                                imageVector = if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = stringResource(R.string.action_sound),
                                tint = if (muted) StrikeZoneColors.TeamRed else StrikeZoneColors.Cyan,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = onToggleMute,
                        testTag = "lobby_mute_button"
                    )
                }
            }

            // Center 360-degree rotatable 3D Operator Stage
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures { change, dragAmount ->
                            change.consume()
                            onRotateStage(dragAmount)
                        }
                    }
                    .testTag("lobby_stage_drag"),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xB80A0F18),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x29FFFFFF)),
                    modifier = Modifier.padding(bottom = 10.dp)
                ) {
                    Text(
                        text = "↔ DRAG LEFT OR RIGHT TO ROTATE OPERATOR 360°",
                        fontFamily = RajdhaniFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        color = Color(0xFFCBD5E1),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                    )
                }
            }

            // Bottom Dock: 3 Tactical Nav Cards + Deploy CTA
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LobbyNavCard(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lobby_loadout_card"),
                        topBorderColor = StrikeZoneColors.Gold,
                        tagEn = "LOADOUT",
                        titleFa = "ARMORY & GEAR",
                        primaryValue = "${slot1Cfg.name} + ${slot2Cfg.name}",
                        secondaryValue = meleeCfg.nameFa,
                        onClick = onOpenLoadout
                    )
                    LobbyNavCard(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lobby_map_card"),
                        topBorderColor = StrikeZoneColors.Cyan,
                        tagEn = "MAP",
                        titleFa = "BATTLEFIELD",
                        primaryValue = mapCfg.nameEn,
                        secondaryValue = mapCfg.nameFa,
                        onClick = onOpenMapModal
                    )
                    LobbyNavCard(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lobby_mode_card"),
                        topBorderColor = Color(0xFFA855F7),
                        tagEn = "MODE & AI",
                        titleFa = "MATCH RULES",
                        primaryValue = modeCfg.nameFa,
                        secondaryValue = "BOT AI: ${diffCfg.nameFa}",
                        onClick = onOpenModeModal
                    )
                }

                // Primary Gold DEPLOY Button
                Box(
                    modifier = Modifier
                        .widthIn(min = 178.dp, max = 225.dp)
                        .heightIn(min = 76.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(StrikeZoneColors.Gold, StrikeZoneColors.GoldOrange)
                            )
                        )
                        .border(1.5.dp, Color(0xFFFFE28A), RoundedCornerShape(8.dp))
                        .clickable(onClick = onDeploy)
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .testTag("lobby_deploy_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = stringResource(R.string.action_deploy).uppercase(),
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp,
                                color = Color(0xFF090D14),
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = "ENTER COMBAT",
                                fontFamily = RajdhaniFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = Color(0xFF1E1304)
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = stringResource(R.string.action_deploy),
                            tint = Color(0xFF090D14),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HeaderIconPill(
    label: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    testTag: String,
    accentBorder: Color = Color(0x29FFFFFF)
) {
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xE60F1622))
            .border(1.dp, accentBorder, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        icon()
        Text(
            text = label,
            fontFamily = RajdhaniFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = StrikeZoneColors.TextPrimary
        )
    }
}

@Composable
private fun LobbyNavCard(
    modifier: Modifier = Modifier,
    topBorderColor: Color,
    tagEn: String,
    titleFa: String,
    primaryValue: String,
    secondaryValue: String,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .heightIn(min = 76.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xE60B1019))
            .border(1.dp, StrikeZoneColors.PanelBorder, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(topBorderColor)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tagEn,
                    fontFamily = OrbitronFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = topBorderColor
                )
                Text(
                    text = titleFa,
                    fontFamily = RajdhaniFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    color = StrikeZoneColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = primaryValue,
                fontFamily = RajdhaniFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = StrikeZoneColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = secondaryValue,
                fontFamily = RajdhaniFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                color = StrikeZoneColors.Gold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
