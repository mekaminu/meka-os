package os.meka.android.ask

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import os.meka.android.calendar.EventUndo
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.TouchPill
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.minTouchInPlace
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.sharedTitleInPane
import os.meka.android.shell.MoreItem
import os.meka.android.shell.SharedMotion
import os.meka.core.domain.TagColour
import os.meka.core.domain.TaskTag
import os.meka.core.domain.TaskTagRules
import os.meka.core.facade.MekaCore

/** The pane, a tag's row and its editor, the colour swatches and the New tag field (screen tests). */
const val TAGS_PANE_TAG = "tags-pane"
fun tagRowTag(id: String): String = "tag-row-$id"
const val TAG_EDITOR_TAG = "tag-editor"
fun tagSwatchTag(c: TagColour): String = "tag-swatch-${c.name.lowercase()}"
const val TAG_NEW_FIELD_TAG = "tag-new-field"

/** A tag's colour on this theme (the core's [TagColour] holds both, each 4.5:1 on its surface). */
@Composable
fun tagInk(c: TagColour): Color = Color(0xFF000000 or (if (Meka.theme.isDark) c.dark else c.light))

/** A tag's 10 dp dot ([size] to change it). */
@Composable
fun TagDot(c: TagColour, size: androidx.compose.ui.unit.Dp = 10.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(tagInk(c)))
}

/**
 * Ask → Settings → Tags (coloured tags on tasks, slice 2, Meka 2027-01-01 10:46): his tags in his order in one card, each
 * a colour dot and its name; a tap opens the tag in place (its name to edit, the eight colours, Move up / Move down and
 * Delete, with Undo on Ask's bar); New tag at the foot adds one with the next free colour. The core's [TaskTagRules]
 * keep the words and the checks (an empty or taken name, the most there can be), the same as the Mac's.
 *
 * Motion: the pane springs up (MekaPane) with the row's title travelling in; rows stagger in 40 ms apart; a tag's
 * editor unfolds on the expand spring and a recolour blends the dot (appear); reduced motion: cross-fades.
 */
@Composable
fun TagsPane(core: MekaCore, undo: EventUndo?, onClose: () -> Unit) {
    val haptics = rememberMekaHaptics()
    val scope = rememberCoroutineScope()
    val tags by core.taskTags.collectAsState()
    var infoOpen by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var said by remember { mutableStateOf<String?>(null) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(MekaSpace.gutter).testTag(TAGS_PANE_TAG),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Text("Close", style = MekaType.itemMeta, color = Meka.colors.textPrimary,
            modifier = Modifier.clickable(role = Role.Button) { onClose() }.minTouch())
        LifePageHeader(
            MoreItem.TAGS.label, TaskTagRules.INTRO, infoOpen,
            titleModifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(MoreItem.TAGS)).appear(rememberAppearance(0)),
            onInfo = { haptics.tick(); infoOpen = !infoOpen }, onAdd = null,
        )
        val shape = RoundedCornerShape(MekaRadius.l)
        Column(
            Modifier.fillMaxWidth().clip(shape).background(Meka.colors.surface).lightCardEdge(shape)
                .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xxs).appear(rememberAppearance(1)),
        ) {
            tags.forEachIndexed { i, tag ->
                TagRow(tag, i, tags.size, open == tag.id, onTap = { haptics.tick(); open = if (open == tag.id) null else tag.id; said = null })
                AnimatedVisibility(
                    open == tag.id,
                    enter = expandVertically(MekaMotion.expand(Meka.reducedMotion)) + fadeIn(MekaMotion.appear(Meka.reducedMotion)),
                    exit = shrinkVertically(MekaMotion.expand(Meka.reducedMotion)) + fadeOut(MekaMotion.appear(Meka.reducedMotion)),
                ) {
                    TagEditor(
                        tag, first = i == 0, last = i == tags.lastIndex, said = said,
                        onRename = { name ->
                            scope.launch {
                                val ok = runCatching { core.renameTaskTag(tag.id, name) }.getOrDefault(false)
                                said = if (ok || TaskTagRules.cleanName(name) == null) null else TaskTagRules.NAME_TAKEN
                            }
                        },
                        onColour = { c -> haptics.tick(); scope.launch { runCatching { core.recolourTaskTag(tag.id, c) } } },
                        onMove = { by -> haptics.tick(); scope.launch { runCatching { core.moveTaskTag(tag.id, i + by) } } },
                        onDelete = {
                            haptics.tick()
                            open = null
                            scope.launch {
                                val line = runCatching { core.removeTaskTag(tag.id) }.getOrNull() ?: return@launch
                                undo?.show(line) { core.restoreTaskTag(tag.id) }
                            }
                        },
                    )
                }
            }
        }
        NewTagField(
            Modifier.appear(rememberAppearance(2)),
            full = tags.size >= TaskTagRules.MAX_TAGS,
        ) { name, done ->
            scope.launch {
                val id = runCatching { core.addTaskTag(name, null) }.getOrNull()
                done(
                    when {
                        id != null -> null
                        tags.size >= TaskTagRules.MAX_TAGS -> TaskTagRules.LIST_FULL
                        TaskTagRules.cleanName(name) == null -> null
                        else -> TaskTagRules.NAME_TAKEN
                    },
                )
            }
        }
        Text(TaskTagRules.ONE_PER_TASK, style = MekaType.caption, color = Meka.colors.textTertiary,
            modifier = Modifier.padding(top = MekaSpace.xs).appear(rememberAppearance(3)))
    }
}

