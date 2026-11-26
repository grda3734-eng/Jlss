package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.VictoryUiState
import com.example.model.BotDifficulty
import com.example.model.GameConstants
import com.example.model.GameMode
import com.example.model.GameSettings
import com.example.model.GraphicsQuality
import com.example.model.HudSnapshot
import com.example.model.MapId
import com.example.model.ScoreboardEntry
import com.example.model.Team
import com.example.ui.theme.OrbitronFontFamily
import com.example.ui.theme.RajdhaniFontFamily
import com.example.ui.theme.StrikeZoneColors
import com.example.ui.theme.VazirmatnFontFamily
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
private fun ModalScrim(
    onDismiss: () -> Unit,
    maxWidthDp: Int = 580,
    content: @Composable ColumnScope.() -> Unit
) {
    BackHandler { onDismiss() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xBB05080E))
            .clickable(onClick = onDismiss)
            .padding(18.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = maxWidthDp.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xF70D1420))
                .border(1.5.dp, Color(0x55F5B82E), RoundedCornerShape(12.dp))
                .clickable(enabled = false, onClick = {})
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun ModalHeader(titleEn: String, subtitle: String, onClose: () -> Unit, closeTag: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(titleEn, fontFamily = OrbitronFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = StrikeZoneColors.Gold)
            Text(subtitle, fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = StrikeZoneColors.TextSecondary)
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier.size(48.dp).testTag(closeTag)
        ) {
            Icon(Icons.Filled.Close, contentDescription = "Close", tint = StrikeZoneColors.TextPrimary)
        }
    }
}

@Composable
fun MapSelectModal(
    selectedMap: MapId,
    onSelectMap: (MapId) -> Unit,
    onClose: () -> Unit
) {
    ModalScrim(onDismiss = onClose, maxWidthDp = 620) {
        ModalHeader("SELECT BATTLEFIELD", "CHOOSE DEPLOYMENT ZONE", onClose, "map_modal_close")
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GameConstants.MAP_ORDER.forEach { mId ->
                val cfg = GameConstants.MAPS.getValue(mId)
                val active = mId == selectedMap
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 58.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) Color(0x3338BDF8) else Color(0xFF131C2B))
                        .border(if (active) 1.5.dp else 1.dp, if (active) StrikeZoneColors.Cyan else StrikeZoneColors.PanelBorder, RoundedCornerShape(8.dp))
                        .clickable {
                            onSelectMap(mId)
                            onClose()
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("map_option_${mId.id}"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(cfg.nameEn, fontFamily = OrbitronFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = if (active) StrikeZoneColors.Cyan else StrikeZoneColors.TextPrimary)
                        Text(cfg.subtitleFa, fontFamily = RajdhaniFontFamily, fontSize = 12.sp, color = StrikeZoneColors.TextSecondary)
                    }
                    Text(cfg.nameFa, fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = StrikeZoneColors.Gold)
                }
            }
        }
    }
}

