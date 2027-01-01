@preconcurrency import MekaKit
import SwiftUI

/// REVIEW on the Mac (build plan M1, ADR-013): the weekly review, synced with the Fold. One Monday–Sunday week looked
/// back on (numbers, done, habits, goals, fasts, lists, still open), the week ahead and the north-star numbers.
/// ‹ › (⌘[ and ⌘]) step between weeks. "Done reviewing" syncs. The weekly reflection (V1, ReflectionSection) and work
/// wins (V1) sit under the numbers: the week's wins,
/// a field to keep one, and this quarter's (WinsSection).
///
/// Motion: numbers count up, tiles and sections stagger in, goal bars fill on appear; stepping weeks pushes the week
/// across the way you moved; Done reviewing pops a check (spring). Reduce Motion: cross-fades, no counting.
struct ReviewScreen: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.colorScheme) private var scheme
    @Environment(\.mekaReduceMotion) private var reduceMotion
    private var palette: MekaPalette { scheme == .dark ? .dark : .light }
    @State private var direction = 0
    /// Walk-through 2026-12-01 A16: whether the reflection's form shows (its Save is then the one gold button).
    @State private var reflecting = false

    var body: some View {
        ScrollView {
            if let v = model.review {
                week(v)
                    .id(v.weekStart)
                    .transition(transition)
            } else {
                // Before the core's first review (nightly UI check 2026-10-25: a blank screen had nothing to find):
                // the heading, where the week will be.
                Text("Review")
                    .font(MekaType.pageTitle).tracking(MekaType.pageTitleTracking)
                    .foregroundStyle(palette.textPrimary)
                    .frame(maxWidth: 720, alignment: .leading)
                    .padding(.horizontal, MekaSpace.gutterWide)
                    .padding(.vertical, MekaSpace.xl)
            }
        }
        .animation(MekaMotion.replan(reduced: reduceMotion), value: model.review?.weekStart)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .background(palette.background)
    }

    private var transition: AnyTransition {
        if reduceMotion || direction == 0 { return .opacity }
        return .push(from: direction > 0 ? .trailing : .leading).combined(with: .opacity)
    }

    private func step(_ v: WeeklyReviewView, _ delta: Int) {
        direction = delta
        model.showReviewWeek(Int(v.offset) + delta)
    }

    @ViewBuilder
    private func week(_ v: WeeklyReviewView) -> some View {
        LazyVStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text("Review")
                .font(MekaType.pageTitle).tracking(MekaType.pageTitleTracking)
                .foregroundStyle(palette.textPrimary)
                .staggeredAppear(0)
            HStack {
                Button { step(v, -1) } label: { Image(systemName: "chevron.left") }
                    .disabled(!v.canGoBack)
                    .keyboardShortcut("[", modifiers: .command)
                    .help("Previous week")
                VStack(spacing: MekaSpace.xxs) {
                    Text(v.title).font(MekaType.cardTitle).foregroundStyle(palette.textPrimary)
                    Text(v.rangeLabel).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                }
                .frame(maxWidth: .infinity)
                Button { step(v, 1) } label: { Image(systemName: "chevron.right") }
                    .disabled(!v.canGoForward)
                    .keyboardShortcut("]", modifiers: .command)
                    .help("Next week")
            }
            .buttonStyle(.borderless)
            // Walk-through 2026-12-01 A16: the week's ‹ › in the page's ink, not gold.
            .foregroundStyle(palette.textPrimary)
            .padding(.bottom, MekaSpace.m)
            .staggeredAppear(0)

            HStack(spacing: MekaSpace.m) {
                ForEach(Array(v.tiles.enumerated()), id: \.offset) { i, t in
                    TileView(tile: t, palette: palette).staggeredAppear(1 + i)
                }
            }
            if let compared = v.comparedLine {
                Text(LoneWordGlue.shared.kept(line: compared)).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary).staggeredAppear(3)
            }

            if let b = model.balance, b.weekStart == v.weekStart {
                BalanceSection(balance: b, palette: palette).staggeredAppear(4)
            }

            if let r = model.reflection, r.weekStart == v.weekStart {
                ReflectionSection(reflection: r, palette: palette, onFormShown: { reflecting = $0 }).staggeredAppear(4)
            }

            if let wins = model.wins {
                WinsSection(wins: wins, weekStart: v.weekStart, palette: palette).staggeredAppear(4)
            }

            // Walk-through 2026-12-20 A11 (g06 5, g05 9): each section below is its label over one raised card holding
            // all its rows (ReviewRules.SECTIONS_IN_CARDS), not rows loose on the page.
            cardSection(ReviewRules.shared.DONE_TITLE, 4) {
                if v.done.isEmpty {
                    note(v.isCurrent ? "Nothing ticked off yet this week." : "Nothing was ticked off that week.")
                }
                ForEach(v.done, id: \.id) { d in line(d.title, d.dayLabel) }
                if v.doneMore > 0 { note("and \(v.doneMore) more") }
            }

            if !v.habits.isEmpty {
                cardSection(ReviewRules.shared.HABITS_TITLE, 5, v.habitsLine) {
                    ForEach(v.habits, id: \.id) { h in HabitWeekRow(habit: h, palette: palette) }
                }
            }

            if !v.goals.isEmpty {
                cardSection(ReviewRules.shared.GOALS_TITLE, 6) {
                    ForEach(v.goals, id: \.id) { g in GoalWeekRow(goal: g, palette: palette) }
                }
            }

            // Fasting, then what closed in Lists, each under its own heading (A18 g4b 14).
            if let fasting = v.fastingLine {
                cardSection(ReviewRules.shared.FASTING_TITLE, 7) { moreLine(fasting) }
            }
            if !v.listsLines.isEmpty {
                cardSection(ReviewRules.shared.LISTS_TITLE, 7) {
                    ForEach(v.listsLines, id: \.self) { l in moreLine(l) }
                }
            }

            if !v.stillOpen.isEmpty {
                cardSection(ReviewRules.shared.STILL_OPEN_TITLE, 8) {
                    ForEach(v.stillOpen, id: \.id) { o in line(o.title, o.detail, lit: true) }
                    if v.stillOpenMore > 0 { note("and \(v.stillOpenMore) more") }
                }
            }

            if let ahead = v.aheadTitle {
                cardSection(ahead, 9) {
                    ForEach(v.aheadLines, id: \.self) { l in moreLine(l) }
                }
            }

            cardSection(ReviewRules.shared.NORTH_STAR_TITLE, 10) {
                ForEach(v.northStar, id: \.key) { m in northStarRow(m) }
                // The rows never counted yet, said once (walk-through 2026-11-22, A18 g4b 13), not six empty lines.
                if let pending = v.northStarPendingLine {
                    Text(LoneWordGlue.shared.kept(line: pending)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                        .fixedSize(horizontal: false, vertical: true)
                        .padding(.vertical, MekaSpace.xxs)
                }
            }

            VStack(spacing: MekaSpace.xs) {
                if v.reviewed {
                    // The finish control keeps its words once done (A18 g4b 14): the check and "Done reviewing".
                    Text(ReviewRules.shared.DONE_REVIEWING_MARK)
                        .font(MekaType.itemTitle) // type: ok (the reviewed mark stands where the filled button was: slice 4)
                        .foregroundStyle(ReviewPageGold.shared.checkIsGold(reflecting: reflecting) ? palette.accent : palette.textPrimary)
                        .transition(reduceMotion ? .opacity : .scale(scale: 0.6).combined(with: .opacity))
                    if let l = v.reviewedLine { Text(LoneWordGlue.shared.kept(line: l)).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary) }
                } else if ReviewPageGold.shared.outlined(label: ReviewRules.shared.DONE_REVIEWING, reflecting: reflecting) {
                    // Walk-through 2026-12-01 A16: while the reflection's form shows, its Save is the one gold button.
                    // Week 10 A9: the quiet outline is the strong ink, never a second gold beside Save.
                    Button(ReviewRules.shared.DONE_REVIEWING) { model.reviewDone() }
                        .buttonStyle(.bordered)
                        .tint(ReviewPageGold.shared.OUTLINE_IS_GOLD ? palette.accent : palette.textPrimary)
                        .controlSize(.large)
                } else {
                    Button(ReviewRules.shared.DONE_REVIEWING) { model.reviewDone() }
                        .buttonStyle(.borderedProminent)
                        .tint(palette.accent)
                        .controlSize(.large)
                }
            }
            .frame(maxWidth: .infinity)
            .padding(.top, MekaSpace.xl)
            .animation(reduceMotion ? MekaMotion.replan(reduced: true) : .spring(response: 0.35, dampingFraction: 0.55), value: v.reviewed)
            .staggeredAppear(11)
        }
        .frame(maxWidth: 720, alignment: .leading)
        .padding(.horizontal, MekaSpace.gutterWide)
        .padding(.vertical, MekaSpace.xl)
    }

    /// A section: its label over one raised card with all its rows (walk-through 2026-12-20 A11); [sub] opens the card.
    private func cardSection<Rows: View>(_ label: String, _ index: Int, _ sub: String? = nil, @ViewBuilder rows: () -> Rows) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            SectionLabel(label, palette)
            VStack(alignment: .leading, spacing: 0) {
                if let sub {
                    Text(LoneWordGlue.shared.kept(line: sub)).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                        .padding(.bottom, MekaSpace.xs)
                }
                rows()
            }
            .padding(CGFloat(ReviewRules.shared.SECTION_CARD_PAD_DP))
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(RoundedRectangle(cornerRadius: MekaRadius.l).fill(palette.surfaceRaised))
            .lightCardEdge(palette, radius: MekaRadius.l)
        }
        .padding(.top, MekaSpace.l)
        .staggeredAppear(index)
    }

    private func northStarRow(_ m: NorthStarMetric) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            HStack {
                Text(m.label).font(MekaType.body).foregroundStyle(palette.textPrimary)
                Spacer()
                Group {
                    if let n = m.value.flatMap({ Int($0) }) { CountUpText(n) } // e.g. Interruptions
                    else if let value = m.value { Text(value) } // not counted yet: its line says when, no dash
                }
                .font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
            }
            Text(LoneWordGlue.shared.kept(line: m.line)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
        }
        .padding(.vertical, MekaSpace.xxs)
        .accessibilityElement(children: .combine)
    }

    private func moreLine(_ text: String) -> some View {
        Text(LoneWordGlue.shared.kept(line: text)).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary).padding(.vertical, MekaSpace.xxs)
    }

    private func note(_ text: String) -> some View {
        Text(LoneWordGlue.shared.kept(line: text)).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary).padding(.vertical, MekaSpace.xxs)
    }

    private func line(_ title: String, _ detail: String, lit: Bool = false) -> some View {
        HStack {
            Text(title).font(MekaType.body).foregroundStyle(palette.textPrimary)
            Spacer()
            // Walk-through 2026-12-06 A15: a still-open date in the strong ink, not gold beside Done reviewing.
            Text(detail).font(MekaType.caption)
                .foregroundStyle(!lit ? palette.textTertiary : ReviewPageGold.shared.OPEN_DATE_IS_GOLD ? palette.accent : palette.textPrimary)
        }
        .padding(.vertical, MekaSpace.xxs)
        .accessibilityElement(children: .combine)
    }
}

