package os.meka.core.domain

import os.meka.core.sync.FieldValue
import os.meka.core.testing.SyncWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DataExportTest {
    private val world = SyncWorld()
    private val a = world.device("android")
    private val m = world.device("mac")

    private fun export(dev: os.meka.core.testing.Device = a) = DataExport.collect(dev.replica, dev.name, world.clock.nowMs)

    @Test
    fun nothingYetSaysSo() {
        val s = DataExport.summary(export())
        assertEquals(0, s.total)
        assertEquals("Nothing to export yet", s.totalLine)
        // Walk-through 2026-12-13 A12 (g13b 1): said once, in place of the sentence saying what exports.
        assertEquals(DataExport.EMPTY_LINE, YourDataPageRules.lead(s))
        assertFalse(DataExport.showsCount(s))
        assertEquals("", s.partsLine)
    }

    @Test
    fun exportsEveryEntityWithItsWinningFieldsAndLeavesOutDeletedOnes() {
        val keep = a.tasks.create(NewTask("Book dentist"))
        a.tasks.addChecklistItem(keep, "Find the number")
        val gone = a.tasks.create(NewTask("Mistake"))
        a.tasks.delete(gone)
        a.tasks.edit(keep, TaskEdit(notes = "Ask about Thursday"))

        val data = export()
        val tasks = data.entities.filter { it.type == EntityTypes.TASK }
        assertEquals(listOf(keep), tasks.map { it.id })
        val t = tasks.single()
        assertEquals(FieldValue.Text("Book dentist"), t.fields[ActionableFields.TITLE])
        assertEquals(FieldValue.Text("Ask about Thursday"), t.fields[ActionableFields.NOTES])
        assertEquals(t.fields.keys.sorted(), t.fields.keys.toList(), "fields in name order")
        assertTrue(t.conflicts.isEmpty())
        assertEquals(listOf(EntityTypes.TASK to 1, EntityTypes.CHECKLIST_ITEM to 1), data.counts)

        val s = DataExport.summary(data)
        assertEquals("2 items", s.totalLine)
        assertTrue(DataExport.showsCount(s))
        assertEquals("1 task · 1 step", s.partsLine)
    }

    @Test
    fun headlinesAreNotMekasDataAndStayOut() {
        a.replica.commitLocal(EntityTypes.HEADLINE, "world.1", mapOf("title" to FieldValue.Text("Story")))
        a.replica.commitLocal(EntityTypes.CONTEXT_MODE, "quiet", mapOf("quietHours" to FieldValue.Text("on;1320;420")))
        val data = export()
        assertEquals(listOf(EntityTypes.CONTEXT_MODE), data.entities.map { it.type })
        // Walk-through 2026-12-20 A9: one kind kept is its own count, with no parts line repeating it.
        assertEquals("1 setting", DataExport.summary(data).totalLine)
        assertEquals("", DataExport.summary(data).partsLine)
    }

    @Test
    fun oneKindKeptIsCountedOnceByName() {
        // Walk-through 2026-12-20 A9 (g16 9, g22 9): "6 documents", not "6 items" over "6 documents".
        val docs = ExportData("h", "android", 0, (1..6).map { ExportedEntity(EntityTypes.VAULT_DOC, "d$it", emptyMap(), emptyMap(), 0) })
        val s = DataExport.summary(docs)
        assertEquals("6 documents", s.totalLine)
        assertEquals("", s.partsLine)
        assertTrue(DataExport.onlyDocuments(s))
        // Your data counts them once; the Vault, whose own line already says "6 documents · …", leaves the count out.
        assertTrue(YourDataPageRules.showsCount(onVault = false, summary = s))
        assertFalse(YourDataPageRules.showsCount(onVault = true, summary = s))
        val one = DataExport.summary(ExportData("h", "android", 0, docs.entities.take(1)))
        assertEquals("1 document", one.totalLine)
        assertTrue(DataExport.onlyDocuments(one))

        // Two kinds keep the total over the parts, and the Vault shows that count: it holds more than its documents.
        val mixed = ExportData("h", "android", 0, docs.entities + ExportedEntity(EntityTypes.TASK, "t1", emptyMap(), emptyMap(), 0))
        val m = DataExport.summary(mixed)
        assertEquals("7 items", m.totalLine)
        assertEquals("1 task · 6 documents", m.partsLine)
        assertFalse(DataExport.onlyDocuments(m))
        assertTrue(YourDataPageRules.showsCount(onVault = true, summary = m))
        // A single kind that isn't documents still shows on the Vault.
        val tasks = DataExport.summary(ExportData("h", "android", 0, listOf(ExportedEntity(EntityTypes.TASK, "t1", emptyMap(), emptyMap(), 0))))
        assertEquals("1 task", tasks.totalLine)
        assertTrue(YourDataPageRules.showsCount(onVault = true, summary = tasks))
        // Nothing kept shows no count anywhere.
        assertFalse(YourDataPageRules.showsCount(onVault = false, summary = DataExport.summary(ExportData("h", "android", 0, emptyList()))))
    }

    @Test
    fun anUnchosenConflictKeepsBothValues() {
        val id = a.tasks.create(NewTask("Call Mum"))
        a.sync(); m.sync()
        a.goOffline(); m.goOffline()
        a.tasks.edit(id, TaskEdit(title = "Call Mum tonight"))
        world.clock.advance(1_000)
        m.tasks.edit(id, TaskEdit(title = "Call Mum Sunday"))
        a.goOnline(); m.goOnline()
        a.sync(); m.sync(); a.sync()

        val fromA = export(a).entities.single { it.id == id }
        val fromM = export(m).entities.single { it.id == id }
        val offered = fromA.conflicts.getValue(ActionableFields.TITLE)
        assertEquals(setOf(FieldValue.Text("Call Mum tonight"), FieldValue.Text("Call Mum Sunday")), offered.toSet())
        assertEquals(fromA.fields[ActionableFields.TITLE], offered.first(), "the winner comes first")
        assertEquals(fromA.fields, fromM.fields, "both devices export the same values")
        assertEquals(fromA.conflicts.mapValues { it.value.toSet() }, fromM.conflicts.mapValues { it.value.toSet() })
    }

    @Test
    fun orderIsStableByTypeThenId() {
        val g = Goals(a.replica, { "g${world.random.nextInt(1_000_000)}" }, { world.clock.nowMs })
        g.addHabit("Stretch", 7, HabitTiming.MORNING, 10)
        a.tasks.create(NewTask("B"))
        a.tasks.create(NewTask("A"))
        val e = export().entities
        assertEquals(e.sortedWith(compareBy({ DataExport.TYPES.indexOf(it.type) }, { it.id })), e)
        assertEquals(export(), export(), "the same data exports the same way")
    }

    @Test
    fun fileNameIsTheLocalDay() {
        val ms = CivilDate.toEpochDay(2026, 10, 7) * CivilDate.DAY_MS + 2 * 3_600_000L
        assertEquals("navilife-export-2026-10-07.json", DataExport.fileName(ms, LocalCalendar.UTC))
    }

    @Test
    fun introNamesDocumentsAndTheDevice() {
        assertTrue("documents" in DataExport.intro(DataExport.PHONE), "the Vault's documents are in the file")
        assertTrue(DataExport.intro(DataExport.MAC).startsWith("Export saves everything on this Mac "))
        assertFalse("Vault lands" in DataExport.intro(DataExport.PHONE))
        assertTrue(DataExport.TYPES.contains(EntityTypes.VAULT_DOC))
    }
}
