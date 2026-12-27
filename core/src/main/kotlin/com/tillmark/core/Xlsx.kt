package com.tillmark.core

import java.io.OutputStream
import java.math.BigDecimal
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Writes a one-sheet Excel workbook. Dates and amounts are real numbers, so they sort and add up. */
object Xlsx {
    private const val STYLE_BOLD = 1
    private const val STYLE_DATE = 2
    private const val STYLE_AMOUNT = 3

    /** Lines are written in the order given. */
    fun write(out: OutputStream, lines: List<LedgerLine>, kind: BookKind = BookKind.BUSINESS) {
        val words = ReportWords(kind)
        val rows = StringBuilder()
        val headings = listOf(
            "Date", "Time", "Party", "Remark", "Category", "Payment mode", words.inLabel, words.outLabel, words.balanceLabel,
        )
        rows.append(row(1, headings.mapIndexed { i, text -> text(i, 1, text, STYLE_BOLD) }))
        lines.forEachIndexed { index, line ->
            val r = index + 2
            val e = line.entry
            rows.append(
                row(
                    r,
                    listOf(
                        number(0, r, dateSerial(e.date).toString(), STYLE_DATE),
                        text(1, r, "%02d:%02d".format(java.util.Locale.ROOT, e.minuteOfDay / 60, e.minuteOfDay % 60)),
                        text(2, r, e.party),
                        text(3, r, e.remark),
                        text(4, r, e.category),
                        text(5, r, e.mode),
                        if (e.isIn) amount(6, r, e.amountMinor) else "",
                        if (e.isIn) "" else amount(7, r, e.amountMinor),
                        amount(8, r, words.balance(line.balanceMinor)),
                    ),
                ),
            )
        }
        val sheet = "$XML<worksheet xmlns=\"$MAIN\"><cols><col min=\"1\" max=\"9\" width=\"16\" customWidth=\"1\"/></cols>" +
            "<sheetData>$rows</sheetData></worksheet>"

        ZipOutputStream(out).use { zip ->
            zip.file("[Content_Types].xml", CONTENT_TYPES)
            zip.file("_rels/.rels", ROOT_RELS)
            zip.file("xl/workbook.xml", WORKBOOK)
            zip.file("xl/_rels/workbook.xml.rels", WORKBOOK_RELS)
            zip.file("xl/styles.xml", STYLES)
            zip.file("xl/worksheets/sheet1.xml", sheet)
        }
    }

    /** Excel counts days from 1899-12-30. */
    fun dateSerial(date: LocalDate): Long = date.toEpochDay() + 25_569

    private fun ZipOutputStream.file(name: String, content: String) {
        putNextEntry(ZipEntry(name))
        write(content.toByteArray())
        closeEntry()
    }

    private fun row(r: Int, cells: List<String>) = "<row r=\"$r\">${cells.joinToString("")}</row>"

    private fun ref(column: Int, r: Int) = "${'A' + column}$r"

    private fun number(column: Int, r: Int, value: String, style: Int) =
        "<c r=\"${ref(column, r)}\" s=\"$style\"><v>$value</v></c>"

    private fun amount(column: Int, r: Int, minor: Long) =
        number(column, r, BigDecimal.valueOf(minor).movePointLeft(2).toPlainString(), STYLE_AMOUNT)

    private fun text(column: Int, r: Int, value: String, style: Int = 0): String =
        if (value.isEmpty()) "" else
            "<c r=\"${ref(column, r)}\" s=\"$style\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${escape(value)}</t></is></c>"

    private fun escape(value: String) = buildString {
        for (char in value) when {
            char == '&' -> append("&amp;")
            char == '<' -> append("&lt;")
            char == '>' -> append("&gt;")
            char < ' ' && char != '\n' && char != '\t' -> Unit
            char == '\uFFFE' || char == '\uFFFF' -> Unit
            else -> append(char)
        }
    }

    private const val XML = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
    private const val MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val DOC_RELS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val PACKAGE_RELS = "http://schemas.openxmlformats.org/package/2006/relationships"
    private const val TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml"

    private const val CONTENT_TYPES = "$XML<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
        "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
        "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
        "<Override PartName=\"/xl/workbook.xml\" ContentType=\"$TYPE.sheet.main+xml\"/>" +
        "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"$TYPE.worksheet+xml\"/>" +
        "<Override PartName=\"/xl/styles.xml\" ContentType=\"$TYPE.styles+xml\"/></Types>"
    private const val ROOT_RELS = "$XML<Relationships xmlns=\"$PACKAGE_RELS\">" +
        "<Relationship Id=\"rId1\" Type=\"$DOC_RELS/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>"
    private const val WORKBOOK = "$XML<workbook xmlns=\"$MAIN\" xmlns:r=\"$DOC_RELS\">" +
        "<sheets><sheet name=\"Entries\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>"
    private const val WORKBOOK_RELS = "$XML<Relationships xmlns=\"$PACKAGE_RELS\">" +
        "<Relationship Id=\"rId1\" Type=\"$DOC_RELS/worksheet\" Target=\"worksheets/sheet1.xml\"/>" +
        "<Relationship Id=\"rId2\" Type=\"$DOC_RELS/styles\" Target=\"styles.xml\"/></Relationships>"
    private const val STYLES = "$XML<styleSheet xmlns=\"$MAIN\">" +
        "<fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts>" +
        "<fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill></fills>" +
        "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>" +
        "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>" +
        "<cellXfs count=\"4\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>" +
        "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/>" +
        "<xf numFmtId=\"14\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/>" +
        "<xf numFmtId=\"4\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/></cellXfs></styleSheet>"
}
