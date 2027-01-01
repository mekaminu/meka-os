@preconcurrency import MekaKit
import SwiftUI

/// Evening shutdown on the Mac (build plan M1): what got done, what's left from today (tick it, carry it to tomorrow,
/// skip a repeating one, or send a one-off to Someday) and tomorrow at a glance, then Shut down. Synced with the Fold.
/// Motion: sections stagger in; ticks complete like a task; carried rows leave and land in Tomorrow; Shut down pops a
/// check and the sheet goes. Reduce Motion: cross-fades.
struct ShutdownSheet: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    @State private var closing = false
    @State private var cardSaid: String?
    /// Done today's See all was clicked (walk-through 2026-12-01, A3: five rows, then See all).
    @State private var doneOpen = false

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text("Shut down the day").font(MekaType.nowTitle).staggeredAppear(0)
            if let v = model.shutdown {
                doneCount(v).staggeredAppear(0)
                ScrollView {
                    VStack(alignment: .leading, spacing: MekaSpace.xs) {
                        // Walk-through 2026-11-22, A17 (g3b 10): Done today, Left from today, Tomorrow and the wake
                        // alarm are each a card (WeekAheadCard, as the Fold's ShutCard), not bare text on the sheet.
                        if !v.done.isEmpty { doneCard(v).staggeredAppear(1) }
                        leftCard(v).staggeredAppear(1)

                        // Week board, item (11): how he feels; Tired or Stretched offers to lighten tomorrow.
                        // Week 8, A13: the row and its offer sit on one card like the sections round them.
                        WeekAheadCard(palette: palette) { FeelingSection(palette: palette) }.staggeredAppear(2)

                        tomorrowCard(v).staggeredAppear(2)
                        // The smart wake alarm (Alarms, slice 1): confirm MEKA's suggestion or set your own.
                        if let wake = model.wake {
                            WeekAheadCard(palette: palette) { WakeSection(wake: wake, palette: palette, under: v.tomorrow) }
                                .staggeredAppear(3)
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .animation(MekaMotion.replan(reduced: reduceMotion), value: v.left.map { $0.task.id })
                    .animation(MekaMotion.replan(reduced: reduceMotion), value: v.tomorrow.rows.map(\.id))
                }
                .frame(maxHeight: 440)

                if closing || v.doneToday {
                    HStack(spacing: MekaSpace.xs) {
                        Image(systemName: "checkmark.circle.fill").font(MekaType.nowTitle).foregroundStyle(palette.accent)
                        Text(v.doneLine ?? "Day shut down").font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                    }
                    .transition(reduceMotion ? AnyTransition.opacity : AnyTransition.scale(scale: 0.6).combined(with: .opacity))
                }
                // Done for the day, completeness: the evening card's switch (synced) and what the last click did.
                // Walk-through week 5, A17: an "Evening card" row with a menu of On · Off, each saying what it does,
                // as the Fold's row and sheet, not a grey line with a Turn off button.
                // Week 8, A13: the line saying what it means sits inside the row's card, not loose under it.
                cardRow(v).padding(.top, MekaSpace.xs)
            } else {
                SkeletonRows(count: 4, palette: palette)
            }

            HStack {
                Spacer()
                if model.shutdown?.doneToday == true || closing {
                    Button("Done") { dismiss() }.keyboardShortcut(.defaultAction)
                } else {
                    Button("Close") { dismiss() }.keyboardShortcut(.cancelAction)
                    // Walk-through 2026-12-01 A16: the sheet's one gold (default) button.
                    Button(ShutdownRules.shared.SHUT_DOWN) { shutDown() }.keyboardShortcut(.defaultAction)
                }
            }
        }
        .padding(MekaSpace.l)
        .frame(width: 480)
    }

    /// Walk-through 2026-12-06 A15: the sheet's links and quiet buttons (See all, Move the rest), never gold.
    private var linkInk: Color { ShutdownRules.shared.LINK_IS_GOLD ? palette.accent : palette.textPrimary }

    /// Done today's card: what got done, newest first, each with a check and its time.
    private func doneCard(_ v: ShutdownView) -> some View {
        WeekAheadCard(palette: palette) {
            SectionLabel("Done today", palette)
            ForEach(ShutdownRules.shared.doneShown(rows: v.done, open: doneOpen), id: \.id) { r in
                DoneLine(row: r, palette: palette)
                    .transition(reduceMotion ? AnyTransition.opacity : AnyTransition.opacity.combined(with: .move(edge: .top)))
            }
            if let more = v.doneMore, !doneOpen {
                // Walk-through 2026-12-06 A15: Shut down is the sheet's one gold; See all reads in the page's ink.
                Button(more) { withAnimation(MekaMotion.appear(reduced: reduceMotion)) { doneOpen = true } }
                    .buttonStyle(MekaPressStyle()).font(MekaType.itemMeta).foregroundStyle(linkInk)
                    .padding(.vertical, MekaSpace.xs)
            }
        }
    }

    /// Left from today's card: each task to tick or move, and Move the rest once there are two or more.
    private func leftCard(_ v: ShutdownView) -> some View {
        WeekAheadCard(palette: palette) {
            SectionLabel("Left from today", palette)
            if v.left.isEmpty {
                Text("Nothing left from today.")
                    .font(MekaType.itemMeta).foregroundStyle(palette.textTertiary)
                    .transition(.opacity)
            }
            ForEach(v.left, id: \.task.id) { item in
                LeftRow(item: item, palette: palette)
                    .transition(reduceMotion ? AnyTransition.opacity : AnyTransition.opacity.combined(with: .move(edge: .bottom)))
            }
            if v.left.count > 1 {
                // Walk-through 2026-12-06 A15: in the strong ink, never gold beside Shut down.
                Button("Move the rest to tomorrow") { model.carryAllToTomorrow() }
                    .buttonStyle(MekaPressStyle()).font(MekaType.itemTitle).foregroundStyle(linkInk) // type: ok (a button; buttons are slice 4)
                    .padding(.vertical, MekaSpace.xs)
            }
        }
    }

    /// Tomorrow's card (walk-through 2026-11-22 A15, g3a 11): the label and the counts on one row, the day's facts in
    /// the Tomorrow sheet's one card, then tomorrow's rows.
    private func tomorrowCard(_ v: ShutdownView) -> some View {
        let heading = ShutdownRules.shared.heading(p: v.tomorrow, titled: false)
        return WeekAheadCard(palette: palette) {
            HStack(alignment: .firstTextBaseline) {
                SectionLabel(heading.label, palette)
                Spacer(minLength: MekaSpace.xs)
                if let counts = heading.counts {
                    Text(LoneWordGlue.shared.kept(line: counts)).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                        .lineLimit(1).contentTransition(.opacity)
                }
            }
            TomorrowFactsCard(facts: ShutdownRules.shared.shutdownFacts(p: v.tomorrow), palette: palette)
                .padding(.bottom, MekaSpace.xs)
            ForEach(v.tomorrow.rows, id: \.id) { r in
                TomorrowLine(row: r, palette: palette, mark: ShutdownRules.shared.workMark(p: v.tomorrow, r: r))
                    .transition(reduceMotion ? AnyTransition.opacity : AnyTransition.opacity.combined(with: .move(edge: .top)))
            }
        }
    }

    @ViewBuilder
    private func doneCount(_ v: ShutdownView) -> some View {
        if v.doneCount > 0 {
            CountUpText(Int(v.doneCount)) { "\($0) done today" }
                .font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
        } else {
            // Week 6, A20 (g3b 12): laid at its dot, never "some days / are like that".
            DotListText(text: v.doneCountLine, style: .itemMeta, glue: { LoneWordGlue.shared.partHeld(line: $0) })
                .foregroundStyle(palette.textSecondary)
        }
    }

    /// "Evening card" · On ›, a menu of On · Off, each choice saying what it does.
    private func cardRow(_ v: ShutdownView) -> some View {
        let off = v.cardOff
        let row = ShutdownCardChoiceRules.shared.row(off: off)
        let sheet = ShutdownCardChoiceRules.shared.sheet(off: off)
        return SettingCard(title: row.title, palette: palette) {
            Menu {
                ForEach(sheet.choices, id: \.name) { c in
                    Button(c.lit ? "\(c.label) ✓ · \(c.line)" : "\(c.label) · \(c.line)") {
                        guard let on = ShutdownCardChoiceRules.shared.named(off: off, name: c.name)?.boolValue else { return }
                        setCard(on: on)
                    }
                }
            } label: {
                Text(row.value).font(MekaType.itemMeta)
            }
            .menuStyle(.borderlessButton)
            .fixedSize()
            .help(LoneWordGlue.shared.kept(line: sheet.note))
            .accessibilityLabel(row.spoken)
        } lines: {
            if let line = cardSaid ?? ShutdownCardChoiceRules.shared.under(off: off, onLeave: v.onLeave) {
                SettingLine(text: line, palette: palette).contentTransition(.opacity).transition(.opacity)
            }
        }
    }

    /// The evening card on or off, on both apps; the line under it cross-fades to what it did.
    private func setCard(on: Bool) {
        MekaHaptics.tick()
        Task { @MainActor in
            let line = await model.setShutdownCard(on: on)
            withAnimation(MekaMotion.appear(reduced: reduceMotion)) { cardSaid = line }
        }
    }

    /// The check pops (a spring) with a light haptic, holds a moment, then the sheet goes.
    private func shutDown() {
        withAnimation(reduceMotion ? MekaMotion.appear(reduced: true) : .spring(response: 0.35, dampingFraction: 0.6)) { closing = true }
        MekaHaptics.light()
        Task { @MainActor in
            await model.shutDown()
            try? await Task.sleep(for: .milliseconds(700))
            dismiss()
        }
    }
}

