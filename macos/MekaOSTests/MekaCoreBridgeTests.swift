@preconcurrency import MekaKit
@testable import MekaOS
import XCTest

/// Proves the Kotlin facade is usable from Swift: commands are async, flows are AsyncSequences.
final class MekaCoreBridgeTests: XCTestCase {
    /// Spike S6 (ADR-002): the app's SQLite is SQLCipher, and a keyed database file is really encrypted.
    func testDatabaseEngineIsSQLCipher() {
        let dir = (NSTemporaryDirectory() as NSString).appendingPathComponent("s6-\(UUID().uuidString)")
        try? FileManager.default.createDirectory(atPath: dir, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(atPath: dir) }
        let probe = MacCoreFactory.shared.databaseEncryptionProbe(directory: dir)
        let version = probe.cipherVersion
        XCTAssertNotNil(version, "MekaKit's sqlite3 calls bound to the system SQLite, not SQLCipher")
        XCTAssertTrue(version?.hasPrefix("4.") ?? false, "cipher_version: \(version ?? "nil")")
        XCTAssertTrue(probe.opensWithKey, "an encrypted database didn't reopen with its key")
        XCTAssertTrue(probe.fileUnreadable, "the keyed database file still has a plain SQLite header")
        XCTAssertTrue(probe.refusedWithoutKey, "the keyed database opened without its key or with the wrong one")
    }

    func testAddAndCompleteThroughTheBridge() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "bridge-\(UUID().uuidString).db", deviceKey: nil
        )
        let id = try await core.addTask(title: "Bridge works")
        var iterator = core.today.makeAsyncIterator()
        let today = await iterator.next()
        XCTAssertEqual(today?.upNext?.id, id)
        try await core.complete(taskId: id)
        XCTAssertTrue(core.today.value.isClear)
        XCTAssertTrue(core.today.value.isAllClear)
    }

    /// Alarms, slice 1: the wake alarm and the next alarm (a nullable flow) through the bridge.
    func testWakeAlarmThroughTheBridge() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "alarm-\(UUID().uuidString).db", deviceKey: nil
        )
        XCTAssertNil(core.nextAlarm.value)
        XCTAssertFalse(core.wakeView.value.isSet)
        // 23:55 is always still ahead on the wake day (tomorrow, or today before 04:00).
        let ok = try await core.setWake(minute: 23 * 60 + 55)
        XCTAssertTrue(ok.boolValue)
        XCTAssertTrue(core.wakeView.value.isSet)
        XCTAssertEqual(core.wakeView.value.timeLabel, "23:55")
        let ring = try XCTUnwrap(core.nextAlarm.value)
        XCTAssertEqual(ring.timeLabel, "23:55")
        XCTAssertNil(core.ringingAlarm())
        XCTAssertEqual(AlarmRules.shared.bufferLine(min: 75), "1 h 15 to get ready")
        try await core.wakeOff()
        XCTAssertNil(core.nextAlarm.value)
    }

    func testQuickTimerFromCaptureThroughTheBridge() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "timer-\(UUID().uuidString).db", deviceKey: nil
        )
        let outcome = try await core.captureTyped(text: "timer 20 min pasta")
        guard case .alarmSet(let set) = onEnum(of: outcome) else { return XCTFail("expected a timer") }
        let alarmID = set.alarmId
        XCTAssertTrue(set.line.hasPrefix("Timer set · 20 min · ends "))
        XCTAssertEqual(core.quickAlarms.value.map(\.title), ["pasta"])
        XCTAssertEqual(core.quickAlarms.value.first?.kind, .timer)
        XCTAssertEqual(core.nextAlarm.value?.timeLabel, "20 min")
        XCTAssertEqual(core.nextAlarm.value?.opensBrief, false)
        XCTAssertTrue(alarmID.hasPrefix("timer."))
        let cancelled = try await core.cancelAlarm(id: alarmID)
        XCTAssertTrue(cancelled.boolValue)
        XCTAssertTrue(core.quickAlarms.value.isEmpty)
        // Anything else is a task.
        let task = try await core.captureTyped(text: "Book dentist")
        if case .taskAdded = onEnum(of: task) {} else { XCTFail("expected a task") }
    }

    func testLeaveByRingsAsAnAlarmThroughTheBridge() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "leave-\(UUID().uuidString).db", deviceKey: nil
        )
        try await core.setEventLeaveBy(eventId: "ev2", travelMinutes: 30)
        try await core.setEventLeaveAlarm(eventId: "ev2", on: true)
        XCTAssertTrue(core.eventMarks.value.leaveRingsOf(eventId: "ev2"))
        XCTAssertEqual(core.eventMarks.value.travelOf(eventId: "ev2"), 30)
        XCTAssertEqual(LeaveAlarmRules.shared.SWITCH_LABEL, "Ring as an alarm")
        XCTAssertEqual(LeaveAlarmRules.shared.id(eventId: "ev2", startAtMs: 1_000, travelMin: 30), "leave.eev2.s1000.t30")
        try await core.setEventLeaveAlarm(eventId: "ev2", on: false)
        XCTAssertFalse(core.eventMarks.value.leaveRingsOf(eventId: "ev2"))
    }

    /// Inbox fixes, slice 7: Today's unread mail line reaches Swift (nothing counted yet: no line).
    func testMailUnreadLineReachesSwift() {
        XCTAssertNil(MailUnreadRules.shared.todayLine(backlogs: [], nowMs: 0))
        XCTAssertEqual(MailUnreadRules.shared.NONE_UNREAD, "Mail · nothing unread ✓")
        // Reconnect clears at once, (2): what "can tidy" means, as its own line under the counts.
        XCTAssertEqual(MailUnreadRules.shared.tidyLine(tidy: 1048), "Tidy 1,048 newsletters, promos and receipts ›")
        XCTAssertNil(MailUnreadRules.shared.tidyLine(tidy: 0))
    }

    func testRepeatingTaskThroughTheBridge() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "repeat-\(UUID().uuidString).db", deviceKey: nil
        )
        let id = try await core.addTask(title: "Vitamins")
        let choices = try await core.repeatChoices(taskId: id)
        XCTAssertEqual(choices.first?.label, "Doesn't repeat")
        let daily = try XCTUnwrap(choices.first { $0.label == "Every day" })
        try await core.setRepeat(taskId: id, rule: daily.rule)
        _ = try await core.addStep(taskId: id, text: "With water")
        try await core.complete(taskId: id)
        // Tomorrow's occurrence waits for its day, so today is clear.
        XCTAssertTrue(core.today.value.isClear)
    }

    func testListsThroughTheBridge() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "lists-\(UUID().uuidString).db", deviceKey: nil
        )
        _ = try await core.addWaiting(title: "Refund", who: "Shop", chaseInDays: KotlinInt(int: 0))
        _ = try await core.addSomeday(title: "Lisbon", kind: .trip)
        _ = try await core.recordDecision(statement: "No new car", rationale: nil, reviewInDays: nil)
        let lists = core.listsView.value
        XCTAssertEqual(lists.waiting.first?.state, .due)
        XCTAssertEqual(lists.dueLine, "1 to chase")
        XCTAssertEqual(lists.someday.first?.label, ListRules.shared.kindLabel(k: .trip))
        XCTAssertEqual(lists.decisions.first?.statement, "No new car")
        XCTAssertEqual(ListRules.shared.CHASE_CHOICES.last?.days, nil)
    }

    func testPromisesReachSwift() async throws {
        // People, slice 1: a promise made through the facade (only Strings and an Int cross), due today, shows in the
        // Promises tab beside Waiting for; Kept clears it.
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "promises-\(UUID().uuidString).db", deviceKey: nil
        )
        let id = try await core.addPromise(title: "Fix the bike", to: "Theo", byInDays: KotlinInt(int: 0))
        _ = try await core.addWaiting(title: "Refund", who: "Shop", chaseInDays: nil)
        let lists = core.listsView.value
        XCTAssertEqual(lists.promised.map(\.meta), ["Theo · due today"])
        XCTAssertEqual(lists.promised.first?.state, .due)
        XCTAssertEqual(lists.promisesBothWays, 2)
        XCTAssertEqual(lists.dueLine, "1 promise due")
        XCTAssertEqual(ListRules.shared.PROMISE_CHOICES.first?.label, "By today")
        XCTAssertEqual(NoticeSource.promise.label, "Promises you made")
        try await core.keptPromise(id: id)
        XCTAssertTrue(core.listsView.value.promised.isEmpty)
        XCTAssertEqual(core.listsView.value.waiting.count, 1)
    }

    func testPeopleReachSwift() async throws {
        // People, slice 2: a promise each way to the same person makes one People row on the Mac with what's owed both
        // ways; Kept on the row's promise (only the id String crosses) leaves only the waiting-for.
        XCTAssertTrue(PeopleView.companion.EMPTY.isEmpty)
        // Found and fixing, week 10, A10 (g22 4): a blank People or Reading page is one card with its one button, no
        // line, tiles or cards under it.
        XCTAssertTrue(PeoplePageRules.shared.blank(view: PeopleView.companion.EMPTY))
        XCTAssertNil(PeoplePageRules.shared.headerLine(view: PeopleView.companion.EMPTY))
        XCTAssertEqual(PeoplePageRules.shared.page(view: PeopleView.companion.EMPTY, today: 0).tileCount, 0)
        XCTAssertEqual(PeoplePageRules.shared.ADD_FIRST, PeoplePageRules.shared.ADD_TITLE)
        XCTAssertTrue(ReadingPageRules.shared.blank(view: ReadingView.companion.EMPTY))
        XCTAssertFalse(ReadingPageRules.shared.summaryShown(view: ReadingView.companion.EMPTY))
        XCTAssertEqual(ReadingPageRules.shared.page(view: ReadingView.companion.EMPTY).cardCount, 0)
        XCTAssertFalse(ReadingPageRules.shared.BLANK_LINE.isEmpty)
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "people-\(UUID().uuidString).db", deviceKey: nil
        )
        let id = try await core.addPromise(title: "Fix the bike", to: "Theo", byInDays: KotlinInt(int: 0))
        _ = try await core.addWaiting(title: "Football photos", who: "theo", chaseInDays: nil)
        let row = try XCTUnwrap(core.peopleView.value.rows.first)
        XCTAssertEqual(core.peopleView.value.rows.count, 1)
        XCTAssertEqual(row.name, "Theo")
        XCTAssertEqual(row.owedLine, "You promised 1, 1 due · Waiting for 1")
        XCTAssertTrue(row.lit)
        XCTAssertEqual(row.promised.map(\.id), [id])
        XCTAssertEqual(core.peopleView.value.summary, "1 person · 1 promise due")
        try await core.keptPromise(id: id)
        XCTAssertEqual(core.peopleView.value.rows.first?.owedLine, "Waiting for 1")
        // Week 8 A8: Kept's Undo gives the promise back; the page's line says which one left.
        XCTAssertEqual(PeoplePageRules.shared.keptLine(who: "Theo", title: "Fix the bike"), "Kept your promise to Theo: Fix the bike")
        try await core.unkeptPromise(id: id)
        XCTAssertEqual(core.peopleView.value.rows.first?.promised.map(\.id), [id])
    }

    func testRenewalsThroughTheBridge() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "renewals-\(UUID().uuidString).db", deviceKey: nil
        )
        let today = core.todayEpochDay()
        let monthly = RenewalRules.shared.repeatAt(index: 1)
        XCTAssertEqual(RenewalRules.shared.repeatLabel(r: monthly), "Every month")
        XCTAssertNil(RenewalRules.shared.costError(text: "10.99"))
        XCTAssertNotNil(RenewalRules.shared.costError(text: "ten"))
        let id = try await core.addRenewal(title: "Netflix", kind: RenewalRules.shared.kindAt(index: 4), dueDay: today + 2, repeats: monthly,
                                           cost: "10.99", cancelByDaysBefore: nil)
        let r = core.listsView.value.renewals
        XCTAssertEqual(r.attention.first?.id, id)
        XCTAssertEqual(r.attention.first?.repeats, monthly)
        XCTAssertEqual(core.listsView.value.dueLine, "1 renewal due")
        // Week 10, A11 (g13 8): an open card says its date once; the first tile is how far off, the badge folds away.
        XCTAssertTrue(RenewalBoardRules.shared.DATE_SAID_ONCE)
        XCTAssertEqual(RenewalBoardRules.shared.howFar(day: 10, today: 7), "In 3 days")
        XCTAssertEqual(RenewalBoardRules.shared.howFar(day: 7, today: 7), "Today")
        try await core.renewalDone(id: id)
        XCTAssertNil(core.listsView.value.dueLine)
    }

    func testGoalsAndHabitsThroughTheBridge() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "goals-\(UUID().uuidString).db", deviceKey: nil
        )
        let goal = try await core.addGoal(title: "Fitter by spring", target: nil, horizon: GoalRules.shared.horizonAt(index: 1))
        let habit = try await core.addHabit(title: "Stretch", perWeek: 7, timing: .morning, minutes: 15, goalId: goal)
        XCTAssertEqual(core.goalsView.value.habits.first?.pace, .due)
        try await core.setHabitDone(id: habit, done: true)
        let view = core.goalsView.value
        XCTAssertEqual(view.habits.first?.doneToday, true)
        XCTAssertEqual(view.habits.first?.week.filter { $0.boolValue }.count, 1)
        XCTAssertEqual(view.goals.first?.counted, true)
        XCTAssertEqual(GoalRules.shared.timingLabel(t: .morning), "Morning")
        let plan = try await core.planDay()
        XCTAssertTrue(plan.habits.isEmpty)
    }

    /// Goals, properly, slice 1: a month goal under a year one, a step that becomes the next step, a due day.
    func testGoalsNestAndStepsReachSwift() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "goals2-\(UUID().uuidString).db", deviceKey: nil
        )
        XCTAssertEqual(GoalRules.shared.HORIZONS.count, 5)
        XCTAssertEqual(GoalRules.shared.horizonLabel(h: GoalRules.shared.horizonAt(index: 3)), "This year")
        let year = try await core.addGoal(title: "Run a marathon", target: nil, horizon: GoalRules.shared.horizonAt(index: 3))
        let month = try await core.addGoalUnder(parentId: year, title: "Run 5k", horizon: GoalRules.shared.horizonAt(index: 1))
        _ = try await core.addGoalStep(goalId: month, title: "Buy running shoes")
        let day = GoalRules.shared.dueChoices(today: core.todayEpochDay())[2].day
        try await core.setGoalDue(id: month, dueDay: day)
        try await core.setGoalWhy(id: year, why: "Feel fit at 40")
        let goals = core.goalsView.value.goals
        XCTAssertEqual(goals.map(\.id), [year, month])
        XCTAssertEqual(goals[1].depth, 1)
        XCTAssertEqual(goals[1].parentTitle, "Run a marathon")
        XCTAssertEqual(goals[1].nextStep, "Buy running shoes")
        XCTAssertEqual(goals[1].dueDay, day)
        XCTAssertEqual(goals[0].why, "Feel fit at 40")
        XCTAssertEqual(goals[0].childCount, 1)
        let found = try await core.goalLinkCandidates(goalId: year, query: "shoes")
        XCTAssertEqual(found.map(\.title), ["Buy running shoes"])
    }

    func testGoalMilestonesReachSwift() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "goals3-\(UUID().uuidString).db", deviceKey: nil
        )
        let goal = try await core.addGoal(title: "Run a half marathon", target: "Under 2 hours", horizon: GoalRules.shared.horizonAt(index: 2))
        let five = try await core.addGoalMilestone(goalId: goal, title: "Run 5k")
        _ = try await core.addGoalMilestone(goalId: goal, title: "Run 10k")
        try await core.setGoalMilestoneDone(id: five, done: true)
        let g = core.goalsView.value.goals[0]
        XCTAssertEqual(g.milestones.map(\.title), ["Run 5k", "Run 10k"])
        XCTAssertEqual(g.milestonesDone, 1)
        XCTAssertEqual(g.progressPct, 50)
        XCTAssertEqual(g.nextLine, "Next milestone · Run 10k")
        XCTAssertEqual(GoalRules.shared.ringSweep(pct: 50), 180)
        let removed = try await core.removeGoalMilestone(id: five)
        XCTAssertEqual(removed, "Run 5k")
    }

    func testGoalNumbersReachSwift() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "goals4-\(UUID().uuidString).db", deviceKey: nil
        )
        let goal = try await core.addGoal(title: "Save £2,000", target: nil, horizon: GoalRules.shared.horizonAt(index: 3))
        let bad = try await core.setGoalNumber(goalId: goal, text: "lots")
        XCTAssertFalse(bad.boolValue)
        let ok = try await core.setGoalNumber(goalId: goal, text: "£2,000")
        XCTAssertTrue(ok.boolValue)
        let first = try await core.addGoalUpdate(goalId: goal, text: "+500")
        XCTAssertNotNil(first)
        _ = try await core.addGoalUpdate(goalId: goal, text: "+300")
        let g = core.goalsView.value.goals[0]
        XCTAssertEqual(g.metric?.line, "£800 of £2,000")
        XCTAssertEqual(g.progressPct, 40)
        XCTAssertEqual(g.metric?.recent.count, 2)
        let plot = GoalMetricRules.shared.plot(m: g.metric!, today: core.todayEpochDay())
        XCTAssertEqual(plot.line.last?.y, 0.4)
        XCTAssertEqual(GoalMetricRules.shared.suggestFromTitle(title: "Read 12 books"), "12 books")
        let removed = try await core.removeGoalUpdate(id: first!)
        XCTAssertTrue(removed.boolValue)
        XCTAssertEqual(core.goalsView.value.goals[0].metric?.line, "£300 of £2,000")
    }

    func testWeekGoalsReachSwift() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "goals7-\(UUID().uuidString).db", deviceKey: nil
        )
        XCTAssertNil(core.goalsView.value.week.line)
        let goal = try await core.addGoal(title: "Put £50 away", target: nil, horizon: GoalRules.shared.horizonAt(index: 0))
        XCTAssertEqual(core.goalsView.value.week.line, "This week: “Put £50 away” not moving yet")
        _ = try await core.setGoalNumber(goalId: goal, text: "£50")
        _ = try await core.addGoalUpdate(goalId: goal, text: "+20")
        let week = core.goalsView.value.week
        XCTAssertEqual(week.line, "This week: “Put £50 away” is moving")
        XCTAssertEqual(week.arcs.count, 1)
        XCTAssertEqual(week.arcs[0].pct, 40)
        XCTAssertEqual(GoalWeekRules.shared.fillAlpha(arc: week.arcs[0]), GoalWeekRules.shared.MOVING_ALPHA)
    }

    func testGoalRhythmReachesSwift() async throws {
        // Goals, properly, item 6: the quiet label, the month's review (none for a fresh core) and the notices' source.
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "goals6-\(UUID().uuidString).db", deviceKey: nil
        )
        _ = try await core.addGoal(title: "Run 5k", target: nil, horizon: GoalRules.shared.horizonAt(index: 1))
        XCTAssertNil(core.goalsView.value.month)
        let rules = GoalRhythmRules.shared
        XCTAssertNil(rules.quietLabel(days: KotlinLong(value: 13)))
        XCTAssertEqual(rules.quietLabel(days: KotlinLong(value: 14)), "quiet for 2 weeks")
        XCTAssertEqual(
            rules.previousMonthStart(day: CivilDate.shared.toEpochDay(year: 2026, month: 11, day: 1)),
            CivilDate.shared.toEpochDay(year: 2026, month: 10, day: 1)
        )
        XCTAssertEqual(NoticeSource.goals.label, "Goals: quiet goals and the month's review")
    }

    func testLeavingNowReachesSwift() async throws {
        // "Leaving now": the synced setting, its line, and the Mac's buttons (Copy only; Send and Edit are the Fold's).
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "leaving-\(UUID().uuidString).db", deviceKey: nil
        )
        // Rule 13: no partner in About you, no one to send it to (the name lives only in his data).
        XCTAssertEqual(core.leavingView.value.to, "")
        XCTAssertEqual(core.leavingView.value.summary, LeavingRules.shared.NO_ONE)
        // Found and fixing week 10, A11 (g15 2): the Mac's caption shows only while on with no name.
        XCTAssertEqual(LeavingChoiceRules.shared.macLine(v: core.leavingView.value), LeavingChoiceRules.shared.MAC_NO_ONE_HINT)
        let line = try await core.setLeavingNow(on: true, to: "Wife", journeyMin: 80)
        XCTAssertEqual(line, "On · a draft to Wife when work ends on office days · about 1 h 20 home")
        XCTAssertNil(LeavingChoiceRules.shared.macLine(v: core.leavingView.value))
        XCTAssertEqual(core.leavingView.value.journeyMin, 80)
        XCTAssertEqual(NoticeSource.leaving.defaultTier, NoticeTier.headsUp)
        XCTAssertEqual(NotifyRules.shared.actionName(a: NoticeAction.copyMessage), "COPY_MESSAGE") // MacNotifier.copyMessageAction
        XCTAssertTrue(NoticeAction.copyMessage.shownOn(send: false))
        XCTAssertFalse(NoticeAction.sendMessage.shownOn(send: false))
        XCTAssertEqual(LeavingRules.shared.journeyLabel(min: 90), "1 h 30")
        // The commute counts everywhere, slice 4: the journey home is the commute home.
        XCTAssertEqual(LeavingRules.shared.journeyNote(journeyMin: 80), "Journey home: 1 h 20 · your commute home, set under Commute")
    }

    func testCommuteReachesSwift() async throws {
        // The commute counts everywhere, slice 1: the synced setting on the work state, its line and the chips.
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "commute-\(UUID().uuidString).db", deviceKey: nil
        )
        let rules = CommuteRules.shared
        XCTAssertEqual(rules.summary(s: CommuteSetting.companion.DEFAULT), "About 1 h 20 each way · change it below")
        // Walk-through A32: the guess is the time in use (lit on the Fold); the Mac's Keep these times keeps it.
        XCTAssertTrue(rules.lit(s: CommuteSetting.companion.DEFAULT, toWork: true, min: 80))
        XCTAssertFalse(rules.lit(s: CommuteSetting.companion.DEFAULT, toWork: false, min: 60))
        XCTAssertEqual(rules.KEEP_GUESS, "Keep these times")
        // Week 10, A11: no line over the pickers once set; while they show the guess a caption says so.
        XCTAssertEqual(rules.macLine(s: CommuteSetting.companion.DEFAULT), rules.MAC_GUESS_HINT)
        // Found and fixing week 9, A12: the Commute label's ⓘ carries the door-to-door lead and the one-day change.
        XCTAssertEqual(rules.infoLines().first, rules.INFO_LEAD)
        XCTAssertEqual(rules.infoLines().last, rules.ONE_DAY_NOTE)
        XCTAssertEqual(rules.INFO_SPOKEN, "About the commute")
        let changed = try await core.setCommute(toWorkMin: 90, homeMin: 70)
        XCTAssertTrue(changed.boolValue)
        XCTAssertEqual(core.workMode.value.commute.toWorkMin, 90)
        XCTAssertTrue(core.workMode.value.commute.chosen)
        XCTAssertEqual(rules.summary(s: core.workMode.value.commute), "1 h 30 there · 1 h 10 home")
        XCTAssertNil(rules.macLine(s: core.workMode.value.commute))
        XCTAssertEqual(rules.choices(current: 75).map { Int($0.int32Value) }, [45, 60, 70, 75, 80, 90, 100, 120])
        XCTAssertEqual(rules.label(min: 80), "1 h 20")
        // Slice 2: Today's commute rows and the Calendar's line.
        XCTAssertEqual(TimelineKind.commute.name, "COMMUTE")
        XCTAssertEqual(rules.homeLine(minute: 18 * 60 + 50), "Home about 18:50")
        XCTAssertEqual(rules.HOME_TITLE, "Commute home")
        // Slice 6: one day's own times ("Just one day") on the work state's rows.
        let rows = core.workMode.value.commuteDays
        XCTAssertFalse(rows.isEmpty)
        let day = rows[0].epochDay
        let set = try await core.setCommuteDay(epochDay: day, toWorkMin: 105, homeMin: 70)
        XCTAssertTrue(set.boolValue)
        let row = core.workMode.value.commuteDays.first { $0.epochDay == day }
        XCTAssertEqual(row?.changed, true)
        XCTAssertEqual(row?.toWorkMin, 105)
        XCTAssertTrue(row?.line.hasSuffix(rules.JUST_THIS_DAY) ?? false)
        let cleared = try await core.clearCommuteDay(epochDay: day)
        XCTAssertTrue(cleared.boolValue)
        XCTAssertEqual(core.workMode.value.commuteDays.first { $0.epochDay == day }?.changed, false)
    }

    func testWeekAheadReachesSwift() async throws {
        // The Sunday week ahead: the view, its days and lines, and Sunday's heads-up source.
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "weekahead-\(UUID().uuidString).db", deviceKey: nil
        )
        let v = core.weekAheadView.value
        XCTAssertFalse(v.summary.isEmpty)
        XCTAssertTrue(v.title == "This week" || v.title == "Next week")
        XCTAssertFalse(v.days.isEmpty)
        for d in v.days { for l in d.lines { XCTAssertFalse(l.text.isEmpty) } }
        // Walk-through 2026-12-13 A12: days in a row with nothing on are one card, never more cards than days.
        XCTAssertFalse(v.shownDays.isEmpty)
        XCTAssertLessThanOrEqual(v.shownDays.count, v.days.count)
        XCTAssertEqual(WeekAheadRules.shared.NOTHING_ON, "Nothing in the diary")
        // Call assistant completeness: no calls taken yet, so no Calls line.
        XCTAssertNil(v.calls)
        // Car completeness slice 2: nothing has run out, so no Car line.
        XCTAssertNil(v.car)
        XCTAssertEqual(NoticeSource.weekAhead.defaultTier, NoticeTier.headsUp)
        XCTAssertEqual(NotifyRules.shared.targetName(t: NoticeTarget.weekAhead), "WEEK_AHEAD")
        // Routines, slice 3b: the Mac routes a click on "… has started" by this name.
        XCTAssertEqual(NotifyRules.shared.targetName(t: NoticeTarget.routines), "ROUTINES")
        // Sunday 11 Oct 2026 looks at the week from Monday 12 Oct.
        XCTAssertEqual(WeekAheadRules.shared.weekStart(today: 20737), 20738)
    }

    func testNewRoutineFromASentenceThroughTheBridge() async throws {
        // Routines, slice 4: the draft is worked out on the Mac from two Strings, and Save sends only those two.
        let d = RoutineSentence.shared.draft(text: RoutineSentence.shared.HINT, modes: "")
        XCTAssertTrue(d.canSave)
        XCTAssertEqual(d.whenTile, "Sundays 19:00")
        XCTAssertEqual(d.steps.count, 4)
        XCTAssertEqual(d.steps[2].badge, "Obi does it")
        let chosen = RoutineSentence.shared.relabel(d: d, index: 1)
        XCTAssertEqual(chosen, "show,show,does,show")
        XCTAssertNotNil(RoutineSentence.shared.draft(text: "Every Friday at 5pm text Sam", modes: "").problem)
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "routine-sentence-\(UUID().uuidString).db", deviceKey: nil
        )
        let text = RoutineSentence.shared.HINT
        let r = try await core.addRoutineFromSentence(text: text, modes: chosen)
        XCTAssertFalse(r.refused)
        XCTAssertTrue(r.line.hasPrefix("Saved Sunday evening"))
        let row = try XCTUnwrap(core.routinesView.value.rows.first)
        XCTAssertEqual(row.name, "Sunday evening")
        XCTAssertEqual(core.routinesView.value.detail(id: row.id)?.steps[1].badge, "Just show")
        // Walk-through A12: Running now's bar lights half the step it's on; LAST RUN says First run while the first
        // run goes (walk-through 2026-11-22 A6: never "Now", no run has finished).
        XCTAssertEqual(RoutineRules.shared.barFraction(step: 0, count: 4), 0.125, accuracy: 0.0001)
        XCTAssertEqual(RoutineRules.shared.FIRST_RUN_TILE, "First run")
        // Walk-through 2026-11-15 A8: the Sunday evening just saved is Sunday reset in his words, so the Mac's START
        // WITH ONE doesn't offer it again. Walk-through 2026-12-27 A11 (g17 4, 5): LAST TIME is its rows alone, and the
        // Running now card on the routine's own sheet doesn't name it again under the title.
        XCTAssertFalse(core.routinesView.value.starters.contains { $0.key == "sunday-reset" })
        XCTAssertTrue(RoutineRules.shared.LAST_TIME_ROWS_ONLY)
        XCTAssertFalse(RoutinesPageRules.shared.runCardNamed(onItsPage: true))
        XCTAssertTrue(RoutinesPageRules.shared.runCardNamed(onItsPage: false))
    }

    func testWeekAheadSettingReachesSwift() async throws {
        // Sunday week ahead, slice 2: the heads-up's time setting and the Listen button's name.
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "weekahead2-\(UUID().uuidString).db", deviceKey: nil
        )
        XCTAssertEqual(core.weekAheadSettingView.value.timeLabel, "18:00")
        let line = try await core.setWeekAhead(on: true, minute: 1140)
        XCTAssertEqual(line, "On · Sundays at 19:00 · Listen reads it out")
        XCTAssertEqual(core.weekAheadSettingView.value.minute, 1140)
        XCTAssertTrue(core.weekAheadSettingView.value.choices.map { $0.int32Value }.contains(1140))
        XCTAssertEqual(NotifyRules.shared.actionName(a: NoticeAction.listen), "LISTEN")
        XCTAssertEqual(NotifyRules.shared.actionLabel(a: NoticeAction.listen), "Listen")
    }

    func testWeekGoalsPickReachesSwift() async throws {
        // Goals, properly, item 6: the week ahead's pick of up to three goals.
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "weekgoals-\(UUID().uuidString).db", deviceKey: nil
        )
        let goal = try await core.addGoal(title: "Run 5k", target: nil, horizon: GoalRules.shared.horizonAt(index: 1))
        XCTAssertEqual(core.weekAheadView.value.goals.goals.map(\.goalId), [goal])
        XCTAssertEqual(core.weekAheadView.value.goals.line, "Pick up to 3 for the week")
        let line = try await core.pickWeekGoal(goalId: goal, on: true)
        XCTAssertNotNil(line)
        XCTAssertTrue(core.weekAheadView.value.goals.goals[0].picked)
        XCTAssertEqual(core.weekAheadView.value.goals.picked, 1)
        XCTAssertFalse(core.weekAheadView.value.goals.full)
        XCTAssertEqual(GoalWeekRules.shared.MAX_PICKS, 3)
    }

    func testGoalBreakdownReachesSwift() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "goals5-\(UUID().uuidString).db", deviceKey: nil
        )
        let goal = try await core.addGoal(title: "Run a half marathon", target: nil, horizon: GoalRules.shared.horizonAt(index: 3))
        // Not connected: nothing goes out, the line says why.
        let out = try await core.breakDownGoal(goalId: goal)
        switch onEnum(of: out) {
        case .unavailable(let u): XCTAssertEqual(u.line, GoalBreakdownRules.shared.NOT_CONNECTED_LINE)
        default: XCTFail("expected unavailable")
        }
        // What Meka ticked is kept; Undo takes it back.
        let kept = try await core.keepBreakdown(goalId: goal, milestones: ["Run 10k", "Run 15k"], steps: ["Book a gait analysis"])
        XCTAssertEqual(kept.line, "Added 2 milestones and 1 step")
        XCTAssertFalse(kept.isEmpty)
        XCTAssertEqual(core.goalsView.value.goals[0].milestones.map(\.title), ["Run 10k", "Run 15k"])
        XCTAssertEqual(core.goalsView.value.goals[0].nextStep, "Book a gait analysis")
        try await core.undoBreakdown(kept: kept)
        XCTAssertTrue(core.goalsView.value.goals[0].milestones.isEmpty)
        XCTAssertEqual(GoalBreakdownRules.shared.keepLabel(ticked: 2), "Keep 2")
    }

    func testFastingThroughTheBridge() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "fasting-\(UUID().uuidString).db", deviceKey: nil
        )
        XCTAssertNil(core.fastingView.value.current)
        try await core.chooseFastingPlan(index: 1)
        _ = try await core.startFast(startedMinutesAgo: 60)
        let cur = try XCTUnwrap(core.fastingView.value.current)
        XCTAssertEqual(cur.targetHours, 16)
        XCTAssertFalse(cur.reachedGoal)
        XCTAssertEqual(FastingRules.shared.clock(elapsedMs: 3_600_000), "1:00:00")
        XCTAssertEqual(FastingRules.shared.planLabel(p: core.fastingView.value.plan), "16:8")
        // Outside the app: the running fast is what the menu bar shows beside the mark.
        let ongoing = core.ongoing()
        XCTAssertEqual(ongoing.items.last?.kind, .fast)
        XCTAssertEqual(ongoing.items.last?.progressPercent?.intValue, 6)
        XCTAssertNotNil(ongoing.menuBar)
        // The Fasting sheet's words (Fasting rebuild slice 3) come from the core through the bridge.
        let nowMs = Int64(Date().timeIntervalSince1970 * 1000)
        let s = core.fastingScreen(atMs: nowMs)
        XCTAssertEqual(s.mainLabel, "End fast")
        XCTAssertEqual(s.planChip, "16:8")
        XCTAssertTrue(s.tileTitle.hasPrefix("Fasting · 1:0"), s.tileTitle)
        XCTAssertEqual(s.stages.count, 7)
        XCTAssertEqual(s.now?.stage.name, "Digesting")
        XCTAssertEqual(s.stages.first?.tone, .strong)
        XCTAssertNotNil(s.startedTile)
        // Today's live card (slice 4): the same words, and the strip's fast tile dropped while it shows.
        let card = try XCTUnwrap(s.todayCard)
        XCTAssertEqual(card.label, "Fasting")
        XCTAssertEqual(card.stage, "Digesting")
        XCTAssertEqual(card.endLabel, "End")
        XCTAssertEqual(card.fastId, cur.id)
        try await core.endFast()
        let ended = core.fastingScreen(atMs: nowMs + 1_000)
        XCTAssertNil(ended.todayCard)
        XCTAssertEqual(ended.mainLabel, "Start fast")
        XCTAssertEqual(ended.undoEndId, core.fastingView.value.last?.id)
        XCTAssertNil(ended.startedTile)
        XCTAssertTrue(core.ongoing().items.filter { $0.kind == .fast }.isEmpty)
        XCTAssertNil(core.fastingView.value.current)
        XCTAssertEqual(core.fastingView.value.last?.canResume, true)
        XCTAssertEqual(core.fastingView.value.week.count, 7)
    }

    func testShutdownThroughTheBridge() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "shutdown-\(UUID().uuidString).db", deviceKey: nil
        )
        _ = try await core.addTask(title: "Post the letter")
        let id = try await core.addTask(title: "Call the garage")
        try await core.complete(taskId: id)
        var v = core.shutdownView.value
        XCTAssertEqual(v.left.map { $0.task.title }, ["Post the letter"])
        XCTAssertEqual(v.doneCount, 1)
        // Done for the day: what got done reaches the Mac with its time.
        XCTAssertEqual(v.done.map(\.title), ["Call the garage"])
        XCTAssertNil(v.doneMore)
        XCTAssertTrue(v.left.first?.canSomeday == true)
        try await core.carryAllToTomorrow()
        v = core.shutdownView.value
        XCTAssertTrue(v.left.isEmpty)
        XCTAssertEqual(v.tomorrow.rows.map(\.title), ["Post the letter"])
        XCTAssertEqual(v.tomorrow.glance, "Tomorrow: 1 task")
        try await core.shutDown()
        XCTAssertTrue(core.shutdownView.value.doneToday)
        XCTAssertFalse(core.shutdownView.value.offered)
        // The watch face dims to night once the day is shut down.
        XCTAssertTrue(core.shutdownView.value.night)
        XCTAssertEqual(WatchFaceRules.shared.nightAlpha(night: true), WatchFaceRules.shared.NIGHT_ALPHA)
        XCTAssertEqual(WatchFaceRules.shared.liveMode(reduced: false, powerSave: false, bedside: false, quiet: false, night: true), .minute)
    }

    func testSearchThroughTheBridge() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "search-\(UUID().uuidString).db", deviceKey: nil
        )
        let id = try await core.addTask(title: "Renew passport")
        _ = try await core.addWaiting(title: "Passport photos", who: "Snappy Snaps", chaseInDays: KotlinInt(int: 3))
        try await core.search(query: "passp")
        let v = core.searchView.value
        XCTAssertEqual(v.groups.map(\.label), ["Tasks", "Waiting for"])
        XCTAssertEqual(v.summary, "2 matches")
        let task = try XCTUnwrap(v.groups.first?.hits.first)
        XCTAssertEqual(task.target, .task)
        XCTAssertEqual(task.task?.id, id)
        XCTAssertEqual(v.groups.last?.hits.first?.target, .listsWaiting)
        // People, slice 3b: a promise is found by its title or the person, in its own group before Waiting for.
        _ = try await core.addPromise(title: "Send the passport form", to: "Jordan", byInDays: KotlinInt(int: 0))
        try await core.search(query: "passp")
        XCTAssertEqual(core.searchView.value.groups.map(\.label), ["Tasks", "You promised", "Waiting for"])
        try await core.search(query: "jord")
        let promised = try XCTUnwrap(core.searchView.value.groups.first?.hits.first)
        XCTAssertEqual(promised.kind, .promised)
        XCTAssertEqual(promised.detail, "Jordan · due today")
        XCTAssertEqual(promised.target, .listsWaiting)
        try await core.search(query: "")
        XCTAssertFalse(core.searchView.value.active)
    }

    func testMorningBriefThroughTheBridge() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "brief-\(UUID().uuidString).db", deviceKey: nil
        )
        _ = try await core.addTask(title: "Post the letter")
        _ = try await core.addWaiting(title: "Deposit back", who: "Landlord", chaseInDays: KotlinInt(int: 0))
        try await core.tick()
        let v = core.briefView.value
        XCTAssertEqual(v.day.map(\.title), ["Post the letter"])
        XCTAssertEqual(v.waitingLine, "Waiting on 1 thing · 1 to chase today")
        // Walk-through 2026-11-22 A15: the sheet says nothing over the one row that already says "chase today".
        XCTAssertNil(v.waitingHead)
        XCTAssertEqual(v.waiting.first?.state, .due)
        XCTAssertFalse(v.seenToday)
        // Calm Today: a glance never counts as read; open long enough, it does whenever the card is offered.
        XCTAssertEqual(BriefRules.shared.READ_AFTER_MS, 5000)
        let glanced = try await core.briefLookedAt(on: "Mac", openForMs: 1200)
        XCTAssertFalse(glanced.boolValue)
        let offered = core.briefView.value.offered
        let read = try await core.briefLookedAt(on: "Mac", openForMs: 9000)
        XCTAssertEqual(read.boolValue, offered)
        if offered { XCTAssertFalse(core.briefView.value.offered) }
        try await core.briefSeen(on: "Mac")
        XCTAssertTrue(core.briefView.value.seenToday)
        XCTAssertFalse(core.briefView.value.offered)

        // News topics: Barça, AI, Top stories and World by default; a topic toggles and stays chosen.
        XCTAssertEqual(core.briefView.value.newsTopics.filter(\.chosen).map(\.id), ["barca", "ai", "top", "world"])
        XCTAssertTrue(core.briefView.value.headlines.isEmpty)
        try await core.setNewsTopic(topicId: "technology", on: true)
        XCTAssertEqual(core.briefView.value.newsTopics.filter(\.chosen).map(\.id), ["barca", "ai", "top", "world", "technology"])
        // The News place: the same choice, no headlines yet, and a line saying when they come.
        let place = core.newsPlace.value
        XCTAssertTrue(place.lanes.isEmpty)
        XCTAssertEqual(place.emptyLine, "No headlines in the last two days · they refresh every hour")
        XCTAssertEqual(place.topics.filter(\.chosen).map(\.id), ["barca", "ai", "top", "world", "technology"])
        // English only by default (Fold review 2026-10-09 07:26); the Spanish sources switch reaches Swift and syncs.
        XCTAssertFalse(place.spanishSources)
        XCTAssertEqual(place.spanishLine, "Off · English only")
        try await core.setNewsSpanish(on: true)
        XCTAssertTrue(core.newsPlace.value.spanishSources)
        XCTAssertTrue(core.newsPlace.value.sourcesCaption.contains("Mundo Deportivo"))
        // Week 9 A12: the source list is the ⓘ's second paragraph.
        XCTAssertTrue(core.newsPlace.value.info.hasPrefix(NewsRules.shared.INFO))
        XCTAssertTrue(core.newsPlace.value.info.contains("Mundo Deportivo"))
        try await core.setNewsSpanish(on: false)
        XCTAssertFalse(core.newsPlace.value.spanishSources)
        // Slice 2: no fixture today, so no matchday line; nothing to show under Coming up either.
        XCTAssertNil(place.matchday)
        XCTAssertNil(CommandCentreRules.shared.newsGlance(place: place, maxItems: CommandCentreRules.shared.NEWS_ALONE))
        // Pictures (images slice): with no server there is none, and only server keys are ever asked for.
        let none = try await core.newsImageBase64(key: "0123456789abcdef0123456789abcdef")
        XCTAssertNil(none)
        let notAKey = try await core.newsImageBase64(key: "https://img.example/a.jpg")
        XCTAssertNil(notAKey)
        XCTAssertEqual(NewsRules.shared.tileInitial(source: "Mundo Deportivo"), "M")
        XCTAssertEqual(NewsRules.shared.tileMark(source: "Mundo Deportivo"), "MD")
        XCTAssertEqual(NewsRules.shared.tileMark(source: "BBC News"), "BBC")
        // Week 9 A11 (g13 9): the chosen topics with nothing to show sit in one raised card.
        XCTAssertTrue(NewsRules.shared.QUIET_IN_CARD)
        XCTAssertEqual(TickerRules.shared.edgeFadeFraction(widthDp: 480), 0.1, accuracy: 0.0001)
        // The news ticker (slice 2): nothing to show, so no strip; Always moving by default (2026-11-10); Calm rests after two loops.
        let ticker = TickerRules.shared.ticker(place: place)
        XCTAssertTrue(ticker.isEmpty)
        XCTAssertFalse(TickerRules.shared.shown(mode: TickerMode.calm, ticker: ticker))
        XCTAssertEqual(TickerRules.shared.mode(id: "nonsense"), TickerMode.moving)
        XCTAssertEqual([TickerMode.calm, TickerMode.moving, TickerMode.off].map(\.label), ["Calm", "Always moving", "Off"])
        XCTAssertFalse(TickerRules.shared.moving(mode: TickerMode.calm, reducedMotion: false, onScreen: true, held: false,
                                                 loopsDone: TickerRules.shared.CALM_LOOPS, hasItems: true))
        let d = TickerRules.shared.step(drift: TickerDrift(offsetDp: 99, loops: 0), dtMs: 50, loopWidthDp: 100)
        XCTAssertEqual(d.loops, 1)
        // The floating ticker (slice 2b): off by default, bottom middle, lets go onto the nearer edge.
        XCTAssertFalse(FloatingTickerRules.shared.shown(enabled: true, ticker: ticker))
        let screen = TickerRect(x: 0, y: 0, width: 1440, height: 875)
        let placed = FloatingTickerRules.shared.placement(edgeId: nil, centre: Double.nan)
        XCTAssertEqual(placed.edge, FloatingEdge.bottom)
        let f = FloatingTickerRules.shared.frame(visible: screen, placement: placed)
        XCTAssertEqual(f.x, 240)
        XCTAssertEqual(f.width, FloatingTickerRules.shared.MAX_WIDTH)
        let up = FloatingTickerRules.shared.dragged(start: f, dx: 0, dy: 600, visible: screen)
        XCTAssertEqual(FloatingTickerRules.shared.dropped(visible: screen, panel: up).edge, FloatingEdge.top)
    }

    func testWeeklyReviewThroughTheBridge() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "review-\(UUID().uuidString).db", deviceKey: nil
        )
        try await core.showReviewWeek(offset: 0)
        let id = try await core.addTask(title: "Book the MOT")
        try await core.complete(taskId: id)
        let v = core.reviewView.value
        XCTAssertEqual(v.title, "This week")
        XCTAssertEqual(v.done.map(\.title), ["Book the MOT"])
        XCTAssertEqual(v.tiles.first?.value, 1)
        // Nothing counted yet: no empty rows, one line saying so (A18 g4b 13).
        XCTAssertTrue(v.northStar.isEmpty)
        XCTAssertNotNil(v.northStarPendingLine)
        XCTAssertFalse(v.reviewed)
        try await core.reviewDone()
        XCTAssertTrue(core.reviewView.value.reviewed)
        try await core.showReviewWeek(offset: -1)
        XCTAssertEqual(core.reviewView.value.title, "Last week")
        XCTAssertTrue(core.reviewView.value.canGoForward)
    }

    func testNotificationGovernorThroughTheBridge() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "notify-\(UUID().uuidString).db", deviceKey: nil
        )
        try await core.setQuietHours(enabled: true, startMinute: 23 * 60, endMinute: 6 * 60)
        XCTAssertEqual(core.notificationSettings.value.quiet.summary, "23:00–06:00")
        try await core.setDigest(minute: NotifyRules.shared.MIDDAY, on: false)
        XCTAssertFalse(NotifyRules.shared.hasDigest(settings: core.notificationSettings.value, minute: NotifyRules.shared.MIDDAY))
        XCTAssertTrue(NotifyRules.shared.hasDigest(settings: core.notificationSettings.value, minute: NotifyRules.shared.EVENING))
        try await core.setNoticeTier(source: .shutdown, tier: .silent)
        XCTAssertEqual(NotifyRules.shared.tierOf(settings: core.notificationSettings.value, s: .shutdown), .silent)
        XCTAssertEqual(NotifyRules.shared.tierChoices(s: .chase).count, 2)
        let off = try await core.governNotifications(state: nil, device: .off)
        XCTAssertTrue(off.post.isEmpty)
        XCTAssertNil(off.digest)
        XCTAssertNil(off.nextWakeMs)
        // Reporting what posted (even nothing) starts the review's Interruptions count.
        try await core.notificationsPosted(posted: off.post)
        let interruptions = core.reviewView.value.northStar.first { $0.key == "interruptions" }
        XCTAssertNotNil(interruptions)
        XCTAssertNotEqual(interruptions?.line, "Counted once Navilife can notify you on a device")
        XCTAssertEqual(NotifyRules.shared.deviceFromName(name: "DIGESTS", fallback: .off), .digests)
        XCTAssertEqual(NotifyRules.shared.deviceFromName(name: nil, fallback: .off), .off)
        XCTAssertEqual(Int(NotifyRules.shared.deviceCount), 3)
    }

    func testGymThroughTheBridge() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "gym-\(UUID().uuidString).db", deviceKey: nil
        )
        let id = try await core.addGym()
        let habit = core.goalsView.value.habits.first { $0.id == id }
        XCTAssertEqual(habit?.booked, true)
        XCTAssertEqual(habit?.rotationLabel, "No rotation")
        try await core.setHabitRotation(id: id, index: 1)
        XCTAssertEqual(core.goalsView.value.habits.first { $0.id == id }?.rotation, ["Push", "Pull", "Legs"])
        XCTAssertEqual(SessionRules.shared.ROTATIONS.count, 4)
        XCTAssertEqual(SessionRules.shared.rotationLabel(r: ["Upper", "Lower"]), "Upper · Lower")
        // The workout app's link: cleaned, named, refused when it isn't a web address.
        let saved = try await core.setHabitAppLink(id: id, link: "hevy.com")
        XCTAssertTrue(saved.boolValue)
        XCTAssertEqual(core.goalsView.value.habits.first { $0.id == id }?.appLink, "https://hevy.com")
        XCTAssertEqual(core.goalsView.value.habits.first { $0.id == id }?.appName, "Hevy")
        let refused = try await core.setHabitAppLink(id: id, link: "javascript:alert(1)")
        XCTAssertFalse(refused.boolValue)
        XCTAssertEqual(SessionRules.shared.appName(link: "https://www.strava.com"), "Strava")
        // Went and Undo work whatever today's card says (the booking depends on the clock and calendar).
        try await core.sessionWent(id: id, note: "5 km")
        XCTAssertEqual(core.goalsView.value.habits.first { $0.id == id }?.doneToday, true)
        try await core.undoSession(id: id)
        XCTAssertEqual(core.goalsView.value.habits.first { $0.id == id }?.doneToday, false)
    }

    /// Today's habit chips (Fold review 2026-10-09 07:26, item 3): none without habits, and the strip under the
    /// header leaves its habits tile to the chips.
    func testHabitChipsReachSwift() {
        XCTAssertTrue(HabitChipRules.shared.build(goals: nil).isEmpty)
        XCTAssertEqual(HabitChipRules.shared.shortTitle(title: "Read 20 pages of a novel"), "Read 20 pages of…")
        let tiles = [DayTile(kind: .habits, value: 0, total: 1, label: "habits today"),
                     DayTile(kind: .renewals, value: 2, total: 0, label: "renewals due")]
        XCTAssertEqual(HabitChipRules.shared.stripTiles(tiles: tiles).map(\.kind), [.renewals])
    }

    /// Goals with habits, step 5: Today's Habits card reaches the Mac: a night time habit marked from the card.
    func testTodayHabitsReachSwift() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "todayhabits-\(UUID().uuidString).db", deviceKey: nil
        )
        XCTAssertNil(TodayHabitsRules.shared.card(view: core.goalsView.value, minuteOfDay: 21 * 60, chosen: nil))
        let read = try await core.addHabitToList(title: "Read 10 pages", avoid: false, list: "Night time", perWeek: 7, remindAt: nil)
        _ = try await core.addHabitToList(title: "No late snack", avoid: true, list: "Night time", perWeek: 7, remindAt: nil)
        let card = try XCTUnwrap(TodayHabitsRules.shared.card(view: core.goalsView.value, minuteOfDay: 21 * 60, chosen: nil))
        XCTAssertEqual(card.list, "Night time")
        XCTAssertEqual(card.count, "0 of 2")
        XCTAssertEqual(card.rows.count, 2)
        XCTAssertEqual(card.foot, "Last 2 for night time")
        XCTAssertFalse(TodayHabitsRules.shared.TICK_IS_GOLD)
        _ = try await core.setHabitMark(id: read, day: card.day, mark: .done)
        let after = try XCTUnwrap(TodayHabitsRules.shared.card(view: core.goalsView.value, minuteOfDay: 21 * 60, chosen: nil))
        XCTAssertEqual(after.count, "1 of 2")
        XCTAssertEqual(after.foot, "Last one for night time")
        XCTAssertEqual(after.rows.first?.keepLabel, "Kept off: No late snack")
    }

    /// Team, simpler (approved 2026-11-11): the box words and the all-clear line reach the Mac's sheet.
    func testTeamSimplerReachesSwift() {
        XCTAssertEqual(TeamSimplerRules.shared.WAITING, "Waiting on you")
        XCTAssertEqual(TeamSimplerRules.shared.subtitle(waiting: 0, on: 5), "All clear · 5 helpers on")
        // Week 10, A11 (g19 4): with something waiting the head is only the helpers on, and the box has no count.
        XCTAssertEqual(TeamSimplerRules.shared.subtitle(waiting: 1, on: 4), "4 helpers on")
        XCTAssertFalse(TeamSimplerRules.shared.BOX_COUNT_SHOWN)
        XCTAssertEqual(TeamSimplerRules.shared.OPEN, "Open")
        // Week 10, A10 (g19 7): a quiet team draws no 0 / 0 / 0 tiles.
        let zero = TeamTile(label: "working", value: "0", lit: false, spoken: "0 of 5 working")
        XCTAssertFalse(TeamView(tiles: [zero, zero, zero], cards: [], subtitle: "All clear · 5 helpers on", needCount: 0).tilesShown)
        let one = TeamTile(label: "done today", value: "1", lit: false, spoken: "1 thing done today")
        XCTAssertTrue(TeamView(tiles: [zero, zero, one], cards: [], subtitle: "All clear · 5 helpers on", needCount: 0).tilesShown)
        XCTAssertEqual(TeamSimplerRules.shared.openTarget(a: .kestrel).name, "TRADING")
        // Week 8, A15: the page's help is behind the ⓘ, in the Mac's words, and one thing leads a helper's page.
        let teamInfo = TeamPageRules.shared.info(waiting: true, mac: true)
        XCTAssertTrue(teamInfo.contains("Click a row"))
        XCTAssertTrue(teamInfo.hasSuffix(TeamPageRules.shared.RULE))
        XCTAssertFalse(TeamPageRules.shared.resumeIsGold(paused: true, waits: true))
        // Week 9 A15 (g17 11): Obi's icon isn't gold; What Navilife may do has none.
        XCTAssertFalse(TeamPageRules.shared.OBI_ICON_IS_GOLD)
        XCTAssertFalse(AutonomyGold.shared.ON_ITS_OWN_DOT_IS_GOLD)
        XCTAssertEqual(AutonomyGold.shared.goldCount(lit: 6, paused: true), 0)
    }

    /// Fold review 2026-10-09 07:26, item 9: an account's main calendar is "Personal"; Calendars renames in MEKA only.
    func testCalendarNamesReachSwift() {
        XCTAssertEqual(CalendarRules.shared.PERSONAL, "Personal")
        XCTAssertEqual(CalendarRules.shared.cleanName(typed: "  Kids   football "), "Kids football")
        XCTAssertNil(CalendarRules.shared.cleanName(typed: "   "))
        XCTAssertEqual(CalendarRules.shared.renamedLine(name: nil, defaultLabel: "Personal"), "Calendar name back to Personal")
        XCTAssertEqual(Int(CalendarRules.shared.MAX_NAME), 40)
    }

    /// Fold review 2026-10-09 07:26, item 6: Today's section label says what it holds; an empty day has no section.
    func testTodaySectionLabelReachesSwift() {
        XCTAssertEqual(DayTimeline.companion.EMPTY.sectionLabel, "Today")
        XCTAssertNil(DayTimeline.companion.EMPTY.head)
        XCTAssertNil(DayTimeline.companion.EMPTY.summary)
        XCTAssertEqual(TimelineRules.shared.SECTION, "Today")
    }

    /// The Day ring's live tiles (the opening moment, part 2): their words reach Swift.
    func testDayTilesReachSwift() {
        XCTAssertEqual(DayTileRules.shared.valueText(kind: .nextEvent, shown: 100, total: 0), "1 h 40")
        XCTAssertEqual(DayTileRules.shared.valueText(kind: .fast, shown: 790, total: 0), "13 h")
        XCTAssertEqual(DayTileRules.shared.valueText(kind: .habits, shown: 1, total: 3), "1 of 3")
        let tile = DayTile(kind: .renewals, value: 2, total: 0, label: "renewals due")
        XCTAssertEqual(tile.text(shown: 1), "1")
        XCTAssertEqual(tile.spokenLine, "2 renewals due")
    }

    /// The opening moment's Day ring (motion pass 2, slice 7): the core's ring reaches Swift with its words and play rule.
    func testDayRingReachesSwift() {
        XCTAssertEqual(DayRingRules.shared.line(freeMinutes: 225, toDo: 4, nowMinute: 600), "3 h 45 free · 4 to do")
        XCTAssertEqual(DayRingRules.shared.freeLine(freeMinutes: 0, nowMinute: 1330), "Evening")
        XCTAssertEqual(DayRingRules.shared.toDoLine(toDo: 0), "Nothing to do")
        XCTAssertEqual(DayRingRules.shared.play(lastFullEpochDay: nil, todayEpochDay: 100, reduced: false), DayRingPlay.full)
        XCTAssertEqual(DayRingRules.shared.play(lastFullEpochDay: KotlinLong(longLong: 100), todayEpochDay: 100, reduced: false), DayRingPlay.quick)
        XCTAssertEqual(DayRingRules.shared.play(lastFullEpochDay: nil, todayEpochDay: 100, reduced: true), DayRingPlay.still)
        // Living Today, slice 2: back to Today after 15 s or more draws the ring in again; a new day plays in full.
        XCTAssertEqual(DayRingRules.shared.onReturn(lastFullEpochDay: KotlinLong(longLong: 100), todayEpochDay: 100, awayMs: 15_000, reduced: false), DayRingPlay.quick)
        XCTAssertNil(DayRingRules.shared.onReturn(lastFullEpochDay: KotlinLong(longLong: 100), todayEpochDay: 100, awayMs: 14_999, reduced: false))
        XCTAssertEqual(DayRingRules.shared.onReturn(lastFullEpochDay: KotlinLong(longLong: 99), todayEpochDay: 100, awayMs: 1_000, reduced: false), DayRingPlay.full)
        XCTAssertNil(DayRingRules.shared.onReturn(lastFullEpochDay: nil, todayEpochDay: 100, awayMs: 60_000, reduced: true))
        let arc = DayArc(id: "e-x", kind: .event, startMinute: 600, endMinute: 660, past: false, current: false)
        XCTAssertEqual(arc.startDegrees, 150, accuracy: 1e-4)
        XCTAssertEqual(arc.sweepDegrees, 15, accuracy: 1e-4)
        let ring = DayRing(arcs: [arc], nowMinute: 630, freeMinutes: 225, toDo: 4, work: [], fast: nil, tomorrow: nil, rain: [])
        XCTAssertEqual(ring.line, "3 h 45 free · 4 to do")
        XCTAssertEqual(ring.spokenLine, "Your day: 1 thing booked. Now 10:30. 3 h 45 free · 4 to do.")
    }

    /// Living Today (slice 1): the living ring's numbers reach the Mac's layer.
    /// Fold review 2026-10-09, item 1: the ring in Today's header — 150 pt with its centre on the Mac.
    func testDayRingHeaderReachesSwift() {
        let h = DayRingHeader.shared
        XCTAssertEqual(h.sizeDp(compact: false), 150)
        XCTAssertEqual(h.WIDE_DP, 150)
        XCTAssertTrue(h.showsCentre(sizeDp: 150))
        XCTAssertFalse(h.showsCentre(sizeDp: 96))
        XCTAssertEqual(h.strokeDp(sizeDp: 150), 10)
        XCTAssertEqual(h.strokeDp(sizeDp: 96), 6)
    }

    func testDayRingLiveReachesSwift() {
        let live = DayRingLive.shared
        let nine: Int64 = 1_791_493_200_000 // Thu 8 Oct 2026 21:00 UTC
        XCTAssertEqual(live.handDegrees(epochMs: nine + 15_000), 90, accuracy: 0.01)
        XCTAssertEqual(live.glow(epochMs: nine), live.GLOW_LOW, accuracy: 0.001)
        XCTAssertEqual(live.glow(epochMs: nine + 2_500), live.GLOW_HIGH, accuracy: 0.001)
        XCTAssertEqual(live.shimmer(epochMs: nine, offsetMs: 3_600_000)?.floatValue, 0)
        XCTAssertNil(live.shimmer(epochMs: nine + 600_000, offsetMs: 3_600_000))
        XCTAssertGreaterThan(live.nowPop(epochMs: nine + 120), 1.3)
        XCTAssertEqual(live.mode(reduced: false, powerSave: false), DayRingLiveMode.sweep)
        XCTAssertEqual(live.mode(reduced: false, powerSave: true), DayRingLiveMode.minute)
        XCTAssertEqual(live.mode(reduced: true, powerSave: false), DayRingLiveMode.still)
        XCTAssertEqual(live.TAIL_SEGMENTS, 20)
        XCTAssertEqual(live.TAIL_DEGREES, 60)
        XCTAssertGreaterThan(live.tailAlpha(i: 0), live.tailAlpha(i: 5))
    }

    /// Fold review 2026-10-09, item 2: the brighter ring's numbers reach the Mac's dial.
    func testDayRingLookReachesSwift() {
        let look = DayRingLook.shared
        XCTAssertEqual(look.TRACK_STROKE_DP, 3)
        XCTAssertEqual(look.TRACK_ALPHA, 0.55, accuracy: 0.001)
        XCTAssertEqual(look.HOUR_MARK_ALPHA, 0.5, accuracy: 0.001)
        XCTAssertEqual(look.HAND_STROKE_DP, 2.5, accuracy: 0.001)
        XCTAssertEqual(look.edgeAlpha(glow: 0.6), 0.6, accuracy: 0.001)
        XCTAssertEqual(look.blurOffsetDp(i: look.EDGE_BLUR_LAYERS - 1), look.EDGE_BLUR_DP, accuracy: 0.001)
        XCTAssertGreaterThan(look.blurAlpha(i: 0, glow: 1), look.blurAlpha(i: 3, glow: 1))
    }

    /// Fold review 2026-10-09, item 3: Up next is the menu bar's card in Today's window too.
    func testUpNextCardReachesSwift() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "upnext-\(UUID().uuidString).db", deviceKey: nil
        )
        XCTAssertNil(core.upNextCard())
        let id = try await core.addTask(title: "Send the invoice")
        let card = try XCTUnwrap(core.upNextCard())
        XCTAssertEqual(card.kind, NowKind.task)
        XCTAssertEqual(card.label, CoverNowRules.shared.UP_NEXT_LABEL)
        XCTAssertEqual(card.title, "Send the invoice")
        XCTAssertEqual(card.task?.id, id)
        XCTAssertTrue(card.offers(action: NowAction.done))
        XCTAssertTrue(card.offers(action: NowAction.tomorrow))
        XCTAssertTrue(card.offers(action: NowAction.openTask))
        XCTAssertNil(card.thenLine)
        XCTAssertNil(card.needsYouLine)
    }

    /// Living Today, slice 3: the ring carries the day — the work band, the arc on now, a fast, clicking an arc.
    func testDayRingCarriesTheDayInSwift() {
        let call = DayArc(id: "e-call", kind: .event, startMinute: 600, endMinute: 660, past: false, current: true)
        let gym = DayArc(id: "s-gym", kind: .session, startMinute: 1065, endMinute: 1125, past: false, current: false)
        let band = DayBand(startMinute: 540, endMinute: 1050, current: true)
        let fast = DayFastArc(startDegrees: 301.25, sweepDegrees: 240, progress: 0.75, reachedGoal: false)
        let ring = DayRing(arcs: [call, gym], nowMinute: 630, freeMinutes: 120, toDo: 2, work: [band], fast: fast, tomorrow: nil, rain: [])
        XCTAssertTrue(gym.highlighted)
        XCTAssertFalse(call.highlighted)
        XCTAssertEqual(ring.work.first?.sweepDegrees ?? 0, 127.5, accuracy: 0.01)
        XCTAssertEqual(ring.fast?.filledDegrees ?? 0, 180, accuracy: 0.01)
        let rules = DayRingRules.shared
        let up = rules.tapDegrees(dx: 0, dy: -100, radius: 100)
        XCTAssertEqual(up?.floatValue ?? -1, 0, accuracy: 0.01)
        XCTAssertNil(rules.tapDegrees(dx: 0, dy: -30, radius: 100))
        XCTAssertEqual(rules.arcAt(ring: ring, degrees: 157.5)?.id, "e-call")
        XCTAssertEqual(rules.arcAt(ring: ring, degrees: 270)?.id, "s-gym")
        XCTAssertNil(rules.arcAt(ring: ring, degrees: 60))
    }

    /// Living Today, item 1: once the day is shut down the ring looks ahead to tomorrow's first thing.
    func testDayRingLooksAheadToTomorrowInSwift() {
        let tomorrow = DayRingTomorrow(minute: KotlinInt(int: 570), title: "Standup")
        let ring = DayRing(arcs: [], nowMinute: 1290, freeMinutes: 0, toDo: 0, work: [], fast: nil, tomorrow: tomorrow, rain: [])
        XCTAssertEqual(ring.tomorrow?.degrees?.floatValue ?? -1, 142.5, accuracy: 0.01)
        XCTAssertEqual(ring.centreLine(free: 0), "Tomorrow 09:30")
        XCTAssertEqual(ring.centreCaption(toDo: 0), "Standup")
        XCTAssertEqual(ring.spokenLine, "Day shut down. Tomorrow: first thing 09:30 Standup.")
        XCTAssertEqual(DayRingRules.shared.clockMinute(time: "09:30")?.intValue, 570)
        let today = DayRing(arcs: [], nowMinute: 1350, freeMinutes: 0, toDo: 0, work: [], fast: nil, tomorrow: nil, rain: [])
        XCTAssertEqual(today.centreLine(free: 0), "Evening")
    }

    /// Calendar colours (Fold review 2026-10-08, item 9): fixtures wear Barça's colour, the rest take five hues.
    func testCalendarTonesReachSwift() {
        XCTAssertEqual(CalendarTones.shared.FIXTURE, 0)
        XCTAssertEqual(CalendarTones.shared.COUNT, 5)
        let tone = CalendarTone(key: "google|meka@gmail.com|Kids", label: "Kids", tone: 2)
        XCTAssertEqual(tone.label, "Kids")
        XCTAssertEqual(AllDayRules.shared.LABEL, "All day")
    }

    func testNeedsYouEmptyStateReachesSwift() {
        XCTAssertEqual(NeedsYouStackRules.shared.EMPTY_LINE, "Nothing needs you")
        XCTAssertEqual(NeedsYouStackRules.shared.EMPTY_CAPTION, "Approvals, replies and decisions land here.")
        // Fold review 2026-10-12 17:56, item 3: messages waiting change the line; the after-work card names people.
        XCTAssertEqual(NeedsYouStackRules.shared.emptyLine(toCatchUp: 9), "Nothing to decide · 9 messages to catch up on")
        XCTAssertEqual(NeedsYouStackRules.shared.emptyLine(toCatchUp: 0), "Nothing needs you")
        // Walk-through A22: beside mail to answer or renewals found, nothing is left to decide, not "nothing needs you".
        XCTAssertEqual(NeedsYouStackRules.shared.emptyLineBeside(toCatchUp: 0, waitingElsewhere: 4), "Nothing to decide")
        XCTAssertEqual(NeedsYouStackRules.shared.emptyLineBeside(toCatchUp: 0, waitingElsewhere: 0), "Nothing needs you")
        // Walk-through 2026-11-22 A9: the caption names a possible scam still waiting, never "nothing".
        XCTAssertEqual(NeedsYouStackRules.shared.captionBeside(toAnswer: 2, renewals: 0, scams: 1),
                       "Still waiting on you: 2 emails to answer · 1 possible scam to check")
        XCTAssertEqual(NeedsYouStackRules.shared.waitingElsewhere(toAnswer: 0, renewals: 0, scams: 1), 1)
        XCTAssertEqual(AfterWorkSummary.companion.OPEN_LABEL, "Open")
        XCTAssertNil(AfterWorkSummary(people: []).namesLine)
        XCTAssertEqual(AfterWorkSummary(people: []).toCatchUp, 0)
    }

    /// Can't see the animations (2026-10-08): the Motion check and the build line reach Swift.
    /// Weather (slice 1): the server's forecast text decodes in Swift and the words Today's line uses come across.
    func testWeatherReachesSwift() {
        let hours = WeatherCodec.shared.decodeHours(s: "497000|14,2,10;12,61,70")
        XCTAssertEqual(hours.map(\.tempC), [14, 12])
        XCTAssertEqual(hours.last?.startMs, Int64(497_001) * 3_600_000)
        XCTAssertEqual(WeatherCodec.shared.decodeDays(s: "2026-10-09=8,15,61,70").first?.maxC, 15)
        XCTAssertEqual(WeatherRules.shared.words(code: 61), "light rain")
        XCTAssertTrue(WeatherRules.shared.isWet(h: hours[1]))
        XCTAssertFalse(WeatherRules.shared.isWet(h: hours[0]))
        // Weather slice 2: rain on the Day ring is a band of the track, two hours = 30°.
        let rain = DayBand(startMinute: 960, endMinute: 1080, current: false)
        XCTAssertEqual(rain.sweepDegrees, 30, accuracy: 0.01)
        XCTAssertEqual(rain.startDegrees, 240, accuracy: 0.01)
    }

    /// Weather place setting: what the Calendars sheet's field accepts and the line it shows reach Swift.
    func testWeatherPlaceReachesSwift() {
        // Rule 13: home is About you's (invented here), never the code's; the generic place stands in without one.
        XCTAssertEqual(WeatherPlaceRules.shared.FALLBACK, "London")
        _ = Household.shared.usePlaces(home: "Oakfield", work: "", assistantNumber: "")
        defer { _ = Household.shared.set(n: HouseholdNames.companion.EMPTY) }
        XCTAssertEqual(WeatherPlaceRules.shared.defaultName, "Oakfield")
        XCTAssertEqual(WeatherPlaceRules.shared.normalize(input: "  St   Neots "), "St Neots")
        XCTAssertNil(WeatherPlaceRules.shared.normalize(input: "123"))
        XCTAssertTrue(WeatherPlaceRules.shared.accepts(input: "Bedford"))
        XCTAssertFalse(WeatherPlaceRules.shared.accepts(input: "<b>"))
        XCTAssertTrue(WeatherPlaceRules.shared.isHome(name: "oakfield"))
        let home = WeatherForecast(place: "London", hours: [], days: [], asked: "Xyzzy", found: false)
        let lit = WeatherPlaceRules.shared.view(wanted: "Xyzzy", f: home, home: WeatherPlaceRules.shared.aboutHome)
        XCTAssertTrue(lit.lit)
        XCTAssertEqual(lit.line, "Couldn't find “Xyzzy” — showing London. Try the nearest town.")
        XCTAssertTrue(WeatherPlaceRules.shared.view(wanted: "Bedford", f: home, home: "Oakfield").pending)
        XCTAssertEqual(WeatherPlaceRules.shared.view(wanted: nil, f: WeatherForecast.companion.EMPTY, home: nil), WeatherPlaceView.companion.NO_HOME)
    }

    /// MEKA's voice: Talk cuts a line into the pieces it asks MEKA's server to say, in Swift as on the Fold.
    func testSpeechPiecesReachSwift() {
        XCTAssertEqual(SpeechRules.shared.pieces(text: "You've got three things today. Training is at 18:00. Anything else?"),
                       ["You've got three things today.", "Training is at 18:00. Anything else?"])
        XCTAssertEqual(SpeechRules.shared.pieces(text: "  "), [])
        XCTAssertEqual(SpeechRules.shared.FIRST_AUDIO_MS, 4000)
        // The spoken brief: short pieces, three asked for at once, a late one waited for in MEKA's voice.
        let read = SpeechRules.shared.pieces(text: "Good morning, Meka. Max's under-sevens play Hilltop at ten o'clock.", reading: true)
        XCTAssertEqual(read, ["Good morning, Meka.", "Max's under-sevens play Hilltop at ten o'clock."])
        XCTAssertEqual(SpeechRules.shared.ahead(reading: true), 3)
        XCTAssertEqual(SpeechRules.shared.waitMs(first: false, reading: true), 15000)
        // Rule 13, release 2: the children and clubs come from About you (invented here).
        _ = Household.shared.useTyped(children: "Max, U7\nFelix, U10", clubs: "OTFC Lindenbrook United, HRFC")
        defer { _ = Household.shared.useTyped(children: "", clubs: "") }
        XCTAssertEqual(FootballRules.shared.spokenFixture(title: "OTFC U10s v Wexley"), "Felix's under-tens play Wexley")
        XCTAssertEqual(MekaVoiceRules.shared.normalize(name: " device "), MekaVoiceRules.shared.DEVICE)
        XCTAssertEqual(SpeechRules.shared.usageLine(state: "on", month: "2026-10", usedChars: 12400, capChars: 1000000,
                                                    voice: "Amy", deviceChosen: false),
                       "Navilife's voice · Amy · 12,400 of 1,000,000 characters in October")
        XCTAssertNil(SpeechRules.shared.usageLine(state: "off", month: nil, usedChars: 0, capChars: 0, voice: nil, deviceChosen: false))
    }

    /// The voice picker (Weather and a voice, item 2): MEKA's voices first, then the Mac's own, reach Swift.
    func testVoicePickerReachesSwift() {
        let offered = [OfferedVoice(id: "Amy", gender: "Female", engine: "generative", provider: "polly"), OfferedVoice(id: "Brian", gender: "Male", engine: "neural", provider: "polly"),
                       OfferedVoice(id: "Aoede", gender: "Female", engine: "chirp3hd", provider: "google")]
        let v = VoicePickerRules.shared.view(state: "on", offered: offered, defaultVoice: "Amy", chosen: "Brian", usageLine: nil,
                                             mac: true, connected: true, loaded: true)
        XCTAssertEqual(v.choices.map(\.id), ["Aoede", "Amy", "Brian", "device"])
        XCTAssertEqual(v.choices.first?.group, "Google · Chirp 3 HD · British")
        XCTAssertEqual(VoicePickerRules.shared.googleLine(state: "on", usedChars: 84_213, freeChars: 1_000_000, fallbackAtChars: 900_000,
                                                         failedClock: nil, month: "2026-10"), "Google voices · 84k of 1M free this month")
        XCTAssertEqual(v.choices.filter(\.selected).map(\.id), ["Brian"])
        XCTAssertEqual(v.choices.last?.label, "This Mac's own voice")
        XCTAssertEqual(v.choices[1].detail, "British · female · most natural · Navilife's default")
        XCTAssertTrue(v.help.contains("Manage Voices"))
        XCTAssertTrue(VoicePickerRules.shared.SAMPLE.hasPrefix("Good morning, Meka."))
        // Natural voice, slice 2: ▶ Sample reads the start of today's brief.
        XCTAssertEqual(VoicePickerRules.shared.sampleFrom(script: "Good morning, Meka. It's Wednesday. Leave at 7:40."),
                       "Good morning, Meka. It's Wednesday.")
        XCTAssertEqual(VoicePickerRules.shared.sampleLine(words: VoicePickerRules.shared.SAMPLE), VoicePickerRules.shared.SAMPLE_STOCK)
    }

    /// Week 8, A15: Notifications says its rule once, behind the ⓘ, true to the settings; only Turn on is gold.
    func testNotificationsPageReachesSwift() {
        let page = NotificationsPageRules.shared
        let info = page.info(settings: nil, mac: true)
        XCTAssertTrue(info.contains("so quiet in between is normal"))
        XCTAssertTrue(info.contains(page.quietHeld(digestsOn: true)))
        XCTAssertTrue(info.contains(page.DIGEST_IS))
        // Week 9, A12 (g14 10): a few lines, not twelve.
        XCTAssertLessThanOrEqual(LifePageRules.shared.words(text: info), LifePageRules.shared.INFO_MAX_WORDS)
        XCTAssertTrue(page.ALLOW_IS_GOLD)
        XCTAssertFalse(page.TEST_IS_GOLD)
        // Week 9, A11 (g14 3): why nothing reaches this Mac is one card's line, in ink, over Turn on.
        XCTAssertTrue(page.OFF_IN_CARD)
        XCTAssertFalse(page.OFF_IS_RED)
        XCTAssertEqual(page.offCardLine(allowed: false, deviceOff: false, mac: true), "System Settings blocks notifications, so nothing reaches this Mac.")
        XCTAssertNil(page.offCardLine(allowed: true, deviceOff: false, mac: true))
        // Week 10, A11 (g16 6): blocked is said once, by the card; This Mac's menu waits until notifications are allowed.
        XCTAssertTrue(page.BLOCKED_SAID_ONCE)
        XCTAssertFalse(page.alertsRowShown(allowed: false, deviceOff: false))
        XCTAssertTrue(page.alertsRowShown(allowed: false, deviceOff: true))
        XCTAssertTrue(page.alertsRowShown(allowed: true, deviceOff: false))
    }

    /// Week 8, A15: Obi's voice keeps its help behind the ⓘ and one gold thing; the Mac's Live card says what goes to Google.
    func testVoicePageReachesSwift() {
        let page = VoicePageRules.shared
        // Week 9 A12 (help in sentences): the ⓘ names where a better voice is, in fewer words than the full path.
        XCTAssertTrue(page.info(mac: true).contains("Spoken Content"))
        let live = LiveTalkRules.shared.view(on: false, voice: nil, meterKnown: true, configured: true, level: "ok", spentPence: 40, capPence: 500)
        let lines = page.liveLines(v: live, mac: true)
        XCTAssertEqual(lines.first, "Obi answers as he does now")
        XCTAssertEqual(lines.last, LiveModeRules.shared.SHARING)
        XCTAssertTrue(page.CHOSEN_DOT_IS_GOLD)
        XCTAssertFalse(page.DEVICE_DOT_IS_GOLD)
    }

    /// The Mac's own voices one by one, with speed and pitch (Weather and a voice, slice 10): the section's rows and the
    /// one-line setting kept in UserDefaults reach Swift.
    func testDeviceVoicesReachSwift() {
        let voices = [
            DeviceVoice(name: "com.apple.voice.compact.en-GB.Daniel", displayName: "Daniel", language: "en-GB", quality: 1,
                        engine: "Apple", needsNetwork: false, installed: true),
            DeviceVoice(name: "com.apple.voice.premium.en-GB.Serena", displayName: "Serena (Premium)", language: "en-GB", quality: 3,
                        engine: "Apple", needsNetwork: false, installed: true),
        ]
        let d = DeviceVoiceRules.shared.view(voices: voices, settings: DeviceVoiceSettings.companion.DEFAULT, mac: true, expanded: false)
        XCTAssertEqual(d.title, "This Mac's voices")
        XCTAssertEqual(d.rows.map(\.label), ["Automatic", "Serena", "Daniel"])
        XCTAssertEqual(d.rows[1].detail, "Apple · British · Premium")
        XCTAssertEqual(d.rateLine, "Speed · normal")
        let s = DeviceVoiceSettings(voice: "com.apple.voice.compact.en-GB.Daniel", rate: 1.2, pitch: 0.9)
        XCTAssertEqual(DeviceVoiceRules.shared.decode(line: DeviceVoiceRules.shared.encode(s: s)), s)
        XCTAssertEqual(DeviceVoiceRules.shared.pick(voices: voices, settings: s)?.name, "com.apple.voice.compact.en-GB.Daniel")
        XCTAssertEqual(DeviceVoiceRules.shared.macRate(r: 1.2), 0.6, accuracy: 0.001)
        XCTAssertEqual(DeviceVoiceRules.shared.pitchLine(p: 0.9), "Pitch · 10% lower")
    }

    /// Talk without tapping the mic (slice 1): the Talk sheet's words reach Swift.
    func testTalkSetupReachesSwift() {
        let v = TalkStartRules.shared.setup(mac: true, assistantHeld: false, samsung: false)
        XCTAssertEqual(v.title, "Talk")
        XCTAssertEqual(v.sections.map(\.label), ["On the Mac", "Safety"])
        XCTAssertTrue(v.sections[0].status.contains("⌥Space"))
        XCTAssertNil(v.sections[0].action)
        XCTAssertEqual(TalkStartRules.shared.fromAction(action: "android.intent.action.ASSIST"), TalkStart.sideButton)
    }

    /// ⌥Space from any app: the Talk sheet's order, the switch's words and the taken line reach Swift.
    func testTalkAnywhereReachesSwift() {
        XCTAssertTrue(TalkAnywhereRules.shared.DEFAULT_ON)
        let v = TalkAnywhereRules.shared.macSetup(anywhere: true, taken: false, listenOnOpen: false, talkOver: true)
        XCTAssertEqual(v.sections.map(\.label), ["On the Mac", "From any app", "When I open Navilife", "Talk over Navilife", "Safety"])
        XCTAssertTrue(v.sections[0].status.contains("in any app"))
        XCTAssertEqual(v.sections[1].action, "Turn off")
        XCTAssertTrue(v.sections[1].lit)
        let taken = TalkAnywhereRules.shared.section(on: true, taken: true)
        XCTAssertFalse(taken.lit)
        XCTAssertTrue(taken.status.contains("Another app"))
        XCTAssertEqual(TalkAnywhereRules.shared.section(on: false, taken: false).action, "Turn on")
    }

    /// Talking over MEKA: the detector, the orb's line and the sheet's switch reach Swift.
    func testTalkOverMekaReachesSwift() {
        XCTAssertTrue(BargeInRules.shared.DEFAULT_ON)
        XCTAssertEqual(TalkOrb.shared.label(phase: .speaking, mac: true, talkOver: true), "Talk or click to interrupt")
        XCTAssertEqual(TalkOrb.shared.label(phase: .speaking, mac: true, talkOver: false), "Click to interrupt")
        // MEKA's echo at -25 dBFS for a second, then Meka at -8 dBFS: MEKA stops once it has kept up.
        var s = BargeInRules.shared.start()
        var stoppedAt: Int64?
        for i in 0..<100 {
            let now = Int64(i * 20)
            let step = BargeInRules.shared.step(s: s, levelDbfs: i < 50 ? -25 : -8, playing: true, output: .speaker, nowMs: now)
            s = step.state
            if step.interrupt { stoppedAt = now; break }
        }
        XCTAssertEqual(stoppedAt, 1_000 + BargeInRules.shared.SPEAKER.sustainMs)
        let section = BargeInRules.shared.section(on: false, mac: true)
        XCTAssertEqual(section.label, "Talk over Navilife")
        XCTAssertEqual(section.action, "Turn on")
    }

    /// The orb speed pass, slice 7: the mic open during the hello reaches Swift.
    func testHelloListenReachesSwift() {
        let hello = "Good evening, Alex. Anything you'd like?"
        XCTAssertTrue(HelloListenRules.shared.opensMic(talkOver: true, output: .headphones))
        XCTAssertFalse(HelloListenRules.shared.opensMic(talkOver: true, output: .speaker))
        XCTAssertEqual(HelloListenRules.shared.his(heard: "anything you'd like what's on", hello: hello), "what's on")
        XCTAssertTrue(HelloListenRules.shared.isHim(heard: "anything you'd like what's on", hello: hello, playing: true))
        XCTAssertTrue(HelloListenRules.shared.onlyEcho(heard: "good evening Alex", hello: hello))
        let tuning = HelloListenRules.shared.tuning(output: .speaker, hello: true)
        XCTAssertEqual(tuning.sustainMs, 240)
        let greeted = TalkFlow.shared.greet(greeting: hello)
        XCTAssertEqual(TalkFlow.shared.overHello(s: greeted.session).session.phase, .listening)
        XCTAssertTrue(TalkFlow.shared.spokeListening(s: greeted.session).effects.isEmpty)
        let step = BargeInRules.shared.stepWith(s: BargeInRules.shared.start(), levelDbfs: -8, playing: true, tuning: tuning, nowMs: 0)
        XCTAssertFalse(step.interrupt)
    }

    /// "Listen when I open MEKA" on the Mac: the sheet's section, the open and Dock rules and the room check reach Swift.
    func testTalkOnOpenReachesSwift() {
        let on = TalkOnOpenRules.shared.section(on: true, mac: true)
        XCTAssertEqual(on.label, TalkOnOpenRules.shared.LABEL)
        XCTAssertEqual(on.action, "Turn off")
        XCTAssertTrue(on.lit)
        XCTAssertTrue(on.status.contains("Dock"))
        XCTAssertEqual(TalkOnOpenRules.shared.section(on: false, mac: true).action, "Turn on")
        // Walk-through week 8, A6: Off shows only its Off line, never how it listens when on.
        XCTAssertTrue(TalkOnOpenRules.shared.section(on: false, mac: true).steps.isEmpty)
        XCTAssertEqual(TalkOnOpenRules.shared.macOpenStart(plainOpen: true, listenOnOpen: true, micAllowed: true)?.name, "OPEN")
        XCTAssertNil(TalkOnOpenRules.shared.macOpenStart(plainOpen: true, listenOnOpen: false, micAllowed: true))
        XCTAssertNil(TalkOnOpenRules.shared.macOpenStart(plainOpen: true, listenOnOpen: true, micAllowed: false))
        XCTAssertTrue(TalkOnOpenRules.shared.reopenFromBackground(msSinceActivated: nil))
        XCTAssertTrue(TalkOnOpenRules.shared.reopenFromBackground(msSinceActivated: KotlinLong(longLong: 200)))
        XCTAssertFalse(TalkOnOpenRules.shared.reopenFromBackground(msSinceActivated: KotlinLong(longLong: 5_000)))
        XCTAssertTrue(TalkOnOpenRules.shared.tooNoisyAt(rms: 0.06))
        XCTAssertFalse(TalkOnOpenRules.shared.tooNoisyAt(rms: 0.003))
        XCTAssertTrue(TalkOnOpenRules.shared.windowLapsed(startedAtMs: 0, nowMs: 6_000, speechBegan: false))
        XCTAssertEqual(TalkProblem.tooNoisy.macLine, "Too noisy — click to talk")
    }

    /// Fold review 2026-10-09 07:26, item 2: the watch face's hands, markers and rim reach Swift.
    func testWatchFaceReachesSwift() {
        let rules = WatchFaceRules.shared
        let hands = rules.hands(minuteOfDay: 7 * 60 + 21, msIntoMinute: 0, secondEpochMs: 15_000)
        XCTAssertEqual(hands.hourDegrees, 220.5, accuracy: 0.01)
        XCTAssertEqual(hands.minuteDegrees, 126, accuracy: 0.01)
        XCTAssertEqual(hands.secondDegrees, 90, accuracy: 0.01)
        XCTAssertEqual(rules.markers().filter { $0.major }.map(\.hour), [12, 3, 6, 9])
        XCTAssertEqual(rules.rimStrokeDp(sizeDp: DayRingHeader.shared.COMPACT_DP), 4)
        XCTAssertEqual(WatchFace.companion.EMPTY.spokenLine, "Watch face. Next 12 hours: nothing booked. Tap for your whole day.")
        XCTAssertTrue(WatchFace.companion.EMPTY.arcs.isEmpty)
    }

    /// Watch face item (2026-10-12/13): the thinner bezel, its hairline and glow, and the thin glowing second hand reach Swift.
    func testHeaderCollapseReachesSwift() {
        let rules = HeaderCollapseRules.shared
        let wide = DayRingHeader.shared.WIDE_DP
        XCTAssertTrue(rules.collapses(cover: false, mac: true))
        XCTAssertEqual(rules.faceScale(shown: 0, fullDp: wide), 1, accuracy: 0.001)
        XCTAssertEqual(rules.faceDp(shown: 1, fullDp: wide), Float(rules.COMPACT_DP), accuracy: 0.001)
        XCTAssertEqual(rules.shown(progress: rules.progress(firstIndex: 0, offsetPx: 60, rangePx: 120), reduced: true), 1, accuracy: 0.001)
        XCTAssertFalse(rules.barShown(shown: 0))
        XCTAssertEqual(rules.compactLine(dateLabel: "Tue 13 Oct", weatherLine: "14° · light rain"), "Tue 13 Oct · 14°")
    }

    func testWatchFaceLookReachesSwift() {
        let look = WatchFaceLook.shared
        let wide = DayRingHeader.shared.WIDE_DP
        XCTAssertEqual(look.bezelDp(sizeDp: wide), 1.5, accuracy: 0.001)
        XCTAssertGreaterThanOrEqual(look.bezelDp(sizeDp: WatchFaceRules.shared.COVER_DP), 1.2)
        XCTAssertLessThanOrEqual(look.arcStrokeDp(sizeDp: wide), 1.5)
        XCTAssertGreaterThanOrEqual(look.bleedDp(sizeDp: WatchFaceRules.shared.COVER_DP), 6)
        XCTAssertEqual(look.NEEDLE_DARK_ARGB, 0xFFECD79E)
        XCTAssertLessThan(look.hairlineRadiusDp(sizeDp: wide), look.bezelRadiusDp(sizeDp: wide))
        XCTAssertEqual(look.bezelAlpha(glow: 0.6, shown: 0), look.BEZEL_DRAW_ALPHA, accuracy: 0.001)
        XCTAssertGreaterThan(look.blurAlpha(i: 0, glow: 1), look.blurAlpha(i: 2, glow: 1))
        XCTAssertEqual(look.needleDp(sizeDp: wide), 1.2, accuracy: 0.001)
        XCTAssertGreaterThan(look.needleReachDp(sizeDp: wide), look.needleTailDp(sizeDp: wide))
        let halo = look.halo(sizeDp: wide)
        XCTAssertEqual(halo.count, 3)
        XCTAssertEqual(halo.first?.widthDp ?? 0, 5, accuracy: 0.001)
        XCTAssertGreaterThan(halo.first?.blurDp ?? 0, 0)
        XCTAssertEqual(WatchFaceRules.shared.headerDp(cover: false), wide)
        XCTAssertLessThan(WatchFaceRules.shared.headerDp(cover: true), DayRingHeader.shared.COMPACT_DP)
    }

    /// Under "Nothing needs you" (Fold reviews 2026-10-09): the core's habits / Waiting on / renewals reach Swift.
    func testNeedsYouMeanwhileReachesSwift() {
        let m = NeedsYouMeanwhileRules.shared.build(goals: nil, lists: nil, comingUp: [])
        XCTAssertTrue(m.isEmpty)
        XCTAssertTrue(m.sections.isEmpty)
        XCTAssertNil(m.habitsLine)
        XCTAssertEqual(NeedsYouMeanwhileRules.shared.HABITS_LABEL, "Habits today")
        XCTAssertEqual(NeedsYouMeanwhileRules.shared.WAITING_LABEL, "Waiting on")
        XCTAssertEqual(NeedsYouMeanwhileRules.shared.more(total: 5), "+2 more")
        XCTAssertNil(NeedsYouMeanwhileRules.shared.more(total: 3))
        // Fold review 2026-10-12 17:56, slice 4: Coming up (the next two reminders) and Break it down.
        let line = MeanwhileLine(id: "a", title: "Renew passport", meta: "Reminder · Today · 18:00")
        let c = NeedsYouMeanwhileRules.shared.build(goals: nil, lists: nil, comingUp: [line, line, line])
        XCTAssertEqual(c.comingUp.count, 2)
        XCTAssertEqual(c.sections, [NeedsYouMeanwhileRules.shared.COMING_LABEL])
        XCTAssertEqual(NeedsYouMeanwhileRules.shared.COMING_LABEL, "Coming up")
        XCTAssertEqual(CoverNowRules.shared.BREAK_DOWN_LABEL, "Break it down")
        XCTAssertNotEqual(NowAction.breakDown, NowAction.openTask)
    }

    /// Requests slice 4: what Add on a request card says reaches Swift, and answering a card that isn't there is a no-op.
    func testRequestAnswersReachSwift() async throws {
        let thu: Int64 = 20_741 // Thu 15 Oct 2026
        let home = RequestAcceptRules.shared.doneLine(plan: RequestPlan.HomeDay(day: thu), kind: .workFromHome, today: thu - 6,
                                                      provider: nil, isWorkDay: true)
        XCTAssertEqual(home, "Thu 15 Oct: work from home")
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "requests-\(UUID().uuidString).db", deviceKey: nil
        )
        XCTAssertTrue(core.requests.value.isEmpty)
        let none = try await core.acceptRequest(cardId: "nope#0")
        XCTAssertNil(none)
    }

    /// Requests' notices (V1): the Notifications sheet lists the source, and "Straight away" (set on the Fold) syncs
    /// into the Mac's settings, so the Mac's governor posts that person's requests at once too.
    func testRequestNoticesReachSwift() async throws {
        let labels = (0..<Int(NotifyRules.shared.sourceCount)).map {
            NotifyRules.shared.sourceLabel(s: NotifyRules.shared.sourceAt(index: Int32($0)))
        }
        XCTAssertTrue(labels.contains("Requests from people you watch"))
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "request-now-\(UUID().uuidString).db", deviceKey: nil
        )
        try await core.setRequestNotifyNow(name: "Wife", on: true)
        XCTAssertTrue(core.notificationSettings.value.notifiesNow(name: "wife"))
        XCTAssertEqual(RequestWatchRules.shared.notifyLabel(on: true), "Straight away")
    }

    /// The spoken morning brief (Weather and a voice, slice 8): the script the brief sheet's Listen reads reaches Swift.
    func testBriefSpeechReachesSwift() {
        XCTAssertEqual(BriefSpeech.shared.script(v: MorningBriefView.companion.EMPTY, name: "Meka"),
                       "Good morning, Meka. Nothing's planned yet. That's your morning.")
        XCTAssertEqual(BriefSpeech.shared.spokenDate(label: "Fri 9 Oct"), "Friday 9 October")
        XCTAssertEqual(BriefSpeech.shared.clean(text: "9–15°, light rain from 15:00 — take a coat"),
                       "9 to 15 degrees, light rain from 15:00, take a coat")
    }

    /// One name everywhere (2026-10-21): Today's greeting and the brief's title read About you's name through the core.
    func testCallNameReachesSwift() {
        XCTAssertEqual(CallNameRules.shared.todayGreeting(hour: 19, shownName: "Alex Smith"), "Good evening, Alex")
        XCTAssertEqual(CallNameRules.shared.todayGreeting(hour: 2, shownName: nil), "Good night")
        XCTAssertEqual(CallNameRules.shared.opening(greeting: "Good morning", name: nil), "Good morning.")
    }

    /// A morning brief worth listening to, slice 1: the brief sheet's Listen reads the chief-of-staff script.
    func testBriefScriptReachesSwift() {
        let s = BriefScriptRules.shared.script(v: MorningBriefView.companion.EMPTY, name: "Meka")
        XCTAssertTrue(s.hasPrefix("Good morning, Meka. Nothing's planned yet. "), s)
        XCTAssertTrue(s.hasSuffix(BriefScriptRules.shared.CLOSE), s)
        XCTAssertGreaterThan(BriefScriptRules.shared.lineCount, 30)
        XCTAssertEqual(BriefScriptRules.shared.clock(min: 17 * 60 + 30), "half past 5")
    }

    /// A morning brief worth listening to, slice 2: the AI's brief is checked against the facts before the Mac reads it.
    func testBriefAiCheckReachesSwift() {
        let facts = ["Good morning, Meka.", "It's Monday 12 October.", "One thing to focus on: Renew passport, it's up next."]
        let kept = BriefAiRules.shared.check(answer: "Good morning, Meka. It's Monday 12 October. Lunch with Priya. Renew passport is up next.", facts: facts, maxChars: BriefScriptRules.shared.MAX_CHARS)
        XCTAssertEqual(kept, ["Good morning, Meka.", "It's Monday 12 October.", "Renew passport is up next."])
        let s = BriefAiRules.shared.script(kept: kept, v: MorningBriefView.companion.EMPTY)
        XCTAssertTrue(s?.hasSuffix(BriefScriptRules.shared.CLOSE) == true)
        XCTAssertNil(BriefAiRules.shared.script(kept: [], v: MorningBriefView.companion.EMPTY))
        XCTAssertEqual(BriefAiRules.shared.WAIT_MS, 6_000)
    }

    /// A morning brief worth listening to, slice 3: Short · Standard · Full and the Focus rows reach the Mac's sheet.
    func testBriefLengthAndFocusReachSwift() {
        let v = MorningBriefView.companion.EMPTY
        XCTAssertEqual(v.lengths.map(\.label), ["Short", "Standard", "Full"])
        XCTAssertEqual(v.lengths.first(where: \.chosen)?.id, "standard")
        XCTAssertTrue(v.focusLines.isEmpty)
        XCTAssertNil(v.focusMore)
        XCTAssertNil(v.needsYouLine)
        XCTAssertNil(v.focusCardLine)
        XCTAssertFalse(v.oneLiner.isEmpty)
        XCTAssertEqual(BriefLength.full.label, "Full")
        XCTAssertEqual(BriefCardRules.shared.caption(why: "it's overdue"), "Overdue")
    }

    /// Morning brief slice 4: who's waiting on you reaches Swift (the sheet's rows; the brief says them).
    func testBriefAsksReachSwift() {
        XCTAssertTrue(MorningBriefView.companion.EMPTY.asks.isEmpty)
        let note = MessageRequestRules.shared.voiceNoteProposal(personName: "Mum")
        XCTAssertEqual(BriefScriptRules.shared.askSaid(who: "Mum", p: note, today: 0), "Mum sent you a voice note to listen to.")
        let a = BriefAsk(id: "v-1", who: "Dave", line: "Urgent · Voice message from Dave · 16:10", spoken: "Dave left an urgent voice message at 4:10.", urgent: true)
        XCTAssertTrue(a.urgent)
        XCTAssertEqual(a.line, "Urgent · Voice message from Dave · 16:10")
    }

    /// Morning brief slice 5: "plan my day" said to Talk ends the conversation, then opens the planner.
    func testPlanMyDayFromTalkReachesSwift() {
        let reply = TalkRules.shared.reply(utterance: "plan my day please", pendingCards: 0)
        XCTAssertEqual((reply as? TalkReplyOpen)?.place, TalkPlace.plan)
        let said = TalkFlow.shared.heard(s: TalkFlow.shared.start().session, utterance: "plan my day")
        XCTAssertEqual((said.effects.first as? TalkEffectSpeak)?.text, TalkOpenRules.shared.OPENING_PLAN)
        let done = TalkFlow.shared.spoke(s: said.session)
        XCTAssertTrue(done.effects.first is TalkEffectEnd)
        XCTAssertEqual((done.effects.last as? TalkEffectOpen)?.place, TalkPlace.plan)
        XCTAssertNil(done.session.openAfter)
    }

    /// Inbox autopilot, slice 7b: "clear my inbox" said to Talk ends the conversation, then starts the ten-minute inbox.
    func testClearMyInboxFromTalkReachesSwift() {
        let reply = TalkRules.shared.reply(utterance: "clear my inbox", pendingCards: 0)
        XCTAssertEqual((reply as? TalkReplyOpen)?.place, TalkPlace.inbox)
        let said = TalkFlow.shared.heard(s: TalkFlow.shared.start().session, utterance: "go through my emails")
        XCTAssertEqual((said.effects.first as? TalkEffectSpeak)?.text, TalkOpenRules.shared.OPENING_INBOX)
        let done = TalkFlow.shared.spoke(s: said.session)
        XCTAssertEqual((done.effects.last as? TalkEffectOpen)?.place, TalkPlace.inbox)
        XCTAssertEqual(NoticeSource.mailMoment.label, "Ten-minute inbox")
    }

    /// Voice notes, slice 3: "take a voice note" said to Talk on the Mac opens the voice note sheet; the Mac's notes
    /// use the phone's index format and the core's rows say "this Mac".
    func testVoiceNoteOnTheMacReachesSwift() {
        let said = TalkFlow.shared.heard(s: TalkFlow.shared.start().session, utterance: "take a voice note",
                                         places: TalkOpenRules.shared.MAC)
        XCTAssertEqual((said.effects.first as? TalkEffectSpeak)?.text, VoiceNoteRules.shared.OPENING)
        let done = TalkFlow.shared.spoke(s: said.session)
        XCTAssertEqual((done.effects.last as? TalkEffectOpen)?.place, TalkPlace.voiceNote)
        let rules = VoiceNoteRules.shared
        let note = rules.made(id: "vn1", atMs: 1_791_668_400_000, durationMs: 83_000, segments: ["ring the garage"], failed: false)
        XCTAssertEqual(note.transcript, "Ring the garage.")
        XCTAssertEqual(note.words, VoiceNoteWords.heard)
        let back = rules.decode(text: rules.encodeList(notes: [note]))
        XCTAssertEqual(back.map(\.id), ["vn1"])
        XCTAssertEqual(rules.toggledKeep(note: note).kept, true)
        XCTAssertNil(rules.tidied(note: note, cards: -1, tidy: "", people: []))
        XCTAssertEqual(rules.tidied(note: note, cards: 2, tidy: "Ring the garage.", people: ["Sam"])?.tidy, "Ring the garage.")
        XCTAssertEqual(rules.noWordsLineMac(words: VoiceNoteWords.failed, noOnDevice: true), rules.MAC_NO_ON_DEVICE)
    }

    /// Morning brief, slice 7: the brief's Listen hands over to Talk (8 s) only after a finished read that ends asking.
    func testBriefFollowOnReachesSwift() {
        let script = "Good morning, Meka. " + BriefScriptRules.shared.CLOSE
        XCTAssertTrue(BriefFollowOnRules.shared.handOff(script: script, finished: true, micAllowed: true))
        XCTAssertFalse(BriefFollowOnRules.shared.handOff(script: script, finished: true, micAllowed: false))
        XCTAssertEqual(BriefFollowOnRules.shared.WINDOW_MS, 8_000)
        let start = TalkFlow.shared.afterBrief()
        XCTAssertEqual(start.session.phase, TalkPhase.listening)
        XCTAssertTrue(start.effects.first is TalkEffectListen)
        let more = TalkFlow.shared.heard(s: start.session, utterance: "more news")
        XCTAssertEqual((more.effects.first as? TalkEffectReadOut)?.read.kind, ReadOut.Kind.headlines)
    }

    /// Fold review 2026-10-09 07:26, item 7: the brief's Today rows (one left edge; a task carries its id for the tick).
    func testBriefDayLinesReachSwift() {
        let task = BriefRules.shared.dayLine(r: TomorrowRow(id: "t-milk", time: nil, title: "Buy milk", isEvent: false, detail: "Overdue"))
        XCTAssertEqual(task.taskId, "milk")
        XCTAssertEqual(task.caption, "Overdue")
        XCTAssertTrue(task.lit)
        let event = BriefRules.shared.dayLine(r: TomorrowRow(id: "e-1", time: "09:30", title: "Standup", isEvent: true, detail: nil))
        XCTAssertNil(event.taskId)
        XCTAssertEqual(event.spoken, "Event, Standup, 09:30")
        XCTAssertTrue(MorningBriefView.companion.EMPTY.dayLines.isEmpty)
    }

    /// The Tomorrow peek and sheet (Meka 2026-10-26): when the peek shows, a row's task, and a move's rows leave at once.
    func testTomorrowPeekAndSheetReachSwift() {
        // Walk-through 2026-12-01 A16: Shut down is the sheet's one gold button; Lighten tomorrow is outlined.
        XCTAssertTrue(ShutdownRules.shared.gold(label: ShutdownRules.shared.SHUT_DOWN, doneToday: false))
        XCTAssertFalse(ShutdownRules.shared.gold(label: FeelingRules.shared.LIGHTEN, doneToday: false))
        // Walk-through 2026-12-06 A15: no gold outlines or gold links beside Shut down.
        XCTAssertFalse(ShutdownRules.shared.OUTLINE_IS_GOLD)
        XCTAssertFalse(ShutdownRules.shared.LINK_IS_GOLD)
        XCTAssertFalse(ShutdownRules.shared.goldInk(label: "Set alarm", doneToday: false))
        XCTAssertTrue(ShutdownRules.shared.peekShown(minute: 17 * 60, startMinute: 17 * 60 + 30, doneToday: false))
        XCTAssertFalse(ShutdownRules.shared.peekShown(minute: 16 * 60 + 59, startMinute: 17 * 60 + 30, doneToday: false))
        let task = TomorrowRow(id: "t-gym", time: "07:40", title: "Gym", isEvent: false, detail: nil)
        let event = TomorrowRow(id: "e-1", time: "09:30", title: "Standup", isEvent: true, detail: nil)
        XCTAssertEqual(ShutdownRules.shared.taskIdOf(r: task), "gym")
        XCTAssertNil(ShutdownRules.shared.taskIdOf(r: event))
        let shown = InstantTaskRules.shared.tomorrow(rows: [task, event], taps: ["gym": TaskMove.dayAfter])
        XCTAssertEqual(shown.map(\.id), ["e-1"])
        XCTAssertEqual(InstantTaskRules.shared.what(move: TaskMove.today), "Today")
        // Tomorrow on Today, slice 3: the sheet's editor finds nothing once the task isn't tomorrow's; the Fold's swipe rule.
        XCTAssertNil(ShutdownRules.shared.taskOf(p: ShutdownView.companion.EMPTY.tomorrow, taskId: "gym"))
        // A15: under Shut down's tomorrow block the wake alarm says its day only when it's a different one.
        XCTAssertNil(ShutdownRules.shared.wakeDayShown(wakeDayLabel: "Tomorrow", p: ShutdownView.companion.EMPTY.tomorrow))
        XCTAssertEqual(ShutdownRules.shared.wakeDayShown(wakeDayLabel: "This morning · Wed 21 Oct", p: ShutdownView.companion.EMPTY.tomorrow), "This morning · Wed 21 Oct")
        XCTAssertEqual(ShutdownRules.shared.heading(p: ShutdownView.companion.EMPTY.tomorrow, titled: false).counts, "Nothing planned yet")
        XCTAssertTrue(ShutdownRules.shared.swipePages(dragDp: -80, velocityDp: 0, widthDp: 360, toTomorrow: true))
        XCTAssertFalse(ShutdownRules.shared.swipePages(dragDp: 80, velocityDp: 0, widthDp: 360, toTomorrow: true))
    }

    /// Morning brief read aloud: every headline shown is read ("From BBC Sport: …"), and a long read keeps MEKA's voice.
    func testBriefReadsEveryHeadlineInMekasVoice() {
        let shown = [
            BriefHeadline(id: "n1", title: "Barça win again", url: nil, meta: "BBC Sport · Barça · 1 h ago"),
            BriefHeadline(id: "n2", title: "Rates held", url: nil, meta: "BBC News · UK"),
        ]
        XCTAssertEqual(BriefSpeech.shared.news(headlines: shown),
                       ["In the news.", "From BBC Sport: Barça win again.", "From BBC News: Rates held."])
        XCTAssertEqual(SpeechRules.shared.firstWaitMs(reading: true), SpeechRules.shared.READ_FIRST_AUDIO_MS)
        XCTAssertTrue(SpeechRules.shared.onMiss(reading: true, resting: false) == .pieceOnDevice)
        XCTAssertTrue(SpeechRules.shared.onMiss(reading: false, resting: false) == .restOnDevice)
    }

    /// Voice never switches mid-conversation (2026-10-09): the hold rule, its budget and Activity's timing line reach Swift.
    func testVoiceHoldReachesSwift() {
        let now: Int64 = 1_000_000
        XCTAssertTrue(SpeechRules.shared.holds(reading: false, resting: false, lastMekaVoiceMs: KotlinLong(longLong: now - 60_000), nowMs: now))
        XCTAssertFalse(SpeechRules.shared.holds(reading: false, resting: false, lastMekaVoiceMs: nil, nowMs: now))
        XCTAssertFalse(SpeechRules.shared.holds(reading: true, resting: false, lastMekaVoiceMs: KotlinLong(longLong: now), nowMs: now))
        XCTAssertEqual(SpeechRules.shared.waitMs(first: true, reading: false), 4_000)
        XCTAssertEqual(SpeechRules.shared.budgetMs(first: true, reading: false, hold: true), 10_000)
        XCTAssertFalse(SpeechRules.shared.COMMON.contains { $0.hasPrefix("One moment") })
        XCTAssertFalse(AnswerWaitRules.shared.SPEAKS_WHILE_WAITING)
        XCTAssertEqual(AnswerWaitRules.shared.CUE_AFTER_MS, 2_500)
        XCTAssertNil(SpeechRules.shared.timingLine(timings: []))
        XCTAssertEqual(SpeechRules.shared.seconds(ms: 1_834), "1.8 s")
    }

    /// Activity completeness: the kept line, Export's label and the too-late line reach Swift.
    func testActivityExportReachesSwift() {
        let rules = ActivityExportRules.shared
        XCTAssertTrue(rules.keptLine(count: 2).hasSuffix("Export saves all 2 entries"))
        XCTAssertEqual(rules.LABEL, "Export")
        XCTAssertEqual(UndoOutcome.tooLate.line, "Too late to undo · change it by hand")
        // Week 8, A15: the help is behind the ⓘ, a paragraph each, and nothing on the page is gold.
        let page = ActivityPageRules.shared
        XCTAssertEqual(page.info(kept: nil, stopped: false, calls: false, running: []), page.HELP)
        XCTAssertTrue(page.info(kept: rules.keptLine(count: 2), stopped: true, calls: true, running: ["Obi's Live · 1 talk"]).hasSuffix("Obi's Live · 1 talk"))
        XCTAssertFalse(page.ACTION_IS_GOLD || page.CLOSE_IS_GOLD || page.SHOW_NAME_IS_GOLD)
        XCTAssertEqual(page.exportRow.title, rules.LABEL)
    }

    /// Activity's filter (activity log, slice 3): chips for the kinds there are, and the days narrowed to one kind.
    func testActivityFilterReachesSwift() {
        func row(_ id: String, _ kind: ActivityKind) -> ActivityRow {
            ActivityRow(id: id, time: "09:00", kind: kind, summary: "Something", detail: nil, why: "Why: a rule", canUndo: false, undoneLine: nil)
        }
        let view = ActivityView(weekLine: "This week: 1 reminder", days: [
            ActivityDay(day: 2, label: "Today", rows: [row("a", .reminded), row("b", .screened)]),
            ActivityDay(day: 1, label: "Yesterday", rows: [row("c", .reminded)]),
        ], emptyLine: ActivityRules.shared.EMPTY_LINE)
        let rules = ActivityRules.shared
        XCTAssertEqual(rules.filters(view: view).map(\.label), ["All", "Reminders · 2", "Calls · 1"])
        let calls = rules.filtered(view: view, filter: rules.filterNamed(name: "CALLS"))
        XCTAssertEqual(calls.days.map(\.label), ["Today"])
        XCTAssertEqual(rules.chosen(view: view, chosen: .calendar).name, "ALL")
    }

    /// Activity's daily count of MEKA's AI (default assistant item): Talk first, then Ask, then what MEKA read, and the cost.
    func testAiTodayLineReachesSwift() {
        let rules = AiTodayRules.shared
        XCTAssertNil(rules.line(today: []))
        let today = [AiDayUse(feature: "ask", calls: 2, microUsd: 6_000), AiDayUse(feature: "ask.talk", calls: 6, microUsd: 12_000)]
        XCTAssertEqual(rules.line(today: today), "Navilife's AI today · Talk 6 · Ask 2 · 2¢")
        XCTAssertEqual(rules.cost(microUsd: 1_200_000), "$1.20")
        XCTAssertEqual(rules.line(today: today, gbpPerUsdMicros: KotlinLong(value: 790_000)), "Navilife's AI today · Talk 6 · Ask 2 · 1p")
    }

    /// N-a-week habits (Fold review 2026-10-09 13:45, item 1): never "Behind" for a day off, the week's goes as slots.
    func testWeeklyHabitPaceReachesSwift() {
        let rules = GoalRules.shared
        let monday: Int64 = 4 // 1970-01-05
        XCTAssertEqual(rules.weeklyPace(target: 2, doneThisWeek: 0, doneToday: false, today: monday + 2, createdDay: monday), .onTrack)
        XCTAssertEqual(rules.weeklyPace(target: 2, doneThisWeek: 1, doneToday: false, today: monday + 5, createdDay: monday), .due)
        XCTAssertEqual(rules.leftLine(left: 1, days: 2), "1 left · 2 days to go")
        XCTAssertEqual(rules.weeklyMeta(pace: .onTrack, done: 1, weekTarget: 2, today: monday + 2), "1 of 2 this week")
    }

    /// Calm Today, slice 2: today's habits as dots on the watch face; a click near one ticks it, the undo bar names it.
    func testHabitDotsReachSwift() {
        let rules = HabitDotRules.shared
        let chips = [
            HabitChip(id: "s", title: "Stretch", done: false, behind: false, tickLabel: "Tick Stretch for today", count: nil, name: "Stretch"),
            HabitChip(id: "r", title: "Read", done: true, behind: false, tickLabel: "Untick Read for today", count: nil, name: "Read"),
        ]
        let dots = rules.dots(chips: chips)
        XCTAssertEqual(dots.map(\.degrees), [168, 192])
        XCTAssertFalse(rules.chipsShown(faceShown: true, chips: chips))
        XCTAssertTrue(rules.chipsShown(faceShown: false, chips: chips))
        let size = Int32(DayRingHeader.shared.WIDE_DP)
        let place = rules.place(dot: dots[0], sizeDp: size)
        XCTAssertEqual(rules.hit(dots: dots, xDp: place.xDp, yDp: place.yDp, sizeDp: size)?.id, "s")
        XCTAssertNil(rules.hit(dots: dots, xDp: 0, yDp: 0, sizeDp: size))
        XCTAssertEqual(rules.tickedLine(dot: dots[0], nowDone: true), "Stretch · done today")
        XCTAssertEqual(rules.spokenLine(dots: dots), " Habits: Stretch, not yet; Read, done.")
    }

    /// Calm Today, slice 3: Up next and the timeline lead Today, the moment cards follow them, and the opening
    /// stagger arrives in the same order.
    func testTodayOrderReachesSwift() {
        let rules = TodayOrderRules.shared
        // The Today rebuild, slice 2a: the day's tasks under Now and the evening card, the schedule under them.
        XCTAssertEqual(rules.ORDER, [TodaySlot.clear, .fromYesterday, .upNext, .evening, .needsYou, .anytime, .done, .timeline, .cards])
        XCTAssertTrue(rules.leads(slot: .timeline))
        XCTAssertFalse(rules.leads(slot: .cards))
        XCTAssertLessThan(rules.stagger(slot: .upNext), rules.stagger(slot: .cards))
        XCTAssertLessThan(rules.TIMELINE_ROWS_STEP, rules.stagger(slot: .cards))
        XCTAssertEqual(rules.SECTIONS, 7)
    }

    /// The Today rebuild, slice 2a: one evening card's steps and Today's head reach Swift for the Mac's slice.
    func testEveningCardReachesSwift() {
        let none = EveningCardRules.shared.evening(shutdown: ShutdownView.companion.EMPTY, review: ReviewCard.companion.NONE)
        XCTAssertNil(none)
        XCTAssertEqual(EveningCardRules.shared.LATER_UNTIL_MIN, 21 * 60)
        XCTAssertEqual(EveningCardRules.shared.head(open: [], done: [], upNext: nil).label, "Today")
        // Slice 2d-2c: the Mac's Later and Monday's REVIEW tile go through the core, as on the Fold.
        XCTAssertNil(EveningCardRules.shared.shown(card: nil, laterDay: KotlinLong(value: 100), today: 100, minute: 18 * 60))
        XCTAssertNil(EveningCardRules.shared.reviewForTile(review: nil, card: nil))
        XCTAssertEqual(EveningCardRules.shared.ADD_LINE, "+ Add tasks for today")
    }

    /// A hand-made gym habit is offered booking instead of a second "Add Gym" (Fold review 2026-10-09 13:45, item 2).
    func testGymBookOfferReachesSwift() {
        let rules = SessionRules.shared
        XCTAssertTrue(rules.isGymLike(title: "gym"))
        XCTAssertFalse(rules.isGymLike(title: "Gymnastics"))
        XCTAssertEqual(rules.bookOfferLabel(title: "gym"), "Let Navilife book “gym”")
        XCTAssertEqual(rules.bookedMinutes(minutes: 15), 60)
        XCTAssertFalse(rules.BOOK_OFFER_CAPTION.isEmpty)
    }

    /// A late planned task (Fold review 2026-10-09 13:45, item 3): "Since 09:15", Move to later and the undo line.
    func testLateTaskRulesReachSwift() {
        let rules = LateTaskRules.shared
        XCTAssertEqual(rules.sinceLabel(hhmm: "09:15"), "Since 09:15")
        XCTAssertEqual(rules.MOVE_LATER, "Move to later")
        XCTAssertEqual(rules.movedLine(title: "Send the invoice", hhmm: "15:30"), "Moved “Send the invoice” to 15:30")
        XCTAssertEqual(NowAction.later.name, "LATER")
    }

    /// The messages assistant's cards (V1, messages slice 3): the Mac copies, never sends.
    func testTriageReplyRulesReachSwift() {
        let rules = TriageReplyRules.shared
        let card = TriageCard(id: "wa-1", lane: .needsReply, personKey: "tunde", from: "Tunde · 14:02", gist: "Asks if you're coming",
                              draft: "Yes, see you then", app: .whatsapp, mentioned: false, atMs: 1_000, spoken: "Tunde", group: nil, askedBy: nil, number: nil, phoneLive: false, phoneSend: nil)
        XCTAssertEqual(rules.label(primary: rules.primary(card: card, live: false, canSend: false)), "Copy reply")
        XCTAssertEqual(rules.secondary(card: card), "Not now")
        XCTAssertEqual(rules.copiedLine(card: card), "Reply to Tunde copied")
        XCTAssertEqual(rules.notNowLine(card: card), "Not now · Tunde")
        XCTAssertEqual(card.lane.label, "Needs a reply")
        // WhatsApp replies, slice 1: with the chat's number the Mac's button opens WhatsApp with the reply typed.
        let numbered = TriageCard(id: "wa-2", lane: .needsReply, personKey: "tunde", from: "Tunde · 14:02", gist: "Asks if you're coming",
                                  draft: "Yes, see you then", app: .whatsapp, mentioned: false, atMs: 1_000, spoken: "Tunde", group: nil,
                                  askedBy: nil, number: "+447700900123", phoneLive: false, phoneSend: nil)
        let primary = rules.primary(card: numbered, live: false, canSend: false)
        XCTAssertEqual(rules.label(primary: primary), "Reply in WhatsApp")
        XCTAssertEqual(rules.replyLink(card: numbered, text: numbered.draft), "https://wa.me/447700900123?text=Yes%2C%20see%20you%20then")
        XCTAssertEqual(rules.routeLine(card: numbered, primary: primary), "Opens WhatsApp with your reply typed · you tap send")
        XCTAssertEqual(rules.routeLine(card: card, primary: rules.primary(card: card, live: false, canSend: false)), "Copies your reply · paste it in the chat")
        // WhatsApp replies, slice 2: while the Fold holds the notification the Mac's button asks the phone to send.
        let live = TriageCard(id: "wa-3", lane: .needsReply, personKey: "tunde", from: "Tunde · 14:02", gist: "Asks if you're coming",
                              draft: "Yes, see you then", app: .whatsapp, mentioned: false, atMs: 1_000, spoken: "Tunde", group: nil,
                              askedBy: nil, number: "+447700900123", phoneLive: true, phoneSend: nil)
        let viaPhone = rules.primary(card: live, live: false, canSend: false)
        XCTAssertEqual(viaPhone, .sendViaPhone)
        XCTAssertEqual(rules.label(primary: viaPhone), "Send (via your phone)")
        XCTAssertFalse(rules.waitingOnPhone(card: live))
        let waiting = TriageCard(id: "wa-3", lane: .needsReply, personKey: "tunde", from: "Tunde · 14:02", gist: "Asks if you're coming",
                                 draft: "Yes, see you then", app: .whatsapp, mentioned: false, atMs: 1_000, spoken: "Tunde", group: nil,
                                 askedBy: nil, number: "+447700900123", phoneLive: true, phoneSend: .waiting)
        XCTAssertTrue(rules.waitingOnPhone(card: waiting))
        XCTAssertEqual(rules.phoneSendLine(card: waiting), "Sending from your phone…")
    }

    /// Messages grouped per chat (slice 1): one card per conversation reaches Swift with its count and Done line.
    func testTriageChatsReachSwift() {
        let cards = (1...3).map { i in
            TriageCard(id: "g\(i)", lane: .fyi, personKey: i == 2 ? "obi" : "femi", from: "\(i == 2 ? "Obi" : "Femi") in Barça lads · 14:0\(i)",
                       gist: "Lineup talk", draft: nil, app: .whatsapp, mentioned: true, atMs: Int64(i), spoken: "x", group: "Barça lads", askedBy: nil, number: nil, phoneLive: false, phoneSend: nil)
        }
        let chat = TriageChatRules.shared.chats(cards: cards).first!
        XCTAssertEqual(chat.title, "Barça lads")
        XCTAssertEqual(chat.countLine, "3 new · 2 people")
        XCTAssertFalse(chat.single)
        XCTAssertEqual(chat.ids, ["g1", "g2", "g3"])
        XCTAssertEqual(TriageChatRules.shared.doneLine(chat: chat), "Done · Barça lads · 3 messages")
        XCTAssertEqual(TriageChatRules.shared.replyChats(cards: cards), 0)
        // Slice 3: a group carries no requests, and with none every chat is as before.
        let withRequests = TriageChatRules.shared.chatsWith(cards: cards, requests: [])
        XCTAssertEqual(withRequests.first?.countLine, "3 new · 2 people")
        XCTAssertTrue(withRequests.first?.requests.isEmpty ?? false)
        XCTAssertTrue(TriageChatRules.shared.looseRequests(chats: withRequests, requests: []).isEmpty)
        // Slice 3b: the group's digest card rides in the chat's card, and the digest keeps the rest.
        let gists = [("Barça lads", "Lineup debate"), ("Golf crew", "Tee time moved")].map { title, line in
            GroupGist(groupKey: title.lowercased(), title: title, countLine: "14 messages", count: 14, people: "Tunde",
                      gist: line, slotMs: 1_000, slotLabel: "Lunchtime digest", latestMs: 900, caughtUpAtMs: nil, spoken: "x")
        }
        let folded = TriageChatRules.shared.withGists(chats: withRequests, gists: gists)
        XCTAssertEqual(folded.first?.chatter, 14)
        XCTAssertEqual(folded.first?.chatterLine, "+ 14 more in the group · Lineup debate")
        XCTAssertEqual(folded.first?.countLine, "3 new · 2 people · +14 in the group")
        XCTAssertEqual(TriageChatRules.shared.gistsOutside(chats: folded, gists: gists).map(\.title), ["Golf crew"])
        XCTAssertEqual(TriageChatRules.shared.gistsInside(chat: folded[0], gists: gists).map(\.groupKey), ["barça lads"])
        // Slice 3c: a busy chat's synced summary leads its card; with none the card is as before.
        let busy = TriageChatRules.shared.chats(cards: cards + [
            TriageCard(id: "g4", lane: .fyi, personKey: "femi", from: "Femi in Barça lads · 14:04", gist: "Kick-off time",
                       draft: nil, app: .whatsapp, mentioned: true, atMs: 4, spoken: "x", group: "Barça lads", askedBy: nil, number: nil, phoneLive: false, phoneSend: nil),
        ])
        // Fold review 2026-10-12, bug 3: a question from someone Meka watches for lifts the group with "Jordan asked".
        let asked = TriageChatRules.shared.chats(cards: cards + [
            TriageCard(id: "j1", lane: .fyi, personKey: "jordan", from: "Jordan in WTFC U7s · 14:05", gist: "Asks if there's no match Saturday",
                       draft: nil, app: .whatsapp, mentioned: true, atMs: 1, spoken: "x", group: "WTFC U7s", askedBy: "Jordan", number: nil, phoneLive: false, phoneSend: nil),
        ])
        XCTAssertEqual(asked.map(\.title), ["WTFC U7s", "Barça lads"])
        XCTAssertEqual(asked.first?.askedBy, "Jordan")
        XCTAssertEqual(TriageChatRules.shared.askedLine(name: "Jordan"), "Jordan asked")
        XCTAssertNil(asked.last?.askedBy)
        let summary = ChatSummary(chatKey: busy[0].key, title: "Barça lads", summary: "Saturday's lineup and kick-off", upToMs: 4, count: 4, madeAtMs: 5)
        let summed = ChatSummaryRules.shared.withSummaries(chats: busy, summaries: [summary])
        XCTAssertEqual(summed.first?.summary, "Saturday's lineup and kick-off")
        XCTAssertEqual(summed.first?.top.count, 0)
        XCTAssertNil(ChatSummaryRules.shared.withSummaries(chats: busy, summaries: []).first?.summary)
    }

    /// The group digest's synced cards (V1, messages slice 4b) reach Swift: the head line and Caught up.
    func testGroupGistsReachSwift() {
        let gist = GroupGist(groupKey: "barça lads", title: "Barça lads", countLine: "47 messages", count: 47, people: "Tunde, Femi and 3 others",
                             gist: "Lineup debate for Getafe", slotMs: 1_000, slotLabel: "Lunchtime digest", latestMs: 900,
                             caughtUpAtMs: nil, spoken: "Barça lads, 47 messages.")
        XCTAssertEqual(GroupGistRules.shared.headLine(gists: [gist]), "Lunchtime digest · 1 group · 47 messages")
        XCTAssertNil(GroupGistRules.shared.headLine(gists: []))
        XCTAssertEqual(GroupDigestRules.shared.CAUGHT_UP, "Caught up")
    }

    func testMotionCheckReachesSwift() {
        // Only MEKA's own Off stills it (Reduce Motion no longer does; core MotionCheckTest.macCheck).
        let off = MotionCheckRules.shared.mac(stored: .off, reduceMotion: true, lowPower: false)
        XCTAssertEqual(off.rows.map(\.label), ["Navilife Motion", "Reduce Motion", "Low Power Mode"])
        XCTAssertEqual(off.result, "Animations off because Navilife's Motion is Off — click to turn them on")
        XCTAssertEqual(off.fix?.id, "expressive")
        XCTAssertEqual(MotionCheckRules.shared.mac(stored: nil, reduceMotion: true, lowPower: false).result,
                       "Animations on · Expressive · playing even with Reduce Motion on")
        let on = MotionCheckRules.shared.mac(stored: .expressive, reduceMotion: false, lowPower: false)
        XCTAssertEqual(on.result, "Animations on · Expressive")
        XCTAssertNil(on.fix)
        XCTAssertEqual(MotionCheckRules.shared.PLAY_OPENING, "Play the opening")
        XCTAssertEqual(AppUpdateRules.shared.versionLine(versionName: "0.1.0", versionCode: 1, latestCode: nil), "Navilife 0.1.0 · build 1")
        // Walk-through week 8, A5: the check and the build fold under About this Mac; only a fix stays on the card.
        XCTAssertEqual(AppearanceChoiceRules.shared.aboutHead(mac: true), "About this Mac")
        XCTAssertEqual(AppearanceChoiceRules.shared.motionFixOnCard(check: off), off.result)
        XCTAssertNil(AppearanceChoiceRules.shared.motionFixOnCard(check: on))
        // Found and fixing week 9, A11 (g18 7): the facts are one line at its dots, not a table; week 10 A5 (g20 4): only
        // the Mac's own settings, in plain words, under the result that names Navilife's Motion.
        XCTAssertEqual(AppearanceChoiceRules.shared.motionCheckFacts(check: on),
                       "This Mac: Reduce Motion off · Low Power Mode off")
        XCTAssertTrue(AppearanceChoiceRules.shared.ROWS_FLAT)
    }

    /// The task detail's When row (Fold review 2026-10-08, item 8): labels, steps and the undo line reach Swift.
    func testTaskWhenRulesReachSwift() {
        XCTAssertEqual(TaskWhenRules.shared.label(day: 100, minute: KotlinInt(int: 870), today: 100), "Today · 14:30")
        XCTAssertEqual(TaskWhenRules.shared.label(day: 101, minute: nil, today: 100), "Tomorrow")
        XCTAssertEqual(TaskWhenRules.shared.step(minute: 540, steps: 1), 555)
        XCTAssertEqual(TaskWhenRules.shared.suggestedMinute(day: 101, today: 100, nowMinute: 600), 540)
        XCTAssertEqual(TaskWhenRules.shared.deletedLine(title: "Book dentist"), "Deleted “Book dentist”")
    }

    /// Remind me in the task detail: the chip labels reach Swift.
    func testTaskReminderRulesReachSwift() {
        XCTAssertEqual(TaskReminderRules.shared.beforeLabel(minutes: 15), "15 min before")
        XCTAssertEqual(TaskReminderRules.shared.beforeLabel(minutes: 60), "1 h before")
    }

    /// Calendar editing, slice 1: the Calendars sheet's editing line and action reach Swift.
    func testCalendarAccessRulesReachSwift() {
        XCTAssertEqual(CalendarAccessRules.shared.action(provider: "google", canEdit: false, needsReconnect: false), .allowEditing)
        XCTAssertEqual(CalendarAccessRules.shared.action(provider: "microsoft", canEdit: true, needsReconnect: false)?.label, "Stop editing")
        XCTAssertNil(CalendarAccessRules.shared.action(provider: "fixtures", canEdit: false, needsReconnect: false))
        XCTAssertEqual(CalendarAccessRules.shared.line(provider: "google", canEdit: false, needsReconnect: false), "Read-only")
        // Walk-through week 7, A11: read-only said once; the header leaves it to the account's line.
        XCTAssertEqual(CalendarAccessRules.shared.header(anyEditable: false), "Events appear in Today on all your devices.")
        XCTAssertEqual(CalendarRules.shared.renamedDetail(line: "Google · Personal", renamed: true, defaultLabel: "Kids"), "Google · Personal · was Kids")
        XCTAssertTrue(CalendarAccessRules.shared.reconnectAsksEditing(canEdit: true))
        let a = ConnectedAccount(provider: "google", email: "me@gmail.com", status: "ok", lastSyncAtMs: nil, canEdit: true, title: "Personal", eventsLine: nil, newsDown: [], syncedAt: nil)
        XCTAssertEqual(a.editingAction, .stopEditing)
    }

    /// Meka's screenshot 2026-10-09 09:01: Calendars titles accounts like their main calendar; "news_more" reads Headlines.
    func testCalendarAccountLinesReachSwift() {
        XCTAssertEqual(CalendarAccountRules.shared.providerLabel(provider: "news_more"), "Headlines")
        XCTAssertEqual(CalendarAccountRules.shared.title(provider: "microsoft", email: "me@hotmail.co.uk", names: [:]), "Hotmail")
        let a = ConnectedAccount(provider: "google", email: "me@gmail.com", status: "ok", lastSyncAtMs: nil, canEdit: false,
                                 title: CalendarAccountRules.shared.title(provider: "google", email: "me@gmail.com", names: [:]),
                                 eventsLine: "No events in the next 30 days", newsDown: [], syncedAt: nil)
        XCTAssertEqual(a.title, "Personal")
        XCTAssertEqual(a.statusLine(syncedAt: "08:29"), "Google · synced 08:29")
        XCTAssertEqual(a.eventsLine, "No events in the next 30 days")
    }

    /// Meka's 10:48 screenshots (2026-10-09): the watch face's work band and arcs, the Calendar's live work band,
    /// the now line when nothing else is planned, and whether an account's events come through.
    func testTenFortyEightPolishReachesSwift() {
        let rules = WatchFaceRules.shared
        XCTAssertEqual(rules.WORK_BAND_ALPHA, 0.7, accuracy: 0.001)
        XCTAssertEqual(rules.arcAlpha(kind: .event), 1, accuracy: 0.001)
        XCTAssertEqual(TimelineRules.shared.nothingAfterLabel(until: "17:30"), "Nothing else planned after 17:30")
        XCTAssertEqual(TimelineRules.shared.nothingAfterLabel(until: nil), "Nothing else planned today")
        XCTAssertEqual(CalendarAccountRules.shared.eventsLine(provider: "microsoft", email: "me@hotmail.co.uk", status: "ok",
                                                              synced: true, events: [], nowMs: 0), "No events in the next 30 days")
    }

    /// Fold review 2026-10-09 13:45, item 4: at work the now line counts the anytime tasks left; 2026-10-12, polish 6:
    /// the work row above already says until when, so the now line doesn't repeat it.
    func testNowLineAtWorkReachesSwift() {
        XCTAssertEqual(TimelineRules.shared.restLabel(until: "17:30", work: "Work", anytime: 4), "4 anytime tasks")
        XCTAssertEqual(TaskTitleRules.shared.display(title: "renew passport"), "Renew passport")
        XCTAssertEqual(UpNextWhyRules.shared.carriedLabel(days: 2, repeating: false), "Carried over 2 days")
        XCTAssertEqual(TimelineRules.shared.restLabel(until: "15:00", work: nil, anytime: 1), "Free after 15:00 · 1 anytime task")
        XCTAssertEqual(TimelineRules.shared.restLabel(until: nil, work: nil, anytime: 0), "Nothing else planned today")
    }

    /// Ada plans with you, part 1: Obi's draft of the week reaches Swift.
    func testWeekDraftReachesSwift() {
        let rules = WeekDraftRules.shared
        XCTAssertEqual(rules.KEEP_ALL, "Keep all")
        XCTAssertEqual(rules.CHANGE, "Change")
        XCTAssertEqual(rules.START_OVER, "Start over")
        let ghost = GhostCard(taskId: "t1", title: "Book MOT", day: 20_000, minutes: 30, why: "No day yet")
        XCTAssertEqual(ghost.duration, "0:30")
        XCTAssertEqual(ghost.spoken, "Obi's draft: Book MOT, about 30 min, no day yet")
        // Part 1, slice 2: "plan my week" said to Obi drafts first, then he says it (only a String crosses).
        XCTAssertEqual(rules.spoken(draft: nil), rules.NOTHING_SPOKEN)
        let asked = TalkFlow.shared.heard(s: TalkFlow.shared.start().session, utterance: "plan my week", places: TalkOpenRules.shared.MAC)
        XCTAssertTrue(asked.effects.first is TalkEffectDraftWeek)
        XCTAssertTrue(TalkFlow.shared.drafted(s: asked.session, line: "Hi").effects.first is TalkEffectSpeak)
        // Part 1, slice 3: "I lost the afternoon, re-plan" re-plans the rest of today, then he says it.
        XCTAssertEqual(DayReplanRules.shared.spoken(draft: nil), DayReplanRules.shared.SPOKEN_FITS)
        XCTAssertEqual(DayReplanRules.shared.keptLine(moved: 2), "Today re-planned · 2 tasks moved")
        let lost = TalkFlow.shared.heard(s: TalkFlow.shared.start().session, utterance: "I lost the afternoon", places: TalkOpenRules.shared.MAC)
        XCTAssertTrue(lost.effects.first is TalkEffectReplanDay)
        XCTAssertTrue(TalkFlow.shared.replanned(s: lost.session, line: "Hi").effects.first is TalkEffectSpeak)
    }

    /// Ada plans with you, part 2: Obi's ✦ thoughts on the Board reach Swift.
    func testBoardHintsReachSwift() {
        let rules = BoardHintRules.shared
        XCTAssertEqual(rules.MARK, "✦")
        XCTAssertEqual(rules.NOT_NOW, "Not now")
        XCTAssertEqual(rules.withDismissed(before: "a", key: "reply"), "a;reply")
        let hint = BoardHint(taskId: "t1", kind: BoardHintKind.reply, key: "reply", line: "From an email · give it 15m for the reply?",
                             action: "15m", toDay: -1, minutes: 15, brief: "From an email · give it 15m for the reply?",
                             actionBrief: "15m")
        XCTAssertEqual(hint.shown, "✦ From an email · give it 15m for the reply?")
        XCTAssertEqual(hint.spoken, "Obi suggests: From an email, give it 15m for the reply?")
    }

    /// The Week board as Day lists, slice 5: the Mac's 3 · 5 · 7 days switch (5 by default) reaches Swift.
    /// Week 9 A10 (g07 15): a short day's add field follows its list; a long one fills the room and scrolls.
    func testDayListBarFollowsAShortListReachesSwift() {
        let foot = DayListFoot.shared
        XCTAssertTrue(foot.barFollowsList(place: .alone))
        XCTAssertFalse(foot.barFollowsList(place: .spread))
        XCTAssertEqual(foot.listHeight(contentPx: 180, roomPx: 420, follows: true), 180)
        XCTAssertEqual(foot.listHeight(contentPx: 900, roomPx: 420, follows: true), 420)
        XCTAssertEqual(foot.BAR_GAP_DP, 16)
    }

    /// Week 9 A10 (g13 15): a headline-only story's Previous · Next follow it; a long story fills the room and scrolls.
    func testNewsNavFollowsAShortStoryReachesSwift() {
        let foot = NewsDetailFoot.shared
        XCTAssertTrue(foot.NAV_FOLLOWS_STORY)
        XCTAssertEqual(foot.NAV_GAP_DP, 16)
        XCTAssertEqual(foot.storyHeight(contentPx: 200, roomPx: 500, follows: true), 200)
        XCTAssertEqual(foot.storyHeight(contentPx: 900, roomPx: 500, follows: true), 500)
    }

    func testCardPaidSitsOnTheDueLineReachesSwift() {
        let cards = MoneyCards.shared
        XCTAssertTrue(cards.PAID_ON_DUE_LINE)
        XCTAssertEqual(cards.PAID, "Paid")
        XCTAssertEqual(cards.LINES_TO_FIELDS_DP, 8)
    }

    func testErrandsEmptyCardReachesSwift() {
        XCTAssertTrue(ObiJobRules.shared.EMPTY_IN_CARD)
        XCTAssertEqual(ObiJobRules.shared.EMPTY_LINE, "Nothing asked yet")
        XCTAssertTrue(ObiJobRules.shared.EMPTY_HOW.hasPrefix("Try "))
    }

    func testRoutinePageCardsReachSwift() {
        // Walk-through 2026-12-20 A11 (g15 4): a routine's steps are cards and LAST TIME is one card.
        XCTAssertTrue(RoutinesPageRules.shared.STEPS_IN_CARDS)
        XCTAssertTrue(RoutinesPageRules.shared.LAST_TIME_IN_CARD)
        XCTAssertEqual(RoutinesPageRules.shared.STEP_CARD_PAD_DP, 16)
        XCTAssertEqual(RoutinesPageRules.shared.LAST_CARD_PAD_DP, 16)
    }

    func testReviewSectionCardsReachSwift() {
        // Walk-through 2026-12-20 A11 (g06 5, g05 9): Review's sections and its reflections each sit in one card.
        XCTAssertTrue(ReviewRules.shared.SECTIONS_IN_CARDS)
        XCTAssertTrue(ReviewRules.shared.JOURNAL_IN_CARD)
        XCTAssertEqual(ReviewRules.shared.SECTION_CARD_PAD_DP, 16)
        XCTAssertEqual(ReviewRules.shared.NORTH_STAR_TITLE, "North star")
    }

    func testQueueSaidLineInAddCardReachesSwift() {
        XCTAssertTrue(QueueRules.shared.SAID_IN_ADD_CARD)
        XCTAssertEqual(QueueRules.shared.SAID_GAP_DP, 4)
    }

    func testTomorrowHelpGapReachesSwift() {
        let rules = TomorrowPageRules.shared
        XCTAssertEqual(rules.HELP_GAP_DP, 16)
        XCTAssertEqual(rules.helpExtraDp(infoOpen: true), 8)
        XCTAssertEqual(rules.helpExtraDp(infoOpen: false), 0)
    }

    func testMacSpreadCountsReachSwift() {
        let spread = DayListSpreadRules.shared
        XCTAssertEqual(spread.MAC_COUNTS.map(\.int32Value), [3, 5, 7])
        XCTAssertEqual(spread.MAC_DEFAULT_COUNT, 5)
        XCTAssertEqual(spread.macCountOrDefault(count: nil), 5)
        XCTAssertEqual(spread.macCountOrDefault(count: KotlinInt(value: 2)), 5)
        XCTAssertEqual(spread.macCountOrDefault(count: KotlinInt(value: 7)), 7)
        XCTAssertEqual(spread.countLabel(count: 5), "5 days")
        XCTAssertEqual(spread.HINT, "Drag a task's ≡ to another day")
        // A18 (walk-through 2026-11-15): the hints and the empty day's one line reach Swift.
        XCTAssertEqual(DayListHints.shared.TAP_ONLY, "Tap a task to move it to another day")
        XCTAssertEqual(DayListPlace.spread.name, "SPREAD")
    }

    /// The Day list, slice 1b: the rules the Mac's sheet draws from reach Swift.
    func testDayListReachesSwift() {
        let rules = DayListRules.shared
        XCTAssertEqual(rules.LINK, "Day list ›")
        XCTAssertEqual(rules.PASTE, "Paste a list")
        let e = rules.parse(text: "Call the school 15m #family 14:00", tags: [])
        XCTAssertEqual(e?.title, "Call the school")
        XCTAssertEqual(e?.minutes?.intValue, 15)
        XCTAssertEqual(e?.startMinute?.intValue, 14 * 60)
        XCTAssertEqual(e?.area, BoardArea.family)
        XCTAssertEqual(rules.pasted(text: "- Milk\n- Bread\n\n- Eggs", tags: []).map(\.title), ["Milk", "Bread", "Eggs"])
        XCTAssertEqual(rules.fitFrom(isToday: false, nowMinute: 14 * 60), rules.DAY_START)
        XCTAssertEqual(rules.fitLabel(fromMinute: rules.DAY_START), "Fit times from 09:00")
        // Drag to reorder (slice 1c): the grip's spoken moves.
        XCTAssertEqual(StudyRules.shared.MOVE_UP, "Move up")
        XCTAssertEqual(StudyRules.shared.gripLabel(name: "Milk"), "Drag to reorder Milk")
        // Say them: what Dictation typed becomes one task per thing said.
        XCTAssertEqual(DayListSpoken.shared.SAY, "Say them")
        XCTAssertEqual(DayListSpoken.shared.lines(said: "call the garage then email Sam for work"), ["Call the garage", "Email Sam #work"])
    }

    /// Week board, slice 2: the Board's words reach Swift.
    func testWeekBoardWordsReachSwift() {
        XCTAssertEqual(WeekBoardRules.shared.VIEW_BOARD, "Board")
        XCTAssertEqual(WeekBoardRules.shared.VIEW_AGENDA, "Agenda")
        XCTAssertEqual(WeekBoardRules.shared.placeLabel(p: BoardPlace.office), "Office")
        XCTAssertEqual(WeekBoardRules.shared.placeLabel(p: BoardPlace.away), "Away")
        // Slice 3: estimates and capacity.
        XCTAssertEqual(TaskEstimateRules.shared.label(minutes: 90), "1 h 30")
        XCTAssertEqual(TaskEstimateRules.shared.MENU_TITLE, "How long?")
        XCTAssertEqual(TaskEstimateRules.shared.choices(estimate: nil, suggested: KotlinInt(int: 30)).map(\.menuLabel), ["15 min", "30 min · suggested", "1 h", "2 h"])
        XCTAssertEqual(BoardCapacity(plannedMin: 300, freeMin: 240, unsized: 0).line, "5 h planned · 1 h over")
        // Option B, slice 1: the planner cards' durations and the day's budget pill.
        let planner = BoardPlannerRules.shared
        XCTAssertEqual(planner.duration(minutes: 45), "0:45")
        let budget = planner.budget(c: BoardCapacity(plannedMin: 245, freeMin: 180, unsized: 0))
        XCTAssertEqual(budget.label, "planned")
        XCTAssertEqual(budget.value, "4 h 05 / 3 h")
        XCTAssertTrue(budget.over)
        XCTAssertEqual(planner.compactLine(b: planner.budget(c: BoardCapacity(plannedMin: 0, freeMin: 420, unsized: 0))), "nothing yet / 7 h")
        // The Week board made to match Option B: the headers, no folded days, "Any time", "+ add", next week at the weekend.
        let match = BoardMatchRules.shared
        let monday = CivilDate.shared.toEpochDay(year: 2026, month: 10, day: 26)
        XCTAssertEqual(match.weekHead(startEpochDay: monday).month, "October 2026")
        XCTAssertEqual(match.weekHead(startEpochDay: monday).week, "W44")
        XCTAssertFalse(match.FOLDS_PAST)
        XCTAssertEqual(match.ANY_TIME, "Any time")
        XCTAssertEqual(match.ADD, "+ add")
        XCTAssertEqual(match.isoWeek(epochDay: monday), 44)
        XCTAssertFalse(planner.STRIKE_DONE)
        XCTAssertEqual(planner.sourceLabel(source: CardSource.mail), "Mail")
        // Option B, slice 2: the layout (Mon–Fri across, the weekend shorter underneath, the lists below).
        let layout = BoardWeekLayoutRules.shared
        XCTAssertEqual(layout.WEEKDAYS, 5)
        let tiers = layout.heights(viewportHeight: 1000)
        XCTAssertEqual(tiers.weekdays, 620, accuracy: 0.01)
        XCTAssertLessThan(tiers.weekend, tiers.weekdays)
        XCTAssertEqual(layout.heights(viewportHeight: 100).weekend, layout.MIN_WEEKEND_DP, accuracy: 0.01)
        XCTAssertEqual(layout.NO_DAY_EMPTY, "Nothing waiting for a day")
        // Option B, slice 3: the colour categories and the Side hustle and House lists.
        let areas = BoardAreaRules.shared
        XCTAssertEqual(areas.label(area: BoardArea.sideHustle), "Side hustle")
        XCTAssertEqual(areas.raw(area: nil), "NONE")
        XCTAssertEqual(CoreModel.area("HOUSE"), BoardArea.house)
        XCTAssertNil(CoreModel.area(nil))
        XCTAssertEqual(areas.line(title: "boiler service", area: BoardArea.house), "“Boiler service” · House")
        let lists = layout.lists(week: BoardWeek(startEpochDay: 0, title: "This week", range: "", days: [], lane: [], goals: []),
                                 board: WeekBoard(todayEpochDay: 0, weeks: [], someday: []))
        XCTAssertEqual(lists.map(\.title), ["No day yet", "Someday", "Side hustle", "House"])
        XCTAssertEqual(lists.last?.area, BoardArea.house)
        // Option B match, slice 3: Obi's pill beside Today with room, under the month when narrow.
        XCTAssertEqual(match.nudgePlace(wide: true), BoardNudgePlace.besideToday)
        XCTAssertEqual(match.nudgePlace(wide: false), BoardNudgePlace.underTitle)
        XCTAssertEqual(match.NUDGE_MAX_WIDTH, 420)
        // 2026-10-29: Obi's words keep one line beside Today, two under the month.
        XCTAssertEqual(match.nudgeLines(place: BoardNudgePlace.besideToday), 1)
        XCTAssertEqual(match.nudgeLines(place: BoardNudgePlace.underTitle), 2)
        // Option B match, slice 4: the check's gaps (area names on narrow lanes, "planned" stacked, round buttons, empty past days).
        XCTAssertTrue(match.footWords(compact: true))
        XCTAssertTrue(match.pillStacked(compact: true))
        XCTAssertFalse(match.pillStacked(compact: false))
        // The open Fold's alignment pass: every unfolded column (the Mac's too) stacks its pill the same way.
        XCTAssertTrue(BoardOpenFoldRules.shared.pillStacked(dense: true, compact: false))
        // The alignment pass (9): a row's heads are drawn as tall as its tallest.
        XCTAssertEqual(BoardOpenFoldRules.shared.headHeight(heads: [KotlinFloat(value: 52), KotlinFloat(value: 96)]), 96)
        XCTAssertEqual(BoardOpenFoldRules.shared.DONE, "done")
        // The alignment list (1)(2): the header's ⋯ holds Agenda view, the timeline's toggle, New event and Plan your week.
        let openMenu = BoardOpenFoldRules.shared.menu(
            board: WeekBoard(todayEpochDay: 0, weeks: [], someday: []), weekIndex: 1, timelineOpen: KotlinBoolean(bool: true),
            canAddEvent: true, canPlan: true
        )
        XCTAssertEqual(openMenu.map { $0.label }, ["Agenda view", "Hide timeline", "New event", "Plan your week"])
        XCTAssertEqual(openMenu.first?.kind, FoldedMenuKind.agenda)
        // Ada plans with you, part 1: Re-plan today is only offered on this week with an open task today.
        XCTAssertNil(DayReplanRules.shared.menuItem(board: WeekBoard(todayEpochDay: 0, weeks: [], someday: []), weekIndex: 0, canPlan: true))
        XCTAssertEqual(DayReplanRules.shared.FITS_LINE, "Today still fits · nothing to move")
        XCTAssertNotEqual(FoldedMenuKind.replanDay, FoldedMenuKind.planWeek)
        XCTAssertEqual(match.pillLabel(b: budget), "planned")
        XCTAssertEqual(match.BUTTON, 40)
        XCTAssertEqual(match.NOTHING_PLANNED, "Nothing planned")
        // Option B match, slice 2: the lists in the mockup's order with the name apart from the count; the timeline's colours.
        let matchLists = match.lists(week: BoardWeek(startEpochDay: 0, title: "This week", range: "", days: [], lane: [], goals: []),
                                     board: WeekBoard(todayEpochDay: 0, weeks: [], someday: []))
        XCTAssertEqual(matchLists.map { match.listHead(column: $0).name }, ["Someday", "Side hustle", "House", "No day yet"])
        XCTAssertNil(match.listHead(column: matchLists[0]).count)
        // The shots beside the mockups: the lists' headings a size below a day's date on one line; timeline blocks opaque.
        XCTAssertLessThan(BoardBesideRules.shared.LIST_HEAD_SP, BoardDenseRules.shared.DATE_SP)
        XCTAssertEqual(BoardBesideRules.shared.LIST_HEAD_LINES, 1)
        XCTAssertTrue(BoardBesideRules.shared.BLOCKS_OPAQUE)
        let commute = DayBlock(key: "c:to", title: "Commute to work", startMinute: 480, endMinute: 540, kind: DayBlockKind.commute,
                               done: false, taskId: nil, event: nil, tone: 0, column: 0, columns: 1)
        XCTAssertNil(match.blockArea(block: commute, board: WeekBoard(todayEpochDay: 0, weeks: [], someday: [])))
        // Option B, slice 4: Obi's nudge in the header.
        let nudges = BoardNudgeRules.shared
        XCTAssertEqual(nudges.SPEAKER, "Obi")
        XCTAssertEqual(nudges.spoken(line: "Mon is 1 h over · move something?"), "Obi says: Mon is 1 h over, move something?")
        let fits = BoardNudge(kind: BoardNudgeKind.fits, line: "Everything fits this week", spoken: "", fix: nil)
        XCTAssertFalse(fits.warns)
        XCTAssertNil(fits.fixTaskId)
        XCTAssertEqual(fits.fixDay, -1)
        let move = PressureFix(taskId: "t", title: "Gym", toDay: 9, label: "Move “Gym” to Fri", earlier: false)
        let over = BoardNudge(kind: BoardNudgeKind.over, line: "Mon is 1h over · move “Gym” to Fri?", spoken: "", fix: move)
        XCTAssertTrue(over.warns)
        XCTAssertEqual(over.fixTaskId, "t")
        XCTAssertEqual(over.fixDay, 9)
        // Option B, slice 5: the day timeline beside the week.
        let tl = BoardTimelineRules.shared
        XCTAssertEqual(tl.panelDp(boardDp: 1280), 260, accuracy: 0.01)
        XCTAssertTrue(tl.opensByDefault(boardDp: 1280, spareDp: 48))
        XCTAssertEqual(tl.HIDE, "Hide timeline")
        // The alignment pass (7): the heading on the dates' line, the first hour's label whole at the top.
        XCTAssertEqual(tl.HEAD_TOP_DP, 8, accuracy: 0.01)
        XCTAssertEqual(tl.minuteDp(minute: 7 * 60, firstHour: 7), tl.TOP_INSET_DP, accuracy: 0.01)
        // The density pass: the mockup's proportions, no "Any time" chip, the weekend on the weekdays' grid.
        let dense = BoardDenseRules.shared
        XCTAssertTrue(dense.timelineByDefault(boardDp: 829, spareDp: 48))
        XCTAssertEqual(dense.DATE_SP, 19, accuracy: 0.01)
        XCTAssertEqual(dense.CARD_PAD, 10)
        // The alignment pass (5): the weekend and the lists on the weekdays' grid.
        let grid = BoardOpenFoldRules.shared.gridWidths(count: 2, rowDp: 600, gapDp: 8).map { CGFloat(truncating: $0) }
        XCTAssertEqual(grid.count, 2)
        XCTAssertEqual(grid[0], 113.6, accuracy: 0.01)
        // Density pass slice 2: the header at the mockup's size, the goals in its row, a narrow pill's one line of figures.
        let head = BoardDenseHeadRules.shared
        XCTAssertEqual(head.MONTH_SP, 28, accuracy: 0.01)
        XCTAssertEqual(head.BUTTON, 36)
        XCTAssertFalse(head.goalHint(empty: true, inHeader: true))
        let empty = BoardPlannerRules.shared.budget(c: BoardCapacity(plannedMin: 0, freeMin: 240, unsized: 0))
        XCTAssertEqual(head.pillValue(b: empty, narrow: true), "0 min / 4 h")
        let block = DayBlock(key: "t:a", title: "Send the quote", startMinute: 750, endMinute: 795, kind: DayBlockKind.task,
                             done: false, taskId: "a", event: nil, tone: 0, column: 0, columns: 1)
        XCTAssertEqual(block.label, "12:30–13:15")
        // 5.5 hours of 44 dp under the 8 dp top inset (the timeline lined up with the days, 29 Oct).
        XCTAssertEqual(block.topDp(firstHour: 7), Float(250), accuracy: 0.01)
        XCTAssertEqual(tl.columns(blocks: [block]).first?.columns, 1)
        // Slice 4: the week's lane and the Someday tray.
        XCTAssertEqual(WeekBoardRules.shared.NO_DAY, "No day yet")
        XCTAssertEqual(WeekBoardRules.shared.TO_WEEK, "No day this week")
        XCTAssertEqual(WeekBoardRules.shared.somedayLine(title: "book MOT"), "Moved “Book MOT” to Someday")
        XCTAssertEqual(WeekBoard(todayEpochDay: 0, weeks: [], someday: []).somedayTitle, "Someday")
        // Slice 6: Block time.
        XCTAssertEqual(BoardBlockRules.shared.MENU_TITLE, "Block time")
        let none = BlockOffer(taskId: "t", title: "Book MOT", epochDay: 0, lengthMin: 30, slots: [], provider: nil, moves: false)
        XCTAssertEqual(none.heading, "Block time · 30 min")
        XCTAssertFalse(none.canBlock)
        XCTAssertEqual(none.line, BoardBlockRules.shared.NO_ACCOUNT)
        // Slice 9: free times in a day's timeline.
        let free = BoardFreeTime(startMs: 0, endMs: 7_200_000, startMinute: 600, endMinute: 720)
        XCTAssertEqual(free.label, "10:00–12:00")
        XCTAssertEqual(free.lengthLabel, "2 h free")
        XCTAssertEqual(BoardBlockRules.shared.FREE_TITLE, "Free")
        XCTAssertEqual(FreeTimeDrop(line: "x", done: false).done, false)
        // Slice 7: the goals lane.
        XCTAssertEqual(BoardGoalRules.shared.MENU_TITLE, "For a goal")
        XCTAssertEqual(BoardGoalRules.shared.tag(goalTitle: "Run 5k"), "◎ Run 5k")
        XCTAssertEqual(BoardGoalRules.shared.tagLine(taskTitle: "book MOT", goalTitle: nil), "“Book MOT” · no goal")
        let goal = BoardGoal(goalId: "g", title: "Run 5k", done: 2, total: 4, finished: false, picked: true)
        XCTAssertEqual(goal.line, "2 of 4 done")
        XCTAssertEqual(goal.accessibilityLabel, "Goal Run 5k, 2 of 4 done")
        // Item (10): pressure warnings.
        XCTAssertEqual(PressureRules.shared.MIN_ITEMS, 3)
        XCTAssertEqual(PressureRules.shared.dayName(d: 10, today: 10, evening: true), "This evening")
        XCTAssertEqual(PressureRules.shared.dayName(d: 11, today: 10, evening: false), "Tomorrow")
        let fix = PressureFix(taskId: "t", title: "Gym", toDay: 12, label: "Move “Gym” to Sat", earlier: false)
        XCTAssertEqual(fix.doneLine, "Moved “Gym” to Sat")
        // Item (11): "How are you feeling?" words and the offer reach Swift.
        XCTAssertEqual(FeelingRules.shared.QUESTION, "How are you feeling?")
        XCTAssertEqual(FeelingRules.shared.CHOICES.map { $0.label }, ["Good", "Tired", "Stretched"])
        XCTAssertEqual(FeelingRules.shared.pickedLine(f: .tired), "Tired · kept on this device for a week")
        let feelingMove = FeelingMove(taskId: "t", title: "Gym", toDay: KotlinLong(value: 12), dayLabel: "Sat")
        XCTAssertEqual(FeelingRules.shared.lightenedLine(moves: [feelingMove]), "Tomorrow's lighter · “Gym” to Sat")
        XCTAssertEqual(FeelingOffer(feeling: .tired, line: "x", moves: [feelingMove], drop: nil, holdLabel: nil, holdLine: nil).lightenLabel, "Lighten tomorrow")
        // Item (11) part 2: "I'm shattered" to Obi, and Stretched's hold.
        XCTAssertEqual(FeelingAskRules.shared.request(q: "I'm shattered"), .tired)
        XCTAssertEqual(FeelingAskRules.shared.request(q: "I've got too much on"), .stretched)
        XCTAssertNil(FeelingAskRules.shared.request(q: "I'm tired of waiting"))
        XCTAssertEqual(AlertHoldRules.shared.RESUME, "Resume")
    }

    /// Fold review 2026-10-09, item 5: "3 held for later" unfolds a preview; its words reach Swift.
    func testHeldPreviewReachesSwift() {
        let rules = HeldPreviewRules.shared
        XCTAssertEqual(rules.label(workLine: "At work until 17:30", count: 3), "At work until 17:30 · 3 held for later")
        XCTAssertEqual(rules.moreLine(more: 2), "+2 more — all of them after work")
        XCTAssertEqual(rules.firstLine(text: "Can you grab milk?\nAnd bread"), "Can you grab milk?")
        XCTAssertTrue(rules.CAPTION.contains("nothing is marked read"))
        let empty = HeldPreview(label: "At work · 0 held for later", rows: [], more: 0)
        XCTAssertTrue(empty.isEmpty)
        XCTAssertNil(empty.moreLine)
    }

    /// Messages assistant, slice 5: Work mode → Messages' lines reach Swift (the Mac shows them; the Fold keeps the list).
    func testMessagesSetupReachesSwift() {
        let rules = MessagesSetupRules.shared
        XCTAssertTrue(rules.statusLine(listening: nil, aiOn: nil).contains("Work mode → Messages"))
        XCTAssertFalse(rules.statusLit(listening: nil, aiOn: KotlinBoolean(bool: false)))
        XCTAssertTrue(rules.PRIVACY.contains { $0.contains("without your tap") })
        XCTAssertTrue(rules.COST.contains("monthly cap"))
        XCTAssertFalse(rules.LIMITS.isEmpty)
    }

    /// Calendar editing, slice 2b: the Add event sheet's form steps and view reach Swift.
    func testPlanCalendarRulesReachSwift() {
        let google = EditAccount(provider: "google", email: "me@gmail.com")
        let off = PlanCalendarRules.shared.setting(on: false, accounts: [google], lastUsedKey: nil)
        XCTAssertTrue(off.available)
        XCTAssertFalse(off.on)
        XCTAssertEqual(off.label, "Also add the blocks to Google")
        XCTAssertEqual(PlanCalendarRules.shared.setting(on: true, accounts: [google], lastUsedKey: nil).accountLabel, "Google · me@gmail.com")
        XCTAssertFalse(PlanCalendarRules.shared.setting(on: true, accounts: [], lastUsedKey: nil).available)
        XCTAssertEqual(PlanCalendarRules.shared.line(count: 3, provider: "google"), "Adding 3 blocks to Google")
    }

    func testAddEventRulesReachSwift() {
        let google = EditAccount(provider: "google", email: "me@gmail.com")
        XCTAssertEqual(google.key, "google|me@gmail.com")
        XCTAssertEqual(google.label, "Google · me@gmail.com")
        let form = AddEventRules.shared.start(today: 100, nowMinute: 600, day: nil, accounts: [google], lastUsedKey: nil)
            .withTitle(text: "Dentist").stepTime(steps: 2).withLength(minutes: 30)
        XCTAssertEqual(form.minuteOrNone, 645)
        XCTAssertEqual(form.accountKey, google.key)
        XCTAssertEqual(form.withAllDay(on: true).minuteOrNone, -1)
        XCTAssertEqual(AddEventRules.shared.lengthLabel(minutes: 90), "1 h 30")
        XCTAssertEqual(AddEventRules.shared.endLabel(endMinute: 1470), "00:30 next day")
    }

    /// Calendar editing, slice 2c: the Edit form's words and the detail's edit note reach Swift.
    func testEditEventRulesReachSwift() {
        XCTAssertTrue(EditEventRules.shared.TIME_NOTE.hasPrefix("Its time can't be changed"))
        let note = EventEditNote(editId: "e1", text: "This cancels it for 4 people", needsMeka: true, deleteAnyway: true, waiting: false, clash: nil, everyEvent: true, followingEvents: false)
        XCTAssertTrue(note.deleteAnyway)
        // Completeness slice 1: Delete anyway keeps the refused edit's scope (every event of a series).
        XCTAssertTrue(note.everyEvent)
        XCTAssertEqual(EventScopeChoice(label: "Every event", every: true, selected: true, following: false).label, "Every event")
        // Completeness slice 2: This and following reaches Swift as its own choice.
        let following = EventScopeChoice(label: "This and following", every: false, selected: true, following: true)
        XCTAssertTrue(following.following)
        XCTAssertFalse(note.followingEvents)
        XCTAssertFalse(note.waiting)
    }

    /// V1 AI layer, slice 3b: Ask's status line, the answer's lines and a card with its Undo reach Swift.
    func testAskMekaThroughTheBridge() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "ask-\(UUID().uuidString).db", deviceKey: nil
        )
        let status = try await core.aiStatus()
        XCTAssertFalse(status.canAsk)
        XCTAssertEqual(AskRules.shared.statusView(state: "on", reason: nil, spentCents: 120, budgetCents: 2000, level: "ok", month: [], keyRefused: false).line, "On · $1.20 of $20 this month")
        // Walk-through A19: with the server's day rate the AI's month is in pounds, as Obi's voice Live says its own.
        XCTAssertEqual(AskRules.shared.statusView(state: "on", reason: nil, spentCents: 120, budgetCents: 2000, level: "ok", month: [], keyRefused: false, gbpPerUsdMicros: KotlinLong(value: 790_000)).line, "On · £0.95 of £15.80 this month")
        XCTAssertEqual(AskRules.shared.answerLines(text: "One.\n\nTwo."), ["One.", "Two."])
        let card = AskRules.shared.cardOf(p: AskProposalAddTask(title: "Milk", day: nil, minute: nil, tagId: nil, tagName: nil), today: 0)
        XCTAssertEqual(card.line, "Add “Milk”")
        let done = try await core.doAsk(card: card)
        XCTAssertEqual(done.line, "Added “Milk”")
        XCTAssertEqual(core.today.value.upNext?.title, "Milk")
        let undo = try XCTUnwrap(done.undo)
        let back = try await core.undoAsk(undo: undo)
        XCTAssertTrue(back.boolValue)
        XCTAssertNil(core.today.value.upNext)
    }

    /// V1 voice, slice 3: the Mac's talk rules, the flow's effects and a spoken yes with one undo reach Swift.
    func testTalkToMekaOnTheMac() async throws {
        XCTAssertEqual(TalkOrb.shared.label(phase: .speaking, mac: true), "Click to interrupt")
        XCTAssertTrue(TalkProblem.noOnDevice.macLine.contains("can't listen right now"))
        XCTAssertEqual(TalkOrb.shared.levelDbfs(db: -50), 0)
        XCTAssertEqual(TalkOrb.shared.levelDbfs(db: -3), 1)
        XCTAssertEqual(TalkEndpoint.shared.step(startedMs: 0, heardAnything: false, lastWordsMs: 0, nowMs: 9_000), .silence)
        XCTAssertEqual(TalkEndpoint.shared.step(startedMs: 0, heardAnything: true, lastWordsMs: 2_000, nowMs: 2_500), .keep)
        XCTAssertEqual(TalkEndpoint.shared.step(startedMs: 0, heardAnything: true, lastWordsMs: 2_000, nowMs: 3_600), .finish)
        // The Mac's voice qualities: default 1, enhanced 2, premium 3; British first.
        let best = TalkVoice.shared.best(voices: [
            VoiceCandidate(name: "us.premium", language: "en-US", quality: 3, needsNetwork: false, installed: true),
            VoiceCandidate(name: "gb.enhanced", language: "en-GB", quality: 2, needsNetwork: false, installed: true),
            VoiceCandidate(name: "gb.default", language: "en-GB", quality: 1, needsNetwork: false, installed: true),
        ])
        XCTAssertEqual(best?.name, "gb.enhanced")
        let start = TalkFlow.shared.start()
        XCTAssertEqual(start.session.phase, .listening)
        XCTAssertTrue(start.effects.first is TalkEffectListen)

        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "talk-\(UUID().uuidString).db", deviceKey: nil
        )
        let card = AskRules.shared.cardOf(p: AskProposalAddTask(title: "Milk", day: nil, minute: nil, tagId: nil, tagName: nil), today: 0)
        let did = try await core.doTalk(cards: [card])
        XCTAssertEqual(did.barLine, "Added “Milk”")
        XCTAssertEqual(core.today.value.upNext?.title, "Milk")
        let back = try await core.undoTalk(undos: did.undos)
        XCTAssertTrue(back.boolValue)
        XCTAssertNil(core.today.value.upNext)
    }

    /// Ask's one field (Fold review 2026-10-09 07:26, item 8): the matches, Return and the words reach Swift.
    func testAskFieldReachesSwift() {
        let rules = AskFieldRules.shared
        XCTAssertEqual(rules.placeholder(canAsk: true), "Ask or search…")
        XCTAssertEqual(rules.onReturn(typed: "dentist", canAsk: false), AskReturn.search)
        XCTAssertEqual(rules.onReturn(typed: "what's on", canAsk: true), AskReturn.ask)
        XCTAssertTrue(rules.showMatches(typed: "dentist", asked: nil))
        XCTAssertFalse(rules.showMatches(typed: "what's on", asked: "what's on"))
        let hit = SearchHit(id: "t1", kind: .task, title: "Dentist", detail: "Planned today 14:00", snippet: nil,
                            target: .task, task: nil, score: 5, place: nil)
        let view = SearchView(query: "den", groups: [SearchGroup(kind: .task, label: "Tasks", hits: [hit], more: 0)], total: 3)
        let m = rules.matches(view: view, typed: "den", canAsk: true)
        XCTAssertEqual(m?.rows.first?.line, "Task · Planned today 14:00")
        XCTAssertEqual(m?.seeAll, "See all 3 matches")
        XCTAssertNil(rules.matches(view: view, typed: "dentist", canAsk: true))
        XCTAssertEqual(rules.idleLine(canAsk: false, mac: true), "Type to search · nothing leaves this Mac")
        XCTAssertTrue(rules.INFO.contains("Return asks Navilife"))
    }

    /// Places item 1: each weekday's own hours (Thursday's short day) reach Swift.
    func testWorkDayHoursReachSwift() {
        let s = WorkSchedule.companion.DEFAULT
        XCTAssertEqual(s.summary, "Mon–Wed, Fri · 09:00–17:30 · Thu 09:00–15:30")
        let rows = s.weekRows
        XCTAssertEqual(rows.map { $0.dayShort }, ["Mon", "Tue", "Wed", "Thu", "Fri"])
        XCTAssertTrue(rows[3].own)
        XCTAssertEqual(rows[3].line, "09:00–15:30 · own hours")
        XCTAssertEqual(rows[0].line, "09:00–17:30 · usual")
    }

    /// Places item 2: work is About you's (rule 13; invented here), and the work field's line reaches Swift.
    func testPlacesReachSwift() {
        _ = Household.shared.usePlaces(home: "", work: "Riverside", assistantNumber: "")
        defer { _ = Household.shared.set(n: HouseholdNames.companion.EMPTY) }
        XCTAssertEqual(PlacesRules.shared.defaultWork, "Riverside")
        XCTAssertTrue(PlacesRules.shared.isDefaultWork(name: nil))
        XCTAssertTrue(PlacesRules.shared.isDefaultWork(name: "riverside"))
        XCTAssertFalse(PlacesRules.shared.isDefaultWork(name: "Cambridge"))
        XCTAssertEqual(PlacesRules.shared.workLine(place: "Riverside"), "Work forecast for Riverside · on office days")
        XCTAssertEqual(WeatherView.companion.EMPTY.workChoice, WeatherPlaceView.companion.NO_WORK)
    }

    /** Places item 4: the commute's train line reaches Today on the Mac through the weather view. */
    func testRouteReachesSwift() {
        XCTAssertNil(WeatherView.companion.EMPTY.route)
        let line = RouteLine(text: "South Rail · Metro line · good service", lit: false, spoken: "Trains: South Rail, Metro line, good service", brief: "South Rail, Metro line, good service")
        XCTAssertFalse(line.lit)
        // Rule 13, release 2 slice 6: the route is About you's Train route (an invented one here).
        _ = Household.shared.useRoute(typed: "South Rail to Oakfield Junction, then Metro line; or North Rail to Riverside")
        defer { _ = Household.shared.set(n: HouseholdNames.companion.EMPTY) }
        XCTAssertEqual(RouteRules.shared.name(id: "metro", r: RouteRules.shared.route()), "Metro line")
        XCTAssertEqual(RouteRules.shared.route()?.text, "South Rail to Oakfield Junction, then Metro line; or North Rail to Riverside")
        XCTAssertEqual(RouteRules.shared.words(severity: 9), "minor delays")
        XCTAssertEqual(CalendarAccountRules.shared.providerLabel(provider: "lines"), "Train lines")
    }

    func testBlockListReachesSwift() {
        XCTAssertEqual(BlockedCallersView.companion.EMPTY.rows.count, 0)
        XCTAssertEqual(BlockedCallersView.companion.EMPTY.line, BlockedCallerRules.shared.EMPTY_LINE)
        XCTAssertEqual(BlockedCallerRules.shared.display(number: "+441632960691"), "01632 960691")
        XCTAssertNil(BlockedCallerRules.shared.keyOf(number: "abc"))
        // The assistant's number is About you's (rule 13; invented here).
        XCTAssertEqual(CallScreeningRules.shared.testLine(number: "01632 960000"), "Test it: ring 01632 960000 from another phone")
        XCTAssertEqual(CallScreeningRules.shared.assistantName(number: nil), "Navilife's assistant")
    }

    func testCallCreditReachesSwift() {
        // The call assistant's low-balance guard: the Work sheet's paused line and the Top up card's link.
        XCTAssertEqual(
            CallScreeningRules.shared.statusLine(switchedOn: true, atWork: true, screeningAllowed: nil, paused: true),
            "Paused · Twilio credit · calls ring as usual until it's topped up"
        )
        XCTAssertEqual(CallCreditRules.shared.money(pence: 420, currency: "GBP"), "£4.20")
        XCTAssertEqual(CallCreditRules.shared.TOP_UP_URL, "https://www.twilio.com/console/billing")
        XCTAssertEqual(NoticeSource.callCredit.label, "Call assistant credit")
    }

    func testBlockFromAHeldMessageReachesSwift() {
        // Call assistant polish 8b b, e and 8: Block on a stranger's message, the 7726 text, the one-screener note.
        XCTAssertEqual(BlockedCallerRules.shared.reportText(number: "+441632960691"), "Call 01632960691")
        XCTAssertTrue(BlockedCallerRules.shared.macReportHint(number: "01632960691").contains("7726"))
        XCTAssertFalse(BlockedCallersView.companion.EMPTY.has(number: "01632 960691"))
        XCTAssertEqual(CallScreeningRules.shared.ONE_SCREENER_LINES.count, 3)
        // Walk-through 2026-12-01 A18: the explanations sit behind Spam protection's ⓘ; the Mac's leave out Recognise callers.
        let macInfo = SpamProtectionRules.shared.infoLines(fold: false)
        XCTAssertEqual(macInfo.first, SpamProtectionRules.shared.HINT)
        // Walk-through 2026-12-06 A6: a short lead, then the detail.
        XCTAssertEqual(macInfo[1], SpamProtectionRules.shared.HINT_DETAIL)
        XCTAssertEqual(SpamProtectionRules.shared.infoLines(fold: true).count, macInfo.count + 1)
        XCTAssertEqual(SpamProtectionRules.shared.recogniseRow().spoken, "Recognise callers, Allow")
    }

    func testSpamProtectionIsAlwaysOnAndReachesSwift() {
        // Spam calls still ring, slice 1: the shared copy, and an official claim's heads-up.
        XCTAssertTrue(SpamProtectionRules.shared.HINT.hasPrefix("Spam protection is always on."))
        XCTAssertEqual(OfficialCallerRules.shared.claim(networkName: "Eastshire Police"), OfficialClaim.police)
        XCTAssertTrue(OfficialCallerRules.shared.isEmergency(number: "999"))
        XCTAssertEqual(AutoBlockRules.shared.blockedLine(number: "+441632960123"), "Blocked 01632 960123 · it won't ring again")
    }

    func testSuspectedSpamReachesSwift() {
        // Call assistant polish 8b c: the AI's flags arrive as Suspected spam rows with Block · Not spam.
        XCTAssertEqual(BlockedCallersView.companion.EMPTY.suspects.count, 0)
        XCTAssertEqual(SuspectedSpamRules.shared.TITLE, "Suspected spam")
        XCTAssertEqual(SuspectedSpamRules.shared.NOT_SPAM_LABEL, "Not spam")
        XCTAssertEqual(SuspectedSpamRules.shared.blockWhy(why: "Claims to be HMRC"), "Suspected scam · Claims to be HMRC")
        XCTAssertNil(SuspectedSpamRules.shared.cleanWhy(why: "see https://x.example"))
    }

    func testBlockedCallsReachSwift() {
        // Spam calls still ring, slice 4: Activity → Blocked calls with Unblock / Block again.
        XCTAssertEqual(BlockedCallersView.companion.EMPTY.stopped.count, 0)
        XCTAssertNil(BlockedCallersView.companion.EMPTY.stoppedLine)
        XCTAssertEqual(StoppedCallRules.shared.TITLE, "Blocked calls")
        XCTAssertEqual(StoppedCallRules.shared.UNBLOCK_LABEL, "Unblock")
        XCTAssertEqual(StoppedCallRules.shared.BLOCK_AGAIN_LABEL, "Block again")
    }

    func testRecentCallsReachSwift() {
        // Call notifications, slice 4: Activity → Calls and a call's detail.
        XCTAssertTrue(CallLogView.companion.EMPTY.isEmpty)
        XCTAssertNil(CallLogView.companion.EMPTY.line)
        XCTAssertEqual(CallLogRules.shared.TITLE, "Recent calls")
        XCTAssertEqual(CallLogRules.shared.CHIP_BLOCKED, "Blocked")
        XCTAssertEqual(CallLogRules.shared.dayLabel(day: 10, today: 11), "Yesterday")
    }

    func testMoneyRulesReachSwift() {
        // Money manager, slice 1: a statement file is read, a shop categorised, Money starts locked, the tile has no amount.
        let read = MoneyCsv.shared.read(text: "Date,Description,Amount\n02/10/2026,TESCO STORES 2041,-40.00\n")
        XCTAssertNil(read.problem)
        XCTAssertEqual(read.rows.first?.pence, -4000)
        XCTAssertEqual(MoneyCategoryRules.shared.merchantKey(text: "CARD PAYMENT TO TESCO STORES 2041"), "TESCO STORES")
        XCTAssertEqual(MoneyCategoryRules.shared.categoryOf(text: "COSTA COFFEE", pence: -320), MoneyCategory.coffee)
        XCTAssertTrue(MoneyView.companion.LOCKED.locked)
        XCTAssertEqual(MoneyRules.shared.signed(pence: -2340), "−£23.40")
        XCTAssertEqual(MoneyRules.shared.CHOICES.first?.label, "Groceries")
    }

    func testMoneyAskReachesSwift() {
        // Money manager (16): which questions are money ones, the amount read, and the unlock's words cross to Swift.
        XCTAssertTrue(MoneyAskRules.shared.isAbout(question: "can I afford £300 on Saturday?"))
        XCTAssertFalse(MoneyAskRules.shared.isAbout(question: "how do I import a statement?"))
        XCTAssertEqual(MoneyAskRules.shared.amount(q: "can I afford £300?"), KotlinLong(value: 30_000))
        XCTAssertEqual(MoneyAskRules.shared.UNLOCK, "Unlock Money to answer")
    }

    func testMoneyTipsReachSwift() {
        // Money manager, slice 2: the tip kinds and their words cross to Swift; nothing hidden says nothing.
        XCTAssertEqual(MoneyTipKind.habit.key, "habit")
        XCTAssertEqual(MoneyTips.shared.HIDE, "Hide tips like this")
        XCTAssertNil(MoneyTips.shared.hiddenLine(hidden: Set<String>()))
        XCTAssertEqual(MoneyTips.shared.hiddenLine(hidden: ["rise"]), "Hidden: tips on price rises")
        XCTAssertTrue(MoneyView.companion.LOCKED.tips.isEmpty)
    }

    func testMoneyWatchReachesSwift() {
        // Money manager, slice 3: the watchdog's words and head cross to Swift; a locked screen has no alerts.
        XCTAssertEqual(MoneyWatch.shared.FINE, "That's fine")
        XCTAssertEqual(MoneyWatch.shared.head(n: 2), "WORTH A LOOK · 2")
        XCTAssertEqual(MoneyWatch.shared.CHECK, "Check this")
        XCTAssertEqual(MoneyAlertKind.duplicate.key, "double")
        XCTAssertTrue(MoneyView.companion.LOCKED.alerts.isEmpty)
    }

    func testMoneyForecastReachesSwift() {
        // Money manager, slice 4: the forecast's words and the extra's reading cross to Swift; a locked screen has none.
        XCTAssertEqual(MoneyForecast.shared.HEAD, "FORECAST · AN AVERAGE MONTH")
        XCTAssertEqual(MoneyForecast.shared.parseExtra(text: "£50 a week"), KotlinLong(value: 21_666))
        XCTAssertNil(MoneyForecast.shared.parseExtra(text: "lots"))
        XCTAssertEqual(MoneyForecast.shared.extraSaid(pence: 20_000), "What if: £200 a month more coming in")
        XCTAssertNil(MoneyView.companion.LOCKED.forecast)
    }

    func testPlanLowerHalfReachesSwift() {
        // Plan's lower half, slice 1: the start tiles, the short bar tags and the slider's steps cross to Swift.
        let none = MoneyGoalsView(head: MoneyGoals.shared.HEAD, rows: [], empty: MoneyGoals.shared.EMPTY, foot: MoneyGoals.shared.FOOT)
        let e = MoneyPlanMore.shared.goalsEmpty(goals: none, hasSave: true, hasClear: false)
        XCTAssertEqual(e?.tiles.map { $0.name }, ["Save each month", "Add a £ goal"])
        XCTAssertEqual(e?.title, "No money goals yet")
        XCTAssertEqual(MoneyPlanMore.shared.short(p: 630_000), "+£6.3k")
        XCTAssertEqual(MoneyPlanMore.shared.cutPence(pounds: 160), 15_000)
        XCTAssertEqual(MoneyPlanMore.shared.CUT_MAX_POUNDS, 600)
    }

    func testPlanChallengesAndAbroadReachSwift() {
        // Plan's lower half, slice 2: the challenge tiles' words, the fun money chips and their text cross to Swift.
        XCTAssertEqual(MoneyPlanMore.shared.funText(pounds: 40), "£40")
        XCTAssertEqual(MoneyPlanMore.shared.FUN_CHIPS.map { $0.int32Value }, [40, 60, 80])
        XCTAssertEqual(MoneyPlanMore.shared.ABROAD_HEAD, "PAYING ABROAD · LAST 12 MONTHS")
        XCTAssertEqual(MoneyNoSpendView.companion.WEEK_FREE, 1)
    }

    func testMoneyCardsReachSwift() {
        // Money manager, slice 7: the cards block's words cross to Swift, typed values parse; a locked screen has none.
        XCTAssertEqual(MoneyCards.shared.HEAD, "CARDS")
        XCTAssertEqual(MoneyCards.shared.parseDue(text: "23rd")?.int32Value, 23)
        XCTAssertEqual(MoneyCards.shared.parseAmount(text: "£640")?.int64Value, 64000)
        XCTAssertEqual(MoneyCards.shared.ordinal(n: 2), "2nd")
        XCTAssertNil(MoneyView.companion.LOCKED.cards)
    }

    func testMoneyPaydayReachesSwift() {
        // Money manager, slice 6: the payday block's words cross to Swift, a typed balance parses; a locked screen has none.
        XCTAssertEqual(MoneyPayday.shared.HEAD, "UNTIL PAYDAY")
        XCTAssertEqual(MoneyPayday.shared.parseBalance(text: "-£50")?.int64Value, -5000)
        XCTAssertNil(MoneyView.companion.LOCKED.payday)
    }

    func testMoneyWorthReachesSwift() {
        // Money manager, slice 8: net worth's words and a typed line cross to Swift; a locked screen has none.
        XCTAssertEqual(MoneyWorth.shared.HEAD, "NET WORTH")
        let p = MoneyWorth.shared.parse(text: "Car loan £3,200")
        XCTAssertEqual(p?.name, "Car loan")
        XCTAssertEqual(p?.owes, true)
        XCTAssertEqual(p?.pence, 320_000)
        XCTAssertNil(MoneyView.companion.LOCKED.worth)
        // Net worth's typed things leave the card for a popover: one row, "Add…" with nothing typed.
        XCTAssertEqual(MoneyWorthOther.shared.TITLE, "Outside these accounts")
        XCTAssertNil(MoneyWorthOther.shared.row(w: nil))
        XCTAssertTrue(MoneyWorthOther.shared.rows(w: nil).isEmpty)
        // Week 9, A1: the sheet's hint leaves out what he typed; with nothing typed it is the usual three examples.
        XCTAssertEqual(MoneyWorthOther.shared.hint(rows: []), MoneyWorthOther.shared.HINT)
    }

    func testMoneyRefundsReachSwift() {
        // Money manager, slice 5: the refunds section's words cross to Swift; a locked screen has none.
        XCTAssertEqual(MoneyRefunds.shared.HEAD, "REFUNDS ON THE WAY")
        XCTAssertEqual(MoneyRefunds.shared.CLOSE, "Close it")
        XCTAssertEqual(MoneyRefunds.shared.BACK, "back")
        XCTAssertNil(MoneyView.companion.LOCKED.refunds)
    }

    func testKidsRulesReachSwift() {
        // Kids' admin, slice 1: a size is tidied, both apps write the same child, no children → About you first.
        let rules = KidsRules.shared
        XCTAssertEqual(rules.tidy(typed: "7-8 years"), "7–8 years")
        XCTAssertNil(rules.tidy(typed: "big"))
        XCTAssertEqual(rules.idFor(name: "Mary Jane"), "c-mary-jane")
        XCTAssertEqual(KidsView.companion.EMPTY.empty, rules.NO_CHILDREN)
        // Walk-through 2026-11-22 A15: a blank Gifts page says it once, with no tiles or cards under Add a birthday.
        XCTAssertTrue(GiftsPageRules.shared.blank(view: GiftsView.companion.EMPTY))
        XCTAssertFalse(GiftsPageRules.shared.showsTiles(view: GiftsView.companion.EMPTY))
        XCTAssertEqual(GiftsPageRules.shared.page(view: GiftsView.companion.EMPTY, today: 20_741).tileCount, 0)
        XCTAssertEqual(GiftsPageRules.shared.ADD_FIRST, "Add a birthday")
        // Walk-through 2026-12-27 A8 (g23 2): an idea noted and Gift sorted each leave a line saying so.
        XCTAssertEqual(GiftsPageRules.shared.ideaNoted(title: "Alex's birthday", idea: "A bike helmet"), "Noted for Alex's birthday: A bike helmet")
        XCTAssertEqual(GiftsPageRules.shared.sortedLine(title: "Alex's birthday", sorted: true), "Gift sorted for Alex's birthday")
        // Walk-through 2026-12-27 A11 (g23 3): a sorted row says it once, under its name; the right keeps the day.
        XCTAssertTrue(GiftsPageRules.shared.SORTED_SAID_ONCE)
        // Walk-through 2026-11-22 A15: a blank Kids page says it once, with no tiles or cards under its button.
        XCTAssertTrue(KidsPageRules.shared.blank(view: KidsView.companion.EMPTY))
        XCTAssertFalse(KidsPageRules.shared.showsTiles(view: KidsView.companion.EMPTY))
        XCTAssertEqual(KidsPageRules.shared.page(view: KidsView.companion.EMPTY, today: 20_741).tileCount, 0)
        XCTAssertEqual(KidsPageRules.shared.OPEN_ABOUT_YOU, "Open About you")
        // Slice 2: a typed club fee is read (or turned away with why).
        XCTAssertEqual(rules.readFee(typed: "Football £35 monthly", today: 20_741).second as? String, rules.FEE_NO_DATE)
        XCTAssertEqual(rules.readFee(typed: "Football £35 monthly from 1 Nov", today: 20_741).first?.title, "Football")
        // Slice 3: THIS WEEK's words for a school thing ("Alex: PE kit").
        let pe = SchoolThing(id: "pe", kind: SchoolKind.weekly, title: "PE", who: "Alex")
        XCTAssertEqual(KidsWeekRules.shared.schoolText(t: pe, who: "Alex"), "Alex: PE kit")
        // Slice 5: a chore line and a weekly amount are read; nothing set shows nothing.
        let chores = KidChoreRules.shared
        XCTAssertEqual(chores.readChore(typed: "Tidy room £1").first?.title, "Tidy room")
        XCTAssertEqual(chores.readChore(typed: "Tidy room £1").first?.rewardPence?.int64Value, 100)
        XCTAssertEqual(chores.readPocket(typed: "lots").second as? String, chores.BAD_POCKET)
        // Found and fixing, week 9, A11 (g19 9): the chores sheet's chores, sum and Paid sit in one card, never an empty one.
        XCTAssertTrue(chores.ALONE_IN_CARD)
        XCTAssertFalse(chores.cardShown(money: KidMoney.companion.NONE))
        XCTAssertFalse(KidMoney.companion.NONE.shown)
        // Found and fixing, week 10, A11 (g22 5): the dots say the week's count; a tick that went through says nothing more.
        XCTAssertTrue(chores.COUNT_SAID_BY_DOTS && chores.TICK_SAID_BY_DOT)
        XCTAssertNil(KidMoney.companion.NONE.weekShownLine)
        XCTAssertNil(chores.tickShown(r: KidSaved(line: "Tidy room · done today", refused: false, undo: nil, feeUndo: nil, moneyUndo: nil)))
        XCTAssertNotNil(chores.tickShown(r: KidSaved(line: chores.NOT_THIS_WEEK, refused: true, undo: nil, feeUndo: nil, moneyUndo: nil)))
        // Week 8, A15: the help is all behind the ⓘ; on a child's card only what waits for him is gold.
        XCTAssertTrue(KidsPageRules.shared.INFO.contains("Lists → Renewals"))
        let fee = KidFeeRow(id: "f1", title: "Football", line: "£35", due: true, dueDay: 20_742, spoken: "Football")
        let kid = KidCard(name: "Alex", line: "", sizes: [], sizesLine: "Shoes 13", checkedLine: "", due: false, spoken: "Alex",
                          fees: [fee], fitButton: rules.ALL_FIT, money: KidMoney.companion.NONE)
        XCTAssertTrue(KidsGold.shared.feePaidIsGold(kid: kid, feeId: "f1"))
        XCTAssertFalse(KidsGold.shared.fitIsGold(kid: kid))
        XCTAssertFalse(KidsGold.shared.payIsGold(kid: kid, moneySheet: true))
        XCTAssertFalse(KidsGold.shared.CLOSE_IS_GOLD || KidsGold.shared.WARNING_IS_GOLD)
    }

    func testReflectionRulesReachSwift() {
        // Weekly reflection, slice 1: a suggestion adds once on its own line; the week's facts in one line.
        let rules = ReflectionRules.shared
        XCTAssertEqual(rules.withHint(field: "Shipped it", hint: "Gym"), "Shipped it\nGym")
        XCTAssertEqual(rules.withHint(field: "Shipped it\ngym", hint: "Gym"), "Shipped it\ngym")
        XCTAssertEqual(rules.facts(done: 5, habitsMet: 1, habits: 2, wins: 1, stillOpen: 0), "5 done · 1 of 2 habits met · 1 win")
        XCTAssertEqual(rules.facts(done: 0, habitsMet: 0, habits: 0, wins: 0, stillOpen: 0), rules.QUIET_WEEK)
        // Slice 2: "reflect on my week" said to Talk on the Mac opens the reflection.
        let said = TalkFlow.shared.heard(s: TalkFlow.shared.start().session, utterance: "reflect on my week",
                                         places: TalkOpenRules.shared.MAC)
        XCTAssertEqual((said.effects.first as? TalkEffectSpeak)?.text, rules.OPENING)
        let done = TalkFlow.shared.spoke(s: said.session)
        XCTAssertEqual((done.effects.last as? TalkEffectOpen)?.place, TalkPlace.reflect)
        // Done for the day, completeness 2: "shut down the day" said to Talk on the Mac opens the shutdown sheet.
        let shut = TalkFlow.shared.heard(s: TalkFlow.shared.start().session, utterance: "shut down the day",
                                         places: TalkOpenRules.shared.MAC)
        XCTAssertEqual((shut.effects.first as? TalkEffectSpeak)?.text, TalkOpenRules.shared.OPENING_SHUTDOWN)
        XCTAssertEqual((TalkFlow.shared.spoke(s: shut.session).effects.last as? TalkEffectOpen)?.place, TalkPlace.shutdown)
        // Slice 3: the Sunday time, as the picker shows it.
        let review = ReviewRules.shared
        XCTAssertEqual(review.whenLine(start: 19 * 60 + 30), "Comes on Sundays at 19:30 · through Monday")
        XCTAssertEqual(review.timeChoices(start: 18 * 60).map { Int($0.int32Value) }, [960, 1020, 1080, 1140, 1200, 1260])
        XCTAssertFalse(review.validStart(minute: 23 * 60))
        // Slice 4: Later tonight, its button and what it says, and the heads-up's button name the Mac answers.
        XCTAssertEqual(review.LATER_LABEL, "Later tonight")
        XCTAssertEqual(review.laterSaid(minute: 20 * 60 + 15), "Your weekly review comes back at 20:15")
        XCTAssertEqual(NotifyRules.shared.actionName(a: NoticeAction.laterTonight), "LATER_TONIGHT") // MacNotifier.laterTonightAction
        XCTAssertEqual(NotifyRules.shared.actionName(a: NoticeAction.allStillFit), "ALL_STILL_FIT") // MacNotifier.allStillFitAction, kids' admin, slice 6
        XCTAssertEqual(NotifyRules.shared.actionName(a: NoticeAction.shutDownLater), "SHUT_DOWN_LATER") // MacNotifier.shutdownLaterAction, Done for the day, completeness
        XCTAssertEqual(NotifyRules.shared.targetName(t: .kids), "KIDS")
        XCTAssertEqual(NoticeSource.barca.label, "Barça match day") // Barça match day, slice 1: listed in Notifications like the rest
        XCTAssertEqual(NoticeSource.barcaGoals.label, "Barça goals") // slice 2: each goal, then full time, in one place
        XCTAssertEqual(NoticeSource.barcaResult.label, "Barça full time")
        XCTAssertEqual(NoticeSource.meetingPrep.label, "Meeting prep (before meetings)")
        XCTAssertEqual(NoticeSource.balance.label, "Balance: an area short of its target (Thursday)") // Balance view, slice 4: the weekly nudge, listed like the rest
        XCTAssertEqual(NoticeSource.protectedMail.label, "Work mail that waited (protected time)") // Protected time, slice 6: the morning note, its own row
        // Balance view, slice 5: the "Count as" chips reach Swift as plain Strings.
        XCTAssertEqual(BalanceRules.shared.countAsCodes(), ["FAMILY", "HEALTH", "YOURSELF", "WORK", "NONE"])
        XCTAssertEqual(BalanceRules.shared.countAsLabel(code: "NONE"), "Don't count")
        XCTAssertEqual(BalanceRules.shared.key(title: "  Choir   PRACTICE! "), "choir practice")
        XCTAssertEqual(MeetingPrepLead.companion.of(key: "30"), MeetingPrepLead.thirty) // Meeting prep, slice 2: the Mail sheet's chips
    }

    func testScreenshotRulesReachSwift() {
        // Screenshots and photos, slice 2: what a new screenshot looks like, and which ones are read.
        let rules = ScreenshotRules.shared
        let notice = rules.noticeFor(text: "Oakfield Dental\nYour appointment is on Thu 16 Oct at 15:00")
        XCTAssertEqual(notice?.title, "Screenshot · looks like an appointment")
        XCTAssertEqual(notice?.text, "Your appointment is on Thu 16 Oct at 15:00")
        XCTAssertNil(rules.noticeFor(text: "haha see you later then"))
        let now: Int64 = 1_800_000_000_000
        let c = [ScreenshotCandidate(id: "/a.png", takenAtMs: now - 60_000, screenshot: true)]
        XCTAssertEqual(rules.pick(candidates: c, sinceMs: now - 120_000, nowMs: now).map(\.id), ["/a.png"])
        XCTAssertTrue(rules.pick(candidates: c, sinceMs: now, nowMs: now).isEmpty)
    }

    func testVoiceWaveformReachesSwift() {
        // Call notifications, slice 7: the player's scrub bar and waveform.
        let rules = VoiceRecordingRules.shared
        XCTAssertEqual(rules.seekMs(fraction: 0.25, durationMs: 40_000), 10_000)
        XCTAssertEqual(rules.startFromMs(fraction: 1, durationMs: 40_000), 0)
        XCTAssertEqual(rules.spoken(positionMs: 12_400, durationMs: 40_000), "Voice message, 0:12 of 0:40")
        XCTAssertEqual(VoiceWaveformRules.shared.BARS, 48)
        XCTAssertTrue(VoiceWaveformRules.shared.bars(levels: [], bars: 48).isEmpty)
    }

    func testVoiceRecordingReachesSwift() {
        // Call assistant polish 8c: the player's line and bar, and only a held id is ever asked for.
        let rules = VoiceRecordingRules.shared
        XCTAssertEqual(rules.progressLine(positionMs: 12_400, durationMs: 40_000), "0:12 / 0:40")
        XCTAssertEqual(rules.fraction(positionMs: 20_000, durationMs: 40_000), 0.5)
        XCTAssertTrue(rules.isHeldId(id: "h0123456789abcdef"))
        XCTAssertFalse(rules.isHeldId(id: "../x"))
        XCTAssertEqual(rules.KEEP_MS, 7 * 24 * 60 * 60_000)
        XCTAssertTrue(rules.PRIVACY.contains("7 days"))
    }

    func testBookingCallRecordingReachesSwift() {
        // Recordings with both voices, slice 2: the result card's player, and only a call card's id is ever asked for.
        let rules = CallRecordingRules.shared
        XCTAssertTrue(rules.isBookingId(id: "0123456789abcdef0123456789abcdef"))
        XCTAssertFalse(rules.isBookingId(id: "h0123456789abcdef"))
        XCTAssertEqual(rules.BOOKING_LABEL, "Listen to the call")
        XCTAssertTrue(rules.BOOKING_FOOT.contains("7 days"))
        XCTAssertFalse(rules.bookingPlayable(audio: true, endedAtMs: nil, nowMs: 1_000, keepDays: 7))
        XCTAssertTrue(rules.bookingPlayable(audio: true, endedAtMs: KotlinLong(value: 500), nowMs: 1_000, keepDays: 7))
    }

    func testMorningReadOutReachesSwift() {
        // The morning read-out (2026-11-11): the first morning open reads the brief, the second doesn't.
        let rules = MorningReadOutRules.shared
        XCTAssertTrue(rules.reads(lastDay: KotlinLong(value: 9), today: 10, minuteOfDay: 7 * 60 + 15, startMinute: 7 * 60, ready: true,
                                  seenToday: false, quiet: false, atWork: false, onCall: false, silent: false, private: true))
        XCTAssertFalse(rules.reads(lastDay: KotlinLong(value: 10), today: 10, minuteOfDay: 7 * 60 + 15, startMinute: 7 * 60, ready: true,
                                   seenToday: false, quiet: false, atWork: false, onCall: false, silent: false, private: true))
        XCTAssertEqual(rules.line(preparing: false), "Reading your morning brief")
    }

    func testCallSpeakerReachesSwift() {
        // Recordings with both voices, slice 3: who's speaking along the words as the call's recording plays.
        let rules = CallRecordingRules.shared
        let lines = [BookingWordLine(who: "Obi", text: "Hi, this is Obi.", obi: true),
                     BookingWordLine(who: "Rosa's Kitchen", text: "How can I help?", obi: false)]
        let at = rules.wordTimes(raw: "0,2500", lines: 2)
        XCTAssertEqual(at.count, 2)
        let now = rules.speaking(lines: lines, atMs: at, positionMs: 3_000)
        XCTAssertEqual(now?.who, "Rosa's Kitchen")
        XCTAssertEqual(now?.obi, false)
        XCTAssertEqual(rules.speakingSpoken(s: now!), "Rosa's Kitchen is speaking: How can I help?")
        XCTAssertNil(rules.speaking(lines: lines, atMs: [], positionMs: 3_000))
    }

    func testPlayMyMessagesReachesSwift() {
        // Call assistant polish 8c: "play my messages" in Talk is played on the Mac, step by step, with no AI call.
        XCTAssertTrue(VoicePlaylistRules.shared.isPlayRequest(utterance: "Play my messages"))
        XCTAssertFalse(VoicePlaylistRules.shared.isPlayRequest(utterance: "read my messages"))
        let step = TalkFlow.shared.heard(s: TalkFlow.shared.start().session, utterance: "who called?")
        XCTAssertTrue(step.effects.first is TalkEffectPlayMessages)
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "playlist-\(UUID().uuidString).db", deviceKey: nil
        )
        let playlist = core.voicePlaylist()
        XCTAssertEqual(playlist.count, 0)
        XCTAssertEqual((playlist.steps.first as? PlayStepSay)?.text, "No voice messages waiting. Anything else?")
    }

    func testReadOutsReachSwift() {
        // Talk's read-outs ("read my brief", "the headlines", "Barça news"): recognised on the Mac, no AI call, the words
        // from the core as one String.
        XCTAssertEqual(ReadOutRules.shared.request(utterance: "read my brief")?.kind, ReadOut.Kind.brief)
        XCTAssertEqual(ReadOutRules.shared.request(utterance: "Barça news")?.topicId, "barca")
        XCTAssertNil(ReadOutRules.shared.request(utterance: "read my messages"))
        let step = TalkFlow.shared.heard(s: TalkFlow.shared.start().session, utterance: "read the headlines")
        let effect = step.effects.first as? TalkEffectReadOut
        XCTAssertEqual(effect?.read.kind, ReadOut.Kind.headlines)
        XCTAssertEqual(step.session.questions, 0)
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "readout-\(UUID().uuidString).db", deviceKey: nil
        )
        XCTAssertEqual(core.talkReadOut(read: ReadOut(kind: .headlines, topicId: nil)), ReadOutRules.shared.NO_HEADLINES)
        XCTAssertEqual(ReadOutRules.shared.showing(read: ReadOut(kind: .brief, topicId: nil)), "Reading your morning brief…")
    }

    func testShoppingReachesSwift() {
        // Family sharing, slice 1: the shopping list's rules and Lists' new tab reach the Mac.
        XCTAssertEqual(ShoppingRules.shared.split(text: "milk, fish and chips;eggs"), ["milk", "fish and chips", "eggs"])
        XCTAssertEqual(ShoppingRules.shared.line(toBuy: 2, got: 1), "2 to buy · 1 got")
        XCTAssertEqual(ShoppingRules.shared.byName(by: "jordan"), "Jordan")
        XCTAssertNil(ShoppingRules.shared.byName(by: "meka"))
        XCTAssertEqual(ShoppingView.companion.EMPTY.line, "Nothing to buy")
        XCTAssertEqual(ListsView.companion.EMPTY.shopping.count, 0)
    }

    func testKitReminderReachesSwift() {
        // Weekend football, slice 1: club fixtures, the chip and the kit list reach the Mac.
        // Rule 13, release 2: the children and clubs come from About you (invented here).
        _ = Household.shared.useTyped(children: "Max, U7\nFelix, U10", clubs: "OTFC Lindenbrook United, HRFC")
        defer { _ = Household.shared.useTyped(children: "", clubs: "") }
        XCTAssertEqual(FootballRules.shared.clubIn(text: "OTFC U9s v Hilltop", clubs: FootballRules.shared.CLUBS), "OTFC")
        XCTAssertEqual(FootballRules.shared.clubIn(text: "hrfc training", clubs: FootballRules.shared.CLUBS), "HRFC")
        XCTAssertNil(FootballRules.shared.clubIn(text: "OTFCX", clubs: FootballRules.shared.CLUBS))
        XCTAssertEqual(FootballRules.shared.CHIP, "Kit reminder")
        XCTAssertEqual(FootballRules.shared.kitTaskId(eventId: "ev1"), "kev1")
        XCTAssertEqual(FootballRules.shared.kitList(tasks: []).first, "Boots")
        XCTAssertEqual(EventMarks.companion.NONE.kitTasks.count, 0)
    }

    func testLeaveOfferReachesSwift() {
        // Weekend football, slice 2: a ground's key and the remembered grounds reach the Mac.
        XCTAssertEqual(FootballRules.shared.venueKey(place: "Eastfield Town FC, Station Rd"), "eastfield town fc station rd")
        XCTAssertNil(FootballRules.shared.venueKey(place: "https://meet.google.com/abc"))
        XCTAssertEqual(FootballRules.shared.AS_LAST_TIME, "as last time")
        XCTAssertEqual(EventMarks.companion.NONE.venues.count, 0)
    }

    func testLeaveByFollowingTheTrafficReachesSwift() {
        // Weekend football, slice 2c: a Leave by taken from the drive follows later answers; the Mac reads the same marks.
        XCTAssertEqual(TravelRules.shared.EARLIER_NOTICE_MIN, 10)
        XCTAssertEqual(DriveFollow(driveMin: 40, setTravelMin: 50, checkedAtMs: 0).earlierMin, 15)
        XCTAssertEqual(EventMarks.companion.NONE.drives.count, 0)
        XCTAssertEqual(EventMarkFields.shared.TRAVEL_DRIVE_KEY, "travelDriveKey")
    }

    func testLateDraftsReachSwift() {
        // Weekend football, slice 3: the "running late" wording and choices reach the Mac.
        XCTAssertEqual(FootballRules.shared.LATE_TITLE, "Running late?")
        XCTAssertEqual(FootballRules.shared.LATE_MINUTES.count, 4)
        XCTAssertEqual(FootballRules.shared.LATE_CAPTION, "Drafts a message; you pick the chat and send it")
    }

    func testMatchResultReachesSwift() {
        // Weekend football, slice 4: "How did it go?" — the words, the line and the Swift-friendly score reach the Mac.
        XCTAssertEqual(FootballRules.shared.RESULT_TITLE, "How did it go?")
        let r = FixtureResult(scoreFor: KotlinInt(int: 3), scoreAgainst: KotlinInt(int: 1), scorers: "Leo 2, Sam", note: nil, atMs: 0)
        XCTAssertEqual(FootballRules.shared.resultLine(r: r), "Won 3–1 · Leo 2, Sam")
        XCTAssertEqual(r.forOrNone, 3)
        let noScore = FixtureResult(scoreFor: nil, scoreAgainst: nil, scorers: nil, note: "Rained off", atMs: 0)
        XCTAssertEqual(noScore.againstOrNone, -1)
        XCTAssertEqual(FootballRules.shared.savedLine(r: noScore), "Saved the note")
        XCTAssertNil(EventMarks.companion.NONE.resultOf(eventId: "x"))
    }

    func testClubChildReachesSwift() {
        // Fold review 17:56, slice 3: the children offered on a club session and the agenda's ask reach the Mac;
        // nothing is set until Meka picks one.
        // Rule 13, release 2: the children and clubs come from About you (invented here).
        _ = Household.shared.useTyped(children: "Max, U7\nFelix, U10", clubs: "OTFC Lindenbrook United, HRFC")
        defer { _ = Household.shared.useTyped(children: "", clubs: "") }
        XCTAssertEqual(ClubChildRules.shared.NAMES, ["Max", "Felix"])
        XCTAssertEqual(ClubChildRules.shared.ASK, "Max or Felix?")
        XCTAssertEqual(EntityTypes.shared.CLUB_SERIES, "club_series")
        XCTAssertTrue(EventMarks.companion.NONE.clubChildren.isEmpty)
    }

    func testShoppingFromAskReachesSwift() async throws {
        // "Add milk to shopping" in Ask and Talk: the card, its undo and Search's Shopping kind reach the Mac.
        let card = AskRules.shared.cardOf(p: AskProposalAddShopping(items: ["milk", "eggs"]), today: 0)
        XCTAssertEqual(card.line, "Add to shopping · milk and eggs")
        XCTAssertEqual(AskFieldRules.shared.kindWord(kind: .shopping), "Shopping")
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "askshop-\(UUID().uuidString).db", deviceKey: nil
        )
        let done = try await core.doAsk(card: card)
        XCTAssertEqual(done.line, "Added milk and eggs to shopping")
        XCTAssertTrue(done.undo is AskUndoTakeBackShopping)
        let undo = try XCTUnwrap(done.undo)
        let back = try await core.undoAsk(undo: undo)
        XCTAssertTrue(back.boolValue)
    }

    func testPlanDinnerFromAskReachesSwift() {
        // "Plan chilli for Friday" in Ask and Talk (meal plan, slice 2): the dinner card's words reach the Mac.
        let card = AskRules.shared.cardOf(p: AskProposalPlanDinner(day: 1, title: "Pizza", mealId: nil), today: 0)
        XCTAssertEqual(card.line, "Dinner · Pizza for tomorrow · new favourite")
        XCTAssertEqual(card.button, "Plan")
        XCTAssertEqual(TalkRules.shared.phrase(p: card.proposal, today: 0, past: true), "planned Pizza for dinner tomorrow")
    }

    func testSkipDateNightFromAskReachesSwift() {
        // "Skip date night next week" in Ask and Talk (date night, slice 3): the skip card's words reach the Mac.
        let card = AskRules.shared.cardOf(p: AskProposalSkipDateNight(day: 14), today: 0)
        XCTAssertEqual(card.line, "Skip date night · Thu 15 Jan")
        XCTAssertEqual(card.button, "Skip")
        XCTAssertEqual(TalkRules.shared.phrase(p: card.proposal, today: 13, past: true), "skipped date night tomorrow")
    }

    func testSkipLifeAdminFromAskReachesSwift() {
        // "Skip admin this week" in Ask and Talk (life admin hour, slice 3): the skip card's words reach the Mac.
        let card = AskRules.shared.cardOf(p: AskProposalSkipLifeAdmin(weekStart: -3, day: 2, whenLine: "Sat 3 Jan 10:00–11:00"), today: 0)
        XCTAssertEqual(card.line, "Skip this week's life admin hour · Sat 3 Jan 10:00–11:00")
        XCTAssertEqual(card.button, "Skip")
        XCTAssertEqual(TalkRules.shared.phrase(p: card.proposal, today: 1, past: true), "skipped this week's life admin hour tomorrow")
        XCTAssertEqual(AskItemKind.lifeAdmin.wire, "life_admin")
    }

    func testGiftIdeaFromAskReachesSwift() {
        // "Note a scarf as a gift idea for Mum" in Ask and Talk (gift planner, slice 2): the card's words reach the Mac.
        let card = AskRules.shared.cardOf(p: AskProposalAddGiftIdea(occasionId: "o1", title: "Mum's birthday", idea: "Silk scarf"), today: 0)
        XCTAssertEqual(card.line, "Gift idea for Mum's birthday · Silk scarf")
        XCTAssertEqual(card.button, "Note")
        XCTAssertEqual(TalkRules.shared.phrase(p: card.proposal, today: 0, past: true), "noted Silk scarf as a gift idea for Mum's birthday")
        XCTAssertEqual(AskItemKind.gifts.wire, "gifts")
    }

    func testPromiseFromAskReachesSwift() {
        // "I told Theo I'd fix his bike" in Ask and Talk (People, slice 3): the card's words reach the Mac.
        let card = AskRules.shared.cardOf(p: AskProposalAddPromise(to: "Theo", title: "Fix his bike", byDay: KotlinLong(value: 1)), today: 0)
        XCTAssertEqual(card.line, "Promise to Theo · Fix his bike · by tomorrow")
        XCTAssertEqual(card.button, "Add")
        XCTAssertEqual(TalkRules.shared.phrase(p: card.proposal, today: 0, past: true), "added your promise to Theo: Fix his bike, by tomorrow")
        XCTAssertEqual(AskItemKind.people.wire, "people")
    }

    func testBookingFromAskReachesSwift() {
        // "Add our flight to Barcelona" in Ask and Talk (Travel mode, slice 2a): the card's words reach the Mac.
        let entry = BookingEntry(tripId: "b", kind: .flight, title: "Flight BA478", day: 1, endDay: nil, minute: KotlinInt(value: 460), ref: "ABC123")
        let card = AskRules.shared.cardOf(p: AskProposalAddBooking(entry: entry, tripName: "Barcelona"), today: 0)
        XCTAssertEqual(card.line, "Add to Barcelona · Flight BA478 · Fri 2 Jan 07:40 · ref ABC123")
        XCTAssertEqual(card.button, "Add")
        XCTAssertEqual(TalkRules.shared.phrase(p: card.proposal, today: 0, past: true), "added Flight BA478 tomorrow at 07:40 to the Barcelona trip")
        XCTAssertEqual(AskItemKind.trips.wire, "trips")
    }

    func testHomeUpkeepReachesSwift() {
        // Home upkeep, slice 1: the suggested jobs and their lines reach the Mac (only Strings and an Int64 cross).
        let sat = CivilDate.shared.toEpochDay(year: 2026, month: 10, day: 10)
        let view = HomeUpkeepRules.shared.view(items: [], today: sat)
        XCTAssertEqual(view.rows.count, 6)
        XCTAssertEqual(view.summary, "6 jobs a home needs · add the ones that apply")
        let alarms = view.rows[0]
        XCTAssertEqual(alarms.presetId, "alarms")
        XCTAssertEqual(alarms.line, "Every month · a nudge on the day")
        XCTAssertFalse(alarms.tracked)
        XCTAssertTrue(alarms.dateKnown)
        XCTAssertFalse(view.rows[4].dateKnown) // home insurance: Meka sets the date
        XCTAssertEqual(HomeUpkeepRules.shared.LABEL, "Home upkeep")
        XCTAssertEqual(RenewalRules.shared.repeatLabel(r: .halfYearly), "Every 6 months")
    }

    func testMailLabelChoicesReachSwift() {
        // Walk-through week 5, A17: a mail account's label is a row with a menu, not an open row of label buttons.
        let row = MailLabelChoiceRules.shared.row(label: .personal)
        XCTAssertEqual(row.title, "Label")
        XCTAssertEqual(row.value, "Personal")
        let sheet = MailLabelChoiceRules.shared.sheet(label: .personal)
        XCTAssertEqual(sheet.choices.map { $0.label }, ["Personal", "Business"])
        XCTAssertEqual(sheet.choices.filter { $0.lit }.map { $0.name }, ["PERSONAL"])
        XCTAssertEqual(MailLabelChoiceRules.shared.named(label: .personal, name: "BUSINESS"), .business)
        XCTAssertNil(MailLabelChoiceRules.shared.named(label: .personal, name: "PERSONAL"))
        // Week 9, A7 (g02 9): an Outlook account reads Personal, and Personal keeps its Outlook label.
        XCTAssertEqual(MailLabelChoiceRules.shared.row(label: .outlook).value, "Personal")
        XCTAssertEqual(MailLabelChoiceRules.shared.purpose(label: .outlook), .personal)
        XCTAssertEqual(MailLabelChoiceRules.shared.named(label: .business, provider: MailProviders.shared.OUTLOOK, name: "PERSONAL"), .outlook)
    }

    func testShutdownCardChoicesReachSwift() {
        // Walk-through week 5, A17: Shut down's evening card is a row with an On · Off menu, as the Fold's sheet.
        let R = ShutdownCardChoiceRules.shared
        XCTAssertEqual(R.row(off: false).value, "On")
        XCTAssertEqual(R.under(off: false, onLeave: true), "Not on annual leave days")
        XCTAssertNil(R.under(off: true, onLeave: true))
        XCTAssertEqual(R.sheet(off: true).choices.filter { $0.lit }.map { $0.label }, ["Off"])
        XCTAssertEqual(R.named(off: true, name: "on")?.boolValue, true)
        XCTAssertNil(R.named(off: false, name: "on"))
    }

    func testMailSwitchChoicesReachSwift() {
        // Walk-through week 5, A17 (mail finding g2b 12): Mail's three switches are rows with an On · Off menu.
        let R = MailChoiceRules.shared
        let panel = MailAutopilotPanelRules.shared.panel(setting: MailAutopilotSetting(on: true, changedAtMs: nil, markRead: true, readerMarksRead: false), paused: true)
        XCTAssertEqual(R.SWITCHES, ["autopilot", "mark-read", "reader-read"])
        XCTAssertEqual(R.switchRow(key: R.AUTOPILOT, p: panel)?.value, "Paused")
        XCTAssertNotNil(R.switchUnder(key: R.AUTOPILOT, p: panel))
        XCTAssertEqual(R.switchSheet(key: R.READER_READ, p: panel)?.choices.filter { $0.lit }.map { $0.label }, ["Off"])
        XCTAssertEqual(R.switchNamed(key: R.READER_READ, p: panel, name: "on")?.boolValue, true)
        XCTAssertNil(R.switchNamed(key: R.MARK_READ, p: panel, name: "on"))
    }

    func testGoalHabitChoicesReachSwift() {
        // Walk-through week 5, A17: Goals' habit settings are menus of the same choices as the Fold's sheets.
        let R = GoalHabitChoiceRules.shared
        XCTAssertEqual(R.OFTEN_HEAD, "How often")
        XCTAssertEqual(R.longValue(minutes: 20), "20 min")
        XCTAssertEqual(R.whenLine(t: .morning), "Planned between 06:00 and 12:00")
        XCTAssertTrue(R.oftenLine(perWeek: 7).hasPrefix("Every day"))
    }

    func testReflectionChoicesReachSwift() {
        // Walk-through week 5, A17: the reflection's time is a "Comes on Sundays" row with a menu of the Fold's sheet.
        let R = ReflectionChoiceRules.shared
        XCTAssertEqual(R.row(start: 18 * 60).value, "18:00")
        XCTAssertEqual(R.sheet(start: 19 * 60).choices.filter(\.lit).map(\.label), ["19:00"])
        XCTAssertEqual(R.named(start: 18 * 60, name: "1200")?.intValue, 1200)
        XCTAssertNil(R.named(start: 18 * 60, name: "1080"))
    }

    func testEventReminderChoicesReachSwift() {
        // Walk-through week 5, A17: an event's Remind me and Leave by menus hold the Fold's sheets, Off first.
        let R = EventReminderChoiceRules.shared
        XCTAssertEqual(R.remindRow(current: 10).value, "10 min before")
        let remind = R.remindSheet(start: 14 * 60, choices: [5, 10].map { KotlinInt(int: $0) }, current: 10)
        XCTAssertEqual(remind.choices.map(\.label), ["Off", "5 min before", "10 min before"])
        XCTAssertEqual(remind.choices.filter(\.lit).map(\.line), ["Heads-up at 13:50"])
        let leave = R.leaveSheet(start: 14 * 60, choices: [30].map { KotlinInt(int: $0) }, current: 30, alarm: true)
        XCTAssertEqual(leave.choices.last?.line, "Leave at 13:30 · rings as an alarm")
        XCTAssertEqual(R.named(choices: [5, 10].map { KotlinInt(int: $0) }, current: 10, name: "0")?.intValue, 0)
    }

    func testGoalTextsReachSwift() {
        // Walk-through week 5, A17: a goal's What done looks like and Why it matters are rows opening a sheet.
        let T = GoalTextRules.shared
        XCTAssertEqual(T.targetSheet.addLabel, "Save")
        XCTAssertEqual(T.whySheet.title, "Why it matters")
        XCTAssertFalse(T.canSave(typed: " More energy ", saved: "More energy", max: T.MAX_WHY))
        XCTAssertTrue(T.canSave(typed: "", saved: "More energy", max: T.MAX_WHY))
        XCTAssertEqual(T.preview(words: "More energy\nand sleep"), "More energy…")
    }

    func testGoalNumberSheetsReachSwift() {
        // Walk-through week 5, A17: a number goal's Number to reach and Add to it are rows opening checked sheets.
        let N = GoalNumberRules.shared
        XCTAssertEqual(N.NUMBER_LABEL, "Number to reach")
        XCTAssertEqual(N.ADD_LABEL, "+ Add to it")
        XCTAssertTrue(N.numberOk(typed: "12 books"))
        XCTAssertFalse(N.numberOk(typed: "lots"))
        XCTAssertFalse(N.canAdd(typed: " "))
        XCTAssertEqual(N.addedLine(typed: " +200 ", changed: true), "Added +200")
    }

    func testGoalAppLinkSheetReachesSwift() {
        // Walk-through week 5, A17: a booked habit's workout-app link is a row opening a checked sheet.
        let A = GoalAppLinkRules.shared
        XCTAssertEqual(A.LABEL, "Workout app")
        XCTAssertEqual(A.SAVE, "Save")
        XCTAssertEqual(A.shown(link: "https://www.hevy.com/"), "hevy.com")
        XCTAssertTrue(A.linkOk(typed: "hevy.com"))
        XCTAssertFalse(A.linkOk(typed: "not a link"))
    }

    func testGoalLinkSheetReachesSwift() {
        // Walk-through week 5, A17: an open goal's + Link a task is a row opening a sheet of your open tasks.
        let L = GoalLinkRules.shared
        XCTAssertEqual(L.LABEL, "+ Link a task")
        XCTAssertEqual(L.sheet.addLabel, "Link")
        XCTAssertFalse(L.canLink(picked: nil, offered: []))
        XCTAssertEqual(L.emptyLine(query: " "), L.NO_TASKS)
    }

    func testGoalStepSheetsReachSwift() {
        // Walk-through week 5, A17: an open goal's + Add a milestone and + Add a step are rows opening sheets.
        let S = GoalStepRules.shared
        XCTAssertEqual(S.MILESTONE_LABEL, "+ Add a milestone")
        XCTAssertEqual(S.stepRow.label, "+ Add a step")
        XCTAssertFalse(S.canAddStep(typed: " "))
        XCTAssertEqual(S.cleaned(typed: "  Run   10k ", max: S.MAX_MILESTONE), "Run 10k")
    }

    func testEventDetailChoicesReachSwift() {
        // Walk-through week 5, A17: Whose is it? and Ring as an alarm are menus holding the Fold's sheets.
        let R = EventDetailChoiceRules.shared
        let whose = R.whoseSheet(names: ["Alex", "Sam"], current: "Sam", every: "Wed 16:55")
        XCTAssertEqual(whose.choices.map(\.label), ["Not set", "Alex", "Sam"])
        XCTAssertEqual(whose.choices.filter(\.lit).map(\.line), ["Every Wed 16:55 reads Sam"])
        XCTAssertEqual(whose.choices.first?.name, "")
        let alarm = R.alarmSheet(on: false)
        XCTAssertEqual(alarm.choices.map(\.label), ["On", "Off"])
        XCTAssertEqual(alarm.choices.filter(\.lit).map(\.line), [R.ALARM_OFF_LINE])
    }

    func testFastingChoicesReachSwift() {
        // Walk-through week 5, A17: Fasting's plan chip and Started and Goal tiles open menus of the Fold's sheets.
        let R = FastingChoiceRules.shared
        let plan = FastingRules.shared.DEFAULT_PLAN
        XCTAssertEqual(R.planRow(plan: plan).value, "16:8")
        XCTAssertEqual(R.planSheet(plan: plan).choices.filter(\.lit).map(\.label), ["16:8"])
        XCTAssertEqual(R.planNamed(plan: plan, name: "18:6")?.intValue, 2)
        XCTAssertNil(R.planNamed(plan: plan, name: "16:8"))
        // More options' Started earlier and Longer fast are menus too.
        XCTAssertEqual(R.earlierSheet(plan: plan).choices.map(\.label), ["30 min ago", "1 h ago", "2 h ago", "3 h ago"])
        XCTAssertEqual(R.earlierNamed(name: "120")?.intValue, 120)
        let until = [FastUntilChoice(label: "Until Sat 18:00", untilMs: 40 * 3_600_000)]
        XCTAssertEqual(R.longerSheet(until: until, nowMs: 0).note, FastingScreenRules.shared.GP_NOTE)
        XCTAssertEqual(R.longerHours(until: until, name: "h:48")?.intValue, 48)
        XCTAssertEqual(R.longerUntilMs(until: until, name: "u:0")?.int64Value, 40 * 3_600_000)
        XCTAssertNil(R.longerHours(until: until, name: "u:0"))
    }

    func testGoalSettingChoicesReachSwift() {
        // Walk-through week 5, A17: a goal's Horizon, Done by, Under and Counts a habit are menus of the Fold's sheets.
        let R = GoalSettingChoiceRules.shared
        XCTAssertEqual(R.HORIZON_HEAD, "Horizon")
        XCTAssertEqual(R.dueValue(dueDay: nil, today: 20_000), "No date")
        XCTAssertEqual(R.dueLine(day: 20_003, today: 20_000), "Due in 3 days")
        XCTAssertEqual(R.horizonLine(h: .someday, today: 20_000), R.SOMEDAY_LINE)
    }

    func testBriefLengthChoicesReachSwift() {
        // Walk-through week 5, A17: the brief's length is a row with a menu, not an open segmented row.
        let lengths = MorningBriefView.companion.EMPTY.lengths
        let row = BriefLengthChoiceRules.shared.row(lengths: lengths)
        XCTAssertEqual(row.title, "Length")
        XCTAssertEqual(row.value, "Standard")
        let sheet = BriefLengthChoiceRules.shared.sheet(lengths: lengths)
        XCTAssertEqual(sheet.choices.map { $0.label }, ["Short", "Standard", "Full"])
        XCTAssertEqual(sheet.choices.filter { $0.lit }.map { $0.name }, ["standard"])
        XCTAssertEqual(BriefLengthChoiceRules.shared.named(lengths: lengths, name: "full"), "full")
        XCTAssertNil(BriefLengthChoiceRules.shared.named(lengths: lengths, name: "standard"))
    }

    func testShutdownMoveChoicesReachSwift() {
        // Walk-through week 5, A17: Shut down's per-task Tomorrow · Skip · Someday is one Move menu on the row.
        XCTAssertEqual(ShutdownMoveChoiceRules.shared.MOVE, "Move")
        XCTAssertEqual(ShutdownMoveChoiceRules.shared.label(m: .tomorrow), "Tomorrow")
        XCTAssertEqual(ShutdownMoveChoiceRules.shared.label(m: .skip), "Skip")
        XCTAssertEqual(ShutdownMoveChoiceRules.shared.line(m: .someday), ShutdownMoveChoiceRules.shared.SOMEDAY_LINE)
        XCTAssertEqual(ShutdownMove.tomorrow.name, "TOMORROW")
    }

    func testTomorrowMoveChoicesReachSwift() {
        // Walk-through 2026-12-01 A19: the Tomorrow sheet's Today · Day after · Edit is one Move menu on the row.
        let sheet = TomorrowMoveChoiceRules.shared.sheet(title: "Gym before work")
        XCTAssertEqual(sheet.choices.map(\.label), ["Today", "Day after"])
        XCTAssertEqual(TomorrowMoveChoiceRules.shared.toToday(name: TaskMove.today.name)?.boolValue, true)
        XCTAssertEqual(TomorrowMoveChoiceRules.shared.toToday(name: TaskMove.dayAfter.name)?.boolValue, false)
        XCTAssertNil(TomorrowMoveChoiceRules.shared.toToday(name: "SOMEDAY"))
        XCTAssertEqual(TomorrowMoveChoiceRules.shared.spoken(title: "Gym"), "Move Gym. Opens Today or Day after")
    }

    func testFeelingChoicesReachSwift() {
        // Walk-through week 5, A17: Shut down's feeling is a row with a menu, not an open chip row.
        let none = FeelingChoiceRules.shared.row(picked: nil)
        XCTAssertEqual(none.title, "How are you feeling?")
        XCTAssertEqual(none.value, "Not said")
        let sheet = FeelingChoiceRules.shared.sheet(picked: .tired)
        XCTAssertEqual(sheet.choices.map { $0.label }, ["Good", "Tired", "Stretched"])
        XCTAssertEqual(sheet.choices.filter { $0.lit }.map { $0.name }, ["TIRED"])
        XCTAssertEqual(FeelingChoiceRules.shared.named(picked: .tired, name: "GOOD"), .good)
        XCTAssertNil(FeelingChoiceRules.shared.named(picked: .tired, name: "TIRED"))
    }

    func testWakeBufferChoicesReachSwift() {
        // Walk-through week 5, A17: Shut down's Time to get ready is a row with a menu, not an open chip row.
        let wake = WakeView.companion.EMPTY
        let row = WakeBufferChoiceRules.shared.row(v: wake)
        XCTAssertEqual(row.title, "Time to get ready")
        XCTAssertEqual(row.value, "1 h")
        let sheet = WakeBufferChoiceRules.shared.sheet(v: wake)
        XCTAssertEqual(sheet.choices.map { $0.label }, ["30 min", "45 min", "1 h", "1 h 15", "1 h 30", "2 h"])
        XCTAssertEqual(sheet.choices.filter { $0.lit }.map { $0.label }, ["1 h"])
        XCTAssertEqual(WakeBufferChoiceRules.shared.named(v: wake, name: "45")?.int32Value, 45)
        XCTAssertNil(WakeBufferChoiceRules.shared.named(v: wake, name: "60"))
    }

    func testSpendPlanRowReachesSwift() {
        // Walk-through week 5, A17: Spending plans' plan chips are a Showing menu of the plans.
        XCTAssertEqual(SpendPlanRules.shared.SHOWING, "Showing")
        XCTAssertEqual(SpendPlanRules.shared.PLAN_SHEET, "Which plan")
        let empty = SpendPlansView.companion.EMPTY
        XCTAssertNil(SpendPlanRules.shared.planRow(v: empty, chosen: nil))
        XCTAssertTrue(SpendPlanRules.shared.planSheet(v: empty, chosen: nil).choices.isEmpty)
        XCTAssertNil(SpendPlanRules.shared.planNamed(v: empty, name: "gone"))
    }

    func testArchivedAllFiltersReachSwift() {
        // Walk-through week 5, A17: All tidied mail's kind and sender chip rows are a Showing and a From menu.
        XCTAssertEqual(ArchivedAllRules.shared.SHOWING, "Showing")
        XCTAssertEqual(ArchivedAllRules.shared.FROM, "From")
        XCTAssertNil(ArchivedAllRules.shared.kindNamed(name: ArchivedAllRules.shared.EVERY))
        XCTAssertEqual(ArchivedAllRules.shared.kindNamed(name: "promos"), "promos")
        XCTAssertNil(ArchivedAllRules.shared.senderNamed(name: ArchivedAllRules.shared.EVERY))
        XCTAssertEqual(ArchivedAllRules.shared.kindLine(kind: "promos"), "Today's promos")
        XCTAssertEqual(ArchivedAllRules.shared.kindLine(kind: nil), "Every email tidied in the last 30 days, while Put back works")
        // Week 9, A12: the sheet's help is its title's ⓘ, a few lines, not a paragraph under the list.
        XCTAssertLessThanOrEqual(LifePageRules.shared.words(text: ArchivedAllRules.shared.INFO), LifePageRules.shared.INFO_MAX_WORDS)
    }

    func testRenewalBoardReachesSwift() {
        // Renewals keep their email, slice 2: the cards' tiles, tabs and words reach the Mac (only Strings cross).
        let today = CivilDate.shared.toEpochDay(year: 2026, month: 10, day: 29)
        let board = RenewalBoardRules.shared.board(v: RenewalsView.companion.EMPTY, today: today, tab: RenewalBoardRules.shared.tabAt(index: 0))
        XCTAssertEqual(board.tiles.map { $0.label }, ["Next 30 days", "To cancel", "A year"])
        XCTAssertEqual(board.tiles.map { $0.value }, ["0", "0", "—"])
        XCTAssertTrue(board.cards.isEmpty)
        XCTAssertNil(board.empty)
        XCTAssertEqual(board.footer, RenewalBoardRules.shared.FOOTER)
        // Walk-through week 7, A11: Coming up's "N more after the next 30 days" line crosses as an optional String.
        XCTAssertNil(board.more)
        XCTAssertEqual(RenewalBoardRules.shared.moreLine(hidden: 2), "2 more renewals after the next 30 days. Pick All under Showing to see them.")
        XCTAssertEqual((0..<Int(RenewalBoardRules.shared.tabCount)).map { RenewalBoardRules.shared.tabAt(index: Int32($0)).label }, ["Coming up", "All", "Done"])
        XCTAssertEqual(RenewalBoardRules.shared.costShort(pence: 2400, repeats: RenewalRules.shared.repeatAt(index: 4)), "£24/yr")
        XCTAssertEqual(RenewalBoardRules.shared.editKeyAt(index: 0).name, "DUE")
        // Walk-through week 5, A17: one line of numbers and a Showing menu, not a second tile set and pill bar.
        XCTAssertEqual(board.summary, "Nothing in the next 30 days")
        XCTAssertEqual(board.showRow.title, "Showing")
        XCTAssertEqual(board.showRow.value, "Coming up")
        let sheet = RenewalBoardRules.shared.showSheet(tab: board.tab)
        XCTAssertEqual(sheet.choices.map { $0.label }, ["Coming up", "All", "Done"])
        XCTAssertEqual(sheet.choices.map { $0.lit }, [true, false, false])
        XCTAssertEqual(RenewalBoardRules.shared.tabNamed(name: sheet.choices[2].name).map { Int($0.ordinal) }, 2)
    }

    func testCarReachesSwift() {
        // Car on autopilot, slice 1: the car's rows, the registration check and display reach the Mac (only Strings cross).
        let view = CarRules.shared.view(registration: "AB12CDE", items: [])
        XCTAssertEqual(view.rows.map { $0.presetId }, ["mot", "tax", "insurance", "service"])
        XCTAssertEqual(view.registration, "AB12 CDE")
        XCTAssertEqual(view.summary, "AB12 CDE · add the dates that apply")
        XCTAssertFalse(view.rows[0].tracked)
        XCTAssertEqual(view.rows[0].line, "Every year · reminders a month and a week before · you set the date")
        XCTAssertEqual(CarRules.shared.registrationError(text: "??"), "Type the registration, like AB12 CDE")
        XCTAssertNil(CarRules.shared.registrationError(text: "ab12 cde"))
        XCTAssertEqual(CarRules.shared.LABEL, "Car")
        // Two cars: the first car's id and the Undo line reach the Mac.
        XCTAssertEqual(CarRules.shared.ENTITY_ID, "car")
        XCTAssertEqual(CarRules.shared.removedLine(title: "the Golf"), "Removed the Golf · its dates stay on the radar")
        XCTAssertEqual(view.carId, "car")
        XCTAssertEqual(RenewalRules.shared.kindLabel(k: .carService), "Car service")
        // Slice 2: without the DVLA's answer there is no DVLA line and nothing to offer.
        XCTAssertNil(view.dvlaLine)
        XCTAssertNil(view.historyLine)
        XCTAssertNil(view.rows[0].dvlaOffer)
        XCTAssertEqual(CarCheckRules.shared.ENTITY_ID, "car_check")
    }

    func testMoneyDatesReachSwift() {
        // UK money deadlines: the five rows and their lines reach the Mac (only Strings and Bools cross).
        let view = MoneyDateRules.shared.view(items: [], today: 20738) // Mon 12 Oct 2026
        XCTAssertEqual(view.rows.map { $0.presetId }, ["self_assessment", "isa", "energy", "broadband", "pension"])
        XCTAssertEqual(view.summary, "Tax, ISA, contracts and pension · dates only")
        XCTAssertEqual(view.rows[0].line, "Every year · next Sun 31 Jan · reminders 4 weeks and a week before")
        XCTAssertTrue(view.rows[0].dateKnown)
        XCTAssertFalse(view.rows[2].dateKnown)
        XCTAssertFalse(view.rows[2].tracked)
        XCTAssertEqual(MoneyDateRules.shared.LABEL, "Money dates")
    }

    func testBillsReachSwift() {
        // Bills due: the pay link's words and the Pay button's name reach the Mac (only Strings and Bools cross).
        XCTAssertEqual(BillRules.shared.site(link: "https://www.octopus.energy/dashboard"), "octopus.energy")
        XCTAssertEqual(BillRules.shared.payLabel(link: "https://anglianwater.co.uk/account"), "Pay on anglianwater.co.uk ↗")
        XCTAssertEqual(NotifyRules.shared.actionName(a: NoticeAction.pay), "PAY") // MacNotifier.payAction
        XCTAssertTrue(NoticeAction.pay.shownOn(send: false))
        XCTAssertEqual(Int(BillRules.shared.REMIND_DAYS), 3)
    }

    func testRenewalDoneFromAskReachesSwift() {
        // "I've tested the smoke alarms" in Ask and Talk (home upkeep, slice 2): the radar card's words reach the Mac.
        let p = AskProposalRenewalDone(id: "r1", title: "Test the smoke and CO alarms", doneLabel: "Done", dueDay: 0, nextDay: KotlinLong(value: 31))
        let card = AskRules.shared.cardOf(p: p, today: 0)
        XCTAssertEqual(card.line, "Done · Test the smoke and CO alarms · next Sun 1 Feb")
        XCTAssertEqual(card.button, "Done")
        XCTAssertEqual(TalkRules.shared.phrase(p: card.proposal, today: 0, past: true), "marked Test the smoke and CO alarms done, next due Sunday 1 February")
    }

    func testAddWinFromAskReachesSwift() {
        // "Add a win: …" in Ask and Talk (work wins, slice 2): the card's words reach the Mac.
        let card = AskRules.shared.cardOf(p: AskProposalAddWin(text: "Closed the Henley deal"), today: 0)
        XCTAssertEqual(card.line, "Keep in this week's wins · “Closed the Henley deal”")
        XCTAssertEqual(card.button, "Keep")
        XCTAssertEqual(TalkRules.shared.phrase(p: card.proposal, today: 0, past: true), "kept Closed the Henley deal in this week's wins")
    }

    func testMoveEventFromAskReachesSwift() {
        // "Move the dentist to 4pm" in Ask and Talk (Edit your calendars, completeness slice 4): the card's words reach the Mac.
        let card = AskRules.shared.cardOf(p: AskProposalMoveEvent(eventId: "g1", title: "Dentist", day: 1, minute: 960, provider: "google"), today: 0)
        XCTAssertEqual(card.line, "Move “Dentist” to Tomorrow · 16:00 · Google")
        XCTAssertEqual(card.button, "Move")
        XCTAssertNil(TrustRules.shared.kindOf(p: card.proposal))
    }

    func testQueueDoneFromAskReachesSwift() {
        // "I've read the BBC one" in Ask and Talk (train-time queue, slice 3): the card's words reach the Mac.
        let card = AskRules.shared.cardOf(p: AskProposalQueueDone(id: "q1", title: "Why trains run late"), today: 0)
        XCTAssertEqual(card.line, "Done · “Why trains run late” · off the train queue")
        XCTAssertEqual(card.button, "Done")
        XCTAssertEqual(TalkRules.shared.phrase(p: card.proposal, today: 0, past: true), "marked Why trains run late done in the train queue")
    }

    func testStudyCardsFromAskReachSwift() {
        // "I've finished Pivot tables" / "plan it for tomorrow" in Ask and on the orb (Obi sees everything, slice 2).
        let tick = AskRules.shared.cardOf(p: AskProposalStudyTick(lessonId: "l1", title: "Pivot tables", course: "Data analytics"), today: 0)
        XCTAssertEqual(tick.line, "Tick off “Pivot tables” · Data analytics")
        XCTAssertEqual(tick.button, "Done")
        XCTAssertEqual(TalkRules.shared.phrase(p: tick.proposal, today: 0, past: true), "ticked off Pivot tables in your study plan")
        let plan = AskRules.shared.cardOf(p: AskProposalStudyPlan(lessonIds: ["l1"], what: "“Pivot tables”", course: "Data analytics", day: 1), today: 0)
        XCTAssertEqual(plan.line, "Plan “Pivot tables” for tomorrow · Data analytics")
        XCTAssertEqual(plan.button, "Plan")
        XCTAssertNil(TrustRules.shared.kindOf(p: plan.proposal))
    }

    func testAddFactFromAskReachesSwift() {
        // "Remember that my shoe size is 10" in Ask and Talk (What MEKA knows, slice 2): the card's words reach the Mac.
        let card = AskRules.shared.cardOf(p: AskProposalAddFact(label: "Shoe size", value: "10", factId: nil), today: 0)
        XCTAssertEqual(card.line, "Keep on What Navilife knows · Shoe size: 10")
        XCTAssertEqual(card.button, "Keep")
        XCTAssertEqual(TalkRules.shared.phrase(p: card.proposal, today: 0, past: true), "remembered Shoe size as 10")
        let update = AskRules.shared.cardOf(p: AskProposalAddFact(label: "GP", value: "Dr Shah", factId: "f1"), today: 0)
        XCTAssertEqual(update.button, "Update")
    }

    func testAddGoalFromAskReachesSwift() {
        // "Add a goal to run 5k by December" in Ask and Talk (Goals, properly, slice 8): the card's words reach the Mac.
        let today: Int64 = 20740 // Wed 14 Oct 2026
        let card = AskRules.shared.cardOf(p: AskProposalAddGoal(title: "Run 5k", horizon: .quarter, dueDay: KotlinLong(longLong: 20818)), today: today)
        XCTAssertEqual(card.line, "Add goal “Run 5k” · This quarter · by Thu 31 Dec")
        XCTAssertEqual(card.button, "Add")
        XCTAssertEqual(TalkRules.shared.phrase(p: card.proposal, today: today, past: true), "added the goal Run 5k, done by Thursday 31 December")
    }

    func testAddChecklistFromAskReachesSwift() {
        // "Add eggs to the party checklist" in Ask and Talk (Checklists slice 3b): the card's words reach the Mac.
        let card = AskRules.shared.cardOf(p: AskProposalAddChecklist(taskId: "t", title: "Party", items: ["eggs", "cake"]), today: 0)
        XCTAssertEqual(card.line, "Add to “Party” · eggs and cake")
        XCTAssertEqual(card.button, "Add")
        XCTAssertEqual(TalkRules.shared.phrase(p: card.proposal, today: 0, past: true), "added eggs and cake to the Party checklist")
    }

    func testAddErrandFromAskReachesSwift() {
        // "Add batteries to Tesco" in Ask and Talk (errands by location, slice 2b): the card's words reach the Mac.
        let card = AskRules.shared.cardOf(p: AskProposalAddErrand(place: "Tesco", things: ["milk", "batteries"]), today: 0)
        XCTAssertEqual(card.line, "Errand at Tesco · milk and batteries")
        XCTAssertEqual(card.button, "Add")
        XCTAssertEqual(TalkRules.shared.phrase(p: card.proposal, today: 0, past: true), "added milk and batteries to your errands at Tesco")
        XCTAssertEqual(SearchKind.errand.label, "Errands")
    }

    func testBookLeaveFromAskReachesSwift() {
        // "Book the 2nd of November off" in Ask and Talk (annual leave, slice 2b): the card's words reach the Mac.
        let card = AskRules.shared.cardOf(p: AskProposalBookLeave(title: "Annual leave", startDay: 20759, endDay: 20759, days: 1), today: 0)
        XCTAssertEqual(card.line, "Book annual leave · Mon 2 Nov · 1 day")
        XCTAssertEqual(card.button, "Book")
        XCTAssertEqual(TalkRules.shared.phrase(p: card.proposal, today: 0, past: true), "booked annual leave for Monday 2 November")
    }

    func testEarnedTrustReachesSwift() {
        // Earned trust: the offer after five yeses in a row and its two answers reach the Mac (only the kind's key, a
        // String, and a Bool cross back into the core).
        let rules = TrustRules.shared
        XCTAssertNil(rules.offer(k: TrustKind.addTask, s: TrustState(streak: rules.STREAK - 1, trusted: false, declined: false)))
        let offer = rules.offer(k: TrustKind.addTask, s: TrustState(streak: rules.STREAK, trusted: false, declined: false))
        XCTAssertEqual(offer?.kindKey, "add_task")
        XCTAssertEqual(offer?.yes, "Just do it")
        XCTAssertEqual(offer?.no, "Keep asking")
        XCTAssertNil(rules.kindOf(p: AskProposalTimer(minutes: 20)))
        XCTAssertEqual(rules.autoLine(doneLine: "Added “Milk”"), "Added “Milk” · done for you")
    }

    func testFamilyReachesSwift() {
        // Family sharing, slice 4: Settings → Family's rules reach the Mac (only Strings cross from the sheet).
        let rules = FamilyRules.shared
        XCTAssertEqual(rules.validName(raw: "  Jordan "), "Jordan")
        XCTAssertNil(rules.validName(raw: "meka"))
        XCTAssertEqual(rules.display(name: "jordan"), "Jordan")
        XCTAssertEqual(rules.state(server: "joined"), .joined)
        let link = rules.link(id: "fam1", name: "jordan", url: "https://meka.example/family#ab")
        XCTAssertEqual(link.name, "Jordan")
        XCTAssertTrue(link.shareText.hasSuffix("https://meka.example/family#ab"))
        XCTAssertEqual(link.note, rules.NOTE)
        // Walk-through 2026-12-01 A18: Family in the Life page shape on the Mac too.
        let page = FamilyPageRules.shared.page(v: nil, lead: SchoolLeadRules.shared.view(s: SchoolLead(dayTask: true, early: true, prepTask: true, dayBefore: true), autoOn: true))
        XCTAssertEqual(page.title, "Family")
        // Found and fixing, week 8, A12: no link on, so no "None joined / None waiting" tiles.
        XCTAssertEqual(page.tileCount, 0)
        XCTAssertEqual(page.cardCount, 2)
        XCTAssertEqual(page.addChoiceCount, 0)
        XCTAssertEqual(FamilyPageRules.shared.addNote(v: nil), "Checking…")
        // Found and fixing, week 9, A11 (g16 3): why the server couldn't be read is Shared with's own foot line, none while reading.
        XCTAssertTrue(FamilyPageRules.shared.PROBLEM_IN_CARD)
        XCTAssertNil(page.cardAt(index: 0).foot)
        XCTAssertNil(FamilyPageRules.shared.problemLine(v: nil))
        // Week 10 A3 (g18 4): + Add shows unless this device isn't connected; then "Connect this device" instead.
        XCTAssertTrue(FamilyPageRules.shared.showsAdd(v: nil))
        XCTAssertNil(FamilyPageRules.shared.connectAction(v: nil))
        XCTAssertEqual(FamilyPageRules.shared.leadOf(rowKey: FamilyPageRules.shared.leadKey(key: "leadEarly")), "leadEarly")
        // Found and fixing, week 9, A14 (g16 14): a switch that opens its choices ends with the chevron, on the Mac too.
        XCTAssertEqual(page.cardAt(index: 1).rowAt(index: 0).whenText, "On ›")
    }

    func testWorkWinsReachSwift() {
        // Work wins, slice 1: a typed line is tidied by the core's rules, a past week's win is dated its Friday, and the
        // review's empty section reaches the Mac (only a String crosses from the field).
        let rules = WinRules.shared
        XCTAssertEqual(rules.read(text: "  - shipped   the Q3 report "), "Shipped the Q3 report")
        XCTAssertNil(rules.read(text: "   "))
        let mon5 = CivilDate.shared.toEpochDay(year: 2026, month: 10, day: 5)
        XCTAssertEqual(rules.dayFor(weekStart: mon5, today: mon5 + 7), mon5 + 4)
        let empty = WinsView.companion.EMPTY
        XCTAssertEqual(empty.weekLine, rules.NONE_THIS_WEEK)
        XCTAssertEqual(empty.hint, rules.HINT_THIS_WEEK)
        XCTAssertFalse(empty.asking)
        XCTAssertEqual(NoticeSource.wins.defaultTier, NoticeTier.headsUp)
    }

    func testWinAddSheetReachesSwift() {
        // Walk-through week 5, A17: Review's "+ Add a win" row and its sheet come from the core; Add lights only for a
        // line a win keeps.
        let rules = WinRules.shared
        let empty = WinsView.companion.EMPTY
        XCTAssertEqual(empty.addRow.label, rules.ADD_ROW)
        XCTAssertEqual(empty.sheet.title, "A win this week")
        XCTAssertEqual(empty.sheet.spokenHint, rules.HINT_THIS_WEEK)
        XCTAssertFalse(rules.canAdd(text: "  "))
        XCTAssertTrue(rules.canAdd(text: "Led the planning session"))
    }

    func testWatchLinkSheetReachesSwift() {
        // Walk-through week 5, A17: Watch's "+ Link a watch" row and its code sheet come from the core; Link lights
        // once something is typed and not while the server checks.
        let rules = WatchLinkRules.shared
        XCTAssertEqual(rules.linkRow(linked: 0, problem: nil).label, rules.LINK_ROW)
        XCTAssertEqual(rules.linkRow(linked: 1, problem: nil).label, rules.LINK_ANOTHER_ROW)
        // Walk-through week 6, A13: no server, the row says so and doesn't open.
        XCTAssertEqual(rules.linkRow(linked: 0, problem: rules.NOT_CONNECTED).line, rules.LINK_WAITS)
        XCTAssertFalse(rules.canOpenLink(problem: rules.NOT_CONNECTED))
        XCTAssertNil(rules.pageProblem(problem: rules.NOT_CONNECTED))
        XCTAssertFalse(NotifyRules.shared.canSendTest(allowed: false, deviceOff: false))
        XCTAssertEqual(rules.linkSheet.spokenHint, rules.CODE_SPOKEN)
        XCTAssertEqual(rules.linkSheet.addLabel, rules.LINK)
        XCTAssertEqual(rules.typedCode(raw: "12-34 5678x"), "1234 5678")
        XCTAssertFalse(rules.canLink(typed: " ", busy: false))
        XCTAssertFalse(rules.canLink(typed: "1234 5678", busy: true))
        XCTAssertTrue(rules.canLink(typed: "1234 5678", busy: false))
    }

    func testBlockAddSheetReachesSwift() {
        // Walk-through week 5, A17: Spam protection's "+ Block a number" row and its sheet come from the core; Block
        // lights once something is typed and not while the number is checked; a refusal is said in the sheet.
        let rules = BlockedCallerRules.shared
        XCTAssertEqual(rules.addRow.label, rules.ADD_ROW)
        let sheet = rules.addSheet
        XCTAssertEqual(sheet.hint, rules.ADD_EXAMPLE)
        XCTAssertEqual(sheet.spokenHint, rules.ADD_SPOKEN)
        XCTAssertEqual(sheet.addLabel, rules.BLOCK_LABEL)
        XCTAssertFalse(rules.canAdd(typed: " ", busy: false, refused: false))
        XCTAssertFalse(rules.canAdd(typed: "07700 900123", busy: true, refused: false))
        XCTAssertTrue(rules.canAdd(typed: "07700 900123", busy: false, refused: false))
        // Walk-through week 7, A11: Block goes quiet under "That isn't a phone number" until the number changes.
        XCTAssertFalse(rules.canAdd(typed: "call me", busy: false, refused: true))
        XCTAssertEqual(rules.sheetProblem(refused: true), rules.NOT_A_NUMBER)
        XCTAssertNil(rules.sheetProblem(refused: false))
    }

    func testVaultAddSheetReachesSwift() {
        // Walk-through week 5, A17: the Vault's "+ Add a document" row and its sheet come from the core; Add lights
        // once something is typed and not while the line is read.
        let rules = DocumentRules.shared
        XCTAssertEqual(rules.addRow(kept: 0).label, rules.ADD_ROW)
        XCTAssertEqual(rules.addRow(kept: 2).label, rules.ADD_ANOTHER_ROW)
        let sheet = rules.addSheet(hint: rules.ADD_HINT)
        XCTAssertEqual(sheet.hint, rules.ADD_HINT)
        XCTAssertEqual(sheet.spokenHint, rules.ADD_SPOKEN)
        XCTAssertEqual(sheet.addLabel, rules.ADD)
        XCTAssertFalse(rules.canAdd(typed: " ", busy: false))
        XCTAssertFalse(rules.canAdd(typed: "Railcard 05/2027", busy: true))
        XCTAssertTrue(rules.canAdd(typed: "Railcard 05/2027", busy: false))
    }

    func testAnnualLeaveReachesSwift() {
        // Annual leave planner, slice 1: a typed stretch is read by the core's rules (leave already taken needs its
        // year), the words and the empty view reach the Mac (only Strings and Ints cross from the sheet).
        let rules = LeaveRules.shared
        let sat = CivilDate.shared.toEpochDay(year: 2026, month: 10, day: 10)
        let jan1 = CivilDate.shared.toEpochDay(year: 2026, month: 1, day: 1)
        let e = rules.read(text: "Spain 18 Dec – 4 Jan", today: sat, earliest: jan1)
        XCTAssertEqual(e?.title, "Spain")
        XCTAssertEqual(e?.startDay, CivilDate.shared.toEpochDay(year: 2026, month: 12, day: 18))
        XCTAssertEqual(rules.read(text: "27–30 Oct", today: sat, earliest: jan1)?.title, rules.TITLE)
        XCTAssertNil(rules.read(text: "whenever", today: sat, earliest: jan1))
        XCTAssertEqual(rules.daysWord(n: 1), "1 day")
        XCTAssertEqual(rules.allowanceLine(s: LeaveSettings(allowance: 27, yearStartMonth: 4)), "27 days a year · the leave year starts 1 Apr")
        let empty = LeaveView.companion.EMPTY
        XCTAssertEqual(empty.summary, rules.EMPTY_LINE)
        XCTAssertTrue(empty.holidays.isEmpty)
        XCTAssertEqual(empty.allowance, Int32(rules.DEFAULT_ALLOWANCE))
        // Slice 2: the nudge is a heads-up of its own, listed in Notifications; it targets the Leave pane.
        XCTAssertEqual(NoticeSource.leave.defaultTier, NoticeTier.headsUp)
        XCTAssertEqual(NotifyRules.shared.targetName(t: .leave), "LEAVE")
    }

    func testTrainQueueReachesSwift() {
        // Train-time queue, slice 1: a pasted link is found and tidied by the core's rules, podcasts are told from
        // articles, and the queue's view reaches the Mac (only Strings cross from the sheet).
        let rules = QueueRules.shared
        XCTAssertEqual(rules.link(text: "Read this: https://www.bbc.co.uk/news/uk-123."), "https://www.bbc.co.uk/news/uk-123")
        XCTAssertNil(rules.link(text: "no link here"))
        XCTAssertEqual(rules.host(url: "https://www.bbc.co.uk/news/uk-123"), "bbc.co.uk")
        XCTAssertEqual(rules.kind(url: "https://overcast.fm/+abc", title: "x"), .podcast)
        XCTAssertEqual(rules.countLine(articles: 2, podcasts: 1), "2 articles · 1 podcast")
        let empty = QueueView.companion.EMPTY
        XCTAssertEqual(empty.summary, rules.EMPTY_SUMMARY)
        XCTAssertTrue(empty.waiting.isEmpty)
        // Walk-through week 5, A17: "+ Add a link" opens a sheet whose Save waits for a link.
        XCTAssertEqual(rules.addRow.label, "+ Add a link")
        XCTAssertEqual(rules.addSheet.addLabel, "Save")
        XCTAssertFalse(rules.canAdd(text: "just words"))
        XCTAssertTrue(rules.canAdd(text: "https://www.bbc.co.uk/news/uk-123"))
    }

    func testAppointmentsReachSwift() {
        // Appointment nudges, slice 1: the core reads a typed line into what, how often and the last visit, and the
        // empty view (with its six common ones) reaches the Mac; only Strings cross from the sheet and the card.
        let rules = AppointmentRules.shared
        let today = CivilDate.shared.toEpochDay(year: 2026, month: 10, day: 11)
        let p = rules.parse(text: "Dentist every 6 months, last 12 Apr", today: today, nowMinute: 600)
        XCTAssertEqual(p?.title, "Dentist")
        XCTAssertEqual(p?.everyMonths?.intValue, 6)
        XCTAssertEqual(p?.lastDay?.int64Value, CivilDate.shared.toEpochDay(year: 2026, month: 4, day: 12))
        XCTAssertEqual(rules.intervalLabel(weeks: 6, months: 0), "Every 6 weeks")
        XCTAssertEqual(AppointmentView.companion.EMPTY.summary, rules.EMPTY_SUMMARY)
        XCTAssertEqual(AppointmentView.companion.EMPTY.suggestions.map(\.title), ["Dentist", "Hygienist", "Optician", "Haircut", "Car service", "GP check-up"])
        XCTAssertTrue(AppointmentView.companion.EMPTY.nudges.isEmpty)
        // Walk-through 2026-11-22 A15: the blank page says it once, with one button, no tiles or cards.
        let page = AppointmentsPageRules.shared
        XCTAssertTrue(page.blank(view: AppointmentView.companion.EMPTY))
        XCTAssertEqual(page.summary(view: AppointmentView.companion.EMPTY), page.EMPTY_SUMMARY)
        XCTAssertEqual(page.ADD_FIRST, "Add an appointment")
        XCTAssertEqual(page.firstChoice(view: AppointmentView.companion.EMPTY), page.ADD_COMMON)
    }

    func testAppointmentsInAskAndSearchReachSwift() {
        // Appointment nudges, slice 2a: Search has an Appointments group that opens the sheet; an empty list sends Ask nothing.
        XCTAssertEqual(SearchKind.appointment.label, "Appointments")
        XCTAssertTrue(AppointmentAskRules.shared.askLines(view: AppointmentView.companion.EMPTY).isEmpty)
    }

    func testAppointmentCallAndEmailReachSwift() {
        // Appointment nudges, slice 2b: Call to book's plan, the booking email and the heads-up's source reach the Mac.
        let rules = AppointmentRules.shared
        let today = CivilDate.shared.toEpochDay(year: 2026, month: 10, day: 11)
        let dentist = AppointmentItem(
            id: "d", title: "Dentist", everyWeeks: 0, everyMonths: 6,
            lastDay: KotlinLong(value: CivilDate.shared.toEpochDay(year: 2026, month: 5, day: 1)),
            bookedDay: nil, bookedMinute: nil, laterDay: nil, addedAtMs: 0
        )
        XCTAssertEqual(rules.callPlan(item: dentist, today: today, nowMinute: 600).line, "Call to book: Dentist · planned tomorrow at 12:30")
        XCTAssertTrue(rules.bookingEmail(item: dentist, today: today).hasPrefix("Subject: Booking a dental check-up"))
        XCTAssertEqual(rules.CALL_LABEL, "Call to book")
        XCTAssertEqual(rules.EMAIL_LABEL, "Copy email")
        XCTAssertEqual(NoticeSource.appointments.label, "Appointments due")
    }

    func testChecklistReachesSwift() async throws {
        // Checklists in tasks, slice 1: a pasted list becomes its items, ticks move them under Ticked, Untick all
        // returns what it unticked (only Strings cross from the detail).
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "checklist-\(UUID().uuidString).db", deviceKey: nil
        )
        XCTAssertEqual(ChecklistRules.shared.split(text: "eggs, milk\nbread"), ["eggs", "milk", "bread"])
        let id = try await core.addTask(title: "Weekly shop")
        let ids = try await core.addSteps(taskId: id, text: "eggs, milk\nbread")
        XCTAssertEqual(ids.count, 3)
        try await core.setStepDone(stepId: ids[1], done: true)
        let task = try XCTUnwrap(core.today.value.upNext)
        let view = core.checklistView(task: task)
        XCTAssertEqual(view.label, "Checklist")
        XCTAssertEqual(view.toTick.map(\.text), ["eggs", "bread"])
        XCTAssertEqual(view.ticked.map(\.text), ["milk"])
        XCTAssertEqual(view.line, "1 of 3 ticked")
        let unticked = try await core.untickAllSteps(taskId: id)
        XCTAssertEqual(unticked, [ids[1]])
        XCTAssertEqual(ChecklistRules.shared.untickedLine(count: 1), "Unticked 1 item")
    }

    func testChecklistReorderAndShopModeReachSwift() async throws {
        // Checklists in tasks, slice 2: a row dragged within its group, and Shop mode's view (only Strings cross).
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "shopmode-\(UUID().uuidString).db", deviceKey: nil
        )
        let id = try await core.addTask(title: "Weekly shop")
        let ids = try await core.addSteps(taskId: id, text: "eggs, milk, bread")
        try await core.moveStepInGroup(taskId: id, stepId: ids[2], toGroupIndex: 0)
        try await core.setStepDone(stepId: ids[0], done: true)
        let task = try XCTUnwrap(core.today.value.upNext)
        let shop = core.shopMode(task: task)
        XCTAssertEqual(shop.toGet.map(\.text), ["bread", "milk"])
        XCTAssertEqual(shop.done.map(\.text), ["eggs"])
        XCTAssertEqual(shop.line, "2 left · 1 ticked")
        XCTAssertEqual(shop.doneLabel, "Ticked")
        XCTAssertEqual(ShopModeRules.shared.line(left: 0, done: 2, doneWord: "got"), "All 2 got")
        XCTAssertTrue(ShopModeRules.shared.offer(itemCount: 1))
    }

    func testChecklistTemplatesReachSwift() async throws {
        // Checklists in tasks, slice 3a: Save as template, Start from template and Remove (only Strings cross in;
        // the removed template goes back to the core once, for Undo).
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "templates-\(UUID().uuidString).db", deviceKey: nil
        )
        let id = try await core.addTask(title: "Weekly shop")
        _ = try await core.addSteps(taskId: id, text: "eggs, milk, bread")
        let task = try XCTUnwrap(core.today.value.upNext)
        XCTAssertEqual(core.templateName(task: task), "Weekly shop")
        let saved = try await core.saveChecklistTemplate(taskId: id, name: "Weekly shop")
        XCTAssertEqual(saved.line, "Saved “Weekly shop” as a template")
        XCTAssertFalse(saved.replaced)
        let view = try await core.checklistTemplates()
        XCTAssertEqual(view.saved.map(\.name), ["Weekly shop"])
        XCTAssertFalse(view.starters.contains { $0.name == "Weekly shop" })

        let next = try await core.addTask(title: "Shop Saturday")
        let tid = try XCTUnwrap(view.saved.first?.id)
        let applied = try await core.startFromTemplate(taskId: next, templateId: tid)
        XCTAssertEqual(applied.line, "Added 3 items from “Weekly shop”")
        XCTAssertEqual(applied.stepIds.count, 3)

        let removed = try await core.removeChecklistTemplate(id: tid)
        XCTAssertEqual(removed?.name, "Weekly shop")
        let empty = try await core.checklistTemplates()
        XCTAssertTrue(empty.saved.isEmpty)
        XCTAssertEqual(ChecklistTemplateRules.shared.removedLine(name: "Weekly shop"), "Removed the “Weekly shop” template")
    }

    func testErrandsReachSwift() {
        // Errands by location, slice 1: a typed line is read by the core's rules into a place and its things, and the
        // empty view reaches the Mac (only Strings cross from the sheet).
        let rules = ErrandRules.shared
        let p = rules.parse(text: "when I'm near Tesco: milk, batteries")
        XCTAssertEqual(p?.place, "Tesco")
        XCTAssertEqual(p?.things, ["milk", "batteries"])
        XCTAssertNil(rules.parse(text: "milk, batteries"))
        XCTAssertEqual(rules.joined(things: ["milk", "batteries"]), "milk and batteries")
        XCTAssertEqual(ErrandView.companion.EMPTY.summary, rules.EMPTY_SUMMARY)
        XCTAssertTrue(ErrandView.companion.EMPTY.places.isEmpty)
        // Walk-through 2026-11-22 A15: the blank page says it once, with one button, no tiles or cards.
        let errandsPage = ErrandsPageRules.shared
        XCTAssertTrue(errandsPage.blank(view: ErrandView.companion.EMPTY))
        XCTAssertEqual(errandsPage.ADD_FIRST, "Add an errand")
        XCTAssertEqual(errandsPage.page(view: ErrandView.companion.EMPTY, near: nil).tileCount, 0)
        // Week 7 A15: no Done lately card while nothing was ticked off lately.
        XCTAssertFalse(errandsPage.showsDone(view: ErrandView.companion.EMPTY))
        // Week 7 A7: the last add's line goes once its errand no longer waits; a refused add keeps its line.
        XCTAssertNil(errandsPage.saidLine(view: ErrandView.companion.EMPTY, line: "At Butcher: lamb chops", ids: ["x"], refused: false))
        XCTAssertEqual(errandsPage.saidLine(view: ErrandView.companion.EMPTY, line: "Add a place first", ids: [], refused: true), "Add a place first")
    }

    func testFactsPageReachesSwift() {
        // What MEKA knows (facts page, slice 1): a typed fact is read by the core's rules and grouped, secrets and card,
        // bank or ID numbers are turned away, and only the facts that bear on a question go with it.
        let rules = FactRules.shared
        let reg = rules.read(text: "my car reg is AB12 CDE")
        XCTAssertEqual(reg?.label, "Car reg")
        XCTAssertEqual(reg?.value, "AB12 CDE")
        XCTAssertEqual(rules.groupOf(label: "Car reg"), FactGroup.car)
        XCTAssertNil(rules.refusal(text: "GP: Dr Patel, 01632 123456"))
        XCTAssertEqual(rules.refusal(text: "Wifi password: BlueFox77"), rules.REFUSED_SECRET)
        XCTAssertEqual(rules.refusal(text: "Bank card: 4111 1111 1111 1111"), rules.REFUSED_BANK)
        XCTAssertEqual(rules.refusal(text: "Passport: 123456789"), rules.REFUSED_ID)
        // Walk-through 2026-11-22 A15: the blank page says it once, with one button, no tiles or cards.
        let factsPage = FactsPageRules.shared
        XCTAssertTrue(factsPage.blank(view: FactsView.companion.EMPTY))
        XCTAssertEqual(factsPage.ADD_FIRST, "Add a fact")
        XCTAssertEqual(factsPage.page(view: FactsView.companion.EMPTY).tileCount, 0)
        let fact = LifeFact(id: "f1", label: "Car reg", value: "AB12 CDE", group: .car, aiOff: false, addedAtMs: 0)
        XCTAssertEqual(FactAskRules.shared.askLines(facts: [fact], question: "what's the car's reg?"),
                       ["Facts · 1 kept · all below", "Fact · Car · Car reg: AB12 CDE"])
        let view = rules.view(facts: [fact])
        XCTAssertEqual(view.summary, "1 fact · Obi can use it")
        // Week 7 A15: the tiles say the numbers, so no line under the header repeats them.
        XCTAssertNil(factsPage.headerLine(view: view))
        // Week 8, A15: the help is all behind the ⓘ; an open fact's Copy is its one gold thing.
        XCTAssertTrue(factsPage.INFO.contains("only when a question needs it"))
        XCTAssertTrue(FactsGold.shared.COPY_IS_GOLD)
        XCTAssertFalse(FactsGold.shared.CLOSE_IS_GOLD || FactsGold.shared.WARNING_IS_GOLD || FactsGold.shared.KEPT_IS_GOLD)
        XCTAssertEqual(view.groups.map(\.label), ["Car"])
        XCTAssertEqual(view.groups.first?.rows.first?.aiButton, rules.KEEP_BUTTON)
        XCTAssertEqual(FactsView.companion.EMPTY.summary, rules.EMPTY_SUMMARY)
        // Slice 3: Copy puts the fact alone on the pasteboard and says what was copied.
        if let row = view.groups.first?.rows.first {
            XCTAssertEqual(row.copyText, "AB12 CDE")
            XCTAssertEqual(row.copySpoken, "Copy Car reg")
            XCTAssertEqual(rules.copiedLine(row: row), "Copied Car reg · AB12 CDE")
        } else {
            XCTFail("the Car group has its row")
        }
        XCTAssertEqual(rules.COPY_BUTTON, "Copy")
    }

    func testEmergencyCardReachesSwift() {
        // Emergency card, slice 1: a typed line is read by the core's rules, secrets and numbers are turned away, and the
        // card's parts reach the Mac (only Strings cross from the sheet).
        let rules = EmergencyRules.shared
        let gp = rules.read(text: "GP: Dr Patel, 01632 123456")
        XCTAssertEqual(gp?.title, "GP")
        XCTAssertEqual(gp?.detail, "Dr Patel, 01632 123456")
        XCTAssertNil(rules.refusal(section: .call, text: "GP: Dr Patel, 01632 123456"))
        XCTAssertEqual(rules.refusal(section: .accounts, text: "Bank PIN: 4821"), rules.REFUSED_SECRET)
        XCTAssertEqual(rules.refusal(section: .documents, text: "Passport: 123456789"), rules.REFUSED_NUMBER)
        XCTAssertEqual(rules.phone(detail: "Dr Patel, 01632 123456"), "01632123456")
        let empty = EmergencyView.companion.EMPTY
        XCTAssertEqual(empty.groups.map(\.label), ["Who to call", "Where things are", "Key accounts"])
        XCTAssertEqual(empty.groups.map(\.section), ["call", "documents", "accounts"])
        XCTAssertEqual(empty.summary, rules.EMPTY_SUMMARY)
        // Week 8, A15: the help is all behind the ⓘ; + Add is the page's one gold thing.
        XCTAssertTrue(EmergencyPageRules.shared.INFO.contains("can't change it"))
        XCTAssertTrue(EmergencyGold.shared.ADD_IS_GOLD)
        XCTAssertFalse(EmergencyGold.shared.CLOSE_IS_GOLD || EmergencyGold.shared.CHOICE_IS_GOLD || EmergencyGold.shared.WARNING_IS_GOLD)
    }

    func testMealPlanReachesSwift() {
        // Meal plan → shopping, slice 1: a favourite typed once is read by the core's rules, and the week's lines reach
        // the Mac (only Strings and an Int64 cross from the sheet).
        let rules = MealRules.shared
        let chilli = rules.read(text: "Chilli: mince, kidney beans, rice")
        XCTAssertEqual(chilli?.title, "Chilli")
        XCTAssertEqual(chilli?.ingredients, ["mince", "kidney beans", "rice"])
        XCTAssertNil(rules.read(text: "  "))
        let sat = CivilDate.shared.toEpochDay(year: 2026, month: 10, day: 10)
        XCTAssertEqual(rules.dayLabel(day: sat, today: sat), "Tonight")
        XCTAssertEqual(rules.dayLabel(day: sat + 2, today: sat), "Mon 12 Oct")
        XCTAssertEqual(rules.shoppedLine(added: 5, already: 1), "Added 5 to shopping · 1 was already on it")
        XCTAssertEqual(rules.plannedLine(day: sat, today: sat, title: "Chilli"), "Chilli for tonight")
        XCTAssertEqual(MealPlanView.companion.EMPTY.summary, rules.NO_FAVOURITES)
        // Walk-through 2026-11-22 A15: a blank Dinners page says it once, with no tiles or cards under its button.
        XCTAssertTrue(MealsPageRules.shared.blank(view: MealPlanView.companion.EMPTY))
        XCTAssertFalse(MealsPageRules.shared.showsTiles(view: MealPlanView.companion.EMPTY))
        XCTAssertEqual(MealsPageRules.shared.page(view: MealPlanView.companion.EMPTY).tileCount, 0)
        XCTAssertEqual(MealsPageRules.shared.ADD_FIRST, "Add a favourite dinner")
        // Week 8, A15: the help is all behind the ⓘ; + Add leads the page, Add to shopping its own sheet.
        XCTAssertTrue(MealsPageRules.shared.INFO.contains("can add favourites"))
        XCTAssertTrue(MealsGold.shared.ADD_IS_GOLD && MealsGold.shared.SHOP_IS_GOLD)
        // The same for Annual leave: + Add leads the page, Book a school holiday.
        XCTAssertTrue(LeavePageRules.shared.INFO.contains("no work band"))
        XCTAssertTrue(LeaveGold.shared.ADD_IS_GOLD && LeaveGold.shared.BOOK_IS_GOLD)
        // Week 9, A8: + Add's sheet has its own Add, live once something is typed; no holiday to book reads as a sentence.
        XCTAssertTrue(LeaveGold.shared.SHEET_ADD_IS_GOLD)
        XCTAssertEqual(LeavePageRules.shared.ADD_BUTTON, "Add")
        XCTAssertTrue(LeavePageRules.shared.canAdd(typed: "Mon 16 Nov"))
        XCTAssertFalse(LeavePageRules.shared.canAdd(typed: " "))
        XCTAssertEqual(LeavePageRules.shared.ALL_COVERED, "holidays covered")
        XCTAssertFalse(LeaveGold.shared.CLOSE_IS_GOLD || LeaveGold.shared.STEPPER_IS_GOLD || LeaveGold.shared.WARNING_IS_GOLD)
        XCTAssertFalse(MealsGold.shared.CLOSE_IS_GOLD || MealsGold.shared.CHOICE_IS_GOLD || MealsGold.shared.UNDO_IS_GOLD || MealsGold.shared.WARNING_IS_GOLD)
        XCTAssertNil(MealPlanView.companion.EMPTY.shoppingLabel)
        // Week 10, A11 (g24 6): the count to add is the tile's alone; the row and the sheet's button don't say it again.
        XCTAssertTrue(MealsPageRules.shared.COUNT_SAID_ONCE)
        XCTAssertEqual(MealsPageRules.shared.SHOP_ROW, "Add to shopping")
        XCTAssertNil(MealsPageRules.shared.shopButton(view: MealPlanView.companion.EMPTY))
        // Walk-through 2026-11-22 A6: a favourite's Remove says what went, with Undo for a few seconds.
        XCTAssertEqual(rules.removedLine(title: "Chilli"), "Removed Chilli")
        XCTAssertGreaterThan(rules.UNDO_MS, 0)
    }

    func testDateNightReachesSwift() {
        // Date night, slice 1: the sheet's chips and lines come from the core's rules (only Ints, an Int64 and a Bool
        // cross from the sheet).
        let rules = DateNightRules.shared
        let sat = CivilDate.shared.toEpochDay(year: 2026, month: 10, day: 10)
        let fri = rules.firstNight(weekday: 5, today: sat, nextWeek: false)
        XCTAssertEqual(fri, CivilDate.shared.toEpochDay(year: 2026, month: 10, day: 16))
        XCTAssertEqual(rules.WEEKDAY_CHOICES.count, 7)
        XCTAssertEqual(rules.START_CHOICES.map { $0.int32Value }.first, 18 * 60)
        XCTAssertEqual(LocalClock.companion.formatMinute(m: 19 * 60), "19:00")
        let setting = DateNightSetting(weekday: 5, startMin: 19 * 60, anchorDay: fri, skipped: [], booked: [])
        let v = rules.view(s: setting, today: sat, minuteOfDay: 10 * 60)
        XCTAssertEqual(v.summary, "Every other Friday from 19:00 · next Fri 16 Oct")
        XCTAssertEqual(v.nights.first?.day, fri)
        XCTAssertEqual(v.starts.map(\.chosen), [true, false])
        XCTAssertEqual(rules.todayLine(s: setting, today: fri, minuteOfDay: 13 * 60)?.text, "Date night tonight from 19:00")
        XCTAssertEqual(rules.skipLine(day: fri, today: sat, skip: true), "Skipped Fri 16 Oct · the evening is free to plan")
        XCTAssertEqual(DateNightView.companion.EMPTY.summary, rules.OFF_LINE)
        // Walk-through 2026-11-22 A15: off says it once, with one button, no tiles or cards.
        let page = DateNightPageRules.shared
        XCTAssertTrue(page.blank(view: DateNightView.companion.EMPTY))
        XCTAssertEqual(page.ADD_FIRST, "Pick the evening")
        XCTAssertEqual(page.page(view: DateNightView.companion.EMPTY, today: sat).tileCount, 0)
        XCTAssertFalse(page.blank(view: v))
        // Week 8, A15: Booked leads a night until it's booked; the evening's picks and Turn off are in ink.
        XCTAssertTrue(try DateNightGold.shared.bookIsGold(r: XCTUnwrap(v.nights.first)))
        // Week 9, A2: the button says what a tap does, the line says the night isn't booked yet.
        XCTAssertEqual(try page.bookLabel(r: XCTUnwrap(v.nights.first)), "Mark as booked")
        XCTAssertEqual(try page.sheetLine(r: XCTUnwrap(v.nights.first)), "19:00 · kept clear · not booked yet")
        XCTAssertFalse(DateNightGold.shared.CHOICE_IS_GOLD || DateNightGold.shared.OFF_IS_GOLD || DateNightGold.shared.CLOSE_IS_GOLD)
    }

    /// Week 10 A11 (g22 1): the Mac's Life admin page says a skip once, with Undo, from the shared rules.
    func testLifeAdminSkipSaidOnceReachesSwift() {
        let rules = LifeAdminPageRules.shared
        XCTAssertEqual(rules.saidLine(skip: true), "Skipped this week's hour")
        XCTAssertTrue(rules.undoShown(said: rules.SKIPPED_SAID))
        XCTAssertFalse(rules.undoShown(said: rules.KEPT_SAID))
        XCTAssertFalse(rules.SHEET_SHOWS_SAID)
    }

    func testLifeAdminReachesSwift() {
        // Life admin hour, slice 1: the sheet's chips, lines and jobs come from the core's rules (only Ints and a Bool
        // cross from the sheet).
        let rules = LifeAdminRules.shared
        XCTAssertEqual(rules.WEEKDAY_CHOICES.count, 7)
        XCTAssertEqual(rules.START_CHOICES.map { $0.int32Value }.first, 9 * 60)
        XCTAssertTrue(rules.isAdmin(title: "Call the GP"))
        XCTAssertFalse(rules.isAdmin(title: "Gym"))
        let empty = LifeAdminView.companion.EMPTY
        XCTAssertEqual(empty.summary, rules.OFF_LINE)
        XCTAssertFalse(empty.on)
        XCTAssertEqual(empty.weekday, 6)
        XCTAssertEqual(NoticeSource.lifeAdmin.label, "Life admin hour")
        let job = LifeAdminJob(id: "task:a", kind: .task, title: "Call the GP", line: nil, spoken: "Call the GP", overdue: false, dueDay: nil, beforeHour: false)
        XCTAssertEqual(job.kind, LifeAdminJobKind.task)
        // Week 7 A9: an overdue job's row says Overdue on the right, in brass, and its line says since when.
        let late = LifeAdminJob(id: "task:b", kind: .task, title: "Fill in the form", line: "overdue since Mon 19 Oct", spoken: "Fill in the form", overdue: true, dueDay: nil, beforeHour: false)
        let row = LifeAdminPageRules.shared.jobRow(j: late)
        XCTAssertEqual(row.whenText, LifeAdminPageRules.shared.OVERDUE)
        XCTAssertTrue(row.lit)
        XCTAssertFalse(row.line.lowercased().contains("overdue"))
    }

    func testAutonomyReachesSwift() {
        // What MEKA may do (policy engine UI, slice 1): the sheet's rows and lines come from the core's rules (only a
        // Bool or a kind's key crosses from the sheet).
        let rules = AutonomyRules.shared
        let empty = AutonomyView.companion.EMPTY
        XCTAssertFalse(empty.paused)
        XCTAssertEqual(empty.summary, rules.NONE_LINE)
        XCTAssertEqual(empty.pauseButton, rules.PAUSE)
        XCTAssertEqual(empty.sections.map(\.label), [rules.LISTS_LABEL, rules.LOCKED_LABEL])
        XCTAssertEqual(empty.sections[0].rows.map(\.key), ["add_task", "tick_off", "shopping", "win"])
        XCTAssertTrue(empty.sections[1].rows.allSatisfy { $0.locked && $0.action == nil })
        let trusted = rules.trustRow(k: TrustKind.addTask, s: TrustState(streak: TrustRules.shared.STREAK, trusted: true, declined: false), paused: false)
        XCTAssertEqual(trusted.action, rules.ASK_FIRST)
        XCTAssertTrue(trusted.onItsOwn)
        // "What Navilife may do" completeness: Today's paused line, nil while not paused.
        XCTAssertNil(empty.todayLine)
        XCTAssertEqual(AutonomyAskRules.shared.request(q: "pause Navilife"), AutonomyAsk.pause)
    }

    func testApprovalsReachSwift() async throws {
        // The approvals inbox (slice 1): the flow starts empty, an answer to a request that isn't there is refused with
        // the core's line, and the Mac's Touch ID lines come from the core's rules.
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "approvals-\(UUID().uuidString).db", deviceKey: nil
        )
        XCTAssertTrue(core.approvals.value.isEmpty)
        let answer = try await core.declineApproval(approvalId: "nope")
        XCTAssertFalse(answer.done)
        XCTAssertEqual(answer.line, ApprovalRefusal.gone.line)
        // Trading approvals, slice 2: what to sign comes first (refused here, so no Touch ID is asked), and a yes
        // without the approval key's signature is refused.
        let prep = try await core.prepareApproval(approvalId: "nope")
        XCTAssertEqual(prep.refusal, ApprovalRefusal.gone.line)
        XCTAssertNil(prep.message)
        let refused = try await core.approve(
            approvalId: "nope", decisionKey: prep.decisionKey, decidedAtMs: prep.decidedAtMs,
            publicKeyBase64: "", signatureBase64: "", keyLabel: "Mac"
        )
        XCTAssertFalse(refused.done)
        let registered = try await core.registerApprovalKey(publicKeyBase64: "MFkw-test", label: "Mac")
        XCTAssertTrue(registered.boolValue)
        XCTAssertEqual(ApprovalRules.shared.KEY_RENEWED_MAC, "Touch ID changed on this Mac · approval key renewed · approve again")
        XCTAssertEqual(ApprovalRules.shared.LOCK_MAC, "Approving needs Touch ID")
    }

    func testApprovalNoticesReachSwift() async throws {
        // Approvals inbox, slice 2: both of a request's notices post in one place (so the Critical one replaces the
        // first), the governor's result says what to take down, and the Notifications sheet doesn't list approvals.
        XCTAssertEqual(ApprovalRules.shared.noticeSlot(key: "approval:ab12:ending"), "approval:ab12")
        let labels = (0..<Int(NotifyRules.shared.sourceCount)).map {
            NotifyRules.shared.sourceLabel(s: NotifyRules.shared.sourceAt(index: Int32($0)))
        }
        XCTAssertFalse(labels.contains("Approvals (trades, payments, documents)"))
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "approval-notices-\(UUID().uuidString).db", deviceKey: nil
        )
        let result = try await core.governNotifications(state: nil, device: .all)
        let withdraw: [String] = result.withdraw
        XCTAssertTrue(withdraw.isEmpty)
    }

    func testHandleThisReachesSwift() async throws {
        // "Handle this", slice 1: Services hands the core a String; without a connection it says so and keeps nothing,
        // and a bare link never goes anywhere.
        let rules = HandleThisRules.shared
        XCTAssertFalse(rules.worthAsking(text: "https://example.com/article", subject: nil))
        XCTAssertTrue(rules.worthAsking(text: "Please return the reply slip by Friday.", subject: nil))
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "handle-this-\(UUID().uuidString).db", deviceKey: nil
        )
        let outcome = try await core.handleThis(text: "Please return the reply slip by Friday.", subject: nil)
        guard case .unavailable(let u) = onEnum(of: outcome) else { return XCTFail("expected Unavailable") }
        XCTAssertEqual(u.line, AskRules.shared.NOT_CONNECTED_LINE)
        let link = try await core.handleThis(text: "https://example.com/article", subject: nil)
        guard case .unavailable(let l) = onEnum(of: link) else { return XCTFail("expected Unavailable") }
        XCTAssertEqual(l.line, rules.NOTHING_LINE)
        // Slice 2: a renewal card's line under it comes from the core (Swift shows `card.detail` as it is).
        let details = RenewalDetails(kind: .insurance, repeat: .yearly, costPence: KotlinLong(value: 41_200))
        XCTAssertEqual(MessageRequestRules.shared.renewalDetailLine(r: details, day: nil), "Insurance · every year · £412")
        // Slice 3: a reply's draft is checked in the core; Swift only shows `card.draft` and copies `done.copyText`.
        XCTAssertEqual(rules.cleanReply(s: "Yes, Theo will be there."), "Yes, Theo will be there.")
        XCTAssertNil(rules.cleanReply(s: "Pay at www.example.com"))
        XCTAssertEqual(rules.COPY_REPLY, "Copy reply")
        // What MEKA knows, slice 4: a shared form answered from the facts page in the core, with no connection at all.
        _ = try await core.addFact(text: "Car reg: AB12 CDE")
        let answers = try await core.formAnswers(text: "Vehicle registration: ____\nSignature: ____", subject: nil)
        XCTAssertEqual(answers.answers.map(\.field), ["Vehicle registration"])
        XCTAssertEqual(answers.answers.first?.copyText, "AB12 CDE")
        XCTAssertEqual(answers.copyAllText, "Vehicle registration: AB12 CDE")
        if let a = answers.answers.first { XCTAssertEqual(FormFillRules.shared.copiedLine(answer: a), "Copied Car reg · AB12 CDE") }
        XCTAssertTrue(FormFillRules.shared.EMPTY.answers.isEmpty)
    }

    func testProtectedTimeReachesSwift() {
        // Protected time, slice 1: the sheet's chips and lines come from the core's rules (only two Bools and an Int
        // cross from the sheet).
        let rules = ProtectedRules.shared
        let fromChoices: [Int32] = rules.FROM_CHOICES.map { $0.int32Value }
        let expectedFrom: [Int32] = [1080, 1110, 1140, 1170, 1200] // 18:00, 18:30, 19:00, 19:30, 20:00
        XCTAssertEqual(fromChoices, expectedFrom)
        XCTAssertEqual(ProtectedView.companion.EMPTY.summary, rules.OFF_LINE)
        XCTAssertNil(ProtectedView.companion.EMPTY.todayLine)
        let setting = ProtectedSetting(evenings: true, fromMin: 19 * 60, weekends: true, holdMail: true, openDay: nil)
        XCTAssertTrue(setting.on)
        // Slice 3: work mail waits until morning; the sheet's row and the card's line come from the core.
        XCTAssertTrue(setting.holdMail)
        XCTAssertTrue(ProtectedView.companion.EMPTY.holdMail)
        XCTAssertNil(ProtectedView.companion.EMPTY.mailLine)
        XCTAssertEqual(ProtectedMailRules.shared.LABEL, "Work mail")
        XCTAssertEqual(ProtectedMailRules.shared.MORNING_MIN, 7 * 60)
        XCTAssertEqual(rules.summary(s: setting), "Evenings from 19:00, weekends and bank holidays · nothing is planned into them")
        XCTAssertEqual(rules.summary(s: nil), rules.OFF_LINE)
        // Slice 4: "not protected tonight" — the sheet's button comes from the view.
        XCTAssertNil(ProtectedView.companion.EMPTY.openAction)
        XCTAssertFalse(ProtectedView.companion.EMPTY.openToday)
        XCTAssertNil(setting.openDay)
        // Slice 5: the brief's and the week ahead's lines are plain optional Strings on their views.
        XCTAssertNil(MorningBriefView.companion.EMPTY.protectedLine)
        XCTAssertNil(WeekAheadView.companion.EMPTY.protectedLine)
        // Week 8, A15: the help is behind the ⓘ, and only protecting tonight again is gold.
        let page = ProtectedPageRules.shared
        let off = ProtectedView.companion.EMPTY
        XCTAssertTrue(page.info(v: off).hasPrefix(rules.NOTE))
        XCTAssertTrue(page.info(v: off).hasSuffix(page.MAIL_LATER))
        XCTAssertNil(page.action(v: off))
        XCTAssertFalse(page.actionIsGold(v: off))
    }

    func testReflectAnswersReachSwift() {
        // Walk-through 2026-12-01 A19: the reflection's questions are rows opening sheets; an idea goes in as a line.
        let rules = ReflectAnswerRules.shared
        XCTAssertEqual(rules.row(prompt: "What went well?", text: "", ideas: 4).value, "Not written · 4 ideas")
        XCTAssertEqual(rules.value(text: "Ran the retro\nThree runs", ideas: 0), "2 lines")
        XCTAssertEqual(rules.sheet(prompt: "What to drop?").addLabel, rules.DONE)
        let typed = ReflectionRules.shared.withHint(field: "", hint: "Three runs")
        XCTAssertTrue(rules.added(text: typed, idea: "Three runs"))
        XCTAssertEqual(rules.ideaLabel(text: typed, idea: "Three runs"), "✓ Three runs")
        XCTAssertTrue(rules.canDone(typed: ""))
    }

    func testStudyLessonChoicesReachSwift() {
        // Walk-through 2026-12-01 A19: a lesson's Plan for menu and the selection bar's are the core's sheets; a pick
        // sends back only the choice's name (an epoch day, pick, none or several).
        let rules = StudyLessonChoiceRules.shared
        let today: Int64 = 20_000
        let sheet = rules.planSheet(title: "Pivot tables", plannedDay: KotlinLong(value: today + 1), today: today)
        XCTAssertEqual(sheet.choices.first(where: { $0.lit })?.name, String(today + 1))
        XCTAssertEqual(sheet.choices.last?.name, rules.SELECT_KEY)
        XCTAssertEqual(rules.planRow(plannedDay: nil, today: today).value, "Not planned")
        XCTAssertEqual(rules.selectRow(n: 0).value, "Pick lessons first")
        XCTAssertEqual(rules.selectSheet(n: 2, today: today).title, "Plan 2 lessons for")
    }

    func testStudyPlanChoicesReachSwift() {
        // Walk-through week 5, A17: Study's plan choices are menus built from the core's sheets; a pick sends back only its
        // chip's key, read by the core to a day or minutes, and When you can study's times toggle one by one.
        let choices = StudyPlanChoiceRules.shared
        let today: Int64 = 20_000
        let i = StudyPlanInput(
            today: today, finishByDay: KotlinLong(value: today + 42), sessionMins: 45, slots: ["train"],
            leftLessons: 18, leftKnownMins: 810, leftUnknown: 0, avgKnownMins: KotlinInt(value: 45), planFromDay: nil, planLeft: nil,
            leftLessonMins: nil
        )
        let finish = choices.finishSheet(i: i)
        XCTAssertEqual(finish.choices.first(where: { $0.lit })?.name, String(today + 42))
        XCTAssertEqual(finish.choices.first(where: { $0.lit })?.line, "3 sessions a week of 45 min")
        XCTAssertEqual(choices.finishNamed(name: String(today + 28))?.int64Value, today + 28)
        XCTAssertEqual(choices.sessionSheet(i: i).choices.map { $0.label }, ["30 min", "45 min", "1 h"])
        XCTAssertEqual(choices.sessionNamed(name: "60")?.int32Value, 60)
        XCTAssertNil(choices.sessionNamed(name: "x"))
        // Walk-through 2026-12-01 A15 (g4b 6): the length that fits every lesson is offered as one action.
        XCTAssertEqual(StudyAutoRules.shared.useLabel(mins: 60), "Use 1 h sessions to fit every lesson")
        XCTAssertEqual(choices.slotsRow(i: i).value, "Train mornings")
        XCTAssertEqual(choices.slotsSheet(i: i).choices.filter { $0.lit }.map { $0.name }, ["train"])
        // Walk-through 2026-11-22 g4b 6: each time says which days it is, so Evenings never reads as every evening.
        XCTAssertEqual(choices.slotsSheet(i: i).choices.first(where: { $0.name == "eve" })?.line, "Mon and Wed · 2 sessions a week")
    }

    func testBalanceCountAsMenuReachesSwift() {
        // Walk-through week 5, A17: Balance's Count as is a menu per event built from the core's sheet; a pick sends back
        // only the chip's code, as the chips did.
        let rules = BalanceCountChoiceRules.shared
        let u = BalanceUnclear(key: "swim club", title: "Swim club", line: "Tue, Thu · 2 h", minutes: 120)
        XCTAssertEqual(rules.row(u: u).value, "Tue, Thu · 2 h")
        let sheet = rules.sheet(u: u, rows: [])
        XCTAssertEqual(sheet.title, "Count “Swim club” as")
        XCTAssertEqual(sheet.choices.map { $0.name }, ["FAMILY", "HEALTH", "YOURSELF", "WORK", "NONE"])
        XCTAssertEqual(sheet.choices.first?.line, "Adds 2 h · Family 0 h → 2 h")
        XCTAssertEqual(rules.named(name: "HEALTH"), "HEALTH")
        XCTAssertNil(rules.named(name: "CLEAR"))
    }

    func testReviewSaysEachThingOnceReachesSwift() {
        // Walk-through 2026-12-27 A11 (g07 5): Balance's not-counted count and tap hint are one line; no Reflect label.
        let u = BalanceUnclear(key: "swim club", title: "Swim club", line: "Tue, Thu · 2 h", minutes: 120)
        let v = BalanceView(weekStart: 0, isCurrent: true, rows: [], line: "", sources: "",
            uncounted: "2 events not counted · no clear area", unclear: [u], choices: [], uncountedEvents: 2)
        XCTAssertEqual(BalanceCountChoiceRules.shared.foot(v: v), "2 events not counted · tap one to say where it goes")
        XCTAssertFalse(ReflectionRules.shared.LABEL_OVER_TITLE)
        XCTAssertEqual(ReviewRules.shared.fastsMet(fasts: 2, met: 2), "All reached the goal")
    }

    func testBalanceTargetMenuReachesSwift() {
        // Walk-through week 5, A17: Balance's targets are a menu per area built from the core's sheet; a pick sends back
        // only its minutes, as the chips did.
        let rules = BalanceTargetChoiceRules.shared
        let r = BalanceRow(
            area: .family, label: "Family", minutes: 390, targetMin: 480, pct: 0, line: "", status: nil, lit: false,
            items: [], moreItems: 0, choices: [240, 360, 480, 600, 840].map { KotlinInt(int: $0) }, defaultTarget: true,
            spoken: "Family", trend: [], trendTargetPct: 0, trendLine: nil
        )
        // Week 8, A15: nothing met yet, so its status and bar are grey, never gold.
        XCTAssertTrue(r.tone == .quiet)
        XCTAssertEqual(rules.row(r: r).value, "8 h a week")
        let sheet = rules.sheet(r: r)
        XCTAssertEqual(sheet.title, "Family target a week")
        XCTAssertEqual(sheet.choices.filter { $0.lit }.map { $0.label }, ["8 h"])
        XCTAssertEqual(rules.named(r: r, name: "840")?.intValue, 840)
        XCTAssertNil(rules.named(r: r, name: "480"))
    }

    func testProtectedChoicesReachSwift() {
        // Walk-through week 5, A17: the sheet's three choices are menus built from the core's sheets; a pick sends only
        // its name back and the core reads it to the setting.
        let choices = ProtectedChoiceRules.shared
        let v = ProtectedView.companion.EMPTY
        XCTAssertEqual(choices.eveningsSheet(v: v).choices.map { $0.label }, ["Off", "18:00", "18:30", "19:00", "19:30", "20:00"])
        XCTAssertEqual(choices.eveningsSheet(v: v).choices.first(where: { $0.lit })?.name, choices.OFF)
        XCTAssertEqual(choices.eveningsRow(v: v).value, "Off")
        let pick = choices.eveningNamed(name: "1170", current: v.fromMin)
        XCTAssertEqual(pick?.on, true)
        XCTAssertEqual(pick?.fromMin, 1170)
        XCTAssertNil(choices.eveningNamed(name: "soon", current: v.fromMin))
        XCTAssertEqual(choices.weekendsSheet(v: v).choices.map { $0.label }, ["Open", "Protected"])
        XCTAssertEqual(choices.weekendNamed(name: choices.PROTECTED)?.boolValue, true)
        XCTAssertEqual(choices.mailSheet(v: v).choices.first(where: { $0.lit })?.name, choices.HOLD)
        XCTAssertEqual(choices.mailNamed(name: choices.SHOW)?.boolValue, false)
    }

    func testAppearanceChoicesReachSwift() {
        // Walk-through week 5, A17: Appearance's theme, motion, done tasks and ticker are menus built from the core's
        // sheets; the theme's ids are the Mac's own raw values.
        let choices = AppearanceChoiceRules.shared
        XCTAssertEqual(choices.themeSheet(id: MekaAppearance.system.rawValue).choices.map { $0.name },
                       MekaAppearance.allCases.map { $0.rawValue })
        XCTAssertEqual(choices.themeSheet(id: MekaAppearance.system.rawValue).choices.first(where: { $0.lit })?.label, "Auto")
        XCTAssertEqual(choices.themeNamed(id: "dark", name: "light"), "light")
        XCTAssertNil(choices.themeNamed(id: "dark", name: "dark"))
        XCTAssertEqual(choices.motionSheet(stored: nil).choices.first(where: { $0.lit })?.label, "Expressive")
        XCTAssertEqual(choices.motionNamed(stored: nil, name: "subtle")?.id, "subtle")
        XCTAssertEqual(choices.doneSheet(show: .folded).choices.map { $0.label }, ["Folded", "Hidden", "Shown"])
        XCTAssertEqual(choices.doneNamed(show: .folded, name: "H"), .hidden)
        XCTAssertEqual(choices.tickerNamed(mode: .moving, name: "calm"), .calm)
        XCTAssertNil(choices.tickerNamed(mode: .moving, name: "moving"))
    }

    func testVoiceChoicesReachSwift() {
        // Walk-through week 5, A17: Obi's voice page's four on/off pairs are menus built from the core's sheets; a pick
        // gives the Bool it sets, nil when already in force.
        let choices = VoiceChoiceRules.shared
        XCTAssertEqual(choices.callSheet(sir: false).choices.map { $0.label }, ["By name", "Sir"])
        XCTAssertEqual(choices.callNamed(sir: false, name: choices.SIR)?.boolValue, true)
        XCTAssertNil(choices.callNamed(sir: true, name: choices.SIR))
        XCTAssertEqual(choices.faceSheet(on: true).choices.first(where: { $0.lit })?.label, "On")
        XCTAssertEqual(choices.faceNamed(on: true, name: choices.OFF)?.boolValue, false)
        XCTAssertEqual(choices.memorySheet(on: false).choices.first(where: { $0.lit })?.label, "Don't remember")
        XCTAssertEqual(choices.liveNamed(on: false, name: choices.ON)?.boolValue, true)
        XCTAssertNil(choices.liveNamed(on: false, name: "maybe"))
    }

    func testTalkPageReachesSwift() {
        // Week 8, A15: Talk is a card per switch, its help behind the ⓘ and in each switch's own note.
        let page = TalkPageRules.shared
        let v = TalkAnywhereRules.shared.macSetup(anywhere: true, taken: true, listenOnOpen: false, talkOver: true)
        let shown = page.shown(sections: v.sections)
        XCTAssertEqual(shown.map(\.label), ["From any app", "When I open Navilife", "Talk over Navilife"])
        let card = page.card(s: shown[0])
        XCTAssertEqual(card.row?.value, "On")
        XCTAssertEqual(card.steps, [TalkAnywhereRules.shared.TAKEN_FIX])
        XCTAssertTrue(page.info(mac: true, samsungAssistant: false).contains("every change has Undo"))
        XCTAssertFalse(page.UNDO_IS_GOLD)
    }

    func testTalkChangedLineReachesSwift() {
        // Walk-through week 8, A8 (g9b 3): a Talk switch just changed says so under its menu, with Undo.
        let rules = TalkChoiceRules.shared
        XCTAssertEqual(rules.changedLine(on: false), "Turned off just now")
        XCTAssertEqual(rules.changedLine(on: true), "Turned on just now")
        XCTAssertEqual(rules.UNDO_LABEL, "Undo")
    }

    func testCallChoicesReachSwift() {
        // Walk-through week 5, A17: the call assistant's and Screen unknown callers' switches are menus built from the core's sheets.
        let rules = CallChoiceRules.shared
        XCTAssertEqual(rules.assistantRow(on: true).value, "On")
        XCTAssertEqual(rules.assistantSheet(on: false).choices.first(where: { $0.lit })?.label, "Off")
        XCTAssertEqual(rules.unknownSheet(on: true, assistantOn: true).choices.map { $0.label }, ["On", "Off"])
        XCTAssertEqual(rules.named(on: false, name: rules.ON)?.boolValue, true)
        XCTAssertNil(rules.named(on: true, name: rules.ON))
    }

    func testDiscordChoicesReachSwift() {
        // Walk-through week 5, A17: Work mode → Discord's Follow buttons and alert chips are menus built from the core's sheets.
        let rules = DiscordChoiceRules.shared
        let row = DiscordChannelRow(key: "example traders#signals", label: "#signals · Example Traders", watched: false, line: "last post 14:05")
        XCTAssertEqual(rules.channelRow(row: row).value, "Not followed")
        XCTAssertEqual(rules.channelLine(row: row), "Last post 14:05")
        let sheet = rules.channelSheet(row: row)
        XCTAssertEqual(sheet.choices.map { $0.label }, ["Following", "Not followed"])
        XCTAssertEqual(sheet.choices.first(where: { $0.lit })?.label, "Not followed")
        XCTAssertEqual(rules.followNamed(row: row, name: rules.FOLLOW)?.boolValue, true)
        XCTAssertNil(rules.followNamed(row: row, name: rules.STOP))
        XCTAssertEqual(rules.entryLabel(text: "stop", person: false), "“stop”")
        XCTAssertEqual(rules.alertSheet(text: "Sam", person: true, alerting: true).choices.first(where: { $0.lit })?.label, "Alerts at once")
        XCTAssertEqual(rules.alertNamed(alerting: true, name: rules.WAIT)?.boolValue, false)
    }

    func testSchoolLeadChoicesReachSwift() {
        // Walk-through week 5, A17: Family → School emails' toggles are On · Off menus built from the core's sheets.
        let choices = SchoolLeadChoiceRules.shared
        let rows = SchoolLeadRules.shared.view(s: SchoolLead(dayTask: false, early: true, prepTask: true, dayBefore: true), autoOn: true).rows
        XCTAssertEqual(choices.row(r: rows[0]).value, "Off")
        XCTAssertNotNil(choices.reason(r: rows[1]))
        XCTAssertNil(choices.reason(r: rows[2]))
        let sheet = choices.sheet(key: SchoolLeadRules.shared.PREP_TASK, on: true, mac: true)
        XCTAssertEqual(sheet?.choices.map { $0.label }, ["On", "Off"])
        XCTAssertEqual(sheet?.choices.first(where: { $0.lit })?.label, "On")
        XCTAssertEqual(choices.named(on: true, name: choices.OFF)?.boolValue, false)
        XCTAssertNil(choices.named(on: true, name: choices.ON))
    }

    func testCalendarOnTodayChoicesReachSwift() {
        // Walk-through week 5, A17: Calendars' On Today switches are On · Off menus from the core's sheets.
        let rules = CalendarOnTodayChoiceRules.shared
        let kids = CalendarChoice(key: "google|alex@example.com|Kids", label: "Kids", detail: "Google · Personal", onToday: true, defaultLabel: "Kids", canRename: true)
        XCTAssertEqual(rules.row(c: kids).value, "On")
        XCTAssertEqual(rules.row(c: kids).spoken, "Kids on Today, On. Opens the choices")
        let sheet = rules.sheet(c: kids)
        XCTAssertEqual(sheet.title, "Kids on Today")
        XCTAssertEqual(sheet.choices.map { $0.label }, ["On", "Off"])
        XCTAssertEqual(sheet.choices.first(where: { $0.lit })?.label, "On")
        XCTAssertEqual(rules.named(onToday: true, name: CallChoiceRules.shared.OFF)?.boolValue, false)
        XCTAssertNil(rules.named(onToday: true, name: CallChoiceRules.shared.ON))
        // Found and fixing week 9, A4: a calendar whose account needs reconnecting is "Paused", not "On".
        let work = CalendarChoice(key: "microsoft|alex.work@example.com|Calendar", label: "Outlook", detail: "Outlook · main calendar", onToday: true, defaultLabel: "Outlook", canRename: true)
        let expired = [CalendarAccountRules.shared.key(provider: "microsoft", email: "alex.work@example.com")]
        XCTAssertTrue(rules.paused(c: work, expiredAccounts: expired))
        XCTAssertFalse(rules.paused(c: kids, expiredAccounts: expired))
        XCTAssertEqual(rules.row(c: work, paused: true).value, "Paused")
        XCTAssertEqual(rules.detail(c: work, paused: true), "Outlook · main calendar · not updating until you reconnect")
    }

    func testVoiceNotesPageShapeReachesSwift() {
        // Walk-through 2026-12-01 A18: a blank Voice notes sheet says it once, in one card; the note sits behind the ⓘ.
        XCTAssertEqual(VoiceNoteRules.shared.MAC_EMPTY_LINE, "No voice notes on this Mac yet.")
        XCTAssertTrue(VoiceNoteRules.shared.MAC_EMPTY_HOW.contains("take a voice note"))
        XCTAssertTrue(VoiceNoteRules.shared.MAC_NOTE.contains("this Mac"))
        // Week 10, A9 (g17 1): no gold Close, Play, Kept or Undo; an empty sheet has no gold Make cards.
        let gold = VoiceNoteGold.shared
        XCTAssertFalse(gold.CLOSE_IS_GOLD || gold.PLAY_IS_GOLD || gold.KEPT_IS_GOLD || gold.UNDO_IS_GOLD)
        XCTAssertNil(gold.makeCardsGoldId(rows: []))
    }

    func testCountdownsInfoReachesSwift() {
        // Walk-through 2026-12-01 A18: Countdowns' help sits behind the title's ⓘ, as on every Life page.
        XCTAssertTrue(CountdownRules.shared.INFO.contains("appear here on their own"))
        XCTAssertEqual(CountdownRules.shared.CLOSE, "Close")
    }

    func testCountdownAddSheetReachesSwift() {
        // Walk-through week 5, A17: Countdowns' + Add opens a one-line sheet, Add lit once something is typed.
        let rules = CountdownAddRules.shared
        XCTAssertEqual(rules.sheet.title, "Add a countdown")
        XCTAssertEqual(rules.sheet.hint, CountdownRules.shared.ADD_HINT)
        XCTAssertEqual(rules.sheet.addLabel, "Add")
        XCTAssertFalse(rules.canAdd(typed: "  "))
        XCTAssertTrue(rules.canAdd(typed: "Holiday 13 Feb"))
        // Walk-through 2026-12-27 A11 (g26 11): the page says "Added Holiday"; the new tile says its date and days.
        XCTAssertTrue(CountdownRules.shared.ADDED_SAID_ONCE)
        let said = CountdownAdded(line: "Added Holiday · Sat 13 Feb · 93 days to go", refused: false, page: "Added Holiday")
        XCTAssertEqual(said.page, "Added Holiday")
    }

    func testCalendarRenameSheetReachesSwift() {
        // Walk-through week 5, A17: Calendars' Rename opens a one-line sheet, Save lit only for a change.
        let rules = CalendarRenameRules.shared
        let kids = CalendarChoice(key: "google|alex@example.com|Kids", label: "Kids", detail: "Google · alex@example.com", onToday: true, defaultLabel: "Kids", canRename: true)
        let sheet = rules.sheet(c: kids)
        XCTAssertEqual(sheet.title, "Rename Kids")
        XCTAssertEqual(sheet.hint, "Kids")
        XCTAssertEqual(sheet.addLabel, "Save")
        XCTAssertEqual(rules.initial(c: kids), "")
        XCTAssertFalse(rules.canSave(typed: "Kids", c: kids))
        XCTAssertTrue(rules.canSave(typed: "School run", c: kids))
    }

    func testAutonomyChoicesReachSwift() {
        // Walk-through week 5, A17: What Navilife may do's pause switch and rows are menus of two choices.
        let choices = AutonomyChoiceRules.shared
        XCTAssertEqual(choices.pauseRow(paused: false).value, "Off")
        XCTAssertEqual(choices.pauseSheet(paused: true).choices.first(where: { $0.lit })?.label, "On")
        XCTAssertEqual(choices.pauseNamed(paused: false, name: CallChoiceRules.shared.ON)?.boolValue, true)
        XCTAssertNil(choices.pauseNamed(paused: true, name: CallChoiceRules.shared.ON))
        let trusted = AutonomyRules.shared.trustRow(k: TrustKind.addTask, s: TrustState(streak: 0, trusted: true, declined: false), paused: false)
        let sheet = choices.sheet(row: trusted, paused: false)
        XCTAssertEqual(sheet?.choices.map { $0.label }, [AutonomyChoiceRules.shared.DOES_IT, AutonomyRules.shared.ASK_FIRST])
        let other = sheet?.choices.first(where: { !$0.lit })?.name ?? ""
        XCTAssertTrue(choices.changes(name: other))
        XCTAssertFalse(choices.opens(row: AutonomyRules.shared.LOCKED[0]))
        // Found and fixing week 9, A14 (g17 5): a kind still earning its yeses gets a menu too (Ask first · Keep asking).
        let counting = AutonomyRules.shared.trustRow(k: TrustKind.addTask, s: TrustState(streak: 2, trusted: false, declined: false), paused: false)
        XCTAssertTrue(choices.opens(row: counting))
        XCTAssertEqual(choices.sheet(row: counting, paused: false)?.choices.map { $0.label }, [AutonomyRules.shared.ASK_FIRST, AutonomyChoiceRules.shared.KEEP_ASKING])
    }

    func testNewsChoicesReachSwift() {
        // Walk-through week 5, A17: News's Spanish sources is On · Off from the core's sheet.
        let choices = NewsChoiceRules.shared
        XCTAssertEqual(choices.spanishRow(on: false).value, "Off")
        let sheet = choices.spanishSheet(on: false)
        XCTAssertEqual(sheet.choices.map { $0.label }, ["On", "Off"])
        XCTAssertEqual(sheet.choices.first(where: { $0.lit })?.line, "English only, wherever news shows")
        XCTAssertEqual(choices.named(on: false, name: CallChoiceRules.shared.ON)?.boolValue, true)
        XCTAssertNil(choices.named(on: false, name: CallChoiceRules.shared.OFF))
        // Follow: "+ Follow a name or word" opens a sheet whose Follow waits for a name.
        XCTAssertEqual(choices.followRow.label, "+ Follow a name or word")
        XCTAssertEqual(choices.followSheet.addLabel, "Follow")
        XCTAssertFalse(choices.canFollow(text: " "))
        XCTAssertTrue(choices.canFollow(text: "Arsenal"))
        // Topics and Sources: one row each opening ticks.
        let topics = [NewsTopicChoice(id: "barca", label: "Barça", chosen: true), NewsTopicChoice(id: "uk", label: "UK", chosen: false)]
        XCTAssertEqual(choices.topicsRow(topics: topics).value, "Barça")
        XCTAssertEqual(choices.topicsSheet(topics: topics).choices.map { $0.lit }, [true, false])
        let sources = [NewsSourceChoice(key: "bbc news", name: "BBC News", stories: 3, on: false, down: false)]
        XCTAssertEqual(choices.sourcesRow(sources: sources)?.value, "All off")
        XCTAssertEqual(choices.sourceNamed(sources: sources, name: "bbc news")?.name, "BBC News")
    }

    func testAboutYouChoicesReachSwift() {
        // Walk-through week 5, A17: About you's Watch for requests and Handle her requests are On · Off menus.
        let choices = AboutYouChoiceRules.shared
        XCTAssertEqual(choices.watchRow(on: true).value, "On")
        let watch = choices.watchSheet(partner: "Sam", on: false)
        XCTAssertEqual(watch.choices.map { $0.label }, ["On", "Off"])
        XCTAssertEqual(watch.choices.first(where: { $0.lit })?.line, "Sam's messages are treated like anyone's")
        XCTAssertEqual(choices.handleRow(partner: "Sam", on: true).title, "Handle Sam's requests for me")
        XCTAssertEqual(choices.handleSheet(partner: nil, on: true).choices.first(where: { $0.lit })?.label, "On")
        XCTAssertEqual(choices.named(on: false, name: CallChoiceRules.shared.ON)?.boolValue, true)
        XCTAssertNil(choices.named(on: true, name: CallChoiceRules.shared.ON))
    }

    func testNotifyQuietChoicesReachSwift() {
        // Walk-through week 5, A17: Notifications' quiet hours and digest toggles are On · Off menus from the core's sheets.
        let choices = NotifyQuietChoiceRules.shared
        XCTAssertEqual(choices.quietRow(enabled: true, summary: "22:00–07:00").value, "22:00–07:00")
        XCTAssertEqual(choices.quietRow(enabled: false, summary: "22:00–07:00").value, "Off")
        let quiet = choices.quietSheet(enabled: false, digestsOn: true)
        XCTAssertEqual(quiet.choices.map { $0.label }, ["On", "Off"])
        XCTAssertEqual(quiet.choices.first(where: { $0.lit })?.label, "Off")
        XCTAssertEqual(choices.digestRow(minute: NotifyRules.shared.MIDDAY, on: true).title, "Midday · 12:30")
        XCTAssertEqual(choices.digestSheet(minute: NotifyRules.shared.EVENING, on: false).choices.first(where: { $0.lit })?.label, "Off")
        XCTAssertEqual(choices.named(on: false, name: CallChoiceRules.shared.ON)?.boolValue, true)
        XCTAssertNil(choices.named(on: true, name: CallChoiceRules.shared.ON))
    }

    func testTalkChoicesReachSwift() {
        // Walk-through week 5, A17: Talk's Turn on / Turn off pills are On · Off menus built from the core's sheets.
        let talk = TalkChoiceRules.shared
        let over = BargeInRules.shared.section(on: true, mac: true)
        XCTAssertTrue(talk.isSwitch(s: over))
        XCTAssertTrue(talk.isOn(s: over))
        XCTAssertEqual(talk.row(s: over)?.value, "On")
        let sheet = talk.sheet(label: WelcomeBackRules.shared.LABEL, on: false, mac: true)
        XCTAssertEqual(sheet?.choices.map { $0.label }, ["On", "Off"])
        XCTAssertEqual(sheet?.choices.first(where: { $0.lit })?.label, "Off")
        XCTAssertNotNil(talk.sheet(label: TalkAnywhereRules.shared.LABEL, on: true, mac: true))
        XCTAssertEqual(talk.named(on: false, name: talk.ON)?.boolValue, true)
        XCTAssertNil(talk.named(on: true, name: talk.ON))
    }

    func testSpeakUpChoicesReachSwift() {
        // Walk-through week 5, A17: Speaking up's moments and How often are menus built from the core's sheets; Mute isn't.
        let rules = SpeakUpChoiceRules.shared
        let urgent = TalkSetupSection(label: SpeakMoment.urgent.label, status: "On", lit: true, steps: [], action: SpeakUpRules.shared.TURN_OFF)
        XCTAssertTrue(rules.isChoice(s: urgent))
        XCTAssertEqual(rules.row(s: urgent)?.value, "On")
        XCTAssertEqual(rules.sheet(s: urgent)?.choices.map { $0.label }, ["On", "Off"])
        XCTAssertEqual(rules.namedOn(s: urgent, name: rules.OFF)?.boolValue, false)
        let often = TalkSetupSection(label: SpeakUpRules.shared.OFTEN_LABEL, status: SpeakOften.more.label, lit: false, steps: [], action: SpeakOften.less.label)
        XCTAssertEqual(rules.sheet(s: often)?.choices.first(where: { $0.lit })?.label, SpeakOften.more.label)
        let mute = TalkSetupSection(label: SpeakUpRules.shared.MUTE_LABEL, status: "Not muted", lit: false, steps: [], action: SpeakUpRules.shared.MUTE_ACTION)
        XCTAssertFalse(rules.isChoice(s: mute))
        XCTAssertNil(rules.sheet(s: mute))
        // Week 6, A17: a choice's row names it, so only Mute has a heading.
        XCTAssertNil(rules.heading(s: urgent))
        XCTAssertNil(rules.heading(s: often))
        XCTAssertEqual(rules.heading(s: mute), SpeakUpRules.shared.MUTE_LABEL)
    }

    func testWeekAheadChoicesReachSwift() {
        // Walk-through week 5, A17: the week ahead's Sunday heads-up is one menu built from the core's sheet; a pick sends
        // only its name back and the core reads it to the setting.
        let choices = WeekAheadChoiceRules.shared
        let v = WeekAheadSettingView.companion.EMPTY
        XCTAssertEqual(choices.sheet(s: v).choices.map { $0.label }, ["Off", "16:00", "17:00", "18:00", "19:00", "20:00"])
        XCTAssertEqual(choices.sheet(s: v).choices.first(where: { $0.lit })?.label, "18:00")
        XCTAssertEqual(choices.row(s: v).value, "18:00")
        let off = choices.named(name: choices.OFF, current: v.minute)
        XCTAssertEqual(off?.on, false)
        XCTAssertEqual(off?.minute, 18 * 60)
        XCTAssertEqual(choices.named(name: "1140", current: v.minute)?.minute, 19 * 60)
        XCTAssertNil(choices.named(name: "soon", current: v.minute))
    }

    func testCallsChoicesReachSwift() {
        // Walk-through week 5, A17: Obi on calls' cap and recordings are menus built from the core's sheets; what callers
        // may know is a switch per thing with its line.
        let r = CallsChoiceRules.shared
        XCTAssertEqual(r.capNamed(name: "30")?.int32Value, 30)
        XCTAssertNil(r.capNamed(name: "25"))
        XCTAssertEqual(r.keepNamed(name: "0")?.int32Value, 0)
        XCTAssertNil(r.keepNamed(name: "30"))
        XCTAssertEqual(r.capLine(gbp: 20), "Live conversation for up to £20 a month")
        XCTAssertEqual(r.knowsLine(key: "name"), "Obi may call you by your first name")
        XCTAssertEqual(r.knowsSpoken(c: CallsChip(key: "busy", label: "You're busy", on: true)), "You're busy, on. Obi may say you can't take the call right now")
        // Week 10 A9 (g15 7): every switch that's on is the strong ink, Live conversation's too; nothing is gold.
        XCTAssertFalse(ObiCallsGold.shared.switchIsGold(kind: .live, on: true))
        XCTAssertEqual(ObiCallsGold.shared.goldCount(liveOn: true), 0)
        XCTAssertFalse(ObiCallsGold.shared.switchIsGold(kind: .live, on: false))
        XCTAssertFalse(ObiCallsGold.shared.switchIsGold(kind: .booking, on: true))
        XCTAssertFalse(ObiCallsGold.shared.anyGoldBesideLead())
        XCTAssertTrue(CallsSettingsRules.shared.HELP.contains("Obi tells callers the call is recorded"))
        // Week 9, A11 (g14 8, 7): the AI promise is What callers may know's last line; Speaking up's Activity line is Mute's.
        XCTAssertEqual(CallsSettingsRules.shared.KNOWS_FOOT, [CallsSettingsRules.shared.NEVER, CallsSettingsRules.shared.FOOTER])
        XCTAssertTrue(CallsSettingsRules.shared.FOOTER_IN_KNOWS_CARD)
        XCTAssertTrue(SpeakUpRules.shared.FOOTER_IN_MUTE_CARD)
    }

    func testMailChoicesReachSwift() {
        // Walk-through week 5, A17: Mail's ten-minute inbox, meeting prep and warranty reminders are menus built from the
        // core's sheets; a pick's name reads back to the setting's key.
        let r = MailChoiceRules.shared
        XCTAssertEqual(r.prepSheet(l: MeetingPrepLead.fifteen).choices.map { $0.label }, ["Off", "5 min", "10 min", "15 min", "30 min"])
        XCTAssertEqual(r.prepSheet(l: MeetingPrepLead.fifteen).choices.first(where: { $0.lit })?.label, "15 min")
        XCTAssertEqual(r.prepRow(l: MeetingPrepLead.off).value, "Off")
        XCTAssertEqual(r.prep(name: "THIRTY")?.key, "30")
        XCTAssertEqual(r.warrantyRow(w: MailWarrantyLevel.hundred).value, "£100 or more")
        XCTAssertEqual(r.warranty(name: "FIFTY")?.key, "50")
        XCTAssertEqual(r.momentSheet(t: MailMomentTime.evening).choices.first(where: { $0.lit })?.label, "Evening")
        XCTAssertEqual(r.moment(name: "OFF")?.key, "off")
        XCTAssertNil(r.prep(name: "soon"))
    }

    func testWeatherPlaceLinesReachSwift() {
        // Walk-through week 5 (g4a 9): with no place the Mac's weather lines say what's shown, never "add it in About you".
        let r = WeatherPlaceChoiceRules.shared
        XCTAssertEqual(r.line(v: WeatherPlaceView.companion.NO_HOME, home: true), r.NO_HOME_LINE)
        XCTAssertFalse(r.line(v: WeatherPlaceView.companion.NO_WORK, home: false).contains("About you"))
        XCTAssertEqual(r.homeRow(v: WeatherPlaceView.companion.NO_HOME).value, r.NOT_SET)
        XCTAssertEqual(r.USE_HOME, "Use About you's home")
    }

    func testGoalAddSheetsReachSwift() {
        // Walk-through week 5, A17: Goals' + New habit / + New goal rows open sheets; a blank name can't be added.
        let r = GoalAddRules.shared
        XCTAssertEqual(r.habitRow.label, "+ New habit")
        XCTAssertEqual(r.goalRow.label, "+ New goal")
        XCTAssertFalse(r.canAdd(title: "   "))
        XCTAssertEqual(r.cleaned(title: "  Swim a mile "), "Swim a mile")
        XCTAssertNil(r.cleanedTarget(target: " "))
        XCTAssertEqual(r.DEFAULT_PER_WEEK, 7)
        XCTAssertEqual(GoalRules.shared.HORIZONS.firstIndex(of: r.DEFAULT_HORIZON), 1)
    }

    func testCourseAddSheetReachesSwift() {
        // Walk-through week 5, A17: Study's + Add course row opens a sheet; "Course:" alone can't be added.
        let r = GoalAddRules.shared
        XCTAssertEqual(r.courseRow.label, "+ Add course")
        XCTAssertFalse(r.canAddCourse(title: "Course: "))
        XCTAssertEqual(r.courseName(title: " Data analytics "), "Data analytics")
    }

    func testChaseWaitChoicesReachSwift() {
        // Walk-through week 5, A17: each Chase waits person is a menu built from the core's sheet; a pick's name reads back
        // to the days to set (0 = Back to usual).
        let r = FollowUpWaitsRules.shared
        XCTAssertEqual(r.choiceRow(who: "Sam Taylor", days: 7).value, "1 week")
        let sheet = r.sheet(who: "Sam Taylor", days: 7, setDay: nil, usualDays: 3)
        XCTAssertEqual(sheet.choices.map { $0.label }, ["1 day", "2 days", "3 days", "5 days", "1 week", "2 weeks", "Back to usual"])
        XCTAssertEqual(sheet.choices.first(where: { $0.lit })?.label, "1 week")
        XCTAssertEqual(r.daysNamed(name: "14")?.int32Value, 14)
        XCTAssertEqual(r.daysNamed(name: r.RESET_NAME)?.int32Value, 0)
        XCTAssertNil(r.daysNamed(name: "4"))
    }

    func testChaseWaitsHeadSetsTheUsualWaitOnSwift() async throws {
        // Found and fixing week 9, A14 (g02 11): the head is a row with a menu of the usual wait; only an Int32 crosses.
        let r = FollowUpWaitsRules.shared
        let sheet = r.usualSheet(days: 3)
        XCTAssertEqual(sheet.choices.map { $0.label }, ["1 day", "2 days", "3 days", "5 days", "1 week", "2 weeks"])
        XCTAssertEqual(sheet.choices.first(where: { $0.lit })?.label, "3 days")
        XCTAssertEqual(r.usualNamed(name: "7")?.int32Value, 7)
        XCTAssertNil(r.usualNamed(name: r.RESET_NAME))
        XCTAssertEqual(r.usualRow(days: 7, people: 0).value, "1 week")
        XCTAssertEqual(r.usualChangedLine(days: 7, people: 0), "Waiting 1 week for everyone's replies from now on")
    }

    func testDateNightNudgeReachesSwift() {
        // Date night, slice 2: Needs you's week-before card and its heads-up's row in Notifications reach the Mac; the
        // card's buttons send only an Int64 and a Bool (the undo bar gets a String back).
        let rules = DateNightRules.shared
        let fri16 = CivilDate.shared.toEpochDay(year: 2026, month: 10, day: 16)
        let setting = DateNightSetting(weekday: 5, startMin: 19 * 60, anchorDay: fri16 + 7, skipped: [], booked: [])
        let card = rules.nudge(s: setting, today: fri16, minuteOfDay: 9 * 60)
        XCTAssertEqual(card?.day, fri16 + 7)
        XCTAssertEqual(card?.title, "Date night · Fri 23 Oct")
        XCTAssertEqual(card?.line, "In 7 days · from 19:00")
        XCTAssertEqual(card?.bookedLabel, "Booked")
        XCTAssertEqual(card?.skipLabel, "Skip this one")
        XCTAssertEqual(rules.view(s: setting, today: fri16, minuteOfDay: 9 * 60).nudge?.day, fri16 + 7)
        XCTAssertEqual(rules.bookedLine(day: fri16 + 7, today: fri16, booked: true), "Date night Fri 23 Oct · booked")
        let booked = DateNightSetting(weekday: 5, startMin: 19 * 60, anchorDay: fri16 + 7, skipped: [], booked: [KotlinLong(longLong: fri16 + 7)])
        XCTAssertNil(rules.nudge(s: booked, today: fri16, minuteOfDay: 9 * 60))
        XCTAssertEqual(NoticeSource.dateNight.label, "Date night")
    }

    func testGiftsReachSwift() async throws {
        // Gift planner, slice 1: a typed birthday is read by the core's rules, added through the facade (only Strings
        // and Bools cross) and the sheet's rows, ideas and sorted state reach the Mac.
        let rules = GiftRules.shared
        let mum = rules.read(text: "Mum's birthday 3 Nov 1966", thisYear: 2026)
        XCTAssertEqual(mum?.person, "Mum")
        XCTAssertEqual(mum?.kind, .birthday)
        XCTAssertEqual(mum?.month, 11)
        XCTAssertEqual(mum?.year, 1966)
        XCTAssertNil(rules.read(text: "birthday 3 Nov", thisYear: 2026))
        XCTAssertEqual(NoticeSource.gifts.label, "Gifts: birthdays and anniversaries")
        XCTAssertEqual(GiftsView.companion.EMPTY.summary, rules.EMPTY_LINE)
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "gifts-\(UUID().uuidString).db", deviceKey: nil
        )
        let added = try await core.addOccasion(text: "Wedding anniversary 20 Aug 2015")
        XCTAssertFalse(added.refused)
        XCTAssertTrue(added.line.hasPrefix("Added Wedding anniversary · "))
        let refused = try await core.addOccasion(text: "soon")
        XCTAssertTrue(refused.refused)
        let id = core.giftsView.value.rows[0].id
        let noted = try await core.addGiftIdea(occasionId: id, text: "Dinner at the Ivy")
        XCTAssertTrue(noted.boolValue)
        let sorted = try await core.setGiftSorted(id: id, sorted: true)
        XCTAssertTrue(sorted.boolValue)
        let row = core.giftsView.value.rows[0]
        XCTAssertEqual(row.title, "Wedding anniversary")
        XCTAssertEqual(row.ideas.map(\.text), ["Dinner at the Ivy"])
        XCTAssertTrue(row.sorted)
        XCTAssertEqual(row.note, "✓ Gift sorted")
        let removed = try await core.removeOccasion(id: id)
        XCTAssertTrue(removed.boolValue)
        XCTAssertTrue(core.giftsView.value.rows.isEmpty)
    }

    func testTripsReachSwift() async throws {
        // Travel mode, slice 1: a typed trip and booking go through the facade (only Strings cross) and the sheet's
        // rows, the timeline and the week ahead's kind reach the Mac.
        let rules = TripRules.shared
        XCTAssertEqual(rules.kindOf(text: "Flight BA478 Sat 14 Nov"), .flight)
        XCTAssertEqual(rules.kindOf(text: "Check out 11:00"), .stay)
        XCTAssertNil(rules.kindOf(text: "Barcelona 14–18 Nov"))
        XCTAssertEqual(WeekAheadKind.trip.name, "TRIP")
        XCTAssertEqual(TripsView.companion.EMPTY.summary, rules.EMPTY_LINE)
        // Walk-through 2026-11-22 A15: the blank page says it once, with one button, no tiles or cards.
        let page = TripsPageRules.shared
        XCTAssertTrue(page.blank(view: TripsView.companion.EMPTY))
        XCTAssertEqual(page.ADD_FIRST, "Add a trip")
        XCTAssertEqual(page.ADD_TRIP, "trip")
        // Week 9 A12: the typed-times note is the ⓘ's second paragraph, not a footer.
        XCTAssertTrue(page.info.hasPrefix(page.INFO))
        XCTAssertTrue(page.info.hasSuffix(rules.NOTE))
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "trips-\(UUID().uuidString).db", deviceKey: nil
        )
        let y = Calendar.current.component(.year, from: Date()) + 1
        let none = try await core.addTrip(text: "Flight TP1361 3 Mar \(y) 09:15")
        XCTAssertTrue(none.refused)
        let trip = try await core.addTrip(text: "Lisbon 3–6 Mar \(y)")
        XCTAssertFalse(trip.refused)
        XCTAssertTrue(trip.line.hasPrefix("Added Lisbon · "))
        let flight = try await core.addTrip(text: "Flight TP1361 3 Mar \(y) 09:15 ref QX12AB")
        XCTAssertFalse(flight.refused)
        XCTAssertTrue(flight.line.hasSuffix("09:15 · ref QX12AB"), flight.line)
        let row = core.tripsView.value.rows[0]
        XCTAssertEqual(row.name, "Lisbon")
        XCTAssertTrue(row.line.hasSuffix("4 days · 1 booking"), row.line)
        let line = row.timeline[0].lines[0]
        XCTAssertEqual(line.lead, "09:15")
        XCTAssertEqual(line.text, "Flight TP1361 · ref QX12AB")
        // Completeness slice 4: × with Undo, then Remove trip for good.
        let undo = try await core.removeTripBookingForUndo(id: line.bookingId)
        XCTAssertEqual(undo?.line, "Removed Flight TP1361 from Lisbon")
        let back = try await core.undoTripRemoval(token: undo?.token ?? "")
        XCTAssertTrue(back.boolValue)
        XCTAssertEqual(core.tripsView.value.rows[0].timeline.count, 1)
        XCTAssertTrue(core.tripsView.value.past.isEmpty)
        XCTAssertEqual(core.tripsView.value.pastLabel, "")
        let gone = try await core.removeTripBooking(id: line.bookingId)
        XCTAssertTrue(gone.boolValue)
        // Week 10 A10 (g21 7): "None booked for Lisbon" has no empty Booked card under it on the Mac either.
        let bare = core.tripsPage(view: core.tripsView.value)
        XCTAssertEqual(bare.tileAt(index: 1).number, "None")
        XCTAssertFalse((0..<Int(bare.cardCount)).contains { bare.cardAt(index: Int32($0)).key == page.BOOKED })
        let removed = try await core.removeTrip(id: row.id)
        XCTAssertTrue(removed.boolValue)
        XCTAssertTrue(core.tripsView.value.rows.isEmpty)
    }

    func testStudyImportReachesSwift() async throws {
        // One-tap course import: a shared course (or a navilife://study/import link) asks first ("Add … ?"), then Add makes the course.
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "study-import-\(UUID().uuidString).db", deviceKey: nil
        )
        let link = #"{"title":"Data analytics","modules":[{"title":"Basics","lessons":["Welcome 15 min","Pivot tables 1 h"]}]}"#
        XCTAssertTrue(StudyImportRules.shared.isImport(text: link))
        let offer = try await core.studyImportOffer(text: link)
        XCTAssertTrue(offer.ok)
        XCTAssertEqual(offer.line, "Add Data analytics · 1 module · 2 lessons?")
        XCTAssertTrue(core.studyView.value.courses.isEmpty)
        let added = try await core.addStudyImport(text: link)
        let id = try XCTUnwrap(added.courseId)
        XCTAssertEqual(core.studyView.value.course(id: id)?.total, 2)
        let bad = try await core.studyImportOffer(text: "navilife://study/import?v=1")
        XCTAssertFalse(bad.ok)
        XCTAssertEqual(bad.line, StudyImportRules.shared.NOT_READ)
        // Week 8, A15: Goals' one gold is the import card's Add while a readable course waits, else + New habit.
        XCTAssertTrue(GoalsPageGold.shared.importAddIsGold(offer: offer))
        // Week 8, A15: Calendars' one gold, the first ended sign-in's Reconnect, else + Add.
        XCTAssertTrue(CalendarsGold.shared.addIsGold(ended: 0))
        XCTAssertFalse(CalendarsGold.shared.addIsGold(ended: 1))
        XCTAssertTrue(CalendarsGold.shared.reconnectIsGold(endedBefore: 0))
        XCTAssertFalse(CalendarsGold.shared.reconnectIsGold(endedBefore: 1))
        XCTAssertFalse(CalendarsGold.shared.anyGoldBesideLead())
        let calendarsInfo = CalendarsPageRules.shared.info(anyEditable: true, onToday: true, phone: false, mac: true)
        XCTAssertTrue(calendarsInfo.contains("Calendar section"))
        XCTAssertFalse(calendarsInfo.contains("Where I am now"))
        XCTAssertFalse(LifePageRules.shared.QUIET_ADD_IS_GOLD)
        // Week 9 A15 (g16 4): a page's ⓘ is never gold beside + Add.
        XCTAssertFalse(LifePageRules.shared.INFO_IS_GOLD)
        // Week 8, A15: Fasting's one gold, the ring while a fast runs, else Start fast.
        XCTAssertTrue(FastingGold.shared.ringIsGold(fasting: true))
        XCTAssertFalse(FastingGold.shared.mainIsGold(fasting: true))
        XCTAssertTrue(FastingGold.shared.mainIsGold(fasting: false))
        XCTAssertFalse(FastingGold.shared.anyGoldBesideLead())
        XCTAssertFalse(GoalsPageGold.shared.habitAddIsGold(offer: offer))
        XCTAssertTrue(GoalsPageGold.shared.habitAddIsGold(offer: bad))
        XCTAssertTrue(GoalsPageGold.shared.habitAddIsGold(offer: nil))
        XCTAssertFalse(GoalsPageGold.shared.LINK_IS_GOLD)
        XCTAssertFalse(GoalsPageGold.shared.RING_IS_GOLD)
    }

    func testStudyReachesSwift() async throws {
        // Study plan, slice 1: a course and its pasted outline added on the Mac split into modules and lessons, a tick
        // reaches the view, and removing a lesson comes back with Undo.
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "study-\(UUID().uuidString).db", deviceKey: nil
        )
        let added = try await core.addStudyCourse(text: "Data analytics")
        XCTAssertFalse(added.refused)
        let id = try XCTUnwrap(added.courseId)
        XCTAssertEqual(core.studyView.value.course(id: id)?.line, StudyRules.shared.NO_LESSONS)
        let r = try await core.addStudyLessons(courseId: id, text: "Module 1: Foundations\nWelcome 15 min\nModule 2: Core skills\nPivot tables 1 h")
        XCTAssertEqual(r.line, "Added 2 lessons in 2 modules")
        let c = try XCTUnwrap(core.studyView.value.course(id: id))
        XCTAssertEqual(c.modules.map(\.name), ["1 · Foundations", "2 · Core skills"])
        let welcome = try XCTUnwrap(c.modules.first?.lessons.first)
        XCTAssertEqual(welcome.mins, "15 min")
        let ticked = try await core.tickStudyLesson(id: welcome.id, done: true)
        XCTAssertTrue(ticked.boolValue)
        XCTAssertEqual(core.studyView.value.course(id: id)?.pct, 50)
        XCTAssertEqual(core.studyView.value.course(id: id)?.modules.first?.count, "Done")
        let removed = try await core.removeStudyLesson(id: welcome.id)
        XCTAssertEqual(removed?.line, "Removed Welcome")
        let back = try await core.undoStudyRemoval(token: try XCTUnwrap(removed?.token))
        XCTAssertTrue(back.boolValue)
        XCTAssertEqual(core.studyView.value.course(id: id)?.total, 2)

        // Slice 2a: the plan card's chips cross as Strings and numbers, and a tapped choice is worked out in Swift the
        // same as the core then writes.
        let before = try XCTUnwrap(core.studyView.value.course(id: id))
        XCTAssertEqual(before.plan.fit, StudyRules.shared.PICK_DATE)
        let end = try XCTUnwrap(before.plan.ends.first)
        let day = try XCTUnwrap(Int64(end.key))
        let tapped = StudyRules.shared.plan(i: before.planInput.withFinish(day: day).withSlot(key: "sat", on: true))
        let setDate = try await core.setStudyFinish(courseId: id, epochDay: day)
        XCTAssertTrue(setDate.boolValue)
        let setSlot = try await core.setStudySlot(courseId: id, key: "sat", on: true)
        XCTAssertTrue(setSlot.boolValue)
        let plan = try XCTUnwrap(core.studyView.value.course(id: id)?.plan)
        XCTAssertEqual(plan, tapped)
        XCTAssertNotNil(plan.perWeek)
        // Week 8, A15: a course's help is one string behind the title's ⓘ, with how the times picked add up and the Mac's words.
        let course = try XCTUnwrap(core.studyView.value.course(id: id))
        let help = StudyPageRules.shared.info(c: course, plan: plan, mac: true)
        XCTAssertTrue(help.hasPrefix(StudyPageRules.shared.PLAN_HELP))
        XCTAssertTrue(help.contains(try XCTUnwrap(plan.how)))
        XCTAssertTrue(help.hasSuffix(StudyPageRules.shared.HOLD_HELP_MAC))
        XCTAssertFalse(StudyPageGold.shared.WARNING_IS_GOLD)
        XCTAssertEqual(plan.slots.filter(\.on).map(\.key), ["sat"])

        // Study fixes: lessons added into a module, a new module, rename and move, a delete waiting under Recently
        // deleted and Restore; only Strings cross.
        let into = try await core.addStudyLessonsTo(courseId: id, module: "1 · Foundations", text: "Shortcuts")
        XCTAssertEqual(into.line, "Added Shortcuts to 1 · Foundations")
        let mod = try await core.addStudyModule(courseId: id, name: "Dashboards", text: "Layout")
        XCTAssertFalse(mod.refused)
        let shortcuts = try XCTUnwrap(core.studyView.value.course(id: id)?.modules.first?.lessons.last).id
        let renamed = try await core.renameStudyLesson(id: shortcuts, text: "Keyboard shortcuts")
        XCTAssertTrue(renamed.boolValue)
        let moved = try await core.moveStudyLesson(id: shortcuts, module: "Dashboards")
        XCTAssertTrue(moved.boolValue)
        XCTAssertEqual(core.studyView.value.course(id: id)?.modules.last?.lessons.map(\.title), ["Layout", "Keyboard shortcuts"])
        _ = try await core.removeStudyLesson(id: shortcuts)
        let gone = try XCTUnwrap(core.studyView.value.course(id: id)?.deleted.first)
        XCTAssertEqual(gone.line, "From Dashboards")
        let restored = try await core.restoreStudyLesson(id: gone.id)
        XCTAssertTrue(restored.boolValue)
        XCTAssertEqual(core.studyView.value.course(id: id)?.deleted.count, 0)
        // Drag to reorder: a lesson to the top of its module, then the module to the top of the course; an Int32 crosses.
        let bottom = try XCTUnwrap(core.studyView.value.course(id: id)?.modules.last?.lessons.last).id
        let placed = try await core.placeStudyLesson(id: bottom, index: 0)
        XCTAssertTrue(placed.boolValue)
        XCTAssertEqual(core.studyView.value.course(id: id)?.modules.last?.lessons.map(\.title), ["Keyboard shortcuts", "Layout"])
        let first = try await core.placeStudyModule(courseId: id, module: "Dashboards", index: 0)
        XCTAssertTrue(first.boolValue)
        XCTAssertEqual(core.studyView.value.course(id: id)?.modules.first?.name, "Dashboards")
        XCTAssertEqual(StudyRules.shared.MOVE_UP, "Move up")
        XCTAssertEqual(StudyRules.shared.confirmDelete(title: "Layout"), "Delete \u{201C}Layout\u{201D}?")

        // Study fixes (3) slice 3: several lessons planned at once for a day picked past the week; [String] and an
        // optional epoch day cross, and Pick a day… is a chip whose key is never planned.
        let today = core.todayEpochDay()
        XCTAssertEqual(StudyRules.shared.planChips(today: today, plannedDay: nil).last?.key, StudyRules.shared.PICK_KEY)
        let ids = try XCTUnwrap(core.studyView.value.course(id: id)).modules.flatMap { $0.lessons.map(\.id) }
        let line = try await core.planStudyLessons(ids: ids, epochDay: KotlinLong(longLong: today + 20))
        XCTAssertEqual(line, "Planned \(ids.count) lessons for " + StudyRules.shared.plannedLabel(day: today + 20, today: today))
        let past = try await core.planStudyLessons(ids: ids, epochDay: KotlinLong(longLong: today - 1))
        XCTAssertNil(past)

        // Slice 2b part 2: THIS WEEK's rows cross with their state's name, and Start, Done and Undo take only Strings.
        _ = try await core.planStudyLessons(ids: ids, epochDay: nil)
        for key in ["eve", "night", "thu", "sat"] { _ = try await core.setStudySlot(courseId: id, key: key, on: true) }
        // Welcome was ticked today, so today's row can already read Done (when today has a session), and with a finish
        // date a week books only the plan's sessions: on a Monday the one session is today's, so no row may say Start.
        // Plan the open lesson onto the first row's day, which then always has a Start.
        let firstDay = try XCTUnwrap(core.studyView.value.course(id: id)?.week.first?.day)
        let open = try XCTUnwrap(core.studyView.value.course(id: id)).modules.flatMap { $0.lessons.filter { !$0.done }.map(\.id) }
        XCTAssertFalse(open.isEmpty)
        _ = try await core.planStudyLessons(ids: open, epochDay: KotlinLong(longLong: firstDay))
        let week = try XCTUnwrap(core.studyView.value.course(id: id)?.week)
        let row = try XCTUnwrap(week.first { $0.button == StudyWeekRules.shared.START })
        XCTAssertEqual(row.state.name, "START")
        XCTAssertEqual(row.button, StudyWeekRules.shared.START)
        // 2026-12-20 A5 (g08 3): the row's name and its second line (length, where) cross as Strings.
        XCTAssertFalse(row.title.isEmpty)
        XCTAssertTrue(row.compactSub.hasPrefix(row.dayLabel), row.compactSub)
        let started = try await core.startStudySession(key: row.key)
        XCTAssertTrue(started.boolValue)
        XCTAssertEqual(core.studyView.value.course(id: id)?.week.first { $0.key == row.key }?.state.name, "ON")
        let done = try await core.finishStudySession(key: row.key)
        XCTAssertTrue(done.line.hasPrefix("Ticked"))
        XCTAssertFalse(done.token.isEmpty)
        let undone = try await core.undoStudySessionDone(token: done.token)
        XCTAssertTrue(undone.boolValue)

        // Slice 2b rest: Today's nudge (optional; it shows only near a session) and its toggle cross; Not now and the
        // toggle take only Strings and a Bool.
        _ = core.today.value.studyNudge?.headline
        XCTAssertEqual(StudyNudgeRules.shared.TOGGLE, "Nudge me 10 minutes before")
        XCTAssertEqual(core.studyView.value.course(id: id)?.nudge, true)
        let off = try await core.setStudyNudge(courseId: id, on: false)
        XCTAssertTrue(off.boolValue)
        XCTAssertEqual(core.studyView.value.course(id: id)?.nudge, false)
        let away = try await core.putAwayStudyNudge(key: row.key)
        XCTAssertTrue(away.boolValue)

        // Slice 2b rest: the Sunday check-in (optional; Sunday evening to Monday noon only) and its toggle cross; Looks
        // good takes a String and says false for a key that isn't showing.
        _ = core.today.value.studyCheckin?.rows.first?.next
        XCTAssertEqual(StudyCheckinRules.shared.TOGGLE, "Sunday check-in")
        XCTAssertEqual(core.studyView.value.course(id: id)?.checkin, true)
        let checkinOff = try await core.setStudyCheckin(courseId: id, on: false)
        XCTAssertTrue(checkinOff.boolValue)
        XCTAssertEqual(core.studyView.value.course(id: id)?.checkin, false)
        let notShowing = try await core.seeStudyCheckin(key: StudyCheckinRules.shared.key(sunday: 1))
        XCTAssertFalse(notShowing.boolValue)

        // Slice 3 part 1: a screenshot's words (as Vision hands them) become outline lines for the field, as Strings.
        let scan = StudyScanRules.shared.scan(text: "Course content\nSection 1: Basics 0 / 1 | 5min\n1. Hello\n5min")
        XCTAssertTrue(scan.found)
        XCTAssertEqual(scan.outline, "Section 1: Basics\n1. Hello 5 min")
        XCTAssertEqual(StudyScanRules.shared.merge(field: "", scan: scan), scan.outline)
    }

    func testTripListsReachSwift() async throws {
        // Trip lists, slice 1: an item typed on the Mac lands on the list its words choose, the tab and filter cross
        // as Swift enums, and a tick reaches the view.
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "triplists-\(UUID().uuidString).db", deviceKey: nil
        )
        let y = Calendar.current.component(.year, from: Date()) + 1
        _ = try await core.addTrip(text: "Lisbon 3–6 Mar \(y)")
        let tripId = core.tripsView.value.rows[0].id
        XCTAssertEqual(core.tripListsView.value.first?.summary, TripListRules.shared.LISTS_EMPTY)
        let added = try await core.addTripItem(tripId: tripId, text: "pack 2 chargers", open: .buy)
        XCTAssertFalse(added.refused)
        XCTAssertEqual(added.list, .pack)
        XCTAssertEqual(added.line, "Added Chargers × 2 to To pack · Tech")
        _ = try await core.addTripItem(tripId: tripId, text: "kids outfits × 10", open: .pack)
        let v = try XCTUnwrap(core.tripListsView.value.first)
        XCTAssertEqual(v.groups(list: .pack, who: .kids).flatMap { $0.rows.map(\.text) }, ["Kids outfits", "Chargers"])
        let charger = try XCTUnwrap(v.tab(list: .pack).groups.last?.rows.first)
        let ticked = try await core.tickTripItem(id: charger.id, done: true)
        XCTAssertTrue(ticked.boolValue)
        XCTAssertEqual(core.tripListsView.value.first?.packed.line, "1 of 2")
    }

    func testTripGroupsReachSwift() async throws {
        // Trip lists editing, slice 4a: a thing moved to a new group, a group renamed and deleted with Undo, the order
        // set, and the preview the panel draws, all from Swift.
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "tripgroups-\(UUID().uuidString).db", deviceKey: nil
        )
        let y = Calendar.current.component(.year, from: Date()) + 1
        _ = try await core.addTrip(text: "Lisbon 3–6 Mar \(y)")
        let tripId = core.tripsView.value.rows[0].id
        _ = try await core.addTripItem(tripId: tripId, text: "passports", open: .pack)
        let odd = try await core.addTripItem(tripId: tripId, text: "Mr Wobbles", open: .pack)
        XCTAssertEqual(odd.askGroups, ["Documents"])
        let moved = try await core.moveTripItem(id: try XCTUnwrap(odd.id), group: "kids' bag")
        XCTAssertEqual(moved?.line, "Moved Mr Wobbles to Kids' bag")
        _ = try await core.renameTripGroup(tripId: tripId, list: .pack, old: "Kids' bag", name: "Toys")
        _ = try await core.editTripItem(id: try XCTUnwrap(odd.id), text: nil, qty: KotlinInt(int: 2), who: .kids)
        let groups = try XCTUnwrap(core.tripListsView.value.first).tab(list: .pack).groups
        XCTAssertEqual(groups.map(\.name), ["Documents", "Toys"])
        XCTAssertEqual(groups.last?.rows.first?.qty, "× 2")
        let preview = TripGroupRules.shared.preview(
            groups: groups, moves: [:], renames: ["Toys": "Games"], deleted: [], order: ["Games", "Documents"], added: [], listWire: "pack"
        )
        XCTAssertEqual(preview.map(\.name), ["Games", "Documents"])
        let del = try await core.deleteTripGroup(tripId: tripId, list: .pack, name: "Toys")
        XCTAssertEqual(del.line, "Deleted Toys · 1 thing moved to Other")
        let undone = try await core.undoTripGroupDelete(tripId: tripId, token: del.token)
        XCTAssertTrue(undone.boolValue)
        let ordered = try await core.setTripGroupOrder(tripId: tripId, list: .pack, names: ["Toys", "Documents"])
        XCTAssertTrue(ordered.boolValue)
        XCTAssertEqual(core.tripListsView.value.first?.tab(list: .pack).groups.map(\.name), ["Toys", "Documents"])
        // Slice 4b: a head dropped on another takes its place (the Mac's drag).
        XCTAssertEqual(TripGroupRules.shared.dropOn(names: ["Toys", "Documents"], dragged: "Documents", target: "Toys"), ["Documents", "Toys"])
    }

    func testTripListsStartFromLastTripReachSwift() async throws {
        // Trip lists, slice 2b: an empty trip offers the last trip's lists, and copying them crosses as Strings.
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "tripstart-\(UUID().uuidString).db", deviceKey: nil
        )
        let y = Calendar.current.component(.year, from: Date()) + 1
        _ = try await core.addTrip(text: "Porto 3–6 Mar \(y)")
        let porto = core.tripsView.value.rows[0].id
        _ = try await core.addTripItem(tripId: porto, text: "pack 2 chargers", open: .pack)
        _ = try await core.addTrip(text: "Rome 3–6 May \(y)")
        let rome = try XCTUnwrap(core.tripsView.value.rows.first { $0.id != porto }).id
        let from = try XCTUnwrap(core.tripListsView.value.first { $0.tripId == rome }?.startFrom)
        XCTAssertEqual(from.line, "Start from Porto trip")
        let copied = try await core.doCopyTripLists(fromTripId: from.sourceTripId, toTripId: rome)
        XCTAssertFalse(copied.refused)
        XCTAssertEqual(copied.line, "Copied 1 thing from Porto trip")
        XCTAssertEqual(core.tripListsView.value.first { $0.tripId == rome }?.packed.line, "0 of 1")
        let undone = try await core.undoTripListsCopy(token: copied.token)
        XCTAssertTrue(undone.boolValue)
    }

    func testTripTemplatesReachSwift() async throws {
        // Trip lists, slice 2e: a trip saved as a template is offered on the next one; Strings cross.
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "triptemplate-\(UUID().uuidString).db", deviceKey: nil
        )
        let y = Calendar.current.component(.year, from: Date()) + 1
        _ = try await core.addTrip(text: "Porto 3–6 Mar \(y)")
        let porto = core.tripsView.value.rows[0].id
        _ = try await core.addTripItem(tripId: porto, text: "pack 2 chargers", open: .pack)
        XCTAssertEqual(core.tripListsView.value.first { $0.tripId == porto }?.saveTemplate, "Save as a template for next time")
        let saved = try await core.saveTripTemplate(tripId: porto)
        XCTAssertEqual(saved.line, "Saved as a template · 1 thing")
        _ = try await core.addTrip(text: "Rome 3–6 May \(y)")
        let rome = try XCTUnwrap(core.tripsView.value.rows.first { $0.id != porto }).id
        let offer = try XCTUnwrap(core.tripListsView.value.first { $0.tripId == rome }?.startOptions.first)
        XCTAssertEqual(offer.line, "Start from your Porto template")
        let templateId = try XCTUnwrap(offer.templateId)
        let copied = try await core.startTripFromTemplate(templateId: templateId, toTripId: rome)
        XCTAssertEqual(copied.line, "Copied 1 thing from your Porto template")
        let forgot = try await core.forgetTripTemplate(templateId: templateId)
        XCTAssertTrue(forgot.boolValue)
    }

    func testTripSuggestionsReachSwift() async throws {
        // Trip lists, slice 3b: Obi's suggestions cross as Strings; a chip adds on a tap and Not now puts the rest away.
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "tripsuggest-\(UUID().uuidString).db", deviceKey: nil
        )
        let y = Calendar.current.component(.year, from: Date()) + 1
        _ = try await core.addTrip(text: "Porto 3–6 Mar \(y)")
        let porto = core.tripsView.value.rows[0].id
        let card = try XCTUnwrap(core.tripListsView.value.first?.suggestion(list: .pack))
        XCTAssertEqual(card.chips.first?.label, "Passports")
        let added = try await core.addTripSuggestions(tripId: porto, list: .pack, keys: ["pack:passports"])
        XCTAssertEqual(added.line, "Added Passports to To pack")
        let rest = try XCTUnwrap(core.tripListsView.value.first?.suggestion(list: .pack)).chips.map { $0.key }
        XCTAssertFalse(rest.contains("pack:passports"))
        let gone = try await core.dismissTripSuggestions(tripId: porto, keys: rest)
        XCTAssertTrue(gone.boolValue)
        XCTAssertTrue(core.tripListsView.value.first?.suggestion(list: .pack)?.chips.allSatisfy { !rest.contains($0.key) } ?? true)
    }

    func testTripGoingAndLeaveReachSwift() async throws {
        // Trip lists, slice 2d: who's going and the leave time cross as Strings and a Bool, and show in the header.
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "tripgoing-\(UUID().uuidString).db", deviceKey: nil
        )
        let y = Calendar.current.component(.year, from: Date()) + 1
        _ = try await core.addTrip(text: "Porto 3–6 Mar \(y)")
        let porto = core.tripsView.value.rows[0].id
        XCTAssertEqual(core.tripListsView.value.first?.needsSetUp, true)
        let going = try await core.setTripGoing(tripId: porto, goer: "me", on: true)
        XCTAssertTrue(going.boolValue)
        let saved = try await core.setTripLeave(tripId: porto, text: "6.30am")
        XCTAssertFalse(saved.refused)
        let v = try XCTUnwrap(core.tripListsView.value.first)
        XCTAssertTrue(v.dates.hasSuffix("· Just you"))
        XCTAssertTrue(v.countdown.contains("leave home 06:30"))
        XCTAssertEqual(v.leave, "06:30")
        XCTAssertEqual(v.whoFilters.count, 2)
        XCTAssertEqual(v.whoLabel(who: .partner), "Partner")
        XCTAssertNil(TripListRules.shared.readLeave(typed: "early"))
    }

    func testVaultReceiptReachesSwift() async throws {
        // Receipts → Vault: the preview's offer, Keep / Take out and Open the email reach the Mac (only Strings cross).
        XCTAssertEqual(VaultReceiptRules.shared.KEEP, "Keep in the Vault")
        XCTAssertEqual(DocumentRules.shared.kindOf(text: "TV receipt"), .receipt)
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "receipt-\(UUID().uuidString).db", deviceKey: nil
        )
        let kept = try await core.keepReceiptInVault(batchId: "nothing", key: "te1")
        XCTAssertNil(kept)
        let out = try await core.takeReceiptOutOfVault(key: "te1")
        XCTAssertNil(out)
        let open = try await core.vaultReceiptLink(docId: "nothing")
        XCTAssertEqual(open.problem, VaultReceiptRules.shared.GONE)
    }

    func testDocumentsReachSwift() async throws {
        // The Vault, slice 1: a typed document goes through the facade (only a String crosses) and its row, status
        // and the Vault's notice target reach the Mac.
        let rules = DocumentRules.shared
        XCTAssertEqual(rules.kindOf(text: "Theo passport"), .passport)
        XCTAssertEqual(DocumentsView.companion.EMPTY.summary, rules.EMPTY_LINE)
        // Week 6, A17: the add sheet draws no note (the page says it), and Your data says it in plain words.
        XCTAssertTrue(rules.addSheet(hint: rules.ADD_HINT).note.isEmpty)
        XCTAssertFalse(DatabaseProtectionRules.shared.macLine(protection: .encrypted).contains("SQLCipher"))
        XCTAssertEqual(NoticeTarget.vault.name, "VAULT")
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "docs-\(UUID().uuidString).db", deviceKey: nil
        )
        let y = Calendar.current.component(.year, from: Date()) + 5
        let bad = try await core.addDocument(text: "Passport 31 Feb \(y)")
        XCTAssertTrue(bad.refused)
        let added = try await core.addDocument(text: "Passport 123456789 expires 3 Mar \(y)")
        XCTAssertFalse(added.refused)
        XCTAssertTrue(added.line.hasPrefix("Added Passport · expires "), added.line)
        let row = core.documentsView.value.rows[0]
        XCTAssertEqual(row.title, "Passport")
        // Walk-through 2026-12-20 A11 (g22 8): what was kept is the kept row's own card's last line.
        XCTAssertEqual(added.id, row.id)
        XCTAssertTrue(DocumentRules.shared.ADDED_IN_ROW)
        XCTAssertEqual(DocumentRules.shared.rowSaid(said: added, rowId: row.id), added.card)
        // Walk-through 2026-12-27 A11 (g25 4): the card already says "Expires …", so its line says only the reminder.
        XCTAssertTrue(DocumentRules.shared.CARD_SAYS_EXPIRY_ONCE)
        XCTAssertEqual(added.card?.hasPrefix("Added · Navilife reminds you from "), true, added.card ?? "nil")
        XCTAssertNil(DocumentRules.shared.rowSaid(said: added, rowId: "another"))
        XCTAssertFalse(row.statusLit)
        XCTAssertTrue(row.status.hasSuffix(" left"), row.status)
        XCTAssertEqual(core.documentsView.value.pageLine, "1 document")
        XCTAssertEqual(core.documentsView.value.addHint, "Driving licence 12 Nov 2031")
        let removed = try await core.removeDocument(id: row.id)
        XCTAssertTrue(removed.boolValue)
        XCTAssertTrue(core.documentsView.value.rows.isEmpty)
    }

    func testDocumentFromSharedReachesSwift() async throws {
        // Screenshots and photos, slice 3: a picture's words that are a document offer a Vault row (only Strings
        // cross), Add writes its name and date, and the same words then say it's already there. Invented names only.
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "docshare-\(UUID().uuidString).db", deviceKey: nil
        )
        let y = (Calendar.current.component(.year, from: Date()) + 3) % 100
        let text = "PASSPORT\nGiven names / Prénoms (2)\nSAM\nDate of expiry / Date d'expiration (6)\n20 MAY /MAI \(y)"
        let offer = try await core.documentFromShared(text: text, subject: nil)
        XCTAssertNotNil(offer)
        XCTAssertTrue(offer?.line.hasPrefix(DocumentShareRules.shared.ACTION + " · Sam passport · expires ") ?? false, offer?.line ?? "")
        XCTAssertFalse(offer?.already ?? true)
        let added = try await core.addDocumentFromShared(text: text, subject: nil)
        XCTAssertNotNil(added?.id)
        XCTAssertFalse(added?.updated ?? true)
        let again = try await core.documentFromShared(text: text, subject: nil)
        XCTAssertTrue(again?.already ?? false)
        let none = try await core.documentFromShared(text: "Lunch with Alex at 12:30", subject: nil)
        XCTAssertNil(none)
        XCTAssertEqual(ScreenshotKind.document.label, "a document with an expiry date")
    }

    func testAboutYouReachesSwift() async throws {
        // About you (rule 13, slice 1): a line saved by its key and a child added (only Strings and an Int cross),
        // the view, Undo's text and Setup's fix reach the Mac. Invented names only.
        XCTAssertEqual(AboutYouView.companion.EMPTY.summary, AboutYouRules.shared.WELCOME)
        XCTAssertEqual(SetupFix.aboutYou.name, "ABOUT_YOU")
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "about-\(UUID().uuidString).db", deviceKey: nil
        )
        let saved = try await core.setAboutYouField(key: AboutYouFields.shared.PARTNER_NAME, text: "Sam")
        XCTAssertEqual(saved?.line, "Saved")
        let refused = try await core.setAboutYouField(key: AboutYouFields.shared.HOME, text: "<home>")
        XCTAssertEqual(refused?.refused, true)
        let added = try await core.addAboutYouChild(text: "Alex, U7, Oakfield School")
        XCTAssertEqual(added.line, "Added Alex · Under 7s · Oakfield School")
        let v = core.aboutYouView.value
        XCTAssertFalse(v.isEmpty)
        XCTAssertEqual(v.rows.first { $0.field == .partnerName }?.value, "Sam")
        // Walk-through week 5, A17: the partner is named, not "their" then "her".
        XCTAssertEqual(v.handleTitle, "Handle Sam's requests for me")
        XCTAssertEqual(v.watchLine, "On · Navilife flags what Sam asks you for in messages")
        XCTAssertEqual(v.children.map(\.name), ["Alex"])
        let gone = try await core.removeAboutYouChild(index: 0)
        XCTAssertEqual(gone.undo, "Alex, U7, Oakfield School")
        XCTAssertTrue(core.aboutYouView.value.children.isEmpty)
    }

    func testBinsReachSwift() async throws {
        // Bin days, slice 1: a typed bin is read by the core's rules, added through the facade (only a String crosses)
        // and the sheet's rows, Today's line and the heads-up's source reach the Mac.
        let rules = BinRules.shared
        let sat = CivilDate.shared.toEpochDay(year: 2026, month: 10, day: 10)
        let black = rules.read(text: "Black bin Tue fortnightly from 13 Oct", today: sat)
        XCTAssertEqual(black?.name, "Black bin")
        XCTAssertEqual(black?.weekday, 2)
        XCTAssertEqual(black?.everyWeeks, 2)
        XCTAssertEqual(black?.anchorDay, CivilDate.shared.toEpochDay(year: 2026, month: 10, day: 13))
        XCTAssertNil(rules.read(text: "Black bin", today: sat))
        XCTAssertEqual(NoticeSource.bins.label, "Bins out the night before")
        XCTAssertEqual(BinsView.companion.EMPTY.summary, rules.EMPTY_LINE)
        // Walk-through 2026-11-22 A15: the blank page says it once, with one button, no tiles or cards.
        XCTAssertTrue(BinsPageRules.shared.blank(view: BinsView.companion.EMPTY))
        XCTAssertEqual(BinsPageRules.shared.ADD_FIRST, "Add a bin")
        XCTAssertEqual(BinsPageRules.shared.page(view: BinsView.companion.EMPTY, today: sat).tileCount, 0)
        // Found and fixing week 10, A10 (g25 6): a card whose tile says none is left out on the Mac too.
        XCTAssertTrue(BinsPageRules.shared.cardLeftOut(view: BinsView.companion.EMPTY, card: BinsPageRules.shared.ONE_OFFS))
        XCTAssertFalse(BinsPageRules.shared.cardLeftOut(view: BinsView.companion.EMPTY, card: BinsPageRules.shared.SETTINGS))
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "bins-\(UUID().uuidString).db", deviceKey: nil
        )
        let added = try await core.addBin(text: "Food caddy every Tuesday")
        XCTAssertFalse(added.refused)
        XCTAssertTrue(added.line.hasPrefix("Added Food caddy · every Tuesday · next "))
        let refused = try await core.addBin(text: "the bins")
        XCTAssertTrue(refused.refused)
        let rows = core.binsView.value.rows
        XCTAssertEqual(rows.map(\.name), ["Food caddy"])
        XCTAssertEqual(rows.first?.line, "Every Tuesday")
        let removed = try await core.removeBin(id: rows[0].id)
        XCTAssertTrue(removed.boolValue)
        XCTAssertTrue(core.binsView.value.rows.isEmpty)
        // Slice 3: a one-off reaches the sheet's ONE-OFFS rows and the collection's note; Remove sends only the id.
        let tue13 = CivilDate.shared.toEpochDay(year: 2026, month: 10, day: 13)
        let move = BinMove(id: "m", binId: "b", fromDay: tue13, toDay: KotlinLong(longLong: tue13 + 1), council: false)
        let caddy = BinItem(id: "b", name: "Food caddy", weekday: 2, everyWeeks: 1, anchorDay: tue13, addedAtMs: 0, moves: [move],
                            councilAtMs: nil, typed: nil)
        XCTAssertEqual(rules.oneOffRows(bins: [caddy], today: sat).map(\.line), ["Wed 14 Oct instead of Tue 13 Oct"])
        XCTAssertEqual(rules.note(bin: caddy, day: tue13 + 1), "moved from Tue 13 Oct")
        XCTAssertTrue(core.binsView.value.oneOffs.isEmpty)
        let gone = try await core.removeBinMove(id: "nope")
        XCTAssertFalse(gone.boolValue)
        // Completeness: the reminder's time crosses as an Int32 and comes back as the sheet's line.
        let said = try await core.setBinReminder(minute: 20 * 60)
        XCTAssertEqual(said, "Reminder at 20:00 · on both devices")
        XCTAssertEqual(rules.remindLine(minute: 19 * 60), "Reminder the evening before at 19:00 · Today says it from 16:00")
        // Council dates: the council's calendar file crosses as a String; a non-calendar is refused with a plain line,
        // and "Use my own days" with nothing from the council says so.
        let notCal = try await core.useCouncilBins(text: "Date,Bin\n3 Nov,Black")
        XCTAssertTrue(notCal.refused)
        XCTAssertEqual(notCal.line, BinCouncilRules.shared.NOT_A_CALENDAR)
        XCTAssertNil(core.binsView.value.councilLine)
        XCTAssertTrue(core.binsView.value.helpLine.hasPrefix("For a Christmas week, add a one-off"))
        // Week 8, A15: Bins' help is behind the ⓘ; Use the council's dates leads its detail until they are in use.
        XCTAssertTrue(BinsPageRules.shared.info(view: core.binsView.value).contains(core.binsView.value.helpLine))
        XCTAssertTrue(BinsGold.shared.councilIsGold(view: core.binsView.value))
        XCTAssertFalse(BinsGold.shared.CLOSE_IS_GOLD || BinsGold.shared.CHOICE_IS_GOLD || BinsGold.shared.WARNING_IS_GOLD)
        let typed = try await core.useTypedBins()
        XCTAssertEqual(typed.line, BinCouncilRules.shared.NOTHING_TO_UNDO)
        XCTAssertEqual(BinCouncilRules.shared.names(summary: "Black bin and food caddy collection"), ["Black bin", "Food caddy"])
    }

    func testSchoolReachesSwift() {
        // School rhythm, slice 1: a typed line is read by the core's rules and the sheet's words reach the Mac (only
        // Strings cross from the sheet; the cover answer sends an id and a Bool).
        let rules = SchoolRules.shared
        let sat = CivilDate.shared.toEpochDay(year: 2026, month: 10, day: 10)
        let inset = rules.read(text: "INSET 27 Oct", today: sat)
        XCTAssertEqual(inset?.kind, .off)
        // Slice 2b(ii): the school's heads-ups are their own row in Notifications on the Mac too.
        XCTAssertEqual(NoticeSource.school.label, "School")
        XCTAssertTrue(rules.isDue(title: "Trip payment"))
        XCTAssertEqual(inset?.title, "INSET day")
        XCTAssertEqual(inset?.startDay, CivilDate.shared.toEpochDay(year: 2026, month: 10, day: 27))
        // Rule 13, release 2: the children and clubs come from About you (invented here).
        _ = Household.shared.useTyped(children: "Max, U7\nFelix, U10", clubs: "OTFC Lindenbrook United, HRFC")
        defer { _ = Household.shared.useTyped(children: "", clubs: "") }
        let pe = rules.read(text: "Max PE Tue", today: sat)
        XCTAssertEqual(pe?.kind, .weekly)
        XCTAssertEqual(pe.map { rules.addedLine(e: $0) }, "Added PE · every Tuesday · Max")
        XCTAssertNil(rules.read(text: "Half term", today: sat))
        XCTAssertFalse(rules.NOT_READ.isEmpty)
        XCTAssertEqual(rules.HOME_LABEL, "I'll work from home")
    }

    func testSchoolDayLinesReachSwift() {
        // School rhythm, slice 2: Today's header, the brief and the shutdown read SchoolLine's two Strings.
        let rules = SchoolRules.shared
        let pe = SchoolThing(id: "x", kind: .weekly, title: "PE", who: "Theo")
        XCTAssertEqual(rules.thingText(t: pe, kit: false), "Theo: PE")
        XCTAssertEqual(rules.thingText(t: pe, kit: true), "Theo: PE kit")
        XCTAssertEqual(rules.spokenThing(t: pe), "Theo has PE")
        let line = SchoolLine(text: "Theo: PE today", spoken: "School today: Theo has PE.")
        XCTAssertEqual(line.text, "Theo: PE today")
    }

    func testRecoveryKeyReachesSwift() async throws {
        // Recovery key, slice 3: the Mac's sheet makes a draft (six rows of four, three words to type back), saving
        // refuses words that don't match without sending anything, and Connect reads the typed words from a String.
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "recovery-\(UUID().uuidString).db", deviceKey: nil
        )
        let draft = core.makeRecoveryKey()
        XCTAssertEqual(draft.rows.count, 6)
        XCTAssertTrue(draft.rows.allSatisfy { $0.count == 4 })
        XCTAssertEqual(draft.rows.first?.first?.hasPrefix("1 "), true)
        XCTAssertEqual(draft.confirmLabels.count, 3)
        XCTAssertTrue(draft.confirmLabels.allSatisfy { $0.hasPrefix("Word ") })
        let saved = try await core.saveRecoveryKey(draft: draft, answers: ["zzzz", "zzzz", "zzzz"])
        XCTAssertFalse(saved.boolValue)
        XCTAssertEqual(core.recoveryKeyView.value?.problem, RecoveryKeyRules.shared.NOT_MATCHING)
        let offline = try await core.refreshRecoveryKey()
        XCTAssertEqual(offline.problem, RecoveryKeyRules.shared.NOT_CONNECTED)
        // One reason, in the row; Make greyed (walk-through week 8 A6).
        XCTAssertEqual(offline.line, RecoveryKeyRules.shared.NOT_CONNECTED_LINE)
        XCTAssertNil(offline.pageProblem)
        XCTAssertFalse(offline.canMake)
        // Week 10 A3 (g20 1): not a dead end, the button is "Connect this device" and can be pressed.
        XCTAssertEqual(offline.action, DeviceJoinRules.shared.CONNECT_DEVICE)
        XCTAssertTrue(offline.connectFirst)
        XCTAssertTrue(RecoveryKeyPageRules.shared.buttonEnabled(view: offline, busy: false))
        let rules = RecoveryKeyRules.shared
        XCTAssertEqual(rules.typedLine(text: ""), "Type the 24 words")
        XCTAssertFalse(rules.readable(text: "abandon ability"))
        // Week 8, A15: the help is behind the ⓘ, and Save is gold only once every word is typed.
        let page = RecoveryKeyPageRules.shared
        XCTAssertTrue(page.INFO.contains("away from both"))
        XCTAssertTrue(page.WORDS_NOTE.contains("Don't photograph them"))
        // Week 10 A3 slice 11: not connected, the card's button is "Connect this device", gold and pressable.
        XCTAssertTrue(page.makeIsGold(view: offline, saved: false))
        XCTAssertFalse(page.lineWarns(view: offline, saved: false))
        XCTAssertFalse(page.saveIsGold(answers: ["act", "", "zoo"], busy: false))
        XCTAssertTrue(page.saveIsGold(answers: ["act", "art", "zoo"], busy: false))
        // Week 9, A11 (g18 18): the word fields and a "don't match" line are one card on the 8/16 rhythm.
        XCTAssertTrue(page.FIELDS_IN_CARD)
        XCTAssertEqual(page.FIELD_CARD_PAD_DP, 16)
        XCTAssertEqual(page.FIELD_CARD_GAP_DP, 8)
        XCTAssertEqual(page.fieldCardLines(labels: ["Word 3"], problem: "No match"), ["Word 3", "No match"])
    }

    func testWatchLinkReachesSwift() {
        // Galaxy Watch, slice 1: Settings → Watch's rules reach the Mac (only Strings cross from the sheet).
        let rules = WatchLinkRules.shared
        XCTAssertEqual(rules.normaliseCode(raw: " 1234 5678 "), "12345678")
        XCTAssertNil(rules.normaliseCode(raw: "1234"))
        XCTAssertEqual(rules.showCode(code: "12345678"), "1234 5678")
        XCTAssertEqual(rules.refusal(reason: "wait"), rules.TOO_MANY)
        XCTAssertEqual(rules.linkedSummary(name: "Galaxy Watch"), "Linked Galaxy Watch")
        // Week 6, A17: where the code comes from is the link row's line, said once.
        XCTAssertEqual(rules.linkRow(linked: 1, problem: nil).line, rules.LINK_LINE)
        XCTAssertTrue(rules.LINK_LINE.contains("8-digit code"))
        // Week 10, A11 (g12 5): the card says what a linked watch does, not the rows again.
        XCTAssertTrue(rules.CARD_REPEATS_NO_ROW)
        XCTAssertEqual(rules.ONE_DOES, "Your watch shows Up next and takes Done")
        XCTAssertFalse(rules.MANY_DO.lowercased().contains("linked"))
    }

    func testKeepCallersRecordingsReachesSwift() {
        // Call assistant polish 8c: the "Keep callers' recordings" choice, its line and the summary's note.
        let rules = VoiceRecordingRules.shared
        // 2026-10-20: kept for the call log's 7 days after Done; Delete recording removes one sooner.
        XCTAssertEqual(rules.DEFAULT_KEEP_DAYS, 7)
        XCTAssertEqual(rules.KEEP_CHOICES.map { $0.int32Value }, [7, 0])
        XCTAssertEqual(rules.choiceLabel(days: 0), "Don't keep")
        XCTAssertEqual(rules.choiceLabel(days: 7), "7 days")
        XCTAssertTrue(rules.settingLine(days: 0).hasPrefix("Not kept"))
        XCTAssertEqual(rules.privacy(days: 7), rules.PRIVACY)
        XCTAssertEqual(rules.DELETE, "Delete recording")
        XCTAssertEqual(rules.DELETE_UNDO_MS, 5000)
    }

    func testSignInLineReachesSwift() {
        // Reliability first, item 2: the line Today shows for a sign-in on its last day, with Reconnect.
        let line = SignInLine(text: "Google sign-in ends tomorrow at 14:05 · Reconnect", detail: SignInRules.shared.PRODUCTION_HINT,
                              critical: false, provider: "google", account: "meka@gmail.com", editing: true, spoken: "")
        XCTAssertFalse(line.critical)
        XCTAssertTrue(line.detail.contains("#17"))
        XCTAssertEqual(SignInRules.shared.entityId(key: "accAbc"), "sign_in.accabc")
        XCTAssertEqual(NoticeSource.signIn.label, "Calendar sign-ins")
    }

    func testHealthReachesSwift() {
        // Reliability first, item 3: a row as the core makes it (the Mac's fixes: HealthSheetTests).
        let reconnect = HealthRow(key: "calendar:google:meka@gmail.com", title: "Calendar · Personal", line: "Google sign-in expired",
                                  state: .bad, fix: .reconnect, fixLabel: "Reconnect", provider: "google", account: "meka@gmail.com", editing: true, detail: nil, place: nil)
        XCTAssertTrue(reconnect.needsLook)
        XCTAssertEqual(reconnect.fix, .reconnect)
        let battery = HealthRow(key: "battery", title: "Battery", line: "Samsung may put Navilife to sleep",
                                state: .warn, fix: .battery, fixLabel: "Keep Navilife awake", provider: nil, account: nil, editing: false, detail: nil, place: nil)
        XCTAssertTrue(battery.needsLook)
        XCTAssertEqual(HealthRules.shared.TODAY_REFRESH_MS, 15 * 60_000)
    }

    func testSetupReachesSwift() {
        // Setup checklist: the Mac's own facts and a view as the core makes them (the Mac's buttons: SetupSheetTests).
        let device = SetupDevice(mac: true, notificationsAllowed: KotlinBoolean(bool: true), batteryExempt: nil,
                                 notificationAccess: nil, callRoleHeld: nil, people: nil, watch: nil)
        let facts = SetupFacts(device: device, connected: true, server: nil, accounts: nil, signIns: [], ai: nil,
                               callAssistantOn: false, voiceMessageSeen: false, voiceChosen: nil,
                               homePlace: "Oakfield", workPlace: "Riverside", nowMs: 0)
        let view = SetupRules.shared.view(f: facts)
        let role = view.steps.first { $0.key == "calls.role" }
        XCTAssertEqual(role?.state, .elsewhere)
        XCTAssertEqual(role?.line, SetupRules.shared.ON_THE_FOLD)
        XCTAssertEqual(view.steps.first { $0.key == "calls.on" }?.fix, .work)
        XCTAssertTrue(SetupRules.shared.cardShown(view: view, hiddenOnDay: nil, today: 1))
        XCTAssertFalse(SetupRules.shared.cardShown(view: view, hiddenOnDay: KotlinLong(longLong: 1), today: 1))
    }

    func testMacNotificationsReachSwift() {
        // Notifications never seen, the Mac's half: Health's row, the sheet's off line and Send a test.
        let off = MacNotifyRules.shared.health(allowed: false, macOff: false, lastPostMs: 0)
        XCTAssertTrue(off.mac)
        XCTAssertFalse(off.allowed)
        XCTAssertTrue(MacNotifyRules.shared.health(allowed: true, macOff: true, lastPostMs: 1).phoneOff)
        XCTAssertNotNil(MacNotifyRules.shared.offLine(allowed: false, macOff: false))
        XCTAssertNil(MacNotifyRules.shared.offLine(allowed: true, macOff: false))
        XCTAssertFalse(MacNotifyRules.shared.testSending().done)
        let shown = MacNotifyRules.shared.testView(shown: true)
        XCTAssertEqual(shown.localLine, "On this Mac · arrived ✓")
        XCTAssertEqual(shown.localOk?.boolValue, true)
        XCTAssertEqual(MacNotifyRules.shared.TEST_TITLE, "Navilife test · from this Mac")
    }

    func testMailAccountsReachSwift() async throws {
        // Inbox autopilot, slice 1: the Mail sheet's rows and label chips come from the core; an unconnected core has
        // no server to ask, so Mail says it couldn't reach it (nil).
        let rules = MailAccountRules.shared
        let v = rules.view(accounts: [
            MailAccountFacts(provider: "gmail", email: "shop@example.com", status: "ok", lastSyncAtMs: nil, label: "BUSINESS", sorted: ["NEEDS_YOU": KotlinInt(int: 2)], wouldTidy: ["ARCHIVE": KotlinInt(int: 3)], why: nil, inboxTotal: nil, inboxUnread: nil),
            MailAccountFacts(provider: "gmail", email: "alex@example.com", status: "needs_reconnect", lastSyncAtMs: nil, label: nil, sorted: nil, wouldTidy: nil, why: nil, inboxTotal: nil, inboxUnread: nil),
        ], nowMs: 0)
        XCTAssertEqual(v.rows.map(\.title), ["Personal · Gmail", "Business · Gmail"])
        XCTAssertTrue(v.rows[0].needsReconnect)
        // Found and fixing week 8, A4 (g7a 2): the Outlook card is "Outlook", never "Outlook · Outlook".
        XCTAssertEqual(rules.title(label: .outlook, provider: MailProviders.shared.OUTLOOK), "Outlook")
        // Slice 2a: a sorted account's inbox counts.
        XCTAssertNil(v.rows[0].sortedLine)
        XCTAssertEqual(v.rows[1].sortedLine, "In the inbox · 2 need you")
        // Slice 3a: Autopilot's dry run.
        XCTAssertNil(v.rows[0].tidyLine)
        XCTAssertEqual(v.rows[1].tidyLine, "Autopilot, dry run · would tidy 3 · 3 notifications and promos archived · nothing moved yet")
        XCTAssertEqual(MailSortRules.shared.sort(f: MailSortFacts(fromAddress: "x@gov.uk", fromName: nil, subject: nil, labels: [], listUnsubscribe: nil, listId: nil)).sort, MailSort.needsYou)
        XCTAssertEqual(v.toConnect, "Still to connect: Outlook")
        // Week 9 A11 (g02 7): "Still to connect…" and the Connect pills are one raised card while something is connected.
        XCTAssertTrue(MailAccountRules.shared.connectCardShown(v: v))
        XCTAssertEqual(MailAccountRules.shared.CONNECT_CARD_PAD_DP, 16)
        XCTAssertEqual(MailAccountRules.shared.CONNECT_CARD_GAP_DP, 8)
        XCTAssertEqual(rules.LABELS.map(\.label), ["Personal", "Business", "Outlook"])
        XCTAssertEqual(v.connects.map(\.label), ["Connect Gmail", "Connect Outlook"])
        // Walk-through 2026-12-01 A16: with accounts connected neither Connect is filled gold; with none, only Gmail.
        XCTAssertEqual(v.connects.map(\.gold), [false, false])
        XCTAssertEqual(rules.view(accounts: [], nowMs: 0).connects.map(\.gold), [true, false])
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "mail-\(UUID().uuidString).db", deviceKey: nil
        )
        let mail = try await core.mailAccounts()
        XCTAssertNil(mail)
        // Slice 1b: Disconnect offline says nothing changed; Setup's Mail step; a mail sign-in's line on Today.
        let gone = try await core.disconnectMail(provider: "gmail", email: "alex@example.com")
        XCTAssertNil(gone)
        // Completeness: Delete mail data offline changes nothing either.
        let wiped = try await core.disconnectMailAndDeleteData(provider: "gmail", email: "alex@example.com")
        XCTAssertNil(wiped)
        XCTAssertTrue(rules.deletedLine(provider: "gmail", email: "alex@example.com").contains("deleted its mail data"))
        XCTAssertEqual(rules.setupStep(accounts: [], nowMs: 0).fix, SetupFix.mail)
        XCTAssertTrue(rules.disconnectAsk(row: v.rows[1]).hasPrefix("Disconnect Business · Gmail"))
        XCTAssertTrue(MailProviders.shared.isMail(provider: "outlook_mail"))
        // Slice 3b-2: Autopilot's switch (its panel from the core) and the switch and Undo offline.
        let panel = MailAutopilotPanelRules.shared.panel(setting: MailAutopilotSetting(on: true, changedAtMs: nil, markRead: true, readerMarksRead: false), paused: false)
        XCTAssertEqual(panel.action, MailAutopilotPanelRules.shared.TURN_OFF)
        // Quality gate slice 32: the short line on the card, the full one behind How it works; narrow stacks the button.
        XCTAssertEqual(panel.shortLine, MailAutopilotPanelRules.shared.ON_SHORT)
        XCTAssertTrue(MailAutopilotPanelRules.shared.hasMore(short: panel.shortLine, full: panel.line))
        XCTAssertTrue(MailAutopilotPanelRules.shared.stacked(widthDp: 300))
        XCTAssertFalse(MailAutopilotPanelRules.shared.stacked(widthDp: 600))
        XCTAssertTrue(v.rows.allSatisfy { $0.tidies.isEmpty })
        let switched = try await core.setMailAutopilot(on: false)
        XCTAssertTrue(switched.line.hasPrefix("Autopilot is off"))
        XCTAssertNil(switched.view)
        let undo = try await core.undoMailTidy(id: "nothing")
        XCTAssertEqual(undo.line, "This can't be undone")
        // Slice 5a: Unsubscribe on an unknown sender answers offline.
        let unsub = try await core.unsubscribeMailSender(id: "nothing")
        XCTAssertEqual(unsub.line, MailSenderPanelRules.shared.UNKNOWN)
        // Completeness: a sender rule on an unknown sender answers offline too.
        let rule = try await core.setMailSenderRule(id: "nothing", rule: "KEEP")
        XCTAssertEqual(rule.line, MailSenderPanelRules.shared.UNKNOWN)
        // Slice 10b: Always tidy on an unknown card answers offline too.
        let tidy = try await core.alwaysTidyMailItem(id: "nothing")
        XCTAssertEqual(tidy, MailNeedsRules.shared.UNKNOWN)
        // Slice 4: "Archived for you" — nothing tidied, no card; Got it and its Undo answer offline.
        XCTAssertNil(core.archivedForYou.value)
        let seen = try await core.seenArchivedForYou()
        XCTAssertEqual(seen, ArchivedForYouRules.shared.GOT_IT_LINE)
        try await core.undoSeenArchivedForYou()
        XCTAssertNil(core.archivedForYou.value)
        let batch = MailTidyBatch(id: "t1", atMs: 1_000, account: "Personal", summary: "Tidied 5 emails · Personal",
                                  detail: "3 newsletters → Navilife/Newsletters · 2 receipts and orders → Navilife/Receipts", count: 5,
                                  undoAskedAtMs: nil, undoneAtMs: nil, undoNote: nil,
                                  kinds: [MailTidy.newsletter: KotlinInt(int: 3), MailTidy.receipt: KotlinInt(int: 2)],
                                  backlog: false, junk: false, receiptsPence: nil, receiptsPriced: 0, merchants: [], accountKey: nil, emails: [], emailAsks: [], emailDone: [])
        XCTAssertEqual(ArchivedForYouRules.shared.headline(batches: [batch]), "Tidied 5 · 3 newsletters · 2 receipts and orders")
        // Slice 5b: an unsubscribed sender's later mail goes to Trash, counted with the rest.
        let trashed = MailTidyBatch(id: "t2", atMs: 2_000, account: "Personal", summary: "Tidied 2 emails · Personal",
                                    detail: "2 from unsubscribed senders → Trash", count: 2,
                                    undoAskedAtMs: nil, undoneAtMs: nil, undoNote: nil,
                                    kinds: [MailTidy.trash: KotlinInt(int: 2)], backlog: false, junk: false,
                                    receiptsPence: nil, receiptsPriced: 0, merchants: [], accountKey: nil, emails: [], emailAsks: [], emailDone: [])
        XCTAssertEqual(ArchivedForYouRules.shared.headline(batches: [trashed]), "Tidied 2 · 2 from blocked or unsubscribed senders")
        XCTAssertEqual(MailTidy.trash.destination, "→ Trash")
        // Slice 3c: the daily Junk review's tidy reads the same way.
        let junk = MailAutopilotRules.shared.readBatch(id: "t3", f: MailJunkRules.shared.batchFields(atMs: 3_000, account: "Personal",
                                                       counts: [MailTidy.junkTrash: KotlinInt(int: 2), MailTidy.rescue: KotlinInt(int: 1)]))
        XCTAssertEqual(junk?.summary, "Junk checked · 2 to Trash · 1 rescued · Personal")
        XCTAssertEqual(junk?.junk, true)
        XCTAssertEqual(MailTidy.rescue.destination, "→ inbox, flagged")
        // Slice 5c: no not-opened senders, no offer; its answers still say something offline.
        XCTAssertNil(core.mailUnopened.value)
        let none = try await core.unsubscribeUnopened()
        XCTAssertEqual(none, MailUnopenedRules.shared.NONE_LEFT)
        let kept = try await core.keepMailSender(id: "nothing")
        XCTAssertEqual(kept, MailSenderPanelRules.shared.UNKNOWN)
        let notNow = try await core.notNowUnopened()
        XCTAssertEqual(notNow, MailUnopenedRules.shared.NOT_NOW_LINE)
        try await core.undoUnopened()
        XCTAssertNil(core.mailUnopened.value)
        XCTAssertEqual(MailUnopenedRules.shared.headline(n: 11), "Unsubscribe from 11?")
        XCTAssertEqual(MailUnopenedRules.shared.unsubscribeLabel(n: 11), "Unsubscribe from 11")
        XCTAssertEqual(MailUnopenedRules.shared.showAllLabel(n: 31), "Show all 31")
        // Slice 6a: no email needs him, no card; Done and Snooze on an unknown id say so.
        XCTAssertNil(core.mailNeeds.value)
        let unknownDone = try await core.doneMailItem(id: "nothing")
        XCTAssertEqual(unknownDone, MailNeedsRules.shared.UNKNOWN)
        let unknownSnooze = try await core.snoozeMailItem(id: "nothing")
        XCTAssertEqual(unknownSnooze, MailNeedsRules.shared.UNKNOWN)
        // Slice 6b-1: Task and Waiting for on an unknown id say so too.
        let unknownTask = try await core.taskFromMailItem(id: "nothing")
        XCTAssertEqual(unknownTask, MailNeedsRules.shared.UNKNOWN)
        let unknownWaiting = try await core.waitingFromMailItem(id: "nothing")
        XCTAssertEqual(unknownWaiting, MailNeedsRules.shared.UNKNOWN)
        // Week board item (5): To a day… on an unknown id says so; the days and the label reach Swift.
        let unknownToDay = try await core.mailToDay(id: "nothing", day: 0)
        XCTAssertEqual(unknownToDay, MailNeedsRules.shared.UNKNOWN)
        XCTAssertEqual(core.boardFeedDays().first?.label, "Today")
        XCTAssertEqual(BoardFeedRules.shared.TO_DAY, "To a day…")
        // Walk-through 2026-12-20 A14 (g01 10): To a day… and Not today are slim pills on the Mac too.
        XCTAssertTrue(TextActionShape.shared.isPill(label: BoardFeedRules.shared.TO_DAY))
        XCTAssertTrue(TextActionShape.shared.isPill(label: MailMomentRules.shared.NOT_TODAY))
        XCTAssertFalse(TextActionShape.shared.PILL_IS_GOLD)
        // A14 (g17 14): the checklist's Shop mode and Untick all, and Your team's Whole day ›.
        XCTAssertTrue(TextActionShape.shared.isPill(label: ShopModeRules.shared.OPEN))
        XCTAssertTrue(TextActionShape.shared.isPill(label: ChecklistRules.shared.UNTICK_ALL))
        XCTAssertTrue(TextActionShape.shared.isPill(label: TeamSimplerRules.shared.WHOLE_DAY))
        // Walk-through 2026-12-20 A14 (g08 10, g15 11): a lesson's Delete and Forget all are red.
        XCTAssertTrue(TextActionShape.shared.isDestructive(label: StudyRules.shared.DELETE))
        XCTAssertTrue(TextActionShape.shared.isDestructive(label: CompanionMemoryRules.shared.FORGET_ALL))
        XCTAssertFalse(TextActionShape.shared.isDestructive(label: StudyRules.shared.MARK_DONE))
        // Item (5) part 2: To a day… on an unknown Discord post says so; the chip's words reach Swift.
        let unknownIdea = try await core.discordIdeaToDay(postId: "nothing", day: 0)
        XCTAssertEqual(unknownIdea, DiscordRules.shared.CANT_KEEP)
        XCTAssertEqual(DiscordRules.shared.ON_WEEK_CHIP, "On your week")
        // Item (5) part 3: To a day… on an unknown Needs you task says so; the chips start tomorrow.
        let unknownNeeds = try await core.needsYouToDay(taskId: "nothing", day: 0)
        XCTAssertEqual(unknownNeeds, BoardFeedRules.shared.CANT_MOVE)
        XCTAssertEqual(core.needsYouFeedDays().first?.label, "Tomorrow")
        // Item (5) part 4: To a day… on an unknown school date or birthday says so; nothing to undo.
        let unknownDate = try await core.schoolDateToDay(itemId: "nothing", day: 0)
        XCTAssertEqual(unknownDate, BoardFeedRules.shared.DATE_UNKNOWN)
        let unknownGift = try await core.giftToDay(occasionId: "nothing", day: 0)
        XCTAssertEqual(unknownGift, BoardFeedRules.shared.DATE_UNKNOWN)
        XCTAssertTrue(core.dateFeedDays(date: 0).isEmpty)
        // Item (6): Plan your week with nothing to place offers no Accept, and Accept moves nothing; its words reach Swift.
        let plan = try await core.planWeek()
        XCTAssertTrue(plan.rows.isEmpty)
        XCTAssertFalse(plan.canAccept)
        XCTAssertEqual(plan.leftLine, PlanWeekRules.shared.NOTHING_LEFT)
        XCTAssertEqual(PlanWeekRules.shared.STEPS.count, 4)
        // Item (8), the Friday review: no review yet, so nothing carries into the plan; the review's words reach Swift.
        XCTAssertNil(plan.carryLine)
        XCTAssertEqual(BoardReviewRules.shared.REVIEW, "Review the week")
        XCTAssertFalse(core.reflectionView.value.board.line.isEmpty)
        let accepted = try await core.acceptWeekPlan(plan: plan.chooseDay(taskId: "nothing", day: -1))
        XCTAssertNil(accepted)
        let undidPlan = try await core.undoWeekPlan()
        XCTAssertFalse(undidPlan.boolValue)
        // Item (6) part 2: "plan my week" said to Obi on the Mac opens Plan your week; the card's words reach Swift.
        // Since Ada plans with you part 1 slice 2 he drafts the week first, says what he drafted, then opens it.
        let planAsked = TalkFlow.shared.heard(s: TalkFlow.shared.start().session, utterance: "plan my week",
                                              places: TalkOpenRules.shared.MAC)
        XCTAssertTrue(planAsked.effects.first is TalkEffectDraftWeek)
        let planSaid = TalkFlow.shared.drafted(s: planAsked.session, line: "I've drafted your week on the Board.")
        XCTAssertEqual((planSaid.effects.first as? TalkEffectSpeak)?.text, "I've drafted your week on the Board.")
        XCTAssertEqual((TalkFlow.shared.spoke(s: planSaid.session).effects.last as? TalkEffectOpen)?.place, TalkPlace.planWeek)
        XCTAssertFalse(PlanWeekNudgeRules.shared.OPENING.isEmpty)
        XCTAssertTrue(PlanWeekNudgeRules.shared.isRequest(q: "let's plan next week"))
        XCTAssertEqual(PlanWeekNudgeRules.shared.YES, "Plan now")
        // Slice 6b-2a: Reply, sent by the server only after Send.
        let unknownReply = try await core.replyToMailItem(id: "nothing", text: "Yes")
        XCTAssertEqual(unknownReply, MailNeedsRules.shared.UNKNOWN)
        XCTAssertEqual(MailNeedsRules.shared.replyProblem(text: "  "), MailNeedsRules.shared.REPLY_EMPTY)
        XCTAssertNil(MailNeedsRules.shared.replyProblem(text: "Yes, I can take them."))
        // Slice 6b-2b: Draft it on an unknown id says so and brings no text; the editor's rules reach Swift.
        let unknownDraft = try await core.draftMailReply(id: "nothing")
        XCTAssertNil(unknownDraft.text)
        XCTAssertEqual(unknownDraft.line, MailNeedsRules.shared.UNKNOWN)
        XCTAssertTrue(MailDraftRules.shared.canDraft(editor: "", lastDraft: nil))
        XCTAssertFalse(MailDraftRules.shared.canDraft(editor: "My words", lastDraft: "Draft"))
        XCTAssertEqual(MailDraftRules.shared.label(editor: ""), MailDraftRules.shared.DRAFT)
        XCTAssertNil(MailDraftRules.shared.check(raw: "See https://example.com"))
        // Email triage completeness: Send all on unknown ids writes nothing; its rules reach Swift.
        let unknownAll = try await core.replyToMailItems(ids: ["nothing", "nada"], texts: ["Yes", "No"])
        XCTAssertEqual(unknownAll, MailNeedsRules.shared.UNKNOWN)
        XCTAssertNil(MailSendAllRules.shared.draftLabel(rows: 1))
        XCTAssertEqual(MailSendAllRules.shared.draftLabel(rows: 3), "Draft replies to 3")
        XCTAssertTrue(MailSendAllRules.shared.easy(text: "Thanks, sorted."))
        XCTAssertNil(MailSendAllRules.shared.sendAll(rows: [], texts: ["a": "Yes"]))
        // Walk-through 2026-12-06 A15: the AI's draft line sits behind "No drafts ⓘ", only while the AI can't draft.
        XCTAssertEqual(MailSendAllRules.shared.aiInfoLabel(aiDown: true), "No drafts ⓘ")
        XCTAssertNil(MailSendAllRules.shared.aiInfoLabel(aiDown: false))
        XCTAssertEqual(AiFeatureRules.shared.infoSpoken(feature: .drafts), "Without Navilife's AI: Drafted replies")
        XCTAssertFalse(AiGold.shared.WARNING_IS_GOLD || AiGold.shared.BAR_IS_GOLD)
        try await core.undoMailItem()
        XCTAssertNil(core.mailNeeds.value)
        XCTAssertEqual(MailNeedsRules.shared.headline(n: 3), "3 emails need you")
        XCTAssertEqual(MailNeedsRules.shared.cleanPreview(raw: "Tom &amp; Jerry"), "Tom & Jerry")
        // Slice 6b-3: nothing to chase, no card; Send, Got it and Not yet on an unknown id say so.
        XCTAssertNil(core.mailChases.value)
        let unknownChase = try await core.chaseMailItem(id: "nothing", text: "Any news?")
        XCTAssertEqual(unknownChase, MailChaseRules.shared.UNKNOWN)
        let unknownGot = try await core.gotMailChase(id: "nothing")
        XCTAssertEqual(unknownGot, MailChaseRules.shared.UNKNOWN)
        let unknownNotYet = try await core.notYetMailChase(id: "nothing")
        XCTAssertEqual(unknownNotYet, MailChaseRules.shared.UNKNOWN)
        // Follow-up radar, slice 5: the AI's chase on an unknown id brings no text; its rules reach Swift.
        let unknownChaseDraft = try await core.draftMailChase(id: "nothing")
        XCTAssertNil(unknownChaseDraft.text)
        XCTAssertEqual(unknownChaseDraft.line, MailChaseRules.shared.UNKNOWN)
        XCTAssertTrue(MailChaseDraftRules.shared.canDraft(editor: "Plain", plain: "Plain", lastDraft: nil))
        XCTAssertFalse(MailChaseDraftRules.shared.canDraft(editor: "My words", plain: "Plain", lastDraft: "AI"))
        XCTAssertEqual(MailChaseDraftRules.shared.label(editor: "AI", lastDraft: "AI"), MailChaseDraftRules.shared.AGAIN)
        try await core.undoMailChase()
        XCTAssertEqual(MailChaseRules.shared.headline(n: 2), "2 to chase by email")
        XCTAssertEqual(MailChaseRules.shared.draft(from: "Sam Taylor", shownName: nil),
                       "Hi Sam,\n\nJust checking in on this — is there any news?\n\nThanks")
        // Renewals from your mail: nothing found, no card; Add and Not needed on an unknown id say so.
        XCTAssertNil(core.mailFinds.value)
        let unknownAdd = try await core.addMailFind(id: "nothing")
        XCTAssertEqual(unknownAdd, MailRenewalRules.shared.UNKNOWN)
        let unknownDismiss = try await core.notNeededMailFind(id: "nothing")
        XCTAssertEqual(unknownDismiss, MailRenewalRules.shared.UNKNOWN)
        try await core.undoMailFind()
        XCTAssertEqual(MailRenewalRules.shared.headline(n: 1), "1 to add to Renewals · nothing goes on until you tap Add")
        // Slice 2: promises share the card.
        XCTAssertEqual(MailRenewalRules.shared.headline(renewals: 0, promises: 2), "2 to add to Waiting for · nothing goes on until you tap Add")
        XCTAssertEqual(MailPromiseRules.shared.TITLE, "Promises from your mail")
        // Scheduling assistant, slice 1: an email asking to meet offers Suggest times; the times are worked out on the Mac.
        XCTAssertTrue(MeetingRequestRules.shared.asks(subject: "Catch up?", preview: "Can we meet next week?"))
        XCTAssertFalse(MeetingRequestRules.shared.asks(subject: "Invitation: Weekly sync", preview: nil))
        XCTAssertEqual(MeetingRequestRules.shared.SUGGEST, "Suggest times")
        let noTimes = try await core.suggestMeetingTimes(id: "nothing")
        XCTAssertNil(noTimes.text)
        XCTAssertEqual(noTimes.line, MeetingRequestRules.shared.UNKNOWN)
        // Scheduling assistant, slice 2: their pick is booked on his tap; an unknown email books nothing.
        XCTAssertEqual(MeetingPickRules.shared.BOOK, "Book it")
        let unknownBooking = try await core.bookMeetingPick(id: "nothing")
        XCTAssertEqual(unknownBooking, MailNeedsRules.shared.UNKNOWN)
        // Slice 3: an answer turning the times down reads the same on the Mac.
        XCTAssertTrue(MeetingPickRules.shared.declines(text: "None of those work for me, sorry"))
        XCTAssertEqual(MeetingPickRules.shared.declinedLine(from: "Sam Taylor"), "Sam can't make the times you offered · Suggest times finds others")
        // Follow-up radar: his emails with no reply share the card.
        XCTAssertEqual(MailFollowUpRules.shared.TITLE, "No reply yet")
        // Follow-up radar, slice 3: per-person waits.
        XCTAssertEqual(MailFollowUpRules.shared.waitPill(days: 7), "Wait 1 week ▾")
        XCTAssertEqual(MailFollowUpRules.shared.waitChoices(who: "Sam", current: 3).filter { $0.chosen }.map { $0.days }, [3])
        XCTAssertEqual(MailRenewalRules.shared.headline(renewals: 0, promises: 0, followUps: 1), "1 email with no reply · nothing goes on Waiting for until you tap Add")
        // Slice 4: Mail → Chase waits — nobody set yet, and an unknown person changes nothing.
        let waits = try await core.followUpWaitsPanel()
        XCTAssertEqual(waits.title, FollowUpWaitsRules.shared.TITLE)
        XCTAssertTrue(waits.rows.isEmpty)
        // Found and fixing week 10, A10 (g03 5): with nobody set and nothing just changed, the card is its head alone.
        XCTAssertFalse(FollowUpWaitsRules.shared.bodyShown(panel: waits, said: nil, canUndo: false))
        XCTAssertTrue(FollowUpWaitsRules.shared.bodyShown(panel: waits, said: nil, canUndo: true))
        XCTAssertTrue(FollowUpWaitsRules.shared.HEAD_IS_CARD_TOP)
        let unknownWait = try await core.changeFollowUpWait(waitId: "fwnobody", days: 7)
        XCTAssertEqual(unknownWait, MailRenewalRules.shared.UNKNOWN)
        let noWaitUndo = try await core.undoFollowUpWaitChange()
        XCTAssertNil(noWaitUndo)
        // Life audit, slice 2: the review reads (nil until mail is connected); the closed card's words.
        let audit = try await core.lifeAuditReview()
        XCTAssertEqual(audit?.lines.count ?? 5, 5)
        XCTAssertEqual(LifeAuditReviewRules.shared.OPEN, "Review")
        XCTAssertEqual(LifeAuditReviewRules.shared.summary(subs: 0, onYou: 0, bills: 0, toAdd: 0), "Nothing needs you from 60 days of mail ✓")
        // Slice 7: the ten-minute inbox — no email, no card; a session over nothing ends "Inbox clear"; the time's key.
        XCTAssertNil(core.mailMoment.value)
        try await core.startMailMoment()
        XCTAssertEqual(core.mailMomentSession.value?.line, MailMomentRules.shared.CLEAR_LINE)
        XCTAssertNil(core.mailMomentSession.value?.row)
        try await core.skipMailMoment(id: "nothing")
        try await core.endMailMoment()
        XCTAssertNil(core.mailMomentSession.value)
        let morning = try await core.mailMomentTimeKey()
        XCTAssertEqual(morning, "morning")
        let evening = try await core.setMailMomentTimeKey(key: "evening")
        XCTAssertEqual(evening, "Ten-minute inbox · evenings from 20:00")
        let notToday = try await core.notTodayMailMoment()
        XCTAssertEqual(notToday, MailMomentRules.shared.PUT_OFF_LINE)
        try await core.undoMailMoment()
        XCTAssertEqual(MailMomentRules.shared.headline(n: 6), "6 need you · 2 min each")
        XCTAssertEqual(MailMomentTime.companion.of(key: "off"), MailMomentTime.off)
        XCTAssertEqual(MailMomentRules.shared.settingLine(time: MailMomentTime.morning),
                       "Mornings from 08:00 · Needs you offers a few minutes to clear what needs you")
    }

    /// The Done pill on Needs you cards (Meka, 2026-10-20 17:33): the Mac draws it from the core's numbers.
    func testDonePillSpecReachesSwift() {
        let spec = DonePillSpec.shared
        XCTAssertLessThanOrEqual(spec.HEIGHT_DP, 36)
        XCTAssertGreaterThanOrEqual(spec.TOUCH_DP, 48)
        XCTAssertEqual(spec.scale(pressed: true, reduced: false), 0.96, accuracy: 0.001)
        XCTAssertEqual(spec.scale(pressed: true, reduced: true), 1, accuracy: 0.001)
        XCTAssertEqual(spec.flashMs(reduced: true), 0)
    }

    /// The orb speed pass (Meka, 2026-10-20 19:57): the hello starts during the entrance and a click skips the rest.
    func testHelloStartsDuringTheEntranceAndAClickSkipsIt() {
        let e = HelloEntrance.shared
        XCTAssertLessThanOrEqual(e.GREET_AT, e.GREET_MAX_MS)
        XCTAssertLessThan(e.GREET_AT, e.REFORM_AT)
        XCTAssertEqual(e.tapThrough(kind: .big, t: 500, reduced: false)?.int64Value, e.BIG_MS)
        XCTAssertNil(e.tapThrough(kind: .big, t: e.BIG_MS, reduced: false))
        XCTAssertEqual(TalkEndpoint.shared.PAUSE_MS, 600)
    }

    /// The orb speed pass, slice 2: a turn's trace from Swift, times only, and the store reads back what it wrote.
    func testATurnsTraceSplitsTheWaitAndKeepsNumbersOnly() {
        let w = TurnStopwatch(kind: .talk, startMs: 0)
        w.sent(now: 100)
        w.firstPiece(now: 1_300)
        w.clip(now: 1_300, tookMs: 0, audio: true)
        guard let t = w.finish(wallStartMs: 0) else { return XCTFail("no trace") }
        XCTAssertEqual(t.toVoiceMs?.int64Value, 1_300)
        XCTAssertEqual(t.toFirstPieceMs?.int64Value, 1_200)
        let rules = TurnSpeedRules.shared
        XCTAssertEqual(rules.decode(text: rules.encode(traces: [t])), [t])
        XCTAssertEqual(rules.ANSWER_TARGET_MS, 1_500)
        XCTAssertEqual(rules.HELLO_TARGET_MS, 600)
    }

    /// The orb speed pass, slice 3: the hello's openers made ahead come first, are Navilife's own words, and include the
    /// Mac's welcome back.
    func testTheHellosOpenersAreMadeAhead() {
        let lines = HelloRules.shared.warmLines(minuteOfDay: 19 * 60, name: "Alex", welcome: true)
        XCTAssertEqual(lines.first, "Good evening, Alex.")
        XCTAssertTrue(lines.contains("Welcome back, Alex."))
        XCTAssertEqual(HelloRules.shared.WARM_EVERY_MS, 900_000)
        XCTAssertEqual(SpeechRules.shared.AHEAD_AUDIO_MS, 10_000)
    }

    /// Obi's face, slice 4: the Mac draws the face by the core's numbers (the film placed so only its crop shows, the
    /// gold as a colour cube, the seven names, the mouth from a clip's own marks).
    func testObisFaceReachesTheMac() {
        let film = FaceGeometry.shared.filmIn(w: 624, h: 900)
        XCTAssertEqual(film.x, -93, accuracy: 0.001)
        XCTAssertEqual(film.w, 810, accuracy: 0.001)
        let cube = FaceGold.shared.cube(dimension: 8, brightness: 1)
        XCTAssertEqual(cube.size, 8 * 8 * 8 * 4)
        XCTAssertEqual(FaceFileRules.shared.FILES.count, 7)
        XCTAssertEqual(FaceFileRules.shared.FILES.first, FaceFileRules.shared.LOOP)
        XCTAssertEqual(MouthMix.companion.file(shape: .ah), "mouth-ah.png")
        let track = MouthTrack(marks: [LipSync.Mark(atMs: 0, viseme: "sil"), LipSync.Mark(atMs: 100, viseme: "p")], clipMs: 600)
        XCTAssertEqual(track.at(tMs: 300).over, MouthShape.m)
        XCTAssertTrue(LiveMouth().at(state: .listening, level: 0.9, tMs: 0).empty)
        XCTAssertFalse(FaceFileRules.shared.shows(ready: false, faceOn: true))
    }

    /// Speaking up, slice 1: the Mac speaks only while in use, and the line starts with his name.
    @MainActor
    func testSpeakingUpOnlyWhileTheMacIsInUse() {
        let rules = SpeakUpRules.shared
        XCTAssertEqual(rules.macPlace(idleMs: 30_000), SpeakPlace.mac)
        XCTAssertEqual(rules.macPlace(idleMs: 600_000), SpeakPlace.speaker)
        XCTAssertEqual(rules.line(spoken: "your 07:42 is cancelled.", address: "Alex", keepCase: false), "Alex, your 07:42 is cancelled.")
        XCTAssertEqual(MoreItem.speakUp.label, "Speaking up")
        // Week 8 A15: Mute's button is the page's one gold; the how-to is behind the ⓘ.
        XCTAssertTrue(SpeakUpGold.shared.MUTE_IS_GOLD)
        XCTAssertFalse(SpeakUpGold.shared.anyGoldBesideLead())
        XCTAssertTrue(rules.INTRO.contains("never out of the phone's speaker"))
        // Slice 3: tomorrow stacking up, its own switch and its own row in Notifications.
        XCTAssertEqual(SpeakMoment.pressure.label, "Tomorrow stacking up")
        XCTAssertEqual(NoticeSource.pressure.label, "Tomorrow stacking up (the evening before)")
        XCTAssertEqual(rules.PRESSURE_AT_MIN, 19 * 60 + 30)
        // Slice 4: a reply he was waiting for, off to start, with its own Notifications row.
        XCTAssertEqual(SpeakMoment.reply.label, "A reply you were waiting for")
        XCTAssertFalse(SpeakMoment.reply.defaultOn)
        XCTAssertEqual(NoticeSource.replied.label, "Replies you were waiting for")
        XCTAssertEqual(rules.replyWords(who: "Sam Taylor", topic: "Quote"), "Sam Taylor replied to your email about Quote.")
    }

    /// Obi slice 4: money breaks through, and every notification says what it asks of him.
    func testObiInterruptGovernorOnTheMac() {
        let obi = ObiInterruptRules.shared
        XCTAssertTrue(obi.breaksThrough(m: SpeakMoment.money))
        XCTAssertFalse(obi.breaksThrough(m: SpeakMoment.train))
        XCTAssertEqual(SpeakMoment.money.label, "Money that can't wait")
        XCTAssertTrue(obi.isFocusTitle(title: "Focus time"))
        XCTAssertEqual(ObiCardKind.approve.label, "Needs your yes")
    }

    /// The payment sheet: the Mac draws the same chips, toggles and moved line as the Fold.
    func testThePaymentSheetOnTheMac() {
        let sheet = MoneyPaymentSheet.shared
        let order = sheet.order(use: ["coffee": KotlinInt(int: 5), "transfers": KotlinInt(int: 9)], taught: Set(["fun"]), own: [])
        XCTAssertEqual(order.first, "fun")
        XCTAssertEqual(order.last, "transfers")
        let chips = sheet.chips(order: order, current: "coffee", own: [])
        XCTAssertEqual(chips.filter { $0.on }.map { $0.key }, ["coffee"])
        XCTAssertEqual(sheet.movedLine(merchant: "Corner Shop", category: MoneyCategory.shopping, count: 14), "Moved 14 payments from Corner Shop to Shopping")
        XCTAssertEqual(MoneySheetMark.sideHustle.name, "SIDE_HUSTLE")
    }

    /// His own categories: the Mac draws the same chip, colours and icons as the Fold.
    func testHisOwnCategoriesOnTheMac() {
        let own = MoneyOwnCategories.shared
        let treats = MoneyOwnCategory(id: own.idFor(name: "Treats"), name: "Treats", tone: 3, icon: MoneyIcon.cup, createdAtMs: 0, hidden: false)
        XCTAssertEqual(treats.key, "own:" + treats.id)
        let order = MoneyPaymentSheet.shared.order(use: [:], taught: Set(), own: [treats])
        XCTAssertEqual(order.first, treats.key)
        let chip = MoneyPaymentSheet.shared.chips(order: order, current: treats.key, own: [treats]).first
        XCTAssertEqual(chip?.label, "Treats")
        XCTAssertEqual(chip?.on, true)
        XCTAssertEqual(own.TONES.count, 7)
        XCTAssertEqual(own.nextTone(own: [treats]), 0)
        XCTAssertNil(own.clean(raw: "   "))
        XCTAssertEqual(own.ICONS.first?.name, "DOTS")
        XCTAssertEqual(MoneyPaymentSheet.shared.movedLine(merchant: "Corner Shop", label: "Treats", count: 2), "Moved 2 payments from Corner Shop to Treats")
    }

    /// Week 7 A5: a category keeps its own colour on the Mac too, whatever its rank this month.
    func testACategoryKeepsItsColourOnTheMac() {
        let spending = MoneySpending.shared
        XCTAssertEqual(spending.homeTone(category: MoneyCategory.coffee), 4)
        XCTAssertEqual(spending.homeTone(category: MoneyCategory.bills), 1)
        XCTAssertEqual(spending.homeTone(category: MoneyCategory.other), spending.REST)
    }

    /// Slice 3: YOUR CATEGORIES on the Mac's Accounts: the rows, merge targets and Delete's question come from the core.
    func testHisCategoriesManagedOnTheMac() {
        let own = MoneyOwnCategories.shared
        let treats = MoneyOwnCategory(id: "k1", name: "Treats", tone: 3, icon: MoneyIcon.cup, createdAtMs: 0, hidden: true)
        let rows = own.rows(own: [treats], ownRules: ["CORNER SHOP": "k1"])
        XCTAssertEqual(rows.first?.line, "1 payee · hidden from the ring")
        XCTAssertEqual(rows.first?.payees, 1)
        XCTAssertEqual(own.mergeTargets(own: [treats], id: "k1").first?.label, "Groceries")
        XCTAssertEqual(own.deleteAsk(name: "Treats", payees: 2), "Delete Treats? Its 2 payees go to Other.")
        // Week 9, A11 (g03 7): the question is one card with Delete · Keep it; Cancel · Save step aside, the old line goes.
        XCTAssertTrue(own.DELETE_ASK_IN_CARD)
        XCTAssertFalse(own.FOOT_WHILE_ASKING)
        XCTAssertTrue(own.ASK_CLEARS_SAID)
        XCTAssertEqual(own.sheetButtons(asking: true), ["Delete", "Keep it"])
        XCTAssertEqual(own.HEAD, "YOUR CATEGORIES")
        XCTAssertEqual(MoneySection.ownCategories.name, "OWN_CATEGORIES")
    }

    /// His categories in caps: the popover's MONTHLY CAP reads its bar and words from the core.
    func testHisCategoryCapOnTheMac() {
        let own = MoneyOwnCategories.shared
        let ch = MoneyChallenges.shared
        let treats = MoneyOwnCategory(id: "k1", name: "Treats", tone: 3, icon: MoneyIcon.cup, createdAtMs: 0, hidden: false)
        let day = CivilDate.shared.toEpochDay(year: 2026, month: 10, day: 3)
        let lines = [MoneyChallengeLine(day: day, pence: -320, category: MoneyCategory.other, own: "k1")]
        let setting = MoneyChallengeSetting(noSpend: false, funPence: nil, caps: [:], ownCaps: ["k1": KotlinLong(value: 1000)])
        let bars = ch.ownCapBars(lines: lines, setting: setting, own: [treats], today: day + 13)
        XCTAssertEqual(bars["k1"]?.amount, "£3.20 of £10")
        let rows = own.rows(own: [treats], ownRules: ["CORNER SHOP": "k1"], caps: bars)
        XCTAssertEqual(rows.first?.line, "1 payee · £3.20 of £10 this month")
        XCTAssertEqual(ch.OWN_CAP_LABEL, "MONTHLY CAP")
        XCTAssertEqual(ch.parseAmount(text: "£60")?.int64Value, 6000)
    }

    /// Needs and wants: the Need toggle's enum and the view chips cross the bridge as the Mac reads them.
    func testNeedsAndWantsOnTheMac() {
        let n = MoneyNeeds.shared
        XCTAssertEqual(MoneySheetMark.need.name, "NEED")
        XCTAssertEqual(PaymentTapKind.need.name, "NEED")
        let chips = n.views(needs: true)
        XCTAssertEqual(chips.map { $0.label }, ["Categories", "Needs vs wants"])
        XCTAssertTrue(chips[1].on && chips[1].needs)
        XCTAssertEqual(n.said(merchant: "Tesco", need: true), "Tesco counts as a need")
        let v = n.view(lines: [MoneyNeedLine(label: "Groceries", pence: 3000, need: true, unsorted: false), MoneyNeedLine(label: "Coffee", pence: 1000, need: false, unsorted: false), MoneyNeedLine(label: "Other", pence: 500, need: false, unsorted: true)], spent: 4500)
        XCTAssertEqual(v?.rows.map { $0.amount }, ["£30", "£10", "£5"])
        XCTAssertEqual(v?.rows.last?.label, MoneyNeeds.shared.UNSORTED)
        XCTAssertEqual(v?.rows.first?.pct, "67%")
    }

    /// Money review: Worth a look's compact rows and the quick sorter's words cross the bridge as the Mac reads them.
    func testMoneyLookAndSorterOnTheMac() {
        let a = MoneyAlert(id: "w1", kind: "large", title: "Bigger than usual · Gadget Barn £480", line: "Usually about £45", lit: false, spoken: "x")
        let r = MoneyLook.shared.row(a: a)
        XCTAssertEqual(r.name, "Bigger than usual · Gadget Barn")
        XCTAssertEqual(r.amount, "£480")
        XCTAssertEqual(MoneyLook.shared.moreLabel(rows: 5, open: false), "2 more ›")
        XCTAssertEqual(MoneySorter.shared.head(left: 3), "SORT YOUR PAYMENTS · 3 LEFT")
        XCTAssertEqual(MoneySorter.shared.doneLine(skipped: 0), MoneySorter.shared.ALL_DONE)
        // Walk-through A13: the sorter lights no category for a payee still to sort.
        XCTAssertFalse(MoneySorter.shared.chips(order: [], own: []).contains { $0.on })
        XCTAssertEqual(MoneySection.unsorted.name, "UNSORTED")
        XCTAssertEqual(MoneyTabs.shared.tabOf(s: .year), MoneyTab.accounts)
        XCTAssertEqual(MoneyTabs.shared.tabOf(s: .tips), MoneyTab.plan)
    }

    /// Money review, Bills: a card's one row and Until payday's line cross the bridge; the offers live on Accounts.
    func testMoneyBillsRowsOnTheMac() {
        let row = MoneyCards.shared.row(c: MoneyCard(id: "c1", name: "Platinum Card", kind: MoneyCards.shared.CREDIT, limitPence: nil, statementPence: nil,
            minPence: nil, dueDayOfMonth: nil, promoEndDay: nil, paidFor: nil, aprBp: nil), today: 20000, lines: [])
        let b = MoneyCards.shared.brief(c: row)
        XCTAssertEqual(b.line, MoneyCards.shared.ADD_DETAILS)
        XCTAssertNil(b.amount)
        XCTAssertEqual(MoneyTabs.shared.tabOf(s: .accounts), MoneyTab.accounts)
        // Week 10 A1 (g04 4): a set due day reads as saved, and the sheet says what the balance owes with no statement.
        let set = MoneyCards.shared.row(c: MoneyCard(id: "c1", name: "Platinum Card", kind: MoneyCards.shared.CREDIT, limitPence: nil, statementPence: nil,
            minPence: nil, dueDayOfMonth: KotlinInt(int: 23), promoEndDay: nil, paidFor: nil, aprBp: nil), today: 20000, lines: [], balanceOwed: KotlinLong(longLong: 420_000))
        XCTAssertEqual(set.fields.first { $0.key == MoneyCards.shared.DUE }?.saved, true)
        XCTAssertEqual(set.fields.first { $0.key == MoneyCards.shared.APR }?.saved, false)
        XCTAssertEqual(set.owedLine, "£4,200 owed now · by its balance")
    }

    /// Money review, Accounts: the short names, the list and an account's sheet cross the bridge.
    func testMoneyAccountsListOnTheMac() {
        XCTAssertEqual(MoneyAccountNames.shared.shortName(name: "HSBC Current Account"), "HSBC current")
        XCTAssertEqual(MoneyAccountList.shared.initials(name: "HSBC current"), "HS")
        let v = MoneyView(locked: false, summary: "", empty: nil, month: nil,
            accounts: [MoneyAccountRow(id: "a1", name: "Oakbank Saver", line: "1 transaction", txns: 1, bank: false, reconnect: false, updated: nil, nick: nil, through: nil, balanceOn: nil)],
            earlier: false, later: false, tips: [], regular: nil, hiddenTips: nil, alerts: [], forecast: nil, refunds: nil, payday: nil,
            bills: nil, cards: nil, worth: nil, bank: nil, trading: nil, business: nil, shared: nil, challenges: nil, travel: nil, year: nil,
            review: nil, goals: nil, opening: nil, skeleton: false, categoryOrder: [], ownCategories: [], ownRows: [], save: nil, clear: nil, source: MoneySource.files, check: nil)
        let items = MoneyAccountList.shared.items(v: v)
        XCTAssertEqual(items.map { $0.name }, ["Oakbank saver"])
        XCTAssertEqual(items.first?.amount, MoneyAccountList.shared.ADD_BALANCE)
        let sheet = MoneyAccountList.shared.sheet(v: v, id: "a1")
        XCTAssertNotNil(sheet)
        XCTAssertNil(sheet?.sideHustle)
        XCTAssertEqual(sheet?.canType, true)
    }

    /// Accounts' rest: a name he gives an account shows in the list and its popover, and the MORE card always has
    /// Import, export and delete.
    func testAccountsRestOnTheMac() {
        let v = MoneyView(locked: false, summary: "", empty: nil, month: nil,
            accounts: [MoneyAccountRow(id: "a1", name: "Oakbank Saver", line: "1 transaction", txns: 1, bank: false, reconnect: false, updated: nil, nick: "Rainy day", through: nil, balanceOn: nil)],
            earlier: false, later: false, tips: [], regular: nil, hiddenTips: nil, alerts: [], forecast: nil, refunds: nil, payday: nil,
            bills: nil, cards: nil, worth: nil, bank: nil, trading: nil, business: nil, shared: nil, challenges: nil, travel: nil, year: nil,
            review: nil, goals: nil, opening: nil, skeleton: false, categoryOrder: [], ownCategories: [], ownRows: [], save: nil, clear: nil, source: MoneySource.files, check: nil)
        XCTAssertEqual(MoneyAccountList.shared.items(v: v).map { $0.name }, ["Rainy day"])
        let sheet = MoneyAccountList.shared.sheet(v: v, id: "a1")
        XCTAssertEqual(sheet?.title, "Rainy day")
        XCTAssertEqual(sheet?.nick, "Rainy day")
        let rows = MoneyMore.shared.rows(v: v)
        XCTAssertEqual(rows.map { $0.kind }, [MoneyMoreKind.data])
        XCTAssertEqual(MoneyMore.shared.title(kind: MoneyMoreKind.data, v: v), MoneyMore.shared.DATA)
        XCTAssertTrue(MoneyTabs.shared.shows(tab: MoneyTab.accounts, s: MoneySection.more, v: v))
    }
    /// Plan's What if I save…: the sums, chips, bars and Obi's line cross the bridge; the Plan tab shows it.
    func testMoneySaveOnTheMac() {
        let base = MoneySaveBase(leftPence: KotlinLong(value: 95_000), thisMonth: 2026 * 12 + 9, startPence: MoneySave.shared.start(leftPence: KotlinLong(value: 95_000)), goals: [])
        XCTAssertEqual(base.startPence, 47_500)
        let v = MoneySave.shared.view(amountPence: 30_000, months: 6, rateBp: 0, base: base)
        XCTAssertEqual(v.total, "£1,800")
        XCTAssertEqual(v.end, "saved by Apr 2027")
        XCTAssertEqual(v.goalTitle, "Save £1,800 by Apr 2027")
        XCTAssertEqual(v.bars.count, 6)
        XCTAssertEqual(v.months.first(where: { $0.on })?.value, 6)
        // Walk-through 2026-12-01 A19: For and Interest are rows with a menu; each choice says what it comes to.
        XCTAssertEqual(v.forRow.value, "6 months")
        XCTAssertEqual(v.forSheet.choices.first(where: { $0.name == "12" })?.line, "£3,600 saved by Oct 2027")
        XCTAssertEqual(v.rateRow.value, "No interest")
        XCTAssertEqual(MoneySave.shared.monthsOf(name: "24"), 24)
        XCTAssertEqual(MoneySave.shared.rateOf(name: "400"), 400)
        XCTAssertFalse(v.obiLit)
        // Found and fixing week 5, A15: what's spare is said once, in Obi's line; no interest leaves no split line.
        XCTAssertEqual(v.split, "")
        XCTAssertTrue(v.obi.contains("leaves about £650 spare"))
        // Found and fixing week 10, A1: beside Clear my cards' £200 a month on the same page, what's spare is after it too.
        let beside = MoneySave.shared.view(amountPence: 30_000, months: 6, rateBp: 0, base: base, cardsPence: 20_000)
        XCTAssertTrue(beside.obi.contains("about £450 spare in an average month after £200 a month for the cards"), beside.obi)
        XCTAssertEqual(MoneySave.shared.snap(pence: 31_000), 30_000)
        XCTAssertEqual(MoneyTabs.shared.tabOf(s: .save), MoneyTab.plan)
    }
    /// Plan's Clear my cards: the two orders, the dates and Obi's line cross the bridge; the Plan tab shows it.
    func testMoneyClearMyCardsOnTheMac() {
        let cards = [
            MoneyClearCard(id: "a", name: "Card ••09", owedPence: 420_000, aprBp: KotlinInt(value: 2_490), estimated: false, promoEndMonth: nil),
            MoneyClearCard(id: "b", name: "Card ••01", owedPence: 180_000, aprBp: KotlinInt(value: 2_290), estimated: false, promoEndMonth: nil),
        ]
        let base = MoneyClearBase(cards: cards, leftPence: KotlinLong(value: 95_000), thisMonth: 2026 * 12 + 9, minPence: 15_000, maxPence: 150_000, startPence: 50_000, goals: [])
        let v = MoneyClear.shared.view(payPence: 60_000, order: MoneyClear.shared.BY_RATE, base: base)
        XCTAssertEqual(v.pay, "£600")
        XCTAssertEqual(v.payLabel, "Pay each month, both cards")
        XCTAssertEqual(v.orders.count, 2)
        XCTAssertTrue(v.obi.hasPrefix("Clearing Card ••09 first saves about"))
        XCTAssertNotNil(v.goalTitle)
        // Found and fixing week 10, A1: beside What if I save…'s £200 a month on the same page, what's left is after it too.
        let beside = MoneyClear.shared.view(payPence: 60_000, order: MoneyClear.shared.BY_RATE, base: base, savePence: 20_000, saveGoalTitle: "Save £1,200 by Apr 2027")
        XCTAssertTrue(beside.obi.contains("leaving about £150 after £200 a month for saving"), beside.obi)
        XCTAssertEqual(MoneyClear.shared.snap(pence: 61_000, base: base), 60_000)
        XCTAssertEqual(MoneyCards.shared.parseApr(text: "24.9%")?.int32Value, 2_490)
        XCTAssertEqual(MoneyTabs.shared.tabOf(s: .clear), MoneyTab.plan)
    }
    /// Plan's goals card: the pace note's date and months, and GOALS on the Plan tab right after Clear my cards.
    func testMoneyGoalsCardOnTheMac() {
        let today = CivilDate.shared.toEpochDay(year: 2026, month: 10, day: 27)
        let due = CivilDate.shared.toEpochDay(year: 2026, month: 12, day: 15)
        XCTAssertEqual(MoneyGoals.shared.dayMonth(day: due), "15 Dec")
        XCTAssertEqual(MoneyGoals.shared.monthsLeft(today: today, due: due), 2)
        XCTAssertEqual(MoneyGoals.shared.HEAD, "GOALS")
        XCTAssertEqual(MoneyTabs.shared.tabOf(s: .goals), MoneyTab.plan)
    }
    /// Money's layout rules on Spending: one foot line whose ⓘ says where the numbers came from, after the payments.
    func testMoneySpendingFootOnTheMac() {
        XCTAssertEqual(MoneyTabs.shared.tabOf(s: .spendFoot), MoneyTab.spending)
        XCTAssertEqual(MoneyTabs.shared.FOOT_SHORT, "Read-only · not financial advice")
        XCTAssertEqual(MoneyTabs.shared.INFO, "ⓘ")
    }
    /// Money's layout rules on Bills: compact refund rows that fold after three, five bills then See all, and one foot line.
    func testMoneyBillsLayoutOnTheMac() {
        XCTAssertEqual(MoneyTabs.shared.tabOf(s: .billsFoot), MoneyTab.bills)
        XCTAssertEqual(MoneyRefunds.shared.SHOWN, 3)
        XCTAssertEqual(MoneyRefunds.shared.moreLabel(rows: 4, open: false), "1 more ›")
        XCTAssertNil(MoneyRefunds.shared.moreLabel(rows: 3, open: false))
        XCTAssertEqual(MoneyBills.shared.allLabel(rows: 7, open: false), "See all 7 ›")
        XCTAssertEqual(MoneyBills.shared.FOLDED, 5)
    }
    /// Money's layout rules on Plan: tips fold after three, the What if… row's line, and one foot line at Plan's end.
    func testMoneyPlanLayoutOnTheMac() {
        XCTAssertEqual(MoneyTabs.shared.tabOf(s: .planFoot), MoneyTab.plan)
        XCTAssertEqual(MoneyPlanLayout.shared.TIPS_SHOWN, 3)
        XCTAssertEqual(MoneyPlanLayout.shared.tipsMore(tips: 5, open: false), "2 more ›")
        XCTAssertNil(MoneyPlanLayout.shared.tipsMore(tips: 3, open: false))
        XCTAssertEqual(MoneyPlanLayout.shared.WHAT_IF_ROW, "What if…")
        XCTAssertEqual(MoneyPlanLayout.shared.SET_CHALLENGE, "Set a challenge")
    }
    /// Obi's money check: ideas from his own payments cross to Swift with their payments, the fold after three and the
    /// put-away state; nothing is put away by default.
    func testMoneyCheckReachesSwift() {
        let day = Int64(20_745) // 19 Oct 2026
        let coffees = (0..<12).map { MoneyLine(day: day - Int64($0), pence: -400, merchant: "COSTA COFFEE", category: .coffee) }
        let fees = [MoneyLine(day: day - 5, pence: -12_000, merchant: "CARD INTEREST", category: .fees)]
        let lines = coffees + fees
        let regular = MoneyTips.shared.regular(lines: lines, today: day)
        // Kotlin's default arguments don't reach Swift: his own categories (none here) are passed.
        let noPlan = MoneyOwnPlan(own: [], ownRules: [:], needMerchants: [:])
        guard let v = MoneyCheck.shared.view(lines: lines, today: day, regular: regular, state: MoneyIdeaState(notFor: Set<String>(), until: [:]),
                                             hiddenKinds: Set<String>(), words: MoneyCheckWordsState(words: [:], atMs: nil, day: nil), plan: noPlan) else { return XCTFail("twelve coffees and a fee should make a money check") }
        XCTAssertEqual(v.ideas.map(\.id), ["interest", "habit-coffee"])
        XCTAssertEqual(v.from, "from 2 ideas")
        XCTAssertNotNil(v.total)
        // Walk-through 2026-11-15, A3: ideas with no yearly sum still give the card its big line.
        XCTAssertEqual(MoneyCheck.shared.headline(savePence: 0, n: 2), "2 ideas")
        XCTAssertEqual(MoneyCheck.shared.fromLine(savePence: 0, n: 2), MoneyCheck.shared.NO_SUM)
        // Walk-through 2026-11-22 A5: one idea's sum over three ideas says so.
        XCTAssertEqual(MoneyCheck.shared.fromLine(savePence: 30_000, n: 3, withSum: 1), "from 1 of 3 ideas")
        XCTAssertNil(v.away)
        XCTAssertEqual(v.ideas.first?.actKey, MoneyCheck.shared.ACT_CLEAR)
        XCTAssertFalse(v.ideas.first?.behind.isEmpty ?? true)
        XCTAssertEqual(MoneyCheck.shared.more(n: 5, open: false), "2 more ›")
        XCTAssertNil(MoneyCheck.shared.more(n: 3, open: false))
        // README item 6: the biggest idea leads in its own card, the rest are rows.
        XCTAssertEqual(MoneyCheck.shared.lead(ideas: v.ideas)?.id, "interest")
        XCTAssertEqual(MoneyCheck.shared.rest(ideas: v.ideas, open: false).map(\.id), ["habit-coffee"])
        let away = MoneyCheck.shared.view(lines: lines, today: day, regular: regular,
                                          state: MoneyIdeaState(notFor: ["interest"], until: [:]), hiddenKinds: Set<String>(),
                                          words: MoneyCheckWordsState(words: [:], atMs: nil, day: nil), plan: noPlan)
        XCTAssertEqual(away?.away, "1 put away")
        XCTAssertNil(MoneyView.companion.LOCKED.check)
        // Obi's wording: his words show when they use only the idea's own numbers, with the day he wrote them.
        let words = MoneyCheckWordsState(words: ["habit-coffee": MoneyIdeaWords(title: "Coffee most days", why: "12 coffees in 30 days.", rank: 0)],
                                         atMs: KotlinLong(value: 1), day: KotlinLong(value: day))
        let worded = MoneyCheck.shared.view(lines: lines, today: day, regular: regular, state: MoneyIdeaState(notFor: Set<String>(), until: [:]),
                                            hiddenKinds: Set<String>(), words: words, plan: noPlan)
        XCTAssertEqual(worded?.ideas.first(where: { $0.id == "habit-coffee" })?.title, "Coffee most days")
        XCTAssertEqual(worded?.by, "Written by Obi · Mon 19 Oct")
        XCTAssertNil(v.by)
        XCTAssertEqual(MoneyCheckWords.shared.LOOK_AGAIN, "Ask Obi to look again")
    }

    /// Obi's wording through the core: with Money locked nothing is asked, and the line says so.
    func testMoneyCheckWordsWhileLocked() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "words-\(UUID().uuidString).db", deviceKey: nil
        )
        let r = try await core.moneyCheckWords(force: true)
        XCTAssertEqual(r?.line, MoneyCheckWords.shared.NO_IDEAS)
    }

    /// Money's layout rules on Accounts: one foot line at Accounts' end, its ⓘ led by where the accounts come from.
    func testMoneyAccountsLayoutOnTheMac() {
        XCTAssertEqual(MoneyTabs.shared.tabOf(s: .foot), MoneyTab.accounts)
        XCTAssertTrue(MoneyTabs.shared.ACCOUNTS_FROM.hasPrefix("Accounts lists"))
        XCTAssertNil(MoneyTabs.shared.info(tab: MoneyTab.trading, v: MoneyView.companion.LOCKED))
        XCTAssertEqual(MoneyTabs.shared.info(tab: MoneyTab.accounts, v: MoneyView.companion.LOCKED)?.first, MoneyTabs.shared.ACCOUNTS_FROM)
    }
    /// Ask Obi (slice 1): the money chat reaches Swift; locked, it refuses with the locked line and offers no Try questions.
    func testMoneyChatReachesSwift() async throws {
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "chat-\(UUID().uuidString).db", deviceKey: nil
        )
        let t = try await core.moneyChat(question: "What if I save £300 a month for 6 months?")
        XCTAssertTrue(t.refused)
        XCTAssertEqual(t.text, MoneyRules.shared.LOCKED)
        let tries = try await core.moneyChatSuggestions()
        XCTAssertTrue(tries.isEmpty)
        let goal = try await core.moneyChatGoal(amountPence: 30_000, months: 6)
        XCTAssertTrue(goal.refused)
        XCTAssertEqual(MoneyChat.shared.monthsIn(q: "for two years")?.intValue, 24)
        XCTAssertEqual(MoneyChat.shared.goal(amountPence: 13_500, months: 9, thisMonth: 2026 * 12 + 9).title, "Save £1,215 by Jul 2027")
        // Slice 2: Obi's answers are checked in the core; a turn says when he wrote it.
        XCTAssertFalse(t.byObi)
        XCTAssertNil(MoneyChatObi.shared.check(answer: "You spent £999 on coffee.", sent: ["Coffee £48"]))
        XCTAssertEqual(MoneyChatObi.shared.check(answer: "Coffee was £48 this month.", sent: ["Coffee £48"]), "Coffee was £48 this month.")
        // Slice 3: what's said to the mic (or dictated on the Mac) is tidied into the question the rules read.
        XCTAssertEqual(MoneyChatSpoken.shared.question(words: "can I afford two grand by March"), "Can I afford £2,000 by March?")
        XCTAssertNil(MoneyChatSpoken.shared.question(words: "  "))
        XCTAssertFalse(MoneyChatSpoken.shared.MIC_SPOKEN.isEmpty)
    }
    /// Money's layout rules on Trading: the cards' labels, five positions then See all, and one foot line on the Mac.
    func testMoneyTradingLayoutOnTheMac() {
        XCTAssertEqual(MoneyTradingLayout.shared.POSITIONS_HEAD, "OPEN POSITIONS")
        XCTAssertEqual(MoneyTradingLayout.shared.READ_ONLY, "Read-only")
        XCTAssertTrue(MoneyTradingLayout.shared.FOOT_SHORT.hasSuffix("not trading advice"))
        XCTAssertEqual(MoneyTradingLayout.shared.SHOWN, 5)
        XCTAssertNil(MoneyTabs.shared.info(tab: MoneyTab.trading, v: MoneyView.companion.LOCKED))
        // Layout rule (e): the address field sits behind one Add an address row.
        XCTAssertEqual(MoneyTradingLayout.shared.ADD_TITLE, "Add an address")
        XCTAssertTrue(MoneyTradingLayout.shared.ADD_SHEET_LINE.contains("never a key"))
    }
    /// Walk-through 2026-11-15, A15 part 2: a figure takes the word after it on the Mac too ("2 events", "£10.99 a month").
    func testFiguresHoldTheirWordOnTheMac() {
        let nb = LifeTileRules.shared.GLUE
        XCTAssertTrue(LoneWordGlue.shared.kept(line: "Schedule · at work until 17:30 · 2 events").hasSuffix("17:30\(nb)·\(nb)2\(nb)events"))
        XCTAssertTrue(LoneWordGlue.shared.kept(line: "Renews Tue 3 Nov · £10.99 a month · Subscription").hasSuffix("a\(nb)month\(nb)·\(nb)Subscription"))
        XCTAssertTrue(ActivityExportRules.shared.keptLine(count: 1).contains("Undo lasts \(ActivityRules.shared.UNDO_DAYS) days"))
    }
    /// Walk-through 2026-11-15, g7 7: Car's two-car tiles name the car with no dot, Dinners' and Emergency's lines go down
    /// whole, and Bins' Reminder row says only when.
    func testLifePagesLinesWrapWholeOnTheMac() {
        let nb = LifeTileRules.shared.GLUE
        XCTAssertEqual(CarPageRules.shared.owner(title: "The Golf"), "the Golf's")
        // Walk-through 2026-11-22 A15: a blank Car page says it once, with one button, no tiles or cards.
        XCTAssertTrue(CarPageRules.shared.macBlank(cars: CarsView.companion.EMPTY, timers: TimersView.companion.EMPTY))
        XCTAssertEqual(CarPageRules.shared.ADD_FIRST, "Add to Car")
        XCTAssertFalse(LifePageRules.shared.addShown(emptyCardAdds: CarPageRules.shared.emptyCardAdds(blank: true)))
        XCTAssertTrue(CarPageRules.shared.MAC_EMPTY_LINE.contains("parking timer"))
        // Walk-through 2026-12-01 A16: + Add is Car's one gold action; All dates and Stop timer are quiet.
        XCTAssertTrue(CarPageRules.shared.gold(action: LifePageRules.shared.ADD, blank: false))
        XCTAssertFalse(CarPageRules.shared.gold(action: CarPageRules.shared.ALL_DATES, blank: false))
        XCTAssertFalse(CarPageRules.shared.gold(action: ParkingTimerRules.shared.STOP, blank: false))
        // Week 8, A15: Car's help is behind the ⓘ; chips, Undo and a timer running out aren't gold beside + Add.
        XCTAssertTrue(CarPageRules.shared.MAC_INFO.contains("parking app's confirmation"))
        XCTAssertFalse(CarGold.shared.CHOICE_IS_GOLD || CarGold.shared.UNDO_IS_GOLD || CarGold.shared.WARNING_IS_GOLD)
        // Walk-through 2026-12-01 A16: Work mode's one gold button is the switch; Back to my hours is in ink.
        XCTAssertEqual(WorkPageGold.shared.switchLabel(atWork: true), "Stop work now")
        XCTAssertTrue(WorkPageGold.shared.gold(label: WorkPageGold.shared.START))
        XCTAssertFalse(WorkPageGold.shared.gold(label: WorkPageGold.shared.BACK))
        XCTAssertTrue(WorkPageGold.shared.outlined(label: WorkPageGold.shared.SCREEN_CALLS))
        // A16's rest: the lower sections' links (Unblock, Open default apps, …) are in ink, never gold.
        XCTAssertFalse(WorkPageGold.shared.LOWER_LINKS.contains { WorkPageGold.shared.gold(label: $0) })
        // Walk-through 2026-12-06 A15: Work mode's add rows, Close and outlines are in ink beside the switch.
        XCTAssertFalse(WorkPageGold.shared.ADD_ROW_IS_GOLD)
        XCTAssertFalse(WorkPageGold.shared.CLOSE_IS_GOLD)
        XCTAssertFalse(WorkPageGold.shared.OUTLINE_IS_GOLD)
        // Walk-through 2026-12-06 A15 (g8 4): the hours editor is closed under one row saying the hours.
        XCTAssertFalse(WorkPageGold.shared.HOURS_EDITOR_STARTS_OPEN)
        // Week 9 A11 (g13 10): the opened hours are one card on the row's 16 pt edge, 8 pt under it.
        XCTAssertTrue(WorkPageGold.shared.HOURS_EDITOR_IN_CARD)
        XCTAssertEqual(WorkPageGold.shared.HOURS_EDITOR_PAD_DP, 16)
        XCTAssertEqual(WorkPageGold.shared.HOURS_EDITOR_GAP_DP, 8)
        XCTAssertEqual(WorkPageGold.shared.hoursRow(s: WorkSchedule.companion.DEFAULT, open: false).value, "Mon–Wed, Fri · 09:00–17:30 · Thu 09:00–15:30")
        XCTAssertEqual(CarPageRules.shared.macPage(cars: CarsView.companion.EMPTY, timers: TimersView.companion.EMPTY, today: 0).tileCount, 0)
        XCTAssertTrue(LifePageRules.shared.tileLabel(label: "to the Golf's MOT").hasSuffix("Golf's\(nb)MOT"))
        XCTAssertTrue(LifePageRules.shared.shown(text: MealsPageRules.shared.EMPTY_SUMMARY).hasSuffix(" in\(nb)one\(nb)tap."))
        XCTAssertEqual(BinsPageRules.shared.remindRowLine(), "A heads-up at this time the evening before")
        // A15 part 7: an article or "+" leads the word after it ("+ Add a birthday", "hold its ≡").
        XCTAssertTrue(LifePageRules.shared.shown(text: GiftsPageRules.shared.COMING_EMPTY).contains("+\(nb)Add a\(nb)birthday"))
        XCTAssertTrue(LoneWordGlue.shared.kept(line: DayListBoardRules.shared.HINT).contains("its\(nb)≡"))
        // A15 part 8: Activity's "(1 digest)" and Voice's "where you left off" go down whole.
        XCTAssertTrue(LoneWordGlue.shared.measured(line: "This week: 1 reminder (1 digest) · 3 changes").contains("(1\(nb)digest)"))
        XCTAssertTrue(LoneWordGlue.shared.kept(line: CompanionMemoryRules.shared.onLine(count: 3)).contains("left\(nb)off"))
        // A15 part 9: Study's "Module 2: Core skills" and "Welcome and setup" go down whole, as do the Agenda's titles.
        XCTAssertTrue(LoneWordGlue.shared.measured(line: "Next: Pivot tables · Module 2: Core skills").contains("Module\(nb)2:\(nb)Core\(nb)skills"))
        XCTAssertTrue(LoneWordGlue.shared.kept(line: "Quarterly planning with the design and engineering leads").contains("and\(nb)engineering"))
    }
    /// Walk-through 2026-11-15, A15: Money's lines reach the Mac held whole ("14 mo", "imported Wed 21 Oct").
    func testMoneyLinesWrapWholeOnTheMac() {
        let nb = LifeTileRules.shared.GLUE
        XCTAssertEqual(PhraseGlue.shared.kept(line: "Dec 2027 · 14 mo"), "Dec\(nb)2027 · 14\(nb)mo")
        XCTAssertTrue(LoneWordGlue.shared.kept(line: "Card · Imported Wed 21 Oct").hasSuffix("Imported\(nb)Wed\(nb)21\(nb)Oct"))
    }
    /// Walk-through 2026-12-01, A3: the school card's When reaches the Mac wrapping only at its comma.
    func testSchoolWhenWrapsAtItsCommaOnTheMac() {
        let nb = LifeTileRules.shared.GLUE
        XCTAssertEqual(ClauseGlue.shared.kept(line: "Sat 24 Oct, 12:00–16:00"), "Sat\(nb)24\(nb)Oct, 12:00–16:00")
    }
    /// Trading's equity card as the mockup reaches the Mac: the ranges 1D · 1W · 1M, the month first, its shares.
    func testTradingEquityCardOnTheMac() {
        XCTAssertEqual(TradingEquity.shared.KEYS, ["1D", "1W", "1M"])
        XCTAssertEqual(TradingEquity.shared.DEFAULT, "1M")
        XCTAssertEqual(TradingEquity.shared.pct1(share: 0.0779), "7.8%")
        XCTAssertEqual(TradingEquity.shared.about(minor: 651_234, pounds: true), "≈ £6,512")
        XCTAssertEqual(TradingEquity.shared.LABEL, "Hyperliquid")
    }
    /// Trading's month tiles and the ALERTS row reach the Mac: no tiles before trades are read; the row counts what's on.
    func testTradingTilesAndAlertsRowOnTheMac() {
        XCTAssertNil(TradingTiles.shared.view(wallets: [], ccy: TradingCcy.companion.USD))
        XCTAssertEqual(TradingTiles.shared.HEAD, "LAST 30 DAYS")
        let on = TradingAlerts.shared.view(s: TradingAlertSetting.companion.DEFAULT)
        XCTAssertEqual(TradingTiles.shared.alertsRow(a: on).title, "All 4 alerts on")
        XCTAssertEqual(TradingTiles.shared.ALERTS_SHEET, "Alerts")
        // Walk-through week 5, A15: the sheet's line names none of the choices its chips show; the foot says Read-only
        // only while the equity card has no mark of its own.
        XCTAssertFalse(TradingTiles.shared.ALERTS_SHEET_LINE.contains("10%"))
        XCTAssertEqual(MoneyTradingLayout.shared.FOOT_MARKED, "Not trading advice")
    }
    /// Money → Trading's Obi risk line and Kestrel card reach the Mac: nothing to say without an account read.
    func testTradingRiskAndKestrelOnTheMac() {
        XCTAssertNil(TradingRisk.shared.view(wallets: [], worth: nil, ccy: TradingCcy.companion.USD, near: 0.1))
        XCTAssertEqual(TradingRisk.shared.HEAD, "OBI ON YOUR RISK")
        XCTAssertEqual(TradingKestrel.shared.REVIEW, "Review in Needs you")
        XCTAssertTrue(TradingKestrel.shared.INFO.contains("Nothing on this tab can trade"))
    }

    /// Money on the Mac as the mockup: the tabs down the side under MONEY, each tab's parts split by the Fold's keys.
    func testMoneyColumnsOnTheMac() {
        XCTAssertEqual(MoneyColumns.shared.SIDE_HEAD, "MONEY")
        XCTAssertEqual(MoneyColumns.shared.of(key: "month"), MoneyColumn.start)
        XCTAssertEqual(MoneyColumns.shared.of(key: "latest-head"), MoneyColumn.end)
        XCTAssertEqual(MoneyColumns.shared.of(key: "bills-card"), MoneyColumn.start)
        XCTAssertEqual(MoneyColumns.shared.of(key: "bills-list"), MoneyColumn.end)
        XCTAssertEqual(MoneyColumns.shared.of(key: "trading-positions"), MoneyColumn.end)
        XCTAssertEqual(MoneyColumns.shared.of(key: "spend-foot"), MoneyColumn.full)
        XCTAssertEqual(MoneyColumns.shared.of(key: "said"), MoneyColumn.full)
        XCTAssertEqual(MoneyColumns.shared.of(key: "tab-empty-SPENDING"), MoneyColumn.full)
    }

    /// Money's top as the mockup: the Updated pill's words, and the line under the title only when locked.
    func testMoneyHeaderOnTheMac() {
        XCTAssertNil(MoneyHeader.shared.pill(bank: nil))
        XCTAssertEqual(MoneyHeader.shared.spoken(pill: "Updated 06:10"), "Updated 06:10, refresh")
        XCTAssertTrue(MoneyHeader.shared.showsSummary(v: MoneyView.companion.LOCKED))
        XCTAssertFalse(MoneyHeader.shared.chipsInHead(sp: nil))
    }

    /// Walk-through week 9 A8: an empty tab is a card with a way to Accounts, and the line under the title only when locked.
    func testMoneyEmptyTabCardOnTheMac() {
        XCTAssertNil(MoneyTabs.shared.emptyCard(tab: MoneyTab.spending, v: MoneyView.companion.LOCKED))
        XCTAssertEqual(MoneyTabs.shared.GO_TO_ACCOUNTS, "Go to Accounts")
        let card = MoneyTabEmpty(title: "No plan yet", line: MoneyTabs.shared.EMPTY_PLAN, action: nil, goTo: nil, opensImport: false)
        XCTAssertNil(card.goTo)
        // Week 10, A1 (g04 2): Accounts' empty card has its own Import a statement button.
        XCTAssertEqual(MoneyTabs.shared.IMPORT_STATEMENT, "Import a statement")
    }

    /// Money's mockup check item 7: Accounts' total card says across how many and what to do before anything counts.
    func testMoneyTotalCardOnTheMac() {
        XCTAssertEqual(MoneyTotal.shared.head(accounts: 6, trading: 1), "Across 6 accounts and trading")
        XCTAssertEqual(MoneyTotal.shared.head(accounts: 1, trading: 0), "Across 1 account")
        XCTAssertNil(MoneyTotal.shared.card(w: nil))
    }

    /// Today beside its calmer mockup: Anytime's label counts the open tasks, a hairline between rows only.
    func testStudyBesideOnTheMac() {
        // Study beside its mockup (2026-10-30): the dashed "+ Add lessons" row and when the field opens; the Mac is wide,
        // so its finish dates keep their weekday.
        XCTAssertEqual(StudyBesideRules.shared.ADD_ROW, "+ Add lessons · paste the course outline")
        // Week 9 A11 (g08 11): what the course said under LESSONS is one raised card on the 8/16 rhythm.
        XCTAssertTrue(StudyBesideRules.shared.SAID_IN_CARD)
        XCTAssertEqual(StudyBesideRules.shared.SAID_PAD_V_DP, 8)
        XCTAssertEqual(StudyBesideRules.shared.SAID_PAD_H_DP, 16)
        XCTAssertTrue(StudyBesideRules.shared.fieldOpen(lessons: 0, tapped: false, typed: "", scanning: false))
        XCTAssertFalse(StudyBesideRules.shared.fieldOpen(lessons: 8, tapped: false, typed: "", scanning: false))
        XCTAssertTrue(StudyBesideRules.shared.fieldOpen(lessons: 8, tapped: true, typed: "", scanning: false))
        XCTAssertEqual(StudyBesideRules.shared.endChipLabel(label: "Mon 23 Nov · 4 wks", narrow: false), "Mon 23 Nov · 4 wks")
        XCTAssertEqual(StudyBesideRules.shared.endChipLabel(label: "Mon 23 Nov · 4 wks", narrow: true), "23 Nov · 4 wks")
    }

    func testReviewHasOneGoldButtonOnTheMac() {
        // Walk-through 2026-12-01 A16: Save while the reflection's form shows, else Done reviewing; the other is outlined.
        let done = ReviewRules.shared.DONE_REVIEWING
        let save = ReviewPageGold.shared.SAVE
        XCTAssertTrue(ReviewPageGold.shared.gold(label: save, reflecting: true))
        XCTAssertTrue(ReviewPageGold.shared.outlined(label: done, reflecting: true))
        // Week 10 A9: that outline is the strong ink, not a second gold beside Save.
        XCTAssertFalse(ReviewPageGold.shared.OUTLINE_IS_GOLD)
        XCTAssertTrue(ReviewPageGold.shared.gold(label: done, reflecting: false))
        XCTAssertFalse(ReviewPageGold.shared.gold(label: save, reflecting: false))
        XCTAssertFalse(ReviewPageGold.shared.gold(label: ReviewPageGold.shared.KEEP_WINS, reflecting: true))
        // Walk-through 2026-12-06 A15: + Add a win, Undo, the open dates and Obi's asking lines read in the ink.
        XCTAssertFalse(ReviewPageGold.shared.ADD_WIN_IS_GOLD)
        XCTAssertFalse(ReviewPageGold.shared.UNDO_IS_GOLD)
        XCTAssertFalse(ReviewPageGold.shared.OPEN_DATE_IS_GOLD)
        XCTAssertFalse(ReviewPageGold.shared.ASKING_IS_GOLD)
        XCTAssertFalse(ReviewPageGold.shared.gold(label: ReviewPageGold.shared.UNDO, reflecting: false))
        // Week 8, A15: a met target, a habit, a goal's bar and a warning aren't gold; the check is while Save isn't.
        XCTAssertFalse(ReviewPageGold.shared.MET_IS_GOLD)
        XCTAssertFalse(ReviewPageGold.shared.WARNING_IS_GOLD)
        XCTAssertTrue(ReviewPageGold.shared.checkIsGold(reflecting: false))
        XCTAssertFalse(ReviewPageGold.shared.checkIsGold(reflecting: true))
    }

    func testTripListsBesideOnTheMac() {
        // Trip lists beside its mockup (2026-10-30): the field's Add, and a group's card rounds its head and its last row.
        XCTAssertEqual(TripBesideRules.shared.ADD, "Add")
        // Walk-through 2026-12-01 A16: Add is Trip lists' one gold button; Obi's Add all is outlined in gold.
        XCTAssertTrue(TripPageGold.shared.gold(label: TripBesideRules.shared.ADD))
        XCTAssertTrue(TripPageGold.shared.outlined(label: TripSuggestRules.shared.ADD_ALL))
        XCTAssertFalse(TripPageGold.shared.gold(label: TripListRules.shared.SET_UP))
        // Week 9, A15 (g19 7): Add is Trip lists' one gold; ‹ Trips, the countdown, the bars, Undo and the rest are ink.
        XCTAssertEqual(TripPageGold.shared.goldBesideAdd(), 0)
        XCTAssertFalse(TripPageGold.shared.CLOSE_IS_GOLD)
        XCTAssertFalse(TripPageGold.shared.OUTLINE_IS_GOLD)
        XCTAssertFalse(TripPageGold.shared.SUGGEST_RING_IS_GOLD) // week 10, A9 (g21 5)
        XCTAssertFalse(TripPageGold.shared.SHEET_CLOSE_IS_GOLD)
        let pieces = TripBesideRules.shared.pieces(open: true, rowIds: ["a", "b"], menuOpen: false, sheetFor: nil)
        XCTAssertEqual(pieces, [TripBesideRules.shared.HEAD, "a", "b"])
        XCTAssertTrue(TripBesideRules.shared.pieceOf(key: TripBesideRules.shared.HEAD, pieces: pieces).roundTop)
        XCTAssertFalse(TripBesideRules.shared.pieceOf(key: "a", pieces: pieces).roundBottom)
        XCTAssertTrue(TripBesideRules.shared.pieceOf(key: "b", pieces: pieces).roundBottom)
    }

    func testFastingBesideOnTheMac() {
        // Fasting beside its mockup (2026-10-30): a History row's goal on one line to the nearest half hour, spoken in full.
        XCTAssertEqual(FastingBesideRules.shared.goalOnRow(goal: "6 h 30 short"), "6½ h short")
        XCTAssertEqual(FastingBesideRules.shared.goalOnRow(goal: "on goal"), "on goal")
        let row = FastingHistoryRow(id: "f1", span: "Sat 17 → Sun 18", length: "9 h 30", goal: "6 h 30 short", onGoal: false)
        XCTAssertEqual(FastingBesideRules.shared.spoken(row: row), "Sat 17 to Sun 18, 9 hours 30 minutes, 6 hours 30 minutes short")
    }

    func testTodayBesideOnTheMac() {
        XCTAssertEqual(TodayBesideRules.shared.anytimeLabel(openCount: 4), "Anytime today · 4")
        XCTAssertEqual(TodayBesideRules.shared.anytimeLabel(openCount: 0), "Anytime today")
        XCTAssertTrue(TodayBesideRules.shared.dividerAfter(index: 0, count: 2))
        XCTAssertFalse(TodayBesideRules.shared.dividerAfter(index: 1, count: 2))
    }

    func testObiErrandsReachTheMac() async throws {
        // Ada plans with you, part 3 slice 4: an errand asked on the Mac shows in Obi is working on's view with Stop,
        // Stop finishes it, and the orb's Start card starts one. Only Strings cross to the core.
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "errands-\(UUID().uuidString).db", deviceKey: nil
        )
        let blank = try await core.askObiErrand(text: "   ")
        XCTAssertNil(blank.id)
        XCTAssertEqual(blank.line, ObiJobRules.shared.BLANK)
        let asked = try await core.askObiErrand(text: "get three quotes for the fence")
        let id = try XCTUnwrap(asked.id)
        XCTAssertEqual(asked.line, "Obi is on it · Get three quotes for the fence")
        let v = try await core.workingOnView()
        XCTAssertEqual(v.jobs.map(\.title), ["Get three quotes for the fence"])
        XCTAssertTrue(v.jobs.first?.canStop ?? false)
        XCTAssertEqual(v.summary, "On 1 errand for you · nothing needs you")
        // Found and fixing, week 8, A15: with nothing waiting for him, Ask Obi for an errand is the page's one gold.
        XCTAssertEqual(WorkingOnGold.shared.lead(v: v), WorkingOnGold.shared.ASK)
        XCTAssertEqual(WorkingOnGold.shared.key(card: id, act: ObiJobRules.shared.ANSWER), "\(id)|Answer")
        // Week 9 A15 (g12 9): a quiet button gets Light's edge; the gold one and Dark's don't.
        XCTAssertTrue(WorkingOnGold.shared.quietEdged(gold: false, dark: false))
        XCTAssertFalse(WorkingOnGold.shared.quietEdged(gold: false, dark: true))
        XCTAssertFalse(WorkingOnGold.shared.quietEdged(gold: true, dark: false))
        XCTAssertTrue(WorkingOnRules.shared.HELP.contains("never sends, books or buys"))
        let stopped = try await core.stopObiErrand(id: id)
        XCTAssertTrue(stopped.boolValue)
        let after = try await core.workingOnView()
        XCTAssertEqual(after.jobs.first?.status, "Stopped")
        XCTAssertFalse(after.jobs.first?.canStop ?? true)
        let card = AskRules.shared.cardOf(p: AskProposalStartErrand(text: "Plan half term"), today: 0)
        XCTAssertEqual(card.line, "Ask Obi to work on: Plan half term")
        XCTAssertEqual(card.button, ObiJobRules.shared.CARD_BUTTON)
        // Part 3 slice 5: a stopped errand can't be answered or carried on; the words the sheet uses are the core's.
        let answered = try await core.answerObiErrand(id: id, text: "Somewhere in Leeds")
        XCTAssertFalse(answered.boolValue)
        let carried = try await core.carryOnObiErrand(id: id)
        XCTAssertFalse(carried.boolValue)
        XCTAssertFalse(after.jobs.first?.canAnswer ?? true)
        XCTAssertNil(after.jobs.first?.youSaid)
        XCTAssertEqual(ObiJobRules.shared.ANSWER_GO, "Tell Obi")
        // Week 6's walk-through (A13): Copy leads only when Obi asks him to send a draft; a stopped errand has none.
        XCTAssertFalse(after.jobs.first?.copyLeads ?? true)
        XCTAssertTrue(ObiJobRules.shared.DRAFT_NEED.hasPrefix("Here's a draft"))
    }

    func testHabitsScreenOnTheMac() async throws {
        // Habits screen, slice 2: + Add into a list, the circle's done → missed → clear and the board's words reach
        // the Mac through the bridge; the mark crosses to the core once per click.
        let core = MacCoreFactory.shared.create(
            householdId: "test", deviceId: "mactest", syncUrl: nil, deviceSecret: nil,
            databaseKeyHex: nil, encrypted: false,
            databaseDirectory: NSTemporaryDirectory(), databaseName: "habits-\(UUID().uuidString).db", deviceKey: nil
        )
        let empty = core.habitBoard(view: core.goalsView.value, selected: 6, list: HabitBoardRules.shared.ALL)
        XCTAssertEqual(empty.doneLine, "No habits yet")
        XCTAssertTrue(empty.empty)
        XCTAssertFalse(empty.showsBar)  // A19: no empty track with nothing set
        XCTAssertFalse(empty.days[6].showsBar)
        // Walk-through 2026-11-22 A15: the blank board shows only its one line and button (LifeEmptyCard).
        XCTAssertTrue(HabitBoardRules.shared.blank(board: empty))
        XCTAssertEqual(HabitBoardRules.shared.ADD_FIRST, "Add a habit")
        XCTAssertEqual(DayListRules.shared.EMPTY, "Nothing planned yet.")
        // Week 10 A4 (g08 14): the spread's empty day fills its column with its outlined space; elsewhere the bar follows.
        XCTAssertTrue(DayListFoot.shared.emptyFillsColumn(place: .spread))
        XCTAssertFalse(DayListFoot.shared.emptyFillsColumn(place: .alone))
        // Walk-through 2026-12-06 A15: + Add is the page's one gold; no gold day, bar, ring or link beside it.
        XCTAssertFalse(HabitBoardRules.shared.DAY_IS_GOLD)
        XCTAssertFalse(HabitBoardRules.shared.BAR_IS_GOLD)
        XCTAssertFalse(HabitBoardRules.shared.RING_IS_GOLD)
        XCTAssertFalse(HabitBoardRules.shared.LINK_IS_GOLD)
        // Walk-through 2026-12-20 A14 (g06 9): a Do habit's tile is a target, never a "+" that reads as an add button.
        XCTAssertEqual(HabitBoardRules.shared.kindGlyph(avoid: false), .target)
        XCTAssertEqual(HabitBoardRules.shared.kindGlyph(avoid: true), .barred)
        XCTAssertFalse(HabitBoardRules.shared.KIND_TILE_IS_PLUS)
        // Walk-through 2026-12-20 A15 (g01 2): an opened mail row's answers are ink, never gold; Bin & Trash stay critical.
        XCTAssertEqual(MailRowActionRules.shared.ink(a: .reply), MailAnswerInk.strong)
        XCTAssertEqual(MailRowActionRules.shared.ink(a: .done), MailAnswerInk.strong)
        XCTAssertEqual(MailRowActionRules.shared.ink(a: .bin), MailAnswerInk.critical)
        XCTAssertFalse(MailRowActionRules.shared.ANSWER_IS_GOLD)
        XCTAssertTrue(MailRowActionRules.shared.MORE_IS_QUIET)
        XCTAssertTrue(MailRowActionRules.shared.READ_WHOLE_IS_QUIET)
        // Week 9 A15 slice 2: the opened row's lines to read are never gold; the caution strong, the rest quiet.
        XCTAssertFalse(MailRowActionRules.shared.INFO_IS_GOLD)
        XCTAssertEqual(MailRowActionRules.shared.infoInk(line: .caution), MailAnswerInk.strong)
        XCTAssertEqual(MailRowActionRules.shared.infoInk(line: .asksToMeet), MailAnswerInk.quiet)
        XCTAssertEqual(MailRowActionRules.shared.infoInk(line: .note), MailAnswerInk.quiet)
        // Week 9 A15 slice 3: the whole-email reader's Close, Show images and answers are never gold; a confirmation is.
        XCTAssertFalse(MailReaderGold.shared.CLOSE_IS_GOLD)
        XCTAssertFalse(MailReaderGold.shared.SHOW_IMAGES_IS_GOLD)
        XCTAssertTrue(MailReaderGold.shared.CONFIRM_IS_GOLD)
        XCTAssertEqual(MailReaderGold.shared.answerInkNamed(critical: false), MailAnswerInk.strong)
        XCTAssertEqual(MailReaderGold.shared.answerInkNamed(critical: true), MailAnswerInk.critical)
        // Week 10 A10 (g02 2): only an email's web page fills the reader; plain text is a card as tall as its words.
        XCTAssertTrue(MailReaderRules.shared.pageFillsSheet(page: "<p>Hello</p>"))
        XCTAssertFalse(MailReaderRules.shared.pageFillsSheet(page: nil))
        // Week 9 A15 (g05 2): a money goal's sheet keeps one gold, Done; the follows line and the followed chip aren't.
        XCTAssertFalse(MoneyGoalSheetGold.shared.FOLLOWS_LINE_IS_GOLD)
        XCTAssertFalse(MoneyGoalSheetGold.shared.PICKED_CHIP_IS_GOLD)
        XCTAssertTrue(MoneyGoalSheetGold.shared.DONE_IS_GOLD)
        // Week 9 A15 (g03 8): Ask Obi's chat keeps one gold: the latest answer's first button, else Done.
        XCTAssertTrue(MoneyChatGold.shared.actionIsGoldAt(turn: 1, action: 0, turnCount: 2, lastOffers: true))
        XCTAssertFalse(MoneyChatGold.shared.actionIsGoldAt(turn: 1, action: 1, turnCount: 2, lastOffers: true))
        XCTAssertFalse(MoneyChatGold.shared.actionIsGoldAt(turn: 0, action: 0, turnCount: 2, lastOffers: true))
        XCTAssertFalse(MoneyChatGold.shared.doneIsGoldWhen(lastOffers: true))
        XCTAssertTrue(MoneyChatGold.shared.doneIsGoldWhen(lastOffers: false))
        XCTAssertFalse(MoneyChatGold.shared.MIC_IS_GOLD)
        // Week 9 A15 (g02 3): All tidied mail while selecting keeps one gold, Put back N; Close, Done and ticks aren't.
        XCTAssertFalse(TidiedSelectGold.shared.CLOSE_IS_GOLD)
        XCTAssertFalse(TidiedSelectGold.shared.DONE_IS_GOLD)
        XCTAssertFalse(TidiedSelectGold.shared.TICK_IS_GOLD)
        XCTAssertEqual(TidiedSelectGold.shared.goldTicks(picked: 5), 0)
        XCTAssertEqual(TidiedSelectGold.shared.goldCount(bar: ArchivedSelectBar(line: "5 selected", toggle: "Clear", toggleSelectsAll: false,
                                                                               trash: "Trash 5", putBack: "Put back 5", spoken: "")), 1)
        // Week 9 A15 (g09 4): Today keeps one gold thing to tap, Up next's Done; a behind habit is amber.
        XCTAssertTrue(TodayGold.shared.UP_NEXT_DONE_IS_GOLD)
        XCTAssertFalse(TodayGold.shared.anyGoldBesideLead())
        XCTAssertEqual(TodayGold.shared.habitTitle(done: false, behind: true), TodayInk.attention)
        XCTAssertNil(TodayGold.shared.habitTitle(done: false, behind: false))
        // Week 10 A9 slice 5 (g11 4): Day list ›, the done bar, Open Setup and the done ticks are the strong ink.
        XCTAssertFalse(TodayGold.shared.DAY_LIST_LINK_IS_GOLD)
        XCTAssertFalse(TodayGold.shared.DONE_BAR_IS_GOLD)
        XCTAssertFalse(TodayGold.shared.SETUP_OPEN_IS_GOLD)
        XCTAssertFalse(TodayGold.shared.DONE_TICK_IS_GOLD)
        XCTAssertEqual(TodayGold.shared.goldCount(), 3)
        // Week 10 A9 slice 6 (g11 4, g16 1): the clear ring is ink; Health keeps one gold fix, a broken row's first.
        XCTAssertFalse(TodayGold.shared.CLEAR_RING_IS_GOLD)
        let looks = HealthRow(key: "notifications", title: "Notifications", line: "Off", state: .warn, fix: .notificationsOn,
                              fixLabel: "Turn on", provider: nil, account: nil, editing: false, detail: nil, place: nil)
        let broken = HealthRow(key: "server", title: "Server", line: "Sync is failing", state: .bad, fix: .syncNow,
                               fixLabel: "Sync now", provider: nil, account: nil, editing: false, detail: nil, place: nil)
        XCTAssertEqual(HealthGold.shared.leadFixKey(shown: [looks, broken]), "server")
        XCTAssertEqual(HealthGold.shared.goldCount(shown: [looks, broken]), 1)
        XCTAssertFalse(HealthGold.shared.SUMMARY_IS_GOLD)
        // Week 9 A15 (g09 11): light Today's cards are one white; Dark keeps Up next and This evening raised.
        XCTAssertEqual(TodayCardFill.shared.allFills(dark: false), 1)
        XCTAssertEqual(TodayCardFill.shared.fill(card: .upNext, dark: false), CardFill.surface)
        XCTAssertEqual(TodayCardFill.shared.fill(card: .evening, dark: true), CardFill.raised)
        // Week 9 A15 (g06 6, g16 16): Dark's empty rings and dots move toward the tertiary ink; Activity's Why is grey two.
        XCTAssertEqual(FaintMarks.shared.ringTrackToward(dark: true), 0.25, accuracy: 0.001)
        XCTAssertEqual(FaintMarks.shared.ringTrackToward(dark: false), 0, accuracy: 0.001)
        XCTAssertEqual(FaintMarks.shared.emptyDotToward(dark: true), 0.55, accuracy: 0.001)
        XCTAssertFalse(FaintMarks.shared.ACTIVITY_WHY_IS_TERTIARY)
        // Week 9 A15 (g07 10): the Day list keeps one gold thing to tap, its +; the mic is gold only while listening.
        XCTAssertTrue(DayListGold.shared.ADD_IS_GOLD)
        XCTAssertFalse(DayListGold.shared.anyGoldBesideAdd(listening: false))
        XCTAssertEqual(DayListGold.shared.goldCount(listening: false), 1)
        XCTAssertTrue(DayListGold.shared.todayNumberIsBrass(inView: false))
        // Week 10 A9 slice 8 (g08 6): the open Board's lead column's + alone is gold, and a held task shows one ring.
        XCTAssertTrue(DayListGold.shared.addIsGold(column: 0))
        XCTAssertFalse(DayListGold.shared.addIsGold(column: 1))
        XCTAssertEqual(DayListGold.shared.spreadAddCount(columns: 5), 1)
        XCTAssertFalse(DayListGold.shared.pillRingIsGold(held: true, inView: true))
        XCTAssertEqual(DayListGold.shared.heldRings(inView: true), 1)
        // Week 9 A15 (g07 10): the Calendar's gold is its now mark alone; Show, the lines and the Work label are ink.
        XCTAssertTrue(CalendarGold.shared.NOW_MARK_IS_GOLD)
        XCTAssertFalse(CalendarGold.shared.anyGoldBesideNowMark())
        XCTAssertFalse(CalendarGold.shared.SHOW_IS_GOLD)
        XCTAssertEqual(CalendarGold.shared.goldKinds(held: false), 1)
        // Week 10 A9 slice 7 (g09 5): the ⓘ's Close is the strong ink; the empty page keeps the now mark and Connect.
        XCTAssertFalse(CalendarGold.shared.INFO_CLOSE_IS_GOLD)
        XCTAssertEqual(CalendarGold.shared.emptyGoldCount(), 2)
        // Week 9 A15 (g07 10): an event's detail keeps one gold, Join; without a call link none.
        XCTAssertTrue(EventDetailGold.shared.JOIN_IS_GOLD)
        XCTAssertFalse(EventDetailGold.shared.anyGoldBesideJoin())
        XCTAssertEqual(EventDetailGold.shared.goldCount(hasJoin: true), 1)
        XCTAssertEqual(EventDetailGold.shared.goldCount(hasJoin: false), 0)
        // Walk-through 2026-12-06 A15: Study's one gold is the next session's button (the one on now, else the first Start).
        XCTAssertEqual(StudyPageGold.shared.sessionRowNamed(states: ["", "START", "ON", "START"]), 2)
        XCTAssertEqual(StudyPageGold.shared.goldNamed(states: ["DONE", ""], fitShown: true), StudyPageGold.Gold.fit)
        XCTAssertFalse(StudyPageGold.shared.ADD_ROW_IS_GOLD)
        XCTAssertFalse(StudyPageGold.shared.PILL_IS_GOLD)
        // Week 9 A15 (g08 6): the course ring is ink, so a page with a Start has one gold.
        XCTAssertFalse(StudyPageGold.shared.RING_IS_GOLD)
        // Walk-through 2026-12-06 A15: nothing on Obi's money check is gold; Plan's lead button is its one gold.
        XCTAssertFalse(MoneyCheckGold.shared.anyGold())
        XCTAssertFalse(MoneyCheckGold.shared.FIGURE_IS_GOLD)
        // Walk-through 2026-12-06 A15: Plan's sliders, bars, tiles, Stop counting, fun money's bar and Set read in the strong ink.
        XCTAssertFalse(MoneyPlanChartGold.shared.anyGold())
        XCTAssertTrue(MoneyPlanChartGold.shared.GOOD_DAY_IS_GOLD)
        // Walk-through 2026-12-06 A15: Plan's clear and save cards keep gold to the lead.
        XCTAssertFalse(MoneyPlanCardGold.shared.anyGold())
        // Walk-through 2026-12-06 A15: PAYING ABROAD's fee-free bar and Goals' empty card read in the page's ink.
        XCTAssertFalse(MoneyPlanRestGold.shared.anyGold())
        // Walk-through 2026-12-06 A15: the Brief keeps gold to Got it; Close, Listen and Done read in ink.
        XCTAssertFalse(BriefGold.shared.anyGoldBesideLead())
        XCTAssertTrue(BriefGold.shared.GOT_IT_IS_GOLD)
        // Walk-through 2026-12-06 A15: Routines keeps gold to its lead (+ Add, Run now, or Carry on while a run waits).
        XCTAssertFalse(RoutinesGold.shared.anyGoldBesideLead())
        XCTAssertTrue(RoutinesGold.shared.leadIsNew(runsGoing: 0))
        XCTAssertFalse(RoutinesGold.shared.leadIsNew(runsGoing: 1))
        // Week 8, A15: Routines' help is behind the ⓘ, in the Mac's words, and + Add steps back while a run waits.
        let routinesInfo = RoutinesPageRules.shared.info(yours: true, ideas: true, mac: true)
        XCTAssertTrue(routinesInfo.contains("Click a routine"))
        XCTAssertTrue(routinesInfo.hasSuffix(RoutineRules.shared.RULE_LINE))
        XCTAssertTrue(RoutinesPageRules.shared.quietAdd(runsGoing: 1))
        // Walk-through 2026-12-13 A15: New routine leads with the mic until it can be saved, then with Save.
        XCTAssertFalse(RoutinesGold.shared.saveLeads(canSave: false, listening: false))
        XCTAssertTrue(RoutinesGold.shared.saveLeads(canSave: true, listening: false))
        // Walk-through 2026-12-06 A15: Countdowns keeps gold to + Add (and its full-screen view to Done).
        XCTAssertFalse(CountdownsGold.shared.anyGoldBesideLead())
        XCTAssertTrue(CountdownsGold.shared.DONE_IS_GOLD)
        // Walk-through 2026-12-06 A15: the Vault keeps gold to "+ Add a document"; Your data's Export everything stays gold.
        XCTAssertFalse(VaultGold.shared.anyGoldBesideLead())
        XCTAssertFalse(VaultGold.shared.exportIsGold(onVault: true))
        XCTAssertTrue(VaultGold.shared.exportIsGold(onVault: false))
        // Found and fixing, week 8, A15: the Train queue keeps gold to "+ Add a link".
        XCTAssertTrue(QueueGold.shared.ADD_ROW_IS_GOLD)
        XCTAssertFalse(QueueGold.shared.anyGoldBesideLead())
        // Found and fixing, week 9, A14: a Done lately row's button says "Not done", never "Back", on the queue and Errands.
        XCTAssertEqual(QueueGold.shared.rowAction(done: true), "Not done")
        XCTAssertEqual(QueueGold.shared.NOT_DONE, "Not done")
        XCTAssertEqual(ErrandRules.shared.rowAction(done: true), "Not done")
        XCTAssertEqual(ErrandRules.shared.rowAction(done: false), "Done")
        // Found and fixing, week 8, A15: News keeps gold to its lead: none with nothing new, Topics with none chosen.
        XCTAssertFalse(NewsGold.shared.anyGoldBesideLead())
        XCTAssertEqual(NewsGold.shared.lead(place: NewsPlace.companion.EMPTY, topicsOpen: false), .topics)
        XCTAssertEqual(NewsGold.shared.lead(place: NewsPlace.companion.EMPTY, topicsOpen: true), .follow)
        // Found and fixing, week 8, A15: Money's Trading keeps gold to its lead; with no trade waiting, nothing is gold.
        XCTAssertFalse(TradingGold.shared.anyGoldBesideLead())
        XCTAssertFalse(TradingGold.shared.reviewIsGold(kestrel: nil))
        XCTAssertFalse(TradingExportRules.shared.LINE.contains("HMRC"))
        // Found and fixing, week 8, A15: Money's Spending keeps gold to Sort them; with every payment sorted, nothing is gold.
        XCTAssertFalse(SpendingGold.shared.anyGoldBesideLead())
        XCTAssertFalse(SpendingGold.shared.sortIsGold(m: nil))
        // Found and fixing, week 8, A15: Import, export and delete's one gold thing is Import once the account is named, else Done.
        XCTAssertFalse(MoneyDataGold.shared.anyGoldBesideLead())
        XCTAssertTrue(MoneyDataGold.shared.importIsGold(account: "Current account", busy: false))
        XCTAssertTrue(MoneyDataGold.shared.doneIsGold(account: "", busy: false))
        XCTAssertEqual(MoneyDataGold.shared.accountAfter(imported: "Savings", refused: false, typedNow: "Savings"), "")
        // Found and fixing, week 8, A15: Accounts keeps gold to Open Lunch Flow while his banks need him, its sheet to Done.
        XCTAssertFalse(MoneyAccountsGold.shared.anyGoldBesideLead())
        XCTAssertFalse(MoneyAccountsGold.shared.openBankIsGold(b: nil))
        XCTAssertTrue(MoneyAccountsGold.shared.SHEET_DONE_IS_GOLD)
        // Found and fixing, week 8, A15: Bills keeps gold to the paid bar, its popovers' warnings in amber.
        XCTAssertTrue(MoneyBillsGold.shared.BAR_IS_GOLD)
        XCTAssertFalse(MoneyBillsGold.shared.anyGoldBesideLead())
        // Found and fixing, week 8, A15: the side hustle's, shared costs' and Edit category's sheets keep gold to Done or Save.
        XCTAssertFalse(MoneyMoreGold.shared.anyGoldBesideLead())
        XCTAssertTrue(MoneyMoreGold.shared.saveIsGold(name: "Treats"))
        XCTAssertFalse(MoneyMoreGold.shared.saveIsGold(name: " "))
        // Found and fixing, week 10, A11 (g05 5): the shared costs say each figure once (no £0 line, no repeated sums).
        XCTAssertTrue(MoneyShared.shared.FIGURES_SAID_ONCE)
        // Found and fixing, week 8, A15: a payment's sheet keeps gold to Done, or to Create once a new category has a name.
        XCTAssertFalse(MoneyPaymentGold.shared.anyGoldBesideLead())
        XCTAssertTrue(MoneyPaymentGold.shared.createIsGold(making: true, name: "Treats"))
        XCTAssertFalse(MoneyPaymentGold.shared.doneIsGold(making: true, name: "Treats"))
        XCTAssertTrue(MoneyPaymentGold.shared.doneIsGold(making: true, name: " "))
        // Found and fixing, week 8, A15: Week ahead keeps gold to Listen; a line that needs a look is amber.
        XCTAssertTrue(WeekAheadGold.shared.LISTEN_IS_GOLD)
        XCTAssertFalse(WeekAheadGold.shared.anyGoldBesideLead())
        // Found and fixing, week 8, A15: the task sheet keeps gold to Done, and to none beside a list with its own.
        XCTAssertTrue(TaskSheetGold.shared.doneIsGold(besideLead: false))
        XCTAssertFalse(TaskSheetGold.shared.doneIsGold(besideLead: true))
        XCTAssertFalse(TaskSheetGold.shared.anyGoldBesideLead())
        // Found and fixing, week 9, A10 (g01 11): the task detail's rows take their own height, no band over the pills.
        XCTAssertFalse(TaskSheetLayout.shared.ROWS_FILL_PANE)
        XCTAssertEqual(TaskSheetLayout.shared.bandUnderRows(rowsDp: 240, roomDp: 440), 0)
        // Found and fixing, week 8, A15: the whole day's Close is in the strong ink (the bedside clock's rule).
        XCTAssertFalse(BedsideGold.shared.anyGoldBesideLink())
        // Walk-through 2026-12-06 A15: the Vault in the page shape, its help said once in the ⓘ.
        XCTAssertTrue(VaultPage.shared.info(device: DataExport.shared.MAC, deviceLine: "").hasPrefix(DocumentRules.shared.VAULT_LINE))
        // Found and fixing, week 8, A15: Your data's help is behind its ⓘ; its export is gold until the file is saved.
        XCTAssertTrue(YourDataPageRules.shared.info(device: DataExport.shared.MAC, deviceLine: "").hasSuffix(VaultPage.shared.EXPORT_FILE))
        XCTAssertTrue(YourDataPageRules.shared.exportIsGold(onVault: false, total: 2, saved: false))
        XCTAssertFalse(YourDataPageRules.shared.exportIsGold(onVault: false, total: 2, saved: true))
        // Walk-through 2026-12-20 A8 (g22 9): an empty Vault leaves the export out; Your data draws no dimmed button.
        XCTAssertFalse(YourDataPageRules.shared.showsExport(onVault: true, summary: ExportSummary(total: 0, totalLine: "Nothing to export yet", partsLine: "")))
        XCTAssertTrue(YourDataPageRules.shared.showsExport(onVault: false, summary: nil))
        XCTAssertFalse(YourDataPageRules.shared.showsButton(summary: ExportSummary(total: 0, totalLine: "Nothing to export yet", partsLine: "")))
        // Walk-through 2026-12-20 A9 (g22 9): only documents kept are counted by the Vault's own line, not again by its export.
        let docsOnly = ExportSummary(total: 6, totalLine: "6 documents", partsLine: "")
        XCTAssertFalse(YourDataPageRules.shared.showsCount(onVault: true, summary: docsOnly))
        XCTAssertTrue(YourDataPageRules.shared.showsCount(onVault: false, summary: docsOnly))
        // Found and fixing, week 8, A15: Tomorrow keeps gold to + Add, whose line is read as the Day list's.
        XCTAssertFalse(TomorrowPageRules.shared.CLOSE_IS_GOLD)
        XCTAssertTrue(TomorrowPageRules.shared.canAdd(text: TomorrowPageRules.shared.addSheet.hint))
        XCTAssertFalse(TomorrowPageRules.shared.canAdd(text: "30m"))
        XCTAssertTrue(TomorrowPageRules.shared.info(mac: true).contains("click its name"))
        XCTAssertTrue(VaultPage.shared.ADD_IN_HEADER)
        // Walk-through 2026-12-06 A15: Mail keeps one gold, its lead (the first Connect, an ended sign-in's Reconnect, or Approve).
        XCTAssertFalse(MailPageGold.shared.anyGoldBesideLead())
        let calmMail = MailAccountsView(header: "Mail", rows: [], emptyLine: "Nothing connected",
                                        connects: [MailConnect(provider: "google", label: "Connect Gmail", note: "", gold: true)],
                                        toConnect: nil, autopilot: nil, rules: [], rulesLine: nil, repliesLine: nil)
        XCTAssertEqual(MailPageGold.shared.leadKind(v: calmMail), MailPageGold.shared.CONNECT)
        XCTAssertEqual(MailPageGold.shared.goldCount(v: calmMail), 1)
        XCTAssertEqual(MailPageGold.shared.leadRow(v: calmMail), -1)
        // Week 8, A15: Mail's help is behind the ⓘ; chases are in it only once Autopilot runs.
        XCTAssertTrue(MailPageRules.shared.info(view: nil).hasPrefix(MailAccountRules.shared.HEADER))
        XCTAssertFalse(MailPageRules.shared.info(view: calmMail).contains(FollowUpWaitsRules.shared.HELP))
        // Walk-through 2026-12-06 A15: To decide keeps gold to its first answer; the rest outlined in the strong ink.
        XCTAssertFalse(NeedsYouDecideGold.shared.anyGoldBesideLead())
        XCTAssertEqual(NeedsYouDecideGold.shared.goldCount(answers: 3), 1)
        // Walk-through 2026-12-06 A15: Needs you keeps one gold, the first open group's lead; chips, foot and Adds never.
        XCTAssertFalse(NeedsYouPageGold.shared.anyGoldBesideLead())
        XCTAssertFalse(NeedsYouPageGold.shared.MAIL_GROUP_INK_IS_GOLD || NeedsYouPageGold.shared.PAGER_IS_GOLD || NeedsYouPageGold.shared.INITIALS_ARE_GOLD)
        // Week 10 A9 slice 3: an opened chat's Reply and the Mac's Undo on Needs you are never gold.
        XCTAssertFalse(NeedsYouPageGold.shared.CHAT_REPLY_IS_GOLD || NeedsYouPageGold.shared.UNDO_IS_GOLD)
        // Lists keeps gold to + Add, and its sheets to their own lead (week 8 A15).
        XCTAssertTrue(ListsGold.shared.ADD_IS_GOLD)
        XCTAssertFalse(ListsGold.shared.anyGoldBesideLead())
        XCTAssertFalse(ListsGold.shared.anyGoldBesideSheetLead())
        // Week 9 A15 (g12 13): only the picked tab is the strong ink, a tab with something due reads like the rest.
        XCTAssertEqual(ListsGold.shared.tabInk(selected: false, due: 2), PageInk.quiet)
        XCTAssertEqual(ListsGold.shared.tabInk(selected: true, due: 0), PageInk.strong)
        XCTAssertEqual(ListsGold.shared.strongTabs(selected: 4, dues: [2, 0, 1, 1, 0].map { KotlinInt(int: $0) }), 1)
        // Week 10 A9 slice 9 (g04 6, g05 4): Money's chosen tab and Ask Obi's question are never gold.
        XCTAssertFalse(MoneyTabGold.shared.TAB_IS_GOLD || MoneyTabGold.shared.QUESTION_IS_GOLD)
        XCTAssertEqual(MoneyTabGold.shared.tabInk(chosen: true), PageInk.strong)
        XCTAssertEqual(MoneyTabGold.shared.goldBesideLead(), 0)
        // Week 10 A9 slice 14 (g19 6): Ask's chosen hub tab is the strong ink, so See all is the one gold while searching.
        XCTAssertFalse(AskSearchGold.shared.TAB_IS_GOLD)
        XCTAssertEqual(AskSearchGold.shared.tabInk(chosen: true), PageInk.strong)
        XCTAssertEqual(AskSearchGold.shared.strongTabs(chosen: AskTab.life), 1)
        XCTAssertEqual(AskSearchGold.shared.goldWhileSearching(seeAll: true), 1)
        // Week 10 A9 slice 15 (g22 2): Reading's and People's Undo is the strong ink, so + Add is the one gold after an add.
        XCTAssertFalse(ReadingPeopleGold.shared.UNDO_IS_GOLD)
        XCTAssertEqual(ReadingPeopleGold.shared.goldAfterAdd(undoShown: true), 1)
        // Week 10 A9 (g20 5): Settings' Topics… and Play the opening are the strong ink; only the Motion check's fix is gold.
        XCTAssertFalse(SettingsGold.shared.TOPICS_IS_GOLD)
        XCTAssertFalse(SettingsGold.shared.PLAY_OPENING_IS_GOLD)
        XCTAssertEqual(SettingsGold.shared.goldCount(fixShown: false), 0)
        XCTAssertEqual(SettingsGold.shared.goldCount(fixShown: true), 1)
        let pageLead = NeedsYouPageGold.shared.lead(decideLeads: false, fyiLeads: true, mailLeads: true)
        XCTAssertTrue(NeedsYouPageGold.shared.isGold(lead: pageLead, group: .fyi))
        XCTAssertFalse(NeedsYouPageGold.shared.isGold(lead: pageLead, group: .mail))
        let biscuits = try await core.addHabitToList(title: "No biscuits", avoid: true, list: "All day", perWeek: 7, remindAt: nil)
        _ = try await core.addHabitToList(title: "Long walk", avoid: false, list: "Weekend", perWeek: 2, remindAt: KotlinInt(int: 540))
        let today = core.goalsView.value.today
        _ = try await core.setHabitMark(id: biscuits, day: today, mark: HabitMark.clear.next())
        let b = core.habitBoard(view: core.goalsView.value, selected: 6, list: HabitBoardRules.shared.ALL)
        XCTAssertEqual(b.groups.map(\.title), ["All day", "Weekend"])
        XCTAssertEqual(b.doneLine, "1 of 2 done today")
        let row = try XCTUnwrap(b.groups.first?.rows.first)
        XCTAssertTrue(row.avoid)
        XCTAssertEqual(row.mark.name, HabitMark.done.name)
        XCTAssertEqual(row.markLabel, "Done, tap for missed")
        XCTAssertEqual(b.chips.map(\.name), ["All", "Morning", "All day", "Night time", "Weekend"])
        XCTAssertEqual(HabitBoardRules.shared.markedLine(m: row.mark.next()), "Marked missed")
        // A circle on its way is drawn over the goals before the core's view comes back.
        let key = HabitBoardRules.shared.key(habitId: biscuits, day: today)
        let shown = HabitBoardRules.shared.shown(view: core.goalsView.value, pending: [key: HabitMark.missed])
        let drawn = core.habitBoard(view: shown, selected: 6, list: "All day")
        XCTAssertEqual(drawn.groups.first?.rows.first?.mark.name, HabitMark.missed.name)
        XCTAssertEqual(HabitBoardRules.shared.cleanList(raw: "  night TIME "), HabitBoardRules.shared.NIGHT)
        // Slice 3: the reminder set on + Add reaches the row, Off clears it, and the four weeks are there.
        let walk = try XCTUnwrap(b.groups.last?.rows.first)
        XCTAssertEqual(walk.remindAt?.intValue, 540)
        XCTAssertEqual(walk.reminderLine, "Reminder 09:00")
        XCTAssertEqual(row.reminderLine, HabitBoardRules.shared.NO_REMINDER)
        XCTAssertEqual(row.history.weeks.count, 4)
        XCTAssertEqual(row.history.weeks.first?.count, 7)
        XCTAssertEqual(row.history.doneLine, "Added today · its days build up here")
        // Walk-through week 5, A17: the open habit's settings are menus built from the core's sheets; a pick sends
        // back only what changes.
        let settings = HabitSettingChoiceRules.shared
        XCTAssertEqual(settings.reminderRow(r: walk).value, "Every day · 09:00")
        XCTAssertEqual(settings.kindRow(r: row).value, "Avoid")
        XCTAssertEqual(settings.kindNamed(r: row, name: HabitBoardRules.shared.DO)?.boolValue, false)
        XCTAssertNil(settings.kindNamed(r: row, name: HabitBoardRules.shared.AVOID))
        XCTAssertEqual(settings.listSheet(r: walk, lists: b.lists).choices.filter { $0.lit }.map(\.label), ["Weekend"])
        XCTAssertEqual(settings.listNamed(r: walk, lists: b.lists, name: "Morning"), "Morning")
        XCTAssertNil(settings.reminderNamed(r: walk, name: settings.REMIND_ON))
        XCTAssertNil(settings.reminderNamed(r: walk, name: settings.REMIND_OFF)?.minute)
        XCTAssertNotNil(settings.reminderNamed(r: walk, name: settings.REMIND_OFF))
        _ = try await core.setHabitReminder(id: walk.id, minute: nil)
        let off = core.habitBoard(view: core.goalsView.value, selected: 6, list: "Weekend")
        XCTAssertNil(off.groups.first?.rows.first?.remindAt)
        XCTAssertEqual(NoticeSource.habits.label, "Habit reminders")
        // Walk-through 2026-12-01 A19: the list chips are one Showing row whose menu says what each list shows.
        let showing = HabitShowChoiceRules.shared
        XCTAssertEqual(showing.row(b: b).value, "All lists")
        XCTAssertEqual(showing.sheet(b: b).choices.map(\.label), ["All lists", "Morning", "All day", "Night time", "Weekend", "+ New list"])
        XCTAssertEqual(showing.sheet(b: b).choices[4].line, "Your own list · 1 habit")
        XCTAssertEqual(showing.named(b: b, name: "Weekend"), "Weekend")
        XCTAssertEqual(showing.named(b: b, name: showing.NEW_LIST), showing.NEW_LIST)
        XCTAssertNil(showing.named(b: b, name: "All"))
        // Week 9, A14 (g06 8): + New list is the menu's one add, below a divider, not one of the picks.
        XCTAssertEqual(showing.sheet(b: b).choices.filter { ChoiceSheetGold.shared.isAdd(choice: $0) }.map(\.label), ["+ New list"])
    }

    func testLeaveSteppersShareTheWidestValue() {
        XCTAssertEqual(LeavePageRules.shared.STEPPER_WIDEST, "60 days")
        // Found and fixing, week 8, A12: nothing booked or entered is a blank page with one button, on the Mac too.
        XCTAssertTrue(LeavePageRules.shared.blank(view: LeaveView.companion.EMPTY))
        XCTAssertNil(LeavePageRules.shared.headerLine(view: LeaveView.companion.EMPTY))
        // Week 10 A11 (g26 4): the header is the leave year alone; the view's year line isn't drawn under it.
        XCTAssertFalse(LeavePageRules.shared.YEAR_LINE_DRAWN)
        XCTAssertEqual(LeavePageRules.shared.page(view: LeaveView.companion.EMPTY, today: 20_000).tileCount, 0)
        XCTAssertTrue(SchoolPageRules.shared.blank(view: SchoolView.companion.EMPTY))
        XCTAssertEqual(SchoolPageRules.shared.page(view: SchoolView.companion.EMPTY, today: 20_000).cardCount, 0)
        XCTAssertEqual(LeavePageRules.shared.yearStartLabel(month: 4), "1 Apr")
    }

    /// Week 9, A15 (g19 7): a day off's sheet keeps one gold (I'll work from home), the council card one Fill in.
    func testSchoolSheetsKeepOneGold() {
        XCTAssertEqual(SchoolPageGold.shared.goldBesideHome(), 0)
        XCTAssertTrue(SchoolPageGold.shared.HOME_IS_GOLD)
        let a = TermChoice(id: "a", name: "Oakfield Council", line: "Autumn half term 26 Oct")
        let b = TermChoice(id: "b", name: "Elmside Council", line: "Autumn half term 2 Nov")
        let card = SchoolTermCard(title: "Holidays", line: "Pick", choices: [a, b], filled: nil, refresh: nil)
        XCTAssertTrue(SchoolPageGold.shared.fillInGold(card: card, index: 0))
        XCTAssertFalse(SchoolPageGold.shared.fillInGold(card: card, index: 1))
        XCTAssertEqual(SchoolPageGold.shared.councilGold(card: card), 1)
        // Week 10, A9 (g21 5): a date's sheet: Done in the strong ink, To a day… gold only with no cover question.
        XCTAssertFalse(SchoolPageGold.shared.SHEET_CLOSE_IS_GOLD)
        XCTAssertTrue(SchoolPageGold.shared.toDayGold(asksCover: false))
        XCTAssertFalse(SchoolPageGold.shared.toDayGold(asksCover: true))
        XCTAssertEqual(SchoolPageGold.shared.rowSheetGold(asksCover: true, dated: true), 1)
    }

    /// Tidied mail, slice 3: the row's swipes (the Mac's context menu) and Not junk on a junk email come through the bridge.
    func testTidiedMailSwipesAndNotJunkReachTheMac() {
        let at: Int64 = 1_800_000_000_000
        let promo = MailTidiedEmail(key: "k1", tidy: .archive, sort: nil, receivedAtMs: at - 60_000, from: "Deliveroo",
                                    domain: "shop.example", subject: "2 for 1", pence: nil, unsubscribe: false, preview: nil)
        let junk = MailTidiedEmail(key: "k2", tidy: .junkTrash, sort: nil, receivedAtMs: at - 60_000, from: "Prize Desk",
                                   domain: "win.example", subject: "You won", pence: nil, unsubscribe: false, preview: nil)
        let counts: [MailTidy: KotlinInt] = [.archive: KotlinInt(int: 1), .junkTrash: KotlinInt(int: 1)]
        let fields = MailAutopilotRules.shared.batchFields(atMs: at, account: "Personal", counts: counts, receipts: [], returns: 0, warranties: 0)
            .merging(MailTidiedRules.shared.fields(emails: [promo, junk])) { _, b in b }
        guard let b = MailAutopilotRules.shared.readBatch(id: "mt1", f: fields) else { return XCTFail("no batch") }
        let now = at + 60_000
        let sw = MailTidiedAskRules.shared.swipes(b: b, e: promo, nowMs: now)
        XCTAssertEqual(sw.right?.name, "PUT_BACK")
        XCTAssertEqual(sw.left?.name, "TRASH")
        XCTAssertEqual(sw.rightLabel, "Put back")
        let js = MailTidiedAskRules.shared.swipes(b: b, e: junk, nowMs: now)
        XCTAssertEqual(js.rightLabel, "Put back in Junk")
        XCTAssertNil(js.left)
        XCTAssertTrue(MailTidiedAskRules.shared.available(b: b, e: junk, nowMs: now).contains(MailTidiedAction.notJunk))
        XCTAssertFalse(MailTidiedAskRules.shared.available(b: b, e: promo, nowMs: now).contains(MailTidiedAction.notJunk))
        XCTAssertEqual(MailTidiedAskRules.shared.notJunkLabel(from: "Prize Desk"), "Not junk · keep Prize Desk")
    }

    /// Walk-through 2026-12-01 A16: Plan has one gold button, the first of Make it a goal · Use this plan · Start counting.
    func testPlanHasOneGoldButton() {
        let r = MoneyPlanLayout.shared
        XCTAssertEqual(r.lead(save: true, clear: true), r.LEAD_SAVE)
        XCTAssertEqual(r.lead(save: false, clear: true), r.LEAD_CLEAR)
        XCTAssertEqual(r.lead(save: false, clear: false), r.LEAD_COUNT)
        // Week 10 A9 (g06 2): the forecast's chosen span and fun money's chosen amount are never brass beside the lead.
        XCTAssertFalse(MoneyPlanChipGold.shared.SPAN_CHIP_IS_GOLD || MoneyPlanChipGold.shared.FUN_CHIP_IS_GOLD)
        XCTAssertEqual(MoneyPlanChipGold.shared.chipInk(chosen: true), PageInk.strong)
        XCTAssertEqual(MoneyPlanChipGold.shared.goldBesideLead(spanChosen: true, funChosen: true), 0)
    }

    /// Week 10 A11 (g13 5): Lists' line says only what its tiles don't, and the tiles are numbers, on the Mac too.
    func testListsLineSaysOnlyWhatTheTilesDontOnTheMac() {
        let rules = ListsPageRules.shared
        XCTAssertTrue(rules.LINE_SAYS_ONLY_WHAT_TILES_DONT)
        let empty = ListsView.companion.EMPTY
        XCTAssertNil(rules.beyondTiles(view: empty))
        XCTAssertEqual(rules.tiles(view: empty, today: 0).map { $0.number }, ["0", "0", "0"])
        XCTAssertEqual(rules.PROMISES_LABEL, "promised or awaited")
    }

    /// Week 10 A10 (g13 6): every list empty is one card under the header on the Mac too, with no tabs over nothing.
    func testBlankListsPageIsOneCardOnTheMac() {
        let rules = ListsPageRules.shared
        let blank = ListsView.companion.EMPTY
        XCTAssertTrue(rules.showsBlankCard(view: blank))
        XCTAssertFalse(rules.showsTabs(view: blank))
        XCTAssertNil(rules.summaryShown(view: blank))
        XCTAssertEqual(rules.ADD_FIRST, "Add to a list")
        XCTAssertFalse(LifePageRules.shared.addShown(emptyCardAdds: rules.showsBlankCard(view: blank)))
    }

    /// Week 10 A10 (g25 2): a blank Vault is one card with its one Add a document on the Mac too; + Add steps back.
    func testBlankVaultIsOneCardOnTheMac() {
        let page = VaultPage.shared
        let blank = DocumentsView.companion.EMPTY
        XCTAssertFalse(page.blank(view: nil))
        XCTAssertTrue(page.blank(view: blank))
        XCTAssertFalse(page.showsLabel(view: blank))
        XCTAssertEqual(page.ADD_FIRST, "Add a document")
        XCTAssertTrue(page.BLANK_CARD_LINE.hasPrefix(DocumentRules.shared.EMPTY_LINE))
        XCTAssertFalse(LifePageRules.shared.addShown(emptyCardAdds: page.blank(view: blank)))
    }

    /// Week 10 A10 (g09 7): an empty Agenda folds the days after tomorrow into one stretch on the Mac too.
    func testEmptyAgendaFoldsAfterTomorrowOnTheMac() {
        XCTAssertEqual(CalendarAgenda.shared.NOTHING_BUT_WORK, "Work days only")
    }

    /// Week 10 A10 (g10 3): an empty Fasting page says it once in one card on the Mac too, no headings over help lines.
    func testBlankFastingIsOneCardOnTheMac() {
        XCTAssertEqual(FastingScreenRules.shared.BLANK_LINE, "No fasts yet.")
        XCTAssertFalse(FastingScreenRules.shared.BLANK_HOW.isEmpty)
    }
}
