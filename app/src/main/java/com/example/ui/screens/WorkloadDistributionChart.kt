package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalAgencyStatusColors
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

private val CAPACITY_OPTIONS = listOf(20, 32, 40)

/**
 * Native Jetpack Compose grouped bar chart comparing each team member's
 * active logged hours against their weekly capacity benchmark.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkloadDistributionChartCard(
    teamWorkload: List<TeamWorkloadItem>,
    onMemberClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalAgencyStatusColors.current
    var capacityHours by remember { mutableIntStateOf(40) }
    var selectedUid by remember { mutableStateOf<String?>(null) }

    val members = remember(teamWorkload) {
        teamWorkload.sortedByDescending { it.loggedMinutes }.take(12)
    }

    val totalActiveHours = remember(members) {
        members.sumOf { it.loggedMinutes } / 60f
    }
    val totalCapacityHours = members.size * capacityHours
    val overallUtilPct = if (totalCapacityHours > 0) {
        ((totalActiveHours / totalCapacityHours.toFloat()) * 100f).roundToInt()
    } else 0

    val maxActiveHours = remember(members) {
        (members.maxOfOrNull { it.loggedMinutes } ?: 0L) / 60f
    }
    // Dynamically lift Y-axis ceiling when someone exceeds capacity so bars never clip.
    val axisMaxHours = remember(maxActiveHours, capacityHours) {
        val rawPeak = max(capacityHours.toFloat() * 1.15f, maxActiveHours * 1.15f)
        (ceil(rawPeak / 10f) * 10f).coerceAtLeast(10f)
    }
    val yTicks = remember(axisMaxHours) {
        listOf(axisMaxHours, axisMaxHours * 0.75f, axisMaxHours * 0.5f, axisMaxHours * 0.25f, 0f)
    }
    val selectedMember = remember(members, selectedUid) {
        members.firstOrNull { it.userUid == selectedUid } ?: members.firstOrNull()
    }
    val hasAnyLoggedHours = members.any { it.loggedMinutes > 0L }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dash_workload_chart_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + capacity selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BarChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.dash_chart_workload_title),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.dash_chart_workload_subtitle, capacityHours),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Capacity benchmark chips (20h / 32h / 40h)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CAPACITY_OPTIONS.forEach { hrs ->
                    FilterChip(
                        selected = capacityHours == hrs,
                        onClick = { capacityHours = hrs },
                        label = { Text(stringResource(R.string.dash_chart_cap_chip, hrs)) },
                        modifier = Modifier.testTag("dash_chart_cap_$hrs")
                    )
                }
            }

            // Legend row
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ChartLegendItem(
                    color = MaterialTheme.colorScheme.primary,
                    label = stringResource(R.string.dash_chart_legend_active)
                )
                ChartLegendItem(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    label = stringResource(R.string.dash_chart_legend_capacity)
                )
                ChartLegendItem(
                    color = statusColors.error,
                    label = stringResource(R.string.dash_chart_legend_over)
                )
            }

            // Interactive grouped bar chart area
            val chartHeight = 188.dp
            val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            val capacityLineColor = statusColors.warning
            val capacityBarColor = MaterialTheme.colorScheme.surfaceVariant
            val capacityBarStroke = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(chartHeight + 34.dp),
                verticalAlignment = Alignment.Top
            ) {
                // Y-axis ticks
                Column(
                    modifier = Modifier
                        .width(34.dp)
                        .height(chartHeight)
                        .padding(vertical = 2.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End
                ) {
                    yTicks.forEach { tick ->
                        Text(
                            text = "${tick.roundToInt()}h",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Gridlines + grouped bars
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    // Background gridlines & dashed capacity reference line
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(chartHeight)
                    ) {
                        val h = size.height
                        val w = size.width
                        val tickFractions = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
                        tickFractions.forEach { frac ->
                            val y = h * frac
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, y),
                                end = Offset(w, y),
                                strokeWidth = 1.dp.toPx()
                            )
                        }

                        val capY = h * (1f - (capacityHours.toFloat() / axisMaxHours).coerceIn(0f, 1f))
                        drawLine(
                            color = capacityLineColor.copy(alpha = 0.85f),
                            start = Offset(0f, capY),
                            end = Offset(w, capY),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                        )
                    }

                    // Scrollable bar groups
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(chartHeight + 34.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.Start),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        members.forEach { member ->
                            val activeHrs = member.loggedMinutes / 60f
                            val isSelected = selectedMember?.userUid == member.userUid
                            val utilizationRatio = activeHrs / capacityHours.toFloat()
                            val activeColor = when {
                                activeHrs > capacityHours -> statusColors.error
                                utilizationRatio >= 0.85f -> statusColors.warning
                                utilizationRatio >= 0.55f -> MaterialTheme.colorScheme.primary
                                else -> statusColors.success
                            }
                            val activeHrsText = String.format(Locale.US, "%.1f", activeHrs)
                            val barCd = stringResource(
                                R.string.dash_chart_bar_cd,
                                member.name,
                                activeHrsText,
                                capacityHours
                            )

                            val animatedActiveFraction by animateFloatAsState(
                                targetValue = (activeHrs / axisMaxHours).coerceIn(0f, 1f),
                                animationSpec = spring(stiffness = Spring.StiffnessLow),
                                label = "workload_active_${member.userUid}"
                            )
                            val animatedCapFraction by animateFloatAsState(
                                targetValue = (capacityHours.toFloat() / axisMaxHours).coerceIn(0f, 1f),
                                animationSpec = spring(stiffness = Spring.StiffnessLow),
                                label = "workload_cap_${member.userUid}"
                            )

                            val shortLabel = remember(member.name) {
                                member.name.trim().split(" ").firstOrNull().orEmpty().take(7)
                                    .ifBlank { "?" }
                            }

                            Column(
                                modifier = Modifier
                                    .width(56.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                                        else Color.Transparent
                                    )
                                    .clickable { selectedUid = member.userUid }
                                    .semantics { contentDescription = barCd }
                                    .testTag("dash_chart_bar_${member.userUid}"),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(chartHeight)
                                        .padding(horizontal = 6.dp)
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val h = size.height
                                        val w = size.width
                                        val gap = 4.dp.toPx()
                                        val barW = ((w - gap) / 2f).coerceAtLeast(8.dp.toPx())
                                        val corner = CornerRadius(5.dp.toPx(), 5.dp.toPx())

                                        // Capacity baseline bar (right side)
                                        val capBarH = (h * animatedCapFraction).coerceAtLeast(2.dp.toPx())
                                        drawRoundRect(
                                            color = capacityBarColor,
                                            topLeft = Offset(barW + gap, h - capBarH),
                                            size = Size(barW, capBarH),
                                            cornerRadius = corner
                                        )
                                        drawRoundRect(
                                            color = capacityBarStroke,
                                            topLeft = Offset(barW + gap, h - capBarH),
                                            size = Size(barW, capBarH),
                                            cornerRadius = corner,
                                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                                        )

                                        // Active hours bar (left side)
                                        val activeBarH = if (activeHrs > 0f) {
                                            (h * animatedActiveFraction).coerceAtLeast(4.dp.toPx())
                                        } else {
                                            2.dp.toPx()
                                        }
                                        drawRoundRect(
                                            color = if (activeHrs > 0f) activeColor else activeColor.copy(alpha = 0.35f),
                                            topLeft = Offset(0f, h - activeBarH),
                                            size = Size(barW, activeBarH),
                                            cornerRadius = corner
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = shortLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            if (!hasAnyLoggedHours) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = stringResource(R.string.dash_chart_empty_hours),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Recharts-style interactive detail tooltip card
            AnimatedVisibility(
                visible = selectedMember != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                selectedMember?.let { member ->
                    val activeHrs = member.loggedMinutes / 60f
                    val utilPct = ((activeHrs / capacityHours.toFloat()) * 100f).roundToInt()
                    val deltaHrs = capacityHours - activeHrs
                    val isOver = deltaHrs < 0f
                    val accent = when {
                        isOver -> statusColors.error
                        utilPct >= 85 -> statusColors.warning
                        utilPct >= 55 -> MaterialTheme.colorScheme.primary
                        else -> statusColors.success
                    }
                    val container = when {
                        isOver -> statusColors.errorContainer
                        utilPct >= 85 -> statusColors.warningContainer
                        utilPct >= 55 -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        else -> statusColors.successContainer
                    }
                    val activeText = String.format(Locale.US, "%.1f", activeHrs)
                    val deltaText = String.format(Locale.US, "%.1f", kotlin.math.abs(deltaHrs))

                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = container,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onMemberClick)
                            .testTag("dash_chart_tooltip")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = member.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                Text(
                                    text = stringResource(R.string.dash_chart_tooltip_util, utilPct),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = accent
                                )
                            }
                            if (member.subtitle.isNotBlank()) {
                                Text(
                                    text = member.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.dash_chart_tooltip_ratio, activeText, capacityHours),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = accent
                                )
                                Text(
                                    text = if (isOver) {
                                        stringResource(R.string.dash_chart_tooltip_over, deltaText)
                                    } else {
                                        stringResource(R.string.dash_chart_tooltip_free, deltaText)
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = accent
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Team totals footer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ChartFooterStat(
                    label = stringResource(R.string.dash_chart_team_active),
                    value = "${String.format(Locale.US, "%.1f", totalActiveHours)}h",
                    color = MaterialTheme.colorScheme.primary
                )
                ChartFooterStat(
                    label = stringResource(R.string.dash_chart_team_capacity),
                    value = "${totalCapacityHours}h",
                    color = MaterialTheme.colorScheme.onSurface
                )
                ChartFooterStat(
                    label = stringResource(R.string.dash_chart_team_util),
                    value = "$overallUtilPct%",
                    color = when {
                        overallUtilPct > 100 -> statusColors.error
                        overallUtilPct >= 85 -> statusColors.warning
                        else -> statusColors.success
                    }
                )
            }
        }
    }
}

@Composable
private fun ChartLegendItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ChartFooterStat(label: String, value: String, color: Color) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
