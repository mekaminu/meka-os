# Weekly walk-through, 2026-12-20 (quality gate (5), week 9)

**How:** the 655 screenshots that changed since last week's set (`screens` branch, 21ce5b78 → 5cabba6a, CI run 2709 →
2896), split in twenty-two groups of 20–35 and read by twenty-two fresh reviewers who did not build the screens
(**every shot was read**, 655 of 655), folded and open, dark and light, against `docs/design/`, the look's six rules and
last week's section A (`2026-12-13-walkthrough.md`) in each area. The Mac still isn't covered (no Mac shots on the
branch). Each reviewer's findings are in section C (condensed); section A is the ranked list to fix. Each item is a
reviewer's reading: the fixing run confirms it in the code first (a real sum or rule to fix, or a shot's fixture to make
agree) before changing anything; a few are marked "unsure". Group codes: g01 Needs you, g02 Needs you and Mail, g03–g04
Money, g05 Money Plan and layout, Review, g06 Review, Goals, Habits, g07 Day list, Calendar, g08 Calendars, Study, g09
Fasting, Today, Brief, g10 Tomorrow, Week ahead, Shutdown, g11 Bedside, Watch, Train queue, g12 Lists, Working on, g13
News, Work mode, g14 Obi on calls, Speaking up, Notifications, Health, g15 AI, Obi's voice, Routines, g16 Routines,
Family, Activity, Your data, Ask, g17 Talk, What Navilife may do, Your team, task sheet, g18 Recovery key, Settings,
About you, Setup, Protected time, g19 Trips, Trip lists, School, Reading, People, Life admin, Kids, Gifts, g20 Facts,
Emergency, Dinners, g21 Date night, Car, Bins, Appointments, g22 Vault, Leave, Countdowns.

**From 13 Dec, now fixed (reviewers' re-check):** Money's ring (£130 = Groceries £72 + Fuel £58, matching Plan's
over-rows), Fuel £58 on both Plan and Spending, Clear my cards' chosen chip, the goal sheet's "No money goals yet"
elsewhere (A3 parts); Mail counts (Life audit 6 = Personal 6 = Mail to answer 6, open-Fold chip "Mail 6") (A4); the Day
list's 15 min adding 15 and rows staying put (A2); Calendars' "9 events" and Connect a calendar (A1, A9); Today's
"3 EVENTS LEFT", the Next tile's commute, the fasting card on Today and the Brief (A1); Settings' tagline, version and
hinge line (A5 part); Work mode's summary in full on the open Fold, Cancel-by "App only, digests off", "Alerts ·
Everything", Recovery key's single reason, Setup's empty state (A6 parts); Health's cover breaks, Display titles on one
line (A7 parts); People, Reading, Appointments, Car and Life admin by-hand (A8 parts); Needs you's selected ✓ and promo
times (A8, A10); light cards with edges everywhere checked (A11); Family's None tiles, School's No/No/None, Week ahead's
empty card, Dinners' "one" (A12); Speaking up's and Obi's voice's cards, Goals' habit rows in cards (A13); "Nothing
ticked off today" and "Home about 16:50" as their own lines (A14); one gold thing on Working on, Fasting, Setup, the
task sheet, the task editor, Week ahead, Kids, Train queue down from 7+ to 2 (A15 parts).
**Partly fixed:** Money's coffee (£50.65 now adds up, £16.85 and "£10 of £15" still disagree), the forecast (£390 out
now, still not £583/£645), card balances (shown, with two signs), the Day list's Wednesday (work, commute, swimming
show; Priya still hidden), the Bedside alarm (by design, unexplained), Add a link's "ttps" (the URL now breaks
mid-word), Settings' Motion check table (now behind a tap), Leaving now (wording agrees, still "On" with no one).
**Still there:** Thursday's school call all-day on the Calendar's week grid, clashes unmarked on Week ahead, "Savings'
statements … the line starts in November" with no line, "Oakfield Council TAX", the look's rules (A15).

## A · Found and fixing (no mockup needed), ranked

1. **Money's numbers still don't agree** (high, real-looking, A3 rest): Plan's "October so far" is "£645 out by the
   21st" in the challenges shots and "£583" in the forecast and goals shots, both under "OUT / MONTH £390" (g05 1, g04 4);
   the forecast's £390 out still feeds "LEFT OVER £2,110", "+£12,660", "leaves about £1,060 spare" and "leaving about
   £1,610", and each plan spends the whole £2,110 without the others (Christmas £180 a month, the cards' £500) (g04 4,
   g05 3); the goal sheet "Holiday 2027 £800 of £3,000 · up to date with its balance on Wed 21 Oct" while every other shot
   says "No money goals yet" (g05 2); Coffee "£16.85 … as usual" (Spending, Obi) vs six Costas at £3.40 already £20.40
   (Plan) vs Treats "£10 of £15" after "moved 5 payments from Costa Coffee" (£17) (g03 1); the side hustle sheet's "Out
   £1,285.50 · 33 costs" over rows that add to £1,035.94 / 15, and the salary counted as side-hustle income ("Profit
   £6,214.50", "Over HMRC's £1,000 trading allowance") because the whole Current account is marked side hustle (g04 2,
   3); the net-worth sheet "Your 4 accounts aren't in it yet" and Platinum "Add balance" beside −£4,200 / −£1,800 and
   "1 account has no balance yet" (g04 5); "Across 3 accounts £36,800" includes the £42,000 pension shown "Outside these
   accounts" (g04 7, g03 16); marking Tesco Stores Shared changes its category to "Going out and fun" (g03 3); card
   balances "−£4,200" orange on Accounts, "£4,200" white on Bills, absent on Bills' siblings (g03 4, g04 13); Fuel "£58
   over usual · new this month" (g04 12, g05 4); "Savings' statements start in October, so the line starts in November."
   with no line (g03 10, g04 7); the Lunch Flow card "updated just now · 1 account" over "Reconnect Oakbank Current …
   last updated Wed 21 Oct" with "↻ just now" (g03 2); Paying abroad's Mercado Central and Restaurante Sol missing from
   latest payments (g04 8); the money layout shots on a different month from Plan (g05 5).
