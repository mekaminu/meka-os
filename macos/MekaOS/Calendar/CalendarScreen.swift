@preconcurrency import MekaKit
import SwiftUI
import UniformTypeIdentifiers

/// CALENDAR on the Mac (calendar redesign, slice 2), matching android/.../calendar/CalendarRoute.kt: a week strip
/// (seven day pills with busy dots; ‹ › or ⌘[ ⌘] for other weeks) above the next 30 days grouped by day. All-day
/// events are an "All day" group like Today's (one row each, at most 3 then "+2 more"; Fold review 2026-10-08, item
/// 9), each event carries its calendar's colour dot (a key under the summary names them), fixtures are marked in
/// Barça's colour, planned tasks sit among the events, empty stretches fold into one "Nothing planned" line. Click a
/// day to spring the agenda to it; scrolling keeps the strip on the week in view.
/// Clicking an event opens its detail sheet (slice 3); "Add event" (calendar editing, slice 2b) adds a real event
/// where an account allows editing, and the lines under the summary say how it's going ("Added “Dentist” to Google").
///
/// Motion: the strip pushes across between weeks the way you moved; the lit pill blends across with a tick haptic;
/// sections stagger in; rows glide as the day moves on; the now line's dot breathes. Reduce Motion: cross-fades, jumps
/// happen at once, a steady dot.
struct CalendarScreen: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.colorScheme) private var scheme
    @Environment(\.mekaReduceMotion) private var reduceMotion
    private var palette: MekaPalette { scheme == .dark ? .dark : .light }
    /// The week strip on screen, and which way it last moved (for the push).
    @State private var week = 0
    @State private var direction = 0
    /// The section at the top of the agenda (two-way: clicking a day scrolls to it).
    @State private var topSection: String?
    /// A clicked day inside a free stretch stays lit while that stretch is at the top.
    @State private var clicked: Int64?
    /// The day pill an event is held over (completeness slice 7).
    @State private var dropDay: Int64?
    /// The Agenda's column in a wide window (the Fold's AGENDA_COLUMN_MAX).
    static let agendaColumnMax: CGFloat = 600

    var body: some View {
        Group {
            if model.calendarMode == CalendarMode.week {
                // Calendar → Week, Option A (approved 2026-11-10): the calm time grid is Calendar's first view.
                CalendarWeekScreen(palette: palette)
                    .padding(.horizontal, MekaSpace.gutterWide)
                    .padding(.top, MekaSpace.xl)
                    .padding(.bottom, MekaSpace.l)
                    .transition(.opacity)
            } else if let v = model.calendar, !v.sections.isEmpty {
                content(v)
            } else {
                Color.clear
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .background(palette.background)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.calendarModeId)
        .task { await model.refreshEditAccounts() }
        .sheet(isPresented: Binding(get: { model.addEventDay != nil }, set: { if !$0 { model.addEventDay = nil } })) {
            AddEventSheet(day: model.addEventDay ?? -1, palette: palette)
        }
    }

    @ViewBuilder
    private func content(_ v: CalendarView) -> some View {
        let top = v.sections.first { $0.id == topSection } ?? v.sections[0]
        let lit: Int64 = {
            if let c = clicked, c >= top.firstDay, c <= top.lastDay { return c }
            return top.firstDay
        }()
        VStack(alignment: .leading, spacing: 0) {
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                // The alignment list (1): on the Board its own header row is the only one; Agenda view and New event
                // are in its ⋯ (the Agenda keeps "Calendar", Add event and the switch).
                if !model.calendarShowsBoard {
                HStack(alignment: .firstTextBaseline) {
                    Text("Calendar")
                        .font(MekaType.pageTitle).tracking(MekaType.pageTitleTracking)
                        .foregroundStyle(palette.textPrimary)
                        .accessibilityAddTraits(.isHeader)
                    // Found and fixing, week 8, A9 (g4a 7): the tab's ⓘ.
                    CalendarInfoButton(palette: palette).alignmentGuide(.firstTextBaseline) { $0[VerticalAlignment.center] + 10 }
                    Spacer()
                    // Calendar editing (slice 2b): only while an account allows editing; opens on the lit day.
                    if !model.editAccounts.isEmpty {
                        Button {
                            MekaHaptics.tick()
                            model.addEventDay = lit
                        } label: {
                            Label("Add event", systemImage: "plus")
                                .font(MekaType.caption)
                                .foregroundStyle(palette.textPrimary)
                                .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                                .background(Capsule().fill(palette.surfaceRaised))
                        }
                        .buttonStyle(MekaPressStyle())
                        .keyboardShortcut("n", modifiers: [.option, .command])
                        .help("Add an event to your calendar (⌥⌘N)")
                    }
                }
                .staggeredAppear(0)
                }
                // Option B match: the Board has no "25 events in the next 30 days" line and no colour key.
                if !model.calendarShowsBoard, let summary = v.summaryShown {
                    Text(summary).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        .staggeredAppear(1)
                }
                // Found and fixing week 9, A8 (g07 9): no calendar behind the tab, so one card with the way in.
                if !model.calendarShowsBoard, CalendarNoneRules.shared.shows(view: v) {
                    NoCalendarCard(palette: palette)
                        .padding(.top, MekaSpace.xxs)
                        .staggeredAppear(1)
                }
                EditLinesView(lines: model.editLines, palette: palette)
                    .staggeredAppear(1)
                if !model.calendarShowsBoard && !v.legend.isEmpty {
                    CalendarKey(legend: v.legend, palette: palette)
                        .padding(.top, MekaSpace.xxs)
                        .staggeredAppear(1)
                }
            }
            .padding(.bottom, MekaSpace.m)

            // Week board, slice 2: Agenda · Board; the Board takes the strip's and the agenda's place.
            if !model.calendarShowsBoard {
                CalendarViewSwitch(palette: palette)
                    .padding(.bottom, MekaSpace.m)
                    .staggeredAppear(1)
            }
            if model.calendarShowsBoard, let board = model.board, !board.weeks.isEmpty {
                // The Day list item's slice 5 (2026-11-10): the Board is Day lists side by side, 3 · 5 · 7 days (each
                // column scrolls on its own); the old week board was removed 2026-11-15.
                DayListSpreadScreen(board: board, palette: palette)
                    .padding(.bottom, MekaSpace.l)
                    .staggeredAppear(2)
                    .transition(.opacity)
            } else {
                agenda(v, lit: lit)
            }
        }
        .padding(.horizontal, MekaSpace.gutterWide)
        .padding(.top, MekaSpace.xl)
        // Walk-through 2026-11-15 A17, as the Fold: in a wide window the Agenda sits in a centred column (Goals', Study's
        // and Habits' 600) instead of the day names far from their Work lines; the Board keeps the whole width.
        .frame(maxWidth: model.calendarShowsBoard ? .infinity : Self.agendaColumnMax)
        .frame(maxWidth: .infinity, alignment: .top)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.calendarShowsBoard)
        .onChange(of: topSection) { _, _ in
            // Scrolling the agenda keeps the strip on the week in view.
            let section = v.sections.first { $0.id == topSection } ?? v.sections[0]
            let w = Int(v.weekIndexOf(epochDay: section.firstDay))
            if w != week { move(to: w) }
        }
    }

    @ViewBuilder
    private func agenda(_ v: CalendarView, lit: Int64) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            strip(v, lit: lit).staggeredAppear(2)

            Rectangle().fill(palette.hairline).frame(height: 1).padding(.top, MekaSpace.xs)

            ScrollView {
                LazyVStack(alignment: .leading, spacing: 0) {
                    ForEach(Array(v.sections.enumerated()), id: \.element.id) { i, s in
                        AgendaSectionView(view: v, section: s, palette: palette)
                            .staggeredAppear(3 + min(i, 8))
                    }
                }
                .scrollTargetLayout()
                .padding(.top, MekaSpace.xs)
                .padding(.bottom, MekaSpace.xl)
                .animation(MekaMotion.replan(reduced: reduceMotion), value: v.sections.map(\.id))
            }
            .scrollPosition(id: $topSection, anchor: .top)
            // The alignment list (8): rows scrolled under the week strip's divider fade out, never half-cut.
            .edgeFades()
        }
        .transition(.opacity)
    }

    private func move(to w: Int) {
        direction = w > week ? 1 : -1
        withAnimation(MekaMotion.replan(reduced: reduceMotion)) { week = w }
    }

    @ViewBuilder
    private func strip(_ v: CalendarView, lit: Int64) -> some View {
        let w = v.weeks[min(week, v.weeks.count - 1)]
        VStack(spacing: MekaSpace.xs) {
            HStack {
                Button { MekaHaptics.tick(); move(to: week - 1) } label: { Image(systemName: "chevron.left") }
                    .disabled(week == 0)
                    .keyboardShortcut("[", modifiers: .command)
                    .help("Previous week")
                HStack(alignment: .firstTextBaseline, spacing: MekaSpace.xs) {
                    Text(w.title).font(MekaType.cardTitle).foregroundStyle(palette.textPrimary)
                    if w.title != w.range {
                        Text(w.range).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    }
                }
                .frame(maxWidth: .infinity)
                .id("title-\(w.startEpochDay)")
                .transition(.opacity)
                Button { MekaHaptics.tick(); move(to: week + 1) } label: { Image(systemName: "chevron.right") }
                    .disabled(week >= v.weeks.count - 1)
                    .keyboardShortcut("]", modifiers: .command)
                    .help("Next week")
            }
            .buttonStyle(.borderless)

            HStack(spacing: MekaSpace.xxs) {
                ForEach(w.days, id: \.epochDay) { d in
                    DayPillView(
                        day: d, lit: d.epochDay == lit, dropTarget: dropDay == d.epochDay && model.draggingEvent != nil, palette: palette,
                        tap: {
                            guard let id = d.sectionId else { return }
                            MekaHaptics.tick()
                            clicked = d.epochDay
                            // The agenda springs to the day (the expand spring); Reduce Motion jumps.
                            withAnimation(reduceMotion ? nil : MekaMotion.expand(reduced: false)) { topSection = id }
                        },
                        target: { on in
                            if on { dropDay = d.epochDay } else if dropDay == d.epochDay { dropDay = nil }
                        },
                        drop: {
                            dropDay = nil
                            return model.dropEvent(on: d.epochDay)
                        }
                    )
                }
            }
            .id(w.startEpochDay)
            .transition(stripTransition)

            // Completeness slice 7: where a held event would go, fading in under the strip.
            Group {
                if let day = dropDay, let e = model.draggingEvent {
                    Text(model.moveEventHint(e, day: day)).font(MekaType.caption).foregroundStyle(palette.accent)
                        .id(day)
                        .transition(.opacity)
                }
            }
            .animation(MekaMotion.appear(reduced: reduceMotion), value: dropDay)
        }
        .clipped()
    }

    private var stripTransition: AnyTransition {
        if reduceMotion || direction == 0 { return .opacity }
        return .push(from: direction > 0 ? .trailing : .leading).combined(with: .opacity)
    }
}

