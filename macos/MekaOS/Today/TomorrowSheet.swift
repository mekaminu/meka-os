@preconcurrency import MekaKit
import SwiftUI

/// The Tomorrow peek on Today (Meka 2026-10-26: "how do I see tomorrow's stuff?"): from 17:00 or once the day is shut
/// down, "Tomorrow, Tue 27 Oct: 2 tasks, first 07:40 Gym ›". Clicking opens the Tomorrow sheet. The line
/// cross-fades as tomorrow changes (only ever a fade, so Reduce Motion is the same).
struct TomorrowPeekView: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let peek: TomorrowPeek
    let palette: MekaPalette

    var body: some View {
        Button { model.openTomorrow() } label: {
            HStack(spacing: MekaSpace.xs) {
                // Walk-through 2026-11-22 A22: "… 1 event · / 2 tasks · …" wrapped on a dot; it breaks at one now.
                DotListText(text: peek.line, style: .itemMeta, glue: { LoneWordGlue.shared.kept(line: $0) })
                    .foregroundStyle(palette.textSecondary)
                    .lineLimit(2)
                    .id(peek.line)
                    .transition(.opacity)
                Spacer(minLength: MekaSpace.xs)
                // Week 8, A15: in ink; Today's one gold is Up next's.
                Text("›").font(MekaType.itemMeta)
                    .foregroundStyle(TomorrowPageRules.shared.PEEK_IS_GOLD ? palette.accent : palette.textSecondary)
            }
            .padding(.horizontal, MekaSpace.l)
            .padding(.vertical, MekaSpace.xs)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surfaceRaised))
            // Walk-through 2026-11-15, A21 part 9: Light's 1 pt edge on the off-white page.
            .lightCardEdge(palette)
            .contentShape(Rectangle())
            .animation(MekaMotion.appear(reduced: reduceMotion), value: peek.line)
        }
        .buttonStyle(MekaPressStyle())
        .mekaHoverLift()
        .accessibilityLabel(peek.spoken)
    }
}

