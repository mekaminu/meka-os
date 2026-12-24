@preconcurrency import MekaKit
import SwiftUI

/// Every page under Ask in one shape on the Mac (approved 2026-11-11, docs/design/look/LifePage.dc.html): the title with
/// an ⓘ that unfolds what the page does, one gold + Add, three number tiles, then cards of at most five rows. These
/// draw a `LifePageView` from the core; what a row or + Add's choice does is the page's own (each named by a key).
///
/// Motion: the ⓘ's words unfold on the expand spring; rows blend in; a chosen choice's colour blends. Reduce Motion:
/// cross-fades.
struct LifePageHeader: View {
    let title: String
    let info: String
    let palette: MekaPalette
    @Binding var infoOpen: Bool
    /// True while the page is blank: its empty card's button is the one gold action, so + Add is outlined (walk-through
    /// 2026-12-01 A16, `LifePageRules.addIsGold`).
    var quietAdd: Bool = false
    /// True while the page is blank and its empty card's button is its one add: + Add isn't drawn beside it, and fades
    /// in with the first thing added (walk-through 2026-12-06 A15, `LifePageRules.addShown`).
    var emptyCardAdds: Bool = false
    /// False on a page added to from elsewhere (Voice notes, from the capture field or Talk): no + Add (walk-through
    /// 2026-12-01 A18).
    var showsAdd: Bool = true
    /// False where the title sits beside something (a course's ring): the sheet draws `LifePageInfo` itself, full width.
    var infoHere: Bool = true
    let onAdd: () -> Void
    @Environment(\.mekaReduceMotion) private var reduceMotion

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            HStack(spacing: MekaSpace.xs) {
                // A long title wraps rather than pushing + Add out (walk-through 2026-11-15 A11, seen on the Fold).
                Text(title).font(MekaType.upNextTitle).tracking(MekaType.upNextTitleTracking)
                    .foregroundStyle(palette.textPrimary).lineLimit(2)
                    .accessibilityAddTraits(.isHeader)
                Button {
                    withAnimation(MekaMotion.expand(reduced: reduceMotion)) { infoOpen.toggle() }
                } label: {
                    // Week 9 A15 (g16 4): help, not the thing to do: the quiet inks, so + Add keeps the page's one gold.
                    Text("i").font(MekaType.caption)
                        .foregroundStyle(LifePageRules.shared.INFO_IS_GOLD ? palette.accent : palette.textSecondary)
                        .frame(width: MekaSpace.l, height: MekaSpace.l)
                        .overlay(Circle().stroke(LifePageRules.shared.INFO_IS_GOLD ? palette.accent : palette.textTertiary, lineWidth: 1))
                }
                .buttonStyle(MekaPressStyle())
                .accessibilityLabel(LifePageRules.shared.INFO_LABEL)
                .accessibilityValue(infoOpen ? "Shown" : "Hidden")
                Spacer()
                if showsAdd && LifePageRules.shared.addShown(emptyCardAdds: emptyCardAdds) {
                    LifeAddButton(quiet: quietAdd, palette: palette, action: onAdd)
                        .layoutPriority(1)
                        .transition(.opacity)
                }
            }
            if infoOpen && infoHere { LifePageInfo(info: info, palette: palette) }
        }
    }
}

/// What a page's ⓘ unfolds: its help on a raised card.
struct LifePageInfo: View {
    let info: String
    let palette: MekaPalette

    var body: some View {
        Text(info).font(MekaType.caption).foregroundStyle(palette.textSecondary)
            .fixedSize(horizontal: false, vertical: true)
            .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(RoundedRectangle(cornerRadius: MekaRadius.s).fill(palette.surfaceRaised))
            .transition(.opacity)
    }
}

/// A page's + Add pill: gold, or outlined in ink when `quiet` (walk-through 2026-12-01 A16: something else on the page
/// already holds the one gold button; `LifePageRules.QUIET_ADD_IS_GOLD`). The fill and text blend between the two (a cross-fade under Reduce Motion).
struct LifeAddButton: View {
    let quiet: Bool
    let palette: MekaPalette
    let action: () -> Void
    @Environment(\.mekaReduceMotion) private var reduceMotion

    var body: some View {
        let gold = LifePageRules.shared.addIsGold(blank: quiet)
        let quietInk = LifePageRules.shared.QUIET_ADD_IS_GOLD ? palette.accent : palette.textPrimary
        Button(action: action) {
            Text(LifePageRules.shared.ADD).font(MekaType.captionStrong).foregroundStyle(gold ? palette.onAccent : quietInk)
                .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                .background(Capsule().fill(gold ? palette.accent : Color.clear))
                .overlay(Capsule().stroke(gold ? palette.accent : quietInk, lineWidth: 1))
                .fixedSize()
                .animation(MekaMotion.appear(reduced: reduceMotion), value: gold)
        }
        .buttonStyle(MekaPressStyle())
        .accessibilityLabel("Add")
    }
}

/// The three number tiles in a row: the number in the strong ink over its words (strong when lit, else the quiet grey;
/// walk-through 2026-12-06 A15: + Add is the page's one gold, so a lit number is no longer brass). Every tile fills the row's height, so
/// a one-line label's tile is never shorter than its two-line neighbours (walk-through 2026-11-08 A19).
struct LifeNumberTiles: View {
    let page: LifePageView
    let palette: MekaPalette

