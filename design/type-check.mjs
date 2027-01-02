#!/usr/bin/env node
// Type check (ADR-012 addendum 2026-10-10, Calm Today type pass): every text on both apps takes its size, weight,
// tracking and line height from a MekaType token (design/tokens/tokens.json `type`): no ad-hoc sizes, weights or
// bold. A token may still be copied for its colour or tabular figures (`MekaType.body.copy(color = …)`,
// `fontFeatureSettings = "tnum"`, SwiftUI's `.monospacedDigit()`). A deliberate exception (an icon sized by a font,
// a label that shrinks to fit) says `type: ok` and why on its line. Dependency-free; CI runs it with the token check.
// Usage: node design/type-check.mjs             (lists offences in every app source file; exit 1 if any)
//        node design/type-check.mjs --self-test (the rules against known lines)
import { readFileSync, readdirSync, statSync } from 'node:fs';
import { dirname, join, relative } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const A = 'android/app/src/main/kotlin/os/meka/android/';
const M = 'macos/MekaOS/';
const W = 'wear/app/src/main/kotlin/os/meka/wear/'; // the Galaxy Watch (Galaxy Watch, slice 2)

const KOTLIN = [
  [/\bfontWeight\s*=|\bFontWeight[.(]/g, 'an ad-hoc weight: use a MekaType token (captionStrong, metaStrong, …)'],
  [/\bfontSize\s*=/g, 'an ad-hoc size: use a MekaType token'],
  [/\b(?:letterSpacing|lineHeight)\s*=/g, 'ad-hoc tracking or line height: use a MekaType token'],
  [/\b\d+(?:\.\d+)?\.sp\b/g, 'a literal sp: use a MekaType token'],
  [/(?<![\w.])TextStyle\(/g, 'a hand-built TextStyle: use a MekaType token'],
  [/MaterialTheme\.typography/g, "Material's type scale: use a MekaType token"],
];
const SWIFT = [
  [/\.bold\(\)|\.fontWeight\(/g, 'ad-hoc bold: use a MekaType token (captionStrong, metaStrong, …)'],
  [/MekaType\.\w+\.weight\(/g, 'an ad-hoc weight on a token: use the token with that weight'],
  [/Font\.system\(|\.font\(\.system\(|\.font\(\.custom\(/g, 'an ad-hoc size: use a MekaType token'],
  [/\.font\(\.(?:largeTitle|title|title2|title3|headline|subheadline|body|callout|footnote|caption|caption2)\b/g, "the system's type scale: use a MekaType token"],
];

/** A Compose `Text(`/`BasicText(` call with no style falls back to the platform's default type: name the line. */
function unstyledTexts(text) {
  const out = [];
  const re = /(?<![\w.])(?:Basic)?Text\(/g;
  let m;
  while ((m = re.exec(text))) {
    let i = m.index + m[0].length, depth = 1;
    while (depth && i < text.length) { const c = text[i++]; if (c === '(') depth++; else if (c === ')') depth--; }
    const call = text.slice(m.index, i);
    if (!/\bstyle\s*=/.test(call)) out.push(text.slice(0, m.index).split('\n').length);
  }
  return out;
}

/**
 * Roles (type pass 2027-01, docs/reviews/2027-01-type-pass.md): on the pages the pass has put on the look's seven
 * steps, a row is a rowTitle and a sheet's title a nowTitle; the 26 sp upNextTitle may not
 * come back. A figure or glyph that keeps one says `type: ok` and why. Grows a page at a time.
 */
export const ROLE_PAGES = [
  'today/TaskDetailRows.kt', 'today/RepeatSection.kt', 'today/TaskTitleField.kt', 'today/ChecklistSection.kt',
  'today/PlanPane.kt', 'today/NeedsYouMeanwhileItems.kt', 'today/DayListPane.kt',
  'MekaOS/TaskDetailRows.swift', 'MekaOS/RepeatViews.swift', 'Shell/NeedsYouMeanwhileView.swift', 'Today/DayListSheet.swift',
  // Slice 2: Today's cards (card titles cardTitle, the rows inside them rowTitle).
  'today/TodayRoute.kt', 'today/AppointmentCardView.kt', 'today/DateNightCardView.kt', 'today/MotionCardView.kt',
  'today/SchoolCoverCardView.kt', 'today/GoalsTodayCardView.kt', 'today/TodayHabitsCardView.kt', 'today/RequestCardView.kt',
  'today/TriageCardView.kt', 'today/ConnectCard.kt', 'today/BriefPane.kt', 'today/ShutdownPane.kt',
  'Today/GoalsTodayCardView.swift', 'Today/TodayHabitsCard.swift', 'Today/FastingTodayCard.swift', 'Shell/RequestCardsView.swift',
  'Shell/TriageCardsView.swift', 'DesignSystem/MotionSetting.swift', 'Today/BriefSheet.swift', 'Today/ShutdownSheet.swift',
  // Slice 5c: Calendar's own pages (the Agenda, an event, Add event, Plan your week); the board's files keep their fitted steps.
  'calendar/CalendarRoute.kt', 'calendar/EventDetailPane.kt', 'calendar/AddEventPane.kt', 'calendar/PlanWeekPane.kt',
  'Calendar/CalendarScreen.swift', 'Calendar/EventDetailSheet.swift', 'Calendar/AddEventSheet.swift', 'Calendar/PlanWeekSheet.swift',
  // Slice 5c part 2: the Mac's News and the mail drafts' ⓘ (their Fold pages are whole folders in ROLE_DIRS).
  'Today/NewsSheet.swift', 'Shell/MailNeedsView.swift',
  // Slice 5d part 1: Needs you's page, its decision stack and the junk review (the page's name pageTitle, a stack card's
  // title nowTitle as a sheet's, a sender or rescued mail a rowTitle).
  'today/NeedsYouRoute.kt', 'today/NeedsYouLook.kt', 'today/DecisionStack.kt', 'today/JunkReviewPane.kt',
  'Shell/NeedsYouHeaderView.swift', 'Shell/NeedsYouStackView.swift', 'Shell/JunkReviewSheet.swift',
  // Slice 5d part 2: the last pages under Today (Calendars, archived mail, the day ring, wake, Shop mode), capture and
  // the alarm (a calendar a rowTitle, the trash-all confirm a cardTitle, Shop mode's name pageTitle, a figure, glyph or
  // button `type: ok` for slice 4; the Mac's Calendars sheet lives in TodayView.swift, fixed there, not yet a role page).
  'today/CalendarsPane.kt', 'today/ArchivedAllPane.kt', 'today/ArchivedForYouSection.kt', 'today/DayRingHero.kt',
  'today/WakeSection.kt', 'today/ShopModeScreen.kt', 'capture/CaptureActivity.kt', 'alarm/AlarmActivity.kt',
  'Shell/ArchivedForYouView.swift', 'Today/DayRingView.swift', 'Today/WakeSection.swift', 'Shell/CommandBar.swift',
  'Capture/MacAlarm.swift', 'Capture/QuickAlarmRows.swift',
  // The Mac's Today itself: the all-clear line keeps its display step (`type: ok`, as the Fold's), the Plan my day sheet
  // names itself pageTitle (as the Fold's PlanPane now does) and the connect card's title is a cardTitle.
  'MekaOS/TodayView.swift',
];
/** Slice 3b: every page under Ask, both apps; slice 5a: every page under Goals (Goals, Habits, Fasting, Study) too; slice 5b: Work mode's pages (Ask's rows rowTitle with an itemMeta line, its cards' titles cardTitle). */
export const ROLE_DIRS = [
  /\/android\/ask\//, /MekaOS\/Ask\//, /\/android\/goals\//, /MekaOS\/Goals\//, /\/android\/work\//, /MekaOS\/Work\//,
  // Slice 5c part 2: Review, Lists, Search, News, Mail, Notifications and Your data (with the Vault).
  /\/android\/(?:review|lists|search|news|mail|notify|export)\//, /MekaOS\/(?:Review|Lists|Search|Export)\//,
];
const ROLE_RULE = [/MekaType\.upNextTitle\b/g, "off the look's steps on a role page: a row is MekaType.rowTitle, a card's title cardTitle, a sheet's title nowTitle"];

/**
 * Page titles (type pass slice 3): under Ask and Goals, on both apps, a page's name is MekaType.pageTitle. A page title
 * is the text that travels from Ask's row into the page (`sharedTitleInPane(` on the Fold, on its line or the line after
 * the style) or, on the Mac, a sheet's first Text that appears first (`staggeredAppear(0)`). Any other token there is an offence.
 */
const PAGE_DIRS = [/\/ask\//, /\/goals\//, /\/work\//, /MekaOS\/Ask\//, /MekaOS\/Goals\//, /MekaOS\/Work\//];
function pageTitleOffences(path, lines) {
  if (!PAGE_DIRS.some((re) => re.test(path))) return [];
  const out = [];
  const swift = path.endsWith('.swift');
  // On the Mac a sheet's first Text to appear is its title; later `staggeredAppear(0)` lines are other texts.
  if (swift && !/(?:Sheet|Screen)\.swift$/.test(path)) return out;
  let macTitleSeen = false;
  lines.forEach((line, i) => {
    if (swift) {
      if (macTitleSeen || !/staggeredAppear\(0\)/.test(line) || !/\bText\(/.test(line)) return;
      macTitleSeen = true;
    } else if (!/sharedTitleInPane\(/.test(line)) return;
    for (const n of swift ? [i] : [i, i - 1]) {
      const l = lines[n];
      if (l === undefined || /type: ok/.test(l)) continue;
      const m = /MekaType\.(\w+)/.exec(l);
      if (!m) continue;
      if (m[1] !== 'pageTitle') out.push(`${path}:${n + 1}: a page's title is MekaType.pageTitle (the look's page step), not ${m[1]}\n    ${l.trim()}`);
      break;
    }
  });
  return out;
}

/**
 * Retired tokens (type pass slice 4 part 2b, 2027-01): the old itemTitle step is gone from tokens.json; a button is
 * MekaType.button, a figure or glyph MekaType.figure, the Week board's and the watch's fitted titles MekaType.fittedTitle,
 * a row rowTitle. Refused everywhere, `type: ok` or not, so it never comes back under another page's exception.
 */
const RETIRED = [/MekaType\.itemTitle\b/g, "itemTitle is retired: a button is MekaType.button, a figure or glyph MekaType.figure, a fitted board title MekaType.fittedTitle, a row MekaType.rowTitle"];

/**
 * Today's titles (text pass follow-up, Meka 2027-01-02 21:20): on Today only the greeting is above the card step. The Up
 * next / now card's title is MekaType.cardTitle (it was upNextCardTitle, the same values under another name), and no
 * larger step (nowTitle, upNextTitle) may come back on Today's card files, `type: ok` or not.
 */
export const TODAY_CARD_FILES = ['fold/CoverNow.kt', 'Today/NowCard.swift', 'today/TodayRoute.kt', 'MekaOS/TodayView.swift'];
const TODAY_RULE = [/MekaType\.(?:upNextTitle|upNextCardTitle)\b/g, "on Today only the greeting is above the card step: a card's or Up next's title is MekaType.cardTitle"];
/** The now card itself may not use the sheet step either (TodayView.swift keeps nowTitle for the task detail's title field). */
const NOW_CARD_FILES = ['fold/CoverNow.kt', 'Today/NowCard.swift'];
const NOW_CARD_RULE = [/MekaType\.nowTitle\b/g, "Up next's title is MekaType.cardTitle, two lines at most; nowTitle is for sheet and detail titles"];

export function offences(path, text) {
  const kotlin = path.endsWith('.kt');
  const base = kotlin ? KOTLIN : path.endsWith('.swift') ? SWIFT : [];
  const rules = ROLE_PAGES.some((p) => path.endsWith(p)) || ROLE_DIRS.some((re) => re.test(path)) ? [...base, ROLE_RULE] : base;
  const out = [];
  const lines = text.split('\n');
  lines.forEach((line, i) => {
    RETIRED[0].lastIndex = 0;
    if (!/^\s*import\s/.test(line) && RETIRED[0].test(line)) { out.push(`${path}:${i + 1}: ${RETIRED[1]}\n    ${line.trim()}`); return; }
    if (TODAY_CARD_FILES.some((p) => path.endsWith(p)) && !/^\s*import\s/.test(line)) {
      TODAY_RULE[0].lastIndex = 0; NOW_CARD_RULE[0].lastIndex = 0;
      if (TODAY_RULE[0].test(line)) { out.push(`${path}:${i + 1}: ${TODAY_RULE[1]}\n    ${line.trim()}`); return; }
      if (NOW_CARD_FILES.some((p) => path.endsWith(p)) && NOW_CARD_RULE[0].test(line)) { out.push(`${path}:${i + 1}: ${NOW_CARD_RULE[1]}\n    ${line.trim()}`); return; }
    }
    if (/type: ok/.test(line) || /^\s*import\s/.test(line)) return;
    for (const [re, why] of rules) {
      re.lastIndex = 0;
      if (re.test(line)) { out.push(`${path}:${i + 1}: ${why}\n    ${line.trim()}`); break; } // one offence a line
    }
  });
  out.push(...pageTitleOffences(path, lines));
  if (kotlin) {
    for (const n of unstyledTexts(text)) {
      const line = lines[n - 1];
      if (!/type: ok/.test(line)) out.push(`${path}:${n}: a Text with no style: give it a MekaType token\n    ${line.trim()}`);
    }
  }
  return out;
}

function walk(dir, acc = []) {
  for (const name of readdirSync(dir)) {
    const p = join(dir, name);
    if (statSync(p).isDirectory()) walk(p, acc);
    else if (/\.(kt|swift)$/.test(name) && !/MekaTokens\./.test(name)) acc.push(relative(root, p));
  }
  return acc;
}

if (process.argv.includes('--self-test')) {
  const cases = [
    ['a.kt', 'Text("Urgent", style = MekaType.caption.copy(fontWeight = FontWeight.SemiBold))', 1],
    ['a.kt', 'Text("x", style = MekaType.greeting.copy(fontSize = 96.sp))', 1],
    ['a.kt', 'Text("x", style = TextStyle(fontSize = 12.sp))', 1],
    ['a.kt', 'Text("x", style = MekaType.body.copy(letterSpacing = 0.1.em))', 1],
    ['a.kt', 'Text("x", style = MaterialTheme.typography.bodyLarge)', 1],
    ['a.kt', 'Text("Set")', 1],
    ['a.kt', 'BasicText(\n  "x",\n  maxLines = 1,\n)', 1],
    ['a.kt', 'Text("x", style = MekaType.captionStrong.copy(color = c))', 0],
    ['a.kt', 'Text(\n  "x",\n  style = MekaType.body,\n)', 0],
    ['a.kt', 'val s = MekaType.clock.copy(fontFeatureSettings = "tnum")', 0],
    ['a.kt', 'import androidx.compose.ui.text.font.FontWeight', 0],
    ['a.kt', 'NotificationCompat.BigTextStyle().bigText(line)', 0],
    ['a.kt', 'StepBased(minFontSize = 10.sp) // type: ok (shrinks to fit)', 0],
    ['a.swift', 'Text("x").bold()', 1],
    ['a.swift', 'Text("x").fontWeight(.semibold)', 1],
    ['a.swift', 'Text("x").font(MekaType.caption.weight(.semibold))', 1],
    ['a.swift', 'Image(systemName: "x").font(.system(size: 22))', 1],
    ['a.swift', 'Image(systemName: "x").font(.caption2)', 1],
    ['a.swift', '.font(.headline)', 1],
    ['a.swift', 'Text("x").font(MekaType.captionStrong)', 0],
    ['a.swift', '.font(free ? MekaType.body : MekaType.itemTitle)', 1],
    ['a.swift', '.font(free ? MekaType.body : MekaType.button)', 0],
    ['a.swift', 'Text("12").monospacedDigit()', 0],
    ['a.swift', '.font(.system(size: base * 0.34)) // type: ok (an icon size)', 0],
    ['x/today/TaskDetailRows.kt', 'Text("When", style = MekaType.itemTitle)', 1],
    ['x/today/TaskDetailRows.kt', 'Text("When", style = MekaType.rowTitle)', 0],
    ['x/today/TaskDetailRows.kt', 'Text(time, style = MekaType.itemTitle) // type: ok (a figure)', 1],
    ['x/today/TaskDetailRows.kt', 'Text(time, style = MekaType.figure)', 0],
    ['x/calendar/BoardCards.kt', 'Text("x", style = MekaType.itemTitle)', 1],
    ['x/calendar/BoardCards.kt', 'Text("x", style = MekaType.fittedTitle)', 0],
    ['x/today/TodayRoute.kt', 'Text("x", style = MekaType.itemTitle)', 1],
    ['x/today/DateNightCardView.kt', 'Text(card.title, style = MekaType.cardTitle)', 0],
    ['MekaOS/Today/DayListSheet.swift', 'Text(t).font(MekaType.upNextTitle)', 1],
    ['x/ask/WatchPane.kt', 'Text("Watch", style = MekaType.greeting, color = c,\n    modifier = Modifier.sharedTitleInPane(k))', 1],
    ['x/ask/WatchPane.kt', 'Text("Watch", style = MekaType.pageTitle, color = c,\n    modifier = Modifier.sharedTitleInPane(k))', 0],
    ['x/today/BriefPane.kt', 'Text("x", style = MekaType.greeting,\n    modifier = Modifier.sharedTitleInPane(k))', 0],
    ['MekaOS/Ask/WatchSheet.swift', 'Text("Watch").font(MekaType.upNextTitle).staggeredAppear(0)', 2], // the role rule and the page-title rule,
    ['MekaOS/Ask/WatchSheet.swift', 'Text("Watch").font(MekaType.pageTitle).tracking(MekaType.pageTitleTracking).staggeredAppear(0)', 0],
    ['MekaOS/Ask/WatchSheet.swift', 'Text("Watch").font(MekaType.pageTitle).staggeredAppear(0)\nText(s).font(MekaType.caption).staggeredAppear(0)', 0],
    ['MekaOS/Ask/AskMekaSection.swift', 'Text(line).font(MekaType.body).staggeredAppear(0)', 0],
    ['android/app/src/main/kotlin/os/meka/android/ask/SchoolPane.kt', 'Text(card.title, style = MekaType.itemTitle)', 1],
    ['android/app/src/main/kotlin/os/meka/android/ask/SchoolPane.kt', 'Text(card.title, style = MekaType.cardTitle)', 0],
    ['macos/MekaOS/Ask/BinsSheet.swift', 'Text(bin.name).font(MekaType.upNextTitle)', 1],
    ['macos/MekaOS/Ask/LeaveSheet.swift', 'Text(value).font(MekaType.figure)', 0],
    ['android/app/src/main/kotlin/os/meka/android/goals/GoalsPane.kt', 'Text(x, style = MekaType.itemTitle)', 1],
    ['android/app/src/main/kotlin/os/meka/android/goals/GoalsPane.kt', 'Text(x, style = MekaType.rowTitle)', 0],
    ['macos/MekaOS/Goals/GoalsScreen.swift', 'Text(habit.title).font(MekaType.itemTitle)', 1],
    ['macos/MekaOS/Goals/GoalsScreen.swift', 'Text(n).font(MekaType.figure)', 0],
    ['android/app/src/main/kotlin/os/meka/android/today/GoalsPane.kt', 'Text(x, style = MekaType.itemTitle)', 1],
    ['android/app/src/main/kotlin/os/meka/android/review/ReviewRoute.kt', 'Text(h.title, style = MekaType.itemTitle)', 1],
    ['android/app/src/main/kotlin/os/meka/android/export/YourData.kt', 'Text(label, style = MekaType.itemTitle) // type: ok (a filled button)', 1],
    ['android/app/src/main/kotlin/os/meka/android/export/YourData.kt', 'Text(label, style = MekaType.button)', 0],
    ['macos/MekaOS/Search/SearchSheet.swift', 'Text(hit.title).font(MekaType.itemTitle)', 1],
    ['macos/MekaOS/Today/NewsSheet.swift', 'Text(d.item.title).font(MekaType.upNextTitle)', 1],
    ['android/app/src/main/kotlin/os/meka/android/today/DecisionStack.kt', 'Text(card.title, style = MekaType.upNextTitle)', 1],
    ['android/app/src/main/kotlin/os/meka/android/today/JunkReviewPane.kt', 'Text(s.title, style = MekaType.rowTitle)', 0],
    ['macos/MekaOS/Shell/JunkReviewSheet.swift', 'Text(row.title).font(MekaType.itemTitle)', 1],
    ['android/app/src/main/kotlin/os/meka/android/today/CalendarsPane.kt', 'Text(a.title, style = MekaType.itemTitle)', 1],
    ['android/app/src/main/kotlin/os/meka/android/today/WakeSection.kt', 'Text(t, style = MekaType.upNextTitle) // type: ok (a figure)', 0],
    ['macos/MekaOS/TodayView.swift', 'Text("Connect this Mac").font(MekaType.upNextTitle)', 1],
    ['macos/MekaOS/TodayView.swift', 'Text("Connect this Mac").font(MekaType.cardTitle)', 0],
    ['macos/MekaOS/Shell/CommandBar.swift', '.font(MekaType.itemTitle)', 1],
    ['android/app/src/main/kotlin/os/meka/android/fold/CoverNow.kt', 'v.title, style = MekaType.upNextCardTitle,', 1],
    ['android/app/src/main/kotlin/os/meka/android/fold/CoverNow.kt', 'v.title, style = MekaType.nowTitle,', 1],
    ['android/app/src/main/kotlin/os/meka/android/fold/CoverNow.kt', 'v.title, style = MekaType.cardTitle,', 0],
    ['macos/MekaOS/Today/NowCard.swift', 'Text(v.title).font(MekaType.upNextCardTitle).lineLimit(2)', 1],
    ['macos/MekaOS/Today/NowCard.swift', 'Text(v.title).font(MekaType.cardTitle).lineLimit(2)', 0],
    ['android/app/src/main/kotlin/os/meka/android/today/TodayRoute.kt', 'Text(line, style = MekaType.upNextTitle) // type: ok (a display line)', 1],
    ['macos/MekaOS/TodayView.swift', '.font(MekaType.nowTitle) // the task detail title field', 0],
  ];
  const bad = cases.filter(([f, line, n]) => offences(f, line).length !== n);
  if (bad.length) { console.error('type-check self-test failed:\n' + bad.map((c) => JSON.stringify(c)).join('\n')); process.exit(1); }
  console.log(`type-check self-test: ${cases.length} cases pass.`);
  process.exit(0);
}

const files = [...walk(join(root, A)), ...walk(join(root, M)), ...walk(join(root, W))];
const found = files.flatMap((f) => offences(f, readFileSync(join(root, f), 'utf8')));
if (found.length) {
  console.error(`Type off the MekaType tokens (${found.length}):\n` + found.join('\n'));
  process.exit(1);
} else {
  console.log(`Type: all ${files.length} app source files use MekaType tokens only.`);
}
