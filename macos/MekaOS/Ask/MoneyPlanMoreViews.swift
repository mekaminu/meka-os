@preconcurrency import MekaKit
import SwiftUI

/// Plan's lower half (approved mockup `docs/design/money/Phone-PlanMore.dc.html`), slice 1, like the Fold's
/// MoneyPlanMoreBlocks: Goals' empty card with start tiles, and the forecast as In / Out / Left over tiles, a 6 · 12
/// months toggle, month bars growing to the total (the 6th and 12th tagged in gold), By tiles and What if I cut…, a
/// slider worked out on this Mac as he slides (never stored). Bars grow in turn and the figures cross-fade; Reduce
/// Motion shows them at once.
struct MoneyGoalsEmptyView: View {
    let empty: MoneyGoalsEmpty
    let palette: MekaPalette
    let onStart: (String) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            HStack(spacing: MekaSpace.xs) {
                // Walk-through 2026-12-06 A15: the ring and ◎ in the faint ink, not gold beside Plan's one gold button.
                Circle().strokeBorder(MoneyPlanRestGold.shared.EMPTY_MARK_IS_GOLD ? palette.accent.opacity(0.5) : palette.textTertiary,
                                      style: StrokeStyle(lineWidth: 2, dash: [4, 3]))
                    .frame(width: 36, height: 36)
                    .overlay(Text("◎").font(MekaType.body)
                        .foregroundStyle(MoneyPlanRestGold.shared.EMPTY_MARK_IS_GOLD ? palette.accent : palette.textSecondary))
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text(empty.title).font(MekaType.upNextCardTitle).foregroundStyle(palette.textPrimary)
                    Text(empty.line).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                }
            }
            HStack(spacing: MekaSpace.xs) {
                ForEach(empty.tiles, id: \.key) { t in
                    Button {
                        MekaHaptics.tick()
                        onStart(t.key)
                    } label: {
                        VStack(spacing: MekaSpace.xxs) {
                            Text(t.icon).font(MekaType.body)
                                .foregroundStyle(MoneyPlanRestGold.shared.START_ICON_IS_GOLD ? palette.accent : palette.textPrimary)
                            Text(t.shown).font(MekaType.caption).foregroundStyle(palette.textPrimary).multilineTextAlignment(.center)
                        }
                        .frame(maxWidth: .infinity, minHeight: 56)
                        .padding(.horizontal, MekaSpace.xs)
                        .background(palette.surface, in: RoundedRectangle(cornerRadius: MekaRadius.s))
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(MekaPressStyle())
                    .accessibilityLabel(t.spoken)
                }
            }
        }
        .moneyCard(palette)
    }
}

/// A small-caps tile: gold when lit (left over), the alarm red when below zero.
struct MoneyPlanTileView: View {
    let tile: MoneyPlanTile
    let palette: MekaPalette

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            // Walk-through A11: the label and figure whole ("OUT / MONTH", never "OUT /"), stepping down to fit.
            Text(tile.label).font(MekaType.micro).tracking(MekaType.microTracking)
                .foregroundStyle(tile.lit ? planInk(MoneyPlanChartGold.shared.TILE_IS_GOLD, palette) : palette.textSecondary).lineLimit(1).minimumScaleFactor(0.8)
            Text(tile.value).font(MekaType.metaStrong)
                .foregroundStyle(tile.alarm ? palette.critical : (tile.lit ? planInk(MoneyPlanChartGold.shared.TILE_IS_GOLD, palette) : palette.textPrimary))
                .lineLimit(1).minimumScaleFactor(0.8).contentTransition(.numericText())
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, MekaSpace.xs).padding(.vertical, MekaSpace.xs)
        // Walk-through 2026-12-06 A15: a lit tile is the plain fill with strong words, not gold beside Plan's one gold button.
        .background(tile.lit && MoneyPlanChartGold.shared.TILE_IS_GOLD ? palette.accent.opacity(0.10) : palette.surface, in: RoundedRectangle(cornerRadius: MekaRadius.s))
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(tile.spoken)
    }
}

/// The forecast card's tiles, toggle, bars, By tiles and the slider; the What if… row follows in the same card.
struct MoneyForecastTilesView: View {
    let tiles: MoneyForecastTiles
    let palette: MekaPalette
    let reduced: Bool
    let onSpan: (Int32) -> Void
    let onCut: (Int32) -> Void
    @State private var grown = false

