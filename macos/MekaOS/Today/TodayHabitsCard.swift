import SwiftUI
@preconcurrency import MekaKit

/// Goals with habits, step 5: Today's Habits card under Up next, the Mac twin of the Fold's `TodayHabitsCardView`
/// (design `docs/design/habits/TodayHabits.dc.html`, approved by Meka 2026-12-30). "Habits" with "2 of 5", See all
/// (opens the Habits sheet), a switch between the lists with habits today, a bar of kept (green) and missed (red), the
/// next three to mark, each with its kind tile, its line, a cross (missed) and a tick (kept or done), and a foot saying
/// how many are left with Undo for the last mark (`TodayHabitsRules`). A marked row folds away and the next rises in;
/// a finished list's foot turns green. Nothing on it is gold. Reduce Motion: cross-fades only.
struct TodayHabitsCardView: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @Environment(\.colorScheme) private var scheme
    let palette: MekaPalette
    /// The list he picked; nil follows the time of day.
    @State private var list: String?
    /// The last mark, for Undo: habit id and its day.
    @State private var last: (id: String, day: Int64)?

    var body: some View {
        if let card = model.todayHabits(list: list) {
            face(card)
        }
    }

    private func face(_ card: TodayHabitsCard) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            HStack(spacing: MekaSpace.xs) {
                Text(TodayHabitsRules.shared.TITLE).font(MekaType.upNextCardTitle).foregroundStyle(palette.textPrimary)
                    .accessibilityAddTraits(.isHeader)
                Text(card.count).font(MekaType.captionStrong).foregroundStyle(palette.textSecondary)
                    .padding(.horizontal, MekaSpace.xs).padding(.vertical, MekaSpace.xxs)
                    .background(Capsule().fill(palette.track))
                    .accessibilityLabel(card.countLabel)
                Spacer(minLength: 0)
                Button(TodayHabitsRules.shared.SEE_ALL) { MekaHaptics.light(); model.showHabits = true }
                    .buttonStyle(.plain).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    .accessibilityLabel(TodayHabitsRules.shared.SEE_ALL_LABEL)
                    .accessibilityIdentifier("today-habits-see-all")
            }
            if card.showsSwitch { listSwitch(card) }
            keptBar(card)
            VStack(spacing: 0) {
                ForEach(card.rows, id: \.id) { r in
                    row(r, day: card.day)
                        .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .bottom)))
                }
            }
            .animation(MekaMotion.replan(reduced: reduceMotion), value: card.rows.map(\.id))
            Rectangle().fill(palette.hairline).frame(height: 1)
            HStack {
                Text(card.foot).font(MekaType.caption)
                    .foregroundStyle(card.finished ? palette.success : palette.textSecondary)
                    .contentTransition(.opacity)
                Spacer(minLength: 0)
                if let l = last, l.day == card.day {
                    Button(TodayHabitsRules.shared.UNDO) {
                        MekaHaptics.tick()
                        model.setHabitMarkToday(l.id, day: l.day, kept: nil)
                        last = nil
                    }
                    .buttonStyle(.plain).font(MekaType.captionStrong).foregroundStyle(palette.textPrimary)
                    .accessibilityIdentifier("today-habits-undo")
                    .transition(.opacity)
                }
            }
            .animation(MekaMotion.appear(reduced: reduceMotion), value: card.foot)
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: MekaRadius.l).fill(palette.todayCardFill(.habits, dark: scheme == .dark)))
        .lightCardEdge(palette, radius: MekaRadius.l)
        .accessibilityIdentifier("today-habits")
    }

    private func listSwitch(_ card: TodayHabitsCard) -> some View {
        HStack(spacing: 0) {
            ForEach(card.lists, id: \.name) { l in
                Button {
                    guard !l.selected else { return }
                    MekaHaptics.tick()
                    list = l.name
                    last = nil
                } label: {
                    Text(l.name).font(l.selected ? MekaType.captionStrong : MekaType.caption)
                        .foregroundStyle(l.selected ? palette.textPrimary : palette.textSecondary)
                        .lineLimit(1)
                        .frame(maxWidth: .infinity, minHeight: 28)
                        .background(Capsule().fill(l.selected ? palette.surfaceRaised : Color.clear))
                        .contentShape(Capsule())
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(l.selected ? [.isSelected] : [])
                .accessibilityIdentifier("today-habits-list-\(l.name)")
            }
        }
        .padding(MekaSpace.xxs)
        .background(Capsule().fill(palette.track))
        .animation(MekaMotion.replan(reduced: reduceMotion), value: card.list)
    }

    private func keptBar(_ card: TodayHabitsCard) -> some View {
        GeometryReader { geo in
            let w = geo.size.width
            let k = w * CGFloat(card.keptShare)
            let m = w * CGFloat(card.missedShare)
            ZStack(alignment: .leading) {
                Capsule().fill(palette.track)
                HStack(spacing: 0) {
                    Rectangle().fill(palette.success).frame(width: k)
                    Rectangle().fill(palette.critical).frame(width: m)
                }
                .clipShape(Capsule())
            }
        }
        .frame(height: 4)
        .animation(MekaMotion.complete(reduced: reduceMotion), value: card.keptShare)
        .animation(MekaMotion.complete(reduced: reduceMotion), value: card.missedShare)
        .accessibilityHidden(true)
    }

    private func row(_ r: TodayHabitsRow, day: Int64) -> some View {
        HStack(spacing: MekaSpace.xs) {
            HabitKindIcon(avoid: r.avoid, palette: palette)
            VStack(alignment: .leading, spacing: 0) {
                Text(r.name).font(MekaType.taskTitle).foregroundStyle(palette.textPrimary).lineLimit(2)
                Text(r.meta).font(MekaType.caption).foregroundStyle(palette.textSecondary).lineLimit(1)
            }
            Spacer(minLength: 0)
            markButton(kept: false, label: r.missLabel, ink: palette.critical) {
                MekaHaptics.tick()
                model.setHabitMarkToday(r.id, day: day, kept: false)
                last = (r.id, day)
            }
            markButton(kept: true, label: r.keepLabel, ink: palette.success) {
                MekaHaptics.light()
                model.setHabitMarkToday(r.id, day: day, kept: true)
                last = (r.id, day)
            }
        }
        .frame(minHeight: 52)
        .accessibilityIdentifier("today-habits-row-\(r.id)")
    }

    private func markButton(kept: Bool, label: String, ink: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            ZStack {
                Circle().strokeBorder(ink.opacity(0.6), lineWidth: 1.5)
                Image(systemName: kept ? "checkmark" : "xmark").font(MekaType.upNextCardTitle).foregroundStyle(ink)
            }
            .frame(width: 36, height: 36)
            .contentShape(Circle())
        }
        .buttonStyle(MekaPressStyle())
        .accessibilityLabel(label)
    }
}