/// One thing left from today: tick it, or carry it over.
private struct LeftRow: View {
    @Environment(CoreModel.self) private var model
    let item: ShutdownItem
    let palette: MekaPalette

    var body: some View {
        HStack(alignment: .top, spacing: MekaSpace.m) {
            CompleteButton(task: item.task, palette: palette)
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                // Walk-through 2026-12-01, A20: laid for its width, no word alone and no early break.
                EasedText(text: item.task.title).foregroundStyle(palette.textPrimary)
                if let line = item.line {
                    Text(LoneWordGlue.shared.kept(line: line)).font(MekaType.itemMeta).foregroundStyle(item.overdue ? palette.critical : palette.textSecondary)
                }
            }
            Spacer()
            // Walk-through week 5, A17: one Move menu on the row with the moves this task can make, each saying what
            // it does, not an open Tomorrow · Skip · Someday row under every task (the Fold's sheet has the same).
            moveMenu
        }
        .padding(.vertical, MekaSpace.xs)
        .padding(.horizontal, MekaSpace.xs)
    }

    private var moveMenu: some View {
        let sheet = ShutdownMoveChoiceRules.shared.sheet(item: item)
        let id = item.task.id
        let moves = sheet.choices.map { ($0.name, "\($0.label) · \($0.line)") }
        return Menu {
            ForEach(moves, id: \.0) { m in
                Button(m.1) { move(m.0, id: id) }
            }
        } label: {
            Text(ShutdownMoveChoiceRules.shared.MOVE).font(MekaType.itemMeta)
        }
        .menuStyle(.borderlessButton)
        .fixedSize()
        .help(LoneWordGlue.shared.kept(line: sheet.note))
        .accessibilityLabel(ShutdownMoveChoiceRules.shared.spoken(item: item))
    }

    private func move(_ name: String, id: String) {
        switch name {
        case ShutdownMove.tomorrow.name: model.carryOver(id)
        case ShutdownMove.skip.name: model.skip(id)
        case ShutdownMove.someday.name: model.moveToSomeday(id)
        default: break
        }
    }
}