2. **Lines that say the wrong thing** (high/med, real-looking): Speaking up's "Not muted" over "Nothing is said out loud
   on any of your devices until then" (`SpeakUp.kt:252–254` uses one body line for both; g14 1); Tomorrow's top card
   "Starts at 14:00 · Book the MOT" above "Work 09:00–15:30 · leave 07:40" (`ShutdownRules.heading` takes the first task
   row, ignores work; the 14:00 MOT inside work hours unmarked; g10 1); the Day list's moved toast "Moved "Complete
   feedbacks" down" while Call the school is the row that moves, to 19:45 not the offered 19:15 (g07 5); Obi's voice's
   "Obi's voice" tag stays on Charon when Orus is chosen (g15 1); Protected time's header "nothing is planned into them"
   over "Tonight is open, just this once" (g18 1); the Calendar's ⓘ "clashes with work" vs the legend "work or the
   commute", the swim after work getting the amber dot, the grey "Was during work" unexplained (`CalendarRoute.kt:610`;
   g07 4); "Off · each waits in Needs you for your Add" (g17 3); Gifts' "Order-by day passed" on the order-by day (g19 4,
   unsure); Leaving now "On · no one yet" plus a sentence saying it again (g13 3); Bedside empty "Nothing else planned
   today" (g11 13); Setup "Morgan and Priya and 1 more always ring" (g18 15); Recovery key's "Show the words again" vs
   its ⓘ "can't show them to you again" (g18 16, unsure); Health's "can ring / allow contacts and call log…" lowercase
   five-line status (g14 2); Family's four wordings of "nobody shared" (`FamilyPage.kt:85–86`, `Family.kt:53`; g16 2);
   the Car parked sheet's bay field empty with the placeholder while the bay is saved (g21 4); the Facts and Emergency
   edit sheets: current value as text, an empty field with a wrong hint ("e.g. AB12 CDE" for a Wi-Fi name), no Save
   (g20 1); Date night's sheet "Booked" as a filled pill for a night that isn't booked (g21 2); Trip list's suggestion
   adding Travel insurance to To pack (g19 2); Activity's "2 calls stopped" over one Blocked row
   (`TalkActivityScreensTest:75` says two, a minute apart; g16 1).
3. **Study's plan doesn't fit its own sessions** (high, real-looking): "Each session 45 min" with "Today 07:45 ·
   Welcome and setup + 2 more · 2 h" and "Thu 07:45 · Pivot tables · 1 h", under "Fits · 2 spare sessions a week" and a
   "Use 1 h sessions" chip; the 2 h row is the Foundations module already done (g08 1); "this week" says "Pick a finish
   date to start" while Next 7 days already lists sessions, "Evening · 1 h session" for 30 and 45 min lessons (g08 2).
4. **Day-shaped screens still disagree** (high/med, A1 rest): Thursday's school call in the week grid's all-day row
   ("about 16:50 Ring the sc…") while the Board times it (g07 1); the Day list's Wednesday line hides Call with Priya
   (17:00–17:45, "Now" on the Calendar), sits above 12:00 though it names 18:30, and the open Board cuts it to "+ 3
   more ·…" (g07 2); the Board leaves out Thursday's Parents' evening, Friday's Inset day and Wednesday's Book fair week
   (g07 3); Book fair week drawn on Wednesday only (g07 6, unsure); Week ahead's 13:45 Dentist and 17:00 Priya inside
   "Office 09:00–17:30" unmarked (g10 2); Goals "3 habits behind · 2 to do today" vs Habits "3 of 8 done today" and 5
   unticked (g06 1); Goals' red slip dot on Read 20 pages only (g06 2); Working on's "Watching 1 renewal · Home insurance
   renews Thu 5 Nov" vs Lists' three renewals with no Home insurance, and "Chase Casey" vs Lists' "Taylor Whitfield ·
   chase today" (g12 1, 2); Follow-up chaser listed twice on one screen (g12 4); Working on's "On 2 errands" over three
   cards (g12 3, unsure); Calendars' Outlook "Access expired" but its calendar "On" (g08 7); Ask's "Morning brief ·
   Tomorrow 07:00" vs Routines offering to add it (g16 8, unsure); Life admin's skipped hour moved onto the Seville trip's
   last day and Alex's birthday (g19 1); trip documents "1 of 4" vs Trips' "3", a bare "Passport" (g19 3); the fast
   "Started Wed 03:45 · Goal 19:45" against a 16:8 plan and dinner at 20:00 (g09 3); Bedside's alarm 06:30 at 13:00 and
   06:00 at 20:30 with nothing saying it moved (g11 5); "Book the MOT" done today on Shutdown and added for tomorrow
   (g10 17); Team's two 17:15 reminders in opposite orders in the row and the sheet (g17 6).
5. **Text broken, clipped or crowded** (high/med, real-looking, A7 rest): the what-if sheet's "Halve Shopping +£20 a
   month" chip squeezed to one letter wide, about 800 px tall (g04 1, high); the task sheet's "All ticked · complete the
   task?" card cut by the bottom bar (g17 1); the open-Fold Today: the schedule card's top cut flat with its all-day and
   "2 earlier" rows gone, a ~300 px empty band, a ghost "Navilife health" line over Set up (g09 1, 2); the light payment
   sheet's fourth "Mark it" chip behind Done, the category sheets' chip rows sliced under the header, "Side hustle" cut
   by Cancel/Create (g04 9, g03 6); the Obi answer's privacy line cut by Done (g03 8); Work mode's Block dialog past the
   frame (g13 4); Work mode's "When you work" still cut on the cover (g13 2); the open Board's drag state slicing the
   22:00 row (g07 7); Add a link's URL broken "…/strike / -2" (g11 6); Gifts' "…rocket and la…" (g19 6); Mail's log "2 /
   junk emails" with Undo mid-lines (g02 4); "Quarterly planning with / the design / and engineering leads" (g07 8);
   early wraps with room to spare: Working on's "Find someone to service / the boiler" and five more (g12 5), Study's and
   Calendars' help (g08 4, 3), Emergency's help (g20 8), Activity's and Ask's lines (g16 7), "Parents' evening / at
   Oakfield School" on Tomorrow, Shutdown and Week ahead (g10 3), the wake-alarm "Suggested from Work at / 09:00" (g10
   5), "Weekends and bank / holidays" (g18 3), "When you / can study" (g08 12), "Renewals and promises from / mail" (g17
   4), "Cap a category / for the month", "Add a £ / goal" (g04 16, g05 10), routine step titles (g15 14).
