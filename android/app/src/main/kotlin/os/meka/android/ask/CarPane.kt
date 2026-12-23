package os.meka.android.ask

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.UndoPill
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.sharedTitleInPane
import os.meka.android.lists.Chip
import os.meka.android.lists.Field
import os.meka.android.shell.MoreItem
import os.meka.android.shell.SharedMotion
import os.meka.android.today.HereLocation
import os.meka.android.today.SectionLabel
import os.meka.core.domain.CarBluetoothRules
import os.meka.core.domain.CarGold
import os.meka.core.domain.CarLink
import os.meka.core.domain.CarPageRules
import os.meka.core.domain.LifePageRules
import os.meka.core.domain.DeviceChoice
import os.meka.core.domain.FindView
import os.meka.core.domain.FuelKind
import os.meka.core.domain.FuelPriceRow
import os.meka.core.domain.FuelRules
import os.meka.core.domain.FuelView
import os.meka.core.domain.PairedDevice
import os.meka.core.domain.LocalCalendar
import os.meka.core.domain.LocationFix
import os.meka.core.domain.ParkedRow
import os.meka.core.domain.ParkedSpot
import os.meka.core.domain.ParkingRules
import os.meka.core.domain.ParkingTimerRules
import os.meka.core.domain.TimerRow
import os.meka.core.facade.MekaCore

/**
 * Ask → Life → Car (car and parking, slice 1; the Fold only): where each car is parked and how to walk back to it,
 * over each car's dates. "I've parked here" (with two cars, "Which car?" chips first) takes a few seconds of precise
 * fixes and keeps the best on this phone ([ParkingStore]; never synced or sent); the bay typed from the sign rides on
 * the spot ("Level 3 · Row F"). Find my car unfolds an arrow and the distance that follow the phone's compass and GPS
 * while it is open, says "Within 15 m · look around" with one buzz, and offers Walk there in Maps (his maps app, only
 * on his tap). Drove off clears the spot with Undo. Under them each car's summary with Dates › (Lists → Renewals).
 * [findFirst]: opened from Talk ("where did I park?"): the first parked car's Find my car is already open; [findCar]
 * (slice 8): the car Talk named ("where's the Golf?") instead, or, when it isn't parked, a line saying so.
 * [parkFirst]: opened from "Parked the Golf?" (slice 3, the car's Bluetooth disconnected): that car's spot is saved
 * straight away. BLUETOOTH links each car to one of the phone's paired devices ([CarBluetooth], on this phone only).
 * Slice 4: "Photo of the bay" opens the phone's camera app (no camera permission: the camera app takes it) and keeps
 * the picture beside the spot ([ParkingStore.keepPhoto], on this phone only); the card shows it small (a tap shows it
 * full width, with Remove photo) and Find my car shows it over the arrow. With no bay typed, the sign's words, read on
 * the phone ([ParkingStore.readSign], ML Kit), fill it in ("Photo kept · read “Level 3 · Row F” from the sign"). [photoFirst]: opened from "Photo of the bay"
 * on the parked notification: the camera opens for that car straight away.
 * Slice 6: FUEL NEARBY — when the pane opens, one approximate fix (coarse location only; asked for on his tap) and the
 * cheapest forecourts within 8 km for each fuel the cars take, from the government's Fuel Finder via Navilife's server
 * (only a point rounded to about 1 km leaves the phone); each car's fuel is picked under the prices (synced); a
 * forecourt opens directions in his maps app on his tap. Nothing is kept.
 *
 * Page shape slice 4 (2026-11-13): FUEL NEARBY and BLUETOOTH become the Fuel near you and Car Bluetooth cards; a
 * forecourt row opens its sheet (Directions), the Fuel card's See all opens the line, Allow / Look again, every
 * forecourt and each car's fuel, a car's Bluetooth row opens its paired devices; the parking timer sits under Parked.
 *
 * Motion: the pane springs up (MekaPane) with the tile's title travelling in; lines cross-fade ("Finding where you
 * are…" → "Saved where the Golf is · ±6 m", the accent when refused, light haptic on a save, a tick when refused);
 * parked cards arrive and leave with the list's item motion; Find my car unfolds with the expand spring and its arrow
 * turns on a soft spring (the shortest way round), brightening to the accent once within 15 m. Reduced motion: the
 * arrow snaps, unfold and fades become cross-fades. Slice 4: the photo fades in once loaded (a new one cross-fades
 * over the old), a tap grows it to full width and back; a kept photo gives a light haptic, a refusal blends the line
 * to the accent with a tick. Reduced motion: cross-fades. Slice 6: the fuel line cross-fades through "Looking up…" to
 * its answer, the forecourt rows arrive with the list's item motion (the cheapest in the strong ink), a car's fuel
 * choices unfold with the expand spring; reduced motion: cross-fades.
 *
 * Week 8, A15 (core [CarGold]): the help is all behind the title's ⓘ, none open in a sheet. + Add is the page's one gold
 * thing, and each sheet has at most one: Find my car, Allow or Look again while there are no prices, Directions, or a
 * car's Bluetooth's Allow. A refused line (its words stay to fix) and a timer running out are amber, the rest in ink.
 */
