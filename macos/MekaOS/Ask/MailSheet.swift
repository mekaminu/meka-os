@preconcurrency import MekaKit
import SwiftUI

/// Ask → More → Settings → Mail on the Mac (Inbox autopilot, slice 1), like the Fold's MailPane: the connected mail
/// accounts with their labels (Personal · Business · Outlook), Reconnect when a sign-in ended, and Connect Gmail /
/// Connect Outlook, which open the provider's own sign-in page in the browser. The rows are the core's
/// `MailAccountRules`; only Strings and the chosen label cross to the core. The list is read again when MEKA comes back
/// to the front, so a connection made in the browser shows at once.
///
/// Motion: the sheet scale-fades (system); a shimmer until the server answers; rows stagger in; each account's title
/// and line cross-fade; a label chip's fill blends with a tick haptic; Connect gives a light haptic; the note under the
/// buttons cross-fades. Reduce Motion: cross-fades.
///
/// Slice 1b: an account whose Google sign-in ends within the day says so in the strong ink with Reconnect; Disconnect on
/// each row unfolds a question in place (expand spring, tick haptic) and Disconnect there (medium haptic) has the
/// server forget the sign-in; the row leaves and the note says where to remove MEKA at the provider as well.
///
/// Slice 3b-2: **Autopilot** on top (its line and Turn off / Turn on, medium haptic) and under each account its tidies
/// with **Undo** (light haptic); an asked Undo cross-fades to "Putting back at the next check…", then the server's note.
/// Reduce Motion: cross-fades only.
struct MailSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    @State private var infoOpen = false

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            // Week 8, A15 (as the Fold's): the page's help is behind the title's ⓘ.
            LifePageHeader(title: MailAccountRules.shared.TITLE,
                           info: LifePageRules.shared.shown(text: MailPageRules.shared.info(view: model.mail)),
                           palette: palette, infoOpen: $infoOpen, showsAdd: false) {}
                .staggeredAppear(0)
            if let view = model.mail {
                // Found and fixing week 5, A13: with nothing connected, the line and its two buttons are one card.
                if let empty = view.emptyLine {
                    EmptyMailPanelView(line: empty, connects: view.connects, palette: palette) { provider, note in
                        Task { await model.connectMail(provider, note: note) }
                    }
                    .staggeredAppear(2)
                }
                // Drafted replies, slice 2: "3 emails need a reply · 2 drafted", or "No emails waiting on you ✓"
                // (walk-through A16: not over the life audit's own "Nothing needs you from 60 days of mail ✓").
                if let line = MailAutoDraftRules.shared.shownLine(line: view.repliesLine,
                                                                  auditSummary: view.rows.isEmpty ? nil : model.lifeAudit?.summary) {
                    Text(LoneWordGlue.shared.kept(line: line)).font(MekaType.itemMeta)
                        .foregroundStyle(MailAutoDraftRules.shared.calm(line: line) ? palette.textSecondary : palette.textPrimary)
                        .contentTransition(.opacity)
                        .animation(MekaMotion.appear(reduced: reduceMotion), value: line)
                        .staggeredAppear(2)
                }
                // Life audit, slice 2: what 60 days of mail turned up, as one review (Review / Hide).
                if !view.rows.isEmpty, let audit = model.lifeAudit {
                    LifeAuditPanelView(review: audit, palette: palette)
                        .staggeredAppear(2)
                }
                if let panel = view.autopilot {
                    // Walk-through week 5, A17 (mail finding g2b 12): Autopilot, Mark tidied mail as read and Mark an
                    // email read when I open it are rows with a menu of On · Off, as the Fold's rows and sheets (synced).
                    ForEach(MailChoiceRules.shared.SWITCHES, id: \.self) { key in
                        if let row = MailChoiceRules.shared.switchRow(key: key, p: panel),
                           let sheet = MailChoiceRules.shared.switchSheet(key: key, p: panel) {
                            MailChoicePanelView(row: row, sheet: sheet, palette: palette,
                                                under: said(key, under: MailChoiceRules.shared.switchUnder(key: key, p: panel))) { name in
                                guard let on = MailChoiceRules.shared.switchNamed(key: key, p: panel, name: name)?.boolValue else { return }
                                switch key {
                                case MailChoiceRules.shared.AUTOPILOT: Task { await model.setMailAutopilot(on) }
                                case MailChoiceRules.shared.MARK_READ: Task { await model.setMailMarkRead(on) }
                                default: Task { await model.setMailReaderMarksRead(on) }
                                }
                            }
                            .staggeredAppear(2)
                        }
                    }
                    // Slice 7: when the ten-minute inbox comes (synced with the Fold).
                    if let key = model.mailMomentKey {
                        let t = MailMomentTime.companion.of(key: key) ?? MailMomentTime.morning
                        MailChoicePanelView(row: MailChoiceRules.shared.momentRow(t: t), sheet: MailChoiceRules.shared.momentSheet(t: t), palette: palette,
                                            under: said(MailChoiceRules.shared.MOMENT)) { name in
                            guard let picked = MailChoiceRules.shared.moment(name: name)?.key else { return }
                            Task { await model.setMailMomentKey(picked) }
                        }
                        .staggeredAppear(2)
                    }
                    // Slice 3f: which orders put a warranty's end on Renewals (synced with the Fold).
                    if let key = model.mailWarrantyKey {
                        let w = MailWarrantyLevel.companion.of(key: key) ?? MailWarrantyLevel.hundred
                        MailChoicePanelView(row: MailChoiceRules.shared.warrantyRow(w: w), sheet: MailChoiceRules.shared.warrantySheet(w: w), palette: palette,
                                            under: said(MailChoiceRules.shared.WARRANTY)) { name in
                            guard let picked = MailChoiceRules.shared.warranty(name: name)?.key else { return }
                            Task { await model.setMailWarrantyKey(picked) }
                        }
                        .staggeredAppear(2)
                    }
                    // Follow-up radar, slice 4: everyone he set his own chase wait for (synced with the Fold).
                    if let waits = model.followUpWaits {
                        WaitsPanelView(panel: waits, palette: palette, said: said(MailChoiceRules.shared.WAITS),
                                       canUndo: model.followUpWaitUndo, onUndo: { Task { await model.undoFollowUpWaitChange() } },
                                       onUsual: { days in Task { await model.setUsualFollowUpWait(days: days) } }) { id, days in
                            Task { await model.changeFollowUpWait(id, days: days) }
                        }
                        .staggeredAppear(2)
                    }
                }
                // Meeting prep, slice 2: how early the prep comes, or Off (synced with the Fold; works without mail).
                if let key = model.meetingPrepLeadKey {
                    let l = MeetingPrepLead.companion.of(key: key) ?? MeetingPrepLead.fifteen
                    MailChoicePanelView(row: MailChoiceRules.shared.prepRow(l: l), sheet: MailChoiceRules.shared.prepSheet(l: l), palette: palette,
                                            under: said(MailChoiceRules.shared.PREP)) { name in
                        guard let picked = MailChoiceRules.shared.prep(name: name)?.key else { return }
                        Task { await model.setMeetingPrepLeadKey(picked) }
                    }
                    .staggeredAppear(2)
                }
                ForEach(Array(view.rows.enumerated()), id: \.element.email) { i, row in
                    MailAccountRowView(row: row, palette: palette,
                                       reconnectGold: MailPageGold.shared.reconnectIsGold(v: view, row: Int32(i)),
                                       approveGold: MailPageGold.shared.approveIsGold(v: view, row: Int32(i)), onReconnect: {
                        guard let c = view.connects.first(where: { $0.provider == row.provider }) else { return }
                        let provider = c.provider, note = c.note
                        Task { await model.connectMail(provider, note: note) }
                    }, onLabel: { label in
                        let provider = row.provider, email = row.email
                        Task { await model.setMailLabel(provider: provider, email: email, label: label) }
                    }, onDisconnect: {
                        let provider = row.provider, email = row.email
                        Task { await model.disconnectMail(provider: provider, email: email) }
                    }, onUndo: { id in
                        Task { await model.undoMailTidy(id) }
                    }, onUnsubscribe: { id in
                        Task { await model.unsubscribeMailSender(id) }
                    }, onRule: { id, rule in
                        Task { await model.setMailSenderRule(id, rule: rule) }
                    }, onApprove: { id, yes in
                        Task { await model.approveMailBacklog(id, approve: yes) }
                    }, onDeleteData: {
                        let provider = row.provider, email = row.email
                        Task { await model.disconnectMail(provider: provider, email: email, deleteData: true) }
                    })
                    .staggeredAppear(i + 3)
                }
                // Inbox fixes, slice 5: every sender with his own rule, once, under the accounts.
                if let line = view.rulesLine {
                    RulesPanelView(line: line, rules: view.rules, palette: palette) { id, sets in
                        Task { await model.setMailSenderRule(id, rule: sets) }
                    }
                    .staggeredAppear(view.rows.count + 3)
                    .transition(.opacity)
                }
                // Week 9 A11 (g02 7): "Still to connect…" and the Connect pills are one raised card, not loose under the
                // accounts (`MailAccountRules.connectCardShown`); with nothing connected the empty card holds the buttons.
                if MailAccountRules.shared.connectCardShown(v: view) {
                    StillToConnectPanelView(view: view, palette: palette) { provider, note in
                        Task { await model.connectMail(provider, note: note) }
                    }
                    .staggeredAppear(view.rows.count + 4)
                    .padding(.top, MekaSpace.xs)
                }
            } else if model.mailOffline {
                // Week 9, A7 (g02 5): one card with its line and Try again, not a loose red sentence.
                OfflineMailPanelView(palette: palette) { Task { await model.loadMail() } }
                    .staggeredAppear(2)
            } else {
                SkeletonRows(count: 2, rowHeight: 56, palette: palette)
            }
            // Week 8, A13: what an account's click did, or why it couldn't, is a card, not loose lines.
            MailFootCard(said: MailChoiceRules.shared.saidAtFoot(note: model.mailNote, at: model.mailNoteAt), problem: model.mailMessage, palette: palette)
            HStack {
                Spacer()
                Button("Done") { dismiss() }.keyboardShortcut(.defaultAction)
            }
            .padding(.top, MekaSpace.m)
        }
        .padding(MekaSpace.l)
        .frame(width: 460)
        .background(palette.surface)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.mailNote)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.mailMessage)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.mail?.rows.map(\.title) ?? [])
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.mail?.rows.map(\.sortedLine) ?? [])
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.mail?.rows.map(\.tidyLine) ?? [])
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.mail?.rows.map { $0.backlog?.line ?? "" } ?? [])
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.mail?.rows.map { $0.tidies.map { $0.state ?? "" } } ?? [])
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.mail?.autopilot?.line)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.mail?.rows.map { $0.senders.map { $0.state ?? "" } } ?? [])
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.mail?.rows.map { $0.senders.map { $0.ruleLine ?? "" } } ?? [])
        .animation(MekaMotion.expand(reduced: reduceMotion), value: model.mail?.rules.map(\.id) ?? [])
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.mail?.autopilot?.markRead)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: model.followUpWaits?.rows.map(\.id) ?? [])
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.followUpWaitUndo)
        .task { await model.loadMail(); await model.loadLifeAudit(); await model.loadMailMomentKey(); await model.loadMailWarrantyKey(); await model.loadMeetingPrepLeadKey(); await model.loadFollowUpWaits() }
        .onReceive(NotificationCenter.default.publisher(for: NSApplication.didBecomeActiveNotification)) { _ in
            Task { await model.loadMail(); await model.loadLifeAudit() }
        }
    }
}