/// One thing done today: a small check, the title (calm, like an event) and when it was ticked.
private struct DoneLine: View {
    let row: DoneRow
    let palette: MekaPalette

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: MekaSpace.xs) {
            // Walk-through 2026-12-06 A15: a quiet check, not a gold one beside Shut down.
            Text("✓").font(MekaType.captionStrong).foregroundStyle(palette.textSecondary)
            Text(row.title).font(MekaType.body).foregroundStyle(palette.textSecondary)
                .lineLimit(Int(ShutdownRules.shared.DONE_TITLE_LINES)).truncationMode(.tail)
            Spacer()
            Text(row.time).font(MekaType.caption).monospacedDigit().foregroundStyle(palette.textTertiary)
        }
        .padding(.vertical, MekaSpace.xs)
        .padding(.horizontal, MekaSpace.xs)
    }
}

/// One line of tomorrow: time on the left (empty for a task with no time), title and detail on the right.
struct TomorrowLine: View {
    let row: TomorrowRow
    let palette: MekaPalette
    /// Found and fixing week 10, A8 (g11 6): "During work" for a task set inside tomorrow's work hours (ShutdownRules.workMark).
    var mark: String? = nil

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: MekaSpace.m) {
            HStack(alignment: .firstTextBaseline, spacing: 0) {
                Text(row.time ?? "").font(MekaType.itemMeta).monospacedDigit()
                    .foregroundStyle(palette.textSecondary)
                Spacer(minLength: 0)
                // Found and fixing week 10, A3 (g12 2): an open task is in the strong ink like an event, marked by a
                // small hollow ring at the end of the time column, never in the done rows' grey.
                if !row.isEvent {
                    Circle().strokeBorder(palette.textSecondary, lineWidth: 1.5)
                        .frame(width: 10, height: 10)
                        .padding(.trailing, MekaSpace.xs)
                        .alignmentGuide(.firstTextBaseline) { d in d[.bottom] - 1 }
                        .accessibilityHidden(true)
                }
            }
            .frame(width: 56, alignment: .leading)
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                EasedText(text: row.title).foregroundStyle(palette.textPrimary)
                if let mark {
                    Text(mark).font(MekaType.caption).foregroundStyle(palette.calendar3)
                }
                if let d = row.detail {
                    Text(LoneWordGlue.shared.kept(line: d)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                }
            }
            Spacer()
        }
        .padding(.vertical, MekaSpace.xs)
        .padding(.horizontal, MekaSpace.xs)
    }
}

