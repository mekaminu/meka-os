import SwiftUI
@preconcurrency import MekaKit

/// "From your mail" on the Mac (Inbox autopilot, slice 6a), in Needs you above "Archived for you": the emails the server
/// sorted as needing Meka, still in the inbox, newest first — who, which account (the business one wears a Business
/// chip), when, the subject and the first words — each with Reply (slice 6b-2a: written on the card, sent from that
/// account only on Send, at the server's next check; Undo on the bar stops it; a reply that didn't send opens again with
/// his words), Done (archived at the server's next check), Task and Waiting
/// for (slice 6b-1: made from the email, which is archived too) and Snooze (back tomorrow 08:00), each with Undo on the bar. It staggers in after the cards above; clicking the header folds the
/// emails in and out on the expand spring; the headline cross-fades. Reduced motion: cross-fades. Slice 6c: emails linked
/// to one (same thread, order number, or person and topic) fold under it and go with it.
/// Email triage completeness (2026-10-15): with two or more emails, Draft replies to N drafts each one whose editor is
/// empty and opens it to read and change; once two or more open editors hold a short reply, Send all N fades in and
/// sends each from the account its email came to (the same path and hold as Send), one Undo for all.
/// Which emails a MailNeedsView draws (School emails first, slice 1b).
enum MailNeedsPart { case all, school, rest }

struct MailNeedsView: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    var firstIndex: Int = 2
    @State private var open = true
    // Draft replies and Send all: each open editor's words by email, the drafts Draft replies put in, and its line.
    @State private var texts: [String: String] = [:]
    @State private var incoming: [String: MailIncomingDraft] = [:]
    @State private var drafted: [String: String] = [:]
    @State private var seq = 0
    @State private var draftingAll = false
    @State private var allLine: String?
    /// Walk-through 2026-12-06 A15: the AI's line for drafts, open in a popover from "No drafts ⓘ".
    @State private var aiInfoOpen = false
    /// Needs you grouped and folding, slice 4b (the Mac's Mail to answer box): no card of its own (the box head says who
    /// and how many), every email a thin row (sender · time over the subject) that a click opens for Reply · Done · Task ·
    /// More, `page` of every email five at a time with "1–5 of 14" and ‹ ›, Draft replies at the foot.
    var boxed = false
    var page = 0
    var onPage: (Int) -> Void = { _ in }
    /// Possible scams to check (Meka 2026-11-18 23:34): the possible scams in their own box (walk-through 2026-12-06 A3), boxed, with no
    /// Draft replies bar (a possible scam is never answered from here).
    var scams = false
    /// School emails first, slice 1b: in Needs you's boxes the school's emails (From the school) and the rest (Mail to
    /// answer) are drawn apart; everywhere else the whole card.
    var part: MailNeedsPart = .all
    private var source: MailNeedsCard? {
        if scams { return model.mailScams }
        switch part {
        case .all: return model.mailNeeds
        case .school: return SchoolNeedsRules.shared.school(card: model.mailNeeds)
        case .rest: return SchoolNeedsRules.shared.rest(card: model.mailNeeds)
        }
    }
    /// Slice 4b: which thin rows are open (Draft replies opens the ones it drafted, so their drafts can be read).
    @State private var openRows: Set<String> = []

    var body: some View {
        Group {
            if boxed, let card = source, scams || part == .school || model.mailMomentSession == nil {
                boxedBody(card)
            // While the ten-minute inbox runs (slice 7) it shows these one at a time instead.
            } else if !boxed, let card = source, scams || model.mailMomentSession == nil {
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Button { MekaHaptics.tick(); open.toggle() } label: {
                        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                            if let title = NeedsYouGroupRules.shared.cardTitle(title: card.title, boxed: boxed) {
                                Text(title.uppercased())
                                    .font(MekaType.captionStrong).foregroundStyle(palette.textSecondary)
                            }
                            Text(card.headline).font(MekaType.body).foregroundStyle(palette.textPrimary)
                                .contentTransition(.opacity)
                                .animation(MekaMotion.expand(reduced: reduceMotion), value: card.headline)
                            // Drafted replies: "3 emails need a reply · 2 drafted" (cross-fades as drafts go).
                            if let replies = card.replyLine {
                                Text(replies).font(MekaType.itemMeta).foregroundStyle(palette.accent)
                                    .contentTransition(.opacity)
                                    .animation(MekaMotion.expand(reduced: reduceMotion), value: replies)
                            }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("\(card.title). \(card.headline)")
                    if open {
                        VStack(alignment: .leading, spacing: MekaSpace.m) {
                            if !scams && MailSendAllRules.shared.barShows(rows: Int32(card.rows.count)) {
                                sendAllBar(rows: card.rows)
                            }
                            ForEach(card.rows, id: \.id) { row in rowView(row) }
                            if let more = card.moreLine {
                                Text(more).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary)
                            }
                            if let snoozed = card.snoozedLine {
                                Text(snoozed).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary)
                            }
                            if let held = card.heldLine {
                                Text(held).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary)
                            }
                        }
                        .padding(.top, MekaSpace.xs)
                        .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
                    }
                }
                .padding(MekaSpace.m)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
                .lightCardEdge(palette)
                .mekaHoverLift()
                .staggeredAppear(firstIndex)
                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
        }
        .animation(MekaMotion.expand(reduced: reduceMotion), value: source == nil)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: source?.rows.map(\.id) ?? [])
        .animation(MekaMotion.expand(reduced: reduceMotion), value: open)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: openRows)
        .task { await model.refreshAiStatus() }
    }

    /// One email's answers (and, unboxed, its sender, subject and when): the same card row everywhere.
    fileprivate func rowView(_ row: MailNeedsRow, head: Bool = true) -> MailNeedsRowView {
        MailNeedsRowView(row: row, palette: palette,
                         done: { model.doneMailItem(row.id) },
                         task: { model.taskFromMailItem(row.id) },
                         waiting: { model.waitingFromMailItem(row.id) },
                         snooze: { model.snoozeMailItem(row.id) },
                         send: { text, sent in model.replyToMailItem(row.id, text, sent: sent) },
                         draft: { await model.draftMailReply(row.id) },
                         alwaysTidy: { model.alwaysTidyMailItem(row.id) },
                         block: { model.blockMailItem(row.id) },
                         unsubscribe: { model.unsubscribeMailItem(row.id) },
                         notScam: { model.notScamMailItem(row.id) },
                         trash: { model.trashMailItem(row.id) },
                         incoming: incoming[row.id],
                         onEditor: { t in texts[row.id] = t },
                         suggestTimes: { await model.suggestMeetingTimes(row.id) },
                         book: { model.bookMeetingPick(row.id) },
                         notNeeded: { model.dismissMailDraft(row.id) },
                         read: { images in await model.readMailItem(row.id, images: images) },
                         attachment: { v, a in await model.openMailAttachment(v, a) },
                         toDay: { day in model.mailToDay(row.id, day: day) },
                         toDays: { model.boardFeedDays() },
                         head: head)
    }

    /// Slice 4b: the Mail to answer box's insides on the Mac: this page's thin rows (a click unfolds that email's answers
    /// under it on the expand spring, a second click folds them; reduced motion: cross-fade), the pager, then Draft
    /// replies and the snoozed and held lines.
    @ViewBuilder
    fileprivate func boxedBody(_ card: MailNeedsCard) -> some View {
        let p = NeedsYouGroupRules.shared.page(total: Int32(card.every.count), page: Int32(page),
                                               size: NeedsYouGroupRules.shared.PAGE_SIZE)
        let shown = needsYouPageRows(card.every, p)
        VStack(alignment: .leading, spacing: 0) {
            ForEach(shown, id: \.id) { row in
                let rowOpen = openRows.contains(row.id)
                VStack(alignment: .leading, spacing: 0) {
                    NeedsYouMailThinRowView(row: NeedsYouGroupRules.shared.mailRow(row: row), open: rowOpen, palette: palette) {
                        if rowOpen { openRows.remove(row.id) } else { openRows.insert(row.id) }
                    }
                    if rowOpen {
                        // Walk-through 2026-12-06 A3: opened, its lines and answers start on the thin row's text line.
                        rowView(row, head: false)
                            .padding(.horizontal, MekaSpace.m).padding(.bottom, MekaSpace.xs)
                            .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
                    }
                }
                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
            if p.pages > 1 {
                NeedsYouPagerView(page: p, palette: palette, onPage: onPage)
                    .padding(.top, MekaSpace.xxs)
            }
            if !scams && MailSendAllRules.shared.barShows(rows: Int32(shown.count)) {
                sendAllBar(rows: shown, boxed: true)
                    .padding(.top, MekaSpace.xs).padding(.horizontal, MekaSpace.m) // A27: on the rows' text line
            }
            if let snoozed = card.snoozedLine {
                Text(snoozed).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary).padding(.top, MekaSpace.xs)
            }
            if let held = card.heldLine {
                Text(held).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary).padding(.top, MekaSpace.xs)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: shown.map(\.id))
        .accessibilityIdentifier(scams ? "mail-scams" : "mail-needs")
    }
}

