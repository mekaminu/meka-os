import AppKit
import SwiftUI

// Motion foundation (build plan M1). Every screen builds its motion from these helpers so the catalogue in
// docs/build-plan.md is applied the same way everywhere and Reduce Motion is honoured in one place.
// The arithmetic matches android/.../designsystem/MotionMath.kt number for number.

enum MotionMath {
    /// Delay before item `index` of a staggered group appears, in seconds. Capped; zero when reduced. Expressive
    /// (Appearance → Motion) spaces items wider apart.
    static func staggerDelay(index: Int, reduced: Bool, expressive: Bool = false) -> Double {
        if reduced || index <= 0 { return 0 }
        let step = expressive ? MekaChoreography.expressiveStaggerStep : MekaChoreography.staggerStep
        return Double(min(index, MekaChoreography.staggerMaxSteps)) * step
    }

    /// Time a staggered group of `count` items takes to start appearing, in seconds.
    static func staggerSpan(count: Int, reduced: Bool, expressive: Bool = false) -> Double {
        count <= 0 ? 0 : staggerDelay(index: count - 1, reduced: reduced, expressive: expressive)
    }

    /// How far (pt) an appearing item rises from: further in Expressive.
    static func riseDistance(expressive: Bool) -> CGFloat {
        expressive ? MekaChoreography.expressiveRiseDistance : MekaChoreography.riseDistance
    }

    /// How long a count-up runs, in seconds: longer in Expressive.
    static func countUpDuration(expressive: Bool) -> Double {
        expressive ? MekaChoreography.expressiveCountUp : MekaChoreography.countUp
    }

    /// Scale an appearing item starts from: Expressive grows it from 0.96; Subtle and reduced motion never scale.
    static func entryScale(expressive: Bool, reduced: Bool) -> CGFloat {
        reduced || !expressive ? 1 : MekaChoreography.expressiveEntryScale
    }

    /// Scale of anything clickable while held (feedback motion, motion pass 2): 0.97 in Subtle and Expressive; Off never
    /// scales (a brief dim instead, `pressOpacity`).
    static func pressScale(pressed: Bool, reduced: Bool) -> CGFloat {
        pressed && !reduced ? MekaChoreography.pressScale : 1
    }

    /// Opacity of a held item: only Motion → Off dims it, since it doesn't press in.
    static func pressOpacity(pressed: Bool, reduced: Bool) -> Double {
        pressed && reduced ? 0.85 : 1
    }

    /// How far (pt) a card lifts while the pointer is over it. None with Motion → Off.
    static func hoverLift(hovering: Bool, reduced: Bool) -> CGFloat {
        hovering && !reduced ? MekaChoreography.hoverLift : 0
    }

    /// The brass sync ring's longest arc (degrees), so the turning gap reads as motion (motion pass 2, slice 3).
    static let ringArcDegrees: Double = 300

    /// The ring's arc as it fills (`progress` 0…1); the Fold fills it with the pull, the Mac shows it full.
    static func ringSweepDegrees(progress: Double) -> Double { ringArcDegrees * min(max(progress, 0), 1) }

    /// The ring's turn (degrees) `elapsed` seconds into a sync: one turn per `syncSpinPeriod`; still with Motion → Off.
    static func ringSpinDegrees(elapsed: Double, reduced: Bool) -> Double {
        if reduced || elapsed <= 0 { return 0 }
        let period = MekaChoreography.syncSpinPeriod
        return elapsed.truncatingRemainder(dividingBy: period) / period * 360
    }

    /// How much longer (seconds) the ring stays after a sync that took `elapsed`, so a quick sync is still seen.
    static func ringHold(elapsed: Double) -> Double { max(MekaChoreography.syncSpinPeriod - elapsed, 0) }

    /// Completing a task (motion pass 2, slice 4): how long (seconds) the ring-and-check draw runs before the row
    /// leaves. Motion → Off: no draw, shown done at once.
    static func checkDraw(reduced: Bool) -> Double { reduced ? 0 : MekaChoreography.checkDraw }

    /// Where the ring has closed, the fill starts flooding in and the check starts to stroke (fractions of the draw).
    static let checkRingEnd: Double = 0.5
    static let checkFillStart: Double = 0.35
    static let checkStrokeStart: Double = 0.5

    /// The accent ring's sweep (degrees) `fraction` of the way through the draw: once round in the first half.
    static func checkRingDegrees(_ fraction: Double) -> Double { 360 * easeOutCubic(fraction / checkRingEnd) }

