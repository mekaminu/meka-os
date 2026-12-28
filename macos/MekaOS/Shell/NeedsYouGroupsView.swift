import SwiftUI
@preconcurrency import MekaKit

// Needs you grouped and folding on the Mac (APPROVED 2026-11-10 21:51, docs/design/needs-you/needs-you-grouped.dc.html),
// slice 4: every section one box with its icon, title, count and a one-line peek; a click opens or closes it (the chevron
// turns half a turn on the expand spring, the rows fade in); To decide and Messages open at first, and this Mac remembers
// what he leaves open. Every line and count is the core's (NeedsYouGroupRules), as on the Fold.

/// What he left open, kept on this Mac (display state only, never synced): the core's comma list of group ids.
enum NeedsYouOpenGroups {
    static let key = "needsYou.openGroups"

    /// To decide and Messages before he has opened or closed anything (nil).
    static func decode(_ saved: String?) -> Set<NeedsYouGroup> { NeedsYouGroupRules.shared.decode(saved: saved) }
    static func encode(_ open: Set<NeedsYouGroup>) -> String { NeedsYouGroupRules.shared.encode(open: open) }
}

extension NeedsYouGroup {
    /// The mockup's icon as the nearest SF Symbol (the Fold draws the core's stroke path).
    var symbol: String {
        switch self {
        case .school: "graduationcap"
        case .decide: "exclamationmark.triangle"
        case .messages: "bubble.left"
        case .fyi: "info.circle"
        case .chats: "person.2"
        case .mail: "envelope"
        case .renewals: "arrow.clockwise"
        case .scams: "exclamationmark.shield"
        default: "trash"
        }
    }

    /// The group's ink (icon and badge), as the mockup's.
    func ink(_ palette: MekaPalette) -> Color {
        switch self {
        case .school: palette.calendar4
        case .decide, .renewals: palette.approval
        case .messages: palette.calendar1
        case .fyi, .chats: palette.textSecondary
        // Week 10 A9 slice 2: Mail's tile and count in the strong ink; the page's one gold is a lead.
        case .mail: NeedsYouPageGold.shared.MAIL_GROUP_INK_IS_GOLD ? palette.accent : palette.textPrimary
        case .scams: palette.critical
        default: palette.success
        }
    }
}

/// A box's head: the icon tile, the title with its count, the peek under it and the chevron. A click (light haptic)
/// opens or closes it; the bottom corners square off while open, so the box reads as one with what it holds. VoiceOver
/// reads the core's spoken line and "Open" / "Closed".
struct NeedsYouGroupHeadView: View {
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let head: NeedsYouGroupHead
    let palette: MekaPalette
    let onToggle: () -> Void

    var body: some View {
        let ink = head.group.ink(palette)
        let foot: CGFloat = head.open ? 0 : MekaRadius.m
        Button {
            MekaHaptics.light()
            onToggle()
        } label: {
            HStack(spacing: MekaSpace.xs) {
                Image(systemName: head.group.symbol)
                    .font(MekaType.metaStrong).foregroundStyle(ink)
                    .frame(width: 30, height: 30)
                    .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.s, style: .continuous))
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    HStack(spacing: MekaSpace.xs) {
                        Text(head.title).font(MekaType.metaStrong).foregroundStyle(palette.textPrimary).lineLimit(1)
                        if !head.count.isEmpty {
                            Text(head.count)
                                .font(MekaType.captionStrong).foregroundStyle(ink)
                                .padding(.horizontal, MekaSpace.xs)
                                .background(palette.surfaceRaised, in: Capsule())
                                .contentTransition(.numericText())
                        }
                    }
                    if !head.peek.isEmpty {
                        Text(head.peek).font(MekaType.micro).foregroundStyle(palette.textSecondary)
                            .lineLimit(1).truncationMode(.tail)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                Image(systemName: "chevron.down")
                    .font(MekaType.captionStrong).foregroundStyle(palette.textSecondary)
                    .rotationEffect(.degrees(head.open ? 180 : 0))
            }
            .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
            .frame(minHeight: 48)
            .background(palette.surface, in: UnevenRoundedRectangle(
                topLeadingRadius: MekaRadius.m, bottomLeadingRadius: foot, bottomTrailingRadius: foot,
                topTrailingRadius: MekaRadius.m, style: .continuous))
            .contentShape(Rectangle())
        }
        .buttonStyle(MekaPressStyle())
        .animation(MekaMotion.expand(reduced: reduceMotion), value: head.open)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(head.spoken)
        .accessibilityValue(head.open ? "Open" : "Closed")
        .accessibilityAddTraits([.isButton, .isHeader])
        .accessibilityIdentifier("needs-you-group-\(head.group.id)")
    }
}

/// The quiet line at the top of a group with its gold button: "Tick each one once you've seen it" · Clear all, or
/// "2 to chase from your lists" · Go through.
/// Slice 4b: "Ten-minute inbox · one at a time" · Start, with Not today as a quiet second button.
struct NeedsYouGroupLeadView: View {
    let line: String
    let button: String
    let palette: MekaPalette
    let action: () -> Void
    var second: String? = nil
    var onSecond: () -> Void = {}
    /// False while it isn't the page's one gold (`NeedsYouGroupRules.listsLeadGold`, `NeedsYouPageGold`): outlined in the strong ink.
    var gold: Bool = true

