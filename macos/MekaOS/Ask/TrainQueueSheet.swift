@preconcurrency import MekaKit
import SwiftUI

/// Ask → More → Train queue on the Mac (train-time queue, slice 1), like the Fold's TrainQueuePane: links and podcasts
/// saved for the commute (shared on the Fold, or pasted in the "+ Add a link" sheet), newest first. Click one to open it; Done when read or
/// listened to (it moves to "Done lately", with Not done), Remove for good. Only Strings cross to the core.
///
/// Found and fixing, week 8, A15: "+ Add a link" is the sheet's one gold thing (`QueueGold`); each row's Done and Not done and
/// a refused link's line are in the strong ink.
///
/// Motion: the sheet scale-fades (system); the summary and the field's line cross-fade; rows stagger in and move
/// between Waiting and Done lately on the expand spring; a save or Done gives a light haptic, a refusal, Not done or Remove
/// a tick. Reduce Motion: cross-fades.
struct TrainQueueSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    @State private var adding = false
    @State private var infoOpen = false
    @State private var said: CoreModel.QueueSaid?

    var body: some View {
        let v = model.queue ?? QueueView.companion.EMPTY
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            // Walk-through 2026-12-06 A15: what the queue keeps offline is behind the title's ⓘ, not under the rows. No
            // + Add here: the "+ Add a link" row below is the page's one add.
            LifePageHeader(title: QueueRules.shared.TITLE, info: QueueRules.shared.INFO, palette: palette, infoOpen: $infoOpen,
                           showsAdd: false) {}
                .staggeredAppear(0)
            Text(LoneWordGlue.shared.kept(line: v.summary)).font(MekaType.body).foregroundStyle(palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
                .contentTransition(.opacity)
                .animation(MekaMotion.appear(reduced: reduceMotion), value: v.summary)
                .staggeredAppear(1)
            // Walk-through week 5, A17: no open link box on the page; "+ Add a link" is a row opening the link's sheet.
            // Walk-through 2026-12-20 A11 (g11 7): what a save said is the add card's own last line, inside the same raised
            // card as the row (QueueRules.SAID_IN_ADD_CARD), not a loose caption between the card and Waiting.
            VStack(alignment: .leading, spacing: 0) {
                GoalAddRowButton(row: QueueRules.shared.addRow, palette: palette, gold: QueueGold.shared.ADD_ROW_IS_GOLD, inCard: true,
                                 bottomPadding: said != nil && QueueRules.shared.SAID_IN_ADD_CARD ? CGFloat(QueueRules.shared.SAID_GAP_DP) : MekaSpace.m) { adding = true }
                if let said {
                    Text(LoneWordGlue.shared.kept(line: said.line)).font(MekaType.caption)
                        .foregroundStyle(!said.refused ? palette.textSecondary : QueueGold.shared.REFUSED_IS_GOLD ? palette.accent : palette.textPrimary)
                        .fixedSize(horizontal: false, vertical: true)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, MekaSpace.l).padding(.bottom, MekaSpace.m)
                        .contentTransition(.opacity)
                        .transition(.opacity)
                }
            }
            .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
            .overlay { Color.clear.lightCardEdge(palette) }
            .animation(MekaMotion.appear(reduced: reduceMotion), value: said)
            .staggeredAppear(2)
            ScrollView {
                VStack(alignment: .leading, spacing: MekaSpace.xs) {
                    if !v.waiting.isEmpty { label("Waiting") }
                    ForEach(v.waiting, id: \.id) { row in
                        QueueRowView(row: row, palette: palette, primary: QueueGold.shared.DONE,
                                     onOpen: { open(row.url) },
                                     onPrimary: { model.queueDone(row.id, done: true) },
                                     onRemove: { model.removeFromQueue(row.id) })
                            .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
                    }
                    if !v.done.isEmpty { label("Done lately") }
                    ForEach(v.done, id: \.id) { row in
                        QueueRowView(row: row, palette: palette, primary: QueueGold.shared.NOT_DONE,
                                     onOpen: { open(row.url) },
                                     onPrimary: { model.queueDone(row.id, done: false) },
                                     onRemove: { model.removeFromQueue(row.id) })
                            .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
                    }
                }
                .animation(MekaMotion.expand(reduced: reduceMotion), value: v.waiting.map(\.id) + v.done.map(\.id))
            }
            .frame(maxHeight: 420)
            .staggeredAppear(3)
            HStack {
                Spacer()
                Button("Done") { dismiss() }.keyboardShortcut(.defaultAction)
            }
            .padding(.top, MekaSpace.m)
        }
        .padding(MekaSpace.l)
        .frame(width: 480)
        .background(palette.surface)
        .sheet(isPresented: $adding) {
            LineAddSheet(sheet: QueueRules.shared.addSheet, palette: palette,
                         canAdd: { QueueRules.shared.canAdd(text: $0) }, close: { adding = false }) { typed in
                Task {
                    guard let r = await model.addToQueue(typed) else { return }
                    said = r
                }
            }
        }
    }

    private func label(_ text: String) -> some View {
        Text(text.uppercased())
            .font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
            .foregroundStyle(palette.textTertiary)
            .padding(.top, MekaSpace.xs)
    }

    private func open(_ link: String) {
        if let url = URL(string: link) { openURL(url) }
    }
}

private struct QueueRowView: View {
    let row: QueueRow
    let palette: MekaPalette
    let primary: String
    let onOpen: () -> Void
    let onPrimary: () -> Void
    let onRemove: () -> Void

    var body: some View {
        HStack(spacing: MekaSpace.xs) {
            Button(action: onOpen) {
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text(LoneWordGlue.shared.kept(line: row.title)).font(MekaType.body)
                        .foregroundStyle(row.done ? palette.textSecondary : palette.textPrimary)
                        .lineLimit(2)
                    // Found and fixing week 10, A7 (g13 9), as the Fold: laid at its dots, each part whole.
                    DotListText(text: row.meta, style: .caption, glue: { LoneWordGlue.shared.partHeld(line: $0) }, maxLines: 2)
                        .foregroundStyle(palette.textSecondary).lineLimit(2)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .contentShape(Rectangle())
            }
            .buttonStyle(MekaPressStyle())
            .accessibilityLabel("Open \(row.spoken)")
            Button(primary, action: onPrimary)
                .mekaSlimPill(QueueGold.shared.ROW_ACTION_IS_GOLD ? palette.accent : palette.textPrimary, fill: palette.surfaceRaised)
                .accessibilityLabel("\(primary): \(row.title)")
            Button("Remove", action: onRemove)
                .mekaSlimPill(palette.textSecondary, fill: palette.surfaceRaised)
                .accessibilityLabel("Remove \(row.title)")
        }
        .padding(.horizontal, MekaSpace.m)
        .padding(.vertical, MekaSpace.xs)
        .background(palette.background, in: RoundedRectangle(cornerRadius: MekaRadius.m))
        // Walk-through 2026-11-15, A21 part 9: Light's 1 pt edge, so the row doesn't melt into the sheet.
        .lightCardEdge(palette)
        .mekaHoverLift()
    }
}