6. **By-hand and sibling shots that don't add up** (med, test/fixture, A8 rest): the Train queue reader's body is one
   fixture sentence printed four times, "(1)" … "(4)" (g11 1, high); Talk "changed" flips two switches with no Undo
   (g17 2); Protected time, Speaking up and Notifications by-hand each change two things (g18 2, g14 14); Facts by-hand
   three (g20 12); Gifts by-hand swaps Alex's ideas (g19 5); Kids by-hand goes £5 → £6 the sheet never set (g19 8);
   Promises by-hand swaps its data (g12 16); Needs you's Messages fixtures (Lee 14:40 vs Morgan 19:23, "1 to reply" vs
   "2") (g01 8); the Try chip £1,100 vs £1,050 (g03 11); Review's habits ("Walk 10k steps") vs Habits' ("Walk 20
   minutes"), Family's target 8 h vs 10 h (g06 11, g05 12); Bins' Christmas example two ways (g21 16); About you's
   "Saved" twice (g18 11); the Spain sheet's next-leave-year day missing from that card (g22 7); the Car timer example
   "until 15:30" at about 17:15 (g21 9); Needs you's fixture dates mixing October and December (g01 17); Speaking up
   "many" with "Said today: 0 of 3" (g14 13); What Navilife may do's "empty" saying "does 3 things on its own" (g17 16).
7. **Needs you's groups and Mail** (med, real-looking, A10 rest): the groups header "1 to decide · 3 to reply · 7 FYI
   · 6 mail" leaves out the scams and renewals cards on the same page (g01 4); "Decide 1" chip with no To decide card
   (g01 7); "Nothing to decide / Still waiting on you…" loose on the open Fold, repeating the header
   (`NeedsYouScamScreensTest.kt:176` guards only the cover; g01 1); Mail's offline state a loose red sentence with no
   card or Try again (g02 5); Meeting prep by-hand "Meeting prep 30 min ›" over the same words (g02 8); the account
   Label "Outlook" as a purpose (g02 9).
8. **Empty and "none" states that read as broken** (med, rule 2, A12 rest): tiles "None / accounts yet", "None / placed
   yet", "No / dinners planned", "None / kept from AI" (g20 2); Leave's "No / holidays / to book" tile, Leave "one"'s
   Booked with no count, Leave's refused sheet with no Add (g22 5, 6, 1); empty Spending, Accounts and open-Fold Money
   as bare sentences ("Nothing imported yet" pushing the tab row down) (g03 12, g04 10); the Calendar's empty page with no
   Connect (g07 9); Vault empty's "Nothing to export yet…" with a disabled button (g22 9); Emergency empty promising
   three things with one button (g20 10); Bins and Date night empty with no + Add, Car empty with two adds (g21 5);
   Emergency "one" saying each empty state three ways (g20 3); the Bedside stand empty (see A2).
9. **The same thing said twice or three times** (med, rule 2): Leave's header over its tiles (g22 2); Emergency's,
   Dinners' and Bins' tiles over their chips (g20 4, g21 14); Date night's "every other Friday · 19:00" three times
   (g21 7); Appointments' header over its tile (g21 15); Reading's and Gifts' headers (g19 12); Lists' "5 to buy" three
   times (g12 14); Protected time's 19:00 three times (g18 4); the task sheet's "1/3" and "1 of 3 ticked" (g17 9); the
   routine page's "LAST RUN · Not yet" over "It hasn't run yet…" (g15 5); Tomorrow's Gym twice, the task editor's time
   twice (g10 8, 16); News' "Following · Arsenal" twice (g13 6); Work mode's "Just one day" caption over its row (g13 5);
   the Shopping card's row opening a sheet with the same line (g20 6); Today's "On now: Call with Priya" (g09 6); Your
   data's "6 items / 6 documents" (g16 9, g22 9); Family's "4 of 4 school steps on" over four On rows (g16 14); the
   allowance sheet's sentence under its steppers (g22 4); Train queue empty repeating its ⓘ (g11 2); the review ⓘ
   repeating the card's numbers as sentences (g05 7); Obi's voice said three times (g15 1).
10. **Dead bands and uneven spacing** (med/low, real-looking): Notifications' Alerts card padding and ~75 px gap (g14
    4); Health's rows with a button dropping their dot ~35 px (g14 11); Bedside's ~350 px band, the news cards filling
    two thirds (g11 11, 4); Protected time's 20 vs 55 px (g18 5); the To decide card's ~100 px band (g01 5); the Mail to
    answer card's ~70 px band (g02 13); the task detail's ~200 px band (g01 11); Shutdown's "Left from today" (g10 13);
    Work mode's FAMILY and ALWAYS NOTIFY gaps and mixed row sizes (g13 11); the Day list's ~200 px band (g07 15); the
    headline-only story (g13 15); the charge card's "Paid" over a blank band (g03 5); Study's "Pick a finish date" band
    (g08 8); Your data's saved row 10 px from its button (g16 10); the Tomorrow help card 16 px from the date (g10 7).