    /// How solid the fill inside the ring is: it floods in as the ring closes.
    static func checkFill(_ fraction: Double) -> Double {
        min(max((fraction - checkFillStart) / (checkStrokeStart - checkFillStart), 0), 1)
    }

    /// How much of the check's stroke is drawn (0…1): it strokes in over the second half, short leg first.
    static func checkStroke(_ fraction: Double) -> Double {
        easeOutCubic((fraction - checkStrokeStart) / (1 - checkStrokeStart))
    }

    /// A tick that stays ticked (motion pass 2, slice 6: a habit, a routine step, Went on the Gym card): what the check
    /// does when `done` is seen, given what it was before (`wasDone`, nil the first time it is shown). Only a change to
    /// done draws; something already done when it appears shows done at once; unticking returns to rest at once.
    /// Motion → Off: never draws. The same as the Fold's `MotionMath.tickDraw`.
    static func tickDraw(wasDone: Bool?, done: Bool, reduced: Bool) -> TickDraw {
        if !done { return .rest }
        if wasDone != false || reduced { return .done }
        return .draw
    }

    /// Empty states (motion pass 2, slice 5): how far into a breath the brass ring is `elapsed` seconds after it
    /// appeared, 0 (out) → 1 (in) → 0 over `emptyBreathPeriod`, a smooth cosine. Motion → Off: held still, fully in.
    static func breath(elapsed: Double, reduced: Bool) -> Double {
        if reduced { return 1 }
        let period = MekaChoreography.emptyBreathPeriod
        let phase = max(elapsed, 0).truncatingRemainder(dividingBy: period) / period
        return min(max(0.5 - 0.5 * cos(2 * Double.pi * phase), 0), 1)
    }

    /// The breathing ring's smallest size and faintest glow (the same as the Fold's).
    static let breathMinScale: Double = 0.92
    static let breathMinGlow: Double = 0.35

    /// The ring's size at `breath` (0…1): from `breathMinScale` out to full size in.
    static func breathScale(_ breath: Double) -> Double { breathMinScale + (1 - breathMinScale) * min(max(breath, 0), 1) }

    /// How strongly the ring's glow shows at `breath`: never gone, so it reads as resting, not blinking.
    static func breathGlow(_ breath: Double) -> Double { breathMinGlow + (1 - breathMinGlow) * min(max(breath, 0), 1) }

    /// Ease-out cubic: fast start, gentle landing.
    static func easeOutCubic(_ fraction: Double) -> Double {
        let f = min(max(fraction, 0), 1)
        let inv = 1 - f
        return 1 - inv * inv * inv
    }

    /// The opening moment's Day ring (motion pass 2, slice 7), number for number with the Fold. `.full` (the first open
    /// of the day): the brass mark draws round over `dayRingMarkDuration`, the hour marks fading in one by one behind it
    /// (`dayRingHour`); halfway through, the arcs grow in one after another (the stagger apart, each over
    /// `dayRingArcDuration`) and the now needle sweeps from midnight to now (`dayRingNeedleDuration`); once the mark has
    /// closed the centre counts up. Expressive runs the three `expressiveDayRingScale` times longer (Living Today,
    /// slice 2). `.quick` (later opens and every return to Today after a while): the mark, hour marks and needle draw
    /// round together over `dayRingQuickDuration` (0.9 s Expressive, 0.5 s Subtle), the arcs and tiles growing over its
    /// last three quarters as the centre counts up. `.still` (Off): at once. Each returns 0 → 1 for `elapsed` seconds
    /// since Today appeared.
    static func dayRingMark(elapsed: Double, play: DayRingPlayback, expressive: Bool = false) -> Double {
        switch play {
        case .still: 1
        case .quick: easeOutCubic(elapsed / dayRingQuickDuration(expressive: expressive))
        case .full: easeOutCubic(elapsed / dayRingMarkDuration(expressive: expressive))
        }
    }

    /// How far arc `index` (clockwise order) has grown from its start.
    static func dayRingArc(elapsed: Double, index: Int, play: DayRingPlayback, expressive: Bool) -> Double {
        switch play {
        case .still: 1
        case .quick: quickLate(elapsed: elapsed, expressive: expressive)
        case .full:
            easeOutCubic((elapsed - dayRingMarkDuration(expressive: expressive) / 2
                    - staggerDelay(index: index, reduced: false, expressive: expressive))
                / dayRingArcDuration(expressive: expressive))
        }
    }