@Composable
fun ModeSelectModal(
    selectedMode: GameMode,
    selectedDifficulty: BotDifficulty,
    onSelectMode: (GameMode) -> Unit,
    onSelectDifficulty: (BotDifficulty) -> Unit,
    onClose: () -> Unit
) {
    ModalScrim(onDismiss = onClose, maxWidthDp = 640) {
        ModalHeader("MODE & AI DIFFICULTY", "CONFIGURE MATCH RULES & BOT SKILL", onClose, "mode_modal_close")
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("GAME MODE", fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = StrikeZoneColors.Cyan)
            GameConstants.GAME_MODE_ORDER.forEach { modeId ->
                val cfg = GameConstants.GAME_MODES.getValue(modeId)
                val active = modeId == selectedMode
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) Color(0x33F5B82E) else Color(0xFF131C2B))
                        .border(if (active) 1.5.dp else 1.dp, if (active) StrikeZoneColors.Gold else StrikeZoneColors.PanelBorder, RoundedCornerShape(8.dp))
                        .clickable { onSelectMode(modeId) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("mode_option_${modeId.id}")
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(cfg.nameEn, fontFamily = OrbitronFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = if (active) StrikeZoneColors.Gold else StrikeZoneColors.TextPrimary)
                        Text(cfg.nameFa, fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = StrikeZoneColors.Cyan)
                    }
                    Text(cfg.descFa, fontFamily = RajdhaniFontFamily, fontSize = 12.sp, color = StrikeZoneColors.TextSecondary)
                }
            }

            Text("BOT AI DIFFICULTY", fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = StrikeZoneColors.Gold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GameConstants.BOT_DIFFICULTY_ORDER.forEach { diffId ->
                    val cfg = GameConstants.BOT_DIFFICULTY_CONFIGS.getValue(diffId)
                    val active = diffId == selectedDifficulty
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) Color(0x3338BDF8) else Color(0xFF131C2B))
                            .border(if (active) 1.5.dp else 1.dp, if (active) StrikeZoneColors.Cyan else StrikeZoneColors.PanelBorder, RoundedCornerShape(8.dp))
                            .clickable { onSelectDifficulty(diffId) }
                            .padding(8.dp)
                            .testTag("diff_option_${diffId.id}"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(cfg.nameFa, fontFamily = OrbitronFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = if (active) StrikeZoneColors.Cyan else StrikeZoneColors.TextPrimary)
                        Text(cfg.nameEn, fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, color = StrikeZoneColors.TextSecondary)
                    }
                }
            }

            Button(
                onClick = onClose,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("mode_confirm_button"),
                colors = ButtonDefaults.buttonColors(containerColor = StrikeZoneColors.Gold, contentColor = Color(0xFF090D14))
            ) {
                Text(stringResource(R.string.action_done).uppercase(), fontFamily = OrbitronFontFamily, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun SettingsModal(
    settings: GameSettings,
    showHudEditorOption: Boolean,
    onUpdateSettings: (GraphicsQuality?, Int?, Float?, BotDifficulty?, Boolean?) -> Unit,
    onOpenHudEditor: () -> Unit,
    onClose: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) } // 0 = Settings, 1 = About

    ModalScrim(onDismiss = onClose, maxWidthDp = 620) {
        ModalHeader(
            titleEn = if (selectedTab == 0) "SETTINGS" else "ABOUT GAME",
            subtitle = if (selectedTab == 0) "GRAPHICS, CAMERA & COMBAT CONTROLS" else "GAME OVERVIEW & DEVELOPER CREDITS",
            onClose = onClose,
            closeTag = "settings_modal_close"
        )

        // Two-tab header: Settings | About
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF0A101A))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (selectedTab == 0) Color(0x33F5B82E) else Color.Transparent)
                    .border(
                        width = if (selectedTab == 0) 1.dp else 0.dp,
                        color = if (selectedTab == 0) StrikeZoneColors.Gold else Color.Transparent,
                        shape = RoundedCornerShape(6.dp)
                    )
                    .clickable { selectedTab = 0 }
                    .testTag("settings_tab_general"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.Tune,
                    contentDescription = "Settings",
                    tint = if (selectedTab == 0) StrikeZoneColors.Gold else StrikeZoneColors.TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text(
                    text = "SETTINGS",
                    fontFamily = OrbitronFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = if (selectedTab == 0) StrikeZoneColors.Gold else StrikeZoneColors.TextSecondary
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (selectedTab == 1) Color(0x3338BDF8) else Color.Transparent)
                    .border(
                        width = if (selectedTab == 1) 1.dp else 0.dp,
                        color = if (selectedTab == 1) StrikeZoneColors.Cyan else Color.Transparent,
                        shape = RoundedCornerShape(6.dp)
                    )
                    .clickable { selectedTab = 1 }
                    .testTag("settings_tab_about"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.Info,
                    contentDescription = "About",
                    tint = if (selectedTab == 1) StrikeZoneColors.Cyan else StrikeZoneColors.TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text(
                    text = "ABOUT",
                    fontFamily = OrbitronFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = if (selectedTab == 1) StrikeZoneColors.Cyan else StrikeZoneColors.TextSecondary
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (selectedTab == 0) {
                Text("GRAPHICS QUALITY", fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = StrikeZoneColors.Gold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GameConstants.GRAPHICS_PRESETS.forEach { (preset, label, _) ->
                        val active = settings.graphicsQuality == preset
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) Color(0x33F5B82E) else Color(0xFF131C2B))
                                .border(1.dp, if (active) StrikeZoneColors.Gold else StrikeZoneColors.PanelBorder, RoundedCornerShape(8.dp))
                                .clickable { onUpdateSettings(preset, null, null, null, null) }
                                .testTag("gfx_${preset.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, fontFamily = OrbitronFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = if (active) StrikeZoneColors.Gold else StrikeZoneColors.TextPrimary)
                        }
                    }
                }

                Text("TARGET FRAME RATE (FPS)", fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = StrikeZoneColors.Cyan)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GameConstants.FPS_OPTIONS.forEach { fps ->
                        val active = settings.targetFps == fps
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) Color(0x3338BDF8) else Color(0xFF131C2B))
                                .border(1.dp, if (active) StrikeZoneColors.Cyan else StrikeZoneColors.PanelBorder, RoundedCornerShape(8.dp))
                                .clickable { onUpdateSettings(null, fps, null, null, null) }
                                .testTag("fps_$fps"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("$fps FPS", fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = if (active) StrikeZoneColors.Cyan else StrikeZoneColors.TextPrimary)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("CAMERA SENSITIVITY", fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = StrikeZoneColors.TextPrimary)
                    Text("${(settings.sensitivity * 10f).roundToInt() / 10f}", fontFamily = OrbitronFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = StrikeZoneColors.Gold)
                }
                Slider(
                    value = settings.sensitivity,
                    onValueChange = { onUpdateSettings(null, null, it, null, null) },
                    valueRange = 1f..10f,
                    colors = SliderDefaults.colors(thumbColor = StrikeZoneColors.Gold, activeTrackColor = StrikeZoneColors.Gold),
                    modifier = Modifier.testTag("settings_sensitivity_slider")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF131C2B))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("AUTO-ADS ON FIRE", fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = StrikeZoneColors.TextPrimary)
                        Text("Auto-aim on fire (Snipers scope while held & fire on release)", fontFamily = RajdhaniFontFamily, fontSize = 11.sp, color = StrikeZoneColors.TextSecondary)
                    }
                    Switch(
                        checked = settings.autoAdsOnFire,
                        onCheckedChange = { onUpdateSettings(null, null, null, null, it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = StrikeZoneColors.Gold, checkedTrackColor = Color(0x55F5B82E)),
                        modifier = Modifier.testTag("settings_autoads_switch")
                    )
                }

                if (showHudEditorOption) {
                    OutlinedButton(
                        onClick = onOpenHudEditor,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_open_hud_editor")
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = "Customize HUD", tint = StrikeZoneColors.Cyan)
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("CUSTOMIZE HUD LAYOUT & BUTTON SIZE", fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, color = StrikeZoneColors.Cyan)
                    }
                }
            } else {
                // ABOUT TAB — Pure game & creator information without revealing tech/tools/engines
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF132033), Color(0xFF0E1624))
                            )
                        )
                        .border(1.5.dp, StrikeZoneColors.Gold, RoundedCornerShape(10.dp))
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "STRIKEZONE: TACTICAL OPS 3D",
                        fontFamily = OrbitronFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = StrikeZoneColors.Gold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Created by Reza Zendedel",
                        fontFamily = RajdhaniFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = StrikeZoneColors.Cyan,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Tactical First-Person Shooter",
                        fontFamily = RajdhaniFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = StrikeZoneColors.TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }

                AboutInfoRow("VERSION", "v1.0.0 Tactical Edition", StrikeZoneColors.Gold)
                AboutInfoRow("GAME MODES", "5v5 Team Deathmatch, Free-For-All & Melee-Only Knife Fight", StrikeZoneColors.Cyan)
                AboutInfoRow("BATTLEFIELDS", "Nuketown, Cargo Docks, Killhouse CQB & Desert Bazaar with Air-Drop Supply Crates", StrikeZoneColors.HealGreen)
                AboutInfoRow("ARSENAL & MELEE", "M4A1, AK-47, AK-47 Radiance (Mythic), MP5, P90 PDW, M870 Shotgun, AWP, Desert Eagle + Combat Knife, Heavy Wrench & Katana", StrikeZoneColors.GoldOrange)
                AboutInfoRow("CONTROLS", "Full Multi-Touch Pro FPS Controls with Free Look while Moving, Jumping, Sliding & Firing", StrikeZoneColors.TextPrimary)
            }

            Button(
                onClick = onClose,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_done_button"),
                colors = ButtonDefaults.buttonColors(containerColor = StrikeZoneColors.Gold, contentColor = Color(0xFF090D14))
            ) {
                Text(stringResource(R.string.action_done).uppercase(), fontFamily = OrbitronFontFamily, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun AboutInfoRow(title: String, value: String, accent: Color) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF121B29))
            .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = title,
            fontFamily = OrbitronFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = accent
        )
        Text(
            text = value,
            fontFamily = RajdhaniFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            color = StrikeZoneColors.TextPrimary
        )
    }
}