    var body: some View {
        let t = tiles
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            HStack(spacing: MekaSpace.xs) {
                ForEach(t.tiles, id: \.label) { MoneyPlanTileView(tile: $0, palette: palette) }
            }
            HStack(spacing: MekaSpace.xxs) {
                ForEach(t.spans.map { $0.int32Value }, id: \.self) { n in
                    let on = n == t.span
                    Button {
                        if !on { MekaHaptics.tick(); onSpan(n) }
                    } label: {
                        Text("\(n) months").font(MekaType.caption)
                            .foregroundStyle(on ? palette.textPrimary : palette.textSecondary)
                            .padding(.horizontal, MekaSpace.xs).padding(.vertical, MekaSpace.xxs)
                            // Week 10 A9 (g06 2): the chosen span is a quiet strong-ink tint, not brass (MoneyPlanChipGold).
                            .background(on ? planChipFill(MoneyPlanChipGold.shared.SPAN_CHIP_IS_GOLD, palette) : Color.clear, in: Capsule())
                            .contentShape(Capsule())
                    }
                    .buttonStyle(MekaPressStyle())
                    .accessibilityLabel("\(n) months")
                    .accessibilityAddTraits(on ? [.isSelected] : [])
                }
            }
            .padding(MekaSpace.xxs)
            .background(palette.surface, in: Capsule())
            bars(t.bars)
            HStack(spacing: MekaSpace.xs) {
                ForEach(t.by, id: \.label) { MoneyPlanTileView(tile: $0, palette: palette) }
            }
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                HStack {
                    Text(MoneyPlanMore.shared.CUT_HEAD).font(MekaType.captionStrong).foregroundStyle(palette.textPrimary)
                    Spacer()
                    Text(t.cutLabel).font(MekaType.captionStrong).foregroundStyle(planInk(MoneyPlanChartGold.shared.CUT_IS_GOLD, palette)).contentTransition(.numericText())
                }
                Slider(
                    value: Binding(
                        get: { Double(t.cutPence) / 100 },
                        set: { pounds in
                            let step = Int(MoneyPlanMore.shared.CUT_STEP_POUNDS)
                            let p = (Int(pounds.rounded()) / step) * step
                            if Int64(p) * 100 != t.cutPence { MekaHaptics.tick(); onCut(Int32(p)) }
                        }
                    ),
                    in: 0 ... Double(MoneyPlanMore.shared.CUT_MAX_POUNDS)
                )
                .tint(planInk(MoneyPlanChartGold.shared.SLIDER_IS_GOLD, palette))
                .controlSize(.small)
                .accessibilityLabel("What if I cut, \(t.cutLabel)")
                Text(t.cutNote).font(MekaType.caption).foregroundStyle(palette.textSecondary).contentTransition(.opacity)
            }
        }
        .animation(MekaMotion.appear(reduced: reduced), value: t.cutPence)
        .onAppear { grown = true }
    }

    private func bars(_ bars: [MoneyPlanBar]) -> some View {
        HStack(alignment: .bottom, spacing: MekaSpace.xxs) {
            ForEach(Array(bars.enumerated()), id: \.offset) { i, b in
                VStack(spacing: MekaSpace.xxs) {
                    Spacer(minLength: 0)
                    if let tag = b.tag {
                        Text(tag).font(MekaType.micro).foregroundStyle(b.below ? palette.critical : planInk(MoneyPlanChartGold.shared.BAR_IS_GOLD, palette))
                            .lineLimit(1).fixedSize()
                    }
                    RoundedRectangle(cornerRadius: 4)
                        .fill(b.below ? palette.critical.opacity(b.key ? 1 : 0.35) : planInk(MoneyPlanChartGold.shared.BAR_IS_GOLD, palette).opacity(b.key ? 1 : 0.28))
                        .frame(height: max(3, 80 * CGFloat(grown || reduced ? b.share : 0)))
                        .animation(reduced ? nil : .easeOut(duration: 0.6).delay(Double(i) * 0.04), value: grown)
                        .animation(MekaMotion.appear(reduced: reduced), value: b.share)
                    // Walk-through A32: over 12 months every other name (the core's `labelled`), so none touch.
                    Text(b.month).font(MekaType.micro).foregroundStyle(palette.textTertiary).lineLimit(1).fixedSize()
                        .opacity(b.labelled ? 1 : 0)
                }
                .frame(maxWidth: .infinity)
            }
        }
        .frame(height: 120)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Month by month, " + bars.filter { $0.key }.map { "\($0.month) \($0.tag ?? "")" }.joined(separator: ", "))
    }
}

