@preconcurrency import MekaKit
import SwiftUI

/// Money redesign (B2) on the Mac, like the Fold's MoneySpendingBlocks: Spending's ring with the month's total in the
/// middle (click a category and the middle shows it, the other slices fade), the three tiles, the category rows (an icon
/// chip in the category's colour, the share, a thin bar against the biggest, the note against usual) and the latest
/// payments by day. Everything it says is the core's `MoneySpendingView`; these views only draw it.
///
/// Motion: the ring sweeps round from the top when it first shows (snaps with Reduce Motion); slices fade and the middle
/// cross-fades as a category is picked; bars grow to their length.

extension MekaPalette {
    /// A `MoneySpending` tone: 0–6 the money palette, the rest (and Other) quiet.
    func moneyTone(_ tone: Int32) -> Color {
        switch tone {
        case 0: return money1
        case 1: return money2
        case 2: return money3
        case 3: return money4
        case 4: return money5
        case 5: return money6
        case 6: return money7
        default: return textTertiary
        }
    }

    func moneyLine(_ tone: MoneyTone) -> Color {
        if tone == MoneyTone.good { return success }
        if tone == MoneyTone.over { return spendWarning }
        return textSecondary
    }

    /// Spending (week 8, A15, core `SpendingGold`): over usual or worth a look, Money's amber as on Trading, never gold.
    var spendWarning: Color { SpendingGold.shared.WARNING_IS_GOLD ? accent : money3 }

    /// Spending's links, arrows and money in: the strong ink; gold is for the tab's lead, Sort them.
    func spendInk(_ gold: Bool) -> Color { gold ? accent : textPrimary }

    /// Accounts (week 8, A15, core `MoneyAccountsGold`): a line that needs him in Money's amber, else the quiet grey.
    func accountsWarning(_ lit: Bool) -> Color {
        if !lit { return textSecondary }
        return MoneyAccountsGold.shared.WARNING_IS_GOLD ? accent : money3
    }

    /// Bills and its popovers (week 8, A15, core `MoneyBillsGold`): what needs a look in Money's amber, never gold.
    func billsWarning(_ lit: Bool, quiet: Color? = nil) -> Color {
        if !lit { return quiet ?? textSecondary }
        return MoneyBillsGold.shared.WARNING_IS_GOLD ? accent : money3
    }

    /// The More sheets and a cap's bar (week 8, A15, core `MoneyMoreGold`): what needs a look in Money's amber, never gold.
    func moreWarning(_ lit: Bool, quiet: Color? = nil) -> Color {
        if !lit { return quiet ?? textSecondary }
        return MoneyMoreGold.shared.WARNING_IS_GOLD ? accent : money3
    }

    /// An amount on Accounts: owed in Money's amber, anything else in the strong ink.
    func owedInk(_ owes: Bool) -> Color {
        if !owes { return textPrimary }
        return MoneyAccountsGold.shared.OWED_IS_GOLD ? accent : money3
    }
}

/// The nearest system symbol for the mockup's category icons.
func moneySymbol(_ icon: MoneyIcon) -> String {
    switch icon.name {
    case "CART": return "cart"
    case "FORK": return "fork.knife"
    case "CUP": return "cup.and.saucer"
    case "TAKEAWAY": return "takeoutbag.and.cup.and.straw"
    case "TRAIN": return "tram"
    case "FUEL": return "fuelpump"
    case "BILL": return "doc.text"
    case "REPEAT": return "repeat"
    case "BAG": return "bag"
    case "SHIRT": return "tshirt"
    case "HOME": return "house"
    case "HEART": return "heart"
    case "TICKET": return "ticket"
    case "PLANE": return "airplane"
    case "KID": return "figure.and.child.holdinghands"
    case "GIFT": return "gift"
    case "CASH": return "banknote"
    case "PERCENT": return "percent"
    case "IN": return "arrow.up"
    case "MOVE": return "arrow.left.arrow.right"
    default: return "ellipsis"
    }
}

/// A 32 pt rounded chip in the category's colour (13% wash) with its symbol in that colour.
struct MoneyIconChip: View {
    let icon: MoneyIcon
    let tone: Int32
    let palette: MekaPalette

    var body: some View {
        let c = palette.moneyTone(tone)
        RoundedRectangle(cornerRadius: MekaRadius.s, style: .continuous)
            .fill(c.opacity(0.13))
            .frame(width: 32, height: 32)
            .overlay(Image(systemName: moneySymbol(icon)).font(MekaType.caption).foregroundStyle(c))
            .accessibilityHidden(true)
    }
}