/// A day pill: the letter, the date (accent for today), up to three busy dots. Lit with a soft fill.
private struct DayPillView: View {
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let day: DayPill
    let lit: Bool
    /// An event is held over this day (completeness slice 7): lit with the accent ring.
    let dropTarget: Bool
    let palette: MekaPalette
    let tap: () -> Void
    let target: (Bool) -> Void
    let drop: () -> Bool
    @State private var targeted = false

    var body: some View {
        Button(action: tap) {
            VStack(spacing: MekaSpace.xxs) {
                Text(day.letter).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                Text(day.number).font(MekaType.itemTitle).monospacedDigit() // type: ok (a day's number: slice 4's figure style)
                    .foregroundStyle(day.isToday ? palette.accent : (day.inRange ? palette.textPrimary : palette.textTertiary))
                HStack(spacing: 2) { // rhythm: ok (the dot pips under a day number)
                    ForEach(0..<Int(day.dots), id: \.self) { _ in
                        // Week 9 A15 (g07 10): today's number is the now mark; its busy dots are grey, as every day's.
                        Circle().fill(day.isToday && CalendarGold.shared.TODAY_DOTS_ARE_GOLD ? palette.accent : palette.textSecondary).frame(width: 4, height: 4)
                    }
                }
                .frame(height: 6)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, MekaSpace.xs)
            .background(Capsule().fill(lit || dropTarget ? palette.surfaceRaised : Color.clear))
            .overlay(Capsule().strokeBorder(palette.accent, lineWidth: dropTarget ? 1.5 : 0))
            .scaleEffect(dropTarget && !reduceMotion ? 1.06 : 1)
            .contentShape(Capsule())
            .opacity(day.inRange ? 1 : 0.5)
            .animation(MekaMotion.appear(reduced: reduceMotion), value: lit)
            .animation(MekaMotion.approve(reduced: reduceMotion), value: dropTarget)
        }
        .buttonStyle(MekaPressStyle())
        .disabled(day.sectionId == nil)
        // Completeness slice 7: an event dropped here moves to this day (any day in reach, planned or free).
        .onDrop(of: [UTType.text], isTargeted: $targeted) { _ in drop() }
        .onChange(of: targeted) { _, on in target(on) }
        .accessibilityLabel(day.accessibilityLabel)
        .accessibilityAddTraits(lit ? .isSelected : [])
    }
}

