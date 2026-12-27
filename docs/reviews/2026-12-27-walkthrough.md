# Weekly walk-through, 2026-12-27 (quality gate (5), week 10)

**How:** the 737 screenshots that changed since last week's set (`screens` branch, 5cabba6a → f299cbc6, CI run 2896 →
3170), split in twenty-six groups of 10–34 and read by twenty-six fresh reviewers who did not build the screens
(**every shot was read**, 737 of 737), folded and open, dark and light, against `docs/design/`, the look's six rules and
last week's section A (`2026-12-20-walkthrough.md`) in each area. The Mac still isn't covered (no Mac shots on the
branch). Each reviewer's report is in section C as they returned it; section A is the ranked list to fix. Each item is a
reviewer's reading: the fixing run confirms it in the code first (a real sum or rule to fix, or a shot's fixture to make
agree) before changing anything; a few are marked "unsure". Group codes: g01–g02 Needs you, g03 Mail, g04–g06 Money,
g07 Review, g08 Goals, Habits, Day list, g09 Calendar, Calendars, g10 Study, Fasting, g11 Today, Brief, Tomorrow, Week
ahead, g12 Shutdown, Bedside, Watch, g13 Train queue, Lists, g14 Working on, News, g15 Work mode, Obi on calls, Speaking
up, g16 Notifications, Health, AI, g17 Obi's voice, Voice notes, Routines, g18 Family, Activity, Your data, g19 Ask,
Talk, What Navilife may do, Your team, g20 Task sheet, Recovery key, Settings, About you, Setup, g21 Protected time,
Trips, Trip lists, School, g22 Reading, People, Life admin, Kids, g23 Gifts, Facts, Emergency, g24 Dinners, Date night,
Car, g25 Bins, Appointments, Vault, g26 Leave, Countdowns, Errands.

**From 20 Dec, now fixed (reviewers' re-check):** Plan's October £645 now matches Spending everywhere (no £583); the goal
sheet agrees with Goals (Holiday £800 = Savings £800); Fuel "£58 new" on Plan and Spending; Tesco marked Shared keeps
Groceries; card balances −£4,200 orange on Accounts and Bills; "£36,800 across 3 accounts and 1 thing outside"; the
side hustle's rows add up and salary is no longer income; Speaking up's "Not muted" line; Tomorrow's "Starts at 14:00 ·
Book the MOT" top card; Week ahead marks clashes; Obi's voice tag on the voice chosen; Protected time's header knows
tonight; Needs you's header names scams and renewals, no "Decide 1" without a card, one filled yes; Calendar's empty
state has Connect and the school call is out of the all-day row; the Day list's moved toast names the right row;
Health's "can ring" lines; Notifications' red loose sentence and dead band; Emergency's and Facts' edit sheets; the
Close ink is the same everywhere; Train queue's reader body and Lists' "5 to buy" ×3; Study's ring no longer gold;
trip documents counted 3; most by-hand shots now change one thing.
**Partly fixed:** Money's plans (Christmas now taken off; the cards' £500 and the saving still not), Today's gold (about
9 → 5), Needs you's mail-row gold (about 10 → 5), help paragraphs shorter in Kids, Talk, Team, voice, Notifications.
**Still there:** the £390 average month under £645 by the 21st; "Oakfield Council TAX"; Study lessons longer than their
sessions; the fast starting 03:45; the Bedside alarm moving unexplained; "Parents' evening / at Oakfield School" and the
other early wraps; Add a link's URL break; the open Board's missing calendar days; the look's rules (A9–A14).

## A · Found and fixing (no mockup needed), ranked

1. **Money's numbers still don't agree** (high, real-looking): Plan's "OUT / MONTH £390 · an average month" sits under
   "October so far £645 · £190 over usual by the 21st" (usual by the 21st would be £455, more than the whole month's
   £390; September was £400.84), and £390 still feeds "LEFT OVER £2,110", "+£12,660 / +£25,320" (g04 1, g06 1); each
   plan still spends the left-over alone: Save each month "£1,050 … leaves about £880 spare" ignores the cards' £500,
   Clear my cards "leaving about £1,430" ignores the £1,050 saving (together £1,730 of £2,110) (g06 1, g04 1); the
   more-coffee shots have Groceries "£72 over" (£92 everywhere else) and "£1,060 spare" with no Christmas taken off
   (g05 1); the side hustle still books the whole Current account's personal spending as costs ("Loss £1,285.50 · 33
   costs" = Groceries, Bills, Transport) (g05 2); the layout shots sit on Sat 3 Oct (£216, Groceries £71.25) while every
   other shot is the 21st (g04 3); Plan's cards show APR, "clear by" dates and unsigned white £4,200/£1,800 while Accounts,
   Bills and the card sheet have no APR or due day (g04 5); the card sheet's set "Due on the 23rd" is grey like the
   placeholders and Statement balance empty beside −£4,200 (g04 4); empty Accounts says "import it here" with no Import
   or Connect button (g04 2); the edit-category sheet's "MONTHLY CAP" heading has nothing under it (g05 3); the no-spend
   dots M and T look ticked under "0 this week" (g06 3); Fun money "£56.60 / of £60" with a nearly full bar reads as
   nearly spent (g06 4, unsure); "£190 over usual" vs the rows' £150 (g05 9, unsure).
2. **Things cut off** (high/med, real): Work mode's hours editor cuts the seventh day chip (Sunday) to a sliver on the
   cover (`WorkScreens.kt:279/812`, seven 44 dp targets in a Row; g15 1); Trip list's Documents group header loses its
   top and its note's first letter on the cover (g21 1); the cover Week grid cuts nearly every title ("Book fair we…",
   "Gym before …", "Ring the sch…") and the open Fold several (g09 1); open-Fold Today scrolled: the tasks card's top cut
   flat under the habit chips, a ghost "Navilife health…" line above Set up, and Set up truncated "…Call / screening…"
   (g11 1, 3); Needs you's mail-row-info shot clips "you offered" and stacks loose rows (g02 1); Obi's answer's fourth Try
   chip under the privacy footer (g04 10); Car by-hand's Close cut at the top (g24 12); the cover cuts Voice notes' garden
   note "…plant the b…" and Train queue's ft.com title with no way to see the rest (g17 6, g13 3); "What went well? /
   Shipped the relea…" with half the row empty (g07 4).
3. **Lines that contradict each other** (high/med, real): Goals says Floss, Read and Walk are "Behind · 0 of 7 this week"
   and No cake "No slips in 7 days" while Habits says all five "start today", with red past-day dots on habits starting
   today (`Goals.kt:484` vs `HabitBoard.kt:239`; g08 1); Study books "Welcome and setup + 2 more" (about 2 h) and "Pivot
   tables · 1 h" into 45-min sessions and still shows "On track for Wed 18 Nov" in green (g10 1, 2); Working on keeps
   "Nothing asked yet / Try 'find someone…'" while it holds or finished a call, and a barber's "Two haircuts" gets "Party
   size and time" and a PEOPLE tile (g14 1, 2); Shutdown draws tomorrow's open tasks in done-grey (g12 2); Protected's
   tonight card "work mail shows as it comes" over the Work mail row "Waits till morning" (g21 4); What Navilife may do
   "one": "Add what you ask for" on vs "Add to shopping · Asks first" (g19 1, unsure); Calendar's help "an amber dot
   clashes" where the Agenda draws no amber dot (g09 4); Mail by-hand "Autopilot · Off" over "Autopilot, dry run · would
   tidy 46" (g03 2); an empty week's Work "40 h 30 of your 40 h 30" with a full bar (g07 1); the renewals count "2
   renewals" vs "1 renewal due" plus "Renewals found in mail 2" (g02 4); Family's + Add live beside "Connect this device
   to your server first" and Recovery key's not-connected state with no way to connect (g18 4, g20 1); Settings'
   Appearance shown twice ("Appearance · Dark" over "Theme · Dark ›") (g20 2); the Bedside wake alarm 06:30 by day,
   06:00 in the evening, with nothing saying it moved (g12 3).
4. **The open Day list Board** (high/med, real): Wednesday shows one task then "↓ 3 more" over about 350 px of empty
   column, so the task being edited and the dragged one can't be seen (g08 2); the open Board still leaves out "On the
   calendar" (Book fair week, Inset day; Parents' evening nowhere) (g08 3); "Earlier: … Swimming lesson 18:30–19:15"
   above the 12:00 task (g08 4); the moved toast covers Book the MOT (g08 5); "Nothing planned yet." over a ~600 px blank
   band on Board "two" (g08 14).
5. **Developer words and garbled lines** (med, real): the export file is saved as "meka-export-2026-10-21.json" (the old
   codename, `DataExport.kt:184`; g18 1); Mail's ⓘ "Personal, or Business, the work mail Protected time can hold till
   morning." (`MailPage.kt:12`; g03 4); "1 more after the next 30 days · All shows it" (`RenewalCards.kt:131`; g13 10);
   About this phone's "Phone's animation scale: 1× · Power saving: Off" and "Navilife Motion: Subtle" beside "Animations
   on · Subtle" (g20 4); "Listening · on this phone, no signal" (g04 10, unsure); the Review ⓘ's subjectless "After
   Bills, Groceries (£120.50) and Transport (£38.50)." (g04 8).
6. **Lists whose dots drop where they shouldn't** (med, real): the open Fold's tidy log runs "3 newsletters → … 1
   receipt … 8 notifications …" together with no "·" (the week 9 `DotListText` drop, `MailPane.kt:773`; g03 1); Working
   on's cover drops the "·" and starts a capitalised line "Car insurance renews Sat 24 Oct / Cancel by…" (g14 4);
   Activity's cover lines wrap at about 70% and end on "·" ("Added / "Book the boiler service" · / Fri 23 Oct") (g18 5).
7. **Early wraps and lone words** (med/low, real; A5 rest): Routines' step titles "Bins / and car dates" (one string,
   `Routines.kt:287`), "Show my bills / for the week", New routine's "Just show · Asks / you · Obi does it" (g17 2, 3);
   Obi on calls' switch lines "Obi talks naturally instead / of the script" and four more (g15 6); "Renewals and promises
   from / mail", "School events from / the school's emails" (g19 3); "Parents' evening / at Oakfield School", "Ring the
   school / about the trip", "Suggested from Work at / 09:00" (g12 4, g11 7); "A heads-up … the evening / before" (g25 8);
   Talk's "…shows Today / and waits for you." (g19 9); "Nudge me 10 minutes / before", "When you / can study" (g10 8);
   "Car / insurance", "about / £552 a year" (g13 9); "return the / parcel", "Grandma Rose's / birthday" (g26 7);
   confirmation lines "…Lend the / ladder", "…Andy / Weir" (g22 6); "Home insurance for the flat / and its contents"
   with an empty right column reserved (g22 10); "Only the commute home left / today" (g11 8); "Birthdays and /
   anniversaries" beside See all (g23 7); "Goals and / habits" making a tile row taller (g19 12); "Used Mon 19 Oct to
   connect / the Mac" (g20 11); "Mark an email read when / I open it" (g03 8); "Not yet / to book · a / week before"
   (g24 3); "Add a £ / goal", "Cap a category / for the month" (g06 5).
8. **Sibling shots that disagree** (med/low, fixture unless said): Calendar "one" "1 event" vs Calendars "2 events
   across its 2 calendars", and the by-hand pair (renamed "School run" vs "Kids", 2 vs 11 events) (g09 2, 3); News "6
   new · AI 2" vs "7 new · AI 3" over the same stories, Topics "+2" vs the sheet's "+3" with UK ticked (g14 8, 9);
   Working on's header "1 stopped" in one shot only (g14 3); Needs you's renewals "Streamly, Music Plus" vs Streamly and
   Safe Drive, Messages Lee/GT/Priya at two different times, FYI 7 vs 2, October and December dates mixed (g01 2, 7; g02
   5, 6); Bins' reminder 17:00 behind the council sheet vs 19:00 (g25 3); the water bill a RENEWAL on Today but a bill on
   Tomorrow (g11 5); Tomorrow's empty and added shots vs Today's "Plan tomorrow · 1 event · 2 tasks", the MOT at 14:00
   inside work unmarked (g11 6); Speaking up's siblings swap Tomorrow/Reply/a-day settings (g15 12); by-hand shots that
   still change several things with no line saying so: Emergency (four), Settings (three), Dinners, Obi on calls, School
   ("1 → 2 every week" for one inset day), Gifts (g23 1, 2; g20 3; g24 10; g15 last week; g21 3); Trip list's documents
   (Boarding passes, "GHIC cards × 4") vs Trips' (two passports, one GHIC) (g21 2); Family target 8 h vs 10 h (g07 7);
   Car's timer examples "until 15:30" at 17:15 (g24 1, A6 still); the fast 03:45 on a 20:00 plan (g10 4); "Platinum Card"
   vs "Platinum card", "Oakfield Council TAX", "Transfer TO Savings", refunds all "since today" (g04 11, g05 8, 11); the
   school named three ways (g01 8); quiet hours three ways in Notifications (g16 11).
9. **More than one gold thing** (med, rule; A15 rest): Needs you's opened mail row and groups (gold Start, Mail icon,
   "6" badge, initials, pager, Undo) (g01 1, g02 8); Bedside's gold clock, link and orb (g12 1); Today about five (g11 4);
   Health three or four gold buttons (g16 1); Voice notes' gold Close (`VoiceNotesPane.kt:173` uses accent) plus Make
   cards and Kept (g17 1); Calendar's today chip, now-line and Close (g09 5); the open Board's three + and drag outline
   (g08 6); Money's gold tab with the orb and a filled button (g04 6, g05 4, g06 2); Review's gold Save and Done
   reviewing (g07 2); Trip lists and School's sheets (g21 5); Ask search's See all with the gold tab (g19 6); Reading and
   People's + Add with gold Undo (g22 2); Family's lead-off + Add filled gold (g18 3); Settings by-hand's Topics and pill
   (g20 5); Obi on calls' Live switch gold while the others are white (g15 7).
10. **Empty states that look broken** (med, rule/real): Lists empty is a sentence over a lit Promises tab with nothing
    under it (g13 6); Vault empty a loose "No documents yet." with no card or add, and Vault off the page shape its
    siblings use (g25 1, 2); the empty Agenda a column of day headings (g09 7); Reading and People empty say it three
    times (g22 4); Fasting's THIS WEEK and HISTORY headings over help sentences (g10 3); Team quiet "All clear" over 0/0/0
    (g19 7); "None booked for Seville" over an empty Booked card, School's "None weekly yet" over an empty Every week
    card, Bins' "No one-offs" tile over a one-offs card (g21 7, g25 6); the email reader's ~650–1000 px body card for a
    two-line email (g02 2); Chase waits' ~70 px empty band (g03 5); cards ending in 70–90 px bands in Needs you (g01 5);
    Fun money "Not set" over an empty track (g06 7).
11. **Said twice or three times** (med/low, rule 2): Leaving now three times (g15 2); Commute's header over its rows and a
    made-up "About 1 h 20" (g15 3); Team's one waiting thing three times, "Open ›" vs "Review" (g19 4); Shared costs'
    £21.25/£42.50 in four sentences (g05 5); Lists' header over its tiles (g13 5); Leave's header (g26 4); Watch's linked
    card over its row (g12 5); Routines' LAST TIME sentence over its rows and the running card's name (g17 4, 5);
    Dinners' "12 to add" three times (g24 6); Review's "5 events not counted" twice, REFLECT label (g07 5); Notifications'
    "blocked" three ways (g16 6); a renewal's date three ways (g13 8); Life admin by-hand's skip as a loose sentence with
    no Undo, and again in its row (g22 1); Vault by-hand's added line repeating Expires (g25 4); Countdowns by-hand's added
    line over the new tile (g26 11); Kids' chores count three times and "Tidy room · done today" loose (g22 5); Gifts'
    "Gift sorted" and "✓ sorted" (g23 3); the scam toast's Undo twice (g01 10); "Personal" three times in the reader
    (g02 11); refused sheets repeating their hint (g24 4).
12. **Help written on the page** (med/low, rule 5; A12 rest): AI's "Until it answers again" block, eight paragraphs, open
    with no control to close it, and "many" vs "many-closed" showing the same chevron (g16 2, 3); Spam protection's ⓘ
    about 30 lines (g15 5); Obi on calls' tangled seven-line help (g15 8); Add a link's three-line help and mid-path URL
    break (g13 1, A5 still); Calendar's and Calendars' ⓘ paragraphs (g09 6); Bins' ⓘ 14 lines and "Tap here to use the
    council's dates" in a row (g25 7); Team's and Talk's ⓘ and sheets (g19 5); Working on's and News' ⓘ (g14 7);
    Protected's nine-line ⓘ, the trip list's typing hint, School's footer (g21 9); Review's sentences (g07 6); Habits',
    the Day list's and Goals' loose help lines (g08 7, g10 10); Leave's and Errands' empty sentences (g26 6); Countdowns'
    refused sheet (g26 1); Tomorrow's ⓘ and add sheet (g11 10); Watch's code sentence (g12 6); Recovery's eight-line ⓘ
    (g20 10); Booked sheet's sentence (g01 11).
