import AppKit
@preconcurrency import MekaKit
import SwiftUI
import UniformTypeIdentifiers

/// Goals' STUDY section on the Mac (study plan, slice 1), like the Fold's StudySection: one row per course (its ring
/// with the percentage, the name, "5 of 24 lessons · about 18 h left" and the next lesson), a click opening the
/// course's sheet ([StudySheet]); then the "+ Add course" row opening [CourseAddSheet] (the new course opens). A course removed in its sheet comes
/// back with Undo here for a few seconds.
struct StudySection: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let palette: MekaPalette
    @State private var adding = false
    @State private var said: CoreModel.StudySaid?
    @State private var openId: String?
    @State private var removed: CoreModel.TripUndo?

    var body: some View {
        let courses = model.study?.courses ?? []
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            SectionLabel(StudyRules.shared.SECTION, palette)
            ForEach(courses, id: \.id) { c in
                Button {
                    MekaHaptics.light()
                    openId = c.id
                } label: {
                    HStack(spacing: MekaSpace.m) {
                        StudyRing(fraction: Double(c.fraction), label: "\(c.pct)", size: 40, width: 4, sub: nil, palette: palette, gold: GoalsPageGold.shared.RING_IS_GOLD)
                        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                            Text(c.title).font(MekaType.itemTitle).foregroundStyle(palette.textPrimary)
                            // A22: "Next: Pivot tables · Module 2: Core skills" breaks at its dot where it wraps.
                            DotListText(text: c.line, style: .caption).foregroundStyle(palette.textSecondary)
                            if let next = c.next {
                                DotListText(text: next, style: .caption).foregroundStyle(c.allDone ? palette.success : palette.textTertiary)
                            }
                        }
                        Spacer(minLength: MekaSpace.xs)
                        Image(systemName: "chevron.right").foregroundStyle(palette.goalsInk(GoalsPageGold.shared.LINK_IS_GOLD))
                    }
                    .padding(.vertical, MekaSpace.xs)
                    .contentShape(Rectangle())
                }
                .buttonStyle(MekaPressStyle())
                .accessibilityLabel("Open \(c.spoken)")
                .transition(.opacity)
            }
            if let removed {
                HStack(alignment: .firstTextBaseline, spacing: MekaSpace.xs) {
                    Text(removed.line).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    Spacer()
                    Button("Undo") {
                        let token = removed.token
                        self.removed = nil
                        model.undoStudyRemoval(token)
                    }
                    .buttonStyle(MekaPressStyle())
                    .font(MekaType.caption)
                    .foregroundStyle(palette.goalsInk(GoalsPageGold.shared.LINK_IS_GOLD))
                    .accessibilityLabel("Undo: \(removed.line)")
                }
                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
                .task(id: removed) {
                    try? await Task.sleep(for: .milliseconds(TripRules.shared.UNDO_MS))
                    if !Task.isCancelled { withAnimation(MekaMotion.appear(reduced: reduceMotion)) { self.removed = nil } }
                }
            }
            // Walk-through week 5, A17: "+ Add course" is a row opening a sheet, not an open box on the page.
            GoalAddRowButton(row: GoalAddRules.shared.courseRow, palette: palette, gold: GoalsPageGold.shared.ADD_ROW_IS_GOLD) { adding = true }
                .padding(.top, MekaSpace.xs)
            if said?.refused == true {
                Text(said?.line ?? "")
                    .font(MekaType.caption)
                    .foregroundStyle(palette.goalsInk(GoalsPageGold.shared.REFUSED_IS_GOLD))
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        .sheet(isPresented: $adding) {
            CourseAddSheet(palette: palette, close: { adding = false }) { name in
                Task {
                    let r = await model.addStudyCourse(name)
                    said = r
                    if let id = r?.courseId { openId = id }
                }
            }
        }
        .animation(MekaMotion.replan(reduced: reduceMotion), value: courses.map(\.id))
        .animation(MekaMotion.appear(reduced: reduceMotion), value: removed)
        .sheet(isPresented: Binding(get: { openId != nil }, set: { if !$0 { openId = nil } })) {
            if let id = openId {
                StudySheet(courseId: id, palette: palette, onClose: { openId = nil }, onRemoved: { removed = $0 })
            }
        }
        // One-tap course import: the course Add just made opens here.
        .onChange(of: model.studyOpenRequest, initial: true) { _, id in
            guard let id else { return }
            openId = id
            model.studyOpenRequest = nil
        }
    }
}

/// Study's course sheet on the Mac (walk-through week 5, A17), like the Fold's: the name with an example, the note,
/// Close · Add (disabled until the name is one a course keeps). Add hands the name on and closes at once.
struct CourseAddSheet: View {
    let palette: MekaPalette
    let close: () -> Void
    let add: (String) -> Void
    @State private var title = ""

    var body: some View {
        let sheet = GoalAddRules.shared.courseSheet
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(sheet.title).font(MekaType.nowTitle).foregroundStyle(palette.textPrimary)
            TextField(sheet.hint, text: $title).textFieldStyle(.roundedBorder).onSubmit(save)
                .accessibilityLabel(sheet.spokenHint)
            Text(sheet.note).font(MekaType.caption).foregroundStyle(palette.textTertiary).fixedSize(horizontal: false, vertical: true)
            HStack {
                Spacer()
                Button(GoalAddRules.shared.CLOSE, action: close).keyboardShortcut(.cancelAction)
                Button(sheet.addLabel, action: save).keyboardShortcut(.defaultAction)
                    .disabled(!GoalAddRules.shared.canAddCourse(title: title))
            }
        }
        .padding(MekaSpace.l)
        .frame(width: 420)
    }

    private func save() {
        guard let name = GoalAddRules.shared.courseName(title: title) else { return }
        add(name)
        close()
    }
}

/// One-tap course import on the Mac: the card at the top of Goals after a navilife://study/import link was opened.
/// "ADD A COURSE", the question ("Add Data analytics · 10 modules · 38 lessons?") and Add · Cancel; a link that can't
/// be read shows its plain line and Close. Nothing is written before Add, which opens the new course's sheet.
struct StudyImportCard: View {
    @Environment(CoreModel.self) private var model
    let offer: StudyImportOffer
    let palette: MekaPalette

    var body: some View {
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            Text(StudyImportRules.shared.LABEL)
                .font(MekaType.cardLabel).tracking(MekaType.cardLabelTracking)
                .foregroundStyle(palette.textSecondary)
            Text(LoneWordGlue.shared.measured(line: offer.line))
                .font(MekaType.body)
                .foregroundStyle(palette.goalsInk(!offer.ok && GoalsPageGold.shared.REFUSED_IS_GOLD))
                .fixedSize(horizontal: false, vertical: true)
                .accessibilityLabel(offer.spoken)
            if offer.ok {
                Text(StudyImportRules.shared.NOTE).font(MekaType.caption).foregroundStyle(palette.textTertiary)
            }
            HStack(spacing: MekaSpace.xs) {
                if offer.ok {
                    Button(StudyImportRules.shared.ADD) { Task { await model.addStudyImport() } }
                        .buttonStyle(MekaPressStyle())
                        .font(MekaType.itemMeta)
                        .foregroundStyle(palette.goalsInk(GoalsPageGold.shared.importAddIsGold(offer: offer)))
                        .keyboardShortcut(.defaultAction)
                        .accessibilityLabel("Add \(offer.title)")
                }
                Button(offer.ok ? StudyImportRules.shared.CANCEL : StudyImportRules.shared.CLOSE) { model.cancelStudyImport() }
                    .buttonStyle(MekaPressStyle())
                    .font(MekaType.itemMeta).foregroundStyle(palette.textSecondary)
                    .keyboardShortcut(.cancelAction)
                Spacer()
            }
        }
        .padding(MekaSpace.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: MekaRadius.m).fill(palette.surface))
        .lightCardEdge(palette)
        .accessibilityElement(children: .contain)
    }
}

