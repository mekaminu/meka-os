@preconcurrency import MekaKit
import SwiftUI

/// Ask → Emergency card on the Mac in the page shape (every page under Ask in one shape, slice 12; approved
/// 2026-11-11, docs/design/look/LifePage.dc.html), like the Fold's EmergencyPane: the title with its ⓘ, one gold
/// + Add (Someone to call · Where something is · A key account, each a field: "GP: Dr Patel, 01632 123456"), three
/// numbers (to call, things placed, key accounts), then Who to call, Where things are and Key accounts (five rows each,
/// See all for the rest). A line opens in place with ‹ Emergency card back: the whole line, a field to change its
/// details, and Remove. his wife reads the same card on her family page. A line holding a password, PIN or card or
/// account number is turned away: the line under the field says why in amber and the words stay to fix. Only
/// Strings cross to the core.
///
/// Found and fixing, week 8, A15 (`EmergencyGold`, as the Fold's): the help is all behind the title's ⓘ, none at the
/// foot of the page; + Add is the page's one gold thing; the back link and the part picked are in ink.
///
/// Motion: the sheet scale-fades (system); sections stagger in; + Add's choices and field and the ⓘ unfold on the
/// expand spring; a line opens and closes with a cross-fade and slide from the trailing edge; the answer line
/// cross-fades (a refused line in amber); an add gives a light haptic, a refusal or Remove a tick. Reduce
/// Motion: cross-fades.
struct EmergencySheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    @State private var infoOpen = false
    @State private var adding = false
    @State private var addChoice: String?
    @State private var text = ""
    @State private var changeText = ""
    @State private var said: CoreModel.EmergencySaid?
    /// The line that's open, if any (its row key, "line:…").
    @State private var open: String?
    /// The card whose rows are all shown (See all), if any: a part's key.
    @State private var showAll: String?

    private var gold: EmergencyGold { EmergencyGold.shared }
    private var warning: Color { gold.WARNING_IS_GOLD ? palette.accent : palette.calendar3 }
    /// Gold for the one thing that leads, else the strong ink.
    private func ink(_ isGold: Bool) -> Color { isGold ? palette.accent : palette.textPrimary }

    var body: some View {
        let rules = EmergencyPageRules.shared
        let v = model.emergency ?? EmergencyView.companion.EMPTY
        VStack(alignment: .leading, spacing: MekaSpace.m) {
            if let key = open {
                Button("‹ \(rules.TITLE)") { withAnimation(MekaMotion.expand(reduced: reduceMotion)) { open = nil; said = nil } }
                    .buttonStyle(MekaPressStyle()).font(MekaType.caption).foregroundStyle(ink(gold.CLOSE_IS_GOLD))
                lineDetail(key, v)
                    .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .trailing)))
            } else if let card = showAll {
                Button("‹ \(rules.TITLE)") { withAnimation(MekaMotion.expand(reduced: reduceMotion)) { showAll = nil } }
                    .buttonStyle(MekaPressStyle()).font(MekaType.caption).foregroundStyle(ink(gold.CLOSE_IS_GOLD))
                Text(v.groups.first(where: { $0.section == card })?.label ?? rules.TITLE)
                    .font(MekaType.nowTitle).foregroundStyle(palette.textPrimary)
                ScrollView {
                    VStack(alignment: .leading, spacing: MekaSpace.xs) {
                        ForEach(rules.allRows(view: v, cardKey: card), id: \.key) { r in
                            let key = r.key
                            Button { withAnimation(MekaMotion.expand(reduced: reduceMotion)) { open = key; showAll = nil; changeText = "" } } label: {
                                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                                    Text(r.name).font(MekaType.body).foregroundStyle(palette.textPrimary)
                                    Text(r.line).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                                }
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .contentShape(Rectangle())
                            }
                            .buttonStyle(MekaPressStyle())
                            .accessibilityElement(children: .combine)
                        }
                    }
                }
                .frame(maxHeight: 400)
                .transition(.opacity)
            } else if let page = model.emergencyPage() {
                LifePageHeader(title: page.title, info: page.info, palette: palette, infoOpen: $infoOpen, emptyCardAdds: rules.blank(view: v)) {
                    withAnimation(MekaMotion.expand(reduced: reduceMotion)) { adding.toggle(); said = nil }
                }
                .staggeredAppear(0)
                if adding { addForm(page) }
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    summaryLine(v)
                    if !adding, let said {
                        Text(said.line).font(MekaType.caption)
                            .foregroundStyle(said.refused ? warning : palette.textSecondary)
                            .fixedSize(horizontal: false, vertical: true)
                            .contentTransition(.opacity)
                            .animation(MekaMotion.appear(reduced: reduceMotion), value: said)
                    }
                }
                .staggeredAppear(1)
                if page.tileCount > 0 {
                    LifeNumberTiles(page: page, palette: palette).staggeredAppear(2)
                }
                ScrollView {
                    VStack(alignment: .leading, spacing: MekaSpace.m) {
                        ForEach(0..<Int(page.cardCount), id: \.self) { i in
                            let card = page.cardAt(index: Int32(i))
                            let cardKey = card.key
                            LifePageCardView(card: card, palette: palette, onMore: {
                                withAnimation(MekaMotion.expand(reduced: reduceMotion)) { showAll = cardKey }
                            }, onRow: { r in
                                let key = r.key
                                withAnimation(MekaMotion.expand(reduced: reduceMotion)) { open = key; said = nil; changeText = "" }
                            })
                            .staggeredAppear(3 + i)
                        }
                    }
                }
                .frame(maxHeight: 420)
            }
            HStack {
                Spacer()
                Button("Done") { dismiss() }.keyboardShortcut(.defaultAction)
            }
        }
        .padding(MekaSpace.l)
        .frame(width: 480)
        .background(palette.surface)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: open)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: showAll)
    }

    /// An open line as it is now: its part, the whole details, a field to change them and Remove.
    @ViewBuilder
    private func lineDetail(_ key: String, _ v: EmergencyView) -> some View {
        let rules = EmergencyPageRules.shared
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            if let row = rules.line(view: v, key: key) {
                let id = row.id
                let section = row.section
                let title = row.title
                Text(title).font(MekaType.upNextTitle).foregroundStyle(palette.textPrimary).accessibilityAddTraits(.isHeader)
                Text(rules.partLabel(row: row)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                // Walk-through 2026-12-20 A2 (g20 1): the field holds the details to change in place (empty for a name
                // alone), its hint names the line, and Save shows while what's typed differs from what's kept.
                let current = rules.fieldValue(row: row)
                let save = {
                    guard let typed = rules.changeText(row: row, typed: changeText) else { return }
                    let m = model
                    Task {
                        guard let r = await m.addEmergency(section: section, text: typed) else { return }
                        said = r
                    }
                }
                TextField(rules.changeHint(row: row), text: $changeText)
                    .textFieldStyle(.roundedBorder)
                    .task(id: key + "\u{1F}" + current) { changeText = current }
                    .onSubmit { save() }
                if rules.canSave(row: row, typed: changeText) {
                    Button(rules.SAVE) { save() }
                        .mekaSlimPill(palette.textPrimary, fill: palette.surfaceRaised)
                        .accessibilityLabel("\(rules.SAVE) \(title)")
                        .transition(.opacity)
                }
                if let said {
                    Text(said.line).font(MekaType.caption)
                        .foregroundStyle(said.refused ? warning : palette.textSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                        .contentTransition(.opacity)
                }
                Button("Remove") {
                    withAnimation(MekaMotion.expand(reduced: reduceMotion)) { open = nil }
                    model.removeEmergency(id)
                }
                .mekaSlimPill(palette.textSecondary, fill: palette.surfaceRaised)
                .accessibilityLabel("Remove \(title)")
            } else {
                // Removed (here or on the Fold) while it was open.
                Text(rules.GONE).font(MekaType.caption).foregroundStyle(palette.textSecondary)
            }
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(palette.background, in: RoundedRectangle(cornerRadius: MekaRadius.m))
    }

    /// Under the header: the view's line, or on a blank card (walk-through 2026-12-01 A17) its one line and button in
    /// one raised card, which opens + Add on Someone to call.
    @ViewBuilder
    private func summaryLine(_ v: EmergencyView) -> some View {
        let rules = EmergencyPageRules.shared
        if rules.blank(view: v) {
            if !adding {
                LifeEmptyCard(line: rules.EMPTY_LINE, button: rules.ADD_FIRST, palette: palette) {
                    withAnimation(MekaMotion.expand(reduced: reduceMotion)) { adding = true; addChoice = rules.ADD_FIRST_CHOICE; said = nil }
                }
                .transition(.opacity)
            }
        } else if let line = rules.headerLine(view: v) {
            // Week 7 A15: no count over the tiles that count; the partner's card keeps who keeps it.
            // g7 7: "… on their family / page" goes down whole.
            Text(LifePageRules.shared.shown(text: line)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
                .contentTransition(.opacity)
                .animation(MekaMotion.appear(reduced: reduceMotion), value: line)
        }
    }

    @ViewBuilder
    private func addForm(_ page: LifePageView) -> some View {
        let rules = EmergencyPageRules.shared
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(page.addTitle).font(MekaType.nowTitle).foregroundStyle(palette.textPrimary)
            HStack(spacing: MekaSpace.xs) {
                ForEach(0..<Int(page.addChoiceCount), id: \.self) { i in
                    let c = page.addChoiceAt(index: Int32(i))
                    let key = c.key
                    chip(c.label, lit: addChoice == key) { addChoice = key; said = nil }
                        .help(c.hint)
                }
            }
            if let choice = addChoice {
                TextField(rules.hint(choice: choice), text: $text)
                    .textFieldStyle(.roundedBorder)
                    .accessibilityLabel(rules.spokenHint(choice: choice))
                    .onSubmit { submit(choice) }
                if let said, said.refused {
                    Text(said.line).font(MekaType.caption).foregroundStyle(warning)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
        }
        .transition(.opacity)
    }

    private func submit(_ choice: String) {
        let typed = text.trimmingCharacters(in: .whitespaces)
        guard !typed.isEmpty else { return }
        let m = model
        Task {
            guard let r = await m.addEmergency(section: choice, text: typed) else { return }
            said = r
            // A refused line keeps its words to fix.
            if !r.refused { text = ""; adding = false; addChoice = nil }
        }
    }

    private func chip(_ label: String, lit: Bool, action: @escaping () -> Void) -> some View {
        let chipGold = lit && gold.CHOICE_IS_GOLD
        return Button(action: action) {
            Text(label).font(MekaType.caption).lineLimit(1)
                .foregroundStyle(chipGold ? palette.onAccent : palette.textPrimary)
                .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                .background(Capsule().fill(chipGold ? palette.accent : (lit ? palette.surfaceRaised : Color.clear)))
                .overlay(Capsule().strokeBorder(lit ? ink(chipGold) : palette.hairline, lineWidth: 1))
                .animation(MekaMotion.appear(reduced: reduceMotion), value: lit)
        }
        .buttonStyle(MekaPressStyle())
        .accessibilityAddTraits(lit ? .isSelected : [])
    }
}