extension MailNeedsView {
    /// Draft replies to N, and Send all N once two or more open editors hold a short reply (it fades in), with the line
    /// saying what Draft replies did or how Send all sends.
    @ViewBuilder
    fileprivate func sendAllBar(rows: [MailNeedsRow], boxed: Bool = false) -> some View {
        // Walk-through 2026-12-13, A10 (as the Fold): in the box, whose fill is the surface, the pills wear the raised fill,
        // so "No drafts ⓘ" reads as a pill on the rows' text line, not a line set in from it.
        let fill: Color? = boxed ? palette.surfaceRaised : nil
        let all = MailSendAllRules.shared.sendAll(rows: rows, texts: texts)
        // AI layer completeness slice 3: while Navilife's AI can't draft, the bar says so and what still works.
        let aiLine = AiFeatureRules.shared.line(feature: .drafts, view: model.aiStatus)
        // Walk-through A11: no Draft replies over the AI's "nothing is drafted" line.
        let draftLabel = MailSendAllRules.shared.draftLabel(rows: Int32(rows.count), aiDown: aiLine != nil)
        // Walk-through 2026-12-06 A15 (g1a 3): the AI's line is help behind a quiet "No drafts ⓘ" (a popover), never open
        // lines at the foot of Mail to answer.
        let shown = all != nil ? MailSendAllRules.shared.LINE : allLine
        let infoLabel = draftLabel == nil ? MailSendAllRules.shared.aiInfoLabel(aiDown: aiLine != nil) : nil
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            HStack(spacing: MekaSpace.xs) {
                if let all {
                    MailNeedsPill(label: all.label, palette: palette, fill: fill, spoken: all.spoken, action: { sendAll(all) })
                        .transition(.opacity)
                }
                if let draftLabel {
                    MailNeedsPill(label: draftingAll ? MailSendAllRules.shared.DRAFTING : draftLabel, palette: palette, quiet: true, fill: fill,
                                  spoken: MailSendAllRules.shared.draftSpoken(rows: Int32(rows.count)),
                                  action: { draftAll(rows: rows) })
                        .disabled(draftingAll)
                }
                if let infoLabel, let aiLine {
                    MailNeedsPill(label: infoLabel, palette: palette, quiet: true, fill: fill,
                                  spoken: AiFeatureRules.shared.infoSpoken(feature: .drafts),
                                  action: { MekaHaptics.tick(); aiInfoOpen = true })
                        .popover(isPresented: $aiInfoOpen, arrowEdge: .bottom) { aiInfoPopover(aiLine) }
                        .transition(.opacity)
                }
            }
            if let shown {
                Text(shown).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                    .transition(.opacity)
            }
        }
        .animation(MekaMotion.appear(reduced: reduceMotion), value: all?.label)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: shown)
    }

    /// The AI's line for drafts, behind "No drafts ⓘ" (as the Brief's and Fasting's ⓘ popovers).
    fileprivate func aiInfoPopover(_ line: String) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            HStack {
                Text(AiFeatureRules.shared.INFO_TITLE).font(MekaType.itemTitle).foregroundStyle(palette.textPrimary)
                Spacer()
                Button(MoneyTabs.shared.INFO_DONE) { aiInfoOpen = false }.keyboardShortcut(.defaultAction)
            }
            Text(LoneWordGlue.shared.kept(line: line)).font(MekaType.body).foregroundStyle(palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(MekaSpace.m)
        .frame(width: 340)
    }

    /// Draft it for each email whose editor is empty or still holds Navilife's draft (never over his words), one after
    /// another; each draft opens its email's editor.
    fileprivate func draftAll(rows: [MailNeedsRow]) {
        MekaHaptics.light()
        draftingAll = true
        let targets = rows.map(\.id).filter { MailDraftRules.shared.canDraft(editor: texts[$0] ?? "", lastDraft: drafted[$0]) }
        Task { @MainActor in
            var n = 0
            var problem: String?
            for id in targets {
                let d = await model.draftMailReply(id)
                if let t = d.text {
                    n += 1
                    drafted[id] = t
                    seq += 1
                    incoming[id] = MailIncomingDraft(seq: seq, text: t)
                    if boxed { openRows.insert(id) }
                } else {
                    problem = d.line
                }
            }
            draftingAll = false
            allLine = MailSendAllRules.shared.draftedLine(drafted: Int32(n), asked: Int32(targets.count), lastProblem: problem)
        }
    }

    fileprivate func sendAll(_ all: MailSendAll) {
        let ids = all.ids
        let words = all.texts
        model.replyToMailItems(ids, words) {
            for id in ids { texts[id] = nil; incoming[id] = nil; drafted[id] = nil }
            allLine = nil
        }
    }
}