extension MekaPalette {
    /// A calendar's dot colour for a `CalendarTones` value: fixtures (`CalendarTones.FIXTURE`, 0) in Barça's colour,
    /// tasks (`CalendarTones.TASK`, -1) in the neutral ink (week 8, A9), the other calendars 1–5.
    func calendarTone(_ tone: Int32) -> Color {
        switch tone {
        case 0: return barca
        case -1: return textSecondary
        case 1: return calendar1
        case 2: return calendar2
        case 3: return calendar3
        case 4: return calendar4
        default: return calendar5
        }
    }
}

/// A calendar's small colour dot.
struct CalendarDot: View {
    let tone: Int32
    let palette: MekaPalette
    var past = false

    var body: some View {
        Circle().fill(palette.calendarTone(tone)).frame(width: 7, height: 7).opacity(past ? 0.5 : 1)
    }
}

/// The key under the summary: each calendar's dot and name ("● Kids  ● Personal  ● Fixtures").
struct CalendarKey: View {
    let legend: [CalendarTone]
    let palette: MekaPalette

    var body: some View {
        HStack(spacing: MekaSpace.xs) {
            ForEach(legend, id: \.key) { c in
                HStack(spacing: MekaSpace.xxs) {
                    CalendarDot(tone: c.tone, palette: palette)
                    Text(c.label).font(MekaType.caption).foregroundStyle(palette.textTertiary).lineLimit(1)
                }
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Calendars: " + legend.map(\.label).joined(separator: ", "))
    }
}

/// The dot's column beside a title, so events, all-day rows and tasks keep one title column.
private let dotColumn: CGFloat = MekaSpace.m

/// One section: "Today" with its date, the "All day" group, then events, planned tasks and (today) the now line.
private struct AgendaSectionView: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let view: CalendarView
    let section: AgendaSection
    let palette: MekaPalette
    /// "+2 more" unfolds the rest of the day's all-day rows with the expand spring.
    @State private var allDayOpen = false
    /// An event is held over this day (completeness slice 7).
    @State private var targeted = false

    var body: some View {
        let free = section.kind == .free
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .firstTextBaseline, spacing: MekaSpace.xs) {
                Text(section.title)
                    .font(free ? MekaType.rowTitle : MekaType.cardTitle)
                    .foregroundStyle(free ? palette.textTertiary : palette.textPrimary)
                if let sub = section.subtitle {
                    // The quality gate's Agenda shots (2026-10-22): a date that doesn't fit beside the Work label is
                    // said short ("Thu 22 Oct", core subtitleShort) rather than cut.
                    ViewThatFits(in: .horizontal) {
                        Text(sub).lineLimit(1)
                        Text(section.subtitleShort ?? sub).lineLimit(1)
                    }
                    .font(MekaType.caption).foregroundStyle(palette.textTertiary)
                }
                // Work on the heading (Fold review 2026-10-12, polish 5): a thin bar and "Work 09:00–17:30" at its end,
                // lit "Work until 17:30" while at work, instead of a band under every day; it cross-fades as it changes.
                // Fold review 17:56, item 4: pinned to the trailing edge on every day (it never gives way to the
                // subtitle), in the smaller micro type and a step dimmer than the subtitle off work hours.
                if let work = section.workLabel {
                    Spacer(minLength: MekaSpace.xs)
                    // Week 9 A15 (g07 10): at work the label is the strong ink, not gold.
                    let tint = section.workRunning ? (CalendarGold.shared.WORK_LABEL_IS_GOLD ? palette.accent : palette.textPrimary) : palette.textTertiary.opacity(0.75)
                    HStack(spacing: MekaSpace.xxs) {
                        RoundedRectangle(cornerRadius: 1).fill(tint)
                            .frame(width: 2, height: 8)
                        Text(work).font(MekaType.micro).tracking(MekaType.microTracking)
                            .foregroundStyle(tint).lineLimit(1)
                    }
                    .fixedSize()
                    .layoutPriority(1)
                    .accessibilityElement(children: .combine)
                    .id(work)
                    .transition(.opacity)
                }
            }
            .animation(MekaMotion.appear(reduced: reduceMotion), value: section.workLabel)
            .overlay(alignment: .bottomTrailing) {
                // Completeness slice 7: where a held event would go.
                if dropping, let e = model.draggingEvent {
                    Text(model.moveEventHint(e, day: section.firstDay)).font(MekaType.caption).foregroundStyle(palette.accent)
                        .padding(.horizontal, MekaSpace.xs)
                        .background(palette.background, in: Capsule())
                        .offset(y: MekaSpace.m)
                        .transition(.opacity)
                }
            }
            .animation(MekaMotion.appear(reduced: reduceMotion), value: dropping)
            .padding(.top, free ? MekaSpace.xs : MekaSpace.l)
            .padding(.bottom, section.commuteLine == nil ? MekaSpace.xs : 0)

            // The commute on an office day (the commute counts everywhere, slice 2): a quiet line under the heading,
            // ending on the Work label's column, "Leave 07:40 · home about 18:50"; it cross-fades as it changes.
            if let commute = section.commuteLine {
                Text(commute).font(MekaType.micro).tracking(MekaType.microTracking)
                    .foregroundStyle(palette.textTertiary.opacity(0.75)).lineLimit(1)
                    .frame(maxWidth: .infinity, alignment: .trailing)
                    .padding(.top, MekaSpace.xxs)
                    .padding(.bottom, MekaSpace.xs)
                    .id(commute)
                    .transition(.opacity)
                    .animation(MekaMotion.appear(reduced: reduceMotion), value: commute)
            }

            if !section.allDayItems.isEmpty {
                // The "All day" group as Today shows it: the label once, one row each, "+2 more" unfolds the rest.
                AllDayLabel(label: section.allDayLabel, palette: palette)
                    .padding(.leading, TimelineMetrics.timeColumn + MekaSpace.xs)
                ForEach(AllDayRules.shared.shown(items: section.allDayItems, open: allDayOpen), id: \.event.id) { item in
                    AgendaAllDayRow(item: item, tone: view.toneOf(event: item.event), palette: palette)
                        .transition(.opacity.combined(with: .move(edge: .top)))
                }
                if let more = AllDayRules.shared.moreLabel(items: section.allDayItems, open: allDayOpen) {
                    AllDayMore(label: more, open: Binding(
                        get: { allDayOpen },
                        set: { v in withAnimation(MekaMotion.expand(reduced: reduceMotion)) { allDayOpen = v } }
                    ), palette: palette)
                    .padding(.leading, MekaSpace.xs)
                }
            }
            // What's behind him today, in time order: ended events and open tasks whose time has passed, dimmed (walk-through
            // 2026-12-01, A2).
            ForEach(section.ended, id: \.id) { r in
                if r.kind == .task { AgendaTaskRow(row: r, palette: palette, past: true) } else { AgendaEventRow(row: r, past: true, tone: tone(r), palette: palette) }
            }
            ForEach(section.rows, id: \.id) { r in
                switch r.kind {
                case .event: AgendaEventRow(row: r, past: false, tone: tone(r), palette: palette).eventActions(r.event, palette: palette).movesEvent(r.event)
                case .task: AgendaTaskRow(row: r, palette: palette)
                case .now: NowLine(row: r, palette: palette)
                default: EmptyView() // the agenda has no gaps; Today shows free time
                }
            }
            if let empty = section.emptyLine {
                Text(empty).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    .padding(.leading, TimelineMetrics.timeColumn + MekaSpace.xs)
                    .padding(.bottom, MekaSpace.xs)
            }
            // Hidden from my day (calendar actions): listed quietly at the day's foot with Show.
            if let label = section.hiddenLabel {
                Text(label).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    .padding(.leading, TimelineMetrics.timeColumn + MekaSpace.xs)
                    .padding(.top, MekaSpace.xs)
                ForEach(section.hidden, id: \.id) { e in
                    HStack(spacing: MekaSpace.m) {
                        Text(e.title).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                            .opensEvent(e)
                        Spacer()
                        // Week 9 A15 (g07 10): Show is the strong ink, as Undo is; the Calendar's gold is its now mark.
                        Button("Show") { model.showEvent(e.id) }
                            .buttonStyle(.borderless)
                            .foregroundStyle(CalendarGold.shared.SHOW_IS_GOLD ? palette.accent : palette.textPrimary)
                    }
                    .padding(.leading, TimelineMetrics.timeColumn + MekaSpace.xs)
                    .padding(.trailing, MekaSpace.xs)
                    .transition(.opacity)
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        // Completeness slice 7: a day's section takes a dropped event (a stretch of free days doesn't: drop it on a day
        // in the strip), lit softly while it's held over it.
        .background(
            RoundedRectangle(cornerRadius: MekaRadius.s).fill(dropping ? palette.surfaceRaised : Color.clear)
                .animation(MekaMotion.appear(reduced: reduceMotion), value: dropping)
        )
        .onDrop(of: [UTType.text], isTargeted: $targeted) { _ in
            section.kind != .free && model.dropEvent(on: section.firstDay)
        }
    }

    private var dropping: Bool { targeted && section.kind != .free && model.draggingEvent != nil }

    private func tone(_ r: TimelineRow) -> Int32? { r.event.map { view.toneOf(event: $0) } }
}

/// One all-day entry in the agenda, as Today's "All day" row (the title in the event weight in the title column, its
/// calendar under it only when calendars are mixed), with its calendar's dot. Clicking opens the detail; the agenda
/// only shows, so "Make it a task" and the right-click menu stay on Today.
private struct AgendaAllDayRow: View {
    let item: AllDayItem
    let tone: Int32
    let palette: MekaPalette

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: 0) {
            Spacer().frame(width: TimelineMetrics.timeColumn)
            CalendarDot(tone: tone, palette: palette).frame(width: dotColumn, alignment: .leading)
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                EasedText(text: item.event.title, font: MekaType.eventTitle).foregroundStyle(palette.textPrimary)
                if let line = item.line {
                    Text(LoneWordGlue.shared.kept(line: line)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                }
            }
            Spacer()
        }
        .padding(.vertical, MekaSpace.xs)
        .padding(.horizontal, MekaSpace.xs)
        .contentShape(Rectangle())
        .opensEvent(item.event)
    }
}

