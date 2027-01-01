@preconcurrency import MekaKit
import SwiftUI

/// Your data (build plan M1, export and backup): everything on this Mac as one JSON file, saved wherever Meka picks
/// in the save panel. Nothing is sent anywhere. Shown as a sheet (Today's header, File → Export All Data…) and inside
/// the Vault section. Motion: sections stagger in; a shimmer runs while the file is built; Saved pops a check
/// (spring) with a light haptic. Reduce Motion: cross-fades.
struct YourDataSection: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    /// Index the section's stagger starts at (the Vault's title comes first).
    var firstIndex = 0
    /// Under the Vault's documents: labelled, and never gold (week 8, A15, `YourDataPageRules`).
    var onVault = false

    private var rules: YourDataPageRules { YourDataPageRules.shared }
    /// A file that couldn't be put together or saved: amber, as the Fold's.
    private var warning: Color { rules.WARNING_IS_GOLD ? palette.accent : palette.calendar3 }

    var body: some View {
        // Walk-through 2026-12-20 A8 (g22 9): on the Vault with nothing kept the export steps aside; "No documents yet."
        // and + Add are the page. The summary is still read, so a document added above brings it back.
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            if rules.showsExport(onVault: onVault, summary: model.exportSummary) {
                section
            }
        }
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.exporting)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.exportSummary?.total)
        // Walk-through 2026-12-01 A11: read again whenever the Vault's documents change, so a document added above
        // counts in the export at once.
        .task(id: model.documents?.summary) { await model.loadExportSummary() }
    }

    @ViewBuilder private var section: some View {
        if rules.showsLabel(onVault: onVault) {
            Text("EXPORT EVERYTHING")
                .font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking).foregroundStyle(palette.textTertiary)
                .staggeredAppear(firstIndex)
        }
        // Found and fixing week 8, A13 (g13b 1): the count and the button are one card, not loose on the page; A15:
        // what it saves and where to keep it are behind the title's ⓘ.
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            if let lead = rules.lead(summary: model.exportSummary) {
                Text(lead)
                    .font(MekaType.body).foregroundStyle(palette.textSecondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            Group {
                if let s = model.exportSummary {
                    if rules.showsCount(onVault: onVault, summary: s) {
                        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                            Text(s.totalLine).font(MekaType.cardTitle).foregroundStyle(palette.textPrimary)
                            if !s.partsLine.isEmpty {
                                Text(s.partsLine).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                                    .fixedSize(horizontal: false, vertical: true)
                            }
                        }
                        .transition(.opacity)
                    }
                } else {
                    SkeletonRows(count: 1, rowHeight: 28, palette: palette).transition(.opacity)
                }
            }

            if let outcome = model.exportOutcome {
                HStack(alignment: .firstTextBaseline, spacing: MekaSpace.xs) {
                    if model.exportSaved {
                        Image(systemName: "checkmark").foregroundStyle(rules.SAVED_IS_GOLD ? palette.accent : palette.textPrimary)
                            .transition(reduceMotion ? .opacity : .scale.combined(with: .opacity))
                    }
                    Text(outcome).font(MekaType.itemMeta)
                        .foregroundStyle(model.exportSaved ? palette.textPrimary : warning)
                }
                // Week 9 A10 (g16 10): the saved line sits 16 pt above Export Again (the card's rhythm), as on the Fold.
                .padding(.bottom, MekaSpace.xs)
                .transition(.opacity)
            }
            if model.exporting {
                SkeletonRows(count: 1, rowHeight: 8, palette: palette).transition(.opacity)
            }
            // Walk-through 2026-12-20 A8 (g22 9): with nothing to export there is no dimmed button; the line says so alone.
            if rules.showsButton(summary: model.exportSummary) {
                HStack {
                    // Gold while it is the one thing to do; plain on the Vault and once it is saved.
                    if rules.exportIsGold(onVault: onVault, total: model.exportSummary?.total ?? 1, saved: model.exportSaved) {
                        exportButton.buttonStyle(.borderedProminent).tint(palette.accent)
                    } else {
                        exportButton
                    }
                    Spacer()
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(MekaSpace.m)
        .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surfaceRaised))
        .lightCardEdge(palette)
        .staggeredAppear(firstIndex + 1)
    }

    private var exportButton: some View {
        Button(model.exportSaved ? "Export Again…" : "Export Everything…") {
            Task { await model.exportEverything(reduced: reduceMotion) }
        }
        .disabled(model.exporting)
    }
}

/// The export as a sheet, from Today's header or File → Export All Data… (⇧⌘E). Week 8, A15: in the shared page shape,
/// its help behind the title's ⓘ.
struct YourDataSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(CoreModel.self) private var model
    let palette: MekaPalette
    @State private var infoOpen = false

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.m) {
            LifePageHeader(
                title: YourDataPageRules.shared.TITLE,
                info: YourDataPageRules.shared.info(device: DataExport.shared.MAC, deviceLine: model.databaseLine ?? ""),
                palette: palette, infoOpen: $infoOpen, showsAdd: false
            ) {}
            .staggeredAppear(0)
            YourDataSection(palette: palette, firstIndex: 1)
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
}

/// The Vault: the documents and when they run out (V2, slice 1), then the export of everything. Walk-through 2026-12-06
/// A15: in the shared page shape, the title's ⓘ holding the line and the help that sat on the page (`VaultPage.info`),
/// + Add the one gold, opening the document sheet; the sidebar is its way out.
struct VaultScreen: View {
    @Environment(CoreModel.self) private var model
    let palette: MekaPalette
    @State private var infoOpen = false
    @State private var adding = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: MekaSpace.m) {
                LifePageHeader(
                    title: VaultPage.shared.TITLE, info: VaultPage.shared.info(device: DataExport.shared.MAC, deviceLine: model.databaseLine ?? ""),
                    palette: palette, infoOpen: $infoOpen,
                    // Walk-through 2026-12-27 A10 (g25 2): a blank Vault's card holds the one Add a document.
                    emptyCardAdds: VaultPage.shared.blank(view: model.documents)
                ) { adding = true }
                .staggeredAppear(0)
                VaultDocumentsSection(palette: palette, firstIndex: 1, adding: $adding)
                    .padding(.top, MekaSpace.xs)
                YourDataSection(palette: palette, firstIndex: 6, onVault: true)
                    .padding(.top, MekaSpace.l)
            }
            .frame(maxWidth: 520, alignment: .leading)
            .padding(.horizontal, MekaSpace.gutterWide)
            .padding(.vertical, MekaSpace.xl)
            .frame(maxWidth: .infinity, alignment: .topLeading)
        }
        .background(palette.background)
    }
}
