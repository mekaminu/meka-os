@preconcurrency import MekaKit
import SwiftUI

/// Today's timeline (calendar redesign, slice 1), matching android/.../today/TimelineViews.kt: events and planned tasks
/// in one list with a now line and free gaps. Events are context, so their titles use the regular body weight.
/// Motion: rows glide as the day moves on; the now line's dot breathes; "3 earlier" unfolds in place.
/// Reduce Motion: cross-fades only and a steady dot.
enum TimelineMetrics {
    static let timeColumn: CGFloat = 96
    /// The Today rebuild, slice 2d-2d (the Fold's point (e)): inside Today's Schedule card the rows take the card's narrow
    /// time column (core ScheduleCardRules.TIME_DP) and show a range's start only; elsewhere (Calendar) they keep 96 pt.
    static func column(card: Bool) -> CGFloat { card ? CGFloat(ScheduleCardRules.shared.TIME_DP) : timeColumn }
    static func shown(_ time: String, card: Bool) -> String { card ? ScheduleCardRules.shared.time(t: time) : time }
    /// The Schedule card's side inset (the mockup's 14 px).
    static let cardInset: CGFloat = 14
}

/// True inside Today's Schedule card (set by the card, read by its rows).
private struct ScheduleCardKey: EnvironmentKey { static let defaultValue = false }
extension EnvironmentValues {
    var scheduleCard: Bool {
        get { self[ScheduleCardKey.self] }
        set { self[ScheduleCardKey.self] = newValue }
    }
}

/// Today's inks (core TodayInkRules, the Today rebuild's point (i)): gold only for taps and the now mark; what's on now a
/// step-brighter grey; a line wanting a look (late, carried, a clash) amber; the rest the quiet grey.
extension TodayInk {
    func color(_ p: MekaPalette) -> Color {
        switch self {
        case .tap, .nowMark: p.accent
        case .live: p.textSecondary
        case .attention: p.calendar3
        default: p.textTertiary
        }
    }
}

/// Today's Schedule as the mockup's one compact card (core ScheduleCardRules): the surface fill with rounded corners,
/// the 14 pt inset and a hairline between rows (drawn by the card, so rows still glide in and out on their own).
struct ScheduleCard<Content: View>: View {
    let palette: MekaPalette
    @ViewBuilder let content: () -> Content

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Group(subviews: content()) { rows in
                ForEach(Array(rows.enumerated()), id: \.element.id) { i, row in
                    if i > 0 { Rectangle().fill(palette.hairline).frame(height: 1) }
                    row
                }
            }
        }
        .padding(.horizontal, TimelineMetrics.cardInset - MekaSpace.xs)
        .padding(.vertical, MekaSpace.xxs)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surface))
        // The card's corners clip its rows (Today regression 3): nothing pokes out of it.
        .clipShape(RoundedRectangle(cornerRadius: MekaRadius.m))
        // Walk-through 2026-11-22, A22: the surface on Light's off-white page gets the cards' 1 pt edge (none in Dark).
        .lightCardEdge(palette)
        .environment(\.scheduleCard, true)
    }
}

/// The Schedule card's 2 pt edge colours (core ScheduleCardRules.edgeInk).
extension ScheduleEdgeInk {
    func color(_ p: MekaPalette) -> Color {
        switch self {
        case .calendar: p.calendarTone(1)
        case .fixture: p.calendarTone(0)
        case .task: p.calendarTone(2)
        case .now: p.accent
        default: p.hairline
        }
    }
}

/// Today regression 3 (Meka 2026-11-11: "don't like the oval outline and also the black box"): the one mark every
/// Schedule card row wears, a 2 pt coloured edge between the time and the title, as tall as the row's words. Outside the
/// card nothing is drawn. Drawn on the words' leading side, so it is exactly as tall as they are.
struct ScheduleEdge: ViewModifier {
    @Environment(\.scheduleCard) private var card
    let ink: ScheduleEdgeInk?
    let palette: MekaPalette

    @ViewBuilder
    func body(content: Content) -> some View {
        if card, let ink {
            let w = CGFloat(ScheduleCardRules.shared.EDGE_DP)
            content
                .padding(.leading, w + MekaSpace.xs)
                .overlay(alignment: .leading) {
                    Rectangle().fill(ink.color(palette)).frame(width: w).padding(.vertical, MekaSpace.xxs)
                }
        } else {
            content
        }
    }
}

