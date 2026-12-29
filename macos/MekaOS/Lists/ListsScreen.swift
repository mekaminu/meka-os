@preconcurrency import MekaKit
import SwiftUI

/// The Lists tabs, in order (same as the Fold).
enum ListTab: Int, CaseIterable, Identifiable {
    case waiting, someday, decisions, renewals, shopping
    var id: Int { rawValue }
    /// The core's name for this list (ListsPageRules.tabFor).
    var key: String {
        switch self {
        case .waiting: "waiting"
        case .someday: "someday"
        case .decisions: "decisions"
        case .renewals: "renewals"
        case .shopping: "shopping"
        }
    }
    var label: String {
        switch self {
        case .waiting: "Promises"
        case .someday: "Someday"
        case .decisions: "Decisions"
        case .renewals: "Renewals"
        case .shopping: "Shopping"
        }
    }
}

/// LISTS on the Mac (build plan M1): Promises both ways (People, slice 1: what you promised, with a by-day, then what
/// you're waiting for, with chase dates), Someday (kinds), Decisions (review dates), Renewals
/// (the renewals and bills radar, `RenewalsSection.swift`) and Shopping (the shared list, `ShoppingSection.swift`), synced
/// with the Fold. A segmented control switches lists; clicking a row unfolds its actions (date presets are menus, as
/// rule 7 allows). "Got it" and "Do it now" make the row leave like a completion. Due chases and reviews are lit in the
/// strong ink (`ListsGold`: + Add is the page's one gold). Nothing is chased, decided or promoted for you. Reduce Motion: cross-fades only.
struct ListsScreen: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.colorScheme) private var scheme
    @Environment(\.mekaReduceMotion) private var reduceMotion
    private var palette: MekaPalette { scheme == .dark ? .dark : .light }

    @State private var tab: ListTab = .waiting
    @State private var open: String?
    @State private var infoOpen = false
    @State private var adding = false
    @State private var addChoice: String?

    static let kinds: [SomedayKind] = [.idea, .purchase, .project, .trip, .book, .research, .application, .homeImprovement, .trading, .other]

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: MekaSpace.xs) {
                if let page = model.listsPage() {
                    LifePageHeader(title: page.title, info: page.info, palette: palette, infoOpen: $infoOpen, emptyCardAdds: isBlank) {
                        MekaHaptics.tick()
                        withAnimation(MekaMotion.expand(reduced: reduceMotion)) { adding.toggle() }
                    }
                    .staggeredAppear(0)
                    if adding { addForm(page) }
                    if isBlank {
                        // Walk-through 2026-12-27 A10 (g13 6): every list empty is one raised card under the header, not
                        // a line over the tabs with nothing under the chosen one. Its button opens + Add's choices; + Add steps back.
                        LifeEmptyCard(line: ListsPageRules.shared.BLANK_CARD_LINE, button: ListsPageRules.shared.ADD_FIRST, palette: palette) {
                            MekaHaptics.tick()
                            withAnimation(MekaMotion.expand(reduced: reduceMotion)) { adding = true }
                        }
                        .staggeredAppear(1)
                    } else {
                        // Week 10 A11 (g13 5): the line says only what the tiles below don't (decisions to review,
                        // further renewals); with nothing beyond them there's no line, not "Nothing to chase…".
                        if let line = model.lists.flatMap({ ListsPageRules.shared.summaryShown(view: $0) }) {
                            Text(line)
                                .font(MekaType.itemMeta)
                                .foregroundStyle(palette.listInk(ListsGold.shared.DUE_LINE_IS_GOLD))
                                .contentTransition(.opacity)
                                .staggeredAppear(1)
                        }
                    }
                    // A blank page says it once, in its card above (walk-through 2026-11-22, A15): no "None" tiles under it.
                    if model.lists.map({ ListsPageRules.shared.showsTiles(view: $0) }) ?? false {
                        LifeNumberTiles(page: page, palette: palette)
                            .padding(.vertical, MekaSpace.xs)
                            .staggeredAppear(2)
                    }
                }
                if !isBlank {
                    Picker("List", selection: Binding(get: { tab }, set: { new in
                        MekaHaptics.tick()
                        withAnimation(MekaMotion.replan(reduced: reduceMotion)) { tab = new; open = nil }
                    })) {
                        ForEach(ListTab.allCases) { t in Text(tabLabel(t)).tag(t) }
                    }
                    .pickerStyle(.segmented)
                    .labelsHidden()
                    .frame(maxWidth: 640)
                    .padding(.bottom, MekaSpace.m)
                    .staggeredAppear(3)

                    Group {
                        switch tab {
                        case .waiting: waiting
                        case .someday: someday
                        case .decisions: decisions
                        case .renewals: RenewalsSection(palette: palette, open: $open)
                        case .shopping: ShoppingSection(palette: palette)
                        }
                    }
                    .id(tab)
                    .transition(.opacity)
                }

            }
            .frame(maxWidth: 720, alignment: .leading)
            .padding(.horizontal, MekaSpace.gutterWide)
            .padding(.vertical, MekaSpace.xl)
            .animation(MekaMotion.replan(reduced: reduceMotion), value: rowIDs)
            .animation(MekaMotion.expand(reduced: reduceMotion), value: open)
            .animation(MekaMotion.expand(reduced: reduceMotion), value: adding)
            .animation(MekaMotion.expand(reduced: reduceMotion), value: addChoice)
            .animation(MekaMotion.replan(reduced: reduceMotion), value: isBlank)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .background(palette.background)
        .onAppear { takeOpenItem() }
        .onChange(of: model.openItem) { takeOpenItem() }
    }

    /// Every list empty (ListsPageRules.showsBlankCard): the page is its header and one card, no tabs.
    private var isBlank: Bool {
        model.lists.map { ListsPageRules.shared.showsBlankCard(view: $0) } ?? false
    }

    /// + Add (the page shape, slice 17): which list, then that list's own form; an add folds it away and shows its tab.
    private func addForm(_ page: LifePageView) -> some View {
        let rules = ListsPageRules.shared
        return VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(page.addTitle).font(MekaType.nowTitle).foregroundStyle(palette.textPrimary)
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: MekaSpace.xs, alignment: .leading), count: 3),
                      alignment: .leading, spacing: MekaSpace.xs) {
                ForEach(0..<Int(page.addChoiceCount), id: \.self) { i in
                    let c = page.addChoiceAt(index: Int32(i))
                    let key = c.key
                    Button {
                        MekaHaptics.tick()
                        addChoice = key
                    } label: {
                        Text(c.label).font(MekaType.caption).lineLimit(1)
                            .foregroundStyle(addChoice == key ? palette.background : palette.textPrimary)
                            .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                            .background(Capsule().fill(addChoice == key ? palette.listInk(ListsGold.shared.SHEET_CHOICE_IS_GOLD) : palette.surfaceRaised))
                    }
                    .buttonStyle(MekaPressStyle())
                    .help(c.hint)
                    .accessibilityHint(c.hint)
                }
            }
            if let choice = addChoice {
                Group {
                    switch choice {
                    case rules.ADD_PROMISE: AddWaitingRow(palette: palette, promise: true) { added(choice) }
                    case rules.ADD_WAITING: AddWaitingRow(palette: palette, promise: false) { added(choice) }
                    case rules.ADD_SOMEDAY: AddSomedayRow(palette: palette) { added(choice) }
                    case rules.ADD_DECISION: AddDecisionRow(palette: palette) { added(choice) }
                    case rules.ADD_RENEWAL: AddRenewalRow(palette: palette) { added(choice) }
                    default: AddShoppingRow(palette: palette) { added(choice) }
                    }
                }
                .id(choice)
                .transition(.opacity)
            }
        }
        .padding(MekaSpace.m)
        .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surface))
        .lightCardEdge(palette)
        .padding(.vertical, MekaSpace.xs)
        .transition(.opacity)
    }

    private func added(_ choice: String) {
        MekaHaptics.light()
        let target = ListsPageRules.shared.tabFor(choice: choice)
        withAnimation(MekaMotion.expand(reduced: reduceMotion)) {
            adding = false; addChoice = nil; open = nil
            if let t = ListTab.allCases.first(where: { $0.key == target }) { tab = t }
        }
    }

    /// A search result opened here: switch to its tab and unfold its row.
    private func takeOpenItem() {
        guard let item = model.openItem, let t = SearchNav.listTab(item.target) else { return }
        tab = t
        open = item.id
        model.openItem = nil
    }

    private var rowIDs: [String] {
        guard let l = model.lists else { return [] }
        let renewalIDs: [String] = l.renewals.all.map { "\($0.id)|\($0.dueDay)" }
        let shopping: [ShoppingItem] = l.shopping.toBuy + l.shopping.got
        let shoppingIDs: [String] = shopping.map { "\($0.id)|\($0.got)" }
        return l.promised.map(\.id) + l.waiting.map(\.id) + l.someday.flatMap { $0.items.map(\.id) } + l.decisions.map(\.id) + renewalIDs + shoppingIDs
    }

    private func tabLabel(_ t: ListTab) -> String {
        guard let l = model.lists else { return t.label }
        // Week 9 A9 (g12 14): no count where a tile above already says the same number ("5 to buy" over "Shopping 5").
        let n = ListsPageRules.shared.tabCount(view: l, tab: t.key)
        return n > 0 ? "\(t.label) \(n)" : t.label
    }

    private func toggle(_ id: String) { open = open == id ? nil : id }

    /// An empty tab's line, or nil when a blank page's one line has said it (ListsPageRules.tabEmpty).
    private func tabEmpty(_ tab: String) -> String? {
        model.lists.flatMap { ListsPageRules.shared.tabEmpty(view: $0, tab: tab) }
    }

    // MARK: Waiting for

    @ViewBuilder private var waiting: some View {
        let items = model.lists?.waiting ?? []
        let promised = model.lists?.promised ?? []
        if items.isEmpty && promised.isEmpty, let line = tabEmpty("waiting") {
            EmptyLine(text: line, palette: palette)
        }
        if !promised.isEmpty { sectionLabel("You promised").padding(.top, MekaSpace.xs) }
        ForEach(promised, id: \.id) { p in
            ListRowView(title: p.title, meta: p.meta, due: p.state == .due, expanded: open == p.id, palette: palette, toggle: { toggle(p.id) }) {
                if let notes = p.notes { Text(notes).font(MekaType.body).foregroundStyle(palette.textSecondary) }
                HStack(spacing: MekaSpace.xs) {
                    Button("Kept") { open = nil; model.keptPromise(p.id) }
                    DayMenu(title: "Change the day", choices: ListRules.shared.PROMISE_CHOICES) { model.setPromiseBy(p.id, days: $0) }
                    Button("Delete", role: .destructive) { open = nil; model.deletePromise(p.id) }
                        .mekaSlimPill(palette.critical, fill: palette.surfaceRaised)
                }
                .rowActions(palette)
            }
        }
        // Walk-through 2026-12-06 A12: with no promise left, the waiting rows still sit under their own heading.
        if !items.isEmpty { sectionLabel("Waiting for").padding(.top, promised.isEmpty ? MekaSpace.xs : MekaSpace.m) }
        ForEach(items, id: \.id) { w in
            ListRowView(title: w.title, meta: w.meta, due: w.state == .due, expanded: open == w.id, palette: palette, toggle: { toggle(w.id) }) {
                if let notes = w.notes { Text(notes).font(MekaType.body).foregroundStyle(palette.textSecondary) }
                HStack(spacing: MekaSpace.xs) {
                    Button("Chased") { model.chased(w.id) }
                    Button("Got it") { open = nil; model.received(w.id) }
                    DayMenu(title: "Chase", choices: ListRules.shared.CHASE_CHOICES) { model.setChase(w.id, days: $0) }
                    Button("Delete", role: .destructive) { open = nil; model.deleteWaiting(w.id) }
                        .mekaSlimPill(palette.critical, fill: palette.surfaceRaised)
                }
                .rowActions(palette)
            }
        }
    }

    private func sectionLabel(_ text: String) -> some View {
        Text(text.uppercased())
            .font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
            .foregroundStyle(palette.textTertiary)
            .padding(.leading, MekaSpace.m)
    }

    // MARK: Someday

    @ViewBuilder private var someday: some View {
        let groups = model.lists?.someday ?? []
        if groups.isEmpty, let line = tabEmpty("someday") {
            EmptyLine(text: line, palette: palette)
        }
        ForEach(groups, id: \.label) { g in
            Text(g.label.uppercased())
                .font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
                .foregroundStyle(palette.textTertiary)
                .padding(.leading, MekaSpace.m)
                .padding(.top, MekaSpace.m)
            ForEach(g.items, id: \.id) { t in
                ListRowView(title: t.title, meta: nil, due: false, expanded: open == t.id, palette: palette, toggle: { toggle(t.id) }) {
                    if let notes = t.notes { Text(notes).font(MekaType.body).foregroundStyle(palette.textSecondary) }
                    HStack(spacing: MekaSpace.xs) {
                        Button("Do it now") { open = nil; model.promote(t.id) }
                        Menu("Kind") {
                            ForEach(Self.kinds, id: \.self) { k in
                                Button(ListRules.shared.kindLabel(k: k)) { model.setSomedayKind(t.id, k) }
                            }
                        }
                        .menuStyle(.button).fixedSize()
                        Button("Delete", role: .destructive) { open = nil; model.deleteSomeday(t.id) }
                            .mekaSlimPill(palette.critical, fill: palette.surfaceRaised)
                    }
                    .rowActions(palette)
                }
            }
        }
    }

    // MARK: Decisions

    @ViewBuilder private var decisions: some View {
        let items = model.lists?.decisions ?? []
        if items.isEmpty, let line = tabEmpty("decisions") {
            EmptyLine(text: line, palette: palette)
        }
        ForEach(items, id: \.id) { d in
            ListRowView(title: d.statement, meta: d.meta, due: d.state == .due, expanded: open == d.id, palette: palette, toggle: { toggle(d.id) }) {
                if let why = d.rationale { Text("Why: \(why)").font(MekaType.body).foregroundStyle(palette.textSecondary) }
                HStack(spacing: MekaSpace.xs) {
                    DayMenu(title: d.state == .due ? "Still right…" : "Review", choices: ListRules.shared.REVIEW_CHOICES) {
                        model.keepDecision(d.id, againInDays: $0)
                    }
                    if d.status != .revisiting { Button("Revisit") { model.revisit(d.id) } }
                    Button("Delete", role: .destructive) { open = nil; model.deleteDecision(d.id) }
                        .mekaSlimPill(palette.critical, fill: palette.surfaceRaised)
                }
                .rowActions(palette)
                ReplaceField(palette: palette) { s in open = nil; model.replaceDecision(d.id, with: s) }
            }
        }
    }
}

