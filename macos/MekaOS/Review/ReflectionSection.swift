@preconcurrency import MekaKit
import SwiftUI

/// Weekly reflection in Review on the Mac (V1, slice 1), like the Fold's: "Reflect on your week" — what went well, what
/// to drop, one thing that matters next week — each a multi-line field (Dictation works in it) with suggestions from the
/// week's facts a click adds; Save keeps it as the week's dated entry, can keep the went-well lines in Wins and make the
/// one thing's goal one of next week's goals. Open and lit from Sunday 18:00 through Monday; otherwise folded behind
/// "Reflect now". Earlier weeks are in "Your reflections". Only Strings and Bools cross to the core.
///
/// Motion: the form unfolds/folds on the expand spring (the chevron turns); a question's sheet slides in; an added idea dims; the
/// lines cross-fade; Save folds the form into the saved answers; the journal unfolds its weeks, staggered.
/// Reduce Motion: cross-fades.
struct ReflectionSection: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let reflection: ReflectionView
    let palette: MekaPalette
    /// Walk-through 2026-12-01 A16: whether the form shows, so "Done reviewing" steps back to an outline while it does.
    var onFormShown: (Bool) -> Void = { _ in }
    @State private var open = false
    @State private var editing = false
    @State private var wentWell = ""
    @State private var drop = ""
    @State private var matters = ""
    @State private var goalId: String?
    @State private var keepWins = true
    @State private var said: (week: Int64, said: CoreModel.ReflectionSaid)?
    @State private var journalOpen = false
    @State private var removed: (week: Int64, label: String)?
    @State private var asking: ReflectAsk?

    private var r: ReflectionView { reflection }
    private var folds: Bool { !r.saved && !r.skipped && !r.asking }
    private var formShown: Bool { (open || r.asking) && (!r.saved || editing) && !r.skipped }

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            VStack(alignment: .leading, spacing: MekaSpace.xs) {
                if ReflectionRules.shared.LABEL_OVER_TITLE { SectionLabel("Reflect", palette) }
                header
                Text(LoneWordGlue.shared.kept(line: r.line)).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                    .contentTransition(.opacity)
                    .animation(MekaMotion.appear(reduced: reduceMotion), value: r.line)
                Text(LoneWordGlue.shared.kept(line: r.facts)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    .fixedSize(horizontal: false, vertical: true)
                // Week board item (8), the Friday review: planned against done on the Board, and what kept slipping.
                if r.board.planned > 0 {
                    VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                        Text(LoneWordGlue.shared.kept(line: r.board.line)).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        if let slip = r.board.slippingLine {
                            Text(slip).font(MekaType.caption).foregroundStyle(reviewWarningInk(palette))
                        }
                    }
                    .fixedSize(horizontal: false, vertical: true)
                    .accessibilityElement(children: .combine)
                }
                if r.skipped {
                    Button("Reflect now") { model.skipReflection(false); open = true }
                        .buttonStyle(MekaPressStyle()).font(MekaType.itemMeta).foregroundStyle(palette.textPrimary)
                }
                if r.saved && !editing {
                    VStack(alignment: .leading, spacing: MekaSpace.xs) {
                        answer(r.wentWellPrompt, r.wentWell)
                        answer(r.dropPrompt, r.drop)
                        answer(r.mattersPrompt, r.matters)
                        Button("Edit") {
                            MekaHaptics.tick()
                            wentWell = r.wentWell; drop = r.drop; matters = r.matters
                            withAnimation(MekaMotion.expand(reduced: reduceMotion)) { editing = true }
                        }
                        .buttonStyle(MekaPressStyle()).font(MekaType.itemMeta).foregroundStyle(palette.textPrimary)
                    }
                    .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
                }
                if formShown {
                    form.transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
                }
                if let s = said, s.week == r.weekStart {
                    Text(LoneWordGlue.shared.kept(line: s.said.line)).font(MekaType.caption)
                        .foregroundStyle(s.said.refused ? reviewWarningInk(palette) : palette.textSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                        .contentTransition(.opacity)
                        .animation(MekaMotion.appear(reduced: reduceMotion), value: s.said)
                }
                whenRow
            }
            .padding(MekaSpace.m)
            .background(palette.surface, in: RoundedRectangle(cornerRadius: MekaRadius.l))
            .lightCardEdge(palette, radius: MekaRadius.l)
            // Walk-through 2026-12-20 A11 (g05 9): "Your reflections" and its weeks are one raised card
            // (ReviewRules.JOURNAL_IN_CARD), not a loose row under the reflection.
            if !r.journal.isEmpty || removed != nil {
                VStack(alignment: .leading, spacing: MekaSpace.xs) { journal }
                    .padding(.horizontal, CGFloat(ReviewRules.shared.SECTION_CARD_PAD_DP))
                    .padding(.vertical, MekaSpace.xs)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.l))
                    .lightCardEdge(palette, radius: MekaRadius.l)
                    .padding(.top, MekaSpace.xs)
            }
        }
        .padding(.top, MekaSpace.l)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: formShown)
        .animation(MekaMotion.expand(reduced: reduceMotion), value: r.saved)
        .onChange(of: r.weekStart) { reset() }
        .onChange(of: formShown, initial: true) { _, shown in onFormShown(shown) }
    }

    /// Slice 3, as a row since walk-through week 5 (A17): "Comes on Sundays" · a menu of the times (the core's choice
    /// sheet, each saying when its heads-up comes and where Later tonight puts it); choosing one moves the review card,
    /// its heads-up and the reflection on both apps, and says so under the card.
    private var whenRow: some View {
        let rules = ReflectionChoiceRules.shared
        let row = rules.row(start: r.startMinute)
        let sheet = rules.sheet(start: r.startMinute)
        let lit = sheet.choices.first(where: { $0.lit })?.name ?? ""
        return HStack(spacing: MekaSpace.xs) {
            Text(row.title).font(MekaType.body).foregroundStyle(palette.textPrimary)
            Spacer(minLength: MekaSpace.xs)
            Picker(row.title, selection: Binding(get: { lit }, set: { name in
                if let m = rules.named(start: r.startMinute, name: name)?.int32Value { setTime(Int(m)) }
            })) {
                ForEach(sheet.choices, id: \.name) { c in Text("\(c.label) · \(c.line)").tag(c.name) }
            }
            .labelsHidden().pickerStyle(.menu).fixedSize()
            .help(LoneWordGlue.shared.kept(line: sheet.note))
        }
        .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
        .accessibilityElement(children: .contain)
        .accessibilityLabel(row.spoken)
        .padding(.top, MekaSpace.xs)
    }

    private func setTime(_ minute: Int) {
        let week = r.weekStart
        Task {
            if let line = await model.setReviewTime(minute) {
                said = (week, CoreModel.ReflectionSaid(line: line, refused: false))
            }
        }
    }

    private func reset() {
        open = false; editing = false; wentWell = ""; drop = ""; matters = ""; goalId = nil; keepWins = true; asking = nil
    }

    @ViewBuilder
    private var header: some View {
        if folds {
            Button {
                MekaHaptics.tick()
                withAnimation(MekaMotion.expand(reduced: reduceMotion)) { open.toggle() }
            } label: {
                HStack {
                    Text(r.title).font(MekaType.itemTitle).foregroundStyle(palette.textPrimary)
                    Spacer()
                    Image(systemName: "chevron.right").foregroundStyle(palette.textPrimary)
                        .rotationEffect(.degrees(open ? 90 : 0))
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(MekaPressStyle())
            .accessibilityLabel(open ? "Fold the reflection" : "Reflect now")
        } else {
            Text(r.title).font(MekaType.itemTitle)
                // Walk-through 2026-12-06 A15: the asking title stays in the strong ink, never a second gold.
                .foregroundStyle(r.asking && ReviewPageGold.shared.ASKING_IS_GOLD ? palette.accent : palette.textPrimary)
                .animation(MekaMotion.appear(reduced: reduceMotion), value: r.asking)
        }
    }

    /// Walk-through 2026-12-01 A19: one row per question (what is written on the right, a sheet to write it), not three
    /// open boxes with chip rows under them; Also keep in Wins stays a checkbox in the page's ink.
    private var form: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            answerRow(r.wentWellPrompt, wentWell, r.wentWellHints.count, .wentWell)
            answerRow(r.dropPrompt, drop, r.dropHints.count, .drop)
            answerRow(r.mattersPrompt, matters, r.mattersHints.count, .matters)
            // Walk-through 2026-12-01 A16: a checkbox in the page's ink; Save is Review's one gold button while the form shows.
            Toggle("Also keep what went well in Wins", isOn: $keepWins)
                .toggleStyle(.checkbox)
                .font(MekaType.itemMeta)
                .foregroundStyle(palette.textSecondary)
                .padding(.top, MekaSpace.xs)
            HStack(spacing: MekaSpace.m) {
                Button(ReviewPageGold.shared.SAVE) { save() }
                    .buttonStyle(.borderedProminent)
                    .tint(palette.accent)
                    .keyboardShortcut(.return, modifiers: .command)
                if !r.saved {
                    Button("Skip this week") { model.skipReflection(true) }
                        .buttonStyle(MekaPressStyle()).font(MekaType.itemMeta).foregroundStyle(palette.textPrimary)
                }
            }
        }
        .sheet(item: $asking) { ask in answerSheet(ask) }
        .onAppear {
            if r.saved && wentWell.isEmpty && drop.isEmpty && matters.isEmpty {
                wentWell = r.wentWell; drop = r.drop; matters = r.matters
            }
        }
    }

    private func answerRow(_ prompt: String, _ text: String, _ ideas: Int, _ ask: ReflectAsk) -> some View {
        let row = ReflectAnswerRules.shared.row(prompt: prompt, text: text, ideas: Int32(ideas))
        return Button {
            MekaHaptics.tick()
            asking = ask
        } label: {
            // Walk-through 2026-12-06 A6 (g3a 1): the question over what's written, so a long question keeps the row's
            // width instead of wrapping beside "Not written · 4 ideas".
            HStack(spacing: MekaSpace.xs) {
                VStack(alignment: .leading, spacing: 0) {
                    Text(row.title).font(MekaType.body).foregroundStyle(palette.textPrimary)
                        .fixedSize(horizontal: false, vertical: true)
                    Text(row.value).font(MekaType.itemMeta).foregroundStyle(palette.textSecondary).lineLimit(2).truncationMode(.tail)
                        .fixedSize(horizontal: false, vertical: true) // week 10, A2 (g07 4): two lines, never "Shipped the relea…"
                }
                Spacer(minLength: MekaSpace.xs)
                Image(systemName: "chevron.right").font(MekaType.caption).foregroundStyle(palette.textTertiary)
            }
            .padding(.horizontal, MekaSpace.m).padding(.vertical, MekaSpace.xs)
            .frame(maxWidth: .infinity, minHeight: 32, alignment: .leading)
            .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
            .contentShape(Rectangle())
        }
        .buttonStyle(MekaPressStyle())
        .accessibilityLabel(row.spoken)
    }

    @ViewBuilder
    private func answerSheet(_ ask: ReflectAsk) -> some View {
        switch ask {
        case .wentWell:
            ReflectAnswerSheet(prompt: r.wentWellPrompt, initial: wentWell, hints: r.wentWellHints, palette: palette,
                               close: { asking = nil }) { t, _ in wentWell = t }
        case .drop:
            ReflectAnswerSheet(prompt: r.dropPrompt, initial: drop, hints: r.dropHints, palette: palette,
                               close: { asking = nil }) { t, _ in drop = t }
        case .matters:
            ReflectAnswerSheet(prompt: r.mattersPrompt, initial: matters, hints: r.mattersHints, palette: palette,
                               close: { asking = nil }) { t, g in matters = t; if let g { goalId = g } }
        }
    }

    private func save() {
        let w = wentWell, d = drop, m = matters, g = goalId, k = keepWins
        let week = r.weekStart
        Task {
            guard let s = await model.saveReflection(wentWell: w, drop: d, matters: m, goalId: g, keepWins: k) else { return }
            said = (week, s)
            if !s.refused { withAnimation(MekaMotion.expand(reduced: reduceMotion)) { editing = false; open = false } }
        }
    }

    @ViewBuilder
    private func answer(_ label: String, _ text: String) -> some View {
        let shown = ReflectionRules.shared.answerShown(text: text)
        if !shown.isEmpty {
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                Text(label).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                Text(shown).font(MekaType.body).foregroundStyle(palette.textPrimary).textSelection(.enabled)
            }
            .accessibilityElement(children: .combine)
        }
    }

    @ViewBuilder
    private var journal: some View {
        Button {
            MekaHaptics.tick()
            withAnimation(MekaMotion.expand(reduced: reduceMotion)) { journalOpen.toggle() }
        } label: {
            HStack {
                Text(r.journalTitle).font(MekaType.itemMeta).foregroundStyle(palette.textPrimary)
                Spacer()
                Image(systemName: "chevron.right").foregroundStyle(palette.textPrimary)
                    .rotationEffect(.degrees(journalOpen ? -90 : 0))
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(MekaPressStyle())
        .accessibilityLabel(journalOpen ? "Hide your reflections" : "Show your reflections")
        if let gone = removed {
            HStack {
                Text("Removed \(gone.label)").font(MekaType.caption).foregroundStyle(palette.textSecondary)
                Spacer()
                Button("Undo") {
                    model.removeReflection(gone.week, removed: false)
                    removed = nil
                }
                .mekaSlimPill(ReviewPageGold.shared.UNDO_IS_GOLD ? palette.accent : palette.textPrimary, fill: palette.surface)
            }
        }
        if journalOpen {
            VStack(alignment: .leading, spacing: MekaSpace.m) {
                ForEach(Array(r.journal.enumerated()), id: \.element.weekStart) { i, e in
                    VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                        HStack {
                            Text(e.label).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                            Spacer()
                            Button("Remove") {
                                removed = (e.weekStart, e.label)
                                model.removeReflection(e.weekStart, removed: true)
                            }
                            .mekaSlimPill(palette.textSecondary, fill: palette.surface)
                            .accessibilityLabel("Remove \(e.label)'s reflection")
                        }
                        VStack(alignment: .leading, spacing: MekaSpace.m) {
                            answer(ReflectionRules.shared.WENT_WELL, e.wentWell)
                            answer(ReflectionRules.shared.DROP_PROMPT, e.drop)
                            answer(ReflectionRules.shared.ONE_THING, e.matters)
                        }
                        .accessibilityElement(children: .combine)
                        .accessibilityLabel(e.spoken)
                    }
                    .staggeredAppear(i)
                }
            }
            .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
        }
    }
}