extension View {
    func scheduleEdge(_ ink: ScheduleEdgeInk?, palette: MekaPalette) -> some View { modifier(ScheduleEdge(ink: ink, palette: palette)) }
}

/// Work and the commute inside the Schedule card: one dim line on the card's own surface (time, the quiet edge, gold
/// while on, "Work · Now · until 17:30"). No band, no outline, no clicks.
struct ScheduleBackgroundRow: View {
    let row: TimelineRow
    let palette: MekaPalette

    var body: some View {
        let rules = ScheduleCardRules.shared
        let detail = row.detail.map { row.kind == .commute ? CommuteRules.shared.shown(line: $0) : $0 }
        HStack(spacing: 0) {
            Text(TimelineMetrics.shown(row.time, card: true)).font(MekaType.itemMeta).monospacedDigit()
                .foregroundStyle(palette.textTertiary).lineLimit(1)
                .frame(width: TimelineMetrics.column(card: true), alignment: .leading)
            Text(rules.backgroundLine(title: row.title, detail: detail)).font(MekaType.caption)
                .foregroundStyle(row.running ? palette.textSecondary : palette.textTertiary)
                .lineLimit(1).truncationMode(.tail)
                .scheduleEdge(rules.edgeInk(kind: row.kind, running: row.running, fixture: false), palette: palette)
            Spacer(minLength: 0)
        }
        .padding(.vertical, MekaSpace.xs)
        .padding(.horizontal, MekaSpace.xs)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel([row.title, row.time, row.detail].compactMap { $0 }.joined(separator: ", "))
        .accessibilityIdentifier("schedule-background-row")
    }
}

/// Clicking an event (a row, an all-day chip, Up next's event line) opens its detail sheet (calendar redesign, slice 3).
struct OpensEvent: ViewModifier {
    @Environment(CoreModel.self) private var model
    let event: CalendarEvent?

    @ViewBuilder
    func body(content: Content) -> some View {
        if let e = event {
            content
                .contentShape(Rectangle())
                .onTapGesture { model.openEvent = e }
                .accessibilityAddTraits(.isButton)
                .accessibilityHint("Shows the event's details")
        } else {
            content
        }
    }
}

extension View {
    func opensEvent(_ event: CalendarEvent?) -> some View { modifier(OpensEvent(event: event)) }
}

/// Calendar actions on an event row (matching the Fold's swipes): Prep task (+) and Hide from my day (an eye, struck
/// through), in the row's context menu and as small buttons that pop in (the approve spring, from the swipe icon's
/// starting size) while the pointer is over it (the row lifts 2 pt). MEKA-only: the real calendar is untouched.
/// Reduce Motion: no lift, the buttons fade.
struct EventActionsModifier: ViewModifier {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @Environment(\.openURL) private var openURL
    let event: CalendarEvent?
    let palette: MekaPalette
    @State private var hovering = false

    @ViewBuilder
    func body(content: Content) -> some View {
        if let e = event {
            content
                .overlay(alignment: .trailing) {
                    if hovering {
                        HStack(spacing: MekaSpace.xs) {
                            Button { model.addPrepTask(e) } label: { Label("Prep task", systemImage: "plus") }
                            Button { model.hideEvent(e.id) } label: { Label("Hide", systemImage: "eye.slash") }
                                .help("Hide from my day (Navilife only; your calendar is unchanged)")
                        }
                        .labelStyle(.titleAndIcon)
                        .buttonStyle(.borderless)
                        .font(MekaType.caption)
                        .foregroundStyle(palette.accent)
                        .padding(.horizontal, MekaSpace.xs)
                        .padding(.vertical, MekaSpace.xxs)
                        .background(palette.surfaceRaised, in: Capsule())
                        .padding(.trailing, MekaSpace.xs)
                        // The swipe actions' pop (catalogue "Swipe actions"): the pill springs in from the icons'
                        // starting size. Reduce Motion: it fades.
                        .transition(reduceMotion ? .opacity : .scale(scale: MotionMath.swipeIconFrom, anchor: .trailing).combined(with: .opacity))
                    }
                }
                .offset(y: hovering && !reduceMotion ? -2 : 0)
                .onHover { h in
                    withAnimation(h ? MekaMotion.approve(reduced: reduceMotion) : MekaMotion.appear(reduced: reduceMotion)) { hovering = h }
                }
                .contextMenu {
                    reminderMenus(e)
                    Button("Prep task") { model.addPrepTask(e) }
                    Button("Hide from my day") { model.hideEvent(e.id) }
                    Divider()
                    Button("Details…") { model.openEvent = e }
                    // The real event in Google Calendar / Outlook on the web, to change it there (MEKA stays read-only).
                    if let link = EventDetails.shared.openLink(e: e), let url = URL(string: link.url), url.scheme == "https" {
                        Button(link.label) { openURL(url) }
                    }
                }
                .accessibilityAction(named: "Prep task") { model.addPrepTask(e) }
                .accessibilityAction(named: "Hide from my day") { model.hideEvent(e.id) }
        } else {
            content
        }
    }

