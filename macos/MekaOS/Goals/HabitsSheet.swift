@preconcurrency import MekaKit
import SwiftUI

/// HABITS, its own sheet on the Mac (Habits screen slice 2, the approved design `docs/design/habits/Habits.dc.html`,
/// like the Fold's HabitsPage): seven days ending today (click one to mark an earlier day), the day's "3 of 8 done"
/// with a bar and the best streak, a Showing row whose menu picks the list (walk-through 2026-12-01 A19), the
/// habits boxed by list, each Do (plus) or Avoid (barred circle) with its streak and the strip's seven dots, and one
/// 44 pt circle cycling done (green tick) → missed (red cross) → clear. Clicking a habit unfolds its four weeks, Reminder, Do or avoid
/// and List (a row each with a menu of its choices; week 5 A17, they were chips) and Remove (click twice). + Add unfolds a form: name, Do or Avoid, list, days a week. Every word comes from core
/// HabitBoardRules, so both apps say the same.
///
/// Motion: the sheet scale-fades (system); the parts appear in the stagger; the day pill blends to brass; the bars
/// grow on the replan spring; the circle pops (spring) as its tick or cross cross-fades in, a light haptic for done
/// and a tick for missed and clear; a row's settings and the add form unfold on the expand spring; the toast rises.
/// Clicks show at once (drawn over the core's goals until the call returns). Reduce Motion: cross-fades, no pop.
struct HabitsSheet: View {
    @Environment(\.colorScheme) private var scheme
    @Environment(\.dismiss) private var dismiss
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    /// 0–6 along the strip; 6 is today (HabitBoardRules.DAYS - 1).
    @State private var day = 6
    /// The list showing: HabitBoardRules.ALL to start.
    @State private var list = "All"
    @State private var open: String?
    @State private var removing: String?
    /// The add form: nil when folded, else whether it names a new list.
    @State private var adding: Bool?
    @State private var toast: String?
    @State private var toastSeq = 0

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.m) {
            if let b = model.habitBoard(selected: day, list: list) {
                ScrollView {
                    content(b).padding(MekaSpace.l)
                }
                .frame(minHeight: 420, maxHeight: 680)
                .overlay(alignment: .bottom) { toastView }
            } else {
                Text("Navilife is still starting.").font(MekaType.body).foregroundStyle(palette.textSecondary)
                    .padding(MekaSpace.l)
            }
            HStack {
                Spacer()
                Button("Done") { dismiss() }.keyboardShortcut(.defaultAction)
            }
            .padding([.horizontal, .bottom], MekaSpace.l)
        }
        .frame(width: 560)
        .background(palette.background)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: open)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: adding)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: removing)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: toast)
    }

    @ViewBuilder
    private func content(_ b: HabitBoard) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.m) {
            HStack {
                Text("Habits").font(MekaType.pageTitle).tracking(MekaType.pageTitleTracking).foregroundStyle(palette.textPrimary)
                    .accessibilityAddTraits(.isHeader)
                Spacer()
                // Walk-through 2026-12-01 A16: on a blank board the empty card's "Add a habit" is the one gold action.
                // Walk-through 2026-12-06 A15: a blank board's empty card holds the one add, so + Add isn't drawn beside it.
                if LifePageRules.shared.addShown(emptyCardAdds: HabitBoardRules.shared.blank(board: b)) {
                    LifeAddButton(quiet: false, palette: palette) { adding = adding == false ? nil : false }
                        .accessibilityLabel("Add a habit")
                        .transition(.opacity)
                }
            }
            .staggeredAppear(0)
            if let newList = adding {
                HabitAddForm(newList: newList, lists: b.lists, start: defaultList, palette: palette) { added, made in
                    adding = nil
                    if let made { list = made }
                    show("Added \(added)")
                }
                .id(newList)
                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
            if HabitBoardRules.shared.blank(board: b) {
                // Walk-through 2026-11-22 A15: a blank board says it once, in one raised card whose button unfolds the
                // new habit's form (as + Add does); no day tiles, summary, chips or hint until the first habit is added.
                if adding == nil {
                    LifeEmptyCard(line: HabitBoardRules.shared.EMPTY_LINE, button: HabitBoardRules.shared.ADD_FIRST, palette: palette) {
                        withAnimation(MekaMotion.expand(reduced: reduceMotion)) { adding = false }
                    }
                    .transition(.opacity)
                    .staggeredAppear(1)
                }
            } else {
                days(b).staggeredAppear(1)
                summary(b).staggeredAppear(2)
                showing(b).staggeredAppear(3)
            }
            ForEach(b.groups, id: \.title) { g in
                group(g, lists: b.lists, day: b.selectedDay, today: b.days.last?.day ?? b.selectedDay).staggeredAppear(4)
            }
            if !b.empty {
                Text(HabitBoardRules.shared.HINT + " · click a habit to change it")
                    .font(MekaType.micro).foregroundStyle(palette.textTertiary)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
    }

    /// The list a new habit goes in: the chip he's on, else All day.
    private var defaultList: String { list == HabitBoardRules.shared.ALL ? HabitBoardRules.shared.ALL_DAY : list }

    // MARK: The day strip

    private func days(_ b: HabitBoard) -> some View {
        HStack(spacing: MekaSpace.xxs) {
            ForEach(Array(b.days.enumerated()), id: \.offset) { i, d in
                // Walk-through 2026-12-06 A15: + Add is the page's one gold; the selected day is the raised fill
                // ringed in the strong ink and every bar reads in the strong ink.
                let gold = d.selected && HabitBoardRules.shared.DAY_IS_GOLD
                let ink = gold ? palette.onAccent : palette.textPrimary
                Button {
                    MekaHaptics.tick()
                    day = i
                    open = nil
                } label: {
                    VStack(spacing: MekaSpace.xxs) {
                        Text(d.weekday).font(MekaType.micro).foregroundStyle(ink)
                        Text("\(d.dayOfMonth)").font(MekaType.metaStrong).foregroundStyle(ink)
                        // A19: a day with no habits counted keeps the bar's space but draws no empty track.
                        HabitBar(share: Double(d.pct) / 100, track: d.showsBar ? ink.opacity(0.2) : .clear, fill: d.selected ? ink : habitInk(HabitBoardRules.shared.BAR_IS_GOLD))
                            .frame(width: 22, height: 3)
                    }
                    .frame(maxWidth: .infinity, minHeight: 62)
                    .background(RoundedRectangle(cornerRadius: MekaRadius.s).fill(gold ? palette.accent : d.selected ? palette.surfaceRaised : palette.surface))
                    .overlay(RoundedRectangle(cornerRadius: MekaRadius.s).stroke(d.selected && !gold ? palette.textPrimary : (palette.pillEdge(dark: scheme == .dark) ?? .clear), lineWidth: d.selected ? 1.5 : 1))
                    .contentShape(RoundedRectangle(cornerRadius: MekaRadius.s))
                    .animation(MekaMotion.appear(reduced: reduceMotion), value: d.selected)
                }
                .buttonStyle(MekaPressStyle())
                .accessibilityLabel(d.label)
                .accessibilityAddTraits(d.selected ? .isSelected : [])
            }
        }
    }

    /// Walk-through 2026-12-06 A15: a Habits mark gold only if its rule says so (`HabitBoardRules.gold`); else the strong ink.
    private func habitInk(_ gold: Bool) -> Color { gold ? palette.accent : palette.textPrimary }

    private func summary(_ b: HabitBoard) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            HStack {
                Text(b.doneLine).font(MekaType.metaStrong).foregroundStyle(palette.textPrimary)
                    .contentTransition(.opacity)
                Spacer()
                if let streak = b.streakLine {
                    Text(streak).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                }
            }
            // A19: no empty track under "No habits yet"; the bar appears once a habit counts that day.
            if b.showsBar {
                HabitBar(share: Double(b.pct) / 100, track: palette.barTrack(dark: scheme == .dark), fill: habitInk(HabitBoardRules.shared.BAR_IS_GOLD))
                    .frame(height: 5)
                    .animation(MekaMotion.replan(reduced: reduceMotion), value: b.pct)
                    .transition(.opacity)
            }
        }
        .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
        .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surface))
        .lightCardEdge(palette)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: b.showsBar)
        .accessibilityElement(children: .combine)
    }

    /// Walk-through 2026-12-01 A19: no open chip row; which list shows is one row whose menu lists each list, saying
    /// what it shows and how many habits, with + New list last (it unfolds the new list's form, as the chip did).
    private func showing(_ b: HabitBoard) -> some View {
        let rules = HabitShowChoiceRules.shared
        return settingRow(rules.row(b: b), sheet: rules.sheet(b: b)) { name in
            guard let pick = rules.named(b: b, name: name) else { return }
            if pick == rules.NEW_LIST {
                adding = true
            } else {
                list = pick
                open = nil
            }
        } trailing: { EmptyView() }
    }

    // MARK: A list's box

    private func group(_ g: HabitBoardGroup, lists: [String], day: Int64, today: Int64) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: MekaSpace.xs) {
                Text(g.title).font(MekaType.metaStrong).foregroundStyle(palette.textPrimary)
                    .accessibilityAddTraits(.isHeader)
                if !g.count.isEmpty {
                    Text(g.count).font(MekaType.micro).foregroundStyle(palette.textSecondary)
                        .padding(.horizontal, MekaSpace.xs).padding(.vertical, MekaSpace.xxs)
                        .background(palette.surfaceRaised, in: Capsule())
                }
                Spacer()
                if !g.whenLine.isEmpty {
                    Text(g.whenLine).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                }
            }
            .padding(.vertical, MekaSpace.xxs)
            ForEach(Array(g.rows.enumerated()), id: \.element.id) { i, r in
                if i > 0 { Rectangle().fill(palette.hairline).frame(height: 1) }
                HabitBoardRowView(row: r, palette: palette, onOpen: {
                    MekaHaptics.tick()
                    removing = nil
                    open = open == r.id ? nil : r.id
                }, onMark: {
                    if let said = model.markHabit(r.id, day: day, from: r.mark) { show(said) }
                })
                if open == r.id {
                    settings(r, lists: lists, today: today)
                        .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
                }
            }
        }
        .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
        .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surface))
        .lightCardEdge(palette)
    }

    /// A habit's settings: its four weeks, the reminder, Do or Avoid, its list, and Remove (a second click removes it
    /// and its days).
    private func settings(_ r: HabitBoardRow, lists: [String], today: Int64) -> some View {
        let rules = HabitSettingChoiceRules.shared
        return VStack(alignment: .leading, spacing: MekaSpace.xs) {
            HabitHistoryGrid(history: r.history, palette: palette)
            // Walk-through week 5, A17: no open chip rows; Reminder, Do or avoid and List are rows with a menu of
            // their choices (built from the core's sheets), the reminder's time stepper beside its menu while it's on.
            settingRow(rules.reminderRow(r: r), sheet: rules.reminderSheet(r: r)) { name in
                guard let pick = rules.reminderNamed(r: r, name: name) else { return }
                let m = pick.minute.map { Int($0.int32Value) }
                model.setHabitReminder(r.id, m)
                show(m.map { HabitTime.line($0) } ?? HabitBoardRules.shared.NO_REMINDER)
            } trailing: {
                if let at = r.remindAt?.intValue {
                    HabitTimeStepper(minute: at, palette: palette) { m in
                        model.setHabitReminder(r.id, m)
                        show(HabitTime.line(m))
                    }
                }
            }
            settingRow(rules.kindRow(r: r), sheet: rules.kindSheet(r: r)) { name in
                guard let avoid = rules.kindNamed(r: r, name: name) else { return }
                model.setHabitAvoid(r.id, avoid.boolValue)
            } trailing: { EmptyView() }
            settingRow(rules.listRow(r: r), sheet: rules.listSheet(r: r, lists: lists)) { name in
                guard let l = rules.listNamed(r: r, lists: lists, name: name) else { return }
                model.setHabitList(r.id, l)
            } trailing: { EmptyView() }
            // Goals with habits, step 2: a habit may run until a day or its goal's number, then finish by itself.
            let until = HabitUntilRules.shared
            settingRow(until.row(r: r), sheet: until.sheet(r: r, today: today)) { name in
                guard let pick = until.named(r: r, name: name, today: today) else { return }
                model.setHabitUntil(r.id, day: pick.day?.int64Value, x100: pick.x100?.int64Value)
                show(until.savedLine(pick: pick, goal: r.untilGoal))
            } trailing: { EmptyView() }
            let asking = removing == r.id
            HStack(spacing: MekaSpace.xs) {
                Button(asking ? "Click again" : "Remove habit") {
                    MekaHaptics.tick()
                    if asking {
                        removing = nil
                        open = nil
                        model.deleteHabit(r.id)
                    } else {
                        removing = r.id
                    }
                }
                .mekaSlimPill(asking ? habitInk(HabitBoardRules.shared.LINK_IS_GOLD) : palette.textSecondary, fill: palette.surfaceRaised)
                .accessibilityLabel(asking ? "Click again to remove \(r.name) and its days" : "Remove \(r.name)")
                // What the second click takes, beside the pill (the name can be long, a pill never wraps).
                if asking {
                    Text("Removes \(r.name) and its days").font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        .transition(.opacity)
                }
            }
            .animation(MekaMotion.appear(reduced: reduceMotion), value: asking)
        }
        .padding(.bottom, MekaSpace.xs)
    }

    /// One setting of an open habit: its title, then a menu of the sheet's choices showing what's chosen (A17).
    private func settingRow<Trailing: View>(
        _ row: NotifyChoiceRow, sheet: NotifyChoiceSheet, choose: @escaping (String) -> Void,
        @ViewBuilder trailing: () -> Trailing
    ) -> some View {
        HStack(spacing: MekaSpace.xs) {
            Text(row.title).font(MekaType.body).foregroundStyle(palette.textPrimary)
            Spacer()
            trailing()
            // Week 9, A14 (g06 8): an add (+ New list) is a button below a divider, not one of the picks.
            let gold = ChoiceSheetGold.shared
            let picks = sheet.choices.filter { gold.hasMark(choice: $0) }
            let adds = sheet.choices.filter { gold.isAdd(choice: $0) }
            Menu(row.value) {
                Section(sheet.title) {
                    ForEach(picks, id: \.name) { c in
                        let name = c.name
                        Button {
                            guard !c.lit else { return }
                            MekaHaptics.tick()
                            choose(name)
                        } label: {
                            if c.lit { Label("\(c.label) · \(c.line)", systemImage: "checkmark") } else { Text("\(c.label) · \(c.line)") }
                        }
                    }
                }
                if !adds.isEmpty {
                    Divider()
                    ForEach(adds, id: \.name) { c in
                        let name = c.name
                        Button(c.label) {
                            MekaHaptics.tick()
                            choose(name)
                        }
                        .help(c.line)
                    }
                }
            }
            .menuStyle(.borderlessButton).fixedSize()
            .accessibilityLabel(row.spoken)
        }
        .padding(.horizontal, MekaSpace.xs).padding(.vertical, MekaSpace.xxs)
        .background(RoundedRectangle(cornerRadius: MekaRadius.s).fill(palette.surfaceRaised))
        .help(LoneWordGlue.shared.kept(line: sheet.note))
    }

    // MARK: The toast

    @ViewBuilder
    private var toastView: some View {
        if let toast {
            Text(toast).font(MekaType.caption).foregroundStyle(palette.textPrimary)
                .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                .background(RoundedRectangle(cornerRadius: MekaRadius.s).fill(palette.surfaceRaised))
                .padding(.bottom, MekaSpace.m)
                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .bottom)))
        }
    }

    /// "Done · nice", "Marked missed", "Added …": shown for 2.2 s.
    private func show(_ line: String) {
        toastSeq += 1
        let seq = toastSeq
        toast = line
        Task {
            try? await Task.sleep(for: .milliseconds(2200))
            if toastSeq == seq { toast = nil }
        }
    }
}