    /// How far the now needle has swept from midnight (the top) towards now.
    static func dayRingNeedle(elapsed: Double, play: DayRingPlayback, expressive: Bool = false) -> Double {
        switch play {
        case .still: 1
        case .quick: easeOutCubic(elapsed / dayRingQuickDuration(expressive: expressive))
        case .full:
            easeOutCubic((elapsed - dayRingMarkDuration(expressive: expressive) / 2) / dayRingNeedleDuration(expressive: expressive))
        }
    }

    /// How strongly hour mark `hour` (0–23, midnight at the top) shows: in full each fades in as the drawing mark
    /// reaches it, one after another round the dial (over `dayRingHourFade` hours of the dial, paced so the last, 23:00,
    /// is fully in as the mark closes); in the quick draw they
    /// all come up together with the mark (`mark` is `dayRingMark`'s value); Off: shown.
    static func dayRingHour(mark: Double, hour: Int, play: DayRingPlayback) -> Double {
        switch play {
        case .still: 1
        case .quick: min(max(mark, 0), 1)
        case .full: min(max((mark * (24 + dayRingHourFade) - Double(hour)) / dayRingHourFade, 0), 1)
        }
    }

    /// The centre's count-up fraction (linear; `countUpValue` eases it).
    static func dayRingCount(elapsed: Double, play: DayRingPlayback, expressive: Bool) -> Double {
        switch play {
        case .still: 1
        case .quick: min(max(elapsed / dayRingQuickDuration(expressive: expressive), 0), 1)
        case .full: min(max((elapsed - dayRingMarkDuration(expressive: expressive)) / countUpDuration(expressive: expressive), 0), 1)
        }
    }

    /// When the whole opening has landed for a ring of `arcs` arcs and `tiles` live tiles (seconds), so the timeline
    /// can pause.
    static func dayRingTotal(arcs: Int, play: DayRingPlayback, expressive: Bool, tiles: Int = 0) -> Double {
        switch play {
        case .still: return 0
        case .quick: return dayRingQuickDuration(expressive: expressive)
        case .full:
            let mark = dayRingMarkDuration(expressive: expressive)
            let arc = dayRingArcDuration(expressive: expressive)
            return max(
                mark / 2 + staggerSpan(count: arcs, reduced: false, expressive: expressive) + arc,
                mark / 2 + dayRingNeedleDuration(expressive: expressive),
                mark + countUpDuration(expressive: expressive),
                tiles > 0 ? mark + staggerSpan(count: tiles, reduced: false, expressive: expressive) + arc : 0
            )
        }
    }

    /// The live tiles under the Day ring (the opening moment, part 2), number for number with the Fold: `.full` — once
    /// the mark has closed, tile `index` fades and rises in (the stagger apart, each over `dayRingArcDuration`) while
    /// its number counts up with the centre; `.quick` over the quick draw's last three quarters; `.still` at once.
    static func dayTile(elapsed: Double, index: Int, play: DayRingPlayback, expressive: Bool) -> Double {
        switch play {
        case .still: 1
        case .quick: quickLate(elapsed: elapsed, expressive: expressive)
        case .full:
            easeOutCubic((elapsed - dayRingMarkDuration(expressive: expressive)
                    - staggerDelay(index: index, reduced: false, expressive: expressive))
                / dayRingArcDuration(expressive: expressive))
        }
    }

    /// The first open's mark: 0.6 s, Expressive 0.84 s.
    static func dayRingMarkDuration(expressive: Bool) -> Double {
        expressiveRing(MekaChoreography.dayRingMark, expressive: expressive)
    }

    /// Each arc's growth in the first open: 0.36 s, Expressive 0.504 s.
    static func dayRingArcDuration(expressive: Bool) -> Double {
        expressiveRing(MekaChoreography.dayRingArc, expressive: expressive)
    }

    /// The first open's needle sweep: 0.72 s, Expressive 1.008 s.
    static func dayRingNeedleDuration(expressive: Bool) -> Double {
        expressiveRing(MekaChoreography.dayRingNeedle, expressive: expressive)
    }

    /// The quick draw (later opens, returns to Today): 0.5 s Subtle, 0.9 s Expressive.
    static func dayRingQuickDuration(expressive: Bool) -> Double {
        expressive ? MekaChoreography.expressiveDayRingQuick : MekaChoreography.dayRingQuick
    }

    /// How many hours of the dial each hour mark takes to fade in behind the drawing mark (first open).
    static let dayRingHourFade: Double = 1.5