/// Plan's lower half, slice 2, like the Fold's MoneyChallengeTilesBlock: No-spend days as this week's dots (gold = no
/// spending, outlined = not reached yet) with the count and Start / Stop counting, and Fun money as a pot with what's
/// left, a bar and £40 / £60 / £80 (clicking the chosen one takes it off); then "Cap a category for the month · Set ›".
/// Dots and the pot change on the appear spring; Reduce Motion shows them at once.
struct MoneyChallengeTilesView: View {
    let tiles: MoneyChallengeTiles
    let palette: MekaPalette
    let reduced: Bool
    let onNoSpend: (Bool) -> Void
    let onFun: (Int32, Bool) -> Void
    let onCap: () -> Void
    /// Walk-through 2026-12-01 A16: Start counting is gold only when nothing above it on Plan leads; else outlined.
    var gold: Bool = true

    var body: some View {
        let t = tiles
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            HStack(alignment: .top, spacing: MekaSpace.xs) {
                noSpendTile(t.noSpend)
                funTile(t.funMoney)
            }
            Button {
                MekaHaptics.tick()
                onCap()
            } label: {
                HStack {
                    Text(t.capRow).font(MekaType.body).foregroundStyle(palette.textPrimary)
                    Spacer()
                    Text(t.capSet).font(MekaType.body).foregroundStyle(planInk(MoneyPlanChartGold.shared.SET_IS_GOLD, palette))
                }
                .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                .background(palette.surface, in: RoundedRectangle(cornerRadius: MekaRadius.s))
                .contentShape(Rectangle())
            }
            .buttonStyle(MekaPressStyle())
            .accessibilityLabel("\(MoneyPlanMore.shared.CAP_ROW_SPOKEN), set")
        }
        .animation(MekaMotion.appear(reduced: reduced), value: t.funMoney.value)
        .animation(MekaMotion.appear(reduced: reduced), value: t.noSpend.on)
    }

    private var dotGap: CGFloat { CGFloat(MoneyPlanMore.shared.DAY_DOT_GAP) }

    private func dotRow(_ dots: [MoneyWeekDot]) -> some View {
        let size = CGFloat(MoneyPlanMore.shared.DAY_DOT)
        return HStack(spacing: dotGap) { // rhythm: ok (the week's dots are one mark)
            ForEach(Array(dots.enumerated()), id: \.offset) { _, d in
                Circle()
                    // Week 10 A1 (g06 3): only a no-spend day is filled; a day with spending is an empty ring, not a dark fill.
                    .fill(d.noSpend ? (MoneyPlanChartGold.shared.GOOD_DAY_IS_GOLD ? palette.accent : palette.textPrimary) : palette.surface)
                    .overlay(Circle().strokeBorder(d.spent ? palette.textTertiary : (d.pending ? palette.textTertiary.opacity(0.4) : Color.clear),
                                                   style: StrokeStyle(lineWidth: 1, dash: d.pending ? [2, 2] : [])))
                    .frame(width: size, height: size)
                    .overlay(Text(d.letter).font(MekaType.micro).foregroundStyle(d.noSpend ? palette.onAccent : palette.textTertiary))
            }
        }
        .fixedSize()
    }

    private func noSpendTile(_ ns: MoneyNoSpendTile) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(MoneyPlanMore.shared.NO_SPEND).font(MekaType.micro).tracking(MekaType.microTracking)
                .foregroundStyle(palette.textSecondary).lineLimit(1)
            // Walk-through A32: round marks at the mockup's size (core DAY_DOT, DAY_DOT_GAP); seven in a row when they
            // fit, else four over three. They only show the week.
            ViewThatFits(in: .horizontal) {
                dotRow(Array(ns.dots))
                VStack(alignment: .leading, spacing: dotGap) {
                    dotRow(Array(ns.dots.prefix(4)))
                    dotRow(Array(ns.dots.dropFirst(4)))
                }
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(ns.spoken)
            if ns.on {
            Text(MoneyPlanMore.shared.NO_SPEND_KEY).font(MekaType.micro).foregroundStyle(palette.textSecondary).lineLimit(2)
            HStack(alignment: .lastTextBaseline, spacing: MekaSpace.xxs) {
                Text(ns.count).font(MekaType.metaStrong).foregroundStyle(palette.textPrimary).contentTransition(.numericText())
                Text(MoneyPlanMore.shared.THIS_WEEK).font(MekaType.caption).foregroundStyle(palette.textSecondary)
            }
            }
            Button {
                MekaHaptics.tick()
                onNoSpend(!ns.on)
            } label: {
                Text(ns.button).font(MekaType.captionStrong)
                    .foregroundStyle(ns.on || !gold ? planInk(MoneyPlanChartGold.shared.COUNT_IS_GOLD, palette) : palette.onAccent)
                    .frame(maxWidth: .infinity).padding(.vertical, MekaSpace.xs)
                    .background(ns.on || !gold ? palette.background : palette.accent, in: RoundedRectangle(cornerRadius: MekaRadius.s))
                    .overlay(RoundedRectangle(cornerRadius: MekaRadius.s).stroke(MoneyPlanChartGold.shared.COUNT_IS_GOLD ? palette.accent : palette.hairline, lineWidth: !ns.on && !gold ? 1 : 0))
                    .contentShape(Rectangle())
            }
            .buttonStyle(MekaPressStyle())
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(MekaSpace.xs)
        .background(palette.surface, in: RoundedRectangle(cornerRadius: MekaRadius.s))
    }

    private func funTile(_ f: MoneyFunTile) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(MoneyPlanMore.shared.FUN).font(MekaType.micro).tracking(MekaType.microTracking)
                .foregroundStyle(palette.textSecondary).lineLimit(1)
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                Text(f.value).font(MekaType.metaStrong)
                    .foregroundStyle(f.over ? palette.critical : (f.hasPot ? palette.textPrimary : palette.textSecondary))
                    .lineLimit(1).contentTransition(.numericText())
                Text(f.of).font(MekaType.caption).foregroundStyle(palette.textSecondary)
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(f.spoken)
            // Week 10 A1 (g06 7): with nothing set there's no pot, so no empty track under "Not set".
            if f.hasPot {
            GeometryReader { g in
                ZStack(alignment: .leading) {
                    Capsule().fill(palette.background)
                    Capsule().fill(planInk(MoneyPlanChartGold.shared.FUN_BAR_IS_GOLD, palette)).frame(width: g.size.width * CGFloat(min(max(f.share, 0), 1)))
                }
            }
            .frame(height: 8)
            }
            HStack(spacing: MekaSpace.xxs) {
                ForEach(f.chips, id: \.pounds) { c in
                    Button {
                        MekaHaptics.tick()
                        onFun(c.pounds, c.chosen)
                    } label: {
                        Text(c.label).font(MekaType.caption)
                            .foregroundStyle(c.chosen ? palette.textPrimary : palette.textSecondary)
                            .frame(maxWidth: .infinity).padding(.vertical, MekaSpace.xxs)
                            .background(c.chosen ? planChipFill(MoneyPlanChipGold.shared.FUN_CHIP_IS_GOLD, palette) : palette.background, in: Capsule())
                            .contentShape(Capsule())
                    }
                    .buttonStyle(MekaPressStyle())
                    .accessibilityLabel("Fun money \(c.label) a week\(c.chosen ? ", chosen, click to take it off" : "")")
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(MekaSpace.xs)
        .background(palette.surface, in: RoundedRectangle(cornerRadius: MekaRadius.s))
    }
}

