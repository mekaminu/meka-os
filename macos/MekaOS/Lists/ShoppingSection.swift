@preconcurrency import MekaKit
import SwiftUI

/// SHOPPING on the Mac (family sharing, slice 1), like the Fold's: the shared shopping list, to buy in the order added,
/// then Got for a week. Clicking a row's ring ticks it (the ring sweeps, fills and draws its check, light haptic) and
/// the row glides under Got; clicking a got ring puts it back (tick haptic). Remove takes a row off for good; Clear
/// under Got clears what was bought. Reduce Motion: the check shown at once, cross-fades.
struct ShoppingSection: View {
    @Environment(CoreModel.self) private var model
    let palette: MekaPalette
    @State private var shopping = false

    var body: some View {
        let v = model.lists?.shopping
        let toBuy = v?.toBuy ?? []
        let got = v?.got ?? []
        HStack {
            Text(v?.line ?? "Nothing to buy")
                .font(MekaType.itemMeta)
                .foregroundStyle(palette.textSecondary)
                .contentTransition(.opacity)
            Spacer()
            // Shop mode (Checklists in tasks, slice 2): the list big, the display kept awake.
            if ShopModeRules.shared.offer(itemCount: Int32(toBuy.count + got.count)) {
                Button(ShopModeRules.shared.OPEN) { MekaHaptics.light(); shopping = true }
                    .buttonStyle(MekaPressStyle())
                    .font(MekaType.caption)
                    .foregroundStyle(palette.listInk(ListsGold.shared.LINK_IS_GOLD))
            }
        }
        .padding(.leading, MekaSpace.m)
        .padding(.bottom, MekaSpace.xs)
        .sheet(isPresented: $shopping) { ShopModeSheet(source: .shopping, palette: palette) }
        // Nil on a blank Lists page: its one line has said it (walk-through 2026-11-22, A15).
        if toBuy.isEmpty && got.isEmpty, let line = model.lists.flatMap({ ListsPageRules.shared.tabEmpty(view: $0, tab: "shopping") }) {
            EmptyLine(text: line, palette: palette)
        }
        ForEach(toBuy, id: \.id) { s in ShoppingRowView(item: s, palette: palette) }
        if !got.isEmpty {
            HStack {
                Text("GOT")
                    .font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
                    .foregroundStyle(palette.textTertiary)
                Spacer()
                Button("Clear") { model.clearGotShopping() }
                    .buttonStyle(MekaPressStyle())
                    .font(MekaType.caption)
                    .foregroundStyle(palette.listInk(ListsGold.shared.LINK_IS_GOLD))
            }
            .padding(.leading, MekaSpace.m)
            .padding(.top, MekaSpace.m)
            ForEach(got, id: \.id) { s in ShoppingRowView(item: s, palette: palette) }
        }
    }
}

private struct ShoppingRowView: View {
    @Environment(CoreModel.self) private var model
    let item: ShoppingItem
    let palette: MekaPalette

    var body: some View {
        HStack(spacing: MekaSpace.m) {
            Button {
                if item.got { model.putBackShopping(item.id) } else { model.gotShopping(item.id) }
            } label: {
                TickRingView(done: item.got, palette: palette, gold: ListsGold.shared.TICK_IS_GOLD)
                    .frame(width: 18, height: 18)
                    .contentShape(Circle())
            }
            .buttonStyle(MekaPressStyle())
            .accessibilityLabel((item.got ? "Put back " : "Got ") + item.title)
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                Text(item.title)
                    .font(MekaType.body)
                    .foregroundStyle(item.got ? palette.textTertiary : palette.textPrimary)
                if let meta = item.meta {
                    Text(meta).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                }
            }
            Spacer()
            Button("Remove") { model.removeShopping(item.id) }
                .buttonStyle(MekaPressStyle())
                .font(MekaType.caption)
                .foregroundStyle(palette.textSecondary)
        }
        // Walk-through 2026-11-22 A17: each thing to buy is its own card, as Renewals' are, not bare text on the page.
        .padding(.leading, MekaSpace.m)
        .padding(.trailing, MekaSpace.xs)
        .padding(.vertical, MekaSpace.xs)
        .background(RoundedRectangle(cornerRadius: MekaRadius.l).fill(palette.surface))
        .lightCardEdge(palette, radius: MekaRadius.l)
        .transition(.opacity)
    }
}

/// Add to shopping: one line, several things separated by commas ("milk, eggs").
struct AddShoppingRow: View {
    @Environment(CoreModel.self) private var model
    let palette: MekaPalette
    /// After an add (Lists' + Add closes and shows Shopping).
    var onAdded: () -> Void = {}
    @State private var text = ""

    var body: some View {
        TextField(ShoppingRules.shared.ADD_HINT, text: $text)
            .textFieldStyle(.roundedBorder)
            .onSubmit {
                guard !text.trimmingCharacters(in: .whitespaces).isEmpty else { return }
                model.addShopping(text); text = ""; onAdded()
            }
    }
}
