@preconcurrency import MekaKit
import AppKit
import SwiftUI

/// Ask → What Navilife knows on the Mac in the page shape (every page under Ask in one shape, slice 13; approved
/// 2026-11-11, docs/design/look/LifePage.dc.html), like the Fold's FactsPane: the title with its ⓘ, one gold + Add
/// (A fact · A fact kept from the AI, each a field: "Car reg: AB12 CDE"), three numbers (how many facts, how many Obi can
/// use, how many kept from the AI), then one card a group (Sizes, Health and care, Car, Home and utilities, Family and
/// school, Other; five rows each, See all for the rest). A fact opens in place with ‹ What Navilife knows back: the
/// fact whole, a field to change it, Copy (the fact alone on the pasteboard), Keep from AI (or Let Navilife use it)
/// and Remove. A line holding a password, PIN or card, bank or ID number is turned away: the line under the field says
/// why in amber and the words stay to fix. Only Strings and a Bool cross to the core.
///
/// Found and fixing, week 8, A15 (`FactsGold`, as the Fold's): the help is all behind the title's ⓘ, none at the foot of
/// the page; + Add is the page's one gold thing and Copy an open fact's; the back link, the kind picked and "Kept from AI"
/// are in ink.
///
/// Motion: the sheet scale-fades (system); sections stagger in; + Add's choices and field and the ⓘ unfold on the
/// expand spring; a fact opens and closes with a cross-fade and slide from the trailing edge; the answer line and a
/// fact's "Kept from AI" cross-fade (a refused line in amber); an add or a Copy gives a light haptic, a
/// refusal, Keep from AI and Remove a tick. Reduce Motion: cross-fades.
struct FactsSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    @State private var infoOpen = false
    @State private var adding = false
    @State private var addChoice: String?
    @State private var text = ""
    @State private var changeText = ""
    @State private var said: CoreModel.FactSaid?
    /// The fact that's open, if any (its row key, "fact:…").
    @State private var open: String?
    /// The card whose rows are all shown (See all), if any: a group's key.
    @State private var showAll: String?

    private var gold: FactsGold { FactsGold.shared }
    private var warning: Color { gold.WARNING_IS_GOLD ? palette.accent : palette.calendar3 }
    /// Gold for the one thing that leads, else the strong ink.
    private func ink(_ isGold: Bool) -> Color { isGold ? palette.accent : palette.textPrimary }

    var body: some View {
        let rules = FactsPageRules.shared
        let v = model.facts ?? FactsView.companion.EMPTY
        VStack(alignment: .leading, spacing: MekaSpace.m) {
            if let key = open {
                Button("‹ \(rules.TITLE)") { withAnimation(MekaMotion.expand(reduced: reduceMotion)) { open = nil; said = nil } }
                    .buttonStyle(MekaPressStyle()).font(MekaType.caption).foregroundStyle(ink(gold.CLOSE_IS_GOLD))
                factDetail(key, v)
                    .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .trailing)))
            } else if let card = showAll {
                Button("‹ \(rules.TITLE)") { withAnimation(MekaMotion.expand(reduced: reduceMotion)) { showAll = nil } }
                    .buttonStyle(MekaPressStyle()).font(MekaType.caption).foregroundStyle(ink(gold.CLOSE_IS_GOLD))
                Text(v.groups.first(where: { $0.group == card })?.label ?? rules.TITLE)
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
            } else if let page = model.factsPage() {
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

    /// An open fact as it is now: its group, the fact whole, a field to change it, Copy, Keep from AI and Remove.
    @ViewBuilder
    private func factDetail(_ key: String, _ v: FactsView) -> some View {
        let rules = FactsPageRules.shared
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            if let row = rules.fact(view: v, key: key) {
                let id = row.id
                let label = row.label
                let kept = row.keptFromAi
                Text(label).font(MekaType.upNextTitle).foregroundStyle(palette.textPrimary).accessibilityAddTraits(.isHeader)
                Text(rules.groupLabel(row: row)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                if let line = row.aiLine {
                    Text(line).font(MekaType.caption).foregroundStyle(gold.KEPT_IS_GOLD ? palette.accent : palette.textSecondary)
                        .contentTransition(.opacity)
                }
                // Walk-through 2026-12-20 A2 (g20 1): the field holds the fact to change in place, its hint names the fact,
                // and Save shows while what's typed differs from what's kept.
                let current = rules.fieldValue(row: row)
                let save = {
                    guard let typed = rules.changeText(row: row, typed: changeText) else { return }
                    let m = model
                    Task {
                        guard let r = await m.addFact(typed) else { return }
                        said = r
                    }
                }
                TextField(rules.changeHint(row: row), text: $changeText)
                    .textFieldStyle(.roundedBorder)
                    .task(id: key + "\u{1F}" + current) { changeText = current }
                    .onSubmit { save() }
                if rules.canSave(row: row, typed: changeText) {
                    Button(rules.SAVE) { save() }
                        .mekaSlimPill(gold.SAVE_IS_GOLD ? palette.onAccent : palette.textPrimary, fill: gold.SAVE_IS_GOLD ? palette.accent : palette.surfaceRaised)
                        .accessibilityLabel("\(rules.SAVE) \(label)")
                        .transition(.opacity)
                }
                if let said {
                    Text(said.line).font(MekaType.caption)
                        .foregroundStyle(said.refused ? warning : palette.textSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                        .contentTransition(.opacity)
                }
                HStack(spacing: MekaSpace.m) {
                    Button(FactRules.shared.COPY_BUTTON) { copy(row) }
                        .mekaSlimPill(gold.COPY_IS_GOLD ? palette.onAccent : palette.textSecondary, fill: gold.COPY_IS_GOLD ? palette.accent : palette.surfaceRaised)
                        .accessibilityLabel(row.copySpoken)
                    Button(row.aiButton) { model.setFactAi(id, use: kept) }
                        .mekaSlimPill(palette.textSecondary, fill: palette.surfaceRaised)
                        .accessibilityLabel("\(row.aiButton): \(label)")
                    Button("Remove") {
                        withAnimation(MekaMotion.expand(reduced: reduceMotion)) { open = nil }
                        model.removeFact(id)
                    }
                    .mekaSlimPill(palette.textSecondary, fill: palette.surfaceRaised)
                    .accessibilityLabel("Remove \(label)")
                }
            } else {
                // Removed (here or on the Fold) while it was open.
                Text(rules.GONE).font(MekaType.caption).foregroundStyle(palette.textSecondary)
            }
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(palette.background, in: RoundedRectangle(cornerRadius: MekaRadius.m))
    }

    /// Copy: the fact alone goes on the pasteboard (the row's own String) and the line under it says what was copied.
    private func copy(_ row: FactRow) {
        let board = NSPasteboard.general
        board.clearContents()
        board.setString(row.copyText, forType: .string)
        MekaHaptics.light()
        said = CoreModel.FactSaid(line: FactRules.shared.copiedLine(row: row), refused: false)
    }

    /// Under the header: the view's line, or on a blank page (walk-through 2026-11-22 A15) its one line and button in
    /// one raised card, which opens + Add on A fact.
    @ViewBuilder
    private func summaryLine(_ v: FactsView) -> some View {
        let rules = FactsPageRules.shared
        if rules.blank(view: v) {
            if !adding {
                LifeEmptyCard(line: rules.EMPTY_LINE, button: rules.ADD_FIRST, palette: palette) {
                    withAnimation(MekaMotion.expand(reduced: reduceMotion)) { adding = true; addChoice = rules.ADD_FACT; said = nil }
                }
                .transition(.opacity)
            }
        } else if let line = rules.headerLine(view: v) {
            // Week 7 A15: the tiles are the numbers, said once; no line repeats them here.
            Text(line).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
                .contentTransition(.opacity)
                .animation(MekaMotion.appear(reduced: reduceMotion), value: line)
        }
    }

    @ViewBuilder
    private func addForm(_ page: LifePageView) -> some View {
        let rules = FactsPageRules.shared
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
        let kept = FactsPageRules.shared.keepsFromAi(choice: choice)
        let m = model
        Task {
            guard let r = await m.addFact(typed, keptFromAi: kept) else { return }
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
