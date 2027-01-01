@preconcurrency import MekaKit
import SwiftUI

extension MekaPalette {
    /// Week 8, A15: what core GoalsPageGold says is gold draws in the accent, the rest of Goals in the strong ink.
    func goalsInk(_ gold: Bool) -> Color { gold ? accent : textPrimary }
}

/// GOALS on the Mac (build plan M1): fasting (`FastingSection`), habits with this week's pace and streaks, and goals with progress, synced with
/// the Fold. A habit's circle pops with a spring when ticked and its streak number rolls; goal bars fill on appear.
/// Clicking a row unfolds its settings (menus, as rule 7 allows). Nothing is ticked for you. Reduce Motion: cross-fades.
struct GoalsScreen: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.colorScheme) private var scheme
    @Environment(\.mekaReduceMotion) private var reduceMotion
    private var palette: MekaPalette { scheme == .dark ? .dark : .light }

    @State private var open: String?

    static let timings: [HabitTiming] = [.morning, .afternoon, .evening, .anytime]

    /// + New habit is the page's one gold unless the import card's Add has it.
    private var habitGold: Bool { GoalsPageGold.shared.habitAddIsGold(offer: model.studyImportText == nil ? nil : model.studyImport) }

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: MekaSpace.xs) {
                Text("Goals")
                    .font(MekaType.pageTitle).tracking(MekaType.pageTitleTracking)
                    .foregroundStyle(palette.textPrimary)
                    .staggeredAppear(0)
                Text(model.goals?.pageLine ?? GoalsPageHelp.shared.NO_HABITS_LINE)
                    .font(MekaType.itemMeta)
                    .foregroundStyle((model.goals?.behind ?? 0) > 0 ? palette.goalsInk(GoalsPageGold.shared.LINE_IS_GOLD) : palette.textSecondary)
                    .contentTransition(.opacity)
                    .padding(.bottom, MekaSpace.m)
                    .staggeredAppear(1)
                // One-tap course import: "Add <course> · … lessons?" after a course link was opened (asks first).
                if model.studyImportText != nil, let offer = model.studyImport {
                    StudyImportCard(offer: offer, palette: palette)
                        .padding(.bottom, MekaSpace.m)
                        .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
                }

                SectionLabel("Fasting", palette).staggeredAppear(2)
                FastingSection(palette: palette).padding(.bottom, MekaSpace.l).staggeredAppear(2)
                // The Habits screen (approved 2026-11-11): the day strip, lists, Do and Avoid, done → missed → clear.
                HStack(alignment: .firstTextBaseline) {
                    SectionLabel("Habits", palette)
                    Spacer()
                    Button("Open Habits ›") { MekaHaptics.light(); model.showHabits = true }
                        .buttonStyle(MekaPressStyle()).font(MekaType.itemMeta).foregroundStyle(palette.goalsInk(GoalsPageGold.shared.LINK_IS_GOLD))
                        .accessibilityHint("Mark each habit done or missed, and earlier days")
                }
                .staggeredAppear(2)
                // Walk-through 2026-11-22 g4b 15: five habits (and an open one further down), then See all opens Habits.
                ForEach(model.goals?.shownHabits(open: open) ?? [], id: \.id) { h in
                    HabitRowView(habit: h, goals: model.goals?.goals ?? [], expanded: open == h.id, palette: palette) { toggle(h.id) }
                }
                if let line = model.goals?.habitsSeeAll(open: open) {
                    Button(line) { MekaHaptics.light(); model.showHabits = true }
                        .buttonStyle(MekaPressStyle())
                        .font(MekaType.itemMeta).foregroundStyle(palette.goalsInk(GoalsPageGold.shared.LINK_IS_GOLD))
                        .padding(.top, MekaSpace.xs).padding(.leading, MekaSpace.xxs)
                        .accessibilityHint("Every habit on the Habits screen")
                }
                AddHabitRow(palette: palette, gold: habitGold).padding(.top, MekaSpace.m)
                // A hand-made gym/workout/training habit: book it in place, keeping its ticks (Fold review 13:45, item 2).
                if let offer = model.goals?.bookOffer {
                    VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                        Button(SessionRules.shared.bookOfferLabel(title: offer.title)) {
                            model.letMekaBook(offer.id)
                            open = offer.id
                        }
                        .buttonStyle(MekaPressStyle()).font(MekaType.itemTitle).foregroundStyle(palette.goalsInk(GoalsPageGold.shared.LINK_IS_GOLD)) // type: ok (a button, slice 4)
                        Text(SessionRules.shared.BOOK_OFFER_CAPTION)
                            .font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    }
                    .padding(.top, MekaSpace.m)
                    .transition(.opacity)
                }
                // The Gym: one click adds it with its sessions booked (offered until a booked or gym-named habit exists).
                if model.goals?.offersAddGym ?? true {
                    VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                        Button("Add Gym") { model.addGym() }
                            .mekaSlimPill(palette.goalsInk(GoalsPageGold.shared.LINK_IS_GOLD), fill: palette.surfaceRaised)
                        Text(GoalsPageHelp.shared.GYM_LINE)
                            .font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    }
                    .padding(.top, MekaSpace.m)
                    .transition(.opacity)
                }

                // Money manager (15): the money challenges as streaks beside the habits, no amounts; a click opens Money (Touch ID).
                if let streaks = model.goals?.money {
                    MoneyStreaksSection(streaks: streaks, palette: palette) { model.showMoney = true }
                        .padding(.top, MekaSpace.xl)
                        .transition(.opacity)
                }

                // Reading and learning (slice 4): the reading goal with its pace; a click opens Reading.
                if let reading = model.goals?.reading {
                    ReadingGoalSection(goal: reading, palette: palette) { model.showReading = true }
                        .padding(.top, MekaSpace.xl)
                        .transition(.opacity)
                }

                // Goals with habits, step 6: his loose tasks in his order; the first three lead Today.
                TopPrioritiesSection(palette: palette, key: priorityKey)
                    .padding(.top, MekaSpace.xl).staggeredAppear(3)
                SectionLabel("Goals", palette).padding(.top, MekaSpace.xl).staggeredAppear(3)
                // Goals, properly, item 6: last month looked back on, for the first week of a month.
                if let month = model.goals?.month {
                    Text(month.line)
                        .font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        .contentTransition(.opacity)
                        .padding(.bottom, MekaSpace.xs)
                        .accessibilityLabel("Last month, \(month.line)")
                        .staggeredAppear(3)
                }
                let goals = model.goals?.goals ?? []
                // Week 9 A12 (g06 4): no paragraph over + New goal; its line and sheet carry the help.
                ForEach(goals, id: \.id) { g in
                    GoalRowView(goal: g, all: goals, expanded: open == g.id, palette: palette) { toggle(g.id) }
                        // A goal under a bigger one sits indented beneath it (year → month → week).
                        .padding(.leading, MekaSpace.l * CGFloat(min(Int(g.depth), 3)))
                }
                if let finished = model.goals?.finishedGoals, finished > 0 {
                    Text("\(finished) finished").font(MekaType.caption).foregroundStyle(palette.textTertiary)
                }
                AddGoalRow(palette: palette).padding(.top, MekaSpace.m)
                PlanGoalsRow(palette: palette).padding(.top, MekaSpace.xs)
                // Study plan, slice 1: courses with their modules and lessons, under the goals.
                StudySection(palette: palette).padding(.top, MekaSpace.xl)
            }
            .frame(maxWidth: 720, alignment: .leading)
            .padding(.horizontal, MekaSpace.gutterWide)
            .padding(.vertical, MekaSpace.xl)
            .animation(MekaMotion.replan(reduced: reduceMotion), value: rowIDs)
            .animation(MekaMotion.expand(reduced: reduceMotion), value: open)
            .animation(MekaMotion.expand(reduced: reduceMotion), value: model.studyImport == nil)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .background(palette.background)
        .onAppear { takeOpenItem() }
        .onChange(of: model.openItem) { takeOpenItem() }
    }

    /// A search result opened here (a goal or a habit): unfold its row.
    private func takeOpenItem() {
        guard let item = model.openItem, SearchNav.destination(item.target) == .goals else { return }
        open = item.id
        model.openItem = nil
    }

    private var rowIDs: [String] {
        guard let g = model.goals else { return [] }
        return g.habits.map(\.id) + g.goals.map(\.id)
    }

    private func toggle(_ id: String) { open = open == id ? nil : id }

    /// Changes whenever Today's tasks or the goals change, so Top priorities reads itself again.
    private var priorityKey: Int {
        var h = Hasher()
        model.today?.yourDay.forEach { h.combine($0.id); h.combine($0.title); h.combine($0.goalId) }
        h.combine(model.today?.upNext?.id)
        // Coloured tags, slice 8: a tag renamed or recoloured reaches the rows' pills.
        h.combine(model.taskTagsKey)
        model.goals?.goals.forEach { h.combine($0.id); h.combine($0.title) }
        return h.finalize()
    }
}