    /// Remind me and Leave by (when the event has a place): only times still ahead; the one set is ticked, with Off.
    @ViewBuilder
    private func reminderMenus(_ e: CalendarEvent) -> some View {
        let remind = model.eventReminder(e.id)
        let travel = model.eventTravel(e.id)
        let remindChoices = model.remindChoices(e)
        let travelChoices = model.travelChoices(e)
        if !remindChoices.isEmpty || remind != 0 {
            Menu("Remind me") {
                ForEach(remindChoices, id: \.self) { m in
                    Toggle(ReminderRules.shared.choiceLabel(minutes: m), isOn: Binding(
                        get: { m == remind },
                        set: { on in model.setEventReminder(e.id, on ? m : 0) }
                    ))
                }
                if remind != 0 {
                    Divider()
                    Button("Off") { model.setEventReminder(e.id, 0) }
                }
            }
        }
        if !travelChoices.isEmpty || travel != 0 {
            Menu("Leave by") {
                ForEach(travelChoices, id: \.self) { m in
                    Toggle(ReminderRules.shared.travelLabel(minutes: m), isOn: Binding(
                        get: { m == travel },
                        set: { on in model.setEventLeaveBy(e.id, on ? m : 0) }
                    ))
                }
                if travel != 0 {
                    Divider()
                    Button("Off") { model.setEventLeaveBy(e.id, 0) }
                }
            }
        }
        if !remindChoices.isEmpty || remind != 0 || !travelChoices.isEmpty || travel != 0 { Divider() }
    }
}

extension View {
    func eventActions(_ event: CalendarEvent?, palette: MekaPalette) -> some View {
        modifier(EventActionsModifier(event: event, palette: palette))
    }
}

/// The calendar-action undo bar: rises from the bottom with the message and Undo; goes after 5 seconds.
/// Found and fixing week 5, A12: over a page ([backdrop]) it sits on the page's colour, solid round the bar down to the
/// window's foot ([bottomInset] included) and fading in above it (core UndoBarRules), so a row cut under it dissolves.
struct EventUndoBar: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    var backdrop = false
    var bottomInset: CGFloat = 0
    /// Whether Undo is gold, from the page's rule (week 9 A15: the Day list's `UNDO_IS_GOLD`); other pages keep it gold.
    var gold = true

    var body: some View {
        ZStack {
            if let offer = model.eventUndo {
                HStack(spacing: MekaSpace.m) {
                    Text(offer.message).font(MekaType.itemMeta).foregroundStyle(palette.textPrimary)
                    if offer.action != nil {
                        Button(offer.label) { model.undoEventAction() }
                            .buttonStyle(.borderless)
                            .foregroundStyle(gold ? palette.accent : palette.textPrimary)
                    }
                }
                .padding(.horizontal, MekaSpace.l)
                .padding(.vertical, MekaSpace.xs)
                .background(palette.surfaceRaised, in: Capsule())
                .shadow(color: .black.opacity(0.15), radius: 8, y: 2)
                .padding(.bottom, MekaSpace.l)
                .padding(.bottom, bottomInset)
                .frame(maxWidth: backdrop ? .infinity : nil)
                .padding(.top, backdrop ? CGFloat(UndoBarRules.shared.BACKDROP_FADE_DP) + MekaSpace.m : 0)
                .background {
                    if backdrop {
                        VStack(spacing: 0) {
                            LinearGradient(colors: [palette.background.opacity(0), palette.background], startPoint: .top, endPoint: .bottom)
                                .frame(height: CGFloat(UndoBarRules.shared.BACKDROP_FADE_DP))
                            palette.background
                        }
                        .allowsHitTesting(false)
                    }
                }
                .id(offer.id)
                .transition(reduceMotion ? .opacity : .move(edge: .bottom).combined(with: .opacity))
            }
        }
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.eventUndo)
    }
}

