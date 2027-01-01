import AppKit
@preconcurrency import MekaKit
import SwiftUI

/// The Day list on the Mac (approved 2026-11-08, `docs/design/day-list/Main.dc.html`; slice 1b): one sheet for one day
/// where a long list of tasks goes in fast. From Today's "Day list ›" and ⌘N. The day and date, Times on/off and the
/// day's total; the done bar (the strong ink, week 9 A15) with "2 of 5 done · ends about 11:15"; slim rows (tick · time · title · area · length); an
/// add field that keeps focus — Return adds the line and clears it for the next ("30m", "9:00", "#work" read from the
/// text) — with Paste a list (⇧⌘V) and Fit times under it. Clicking a row opens its options in place: Length, Area,
/// Move to, Edit… (the task's full detail) and Done. The same tasks as the Week board and the Fold.
///
/// Motion: sections stagger in; a new row arrives with the list's item motion and the rest glide; the bar fills on the
/// appear spring; the line under the field cross-fades; the options and the detail push in. Reduce Motion: cross-fades.
struct DayListSheet: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    @AppStorage("dayList.timesOn") private var timesOn = true
    @State private var draft = ""
    /// Say them: Dictation is listening into the field; Return adds what was said as tasks.
    @State private var saying = false
    @State private var openID: String?
    @State private var editingID: String?
    @FocusState private var fieldFocused: Bool
    @State private var dropOver: String?
    /// The rows' own height, so a short day's sheet ends just under its hint (week 9 A10, g07 15: no band over the add field).
    @State private var listContentHeight: CGFloat = 0
    /// Coloured tags, slice 7 (the Mac): the filter row's lit tag; nil is All.
    @State private var tagPick: String?

    var body: some View {
        // Reading his tags here redraws the rows' pills when one is renamed or recoloured.
        let _ = model.taskTags
        let v = model.dayList(timesOn: timesOn)
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            if let id = editingID, let task = model.board?.dayOf(taskId: id)?.cards.first(where: { $0.id == id })?.task {
                // Week 9 A15 (g07 10): the back link is the strong ink; + is the Day list's one gold.
                Button("‹ Day list") { editingID = nil }
                    .buttonStyle(MekaPressStyle()).font(MekaType.itemMeta)
                    .foregroundStyle(DayListGold.shared.CLOSE_IS_GOLD ? palette.accent : palette.textPrimary)
                    .keyboardShortcut(.cancelAction)
                DetailView(task: task, palette: palette)
                    .frame(height: 480)
                    .transition(reduceMotion ? AnyTransition.opacity : AnyTransition.push(from: .trailing).combined(with: .opacity))
            } else if let v {
                list(v)
                    .transition(reduceMotion ? AnyTransition.opacity : AnyTransition.push(from: .leading).combined(with: .opacity))
            } else {
                Text("This day isn't on the board any more.").font(MekaType.itemMeta).foregroundStyle(palette.textTertiary)
            }
            HStack {
                Spacer()
                // Return belongs to the add field (one task after another), so Done is Esc, not the default button.
                if editingID == nil {
                    Button("Done") { dismiss() }.keyboardShortcut(.cancelAction)
                } else {
                    Button("Done") { dismiss() }
                }
            }
        }
        .animation(MekaMotion.expand(reduced: reduceMotion), value: editingID)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: openID)
        .padding(MekaSpace.l)
        .frame(width: 520)
        .background(palette.surface)
        .onAppear { fieldFocused = true }
    }

    @ViewBuilder private func list(_ v: DayListView) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            VStack(alignment: .leading, spacing: 0) {
                HStack(alignment: .firstTextBaseline, spacing: MekaSpace.xs) {
                    Text(dayPart(v.title, first: true)).font(MekaType.upNextTitle).tracking(MekaType.upNextTitleTracking) // type: ok (the page title; page titles are the pass's next slice)
                        .foregroundStyle(palette.textPrimary)
                    Spacer(minLength: MekaSpace.xs)
                    DayListChip(label: timesOn ? "Times on" : "Times off", selected: timesOn, palette: palette) {
                        MekaHaptics.tick()
                        timesOn.toggle()
                    }
                    if DayListHints.shared.showsCounts(view: v) {
                        Text(v.total).font(MekaType.metaStrong).foregroundStyle(palette.textPrimary).monospacedDigit()
                    }
                }
                if v.isToday {
                    Text(dayPart(v.title, first: false)).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                }
                // Week 9 A4 (g07 3): the day's events the rows don't name, never cut.
                if let cal = v.calendarLine {
                    Text(cal).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                        .accessibilityIdentifier("day-list-calendar")
                }
            }
            .staggeredAppear(0)
            if DayListHints.shared.showsCounts(view: v) {
                DayListBar(progress: Double(v.progress), line: [v.doneLine, v.endsLine].compactMap { $0 }.joined(separator: " · "), palette: palette)
                    .staggeredAppear(1)
            }
            ScrollView {
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    // Goals with habits, step 5: today's list opens with "From your goals today".
                    if v.isToday {
                        GoalsTodayCardView(palette: palette)
                            .padding(.bottom, MekaSpace.xs)
                    }
                    if v.isEmpty {
                        Text(DayListRules.shared.EMPTY).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary)
                            .padding(.vertical, MekaSpace.m)
                    }
                    // Coloured tags, slice 7: "All · Office · Home · …" over the rows; a lit tag shows only its rows
                    // (and holds drag to reorder, which works on the whole day's order, until All is back).
                    let tagFilter = tagPick.flatMap { p in model.taskTags.contains(where: { $0.id == p }) ? p : nil }
                    if !model.taskTags.isEmpty && !v.isEmpty {
                        TagFilterRow(chips: model.tagChips(tagFilter), palette: palette) { id in
                            MekaHaptics.tick()
                            tagPick = id
                        }
                        .padding(.bottom, MekaSpace.xxs)
                    }
                    let shown = v.tagged(tagId: tagFilter)
                    if let f = tagFilter, shown.isEmpty, let name = model.taskTags.first(where: { $0.id == f })?.name {
                        Text(TaskTagRules.shared.noneTagged(name: name)).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary)
                            .padding(.vertical, MekaSpace.m)
                            .transition(.opacity)
                    }
                    ForEach(Array(shown.rows.enumerated()), id: \.element.id) { index, r in
                        VStack(alignment: .leading, spacing: 0) {
                            DayListRowView(row: r, timesOn: v.timesOn, open: openID == r.id, palette: palette) {
                                MekaHaptics.tick()
                                openID = openID == r.id ? nil : r.id
                            }
                            .modifier(DayListDrag(row: r, index: index, view: v, palette: palette, over: $dropOver, enabled: tagFilter == nil))
                            if openID == r.id {
                                DayListOptions(row: r, day: v.epochDay, palette: palette,
                                               onEdit: { openID = nil; editingID = r.id },
                                               onDone: { openID = nil; model.complete(r.id) },
                                               onLeave: { openID = nil })
                                    .transition(reduceMotion ? .opacity : .move(edge: .top).combined(with: .opacity))
                            }
                        }
                        .transition(reduceMotion ? .opacity : .asymmetric(insertion: .move(edge: .bottom).combined(with: .opacity), removal: .opacity))
                    }
                    // Walk-through 2026-11-22, A22: the hint breaks at a dot, never leaving a word or a "·" alone.
                    if tagFilter == nil {
                        DotListText(text: DayListRules.shared.HINT, style: .micro, glue: { LoneWordGlue.shared.kept(line: $0) })
                            .foregroundStyle(palette.textTertiary)
                            .padding(.top, MekaSpace.xs)
                    }
                }
                .animation(MekaMotion.replan(reduced: reduceMotion), value: v.tagged(tagId: tagPick).rows.map(\.id))
                .frame(maxWidth: .infinity, alignment: .leading)
                .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { listContentHeight = $0 }
                .staggeredAppear(2)
            }
            // Week 9 A10 (g07 15): the list is as tall as its rows, up to 420 pt, so the add field follows a short day
            // rather than sitting under an empty band; a long day fills the 420 pt and scrolls.
            .frame(height: listHeight)
            .frame(minHeight: listHeight == nil ? 200 : 0, maxHeight: Self.listRoom)
            .animation(MekaMotion.replan(reduced: reduceMotion), value: listHeight)
            if let said = model.dayListSaid {
                Text(LoneWordGlue.shared.kept(line: said)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    .id(said)
                    .transition(.opacity)
            }
            addField
            HStack(spacing: MekaSpace.xs) {
                DayListChip(label: saying ? DayListSpoken.shared.STOP : DayListSpoken.shared.SAY, selected: saying, palette: palette) { sayThem() }
                    .accessibilityLabel(saying ? "\(DayListSpoken.shared.STOP) saying tasks" : DayListSpoken.shared.SAY)
                DayListChip(label: DayListRules.shared.PASTE, palette: palette) { model.pasteIntoDayList() }
                    .keyboardShortcut("v", modifiers: [.command, .shift])
                if !v.openIds.isEmpty {
                    let from = v.fitFrom
                    DayListChip(label: DayListRules.shared.fitLabel(fromMinute: from), palette: palette) { model.fitDayList(from: from) }
                }
            }
            if model.eventUndo != nil { EventUndoBar(palette: palette, gold: DayListGold.shared.UNDO_IS_GOLD) }
        }
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.dayListSaid)
    }

    private static let listRoom: CGFloat = 420

    private var listHeight: CGFloat? {
        guard listContentHeight > 0 else { return nil }
        let h = DayListFoot.shared.listHeight(contentPx: Int32(listContentHeight.rounded(.up)), roomPx: Int32(Self.listRoom), follows: DayListFoot.shared.barFollowsList(place: .alone))
        return CGFloat(h)
    }

    private var addField: some View {
        HStack(spacing: MekaSpace.xs) {
            TextField(saying ? DayListSpoken.shared.MAC_PLACEHOLDER : DayListRules.shared.PLACEHOLDER, text: $draft)
                .textFieldStyle(.plain)
                .font(MekaType.body)
                .focused($fieldFocused)
                .onSubmit(add)
                .onChange(of: draft) { _, next in
                    // A pasted list arrives with its new lines: add it at once.
                    if next.contains("\n") { add() }
                }
                .accessibilityLabel(DayListRules.shared.PLACEHOLDER)
            Button(action: add) {
                Text("+").font(MekaType.itemTitle).foregroundStyle(palette.onAccent) // type: ok (a glyph)
                    .frame(width: 28, height: 28)
                    .background(Circle().fill(palette.accent))
            }
            .buttonStyle(MekaPressStyle())
            .accessibilityLabel("Add")
        }
        .padding(.leading, MekaSpace.m)
        .padding(.trailing, MekaSpace.xxs)
        .padding(.vertical, MekaSpace.xxs)
        .background(Capsule().fill(palette.surfaceRaised))
    }

    private func add() {
        let text = draft
        draft = ""
        if saying {
            saying = false
            model.sayToDayList(text)
        } else {
            model.addToDayList(text)
        }
        fieldFocused = true
    }

    /// Say them: the field takes focus and macOS Dictation listens into it; Return adds what was said as tasks, in the
    /// order said. A second click adds what is there and stops. Dictation is the Mac's own; nothing is recorded here.
    private func sayThem() {
        MekaHaptics.tick()
        if saying {
            if draft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { saying = false } else { add() }
            return
        }
        saying = true
        model.dayListSaid = DayListSpoken.shared.LISTENING
        fieldFocused = true
        Task { @MainActor in
            try? await Task.sleep(for: .milliseconds(200))
            NSApp.sendAction(Selector(("startDictation:")), to: nil, from: nil)
        }
    }

    /// "Mon 9 Nov · Today" → "Mon 9 Nov" / "Today".
    private func dayPart(_ title: String, first: Bool) -> String {
        guard let r = title.range(of: " · ") else { return first ? title : "" }
        return first ? String(title[..<r.lowerBound]) : String(title[r.upperBound...])
    }
}

