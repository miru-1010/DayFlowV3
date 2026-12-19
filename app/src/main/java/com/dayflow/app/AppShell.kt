package com.dayflow.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// ───────────────────────── 색상 토큰 ─────────────────────────

@Immutable
data class DayflowColors(
    val bg: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceVariant: Color,
    val primary: Color,
    val onPrimary: Color,
    val secondary: Color,
    val tertiary: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val border: Color,
    val error: Color,
    val success: Color,
    val warning: Color,
    val isDark: Boolean
)

val DarkDayflowColors = DayflowColors(
    bg = Color(0xFF0E1420),
    surface = Color(0xFF151E2D),
    surfaceHigh = Color(0xFF1C283A),
    surfaceVariant = Color(0xFF26354A),
    primary = Color(0xFF9BBEFF),
    onPrimary = Color(0xFF172844),
    secondary = Color(0xFF8DD8C6),
    tertiary = Color(0xFFF2C48D),
    textPrimary = Color(0xFFF1F5FC),
    textSecondary = Color(0xFFB7C3D5),
    border = Color(0xFF3C4B61),
    error = Color(0xFFFF8D91),
    success = Color(0xFF80CFA8),
    warning = Color(0xFFF2C48D),
    isDark = true
)

val LightDayflowColors = DayflowColors(
    bg = Color(0xFFF4F7FC),
    surface = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFF9FBFF),
    surfaceVariant = Color(0xFFE8EEF8),
    primary = Color(0xFF416DB2),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF277B6D),
    tertiary = Color(0xFF946021),
    textPrimary = Color(0xFF172337),
    textSecondary = Color(0xFF526176),
    border = Color(0xFFCBD5E3),
    error = Color(0xFFB3261E),
    success = Color(0xFF2E7D5B),
    warning = Color(0xFF946021),
    isDark = false
)

val LocalDayflowColors = staticCompositionLocalOf { DarkDayflowColors }

/** 강조색 프리셋에 따라 primary 계열을 교체한다. SKY_BLUE는 기본 토큰 그대로. */
private fun DayflowColors.withAccent(preset: AccentPreset): DayflowColors = when (preset) {
    AccentPreset.SKY_BLUE -> this
    AccentPreset.MINT -> if (isDark) {
        copy(primary = Color(0xFF8DD8C6), onPrimary = Color(0xFF0C3A30), secondary = Color(0xFF9BBEFF))
    } else {
        copy(primary = Color(0xFF277B6D), onPrimary = Color(0xFFFFFFFF), secondary = Color(0xFF416DB2))
    }
    AccentPreset.AMBER -> if (isDark) {
        copy(primary = Color(0xFFF2C48D), onPrimary = Color(0xFF3D2A0E), tertiary = Color(0xFF9BBEFF))
    } else {
        copy(primary = Color(0xFF946021), onPrimary = Color(0xFFFFFFFF), tertiary = Color(0xFF416DB2))
    }
}

// ───────────────────────── 간격 / 모서리 / 터치 토큰 ─────────────────────────

object DayflowTokens {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val cardPad: Dp = 16.dp
    val section: Dp = 24.dp
    val lg: Dp = 32.dp

    val card: Dp = 20.dp
    val panel: Dp = 24.dp
    val button: Dp = 14.dp
    val chip: Dp = 12.dp
    val sheetTop: Dp = 28.dp

    val minTouch: Dp = 48.dp
    val borderWidth: Dp = 1.dp

    val cardShape = RoundedCornerShape(card)
    val panelShape = RoundedCornerShape(panel)
    val buttonShape = RoundedCornerShape(button)
    val chipShape = RoundedCornerShape(chip)
    val sheetTopShape = RoundedCornerShape(topStart = sheetTop, topEnd = sheetTop)
}

// ───────────────────────── 테마 ─────────────────────────

@Composable
fun DayflowTheme(
    themeMode: ThemeMode,
    accentPreset: AccentPreset,
    fontScale: Float = 1f,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val colors = remember(dark, accentPreset) {
        (if (dark) DarkDayflowColors else LightDayflowColors).withAccent(accentPreset)
    }
    val scheme = remember(colors) {
        if (colors.isDark) {
            darkColorScheme(
                primary = colors.primary, onPrimary = colors.onPrimary,
                primaryContainer = colors.surfaceVariant, onPrimaryContainer = colors.textPrimary,
                secondary = colors.secondary, onSecondary = colors.bg,
                secondaryContainer = colors.surfaceVariant, onSecondaryContainer = colors.textPrimary,
                tertiary = colors.tertiary, onTertiary = colors.bg,
                background = colors.bg, onBackground = colors.textPrimary,
                surface = colors.surface, onSurface = colors.textPrimary,
                surfaceVariant = colors.surfaceVariant, onSurfaceVariant = colors.textSecondary,
                outline = colors.border, outlineVariant = colors.border,
                error = colors.error, onError = colors.bg
            )
        } else {
            lightColorScheme(
                primary = colors.primary, onPrimary = colors.onPrimary,
                primaryContainer = colors.surfaceVariant, onPrimaryContainer = colors.textPrimary,
                secondary = colors.secondary, onSecondary = colors.surface,
                secondaryContainer = colors.surfaceVariant, onSecondaryContainer = colors.textPrimary,
                tertiary = colors.tertiary, onTertiary = colors.surface,
                background = colors.bg, onBackground = colors.textPrimary,
                surface = colors.surface, onSurface = colors.textPrimary,
                surfaceVariant = colors.surfaceVariant, onSurfaceVariant = colors.textSecondary,
                outline = colors.border, outlineVariant = colors.border,
                error = colors.error, onError = colors.surface
            )
        }
    }
    val density = LocalDensity.current
    val scaledDensity = remember(density, fontScale) {
        Density(density.density, density.fontScale * fontScale.coerceIn(0.8f, 1.6f))
    }
    CompositionLocalProvider(
        LocalDayflowColors provides colors,
        LocalDensity provides scaledDensity
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

// ───────────────────────── 공통 컴포넌트 ─────────────────────────

@Composable
fun DayflowCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalDayflowColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = DayflowTokens.cardShape,
        color = colors.surface,
        border = BorderStroke(DayflowTokens.borderWidth, colors.border)
    ) {
        val clickModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
        Column(
            modifier = clickModifier
                .fillMaxWidth()
                .padding(DayflowTokens.cardPad),
            verticalArrangement = Arrangement.spacedBy(DayflowTokens.sm),
            content = content
        )
    }
}

