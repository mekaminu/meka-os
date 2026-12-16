package os.meka.android.ask

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.wordsTap
import os.meka.android.lists.Field
import os.meka.core.domain.MoneyAccountItem
import os.meka.core.domain.MoneyAccountList
import os.meka.core.domain.MoneyAccountSheet
import os.meka.core.domain.MoneyAccountNames
import os.meka.core.domain.MoneyAccountsGold
import os.meka.core.domain.MoneyBusiness
import os.meka.core.domain.MoneyDataGold
import os.meka.core.domain.MoneyMore
import os.meka.core.domain.MoneyMoreKind
import os.meka.core.domain.MoneyMoreRow
import os.meka.core.domain.MoneyRules
import os.meka.core.domain.MoneyWorth

/**
 * Money review (Meka 2026-10-26 22:12), Accounts: one card listing his accounts as the mockup draws them (a 40 dp tile
 * with two letters, the short name over what it is, the balance on the right; a card's owed amount in amber (week 8, A15, core [MoneyAccountsGold]); a quiet
 * "Add balance" when there's none; nothing cut, a long line wraps), each row opening its sheet. A trading row goes to the Trading tab. Everything it says is
 * the core's `MoneyAccountList`; this only draws it.
 *
 * Motion: the card appears with the screen's stagger; a changed balance or line cross-fades; rows press like every row.
 */
@Composable
internal fun MoneyAccountsCard(items: List<MoneyAccountItem>, modifier: Modifier = Modifier, onOpen: (MoneyAccountItem) -> Unit) {
    val reduced = Meka.reducedMotion
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.l)).lightCardEdge(RoundedCornerShape(MekaRadius.l)).background(Meka.colors.surface)
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs).testTag("money-accounts-card"),
    ) {
        for (r in items) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(MekaRadius.m))
                    .clickable(role = Role.Button) { onOpen(r) }
                    .semantics(mergeDescendants = true) { contentDescription = r.spoken }
                    .padding(vertical = MekaSpace.xs).testTag("money-account-${r.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
            ) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(r.initials, style = MekaType.caption, color = if (MoneyAccountsGold.INITIALS_ARE_GOLD) Meka.colors.accent else Meka.colors.textSecondary,
                        modifier = Modifier.semantics { litGold = MoneyAccountsGold.INITIALS_ARE_GOLD })
                }
                Column(Modifier.weight(1f)) {
                    // Mockup check item 7: no cut words; a long name or line wraps instead.
                    Text(r.name, style = MekaType.body, color = Meka.colors.textPrimary, maxLines = 2)
                    Crossfade(r.sub, animationSpec = MekaMotion.appear(reduced), label = "money-account-sub-${r.id}") { l ->
                        // Walk-through 2026-11-22, A22: the line breaks at a dot, never inside a part ("Card · Statement / to Tue 20 Oct").
                        os.meka.android.designsystem.DotListText(l, style = MekaType.caption,
                            color = accountsWarning(r.lit), maxLines = 3,
                            modifier = Modifier.semantics { litGold = r.lit && MoneyAccountsGold.WARNING_IS_GOLD }.testTag("money-account-sub-${r.id}"), glue = ::moneyShown)
                    }
                }
                Crossfade(r.amount, animationSpec = MekaMotion.appear(reduced), label = "money-account-amount-${r.id}") { a ->
                    Text(a, style = if (r.addBalance) MekaType.caption else MekaType.metaStrong,
                        // Mockup check item 7: Add balance quietly, what's owed in Money's amber (never the gold of the thing to do next).
                        color = when {
                            r.addBalance -> Meka.colors.textSecondary
                            else -> owedInk(r.owes)
                        }, maxLines = 1, modifier = Modifier.semantics { litGold = r.owes && MoneyAccountsGold.OWED_IS_GOLD })
                }
            }
        }
    }
}

/**
 * Accounts' rest (mockup, the card under the accounts): Side hustle and tax, Shared with his partner, and Import, export
 * and delete as one-line rows (title over its line, ›), each opening its sheet. Motion: the card appears with the
 * screen's stagger; a changed line cross-fades; rows press like every row.
 */