@Composable
fun CarPane(
    core: MekaCore, onClose: () -> Unit, onDates: () -> Unit,
    findFirst: Boolean = false, findCar: String? = null, parkFirst: String? = null, photoFirst: String? = null,
    nowMs: () -> Long = System::currentTimeMillis,
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    val context = LocalContext.current
    val cars by core.carsView.collectAsState()
    val cal = remember { LocalCalendar.fixedOffset(java.util.TimeZone.getDefault().getOffset(nowMs()).toLong()) }
    var spots by remember { mutableStateOf(ParkingStore.spots(context)) }
    var said by remember { mutableStateOf<String?>(null) }
    var refused by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var pendingCar by remember { mutableStateOf<String?>(null) }
    var finding by remember { mutableStateOf<String?>(null) }
    var undo by remember { mutableStateOf<ParkedSpot?>(null) }
    var now by remember { mutableStateOf(nowMs()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(30_000); now = nowMs() } }
    val rows = ParkingRules.rows(spots, cars, now, cal)
    val timers by core.parkingTimersView.collectAsState()
    var timerCar by remember { mutableStateOf<String?>(null) }
    var timerSaid by remember { mutableStateOf<String?>(null) }
    var timerRefused by remember { mutableStateOf(false) }
    var timerUndo by remember { mutableStateOf<String?>(null) }
    // What the timer's field holds (kept after a refusal, to fix).
    var timerText by remember { mutableStateOf("") }
    val timerSaidColor by animateColorAsState(
        if (timerRefused) carWarning() else Meka.colors.textSecondary, MekaMotion.appear(reduced), label = "timer-said-color",
    )
    // Slice 8: Talk named a car ("where's the Golf?"): its Find my car, or a line saying it isn't saved as parked.
    LaunchedEffect(findFirst, findCar) {
        if (findFirst) ParkingRules.findFirst(rows, findCar, cars).let { f -> finding = f.carId; f.line?.let { said = it; refused = true } }
    }

    fun park(carId: String) {
        val title = ParkingRules.titleOf(carId, cars)
        saving = true
        refused = false
        said = ParkingRules.SAVING
        scope.launch {
            val r = ParkingStore.parkHere(context, carId, title)
            saving = false
            said = r.line
            refused = !r.saved
            if (r.saved) { spots = r.spots; undo = null; ParkingStore.tidyPhotos(context, spots); haptics.light() } else haptics.tick()
        }
    }
    val askPrecise = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val car = pendingCar
        pendingCar = null
        if (ParkingStore.precise(context) && car != null) park(car) else { said = ParkingRules.NO_PERMISSION; refused = true }
    }
    fun startPark(carId: String) {
        if (ParkingStore.precise(context)) park(carId) else {
            pendingCar = carId
            askPrecise.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }
    val saidColor by animateColorAsState(
        if (refused) carWarning() else Meka.colors.textSecondary, MekaMotion.appear(reduced), label = "park-said",
    )
    LaunchedEffect(parkFirst) { parkFirst?.let { startPark(it) } }
    // Car and parking, slice 4: the bay's photo, by the phone's camera app, kept on this phone only.
    var photoFor by remember { mutableStateOf<String?>(null) }
    var photoTick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { ParkingStore.tidyPhotos(context, spots, undo) }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val car = photoFor
        photoFor = null
        if (car != null && !ok) { said = ParkingRules.PHOTO_NONE; refused = true }
        if (car != null && ok) {
            scope.launch {
                if (ParkingStore.keepPhoto(context, car)) {
                    spots = ParkingRules.withPhoto(ParkingStore.spots(context), car, nowMs())
                    ParkingStore.store(context, spots)
                    photoTick++
                    said = ParkingRules.PHOTO_KEPT; refused = false
                    haptics.light()
                    // The sign read on the phone fills the bay when none was typed.
                    if (spots[car]?.label == null) {
                        val read = ParkingRules.labelFromSign(ParkingStore.readSign(context, car))
                        if (read != null && spots[car]?.label == null) {
                            spots = ParkingRules.withLabel(spots, car, read)
                            ParkingStore.store(context, spots)
                            said = ParkingRules.photoKeptLine(read)
                        }
                    }
                } else {
                    said = ParkingRules.PHOTO_FAILED; refused = true
                    haptics.tick()
                }
            }
        }
    }
    fun takePhoto(carId: String) {
        if (spots[carId] == null) return
        photoFor = carId
        try {
            takePicture.launch(ParkingStore.captureUri(context))
        } catch (e: android.content.ActivityNotFoundException) {
            photoFor = null; said = ParkingRules.NO_CAMERA; refused = true
        } catch (e: IllegalArgumentException) {
            photoFor = null; said = ParkingRules.PHOTO_FAILED; refused = true
        }
    }
    LaunchedEffect(photoFirst) { photoFirst?.let { takePhoto(it) } }
    // Car and parking, slice 3: each car's Bluetooth device (kept on this phone only).
    var links by remember { mutableStateOf(CarBluetooth.links(context)) }
    var picking by remember { mutableStateOf<String?>(null) }
    var btAllowed by remember { mutableStateOf(CarBluetooth.allowed(context)) }
    var always by remember { mutableStateOf(CarBluetooth.always(context)) }
    LaunchedEffect(cars) {
        val pruned = CarBluetoothRules.prune(links, cars.cars.map { it.carId })
        if (pruned != links) { links = pruned; CarBluetooth.store(context, pruned) }
    }
    val askNearby = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        btAllowed = ok || CarBluetooth.allowed(context)
    }
    val askAlways = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { always = CarBluetooth.always(context) }
    val askPreciseForAlways = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (ParkingStore.precise(context)) askAlways.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
    }

    // Car and parking, slice 6: the cheapest fuel nearby, looked up when the pane opens (and when a car's fuel changes).
    var fuel by remember { mutableStateOf(FuelView.IDLE) }
    var fuelTick by remember { mutableStateOf(0) }
    var fuelFor by remember { mutableStateOf<String?>(null) }
    val fuelKinds = cars.cars.map { it.fuel }
    LaunchedEffect(fuelTick, fuelKinds) {
        if (!HereLocation.permitted(context)) { fuel = FuelView(FuelRules.NO_LOCATION, FuelRules.NO_LOCATION_LINE, emptyList()); return@LaunchedEffect }
        fuel = FuelView(FuelRules.LOOKING, FuelRules.LOOKING_LINE, fuel.blocks)
        val fix = HereLocation.locate(context)
        fuel = core.fuelNearby(fix?.latitude ?: Double.NaN, fix?.longitude ?: Double.NaN)
    }
    val askCoarse = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { fuelTick++ }

    // Every page under Ask in one shape, slice 1 (approved 2026-11-11, LifePage.dc.html): the title with its ⓘ and
    // + Add, three numbers, the Dates and Parked cards; parking, a timer and a date are behind + Add, a parked car's
    // Find my car, photo, bay and Drove off behind its row.
    val page = CarPageRules.page(cars, rows, timers, fuel, cal.epochDayOf(now), now, cal, links, btAllowed)
    // Slice 4: the Fuel card's sheet (every forecourt, Look again, each car's fuel), a forecourt's sheet, a car's Bluetooth sheet.
    var fuelSheet by remember { mutableStateOf(false) }
    var forecourt by remember { mutableStateOf<String?>(null) }
    var infoOpen by remember { mutableStateOf(false) }
    var addOpen by remember { mutableStateOf(false) }
    var addChosen by remember { mutableStateOf<String?>(null) }
    var parkedSheet by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(findFirst, findCar) { if (findFirst) finding?.let { parkedSheet = it } }
    LaunchedEffect(photoFirst) { photoFirst?.let { parkedSheet = it } }
    val carChoices = ParkingRules.choices(cars)
    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        Modifier.fillMaxSize().testTag(CAR_LIST_TAG),
        contentPadding = PaddingValues(MekaSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        item(key = "close") {
            Text("Close", style = MekaType.itemMeta, color = carInk(CarGold.CLOSE_IS_GOLD),
                modifier = Modifier.clickable(role = Role.Button) { onClose() }.minTouch().semantics { litGold = CarGold.CLOSE_IS_GOLD })
        }
        item(key = "title") {
            LifePageHeader(
                page.title, page.info, infoOpen,
                titleModifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(MoreItem.CAR)).appear(rememberAppearance(0)),
                // Week 9 A8 (g21 5): a blank page's one add is its card's, which opens this same sheet.
                emptyCardAdds = CarPageRules.emptyCardAdds(CarPageRules.blank(cars, rows, timers)),
                onInfo = { haptics.tick(); infoOpen = !infoOpen },
                onAdd = {
                    haptics.tick(); addChosen = null; addOpen = true
                    // A line turned away last time isn't said again over a fresh start.
                    if (timerRefused) { timerSaid = null; timerRefused = false }
                },
            )
        }
        if (CarPageRules.blank(cars, rows, timers)) {
            // Walk-through 2026-11-22 A15: no dates, not parked and no timer says it once, in one raised card with its
            // one button, which opens + Add's sheet: Where I parked, A parking timer or A date (week 9 A8).
            item(key = "empty") {
                LifeEmptyCard(CarPageRules.EMPTY_LINE, CarPageRules.ADD_FIRST, Modifier.appear(rememberAppearance(1))) {
                    haptics.tick(); addChosen = null; addOpen = true
                    if (timerRefused) { timerSaid = null; timerRefused = false }
                }
            }
        }
        if (page.tiles.isNotEmpty()) {
            item(key = "tiles") { LifeNumberTiles(page.tiles, Modifier.appear(rememberAppearance(1))) }
        }
        item(key = "said") {
            Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                Crossfade(said, animationSpec = MekaMotion.appear(reduced), label = "park-said-line") { s ->
                    s?.let { Text(it, style = MekaType.caption, color = saidColor, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                }
                undo?.let { u ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Drove off · ${ParkingRules.titleOf(u.carId, cars)}", style = MekaType.caption, color = Meka.colors.textSecondary,
                            modifier = Modifier.weight(1f))
                        UndoPill(Modifier.semantics { litGold = CarGold.UNDO_IS_GOLD }, ink = carInk(CarGold.UNDO_IS_GOLD)) {
                            haptics.light()
                            spots = spots + (u.carId to u)
                            ParkingStore.store(context, spots)
                            undo = null
                        }
                    }
                }
            }
        }
        page.cards.forEachIndexed { i, c ->
            item(key = "card-${c.key}") {
                LifePageCard(
                    c, Modifier.animateItem().appear(rememberAppearance(2 + i)),
                    // Walk-through 2026-12-01 A16: + Add is the page's one gold action; All dates, Find my car and See all are in its ink.
                    onMore = {
                        haptics.tick()
                        when (c.key) {
                            CarPageRules.DATES -> onDates()
                            CarPageRules.PARKED -> rows.firstOrNull()?.let { finding = it.carId; parkedSheet = it.carId }
                            CarPageRules.FUEL -> fuelSheet = true
                            CarPageRules.BLUETOOTH -> askNearby.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        }
                    },
                    onRow = { r ->
                        haptics.tick()
                        when {
                            r.key.startsWith("date:") -> onDates()
                            r.key.startsWith("parked:") -> parkedSheet = r.key.removePrefix("parked:")
                            r.key.startsWith("fuel:") -> forecourt = r.key
                            r.key.startsWith("bt:") -> picking = r.key.removePrefix("bt:")
                        }
                    },
                )
            }
            // Car and parking, slice 2, kept under Parked: the parking timer (synced; the Mac shows it too).
            if (c.key == CarPageRules.PARKED) {
                if (timers.rows.isNotEmpty()) {
                    item(key = "timer-label") { SectionLabel(ParkingTimerRules.HEADING, Modifier.animateItem().padding(top = MekaSpace.m)) }
                }
                itemsIndexed(timers.rows, key = { _, t -> "timer-${t.carId}" }) { _, t ->
                    TimerCard(
                        t, showTitle = cars.cars.size > 1, modifier = Modifier.animateItem(),
                        onExtend = { m ->
                            haptics.light()
                            scope.launch { core.extendParkingTimer(t.carId, m)?.let { timerSaid = it; timerRefused = false } }
                        },
                        onEnd = {
                            haptics.tick()
                            scope.launch { core.endParkingTimer(t.carId)?.let { timerSaid = it; timerRefused = false; timerUndo = t.carId } }
                        },
                    )
                }
                item(key = "timer-said") {
                    Column(Modifier.animateItem(), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                        Crossfade(timerSaid, animationSpec = MekaMotion.appear(reduced), label = "timer-said") { s ->
                            s?.let { Text(it, style = MekaType.caption, color = timerSaidColor, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                        }
                        timerUndo?.let { id ->
                            UndoPill(Modifier.semantics { litGold = CarGold.UNDO_IS_GOLD }, ink = carInk(CarGold.UNDO_IS_GOLD)) {
                                haptics.light()
                                scope.launch { if (core.undoEndParkingTimer(id)) timerSaid = null; timerUndo = null }
                            }
                        }
                    }
                }
            }
        }
    }
    // + Add: where I parked (which car, with two), a parking timer (its field and the pasted confirmation), a date.
    LifeSheet(addOpen, page.addTitle, LIFE_ADD_SHEET_TAG, closeIsGold = CarGold.CLOSE_IS_GOLD, onClose = { addOpen = false }) {
        AddChoiceRows(page.addChoices, addChosen, chosenIsGold = CarGold.CHOICE_IS_GOLD) { c ->
            haptics.tick()
            when (c.key) {
                CarPageRules.ADD_PARKED -> if (carChoices.isEmpty()) { addOpen = false; startPark(ParkingRules.onlyCar(cars)) } else addChosen = c.key
                CarPageRules.ADD_TIMER -> addChosen = c.key
                CarPageRules.ADD_DATE -> { addOpen = false; onDates() }
            }
        }
        if (addChosen == CarPageRules.ADD_PARKED) {
            Text(ParkingRules.WHICH_CAR, style = MekaType.caption, color = Meka.colors.textTertiary)
            Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                carChoices.forEach { (id, title) -> Chip(ParkingRules.heading(title), false) { addOpen = false; startPark(id) } }
            }
        }
        if (addChosen == CarPageRules.ADD_TIMER) {
            val forCar = timerCar?.takeIf { id -> carChoices.any { it.first == id } }
                ?: rows.singleOrNull()?.carId?.takeIf { id -> carChoices.any { it.first == id } }
                ?: ParkingRules.onlyCar(cars).takeIf { carChoices.isEmpty() } ?: carChoices.firstOrNull()?.first ?: ParkingRules.onlyCar(cars)
            if (carChoices.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    carChoices.forEach { (id, title) ->
                        Chip(
                            ParkingRules.heading(title), id == forCar, litFill = carInk(CarGold.CHOICE_IS_GOLD),
                            litInk = if (CarGold.CHOICE_IS_GOLD) Meka.colors.onAccent else Meka.colors.background,
                        ) { timerCar = id }
                    }
                }
            }
            Field(remember(now) { runCatching { core.parkingTimerHint() }.getOrDefault(ParkingTimerRules.HINT) }, value = timerText, onValue = { timerText = it }, keep = true) { text ->
                scope.launch {
                    val line = core.setParkingTimer(forCar, text)
                    timerSaid = line ?: ParkingTimerRules.NOT_READ
                    timerRefused = line == null
                    timerUndo = null
                    if (line != null) { haptics.light(); timerText = ""; addOpen = false } else haptics.tick()
                }
            }
            // Slice 5: a RingGo/JustPark confirmation pasted into the field (or shared to Navilife) is read here too; the
            // choice's own line and the ⓘ say so (week 8, A15).
            if (timerRefused) timerSaid?.let { Text(LifePageRules.shown(it), style = MekaType.caption, color = timerSaidColor) }
        }
    }
    // Slice 4: the Fuel card's sheet: where the prices come from (or what's missing) with Allow / Look again, each
    // fuel's summary and every forecourt (a tap: directions), then each car's fuel with Change.
    LifeSheet(fuelSheet, CarPageRules.FUEL, CAR_FUEL_SHEET_TAG, closeIsGold = CarGold.CLOSE_IS_GOLD, onClose = { fuelSheet = false }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Crossfade(fuel.line, animationSpec = MekaMotion.appear(reduced), modifier = Modifier.weight(1f), label = "fuel-line") { l ->
                // g7 7: drawn through the glue, so "… about 1 km is / sent" goes down whole.
                // Walk-through 2026-12-01 A16: the notice ("Allow location to see …") is read, not tapped, so it's never gold;
                // Allow or Look again beside it is the sheet's one gold thing while there are no prices to read ([CarGold]).
                Text(LifePageRules.shown(l), style = MekaType.caption, color = Meka.colors.textSecondary,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            val action = when (fuel.state) {
                FuelRules.NO_LOCATION -> FUEL_ALLOW
                FuelRules.LOOKING -> null
                else -> FUEL_AGAIN
            }
            action?.let { a ->
                val gold = CarGold.fuelActionIsGold(fuel)
                Text(a, style = MekaType.caption, color = carInk(gold),
                    modifier = Modifier.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button) {
                        haptics.tick()
                        if (a == FUEL_ALLOW && !HereLocation.permitted(context)) askCoarse.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                        else fuelTick++
                    }.semantics { contentDescription = "$a: fuel prices"; litGold = gold }.minTouch().padding(MekaSpace.xs))
            }
        }
        fuel.blocks.forEach { b ->
            Column(Modifier.padding(top = MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                Text(b.heading, style = MekaType.caption, color = Meka.colors.textTertiary)
                Text(b.summary, style = MekaType.body, color = Meka.colors.textPrimary)
                b.saving?.let { Text(it, style = MekaType.caption, color = Meka.colors.textSecondary) }
            }
            b.rows.forEach { r -> FuelRow(r, Modifier) { haptics.tick(); directions(context, r) } }
        }
        cars.cars.forEach { c ->
            FuelCarRow(
                title = c.title, fuel = c.fuel, open = fuelFor == c.carId, modifier = Modifier,
                onToggle = { haptics.tick(); fuelFor = if (fuelFor == c.carId) null else c.carId },
                onPick = { k ->
                    haptics.light()
                    fuelFor = null
                    scope.launch { core.setCarFuel(c.carId, k.code) }
                },
            )
        }
    }
    // A forecourt's row: its price, how far and how fresh, and Directions in his maps app (only on his tap).
    val court = forecourt?.let { CarPageRules.fuelRowOf(fuel, it) }
    LifeSheet(court != null, court?.second?.title ?: CarPageRules.FUEL, CAR_FORECOURT_SHEET_TAG, closeIsGold = CarGold.CLOSE_IS_GOLD, onClose = { forecourt = null }) {
        val (b, r) = court ?: return@LifeSheet
        Text("${b.fuel.label} · ${r.price}", style = MekaType.body, color = carInk(r.cheapest && CarGold.PICK_IS_GOLD))
        Text(r.line, style = MekaType.caption, color = if (r.stale) Meka.colors.textTertiary else Meka.colors.textSecondary)
        if (r.cheapest) b.saving?.let { Text(it, style = MekaType.caption, color = Meka.colors.textSecondary) }
        Text(FUEL_DIRECTIONS, style = MekaType.metaStrong, color = carInk(CarGold.DIRECTIONS_IS_GOLD),
            modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).clickable(role = Role.Button) {
                haptics.tick(); directions(context, r); forecourt = null
            }.semantics { contentDescription = "$FUEL_DIRECTIONS: ${r.title}"; litGold = CarGold.DIRECTIONS_IS_GOLD }.minTouch().padding(end = MekaSpace.m + MekaSpace.m))
    }
    // A car's Bluetooth row: what it's linked to and the phone's paired devices to pick, then, once one is linked, what
    // happens when the car switches off (and Allow all the time). How it works is behind the page's ⓘ (week 8, A15).
    val btCar = cars.cars.firstOrNull { it.carId == picking }
    LifeSheet(btAllowed && btCar != null, ParkingRules.heading(btCar?.title ?: CarPageRules.BLUETOOTH), CAR_BLUETOOTH_SHEET_TAG, closeIsGold = CarGold.CLOSE_IS_GOLD, onClose = { picking = null }) {
        val c = btCar ?: return@LifeSheet
        BluetoothRow(
            link = links[c.carId],
            choices = CarBluetoothRules.choices(CarBluetooth.paired(context), links, c.carId, cars),
            bluetoothOn = CarBluetooth.bluetoothOn(context),
            onPick = { d ->
                haptics.light()
                links = if (d == null) CarBluetoothRules.unlink(links, c.carId)
                else CarBluetoothRules.link(links, c.carId, PairedDevice(d.address, d.name))
                CarBluetooth.store(context, links)
                picking = null
            },
        )
        if (links.isNotEmpty()) {
            Text(LifePageRules.shown(CarBluetoothRules.modeLine(always)), style = MekaType.caption, color = Meka.colors.textSecondary)
            if (!always) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(LifePageRules.shown(CarBluetoothRules.ALWAYS_LINE), style = MekaType.caption, color = Meka.colors.textTertiary, modifier = Modifier.weight(1f))
                    Text(CarBluetoothRules.ALLOW, style = MekaType.caption, color = carInk(CarGold.ALWAYS_ALLOW_IS_GOLD),
                        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button) {
                            haptics.tick()
                            if (ParkingStore.precise(context)) askAlways.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                            else askPreciseForAlways.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }.semantics { litGold = CarGold.ALWAYS_ALLOW_IS_GOLD }.minTouch().padding(MekaSpace.xs))
                }
            }
        }
    }
    // A parked car's row: Find my car, the bay's photo, the bay typed from the sign and Drove off.
    val sheetRow = rows.firstOrNull { it.carId == parkedSheet }
    LifeSheet(sheetRow != null, ParkingRules.heading(sheetRow?.title ?: ParkingRules.TITLE), CAR_PARKED_SHEET_TAG, closeIsGold = CarGold.CLOSE_IS_GOLD, onClose = { parkedSheet = null }) {
        val r = sheetRow ?: return@LifeSheet
        ParkedCard(
            r, open = finding == r.carId, photoTick = photoTick, modifier = Modifier,
            onFind = { haptics.tick(); finding = if (finding == r.carId) null else r.carId },
            onLabel = { text ->
                spots = ParkingRules.withLabel(spots, r.carId, text)
                ParkingStore.store(context, spots)
                haptics.light()
            },
            onPhoto = { haptics.tick(); takePhoto(r.carId) },
            onRemovePhoto = {
                haptics.tick()
                spots = ParkingRules.withoutPhoto(spots, r.carId)
                ParkingStore.store(context, spots)
                ParkingStore.tidyPhotos(context, spots, undo)
                photoTick++
                said = ParkingRules.PHOTO_REMOVED; refused = false
            },
            onDroveOff = {
                haptics.tick()
                undo = spots[r.carId]
                spots = ParkingRules.droveOff(spots, r.carId)
                ParkingStore.store(context, spots)
                ParkingStore.tidyPhotos(context, spots, undo)
                if (finding == r.carId) finding = null
                parkedSheet = null
                said = null
            },
        )
    }
    }
}