private extension MailSheet {
    /// The line inside setting `key`'s card: what its last choice did, else its standing line (week 8, A13).
    func said(_ key: String, under: String? = nil) -> String? {
        MailChoiceRules.shared.saidUnder(key: key, note: model.mailNote, at: model.mailNoteAt, under: under)
    }
}

/// What the last click on an account did and why one couldn't, in one card; nothing while there is neither.
private struct MailFootCard: View {
    let said: String?
    let problem: String?
    let palette: MekaPalette

    var body: some View {
        if said != nil || problem != nil {
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                if let said {
                    Text(LoneWordGlue.shared.kept(line: said)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                        .contentTransition(.opacity)
                }
                if let problem {
                    Text(LoneWordGlue.shared.kept(line: problem)).font(MekaType.caption).foregroundStyle(palette.critical)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
            .padding(MekaSpace.m)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surfaceRaised))
            .lightCardEdge(palette)
            .transition(.opacity)
        }
    }
}

/// Life audit, slice 2: the closed card says what the mail turned up in one line with Review; open, what was read, then
/// one line per finding (each saying where it lives) staggering in on the expand spring, clear lines quieter, and the
/// foot. Read-only: nothing here acts. Reduce Motion: cross-fades.
/// Walk-through 2026-12-01 A16: one Connect button is filled gold (the first, with nothing connected, `MailConnect.gold`);
/// the others are outlined. Walk-through 2026-12-06 A15: outlined in the strong ink, so the page keeps one gold.
private struct MailConnectButton: View {
    let connect: MailConnect
    let gold: Bool
    let palette: MekaPalette
    let action: () -> Void

