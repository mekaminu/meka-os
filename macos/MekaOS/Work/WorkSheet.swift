@preconcurrency import MekaKit
import SwiftUI

/// Work mode on the Mac (build plan M1): the Work switch and work hours, synced with the Fold. The Fold does the
/// holding (WhatsApp, texts and missed calls during work) and the family and always-notify lists are picked there
/// from contacts; the after-work summary is synced and shows in Needs you (`AfterWorkSheet`).
struct WorkSheet: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette

    @State private var days: Set<Int> = [1, 2, 3, 4, 5]
    @State private var start = 9 * 60
    @State private var end = 17 * 60 + 30
    @State private var enabled = true
    @State private var showMessageDetails = false
    /// Walk-through 2026-12-01 A18: Spam protection's ⓘ popover (its explanations, off the page).
    @State private var spamInfoOpen = false
    /// Found and fixing week 9, A12 (g13 8): the Commute label's ⓘ popover (its two paragraphs, off the page).
    @State private var commuteInfoOpen = false
    /// Discord channel watch, slice 2: the person or word being typed under "Alert me straight away".
    @State private var discordAlertText = ""
    @State private var openDay: Int?
    /// Walk-through 2026-12-06 A15: the hours editor, closed until its row is clicked.
    @State private var hoursOpen = WorkPageGold.shared.HOURS_EDITOR_STARTS_OPEN
    @State private var commuteDay: Int64?
    /// Walk-through week 5, A17: "+ Block a number" opens its sheet (no open box on the page).
    @State private var blocking = false
    @State private var spamAdvancedOpen = false
    @State private var spamConfirming = false
    @State private var leavingTo = ""
    /// Obi on calls, slice 4: the page with Live conversation, the cap, what callers may know, booking calls and recordings.
    @State private var showObiCalls = false

    private static let dayNames = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"]
    private static let step = 15

    private var atWork: Bool { model.work?.atWork ?? false }
    private var callAssistant: Bool { model.work?.callAssistant ?? false }
    private var screenUnknownAlways: Bool { model.work?.screenUnknownAlways ?? true }
    private var callLive: Bool { model.work?.callLive ?? false }
    private var recordingDays: Int { Int(model.work?.recordingDays ?? Int32(VoiceRecordingRules.shared.DEFAULT_KEEP_DAYS)) }
    private static let keepChoices = [7, 0]

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.m) {
            Text("Work mode").font(MekaType.pageTitle).tracking(MekaType.pageTitleTracking).staggeredAppear(0)
            Text(LoneWordGlue.shared.kept(line: model.work?.line ?? " "))
                .font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                .contentTransition(.opacity)
                .staggeredAppear(0)
            HStack(spacing: MekaSpace.m) {
                // Walk-through 2026-12-01 A16: the switch is Work mode's one gold button (WorkPageGold); the rest is in ink.
                Button(WorkPageGold.shared.switchLabel(atWork: atWork)) { model.setWorkSwitch(!atWork) }
                    .buttonStyle(.borderedProminent)
                if model.work?.switchedManually == true {
                    Button(WorkPageGold.shared.BACK) { model.workBackToSchedule() }
                        .buttonStyle(MekaPressStyle()).foregroundStyle(palette.textPrimary)
                        .transition(.opacity)
                }
            }
            .staggeredAppear(1)

            Text("HOURS").font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
                .foregroundStyle(palette.textTertiary).padding(.top, MekaSpace.m)
                .staggeredAppear(2)
            // Walk-through 2026-12-06 A15 (g8 4): the hours editor folds under one row saying the hours
            // (`WorkPageGold.hoursRow`); a click opens it in place and a second folds it away.
            // Found and fixing week 9, A11 (g13 10): the opened editor is one card under the row, 8 pt below it, with
            // the row's 16 pt side padding, so each day's chevron lines up under the row's (`WorkPageGold.HOURS_EDITOR_IN_CARD`).
            VStack(alignment: .leading, spacing: CGFloat(WorkPageGold.shared.HOURS_EDITOR_GAP_DP)) {
            hoursRow
            if hoursOpen {
                VStack(alignment: .leading, spacing: MekaSpace.m) {
                    HStack(spacing: MekaSpace.xxs) {
                        ForEach(1...7, id: \.self) { d in
                            Toggle(Self.dayNames[d - 1], isOn: Binding(
                                get: { days.contains(d) },
                                set: { on in
                                    if on { days.insert(d) } else { days.remove(d) }
                                    save()
                                }
                            ))
                            .toggleStyle(.button)
                        }
                    }
                    // A16: the picked work days in ink, not the gold tint, so the switch stays the one gold.
                    .tint(palette.textPrimary)
                    stepper("Usual start", value: $start)
                    stepper("Usual end", value: $end)
                    eachDay
                    Toggle("Use these hours (off: the switch only)", isOn: Binding(get: { enabled }, set: { enabled = $0; save() }))
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, CGFloat(WorkPageGold.shared.HOURS_EDITOR_PAD_DP)).padding(.vertical, MekaSpace.xs)
                .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surface))
                .accessibilityElement(children: .contain)
                .accessibilityIdentifier("work-hours-editor")
                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
            }
            .staggeredAppear(2)

            commute.staggeredAppear(3)
            leavingNow.staggeredAppear(3)

            Text("CALL ASSISTANT").font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
                .foregroundStyle(palette.textTertiary).padding(.top, MekaSpace.m)
                .staggeredAppear(3)
            // Walk-through week 5, A17: an On · Off menu built from the core's sheet (`CallChoiceRules`), as the Fold's row.
            HStack(spacing: MekaSpace.m) {
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text("Screen calls at work on the Fold").font(MekaType.itemMeta)
                    Text(LoneWordGlue.shared.kept(line: CallScreeningRules.shared.statusLine(switchedOn: callAssistant, atWork: atWork, screeningAllowed: nil, paused: model.work?.callAssistantPaused ?? false, screenUnknownAlways: screenUnknownAlways)))
                        .font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        .contentTransition(.opacity)
                }
                Spacer()
                choiceMenu(CallChoiceRules.shared.assistantSheet(on: callAssistant)) { name in
                    guard let on = CallChoiceRules.shared.named(on: callAssistant, name: name)?.boolValue else { return }
                    model.setCallAssistant(on)
                }
            }
            .accessibilityElement(children: .contain)
            .accessibilityLabel(CallChoiceRules.shared.assistantRow(on: callAssistant).spoken)
            .staggeredAppear(3)
            Text("Family, the always-notify list and anyone calling twice within 3 minutes ring; other calls are declined and the network's \"forward when busy\" sends them to \(CallScreeningRules.shared.assistantName(number: CallScreeningRules.shared.assistantNumber)), which takes a message. The Fold asks once for permission to screen calls.")
                .font(MekaType.caption).foregroundStyle(palette.textTertiary)
                .fixedSize(horizontal: false, vertical: true)
                .staggeredAppear(3)
            // The number is About you's (rule 13); without it the line says where to add it.
            Text(LoneWordGlue.shared.kept(line: CallScreeningRules.shared.testLine(number: CallScreeningRules.shared.assistantNumber)))
                .font(MekaType.caption).foregroundStyle(palette.textSecondary)
                .staggeredAppear(3)
            screenUnknown.staggeredAppear(3)
            obiCallsEntry.staggeredAppear(3)
            spam.staggeredAppear(3)

            Text("During work your Fold holds WhatsApp, texts and missed calls and shows them after, grouped by person, urgent first. \"Urgent\" or \"emergency\" alerts you straight away. The summary shows here too, in Needs you. Navilife never replies or marks anything read.")
                .font(MekaType.caption).foregroundStyle(palette.textTertiary)
                .fixedSize(horizontal: false, vertical: true)
                .padding(.top, MekaSpace.xs)
                .staggeredAppear(4)

            messages.staggeredAppear(5)
            discordSection.staggeredAppear(5)

            HStack {
                Spacer()
                Button("Done") { dismiss() }.keyboardShortcut(.defaultAction)
            }
        }
        .padding(MekaSpace.l)
        .frame(width: 460)
        .animation(MekaMotion.replan(reduced: reduceMotion), value: model.work?.line)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.work?.switchedManually)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.work?.callAssistant)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.work?.screenUnknownAlways)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.work?.callLive)
        .onAppear(perform: load)
        .sheet(isPresented: $showObiCalls) { ObiCallsSheet(palette: palette) }
    }

    /// Obi on calls, slice 4: one row for the page, its line the month's spend against the cap (cross-fades).
    private var obiCallsEntry: some View {
        let line = LiveCallRules.shared.line(on: callLive, assistantOn: callAssistant, meter: model.work?.callLiveMeter, capGbp: model.work?.callLiveCapGbp ?? Int32(LiveCallRules.shared.DEFAULT_CAP_GBP))
        return Button { MekaHaptics.tick(); showObiCalls = true } label: {
            HStack(spacing: MekaSpace.m) {
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text(CallsSettingsRules.shared.ENTRY).font(MekaType.itemMeta).foregroundStyle(palette.textPrimary)
                    Text(LoneWordGlue.shared.kept(line: line)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                        .contentTransition(.opacity)
                }
                Spacer()
                Image(systemName: "chevron.right").foregroundStyle(palette.textTertiary).accessibilityHidden(true)
            }
            .padding(MekaSpace.xs)
            .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
            .contentShape(Rectangle())
        }
        .buttonStyle(MekaPressStyle())
        .padding(.top, MekaSpace.xs)
        .accessibilityLabel(CallsSettingsRules.shared.ENTRY)
    }

    /// The commute counts everywhere, slice 1: the door-to-door time each way, synced with the Fold (default about
    /// 1 h 20 until set). Counted on office days only; the wake alarm uses it. The line cross-fades.
    private var commute: some View {
        let rules = CommuteRules.shared
        let setting = model.work?.commute ?? CommuteSetting.companion.DEFAULT
        let toWork = Int(setting.toWorkMin), home = Int(setting.homeMin)
        return VStack(alignment: .leading, spacing: MekaSpace.xs) {
            // Found and fixing week 9, A12 (g13 8): door to door, the wake alarm and the one-day change are said behind
            // the label's ⓘ (a popover), not as paragraphs under the pickers.
            HStack {
                Text(rules.TITLE.uppercased()).font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
                    .foregroundStyle(palette.textTertiary)
                Spacer()
                Button { MekaHaptics.tick(); commuteInfoOpen = true } label: {
                    Text(MoneyTabs.shared.INFO).font(MekaType.body).foregroundStyle(palette.textTertiary)
                }
                .buttonStyle(MekaPressStyle())
                .accessibilityLabel(rules.INFO_SPOKEN)
                .popover(isPresented: $commuteInfoOpen, arrowEdge: .trailing) {
                    VStack(alignment: .leading, spacing: MekaSpace.xs) {
                        HStack {
                            Text(rules.TITLE).font(MekaType.nowTitle).foregroundStyle(palette.textPrimary)
                            Spacer()
                            Button(MoneyTabs.shared.INFO_DONE) { commuteInfoOpen = false }.keyboardShortcut(.defaultAction)
                        }
                        ForEach(Array(rules.infoLines().enumerated()), id: \.offset) { i, l in
                            Text(l).font(i == 0 ? MekaType.body : MekaType.caption)
                                .foregroundStyle(i == 0 ? palette.textPrimary : palette.textSecondary)
                                .fixedSize(horizontal: false, vertical: true)
                        }
                    }
                    .padding(MekaSpace.m)
                    .frame(width: 360)
                }
            }
            .padding(.top, MekaSpace.m)
            // Found and fixing week 10, A11 (g15 3): no line over the pickers saying their times again; only while they
            // show Navilife's guess does a caption say so (beside Keep these times).
            if let hint = rules.macLine(s: setting) {
                Text(hint)
                    .font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                    .transition(.opacity)
            }
            HStack(spacing: MekaSpace.xs) {
                Picker("To work", selection: Binding(get: { toWork }, set: { model.setCommute(toWorkMin: $0, homeMin: home) })) {
                    ForEach(rules.choices(current: Int32(toWork)).map { Int($0.int32Value) }, id: \.self) { m in
                        Text(rules.label(min: Int32(m))).tag(m)
                    }
                }
                .frame(width: 180)
                Picker("Home", selection: Binding(get: { home }, set: { model.setCommute(toWorkMin: toWork, homeMin: $0) })) {
                    ForEach(rules.choices(current: Int32(home)).map { Int($0.int32Value) }, id: \.self) { m in
                        Text(rules.label(min: Int32(m))).tag(m)
                    }
                }
                .frame(width: 160)
                // A32: the pickers already show Navilife's guess; this keeps it as his own (picking the shown time
                // again changes nothing on a Picker).
                if !setting.chosen {
                    Button(rules.KEEP_GUESS) { model.setCommute(toWorkMin: toWork, homeMin: home) }
                        .transition(.opacity)
                }
            }
            oneDay
        }
        .animation(MekaMotion.appear(reduced: reduceMotion), value: setting.chosen)
    }

    /// The commute, slice 6, "Just one day": pick an office day in the coming week and give it its own times; "Use the
    /// usual" puts it back. Synced with the Fold; the wake alarm, Today and the brief follow. The day's pickers unfold
    /// with the standard appear (reduced motion: instant) and the line cross-fades.
    @ViewBuilder private var oneDay: some View {
        let rules = CommuteRules.shared
        let rows = model.work?.commuteDays ?? []
        if !rows.isEmpty {
            let row = rows.first { $0.epochDay == commuteDay }
            VStack(alignment: .leading, spacing: MekaSpace.xs) {
                Picker(rules.ONE_DAY_TITLE, selection: $commuteDay) {
                    Text("Choose a day").tag(Int64?.none)
                    ForEach(rows, id: \.epochDay) { r in
                        Text(r.changed ? "\(r.label) •" : r.label).tag(Int64?.some(r.epochDay))
                    }
                }
                .frame(width: 280)
                if let row {
                    let day = row.epochDay
                    let toWork = Int(row.toWorkMin), home = Int(row.homeMin)
                    // Walk-through 2026-12-01 A16 (the lower sections): a changed day and every link below the hours are in the page's ink.
                    Text(row.line)
                        .font(MekaType.itemMeta)
                        .foregroundStyle(row.changed ? palette.textPrimary : palette.textSecondary)
                        .contentTransition(.opacity)
                    HStack(spacing: MekaSpace.xs) {
                        Picker("To work", selection: Binding(get: { toWork }, set: { model.setCommuteDay(epochDay: day, toWorkMin: $0, homeMin: home) })) {
                            ForEach(rules.choices(current: Int32(toWork)).map { Int($0.int32Value) }, id: \.self) { m in
                                Text(rules.label(min: Int32(m))).tag(m)
                            }
                        }
                        .frame(width: 180)
                        Picker("Home", selection: Binding(get: { home }, set: { model.setCommuteDay(epochDay: day, toWorkMin: toWork, homeMin: $0) })) {
                            ForEach(rules.choices(current: Int32(home)).map { Int($0.int32Value) }, id: \.self) { m in
                                Text(rules.label(min: Int32(m))).tag(m)
                            }
                        }
                        .frame(width: 160)
                    }
                    if row.changed {
                        Button("Use the usual") { model.clearCommuteDay(epochDay: day) }
                    }
                }
            }
            .padding(.top, MekaSpace.xs)
            .animation(MekaMotion.appear(reduced: reduceMotion), value: commuteDay)
            .animation(MekaMotion.appear(reduced: reduceMotion), value: row?.line)
        }
    }

    /// "Leaving now" (V1): on or off and who the draft goes to (the journey home is the commute home), synced with the Fold (where the
    /// Family list lives, so the name is typed here). The line cross-fades; the choices fold away when off.
    private var leavingNow: some View {
        let rules = LeavingRules.shared
        let view = model.leaving
        let on = view?.on ?? true
        let to = view?.to ?? ""
        let journey = Int(view?.journeyMin ?? Int32(rules.DEFAULT_JOURNEY))
        return VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text("LEAVING NOW").font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
                .foregroundStyle(palette.textTertiary).padding(.top, MekaSpace.m)
            Toggle(isOn: Binding(get: { on }, set: { model.setLeavingNow(on: $0, to: to, journeyMin: journey) })) {
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text("Draft \"Leaving now\" when work ends").font(MekaType.itemMeta)
                    // Found and fixing week 10, A11 (g15 2): the switch and the name field say it; a line only while
                    // it's on with no name.
                    if let v = view, let line = LeavingChoiceRules.shared.macLine(v: v) {
                        Text(line).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                            .transition(.opacity)
                    }
                }
            }
            .toggleStyle(.switch)
            if on {
                // The journey home is the commute home, said by Commute above (week 10, A11: not again here).
                TextField("To", text: $leavingTo)
                    .textFieldStyle(.roundedBorder).frame(width: 160)
                    .onSubmit { model.setLeavingNow(on: true, to: leavingTo, journeyMin: journey) }
                    .transition(.opacity)
                // "When I leave work" (Needs Meka #24): the Fold watches the work spot it saved; the Mac only sets the switch.
                Toggle(isOn: Binding(get: { view?.byArea ?? false }, set: { model.setLeavingByArea($0) })) {
                    VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                        Text("When I leave the work area").font(MekaType.itemMeta)
                        Text("Watched on the Fold (save the spot there with I'm at work); else when work ends")
                            .font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    }
                }
                .toggleStyle(.switch)
                .transition(.opacity)
            }
            Text("On the Fold the draft comes with Send and Edit; here, Copy. Nothing is sent until you tap.")
                .font(MekaType.caption).foregroundStyle(palette.textTertiary)
                .fixedSize(horizontal: false, vertical: true)
        }
        .onAppear { leavingTo = to }
        .onChange(of: to) { _, new in leavingTo = new }
        .animation(MekaMotion.appear(reduced: reduceMotion), value: on)
    }

    /// "Keep callers' recordings" (call assistant polish 8c): 7 days · 30 days · Don't keep, synced with the Fold. A
    /// segmented control (tick haptic); the line under it cross-fades.
    private var keepRecordings: some View {
        let rules = VoiceRecordingRules.shared
        return VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            Text(rules.SETTING_TITLE).font(MekaType.itemMeta)
            Picker(rules.SETTING_TITLE, selection: Binding(get: { recordingDays }, set: { model.setRecordingDays($0) })) {
                ForEach(Self.keepChoices, id: \.self) { d in Text(rules.choiceLabel(days: Int32(d))).tag(d) }
            }
            .pickerStyle(.segmented).labelsHidden()
            Text(rules.settingLine(days: Int32(recordingDays)))
                .font(MekaType.caption).foregroundStyle(palette.textTertiary)
                .fixedSize(horizontal: false, vertical: true)
                .contentTransition(.opacity)
        }
        .padding(.top, MekaSpace.xs)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: recordingDays)
    }

    /// Spam protection (call assistant polish 8b): the synced block list and Suspected spam (8b c, Block · Not spam);
    /// the Fold does the blocking. Rows fade and
    /// slide in and out on the expand spring; the summary line cross-fades.
    private var spam: some View {
        let view = model.blockedCallers
        return VStack(alignment: .leading, spacing: MekaSpace.xs) {
            // Walk-through 2026-12-01 A18: what spam protection blocks, the scam warning, the web lookup, the phone's own
            // list and "One app screens calls" are said behind the label's ⓘ (a popover), not on the page.
            HStack {
                Text("SPAM PROTECTION").font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
                    .foregroundStyle(palette.textTertiary)
                Spacer()
                Button { MekaHaptics.tick(); spamInfoOpen = true } label: {
                    Text(MoneyTabs.shared.INFO).font(MekaType.body).foregroundStyle(palette.textTertiary)
                }
                .buttonStyle(MekaPressStyle())
                .accessibilityLabel(SpamProtectionRules.shared.INFO_SPOKEN)
                .popover(isPresented: $spamInfoOpen, arrowEdge: .trailing) {
                    // Walk-through 2026-12-06 A6 (g8 3): the title and Done stay put; only the words scroll, so a
                    // long explanation never pushes Done out of reach.
                    VStack(alignment: .leading, spacing: MekaSpace.xs) {
                        HStack {
                            Text(SpamProtectionRules.shared.INFO_TITLE).font(MekaType.nowTitle).foregroundStyle(palette.textPrimary)
                            Spacer()
                            Button(MoneyTabs.shared.INFO_DONE) { spamInfoOpen = false }.keyboardShortcut(.defaultAction)
                        }
                        ScrollView {
                            VStack(alignment: .leading, spacing: MekaSpace.xs) {
                                ForEach(Array(SpamProtectionRules.shared.infoLines(fold: false).enumerated()), id: \.offset) { i, l in
                                    Text(l).font(i == 0 ? MekaType.body : MekaType.caption)
                                        .foregroundStyle(i == 0 ? palette.textPrimary : palette.textSecondary)
                                        .fixedSize(horizontal: false, vertical: true)
                                }
                            }
                        }
                        .frame(maxHeight: 420)
                    }
                    .padding(MekaSpace.m)
                    .frame(width: 360)
                }
            }
            .padding(.top, MekaSpace.xs)
            Text(view?.line ?? BlockedCallerRules.shared.EMPTY_LINE)
                .font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                .contentTransition(.opacity)
            // Suspected spam (8b c): numbers MEKA's AI flagged from their message, waiting for Block or Not spam.
            if !(view?.suspects ?? []).isEmpty {
                Text(SuspectedSpamRules.shared.TITLE).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                    .padding(.top, MekaSpace.xxs)
                    .transition(.opacity)
            }
            ForEach(view?.suspects ?? [], id: \.key) { row in
                HStack {
                    VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                        Text(row.number).font(MekaType.itemMeta)
                        Text(row.line).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    }
                    Spacer()
                    Button(SuspectedSpamRules.shared.NOT_SPAM_LABEL) { model.dismissSuspectedCaller(row.key) }
                        .mekaSlimPill(palette.textSecondary, fill: palette.surfaceRaised)
                    Button(BlockedCallerRules.shared.BLOCK_LABEL) { model.confirmSuspectedCaller(row.key) }
                        .mekaSlimPill(palette.critical, fill: palette.surfaceRaised)
                }
                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
            if !(view?.suspects ?? []).isEmpty {
                Text(SuspectedSpamRules.shared.HINT).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    .fixedSize(horizontal: false, vertical: true)
                    .transition(.opacity)
            }
            ForEach(view?.rows ?? [], id: \.key) { row in
                HStack {
                    VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                        Text(row.number).font(MekaType.itemMeta)
                        Text(row.line).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    }
                    Spacer()
                    Button(WorkPageGold.shared.UNBLOCK) { model.unblockCaller(row.key) }
                        .mekaSlimPill(palette.textPrimary, fill: palette.surfaceRaised)
                }
                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
            // Walk-through week 5, A17: "+ Block a number" is a row opening the number's sheet, not an open box.
            // Walk-through 2026-12-06 A15: the switch is the one gold; the add row reads in the strong ink.
            GoalAddRowButton(row: BlockedCallerRules.shared.addRow, palette: palette, gold: WorkPageGold.shared.ADD_ROW_IS_GOLD) { blocking = true }
                .sheet(isPresented: $blocking) {
                    BlockAddSheet(palette: palette) { blocking = false }
                }
            spamAdvanced
        }
        .animation(MekaMotion.expand(reduced: reduceMotion), value: view?.rows.map(\.key) ?? [])
        .animation(MekaMotion.expand(reduced: reduceMotion), value: view?.suspects.map(\.key) ?? [])
    }

    /// Obi on calls, slice 1 (Meka approved 2026-11-07): "Live conversation", synced with the Fold. Callers talk to Obi
    /// live on Navilife's server; the line under it says this month's spend against the cap and cross-fades.
    private var liveConversation: some View {
        let line = LiveCallRules.shared.line(on: callLive, assistantOn: callAssistant, meter: model.work?.callLiveMeter, capGbp: model.work?.callLiveCapGbp ?? Int32(LiveCallRules.shared.DEFAULT_CAP_GBP))
        return VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            Toggle(isOn: Binding(get: { callLive }, set: { model.setCallLive($0) })) {
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text(LiveCallRules.shared.TITLE).font(MekaType.itemMeta)
                    Text(LoneWordGlue.shared.kept(line: line))
                        .font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                        .contentTransition(.opacity)
                }
            }
            .toggleStyle(.switch)
            Text(LoneWordGlue.shared.kept(line: LiveCallRules.shared.NOTE))
                .font(MekaType.caption).foregroundStyle(palette.textTertiary)
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(.top, MekaSpace.xs)
    }

    /// "Screen unknown callers all the time" (Meka 2026-10-22): synced with the Fold, where the screening happens.
    /// The line under it cross-fades; it needs the call assistant on to do anything.
    private var screenUnknown: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            HStack(spacing: MekaSpace.m) {
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    Text(ScreenUnknownRules.shared.TITLE).font(MekaType.itemMeta)
                    Text(LoneWordGlue.shared.kept(line: ScreenUnknownRules.shared.line(on: screenUnknownAlways, assistantOn: callAssistant)))
                        .font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                        .contentTransition(.opacity)
                }
                Spacer()
                choiceMenu(CallChoiceRules.shared.unknownSheet(on: screenUnknownAlways, assistantOn: callAssistant)) { name in
                    guard let on = CallChoiceRules.shared.named(on: screenUnknownAlways, name: name)?.boolValue else { return }
                    model.setScreenUnknownAlways(on)
                }
            }
            .accessibilityElement(children: .contain)
            .accessibilityLabel(CallChoiceRules.shared.unknownRow(on: screenUnknownAlways).spoken)
            Text(LoneWordGlue.shared.kept(line: ScreenUnknownRules.shared.TRADE_OFF))
                .font(MekaType.caption).foregroundStyle(palette.textTertiary)
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(.top, MekaSpace.xs)
    }

    /// Spam calls still ring, slice 1: Advanced holds the only switch for spam protection, behind a question.
    /// Unfolds on the expand spring; the line cross-fades between on and the red warning.
    private var spamAdvanced: some View {
        let on = model.work?.spamProtection ?? true
        return VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            Button(SpamProtectionRules.shared.ADVANCED + (spamAdvancedOpen ? " ▴" : " ▾")) {
                MekaHaptics.tick(); spamAdvancedOpen.toggle(); spamConfirming = false
            }
            .buttonStyle(MekaPressStyle()).font(MekaType.caption).foregroundStyle(palette.textSecondary)
            if spamAdvancedOpen || !on {
                Text(SpamProtectionRules.shared.SWITCH_LABEL + " · " + (on ? SpamProtectionRules.shared.ON_LINE : SpamProtectionRules.shared.OFF_WARNING))
                    .font(MekaType.caption).foregroundStyle(on ? palette.textSecondary : palette.critical)
                    .fixedSize(horizontal: false, vertical: true)
                    .contentTransition(.opacity)
                if !on {
                    Button(WorkPageGold.shared.SPAM_ON) { model.setSpamProtection(true) }
                        .mekaSlimPill(palette.textPrimary, fill: palette.surfaceRaised)
                } else if spamConfirming {
                    Text(SpamProtectionRules.shared.OFF_CONFIRM)
                        .font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                    HStack(spacing: MekaSpace.m) {
                        Button(WorkPageGold.shared.KEEP_ON) { spamConfirming = false }
                            .mekaSlimPill(palette.textPrimary, fill: palette.surfaceRaised)
                        Button("Turn off") { spamConfirming = false; model.setSpamProtection(false) }
                            .mekaSlimPill(palette.critical, fill: palette.surfaceRaised)
                    }
                } else {
                    Button("Turn spam protection off…") { spamConfirming = true }
                        .mekaSlimPill(palette.textSecondary, fill: palette.surfaceRaised)
                }
            }
        }
        .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
        .animation(MekaMotion.expand(reduced: reduceMotion), value: spamAdvancedOpen)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: spamConfirming)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: on)
    }

    /// Work mode → Messages (V1, messages assistant slice 5): the Fold reads the messages and keeps the never-to-AI
    /// list, so the Mac shows what the assistant sends, what it costs and what it can't see.
    private var messages: some View {
        let rules = MessagesSetupRules.shared
        return VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text("MESSAGES").font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
                .foregroundStyle(palette.textTertiary)
            Text(rules.statusLine(listening: nil, aiOn: nil))
                .font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
            DisclosureGroup(isExpanded: $showMessageDetails) {
                VStack(alignment: .leading, spacing: MekaSpace.xs) {
                    ForEach(rules.PRIVACY + [rules.COST] + rules.LIMITS, id: \.self) { line in
                        Text(line).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
                .padding(.top, MekaSpace.xxs)
            } label: {
                Text("Privacy, cost and limits").font(MekaType.itemMeta).foregroundStyle(palette.textPrimary)
            }
        }
        .padding(.top, MekaSpace.m)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: showMessageDetails)
    }

    /// Work mode → Discord (Discord channel watch, slice 1): the channels the Fold's Discord notifications have named,
    /// each with Follow / Stop (synced, so the Fold keeps only those channels' posts), how to set Discord up, and the
    /// limits. Following changes the row's chip and line with a cross-fade.
    private var discordSection: some View {
        let rules = DiscordRules.shared
        let view = model.discordWatch
        return VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text("DISCORD").font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking)
                .foregroundStyle(palette.textTertiary)
            Text(view?.statusLine ?? " ")
                .font(MekaType.itemMeta)
                .foregroundStyle((view?.rows.contains { $0.watched } ?? false) ? palette.textPrimary : palette.textSecondary)
                .contentTransition(.opacity)
                .fixedSize(horizontal: false, vertical: true)
            Text(rules.SETUP_LINE).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                .fixedSize(horizontal: false, vertical: true)
            if let empty = view?.emptyLine {
                Text(empty).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            // Walk-through week 5, A17: each channel is a Following · Not followed menu built from the core's sheet
            // (`DiscordChoiceRules`), as the Fold's row and sheet, not an open Follow button.
            ForEach(view?.rows ?? [], id: \.key) { row in
                let sheet = DiscordChoiceRules.shared.channelSheet(row: row)
                HStack(spacing: MekaSpace.m) {
                    VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                        Text(row.label).font(MekaType.rowTitle).foregroundStyle(palette.textPrimary)
                        Text(DiscordChoiceRules.shared.channelLine(row: row)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                            .contentTransition(.opacity)
                    }
                    Spacer()
                    choiceMenu(sheet) { name in
                        guard let on = DiscordChoiceRules.shared.followNamed(row: row, name: name)?.boolValue else { return }
                        model.setDiscordWatched(row.key, on: on)
                    }
                }
                .accessibilityElement(children: .contain)
                .accessibilityLabel(DiscordChoiceRules.shared.channelRow(row: row).spoken)
            }
            discordAlerts(view)
            ForEach(rules.LIMITS, id: \.self) { line in
                Text(line).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        .padding(.top, MekaSpace.m)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: view?.rows.map(\.watched) ?? [])
    }

    /// Slice 2: "Alert me straight away" — the people and words whose posts alert on the Fold at once (synced): each a
    /// chip with ×, the channels' recent posters as "+ Sam", and one field with Add person / Add word.
    @ViewBuilder private func discordAlerts(_ view: DiscordWatchView?) -> some View {
        let rules = DiscordRules.shared
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text("Alert me straight away").font(MekaType.itemMeta).foregroundStyle(palette.textPrimary)
            Text(view?.alertLine ?? rules.NO_ALERTS)
                .font(MekaType.itemMeta)
                .foregroundStyle((view?.alertLine ?? rules.NO_ALERTS) == rules.NO_ALERTS ? palette.textSecondary : palette.textPrimary)
                .contentTransition(.opacity)
                .fixedSize(horizontal: false, vertical: true)
            Text(rules.ALERTS_HINT).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                .fixedSize(horizontal: false, vertical: true)
            // Walk-through week 5, A17: each person or word, and each poster under Posting lately, is an Alerts at once ·
            // Waits on the card menu built from the core's sheet, not a chip with × or a "+ Sam" chip.
            ForEach(view?.people ?? [], id: \.self) { p in discordAlertRow(p, person: true, alerting: true) }
            ForEach(view?.words ?? [], id: \.self) { w in discordAlertRow(w, person: false, alerting: true) }
            if let suggested = view?.suggestedPeople, !suggested.isEmpty {
                Text("Posting lately").font(MekaType.caption).foregroundStyle(palette.textTertiary)
                ForEach(suggested, id: \.self) { p in discordAlertRow(p, person: true, alerting: false) }
            }
            HStack(spacing: MekaSpace.m) {
                TextField("A name as Discord shows it, or a word", text: $discordAlertText)
                    .textFieldStyle(.roundedBorder)
                    .font(MekaType.body)
                    .frame(maxWidth: 280)
                Button("Add person") { addDiscordAlert(person: true) }
                    .buttonStyle(MekaPressStyle()).foregroundStyle(palette.textPrimary).font(MekaType.itemMeta)
                    .disabled(discordAlertText.trimmingCharacters(in: .whitespaces).isEmpty)
                Button("Add word") { addDiscordAlert(person: false) }
                    .buttonStyle(MekaPressStyle()).foregroundStyle(palette.textPrimary).font(MekaType.itemMeta)
                    .disabled(discordAlertText.trimmingCharacters(in: .whitespaces).isEmpty)
            }
        }
        .padding(.top, MekaSpace.m)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: (view?.people ?? []) + (view?.words ?? []))
    }

    private func addDiscordAlert(person: Bool) {
        let typed = discordAlertText
        discordAlertText = ""
        model.setDiscordAlert(typed, person: person, add: true)
    }

    /// One person or word under "Alert me straight away" (walk-through week 5, A17): its name and a menu of the core's
    /// two choices; picking one adds it to the list or takes it off.
    private func discordAlertRow(_ text: String, person: Bool, alerting: Bool) -> some View {
        let rules = DiscordChoiceRules.shared
        let sheet = rules.alertSheet(text: text, person: person, alerting: alerting)
        return HStack(spacing: MekaSpace.m) {
            Text(rules.entryLabel(text: text, person: person)).font(MekaType.rowTitle).foregroundStyle(palette.textPrimary)
            Spacer()
            choiceMenu(sheet) { name in
                guard let add = rules.alertNamed(alerting: alerting, name: name)?.boolValue else { return }
                model.setDiscordAlert(text, person: person, add: add)
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityLabel(rules.alertRow(text: text, person: person, alerting: alerting).spoken)
    }

    /// A choice sheet as a menu (Discord, the call assistant): the lit choice shown, each choice's line as its help.
    private func choiceMenu(_ sheet: NotifyChoiceSheet, onPick: @escaping (String) -> Void) -> some View {
        let lit = sheet.choices.first(where: { $0.lit })?.name ?? ""
        return Picker(sheet.title, selection: Binding(get: { lit }, set: { name in if name != lit { onPick(name) } })) {
            ForEach(sheet.choices, id: \.name) { c in Text(c.label).tag(c.name) }
        }
        .pickerStyle(.menu)
        .labelsHidden()
        .fixedSize()
        .help(LoneWordGlue.shared.kept(line: sheet.choices.first(where: { $0.lit })?.line ?? sheet.note))
    }

    /// Walk-through 2026-12-06 A15: Hours' one row ("When you work" · "Mon–Fri · 09:00–17:30"), opening the editor.
    @ViewBuilder private var hoursRow: some View {
        if let s = model.work?.schedule {
            let row = WorkPageGold.shared.hoursRow(s: s, open: hoursOpen)
            Button {
                MekaHaptics.tick()
                withAnimation(MekaMotion.expand(reduced: reduceMotion)) { hoursOpen.toggle() }
            } label: {
                HStack {
                    VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                        Text(row.title).font(MekaType.itemMeta).foregroundStyle(palette.textPrimary)
                        // Found and fixing week 9, A5 (g13 2): a short day's hours wrap between whole parts, never "Thu 09:0…".
                        Text(LoneWordGlue.shared.partHeld(line: row.value)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                            .lineLimit(2).fixedSize(horizontal: false, vertical: true).contentTransition(.opacity)
                    }
                    Spacer()
                    Image(systemName: "chevron.right").font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        .rotationEffect(.degrees(hoursOpen ? 90 : 0))
                }
                .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
                .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surface))
                .contentShape(Rectangle())
            }
            .buttonStyle(MekaPressStyle())
            .accessibilityLabel(row.spoken)
        }
    }

    /// Hours → each day (Places item 1): one row per work day, lit when it has its own hours; clicking a row unfolds
    /// its Start/End steppers in place (expand spring, the chevron turns); "Same as usual" clears them.
    @ViewBuilder private var eachDay: some View {
        if let s = model.work?.schedule, s.enabled, !s.days.isEmpty {
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                Text("EACH DAY").font(MekaType.sectionLabel).tracking(MekaType.sectionLabelTracking).foregroundStyle(palette.textTertiary)
                ForEach(s.weekRows, id: \.isoDay) { row in
                    dayRow(row)
                }
            }
            .animation(MekaMotion.expand(reduced: reduceMotion), value: openDay)
        }
    }

    private func dayRow(_ row: WorkDayRow) -> some View {
        let day = Int(row.isoDay)
        let start = Int(row.startMinute), end = Int(row.endMinute)
        let open = openDay == day
        return VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            Button {
                MekaHaptics.tick()
                openDay = open ? nil : day
            } label: {
                HStack {
                    Text(row.dayShort).font(MekaType.itemMeta).foregroundStyle(palette.textPrimary).frame(width: 44, alignment: .leading)
                    Text(row.line).font(MekaType.itemMeta)
                        .foregroundStyle(row.own ? palette.textPrimary : palette.textSecondary)
                        .contentTransition(.opacity)
                    Spacer()
                    Image(systemName: "chevron.right").font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        .rotationEffect(.degrees(open ? 90 : 0))
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(MekaPressStyle())
            .accessibilityLabel("\(row.name): \(row.line)")
            if open {
                VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                    dayStepper("\(row.dayShort) start", value: start) { model.setWorkDayHours(isoDay: day, startMinute: $0, endMinute: end) }
                    dayStepper("\(row.dayShort) end", value: end) { model.setWorkDayHours(isoDay: day, startMinute: start, endMinute: $0) }
                    if row.own {
                        Button(WorkPageGold.shared.SAME_AS_USUAL) { model.clearWorkDayHours(isoDay: day) }
                            .buttonStyle(MekaPressStyle()).foregroundStyle(palette.textPrimary).font(MekaType.caption)
                    }
                }
                .padding(.leading, MekaSpace.m)
                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
        }
        .animation(MekaMotion.appear(reduced: reduceMotion), value: row.line)
    }

    private func dayStepper(_ label: String, value: Int, onChange: @escaping (Int) -> Void) -> some View {
        Stepper(
            value: Binding(get: { value }, set: { onChange($0) }),
            in: 0...(24 * 60 - Self.step), step: Self.step
        ) {
            HStack {
                Text(label).foregroundStyle(palette.textSecondary)
                Spacer()
                Text(Self.hhmm(value)).monospacedDigit().foregroundStyle(palette.textPrimary)
            }
            .font(MekaType.itemMeta)
        }
    }

    private func stepper(_ label: String, value: Binding<Int>) -> some View {
        Stepper(
            value: Binding(get: { value.wrappedValue }, set: { value.wrappedValue = $0; save() }),
            in: 0...(24 * 60 - Self.step), step: Self.step
        ) {
            HStack {
                Text(label).foregroundStyle(palette.textSecondary)
                Spacer()
                Text(Self.hhmm(value.wrappedValue)).monospacedDigit().foregroundStyle(palette.textPrimary)
            }
            .font(MekaType.itemMeta)
        }
    }

    private func load() {
        guard let s = model.work?.schedule else { return }
        days = Set(s.days.map { $0.intValue })
        start = Int(s.startMinute)
        end = Int(s.endMinute)
        enabled = s.enabled
    }

    private func save() {
        model.setWorkSchedule(days: days, startMinute: start, endMinute: end, enabled: enabled)
    }

    static func hhmm(_ minute: Int) -> String { String(format: "%02d:%02d", minute / 60, minute % 60) }
}