/// A habit: tick circle, title, pace, this week's dots and a rolling streak. Clicking the text unfolds its settings.
private struct HabitRowView: View {
    @Environment(\.colorScheme) private var scheme
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let habit: HabitItem
    let goals: [GoalItem]
    let expanded: Bool
    let palette: MekaPalette
    let toggle: () -> Void
    private var R: GoalHabitChoiceRules { GoalHabitChoiceRules.shared }

    /// A day's dot as the Habits sheet draws it: done green, missed red, not marked faint.
    private func goalDot(_ m: HabitMark) -> Color {
        switch m.name {
        case HabitMark.done.name: palette.success
        case HabitMark.missed.name: palette.critical
        default: palette.emptyDot(dark: scheme == .dark)
        }
    }

    /// "How often · 5 a week" with a menu of its choices, each "3 a week · 3 days Monday to Sunday…".
    private func choiceMenu(_ row: NotifyChoiceRow, _ sheet: NotifyChoiceSheet, pick: @escaping (String) -> Void) -> some View {
        Menu("\(row.title) · \(row.value)") {
            ForEach(sheet.choices, id: \.name) { c in
                Button("\(c.lit ? "✓ " : "")\(c.label) · \(c.line)") { pick(c.name) }
            }
        }
        .menuStyle(.button).fixedSize()
        .help(sheet.note)
        .accessibilityLabel(row.spoken)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            HStack(alignment: .top, spacing: MekaSpace.m) {
                Button { model.setHabitDone(habit.id, !habit.doneToday) } label: {
                    TickRingView(done: habit.doneToday, palette: palette)
                        .frame(width: 22, height: 22)
                        .contentShape(Circle())
                }
                .buttonStyle(MekaPressStyle())
                .accessibilityLabel((habit.doneToday ? "Untick " : "Tick ") + habit.title + " for today")

                Button(action: toggle) {
                    VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                        Text(habit.title).font(MekaType.rowTitle)
                            .foregroundStyle(habit.doneToday ? palette.textSecondary : palette.textPrimary)
                        Text(habit.meta).font(MekaType.itemMeta)
                            .foregroundStyle(habit.pace == .behind ? palette.goalsInk(GoalsPageGold.shared.LINE_IS_GOLD) : palette.textSecondary)
                        // A booked habit's week: "Booked Today 17:45 · Thu 17:45".
                        if let line = habit.sessionLine {
                            Text(line).font(MekaType.caption).foregroundStyle(palette.goalsInk(GoalsPageGold.shared.LINE_IS_GOLD)).contentTransition(.opacity)
                        }
                        HStack(spacing: MekaSpace.xs) {
                            if habit.weekly {
                                WeekSlotsView(filled: Int(habit.slotsFilled), total: Int(habit.weekTarget),
                                              week: habit.week.map(\.boolValue), palette: palette, reduceMotion: reduceMotion)
                            } else {
                                // Walk-through week 5, A18: the Habits sheet's seven days ending today, kept green
                                // and missed red as there, so the same habit reads the same on both.
                                HStack(spacing: 3) { // rhythm: ok (the week's dots are one mark)
                                    ForEach(Array(habit.dots.enumerated()), id: \.offset) { _, m in
                                        Circle().fill(goalDot(m)).frame(width: 6, height: 6)
                                    }
                                }
                                .accessibilityElement(children: .ignore)
                                .accessibilityLabel(habit.dotsLabel)
                            }
                            // Walk-through week 9, A4 (g06 2): a habit to do says what its red dot is.
                            if let note = habit.dotsNote {
                                Text(note).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                            }
                            if habit.streak >= 2 {
                                HStack(spacing: 0) {
                                    Text("\(habit.streak)")
                                        .contentTransition(reduceMotion ? .opacity : .numericText(value: Double(habit.streak)))
                                    Text("-\(habit.streakUnit) streak")
                                }
                                .font(MekaType.caption).foregroundStyle(palette.textTertiary)
                                .animation(MekaMotion.replan(reduced: reduceMotion), value: habit.streak)
                            }
                        }
                        .padding(.top, MekaSpace.xxs)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .contentShape(Rectangle())
                }
                .buttonStyle(MekaPressStyle())
                .accessibilityHint(expanded ? "Hides settings" : "Shows settings")
            }
            if expanded {
                // Walk-through week 5, A17: each setting a "How often · 5 a week" menu of the same choices as the
                // Fold's sheet, each saying what it does.
                HStack(spacing: MekaSpace.l) {
                    choiceMenu(R.oftenRow(h: habit), R.oftenSheet(h: habit)) { name in
                        if let n = R.oftenNamed(h: habit, name: name) { model.setHabitTarget(habit.id, n.int32Value) }
                    }
                    choiceMenu(R.whenRow(h: habit), R.whenSheet(h: habit)) { name in
                        if let t = R.whenNamed(h: habit, name: name) { model.setHabitTiming(habit.id, t) }
                    }
                    choiceMenu(R.longRow(h: habit), R.longSheet(h: habit)) { name in
                        if let m = R.longNamed(h: habit, name: name) { model.setHabitMinutes(habit.id, m.int32Value) }
                    }
                    Button("Delete", role: .destructive) { model.deleteHabit(habit.id) }
                        .mekaSlimPill(palette.critical, fill: palette.surfaceRaised)
                }
                .padding(.leading, 22 + MekaSpace.m)
                .transition(.opacity.combined(with: .move(edge: .top)))
                HStack(spacing: MekaSpace.l) {
                    choiceMenu(R.bookRow(h: habit), R.bookSheet(h: habit)) { name in
                        if let on = R.bookNamed(h: habit, name: name) { model.setHabitBooked(habit.id, on.boolValue) }
                    }
                    if habit.booked {
                        choiceMenu(R.rotationRow(h: habit), R.rotationSheet(h: habit)) { name in
                            if let i = R.rotationNamed(h: habit, name: name) { model.setHabitRotation(habit.id, i.intValue) }
                        }
                    }
                    if !goals.isEmpty {
                        choiceMenu(R.towardsRow(h: habit, goals: goals), R.towardsSheet(h: habit, goals: goals)) { name in
                            if let pick = R.towardsNamed(h: habit, goals: goals, name: name) { model.setHabitGoal(habit.id, pick.goalId) }
                        }
                    }
                }
                .padding(.leading, 22 + MekaSpace.m)
                .transition(.opacity.combined(with: .move(edge: .top)))
                if habit.booked {
                    AppLinkRow(habit: habit, palette: palette)
                        .padding(.leading, 22 + MekaSpace.m)
                        .transition(.opacity.combined(with: .move(edge: .top)))
                }
            }
        }
        .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
        // Found and fixing week 8, A13 (g3b 8): a habit is a card, open or closed; closed it sat loose on the page.
        .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surface))
        .lightCardEdge(palette)
        .transition(.opacity)
    }
}