11. **Loose things outside cards** (med, rule 3, A13 rest): Train queue's "Saved for the train: Strike dates" (g11 7);
    Working on's "Nothing asked yet / Try…" (g12 6); the routine page's steps and LAST TIME rows (cards on New routine)
    (g15 4); Review's Still open, Ahead, North star and reflections (g06 5, g05 9); Today's open-Fold tasks (g09 5);
    Family's "Connect this device to your server first." (g16 3); News "one"'s three bare lines and Work mode's bare
    rows (g13 9, 10); Kids' chores sheet (g19 9); Study's "Planned "Pivot tables" for tomorrow" (g08 11); Mail's
    "Still to connect" and Connect pills, Messages' "Tap a person…" (g02 7); Settings' Appearance settings as cards in a
    card and "About this phone"'s Motion check table (g18 8, 7); Recovery key's word fields (g18 18); Notifications' red
    blocked sentence (g14 3); Speaking up's and Obi on calls' last lines (g14 7, 8); the Delete Treats sentence with four
    buttons and a stale toast (g03 7); the Car Bluetooth sheet's lone "None" (g21 3); Vault by-hand's added line (g22 8).
12. **Help in sentences instead of behind ⓘ** (med, rule 5): Obi's voice's 13-line ⓘ and the Live sheet's 7 lines (g15
    3); Talk's 11-line ⓘ and 6-line sheet paragraph, Team's five paragraphs (g17 12); Notifications' 12 lines (g14 10);
    Kids' 12 lines (g19 10); Calendars' and Study's ⓘ (g08 5); the Calendar's five paragraphs (g07 11); Goals' three
    places (g06 4); Review Balance's paragraph (g06 3, g05 8); All tidied mail (g02 6); the routine disclaimer four times
    (g15 2); Ask's line under the search box (g16 13); Work mode's commute paragraph and News Topics' source list (g13
    8); Trips' and Trip lists' footers (g19 10); Car's and Bins' in-page help and empty paragraphs (g21 13); Money's
    sheets (g03 13, g04 14); Standing errands' 2–3-line sentences (g12 8); Fasting's empty headings (g09 8); the Day
    list's hints (g07 11); Protected time's 9-line ⓘ (g18 6); Countdowns' add sheet (g22 11); Leave empty (g22 12).
13. **Cover wraps that drop the "·"** (low/med, A14 rest): "1 renewal due / From your lists", "· expires tomorrow 09:12",
    "Sat 14 Nov 07:40 ·", "£10.99 / a month" (g01 14); Activity's header (g16 6); the dream cover's "Home about 16:50"
    (g11 10); the peek (g10 14); "Clashes with work and the commute / · home about 18:50" (g09 7); toasts wrapping to 2–3
    lines (g01 12); undo lines mid-name (g19 17).
14. **Controls that don't look like what they do** (low/med, real-looking): DONE LATELY's undo labelled "Back" (g11 8);
    autonomy rows with no chevron (g17 5); Chase waits with no › (g02 11); "To a day…", "Not today", "Shop mode",
    "Untick all", "Whole day ›" bare text (g01 10, g17 14); the Obi row's tiny "˅" (g15 8); the lesson card's Delete
    not marked destructive and Forget all not red, ~32 dp (g08 10, g15 11); small pills ~32 dp on Vault and Leave (g22
    13); the Topics sheets with no Close (g13 12, g09 9); the Shut-down check a squashed oval (g10 12); Family's step
    values bare On/Off (g16 14); the unselected Live radio near-invisible (g15 12); the habit-type "+" tile (g06 9);
    Habits' and Study's "‹ Goals and habits" back link to a page titled "Goals" (g06 7, g08 17); "+ New list" with a
    radio (g06 8).
15. **The look's rules, still** (med, rule; A15 rest): about ten gold things on an opened mail row and the scam row
    (gold Start, Reply, Done, Task, ··· More, Read the whole email ›) (g01 2, g02 2, high); about nine on Today (g09 4);
    two filled gold Approve or Add per screen (g01 3); tidied Select's five (g02 3); the goal sheet's four (g05 2); the
    Obi answer's five (g03 8); gold as a data colour on the Needs ring, Fuel and the colour picker (g03 9); Close gold
    on Settings, About you, AI, Health, Family, Appointments, Trips, School, Reading, People, Life admin, Gifts and white
    on their siblings (g18 10, g16 5, g15 9, g14 6, g21 1, g19 7); Family's lead-off "+ Add" filled gold (g16 4);
    Bedside's three and the ring (g11 3); Tomorrow's three (g10 6); the Day list's and Calendar's many (g07 10);
    Autonomy's and Team's (g17 11); Routines' and Obi's voice's ⓘ plus a filled button (g15 6); Study's ring plus
    Start (g08 6); News' ⓘ plus Mark all read (g13 7); Trip lists' and the School date sheet's (g19 7); Lists' tab inks
    two ways (g12 13); light Today's three card fills (g09 11); faint dark Activity "Why:", goal dots and the fasting
    ring (g16 16, g06 6); the light "Ask Obi for an errand" chip at ~1.05:1 (g12 9).

## B · For the whole-app layout review

Unchanged: the open Fold waits on #63 (this week's stretched single columns: Mail, News, Lists, Working on, Speaking
up, Notifications, Health, Talk, Team, AI spend, Facts, Emergency, Dinners, Train queue, Recovery key's fields; Goals
in a narrow centred column against Review full width; Obi on calls at ~1370 px against its full-bleed siblings; Needs
you's right column a lone "No FYI or tidied mail right now"); Health and settings in the look on #58; the Mac on #59;
the always-open add bars on #62; Habits on Today on Meka's yes. Fix in A only what is a real fault inside today's
layout (a cut, an overlap, a wrong number, a contradiction, developer output); leave the stretched open-Fold layouts to
the look.

## C · Each reviewer's findings (condensed)

The reviewers returned their reports as text; each is condensed here to its ranked findings (severity; kind) and its
re-check of last week's items. Shot names are under `docs/screens/fold/<area>/` on the `screens` branch at 5cabba6a.

