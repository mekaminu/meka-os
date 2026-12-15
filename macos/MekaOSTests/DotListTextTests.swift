@preconcurrency import MekaKit
@testable import MekaOS
import AppKit
import XCTest

/// Walk-through 2026-11-22, A22: a wrapped " · " summary line breaks at a dot and drops it, as on the Fold.
@MainActor
final class DotListTextTests: XCTestCase {
    private let head = "14 steps left · 4 done · 6 come later · 1 couldn't be checked"

    func testANarrowHeadBreaksAtADotWithNoDotAtEitherEnd() {
        let laid = DotListLayout.laid(head, width: 200, size: 13, glue: { LoneWordGlue.shared.measured(line: $0) })
        let lines = laid.components(separatedBy: "\n")
        XCTAssertGreaterThan(lines.count, 1)
        for line in lines {
            let t = line.trimmingCharacters(in: .whitespaces.union(CharacterSet(charactersIn: "\u{00A0}")))
            XCTAssertFalse(t.hasSuffix("·"), line)
            XCTAssertFalse(t.hasPrefix("·"), line)
        }
        XCTAssertEqual(DotBreak.shared.plain(laid: laid), head)
    }

    /// A22 (g3b 12): Week ahead's "Quarterly planning with the design / and engineering / leads · Harbour House" broke
    /// early; laid at its dot the place starts its own line.
    func testAWeekAheadEventLineBreaksBeforeItsPlace() {
        let line = "Quarterly planning with the design and engineering leads · Harbour House"
        let laid = DotListLayout.laid(line, width: 180, size: 13, glue: { LoneWordGlue.shared.kept(line: $0) })
        XCTAssertTrue(laid.contains("\nHarbour"), laid)
        XCTAssertEqual(DotBreak.shared.plain(laid: laid), line)
    }

    /// Found and fixing week 8, A7 (g5b 1): laid at its dot, the title part alone on its line is eased for the width too,
    /// so it never takes more lines than its kept words ("Quarterly planning with / the design / and engineering leads").
    func testAWeekAheadTitleLaidAtItsDotIsEasedForItsWidth() {
        let line = "Quarterly planning with the design and engineering leads · Harbour House"
        let font = NSFont.systemFont(ofSize: 13, weight: .regular)
        for width in stride(from: CGFloat(140), through: 320, by: 10) {
            let laid = DotListLayout.laid(line, width: width, size: 13, glue: { LoneWordGlue.shared.measured(line: $0) })
            XCTAssertEqual(DotBreak.shared.plain(laid: laid), line)
            guard let first = laid.split(separator: "\n").first.map(String.init), laid.contains("\n") else { continue }
            let kept = LoneWordGlue.shared.kept(line: "Quarterly planning with the design and engineering leads")
            XCTAssertLessThanOrEqual(DotListLayout.lines(first, font: font, width: width),
                                     DotListLayout.lines(kept, font: font, width: width), "\(width): \(laid)")
        }
    }

    /// Found and fixing week 8, A7 (g4b 2): Study's "Welcome / and setup / 30 min" lets the small-word hold go so the
    /// length joins the title's last line where it fits; it reads back whole and no line starts or ends on a dot.
    func testAStudyRowsLengthJoinsItsTitlesLastLine() {
        let line = "Welcome and setup · 30 min"
        for width in stride(from: CGFloat(70), through: 240, by: 10) {
            let laid = DotListLayout.laid(line, width: width, size: 15, glue: { LoneWordGlue.shared.measured(line: $0) })
            XCTAssertEqual(DotBreak.shared.plain(laid: laid), line)
            for l in laid.components(separatedBy: "\n") {
                let t = l.trimmingCharacters(in: .whitespaces.union(CharacterSet(charactersIn: "\u{00A0}")))
                XCTAssertFalse(t.hasSuffix("·") || t.hasPrefix("·"), "\(width): \(laid)")
            }
        }
    }

    /// Week 6, A20 (g3b 12): Shut down's tomorrow work line read "Work 09:00–15:30 · leave / 07:40 · home about 16:50";
    /// laid at its dots with each part held, "leave 07:40" never splits and no line ends or starts on a dot.
    func testTheWorkLineBreaksOnlyAtItsDots() {
        let line = "Work 09:00–15:30 · leave 07:40 · home about 16:50"
        let laid = DotListLayout.laid(line, width: 200, size: 12, glue: { LoneWordGlue.shared.partHeld(line: $0) })
        XCTAssertTrue(laid.contains("\n"), laid)
        for part in laid.components(separatedBy: "\n") {
            let t = DateGlue.shared.plain(line: part).trimmingCharacters(in: .whitespaces)
            XCTAssertFalse(t.hasSuffix("·") || t.hasPrefix("·") || t.hasSuffix("leave"), part)
        }
        XCTAssertEqual(DotBreak.shared.plain(laid: laid), line)
    }