    private static func expressiveRing(_ seconds: Double, expressive: Bool) -> Double {
        // Rounded to the millisecond, like the Fold's whole-millisecond durations.
        expressive ? (seconds * Double(MekaChoreography.expressiveDayRingScale) * 1000).rounded() / 1000 : seconds
    }

    /// The quick draw's arcs and tiles: they grow over its last three quarters, after the mark has begun.
    private static func quickLate(elapsed: Double, expressive: Bool) -> Double {
        let d = dayRingQuickDuration(expressive: expressive)
        return easeOutCubic((elapsed - d / 4) / (d * 3 / 4))
    }

    /// The greeting's letters on the first open of the day (`.full`): letter `index` fades in `greetingLetter` after
    /// the one before, over `greetingLetterFade`. Later opens and Off: shown at once (1).
    static func greetingLetter(elapsed: Double, index: Int, play: DayRingPlayback) -> Double {
        guard play == .full else { return 1 }
        return easeOutCubic((elapsed - Double(max(index, 0)) * MekaChoreography.greetingLetter) / MekaChoreography.greetingLetterFade)
    }

    /// How far (pt) the greeting rises as its letters fade in.
    static let greetingLetterRise: CGFloat = 6

    /// When the last of `letters` letters has faded in (seconds).
    static func greetingTotal(letters: Int, play: DayRingPlayback) -> Double {
        guard play == .full, letters > 0 else { return 0 }
        return Double(letters - 1) * MekaChoreography.greetingLetter + MekaChoreography.greetingLetterFade
    }

    /// The number a count-up shows at `fraction` of the way from `from` to `to`. Lands exactly on `to`.
    static func countUpValue(from: Int, to: Int, fraction: Double) -> Int {
        if fraction >= 1 { return to }
        return Int((Double(from) + Double(to - from) * easeOutCubic(fraction)).rounded())
    }

    /// A list's foot above a bar (Today's capture field): rows fade out over the last `footFade` points instead of
    /// being cut mid-row where the list meets the bar (Fold review 2026-10-08, item 4).
    static let footFade: CGFloat = 24

    /// Opacity `fromFoot` points above the list's foot: 0 at the foot, fully shown from `footFade` up.
    static func footAlpha(fromFoot: CGFloat) -> CGFloat { min(max(fromFoot / footFade, 0), 1) }

    /// True when the list's bottom padding keeps the last row out of the fade once scrolled to the end.
    static func footClear(bottomPadding: CGFloat) -> Bool { bottomPadding >= footFade }

    /// Swipe actions (motion pass 2, feedback motion): how far a drag of `dx` points is towards arming, 0…1 at
    /// `MekaChoreography.swipeArmDistance`. Matches the Fold's MotionMath.swipe* number for number.
    static func swipeProgress(dx: CGFloat) -> Double { Double(min(abs(dx) / MekaChoreography.swipeArmDistance, 1)) }

    /// Which way a drag of `dx` is armed: 1 (right), -1 (left), or 0 short of the arm distance.
    static func swipeArmed(dx: CGFloat) -> Int {
        if dx >= MekaChoreography.swipeArmDistance { return 1 }
        if dx <= -MekaChoreography.swipeArmDistance { return -1 }
        return 0
    }

    static let swipeMinTint: Double = 0.3
    static let swipeIconFrom: Double = 0.6
    static let swipeIconFade: Double = 0.4
    static let swipeWashMax: Double = 0.18

    /// Opacity of the action's colour: nothing at rest, a light wash once it moves, the full colour at the arm point.
    static func swipeTint(_ progress: Double) -> Double {
        progress <= 0 ? 0 : swipeMinTint + (1 - swipeMinTint) * min(max(progress, 0), 1)
    }

    /// Scale of the action's icon: grows with the drag, pops to `swipeIconPopScale` once armed; Off: full size.
    static func swipeIconScale(_ progress: Double, armed: Bool, reduced: Bool) -> Double {
        if reduced { return 1 }
        if armed { return Double(MekaChoreography.swipeIconPopScale) }
        return swipeIconFrom + (1 - swipeIconFrom) * min(max(progress, 0), 1)
    }

    /// Opacity of the action's icon and label: fades in over the first `swipeIconFade` of the way.
    static func swipeIconAlpha(_ progress: Double) -> Double { min(max(progress / swipeIconFade, 0), 1) }

    /// How strongly Needs you's card takes on the colour of the move it leans to.
    static func swipeWash(_ progress: Double) -> Double { swipeWashMax * min(max(progress, 0), 1) }

    // List → detail container transform (motion pass 2, screen-level motion). Matches the Fold's
    // MotionMath.container* number for number.

