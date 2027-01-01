@preconcurrency import MekaKit
import SwiftUI

/// Coloured tags on tasks, slice 7 (the Mac; Meka 2027-01-01 10:46: "so I can see them on the Today view after they are
/// added"): the tag on a task row, as on the Fold's `TaskTagPillView`: a 6 pt dot in the tag's colour and its name in
/// caption size on a faint tint of the same colour. Never gold (gold stays for what can be clicked) and not a click of
/// its own: the row opens as before. A recolour blends (catalogue: appear; Reduce Motion: at once).
struct TaskTagPill: View {
    @Environment(\.colorScheme) private var scheme
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let pill: TagPill
    let palette: MekaPalette

    var body: some View {
        let ink = pill.colour.ink(dark: scheme == .dark)
        HStack(spacing: MekaSpace.xxs) {
            Circle().fill(ink).frame(width: 6, height: 6)
            Text(pill.name).font(MekaType.caption).foregroundStyle(palette.textSecondary).lineLimit(1)
        }
        .padding(.horizontal, MekaSpace.xs)
        .background(Capsule().fill(ink.opacity(Self.tint)))
        .animation(MekaMotion.appear(reduced: reduceMotion), value: pill.colour)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(pill.name) tag")
        .accessibilityIdentifier("tag-pill")
    }

    /// How strong the pill's tint of its own colour is: faint, so the name reads in the secondary ink on it.
    static let tint = 0.16
}

/// The pill where a tag may come and go: it fades in when a tag is set and out when it is taken off (catalogue: appear;
/// Reduce Motion: a plain cross-fade, which is the same here).
struct TaskTagPillSlot: View {
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let pill: TagPill?
    let palette: MekaPalette

    var body: some View {
        ZStack {
            if let pill {
                TaskTagPill(pill: pill, palette: palette).transition(.opacity)
            }
        }
        .animation(MekaMotion.appear(reduced: reduceMotion), value: pill?.tagId)
    }
}

/// The filter row over the Day list ("All · Office · Home · …"), as on the Fold: the lit chip wears the strong ink's
/// edge as the list's other picked chips do (not gold); a tag's chip leads with its dot. Scrolls sideways when his tags
/// don't fit. Only a tag id (a String) goes back to the caller.
struct TagFilterRow: View {
    let chips: [TagFilterChip]
    let palette: MekaPalette
    let onPick: (String?) -> Void

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: MekaSpace.xxs) {
                ForEach(chips, id: \.label) { c in
                    TagFilterChipView(chip: c, palette: palette) { onPick(c.tagId) }
                }
            }
        }
        .accessibilityIdentifier("tag-filter-row")
    }
}

private struct TagFilterChipView: View {
    @Environment(\.colorScheme) private var scheme
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let chip: TagFilterChip
    let palette: MekaPalette
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: MekaSpace.xxs) {
                if let c = chip.colour { Circle().fill(c.ink(dark: scheme == .dark)).frame(width: 6, height: 6) }
                Text(chip.label).font(MekaType.caption).lineLimit(1)
                    .foregroundStyle(chip.selected ? palette.textPrimary : palette.textSecondary)
            }
            .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xxs)
            .background(Capsule().fill(palette.surfaceRaised))
            .overlay(Capsule().strokeBorder(chip.selected ? palette.textPrimary : Color.clear, lineWidth: 1))
            .animation(MekaMotion.appear(reduced: reduceMotion), value: chip.selected)
        }
        .buttonStyle(MekaPressStyle())
        .accessibilityLabel(TaskTagRules.shared.chipSpoken(chip: chip))
        .accessibilityAddTraits(chip.selected ? .isSelected : [])
        .accessibilityIdentifier("tag-filter-\(chip.tagId ?? "all")")
    }
}

/// Coloured tags, slice 8 (the Mac): a task's tag where there is no room for its name (the Calendar week's task chips
/// and blocks), a 6 pt dot in its colour, as the Fold's `TagDotMark`. A recolour blends (catalogue: appear; Reduce
/// Motion: at once). Hidden from VoiceOver: the chip or block says the tag.
struct TagDot: View {
    @Environment(\.colorScheme) private var scheme
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let colour: TagColour

    var body: some View {
        Circle().fill(colour.ink(dark: scheme == .dark)).frame(width: 6, height: 6)
            .animation(MekaMotion.appear(reduced: reduceMotion), value: colour)
            .accessibilityHidden(true)
            .accessibilityIdentifier("week-tag-dot")
    }
}
