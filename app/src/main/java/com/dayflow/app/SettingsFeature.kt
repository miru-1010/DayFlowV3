package com.dayflow.app

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.roundToInt

private const val APP_VERSION = "1.0"

private val ToolLabels = listOf("준비물", "외출 기록", "기념일", "날씨·천문")

@Composable
fun SettingsScreen(repo: DayflowRepository, prefs: DayflowPreferences) {
    val colors = LocalDayflowColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val settings by remember(prefs) { prefs.settings }.collectAsState(initial = AppSettings())
    val weather by remember(prefs) { prefs.cachedWeather }.collectAsState(initial = null)

    var tool by rememberSaveable { mutableStateOf(-1) }
    var status by remember { mutableStateOf("") }
    var pendingImport by remember { mutableStateOf<String?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    var sliderValue by remember(settings.fontScale) { mutableStateOf(settings.fontScale) }

    // ── SAF: 내보내기 ──
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    val json = repo.exportBackupJson()
                    withContext(Dispatchers.IO) {
                        val stream = context.contentResolver.openOutputStream(uri, "wt")
                            ?: error("파일을 열 수 없어요.")
                        stream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    }
                }
                status = result.fold(
                    onSuccess = { "백업 파일을 저장했어요." },
                    onFailure = { "백업 저장에 실패했어요: ${it.message ?: "알 수 없는 오류"}" }
                )
            }
        }
    }

    // ── SAF: 가져오기 ──
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        val stream = context.contentResolver.openInputStream(uri) ?: error("파일을 열 수 없어요.")
                        stream.use { String(it.readBytes(), Charsets.UTF_8) }
                    }
                }
                result.fold(
                    onSuccess = { pendingImport = it },
                    onFailure = { status = "파일을 읽지 못했어요: ${it.message ?: "알 수 없는 오류"}" }
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(DayflowScreenPadding),
        verticalArrangement = Arrangement.spacedBy(DayflowTokens.md)
    ) {
        // ── 테마 & 스타일 ──
        DayflowSectionHeader(title = "테마 & 스타일")
        DayflowCard {
            DfLabel("화면 모드")
            DfChipRow {
                listOf(
                    ThemeMode.SYSTEM to "시스템",
                    ThemeMode.DARK to "다크",
                    ThemeMode.LIGHT to "라이트"
                ).forEach { (mode, label) ->
                    DayflowChip(
                        label = label,
                        selected = settings.themeMode == mode,
                        onClick = { scope.launch { repo.updateSettings { it.copy(themeMode = mode) } } }
                    )
                }
            }
            DfLabel("강조 색상")
            DfChipRow {
                listOf(
                    AccentPreset.SKY_BLUE to "스카이 블루",
                    AccentPreset.MINT to "민트",
                    AccentPreset.AMBER to "앰버"
                ).forEach { (preset, label) ->
                    DayflowChip(
                        label = label,
                        selected = settings.accentPreset == preset,
                        onClick = { scope.launch { repo.updateSettings { it.copy(accentPreset = preset) } } }
                    )
                }
            }
            DfLabel("글꼴 크기 ${(sliderValue * 100).roundToInt()}%")
            Slider(
                value = sliderValue,
                onValueChange = { sliderValue = it },
                onValueChangeFinished = {
                    val v = (sliderValue * 20).roundToInt() / 20f
                    scope.launch { repo.updateSettings { it.copy(fontScale = v) } }
                },
                valueRange = 0.8f..1.5f,
                steps = 13,
                colors = SliderDefaults.colors(
                    thumbColor = colors.primary,
                    activeTrackColor = colors.primary,
                    inactiveTrackColor = colors.surfaceVariant
                )
            )
        }

        // ── 생활 도구 ──
        DayflowSectionHeader(title = "생활 도구")
        DfChipRow {
            ToolLabels.forEachIndexed { index, label ->
                DayflowChip(
                    label = label,
                    selected = tool == index,
                    onClick = { tool = if (tool == index) -1 else index }
                )
            }
        }
        when (tool) {
            0 -> PackingSection(repo)
            1 -> OutingLogSection(repo)
            2 -> ImportantDatesSection(repo)
            3 -> WeatherAstronomyCard(
                weather = weather,
                astronomy = DayflowUseCases.computeAstronomy(LocalDate.now().toEpochDay())
            )
            else -> Text(
                text = "위 항목을 눌러 준비물, 외출 기록, 기념일, 날씨·천문 정보를 확인해 보세요.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }

        // ── 백업 & 복원 ──
        DayflowSectionHeader(title = "백업 & 복원")
        DayflowCard {
            Text(
                text = "모든 데이터를 JSON 파일 하나로 내 기기에 저장하거나 불러와요. 서버나 클라우드는 사용하지 않아요.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(DayflowTokens.sm), modifier = Modifier.fillMaxWidth()) {
                DayflowPrimaryButton(
                    text = "내보내기",
                    onClick = {
                        status = ""
                        exportLauncher.launch("dayflow-backup-${LocalDate.now()}.json")
                    },
                    modifier = Modifier.weight(1f)
                )
                DayflowPrimaryButton(
                    text = "가져오기",
                    onClick = {
                        status = ""
                        importLauncher.launch(arrayOf("*/*"))
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            if (status.isNotBlank()) {
                Text(text = status, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
            }
        }

        // ── 데이터 초기화 ──
        DayflowSectionHeader(title = "데이터 초기화")
        DayflowCard {
            Text(
                text = "일정, 할 일, 학교·학습 기록과 설정을 모두 삭제해요. 되돌릴 수 없으니 먼저 백업해 두세요.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
            DfTextAction(label = "모든 데이터 삭제", onClick = { confirmReset = true }, color = colors.error)
        }

        // ── 앱 정보 ──
        DayflowSectionHeader(title = "앱 정보")
        DayflowCard {
            Text(text = "DAYFLOW", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            Text(text = "버전 $APP_VERSION", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
            Text(
                text = "오프라인 전용 앱이에요. AI 서버나 클라우드를 사용하지 않고, 모든 데이터는 이 기기에만 저장돼요.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        }
    }

    // ── 가져오기 방식 선택 ──
    pendingImport?.let { json ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            containerColor = colors.surfaceHigh,
            shape = DayflowTokens.panelShape,
            title = { Text("백업 가져오기", color = colors.textPrimary) },
            text = {
                Text(
                    text = "병합: 같은 ID의 항목만 덮어쓰고 나머지는 유지해요. 현재 설정은 바꾸지 않아요.\n" +
                        "덮어쓰기: 현재 데이터를 모두 지우고 백업 내용으로 바꿔요.",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Row {
                    TextButton(
                        onClick = {
                            pendingImport = null
                            scope.launch { status = runImport(repo, json, replaceAll = false) }
                        },
                        modifier = Modifier.heightIn(min = DayflowTokens.minTouch)
                    ) { Text("병합") }
                    TextButton(
                        onClick = {
                            pendingImport = null
                            scope.launch { status = runImport(repo, json, replaceAll = true) }
                        },
                        modifier = Modifier.heightIn(min = DayflowTokens.minTouch)
                    ) { Text("덮어쓰기", color = colors.error) }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingImport = null },
                    modifier = Modifier.heightIn(min = DayflowTokens.minTouch)
                ) { Text("취소", color = colors.textSecondary) }
            }
        )
    }

    // ── 초기화 확인 ──
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            containerColor = colors.surfaceHigh,
            shape = DayflowTokens.panelShape,
            title = { Text("모든 데이터를 삭제할까요?", color = colors.textPrimary) },
            text = { Text("삭제한 데이터는 복구할 수 없어요.", color = colors.textSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmReset = false
                        scope.launch {
                            status = runCatching {
                                repo.resetAllData()
                                DayflowNotificationScheduler.cancelAll(context)
                            }.fold(
                                onSuccess = { "모든 데이터를 삭제했어요." },
                                onFailure = { "초기화에 실패했어요: ${it.message ?: "알 수 없는 오류"}" }
                            )
                        }
                    },
                    modifier = Modifier.heightIn(min = DayflowTokens.minTouch)
                ) { Text("삭제", color = colors.error) }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmReset = false },
                    modifier = Modifier.heightIn(min = DayflowTokens.minTouch)
                ) { Text("취소", color = colors.textSecondary) }
            }
        )
    }
}

private suspend fun runImport(repo: DayflowRepository, json: String, replaceAll: Boolean): String {
    val result = repo.importBackupJson(json, replaceAll)
    return result.fold(
        onSuccess = { if (replaceAll) "백업을 덮어써서 복원했어요." else "백업을 병합했어요." },
        onFailure = { "가져오기에 실패했어요. 기존 데이터는 그대로예요. (${it.message ?: "알 수 없는 오류"})" }
    )
}
