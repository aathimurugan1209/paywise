package com.mani.envelopex.data.export

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.mani.envelopex.domain.model.MonthSnapshot
import com.mani.envelopex.util.CsvExport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Writes a monthly CSV to cache and returns a shareable content Uri. */
class ReportExporter(private val context: Context) {

    suspend fun exportMonthCsv(snapshot: MonthSnapshot): Uri = withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(directory, CsvExport.fileName(snapshot.cycle.yearMonth))
        file.writeText(CsvExport.monthCsv(snapshot), Charsets.UTF_8)
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
}
