@preconcurrency import MekaKit
@testable import MekaOS
import XCTest

/// Setup on the Mac (Setup checklist): which steps' buttons the Mac can do itself, and the day "Not today" counts.
final class SetupSheetTests: XCTestCase {
    @MainActor
    func testTheMacDoesItsOwnStepsAndLeavesThePhonesToThePhone() {
        func step(_ fix: SetupFix, _ state: SetupState = .todo) -> SetupStep {
            SetupStep(key: "k", title: "t", line: "l", state: state, fix: fix, fixLabel: "Fix")
        }
        XCTAssertTrue(SetupSheet.fixHere(step(.calendars)))
        XCTAssertTrue(SetupSheet.fixHere(step(.voice)))
        XCTAssertTrue(SetupSheet.fixHere(step(.notifications)))
        // Recovery key, slice 3: the Mac makes one in its own sheet.
        XCTAssertTrue(SetupSheet.fixHere(step(.recovery)))
        // About you (rule 13, slice 1): its sheet is on the Mac too.
        XCTAssertTrue(SetupSheet.fixHere(step(.aboutYou)))
        // Mail (Inbox autopilot, slice 1b): its sheet is on the Mac too.
        XCTAssertTrue(SetupSheet.fixHere(step(.mail)))
        XCTAssertFalse(SetupSheet.fixHere(step(.callRole)))
        XCTAssertFalse(SetupSheet.fixHere(step(.battery)))
        XCTAssertFalse(SetupSheet.fixHere(step(.notificationAccess)))
        // A done step has no button.
        XCTAssertFalse(SetupSheet.fixHere(step(.calendars, .done)))
        XCTAssertEqual(MoreItem.setup.label, "Setup")
    }

    /// Found and fixing, week 8, A15: the one gold button is always a step the Mac itself can do, never the phone's.
    @MainActor
    func testTheGoldButtonIsOneTheMacCanDo() {
        XCTAssertFalse(SetupGold.shared.anyGoldBesideLead())
        let fixes: [SetupFix] = [.calendars, .work, .voice, .notificationAccess, .callRole, .battery, .notifications, .recovery, .screenSaver, .aboutYou, .mail]
        for fix in fixes {
            let step = SetupStep(key: "k", title: "t", line: "l", state: .todo, fix: fix, fixLabel: "Fix")
            let view = SetupView(sections: [SetupSection(title: "s", steps: [step])], done: 0, total: 1, toDo: 1,
                                 summary: "", todayLine: nil, checkedAtMs: 0)
            XCTAssertEqual(SetupGold.shared.lead(view: view, mac: true) == "k", SetupSheet.fixHere(step))
        }
    }

    @MainActor
    func testTodayIsTheLocalDayAsTheCoreCountsIt() {
        let london = TimeZone(identifier: "Europe/London")!
        // Fri 9 Oct 2026 23:30 UTC is already Saturday 10 Oct in London (BST).
        let late = Date(timeIntervalSince1970: 1_791_588_600)
        XCTAssertEqual(SetupSheet.today(late, zone: london), SetupSheet.today(late, zone: TimeZone(identifier: "UTC")!) + 1)
        XCTAssertEqual(SetupSheet.today(Date(timeIntervalSince1970: 0), zone: TimeZone(identifier: "UTC")!), 0)
    }
}
