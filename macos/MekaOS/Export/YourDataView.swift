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
    /// On the Vault the file's and the database's lines are in its ⓘ (walk-through 2026-12-06 A15, `VaultPage.helpOnPage`).
    var onVault = false

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text("EXPORT EVERYTHING")
                .font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking).foregroundStyle(palette.textTertiary)
                .staggeredAppear(firstIndex)
            // Found and fixing week 8, A13 (g13b 1): what it saves, the count, the button and the help are one card, not
            // loose on the page.
            VStack(alignment: .leading, spacing: MekaSpace.xs) {
                Text(DataExport.shared.lead(device: DataExport.shared.MAC, summary: model.exportSummary))
                    .font(MekaType.body).foregroundStyle(palette.textSecondary)
                    .fixedSize(horizontal: false, vertical: true)
                Group {
                    if let s = model.exportSummary {
                        if DataExport.shared.showsCount(summary: s) {
                            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                                Text(s.totalLine).font(MekaType.itemTitle).foregroundStyle(palette.textPrimary)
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
                            Image(systemName: "checkmark.circle.fill").foregroundStyle(palette.accent)
                                .transition(reduceMotion ? .opacity : .scale.combined(with: .opacity))
                        }
                        Text(outcome).font(MekaType.itemMeta)
                            .foregroundStyle(model.exportSaved ? palette.textPrimary : palette.critical)
                    }
                    .transition(.opacity)
                }
                if model.exporting {
                    SkeletonRows(count: 1, rowHeight: 8, palette: palette).transition(.opacity)
                }
                HStack {
                    Button(model.exportSaved ? "Export Again…" : "Export Everything…") {
                        Task { await model.exportEverything(reduced: reduceMotion) }
                    }
                    .disabled(model.exporting || model.exportSummary?.total == 0)
                    Spacer()
                }
                if VaultPage.shared.helpOnPage(onVault: onVault) {
                    Text(VaultPage.shared.EXPORT_FILE)
                        .font(MekaType.caption).foregroundStyle(palette.textTertiary)
                        .fixedSize(horizontal: false, vertical: true)
                }
                if VaultPage.shared.helpOnPage(onVault: onVault), let line = model.databaseLine {
                    Text(line)
                        .font(MekaType.caption).foregroundStyle(palette.textTertiary)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(MekaSpace.m)
            .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surfaceRaised))
            .lightCardEdge(palette)
            .staggeredAppear(firstIndex + 1)
        }
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.exporting)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.exportSummary?.total)
        // Walk-through 2026-12-01 A11: read again whenever the Vault's documents change, so a document added above
        // counts in the export at once.
        .task(id: model.documents?.summary) { await model.loadExportSummary() }
    }
}

/// The export as a sheet, from Today's header or File → Export All Data… (⇧⌘E).
struct YourDataSheet: View {
    @Environment(\.dismiss) private var dismiss
    let palette: MekaPalette

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.m) {
            Text("Your data").font(MekaType.upNextTitle).staggeredAppear(0)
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
                    title: VaultPage.shared.TITLE, info: VaultPage.shared.info(deviceLine: model.databaseLine ?? ""),
                    palette: palette, infoOpen: $infoOpen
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