/// "Reminder 07:30" for a minute of the day.
private enum HabitTime {
    static func hhmm(_ m: Int) -> String { String(format: "%02d:%02d", m / 60, m % 60) }
    static func line(_ m: Int) -> String { "Reminder \(hhmm(m))" }
    /// 15 minutes either way, round the clock.
    static func step(_ m: Int, by: Int) -> Int { ((m + by) % 1440 + 1440) % 1440 }
}

/// "−  07:30  +": the reminder time, 15 minutes a click.
private struct HabitTimeStepper: View {
    let minute: Int
    let palette: MekaPalette
    let change: (Int) -> Void

    var body: some View {
        HStack(spacing: MekaSpace.xs) {
            Button("−") { MekaHaptics.tick(); change(HabitTime.step(minute, by: -15)) }
                .buttonStyle(MekaPressStyle()).foregroundStyle(palette.accent)
                .accessibilityLabel("Remind me 15 minutes earlier")
            Text(HabitTime.hhmm(minute)).font(MekaType.metaStrong).foregroundStyle(palette.textPrimary)
                .monospacedDigit().contentTransition(.numericText())
            Button("+") { MekaHaptics.tick(); change(HabitTime.step(minute, by: 15)) }
                .buttonStyle(MekaPressStyle()).foregroundStyle(palette.accent)
                .accessibilityLabel("Remind me 15 minutes later")
        }
        .font(MekaType.metaStrong)
    }
}

