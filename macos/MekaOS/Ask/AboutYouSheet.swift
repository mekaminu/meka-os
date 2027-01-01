@preconcurrency import MekaKit
import SwiftUI

/// Ask → Settings → About you on the Mac (rule 13, slice 1), like the Fold's AboutYouPane: who's who, home and work,
/// typed once and kept in Meka's own synced data rather than MEKA's code. Each line is a field holding what's there;
/// Return saves it (blank clears it, with Undo). The partner's Watch for requests and Handle her requests menus (On ·
/// Off, walk-through week 5 A17), then the children (Remove on
/// each, a field to add one: "Alex, U7, Oakfield School"). Only Strings, an Int and a Bool cross to the core.
///
/// Motion: the sheet scale-fades (system); the summary and each line under a field cross-fade (a refusal in the accent
/// with a tick haptic, a save a light one); rows stagger in; children arrive and leave on the expand spring; the
/// words under each On · Off menu cross-fade. Reduce Motion: cross-fades.
struct AboutYouSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    /// Per field key: what its field holds (nil = what's stored) and what the last save said. Walk-through 2026-12-20 A6
    /// (g18 11): `said` holds the last save only, so "Saved" never shows under two fields at once.
    @State private var texts: [String: String] = [:]
    @State private var said: [String: CoreModel.AboutSaid] = [:]
    @State private var childText = ""

    var body: some View {
        let v = model.aboutYou ?? AboutYouView.companion.EMPTY
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(AboutYouRules.shared.TITLE).font(MekaType.pageTitle).tracking(MekaType.pageTitleTracking).staggeredAppear(0)
            Text(v.summary).font(MekaType.body).foregroundStyle(palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
                .contentTransition(.opacity)
                .animation(MekaMotion.appear(reduced: reduceMotion), value: v.summary)
                .staggeredAppear(1)
            ScrollView {
                VStack(alignment: .leading, spacing: MekaSpace.xs) {
                    ForEach(Array(v.rows.enumerated()), id: \.element.field.key) { i, row in
                        let partner = row.field.key == AboutYouFields.shared.PARTNER_EMAIL
                        line(row, watch: partner ? v.watchLine : nil, watching: v.partnerWatch,
                             handle: partner ? v.handleLine : nil, handling: v.partnerHandle, partnerName: v.partnerName)
                            .staggeredAppear(2 + i)
                    }
                    children(v).staggeredAppear(2 + v.rows.count)
                }
                .animation(MekaMotion.expand(reduced: reduceMotion), value: v.children.map(\.name))
            }
            .frame(maxHeight: 520)
            HStack {
                Spacer()
                Button("Done") { dismiss() }.keyboardShortcut(.defaultAction)
            }
            .padding(.top, MekaSpace.m)
        }
        .padding(MekaSpace.l)
        .frame(width: 480)
        .background(palette.surface)
    }

    @ViewBuilder
    private func line(_ row: AboutRow, watch: String?, watching: Bool, handle: String?, handling: Bool, partnerName: String?) -> some View {
        let key = row.field.key
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            // A field's line belongs to its field: a wider gap before the next label (quality gate slice 26).
            Text(row.label).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                .padding(.top, MekaSpace.m)
            TextField(row.hint, text: Binding(get: { texts[key] ?? row.value ?? "" }, set: { texts[key] = $0 }))
                .textFieldStyle(.roundedBorder)
                .accessibilityLabel(row.spokenHint)
                .onSubmit {
                    let typed = texts[key] ?? row.value ?? ""
                    Task {
                        guard let r = await model.setAboutYou(key: key, text: typed) else { return }
                        said = [key: r]
                        if !r.refused { texts[key] = nil } // show what's stored again
                    }
                }
            saidLine(said[key], fallback: row.line) { back in
                Task { if let r = await model.setAboutYou(key: key, text: back) { said = [key: r]; texts[key] = nil } }
            }
            // Walk-through week 5, A17: the partner's switches are On · Off menus from the core's sheets, as the Fold's
            // rows and sheets, the lit choice's words under each.
            if watch != nil {
                choiceRow(choices.watchRow(on: watching), choices.watchSheet(partner: partnerName, on: watching)) { name in
                    if let on = choices.named(on: watching, name: name)?.boolValue { model.setAboutYouPartnerWatch(on) }
                }
            }
            // "Handle her requests for me" (2026-11-11): on by default, shown while her messages are watched; titled by
            // her name once she's named ("Handle Morgan's requests for me").
            if handle != nil {
                choiceRow(choices.handleRow(partner: partnerName, on: handling), choices.handleSheet(partner: partnerName, on: handling)) { name in
                    if let on = choices.named(on: handling, name: name)?.boolValue { model.setAboutYouPartnerHandle(on) }
                }
            }
        }
    }

    private var choices: AboutYouChoiceRules { AboutYouChoiceRules.shared }

    /// One On · Off row: its title and a menu saying what's in force, the lit choice's words under it; a pick sends only
    /// the choice's name (a Bool crosses to the core).
    private func choiceRow(_ row: NotifyChoiceRow, _ sheet: NotifyChoiceSheet, pick: @escaping (String) -> Void) -> some View {
        let lit = sheet.choices.first(where: { $0.lit })
        let litName = lit?.name ?? ""
        return VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            HStack {
                Text(row.title).font(MekaType.body).foregroundStyle(palette.textPrimary)
                Spacer()
                Picker(sheet.title, selection: Binding(get: { litName }, set: { name in if name != litName { pick(name) } })) {
                    ForEach(sheet.choices, id: \.name) { c in Text(c.label).tag(c.name) }
                }
                .pickerStyle(.menu)
                .labelsHidden()
                .fixedSize()
                .help(LoneWordGlue.shared.kept(line: sheet.note))
                .accessibilityLabel(row.spoken)
            }
            Text(LoneWordGlue.shared.kept(line: lit?.line ?? "")).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                .contentTransition(.opacity)
                .animation(MekaMotion.appear(reduced: reduceMotion), value: litName)
        }
        .padding(.top, MekaSpace.xs)
    }

    @ViewBuilder
    private func children(_ v: AboutYouView) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text("CHILDREN")
                .font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
                .foregroundStyle(palette.textTertiary)
                .padding(.top, MekaSpace.m)
            if let empty = v.childrenEmpty {
                Text(empty).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            ForEach(v.children, id: \.index) { c in
                HStack(spacing: MekaSpace.xs) {
                    VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                        Text(c.name).font(MekaType.body).foregroundStyle(palette.textPrimary)
                        Text(c.line).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    }
                    .accessibilityElement(children: .combine)
                    .accessibilityLabel(c.spoken)
                    Spacer()
                    Button("Remove") {
                        let index = c.index
                        Task { if let r = await model.removeAboutYouChild(index) { said = ["children": r] } }
                    }
                    .mekaSlimPill(palette.textSecondary, fill: palette.surfaceRaised)
                    .accessibilityLabel("Remove \(c.name)")
                }
                .padding(.horizontal, MekaSpace.m)
                .padding(.vertical, MekaSpace.xs)
                .background(palette.background, in: RoundedRectangle(cornerRadius: MekaRadius.m))
                .mekaHoverLift()
                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
            TextField(v.childHint, text: $childText)
                .textFieldStyle(.roundedBorder)
                .accessibilityLabel(v.childDescription)
                .onSubmit {
                    let typed = childText
                    childText = ""
                    Task {
                        guard let r = await model.addAboutYouChild(typed) else { return }
                        said = ["children": r]
                        if r.refused { childText = typed } // keep the words to fix
                    }
                }
            saidLine(said["children"], fallback: nil) { back in
                Task { if let r = await model.addAboutYouChild(back) { said = ["children": r] } }
            }
        }
    }

    /// What the last save said (the accent when refused) with Undo after a clear or a removal; else the row's line.
    @ViewBuilder
    private func saidLine(_ s: CoreModel.AboutSaid?, fallback: String?, undo: @escaping (String) -> Void) -> some View {
        if let s {
            HStack(spacing: MekaSpace.m) {
                Text(s.line).font(MekaType.caption)
                    .foregroundStyle(s.refused ? palette.accent : palette.textSecondary)
                    .fixedSize(horizontal: false, vertical: true)
                if let back = s.undo {
                    Button("Undo") { undo(back) }
                        .mekaSlimPill(palette.accent, fill: palette.surfaceRaised)
                }
            }
            .contentTransition(.opacity)
            .animation(MekaMotion.appear(reduced: reduceMotion), value: s)
        } else if let fallback {
            Text(LoneWordGlue.shared.kept(line: fallback)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
        }
    }
}