/// The Tomorrow sheet on the Mac, from the peek or the date under the greeting: tomorrow's work line, train, weather and
/// school over its events and tasks in time order. A task ticks off, or moves from its Move menu to Today (its time
/// kept while still ahead) or the Day after. Synced with the Fold.
/// Found and fixing, week 8, A15 (core TomorrowPageRules): the shared page shape, its help behind the title's ⓘ; + Add,
/// its one gold thing, opens a sheet with one line for a task on tomorrow, and what it added is said with an Undo.
/// Motion: sections stagger in; a ticked or moved row leaves at once and the rest glide (replan); the line saying what
/// moved fades in. Reduce Motion: cross-fades.
struct TomorrowSheet: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    /// Tomorrow on Today, slice 3: the task open for editing (its full detail in place of the list) while it's still
    /// tomorrow's; moved to another day, done or deleted, the list comes back.
    @State private var editingID: String?
    @State private var infoOpen = false
    @State private var adding = false

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            if let v = model.shutdown, let task = ShutdownRules.shared.taskOf(p: v.tomorrow, taskId: editingID) {
                Button("‹ Tomorrow") { editingID = nil }
                    .buttonStyle(MekaPressStyle()).font(MekaType.itemMeta)
                    .foregroundStyle(TomorrowPageRules.shared.CLOSE_IS_GOLD ? palette.accent : palette.textPrimary)
                    .keyboardShortcut(.cancelAction)
                DetailView(task: task, palette: palette)
                    .frame(height: 480)
                    .transition(reduceMotion ? AnyTransition.opacity : AnyTransition.push(from: .trailing).combined(with: .opacity))
            } else {
                list
                    .transition(reduceMotion ? AnyTransition.opacity : AnyTransition.push(from: .leading).combined(with: .opacity))
            }
            HStack {
                Spacer()
                Button("Done") { dismiss() }.keyboardShortcut(.defaultAction)
            }
        }
        .animation(MekaMotion.expand(reduced: reduceMotion), value: editingID)
        .padding(MekaSpace.l)
        .frame(width: 480)
        .sheet(isPresented: $adding) {
            LineAddSheet(sheet: TomorrowPageRules.shared.addSheet, palette: palette,
                         canAdd: { TomorrowPageRules.shared.canAdd(text: $0) }, close: { adding = false }) { typed in
                model.addForTomorrow(typed)
            }
        }
    }

    @ViewBuilder private var list: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            LifePageHeader(title: TomorrowPageRules.shared.TITLE, info: TomorrowPageRules.shared.info(mac: true),
                           palette: palette, infoOpen: $infoOpen) { adding = true }
                // Week 9 A10 (g10 7): open, the help card sits 16 pt over the date's label row, not stuck to it.
                .padding(.bottom, CGFloat(TomorrowPageRules.shared.helpExtraDp(infoOpen: infoOpen)))
                .staggeredAppear(0)
            if let v = model.shutdown {
                let p = v.tomorrow
                let rows = model.tomorrowRows(p.rows)
                ScrollView {
                    VStack(alignment: .leading, spacing: MekaSpace.xs) {
                        // Walk-through 2026-11-22 A15: the date and the counts share one label row, and the rest of the
                        // day is one card of facts in one style (ShutdownRules.facts): the first thing, work, the first
                        // train, weather, school, bills, study; lit ones in amber. It was four sentence lines in four
                        // sizes and greys with no card, and said "Due tomorrow" under the "Tomorrow" title.
                        let heading = ShutdownRules.shared.heading(p: p, titled: true)
                        HStack(alignment: .firstTextBaseline) {
                            SectionLabel(heading.label, palette)
                            Spacer(minLength: MekaSpace.xs)
                            if let counts = heading.counts {
                                Text(LoneWordGlue.shared.kept(line: counts)).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                                    .lineLimit(1).contentTransition(.opacity)
                            }
                        }
                        .staggeredAppear(1)
                        // Walk-through 2026-12-20 A9 (g10 8): the first thing is one of the rows below, so the card doesn't say it again.
                        TomorrowFactsCard(facts: ShutdownRules.shared.shutdownFacts(p: p), palette: palette)
                            .padding(.bottom, MekaSpace.xs)
                            .staggeredAppear(1)
                        if let said = model.tomorrowSaid {
                            HStack(spacing: MekaSpace.xs) {
                                Text(LoneWordGlue.shared.kept(line: said)).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                                // Walk-through 2026-11-22: the moved line has an Undo, as the Fold's Undo bar.
                                if model.tomorrowCanUndo {
                                    // Week 9 A15 (g10 6): Undo in ink beside the gold + Add.
                                    Button("Undo") { model.undoTomorrowMove() }
                                        .mekaSlimPill(TomorrowPageRules.shared.UNDO_IS_GOLD ? palette.accent : palette.textPrimary, fill: palette.surfaceRaised)
                                        .accessibilityIdentifier("tomorrow-undo")
                                }
                            }
                            .transition(.opacity)
                        }
                        if rows.isEmpty && p.bills == nil && p.study == nil {
                            Text(TomorrowPageRules.shared.EMPTY)
                                .font(MekaType.itemMeta).foregroundStyle(palette.textTertiary)
                                .padding(MekaSpace.xs)
                                .tomorrowRowCard(palette)
                                .transition(.opacity)
                        }
                        ForEach(rows, id: \.id) { r in
                            Group {
                                if let id = ShutdownRules.shared.taskIdOf(r: r) {
                                    TomorrowTaskRow(row: r, mark: ShutdownRules.shared.workMark(p: p, r: r), taskId: id, palette: palette, edit: { editingID = id })
                                } else {
                                    TomorrowLine(row: r, palette: palette)
                                }
                            }
                            // Found and fixing week 8, A13 (g5b 5): each event and task is a card, not loose on the sheet.
                            .tomorrowRowCard(palette)
                            .transition(reduceMotion ? AnyTransition.opacity : AnyTransition.opacity.combined(with: .move(edge: .leading)))
                            .staggeredAppear(2)
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .animation(MekaMotion.replan(reduced: reduceMotion), value: rows.map(\.id))
                    .animation(MekaMotion.appear(reduced: reduceMotion), value: model.tomorrowSaid)
                }
                .frame(maxHeight: 440)
            } else {
                SkeletonRows(count: 4, palette: palette)
            }
        }
    }
}

/// One of tomorrow's tasks: a tick, its time and title (click to edit), and a Move menu with Today · Day after.
private struct TomorrowTaskRow: View {
    @Environment(CoreModel.self) private var model
    let row: TomorrowRow
    /// Found and fixing week 10, A8 (g11 6): "During work" for a task set inside tomorrow's work hours.
    let mark: String?
    let taskId: String
    let palette: MekaPalette
    let edit: () -> Void

