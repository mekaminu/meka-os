@preconcurrency import MekaKit
import SwiftUI

/// Money redesign, Plan on the Mac, like the Fold's MoneyClearBlocks: **Clear my cards** as one card. Each credit card
/// with its rate, the month it clears and what it owes; one slider for the total a month (£25 steps, a tick per step);
/// Highest interest first · Smallest balance first; the Debt-free and Interest tiles; what paying only the minimums would
/// mean; Obi's line (amber when it doesn't fit or never clears) and Use this plan. Every word and number is the core's
/// `MoneyClear.view`, worked out on each change on this Mac (plain values in, the view out), so dragging never rebuilds
/// the money view.
///
/// Motion: the dates, tiles and Obi's line cross-fade as he slides; an order pill lights on the appear spring.
struct MoneyClearCardView: View {
    let base: MoneyClearBase
    let palette: MekaPalette
    let reduced: Bool
    /// Walk-through 2026-12-01 A16: Plan's one gold button; outlined in gold when Make it a goal leads.
    var gold: Bool = true
    /// Found and fixing week 10, A1: What if I save…'s amount and goal title on the same page (0 when it isn't shown), so
    /// what's left is after it too; plain values in.
    var savePence: Int64 = 0
    var saveGoalTitle: String = ""
    /// Week 10 A1: this card's monthly payment as it stands, for What if I save… beside it.
    var onWhatIf: (Int64) -> Void = { _ in }
    let onPlan: (Int64, String) -> Void
    @State private var pay: Int64? = nil
    @State private var order: String = MoneyClear.shared.BY_RATE

    private var view: MoneyClearView {
        MoneyClear.shared.view(payPence: pay ?? base.startPence, order: order, base: base, savePence: savePence, saveGoalTitle: saveGoalTitle)
    }