@Composable
fun DayflowSectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = LocalDayflowColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DayflowTokens.minTouch),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary
        )
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                modifier = Modifier.heightIn(min = DayflowTokens.minTouch)
            ) {
                Text(text = actionLabel, color = colors.primary)
            }
        }
    }
}

@Composable
fun DayflowPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = LocalDayflowColors.current
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = DayflowTokens.minTouch),
        shape = DayflowTokens.buttonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.primary,
            contentColor = colors.onPrimary,
            disabledContainerColor = colors.surfaceVariant,
            disabledContentColor = colors.textSecondary
        )
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun DayflowChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDayflowColors.current
    Surface(
        modifier = modifier,
        shape = DayflowTokens.chipShape,
        color = if (selected) colors.primary else colors.surfaceVariant,
        border = BorderStroke(DayflowTokens.borderWidth, if (selected) colors.primary else colors.border)
    ) {
        Box(
            modifier = Modifier
                .clickable(onClick = onClick)
                .heightIn(min = DayflowTokens.minTouch)
                .padding(horizontal = DayflowTokens.md, vertical = DayflowTokens.xs),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) colors.onPrimary else colors.textPrimary,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun DayflowEmptyState(
    title: String,
    description: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = LocalDayflowColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = DayflowTokens.lg, horizontal = DayflowTokens.cardPad),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DayflowTokens.sm)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            DayflowPrimaryButton(text = actionLabel, onClick = onAction)
        }
    }
}

private data class NavItem(val tab: DayflowTab, val icon: String, val label: String)

private val NavItems = listOf(
    NavItem(DayflowTab.HOME, "🏠", "홈"),
    NavItem(DayflowTab.PLANNER, "📅", "플래너"),
    NavItem(DayflowTab.TODO, "✅", "할 일"),
    NavItem(DayflowTab.SCHOOL, "🎓", "학교"),
    NavItem(DayflowTab.STUDY, "📖", "학습"),
    NavItem(DayflowTab.SETTINGS, "⚙️", "설정")
)

@Composable
fun DayflowNavBar(currentTab: DayflowTab, onSelect: (DayflowTab) -> Unit) {
    val colors = LocalDayflowColors.current
    NavigationBar(containerColor = colors.surface, contentColor = colors.textPrimary) {
        NavItems.forEach { item ->
            NavigationBarItem(
                selected = currentTab == item.tab,
                onClick = { onSelect(item.tab) },
                icon = { Text(text = item.icon, style = MaterialTheme.typography.titleMedium) },
                label = { Text(text = item.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.primary,
                    selectedTextColor = colors.primary,
                    unselectedIconColor = colors.textSecondary,
                    unselectedTextColor = colors.textSecondary,
                    indicatorColor = colors.surfaceVariant
                )
            )
        }
    }
}

// ───────────────────────── 앱 셸 ─────────────────────────

@Composable
fun DayflowAppShell(
    repo: DayflowRepository,
    prefs: DayflowPreferences,
    initialTab: DayflowTab = DayflowTab.HOME
) {
    val settings by remember(prefs) { prefs.settingsFlow }.collectAsState(
        initial = AppSettings(ThemeMode.SYSTEM, AccentPreset.SKY_BLUE, 1f)
    )
    var currentTab by rememberSaveable { mutableStateOf(initialTab) }
    val stateHolder = rememberSaveableStateHolder()

    DayflowTheme(
        themeMode = settings.themeMode,
        accentPreset = settings.accentPreset,
        fontScale = settings.fontScale
    ) {
        val colors = LocalDayflowColors.current
        Scaffold(
            containerColor = colors.bg,
            bottomBar = { DayflowNavBar(currentTab = currentTab, onSelect = { currentTab = it }) }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                stateHolder.SaveableStateProvider(currentTab.name) {
                    when (currentTab) {
                        DayflowTab.HOME -> HomeScreen(repo = repo, onNavigate = { currentTab = it })
                        DayflowTab.PLANNER -> PlannerScreen(repo = repo)
                        DayflowTab.TODO -> TodoScreen(repo = repo)
                        DayflowTab.SCHOOL -> SchoolScreen(repo = repo)
                        DayflowTab.STUDY -> StudyScreen(repo = repo)
                        DayflowTab.SETTINGS -> SettingsScreen(repo = repo, prefs = prefs)
                    }
                }
            }
        }
    }
}

/** 화면 공통 콘텐츠 패딩 (feature 파일에서 재사용). */
val DayflowScreenPadding = PaddingValues(
    start = DayflowTokens.cardPad,
    end = DayflowTokens.cardPad,
    top = DayflowTokens.cardPad,
    bottom = DayflowTokens.section
)
