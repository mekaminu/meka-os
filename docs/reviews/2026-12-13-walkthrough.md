# Weekly walk-through, 2026-12-13 (quality gate (5), week 8)

**How:** the 666 screenshots that changed since last week's set (`screens` branch, 730e849b → 21ce5b78, CI run 2592 →
2709), split in twenty-two groups of 22–43 and read by twenty-two fresh reviewers who did not build the screens
(**every shot was read**, 666 of 666), folded and open, dark and light, against `docs/design/`, the look's six rules and
last week's section A (`2026-12-06-walkthrough.md`) in each area. The Mac still isn't covered (no Mac shots on the
branch). Each reviewer's findings are in section C (condensed); section A is the ranked list to fix. Each item is a
reviewer's reading: the fixing run confirms it in the code first (a real sum or rule to fix, or a shot's fixture to make
agree) before changing anything; a few are marked "unsure". Group codes (by what each actually held): g1 Needs you,
g2 Money, g3 Review, Goals, Habits, g4a Day list, Calendar, Calendars, g4b Calendars, Study, Fasting, g5a Today, Brief,
g5b Brief, Tomorrow, Week ahead, Hello, g6 Shutdown, Bedside, Watch, Train queue, g7a Lists, Mail, Working on, g7b Working
on, News, g8a Work mode, Obi on calls, Speaking up, g8b Speaking up, Notifications, Health, g9a AI, Obi's voice, Voice
notes, Routines, Family, Activity, g9b Activity, Your data, Ask, Talk, What Navilife may do, Your team, g10 Recovery key,
Settings, About you, Setup, Protected time, g11 Trips, Trip lists, School, Reading, People, Life admin, g12 Kids, Gifts,
Facts, Errands, Emergency, Dinners, g13a Date night, Car, Bins, Appointments, g13b Appointments, Vault, Leave, Countdowns.

**From 6 Dec, now fixed (reviewers' re-check):** the possible scam has its own card (A3); Needs you's ghost stack, Mail
to answer's edge and Ten-minute strip, light Messages dividers, Dentist "Due today" (A13); Week ahead's and the
Calendar's Wednesday, Brief "one" = Today "one", Bedside's Shutdown "7 done today" (A1); Reflect's labels, the Habits
sheet's scrim, Gifts' See all, Today's heads-up, "Renew the car / insurance", open Board titles wrap whole (A6); Errands'
status (A7); Appointments' kept count, Kids' "1 thing in 7 days", Fasting's Mon–Sun week, People's "chase", Life
admin's order, Reading's Up next, Brief topics "+2", Today's "On now", Leave's tile (A9); work-hour clashes on the
Calendar ("Was during work") (A10); Renewals' Coming up/All, Work mode's Block greyed, Calendars' read-only, Bins'
Christmas example, Countdowns' hint, Done reviewing's order (A11); Promises by-hand, Date night one ≠ many, Sunday reset,
AI spend, School by-hand, Review's reflections (A12); Work's grey bars (A14); unsorted payments no longer Wants and
category colours fixed (A5). Header lines repeating tiles gone on Facts, Errands, Dinners, People, Trips; one gold
thing on Shutdown, Gifts, Dinners, Work mode, Habits.
**Partly fixed:** Needs you's and Mail's counts (A2: now 6 vs 7), the Day list total (A4: moves, but by 30 for a 15),
Balance's flat 45 min (A8: timed titles read, untimed still 45), the Spam ⓘ sheet (Close added, still runs to the edge),
Study's sessions said three times (numbers agree now), Activity's faint grey (g9a: fixed, g9b: still faint on "Why:").
**Still there:** Money's numbers (A5), the Undo bar over Merge (A6), the open Board's sliced Wednesday (A6), Thursday's
school call (A1), clashes unmarked on Week ahead and the Brief (A10), the look's rules (A15).

## A · Found and fixing (no mockup needed), ranked

1. **Day-shaped screens still disagree** (high, fixture/real-looking, A1 rest): Today's "SCHEDULE · … · 3 EVENTS" over
   "2 earlier ›" while the Brief says "6 events" for the same Wednesday (`Timeline.kt` summary; g5a 1); the Day list's
   Wednesday shows only "Dinner with Grandma Rose" as a gap line, never work/commute, Call with Priya or the swimming
   lesson, yet offers "Fit times from 19:15" from that lesson (DayListScreensTest pins one break; g4a 2); Thursday's
   school call all-day on the Calendar's week grid, "about 16:50" on the open Board (g4a 3); the Next tile skips the
   17:30 commute in "one" but shows it in empty/fasting (g5a 3); Shutdown "many" suggests a 06:00 alarm, Bedside says
   06:30 the same night (g6 5); Calendars' "3 events in the next 30 days" vs the Calendar's 9 (g4a 6); the fasting
   card on the Brief's "many" day but not Today's (g5a 7).
2. **The Day list adds 30 min for a 15 min task and moves rows silently** (high, real-looking, A4 rest): Wednesday "1 h"
   becomes "1 h 30" after "Added "Pay the nursery" · 15 min", because Pay the window cleaner gains a "15 min" pill it
   didn't have; Complete feedbacks 21:30 → 19:30 and Call the school 22:00 → 21:30 with no word (the test only asserts
   the total changed, DayListScreensTest:167; g4a 1).
