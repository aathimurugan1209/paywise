package com.mani.envelopex.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvExportTest {

    @Test
    fun escapesOnlyWhenNeeded() {
        assertEquals("simple", CsvExport.escape("simple"))
        assertEquals("", CsvExport.escape(null))
        assertEquals("\"a,b\"", CsvExport.escape("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", CsvExport.escape("say \"hi\""))
        assertEquals("\"line\nbreak\"", CsvExport.escape("line\nbreak"))
    }

    @Test
    fun fileNameUsesYearMonth() {
        assertEquals("envelopex-2026-12.csv", CsvExport.fileName("2026-12"))
    }
}