    var body: some View {
        Button(connect.label, action: action)
            .buttonStyle(MekaPressStyle())
            .font(MekaType.itemMeta)
            .foregroundStyle(gold ? palette.onAccent : palette.textPrimary)
            .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
            .background(gold ? palette.accent : palette.surface, in: Capsule())
            .overlay(Capsule().stroke(palette.textPrimary, lineWidth: gold ? 0 : 1))
    }
}

/// Nothing connected: the empty line and Connect Gmail · Connect Outlook in one raised card.
private struct EmptyMailPanelView: View {
    let line: String
    let connects: [MailConnect]
    let palette: MekaPalette
    let onConnect: (String, String) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(LoneWordGlue.shared.kept(line: line)).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
            HStack(spacing: MekaSpace.xs) {
                ForEach(connects, id: \.provider) { c in
                    MailConnectButton(connect: c, gold: c.gold, palette: palette) { onConnect(c.provider, c.note) }
                }
            }
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surfaceRaised))
        .lightCardEdge(palette)
    }
}

/// Week 9 A11 (g02 7): with an account connected, what's still to connect over its Connect pills, in one raised card.
private struct StillToConnectPanelView: View {
    let view: MailAccountsView
    let palette: MekaPalette
    let onConnect: (String, String) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: CGFloat(MailAccountRules.shared.CONNECT_CARD_GAP_DP)) {
            if let left = view.toConnect {
                Text(LoneWordGlue.shared.kept(line: left)).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            HStack(spacing: MekaSpace.xs) {
                ForEach(view.connects, id: \.provider) { c in
                    MailConnectButton(connect: c, gold: MailPageGold.shared.connectIsGold(v: view, c: c), palette: palette) {
                        onConnect(c.provider, c.note)
                    }
                }
            }
        }
        .padding(CGFloat(MailAccountRules.shared.CONNECT_CARD_PAD_DP))
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surfaceRaised))
        .lightCardEdge(palette)
        .accessibilityIdentifier("mail-connect-card")
    }
}