/// Slice 3: a habit's four weeks, Monday to Sunday: green done (kept off, for Avoid), red missed, grey not marked,
/// faint before it was added or still to come; today outlined. Then the done line and the best run.
private struct HabitHistoryGrid: View {
    @Environment(\.colorScheme) private var scheme
    let history: HabitHistory
    let palette: MekaPalette

    var body: some View {
        if !history.weeks.isEmpty {
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                // A19: side by side while both fit whole, else Best run goes under the done line.
                ViewThatFits(in: .horizontal) {
                    HStack {
                        Text(history.doneLine).font(MekaType.caption).foregroundStyle(palette.textPrimary).fixedSize()
                        Spacer()
                        if let best = history.bestLine { Text(best).font(MekaType.caption).foregroundStyle(palette.textSecondary).fixedSize() }
                    }
                    VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                        Text(history.doneLine).font(MekaType.caption).foregroundStyle(palette.textPrimary)
                        if let best = history.bestLine { Text(best).font(MekaType.caption).foregroundStyle(palette.textSecondary) }
                    }
                }
                HStack(spacing: MekaSpace.xxs) {
                    ForEach(Array(HabitBoardRules.shared.HISTORY_HEADS.enumerated()), id: \.offset) { _, d in
                        Text(d).font(MekaType.micro).foregroundStyle(palette.textTertiary).frame(width: 18)
                    }
                }
                ForEach(Array(history.weeks.enumerated()), id: \.offset) { _, week in
                    HStack(spacing: MekaSpace.xxs) {
                        ForEach(week, id: \.day) { c in
                            RoundedRectangle(cornerRadius: 4)
                                .fill(fill(c.mark))
                                .frame(width: 18, height: 18)
                                .overlay {
                                    // Walk-through 2026-12-06 A15: today's square in the strong ink, not gold beside + Add.
                                    if c.isToday { RoundedRectangle(cornerRadius: 4).stroke(HabitBoardRules.shared.BAR_IS_GOLD ? palette.accent : palette.textPrimary, lineWidth: 1) }
                                }
                                .accessibilityLabel(c.label)
                        }
                    }
                }
            }
            .accessibilityElement(children: .contain)
        }
    }

    private func fill(_ m: HabitMark?) -> Color {
        guard let m else { return palette.surfaceRaised.opacity(0.35) }
        switch m.name {
        case HabitMark.done.name: return palette.success.opacity(0.7)
        case HabitMark.missed.name: return palette.critical.opacity(0.7)
        default: return palette.emptyMark(dark: scheme == .dark)
        }
    }
}

