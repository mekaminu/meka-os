@preconcurrency import MekaKit
import SwiftUI

/// Today's watch face (Fold review 2026-10-09 07:26, item 2), the Mac twin of the Fold's `WatchFaceDial`: a 12-hour
/// face in the header — the brass rim with 12 markers (no numerals; 12, 3, 6 and 9 heavier), the next 12 hours of
/// events as arcs on the rim (work a faint band, the gym, Barça and training wider, the one on now glowing), gold
/// tapered hour and minute hands and a thin glowing sweeping second hand (`WatchFaceLook`). The opening draws it in like
/// the Day ring did (the rim round from 12, the markers behind it, the arcs one after another, the hands sweeping from
/// 12 to the time); then it lives (the rim breathes, the hour's shimmer runs, the second hand sweeps). A click opens
/// the full 24-hour Day ring as a sheet. VoiceOver reads one line.
///
/// Calm Today, slice 2: today's habits sit on the face as small dots just inside the markers, centred on 6 o'clock
/// (`HabitDotRules`), hollow until done; a click on a dot ticks it (`onTick`; the fill floods in and the dot pops on
/// the complete spring, unticking empties it at once), anywhere else opens the day. VoiceOver gets one action per habit.
///
/// Goals, properly, slice 7: this week's goals as arcs on the face's outermost ring, just outside the rim
/// (`GoalWeekRules`): one segment each round from 12, a faint track filled by the goal's progress — the full accent while
/// it's moving this week, quieter until it does — drawing in behind the rim on the opening.
struct WatchFaceView: View {
    let face: WatchFace
    let play: DayRingPlayback
    let played: () -> Void
    let palette: MekaPalette
    var size: CGFloat = 150
    var onOpen: (() -> Void)? = nil
    var dots: [HabitDot] = []
    var onTick: ((HabitDot) -> Void)? = nil
    /// Done for the day: the day is shut down, so the face rests (no second hand or breath; redrawn each minute).
    var night: Bool = false
    /// This week's goals for the outer ring; nil or none, no ring.
    var week: WeekGoals? = nil
    @Environment(\.mekaExpressiveMotion) private var expressive
    @State private var began = Date()