/// Gym: the workout app's link ("hevy.com"), so Today's card can open it. Walk-through week 5, A17: one card row,
/// "Workout app" over the link and what Today's card does with it (`GoalAppLinkRules`), opening a sheet that starts with
/// the link kept, the Mac twin of the Fold's row: Save is disabled until the link would change, a blank line removes it,
/// and a line that isn't a web address keeps the sheet open and says so under the field. Only Strings cross to the core.
private struct AppLinkRow: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let habit: HabitItem
    let palette: MekaPalette
    @State private var open = false

    var body: some View {
        let R = GoalAppLinkRules.shared
        let row = R.row(h: habit)
        GoalAddRowButton(row: row, palette: palette, inCard: true) { open = true }
            .id(row.line).transition(.opacity)
            .animation(MekaMotion.appear(reduced: reduceMotion), value: row.line)
            .sheet(isPresented: $open) {
                let id = habit.id
                CheckedLineSheet(
                    sheet: R.sheet(h: habit), palette: palette, initial: R.initial(h: habit),
                    canSave: { [habit] in R.canSave(typed: $0, h: habit) },
                    close: { open = false }
                ) { typed in
                    let value = String(typed.prefix(Int(SessionRules.shared.MAX_LINK)))
                    return await model.setHabitAppLink(id, value) ? nil : R.NOT_A_LINK
                }
            }
    }
}

/// A goal setting as "Horizon · This month" with a menu of its choices, each "This quarter · Ends Thu 31 Dec"
/// (walk-through week 5, A17: the same choices as the Fold's sheet).
private struct GoalChoiceMenu: View {
    let row: NotifyChoiceRow
    let sheet: NotifyChoiceSheet
    let pick: (String) -> Void

    var body: some View {
        Menu("\(row.title) · \(row.value)") {
            ForEach(sheet.choices, id: \.name) { c in
                Button("\(c.lit ? "✓ " : "")\(c.label) · \(c.line)") { pick(c.name) }
            }
        }
        .menuStyle(.button).fixedSize()
        .help(sheet.note)
        .accessibilityLabel(row.spoken)
    }
}

/// A goal: title, target, a bar that fills on appear, and how progress is counted.
private struct GoalRowView: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @Environment(\.colorScheme) private var ringScheme
    let goal: GoalItem
    let all: [GoalItem]
    let expanded: Bool
    let palette: MekaPalette
    let toggle: () -> Void
    @State private var shown: Double = 0

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Button(action: toggle) {
                HStack(alignment: .top, spacing: MekaSpace.m) {
                    // The progress ring sweeps round on appear and glides to a new value (Goals, properly, slice 2).
                    ZStack {
                        // Walk-through 2026-11-15, A21: the empty ring's track in the bars' ink, seen in Light.
                        Circle().stroke(palette.ringTrack(dark: ringScheme == .dark), lineWidth: 4)
                        Circle().trim(from: 0, to: shown)
                            .stroke(palette.goalsInk(GoalsPageGold.shared.RING_IS_GOLD), style: StrokeStyle(lineWidth: 4, lineCap: .round))
                            .rotationEffect(.degrees(-90))
                        Text("\(goal.progressPct)").font(MekaType.caption).monospacedDigit().foregroundStyle(palette.textSecondary)
                            .contentTransition(reduceMotion ? .opacity : .numericText(value: Double(goal.progressPct)))
                    }
                    .frame(width: 36, height: 36)
                    VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                        Text(goal.title).font(MekaType.cardTitle).foregroundStyle(palette.textPrimary)
                        if let target = goal.target {
                            Text(target).font(MekaType.body).foregroundStyle(palette.textSecondary)
                        }
                        Text(goal.meta).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary)
                        // A numeric goal with a due date: where it stands against the pace (slice 3).
                        if let pace = goal.metric?.paceLine {
                            Text(pace).font(MekaType.caption)
                                .foregroundStyle(pace.hasPrefix("Behind") ? palette.goalsInk(GoalsPageGold.shared.LINE_IS_GOLD) : palette.textSecondary)
                        }
                        // The next step, always shown: the first open linked task, else the next milestone, or a prompt.
                        Text(goal.nextLine)
                            .font(MekaType.caption)
                            .foregroundStyle(goal.nextStep != nil ? palette.goalsInk(GoalsPageGold.shared.LINE_IS_GOLD) : palette.textTertiary)
                            .contentTransition(.opacity)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .contentShape(Rectangle())
            }
            .buttonStyle(MekaPressStyle())
            .accessibilityElement(children: .combine)
            .accessibilityLabel("\(goal.title), \(goal.progressPct) percent, \(goal.meta)")
            .accessibilityHint(expanded ? "Hides actions" : "Shows actions")
            if expanded {
                VStack(alignment: .leading, spacing: MekaSpace.m) {
                    HStack(spacing: MekaSpace.xs) {
                        if !goal.counted {
                            Button("−10%") { model.stepGoal(goal.id, from: goal.progressPct, by: -10) }
                            Button("+10%") { model.stepGoal(goal.id, from: goal.progressPct, by: 10) }
                        }
                        // Walk-through week 5, A17: "Horizon · This month", a menu of the Fold's sheet, each saying when it ends.
                        GoalChoiceMenu(row: GoalSettingChoiceRules.shared.horizonRow(g: goal),
                                       sheet: GoalSettingChoiceRules.shared.horizonSheet(g: goal, today: model.todayEpochDay)) { name in
                            if let h = GoalSettingChoiceRules.shared.horizonNamed(g: goal, name: name),
                               let i = GoalRules.shared.HORIZONS.firstIndex(of: h) { model.setGoalHorizon(goal.id, index: i) }
                        }
                        Button("Finished") { model.finishGoal(goal.id) }
                            .mekaSlimPill(palette.accent, fill: palette.surfaceRaised)
                        Button("Delete", role: .destructive) { model.deleteGoal(goal.id) }
                            .mekaSlimPill(palette.critical, fill: palette.surfaceRaised)
                    }
                    .mekaSlimPill(palette.textPrimary, fill: palette.surfaceRaised)
                    if goal.counted {
                        Text("Progress counts itself from the habits, tasks and goals linked to this goal.")
                            .font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    }
                    GoalTodayView(goal: goal, palette: palette)
                    GoalDetailsView(goal: goal, all: all, palette: palette)
                    GoalNumberView(goal: goal, palette: palette)
                    MilestonesView(goal: goal, palette: palette)
                    BreakItDownView(goal: goal, palette: palette)
                }
                .transition(.opacity.combined(with: .move(edge: .top)))
            }
        }
        .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
        // Week 8, A13: a goal is a card, open or closed, as a habit is.
        .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surface))
        .lightCardEdge(palette)
        .transition(.opacity)
        // Progress bars fill on appear (Reduce Motion: shown at once).
        .onAppear {
            if reduceMotion { shown = fraction } else { withAnimation(MekaMotion.replan(reduced: false)) { shown = fraction } }
        }
        .onChange(of: goal.progressPct) { withAnimation(MekaMotion.replan(reduced: reduceMotion)) { shown = fraction } }
    }

    private var fraction: Double { min(1, max(0, Double(goal.progressPct) / 100)) }
}

