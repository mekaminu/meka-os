package os.meka.android.work

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.goals.GoalAddRowView
import os.meka.android.goals.GoalAddSheetFrame
import os.meka.android.notify.NotifyChoiceRowView
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.BlockedCallerRules
import os.meka.core.domain.CallScreeningRules
import os.meka.core.domain.SpamProtectionRules
import os.meka.core.domain.SuspectedSpamRules
import os.meka.core.facade.MekaCore

/**
 * Work mode → Call assistant → Spam protection (call assistant polish 8b). The block list (synced: the Mac shows and
 * edits the same list), "+ Block a number" opening a sheet with the number (walk-through week 5, A17: no open box on
 * the page; the sheet stays open while the number is checked, a refusal said in it in the critical colour), and "Recognise callers" (contacts and the call log, read on the
 * phone only so contacts and people Meka called are never stopped). Suspected spam (8b c) lists numbers MEKA's AI
 * flagged from their message, with Block (light haptic) and Not spam (tick). Motion: the summary line cross-fades; rows unfold
 * and fold away with the expand spring; Block gives a light haptic, Unblock a tick. Reduced motion: cross-fades.
 */
@Composable
fun SpamProtectionSection(core: MekaCore, index: Int) {
    val context = LocalContext.current
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    val scope = rememberCoroutineScope()
    val blocked by core.blockedCallers.collectAsState()
    val work by core.workMode.collectAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var recognising by remember { mutableStateOf(CallerLookup.allowed(context)) }
    LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { recognising = CallerLookup.allowed(context) }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        recognising = CallerLookup.allowed(context)
    }
    var adding by rememberSaveable { mutableStateOf(false) }
    var info by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var refused by remember { mutableStateOf(false) }
    val enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false))
    val exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false))

    fun block(number: String) {
        if (!BlockedCallerRules.canAdd(number, busy, refused)) return
        busy = true
        scope.launch {
            try {
                if (runCatching { core.blockCaller(number, null) }.getOrDefault(false)) {
                    haptics.light(); refused = false; adding = false
                } else { haptics.tick(); refused = true }
            } finally { busy = false }
        }
    }
    if (info) WorkInfoSheet(SpamProtectionRules.INFO_TITLE, SpamProtectionRules.infoLines(fold = true)) { info = false }
    if (adding) BlockAddSheetView(BlockedCallerRules.sheetProblem(refused), busy, onTyped = { refused = false }, onAdd = ::block,
        onClose = { adding = false; refused = false })

    Column(Modifier.fillMaxWidth().appear(rememberAppearance(index)), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        // Walk-through 2026-12-01 A18: what spam protection blocks, the scam warning, the web lookup, the phone's own
        // list, "One app screens calls" and what Recognise callers reads are said behind the label's ⓘ, not on the page.
        WorkSectionHead("SPAM PROTECTION", SpamProtectionRules.INFO_SPOKEN, SPAM_INFO_TAG) { info = true }
        Crossfade(blocked.line, animationSpec = MekaMotion.appear(reduced), label = "blocked-line") { line ->
            Text(line, style = MekaType.itemMeta, color = Meka.colors.textSecondary)
        }
        // Suspected spam (8b c): numbers MEKA's AI flagged from their message, waiting for Block or Not spam.
        AnimatedVisibility(blocked.suspects.isNotEmpty(), enter = enter, exit = exit) {
            Text(SuspectedSpamRules.TITLE, style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.padding(top = MekaSpace.xs))
        }
        blocked.suspects.forEach { row ->
            key("suspect:" + row.key) {
                var shown by remember { mutableStateOf(true) }
                AnimatedVisibility(shown, enter = enter, exit = exit) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(row.number, style = MekaType.itemMeta, color = Meka.colors.textPrimary)
                            Text(row.line, style = MekaType.caption, color = Meka.colors.textTertiary)
                        }
                        Text(SuspectedSpamRules.NOT_SPAM_LABEL, style = MekaType.caption, color = Meka.colors.textSecondary,
                            modifier = Modifier.clickable(role = Role.Button) {
                                haptics.tick(); shown = false
                                scope.launch { core.dismissSuspectedCaller(row.key) }
                            }.minTouch().padding(horizontal = MekaSpace.xs))
                        Text(BlockedCallerRules.BLOCK_LABEL, style = MekaType.caption, color = Meka.colors.critical,
                            modifier = Modifier.clickable(role = Role.Button) {
                                haptics.light(); shown = false
                                scope.launch { core.confirmSuspectedCaller(row.key) }
                            }.minTouch().padding(horizontal = MekaSpace.xs))
                    }
                }
            }
        }
        AnimatedVisibility(blocked.suspects.isNotEmpty(), enter = enter, exit = exit) {
            Text(SuspectedSpamRules.HINT, style = MekaType.caption, color = Meka.colors.textTertiary)
        }
        blocked.rows.forEach { row ->
            key(row.key) {
                var shown by remember { mutableStateOf(true) }
                AnimatedVisibility(shown, enter = enter, exit = exit) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(row.number, style = MekaType.itemMeta, color = Meka.colors.textPrimary)
                            Text(row.line, style = MekaType.caption, color = Meka.colors.textTertiary)
                        }
                        Text(BlockedCallerRules.REPORT_LABEL, style = MekaType.caption, color = Meka.colors.textSecondary,
                            modifier = Modifier.clickable(role = Role.Button) { haptics.tick(); reportScamCall(context, row.number) }.minTouch().padding(horizontal = MekaSpace.xs))
                        Text(os.meka.core.domain.WorkPageGold.UNBLOCK, style = MekaType.caption, color = Meka.colors.textPrimary,
                            modifier = Modifier.inkAction().clickable(role = Role.Button) {
                                haptics.tick(); shown = false
                                scope.launch { core.unblockCaller(row.key) }
                            }.minTouch().padding(horizontal = MekaSpace.xs))
                    }
                }
            }
        }
        // Walk-through week 5, A17: "+ Block a number" is a card row opening the number's sheet, not an open box on the page.
        GoalAddRowView(BlockedCallerRules.addRow, Modifier.testTag(BLOCK_ADD_ROW_TAG), gold = os.meka.core.domain.WorkPageGold.ADD_ROW_IS_GOLD) { refused = false; adding = true }
        Text(CallScreeningRules.OPEN_DEFAULT_APPS, style = MekaType.caption, color = Meka.colors.textPrimary,
            modifier = Modifier.inkAction().clickable(role = Role.Button) {
                haptics.tick()
                runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }.minTouch())
        // Spam calls still ring, slice 1: spam protection is always on; only Advanced turns it off, after a question.
        var advanced by rememberSaveable { mutableStateOf(!work.spamProtection) }
        var confirming by remember { mutableStateOf(false) }
        Text(SpamProtectionRules.ADVANCED + if (advanced) " ▴" else " ▾", style = MekaType.caption, color = Meka.colors.textSecondary,
            modifier = Modifier.clickable(role = Role.Button) { haptics.tick(); advanced = !advanced; confirming = false }.minTouch())
        AnimatedVisibility(advanced, enter = enter, exit = exit) {
            Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                Crossfade(work.spamProtection, animationSpec = MekaMotion.appear(reduced), label = "spam-protection") { on ->
                    Text(
                        SpamProtectionRules.SWITCH_LABEL + " · " + if (on) SpamProtectionRules.ON_LINE else SpamProtectionRules.OFF_WARNING,
                        style = MekaType.caption, color = if (on) Meka.colors.textSecondary else Meka.colors.critical,
                    )
                }
                Crossfade(confirming to work.spamProtection, animationSpec = MekaMotion.appear(reduced), label = "spam-confirm") { (asking, on) ->
                    when {
                        !on -> Text(os.meka.core.domain.WorkPageGold.SPAM_ON, style = MekaType.caption, color = Meka.colors.textPrimary,
                            modifier = Modifier.inkAction().clickable(role = Role.Button) {
                                haptics.light(); scope.launch { core.setSpamProtection(true) }
                            }.minTouch())
                        asking -> Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                            Text(SpamProtectionRules.OFF_CONFIRM, style = MekaType.caption, color = Meka.colors.textSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.m)) {
                                Text(os.meka.core.domain.WorkPageGold.KEEP_ON, style = MekaType.caption, color = Meka.colors.textPrimary,
                                    modifier = Modifier.inkAction().clickable(role = Role.Button) { haptics.tick(); confirming = false }.minTouch())
                                Text("Turn off", style = MekaType.caption, color = Meka.colors.critical,
                                    modifier = Modifier.clickable(role = Role.Button) {
                                        haptics.tick(); confirming = false
                                        scope.launch { core.setSpamProtection(false) }
                                    }.minTouch())
                            }
                        }
                        else -> Text("Turn spam protection off…", style = MekaType.caption, color = Meka.colors.textSecondary,
                            modifier = Modifier.clickable(role = Role.Button) { haptics.tick(); confirming = true }.minTouch())
                    }
                }
            }
        }
        // Walk-through 2026-12-01 A18: Recognise callers is one card row ("Recognise callers" · "Allow" ›) asking Android
        // for contacts and the call log; what it reads is said behind the ⓘ.
        AnimatedVisibility(!recognising, enter = enter, exit = exit) {
            NotifyChoiceRowView(SpamProtectionRules.recogniseRow(), Modifier.testTag(RECOGNISE_ROW_TAG)) {
                haptics.tick(); runCatching { ask.launch(CallerLookup.PERMISSIONS) }
            }
        }
    }
}