    static let containerFadeFrom: Double = 0.2
    static let containerFadeTo: Double = 0.6

    /// Where the tapped row sits relative to the detail (both in the same, global, coordinates), clamped to the
    /// detail's height. Nil without a row or when none of it shows: the detail then pushes across as before.
    static func containerOrigin(row: CGRect?, pane: CGRect) -> CGRect? {
        guard let row else { return nil }
        let h = pane.height
        let top = min(max(row.minY - pane.minY, 0), h)
        let bottom = min(max(row.maxY - pane.minY, 0), h)
        if bottom - top < 1 || row.width < 1 { return nil }
        return CGRect(x: row.minX - pane.minX, y: top, width: row.width, height: bottom - top)
    }

    /// The container at `progress` of the expand spring, edge by edge from the row to the detail (clamped 0…1).
    /// Nonisolated: a `Shape`'s `path(in:)` calls it off the main actor.
    nonisolated static func containerBounds(from: CGRect, to: CGRect, progress: Double) -> CGRect {
        let p = CGFloat(min(max(progress, 0), 1))
        func lerp(_ a: CGFloat, _ b: CGFloat) -> CGFloat { a + (b - a) * p }
        let left = lerp(from.minX, to.minX), top = lerp(from.minY, to.minY)
        let right = lerp(from.maxX, to.maxX), bottom = lerp(from.maxY, to.maxY)
        return CGRect(x: left, y: top, width: right - left, height: bottom - top)
    }

    /// A corner of the container: the row's rounding easing into the detail's.
    nonisolated static func containerCorner(from: CGFloat, to: CGFloat, progress: Double) -> CGFloat {
        from + (to - from) * CGFloat(min(max(progress, 0), 1))
    }

    /// The detail's content: hidden while the container is row-sized, fading in from 20 % to 60 % of the way.
    static func containerContentAlpha(_ progress: Double) -> Double {
        min(max((progress - containerFadeFrom) / (containerFadeTo - containerFadeFrom), 0), 1)
    }
}

/// What a staying tick does (`MotionMath.tickDraw`): at rest (an outline), draw the check in, or show it done at once.
enum TickDraw: Equatable { case rest, draw, done }

/// How the Day ring plays as Today opens (the core's `DayRingPlay`): in full, quickly, or drawn at once (Off).
enum DayRingPlayback: Equatable { case full, quick, still }

/// Fades an item up after `index × 40 ms` (Expressive: 60 ms apart, rising further, growing from 0.96 and settling on
/// the slower appear spring, about 1.4x longer). When `play` is false it is simply there. Motion → Off: cross-fade only.
private struct StaggeredAppear: ViewModifier {
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @Environment(\.mekaExpressiveMotion) private var expressive
    @Environment(\.mekaStaggerPlays) private var groupPlays
    let index: Int
    let play: Bool
    @State private var shown = false

    func body(content: Content) -> some View {
        let visible = shown || !play || !groupPlays
        content
            .opacity(visible ? 1 : 0)
            .scaleEffect(visible ? 1 : MotionMath.entryScale(expressive: expressive, reduced: reduceMotion))
            .offset(y: visible || reduceMotion ? 0 : MotionMath.riseDistance(expressive: expressive))
            .onAppear {
                guard play, groupPlays, !shown else { return }
                let delay = MotionMath.staggerDelay(index: index, reduced: reduceMotion, expressive: expressive)
                withAnimation(MekaMotion.appear(reduced: reduceMotion, expressive: expressive).delay(delay)) {
                    shown = true
                }
            }
    }
}

extension View {
    /// The list's foot fades into the bar below it (`MotionMath.footFade`) rather than cutting a row in half. Pair it
    /// with a bottom padding of at least that much so the last row scrolls fully clear. No motion of its own.
    func footFade() -> some View {
        mask {
            VStack(spacing: 0) {
                Rectangle()
                LinearGradient(colors: [.black, .clear], startPoint: .top, endPoint: .bottom)
                    .frame(height: MotionMath.footFade)
            }
        }
    }

    /// Item `index` of a staggered group (catalogue: sections 40 ms apart, timeline blocks cascade).
    func staggeredAppear(_ index: Int, play: Bool = true) -> some View {
        modifier(StaggeredAppear(index: index, play: play))
    }
}

/// A number that counts up to `value` when it first appears and rolls to new values after. Reduce Motion: no count.
struct CountUpText: View {
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @Environment(\.mekaExpressiveMotion) private var expressive
    let value: Int
    let format: (Int) -> String
    @State private var from = 0
    @State private var target = 0
    @State private var start: Date?