3. **Money's numbers still don't agree** (high, real-looking, A5 rest): the ring's "£284 over usual by the 21st" vs
   over-rows of £154 (or £212 with Fuel), Fuel "new this month" on Spending but "£58 over usual" on Plan (g2a 1, g2b 1,
   6); Coffee £16.85 (Obi) vs £50.65 / 14× (Plan, six Costas already £20.40) vs Treats "£10 of £15" (g2a 2, g2b 5);
   the forecast's "OUT £230 a month" under Plan's own "£645 out by the 21st" and Spending's £583, feeding the what-if,
   Obi's "£1,145 spare" and Clear my cards (g2a 3, g2b 1); card balances (£4,200, £1,800) only on Clear my cards while
   Accounts and Bills ask to "Add balance" (g2b 2); the goal sheet "£800 of £3,000 · up to date with its balance on Wed
   21 Oct" while Savings has no balance and sibling goal shots say £0 (`Money.kt:436`; g2b 3); Clear my cards' chosen
   strategy is the outlined chip on the cover, the filled one open (g2b 4).
4. **Mail counts still disagree** (high, real-looking, A2 rest): Life audit "6 emails waiting on you" over the Personal
   card's "7 need you" (scam left out of one, not the other; g7a 1); the open Fold's chip "Mail 7" beside "6 mail" and
   "Mail to answer 6" while the cover says 6 everywhere (g1b 1); the third account is "Outlook · Outlook", "Outlook is
   busy … last worked 3 h ago" over "Autopilot · on … tidied as it arrives", and Business says its sign-in ended twice
   (g7a 2, 3).
5. **Developer output on Settings** (high, real-looking): "Fold: open Navilife to read the hinge", the tagline, "Navilife
   0.1.1 · build 1" and a "Motion check" readout table inside the Appearance card (`FoldDiagnosticsView.kt:43`; g10 1).
6. **Lines that say the wrong thing** (high/med, real-looking): Work mode's "Mon–Thu · 09:00–17:30 · Thu 09:00–15:30"
   (`WorkSchedule.summary`, WorkMode.kt:176; g8a 1); Notifications by-hand sends Cancel-by dates to "Digest" while both
   digests are Off (g8b 2); "This phone · Everything once allowed" (Notifications.kt:1252; g8b 3); Recovery key not
   connected gives two reasons ("server didn't answer" / "Connect this device first") and a live-looking button
   (RecoveryKey.kt:155; g10 2); a used key says "put the old paper away" (g10 3); Talk's "When I open Navilife · Off"
   over text describing On, and "A notification never starts listening." twice (g9b 2); Your team's Obi "Asks before
   acting" while What Navilife may do says "does 6 things on its own" (g9b 4); North star's "Not counted yet: prevented
   misses, not relevant" (NorthStar.kt:103) and "No requests to answer this week" on last week's view (NorthStar.kt:84;
   g3a 3, g3b 1–2); the "Tired" suggestion moves "Gym before work" to Saturday (BoardFeeling.kt; g6 3); Leaving now "On"
   with "No one yet" / "Choose someone" for the same unset state (g8a 2); School's "Half term · Mon 26 only" reads as a
   one-day half term (g11 5); Routines' "3 done, 1 skipped" with only 2 Done rows (g9a 7); "full at 7 on Saturday ·
   they offered 21:00" (g7b 8); gift ideas joined with commas and cut at 26 characters, "Football boots, size 13, A bike
   helmet" reads as three (GiftsPage.kt IDEA_CHARS; g12 1); Calls "Nothing yet today" beside Activity's blocked call
   today (g9b 5, unsure); Money "Not set up" but "Nothing yet today" (g9b 8).
7. **Text broken early, clipped or crowded** (med, real-looking, A6 rest): Health's cover breaks inside a part, "Off /
   switch it / on in Work mode" (HealthPane.kt:337, DotBreakTest's 26-char width is wider than the space; g8b 1);
   "Renewals / and promises from mail" on What Navilife may do (g9b 1); "Find someone / to service the boiler" on Working
   on (g7a 4, g7b 4); "Quarterly planning with / the design / and engineering leads" on Week ahead and the Calendar
   (g5b 1, g4a 8); Study's Next 7 days "Welcome / and setup / 30 min" (g4b 2); "Weekends / and bank holidays", "Handle
   Morgan's / requests for me" (g10 6); "Life admin / hour", "What Navilife knows", "Emergency card" take two Display
   lines once + Add is there (g11 4, g12 11); Add a link's field shows "ttps://…" (g6 2); the Platinum card sheet's
   placeholders wrap and its Done is cut at the bottom (g2a 5); the Undo bar over Edit category's Merge chips (g2a 4);
   the open Board still slices Wednesday's last row under the add bar (g4a 5); Appointments' ⓘ within ~3 dp of + Add
   (g13a 1); the Brief's got-it "Done" pill at the screen edge with a second ✓ above it (g5a 6); Accounts' tab strip
   showing a lone "ng" (g2a 11); the open-Fold schedule loses its header and the top of its card (g5a 2); a ghost
   half-card at the end of the open Fold's Today scroll (g5a 4).
