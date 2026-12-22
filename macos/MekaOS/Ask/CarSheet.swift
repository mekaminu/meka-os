@preconcurrency import MekaKit
import SwiftUI

/// Ask → Life → Car on the Mac (car and parking, slice 2; the page shape, 2026-11-12). Where the car is parked stays on
/// the Fold (never synced), so the Mac's page is the shape every page under Ask shares (docs/design/look/LifePage.dc.html):
/// the title with its ⓘ, one gold + Add, three numbers (the next date, the dates on the radar, the parking timer) and the
/// Dates card (a row or All dates opens Lists → Renewals); a running timer keeps its card with +15 min / +30 min / +1 h
/// and Stop timer (with Undo). + Add unfolds its choices: A parking timer ("2 h", "until 15:30", or a parking app's
/// confirmation pasted in; with two cars, chips pick which) or A date. Only Strings and an Int32 cross to the core.
///
/// Motion: the sheet scale-fades (system); sections stagger in; + Add's choices and the ⓘ unfold on the expand spring; a
/// timer's line cross-fades as the minutes go and its colour blends to amber; chips blend as chosen. Reduce Motion:
/// cross-fades.
///
/// Found and fixing, week 8, A15 (`CarGold`, as the Fold's): the help is all behind the title's ⓘ; + Add is the page's one
/// gold thing; a timer running out and a refused line (its words stay to fix) are amber; chips, Undo and Stop timer are in ink.
struct CarSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    @State private var text = ""
    @State private var chosen: String?
    @State private var said: String?
    @State private var refused = false
    @State private var undoCar: String?
    @State private var infoOpen = false
    @State private var adding = false
    @State private var addChoice: String?

    private var gold: CarGold { CarGold.shared }
    private var warning: Color { gold.WARNING_IS_GOLD ? palette.accent : palette.calendar3 }
    /// Gold for the one thing that leads, else the strong ink.
    private func ink(_ isGold: Bool) -> Color { isGold ? palette.accent : palette.textPrimary }

    var body: some View {
        let rules = ParkingTimerRules.shared
        let page = CarPageRules.shared
        let timers = model.parkingTimers?.rows ?? []
        let cars = model.cars?.cars ?? []
        let forCar = chosen ?? cars.first?.carId ?? CarRules.shared.ENTITY_ID
        VStack(alignment: .leading, spacing: MekaSpace.m) {
            if let view = model.carPage() {
                LifePageHeader(title: view.title, info: view.info, palette: palette, infoOpen: $infoOpen, emptyCardAdds: page.emptyCardAdds(blank: view.tileCount == 0)) {
                    withAnimation(MekaMotion.expand(reduced: reduceMotion)) { adding.toggle(); addChoice = nil }
                }
                .staggeredAppear(0)
                if adding {
                    VStack(alignment: .leading, spacing: MekaSpace.xs) {
                        Text(view.addTitle).font(MekaType.nowTitle).foregroundStyle(palette.textPrimary)
                        HStack(spacing: MekaSpace.xs) {
                            ForEach(0..<Int(view.addChoiceCount), id: \.self) { i in
                                let c = view.addChoiceAt(index: Int32(i))
                                chip(c.label, lit: addChoice == c.key) {
                                    if c.key == page.ADD_DATE {
                                        dismiss()
                                        model.go(to: .lists, reduced: reduceMotion)
                                    } else {
                                        addChoice = c.key
                                    }
                                }
                                .help(c.hint)
                            }
                        }
                        if addChoice == page.ADD_TIMER {
                            if cars.count > 1 {
                                HStack(spacing: MekaSpace.xs) {
                                    ForEach(cars, id: \.carId) { c in
                                        chip(ParkingRules.shared.heading(title: c.title), lit: c.carId == forCar) { chosen = c.carId }
                                    }
                                }
                            }
                            TextField(model.parkingTimerHint() ?? rules.HINT, text: $text)
                                .textFieldStyle(.roundedBorder)
                                .onSubmit {
                                    let typed = text
                                    guard !typed.trimmingCharacters(in: .whitespaces).isEmpty else { return }
                                    undoCar = nil
                                    let notRead = rules.NOT_READ
                                    model.setParkingTimer(forCar, typed) { line in
                                        said = line ?? notRead
                                        refused = line == nil
                                        if line != nil { text = ""; adding = false; addChoice = nil }
                                    }
                                }
                            // Slice 5: a RingGo/JustPark confirmation pasted into the field is read on the Mac too; the
                            // ⓘ says so (week 8, A15).
                        }
                    }
                    .padding(MekaSpace.m)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surfaceRaised))
                    .lightCardEdge(palette)
                    .transition(.opacity)
                }
                if view.tileCount > 0 {
                    LifeNumberTiles(page: view, palette: palette).staggeredAppear(1)
                } else if !adding {
                    // Walk-through 2026-11-22 A15: no dates and no timer says it once, in one raised card. Week 9 A8
                    // (g21 5): its button is the page's one add (+ Add steps aside) and opens + Add's choices, a timer
                    // or a date.
                    LifeEmptyCard(line: page.MAC_EMPTY_LINE, button: page.ADD_FIRST, palette: palette) {
                        withAnimation(MekaMotion.expand(reduced: reduceMotion)) { adding = true; addChoice = nil }
                    }
                        .staggeredAppear(1)
                        .transition(.opacity)
                }
                if let said {
                    HStack {
                        Text(said).font(MekaType.caption).foregroundStyle(refused ? warning : palette.textSecondary)
                            .contentTransition(.opacity)
                            .animation(MekaMotion.appear(reduced: reduceMotion), value: said)
                        if let id = undoCar {
                            Button("Undo") {
                                model.undoEndParkingTimer(id)
                                undoCar = nil
                                self.said = nil
                            }
                            .mekaSlimPill(ink(gold.UNDO_IS_GOLD), fill: palette.surfaceRaised)
                        }
                    }
                }
                ForEach(0..<Int(view.cardCount), id: \.self) { i in
                    // Walk-through 2026-12-01 A16: + Add is Car's one gold action; All dates is in the page's ink.
                    let card = view.cardAt(index: Int32(i))
                    LifePageCardView(card: card, palette: palette, onMore: openDates, onRow: { _ in openDates() })
                        .staggeredAppear(2 + i)
                }
            }
            if !timers.isEmpty {
                label(rules.HEADING)
                ForEach(timers, id: \.carId) { row in
                    timerRow(row, showTitle: cars.count > 1)
                        .transition(.opacity)
                }
            }
            HStack {
                Spacer()
                Button("Done") { dismiss() }.keyboardShortcut(.defaultAction)
            }
        }
        .animation(MekaMotion.expand(reduced: reduceMotion), value: timers.map(\.carId))
        .animation(MekaMotion.expand(reduced: reduceMotion), value: adding)
        .padding(MekaSpace.l)
        .frame(width: 560)
        .background(palette.surface)
    }

    /// A date's row or All dates: every car's dates in Lists → Renewals.
    private func openDates() {
        dismiss()
        model.go(to: .lists, reduced: reduceMotion)
    }

    private func timerRow(_ row: TimerRow, showTitle: Bool) -> some View {
        let rules = ParkingTimerRules.shared
        let carId = row.carId
        return VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                if showTitle {
                    Text(ParkingRules.shared.heading(title: row.title)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                }
                Text(row.line).font(MekaType.body)
                    .foregroundStyle(row.lit ? warning : palette.textPrimary)
                    .contentTransition(.opacity)
                    .animation(MekaMotion.appear(reduced: reduceMotion), value: row.line)
                if let note = row.note {
                    Text(note).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                }
            }
            .accessibilityElement(children: .combine)
            HStack(spacing: MekaSpace.xs) {
                ForEach(rules.EXTEND_MIN.map { $0.int32Value }, id: \.self) { m in
                    chip(rules.extendLabel(min: m), lit: false) {
                        model.extendParkingTimer(carId, m) { line in
                            if let line { said = line; refused = false }
                        }
                    }
                }
                // Quality gate slice 22: "Stop timer" while it runs, "Clear" once ended (never "Ended" beside "2 h left").
                // Walk-through 2026-12-01 A16: in the sheet's ink, not link gold, as + Add is Car's one gold action.
                let end = rules.endAction(row: row)
                Button {
                    model.endParkingTimer(carId) { line in
                        if let line { said = line; refused = false; undoCar = carId }
                    }
                } label: {
                    Text(end).font(MekaType.caption)
                        .foregroundStyle(CarPageRules.shared.gold(action: end, blank: false) ? palette.accent : palette.textPrimary)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("\(rules.endAction(row: row)): \(row.title)")
            }
        }
        .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surfaceRaised))
        // Walk-through 2026-11-22, A22 (g6d 11): the parking timer card had no edge on Light's sheet.
        .lightCardEdge(palette)
    }

    private func label(_ text: String) -> some View {
        Text(text.uppercased())
            .font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
            .foregroundStyle(palette.textTertiary)
            .padding(.top, MekaSpace.xs)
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
}
