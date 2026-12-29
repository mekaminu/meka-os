import AppKit
@preconcurrency import MekaKit
import SwiftUI

/// The Vault's documents on the Mac (V2, slice 1), like the Fold's VaultDocuments: the header's + Add opening a sheet
/// with one line ("Passport expires 3 Mar 2029", "Theo passport 20 May 2027", "Railcard 05/2027"; walk-through week 5,
/// A17: no open box on the page) and a row per document with how long is left, the ones to
/// renew first (status lit). Click a row for Remove. Only Strings cross to the core.
/// Slice 2b: an opened row offers Add a copy… (a photo or PDF, sealed with the Vault key on this Mac), and once there is
/// one Open copy (a sheet, in the app only), Replace copy… and Remove copy; the row says what is kept.
/// Slice 4: Open copy asks for Touch ID first (VaultLockRules); leaving the Vault, the screen sleeping or the session
/// going away locks the copies again.
///
/// Motion: the section staggers in with the screen; the summary and the line under the field cross-fade (a refused
/// line lit in the accent); rows arrive and leave on the expand spring; an opened row grows on the expand spring; Add
/// gives a light haptic (a tick when refused), Remove a tick. The copy line and what a copy action said cross-fade (a
/// refusal in the accent); the viewer is a sheet whose content fades in. Reduce Motion: cross-fades.
struct VaultDocumentsSection: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    /// Index the section's stagger starts at.
    var firstIndex = 0
    /// Walk-through 2026-12-06 A15: the page's + Add (in the Vault's header, `VaultPage.ADD_IN_HEADER`) opens the sheet.
    @Binding var adding: Bool
    @State private var open: String?
    /// Slice 2b: what the last copy action said, by row, and the opened copy.
    @State private var copySaid: (id: String, said: CoreModel.TripSaid)?
    @State private var viewing: ViewedCopy?

    var body: some View {
        let v = model.documents
        let rows = v?.rows ?? []
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            // Walk-through 2026-12-27 A10 (g25 2), as the Fold: a blank Vault is one raised card saying so, its one
            // button opening the document sheet (+ Add steps back beside it), not a loose line under DOCUMENTS.
            Group {
                if VaultPage.shared.blank(view: v) {
                    LifeEmptyCard(line: VaultPage.shared.BLANK_CARD_LINE, button: VaultPage.shared.ADD_FIRST, palette: palette) {
                        MekaHaptics.tick()
                        adding = true
                    }
                    .staggeredAppear(firstIndex)
                } else {
                    Text("DOCUMENTS")
                        .font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking).foregroundStyle(palette.textTertiary)
                        .staggeredAppear(firstIndex)
                    // Week 5, A15: one document's card says it all, so the line is the count; the hint is a kind not on the list.
                    // Found and fixing week 10, A7 (g25 1), as the Fold: laid at its dot where it wraps, "2 documents" over "next
                    // to run out: Railcard, May 2027", never a break inside the second part.
                    DotListText(text: v?.pageLine ?? DocumentRules.shared.EMPTY_LINE, style: .body, glue: { LoneWordGlue.shared.partHeld(line: $0) })
                        .foregroundStyle(palette.textSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                        .contentTransition(.opacity)
                        .animation(MekaMotion.appear(reduced: reduceMotion), value: v?.pageLine)
                        .staggeredAppear(firstIndex + 1)
                }
            }
            // Walk-through 2026-12-06 A15: no "+ Add a document" row; the header's + Add (or the blank card's) opens the sheet.
            .sheet(isPresented: $adding) {
                DocumentAddSheet(palette: palette, hint: v?.addHint ?? DocumentRules.shared.ADD_HINT) { kept in
                    // Walk-through 2026-12-20 A11 (g22 8, `DocumentRules.ADDED_IN_ROW`): what was kept is the kept
                    // document's own card's last line, not a loose caption between the line and the rows; a
                    // refusal is said in the sheet, under the line it's about (A11).
                    if let id = kept.id { copySaid = (id, CoreModel.TripSaid(line: kept.line, refused: false)) }
                    adding = false
                } close: { adding = false }
            }
            VStack(alignment: .leading, spacing: MekaSpace.xs) {
                ForEach(rows, id: \.id) { row in
                    DocumentRowView(
                        row: row, palette: palette, isOpen: open == row.id,
                        said: copySaid?.id == row.id ? copySaid?.said : nil,
                        onToggle: { open = open == row.id ? nil : row.id },
                        onAddCopy: {
                            let id = row.id
                            Task { if let s = await model.chooseVaultCopy(id) { copySaid = (id, s) } }
                        },
                        onOpenCopy: {
                            let id = row.id
                            Task {
                                let (copy, s) = await model.openVaultCopyUnlocking(id)
                                if let copy { viewing = copy } else if let s { copySaid = (id, s) }
                            }
                        },
                        onRemoveCopy: {
                            let id = row.id
                            Task { if let s = await model.removeVaultCopy(id) { copySaid = (id, s) } }
                        },
                        onOpenEmail: {
                            let id = row.id
                            Task {
                                let line = await model.openVaultReceipt(docId: id)
                                copySaid = (id, CoreModel.TripSaid(line: line, refused: false))
                            }
                        }
                    )
                    .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
                }
            }
            .animation(MekaMotion.expand(reduced: reduceMotion), value: rows.map(\.id))
            .animation(MekaMotion.expand(reduced: reduceMotion), value: open)
            .staggeredAppear(firstIndex + 3)
            // Walk-through 2026-12-06 A15: the notes (names and dates only, copies, the lock) are in the Vault's ⓘ.
            // Slice 2a: the household's Vault key, and the devices asking for it.
            VaultKeySection(palette: palette, firstIndex: firstIndex + 4)
        }
        .sheet(item: $viewing) { copy in
            VaultCopyViewer(copy: copy, palette: palette) { viewing = nil }
        }
        // Slice 4: leaving the Vault, the screen sleeping or the session going away locks the copies again (and
        // closes a shown one).
        .onDisappear { model.lockVault() }
        .onReceive(NSWorkspace.shared.notificationCenter.publisher(for: NSWorkspace.screensDidSleepNotification)) { _ in
            viewing = nil; model.lockVault()
        }
        .onReceive(NSWorkspace.shared.notificationCenter.publisher(for: NSWorkspace.sessionDidResignActiveNotification)) { _ in
            viewing = nil; model.lockVault()
        }
    }
}