/// A chip: brass when lit.
private struct HabitChip: View {
    let label: String
    let lit: Bool
    let palette: MekaPalette
    let action: () -> Void
    @Environment(\.mekaReduceMotion) private var reduceMotion

    var body: some View {
        Button {
            MekaHaptics.tick()
            action()
        } label: {
            Text(label).font(MekaType.caption).lineLimit(1)
                .foregroundStyle(lit ? palette.onAccent : palette.textPrimary)
                .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                .background(Capsule().fill(lit ? palette.accent : palette.surfaceRaised))
                .animation(MekaMotion.appear(reduced: reduceMotion), value: lit)
        }
        .buttonStyle(MekaPressStyle())
        .accessibilityAddTraits(lit ? .isSelected : [])
    }
}

/// A thin rounded bar filled to [share].
private struct HabitBar: View {
    let share: Double
    let track: Color
    let fill: Color

    var body: some View {
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule().fill(track)
                Capsule().fill(fill).frame(width: geo.size.width * min(max(share, 0), 1))
            }
        }
    }
}

/// One habit: Do or Avoid icon, name, "Do · 9 day streak" with the week's dots, and the circle.
private struct HabitBoardRowView: View {
    @Environment(\.colorScheme) private var scheme
    let row: HabitBoardRow
    let palette: MekaPalette
    let onOpen: () -> Void
    let onMark: () -> Void