/// An event: context, so the regular body weight, after its calendar's colour dot (dimmed once it has ended).
/// Fixtures are marked in the strong ink (week 9 A15).
private struct AgendaEventRow: View {
    let row: TimelineRow
    let past: Bool
    let tone: Int32?
    let palette: MekaPalette

    var body: some View {
        let fixture = row.event?.isFixture ?? false
        HStack(alignment: .firstTextBaseline, spacing: 0) {
            Text(row.time).font(MekaType.itemMeta).monospacedDigit()
                .foregroundStyle(past ? palette.textTertiary : palette.textSecondary)
                .frame(width: TimelineMetrics.timeColumn, alignment: .leading)
            Group {
                if let tone { CalendarDot(tone: tone, palette: palette, past: past) } else { Color.clear.frame(width: 7, height: 7) }
            }
            .frame(width: dotColumn, alignment: .leading)
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                // Walk-through 2026-11-15, A15 (g4a 14): a long title goes down whole ("… design and / engineering leads").
                // Walk-through 2026-12-01, A20 (g4a 13): laid for its width, a held small word lets go rather than break early.
                EasedText(text: row.title, font: MekaType.eventTitle).foregroundStyle(past ? palette.textTertiary : palette.textPrimary)
                let line = [row.running ? "Now" : nil, row.detail].compactMap { $0 }.joined(separator: " · ")
                if !line.isEmpty {
                    Text(LoneWordGlue.shared.kept(line: line)).font(MekaType.caption)
                        .foregroundStyle(!past && (row.running || fixture) ? palette.textPrimary : palette.textTertiary) // week 9 A15: ink, not gold
                }
                // During work (Fold review 2026-10-12, bug 4): "Clashes with work · who's taking Theo?" in the accent.
                // Week 9 A13 (g09 7): wraps at its dot and drops it, never "… the commute / · home about 18:50".
                if let clash = row.clash {
                    DotListText(text: clash, style: .caption, glue: { LoneWordGlue.shared.kept(line: $0) })
                        .foregroundStyle(past ? palette.textTertiary : palette.calendar3) // week 9 A15: the clash colour, the grid's amber
                }
            }
            Spacer()
        }
        .padding(.vertical, MekaSpace.xs)
        .padding(.horizontal, MekaSpace.xs)
        .opensEvent(row.event)
    }
}