/// The Vault's add sheet (walk-through week 5, A17), like the Fold's: the line with an example of a kind not on the
/// list yet, what Navilife does with it, Close · Add (disabled until something is typed and while it's read). It stays
/// open until the document is kept, a line it couldn't read said under it in the critical colour (A22) with the line
/// still there. Only Strings cross to the core.
private struct DocumentAddSheet: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    let hint: String
    let kept: (CoreModel.DocumentSaid) -> Void
    let close: () -> Void
    @State private var typed = ""
    @State private var busy = false
    @State private var problem: String?

    var body: some View {
        let sheet = DocumentRules.shared.addSheet(hint: hint)
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(sheet.title).font(MekaType.nowTitle).foregroundStyle(palette.textPrimary)
            TextField(sheet.hint, text: $typed).textFieldStyle(.roundedBorder).onSubmit(add)
                .accessibilityLabel(sheet.spokenHint)
                .onChange(of: typed) { _, _ in problem = nil }
            if let problem {
                Text(LoneWordGlue.shared.kept(line: problem)).font(MekaType.caption).foregroundStyle(palette.critical)
                    .fixedSize(horizontal: false, vertical: true)
                    .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
            if !sheet.note.isEmpty {
                Text(LoneWordGlue.shared.kept(line: sheet.note)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            HStack {
                Spacer()
                Button(GoalAddRules.shared.CLOSE, action: close).keyboardShortcut(.cancelAction)
                Button(sheet.addLabel, action: add).keyboardShortcut(.defaultAction)
                    .disabled(!DocumentRules.shared.canAdd(typed: typed, busy: busy))
            }
        }
        .padding(MekaSpace.l)
        .frame(width: 420)
        .background(palette.surface)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: problem)
    }

    private func add() {
        let line = typed
        guard DocumentRules.shared.canAdd(typed: line, busy: busy) else { return }
        busy = true
        Task {
            let said = await model.addDocument(line)
            busy = false
            if let said, !said.refused {
                kept(said)
            } else {
                problem = said?.line ?? DocumentRules.shared.NOT_READ
            }
        }
    }
}