/// The bar (the strong ink, week 9 A15; + is the one gold) that fills as the day's planned minutes are done, with its line under it.
struct DayListBar: View {
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let progress: Double
    let line: String
    let palette: MekaPalette

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            GeometryReader { g in
                ZStack(alignment: .leading) {
                    Capsule().fill(palette.surfaceRaised)
                    Capsule().fill(DayListGold.shared.BAR_IS_GOLD ? palette.accent : palette.textPrimary)
                        .frame(width: g.size.width * min(max(progress, 0), 1))
                }
            }
            .frame(height: 6)
            .animation(MekaMotion.appear(reduced: reduceMotion), value: progress)
            Text(line).font(MekaType.caption).foregroundStyle(palette.textSecondary).monospacedDigit()
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(line)
    }
}

/// Drag to reorder (slice 1c): an open row drags onto another and takes its place (with Times on, a task with its own
/// time stays at it, so it doesn't drag); the row it's over shows a gold line above it. VoiceOver's Move
/// up / Move down do the same without a drag. Only the id and the row's place cross to the core.
struct DayListDrag: ViewModifier {
    @Environment(CoreModel.self) private var model
    let row: DayListRow
    let index: Int
    let view: DayListView
    let palette: MekaPalette
    @Binding var over: String?
    /// The Board's spread (slice 5): the column's day, so a reorder lands on that day's list.
    var day: Int64?
    /// The Board's spread: a task dropped here from another day's column moves to this day (true when it was taken).
    var onAcross: ((String) -> Bool)?
    /// Coloured tags, slice 7: off while the filter row shows one tag (a reorder works on the whole day's order).
    var enabled = true