/// Week 9, A7 (g02 5): the accounts couldn't be read: the line and Try again (the sheet's one gold) in one raised card.
private struct OfflineMailPanelView: View {
    let palette: MekaPalette
    let onTryAgain: () -> Void

    var body: some View {
        let gold = MailPageGold.shared.TRY_AGAIN_IS_GOLD
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(LoneWordGlue.shared.kept(line: MailAccountRules.shared.OFFLINE_CARD)).font(MekaType.itemMeta)
                .foregroundStyle(palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
            Button(MailAccountRules.shared.TRY_AGAIN, action: onTryAgain)
                .buttonStyle(MekaPressStyle())
                .font(MekaType.itemMeta)
                .foregroundStyle(gold ? palette.onAccent : palette.textPrimary)
                .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                .background(gold ? palette.accent : palette.surface, in: Capsule())
                .overlay(Capsule().stroke(palette.textPrimary, lineWidth: gold ? 0 : 1))
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surfaceRaised))
        .lightCardEdge(palette)
    }
}

private struct LifeAuditPanelView: View {
    let review: LifeAuditReview
    let palette: MekaPalette
    @State private var expanded = false
    @Environment(\.mekaReduceMotion) private var reduceMotion

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            HStack(alignment: .center, spacing: MekaSpace.xs) {
                VStack(alignment: .leading, spacing: 0) {
                    Text(review.title).font(MekaType.body).foregroundStyle(palette.textPrimary)
                    Text(review.summary).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                        .contentTransition(.opacity)
                }
                .accessibilityElement(children: .combine)
                Spacer(minLength: MekaSpace.xs)
                Button(expanded ? LifeAuditReviewRules.shared.CLOSE : LifeAuditReviewRules.shared.OPEN) {
                    MekaHaptics.tick()
                    withAnimation(MekaMotion.expand(reduced: reduceMotion)) { expanded.toggle() }
                }
                .buttonStyle(MekaPressStyle())
                .font(MekaType.itemMeta)
                .foregroundStyle(MailPageGold.shared.REVIEW_IS_GOLD ? palette.accent : palette.textPrimary)
                .padding(.horizontal, MekaSpace.xs)
                .padding(.vertical, MekaSpace.xxs)
                .background(Capsule().fill(palette.hairline))
                .accessibilityLabel(expanded ? "Hide the life audit" : "Review the life audit")
            }
            if expanded {
                VStack(alignment: .leading, spacing: MekaSpace.xs) {
                    Text("Read: " + review.read).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                        .fixedSize(horizontal: false, vertical: true)
                        .staggeredAppear(0)
                    ForEach(Array(review.lines.enumerated()), id: \.element.key) { i, l in
                        VStack(alignment: .leading, spacing: 0) {
                            Text(l.title).font(MekaType.body).foregroundStyle(l.clear ? palette.textSecondary : palette.textPrimary)
                            Text(l.line).font(MekaType.caption).foregroundStyle(l.clear ? palette.textTertiary : palette.textSecondary)
                                .fixedSize(horizontal: false, vertical: true)
                                .contentTransition(.opacity)
                            Text(l.place).font(MekaType.caption).foregroundStyle(palette.textPrimary)
                        }
                        .accessibilityElement(children: .ignore)
                        .accessibilityLabel(l.spoken)
                        .staggeredAppear(i + 1)
                    }
                    Text(review.foot).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                        .fixedSize(horizontal: false, vertical: true)
                        .staggeredAppear(review.lines.count + 1)
                }
                .transition(.opacity)
            }
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surfaceRaised))
        .lightCardEdge(palette)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: review.summary)
    }
}

