@preconcurrency import MekaKit
import AppKit
import SwiftUI

/// Ask → More → Settings → Recovery key on the Mac (Recovery key, slice 3; ADR-005 amendment 2026-10-12), like the
/// Fold's RecoveryKeyPane: whether the household has a key ("Made today on the Fold · …"), and Make: the 24 words in six
/// rows of four, "I've written them down", then three of them typed back from the paper before the key's verifier
/// (never the words) is saved and the old key stops working. While the words or the confirmation are on screen the
/// sheet's window is left out of screenshots and screen sharing (`sharingType = .none`). The draft lives only in this
/// sheet's state: never stored or synced, dropped when the sheet closes, handed to the core once to save.
///
/// Motion: the sheet scale-fades (system); a shimmer until the server answers; the status line cross-fades and blends to
/// amber once a key is used up; Make gives a light haptic and the status cross-fades into the words, which
/// fade in row by row (the stagger); "I've written them down" cross-fades to the three fields; Save gives a light haptic
/// once saved and the words cross-fade back to the status ("Saved · keep the paper somewhere safe"); words that don't
/// match or a problem fade and drop in (amber) with a tick haptic. Reduce Motion: cross-fades, no stagger.
/// Found and fixing, week 8, A15 (`RecoveryKeyPageRules`, as the Fold's): the help is behind the title's ⓘ, the status, its
/// button and a problem are one card, and one thing at a time is gold: Make, "I've written them down", then Save.
struct RecoveryKeySheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    @State private var draft: RecoveryKeyDraft?
    @State private var confirming = false
    @State private var saved = false
    @State private var answers = ["", "", ""]
    @State private var infoOpen = false
    private var page: RecoveryKeyPageRules { RecoveryKeyPageRules.shared }
    /// Amber, as Obi's voice's and Calendars' warnings.
    private var warning: Color { page.WARNING_IS_GOLD ? palette.accent : palette.calendar3 }

    private enum Stage { case status, words, confirm }
    private var stage: Stage { draft == nil ? .status : (confirming ? .confirm : .words) }

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            LifePageHeader(title: page.TITLE, info: page.INFO, palette: palette, infoOpen: $infoOpen, showsAdd: false) {}
                .staggeredAppear(0)
            Group {
                switch stage {
                case .status: status
                case .words: words
                case .confirm: confirm
                }
            }
            .transition(.opacity)
            HStack {
                Spacer()
                Button("Done") { close() }.keyboardShortcut(stage == .status ? KeyboardShortcut.defaultAction : KeyboardShortcut.cancelAction)
            }
            .padding(.top, MekaSpace.m)
        }
        .padding(MekaSpace.l)
        .frame(width: 480)
        .background(palette.surface)
        .background(HiddenFromCapture(hidden: draft != nil))
        .animation(MekaMotion.appear(reduced: reduceMotion), value: stage)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: model.recoveryKey?.pageProblem)
        .task { await model.refreshRecoveryKey() }
        .onDisappear { forget() }
    }

    // MARK: The three stages

    @ViewBuilder private var status: some View {
        if let view = model.recoveryKey {
            let line = saved ? RecoveryKeyRules.shared.SAVED : view.line
            VStack(alignment: .leading, spacing: MekaSpace.xs) {
                Text(LoneWordGlue.shared.kept(line: line)).font(MekaType.body)
                    .foregroundStyle(page.lineWarns(view: view, saved: saved) ? warning : palette.textPrimary)
                    .fixedSize(horizontal: false, vertical: true)
                    .contentTransition(.opacity)
                    .animation(MekaMotion.themeBlend(reduced: reduceMotion), value: line)
                problemLine
                // Greyed while Make can't work; the replace warning shows with the new words (walk-through week 8 A6).
                pill(view.action, enabled: page.buttonEnabled(view: view, busy: model.recoveryBusy), gold: page.makeIsGold(view: view, saved: saved),
                     fill: palette.surface, action: make)
            }
            .padding(MekaSpace.m)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
            .lightCardEdge(palette)
            .staggeredAppear(1)
        } else {
            Text("Checking…").font(MekaType.body).foregroundStyle(palette.textSecondary)
            SkeletonRows(count: 1, palette: palette)
        }
    }

    /// Said once: while not connected the status line already says so (walk-through week 8 A6, g10 2).
    @ViewBuilder private var problemLine: some View {
        if let problem = model.recoveryKey?.pageProblem {
            Text(LoneWordGlue.shared.kept(line: problem)).font(MekaType.caption).foregroundStyle(warning)
                .fixedSize(horizontal: false, vertical: true)
                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
        }
    }

    @ViewBuilder private var words: some View {
        if let d = draft {
            let rows = d.rows
            Text("Your 24 words").font(MekaType.itemTitle).foregroundStyle(palette.textPrimary)
            Text(LoneWordGlue.shared.kept(line: page.WORDS_NOTE)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
            if let replaces = model.recoveryKey?.warning {
                Text(LoneWordGlue.shared.kept(line: replaces)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            VStack(alignment: .leading, spacing: MekaSpace.xs) {
                ForEach(Array(rows.enumerated()), id: \.offset) { i, row in
                    // Each row fades in after the last (the stagger); Reduce Motion: all at once.
                    HStack(spacing: MekaSpace.xs) {
                        ForEach(row, id: \.self) { w in
                            Text(w).font(MekaType.body).foregroundStyle(palette.textPrimary)
                                .frame(maxWidth: .infinity, alignment: .leading)
                        }
                    }
                    .staggeredAppear(i + 1)
                }
            }
            .textSelection(.disabled)
            .padding(MekaSpace.m)
            .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
            .lightCardEdge(palette)
            .accessibilityElement(children: .combine)
            HStack(spacing: MekaSpace.xs) {
                pill(RecoveryKeyRules.shared.WRITE_DOWN, enabled: true, gold: page.WRITTEN_IS_GOLD) {
                    MekaHaptics.light(); confirming = true
                }
                .staggeredAppear(rows.count + 1)
                pill(page.NOT_NOW, enabled: true, gold: page.BACK_IS_GOLD) { MekaHaptics.tick(); draft = nil }
            }
        }
    }

    @ViewBuilder private var confirm: some View {
        if let d = draft {
            let labels = d.confirmLabels
            Text(RecoveryKeyRules.shared.CONFIRM).font(MekaType.itemTitle).foregroundStyle(palette.textPrimary)
            fieldsCard(labels)
            HStack(spacing: MekaSpace.xs) {
                let ready = page.saveIsGold(answers: answers, busy: model.recoveryBusy)
                pill(model.recoveryBusy ? "Saving…" : "Save", enabled: ready, gold: ready, action: save)
                    .keyboardShortcut(.defaultAction)
                pill(page.BACK_TO_WORDS, enabled: !model.recoveryBusy, gold: page.BACK_IS_GOLD) { MekaHaptics.tick(); confirming = false }
            }
        }
    }

    /// Week 9, A11 (g18 18; `RecoveryKeyPageRules.FIELDS_IN_CARD`, as the Fold's): the labels and fields are one raised
    /// card on the 8/16 rhythm, and why the words don't match is its last line, over the buttons.
    private func fieldsCard(_ labels: [String]) -> some View {
        VStack(alignment: .leading, spacing: CGFloat(page.FIELD_CARD_GAP_DP)) {
            ForEach(Array(labels.enumerated()), id: \.offset) { i, label in
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text(label).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    // A secure field: no autocorrect or suggestions, and the word isn't kept by the text system.
                    SecureField(label, text: Binding(get: { answers[i] }, set: { answers[i] = String($0.prefix(12)) }))
                        .textFieldStyle(.roundedBorder)
                        .disabled(model.recoveryBusy)
                        .onSubmit { if i == labels.count - 1 { save() } }
                }
                .staggeredAppear(i + 1)
            }
            problemLine
        }
        .padding(CGFloat(page.FIELD_CARD_PAD_DP))
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
        .lightCardEdge(palette)
        .accessibilityIdentifier("recovery-fields-card")
    }

    /// Filled gold where `RecoveryKeyPageRules` says so, else a quiet pill in ink.
    private func pill(_ label: String, enabled: Bool, gold: Bool, fill: Color? = nil, action: @escaping () -> Void) -> some View {
        Button(label, action: action)
            .buttonStyle(MekaPressStyle())
            .font(MekaType.itemMeta)
            .foregroundStyle(gold ? palette.onAccent : (enabled ? palette.textPrimary : palette.textTertiary))
            .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
            .background(gold ? palette.accent : (fill ?? palette.surfaceRaised), in: Capsule())
            .disabled(!enabled)
    }

    // MARK: Actions

    private func make() {
        // Week 10 A3 (g20 1): not connected, the card's button is "Connect this device", never a dead end.
        if model.recoveryKey?.connectFirst == true {
            MekaHaptics.light(); close(); model.connectThisDevice(reduced: reduceMotion); return
        }
        MekaHaptics.light()
        saved = false; confirming = false; answers = ["", "", ""]
        draft = model.makeRecoveryKey()
    }

    private func save() {
        guard let d = draft, !model.recoveryBusy else { return }
        let typed = answers
        Task {
            if await model.saveRecoveryKey(d, answers: typed) {
                MekaHaptics.light()
                saved = true
                forget()
            } else {
                MekaHaptics.tick()
            }
        }
    }

    private func close() { forget(); dismiss() }

    /// Drops the words from this sheet (they are never kept anywhere else).
    private func forget() { draft = nil; confirming = false; answers = ["", "", ""] }
}

/// Leaves the hosting window out of screenshots, screen recording and screen sharing while `hidden` (the recovery
/// key's words are on screen), then puts it back. The Mac's counterpart of the Fold's FLAG_SECURE.
struct HiddenFromCapture: NSViewRepresentable {
    let hidden: Bool

    func makeNSView(context: Context) -> CaptureGuardView { CaptureGuardView() }

    func updateNSView(_ view: CaptureGuardView, context: Context) { view.keepOut = hidden }

    static func dismantleNSView(_ view: CaptureGuardView, coordinator: ()) { view.keepOut = false }
}

/// Applies `keepOut` to its window, including once it is attached to one (after the first layout pass).
final class CaptureGuardView: NSView {
    var keepOut = false { didSet { apply() } }

    override func viewDidMoveToWindow() {
        super.viewDidMoveToWindow()
        apply()
    }

    private func apply() { window?.sharingType = keepOut ? .none : .readOnly }
}
