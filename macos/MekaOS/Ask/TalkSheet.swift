@preconcurrency import MekaKit
import SwiftUI

/// Ask → More → Talk on the Mac (Talk without tapping the mic, slice 1), like the Fold's TalkPane: how to start
/// talking to MEKA without reaching for the mic (⌥Space from any app or while MEKA is in front, or the mic beside Ask's field) and why
/// it stays safe. The words are the core's `TalkStartRules`, shared with the Fold (whose pane adds the side button and
/// the headphones' button).
///
/// "From any app" (the system-wide ⌥Space, on by default): `TalkAnywhereRules.section`, with Turn on / Turn off
/// (kept on this Mac; `GlobalTalkHotKey` registers or lets go of ⌥Space at once, and says when another app holds it).
///
/// "When I open MEKA" (the Mac's slice): `TalkOnOpenRules.section(mac: true)` after "On the Mac", with Turn on / Turn
/// off (kept on this Mac; turning it on asks for the microphone and speech recognition if not yet decided, since an
/// open never asks).
///
/// "Talk over MEKA" (voice barge-in, on by default): `BargeInRules.section(mac: true)` after it, with Turn on / Turn off
/// (kept on this Mac; `MacTalkOver`, read when a conversation starts).
///
/// "Hello, Navilife" slice 3: Say “Hello Navilife” (`HelloWakeRules.section`, off by default; no switch on a Mac without
/// on-device speech) and Welcome back (`WelcomeBackRules.section`, on by default), both kept on this Mac, after When I
/// open Navilife (`WelcomeBackRules.macSetup`). Turning the phrase on asks for the microphone if not yet decided.
///
/// Walk-through week 5, A17: each switch is an On · Off menu under its label (`TalkChoiceRules`), not a Turn on / Turn off
/// pill.
///
/// Motion: the sheet scale-fades (system); sections stagger in; a choice gives a tick haptic and
/// the status line blends to the accent while on (`themeBlend`, the words cross-fade). Reduce Motion: cross-fades.
struct TalkSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    @AppStorage(MacTalkOnOpen.key) private var listenOnOpen = false
    /// "From any app" (`TalkAnywhereRules.DEFAULT_ON`: on until switched off).
    @AppStorage(GlobalTalkHotKey.key) private var anywhere = true
    /// "Talk over MEKA" (`BargeInRules.DEFAULT_ON`: on until switched off).
    @AppStorage(MacTalkOver.key) private var talkOver = true
    /// Say “Hello Navilife” (`HelloWakeRules.DEFAULT_ON`: off until switched on).
    @AppStorage(MacHelloWake.key) private var wake = false
    /// Welcome back (`WelcomeBackRules.DEFAULT_ON`: on until switched off).
    @AppStorage(MacWelcomeBack.key) private var welcome = true
    private let hotKey = GlobalTalkHotKey.shared
    /// Walk-through week 8, A8 (g9b 3): the switch just changed from its menu, by label, and what it was set to; its
    /// section says "Turned off just now" with Undo until the sheet closes.
    @State private var changedLabel: String?
    @State private var changedOn = false

    var body: some View {
        // The core's Mac sheet: On the Mac, From any app, When I open MEKA, Talk over MEKA, Safety.
        let view = WelcomeBackRules.shared.macSetup(
            base: TalkAnywhereRules.shared.macSetup(anywhere: anywhere, taken: hotKey.taken, listenOnOpen: listenOnOpen,
                                                    talkOver: talkOver),
            wake: wake, wakeAvailable: MacHelloWake.available, welcome: welcome)
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(view.title).font(MekaType.upNextTitle).staggeredAppear(0)
            Text(view.intro).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
                .staggeredAppear(0)
            ForEach(Array(view.sections.enumerated()), id: \.offset) { i, s in
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text(s.label.uppercased()).font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
                        .foregroundStyle(palette.textTertiary)
                        .accessibilityAddTraits(.isHeader)
                    // Walk-through week 5, A17: a switch is one menu saying what's chosen (On / Off), as the Fold's
                    // row and sheet, not an open Turn on / Turn off pill.
                    if choices.isSwitch(s: s), let sheet = choices.sheet(label: s.label, on: choices.isOn(s: s), mac: true) {
                        choiceMenu(sheet, s.label) { name in
                            if let on = choices.named(on: choices.isOn(s: s), name: name)?.boolValue {
                                toggle(s.label)
                                changedLabel = s.label
                                changedOn = on
                            }
                        }
                        if changedLabel == s.label {
                            HStack(spacing: MekaSpace.m) {
                                Text(choices.changedLine(on: changedOn)).font(MekaType.caption)
                                    .foregroundStyle(palette.textSecondary)
                                Button(choices.UNDO_LABEL) {
                                    toggle(s.label)
                                    changedLabel = nil
                                }
                                .buttonStyle(.link)
                            }
                            .transition(.opacity)
                        }
                    }
                    Text(LoneWordGlue.shared.kept(line: s.status)).font(MekaType.body).foregroundStyle(palette.textPrimary) // A22: never link gold
                        .fixedSize(horizontal: false, vertical: true)
                        .contentTransition(.opacity)
                        .animation(MekaMotion.themeBlend(reduced: reduceMotion), value: s.lit)
                    ForEach(s.steps, id: \.self) { step in
                        Text(LoneWordGlue.shared.kept(line: step)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
                .padding(.top, MekaSpace.m)
                .staggeredAppear(i + 1)
            }
            HStack {
                Spacer()
                Button("Done") { dismiss() }.keyboardShortcut(.defaultAction)
            }
            .padding(.top, MekaSpace.m)
        }
        .padding(MekaSpace.l)
        .frame(width: 460)
        .background(palette.surface)
    }

    private var choices: TalkChoiceRules { TalkChoiceRules.shared }

    /// One switch's On · Off menu, saying what's chosen; a pick sends only the choice's name (the core says what it sets).
    private func choiceMenu(_ sheet: NotifyChoiceSheet, _ what: String, pick: @escaping (String) -> Void) -> some View {
        let lit = sheet.choices.first(where: { $0.lit })?.name ?? ""
        return Picker(sheet.title, selection: Binding(get: { lit }, set: { name in if name != lit { pick(name) } })) {
            ForEach(sheet.choices, id: \.name) { c in Text(c.label).tag(c.name) }
        }
        .pickerStyle(.menu)
        .labelsHidden()
        .fixedSize()
        .help(LoneWordGlue.shared.kept(line: sheet.note))
        .accessibilityLabel(what)
    }

    /// Flips the switch called [label], as its pill did.
    private func toggle(_ label: String) {
        switch label {
        case TalkOnOpenRules.shared.LABEL: toggleListenOnOpen()
        case TalkAnywhereRules.shared.LABEL: toggleAnywhere()
        case BargeInRules.shared.LABEL: toggleTalkOver()
        case HelloWakeRules.shared.LABEL: toggleWake()
        case WelcomeBackRules.shared.LABEL: toggleWelcome()
        default: break
        }
    }

    private func toggleAnywhere() {
        MekaHaptics.tick()
        withAnimation(MekaMotion.themeBlend(reduced: reduceMotion)) { anywhere.toggle() }
        hotKey.apply()
    }

    private func toggleTalkOver() {
        MekaHaptics.tick()
        withAnimation(MekaMotion.themeBlend(reduced: reduceMotion)) { talkOver.toggle() }
    }

    private func toggleWake() {
        MekaHaptics.tick()
        withAnimation(MekaMotion.themeBlend(reduced: reduceMotion)) { wake.toggle() }
        if wake {
            // The phrase never asks for the microphone itself, so turning it on is the moment to (only if not yet decided).
            Task {
                _ = await TalkController.allowed()
                MacHelloWake.shared.apply()
            }
        } else {
            MacHelloWake.shared.apply()
        }
    }

    private func toggleWelcome() {
        MekaHaptics.tick()
        withAnimation(MekaMotion.themeBlend(reduced: reduceMotion)) { welcome.toggle() }
    }

    private func toggleListenOnOpen() {
        MekaHaptics.tick()
        withAnimation(MekaMotion.themeBlend(reduced: reduceMotion)) { listenOnOpen.toggle() }
        // An open never asks, so turning it on is the moment to (only if not yet decided).
        if listenOnOpen { Task { _ = await TalkController.allowed() } }
    }
}