/**
 * One car's Bluetooth, in its sheet: the linked device ("Bluetooth · MY VW 1234") or not linked, then one raised card
 * of picks (week 9, A11, g21 3; `CarBluetoothRules.picks`): the phone's paired devices (car-looking ones first, the
 * linked one ticked, still listed while Bluetooth is off; one used by the other car says so) and None last, never a
 * lone "None" under the line.
 */
@Composable
private fun BluetoothRow(link: CarLink?, choices: List<DeviceChoice>, bluetoothOn: Boolean, onPick: (DeviceChoice?) -> Unit) {
    val reduced = Meka.reducedMotion
    Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        Crossfade(CarBluetoothRules.rowLine(link), animationSpec = MekaMotion.appear(reduced), label = "bt-line") { l ->
            Text(LifePageRules.shown(l), style = MekaType.body, color = Meka.colors.textPrimary)
        }
        when {
            choices.isEmpty() && !bluetoothOn -> Text(CarBluetoothRules.BLUETOOTH_OFF, style = MekaType.caption, color = carWarning())
            choices.isEmpty() -> Text(LifePageRules.shown(CarBluetoothRules.NO_DEVICES), style = MekaType.caption, color = Meka.colors.textTertiary)
        }
        val picks = CarBluetoothRules.picks(choices, link)
        if (picks.isNotEmpty() && CarBluetoothRules.PICKS_IN_CARD) {
            val shape = RoundedCornerShape(MekaRadius.m)
            Column(
                Modifier.fillMaxWidth().clip(shape).lightCardEdge(shape).background(Meka.colors.surfaceRaised)
                    .testTag(CAR_BLUETOOTH_PICKS_TAG).padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
            ) {
                picks.forEach { p ->
                    CarPick(p.name, p.chosen, note = p.linkedTo) {
                        if (p.none) onPick(null) else onPick(DeviceChoice(p.address!!, p.name, p.chosen, p.linkedTo))
                    }
                }
            }
        }
    }
}

