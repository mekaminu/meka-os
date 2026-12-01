@preconcurrency import MekaKit
@testable import MekaOS
import SwiftUI
import XCTest

/// Walk-through 2026-11-22, A22: Needs you's chips stay one line where they fit, as on the Fold, and a wrapped row never
/// leaves "Mail" alone.
@MainActor
final class FitChipRowTests: XCTestCase {
    private let words: [CGFloat] = [18, 52, 45, 34, 56]

    private func pad(_ avail: CGFloat) -> CGFloat? {
        ChipRowFit.shared.pad(textWidths: words.map { KotlinFloat(value: Float($0)) }, available: Float(avail), gap: 8,
                              maxPad: 16, minPad: 6, minChip: 0).map { CGFloat($0.floatValue) }
    }

    func testARowWithRoomKeepsItsPaddingAndANarrowOneGivesSomeUp() {
        XCTAssertEqual(pad(600), 16)
        let p = try! XCTUnwrap(pad(320))
        XCTAssertEqual(p, 8.3, accuracy: 0.01)
        XCTAssertNil(pad(280))
    }

    func testALoneLastChipTakesItsNeighbour() {
        let widths = words.map { KotlinFloat(value: Float($0 + 16)) }
        let lines = ChipRowFit.shared.lines(widths: widths, available: 280, gap: 8).map { Int($0.int32Value) }
        XCTAssertEqual(lines, [3, 2])
    }

    func testTheNeedsYouChipsLayOutOnOneLineInAWideWindow() {
        let row = FitChipRow { ForEach(0..<5) { i in Text("Chip \(i)").frame(maxWidth: .infinity, minHeight: 28) } }
        let host = NSHostingView(rootView: row.frame(width: 700))
        let size = host.fittingSize
        XCTAssertLessThan(size.height, 40, "five short chips wrapped in a 700 pt window")
    }
}