/// A progress ring that sweeps round from the top on appear and glides on a change; the number inside.
struct StudyRing: View {
    @Environment(\.mekaReduceMotion) private var reduceMotion
    @Environment(\.colorScheme) private var ringScheme
    let fraction: Double
    let label: String
    let size: CGFloat
    let width: CGFloat
    let sub: String?
    let palette: MekaPalette
    /// False on Goals, whose one gold is another button (GoalsPageGold).
    var gold: Bool = true
    @State private var shown = false

    var body: some View {
        ZStack {
            // Walk-through 2026-11-15, A21: the empty ring's track in the bars' ink, seen in Light.
            Circle().stroke(palette.barTrack(dark: ringScheme == .dark), lineWidth: width)
            Circle().trim(from: 0, to: CGFloat(shown || reduceMotion ? min(max(fraction, 0), 1) : 0))
                .stroke(palette.goalsInk(gold), style: StrokeStyle(lineWidth: width, lineCap: .round))
                .rotationEffect(.degrees(-90))
                .animation(MekaMotion.appear(reduced: reduceMotion), value: fraction)
                .animation(MekaMotion.appear(reduced: reduceMotion), value: shown)
            VStack(spacing: 0) {
                Text(label).font(sub == nil ? MekaType.caption : MekaType.nowTitle)
                    .foregroundStyle(sub == nil ? palette.textSecondary : palette.textPrimary)
                    .monospacedDigit()
                    .contentTransition(.numericText())
                if let sub {
                    Text(sub).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                }
            }
        }
        .frame(width: size, height: size)
        .onAppear { shown = true }
    }
}

/// Goals → Study → a course on the Mac (study plan, slice 1), like the Fold's StudyPane: the big ring with the share
/// done, the name, "5 of 24 lessons · about 18 h left" and the next lesson; LESSONS with the outline field (paste the
/// course outline: one lesson a line, "Module 2: Core skills" starts a module, "45 min" its length; ⌘↩ adds) and each
/// module folding on a click with its count, its lessons in course order. A tick shows at once and moves the ring,
/// then is written; right-click → Remove, with Undo. Remove course at the foot (Undo on Goals). Synced with the Fold.
///
/// Motion: the header and lessons stagger in; the ring sweeps round on appear and glides on a tick; modules fold on
/// the expand spring with the chevron turning; a lesson's ring draws its check and the title fades; the line under the
/// field cross-fades. Reduce Motion: cross-fades.
struct StudySheet: View {
    @Environment(CoreModel.self) private var model
    @Environment(\.mekaReduceMotion) private var reduceMotion
    let courseId: String
    let palette: MekaPalette
    let onClose: () -> Void
    let onRemoved: (CoreModel.TripUndo) -> Void
    @State private var outline = ""
    /// Study beside its mockup: the dashed "+ Add lessons" row was clicked (the field opens at the foot of LESSONS).
    @State private var addTapped = false
    @State private var said: CoreModel.StudySaid?
    /// Slice 3: the line a screenshot's read left under the field ("Reading the picture on this Mac…", "Read 14 lessons…").
    @State private var scanned: String?
    @State private var removed: CoreModel.TripUndo?
    /// What this sheet ticked, until the view says the same.
    @State private var pending: [String: Bool] = [:]
    /// Modules opened or folded by hand; untouched, the first not yet done is open.
    @State private var opened: [String: Bool] = [:]
    /// Slice 2a: the plan's chips clicked here, worked out at once until the view says the same.
    @State private var tapFinish: Int64?
    @State private var tapSession: Int32?
    @State private var tapSlots: [String: Bool] = [:]
    /// Study fixes: the lesson or module being renamed (and the typed name), the module "+ Add lesson" is open on, the new
    /// module's fields, what a Delete is asking about, and Recently deleted unfolded.
    @State private var renameId: String?
    @State private var renameModule: String?
    @State private var renameText = ""
    @State private var addInto: String?
    @State private var addText = ""
    @State private var addingModule = false
    @State private var moduleName = ""
    @State private var moduleLessons = ""
    @State private var asking: StudyAsk?
    @State private var showDeleted = false
    /// Plan a lesson for a day: the chip picked here ("" = not planned), shown at once until the write is in.
    @State private var plannedTap: [String: String] = [:]
    /// Study fixes (3) slice 3: the lessons picked under "Select several" (nil when not selecting), the lessons a
    /// "Pick a day…" field is open for, and the day it shows.
    @State private var selecting: Set<String>?
    @State private var picking: [String]?
    @State private var pickDate = Date()
    /// Drag to reorder (2026-10-28): the lesson id or module key a drag is over (it tints raised).
    @State private var dropOn: String?
    /// Slice 2b part 2, THIS WEEK: a row's Start or Done clicked here (with the lessons it had then), shown at once until
    /// the view says the same or the row's lessons change; Done's line with Undo.
    @State private var weekTap: [String: (state: String, ids: [String])] = [:]
    @State private var sessionDone: CoreModel.TripUndo?
    /// Slice 2b rest: "Nudge me 10 minutes before" clicked here, shown at once until the view says the same.
    @State private var tapNudge: Bool?
    /// Slice 2b rest: "Sunday check-in" clicked here, the same way.
    @State private var tapCheckin: Bool?
    private static let lessonDrag = "study-lesson:"
    private static let moduleDrag = "study-module:"

    /// What a Delete confirm is about: a lesson (its id), a module (its name) or the course; [question] is the core's line.
    struct StudyAsk: Identifiable, Equatable {
        enum Kind { case lesson, module, course }
        let kind: Kind
        let key: String
        let question: String
        var id: String { "\(kind)-\(key)" }
    }