    /// Walk-through 2026-12-01, A20 (g4a 13): the Agenda's "Quarterly planning with / the design / and engineering
    /// leads"; eased for its width the title never takes more lines than its plain words, and reads the same.
    func testAnEasedTitleNeverBreaksEarly() {
        let title = "Quarterly planning with the design and engineering leads"
        let font = NSFont.systemFont(ofSize: 13, weight: .regular)
        let kept = LoneWordGlue.shared.kept(line: title)
        var fewer = false
        for width in stride(from: CGFloat(120), through: 420, by: 5) {
            let laid = EasedLayout.laid(title, width: width, size: 13)
            let held = DotListLayout.lines(kept, font: font, width: width)
            let eased = DotListLayout.lines(laid, font: font, width: width)
            XCTAssertLessThanOrEqual(eased, held, "\(width): \(laid)")
            if eased < held { fewer = true }
            XCTAssertEqual(DateGlue.shared.plain(line: laid), title)
        }
        XCTAssertTrue(fewer, "no width eased the title")
        XCTAssertEqual(EasedLayout.laid(title, width: 0, size: 13), LoneWordGlue.shared.kept(line: title))
    }

    /// Walk-through 2026-12-01, A20 (g3b 12): Week ahead's summary ended a line on "·" ("… off Fri · / 8 events");
    /// laid with partHeld its parts stay whole and no line ends or starts on a dot.
    func testWeekAheadsSummaryKeepsItsPartsAndDropsTheDot() {
        let line = "3 office days · Alex and Sam off Fri · 8 events · 1 due"
        let laid = DotListLayout.laid(line, width: 200, size: 13, glue: { LoneWordGlue.shared.partHeld(line: $0) })
        let lines = laid.components(separatedBy: "\n")
        XCTAssertGreaterThan(lines.count, 1)
        for l in lines {
            let t = l.trimmingCharacters(in: .whitespaces.union(CharacterSet(charactersIn: "\u{00A0}")))
            XCTAssertFalse(t.hasSuffix("·"), l)
            XCTAssertFalse(t.hasPrefix("·"), l)
        }
        XCTAssertTrue(laid.contains("Alex\u{00A0}and\u{00A0}Sam\u{00A0}off\u{00A0}Fri"), laid)
        XCTAssertEqual(DotBreak.shared.plain(laid: laid), line)
    }

    func testAWideHeadIsLeftOnOneLine() {
        let laid = DotListLayout.laid(head, width: 900, size: 13, glue: { LoneWordGlue.shared.measured(line: $0) })
        XCTAssertFalse(laid.contains("\n"))
    }

    /// A22: Money's payment row "Groceries · / Current account" ended a line on the dot; in caption it breaks at one.
    func testAMoneyRowLineBreaksAtADotInCaption() {
        let line = "Mon 26 Oct · Groceries · yours · Shared · Current account"
        let laid = DotListLayout.laid(line, width: 120, size: 11, glue: { MoneyPaymentSheet.shared.partsKept(line: $0) })
        let lines = laid.components(separatedBy: "\n")
        XCTAssertGreaterThan(lines.count, 1)
        for l in lines {
            let t = l.trimmingCharacters(in: .whitespaces.union(CharacterSet(charactersIn: "\u{00A0}")))
            XCTAssertFalse(t.hasSuffix("·"), l)
            XCTAssertFalse(t.hasPrefix("·"), l)
        }
        XCTAssertEqual(DotBreak.shared.plain(laid: laid), line)
    }

    /// A22: Clear my cards' Debt-free tile "Dec 2027 · / 14 mo" breaks at its dot in the tile's semibold title.
    func testTheDebtFreeTileBreaksAtItsDot() {
        let tile = "Dec 2027 · 14 mo"
        let laid = DotListLayout.laid(tile, width: 80, size: 14, weight: .semibold, glue: { PhraseGlue.shared.kept(line: $0) })
        let lines = laid.components(separatedBy: "\n")
        XCTAssertEqual(lines.count, 2, laid)
        for l in lines { XCTAssertFalse(DotBreak.shared.dotEndsLine(laidLine: l), l) }
        XCTAssertEqual(DotBreak.shared.plain(laid: laid), tile)
    }

