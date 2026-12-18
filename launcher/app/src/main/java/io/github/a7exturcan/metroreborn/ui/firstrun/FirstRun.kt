package io.github.a7exturcan.metroreborn.ui.firstrun

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.a7exturcan.metroreborn.data.Keys
import io.github.a7exturcan.metroreborn.data.PhotoAccess
import io.github.a7exturcan.metroreborn.data.Prefs
import io.github.a7exturcan.metroreborn.data.photoPermissions
import io.github.a7exturcan.metroreborn.ui.Ask
import io.github.a7exturcan.metroreborn.ui.BigButton
import io.github.a7exturcan.metroreborn.ui.LauncherUi
import io.github.a7exturcan.metroreborn.ui.settings.SwitchRow
import io.github.a7exturcan.metroreborn.ui.theme.Glyph
import io.github.a7exturcan.metroreborn.ui.theme.Glyphs
import io.github.a7exturcan.metroreborn.ui.theme.LocalAccent
import io.github.a7exturcan.metroreborn.ui.theme.Mr
import io.github.a7exturcan.metroreborn.ui.theme.MrText
import io.github.a7exturcan.metroreborn.ui.theme.Scale

/**
 * Three short steps: make it the home screen, the three permissions that light up the most
 * tiles, and the three swipes. Everything else is asked in place, when a tile needs it.
 */
@Composable
fun FirstRun(ui: LauncherUi, prefs: Prefs, topInset: Dp, bottomInset: Dp) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val accent = LocalAccent.current
    fun finish() = ui.store.edit { it[Keys.FirstRunDone] = true }

    Box(
        Modifier.fillMaxSize().background(Mr.Bg).clickable(remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxSize().padding(start = 16.dp, end = 16.dp, top = topInset + 24.dp, bottom = bottomInset + 16.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                when (step) {
                    0 -> Welcome()
                    1 -> Permissions(ui)
                    else -> Swipes(ui, prefs)
                }
            }
            Spacer(Modifier.height(12.dp))
            when (step) {
                0 -> {
                    BigButton("make it my home screen", accent, Color.White, Modifier.fillMaxWidth(), height = 56.dp) {
                        ui.activity.requestHomeRole()
                        step = 1
                    }
                    TextLink("not now") { step = 1 }
                }

                1 -> {
                    BigButton("continue", accent, Color.White, Modifier.fillMaxWidth(), height = 56.dp) { step = 2 }
                    TextLink("later") { step = 2 }
                }

                else -> {
                    BigButton("got it", accent, Color.White, Modifier.fillMaxWidth(), height = 56.dp) { finish() }
                    Spacer(Modifier.height(48.dp))
                }
            }
        }
    }
}

@Composable
private fun TextLink(label: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MrText(label, 14f, color = Mr.TextSoft, scale = Scale.Free)
    }
}

@Composable
private fun Welcome() {
    val accent = LocalAccent.current
    Spacer(Modifier.height(48.dp))
    MrText("hello", 88f, Modifier.semantics { heading() }, weight = 200, tracking = -4f, lineHeight = 1f, scale = Scale.Fixed)
    MrText(
        "metro reborn puts what matters on tiles, and what's happening now one swipe away.",
        17f, Modifier.padding(top = 16.dp), weight = 300, color = Mr.TextSoft, maxLines = 5, lineHeight = 1.4f, scale = Scale.Free,
    )
    Spacer(Modifier.height(40.dp))
    val colours = listOf(accent, Mr.Cobalt, Mr.Emerald, Mr.Violet, Mr.Orange, Mr.Teal, Mr.TileOff, Color(0xFF8E0050))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (r in 0..1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in 0..3) Box(Modifier.weight(1f).height(72.dp).background(colours[r * 4 + c]))
        }
    }
}

