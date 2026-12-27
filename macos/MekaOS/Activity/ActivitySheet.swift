@preconcurrency import MekaKit
import AppKit
import SwiftUI
import UniformTypeIdentifiers

/// What MEKA did and why (V1 activity log): every reminder and digest that reached you, and later every change MEKA
/// makes for you, newest first by day, each with the rule or setting behind it. A change can be undone here (only what
/// is still as MEKA left it). Synced with the Fold. Opened from Today's header or File → Activity… (⇧⌘A).
/// Motion: the sheet scale-fades; day sections stagger in; Undo gives a light haptic and the row's line cross-fades
/// to "Undone at 09:12"; the filter (All · Reminders · Done for you · Calendar · Calls · Other, only the kinds there are)
/// is one Show menu (tick haptic) and the days cross-fade; Blocked calls (spam calls still ring, slice 4: numbers
/// the block list stopped lately, with Unblock / Block again) shows under it for All and Calls, its rows cross-fading,
/// then Recent calls (call notifications, slice 4), a click unfolding a call's detail on the expand spring. Week 8, A15: the title's ⓘ holds the help, how long things are
/// kept and the AI, voice and Live lines; nothing on the page is gold (`ActivityPageRules`). Reduce Motion:
/// cross-fades.
struct ActivitySheet: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    /// The filter (slice 3), by name: this Mac's choice while the sheet is open, never synced.
    @State private var filterName = ActivityRules.shared.filterNamed(name: nil).name
    /// Recent calls: the call whose detail is unfolded (this Mac only).
    @State private var openCall: String?
    /// Completeness: how long entries are kept and what Export saves (nil while the log is empty).
    @State private var keptLine: String?
    /// Delete recording on a call: its Undo is offered for 5 s (the core writes the deletion after the same wait).
    @State private var undoRecording: String?
    @State private var exporting = false
    @State private var infoOpen = false
    private let page = ActivityPageRules.shared

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.m) {
            // Week 8, A15: what Activity is, what its two call lists hold, how long things are kept and how quickly
            // Navilife answered are all help, behind the title's ⓘ.
            LifePageHeader(
                title: "Activity",
                info: page.info(
                    kept: keptLine, stopped: !(model.blockedCallers?.stopped.isEmpty ?? true), calls: !(model.callLog?.isEmpty ?? true),
                    running: [model.aiTodayLine, model.voiceUsageLine, model.liveActivityLine, model.voiceTimingLine, model.heardTimingLine]
                        .compactMap { $0 }
                ),
                palette: palette, infoOpen: $infoOpen, showsAdd: false
            ) {}
                .staggeredAppear(0)
            if let view = model.activity, !view.isEmpty {
                // Walk-through A22: where the week's parts wrap, the line breaks at a dot and drops it.
                // Week 6, A17: with Blocked calls below, its cards count the calls stopped; the line here doesn't too.
                let week = ActivityRules.shared.introLine(view: view, stoppedBelow: !(model.blockedCallers?.stopped.isEmpty ?? true))
                if !week.isEmpty {
                    DotListText(text: week, style: .itemMeta)
                        .foregroundStyle(palette.textSecondary)
                        .staggeredAppear(0)
                }
                if let note = model.activityNote {
                    Text(note).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary).transition(.opacity)
                }
                let chips = ActivityRules.shared.filters(view: view)
                let filter = ActivityRules.shared.chosen(view: view, chosen: ActivityRules.shared.filterNamed(name: filterName))
                if !chips.isEmpty {
                    Picker("Show", selection: Binding(
                        get: { filter.name },
                        set: { name in
                            guard name != filter.name else { return }
                            MekaHaptics.tick()
                            withAnimation(MekaMotion.appear(reduced: reduceMotion)) { filterName = name }
                        }
                    )) {
                        ForEach(chips, id: \.filter.name) { c in
                            Text(c.label).tag(c.filter.name).accessibilityLabel(c.spoken)
                        }
                    }
                    // Walk-through week 5, A17: one Show menu ("Show: Calls · 2"), as the Fold's Show row, not a
                    // row of six segments.
                    .pickerStyle(.menu).fixedSize()
                    .staggeredAppear(1)
                }
                let shown = ActivityRules.shared.filtered(view: view, filter: filter)
                ScrollView {
                    VStack(alignment: .leading, spacing: MekaSpace.m) {
                        if let blocked = model.blockedCallers, !blocked.stopped.isEmpty,
                           filter.name == "ALL" || filter.name == "CALLS" {
                            blockedCalls(blocked).staggeredAppear(2)
                        }
                        if let calls = model.callLog, !calls.isEmpty,
                           filter.name == "ALL" || filter.name == "CALLS" {
                            recentCalls(calls).staggeredAppear(2)
                        }
                        ForEach(Array(shown.days.enumerated()), id: \.element.day) { i, day in
                            VStack(alignment: .leading, spacing: MekaSpace.xs) {
                                Text(day.label.uppercased())
                                    .font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
                                    .foregroundStyle(palette.textTertiary)
                                ForEach(day.rows, id: \.id) { row in rowView(row) }
                            }
                            .staggeredAppear(i + 2)
                        }
                        if keptLine != nil {
                            pill(ActivityExportRules.shared.LABEL + "…", spoken: page.exportRow.spoken, onPage: true) { export() }
                                .disabled(exporting)
                                .transition(.opacity)
                        }
                    }
                    .id(filter.name)
                    .transition(.opacity)
                }
                .frame(maxHeight: 460)
            } else {
                LifeEmptyNote(
                    line: model.activity?.emptyLine ?? ActivityRules.shared.EMPTY_LINE,
                    how: LoneWordGlue.shared.kept(line: ActivityRules.shared.EMPTY_HOW), palette: palette
                )
                .staggeredAppear(1)
            }
            HStack {
                Spacer()
                Button("Done") { dismiss() }.keyboardShortcut(.defaultAction)
            }
            .padding(.top, MekaSpace.m)
        }
        .padding(MekaSpace.l)
        .frame(width: 500)
        .background(palette.surface)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.activityNote)
        .task { await model.refreshVoiceUsage() }
        .task(id: undoRecording) {
            guard undoRecording != nil else { return }
            try? await Task.sleep(nanoseconds: UInt64(VoiceRecordingRules.shared.DELETE_UNDO_MS) * 1_000_000)
            if !Task.isCancelled { undoRecording = nil }
        }
        .task(id: model.activity?.weekLine) { keptLine = await model.activityKeptLine() }
        .animation(MekaMotion.appear(reduced: reduceMotion), value: keptLine)
    }

    /// Week 8, A15: nothing on Activity is gold.
    private func ink(_ gold: Bool) -> Color { gold ? palette.accent : palette.textPrimary }

    /// Undo, Unblock, Export and a call's own actions: a slim pill in ink, as the Fold's; `critical` blocks or deletes.
    private func pill(
        _ label: String, spoken: String? = nil, critical: Bool = false, onPage: Bool = false, action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            Text(label).font(MekaType.itemMeta)
                .foregroundStyle(critical ? palette.critical : ink(page.ACTION_IS_GOLD))
                .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xxs)
                .background(onPage ? palette.surfaceRaised : palette.surface, in: Capsule())
                .contentShape(Capsule())
        }
        .buttonStyle(MekaPressStyle())
        .accessibilityLabel(spoken ?? label)
    }

    /// Completeness: Export — the whole log as a CSV, saved where he picks.
    private func export() {
        guard !exporting else { return }
        exporting = true
        Task {
            let file = await model.activityExport()
            exporting = false
            guard let file else { return }
            model.setActivityNote(file.line)
            guard let csv = file.csv, let name = file.fileName else { return }
            let panel = NSSavePanel()
            panel.allowedContentTypes = [.commaSeparatedText]
            panel.nameFieldStringValue = name
            panel.message = "Where to save everything in Activity as a spreadsheet"
            panel.prompt = "Save"
            guard panel.runModal() == .OK, let url = panel.url else { return }
            do {
                try csv.write(to: url, atomically: true, encoding: .utf8)
                MekaHaptics.light()
                model.setActivityNote("Saved Activity as a spreadsheet · open it in Numbers or Excel")
            } catch {
                MekaHaptics.tick()
                model.setActivityNote("Couldn't save it there · try another place")
            }
        }
    }

    /// Blocked calls: the numbers whose calls the block list stopped in the last 30 days, with Unblock / Block again.
    private func blockedCalls(_ view: BlockedCallersView) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(StoppedCallRules.shared.TITLE.uppercased())
                .font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
                .foregroundStyle(palette.textTertiary)
            if let line = view.stoppedLine {
                Text(LoneWordGlue.shared.measured(line: line))
                    .font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            ForEach(view.stopped, id: \.key) { row in
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text(row.number).font(MekaType.body).foregroundStyle(palette.textPrimary)
                    // Found and fixing week 10, A6 (g18 5): each line wraps at its dots and drops the dot there.
                    DotListText(text: row.line, style: .itemMeta).foregroundStyle(palette.textSecondary)
                    DotListText(text: row.why, style: .caption).foregroundStyle(palette.activityWhyInk)
                        .id(row.why).transition(.opacity)
                    let key = row.key
                    if row.blocked {
                        pill(StoppedCallRules.shared.UNBLOCK_LABEL) { model.unblockCaller(key) }
                    } else {
                        pill(StoppedCallRules.shared.BLOCK_AGAIN_LABEL) { model.reblockCaller(key) }
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, MekaSpace.m)
                .padding(.vertical, MekaSpace.xs)
                .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surfaceRaised))
                .lightCardEdge(palette)
                .animation(MekaMotion.appear(reduced: reduceMotion), value: row.blocked)
            }
        }
    }

    /// Recent calls (call notifications, slice 4): the call assistant's messages and calls missed at work from the last
    /// 7 days, one line each with a block chip; a click unfolds the call's detail in place.
    private func recentCalls(_ view: CallLogView) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(CallLogRules.shared.TITLE.uppercased())
                .font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
                .foregroundStyle(palette.textTertiary)
            if let line = view.line {
                Text(LoneWordGlue.shared.measured(line: line))
                    .font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            ForEach(view.days, id: \.label) { day in
                Text(day.label).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                ForEach(day.rows, id: \.id) { row in callRow(row) }
            }
        }
    }

    private func callRow(_ row: CallLogRow) -> some View {
        let expanded = openCall == row.id
        return VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            Button {
                MekaHaptics.tick()
                withAnimation(MekaMotion.expand(reduced: reduceMotion)) { openCall = expanded ? nil : row.id }
            } label: {
                HStack(alignment: .firstTextBaseline, spacing: MekaSpace.xs) {
                    Text(row.time).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary).monospacedDigit()
                    VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                        Text(row.who).font(MekaType.body).foregroundStyle(palette.textPrimary)
                        Text(row.line).font(MekaType.itemMeta)
                            .foregroundStyle(row.urgent ? palette.critical : palette.textSecondary)
                        Text(row.chip).font(MekaType.caption)
                            .foregroundStyle(row.blocked ? palette.critical : palette.textTertiary)
                            .id(row.chip).transition(.opacity)
                    }
                    Spacer(minLength: 0)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityHint(expanded ? "Fold away" : "Show what happened")
            if expanded {
                callDetail(row.id, row.detail).transition(.opacity)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, MekaSpace.m)
        .padding(.vertical, MekaSpace.xs)
        .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surfaceRaised))
        .lightCardEdge(palette)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: row.chip)
    }

    private func callDetail(_ id: String, _ d: CallDetail) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                ForEach(d.timeline, id: \.self) { step in
                    HStack(spacing: MekaSpace.xs) {
                        Circle().fill(palette.textTertiary).frame(width: 6, height: 6)
                        Text(step).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    }
                }
            }
            if let summary = d.summary {
                Text(summary).font(MekaType.body).foregroundStyle(palette.textPrimary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            if let words = d.words {
                Text(words).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                    .fixedSize(horizontal: false, vertical: true).textSelection(.enabled)
            }
            if let spam = d.spam {
                Text(spam).font(MekaType.caption).foregroundStyle(palette.critical)
                    .fixedSize(horizontal: false, vertical: true)
            }
            Text(d.blockStatus).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                .id(d.blockStatus).transition(.opacity)
            // Done only clears the Needs you card (2026-10-20): the recording stays here for 7 days until deleted.
            Group {
                if d.listen != nil {
                    VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                        VoiceMessagePlayerView(id: id, palette: palette, ink: ink(page.ACTION_IS_GOLD))
                        if let label = d.deleteRecording {
                            pill(label, spoken: "Delete the recording from \(d.who)", critical: true) { undoRecording = id; model.deleteCallRecording(id) }
                        }
                    }
                } else if let gone = d.recordingGone {
                    HStack(spacing: MekaSpace.m) {
                        Text(gone).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                        if undoRecording == id {
                            pill("Undo") { undoRecording = nil; model.undoDeleteCallRecording(id) }
                        }
                    }
                }
            }
            .transition(.opacity)
            HStack(spacing: MekaSpace.xs) {
                if let label = d.callBack, let number = d.number,
                   let url = URL(string: "tel:" + number.filter { $0.isNumber || $0 == "+" }) {
                    pill(label) { MekaHaptics.light(); NSWorkspace.shared.open(url) }
                }
                if let label = d.block {
                    pill(label, spoken: "Block \(d.who)", critical: true) { model.blockLoggedCaller(id) }
                }
                if let label = d.unblock, let key = d.key {
                    pill(label) { model.unblockCaller(key) }
                }
                if let label = d.notSpam, let key = d.key {
                    pill(label) { model.dismissSuspectedCaller(key) }
                }
                // Scam call fix, slice 3: a number he marked a scam on the Fold can be reported to Action Fraud from here.
                if let label = d.reportFraud, let url = URL(string: ScamAskRules.shared.ACTION_FRAUD_URL) {
                    pill(label) { MekaHaptics.light(); NSWorkspace.shared.open(url) }
                }
            }
        }
        .padding(.top, MekaSpace.xs)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: d.blockStatus)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: d.recordingGone)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: undoRecording)
    }

    private func rowView(_ row: ActivityRow) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: MekaSpace.xs) {
            Text(row.time).font(MekaType.itemMeta).foregroundStyle(palette.textTertiary).monospacedDigit()
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                // Context, not something to act on: the regular body weight.
                // Found and fixing week 10, A6 (g18 5): "Added / “Book the boiler service” · / Fri 23 Oct" ended a line on its
                // dot; each line wraps at its dots and drops the dot there.
                DotListText(text: row.summary, style: .body).foregroundStyle(palette.textPrimary)
                if let detail = row.detail {
                    DotListText(text: detail, style: .itemMeta).foregroundStyle(palette.textSecondary)
                }
                DotListText(text: row.why, style: .caption).foregroundStyle(palette.activityWhyInk)
                Group {
                    if let undone = row.undoneLine {
                        Text(undone).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    } else if row.canUndo {
                        pill("Undo") { model.undoActivity(row.id) }
                    }
                }
                .transition(.opacity)
            }
            Spacer(minLength: 0)
        }
        .padding(.horizontal, MekaSpace.m)
        .padding(.vertical, MekaSpace.xs)
        .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surfaceRaised))
        .lightCardEdge(palette)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: row.undoneLine)
    }
}
