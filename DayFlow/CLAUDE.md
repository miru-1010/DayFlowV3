# DAYFLOW v1.0 공통 개발 규격 (Contract)

## 1. 절대 원칙
- 패키지명: `com.dayflow.app` (모든 `.kt` 파일 동일, 추가 파일·폴더 생성 금지, 총 30개 파일 제한)
- AI API, AI 서버, AI Agent, 로그인/회원가입 없음. 100% 로컬 우선(Room + DataStore) + 규칙 기반 계산.
- 기술 스택: Kotlin, Jetpack Compose(Material 3), MVVM, Room(KSP), DataStore, Coroutines/Flow, WorkManager, AlarmManager, Jetpack Glance, SAF.
- 시간 저장 기준: 날짜는 `Long`(epochDay 또는 `LocalDate.toEpochDay()`), 시각은 `Long`(epochMillis) 또는 `Int`(자정 기준 분, `minuteOfDay`). 모든 날짜/시간 표시는 `ZoneId.systemDefault()` 기준.
- ID 기준: 모든 엔티티 PK는 `val id: Long = 0L` (`@PrimaryKey(autoGenerate = true)`).

## 2. 디자인 시스템 계약 (`AppShell.kt`)
모든 UI 파일은 개별 색상(`Color(0x...)`)·둥근 모서리(`RoundedCornerShape(...)`)·임의 여백을 직접 정의하지 않고 아래 토큰만 사용한다.

### Color Token (`DayflowTheme` / `MaterialTheme.colorScheme` + `DayflowColors`)
- Dark(기본): bg `#0E1420`, surface `#151E2D`, surfaceHigh `#1C283A`, surfaceVariant `#26354A`, primary `#9BBEFF`, onPrimary `#172844`, secondary `#8DD8C6`, tertiary `#F2C48D`, textPrimary `#F1F5FC`, textSecondary `#B7C3D5`, border `#3C4B61`, error `#FF8D91`, success `#80CFA8`, warning `#F2C48D`
- Light: bg `#F4F7FC`, surface `#FFFFFF`, surfaceHigh `#F9FBFF`, surfaceVariant `#E8EEF8`, primary `#416DB2`, onPrimary `#FFFFFF`, secondary `#277B6D`, tertiary `#946021`, textPrimary `#172337`, textSecondary `#526176`, border `#CBD5E3`, error `#B3261E`

### Spacing / Shape / Touch Token (`DayflowTokens`)
- 간격: `xs=4.dp`, `sm=8.dp`, `md=12.dp`, `cardPad=16.dp`, `section=24.dp`, `lg=32.dp`
- 모서리: `card=20.dp`, `panel=24.dp`, `button=14.dp`, `chip=12.dp`, `sheetTop=28.dp`
- 최소 터치 영역: `48.dp` (`minTouch = 48.dp`)
- 공통 컴포넌트 (모두 `AppShell.kt`에 정의):
  - `DayflowTheme(themeMode: ThemeMode, accentPreset: AccentPreset, content: @Composable () -> Unit)`
  - `DayflowCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit)`
  - `DayflowSectionHeader(title: String, actionLabel: String? = null, onAction: (() -> Unit)? = null)`
  - `DayflowPrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true)`
  - `DayflowChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier)`
  - `DayflowEmptyState(title: String, description: String, actionLabel: String? = null, onAction: (() -> Unit)? = null)`
  - `DayflowNavBar(currentTab: DayflowTab, onSelect: (DayflowTab) -> Unit)` (6개 고정: HOME, PLANNER, TODO, SCHOOL, STUDY, SETTINGS)

## 3. 공통 타입·인터페이스 계약
- `Models.kt`: Enum 12종 + 데이터 모델 19종 + 보조 모델 5종
- `Database.kt`: `DayflowDatabase`, `DayflowDao`, `DayflowConverters`
- `Preferences.kt`: `DayflowPreferences`
- `Repositories.kt`: `DayflowRepository`
- `UseCases.kt`: `DayflowUseCases`
- `HomeFeature.kt`: `HomeScreen(repo, onNavigate)`
- `PlannerFeature.kt`: `PlannerScreen(repo)`, `TodoScreen(repo)`
- `SchoolFeature.kt`: `SchoolScreen(repo)`
- `StudyFeature.kt`: `StudyScreen(repo)`
- `LifestyleFeature.kt`: `LifestyleScreen(repo)`
- `SettingsFeature.kt`: `SettingsScreen(repo, prefs)`
- `SystemFeatures.kt`: `DayflowNotifier`, `DayflowGlanceWidget`, `BootReceiver`, `ReminderActionReceiver`