/// A list row: title and meta; clicking unfolds the actions in place.
struct ListRowView<Details: View>: View {
    /// Inside a row's card the words start this far in; the headings over the cards start there too.
    static var inset: CGFloat { MekaSpace.m }
    @Environment(\.mekaReduceMotion) var reduceMotion
    let title: String
    let meta: String?
    let due: Bool
    let expanded: Bool
    let palette: MekaPalette
    let toggle: () -> Void
    /// Found and fixing week 10, A7 (g13 9), as the Fold: a " · " meta given its glue is laid at its dots.
    var metaGlue: ((String) -> String)? = nil
    @ViewBuilder let details: () -> Details

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Button(action: toggle) {
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text(title).font(MekaType.itemTitle).foregroundStyle(palette.textPrimary)
                    if let meta {
                        // A new date (a chase moved, a renewal rolled on) slides up into place.
                        Group {
                            if let metaGlue {
                                DotListText(text: meta, style: .itemMeta, glue: metaGlue)
                            } else {
                                Text(meta).font(MekaType.itemMeta)
                            }
                        }
                        .foregroundStyle(due ? palette.listInk(ListsGold.shared.ROW_DUE_IS_GOLD) : palette.textSecondary)
                            .id(meta)
                            .transition(reduceMotion ? AnyTransition.opacity : AnyTransition.push(from: .bottom).combined(with: .opacity))
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .contentShape(Rectangle())
            }
            .buttonStyle(MekaPressStyle())
            .accessibilityHint(expanded ? "Hides actions" : "Shows actions")
            if expanded {
                VStack(alignment: .leading, spacing: MekaSpace.xs) { details() }
                    .transition(.opacity.combined(with: .move(edge: .top)))
            }
        }
        // Walk-through 2026-11-22 A17: every row is its own card, as Renewals' are, on the surface whether opened or not.
        .padding(.horizontal, Self.inset)
        .padding(.vertical, MekaSpace.xs)
        .background(RoundedRectangle(cornerRadius: MekaRadius.l).fill(palette.surface))
        .lightCardEdge(palette, radius: MekaRadius.l)
        .transition(.opacity)
    }
}