    var body: some View {
        let c = model.study?.course(id: courseId)
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            // Walk-through 2026-12-06 A15: the page's one gold is the next session's button (StudyPageGold); the back
            // link reads in the page's ink.
            Button("‹ Goals and habits", action: onClose)
                .buttonStyle(MekaPressStyle())
                .font(MekaType.itemMeta)
                .foregroundStyle(studyInk(StudyPageGold.shared.LINK_IS_GOLD))
                .keyboardShortcut(.cancelAction)
                .accessibilityLabel("Back to Goals and habits")
            if let c {
                content(c)
            } else {
                Text(StudyRules.shared.GONE).font(MekaType.body).foregroundStyle(palette.textSecondary)
            }
        }
        .padding(MekaSpace.l)
        .frame(width: 520, alignment: .topLeading)
        .background(palette.surface)
        .onChange(of: model.study) { _, v in
            guard let c = v?.course(id: courseId) else { pending = [:]; return }
            var shown: [String: Bool] = [:]
            for m in c.modules { for l in m.lessons { shown[l.id] = l.done } }
            pending = pending.filter { id, done in shown[id] != nil && shown[id] != done }
            let i = c.planInput
            if let f = tapFinish, i.finishByDay?.int64Value == f { tapFinish = nil }
            if let m = tapSession, i.sessionMins == m { tapSession = nil }
            tapSlots = tapSlots.filter { key, on in i.slots.contains(key) != on }
            var rows: [String: StudyWeekRow] = [:]
            for r in c.week { rows[r.key] = r }
            weekTap = weekTap.filter { key, t in
                guard let r = rows[key] else { return false }
                return r.state.name != t.state && r.lessonIds == t.ids
            }
            if tapNudge == c.nudge { tapNudge = nil }
            if tapCheckin == c.checkin { tapCheckin = nil }
        }
    }

    /// The plan card for [c], with any choice clicked here applied (the same rules the core runs).
    private func plan(_ c: StudyCourseView) -> StudyPlanView {
        if tapFinish == nil && tapSession == nil && tapSlots.isEmpty { return c.plan }
        return StudyRules.shared.plan(i: input(c))
    }

    /// The plan's input with any choice clicked here applied (week 5 A17: the plan's menus read it for what's chosen).
    private func input(_ c: StudyCourseView) -> StudyPlanInput {
        var i = c.planInput
        if let f = tapFinish, i.finishByDay?.int64Value != f { i = i.withFinish(day: f) }
        if let m = tapSession { i = i.withSession(mins: m) }
        for (key, on) in tapSlots { i = i.withSlot(key: key, on: on) }
        return i
    }

    private func isDone(_ l: StudyLessonRow) -> Bool { pending[l.id] ?? l.done }

    @ViewBuilder
    private func content(_ c: StudyCourseView) -> some View {
        let lessons = c.modules.flatMap { $0.lessons }
        let done = lessons.filter { isDone($0) }.count
        let total = lessons.count
        let pct = total == 0 ? 0 : (done * 100 + total / 2) / total
        let p = plan(c)
        HStack(spacing: MekaSpace.l) {
            StudyRing(fraction: total == 0 ? 0 : Double(done) / Double(total), label: "\(pct)%", size: 96, width: 8, sub: "done", palette: palette)
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                Text(c.title).font(MekaType.upNextTitle).foregroundStyle(palette.textPrimary)
                DotListText(text: c.line, style: .caption).foregroundStyle(palette.textSecondary)
                if let next = c.next {
                    DotListText(text: next, style: .captionStrong).foregroundStyle(c.allDone ? palette.success : studyInk(StudyPageGold.shared.NEXT_IS_GOLD))
                }
                if let status = p.status {
                    Text(status).font(MekaType.caption).foregroundStyle(p.behind ? studyInk(StudyPageGold.shared.BEHIND_IS_GOLD) : palette.success)
                        .contentTransition(.opacity)
                }
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(c.title), \(pct) percent done, \(c.line)" + (p.status.map { ", \($0)" } ?? ""))
        .staggeredAppear(0)
        if total > 0 && !c.allDone {
            planCard(c, p).padding(.top, MekaSpace.m).staggeredAppear(1)
        }
        if !c.week.isEmpty {
            weekCard(c.week, label: c.weekLabel, nudge: tapNudge ?? c.nudge, checkin: tapCheckin ?? c.checkin).padding(.top, MekaSpace.m).staggeredAppear(1)
        }
        SectionLabel("Lessons", palette).padding(.top, MekaSpace.l).staggeredAppear(1)
        // Study beside its mockup: the course's lines stay under LESSONS; the outline field waits behind the dashed
        // "+ Add lessons" row at the foot of the list (StudyBesideRules.fieldOpen).
        if let said, !fieldOpen(c) {
            Text(said.line).font(MekaType.caption)
                .foregroundStyle(said.refused ? palette.accent : palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
                .transition(.opacity)
        }
        if let removed {
            HStack(alignment: .firstTextBaseline, spacing: MekaSpace.xs) {
                Text(removed.line).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                Spacer()
                Button("Undo") {
                    let token = removed.token
                    self.removed = nil
                    model.undoStudyRemoval(token)
                }
                .buttonStyle(MekaPressStyle())
                .font(MekaType.caption)
                .foregroundStyle(studyInk(StudyPageGold.shared.LINK_IS_GOLD))
                .accessibilityLabel("Undo: \(removed.line)")
            }
            .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            .task(id: removed) {
                try? await Task.sleep(for: .milliseconds(TripRules.shared.UNDO_MS))
                if !Task.isCancelled { withAnimation(MekaMotion.appear(reduced: reduceMotion)) { self.removed = nil } }
            }
        }
        if let picked = selecting { selectBar(picked) }
        if let ids = picking { pickRow(ids) }
        let firstOpen = c.modules.first { m in m.lessons.contains { !isDone($0) } }?.key
        ScrollView {
            VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                if c.modules.isEmpty {
                    Text(StudyRules.shared.EMPTY_COURSE).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                        .fixedSize(horizontal: false, vertical: true)
                        .padding(.top, MekaSpace.xs)
                }
                let names = c.modules.map { $0.name }
                let keys = c.modules.map { $0.key }
                ForEach(Array(c.modules.enumerated()), id: \.element.key) { i, m in
                    module(m, open: opened[m.key] ?? (m.key == firstOpen), names: names, index: i, keys: keys)
                }
                addModuleRow
                addLessons(c).padding(.top, MekaSpace.xs)
                if !c.deleted.isEmpty { deletedSection(c.deleted) }
                Text(StudyRules.shared.NOTE + " Right-click a lesson or a module to rename, move or delete it; drag one onto another to change the order.")
                    .font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.top, MekaSpace.m)
                Button("Remove course") {
                    asking = StudyAsk(kind: .course, key: courseId, question: StudyRules.shared.confirmRemoveCourse(title: c.title, n: Int32(c.total)))
                }
                .buttonStyle(MekaPressStyle())
                .font(MekaType.itemMeta)
                .foregroundStyle(palette.critical)
                .accessibilityLabel("Remove \(c.title) and its lessons")
            }
            .animation(MekaMotion.expand(reduced: reduceMotion), value: pending)
            .animation(MekaMotion.expand(reduced: reduceMotion), value: opened)
            .animation(MekaMotion.expand(reduced: reduceMotion), value: renameId)
            .animation(MekaMotion.expand(reduced: reduceMotion), value: addInto)
            .animation(MekaMotion.expand(reduced: reduceMotion), value: showDeleted)
        }
        .frame(maxHeight: 420)
        .confirmationDialog(asking?.question ?? "", isPresented: Binding(get: { asking != nil }, set: { if !$0 { asking = nil } }), presenting: asking) { a in
            Button(a.kind == .course ? "Remove" : StudyRules.shared.DELETE, role: .destructive) { confirm(a) }
            Button(StudyRules.shared.CANCEL, role: .cancel) { asking = nil }
        }
    }

    /// Plans `ids` for `key` (a chip's key: an epoch day, or Not planned), shown at once, the core's line after.
    private func planKey(_ ids: [String], key: String, label: String) {
        guard !ids.isEmpty else { return }
        for id in ids { plannedTap[id] = label }
        let day = Int64(key)
        Task {
            let line: String?
            if ids.count == 1 { line = await model.planStudyLesson(ids[0], key: key) } else { line = await model.planStudyLessons(ids, day: day) }
            if let line { said = CoreModel.StudySaid(line: line, refused: false, courseId: nil) }
            for id in ids { plannedTap[id] = nil }
        }
    }

    /// Study fixes (3) slice 3: "3 lessons selected", Plan for… (the week, Pick a day…, Not planned) and Cancel.
    private func selectBar(_ picked: Set<String>) -> some View {
        HStack(spacing: MekaSpace.xs) {
            Text(StudyRules.shared.selectedLine(n: Int32(picked.count))).font(MekaType.itemMeta).foregroundStyle(palette.textPrimary)
                .contentTransition(.opacity)
            Spacer()
            // Walk-through 2026-12-01 A19: one Plan for menu, each choice saying where the lessons then show (the
            // Fold's sheet's words, from the core).
            let sheet = StudyLessonChoiceRules.shared.selectSheet(n: Int32(max(picked.count, 1)), today: model.todayEpochDay)
            Menu("\(StudyRules.shared.PLAN_FOR) · \(StudyLessonChoiceRules.shared.selectRow(n: Int32(picked.count)).value)") {
                ForEach(sheet.choices, id: \.name) { choice in
                    let key = choice.name
                    let label = key == StudyRules.shared.NOT_PLANNED_KEY ? "" : choice.label
                    Button("\(choice.label) · \(choice.line)") {
                        let ids = Array(picked)
                        if key == StudyRules.shared.PICK_KEY {
                            pickDate = CoreModel.date(ofEpochDay: model.todayEpochDay + Int64(StudyRules.shared.PLAN_DAYS))
                            picking = ids
                        } else {
                            planKey(ids, key: key, label: label)
                            selecting = nil
                        }
                    }
                }
            }
            .fixedSize()
            .disabled(picked.isEmpty)
            Button(StudyRules.shared.CANCEL) { selecting = nil; picking = nil }
                .buttonStyle(MekaPressStyle())
                .font(MekaType.itemMeta)
                .foregroundStyle(studyInk(StudyPageGold.shared.LINK_IS_GOLD))
                .accessibilityLabel("Stop selecting")
        }
        .padding(MekaSpace.xs)
        .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
        .lightCardEdge(palette)
        .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
    }

    /// Study fixes (3) slice 3: Pick a day… for `ids`: a date from today to a year ahead, then Plan.
    private func pickRow(_ ids: [String]) -> some View {
        let today = model.todayEpochDay
        let range = CoreModel.date(ofEpochDay: today)...CoreModel.date(ofEpochDay: today + Int64(StudyRules.shared.PICK_MAX_DAYS))
        return HStack(spacing: MekaSpace.xs) {
            DatePicker(StudyRules.shared.PLAN_FOR, selection: $pickDate, in: range, displayedComponents: .date)
                .datePickerStyle(.field)
                .fixedSize()
            Spacer()
            Button("Plan") {
                let day = CoreModel.epochDay(of: pickDate)
                picking = nil
                guard StudyRules.shared.plannable(day: day, today: today) else {
                    said = CoreModel.StudySaid(line: StudyRules.shared.PICK_REFUSED, refused: true, courseId: nil)
                    return
                }
                planKey(ids, key: String(day), label: StudyRules.shared.plannedLabel(day: day, today: today))
                selecting = nil
            }
            .buttonStyle(MekaPressStyle())
            .font(MekaType.captionStrong)
            .foregroundStyle(palette.accent)
            Button(StudyRules.shared.CANCEL) { picking = nil }
                .buttonStyle(MekaPressStyle())
                .font(MekaType.caption)
                .foregroundStyle(palette.textSecondary)
        }
        .padding(MekaSpace.xs)
        .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
        .lightCardEdge(palette)
        .transition(.opacity)
    }

    /// The confirm said yes: only now is anything deleted (with Undo, and Recently deleted for lessons).
    private func confirm(_ a: StudyAsk) {
        asking = nil
        let key = a.key
        let course = courseId
        Task {
            switch a.kind {
            case .lesson: if let u = await model.removeStudyLesson(key) { removed = u }
            case .module: if let u = await model.removeStudyModule(course, module: key) { removed = u }
            case .course:
                if let u = await model.removeStudyCourse(course) {
                    onRemoved(u)
                    onClose()
                }
            }
        }
    }

    /// "+ Add module": its name, then its first lessons (one a line).
    @ViewBuilder
    private var addModuleRow: some View {
        Button(StudyRules.shared.ADD_MODULE) { addingModule.toggle() }
            .buttonStyle(MekaPressStyle())
            .font(MekaType.itemMeta)
            .foregroundStyle(studyInk(StudyPageGold.shared.ADD_ROW_IS_GOLD))
            .padding(.top, MekaSpace.xs)
            .accessibilityLabel("Add a module")
        if addingModule {
            VStack(alignment: .leading, spacing: MekaSpace.xs) {
                TextField(StudyRules.shared.ADD_MODULE_HINT, text: $moduleName).textFieldStyle(.roundedBorder)
                TextField(StudyRules.shared.ADD_MODULE_LESSONS_HINT, text: $moduleLessons, axis: .vertical)
                    .lineLimit(1...6)
                    .textFieldStyle(.roundedBorder)
                Button("Add module") {
                    let name = moduleName
                    let text = moduleLessons
                    let course = courseId
                    Task {
                        let r = await model.addStudyModule(course, name: name, text)
                        said = r
                        if let r, !r.refused { moduleName = ""; moduleLessons = ""; addingModule = false }
                    }
                }
                .buttonStyle(MekaPressStyle())
                .font(MekaType.captionStrong)
                .foregroundStyle(palette.accent)
            }
            .transition(.opacity)
        }
    }

    /// Recently deleted, folded: each lesson with "From <module>" and Restore.
    @ViewBuilder
    private func deletedSection(_ rows: [StudyDeletedRow]) -> some View {
        Button {
            MekaHaptics.tick()
            showDeleted.toggle()
        } label: {
            HStack {
                Text("\(StudyRules.shared.RECENT_LABEL) · \(rows.count)").font(MekaType.caption).foregroundStyle(palette.textSecondary)
                Spacer()
                Image(systemName: "chevron.down").font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    .rotationEffect(.degrees(showDeleted ? 180 : 0))
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(MekaPressStyle())
        .padding(.top, MekaSpace.m)
        .accessibilityLabel("\(StudyRules.shared.RECENT_LABEL), \(rows.count)")
        if showDeleted {
            ForEach(rows, id: \.id) { d in
                HStack(spacing: MekaSpace.xs) {
                    VStack(alignment: .leading, spacing: 0) {
                        Text(d.title).font(MekaType.body).foregroundStyle(palette.textSecondary)
                        Text(d.line).font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    }
                    Spacer()
                    let id = d.id
                    Button(StudyRules.shared.RESTORE) { model.restoreStudyLesson(id) }
                        .buttonStyle(MekaPressStyle())
                        .font(MekaType.captionStrong)
                        .foregroundStyle(studyInk(StudyPageGold.shared.LINK_IS_GOLD))
                        .accessibilityLabel("Restore \(d.title)")
                }
                .padding(.leading, MekaSpace.m)
                .transition(.opacity)
            }
        }
    }

    /// YOUR PLAN (slice 2a), like the Fold's: Finish by, Each session and When you can study as menus (week 5 A17: they
    /// were chip rows), then sessions a week, whether it fits and Obi's line. A choice shows at once; the lines cross-fade.
    @ViewBuilder
    private func planCard(_ c: StudyCourseView, _ p: StudyPlanView) -> some View {
        let id = c.id
        VStack(alignment: .leading, spacing: MekaSpace.xs) {
            SectionLabel(StudyRules.shared.PLAN, palette)
            // Walk-through week 5, A17: each choice is one menu saying what's chosen ("Finish by: Mon 7 Dec"), as the
            // Fold's rows and sheets, not a row of chips; When you can study is a menu of ticks (several may be picked).
            let choices = StudyPlanChoiceRules.shared
            let i = input(c)
            menu(choices.finishSheet(i: i)) { name in
                guard let day = choices.finishNamed(name: name)?.int64Value, day != i.finishByDay?.int64Value else { return }
                let before = tapFinish
                tapFinish = day
                Task { if !(await model.setStudyFinish(id, day: day)) { tapFinish = before } }
            }
            menu(choices.sessionSheet(i: i)) { name in
                guard let mins = choices.sessionNamed(name: name)?.int32Value, mins != i.sessionMins else { return }
                let before = tapSession
                tapSession = mins
                Task { if !(await model.setStudySession(id, mins: mins)) { tapSession = before } }
            }
            slotsMenu(choices.slotsSheet(i: i), row: choices.slotsRow(i: i)) { key, on in
                tapSlots[key] = on
                Task { if !(await model.setStudySlot(id, key: key, on: on)) { tapSlots[key] = nil } }
            }
            if let perWeek = p.perWeek {
                // Walk-through 2026-11-22 A12: the side line goes under "2 sessions a week", whole, when it doesn't fit beside it.
                ViewThatFits(in: .horizontal) {
                    HStack(alignment: .firstTextBaseline, spacing: MekaSpace.xs) {
                        Text(perWeek).font(MekaType.nowTitle).foregroundStyle(studyInk(StudyPageGold.shared.PER_WEEK_IS_GOLD)).contentTransition(.numericText())
                        if let sub = p.perWeekSub { Text(sub).font(MekaType.caption).foregroundStyle(palette.textSecondary).fixedSize() }
                    }
                    VStack(alignment: .leading, spacing: MekaSpace.xxs) {
                        Text(perWeek).font(MekaType.nowTitle).foregroundStyle(studyInk(StudyPageGold.shared.PER_WEEK_IS_GOLD)).contentTransition(.numericText())
                        if let sub = p.perWeekSub { Text(sub).font(MekaType.caption).foregroundStyle(palette.textSecondary) }
                    }
                }
            }
            if let fit = p.fit {
                Text(fit).font(MekaType.caption)
                    .foregroundStyle(p.fits ? palette.success : (p.perWeek == nil ? palette.textTertiary : studyInk(StudyPageGold.shared.PER_WEEK_IS_GOLD)))
                    .fixedSize(horizontal: false, vertical: true)
                    .contentTransition(.opacity)
            }
            // Slice 2b: lessons he hasn't planned, suggested for his next sessions.
            if let suggested = c.suggested {
                Text(suggested).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    .fixedSize(horizontal: false, vertical: true)
                    .contentTransition(.opacity)
            }
            // Walk-through 2026-12-01 A15 (g4b 6): "1 h sessions fit every lesson" takes him there in one click, a quiet
            // accent action like the Fold's, gone once the plan's sessions are that long.
            if let fits = c.fitsAll?.int32Value, fits > input(c).sessionMins {
                let label = StudyAutoRules.shared.useLabel(mins: fits)
                Button(label) {
                    let before = tapSession
                    tapSession = fits
                    Task { if !(await model.setStudySession(id, mins: fits)) { tapSession = before } }
                }
                .buttonStyle(MekaPressStyle())
                .font(MekaType.captionStrong)
                // Walk-through 2026-12-06 A15: gold only while no session in the week waits to start.
                .foregroundStyle(studyInk(StudyPageGold.shared.goldNamed(states: weekStates(c.week), fitShown: true) == StudyPageGold.Gold.fit))
                .accessibilityLabel("\(label), so every lesson fits its session")
                .transition(.opacity)
            }
            if let obi = p.obi {
                HStack(alignment: .top, spacing: MekaSpace.xs) {
                    Circle().fill(RadialGradient(colors: [palette.accent.opacity(0.9), palette.accent.opacity(0.45)], center: .center, startRadius: 0, endRadius: 8))
                        .frame(width: 16, height: 16)
                    Text(obi).font(MekaType.caption).foregroundStyle(palette.textSecondary).fixedSize(horizontal: false, vertical: true)
                }
                .padding(.horizontal, MekaSpace.m)
                .padding(.vertical, MekaSpace.xs)
                .background(palette.surfaceRaised, in: RoundedRectangle(cornerRadius: MekaRadius.m))
                .lightCardEdge(palette)
                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
            }
        }
        .padding(MekaSpace.m)
        .background(palette.background, in: RoundedRectangle(cornerRadius: MekaRadius.l))
        .animation(MekaMotion.appear(reduced: reduceMotion), value: p.spoken)
    }

    /// THIS WEEK (slice 2b part 2), like the Fold's: one row a day with its time, lessons, where, and Start → Done →
    /// a quiet green Done. A click shows at once; the fill glides and the lines cross-fade.
    @ViewBuilder
    private func weekCard(_ rows: [StudyWeekRow], label: String, nudge: Bool, checkin: Bool) -> some View {
        VStack(alignment: .leading, spacing: MekaSpace.xxs) {
            // Walk-through 2026-12-01 A15: "Next 7 days" once the rows run into next week.
            SectionLabel(label, palette)
            // Walk-through 2026-12-06 A15: the page's one gold is the session on now, else the first to start.
            let goldRow = Int(StudyPageGold.shared.sessionRowNamed(states: weekStates(rows)))
            ForEach(rows, id: \.key) { row in
                let state = weekTap[row.key]?.state ?? row.state.name
                let note: String? = state == "ON" ? (row.note ?? "On now") : nil
                HStack(spacing: MekaSpace.m) {
                    VStack(alignment: .leading, spacing: 0) {
                        Text(row.dayLabel).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                        if let time = row.time { Text(time).font(MekaType.captionStrong).foregroundStyle(palette.textPrimary) }
                    }
                    .frame(width: 52, alignment: .leading)
                    VStack(alignment: .leading, spacing: 0) {
                        // Walk-through A9: the lesson's name wraps, not cut; 2026-12-01 A15 (g4b 6): two lines cut "+ 2
                        // more ·…", so the row grows, its count and length held whole.
                        // A long name breaks at its dot, never inside a word ("Charts that say something / 40 min").
                        DotListText(text: row.lessons, style: .body)
                            .foregroundStyle(row.catchUp ? palette.textTertiary : palette.textPrimary)
                        Text(note ?? row.place).font(MekaType.caption).lineLimit(1)
                            .foregroundStyle(note != nil ? studyInk(StudyPageGold.shared.NOTE_IS_GOLD) : palette.textSecondary)
                            .contentTransition(.opacity)
                    }
                    Spacer(minLength: 0)
                    if row.button != nil { weekButton(row, state, gold: rows.firstIndex(where: { $0.key == row.key }) == goldRow) }
                }
                .frame(minHeight: 44)
                .padding(.vertical, MekaSpace.xxs) // A15: a two-line row's place line isn't jammed against the next
                .accessibilityElement(children: .combine)
                .accessibilityLabel(row.spoken)
            }
            if let done = sessionDone {
                HStack(alignment: .firstTextBaseline, spacing: MekaSpace.xs) {
                    Text(done.line).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                    Spacer()
                    Button("Undo") {
                        let token = done.token
                        sessionDone = nil
                        model.undoStudySessionDone(token)
                    }
                    .buttonStyle(MekaPressStyle())
                    .font(MekaType.caption)
                    .foregroundStyle(studyInk(StudyPageGold.shared.LINK_IS_GOLD))
                    .accessibilityLabel("Undo: \(done.line)")
                }
                .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
                .task(id: done) {
                    try? await Task.sleep(for: .milliseconds(TripRules.shared.UNDO_MS))
                    if !Task.isCancelled { withAnimation(MekaMotion.appear(reduced: reduceMotion)) { sessionDone = nil } }
                }
            }
            nudgeRow(nudge)
            checkinRow(checkin)
        }
        .padding(MekaSpace.m)
        .background(palette.background, in: RoundedRectangle(cornerRadius: MekaRadius.l))
        .animation(MekaMotion.appear(reduced: reduceMotion), value: weekTap.mapValues { $0.state })
    }

    /// Slice 2b rest (mockup's toggle): "Nudge me 10 minutes before · A card from Obi, not out loud" with an On/Off
    /// pill; synced, so the Fold's follows. A click shows at once.
    private func nudgeRow(_ on: Bool) -> some View {
        let id = courseId
        return Button {
            let next = !on
            MekaHaptics.tick()
            tapNudge = next
            Task { if !(await model.setStudyNudge(id, on: next)) { tapNudge = nil } }
        } label: {
            HStack(spacing: MekaSpace.m) {
                VStack(alignment: .leading, spacing: 0) {
                    Text(StudyNudgeRules.shared.TOGGLE).font(MekaType.body).foregroundStyle(palette.textPrimary)
                    Text(StudyNudgeRules.shared.TOGGLE_SUB).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                }
                Spacer(minLength: 0)
                onPill(on)
            }
            .frame(minHeight: 44)
            .contentShape(Rectangle())
        }
        .buttonStyle(MekaPressStyle())
        .padding(.top, MekaSpace.xs)
        .animation(MekaMotion.appear(reduced: reduceMotion), value: on)
        .accessibilityLabel("\(StudyNudgeRules.shared.TOGGLE). \(StudyNudgeRules.shared.TOGGLE_SUB)")
        .accessibilityValue(on ? "On" : "Off")
    }

    /// Slice 2b rest (mockup's toggle): "Sunday check-in · How the week went, and next week's sessions", like the nudge's.
    private func checkinRow(_ on: Bool) -> some View {
        let id = courseId
        return Button {
            let next = !on
            MekaHaptics.tick()
            tapCheckin = next
            Task { if !(await model.setStudyCheckin(id, on: next)) { tapCheckin = nil } }
        } label: {
            HStack(spacing: MekaSpace.m) {
                VStack(alignment: .leading, spacing: 0) {
                    Text(StudyCheckinRules.shared.TOGGLE).font(MekaType.body).foregroundStyle(palette.textPrimary)
                    Text(StudyCheckinRules.shared.TOGGLE_SUB).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                }
                Spacer(minLength: 0)
                onPill(on)
            }
            .frame(minHeight: 44)
            .contentShape(Rectangle())
        }
        .buttonStyle(MekaPressStyle())
        .animation(MekaMotion.appear(reduced: reduceMotion), value: on)
        .accessibilityLabel("\(StudyCheckinRules.shared.TOGGLE). \(StudyCheckinRules.shared.TOGGLE_SUB)")
        .accessibilityValue(on ? "On" : "Off")
    }

    /// Walk-through 2026-12-06 A15: a Study mark is gold only if its rule says so (StudyPageGold); else the strong ink.
    private func studyInk(_ gold: Bool) -> Color { gold ? palette.accent : palette.textPrimary }

    /// Each week row's state as shown (a click's over the view's), "" for a row with no button, for StudyPageGold.
    private func weekStates(_ rows: [StudyWeekRow]) -> [String] {
        rows.map { r in r.button == nil ? "" : (weekTap[r.key]?.state ?? r.state.name) }
    }

    /// The nudge's and the check-in's On/Off pill; walk-through 2026-12-06 A15: On is the raised fill ringed in the
    /// strong ink, not a gold fill beside the session's Start.
    private func onPill(_ on: Bool) -> some View {
        let gold = on && StudyPageGold.shared.PILL_IS_GOLD
        return Text(on ? "On" : "Off")
            .font(MekaType.captionStrong)
            .foregroundStyle(gold ? palette.onAccent : (on ? palette.textPrimary : palette.textSecondary))
            .padding(.horizontal, MekaSpace.m)
            .padding(.vertical, MekaSpace.xxs)
            .background(gold ? palette.accent : palette.surfaceRaised, in: Capsule())
            .overlay(Capsule().stroke(on && !gold ? palette.textPrimary : .clear, lineWidth: 1.5))
            .contentTransition(.opacity)
    }

    /// Start (accent on raised), Done while on (filled accent), Done once ticked (green, does nothing); walk-through
    /// 2026-12-06 A15: only the [gold] row's button is in the accent, the others' words in the strong ink.
    private func weekButton(_ row: StudyWeekRow, _ state: String, gold: Bool) -> some View {
        let key = row.key
        let ids = row.lessonIds
        let bg: Color = state == "START" ? palette.surfaceRaised : (state == "ON" ? (gold ? palette.accent : palette.surfaceRaised) : palette.success.opacity(0.16))
        let fg: Color = state == "START" ? studyInk(gold) : (state == "ON" ? (gold ? palette.onAccent : palette.textPrimary) : palette.success)
        return Button {
            if state == "START" {
                weekTap[key] = (state: "ON", ids: ids)
                Task { if !(await model.startStudySession(key)) { weekTap[key] = nil } }
            } else if state == "ON" {
                weekTap[key] = (state: "DONE", ids: ids)
                for id in ids { pending[id] = true }
                Task {
                    if let r = await model.finishStudySession(key) {
                        if !r.token.isEmpty { sessionDone = r }
                    } else {
                        weekTap[key] = nil
                        for id in ids { pending[id] = nil }
                    }
                }
            }
        } label: {
            Text(state == "START" ? StudyWeekRules.shared.START : StudyWeekRules.shared.DONE)
                .font(MekaType.captionStrong)
                .foregroundStyle(fg)
                .padding(.horizontal, MekaSpace.m)
                .padding(.vertical, MekaSpace.xxs)
                .background(bg, in: Capsule())
                .contentTransition(.opacity)
        }
        .buttonStyle(MekaPressStyle())
        .disabled(state == "DONE")
        .accessibilityLabel(state == "START" ? "Start \(row.dayLabel)'s session" : (state == "ON" ? "Done, tick \(ids.count) lessons" : "Session done"))
    }

    /// Study beside its mockup: "+ Add lessons · paste the course outline" as a dashed row closing LESSONS; a click
    /// opens the outline field there (always open for a course with no lessons, and while anything is in it).
    private func fieldOpen(_ c: StudyCourseView) -> Bool {
        StudyBesideRules.shared.fieldOpen(lessons: c.total, tapped: addTapped, typed: outline, scanning: scanned != nil)
    }

    @ViewBuilder
    private func addLessons(_ c: StudyCourseView) -> some View {
        if fieldOpen(c) {
            VStack(alignment: .leading, spacing: MekaSpace.xs) {
                TextField(StudyRules.shared.ADD_LESSONS_HINT, text: $outline, axis: .vertical)
                    .lineLimit(1...8)
                    .textFieldStyle(.roundedBorder)
                    .accessibilityLabel(StudyRules.shared.ADD_LESSONS_DESCRIPTION)
                    .onSubmit(add)
                HStack(spacing: MekaSpace.m) {
                    Button("+ " + StudyScanRules.shared.ACTION_MAC, action: chooseScreenshot)
                        .buttonStyle(MekaPressStyle())
                        .font(MekaType.caption)
                        .foregroundStyle(studyInk(StudyPageGold.shared.ADD_ROW_IS_GOLD))
                        .accessibilityLabel(StudyScanRules.shared.ACTION_DESCRIPTION)
                    Button(StudyScanRules.shared.PASTE_MAC, action: pasteScreenshot)
                        .buttonStyle(MekaPressStyle())
                        .font(MekaType.caption)
                        .foregroundStyle(palette.textSecondary)
                    Spacer()
                }
                HStack(alignment: .firstTextBaseline, spacing: MekaSpace.xs) {
                    Text(scanned ?? said?.line ?? StudyRules.shared.ADD_LESSONS_NOTE).font(MekaType.caption)
                        .foregroundStyle(said?.refused == true ? palette.accent : (said == nil && scanned == nil ? palette.textTertiary : palette.textSecondary))
                        .fixedSize(horizontal: false, vertical: true)
                        .contentTransition(.opacity)
                        .animation(MekaMotion.appear(reduced: reduceMotion), value: said)
                        .animation(MekaMotion.appear(reduced: reduceMotion), value: scanned)
                    Spacer()
                    if !outline.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                        Button("Add lessons", action: add)
                            .buttonStyle(MekaPressStyle())
                            .font(MekaType.captionStrong)
                            .foregroundStyle(palette.accent)
                            .keyboardShortcut(.return, modifiers: .command)
                            .transition(.opacity)
                    }
                }
            }
            .transition(.opacity)
        } else {
            Button {
                withAnimation(MekaMotion.appear(reduced: reduceMotion)) { addTapped = true }
            } label: {
                Text(StudyBesideRules.shared.ADD_ROW)
                    .font(MekaType.caption)
                    .foregroundStyle(studyInk(StudyPageGold.shared.ADD_ROW_IS_GOLD))
                    .frame(maxWidth: .infinity, minHeight: 36)
                    .overlay(
                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                            .strokeBorder(palette.hairline, style: StrokeStyle(lineWidth: 1, dash: [6, 4]))
                    )
                    .contentShape(Rectangle())
            }
            .buttonStyle(MekaPressStyle())
            .accessibilityLabel(StudyBesideRules.shared.ADD_ROW_DESCRIPTION)
            .transition(.opacity)
        }
    }

    /// A plan choice as one menu: the sheet's title, the lit choice shown, a pick passes its name back.
    private func menu(_ sheet: NotifyChoiceSheet, choose: @escaping (String) -> Void) -> some View {
        let lit = sheet.choices.first(where: { $0.lit })?.name ?? ""
        return Picker(sheet.title, selection: Binding(get: { lit }, set: { if $0 != lit { MekaHaptics.light(); choose($0) } })) {
            ForEach(sheet.choices, id: \.name) { c in Text(c.label).tag(c.name) }
        }
        .pickerStyle(.menu).fixedSize()
        .help(LoneWordGlue.shared.kept(line: sheet.note))
    }

    /// When you can study as one menu of ticks: its title and what's chosen ("Train mornings +1"); each time is a toggle
    /// with the sessions a week it gives.
    private func slotsMenu(_ sheet: NotifyChoiceSheet, row: NotifyChoiceRow, toggle: @escaping (String, Bool) -> Void) -> some View {
        HStack(spacing: MekaSpace.xs) {
            Text(sheet.title).font(MekaType.body).foregroundStyle(palette.textPrimary)
            Menu(row.value) {
                ForEach(sheet.choices, id: \.name) { c in
                    let key = c.name
                    let lit = c.lit
                    Toggle(isOn: Binding(get: { lit }, set: { on in MekaHaptics.light(); toggle(key, on) })) {
                        Text("\(c.label) · \(c.line)")
                    }
                }
            }
            .menuStyle(.borderlessButton).fixedSize()
            .accessibilityLabel(row.spoken)
        }
        .help(LoneWordGlue.shared.kept(line: sheet.note))
    }

    private func add() {
        let typed = outline
        guard !typed.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return }
        Task {
            let r = await model.addStudyLessons(courseId, typed)
            said = r
            scanned = nil
            if let r, !r.refused { outline = "" }
        }
    }

    /// Slice 3: From a screenshot…: one image from an open panel, read on this Mac (Vision), its lessons into the field
    /// to check before Add lessons. Only Strings come back from the reader; the picture isn't kept.
    private func chooseScreenshot() {
        let panel = NSOpenPanel()
        panel.allowedContentTypes = [.image]
        panel.allowsMultipleSelection = false
        panel.message = "Pick a screenshot of the course's contents · Navilife reads it on this Mac and doesn't keep it"
        panel.prompt = "Read it"
        guard panel.runModal() == .OK, let url = panel.url else { return }
        readScreenshot(.file(url))
    }

    /// Paste a copied screenshot: one taken with ⌃⇧⌘4, or an image copied in a browser.
    private func pasteScreenshot() {
        guard let picture = MacPictureReader.picture(on: .general) else {
            scanned = PictureTextRules.shared.NO_COPIED_LINE
            return
        }
        readScreenshot(picture)
    }

    private func readScreenshot(_ picture: MacPictureReader.Picture) {
        said = nil
        scanned = PictureTextRules.shared.READING_LINE_MAC
        Task {
            switch await MacPictureReader.read(picture) {
            case .words(let text):
                let scan = StudyScanRules.shared.scan(text: text)
                if scan.found { outline = StudyScanRules.shared.merge(field: outline, scan: scan) }
                scanned = scan.line
            case .nothing(let line):
                scanned = line
            }
        }
    }

    @ViewBuilder
    private func module(_ m: StudyModule, open: Bool, names: [String], index: Int, keys: [String]) -> some View {
        let done = m.lessons.filter { isDone($0) }.count
        let count = StudyRules.shared.moduleCount(done: Int32(done), total: Int32(m.lessons.count))
        let allDone = done == m.lessons.count
        Button {
            MekaHaptics.tick()
            opened[m.key] = !open
        } label: {
            HStack(spacing: MekaSpace.xs) {
                Text(m.name).font(MekaType.taskTitle).foregroundStyle(palette.textPrimary)
                Spacer()
                Text(count).font(MekaType.caption).foregroundStyle(allDone ? palette.success : palette.textTertiary)
                Image(systemName: "chevron.down").font(MekaType.caption).foregroundStyle(palette.textTertiary)
                    .rotationEffect(.degrees(open ? 180 : 0))
            }
            .padding(.horizontal, MekaSpace.m)
            .padding(.vertical, MekaSpace.xs)
            .background(dropOn == m.key ? palette.surfaceRaised : palette.background, in: RoundedRectangle(cornerRadius: MekaRadius.m))
            .animation(MekaMotion.appear(reduced: reduceMotion), value: dropOn == m.key)
            .contentShape(Rectangle())
        }
        .buttonStyle(MekaPressStyle())
        .padding(.top, MekaSpace.xs)
        .accessibilityLabel("\(m.name), \(count)")
        // Drag to reorder (2026-10-28): drop a module's head onto another's; it takes that module's place.
        .draggable(Self.moduleDrag + m.key)
        .dropDestination(for: String.self) { items, _ in
            guard let item = items.first, item.hasPrefix(Self.moduleDrag) else { return false }
            let dragged = String(item.dropFirst(Self.moduleDrag.count))
            guard dragged != m.key, let j = keys.firstIndex(of: dragged) else { return false }
            model.placeStudyModule(courseId, module: names[j], index: index)
            return true
        } isTargeted: { on in dropOn = on ? m.key : (dropOn == m.key ? nil : dropOn) }
        .contextMenu {
            let name = m.name
            let n = m.lessons.count
            if keys.count > 1 {
                Button(StudyRules.shared.MOVE_UP) { model.placeStudyModule(courseId, module: name, index: index - 1) }.disabled(index == 0)
                Button(StudyRules.shared.MOVE_DOWN) { model.placeStudyModule(courseId, module: name, index: index + 1) }.disabled(index >= keys.count - 1)
                Divider()
            }
            Button("\(StudyRules.shared.RENAME)…") { renameText = name; renameId = nil; renameModule = name }
            Divider()
            Button("\(StudyRules.shared.DELETE_MODULE)…") {
                asking = StudyAsk(kind: .module, key: name, question: StudyRules.shared.confirmDeleteModule(name: name, n: Int32(n)))
            }
        }
        if renameModule == m.name {
            renameField("Rename \(m.name)") { text in
                let name = m.name
                model.renameStudyModule(courseId, module: name, text)
            }
        }
        if open {
            let ids = m.lessons.map { $0.id }
            ForEach(Array(m.lessons.enumerated()), id: \.element.id) { i, l in
                lesson(l, module: m.name, names: names, index: i, ids: ids)
                    .transition(reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top)))
                if renameId == l.id {
                    renameField("Rename \(l.title)") { text in
                        let id = l.id
                        model.renameStudyLesson(id, text)
                    }
                }
            }
            if addInto == m.name {
                TextField(StudyRules.shared.ADD_LESSON_HINT, text: $addText, axis: .vertical)
                    .lineLimit(1...6)
                    .textFieldStyle(.roundedBorder)
                    .padding(.leading, MekaSpace.m)
                    .accessibilityLabel("Add lessons to \(m.name)")
                    .onSubmit {
                        let text = addText
                        let name = m.name
                        let course = courseId
                        Task {
                            let r = await model.addStudyLessonsTo(course, module: name, text)
                            said = r
                            if let r, !r.refused { addText = ""; addInto = nil }
                        }
                    }
            } else {
                Button(StudyRules.shared.ADD_LESSON) { addText = ""; addInto = m.name }
                    .buttonStyle(MekaPressStyle())
                    .font(MekaType.caption)
                    .foregroundStyle(studyInk(StudyPageGold.shared.ADD_ROW_IS_GOLD))
                    .padding(.leading, MekaSpace.m)
                    .accessibilityLabel("Add a lesson to \(m.name)")
            }
        }
    }

    /// A field starting from the name; Return renames, Escape leaves it.
    private func renameField(_ label: String, _ done: @escaping (String) -> Void) -> some View {
        TextField(label, text: $renameText)
            .textFieldStyle(.roundedBorder)
            .padding(.leading, MekaSpace.m)
            .accessibilityLabel(label)
            .onSubmit {
                let text = renameText
                renameId = nil
                renameModule = nil
                if !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { done(text) }
            }
            .onExitCommand { renameId = nil; renameModule = nil }
            .transition(.opacity)
    }

    private func lesson(_ l: StudyLessonRow, module: String, names: [String], index: Int, ids: [String]) -> some View {
        let done = isDone(l)
        let id = l.id
        let picked = selecting?.contains(id)
        return Button {
            // Study fixes (3) slice 3: while selecting, a click picks the lesson instead of ticking it.
            if var s = selecting {
                MekaHaptics.tick()
                if s.contains(id) { s.remove(id) } else { s.insert(id) }
                selecting = s
                return
            }
            pending[id] = !done
            MekaHaptics.light()
            Task {
                if !(await model.tickStudyLesson(id, done: !done)) { pending[id] = nil }
            }
        } label: {
            HStack(spacing: MekaSpace.xs) {
                if let picked {
                    // Walk-through 2026-11-15 A19: a picked lesson is a square box, never the round done ring.
                    // 2026-11-22 A18 (g4b 7): and never a tick either (a tick only means done): an inner square.
                    Image(systemName: picked ? "square.inset.filled" : "square")
                        .foregroundStyle(picked ? palette.accent : palette.textTertiary)
                        .frame(width: 18, height: 18)
                } else {
                    TickRingView(done: done, palette: palette).frame(width: 18, height: 18)
                }
                Text(l.title).font(MekaType.taskTitle).foregroundStyle(palette.textPrimary)
                Spacer()
                // Plan a lesson for a day: its date chip ("Today", "Tomorrow", "Thu 29 Oct"; in the accent once it rolled over).
                if let planned = plannedTap[id].map({ $0.isEmpty ? nil : $0 }) ?? l.planned, !done {
                    // Slice 2b: a suggestion ("Tomorrow · suggested") is quieter: no fill, the tertiary text.
                    let soft = l.suggested && plannedTap[id] == nil
                    Text(planned).font(MekaType.caption)
                        .foregroundStyle(l.late && plannedTap[id] == nil ? palette.accent : (soft ? palette.textTertiary : palette.textSecondary))
                        .padding(.horizontal, MekaSpace.xs).padding(.vertical, MekaSpace.xxs)
                        .background(Capsule().fill(soft ? Color.clear : palette.surfaceRaised))
                        .transition(.opacity)
                }
                if !l.mins.isEmpty {
                    Text(l.mins).font(MekaType.caption).foregroundStyle(palette.textSecondary)
                }
            }
            .animation(MekaMotion.appear(reduced: reduceMotion), value: plannedTap[id] ?? l.planned)
            .opacity(done ? 0.5 : 1)
            .animation(MekaMotion.appear(reduced: reduceMotion), value: done)
            .padding(.vertical, MekaSpace.xxs)
            .padding(.leading, MekaSpace.m)
            .background(RoundedRectangle(cornerRadius: MekaRadius.s).fill(dropOn == id ? palette.surfaceRaised : .clear))
            .animation(MekaMotion.appear(reduced: reduceMotion), value: dropOn == id)
            .contentShape(Rectangle())
        }
        .buttonStyle(MekaPressStyle())
        // Drag to reorder (2026-10-28): drop a lesson onto another in the same module; it takes that lesson's place.
        .draggable(Self.lessonDrag + id)
        .dropDestination(for: String.self) { items, _ in
            guard let item = items.first, item.hasPrefix(Self.lessonDrag) else { return false }
            let dragged = String(item.dropFirst(Self.lessonDrag.count))
            guard dragged != id, ids.contains(dragged) else { return false }
            model.placeStudyLesson(dragged, index: index)
            return true
        } isTargeted: { on in dropOn = on ? id : (dropOn == id ? nil : dropOn) }
        .accessibilityLabel(l.suggested ? l.spoken : (l.planned.map { "\(l.title), planned for \($0)" } ?? l.title))
        .accessibilityValue(picked.map { $0 ? "Selected" : "Not selected" } ?? (done ? "Done" : "Not done"))
        .contextMenu {
            let title = l.title
            // Plan a lesson for a day: Today, Tomorrow or a day this week; it then shows on Today and in the Tomorrow sheet.
            // Walk-through 2026-12-01 A19: the Fold's Plan for sheet's choices, each saying where the lesson then shows.
            Menu(StudyRules.shared.PLAN_FOR) {
                ForEach(StudyLessonChoiceRules.shared.planSheet(title: title, plannedDay: l.plannedDay, today: model.todayEpochDay).choices, id: \.name) { choice in
                    let key = choice.name
                    let label = key == StudyRules.shared.NOT_PLANNED_KEY ? "" : choice.label
                    Button(choice.lit ? "\(choice.label) ✓" : "\(choice.label) · \(choice.line)") {
                        guard !choice.lit else { return }
                        if key == StudyLessonChoiceRules.shared.SELECT_KEY {
                            picking = nil; selecting = [id]
                        } else if key == StudyRules.shared.PICK_KEY {
                            pickDate = CoreModel.date(ofEpochDay: l.plannedDay?.int64Value ?? (model.todayEpochDay + Int64(StudyRules.shared.PLAN_DAYS)))
                            picking = [id]
                        } else {
                            planKey([id], key: key, label: label)
                        }
                    }
                }
            }
            if ids.count > 1 {
                Button(StudyRules.shared.MOVE_UP) { model.placeStudyLesson(id, index: index - 1) }.disabled(index == 0)
                Button(StudyRules.shared.MOVE_DOWN) { model.placeStudyLesson(id, index: index + 1) }.disabled(index >= ids.count - 1)
            }
            Button("\(StudyRules.shared.RENAME)…") { renameText = title; renameModule = nil; renameId = id }
            if names.count > 1 {
                Menu(StudyRules.shared.MOVE_LABEL) {
                    ForEach(names.filter { $0 != module }, id: \.self) { name in
                        Button(name) { model.moveStudyLesson(id, module: name) }
                    }
                }
            }
            Button(done ? StudyRules.shared.MARK_UNDONE : StudyRules.shared.MARK_DONE) {
                pending[id] = !done
                Task { if !(await model.tickStudyLesson(id, done: !done)) { pending[id] = nil } }
            }
            Divider()
            Button("\(StudyRules.shared.DELETE)…") {
                asking = StudyAsk(kind: .lesson, key: id, question: StudyRules.shared.confirmDelete(title: title))
            }
        }
    }
}
