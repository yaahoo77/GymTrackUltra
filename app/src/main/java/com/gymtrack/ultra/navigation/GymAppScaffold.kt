package com.gymtrack.ultra.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import com.gymtrack.ultra.ui.components.AmbientBackdrop
import com.gymtrack.ultra.ui.components.glassRim
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.gymtrack.ultra.features.history.HistoryDetailScreen
import com.gymtrack.ultra.features.history.HistoryScreen
import com.gymtrack.ultra.features.nutrition.NutritionScreen
import com.gymtrack.ultra.features.complete.WorkoutCompleteScreen
import com.gymtrack.ultra.features.home.HomeScreen
import com.gymtrack.ultra.features.live.LiveWorkoutScreen
import com.gymtrack.ultra.features.panel.PanelSyncScreen
import com.gymtrack.ultra.features.profile.ProfileScreen
import com.gymtrack.ultra.features.ranks.RanksScreen
import com.gymtrack.ultra.features.statistics.StatsScreen
import com.gymtrack.ultra.features.workout.PlanDayScreen
import com.gymtrack.ultra.features.workout.WorkoutPlanScreen
import com.gymtrack.ultra.ui.components.rememberGtHaptics
import com.gymtrack.ultra.ui.theme.GtColors
import com.gymtrack.ultra.ui.theme.GtDurations
import com.gymtrack.ultra.ui.theme.LocalGtMotion
import kotlinx.coroutines.launch

@Composable
fun GymAppScaffold() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = currentDestination != null &&
        !currentDestination.hierarchy.any { it.hasRoute(LiveWorkoutRoute::class) || it.hasRoute(WorkoutCompleteRoute::class) }

    val hazeState = rememberHazeState()
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Treść kończy się nad dockiem, ale jego górne DOCK_OVERLAP przykrywa przewijaną treść — tam widać rozmycie.
    val bottomSpace by animateDpAsState(
        targetValue = if (showBottomBar) DOCK_HEIGHT + DOCK_MARGIN + navInset - DOCK_OVERLAP else navInset,
        label = "dockSpace",
    )

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .hazeSource(hazeState),
            ) {
                AmbientBackdrop()
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(bottom = bottomSpace),
                ) {
                    GymNavHost(navController)
                }
            }
            AnimatedVisibility(
                visible = showBottomBar,
                enter = slideInVertically { it },
                exit = slideOutVertically { it },
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                GymBottomBar(
                    currentDestination = currentDestination,
                    onSelect = { navController.navigateToTopLevel(it) },
                    hazeState = hazeState,
                    modifier = Modifier
                        .padding(horizontal = 14.dp)
                        .padding(bottom = DOCK_MARGIN + navInset),
                )
            }
        }
    }
}

private val DOCK_HEIGHT = 68.dp
private val DOCK_MARGIN = 12.dp
private val DOCK_OVERLAP = 22.dp

@Composable
private fun GymNavHost(navController: NavHostController) {
    val reduced = LocalGtMotion.current.reduced
    val enter: EnterTransition = if (reduced) {
        fadeIn(tween(GtDurations.Reduced))
    } else {
        fadeIn(tween(GtDurations.Medium)) + slideInHorizontally(tween(GtDurations.Medium)) { it / 24 }
    }
    val exit: ExitTransition = fadeOut(tween(if (reduced) GtDurations.Reduced else GtDurations.Fast))

    NavHost(
        navController = navController,
        startDestination = HomeRoute,
        enterTransition = { enter },
        exitTransition = { exit },
        popEnterTransition = { enter },
        popExitTransition = { exit },
    ) {
        composable<HomeRoute> {
            HomeScreen(
                onOpenLiveWorkout = { navController.navigate(LiveWorkoutRoute) { launchSingleTop = true } },
                onOpenPlanDay = { dayId -> navController.navigate(PlanDayRoute(dayId)) },
                onOpenRanks = { navController.navigateToTopLevel(TopLevelDestination.RANKS) },
                onOpenProtein = { navController.navigate(NutritionRoute) { launchSingleTop = true } },
            )
        }
        composable<NutritionRoute> {
            NutritionScreen(onBack = { navController.popBackStack() })
        }
        composable<WorkoutRoute> {
            WorkoutPlanScreen(onOpenDay = { dayId -> navController.navigate(PlanDayRoute(dayId)) })
        }
        composable<PlanDayRoute> {
            PlanDayScreen(
                onBack = { navController.popBackStack() },
                onStarted = { navController.navigate(LiveWorkoutRoute) { launchSingleTop = true } },
            )
        }
        composable<LiveWorkoutRoute> {
            LiveWorkoutScreen(
                onMinimize = {
                    if (!navController.popBackStack()) navController.navigateToTopLevel(TopLevelDestination.HOME)
                },
                onFinished = { sessionId ->
                    navController.navigate(WorkoutCompleteRoute(sessionId)) {
                        popUpTo(LiveWorkoutRoute) { inclusive = true }
                    }
                },
                onDiscarded = {
                    navController.navigate(HomeRoute) {
                        popUpTo(navController.graph.findStartDestination().id) { inclusive = false }
                        launchSingleTop = true
                    }
                },
            )
        }
        composable<WorkoutCompleteRoute> {
            WorkoutCompleteScreen(
                onDone = {
                    navController.navigate(HomeRoute) {
                        popUpTo(navController.graph.findStartDestination().id) { inclusive = false }
                        launchSingleTop = true
                    }
                },
            )
        }
        composable<RanksRoute> { RanksScreen() }
        composable<StatsRoute> {
            StatsScreen(onOpenHistory = { navController.navigate(HistoryRoute) { launchSingleTop = true } })
        }
        composable<HistoryRoute> {
            HistoryScreen(
                onBack = { navController.popBackStack() },
                onOpen = { id -> navController.navigate(HistoryDetailRoute(id)) },
            )
        }
        composable<HistoryDetailRoute> {
            HistoryDetailScreen(onBack = { navController.popBackStack() })
        }
        composable<ProfileRoute> {
            ProfileScreen(onOpenPanel = { navController.navigate(PanelSyncRoute) { launchSingleTop = true } })
        }
        composable<PanelSyncRoute> {
            PanelSyncScreen(onBack = { navController.popBackStack() })
        }
    }
}