/// The ring (200 pt, a 16 pt band) and its middle; a click on the middle lets go of a picked category.
struct MoneyRingView: View {
    let spending: MoneySpendingView
    let focus: String?
    let palette: MekaPalette
    let reduced: Bool
    let onClear: () -> Void
    @State private var sweep: Double = 0

    var body: some View {
        let centre = MoneySpending.shared.focus(v: spending, key: focus)
        let gap = spending.slices.count > 1 ? 0.0035 : 0
        ZStack {
            Circle().stroke(palette.surfaceRaised, lineWidth: 16)
            ForEach(spending.slices, id: \.key) { s in
                let from = Double(s.start) * sweep
                let to = max(from + 0.001, (Double(s.start) + Double(s.sweep)) * sweep - gap)
                Circle()
                    .trim(from: from, to: to)
                    .stroke(palette.moneyTone(s.tone), lineWidth: 16)
                    .rotationEffect(.degrees(-90))
                    .opacity(MoneySpending.shared.lit(s: s, focus: focus, v: spending) ? 1 : 0.25)
            }
            // Walk-through A12 (2026-11-22): every line inside the ring's hole, a long one wrapping, never on the ring.
            VStack(spacing: MekaSpace.xxs) {
                Text(centre.top).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                Text(centre.big).font(MekaType.greeting).foregroundStyle(palette.textPrimary)
                if let sub = centre.sub {
                    Text(sub).font(MekaType.caption).foregroundStyle(palette.moneyLine(centre.tone))
                        .multilineTextAlignment(.center)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
            .frame(maxWidth: CGFloat(MoneySpending.shared.macRingTextPt))
            .id(centre.top + centre.big)
            .transition(.opacity)
        }
        .frame(width: 200, height: 200)
        .padding(MekaSpace.xs)
        .contentShape(Circle())
        .onTapGesture { if focus != nil { onClear() } }
        .animation(MekaMotion.appear(reduced: reduced), value: focus)
        .frame(maxWidth: .infinity)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(centre.spoken)
        .onAppear {
            if reduced { sweep = 1 } else { withAnimation(MekaMotion.appear(reduced: false)) { sweep = 1 } }
        }
    }
}

/// Came in · Bills to come · After bills (Left with no payday found) in raised tiles.
struct MoneyTilesView: View {
    let tiles: [MoneyTile]
    let palette: MekaPalette

    var body: some View {
        HStack(spacing: MekaSpace.xs) {
            ForEach(tiles, id: \.label) { t in
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text(t.label).font(MekaType.caption).foregroundStyle(palette.textSecondary).lineLimit(1).minimumScaleFactor(0.8)
                    // The figure whole ("£2,125.91"), stepping down to fit rather than cut (walk-through 2026-11-08, A3).
                    Text(t.value).font(MekaType.metaStrong).foregroundStyle(palette.spendInk(t.lit && SpendingGold.shared.MONEY_IN_IS_GOLD)).lineLimit(1)
                        .minimumScaleFactor(0.7)
                        .contentTransition(.opacity)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                .background(RoundedRectangle(cornerRadius: MekaRadius.m, style: .continuous).fill(palette.surfaceRaised))
                .accessibilityElement(children: .combine)
            }
        }
    }
}

/// A category row: chip, name and share, amount, the bar in its colour and the note; a click picks it on the ring.
struct MoneySpendRowView: View {
    let row: MoneySpendRow
    let picked: Bool
    let palette: MekaPalette
    let reduced: Bool
    let onPick: () -> Void
    @State private var shown: Double = 0
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        Button(action: onPick) {
            HStack(spacing: MekaSpace.m) {
                MoneyIconChip(icon: row.icon, tone: row.tone, palette: palette)
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    HStack(spacing: MekaSpace.xs) {
                        Text(row.label).font(MekaType.taskTitle).foregroundStyle(palette.textPrimary).lineLimit(1)
                        Text(row.pct).font(MekaType.caption).foregroundStyle(palette.smallInk(dark: scheme == .dark))
                        Spacer(minLength: 0)
                        Text(row.amount).font(MekaType.metaStrong).foregroundStyle(palette.textPrimary)
                    }
                    GeometryReader { g in
                        ZStack(alignment: .leading) {
                            Capsule().fill(palette.barTrack(dark: scheme == .dark))
                            Capsule().fill(palette.moneyTone(row.tone)).frame(width: g.size.width * min(max(shown, 0), 1))
                        }
                    }
                    .frame(height: 4)
                    Text(row.note).font(MekaType.caption).foregroundStyle(palette.moneyLine(row.noteTone))
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
            .padding(.vertical, MekaSpace.xs)
            .contentShape(Rectangle())
        }
        .buttonStyle(MekaPressStyle())
        .accessibilityLabel(row.spoken)
        .accessibilityAddTraits(picked ? [.isSelected] : [])
        .onAppear { if reduced { shown = Double(row.bar) } else { withAnimation(MekaMotion.appear(reduced: false)) { shown = Double(row.bar) } } }
        .onChange(of: row.bar) { _, b in withAnimation(reduced ? nil : MekaMotion.appear(reduced: false)) { shown = Double(b) } }
    }
}

/// A section's head in caps with a link in the strong ink on the right ("All 10 ›", "See all 42 ›").
/// A card's label as the approved mockup draws it (Money's mockup check, item 8): small, letter-spaced caps in the
/// secondary text colour at regular weight (`MekaType.cardLabel`), quiet over its card's numbers. Every Money tab's card
/// labels use it; `color` for the money check's brass one.
struct MoneyLabel: View {
    let text: String
    let palette: MekaPalette
    var color: Color? = nil

    init(_ text: String, palette: MekaPalette, color: Color? = nil) {
        self.text = text
        self.palette = palette
        self.color = color
    }

    var body: some View {
        Text(text).font(MekaType.cardLabel).tracking(MekaType.cardLabelTracking)
            .foregroundStyle(color ?? palette.textSecondary)
            .accessibilityAddTraits(.isHeader)
    }
}

struct MoneyHeadWithLink: View {
    let head: String
    let link: String?
    let palette: MekaPalette
    let onLink: () -> Void

    var body: some View {
        HStack {
            MoneyLabel(head, palette: palette)
            Spacer()
            if let l = link {
                Button(l, action: onLink).buttonStyle(MekaPressStyle()).font(MekaType.caption)
                    .foregroundStyle(palette.spendInk(SpendingGold.shared.LINK_IS_GOLD))
            }
        }
        .padding(.top, MekaSpace.xs)
    }
}

/// A day's line over its payments: "Today" and the day's money out.
struct MoneyDayHead: View {
    let day: MoneyPayDay
    let palette: MekaPalette

    var body: some View {
        HStack {
            Text(day.label).font(MekaType.caption).foregroundStyle(palette.textTertiary)
            Spacer()
            if let t = day.total { Text(t).font(MekaType.caption).foregroundStyle(palette.textTertiary) }
        }
        .padding(.top, MekaSpace.xs)
    }
}

/// Walk-through 2026-11-15, A21 (Light contrast): in Light a Money card (the raised surface) sits on the sheet's near-same
/// colour, so it gets a 1 pt edge in the track ink (the Fold's `lightCardEdge`); none in Dark.
struct MoneyLightEdge: ViewModifier {
    let palette: MekaPalette
    @Environment(\.colorScheme) private var scheme

    func body(content: Content) -> some View {
        content.overlay {
            if let edge = palette.pillEdge(dark: scheme == .dark) {
                RoundedRectangle(cornerRadius: MekaRadius.l, style: .continuous).strokeBorder(edge, lineWidth: 1)
            }
        }
    }
}

/// Money's layout rule (a) (Meka 2026-10-26 22:18): a section is a card, rounded and raised on the sheet, 16 pt in.
extension View {
    func moneyCard(_ palette: MekaPalette) -> some View {
        self.padding(MekaSpace.m)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.l, style: .continuous))
            .modifier(MoneyLightEdge(palette: palette))
    }
}

/// Money's top as the mockup (core MoneyHeader): the Updated pill on the title row, a refresh glyph and "Updated 06:10"
/// on the raised surface; a click asks the banks for a sync (the words cross-fade to "Updating…" and back; reduced motion
/// swaps them). VoiceOver hears "Updated 06:10, refresh".
struct MoneyUpdatedPill: View {
    let text: String
    let palette: MekaPalette
    let reduced: Bool
    let onRefresh: () -> Void

    var body: some View {
        Button(action: onRefresh) {
            HStack(spacing: MekaSpace.xxs) {
                Image(systemName: "arrow.clockwise").font(MekaType.caption)
                Text(text).font(MekaType.caption).lineLimit(1).contentTransition(.opacity)
            }
            .foregroundStyle(palette.textSecondary)
            .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
            .background(palette.surfaceRaised, in: Capsule())
        }
        .buttonStyle(MekaPressStyle())
        .animation(MekaMotion.appear(reduced: reduced), value: text)
        .accessibilityLabel(MoneyHeader.shared.spoken(pill: text))
    }
}