/// A draft Draft replies puts into one email's editor; `seq` makes the same words twice a new arrival.
struct MailIncomingDraft: Equatable {
    let seq: Int
    let text: String
}

struct MailNeedsRowView: View {
    let row: MailNeedsRow
    let palette: MekaPalette
    let done: () -> Void
    let task: () -> Void
    let waiting: () -> Void
    let snooze: () -> Void
    let send: (String, @escaping @MainActor () -> Void) -> Void
    /// Slice 6b-2b: Navilife's draft for the editor and the line to show; nothing is sent.
    let draft: @MainActor () async -> (text: String?, line: String)
    /// Slice 10b: Done, and Autopilot tidies this sender's later emails as they arrive (nil: not offered here).
    var alwaysTidy: (() -> Void)? = nil
    /// Junk fix slice 2: Block sender (Bin & block on a possible scam) and Unsubscribe (nil: not offered here).
    var block: (() -> Void)? = nil
    var unsubscribe: (() -> Void)? = nil
    /// Phishing in the body, slice 4: Not a scam on a possible scam (nil: not offered here).
    var notScam: (() -> Void)? = nil
    /// Scam email never a task, slice 3: Move to Trash on a possible scam, just this email (nil: not offered here).
    var trash: (() -> Void)? = nil
    /// Draft replies on the card: a draft to open the editor with (nil: none), and where the open editor's words go
    /// (nil when closed) for Send all.
    var incoming: MailIncomingDraft? = nil
    var onEditor: ((String?) -> Void)? = nil
    /// Scheduling assistant, slice 1: his free times as a reply for an email that asks to meet (nil: not offered here).
    var suggestTimes: (@MainActor () async -> (text: String?, line: String))? = nil
    /// Scheduling assistant, slice 2: Book the time their reply picked from his offer (nil: not offered here).
    var book: (() -> Void)? = nil
    /// Drafted replies: Not needed on Navilife's draft (nil: not offered here).
    var notNeeded: (() -> Void)? = nil
    /// Read the full email (2026-10-20): the whole email for the reader (nil: not offered here).
    var read: (@MainActor (Bool) async -> MailReaderView?)? = nil
    /// Read the full email, slice 2: open one of the reader's attachments (nil: listed only).
    var attachment: (@MainActor (MailReaderView, MailAttachmentRow) async -> MailFileOpened)? = nil
    /// Week board item (5): To a day… puts the email's task on one of `toDays` (nil: not offered here).
    var toDay: (@MainActor (Int64) -> Void)? = nil
    var toDays: @MainActor () -> [FeedDay] = { [] }
    /// Needs you grouped (slice 4b): false under a thin row in the Mail to answer box, which already says who, when and
    /// the subject; then the email opens from "Read the whole email ›" instead of a click on its head.
    var head = true
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @State private var reading = false
    @State private var replying = false
    @State private var fullDraft = false
    @State private var text = ""
    @State private var lastDraft: String?
    @State private var draftLine: String?
    @State private var drafting = false
    @State private var suggesting = false
    @State private var showLinked = false
    @State private var showMore = false
    @State private var choosingDay = false

    private var rowActions: MailRowActions {
        MailRowActionRules.shared.actions(row: row, tidy: alwaysTidy != nil, block: block != nil, unsubscribe: unsubscribe != nil,
                                          toDay: toDay != nil, notScam: notScam != nil, trash: trash != nil)
    }

    private func offered(_ a: MailRowAction) -> Bool {
        if a == MailRowAction.book { return book != nil }
        // Scheduling assistant, slice 1: the editor opens with his free times; never over his own words.
        if a == MailRowAction.suggest { return suggestTimes != nil && MailDraftRules.shared.canDraft(editor: text, lastDraft: lastDraft) }
        if a == MailRowAction.reply { return !replying }
        return true
    }

    @ViewBuilder
    private func actionPill(_ a: MailRowAction) -> some View {
        let finding = a == MailRowAction.suggest && suggesting
        MailNeedsPill(label: finding ? MeetingRequestRules.shared.FINDING : MailRowActionRules.shared.label(a: a, row: row),
                      palette: palette, critical: MailRowActionRules.shared.critical(a: a),
                      // Week 9 A15: the answers are in the strong ink; Needs you's one gold is a group's lead.
                      strong: MailRowActionRules.shared.ink(a: a) == MailAnswerInk.strong,
                      spoken: MailRowActionRules.shared.spoken(a: a, row: row),
                      action: { perform(a) })
            .disabled(finding)
    }

