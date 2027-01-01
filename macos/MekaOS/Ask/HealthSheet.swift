@preconcurrency import MekaKit
import SwiftUI

/// Ask → More → Health on the Mac (Reliability first, item 3), like the Fold's HealthPane: everything MEKA depends on
/// with a tick or the next step — MEKA's server, each calendar, the feeds, the call assistant, the AI and MEKA's voice
/// (the Fold adds its battery, notification access, instant updates and its build). The rows are the core's
/// `HealthRules`; a fix that needs the phone (battery, notification access, call screening) shows on the Fold only.
///
/// Motion: the sheet scale-fades (system); a shimmer until the first check; rows stagger in; each status dot's colour
/// blends as it changes and the lines cross-fade; a fix presses in with a light haptic. Reduce Motion: cross-fades.
struct HealthSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text("Health").font(MekaType.pageTitle).tracking(MekaType.pageTitleTracking).staggeredAppear(0)
            if let view = model.health {
                Text(LoneWordGlue.shared.kept(line: HealthRules.shared.summaryShown(view: view, checking: model.checkingHealth))).font(MekaType.body)
                    .foregroundStyle(view.critical ? palette.critical : (HealthGold.shared.summaryInk(view: view) ?? .live).color(palette))
                    .contentTransition(.opacity)
                    .animation(MekaMotion.themeBlend(reduced: reduceMotion), value: view.summary)
                    .staggeredAppear(0)
                Text(HealthRules.shared.checkedShown(view: view, checking: model.checkingHealth))
                    .font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    .contentTransition(.opacity)
                ScrollView {
                    VStack(alignment: .leading, spacing: MekaSpace.xs) {
                        // Week 10 A9 slice 6 (g16 1): one gold fix, the first broken row's (else the first shown).
                        let leadFix = HealthGold.shared.leadFixKey(shown: view.rows.filter { HealthSheet.fixHere($0) && $0.fixLabel != nil })
                        ForEach(Array(view.rows.enumerated()), id: \.element.key) { i, row in
                            HealthRowView(row: row, palette: palette, gold: row.key == leadFix, onOpen: row.place.flatMap { opener($0) }) { fix(row) }
                                .staggeredAppear(i + 1)
                        }
                    }
                }
                .frame(maxHeight: 460)
            } else {
                Text("Checking…").font(MekaType.body).foregroundStyle(palette.textSecondary)
                SkeletonRows(count: 6, palette: palette)
            }
            HStack {
                Button("Check again") { Task { await model.refreshHealth() } }
                    .buttonStyle(MekaPressStyle())
                    .disabled(model.checkingHealth)
                Spacer()
                Button("Done") { dismiss() }.keyboardShortcut(.defaultAction)
            }
            .padding(.top, MekaSpace.m)
        }
        .padding(MekaSpace.l)
        .frame(width: 500)
        .background(palette.surface)
        .task { await model.refreshHealth() }
    }

    /// Meka 2026-10-24 13:12: a click on a row opens its screen; nil (nowhere to go here) leaves the row plain.
    private func opener(_ place: HealthPlace) -> (() -> Void)? {
        let open: (() -> Void)?
        switch place {
        case .voice: open = { model.showVoice = true }
        case .calendars: open = { model.showCalendars = true }
        case .mail: open = { model.showMail = true }
        case .money: open = { model.showMoney = true }
        case .aboutYou: open = { model.showAboutYou = true }
        case .work: open = { model.showWork = true }
        case .notifications: open = { model.showNotifications = true }
        case .systemBattery, .systemListener: open = nil
        }
        guard let open else { return nil }
        return {
            MekaHaptics.light()
            dismiss()
            open()
        }
    }

    /// What a row's button does on the Mac. Only the strings cross into the core.
    private func fix(_ row: HealthRow) {
        MekaHaptics.light()
        guard let f = row.fix else { return }
        switch f {
        case .syncNow: Task { await model.syncNow(); await model.refreshHealth() }
        case .reconnect:
            guard let provider = row.provider else { return }
            let editing = row.editing
            Task { await model.connectCalendar(provider, editing: editing) }
        case .calendars: dismiss(); model.showCalendars = true
        case .work: dismiss(); model.showWork = true
        // Notifications never seen, the Mac's half: asks macOS the first time, else opens System Settings.
        case .notificationsOn: model.turnOnNotifications()
        // Obi's face: look at the server's list now, then check again so the face line says what it found.
        case .faceLookAgain: Task { await MacFaceStore.shared.refresh(model, force: true); await model.refreshHealth() }
        case .battery, .notificationAccess, .callRole, .installUpdate, .callerLookups: break
        }
    }

    /// Whether the Mac can do a row's fix (the phone's own settings can't be reached from here).
    static func fixHere(_ row: HealthRow) -> Bool {
        guard let f = row.fix else { return false }
        switch f {
        case .syncNow, .reconnect, .calendars, .work, .notificationsOn, .faceLookAgain: return true
        case .battery, .notificationAccess, .callRole, .installUpdate, .callerLookups: return false
        }
    }
}

