package com.dayflow.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Year
import java.time.ZoneId

private fun zone(): ZoneId = ZoneId.systemDefault()

private fun formatDateTime(millis: Long): String {
    val dt = Instant.ofEpochMilli(millis).atZone(zone())
    return "${DayflowUseCases.formatDate(dt.toLocalDate().toEpochDay())} ${DayflowUseCases.formatMinute(dt.hour * 60 + dt.minute)}"
}

// ═════════════════════════════════════════════════════════════
// 준비물
// ═════════════════════════════════════════════════════════════

@Composable
fun PackingSection(repo: DayflowRepository) {
    val colors = LocalDayflowColors.current
    val scope = rememberCoroutineScope()
    val items by dfList(repo) { it.observeAllPackingItems() }
    var name by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("1") }

    val checkedCount = items.count { it.isChecked }
    val qtyValue = quantity.toIntOrNull()

    Column(verticalArrangement = Arrangement.spacedBy(DayflowTokens.md)) {
        DayflowSectionHeader(
            title = "준비물 (${checkedCount}/${items.size})",
            actionLabel = if (checkedCount > 0) "전체 해제" else null,
            onAction = if (checkedCount > 0) {
                {
                    scope.launch {
                        items.filter { it.isChecked }.forEach { repo.upsertPackingItem(it.copy(isChecked = false)) }
                    }
                }
            } else null
        )
        DayflowCard {
            DfField("준비물 이름", name, { name = it })
            DfField("수량", quantity, { quantity = it.filter { c -> c.isDigit() }.take(2) }, numeric = true, isError = qtyValue == null || qtyValue < 1)
            DayflowPrimaryButton(
                text = "추가",
                onClick = {
                    scope.launch {
                        repo.upsertPackingItem(PackingItem(name = name.trim(), quantity = qtyValue ?: 1))
                    }
                    name = ""
                    quantity = "1"
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = name.isNotBlank() && qtyValue != null && qtyValue >= 1
            )
        }
        if (items.isEmpty()) {
            DayflowEmptyState(title = "준비물이 없어요", description = "등교·외출 전에 챙길 물건을 추가해 체크해 보세요.")
        }
        items.sortedWith(compareBy({ it.isChecked }, { it.id })).forEach { item ->
            DayflowCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = item.isChecked,
                        onCheckedChange = { checked -> scope.launch { repo.upsertPackingItem(item.copy(isChecked = checked)) } },
                        colors = dfCheckboxColors()
                    )
                    Text(
                        text = item.name.ifBlank { "(이름 없음)" } + if (item.quantity > 1) " × ${item.quantity}" else "",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (item.isChecked) colors.textSecondary else colors.textPrimary,
                        textDecoration = if (item.isChecked) TextDecoration.LineThrough else null
                    )
                    DfTextAction("삭제", { scope.launch { repo.deletePackingItem(item) } }, colors.error)
                }
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════
// 외출 기록
// ═════════════════════════════════════════════════════════════

@Composable
fun OutingLogSection(repo: DayflowRepository) {
    val colors = LocalDayflowColors.current
    val scope = rememberCoroutineScope()
    val logs by dfList(repo) { it.observeAllOutings() }
    var manualDialog by remember { mutableStateOf(false) }
    val sorted = logs.sortedByDescending { it.leaveMillis }
    val ongoing = sorted.firstOrNull { it.returnMillis == null }

    Column(verticalArrangement = Arrangement.spacedBy(DayflowTokens.md)) {
        DayflowSectionHeader(title = "외출 기록", actionLabel = "직접 추가", onAction = { manualDialog = true })
        DayflowCard {
            if (ongoing == null) {
                Text(text = "지금 외출을 시작하면 귀가할 때 소요 시간이 기록돼요.", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                DayflowPrimaryButton(
                    text = "외출 시작",
                    onClick = { scope.launch { repo.upsertOuting(OutingLog(leaveMillis = System.currentTimeMillis())) } },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text(text = "외출 중 · ${formatDateTime(ongoing.leaveMillis)}부터", style = MaterialTheme.typography.bodyLarge, color = colors.primary)
                DayflowPrimaryButton(
                    text = "귀가 기록",
                    onClick = {
                        val back = System.currentTimeMillis()
                        val minutes = ((back - ongoing.leaveMillis) / 60_000L).toInt().coerceAtLeast(0)
                        scope.launch { repo.upsertOuting(ongoing.copy(returnMillis = back, durationMinutes = minutes)) }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        if (sorted.isEmpty()) {
            DayflowEmptyState(title = "외출 기록이 없어요", description = "외출·귀가 시각을 기록하면 평균 외출 시간을 통계로 볼 수 있어요.")
        }
        sorted.forEach { log ->
            DayflowCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = formatDateTime(log.leaveMillis), style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                        val back = log.returnMillis
                        Text(
                            text = if (back == null) "외출 중" else "귀가 ${formatDateTime(back)} · ${DayflowUseCases.formatDuration(log.durationMinutes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        if (log.wifiSsid.isNotBlank()) {
                            Text(text = "Wi-Fi ${log.wifiSsid}", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                    }
                    DfTextAction("삭제", { scope.launch { repo.deleteOuting(log) } }, colors.error)
                }
            }
        }
    }

    if (manualDialog) {
        OutingDialog(
            onDismiss = { manualDialog = false },
            onSave = { log -> scope.launch { repo.upsertOuting(log) }; manualDialog = false }
        )
    }
}

@Composable
private fun OutingDialog(onDismiss: () -> Unit, onSave: (OutingLog) -> Unit) {
    val today = remember { DayflowUseCases.todayEpochDay() }
    var day by remember { mutableStateOf(dfDateText(today)) }
    var leave by remember { mutableStateOf("09:00") }
    var back by remember { mutableStateOf("10:00") }
    var wifi by remember { mutableStateOf("") }

    val dayValue = dfParseDate(day)
    val leaveMin = DayflowUseCases.parseMinute(leave)
    val backMin = DayflowUseCases.parseMinute(back)
    val valid = dayValue != null && leaveMin != null && backMin != null && backMin > leaveMin

    DfFormDialog(
        title = "외출 기록 추가",
        confirmEnabled = valid,
        onConfirm = {
            val date = LocalDate.ofEpochDay(dayValue ?: today)
            val leaveMillis = LocalDateTime.of(date, LocalTime.of((leaveMin ?: 0) / 60, (leaveMin ?: 0) % 60))
                .atZone(zone()).toInstant().toEpochMilli()
            val backMillis = LocalDateTime.of(date, LocalTime.of((backMin ?: 0) / 60, (backMin ?: 0) % 60))
                .atZone(zone()).toInstant().toEpochMilli()
            onSave(
                OutingLog(
                    leaveMillis = leaveMillis,
                    returnMillis = backMillis,
                    durationMinutes = ((backMillis - leaveMillis) / 60_000L).toInt(),
                    wifiSsid = wifi.trim()
                )
            )
        },
        onDismiss = onDismiss
    ) {
        DfDateField("날짜", day, { day = it })
        DfTimeField("나간 시각", leave, { leave = it })
        DfTimeField("귀가 시각", back, { back = it })
        DfField("Wi-Fi 이름 (선택)", wifi, { wifi = it })
    }
}

// ═════════════════════════════════════════════════════════════
// 기념일 / 중요 날짜
// ═════════════════════════════════════════════════════════════

/** 매년 반복이면 다음(오늘 포함) 기념일의 epochDay, 아니면 저장된 날짜. */
private fun nextOccurrence(d: ImportantDate, today: Long): Long {
    if (!d.isAnnual) return d.epochDay
    val base = LocalDate.ofEpochDay(d.epochDay)
    val year = LocalDate.ofEpochDay(today).year
    fun on(y: Int): Long {
        val day = minOf(base.dayOfMonth, base.month.length(Year.isLeap(y.toLong())))
        return LocalDate.of(y, base.month, day).toEpochDay()
    }
    val thisYear = on(year)
    return if (thisYear >= today) thisYear else on(year + 1)
}

@Composable
fun ImportantDatesSection(repo: DayflowRepository) {
    val colors = LocalDayflowColors.current
    val scope = rememberCoroutineScope()
    val dates by dfList(repo) { it.observeAllImportantDates() }
    val today = remember { DayflowUseCases.todayEpochDay() }
    var dialog by remember { mutableStateOf<ImportantDate?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(DayflowTokens.md)) {
        DayflowSectionHeader(
            title = "기념일 · 중요한 날",
            actionLabel = "추가",
            onAction = { dialog = ImportantDate(epochDay = today) }
        )
        if (dates.isEmpty()) {
            DayflowEmptyState(
                title = "등록된 날짜가 없어요",
                description = "기념일이나 꼭 챙겨야 할 날짜를 추가하면 D-Day로 보여 드려요.",
                actionLabel = "날짜 추가",
                onAction = { dialog = ImportantDate(epochDay = today) }
            )
        }
        dates.map { it to nextOccurrence(it, today) }
            .sortedWith(compareBy({ it.second < today }, { it.second }))
            .forEach { (d, target) ->
                DayflowCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = d.title.ifBlank { "(제목 없음)" }, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                            Text(
                                text = DayflowUseCases.formatDate(target) +
                                    (if (d.isAnnual) " · 매년" else "") +
                                    (if (d.category.isNotBlank()) " · ${d.category}" else ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            if (d.memo.isNotBlank()) {
                                Text(text = d.memo, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            }
                        }
                        Text(
                            text = DayflowUseCases.formatDDay(target, today),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (target < today) colors.textSecondary else colors.primary
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        DfTextAction("수정", { dialog = d })
                        DfTextAction("삭제", { scope.launch { repo.deleteImportantDate(d) } }, colors.error)
                    }
                }
            }
    }

    dialog?.let { initial ->
        ImportantDateDialog(
            initial = initial,
            onDismiss = { dialog = null },
            onSave = { saved -> scope.launch { repo.upsertImportantDate(saved) }; dialog = null }
        )
    }
}

@Composable
private fun ImportantDateDialog(initial: ImportantDate, onDismiss: () -> Unit, onSave: (ImportantDate) -> Unit) {
    val colors = LocalDayflowColors.current
    var title by remember(initial) { mutableStateOf(initial.title) }
    var day by remember(initial) { mutableStateOf(dfDateText(initial.epochDay)) }
    var category by remember(initial) { mutableStateOf(initial.category) }
    var memo by remember(initial) { mutableStateOf(initial.memo) }
    var annual by remember(initial) { mutableStateOf(initial.isAnnual) }
    val dayValue = dfParseDate(day)

    DfFormDialog(
        title = if (initial.id == 0L) "날짜 추가" else "날짜 수정",
        confirmEnabled = title.isNotBlank() && dayValue != null,
        onConfirm = {
            onSave(
                initial.copy(
                    title = title.trim(),
                    epochDay = dayValue ?: initial.epochDay,
                    category = category.trim(),
                    memo = memo.trim(),
                    isAnnual = annual
                )
            )
        },
        onDismiss = onDismiss
    ) {
        DfField("제목", title, { title = it })
        DfDateField("날짜", day, { day = it })
        DfField("분류 (예: 생일, 기념일)", category, { category = it })
        DfField("메모", memo, { memo = it }, singleLine = false)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = annual, onCheckedChange = { annual = it }, colors = dfCheckboxColors())
            Text(text = "매년 반복", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
        }
    }
}

// ═════════════════════════════════════════════════════════════
// 날씨 · 천문 카드
// ═════════════════════════════════════════════════════════════

@Composable
fun WeatherAstronomyCard(weather: WeatherSnapshot?, astronomy: AstronomyInfo) {
    val colors = LocalDayflowColors.current

    DayflowCard {
        Text(text = "날씨", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
        if (weather == null) {
            Text(
                text = "저장된 날씨 정보가 없어요. 날씨를 불러오면 여기에 마지막 상태가 남아요.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        } else {
            val alerts = DayflowUseCases.evaluateWeatherAlerts(weather)
            Text(
                text = "${weather.location.ifBlank { "현재 위치" }} · ${"%.1f".format(weather.tempC)}°C",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.primary
            )
            if (weather.conditionText.isNotBlank()) {
                Text(text = weather.conditionText, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
            }
            Text(
                text = "체감 ${"%.1f".format(weather.feelsLikeC)}°C · 최저 ${"%.0f".format(weather.minTempC)}° / 최고 ${"%.0f".format(weather.maxTempC)}°",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
            Text(
                text = "강수확률 ${weather.precipProb}% · 습도 ${weather.humidity}% · 바람 ${"%.1f".format(weather.windMs)}m/s",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
            if (weather.pm10 != null || weather.pm25 != null) {
                Text(
                    text = "미세먼지 PM10 ${weather.pm10 ?: "-"} · 초미세먼지 PM2.5 ${weather.pm25 ?: "-"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
            if (weather.updatedMillis > 0L) {
                Text(
                    text = "마지막 업데이트 ${formatDateTime(weather.updatedMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            if (alerts.isEmpty()) {
                Text(text = "특별한 날씨 주의사항이 없어요.", style = MaterialTheme.typography.bodySmall, color = colors.success)
            } else {
                DfChipRow {
                    alerts.forEach { type ->
                        DayflowChip(label = DayflowUseCases.alertLabel(type), selected = true, onClick = {})
                    }
                }
            }
        }
    }

    DayflowCard {
        Text(text = "달 · 해", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
        Text(
            text = "${astronomy.moonPhaseName} · 월령 ${"%.1f".format(astronomy.moonAgeDays)}일 · 밝기 ${astronomy.moonIlluminationPercent}%",
            style = MaterialTheme.typography.bodyLarge,
            color = colors.primary
        )
        Text(
            text = "일출 ${DayflowUseCases.formatMinute(astronomy.sunriseMinute)} · 일몰 ${DayflowUseCases.formatMinute(astronomy.sunsetMinute)}",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary
        )
        Text(
            text = "낮 ${DayflowUseCases.formatDuration(astronomy.dayLengthMinutes)} · 밤 ${DayflowUseCases.formatDuration(astronomy.nightLengthMinutes)}",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary
        )
        if (astronomy.isEstimated) {
            Text(
                text = "※ 계산식으로 구한 추정값이에요. 실제 관측값과 몇 분 차이가 날 수 있어요.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.warning
            )
        }
    }
}