8. **By-hand and sibling shots that don't add up** (med, test/fixture, A12 rest): People by-hand adds Jordan's promise
   and drops Casey's due one (g11 1); Life admin's skip moves the hour from Saturday to Sunday (LifeAdminPane.kt:82;
   g11 2); Reading by-hand: Atomic Habits 38% → 63%, a book gone, the year's goal gone (g11 3); Ask's tiles by-hand
   change Lists and Habits nobody tapped (g9b 6); Talk over Navilife flips On → Off (g9b 3); Appointments by-hand turns
   the overdue Dentist into "Add a date" (g13a 2); Car by-hand parks on another level (g13a 5); Leave by-hand leaves
   Christmas with no status (g13b 3); the same tidied promos at 08:30… and 09:00… (g1b 4); Messages newest-first vs
   oldest-first, "P" vs "PR", Kim "fix it" vs "add her" (g1a 5, g1b 5); Review's "4 more done than the week before" vs
   last week's Done 1 (g3b 3); Balance counts walks 0 on "one" and a flat 45 min each on "many" (A8 rest, Balance.kt:211;
   g3a 1); School by-hand adds a day off but "2 office days to cover" stays (g11 6, unsure); Setup "empty" reads as an
   outage, "17 couldn't be checked" (g10 5); Bills names a real brand ("Netflix.com") in one shot, "Streamly.com" in its
   siblings (MoneyShotMonth.kt:23; g2a 6); Trading "The line draws once two days have been read" over 30 days of stats
   (g2b 9).
9. **Calendars: no way to connect a calendar** (high, real-looking): the empty page is a bare "No calendars connected
   yet." with only Allow for the phone's calendars, and no Calendars shot has + Add or ⓘ (CalendarsPane.kt:139; g4b 1,
   g4a 7). Tasks on the week grid are drawn in the Kids teal (g4a 4).
10. **Things filed in the wrong place on Needs you** (med, real-looking): "Coming up / Check the passport dates" and "At
    work until 17:30 · 37 held for later" inside the To decide card (g1a 6, 7); "Nothing to decide / Still waiting on
    you: …" as a loose sentence under the cards (NeedsYouStack.kt; g1a 4); "Approving needs your fingerprint" only in the
    £12.50 card, not the trade above it (g1a 3); selected tidied rows a plain gold dot with no tick (g1b 3); the school
    card's values in Title size, indented off the sender (g1a 8); "No drafts ⓘ" indented ~40 px (g1b 11).
11. **Light cards without edges** (med, real-looking, A14 rest): Routines' "Start with one" and Obi's voice's rows (about
    1.06:1; g9a 1); Your team and Talk (g9b 9); Review's light "one" Win and Reflect cards (g3a 2); Study and Fasting
    (g4b 5); About you (g10 9); Mail's flat cards beside outlined rows (g7a 7); Today's Up next (g5a 11); Needs you's
    light filter chips (g1a 9); Goals' unticked dots still faint in light (g3b).
12. **Empty and "none" states that read as broken** (med, rule 2): Family's "None joined / None waiting" tiles
    (FamilyPage.tiles; g9a 8); Dinners "one" as five identical "Not planned" rows (g12 3); Week ahead's five "Nothing in
    the diary" cards (g5b 7); Leave empty's two adds and "No / leave to come" tiles (g13b 2); School empty's "No / No /
    None" (g11 11); Today empty's "Nothing else planned once you're home" while at work, an "ALSO TODAY" with nothing
    under it (g5a 8, 9); Vault's "Nothing to export yet" under a sentence saying settings export (g13b 1).
13. **Loose things outside cards** (med, rule 3): Obi's voice's remembered notes and Forget all (g9a 2); Speaking up's
    descriptions under each card (g8a 6, g8b 6); "On this day · Turn on" with "Not now" stranded (OnThisDay.kt; g6 4);
    the Tired suggestion (g6 3); Goals' habit rows (g3b 8); Tomorrow's rows, its summary inset differently (g5b 5); the
    Vault's Export section (g13b 1); Mail's "Refresh" and a stray "Meeting prep 30 min…" line (g7a 8, 9); the open
    Fold's "No FYI or tidied mail right now" (NeedsYouLayout.RIGHT_EMPTY; g1a 10, g1b 6); Calendars' weather block (g4b 8).
14. **Cover wraps that drop the "·"** (low/med, real-looking): "Home insurance renews Thu 5 Nov / keep it, or look
    around first?", "Tap a person to see their messages / swipe right for Done", "Nothing ticked off today / some days
    are like that", Tomorrow's "home about 16:50" (DotBreak by design, DotBreakTest:267, but it reads as missing
    punctuation; g7b 3, g1b 7, g6 8, g5b 6, g1a 12).
15. **The look's rules, still** (med, rule; A15–A18, A21): several gold things per screen on Working on (gold on almost
    every line), the Train queue (7+), Bedside (5), Trading, Week ahead, the task editor (7, g5b 2 / g1b 2), News (no
    Close or ⓘ, "‹ Ask"), Setup, Lists, Speaking up, Obi on calls, the Quiet hours sheet, the Study import, Calendars,
    Fasting, Routines' New routine, the Topics sheet, Review's Balance (gold for both "short" and "Met"); help in
    sentences on Working on (three paragraphs), Talk, Obi's voice, Notifications (three versions of the same rule),
    Speaking up, Recovery key, Protected time, Kids, Facts, Emergency, Dinners, Mail, Calendars, Study's plan, Leave,
    Car, Bins, AI's off state; page shape: News, Tomorrow, Calendars, Routines' "+ New", Activity, Your data, Team; text-
    only actions drawn small (Date night's Turn off, Vault's Add a copy/Remove, Recovery's Show the words again, Mail's
    Refresh). Smaller: the Hello stage says "swipe down to close" twice (g5b 10); "Oakfield school/School/Primary" (g1a 12).