    var body: some View {
        HStack(spacing: MekaSpace.m) {
            HabitKindIcon(avoid: row.avoid, palette: palette)
            Button(action: onOpen) {
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text(row.name).font(MekaType.taskTitle).foregroundStyle(palette.textPrimary)
                    HStack(spacing: MekaSpace.xs) {
                        Text(row.meta).font(MekaType.micro).foregroundStyle(palette.textSecondary)
                        HStack(spacing: 3) { // rhythm: ok, the mockup's 3 px gap between the week's dots
                            ForEach(Array(row.week.enumerated()), id: \.offset) { i, m in
                                // A19 (walk-through 2026-11-15): the picked day's ring sits outside the dot with a
                                // gap (the mockup's outline-offset), so a kept day shows its whole green dot.
                                Circle().fill(dot(m)).frame(width: 6, height: 6)
                                    .overlay(Circle().stroke(i == Int(row.selectedIndex) ? palette.textTertiary : .clear, lineWidth: 1)
                                        .frame(width: 10, height: 10))
                            }
                        }
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.vertical, MekaSpace.xs)
                .contentShape(Rectangle())
            }
            .buttonStyle(MekaPressStyle())
            .accessibilityLabel("\(row.name), \(row.meta)")
            .accessibilityHint("Shows its four weeks, the reminder, Do or Avoid, its list and Remove")
            HabitMarkCircle(mark: row.mark, label: row.markLabel, palette: palette, action: onMark)
        }
        .frame(minHeight: 60)
    }