    var body: some View {
        HStack(spacing: MekaSpace.xs) {
            // Walk-through 2026-11-22, A22: the lead breaks at its dot ("Ten-minute inbox / one at a time").
            DotListText(text: line, style: .caption, glue: { LoneWordGlue.shared.kept(line: $0) })
                .foregroundStyle(palette.textSecondary).lineLimit(2).frame(maxWidth: .infinity, alignment: .leading)
            if let second {
                if TextActionShape.shared.isPill(label: second) {
                    // Walk-through 2026-12-20 A14 (g01 10): Not today is a slim pill on the page's fill (the strip is
                    // the raised one), in the secondary grey, so it reads as a button and not a caption beside Start.
                    MekaSlimPill(label: second, ink: palette.textSecondary, fill: palette.surface, font: MekaType.caption) {
                        MekaHaptics.light()
                        onSecond()
                    }
                    .accessibilityIdentifier("text-action-pill")
                } else {
                    Button {
                        MekaHaptics.light()
                        onSecond()
                    } label: {
                        Text(second).font(MekaType.captionStrong).foregroundStyle(palette.textSecondary)
                            .padding(.horizontal, MekaSpace.xs).frame(minHeight: 28)
                            .contentShape(Capsule())
                    }
                    .buttonStyle(MekaPressStyle())
                }
            }
            Button {
                MekaHaptics.light()
                action()
            } label: {
                // Walk-through 2026-12-06 A15: while To decide holds an answer, Go through is outlined in the strong ink.
                Text(button).font(MekaType.captionStrong).foregroundStyle(gold ? palette.onAccent : NeedsYouDecideCardView.outlineInk(palette))
                    .padding(.horizontal, MekaSpace.m).frame(minHeight: 28)
                    .background(gold ? palette.accent : Color.clear, in: Capsule())
                    .overlay(Capsule().stroke(gold ? palette.accent : NeedsYouDecideCardView.outlineInk(palette), lineWidth: 1))
                    .contentShape(Capsule())
            }
            .buttonStyle(MekaPressStyle())
        }
        .padding(.leading, MekaSpace.m).padding(.trailing, MekaSpace.xxs).padding(.vertical, MekaSpace.xxs)
        .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.s, style: .continuous))
    }
}

/// To decide's foot line (the strong ink since A15), where the "While you were at work" card was: a click opens the after-work summary;
/// nothing is cleared or marked read.
struct NeedsYouGroupFootView: View {
    let line: String
    let palette: MekaPalette
    let action: () -> Void

    var body: some View {
        Button {
            MekaHaptics.light()
            action()
        } label: {
            // Walk-through 2026-12-06 A15: the held-for-later line reads in the strong ink; the page's one gold is a lead.
            Text(line).font(MekaType.caption)
                .foregroundStyle(NeedsYouPageGold.shared.FOOT_IS_GOLD ? palette.accent : palette.textPrimary).lineLimit(2)
                .frame(maxWidth: .infinity, minHeight: 32, alignment: .leading)
                .contentShape(Rectangle())
        }
        .buttonStyle(MekaPressStyle())
        .padding(.horizontal, MekaSpace.xxs)
        .accessibilityIdentifier("needs-you-foot")
    }
}

/// Under a long group: "1–5 of 14", a dot per page (the current one a wider gold bar, gliding on the expand spring)
/// and ‹ › (a tick; dimmed at either end).
struct NeedsYouPagerView: View {
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let page: NeedsYouPage
    let palette: MekaPalette
    let onPage: (Int) -> Void

    var body: some View {
        HStack(spacing: MekaSpace.xs) {
            Text(page.label).font(MekaType.micro).foregroundStyle(palette.textSecondary)
                .frame(maxWidth: .infinity, alignment: .leading)
            HStack(spacing: MekaSpace.xxs) {
                ForEach(0..<(page.showDots ? Int(page.pages) : 0), id: \.self) { i in
                    Capsule().fill(i == Int(page.page)
                        ? (NeedsYouPageGold.shared.PAGER_IS_GOLD ? palette.accent : palette.textPrimary)
                        : palette.textTertiary.opacity(0.5))
                        .frame(width: i == Int(page.page) ? 14 : 5, height: 5)
                }
            }
            .animation(MekaMotion.expand(reduced: reduceMotion), value: page.page)
            .accessibilityHidden(true)
            arrow("chevron.left", enabled: page.hasPrev, label: "Previous page") { onPage(Int(page.page) - 1) }
            arrow("chevron.right", enabled: page.hasNext, label: "Next page") { onPage(Int(page.page) + 1) }
        }
        .padding(.leading, MekaSpace.xxs)
        .accessibilityIdentifier("needs-you-pager")
    }