@Composable
internal fun MoneyMoreCard(rows: List<MoneyMoreRow>, modifier: Modifier = Modifier, onOpen: (MoneyMoreKind) -> Unit) {
    val reduced = Meka.reducedMotion
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.l)).lightCardEdge(RoundedCornerShape(MekaRadius.l)).background(Meka.colors.surface)
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs).testTag("money-more-card"),
    ) {
        for (r in rows) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(MekaRadius.m))
                    .clickable(role = Role.Button) { onOpen(r.kind) }
                    .semantics(mergeDescendants = true) { contentDescription = r.spoken }
                    .padding(vertical = MekaSpace.xs).testTag("money-more-${r.kind.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(r.title, style = MekaType.body, color = Meka.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Crossfade(r.line, animationSpec = MekaMotion.appear(reduced), label = "money-more-line-${r.kind}") { l ->
                        Text(moneyShown(l), style = MekaType.caption, color = when {
                            !r.lit -> Meka.colors.textSecondary
                            MoneyAccountsGold.moreIsWarning(r) -> accountsWarning(true)
                            else -> Meka.colors.textPrimary
                        }, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { litGold = r.lit && MoneyAccountsGold.WARNING_IS_GOLD })
                    }
                }
                Text("›", style = MekaType.body, color = Meka.colors.textTertiary)
            }
        }
    }
}

/**
 * Import, export and delete's sheet: IMPORT A STATEMENT (the account's name and Choose file), EXPORT (all payments as a
 * CSV to save) and Delete all money data, which asks first. The file picker and the save sheet are the caller's.
 *
 * One gold thing (week 8, A15, core [MoneyDataGold]): Import once the account is named, else the sheet's Done; the two
 * blend over as he types.
 */
@Composable
internal fun MoneyDataDetails(
    account: String, busy: Boolean, canDelete: Boolean, connectLater: Boolean,
    onAccount: (String) -> Unit, onPick: () -> Unit, onExport: () -> Unit, onDeleteAll: () -> Unit,
) {
    val reduced = Meka.reducedMotion
    var asking by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        Text(MoneyAccountList.IMPORT_HEAD.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary)
        Text(moneyShown(MoneyAccountList.IMPORT_ROW_SUB), style = MekaType.caption, color = Meka.colors.textSecondary)
        // The keyboard's Done keeps the name: it used to clear it, so Import then asked for the name again.
        Field(MoneyRules.ACCOUNT_HINT, value = account, onValue = onAccount, keep = true) { onAccount(it) }
        val leads = MoneyDataGold.importIsGold(account, busy)
        val importInk by animateColorAsState(if (busy) Meka.colors.textSecondary else spendInk(leads), MekaMotion.appear(reduced), label = "money-import-ink")
        Text(if (busy) "Reading the file…" else MoneyRules.IMPORT, style = MekaType.itemMeta, color = importInk,
            modifier = Modifier.semantics { litGold = leads }.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, enabled = !busy, onClick = onPick)
                .minTouch().padding(vertical = MekaSpace.xs).testTag("money-import-file"))
        if (connectLater) Text(moneyShown(MoneyRules.CONNECT_LATER), style = MekaType.caption, color = Meka.colors.textTertiary)
        Text("EXPORT", style = MekaType.sectionLabel, color = Meka.colors.textTertiary, modifier = Modifier.padding(top = MekaSpace.m))
        Text(moneyShown(MoneyMore.EXPORT_LINE), style = MekaType.caption, color = Meka.colors.textSecondary)
        Text(MoneyMore.EXPORT, style = MekaType.itemMeta, color = spendInk(MoneyDataGold.EXPORT_IS_GOLD),
            modifier = Modifier.semantics { litGold = MoneyDataGold.EXPORT_IS_GOLD }.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onExport)
                .minTouch().padding(vertical = MekaSpace.xs).testTag("money-export-all"))
        if (canDelete) AnimatedContent(
            asking, label = "money-delete-all", modifier = Modifier.padding(top = MekaSpace.m),
            transitionSpec = { fadeIn(MekaMotion.expand(reduced)) togetherWith fadeOut(MekaMotion.expand(reduced)) using SizeTransform(clip = false) },
        ) { ask ->
            // Walk-through A26: it reads as a button that deletes (the critical red), not a line of plain text.
            if (!ask) Text(MoneyRules.DELETE_ALL, style = MekaType.itemMeta, color = Meka.colors.critical,
                modifier = Modifier.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button) { asking = true }
                    .minTouch().padding(vertical = MekaSpace.xs).testTag("money-delete-all"))
            else Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                Text(MoneyRules.DELETE_ASK, style = MekaType.body, color = Meka.colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.m)) {
                    Text("Delete", style = MekaType.itemMeta, color = if (MoneyDataGold.DELETE_IS_GOLD) Meka.colors.accent else Meka.colors.critical,
                        modifier = Modifier.semantics { litGold = MoneyDataGold.DELETE_IS_GOLD }.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button) { asking = false; onDeleteAll() }
                            .minTouch().padding(MekaSpace.xs).testTag("money-delete-all-yes"))
                    Text(MoneyAccountList.CANCEL, style = MekaType.itemMeta, color = Meka.colors.textSecondary,
                        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button) { asking = false }
                            .minTouch().padding(MekaSpace.xs))
                }
            }
        }
    }
}