    /// The reader's answers: this card's own (Reply closes the reader and opens the editor here).
    private var readerActions: [MailReaderAction] {
        (rowActions.shown + rowActions.more).filter { offered($0) }.map { a in
            MailReaderAction(id: MailRowActionRules.shared.label(a: a, row: row), label: MailRowActionRules.shared.label(a: a, row: row),
                             spoken: MailRowActionRules.shared.spoken(a: a, row: row), critical: MailRowActionRules.shared.critical(a: a),
                             action: { perform(a) })
        }
    }

    /// Slice 4: the reader's answers when it opens the email as a possible scam: Junk it & block, Move to Trash, Not a scam, Done.
    private var readerScamActions: [MailReaderAction] {
        MailRowActionRules.shared.readerScam(row: row, block: block != nil, notScam: notScam != nil, trash: trash != nil).map { a in
            MailReaderAction(id: MailRowActionRules.shared.label(a: a, row: row), label: MailRowActionRules.shared.label(a: a, row: row),
                             spoken: MailRowActionRules.shared.spoken(a: a, row: row), critical: MailRowActionRules.shared.critical(a: a),
                             action: { perform(a) })
        }
    }

    private func perform(_ a: MailRowAction) {
        if a == MailRowAction.book { book?() }
        else if a == MailRowAction.suggest { askTimes() }
        else if a == MailRowAction.reply { replying = true }
        else if a == MailRowAction.done { done() }
        else if a == MailRowAction.task { task() }
        else if a == MailRowAction.waiting { waiting() }
        else if a == MailRowAction.snooze { snooze() }
        else if a == MailRowAction.unsubscribe { unsubscribe?() }
        else if a == MailRowAction.alwaysTidy { alwaysTidy?() }
        else if a == MailRowAction.bin || a == MailRowAction.block { block?() }
        else if a == MailRowAction.toDay { MekaHaptics.tick(); choosingDay.toggle() }
        else if a == MailRowAction.notScam { notScam?() }
        else if a == MailRowAction.trash { trash?() }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                // Junk fix slice 3: a link he emailed himself, above the sender.
                if let note = row.note {
                    // Week 9 A15 slice 2: the opened row's lines to read are never gold (MailRowActionRules.infoInk).
                    Text(note).font(MekaType.itemMeta).foregroundStyle(infoColor(.note))
                }
                // Account-security mail: who it's really from and what to do, above the sender.
                if let security = row.security {
                    Text(security).font(MekaType.itemMeta).foregroundStyle(palette.critical)
                }
                // A possible scam (critical) or a real company's "log in yourself" (brass).
                if let warning = row.warning {
                    // Slice 4: Not a scam fades the line away.
                    // Walk-through 2026-12-06 A3: under its thin row (flagged "Possible scam" in its own box) only why.
                    Text(!head && row.scam ? MailScamListRules.shared.whyLine(warning: warning) : warning)
                        .font(MekaType.itemMeta).foregroundStyle(row.scam ? palette.critical : infoColor(.caution))
                        .transition(.opacity)
                }
                if head { HStack(spacing: MekaSpace.xs) {
                    Text(row.from).font(MekaType.body).foregroundStyle(palette.textPrimary).lineLimit(1)
                    if row.business {
                        Text(MailNeedsRules.shared.BUSINESS_CHIP)
                            .font(MekaType.itemMeta).foregroundStyle(infoColor(.business))
                            .padding(.horizontal, MekaSpace.xs).padding(.vertical, MekaSpace.xxs)
                            .background(palette.surface, in: Capsule())
                    }
                }
                Text(row.subject).font(MekaType.body).foregroundStyle(palette.textSecondary).lineLimit(2)
                // Sender and subject only (Needs you bugs, 2026-11-10); the body shows once he opens the email.
                Text(row.line).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary)
                // School emails first, slice 2b: the summary card (a thin row above shows it already).
                if !row.summary.isEmpty {
                    SchoolSummaryCardView(lines: row.summary, palette: palette).transition(.opacity)
                }
                }
                // Slice 4b: under a thin row the whole email opens from its own line, under the answers (walk-through
                // 2026-12-06 A13: between the subject and Reply it was the open row's dead space).
                // Slice 3: an answer turning his times down says so in its own line instead.
                if row.asksToMeet, row.pickedLine == nil {
                    Text(MeetingRequestRules.shared.ASKS).font(MekaType.itemMeta).foregroundStyle(infoColor(.asksToMeet))
                }
                // Scheduling assistant, slice 2: the time they picked, then "Booked · …" (cross-fades in place).
                if let picked = row.pickedLine {
                    Text(picked).font(MekaType.itemMeta).foregroundStyle(infoColor(.picked))
                        .id(picked)
                        .transition(.opacity)
                }
                if let notice = row.notice {
                    Text(notice).font(MekaType.itemMeta).foregroundStyle(palette.critical)
                }
                // Drafted replies: what they want, in their words.
                if let wants = row.wants {
                    let needs = MailAutoDraftRules.shared.NEEDS_REPLY
                    Text(wants == needs ? wants : "\(needs) · \(wants)")
                        .font(MekaType.itemMeta).foregroundStyle(infoColor(.wants)).lineLimit(2)
                }
            }
            .accessibilityElement(children: head ? .ignore : .contain)
            .accessibilityLabel(head ? (read != nil ? "\(row.spoken). \(MailReaderRules.shared.READ_WHOLE)" : row.spoken) : "")
            // Read the full email: a click on the email (its sender, subject and first lines) opens the reader.
            .frame(maxWidth: .infinity, alignment: .leading)
            .contentShape(Rectangle())
            .onTapGesture { if head, read != nil { MekaHaptics.light(); reading = true } }
            .accessibilityAddTraits(head && read != nil ? .isButton : [])
            .sheet(isPresented: $reading) {
                if let read {
                    MailReaderSheet(palette: palette, load: read, actions: readerActions, attachment: attachment,
                                    scamActions: readerScamActions)
                }
            }
            // Drafted replies: Navilife's draft, ready to Send (his click), Edit or put away; it unfolds on the expand
            // spring and folds away once he edits, sends or says Not needed (reduced motion: cross-fade).
            if let auto = row.autoDraft, !replying {
                autoDraftBox(auto)
                    .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
            // Slice 6c: the emails linked to this one fold under it; the line unfolds them. Done, Snooze, Task and
            // Waiting for take them all, and one Undo brings them back.
            if let linkedLine = row.linkedLine {
                Button { MekaHaptics.tick(); showLinked.toggle() } label: {
                    Text(linkedLine).font(MekaType.itemMeta).foregroundStyle(infoColor(.linked))
                }
                .buttonStyle(.plain)
                .padding(.vertical, MekaSpace.xxs)
                .accessibilityLabel(showLinked ? "\(linkedLine). Hide them" : "\(linkedLine). Show them")
                if showLinked {
                    VStack(alignment: .leading, spacing: MekaSpace.xs) {
                        ForEach(row.linked, id: \.id) { l in
                            VStack(alignment: .leading, spacing: 0) {
                                Text(l.from).font(MekaType.itemMeta).foregroundStyle(palette.textPrimary).lineLimit(1)
                                Text(l.subject).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary).lineLimit(1)
                                Text(l.line).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary)
                            }
                            .accessibilityElement(children: .ignore)
                            .accessibilityLabel("\(l.from), \(l.subject). \(l.line)")
                        }
                    }
                    .padding(MekaSpace.xs)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(palette.surface, in: RoundedRectangle(cornerRadius: MekaRadius.s))
                    .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
                }
            }
            if replying {
                MailReplyEditor(row: row, palette: palette, text: $text,
                                lastDraft: lastDraft, draftLine: draftLine, drafting: drafting,
                                send: { send(text) { replying = false; text = ""; lastDraft = nil; draftLine = nil } },
                                askDraft: { askDraft() },
                                cancel: { replying = false })
                    .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
            // Junk fix slice 3: Reply · Done · Task show and the rest unfold under ⋯ More (expand spring; reduced motion:
            // cross-fade). Week 9 A15: the answers in the strong ink (Bin & block critical), ⋯ More in the secondary grey.
            HStack(spacing: MekaSpace.xs) {
                ForEach(rowActions.shown.filter { offered($0) }, id: \.self) { a in actionPill(a) }
                if !rowActions.more.isEmpty {
                    MailNeedsPill(label: showMore ? MailRowActionRules.shared.FEWER : MailRowActionRules.shared.MORE, palette: palette,
                                  quiet: MailRowActionRules.shared.MORE_IS_QUIET,
                                  spoken: MailRowActionRules.shared.moreSpoken(open: showMore, row: row),
                                  action: { MekaHaptics.tick(); showMore.toggle() })
                }
                if showMore {
                    ForEach(rowActions.more, id: \.self) { a in actionPill(a) }
                        .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .leading)))
                }
            }
            // Walk-through 2026-12-06 A13: under a thin row the answers sit straight under it.
            .padding(.top, head ? MekaSpace.xxs : 0)
            if !head, read != nil { readWholeLine }
            // Week board item (5): the days To a day… offers unfold under the answers; a click on one sends it there.
            if choosingDay, let toDay {
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text(BoardFeedRules.shared.PICK).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary)
                    HStack(spacing: MekaSpace.xs) {
                        ForEach(toDays(), id: \.day) { d in
                            MailNeedsPill(label: d.label, palette: palette, spoken: "\(d.spoken): \(row.subject)",
                                          action: { choosingDay = false; toDay(d.day) })
                        }
                    }
                }
                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
        }
        .animation(MekaMotion.expand(reduced: reduceMotion), value: replying)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: showMore)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: choosingDay)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: showLinked)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: row.autoDraft)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: fullDraft)
        .onAppear {
            // A reply that didn't send opens again with his words.
            if let draft = row.replyDraft { text = draft; replying = true }
        }
        .onChange(of: row.replyDraft) { _, draft in
            if let draft { text = draft; replying = true }
        }
        .onChange(of: incoming) { _, d in
            if let d {
                text = d.text; lastDraft = d.text; draftLine = MailDraftRules.shared.DRAFTED_LINE; replying = true
            }
        }
        .onChange(of: text) { _, t in onEditor?(replying ? t : nil) }
        .onChange(of: replying) { _, open in onEditor?(open ? text : nil) }
    }
}

