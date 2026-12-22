import AppKit
@preconcurrency import MekaKit
import SwiftUI
import UniformTypeIdentifiers

/// Ask → Life → Bins on the Mac in the page shape (every page under Ask in one shape, slice 5; approved 2026-11-11,
/// docs/design/look/LifePage.dc.html), like the Fold's BinsPane: the title with its ⓘ, one gold + Add (A bin · A
/// one-off, each a field: "Food caddy every Tuesday", "Black bin Tue fortnightly from 13 Oct", "No black bin 29 Dec";
/// The council's dates opens a panel for the council's bin calendar (.ics), read on this Mac, nothing sent), three
/// numbers (the next collection, the bins, the one-offs to come), then Your bins, One-offs and Reminder and dates. A
/// row opens in place with ‹ Bins back: a bin's pattern and Remove, a one-off's Remove, the reminder's time (17:00 to
/// 21:00, synced with the Fold), the council's Use the council's dates… / Use my own days. Only Strings and an Int32
/// cross to the core.
///
/// Motion: the sheet scale-fades (system); sections stagger in; + Add's choices and the ⓘ unfold on the expand spring;
/// a row opens and closes with a cross-fade and slide from the trailing edge; the added line cross-fades over the
/// summary (a refused line in amber); Remove a tick. Reduce Motion: cross-fades.
///
/// Found and fixing, week 8, A15 (`BinsGold`, as the Fold's): the help is all behind the title's ⓘ, none open in a row's
/// detail; + Add is the page's one gold thing and Use the council's dates the Council's dates detail's; the back link, a
/// bin's next collection and Remove are in ink.
struct BinsSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    @State private var infoOpen = false
    @State private var adding = false
    @State private var addChoice: String?
    @State private var text = ""
    /// What the last Add said, while the sheet is open.
    @State private var said: CoreModel.BinSaid?
    /// The row that's open, if any (its key: "bin:…", "move:…", "set:remind", "set:council").
    @State private var open: String?
    @State private var showAll = false

    private var gold: BinsGold { BinsGold.shared }
    private var warning: Color { gold.WARNING_IS_GOLD ? palette.accent : palette.calendar3 }
    /// Gold for the one thing that leads, else the strong ink.
    private func ink(_ isGold: Bool) -> Color { isGold ? palette.accent : palette.textPrimary }

    var body: some View {
        let rules = BinsPageRules.shared
        let v = model.bins
        VStack(alignment: .leading, spacing: MekaSpace.m) {
            if let key = open, let v {
                Button("‹ \(rules.TITLE)") { withAnimation(MekaMotion.expand(reduced: reduceMotion)) { open = nil } }
                    .buttonStyle(MekaPressStyle()).font(MekaType.caption).foregroundStyle(ink(gold.CLOSE_IS_GOLD))
                rowDetail(key, v)
                    .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .trailing)))
            } else if showAll {
                Button("‹ \(rules.TITLE)") { withAnimation(MekaMotion.expand(reduced: reduceMotion)) { showAll = false } }
                    .buttonStyle(MekaPressStyle()).font(MekaType.caption).foregroundStyle(ink(gold.CLOSE_IS_GOLD))
                Text(rules.YOURS).font(MekaType.nowTitle).foregroundStyle(palette.textPrimary)
                ScrollView {
                    VStack(alignment: .leading, spacing: MekaSpace.xs) {
                        ForEach(v?.rows ?? [], id: \.id) { r in
                            Button { withAnimation(MekaMotion.expand(reduced: reduceMotion)) { open = rules.binKey(id: r.id); showAll = false } } label: {
                                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                                    Text(r.name).font(MekaType.body).foregroundStyle(palette.textPrimary)
                                    Text(r.line).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                                }
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .contentShape(Rectangle())
                            }
                            .buttonStyle(MekaPressStyle())
                            .accessibilityElement(children: .combine)
                            .accessibilityLabel(r.spoken)
                        }
                    }
                }
                .frame(maxHeight: 400)
                .transition(.opacity)
            } else if let page = model.binsPage() {
                LifePageHeader(title: page.title, info: page.info, palette: palette, infoOpen: $infoOpen, emptyCardAdds: v.map { rules.blank(view: $0) } ?? true) {
                    withAnimation(MekaMotion.expand(reduced: reduceMotion)) { adding.toggle(); addChoice = nil; said = nil }
                }
                .staggeredAppear(0)
                if adding { addForm(page) }
                summaryLine(v).staggeredAppear(1)
                if page.tileCount > 0 {
                    LifeNumberTiles(page: page, palette: palette).staggeredAppear(2)
                }
                ScrollView {
                    VStack(alignment: .leading, spacing: MekaSpace.m) {
                        ForEach(0..<Int(page.cardCount), id: \.self) { i in
                            LifePageCardView(card: page.cardAt(index: Int32(i)), palette: palette, onMore: {
                                withAnimation(MekaMotion.expand(reduced: reduceMotion)) { showAll = true }
                            }, onRow: { r in
                                let key = r.key
                                withAnimation(MekaMotion.expand(reduced: reduceMotion)) { said = nil; open = key }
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

    /// Under the header: the last thing said or the next collection, or on a blank page (walk-through 2026-11-22 A15)
    /// its one line and button in one raised card, which opens + Add on A bin.
    @ViewBuilder
    private func summaryLine(_ v: BinsView?) -> some View {
        let rules = BinsPageRules.shared
        if v.map({ rules.blank(view: $0) }) ?? true {
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                if !adding {
                    LifeEmptyCard(line: rules.EMPTY_LINE, button: rules.ADD_FIRST, palette: palette) {
                        withAnimation(MekaMotion.expand(reduced: reduceMotion)) { adding = true; addChoice = rules.ADD_BIN; said = nil }
                    }
                    .transition(.opacity)
                }
                if let said {
                    Text(said.line).font(MekaType.caption)
                        .foregroundStyle(said.refused ? warning : palette.textSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
        } else if let line = said?.line ?? v.flatMap({ rules.headerLine(view: $0) }) {
            // Week 7 A15: the tiles are the numbers, said once; only what an add did says itself here.
            Text(line)
                .font(MekaType.caption).foregroundStyle(said?.refused == true ? warning : palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
                .contentTransition(.opacity)
                .animation(MekaMotion.appear(reduced: reduceMotion), value: said)
        }
    }

    /// What an open row shows: a bin or a one-off with Remove, the reminder's time, or the council's dates.
    @ViewBuilder
    private func rowDetail(_ key: String, _ v: BinsView) -> some View {
        let rules = BinsPageRules.shared
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            if let bin = rules.bin(view: v, key: key) {
                Text(bin.name).font(MekaType.upNextTitle).foregroundStyle(palette.textPrimary).accessibilityAddTraits(.isHeader)
                Group {
                    Text(bin.line).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    if let note = bin.note { Text(note).font(MekaType.body).foregroundStyle(palette.textPrimary) }
                }
                .accessibilityElement(children: .combine)
                removeButton("Remove \(bin.name)") { model.removeBin(bin.id) }
            } else if let move = rules.oneOff(view: v, key: key) {
                Text(move.name).font(MekaType.upNextTitle).foregroundStyle(palette.textPrimary).accessibilityAddTraits(.isHeader)
                Text(move.line).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                removeButton("Remove the one-off for \(move.name), \(move.line)") { model.removeBinMove(move.id) }
            } else if key == rules.KEY_REMIND {
                let minute = Int(v.remindMinute)
                Text(rules.REMINDER).font(MekaType.upNextTitle).foregroundStyle(palette.textPrimary).accessibilityAddTraits(.isHeader)
                Picker("Reminder", selection: Binding(get: { minute }, set: { model.setBinReminder(minute: $0) })) {
                    ForEach(v.remindChoices.map { Int($0.int32Value) }, id: \.self) { m in
                        Text(LocalClock.companion.formatMinute(m: Int32(m))).tag(m)
                    }
                }
                .labelsHidden().frame(width: 90)
                .accessibilityLabel("Bins reminder time")
                Text(v.remindLine).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    .fixedSize(horizontal: false, vertical: true)
                    .contentTransition(.opacity)
                    .animation(MekaMotion.appear(reduced: reduceMotion), value: v.remindLine)
            } else if key == rules.KEY_COUNCIL {
                Text(rules.COUNCIL).font(MekaType.upNextTitle).foregroundStyle(palette.textPrimary).accessibilityAddTraits(.isHeader)
                Text(rules.councilStatus(view: v)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                HStack(spacing: MekaSpace.xs) {
                    pill(rules.councilAction(view: v) + "…", isGold: gold.councilIsGold(view: v)) { chooseCalendar() }
                        .accessibilityLabel("\(rules.USE_COUNCIL): pick the bin calendar file from your council")
                    if v.councilLine != nil {
                        pill(rules.USE_OWN, isGold: false) { Task { said = await model.useTypedBins() } }
                    }
                }
                if let said {
                    Text(said.line).font(MekaType.caption)
                        .foregroundStyle(said.refused ? warning : palette.textSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                }
            } else {
                // Removed while it was open.
                Text("Gone from your bins").font(MekaType.caption).foregroundStyle(palette.textSecondary)
            }
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(palette.background, in: RoundedRectangle(cornerRadius: MekaRadius.m))
    }

    /// One of the Council's dates detail's actions: filled in gold where it leads, else a raised pill in ink.
    private func pill(_ label: String, isGold: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label).font(MekaType.caption).lineLimit(1)
                .foregroundStyle(isGold ? palette.onAccent : palette.textPrimary)
                .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                .background(Capsule().fill(isGold ? palette.accent : palette.surfaceRaised))
        }
        .buttonStyle(MekaPressStyle())
    }

    private func removeButton(_ label: String, _ action: @escaping () -> Void) -> some View {
        Button("Remove") {
            MekaHaptics.tick()
            action()
            withAnimation(MekaMotion.expand(reduced: reduceMotion)) { open = nil }
        }
        .mekaSlimPill(palette.textSecondary, fill: palette.surfaceRaised)
        .accessibilityLabel(label)
    }

    @ViewBuilder
    private func addForm(_ page: LifePageView) -> some View {
        let rules = BinsPageRules.shared
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(page.addTitle).font(MekaType.nowTitle).foregroundStyle(palette.textPrimary)
            HStack(spacing: MekaSpace.xs) {
                ForEach(0..<Int(page.addChoiceCount), id: \.self) { i in
                    let c = page.addChoiceAt(index: Int32(i))
                    let key = c.key
                    chip(c.label, lit: addChoice == key) {
                        said = nil
                        if rules.takesText(choice: key) { addChoice = key } else { adding = false; addChoice = nil; chooseCalendar() }
                    }
                    .help(c.hint)
                }
            }
            if let choice = addChoice {
                TextField(rules.hint(choice: choice, view: model.bins ?? BinsView.companion.EMPTY), text: $text)
                    .textFieldStyle(.roundedBorder)
                    .accessibilityLabel(BinRules.shared.ADD_DESCRIPTION)
                    .onSubmit { submit() }
            }
        }
        .transition(.opacity)
    }

    private func submit() {
        let typed = text.trimmingCharacters(in: .whitespaces)
        guard !typed.isEmpty else { return }
        Task {
            guard let r = await model.addBin(typed) else { return }
            said = r
            if !r.refused { text = ""; adding = false; addChoice = nil }
        }
    }

    private func chip(_ label: String, lit: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label).font(MekaType.caption).lineLimit(1)
                .foregroundStyle(lit ? (gold.CHOICE_IS_GOLD ? palette.onAccent : palette.background) : palette.textPrimary)
                .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                .background(Capsule().fill(lit ? ink(gold.CHOICE_IS_GOLD) : palette.surfaceRaised))
                .animation(MekaMotion.appear(reduced: reduceMotion), value: lit)
        }
        .buttonStyle(MekaPressStyle())
        .accessibilityAddTraits(lit ? .isSelected : [])
    }

    /// An open panel for the council's bin calendar (.ics); its text is read here and handed to the core as a String.
    private func chooseCalendar() {
        let panel = NSOpenPanel()
        panel.allowedContentTypes = [.calendarEvent, UTType(filenameExtension: "ics") ?? .calendarEvent, .plainText, .text, .data]
        panel.allowsMultipleSelection = false
        panel.message = "Pick the bin calendar (.ics) from your council's bin-day page · read on this Mac, nothing sent"
        panel.prompt = "Use it"
        guard panel.runModal() == .OK, let url = panel.url else { return }
        Task {
            let text = (try? String(contentsOf: url, encoding: .utf8)) ?? (try? String(contentsOf: url, encoding: .isoLatin1))
            if let text {
                said = await model.useCouncilBins(text)
            } else {
                MekaHaptics.tick()
                said = CoreModel.BinSaid(line: BinCouncilRules.shared.TOO_BIG, refused: true)
            }
        }
    }
}