/// Spam protection's block sheet on the Mac (walk-through week 5, A17), like the Fold's: the number with an example,
/// what blocking does, Close · Block (disabled until something is typed, while it's checked and under its refusal
/// until the number changes, week 7 A11). It stays open until
/// the number is on the list, one it can't take said under it in the critical colour with the number still there.
/// Only Strings cross to the core.
private struct BlockAddSheet: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    let close: () -> Void
    @State private var typed = ""
    @State private var busy = false
    @State private var refused = false

    var body: some View {
        let rules = BlockedCallerRules.shared
        let sheet = rules.addSheet
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(sheet.title).font(MekaType.nowTitle).foregroundStyle(palette.textPrimary)
            TextField(sheet.hint, text: $typed).textFieldStyle(.roundedBorder).onSubmit(block)
                .accessibilityLabel(sheet.spokenHint)
                .onChange(of: typed) { _, _ in refused = false }
            if let problem = rules.sheetProblem(refused: refused) {
                Text(LoneWordGlue.shared.kept(line: problem)).font(MekaType.caption).foregroundStyle(palette.critical)
                    .fixedSize(horizontal: false, vertical: true)
                    .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
            Text(LoneWordGlue.shared.kept(line: sheet.note)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                .fixedSize(horizontal: false, vertical: true)
            HStack {
                Spacer()
                Button(GoalAddRules.shared.CLOSE, action: close).keyboardShortcut(.cancelAction)
                Button(sheet.addLabel, action: block).keyboardShortcut(.defaultAction)
                    .disabled(!rules.canAdd(typed: typed, busy: busy, refused: refused))
            }
        }
        .padding(MekaSpace.l)
        .frame(width: 420)
        .background(palette.surface)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: refused)
    }

    private func block() {
        let number = String(typed.prefix(Int(BlockedCallerRules.shared.MAX_TYPED)))
        guard BlockedCallerRules.shared.canAdd(typed: number, busy: busy, refused: refused) else { return }
        busy = true
        Task {
            let ok = await model.blockCaller(number)
            busy = false
            if ok { close() } else { refused = true }
        }
    }
}