    /// A22: Study's "Next: Pivot tables · / Module 2: Core skills" and Calendars' "… · synced / Tue 20 Oct 17:15"
    /// now break at their dots in caption and captionStrong.
    func testStudyAndCalendarLinesBreakAtADot() {
        let next = "Next: Pivot tables · Module 2: Core skills"
        let a = DotListLayout.laid(next, width: 140, size: 11, weight: .semibold, glue: { LoneWordGlue.shared.measured(line: $0) })
        let feed = "GOV.UK · England and Wales · synced Tue 20 Oct 17:15"
        let b = DotListLayout.laid(feed, width: 170, size: 11, glue: { LoneWordGlue.shared.kept(line: $0) })
        for laid in [a, b] {
            XCTAssertTrue(laid.contains("\n"), laid)
            for l in laid.components(separatedBy: "\n") { XCTAssertFalse(DotBreak.shared.dotEndsLine(laidLine: l), l) }
        }
        XCTAssertEqual(DotBreak.shared.plain(laid: a), next)
        XCTAssertEqual(DotBreak.shared.plain(laid: b), feed)
    }

    /// A22: Money's account row "Card · Statement / to Tue 20 Oct", net worth's "aren't in it / yet" and the Hyperliquid
    /// address's line now break at a dot in caption.
    func testMoneyStatementMissingAndAddressLinesBreakAtADot() {
        let texts = ["Card · Statement to Tue 20 Oct", "Your 2 accounts aren't in it yet · add their balances",
                     "0x12ab…9f3c · $2,140.00 · updated 14:02"]
        for t in texts {
            let laid = DotListLayout.laid(t, width: 130, size: 11, glue: { LoneWordGlue.shared.measured(line: $0) })
            for l in laid.components(separatedBy: "\n") { XCTAssertFalse(DotBreak.shared.dotEndsLine(laidLine: l), l) }
            XCTAssertEqual(DotBreak.shared.plain(laid: laid), t)
        }
    }

    /// A22: Health's "Off · switch it / on in Work mode" and "… sign-in / expired · not updating" now break at a dot.
    func testHealthLinesBreakAtADot() {
        let off = "Off · switch it on in Work mode"
        let a = DotListLayout.laid(off, width: 120, size: 11, glue: { LoneWordGlue.shared.kept(line: $0) })
        XCTAssertEqual(DotBreak.shared.lines(laid: a), ["Off", "Switch it on in Work mode"], a)
        let expired = "Outlook sign-in expired · not updating since Wed 20 Oct"
        let b = DotListLayout.laid(expired, width: 150, size: 11, glue: { LoneWordGlue.shared.kept(line: $0) })
        for laid in [a, b] {
            for l in laid.components(separatedBy: "\n") { XCTAssertFalse(DotBreak.shared.dotEndsLine(laidLine: l), l) }
        }
        XCTAssertEqual(DotBreak.shared.plain(laid: a), off)
        XCTAssertEqual(DotBreak.shared.plain(laid: b), expired)
    }

    /// A22: the folded Week board's hint "… another day · hold its ≡ / to reorder" breaks at its dot in the micro style.
    func testDayListHintsBreakAtADot() {
        for hint in [DayListBoardRules.shared.HINT, DayListRules.shared.HINT, DayListSpreadRules.shared.HINT] {
            let laid = DotListLayout.laid(hint, width: 160, size: 10, glue: { LoneWordGlue.shared.kept(line: $0) })
            for l in laid.components(separatedBy: "\n") { XCTAssertFalse(DotBreak.shared.dotEndsLine(laidLine: l), l) }
            XCTAssertEqual(DotBreak.shared.plain(laid: laid), hint)
        }
    }

    /// A22 (g5a 14): Settings' "… Undo after a tick still / works" and the Gifts tile's "Sam's / birthday · Tue 3 Nov" now break at a dot.
    func testAppearanceAndTileLinesBreakAtADot() {
        let hidden = DoneShow.hidden.line
        let a = DotListLayout.laid(hidden, width: 170, size: 11, glue: { LoneWordGlue.shared.kept(line: $0) })
        let tile = "Sam's birthday · Tue 3 Nov"
        let b = DotListLayout.laid(tile, width: 90, size: 11, glue: { LifeTileRules.shared.shown(text: $0) })
        for laid in [a, b] {
            for l in laid.components(separatedBy: "\n") { XCTAssertFalse(DotBreak.shared.dotEndsLine(laidLine: l), l) }
        }
        XCTAssertEqual(DotBreak.shared.plain(laid: a), hidden)
        XCTAssertEqual(DotBreak.shared.plain(laid: b), tile)
    }

