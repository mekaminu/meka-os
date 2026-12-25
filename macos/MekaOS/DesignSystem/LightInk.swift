@preconcurrency import MekaKit
import SwiftUI

/// Walk-through 2026-11-08, A31 (Light contrast): the quiet inks that read in Dark but fade on Light's off-white page.
/// Dark keeps its approved look; Light gets the next ink up (the Fold's `LightInk`, measured in LightInkTest).
extension MekaPalette {
    /// Small grey words (a caption's "34%"): tertiary is 3.9:1 on Light's page, under the 4.5:1 small text needs.
    func smallInk(dark: Bool) -> Color { dark ? textTertiary : textSecondary }
    /// A thin bar's empty track: surfaceRaised is 1.1:1 on Light's page, so Light uses the `track` token.
    func barTrack(dark: Bool) -> Color { dark ? surfaceRaised : track }
    /// Walk-through 2026-12-06, A14: a day not ticked (a habit's week dot) in the empty-track ink, seen in Light.
    func emptyMark(dark: Bool) -> Color { barTrack(dark: dark) }
    /// Walk-through 2026-12-13, A11: a dot that small (6 to 10 pt) was still faint in the track ink, so in Light it is
    /// half way to the tertiary ink (about 2.6:1). Week 9 A15 (g06 6, core FaintMarks): in Dark it was the raised surface,
    /// 1.1:1 on its card; it is now the track token 0.55 of the way to the tertiary ink (the Fold's `LightInk.emptyDot`).
    func emptyDot(dark: Bool) -> Color {
        track.mix(with: textTertiary, by: Double(FaintMarks.shared.emptyDotToward(dark: dark)), in: .device)
    }
    /// Week 9 A15 (g06 6, core FaintMarks): an empty ring's track: Light the `track` token; Dark the track token a quarter
    /// of the way to the tertiary ink (1.1 to 1.3:1 on Dark's cards before, so an empty ring had no shape).
    func ringTrack(dark: Bool) -> Color {
        track.mix(with: textTertiary, by: Double(FaintMarks.shared.ringTrackToward(dark: dark)), in: .device)
    }
    /// Week 9 A15 (g16 16, core FaintMarks): Activity's "Why: …" line in the second grey, never the faint third.
    var activityWhyInk: Color { FaintMarks.shared.ACTIVITY_WHY_IS_TERTIARY ? textTertiary : textSecondary }
    /// A tile or card filled with a surface on Light's near-same page (1.1:1) gets a 1 pt edge in the `track` ink;
    /// none in Dark.
    func pillEdge(dark: Bool) -> Color? { dark ? nil : track }
    /// Week 9 A15 (g09 11): a Today card's fill (core TodayCardFill): every card one white in Light; Up next and the
    /// cards under it step up to the raised surface in Dark.
    func todayCardFill(_ card: TodayCard, dark: Bool) -> Color {
        TodayCardFill.shared.fill(card: card, dark: dark) == .raised ? surfaceRaised : surface
    }
}

/// Walk-through 2026-11-15, A21 part 2: a card on Light's near-same sheet gets a 1 pt edge in the track ink (the Fold's
/// `Modifier.lightCardEdge`); none in Dark.
struct LightCardEdge: ViewModifier {
    let palette: MekaPalette
    var radius: CGFloat = MekaRadius.m
    @Environment(\.colorScheme) private var scheme

    func body(content: Content) -> some View {
        content.overlay {
            if let edge = palette.pillEdge(dark: scheme == .dark) {
                RoundedRectangle(cornerRadius: radius).strokeBorder(edge, lineWidth: 1)
            }
        }
    }
}

extension View {
    func lightCardEdge(_ palette: MekaPalette, radius: CGFloat = MekaRadius.m) -> some View {
        modifier(LightCardEdge(palette: palette, radius: radius))
    }
}