/** One of a short list to pick from (a paired device, a fuel): the one picked in the strong ink with a tick, the rest grey. */
@Composable
private fun CarPick(label: String, chosen: Boolean, note: String? = null, onPick: () -> Unit) {
    val ink = if (chosen) carInk(CarGold.PICK_IS_GOLD) else Meka.colors.textSecondary
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onPick)
            .semantics { selected = chosen; litGold = chosen && CarGold.PICK_IS_GOLD }
            .minTouch().padding(vertical = MekaSpace.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MekaType.body, color = ink, modifier = Modifier.weight(1f))
        note?.let { Text(it, style = MekaType.caption, color = Meka.colors.textTertiary) }
        if (chosen) Text("✓", style = MekaType.body, color = ink, modifier = Modifier.padding(start = MekaSpace.xs).clearAndSetSemantics { })
    }
}

/** Gold for the one thing that leads, else the strong ink. */
@Composable
private fun carInk(gold: Boolean): Color = if (gold) Meka.colors.accent else Meka.colors.textPrimary

/** A refused line, a timer running out, Bluetooth off: amber. */
@Composable
private fun carWarning(): Color = if (CarGold.WARNING_IS_GOLD) Meka.colors.accent else Meka.colors.calendar3

/** The pane's own list, so a test scrolls it and nothing else on screen. */
internal const val CAR_LIST_TAG = "car-list"
/** A parked car's sheet. */
internal const val CAR_PARKED_SHEET_TAG = "car-parked-sheet"
/** Slice 4: the Fuel card's sheet, a forecourt's sheet and a car's Bluetooth sheet. */
internal const val CAR_FUEL_SHEET_TAG = "car-fuel-sheet"
internal const val CAR_FORECOURT_SHEET_TAG = "car-forecourt-sheet"
internal const val CAR_BLUETOOTH_SHEET_TAG = "car-bluetooth-sheet"
/** The Bluetooth sheet's one card of picks: the devices and None (week 9, A11). */
internal const val CAR_BLUETOOTH_PICKS_TAG = "car-bluetooth-picks"
private const val FUEL_DIRECTIONS = "Directions"