13. **Weight and ink** (low/med, rule): every Lists row title bold (g13 4); Countdowns' event titles heavy (g26 2);
    statuses bold like actions ("Overdue 9 days", "next week", "Book soon", "Renew now") (g25 12, g26 9); tile labels in
    two inks on People, Life admin, Gifts, Leave, Family, Appointments (g22 3, g23 6, g26 5, g18 8); habit names bold on
    Goals, regular on Habits (g08 10); light pills with no edge in the mail reader, light Worth a look card and Tomorrow's
    peek with no edge (g02 3, g05 12, g11 13); Protected's near-black "Open tonight" pill (g21 13); Remove grey, not
    marked destructive, in Bins, Vault, Routines and Habits (g25 5, g17 14, g08 13); Setup's expired Outlook with a white
    dot (g20 8); Study's "Just show" and step pills dim like disabled (g17 11); Light Recovery's gold pill with a grey ring
    (g20 12).
14. **Loose lines outside cards** (med/low, rule 3): Review's Balance (g07 3); Needs you's "At work until 17:30 · 37
    held" (g01 4); Work mode's lower half, "Advanced ▾", uneven gaps (g15 4); open-Fold Today's red health line between
    dead bands (g11 2); Working on's "Number added…" lines and empty News (g14 6); Shop mode floating right (g13 7); Week
    ahead's summary (g11 11); Car's PARKING TIMER label and lone Stop timer (g24 8); the trip list's lone "›" and "Add
    who's going" (g21 6); Appointments by-hand's "Physio noted" (g25 10); Facts' status lines (g23 12); the reader's Done
    and "Open online ↗" (g13 2); About this phone (g20 4); Talk by-hand's "Turned off just now" (g19 10); the Bluetooth
    sheet's sentence (g24 12); Settings' Appearance children not indented, taller (g20 2).
15. **Small targets, alignment and odd controls** (low, real/unsure): pills about 32 dp tall across Mail, Needs you,
    Train queue, Bins, Vault, Tomorrow's Delete (unsure whether padded to 48; check in code) (g03 7, g01 13, g13 15, g25 5,
    g11 12); Chase waits' row indented ~37 px, Watch's "Link another watch" ~18 px, Car's parked sheet ~36 px, Needs you's
    "Call to book" ~20 px (g03 5, g12 10, g24 7, g01 12); Countdowns' ring with no readable scale (g26 3); refused sheets
    in two styles (orange/red, button order) across Leave, Countdowns, Bins, Vault (g26 1, g25 14); Dinners' pickers don't
    show days already planned (g24 2); the Calendar now-dot over Priya's card edge, "Ring the school" (about 16:50) drawn
    in the 17:00 slot (g09 9, 10); the Topics sheet's chosen rows a plain dot (g11 16); "‹ Clock" vs "‹ Back" on Bedside
    (g12 8); the lesson sheet's short Done pill (g10 6); the new-category sheet's Cancel/Create plus a separate Done (g05 6);
    Team's two 17:15 reminders in opposite orders (g19 2).

## B · For the whole-app layout review

Unchanged: the open Fold waits on #63 (this week's stretched single columns: Mail, News, Lists, Train queue, Working on,
Notifications, Health, AI, Talk, Team, What Navilife may do, Family, Activity, Your data, Recovery, Settings, About you,
Protected time, Trips, School, Trip list, Reading, People, Life admin, Kids, Gifts, Facts, Emergency, Dinners, Date
night, Car, Bins, Appointments, Vault, Leave, Errands, Voice notes, Obi's voice, Routines, Shutdown, Watch, Week ahead;
Review stretched full width; Goals in a narrow centred column; Work mode and Obi on calls at ~1370 px against Speaking
up's full bleed; Needs you's right column a lone "No FYI or tidied mail right now"; open-Fold empty Money one card over
a blank screen); Health and settings in the look on #58; the Mac on #59; the always-open add bars on #62; Habits on
Today on Meka's yes. Money's Spending and Plan two-column layouts look fine. Fix in A only what is a real fault inside
today's layout.

## C · Each reviewer's report

The reviewers' reports as they returned them. Shot names are under `docs/screens/fold/<area>/` on the `screens` branch
at f299cbc6.

