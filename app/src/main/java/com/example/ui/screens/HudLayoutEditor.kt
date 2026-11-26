package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.GameConstants
import com.example.model.HudControlId
import com.example.model.HudControlPlacement
import com.example.model.HudLayoutConfig
import com.example.ui.theme.OrbitronFontFamily
import com.example.ui.theme.RajdhaniFontFamily
import com.example.ui.theme.StrikeZoneColors
import kotlin.math.roundToInt

@Composable
fun HudLayoutEditor(
    initialLayout: HudLayoutConfig,
    onSave: (HudLayoutConfig) -> Unit,
    onReset: () -> HudLayoutConfig,
    onCancel: () -> Unit
) {
    BackHandler { onCancel() }

    val draft = remember {
        mutableStateMapOf<HudControlId, HudControlPlacement>().apply {
            for (id in HudControlId.entries) {
                put(id, (initialLayout[id] ?: GameConstants.DEFAULT_HUD_LAYOUT.getValue(id)).copy())
            }
        }
    }
    var selectedControl by remember { mutableStateOf(HudControlId.FIRE) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xC8050912))
    ) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        // Draggable controls
        HudControlId.entries.forEach { id ->
            val p = draft.getValue(id)
            val isSel = selectedControl == id
            val (boxW, boxH) = when (id) {
                HudControlId.STICK -> 120.dp to 120.dp
                HudControlId.FIRE -> 84.dp to 84.dp
                HudControlId.INTERACT -> 190.dp to 46.dp
                HudControlId.SLOTS -> 340.dp to 72.dp
                else -> 64.dp to 64.dp
            }
            val offX = with(density) { (maxWidth * (p.xPct / 100f) - boxW * 0.5f).roundToPx() }
            val offY = with(density) { (maxHeight * (p.yPct / 100f) - boxH * 0.5f).roundToPx() }

            Box(
                modifier = Modifier
                    .offset { IntOffset(offX, offY) }
                    .size(boxW, boxH)
                    .scale(p.scale)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isSel) Color(0x4DF5B82E) else Color(0x551E293B))
                    .border(
                        width = if (isSel) 2.5.dp else 1.2.dp,
                        color = if (isSel) StrikeZoneColors.Gold else StrikeZoneColors.Cyan,
                        shape = RoundedCornerShape(12.dp)
                    )
                    .pointerInput(id) {
                        detectTapGestures {
                            selectedControl = id
                        }
                    }
                    .pointerInput(id) {
                        detectDragGestures(
                            onDragStart = { selectedControl = id }
                        ) { change, dragAmount ->
                            change.consume()
                            val cur = draft.getValue(id)
                            val dxPct = (dragAmount.x / widthPx) * 100f
                            val dyPct = (dragAmount.y / heightPx) * 100f
                            draft[id] = cur.copy(
                                xPct = (cur.xPct + dxPct).coerceIn(6f, 94f),
                                yPct = (cur.yPct + dyPct).coerceIn(10f, 93f)
                            )
                        }
                    }
                    .testTag("editor_control_${id.id}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = id.id.uppercase(),
                    fontFamily = OrbitronFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = if (isSel) StrikeZoneColors.Gold else Color.White
                )
            }
        }

        // Top Floating Toolbar for Scaling + Reset / Save
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 8.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xEE0D1420))
                .border(1.dp, StrikeZoneColors.Gold, RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val curSel = draft.getValue(selectedControl)
            Row(
                modifier = Modifier.fillMaxWidth(0.68f),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = GameConstants.HUD_CONTROL_LABELS.getValue(selectedControl),
                    fontFamily = RajdhaniFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = StrikeZoneColors.Gold
                )
                Text(
                    text = "${(curSel.scale * 100).roundToInt()}%",
                    fontFamily = OrbitronFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = StrikeZoneColors.Cyan
                )
            }
            Slider(
                value = curSel.scale,
                onValueChange = { s -> draft[selectedControl] = curSel.copy(scale = s) },
                valueRange = 0.65f..1.50f,
                colors = SliderDefaults.colors(thumbColor = StrikeZoneColors.Gold, activeTrackColor = StrikeZoneColors.Gold),
                modifier = Modifier.fillMaxWidth(0.68f).testTag("editor_scale_slider")
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val fresh = onReset()
                        for (id in HudControlId.entries) {
                            draft[id] = fresh.getValue(id).copy()
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("editor_reset_button")
                ) {
                    Text("RESET", fontFamily = OrbitronFontFamily, fontSize = 11.sp, color = StrikeZoneColors.TextSecondary)
                }
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("editor_cancel_button")
                ) {
                    Text("CANCEL", fontFamily = OrbitronFontFamily, fontSize = 11.sp, color = StrikeZoneColors.TeamRed)
                }
                Button(
                    onClick = { onSave(draft.toMap()) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("editor_save_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = StrikeZoneColors.Gold, contentColor = Color(0xFF090D14))
                ) {
                    Text("SAVE LAYOUT", fontFamily = OrbitronFontFamily, fontWeight = FontWeight.Black, fontSize = 11.sp)
                }
            }
        }
    }
}