    func body(content: Content) -> some View {
        let rules = DayListRules.shared
        let canDrag = enabled && rules.canDrag(r: row, timesOn: view.timesOn)
        let up = enabled ? rules.stepTo(view: view, taskId: row.id, up: true)?.intValue : nil
        let down = enabled ? rules.stepTo(view: view, taskId: row.id, up: false)?.intValue : nil
        let dropped = content
            .overlay(alignment: .top) {
                if over == row.id {
                    Capsule().fill(palette.accent).frame(height: 2).offset(y: -1)
                }
            }
            .dropDestination(for: String.self) { ids, _ in
                guard enabled, let id = ids.first, id != row.id else { return false }
                guard view.rows.contains(where: { $0.id == id }) else { return onAcross?(id) ?? false }
                model.reorderDayList(id, toRow: index, timesOn: view.timesOn, day: day)
                return true
            } isTargeted: { on in
                if on && enabled { over = row.id } else if over == row.id { over = nil }
            }
            .accessibilityActions {
                if let up { Button(StudyRules.shared.MOVE_UP) { model.reorderDayList(row.id, toRow: up, timesOn: view.timesOn, day: day) } }
                if let down { Button(StudyRules.shared.MOVE_DOWN) { model.reorderDayList(row.id, toRow: down, timesOn: view.timesOn, day: day) } }
            }
        if canDrag {
            dropped.draggable(row.id)
        } else {
            dropped
        }
    }
}

