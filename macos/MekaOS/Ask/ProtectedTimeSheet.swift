@preconcurrency import MekaKit
import SwiftUI

/// Ask → More → Protected time on the Mac (protected time, slice 1), like the Fold's ProtectedTimePane: evenings from a
/// chosen time (Off · From 18:00 … 20:00) and weekends with bank holidays (Open · Protected). Plan my day and Move to
/// later never put a task into protected time; habits, booked sessions and date night are left as they are. Only two
/// Bools and an Int cross to the core.
///
/// Motion: the sheet scale-fades (system); the summary and today's line cross-fade; the sections stagger in; a chip's
/// fill blends as it is chosen (tick haptic); today's line arrives on the expand spring. Reduce Motion: cross-fades.
/// Slice 3: WORK MAIL (Waits till morning · Shows as it comes) arrives on the expand spring once something is protected.
/// Slice 4: "Open tonight, just this once" (or "… today") under today's line lifts today's protected time just this
/// once; it cross-fades to "Protect tonight again" (week 5 A8: verbs; today's line is in the text colour). Only a Bool
/// crosses to the core.
/// Quality gate slice 49: the sheet's lines keep their last words and dots together (LoneWordGlue), like the Fold's.
/// Found and fixing, week 8, A15 (`ProtectedPageRules`, as the Fold's): the two open paragraphs are behind the title's ⓘ,
/// today's line and its button are one card, and only "Protect tonight again" is gold, while he has opened it.
/// Found and fixing, week 9, A10 (g18 5, as the Fold's, `ProtectedPageRules.GROUP_GAP_DP` / `ROW_GAP_DP`): the summary,
/// today's card and the choices sit 16 pt apart, with or without today's card; the choices 8 pt apart.
struct ProtectedTimeSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    @State private var infoOpen = false
    private var page: ProtectedPageRules { ProtectedPageRules.shared }
    /// Week 9, A10: the gap between the sheet's groups (the stack itself spaces the choices 8 pt apart).
    private var groupGap: CGFloat { CGFloat(ProtectedPageRules.shared.GROUP_GAP_DP) }

    var body: some View {
        let v = model.protectedTime ?? ProtectedView.companion.EMPTY
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            LifePageHeader(title: page.TITLE, info: page.info(v: v), palette: palette, infoOpen: $infoOpen, showsAdd: false) {}
                .staggeredAppear(0)
            Text(LoneWordGlue.shared.kept(line: v.summary)).font(MekaType.body).foregroundStyle(palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
                .contentTransition(.opacity)
                .animation(MekaMotion.appear(reduced: reduceMotion), value: v.summary)
                .staggeredAppear(1)
            if let today = v.todayLine { todayCard(v, line: today) }
            // Walk-through week 5, A17: each choice is one menu saying what's chosen ("Evenings from: 19:00"), as the
            // Fold's row and sheet, not a row of chips.
            let choices = ProtectedChoiceRules.shared
            menu(choices.eveningsSheet(v: v)) { name in
                if let pick = choices.eveningNamed(name: name, current: v.fromMin) {
                    model.setProtectedTime(evenings: pick.on, fromMin: pick.fromMin, weekends: v.weekends)
                }
            }
            .padding(.top, groupGap - MekaSpace.xs)
            .staggeredAppear(2)
            menu(choices.weekendsSheet(v: v)) { name in
                if let w = choices.weekendNamed(name: name) {
                    model.setProtectedTime(evenings: v.evenings, fromMin: v.fromMin, weekends: w.boolValue)
                }
            }
            .staggeredAppear(3)
            if v.on {
                // Slice 3: work mail waits until morning.
                menu(choices.mailSheet(v: v)) { name in
                    if let hold = choices.mailNamed(name: name) { model.setProtectedMail(hold: hold.boolValue) }
                }
                // Week 10 A3 (g21 4): tonight opened just this once, the mail line agrees with tonight's card.
                if let open = choices.mailOpenNow(v: v) {
                    Text(open).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        .transition(.opacity)
                }
                if let held = v.mailLine {
                    Text(LoneWordGlue.shared.kept(line: held)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        .contentTransition(.opacity)
                        .animation(MekaMotion.appear(reduced: reduceMotion), value: held)
                        .transition(.opacity)
                }
            }
            HStack {
                Spacer()
                Button("Done") { dismiss() }.keyboardShortcut(.defaultAction)
            }
            .padding(.top, MekaSpace.m)
        }
        .animation(MekaMotion.expand(reduced: reduceMotion), value: v.todayLine)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: v.on)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: v.openToday)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: v.mailLine)
        .padding(MekaSpace.l)
        .frame(width: 560)
        .background(palette.surface)
    }

    /// How today stands, and the button that opens it just this once or protects it again (slice 4), in one card.
    private func todayCard(_ v: ProtectedView, line: String) -> some View {
        let open = !v.openToday
        let gold = page.actionIsGold(v: v)
        return VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(LoneWordGlue.shared.kept(line: line)).font(MekaType.body).foregroundStyle(palette.textPrimary)
                .fixedSize(horizontal: false, vertical: true)
                .contentTransition(.opacity)
                .animation(MekaMotion.appear(reduced: reduceMotion), value: line)
            if let action = page.action(v: v) {
                Button(action) { model.setProtectedOpenToday(open: open) }
                    .buttonStyle(MekaPressStyle())
                    .font(MekaType.itemMeta)
                    .foregroundStyle(gold ? palette.onAccent : palette.textPrimary)
                    .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                    .background(gold ? palette.accent : palette.surface, in: Capsule())
                    .contentTransition(.opacity)
                    .animation(MekaMotion.appear(reduced: reduceMotion), value: action)
            }
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
        .lightCardEdge(palette)
        // Week 9, A10: the stack's 8 pt plus this makes the group gap over today's card, as under it.
        .padding(.top, groupGap - MekaSpace.xs)
        .transition(.opacity)
    }

    /// A choice as one menu: the sheet's title, the lit choice shown, a pick passes its name back.
    private func menu(_ sheet: NotifyChoiceSheet, choose: @escaping (String) -> Void) -> some View {
        let lit = sheet.choices.first(where: { $0.lit })?.name ?? ""
        return Picker(sheet.title, selection: Binding(get: { lit }, set: { if $0 != lit { choose($0) } })) {
            ForEach(sheet.choices, id: \.name) { c in Text(c.label).tag(c.name) }
        }
        .pickerStyle(.menu).fixedSize()
        .help(LoneWordGlue.shared.kept(line: sheet.note))
    }
}