/** Directions to a forecourt in his maps app (only ever on his tap). */
private fun directions(context: android.content.Context, r: FuelPriceRow) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(FuelRules.mapsUrl(r))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
private const val FUEL_ALLOW = "Allow"
private const val FUEL_AGAIN = "Look again"

/** One forecourt: its name, the distance, postcode and how fresh the price is, and the price (the cheapest in the strong ink, the rest grey). A tap: directions. */
@Composable
internal fun FuelRow(row: FuelPriceRow, modifier: Modifier, onOpen: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).lightCardEdge(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface)
            .clickable(role = Role.Button, onClick = onOpen)
            .semantics(mergeDescendants = true) { contentDescription = "${row.title}, ${row.price}, ${row.line}. Opens directions" }
            .minTouch().padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
            Text(row.title, style = MekaType.body, color = Meka.colors.textPrimary)
            Text(row.line, style = MekaType.caption, color = if (row.stale) Meka.colors.textTertiary else Meka.colors.textSecondary)
        }
        Text(row.price, style = MekaType.metaStrong, color = if (row.cheapest) carInk(CarGold.PICK_IS_GOLD) else Meka.colors.textSecondary)
    }
}

/** One car's fuel: "Car 1 · Unleaded (E10)" with Change, unfolding the four fuels (synced; the prices follow). */
@Composable
private fun FuelCarRow(title: String, fuel: FuelKind, open: Boolean, modifier: Modifier, onToggle: () -> Unit, onPick: (FuelKind) -> Unit) {
    val reduced = Meka.reducedMotion
    Column(modifier.fillMaxWidth().padding(vertical = MekaSpace.xxs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Crossfade("${ParkingRules.heading(title)} takes ${fuel.label.replaceFirstChar { it.lowercase() }}", animationSpec = MekaMotion.appear(reduced),
                modifier = Modifier.weight(1f), label = "fuel-car") { l ->
                Text(l, style = MekaType.caption, color = Meka.colors.textSecondary)
            }
            // Walk-through 2026-12-01 A16: in the sheet's ink; Allow or Look again is the Fuel sheet's one gold action.
            Text(CarBluetoothRules.CHANGE, style = MekaType.caption,
                color = if (CarPageRules.gold(CarBluetoothRules.CHANGE, blank = false)) Meka.colors.accent else Meka.colors.textPrimary,
                modifier = Modifier.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onToggle)
                    .semantics { contentDescription = "Change fuel for $title"; goldAction = false }.minTouch().padding(MekaSpace.xs))
        }
        AnimatedVisibility(
            open,
            enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
            exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
        ) {
            Column {
                FuelKind.entries.forEach { k -> CarPick(k.label, k == fuel) { onPick(k) } }
            }
        }
    }
}