/// Plan's lower half, slice 2, like the Fold's MoneyAbroadTilesBlock: the year's foreign fees in a big tile with what
/// it could be, a bar per account (fees against the biggest; one with none is a full bar in the strong ink), and See the payments
/// behind it, which unfolds each fee with what it was for. Changes on the appear spring; Reduce Motion fades.
struct MoneyAbroadTilesView: View {
    let tiles: MoneyAbroadTiles
    let palette: MekaPalette
    let reduced: Bool
    @State private var open = false

    var body: some View {
        let t = tiles
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            HStack(spacing: MekaSpace.xs) {
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text(t.feesLabel).font(MekaType.micro).tracking(MekaType.microTracking)
                        .foregroundStyle(t.lit ? palette.critical : palette.textSecondary).lineLimit(1)
                    Text(t.fees).font(MekaType.upNextCardTitle)
                        .foregroundStyle(t.lit ? palette.critical : palette.textPrimary).contentTransition(.numericText())
                }
                .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                .background(t.lit ? palette.critical.opacity(0.14) : palette.surface, in: RoundedRectangle(cornerRadius: MekaRadius.s))
                Text(t.line).font(MekaType.caption).foregroundStyle(palette.textSecondary).fixedSize(horizontal: false, vertical: true)
            }
            .accessibilityElement(children: .combine)
            .accessibilityLabel("\(t.feesLabel), \(t.fees). \(t.line)")
            ForEach(t.bars, id: \.id) { b in
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    HStack {
                        Text(b.name).font(MekaType.body).foregroundStyle(palette.textPrimary)
                        Spacer()
                        // Walk-through 2026-12-06 A15: a fee-free account's "No fees" and bar in the strong ink, not gold.
                        Text(b.amount).font(MekaType.metaStrong)
                            .foregroundStyle(b.good && MoneyPlanRestGold.shared.NO_FEES_IS_GOLD ? palette.accent : palette.textPrimary)
                    }
                    GeometryReader { g in
                        ZStack(alignment: .leading) {
                            Capsule().fill(palette.surface)
                            Capsule().fill(b.good ? (MoneyPlanRestGold.shared.NO_FEES_IS_GOLD ? palette.accent : palette.textPrimary) : palette.critical).frame(width: g.size.width * CGFloat(min(max(b.share, 0), 1)))
                        }
                    }
                    .frame(height: 6)
                    Text(b.sub).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                }
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(b.spoken)
            }
            if !t.payments.isEmpty {
                Button {
                    MekaHaptics.tick()
                    open.toggle()
                } label: {
                    Text(open ? MoneyPlanMore.shared.HIDE_PAYMENTS : MoneyPlanMore.shared.SHOW_PAYMENTS)
                        .font(MekaType.captionStrong).foregroundStyle(palette.textPrimary)
                        .frame(maxWidth: .infinity).padding(.vertical, MekaSpace.xs)
                        .background(palette.surface, in: RoundedRectangle(cornerRadius: MekaRadius.s))
                        .contentShape(Rectangle())
                }
                .buttonStyle(MekaPressStyle())
                if open {
                    VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                        ForEach(Array(t.payments.enumerated()), id: \.offset) { _, p in
                            HStack {
                                Text(p.what).font(MekaType.caption).foregroundStyle(palette.textPrimary)
                                Spacer()
                                Text(p.fee).font(MekaType.caption).foregroundStyle(palette.critical)
                            }
                            .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                            .background(palette.surface, in: RoundedRectangle(cornerRadius: MekaRadius.s))
                            .accessibilityElement(children: .combine)
                            .accessibilityLabel(p.spoken)
                        }
                        if let m = t.more { Text(m).font(MekaType.caption).foregroundStyle(palette.textTertiary) }
                    }
                    .transition(reduced ? .opacity : .opacity.combined(with: .move(edge: .top)))
                }
            }
        }
        .animation(MekaMotion.appear(reduced: reduced), value: open)
    }
}

/// Walk-through 2026-12-06 A15: Plan's charts and tiles in the page's ink (core MoneyPlanChartGold): gold only if its
/// rule says so, else the strong ink, so Plan's lead button is its one gold.
func planInk(_ gold: Bool, _ palette: MekaPalette) -> Color { gold ? palette.accent : palette.textPrimary }

/// Week 10 A9 (g06 2): a chosen Plan chip's fill, a quiet strong-ink tint (brass only if its rule says gold).
func planChipFill(_ gold: Bool, _ palette: MekaPalette) -> Color {
    gold ? palette.accent.opacity(0.18) : palette.textPrimary.opacity(Double(MoneyPlanChipGold.shared.CHOSEN_TINT_ALPHA))
}