/// The Vault key on the Mac (Vault slice 2a), like the Fold's VaultKeySection: the key's id and where it is, whether
/// the recovery key opens it, each device asking with its six-digit code, Allow and Not this one; or what this Mac
/// waits for (lit) and Ask again. Only Strings cross to the core.
///
/// Motion: staggers in after the documents; the line and sub cross-fade, the line blending to the accent while it
/// waits; request cards arrive and leave on the expand spring; Allow gives a light haptic, Not this one a tick.
/// Reduce Motion: cross-fades.
private struct VaultKeySection: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    let firstIndex: Int

    var body: some View {
        if let v = model.vaultKey, v.shown {
            VStack(alignment: .leading, spacing: MekaSpace.xs) {
                Text("VAULT KEY")
                    .font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking).foregroundStyle(palette.textTertiary)
                    .padding(.top, MekaSpace.m)
                    .staggeredAppear(firstIndex)
                // Walk-through 2026-12-06 A15: "+ Add a document" is the Vault's one gold; a waiting line is the strong ink.
                Text(v.line).font(MekaType.body).foregroundStyle(v.lit && VaultGold.shared.KEY_IS_GOLD ? palette.accent : palette.textPrimary)
                    .fixedSize(horizontal: false, vertical: true)
                    .contentTransition(.opacity)
                    .animation(MekaMotion.appear(reduced: reduceMotion), value: v.line)
                    .animation(MekaMotion.appear(reduced: reduceMotion), value: v.lit)
                    .staggeredAppear(firstIndex + 1)
                if let sub = v.sub {
                    Text(sub).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                        .contentTransition(.opacity)
                        .animation(MekaMotion.appear(reduced: reduceMotion), value: sub)
                }
                if v.canAskAgain {
                    Button(VaultKeyRules.shared.ASK_AGAIN) { model.askVaultAgain() }
                        .buttonStyle(MekaPressStyle())
                        .font(MekaType.itemMeta)
                        .foregroundStyle(VaultGold.shared.KEY_IS_GOLD ? palette.accent : palette.textPrimary)
                        .accessibilityLabel("Ask again for the Vault key")
                }
                VStack(alignment: .leading, spacing: MekaSpace.xs) {
                    ForEach(v.requests, id: \.deviceId) { r in
                        VaultRequestCard(request: r, palette: palette)
                            .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
                    }
                }
                .animation(MekaMotion.expand(reduced: reduceMotion), value: v.requests.map(\.deviceId))
            }
        }
    }
}

private struct VaultRequestCard: View {
    @Environment(CoreModel.self) private var model
    let request: VaultRequest
    let palette: MekaPalette

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            Text(request.title).font(MekaType.itemTitle).foregroundStyle(palette.textPrimary)
                .fixedSize(horizontal: false, vertical: true)
            Text(request.line).font(MekaType.caption).foregroundStyle(VaultGold.shared.KEY_IS_GOLD ? palette.accent : palette.textPrimary)
                .fixedSize(horizontal: false, vertical: true)
            HStack(spacing: MekaSpace.xs) {
                Button(VaultKeyRules.shared.ALLOW) { model.allowVaultDevice(request.deviceId) }
                    .buttonStyle(MekaPressStyle())
                    .font(MekaType.itemMeta)
                    .foregroundStyle(VaultGold.shared.KEY_IS_GOLD ? palette.accent : palette.textPrimary)
                    .accessibilityLabel("\(VaultKeyRules.shared.ALLOW): \(request.title)")
                Button(VaultKeyRules.shared.REFUSE) { model.refuseVaultDevice(request.deviceId) }
                    .buttonStyle(MekaPressStyle())
                    .font(MekaType.itemMeta)
                    .foregroundStyle(palette.textSecondary)
                    .accessibilityLabel("\(VaultKeyRules.shared.REFUSE): \(request.title)")
            }
        }
        .padding(.horizontal, MekaSpace.m)
        .padding(.vertical, MekaSpace.xs)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(palette.surface, in: RoundedRectangle(cornerRadius: MekaRadius.m))
        .lightCardEdge(palette)
        .accessibilityElement(children: .contain)
        .accessibilityLabel(request.spoken)
    }
}