    var body: some View {
        let total = MotionMath.dayRingTotal(arcs: face.arcs.count, play: play, expressive: expressive)
        TimelineView(.animation(minimumInterval: 1.0 / 60, paused: play == .still)) { context in
            let elapsed = play == .still ? total : context.date.timeIntervalSince(began)
            let landed = play == .still || elapsed >= total
            dial(elapsed: elapsed, landed: landed)
                .overlay(dotsLayer(mark: MotionMath.dayRingMark(elapsed: elapsed, play: play, expressive: expressive)))
                .overlay(WatchFaceLiveLayer(face: face, landed: landed,
                                            needle: MotionMath.dayRingNeedle(elapsed: elapsed, play: play, expressive: expressive),
                                            palette: palette, size: size, night: night))
        }
        .frame(width: size, height: size)
        .contentShape(Circle())
        .onTapGesture(coordinateSpace: .local) { location in
            // A click near a habit's dot ticks it; anywhere else opens the whole day.
            if let onTick, let dot = HabitDotRules.shared.hit(dots: dots, xDp: Float(location.x - size / 2),
                                                               yDp: Float(location.y - size / 2), sizeDp: Int32(size)) {
                onTick(dot)
                return
            }
            guard let onOpen else { return }
            MekaHaptics.tick()
            onOpen()
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(face.spokenLine + HabitDotRules.shared.spokenLine(dots: dots) + ((week?.spoken).map { $0.isEmpty ? "" : " " + $0 } ?? ""))
        .accessibilityAddTraits(onOpen == nil ? [] : .isButton)
        .accessibilityActions {
            if let onTick {
                ForEach(dots, id: \.id) { dot in
                    Button(dot.tickLabel) { onTick(dot) }
                }
            }
        }
        .onAppear { began = Date() }
        .task(id: play) {
            guard play != .still else { return }
            began = Date()
            try? await Task.sleep(for: .seconds(total))
            played()
        }
    }

    /// Today's habits as dots inside the markers at the foot of the dial, coming up as the drawing rim passes them.
    private func dotsLayer(mark: Double) -> some View {
        let rules = HabitDotRules.shared
        let sizeDp = Int32(size)
        return ZStack {
            ForEach(dots, id: \.id) { dot in
                let place = rules.place(dot: dot, sizeDp: sizeDp)
                HabitDotView(done: dot.done, behind: dot.behind, diameter: CGFloat(place.radiusDp * 2), palette: palette)
                    .opacity(Double(rules.shown(mark: Float(mark), degrees: dot.degrees)))
                    .position(x: size / 2 + CGFloat(place.xDp), y: size / 2 + CGFloat(place.yDp))
            }
        }
        .frame(width: size, height: size)
        .allowsHitTesting(false)
    }

    private func dial(elapsed: Double, landed: Bool) -> some View {
        let mark = MotionMath.dayRingMark(elapsed: elapsed, play: play, expressive: expressive)
        let rules = WatchFaceRules.shared
        let sizeDp = Int32(size)
        let rim = CGFloat(rules.rimStrokeDp(sizeDp: sizeDp))
        let radius = CGFloat(rules.rimRadiusDp(sizeDp: sizeDp))
        let markers = rules.markers().map { (Double($0.degrees), $0.major) }
        let work = face.work.map { (Double($0.startDegrees), Double($0.sweepDegrees), $0.current) }
        let arcs = face.arcs.map { (Double($0.startDegrees), Double($0.sweepDegrees), $0.highlighted, $0.kind == .task) }
        let grows = arcs.indices.map { MotionMath.dayRingArc(elapsed: elapsed, index: $0, play: play, expressive: expressive) }
        let shows = markers.indices.map { MotionMath.dayRingHour(mark: mark, hour: $0 * 2, play: play) }
        let look = WatchFaceLook.shared
        let hairRadius = CGFloat(look.hairlineRadiusDp(sizeDp: sizeDp))
        let hairWidth = CGFloat(look.hairlineDp(sizeDp: sizeDp))
        let bezelRadius = CGFloat(look.bezelRadiusDp(sizeDp: sizeDp))
        let bezelWidth = CGFloat(look.bezelDp(sizeDp: sizeDp))
        let arcStroke = CGFloat(look.arcStrokeDp(sizeDp: sizeDp))
        let goalRules = GoalWeekRules.shared
        let goalRadius = CGFloat(goalRules.ringRadiusDp(sizeDp: sizeDp))
        // (start, track sweep shown, fill shown, fill alpha) for each of the week's goals.
        let goalArcs: [(Double, Double, Double, Double)] = (week?.arcs ?? []).map { arc in
            let shown = Double(goalRules.shown(mark: Float(mark), arc: arc))
            let track = Double(arc.sweepDegrees) * shown
            return (Double(arc.startDegrees), track, min(Double(arc.fillDegrees), track), Double(goalRules.fillAlpha(arc: arc)))
        }
        return Canvas { ctx, canvasSize in
            let c = CGPoint(x: canvasSize.width / 2, y: canvasSize.height / 2)
            func point(_ degrees: Double, _ r: CGFloat) -> CGPoint {
                let a = (degrees - 90) * .pi / 180
                return CGPoint(x: c.x + cos(a) * r, y: c.y + sin(a) * r)
            }
            func arcPath(from: Double, sweep: Double, r: CGFloat? = nil) -> Path {
                var p = Path()
                p.addArc(center: c, radius: r ?? radius, startAngle: .degrees(from - 90), endAngle: .degrees(from - 90 + sweep), clockwise: false)
                return p
            }
            // Watch face item (2026-10-12 18:04): the arcs keep a faint track of their own inside the bezel, and a fine
            // darker hairline sits just inside the bezel for depth; both draw themselves round from 12, as does the thin
            // bezel on the opening (once landed the live layer breathes it).
            if mark > 0 {
                ctx.stroke(arcPath(from: 0, sweep: 360 * mark), with: .color(palette.accent.opacity(Double(look.ARC_TRACK_ALPHA))),
                           lineWidth: CGFloat(look.ARC_TRACK_DP))
                ctx.stroke(arcPath(from: 0, sweep: 360 * mark, r: hairRadius), with: .color(palette.accent.opacity(Double(look.HAIRLINE_ALPHA))),
                           lineWidth: hairWidth)
                if !landed {
                    ctx.stroke(arcPath(from: 0, sweep: 360 * mark, r: bezelRadius),
                               with: .color(palette.accent.opacity(Double(look.BEZEL_DRAW_ALPHA))), lineWidth: bezelWidth)
                }
            }
            // The 12 markers just inside the rim, fading in behind the drawing rim.
            for (i, m) in markers.enumerated() where shows[i] > 0 {
                let outer = radius - rim / 2 - 2
                let inner = outer - radius * CGFloat(m.1 ? rules.MAJOR_MARKER_LENGTH : rules.MINOR_MARKER_LENGTH)
                var tick = Path()
                tick.move(to: point(m.0, inner))
                tick.addLine(to: point(m.0, outer))
                ctx.stroke(tick, with: .color(palette.accent.opacity(Double(rules.MARKER_ALPHA) * shows[i])),
                           style: StrokeStyle(lineWidth: CGFloat(m.1 ? rules.MAJOR_MARKER_DP : rules.MINOR_MARKER_DP), lineCap: .round))
            }
            // Work in the next 12 hours and the arcs on their own track, no heavier than the bezel (Meka 12:13: the thick
            // sweep made the rim read as the old one): work fainter underneath, events and tasks over it.
            for band in work {
                ctx.stroke(arcPath(from: band.0, sweep: band.1), with: .color(palette.accent.opacity(Double(look.WORK_ALPHA) * mark)),
                           style: StrokeStyle(lineWidth: arcStroke, lineCap: .butt))
            }
            // The next 12 hours' arcs, growing clockwise one after another.
            for (i, arc) in arcs.enumerated() where grows[i] > 0 {
                let alpha = Double(arc.3 ? rules.TASK_ARC_ALPHA : rules.EVENT_ARC_ALPHA)
                ctx.stroke(arcPath(from: arc.0, sweep: arc.1 * grows[i]), with: .color(palette.accent.opacity(alpha)),
                           style: StrokeStyle(lineWidth: arcStroke, lineCap: .butt))
            }
            // This week's goals: arcs on the outermost ring, a faint track each, filled by progress as the rim passes.
            let goalStroke = StrokeStyle(lineWidth: CGFloat(goalRules.RING_DP), lineCap: .round)
            func goalPath(from: Double, sweep: Double) -> Path {
                var p = Path()
                p.addArc(center: c, radius: goalRadius, startAngle: .degrees(from - 90), endAngle: .degrees(from - 90 + sweep), clockwise: false)
                return p
            }
            for g in goalArcs where g.1 > 0 {
                ctx.stroke(goalPath(from: g.0, sweep: g.1), with: .color(palette.accent.opacity(Double(goalRules.TRACK_ALPHA))), style: goalStroke)
                if g.2 > 0 {
                    ctx.stroke(goalPath(from: g.0, sweep: g.2), with: .color(palette.accent.opacity(g.3)), style: goalStroke)
                }
            }
        }
        .frame(width: size, height: size)
    }
}

/// The watch face's living layer, the Mac twin of the Fold's `WatchFaceLiveLayer`: the hour and minute hands (always —
/// a watch shows the time even with Motion → Off), and once the opening has landed the breathing rim with its soft
/// glow, the hour's shimmer, the glow on what's on now and the thin glowing second hand (the bezel and hand from
/// `WatchFaceLook`, the breath and shimmer from `DayRingLive`). 60 fps only while sweeping; Low Power Mode and Motion → Off redraw once a
/// minute with no second hand or breath.
struct WatchFaceLiveLayer: View {
    let face: WatchFace
    let landed: Bool
    let needle: Double
    let palette: MekaPalette
    let size: CGFloat
    var night: Bool = false
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @Environment(\.colorScheme) private var scheme
    @State private var landedAt: Date? = nil