/// A number at the top of the review; it counts up on appear.
private struct TileView: View {
    let tile: ReviewTile
    let palette: MekaPalette

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            Text(tile.label).font(MekaType.caption).foregroundStyle(palette.textTertiary)
            CountUpText(Int(tile.value))
                .font(MekaType.greeting) // type: ok (a figure: slice 4's figure style)
                .foregroundStyle(palette.textPrimary)
            if let d = tile.detail { Text(d).font(MekaType.caption).foregroundStyle(palette.textSecondary).lineLimit(2) }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(MekaSpace.m)
        .background(RoundedRectangle(cornerRadius: MekaRadius.l).fill(palette.surfaceRaised))
        .lightCardEdge(palette, radius: MekaRadius.l)
        .accessibilityElement(children: .combine)
    }
}

/// A habit: name, "5 of 7 · met", and the week's days as dots.
private struct HabitWeekRow: View {
    @Environment(\.colorScheme) private var scheme
    let habit: ReviewHabit
    let palette: MekaPalette

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            HStack {
                Text(habit.title).font(MekaType.rowTitle).foregroundStyle(palette.textPrimary)
                Spacer()
                Text(habit.line).font(MekaType.itemMeta).foregroundStyle(habit.met ? reviewMetInk(palette) : palette.textSecondary)
            }
            HStack(spacing: 4) { // rhythm: ok (the week's day ticks, one mark)
                ForEach(Array(habit.days.enumerated()), id: \.offset) { _, on in
                    Circle().fill(on.boolValue ? reviewMetInk(palette) : palette.emptyDot(dark: scheme == .dark)).frame(width: 8, height: 8)
                }
            }
            .accessibilityHidden(true)
        }
        .padding(.vertical, MekaSpace.xxs)
        .accessibilityElement(children: .combine)
    }
}

