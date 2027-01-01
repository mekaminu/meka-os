@preconcurrency import MekaKit
import SwiftUI

/// Goals with habits, step 4: inside a goal's open card, what it asks of today, the Mac twin of the Fold's
/// `GoalTodaySection`. "Today for this goal: 3 habits · 1 task", its habits with the tick (today's mark) and the week's
/// dots, its open tasks with their day (today's first), and "+ Habit towards this". Read again whenever the goals or
/// Today change; a tick shows at once from the model's goals.
struct GoalTodayView: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @Environment(\.colorScheme) private var scheme
    let goal: GoalItem
    let palette: MekaPalette
    @State private var day: GoalToday?
    @State private var adding = false

    private var R: GoalTodayRules { GoalTodayRules.shared }

    /// Changes whenever the core hands over new goals or a new Today, so the goal's day is read again.
    private var key: [ObjectIdentifier?] { [model.goals.map(ObjectIdentifier.init), model.today.map(ObjectIdentifier.init)] }

    private func dot(_ m: HabitMark) -> Color {
        switch m.name {
        case HabitMark.done.name: palette.success
        case HabitMark.missed.name: palette.critical
        default: palette.emptyDot(dark: scheme == .dark)
        }
    }

    /// Today's tick as shown: the model's goals carry a tick still on its way.
    private func done(_ h: GoalTodayHabit) -> Bool {
        model.goals?.habits.first(where: { $0.id == h.id })?.doneToday ?? (h.today.name == HabitMark.done.name)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(day?.line ?? R.NOTHING_TODAY)
                .font(MekaType.itemMeta).foregroundStyle(palette.textPrimary)
                .contentTransition(.opacity)
            if let d = day, !d.habits.isEmpty {
                label(R.HABITS_LABEL)
                ForEach(d.habits, id: \.id) { h in habitRow(h) }
            }
            if let d = day, !d.tasks.isEmpty {
                label(R.TASKS_LABEL)
                ForEach(d.tasks, id: \.id) { t in
                    HStack(spacing: MekaSpace.xs) {
                        Text(t.title).font(MekaType.rowTitle).foregroundStyle(palette.textPrimary)
                        // Coloured tags, slice 8 (the Mac): the task's tag as its pill after the title (fades in when set).
                        TaskTagPillSlot(pill: t.tag, palette: palette)
                        Spacer(minLength: MekaSpace.xs)
                        Text(t.whenLine).font(MekaType.itemMeta)
                            .foregroundStyle(t.onToday ? palette.textPrimary : palette.textSecondary)
                    }
                    .accessibilityElement(children: .combine)
                }
                if let more = d.moreTasks {
                    Text(more).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                }
            }
            GoalAddRowButton(row: R.addHabitRow, palette: palette, gold: false, inCard: true) { adding = true }
        }
        .animation(MekaMotion.replan(reduced: reduceMotion), value: day?.line)
        .task(id: [AnyHashable(key), AnyHashable(model.taskTagsKey)]) { day = await model.goalToday(goal.id) }
        .sheet(isPresented: $adding) {
            HabitTowardsSheet(goalID: goal.id, goalTitle: goal.title, palette: palette) { adding = false }
        }
    }

    private func label(_ text: String) -> some View {
        Text(text.uppercased()).font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking).foregroundStyle(palette.textTertiary)
            .padding(.top, MekaSpace.xs)
            .accessibilityAddTraits(.isHeader)
    }

    private func habitRow(_ h: GoalTodayHabit) -> some View {
        let isDone = done(h)
        return HStack(spacing: MekaSpace.m) {
            Button { model.setHabitDone(h.id, !isDone) } label: {
                TickRingView(done: isDone, palette: palette)
                    .frame(width: 22, height: 22)
                    .contentShape(Circle())
            }
            .buttonStyle(MekaPressStyle())
            .accessibilityLabel((isDone ? "Untick " : "Tick ") + h.title + " for today")
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                Text(h.title).font(MekaType.rowTitle).foregroundStyle(palette.textPrimary)
                Text(h.markLine).font(MekaType.itemMeta)
                    .foregroundStyle(h.today.name == HabitMark.done.name ? palette.success
                                     : h.today.name == HabitMark.missed.name ? palette.critical : palette.textSecondary)
                    .contentTransition(.opacity)
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(h.spoken)
            Spacer(minLength: MekaSpace.xs)
            HStack(spacing: 3) { // rhythm: ok (the week's dots are one mark)
                ForEach(Array(h.dots.enumerated()), id: \.offset) { _, m in
                    Circle().fill(dot(m)).frame(width: 6, height: 6)
                }
            }
            .accessibilityHidden(true)
        }
    }
}

/// "+ Habit towards this": New habit's sheet naming the goal, with Do or keep off, how often and its list.
private struct HabitTowardsSheet: View {
    @Environment(CoreModel.self) private var model
    let goalID: String
    let goalTitle: String
    let palette: MekaPalette
    let close: () -> Void
    @State private var title = ""
    @State private var avoid = false
    @State private var perWeek = Int(GoalAddRules.shared.DEFAULT_PER_WEEK)
    @State private var list = GoalTodayRules.shared.DEFAULT_LIST
    @State private var said: String?

    private var R: GoalTodayRules { GoalTodayRules.shared }

    var body: some View {
        let sheet = R.towardsSheet(goalTitle: goalTitle)
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(sheet.title).font(MekaType.nowTitle).foregroundStyle(palette.textPrimary)
            TextField(sheet.hint, text: $title).textFieldStyle(.roundedBorder).onSubmit(add)
                .accessibilityLabel(sheet.spokenHint)
            Picker(R.KIND, selection: $avoid) {
                Text(R.DO).tag(false)
                Text(R.AVOID).tag(true)
            }
            .pickerStyle(.segmented).fixedSize()
            if !avoid {
                Picker(GoalAddRules.shared.HOW_OFTEN, selection: $perWeek) {
                    ForEach(GoalRules.shared.TARGET_CHOICES, id: \.perWeek) { c in Text(c.label).tag(Int(c.perWeek)) }
                }
                .fixedSize()
            }
            Picker(R.LIST, selection: $list) {
                ForEach(R.LISTS, id: \.self) { l in Text(l).tag(l) }
            }
            .fixedSize()
            Text(sheet.note).font(MekaType.caption).foregroundStyle(palette.textTertiary).fixedSize(horizontal: false, vertical: true)
            if let said {
                Text(said).font(MekaType.caption).foregroundStyle(palette.critical)
            }
            HStack {
                Spacer()
                Button(GoalAddRules.shared.CLOSE, action: close).keyboardShortcut(.cancelAction)
                Button(sheet.addLabel, action: add).keyboardShortcut(.defaultAction)
                    .disabled(!GoalAddRules.shared.canAdd(title: title))
            }
        }
        .padding(MekaSpace.l)
        .frame(width: 420)
    }

    private func add() {
        guard let t = GoalAddRules.shared.cleaned(title: title) else { return }
        let goal = goalID, chosen = list, kind = avoid, often = Int32(avoid ? 7 : perWeek)
        Task {
            if let why = await model.addHabitTowards(goal, title: t, avoid: kind, list: chosen, perWeek: often) {
                said = why
            } else {
                close()
            }
        }
    }
}
