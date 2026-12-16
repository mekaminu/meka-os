@preconcurrency import MekaKit
import SwiftUI

/// A grey line as drawn: durations and the last words kept together, as on the Fold (quality gate slice 62).
private func balanceShown(_ line: String) -> String {
    LoneWordGlue.shared.kept(line: DurationGlue.shared.kept(line: line))
}

/// Review's ink for a met target or habit and a goal's progress (week 8, A15): the strong ink, as the Fold's `ReviewInk`.
func reviewMetInk(_ palette: MekaPalette) -> Color { ReviewPageGold.shared.MET_IS_GOLD ? palette.accent : palette.textPrimary }

/// What kept slipping, work over its hours and a save that failed: the calendar's amber.
func reviewWarningInk(_ palette: MekaPalette) -> Color { ReviewPageGold.shared.WARNING_IS_GOLD ? palette.accent : palette.calendar3 }

/// Balance's three inks from the core's tone.
private func balanceInk(_ tone: BalanceTone, _ palette: MekaPalette, quiet: Color) -> Color {
    if tone == .met { return reviewMetInk(palette) }
    return tone == .over ? reviewWarningInk(palette) : quiet
}

/// Balance view in Review on the Mac (V2, slice 1), like the Fold's: the reviewed week's time across Work, Family,
/// Health and Self, each with its bar against his target, a status ("Met" in the strong ink, short in grey, work's "3 h over" in amber; never gold) and what
/// counted; "Targets ›" unfolds a row per area with a menu of its choices (synced with the Fold;
/// week 5 A17, they were chips). Only Strings and Ints cross to the core.
///
/// Motion: the section staggers in with the review's others; bars fill on appear and glide to a new target; statuses
/// cross-fade; Targets unfolds in place on the expand spring (the chevron turns); a target's menu marks the chosen one.
/// Reduce Motion: cross-fades, bars set.
///
/// Slice 5: "Count as …": each event with no clear area is listed with a menu (Family, Health, Self, Work, Don't count;
/// week 5 A17, they were chips); a click counts every event with that title (synced with the Fold), the row folds away and the line says so with
/// Undo. His choices are listed under Targets, each with Forget.
struct BalanceSection: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let balance: BalanceView
    let palette: MekaPalette
    @State private var open = false
    @State private var said: String?
    @State private var countSaid: String?

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            SectionLabel(BalanceRules.shared.TITLE, palette)
            Text(balanceShown(balance.line)).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                .contentTransition(.opacity)
                .animation(MekaMotion.appear(reduced: reduceMotion), value: balance.line)
            ForEach(balance.rows, id: \.area.name) { r in BalanceRowView(row: r, palette: palette) }
            if let u = balance.uncounted {
                Text(balanceShown(u)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
            }
            countAs
            Text(balanceShown(balance.sources)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                .fixedSize(horizontal: false, vertical: true)
            targets
        }
        .padding(.top, MekaSpace.l)
    }

    /// Slice 5: the events with no clear area; the line after a click with Undo. Walk-through week 5, A17: each event is
    /// one row ("Swim club" · "Tue, Thu · 2 h") whose menu holds the core's five choices, each saying what it does to the
    /// week, as the Fold's row and sheet, not a row of chips.
    @ViewBuilder
    private var countAs: some View {
        if !balance.unclear.isEmpty {
            Text(BalanceCountChoiceRules.shared.CAPTION).font(MekaType.caption).foregroundStyle(palette.textTertiary)
        }
        ForEach(Array(balance.unclear.enumerated()), id: \.element.key) { i, u in
            let rules = BalanceCountChoiceRules.shared
            let row = rules.row(u: u)
            let sheet = rules.sheet(u: u, rows: balance.rows)
            let title = u.title
            HStack(spacing: MekaSpace.xs) {
                Text(row.title).font(MekaType.body).foregroundStyle(palette.textPrimary)
                Spacer()
                Text(balanceShown(row.value)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                Menu("Count as") {
                    Section(sheet.title) {
                        ForEach(sheet.choices, id: \.name) { c in
                            let name = c.name
                            Button("\(c.label) · \(c.line)") {
                                guard let code = rules.named(name: name) else { return }
                                MekaHaptics.light()
                                count(title, code)
                            }
                        }
                    }
                }
                .menuStyle(.borderlessButton).fixedSize()
                .accessibilityLabel(row.spoken)
            }
            .help(LoneWordGlue.shared.kept(line: sheet.note))
            .staggeredAppear(i)
            .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
        }
        .animation(MekaMotion.expand(reduced: reduceMotion), value: balance.unclear.map(\.key))
        if let s = countSaid {
            HStack {
                Text(balanceShown(s)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                Spacer()
                Button(ReviewPageGold.shared.UNDO) {
                    Task { if await model.balanceUndoCountAs() { countSaid = nil } }
                }
                // Walk-through 2026-12-06 A15: Undo in the strong ink; Review's one gold is Save or Done reviewing.
                .buttonStyle(.plain).font(MekaType.itemMeta)
                .foregroundStyle(ReviewPageGold.shared.UNDO_IS_GOLD ? palette.accent : palette.textPrimary)
            }
            .transition(.opacity)
        }
    }

    private func count(_ title: String, _ code: String) {
        Task {
            if let line = await model.balanceCountAs(title, area: code) {
                withAnimation(MekaMotion.appear(reduced: reduceMotion)) { countSaid = line }
            }
        }
    }

    /// Slice 5: his "Count as …" choices under Targets, each with Forget.
    @ViewBuilder
    private var choices: some View {
        if !balance.choices.isEmpty {
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                Text("Counted as you chose").font(MekaType.caption).foregroundStyle(palette.textTertiary)
                ForEach(balance.choices, id: \.key) { c in
                    HStack {
                        Text("\(c.title) · \(c.label)").font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                        Spacer()
                        // Walk-through 2026-12-01 A16: in the page's ink; Review's one gold button is Save or Done reviewing.
                        Button("Forget") { count(c.title, "CLEAR") }
                            .buttonStyle(.plain).font(MekaType.caption).foregroundStyle(palette.textPrimary)
                            .accessibilityLabel("Forget how \(c.title) counts")
                    }
                }
            }
        }
    }

    @ViewBuilder
    private var targets: some View {
        Button {
            MekaHaptics.tick()
            withAnimation(MekaMotion.expand(reduced: reduceMotion)) { open.toggle() }
        } label: {
            HStack {
                Text("Targets").font(MekaType.itemMeta).foregroundStyle(palette.textPrimary)
                Spacer()
                Image(systemName: "chevron.right")
                    .foregroundStyle(palette.textPrimary)
                    .rotationEffect(.degrees(open ? 90 : 0))
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(MekaPressStyle())
        .accessibilityLabel(open ? "Hide the targets" : "Show the targets")
        if open {
            VStack(alignment: .leading, spacing: MekaSpace.m) {
                // Walk-through week 5, A17: no open chip rows on a page; each area is one row with a menu of its choices.
                ForEach(Array(balance.rows.enumerated()), id: \.element.area.name) { i, r in
                    targetRow(r).staggeredAppear(i)
                }
                choices
                if let s = said {
                    Text(balanceShown(s)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        .contentTransition(.opacity)
                        .animation(MekaMotion.appear(reduced: reduceMotion), value: s)
                }
            }
            .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
        }
    }

    private func targetRow(_ r: BalanceRow) -> some View {
        let rules = BalanceTargetChoiceRules.shared
        let row = rules.row(r: r)
        let sheet = rules.sheet(r: r)
        let area = r.area.name
        return HStack(spacing: MekaSpace.xs) {
            Text(row.title).font(MekaType.body).foregroundStyle(palette.textPrimary)
            Spacer()
            Menu(row.value) {
                Section(sheet.title) {
                    ForEach(sheet.choices, id: \.name) { c in
                        let name = c.name
                        Button {
                            guard let m = rules.named(r: r, name: name) else { return }
                            MekaHaptics.light()
                            set(area, m.intValue)
                        } label: {
                            if c.lit { Label("\(c.label) · \(c.line)", systemImage: "checkmark") } else { Text("\(c.label) · \(c.line)") }
                        }
                    }
                }
            }
            .menuStyle(.borderlessButton).fixedSize()
            .accessibilityLabel(row.spoken)
        }
        .help(LoneWordGlue.shared.kept(line: sheet.note))
    }

    private func set(_ area: String, _ minutes: Int) {
        Task {
            if let line = await model.setBalanceTarget(area, minutes: minutes) { said = line }
        }
    }
}

private struct BalanceRowView: View {
    @Environment(\.colorScheme) private var scheme
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let row: BalanceRow
    let palette: MekaPalette
    @State private var shown: Double = 0

    private var fraction: Double { min(1, max(0, Double(row.pct) / 100)) }

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            HStack {
                Text(row.label).font(MekaType.itemTitle).foregroundStyle(palette.textPrimary)
                Spacer()
                if let s = row.status {
                    Text(s).font(MekaType.itemMeta)
                        // Week 8, A15: met in the strong ink, short grey, work over amber; Review's gold is its button.
                        .foregroundStyle(balanceInk(row.tone, palette, quiet: palette.textSecondary))
                        .contentTransition(.opacity)
                        .animation(MekaMotion.appear(reduced: reduceMotion), value: s)
                }
            }
            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    // Walk-through 2026-12-06 A14: the empty track seen in Light.
                    Capsule().fill(palette.barTrack(dark: scheme == .dark))
                    // Week 8, A15: the bar says what the status says; a short area's was gold like a met one's.
                    Capsule().fill(balanceInk(row.tone, palette, quiet: palette.textSecondary))
                        .frame(width: geo.size.width * shown)
                        .animation(MekaMotion.themeBlend(reduced: reduceMotion), value: row.lit)
                }
            }
            .frame(height: 6)
            .padding(.vertical, MekaSpace.xxs)
            Text(balanceShown(row.line)).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
            ForEach(row.items, id: \.self) { Text(balanceShown($0)).font(MekaType.caption).foregroundStyle(palette.textTertiary) }
            if row.moreItems > 0 {
                Text("and \(row.moreItems) more").font(MekaType.caption).foregroundStyle(palette.textTertiary)
            }
            if let line = row.trendLine {
                BalanceTrendView(row: row, palette: palette)
                Text(balanceShown(line)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    .contentTransition(.opacity)
                    .animation(MekaMotion.appear(reduced: reduceMotion), value: line)
            }
        }
        .padding(.vertical, MekaSpace.xxs)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(row.spoken)
        .onAppear {
            if reduceMotion { shown = fraction } else { withAnimation(MekaMotion.replan(reduced: false)) { shown = fraction } }
        }
        .onChange(of: row.pct) { withAnimation(MekaMotion.replan(reduced: reduceMotion)) { shown = fraction } }
    }
}

