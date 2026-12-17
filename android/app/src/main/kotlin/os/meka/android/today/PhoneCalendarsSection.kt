package os.meka.android.today

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import os.meka.android.MekaApplication
import os.meka.android.calendar.PhoneCalendars
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.TouchPill
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.rememberMekaHaptics
import androidx.compose.ui.semantics.semantics
import os.meka.android.ask.litGold
import os.meka.core.domain.CalendarsGold
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.PhoneCalendarRules
import os.meka.core.facade.MekaCore

/**
 * The Week board (j): Calendars → THIS PHONE'S CALENDARS. Before he allows it, one line and Allow (Android's own
 * Calendar prompt; refused for good → the line says where to turn it on and a tap opens Navilife's app settings). Once
 * allowed, each calendar kept on the phone with its events in the next five weeks (that they show on this phone only is
 * in the page's ⓘ). The list cross-fades as it changes. Read on the phone only ([PhoneCalendars]).
 */
@Composable
internal fun PhoneCalendarsSection(core: MekaCore, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val haptics = rememberMekaHaptics()
    var permitted by remember { mutableStateOf(PhoneCalendars.granted(context)) }
    var refused by remember { mutableStateOf(false) }
    val found by core.phoneCalendars.collectAsState()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val now = PhoneCalendars.granted(context)
        if (now != permitted) { permitted = now; readAgain(context) }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        permitted = ok
        refused = !ok
        readAgain(context)
    }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised)
            .lightCardEdge(RoundedCornerShape(MekaRadius.m))
            // Over Allow's own 48 dp tap the card's foot needs less (a deep gap stood under it).
            .padding(start = MekaSpace.m, top = MekaSpace.m, end = MekaSpace.m, bottom = if (permitted) MekaSpace.m else MekaSpace.xs)
            .testTag("phone-calendars"),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Text(PhoneCalendarRules.SECTION, style = MekaType.sectionLabel, color = Meka.colors.textTertiary)
        val state = when {
            !permitted -> null
            else -> found.orEmpty()
        }
        Crossfade(state, animationSpec = MekaMotion.appear(Meka.reducedMotion), label = "phone-calendars") { list ->
            if (list == null) {
                Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    Text(LoneWordGlue.kept(if (refused) PhoneCalendarRules.DENIED_LINE else PhoneCalendarRules.ASK_LINE),
                        style = MekaType.caption, color = Meka.colors.textSecondary,
                        modifier = if (refused) Modifier.clickable(role = Role.Button) { openAppSettings(context) }.minTouch() else Modifier)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TouchPill(PhoneCalendarRules.ALLOW, Meka.colors.surface, calendarsInk(CalendarsGold.PHONE_ALLOW_IS_GOLD),
                            modifier = Modifier.semantics { litGold = CalendarsGold.PHONE_ALLOW_IS_GOLD }.testTag("phone-calendars-allow")) {
                            haptics.tick()
                            if (refused) openAppSettings(context) else runCatching { ask.launch(Manifest.permission.READ_CALENDAR) }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    if (list.isEmpty()) Text(LoneWordGlue.kept(PhoneCalendarRules.NONE_LINE), style = MekaType.caption, color = Meka.colors.textTertiary)
                    list.forEach { c ->
                        Text(LoneWordGlue.kept(c.line), style = MekaType.itemMeta, color = Meka.colors.textPrimary)
                    }
                }
            }
        }
    }
}

private fun readAgain(context: Context) {
    (context.applicationContext as? MekaApplication)?.readPhoneCalendars()
}

private fun openAppSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