/// Which of a goal's words is open in its sheet (walk-through week 5, A17).
private enum GoalWords: String, Identifiable {
    case target, why, step, link
    var id: String { rawValue }
}

/// Goals, properly, slice 1: done-by date, the goal it sits under, why it matters, Add a step and Link a task.
private struct GoalDetailsView: View {
    @Environment(CoreModel.self) private var model
    let goal: GoalItem
    let all: [GoalItem]
    let palette: MekaPalette
    @State private var editing: GoalWords?

    var body: some View {
        let R = GoalSettingChoiceRules.shared
        let today = model.todayEpochDay
        let parents = GoalRules.shared.parentChoices(goals: all, goalId: goal.id)
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            // Walk-through week 5, A17: "Done by · Mon 30 Nov" and "Under · Get fit", menus of the Fold's sheets.
            HStack(spacing: MekaSpace.l) {
                GoalChoiceMenu(row: R.dueRow(g: goal, today: today), sheet: R.dueSheet(g: goal, today: today)) { name in
                    if let pick = R.dueNamed(g: goal, today: today, name: name) { model.setGoalDue(goal.id, day: pick.day?.int64Value) }
                }
                if R.showsUnder(g: goal, parents: parents) {
                    GoalChoiceMenu(row: R.underRow(g: goal), sheet: R.underSheet(g: goal, parents: parents)) { name in
                        if let pick = R.underNamed(g: goal, parents: parents, name: name) { model.setGoalParent(goal.id, pick.goalId) }
                    }
                }
            }
            .font(MekaType.itemTitle).foregroundStyle(palette.accent) // type: ok (menu buttons, slice 4)
            // Walk-through week 5, A17: What done looks like and Why it matters are rows opening a sheet with the words
            // kept (Close · Save, Save disabled until they change; blank clears), not open boxes on the page.
            GoalAddRowButton(row: GoalTextRules.shared.targetRow(g: goal), palette: palette, inCard: true) { editing = .target }
            GoalAddRowButton(row: GoalTextRules.shared.whyRow(g: goal), palette: palette, inCard: true) { editing = .why }
            // Walk-through week 5, A17: "+ Add a step" is a row opening its sheet (the step becomes a task linked to the
            // goal), not an open box.
            GoalAddRowButton(row: GoalStepRules.shared.stepRow, palette: palette, inCard: true) { editing = .step }
            // Walk-through week 5, A17: "+ Link a task" is a row opening a sheet of your open tasks, not an open box.
            GoalAddRowButton(row: GoalLinkRules.shared.row(g: goal), palette: palette, inCard: true) { editing = .link }
        }
        .sheet(item: $editing) { kind in
            let T = GoalTextRules.shared
            let id = goal.id
            switch kind {
            case .target:
                LineAddSheet(sheet: T.targetSheet, palette: palette, initial: goal.target ?? "",
                             canAdd: { [saved = goal.target] in T.canSave(typed: $0, saved: saved, max: T.MAX_TARGET) },
                             close: { editing = nil }) { typed in model.setGoalTarget(id, typed) }
            case .why:
                LineAddSheet(sheet: T.whySheet, palette: palette, initial: goal.why ?? "",
                             canAdd: { [saved = goal.why] in T.canSave(typed: $0, saved: saved, max: T.MAX_WHY) },
                             close: { editing = nil }) { typed in model.setGoalWhy(id, typed) }
            case .step:
                let S = GoalStepRules.shared
                LineAddSheet(sheet: S.stepSheet, palette: palette,
                             canAdd: { S.canAddStep(typed: $0) },
                             close: { editing = nil }) { typed in
                    if let t = S.cleaned(typed: typed, max: S.MAX_STEP) { model.addGoalStep(id, t) }
                }
            case .link:
                GoalLinkSheet(goalID: id, titles: Dictionary(all.map { ($0.id, $0.title) }, uniquingKeysWith: { a, _ in a }),
                              palette: palette, close: { editing = nil })
            }
        }
    }
}

/// An open goal's Link a task sheet (walk-through week 5, A17): a field narrowing the list, your open tasks not on this
/// goal shown at once (one on another goal says so), a line when nothing is offered, Close · Link (disabled until a task
/// still offered is picked). Motion: the picked row's fill fades in (reduced motion: none beyond the sheet's own).
private struct GoalLinkSheet: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let goalID: String
    let titles: [String: String]
    let palette: MekaPalette
    let close: () -> Void
    @State private var query = ""
    @State private var picked: String?
    @State private var found: [MekaTask]?

    var body: some View {
        let R = GoalLinkRules.shared
        let offered = found ?? []
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(R.sheet.title).font(MekaType.nowTitle).foregroundStyle(palette.textPrimary)
            TextField(R.sheet.hint, text: $query).textFieldStyle(.roundedBorder).onSubmit(link)
                .accessibilityLabel(R.sheet.spokenHint)
            if let list = found, list.isEmpty {
                Text(R.emptyLine(query: query)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
            }
            ForEach(offered, id: \.id) { t in
                let lit = t.id == picked
                let line = R.taskLine(t: t, goalId: goalID, goalTitles: titles)
                Button { MekaHaptics.light(); picked = t.id } label: {
                    VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                        Text(t.title).font(MekaType.body).foregroundStyle(lit ? palette.onAccent : palette.textPrimary).lineLimit(2)
                        if let line { Text(line).font(MekaType.caption).foregroundStyle(lit ? palette.onAccent : palette.textSecondary) }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, MekaSpace.l).padding(.vertical, MekaSpace.m)
                    .background(lit ? palette.accent : palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel(R.spoken(t: t, line: line, picked: lit))
            }
            Text(R.sheet.note).font(MekaType.caption).foregroundStyle(palette.textTertiary).fixedSize(horizontal: false, vertical: true)
            HStack {
                Spacer()
                Button(GoalAddRules.shared.CLOSE, action: close).keyboardShortcut(.cancelAction)
                Button(R.sheet.addLabel, action: link).keyboardShortcut(.defaultAction)
                    .disabled(!R.canLink(picked: picked, offered: offered))
            }
        }
        .padding(MekaSpace.l)
        .frame(width: 420)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: picked)
        .task(id: query) {
            let q = query
            found = await model.goalLinkCandidates(goalID, q)
        }
    }

    private func link() {
        guard let id = picked, GoalLinkRules.shared.canLink(picked: id, offered: found ?? []) else { return }
        MekaHaptics.light()
        model.setTaskGoal(id, goalID)
        close()
    }
}

