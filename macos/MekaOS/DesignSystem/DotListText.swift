@preconcurrency import MekaKit
import AppKit
import SwiftUI

/// Walk-through 2026-11-22, A22, as the Fold's `DotListText`: a " · " summary line that wraps at a dot and drops it
/// (Setup's head ended a line on "6 come later ·", Activity's on "1 reminder (1 digest) ·"). Laid by the core's
/// `DotBreak` with this text's measure at the width it's drawn; a line that fits reads exactly as `glue` makes it.
/// In MekaType's body, itemMeta or caption (all regular), or upNextCardTitle (semibold, Clear my cards' tiles);
/// VoiceOver hears the plain line.
struct DotListText: View {
    /// The MekaType token it's drawn in, with the base size its measure uses.
    enum Style {
        case body, taskTitle, itemMeta, caption, captionStrong, cardTitle, micro
        var font: Font {
            switch self {
            case .body: MekaType.body
            case .taskTitle: MekaType.taskTitle
            case .itemMeta: MekaType.itemMeta
            case .caption: MekaType.caption
            case .captionStrong: MekaType.captionStrong
            case .cardTitle: MekaType.upNextCardTitle
            case .micro: MekaType.micro
            }
        }
        var baseSize: CGFloat {
            switch self {
            case .body, .taskTitle: 13
            case .itemMeta: 12
            case .caption, .captionStrong: 11
            case .cardTitle: 14
            case .micro: 10
            }
        }
        var weight: NSFont.Weight { self == .cardTitle || self == .captionStrong ? .semibold : .regular }
    }

    let text: String
    let style: Style
    var glue: (String) -> String = { LoneWordGlue.shared.measured(line: $0) }
    /// Laid at its dots only while that fits in this many lines where the whole line does (A22: Car's MOT row).
    var maxLines: Int = Int(Int32.max)
    @State private var width: CGFloat = 0

    var body: some View {
        let laid = DotListLayout.laid(text, width: width, size: MekaTextScale.size(style.baseSize), weight: style.weight, glue: glue,
                                      maxLines: maxLines)
        Text(laid)
            .font(style.font)
            .fixedSize(horizontal: false, vertical: true)
            .frame(maxWidth: .infinity, alignment: .leading)
            .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
            .accessibilityLabel(DotBreak.shared.plain(laid: laid))
    }
}

enum DotListLayout {
    /// [text] laid for [width] points of the system font at [size] and [weight]; before the width is known it reads as [glue] makes it.
    /// [kern] is the text's tracking (a section label's), so the measure matches what's drawn.
    static func laid(_ text: String, width: CGFloat, size: CGFloat, weight: NSFont.Weight = .regular,
                     glue: @escaping (String) -> String, maxLines: Int = Int(Int32.max), kern: CGFloat = 0) -> String {
        guard width > 0 else { return glue(text) }
        let font = NSFont.systemFont(ofSize: size, weight: weight)
        return DotBreak.shared.laidWithin(line: text, lineCount: { KotlinInt(int: Int32(lines($0, font: font, width: width, kern: kern))) },
                                          glue: glue, maxLines: Int32(maxLines))
    }

    /// How many lines [s] takes at [width] in [font] (with [kern] tracking).
    static func lines(_ s: String, font: NSFont, width: CGFloat, kern: CGFloat = 0) -> Int {
        let rect = (s as NSString).boundingRect(
            with: CGSize(width: width, height: .greatestFiniteMagnitude),
            options: [.usesLineFragmentOrigin, .usesFontLeading], attributes: [.font: font, .kern: kern])
        let line = NSLayoutManager().defaultLineHeight(for: font)
        return max(1, Int((rect.height / line).rounded()))
    }
}

/// Walk-through 2026-12-01, A20, as the Fold's `EasedText`: a title laid by the core's `LoneWordGlue.eased` for the width
/// it's drawn at, so a small word held to the next one lets go rather than cost the title a whole extra line (the
/// Agenda's "Quarterly planning with / the design / and engineering leads"). In a regular weight at `baseSize`
/// (MekaType.body and eventTitle are 13); reads as `LoneWordGlue.kept` until its width is known.
struct EasedText: View {
    let text: String
    var font: Font = MekaType.body
    var baseSize: CGFloat = 13
    @State private var width: CGFloat = 0

    var body: some View {
        Text(EasedLayout.laid(text, width: width, size: MekaTextScale.size(baseSize)))
            .font(font)
            .fixedSize(horizontal: false, vertical: true)
            .frame(maxWidth: .infinity, alignment: .leading)
            .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
    }
}

enum EasedLayout {
    /// [text] eased for [width] points of the regular system font at [size]; before the width is known, kept.
    static func laid(_ text: String, width: CGFloat, size: CGFloat) -> String {
        guard width > 0 else { return LoneWordGlue.shared.kept(line: text) }
        let font = NSFont.systemFont(ofSize: size, weight: .regular)
        return LoneWordGlue.shared.eased(line: text, lineCount: { KotlinInt(int: Int32(DotListLayout.lines($0, font: font, width: width))) })
    }
}