/// A planned task in Today's task-row style (taskTitle, Calmer Today). Shown only; it's ticked in Today.
private struct AgendaTaskRow: View {
    let row: TimelineRow
    let palette: MekaPalette
    /// Its time has passed today ("Not done yet"): dimmed with what has ended, the title a step quieter.
    var past: Bool = false

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: 0) {
            Text(row.time).font(MekaType.itemMeta).monospacedDigit().foregroundStyle(past ? palette.textTertiary : palette.textSecondary)
                .frame(width: TimelineMetrics.timeColumn, alignment: .leading)
            Spacer().frame(width: dotColumn)
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                Text(LoneWordGlue.shared.kept(line: row.title)).font(MekaType.taskTitle).foregroundStyle(past ? palette.textSecondary : palette.textPrimary)
                if let d = row.detail { Text(LoneWordGlue.shared.kept(line: d)).font(MekaType.caption).foregroundStyle(palette.textTertiary) }
            }
            Spacer()
        }
        .padding(.vertical, MekaSpace.xs)
        .padding(.horizontal, MekaSpace.xs)
    }
}

/// Completeness slice 7: one of his own events that may move (no guests, not started, editing allowed) can be dragged
/// onto a day; the drag carries only its id, and the Calendar remembers which event it is so a day can say where it
/// would go. The system's drag image lifts the row; nothing else moves until it's dropped.
private struct MovesEvent: ViewModifier {
    @Environment(CoreModel.self) private var model
    let event: CalendarEvent?