/// An event: time on the left, title and where/which calendar under it. A running one is marked "Now".
struct TimelineEventRow: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.scheduleCard) private var card
    let row: TimelineRow
    let past: Bool
    let palette: MekaPalette

    var body: some View {
        // Mac presentation pass, item 7: "Theo or Finn?" read as a glitch inline; a club session nobody is set for shows
        // a small "Whose is it? ›" chip (a menu of the children) and the place on its own line.
        let club = ClubChildRules.shared
        let asking = !past && row.event != nil && club.asking(detail: row.detail)
        let detail = asking ? club.withoutAsk(detail: row.detail) : row.detail
        HStack(alignment: .firstTextBaseline, spacing: 0) {
            Text(TimelineMetrics.shown(row.time, card: card)).font(MekaType.itemMeta).monospacedDigit()
                .foregroundStyle(past ? palette.textTertiary : palette.textSecondary)
                .lineLimit(card ? 1 : nil)
                .frame(width: TimelineMetrics.column(card: card), alignment: .leading)
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                Text(row.title).font(MekaType.eventTitle).foregroundStyle(past ? palette.textTertiary : palette.textPrimary)
                if asking, let event = row.event {
                    Menu {
                        ForEach(club.NAMES, id: \.self) { name in
                            Button(name) { model.setClubChild(event, name) }
                        }
                    } label: {
                        Text(club.WHOSE).font(MekaType.captionStrong).foregroundStyle(palette.accent)
                            .padding(.horizontal, MekaSpace.xs).padding(.vertical, MekaSpace.xxs)
                            .background(palette.surfaceRaised, in: Capsule())
                    }
                    .menuStyle(.button)
                    .buttonStyle(.plain)
                    .menuIndicator(.hidden)
                    .fixedSize()
                    .help("Choose whose session this is; every one in the series follows")
                }
                // In Today's Schedule card the time column shows the start only, so the end leads the line ("until 10:00").
                let until = card ? ScheduleCardRules.shared.until(t: row.time) : nil
                let line = [row.running ? "Now" : nil, until, detail].compactMap { $0 }.joined(separator: " · ")
                if !line.isEmpty {
                    Text(line).font(MekaType.caption).foregroundStyle(TodayInkRules.shared.detail(running: row.running).color(palette))
                }
                // During work (Fold review 2026-10-12, bug 4): "Clashes with work · who's taking Theo?" in amber (gold is for clicks).
                // Week 9 A13 (g09 7): wraps at its dot and drops it, never "… the commute / · home about 18:50".
                if let clash = row.clash {
                    DotListText(text: clash, style: .caption).foregroundStyle(TodayInkRules.shared.clash(past: past).color(palette))
                }
            }
            .scheduleEdge(ScheduleCardRules.shared.edgeInk(kind: .event, running: row.running, fixture: row.event?.isFixture == true), palette: palette)
            Spacer()
        }
        .padding(.vertical, MekaSpace.xs)
        .padding(.horizontal, MekaSpace.xs)
        .opensEvent(row.event)
    }
}

/// A booked session (the Gym): time on the left, "Gym · Push" in the body weight like a task row (Fold review
/// 2026-10-08: only Up next's title is bold), "Leave by 17:30" under it, or "Now · until 18:45" in the accent colour while it's on. Today's session card above
/// answers it, so the row has no clicks of its own.
struct SessionTimelineRow: View {
    @Environment(\.scheduleCard) private var card
    let row: TimelineRow
    let palette: MekaPalette

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: 0) {
            Text(TimelineMetrics.shown(row.time, card: card)).font(MekaType.itemMeta).monospacedDigit()
                .foregroundStyle(palette.textSecondary)
                .lineLimit(card ? 1 : nil)
                .frame(width: TimelineMetrics.column(card: card), alignment: .leading)
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                Text(row.title).font(MekaType.eventTitle).foregroundStyle(palette.textPrimary)
                if let line = row.detail {
                    Text(line).font(MekaType.caption).foregroundStyle(TodayInkRules.shared.detail(running: row.running).color(palette))
                }
            }
            .scheduleEdge(ScheduleCardRules.shared.edgeInk(kind: .session, running: row.running, fixture: false), palette: palette)
            Spacer()
        }
        .padding(.vertical, MekaSpace.xs)
        .padding(.horizontal, MekaSpace.xs)
        .accessibilityElement(children: .combine)
    }
}