## B · For the whole-app layout review

Unchanged: the open Fold waits on #63; Health and settings in the look on #58; the Mac on #59; the always-open add bars
on #62; Habits on Today on Meka's yes. Fix in A only what is a real fault inside today's layout (a cut, an overlap, a
wrong number, a contradiction, developer output); leave the stretched open-Fold layouts to the look.

## C · Each reviewer's findings (condensed)

The reviewers returned their reports as text; each is condensed here to its ranked findings (severity; kind) and its
re-check of last week's items. Shot names are under `docs/screens/fold/<area>/` on the `screens` branch at 21ce5b78.

### g1a-needs-you (28 of 28)
1. Expanded scam row: filled Start plus gold "Not a scam", "Done", "··· More", "Read the whole email ›" (high; rule) — `cover-dark-scams-by-hand.png`.
2. Two filled gold Approve, two gold Add, one per card (med; rule) — `decide-approvals-*`, `decide-cover-*`.
3. "Approving needs your fingerprint" only in the £12.50 card, not the BTC trade above (med; real) — `decide-approvals-*`.
4. "Nothing to decide / Still waiting on you: …" loose under the cards, repeating the header (med) — `cover-*-scams*.png`; NeedsYouStack.kt.
5. Messages differ across siblings: separate cards newest-first vs one card oldest-first, "P" vs "PR" (med) — `cover-dark.png` vs `groups-cover-dark-fyi-open.png`.
6. "At work until 17:30 · 37 held for later ›" inside To decide; chip row 20 px vs 64 px above the first card (med).
7. "Coming up / Check the passport dates" inside the To decide card after a gap; by-hand change unclear (low/med).
8. School card values in Title size, label column indented 37 px; "Decide 1" chip with no To decide card (low/med).
9. Light filter chips with no edge (low/med) — `cover-light*.png`.
10. Open Fold's right column a bare "No FYI or tidied mail right now" (low; maybe #63).
11. Help sentences on the Dentist sheet and the empty page; "No drafts ⓘ" indented (low).
12. "Task: Check the algorithm / Today" drops the "·"; Oakfield school/School/Primary; "9:30" vs "09:30" (low).
Last week: A2 partly (counts agree here); A3 fixed; A13 stack, Mail edge, light dividers, Dentist fixed; A15 still.

### g1b-needs-you (27 of 27)
1. Open Fold: header "6 mail · 2 renewals · 1 possible scam", chip "Mail 7", card "Mail to answer 6"; cover 6 everywhere (high) — `inner-dark-mail.png`.
2. Gold: task detail ~6 gold plus two filled Done; mail box open, tidied Select, Mail cards the same (med; rule).
3. Selected tidied rows a solid gold dot, no tick; empty band under "Clear this page · Trash 5 · Put back 5" (med).
4. The same tidied promos at 08:30… in one shot, 09:00… in siblings (med; fixture).
5. Open-Fold Messages: Morgan's preview on its own line from the card edge; "PR" vs "P"; Kim "fix it" vs "add her" (med).
6. Loose text: "No FYI or tidied mail right now", "Nothing to decide / Still waiting…", All tidied mail rows with no cards (med; rule).
7. Open-messages hint loses its "·" on the cover (low).
8. Help paragraphs on All tidied mail, the Trash confirmation, FYI (low; rule).
9. ~100 px dead band at the foot of the To decide card (low).
10. "Game testin…", "The Christmas show is W…", "Lee, Priya, Jo + 4 …" truncations (low).
11. "No drafts ⓘ" indented ~40 px (low).
Last week: A2 partly (open-Fold 7 vs 6); A13 stack, edge, dividers fixed; A15 still (groups page now one gold).

### g2a-money (37 of 37)
1. Ring "£284 over usual by the 21st" vs over rows £212; Plan and Spending disagree on Fuel and Transport (high).
2. Coffee £16.85 (Obi) vs £50.65 / 14× (Plan, six Costas £20.40 already) vs Treats "£10 of £15" (high).
3. Forecast "OUT £230", what-if "+£13,620", Obi's "£1,145 spare" vs October £583 by the 21st (high).
4. Undo toast over Edit category's Merge chips (med) — `cover-dark-own-category-cap.png`.
5. Platinum card sheet: heading doesn't fit the form, placeholders wrap, Done cut off (med) — `cover-dark-card-sheet.png`.
6. Bills names "Netflix.com" in one shot, "Streamly.com" in siblings; "Oakfield Council TAX" (med; fixture) — MoneyShotMonth.kt:23, MoneyScreensTest.kt:371.
7. Accounts total: "…so the line starts in November." with no line on the page (med) — MoneyAccountsScreensTest.kt:314.
8. Gold on almost everything: Spending, Trading's Kestrel card, Alerts sheet, data sheet (med; rule).
9. Help in sentences: empty Accounts, Trading's export card, Groceries idea, account sheet's BALANCE said three times (low; rule).
10. Try-chip "£1,100" vs "£1,125"; "a drop 20%" vs "Below this month's high"; live chart chips under "line draws once…"; synthetic sawtooth (low).
11. Accounts tab strip shows a lone "ng" (low).
Last week: A5 ring, coffee, forecast still; money-check count partly; goal sheet likely fixed in Accounts; Wants fixed; A6 Undo still; A15 still.

