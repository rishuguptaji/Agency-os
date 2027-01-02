package com.example.ui.reports

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.firestore.todayIsoDateIst
import com.example.ui.screens.DashboardMetrics
import com.example.ui.screens.TeamWorkloadItem
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

data class PdfReportOptions(
    val capacityHours: Int = 40,
    val includeWorkload: Boolean = true,
    val includeDeliverables: Boolean = true,
    val includeMilestones: Boolean = true,
    val generatedByEmail: String = "",
    val generatedByRole: String = ""
)

/**
 * Generates an executive multi-page A4 vector PDF report for AgencyOS
 * containing Team Workload (with embedded grouped bar chart), Project Deliverables,
 * and Agency Milestones summary tables.
 */
object AgencyPdfReportGenerator {

    private const val PAGE_W = 595 // A4 width in pt
    private const val PAGE_H = 842 // A4 height in pt
    private const val MARGIN = 36f
    private const val CONTENT_W = PAGE_W - (MARGIN * 2f)
    private const val FOOTER_Y = PAGE_H - 26f
    private const val MAX_Y = PAGE_H - 48f

    // Report brand palette (print-safe, crisp contrast on white paper)
    private val COLOR_NAVY = Color.rgb(15, 23, 42)
    private val COLOR_PRIMARY = Color.rgb(37, 99, 235)
    private val COLOR_SUCCESS = Color.rgb(5, 150, 105)
    private val COLOR_WARNING = Color.rgb(217, 119, 6)
    private val COLOR_ERROR = Color.rgb(220, 38, 38)
    private val COLOR_INK = Color.rgb(17, 24, 39)
    private val COLOR_MUTED = Color.rgb(100, 116, 139)
    private val COLOR_BORDER = Color.rgb(226, 232, 240)
    private val COLOR_ROW_ALT = Color.rgb(248, 250, 252)
    private val COLOR_BADGE_BG = Color.rgb(239, 246, 255)
    private val COLOR_CAP_BAR = Color.rgb(226, 232, 240)

    fun defaultFilename(): String {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return "AgencyOS-Summary-$date.pdf"
    }

    fun generateToStream(
        metrics: DashboardMetrics,
        options: PdfReportOptions,
        outputStream: OutputStream
    ) {
        val document = PdfDocument()
        try {
            val renderer = PdfReportRenderer(document, metrics, options)
            renderer.render()
            document.writeTo(outputStream)
            outputStream.flush()
        } finally {
            document.close()
        }
    }

    fun generateToCacheFile(
        context: Context,
        metrics: DashboardMetrics,
        options: PdfReportOptions
    ): File {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        // Clean stale cached reports older than 1 hour so cache stays lean
        val cutoff = System.currentTimeMillis() - 3_600_000L
        dir.listFiles()?.forEach { f -> if (f.lastModified() < cutoff) f.delete() }
        val file = File(dir, defaultFilename())
        FileOutputStream(file).use { out ->
            generateToStream(metrics, options, out)
        }
        return file
    }

    private class PdfReportRenderer(
        private val document: PdfDocument,
        private val metrics: DashboardMetrics,
        private val options: PdfReportOptions
    ) {
        private val today = todayIsoDateIst()
        private val timestamp = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date())
        private val pages = mutableListOf<PdfDocument.Page>()
        private var currentPage: PdfDocument.Page? = null
        private var canvas: Canvas? = null
        private var y = MARGIN

        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        fun render() {
            startNewPage()
            drawHeaderBanner()
            drawExecutiveKpis()

            if (options.includeWorkload) {
                drawWorkloadSection()
            }
            if (options.includeDeliverables) {
                drawDeliverablesSection()
            }
            if (options.includeMilestones) {
                drawMilestonesSection()
            }

            finishAllPagesWithFooters()
        }

