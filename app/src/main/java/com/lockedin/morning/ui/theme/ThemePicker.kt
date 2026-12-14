package com.lockedin.morning.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lockedin.morning.App

/** Mode switch, colour swatches and a small live preview. Changes apply at once. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemePicker() {
    val s = App.settings
    val mode = watch { s.themeMode }
    val accent = watch { s.accent }

    Preview()
    Spacer(Modifier.height(18.dp))

    Text("Mode", style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(8.dp))
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(extra.cardHigh).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Themes.MODES.forEach { (id, label) ->
            val on = mode == id
            val bg by animateColorAsState(if (on) MaterialTheme.colorScheme.primary else Color.Transparent, label = "mode")
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(bg)
                    .clickable { s.themeMode = id }.padding(vertical = 10.dp),
            )
        }
    }

    Spacer(Modifier.height(18.dp))
    Text("Colour", style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(10.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Themes.ACCENTS.forEach { a -> Swatch(a.name, Brush.linearGradient(listOf(a.heroA, a.heroB)), accent == a.id) { s.accent = a.id } }
        Themes.PRO_ACCENTS.forEach { a ->
            Swatch(a.name, Brush.linearGradient(listOf(a.heroA, a.heroB)), accent == a.id, pro = !com.lockedin.morning.core.Pro.active) {
                if (com.lockedin.morning.core.Pro.active) s.accent = a.id else com.lockedin.morning.ui.main.openPro()
            }
        }
        if (Build.VERSION.SDK_INT >= 31) {
            val dyn = Brush.sweepGradient(listOf(Color(0xFFFF6B9A), Color(0xFFFFC53D), Color(0xFF3DD68C), Color(0xFF5B9BFF), Color(0xFF8B6CFF), Color(0xFFFF6B9A)))
            Swatch("Wallpaper", dyn, accent == Themes.DYNAMIC) { s.accent = Themes.DYNAMIC }
        }
    }
}

@Composable
private fun Swatch(name: String, brush: Brush, selected: Boolean, pro: Boolean = false, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(58.dp).clickable(onClick = onClick)) {
        Box(
            Modifier.size(50.dp)
                .border(if (selected) 3.dp else 0.dp, if (selected) MaterialTheme.colorScheme.onBackground else Color.Transparent, CircleShape)
                .padding(if (selected) 5.dp else 0.dp)
                .clip(CircleShape).background(brush),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Icons.Rounded.Check, null, tint = Color.White)
            else if (pro) Text("PRO", style = MaterialTheme.typography.labelSmall, color = Color.White)
        }
        Text(name, style = MaterialTheme.typography.labelSmall, color = extra.muted, modifier = Modifier.padding(top = 4.dp), maxLines = 1)
    }
}

/** A tiny "Today" card in the chosen theme. */
@Composable
private fun Preview() {
    val hero = LocalHero.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.background)
            .border(1.dp, extra.stroke, RoundedCornerShape(22.dp)).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.LocalFireDepartment, null, tint = extra.streak, modifier = Modifier.size(22.dp))
            Text(" 12", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.weight(1f))
            Text("Level 4", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primary).padding(horizontal = 10.dp, vertical = 4.dp))
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(hero)).padding(14.dp)) {
            Text("TODAY'S LESSON", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.75f))
            Text("Watch, recall, remember.", style = MaterialTheme.typography.titleMedium, color = Color.White)
            Spacer(Modifier.height(8.dp))
            Text("Start lesson", style = MaterialTheme.typography.labelLarge, color = hero[1], textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White).padding(vertical = 8.dp))
        }
    }
}