    private func dot(_ m: HabitMark) -> Color {
        switch m.name {
        case HabitMark.done.name: palette.success
        case HabitMark.missed.name: palette.critical
        default: palette.emptyDot(dark: scheme == .dark)
        }
    }
}

/// Do: a target (a ring round a dot) on green; Avoid: a barred circle on red. 36 pt, rounded. Walk-through 2026-12-20
/// A14 (g06 9): Do was a green "+", which read as an add button; no tile draws a plus (`HabitBoardRules.kindGlyph`).
struct HabitKindIcon: View {
    let avoid: Bool
    let palette: MekaPalette

    var body: some View {
        let ink = avoid ? palette.critical : palette.success
        let barred = HabitBoardRules.shared.kindGlyph(avoid: avoid) == .barred
        ZStack {
            RoundedRectangle(cornerRadius: MekaRadius.s).fill(ink.opacity(0.16))
            Canvas { ctx, size in
                let s = min(size.width, size.height)
                var p = Path()
                p.addEllipse(in: CGRect(x: s * 0.1, y: s * 0.1, width: s * 0.8, height: s * 0.8))
                if barred {
                    p.move(to: CGPoint(x: s * 0.22, y: s * 0.22)); p.addLine(to: CGPoint(x: s * 0.78, y: s * 0.78))
                }
                ctx.stroke(p, with: .color(ink), style: StrokeStyle(lineWidth: 2, lineCap: .round))
                if !barred {
                    ctx.fill(Path(ellipseIn: CGRect(x: s * 0.36, y: s * 0.36, width: s * 0.28, height: s * 0.28)), with: .color(ink))
                }
            }
            .frame(width: 16, height: 16)
        }
        .frame(width: 36, height: 36)
        .accessibilityHidden(true)
    }
}

