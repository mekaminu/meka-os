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
}