    private func arrow(_ symbol: String, enabled: Bool, label: String, _ go: @escaping () -> Void) -> some View {
        Button {
            MekaHaptics.tick()
            go()
        } label: {
            Image(systemName: symbol).font(MekaType.captionStrong)
                .foregroundStyle(enabled ? palette.textPrimary : palette.textTertiary.opacity(0.5))
                .frame(width: 28, height: 28).contentShape(Rectangle())
        }
        .buttonStyle(MekaPressStyle())
        .disabled(!enabled)
        .accessibilityLabel(label)
    }
}

/// Slice 4b: one email in the Mail to answer box, as the mockup draws it: a hairline above, "Possible scam" first on a
/// possible scam, the sender with when beside it, the subject under it; never the body. A click (a tick) unfolds Reply ·
/// Done · Task · More under it and a second folds them away; the chevron turns half a turn on the expand spring.
/// School emails first, slice 2b: a school email's three to five boxed lines (When · Where · Cost · Bring / do ·
/// Deadline), a short label in a fixed column and its value beside it in the regular body style.
struct SchoolSummaryCardView: View {
    let lines: [SchoolSummaryLine]
    let palette: MekaPalette
    /// Walk-through 2026-12-13, A10 (as the Fold): under a thin row the lines start under the sender (no inset, the box
    /// is their card) in the subject's caption, never larger than the sender above them.
    var thin = false

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            ForEach(Array(lines.enumerated()), id: \.offset) { _, line in
                SchoolSummaryLineView(line: line, palette: palette, font: thin ? MekaType.caption : MekaType.itemMeta)
            }
        }
        .padding(.horizontal, thin ? 0 : MekaSpace.m).padding(.vertical, thin ? 0 : MekaSpace.xs)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(thin ? Color.clear : palette.surface, in: RoundedRectangle(cornerRadius: MekaRadius.s))
        .accessibilityIdentifier("school-summary")
    }
}

private struct SchoolSummaryLineView: View {
    let line: SchoolSummaryLine
    let palette: MekaPalette
    let font: Font

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: 0) {
            Text(line.label).font(font).foregroundStyle(palette.textTertiary)
                .frame(width: 76, alignment: .leading)
            // Walk-through 2026-12-01, A3: the value wraps only at its commas ("Sat 24 Oct," over "12:00–16:00").
            Text(ClauseGlue.shared.kept(line: line.value)).font(font).foregroundStyle(palette.textPrimary)
                .fixedSize(horizontal: false, vertical: true)
        }
    }
}

struct NeedsYouMailThinRowView: View {
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let row: NeedsYouMailRow
    let open: Bool
    let palette: MekaPalette
    let onTap: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Rectangle().fill(palette.hairline).frame(height: 1)
            Button {
                MekaHaptics.tick()
                onTap()
            } label: {
                HStack(spacing: MekaSpace.xs) {
                    VStack(alignment: .leading, spacing: 0) {
                        HStack(spacing: MekaSpace.xs) {
                            if let flag = row.flag {
                                Text(flag).font(MekaType.micro).foregroundStyle(palette.critical).lineLimit(1)
                            }
                            Text(row.from).font(MekaType.captionStrong).foregroundStyle(palette.textPrimary)
                                .lineLimit(1).truncationMode(.tail)
                            if !row.time.isEmpty {
                                Text(row.time).font(MekaType.micro).foregroundStyle(palette.textTertiary).lineLimit(1)
                            }
                        }
                        Text(row.subject).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                            .lineLimit(1).truncationMode(.tail)
                        // School emails first, slice 2b: the school email's summary card under its subject.
                        if !row.summary.isEmpty {
                            SchoolSummaryCardView(lines: row.summary, palette: palette, thin: true)
                                .padding(.top, MekaSpace.xs)
                                .transition(.opacity)
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    Image(systemName: "chevron.down")
                        .font(MekaType.micro).foregroundStyle(palette.textTertiary)
                        .rotationEffect(.degrees(open ? 180 : 0))
                }
                // Walk-through A27 (2026-11-14): the sender and subject start on the box's text line (the lead's words).
                .padding(.vertical, MekaSpace.xs).padding(.horizontal, MekaSpace.m)
                .frame(minHeight: 44)
                .contentShape(Rectangle())
            }
            .buttonStyle(MekaPressStyle())
            .animation(MekaMotion.expand(reduced: reduceMotion), value: open)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(row.spoken)
            .accessibilityValue(open ? "Open" : "Closed")
            .accessibilityHint(open ? NeedsYouGroupRules.shared.MAIL_CLOSE_HINT : NeedsYouGroupRules.shared.MAIL_OPEN_HINT)
            .accessibilityAddTraits(.isButton)
            .accessibilityIdentifier("needs-you-mail-row-\(row.id)")
        }
    }
}

/// The rows of [rows] on [page] (the core's `of` is generic, which Swift can't call with its type).
func needsYouPageRows<T>(_ rows: [T], _ page: NeedsYouPage) -> [T] {
    let from = min(Int(page.from), rows.count)
    let to = min(Int(page.to), rows.count)
    return from < to ? Array(rows[from..<to]) : []
}