private struct DocumentRowView: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let row: DocumentRow
    let palette: MekaPalette
    let isOpen: Bool
    let said: CoreModel.TripSaid?
    let onToggle: () -> Void
    let onAddCopy: () -> Void
    let onOpenCopy: () -> Void
    let onRemoveCopy: () -> Void
    let onOpenEmail: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            Button(action: onToggle) {
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text(row.title).font(MekaType.body).foregroundStyle(palette.textPrimary)
                    Text(row.line).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    // Walk-through 2026-12-06 A15: a lit status is the strong ink, never gold.
                    Text(row.status).font(MekaType.caption)
                        .foregroundStyle(!row.statusLit ? palette.textSecondary : VaultGold.shared.STATUS_IS_GOLD ? palette.accent : palette.textPrimary)
                    if let copy = row.copyLine {
                        Text(copy).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                            .contentTransition(.opacity)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .contentShape(Rectangle())
            }
            .buttonStyle(MekaPressStyle())
            .accessibilityElement(children: .combine)
            .accessibilityLabel(row.spoken)
            if let said {
                Text(said.line).font(MekaType.caption)
                    .foregroundStyle(said.refused ? palette.accent : palette.textSecondary)
                    .fixedSize(horizontal: false, vertical: true)
                    .contentTransition(.opacity)
                    .animation(MekaMotion.appear(reduced: reduceMotion), value: said)
            }
            if isOpen {
                HStack(spacing: MekaSpace.xs) {
                    let rules = VaultFileRules.shared
                    // Receipts → Vault: the email it was kept from (the browser; the link is made at the click).
                    if row.fromMail {
                        copyButton(VaultReceiptRules.shared.OPEN, "Open the email \(row.title) came from", lit: !row.hasCopy, action: onOpenEmail)
                    }
                    if row.hasCopy {
                        copyButton(rules.OPEN, "Open the copy of \(row.title)", lit: true, action: onOpenCopy)
                        copyButton(rules.REPLACE + "…", "Replace the copy of \(row.title)", lit: false, action: onAddCopy)
                        copyButton(rules.REMOVE, "Remove the copy of \(row.title)", lit: false, action: onRemoveCopy)
                    } else {
                        copyButton(rules.ADD + "…", "Add a photo or PDF of \(row.title)", lit: true, action: onAddCopy)
                    }
                    copyButton("Remove", "Remove \(row.title)", lit: false) { model.removeDocument(row.id) }
                }
                .transition(.opacity)
            }
        }
        .padding(.horizontal, MekaSpace.m)
        .padding(.vertical, MekaSpace.xs)
        .background(palette.surface, in: RoundedRectangle(cornerRadius: MekaRadius.m))
        .lightCardEdge(palette)
        .mekaHoverLift()
        .animation(MekaMotion.appear(reduced: reduceMotion), value: row.copyLine)
    }

    private func copyButton(_ label: String, _ spoken: String, lit: Bool, action: @escaping () -> Void) -> some View {
        // Walk-through 2026-12-06 A15: Add a copy, Open copy and Open the email in the strong ink, not a second gold.
        // Week 8, A15: each is a slim pill, as the document's own Remove is.
        MekaSlimPill(
            label: label, ink: !lit ? palette.textSecondary : VaultGold.shared.COPY_ACTION_IS_GOLD ? palette.accent : palette.textPrimary,
            fill: palette.surfaceRaised, font: MekaType.caption, spoken: spoken, action: action
        )
    }
}
