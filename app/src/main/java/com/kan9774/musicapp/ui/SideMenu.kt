package com.kan9774.musicapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SideMenu(
    section: MainSection,
    onSelect: (MainSection) -> Unit,
    focusRequest: FocusRequest?
) {
    val accent = LocalAccent.current
    val requesters = remember {
        MainSection.entries.associateWith { FocusRequester() }
    }
    LaunchedEffect(focusRequest) {
        val target = focusRequest?.target
        if (target is FocusTarget.Menu) {
            requestFocusWhenReady(requesters[target.section])
        }
    }

    Column(
        modifier = Modifier
            .width(MENU_WIDTH_DP.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(AppSurface)
            .border(1.dp, AppLine, RoundedCornerShape(16.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        MainSection.entries.forEach { item ->
            val selected = item == section
            var focused by remember(item) { mutableStateOf(false) }
            val shape = RoundedCornerShape(10.dp)
            val background = when {
                focused -> AppSurfaceFocused
                selected -> lerp(AppSurface, accent, 0.12f)
                else -> Color.Transparent
            }
            val contentColor = if (selected && !focused) accent else AppText
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .onFocusChanged { focused = it.isFocused }
                    .focusRequester(requesters.getValue(item))
                    .clip(shape)
                    .background(background)
                    .border(
                        width = if (focused) 2.dp else if (selected) 1.dp else 0.dp,
                        color = when {
                            focused -> accent
                            selected -> accent.copy(alpha = 0.45f)
                            else -> Color.Transparent
                        },
                        shape = shape
                    )
                    .clickable { onSelect(item) }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TvIconView(
                    icon = item.icon,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = item.label,
                    color = contentColor,
                    fontSize = 14.sp,
                    fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}
