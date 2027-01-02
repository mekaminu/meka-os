# Type pass, January 2027

Meka, 2027-01-01 10:46: "some text looks too big for tasks and when I go into Ask some kinds of text are not
consistent… make this aesthetically lovely." This is the audit (step 1 of the item on the build board) and the plan
the slices follow. Read from the code on 2027-01-01 (the folded Fold's sizes in sp; the Mac's in pt from `macSize`).

## The scale we are aiming at

The approved Navilife look (`docs/design/look/Main.dc.html`, "Type · seven steps instead of sixteen"):

| Step | Fold / Mac | For | Weight |
|---|---|---|---|
| Display | 28 / 22 | the greeting | bold |
| Title | 20 / 16 | a page, a sheet, Up next | bold |
| Heading | 17 / 14 | a card's title | bold (the lightest step that may be) |
| Body | 16 / 13 | tasks, events, any row | regular |
| Meta | 14 / 12 | the line under a row, a row's value | regular |
| Caption | 13 / 11 | footnotes | regular |
| Label | 11 / 10, caps | a section's label | semibold |

Plus the figure style (big numbers in tiles, tabular) and the bedside clock.

## What the apps draw today

`design/tokens/tokens.json` has 17 text tokens at 11 sizes (96, 34, 26, 24, 22, 19, 17, 16, 15, 13, 12) and four
weights (300, 400, 500, 600). Every text already uses a token (`design/type-check.mjs` has enforced that since
October), so nothing is ad hoc; the problem is which token is used for which kind of text. Uses across the Fold's
code: caption 1186, itemMeta 588, body 474, itemTitle 117, sectionLabel 106, micro 98, metaStrong 97,
captionStrong 73, greeting 50, nowTitle 32, taskTitle 19, upNextCardTitle 13, upNextTitle 8, cardLabel 7,
eventTitle 6, greetingCompact 5, clock 4.

## Where it strays

**Tasks (Meka's first point).**
- A task's sheet drew its setting rows (When, Remind me, Repeat) in `itemTitle`, 19 sp medium: bigger and heavier
  than the 16 sp task row you tap to open it, and beside Notes, Checklist, Tag and Goal, which are 12 sp small-caps
  labels. Two kinds of heading in one sheet. Same on the Mac (15 pt medium against 13 pt rows).
- The sheet's title (the task's name) was `upNextTitle`, 26 sp, on Today's sheet; the Day list's own task sheet drew
  the same name at 19 sp medium. Two sizes for the same title, both off the look's Title step.
