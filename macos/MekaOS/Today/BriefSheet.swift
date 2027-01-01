@preconcurrency import MekaKit
import SwiftUI

/// Morning brief on the Mac (build plan M1): today at a glance (work hours, events and what's planned or due, in time
/// order), what you're waiting on, what needs you on your lists, habits and a running fast. "Got it" puts the card
/// away here and on the Fold until tomorrow morning; so does closing the sheet once it was open long enough to read
/// (Calm Today). Read-only.
/// Motion: sections stagger in; chases due today are lit in the accent colour; Got it pops a check and the sheet goes.
/// Reduce Motion: cross-fades.
struct BriefSheet: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @Environment(\.openURL) private var openURL
    let palette: MekaPalette
    @State private var closing = false
    @State private var aiInfoOpen = false
    /// When the sheet appeared: closing it after `BriefRules.READ_AFTER_MS` counts as read (Calm Today).
    @State private var openedAt = Date()
    /// Listen (Weather and a voice, slice 8): MEKA reads the brief aloud in its voice, else the Mac's own.
    @State private var speaker = MekaSpeaker()
    /// Slice 2: MEKA's AI writing the brief from its facts (at most 6 s); "One moment…" on the button meanwhile.
    @State private var preparing: Task<Void, Never>?

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            if let v = model.brief {
                Text(String(CallNameRules.shared.opening(greeting: v.greeting, name: model.aboutYou?.callName).dropLast())).font(MekaType.upNextTitle).staggeredAppear(0) // type: ok (the greeting; page titles are slice 3)
                Text(LoneWordGlue.shared.kept(line: [v.dateLabel, v.workLine].compactMap { $0 }.joined(separator: " · ")))
                    .font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                    .staggeredAppear(0)
                // Car completeness slice 2: "MOT ran out Sat 31 Oct · book one before you drive", in red under the date.
                if let line = v.carLine {
                    Text(LoneWordGlue.shared.kept(line: line)).font(MekaType.caption).foregroundStyle(palette.critical).staggeredAppear(0)
                }
                // Protected time, slice 5: "Protected from 19:00 tonight" / "Protected all day · tasks wait for Mon 19 Oct".
                if let line = v.protectedLine {
                    Text(LoneWordGlue.shared.kept(line: line)).font(MekaType.caption).foregroundStyle(palette.textSecondary).staggeredAppear(0)
                }
                // Today's weather (Weather slice 2): "9–15°, light rain from 15:00 — take a coat".
                if let weather = v.weatherLine {
                    Text(LoneWordGlue.shared.kept(line: weather)).font(MekaType.caption).foregroundStyle(palette.textSecondary).staggeredAppear(0)
                }
                // School rhythm, slice 2: "Theo: PE today".
                if let school = v.school {
                    Text(LoneWordGlue.shared.kept(line: school.text)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        .accessibilityLabel(school.spoken).staggeredAppear(0)
                }
                // Walk-through 2026-12-06 A15: how the brief is read without the AI is help, behind an ⓘ beside Listen
                // (a popover, as on Fasting and Money), shown only while there is a line, never open sentences on the page.
                HStack(spacing: MekaSpace.xs) {
                    Button { toggleListen(v) } label: {
                        Text(speaker.speaking ? "■  Stop" : preparing != nil ? "One moment…" : "▶  Listen")
                            // Walk-through 2026-12-06 A15: Listen's word in the strong ink; Got it is the one gold.
                            .font(MekaType.itemMeta).foregroundStyle(BriefGold.shared.LISTEN_IS_GOLD ? palette.accent : palette.textPrimary)
                            .contentTransition(.opacity)
                    }
                    .buttonStyle(.borderless)
                    .animation(MekaMotion.appear(reduced: reduceMotion), value: speaker.speaking)
                    .animation(MekaMotion.appear(reduced: reduceMotion), value: preparing != nil)
                    .help(speaker.speaking || preparing != nil ? "Stop reading" : "Read the brief aloud")
                    .accessibilityLabel(speaker.speaking ? "Stop reading the brief" : "Read the brief aloud")
                    if let aiLine = AiFeatureRules.shared.line(feature: .brief, view: model.aiStatus) {
                        Button { MekaHaptics.tick(); aiInfoOpen = true } label: {
                            Text(MoneyTabs.shared.INFO).font(MekaType.body).foregroundStyle(palette.textTertiary)
                        }
                        .buttonStyle(MekaPressStyle())
                        .accessibilityLabel(AiFeatureRules.shared.infoSpoken(feature: .brief))
                        .popover(isPresented: $aiInfoOpen, arrowEdge: .trailing) {
                            VStack(alignment: .leading, spacing: MekaSpace.xs) {
                                HStack {
                                    Text(AiFeatureRules.shared.INFO_TITLE).font(MekaType.cardTitle).foregroundStyle(palette.textPrimary)
                                    Spacer()
                                    Button(MoneyTabs.shared.INFO_DONE) { aiInfoOpen = false }.keyboardShortcut(.defaultAction)
                                }
                                Text(LoneWordGlue.shared.kept(line: aiLine)).font(MekaType.body).foregroundStyle(palette.textSecondary)
                                    .fixedSize(horizontal: false, vertical: true)
                            }
                            .padding(MekaSpace.m)
                            .frame(width: 340)
                        }
                        .transition(.opacity)
                    }
                }
                .staggeredAppear(0)
                // Slice 3: how long the spoken brief is (synced): Short ~45 s · Standard ~90 s · Full ~3 min.
                // Walk-through week 5, A17: a "Length" row with a menu of the same choices the Fold's sheet has, each
                // saying how long it runs and what it names, not an open segmented row.
                lengthRow(v)
                    .staggeredAppear(0)
                ScrollView {
                    VStack(alignment: .leading, spacing: MekaSpace.xs) {
                        // Walk-through 2026-11-22, A17 (g3b 10): the Brief was plain stacked text. Focus, Waiting on
                        // you, Today, Waiting on, On your lists, Habits and Fasting, and Headlines are each a card
                        // (WeekAheadCard, as Shut down's and the Fold's), the words 16 pt in.
                        // Slice 3: the focus the spoken brief names, with why, the smaller ones counted, Needs you.
                        let focusMore = [v.focusMore, v.needsYouLine].compactMap { $0 }
                        if !model.briefLines(v.focusLines).isEmpty || !focusMore.isEmpty {
                            WeekAheadCard(palette: palette) {
                                SectionLabel("Focus", palette)
                                ForEach(model.briefLines(v.focusLines), id: \.id) { r in BriefDayRow(line: r, palette: palette) }
                                ForEach(focusMore, id: \.self) { line in
                                    Text(LoneWordGlue.shared.kept(line: line)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                                        .contentTransition(.opacity)
                                }
                            }
                            .staggeredAppear(1)
                        }
                        // Slice 4: who's waiting on you — urgent voice messages (accent), then requests — as the brief says.
                        if !v.asks.isEmpty {
                            WeekAheadCard(palette: palette) {
                                SectionLabel("Waiting on you", palette)
                                ForEach(v.asks, id: \.id) { a in
                                    Text(LoneWordGlue.shared.kept(line: a.line)).font(MekaType.body)
                                        .foregroundStyle(a.urgent ? palette.accent : palette.textPrimary)
                                        .padding(.vertical, MekaSpace.xxs)
                                        .accessibilityLabel(a.spoken)
                                }
                            }
                            .staggeredAppear(1)
                        }
                        WeekAheadCard(palette: palette) {
                            SectionLabel("Today", palette)
                            Text(LoneWordGlue.shared.kept(line: v.daySummary)).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                                .contentTransition(.opacity)
                            // Week board slice 5 (A15: no second count): "3 carried over from earlier days · about 4h of tasks".
                            if let plan = v.planLine {
                                Text(LoneWordGlue.shared.kept(line: plan)).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                                    .contentTransition(.opacity)
                            }
                            // Week board item (10): "Friday is stacking up: Trip form, Council tax and Gym" in amber.
                            if let line = v.pressureLine {
                                Text(LoneWordGlue.shared.kept(line: line)).font(MekaType.itemMeta).foregroundStyle(palette.calendar3)
                                    .contentTransition(.opacity)
                            }
                            // Fold review 2026-10-09 07:26, item 7: titles on one left edge in the regular weight, a
                            // tick circle for a task (completes it like Today's rows), a dot for an event.
                            ForEach(model.briefLines(v.dayLines), id: \.id) { r in BriefDayRow(line: r, palette: palette) }
                        }
                        .staggeredAppear(1)

                        // Walk-through 2026-11-22 A15: the label and the rows say it; only chases the rows don't show are counted.
                        if !v.waiting.isEmpty {
                            WeekAheadCard(palette: palette) {
                                SectionLabel("Waiting on", palette)
                                if let head = v.waitingHead {
                                    Text(LoneWordGlue.shared.kept(line: head)).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                                }
                                ForEach(v.waiting, id: \.id) { w in
                                    VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                                        Text(LoneWordGlue.shared.kept(line: w.title)).font(MekaType.rowTitle).foregroundStyle(palette.textPrimary)
                                        Text(LoneWordGlue.shared.kept(line: w.meta)).font(MekaType.caption)
                                            .foregroundStyle(w.state == .due ? palette.accent : palette.textTertiary)
                                    }
                                    .padding(.vertical, MekaSpace.xs)
                                }
                                if Int(v.waitingTotal) > v.waiting.count {
                                    Text("+\(Int(v.waitingTotal) - v.waiting.count) more in Lists")
                                        .font(MekaType.caption).foregroundStyle(palette.textTertiary)
                                }
                            }
                            .staggeredAppear(2)
                        }

                        if !v.attention.isEmpty {
                            WeekAheadCard(palette: palette) {
                                SectionLabel("On your lists", palette)
                                ForEach(v.attention, id: \.id) { a in
                                    VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                                        Text(LoneWordGlue.shared.kept(line: a.title)).font(MekaType.rowTitle).foregroundStyle(palette.textPrimary)
                                        if let d = a.detail { Text(LoneWordGlue.shared.kept(line: d)).font(MekaType.caption).foregroundStyle(palette.accent) }
                                    }
                                    .padding(.vertical, MekaSpace.xs)
                                }
                            }
                            .staggeredAppear(3)
                        }

                        // A15: habits and a running fast each under their own label, so the fast doesn't read as the habit.
                        if v.habitsShown != nil || v.fastingShown != nil {
                            WeekAheadCard(palette: palette) {
                                if let habits = v.habitsShown {
                                    SectionLabel("Habits", palette)
                                    Text(LoneWordGlue.shared.kept(line: habits)).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                                }
                                if let fast = v.fastingShown {
                                    SectionLabel("Fasting", palette).padding(.top, v.habitsShown == nil ? 0 : MekaSpace.xs)
                                    Text(LoneWordGlue.shared.kept(line: fast)).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                                }
                            }
                            .staggeredAppear(4)
                        }

                        WeekAheadCard(palette: palette) {
                            HStack {
                                SectionLabel("Headlines", palette)
                                Spacer()
                                // Walk-through week 5, A17: "Topics · Barça, AI +2", a menu of the core's ticks, as the Fold's row
                                // and sheet (and News's), each topic saying what being chosen does.
                                topicsMenu(v.newsTopics)
                                    .menuStyle(.borderlessButton).fixedSize()
                            }
                            if !v.newsTopics.contains(where: \.chosen) {
                                Text("No topics chosen. Open Topics to pick some.").font(MekaType.caption)
                                    .foregroundStyle(palette.textTertiary)
                            } else if v.headlines.isEmpty {
                                Text("No headlines yet. They're fetched every hour.").font(MekaType.caption)
                                    .foregroundStyle(palette.textTertiary)
                            }
                            ForEach(v.headlines, id: \.id) { h in
                                HeadlineRow(headline: h, palette: palette) { url in openURL(url) }
                            }
                        }
                        .staggeredAppear(5)
                        // Slice 3: the one-liner the spoken brief closes with.
                        Text(LoneWordGlue.shared.kept(line: "“\(v.oneLiner)”")).font(MekaType.body).foregroundStyle(palette.textSecondary)
                            .padding(.top, MekaSpace.l).staggeredAppear(6)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .animation(MekaMotion.replan(reduced: reduceMotion), value: model.briefLines(v.dayLines).map(\.id))
                    .animation(MekaMotion.replan(reduced: reduceMotion), value: model.briefLines(v.focusLines).map(\.id))
                    .animation(MekaMotion.replan(reduced: reduceMotion), value: v.asks.map(\.id))
                    .animation(MekaMotion.replan(reduced: reduceMotion), value: v.headlines.map(\.id))
                }
                .frame(maxHeight: 460)

                if closing || v.seenToday {
                    HStack(spacing: MekaSpace.xs) {
                        Image(systemName: "checkmark.circle.fill").font(MekaType.nowTitle).foregroundStyle(palette.accent)
                        Text("Read for today").font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                    }
                    .transition(reduceMotion ? AnyTransition.opacity : AnyTransition.scale(scale: 0.6).combined(with: .opacity))
                }
            } else {
                Text("Morning brief").font(MekaType.nowTitle)
                SkeletonRows(count: 4, palette: palette)
            }

            HStack {
                Spacer()
                if model.brief?.seenToday == true || closing {
                    Button("Done") { dismiss() }.keyboardShortcut(.defaultAction)
                } else {
                    Button("Close") { dismiss() }.keyboardShortcut(.cancelAction)
                    Button("Got it") { gotIt() }.keyboardShortcut(.defaultAction)
                }
            }
        }
        .padding(MekaSpace.l)
        .frame(width: 480)
        .onAppear { speaker.attach(model); openedAt = Date(); readIfAsked() }
        .task { await model.refreshAiStatus() }
        .animation(MekaMotion.appear(reduced: reduceMotion), value: model.aiStatus?.line)
        // Listen to the Brief or the wake alarm: read once the day is in (and again when asked with the sheet open).
        .onChange(of: model.brief?.dateLabel) { readIfAsked() }
        .onChange(of: model.readBriefOnOpen) { readIfAsked() }
        .onDisappear {
            preparing?.cancel()
            preparing = nil
            speaker.stop()
            model.readBriefOnOpen = false // closed before the day came in: the next open stays quiet
            // Calm Today: open long enough to read counts as read, so Today's card folds away (a glance leaves it).
            model.briefClosed(openFor: Date().timeIntervalSince(openedAt))
        }
    }

    /// Asked to read on open (Listen to the Brief, the wake alarm): starts once the brief has its day, once.
    private func readIfAsked() {
        guard model.readBriefOnOpen, let v = model.brief, !v.dateLabel.isEmpty else { return }
        model.readBriefOnOpen = false
        if !speaker.speaking && preparing == nil { startReading() }
    }

    /// Listen reads the brief aloud (light haptic); Stop ends it (tick haptic).
    private func lengthRow(_ v: MorningBriefView) -> some View {
        let row = BriefLengthChoiceRules.shared.row(lengths: v.lengths)
        let sheet = BriefLengthChoiceRules.shared.sheet(lengths: v.lengths)
        let lit = sheet.choices.first(where: { $0.lit })?.name ?? "standard"
        return HStack {
            Text(row.title).font(MekaType.itemMeta).foregroundStyle(palette.textPrimary)
            Spacer()
            Picker(sheet.title, selection: Binding(get: { lit }, set: { name in
                if let id = BriefLengthChoiceRules.shared.named(lengths: v.lengths, name: name) {
                    speaker.stop()
                    model.setBriefLength(id)
                }
            })) {
                ForEach(sheet.choices, id: \.name) { c in Text("\(c.label) · \(c.line)").tag(c.name) }
            }
            .pickerStyle(.menu)
            .labelsHidden()
            .fixedSize()
            .help(LoneWordGlue.shared.kept(line: sheet.note))
            .accessibilityLabel(row.spoken)
        }
        .font(MekaType.itemMeta)
        .frame(maxWidth: 360)
    }

    /// Topics' ticks: each topic a toggle with what being chosen does; a tick sends only its id and a Bool to the core.
    private func topicsMenu(_ topics: [NewsTopicChoice]) -> some View {
        let choices = NewsChoiceRules.shared
        let row = choices.topicsRow(topics: topics)
        return Menu(row.title + " · " + row.value) {
            ForEach(choices.topicsSheet(topics: topics).choices, id: \.name) { c in
                let id = c.name
                let lit = c.lit
                Toggle(c.label + " · " + c.line, isOn: Binding(get: { lit }, set: { model.setNewsTopic(id, on: $0) }))
            }
        }
        .help(LoneWordGlue.shared.kept(line: choices.TOPICS_NOTE))
        .accessibilityLabel(row.spoken)
    }

    private func toggleListen(_ v: MorningBriefView) {
        if speaker.speaking || preparing != nil {
            MekaHaptics.tick()
            preparing?.cancel()
            preparing = nil
            speaker.stop()
        } else {
            MekaHaptics.light()
            startReading()
        }
    }

    /// The brief as MEKA's AI writes it from the facts (the core waits at most 6 s, else reads MEKA's own); only a
    /// String comes back from the core. Stopped or closed meanwhile, nothing is said.
    private func startReading() {
        preparing?.cancel()
        preparing = Task { @MainActor in
            let text = await model.briefScript()
            guard !Task.isCancelled else { return }
            preparing = nil
            // Slice 7: a read that runs to its end ("Say “plan my day” or “more news”") hands over to Talk for 8 s,
            // with the microphone and speech recognition already allowed (the brief never asks). Only a String and
            // Bools go to the core.
            let model = model
            let dismiss = dismiss
            speaker.say(text, reading: true) {
                guard BriefFollowOnRules.shared.handOff(script: text, finished: true, micAllowed: TalkController.allowedWithoutAsking) else { return }
                dismiss()
                model.requestTalkAfterBrief(reduced: MotionSetting.reduced)
            }
        }
    }

    /// The check pops (a spring) with a light haptic, holds a moment, then the sheet goes.
    private func gotIt() {
        withAnimation(reduceMotion ? MekaMotion.appear(reduced: true) : .spring(response: 0.35, dampingFraction: 0.6)) { closing = true }
        MekaHaptics.light()
        speaker.stop()
        Task { @MainActor in
            await model.briefSeen()
            try? await Task.sleep(for: .milliseconds(600))
            dismiss()
        }
    }
}