    @ViewBuilder
    func body(content: Content) -> some View {
        if let e = event, model.canMoveEvent(e) {
            content
                .onDrag {
                    model.draggingEvent = e
                    return NSItemProvider(object: e.id as NSString)
                }
                .help("Drag onto a day to move it there · keeps its time")
        } else {
            content
        }
    }
}

private extension View {
    func movesEvent(_ event: CalendarEvent?) -> some View { modifier(MovesEvent(event: event)) }
}

/// Week · Board · Agenda (Calendar → Week, 2026-11-10; was Agenda · Board, Week board slice 2): which view the Calendar
/// section shows; the lit part blends across on the appear spring with a tick haptic.
struct CalendarViewSwitch: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette

    var body: some View {
        HStack(spacing: 0) {
            ForEach([CalendarMode.week, CalendarMode.board, CalendarMode.agenda], id: \.id) { mode in
                let lit = model.calendarModeId == mode.id
                Button {
                    guard !lit else { return }
                    MekaHaptics.tick()
                    withAnimation(MekaMotion.appear(reduced: reduceMotion)) { model.calendarMode = mode }
                } label: {
                    Text(mode.label)
                        .font(lit ? MekaType.captionStrong : MekaType.caption)
                        .foregroundStyle(lit ? palette.textPrimary : palette.textTertiary)
                        .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                        .background(Capsule().fill(lit ? palette.surfaceRaised : Color.clear))
                        .contentShape(Capsule())
                }
                .buttonStyle(MekaPressStyle())
                .accessibilityAddTraits(lit ? .isSelected : [])
                .help("\(mode.label) view")
            }
        }
        .background(Capsule().fill(palette.surface))
    }
}

