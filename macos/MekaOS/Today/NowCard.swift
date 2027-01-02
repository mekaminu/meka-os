@preconcurrency import MekaKit
import AppKit
import SwiftUI

/// The "now" card in the menu-bar window (Fold modes, slice 3; the Mac's counterpart of the Fold's cover screen, which
/// it has no hinge for): the one thing that matters now with its one-tap actions, above the capture field. A booked
/// session (the Gym) on now or over offers Went and Didn't go.
/// Motion: when the thing changes, the content pushes in from the right; buttons press in (0.97) with a light haptic.
/// Reduce Motion: cross-fades, no press scale.
struct NowCard: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.colorScheme) private var scheme
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @Environment(\.openWindow) private var openWindow
    private var palette: MekaPalette { scheme == .dark ? .dark : .light }

    var body: some View {
        if let v = model.coverNow {
            VStack(alignment: .leading, spacing: MekaSpace.xs) {
                card(v)
                    .id(Self.key(v))
                    .transition(reduceMotion ? AnyTransition.opacity : AnyTransition.push(from: .trailing))
                if let then = v.thenLine {
                    Button(then) {
                        if let t = v.thenTask { openTask(t.id) } else if let e = v.thenEvent { openEvent(e) }
                    }
                    .buttonStyle(MekaPressStyle())
                    .font(MekaType.itemMeta).foregroundStyle(palette.textSecondary).lineLimit(1)
                    .disabled(v.thenTask == nil && v.thenEvent == nil)
                }
                if let needs = v.needsYouLine {
                    Button("\(needs) ›") { bringForward { model.go(to: .needsYou, reduced: reduceMotion) } }
                        .buttonStyle(MekaPressStyle())
                        .font(MekaType.itemMeta).foregroundStyle(palette.accent)
                }
            }
            .animation(MekaMotion.replan(reduced: reduceMotion), value: Self.key(v))
            .padding([.horizontal, .top], MekaSpace.m)
            .frame(width: 320, alignment: .leading)
        }
    }

    private func card(_ v: NowView) -> some View {
        NowCardFace(v: v, palette: palette, openTask: { openTask($0) }, openEvent: { openEvent($0) })
    }

    private static func key(_ v: NowView) -> String { "\(v.kind.name):\(v.task?.id ?? v.event?.id ?? v.session?.habitId ?? "")" }

    private func openTask(_ id: String) {
        bringForward {
            model.go(to: .today, reduced: reduceMotion)
            model.select(id, reduced: reduceMotion)
        }
    }

    private func openEvent(_ e: CalendarEvent) { bringForward { model.openEvent = e } }

    /// Brings MEKA's window forward (opening it if it was closed), then does what was asked there.
    private func bringForward(_ then: () -> Void) {
        NSApp.activate()
        if !NSApp.windows.contains(where: { $0.isVisible && $0.canBecomeMain }) { openWindow(id: "today") }
        then()
    }
}

