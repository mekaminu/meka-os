@preconcurrency import MekaKit
@testable import MekaOS
import XCTest

/// Needs you grouped and folding on the Mac (slice 4): the boxes' heads and groups come from the core's
/// NeedsYouGroupRules as on the Fold; what he leaves open is kept on this Mac; long groups page five at a time.
final class MacNeedsYouGroupsTests: XCTestCase {
    private func facts(decide: Int32 = 0, foot: String? = nil, messages: [String] = [], fyi: [String] = [],
                       mail: Bool = false, mailRows: Int32 = 0, school: Int32 = 0, scams: Int32 = 0) -> NeedsYouGroupFacts {
        NeedsYouGroupFacts(decideCount: decide, decidePeek: decide > 0 ? "\(decide) tasks" : "", afterWorkFoot: foot,
                           messages: messages, fyi: fyi, chatsCount: 0, chatsPeek: "", mailAny: mail, mailCount: mail ? 3 : 0,
                           mailPeek: mail ? "Sam" : "", mailRows: mailRows, renewals: nil, tidiedAny: false, tidiedCount: 0,
                           tidiedPeek: "", schoolCount: school, schoolPeek: school > 0 ? "Christmas fair" : "",
                           scamCount: scams, scamPeek: scams > 0 ? "Invest Co" : "")
    }

    @MainActor
    func testToDecideAndMessagesOpenFirstAndWhatHeLeavesOpenIsKept() {
        XCTAssertEqual(NeedsYouOpenGroups.decode(nil), [NeedsYouGroup.school, NeedsYouGroup.decide, NeedsYouGroup.messages])
        let kept = NeedsYouOpenGroups.encode([NeedsYouGroup.fyi, NeedsYouGroup.mail])
        XCTAssertEqual(kept, "fyi,mail,school-closed")
        XCTAssertEqual(NeedsYouOpenGroups.decode(kept), [NeedsYouGroup.fyi, NeedsYouGroup.mail])
        XCTAssertEqual(NeedsYouOpenGroups.decode(NeedsYouOpenGroups.encode([])), [])
    }

    /// School emails first, slice 1b: From the school leads the boxes with its count and the subtitle counts it; the
    /// Decide chip counts only To decide (week 9, A7), with a school email alone it is a bare "Decide".
    @MainActor
    func testTheSchoolsEmailsComeFirst() {
        let f = facts(decide: 1, mail: true, school: 2)
        XCTAssertEqual(NeedsYouGroupRules.shared.present(facts: f, filter: .all).map(\.id), ["school", "decide", "mail"])
        let head = NeedsYouGroupRules.shared.headOf(group: .school, facts: f, open: [], msgPage: 0, fyiPage: 0, mailPage: 0)
        XCTAssertEqual(head.title, "From the school")
        XCTAssertEqual(head.count, "2")
        XCTAssertEqual(head.peek, "Christmas fair")
        XCTAssertEqual(NeedsYouGroup.school.symbol, "graduationcap")
        let counts = NeedsYouHeaderCounts(decide: 1, chats: [], mail: 3, school: 2)
        XCTAssertEqual(counts.subtitle, "2 from the school · 1 to decide · 3 mail")
        XCTAssertEqual(counts.chips[1].label, "Decide 1")
        XCTAssertEqual(NeedsYouHeaderCounts(decide: 0, chats: [], mail: 0, school: 1).chips[1].label, "Decide")
    }

    @MainActor
    func testOnlyGroupsWithSomethingInThemShowAndAChipShowsItsOwn() {
        let f = facts(decide: 2, messages: ["Alex"], fyi: ["Sam"], mail: true)
        XCTAssertEqual(NeedsYouGroupRules.shared.present(facts: f, filter: .all).map(\.id), ["decide", "msgs", "fyi", "mail"])
        XCTAssertEqual(NeedsYouGroupRules.shared.present(facts: f, filter: .fyi).map(\.id), ["fyi"])
        let opened = NeedsYouGroupRules.shared.pick(open: [], filter: .mail)
        XCTAssertTrue(opened.contains(NeedsYouGroup.mail))
    }

    @MainActor
    func testHeadsSayTheirCountAndPeekAndOpenAllClosesThemAll() {
        let names = (1...7).map { "Person \($0)" }
        let f = facts(foot: "While you were at work · 2 people ›", messages: names)
        let closed = NeedsYouGroupRules.shared.headOf(group: .messages, facts: f, open: [], msgPage: 0, fyiPage: 0, mailPage: 0)
        XCTAssertEqual(closed.count, "7")
        XCTAssertEqual(closed.peek, "Person 1, Person 2, Person 3, Person 4 + 3 more")
        XCTAssertFalse(closed.open)
        let open = NeedsYouGroupRules.shared.headOf(group: .messages, facts: f, open: [NeedsYouGroup.messages],
                                                    msgPage: 0, fyiPage: 0, mailPage: 0)
        // Walk-through 2026-12-01 A20: the pager at the box's foot says "1–5 of 7"; the head no longer repeats it.
        XCTAssertEqual(open.peek, "")
        XCTAssertTrue(open.spoken.hasSuffix("Showing 1–5 of 7."))
        let decide = NeedsYouGroupRules.shared.headOf(group: .decide, facts: f, open: [], msgPage: 0, fyiPage: 0, mailPage: 0)
        XCTAssertEqual(decide.peek, "While you were at work · 2 people")
        let shown = [NeedsYouGroup.decide, NeedsYouGroup.messages]
        XCTAssertEqual(NeedsYouGroupRules.shared.allLabel(open: [NeedsYouGroup.decide], shown: shown), "Close all")
        XCTAssertEqual(NeedsYouGroupRules.shared.all(open: [NeedsYouGroup.decide], shown: shown), [])
        XCTAssertEqual(NeedsYouGroupRules.shared.allLabel(open: [], shown: shown), "Open all")
    }

