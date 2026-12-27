@preconcurrency import MekaKit
import SwiftUI

/// Ask → Daily → Obi is working on, on the Mac (Ada plans with you, part 3 slices 1 and 4), like the Fold's
/// WorkingOnPane: first ERRANDS YOU ASKED FOR (Ask Obi for an errand in a popover, each errand a card with its status,
/// what he did and needs, what he said, the draft with Copy, Answer (a popover) or Carry on after the cap, and Stop), then the standing errands: what needs him first, each card with WHAT I DID and, when there is one, WHAT I NEED FROM YOU (in the strong ink) and the
/// button to the screen that holds it; then STANDING ERRANDS, one card with a row per errand and its Turn off / Turn on (synced with the Fold). The words
/// are the core's `WorkingOnRules.view`. Only Strings and Bools cross to the core.
///
/// Found and fixing, week 8, A15: one button is gold, the first thing that waits for him (`WorkingOnGold.lead`), the
/// rest is in the page's ink; the page's help is behind the title's ⓘ, not three paragraphs on it.
///
/// Motion: the sheet scale-fades (system); the ⓘ's words unfold on the expand spring; cards and switches stagger in; a switch presses in with a tick haptic and
/// the list re-flows on the expand spring as a card comes or goes. Reduce Motion: cross-fades.
struct WorkingOnSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var scheme
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @Environment(CoreModel.self) private var model
    let palette: MekaPalette
    @State private var view: WorkingOnView?
    @State private var infoOpen = false
    /// Part 3 slice 4: the ask popover and its field, and the last line (on it, copied, stopped).
    @State private var asking = false
    @State private var askText = ""
    @State private var said: String?
    /// Part 3 slice 5: the errand whose question he is answering (its popover is open), and the answer field.
    @State private var answering: String?
    @State private var answerText = ""
    /// Obi on calls, slice 2a: the call card being edited (its popover is open), its three fields, and the line under CALLS FOR YOU.
    @State private var editingCall: String?
    @State private var callBusiness = ""
    @State private var callNumber = ""
    @State private var callNote = ""
    @State private var callSaid: String?
    /// Slice 3: the call whose words are open in Read the call (a popover).
    @State private var readingCall: String?

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            LifePageHeader(title: WorkingOnRules.shared.TITLE, info: WorkingOnRules.shared.HELP, palette: palette,
                           infoOpen: $infoOpen, showsAdd: false) {}
                .staggeredAppear(0)
            if let v = view {
                Text(LoneWordGlue.shared.kept(line: v.summary)).font(MekaType.body)
                    .foregroundStyle(v.needCount > 0 ? palette.textPrimary : palette.textSecondary)
                    .fixedSize(horizontal: false, vertical: true)
                    .contentTransition(.opacity)
                    .animation(MekaMotion.appear(reduced: reduceMotion), value: v.summary)
                    .staggeredAppear(0)
                ScrollView {
                    VStack(alignment: .leading, spacing: MekaSpace.xs) {
                        jobsSection(v)
                        callsSection(v)
                        if !v.cards.isEmpty {
                            label(WorkingOnRules.shared.WATCHING).padding(.top, MekaSpace.m)
                                .accessibilityAddTraits(.isHeader)
                        }
                        ForEach(Array(v.cards.enumerated()), id: \.element.errand.code) { i, c in
                            card(c).staggeredAppear(v.jobs.count + i + 2)
                                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
                        }
                        // Found and fixing, week 9, A4 (g12 4): only the errands with no card above, so none is named
                        // twice; a card carries its own Turn off.
                        let listed = v.listed
                        if !listed.isEmpty {
                            Text(WorkingOnRules.shared.SWITCHES.uppercased()).font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
                                .foregroundStyle(palette.textTertiary)
                                .padding(.top, MekaSpace.m)
                                .accessibilityAddTraits(.isHeader)
                            // Walk-through 2026-12-01 A18 (g5c 7): the standing errands are rows in one card, each with its
                            // Turn off / Turn on at the right, not a title, a sentence and a button bare on the sheet.
                            VStack(alignment: .leading, spacing: 0) {
                                ForEach(Array(listed.enumerated()), id: \.element.errand.code) { i, s in
                                    if i > 0 { Rectangle().fill(palette.hairline).frame(height: 1) }
                                    switchRow(s)
                                }
                            }
                            .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
                            .lightCardEdge(palette)
                            .accessibilityElement(children: .contain)
                            .staggeredAppear(v.jobs.count + v.cards.count + 3)
                        }
                    }
                    .animation(MekaMotion.expand(reduced: reduceMotion), value: v.cards.count)
                    .animation(MekaMotion.expand(reduced: reduceMotion), value: v.jobs.count)
                    .animation(MekaMotion.expand(reduced: reduceMotion), value: v.calls.count)
                }
                .scrollIndicators(.never)
                .frame(maxHeight: 520)
            }
            HStack {
                Spacer()
                Button("Done") { dismiss() }.keyboardShortcut(.defaultAction)
            }
            .padding(.top, MekaSpace.m)
        }
        .padding(MekaSpace.l)
        .frame(width: 480)
        .background(palette.surface)
        .task {
            // The server works an errand a step a minute and sync brings each in: read again while the sheet is open.
            while !Task.isCancelled {
                if let next = await model.workingOnView() { view = next }
                // Every two seconds while Obi is on a call, so the live words keep up.
                let live = view?.calls.contains { $0.live } ?? false
                try? await Task.sleep(for: .milliseconds(live ? Int(BookingLiveRules.shared.LIVE_REFRESH_MS) : 15_000))
            }
        }
    }

    // MARK: Part 3 slice 4: the errands he asked for

    @ViewBuilder
    private func jobsSection(_ v: WorkingOnView) -> some View {
        label(ObiJobRules.shared.TITLE).padding(.top, MekaSpace.xs)
            .accessibilityAddTraits(.isHeader)
        HStack {
            leadPill(ObiJobRules.shared.ASK_ROW, gold: lead == WorkingOnGold.shared.ASK, quiet: palette.surfaceRaised) {
                said = nil
                asking = true
            }
            .popover(isPresented: $asking, arrowEdge: .bottom) { askPanel() }
            Spacer()
        }
        if let said {
            Text(LoneWordGlue.shared.kept(line: said)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
                .transition(.opacity)
        }
        if v.showsNothingAsked {
            // Walk-through 2026-12-20 A11 (g12 6): the empty list is one raised card, "Nothing asked yet" over its try line
            // (ObiJobRules.EMPTY_IN_CARD), not loose captions under the ask pill. Week 10 A3 (g14 1): never while a call
            // card he asked for is held or finished below.
            LifeEmptyNote(line: ObiJobRules.shared.EMPTY_LINE, how: ObiJobRules.shared.EMPTY_HOW, palette: palette)
        }
        ForEach(Array(v.jobs.enumerated()), id: \.element.id) { i, j in
            jobCard(j).staggeredAppear(i + 1)
                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
        }
    }

    private func jobCard(_ j: ObiJobRow) -> some View {
        let id = j.id
        let hasDraft = j.draft != nil
        let draft = j.draftShown
        let need = j.need ?? ""
        let canAnswer = j.canAnswer
        let canCarryOn = j.canCarryOn
        let canCopy = j.canCopy
        // Week 6's walk-through (A13): when what Obi needs is for him to send the draft, Copy is the gold button and
        // Answer ("or tell me what to change") the quiet one after it.
        let copyLeads = j.copyLeads && canCopy && draft != nil
        return VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            // Found and fixing week 8, A7, as the Fold: laid for its width, so a hold never leaves the first word alone.
            EasedText(text: j.title, font: MekaType.itemTitle, baseSize: 15).foregroundStyle(palette.textPrimary)
                .accessibilityAddTraits(.isHeader)
            Text(LoneWordGlue.shared.kept(line: j.status)).font(MekaType.caption)
                .foregroundStyle(j.needsYou ? palette.textPrimary : palette.textSecondary)
            label(WorkingOnRules.shared.DID).padding(.top, MekaSpace.xs)
            Text(LoneWordGlue.shared.kept(line: j.did)).font(MekaType.body).foregroundStyle(palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
            if let need = j.need {
                label(WorkingOnRules.shared.NEED).padding(.top, MekaSpace.xs)
                // Walk-through 2026-11-22, A22: "Home insurance renews Thu 5 Nov / keep it, or look around first?"
                DotListText(text: need, style: .body, glue: { LoneWordGlue.shared.kept(line: $0) })
                    .foregroundStyle(palette.textPrimary)
            }
            if let youSaid = j.youSaid {
                label(ObiJobRules.shared.YOU_SAID).padding(.top, MekaSpace.xs)
                Text(LoneWordGlue.shared.kept(line: youSaid)).font(MekaType.body).foregroundStyle(palette.textSecondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            if hasDraft {
                label(ObiJobRules.shared.DRAFT_LABEL).padding(.top, MekaSpace.xs)
                // Week 3's walk-through (A24): a draft his answer hasn't reached yet has no Copy; week 5's (A10): nor
                // are its old words shown, only the line saying the new draft is coming.
                if let draft {
                    Text(draft).font(MekaType.body).foregroundStyle(palette.textPrimary)
                        .textSelection(.enabled)
                        .fixedSize(horizontal: false, vertical: true)
                        .padding(MekaSpace.xs)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(palette.surface, in: RoundedRectangle(cornerRadius: MekaRadius.s))
                }
                Text(LoneWordGlue.shared.kept(line: j.draftFoot)).font(MekaType.caption)
                    .foregroundStyle(canCopy ? palette.textTertiary : palette.textSecondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            // Week 3's walk-through (A19): a card's buttons start under its words, like the call card's Play.
            HStack(spacing: MekaSpace.xs) {
                if copyLeads, let draft {
                    leadPill(ObiJobRules.shared.COPY, card: id) { copy(draft) }
                        .accessibilityLabel("\(ObiJobRules.shared.COPY) the draft: \(j.title)")
                }
                if canCarryOn {
                    leadPill(ObiJobRules.shared.CARRY_ON, card: id) { carryOn(id) }
                        .accessibilityLabel("\(ObiJobRules.shared.CARRY_ON): \(j.title)")
                } else if canAnswer {
                    leadPill(ObiJobRules.shared.ANSWER, card: id) {
                        said = nil
                        answerText = ""
                        answering = id
                    }
                    .accessibilityLabel("\(ObiJobRules.shared.ANSWER): \(j.title)")
                    .popover(isPresented: Binding(get: { answering == id }, set: { if !$0 { answering = nil } }), arrowEdge: .bottom) {
                        answerPanel(id, need: need)
                    }
                }
                if !copyLeads, let draft, canCopy {
                    pill(ObiJobRules.shared.COPY, ink: palette.textPrimary, fill: palette.surface) { copy(draft) }
                        .accessibilityLabel("\(ObiJobRules.shared.COPY) the draft: \(j.title)")
                }
                if j.canStop {
                    pill(ObiJobRules.shared.STOP, ink: palette.textSecondary, fill: palette.surface) { stop(id) }
                        .accessibilityLabel("\(ObiJobRules.shared.STOP): \(j.title)")
                }
                Spacer(minLength: 0)
            }
            .padding(.top, MekaSpace.xs)
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
        .lightCardEdge(palette)
        .accessibilityElement(children: .contain)
        .accessibilityLabel(j.spoken)
    }

    // MARK: Obi on calls, slice 2a: CALLS FOR YOU

    @ViewBuilder
    private func callsSection(_ v: WorkingOnView) -> some View {
        if !v.calls.isEmpty {
            label(BookingCallRules.shared.TITLE).padding(.top, MekaSpace.m)
                .accessibilityAddTraits(.isHeader)
            if let callSaid {
                Text(LoneWordGlue.shared.kept(line: callSaid)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    .fixedSize(horizontal: false, vertical: true)
                    .transition(.opacity)
            }
            ForEach(Array(v.calls.enumerated()), id: \.element.id) { i, r in
                callCard(r).staggeredAppear(v.jobs.count + i + 2)
                    .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
        }
    }

    /// One call card (mockup Call card): its status and business, then the brief while it waits (slice 2a), the live
    /// view while Obi is on the call, or the result card once it's over (slice 3).
    private func callCard(_ r: BookingCallRow) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            Text(r.status.uppercased()).font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
                .foregroundStyle(r.needsYou ? palette.textPrimary : palette.textTertiary)
                .fixedSize(horizontal: false, vertical: true)
            Text(r.business).font(MekaType.itemTitle).foregroundStyle(palette.textPrimary)
                .accessibilityAddTraits(.isHeader)
            if r.live {
                liveView(r)
            } else if !r.showBrief {
                resultView(r)
            } else {
                briefView(r)
            }
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
        .lightCardEdge(palette)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: r.status)
        .accessibilityElement(children: .contain)
        .accessibilityLabel(r.spoken)
    }

    /// Slice 3: the live view: the business · a clock ticking each second, LIVE WORDS (Obi's name in the strong ink), Hang up.
    @ViewBuilder
    private func liveView(_ r: BookingCallRow) -> some View {
        let id = r.id
        let business = r.business
        let since = r.liveSinceMs
        TimelineView(.periodic(from: .now, by: 1)) { ctx in
            let nowMs = Int64(ctx.date.timeIntervalSince1970 * 1000)
            Text(BookingLiveRules.shared.liveLine(business: business, sinceMs: since, nowMs: nowMs))
                .font(MekaType.caption).foregroundStyle(palette.textSecondary).monospacedDigit()
        }
        label(BookingLiveRules.shared.LIVE_WORDS).padding(.top, MekaSpace.xs)
        if r.liveWords.isEmpty {
            Text(LoneWordGlue.shared.kept(line: BookingLiveRules.shared.WAITING_WORDS)).font(MekaType.caption)
                .foregroundStyle(palette.textTertiary)
        }
        words(r.liveWords)
        if r.canHangUp {
            HStack(spacing: MekaSpace.xs) {
                Spacer()
                // Slice 3c: Listen (his mobile is in About you): his mobile rings, press 1 and he hears both sides, muted.
                if r.canListen {
                    pill(BookingLiveRules.shared.LISTEN, ink: palette.textPrimary, fill: palette.surface) { listen(id) }
                        .accessibilityLabel("\(BookingLiveRules.shared.LISTEN): \(business)")
                }
                // Slice 3b: Take over (his mobile is in About you): Obi puts them through to his mobile, press 1 to take it.
                if r.canTakeOver {
                    pill(BookingLiveRules.shared.TAKE_OVER, ink: palette.textPrimary, fill: palette.surface) { takeOver(id) }
                        .accessibilityLabel("\(BookingLiveRules.shared.TAKE_OVER): \(business)")
                }
                pill(BookingLiveRules.shared.HANG_UP, ink: palette.onAccent, fill: palette.critical) { hangUp(id) }
                    .accessibilityLabel("\(BookingLiveRules.shared.HANG_UP): \(business)")
            }
            .padding(.top, MekaSpace.xs)
        }
    }

    /// The call's lines: who in a small label (Obi in the strong ink), what was said under it; each fades in.
    private func words(_ lines: [BookingWordLine]) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            ForEach(Array(lines.enumerated()), id: \.offset) { _, l in
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text(l.who.uppercased()).font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
                        .foregroundStyle(l.obi ? palette.textPrimary : palette.textTertiary)
                    Text(LoneWordGlue.shared.kept(line: l.text)).font(MekaType.body).foregroundStyle(palette.textPrimary)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .transition(.opacity)
            }
        }
        .animation(MekaMotion.appear(reduced: reduceMotion), value: lines.count)
    }

    /// Slice 3: the result card: how long, WHEN · PEOPLE · NAME, the result, In your calendar with Add, Read the call.
    @ViewBuilder
    private func resultView(_ r: BookingCallRow) -> some View {
        let id = r.id
        if let length = r.lengthOnCard {
            Text(LoneWordGlue.shared.kept(line: length)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
        }
        if !r.resultTiles.isEmpty {
            tileRow(r.resultTiles.map { ($0.label, $0.value) })
                .padding(.top, MekaSpace.xs)
        }
        if let result = r.resultOnCard {
            Text(LoneWordGlue.shared.kept(line: result)).font(MekaType.body).foregroundStyle(palette.textPrimary)
                .fixedSize(horizontal: false, vertical: true)
                .padding(.top, MekaSpace.xs)
        }
        if let line = r.calendarLine {
            HStack(spacing: MekaSpace.xs) {
                Text(LoneWordGlue.shared.kept(line: line)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                Spacer()
                if r.addedToCalendar {
                    Text(BookingLiveRules.shared.ADDED).font(MekaType.caption).foregroundStyle(palette.success)
                } else if r.canAddToCalendar {
                    leadPill(BookingLiveRules.shared.ADD_TO_CALENDAR, card: id) { addToCalendar(id) }
                        .accessibilityLabel("\(BookingLiveRules.shared.ADD_TO_CALENDAR): \(r.business)")
                }
            }
            .padding(MekaSpace.xs)
            .background(palette.surface, in: RoundedRectangle(cornerRadius: MekaRadius.s))
            .padding(.top, MekaSpace.xs)
        }
        // Recordings with both voices, slice 2: the whole call, Obi and them, played from memory.
        if r.canPlay {
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                Text(CallRecordingRules.shared.BOOKING_LABEL.uppercased())
                    .font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking).foregroundStyle(palette.textTertiary)
                VoiceMessagePlayerView(id: id, palette: palette, booking: true,
                                       bookingRow: r.transcriptAtMs.isEmpty ? nil : r, ink: palette.textPrimary)
                Text(LoneWordGlue.shared.kept(line: CallRecordingRules.shared.BOOKING_FOOT))
                    .font(MekaType.caption).foregroundStyle(palette.textTertiary)
            }
            .accessibilityIdentifier("call-recording")
            .padding(.top, MekaSpace.xs)
        }
        if let back = r.calledBackLine {
            Text(LoneWordGlue.shared.kept(line: back)).font(MekaType.caption).foregroundStyle(palette.textPrimary)
                .padding(.top, MekaSpace.xs)
        }
        if let tried = r.triedAgainLine {
            Text(LoneWordGlue.shared.kept(line: tried)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                .padding(.top, MekaSpace.xs)
        }
        if r.canRead || r.canTryAgain {
            HStack(spacing: MekaSpace.xs) {
                Spacer()
                if r.canRead {
                    pill(BookingLiveRules.shared.READ, ink: palette.textPrimary, fill: palette.surface) { readingCall = id }
                        .accessibilityLabel("\(BookingLiveRules.shared.READ): \(r.business)")
                        .popover(isPresented: Binding(get: { readingCall == id }, set: { if !$0 { readingCall = nil } }), arrowEdge: .bottom) {
                            readPanel(r)
                        }
                }
                // Try again: a new card for the same brief, waiting for Call now (nothing rings by itself).
                if r.canTryAgain {
                    leadPill(BookingCallRules.shared.TRY_AGAIN, card: id) { tryAgain(id) }
                        .accessibilityLabel("\(BookingCallRules.shared.TRY_AGAIN): \(r.business)")
                }
            }
            .padding(.top, MekaSpace.xs)
        }
    }

    /// Read the call: the whole call in words and how long it's kept.
    private func readPanel(_ r: BookingCallRow) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(BookingLiveRules.shared.READ_TITLE).font(MekaType.itemTitle).foregroundStyle(palette.textPrimary)
            Text(LoneWordGlue.shared.kept(line: [r.lengthLine ?? r.business, r.result].compactMap { $0 }.joined(separator: " · ")))
                .font(MekaType.caption).foregroundStyle(palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
            ScrollView { words(r.transcript) }
                .scrollIndicators(.never)
                .frame(maxHeight: 360)
            Text(LoneWordGlue.shared.kept(line: BookingLiveRules.shared.READ_FOOT)).font(MekaType.caption)
                .foregroundStyle(palette.textTertiary)
                .fixedSize(horizontal: false, vertical: true)
            HStack {
                Spacer()
                Button(BookingLiveRules.shared.CLOSE) { readingCall = nil }.keyboardShortcut(.defaultAction)
            }
        }
        .padding(MekaSpace.m)
        .frame(width: 380)
    }

    /// The brief while the card waits (slice 2a): number, what, the tiles with − / + under PEOPLE, may say, won't, foot, buttons.
    @ViewBuilder
    private func briefView(_ r: BookingCallRow) -> some View {
        let id = r.id
        let people = Int(r.peopleTile) ?? 1
        let canCall = r.canCall
        Group {
            Text(LoneWordGlue.shared.kept(line: r.numberLine)).font(MekaType.caption)
                .foregroundStyle(r.numberOk ? palette.textSecondary : palette.textTertiary)
            // The number looked up: Obi's find goes on the card only by this click; Call now still comes after.
            if r.canUseFound {
                HStack {
                    leadPill(BookingNumberRules.shared.USE, card: id) { useFound(id) }
                        .accessibilityLabel("\(BookingNumberRules.shared.USE): \(r.business)")
                    Spacer(minLength: 0)
                }
            }
            Text(LoneWordGlue.shared.kept(line: r.what)).font(MekaType.body).foregroundStyle(palette.textSecondary)
            tileRow([
                (BookingCallRules.shared.WHEN, r.whenTile), (BookingCallRules.shared.WINDOW, r.windowTile),
                (BookingCallRules.shared.PEOPLE, r.peopleTile),
            ])
            .padding(.top, MekaSpace.xs)
            // Walk-through A30 (2026-11-15): − / + sit under the PEOPLE tile they change, no "Party size" line repeating it.
            if r.canChangePeople {
                HStack(spacing: MekaSpace.xs) {
                    Spacer()
                    pill("−", ink: palette.textPrimary, fill: palette.surface) { if people > 1 { setPeople(id, people - 1) } }
                        .accessibilityLabel("One fewer person")
                    pill("+", ink: palette.textPrimary, fill: palette.surface) { if people < Int(BookingCallRules.shared.MAX_PEOPLE) { setPeople(id, people + 1) } }
                        .accessibilityLabel("One more person")
                }
            }
            if let note = r.note {
                Text(LoneWordGlue.shared.kept(line: "Ask for: \(note)")).font(MekaType.caption).foregroundStyle(palette.textSecondary)
            }
            label(BookingCallRules.shared.MAY_SAY).padding(.top, MekaSpace.xs)
            ForEach(r.maySay, id: \.self) { s in Text("· \(s)").font(MekaType.caption).foregroundStyle(palette.textSecondary) }
            label(BookingCallRules.shared.WONT).padding(.top, MekaSpace.xs)
            ForEach(r.wont, id: \.self) { s in Text("· \(s)").font(MekaType.caption).foregroundStyle(palette.textSecondary) }
            if let foot = r.foot {
                Text(LoneWordGlue.shared.kept(line: foot)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.top, MekaSpace.xs)
            }
            if let result = r.result {
                Text(LoneWordGlue.shared.kept(line: result)).font(MekaType.body).foregroundStyle(palette.textPrimary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            if let blocked = r.blocked {
                Text(LoneWordGlue.shared.kept(line: blocked)).font(MekaType.caption).foregroundStyle(palette.textPrimary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            HStack(spacing: MekaSpace.xs) {
                Spacer()
                if r.canCancel {
                    pill(BookingCallRules.shared.CANCEL, ink: palette.textSecondary, fill: palette.surface) { cancelCall(id) }
                        .accessibilityLabel("\(BookingCallRules.shared.CANCEL): \(r.business)")
                }
                if r.canEdit {
                    leadPill(BookingCallRules.shared.EDIT, card: id) {
                        callSaid = nil
                        callBusiness = r.business
                        callNumber = r.numberOk ? String(r.numberLine.split(separator: "·").first ?? "").trimmingCharacters(in: .whitespaces) : ""
                        callNote = r.note ?? ""
                        editingCall = id
                    }
                    .accessibilityLabel("\(BookingCallRules.shared.EDIT): \(r.business)")
                    .popover(isPresented: Binding(get: { editingCall == id }, set: { if !$0 { editingCall = nil } }), arrowEdge: .bottom) {
                        callEditPanel(id)
                    }
                    leadPill(BookingCallRules.shared.CALL_NOW, card: id, ink: canCall ? palette.textPrimary : palette.textTertiary) {
                        if canCall { callNow(id) }
                    }
                    .accessibilityLabel("\(BookingCallRules.shared.CALL_NOW): \(r.business)")
                }
            }
            .padding(.top, MekaSpace.xs)
        }
    }

    /// A card's tiles in one row at one size (walk-through A30, 2026-11-15): the largest of body, item meta and caption at
    /// which every figure fits whole, so WINDOW's is never smaller than the others; the tiles stand one height.
    private func tileRow(_ tiles: [(String, String)]) -> some View {
        ViewThatFits(in: .horizontal) {
            tileRowAt(tiles, font: MekaType.body)
            tileRowAt(tiles, font: MekaType.itemMeta)
            tileRowAt(tiles, font: MekaType.caption)
        }
    }

    private func tileRowAt(_ tiles: [(String, String)], font: Font) -> some View {
        HStack(alignment: .top, spacing: MekaSpace.xs) {
            ForEach(Array(tiles.enumerated()), id: \.offset) { _, t in tile(t.0, t.1, font: font) }
        }
        .fixedSize(horizontal: false, vertical: true)
    }

    private func tile(_ title: String, _ value: String, font: Font) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            label(title)
            // One line, whole ("19:00–20:00"): the row steps down a size together rather than one figure shrinking.
            Text(value).font(font).foregroundStyle(palette.textPrimary).lineLimit(1).fixedSize(horizontal: true, vertical: false)
        }
        .padding(MekaSpace.xs)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .background(palette.surface, in: RoundedRectangle(cornerRadius: MekaRadius.s))
    }

    /// Edit the call card: who to ring, their number and anything Obi should ask for; Save and Cancel.
    private func callEditPanel(_ id: String) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(BookingCallRules.shared.EDIT_TITLE).font(MekaType.itemTitle).foregroundStyle(palette.textPrimary)
            Text(BookingCallRules.shared.EDIT_BUSINESS).font(MekaType.caption).foregroundStyle(palette.textSecondary)
            TextField(BookingCallRules.shared.EDIT_BUSINESS, text: $callBusiness).textFieldStyle(.roundedBorder)
            Text(BookingCallRules.shared.EDIT_NUMBER).font(MekaType.caption).foregroundStyle(palette.textSecondary)
            TextField("01234 567890", text: $callNumber).textFieldStyle(.roundedBorder)
            Text(BookingCallRules.shared.EDIT_NOTE).font(MekaType.caption).foregroundStyle(palette.textSecondary)
            TextField(BookingCallRules.shared.EDIT_NOTE_HINT, text: $callNote).textFieldStyle(.roundedBorder)
                .onSubmit { saveCall(id) }
            HStack {
                Spacer()
                Button(BookingCallRules.shared.CANCEL) { editingCall = nil }
                Button(BookingCallRules.shared.SAVE) { saveCall(id) }
                    .keyboardShortcut(.defaultAction)
            }
        }
        .padding(MekaSpace.m)
        .frame(width: 360)
    }

    private func setPeople(_ id: String, _ people: Int) {
        Task {
            let next = await model.setBookingCallPeople(id, people: people)
            withAnimation(MekaMotion.expand(reduced: reduceMotion)) { if let next { view = next } }
        }
    }

    private func saveCall(_ id: String) {
        let business = String(callBusiness.prefix(Int(BookingCallRules.shared.MAX_BUSINESS)))
        let number = String(callNumber.prefix(24))
        let note = String(callNote.prefix(Int(BookingCallRules.shared.MAX_NOTE)))
        Task {
            let ok = await model.editBookingCall(id, business: business, number: number, note: note)
            let next = await model.workingOnView()
            withAnimation(MekaMotion.expand(reduced: reduceMotion)) {
                callSaid = ok ? BookingCallRules.shared.SAVED : BookingCallRules.shared.GONE
                editingCall = nil
                if let next { view = next }
            }
        }
    }

    private func callNow(_ id: String) {
        Task {
            let line = await model.callNowBookingCall(id)
            let next = await model.workingOnView()
            withAnimation(MekaMotion.expand(reduced: reduceMotion)) {
                callSaid = line
                if let next { view = next }
            }
        }
    }

    private func hangUp(_ id: String) {
        Task {
            let line = await model.hangUpBookingCall(id)
            let next = await model.workingOnView()
            withAnimation(MekaMotion.expand(reduced: reduceMotion)) {
                callSaid = line
                if let next { view = next }
            }
        }
    }

    private func listen(_ id: String) {
        Task {
            let line = await model.listenToBookingCall(id)
            let next = await model.workingOnView()
            withAnimation(MekaMotion.expand(reduced: reduceMotion)) {
                callSaid = line
                if let next { view = next }
            }
        }
    }

    private func takeOver(_ id: String) {
        Task {
            let line = await model.takeOverBookingCall(id)
            let next = await model.workingOnView()
            withAnimation(MekaMotion.expand(reduced: reduceMotion)) {
                callSaid = line
                if let next { view = next }
            }
        }
    }

    private func addToCalendar(_ id: String) {
        Task {
            let line = await model.addBookingCallToCalendar(id)
            let next = await model.workingOnView()
            withAnimation(MekaMotion.expand(reduced: reduceMotion)) {
                callSaid = line
                if let next { view = next }
            }
        }
    }

    private func useFound(_ id: String) {
        Task {
            let line = await model.useFoundBookingNumber(id)
            let next = await model.workingOnView()
            withAnimation(MekaMotion.expand(reduced: reduceMotion)) {
                callSaid = line
                if let next { view = next }
            }
        }
    }

    private func tryAgain(_ id: String) {
        Task {
            let line = await model.tryAgainBookingCall(id)
            let next = await model.workingOnView()
            withAnimation(MekaMotion.expand(reduced: reduceMotion)) {
                callSaid = line
                if let next { view = next }
            }
        }
    }

    private func cancelCall(_ id: String) {
        Task {
            let ok = await model.cancelBookingCall(id)
            let next = await model.workingOnView()
            withAnimation(MekaMotion.expand(reduced: reduceMotion)) {
                callSaid = ok ? BookingCallRules.shared.CANCELLED_LINE : BookingCallRules.shared.GONE
                if let next { view = next }
            }
        }
    }

    private func askPanel() -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(ObiJobRules.shared.SHEET_TITLE).font(MekaType.itemTitle).foregroundStyle(palette.textPrimary)
            Text(LoneWordGlue.shared.kept(line: ObiJobRules.shared.INTRO)).font(MekaType.caption)
                .foregroundStyle(palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
            TextField(ObiJobRules.shared.HINT, text: $askText, axis: .vertical)
                .textFieldStyle(.roundedBorder)
                .lineLimit(1...4)
                .onSubmit { ask() }
            HStack {
                Spacer()
                Button(ObiJobRules.shared.SHEET_CANCEL) { asking = false }
                Button(ObiJobRules.shared.SHEET_GO) { ask() }
                    .keyboardShortcut(.defaultAction)
                    .disabled(askText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            }
        }
        .padding(MekaSpace.m)
        .frame(width: 360)
    }

    /// The answer popover: "Answer Obi", what he needs, one field, Tell Obi and Cancel.
    private func answerPanel(_ id: String, need: String) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(ObiJobRules.shared.ANSWER_TITLE).font(MekaType.itemTitle).foregroundStyle(palette.textPrimary)
            if !need.isEmpty {
                Text(LoneWordGlue.shared.kept(line: need)).font(MekaType.caption)
                    .foregroundStyle(palette.textSecondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            TextField(ObiJobRules.shared.ANSWER_HINT, text: $answerText, axis: .vertical)
                .textFieldStyle(.roundedBorder)
                .lineLimit(1...4)
                .onSubmit { answer(id) }
            HStack {
                Spacer()
                Button(ObiJobRules.shared.SHEET_CANCEL) { answering = nil }
                Button(ObiJobRules.shared.ANSWER_GO) { answer(id) }
                    .keyboardShortcut(.defaultAction)
                    .disabled(answerText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            }
        }
        .padding(MekaSpace.m)
        .frame(width: 360)
    }

    private func answer(_ id: String) {
        let text = String(answerText.prefix(Int(ObiJobRules.shared.MAX_ANSWER)))
        guard !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return }
        Task {
            let ok = await model.answerObiErrand(id, text: text)
            let next = await model.workingOnView()
            withAnimation(MekaMotion.expand(reduced: reduceMotion)) {
                // Week 6 (A17): the card's status says Obi has the answer; only a failure needs a line.
                said = ok ? nil : ObiJobRules.shared.ANSWER_GONE
                answering = nil
                answerText = ""
                if let next { view = next }
            }
        }
    }

    private func carryOn(_ id: String) {
        Task {
            let ok = await model.carryOnObiErrand(id)
            let next = await model.workingOnView()
            withAnimation(MekaMotion.expand(reduced: reduceMotion)) {
                said = ok ? nil : ObiJobRules.shared.ANSWER_GONE
                if let next { view = next }
            }
        }
    }

    /// The page's one gold button (`WorkingOnGold`, found and fixing, week 8, A15).
    private var lead: String { view.map { WorkingOnGold.shared.lead(v: $0) } ?? WorkingOnGold.shared.ASK }

    /// A button on `card`: gold when it is the page's lead, else `ink` on the card's well.
    private func leadPill(_ title: String, card: String, ink: Color? = nil, action: @escaping () -> Void) -> some View {
        leadPill(title, gold: lead == WorkingOnGold.shared.key(card: card, act: title), quiet: palette.surface, ink: ink, action: action)
    }

    private func leadPill(_ title: String, gold: Bool, quiet: Color, ink: Color? = nil, action: @escaping () -> Void) -> some View {
        pill(title, ink: gold ? palette.onAccent : (ink ?? palette.textPrimary), fill: gold ? palette.accent : quiet, action: action)
            // Week 9 A15 (g12 9): a quiet one gets Light's 1 pt track edge, so it has a shape on the page or card.
            .overlay {
                if WorkingOnGold.shared.quietEdged(gold: gold, dark: scheme == .dark) {
                    Capsule().strokeBorder(palette.track, lineWidth: 1)
                }
            }
    }

    private func pill(_ title: String, ink: Color, fill: Color, action: @escaping () -> Void) -> some View {
        Button(title) {
            MekaHaptics.tick()
            action()
        }
        .buttonStyle(MekaPressStyle())
        .font(MekaType.itemMeta)
        .foregroundStyle(ink)
        .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
        .background(fill, in: Capsule())
    }

    private func ask() {
        let text = String(askText.prefix(Int(ObiJobRules.shared.MAX_ASK)))
        guard !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return }
        Task {
            let asked = await model.askObiErrand(text)
            let next = await model.workingOnView()
            withAnimation(MekaMotion.expand(reduced: reduceMotion)) {
                said = asked?.line ?? ObiJobRules.shared.BLANK
                if asked?.id != nil { asking = false; askText = "" }
                if let next { view = next }
            }
        }
    }

    private func stop(_ id: String) {
        Task {
            let stopped = await model.stopObiErrand(id)
            let next = await model.workingOnView()
            withAnimation(MekaMotion.expand(reduced: reduceMotion)) {
                said = stopped ? ObiJobRules.shared.STOPPED_LINE : ObiJobRules.shared.STOP_GONE
                if let next { view = next }
            }
        }
    }

    /// Copy puts the draft on the clipboard for him to paste and send himself; Navilife never sends it.
    private func copy(_ draft: String) {
        let board = NSPasteboard.general
        board.clearContents()
        board.setString(draft, forType: .string)
        withAnimation(MekaMotion.appear(reduced: reduceMotion)) { said = ObiJobRules.shared.COPIED }
    }

    private func card(_ c: WorkingOnCard) -> some View {
        let place = c.errand.place
        let errandCode = c.errand.code
        let gold = lead == WorkingOnGold.shared.key(card: c.errand.code, act: c.errand.openLabel)
        return VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            Text(c.title).font(MekaType.itemTitle).foregroundStyle(palette.textPrimary)
                .accessibilityAddTraits(.isHeader)
            label(WorkingOnRules.shared.DID)
            // Walk-through 2026-11-22, A22: "… Sun 25 Oct / in 4 days", never "· in / 4 days".
            DotListText(text: c.did, style: .body, glue: { LoneWordGlue.shared.kept(line: $0) })
                .foregroundStyle(palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
            if let need = c.need {
                label(WorkingOnRules.shared.NEED).padding(.top, MekaSpace.xs)
                // Walk-through 2026-11-22, A22: "Home insurance renews Thu 5 Nov / keep it, or look around first?"
                DotListText(text: need, style: .body, glue: { LoneWordGlue.shared.kept(line: $0) })
                    .foregroundStyle(palette.textPrimary)
            }
            HStack {
                Button(c.errand.openLabel) {
                    MekaHaptics.tick()
                    model.openFromWorkingOn(place, reduced: reduceMotion)
                }
                .buttonStyle(MekaPressStyle())
                .font(MekaType.itemMeta)
                .foregroundStyle(gold ? palette.onAccent : palette.textPrimary)
                .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                .background(gold ? palette.accent : palette.surface, in: Capsule())
                .accessibilityLabel("\(c.errand.openLabel): \(c.title)")
                // Week 9 A4: the errand's Turn off sits on its card, not again in Standing errands.
                Button(WorkingOnRules.shared.TURN_OFF) { toggle(errandCode, on: false) }
                    .buttonStyle(MekaPressStyle())
                    .font(MekaType.itemMeta)
                    .foregroundStyle(palette.textPrimary)
                    .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                    .background(palette.surface, in: Capsule())
                    .accessibilityLabel("\(WorkingOnRules.shared.TURN_OFF): \(c.title)")
                Spacer(minLength: 0)
            }
            .padding(.top, MekaSpace.xs)
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
        .lightCardEdge(palette)
        .accessibilityElement(children: .contain)
        .accessibilityLabel(c.spoken)
    }

    private func switchRow(_ s: WorkingOnSwitch) -> some View {
        let code = s.errand.code
        let turnOn = !s.on
        return HStack(alignment: .center, spacing: MekaSpace.m) {
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                Text(s.errand.title).font(MekaType.body).foregroundStyle(s.on ? palette.textPrimary : palette.textTertiary)
                Text(LoneWordGlue.shared.kept(line: s.line)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            Spacer(minLength: 0)
            Button(s.action) { toggle(code, on: turnOn) }
                .buttonStyle(MekaPressStyle())
                .font(MekaType.itemMeta)
                .foregroundStyle(palette.textPrimary)
                .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                .background(palette.surface, in: Capsule())
                .accessibilityLabel("\(s.action): \(s.errand.title)")
        }
        .padding(.vertical, MekaSpace.xs)
    }

    private func label(_ text: String) -> some View {
        Text(text.uppercased()).font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
            .foregroundStyle(palette.textTertiary)
    }

    private func toggle(_ code: String, on: Bool) {
        MekaHaptics.tick()
        Task {
            let next = await model.setStandingErrand(code, on: on)
            withAnimation(MekaMotion.expand(reduced: reduceMotion)) { if let next { view = next } }
        }
    }
}