/// Goals, properly, slice 2: the goal's milestones with tick rings (a light haptic; they count towards the ring), Remove
/// with "Removed … · Undo" fading in under the list, and "Add a milestone…".
private struct MilestonesView: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let goal: GoalItem
    let palette: MekaPalette
    @State private var adding = false
    @State private var removed: String?

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(goal.milestones.isEmpty ? "Milestones" : "Milestones · \(goal.milestonesDone) of \(goal.milestones.count)")
                .font(MekaType.caption).foregroundStyle(palette.textTertiary)
            ForEach(goal.milestones, id: \.id) { m in
                HStack(spacing: MekaSpace.m) {
                    Button { model.setGoalMilestoneDone(m.id, !m.done) } label: {
                        TickRingView(done: m.done, palette: palette).frame(width: 18, height: 18).contentShape(Circle())
                    }
                    .buttonStyle(MekaPressStyle())
                    .accessibilityLabel((m.done ? "Untick " : "Tick ") + m.title)
                    Text(m.title).font(MekaType.rowTitle).foregroundStyle(m.done ? palette.textSecondary : palette.textPrimary)
                    Spacer()
                    Button("Remove") { remove(m.id) }
                        .mekaSlimPill(palette.textSecondary, fill: palette.surfaceRaised)
                }
                .transition(.opacity)
            }
            if let r = removed {
                HStack(spacing: MekaSpace.m) {
                    Text("Removed “\(r)”").font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    Button("Undo") { model.addGoalMilestone(goal.id, r); removed = nil }
                        .mekaSlimPill(palette.accent, fill: palette.surfaceRaised)
                }
                .transition(.opacity)
            }
            // Walk-through week 5, A17: "+ Add a milestone" is a row opening its sheet, not an open box; Add stays
            // disabled for a name the goal already has.
            if GoalStepRules.shared.showsMilestoneRow(g: goal) {
                GoalAddRowButton(row: GoalStepRules.shared.milestoneRow(g: goal), palette: palette, inCard: true) { adding = true }
            }
        }
        .sheet(isPresented: $adding) {
            let S = GoalStepRules.shared
            let id = goal.id
            LineAddSheet(sheet: S.milestoneSheet(g: goal), palette: palette,
                         canAdd: { [g = goal] in S.canAddMilestone(typed: $0, g: g) },
                         close: { adding = false }) { typed in
                if let t = S.cleaned(typed: typed, max: S.MAX_MILESTONE) { model.addGoalMilestone(id, t); removed = nil }
            }
        }
        .animation(MekaMotion.appear(reduced: reduceMotion), value: removed)
        .animation(MekaMotion.replan(reduced: reduceMotion), value: goal.milestones.map(\.id))
    }

    private func remove(_ id: String) {
        Task { removed = await model.removeGoalMilestone(id) }
    }
}

/// Goals, properly, slice 4: **Break it down** (approval only), the Mac twin of the Fold's `BreakItDown`. "✦ Break it
/// down" asks MEKA once; "Thinking it through…" fades in, then the proposed milestones and first steps, each with an
/// empty tick ring to tick (light haptic). Nothing is added until Keep; "Added … · Undo" fades in where they were. Not
/// now fades them away. Reduce Motion: cross-fades only (they're all fades).
private struct BreakItDownView: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let goal: GoalItem
    let palette: MekaPalette

    private enum Stage: Equatable {
        case idle, reading
        case offered(milestones: [String], steps: [String], line: String)
        case said(String, undo: Bool)
    }
    @State private var stage: Stage = .idle
    @State private var ticked: Set<String> = []
    @State private var kept: BreakdownKept?

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            switch stage {
            case .idle:
                Button("✦ " + GoalBreakdownRules.shared.ACTION) { ask() }
                    .mekaSlimPill(palette.accent, fill: palette.surfaceRaised)
                Text(GoalBreakdownRules.shared.HINT).font(MekaType.caption).foregroundStyle(palette.textTertiary)
            case .reading:
                Text(GoalBreakdownRules.shared.READING_LINE).font(MekaType.caption).foregroundStyle(palette.textSecondary)
            case .offered(let milestones, let steps, let line):
                Text(line).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                if !milestones.isEmpty {
                    Text(GoalBreakdownRules.shared.MILESTONES_LABEL).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    ForEach(milestones, id: \.self) { m in proposal(m, key: "m:" + m) }
                }
                if !steps.isEmpty {
                    Text(GoalBreakdownRules.shared.STEPS_LABEL).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    ForEach(steps, id: \.self) { t in proposal(t, key: "s:" + t) }
                }
                HStack(spacing: MekaSpace.xs) {
                    Button(GoalBreakdownRules.shared.keepLabel(ticked: Int32(ticked.count))) {
                        keep(milestones: milestones.filter { ticked.contains("m:" + $0) }, steps: steps.filter { ticked.contains("s:" + $0) })
                    }
                    .disabled(ticked.isEmpty)
                    Button(GoalBreakdownRules.shared.NOT_NOW) { MekaHaptics.tick(); stage = .idle }
                        .mekaSlimPill(palette.textPrimary, fill: palette.surfaceRaised)
                }
                .mekaSlimPill(palette.accent, fill: palette.surfaceRaised)
            case .said(let line, let undo):
                HStack(spacing: MekaSpace.m) {
                    Text(line).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    Button(undo ? "Undo" : "OK") {
                        if undo, let k = kept { kept = nil; model.undoBreakdown(k) }
                        stage = .idle
                    }
                    .mekaSlimPill(palette.accent, fill: palette.surfaceRaised)
                }
            }
        }
        .transition(.opacity)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: stage)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: ticked)
    }

    private func proposal(_ text: String, key: String) -> some View {
        let on = ticked.contains(key)
        return Button {
            MekaHaptics.light()
            if on { ticked.remove(key) } else { ticked.insert(key) }
        } label: {
            HStack(spacing: MekaSpace.m) {
                TickRingView(done: on, palette: palette).frame(width: 18, height: 18)
                Text(text).font(MekaType.body).foregroundStyle(palette.textPrimary)
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(MekaPressStyle())
        .accessibilityLabel((on ? "Don't keep " : "Keep ") + text)
    }

    private func ask() {
        MekaHaptics.light()
        stage = .reading
        ticked = []
        let gid = goal.id
        Task {
            switch await model.breakDownGoal(gid) {
            case .offered(let m, let s, let line): stage = .offered(milestones: m, steps: s, line: line)
            case .said(let line): stage = .said(line, undo: false)
            }
        }
    }

    private func keep(milestones: [String], steps: [String]) {
        let gid = goal.id
        Task {
            if let k = await model.keepBreakdown(gid, milestones: milestones, steps: steps) {
                kept = k.isEmpty ? nil : k
                stage = .said(k.line, undo: !k.isEmpty)
            } else {
                stage = .idle
            }
        }
    }
}

/// Goals, properly, slice 3: a numeric goal. The number to reach ("£2,000", "12 books"), then the chart (it draws on
/// from the left; Reduce Motion: at once), "Add to it" (+200, -1, =1200) with Undo, the latest updates with Remove, and
/// a habit whose ticks add 1. Walk-through week 5, A17: Number to reach and Add to it are rows opening sheets
/// (GoalNumberRules), not open boxes; a line that isn't a number keeps its sheet open and says so under it.
private struct GoalNumberView: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let goal: GoalItem
    let palette: MekaPalette
    @State private var editing: GoalNumberSheetKind?
    @State private var updateLine: String?
    @State private var undoID: String?

    var body: some View {
        let metric = goal.metric
        let N = GoalNumberRules.shared
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            GoalAddRowButton(row: N.numberRow(g: goal), palette: palette, inCard: true) { editing = .number }
            if let m = metric {
                // Money manager (6): a £ goal that follows a Money account says so (linked in Money, behind Touch ID).
                if let l = m.moneyLine {
                    Text(l).font(MekaType.caption).foregroundStyle(palette.accent).fixedSize(horizontal: false, vertical: true)
                        .transition(.opacity)
                }
                MetricChartView(metric: m, today: model.todayEpochDay, palette: palette)
                    .frame(height: 48)
                GoalAddRowButton(row: N.addRow(m: m), palette: palette, inCard: true) { editing = .add }
                if let line = updateLine {
                    HStack(spacing: MekaSpace.m) {
                        Text(line).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        if let id = undoID {
                            Button("Undo") { model.removeGoalUpdate(id); updateLine = nil; undoID = nil }
                                .mekaSlimPill(palette.accent, fill: palette.surfaceRaised)
                        }
                    }
                    .transition(.opacity)
                }
                ForEach(m.recent, id: \.id) { e in
                    HStack(spacing: MekaSpace.m) {
                        Text(e.label).font(MekaType.body).foregroundStyle(palette.textPrimary)
                        Spacer()
                        Button("Remove") { model.removeGoalUpdate(e.id) }
                            .mekaSlimPill(palette.textSecondary, fill: palette.surfaceRaised)
                    }
                    .transition(.opacity)
                }
                let habits = model.goals?.habits ?? []
                if !habits.isEmpty {
                    // Walk-through week 5, A17: "Counts a habit · Swim", a menu of the Fold's sheet.
                    GoalChoiceMenu(row: GoalSettingChoiceRules.shared.habitRow(g: goal, habits: habits),
                                   sheet: GoalSettingChoiceRules.shared.habitSheet(g: goal, habits: habits)) { name in
                        if let pick = GoalSettingChoiceRules.shared.habitNamed(g: goal, habits: habits, name: name) {
                            model.setGoalNumberHabit(goal.id, pick.habitId)
                        }
                    }
                    .font(MekaType.itemTitle).foregroundStyle(palette.accent) // type: ok (menu buttons, slice 4)
                }
                Button("Stop counting a number") { stopCounting() }
                    .mekaSlimPill(palette.textSecondary, fill: palette.surfaceRaised)
            }
        }
        .sheet(item: $editing) { kind in
            let gid = goal.id
            switch kind {
            case .number:
                CheckedLineSheet(
                    sheet: N.numberSheet(g: goal), palette: palette, initial: N.numberInitial(g: goal),
                    canSave: { [goal] in N.canSaveNumber(typed: $0, g: goal) },
                    close: { editing = nil }
                ) { typed in
                    await model.setGoalNumber(gid, typed) ? nil : N.NOT_A_NUMBER
                }
            case .add:
                if let m = metric {
                    CheckedLineSheet(
                        sheet: N.addSheet(m: m), palette: palette, initial: "",
                        canSave: { N.canAdd(typed: $0) },
                        close: { editing = nil }
                    ) { typed in
                        switch await model.addGoalUpdate(gid, typed) {
                        case .added(let id): updateLine = N.addedLine(typed: typed, changed: true); undoID = id; return nil
                        case .noChange: updateLine = N.addedLine(typed: typed, changed: false); undoID = nil; return nil
                        case .notANumber: return N.NOT_AN_UPDATE
                        }
                    }
                }
            }
        }
        .animation(MekaMotion.appear(reduced: reduceMotion), value: updateLine)
        .animation(MekaMotion.replan(reduced: reduceMotion), value: metric?.recent.map(\.id) ?? [])
    }

    private func stopCounting() {
        let gid = goal.id
        Task { _ = await model.setGoalNumber(gid, "") }
    }
}