/// The evening card in Today: "Shut down the day" with what's left and tomorrow in one line.
struct ShutdownCard: View {
    @Environment(CoreModel.self) private var model
    let shutdown: ShutdownView
    let palette: MekaPalette

    var body: some View {
        Button { model.showShutdown = true } label: {
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                Text("Shut down the day").font(MekaType.cardTitle).foregroundStyle(palette.textPrimary)
                Text(shutdown.cardLine).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(MekaSpace.l)
            .background(RoundedRectangle(cornerRadius: MekaRadius.l).fill(palette.surfaceRaised))
            .contentShape(Rectangle())
        }
        .buttonStyle(MekaPressStyle())
        .mekaHoverLift()
        // Done for the day, completeness: Later puts the card and its heads-up off an hour, never past 23:00.
        .overlay(alignment: .trailing) {
            if shutdown.laterOffered {
                Button(ShutdownRules.shared.LATER_LABEL) { model.shutdownLater() }
                    .buttonStyle(MekaPressStyle())
                    .font(MekaType.itemMeta)
                    .foregroundStyle(palette.accent)
                    .padding(.trailing, MekaSpace.l)
            }
        }
    }
}

/// Tomorrow at a glance in Today once the evening starts and the shutdown card isn't showing: the quiet
/// "Day shut down at 18:42" line (if done) over "Tomorrow: first thing 09:00 Standup · 3 events". The glance
/// cross-fades as tomorrow changes (only ever a fade, so reduced motion is the same). Clicking opens the shutdown sheet.
struct TomorrowGlanceView: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let doneLine: String?
    let glance: String?
    let palette: MekaPalette

    var body: some View {
        Button { model.showShutdown = true } label: {
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                if let doneLine {
                    Text(doneLine).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                }
                if let glance {
                    DotListText(text: glance, style: .itemMeta).foregroundStyle(palette.textSecondary)
                        .lineLimit(2)
                        .id(glance)
                        .transition(.opacity)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .contentShape(Rectangle())
            .animation(MekaMotion.appear(reduced: reduceMotion), value: glance)
        }
        .buttonStyle(MekaPressStyle())
    }
}

