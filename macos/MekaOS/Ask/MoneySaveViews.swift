@preconcurrency import MekaKit
import SwiftUI

/// Money redesign, Plan on the Mac, like the Fold's MoneySaveBlocks: **What if I save…** as one card. The slider (£25
/// steps, a tick per step), the For and Interest rows (each a menu), month-by-month bars, the total and the month it's reached, the
/// split line, Obi's line on whether it fits (amber when it doesn't) and Make it a goal. Every word and number is the
/// core's `MoneySave.view`, worked out on each change on this Mac (plain values in, the view out), so dragging never
/// rebuilds the money view.
///
/// Motion: the bars grow on the appear spring when anything changes (snap with Reduce Motion); the amount, total and
/// Obi's line cross-fade.
struct MoneySaveCardView: View {
    let base: MoneySaveBase
    let palette: MekaPalette
    let reduced: Bool
    /// Walk-through 2026-12-01 A16: Plan's one gold button (MoneyPlanLayout.lead); outlined in gold otherwise.
    var gold: Bool = true
    /// Found and fixing week 10, A1: Clear my cards' slider on the same page (0 when it isn't shown), so what's spare is
    /// after it too; plain pence in.
    var cardsPence: Int64 = 0
    /// Week 10 A1: this card's what-if as it stands (pence and its Make it a goal title), for Clear my cards beside it.
    var onWhatIf: (Int64, String) -> Void = { _, _ in }
    let onGoal: (Int64, Int32, Int32) -> Void
    @State private var amount: Int64? = nil
    @State private var months: Int32 = MoneySave.shared.DEFAULT_MONTHS
    @State private var rate: Int32 = 0

    private var view: MoneySaveView {
        MoneySave.shared.view(amountPence: amount ?? base.startPence, months: months, rateBp: rate, base: base, cardsPence: cardsPence)
    }

    var body: some View {
        let v = view
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            HStack(alignment: .lastTextBaseline) {
                Text(v.each).font(MekaType.body).foregroundStyle(palette.textPrimary)
                Spacer()
                Text(v.amount).font(MekaType.nowTitle).foregroundStyle(palette.textPrimary).contentTransition(.numericText())
            }
            Slider(
                value: Binding(
                    get: { Double(v.amountPence) / 100 },
                    set: { pounds in
                        let p = MoneySave.shared.snap(pence: Int64((pounds * 100).rounded()))
                        if p != v.amountPence { MekaHaptics.tick(); amount = p }
                    }
                ),
                in: Double(MoneySave.shared.MIN_PENCE) / 100 ... Double(MoneySave.shared.MAX_PENCE) / 100
            )
            .tint(planInk(MoneyPlanChartGold.shared.SLIDER_IS_GOLD, palette)) // A15: the strong ink, not gold
            .controlSize(.small) // README item 6: the mockup's thin track and round knob
            .accessibilityLabel("Amount to save each month, \(v.amount)")
            // Walk-through 2026-12-01 A19: how long and the rate are rows with a menu ("For · 6 months",
            // "Interest · No interest"), each choice saying what it comes to; no pill rows. Only the name String crosses.
            choiceRow(v.forRow, v.forSheet, id: "money-save-for") { months = MoneySave.shared.monthsOf(name: $0) }
            choiceRow(v.rateRow, v.rateSheet, id: "money-save-rate") { rate = MoneySave.shared.rateOf(name: $0) }
            HStack(alignment: .bottom, spacing: MekaSpace.xxs) {
                ForEach(Array(v.bars.enumerated()), id: \.offset) { _, b in
                    GeometryReader { g in
                        VStack(spacing: 0) {
                            Spacer(minLength: 0)
                            UnevenRoundedRectangle(topLeadingRadius: 4, topTrailingRadius: 4, style: .continuous)
                                .fill(planInk(MoneyPlanCardGold.shared.SAVE_TOTAL_IS_GOLD, palette).opacity(b.last ? 1 : 0.28)) // A15: not gold
                                .frame(height: g.size.height * min(max(b.share, 0.04), 1))
                        }
                    }
                    .help(b.label)
                }
            }
            .frame(height: 96)
            .padding(.top, MekaSpace.xs)
            .animation(MekaMotion.appear(reduced: reduced), value: v.bars.map(\.share))
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(v.bars.map(\.label).joined(separator: ", "))
            HStack(alignment: .lastTextBaseline, spacing: MekaSpace.xs) {
                Text(v.total).font(MekaType.greeting).foregroundStyle(planInk(MoneyPlanCardGold.shared.SAVE_TOTAL_IS_GOLD, palette)).contentTransition(.numericText())
                Text(v.end).font(MekaType.caption).foregroundStyle(palette.textSecondary)
            }
            if !v.split.isEmpty {
                Text(v.split).font(MekaType.caption).foregroundStyle(palette.textTertiary).fixedSize(horizontal: false, vertical: true)
            }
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
            Button(MoneySave.shared.MAKE_GOAL) {
                MekaHaptics.tick()
                onGoal(v.amountPence, months, rate)
            }
            .buttonStyle(MekaPressStyle())
            .font(MekaType.captionStrong)
            .foregroundStyle(gold ? palette.onAccent : planInk(MoneyPlanCardGold.shared.OUTLINE_IS_GOLD, palette))
            .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
            .background(gold ? palette.accent : palette.surface, in: Capsule())
            // Walk-through 2026-12-06 A15: when another leads, outlined in the hairline with strong words, not gold.
            .overlay(Capsule().stroke(MoneyPlanCardGold.shared.OUTLINE_IS_GOLD ? palette.accent : palette.hairline, lineWidth: gold ? 0 : 1))
            .accessibilityLabel("\(MoneySave.shared.MAKE_GOAL): \(v.goalTitle)")
            // Layout rule (c): how this is worked out is said once, behind Plan's foot ⓘ (MoneyTabs.info).
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: MekaRadius.l, style: .continuous).fill(palette.surface))
        .animation(MekaMotion.appear(reduced: reduced), value: v.obi)
        // Week 10 A1: the title moves with the amount, months and rate, so Clear my cards beside it reads the what-if.
        .onChange(of: v.goalTitle, initial: true) { _, title in onWhatIf(view.amountPence, title) }
    }

    /// One row inside the card: its title, then a menu of the choices (each with what it comes to); a pick ticks.
    private func choiceRow(_ row: NotifyChoiceRow, _ sheet: NotifyChoiceSheet, id: String, pick: @escaping (String) -> Void) -> some View {
        let lit = sheet.choices.first(where: { $0.lit })?.name ?? ""
        return HStack {
            Text(row.title).foregroundStyle(palette.textPrimary)
            Spacer()
            Picker(sheet.title, selection: Binding(get: { lit }, set: { name in
                guard name != lit else { return }
                MekaHaptics.tick()
                pick(name)
            })) {
                ForEach(sheet.choices, id: \.name) { c in Text("\(c.label) · \(c.line)").tag(c.name) }
            }
            .pickerStyle(.menu)
            .labelsHidden()
            .fixedSize()
            .help(sheet.note)
            .accessibilityLabel(row.spoken)
            .accessibilityIdentifier(id)
        }
        .font(MekaType.itemMeta)
        .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
        .background(RoundedRectangle(cornerRadius: MekaRadius.m, style: .continuous).fill(palette.surfaceRaised))
    }
}