/// The "now" card's face: label, title, line and its one-tap chips. The menu bar's card and Today's Up next (Fold review
/// 2026-10-09, item 3: Up next is the same card on every screen) both draw it; they differ only in where a task or an
/// event opens. Buttons press in (0.97) with a light haptic.
struct NowCardFace: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.openURL) private var openURL
    @Environment(\.colorScheme) private var scheme
    let v: NowView
    let palette: MekaPalette
    let openTask: (String) -> Void
    let openEvent: (CalendarEvent) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            // Calmer Today, slice 2 (the approved mockup): "UP NEXT · Carried over 5 days" on one row when the line is
            // short (core CoverNowRules.lineOnLabelRow), so the card is about half its old height.
            let lineOnLabel = CoverNowRules.shared.lineOnLabelRow(line: v.line)
            HStack(alignment: .firstTextBaseline, spacing: MekaSpace.xs) {
                Text(v.label.uppercased()).font(MekaType.sectionLabel)
                    .foregroundStyle(v.lit ? palette.accent : palette.textTertiary)
                Spacer(minLength: 0)
                if lineOnLabel, let line = v.line {
                    Text(line).font(MekaType.caption).foregroundStyle(palette.textSecondary).lineLimit(1)
                }
            }
            // The card's title role (text pass follow-up, Meka 2027-01-02): 14 pt semibold, every Today card title's step,
            // two lines at most then an ellipsis; only the greeting is larger.
            Text(v.title).font(MekaType.cardTitle).tracking(MekaType.cardTitleTracking).lineLimit(2).truncationMode(.tail)
                .foregroundStyle(v.kind == NowKind.clear ? palette.textSecondary : palette.textPrimary)
            // Coloured tags, slice 7 (the Mac): Up next's task shows its tag, beside the line (or alone under the title).
            let pill = v.task.flatMap { t in model.taskTags.isEmpty ? nil : model.tagPill(t) }
            if (!lineOnLabel && v.line != nil) || pill != nil {
                HStack(spacing: MekaSpace.xs) {
                    if !lineOnLabel, let line = v.line {
                        Text(line).font(MekaType.caption).foregroundStyle(palette.textSecondary).lineLimit(1)
                    }
                    TaskTagPillSlot(pill: pill, palette: palette)
                }
            }
            if !v.actions.isEmpty {
                HStack(spacing: MekaSpace.xs) {
                    ForEach(v.actions, id: \.name) { a in chip(a) }
                }
                .padding(.top, MekaSpace.xs)
            }
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: MekaRadius.l).fill(palette.todayCardFill(.upNext, dark: scheme == .dark)))
        .lightCardEdge(palette, radius: MekaRadius.l)
        .contentShape(Rectangle())
        .onTapGesture {
            if let t = v.task { openTask(t.id) } else if let e = v.event { openEvent(e) }
        }
    }

    private func chip(_ a: NowAction) -> some View {
        let primary = a == NowAction.join || a == NowAction.done || a == NowAction.went || (a == NowAction.maps && v.join == nil)
        return Button {
            // Went and Didn't go give their own haptics (light / tick) in the model, as from Today's session card.
            if a != NowAction.went && a != NowAction.didntGo { MekaHaptics.light() }
            switch a {
            case NowAction.join: if let s = v.join?.url, let url = URL(string: s) { openURL(url) }
            case NowAction.maps: if let q = v.mapsQuery, let url = EventDetailSheet.mapsURL(q) { openURL(url) }
            case NowAction.openEvent: if let e = v.event { openEvent(e) }
            case NowAction.done: if let id = v.task?.id { model.complete(id) }
            case NowAction.tomorrow: if let id = v.task?.id { model.snooze(id) }
            case NowAction.openTask: if let id = v.task?.id { openTask(id) }
            case NowAction.went: if let id = v.session?.habitId { model.sessionWent(id) }
            case NowAction.didntGo: if let id = v.session?.habitId { model.sessionMissed(id) }
            case NowAction.later: if let id = v.task?.id { model.moveLater(id) }
            // Break it down (Fold review 2026-10-12 17:56, item 5): the task opens with its checklist field focused.
            case NowAction.breakDown: if let id = v.task?.id { model.breakDownTaskID = id; openTask(id) }
            default: break
            }
        } label: {
            Text(Self.label(a, v))
                .font(MekaType.caption)
                .foregroundStyle(primary ? palette.onAccent : palette.textPrimary)
                .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                .background(Capsule().fill(primary ? palette.accent : palette.hairline))
        }
        .buttonStyle(MekaPressStyle())
    }

    static func label(_ a: NowAction, _ v: NowView) -> String {
        switch a {
        case NowAction.join: return v.join?.label ?? "Join"
        case NowAction.maps: return "Directions"
        case NowAction.done: return "Done"
        case NowAction.tomorrow: return "Tomorrow"
        case NowAction.went: return "Went"
        case NowAction.didntGo: return "Didn't go"
        case NowAction.later: return LateTaskRules.shared.MOVE_LATER
        case NowAction.breakDown: return CoverNowRules.shared.BREAK_DOWN_LABEL
        default: return "Open"
        }
    }
}