### g2b-money (37 of 37)
1. Three October figures: £583 (Spending), £645 (Plan), forecast on £230; £284 matches no rows (high).
2. Card balances £4,200 / £1,800 on Clear my cards only; Accounts and Bills "Add balance"; forecast ignores the £500 a month (high).
3. Goal sheet "£800 of £3,000 · up to date with its balance on Wed 21 Oct" vs no Savings balance; siblings £0 (high) — Money.kt:436.
4. Clear my cards: chosen strategy outlined on the cover, filled open; Debt-free stacked vs inline (med).
5. Coffee's £50.65 fits no price (13 × £3.20 = £41.60) (med).
6. Fuel "£58 over usual" on Plan for a category "new this month" (med).
7. Trading gold on nearly every line; four-line export sentence (med; rule).
8. Help sentences under Challenges, on the goal sheet, Clear my cards' Obi note (low-med; rule).
9. Trading "line draws once two days…" over 30 days of stats; regular sawtooth (low; fixture).
10. "Not for me" alone on a third line; No-spend days wrap differently; "Cap a category / for the month" (low).
11. "Oakfield Council TAX", "Transfer TO Savings", "Platinum Card" vs "card" (low).
12. Bills foot cut at the bottom (low; maybe the shot).
Last week: A5 ring, coffee, forecast (worse: a third figure), goal sheet still; money check partly; colours fixed; A15 still.

### g3a-review (23 of 23; Review only)
1. Walks count 0 in "one" ("Walk 10k steps 5 of 7" but Health "1 h of 3 h") and a flat 45 min each in "many" ("7 h 45 of 3 h") (med) — ReviewBalanceReflectScreensTest.kt:155, Balance.kt:211.
2. Light "one": Win and Reflect cards with no edge, three card styles on one page (med).
3. North Star "Not counted yet: prevented misses, not relevant" (med) — NorthStar.kt:103.
4. Trend "met in 3" counts the unfinished week, "about 2 h a week" doesn't (low-med) — Balance.kt trend().
5. One question, three names: "matters next week" / "mattered for the week after" / "The one thing" (low).
6. Open reflections: a tiny "˄", entries not in cards (low).
7. Empty week: filled gold "Done reviewing" with nothing to review; help said twice (low).
8. The two empty shots disagree on whether Balance is shown (low; unsure).
Last week: A6 Reflect partly; A8 partly; A11 fixed; A12 fixed; A14 fixed; A15 still.

### g3b-review-goals-habits (23 of 23)
1. North star "Not counted yet: prevented misses, not relevant" (med).
2. Last week's view: "No requests to answer this week" (med) — NorthStar.kt:84.
3. "4 more done than the week before" vs last week's Done 1; "2 fewer" interruptions than a week showing 2 (low; fixture).
4. Balance says "not counted" three times; its paragraph belongs behind ⓘ (med; rule).
5. Gold means both "short" and "Met" on Balance (med).
6. Goals' gold everywhere (med; rule).
7. Goals empty/one: two adds plus a suggestion, help in sentences, a blank gap (med).
8. Goals' habit rows not in cards (low).
9. Fasting's "Not fasting" ring near-invisible in dark (low).
10. Show on Habits sheet: "+ New list" with a radio dot; gold All lists, dot, Close (low).
11. Habits' green "+" type tile reads as an add button; help line on the page (low; unsure).
12. "REFLECT" over "Reflect on your week" (low).
Last week: A6 fixed (labels, scrim); A11 partly; A14 dots in light still; A14 Work grey but gold now two meanings; A15 still.

### g4a-day-list-calendar-calendars (34 of 34)
1. Adding a 15 min task adds 30 min ("1 h" → "1 h 30"); rows move silently (high) — DayListScreensTest:167.
2. The Day list's Wednesday hides work, commute, Priya and swimming, yet "Fit times from 19:15" (high) — DayList.kt DayBusy.label.
3. Thursday's school call all-day on the Calendar vs "about 16:50" on the Board (med).
4. Tasks on the week grid drawn in the Kids teal (med).
5. Open Board slices Wednesday's last row under the add bar (med).
6. Calendars "3 events in the next 30 days" vs the Calendar's 9 (med; fixture).
7. Calendars: no + Add or Connect; Calendar tab has no ⓘ (med; rule).
8. "Quarterly planning with / the design / and engineering leads" (low).
9. "21:30" folded vs "about 21:30" open (low).
10. The look's rules: gold, help sentences, no cards (med; rule).
Last week: A1 Calendar Wed fixed, Thursday call still; A4 partly; A6 slice still, titles fixed; A10 fixed on the Calendar; A11 fixed; A15 still.

