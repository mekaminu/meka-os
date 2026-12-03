package os.meka.android.ask

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.sharedTitleInPane
import os.meka.android.shell.MoreItem
import os.meka.android.shell.SharedMotion
import os.meka.android.shell.ShellNav
import os.meka.core.domain.AiStatusView
import os.meka.core.domain.AskHubRules
import os.meka.core.facade.MekaCore

/** The pane's own list, for the hand tests' bounded scrolls (quality gate (3)). */
const val SETTINGS_LIST_TAG = "settings-list"

/**
 * Every setting on its own page, in the Ask hub's four boxes (all open here; Ask's Settings tab draws the same boxes
 * with only the ones he opened). Formerly Ask → Settings (Fold review 2026-10-12, item 7). Work mode, Protected time,
 * Notifications, Appearance (unfolds in place), MEKA's voice, Talk, Calendars, Family and Watch (once connected), What
 * MEKA may do, MEKA's AI (whether it's on and the month's spend, moved here from under Ask's field), Activity, Setup,
 * Health, Vault and Your data. Each row opens its pane over this one, and back drops to here.
 *
 * Motion: the pane springs up (MekaPane) with the Settings row's title travelling in; rows stagger in 40 ms apart;
 * each row's label travels into the pane it opens; lines cross-fade and lit ones blend to the accent. Reduced motion:
 * cross-fades.
 */
@Composable
fun SettingsPane(
    core: MekaCore, connected: Boolean, pane: MoreItem?, onClose: () -> Unit, open: (MoreItem) -> Unit,
    appearanceOpen: Boolean, toggleAppearance: () -> Unit, openTopics: () -> Unit, playOpening: () -> Unit,
) {
    var boxes by remember { mutableStateOf(AskHubRules.BOXES.toSet()) }
    var ai by remember { mutableStateOf<AiStatusView?>(null) }
    LaunchedEffect(Unit) { ai = runCatching { core.aiStatus() }.getOrNull() }
    LazyColumn(
        Modifier.fillMaxSize().testTag(SETTINGS_LIST_TAG),
        contentPadding = PaddingValues(MekaSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        item(key = "close") { SettingsClose(onClose) }
        item(key = "title") { SettingsTitle() }
        // The Ask hub's four boxes, all open here (this pane is every setting at once).
        settingsBoxes(connected, boxes, { boxes = AskHubRules.toggle(boxes, it) }, firstStep = 1) { item ->
            SettingRow(item, core, ai, pane, appearanceOpen, toggleAppearance, openTopics = openTopics, playOpening = playOpening, open = open)
        }
    }
}

/**
 * The Settings page's way back and title, shared with the screen tests (found and fixing week 6, A18, g5a 2: Navilife's
 * AI was shot as a bare Obi box with no title or Close, so it read as a page without a way back; it is shot under
 * these, as the page draws it).
 */
@Composable
internal fun SettingsClose(onClose: () -> Unit) {
    Text("Close", style = MekaType.itemMeta, color = Meka.colors.accent,
        modifier = Modifier.clickable(role = Role.Button) { onClose() }.minTouch())
}

@Composable
internal fun SettingsTitle() {
    Text(MoreItem.SETTINGS.label, style = MekaType.greeting, color = Meka.colors.textPrimary,
        modifier = Modifier.padding(bottom = MekaSpace.xs).sharedTitleInPane(SharedMotion.paneKey(MoreItem.SETTINGS))
            .appear(rememberAppearance(0)))
}