    var body: some View {
        let v = view
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            ForEach(v.rows, id: \.id) { r in row(r) }
            HStack(alignment: .lastTextBaseline) {
                Text(v.payLabel).font(MekaType.body).foregroundStyle(palette.textPrimary)
                Spacer()
                Text(v.pay).font(MekaType.nowTitle).foregroundStyle(palette.textPrimary).contentTransition(.numericText())
            }
            .padding(.top, MekaSpace.xxs)
            Slider(
                value: Binding(
                    get: { Double(v.payPence) / 100 },
                    set: { pounds in
                        let p = MoneyClear.shared.snap(pence: Int64((pounds * 100).rounded()), base: base)
                        if p != v.payPence { MekaHaptics.tick(); pay = p }
                    }
                ),
                in: Double(base.minPence) / 100 ... Double(base.maxPence) / 100
            )
            .tint(planInk(MoneyPlanChartGold.shared.SLIDER_IS_GOLD, palette)) // A15: the strong ink, not gold
            .accessibilityLabel("Total to pay off the cards each month, \(v.pay)")
            if !v.orders.isEmpty {
                HStack(spacing: MekaSpace.xs) {
                    ForEach(v.orders, id: \.key) { c in pill(c) }
                }
            }
            HStack(spacing: MekaSpace.xs) {
                tile(v.freeLabel, v.free, v.freeLit ? palette.money3 : planInk(MoneyPlanCardGold.shared.DEBT_FREE_IS_GOLD, palette)) // A15: not gold
                tile(v.interestLabel, v.interest, palette.textPrimary)
            }
            Text(v.vsMin).font(MekaType.caption).foregroundStyle(palette.money3)
                .fixedSize(horizontal: false, vertical: true).contentTransition(.opacity)
            HStack(alignment: .top, spacing: MekaSpace.xs) {
                Circle()
                    .fill(RadialGradient(colors: [palette.accent, palette.accent.opacity(0.35)], center: .topLeading, startRadius: 1, endRadius: 14))
                    .frame(width: 18, height: 18)
                    .padding(.top, MekaSpace.xxs)
                Text(v.obi).font(MekaType.caption).foregroundStyle(v.obiLit ? palette.money3 : palette.textSecondary)
                    .fixedSize(horizontal: false, vertical: true)
                    .contentTransition(.opacity)
            }
            .padding(MekaSpace.xs)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(RoundedRectangle(cornerRadius: MekaRadius.m, style: .continuous).fill(palette.surfaceRaised))
            let goal: String? = v.goalTitle
            Button(MoneyClear.shared.USE) {
                MekaHaptics.tick()
                let amount: Int64 = v.payPence
                let chosen: String = order
                onPlan(amount, chosen)
            }
            .buttonStyle(MekaPressStyle())
            .font(MekaType.captionStrong)
            .foregroundStyle(goal == nil ? palette.textTertiary : (gold ? palette.onAccent : planInk(MoneyPlanCardGold.shared.OUTLINE_IS_GOLD, palette)))
            .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
            .background(goal == nil ? palette.surfaceRaised : (gold ? palette.accent : palette.surface), in: Capsule())
            // Walk-through 2026-12-06 A15: when it isn't Plan's lead, outlined in the hairline with strong words, not gold.
            .overlay(Capsule().stroke(MoneyPlanCardGold.shared.OUTLINE_IS_GOLD ? palette.accent : palette.hairline, lineWidth: goal != nil && !gold ? 1 : 0))
            .accessibilityLabel("\(MoneyClear.shared.USE): \(goal ?? MoneyClear.shared.NOT_AT_PACE)")
            // Layout rule (c): how this is worked out is said once, behind Plan's foot ⓘ (MoneyTabs.info).
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: MekaRadius.l, style: .continuous).fill(palette.surface))
        .animation(MekaMotion.appear(reduced: reduced), value: v.obi)
        // Week 10 A1: What if I save… beside it reads this payment as it stands.
        .onChange(of: v.payPence, initial: true) { _, p in onWhatIf(p) }
    }

    private func row(_ r: MoneyClearRow) -> some View {
        HStack(spacing: MekaSpace.xs) {
            Text("CC").font(MekaType.captionStrong).foregroundStyle(palette.money3)
                .frame(width: 40, height: 40)
                .background(RoundedRectangle(cornerRadius: MekaRadius.m, style: .continuous).fill(palette.surfaceRaised))
            VStack(alignment: .leading, spacing: 0) {
                Text(r.name).font(MekaType.body).foregroundStyle(palette.textPrimary)
                Text(r.rate).font(MekaType.caption).foregroundStyle(r.rateLit ? palette.money3 : palette.textSecondary)
                    .contentTransition(.opacity)
            }
            Spacer()
            Text(r.owed).font(MekaType.metaStrong).foregroundStyle(palette.owedInk(true)) // Week 10 A1: as Accounts and Bills
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(r.spoken)
    }

    private func tile(_ label: String, _ value: String, _ color: Color) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(label).font(MekaType.micro).foregroundStyle(palette.textSecondary)
            // A22: where "Dec 2027 · 14 mo" wraps it breaks at the dot and drops it, each half whole (A15).
            DotListText(text: value, style: .cardTitle, glue: { PhraseGlue.shared.kept(line: $0) })
                .foregroundStyle(color).contentTransition(.opacity)
        }
        .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: MekaRadius.m, style: .continuous).fill(palette.surfaceRaised))
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(label), \(value)")
    }

    private func chipClearOff(_ c: MoneyClearChip) -> Bool {
        !c.on && !MoneyPlanCardGold.shared.ORDER_CHIP_IS_GOLD && !MoneyPlanCardGold.shared.ORDER_CHIP_UNCHOSEN_IS_FILLED
    }

    private func chipInk(_ c: MoneyClearChip) -> Color {
        if c.on && MoneyPlanCardGold.shared.ORDER_CHIP_IS_GOLD { return palette.onAccent }
        return chipClearOff(c) ? palette.textSecondary : palette.textPrimary
    }

    private func chipFill(_ c: MoneyClearChip) -> Color {
        if c.on && MoneyPlanCardGold.shared.ORDER_CHIP_IS_GOLD { return palette.accent }
        return chipClearOff(c) ? Color.clear : palette.surfaceRaised
    }

    private func chipRing(_ c: MoneyClearChip) -> Color {
        if c.on && !MoneyPlanCardGold.shared.ORDER_CHIP_IS_GOLD { return palette.textPrimary }
        return chipClearOff(c) ? palette.hairline : Color.clear
    }

    private func pill(_ c: MoneyClearChip) -> some View {
        Button(c.label) {
            guard !c.on else { return }
            MekaHaptics.tick()
            order = c.key
        }
        .buttonStyle(MekaPressStyle())
        .font(MekaType.caption)
        .lineLimit(1)
        .foregroundStyle(chipInk(c))
        .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
        // Walk-through 2026-12-06 A15: the chosen order is the raised fill ringed in the strong ink, not a gold fill.
        // 2026-12-13 A3: only the chosen chip is filled; the other is clear, hairline-ringed, in the secondary words.
        .background(chipFill(c), in: Capsule())
        .overlay(Capsule().stroke(chipRing(c), lineWidth: 1))
        .animation(MekaMotion.appear(reduced: reduced), value: c.on)
        .accessibilityLabel(c.spoken)
        .accessibilityAddTraits(c.on ? .isSelected : [])
    }
}