    private var sweeping: Bool {
        landed && WatchFaceRules.shared.liveMode(reduced: reduceMotion, powerSave: ProcessInfo.processInfo.isLowPowerModeEnabled,
                                                 bedside: false, quiet: false, night: night) == .sweep
    }

    var body: some View {
        Group {
            if sweeping || !landed {
                TimelineView(.animation(minimumInterval: 1.0 / 60)) { context in layer(now: context.date) }
            } else {
                TimelineView(.everyMinute) { context in layer(now: context.date) }
            }
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
        .onAppear { if landed { landedAt = Date() } }
        .onChange(of: landed) { _, now in landedAt = now ? Date() : nil }
    }

    private func layer(now: Date) -> some View {
        let live = DayRingLive.shared
        let look = WatchFaceLook.shared
        let rules = WatchFaceRules.shared
        let ms = Int64((now.timeIntervalSince1970 * 1000).rounded(.down))
        let offsetMs = Int64(TimeZone.current.secondsFromGMT(for: now)) * 1000
        let sweeping = self.sweeping
        let landed = self.landed
        let sinceLanded = Int64(now.timeIntervalSince(landedAt ?? now) * 1000)
        let fadeIn = sweeping ? Double(live.handFade(sinceLandedMs: sinceLanded)) : 1
        let glow = sweeping ? Double(live.glow(epochMs: ms)) : 0.8
        let shimmer = sweeping ? live.shimmer(epochMs: ms, offsetMs: offsetMs)?.doubleValue : nil
        let hands = rules.handsAt(epochMs: ms, offsetMs: offsetMs)
        let hour = Double(hands.hourDegrees) * needle
        let minute = Double(hands.minuteDegrees) * needle
        let second = Double(hands.secondDegrees)
        let onNow = face.arcs.filter { $0.current }.map { (Double($0.startDegrees), Double($0.sweepDegrees)) }
        let accent = palette.accent
        let background = palette.background
        let sizeDp = Int32(size)
        let radius = CGFloat(rules.rimRadiusDp(sizeDp: sizeDp))
        let scale = min(max(size / 150, 0.7), 2)
        let nowGlowWidth = CGFloat(look.arcStrokeDp(sizeDp: sizeDp) + look.NOW_GLOW_EXTRA_DP)
        let nowGlowAlpha = Double(look.NOW_GLOW_ALPHA)
        let bezelRadius = CGFloat(look.bezelRadiusDp(sizeDp: sizeDp))
        let bezelWidth = CGFloat(look.bezelDp(sizeDp: sizeDp))
        let blurOffsets = (0..<Int(look.BLUR_LAYERS)).map { CGFloat(look.blurOffsetDp(i: Int32($0), sizeDp: sizeDp)) }
        let blurAlphas = (0..<Int(look.BLUR_LAYERS)).map { Double(look.blurAlpha(i: Int32($0), glow: Float(glow))) }
        let blurWidth = CGFloat(look.blurStrokeDp(sizeDp: sizeDp))
        let needleWidth = CGFloat(look.needleDp(sizeDp: sizeDp))
        let needleReach = CGFloat(look.needleReachDp(sizeDp: sizeDp))
        let needleTail = CGFloat(look.needleTailDp(sizeDp: sizeDp))
        let halo = look.halo(sizeDp: sizeDp).map { (CGFloat($0.widthDp), Double($0.alpha), CGFloat($0.blurDp)) }
        // The needle in the bright brass in Dark (Meka 12:13), the theme's accent in Light.
        let argb = look.NEEDLE_DARK_ARGB
        let bright = Color(red: Double((argb >> 16) & 0xFF) / 255, green: Double((argb >> 8) & 0xFF) / 255,
                           blue: Double(argb & 0xFF) / 255)
        let needleColor = scheme == .dark ? bright : accent
        let cap = CGFloat(look.capDp(sizeDp: sizeDp))
        let bezelAlpha = Double(look.bezelAlpha(glow: Float(glow), shown: Float(sweeping ? fadeIn : 1)))
        // The canvas reaches past the face by the bezel's glow (negative padding below) so it isn't clipped.
        let bleed = CGFloat(look.bleedDp(sizeDp: sizeDp)) + 2
        return Canvas { ctx, canvasSize in
            let c = CGPoint(x: canvasSize.width / 2, y: canvasSize.height / 2)
            func point(_ degrees: Double, _ r: CGFloat) -> CGPoint {
                let a = (degrees - 90) * .pi / 180
                return CGPoint(x: c.x + cos(a) * r, y: c.y + sin(a) * r)
            }
            func arc(_ r: CGFloat, from: Double, sweep: Double) -> Path {
                var p = Path()
                p.addArc(center: c, radius: r, startAngle: .degrees(from - 90), endAngle: .degrees(from - 90 + sweep), clockwise: false)
                return p
            }
            /// A tapered hand from the hub out to `length`, with a short counterweight behind the hub.
            func hand(_ degrees: Double, length: CGFloat, base: CGFloat, tip: CGFloat) -> Path {
                let a = (degrees - 90) * .pi / 180
                let d = CGPoint(x: cos(a), y: sin(a))
                let n = CGPoint(x: -d.y, y: d.x)
                let back = radius * CGFloat(rules.TAIL_LENGTH)
                func p(_ along: CGFloat, _ across: CGFloat) -> CGPoint {
                    CGPoint(x: c.x + d.x * along + n.x * across, y: c.y + d.y * along + n.y * across)
                }
                var path = Path()
                path.move(to: p(-back, base / 2.6))
                path.addLine(to: p(0, base / 2))
                path.addLine(to: p(length, tip / 2))
                path.addLine(to: p(length + tip / 2, 0))
                path.addLine(to: p(length, -tip / 2))
                path.addLine(to: p(0, -base / 2))
                path.addLine(to: p(-back, -base / 2.6))
                path.closeSubpath()
                return path
            }
            if landed {
                let shown = sweeping ? fadeIn : 1
                let edge = bezelRadius
                // The thin brass bezel (Meka 12:13: a crisp 1.2–1.5 pt line all the way round at 0.9), with a soft glow
                // reaching 6 pt out that breathes with the face; the glow blends in as the second hand fades in.
                for i in blurOffsets.indices {
                    ctx.stroke(arc(edge + blurOffsets[i], from: 0, sweep: 360), with: .color(accent.opacity(blurAlphas[i] * shown)),
                               lineWidth: blurWidth)
                }
                ctx.stroke(arc(edge, from: 0, sweep: 360), with: .color(accent.opacity(bezelAlpha)), lineWidth: bezelWidth)
                // What's on now glows faintly with the rim's breath.
                for (from, sweep) in onNow {
                    ctx.stroke(arc(radius, from: from, sweep: sweep), with: .color(accent.opacity(nowGlowAlpha * glow * shown)),
                               style: StrokeStyle(lineWidth: nowGlowWidth, lineCap: .round))
                }
                // The hour's shimmer: a band of light running once round the rim.
                if let s = shimmer {
                    let head = 360 * s
                    let fade = min(max((1 - s) * 4, 0), 1)
                    let parts = 10
                    let step = Double(live.SHIMMER_BAND_DEGREES) / Double(parts)
                    for j in 0..<parts {
                        let f = 1 - Double(j) / Double(parts)
                        ctx.stroke(arc(edge, from: head - step * Double(j + 1), sweep: step),
                                   with: .color(accent.opacity(f * f * 0.8 * fade)), lineWidth: bezelWidth * 1.4)
                    }
                }
            }
            // The hour and minute hands: gold, tapered, sweeping round from 12 to the time as the face draws in.
            ctx.fill(hand(minute, length: radius * CGFloat(rules.MINUTE_HAND_LENGTH),
                          base: CGFloat(rules.MINUTE_HAND_BASE_DP) * scale, tip: CGFloat(rules.MINUTE_HAND_TIP_DP) * scale),
                     with: .color(accent))
            ctx.fill(hand(hour, length: radius * CGFloat(rules.HOUR_HAND_LENGTH),
                          base: CGFloat(rules.HOUR_HAND_BASE_DP) * scale, tip: CGFloat(rules.HOUR_HAND_TIP_DP) * scale),
                     with: .color(accent))
            if sweeping {
                // The second hand (Meka 07:01 and 12:13): a thin needle in the bright brass from a counterweight right
                // through the centre to just inside the bezel, sweeping smoothly, with a visible blurred glow under it.
                var line = Path()
                line.move(to: point(second, -needleTail))
                line.addLine(to: point(second, needleReach))
                for (width, alpha, blur) in halo {
                    ctx.drawLayer { glowCtx in
                        glowCtx.addFilter(.blur(radius: blur))
                        glowCtx.stroke(line, with: .color(needleColor.opacity(alpha * fadeIn)),
                                       style: StrokeStyle(lineWidth: width, lineCap: .round))
                    }
                }
                ctx.stroke(line, with: .color(needleColor.opacity(fadeIn)), style: StrokeStyle(lineWidth: needleWidth, lineCap: .round))
            }
            // The small cap over all three hands.
            if needle > 0 {
                ctx.fill(Path(ellipseIn: CGRect(x: c.x - cap, y: c.y - cap, width: cap * 2, height: cap * 2)), with: .color(accent))
                let pin = cap * 0.4
                ctx.fill(Path(ellipseIn: CGRect(x: c.x - pin, y: c.y - pin, width: pin * 2, height: pin * 2)), with: .color(background))
            }
        }
        .padding(-bleed)
    }
}

/// The full 24-hour Day ring as a sheet (Fold review 2026-10-09 07:26, item 2: clicking the watch face), the Mac twin
/// of the Fold's `DayRingSheet`: the existing ring, enlarged, with its centre line, live tiles and clickable arcs; it
/// draws itself in quickly as the sheet appears.
struct DayRingSheet: View {
    let ring: DayRing
    let tiles: [DayTile]
    let palette: MekaPalette
    let onOpenArc: (DayArc) -> Void
    let onClose: () -> Void
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @State private var play: DayRingPlayback = .quick

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.m) {
            HStack {
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text("Your whole day").font(MekaType.greeting).foregroundStyle(palette.textPrimary)
                    Text("Midnight at the top · click an arc to open it").font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                }
                Spacer()
                Button("Close", action: onClose)
                    .buttonStyle(MekaPressStyle())
                    .font(MekaType.itemMeta)
                    // Week 8, A15: the ring is the sheet's gold; the way back is in the strong ink.
                    .foregroundStyle(BedsideGold.shared.SHEET_BACK_IS_GOLD ? palette.accent : palette.textPrimary)
                    .keyboardShortcut(.cancelAction)
            }
            DayRingView(ring: ring, play: play, played: { play = .still }, palette: palette, size: 320, tiles: tiles, onOpenArc: onOpenArc)
        }
        .padding(MekaSpace.l)
        .frame(minWidth: 460)
        .background(palette.background)
        .onAppear { if reduceMotion { play = .still } }
    }
}