/// Which of a number goal's sheets is open (walk-through week 5, A17).
private enum GoalNumberSheetKind: String, Identifiable {
    case number, add
    var id: String { rawValue }
}

/// A sheet whose line is checked before it goes, the Mac twin of the Fold's `CheckedLineSheetView` (walk-through week 5,
/// A17): it starts with [initial]; Save/Add is disabled until [canSave] and while the line is checked; [submit] returns
/// what was wrong (the sheet stays open with the words, the problem under the field in the critical colour) or nil (it
/// closes). Typing clears the problem. Only Strings cross to the core. Calendars' Rename uses it too.
struct CheckedLineSheet: View {
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let sheet: GoalAddSheet
    let palette: MekaPalette
    let initial: String
    let canSave: (String) -> Bool
    let close: () -> Void
    let submit: (String) async -> String?
    @State private var line = ""
    @State private var busy = false
    @State private var problem: String?

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(sheet.title).font(MekaType.nowTitle).foregroundStyle(palette.textPrimary)
            TextField(sheet.hint, text: $line).textFieldStyle(.roundedBorder).onSubmit(save)
                .accessibilityLabel(sheet.spokenHint)
                .onChange(of: line) { _, _ in problem = nil }
            if let problem {
                Text(LoneWordGlue.shared.kept(line: problem)).font(MekaType.caption).foregroundStyle(palette.critical)
                    .fixedSize(horizontal: false, vertical: true)
                    .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
            Text(LoneWordGlue.shared.kept(line: sheet.note)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                .fixedSize(horizontal: false, vertical: true)
            HStack {
                Spacer()
                Button(GoalAddRules.shared.CLOSE, action: close).keyboardShortcut(.cancelAction)
                Button(sheet.addLabel, action: save).keyboardShortcut(.defaultAction)
                    .disabled(busy || !canSave(line))
            }
        }
        .padding(MekaSpace.l)
        .frame(width: 420)
        .background(palette.surface)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: problem)
        .onAppear { if line.isEmpty { line = initial } }
    }

    private func save() {
        let typed = line.trimmingCharacters(in: .whitespaces)
        guard !busy, canSave(line) else { return }
        busy = true
        Task {
            let said = await submit(typed)
            busy = false
            if let said { problem = said; MekaHaptics.tick() } else { MekaHaptics.light(); close() }
        }
    }
}

/// The number's chart, the Mac twin of the Fold's `MetricChart`: its line in the accent, the pace line and the target
/// faint and dashed; the line draws on from the left on appear (Reduce Motion: at once).
private struct MetricChartView: View {
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let metric: GoalMetric
    let today: Int64
    let palette: MekaPalette
    @State private var reveal: CGFloat = 0