private struct HealthRowView: View {
    let row: HealthRow
    let palette: MekaPalette
    /// Whether this row's fix is the page's one gold thing (`HealthGold`); the others are the strong ink.
    var gold: Bool = false
    let onOpen: (() -> Void)?
    let onFix: () -> Void
    @Environment(\.mekaReduceMotion) private var reduceMotion

    private var dot: Color {
        switch row.state {
        case .ok: palette.success
        // Week 10 A9 slice 6: a row that needs a look is amber; gold is the one fix.
        case .warn: palette.calendar3
        case .bad: palette.critical
        case .unknown: palette.textTertiary
        // Off by his choice (the walk-through's A7): neither the working green nor a fault's colour.
        case .off: palette.textTertiary
        }
    }

    private var spoken: String {
        switch row.state {
        case .ok: "working"
        case .warn: "needs a look"
        case .bad: "not working"
        case .unknown: "couldn't check"
        case .off: "off"
        }
    }

    private static let dotSize: CGFloat = 9

    var body: some View {
        HStack(spacing: MekaSpace.xs) {
            // Walk-through 2026-12-20, A10 (g14 11): the dot was centred on the whole row, so a row with a pill or more
            // lines dropped its dot below its title. It sits on the title's line now; the lines are indented past it.
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                HStack(spacing: MekaSpace.xs) {
                    Circle().fill(dot).frame(width: Self.dotSize, height: Self.dotSize)
                        .animation(MekaMotion.themeBlend(reduced: reduceMotion), value: spoken)
                    Text(row.title).font(MekaType.itemMeta).foregroundStyle(palette.textPrimary)
                }
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    // Walk-through 2026-11-22, A22: the line breaks at a dot, never inside a part ("Off / switch it on in Work mode").
                    DotListText(text: row.line, style: .caption, glue: { LoneWordGlue.shared.kept(line: $0) })
                        .foregroundStyle(palette.textSecondary)
                        .contentTransition(.opacity)
                        .animation(MekaMotion.appear(reduced: reduceMotion), value: row.line)
                    if let detail = row.detail {
                        DotListText(text: detail, style: .caption, glue: { LoneWordGlue.shared.kept(line: $0) })
                            .foregroundStyle(palette.textTertiary)
                            .contentTransition(.opacity)
                            .animation(MekaMotion.appear(reduced: reduceMotion), value: detail)
                    }
                }
                .padding(.leading, Self.dotSize + MekaSpace.xs)
            }
            Spacer()
            if HealthSheet.fixHere(row), let label = row.fixLabel {
                Button(label, action: onFix)
                    .buttonStyle(MekaPressStyle())
                    .font(MekaType.itemMeta)
                    .foregroundStyle(gold ? palette.accent : palette.textPrimary)
                    .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                    .background(palette.surfaceRaised, in: Capsule())
            } else if onOpen != nil {
                Image(systemName: "chevron.right").font(MekaType.caption).foregroundStyle(palette.textTertiary)
            }
        }
        .padding(.horizontal, MekaSpace.m)
        .padding(.vertical, MekaSpace.xs)
        .background(palette.background, in: RoundedRectangle(cornerRadius: MekaRadius.m))
        .lightCardEdge(palette)
        .contentShape(RoundedRectangle(cornerRadius: MekaRadius.m))
        .onTapGesture { onOpen?() }
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(row.title), \(spoken). \(row.line)" + (row.detail.map { " \($0)" } ?? ""))
        .accessibilityAddTraits(onOpen != nil ? .isButton : [])
    }
}

