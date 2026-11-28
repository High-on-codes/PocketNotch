package io.github.highoncodes.pocketnotch.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.highoncodes.pocketnotch.engine.ArtColor
import io.github.highoncodes.pocketnotch.prefs.DEFAULT_REACTIONS
import io.github.highoncodes.pocketnotch.prefs.Reaction
import io.github.highoncodes.pocketnotch.prefs.ReactionMood
import io.github.highoncodes.pocketnotch.prefs.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class AppEntry(val pkg: String, val label: String, val icon: ImageBitmap?)

private fun appInfo(ctx: Context, pkg: String): AppEntry {
    val pm = ctx.packageManager
    return try {
        val info = pm.getApplicationInfo(pkg, 0)
        AppEntry(pkg, pm.getApplicationLabel(info).toString(), ArtColor.toBitmap(pm.getApplicationIcon(info), 96).asImageBitmap())
    } catch (_: PackageManager.NameNotFoundException) {
        AppEntry(pkg, pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }, null)
    }
}

private val emoji = mapOf(
    ReactionMood.CURIOUS to "🧐", ReactionMood.HAPPY to "😊", ReactionMood.WIDE to "😮", ReactionMood.SQUINT to "😑",
    ReactionMood.HEART to "😍", ReactionMood.CALM to "😌", ReactionMood.STAR to "🤩",
)

private val swatches = listOf(
    null, 0xFFFF4D79.toInt(), 0xFFFF9F0A.toInt(), 0xFFFFD60A.toInt(), 0xFF34D359.toInt(), 0xFF25D366.toInt(),
    0xFF2AABEE.toInt(), 0xFF4F8CFF.toInt(), 0xFF9B6BFF.toInt(), 0xFFFF3D8B.toInt(), 0xFFE7E9EA.toInt(),
)

/** Pick an app, then how the eyes react to its notifications (and in what colour). */
@Composable
fun ReactionsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val p by SettingsStore.current.collectAsState()
    var editing by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }
    val entries = remember(p.reactions.keys) { p.reactions.keys.map { appInfo(ctx, it) }.sortedBy { it.label.lowercase() } }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Back", color = NotchColors.accent, fontSize = 16.sp) }
        }
        Text("Per-app reactions", color = NotchColors.text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("How the eyes react when each app sends a notification.", color = NotchColors.dim, fontSize = 14.sp)
        Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { picking = true }, colors = ButtonDefaults.buttonColors(containerColor = NotchColors.accent)) { Text("+ Add app") }
            OutlinedButton(onClick = { SettingsStore.edit { it.copy(reactions = DEFAULT_REACTIONS) } }) { Text("Reset to defaults", color = NotchColors.text) }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(entries, key = { it.pkg }) { app ->
                val r = p.reactions[app.pkg] ?: return@items
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(NotchColors.card)
                        .clickable { editing = app.pkg }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(app)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(app.label, color = NotchColors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("${emoji[r.mood]} ${r.mood.label}", color = NotchColors.dim, fontSize = 13.sp)
                    }
                    Swatch(r.tint, 20)
                }
            }
            item { Box(Modifier.height(24.dp)) }
        }
    }

    editing?.let { pkg ->
        val app = remember(pkg) { appInfo(ctx, pkg) }
        val current = p.reactions[pkg] ?: Reaction(ReactionMood.CURIOUS)
        ReactionDialog(app, current,
            onSave = { r -> SettingsStore.edit { it.copy(reactions = it.reactions + (pkg to r)) }; editing = null },
            onRemove = { SettingsStore.edit { it.copy(reactions = it.reactions - pkg) }; editing = null },
            onDismiss = { editing = null })
    }
    if (picking) AppPicker(onPick = { pkg ->
        picking = false
        if (pkg !in p.reactions) SettingsStore.edit { it.copy(reactions = it.reactions + (pkg to Reaction(ReactionMood.CURIOUS))) }
        editing = pkg
    }, onDismiss = { picking = false })
}

@Composable
private fun AppIcon(app: AppEntry) {
    val icon = app.icon
    if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
    else Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(NotchColors.card2), contentAlignment = Alignment.Center) {
        Text(app.label.take(1), color = NotchColors.text, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Swatch(tint: Int?, size: Int, selected: Boolean = false, onClick: (() -> Unit)? = null) {
    val m = Modifier
        .size(size.dp)
        .clip(CircleShape)
        .background(if (tint == null) NotchColors.card2 else Color(tint))
        .border(if (selected) 2.dp else 1.dp, if (selected) Color.White else NotchColors.line, CircleShape)
    Box(if (onClick != null) m.clickable { onClick() } else m, contentAlignment = Alignment.Center) {
        if (tint == null) Text("A", color = NotchColors.dim, fontSize = (size / 2.4).sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ReactionDialog(app: AppEntry, current: Reaction, onSave: (Reaction) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    var mood by remember { mutableStateOf(current.mood) }
    var tint by remember { mutableStateOf(current.tint) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NotchColors.card,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app)
                Text(app.label, color = NotchColors.text, modifier = Modifier.padding(start = 12.dp))
            }
        },
        text = {
            Column {
                Text("Expression", color = NotchColors.dim, fontSize = 13.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReactionMood.entries.forEach { m ->
                        FilterChip(
                            selected = m == mood, onClick = { mood = m }, label = { Text("${emoji[m]} ${m.label}") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = NotchColors.accent.copy(alpha = 0.2f), selectedLabelColor = NotchColors.accent, labelColor = NotchColors.text),
                        )
                    }
                }
                Text("Glow colour (A = from the app icon)", color = NotchColors.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    swatches.forEach { s -> Swatch(s, 30, selected = s == tint) { tint = s } }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(Reaction(mood, tint)) }, colors = ButtonDefaults.buttonColors(containerColor = NotchColors.accent)) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onRemove) { Text("Remove", color = NotchColors.dim) }
        },
    )
}

@Composable
private fun AppPicker(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.Default) {
            val pm = ctx.packageManager
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(launcher, 0)
                .map { it.activityInfo.packageName }
                .distinct()
                .filter { it != ctx.packageName }
                .map { appInfo(ctx, it) }
                .sortedBy { it.label.lowercase() }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NotchColors.card,
        title = { Text("Choose an app", color = NotchColors.text) },
        text = {
            Column {
                OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true, placeholder = { Text("Search") }, modifier = Modifier.fillMaxWidth())
                val list = apps
                if (list == null) Text("Loading apps…", color = NotchColors.dim, modifier = Modifier.padding(16.dp))
                else LazyColumn(Modifier.height(380.dp).padding(top = 8.dp)) {
                    items(list.filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }, key = { it.pkg }) { app ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onPick(app.pkg) }.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIcon(app)
                            Text(app.label, color = NotchColors.text, modifier = Modifier.padding(start = 12.dp))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = NotchColors.accent) } },
    )
}