### g4b-calendars-study-fasting (33 of 33)
1. Calendars' empty state gives no way to connect; no + Add or ⓘ (high) — CalendarsPane.kt:139.
2. Study's Next 7 days squeeze titles to three lines; length moves (med).
3. Gold: Study import, Calendars one/many, Fasting many, Study selected rows (med; rule).
4. Help sentences: Calendars' three paragraphs, Study's five-line plan paragraph, Goals' Add Gym (med; rule).
5. Light Study and Fasting cards with no edge; light plan rows gain outlines (med).
6. Fasting fixture: current fast runs through the eating window (low; fixture).
7. Back link "‹ Goals and habits" gold on Fasting, white on Study; parent titled "Goals" (low).
8. Calendars' weather block outside cards (low).
9. "When you / can study" wraps (low).
10. Lesson sheet "Mark done" beside "Done"; Delete not marked destructive (low).
11. Four ways to add lessons on one page (low; rule).
Last week: A9 Fasting fixed, Study partly; A11 Calendars fixed; Fasting caveat moved; A15 still.

### g5a-today-brief (22 of 22)
1. Today "3 EVENTS" + "2 earlier" vs the Brief's "6 events" (med) — Timeline.kt ~138, TodayRoute.kt ~1429.
2. Open-Fold schedule loses its header; the card's top faded and cut (med) — `inner-dark-schedule.png`.
3. Next tile skips the 17:30 commute in "one", shows it in empty/fasting (med).
4. A ghost half-card at the end of the open Fold's scroll (med).
5. Several gold things on every Today screen; Brief foot gold link over gold Got it (med; rule).
6. Brief got-it: gold ✓ above a dark Done pill cut at the screen edge (low/med).
7. Fasting card on the Brief's many day, not Today's (low; fixture).
8. Empty "17:15 · Nothing else planned once you're home" while at work (low) — Timeline.NOTHING_ONCE_HOME.
9. "ALSO TODAY" with nothing under it (low; unsure).
10. Help sentences: "No headlines yet…", the AI line inline, "On now: …" loose (low).
11. Light Up next card flat, others outlined (low).
12. Schedule label wraps to a bare "3 EVENTS" (low).
Last week: A1 fixed; A4 fixed on Today; A6 fixed; A9 fixed; A10 still on the Brief; A15 still, AI line partly.

### g5b-brief-tomorrow-week-ahead (22 of 22)
1. "Quarterly planning with / the design / and engineering leads" on Week ahead (med) — DotListText.kt, WeekAheadPane.kt:339.
2. The task editor has seven gold things and no cards (med; rule) — `tomorrow/fold-*-edit.png`.
3. Week ahead's gold means clash and picked (med; rule).
4. Dentist 13:45 and Call 17:00 inside office hours unmarked on Week ahead (med; A10).
5. Tomorrow outside cards and the tab skeleton; summary inset at 91 vs 37; titles wrap at half width (med).
6. Tomorrow's heads-up wraps without its "·" and repeats the Gym row (low).
7. Week ahead empty: five identical "Nothing in the diary" cards; no ⓘ (low).
8. Goals' "No next step yet · add one" in grey (low).
9. Topics sheet: each picked row gold twice; no Close (low).
10. Hello stage says "swipe down to close" twice (low).
11. Brief greeting with no name in one/empty (low; fixture).
Last week: A1 Week ahead fixed, Brief/Today partly; A9 fixed; A10 still; A15 still (Brief fine).

### g6-shutdown-bedside-watch-train-queue (37 of 37)
1. Train queue 7+ gold things; Bedside 5; the Watch and Add a link sheets pair gold Close with a gold fill (med; rule).
2. Add a link field shows "ttps://…" (med).
3. "Tired": moves "Gym before work" to Sat; the suggestion loose on the page (med) — BoardFeeling.kt.
4. "On this day · Turn on" loose, "Not now" stranded 100 px below (med) — OnThisDay.kt.
5. Shutdown suggests 06:00, Bedside says 06:30 for the same night (low/med).
6. After Shut down only the button changes; the check a squashed oval (low).
7. Help sentences: Train queue empty, add sheet, Watch sheet, Ring subtitle (low; rule).
8. "Nothing ticked off today / some days are like that" loses its "·" (low) — EveningShutdown.kt:236.
9. Tomorrow's tasks in done-grey, the event white (low).
10. Left from today: ~80 px dead under one row (low).
11. Bedside news cards don't fill the row; faint in dark (low).
Last week: A1 fixed; A6 Renew fixed; A15 fixed on Shutdown, still on Train queue, Bedside, sheets.

### g7a-lists-mail-working-on (30 of 30)
1. Life audit "6 emails waiting" vs Personal "7 need you" (high) — ShotMailToAnswer.kt vs MailSortRules.summary.
2. "Outlook · Outlook" account title (med).
3. Outlook "busy … last worked 3 h ago" over "Autopilot · on"; Business's sign-in ended said twice (med).
4. "Find someone / to service the boiler" breaks early; body near heading size (med).
5. Working on: several gold things; its help said twice (med; rule).
6. Mail's Label row indented ~36 px in a tall empty band (med).
7. Light Mail mixes flat edgeless cards and outlined rows (med).
8. "Refresh" bare text far below the page; small text actions (low; rule).
9. Meeting-prep by-hand leaves a stray sentence under the card (low).
10. Lists' tile labels in two inks; "Car / insurance" (low).
11. Lists' gold count high; "since today" unclear (low; rule).
12. Mail opens with a help paragraph; no ⓘ (low; rule).
Last week: A2 partly; A11 Renewals fixed; A12 Promises fixed, drill unconfirmed; A15 still.

