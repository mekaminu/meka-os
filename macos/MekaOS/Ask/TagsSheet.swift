@preconcurrency import MekaKit
import SwiftUI

/// A tag's colour on this theme (the core's `TagColour` holds both, each 4.5:1 on its surface).
extension TagColour {
    func ink(dark: Bool) -> Color {
        let v = dark ? self.dark : self.light
        return Color(red: Double((v >> 16) & 0xFF) / 255, green: Double((v >> 8) & 0xFF) / 255, blue: Double(v & 0xFF) / 255)
    }
}

/// Ask → Settings → Tags on the Mac (coloured tags on tasks, slice 6; Meka 2027-01-01 10:46), like the Fold's TagsPane:
/// his tags in his order in one card, each a colour dot and its name; a click opens the tag in place (its name to edit,
/// the eight colours, Move up / Move down and Delete, with Undo on the bar); New tag at the foot adds one with the next
/// free colour. The core's `TaskTagRules` keep the words and the checks (an empty or taken name, the most there can be).
/// Only Strings, an Int and a `TagColour` cross to the core.
///
/// Motion: the sheet scale-fades (system); the header, card, field and foot stagger in; a tag's editor unfolds on the
/// expand spring; a recolour blends the dot; the refusal line fades. Reduce Motion: cross-fades.
struct TagsSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @Environment(\.colorScheme) private var scheme
    let palette: MekaPalette
    @State private var infoOpen = false
    @State private var open: String?
    @State private var said: String?
    @State private var newName = ""
    @State private var newSaid: String?

    private var rules: TaskTagRules { TaskTagRules.shared }

    var body: some View {
        let tags = model.taskTags
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            LifePageHeader(title: rules.SETTINGS_TITLE, info: rules.INTRO, palette: palette, infoOpen: $infoOpen, showsAdd: false) {}
                .staggeredAppear(0)
            VStack(alignment: .leading, spacing: 0) {
                ForEach(Array(tags.enumerated()), id: \.element.id) { i, tag in
                    row(tag, index: i, count: tags.count)
                    if open == tag.id {
                        editor(tag, index: i, count: tags.count)
                            .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
                    }
                    if i < tags.count - 1 { Divider() }
                }
            }
            .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xxs)
            .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
            .lightCardEdge(palette)
            .animation(MekaMotion.expand(reduced: reduceMotion), value: open)
            .animation(MekaMotion.replan(reduced: reduceMotion), value: tags.map(\.id))
            .staggeredAppear(1)
            newTag(full: tags.count >= Int(rules.MAX_TAGS))
                .padding(.top, MekaSpace.xs)
                .staggeredAppear(2)
            Text(rules.ONE_PER_TASK).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                .staggeredAppear(3)
            EventUndoBar(palette: palette)
            HStack {
                Spacer()
                Button("Done") { dismiss() }.keyboardShortcut(.defaultAction)
            }
            .padding(.top, MekaSpace.m)
        }
        .padding(MekaSpace.l)
        .frame(width: 480)
        .background(palette.surface)
    }

    /// A tag's row: its dot and name; the whole row opens and closes its editor.
    private func row(_ tag: TaskTag, index: Int, count: Int) -> some View {
        Button {
            MekaHaptics.tick()
            said = nil
            open = open == tag.id ? nil : tag.id
        } label: {
            HStack(spacing: MekaSpace.xs) {
                Circle().fill(tag.colour.ink(dark: scheme == .dark))
                    .frame(width: MekaSpace.xs + MekaSpace.xxs, height: MekaSpace.xs + MekaSpace.xxs)
                    .animation(MekaMotion.appear(reduced: reduceMotion), value: tag.colour)
                Text(tag.name).font(MekaType.body).foregroundStyle(palette.textPrimary).lineLimit(1)
                Spacer()
                Image(systemName: "chevron.right").font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    .rotationEffect(.degrees(open == tag.id ? 90 : 0))
                    .accessibilityHidden(true)
            }
            .padding(.vertical, MekaSpace.xs)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(rules.spoken(tag: tag, index: Int32(index), count: Int32(count)))
        .accessibilityAddTraits(open == tag.id ? .isSelected : AccessibilityTraits())
    }

    /// An open tag: its name (saved on Return or on leaving the field), the eight colours, the moves and Delete.
    private func editor(_ tag: TaskTag, index: Int, count: Int) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            TagNameField(tag: tag, palette: palette) { name in
                Task {
                    let why = await model.renameTaskTag(tag.id, name)
                    withAnimation(MekaMotion.appear(reduced: reduceMotion)) { said = why }
                }
            }
            if let said {
                Text(said).font(MekaType.caption).foregroundStyle(palette.textSecondary).transition(.opacity)
            }
            Text(rules.COLOUR.uppercased()).font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
                .foregroundStyle(palette.textTertiary)
            HStack(spacing: MekaSpace.xs) {
                ForEach(rules.COLOURS, id: \.self) { c in
                    let lit = c == tag.colour
                    Button {
                        if !lit { model.recolourTaskTag(tag.id, c) }
                    } label: {
                        Circle().fill(c.ink(dark: scheme == .dark))
                            .frame(width: MekaSpace.l, height: MekaSpace.l)
                            .padding(MekaSpace.xxs)
                            .overlay(Circle().stroke(lit ? palette.textPrimary : Color.clear, lineWidth: 2))
                            .contentShape(Circle())
                    }
                    .buttonStyle(MekaPressStyle())
                    .accessibilityLabel(c.label)
                    .accessibilityAddTraits(lit ? .isSelected : AccessibilityTraits())
                }
            }
            HStack(spacing: MekaSpace.xs) {
                if index > 0 {
                    Button(rules.MOVE_UP) { model.moveTaskTag(tag.id, from: index, by: -1) }
                        .mekaSlimPill(palette.textPrimary, fill: palette.surface)
                }
                if index < count - 1 {
                    Button(rules.MOVE_DOWN) { model.moveTaskTag(tag.id, from: index, by: 1) }
                        .mekaSlimPill(palette.textPrimary, fill: palette.surface)
                }
                Spacer()
                Button(rules.DELETE) {
                    open = nil
                    model.removeTaskTag(tag.id)
                }
                .mekaSlimPill(palette.textPrimary, fill: palette.surface)
                .accessibilityLabel("\(rules.DELETE) the \(tag.name) tag")
            }
        }
        .padding(.bottom, MekaSpace.xs)
    }

    /// The foot's New tag field and its Add pill (Return adds too); why it didn't take fades in under it.
    private func newTag(full: Bool) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            HStack(spacing: MekaSpace.xs) {
                TextField(rules.NEW_TAG, text: $newName)
                    .textFieldStyle(.plain)
                    .font(MekaType.body)
                    .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                    .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
                    .onSubmit { add() }
                    .onChange(of: newName) { _, v in
                        if v.count > Int(rules.MAX_NAME) { newName = String(v.prefix(Int(rules.MAX_NAME))) }
                        if newSaid != nil { withAnimation(MekaMotion.appear(reduced: reduceMotion)) { newSaid = nil } }
                    }
                    .disabled(full)
                Button(rules.ADD) { add() }
                    .mekaSlimPill(palette.onAccent, fill: palette.accent)
                    .disabled(full || rules.cleanName(name: newName) == nil)
            }
            if let line = full ? rules.LIST_FULL : newSaid {
                Text(line).font(MekaType.caption).foregroundStyle(palette.textSecondary).transition(.opacity)
            }
        }
    }

    private func add() {
        let name = newName
        Task {
            let why = await model.addTaskTag(name)
            withAnimation(MekaMotion.appear(reduced: reduceMotion)) {
                newSaid = why
                if why == nil { newName = "" }
            }
        }
    }
}