struct EmptyLine: View {
    let text: String
    let palette: MekaPalette
    var body: some View {
        Text(text).font(MekaType.body).foregroundStyle(palette.textSecondary).padding(.vertical, MekaSpace.xs)
    }
}

/// A menu of date presets ("Tomorrow", "In 3 days", …, "No date").
struct DayMenu: View {
    let title: String
    let choices: [DayChoice]
    let choose: (Int?) -> Void
    var body: some View {
        Menu(title) {
            ForEach(choices, id: \.label) { c in
                Button(c.label) { choose(c.days?.intValue) }
            }
        }
        .menuStyle(.button)
        .fixedSize()
    }
}

private struct ReplaceField: View {
    let palette: MekaPalette
    let submit: (String) -> Void
    @State private var text = ""
    var body: some View {
        TextField("Replace with… (what did you decide instead?)", text: $text)
            .textFieldStyle(.roundedBorder)
            .onSubmit { if !text.isEmpty { submit(text); text = "" } }
    }
}

/// Add to Promises (+ Add's Something I promised / Something I'm waiting for): what, then who and when (a chase date or a by-day).
private struct AddWaitingRow: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    /// Which way (+ Add's Something I promised or Something I'm waiting for).
    let promise: Bool
    var onAdded: () -> Void = {}
    @State private var title = ""
    @State private var who = ""
    @State private var chase: Int? = Int(ListRules.shared.DEFAULT_CHASE_DAYS)
    @State private var by: Int? = nil

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            TextField(promise ? "I promised to…" : "Waiting for…", text: $title).textFieldStyle(.roundedBorder).onSubmit(add)
            if !title.isEmpty {
                HStack(spacing: MekaSpace.m) {
                    TextField(promise ? "To whom (optional)" : "From whom (optional)", text: $who).textFieldStyle(.roundedBorder).onSubmit(add)
                    if promise {
                        Picker("By", selection: $by) {
                            ForEach(ListRules.shared.PROMISE_CHOICES, id: \.label) { c in Text(c.label).tag(c.days?.intValue) }
                        }
                        .fixedSize()
                    } else {
                        Picker("Chase", selection: $chase) {
                            ForEach(ListRules.shared.CHASE_CHOICES, id: \.label) { c in Text(c.label).tag(c.days?.intValue) }
                        }
                        .fixedSize()
                    }
                    Button("Add", action: add).keyboardShortcut(.defaultAction)
                }
                .transition(.opacity)
            }
        }
    }

    private func add() {
        if promise {
            model.addPromise(title, to: who, byInDays: by)
        } else {
            model.addWaiting(title, who: who, chaseInDays: chase)
        }
        title = ""; who = ""; chase = Int(ListRules.shared.DEFAULT_CHASE_DAYS); by = nil
        onAdded()
    }
}

