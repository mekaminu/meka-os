package os.meka.android.designsystem

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import os.meka.core.domain.DonePillSpec

/**
 * A settings pill (quality gate slice 55): drawn [DonePillSpec.HEIGHT_DP] (32 dp) high with 16 dp sides on [fill], its
 * label in [ink], while the 48 dp touch sits *outside* the drawn pill, so the tap height never stretches it into a tall
 * slab (Speaking up's and What Navilife may do's Turn off, Ask first and Pause were drawn the full 48 dp). The label
 * cross-fades when it changes (Pause ↔ Resume); reduced motion: the same fade, quicker. The drawn pill carries the
 * `touch-pill` tag so the shots can measure it; [spoken], when given, is what TalkBack reads.
 */
@Composable
fun TouchPill(
    label: String,
    fill: Color,
    ink: Color,
    modifier: Modifier = Modifier,
    spoken: String? = null,
    /** The word's side padding inside the pill (a narrow Board column uses [MekaSpace.xs] so "To Sat" shows whole). */
    pad: androidx.compose.ui.unit.Dp = MekaSpace.m,
    /** The label's style; a row of three small pills (Your team's unfolded helper) uses [MekaType.caption]. */
    style: androidx.compose.ui.text.TextStyle = MekaType.itemMeta,
    /** Week 9 A15 (g12 9): a 1 dp edge round the drawn pill (a surface-filled pill on Light's page), or none. */
    edge: Color? = null,
    onClick: () -> Unit,
) {
    val reduced = Meka.reducedMotion
    Box(
        modifier
            .sizeIn(minWidth = MekaSpace.touch, minHeight = MekaSpace.touch)
            .clip(RoundedCornerShape(MekaRadius.pill))
            .clickable(role = Role.Button, onClick = onClick)
            .then(if (spoken != null) Modifier.semantics { contentDescription = spoken } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.testTag("touch-pill").height(DonePillSpec.HEIGHT_DP.dp).clip(RoundedCornerShape(MekaRadius.pill))
                .background(fill)
                .then(if (edge != null) Modifier.border(1.dp, edge, RoundedCornerShape(MekaRadius.pill)) else Modifier)
                .padding(horizontal = pad),
            contentAlignment = Alignment.Center,
        ) {
            Crossfade(label, animationSpec = MekaMotion.appear(reduced), label = "touch-pill-label") { t ->
                Text(t, style = style, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * A row's or a sheet's quiet Remove (week 8, A15: no bare small words to tap): the [TouchPill] in the secondary ink,
 * never gold. [compact] is the one beside other things on a line: the caption with [MekaSpace.xs] sides, so it takes the
 * room the bare word and its padding did. [label] only where one word isn't the whole of it ("Remove trip", "Hide").
 */
@Composable
fun RemovePill(
    spoken: String,
    modifier: Modifier = Modifier,
    label: String = "Remove",
    compact: Boolean = false,
    fill: Color = Meka.colors.surfaceRaised,
    onClick: () -> Unit,
) = SmallPill(label, Meka.colors.textSecondary, spoken, modifier, compact, fill, onClick)

/** [RemovePill]'s neighbour on the same line (Done, Paid, Gift sorted), the same size, its label in [ink]. */
@Composable
fun SmallPill(
    label: String,
    ink: Color,
    spoken: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    fill: Color = Meka.colors.surfaceRaised,
    onClick: () -> Unit,
) = TouchPill(
    label, fill, ink, modifier, spoken = spoken, pad = if (compact) MekaSpace.xs else MekaSpace.m,
    style = if (compact) MekaType.caption else MekaType.itemMeta, onClick = onClick,
)

/**
 * The Undo beside the line saying what just changed (week 8, A15): the compact [SmallPill], as tall as the line's Remove.
 * [ink] is the page's own (gold where Undo is its link, else the strong ink); [spoken] says what it takes back. The app's
 * undo bar keeps its word: the bar is already the raised shape.
 */
@Composable
fun UndoPill(
    modifier: Modifier = Modifier,
    spoken: String? = null,
    ink: Color = Meka.colors.accent,
    fill: Color = Meka.colors.surfaceRaised,
    onClick: () -> Unit,
) = TouchPill("Undo", fill, ink, modifier, spoken = spoken, pad = MekaSpace.xs, style = MekaType.caption, onClick = onClick)

/**
 * The On/Off pill at the end of a switch row (walk-through 2026-11-02 A9: About you's Watch for requests, Calendars'
 * ON TODAY, Notifications and the call assistant's rows drew it about 20 dp tall). The row is the 48 dp switch; the
 * pill is only its picture, drawn [DonePillSpec.HEIGHT_DP] (32 dp) high like every settings pill, its word centred,
 * on [fill] (the accent when on, which blends in as it changes). Tagged `switch-pill` so the shots can measure it.
 */
@Composable
fun SwitchPill(on: Boolean, fill: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.testTag("switch-pill").height(DonePillSpec.HEIGHT_DP.dp).clip(RoundedCornerShape(MekaRadius.pill))
            .background(fill).padding(horizontal = MekaSpace.m),
        contentAlignment = Alignment.Center,
    ) {
        // Walk-through 2026-11-15, A21: "Off" in onAccent on the hairline fill was 1.1:1 in Dark (and white on Light's
        // hairline no better); off, the word is the secondary ink (6:1 Dark, 5:1 Light), blending as the fill does.
        val ink by androidx.compose.animation.animateColorAsState(
            if (on) Meka.colors.onAccent else Meka.colors.textSecondary, MekaMotion.appear(Meka.reducedMotion), label = "switch-pill-ink",
        )
        Text(if (on) "On" else "Off", style = MekaType.caption, color = ink, maxLines = 1)
    }
}

/**
 * The approved mockups' sliding switch (Routines, Obi on calls): a 44 × 26 track, brass when on and the hairline when
 * off, with a round knob that slides on the expand spring (jumps under reduced motion). Only the picture: the row
 * around it is the 48 dp switch. Tagged `slide-switch` so the shots can find it.
 */
@Composable
fun SlideSwitch(on: Boolean, modifier: Modifier = Modifier, lit: androidx.compose.ui.graphics.Color = Meka.colors.accent) {
    val reduced = Meka.reducedMotion
    val track by androidx.compose.animation.animateColorAsState(
        if (on) lit else Meka.colors.hairline, MekaMotion.appear(reduced), label = "slide-switch",
    )
    val knobAt by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, MekaMotion.expand(reduced), label = "slide-knob")
    Box(
        modifier.testTag("slide-switch").size(width = 44.dp, height = 26.dp).clip(CircleShape).background(track)
            .padding(3.dp), // rhythm: ok (the knob's inset in its track)
    ) {
        Box(Modifier.offset(x = 18.dp * knobAt).size(20.dp).clip(CircleShape)
            .background(if (on) Meka.colors.background else Meka.colors.textTertiary))
    }
}
