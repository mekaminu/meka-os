import SwiftUI
@preconcurrency import MekaKit

/// A TO DECIDE card in the approved Needs you look on the Mac (`docs/design/needs-you/needs-you.dc.html`; the Fold's
/// NeedsYouDecideShell): a 34 pt icon tile, what it is over who it's from (one line, cut at the end), then the card's
/// own yes · change · no pills. The words and taps come from the core (NeedsYouDecideRules); nothing here sends or adds
/// anything. Pills press in (MekaPressStyle); the card folds away with its list's expand spring and the undo bar rises.
/// Hover lifts it a little; reduced motion keeps only the cross-fades. VoiceOver reads the card's one sentence.
/// Mac slice 3: an appointment's quieter second row (Call to book · Copy email, `card.more`) and its When? field
/// (`below`, shown inside the card under the one line); an approval's yes carries the Touch ID mark (`yesSymbol`).
struct NeedsYouDecideCardView: View {
    /// False for every To decide answer after the first (walk-through 2026-12-01 A16, `NeedsYouGroupRules.decisionGold`):
    /// the yes pill is then outlined in gold, not filled.
    @Environment(\.decideGold) private var gold
    let card: NeedsYouDecideCard
    let palette: MekaPalette
    let onYes: () -> Void
    let onNo: () -> Void
    var onChange: () -> Void = {}
    /// The quieter row's taps, by their index in `card.more`.
    var onMore: (Int) -> Void = { _ in }
    /// The system symbol drawn before the yes pill's words (Touch ID on an approval).
    var yesSymbol: String? = nil
    /// The yes pill's extra words for VoiceOver ("with Touch ID").
    var yesSpokenSuffix: String = ""
    /// Something shown inside the card under its one line (an appointment's When? field once Booked… is clicked).
    var below: AnyView? = nil

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            HStack(alignment: card.details.isEmpty ? .center : .top, spacing: MekaSpace.xs) {
                Image(systemName: Self.symbol(card.icon))
                    .font(MekaType.itemMeta)
                    .foregroundStyle(Self.ink(card.icon, palette))
                    .frame(width: 34, height: 34)
                    .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.s))
                    .accessibilityHidden(true)
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    // Walk-through 2026-11-22, A22: where it wraps it breaks at its dot ("Task: Check the algorithm /
                    // Today"), never "Task: Check / the algorithm · Today" with room left on the line.
                    DotListText(text: card.what, style: .taskTitle, glue: { LoneWordGlue.shared.kept(line: $0) })
                        .foregroundStyle(palette.textPrimary).lineLimit(2)
                    // Week 9 A13 (g01 14): wraps at a dot and drops it, never "… Asked 09:12 / · expires tomorrow 09:12".
                    DotListText(text: card.from, style: .caption, maxLines: 3)
                        .foregroundStyle(card.urgent ? palette.critical : palette.textSecondary)
                        .lineLimit(3).truncationMode(.tail)
                    // An approval's detail lines (what would happen) stay whole, never cut.
                    ForEach(Array(card.details.enumerated()), id: \.offset) { _, line in
                        Text(line).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(card.spoken)
            if let below { below.padding(.leading, 34 + MekaSpace.xs) }
            HStack(spacing: MekaSpace.xs) {
                pill(card.yesLabel, tone: gold ? .filled : .outlined, symbol: yesSymbol, spokenSuffix: yesSpokenSuffix, action: onYes)
                if let change = card.changeLabel { pill(change, tone: .plain, action: onChange) }
                pill(card.noLabel, tone: .quiet, action: onNo)
            }
            if !card.more.isEmpty {
                HStack(spacing: MekaSpace.xs) {
                    ForEach(Array(card.more.enumerated()), id: \.offset) { i, label in
                        pill(label, tone: .quiet) { onMore(i) }
                    }
                }
            }
            if let note = card.note {
                Text(note).font(MekaType.caption).foregroundStyle(palette.textTertiary)
            }
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(palette.surface, in: RoundedRectangle(cornerRadius: MekaRadius.m))
        .lightCardEdge(palette)
        .accessibilityElement(children: .contain)
        .mekaHoverLift()
    }

    enum Tone { case filled, outlined, plain, quiet }

    private func pill(_ label: String, tone: Tone, symbol: String? = nil, spokenSuffix: String = "",
                      action: @escaping () -> Void) -> some View {
        Button(action: action) {
            if let symbol { Label(label, systemImage: symbol) } else { Text(label) }
        }
            .buttonStyle(MekaPressStyle())
            .font(tone == .filled || tone == .outlined ? MekaType.captionStrong : MekaType.caption)
            .foregroundStyle(Self.ink(tone, palette))
            .padding(.horizontal, tone == .quiet ? MekaSpace.xs : MekaSpace.m).padding(.vertical, MekaSpace.xs)
            .background(tone == .filled ? palette.accent : (tone == .plain ? palette.surfaceRaised : Color.clear), in: Capsule())
            // Walk-through 2026-12-06 A15: an answer after the first is outlined in the strong ink, not gold.
            .overlay(Capsule().stroke(tone == .outlined ? Self.outlineInk(palette) : Color.clear, lineWidth: 1))
            .accessibilityLabel("\(label): \(card.what)\(spokenSuffix)")
    }

    /// A15: the outline and words of an answer that isn't To decide's lead: the strong ink.
    static func outlineInk(_ palette: MekaPalette) -> Color {
        NeedsYouDecideGold.shared.OUTLINE_IS_GOLD ? palette.accent : palette.textPrimary
    }

    /// A pill's words: dark on the gold fill, the strong ink on the outline (A15), then primary and secondary text.
    static func ink(_ tone: Tone, _ palette: MekaPalette) -> Color {
        switch tone {
        case .filled: palette.onAccent
        case .outlined: outlineInk(palette)
        case .plain: palette.textPrimary
        case .quiet: palette.textSecondary
        }
    }

    /// The nearest system symbol for each of the mockup's stroke icons (the Fold draws the core's paths).
    static func symbol(_ icon: NeedsYouDecideIcon) -> String {
        switch icon.name {
        case "HOME": return "house"
        case "TASK": return "checkmark"
        case "EVENT": return "calendar"
        case "REMINDER": return "bell"
        case "RENEWAL": return "arrow.triangle.2.circlepath"
        case "TRIP": return "airplane"
        case "IDEA": return "lightbulb"
        case "REPLY": return "bubble.left"
        case "SCHOOL": return "graduationcap"
        case "NIGHT": return "moon"
        case "APPOINTMENT": return "clock"
        case "TRADE": return "chart.line.uptrend.xyaxis"
        case "PAYMENT": return "creditcard"
        case "SHARE": return "doc.text"
        default: return "circle"
        }
    }

    /// Each icon's ink, as on the Fold (`NeedsYouDecideGold.iconInk`); week 9 A15 (g01 3): never gold.
    static func ink(_ icon: NeedsYouDecideIcon, _ palette: MekaPalette) -> Color {
        switch NeedsYouDecideGold.shared.iconInk(icon: icon).name {
        case "SUCCESS": return palette.success
        case "CALENDAR": return palette.calendar1
        case "APPROVAL": return palette.approval
        case "STRONG": return palette.textPrimary
        default: return palette.textSecondary
        }
    }
}

extension EnvironmentValues {
    /// Whether this To decide answer is the one gold button (walk-through 2026-12-01 A16): Needs you sets false on every
    /// decision after the first, so its yes is outlined in gold; anywhere else it stays gold.
    @Entry var decideGold: Bool = true
}