extension MailNeedsRowView {
    /// Week 9 A15 slice 2: the colour of an opened row's line to read (MailRowActionRules.infoInk); never gold.
    fileprivate func infoColor(_ line: MailInfoLine) -> Color {
        let ink = MailRowActionRules.shared.infoInk(line: line)
        if ink == MailAnswerInk.gold { return palette.accent }
        if ink == MailAnswerInk.strong { return palette.textPrimary }
        if ink == MailAnswerInk.critical { return palette.critical }
        return palette.textSecondary
    }

    /// Slice 4b: under a thin row, the whole email opens from its own line (a full-height click), under the answers.
    fileprivate var readWholeLine: some View {
        Button { MekaHaptics.light(); reading = true } label: {
            Text("\(MailReaderRules.shared.READ_WHOLE) ›").font(MekaType.itemMeta)
                .foregroundStyle(MailRowActionRules.shared.READ_WHOLE_IS_QUIET ? palette.textSecondary : palette.accent)
                .frame(maxWidth: .infinity, minHeight: 28, alignment: .leading)
                .contentShape(Rectangle())
        }
        .buttonStyle(MekaPressStyle())
        .accessibilityLabel("\(row.spoken). \(MailReaderRules.shared.READ_WHOLE)")
        .accessibilityIdentifier("mail-read-\(row.id)")
    }