/**
 * An account's sheet (inside `MoneyDetailSheet`): the bank's own name and what's in it, BALANCE (its figure and line, a
 * field to type it where that makes sense), It's a card and Side hustle account as pills, Import a statement into it, and
 * Remove account, which asks first ("Remove HSBC current and its 120 transactions?"). One gold thing (week 8, A15, core
 * [MoneyAccountsGold]): the sheet's Done.
 */
@Composable
internal fun MoneyAccountDetails(
    a: MoneyAccountSheet, busy: Boolean,
    onBalance: (String) -> Unit, onCard: (Boolean) -> Unit, onSideHustle: (Boolean) -> Unit,
    onImport: () -> Unit, onRemove: () -> Unit, onRename: (String) -> Unit = {},
) {
    val reduced = Meka.reducedMotion
    var asking by rememberSaveable(a.id) { mutableStateOf(false) }
    var balance by rememberSaveable(a.id) { mutableStateOf("") }
    var name by rememberSaveable(a.id) { mutableStateOf(a.nick ?: a.title) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        a.fullName?.let { Text(it, style = MekaType.caption, color = Meka.colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        // Walk-through 2026-11-22, A22: the line breaks at a dot, never ending one on it ("20 Oct 2026 · / imported Wed 21 Oct").
        os.meka.android.designsystem.DotListText(a.line, style = MekaType.caption, color = Meka.colors.textSecondary,
            modifier = Modifier.testTag("money-account-line"), glue = ::moneyShown)
        // Accounts' rest: Name — type what to call it and press Done on the keyboard; clear it for its own name.
        Text(MoneyAccountNames.RENAME.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary, modifier = Modifier.padding(top = MekaSpace.xs))
        Field(MoneyAccountNames.RENAME_HINT, modifier = Modifier.testTag("money-account-name"), value = name,
            onValue = { name = it.take(MoneyAccountNames.NICK_MAX) }, description = "${MoneyAccountNames.RENAME} of ${a.title}") { onRename(it) }
        Text(MoneyAccountList.BALANCE, style = MekaType.sectionLabel, color = Meka.colors.textTertiary, modifier = Modifier.padding(top = MekaSpace.xs))
        Crossfade(a.amount ?: MoneyAccountList.ADD_BALANCE, animationSpec = MekaMotion.appear(reduced), label = "money-account-sheet-amount") { t ->
            Text(t, style = if (a.amount != null) MekaType.nowTitle else MekaType.body,
                color = if (a.amount != null) Meka.colors.textPrimary else Meka.colors.textSecondary, modifier = Modifier.testTag("money-account-amount"))
        }
        a.balanceLine?.let { Text(moneyShown(it), style = MekaType.caption, color = Meka.colors.textSecondary) }
        if (a.canType) Field(MoneyWorth.BALANCE_HINT, modifier = Modifier.testTag("money-account-balance"), value = balance,
            onValue = { balance = it }, description = "${MoneyWorth.BALANCE_HINT} for ${a.title}") { balance = ""; onBalance(it) }
        Column(Modifier.padding(top = MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            MoneySwitchRow(MoneyAccountList.CARD_SWITCH, MoneyAccountList.CARD_SWITCH_LINE, a.card, "money-account-card") { onCard(!a.card) }
            a.sideHustle?.let { on -> MoneySwitchRow(MoneyBusiness.SWITCH, MoneyAccountList.SIDE_HUSTLE_LINE, on, "money-account-side") { onSideHustle(!on) } }
        }
        Text(if (busy) "Reading the file…" else MoneyAccountList.IMPORT, style = MekaType.itemMeta,
            color = if (busy) Meka.colors.textSecondary else spendInk(MoneyAccountsGold.LINK_IS_GOLD),
            modifier = Modifier.semantics { litGold = MoneyAccountsGold.LINK_IS_GOLD }.padding(top = MekaSpace.xs).clip(RoundedCornerShape(MekaRadius.m))
                .clickable(role = Role.Button, enabled = !busy, onClick = onImport).minTouch().padding(vertical = MekaSpace.xs)
                .testTag("money-account-import"))
        AnimatedContent(
            asking, label = "money-account-remove",
            transitionSpec = { fadeIn(MekaMotion.expand(reduced)) togetherWith fadeOut(MekaMotion.expand(reduced)) using SizeTransform(clip = false) },
        ) { ask ->
            if (!ask) Text(MoneyAccountList.REMOVE, style = MekaType.itemMeta, color = Meka.colors.textSecondary,
                modifier = Modifier.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button) { asking = true }
                    .minTouch().padding(vertical = MekaSpace.xs).testTag("money-account-remove"))
            else Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                Text(a.removeAsk, style = MekaType.body, color = Meka.colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.m)) {
                    Text(MoneyAccountList.REMOVE_YES, style = MekaType.itemMeta, color = if (MoneyAccountsGold.REMOVE_IS_GOLD) Meka.colors.accent else Meka.colors.critical,
                        modifier = Modifier.semantics { litGold = MoneyAccountsGold.REMOVE_IS_GOLD }.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button) { asking = false; onRemove() }
                            .minTouch().padding(MekaSpace.xs).testTag("money-account-remove-yes"))
                    Text(MoneyAccountList.CANCEL, style = MekaType.itemMeta, color = Meka.colors.textSecondary,
                        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button) { asking = false }
                            .minTouch().padding(MekaSpace.xs))
                }
            }
        }
    }
}