/**
 * One car's parking timer: the time left (amber in its last ten minutes and once ended), the note he typed, +15 min /
 * +30 min / +1 h and Stop timer (Clear once ended; wrapping whole to the next line when the row is narrow). The line cross-fades as the minutes go.
 */
// Walk-through 2026-11-22, A22 (g6d 11): in Light the parking timer card (and the parked, Bluetooth and fuel cards beside
// it) was white on the off-white page with no edge; each now draws the cards' 1 dp track edge in Light, none in Dark.
@Composable
internal fun TimerCard(row: TimerRow, showTitle: Boolean, modifier: Modifier, onExtend: (Int) -> Unit, onEnd: () -> Unit) {
    val reduced = Meka.reducedMotion
    val lineColor by animateColorAsState(
        if (row.lit) carWarning() else Meka.colors.textPrimary, MekaMotion.appear(reduced), label = "timer-line",
    )
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).lightCardEdge(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface)
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            if (showTitle) Text(ParkingRules.heading(row.title), style = MekaType.caption, color = Meka.colors.textTertiary)
            Crossfade(row.line, animationSpec = MekaMotion.appear(reduced), label = "timer-left") { l ->
                Text(l, style = MekaType.body, color = lineColor)
            }
            row.note?.let { Text(it, style = MekaType.caption, color = Meka.colors.textSecondary) }
        }
        // Quality gate slice 21: on the cover screen the three chips left the button a sliver (broken across two lines);
        // a flow row moves it whole to the next line when it doesn't fit. Slice 22: it says what it does ("Stop timer",
        // "Clear" once ended), and sits level with the chips.
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
        ) {
            ParkingTimerRules.EXTEND_MIN.forEach { m -> Chip(ParkingTimerRules.extendLabel(m), false) { onExtend(m) } }
            val end = ParkingTimerRules.endAction(row)
            // Walk-through 2026-11-15, A21: never tertiary grey (it read as switched off). 2026-12-01 A16: in the page's
            // ink, not gold, as + Add is Car's one gold action.
            val gold = CarPageRules.gold(end, blank = false)
            Text(end, style = MekaType.caption, color = if (gold) Meka.colors.accent else Meka.colors.textPrimary, maxLines = 1, softWrap = false,
                modifier = Modifier.align(Alignment.CenterVertically).clip(RoundedCornerShape(MekaRadius.m))
                    .clickable(role = Role.Button, onClick = onEnd)
                    .semantics { contentDescription = "$end: ${row.title}"; goldAction = gold }
                    // On its own line (the cover) the word starts where the timer's line above does.
                    .minTouch().padding(end = MekaSpace.xs + MekaSpace.xs))
        }
    }
}