    var body: some View {
        HStack(spacing: MekaSpace.xs) {
            ForEach(0..<Int(page.tileCount), id: \.self) { i in
                let t = page.tileAt(index: Int32(i))
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text(t.number).font(MekaType.nowTitle).foregroundStyle(palette.textPrimary).lineLimit(1)
                    Text(LifePageRules.shared.tileLabel(label: t.label)).font(MekaType.caption)
                        .foregroundStyle(LifePageRules.shared.tileWords(t: t) == .strong ? palette.textPrimary : palette.textTertiary).lineLimit(2)
                }
                .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                .background(RoundedRectangle(cornerRadius: MekaRadius.s).fill(palette.surfaceRaised))
                .lightCardEdge(palette, radius: MekaRadius.s)
                .accessibilityElement(children: .combine)
            }
        }
        .fixedSize(horizontal: false, vertical: true)
    }
}

/// One card: its title and count, the link at the top right in the page's ink (walk-through 2026-12-06 A15: + Add is the
/// page's one gold), then at most five rows (or the card's empty line).
struct LifePageCardView: View {
    let card: PageCard
    let palette: MekaPalette
    let onMore: () -> Void
    let onRow: (PageRow) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: MekaSpace.xs) {
                // Walk-through 2026-12-06 A6 (g11a 1): a long title wraps; the count and "See all ›" keep their whole width.
                Text(card.title).font(MekaType.itemTitle).foregroundStyle(palette.textPrimary).accessibilityAddTraits(.isHeader)
                    .lineLimit(2).fixedSize(horizontal: false, vertical: true)
                if card.showsCount {
                    Text("\(card.count)").font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        .padding(.horizontal, MekaSpace.xs)
                        .background(Capsule().fill(palette.surface))
                        .fixedSize().layoutPriority(1)
                }
                Spacer(minLength: 0)
                if let more = card.more {
                    Button(action: onMore) {
                        Text("\(more) ›").font(MekaType.caption)
                            .foregroundStyle(LifePageRules.shared.LINK_IS_GOLD ? palette.accent : palette.textPrimary)
                    }
                    .buttonStyle(.plain)
                    .fixedSize().layoutPriority(1)
                }
            }
            .padding(.vertical, MekaSpace.xs)
            if card.rowCount == 0, let empty = card.empty {
                Text(LifePageRules.shared.shown(text: empty)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.bottom, MekaSpace.xs)
            }
            ForEach(0..<Int(card.rowCount), id: \.self) { i in
                let r = card.rowAt(index: Int32(i))
                Divider().overlay(palette.hairline)
                Button { onRow(r) } label: {
                    HStack(spacing: MekaSpace.xs) {
                        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                            Text(r.name).font(MekaType.body).foregroundStyle(palette.textPrimary).lineLimit(1)
                            if !r.line.isEmpty {
                                // Two lines: a long fact or emergency line comes whole from the core (A14). A22: where it
                                // wraps it breaks at a dot, each part keeping its page's glue ("… Fri 1 Jan / 7 work days").
                                let line = r.line
                                DotListText(text: line, style: .caption, glue: { DotBreak.shared.partAsDrawn(line: line, part: $0) }, maxLines: 2)
                                    .foregroundStyle(palette.textSecondary).lineLimit(2)
                            }
                        }
                        Spacer()
                        if !r.whenText.isEmpty {
                            // A lit day reads in the strong ink, semibold, not gold (walk-through 2026-12-06 A15).
                            let strong = LifePageRules.shared.rowDay(r: r) == .strong
                            Text(r.whenText).font(strong ? MekaType.captionStrong : MekaType.caption)
                                .foregroundStyle(strong ? palette.textPrimary : palette.textSecondary)
                        }
                    }
                    .padding(.vertical, MekaSpace.xs)
                    .contentShape(Rectangle())
                }
                .buttonStyle(MekaPressStyle())
                .accessibilityElement(children: .combine)
                .transition(.opacity)
            }
            // Why the card may be out of date (week 9 A11: Family's "Connect this device…" sat loose on the page): the
            // card's own last line, grey, as nothing in it fixes it.
            if let foot = card.foot {
                Text(LoneWordGlue.shared.kept(line: foot)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.bottom, MekaSpace.xs)
                    .accessibilityIdentifier("life-card-foot")
                    .transition(.opacity)
            }
        }
        .padding(.horizontal, MekaSpace.m).padding(.bottom, MekaSpace.xxs)
        .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surfaceRaised))
        .lightCardEdge(palette)
    }
}

/// A blank Life page's one line and its one button, in one raised card (walk-through 2026-11-22 A15: an empty page says
/// what to do once, not in its header, its tiles and each card). The page shows no tiles or cards under it.
struct LifeEmptyCard: View {
    let line: String
    let button: String
    let palette: MekaPalette
    let onTap: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(line).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
            Button(button, action: onTap)
                .buttonStyle(.borderedProminent)
                .tint(palette.accent)
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
    }
}

/// A blank page that is added to from elsewhere (Voice notes): its line and how to add one in one raised card, with
/// its one button when the page has one (walk-through 2026-12-01 A18: Voice notes said it in sentences on the page).
struct LifeEmptyNote: View {
    let line: String
    let how: String
    let palette: MekaPalette
    var button: String?
    var onTap: () -> Void = {}

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            Text(line).font(MekaType.body).foregroundStyle(palette.textPrimary)
                .fixedSize(horizontal: false, vertical: true)
            Text(how).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
            if let button {
                Button(button, action: onTap)
                    .buttonStyle(.borderedProminent)
                    .tint(palette.accent)
                    .padding(.top, MekaSpace.xs)
            }
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
    }
}