    init(_ value: Int, format: @escaping (Int) -> String = { "\($0)" }) {
        self.value = value
        self.format = format
    }

    var body: some View {
        TimelineView(.animation(paused: start == nil)) { context in
            Text(format(shown(at: context.date)))
                .monospacedDigit()
        }
        .accessibilityLabel(format(value))
        .onAppear { retarget(to: value, from: 0) }
        .onChange(of: value) { old, new in retarget(to: new, from: old) }
    }

    private func shown(at date: Date) -> Int {
        guard let start else { return target }
        let fraction = date.timeIntervalSince(start) / MotionMath.countUpDuration(expressive: expressive)
        return MotionMath.countUpValue(from: from, to: target, fraction: fraction)
    }

    private func retarget(to new: Int, from old: Int) {
        target = new
        guard !reduceMotion, old != new else { start = nil; return }
        from = old
        start = .now
        let duration = MotionMath.countUpDuration(expressive: expressive)
        Task { @MainActor in
            try? await Task.sleep(for: .seconds(duration))
            if target == new { start = nil }
        }
    }
}

/// Skeleton rows with a slow shimmer: the catalogue's loading state (never a spinner on its own).
struct SkeletonRows: View {
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let count: Int
    let rowHeight: CGFloat
    let palette: MekaPalette

    init(count: Int = 3, rowHeight: CGFloat = 36, palette: MekaPalette) {
        self.count = count
        self.rowHeight = rowHeight
        self.palette = palette
    }

    var body: some View {
        TimelineView(.animation(paused: reduceMotion)) { context in
            let t = reduceMotion ? 0 : context.date.timeIntervalSinceReferenceDate
                .truncatingRemainder(dividingBy: MekaChoreography.shimmerPeriod) / MekaChoreography.shimmerPeriod
            VStack(alignment: .leading, spacing: MekaSpace.xs) {
                ForEach(0..<count, id: \.self) { i in
                    GeometryReader { geo in
                        let x = (t * 3 - 1) * geo.size.width
                        RoundedRectangle(cornerRadius: MekaRadius.m)
                            .fill(reduceMotion ? AnyShapeStyle(palette.surfaceRaised) : AnyShapeStyle(LinearGradient(
                                colors: [palette.surfaceRaised, palette.hairline, palette.surfaceRaised],
                                startPoint: UnitPoint(x: (x - geo.size.width * 0.4) / max(geo.size.width, 1), y: 0.5),
                                endPoint: UnitPoint(x: (x + geo.size.width * 0.4) / max(geo.size.width, 1), y: 0.5))))
                    }
                    .frame(height: rowHeight)
                    .frame(maxWidth: i == count - 1 ? CGFloat(240) : CGFloat.infinity, alignment: .leading)
                }
            }
        }
        .accessibilityLabel("Loading")
    }
}

/// Every plain button in the app presses in as it's clicked (scale 0.97 on the complete spring; feedback motion,
/// motion pass 2): cards, More rows, text actions and chips, before what they open scale-fades in. It draws only the
/// label, like `.plain`. Motion → Off: a brief dim instead.
struct MekaPressStyle: ButtonStyle {
    @Environment(\.mekaReduceMotion) private var reduceMotion

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(MotionMath.pressScale(pressed: configuration.isPressed, reduced: reduceMotion))
            .opacity(MotionMath.pressOpacity(pressed: configuration.isPressed, reduced: reduceMotion))
            .animation(MekaMotion.complete(reduced: reduceMotion), value: configuration.isPressed)
    }
}

/// A quiet action as a slim pill (week 8, A15: no bare small words to click): its label in `ink` on `fill`, the whole
/// capsule clickable, pressing in like every button. The label cross-fades when it changes (Allow editing ↔ Stop editing).
struct MekaSlimPill: View {
    let label: String
    let ink: Color
    let fill: Color
    var font: Font = MekaType.itemMeta
    var spoken: String?
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(label).font(font).foregroundStyle(ink).lineLimit(1)
                .contentTransition(.opacity)
                .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xxs)
                .background(fill, in: Capsule())
                .contentShape(Capsule())
        }
        .buttonStyle(MekaPressStyle())
        .fixedSize()
        .accessibilityLabel(spoken ?? label)
    }
}