/** One parked car, in its sheet: the bay, when and how sure; Find my car (unfolding the arrow), the bay field and Drove off. */
@Composable
private fun ParkedCard(
    row: ParkedRow, open: Boolean, photoTick: Int, modifier: Modifier,
    onFind: () -> Unit, onLabel: (String) -> Unit, onPhoto: () -> Unit, onRemovePhoto: () -> Unit, onDroveOff: () -> Unit,
) {
    val reduced = Meka.reducedMotion
    var big by remember(row.carId) { mutableStateOf(false) }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).lightCardEdge(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface)
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            // The sheet's title names the car (week 8, A15: it was said twice).
            row.label?.let { Text(it, style = MekaType.metaStrong, color = carInk(CarGold.PICK_IS_GOLD)) }
            Text(row.line, style = MekaType.caption, color = Meka.colors.textSecondary)
        }
        if (row.spot.photoAtMs != null) {
            BayPhoto(
                row.carId, "${row.spot.photoAtMs}-$photoTick", big = big,
                modifier = Modifier.clickable(role = Role.Button) { big = !big }
                    .semantics { contentDescription = "${ParkingRules.PHOTO}: ${row.title}. ${ParkingRules.PHOTO_HINT}" },
            )
            AnimatedVisibility(
                big,
                enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
                exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
            ) {
                Text(ParkingRules.REMOVE_PHOTO, style = MekaType.caption, color = Meka.colors.textSecondary,
                    modifier = Modifier.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button) { big = false; onRemovePhoto() }
                        .semantics { contentDescription = "${ParkingRules.REMOVE_PHOTO}: ${row.title}" }.minTouch().padding(MekaSpace.xs))
            }
        }
        // Quality gate slice 22 (Car's re-shot): on the cover screen "Drove off" broke across two lines beside Find my car
        // and Photo of the bay; a flow row moves an action whole to the next line instead.
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
        ) {
            // Walk-through A19: the link says what a tap does now ("Hide the arrow" while the arrow is shown).
            Crossfade(ParkingRules.findAction(open), animationSpec = MekaMotion.appear(reduced), label = "find-action") { action ->
                val gold = CarGold.findIsGold(arrowShown = action == ParkingRules.HIDE_FIND)
                Text(action, style = MekaType.caption, color = carInk(gold), maxLines = 1, softWrap = false,
                    modifier = Modifier.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onFind)
                        .semantics { contentDescription = "$action: ${row.title}"; litGold = gold }.minTouch().padding(end = MekaSpace.xs + MekaSpace.xs))
            }
            Text(ParkingRules.photoAction(row.spot), style = MekaType.caption, color = carInk(CarGold.PHOTO_IS_GOLD), maxLines = 1, softWrap = false,
                modifier = Modifier.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onPhoto)
                    .semantics { contentDescription = "${ParkingRules.photoAction(row.spot)}: ${row.title}"; litGold = CarGold.PHOTO_IS_GOLD }.minTouch().padding(end = MekaSpace.xs + MekaSpace.xs))
            Text(ParkingRules.DROVE_OFF, style = MekaType.caption, color = Meka.colors.textSecondary, maxLines = 1, softWrap = false,
                modifier = Modifier.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onDroveOff)
                    .semantics { contentDescription = "${ParkingRules.DROVE_OFF}: ${row.title}" }.minTouch().padding(end = MekaSpace.xs + MekaSpace.xs))
        }
        AnimatedVisibility(
            open,
            enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
            exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
        ) {
            FindMyCar(row.spot, row.title, photoKey = "${row.spot.photoAtMs}-$photoTick")
        }
        // Walk-through 2026-12-20 A2 (g21 4): the field holds the saved bay (it was empty, showing the hint, while the bay
        // was kept); Done keeps what's typed, and once saved the field shows the bay as cleaned ("Level 2 · Row B").
        var bay by remember(row.carId, row.spot.label) { mutableStateOf(ParkingRules.bayFieldValue(row.spot.label)) }
        Field(ParkingRules.LABEL_HINT, Modifier.padding(top = MekaSpace.xxs), value = bay, onValue = { bay = it }, keep = true, onDone = onLabel)
    }
}