    /// A22: Needs you's decide line read "Task: Check / the algorithm · Today" and the ten-minute lead "Ten-minute /
    /// inbox · one at a time"; laid at their dot they break there, with no dot at either end.
    func testNeedsYousDecideLineAndLeadBreakAtTheirDot() {
        let cases: [(String, CGFloat, CGFloat)] = [("Task: Check the algorithm · Today", 185, 13),
                                                   (NeedsYouGroupRules.shared.MAIL_LEAD, 100, 11)]
        for (line, width, size) in cases {
            let laid = DotListLayout.laid(line, width: width, size: size, glue: { LoneWordGlue.shared.kept(line: $0) })
            // Week 8, A14: the part that starts a line starts it with a capital ("One at a time").
            let lines = DotBreak.shared.lines(laid: laid)
            XCTAssertEqual(lines, line.components(separatedBy: " · ").map { (p: String) -> String in p.prefix(1).uppercased() + String(p.dropFirst()) }, laid)
            XCTAssertEqual(DotBreak.shared.plain(laid: laid), line)
        }
        XCTAssertFalse(DotListLayout.laid("Task: Check the algorithm · Today", width: 600, size: 13,
                                          glue: { LoneWordGlue.shared.kept(line: $0) }).contains("\n"))
    }

    /// A22: Voice's memory line read "… pick up where you / left off · 3 notes"; laid at its dot it breaks there.
    func testVoicesMemoryLineBreaksAtItsDot() {
        let line = CompanionMemoryRules.shared.onLine(count: 3)
        let laid = DotListLayout.laid(line, width: 300, size: 11, glue: { LoneWordGlue.shared.kept(line: $0) })
        let lines = laid.components(separatedBy: "\n").map { DateGlue.shared.plain(line: $0) }
        XCTAssertFalse(lines.contains { $0.hasSuffix("·") || $0.hasPrefix("·") }, laid)
        XCTAssertEqual(DotBreak.shared.plain(laid: laid), line)
    }

    /// A22: a Life page row's grey line ("Mon 21 Dec – Fri 1 Jan · 7 work days") breaks at its dot where it wraps,
    /// each part keeping its page's glue, and reads exactly as the page drew it where it fits.
    func testALifePageRowsLineBreaksAtItsDotKeepingItsGlue() {
        let line = PhraseGlue.shared.kept(line: "Mon 21 Dec – Fri 1 Jan · 7 work days")
        let glue: (String) -> String = { DotBreak.shared.partAsDrawn(line: line, part: $0) }
        let laid = DotListLayout.laid(line, width: 150, size: 11, glue: glue)
        let lines = laid.components(separatedBy: "\n").map { DateGlue.shared.plain(line: $0) }
        XCTAssertEqual(lines, ["Mon 21 Dec – Fri 1 Jan", "7 work days"], laid)
        XCTAssertEqual(DotListLayout.laid(line, width: 600, size: 11, glue: glue), line)
    }
    /// Walk-through 2026-11-22, A22 (g3b 9): Today's SCHEDULE label breaks at a dot in capitals, never "UNTIL / 17:30".
    func testTodaysScheduleLabelBreaksAtADot() {
        let line = "Schedule · 1 all day · At work until 17:30 · 2 events"
        let glue: (String) -> String = { EveningCardRules.shared.scheduleLabelGlued(part: $0) }
        let laid = DotListLayout.laid(line, width: 190, size: 11, weight: .semibold, glue: glue, kern: 0.88)
        XCTAssertTrue(laid.contains("\n"), laid)
        for l in laid.components(separatedBy: "\n").dropLast() {
            XCTAssertFalse(DateGlue.shared.plain(line: l).hasSuffix("UNTIL"), laid)
            XCTAssertFalse(DotBreak.shared.dotEndsLine(laidLine: l), laid)
        }
        XCTAssertEqual(DotBreak.shared.plain(laid: laid), line.uppercased())
        XCTAssertEqual(DotListLayout.laid(line, width: 900, size: 11, weight: .semibold, glue: glue, kern: 0.88), glue(line))
    }
}

