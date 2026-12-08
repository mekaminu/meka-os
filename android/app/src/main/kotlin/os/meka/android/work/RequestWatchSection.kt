package os.meka.android.work

import android.content.Intent
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.testTag
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.goals.CheckedLineSheetView
import os.meka.android.goals.GoalAddRowView
import os.meka.core.domain.HandleForMeRules
import os.meka.core.domain.PeopleLists
import os.meka.core.domain.RequestWatch
import os.meka.core.domain.RequestWatchRules

/**
 * Work mode → People → "Watch for requests from" (V1, requests slice 3): Family (always watched, listed for
 * clarity), anyone else Meka adds from contacts, the group chats he names, and the honest limits. The list stays on
 * this phone ([CaptureStore]); the listener reads these people's messages all day.
 */
@Composable
internal fun RequestWatchSection(
    lists: PeopleLists,
    watch: RequestWatch,
    listening: Boolean,
    index: Int,
    setWatch: (RequestWatch) -> Unit,
    notifiesNow: (String) -> Boolean = { false },
    setNotifyNow: (String, Boolean) -> Unit = { _, _ -> },
    handles: (String) -> Boolean = { false },
    setHandle: (String, Boolean) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    // The contact picker grants this one entry (no contacts permission); WhatsApp names senders as the contact is named.
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val name = result.data?.data?.let { u ->
            runCatching {
                context.contentResolver.query(u, arrayOf(Phone.DISPLAY_NAME), null, null, null)
                    ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull()
        }
        if (!name.isNullOrBlank()) setWatch(RequestWatchRules.addPerson(watch, lists, name))
    }
    var addingGroup by rememberSaveable { mutableStateOf(false) }
    var info by rememberSaveable { mutableStateOf(false) }
    if (info) WorkInfoSheet(RequestWatchRules.INFO_TITLE, RequestWatchRules.infoLines()) { info = false }

    Column(Modifier.fillMaxWidth().appear(rememberAppearance(index)), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        // Walk-through 2026-12-01 A18: what a request becomes, the digest, Handle for me, group chats and the limits
        // are said behind the title's ⓘ, not in five paragraphs on the page.
        WorkSectionHead(RequestWatchRules.TITLE.uppercase(), RequestWatchRules.INFO_SPOKEN, WATCH_INFO_TAG) { info = true }
        Crossfade(
            RequestWatchRules.statusLine(lists, watch, listening),
            animationSpec = MekaMotion.appear(reduced), label = "watch-line",
        ) { line -> Text(line, style = MekaType.itemMeta, color = Meka.colors.textSecondary) }

        val now: (String) -> NotifyNowState = { name ->
            NotifyNowState(notifiesNow(name)) { on -> haptics.tick(); setNotifyNow(name, on) }
        }
        val handle: (String) -> NotifyNowState = { name ->
            NotifyNowState(handles(name)) { on -> haptics.tick(); setHandle(name, on) }
        }
        lists.family.sortedBy { it.lowercase() }.forEach { name ->
            WatchRow(name, "Family", action = null, notify = now(name), handle = handle(name)) {}
        }
        watch.people.sortedBy { it.lowercase() }.forEach { name ->
            WatchRow(name, null, action = "Remove", notify = now(name), handle = handle(name)) { haptics.tick(); setWatch(RequestWatchRules.removePerson(watch, name)) }
        }
        // Walk-through week 5, A17: a card row, not a bare link.
        GoalAddRowView(RequestWatchRules.addPersonRow, Modifier.testTag(WATCH_ADD_PERSON_TAG), gold = os.meka.core.domain.WorkPageGold.ADD_ROW_IS_GOLD) {
            runCatching { pick.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI)) }
        }

        Crossfade(RequestWatchRules.groupsLine(watch), animationSpec = MekaMotion.appear(reduced), label = "watch-groups") { line ->
            Text(line, style = MekaType.itemMeta, color = Meka.colors.textSecondary)
        }
        watch.groups.sortedBy { it.lowercase() }.forEach { name ->
            WatchRow(name, "Group", action = "Remove") { haptics.tick(); setWatch(RequestWatchRules.removeGroup(watch, name)) }
        }
        // Walk-through week 5, A17: "+ Add a group chat" opens a sheet with the name, not an open box on the page; a
        // group already watched is said in the sheet, the name still there.
        GoalAddRowView(RequestWatchRules.addGroupRow, Modifier.testTag(WATCH_ADD_GROUP_TAG), gold = os.meka.core.domain.WorkPageGold.ADD_ROW_IS_GOLD) { addingGroup = true }
        if (addingGroup) {
            CheckedLineSheetView(
                RequestWatchRules.groupSheet, initial = "", canSave = RequestWatchRules::canAddGroup,
                maxLength = RequestWatchRules.MAX_NAME,
                submit = { typed, done ->
                    val problem = RequestWatchRules.groupProblem(watch, typed)
                    // As Messages' Mark read: a failed save never takes the sheet down with it.
                    if (problem == null) runCatching { setWatch(RequestWatchRules.addGroup(watch, typed)) }
                    done(problem)
                },
                onClose = { addingGroup = false },
            )
        }
    }
}