### g7b-working-on-news (29 of 29)
1. Working on: gold on almost every line (med; rule).
2. Working on: three help paragraphs in every state; News Topics' six-line paragraph (med; rule).
3. Cover dot-break drops the "·": "Home insurance renews Thu 5 Nov / keep it, or look around first?" (low/med; by design, DotBreakTest:267).
4. Early breaks in short text on the cover (low).
5. News outside the tab skeleton and cards ("‹ Ask", no ⓘ, bare rows); Follow says it twice (med; rule).
6. The story page has four gold controls (low; rule).
7. Topics sheet: gold on every chosen topic; no Close; UK has no source (low).
8. "full at 7 on Saturday · they offered 21:00" (low).
9. The call card's − / + float apart from People (low).
10. "Spanish sources Off" beside Spanish-named sources (low; unsure).
Last week: A9 News topics fixed; A15 still.

### g8a-work-obi-calls-speak-up (23 of 23)
1. "Mon–Thu · 09:00–17:30 · Thu 09:00–15:30"; cover ellipsizes the part that matters (high) — WorkMode.kt:176.
2. Leaving now "On" with no one; "No one yet" vs "Choose someone" (med).
3. Obi on calls and Speaking up several gold things; Close inks differ between sibling pages (med; rule).
4. Spam ⓘ sheet still runs to the frame edge; one sentence reads as nonsense (med).
5. Help sentences on Work mode; "Just one day" over "Just one day" (med; rule).
6. Speaking up's descriptions outside their cards (med; rule).
7. Lower Work mode sections uneven (titles, insets, "Open default apps" bare, Advanced caret) (low/med).
8. The open hours editor's day rows aren't cards (low).
9. The Block dialog's gold is on Close (low).
10. Obi on calls' cap bar invisible at £0 (low).
Last week: A11 Block fixed; A6 Spam sheet partly; A15 hours editor fixed, help partly, gold fixed on Work mode.

### g8b-speak-up-notifications-health (23 of 23)
1. Health's cover breaks inside a part: "Off / switch it / on in Work mode", "Outlook sign-in expired / not updating / since …" (high) — HealthPane.kt:337.
2. Notifications by-hand sends Cancel-by dates to "Digest" while both digests are Off (high).
3. "This phone · Everything once allowed" under a "THIS PHONE" label (med) — Notifications.kt:1252.
4. "Allow notifications" a full-width left-aligned pill; ~70 px gap (med).
5. Notifications' header help says the same rule three ways (med; rule).
6. Speaking up: three gold things; help not behind ⓘ; descriptions outside cards (med; rule).
7. Quiet hours sheet gold everywhere (med; rule).
8. Health's Spam calls row a five-line sentence (med).
9. "Calendar · Outlook" then "Outlook sign-in expired" (low).
10. Speaking up "many" with nothing said (low; fixture).
Last week: A15 still; Health line breaks fixed open, still on the cover.

### g9a-ai-voice-routines-family-activity (36 of 36)
1. Light: Routines' "Start with one" and Obi's voice's rows with no edge (~1.06:1) (med).
2. Obi's voice: remembered notes and Forget all loose; labels repeat their rows (med; rule).
3. Obi's voice mostly sentences; no ⓘ (med; rule).
4. Obi's voice: the Face help line comes and goes (low).
5. Routines: several gold things; back link and Close inks differ; "+ New"; no ⓘ (med; rule).
6. Routine page: steps outside cards; facts twice; "LAST RUN · First run" (med).
7. "3 done, 1 skipped" with only 2 Done rows (low).
8. Family's tiles "None joined", "None waiting" (med) — FamilyPage.tiles.
9. Help sentences on Family and Activity (low; rule).
10. Activity's header count vs "6 entries" unclear (low; unsure).
11. Voice notes: gold "Kept" beside gold "Make cards" (low).
12. AI settings: gold three-line status; nine-paragraph off state (low).
Last week: A11 Family + Add still (by design opens a why sheet); A12 fixed; A14 fixed; A15 still.

### g9b-activity-your-data-ask-talk-autonomy-team (36 of 36)
1. "Renewals / and promises from mail" breaks after its first word (med) — MailFindAuto.TITLE.
2. Talk: "When I open Navilife · Off" over On text; a sentence twice (med).
3. Talk over Navilife On → Off in by-hand (med; unsure).
4. Your team's Obi "Asks before acting" vs "does 6 things on its own" (med).
5. Team "Calls · Nothing yet today" vs Activity's blocked call today (med; fixture?).
6. Ask by-hand tiles change Lists and Habits nobody tapped (med; test).
7. People tile "Casey / waiting for 1 · +1" (med).
8. Money "Not set up" but "Nothing yet today" (low).
9. Light Team and Talk cards with no edge (low/med).
10. Obi sheet: help squeezed; reminders flip order (low).
11. Your data "many" only documents; Export label left-aligned (low; fixture).
12. Rules: Talk a wall of paragraphs; gold on Talk, Team, Activity; no ⓘ on five pages (rule).
Last week: A14 still faint on Activity's "Why:"; A6 pattern still; A15 still.