/// A slim row: tick · time · title · area dot and name · length. Clicking it opens its options under it.
struct DayListRowView: View {
    let row: DayListRow
    let timesOn: Bool
    let open: Bool
    let palette: MekaPalette
    /// A narrow column on the Board's spread (as on the open Fold): time, title and area stack so the title keeps the
    /// column's width; the length stays on the right.
    var stacked = false
    let onOpen: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            // Found and fixing week 6, A14 (g4a 7): a jump in the times says what is in the way, above the row it holds
            // back ("Dinner with Grandma Rose 20:00–21:30").
            if let b = row.breakBefore {
                // Week 8 A1 (g4a 2): the first row's line also says what was on earlier today. Week 9 A4 (g07 2):
                // never cut, so what the row waits for is always read.
                Text(b).font(MekaType.micro).foregroundStyle(palette.textTertiary)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.leading, 22 + MekaSpace.xs + MekaSpace.xxs)
                    .padding(.top, MekaSpace.xs)
            }
            line
        }
    }

    private var line: some View {
        HStack(alignment: stacked ? .top : .center, spacing: MekaSpace.xs) {
            if row.done {
                Image(systemName: "checkmark.circle.fill")
                    .foregroundStyle(DayListGold.shared.DONE_TICK_IS_GOLD ? palette.accent : palette.textPrimary).frame(width: 22, height: 22)
            } else {
                CompleteButton(id: row.id, title: row.title, palette: palette, settle: true)
            }
            Button(action: onOpen) {
                if stacked { stackedLine } else { HStack(spacing: MekaSpace.xs) {
                    if timesOn {
                        // Week 10 A4 (g08 4): a time already gone shows where it runs; its 12:00 is on the late line.
                        Text(row.slot ?? "").font(MekaType.caption).monospacedDigit()
                            .foregroundStyle(row.slotIsSet ? palette.textSecondary : palette.textTertiary)
                            .frame(width: 40, alignment: .leading)
                    }
                    VStack(alignment: .leading, spacing: 0) {
                        Text(row.title).font(MekaType.taskTitle).lineLimit(2)
                            .foregroundStyle(row.done ? palette.textTertiary : palette.textPrimary)
                            .strikethrough(row.done)
                        // Week 9 A2 (g07 5): a time already gone today says where it runs in the plan now.
                        if let late = row.late {
                            Text(late).font(MekaType.micro).foregroundStyle(palette.textTertiary).lineLimit(1)
                        }
                        if !timesOn, let t = row.time {
                            Text(t).font(MekaType.micro).foregroundStyle(palette.textSecondary)
                        }
                    }
                    Spacer(minLength: MekaSpace.xs)
                    // Coloured tags, slice 7 (the Mac): the tag he put on it, as a pill, in place of the area dot.
                    if let tag = row.tag {
                        TaskTagPill(pill: tag, palette: palette).transition(.opacity)
                    } else if let a = row.area {
                        HStack(spacing: MekaSpace.xxs) {
                            Circle().fill(palette.areaTone(a)).frame(width: 7, height: 7)
                            Text(row.areaLabel ?? "").font(MekaType.micro).foregroundStyle(palette.textSecondary).lineLimit(1)
                        }
                    }
                    if let len = row.length {
                        Text(len).font(MekaType.micro).monospacedDigit()
                            .foregroundStyle(row.lengthGuessed ? palette.textTertiary : palette.textPrimary)
                            .padding(.horizontal, MekaSpace.xs).padding(.vertical, MekaSpace.xxs)
                            .background(Capsule().fill(palette.surfaceRaised))
                    }
                }
                .contentShape(Rectangle()) }
            }
            .buttonStyle(MekaPressStyle())
            .accessibilityLabel(row.spoken)
            .accessibilityHint(open ? "Close options" : "Options")
        }
        .padding(.vertical, MekaSpace.xxs)
        .padding(.horizontal, MekaSpace.xxs)
        .background(RoundedRectangle(cornerRadius: MekaRadius.s).fill(open ? palette.surfaceRaised : Color.clear))
        .mekaHoverLift()
    }

    /// Time over the title over the area, the length chip on the right (the spread's narrow columns).
    private var stackedLine: some View {
        HStack(alignment: .top, spacing: MekaSpace.xxs) {
            VStack(alignment: .leading, spacing: 0) {
                // Week 7 A1 (g4a 6): a projected start reads "about 16:50" on its own line, never as a booked time.
                if let t = row.planTime {
                    Text(t).font(MekaType.micro).monospacedDigit()
                        .foregroundStyle(row.slotIsSet ? palette.textSecondary : palette.textTertiary)
                }
                Text(row.title).font(MekaType.taskTitle).lineLimit(3)
                    .foregroundStyle(row.done ? palette.textTertiary : palette.textPrimary)
                    .strikethrough(row.done)
                    .fixedSize(horizontal: false, vertical: true)
                if let late = row.late {
                    Text(late).font(MekaType.micro).foregroundStyle(palette.textTertiary).lineLimit(1)
                }
                if let tag = row.tag {
                    TaskTagPill(pill: tag, palette: palette).padding(.top, MekaSpace.xxs).transition(.opacity)
                } else if let a = row.area {
                    HStack(spacing: MekaSpace.xxs) {
                        Circle().fill(palette.areaTone(a)).frame(width: 7, height: 7)
                        Text(row.areaLabel ?? "").font(MekaType.micro).foregroundStyle(palette.textSecondary).lineLimit(1)
                    }
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            if let len = row.length {
                Text(len).font(MekaType.micro).monospacedDigit().lineLimit(1)
                    .foregroundStyle(row.lengthGuessed ? palette.textTertiary : palette.textPrimary)
                    .padding(.horizontal, MekaSpace.xs).padding(.vertical, MekaSpace.xxs)
                    .background(Capsule().fill(palette.surfaceRaised))
                    .fixedSize()
            }
        }
        .contentShape(Rectangle())
    }
}

/// A row's options (the approved `Sheet.dc.html`): LENGTH, AREA, MOVE TO (the week's days · Next week · Someday), then
/// Edit… and Done. Every change offers Undo on the bar. Only ids, minutes, area names and days cross to the core.
struct DayListOptions: View {
    @Environment(CoreModel.self) private var model
    let row: DayListRow
    let day: Int64
    let palette: MekaPalette
    let onEdit: () -> Void
    let onDone: () -> Void
    let onLeave: () -> Void

    var body: some View {
        let card = row.card
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            if !row.done {
                label("LENGTH")
                chips {
                    ForEach(card.estimateChoices, id: \.minutes) { c in
                        DayListChip(label: TaskEstimateRules.shared.label(minutes: c.minutes), selected: c.selected, palette: palette) {
                            if !c.selected { model.setEstimateOnBoard(row.id, minutes: Int(c.minutes)) }
                        }
                    }
                    if card.task.estimateMinutes != nil {
                        DayListChip(label: TaskEstimateRules.shared.CLEAR, palette: palette) { model.setEstimateOnBoard(row.id, minutes: nil) }
                    }
                }
                label(BoardAreaRules.shared.MENU_TITLE)
                chips {
                    ForEach(Array(BoardAreaRules.shared.choices(card: card).enumerated()), id: \.offset) { _, c in
                        DayListChip(label: c.label.replacingOccurrences(of: "✓ ", with: ""), selected: c.selected, palette: palette) {
                            if !c.selected { model.areaOnBoard(row.id, area: c.area?.name) }
                        }
                    }
                }
                if let board = model.board {
                    label("MOVE TO")
                    chips {
                        ForEach(moveDays(board)) { m in
                            DayListChip(label: m.name, palette: palette) { onLeave(); model.moveOnBoard(row.id, day: m.id, index: Int.max / 2) }
                        }
                        if !card.task.isRepeating {
                            if board.weeks.count > 1 {
                                let week = board.weeks[1].startEpochDay
                                DayListChip(label: "Next week", palette: palette) { onLeave(); model.parkOnBoard(row.id, week: week, index: Int.max / 2) }
                            }
                            DayListChip(label: WeekBoardRules.shared.TO_SOMEDAY, palette: palette) { onLeave(); model.somedayOnBoard(row.id) }
                        }
                    }
                }
            }
            HStack(spacing: MekaSpace.xs) {
                DayListChip(label: "Edit…", palette: palette, action: onEdit)
                Spacer()
                if !row.done { DayListChip(label: "Done", selected: true, palette: palette, action: onDone) }
            }
            .padding(.top, MekaSpace.xxs)
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surfaceRaised.opacity(0.5)))
        .padding(.bottom, MekaSpace.xs)
    }

    /// Today, Tomorrow and the rest of the week (not the list's own day), as "Wed 11".
    private func moveDays(_ board: WeekBoard) -> [DayListMoveDay] {
        let today = board.todayEpochDay
        return (today..<today + 7).filter { $0 != day }.compactMap { d in
            if d == today { return DayListMoveDay(id: d, name: "Today") }
            if d == today + 1 { return DayListMoveDay(id: d, name: "Tomorrow") }
            guard let bd = board.day(epochDay: d) else { return nil }
            return DayListMoveDay(id: d, name: "\(bd.weekday) \(bd.number)")
        }
    }

    private func label(_ text: String) -> some View {
        Text(text.uppercased()).font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking).foregroundStyle(palette.textTertiary)
    }

    private func chips<C: View>(@ViewBuilder _ content: () -> C) -> some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: MekaSpace.xs) { content() }
        }
    }
}

/// A Move to choice: the day and its name ("Tomorrow", "Wed 11").
struct DayListMoveDay: Identifiable {
    let id: Int64
    let name: String
}

/// A chip: Times on, Paste a list, Fit times and the options; [selected] wears the strong ink's edge (week 9 A15).
struct DayListChip: View {
    let label: String
    var selected = false
    let palette: MekaPalette
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(label).font(MekaType.caption).lineLimit(1)
                .foregroundStyle(selected ? palette.textPrimary : palette.textSecondary)
                .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xxs)
                .background(Capsule().fill(palette.surfaceRaised))
                .overlay(Capsule().strokeBorder(selected ? (DayListGold.shared.CHIP_EDGE_IS_GOLD ? palette.accent : palette.textPrimary) : Color.clear, lineWidth: 1))
        }
        .buttonStyle(MekaPressStyle())
    }
}