- Rows that are tasks in all but name were `itemTitle` 19 sp medium: Plan my day's rows, the habits in Needs you
  → Meanwhile, the habits on Goals (Fold and Mac), the "Edited on two devices" choices. (Goals' habit cards stay
  for the Goals slice: at 16 sp their week-dots row falls under its 48 dp tap, so the card's layout moves with them.)
- The Day list's page title is `greeting` (34 sp) on the Fold and `upNextTitle` (20 pt) on the Mac; the board
  column's name inside it was 19 sp medium.

**Today's cards.** A card's title is `itemTitle` (19 sp medium) on most Today cards (appointment, date night, motion,
school cover, request, goals today, triage chats, the morning brief) but `upNextCardTitle` (17 sp bold) on Up next,
Money and renewals: two sizes and two weights for the same role.

**Ask (Meka's second point).**
- *Page titles:* 17 of Ask's pages title themselves with `greeting` (34 sp; the Life page's header shrinks from 34
  to 19 to fit), 16 with `nowTitle` (22) or `upNextTitle` (26). Three sizes for "the page's name". The Mac uses
  `upNextTitle` (20 pt) throughout.
- *Rows:* Ask's hub rows are `itemMeta` (15 sp) with a `caption` line under them; the rows inside its pages are
  `body` (17 sp, e.g. Settings → Tags) or `itemTitle` (19 sp medium, e.g. Leave, Money's plan blocks, Working on);
  task rows elsewhere are 16. Three sizes for "a row".
- *Card titles* on the Life page are `itemTitle` (19 sp medium).
- *Lines under a row* are `caption` (13) in the hub but `itemMeta` (15) in most pages.

**Across the app.**
- Meta is 15 sp; the look says 14. Body is 17; the look says 16. Labels are 12; the look says 11. The greeting is 34;
  the look says 28.
- Two label styles: `sectionLabel` (semibold, 0.08 em) and `cardLabel` (regular, 0.14 em, Money's mockup).
- `itemTitle`'s medium (500) is a weight the look doesn't have; filled buttons (Apply plan, Shut down the day,
  Connect) use it too.

## The roles and the plan

Two role tokens were added in slice 1, each equal to a step of the look: **`rowTitle`** (Body: 16 sp / 13 pt,
regular) for the title of anything you act on or set, and **`cardTitle`** (Heading: 17 sp / 14 pt, semibold) for a
card's title. A sheet's title is `nowTitle` until the Title step gets its own role. The old `itemTitle` (19 medium)
and `upNextTitle` (26) are retired page by page.

1. **Slice 1 (landed 2027-01-01):** tasks. A task sheet's When, Remind me and Repeat rows are row titles with their
   value in meta; the sheet's title is 22 sp on both task sheets (was 26 and 19); Plan my day's rows, Meanwhile's
   habits and the Edited-on-two-devices choices are row titles; the Day list's board column is a card
   title. Fold and Mac. `design/type-check.mjs` now fails the build if `itemTitle` or `upNextTitle` comes back on
   these pages (`ROLE_PAGES`; a figure or glyph says `type: ok`), and `TaskSheetTypeTest` asserts the sheet's rows.
2. **Slice 2 (landed 2027-01-01):** Today's cards. Every card's title is `cardTitle` (17 sp / 14 pt bold): the
   appointment, date night, motion, school cover, request, goals today, chats, morning brief, shut down, connect and
   Habits cards on the Fold; goals today, Habits, fasting, request, chats, motion, morning brief and shut down on the
   Mac (Up next, Money and renewals already drew the same step). The morning brief's rows (waiting for, headlines,
   needs attention) are `rowTitle`; the brief's and shut down's sheet titles on the Mac `nowTitle`. Left on purpose,
   marked `type: ok`: buttons (slice 4), glyphs, the all-clear line and the brief's greeting (page titles, slice 3).
   The swipe stack's big title (`DecisionStack`, 26 sp) stays for slice 4's eye. These files join `ROLE_PAGES`;
   `TodayCardTypeTest` asserts two cards.
3. **Slice 3a (landed 2027-01-01):** Ask's page titles. A third role token, **`pageTitle`**: 28 sp bold on the Fold,
   as the approved Ask hub, Life page and Health mockups draw a page's name (`docs/design/look/AskHub`, `LifePage`,
   `HealthSettings`: 28px 700), and 22 pt semibold on the Mac, as `MacLook` draws it (the generator now takes a
   token's `macWeight`). The shared Life page header (every Life page, the Ask hub, Lists, Activity, Notifications,
   Your data, Mail, News, Calendars) and the pages that draw their own title (About you, What Navilife may do,
   Health, Money, a new routine, Settings, Setup, Spend plans, a train-time page, Watch, Week ahead, Goals, Habits,
   Health Connect's privacy page) use it; on the Mac the Life page header, Ask, Goals, Habits and every Ask sheet's
   title. A long title still steps down on one line, now from 28 to 17 at the least, then wraps. The type check fails
   a page title under Ask or Goals that isn't `pageTitle` (the Fold's `sharedTitleInPane` title, a Mac sheet's first
   text); `AskPageTitleTypeTest` asserts a Life page and Settings. Left: the big Money and countdown figures (slice
   4's figure style), Today's brief and shut down titles and the Work pages (slice 5).
   **Slice 3b (landed 2027-01-01):** Ask's rows. Every Life card's title is `cardTitle` (was 19 sp medium / 15 pt), its
   rows' names `rowTitle` (were body, 17 / 13) with the line under each and its day in `itemMeta` / `metaStrong` (were
   caption, 13 / 11); the hub's Settings rows (and Navilife's AI and Appearance) `rowTitle` with an `itemMeta` line
   (were 15 / 13), a Settings box's title `cardTitle`; the Add sheet's choices `rowTitle` over `itemMeta`. Inside the
   pages: card titles (Working on's jobs, a booking call, School, Money's ideas, a routine's running step, a train-time
   page's headings, the recovery key's two) `cardTitle`; on the Mac every row's detail sheet names itself `nowTitle`
   (was 20 pt), as the Fold's `LifeSheet` does, popovers' titles `cardTitle`, Tags' and Team's rows `rowTitle`. Left
   on purpose, marked `type: ok`: figures and steppers (Money's totals and balances, Team's tiles, Leave's steppers,
   Countdowns' numbers) and filled buttons, both slice 4. The type check's `ROLE_DIRS` now covers every file under
   Ask on both apps; `AskRowTypeTest` asserts a Life card. Rows still in `body` (17) inside single pages become the
   look's 16 when slice 4 sets body to the Body step. Goals' habit cards stay for slice 5 with Goals.
4. **Slice 4:** the token values to the look's numbers (meta 14, body 16, label 11, greeting 28), one label style,
   buttons off `itemTitle`, then `itemTitle` retired. This changes every page at once, so it goes with before/after
   shots for Meka's eye (board: Needs Meka) before it lands.
5. **Slice 5:** the open Fold and the Mac checked page by page against the same roles.
   **Slice 5a (landed 2027-01-01):** Goals on both apps. A habit's name, a goal's milestones, a goal's today rows, Plan my
   goals' rows (a goal in it `cardTitle`), the add rows and Top priorities' rows are `rowTitle`; a goal card's title,
   fasting's tile, stage and done line, a study course, a session card and the priority picker's heading `cardTitle`.
   Marked `type: ok` for slice 4: Top priorities' numbers and the fast's end time (figures), fasting's › (a glyph) and
   the Mac's menu and offer buttons. `ROLE_DIRS` covers `android/goals` and `MekaOS/Goals`; `GoalsTypeTest`.
   **Slice 5b (landed 2027-01-01):** Work mode on both apps. Work mode's and While you were at work's page titles are
   `pageTitle` (were `greeting` 34 sp on the Fold, `upNextTitle` 20 pt on the Mac); the after-work card's title
   `cardTitle`; a caller's name, Obi on calls' row (its line `itemMeta`), the call switches, the work day's days, the
   shade's chats, Discord's channels and alert rows `rowTitle`; the Mac's spam and Work rules info sheets `nowTitle`.
   Marked `type: ok` for slice 4: the time stepper's figure and Work mode's pill buttons. `ROLE_DIRS` and the page
   title check cover `android/work` and `MekaOS/Work`; `WorkTypeTest`.
   **Slice 5c part 1 (landed 2027-01-01):** Calendar's own pages on both apps. The Agenda ("Calendar"), Add event and
   Plan your week are `pageTitle` (were `greeting` 34 sp on the Fold; `greeting` 26 pt and `upNextTitle` 20 pt on the
   Mac); an event's sheet title and the typed event title `nowTitle` as a task's sheet; the Agenda's day headings, the
   week's title and the Mac's Calendar help title `cardTitle` (were `itemTitle`), Free `rowTitle`. Marked `type: ok`
   for slice 4: a day's number, the start time, a match score (figures), the time steppers (glyphs), Join and Next /
   Accept (filled buttons). The Week board's files (`BoardCards`, `FoldedBoard`, `DayListBoard`, `BoardTimelineView`,
   `CalendarWeekView`) keep their fitted steps for slice 4. The four pages on each app join `ROLE_PAGES`;
   `CalendarTypeTest`. Left: the rest of the open Fold (Review, News, Mail, Search, Lists, Notifications, Your data).
   **Slice 5c part 2 (landed 2027-01-01):** Review, Search, Lists, News, Mail, Notifications and Your data on both apps.
   Review and Search name themselves `pageTitle` (were `greeting` 34 sp / 26 pt on Review, 34 sp / `upNextTitle` 20 pt
   on Search; the Mac's News placeholder too); the week's title, the review card in Today, the recovery key's rows and
   Your data's count `cardTitle`; a habit's, a goal's, a balance area's and a reflection's name, a list's row, a search
   match and the Mac's Vault rows `rowTitle`; an opened story's headline (was 34 sp / 20 pt), a renewal's edit sheet and
   an opened Vault copy `nowTitle`; the Mac's drafts ⓘ popover `cardTitle`. Marked `type: ok` for slice 4: Review's
   figures and its reviewed mark, the week's ‹ ›, a news tile's initial, Notifications' stepper time and the filled
   buttons (Done reviewing, Save, Read full story, Try again, Connect, Export). `ROLE_DIRS` covers those folders on both
   apps (and the Mac's `NewsSheet` and `MailNeedsView` join `ROLE_PAGES`); `SearchTypeTest`. Left for slice 5: the
   pages under Today not yet on roles (Needs you's stack and junk review, Calendars, archived mail, the day ring, wake,
   Shop mode), capture and the alarm, each a small slice.
   **Slice 5d part 1 (landed 2027-01-02):** Needs you on both apps. The page's name is `pageTitle` (was `greeting`, 34 sp
   on the Fold and 26 pt on the Mac; the approved Needs you mockup draws it 26 bold), as is the junk review's (was
   `greeting` 34 sp / `upNextTitle` 20 pt); a decision stack card's title `nowTitle`, as a sheet's (was `upNextTitle`,
   26 sp / 20 pt); the junk review's senders and the mail it sends back to the inbox `rowTitle` (were `itemTitle`).
   Marked `type: ok` for slice 4: the stack's swipe label and the review's Approve button (filled buttons).
   `ROLE_PAGES` gains `NeedsYouRoute`, `NeedsYouLook`, `DecisionStack`, `JunkReviewPane` and the Mac's
   `NeedsYouHeaderView`, `NeedsYouStackView`, `JunkReviewSheet`; `NeedsYouTypeTest`. Left: Calendars, archived mail,
   the day ring, wake, Shop mode, capture and the alarm.
   **Slice 5d part 2 (landed 2027-01-02):** the last pages under Today, capture and the alarm, on both apps. A calendar on
   Calendars is a `rowTitle` (was `itemTitle`, on the Fold's `CalendarsPane` and the Mac's Calendars sheet in
   `TodayView`); archived mail's "Move all to Trash?" confirm titles itself `cardTitle` (was `itemTitle`); Shop mode
   names itself `pageTitle` (was `greeting` 34 sp), its rows stay `nowTitle` on purpose (big text, read at arm's length
   in a shop); capture's "Added" line is a `rowTitle`; the Mac's command bar types in `body`, as the Fold's capture field.
   The day ring's greeting keeps the Display role (`greeting`, 28 in slice 4). Marked `type: ok` for slice 4: the wake
   time (a figure), its ‹ › and capture's and the alarm's round glyphs, the alarm's Snooze and the Mac's Set alarm
   (buttons). `ROLE_PAGES` gains those files on both apps (the Mac's `TodayView` is not yet a role page: its all-clear
   line, "Your day" and the connect card still use the old steps, for slice 4's sweep); `ShopModeTypeTest`. With this,
   every page on both apps is on the roles except the Week board's fitted files and `TodayView`'s three lines; what is
   left is slice 4.

   **Slice 5e (landed 2027-01-02):** the Mac's `TodayView` joins `ROLE_PAGES`. Plan my day's "Your day" names itself
   `pageTitle` on both apps (the Mac's sheet was `upNextTitle` 20 pt; the Fold's `PlanPane` was `greeting` 34 sp, as
   Needs you and Shop mode were before slice 5d); the Mac's "Connect this Mac" card titles itself `cardTitle`, as the
   Fold's `ConnectCard`; the all-clear line keeps `upNextTitle` as a display line, `type: ok`, as on the Fold. The
   type check's self-test gains the connect card both ways. Only the Week board's fitted files stay off the roles.

Screenshots: the build container can't run the Android screenshot tests (no Gradle distribution download), so each
slice's shots come from CI's screen tests; slice 4's before/after set is the one for Meka.

**Slice 4 part 1 (landed 2027-01-02): the before/after set.** `tokens.json` gives each token slice 4 moves a `look`
value (itemMeta and metaStrong 14, body 16, sectionLabel 11, cardLabel as sectionLabel: 11 semibold 0.08 em, greeting
28 bold, itemTitle 16 semibold as the look's filled button). The generator keeps both styles and `MekaType` returns the
look's only while `TypeLook.preview` is on; the app never sets it, the screen tests do: Today's and Ask's full-day
shots on the cover and inner screens, saved as `look-cover-dark-many` and `look-inner-dark-many` beside the current
`cover-dark-many` and `inner-dark-many` (shot only, not judged). On Meka's yes (board: Needs Meka #67), part 2 moves
the values for real on both apps (the Mac: label 10, greeting 22), takes buttons off `itemTitle`, retires it and lets
every readable check run on the new sizes.

**Slice 4 part 2a (landed 2027-01-02, after Meka's yes at 13:42): the look's sizes are the app's.** `tokens.json`
holds the approved values as the tokens' own (no `look` copies left): itemMeta and metaStrong 14 (Mac 12), body 16
(Mac 13), sectionLabel and cardLabel one label style at 11 semibold, 0.08 em (Mac 10, as MacLook draws its labels),
greeting 28 bold (Mac 22 semibold), itemTitle 16 semibold (Mac 13 semibold, MacLook's button). The preview switch
(`TypeLook`), its test and the `look-*` shots are gone; every screen test's readable, broken-word and sensible checks
now judge the new sizes on the Fold, the watch shares the tokens, and the Mac's generated `MekaTokens.swift` moves with
them (Mac checked nightly). Left for part 2b: the remaining `itemTitle` call sites (filled buttons, figures, glyphs,
the Week board's fitted steps) move to named roles (a `button` step for buttons; figures keep their own mark), then
`itemTitle` is retired and the type check refuses it.

**Slice 4 part 2b (2027-01-02): itemTitle retired.** Its 80 call sites moved to three named roles with its exact values (16 sp / 13 pt semibold), so nothing on screen moves: `button` (29: filled, outlined, text and menu buttons, the swipe stack's label), `figure` (46: a stepper's value and − / +, times, a day's number, scores, number tiles, balances, glyphs such as ›, + and ✓) and `fittedTitle` (5: the Week board's day, week and move-sheet titles, the Mac's Day list columns, the watch's now card); the `type: ok` notes they carried for slice 4 are gone; `itemTitle` left `tokens.json` and the generated tokens on the Fold, the watch and the Mac, and `design/type-check.mjs` refuses it everywhere, `type: ok` or not (self-test 62 cases); `TodayCardTypeTest` asserts the three roles. Fold, watch and Mac (Mac checked nightly). With it the type pass is done.