@Composable
fun PauseModal(
    settings: GameSettings,
    onResume: () -> Unit,
    onOpenSettings: () -> Unit,
    onUpdateSensitivity: (Float) -> Unit,
    onReturnLobby: () -> Unit
) {
    ModalScrim(onDismiss = onResume, maxWidthDp = 440) {
        ModalHeader("MATCH PAUSED", "TACTICAL OPERATIONS SUSPENDED", onResume, "pause_close")
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("CAMERA SENSITIVITY", fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = StrikeZoneColors.TextSecondary)
            Text("${(settings.sensitivity * 10f).roundToInt() / 10f}", fontFamily = OrbitronFontFamily, fontWeight = FontWeight.Bold, color = StrikeZoneColors.Gold)
        }
        Slider(
            value = settings.sensitivity,
            onValueChange = onUpdateSensitivity,
            valueRange = 1f..10f,
            colors = SliderDefaults.colors(thumbColor = StrikeZoneColors.Gold, activeTrackColor = StrikeZoneColors.Gold),
            modifier = Modifier.testTag("pause_sensitivity_slider")
        )
        Button(
            onClick = onResume,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("pause_resume_button"),
            colors = ButtonDefaults.buttonColors(containerColor = StrikeZoneColors.Gold, contentColor = Color(0xFF090D14))
        ) {
            Text("RESUME MATCH", fontFamily = OrbitronFontFamily, fontWeight = FontWeight.Black)
        }
        OutlinedButton(
            onClick = onOpenSettings,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("pause_settings_button")
        ) {
            Text("SETTINGS & HUD LAYOUT", fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, color = StrikeZoneColors.Cyan)
        }
        OutlinedButton(
            onClick = onReturnLobby,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("pause_lobby_button")
        ) {
            Text(stringResource(R.string.action_back_lobby).uppercase(), fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, color = StrikeZoneColors.TeamRed)
        }
    }
}

