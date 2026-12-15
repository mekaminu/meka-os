@preconcurrency import MekaKit
import SwiftUI

/// Ask → Settings → Speaking up on the Mac (the JARVIS step, slice 1), like the Fold's SpeakUpPane: a section per moment
/// Obi says out loud on his own (Turn on / Turn off), How often, and Mute for 2 hours / Speak again now. The words are
/// the core's `SpeakUpRules.view`, synced with the Fold. On the Mac he speaks only while he is using it.
///
/// Walk-through week 5, A17: each moment's switch and How often are a menu under the label saying what's chosen
/// (`SpeakUpChoiceRules`), as the Fold's row and sheet, not an open Turn on / Turn off or "Up to 3 a day" pill; Mute for
/// 2 hours / Speak again now stays a button. Week 6, A17: the setting's name sits beside its menu on one row, with no
/// "YOUR TRAIN" heading over it (`SpeakUpChoiceRules.heading`); Mute keeps its heading. Week 6, A18: Mute sits in one
/// raised card (`muteCard`).
///
/// Motion: the sheet scale-fades (system); sections stagger in; a button presses in with a tick haptic and the status
/// line blends to the accent while on (`themeBlend`, the words cross-fade). Reduce Motion: cross-fades.
struct SpeakUpSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @Environment(CoreModel.self) private var model
    let palette: MekaPalette
    @State private var view: SpeakUpView?
    @State private var howOpen = false

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(SpeakUpRules.shared.TITLE).font(MekaType.upNextTitle).staggeredAppear(0)
            if let v = view {
                // Quality gate slice 55: the intro said short, How it works opens the full how-to (as Mail's switches).
                VStack(alignment: .leading, spacing: 0) {
                    Text(LoneWordGlue.shared.kept(line: v.introShort)).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                        .accessibilityLabel(v.intro)
                    if MailAutopilotPanelRules.shared.hasMore(short: v.introShort, full: v.intro) {
                        if howOpen {
                            Text(LoneWordGlue.shared.kept(line: v.intro)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                                .fixedSize(horizontal: false, vertical: true)
                                .padding(.top, MekaSpace.xs)
                                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
                                .accessibilityHidden(true)
                        }
                        Button(howOpen ? MailAutopilotPanelRules.shared.HIDE_HOW : MailAutopilotPanelRules.shared.HOW_IT_WORKS) {
                            withAnimation(MekaMotion.appear(reduced: reduceMotion)) { howOpen.toggle() }
                        }
                        .buttonStyle(.plain)
                        .font(MekaType.caption)
                        .foregroundStyle(palette.accent)
                        .padding(.top, MekaSpace.xxs)
                    }
                }
                .staggeredAppear(0)
                ForEach(Array(v.sections.enumerated()), id: \.offset) { i, s in
                    VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                        // Walk-through week 6, A17: a choice's row names it (as the Fold's), so only Mute has a heading.
                        if let heading = choices.heading(s: s) {
                            Text(heading.uppercased()).font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
                                .foregroundStyle(palette.textTertiary)
                                .accessibilityAddTraits(.isHeader)
                        }
                        if let sheet = choices.sheet(s: s) {
                            // Week 8, A13 (as the Fold's): what the choice means sits inside its card, not loose under it.
                            SettingCard(title: s.label, palette: palette) {
                                choiceMenu(sheet, s.label)
                            } lines: {
                                ForEach(s.steps, id: \.self) { step in SettingLine(text: step, palette: palette) }
                            }
                        } else {
                            muteCard(s)
                        }
                    }
                    .padding(.top, choices.heading(s: s) == nil ? 0 : MekaSpace.m)
                    .staggeredAppear(i + 1)
                }
                Text(LoneWordGlue.shared.kept(line: v.footer)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    .padding(.top, MekaSpace.m)
            }
            HStack {
                Spacer()
                Button("Done") { dismiss() }.keyboardShortcut(.defaultAction)
            }
            .padding(.top, MekaSpace.m)
        }
        .padding(MekaSpace.l)
        .frame(width: 460)
        .background(palette.surface)
        .task { view = await model.speakUpView() }
    }

    private var choices: SpeakUpChoiceRules { SpeakUpChoiceRules.shared }

    /// Walk-through week 6, A18 (as the Fold's): Mute's state, what it means and its one button sit in one raised card
    /// like the settings above it, not as bare text under its heading. The pill takes the sheet's surface on the card.
    private func muteCard(_ s: TalkSetupSection) -> some View {
        let label = s.label
        return VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            Text(LoneWordGlue.shared.kept(line: s.status)).font(MekaType.body).foregroundStyle(palette.textPrimary) // A22: never link gold
                .contentTransition(.opacity)
                .animation(MekaMotion.themeBlend(reduced: reduceMotion), value: s.lit)
            ForEach(s.steps, id: \.self) { step in
                Text(LoneWordGlue.shared.kept(line: step)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            if let action = s.action {
                Button(action) { run(label) }
                    .buttonStyle(MekaPressStyle())
                    .font(MekaType.itemMeta)
                    .foregroundStyle(palette.accent)
                    .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                    .background(palette.surface, in: Capsule())
                    .padding(.top, MekaSpace.xxs)
                    .accessibilityLabel("\(action): \(label)")
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
        .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
        .lightCardEdge(palette)
    }

    /// One choice's menu, saying what's chosen; a pick sends only the section's label and the choice's name (the core
    /// reads them to the setting, so no Kotlin object crosses back).
    private func choiceMenu(_ sheet: NotifyChoiceSheet, _ label: String) -> some View {
        let lit = sheet.choices.first(where: { $0.lit })?.name ?? ""
        return Picker(sheet.title, selection: Binding(get: { lit }, set: { name in if name != lit { choose(label, name) } })) {
            ForEach(sheet.choices, id: \.name) { c in Text(c.label).tag(c.name) }
        }
        .pickerStyle(.menu)
        .labelsHidden()
        .fixedSize()
        .help(LoneWordGlue.shared.kept(line: sheet.note))
        .accessibilityLabel(label)
    }

    private func choose(_ label: String, _ name: String) {
        MekaHaptics.tick()
        Task {
            let next = await model.speakUpChoose(label, name)
            withAnimation(MekaMotion.themeBlend(reduced: reduceMotion)) { if let next { view = next } }
        }
    }

    private func run(_ label: String) {
        MekaHaptics.tick()
        Task {
            let next = await model.speakUpAction(label)
            withAnimation(MekaMotion.themeBlend(reduced: reduceMotion)) { if let next { view = next } }
        }
    }
}

/// A setting on one raised card (walk-through 2026-12-13, A13, the Fold's choice row with its lines inside): its name with
/// what's chosen beside it, and the lines saying what it means under them, never loose on the sheet.
struct SettingCard<Control: View, Lines: View>: View {
    let title: String
    let palette: MekaPalette
    @ViewBuilder let control: () -> Control
    @ViewBuilder let lines: () -> Lines

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            HStack(spacing: MekaSpace.xs) {
                Text(LoneWordGlue.shared.kept(line: title)).font(MekaType.body).foregroundStyle(palette.textPrimary)
                Spacer(minLength: MekaSpace.xs)
                control()
            }
            lines()
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
        .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
        .lightCardEdge(palette)
    }
}

/// A line inside a [SettingCard]: what the choice means.
struct SettingLine: View {
    let text: String
    let palette: MekaPalette

    var body: some View {
        Text(LoneWordGlue.shared.kept(line: text)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
            .fixedSize(horizontal: false, vertical: true)
    }
}
