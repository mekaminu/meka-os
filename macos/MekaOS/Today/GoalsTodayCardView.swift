@preconcurrency import MekaKit
import SwiftUI

/// Goals with habits, step 5: "From your goals today" at the top of today's Day list, the Mac twin of the Fold's
/// `GoalsTodayCardView`. The habits his goals ask of today under their list (Morning, All day, Night time), then "Next
/// for each goal"; each row has Drop and Keep, the head Keep all. Kept habits stay below with their tick until marked.
/// The card is read again whenever the board or the goals change, or after a choice; rows leave on the replan spring
/// and the line cross-fades. Reduce Motion: cross-fades.
struct GoalsTodayCardView: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    @State private var card: GoalsTodayCard?

    private var R: GoalsTodayRules { GoalsTodayRules.shared }

    /// Changes whenever the core hands over a new board or new goals, or a choice lands.
    private var key: [ObjectIdentifier?] {
        [model.board.map(ObjectIdentifier.init), model.goals.map(ObjectIdentifier.init)]
    }

    /// Today's tick as shown: the model's goals carry a tick still on its way.
    private func done(_ r: GoalsTodayRow) -> Bool {
        model.goals?.habits.first(where: { $0.id == r.id })?.doneToday ?? r.done
    }

    var body: some View {
        Group {
            if let c = card { content(c) }
        }
        .animation(MekaMotion.replan(reduced: reduceMotion), value: card?.keys ?? [])
        .task(id: TaskKey(objects: key, asked: model.goalsTodayAsked)) { card = await model.goalsToday() }
    }

    @ViewBuilder private func content(_ c: GoalsTodayCard) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            HStack(alignment: .center, spacing: MekaSpace.xs) {
                VStack(alignment: .leading, spacing: 0) {
                    Text(c.title).font(MekaType.cardTitle).foregroundStyle(palette.textPrimary)
                        .accessibilityAddTraits(.isHeader)
                    Text(c.line).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                        .contentTransition(.opacity)
                }
                Spacer(minLength: MekaSpace.xs)
                if c.open.count > 1 {
                    DayListChip(label: R.KEEP_ALL, selected: true, palette: palette) { model.chooseGoalsToday(c.keys, keep: true) }
                        .accessibilityLabel("Keep all \(c.open.count) for today")
                }
            }
            ForEach(Array(c.open.enumerated()), id: \.element.key) { index, r in
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    if index == 0 || c.open[index - 1].section != r.section { label(r.section) }
                    openRow(r)
                }
                .transition(reduceMotion ? .opacity : .asymmetric(insertion: .opacity, removal: .move(edge: .trailing).combined(with: .opacity)))
            }
            if !c.kept.isEmpty {
                label("Kept for today")
                ForEach(c.kept, id: \.key) { r in keptRow(r) }
            }
            if let said = model.goalsTodaySaid {
                HStack(spacing: MekaSpace.xs) {
                    Text(said).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    if model.goalsTodayCanUndo {
                        DayListChip(label: "Undo", palette: palette) { model.undoGoalsToday() }
                    }
                }
                .id(said)
                .transition(.opacity)
                .padding(.top, MekaSpace.xxs)
            }
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surfaceRaised))
        .accessibilityIdentifier("goals-today")
    }

    private func label(_ text: String) -> some View {
        Text(text.uppercased()).font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking).foregroundStyle(palette.textTertiary)
            .padding(.top, MekaSpace.xs)
            .accessibilityAddTraits(.isHeader)
    }

    private func openRow(_ r: GoalsTodayRow) -> some View {
        HStack(spacing: MekaSpace.xs) {
            VStack(alignment: .leading, spacing: 0) {
                Text(r.title).font(MekaType.body).foregroundStyle(palette.textPrimary)
                Text(r.detail).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
            }
            .accessibilityElement(children: .combine)
            .accessibilityLabel(r.spoken)
            Spacer(minLength: MekaSpace.xs)
            DayListChip(label: R.DROP, palette: palette) { model.chooseGoalsToday([r.key], keep: false) }
                .accessibilityLabel("Drop \(r.title) for today")
            DayListChip(label: R.KEEP, selected: true, palette: palette) { model.chooseGoalsToday([r.key], keep: true) }
                .accessibilityLabel("Keep \(r.title) for today")
        }
    }

    private func keptRow(_ r: GoalsTodayRow) -> some View {
        let isDone = done(r)
        return HStack(spacing: MekaSpace.m) {
            Button { model.setHabitDone(r.id, !isDone) } label: {
                TickRingView(done: isDone, palette: palette)
                    .frame(width: 22, height: 22)
                    .contentShape(Circle())
            }
            .buttonStyle(MekaPressStyle())
            .accessibilityLabel(isDone ? "\(r.title), kept today" : "Tick \(r.title)")
            VStack(alignment: .leading, spacing: 0) {
                Text(r.title).font(MekaType.body).foregroundStyle(palette.textPrimary)
                Text(r.detail).font(MekaType.itemMeta).foregroundStyle(r.missed ? palette.critical : palette.textSecondary)
            }
            .accessibilityElement(children: .combine)
        }
    }
}

/// What the card is read again on: the core's board and goals as handed over, and each choice.
private struct TaskKey: Equatable {
    let objects: [ObjectIdentifier?]
    let asked: Int
}