/** The arrow and the distance, live while shown: GPS and the compass run only while this is on screen. */
@Composable
private fun FindMyCar(spot: ParkedSpot, carTitle: String, photoKey: String) {
    val context = LocalContext.current
    val reduced = Meka.reducedMotion
    var here by remember { mutableStateOf<LocationFix?>(null) }
    var heading by remember { mutableStateOf<Double?>(null) }
    var wasClose by remember { mutableStateOf(false) }
    LaunchedEffect(spot) { ParkingStore.whereIAm(context).catch { }.collect { here = it } }
    LaunchedEffect(spot) { ParkingStore.heading(context) { here }.catch { }.collect { heading = it } }
    val view: FindView = ParkingRules.find(spot, here, heading)
    LaunchedEffect(view.close) {
        if (ParkingRules.buzz(wasClose, view)) ParkingStore.buzz(context)
        wasClose = view.close
    }
    // The arrow turns the shortest way round on a soft spring; reduced motion snaps.
    val turn = remember { Animatable(0f) }
    LaunchedEffect(view.arrowDeg) {
        val target = view.arrowDeg?.toFloat() ?: return@LaunchedEffect
        val from = turn.value
        val to = from + ParkingRules.norm180((target - from).toDouble()).toFloat()
        if (reduced) turn.snapTo(to) else turn.animateTo(to, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow))
    }
    val arrowColor by animateColorAsState(
        if (view.close) Meka.colors.accent else Meka.colors.textPrimary, MekaMotion.appear(reduced), label = "find-arrow",
    )
    Column(
        Modifier.fillMaxWidth().padding(vertical = MekaSpace.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        // Slice 4: the bay's photo over the arrow (underground it is the best guide).
        if (spot.photoAtMs != null) BayPhoto(spot.carId, photoKey, big = false, modifier = Modifier.clearAndSetSemantics { })
        val ring = Meka.colors.hairline
        if (view.arrowDeg != null) {
            Canvas(Modifier.size(120.dp).rotate(turn.value).clearAndSetSemantics { }) {
                val w = size.minDimension
                drawCircle(ring, w * 0.46f, style = Stroke(1.dp.toPx()))
                val p = Path().apply {
                    moveTo(w * 0.5f, w * 0.1f); lineTo(w * 0.7f, w * 0.62f); lineTo(w * 0.5f, w * 0.52f); lineTo(w * 0.3f, w * 0.62f); close()
                }
                drawPath(p, arrowColor)
                drawLine(arrowColor, Offset(w * 0.5f, w * 0.56f), Offset(w * 0.5f, w * 0.86f), 2.dp.toPx(), cap = StrokeCap.Round)
            }
        }
        Crossfade(view.line, animationSpec = MekaMotion.appear(reduced), label = "find-line") { l ->
            Text(l, style = MekaType.nowTitle, color = Meka.colors.textPrimary,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        view.accuracy?.let { Text(it, style = MekaType.caption, color = Meka.colors.textTertiary) }
        if (view.arrowDeg == null && here != null) Text(ParkingRules.COMPASS_HINT, style = MekaType.caption, color = Meka.colors.textTertiary)
        // Walk-through A19: Maps is the quieter way out (secondary ink), not a second gold "find" beside the arrow.
        Text(ParkingRules.MAPS, style = MekaType.caption, color = Meka.colors.textSecondary,
            modifier = Modifier.clip(RoundedCornerShape(MekaRadius.m)).semantics { contentDescription = ParkingRules.mapsSpoken(carTitle) }
                .clickable(role = Role.Button) {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ParkingRules.mapsUrl(spot))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }.minTouch().padding(MekaSpace.xs))
    }
}

/**
 * The bay's photo (slice 4), read off the phone's files away from the main thread: 96 dp tall and cropped on the card
 * and over Find my car; full width at its own shape when [big]. [key] changes when a new photo is kept, so it reloads
 * (and cross-fades over the old one).
 */
@Composable
private fun BayPhoto(carId: String, key: String, big: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val reduced = Meka.reducedMotion
    var image by remember(carId) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(carId, key) {
        image = ParkingStore.loadPhoto(context, carId, ParkingRules.PHOTO_MAX_PX)?.asImageBitmap()
    }
    Crossfade(image, animationSpec = MekaMotion.appear(reduced), label = "bay-photo") { img ->
        if (img != null) {
            val size = if (big) Modifier.fillMaxWidth().heightIn(max = 480.dp) else Modifier.fillMaxWidth().height(96.dp)
            Image(
                img, contentDescription = null,
                contentScale = if (big) ContentScale.Fit else ContentScale.Crop,
                modifier = modifier.then(size).clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised),
            )
        }
    }
}