/// A headline: the title, then "BBC News · World · 2 h ago". Clicking opens the article in the browser (https only).
private struct HeadlineRow: View {
    let headline: BriefHeadline
    let palette: MekaPalette
    let open: (URL) -> Void
    @State private var hovering = false

    private var url: URL? {
        guard let s = headline.url, let u = URL(string: s), u.scheme?.lowercased() == "https" else { return nil }
        return u
    }

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            Text(LoneWordGlue.shared.kept(line: headline.title)).font(MekaType.rowTitle)
                .foregroundStyle(hovering && url != nil ? palette.accent : palette.textPrimary)
            Text(LoneWordGlue.shared.kept(line: headline.meta)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
        }
        .padding(.vertical, MekaSpace.xs).padding(.horizontal, MekaSpace.xs)
        .frame(maxWidth: .infinity, alignment: .leading)
        .contentShape(Rectangle())
        .onHover { hovering = $0 }
        .onTapGesture { if let url { open(url) } }
        .help(url == nil ? "" : "Open in your browser")
        .accessibilityAddTraits(url == nil ? AccessibilityTraits() : .isLink)
    }
}

/// "Brief read on your Fold · Open": the card's quiet stand-in once the brief was read on the other device.
struct BriefReadLineView: View {
    @Environment(CoreModel.self) private var model
    let line: String
    let palette: MekaPalette