    /// Drafted replies: the draft (four lines, click for all of it), its line, and Send · Edit · Not needed · Remind me later.
    @ViewBuilder
    fileprivate func autoDraftBox(_ auto: String) -> some View {
        let R = MailAutoDraftRules.shared
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Button { MekaHaptics.tick(); fullDraft.toggle() } label: {
                Text(auto).font(MekaType.body).foregroundStyle(palette.textPrimary)
                    .lineLimit(fullDraft ? nil : 4)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Navilife's draft reply to \(row.from): \(auto)")
            Text(R.DRAFT_LABEL).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary)
            HStack(spacing: MekaSpace.xs) {
                MailNeedsPill(label: R.SEND, palette: palette, spoken: "Send Navilife's draft to \(row.from) now",
                              action: { send(auto) {} })
                MailNeedsPill(label: R.EDIT, palette: palette, spoken: "Edit the draft before sending",
                              action: {
                                  MekaHaptics.light()
                                  text = auto; lastDraft = auto; draftLine = MailDraftRules.shared.DRAFTED_LINE; replying = true
                              })
                if let notNeeded {
                    MailNeedsPill(label: R.NOT_NEEDED, palette: palette,
                                  spoken: "No reply needed to \(row.from); put the draft away", action: notNeeded)
                }
                MailNeedsPill(label: R.LATER, palette: palette,
                              spoken: "Remind me about \(row.subject) tomorrow at 8", action: snooze)
            }
        }
        .padding(MekaSpace.xs)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(palette.surface, in: RoundedRectangle(cornerRadius: MekaRadius.s))
        .padding(.top, MekaSpace.xs)
    }

    /// Suggest times: his free times from his calendars into the editor (never over his own words); nothing is sent.
    fileprivate func askTimes() {
        guard let suggestTimes else { return }
        MekaHaptics.light()
        suggesting = true
        Task { @MainActor in
            let result = await suggestTimes()
            suggesting = false
            if let t = result.text, MailDraftRules.shared.canDraft(editor: text, lastDraft: lastDraft) { text = t; lastDraft = t }
            draftLine = result.line
            replying = true
        }
    }

    /// Draft it: ask once, put the draft in the editor (never over his own words) and say what happened.
    fileprivate func askDraft() {
        MekaHaptics.light()
        drafting = true
        Task { @MainActor in
            let result = await draft()
            drafting = false
            if let t = result.text { text = t; lastDraft = t }
            draftLine = result.line
        }
    }
}

/// The reply editor under an email (slice 6b-2a): his words, who it goes to and from which account, Send and Cancel;
/// slice 6b-2b: Draft it (only while the editor is empty or still holds the last draft unchanged) and the draft's line,
/// which cross-fades in.
private struct MailReplyEditor: View {
    let row: MailNeedsRow
    let palette: MekaPalette
    @Binding var text: String
    let lastDraft: String?
    let draftLine: String?
    let drafting: Bool
    let send: () -> Void
    let askDraft: () -> Void
    let cancel: () -> Void
    @Environment(\.mekaReduceMotion) private var reduceMotion

    var body: some View {
        let problem = MailNeedsRules.shared.replyProblem(text: text)
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            TextField(MailNeedsRules.shared.REPLY_HINT, text: $text, axis: .vertical)
                .textFieldStyle(.plain)
                .font(MekaType.body)
                .lineLimit(4...12)
                .padding(MekaSpace.xs)
                .background(palette.surface, in: RoundedRectangle(cornerRadius: MekaRadius.s))
                .accessibilityLabel("Reply to \(row.from)")
            Text(row.replyLine).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary)
            if let draftLine {
                Text(draftLine).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                    .transition(.opacity)
            }
            if problem == MailNeedsRules.shared.REPLY_TOO_LONG {
                Text(MailNeedsRules.shared.REPLY_TOO_LONG).font(MekaType.itemMeta).foregroundStyle(palette.critical)
            }
            HStack(spacing: MekaSpace.xs) {
                MailNeedsPill(label: MailNeedsRules.shared.SEND, palette: palette,
                              spoken: "Send this reply to \(row.from) now", action: send)
                    .disabled(problem != nil)
                    .keyboardShortcut(.return, modifiers: .command)
                if MailDraftRules.shared.canDraft(editor: text, lastDraft: lastDraft) {
                    MailNeedsPill(label: drafting ? MailDraftRules.shared.DRAFTING : MailDraftRules.shared.label(editor: text),
                                  palette: palette, quiet: true,
                                  spoken: "Let Navilife draft a reply to \(row.from) for you to check; nothing is sent",
                                  action: askDraft)
                        .disabled(drafting)
                }
                MailNeedsPill(label: MailNeedsRules.shared.CANCEL, palette: palette, quiet: true,
                              spoken: "Close the reply without sending", action: cancel)
            }
        }
        .padding(.top, MekaSpace.xs)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: draftLine)
    }
}

struct MailNeedsPill: View {
    let label: String
    let palette: MekaPalette
    var quiet: Bool = false
    /// Junk fix slice 2: Bin & block on a possible scam wears the critical colour.
    var critical: Bool = false
    /// Walk-through 2026-12-06 A15: the strong ink instead of gold (a renewal's Add, never Needs you's lead).
    var strong: Bool = false
    /// The pill's own fill (nil: the surface); in a box, whose fill is the surface, the raised one shows its shape.
    var fill: Color? = nil
    let spoken: String
    let action: () -> Void

    var body: some View {
        Button(label, action: action)
            .buttonStyle(MekaPressStyle())
            .font(MekaType.itemMeta)
            .foregroundStyle(critical ? palette.critical : (quiet ? palette.textSecondary : (strong ? palette.textPrimary : palette.accent)))
            .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
            .background(fill ?? palette.surface, in: Capsule())
            .accessibilityLabel(spoken)
    }
}

