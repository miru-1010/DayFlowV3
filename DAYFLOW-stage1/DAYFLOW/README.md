# DAYFLOW

로컬 우선(Room + DataStore)으로 동작하는 안드로이드 생활·학생 관리 비서 앱입니다.
AI API, AI 서버, AI Agent, 로그인/회원가입은 사용하지 않으며 모든 계산은 규칙 기반입니다.

## 기술 스택
Kotlin 2.0 · Jetpack Compose(Material 3) · MVVM · Room(KSP) · DataStore · Coroutines/Flow ·
WorkManager · AlarmManager · Jetpack Glance · Kotlinx Serialization

## 빌드 환경
- JDK 17, Android Studio (AGP 8.7 이상), Gradle 8.9
- compileSdk 35 / minSdk 26 / targetSdk 35
- 패키지명: `com.dayflow.app`

## 1차 범위 (현재 저장소)
프로젝트 설정과 데이터 계층만 포함합니다.

| 파일 | 역할 |
|---|---|
| `Models.kt` | Enum 12종, 데이터 모델 19종(Room 엔티티 18 + `AppSettings`), 보조 모델 5종 |
| `Database.kt` | `DayflowConverters`, `DayflowDao`, `DayflowDatabase` (`dayflow.db`, version 1) |
| `Preferences.kt` | `DayflowPreferences` (설정, 날씨 캐시) |
| `Repositories.kt` | `DayflowRepository` (CRUD, JSON 백업/복원, 전체 초기화) |

`AndroidManifest.xml`은 이후 단계에서 만들 `MainActivity`, `BootReceiver`, `ReminderActionReceiver`,
`DayflowGlanceWidgetReceiver`를 이미 참조합니다. 해당 클래스가 추가되기 전에는 앱 전체 빌드가 완료되지 않습니다.

## 데이터 규칙
- 날짜는 `epochDay: Long`, 시각은 `epochMillis: Long` 또는 `minuteOfDay: Int`로 저장합니다.
- 모든 엔티티 PK는 `val id: Long = 0L` (`autoGenerate = true`)입니다.
- 요일(`dayOfWeek`, `weekStartDay`)은 ISO 기준 1=월 … 7=일입니다.
- 백업 가져오기는 먼저 전체를 검증하고, 하나의 DB 트랜잭션으로 반영합니다. 실패하면 기존 데이터는 그대로 유지됩니다.
  병합 모드(`replaceAll = false`)는 같은 ID의 행을 덮어씁니다.
- DB 스키마를 바꿀 때는 `DayflowDatabase.DB_VERSION`을 올리고 Migration을 추가해야 합니다.

## Gradle Wrapper
`gradle-wrapper.properties`(Gradle 8.9)만 포함되어 있습니다. `gradle-wrapper.jar`와 `gradlew`가 필요하면
Gradle 8.9가 설치된 환경에서 `gradle wrapper --gradle-version 8.9`를 한 번 실행하세요.
