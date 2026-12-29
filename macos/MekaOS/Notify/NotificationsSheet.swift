@preconcurrency import MekaKit
import SwiftUI

/// Notification settings on the Mac (governor v1): what this Mac posts, quiet hours, the two digests and which tier
/// each kind of notice uses. Quiet hours, digests and tiers sync with the Fold; "This Mac" is this Mac's own.
/// Motion: sections stagger in; the quiet-hour times unfold when turned on; the preview lines cross-fade; the ⓘ's words
/// unfold on the expand spring.
/// Found and fixing, week 8, A15 (`NotificationsPageRules`, as the Fold's): the rule the sheet said in four paragraphs is
/// behind the title's ⓘ, and Turn on, while macOS blocks Navilife, is the one gold thing.
struct NotificationsSheet: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    @State private var infoOpen = false
    private var page: NotificationsPageRules { NotificationsPageRules.shared }

    private static let step = 15
    private static let devices: [DeviceAlerts] =
        (0..<Int(NotifyRules.shared.deviceCount)).map { NotifyRules.shared.deviceAt(index: Int32($0)) }
    private static let sources: [NoticeSource] =
        (0..<Int(NotifyRules.shared.sourceCount)).map { NotifyRules.shared.sourceAt(index: Int32($0)) }
    private struct DigestTime: Identifiable { let minute: Int32; var id: Int32 { minute } }
    private static let digests = [
        DigestTime(minute: NotifyRules.shared.MIDDAY),
        DigestTime(minute: NotifyRules.shared.EVENING),
    ]

    private var quietOn: Bool { model.notifySettings?.quiet.enabled ?? true }
    private var quietStart: Int { Int(model.notifySettings?.quiet.startMinute ?? 22 * 60) }
    private var quietEnd: Int { Int(model.notifySettings?.quiet.endMinute ?? 7 * 60) }
    private var quietSummary: String { model.notifySettings?.quiet.summary ?? "" }
    private var quietChoices: NotifyQuietChoiceRules { NotifyQuietChoiceRules.shared }

    /// One On · Off row: its title, then a menu saying what's in force; a pick sends only the choice's name.
    private func choiceRow(_ row: NotifyChoiceRow, _ sheet: NotifyChoiceSheet, pick: @escaping (String) -> Void) -> some View {
        let lit = sheet.choices.first(where: { $0.lit })?.name ?? ""
        return HStack {
            Text(row.title).foregroundStyle(palette.textPrimary)
            Spacer()
            Picker(sheet.title, selection: Binding(get: { lit }, set: { name in if name != lit { pick(name) } })) {
                ForEach(sheet.choices, id: \.name) { c in Text(c.label).tag(c.name) }
            }
            .pickerStyle(.menu)
            .labelsHidden()
            .fixedSize()
            .help(LoneWordGlue.shared.kept(line: sheet.note))
            .accessibilityLabel(row.spoken)
        }
        .font(MekaType.itemMeta)
    }

    /// Why nothing reaches this Mac, and Turn on while macOS blocks Navilife (the page's one gold thing), in one card.
    private func offCard(_ line: String) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(LoneWordGlue.shared.kept(line: line)).font(MekaType.itemMeta)
                .foregroundStyle(page.OFF_IS_RED ? palette.critical : palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
            if !model.notificationsAllowed {
                Button("Turn on") { model.turnOnNotifications() }
                    .buttonStyle(MekaPressStyle())
                    .font(MekaType.itemMeta)
                    .foregroundStyle(page.ALLOW_IS_GOLD ? palette.onAccent : palette.textPrimary)
                    .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                    .background(page.ALLOW_IS_GOLD ? palette.accent : palette.surfaceRaised, in: Capsule())
                    .accessibilityLabel("Turn on notifications")
            }
        }
        .padding(CGFloat(page.CARD_PAD_DP))
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
        .lightCardEdge(palette)
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("notify-off-card")
    }

    private var canTest: Bool {
        NotifyRules.shared.canSendTest(allowed: model.notificationsAllowed, deviceOff: model.macAlerts == .off)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.m) {
            LifePageHeader(title: page.TITLE, info: page.info(settings: model.notifySettings, mac: true), palette: palette,
                           infoOpen: $infoOpen, showsAdd: false) {}
                .staggeredAppear(0)
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                // Walk-through week 6, A17 (g5b 5): the quiet hours' row says their times; up here only "Quiet until 06:45".
                if let quiet = model.notifyPreview.flatMap({ quietChoices.pageLine(preview: $0) }) {
                    Text(LoneWordGlue.shared.kept(line: quiet)).contentTransition(.opacity)
                }
                Text(model.notifyPreview.map { LoneWordGlue.shared.kept(line: $0.digestLine) } ?? " ").contentTransition(.opacity)
            }
            .font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
            .staggeredAppear(0)

            section("THIS MAC", 1)
            // Week 10, A11 (g16 6): while macOS blocks Navilife the card under this label says so once, over Turn on;
            // the menu (which can't matter until notifications are allowed) comes back once they are, or stays for Off.
            if page.alertsRowShown(allowed: model.notificationsAllowed, deviceOff: model.macAlerts == .off) {
            Picker("This Mac", selection: Binding(get: { model.macAlerts }, set: { model.setMacAlerts($0) })) {
                ForEach(Self.devices, id: \.self) { d in Text(NotifyRules.shared.deviceLabel(d: d)).tag(d) }
            }
            // Walk-through week 5, A17: one menu saying what's chosen ("This Mac: Everything"), as the Fold's row and
            // sheet, not a row of three segments.
            .pickerStyle(.menu).fixedSize()
            .staggeredAppear(1)
            .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
            // Notifications never seen, the Mac's half: say plainly when nothing can reach this Mac. Week 9, A11 (g14 3;
            // `NotificationsPageRules.OFF_IN_CARD`, as the Fold's): why is one raised card under This Mac's menu, its
            // line in the card's ink over Turn on, not a loose red sentence under the title.
            if let off = page.offCardLine(allowed: model.notificationsAllowed, deviceOff: model.macAlerts == .off, mac: true) {
                offCard(off)
                    .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
            // Walk-through week 6, A13: Send a test only when a test can arrive (not while macOS blocks Navilife, where
            // Turn on is the one action, nor with this Mac set to Off).
            if canTest {
                HStack(alignment: .firstTextBaseline, spacing: MekaSpace.xs) {
                    Button("Send a test") { model.sendTestNotification() }
                        .disabled(model.notifyTest.map { !$0.done } ?? false)
                    if let test = model.notifyTest {
                        Text(LoneWordGlue.shared.kept(line: test.localLine)).font(MekaType.itemMeta)
                            .foregroundStyle(test.localOk?.boolValue == false ? palette.critical : palette.textSecondary)
                            .contentTransition(.opacity)
                    }
                }
                .staggeredAppear(1)
            }
            if canTest, let hint = model.notifyTest?.hint {
                Text(LoneWordGlue.shared.kept(line: hint)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    .fixedSize(horizontal: false, vertical: true)
                    .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }

            // Week 9, A10 (g14 4): quiet hours share the digests' section, as on the Fold, so no unlabelled band sits on
            // either side of them.
            section(page.TIMING_LABEL.uppercased(), 2)
            // Walk-through week 5, A17: quiet hours' switch is a menu saying what's in force, as the Fold's row and sheet.
            // Week 6, A17: no QUIET HOURS heading over a row whose title says it. The Mac keeps From and Until under the
            // menu (a menu can't hold steppers); the Fold has them in the row's sheet.
            choiceRow(quietChoices.quietRow(enabled: quietOn, summary: quietSummary),
                      quietChoices.quietSheet(enabled: quietOn, digestsOn: model.notifySettings?.digestsOn ?? true)) { name in
                if let on = quietChoices.named(on: quietOn, name: name)?.boolValue {
                    model.setQuietHours(enabled: on, start: quietStart, end: quietEnd)
                }
            }
            .staggeredAppear(2)
            if quietOn {
                VStack(alignment: .leading, spacing: MekaSpace.xs) {
                    stepper("From", value: quietStart) { model.setQuietHours(enabled: true, start: $0, end: quietEnd) }
                    stepper("Until", value: quietEnd) { model.setQuietHours(enabled: true, start: quietStart, end: $0) }
                }
                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }

            ForEach(Self.digests) { d in
                // Walk-through week 5, A17: each digest's switch is an On · Off menu, as the Fold's row and sheet.
                let on = model.notifySettings.map { NotifyRules.shared.hasDigest(settings: $0, minute: d.minute) } ?? true
                choiceRow(quietChoices.digestRow(minute: d.minute, on: on), quietChoices.digestSheet(minute: d.minute, on: on)) { name in
                    if let next = quietChoices.named(on: on, name: name)?.boolValue { model.setDigest(d.minute, on: next) }
                }
            }
            .staggeredAppear(3)

            section("WHAT GOES WHERE", 4)
            VStack(alignment: .leading, spacing: MekaSpace.xs) {
                ForEach(Self.sources, id: \.self) { source in
                    HStack {
                        Text(NotifyRules.shared.sourceLabel(s: source)).foregroundStyle(palette.textPrimary)
                        Spacer()
                        Picker(NotifyRules.shared.sourceLabel(s: source), selection: Binding(
                            get: { model.notifySettings.map { NotifyRules.shared.tierOf(settings: $0, s: source) } ?? NotifyRules.shared.tierChoices(s: source)[0] },
                            set: { model.setNoticeTier(source, $0) }
                        )) {
                            ForEach(NotifyRules.shared.tierChoices(s: source), id: \.self) { t in
                                // Walk-through week 8, A6: Digest reads "App only, digests off" while both digests are off.
                                Text(model.notifySettings.map { NotifyRules.shared.tierLabelFor(settings: $0, t: t) }
                                     ?? NotifyRules.shared.tierLabel(t: t)).tag(t)
                            }
                        }
                        .labelsHidden().fixedSize()
                    }
                    .font(MekaType.itemMeta)
                }
            }
            .staggeredAppear(4)

            HStack {
                Spacer()
                Button("Done") { dismiss() }.keyboardShortcut(.defaultAction)
            }
        }
        .padding(MekaSpace.l)
        .frame(width: 480)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: quietOn)
        .animation(MekaMotion.replan(reduced: reduceMotion), value: model.notifyPreview?.digestLine)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.notifyTest?.localLine)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.notificationsAllowed)
        .task { await model.refreshNotificationsAllowed() }
    }

    private func section(_ title: String, _ index: Int) -> some View {
        Text(title).font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
            .foregroundStyle(palette.textTertiary).padding(.top, MekaSpace.m)
            .staggeredAppear(index)
    }

    private func stepper(_ label: String, value: Int, save: @escaping (Int) -> Void) -> some View {
        Stepper(
            value: Binding(get: { value }, set: { save(($0 + 24 * 60) % (24 * 60)) }),
            in: -Self.step...(24 * 60), step: Self.step
        ) {
            HStack {
                Text(label).foregroundStyle(palette.textSecondary)
                Spacer()
                Text(String(format: "%02d:%02d", value / 60, value % 60)).monospacedDigit().foregroundStyle(palette.textPrimary)
            }
            .font(MekaType.itemMeta)
        }
    }
}
