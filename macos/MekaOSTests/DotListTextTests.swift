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
}