/// The one 44 pt circle: a brass outline when clear, a green tick when done, a red cross when missed. It pops on a
/// spring when marked (not under Reduce Motion).
private struct HabitMarkCircle: View {
    let mark: HabitMark
    let label: String
    let palette: MekaPalette
    let action: () -> Void
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @State private var pop: CGFloat = 1

    var body: some View {
        let name = mark.name
        let done = name == HabitMark.done.name
        let missed = name == HabitMark.missed.name
        Button(action: action) {
            ZStack {
                Circle().fill(done ? palette.success.opacity(0.2) : missed ? palette.critical.opacity(0.2) : .clear)
                // Walk-through 2026-12-06 A15: a clear circle ringed in the grey, not gold beside + Add.
                Circle().stroke(done || missed ? .clear : HabitBoardRules.shared.RING_IS_GOLD ? palette.accent : palette.textSecondary, lineWidth: 1.5)
                Canvas { ctx, size in
                    let s = min(size.width, size.height)
                    var p = Path()
                    if done {
                        p.move(to: CGPoint(x: s * 0.2, y: s * 0.52)); p.addLine(to: CGPoint(x: s * 0.42, y: s * 0.72))
                        p.addLine(to: CGPoint(x: s * 0.8, y: s * 0.3))
                    } else if missed {
                        p.move(to: CGPoint(x: s * 0.25, y: s * 0.25)); p.addLine(to: CGPoint(x: s * 0.75, y: s * 0.75))
                        p.move(to: CGPoint(x: s * 0.75, y: s * 0.25)); p.addLine(to: CGPoint(x: s * 0.25, y: s * 0.75))
                    }
                    ctx.stroke(p, with: .color(done ? palette.success : palette.critical),
                               style: StrokeStyle(lineWidth: 2.6, lineCap: .round, lineJoin: .round))
                }
                .frame(width: 18, height: 18)
                .id(name)
                .transition(.opacity)
            }
            .frame(width: 44, height: 44)
            .scaleEffect(pop)
            .frame(width: MekaSpace.touch, height: MekaSpace.touch)
            .contentShape(Circle())
            .animation(MekaMotion.appear(reduced: reduceMotion), value: name)
        }
        .buttonStyle(MekaPressStyle())
        .accessibilityLabel(label)
        .onChange(of: name) { _, now in
            guard !reduceMotion, now != HabitMark.clear.name else { return }
            pop = 0.7
            withAnimation(MekaMotion.complete(reduced: false)) { pop = 1 }
        }
    }
}