### g01-needs-you (34 of 34)
1. Open Fold "Nothing to decide / Still waiting on you…" loose with a gold check, repeats the header (med; real/rule) — inner-dark-mail.
2. ~10 gold things on an opened mail row and the scam row (high; rule) — mail-box-cover-dark-open, cover-dark-scams-by-hand, cover-dark-mail-ai-info.
3. Two filled gold Approve / Add per screen; "I'll work from home" fill beside a gold moon (med; rule) — decide-*.
4. Groups header omits the scams and renewals cards on the same page (med; real) — groups-cover-*.
5. "At work until 17:30 · 37 held for later ›" inside To decide with ~100 px band (by design per NeedsYouGroupsView.kt:260) (med; rule).
6. Open Fold right column a lone "No FYI or tidied mail right now" (med; #63).
7. "Decide 1" chip with no To decide card (med; real) — cover-*-school.
8. Messages fixtures disagree between siblings (low/med; fixture). 9. Morgan's preview on its own line from the card edge (low/med).
10. "To a day…" / "Not today" bare text (med; rule). 11. Task detail's second outlined Done, ~200 px band (low/med).
12. Toasts as 2–3-line sentences (low). 13. By-hand's done task not in the "one" fixture (low; unsure).
14. Lines starting or ending with "·", "£10.99 / a month", "1 renewal due / From your lists" (low).
15. Truncations "Game testin…", "Counc…", "foot…" (low). 16. School named three ways; "this Saturday" dated Sat 24 Oct (low; fixture).
17. October and December dates mixed across siblings (low; fixture). 18. Help sentences on decide-others; indents (low).
19. Fingerprint line inside the £12.50 card only (low).
Last week: A2 fixed; A10 partly; A11 fixed; A13 still; A14 still; A15 still on mail rows, scams, approvals; task detail fixed.

### g02-needs-you-mail (22 of 22)
1. Open Fold Mail one stretched column, Undo jammed at the edge (med; #63). 2. Light open mail row gold everywhere, "··· More" wraps (med; rule).
3. Tidied Select ~5 gold (med/low). 4. Log "2 / junk emails → Trash" with Undo mid-lines (med; real).
5. Offline a loose red sentence, no card or Try again (med; rule). 6. All tidied mail rows loose, help paragraph on page (med; rule).
7. "Still to connect…", Connect pills, "Tap a person…" loose (low/med). 8. Meeting prep by-hand repeats itself (low).
9. ⓘ names "Outlook" as a purpose; Label "Outlook" (low/med). 10. "Mark tidied mail as read · Off" line reads oddly; dry run vs tidied 14 (low; unsure).
11. Chase waits with no › (low). 12. Truncations (low). 13. ~70 px band under "1–5 of 6" (low). 14. "Mark an email read when / I open it" (low).
Last week: A4 mostly fixed; A8 fixed; A10 fixed; A11 fixed; A13 partly; A14 still; A15 partly.

### g03-money (34 of 34)
1. Coffee £16.85 vs £20.40 already vs "£10 of £15" with £17 moved (high; real/fixture).
2. Lunch Flow "updated just now" over Reconnect … last updated Wed 21 Oct; card all orange, gold link (high; real) — cover-dark-accounts-reconnect.
3. Marking Tesco Shared changes its category (med) — cover-dark-payment-sheet(-marked).
4. Card balances two signs and colours, absent on siblings (med). 5. Charge card "Paid" over a band; typed value grey as placeholder (med).
6. Chip rows sliced under sheet headers; "Side hustle" cut; Create and Done (med; real). 7. Delete Treats: four buttons and a stale toast (med).
8. Obi answer privacy line cut by Done; five gold things (med). 9. Gold as data colour (med; rule).
10. "line starts in November" with no line (med). 11. Try chip £1,100 vs £1,050 (low; fixture).
12. Spending and Accounts empty bare (med; rule). 13. Help sentences on sheets (low). 14. Account sheet's balance three ways (low).
15. "Not for me" on a third line; "from 1 of 3 ideas" (low). 16. "£1,357.29" pence; £36,800 includes pension; "owed on cards / £6,000"; Coffee £3.20 vs £3.40; "Council TAX" (low).
17. Refunds all "since today" (low; fixture).
Checks right: ring £130 = £72 + £58; percentages to £583; £1,775. Last week: A3 ring and Fuel fixed; coffee and card balances partly; C7, C9, C10 still.

### g04-money (34 of 34)
1. What-if "Halve Shopping" chip one letter wide, ~800 px tall (high; real) — cover-dark-plan-whatif.
2. Side hustle "Out £1,285.50 · 33 costs" vs rows £1,035.94 / 15 (high) — cover-dark-side-hustle-sheet.
3. Salary counted as side-hustle income, groceries and bills as costs; HMRC line (high; fixture, real if unguarded).
4. October £645 vs £583 vs forecast £390 feeding every plan (high; real). 5. Worth sheet "4 accounts aren't in it" vs balances (med; fixture).
6. Worth sheet placeholder repeats the real £42,000 (med). 7. £36,800 includes the pension; "line starts in November" (med).
8. Paying abroad's payments missing from latest payments (med; fixture). 9. Light payment sheet's 4th chip behind Done (med).
10. Open-Fold empty Money a bare sentence pushing the tabs down (med; rule). 11. No-spend dots filled, count 0 (med; unsure).
12. Fuel "£58 over · new this month" (low/med). 13. Card signs; "Platinum Card/card" (low). 14. Help sentences; Ask Obi gold (low).
15. Add-address one field; Kestrel's unlabelled dollars (low). 16. Wraps; Bills footer cut (low). 17. "Other" both category and unsorted label (low).
18. "Council TAX", refunds "since today", sawtooth line (low; fixture).
Last week: ring and goal sheet fixed; forecast still; card balances partly; Streamly fixed; "Council TAX" still.

### g05-money-plan-layout-review (34 of 34)
1. Plan "£645" vs "£583 out by the 21st" in sibling shots (high; real). 2. Goal sheet £800 of £3,000 vs "No money goals yet"; four gold; help paragraph (high).
3. Plans each spend the whole £2,110 (med; real). 4. Fuel "£58 over" (med). 5. Layout shots on another month (med; fixture).
6. Bills to come £142 vs paid Thu 1 Oct (intended per MoneySpending.kt:227) (low-med; unsure). 7. Review ⓘ repeats the numbers, "about" on pence (med; rule).
8. Help sentences on Clear my cards and Balance (med). 9. Review sections loose; reflections' tiny "˄" (med; rule).
10. Cover wraps "Add a £ / goal", "Not for me", "Dec 2027 / 14 mo" (low). 11. Empty week "40 h 30 of your 40 h 30" vs 39 h 30 (low; unsure).
12. Family target 8 h vs 10 h; Health trend met vs short (low; fixture). 13. "2 needed a decision" vs 3 of 4 (low; unsure).
14. One question three names; REFLECT over "Reflect on your week" (low). 15. "40 %", small Edit, "Tradin", "Not set" track, fixture names (low).
Last week: A3 partly; A6, A8, A11, A15 (Review) fixed; g3a 5, 6, g3b 12 still.

### g06-review-goals-habits (20 of 20)
1. Goals "2 to do today" vs Habits 5 left (med; unsure). 2. Red slip dot two meanings (med). 3. Balance said three times (med; rule).
4. Goals' help in three places (med; rule). 5. Review rows outside cards (med; rule). 6. Dark fasting ring and goal dots ~1.1:1 (low-med).
7. "‹ Goals and habits" back to "Goals" (low). 8. "+ New list" radio; loose line (low). 9. Green "+" type tile (low; unsure).
10. Day-strip bars all the same (low; unsure). 11. Review's habits vs Habits' (low; fixture). 12. REFLECT label repeat (low).
13. Three tiles leave an empty slot (low). 14. Orphan "40 %" (low; unsure). 15. Goals narrow column vs Review full width open (low).
Last week: g3b 1–3, 6, 8, A8, A11, A15 fixed; g3b 4, 7, 9, 11, 12 still; g3b 10 partly.

### g07-day-list-calendar (31 of 31)
1. Thursday's school call in the week grid's all-day row (high; real). 2. Wednesday's line hides Priya; open Board cuts the swim (high; real).
3. Board misses Parents' evening, Inset day, Book fair week (med; real). 4. ⓘ vs legend on clashes (CalendarRoute.kt:610) (med).
5. Moved toast names the wrong row; 19:45 not 19:15 (med; real). 6. Book fair week on Wednesday only (med; unsure).
7. Open Board drag slices the 22:00 row (med). 8. "Quarterly planning with / the design / …" (low). 9. Calendar empty no Connect (med; rule).
10. Many gold things (med; rule). 11. Help sentences (med; rule). 12. "21:30" vs "about 21:30" (low). 13. "Fit times from 19:15" vs "Fit times" (low).
14. Light sheets barely dim; Done and Close (low). 15. Dead bands (low). 16. Gym under Work (low; fixture).
Last week: A1 partly; A4 fixed (toast wording wrong); A6 partly; A7 folded still; A9 partly; A15 still.

### g08-calendars-study (26 of 26)
1. Study lessons don't fit "Each session 45 min"; done module scheduled (high; real). 2. "Pick a finish date to start" with sessions listed (med).
3. Next 7 days' three-line titles (med). 4. Help breaks early (CalendarAccess.kt:76, StudyPage.kt:11) (med). 5. Help paragraphs (med; rule).
6. Several gold (med). 7. Outlook expired but On (med). 8. Band under "Pick a finish date"; dark rows indented (med).
9. Four ways to add lessons (low/med). 10. Lesson card buttons (low). 11. Loose "Planned …" line (low). 12. "When you / can study" (low).
13. Sync times two formats (low). 14. "Personal" twice (low; fixture). 15. ⓘ open behind the Connect sheet (low; unsure).
16. Round Add beside pill Cancel; Title-size error; band (low). 17. Back link name (low). 18. Open-Fold empty crop (low; unsure).
Last week: A9 fixed; A1 3 vs 9 fixed; A11 partly; A7 still; A13 fixed; A15 partly.

### g09-fasting-today-brief (34 of 34)
1. Open-Fold Today dead bands and a ghost "Navilife health" line (med; real). 2. Open-Fold schedule card top cut (med; real) — inner-dark-schedule.
3. Fast 03:45 → 19:45 against 16:8 and dinner at 20:00 (low; fixture). 4. ~9 gold on Today (med; rule).
5. Open-Fold tasks outside cards, "120 min" (med). 6. "On now" loose and repeated (low). 7. "/ · home about 18:50", "today" alone (low).
8. Fasting empty help under headings (low). 9. Topics sheet no Close (low). 10. Got-it Done pill label left (low).
11. Light Today three card fills (low). 12. Ring markers at 4/8/12 h (low; unsure). 13. "RENEWAL · Water bill" (low; fixture).
Last week: A1 fixed here; A7 partly; A11 fixed; A12 partly; A15 still on Today, fixed on Fasting.

### g10-tomorrow-week-ahead-shutdown (30 of 30)
1. "Starts at 14:00 · Book the MOT" above work from 07:40 (EveningShutdown.kt ~306) (high; real) — tomorrow/cover-dark-added.
2. Week ahead clashes unmarked (med; A10). 3. Half-width title wraps (med). 4. Shutdown's Tomorrow tasks in done-grey (med).
5. "Suggested from Work at / 09:00" (low/med). 6. Tomorrow three gold (med). 7. Help card two paragraphs, 16 px gap (low/med).
8. Gym twice (low). 9. Week ahead loose lines, no ⓘ (low/med). 10. "No next step yet · add one" faint (low).
11. Sunday heads-up Off vs 18:00 (low; fixture). 12. Squashed gold oval (low). 13. ~100 px under one row (low).
14. Peek drops "·", lone card (low). 15. Counts larger than the date label (low). 16. Editor repeats the time (low).
17. MOT done today and added tomorrow (low; fixture). 18. Friday an office day (low; unsure).
Last week: A6, A7, A12, A13, A14, A15 (editor, Week ahead) fixed; Tomorrow gold, A1 partly; A10 still.

### g11-bedside-watch-train-queue (24 of 24)
1. Reader body one sentence ×4; Done and Open online loose; title break (high; fixture + rule) — train-queue/cover-dark-reader.
2. Help sentences on Train queue and Watch (med). 3. Bedside three gold; ring all gold (med). 4. News cards two-thirds wide, faint (low/med).
5. Alarm 06:30 vs 06:00 unexplained (BedsideScreensTest.kt:256/276) (low/med). 6. URL broken mid-word (low/med).
7. "Saved for the train: Strike dates" loose (med). 8. Undo labelled "Back" (low/med). 9. "2 watches are linked" card; two gold (low/med).
10. Dream cover drops "·" (low). 11. "‹ Back" vs "‹ Clock"; dead bands (low). 12. "first at 10:00" over work 09:00 (low; unsure).
13. "Nothing else planned today" when empty (low). 14. "1 renewal due" unchecked (low; unsure). 15. Open Fold stretched; light Remove contrast (low).
Last week: A1 by design, unexplained; A7 partly; A15 Train queue partly, Bedside still; help still.

### g12-lists-working-on (32 of 32)
1. Renewals watcher's Home insurance vs Lists' three renewals (high; fixture). 2. "Chase Casey" vs Taylor due today (high).
3. "On 2 errands" over three cards (med; unsure; ObiWorkingOn.kt:292). 4. Follow-up chaser twice (med). 5. Early cover breaks ×6 (med).
6. "Nothing asked yet" loose (med; rule). 7. Call card says "check it's theirs" twice; −/+ float (med/low). 8. Standing errands' sentences (med).
9. Light chip ~1.05:1; dark chips (low/med). 10. Redrafted still "Needs you"; placeholder draft (low). 11. Help stray capital, 8 lines (low).
12. Open Fold stretched (med; #63). 13. Lists' two inks (low). 14. "5 to buy" three times; header inset (low).
15. Shopping insert order (low; unsure). 16. Promises by-hand data swap (low/med; fixture). 17. "since today", Casey twice, "Car / insurance" (low).
Last week: A15 Working on fixed; help partly; A7 still; A14 partly; g7b 8 partly; g7a 10 still.

### g13-news-work (29 of 29)
1. Open-Fold News full-bleed (med; #63). 2. "When you work" cut on the cover (med). 3. "On · no one yet" plus a sentence (med).
4. Block dialog past the frame; second wording (med). 5. "Just one day" caption over its row (med). 6. Following said twice; two gold (med).
7. ⓘ plus Mark all read gold (med). 8. Help sentences (med). 9. Loose lines (med). 10. Hours editor bare rows, chevrons misaligned (low/med).
11. Lower Work mode uneven (low/med). 12. Topics sheet no Close, faint dots (low). 13. Topic colours uneven (low; unsure).
14. Empty commute a default as a value (low; unsure). 15. Headline-only band (low). 16. Spanish sources Off with Spanish sources showing (low; unsure).
Last week: A6 partly; A11 still fixed; A15 partly; g7b 2 still; g7b 7 partly; g8a 5, 7, 8 still; A14 fixed.

### g14-obi-calls-speak-up-notifications-health (32 of 32)
1. "Not muted" over "Nothing is said out loud … until then" (SpeakUp.kt:252–254) (high; real). 2. Health "can ring" lowercase five lines (med).
3. Notifications blocked said three ways, red sentence loose (med). 4. Notifications dead band (med). 5. Open-Fold skeletons differ (med; rule).
6. Health many gold; Close inks differ (med). 7. Speaking up two gold muted; loose last line (low-med). 8. Obi on calls ⓘ plus Live switch (low-med).
9. Obi on calls' tangled help (med). 10. Notifications' 12-line help flush on the next line (med). 11. Health rows misaligned (low-med).
12. Cap bar empty at £0 (low). 13. "many" with nothing said (low; fixture). 14. By-hand two changes (low; fixture). 15. Off-frame by-hand changes (low).
16. Bracket wraps, "Calendar · Outlook / Outlook", third size (low).
Last week: A6, A7, A13, g8b 7 fixed; g8b 4, 5, g8a 3 partly; g8a 10, g8b 8–10 still.

### g15-ai-voice-routines (35 of 35)
1. "Obi's voice" tag on Charon with Orus chosen (med; real). 2. Routine disclaimer four times (med; rule). 3. Help paragraphs (med).
4. Routine page steps loose vs New routine cards (med). 5. "Not yet" said twice; running card repeats the title (low-med).
6. Two gold per screen (med). 7. AI "one" vs "many" differ; empty's open block (low-med). 8. Tiny "˅" (low). 9. Close inks (low).
10. Voice empty drops Sample; Face line only there; 30 days twice (low). 11. Notes larger than titles; Forget all small, not red (low).
12. Live radio near-invisible (low). 13. "Bin night" half-width box (low). 14. Step titles wrap (low). 15. AI spend full width open (low).
16. "OBI MADE THESE STEPS" over non-steps (low).
Checks right: AI spend sums. Last week: A6, A11, A13 fixed; A15 still; g9a partly.

### g16-routines-family-activity-your-data-ask (29 of 29)
1. "2 calls stopped" vs one row (TalkActivityScreensTest:75) (med; unsure). 2. Family four empty wordings (FamilyPage.kt:85–86) (med).
3. "Connect this device…" loose; + Add live (med). 4. Lead-off + Add filled gold (med). 5. Close gold on Family only (low/med).
6. Activity header drops "·"; counts hard to add (low/med). 7. Early wraps (low/med). 8. Morning brief tomorrow vs not set up (med; unsure).
9. "6 items / 6 documents" (low/med). 10. Saved row 10 px; file name (low). 11. "Waiting for 1 · +1" (low/med). 12. Ask two gold (low).
13. Help sentences (low/med). 14. Family tiles repeat rows; inks; bare On/Off (low). 15. "Goals and / habits" stretches tiles (low).
16. Faint "Why:" (low).
Last week: A12/A15 Family tiles fixed; A8 Ask fixed; A15 partly; g9b 11 partly; g9b 7, g9a 10, A14 still.

### g17-talk-autonomy-team-task-sheet (23 of 23)
1. All-ticked card cut by the bottom bar; Complete duplicates Done (med; real). 2. Talk "changed" flips two, no Undo (med; fixture).
3. "for your Add" (med; unsure). 4. "from / mail" wraps (med). 5. Rows with no chevron (low/med). 6. Reminders in two orders (low/med).
7. Obi's "3 things" uncheckable (low/med; unsure). 8. Ticked row drag handles differ (low). 9. "1/3" twice (low).
10. "Pause" vs "Pause for today"; "he"; log size (low). 11. Gold on Autonomy, Team, Talk (med). 12. Help paragraphs (med).
13. Off sub-line wraps at 60% (low). 14. Bare text actions (low). 15. Open Fold stretched (low; #63). 16. "empty" not empty (low; fixture).
Last week: g9b 2, 5, 8, 9 fixed; g9b 1, 3 partly; g9b 10, 12 still; task-sheet gold fixed.

### g18-recovery-settings-about-you-setup-protected (33 of 33)
1. Protected header ignores tonight's exception (med; real). 2. By-hand two changes (low-med; fixture). 3. "Weekends and bank / holidays" (med).
4. 19:00 three times (med; rule). 5. Spacing uneven (low). 6. 9-line ⓘ; "Off" oddly (low). 7. "About this phone" Motion check table (med).
8. Appearance cards in a card, sizes (med). 9. Two sentences joined; early wrap; band (low). 10. Close gold vs white (low).
11. "Saved" twice (low-med; unsure). 12. About you gap, wrap, help sentence (low). 13. Setup "reconnect it" beside Reconnect (low).
14. "1 couldn't be checked" with no row marked (low; unsure). 15. "and Priya and 1 more" (low). 16. "Show the words again" vs ⓘ (low; unsure).
17. Used status all amber (low). 18. Word fields outside cards (low).
Last week: A5 partly; A6 fixed; A7 partly; A8, A11, A15 Setup fixed; help still; C7, C10, C11 still.

### g19-trips-trip-lists-school-reading-people-life-admin-kids-gifts (33 of 33)
1. Life admin hour moved onto the trip and a birthday (med; fixture). 2. Travel insurance added to To pack (med).
3. Documents "1 of 4" vs 3; bare "Passport" (med). 4. "Order-by day passed" on the day (med; unsure). 5. Gifts by-hand swaps ideas (low-med).
6. "…la…" cut (low-med). 7. Gold inconsistent; Kids fixed (KidsPane.kt:138) (med). 8. Kids by-hand £6 (low-med). 9. Chores sheet loose (med).
10. Help sentences; Kids' 12-line ⓘ (med). 11. Empty boxes repeat tiles (low-med). 12. Headers repeat tiles (low). 13. Third tile wording; chips (low).
14. Trip list "›" and untappable line (low). 15. ⓘ crowding + Add (low). 16. School "every week" 1 → 2 (low; unsure). 17. Undo lines mid-name (low).
18. "Birthdays and / anniversaries"; "1 of 1 sizes kept" (low). 19. Half term row wraps (low).
Last week: A6 fixed; A8 fixed (see 1); A7 fixed; A12 fixed; C11-7, 8, 9 still; A15 Kids fixed.

### g20-facts-emergency-dinners (31 of 31)
1. Edit sheets: empty field, wrong hint, no Save (med; real). 2. "None / accounts yet" tiles (med; rule). 3. Emergency "one" three ways (low-med).
4. Tiles repeat chips (low). 5. Dinners pickers don't show what's taken (low-med). 6. Shopping row opens the same line (low).
7. Open Fold stretched (low-med; #63). 8. Emergency help early breaks (low). 9. Tile numbers label-sized (low). 10. Empty promises three things (low).
11. Lower-case places (low; fixture). 12. Facts by-hand three changes (low; unsure). 13. Mixed quotes (low). 14. ⓘ plus + Add gold (low).
Checked: Dinners by-hand totals agree (LifePlacesScreensTest.kt:545–579). Last week: A7, A12, A15 fixed; tiles, quotes, GP twice still.

### g21-date-night-car-bins-appointments (34 of 34)
1. Appointments' Close gold (med; rule). 2. Sheet's "Booked" pill for an unbooked night (med). 3. Bluetooth sheet's lone "None" (med).
4. Parked sheet's bay field empty; three action styles (med). 5. Empty pages each different (med; rule). 6. "Not yet / to book" (low-med).
7. Every other Friday three times (low). 8. Chips wrap with gaps; two Closes (low). 9. Timer example in the past (low; fixture).
10. "Parked 2" under one Find my car; tile wording; wraps (low). 11. Two section styles; lone Stop timer (low). 12. By-hand Close cut (low).
13. Help sentences (low). 14. Bins tiles repeat cards (low). 15. Appointments header repeats tile; Overdue with no length (low).
16. Bins' Christmas example two ways (low; fixture). 17. ⓘ to + Add gap ~11 dp (low; unsure).
Dates check clean. Last week: A8 fixed; A7 partly; A15 Date night fixed; C4, C7–C9 still.

### g22-vault-leave-countdowns (21 of 21)
1. Leave's refused sheet no Add; error styles differ (med). 2. Leave header repeats tiles (low-med). 3. Scrolled shots hide the header (med).
4. Allowance sheet sentence repeats steppers; no Done (low). 5. "No / holidays / to book" tile (low-med). 6. "Booked" no count in one (low).
7. Spain's next-year day not in its card (low; unsure). 8. Vault by-hand loose line; Railcard open (low-med). 9. Vault empty help; "6 items / 6 documents" (med).
10. Vault row forms differ; white status like an action (low). 11. Countdowns add sheet error plus help; ring scale (low). 12. Leave empty help (low).
13. Small pills ~32 dp (low; unsure). 14. Two gold per page (low).
Checked: dates and counts agree. Last week: C2, C3 fixed; C1 partly; C4–C9 still; A12 partly; A15 still.