/// Walk-through week 5, A17 (no open chip rows): the ten-minute inbox, meeting prep and warranty reminders are each one
/// card row saying what's chosen, a menu of the choices built from the core's sheet (the one in use ticked). A pick
/// sends only the choice's name (a String) back; the caller maps it to the setting's key. Synced with the Fold.
private struct MailChoicePanelView: View {
    let row: NotifyChoiceRow
    let sheet: NotifyChoiceSheet
    let palette: MekaPalette
    /// A line inside the card, under the row (what the last choice did, or paused Autopilot's reason), or nil.
    var under: String? = nil
    /// The panel's own fill: the page's surface, or the raised card's when it is that card's head (Chase waits, week 10 A10).
    var raised: Bool = false
    let onPick: (String) -> Void
    @Environment(\.mekaReduceMotion) private var reduceMotion

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            choiceRow
            if let under {
                Text(LoneWordGlue.shared.kept(line: under)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    .fixedSize(horizontal: false, vertical: true)
                    .contentTransition(.opacity)
                    .transition(.opacity)
            }
        }
        // Week 8, A13: the line sits inside the row's card, not loose under it.
        .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(raised ? palette.surfaceRaised : palette.surface))
        .animation(MekaMotion.appear(reduced: reduceMotion), value: under)
    }

    private var choiceRow: some View {
        let lit = sheet.choices.first(where: { $0.lit })?.name ?? ""
        return HStack(spacing: MekaSpace.xs) {
            Text(LoneWordGlue.shared.kept(line: row.title)).font(MekaType.body).foregroundStyle(palette.textPrimary)
            Spacer(minLength: MekaSpace.xs)
            Picker(row.title, selection: Binding(get: { lit }, set: { name in if name != lit { onPick(name) } })) {
                ForEach(sheet.choices, id: \.name) { c in Text(c.label).tag(c.name) }
            }
            .labelsHidden().pickerStyle(.menu).fixedSize()
            .help(LoneWordGlue.shared.kept(line: sheet.note))
        }
        .accessibilityElement(children: .contain)
        .accessibilityLabel(row.spoken)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: row.value)
    }
}

/// Follow-up radar, slice 4: Chase waits — the usual wait, then one card row per person he set his own for. Walk-through
/// week 5, A17 (no open chip rows): each row is "Sam Taylor" · a menu of 1 day … 2 weeks and Back to usual built from
/// the core's sheet (the one in use ticked). Rows enter and leave on the expand spring; lines cross-fade. Only the id (a
/// String) and the number go back to the model.
private struct WaitsPanelView: View {
    let panel: FollowUpWaitsPanel
    let palette: MekaPalette
    /// What the last change did, and whether it can be undone: both sit inside the card (week 8, A13).
    let said: String?
    let canUndo: Bool
    let onUndo: () -> Void
    let onUsual: (Int32) -> Void
    let onPick: (String, Int32) -> Void
    @Environment(\.mekaReduceMotion) private var reduceMotion

