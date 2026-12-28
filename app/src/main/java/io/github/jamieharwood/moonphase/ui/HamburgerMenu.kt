package io.github.jamieharwood.moonphase.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jamieharwood.moonphase.R
import io.github.jamieharwood.moonphase.data.CardLayout
import io.github.jamieharwood.moonphase.data.Settings
import io.github.jamieharwood.moonphase.data.Units

/** Circular three-line button that becomes an X, matching the web banner. */
@Composable
fun HamburgerButton(open: Boolean, onClick: () -> Unit, tint: Color) {
    val turn by animateFloatAsState(if (open) 1f else 0f, label = "ham")
    Box(
        Modifier.size(40.dp).clip(CircleShape)
            .border(1.dp, tint.copy(alpha = 0.55f), CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width(16.dp).height(2.dp).rotate(turn * 45f).background(tint, RoundedCornerShape(2.dp)))
            Box(Modifier.width(16.dp).height(2.dp).background(tint.copy(alpha = 1f - turn), RoundedCornerShape(2.dp)))
            Box(Modifier.width(16.dp).height(2.dp).rotate(-turn * 45f).background(tint, RoundedCornerShape(2.dp)))
        }
    }
}

@Composable
fun HamburgerPanel(
    settings: Settings,
    nightOn: Boolean,
    proNight: Boolean,
    cardTitle: (String) -> String,
    onTheme: (String) -> Unit,
    onNight: (Boolean) -> Unit,
    onUnits: (Units) -> Unit,
    onLayout: (List<String>, Set<String>) -> Unit,
    onNotifyMeteors: (Boolean) -> Unit,
    onSettings: () -> Unit,
    onPopulate: () -> Unit,
    onExport: () -> Unit,
    onReset: () -> Unit,
    onPro: () -> Unit,
    proOwned: Boolean,
    showProMenu: Boolean = true,
) {
    val ctx = LocalContext.current
    val palette = LocalPalette.current
    val bg = palette?.card ?: MaterialTheme.colorScheme.surface
    val fg = palette?.fg ?: MaterialTheme.colorScheme.onSurface
    val dim = palette?.fgDim ?: MaterialTheme.colorScheme.onSurfaceVariant
    val border = palette?.border ?: MaterialTheme.colorScheme.outline
    Column(
        Modifier.width(320.dp).heightIn(max = 560.dp).clip(RoundedCornerShape(14.dp))
            .background(bg).border(1.dp, border, RoundedCornerShape(14.dp))
            .padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        LabelRow(stringResource(R.string.w_theme_kicker), Themes.get(settings.theme)?.let { stringResource(it.label) }
            ?: stringResource(R.string.theme_system), dim, fg)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Themes.CHOICES.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    row.forEach { (key, label) ->
                        val selected = settings.theme == key
                        val p = Themes.get(key)
                        Row(
                            Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                                .border(1.dp, if (selected) (palette?.accent ?: MaterialTheme.colorScheme.primary) else border, RoundedCornerShape(9.dp))
                                .clickable { onTheme(key) }.padding(7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                Modifier.size(18.dp).clip(CircleShape)
                                    .background(p?.bg ?: MaterialTheme.colorScheme.primary)
                                    .border(1.dp, border, CircleShape),
                            )
                            Text(stringResource(label), color = fg, fontSize = 13.sp, maxLines = 1)
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.menu_night), color = fg, fontWeight = FontWeight.Medium)
                Text(stringResource(R.string.menu_night_hint), color = dim, style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = nightOn, onCheckedChange = onNight, enabled = proNight || nightOn)
        }

        Text(stringResource(R.string.menu_units).uppercase(), color = dim, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).border(1.dp, border, RoundedCornerShape(10.dp)).padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Units.entries.forEach { u ->
                val on = settings.units == u
                Text(
                    u.name.lowercase(),
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                        .background(if (on) (palette?.accent ?: MaterialTheme.colorScheme.primary).copy(alpha = 0.2f) else Color.Transparent)
                        .clickable { onUnits(u) }.padding(vertical = 8.dp),
                    color = fg, textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }

        Text(stringResource(R.string.layout_title).uppercase(), color = dim, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
        Text(stringResource(R.string.layout_hint), color = dim, style = MaterialTheme.typography.bodySmall)
        settings.cardOrder.forEach { id ->
            val hidden = id in settings.hiddenCards
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(cardTitle(id), color = if (hidden) dim else fg, modifier = Modifier.weight(1f), maxLines = 1)
                TextButton(onClick = { onLayout(CardLayout.move(settings.cardOrder, id, -1), settings.hiddenCards) }) { Text("↑") }
                TextButton(onClick = { onLayout(CardLayout.move(settings.cardOrder, id, 1), settings.hiddenCards) }) { Text("↓") }
                TextButton(onClick = {
                    val next = settings.hiddenCards.toMutableSet()
                    if (hidden) next.remove(id) else next.add(id)
                    onLayout(settings.cardOrder, next)
                }) { Text(stringResource(if (hidden) R.string.layout_show else R.string.layout_hide)) }
            }
        }
        TextButton(onClick = { onLayout(CardLayout.DEFAULT, emptySet()) }) { Text(stringResource(R.string.layout_reset)) }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.menu_notify_meteors), color = fg)
                Text(stringResource(R.string.menu_notify_meteors_hint), color = dim, style = MaterialTheme.typography.bodySmall)
            }
            Switch(settings.notifyMeteors, onNotifyMeteors)
        }

        HorizontalDivider(color = border)
        MenuLink(stringResource(R.string.menu_settings), fg) { onSettings() }
        if (showProMenu) {
            MenuLink(if (proOwned) "${stringResource(R.string.pro_name)} ✓" else stringResource(R.string.menu_pro), fg, onPro)
        }
        MenuLink(stringResource(R.string.menu_populate), fg, onPopulate)
        MenuLink(stringResource(R.string.menu_export_csv), fg, onExport)
        MenuLink(stringResource(R.string.menu_reset_history), fg, onReset)
        MenuLink(stringResource(R.string.menu_support), fg) {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://ko-fi.com/F1F24JHIW")))
        }
        MenuLink(stringResource(R.string.menu_sponsor), fg) {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/sponsors/jamieharwood")))
        }
        MenuLink(stringResource(R.string.menu_feedback), fg) {
            ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:feedback@greenlarma.com?subject=Orbitly%20feedback")))
        }
    }
}

@Composable
private fun LabelRow(label: String, value: String, dim: Color, fg: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label.uppercase(), color = dim, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
        Text(value, color = fg, fontSize = 13.sp)
    }
}

@Composable
private fun MenuLink(text: String, fg: Color, onClick: () -> Unit) {
    Text(text, color = fg, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp))
}