/** A switch as a row: the label over its line, and an On pill on the raised fill ringed in the strong ink (a tick haptic is the caller's). */
@Composable
internal fun MoneySwitchRow(label: String, line: String, on: Boolean, tag: String, onClick: () -> Unit) {
    Row(
        // Walk-through A12 (2026-11-22): a 16 dp rounded clip sat right on the words, so the wrapped line's first
        // letter was cut ("on Bills", "hustle's tax year"); the tap's highlight now bleeds past them (wordsTap).
        Modifier.fillMaxWidth().wordsTap(role = Role.Switch, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "$label. $line"; stateDescription = if (on) "On" else "Off" }
            .minTouch().padding(vertical = MekaSpace.xxs).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MekaType.body, color = Meka.colors.textPrimary)
            Text(moneyShown(line), style = MekaType.caption, color = Meka.colors.textSecondary)
        }
        MoneyChip(if (on) "On" else "Off", on = on, tag = "$tag-pill", description = "$label, ${if (on) "on" else "off"}", gold = MoneyAccountsGold.SWITCH_IS_GOLD, onClick = onClick)
    }
}

/** Accounts (week 8, A15, [MoneyAccountsGold]): a line that needs him in Money's amber, never gold; else the quiet grey. */
@Composable
internal fun accountsWarning(lit: Boolean) =
    when { !lit -> Meka.colors.textSecondary; MoneyAccountsGold.WARNING_IS_GOLD -> Meka.colors.accent; else -> Meka.colors.money3 }

/** An amount on Accounts: owed in Money's amber, anything else in the strong ink. */
@Composable
internal fun owedInk(owes: Boolean) =
    when { !owes -> Meka.colors.textPrimary; MoneyAccountsGold.OWED_IS_GOLD -> Meka.colors.accent; else -> Meka.colors.money3 }