/// One habit's dot on the watch face (Calm Today, slice 2): a ring (the full accent when behind for the week, else
/// quieter), filled with the accent once done. Ticking floods the fill in and pops the dot on the complete spring;
/// unticking empties it at once; already done shows full. Reduced motion: at once.
struct HabitDotView: View {
    let done: Bool
    let behind: Bool
    let diameter: CGFloat
    let palette: MekaPalette
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @State private var popping = false

    var body: some View {
        let rules = HabitDotRules.shared
        ZStack {
            Circle()
                .stroke(palette.accent.opacity(behind || done ? 1 : Double(rules.OPEN_ALPHA)), lineWidth: CGFloat(rules.RING_STROKE_DP))
            Circle()
                .fill(palette.accent)
                .scaleEffect(done ? 1 : 0.001)
                .animation(done && !reduceMotion ? MekaMotion.complete(reduced: false) : nil, value: done)
        }
        .frame(width: diameter, height: diameter)
        .scaleEffect(popping ? CGFloat(rules.POP_SCALE) : 1)
        .onChange(of: done) { _, now in
            guard now, !reduceMotion else { return }
            withAnimation(MekaMotion.complete(reduced: false)) { popping = true }
            Task { @MainActor in
                try? await Task.sleep(for: .milliseconds(160))
                withAnimation(MekaMotion.complete(reduced: false)) { popping = false }
            }
        }
    }
}