/**
 * Pływający dock ze szkła: pod spodem przewija się treść, rozmyta (Haze: RenderEffect na Androidzie 12+;
 * starsze dostają przydymione szkło bez rozmycia). Aktywna zakładka siedzi pod małą soczewką z limonkowym blaskiem.
 */
@Composable
private fun GymBottomBar(
    currentDestination: NavDestination?,
    onSelect: (TopLevelDestination) -> Unit,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberGtHaptics()
    val shape = RoundedCornerShape(26.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(DOCK_HEIGHT)
            .shadow(18.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .hazeEffect(
                state = hazeState,
                style = HazeStyle(
                    backgroundColor = GtColors.Background,
                    tint = HazeTint(GtColors.GlassBase.copy(alpha = 0.55f)),
                    blurRadius = 22.dp,
                    noiseFactor = 0.04f,
                    fallbackTint = HazeTint(GtColors.GlassBaseStrong),
                ),
            )
            .border(1.dp, glassRim(), shape)
            .selectableGroup()
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TopLevelDestination.entries.forEach { destination ->
            val selected = currentDestination.isOnTab(destination)
            DockItem(
                destination = destination,
                selected = selected,
                onClick = {
                    if (!selected) haptics.tick()
                    onSelect(destination)
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun DockItem(
    destination: TopLevelDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(20.dp)
    val lens by animateFloatAsState(if (selected) 1f else 0f, label = "lens")
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(shape)
            .then(
                if (lens > 0.01f) {
                    Modifier
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.12f * lens), GtColors.Lime.copy(alpha = 0.06f * lens)),
                            ),
                            shape,
                        )
                        .border(1.dp, glassRim(GtColors.Lime.copy(alpha = 0.5f * lens)), shape)
                } else {
                    Modifier
                },
            )
            .selectable(selected = selected, onClick = onClick, role = Role.Tab)
            .semantics { contentDescription = destination.accessibilityLabel },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            CompositionLocalProvider(LocalContentColor provides if (selected) GtColors.Lime else GtColors.TextMuted) {
                BouncyTabIcon(destination.icon, selected)
            }
        }
        Text(
            text = destination.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) GtColors.TextPrimary else GtColors.TextMuted,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}

private fun NavDestination?.isOnTab(destination: TopLevelDestination): Boolean {
    if (this == null) return false
    if (hierarchy.any { it.hasRoute(destination.route::class) }) return true
    if (destination == TopLevelDestination.HOME && hierarchy.any { it.hasRoute(NutritionRoute::class) }) return true
    if (destination == TopLevelDestination.STATS &&
        hierarchy.any { it.hasRoute(HistoryRoute::class) || it.hasRoute(HistoryDetailRoute::class) }
    ) {
        return true
    }
    if (destination == TopLevelDestination.PROFILE && hierarchy.any { it.hasRoute(PanelSyncRoute::class) }) return true
    return destination == TopLevelDestination.WORKOUT && hierarchy.any { it.hasRoute(PlanDayRoute::class) }
}

fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** Ikona zakładki: przy wybraniu podskakuje i "ściska się" jak guma. */
@Composable
private fun BouncyTabIcon(icon: ImageVector, selected: Boolean) {
    val reduced = LocalGtMotion.current.reduced
    val scale = remember { Animatable(1f) }
    val lift = remember { Animatable(0f) }
    var previous by remember { mutableStateOf(selected) }
    LaunchedEffect(selected) {
        val becameSelected = selected && !previous
        previous = selected
        if (!becameSelected || reduced) return@LaunchedEffect
        launch {
            scale.snapTo(0.7f)
            scale.animateTo(1f, spring(dampingRatio = 0.38f, stiffness = Spring.StiffnessMedium))
        }
        lift.animateTo(-5f, tween(120))
        lift.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow))
    }
    Icon(
        icon,
        contentDescription = null,
        modifier = Modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
            translationY = lift.value * density
        },
    )
}