/// Slice 2: the last four weeks as four small bars (oldest first), the met ones in the strong ink (work's over weeks in
/// amber, week 8 A15; none in gold), a hairline
/// at the target and each week's Monday under its bar. Bars rise one after another on appear and glide to a new week;
/// Reduce Motion sets them. Quality gate slice 64: a week with any time keeps a 2 pt sliver, as on the Fold.
private struct BalanceTrendView: View {
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let row: BalanceRow
    let palette: MekaPalette
    @State private var risen = false

    private let barHeight: CGFloat = 24

    var body: some View {
        let weeks = row.trend
        HStack(alignment: .bottom, spacing: MekaSpace.xs) {
            ForEach(Array(weeks.enumerated()), id: \.element.weekStart) { i, w in
                VStack(spacing: MekaSpace.xxs) {
                    ZStack(alignment: .bottom) {
                        Rectangle().fill(palette.textTertiary.opacity(0.5)).frame(height: 1)
                            .offset(y: -barHeight * CGFloat(row.trendTargetPct) / 100)
                        RoundedRectangle(cornerRadius: 2)
                            .fill(balanceInk(row.weekTone(w: w), palette, quiet: palette.textTertiary))
                            .frame(width: 18, height: risen ? max(barHeight * CGFloat(w.pct) / 100, w.pct > 0 ? 2 : 0) : 0)
                            .animation(
                                reduceMotion ? nil : MekaMotion.replan(reduced: false).delay(0.04 * Double(i)),
                                value: risen
                            )
                            .animation(MekaMotion.replan(reduced: reduceMotion), value: w.pct)
                    }
                    .frame(maxWidth: .infinity, minHeight: barHeight, maxHeight: barHeight, alignment: .bottom)
                    Text(w.current ? "So far" : w.label).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                }
            }
        }
        .padding(.top, MekaSpace.xs)
        .accessibilityHidden(true)
        .onAppear { risen = true }
    }
}