    var body: some View {
        HStack(alignment: .top, spacing: MekaSpace.m) {
            Button { model.complete(taskId) } label: {
                Image(systemName: "circle").font(MekaType.itemTitle).foregroundStyle(palette.textSecondary)
            }
            .buttonStyle(MekaPressStyle())
            .accessibilityLabel("Complete \(row.title)")
            Button(action: edit) {
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    // Walk-through 2026-12-01, A20: a long title never leaves a word alone or breaks early.
                    EasedText(text: row.title).foregroundStyle(palette.textPrimary)
                    // Found and fixing week 10, A8 (g11 6): "14:00 · During work" with the mark in the clash colour.
                    let lead = row.time.map { mark == nil ? $0 : "\($0) · " } ?? ""
                    let tail = row.detail.map { (row.time != nil || mark != nil) ? " · \($0)" : $0 } ?? ""
                    if !(lead.isEmpty && mark == nil && tail.isEmpty) {
                        (Text(LoneWordGlue.shared.kept(line: lead)).foregroundColor(palette.textSecondary)
                            + Text(mark ?? "").foregroundColor(palette.calendar3)
                            + Text(LoneWordGlue.shared.kept(line: tail)).foregroundColor(palette.textSecondary))
                            .font(MekaType.itemMeta)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .contentShape(Rectangle())
            }
            .buttonStyle(MekaPressStyle())
            .accessibilityHint("Edit")
            // Walk-through 2026-12-01 A19: one Move menu on the row, each choice saying what it does, not an open
            // Today · Day after · Edit row under every task (clicking the name edits it; the Fold's sheet has the same).
            moveMenu
        }
        .padding(.vertical, MekaSpace.xs)
        .padding(.horizontal, MekaSpace.xs)
    }

    private var moveMenu: some View {
        let sheet = TomorrowMoveChoiceRules.shared.sheet(title: row.title)
        let moves = sheet.choices.map { ($0.name, "\($0.label) · \($0.line)") }
        return Menu {
            ForEach(moves, id: \.0) { m in
                Button(m.1) { move(m.0) }
            }
        } label: {
            Text(TomorrowMoveChoiceRules.shared.MOVE).font(MekaType.itemMeta)
        }
        .menuStyle(.borderlessButton)
        .fixedSize()
        .help(LoneWordGlue.shared.kept(line: sheet.note))
        .accessibilityLabel(TomorrowMoveChoiceRules.shared.spoken(title: row.title))
    }

    private func move(_ name: String) {
        guard let toToday = TomorrowMoveChoiceRules.shared.toToday(name: name) else { return }
        model.moveTomorrowTask(taskId, toToday: toToday.boolValue)
    }
}

/// Tomorrow's facts (ShutdownRules.facts) in one raised card, one style, lit ones in amber (week 8, A15); nothing when there are
/// none. Shared by the Tomorrow sheet and Shut down's tomorrow block (walk-through 2026-11-22 A15).
struct TomorrowFactsCard: View {
    let facts: [TomorrowFact]
    let palette: MekaPalette

    private var warning: Color { TomorrowPageRules.shared.WARNING_IS_GOLD ? palette.accent : palette.calendar3 }

    var body: some View {
        if !facts.isEmpty {
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                ForEach(Array(facts.enumerated()), id: \.offset) { _, fact in
                    // Found and fixing week 6, A20 (g3b 12): a fact that wraps breaks at a dot and drops it, each part
                    // whole ("Work 09:00–15:30 · leave / 07:40" split the leaving time from its word).
                    DotListText(text: fact.text, style: .itemMeta, glue: { LoneWordGlue.shared.partHeld(line: $0) })
                        .foregroundStyle(fact.lit ? warning : palette.textSecondary)
                        .accessibilityLabel(fact.spoken ?? fact.text)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            // Week 8, A13: inset as the row cards under it are (8 + the row's own 8).
            .padding(MekaSpace.m)
            .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surfaceRaised))
            .lightCardEdge(palette)
        }
    }
}

private extension View {
    /// One of the Tomorrow sheet's rows as a card (the Fold's `tomorrowRowCard`); the row itself is inset 8 pt more.
    func tomorrowRowCard(_ palette: MekaPalette) -> some View {
        frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, MekaSpace.xs)
            .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surfaceRaised))
            .lightCardEdge(palette)
    }
}