@Composable
fun ScoreboardModal(
    snapshot: HudSnapshot,
    onClose: () -> Unit
) {
    ModalScrim(onDismiss = onClose, maxWidthDp = 560) {
        ModalHeader("SCOREBOARD", "LIVE MATCH STANDINGS", onClose, "scoreboard_close")
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("OPERATOR CALLSIGN", fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = StrikeZoneColors.TextSecondary, modifier = Modifier.weight(1.8f))
            Text("K", fontFamily = OrbitronFontFamily, fontSize = 11.sp, color = StrikeZoneColors.Gold, modifier = Modifier.weight(0.5f))
            Text("D", fontFamily = OrbitronFontFamily, fontSize = 11.sp, color = StrikeZoneColors.TeamRed, modifier = Modifier.weight(0.5f))
            Text("K/D", fontFamily = OrbitronFontFamily, fontSize = 11.sp, color = StrikeZoneColors.Cyan, modifier = Modifier.weight(0.6f))
        }
        LazyColumn(
            modifier = Modifier.heightIn(max = 260.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(snapshot.scoreboard, key = { it.id }) { row ->
                ScoreboardRowItem(row)
            }
        }
    }
}

@Composable
private fun ScoreboardRowItem(entry: ScoreboardEntry) {
    val teamColor = when (entry.team) {
        Team.BLUE -> StrikeZoneColors.TeamBlue
        Team.RED -> StrikeZoneColors.TeamRed
        Team.FFA -> StrikeZoneColors.MythicPurple
    }
    val kd = entry.kills.toFloat() / max(1, entry.deaths)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(if (entry.isPlayer) Color(0x33F5B82E) else Color(0xFF131C2B))
            .border(1.dp, if (entry.isPlayer) StrikeZoneColors.Gold else Color(0x18FFFFFF), RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(modifier = Modifier.weight(1.8f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(modifier = Modifier.size(8.dp).background(teamColor, RoundedCornerShape(2.dp)))
            Text(
                text = entry.name,
                fontFamily = RajdhaniFontFamily,
                fontWeight = if (entry.isPlayer) FontWeight.Bold else FontWeight.SemiBold,
                fontSize = 13.sp,
                color = if (entry.isPlayer) StrikeZoneColors.Gold else StrikeZoneColors.TextPrimary
            )
        }
        Text("${entry.kills}", fontFamily = OrbitronFontFamily, fontSize = 12.sp, color = StrikeZoneColors.TextPrimary, modifier = Modifier.weight(0.5f))
        Text("${entry.deaths}", fontFamily = OrbitronFontFamily, fontSize = 12.sp, color = StrikeZoneColors.TextSecondary, modifier = Modifier.weight(0.5f))
        Text("%.2f".format(kd), fontFamily = OrbitronFontFamily, fontSize = 11.sp, color = StrikeZoneColors.Cyan, modifier = Modifier.weight(0.6f))
    }
}

@Composable
fun GameOverModal(
    victoryState: VictoryUiState,
    onPlayAgain: () -> Unit,
    onReturnLobby: () -> Unit
) {
    BackHandler { onReturnLobby() }
    val snap = victoryState.snapshot
    val win = victoryState.victory

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD905080F))
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xF50E1522))
                .border(2.dp, if (win) StrikeZoneColors.Gold else StrikeZoneColors.TeamRed, RoundedCornerShape(14.dp))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (win) "VICTORY" else "DEFEAT",
                fontFamily = OrbitronFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 28.sp,
                color = if (win) StrikeZoneColors.Gold else StrikeZoneColors.TeamRed
            )
            Text(
                text = if (win) "MISSION ACCOMPLISHED • TARGETS NEUTRALIZED" else "MATCH ENDED • REGROUP & REDEPLOY",
                fontFamily = RajdhaniFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = StrikeZoneColors.TextPrimary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${snap.blueScore}", fontFamily = OrbitronFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, color = StrikeZoneColors.TeamBlue)
                    Text("YOUR TEAM / BLUE", fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = StrikeZoneColors.TextSecondary)
                }
                Text("VS", fontFamily = OrbitronFontFamily, fontSize = 18.sp, color = StrikeZoneColors.Gold, modifier = Modifier.align(Alignment.CenterVertically))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${snap.redScore}", fontFamily = OrbitronFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, color = StrikeZoneColors.TeamRed)
                    Text("OPFOR / RED", fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = StrikeZoneColors.TextSecondary)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF151F30))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Text("KILLS: ${snap.playerKills}", fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = StrikeZoneColors.Gold)
                Text("DEATHS: ${snap.playerDeaths}", fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = StrikeZoneColors.TextPrimary)
                val kd = snap.playerKills.toFloat() / max(1, snap.playerDeaths)
                Text("K/D: %.2f".format(kd), fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = StrikeZoneColors.Cyan)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onReturnLobby,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("gameover_lobby_button")
                ) {
                    Text(stringResource(R.string.action_back_lobby).uppercase(), fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, color = StrikeZoneColors.TextPrimary)
                }
                Button(
                    onClick = onPlayAgain,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("gameover_replay_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = StrikeZoneColors.Gold, contentColor = Color(0xFF090D14))
                ) {
                    Text("PLAY AGAIN", fontFamily = OrbitronFontFamily, fontWeight = FontWeight.Black)
                }
            }
        }
    }
}