/// The same slim pill for a button that keeps its own label and closure (a row's or a sheet's Remove, Done, Paid).
struct MekaSlimPillStyle: ButtonStyle {
    let ink: Color
    let fill: Color
    @Environment(\.mekaReduceMotion) private var reduceMotion

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(MekaType.caption).foregroundStyle(ink).lineLimit(1)
            .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xxs)
            .background(fill, in: Capsule())
            .contentShape(Capsule())
            .fixedSize()
            .scaleEffect(MotionMath.pressScale(pressed: configuration.isPressed, reduced: reduceMotion))
            .opacity(MotionMath.pressOpacity(pressed: configuration.isPressed, reduced: reduceMotion))
            .animation(MekaMotion.complete(reduced: reduceMotion), value: configuration.isPressed)
    }
}

extension View {
    /// Week 8, A15: no bare small words to click.
    func mekaSlimPill(_ ink: Color, fill: Color) -> some View { buttonStyle(MekaSlimPillStyle(ink: ink, fill: fill)) }
}

/// Cards lift 2 pt while the pointer is over them (motion pass 2: "hover lifts cards 2 pt"); no shadow, since elevation
/// is surface tone (ADR-012). Motion → Off: still.
private struct MekaHoverLift: ViewModifier {
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @State private var hovering = false

    func body(content: Content) -> some View {
        content
            .offset(y: -MotionMath.hoverLift(hovering: hovering, reduced: reduceMotion))
            .onHover { h in withAnimation(MekaMotion.appear(reduced: reduceMotion)) { hovering = h } }
    }
}

extension View {
    /// Lifts this card 2 pt under the pointer (see `MekaHoverLift`).
    func mekaHoverLift() -> some View { modifier(MekaHoverLift()) }
}

/// Haptics named for what happened (catalogue: light on complete, medium on approve). Trackpad only; silent otherwise.
enum MekaHaptics {
    static func light() { NSHapticFeedbackManager.defaultPerformer.perform(.alignment, performanceTime: .now) }
    static func medium() { NSHapticFeedbackManager.defaultPerformer.perform(.levelChange, performanceTime: .now) }
    static func tick() { NSHapticFeedbackManager.defaultPerformer.perform(.generic, performanceTime: .now) }
}

/// The brass sync ring (motion pass 2, slice 3; catalogue: Sync): beside Today's links while a sync you asked for
/// runs (⌘R, the View menu or the command bar), turning once per `syncSpinPeriod`. Motion → Off: a still ring.
struct SyncRingView: View {
    let palette: MekaPalette
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @State private var began = Date()

    var body: some View {
        TimelineView(.animation(minimumInterval: nil, paused: reduceMotion)) { context in
            Circle()
                .trim(from: 0, to: MotionMath.ringSweepDegrees(progress: 1) / 360)
                .stroke(palette.accent, style: StrokeStyle(lineWidth: 2, lineCap: .round))
                .rotationEffect(.degrees(-90 + MotionMath.ringSpinDegrees(
                    elapsed: context.date.timeIntervalSince(began), reduced: reduceMotion)))
        }
        .frame(width: 13, height: 13)
        .onAppear { began = Date() }
        .accessibilityElement()
        .accessibilityLabel("Syncing")
    }
}

/// The completion check (motion pass 2, slice 4; catalogue "Complete a task"), drawn like the Fold's `CheckRing`: a
/// quiet outline at rest; once `began` is set the accent ring sweeps round from the top, the inside floods with the
/// accent as it closes and the check strokes in, over `checkDraw`. Motion → Off: shown done at once.
struct CheckRingView: View {
    let palette: MekaPalette
    /// When the draw started; nil = at rest.
    let began: Date?
    /// Shown done and still (a tick that stays ticked once its draw is over), whatever `began` says.
    var done: Bool = false
    /// False draws it in the strong ink, for a choice beside a page's one gold thing (week 8, A15).
    var gold: Bool = true
    @Environment(\.mekaReduceMotion) private var reduceMotion

    var body: some View {
        let ink = gold ? palette.accent : palette.textPrimary
        let onInk = gold ? palette.onAccent : palette.background
        TimelineView(.animation(minimumInterval: nil, paused: done || began == nil || reduceMotion)) { context in
            let f = fraction(at: context.date)
            ZStack {
                Circle().strokeBorder(palette.textTertiary, lineWidth: 1.5)
                Circle()
                    .trim(from: 0, to: MotionMath.checkRingDegrees(f) / 360)
                    .stroke(ink, style: StrokeStyle(lineWidth: 1.5, lineCap: .round))
                    .rotationEffect(.degrees(-90))
                    .padding(0.75)
                Circle().fill(ink.opacity(MotionMath.checkFill(f)))
                CheckMark()
                    .trim(from: 0, to: MotionMath.checkStroke(f))
                    .stroke(onInk, style: StrokeStyle(lineWidth: 1.8, lineCap: .round, lineJoin: .round))
            }
        }
    }