    @MainActor
    func testLongGroupsPageFiveAtATime() {
        let rows = Array(1...12)
        let p = NeedsYouGroupRules.shared.page(total: 12, page: 2, size: NeedsYouGroupRules.shared.PAGE_SIZE)
        XCTAssertEqual(p.label, "11–12 of 12")
        XCTAssertEqual(needsYouPageRows(rows, p), [11, 12])
        XCTAssertTrue(p.hasPrev)
        XCTAssertFalse(p.hasNext)
        XCTAssertEqual(NeedsYouGroup.mail.symbol, "envelope")
    }

    /// Walk-through 2026-12-06 A3: a possible scam is its own box after Mail to answer (never inside Mail tidied today),
    /// with the senders as its peek and the shield in the critical ink.
    @MainActor
    func testPossibleScamsAreTheirOwnBox() {
        let f = facts(mail: true, scams: 1)
        XCTAssertEqual(NeedsYouGroupRules.shared.present(facts: f, filter: .all), [NeedsYouGroup.mail, NeedsYouGroup.scams])
        let head = NeedsYouGroupRules.shared.headOf(group: .scams, facts: f, open: [], msgPage: 0, fyiPage: 0, mailPage: 0)
        XCTAssertEqual(head.title, "Possible scams to check")
        XCTAssertEqual(head.count, "1")
        XCTAssertEqual(head.peek, "Invest Co")
        XCTAssertEqual(NeedsYouGroup.scams.symbol, "exclamationmark.shield")
    }

    /// Slice 4b: Mail to answer pages every email five at a time ("1–5 of 7" in its pager while open), the due ten-minute
    /// inbox is its lead line with Start (gone once it runs), and a thin row's lines come from the core.
    @MainActor
    func testMailToAnswerPagesEveryEmailAndLeadsWithTheTenMinuteInbox() {
        let f = facts(mail: true, mailRows: 7)
        let open = NeedsYouGroupRules.shared.headOf(group: .mail, facts: f, open: [NeedsYouGroup.mail],
                                                    msgPage: 0, fyiPage: 0, mailPage: 1)
        XCTAssertEqual(open.peek, "")
        XCTAssertTrue(open.spoken.hasSuffix("Showing 6–7 of 7."))
        let closed = NeedsYouGroupRules.shared.headOf(group: .mail, facts: f, open: [], msgPage: 0, fyiPage: 0, mailPage: 0)
        XCTAssertEqual(closed.peek, "Sam")
        let running = NeedsYouGroupRules.shared.headOf(group: .mail, facts: facts(mail: true, mailRows: 0),
                                                       open: [NeedsYouGroup.mail], msgPage: 0, fyiPage: 0, mailPage: 0)
        XCTAssertEqual(running.peek, "")
        XCTAssertEqual(NeedsYouGroupRules.shared.mailLead(momentDue: true, running: false), "Ten-minute inbox · one at a time")
        XCTAssertNil(NeedsYouGroupRules.shared.mailLead(momentDue: true, running: true))
        XCTAssertNil(NeedsYouGroupRules.shared.mailLead(momentDue: false, running: false))
        XCTAssertEqual(NeedsYouGroupRules.shared.MAIL_START, "Start")
    }

    /// Walk-through 2026-12-01 A16: To decide has one gold button. Go through steps back while anything waits for an
    /// answer, and only the first answer is gold. Week 7 A15: a later, outlined answer reads in the strong ink, not gold.
    @MainActor
    func testToDecideHasOneGoldButton() {
        XCTAssertTrue(NeedsYouGroupRules.shared.listsLeadGold(decisions: 0))
        XCTAssertFalse(NeedsYouGroupRules.shared.listsLeadGold(decisions: 2))
        XCTAssertTrue(NeedsYouGroupRules.shared.decisionGold(before: 0))
        XCTAssertFalse(NeedsYouGroupRules.shared.decisionGold(before: 1))
        let palette = MekaPalette.dark
        XCTAssertFalse(NeedsYouDecideGold.shared.OUTLINE_IS_GOLD)
        XCTAssertEqual(NeedsYouDecideCardView.ink(.outlined, palette), palette.textPrimary)
        XCTAssertEqual(NeedsYouDecideCardView.outlineInk(palette), palette.textPrimary)
        XCTAssertEqual(NeedsYouDecideCardView.ink(.filled, palette), palette.onAccent)
    }

    /// Week 9 A15 (g01 3): "I'll work from home" sat beside a gold moon; no icon tile is gold.
    @MainActor
    func testNoDecideIconIsGold() {
        let palette = MekaPalette.dark
        XCTAssertFalse(NeedsYouDecideGold.shared.ICON_IS_GOLD)
        let icons: [NeedsYouDecideIcon] = [.home, .task, .event, .reminder, .renewal, .trip, .idea, .reply, .school,
                                           .night, .appointment, .trade, .payment, .share]
        for icon in icons { XCTAssertNotEqual(NeedsYouDecideCardView.ink(icon, palette), palette.accent) }
        XCTAssertEqual(NeedsYouDecideCardView.ink(.night, palette), palette.calendar1)
        XCTAssertEqual(NeedsYouDecideCardView.ink(.task, palette), palette.textPrimary)
    }
}
