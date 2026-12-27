@preconcurrency import MekaKit
import AppKit
import SwiftUI

/// Ask → More → Family on the Mac (family sharing with his wife, slice 4), like the Fold's FamilyPane: make his wife's
/// private link to the shopping list and send it (the system share menu, or Copy link), see whether she has opened it
/// ("Joined Sat 10 Oct · seen today") and turn it off. The link just made is held only while the sheet is open (it carries
/// the link's secret), never saved.
///
/// Walk-through 2026-12-01 A18: in the shared Life page shape (`FamilyPageRules`): the title with its ⓘ (what is shared,
/// that nothing else leaves Navilife, what School emails does), one gold + Add whose chooser offers "A link for
/// <partner>" or says in one line why it can't, its tiles (joined, waiting), Shared with (a link's row opens in place with ‹ Family back
/// and Turn off) and School emails as one card whose rows open in place with their On · Off menu. No sharing paragraph,
/// summary or "what changed" line on the page. Only Strings cross to the core.
///
/// Motion: the sheet scale-fades (system); a shimmer until the server answers; sections stagger in; the ⓘ, the chooser
/// and "Link made" unfold on the expand spring; a row opens and closes with a cross-fade and slide from the trailing
/// edge; a link's line cross-fades; Make a link gives a light haptic, Turn off a tick. Reduce Motion: cross-fades.
struct FamilySheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    /// The link just made: its id, name, address and share text (Strings only), while the sheet is open.
    @State private var made: (id: String, name: String, url: String, shareText: String, note: String)?
    @State private var copied = false
    @State private var infoOpen = false
    @State private var adding = false
    /// The row that's open in place (a link's or a School emails switch's row key), if any.
    @State private var open: String?

    var body: some View {
        let rules = FamilyPageRules.shared
        let page = rules.page(v: model.family, lead: model.schoolLead)
        VStack(alignment: .leading, spacing: MekaSpace.m) {
            if let key = open {
                Button("‹ \(rules.TITLE)") { withAnimation(MekaMotion.expand(reduced: reduceMotion)) { open = nil } }
                    .buttonStyle(.link).font(MekaType.caption)
                detail(key)
                    .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .trailing)))
            } else {
                // Gold only while its sheet can make a link (walk-through 2026-12-06 A11); outlined, it still says why.
                // Week 10 A3 (g18 4): no + Add at all until this Mac is connected (`showsAdd`).
                LifePageHeader(title: page.title, info: page.info, palette: palette, infoOpen: $infoOpen,
                               quietAdd: rules.quietAdd(v: model.family), showsAdd: rules.showsAdd(v: model.family)) {
                    withAnimation(MekaMotion.expand(reduced: reduceMotion)) { adding.toggle() }
                }
                .staggeredAppear(0)
                if adding { chooser(page).transition(.opacity) }
                // Why the server couldn't be read is the Shared with card's own last line (week 9 A11, `problemLine`).
                if let made { madeCard(made).transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top))) }
                if model.family == nil {
                    SkeletonRows(count: 2, palette: palette)
                } else {
                    if page.tileCount > 0 {
                        LifeNumberTiles(page: page, palette: palette).staggeredAppear(1)
                    }
                    ScrollView {
                        VStack(alignment: .leading, spacing: MekaSpace.m) {
                            ForEach(0..<Int(page.cardCount), id: \.self) { i in
                                let card = page.cardAt(index: Int32(i))
                                LifePageCardView(card: card, palette: palette, onMore: {
                                    withAnimation(MekaMotion.expand(reduced: reduceMotion)) { open = rules.LINKS_KEY }
                                }, onRow: { r in
                                    let key = r.key
                                    withAnimation(MekaMotion.expand(reduced: reduceMotion)) { open = key }
                                })
                                .staggeredAppear(2 + i)
                                if card.key == rules.LINKS_KEY, let connect = rules.connectAction(v: model.family) {
                                    Button(connect) {
                                        MekaHaptics.light(); dismiss(); model.connectThisDevice(reduced: reduceMotion)
                                    }
                                    .buttonStyle(MekaPressStyle()).font(MekaType.itemMeta).foregroundStyle(palette.textPrimary)
                                    .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                                    .background(palette.surfaceRaised, in: Capsule())
                                }
                                if card.key == rules.SCHOOL_KEY, let note = rules.schoolNote(lead: model.schoolLead) {
                                    Text(LoneWordGlue.shared.kept(line: note)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                                        .fixedSize(horizontal: false, vertical: true)
                                }
                            }
                        }
                    }
                    .frame(maxHeight: 420)
                }
            }
            HStack {
                Spacer()
                Button("Done") { dismiss() }.keyboardShortcut(.defaultAction)
            }
        }
        .padding(MekaSpace.l)
        .frame(width: 480)
        .background(palette.surface)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: model.family?.problem)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: open)
        .task { await model.refreshFamily() }
    }

    /// + Add: the partner's link, or one line saying why it can't be made now.
    @ViewBuilder
    private func chooser(_ page: LifePageView) -> some View {
        let rules = FamilyPageRules.shared
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(page.addTitle).font(MekaType.nowTitle).foregroundStyle(palette.textPrimary)
            if let note = rules.addNote(v: model.family) {
                Text(LoneWordGlue.shared.kept(line: note)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            ForEach(0..<Int(page.addChoiceCount), id: \.self) { i in
                let c = page.addChoiceAt(index: Int32(i))
                Button {
                    MekaHaptics.light()
                    Task {
                        if let link = await model.inviteFamily() {
                            withAnimation(MekaMotion.expand(reduced: reduceMotion)) {
                                made = (link.id, link.name, link.url, link.shareText, link.note)
                                adding = false
                            }
                        }
                    }
                } label: {
                    VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                        Text(c.label).font(MekaType.body).foregroundStyle(palette.textPrimary)
                        Text(LifePageRules.shared.shown(text: c.hint)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                    .background(palette.background, in: RoundedRectangle(cornerRadius: MekaRadius.m))
                }
                .buttonStyle(MekaPressStyle())
                .disabled(model.familyBusy)
            }
        }
    }

    /// The link just made: shown once, with Share… and Copy link (in the page's ink: + Add is the one gold action).
    private func madeCard(_ made: (id: String, name: String, url: String, shareText: String, note: String)) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text("Link made for \(made.name)").font(MekaType.body).foregroundStyle(palette.textPrimary)
            Text(LoneWordGlue.shared.kept(line: made.note)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
            HStack(spacing: MekaSpace.xs) {
                ShareLink(item: made.shareText) { Text("Share…") }
                    .buttonStyle(MekaPressStyle())
                    .simultaneousGesture(TapGesture().onEnded { MekaHaptics.light() })
                Button(copied ? "Copied" : "Copy link") {
                    MekaHaptics.light()
                    let board = NSPasteboard.general
                    board.clearContents()
                    board.setString(made.shareText, forType: .string)
                    copied = true
                }
                .buttonStyle(MekaPressStyle())
                .contentTransition(.opacity)
                .animation(MekaMotion.appear(reduced: reduceMotion), value: copied)
            }
            .font(MekaType.itemMeta)
            .foregroundStyle(palette.textPrimary)
        }
        .padding(.horizontal, MekaSpace.m)
        .padding(.vertical, MekaSpace.xs)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(palette.background, in: RoundedRectangle(cornerRadius: MekaRadius.m))
    }

    /// A row opened in place: every link (See all), one link with Turn off, or one School emails switch with its menu.
    @ViewBuilder
    private func detail(_ key: String) -> some View {
        let rules = FamilyPageRules.shared
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            if key == rules.LINKS_KEY {
                Text(rules.LINKS_TITLE).font(MekaType.upNextTitle).foregroundStyle(palette.textPrimary).accessibilityAddTraits(.isHeader)
                ForEach(model.family?.rows ?? [], id: \.id) { r in
                    let rowKey = rules.rowKey(id: r.id)
                    Button {
                        withAnimation(MekaMotion.expand(reduced: reduceMotion)) { open = rowKey }
                    } label: {
                        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                            Text(r.title).font(MekaType.body).foregroundStyle(palette.textPrimary)
                            Text(LoneWordGlue.shared.kept(line: r.line)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    .buttonStyle(MekaPressStyle())
                }
            } else if let switchKey = rules.leadOf(rowKey: key) {
                if let row = model.schoolLead?.rows.first(where: { $0.key == switchKey }) {
                    SchoolLeadSwitch(row: row, palette: palette) { name in
                        guard let on = SchoolLeadChoiceRules.shared.named(on: row.on, name: name)?.boolValue else { return }
                        MekaHaptics.tick()
                        Task { _ = await model.setSchoolLead(switchKey, on: on) }
                    }
                }
            } else if let row = rules.link(v: model.family, rowKey: key) {
                let id = row.id
                Text(row.title).font(MekaType.upNextTitle).foregroundStyle(palette.textPrimary).accessibilityAddTraits(.isHeader)
                Text(LoneWordGlue.shared.kept(line: row.line)).font(MekaType.body).foregroundStyle(palette.textPrimary)
                    .contentTransition(.opacity)
                    .animation(MekaMotion.appear(reduced: reduceMotion), value: row.line)
                if let made, made.id == id { madeCard(made) }
                if row.canTurnOff {
                    Button(rules.TURN_OFF) {
                        MekaHaptics.tick()
                        Task {
                            await model.turnOffFamily(id)
                            if made?.id == id { made = nil }
                        }
                    }
                    .buttonStyle(MekaPressStyle())
                    .font(MekaType.itemMeta)
                    .foregroundStyle(palette.critical)
                    .disabled(model.familyBusy)
                    .accessibilityLabel("Turn off \(row.title)'s link")
                }
            } else {
                Text(rules.GONE).font(MekaType.caption).foregroundStyle(palette.textSecondary)
            }
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(palette.background, in: RoundedRectangle(cornerRadius: MekaRadius.m))
    }
}

/// Slice 4d: one School emails switch; walk-through week 5, A17: an On · Off menu built from the core's sheet
/// (`SchoolLeadChoiceRules`), as the Fold's row and sheet, not an open toggle. Dimmed with its reason under it when it
/// can't be chosen (a reminder whose task is off, or school events off altogether).
private struct SchoolLeadSwitch: View {
    let row: SchoolLeadRow
    let palette: MekaPalette
    /// The picked choice's name; the core says what it sets.
    let onPick: (String) -> Void
    @Environment(\.mekaReduceMotion) private var reduceMotion

    var body: some View {
        let sheet = SchoolLeadChoiceRules.shared.sheet(key: row.key, on: row.on, mac: true)
        let why = SchoolLeadChoiceRules.shared.reason(r: row)
        let lit = sheet?.choices.first(where: { $0.lit })?.name ?? ""
        return HStack(spacing: MekaSpace.m) {
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                Text(row.title).font(MekaType.body).foregroundStyle(row.enabled ? palette.textPrimary : palette.textTertiary)
                if let why {
                    Text(LoneWordGlue.shared.kept(line: why)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                        .fixedSize(horizontal: false, vertical: true)
                        .transition(.opacity)
                }
            }
            Spacer()
            if let sheet {
                Picker(sheet.title, selection: Binding(get: { lit }, set: { name in if name != lit { onPick(name) } })) {
                    ForEach(sheet.choices, id: \.name) { c in Text(c.label).tag(c.name) }
                }
                .pickerStyle(.menu)
                .labelsHidden()
                .fixedSize()
                .disabled(!row.enabled)
                .help(LoneWordGlue.shared.kept(line: sheet.choices.first(where: { $0.lit })?.line ?? sheet.note))
            }
        }
        .padding(.vertical, MekaSpace.xxs)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: why)
        .accessibilityElement(children: .contain)
        .accessibilityLabel(SchoolLeadChoiceRules.shared.row(r: row).spoken)
    }
}