    private func fraction(at now: Date) -> Double {
        if done { return 1 }
        guard let began else { return 0 }
        let total = MotionMath.checkDraw(reduced: reduceMotion)
        if total <= 0 { return 1 }
        return min(max(now.timeIntervalSince(began) / total, 0), 1)
    }
}

/// A tick that stays ticked (motion pass 2, slice 6; catalogue "Habit tick", "Repeat and steps", "Gym"), like the
/// Fold's `TickRing`: the same ring-and-check draw as completing a task, played when `done` turns true while it is on
/// screen (`MotionMath.tickDraw`), and the circle pops with a spring (0.9 → 1). Already done when it appears: shown
/// done at once. Unticked: back to the outline at once. Motion → Off: no draw, no pop. Once the draw lands the ring's
/// timeline pauses, so a ticked habit costs nothing while it sits there.
struct TickRingView: View {
    let done: Bool
    let palette: MekaPalette
    /// False draws it in the strong ink (Week ahead's goals; week 8, A15).
    var gold: Bool = true
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @State private var seen: Bool?
    @State private var began: Date?
    @State private var drawing = 0

    var body: some View {
        CheckRingView(palette: palette, began: began, done: done && began == nil, gold: gold)
            .scaleEffect(done || reduceMotion ? 1 : 0.9)
            .animation(reduceMotion ? nil : .spring(response: 0.28, dampingFraction: 0.5), value: done)
            .onAppear { seen = done }
            .onChange(of: done) { _, now in
                let step = MotionMath.tickDraw(wasDone: seen, done: now, reduced: reduceMotion)
                seen = now
                drawing += 1
                guard step == .draw else { began = nil; return }
                began = Date()
                let mine = drawing
                let wait = Int(MotionMath.checkDraw(reduced: false) * 1000) + 50
                Task { @MainActor in
                    try? await Task.sleep(for: .milliseconds(wait))
                    if drawing == mine { began = nil }
                }
            }
    }
}

/// The check's two strokes, short leg first (the same points as the Fold's).
private struct CheckMark: Shape {
    nonisolated func path(in rect: CGRect) -> Path {
        var p = Path()
        p.move(to: CGPoint(x: rect.minX + rect.width * 0.30, y: rect.minY + rect.height * 0.52))
        p.addLine(to: CGPoint(x: rect.minX + rect.width * 0.44, y: rect.minY + rect.height * 0.66))
        p.addLine(to: CGPoint(x: rect.minX + rect.width * 0.71, y: rect.minY + rect.height * 0.38))
        return p
    }
}

/// The breathing ring beside an empty state (motion pass 2, slice 5; catalogue "Empty states"), like the Fold's
/// `BreathingRing`: MEKA's brass ring with a soft glow, slowly breathing in and out (`MotionMath.breath`), so
/// "You're clear." feels at rest rather than blank. Motion → Off: held still. Decorative: hidden from VoiceOver.
/// `check` draws the completion check inside, so an empty Needs you reads as "all done" rather than an empty circle
/// that looks like an unticked task (Fold review 2026-10-08, item 7).
struct BreathingRingView: View {
    let palette: MekaPalette
    var size: CGFloat = 26
    var check: Bool = false
    /// Another ink for the ring (Today's "You're clear." ring is the strong ink, week 10 A9 slice 6); nil: the brass.
    var tint: Color? = nil
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @State private var began = Date()

    private var ink: Color { tint ?? palette.accent }

    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 30, paused: reduceMotion)) { context in
            let b = MotionMath.breath(elapsed: context.date.timeIntervalSince(began), reduced: reduceMotion)
            let glow = MotionMath.breathGlow(b)
            ZStack {
                Circle().fill(ink.opacity(0.18 * glow))
                Circle().strokeBorder(ink.opacity(0.55 + 0.45 * glow), lineWidth: 1.5)
                if check {
                    CheckMark()
                        .stroke(ink.opacity(0.7 + 0.3 * glow),
                                style: StrokeStyle(lineWidth: 1.75, lineCap: .round, lineJoin: .round))
                }
            }
            .scaleEffect(MotionMath.breathScale(b))
        }
        .frame(width: size, height: size)
        .onAppear { began = Date() }
        .accessibilityHidden(true)
    }
}