/// A goal with a bar that fills on appear.
private struct GoalWeekRow: View {
    @Environment(\.colorScheme) private var scheme
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let goal: ReviewGoal
    let palette: MekaPalette
    @State private var shown: Double = 0

    private var fraction: Double { min(1, max(0, Double(goal.progressPct) / 100)) }

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            Text(goal.title).font(MekaType.rowTitle).foregroundStyle(palette.textPrimary)
            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Capsule().fill(palette.barTrack(dark: scheme == .dark))
                    Capsule().fill(reviewMetInk(palette)).frame(width: geo.size.width * shown)
                }
            }
            .frame(height: 6)
            .padding(.vertical, MekaSpace.xxs)
            Text(LoneWordGlue.shared.kept(line: goal.line)).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary)
        }
        .padding(.vertical, MekaSpace.xxs)
        .accessibilityElement(children: .combine)
        .onAppear {
            if reduceMotion { shown = fraction } else { withAnimation(MekaMotion.replan(reduced: false)) { shown = fraction } }
        }
        .onChange(of: goal.progressPct) { withAnimation(MekaMotion.replan(reduced: reduceMotion)) { shown = fraction } }
    }
}

/// The weekly review's card in Today: from 18:00 on Sunday through Monday until that week is reviewed on either
/// device. It rises in like the other cards; tapping it opens Review on that week.
struct ReviewCardView: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let card: ReviewCard
    let palette: MekaPalette

    var body: some View {
        Button { model.openReviewCard(reduced: reduceMotion) } label: {
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                Text(card.title).font(MekaType.cardTitle).foregroundStyle(palette.textPrimary)
                Text(card.line).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(MekaSpace.l)
            .background(RoundedRectangle(cornerRadius: MekaRadius.l).fill(palette.surfaceRaised))
            .lightCardEdge(palette, radius: MekaRadius.l)
            .contentShape(Rectangle())
        }
        .buttonStyle(MekaPressStyle())
        .mekaHoverLift()
        // Weekly reflection, slice 4: Sunday only; the card leaves (its own exit) and the heads-up comes back two hours on.
        .overlay(alignment: .trailing) {
            if card.laterOffered {
                Button(ReviewRules.shared.LATER_LABEL) { model.reviewLater() }
                    .buttonStyle(MekaPressStyle())
                    .font(MekaType.itemMeta)
                    .foregroundStyle(palette.accent)
                    .padding(.trailing, MekaSpace.l)
            }
        }
    }
}
