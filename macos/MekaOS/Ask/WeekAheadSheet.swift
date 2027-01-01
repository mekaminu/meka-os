@preconcurrency import MekaKit
import SwiftUI

/// Ask → More → Week ahead on the Mac (Sunday week ahead, slice 1), like the Fold's WeekAheadPane: the coming week day
/// by day — what kind of day (office or from home with the hours, annual leave, a bank holiday), the weather while the
/// forecast reaches it, then events, fixtures, school, date night, appointments and renewals in time order — and
/// FAMILY SYNC, what needs both Meka and his partner. Read-only; Today's "Your week ahead · …" line opens it on Sunday
/// evening.
///
/// Slice 2: **▶ Listen** reads the week aloud in MEKA's voice (else the Mac's own); Listen on Sunday's heads-up opens
/// the sheet already reading (`readWeekAheadOnOpen`). **Sunday heads-up**: on or off and its time (default 18:00),
/// synced with the Fold; only a Bool and an Int32 cross to the core. Walk-through week 5, A17: one menu (Off · 16:00 …).
///
/// Goals, properly, item 6: **Goals for the week** — click up to three open goals to make them the week's goals (Today's
/// "This week: …" line and the face's goal ring); with three picked the rest dim until one is unpicked.
///
/// Found and fixing, week 8, A15: "▶ Listen" is the sheet's one gold thing (`WeekAheadGold`). A line that needs a look
/// says why under it in the calendar's amber; Family sync's dots and a picked goal's tick are in the page's ink.
///
/// Motion: the sheet scale-fades (system); the summary cross-fades as it changes; the days and the family sync stagger
/// in 40 ms apart; Listen's label cross-fades to "■ Stop"; the heads-up's menu shows the choice made. A goal's
/// tick ring draws its check as it's picked; the line above cross-fades; the rest dim (opacity) once three are picked.
/// Reduce Motion: cross-fades.
struct WeekAheadSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    @State private var speaker = MekaSpeaker()

    var body: some View {
        let v = model.weekAhead ?? WeekAheadView.companion.EMPTY
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text("Week ahead").font(MekaType.pageTitle).tracking(MekaType.pageTitleTracking).staggeredAppear(0)
            Text("\(v.title) · \(v.rangeLabel)").font(MekaType.caption).foregroundStyle(palette.textTertiary)
                .staggeredAppear(0)
            if !v.spoken.isEmpty {
                Button { toggleListen() } label: {
                    Text(speaker.speaking ? "■  Stop" : "▶  Listen")
                        .font(MekaType.itemMeta)
                        .foregroundStyle(WeekAheadGold.shared.LISTEN_IS_GOLD ? palette.accent : palette.textPrimary)
                        .contentTransition(.opacity)
                }
                .buttonStyle(.borderless)
                .animation(MekaMotion.appear(reduced: reduceMotion), value: speaker.speaking)
                .help(speaker.speaking ? "Stop reading" : "Read the week aloud")
                .accessibilityLabel(speaker.speaking ? "Stop reading the week" : "Read the week aloud")
                .staggeredAppear(0)
            }
            // Walk-through 2026-12-01, A20 (g3b 12): laid at its dots, its parts whole, so a wrap drops the dot rather
            // than ending the line on it ("3 office days · Alex and Sam off Fri" / "8 events · 1 due").
            DotListText(text: v.summary, style: .body, glue: { LoneWordGlue.shared.partHeld(line: $0) })
                .foregroundStyle(palette.textSecondary)
                .contentTransition(.opacity)
                .animation(MekaMotion.appear(reduced: reduceMotion), value: v.summary)
                .staggeredAppear(1)
            // Walk-through 2026-11-22, A17 (g3b 10): the week's status lines (car in red, mail, calls, protected time,
            // balance) sit in one card under the summary, as the Fold's, not as bare grey lines on the sheet.
            let status = statusLines(v)
            if !status.isEmpty {
                WeekAheadCard(palette: palette) {
                    ForEach(status, id: \.key) { line in
                        statusText(line)
                            .foregroundStyle(line.critical ? palette.critical : palette.textSecondary)
                            .contentTransition(.opacity)
                            .animation(MekaMotion.appear(reduced: reduceMotion), value: line.text)
                    }
                }
                .staggeredAppear(1)
            }
            ScrollView {
                // Walk-through 2026-12-13 A12 (g5b 7): days in a row with nothing on are one card.
                let days = v.shownDays
                VStack(alignment: .leading, spacing: MekaSpace.xs) {
                    ForEach(Array(days.enumerated()), id: \.element.epochDay) { i, d in
                        WeekAheadDayView(day: d, palette: palette).staggeredAppear(2 + i)
                    }
                    if !v.sync.isEmpty {
                        WeekAheadCard(palette: palette) {
                            label("Family sync")
                            Text(WeekAheadRules.shared.syncTitle()).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                            // A17 (g3b 10): the day and time over what it is, as the Fold's card.
                            ForEach(v.sync, id: \.self) { line in
                                let parts = WeekAheadRules.shared.syncParts(line: line)
                                HStack(alignment: .firstTextBaseline, spacing: MekaSpace.xs) {
                                    Circle().fill(WeekAheadGold.shared.SYNC_DOT_IS_GOLD ? palette.accent : palette.textTertiary)
                                        .frame(width: 6, height: 6)
                                    VStack(alignment: .leading, spacing: 0) {
                                        if let day = parts.day {
                                            Text(LoneWordGlue.shared.kept(line: day)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                                        }
                                        Text(LoneWordGlue.shared.kept(line: parts.what)).font(MekaType.body).foregroundStyle(palette.textPrimary)
                                            .fixedSize(horizontal: false, vertical: true)
                                    }
                                }
                                .accessibilityElement(children: .ignore)
                                .accessibilityLabel(line)
                            }
                        }
                        .staggeredAppear(2 + days.count)
                    }
                    if !v.goals.goals.isEmpty {
                        goalsPick(v.goals).staggeredAppear(3 + days.count)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .frame(maxHeight: 480)
            headsUp
            HStack {
                Spacer()
                Button("Done") { dismiss() }.keyboardShortcut(.defaultAction)
            }
            .padding(.top, MekaSpace.m)
        }
        .padding(MekaSpace.l)
        .frame(width: 480)
        .background(palette.surface)
        .onAppear { speaker.attach(model); readIfAsked() }
        .onChange(of: model.weekAhead?.spoken) { readIfAsked() }
        .onChange(of: model.readWeekAheadOnOpen) { readIfAsked() }
        .onDisappear {
            speaker.stop()
            model.readWeekAheadOnOpen = false
        }
    }

    /// The status card's lines, in the Fold's order; only Strings leave the Kotlin view.
    private func statusLines(_ v: WeekAheadView) -> [WeekStatusLine] {
        var out: [WeekStatusLine] = []
        if let car = v.car { out.append(WeekStatusLine(key: "car", text: LoneWordGlue.shared.kept(line: car), critical: true)) }
        if let mail = v.mail { out.append(WeekStatusLine(key: "mail", text: LoneWordGlue.shared.kept(line: mail))) }
        if let calls = v.calls { out.append(WeekStatusLine(key: "calls", text: LoneWordGlue.shared.kept(line: calls))) }
        if let p = v.protectedLine { out.append(WeekStatusLine(key: "protected", text: LoneWordGlue.shared.kept(line: p))) }
        if let b = v.balance { out.append(WeekStatusLine(key: "balance", text: b, laid: true)) }
        return out
    }

    /// A status line: the balance laid at its dots with its shares whole (A20), the others as glued.
    @ViewBuilder private func statusText(_ line: WeekStatusLine) -> some View {
        if line.laid {
            DotListText(text: line.text, style: .caption, glue: { LoneWordGlue.shared.partHeld(line: $0) })
        } else {
            Text(line.text).font(MekaType.caption).fixedSize(horizontal: false, vertical: true)
        }
    }

    /// Listen on Sunday's heads-up: reads once the week is in, once.
    private func readIfAsked() {
        guard model.readWeekAheadOnOpen, let v = model.weekAhead, !v.spoken.isEmpty else { return }
        model.readWeekAheadOnOpen = false
        if !speaker.speaking { speaker.say(v.spoken, reading: true) }
    }

    /// Listen reads the week aloud (light haptic); Stop ends it (tick haptic).
    private func toggleListen() {
        if speaker.speaking {
            MekaHaptics.tick()
            speaker.stop()
        } else if let v = model.weekAhead, !v.spoken.isEmpty {
            MekaHaptics.light()
            speaker.say(v.spoken, reading: true)
        }
    }

    /// Goals for the week: click a goal to pick it (up to three); the rest dim once three are picked.
    private func goalsPick(_ g: WeekAheadGoals) -> some View {
        WeekAheadCard(palette: palette) {
            label("Goals for the week")
            Text(LoneWordGlue.shared.kept(line: g.line)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                .contentTransition(.opacity)
                .animation(MekaMotion.appear(reduced: reduceMotion), value: g.line)
            ForEach(g.goals, id: \.goalId) { goal in
                let enabled = goal.picked || !g.full
                let id = goal.goalId
                let next = !goal.picked
                Button { model.pickWeekGoal(id, on: next) } label: {
                    HStack(spacing: MekaSpace.m) {
                        TickRingView(done: goal.picked, palette: palette, gold: WeekAheadGold.shared.PICK_IS_GOLD)
                            .frame(width: 18, height: 18)
                        VStack(alignment: .leading, spacing: 0) {
                            Text(goal.title).font(MekaType.body).foregroundStyle(palette.textPrimary)
                            Text(LoneWordGlue.shared.kept(line: goal.meta)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                        }
                        Spacer(minLength: 0)
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .disabled(!enabled)
                .opacity(enabled ? 1 : 0.45)
                .animation(MekaMotion.appear(reduced: reduceMotion), value: enabled)
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(goal.spoken)
                .accessibilityAddTraits(goal.picked ? .isSelected : [])
                .help(goal.picked ? "Unpick" : "Pick for the week")
            }
        }
    }

    /// Sunday heads-up (walk-through week 5, A17): one menu saying what's chosen (Off, or the time), as the Fold's row
    /// and sheet, not a switch beside a time picker. A pick sends only the choice's name; the core reads it back.
    private var headsUp: some View {
        let s = model.weekAheadSetting ?? WeekAheadSettingView.companion.EMPTY
        let choices = WeekAheadChoiceRules.shared
        let sheet = choices.sheet(s: s)
        let lit = sheet.choices.first(where: { $0.lit })?.name ?? ""
        let current = s.minute
        return VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            Picker(sheet.title, selection: Binding(get: { lit }, set: { name in
                if name != lit, let pick = choices.named(name: name, current: current) {
                    model.setWeekAhead(on: pick.on, minute: Int(pick.minute))
                }
            })) {
                ForEach(sheet.choices, id: \.name) { c in Text(c.label).tag(c.name) }
            }
            .pickerStyle(.menu).fixedSize()
            .help(LoneWordGlue.shared.kept(line: sheet.note))
        }
        .padding(.top, MekaSpace.m)
    }

    private func label(_ text: String) -> some View {
        Text(text.uppercased())
            .font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
            .foregroundStyle(palette.textTertiary)
            .accessibilityAddTraits(.isHeader)
    }
}

private struct WeekStatusLine {
    let key: String
    let text: String
    var critical = false
    var laid = false
}

/// Walk-through 2026-11-22, A17 (g3b 10): one of Week ahead's cards (the status lines, every day, Family sync, the
/// goals), as the Fold's `WeekCard`: the raised surface on the sheet, the large radius, Light's 1 pt edge, the words
/// 16 pt in.
struct WeekAheadCard<Content: View>: View {
    let palette: MekaPalette
    @ViewBuilder let content: () -> Content

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) { content() }
            .padding(MekaSpace.m)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(RoundedRectangle(cornerRadius: MekaRadius.l).fill(palette.surfaceRaised))
            .lightCardEdge(palette, radius: MekaRadius.l)
    }
}

private struct WeekAheadDayView: View {
    let day: WeekAheadDay
    let palette: MekaPalette

    var body: some View {
        WeekAheadCard(palette: palette) {
            Text(day.label.uppercased())
                .font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
                .foregroundStyle(palette.textTertiary)
                .accessibilityAddTraits(.isHeader)
            // Protected time, slice 5: "Protected all day" / "Protected from 19:00" beside the day's hours.
            let meta = [day.dayLine, day.weather, day.protectedLine].compactMap { $0 }.joined(separator: " · ")
            if !meta.isEmpty {
                // Walk-through 2026-11-22, A22 (g3b 12): the day's line and each event's break at a dot where they wrap.
                DotListText(text: meta, style: .caption, glue: { LoneWordGlue.shared.kept(line: $0) })
                    .foregroundStyle(palette.textSecondary)
            }
            if WeekAheadRules.shared.nothingOn(d: day) {
                Text(WeekAheadRules.shared.NOTHING_ON).font(MekaType.caption).foregroundStyle(palette.textTertiary)
            }
            ForEach(day.lines, id: \.id) { l in
                HStack(alignment: .firstTextBaseline, spacing: MekaSpace.xs) {
                    Text(l.time ?? WeekAheadDayView.mark(l.kind)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                        .frame(width: 52, alignment: .leading)
                    // "… engineering leads / Harbour House", never "… the design / and engineering / leads · Harbour House".
                    // Week 8, A15: what needs a look is amber, never gold; with a reason of its own only the reason is.
                    VStack(alignment: .leading, spacing: 0) {
                        DotListText(text: l.title, style: .body, glue: { LoneWordGlue.shared.kept(line: $0) })
                            .foregroundStyle(l.lit && l.markLine == nil ? warning : palette.textPrimary)
                        if let why = l.markLine {
                            DotListText(text: why, style: .caption, glue: { LoneWordGlue.shared.kept(line: $0) })
                                .foregroundStyle(warning)
                        }
                    }
                }
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(l.spoken)
            }
            if day.more > 0 {
                Text("and \(day.more) more").font(MekaType.caption).foregroundStyle(palette.textTertiary)
            }
        }
    }

    private var warning: Color { WeekAheadGold.shared.WARNING_IS_GOLD ? palette.accent : palette.calendar3 }

    /// The lead mark for a line with no time: school, money due, bins, birthdays and gifts, trips, email, parcels, the rest a dot.
    static func mark(_ kind: WeekAheadKind) -> String {
        if kind == .school { return "School" }
        if kind == .due { return "Due" }
        if kind == .bins { return "Bins" }
        if kind == .occasion { return "Gift" }
        if kind == .trip { return "Trip" }
        if kind == .mail { return "Email" }
        if kind == .parcel { return "Parcel" }
        return "·"
    }
}