    var body: some View {
        // Found and fixing week 10, A10 (g03 5): the head is the card's top edge to edge, its words in line with the
        // sibling rows'; a padded body under it only while it holds a person's wait, what the last change did or Undo
        // (before, a padded card round an inset head left an empty band under "For everyone, before a chase").
        let hasBody = FollowUpWaitsRules.shared.bodyShown(panel: panel, said: said, canUndo: canUndo)
        VStack(alignment: .leading, spacing: 0) {
            // Found and fixing week 9, A14 (g02 11): the head read like a row with nothing to choose. It is one now:
            // "Chase waits" · a menu of the usual wait for everyone he hasn't set his own for, with whom it covers under it.
            let usual = panel.usualDays
            MailChoicePanelView(row: panel.usualRow, sheet: panel.usualSheet, palette: palette, under: panel.line, raised: true) { name in
                guard let days = FollowUpWaitsRules.shared.usualNamed(name: name)?.int32Value, days != usual else { return }
                onUsual(days)
            }
            if hasBody {
                VStack(alignment: .leading, spacing: MekaSpace.xs) {
                    ForEach(panel.rows, id: \.id) { r in
                        let id = r.id, current = r.days
                        MailChoicePanelView(row: r.choiceRow, sheet: r.sheet, palette: palette) { name in
                            guard let days = FollowUpWaitsRules.shared.daysNamed(name: name)?.int32Value, days != current else { return }
                            onPick(id, days)
                        }
                        .transition(.opacity)
                    }
                    if let said {
                        Text(LoneWordGlue.shared.kept(line: said)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                            .fixedSize(horizontal: false, vertical: true)
                            .contentTransition(.opacity)
                            .transition(.opacity)
                    }
                    if canUndo {
                        Button("Undo", action: onUndo)
                            .mekaSlimPill(palette.textPrimary, fill: palette.surface)
                            .accessibilityLabel("Undo the last chase wait change")
                            .transition(.opacity)
                    }
                }
                .padding(.horizontal, MekaSpace.m).padding(.top, MekaSpace.xxs).padding(.bottom, MekaSpace.m)
                .transition(.opacity)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surfaceRaised))
        .lightCardEdge(palette)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: panel.rows.map { $0.choiceRow.value })
        .animation(MekaMotion.appear(reduced: reduceMotion), value: said)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: canUndo)
    }
}

/// Inbox fixes, slice 5: "Your rules" once for every account, each with Let Autopilot decide (only Strings cross).
private struct RulesPanelView: View {
    let line: String
    let rules: [MailRuleRow]
    let palette: MekaPalette
    let onRule: (String, String) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(line).font(MekaType.body).foregroundStyle(palette.textPrimary)
                .contentTransition(.opacity)
            ForEach(rules, id: \.id) { r in
                HStack(alignment: .center) {
                    VStack(alignment: .leading, spacing: 0) {
                        Text(r.name).font(MekaType.body).foregroundStyle(palette.textPrimary).lineLimit(1)
                        Text(r.line).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    .accessibilityElement(children: .ignore)
                    .accessibilityLabel(r.spoken)
                    Spacer()
                    let id = r.id, sets = r.sets
                    Button(r.action) { onRule(id, sets) }
                        .mekaSlimPill(palette.textPrimary, fill: palette.surface)
                }
                .padding(.top, MekaSpace.xxs)
                .transition(.opacity)
            }
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surfaceRaised))
        .lightCardEdge(palette)
    }
}

private struct MailAccountRowView: View {
    let row: MailAccountRow
    let palette: MekaPalette
    /// Walk-through 2026-12-06 A15: whether this account's Reconnect or Approve is the page's one gold (MailPageGold).
    var reconnectGold = false
    var approveGold = false
    let onReconnect: () -> Void
    let onLabel: (MailLabel) -> Void
    let onDisconnect: () -> Void
    let onUndo: (String) -> Void
    var onUnsubscribe: (String) -> Void = { _ in }
    var onRule: (String, String) -> Void = { _, _ in }
    var onApprove: (String, Bool) -> Void = { _, _ in }
    var onDeleteData: () -> Void = {}
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @Environment(\.openURL) private var openURL
    @State private var asking = false
    @State private var allSenders = false

    /// One sender: its name, "example.com · 8 emails · last Mon 12 Oct", Unsubscribe (or Open page), and the state once asked.
    /// Walk-through week 5, A17: "Label" with a menu of Personal · Business, each saying what it does (week 9, A7: Outlook is
    /// where mail comes from, so an Outlook account reads Personal and Personal keeps its Outlook label).
    private var labelRow: some View {
        let label = row.label
        let shown = MailLabelChoiceRules.shared.row(label: label)
        let sheet = MailLabelChoiceRules.shared.sheet(label: label)
        return HStack(spacing: MekaSpace.xs) {
            Text(shown.title).font(MekaType.caption).foregroundStyle(palette.textSecondary)
            Picker(sheet.title, selection: Binding(get: { MailLabelChoiceRules.shared.purpose(label: label).name }, set: { name in
                if let picked = MailLabelChoiceRules.shared.named(label: label, provider: row.provider, name: name) { onLabel(picked) }
            })) {
                ForEach(sheet.choices, id: \.name) { c in Text("\(c.label) · \(c.line)").tag(c.name) }
            }
            .pickerStyle(.menu)
            .labelsHidden()
            .fixedSize()
            .help(LoneWordGlue.shared.kept(line: sheet.note))
            .accessibilityLabel(shown.spoken)
        }
        .font(MekaType.caption)
    }