    var body: some View {
        let plot = GoalMetricRules.shared.plot(m: metric, today: today)
        GeometryReader { geo in
            let w = geo.size.width, h = geo.size.height
            let at: (PlotPoint) -> CGPoint = { p in CGPoint(x: CGFloat(p.x) * w, y: h - CGFloat(p.y) * h) }
            ZStack {
                Path { p in
                    let y = h - CGFloat(plot.targetY) * h
                    p.move(to: CGPoint(x: 0, y: y)); p.addLine(to: CGPoint(x: w, y: y))
                }
                .stroke(palette.surfaceRaised, style: StrokeStyle(lineWidth: 1, dash: [4, 4]))
                if plot.pace.count == 2 {
                    Path { p in p.move(to: at(plot.pace[0])); p.addLine(to: at(plot.pace[1])) }
                        .stroke(palette.textTertiary, style: StrokeStyle(lineWidth: 1, dash: [4, 4]))
                }
                if let first = plot.line.first, let last = plot.line.last {
                    Path { p in
                        p.move(to: at(first))
                        for pt in plot.line.dropFirst() { p.addLine(to: at(pt)) }
                    }
                    .trim(from: 0, to: reveal)
                    .stroke(palette.accent, style: StrokeStyle(lineWidth: 2, lineCap: .round, lineJoin: .round))
                    Circle().fill(palette.accent).frame(width: 6, height: 6).position(at(last)).opacity(reveal >= 1 ? 1 : 0)
                }
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Chart: \(metric.line)" + (metric.paceLine.map { ", \($0)" } ?? ""))
        .onAppear {
            if reduceMotion { reveal = 1 } else { withAnimation(MekaMotion.replan(reduced: false)) { reveal = 1 } }
        }
    }
}

/// Walk-through week 5, A17: "+ New habit" / "+ New goal" is one row opening a sheet, not an open box on the page.
struct GoalAddRowButton: View {
    @Environment(\.isEnabled) private var isEnabled
    let row: GoalAddRow
    let palette: MekaPalette
    /// Walk-through 2026-12-06 A15: false on a page whose one gold is another button; the label then reads in the strong ink.
    var gold: Bool = true
    /// On the page the row draws the cards' edge in Light (walk-through 2026-12-13, A11); inside an open card, none.
    var inCard: Bool = false
    /// The padding under the row's words: smaller when its card carries a line under it (the Train queue's said line).
    var bottomPadding: CGFloat = MekaSpace.m
    let open: () -> Void

    var body: some View {
        Button(action: open) {
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                // A row that can't open yet (Watch with no server) is dimmed, not lit gold (walk-through week 6, A13).
                Text(row.label).font(MekaType.rowTitle)
                    .foregroundStyle(!isEnabled ? palette.textTertiary : gold ? palette.accent : palette.textPrimary)
                Text(row.line).font(MekaType.caption).foregroundStyle(palette.textSecondary)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, MekaSpace.l).padding(.top, MekaSpace.m).padding(.bottom, bottomPadding)
            .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
            .overlay { if !inCard { Color.clear.lightCardEdge(palette) } }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(GoalAddRules.shared.rowSpoken(row: row))
    }
}

private struct AddHabitRow: View {
    @Environment(CoreModel.self) private var model
    let palette: MekaPalette
    /// The page's one gold unless the import card's Add has it (GoalsPageGold).
    let gold: Bool
    @State private var open = false

    var body: some View {
        GoalAddRowButton(row: GoalAddRules.shared.habitRow, palette: palette, gold: gold) { open = true }
            .sheet(isPresented: $open) { HabitAddSheet(palette: palette) { open = false } }
    }
}

private struct HabitAddSheet: View {
    @Environment(CoreModel.self) private var model
    let palette: MekaPalette
    let close: () -> Void
    @State private var title = ""
    @State private var perWeek = Int(GoalAddRules.shared.DEFAULT_PER_WEEK)
    @State private var timing: HabitTiming = GoalAddRules.shared.DEFAULT_TIMING

    var body: some View {
        let sheet = GoalAddRules.shared.habitSheet
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(sheet.title).font(MekaType.nowTitle).foregroundStyle(palette.textPrimary)
            TextField(sheet.hint, text: $title).textFieldStyle(.roundedBorder).onSubmit(add)
                .accessibilityLabel(sheet.spokenHint)
            Picker(GoalAddRules.shared.HOW_OFTEN, selection: $perWeek) {
                ForEach(GoalRules.shared.TARGET_CHOICES, id: \.perWeek) { c in Text(c.label).tag(Int(c.perWeek)) }
            }
            .fixedSize()
            Picker(GoalAddRules.shared.WHEN, selection: $timing) {
                ForEach(GoalsScreen.timings, id: \.self) { t in Text(GoalRules.shared.timingLabel(t: t)).tag(t) }
            }
            .fixedSize()
            Text(sheet.note).font(MekaType.caption).foregroundStyle(palette.textTertiary).fixedSize(horizontal: false, vertical: true)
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
        model.addHabit(t, perWeek: perWeek, timing: timing)
        close()
    }
}

private struct AddGoalRow: View {
    @Environment(CoreModel.self) private var model
    let palette: MekaPalette
    @State private var open = false

    var body: some View {
        GoalAddRowButton(row: GoalAddRules.shared.goalRow, palette: palette, gold: GoalsPageGold.shared.ADD_ROW_IS_GOLD) { open = true }
            .sheet(isPresented: $open) { GoalAddSheetView(palette: palette) { open = false } }
    }
}

/// Goals with habits, step 3: **Plan my goals**, the Mac twin of the Fold's `GoalPlanSheetView`. The row opens a sheet
/// with a few lines for the outline; Read it reads it on the device and the proposals fade in under it as Break it down's
/// tickable rows (all ticked; indented under their goal; unticking a goal unticks what's under it). Changing the outline
/// fades them away. Keep adds the ticked rows and closes the sheet; "Added … · Undo" shows under the row. Only Strings
/// cross to the core. Reduce Motion: fades only.
private struct PlanGoalsRow: View {
    @Environment(CoreModel.self) private var model
    let palette: MekaPalette
    @State private var open = false
    @State private var kept: GoalPlanKept?

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            GoalAddRowButton(row: GoalPlanRules.shared.row, palette: palette, gold: GoalsPageGold.shared.ADD_ROW_IS_GOLD) { open = true }
            if let k = kept {
                HStack(spacing: MekaSpace.m) {
                    Text(k.line).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    Button("Undo") { kept = nil; model.undoGoalPlan(k) }
                        .mekaSlimPill(palette.textPrimary, fill: palette.surfaceRaised)
                        .accessibilityLabel("Undo: " + k.line)
                }
                .transition(.opacity)
            }
        }
        .sheet(isPresented: $open) {
            GoalPlanSheet(palette: palette, close: { open = false }) { k in if !k.isEmpty { kept = k } }
        }
    }
}

private struct GoalPlanSheet: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    let close: () -> Void
    let onKept: (GoalPlanKept) -> Void
    @State private var outline = ""
    @State private var plan: GoalPlan?
    @State private var ticked: Set<String> = []
    @State private var busy = false

    var body: some View {
        let R = GoalPlanRules.shared
        let sheet = R.sheet
        let read = plan.map { !$0.isEmpty } ?? false
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(sheet.title).font(MekaType.nowTitle).foregroundStyle(palette.textPrimary)
            ZStack(alignment: .topLeading) {
                if outline.isEmpty {
                    Text(sheet.hint).font(MekaType.body).foregroundStyle(palette.textTertiary)
                        .padding(.horizontal, MekaSpace.xxs).allowsHitTesting(false)
                }
                TextEditor(text: $outline).font(MekaType.body).scrollContentBackground(.hidden)
                    .accessibilityLabel(sheet.spokenHint)
            }
            .frame(height: 150)
            .padding(MekaSpace.xs)
            .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
            .onChange(of: outline) { _, _ in plan = nil; ticked = [] }
            if let p = plan {
                ScrollView {
                    VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                        if p.isEmpty {
                            Text(R.NOTHING_LINE).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        } else {
                            Text(R.readyLine(plan: p)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                            ForEach(Array(p.rows.enumerated()), id: \.element.key) { i, r in
                                if let label = section(p.rows, i) {
                                    Text(label).font(MekaType.caption).foregroundStyle(palette.textTertiary).padding(.top, MekaSpace.xs)
                                }
                                row(r, plan: p)
                            }
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .frame(maxHeight: 320)
                .transition(.opacity)
            }
            Text(LoneWordGlue.shared.kept(line: sheet.note)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                .fixedSize(horizontal: false, vertical: true)
            HStack {
                Spacer()
                Button(GoalAddRules.shared.CLOSE, action: close).keyboardShortcut(.cancelAction)
                Button(R.buttonLabel(read: read, ticked: Int32(ticked.count)), action: go).keyboardShortcut(.defaultAction)
                    .disabled(busy || (read ? ticked.isEmpty : outline.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty))
            }
        }
        .padding(MekaSpace.l)
        .frame(width: 480)
        .background(palette.surface)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: plan == nil)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: ticked)
    }

    /// The label above a top row when it starts a new kind (Goals, Tasks not under a goal, Habits not under a goal).
    private func section(_ rows: [GoalPlanRow], _ i: Int) -> String? {
        let R = GoalPlanRules.shared
        func label(_ r: GoalPlanRow) -> String? {
            guard r.parentKey == nil else { return nil }
            return r.isGoal ? R.GOALS_LABEL : r.isTask ? R.LOOSE_TASKS_LABEL : R.LOOSE_HABITS_LABEL
        }
        guard let mine = label(rows[i]) else { return nil }
        let before = rows[..<i].compactMap(label).last
        return before == mine ? nil : mine
    }

    private func row(_ r: GoalPlanRow, plan p: GoalPlan) -> some View {
        let on = ticked.contains(r.key)
        return Button {
            MekaHaptics.light()
            ticked = GoalPlanRules.shared.toggle(plan: p, ticked: ticked, key: r.key)
        } label: {
            HStack(spacing: MekaSpace.m) {
                TickRingView(done: on, palette: palette).frame(width: 18, height: 18)
                VStack(alignment: .leading, spacing: 0) {
                    Text(r.title).font(r.isGoal ? MekaType.cardTitle : MekaType.rowTitle).foregroundStyle(palette.textPrimary)
                    Text(r.meta).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                }
            }
            .padding(.leading, MekaSpace.l * CGFloat(r.depth))
            .contentShape(Rectangle())
        }
        .buttonStyle(MekaPressStyle())
        .accessibilityLabel((on ? "Don't keep " : "Keep ") + r.title + ", " + r.meta)
    }

    private func go() {
        guard !busy else { return }
        busy = true
        let text = outline
        if let p = plan, !p.isEmpty {
            let keys = Array(ticked)
            Task {
                let k = await model.keepGoalPlan(text, ticked: keys)
                busy = false
                if let k { onKept(k); close() }
            }
        } else {
            Task {
                let p = await model.readGoalPlan(text)
                plan = p
                ticked = p.map { GoalPlanRules.shared.allKeys(plan: $0) } ?? []
                busy = false
            }
        }
    }
}