/// Daily receipt in Today's evening: "MEKA handled 12 things today" over its biggest parts ("5 reminders · 3 calls
/// stopped · 2 digests"), quiet like the glance, with the accent "Activity ›". The count cross-fades as it changes
/// (only ever a fade, so reduced motion is the same). Clicking opens the Activity sheet.
struct DailyReceiptView: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let receipt: DailyReceipt
    let palette: MekaPalette

    var body: some View {
        Button { model.showActivity = true } label: {
            HStack(alignment: .firstTextBaseline, spacing: MekaSpace.xs) {
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text(receipt.line).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary).lineLimit(1)
                    if !receipt.detail.isEmpty {
                        Text(receipt.detail).font(MekaType.caption).foregroundStyle(palette.textTertiary).lineLimit(1)
                    }
                }
                .id(receipt.line + receipt.detail)
                .transition(.opacity)
                .frame(maxWidth: .infinity, alignment: .leading)
                Text("Activity ›").font(MekaType.caption).foregroundStyle(palette.accent)
            }
            .contentShape(Rectangle())
            .animation(MekaMotion.appear(reduced: reduceMotion), value: receipt.line + receipt.detail)
        }
        .buttonStyle(MekaPressStyle())
    }
}

/// "How are you feeling?" (Week board, item (11)): Good · Tired · Stretched, kept on this Mac only for a week. Tired and
/// Stretched offer to lighten tomorrow (two tasks to lighter days, one Undo on the bar) and Stretched names one that
/// could wait on Someday. Motion: the picked chip's fill cross-fades to the accent; the offer slides in under the chips
/// and goes once a click acts on it (Reduce Motion: fades only).
struct FeelingSection: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    @State private var picked: String?
    @State private var offer: FeelingOffer?
    /// Part 2: while Stretched holds the alerts that can wait, the sheet says so with Resume.
    @State private var held: String?

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            // Walk-through week 5, A17: a "How are you feeling?" row with a menu of the same choices the Fold's sheet
            // has, each saying what it offers for tomorrow, not an open chip row.
            feelingRow
            if let o = offer {
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text(LoneWordGlue.shared.kept(line: o.line)).font(MekaType.itemMeta).foregroundStyle(palette.textPrimary)
                    if let hl = o.holdLine {
                        Text(LoneWordGlue.shared.kept(line: hl)).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                    }
                    Text(LoneWordGlue.shared.kept(line: FeelingRules.shared.pickedLine(f: o.feeling))).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    HStack(spacing: MekaSpace.xs) {
                        if let label = o.lightenLabel, let name = picked {
                            // Walk-through 2026-12-01 A16 / 2026-12-06 A15: outlined in the hairline; Shut down is the sheet's one gold.
                            outlinedChip(label) { model.lightenTomorrow(name); close() }
                        }
                        if let drop = o.drop, let label = o.dropLabel {
                            let id = drop.taskId
                            chip(label, selected: false) { model.somedayOnBoard(id); close() }
                        }
                        if let label = o.holdLabel {
                            chip(label, selected: false) { model.holdAlerts(); close() }
                        }
                        if o.lightenLabel != nil || o.drop != nil || o.holdLabel != nil {
                            chip(FeelingRules.shared.LEAVE, selected: false) { close() }
                        }
                    }
                    .padding(.top, MekaSpace.xxs)
                }
                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
            if let line = held {
                HStack(spacing: MekaSpace.xs) {
                    Text(LoneWordGlue.shared.kept(line: line)).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                    Spacer(minLength: MekaSpace.xs)
                    Button(AlertHoldRules.shared.RESUME) {
                        Task {
                            await model.resumeAlerts()
                            withAnimation(MekaMotion.appear(reduced: reduceMotion)) { held = nil }
                        }
                    }
                    .buttonStyle(.plain).font(MekaType.itemMeta)
                    .foregroundStyle(ShutdownRules.shared.LINK_IS_GOLD ? palette.accent : palette.textPrimary)
                }
                .transition(.opacity)
            }
        }
        .task {
            held = await model.alertHoldLine()
            guard let name = await model.feelingToday() else { return }
            picked = name
            offer = await model.feelingOffer(name)
        }
    }

    private func close() { withAnimation(MekaMotion.appear(reduced: reduceMotion)) { offer = nil } }

    private var pickedFeeling: Feeling? { FeelingRules.shared.CHOICES.first(where: { $0.name == picked }) }

    private var feelingRow: some View {
        let current = pickedFeeling
        let row = FeelingChoiceRules.shared.row(picked: current)
        let sheet = FeelingChoiceRules.shared.sheet(picked: current)
        return HStack {
            Text(row.title).font(MekaType.itemMeta).foregroundStyle(palette.textPrimary)
            Spacer()
            Menu {
                ForEach(sheet.choices, id: \.name) { c in
                    Button(c.lit ? "\(c.label) ✓ · \(c.line)" : "\(c.label) · \(c.line)") {
                        guard let f = FeelingChoiceRules.shared.named(picked: pickedFeeling, name: c.name) else { return }
                        let name = f.name
                        picked = name
                        Task { let o = await model.setFeeling(name); withAnimation(MekaMotion.appear(reduced: reduceMotion)) { offer = o } }
                    }
                }
            } label: {
                Text(row.value).font(MekaType.itemMeta)
            }
            .menuStyle(.borderlessButton)
            .fixedSize()
            .help(LoneWordGlue.shared.kept(line: sheet.note))
            .accessibilityLabel(row.spoken)
        }
        .frame(maxWidth: .infinity)
    }

    /// Walk-through 2026-12-01 A16 / 2026-12-06 A15: an offer (Lighten tomorrow) outlined in the hairline with its words
    /// in the strong ink, never gold beside Shut down.
    private func outlinedChip(_ label: String, action: @escaping () -> Void) -> some View {
        let gold = ShutdownRules.shared.OUTLINE_IS_GOLD
        return Button(action: action) {
            Text(label).font(MekaType.caption)
                .foregroundStyle(gold ? palette.accent : palette.textPrimary)
                .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                .background(Capsule().fill(palette.surface))
                .overlay(Capsule().stroke(gold ? palette.accent : palette.hairline, lineWidth: 1))
        }
        .buttonStyle(MekaPressStyle())
        .accessibilityLabel(label)
    }

    private func chip(_ label: String, selected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label).font(MekaType.caption)
                .foregroundStyle(selected ? palette.onAccent : palette.textPrimary)
                .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                .background(Capsule().fill(selected ? palette.accent : palette.surface)) // on the raised card (A13)
                .animation(MekaMotion.appear(reduced: reduceMotion), value: selected)
        }
        .buttonStyle(MekaPressStyle())
        .accessibilityLabel(selected ? "\(label), selected" : label)
    }
}