### g01-needs-you (30 of 30)
1. More than one gold thing per screen is still the norm (med; rule). The filled gold Start or Go through sits with a gold Mail icon, a gold "6"/"1" count badge (the other badges are blue or red), gold avatar initials (L, GT, P), the gold pager dot and ›, and a gold Undo on the toast. Examples: cover-dark-mail, cover-light-mail, cover-dark-scams(-by-hand), groups-cover-dark*, cover-dark, cover-dark-by-hand, cover-dark-mail-by-hand.
2. The renewals fixture disagrees between shots (med; fixture). The groups peek says "Streamly, Music Plus · nothing added", but the renewals card lists Streamly and Safe Drive (NeedsYouGroupsScreensTest.kt:146 vs NeedsYouMailScreensTest.kt:153). Shots: groups-cover-dark vs cover-dark-mail-by-hand / cover-dark-mail-ai-info.
3. The booking box's lead ends "Nothing goes on until you tap", with no Add, while the renewals box says "...until you tap Add" (low/med; real). The wording comes from MailBooking.kt:493. Shot: cover-dark-mail-booking.
4. "At work until 17:30 · 37 held for later ›" is still a bold white loose line inside To decide, with a band under it (med; rule). Shots: groups-cover-dark, groups-cover-dark-fyi-open, groups-cover-dark-fyi-page-2.
5. Cards end in empty bands of about 70–90 px: under "No drafts", under the single scam row, under one mail row, and under "To a day…" (low/med; rule). Shots: cover-dark-mail, cover-dark-scams, cover-light-scams, cover-dark-one, cover-dark-by-hand, cover-dark-mail-ai-info.
6. The task title wraps so "Today" sits alone on its own line ("Task: Check the algorithm / Today"). Its ✓ icon is centred while the house icon above is top-aligned (med; real). Shots: decide-cover-dark, decide-cover-light (the inner shot reads "· Today" on one line).
7. Fixtures in sibling shots disagree (low; fixture). By-hand's toast reads "Done Call the garage about the brakes", but the "one" fixture is "Renew the parking permit", and by-hand's "1 to decide" is now the renewal. The cover's FYI is Casey/Robin under "Clear FYI", while the groups FYI 7 has Casey/Morgan under "Close all". Shots: cover-dark-by-hand vs cover-dark-one; cover-dark vs groups-cover-dark-fyi-page-2.
8. The school is named three ways: "Oakfield School" (mail), "Oakfield Primary" (school card) and "Oakfield school" (payment) (low; fixture). Shots: cover-dark-mail, cover-dark-school, decide-approvals-*.
9. Text is truncated with …: "Game testin…", "Are we still on for lunc…", "Counc…", "about 2 min each …", "Booked…", "Streamly, Music Plus · nothing added…" (low; real). Shots: groups-cover-dark, cover-dark, cover-dark-school, cover-light-school, decide-others-*.
10. The scam Trash toast is three lines and says Undo twice: "…kept there 30 days / Undo brings it back" next to the Undo button (low; rule). Shot: cover-dark-scams-trash.
11. Help sentences sit outside the ⓘ: the Booked sheet's "This notes the day you booked. Navilife books nothing and calls no one.", and the "No drafts" device box spelled out as four lines (low; rule). The Booked sheet also leaves "Tue 27" alone on a chip row, and its example "Sat 31 Oct 9:30" uses a different time format from the 09:30 chips. Shots: decide-others-booked-open, cover-dark-mail-ai-info.
12. "Call to book" and "Copy email" are indented about 20 px from the buttons above them (low; real). "Each approval needs your fingerprint" still sits inside the £12.50 card only, though it applies to both (low). Shots: decide-others-*, decide-approvals-*.
13. Many pills (‹ ›, To a day…, Not today, chips) measure about 32–34 dp tall (low; unsure). I could not tell from the shots whether the touch area is padded out to 48 dp.
14. The header action is "Clear FYI" in cover-dark and cover-light but "Close all" in every other shot; the chip row also sits 18 px higher there (low; unsure whether intended).
Last week: groups header leaving out scams and renewals (g01 4) fixed; "Decide 1" chip with no card (g01 7) fixed; two gold Approve/Add buttons and the gold moon (g01 3) fixed; about ten gold on the opened scam row partly fixed (scams-by-hand now uses red and neutral, but Start, badge and icon are still gold); "37 held" band (g01 5) still; Messages and dates fixtures (g01 8, 17) improved (dates now agree within October; Lee/Morgan still differ, see item 7); truncations (g01 15), school named three ways (g01 16) and fingerprint line (g01 19) still. A7 rest partly.
Layout review: the open Fold right column is still a lone "No FYI or tidied mail right now" card (decide-*-inner-dark, #63).

### g02-needs-you (26 of 26)
1. The mail-row-info shot reads as broken. The first row has no sender and no card ("example.com/a-link" over the phishing line "Log in to your account yourself, not from the email", then "Asks to meet · Needs a reply"). Riley's row is tagged "Business" but says "Personal · 09:41". "Sam picked Tue 13:00–14:00" sits on Riley's lunch-on-Friday email. The bottom of "you offered" is clipped. NeedsYouMailBoxScreensTest.kt:304 stacks every line on one row, and its date-less picked line differs from MeetingPick's "Tue 20 Oct, …" (high; fixture + real for the clip and the loose rows) — mail-row-info-cover-dark, mail-row-info-cover-light
2. The email reader's body card is about 650 px tall (about 1000 px in the reader shots without the confirm card) for a two-line email: a big empty box (med; real) — mail-reader-cover-dark, mail-reader-cover-light, mail-reader-cover-*-confirm
3. In Light, the Reply/Done/Task/More and Junk/Open in Gmail pills are white on the off-white page with no edge, so they are barely visible (med; rule) — mail-reader-cover-light(-confirm), mail-row-info-cover-light
4. Renewal counts disagree. The header says "2 renewals", but To decide has "1 renewal due from your lists" and the card below has "Renewals found in mail 2" (3 in all?). On the open Fold, "many" shows the lists renewal but its header "4 to decide" names no renewals, and inner-dark-mail says "2 renewals" with no renewals card in view (med; real/unsure) — groups-cover-light*, inner-dark-many, inner-light-many, inner-dark-mail
5. Messages fixtures still disagree. The cover shows Lee 14:40 / GT 13:26 / Priya 12:10 "Can you send the times…", while the open state shows GT 19:21 / Priya 19:08 "The school show is Fri 23 Oct". FYI is 7 (Casey, Morgan…) on the cover but 2 (Casey, Robin) on the inner screen (low/med; fixture) — groups-cover-light*, inner-dark, open-cover-*, open-inner-dark
6. Dates mix October and December: "was due Sun 18 Oct 17:15" and "Fri 23 Oct" against today's Dec fixtures. inner-dark-one says "yesterday" for the same overdue pattern (low; fixture) — inner-dark-many, inner-dark-task-open, inner-light-many, open-inner-dark
7. The open task shows two Done actions (gold "Done →" on the left, outlined Done in the detail on the right) plus Tomorrow twice. The detail's When/Remind me/Repeat labels are heavy even though they aren't actions, and "Start from template" is bare text (med; rule) — inner-dark-task-open
8. Several gold things are still on the opened mail row: the envelope icon, the count "6", Start, the pager dot and ›. That is down from about 10 last week. Tidied Select has gold "Put back 5" plus the gold pager. Gold Reply plus gold "GT"/"P" initials (med; rule) — mail-box-cover-*-open, tidied-select-cover-dark, open-cover-*
9. Lone items on their own line: "··· More" alone on line 2 of the opened mail row, "Task" alone on line 2 on the cover's Messages card, "2 pictures hidden to stop / tracking", "1 email tidied in the / last 30 days" (low/med; real) — mail-box-cover-*-open, open-cover-*, mail-reader-*, tidied-filters-cover-dark
10. All tidied mail rows are still loose with no cards. "Personal" repeats on every row. "8" is said three or four times (header, Showing "Promos · 8", "Trash all 8 promos", the confirm). The confirm is a four-line paragraph. "New candles in" looks cut (unsure) (med; rule) — tidied-*-cover-dark
11. "Personal" is said three times in the reader: EMAIL · PERSONAL, "Tue 10:42 · Personal", "Read from your Personal mail" (low; rule) — mail-reader-*
12. Bare-text controls: "2 more waiting" with no ›, "Clear this page" / "Trash 5" / "Put back 5" as plain text, likely under 48 dp (low/med; rule) — inner-dark-many, tidied-select-cover-dark
13. Help on the page: "Tap a person to see their messages / Swipe right for Done" is now a card but still help text, and FYI's "Tick each one once you've seen it" (low; rule) — open-cover-*, open-inner-dark, groups-cover-light-fyi-*
14. Truncations: "Game testin…", "Game testing g…", "Counc…", "No reply needed · Lee, Priya, Jo + 4 …". Lee's preview still sits on its own line, far below the name, on the inner screen (low; real) — groups-cover-light, open-cover-*, inner-dark
Last week: A7 header omitting scams/renewals fixed (renewal count now disagrees, see 4); "Nothing to decide" loose gold check fixed (now a card); A15 mail-row gold partly fixed (about 5 left); tidied Select gold partly fixed; Mail to answer's band under "1–5 of 6" fixed; Messages fixtures (A6) still there; Oct/Dec dates still there; All tidied mail loose rows / help (A11/A12) still there; "Tap a person…" partly fixed (in a card); task detail's outlined Done still there.
Layout review: the open Fold's stretched single-column Messages/Mail and the lone "No FYI or tidied mail right now" right column (#63); inner-dark uses section labels while its siblings use cards.

### g03-mail (14 of 14)
1. Open Fold tidy log runs its parts together with no "·": "3 newsletters → Navilife/Newsletters   1 receipt or order → Navilife/Receipts   8 notifications and promos archived" on one line, then "2 junk emails → Trash" alone on the next. The week-9 dot-dropping fix (DotListText with LoneWordGlue::partHeld, MailPane.kt:773) looks like it drops the dots mid-line as well as at line breaks (med; real) — inner-dark-many-below.
2. By-hand changes two things (Autopilot On→Off and Mark tidied mail as read On→Off), and the row says "Autopilot · Off" while the Personal card says "Autopilot, dry run · would tidy / 46 · 30 newsletters…". Off and dry run disagree, and "46" sits at the start of a line away from "would tidy" (med; real/fixture) — cover-dark-by-hand.
3. Outlook account jordan.work@example.com has the Label "Personal", but the ⓘ says Business is "the work mail". The rename from "Outlook" fixed the purpose but left a work address marked Personal (low/med; fixture) — cover-dark-many-below, cover-light-many-below, inner-dark-many-below.
4. The ⓘ sentence reads garbled: "An account's Label says what it is for: Personal, or Business, the work mail Protected time can hold till morning." (MailPage.kt:12) (low; real) — cover-dark-help.
5. The Chase waits card is out of line with the other rows: its title and subline are indented ~37 px further than every other row. In the "one" state it has no person rows, leaving a ~70 px empty band under "For everyone, before a chase" (low/med; rule) — cover-dark-one, cover-dark-one-below, cover-dark-help, cover-dark-by-hand, cover-dark-many, inner-dark-many.
6. Offline card's gold "Try again" repeats the Refresh pill right above it. Two refresh controls on a near-empty page, and Meeting prep (shown when empty) disappears offline (low; unsure) — cover-dark-offline.
7. Disconnect and Undo pills measure ~84 px tall on the cover, about 32 dp, under 48 dp unless the tap area is padded. In Light they are white on the light card with no edge (low; unsure) — cover-dark-many-below, cover-light-many-below.
8. "Mark an email read when / I open it" still wraps on the cover; the prep by-hand adds a 3-line sentence under Meeting prep ("Saved · who's coming, when you last met…") (low; rule) — cover-dark-many, cover-dark-prep-by-hand.
9. By-hand adds a sentence row under Mark tidied mail as read ("Tidied mail keeps its unread mark from Navilife's next check") that no sibling has (low; rule) — cover-dark-by-hand.
Checked fine: one gold thing per screen (Reconnect, Connect Gmail, Try again); tidy 3+1+8+2 = 14; Life audit 6 = "6 need you"; dark and light match.
Last week: g02 4 log wrap fixed on the cover (new run-together on the open Fold, #1); A7/g02 5 offline fixed (card + Try again); g02 7 Connect pills and "Still to connect" now inside a card, fixed; A7/g02 8 prep repeat fixed; A7/g02 9 Label "Outlook" fixed (see #3); g02 11 Chase waits now has ›, fixed; g02 13-like band now on Chase waits "one" (#5); g02 14 wrap still there; g02 2/3/6 not in this group's shots.
Layout review: open-Fold Mail is still one stretched column (full-width gold Connect Gmail on inner-dark-empty, Disconnect jammed at the edge) (#63).

### g04-money (30 of 30)
1. (high; real) The Plan forecast still doesn't fit Spending. "OUT / MONTH £390 · an average month" sits beside Spending's "£645 · £190 over usual by the 21st", which puts usual spend by the 21st at £455, more than the £390 average for a whole month. September's spend was also £400.84. The £390 feeds "LEFT OVER £2,110", "£880 spare", "£1,430" and "+£12,660 / +£25,320", which ignore the £6,000 owed and the £500 a month to the cards. The save plan and the card plan each count the whole £2,110 for themselves — money-plan-goals-cover, money-plan-clear-cover/-unfolded, money-plan-save-cover, cover-dark-many
2. (med; real) Empty Accounts: "Nothing imported yet … import it here" and "Import a statement or connect your banks" have no Import or Connect button on either card. Empty Spending does have one ("Go to Accounts") — cover-dark-empty-accounts vs cover-dark-empty
3. (med; fixture) The layout shots show a different day. They have Spent £216, Groceries £71.25 and Coffee £3.20 (Sat 3 Oct, "too early to compare"), while every other shot has £645, £211.75 and £16.85 by the 21st — money-layout-review-cover, -foot-cover, -spending-unfolded vs cover-dark-many
4. (med; real) The card sheet's set due day "Due on the 23rd" is grey, the same as the "e.g. £640" placeholders. Statement balance is empty although the card shows −£4,200. "Paid" is bare text in the header line — cover-dark-card-sheet-due, cover-dark-card-sheet
5. (med; fixture) Plan's cards show 24.9%/22.9% APR, "clear by…" dates and £4,200/£1,800 unsigned in white. Accounts and Bills show "Add its due day" and −£4,200 in orange, and the card sheet's APR field is empty. Only Plan's fixture types the statements (MoneyShotMonth.kt:183) — money-plan-clear-cover vs cover-dark-bills, cover-dark-card-sheet
6. (med; rule) More than one gold thing: the selected tab is gold-tinted on every screen and sits beside a filled gold "Make it a goal" or "Done". The Obi mic shot has a gold mic, gold Done, gold dot and gold question bubble. The Reconnect card is all orange with a gold "Open Lunch Flow ›" link — money-plan-save-cover, cover-dark-ask-obi-mic, cover-dark-ask-obi-answer, cover-dark-accounts-reconnect
7. (low/med; real) The goals' order and colours swap between sibling shots. Christmas is first and pink in money-plan-clear-unfolded; Holiday 2027 is first and pink in money-plan-goals-cover/-unfolded and money-plan-goal-sheet-cover
8. (low; rule) Help written as sentences:
   - The goal sheet says "follows Savings" three ways and adds a paragraph (money-plan-goal-sheet-cover).
   - The Review ⓘ opens with a headline that has no subject: "After Bills, Groceries (£120.50) and Transport (£38.50)." (money-layout-review-info-cover).
   - The card sheet's footer and the Obi intro bubble are paragraphs (cover-dark-card-sheet*, cover-dark-ask-obi).
9. (low; real) Early wraps:
   - "Statement / to Tue 20 Oct" (cover-dark-accounts, -layout, -reconnect; one line on -total)
   - "owed on cards / £6,000 · outside £42,000" (cover-dark-accounts)
   - "24.9% APR · clear / by Sep 2027" and "Dec 2027 / 14 mo" (money-plan-clear-cover)
   - "Not for me" alone on a third line (money-plan-save-cover)
   - "Type the day of the month / the payment is due" (cover-dark-card-sheet)
10. (low; real) The Obi answer's fourth Try chip is cut under the privacy footer (cover-dark-ask-obi-answer). "Listening · on this phone, no signal" reads like a network error (unsure; cover-dark-ask-obi-mic).
11. (low; fixture) Invented-data slips:
   - "Oakfield Council TAX" and "Transfer TO Savings" (money-layout-foot-cover, cover-dark-bills)
   - Every refund "Waiting · since today" (cover-dark-bills-layout)
   - Costa £3.40 here vs £3.20 in the layout shots (cover-dark-new-category-made)
   - "Other" is both a category chip and the label for payments with no category (cover-dark-all-categories)
12. (low; unsure) The Reconnect shot says "2 accounts have no balance yet" and its header shows "↻ Mon 12 Oct", while its siblings say 1 account and Wed 21 Oct. The extra "Oakbank current" row may explain it — cover-dark-accounts-reconnect
Last week — Fixed:
   - £36,800 now reads "3 accounts and 1 thing outside".
   - The "line starts in November" text no longer promises a line that isn't there.
   - Fuel reads "£58 new" on both Plan and Spending.
   - The Try chip is £1,050, the same as Plan.
   - The goal sheet matches Goals (Holiday £800 = Savings £800).
   - The Obi privacy line is no longer cut.
   - Card balances use the same sign and colour on Accounts and Bills.
   - Empty Spending is now a card with a button.
   - The Needs ring is no longer gold.
   - Plan's October £645 now matches Spending (£583 gone).
Last week — Still there: the £390 forecast; each plan spending the whole £2,110; "Council TAX"; refunds "since today"; layout shots on another day; set values grey like placeholders; help sentences; wraps.
Last week — Not in this set: the what-if chip, side hustle, the net-worth sheet, Paying abroad, the light payment sheet.
Layout review: open-Fold Spending and Plan are two columns and look fine. The cover's cut "Tradin" tab is just the scrolling tab row peeking.

### g05-money (30 of 30)
1. Groceries "£72 over" on the more-coffee Plan shots but "£92 over" everywhere else (Plan, Spending, light). Adding coffees shouldn't move Groceries. Same shots: "£1,050 a month still leaves about £1,060 spare" with no Christmas taken off, against "£880 spare … after £180 a month for Christmas" on columns-plan (high; fixture) — cover-dark-plan-more-coffee, inner-dark-plan-more-coffee vs cover-dark-plan, inner-dark-columns-plan, cover-light-many
2. Side hustle still books personal spending as business costs. The whole Current account is marked side hustle, so "Loss £1,285.50 · 33 costs" is Groceries £431.35, Bills £426, Transport… The rows now add up and salary is no longer income (med; real if unguarded) — cover-dark-side-hustle-sheet, -info
3. Edit-category sheet: a "MONTHLY CAP" heading with nothing under it, sitting right on Cancel/Save. The cap field shows only on the delete shot (med; real) — cover-dark-own-category-look vs cover-dark-own-category-delete
4. More than one gold thing on every Money screen: gold tab + gold Obi orb, plus one of Done/Create/Save, "Make it a goal" with a second orb, "Sort them ›", the gold bills bar, or the gold user bubble in Ask Obi (med; rule) — all Money shots, e.g. inner-dark-columns-plan, inner-dark-bills-layout, inner-dark-ask-obi, cover-dark-spending-sort
5. Shared costs says one number in sentences 3–4 times: "You owe £21.25", "partner paid £42.50 · 1 payment", "£21.25 each", then "October so far · £42.50 shared · £0 by you, £42.50 by your partner" (med; rule) — cover-dark-shared-costs-sheet, -info
6. New-category sheet has Cancel/Create with a separate full-width Done under it: two ways to finish, and it's unclear whether Done saves (low-med; real) — cover-dark-new-category
7. Lone words: "no / profit" and a lone "40%" chip on its own row (side hustle); "goes to / Other." (delete) (low; rule) — cover-dark-side-hustle-sheet, cover-dark-own-category-delete
8. Raw bank strings: "NON Sterling / Transaction" (wrapped), "Mercado Central EUR", "Oakfield Council TAX". "Platinum Card" in payment rows vs "Platinum card" on Accounts/Bills (low; fixture) — cover-dark-spending-sort, inner-dark-bills-layout, inner-dark-columns-bills
9. "£190 over usual by the 21st" doesn't add up to the rows shown (Groceries £92 + Fuel £58 = £150; Transport "as usual") (low; unsure) — cover-light-many, inner-dark-columns-spending, inner-light-many
10. Outside-these-accounts field's placeholder "Car £8,500 · Car loan £3,200 · Savings elsewhere £12,000" reads like entered values. "Pension · You have · typed today" is awkward (low; unsure) — cover-dark-worth-other-sheet
11. Refunds: all three "Waiting · since today" (low; fixture) — inner-dark-bills-layout
12. Light: the Worth a look and "3 payments without a category" cards have fill but no edge, while the cards beside them have edges (low; rule) — cover-light-many, inner-light-many
13. Cover tab row cuts "Tradin" with Accounts off-screen. Still there; no hint it scrolls (low) — cover-dark-one, cover-dark-plan, cover-light-many
Last week: fixed: what-if chip, Fuel "£58 new this month" not "over", Tesco marked Shared keeps Groceries, card balances −£4,200 orange on both Accounts and Bills, "£36,800 across 3 accounts and 1 thing outside", Obi privacy line clear of Done, open-Fold empty state now a card with Go to Accounts, layout shots on the same 20/21 Oct month, columns-plan takes off Christmas. Partly: plans vs £2,110 (more-coffee still £1,060), side hustle (sums right, personal costs still counted), "line shows here from November" still a sentence with no line, OUT/MONTH £390 still feeds +£12,660/+£25,320. Still: Oakfield Council TAX, gold (A15), "Platinum Card", "Tradin". Plan's £645 vs £583 line not in these shots; Spending reads £645 everywhere.
Layout review: open-Fold empty Money is one card over a blank screen; columns-bills' right column is empty under one bill card; the Accounts right column is short.

### g06-money (10 of 10)
1. Plans still each spend the left-over on their own (med; real): Save each month says "£1,050 a month still leaves about £880 spare … after £180 a month for Christmas" (2,110−1,050−180) and ignores the cards' £500. The cards plan says "leaving about £1,430 after £180 … for Christmas" and ignores the £1,050 saving. Together they come to £1,730 of £2,110, so the real spare is about £380, not £880 or £1,430. The forecast still uses £390 out while "October so far: £645 out by the 21st" sits under it — plan-forecast-tiles-unfolded, plan-forecast-six-cover, plan-forecast-tiles-cover, plan-abroad-tiles-unfolded.
2. More than one brass thing per screen (med; rule): filled gold "Make it a goal" + gold dot on the Obi tip + brass-filled "12 months" chip (forecast-tiles-unfolded). Brass "£60" chip + brass "12 months" + gold dot (challenges-by-hand-unfolded). Gold "Add goal" + brass "12 months" showing through the scrim (add-goal-cover).
3. No-spend dots still read as ticked while the count is "0 this week" (med; real): M and T are filled in a near-black (the `d.spent` fill, MoneyPlanMoreBlocks.kt:286) that looks like "selected", and nothing explains it. Same as last week's g04 11 — plan-challenges-by-hand-cover, plan-challenges-by-hand-unfolded.
4. Fun money "£56.60 / of £60" with the bar about 95% full (med; unsure): the code means "what's left", but a nearly full bar reads as "nearly spent". Nothing on the tile says "left", and the shot shows no spend that would explain £3.40 out — plan-challenges-by-hand-cover, plan-challenges-by-hand-unfolded.
5. Early wraps on the cover, still there (low; real): "Cap a category / for the month", "Add a £ / goal" (£ split from goal), "Pick a week's / fun money" — plan-abroad-tiles-cover, plan-challenges-by-hand-cover, plan-goals-empty-cover, plan-add-goal-cover.
6. No-spend dots wrap 5+2 on the open Fold, though the code says "two even rows" (MoneyPlanMoreBlocks.kt:278). The cover does 4+3 (low; real) — plan-abroad-tiles-unfolded, plan-challenges-*-unfolded.
7. Fun money "Not set" still shows an empty progress track under the text, so the empty state looks broken (low; rule) — plan-abroad-tiles-cover, plan-challenges-tiles-unfolded.
8. The Save each month chart has no month labels or value tag, unlike the forecast chart beside it (low; rule) — plan-forecast-tiles-unfolded.
9. With "6 months" chosen, the "LEFT BY OCT 2027 +£25,320" tile is still shown, past the end of the chart (low; unsure) — plan-forecast-six-cover.
10. Sibling shots in different states: abroad-tiles-cover has the payments open ("Hide payments"), abroad-tiles-unfolded has them closed ("See the payments behind it") (low; fixture) — plan-abroad-tiles-*.
11. "Platinum Card" (Paying abroad) vs "Platinum card" (Clear my cards, Obi tip), still (low; fixture) — plan-abroad-tiles-*, plan-forecast-tiles-unfolded.
12. Cover £40/£60/£80 chips are about 97 px (~37 dp) wide and the day dots 24 dp; if the dots can't be tapped that's fine (low; unsure) — plan-abroad-tiles-cover.
Checked and adding up: fees £0.60+£1.20=£1.80 = 3% of £60; 2,500−390=2,110; ×6=12,660; ×12=25,320; £6,300=6×£1,050; Christmas 240+2×180=600; Groceries 211.75−120≈£92 with 10 days left on the 21st; debt-free Dec 2027 = 14 months from Oct.
Last week: £645 vs £583 fixed (all £645); goal sheet vs "No money goals yet" fixed, and its gold is down to one button plus the chip; plans spending the whole £2,110 partly fixed (Christmas now taken off, the cards' £500 and the saving not); £390 out vs £645 still there; no-spend dots vs 0 (g04 11) still there; "Cap a category"/"Add a £ / goal" wraps (A5) still there; Platinum Card/card still there; abroad payments missing from latest payments can't be checked (no Spending shots in this group).
Layout review: the open-Fold Plan is two columns and nothing in it looks stretched; nothing to add for #63.

### g07-review (31 of 31)
1. (med; real) Empty week shows Work "40 h 30 of your 40 h 30 · Within your hours so far" with a full bar, beside 0 tasks, 0 lists and "0 of 3 targets met". The empty week reads as a full work week — cover-dark-empty-balance
2. (med; rule) Two filled gold buttons on one page: the Reflect card's gold "Save" and the full-width gold "Done reviewing" (the empty page also ends in a gold bar) — cover-dark-many-journal, cover-dark-many-reflect-form, cover-dark-many-north, inner-dark-many-journal, cover-dark-empty
3. (med; rule) Balance is still loose on the page: the area rows, "Counted from your calendar…", "Targets ›", "Counted as you chose · Choir · Self  Forget" and the "Choir counts as self… Undo" line sit outside cards, while every other section now has one — all *-balance*, cover-dark-many-targets, cover-dark-many-journal-open
4. (low-med; real) "What went well? / Shipped the relea…" is cut with "…" while half the row is empty — cover-dark-many-journal-open
5. (low-med; rule) The same thing said twice: "5 events not counted · no clear area" directly over "Not counted yet · tap one to say where it goes"; "Fasts 2 · 2 reached the goal"; empty WINS "…kept for your reviews." over "+ Add a win · …kept for your reviews"; REFLECT label over "Reflect on your week/that week" — *-balance-foot, cover-dark-many-balance, cover-dark-empty, all reflect shots
6. (low-med; rule) Help still written as sentences on the page: "Two minutes: what went well, what to drop…", "An estimate: 2 min a change, 3 min a call, 30 s an email", "Not counted yet: prevented misses…", "Counted from your calendar…" — *-reflect*, *-north
7. (low; fixture) Family target is 8 h in the empty week but 10 h in "one"/"many" and on Targets ("10 h a week") — cover-dark-empty-balance vs cover-dark-one-balance, cover-dark-many-targets
8. (low; unsure) Habit counts are hard to square: this week "27 of 56" ticks (8×7) but "0 of 8 habits met"; last week "8 of 32" ticks (32 isn't 8×7) but "2 of 8 habits met" — cover-dark-many, cover-dark-many-reflect-form, cover-dark-one, cover-dark-one-reflect
9. (low; unsure) "2 needed a decision" vs "3 of 4 requests approved" in North star. Also "0/1/2 of 3 targets met" while 4 areas are shown, and nothing says Work is not a target — cover-dark-many-north, inner-dark-many-north, *-balance
10. (low; real) The Reflect card's chevron is "›" when closed (looks like it goes to another page) and "˅" when open. "Your reflections · 3 weeks" shows a tiny "˄"-like glyph where its siblings show "›" — inner-dark-many-reflect, cover-dark-many-reflect-form, cover-dark-many-journal-open
11. (low; real) The toast "“Choir” counts as self from now on · on / both devices" wraps to two lines and writes the area in lowercase ("self"), with a loose Undo — cover-dark-many-targets
12. (low; rule) The "one" week's three tiles leave an empty fourth slot. On the saved reflection, "Edit" is small bare text — cover-*-one, inner-dark-one*, cover-dark-one-reflect, cover-light-one-reflect
13. (low; real) Light mode mixes card fills: win cards and the Reflect card are white while the tiles, Add a win and inner rows are greige (edges are visible ✓) — cover-light-one, cover-light-one-reflect
Checks right: Time returned 17 min = 4×2 + 2×3 + 6×0.5; interruptions 2 + 5 = 7; Work 39 h 30 + 45 min = 40 h 15; "14 more" (this week) and "2 fewer" (last week) agree with 15 vs 1 done; Self 6 h 30 = 4 h 30 + Choir 2 h after the reassign; still open 5 shown + 2 more = 7. I checked "and N more" under Balance first because the listed items already add up to the total. It is not a bug: those extra rows are step or page habits that add no time (Balance.kt:228).
Last week: Still open, Ahead and North star are now in cards, so g05 9 / g06 5 is partly fixed (Balance still loose); Balance's help paragraph is down to one line (A12, partly); "40 %" now sits under its Run 5k bar (fixed). Still there: empty Work 40 h 30 (g05 11), Family 8 h vs 10 h (g05 12), "2 needed a decision" (g05 13), REFLECT label repeat (g05 14 / g06 12), the empty tile slot (g06 13) and the tiny "˄" (g05 9). Not visible in my shots: the review ⓘ (g05 7) and Review's habits vs Habits' (g06 11).
Layout review: the open Fold stretches Review to full width (the stat tiles, Balance bars and win rows run about 1900 px wide) (#63).

### g08-goals-habits-day-list (34 of 34)
1. (high; real) Goals and Habits describe the same habits in opposite ways. Goals says Floss, Read 20 pages and Walk 20 minutes are "Behind · 0 of 7 this week", No cake has "No slips in 7 days" and No biscuits "1 slip in the last 7 days". Habits says all five are "start today". Read 20 pages and No biscuits also show a red past-day dot on a habit that starts today. The two lines come from separate formatters (Goals.kt:484 vs HabitBoard.kt:239). — goals/cover-dark-many, inner-*-many vs habits/cover-dark-full, cover-light-full, cover-dark-showing-night, inner-dark-full
2. (high; real) The open Board's Wed column shows 1 task, then "↓ 3 more", with about 350 px of empty column below it. Complete feedbacks (the task the sheet edits) and the dragged Call the school can't be seen on the board. — day-list/board-open-*-dark/light, -drag, -sheet
3. (med; real) The open Board still leaves out "On the calendar": the folded views show Wed "Book fair week all day" and Fri "Inset day all day", but the open Wed and Fri columns don't. Thu has no Parents' evening anywhere. — board-open-dark, board-open-light vs board-folded-*, board-folded-*-friday
4. (med; real) The "Earlier: … Swimming lesson 18:30–19:15" line still sits above the 12:00 task, on all Wednesday views. — fold-*, board-folded-dark/light, board-open-*
5. (med; real) The moved toast covers the Book the MOT row, leaving a sliver of it just above the toast. Nothing pads the list for the toast. — day-list/fold-dark-moved
6. (med; rule) Too much gold. Open Board: three gold + buttons, plus the gold drop outline and day chip while dragging. Board "two": two + buttons, the Undo and the gold W21. Folded Friday: the gold W21 plus the + button. — board-open-*, board-open-*-two, board-folded-*-friday
7. (med; rule) Help is written as sentences: Habits' "Tap the circle: done, then missed, then clear · …", the sheet's "Only what's shown changes…", the Day list's three-line typing hints and "Tap a task…/Hold its ≡…", Goals' "Navilife counts the habits you add here." and the loose "Add Gym" line outside a card. — habits/cover-dark-showing-night, -showing-sheet; fold-*; board-folded-*; goals/*-empty, *-one
8. (med; unsure) The day-strip bars on Habits are all the same length, but Wed is 3/8 and earlier days had Brush teeth and No shop coffee done (7-day streaks). — habits/*-full, -open
9. (low; real) Goals has two links to the same page, "Open Habits ›" and "See all 8 habits ›". The HABITS header-to-card gap is ~80–100 px, against ~45 px under FASTING. — goals/cover-*-many, *-empty
10. (low; rule) Habit names are bold on Goals and regular on Habits. The summary line is white on Goals "many" and grey on "one". — goals/*-many, *-one vs habits/*-full
11. (low; fixture) Read 20 pages is "0 of 7 this week" on many but "4 left · 5 days to go" with 4 dots on one. — goals/*-one vs *-many
12. (low) Early wraps: "Complete / feedbacks", "Call the school / about Friday" with room to spare, and "Journey home / 17:30–18:50", which splits the name from its time. — fold-*, board-folded-*-friday, board-open-*
13. (low) Light sheets barely dim the page, and Done and Close sit side by side. The Habits "Remove habit" button isn't marked as destructive. "Close" at top left of Today is bare text. Gym before work is still tagged Work. — fold-light-sheet, board-open-light-sheet, habits/cover-dark-open, fold-*, board-open-*
14. (low; rule) Board "two" is empty with bare "Nothing planned yet." text over a ~600 px blank band. — board-open-*-two
Last week: g06 1 fixed (Goals now counts the 3 done; contradiction moved to item 1); g06 2 still (red dot means both "marked missed" and "slip"); g06 7 fixed ("‹ Goals"); g06 8 partly (+ New list is now a card, but its help line is loose); g06 10 still; g07 2 partly (Priya now shown; Earlier line still above 12:00; open Board now cuts to "3 more"); g07 3 partly (fixed folded, still open); g07 5 fixed (toast names the right row, "about 19:45, before …"); g07 7 fixed (no 22:00 slice); g07 10/11/14/16 still; A15 Day list gold still.
Layout review: Goals' narrow centred column on the open Fold; Habits' stretched list; the always-open add bars (#62).

### g09-calendar-calendars (28 of 28)
1. The cover Week grid cuts almost every title: "Book fair we…", "Gym before …", "Quarterly …", "Pay the wind…", "Call with P…", "Swimming…", "Ring the sch…", "Parents' eve…", "Dinner with …". The open Fold cuts "Quarterly planning wit…", "Pay the window cl…", "Parents' evening at Oak…", "Swimming less…" (med; real) — week-cover-dark-many, week-cover-dark-info, week-inner-dark-many, week-inner-light-many, week-by-hand
2. "one" shots disagree: Calendar says "1 event in the next 30 days" with no key, while Calendars says "2 events in the next 30 days, across its 2 calendars" (med; fixture) — calendar/cover-dark-one, calendar/inner-dark-one vs calendars/cover-dark-one, cover-light-one, cover-dark-one-info
3. "by-hand" shots disagree: Calendars by-hand has a renamed "School run · was Kids" and 2 events, while Calendar by-hand still keys "Kids" and says "11 events". The by-hand strip also has Thu 2 dots / Fri 3 where many has Thu 3 / Fri 1 (med; fixture) — calendars/inner-dark-by-hand vs calendar/cover-dark-by-hand, week-by-hand
4. The help says "An amber dot clashes…", but the Agenda never draws an amber dot. Priya and the swim keep their calendar-colour dots and only the text is amber, so the help reads wrong on the Agenda (med; real) — cover-dark-info, cover-dark-many, inner-dark-many
5. More than one gold thing: gold today chip/number + gold now-line and dot + gold Close (Week and Agenda); on Empty, the gold Connect button + gold "21" (med; rule) — week-cover-dark-many, week-inner-*-many, cover-dark-many, cover-dark-empty, week-cover-dark-empty
6. The help is still paragraphs, with early line breaks on the cover ("Board your tasks / by day", "tasks have / a grey edge."). Calendars' ⓘ opens a two-paragraph inline card (med; rule) — cover-dark-info, week-cover-dark-info, week-inner-light-info, calendars/cover-dark-one-info
7. The empty Agenda is a column of day headings with nothing under them ("Today", "Tomorrow", "Fri 23 Oct"… only work and commute lines). Only the weekend says "Nothing planned" (med; real) — calendar/cover-dark-empty, inner-dark-empty
8. Calendars' ⓘ card is still open behind the Connect a calendar sheet (low; real) — calendars/cover-dark-connect-by-hand
9. The gold now-dot sits on Call with Priya's left edge and overlaps the card border (low; real) — week-cover-dark-many, week-inner-dark-many, week-inner-light-many, week-by-hand
10. "Ring the school" is labelled "about 16:50" but drawn in the 17:00 slot (low; real) — week-inner-dark-many, week-inner-light-many
11. Sync times come in two formats and two cases: "synced 17:11" vs "Synced Tue 20 Oct 17:15" on the cover, lower-case "synced Tue 20 Oct" on the open Fold (low) — calendars/cover-dark-many, cover-light-many, inner-dark-many
12. "Personal" is three things at once: the account, a calendar, and the "Google · Personal" sub-line under Kids (low; fixture) — calendars/*-one, *-many
13. Priya's line wraps on the cover to "Clashes with work / and the commute / Home about 18:50", which repeats the header's "home about 18:50" (low) — calendar/cover-dark-many, cover-light-many, cover-dark-by-hand
14. week-cover-dark-empty-connect and calendars/cover-dark-empty are the same screen; only the top inset differs (about 18 px lower) (low; unsure) — both shots
Last week: Calendar empty now has Connect (g07 9) fixed. School call out of the all-day row (g07 1) fixed: now 17:00 on Thu. Help vs legend wording (A, g07 4) fixed: both say "work or the commute" now, but the amber-dot wording is still off (4). Board misses Parents' evening/Inset (g07 3) not re-checkable (no Board shot). Book fair week drawn on Wed only (g07 6) still there. "Quarterly planning…" ellipsis on Agenda (g07 8) fixed: it wraps to 3 lines now. Gold things (g07 10, g08 6) still there. Help paragraphs (g07 11, g08 5) still there. Calendars "9 events" = Calendar 9 holds. Outlook expired but On (g08 7) unsure: the Outlook row is cut off at the bottom of every shot. Sync formats (g08 13) still there. "Personal" twice (g08 14) still there. ⓘ behind Connect sheet (g08 15) still there.
Layout review: the open-Fold Agenda and Calendars are stretched single columns (#63). The inner empty Calendars has wide empty cards (#63).

### g10-study-fasting (27 of 27)
1. Study still books lessons longer than the session (high; real): "Each session 45 min" yet Next 7 days puts "Welcome and setup + 2 more · Today 07:45" in one slot. That is the whole Foundations module, about 2 h (6½ h total − 4½ h left). It also puts "Pivot tables · Thu 07:45 · 1 h" in a 45-min slot. The new "3 lessons run past 45 min" line names the problem but the plan still books them. The old "2 h" label is gone, so the overrun is now hidden — cover-dark-plan, cover-light-plan, cover-dark-help
2. "On track for Wed 18 Nov" in green sits right above the list of lessons that don't fit their sessions (#1). Nothing on screen says how "on track" is worked out when 3 lessons overflow (med; real, unsure) — cover-dark-plan, cover-light-plan, cover-dark-help
3. Fasting empty/one states: "THIS WEEK / Each day you fast this week fills a ring here." and "HISTORY / Every fast you finish is kept here." are still bare help sentences under headings, with no card. The empty state also drops the week's rings, which the one state shows (med; rule) — cover-dark-empty-below, cover-dark-one-below, inner-dark-one-below
4. Fast fixture still "Started Wed 03:45 · Goal Wed 19:45" on a 16:8 plan whose page says "Next fast from 20:00 · eating 12:00–20:00" (low; fixture) — cover-dark-many, cover-light-many, inner-dark-many, inner-light-many
5. "Planned 'Pivot tables' for tomorrow" is now a pill, but the plan card above still says "Pick a finish date to start" with "When you can study: None yet". The header's Next line doesn't mention tomorrow either (low; real) — cover-dark-lesson-planned
6. Lesson sheet: the Done pill is visibly shorter than Mark done and Delete in the same row (low; real) — cover-dark-lesson-sheet
7. Still four ways to add lessons on one page (+ Add lesson, + Add module, paste box, + From a screenshot), plus a help sentence below them. From-screenshot adds a 2-line instruction sentence (low/med; rule) — cover-dark-add-lessons, cover-dark-from-screenshot
8. Wraps: "Nudge me 10 minutes / before" leaves one word on the second line. "Welcome and setup / + 2 more" leaves "+ 2 more" on its own line. "When you / can study" still wraps once a value is set. "Next: ketones rising / in 2 h 30" also splits (low; real) — cover-dark-this-week, cover-dark-plan, cover-light-plan, cover-dark-help, cover-dark-many
9. Header "Next: Pivot tables / Module 2: Core skills" is bold, but it's information, not something you act on. The Next 7 days "On" controls are outlined pills, not switches (low; rule, unsure) — cover-dark-course, cover-light-course, cover-dark-this-week, inner-dark-course
10. Goals page (shown under the Study import card): the loose line "Navilife counts the habits you add here.", and "Add Gym" plus its sentence, sit outside any card. The gap from the HABITS heading to its card is about 110 px against about 45 px under FASTING (low; rule) — cover-dark-import, cover-dark-import-unread, cover-light-import
11. The open ⓘ repeats the plan's numbers as a sentence ("give 4 sessions a week; you need 2") right above "2 sessions a week" (low; rule) — cover-dark-help
Checked and fine: 38% = 3/8. Fasting ring 13:30/16 h ≈ 84% matches the knob. History: 9 h 30 is "6½ h short" (16 − 9½), "2 of 2 on goal · 2-day streak" matches the rows, and dates line up as Wed 21 Oct. Light cards have edges. One gold thing per screen throughout.
Last week: A3 Study plan partly fixed. "Pick a finish date" next to sessions is fixed ("Pick a date to see if it fits"), and so are the "Evening · 1 h" labels, but lessons still overrun the sessions. A14 back link fixed ("‹ Goals"). A14 Delete is now red (fixed). A11 "Planned…" partly fixed (now a pill). A15 Study ring plus Start fixed (ring is now white). A12 Fasting empty headings still there. A4 fast 03:45 fixture still there. A5 "When you / can study" still wraps when set. g08 9 four ways to add still there.
Layout review: inner-dark-course and the inner fasting shots are a single stretched column (#63).

### g11-today-brief-tomorrow-week-ahead (33 of 33)
1. Open-Fold Today scrolled: the tasks card's top is sliced flat under the pinned habit chips (no heading, square corners), and a faded ghost line ("Navilife health…") shows above Set up in the right column (med; real) — today/inner-dark-many-end.
2. Open-Fold Today: "Navilife health · 4 things need a look" is a loose red sentence outside any card, below a ~150 px dead band under the schedule, in every inner shot (med; rule/real) — today/inner-dark-empty, inner-dark-fasting, inner-dark-one, inner-dark-fasting-end.
3. Set up card truncated with "…": "12 steps left · About you, Call assistant, Call / screening…" (lone "screening…" line) (med; real) — today/inner-dark-empty, inner-dark-fasting, inner-dark-many-end.
4. Today still has 4–5 gold things: clock ring, filled Done, "Plan today's tasks · Day list ›", the gold mic, the gold now-line/17:15, plus "Open Setup", the "1 done today" check and the "You're clear" ring (med; rule) — today/cover-dark-fasting, cover-dark-many, inner-dark-empty, inner-light-many.
5. Water bill is "RENEWAL · renews tomorrow" on Today but "Bill due · Water bill £32.50" on Tomorrow and Week ahead (low; fixture) — today/cover-dark-many-end, inner-dark-fasting-end vs tomorrow/fold-dark.
6. Tomorrow's 18:00 Parents' evening is fine, but the empty and added fixtures ("Nothing planned for tomorrow yet", "1 task" MOT at 14:00) disagree with Today's "Plan tomorrow · 1 event · 2 tasks · 1 bill due · First 07:00 Gym" on the same Wed 21 Oct; MOT 14:00 sits inside Work 09:00–15:30, nothing marks it (low; fixture/real) — tomorrow/cover-dark-empty, cover-dark-added, cover-dark-add.
7. "Parents' evening / at Oakfield School" wraps with room to spare; "Ring the school / about the trip" wraps early beside Move (low; real) — tomorrow/fold-dark, fold-dark-moved, fold-light, fold-light-moved.
8. Today wraps: "Only the commute home left / today" (lone word) (low; real) — today/cover-dark-empty.
9. Wording differs between screens: "Clashes with work and the commute" then a separate "Home about 18:50" line on Today vs "· home about 18:50" (lowercase) on open Week ahead (low; real) — today/cover-dark-schedule vs week-ahead/inner-dark-many.
10. Help as paragraphs: Tomorrow's ⓘ card has two paragraphs (7 lines); the Add sheet has a 2-line sentence under the field (low; rule) — tomorrow/cover-dark-help, cover-dark-add.
11. Week ahead's summary "3 office days · Alex and Sam off Fri / 10 events · 1 due" sits loose outside a card, no ⓘ (low; rule) — week-ahead/cover-dark-many, cover-light-many, inner-dark-many.
12. The task editor's Delete pill ~32 dp tall, "Start from template" bare small text (low; real) — tomorrow/fold-dark-edit, fold-light-edit.
13. Light peek card has no visible edge (fill only, ~1.05:1 on the page); the peek is still a sentence ("1 event, 2 tasks and 1 bill due, first 07:00 Gym"), a lone card on a blank screen (low; rule) — tomorrow/fold-light-peek, fold-dark-peek.
14. NEXT tile reads "Now / Call with Priya" (a "Next" that is "Now") (low; unsure) — today/cover-dark-many, inner-dark-schedule.
15. "ALSO TODAY" heading right above the capture bar with nothing visible under it, when the open Fold's empty shot has no Also today at all (low; unsure, may just be scrolled) — today/cover-dark-empty.
16. Topics sheet: chosen rows are a plain white dot with no ring, so chosen vs not reads weakly (low; real) — brief/cover-dark-topics.
Last week: fixed: open-Fold schedule card top cut, all-day and "2 earlier" now show (g09 2); Tomorrow's "Starts at 14:00 · Book the MOT" top card gone (A2/g10 1); Week ahead clashes now marked (A4/g10 2); Tomorrow down to one gold thing (g10 6); editor's repeated time and Gym twice gone (g10 8, 16); Topics sheet has Done (g09 9); light cards have edges. Partly fixed: Today's gold ~9→~5 (g09 4); the ghost health line no longer overlaps Set up but floats loose with dead bands (g09 1); the help card gap is better but still 2 paragraphs (g10 7). Still there: "Parents' evening / at Oakfield School" (g10 3), Water bill as RENEWAL (g09 13), fast started 03:45 (g09 3, now ends 19:45 before 20:00 dinner), MOT 14:00 inside work unmarked, Week ahead loose lines (g10 9), peek sentence (g10 14).
Layout review: the open-Fold Today left column's ~300 px empty band under "Plan today's tasks" (inner-dark-schedule, inner-dark-many-end) and Week ahead stretched full width (week-ahead/inner-dark-many) are left for #63; habit chips on Today are out of scope.

### g12-shutdown-bedside-watch (29 of 29)
1. (med; rule) Bedside has three gold things in the evening and morning: the all-gold clock (ring and hands), a gold "See tomorrow ›" / "Open the brief ›" link, and the glowing gold orb. The day and empty states still have two (clock and orb) — stand-dark-evening, stand-dark-morning, stand-light-evening, stand-dark-day, stand-light-day, stand-dark-empty.
2. (med; real) Shutdown shows tomorrow's tasks ("Gym before work", "Ring the school about the trip") in faded done-grey under the white event, so open tasks look finished. Still there from last week (g10 4) — shutdown/cover-dark-many-tomorrow, cover-dark-get-ready, cover-dark-feeling.
3. (med; real) The wake alarm is 06:30 at 13:00 and 07:40 but 06:00 at 20:30 and 23:30, and nothing on Bedside says it moved. Shutdown explains it only when you compare the "30 min" and "1 h" get-ready shots. Still there (g11 5) — bedside/stand-dark-day, stand-dark-morning vs stand-dark-evening, stand-dark-quiet, dream-*.
4. (low/med; real) Wraps that split a phrase: "Suggested from Work at / 09:00" (still there, g10 5), "Parents' evening / at Oakfield School" and "Ring the school / about the trip" in a half-width column (g10 3 still), and the dream cover's "…, home / about 16:50" — shutdown/cover-dark-card-off, cover-dark-one, cover-dark-shut-down, cover-dark-many-tomorrow, bedside/dream-cover-dark-quiet.
5. (low/med; rule) Watch says the same thing twice: the top card "Galaxy Watch is linked · it shows Up next and takes Done" sits above the Galaxy Watch row "Linked today". With two watches the card is just "2 watches are linked" and drops what the watches do, so the summary changes between states (g11 9 still) — watch/cover-dark-one, cover-dark-by-hand, cover-dark-many, cover-light-many, inner-dark-many.
6. (low/med; rule) A help sentence sits in the Link a watch sheet: "A code lasts 10 minutes; the watch shows a new one when it runs out." It belongs behind the ⓘ. The error line is also two clauses joined by "·" — watch/cover-dark-wrong-code, cover-light-wrong-code.
7. (low; real) Morning brief "6 events · 6 tasks · first at 10:00" sits above "Work 09:00–17:30", so work isn't counted as first (g11 12 still; unsure if by design) — bedside/stand-dark-morning.
8. (low; real) The back link reads "‹ Clock" on Bedside's Shutdown but "‹ Back" on every other Bedside screen (g11 11 still) — bedside/stand-dark-shutdown vs stand-dark-day.
9. (low; real) Dead band of about 350 px between the clock and the alarm line on every stand shot, and the empty state is almost all empty below a one-line card (g11 11 still) — bedside/stand-dark-*, stand-dark-empty.
10. (low; real) The "Link another watch" title and subtitle are indented about 18 px more than the text in the other cards (about 91 px against 73 px on the cover) — watch/cover-dark-*, inner-dark-*.
11. (low; fixture) "Book the MOT" was done at 17:52 in the many shots but at 19:10 in the one shot, and "Day shut down at 19:10" matches the one shot. Tomorrow has "Gym before work 07:00" with leave 07:40, so the gym leaves no time. The empty stand still shows a grey arc on the clock ring (work hours?) under "Nothing planned today" (unsure) — shutdown/cover-dark-many vs cover-dark-one, cover-dark-shut-down; bedside/stand-dark-empty.
12. (low; rule) The Tomorrow card's count "1 event · 2 tasks" is set larger than its date label (g10 15 still) — shutdown/cover-dark-many-tomorrow, cover-dark-get-ready.
Last week: g11 4 news cards now two even full-width halves (fixed); g11 13 now "Nothing planned today" (fixed); g11 10 dream cover now uses commas, but the line still wraps "home / about 16:50" (partly); gold counts on Bedside (A15) still; alarm 06:30/06:00 (g11 5) still; Watch's "2 watches are linked" card (g11 9) still; "first at 10:00" (g11 12) still; "‹ Clock" (g11 11) still; g10 4 grey tasks, g10 3 and g10 5 wraps, g10 15 counts still; g10 17 MOT done today and added tomorrow not seen this week (no "added" shot in this group). Every light shot checked has visible card edges (A11 holds).
Layout review: open-Fold Shutdown and Watch are stretched single columns with Move/Unlink about 1,700 px from their labels (#63).

### g13-train-queue-lists (27 of 27)
1. Add a link's URL still breaks mid-path, "…bbc.co.uk/news / /strike-2", and a 3-line help paragraph sits under the field instead of behind the ⓘ (med; real + rule) — train-queue/cover-dark-add-link.
2. The reader's Done (gold text) and "Open online ↗" are still loose text under the body, not in a card or button. The title breaks "Why the trains run / late", leaving one word on line 2 (med; rule) — train-queue/cover-dark-reader.
3. The ft.com title is cut with "…" ("…stopping service between …") on the cover, while the open Fold shows all of it ("…Bedford and Brighton this winter") (med; real) — train-queue/cover-dark-many, cover-light-many.
4. Every Lists row title is bold (promises, waiting-for, renewal names). Train queue rows are regular. The rule says titles are regular and only things you act on are heavier (med; rule) — lists/cover-dark-many, cover-light-many, inner-*-many, cover-dark-renewals*, promises-by-hand*.
5. The Lists header repeats the tiles: "1 promise due · 1 to chase · 1 to cancel or keep" over "2 due or to chase" and "2 days to cancel Car insurance". In "one", the sentence "Nothing to chase, review or renew today." sits over word tiles "No dates / to renew yet" and "Nothing / to buy" instead of numbers. "1 promise either way" is unclear (med; rule) — lists/cover-dark-many, cover-dark-one, inner-dark-one, promises-by-hand-waiting.
6. Lists empty: a header sentence, then the tab row, then nothing under the lit Promises tab. The whole page is blank, with no card and no tiles (med; rule/real) — lists/cover-dark-empty, inner-dark-empty.
7. "Shop mode" is bare white text floating right, with ~90 px dead bands above and below it before the list (low/med; real) — lists/cover-dark-shopping, cover-dark-shopping-by-hand, inner-dark-shopping.
8. The renewal-open card says the date three ways: the OCT 24 tile, "RENEWS Sat 24 Oct", and "cancel in 2 days" next to "CANCEL BY Fri 23 Oct" (low/med; rule 2) — lists/cover-dark-renewal-open.
9. Early wraps on the cover: "Car / insurance" (with a wide empty gap before the price), "about / £552 a year", "dates / only", "opens in your / podcast app" (low; real) — lists/cover-dark-renewals, renewal-open, renewals-by-hand; train-queue/cover-dark-many.
10. "1 more after the next 30 days · All shows it" reads like a note to developers (RenewalCards.kt:131) (low; real) — lists/cover-dark-renewals, inner-dark-renewals.
11. Shopping by-hand changes two things: Eggs at the top and Butter mid-list (insert order still looks random), 5→7 (low; fixture) — lists/cover-dark-shopping-by-hand.
12. Fixture names: "Fix the gate latch for Casey · Casey", "Return the drill · Casey · since today" (Casey on 3 of 7 rows), and "Return Sam's ladder · due today" with no name where its siblings have one (low; fixture) — lists/cover-dark-many, promises-by-hand.
13. The "5 to buy" tile label is grey while the other two tile labels are white. On the cover the Shopping tab is one line while the others are two (counts deliberately dropped per A9), so its baseline doesn't match (low; real) — lists/cover-dark-many, cover-light-many, cover-dark-shopping.
14. Train queue by-hand shows the save confirmation "Saved for the train: Strike dates" as a third grey line inside the Add card, where it reads as card help (low; rule) — train-queue/cover-dark-by-hand.
15. The Done/Remove and Remove pills measure ~32 dp tall (compact=true). I could not confirm whether the touch area is padded to 48 (low; unsure) — train-queue/cover-*, lists/cover-dark-shopping.
Last week: reader body ×4 fixed (four distinct paragraphs); reader Done/Open online loose and title break still; empty Train queue repeating its ⓘ fixed; "Saved for the train" partly (moved into the card); "Back" fixed ("Not done"); URL break (A5) still; Lists "5 to buy" ×3 fixed (tab count dropped); Promises by-hand swap fixed; Lists' two inks fixed (one gold, + Add); "since today", Casey twice, "Car / insurance" still; Shopping insert order still. Working on items (g12 1–3) are not in my shots.
Layout review: open-Fold Train queue and Lists are stretched single columns (#63), with Done/Remove pushed ~1,500 px from their titles on inner-dark-many.

### g14-working-on-news (33 of 33)
1. "Nothing asked yet / Try 'find someone to service the boiler'" stays under Errands even when Obi holds or has finished a call you started (contradicts "Holding 1 call card for you · 1 needs you" and "1 call finished") (med; real) — working-on/cover-dark-found, -used-found, -tried-again, -not-booked, cover-light-found, -not-booked, inner-dark-not-booked
2. The call card's purpose words are fixed: a barber's "Two haircuts" gets "Obi may say · Party size and time" and a PEOPLE tile with −/+ (med; real) — working-on/cover-dark-found, -used-found, cover-light-found
3. The sibling headers disagree. With the answer sheet open the header reads "On 2 errands for you · 1 stopped · 1 needs you", but the same state with no sheet open reads "On 2 errands for you · 1 needs you" (med; fixture) — working-on/cover-dark-answer-sheet vs cover-dark-errands, -ask-sheet, -redrafted, -help, inner-dark-errands
4. The cover drops the "·" and starts a new capitalised line: "Car insurance renews Sat 24 Oct / Cancel by Fri 23 Oct…", while the open Fold shows "· cancel by" on one line (med; real, A13) — working-on/cover-dark-many, cover-light-many vs inner-dark-many
5. Early cover wraps leave room to spare: "Find someone to service / the boiler" in every errand shot; "They're full at 19:00 / on Saturday"; "…tell me what / to change"; "Your Sunday is free then · about / 3 min · about £0.09"; "· kept / 7 days"; "· nothing / needs you" (med; real, A5/A13) — working-on/cover-dark-errands, -redrafted, -not-booked, -found, -answered, cover-light-*
6. Loose lines outside cards: "Number added · check it's theirs, then Call now" and "New call card ready · check it, then Call now" sit under CALLS FOR YOU; News' "6 sources with stories just now" sits under Sources; empty News is one bare grey sentence with nothing to tap (med; rule 3) — working-on/cover-dark-used-found, -tried-again; news/cover-dark-topics, -follow, -empty, inner-dark-empty
7. Help is written as sentences instead of numbers: the Working on ⓘ runs 8 lines, the News ⓘ runs 9 lines and lists every source, the ask sheet has the line "He works on it step by step… / needs you." and Follow has a 2-line explanation (med; rule 5) — working-on/cover-dark-help, -ask-sheet; news/cover-dark-help, -topics
8. The News counts disagree between siblings. Many and light say "6 new · 1 read · AI 2 NEW", while help, topics and follow say "7 new · AI 3 NEW" over the same stories (low/med; fixture) — news/cover-dark-many, cover-light-many, inner-dark-many vs cover-dark-help, -topics, -follow
9. The Topics row says "Barça, AI +2" but the sheet over it says "+3" and has UK ticked. UK appears in no lane and not in the ⓘ source list (low; fixture/unsure) — news/cover-dark-topics vs -topics-sheet, -help
10. The answered state still shows a placeholder, "The new draft shows here once it's written". Redrafted still says "Needs you" with Copy as the gold action (low; real) — working-on/cover-dark-answered, -redrafted
11. On the inner Fold, Try again sits at the right edge with a ~60 px band above it, while every other card puts its buttons on the left (low; real) — working-on/inner-dark-not-booked
12. "Spanish sources Off" while Football España stories show and the ⓘ lists Barca Universal (low; unsure, also last week) — news/cover-dark-topics, -follow, -help
13. The open-Fold news rows put the text at the top with a ~50 px empty band under the source line beside the taller thumbnail (low; real) — news/inner-dark-many
Last week: g12 1 and 2 (Home insurance, Casey) fixed; g12 3 ("On 2 errands" over three cards) partly (the "1 stopped" header shows in two shots only); g12 5 early wraps still there; g12 6 "Nothing asked yet" now in a card but still shows in call states; g12 7 −/+ float still there, "check it's theirs" now once; g12 9 light chip edge fixed; g12 10 partly; g13 6 Following twice fixed; g13 7 ⓘ gold fixed, one gold now; g13 8 help sentences still there; g13 9 News "one" lines now in a card (fixed); g13 12 Topics sheet has Done (fixed); g13 15 headline-only band still there; g13 16 still there. A15 one gold per screen held on all 33 shots.
Layout review: the open-Fold Working on and News are still stretched single columns (#63); the always-open add bars (#62) were not reviewed.

### g15-work-obi-calls-speak-up (34 of 34)
1. Cover hours editor: the seventh day chip (Sunday "S") is cut to a thin sliver at the card's right edge. All seven fit on the open Fold. Cause: `WorkScreens.kt:279/812` uses seven 44 dp targets in a Row with no wrap or scroll, though the A32 comment says "all seven fit the cover screen" (high; real) — work/cover-dark-empty-hours, cover-dark-many-hours, cover-light-many-hours.
2. Leaving now is still said three times: the header sentence ("On · a draft to Morgan when work ends…" / "Nothing is drafted yet…"), then the row "On" / "On · no one yet", then "To Morgan" / "No one yet", plus the "Journey home: 1 h 20 · … set under Commute" footnote outside any card (med; rule) — work/cover-dark-empty, -one, -many, cover-light-many, inner-dark-empty, inner-dark-many.
3. The Commute header line repeats its two rows ("1 h 15 there · 1 h 20 home" over To work 1 h 15 / Home 1 h 20). In the empty state, "About 1 h 20" is shown as a value when nothing was set (med; rule) — work/cover-dark-many, cover-dark-empty, inner-dark-empty.
4. Work mode's lower half: "No blocked numbers" and "Add someone to watch for requests" sit as loose lines outside cards. FAMILY and ALWAYS NOTIFY have no such line, so one empty state is shown three ways. "Open default apps" is a lone pill. "Advanced ▾" is small bare text. The gaps above each section are uneven, about 200 px before FAMILY (med; rule) — work/cover-dark-empty-below, inner-dark-empty-below.
5. Spam protection's ⓘ is about 30 lines in 8 paragraphs and fills the whole open screen. It says "always on" but also "work-hours screening stops until you pick Navilife again", and "covers what it did" (what Truecaller did) is unclear (med; rule 5) — work/inner-dark-spam-info.
6. Obi on calls: the switch subtitles wrap early with room to spare ("Obi talks naturally instead / of the script", "From your free times, / never the details", "Obi can ring businesses / after your tap", "…roughly when / you'll ring back", "AI assistant / when asked."). Each is one line on the open Fold (med; real) — obi-calls/cover-dark, cover-light, cover-dark-below, cover-light-below.
7. Obi on calls: only "Live conversation" is gold when on, and the other "on" switches are white (dark) or black (light). Two looks for the same state (low-med; rule) — obi-calls/cover-dark, cover-light, inner-dark.
8. Obi on calls' help card is still one tangled 7-line paragraph ("live calls with both voices from Obi's first word (his booking calls too)… then deleted" vs "kept 7 days") (med; rule 5) — obi-calls/cover-dark-help.
9. Obi on calls' empty month: £0 / 0 / 0 tiles over an empty cap bar with no scale (low; rule 2) — obi-calls/cover-dark, inner-dark.
10. Pills about 32 dp tall on the cover, under 48 dp (low; unsure, the hit area may be padded): "Speak again now", "Open default apps" — speak-up/cover-dark-one-below, work/cover-dark-empty-below.
11. Work mode's "Back to my hours" is bare text under the gold button, with nothing saying what it undoes. The by-hand shot also adds Sat to the work days (low; real/unsure) — work/inner-dark-by-hand, inner-dark-block-refused, inner-dark-watch-info.
12. Speaking up's siblings swap settings: "empty" and "one" have Tomorrow On / Reply Off / 6 a day, while "many" has Off / On / 3 a day. "one" differs from "empty" only by the mute, with "Said today: 0 of 6" (low; fixture) — speak-up/cover-dark-empty, -one, -many.
13. Light card fills differ: Speaking up uses grey cards with an edge, Obi on calls and Work use white cards with an edge (low; rule) — speak-up/cover-light-many, obi-calls/cover-light, work/cover-light-many.
14. The Work page's Obi on calls row says "Turn the call assistant on first…" while Obi on calls shows Live conversation on. These may be different fixtures (low; unsure) — work/cover-dark-empty-below vs obi-calls/cover-dark.
Last week: A2 "Not muted" over "Nothing is said…" fixed (now "Obi can speak up now…"); A5 g13 2 "When you work" cut on the cover fixed; g13 4 Block dialog past the frame fixed (inside the frame now); A6 g14 13 "many" with 0 said fixed (2 of 3); g14 14 by-hand two changes fixed for Speaking up, still there for Obi on calls (cap £20→£30 plus Booking off, obi-calls/cover-dark-by-hand); g14 7/8 loose last lines fixed (inside cards); g14 8 ⓘ gold fixed, Live switch gold still there; g14 9 tangled help still there; g14 12 empty cap bar still there; A2 g13 3 "On · no one yet" plus a sentence still there; A9 g13 5 "Just one day" now its own card, partly fixed; A10 g13 11 uneven gaps still there; g13 14 default commute still there; A12 Work mode's commute paragraph now behind ⓘ, fixed.
Layout review: on the open Fold, Speaking up is full-bleed but Work mode and Obi on calls are ~1370 px centred columns (#63).

### g16-notifications-health-ai (27 of 27)
1. Health: 3–4 gold-ink buttons per screen (Turn on, Reconnect, Allow, Allow; or Turn on, Allow, Work mode, Fix, Keep awake), all the same weight, plus the coral headline. That breaks "one gold thing" (med; rule) — health/cover-dark-many, cover-light-many, cover-dark-working, cover-dark-not-connected, inner-dark-many, inner-dark-not-connected.
2. AI: help is spelled out on the page instead of behind ⓘ. The "Until then / Until it answers again" block is 8 headed paragraphs of lowercase prose and is already open with no control to close it (the empty row has only ⓘ, no chevron). That breaks "nothing open until tapped" and "help behind ⓘ" (med; rule) — ai/cover-dark-empty, cover-dark-many, inner-dark-many.
3. AI: "many" and "many-closed" show the same ⌃ (open) chevron on the AI row. The only difference is the Until block, and nothing visible opens or closes it, so you can't tell the two states apart from the control (low-med; unsure) — ai/cover-dark-many-closed vs cover-dark-many, inner-dark-many-closed vs inner-dark-many.
4. AI: the monthly total appears in two different places. "one" shows "On · £1.62 of £15.80 this month" in the row with a bare "This month by feature" heading; "many" shows "This month by feature · £14.46 of £15.80" and puts the status in the row. "£15.80" is never labelled (a cap? a budget?), and at £14.46 (92%) there is no warning. "one" has no ⓘ, "many" and "empty" do (low-med; real) — ai/cover-dark-one, cover-light-one, inner-dark-one vs ai/*-many*.
5. AI cover: early wraps with room to spare. "Not answering · its key stopped / working · how to renew it is / in Lists → Renewals" takes 3 orange lines; "Ask works once this device / is connected" (low; real) — ai/cover-dark-many*, cover-dark-empty*.
6. Notifications: "blocked" is still said three ways in one card: "Not allowed yet ›", "Android's settings block them, so nothing reaches this phone." and the Allow notifications button. The chevron row and the button do the same thing (low-med; rule) — notifications/cover-dark-many, -one, -empty, -by-hand, cover-light-many, inner-dark-*.
7. Notifications help: the lone "never notifies." sits on its own line while "App only" ends mid-width, which looks like a forced break (low; real) — notifications/cover-dark-help.
8. Notifications quiet-hours sheet: the From/Until stepper rows and the footer sentence sit loose outside cards, the "–"/"+" are bare glyphs, and "While it's on, set when it starts and ends" still shows when the steppers are always visible (low; rule) — notifications/cover-dark-quiet-sheet, cover-light-quiet-sheet.
9. Notifications by-hand-digest: the kind value "App only, digests off" is a sentence, unlike the one-word values everywhere else (Heads-up / Digest / App only) (low; rule) — notifications/cover-dark-by-hand-digest.
10. Health: rows with a button have about 56 px between title and status line; plain rows have about 40 px. The rhythm is uneven down the list (low; real) — health/cover-dark-many, cover-light-many, cover-dark-working.
11. Notifications fixtures differ across sibling shots: quiet hours are 21:30–06:45 (many, light, allowed), 22:00–07:00 (one, help, dark quiet sheet over "No digests") and 22:00–07:15 (by-hand). Not wrong, but the sheets' backdrops don't match the page states (low; fixture) — notifications/*.
Checked and correct: the AI spend rows add up (£14.46; 95p + 67p = £1.62) and the bars are in proportion. Health's "N things need a look" matches the red, amber and grey rows (counted in Health.kt:248). Light cards have edges. Notifications shows one gold thing. Close ink is the same on every screen.
Last week: Health's lowercase five-line "can ring" (A2, g14 2) fixed, now two capitalised lines. Health's dot dropping ~35 px (g14 11) partly fixed: the dot is aligned, the gap is not. Notifications' red loose sentence (g14 3) fixed, now grey inside the card, but still said three ways (partly). Notifications dead band (g14 4) fixed. Notifications 12-line help (g14 10) partly fixed: 8 lines in a card, lone last line. By-hand two changes (g14 14) fixed: each by-hand now changes one thing from empty. Health many gold (A15, g14 6) still there. Close inks (g14 6, g15 9) fixed. AI "one" vs "many" differ and the empty state's open block (g15 7) still there.
Layout review: the open Fold Notifications, Health and AI are stretched single columns with the AI spend at full width (#63). Health look is on #58.

### g17-voice-voice-notes-routines (31 of 31)
1. (med; rule) Voice notes has up to four gold things per screen: Close is gold (`VoiceNotesPane.kt:173` uses `accent`; Obi's voice and Routines use a white Close), plus "✦ Make cards", "Kept" and the gold "Kept · Navilife won't delete it" line. Every Make cards on the list is gold too (three gold items on many). — voice-notes/cover-dark-by-hand, cover-dark-many, cover-light-many, inner-dark-many, all voice-notes shots
2. (med; real) Step titles break with room to spare. "Bins / and car dates" leaves "Bins" alone on a line, though `Routines.kt:287` stores it as one string, so this is a line-break fault, not the data. Also "Show the week / ahead of bills", "Show my bills / for the week" and "Remind me / about bins". — routines/cover-dark-page, page-info, running, last-time, new, cover-light-new
3. (med; real) The help line on New routine splits a label across lines: "Just show · Asks / you · Obi does it". The line is loose help text outside a card, and the same text sits in the page ⓘ. — routines/cover-dark-new, cover-light-new
4. (med; rule) LAST TIME repeats the rows in a sentence: a large grey "Today at 17:15 · 2 done, 1 left / to autopilot, 1 skipped" sits over four rows that already say Done/Done/Left/Skipped. On running, "LAST RUN · First run" sits over "Its first run is going now. What it did will show here when it finishes." — routines/cover-dark-last-time, cover-dark-running
5. (low-med; rule) The running card repeats the routine name: "Sunday reset" appears under RUNNING NOW, right below the page title "Sunday reset". — routines/cover-dark-running
6. (low-med; real) The cover cuts the garden note at "…and plant the b…" with no more/expand control. The open Fold shows the whole text. — voice-notes/cover-dark-many, cover-light-many
7. (low; real) Early wraps and lone words in note text: "…ask Sam about / the school trip money", "…the trip money / before Monday.", and "2 cards offered · in Needs you until you / answer them". — voice-notes/cover-dark-one, info, by-hand, many
8. (low; rule) by-hand: "Kept" is said twice (the status line plus the gold Kept button), and "Put back" is bare text floating outside the card. — voice-notes/cover-dark-by-hand
9. (low; rule) The "Bin night" idea is still a half-width dashed box with no Add, beside full-width suggestion cards that do have Add. — routines/cover-dark-ideas
10. (low; rule) "OBI MADE THESE STEPS" still heads the WHEN / STARTS WITH tiles. "STARTS WITH · A nudge" is unexplained. — routines/cover-dark-new, cover-light-new
11. (low; rule) The "Just show" step pills are dim grey and look disabled next to the white "Asks you" and "Obi does it" pills. — routines/page, new, cover-light-new
12. (low; rule) The schedule and confirmation wording changes between screens: "Every Sunday at 19:00", "Sundays 19:00" and "SUN 19:00"; the toast says "Added Sunday reset · Every Sunday…" in one shot and "Saved Sunday evening · first run Sun 25 Oct…" in another. — routines/by-hand, new-list, new, page
13. (low; rule) Obi's voice: the remembered notes are set at title size in their own untitled card, and the "one" shot leaves a ~60 px gap before Forget all. The empty shot says 30 days twice and is the only one with the Face line. Empty drops the Sample buttons. — voice/cover-dark-one, many, empty, inner-dark-one
14. (low; real) Remove on the routine page is a plain grey pill, not marked as destructive. — routines/cover-dark-page, page-info
15. (low; rule) Routine titles are bold under YOUR ROUTINES and regular under START WITH ONE, for the same names. — routines/by-hand, new-list, many
16. (low; rule) The voice ⓘ is still 8 lines of sentences and the Live sheet has a 5-line paragraph. Both are shorter than last week's 13 and 7. — voice/cover-dark-help, cover-dark-live-sheet
Checks right: 0:48+2:05+0:12+0:30+0:40 = "4:15 recorded". "2 on · 1 paused" matches the rows. Light cards have visible edges. Routines shows one gold thing (+ Add turns to an outline while Carry on is gold).
Last week: fixed: the "Obi's voice" tag on Charon (g15 1), the unselected Live radio (g15 12), Forget all now red (g15 11 part), the routine steps and LAST TIME rows now in cards (A11/g15 4), "Not yet" said twice on the page (g15 5 part), the Routines and voice ⓘ no longer gold (g15 6). Partly fixed: the routine disclaimer now appears twice, down from four (the list ⓘ and New routine's orange line; g15 2); help paragraphs (A12/g15 3); the running card (g15 5). Still there: step titles wrapping (A5/g15 14), Bin night half-width (g15 13), OBI MADE THESE STEPS (g15 16), voice empty's Sample, Face line and 30 days twice (g15 10), notes at title size (g15 11).
Layout review: the open-Fold Voice notes, Obi's voice and Routines are single full-width columns with large empty areas (#63).

### g18-family-activity-your-data (23 of 23)
1. The saved export file is named after the codename: "Saved meka-export-2026-10-21.json" on a Navilife screen. It's built in `DataExport.kt:184`, so the user's file on disk is also "meka-…" (med; real) — your-data/cover-dark-saved.
2. Family still words "nobody shared" three ways: "Not shared yet · add your partner in About you, then + Add makes their link" / "Not shared yet" + "Connect this device to your server first." / "Not shared yet · + Add makes Morgan's link to the shopping list". The last one names Morgan, and "shopping list" is the wrong scope for Family sharing (med; real) — family/cover-dark-empty, cover-dark-not-connected, inner-dark-school-lead-off.
3. Family's lead-off "+ Add" is still filled gold, while every sibling has an outlined "+ Add" (med; rule) — family/inner-dark-school-lead-off vs cover-dark-empty, inner-dark-many.
4. Not connected: "+ Add" stays live and looks the same as on the other shots, beside "Connect this device to your server first." (med; real) — family/cover-dark-not-connected.
5. Activity's cover text wraps at about 70% of the card width. Lines end on "·" ("Added / "Book the boiler service" · / Fri 23 Oct"), "Added" sits alone on a line, and others break early: "Rang twice · both stopped · last / today 17:16", "Scam call claiming / to be the police", "Blocked a call from / 01632 960691", "Undo lasts / 30 days" (med; real) — activity/cover-dark-many, cover-light-many, cover-dark-by-hand, cover-dark-help.
6. The blocked card says "Rang twice · both stopped", but TODAY shows only one "Blocked a call" row (17:16) in view. The second call (17:15 per `TalkActivityScreensTest:74-75`) may be below the fold; I couldn't confirm it is listed (low; unsure) — activity/cover-dark-many, inner-dark-many.
7. Activity by-hand: after "Undone at 17:16" the header still says "3 changes" and "All · 6 entries". The undone change may still be counted (low; unsure) — activity/cover-dark-by-hand.
8. Family's two tiles use different inks: the "joined" label is grey and the "waiting" label is white. The tiles also repeat the rows under them (Riley Waiting, Morgan Joined) (low; rule) — family/cover-dark-many, cover-light-many, inner-dark-many.
9. Family "Shared with" has a count chip "3" on many but none on one or made. Tiles count 1+1 while the chip says 3 (Mary Jane is turned off and has no tile) (low; real) — family/cover-dark-one, inner-dark-made vs cover-dark-many.
10. School-email values are still bare "On ›"/"Off" in grey. On the lead-off shot, "Reminder 3 days before · Off" loses its ›, so its row looks different from the others (low; rule) — family/inner-dark-school-lead-off.
11. Your data empty: the one-sentence card has about 20 px more padding below than above, and Activity's open ⓘ card has tighter top padding than its siblings (low; real) — your-data/cover-dark-empty, activity/cover-dark-help.
12. The fixture is stuck in October: the export file is dated 2026-10-21, Morgan "Joined Sat 10 Oct", and the boiler task is "Fri 23 Oct". They agree with each other but not with a December walk-through (low; fixture) — your-data/cover-dark-saved, family/cover-dark-many, activity/cover-dark-many.
Last week: Activity "2 calls stopped" reworded to "Rang twice · both stopped" (partly, see 6); Family's four empty wordings now three (partly); "Connect this device…" now inside the card (fixed), + Add still live (still); lead-off gold + Add (still); Close gold on Family (fixed, white everywhere); Activity header "·" drop (fixed, header is a sentence now), early wraps (still); "6 items / 6 documents" (fixed, "6 documents"); saved row 10 px from its button (fixed, about 45 px); Family tiles repeating rows and bare On/Off (still); faint "Why:" (fixed, readable now); light cards have edges (OK).
Layout review: open-Fold Family, Activity and Your data are single stretched columns with a full-width Export button and wide bands of empty space (#63).

### g19-ask-talk-autonomy-team (32 of 32)
1. (med; unsure) What Navilife may do "one": "Add what you ask for" is on and says "put … on the shopping" are added at once, but "Add to shopping" below says "Asks first · offers after 5 yeses". The two rows contradict each other — autonomy/cover-dark-one.png
2. (med; real) Team: Obi's two 17:15 reminders are in opposite orders in the opened row (Call the garage, then Black bin) and in the sheet (Black bin, then Call the garage). Still there from last week — team/cover-dark-row-open.png, team/cover-dark-sheet.png
3. (med; real) "Renewals and promises from / mail" leaves "mail" alone on line 2 in every cover autonomy shot. "School events from / the school's emails" also wraps early with room to spare — autonomy/cover-dark-{by-hand,empty,many,one}.png, cover-light-many.png
4. (med; rule) Team busy says the one waiting thing three times: the header "1 thing waits on you", the "1 needs you" tile and "Waiting on you 1" plus "1 card to tap". The same card is "Open ›" on the page and "Review" in the sheet — team/cover-dark-busy.png, cover-light-busy.png, inner-dark-busy.png, cover-dark-sheet.png
5. (med; rule) Help is still in paragraphs: Team's ⓘ is 3 paragraphs / 9 lines with an early wrap ("…Needs you, with / your fingerprint"). Talk's ⓘ is 6 lines and breaks early after "listen too;". The Talk sheet has a 4-line paragraph. The Team sheet's pause card is a 5-line sentence squeezed beside its button — team/cover-dark-info.png, talk/cover-dark-help.png, talk/cover-dark-open-sheet.png, team/cover-dark-sheet.png
6. (low/med; rule) Ask search: the gold "See all 7 matches" link plus the gold selected Life tab makes two gold things — ask/cover-dark-field-by-hand.png
7. (low/med; rule) Team quiet: "All clear" sits over three zero tiles (0 / 0 / 0). It reads as an empty dashboard, not a calm state — team/cover-dark-quiet.png
8. (low; real) What Navilife may do by-hand: the header "Paused since 17:15 · Navilife asks before everything" repeats the Pause row's "On". Tick off / Add to shopping / Keep a win still say "offers after 5 yeses in a row" while everything is paused — autonomy/cover-dark-by-hand.png
9. (low; real) Talk's "When I open Navilife" Off sub-line wraps at about 60% width ("…shows Today / and waits for you.") on the cover page and in the sheet. Still there from last week — talk/cover-dark.png, cover-light.png, cover-dark-by-hand.png, cover-dark-open-sheet.png
10. (low; real) The Talk by-hand Undo line "Turned off just now" sits loose under the cards, not in a card, and doesn't say what was turned off — talk/cover-dark-by-hand.png
11. (low; real) Ask People tile "Casey / Waiting for 1 · +1" is cryptic. Inner: "Casey · waiting for 1 · +1" — ask/cover-dark-many.png, inner-dark-many.png, cover-light-many.png
12. (low; real) "Goals and / habits" wraps in the cover tile title and makes that tile row taller than the rest — ask/cover-dark-many.png, cover-dark-field-by-hand.png, cover-dark-empty.png
13. (low; fixture) Ask "many" shows Dinners as a live tile with the set-up prompt "Plan this week", the same words it has under Places to set up in empty/one — ask/cover-dark-many.png vs cover-dark-empty.png
14. (low; real) Team: "Pause" in the opened row vs "Pause for today" in the sheet. The sheet calls Obi "he" ("his nudges", "he won't speak up"). Still there from last week — team/cover-dark-row-open.png, cover-dark-sheet.png
15. (low; unsure) Ask empty and one are near-identical: they differ only in Lists "Nothing due" vs "1 to buy", and "due" vs "to buy" is inconsistent wording. Both open Places to set up · 13 by default — ask/cover-dark-empty.png, cover-dark-one.png, inner-dark-empty.png, inner-dark-one.png
Checks right: Team's numbers add up (3 working = Obi/Calls/Money; 4 done = 2+1+1; quiet's 4 helpers = 5 minus Money not set up). Obi "does 3 things" matches the 3 green list rows on autonomy many. Places to set up adds up (empty/one 5+13, many 8+10, inner "+1 more" makes 10). Dates match (Wed 21 Oct → Christmas in 65 days, Sam's birthday Tue 3 Nov). Light cards have visible edges.
Last week: A2 "for your Add" fixed ("until you tap Add"). A6 Talk by-hand flipping two settings fixed (one setting, with Undo). A6 autonomy "empty" claiming "does 3 things" fixed. A14 autonomy row chevrons fixed. A15 gold mostly fixed (Autonomy none, Talk one; Team only the Ask bar orb/mic; Ask search still two). A12 Talk/Team help partly fixed. A4 Team reminder order still there. A5 "from / mail" still there. g16 11 "+1" still there. g16 15 tile wrap still there. g17 10 and 13 still there. A4 Morning brief "Tomorrow 07:00" still shown, not re-checked against Routines (not in this group).
Layout review: open-Fold Talk, Autonomy and Team are stretched full width, with Team's "Ask the team" bar below the fold (#63). Ask's Places-to-set-up line runs across the whole width on inner.

### g20-task-sheet-recovery-settings-about-you-setup (32 of 32)
1. Recovery key "not connected" is a dead end: greyed "Make a recovery key" and a line saying "connect this device to your server", but no Connect button or link (med; real) — recovery/cover-dark-not-connected
2. Settings' expanded Appearance shows "Appearance · Dark · Dark, Light or Auto" (with a tiny ˅) directly above "Theme · Dark ›", so the same setting appears twice. The child rows (Theme, Motion, Done tasks, News ticker) aren't indented and are ~110 px tall against ~95 px for their siblings (med; real/rule) — settings/cover-dark-appearance-below, cover-dark-settings-by-hand
3. Settings by-hand changes three values at once (Motion Expressive→Subtle, Done tasks Folded→Hidden, News ticker Always moving→Calm) and also opens About this phone (med; fixture) — settings/cover-dark-settings-by-hand vs cover-dark-appearance-below
4. The opened "About this phone" is still a loose block of lines in mixed weights. "Navilife Motion: Subtle" and "Animations on · Subtle" say the same thing, and "Phone's animation scale: 1× · Power saving: Off" reads as developer output (med; rule) — settings/cover-dark-settings-by-hand
5. Two gold things on Settings by-hand: the gold "Topics ›" text and a gold pill under Motion check, cut off at the bottom (low-med; rule) — settings/cover-dark-settings-by-hand
6. "Done tasks aren't shown / Undo after a tick still works": two sentences on two lines with no "·" between them (low; real) — settings/cover-dark-settings-by-hand
7. Ticked checklist rows show drag handles in all-ticked but not when one row is ticked (Milk) (low; real) — task-sheet/fold-dark-all-ticked, fold-light-all-ticked vs fold-dark-many, fold-light-many
8. Setup's expired Outlook sign-in has a white status dot, not amber or red, so it doesn't stand out as a problem. "reconnect it in Calendars" still sits next to the Reconnect button (low-med; real) — setup/cover-dark-many
9. Setup's header says "1 couldn't be checked", but no row in view is marked as unchecked (low; unsure, the rest of the page is below the fold) — setup/cover-dark-many
10. The Recovery ⓘ says Navilife "can't show them to you again" while the confirm step offers "Show the words again". The two may be consistent if confirming happens before saving (low; unsure). The ⓘ is also an 8-line paragraph that repeats the "24 words on paper" card under it (low; rule) — recovery/cover-dark-help, cover-dark-by-hand-confirm, cover-dark-mismatch
11. The "used" status is still all amber, and "Used Mon 19 Oct to connect / the Mac" wraps early with room to spare (low) — recovery/cover-dark-used, cover-light-used
12. Light Recovery's gold "Make a new one" pill has a grey outline ring around it (low; rule) — recovery/cover-light-used
13. About you: the ~90 px unlabelled gap between the partner group and Home is still there, and so is the help sentence under the title (low; rule) — about-you/cover-dark-many, cover-light-many, cover-dark-empty, inner-dark-*
14. Navilife's AI row "On · £1.44 of £15.80 this month" has no chevron while its siblings do; the not-connected version has an ⓘ (low; real) — settings/cover-dark-connected, cover-light-connected
15. Task sheet short: "Post the letter" reuses Big shop's 45 min, 14:30 and 14:15. "Start from template" is bare small text under "+ Add an item" (low; fixture/rule) — task-sheet/fold-dark-short
Last week: g17 1 (all-ticked card cut) fixed; g17 9 ("1/3" twice) fixed; g17 14 (Shop mode and Untick all as bare text) fixed, now pills; g17 8 (drag handles) still; g18 7 (Motion check table) partly, behind a tap but still loose; g18 8 (Appearance cards in a card) partly, no nested cards but sizes uneven and Theme duplicated; g18 10 (Close gold vs white) fixed, all white; g18 11 ("Saved" twice) not seen, fixed or not shot; g18 12 (About you gap, help sentence) still; g18 13 ("reconnect it" beside Reconnect) still; g18 14 ("1 couldn't be checked") still, unsure; g18 15 ("and Priya and 1 more") fixed, now "Morgan, Priya and 1 more"; g18 16 ("Show the words again" vs ⓘ) still, unsure; g18 17 (used status all amber) still; g18 18 (word fields outside cards) fixed, now in a card.
Layout review: open-Fold Recovery, Settings and About you are stretched full-width single columns (#63); Settings look (#58). task-sheet/fold-dark-unfolded is cover-sized on purpose: "unfolded" means When and Remind me are open (TaskSheetScreensTest.kt:152).

### g21-protected-trips-trip-lists-school (31 of 31)
1. Trip list's Documents group header is clipped on the cover: "Documents" loses its top, and the wrapped note "…· all last the trip" loses its first letter ("ɑll"). Both are squeezed against the card's top edge. The open Fold is fine because the note stays on one line (high; real) — trip-lists/cover-dark-pack, cover-dark-suggest, cover-light-pack (inner-dark-pack OK).
2. Trip list's Documents rows don't match Trips' documents. Trips lists Alex passport, Your passport and Your GHIC (one card). To pack shows Boarding passes and "GHIC cards × 4" (for 2 people, or no one set) under "3 in the Vault for this trip" (med; fixture) — trip-lists/cover-dark-pack, cover-dark-suggest vs trips/cover-dark-many.
3. School by-hand adds one INSET day, yet the third tile goes "1 every week" → "2 every week" (same as last week's g19 16) (med; fixture/real, unsure) — school/cover-dark-school-by-hand vs cover-dark-many.
4. Protected "many": the tonight card says "work mail shows as it comes", but the Work mail row below still reads "Waits till morning" (low-med; real) — protected/cover-dark-many, cover-light-many, inner-dark-many, protected-by-hand-tonight.
5. More than one gold thing: trip list has a gold Add, the suggestion card's gold-ringed card and gold dot, and in the going sheet a gold Close too. School's date sheet has gold "To a day…" (bare text) plus gold Close over a dimmed gold + Add (med; rule) — trip-lists/cover-dark-going, cover-dark-pack, cover-dark-start-*; school/cover-dark-school-by-hand.
6. Trip list header: a lone "›" floats at the right edge on the "7 days to go" line with nothing beside it. "Add who's going and when you leave" is loose white text that looks like a heading but isn't marked as tappable (low-med; real) — trip-lists/cover-*-pack, cover-dark-suggest, cover-dark-start-*, inner-dark-pack.
7. Empty states repeat tiles: "None booked for Seville" tile over an empty "Booked for Seville" card (~50 px gap under its heading); School "None weekly yet" over an empty Every week card; "None coming up" Dates card (med; rule 2) — trips/cover-*-many, cover-dark-one, inner-dark-many; school/cover-dark-one.
8. Headers repeat tiles: "Next day off: Half term · Mon 26 – Fri 30 Oct" over "5 days to half term"; "Added Rome … in 30 days" loose above the tiles (low-med; rule 2/3) — school/cover-*-many, inner-dark-many, cover-dark-one; trips/cover-dark-trips-by-hand.
9. Help as sentences on the page: trip list's "Type it: 'buy sun cream'…" under the add bar; going sheet's 3-line paragraph beside Clear; School's loose footer "Only you see this for now…"; council card's instruction; Protected's 9-line ⓘ (low-med; rule 5) — trip-lists/*, school/cover-dark-one, cover-*-many; protected/cover-dark-help.
10. Third tile worded differently for the same fact: "All 3 documents last the trip" vs "Valid for the whole trip". School's third tile "1 / every week" has dimmer caption ink than its siblings (low; rule) — trips/cover-dark-one vs cover-dark-many; school/cover-*-many, inner-dark-many.
11. "Weekends and bank / holidays" still wraps beside "Protected" on the cover (low; real) — protected/cover-dark-many, cover-light-many.
12. Half term's right-hand "5 days" means "in 5 days", but half term also lasts five days (Mon–Fri), so it reads both ways (low; unsure) — school/cover-*-many, inner-dark-many.
13. The Protected-tonight "Open tonight, just this once" pill is a near-black fill on a dark card and barely reads as a button (low; real) — protected/cover-dark-held, cover-dark-one, protected-by-hand.
14. "Start from Seville trip · Copies its 12 things", while Seville shows 2 to buy + 9 to pack (Before we leave count unseen) (low; unsure) — trip-lists/cover-dark-start-from, cover-dark-start-template.
15. Empty-state buttons "Add a trip" and "Add a day off" are bigger and bolder than every other button (low; rule) — trips/*-empty, school/*-empty.
Last week: Protected header ignoring tonight (A2, g18 1) fixed; Protected by-hand two changes (g18 2) fixed, now only 19:00→19:30; trip docs "1 of 4" vs 3 (A4, g19 3) partly fixed: count now 3, row names still differ; Travel insurance into To pack (g19 2) fixed; undo lines mid-name (g19 17) fixed; "Weekends and bank / holidays" (g18 3) still there in many only; 9-line ⓘ (g18 6), help footers (g19 10), empty boxes over tiles (g19 11), gold (g19 7), "›" (g19 14), School "every week" 1→2 (g19 16) still there; light cards have edges.
Layout review: open-Fold Protected, Trips, School and Trip list are stretched single columns with lots of empty space (#63); always-open add bar on the trip list (#62).

### g22-reading-people-life-admin-kids (34 of 34)
1. Life admin by-hand: the skip is said as a loose grey sentence under the title ("Skipped this week's life admin hour · Sun 25 Oct is / free again") with no Undo. Reading and People by-hand both show an Undo pill. The same fact is repeated in The hour's row ("Skipped · the hour is free again"). (med; real) — life-admin/cover-dark-by-hand
2. Two gold things after an add: the filled gold + Add plus gold "Undo" text in the confirmation line (med; rule) — reading/cover-dark-reading-by-hand, people/cover-dark-people-by-hand
3. Tile labels change colour with no reason: "Priya's birthday", "due or to chase" and "overdue" are white, while "people", "jobs waiting" and "to the hour" beside them are grey (low-med; rule) — people/cover-dark-many, cover-light-many, inner-dark-many, cover-dark-people-by-hand; life-admin/cover-dark-many, cover-light-many, inner-dark-many, cover-dark-by-hand
4. Empty states say the same thing three times: a header help sentence, "None/Nothing" tiles, then each card repeating it ("None on the go" over "Nothing on the go"; "Nothing yet. Type a book…" plus "Tap + Add and pick…"; People's header line plus two "…show here" lines) (med; rule 2) — reading/cover-dark-empty, inner-dark-empty; people/cover-dark-empty, inner-dark-empty; reading/cover-dark-one (None tiles)
5. Kids' chores sheet: "Tidy room · done today" still floats outside any card under the add field, and the chore count is given three times (the W dot, "1 this week", "1 chore done") (med; rule 3/2) — kids/cover-dark-chores-sheet
6. Confirmation lines wrap with a lone word or mid-name: "…Lend the / ladder", "…by Andy / Weir · up next" (low-med; real) — people/cover-dark-people-by-hand, reading/cover-dark-reading-by-hand
7. Kids' ⓘ is down from 12 lines to 7 but is still two paragraphs. Its card sits about 10 px above the "Sizes for Alex and Sam…" line (low-med; rule 5) — kids/cover-dark-help
8. Numbers repeated: Reading's "0 of 12" appears in the tile and twice in the goal row ("Read 12 books…", "0 of 12"). Life admin by-hand's "11 days" is on both the tile and the Sun 1 Nov row (low; rule 2) — reading/cover-dark-many, cover-light-many, cover-dark-reading-by-hand; life-admin/cover-dark-by-hand
9. People: Coming up lists Sam (3 Nov), but Everyone's first five go Alex 31 Oct → Grandma Rose 6 Nov with no Sam. The two lists sort differently, or Sam is only in Coming up (low; unsure) — people/cover-dark-many, cover-light-many
10. Early wraps with room to spare: "Home insurance for the flat / and its contents" (a trailing column is reserved even when the row has no right label), "No school · Half term · until / Fri 30 Oct", and the Kids and Life admin empty cards breaking ~150 px short (low; real) — life-admin/cover-dark-many, cover-light-many, cover-dark-by-hand, cover-dark-empty; kids/cover-dark-many (+ all Kids covers), kids/cover-dark-empty
11. The third tile changes meaning between shots ("finished lately" vs "books this year") and wraps to 3 lines. The Kids tiles are all 3 lines too ("thing in / 7 days"), and Kids "one" still says "1 of 1 sizes kept" (low; rule 2) — reading/cover-dark-many vs cover-dark-one; kids/cover-dark-one
12. Mixed units in one column: "11 days" next to "3 wks" / "2 wks" (low; real) — kids/cover-dark-many, cover-dark-kids-by-hand-fee
13. Kids by-hand shots show the change (Alex "Shoes 1", Tennis, £6) with no confirmation line, unlike the Reading/People by-hand shots. By design per AdminPlacesScreensTest.kt:584–654 (one change a shot), but there is nothing for a user to undo from the page (low; unsure) — kids/cover-dark-kids-by-hand*, life-admin/cover-dark-by-hand
Last week: A8/C19-8 Kids by-hand £6 fixed (now one change a shot, AdminPlacesScreensTest.kt:584). C19-1 Life admin hour fixed (now moved off Priya's birthday and off Sat 31 Oct · Seville, onto Sun 1 Nov). C19-10 Kids ⓘ partly (12 → 7 lines). C19-9 chores sheet still loose. C19-11/12 empty and header repeats still. C19-17 undo lines mid-name still. C19-18 "1 of 1 sizes kept" still. C19-19 Half term wrap still. A15 Close is white on all four areas, one gold on the main pages (by-hand Undo excepted).
Layout review: open-Fold Reading/People/Life admin/Kids are stretched single full-width columns with big empty right halves on the empty states (#63).

### g23-gifts-facts-emergency (30 of 30)
1. Emergency by-hand still shows four changes in one shot with no line saying what changed: school office 960456 → 960457, Dentist added, Birth certificates added, Breakdown cover added. Tiles go 3/2/2 → 4/3/3. Facts and Gifts were split to one change per shot last week; Emergency wasn't (`KeptPlacesScreensTest.kt:724–788`) (med; fixture) — emergency/cover-dark-emergency-by-hand vs cover-dark-many
2. Gifts by-hand and by-hand-sorted show no line saying what changed, unlike by-hand-added ("Added Jordan's birthday · …"). So by-hand reads as fixture drift: "3 gift ideas noted" and Alex's "Ideas: … +2 more", where many has 2 and "+1 more". The test adds a bike helmet there (`PlansPlacesScreensTest.kt:522`), but nothing on screen says so (low-med; fixture/real) — gifts/cover-dark-gifts-by-hand, -sorted, cover-dark-many
3. Gifts sorted row says it twice: "Gift sorted" under the name and "✓ sorted" on the right (low; rule 2) — gifts/cover-dark-gifts-by-hand-sorted
4. Emergency "one" tiles use mixed wording and leave a lone word: "Nothing / placed yet" next to "No / key accounts / yet", with "yet" alone on line 3. Each empty section is now said two ways, tile plus a hint card, down from three (low; rule) — emergency/cover-dark-one
5. Empty-tile wording differs across sibling pages: "No ideas / noted yet" (Gifts), "No / facts kept / from AI" (Facts), "Nothing / placed yet" (Emergency) (low; rule) — gifts/cover-dark-one, facts/cover-dark-one, emergency/cover-dark-one
6. Tile label colour differs: on Gifts the first two labels are white and "gift ideas noted" is grey; every Facts and Emergency label is grey (low; rule) — gifts/cover-dark-many, cover-light-many, inner-dark-many
7. When "See all ›" appears, the "Birthdays and / anniversaries" header wraps to two lines, with the count chip floating between (low; real) — gifts/cover-dark-gifts-by-hand-added
8. Emergency help still breaks early with room to spare: "One page your partner can open from / their family page…" and "where they're / kept instead." (low; real) — emergency/cover-dark-help
9. Add sheet hints break mid-example: "e.g. GP: Dr / Patel, 01632 123456". Also, the example GP number 01632 123456 differs from the card's GP, 01632 960123, which sits right behind the sheet (low; unsure) — emergency/cover-dark-add-refused, cover-dark-empty
10. Places still start lower-case ("the grey box file in the loft…", "filing cabinet, green folder", "study desk, top drawer") next to capitalised names (low; fixture) — emergency/cover-dark-many, -by-hand, cover-light-many
11. Mixed quotes in the refusal line: straight apostrophe in "they're" next to curly “Passwords: in the family password manager”. Unsure whether "they're" is a straight quote (low; unsure) — emergency/cover-dark-add-refused
12. Loose status lines sit outside cards above the tiles ("Updated Car reg", "Added Bin day to Home and utilities", "Added Jordan's birthday · …") (low; rule 3) — facts/*-by-hand*, gifts/cover-dark-gifts-by-hand-added
Checked: each screen has one gold thing (+ Add, the empty-state button, or the sheet's Copy). Light cards have visible edges. Gift order-by dates, "in N days", "turns N", the 303 days to the anniversary and Fri 20 Aug 2027 all agree. Facts tiles add up (6/5/1 → 7/6/1 → 7/5/2). Alex's shoe size 13 matches the Gifts idea.
Last week: g20 1, edit sheets: fixed. The field shows the value, and Save appears once the text changes (`EmergencyPane.kt:194–199`). g20 2, "None / … yet" tiles: partly (see 4, 5). g20 3, Emergency "one" three ways: partly, now two. g20 8, help breaks: still. g20 10, empty promises: fixed, one line and one button. g20 11, lower-case places: still. g20 12, Facts by-hand: fixed, one change a shot. g20 13, quotes: unsure. g20 14 and g19 15, ⓘ plus + Add gold: fixed, the ⓘ is grey. g19 4, "Order-by day passed": not in these shots. g19 5, Gifts by-hand swaps: fixed, but see 2. g19 6, "…la…" cut: gone. g19 7, Close gold: fixed, white. g19 12, headers repeat tiles: not seen now. Emergency by-hand split: still (see 1).
Layout review: the open-Fold Gifts, Facts and Emergency are still stretched single columns, with the "many" pages' tiles each ~620 px wide and the empty pages a one-line card over black (#63).

### g24-dinners-date-night-car (31 of 31)
1. Car's timer examples say "2 hours, until 15:30" and "(15:30, 6pm)" at about 17:15 (parked 16:50, 25 min ago). The example time is in the past. This is A6 and is still there (med; real/fixture) — car/cover-dark-add-refused
2. Dinners' day and favourite pickers don't show which days or dinners are taken. "Tonight" offers Chilli and Fish pie, which are already on Tomorrow and Fri. Pasta bake's "Plan it for" shows all 7 days the same way. Still there from g20 5 (med; real) — dinners/cover-dark-day-sheet, cover-dark-favourite-sheet
3. Date night's by-hand tile "Not yet / to book · a / week before" leaves a lone "a" at a line end. "Not yet / to book" is still wordy (g21 6) (low-med; rule) — date-night/cover-dark-date-night-by-hand
4. The refused sheets say their hint twice. Dinners: "Its name, a colon, then its ingredients, e.g. Chilli: mince, beans, rice" sits above an orange line with the same words and example. Car: the timer row's examples are repeated in the error (low; rule 2) — dinners/cover-dark-add-refused, car/cover-dark-add-refused
5. Dinners "one" tiles still read as words, not numbers: "None / planned / this week" and "None / to add / to shopping". The sibling shots say "3 of 7" and "12" (A8 partly fixed) (low-med; rule) — dinners/cover-dark-one
6. Dinners says "12 to add to shopping" in the tile, then "Add 12 ingredients to shopping" in the card, then again on the sheet's gold button (A9 rest) (low; rule) — dinners/cover-dark-many, cover-dark-shopping-sheet, cover-light-many, inner-dark-many
7. Car's parked sheet uses three action styles: gold "Find my car", white "Photo of the bay", grey "Drove off". Its rows are indented about 36 px more than its title, and "Level 3 · Row F" appears twice (heading and field) (low; real) — car/cover-dark-parked-sheet
8. Car still has two section styles: an uppercase "PARKING TIMER" label next to carded headings. On the cover, "Stop timer" sits alone about 70 px under the chips; on the open Fold it shares their row (C11) (low; rule) — car/cover-dark-many, cover-dark-one, cover-light-many, cover-dark-by-hand
9. Car "many" shows "Parked 2" (Golf and van) under one "Find my car ›". The tile reads "18:50 / The Golf, paid until" (C10) (low; real) — car/cover-dark-many, cover-light-many, inner-dark-many
10. Dinners by-hand's toast says only "Added Leek soup", but the shot also plans Pasta bake on Sat 24 Oct (3→4 of 7, 12→15). The test does this on purpose (LifePlacesScreensTest.kt:517–597), but the shot shows two changes behind one line. The totals do add up (low; fixture) — dinners/cover-dark-dinners-by-hand
11. Date night "many": the right-hand column mixes states ("Skipped", "Booked", "Booked") with a countdown ("6 wks"). The tile's "2 wks" has no matching row figure. The light tile's subtitle "to date night" is white in "one" but grey in "many" (low; unsure) — date-night/cover-dark-many, cover-dark-one, cover-light-many
12. Car by-hand: "Close" is cut at the top edge. The Bluetooth sheet's "When the car switches off…" sentence sits loose outside a card (low; real) — car/cover-dark-by-hand, cover-dark-bluetooth-sheet
Checked clean: dates (today Wed 21 Oct: 3 wks to 12 Nov, 3 days to 24 Oct, 10 days to 31 Oct, 2 wks to 6 Nov), Dinners shopping math (13−1=12; 16−1=15; the sheet lists 12), car timers (1 h 35 / 1 h 50 left), one gold per page, light card edges.
Last week: fixed: A2 Car bay field (filled) and Date night "Booked" pill ("not booked yet" + Mark as booked); A11 lone "None" (now in a list card); A8 empties all one card + one button; A9 Date night's Friday line said once. Partly: A8 Dinners "None" tiles; A12 Car help now behind ⓘ. Still there: A6 timer example in the past; A9 Dinners tile vs row; C21 6, 10, 11, 12 (by-hand Close cut); g20 5 pickers.
Layout review: the open-Fold Dinners, Date night and Car pages are stretched single columns with a big empty area under the empty cards (#63); the two Closes (page and sheet) on every sheet.

### g25-bins-appointments-vault (26 of 26)
1. (med; rule) Vault doesn't use the same page layout as Bins and Appointments. It has caps labels (DOCUMENTS, EXPORT EVERYTHING) and a bare count line ("6 documents · 1 to renew", "2 documents · next to run out: / Railcard, May 2027") outside any card, where the other two have tiles and titled cards. The count line is also worded differently in each state. — vault/cover-dark-many, cover-light-many, cover-dark-by-hand, cover-dark-one, inner-dark-many
2. (med; rule) Vault empty is a loose "No documents yet." under DOCUMENTS, with no card and no add button in the body. Bins and Appointments empty each show a card with "Add a bin" or "Add an appointment". (The old disabled Export is gone.) — vault/cover-dark-empty, inner-dark-empty
3. (med; real) The Bins reminder time disagrees: 17:00 behind the Council's dates sheet, 19:00 on every other shot and in the reminder sheet. Either the by-hand shot changes two things or the fixture slipped. — bins/cover-dark-bins-by-hand vs cover-dark-many, cover-dark-reminder-sheet
4. (med; rule) Vault by-hand: the just-added line "Added Railcard · expires Mon 31 May 2027 · Navilife reminds you from Mon 17 May 2027" is now inside the card, but it repeats the "Expires Mon 31 May 2027" line just above it. — vault/cover-dark-by-hand
5. (med; real) Small pills about 31–32 dp tall (under 48 dp): the Bins sheet's Remove, Vault's Add a copy and Remove, and the reminder time chips. Both Removes are grey and look disabled, not destructive. — bins/cover-dark-bin-sheet, cover-dark-reminder-sheet; vault/cover-dark-by-hand
6. (low-med; rule) Bins says the same thing twice. The "Fri 23 Oct / Garden waste" tile repeats the first row (in "one", the only row). The "No one-offs to come" tile sits over a One-offs card that has only "Tap + Add and pick 'A one-off'". — bins/cover-dark-many, cover-dark-one, cover-light-many, inner-dark-many
7. (low-med; rule) Help written into rows: "Council's dates / Your own days. Tap here to use the council's dates." and the One-offs instruction. The ⓘ panel is 3 paragraphs and about 14 lines. — bins/cover-dark-many, cover-dark-help
8. (low; real) Lone word "before" on its own line in the Reminder row ("A heads-up at this time the evening / before"), with room to spare. — bins/cover-dark-many, cover-dark-one, cover-light-many
9. (low; rule) Appointments "one" has tiles "None / booked" and "None / kept up with", the empty-tile pattern flagged last week. — appointments/cover-dark-one
10. (low; rule) Appointments by-hand: a loose line "Physio noted · next due Jan 2027" under the title, outside any card. It pushes the tiles down. — appointments/cover-dark-appointments-by-hand
11. (low; unsure) "kept up with" leaves out the overdue Dentist (4 of 5 items in many, 5 of 6 in by-hand). That's consistent across shots, but the label doesn't say so. Only Next due has a count chip. — appointments/cover-dark-many, cover-dark-appointments-by-hand
12. (low; rule) Heavier weight on status text, not actions: "Overdue 9 days" bold, and Vault's white "Renew now · expires in 3 weeks" ("expires" said twice in one card). The first Appointments tile label is white, the others grey. — appointments/*-many; vault/*-many
13. (low; rule) Vault rows use different forms: "Insurance · expires…" and "Passport · expires…" vs a bare "Expires…" on Driving licence, Railcard and Passport. — vault/cover-dark-many, cover-light-many
14. (low; real) Errors and sheets differ between areas. Bins' refused error is orange and its sheet has no Add button. Vault's is pink-red with an Add. The Bins add sheet highlights "A bin" as a card but not the other two options. — bins/cover-dark-add-refused, vault/cover-dark-add-refused
Checked: all weekdays are correct. "Today" works out to about Wed 21 Oct in all three areas (13 days to 3 Nov, 3 weeks to 12 Nov, 5 weeks to 1 Dec). Light cards have visible edges. One gold thing per page.
Last week: A15 Appointments' gold Close is fixed. A8 is fixed: Bins empty has its add button, Appointments shows "Overdue 9 days", and Vault empty no longer has the export text or disabled button. g21 16 (Christmas example given two ways) is fixed. g21 15 (Appointments header repeating the tile) is fixed except the by-hand line. g21 13/14 (Bins help and tiles) are still there. g22 8 (Vault by-hand loose line) is partly fixed. g22 10 and 13 (Vault row forms, ~32 dp pills) are still there.
Layout review: the open-Fold Bins, Appointments and Vault are stretched single columns with rows spread edge to edge (#63).

### g26-leave-countdowns-errands (25 of 25)
1. (med; real) Refused-input sheets still disagree with each other. Leave's error is orange, with Add on the left and Close at the bottom right. Countdowns' error is red, with Close and Add on one row at the bottom right, and its 3-line help paragraph still sits under the error. — leave/cover-dark-add-refused, countdowns/cover-dark-add-refused
2. (med; rule) Event titles are heavier than regular weight on Countdowns: "Priya's birthday" and "Christmas" in Next up, and every tile name ("Half term", "Seville", "Holiday"). — countdowns/cover-dark-many, cover-light-many, cover-dark-christmas, cover-dark-by-hand
3. (low-med; real) Countdowns' ring has no readable scale. 3 days draws a full ring and 65 days draws about 90%, so the ring says nothing. — countdowns/cover-dark-many vs cover-dark-christmas, cover-dark-info
4. (low-med; rule) Leave's header "13 of 25 days booked · 13 to come" still says again what the tiles below it show (12 days left). — leave/cover-dark-many, cover-light-many, inner-dark-many, cover-dark-one
5. (low; rule) Leave's tile labels mix two inks. "days left" is grey, while "to your next leave" and "holidays to book" are white (PageTile's emphasis flag, which looks deliberate but reads as inconsistent). In "one", "None / to book" loses the word "holidays". — leave/cover-dark-many, cover-dark-one
6. (low; real) Help sits in a sentence in the empty states, not behind the ⓘ: Leave's "Nothing booked yet. Type each stretch…" and Errands' 3-line "No errands yet. Add a place once… Tesco: milk, batteries…". — leave/cover-dark-empty, inner-dark-empty, errands/cover-dark-empty, inner-dark-empty
7. (low; real) A lone word wraps onto its own line on the cover: "return the / parcel" (Post office), "Grandma Rose's / birthday" (which also makes that tile taller than its neighbour). — errands/cover-dark-many, cover-light-many, cover-dark-errands-by-hand, countdowns/cover-dark-many
8. (low; real) "The rest this leave year" under Spain's Mon 4 Jan row is unclear, and the open Fold prints it in lowercase after a "·". Better: "7 more days this year" or similar. — leave/cover-dark-many, inner-dark-many, cover-dark-help
9. (low; rule) Statuses are bold white like actions: "next week", "Book soon". Errands' near-me row shows a bare white "Off" with no switch or chevron. — leave/cover-dark-many, cover-dark-leave-by-hand, errands/*-many, cover-dark-one
10. (low; real) "Booked" and "Waiting" lose their count chip when there is one row, but have one everywhere else. — leave/cover-dark-one, errands/cover-dark-one
11. (low; real) Countdowns by-hand repeats the new item twice: the "Added Holiday · Sat 13 Feb · 115 days to go" line, then the tile itself. The lone half-width tile leaves an empty slot beside it. — countdowns/cover-dark-by-hand
12. (low; unsure) Leave by-hand changes two things, booking 1 half-term day and adding Mon 16 Nov. The test says this is on purpose (KeptPlacesScreensTest.kt:667–687), but it is shot scrolled, so the header and tiles that should change (13→15 days, 6→5 days) are out of view. — leave/cover-dark-leave-by-hand
Checked: every leave and countdown date matches its weekday in 2026/27 with today Wed 21 Oct. Days and counts add up: 4+1+8=13, 25−13=12, 65/115/255 days, 2+3+1=6 errands over 3 places, and the by-hand shot shows 7 over 4. One gold item per screen; light cards have visible edges.
Last week (g22): Leave's refused sheet now has Add (fixed), but the two error styles still differ (still). Allowance sheet: the repeating sentence is gone (fixed), still no Done (still). "No / holidays / to book" tile: now "None / to book" (partly). "Booked" with no count in "one": still. Spain's next-year day: now in its sheet as "1 day more in the next leave year" (fixed). Countdowns add sheet's error plus help and the ring scale: still. Leave empty help: still. Header repeating the tiles: still. Scrolled shots hiding the header: still (allowance-sheet, leave-by-hand).
Layout review: on the open Fold, the Leave and Errands empty pages are one stretched card with about 1000 px empty below (#63).