    @ViewBuilder private func senderLine(_ s: MailSenderRow) -> some View {
        HStack(alignment: .center) {
            VStack(alignment: .leading, spacing: 0) {
                Text(s.name).font(MekaType.body).foregroundStyle(s.done ? palette.textTertiary : palette.textPrimary)
                if !s.line.isEmpty {
                    Text(s.line).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                }
                if let state = s.state {
                    Text(state).font(MekaType.caption).foregroundStyle(s.done ? palette.textPrimary : palette.textSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                        .contentTransition(.opacity)
                        .transition(.opacity)
                }
                // Completeness: his rule for the sender, and the action that sets or takes it off.
                if let rule = s.ruleLine {
                    Text(rule).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                        .transition(.opacity)
                }
                let id = s.id, sets = s.ruleSets
                Button(s.ruleAction) { onRule(id, sets) }
                    .mekaSlimPill(palette.textPrimary, fill: palette.surface)
                    .contentTransition(.opacity)
            }
            Spacer()
            if let link = s.link, let url = URL(string: link) {
                Button(MailSenderPanelRules.shared.OPEN) { openURL(url) }
                    .mekaSlimPill(palette.textPrimary, fill: palette.surface)
            } else if s.canUnsubscribe {
                let id = s.id
                Button(MailSenderPanelRules.shared.UNSUBSCRIBE) { onUnsubscribe(id) }
                    .mekaSlimPill(palette.textPrimary, fill: palette.surface)
            }
        }
        .padding(.top, MekaSpace.xxs)
        .transition(.opacity)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            HStack {
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text(row.title).font(MekaType.body).foregroundStyle(palette.textPrimary)
                        .contentTransition(.opacity)
                    Text(row.email).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                }
                Spacer()
                if row.needsReconnect {
                    Button("Reconnect", action: onReconnect)
                        .mekaSlimPill(reconnectGold ? palette.onAccent : palette.textPrimary, fill: reconnectGold ? palette.accent : palette.surface)
                }
            }
            Text(LoneWordGlue.shared.kept(line: row.line)).font(MekaType.caption)
                .foregroundStyle(row.ending ? palette.textPrimary : row.needsReconnect ? palette.critical : palette.textTertiary)
                .contentTransition(.opacity)
            // Slice 2a: what the rules made of the inbox, once the server has sorted the account.
            if let sorted = row.sortedLine {
                Text(LoneWordGlue.shared.kept(line: sorted)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    .contentTransition(.opacity)
                    .transition(.opacity)
            }
            // Slice 3a: Autopilot's dry run, what it would tidy (nothing moves yet).
            if let tidy = row.tidyLine {
                Text(LoneWordGlue.shared.kept(line: tidy)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    .contentTransition(.opacity)
                    .transition(.opacity)
            }
            // Slice 3b-2: what Autopilot tidied here, newest first, each with Undo.
            ForEach(row.tidies, id: \.id) { t in
                // Found and fixing week 9, A5 (g02 4): Undo level with the tidy's headline, and what moved wraps between
                // whole parts, never "· 2" over "junk emails → Trash".
                HStack(alignment: .top) {
                    VStack(alignment: .leading, spacing: 0) {
                        Text("\(t.time) · \(t.summary)").font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        if let detail = t.detail {
                            Text(LoneWordGlue.shared.partHeld(line: detail)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                                .fixedSize(horizontal: false, vertical: true)
                        }
                        if let state = t.state {
                            Text(state).font(MekaType.caption).foregroundStyle(palette.textPrimary)
                                .contentTransition(.opacity)
                                .transition(.opacity)
                        }
                    }
                    Spacer()
                    if t.canUndo {
                        let id = t.id
                        Button(MailAutopilotPanelRules.shared.UNDO) { onUndo(id) }
                            .mekaSlimPill(palette.textPrimary, fill: palette.surface)
                    }
                }
                .padding(.top, MekaSpace.xxs)
                .transition(.opacity)
            }
            // Slice 5a: who sends the newsletters and promos, each with Unsubscribe (done at Navilife's next check).
            if let line = row.sendersLine {
                Text(MailSenderPanelRules.shared.TITLE).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    .padding(.top, MekaSpace.xs)
                Text(line).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                ForEach(allSenders ? row.senders : Array(row.senders.prefix(3)), id: \.id) { s in
                    senderLine(s)
                }
                if row.senders.count > 3 {
                    Button(allSenders ? "Show fewer" : "Show \(row.senders.count - 3) more") {
                        MekaHaptics.tick()
                        withAnimation(MekaMotion.expand(reduced: reduceMotion)) { allSenders.toggle() }
                    }
                    .buttonStyle(MekaPressStyle())
                    .font(MekaType.caption)
                    .foregroundStyle(palette.textPrimary)
                }
            }
            // Slice 8a: the backlog clean-up's plan for the older mail already in the inbox (nothing moves yet).
            if let b = row.backlog {
                VStack(alignment: .leading, spacing: 0) {
                    Text(b.title).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    Text(b.line).font(MekaType.caption)
                        .foregroundStyle(b.ready ? palette.textPrimary : palette.textTertiary)
                        .contentTransition(.opacity)
                    if let detail = b.detail {
                        Text(detail).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    Text(b.note).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    // Slice 8b: Approve (the plan is final), Cancel (approved, nothing moved yet), Undo (the clean-up's tidy).
                    if let id = b.approveId {
                        Button(MailBacklogRules.shared.APPROVE) { onApprove(id, true) }
                            .mekaSlimPill(approveGold ? palette.accent : palette.textPrimary, fill: palette.surface)
                            .padding(.top, MekaSpace.xxs)
                            .transition(.opacity)
                    } else if let id = b.cancelId {
                        Button(MailBacklogRules.shared.CANCEL) { onApprove(id, false) }
                            .mekaSlimPill(palette.textSecondary, fill: palette.surface)
                            .padding(.top, MekaSpace.xxs)
                            .transition(.opacity)
                    } else if let id = b.undoId {
                        Button(MailBacklogRules.shared.UNDO) { onUndo(id) }
                            .mekaSlimPill(palette.textPrimary, fill: palette.surface)
                            .padding(.top, MekaSpace.xxs)
                            .transition(.opacity)
                    }
                }
                .padding(.top, MekaSpace.xs)
                .accessibilityElement(children: .combine)
                .transition(.opacity)
            }
            HStack(spacing: MekaSpace.xs) {
                // Walk-through week 5, A17: a "Label" row with a menu of the same choices the Fold's sheet has, each
                // saying what that label does, not an open row of label buttons.
                labelRow
                Spacer()
                Button(MailAccountRules.shared.DISCONNECT) {
                    MekaHaptics.tick()
                    withAnimation(MekaMotion.expand(reduced: reduceMotion)) { asking.toggle() }
                }
                // Never squeezed onto two lines by the chips (the Fold's Mail shots, quality gate slice 31).
                .mekaSlimPill(palette.textSecondary, fill: palette.surface)
            }
            .padding(.top, MekaSpace.xs)
            if asking {
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text(MailAccountRules.shared.disconnectAsk(row: row)).font(MekaType.caption)
                        .foregroundStyle(palette.textSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                    HStack(spacing: MekaSpace.xs) {
                        Button(MailAccountRules.shared.DISCONNECT) {
                            asking = false
                            onDisconnect()
                        }
                        .mekaSlimPill(palette.critical, fill: palette.surface)
                        Button(MailAccountRules.shared.KEEP) {
                            MekaHaptics.tick()
                            withAnimation(MekaMotion.expand(reduced: reduceMotion)) { asking = false }
                        }
                        .mekaSlimPill(palette.textPrimary, fill: palette.surface)
                    }
                    // Completeness: Delete mail data per account, the heavier choice, with what it clears and keeps.
                    Text(MailAccountRules.shared.DELETE_DATA_LINE).font(MekaType.caption)
                        .foregroundStyle(palette.textTertiary)
                        .fixedSize(horizontal: false, vertical: true)
                    Button(MailAccountRules.shared.DELETE_DATA) {
                        asking = false
                        onDeleteData()
                    }
                    .mekaSlimPill(palette.critical, fill: palette.surface)
                }
                .padding(.top, MekaSpace.xs)
                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
        }
        .padding(MekaSpace.m)
        .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surfaceRaised))
        .lightCardEdge(palette)
    }
}