@Composable
private fun Permissions(ui: LauncherUi) {
    val p by ui.feeds.perms.collectAsStateWithLifecycle()
    val accent = LocalAccent.current
    MrText("bring your tiles to life", 36f, Modifier.padding(top = 16.dp).semantics { heading() }, weight = 300, tracking = -1f, lineHeight = 1.1f, maxLines = 3, scale = Scale.Fixed)
    MrText(
        "Each of these lights up tiles on Start. Everything stays on your phone. You can skip any of them.",
        14f, Modifier.padding(top = 14.dp, bottom = 12.dp), color = Mr.TextSoft, maxLines = 4, lineHeight = 1.4f, scale = Scale.Free,
    )
    PermissionRow(Glyphs.Music, accent, "notifications", "now playing and unread counts", p.notifications) { ui.grant(Ask.Notifications) }
    PermissionRow(Glyphs.Calendar, Mr.Cobalt, "calendar", "your next event, on Start and the stage", p.calendar) { ui.grant(Ask.Calendar) }
    PermissionRow(Glyphs.People, Mr.Violet, "contacts and photos", "the people and photos tiles", p.contacts && p.photos != PhotoAccess.None) {
        ui.activity.request(arrayOf(android.Manifest.permission.READ_CONTACTS) + photoPermissions())
    }
    MrText(
        "Calls, do not disturb and screen settings are asked the first time a tile needs them.",
        12f, Modifier.padding(top = 14.dp), color = Mr.TextDim, maxLines = 4, lineHeight = 1.4f, scale = Scale.Free,
    )
}

@Composable
private fun PermissionRow(glyph: String, colour: Color, title: String, sub: String, granted: Boolean, onAllow: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(40.dp).background(colour), contentAlignment = Alignment.Center) { Glyph(glyph, 20.dp, stroke = 1.75f) }
        Column(Modifier.weight(1f)) {
            MrText(title, 16f, scale = Scale.Free)
            MrText(sub, 12f, color = Mr.TextDim, maxLines = 2, scale = Scale.Free)
        }
        if (granted) {
            MrText("allowed", 13f, color = Mr.TextSoft, scale = Scale.Free)
        } else {
            BigButton("allow", null, Color.White, Modifier.width(80.dp), height = 40.dp, onClick = onAllow)
        }
    }
}

@Composable
private fun Swipes(ui: LauncherUi, prefs: Prefs) {
    MrText("three swipes get you everywhere", 36f, Modifier.padding(top = 16.dp).semantics { heading() }, weight = 300, tracking = -1f, lineHeight = 1.1f, maxLines = 3, scale = Scale.Fixed)
    Spacer(Modifier.height(20.dp))
    SwipeRow(Glyphs.ArrowRight, "swipe right · the stage", "what's playing, your photos, your next event, full screen")
    SwipeRow(Glyphs.ArrowLeft, "swipe left · all apps", "everything installed, A to Z")
    SwipeRow(Glyphs.ArrowDown, "pull down · search", "apps, people and quick switches")
    Box(Modifier.padding(top = 16.dp).fillMaxWidth().height(1.dp).background(Mr.TileOff))
    SwitchRow(
        "buttons for these at the end of Start",
        "for when you'd rather tap. On by itself with TalkBack or Switch Access.",
        prefs.endButtons,
    ) { v -> ui.store.edit { it[Keys.EndButtons] = v } }
}

@Composable
private fun SwipeRow(arrow: String, title: String, sub: String) {
    val accent = LocalAccent.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // A small phone with the swipe drawn on it.
        Box(Modifier.size(34.dp, 56.dp).border(2.dp, Mr.Line), contentAlignment = Alignment.Center) {
            Glyph(arrow, 20.dp, color = accent, stroke = 2f)
        }
        Column(Modifier.weight(1f)) {
            MrText(title, 17f, maxLines = 2, scale = Scale.Free)
            MrText(sub, 12f, color = Mr.TextDim, maxLines = 3, lineHeight = 1.35f, scale = Scale.Free)
        }
    }
}