        private fun startNewPage() {
            currentPage?.let { prev ->
                drawFooter(prev.canvas, pages.size, null)
                document.finishPage(prev)
            }
            val info = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pages.size + 1).create()
            val page = document.startPage(info)
            currentPage = page
            canvas = page.canvas
            y = MARGIN
            if (pages.isNotEmpty()) {
                fillPaint.color = COLOR_PRIMARY
                page.canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 2f, fillPaint)
                textPaint.apply {
                    color = COLOR_MUTED
                    textSize = 8f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                }
                page.canvas.drawText("AgencyOS — Executive Summary Report (cont.)", MARGIN, y + 12f, textPaint)
                y += 24f
            }
            pages.add(page)
        }

        private fun finishAllPagesWithFooters() {
            currentPage?.let { last ->
                drawFooter(last.canvas, pages.size, pages.size)
                document.finishPage(last)
            }
        }

        private fun ensureSpaceClean(requiredHeight: Float) {
            if (y + requiredHeight > MAX_Y) {
                startNewPage()
            }
        }

        private fun drawFooter(c: Canvas, pageNum: Int, totalPages: Int?) {
            strokePaint.apply {
                color = COLOR_BORDER
                strokeWidth = 0.75f
                pathEffect = null
            }
            c.drawLine(MARGIN, FOOTER_Y - 12f, MARGIN + CONTENT_W, FOOTER_Y - 12f, strokePaint)
            textPaint.apply {
                color = COLOR_MUTED
                textSize = 8f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                textAlign = Paint.Align.LEFT
            }
            c.drawText("AgencyOS · Confidential Summary · Generated $timestamp", MARGIN, FOOTER_Y, textPaint)
            textPaint.textAlign = Paint.Align.RIGHT
            val label = if (totalPages != null) "Page $pageNum of $totalPages" else "Page $pageNum"
            c.drawText(label, MARGIN + CONTENT_W, FOOTER_Y, textPaint)
            textPaint.textAlign = Paint.Align.LEFT
        }

        private fun drawHeaderBanner() {
            val c = canvas ?: return
            val h = 76f
            val rect = RectF(MARGIN, y, MARGIN + CONTENT_W, y + h)
            fillPaint.color = COLOR_NAVY
            c.drawRoundRect(rect, 10f, 10f, fillPaint)

            // Accent stripe on left
            fillPaint.color = COLOR_PRIMARY
            c.drawRoundRect(RectF(MARGIN, y, MARGIN + 6f, y + h), 3f, 3f, fillPaint)

            textPaint.apply {
                color = Color.WHITE
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.LEFT
            }
            c.drawText("AgencyOS", MARGIN + 20f, y + 29f, textPaint)

            textPaint.apply {
                color = Color.rgb(191, 219, 254)
                textSize = 11f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }
            c.drawText("Workload & Project Deliverables Report", MARGIN + 20f, y + 46f, textPaint)

            val metaLine = buildString {
                append("Generated: $timestamp")
                if (options.generatedByEmail.isNotBlank()) append("  ·  By: ${options.generatedByEmail}")
                if (options.generatedByRole.isNotBlank()) append(" (${options.generatedByRole.replace('_', ' ')})")
            }
            textPaint.apply {
                color = Color.rgb(148, 163, 184)
                textSize = 8.5f
            }
            c.drawText(truncate(metaLine, 92), MARGIN + 20f, y + 62f, textPaint)

            // Capacity benchmark pill top-right
            val badgeText = "${options.capacityHours}h Cap Benchmark"
            val badgeW = 98f
            val badgeRect = RectF(MARGIN + CONTENT_W - badgeW - 14f, y + 18f, MARGIN + CONTENT_W - 14f, y + 38f)
            fillPaint.color = COLOR_PRIMARY
            c.drawRoundRect(badgeRect, 10f, 10f, fillPaint)
            textPaint.apply {
                color = Color.WHITE
                textSize = 8f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            c.drawText(badgeText, badgeRect.centerX(), badgeRect.centerY() + 3f, textPaint)
            textPaint.textAlign = Paint.Align.LEFT

            y += h + 16f
        }

        private fun drawExecutiveKpis() {
            val c = canvas ?: return
            val totalLoggedHours = metrics.teamWorkload.sumOf { it.loggedMinutes } / 60f
            val totalCapacity = metrics.teamWorkload.size * options.capacityHours
            val utilPct = if (totalCapacity > 0) ((totalLoggedHours / totalCapacity) * 100f).roundToInt() else 0
            val msDone = metrics.agencyMilestones.count {
                it.milestone.status == "completed" || it.milestone.progressPercent >= 100L
            }

            val kpis = listOf(
                Triple("ACTIVE PROJECTS", metrics.activeProjects.toString(), "${metrics.avgProjectProgress}% avg progress"),
                Triple("DELIVERABLES", metrics.activeDeliverables.size.toString(), "${metrics.activeDeliverables.count { it.deliverable.status == "submitted" }} in review"),
                Triple("MILESTONES", "$msDone / ${metrics.agencyMilestones.size}", "completed phases"),
                Triple("TEAM UTILIZATION", "$utilPct%", "${fmt1(totalLoggedHours)}h / ${totalCapacity}h cap")
            )

            val gap = 8f
            val cardW = (CONTENT_W - gap * (kpis.size - 1)) / kpis.size
            val cardH = 54f
            kpis.forEachIndexed { idx, (title, value, sub) ->
                val x = MARGIN + idx * (cardW + gap)
                val rect = RectF(x, y, x + cardW, y + cardH)
                fillPaint.color = COLOR_ROW_ALT
                c.drawRoundRect(rect, 7f, 7f, fillPaint)
                strokePaint.apply {
                    color = COLOR_BORDER
                    strokeWidth = 0.8f
                    pathEffect = null
                }
                c.drawRoundRect(rect, 7f, 7f, strokePaint)

                textPaint.apply {
                    color = COLOR_MUTED
                    textSize = 7f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                c.drawText(title, x + 9f, y + 15f, textPaint)

                textPaint.apply {
                    color = COLOR_INK
                    textSize = 15f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                c.drawText(value, x + 9f, y + 34f, textPaint)

                textPaint.apply {
                    color = COLOR_MUTED
                    textSize = 7.5f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                }
                c.drawText(truncate(sub, 24), x + 9f, y + 46f, textPaint)
            }

            y += cardH + 18f
        }

        private fun drawSectionHeader(title: String, subtitle: String) {
            ensureSpaceClean(42f)
            val c = canvas ?: return
            fillPaint.color = COLOR_PRIMARY
            c.drawRoundRect(RectF(MARGIN, y + 1f, MARGIN + 3.5f, y + 24f), 2f, 2f, fillPaint)

            textPaint.apply {
                color = COLOR_INK
                textSize = 12.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            c.drawText(title, MARGIN + 10f, y + 12f, textPaint)

            textPaint.apply {
                color = COLOR_MUTED
                textSize = 8.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }
            c.drawText(subtitle, MARGIN + 10f, y + 24f, textPaint)
            y += 32f
        }

        private fun drawWorkloadSection() {
            val members = metrics.teamWorkload.sortedByDescending { it.loggedMinutes }
            drawSectionHeader(
                title = "Team Workload & Capacity Summary",
                subtitle = "Active logged hours vs ${options.capacityHours}h weekly capacity benchmark (${members.size} members)"
            )
            if (members.isEmpty()) {
                drawEmptyNote("No team workload records available.")
                return
            }

            // Embedded vector grouped bar chart (up to 10 members for legibility)
            drawWorkloadBarChart(members.take(10))

            // Workload summary table
            val colXs = floatArrayOf(MARGIN, MARGIN + 178f, MARGIN + 230f, MARGIN + 292f, MARGIN + 350f, MARGIN + 408f, MARGIN + 462f)
            val headers = listOf("Member", "Projects", "Tasks", "Active Hrs", "Capacity", "Util %", "Status")
            drawTableHeader(colXs, headers)

            members.forEachIndexed { idx, m ->
                ensureSpaceClean(20f)
                val c = canvas ?: return
                val rowH = 19f
                if (idx % 2 == 1) {
                    fillPaint.color = COLOR_ROW_ALT
                    c.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + rowH, fillPaint)
                }
                val activeHrs = m.loggedMinutes / 60f
                val utilPct = ((activeHrs / options.capacityHours.toFloat()) * 100f).roundToInt()
                val (statusText, statusColor) = when {
                    activeHrs > options.capacityHours || m.overdueTasks > 0 -> "High Load" to COLOR_ERROR
                    utilPct >= 85 -> "Balanced" to COLOR_WARNING
                    else -> "Healthy" to COLOR_SUCCESS
                }
                val taskStr = if (m.overdueTasks > 0) "${m.activeTasks} (${m.overdueTasks}!)" else "${m.activeTasks}"

                drawRowCell(c, truncate(m.name, 28), colXs[0] + 4f, y + 12.5f, COLOR_INK, bold = true)
                drawRowCell(c, m.activeProjects.toString(), colXs[1] + 4f, y + 12.5f, COLOR_INK)
                drawRowCell(c, taskStr, colXs[2] + 4f, y + 12.5f, if (m.overdueTasks > 0) COLOR_ERROR else COLOR_INK)
                drawRowCell(c, "${fmt1(activeHrs)}h", colXs[3] + 4f, y + 12.5f, COLOR_PRIMARY, bold = true)
                drawRowCell(c, "${options.capacityHours}h", colXs[4] + 4f, y + 12.5f, COLOR_MUTED)
                drawRowCell(c, "$utilPct%", colXs[5] + 4f, y + 12.5f, statusColor, bold = true)
                drawRowCell(c, statusText, colXs[6] + 4f, y + 12.5f, statusColor, bold = true)

                y += rowH
                drawRowDivider(c)
            }
            y += 16f
        }

        private fun drawWorkloadBarChart(members: List<TeamWorkloadItem>) {
            val chartBlockH = 148f
            ensureSpaceClean(chartBlockH + 12f)
            val c = canvas ?: return

            val boxRect = RectF(MARGIN, y, MARGIN + CONTENT_W, y + chartBlockH)
            fillPaint.color = Color.WHITE
            c.drawRoundRect(boxRect, 8f, 8f, fillPaint)
            strokePaint.apply {
                color = COLOR_BORDER
                strokeWidth = 0.8f
                pathEffect = null
            }
            c.drawRoundRect(boxRect, 8f, 8f, strokePaint)

            // Legend top-left
            val legY = y + 15f
            fillPaint.color = COLOR_PRIMARY
            c.drawCircle(MARGIN + 16f, legY - 3f, 3.5f, fillPaint)
            drawRowCell(c, "Active Hours", MARGIN + 23f, legY, COLOR_MUTED, size = 7.5f)
            fillPaint.color = COLOR_CAP_BAR
            c.drawCircle(MARGIN + 90f, legY - 3f, 3.5f, fillPaint)
            drawRowCell(c, "Capacity (${options.capacityHours}h)", MARGIN + 97f, legY, COLOR_MUTED, size = 7.5f)
            fillPaint.color = COLOR_ERROR
            c.drawCircle(MARGIN + 178f, legY - 3f, 3.5f, fillPaint)
            drawRowCell(c, "Over Capacity", MARGIN + 185f, legY, COLOR_MUTED, size = 7.5f)

            val plotLeft = MARGIN + 34f
            val plotRight = MARGIN + CONTENT_W - 14f
            val plotTop = y + 28f
            val plotBottom = y + chartBlockH - 24f
            val plotH = plotBottom - plotTop
            val plotW = plotRight - plotLeft

            val peak = max(
                options.capacityHours.toFloat() * 1.15f,
                ((members.maxOfOrNull { it.loggedMinutes } ?: 0L) / 60f) * 1.15f
            )
            val axisMax = (ceil(peak / 10f) * 10f).coerceAtLeast(10f)

            // Horizontal gridlines & Y labels
            for (i in 0..4) {
                val frac = i / 4f
                val gy = plotBottom - frac * plotH
                strokePaint.apply {
                    color = COLOR_BORDER
                    strokeWidth = 0.6f
                    pathEffect = null
                }
                c.drawLine(plotLeft, gy, plotRight, gy, strokePaint)
                textPaint.apply {
                    color = COLOR_MUTED
                    textSize = 7f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                    textAlign = Paint.Align.RIGHT
                }
                c.drawText("${(axisMax * frac).roundToInt()}h", plotLeft - 5f, gy + 2.5f, textPaint)
            }
            textPaint.textAlign = Paint.Align.LEFT

            // Dashed capacity threshold line
            val capLineY = plotBottom - ((options.capacityHours / axisMax).coerceIn(0f, 1f) * plotH)
            strokePaint.apply {
                color = COLOR_WARNING
                strokeWidth = 1f
                pathEffect = DashPathEffect(floatArrayOf(5f, 4f), 0f)
            }
            c.drawLine(plotLeft, capLineY, plotRight, capLineY, strokePaint)
            strokePaint.pathEffect = null

            // Grouped bars
            val groupW = plotW / members.size.coerceAtLeast(1)
            val barW = ((groupW * 0.62f) / 2f).coerceIn(6f, 20f)
            val gap = 2.5f

            members.forEachIndexed { idx, member ->
                val centerX = plotLeft + (idx + 0.5f) * groupW
                val activeHrs = member.loggedMinutes / 60f
                val activeColor = when {
                    activeHrs > options.capacityHours -> COLOR_ERROR
                    activeHrs >= options.capacityHours * 0.85f -> COLOR_WARNING
                    activeHrs >= options.capacityHours * 0.55f -> COLOR_PRIMARY
                    else -> COLOR_SUCCESS
                }

                // Active bar (left)
                val activeH = ((activeHrs / axisMax).coerceIn(0f, 1f) * plotH).coerceAtLeast(2f)
                fillPaint.color = activeColor
                c.drawRoundRect(
                    RectF(centerX - barW - (gap / 2f), plotBottom - activeH, centerX - (gap / 2f), plotBottom),
                    3f, 3f, fillPaint
                )

                // Capacity bar (right)
                val capH = ((options.capacityHours / axisMax).coerceIn(0f, 1f) * plotH).coerceAtLeast(2f)
                fillPaint.color = COLOR_CAP_BAR
                c.drawRoundRect(
                    RectF(centerX + (gap / 2f), plotBottom - capH, centerX + (gap / 2f) + barW, plotBottom),
                    3f, 3f, fillPaint
                )

                // X-axis label
                val shortName = member.name.trim().split(" ").firstOrNull().orEmpty().take(8).ifBlank { "?" }
                textPaint.apply {
                    color = COLOR_MUTED
                    textSize = 7f
                    textAlign = Paint.Align.CENTER
                }
                c.drawText(shortName, centerX, plotBottom + 11f, textPaint)
            }
            textPaint.textAlign = Paint.Align.LEFT

            y += chartBlockH + 12f
        }

        private fun drawDeliverablesSection() {
            val items = metrics.activeDeliverables
            val submitted = items.count { it.deliverable.status == "submitted" }
            val changes = items.count { it.deliverable.status == "changes_requested" }
            val approved = items.count { it.deliverable.status == "approved" }
            val draft = items.count { it.deliverable.status == "draft" }

            drawSectionHeader(
                title = "Project Deliverables Summary",
                subtitle = "${items.size} total · $submitted in review · $changes changes requested · $draft draft · $approved approved"
            )
            if (items.isEmpty()) {
                drawEmptyNote("No active project deliverables found.")
                return
            }

            val colXs = floatArrayOf(MARGIN, MARGIN + 178f, MARGIN + 296f, MARGIN + 382f, MARGIN + 444f)
            val headers = listOf("Deliverable", "Project", "Client", "Due Date", "Status")
            drawTableHeader(colXs, headers)

            items.forEachIndexed { idx, item ->
                ensureSpaceClean(20f)
                val c = canvas ?: return
                val del = item.deliverable
                val rowH = 19f
                if (idx % 2 == 1) {
                    fillPaint.color = COLOR_ROW_ALT
                    c.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + rowH, fillPaint)
                }
                val isOverdue = del.status != "approved" && del.dueDate.isNotBlank() && del.dueDate < today
                val (label, color) = when {
                    isOverdue -> "Overdue" to COLOR_ERROR
                    del.status == "approved" -> "Approved" to COLOR_SUCCESS
                    del.status == "changes_requested" -> "Changes Req." to COLOR_ERROR
                    del.status == "submitted" -> "In Review" to COLOR_WARNING
                    else -> "Draft" to COLOR_MUTED
                }
                drawRowCell(c, truncate(del.title, 29), colXs[0] + 4f, y + 12.5f, COLOR_INK, bold = true)
                drawRowCell(c, truncate(item.projectName.ifBlank { item.projectCode }, 19), colXs[1] + 4f, y + 12.5f, COLOR_MUTED)
                drawRowCell(c, truncate(item.clientName.ifBlank { "-" }, 14), colXs[2] + 4f, y + 12.5f, COLOR_MUTED)
                drawRowCell(c, del.dueDate.ifBlank { "-" }, colXs[3] + 4f, y + 12.5f, if (isOverdue) COLOR_ERROR else COLOR_INK)
                drawRowCell(c, label, colXs[4] + 4f, y + 12.5f, color, bold = true)

                y += rowH
                drawRowDivider(c)
            }
            y += 16f
        }

        private fun drawMilestonesSection() {
            val items = metrics.agencyMilestones
            val completed = items.count { it.milestone.status == "completed" || it.milestone.progressPercent >= 100L }

            drawSectionHeader(
                title = "Agency Milestones Timeline",
                subtitle = "$completed of ${items.size} completed across active projects"
            )
            if (items.isEmpty()) {
                drawEmptyNote("No agency milestones recorded yet.")
                return
            }

            val colXs = floatArrayOf(MARGIN, MARGIN + 190f, MARGIN + 332f, MARGIN + 398f, MARGIN + 448f)
            val headers = listOf("Milestone", "Project", "Due Date", "Progress", "Status")
            drawTableHeader(colXs, headers)

            items.forEachIndexed { idx, item ->
                ensureSpaceClean(20f)
                val c = canvas ?: return
                val ms = item.milestone
                val rowH = 19f
                if (idx % 2 == 1) {
                    fillPaint.color = COLOR_ROW_ALT
                    c.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + rowH, fillPaint)
                }
                val isDone = ms.status == "completed" || ms.progressPercent >= 100L
                val isOverdue = !isDone && ms.dueDate.isNotBlank() && ms.dueDate < today
                val (label, color) = when {
                    isDone -> "Completed" to COLOR_SUCCESS
                    isOverdue -> "Overdue" to COLOR_ERROR
                    ms.status == "blocked" -> "Blocked" to COLOR_ERROR
                    ms.status == "in_progress" || ms.progressPercent > 0L -> "In Progress" to COLOR_PRIMARY
                    else -> "Pending" to COLOR_MUTED
                }
                drawRowCell(c, truncate(ms.title, 31), colXs[0] + 4f, y + 12.5f, COLOR_INK, bold = true)
                drawRowCell(c, truncate(item.projectName.ifBlank { item.projectCode }, 23), colXs[1] + 4f, y + 12.5f, COLOR_MUTED)
                drawRowCell(c, ms.dueDate.ifBlank { "-" }, colXs[2] + 4f, y + 12.5f, if (isOverdue) COLOR_ERROR else COLOR_INK)
                drawRowCell(c, "${ms.progressPercent.coerceIn(0L, 100L)}%", colXs[3] + 4f, y + 12.5f, color, bold = true)
                drawRowCell(c, label, colXs[4] + 4f, y + 12.5f, color, bold = true)

                y += rowH
                drawRowDivider(c)
            }
            y += 12f
        }

        private fun drawTableHeader(colXs: FloatArray, headers: List<String>) {
            ensureSpaceClean(22f)
            val c = canvas ?: return
            fillPaint.color = COLOR_BADGE_BG
            c.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 20f, fillPaint)
            headers.forEachIndexed { idx, h ->
                textPaint.apply {
                    color = COLOR_NAVY
                    textSize = 8f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                c.drawText(h.uppercase(Locale.US), colXs[idx] + 4f, y + 13f, textPaint)
            }
            y += 20f
            drawRowDivider(c)
        }

        private fun drawRowCell(
            c: Canvas,
            text: String,
            x: Float,
            baselineY: Float,
            color: Int,
            bold: Boolean = false,
            size: Float = 8f
        ) {
            textPaint.apply {
                this.color = color
                this.textSize = size
                typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
            }
            c.drawText(text, x, baselineY, textPaint)
        }

        private fun drawRowDivider(c: Canvas) {
            strokePaint.apply {
                color = COLOR_BORDER
                strokeWidth = 0.5f
                pathEffect = null
            }
            c.drawLine(MARGIN, y, MARGIN + CONTENT_W, y, strokePaint)
        }

        private fun drawEmptyNote(message: String) {
            ensureSpaceClean(26f)
            val c = canvas ?: return
            drawRowCell(c, message, MARGIN + 8f, y + 14f, COLOR_MUTED, size = 8.5f)
            y += 24f
        }

        private fun truncate(value: String, maxChars: Int): String =
            if (value.length <= maxChars) value else value.take(maxChars - 1) + "…"

        private fun fmt1(value: Float): String = String.format(Locale.US, "%.1f", value)
    }
}
