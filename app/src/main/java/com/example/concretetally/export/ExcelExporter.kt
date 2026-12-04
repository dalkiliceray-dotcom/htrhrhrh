package com.example.concretetally.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.concretetally.data.ConcreteTally
import org.apache.poi.ss.usermodel.FillPatternType
import org.apache.poi.ss.usermodel.IndexedColors
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object ExcelExporter {

    fun exportAndShare(context: Context, tallies: List<ConcreteTally>) {
        val workbook = XSSFWorkbook()
        val sheet = workbook.createSheet("Concrete Tallies")

        val headerStyle = workbook.createCellStyle().apply {
            fillForegroundColor = IndexedColors.GREY_25_PERCENT.index
            fillPattern = FillPatternType.SOLID_FOREGROUND
            setFont(workbook.createFont().apply { bold = true })
        }

        val headers = listOf("Date & Time", "Ticket #", "Truck #", "Volume", "Mix Grade", "Slump")
        val headerRow = sheet.createRow(0)
        headers.forEachIndexed { colIndex, title ->
            headerRow.createCell(colIndex).apply {
                setCellValue(title)
                cellStyle = headerStyle
            }
        }

        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.systemDefault())

        tallies.forEachIndexed { index, tally ->
            val row = sheet.createRow(index + 1)
            row.createCell(0).setCellValue(formatter.format(Instant.ofEpochMilli(tally.timestamp)))
            row.createCell(1).setCellValue(tally.ticketNumber)
            row.createCell(2).setCellValue(tally.truckNumber)
            row.createCell(3).setCellValue(tally.volume)
            row.createCell(4).setCellValue(tally.mixGrade)
            row.createCell(5).setCellValue(tally.slump)
        }

        if (tallies.isNotEmpty()) {
            val totalRowIdx = tallies.size + 1
            val totalRow = sheet.createRow(totalRowIdx)
            totalRow.createCell(2).setCellValue("TOTAL VOLUME:")
            totalRow.createCell(3).cellFormula = "SUM(D2:D$totalRowIdx)"
        }

        val widths = listOf(20, 16, 14, 12, 16, 12)
        widths.forEachIndexed { idx, w -> sheet.setColumnWidth(idx, w * 256) }

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val fileName = "Concrete_Tallies_${System.currentTimeMillis()}.xlsx"
        val file = File(exportDir, fileName)

        FileOutputStream(file).use { out ->
            workbook.write(out)
        }
        workbook.close()

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        context.startActivity(
            Intent.createChooser(shareIntent, "Export Concrete Tallies (.xlsx)")
        )
    }
}