/// + Add (or + New list): a name, Do or Avoid, the list (or the new list's name) and days a week, then Add habit.
private struct HabitAddForm: View {
    @Environment(CoreModel.self) private var model
    let newList: Bool
    let lists: [String]
    let palette: MekaPalette
    /// The habit's name and, for a new list, the list to show.
    let added: (String, String?) -> Void
    @State private var name = ""
    @State private var avoid = false
    @State private var into: String
    @State private var own = ""
    @State private var perWeek: Int32 = 7
    @State private var remind: Int?
    @State private var problem: String?
    @State private var saving = false

    init(newList: Bool, lists: [String], start: String, palette: MekaPalette, added: @escaping (String, String?) -> Void) {
        self.newList = newList
        self.lists = lists
        self.palette = palette
        self.added = added
        _into = State(initialValue: start)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(newList ? "New list" : "New habit").font(MekaType.metaStrong).foregroundStyle(palette.textPrimary)
            if newList {
                TextField("Name the list, like Weekend or Gym days", text: $own)
                    .textFieldStyle(.roundedBorder)
                    .accessibilityLabel("List name")
            }
            TextField(avoid ? "Like No biscuits" : "Like Drink water", text: $name)
                .textFieldStyle(.roundedBorder)
                .accessibilityLabel("Habit name")
                .onSubmit { save() }
            Text(HabitBoardRules.shared.KIND_HEAD).font(MekaType.caption).foregroundStyle(palette.textSecondary)
            HStack(spacing: MekaSpace.xxs) {
                HabitChip(label: "Do", lit: !avoid, palette: palette) { avoid = false }
                HabitChip(label: "Avoid", lit: avoid, palette: palette) { avoid = true }
            }
            if !newList {
                Text(HabitBoardRules.shared.LIST_HEAD).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: MekaSpace.xxs) {
                        ForEach(lists, id: \.self) { l in HabitChip(label: l, lit: l == into, palette: palette) { into = l } }
                    }
                }
            }
            Text("Days").font(MekaType.caption).foregroundStyle(palette.textSecondary)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: MekaSpace.xxs) {
                    ForEach(GoalRules.shared.TARGET_CHOICES, id: \.perWeek) { c in
                        HabitChip(label: c.label, lit: c.perWeek == perWeek, palette: palette) { perWeek = c.perWeek }
                    }
                }
            }
            Text(HabitBoardRules.shared.REMINDER_HEAD).font(MekaType.caption).foregroundStyle(palette.textSecondary)
            HStack(spacing: MekaSpace.xxs) {
                HabitChip(label: "Off", lit: remind == nil, palette: palette) { remind = nil }
                HabitChip(label: "Every day", lit: remind != nil, palette: palette) {
                    if remind == nil { remind = Int(HabitBoardRules.shared.defaultReminder(list: newList ? own : into)) }
                }
                if let m = remind { HabitTimeStepper(minute: m, palette: palette) { remind = $0 } }
            }
            Button("Add habit") { save() }
                .buttonStyle(MekaPressStyle())
                .font(MekaType.metaStrong)
                .foregroundStyle(palette.onAccent)
                .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                .background(palette.accent, in: Capsule())
                .disabled(saving)
            if let problem {
                Text(problem).font(MekaType.caption).foregroundStyle(palette.accent).transition(.opacity)
            }
        }
        .padding(MekaSpace.m)
        .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surface))
        .lightCardEdge(palette)
    }

    private func save() {
        guard !saving else { return }
        let target = newList ? HabitBoardRules.shared.cleanList(raw: own) : into
        let title = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let target else { problem = "Name the list"; return }
        guard !title.isEmpty else { problem = "Name the habit"; return }
        saving = true
        let made = newList ? target : nil
        Task {
            let why = await model.addHabitToList(title, avoid: avoid, list: target, perWeek: perWeek, remindAt: remind)
            saving = false
            if let why { problem = why } else { added(title, made) }
        }
    }
}