/// A free stretch: "1 h 30 free", quiet.
struct GapRow: View {
    let row: TimelineRow
    let palette: MekaPalette

    var body: some View {
        HStack(spacing: 0) {
            Text(row.time).font(MekaType.itemMeta).monospacedDigit().foregroundStyle(palette.textTertiary)
                .frame(width: TimelineMetrics.timeColumn, alignment: .leading)
            Text(row.title).font(MekaType.caption).foregroundStyle(palette.textTertiary)
            Spacer()
        }
        .padding(.vertical, MekaSpace.xxs)
        .padding(.horizontal, MekaSpace.xs)
    }
}

/// Work hours (Fold review 2026-10-08): a quiet band, not an event. Time on the left, then a hairline-bordered band with a
/// thin bar and "Work"; while at work the bar is lit and "Now · until 17:30" sits beside it in the accent colour. No
/// clicks. It glides with the other rows and leaves once work is over; reduced motion cross-fades.
struct WorkTimelineRow: View {
    @Environment(\.scheduleCard) private var card
    let row: TimelineRow
    let palette: MekaPalette

    var body: some View {
        if card { ScheduleBackgroundRow(row: row, palette: palette) } else { band }
    }

    private var band: some View {
        HStack(spacing: 0) {
            Text(TimelineMetrics.shown(row.time, card: card)).font(MekaType.itemMeta).monospacedDigit().foregroundStyle(palette.textTertiary)
                .lineLimit(card ? 1 : nil)
                .frame(width: TimelineMetrics.column(card: card), alignment: .leading)
            WorkBand(title: row.title, detail: row.detail, running: row.running, palette: palette)
            Spacer(minLength: 0)
        }
        .padding(.vertical, MekaSpace.xxs)
        .padding(.horizontal, MekaSpace.xs)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel([row.title, row.time, row.detail].compactMap { $0 }.joined(separator: ", "))
    }
}

/// The commute on an office day (the commute counts everywhere, slice 2): thinner than the work band — no box, a short
/// bar and "Commute" / "Commute home · Home about 18:50" in the caption style; on the way, the bar is lit and "Now · home
/// about 18:50" sits in the accent colour. Not an event: no clicks. It glides and leaves like the work row.
struct CommuteTimelineRow: View {
    @Environment(\.scheduleCard) private var card
    let row: TimelineRow
    let palette: MekaPalette

    /** The title, then " · Home about 18:50" in the accent while on the way. */
    private var line: AttributedString {
        var title = AttributedString(row.title)
        title.foregroundColor = palette.textTertiary
        guard let detail = row.detail else { return title }
        // "about" kept with its time, so a wrap never leaves it alone at a line's end (re-shot, 2026-10-22).
        var rest = AttributedString(" · \(CommuteRules.shared.shown(line: detail))")
        rest.foregroundColor = TodayInkRules.shared.detail(running: row.running).color(palette)
        return title + rest
    }

    var body: some View {
        if card { ScheduleBackgroundRow(row: row, palette: palette) } else { strip }
    }