private struct AddSomedayRow: View {
    @Environment(CoreModel.self) private var model
    let palette: MekaPalette
    @State private var title = ""
    @State private var kind: SomedayKind = .idea
    var onAdded: () -> Void = {}

    var body: some View {
        HStack(spacing: MekaSpace.m) {
            TextField("Someday…", text: $title).textFieldStyle(.roundedBorder).onSubmit(add)
            Picker("Kind", selection: $kind) {
                ForEach(ListsScreen.kinds, id: \.self) { k in Text(ListRules.shared.kindLabel(k: k)).tag(k) }
            }
            .fixedSize()
        }
    }

    private func add() {
        guard !title.trimmingCharacters(in: .whitespaces).isEmpty else { return }
        model.addSomeday(title, kind: kind); title = ""; onAdded()
    }
}

private struct AddDecisionRow: View {
    @Environment(CoreModel.self) private var model
    let palette: MekaPalette
    @State private var statement = ""
    @State private var why = ""
    @State private var review: Int? = nil
    var onAdded: () -> Void = {}

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            TextField("I decided…", text: $statement).textFieldStyle(.roundedBorder).onSubmit(add)
            if !statement.isEmpty {
                HStack(spacing: MekaSpace.m) {
                    TextField("Why (optional)", text: $why).textFieldStyle(.roundedBorder).onSubmit(add)
                    Picker("Review", selection: $review) {
                        ForEach(ListRules.shared.REVIEW_CHOICES, id: \.label) { c in Text(c.label).tag(c.days?.intValue) }
                    }
                    .fixedSize()
                    Button("Add", action: add).keyboardShortcut(.defaultAction)
                }
                .transition(.opacity)
            }
        }
    }

    private func add() {
        guard !statement.trimmingCharacters(in: .whitespaces).isEmpty else { return }
        model.recordDecision(statement, why: why, reviewInDays: review)
        statement = ""; why = ""; review = nil
        onAdded()
    }
}

extension View {
    func rowActions(_ palette: MekaPalette) -> some View {
        // Week 8, A15: an opened row's actions and its menus are slim pills, never bare words; Delete keeps its red.
        mekaSlimPill(palette.listInk(ListsGold.shared.ROW_ACTION_IS_GOLD), fill: palette.surfaceRaised)
    }
}

extension MekaPalette {
    /// The accent where `ListsGold` says gold, else the page's strong ink.
    func listInk(_ gold: Bool) -> Color { gold ? accent : textPrimary }
}