/// "Time to chase" on the Mac (Inbox autopilot, slice 6b-3), in Needs you under "From your mail": each Waiting for item
/// made from an email whose chase day has come — who, what, which account and since when — with Chase (an editor that
/// opens holding Navilife's short chase, his to change; it goes from that account, in the email's thread, only on Send,
/// at the server's next check; Undo on the bar stops it), Got it (off Waiting for) and Not yet (chase again in 3 days,
/// nothing sent). A chase that didn't send opens again with his words and why. Clicking the header folds the rows on the
/// expand spring; reduced motion: cross-fades.
struct MailChaseView: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    var firstIndex: Int = 2
    @State private var open = true

    var body: some View {
        Group {
            if let card = model.mailChases {
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Button { MekaHaptics.tick(); open.toggle() } label: {
                        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                            Text(card.title.uppercased())
                                .font(MekaType.captionStrong).foregroundStyle(palette.textSecondary)
                            Text(card.headline).font(MekaType.body).foregroundStyle(palette.textPrimary)
                                .contentTransition(.opacity)
                                .animation(MekaMotion.expand(reduced: reduceMotion), value: card.headline)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("\(card.title). \(card.headline)")
                    if open {
                        VStack(alignment: .leading, spacing: MekaSpace.m) {
                            ForEach(card.rows, id: \.id) { row in
                                MailChaseRowView(row: row, palette: palette,
                                                 got: { model.gotMailChase(row.id) },
                                                 notYet: { model.notYetMailChase(row.id) },
                                                 draft: { await model.draftMailChase(row.id) },
                                                 send: { text, sent in model.chaseMailItem(row.id, text, sent: sent) })
                            }
                            if let more = card.moreLine {
                                Text(more).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary)
                            }
                        }
                        .padding(.top, MekaSpace.xs)
                        .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
                    }
                }
                .padding(MekaSpace.m)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
                .lightCardEdge(palette)
                .mekaHoverLift()
                .staggeredAppear(firstIndex)
                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
        }
        .animation(MekaMotion.expand(reduced: reduceMotion), value: model.mailChases == nil)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: model.mailChases?.rows.map(\.id) ?? [])
        .animation(MekaMotion.expand(reduced: reduceMotion), value: open)
    }
}

private struct MailChaseRowView: View {
    let row: MailChaseRow
    let palette: MekaPalette
    let got: () -> Void
    let notYet: () -> Void
    /// Follow-up radar, slice 5: the chase written by the AI (only the id crosses; two Strings come back).
    let draft: @MainActor () async -> (text: String?, line: String)
    let send: (String, @escaping @MainActor () -> Void) -> Void
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @State private var chasing = false
    @State private var text = ""
    @State private var lastDraft: String?
    @State private var draftLine: String?
    @State private var drafting = false

    private var rules: MailChaseDraftRules { MailChaseDraftRules.shared }

    private func writeChase() {
        guard !drafting, rules.canDraft(editor: text, plain: row.draft, lastDraft: lastDraft) else { return }
        drafting = true
        draftLine = rules.DRAFTING
        Task { @MainActor in
            let d = await draft()
            drafting = false
            // Only if the editor still holds what was there: a word he typed meanwhile wins.
            if let t = d.text, rules.canDraft(editor: text, plain: row.draft, lastDraft: lastDraft) { text = t; lastDraft = t }
            draftLine = d.line
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                HStack(spacing: MekaSpace.xs) {
                    Text(row.from).font(MekaType.body).foregroundStyle(palette.textPrimary).lineLimit(1)
                    if row.business {
                        Text(MailNeedsRules.shared.BUSINESS_CHIP)
                            .font(MekaType.itemMeta).foregroundStyle(palette.accent)
                            .padding(.horizontal, MekaSpace.xs).padding(.vertical, MekaSpace.xxs)
                            .background(palette.surface, in: Capsule())
                    }
                }
                Text(row.title).font(MekaType.body).foregroundStyle(palette.textSecondary).lineLimit(2)
                Text(row.line).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary)
                if let notice = row.notice {
                    Text(notice).font(MekaType.itemMeta).foregroundStyle(palette.critical)
                }
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(row.spoken)
            if chasing {
                let problem = MailNeedsRules.shared.replyProblem(text: text)
                VStack(alignment: .leading, spacing: MekaSpace.xs) {
                    TextField(MailNeedsRules.shared.REPLY_HINT, text: $text, axis: .vertical)
                        .textFieldStyle(.plain)
                        .font(MekaType.body)
                        .lineLimit(4...12)
                        .padding(MekaSpace.xs)
                        .background(palette.surface, in: RoundedRectangle(cornerRadius: MekaRadius.s))
                        .accessibilityLabel("Chase \(row.from)")
                    Text(row.replyLine).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary)
                    if let line = draftLine {
                        Text(line).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                            .transition(.opacity)
                    }
                    if problem == MailNeedsRules.shared.REPLY_TOO_LONG {
                        Text(MailNeedsRules.shared.REPLY_TOO_LONG).font(MekaType.itemMeta).foregroundStyle(palette.critical)
                    }
                    HStack(spacing: MekaSpace.xs) {
                        MailNeedsPill(label: MailNeedsRules.shared.SEND, palette: palette,
                                      spoken: "Send this chase to \(row.from) now",
                                      action: { send(text) { chasing = false; lastDraft = nil; draftLine = nil } })
                            .disabled(problem != nil || drafting)
                            .keyboardShortcut(.return, modifiers: .command)
                        if rules.canDraft(editor: text, plain: row.draft, lastDraft: lastDraft) {
                            MailNeedsPill(label: drafting ? rules.DRAFTING : rules.label(editor: text, lastDraft: lastDraft),
                                          palette: palette, quiet: true,
                                          spoken: "Let Navilife write the chase to \(row.from) from your email; nothing is sent",
                                          action: { MekaHaptics.tick(); writeChase() })
                                .disabled(drafting)
                        }
                        MailNeedsPill(label: MailNeedsRules.shared.CANCEL, palette: palette, quiet: true,
                                      spoken: "Close the chase without sending", action: { chasing = false })
                    }
                }
                .padding(.top, MekaSpace.xs)
                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
            HStack(spacing: MekaSpace.xs) {
                if !chasing {
                    MailNeedsPill(label: MailChaseRules.shared.CHASE, palette: palette,
                                  spoken: "Chase \(row.from) by email; Navilife drafts it, nothing is sent until you tap Send",
                                  action: {
                                      if lastDraft == nil { text = row.draft }
                                      chasing = true
                                      // A fresh chase asks the AI once for one written from the email; the plain one shows meanwhile.
                                      if rules.autoDraft(row: row) && lastDraft == nil { writeChase() }
                                  })
                }
                MailNeedsPill(label: MailChaseRules.shared.GOT_IT, palette: palette,
                              spoken: "Got it: \(row.title) arrived, off Waiting for", action: got)
                MailNeedsPill(label: MailChaseRules.shared.NOT_YET, palette: palette, quiet: true,
                              spoken: "Not yet: chase \(row.from) again in 3 days", action: notYet)
            }
            .padding(.top, MekaSpace.xxs)
        }
        .animation(MekaMotion.expand(reduced: reduceMotion), value: chasing)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: draftLine)
        .onAppear {
            // A chase that didn't send opens again with his words.
            if row.notice != nil { text = row.draft; chasing = true }
        }
        .onChange(of: row.notice) { _, notice in
            if notice != nil { text = row.draft; chasing = true }
        }
    }
}