    private var strip: some View {
        HStack(spacing: 0) {
            Text(TimelineMetrics.shown(row.time, card: card)).font(MekaType.itemMeta).monospacedDigit().foregroundStyle(palette.textTertiary)
                .lineLimit(card ? 1 : nil)
                .frame(width: TimelineMetrics.column(card: card), alignment: .leading)
            HStack(spacing: MekaSpace.xs) {
                RoundedRectangle(cornerRadius: 1).fill(row.running ? TodayInk.nowMark.color(palette) : palette.hairline).frame(width: 2, height: 10)
                // One text, so "Commute home · Home about 18:50" wraps in a narrow window instead of cutting its second
                // half (the quality gate's Today shots on the Fold, 2026-10-22).
                Text(line).font(MekaType.caption).fixedSize(horizontal: false, vertical: true)
            }
            .padding(.horizontal, MekaSpace.xs)
            Spacer(minLength: 0)
        }
        .padding(.vertical, MekaSpace.xxs)
        .padding(.horizontal, MekaSpace.xs)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel([row.title, row.time, row.detail].compactMap { $0 }.joined(separator: ", "))
    }
}

/// The work band itself; the Calendar tab uses it for "Work 09:00–17:30" on each work day.
struct WorkBand: View {
    let title: String
    let detail: String?
    let running: Bool
    let palette: MekaPalette

    var body: some View {
        HStack(spacing: MekaSpace.xs) {
            RoundedRectangle(cornerRadius: 1).fill(TodayInkRules.shared.bar(running: running).color(palette)).frame(width: 2, height: 12)
            HStack(spacing: 0) {
                Text(title).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                if let detail {
                    Text(" · \(detail)").font(MekaType.caption).foregroundStyle(TodayInkRules.shared.detail(running: running).color(palette))
                }
            }
        }
        .padding(.horizontal, MekaSpace.xs)
        .padding(.vertical, MekaSpace.xxs)
        // Full width, as on the Fold (Meka's 10:48 screenshots: the Calendar's work line was a short pill).
        .frame(maxWidth: .infinity, alignment: .leading)
        .overlay(RoundedRectangle(cornerRadius: MekaRadius.s).strokeBorder(palette.hairline, lineWidth: 1))
    }
}

/// The now line: a breathing accent dot, the time, and a hairline across. When the free stretch starts now, its words
/// sit on the line ("07:57 ● 1 h free until Work", Fold review 2026-10-08) and cross-fade as they change.
struct NowLine: View {
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @Environment(\.scheduleCard) private var card
    let row: TimelineRow
    let palette: MekaPalette
    @State private var dim = false

    var body: some View {
        HStack(spacing: 0) {
            Text(row.time).font(MekaType.caption).monospacedDigit().foregroundStyle(palette.accent)
                .lineLimit(1)
                .frame(width: TimelineMetrics.column(card: card), alignment: .leading)
            Circle().fill(palette.accent).frame(width: 8, height: 8)
                .opacity(reduceMotion ? 1 : (dim ? 0.45 : 1))
            if let free = row.detail {
                // Found and fixing week 10, A7 (g11 8): a wrapped line takes its last two words down together.
                Text(LoneWordGlue.shared.kept(line: free)).font(MekaType.caption).foregroundStyle(TodayInkRules.shared.nowWords.color(palette)).lineLimit(2).truncationMode(.tail).layoutPriority(1)
                    .padding(.horizontal, MekaSpace.xs)
                    .id(free)
                    .transition(.opacity)
            }
            Rectangle().fill(palette.accent.opacity(0.5)).frame(height: 1)
        }
        .animation(MekaMotion.appear(reduced: reduceMotion), value: row.detail)
        .padding(.vertical, MekaSpace.xxs)
        .padding(.horizontal, MekaSpace.xs)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(["Now, \(row.time)", row.detail].compactMap { $0 }.joined(separator: ", "))
        .onAppear {
            guard !reduceMotion else { return }
            withAnimation(.easeInOut(duration: 1.4).repeatForever(autoreverses: true)) { dim = true }
        }
    }
}

/// The "All day" group's label, once above its rows (all-day polish, Meka 2026-10-07 22:37): "All day", or
/// "All day · Timestripe" when every entry shares a calendar.
struct AllDayLabel: View {
    let label: String
    let palette: MekaPalette