@Composable
private fun TagRow(tag: TaskTag, index: Int, count: Int, open: Boolean, onTap: () -> Unit) {
    Row(
        // The whole row is the tap, at least 48 dp high (its words centred in it).
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap).testTag(tagRowTag(tag.id))
            .semantics(mergeDescendants = true) { contentDescription = TaskTagRules.spoken(tag, index, count); selected = open }
            .heightIn(min = MekaSpace.touch).padding(vertical = MekaSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink by animateColorAsState(tagInk(tag.colour), MekaMotion.appear(Meka.reducedMotion), label = "tag-dot")
        Box(Modifier.size(12.dp).clip(CircleShape).background(ink))
        Spacer(Modifier.width(MekaSpace.xs))
        Text(tag.name, style = MekaType.body, color = Meka.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f))
        Text("›", style = MekaType.body, color = Meka.colors.textTertiary)
    }
}

@Composable
private fun TagEditor(
    tag: TaskTag, first: Boolean, last: Boolean, said: String?,
    onRename: (String) -> Unit, onColour: (TagColour) -> Unit, onMove: (Int) -> Unit, onDelete: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().testTag(TAG_EDITOR_TAG).padding(bottom = MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        var name by remember(tag.id, tag.name) { mutableStateOf(tag.name) }
        var hadFocus by remember { mutableStateOf(false) }
        val fieldShape = RoundedCornerShape(MekaRadius.m)
        BasicTextField(
            value = name,
            onValueChange = { name = it.take(TaskTagRules.MAX_NAME) },
            singleLine = true,
            textStyle = MekaType.body.copy(color = Meka.colors.textPrimary),
            cursorBrush = SolidColor(Meka.colors.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onRename(name) }),
            // The whole 48 dp field is the tap; its words sit 16 dp in (the padding is the decoration's, not the field's).
            modifier = Modifier.fillMaxWidth().heightIn(min = MekaSpace.touch).clip(fieldShape).background(Meka.colors.surfaceRaised)
                .semantics { contentDescription = "Name of the ${tag.name} tag" }
                // A rename saves itself on leaving the field, as well as on Done.
                .onFocusChanged { f -> if (f.isFocused) hadFocus = true else if (hadFocus) { hadFocus = false; if (name != tag.name) onRename(name) } },
            decorationBox = { inner ->
                Box(Modifier.padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs), contentAlignment = Alignment.CenterStart) { inner() }
            },
        )
        said?.let { Text(it, style = MekaType.caption, color = Meka.colors.textSecondary) }
        Text(TaskTagRules.COLOUR.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary)
        // Two rows of four, so every colour is in view on the folded phone.
        TagColour.entries.chunked(4).forEach { four -> Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
            four.forEach { c ->
                val lit = c == tag.colour
                Box(
                    Modifier.size(MekaSpace.touch).clip(CircleShape).clickable(role = Role.Button) { if (!lit) onColour(c) }
                        .testTag(tagSwatchTag(c)).semantics { contentDescription = c.label; selected = lit },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(32.dp).then(if (lit) Modifier.border(2.dp, Meka.colors.textPrimary, CircleShape) else Modifier)
                            .padding(if (lit) 5.dp else 3.dp).clip(CircleShape).background(tagInk(c)),
                    )
                }
            }
        } }
        Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalAlignment = Alignment.CenterVertically) {
            if (!first) TouchPill(TaskTagRules.MOVE_UP, Meka.colors.surfaceRaised, Meka.colors.textPrimary, style = MekaType.caption) { onMove(-1) }
            if (!last) TouchPill(TaskTagRules.MOVE_DOWN, Meka.colors.surfaceRaised, Meka.colors.textPrimary, style = MekaType.caption) { onMove(1) }
            Spacer(Modifier.weight(1f))
            TouchPill(TaskTagRules.DELETE, Meka.colors.surfaceRaised, Meka.colors.textPrimary, style = MekaType.caption,
                spoken = "${TaskTagRules.DELETE} the ${tag.name} tag") { onDelete() }
        }
    }
}

/** The foot's New tag field and its Add pill; [onAdd] reports back the line to show (null: added, or nothing to add). */
@Composable
private fun NewTagField(modifier: Modifier, full: Boolean, onAdd: (String, (String?) -> Unit) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var said by remember { mutableStateOf<String?>(null) }
    val add = {
        if (text.isNotBlank()) onAdd(text) { line -> said = line; if (line == null) text = "" }
    }
    Column(modifier.fillMaxWidth().padding(top = MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
        val shape = RoundedCornerShape(MekaRadius.pill)
        Row(
            Modifier.fillMaxWidth().clip(shape).background(Meka.colors.surfaceRaised).padding(start = MekaSpace.l, end = MekaSpace.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f).padding(vertical = MekaSpace.xs)) {
                if (text.isEmpty()) Text(TaskTagRules.NEW_TAG, style = MekaType.body, color = Meka.colors.textTertiary)
                BasicTextField(
                    value = text,
                    onValueChange = { text = it.take(TaskTagRules.MAX_NAME); said = null },
                    enabled = !full,
                    singleLine = true,
                    textStyle = MekaType.body.copy(color = Meka.colors.textPrimary),
                    cursorBrush = SolidColor(Meka.colors.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { add() }),
                    modifier = Modifier.fillMaxWidth().minTouchInPlace().testTag(TAG_NEW_FIELD_TAG)
                        .semantics { contentDescription = TaskTagRules.NEW_TAG },
                )
            }
            if (text.isNotBlank()) {
                TouchPill(TaskTagRules.ADD, Meka.colors.accent, Meka.colors.onAccent, spoken = "${TaskTagRules.ADD} ${text.trim()}") { add() }
            }
        }
        val line = if (full) TaskTagRules.LIST_FULL else said
        line?.let { Text(it, style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.padding(start = MekaSpace.l)) }
    }
}