/// A tag's name field: saved on Return and on leaving the field (only when it changed); the saved name comes back if
/// the field is left empty.
private struct TagNameField: View {
    let tag: TaskTag
    let palette: MekaPalette
    let save: (String) -> Void
    @State private var name = ""
    @FocusState private var focused: Bool

    var body: some View {
        TextField("Name of the \(tag.name) tag", text: $name)
            .textFieldStyle(.plain)
            .font(MekaType.body)
            .foregroundStyle(palette.textPrimary)
            .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
            .background(palette.surface, in: RoundedRectangle(cornerRadius: MekaRadius.m))
            .focused($focused)
            .onAppear { name = tag.name }
            .onChange(of: tag.name) { _, v in if !focused { name = v } }
            .onChange(of: name) { _, v in if v.count > Int(TaskTagRules.shared.MAX_NAME) { name = String(v.prefix(Int(TaskTagRules.shared.MAX_NAME))) } }
            .onSubmit { commit() }
            .onChange(of: focused) { _, f in if !f { commit() } }
            .accessibilityLabel("Name of the \(tag.name) tag")
    }

    private func commit() {
        if TaskTagRules.shared.cleanName(name: name) == nil { name = tag.name; return }
        if name != tag.name { save(name) }
    }
}

/// The task detail's Tag row (slice 6, as the Fold's): the task's tag with its dot, opening a menu of "No tag" and his
/// tags; a pick says what changed on the undo bar.
struct TagMenu: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.colorScheme) private var scheme
    let task: MekaTask
    let palette: MekaPalette

    var body: some View {
        let rules = TaskTagRules.shared
        let pill = model.tagPill(task)
        Menu {
            Button {
                if pill != nil { model.setTaskTag(task.id, nil) }
            } label: {
                if pill == nil { Label(rules.NO_TAG, systemImage: "checkmark") } else { Text(rules.NO_TAG) }
            }
            ForEach(model.taskTags, id: \.id) { t in
                Button {
                    if t.id != pill?.tagId { model.setTaskTag(task.id, t.id) }
                } label: {
                    if t.id == pill?.tagId { Label(t.name, systemImage: "checkmark") } else { Text(t.name) }
                }
            }
        } label: {
            HStack(spacing: MekaSpace.xs) {
                Text(rules.ROW_TITLE).font(MekaType.itemTitle).foregroundStyle(palette.textPrimary)
                Spacer()
                if let pill {
                    Circle().fill(pill.colour.ink(dark: scheme == .dark))
                        .frame(width: MekaSpace.xs, height: MekaSpace.xs)
                        .accessibilityHidden(true)
                }
                Text(pill?.name ?? rules.NO_TAG).font(MekaType.itemMeta)
                    .foregroundStyle(pill == nil ? palette.textSecondary : palette.textPrimary)
                    .contentTransition(.opacity)
            }
        }
        .menuStyle(.borderlessButton)
        .menuIndicator(.hidden)
        .help(rules.ONE_PER_TASK)
        .padding(.top, MekaSpace.m)
    }
}
