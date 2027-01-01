@preconcurrency import MekaKit
import SwiftUI

/// Goals with habits, step 6: **Top priorities** on Goals, the Mac twin of the Fold's `TopPrioritiesSection`. His loose
/// tasks numbered in his order in one card; drag a row onto another to move it there (Move up / Move down in its open row
/// and its context menu too); a clicked row opens Towards a goal and Take off the list. "+ Add a priority" opens the pick
/// from his loose tasks. Every change says its line with Undo. Rows glide to their places (catalogue: replan); Reduce
/// Motion: fades only. Only Strings and numbers cross to the core.
struct TopPrioritiesSection: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    /// Today and the goals as shown, so the list reads itself again when a task is done or planned.
    let key: Int

    @State private var view: TopPrioritiesView?
    @State private var open: String?
    @State private var picking = false
    @State private var candidates: [MekaTask] = []

    private var R: TopPriorityRules { TopPriorityRules.shared }

    var body: some View {
        let rows = view?.rows ?? []
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            SectionLabel(R.LABEL, palette)
            Text(view?.line ?? R.EMPTY_LINE)
                .font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                .contentTransition(.opacity)
            if !rows.isEmpty {
                VStack(alignment: .leading, spacing: 0) {
                    ForEach(Array(rows.enumerated()), id: \.element.id) { i, r in
                        row(r, index: i, count: rows.count)
                    }
                }
                .padding(.vertical, MekaSpace.xxs)
                .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
                .overlay { Color.clear.lightCardEdge(palette) }
            }
            if (view?.canAdd ?? false) || picking {
                GoalAddRowButton(row: R.addRow, palette: palette, gold: false) { picking.toggle() }
            }
            if picking { pick.transition(.opacity) }
            if let said = model.topPrioritySaid {
                HStack(spacing: MekaSpace.m) {
                    Text(said).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    if model.topPriorityCanUndo {
                        Button(R.UNDO) { model.undoTopPriority() }
                            .mekaSlimPill(palette.textPrimary, fill: palette.surfaceRaised)
                            .accessibilityLabel("Undo: " + said)
                    }
                }
                .transition(.opacity)
            }
        }
        .animation(MekaMotion.replan(reduced: reduceMotion), value: rows.map(\.id))
        .animation(MekaMotion.expand(reduced: reduceMotion), value: open)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: picking)
        .task(id: "\(key)-\(model.topPriorityAsked)") { await load() }
    }

    private func load() async {
        view = await model.topPriorities()
        if picking { candidates = await model.topPriorityCandidates() }
    }

    @ViewBuilder
    private func row(_ r: TopPriorityRow, index i: Int, count: Int) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            HStack(alignment: .firstTextBaseline, spacing: MekaSpace.xs) {
                Text("\(r.number)").font(MekaType.itemTitle).monospacedDigit() // type: ok (a figure)
                    .foregroundStyle(r.onToday ? palette.textPrimary : palette.textTertiary)
                    .frame(minWidth: MekaSpace.l, alignment: .leading)
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text(r.title).font(MekaType.rowTitle).foregroundStyle(palette.textPrimary)
                    // Coloured tags, slice 8 (the Mac): its goal line, then the task's tag as its pill (fades in when set).
                    if r.goalLine != nil || r.tag != nil {
                        HStack(spacing: MekaSpace.xs) {
                            if let g = r.goalLine {
                                Text(g).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary).layoutPriority(1)
                            }
                            TaskTagPillSlot(pill: r.tag, palette: palette)
                        }
                    }
                }
                Spacer(minLength: 0)
            }
            .contentShape(Rectangle())
            .onTapGesture { MekaHaptics.tick(); open = open == r.id ? nil : r.id }
            if open == r.id { actions(r, index: i, count: count).transition(.opacity) }
        }
        .padding(.horizontal, MekaSpace.l).padding(.vertical, MekaSpace.xs)
        .draggable(r.id)
        .dropDestination(for: String.self) { ids, _ in
            guard let id = ids.first, id != r.id else { return false }
            model.moveTopPriority(id, to: i)
            return true
        }
        .contextMenu {
            if i > 0 { Button(R.MOVE_UP) { model.moveTopPriority(r.id, to: i - 1) } }
            if i < count - 1 { Button(R.MOVE_DOWN) { model.moveTopPriority(r.id, to: i + 1) } }
            Button(R.TAKE_OFF) { model.removeTopPriority(r.id) }
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel(R.spoken(r: r))
        .accessibilityAction(named: R.MOVE_UP) { if i > 0 { model.moveTopPriority(r.id, to: i - 1) } }
        .accessibilityAction(named: R.MOVE_DOWN) { if i < count - 1 { model.moveTopPriority(r.id, to: i + 1) } }
        .accessibilityAction(named: R.TAKE_OFF) { model.removeTopPriority(r.id) }
    }

    /// An open row: Move up · Move down · Take off the list, then Towards a goal (No goal and his goals).
    private func actions(_ r: TopPriorityRow, index i: Int, count: Int) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            HStack(spacing: MekaSpace.xs) {
                if i > 0 { Button(R.MOVE_UP) { model.moveTopPriority(r.id, to: i - 1) }.mekaSlimPill(palette.textPrimary, fill: palette.surface) }
                if i < count - 1 { Button(R.MOVE_DOWN) { model.moveTopPriority(r.id, to: i + 1) }.mekaSlimPill(palette.textPrimary, fill: palette.surface) }
                Button(R.TAKE_OFF) { open = nil; model.removeTopPriority(r.id) }.mekaSlimPill(palette.textPrimary, fill: palette.surface)
            }
            let goals = model.goals?.goals ?? []
            if !goals.isEmpty {
                Menu("\(R.LINK_GOAL) · \(goals.first { $0.id == r.goalId }?.title ?? R.NO_GOAL)") {
                    Button("\(r.goalId == nil ? "✓ " : "")\(R.NO_GOAL)") { model.linkTopPriority(r.id, goal: nil) }
                    ForEach(goals, id: \.id) { g in
                        Button("\(r.goalId == g.id ? "✓ " : "")\(g.title)") { model.linkTopPriority(r.id, goal: g.id) }
                    }
                }
                .menuStyle(.button).fixedSize()
            }
        }
    }

    /// "Add to Top priorities": his loose tasks, newest first; a click adds one at the end.
    private var pick: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            Text(R.ADD_TITLE).font(MekaType.cardTitle).foregroundStyle(palette.textPrimary)
            if candidates.isEmpty {
                Text(R.ADD_EMPTY).font(MekaType.caption).foregroundStyle(palette.textSecondary)
            }
            ForEach(candidates.prefix(8), id: \.id) { t in
                Button { model.addTopPriority(t.id) } label: {
                    Text(t.title).font(MekaType.rowTitle).foregroundStyle(palette.textPrimary)
                        .frame(maxWidth: .infinity, alignment: .leading).contentShape(Rectangle())
                        .padding(.vertical, MekaSpace.xs)
                }
                .buttonStyle(.plain)
            }
            Button(R.CLOSE) { picking = false }.buttonStyle(MekaPressStyle())
                .font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
        .overlay { Color.clear.lightCardEdge(palette) }
        .task(id: picking) { candidates = await model.topPriorityCandidates() }
    }
}
