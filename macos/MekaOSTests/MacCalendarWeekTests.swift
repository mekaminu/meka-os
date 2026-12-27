@preconcurrency import MekaKit
@testable import MekaOS
import XCTest

/// Calendar → Week on the Mac (Option A, approved 2026-11-10): the view, its days and its steps come from core
/// CalendarWeekRules, shared with the Fold.
final class MacCalendarWeekTests: XCTestCase {
    private let rules = CalendarWeekRules.shared
    /// Monday 9 November 2026.
    private let monday: Int64 = 20766

    func testCalendarOpensOnWeekAndKnowsBoardAndAgenda() {
        XCTAssertEqual(CalendarMode.companion.of(id: nil), CalendarMode.week)
        XCTAssertEqual(CalendarMode.companion.of(id: "board"), CalendarMode.board)
        XCTAssertEqual(CalendarMode.companion.of(id: "agenda"), CalendarMode.agenda)
        XCTAssertEqual([CalendarMode.week, CalendarMode.board, CalendarMode.agenda].map(\.label), ["Week", "Board", "Agenda"])
    }

    func testTheMacShowsFiveDaysUnlessSevenWereChosen() {
        XCTAssertEqual(rules.openDays(stored: nil), 5)
        XCTAssertEqual(rules.openDays(stored: KotlinInt(value: 7)), 7)
        XCTAssertEqual(rules.openDays(stored: KotlinInt(value: 3)), 5)
        XCTAssertEqual(rules.OPEN_DAYS.map(\.int32Value), [5, 7])
        XCTAssertEqual(rules.daysLabel(n: 7), "7 days")
    }

    func testAWeekStartsOnMondayAndStepsAWeekAtATime() {
        XCTAssertEqual(rules.start(anchor: monday + 3, count: 5), monday)
        XCTAssertEqual(rules.start(anchor: monday + 6, count: 7), monday)
        XCTAssertEqual(rules.step(start: monday, count: 5, delta: 1), monday + 7)
        XCTAssertEqual(rules.step(start: monday, count: 7, delta: -1), monday - 7)
    }

    func testTheGridRunsFromEightToNineAtFortyPointsAnHour() {
        XCTAssertEqual(rules.hours.first, "08:00")
        XCTAssertEqual(rules.hours.last, "20:00")
        XCTAssertEqual(rules.heightDp(hourDp: rules.HOUR_DP), 13 * 40)
        XCTAssertEqual(rules.minuteDp(minute: 9 * 60 + 30, hourDp: rules.HOUR_DP), 60)
        XCTAssertEqual(rules.hoursLabel(minutes: 348), "5 h 50")
    }

    func testTheGridStartsEarlierForAnEarlyGym() {
        // Walk-through 2026-12-01, A14: a grid holding a 07:00 gym runs from 07:00, the 09:00 line two hours down.
        XCTAssertEqual(rules.hourLabels(firstHour: 7, endHour: 21, folded: false).first, "07:00")
        XCTAssertEqual(rules.hourLabels(firstHour: 7, endHour: 23, folded: true).last, "22")
        XCTAssertEqual(rules.minuteDp(minute: 9 * 60, hourDp: rules.HOUR_DP, firstHour: 7, endHour: 21), 80)
        XCTAssertEqual(rules.EARLIEST_HOUR, 6)
    }

    func testASchoolDayOffReachesSwiftForTheChipsAmber() {
        // Walk-through 2026-12-01, A14 (g4a 6): an INSET day on an office day carries the amber dot and says why.
        XCTAssertTrue(SchoolMailRules.shared.isSchoolOff(title: "Inset day"))
        XCTAssertFalse(SchoolMailRules.shared.isSchoolOff(title: "Book fair"))
        XCTAssertEqual(rules.SCHOOL_OFF_SPOKEN, "no school while you're at work")
    }

    func testATitleWrapsToTheLinesItsBlockHolds() {
        // Found and fixing week 10, A2 (g09 1): an hour's block (38 pt) gives the title two lines, its time under one only;
        // a strip chip wraps to two lines before it is cut.
        XCTAssertEqual(rules.titleLines(heightDp: 38, oneLine: false, showsTime: true), 2)
        XCTAssertEqual(rules.titleLines(heightDp: 58, oneLine: false, showsTime: true), 3)
        XCTAssertEqual(rules.titleLines(heightDp: 18, oneLine: true, showsTime: true), 1)
        XCTAssertEqual(rules.titleLines(heightDp: 28, oneLine: true, showsTime: true), 2)
        XCTAssertFalse(rules.timeBeside(heightDp: 28, widthDp: 200))
        XCTAssertTrue(rules.timeBeside(heightDp: 18, widthDp: 200))
        XCTAssertTrue(rules.timeFitsUnder(titleLineCount: 1, heightDp: 38))
        XCTAssertFalse(rules.timeFitsUnder(titleLineCount: 2, heightDp: 38))
        XCTAssertEqual(rules.CHIP_LINES, 2)
    }

    func testHourLabelsSitOnTheirLinesAndShortBlocksAreOneLine() {
        // Centred on the line (7 pt up), the first kept inside the grid; under 33 pt a block is one line (a 45 min call).
        XCTAssertEqual(rules.hourLabelTopDp(index: 0, hourDp: rules.HOUR_DP), 0)
        XCTAssertEqual(rules.hourLabelTopDp(index: 2, hourDp: rules.HOUR_DP), 73)
        XCTAssertEqual(rules.TWO_LINE_DP, 33)
        XCTAssertEqual(rules.allDayLabel(folded: false), "all day")
    }

    func testADraggedEventSnapsToQuarterHoursAndDaysInView() {
        // A 10:00 event: 130 pt across 100 pt columns is a day; 25 pt down at 40 pt an hour is 45 minutes (to the quarter).
        let d = rules.dropAt(startMinute: 600, dayIndex: 0, startEpochDay: monday, count: 5, dxDp: 130, dyDp: 25, columnDp: 100, hourDp: 40, today: monday)
        XCTAssertEqual(d?.days, 1)
        XCTAssertEqual(d?.minutes, 45)
        XCTAssertEqual(d?.hint, "Move to Tomorrow · 10:45")
        // Let go where it was: nothing moves; far right from Friday: it stays on Friday.
        XCTAssertNil(rules.dropAt(startMinute: 600, dayIndex: 2, startEpochDay: monday, count: 5, dxDp: 20, dyDp: 4, columnDp: 100, hourDp: 40, today: monday))
        XCTAssertEqual(rules.dropAt(startMinute: 600, dayIndex: 4, startEpochDay: monday, count: 5, dxDp: 900, dyDp: 40, columnDp: 100, hourDp: 40, today: monday)?.days, 0)
    }
}