    var body: some View {
        Text(label).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary)
            .padding(.top, MekaSpace.xxs)
            .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// One row of Today's "All day" group (matching the Fold's AllDayRow): the title in the regular event weight, aligned
/// under the group's label in the timeline's title column, with its calendar under it only when calendars are mixed;
/// clicking opens the detail. Right-click: Make it a task · Hide <calendar> from Today · Details. An entry that reads
/// like a to-do also shows a small, quiet "Make it a task".
struct AllDayRow: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.scheduleCard) private var card
    let item: AllDayItem
    let palette: MekaPalette
    /// In Today's Schedule card: "All day" in the time column of the first all-day row (core ScheduleCardRules.allDayTime).
    var timeLabel: String? = nil

    var body: some View {
        let hideLabel = "Hide \(item.calendarLabel) from Today"
        HStack(alignment: .firstTextBaseline, spacing: 0) {
            Text(timeLabel ?? "").font(MekaType.itemMeta).foregroundStyle(palette.textTertiary)
                .lineLimit(1)
                .frame(width: TimelineMetrics.column(card: card), alignment: .leading)
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                Text(item.event.title).font(MekaType.eventTitle).foregroundStyle(palette.textPrimary)
                if let line = item.line {
                    Text(line).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .opensEvent(item.event)
            if item.todo {
                Button("Make it a task") { model.makeAllDayTask(item.event) }
                    .buttonStyle(MekaPressStyle())
                    .font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    .padding(.horizontal, MekaSpace.xs).padding(.vertical, MekaSpace.xxs)
                    // In Today's Schedule card the words alone (Meka 2026-11-11: "don't like the oval outline").
                    .overlay(Capsule().strokeBorder(card ? Color.clear : palette.hairline, lineWidth: 1))
                    .help("Adds it to Today as a task and takes the entry off your day (your calendar is unchanged)")
            }
        }
        .padding(.vertical, MekaSpace.xs)
        .contextMenu {
            Button("Make it a task") { model.makeAllDayTask(item.event) }
            Button(hideLabel) { model.hideCalendarFromToday(key: item.calendarKey, label: item.calendarLabel) }
            Divider()
            Button("Details…") { model.openEvent = item.event }
        }
        .accessibilityAction(named: "Make it a task") { model.makeAllDayTask(item.event) }
        .accessibilityAction(named: hideLabel) { model.hideCalendarFromToday(key: item.calendarKey, label: item.calendarLabel) }
    }
}

/// "+2 more" under the all-day rows: unfolds the rest with a spring.
struct AllDayMore: View {
    @Environment(\.scheduleCard) private var card
    let label: String
    @Binding var open: Bool
    let palette: MekaPalette

    var body: some View {
        Button { open = true } label: {
            Text(label).font(MekaType.caption).foregroundStyle(palette.accent)
                .padding(.leading, TimelineMetrics.column(card: card))
                .padding(.vertical, MekaSpace.xxs)
                .contentShape(Rectangle())
        }
        .buttonStyle(MekaPressStyle())
    }
}

/// "3 earlier ›": unfolds the events that have finished.
struct EarlierToggle: View {
    @Environment(\.scheduleCard) private var card
    let label: String
    @Binding var open: Bool
    let palette: MekaPalette

    var body: some View {
        Button { open.toggle() } label: {
            HStack(spacing: MekaSpace.xxs) {
                Text(label)
                Image(systemName: "chevron.right").font(.system(size: 9, weight: .semibold)) // type: ok (an icon size: the disclosure chevron sits small beside its caption)
                    .rotationEffect(.degrees(open ? 90 : 0))
            }
            .font(MekaType.caption).foregroundStyle(palette.textTertiary)
            .padding(.leading, TimelineMetrics.column(card: card) + MekaSpace.xs)
            .padding(.vertical, MekaSpace.xxs)
            .contentShape(Rectangle())
        }
        .buttonStyle(MekaPressStyle())
    }
}

/// Up next's event line: "Call with Tunde in 25 min" with its time and place.
struct NextEventCard: View {
    let next: UpNextEvent
    let palette: MekaPalette
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        HStack(spacing: MekaSpace.m) {
            Circle().fill(palette.accent).frame(width: 8, height: 8)
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                Text(next.line).font(MekaType.body).foregroundStyle(palette.textPrimary)
                Text(next.detail).font(MekaType.caption).foregroundStyle(palette.textTertiary)
            }
            Spacer()
        }
        .padding(MekaSpace.l)
        .background(RoundedRectangle(cornerRadius: MekaRadius.l).fill(palette.todayCardFill(.nextEvent, dark: scheme == .dark)))
        .lightCardEdge(palette, radius: MekaRadius.l)
        .opensEvent(next.event)
    }
}