/** The test tags of the two add rows. */
const val WATCH_ADD_PERSON_TAG = "watch-add-person"
const val WATCH_ADD_GROUP_TAG = "watch-add-group"
/** The tag the screen tests find Watch for requests' ⓘ by. */
const val WATCH_INFO_TAG = "watch-info"

/** "Notify straight away" beside a watched person: whether it's on and how to flip it. */
private class NotifyNowState(val on: Boolean, val set: (Boolean) -> Unit)

@Composable
private fun WatchRow(
    name: String, tag: String?, action: String?, notify: NotifyNowState? = null, handle: NotifyNowState? = null, onAction: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MekaType.itemMeta, color = Meka.colors.textPrimary)
            if (tag != null) Text(tag, style = MekaType.caption, color = Meka.colors.textTertiary)
        }
        if (handle != null) {
            StatePill(HandleForMeRules.personLabel(handle.on), HandleForMeRules.personSpoken(name, handle.on), handle)
        }
        if (notify != null) NotifyNowPill(name, notify)
        if (action != null) {
            Text(action, style = MekaType.caption, color = Meka.colors.textPrimary,
                modifier = Modifier.inkAction().clickable(role = Role.Button) { onAction() }
                    .semantics { contentDescription = "$action $name" }.minTouch().padding(horizontal = MekaSpace.xs))
        }
    }
}

/**
 * "Straight away" (lit) or "In digest": a request from [name] notifies at once or waits for the next digest. The
 * pill's colour blends across with a tick haptic (motion catalogue: Request cards).
 */
@Composable
private fun NotifyNowPill(name: String, state: NotifyNowState) =
    StatePill(RequestWatchRules.notifyLabel(state.on), RequestWatchRules.notifySpoken(name, state.on), state)

/**
 * A lit-or-quiet pill switch beside a watched person ("Straight away" / "In digest", "Handle for me" / "Ask me"); its
 * colour blends across with a tick haptic (motion catalogue: Request cards).
 */
@Composable
private fun StatePill(label: String, spoken: String, state: NotifyNowState) {
    val reduced = Meka.reducedMotion
    val bg by animateColorAsState(if (state.on) Meka.colors.textPrimary else Meka.colors.surfaceRaised, MekaMotion.appear(reduced), label = "now-bg")
    val fg by animateColorAsState(if (state.on) Meka.colors.background else Meka.colors.textSecondary, MekaMotion.appear(reduced), label = "now-fg")
    Text(
        label, style = MekaType.caption, color = fg,
        // Walk-through A32: the slim pill is drawn inside a whole 48 dp tall target.
        modifier = Modifier.padding(end = MekaSpace.xs).clip(RoundedCornerShape(MekaRadius.pill))
            .clickable(role = Role.Switch) { state.set(!state.on) }
            .inkAction()
            .semantics {
                contentDescription = spoken
                stateDescription = label
            }
            .minTouch().clip(RoundedCornerShape(MekaRadius.pill)).background(bg)
            .padding(horizontal = MekaSpace.xs, vertical = MekaSpace.xxs),
    )
}