private struct GoalAddSheetView: View {
    @Environment(CoreModel.self) private var model
    let palette: MekaPalette
    let close: () -> Void
    @State private var title = ""
    @State private var target = ""
    @State private var horizon = Int(GoalRules.shared.HORIZONS.firstIndex(of: GoalAddRules.shared.DEFAULT_HORIZON) ?? 1)

    var body: some View {
        let sheet = GoalAddRules.shared.goalSheet
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(sheet.title).font(MekaType.nowTitle).foregroundStyle(palette.textPrimary)
            TextField(sheet.hint, text: $title).textFieldStyle(.roundedBorder).onSubmit(add)
                .accessibilityLabel(sheet.spokenHint)
            TextField(GoalAddRules.shared.DONE_LOOKS_LIKE, text: $target).textFieldStyle(.roundedBorder).onSubmit(add)
            Picker(GoalAddRules.shared.HORIZON, selection: $horizon) {
                ForEach(0..<GoalRules.shared.HORIZONS.count, id: \.self) { i in
                    Text(GoalRules.shared.horizonLabel(h: GoalRules.shared.horizonAt(index: Int32(i)))).tag(i)
                }
            }
            .fixedSize()
            Text(sheet.note).font(MekaType.caption).foregroundStyle(palette.textTertiary).fixedSize(horizontal: false, vertical: true)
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
        model.addGoal(t, target: GoalAddRules.shared.cleanedTarget(target: target), horizonIndex: horizon)
        close()
    }
}

/// Goal row in the task detail: which goal this task counts towards. Shown once a goal exists.
struct GoalMenu: View {
    @Environment(CoreModel.self) private var model
    let task: MekaTask
    let palette: MekaPalette

    var body: some View {
        let goals = model.goals?.goals ?? []
        if !goals.isEmpty || task.goalId != nil {
            Menu {
                Button("No goal") { model.setTaskGoal(task.id, nil) }
                ForEach(goals, id: \.id) { g in
                    Button {
                        model.setTaskGoal(task.id, g.id)
                    } label: {
                        if g.id == task.goalId { Label(g.title, systemImage: "checkmark") } else { Text(g.title) }
                    }
                }
            } label: {
                HStack {
                    Text("Goal").font(MekaType.rowTitle).foregroundStyle(palette.textPrimary)
                    Spacer()
                    Text(goals.first { $0.id == task.goalId }?.title ?? "No goal").font(MekaType.itemMeta)
                        .foregroundStyle(task.goalId == nil ? palette.textSecondary : (TaskSheetGold.shared.VALUE_IS_GOLD ? palette.accent : palette.textPrimary))
                }
            }
            .menuStyle(.borderlessButton)
            .menuIndicator(.hidden)
            .padding(.top, MekaSpace.m)
        }
    }
}

/// An N-a-week habit's week (Fold review 2026-10-09 13:45, item 1), the Mac twin of the Fold's `WeekSlots`: one ring
/// per go this week, filled as they're done, then the week's days as faint ticks only where it was done, so a day off
/// never reads as a miss.
struct WeekSlotsView: View {
    let filled: Int
    let total: Int
    let week: [Bool]
    let palette: MekaPalette
    let reduceMotion: Bool

    var body: some View {
        HStack(spacing: MekaSpace.xs) {
            HStack(spacing: 3) { // rhythm: ok (the slot rings are one mark)
                ForEach(0..<max(total, 0), id: \.self) { i in
                    let on = i < filled
                    let lit = palette.goalsInk(GoalsPageGold.shared.RING_IS_GOLD)
                    Circle().fill(on ? lit : Color.clear)
                        .overlay(Circle().strokeBorder(on ? lit : palette.textTertiary, lineWidth: 1.5))
                        .frame(width: 9, height: 9)
                }
            }
            HStack(spacing: 2) { // rhythm: ok (the day ticks are one mark)
                ForEach(Array(week.enumerated()), id: \.offset) { _, on in
                    Circle().fill(on ? palette.textTertiary : Color.clear).frame(width: 4, height: 4)
                }
            }
        }
        .animation(MekaMotion.complete(reduced: reduceMotion), value: filled)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(filled) of \(total) this week")
    }
}

/// Goals' MONEY CHALLENGES (Money manager 15): each challenge he set in Money with its streak, in the strong ink while a run is going.
/// No amounts, so it needs no Touch ID; clicking a row opens Money, which asks for it.
private struct MoneyStreaksSection: View {
    let streaks: MoneyStreaksView
    let palette: MekaPalette
    let open: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            SectionLabel(streaks.head, palette)
            ForEach(streaks.rows, id: \.key) { row in
                MoneyStreakRow(row: row, palette: palette, open: open)
            }
            if let note = streaks.note {
                Text(note).font(MekaType.caption).foregroundStyle(palette.textTertiary)
            }
            Text(streaks.foot).font(MekaType.caption).foregroundStyle(palette.textTertiary)
        }
    }
}

private struct MoneyStreakRow: View {
    let row: MoneyStreak
    let palette: MekaPalette
    let open: () -> Void

    var body: some View {
        let lineColor: Color = row.lit ? palette.goalsInk(GoalsPageGold.shared.LINE_IS_GOLD) : palette.textSecondary
        Button(action: open) {
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                Text(row.title).font(MekaType.body).foregroundStyle(palette.textPrimary)
                Text(row.line).font(MekaType.itemMeta).foregroundStyle(lineColor).contentTransition(.opacity)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .contentShape(Rectangle())
        }
        .buttonStyle(MekaPressStyle())
        .accessibilityLabel(row.spoken)
    }
}

/// Goals' READING GOAL (reading and learning, slice 4): the year's goal, how many so far and the pace, in the strong ink on pace.
private struct ReadingGoalSection: View {
    let goal: ReadingGoalView
    let palette: MekaPalette
    let open: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            SectionLabel(ReadingGoalRules.shared.HEAD, palette)
            Button(action: open) {
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    HStack {
                        Text(goal.title).font(MekaType.body).foregroundStyle(palette.textPrimary)
                        Spacer()
                        Text(goal.count).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary).contentTransition(.opacity)
                    }
                    Text(goal.line).font(MekaType.itemMeta)
                        .foregroundStyle(goal.lit ? palette.goalsInk(GoalsPageGold.shared.LINE_IS_GOLD) : palette.textSecondary)
                        .contentTransition(.opacity)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .contentShape(Rectangle())
            }
            .buttonStyle(MekaPressStyle())
            .accessibilityLabel(goal.spoken)
            Text(ReadingGoalRules.shared.FOOT).font(MekaType.caption).foregroundStyle(palette.textTertiary)
        }
    }
}
