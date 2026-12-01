import SwiftUI
@preconcurrency import MekaKit

/// A row of chips that stays one line while it can (walk-through 2026-11-22, A22, as the Fold's FitChipRow): each
/// subview is a chip drawn without side padding that fills the width it is given; the row reads the words' widths,
/// gives every chip `maxPad` a side while the row fits, the same smaller amount down to `minPad` when that makes it fit
/// (the core's ChipRowFit.pad), and only then wraps, a lone last chip taking its neighbour with it (ChipRowFit.lines).
/// Pure arithmetic on numbers, so it runs wherever SwiftUI lays out; nothing crosses an actor.
nonisolated struct FitChipRow: Layout {
    // MekaSpace.xs, .xs and .m as numbers: this layout is nonisolated and the tokens sit on the main actor.
    var gap: CGFloat = 8
    var lineGap: CGFloat = 8
    var maxPad: CGFloat = 16
    var minPad: CGFloat = 6
    var minChip: CGFloat = 0

    struct Plan {
        var widths: [CGFloat]
        var lines: [Int]
        var heights: [CGFloat]
        var size: CGSize
    }

    func plan(_ proposal: ProposedViewSize, _ subviews: Subviews) -> Plan {
        let texts = subviews.map { $0.sizeThatFits(.unspecified) }
        let avail = proposal.width ?? (texts.reduce(0) { $0 + $1.width + 2 * maxPad } + gap * CGFloat(max(subviews.count - 1, 0)))
        let fit = ChipRowFit.shared
        let fitted = fit.pad(textWidths: texts.map { KotlinFloat(value: Float($0.width)) }, available: Float(avail),
                             gap: Float(gap), maxPad: Float(maxPad), minPad: Float(minPad), minChip: Float(minChip))
        let pad = floor(CGFloat(fitted?.floatValue ?? Float(minPad)))
        let widths = texts.map { min(max($0.width + 2 * pad, minChip), avail) }
        let lines = fit.lines(widths: widths.map { KotlinFloat(value: Float($0)) }, available: Float(avail), gap: Float(gap))
            .map { Int($0.int32Value) }
        var heights: [CGFloat] = []
        var start = 0
        for n in lines {
            heights.append(texts[start..<start + n].map(\.height).max() ?? 0)
            start += n
        }
        let height = heights.reduce(0, +) + lineGap * CGFloat(max(lines.count - 1, 0))
        return Plan(widths: widths, lines: lines, heights: heights, size: CGSize(width: avail, height: height))
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        plan(proposal, subviews).size
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        let p = plan(ProposedViewSize(width: bounds.width, height: proposal.height), subviews)
        var i = 0
        var y = bounds.minY
        for (li, n) in p.lines.enumerated() {
            var x = bounds.minX
            for _ in 0..<n {
                subviews[i].place(at: CGPoint(x: x, y: y + p.heights[li] / 2), anchor: .leading,
                                  proposal: ProposedViewSize(width: p.widths[i], height: nil))
                x += p.widths[i] + gap
                i += 1
            }
            y += p.heights[li] + lineGap
        }
    }
}