/// "Renewals from your mail" on the Mac (Promises, receipts and renewals from email, slice 1), in Needs you under "Time
/// to chase": each renewal the server read from a renewal email — who, when it renews, the price and how often, the
/// kind, the account and the email's subject — with Add (onto Lists → Renewals; Undo on the bar takes it off) and Not
/// needed (gone on both apps; Undo brings it back). Nothing reaches the radar without Add. Clicking the header folds the
/// rows on the expand spring; reduced motion: cross-fades. Slice 2: promises made to him share the card ("Waiting for:
/// Signed contract · by Fri 16 Oct"); their Add puts a Waiting for item on, chased the day after.
struct MailFindView: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    var firstIndex: Int = 2
    /// Inside the Renewals box: the box's head names it, so the card's own title is left off (walk-through A15).
    var boxed: Bool = false
    @State private var open = true

    var body: some View {
        Group {
            if let card = model.mailFinds {
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Button { MekaHaptics.tick(); open.toggle() } label: {
                        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                            Text(card.title.uppercased())
                                .font(MekaType.captionStrong).foregroundStyle(palette.textSecondary)
                            Text(card.headline).font(MekaType.body).foregroundStyle(palette.textPrimary)
                                .contentTransition(.opacity)
                                .animation(MekaMotion.expand(reduced: reduceMotion), value: card.headline)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("\(card.title). \(card.headline)")
                    if open {
                        VStack(alignment: .leading, spacing: MekaSpace.m) {
                            ForEach(card.rows, id: \.id) { row in
                                MailFindRowView(row: row, palette: palette,
                                                add: { model.addMailFind(row.id) },
                                                notNeeded: { model.notNeededMailFind(row.id) },
                                                wait: { days in model.setFollowUpWait(row.id, days: days) })
                            }
                            if let more = card.moreLine {
                                Text(more).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary)
                            }
                        }
                        .padding(.top, MekaSpace.xs)
                        .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
                    }
                }
                .padding(MekaSpace.m)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
                .lightCardEdge(palette)
                .mekaHoverLift()
                .staggeredAppear(firstIndex)
                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
        }
        .animation(MekaMotion.expand(reduced: reduceMotion), value: model.mailFinds == nil)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: model.mailFinds?.rows.map(\.id) ?? [])
        .animation(MekaMotion.expand(reduced: reduceMotion), value: open)
    }
}

private struct MailFindRowView: View {
    let row: MailFindRow
    let palette: MekaPalette
    let add: () -> Void
    let notNeeded: () -> Void
    let wait: (Int32) -> Void
    @Environment(\.mekaReduceMotion) private var reduceMotion
    /// Follow-up radar, slice 3: "Wait 3 days ▾" unfolds the chips for how long he waits for this person's replies.
    @State private var waitOpen = false

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                HStack(spacing: MekaSpace.xs) {
                    Text(row.title).font(MekaType.body).foregroundStyle(palette.textPrimary).lineLimit(1)
                    if row.business {
                        Text(MailNeedsRules.shared.BUSINESS_CHIP)
                            .font(MekaType.itemMeta).foregroundStyle(palette.accent)
                            .padding(.horizontal, MekaSpace.xs).padding(.vertical, MekaSpace.xxs)
                            .background(palette.surface, in: Capsule())
                    }
                }
                // Week 9 A13 (g01 14): "Sat 14 Nov 07:40 · / ref ABC123", "£10.99 / a month" wrap at a dot and drop it instead.
                DotListText(text: row.line, style: .body).foregroundStyle(palette.textSecondary)
                Text(row.from).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary).lineLimit(2)
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(row.spoken)
            HStack(spacing: MekaSpace.xs) {
                MailNeedsPill(label: row.addLabel, palette: palette, strong: !NeedsYouPageGold.shared.RENEWAL_ADD_IS_GOLD,
                              spoken: row.addSpoken, action: add)
                MailNeedsPill(label: row.notNeededLabel, palette: palette, quiet: true,
                              spoken: row.notNeededSpoken, action: notNeeded)
                if let pill = row.waitPill {
                    MailNeedsPill(label: pill, palette: palette, quiet: true,
                                  spoken: row.waitSpoken ?? pill, action: { waitOpen.toggle() })
                }
            }
            .padding(.top, MekaSpace.xxs)
            if waitOpen, !row.waits.isEmpty {
                VStack(alignment: .leading, spacing: MekaSpace.xs) {
                    if let heading = row.waitHeading {
                        Text(heading).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary)
                    }
                    HStack(spacing: MekaSpace.xs) {
                        ForEach(row.waits, id: \.days) { c in
                            MailNeedsPill(label: c.label, palette: palette, quiet: !c.chosen, spoken: c.spoken,
                                          action: {
                                              waitOpen = false
                                              if !c.chosen { wait(c.days) }
                                          })
                        }
                    }
                }
                .padding(.top, MekaSpace.xs)
                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
        }
        .animation(MekaMotion.expand(reduced: reduceMotion), value: waitOpen)
    }
}