/// Which question's sheet is open on the reflection's form (walk-through 2026-12-01 A19).
private enum ReflectAsk: String, Identifiable {
    case wentWell, drop, matters
    var id: String { rawValue }
}

/// A question's sheet, the Mac twin of the Fold's `AnswerSheet` (walk-through 2026-12-01 A19): the question, a few lines
/// to write, IDEAS FROM YOUR WEEK one a row (a click puts it in as its own line, then it reads "✓" and is dimmed), the
/// note, Close · Done. Done hands the words (and, for the one thing, the picked idea's goal) back; Save keeps them. Only
/// Strings cross to the core. Motion: an added idea's colour animates (Reduce Motion: at once).
private struct ReflectAnswerSheet: View {
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let prompt: String
    let initial: String
    let hints: [ReflectionHint]
    let palette: MekaPalette
    let close: () -> Void
    let done: (String, String?) -> Void
    @State private var typed = ""
    @State private var goal: String?

    var body: some View {
        let rules = ReflectAnswerRules.shared
        let sheet = rules.sheet(prompt: prompt)
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(sheet.title).font(MekaType.nowTitle).foregroundStyle(palette.textPrimary)
            TextField(sheet.hint, text: $typed, axis: .vertical)
                .lineLimit(3...8)
                .textFieldStyle(.roundedBorder)
                .accessibilityLabel(sheet.spokenHint)
            if !hints.isEmpty {
                Text(rules.IDEAS).font(MekaType.sectionLabel).foregroundStyle(palette.textTertiary).padding(.top, MekaSpace.xs)
                ForEach(hints, id: \.text) { h in
                    let added = rules.added(text: typed, idea: h.text)
                    Button {
                        MekaHaptics.tick()
                        typed = ReflectionRules.shared.withHint(field: typed, hint: h.text)
                        if let g = h.goalId { goal = g }
                    } label: {
                        Text(rules.ideaLabel(text: typed, idea: h.text))
                            .font(MekaType.body)
                            .foregroundStyle(added ? palette.textTertiary : palette.textPrimary)
                            .frame(maxWidth: .infinity, minHeight: 32, alignment: .leading)
                            .padding(.horizontal, MekaSpace.m)
                            .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(MekaPressStyle())
                    .disabled(added)
                    .accessibilityLabel(rules.ideaSpoken(text: typed, idea: h.text))
                    .animation(MekaMotion.appear(reduced: reduceMotion), value: added)
                }
            }
            Text(LoneWordGlue.shared.kept(line: sheet.note)).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                .fixedSize(horizontal: false, vertical: true)
            HStack {
                Spacer()
                Button(GoalAddRules.shared.CLOSE, action: close).keyboardShortcut(.cancelAction)
                Button(sheet.addLabel) {
                    let t = typed, g = goal
                    MekaHaptics.light()
                    done(t, g)
                    close()
                }
                .keyboardShortcut(.defaultAction)
                .disabled(!rules.canDone(typed: typed))
            }
        }
        .padding(MekaSpace.l)
        .frame(width: 460)
        .background(palette.surface)
        .onAppear { typed = initial }
    }
}