/** The tags the screen tests find Spam protection's ⓘ and Recognise callers' row by. */
const val SPAM_INFO_TAG = "spam-info"
const val RECOGNISE_ROW_TAG = "recognise-callers-row"

/** The tag the screen tests find Spam protection's "+ Block a number" row by. */
const val BLOCK_ADD_ROW_TAG = "block-add-row"

/**
 * Spam protection's block sheet (walk-through week 5, A17): the number with an example, what blocking does, Close ·
 * Block (the phone keypad). Block stays dark until something is typed, while it's checked and under its refusal
 * until the number changes (week 7, A11); the sheet stays open
 * until the number is on the list, one it can't take said under it in the critical colour with the number still there.
 */
@Composable
internal fun BlockAddSheetView(problem: String?, busy: Boolean, onTyped: () -> Unit, onAdd: (String) -> Unit, onClose: () -> Unit) {
    val reduced = Meka.reducedMotion
    var typed by rememberSaveable { mutableStateOf("") }
    GoalAddSheetFrame(
        BlockedCallerRules.addSheet, typed, { typed = it; onTyped() },
        add = { onAdd(typed) }, onClose = onClose,
        canAdd = BlockedCallerRules.canAdd(typed, busy, refused = problem != null),
        maxLength = BlockedCallerRules.MAX_TYPED,
        closeOnAdd = false,
        keyboard = KeyboardType.Phone,
    ) {
        val enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false))
        val exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false))
        AnimatedVisibility(problem != null, enter = enter, exit = exit) {
            Text(LoneWordGlue.kept(problem.orEmpty()), style = MekaType.caption, color = Meka.colors.critical)
        }
    }
}