/// The Calendar tab's ⓘ (found and fixing, week 8, A9, g4a 7): a quiet 24 pt circle after the title on Week and Agenda
/// (the tab's gold is the today pill and the now line); it opens "Calendar" over the tab's few lines (`CalendarTabHelp`).
struct CalendarInfoButton: View {
    let palette: MekaPalette
    @State private var open = false

    var body: some View {
        Button { MekaHaptics.tick(); open = true } label: {
            Text("i").font(MekaType.caption).foregroundStyle(palette.textSecondary)
                .frame(width: MekaSpace.l, height: MekaSpace.l)
                .overlay(Circle().stroke(palette.textTertiary, lineWidth: 1))
                .contentShape(Circle())
        }
        .buttonStyle(MekaPressStyle())
        .accessibilityLabel(CalendarTabHelp.shared.SPOKEN)
        .help(CalendarTabHelp.shared.SPOKEN)
        .popover(isPresented: $open, arrowEdge: .bottom) {
            VStack(alignment: .leading, spacing: MekaSpace.xs) {
                Text(CalendarTabHelp.shared.TITLE).font(MekaType.cardTitle).foregroundStyle(palette.textPrimary)
                ForEach(Array(CalendarTabHelp.shared.LINES.enumerated()), id: \.offset) { _, l in
                    Text(l).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                }
                // Week 10 A9 slice 7 (g09 5): Done in the strong ink, not a filled default button beside the now mark.
                HStack {
                    Spacer()
                    Button(MoneyTabs.shared.INFO_DONE) { open = false }
                        .keyboardShortcut(.defaultAction)
                        .buttonStyle(MekaPressStyle()).font(MekaType.captionStrong)
                        .foregroundStyle(CalendarGold.shared.INFO_CLOSE_IS_GOLD ? palette.accent : palette.textPrimary)
                }
            }
            .padding(MekaSpace.m)
            .frame(width: 340)
        }
    }
}

/// Found and fixing week 9, A8 (g07 9): the Calendar section with no calendar behind it said "Nothing in your calendars
/// for the next 30 days" with no way in; one card says so and Connect a calendar opens Calendars, as on the Fold.
struct NoCalendarCard: View {
    @Environment(CoreModel.self) private var model
    let palette: MekaPalette

    /// The nightly Mac check 2026-12-22 (ci run 51173572741): LifeEmptyCard's line is fixed to its full height, and
    /// here it sits in the window's own (unscrolled) column, so the window's minimum size was measured with the line at
    /// its narrowest, one word a line: showing the Calendar made the window grow past the screen's top and the
    /// sidebar's rows could no longer be clicked. The same card, its line allowed three lines and never fixed, keeps
    /// the window's size as it was.
    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(CalendarNoneRules.shared.LINE).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                .lineLimit(3)
            Button(CalendarNoneRules.shared.CONNECT) {
                MekaHaptics.tick()
                model.showCalendars = true
            }
            .buttonStyle(.borderedProminent)
            .tint(palette.accent)
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
    }
}