    var body: some View {
        Button { model.showBrief = true } label: {
            HStack(spacing: 0) {
                Text(line + " · ").font(MekaType.caption).foregroundStyle(palette.textTertiary)
                Text("Open").font(MekaType.caption).foregroundStyle(palette.accent)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .contentShape(Rectangle())
        }
        .buttonStyle(MekaPressStyle())
        .accessibilityLabel(line + ". Open the morning brief")
    }
}

/// The morning card in Today: "Morning brief" with the day in one line.
struct BriefCard: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    let brief: MorningBriefView
    let palette: MekaPalette

    var body: some View {
        Button { model.showBrief = true } label: {
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                Text("Morning brief").font(MekaType.cardTitle).foregroundStyle(palette.textPrimary)
                // "16° · drizzle from 15:00 · 2 tasks · Barça v Getafe tomorrow 17:30" (Fold review 2026-10-09 07:26, item 4);
                // it cross-fades as the weather or the day changes.
                Text(LoneWordGlue.shared.kept(line: brief.cardLine)).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                    .contentTransition(.opacity)
                    .animation(MekaMotion.appear(reduced: reduceMotion), value: brief.cardLine)
                // Slice 3: "Focus · Renew passport · overdue · + 2 more".
                if let focus = brief.focusCardLine {
                    Text(LoneWordGlue.shared.kept(line: focus)).font(MekaType.caption).foregroundStyle(palette.accent)
                        .contentTransition(.opacity)
                        .animation(MekaMotion.appear(reduced: reduceMotion), value: focus)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(MekaSpace.l)
            .background(RoundedRectangle(cornerRadius: MekaRadius.l).fill(palette.surfaceRaised))
            .contentShape(Rectangle())
        }
        .buttonStyle(MekaPressStyle())
        .mekaHoverLift()
    }
}

/// One row of the brief's Today section (Fold review 2026-10-09 07:26, item 7; core `BriefDayLine`): a 22 pt lead (a
/// task's tick circle, which completes it with the ring-and-check draw, or an event's small dot), then the title in
/// `body` and the caption (time and detail; an overdue task's lit in the accent). No time column.
struct BriefDayRow: View {
    let line: BriefDayLine
    let palette: MekaPalette

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: MekaSpace.m) {
            Group {
                if let taskId = line.taskId {
                    CompleteButton(id: taskId, title: line.title, palette: palette)
                } else {
                    Circle().fill(palette.textTertiary).frame(width: 6, height: 6)
                        .frame(width: 22, height: 22)
                }
            }
            .alignmentGuide(.firstTextBaseline) { d in d[VerticalAlignment.center] + 5 }
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                EasedText(text: line.title).foregroundStyle(palette.textPrimary)
                if let c = line.caption {
                    Text(LoneWordGlue.shared.kept(line: c)).font(MekaType.caption).foregroundStyle(line.lit ? palette.accent : palette.textTertiary)
                }
            }
            .accessibilityElement(children: .combine)
            .accessibilityLabel(line.spoken)
            Spacer(minLength: 0)
        }
        .padding(.vertical, MekaSpace.xs)
        .padding(.horizontal, MekaSpace.xs)
    }
}