### g10-recovery-settings-about-you-setup-protected (36 of 36)
1. Settings shows a hinge debug line, the tagline, the version and a Motion check table (high) — FoldDiagnosticsView.kt:43.
2. Recovery key not connected: two reasons; button looks live (high) — RecoveryKey.kt:155.
3. Used key: "put the old paper away"; the warning shown on the page in "one" (med) — RecoveryKey.kt:163, 178–180.
4. Gold everywhere on Setup and Recovery key; Protected time's gold link (med; rule).
5. Setup "empty" reads as an outage: "17 couldn't be checked" (med).
6. "Weekends / and bank holidays", "Handle Morgan's / requests for me" (med).
7. Protected time by-hand says it twice and mixes two changes (low).
8. Help in sentences on Recovery, Protected time, About you, Settings' AI (med; rule).
9. About you light: only two cards outlined (low).
10. About you: an unlabelled gap between groups (low).
11. Setup: Reconnect button beside "reconnect it in Calendars" (low).
12. Recovery confirm: "Show the words again" text-only, small (low).
Last week: A15 still; A6 pattern seen again.

### g11-trips-school-reading-people-life-admin (41 of 41)
1. People by-hand: adding Jordan's promise drops Casey's due one (med; test, maybe real).
2. Life admin by-hand moves the hour from Saturday to Sunday (med) — LifeAdminPane.kt:82.
3. Reading by-hand doesn't start from either sibling (med; test).
4. "Life admin / hour" wraps whenever + Add is there (med).
5. School "Half term · Mon 26 only" reads as a one-day half term (med).
6. School by-hand: third day off, "2 office days to cover" unchanged (low-med; unsure).
7. Trips "All 3 documents last the trip" vs the list's Documents "1 of 3"; "Passport" with no owner (low).
8. Trip list header: a loose "›"; "Add who's going…" not drawn tappable (low).
9. Several gold things on Trip lists and School; "Remove" indented (med; rule).
10. Rome's "Copies its 12 things" can't be checked (low; unsure).
11. Empty pages say "nothing" three times (low; rule).
12. People tile "No birthdays" in smaller type (low).
Last week: A9 Trips partly, School wording, People, Life admin, Reading fixed; A11 trip filters unverified; A12 School fixed; A15 headers fixed, help and gold still.

### g12-kids-gifts-facts-errands-emergency-dinners (42 of 42)
1. Gift ideas joined with commas read as three; cut at 26 characters even open (med) — GiftsPage.kt:107–122.
2. Help sentences under the cards on Kids, Facts, Emergency, Dinners (med; rule).
3. Dinners "one": five identical "Not planned" rows; chip "7" counts days (low-med).
4. Gifts' header repeats its first tile (low; rule).
5. Tiles repeat the card chips on Emergency, Errands, Facts (low).
6. "Birthdays and / anniversaries" wraps to make room for See all (low).
7. Kids' sub-line changes format after an edit (low).
8. Kids "1 of 1 sizes kept" unclear (low; unsure).
9. Straight and curly quotes mixed (low).
10. Shoe size and GP kept in two places (low; unsure).
11. "What Navilife knows", "Emergency card" take two Display lines with + Add (low).
Last week: A6 Gifts fixed; A7 fixed; A9 Kids fixed; A12 Dinners fixed; A15 headers fixed (Gifts still), help fixed on Errands only, gold fixed.

### g13a-date-night-car-bins-appointments (24 of 24)
1. Appointments' ⓘ within ~3 dp of + Add (med).
2. Appointments by-hand turns the overdue Dentist into "Add a date"; header and tile change (med; test).
3. Date night sheet: "Turn off" reads as a label; four gold things; chips wrap with big gaps (med; rule).
4. Date night by-hand tile "Not yet / to book · a week before" (low).
5. Car by-hand parks on another level (low; fixture).
6. Fuel sheet: gold Allow and gold Close (low; rule).
7. Car: help sentences; "Find my car" over "Parked 2"; "Stop timer" alone (low).
8. Bins: "Tap here" sentence; tiles repeat the cards (low; rule).
9. Empty states are help paragraphs (low; rule).
Last week: A11 Bins fixed; A12 Date night fixed; A9 Appointments fixed; A15 partly.

### g13b-appointments-vault-leave-countdowns (23 of 23)
1. Vault's Export loose with a help paragraph; counts only documents; "Nothing to export yet" (med).
2. Leave empty says it twice, two adds, "No / leave to come" (med; rule).
3. Leave by-hand: Christmas loses its status; header not in the shot (low-med; unsure).
4. Header lines repeat tiles on Appointments and Leave (low; rule).
5. Several gold things on every page; add sheets' gold Close (low; rule).
6. Help sentences on Leave, Appointments' empty card, Countdowns' add sheet (low; rule).
7. Dentist "Overdue" with no length; one count chip of three (low).
8. Vault rows and header change form; by-hand sentence left under the header; small text actions (low).
9. The countdown ring's scale unclear (low; unsure).
Last week: A9 fixed (both); A11 Countdowns fixed; A15 Vault partly, gold and help still, two adds fixed on Appointments, still on Leave.
