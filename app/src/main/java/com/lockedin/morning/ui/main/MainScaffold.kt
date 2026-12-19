package com.lockedin.morning.ui.main

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.lockedin.morning.ui.theme.extra

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    Tab("today", "Today", Icons.Rounded.WbSunny),
    Tab("review", "Study", Icons.Rounded.School),
    Tab("learn", "Learn", Icons.Rounded.PlayCircle),
    Tab("friends", "Friends", Icons.Rounded.Group),
    Tab("you", "You", Icons.Rounded.Insights),
)

fun NavHostController.goTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** From a page that is on top of another one. [goTab] alone would bring the page back, if it was opened from Review. */
private fun NavHostController.leaveToReview() { if (!popBackStack("review", false)) { popBackStack(); goTab("review") } }

@Composable
fun MainScaffold() {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: "today"
    val showBar = TABS.any { it.route == route }
    val pending by MainActivity.openRoute.collectAsState()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var news by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(WhatsNew.pending(com.lockedin.morning.core.Updater.currentBuild(ctx))) }
    news?.let { (notes, tour) ->
        WhatsNewDialog(notes, tour) {
            com.lockedin.morning.App.settings.seenBuild = com.lockedin.morning.core.Updater.currentBuild(ctx)
            news = null
        }
    }
    // One popup at a time: the crash report comes after "What's new".
    if (news == null) CrashDialog()
    LaunchedEffect(pending) {
        val r = pending ?: return@LaunchedEffect
        MainActivity.openRoute.value = null
        if (TABS.any { it.route == r }) nav.goTab(r) else nav.navigate(r) { launchSingleTop = true }
    }
    RoomWatch(onCards = route == "today" || route == "study" || route == "friends")
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBar) NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                TABS.forEach { t ->
                    NavigationBarItem(
                        selected = route == t.route,
                        onClick = { nav.goTab(t.route) },
                        icon = { Icon(t.icon, contentDescription = t.label) },
                        label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            unselectedIconColor = extra.muted, unselectedTextColor = extra.muted,
                        ),
                    )
                }
            }
        },
    ) { pad ->
      androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
        NavHost(
            nav, startDestination = "today", modifier = Modifier.fillMaxSize(),
            enterTransition = { fadeIn() }, exitTransition = { fadeOut() },
        ) {
            composable("today") { TodayScreen(pad, onGrow = { nav.navigate(it) }, onSettings = { nav.navigate("settings") }, onReview = { nav.goTab("review") }, onLearn = { nav.goTab("learn") }) }
            composable("learn") { LearnScreen(pad, onNote = { nav.navigate("note") }, onPhoto = { nav.navigate("photo") }, onVideo = { nav.navigate("video/$it") }) }
            composable("review") { ReviewScreen(pad, onOpen = { nav.navigate(it) { launchSingleTop = true } }) }
            composable("friends") { FriendsScreen(pad, onSettings = { nav.navigate("settings") }) }
            composable("you") { YouScreen(pad, onSettings = { nav.navigate("settings") }, onReport = { nav.navigate("report") }, onYear = { nav.navigate("year") }, onResults = { nav.navigate("results") }, onCalm = { nav.navigate("calm") }) }
            composable("results") { ResultsScreen(onBack = { nav.popBackStack() }) }
            composable("report") { ReportScreen(onBack = { nav.popBackStack() }) }
            composable("grow") { GrowScreen(onBack = { nav.popBackStack() }, onOpen = { nav.navigate(it) { launchSingleTop = true } }) }
            composable("coach") { CoachScreen(onBack = { nav.popBackStack() }, onSettings = { nav.navigate("settings") }) }
            composable("calm") { CalmScreen(onBack = { nav.popBackStack() }) }
            composable("pro") { ProScreen(onBack = { nav.popBackStack() }) }
            composable("settings") { SettingsScreen(onBack = { nav.popBackStack() }) }
            composable("settings/{sec}") { e -> SettingsScreen(onBack = { nav.popBackStack() }, start = e.arguments?.getString("sec")) }
            composable("study") { StudyScreen(onBack = { nav.popBackStack() }, onSettings = { nav.navigate("settings/STUDY") }, onOpen = { r -> if (TABS.any { it.route == r }) nav.goTab(r) else nav.navigate(r) { launchSingleTop = true } }) }
            composable("plan") { PlanScreen(onBack = { nav.popBackStack() }) }
            composable("exam") { NewExamScreen(onBack = { nav.popBackStack() }, onDone = { id -> nav.navigate("exam/$id") { popUpTo("exam") { inclusive = true } } }) }
            composable("exam/{id}") { e -> ExamScreen(e.arguments?.getString("id") ?: "", onBack = { nav.popBackStack() }, onOpen = { r -> if (r != "study" || !nav.popBackStack("study", false)) nav.navigate(r) { launchSingleTop = true } }) }
            composable("photo") { PhotoScreen(null, onBack = { nav.popBackStack() }) }
            composable("photo/{exam}") { e -> PhotoScreen(e.arguments?.getString("exam"), onBack = { nav.popBackStack() }) }
            composable("test") { TestScreen("", onBack = { nav.popBackStack() }) { nav.leaveToReview() } }
            composable("test/{exam}") { e -> TestScreen(e.arguments?.getString("exam") ?: "", onBack = { nav.popBackStack() }) { nav.leaveToReview() } }
            composable("listen") { ListenScreen(onBack = { nav.popBackStack() }) }
            composable("timetable") { TimetableScreen(onBack = { nav.popBackStack() }, onStudy = { nav.navigate("study") { launchSingleTop = true } }) }
            composable("homework") { HomeworkScreen(onBack = { nav.popBackStack() }, onStudy = { nav.navigate("study") { launchSingleTop = true } }) }
            composable("blurt/{id}") { e -> BlurtScreen(e.arguments?.getString("id") ?: "", onBack = { nav.popBackStack() }) }
            composable("week") { WeekScreen(onBack = { nav.popBackStack() }, onShare = { nav.navigate("timeline") { launchSingleTop = true } }) }
            composable("timeline") { TimelineScreen(onBack = { nav.popBackStack() }) }
            composable("kit/{id}") { e -> KitScreen(e.arguments?.getString("id") ?: "", onBack = { nav.popBackStack() }) }
            composable("morning/{id}") { e -> MorningScreen(e.arguments?.getString("id") ?: "", onBack = { nav.popBackStack() }, onOpen = { nav.navigate(it) { launchSingleTop = true } }) }
            composable("reread/{id}") { e -> RereadScreen(e.arguments?.getString("id") ?: "", onBack = { nav.popBackStack() }) }
            composable("grades/{id}") { e -> GradesScreen(e.arguments?.getString("id") ?: "", onBack = { nav.popBackStack() }) }
            composable("ready/{id}") { e -> ReadyScreen(e.arguments?.getString("id") ?: "", onBack = { nav.popBackStack() }, onOpen = { nav.navigate(it) { launchSingleTop = true } }) }
            composable("cheatsheet/{id}") { e -> CheatSheetScreen(e.arguments?.getString("id") ?: "", onBack = { nav.popBackStack() }) }
            composable("paper/{id}") { e -> PaperScreen(e.arguments?.getString("id") ?: "", onBack = { nav.popBackStack() }, onOpen = { nav.navigate(it) { launchSingleTop = true } }) }
            composable("mistakes/{id}") { e -> MistakesScreen(e.arguments?.getString("id") ?: "", onBack = { nav.popBackStack() }, onOpen = { nav.navigate(it) { launchSingleTop = true } }) }
            composable("cram/{id}") { e -> CramScreen(e.arguments?.getString("id") ?: "", onBack = { nav.popBackStack() }) }
            composable("warmup/{id}") { e -> WarmupScreen(e.arguments?.getString("id") ?: "", onBack = { nav.popBackStack() }, onOpen = { nav.navigate(it) }) }
            composable("hard") { HardScreen(onBack = { nav.popBackStack() }) }
            composable("cards") { CardsScreen(onBack = { nav.popBackStack() }, onOpen = { nav.navigate(it) }) }
            composable("newcard") { NewCardScreen(onBack = { nav.popBackStack() }) }
            composable("hours") { HoursScreen(onBack = { nav.popBackStack() }) }
            composable("explain") { ExplainScreen("", onBack = { nav.popBackStack() }) { nav.leaveToReview() } }
            composable("explain/{id}") { e -> ExplainScreen(e.arguments?.getString("id") ?: "", onBack = { nav.popBackStack() }) { nav.leaveToReview() } }
            composable("teach") { TeachScreen("", onBack = { nav.popBackStack() }) { nav.leaveToReview() } }
            composable("teach/{id}") { e -> TeachScreen(e.arguments?.getString("id") ?: "", onBack = { nav.popBackStack() }) { nav.leaveToReview() } }
            composable("year") { YearScreen(onBack = { nav.popBackStack() }) }
            composable("texts") { TextsScreen(onBack = { nav.popBackStack() }, onOpen = { nav.navigate(it) { launchSingleTop = true } }) }
            composable("newtext") { NewTextScreen(onBack = { nav.popBackStack() }, onDone = { id -> nav.navigate("text/$id") { popUpTo("newtext") { inclusive = true } } }) }
            composable("text/{id}") { e -> TextScreen(e.arguments?.getString("id") ?: "", onBack = { nav.popBackStack() }) }
            composable("recall/{t}") { e -> RecallScreen(e.arguments?.getString("t")?.toLongOrNull() ?: 0L, onBack = { nav.popBackStack() }) }
            composable("video/{id}") { e -> VideoScreen(e.arguments?.getString("id") ?: "", onBack = { nav.popBackStack() }, onQuiz = { nav.navigate("quiz/${e.arguments?.getString("id")}") }) }
            composable("quiz/{id}") { e -> QuizScreen(e.arguments?.getString("id") ?: "", onBack = { nav.popBackStack() }) }
            composable("note") { NoteScreen(onBack = { nav.popBackStack() }, onDone = { id -> nav.navigate("video/$id") { popUpTo("note") { inclusive = true } } }) }
        }
        // Opaque strip under the status bar so scrolled content never overlaps the clock.
        if (route != "today" && route != "you") androidx.compose.foundation.layout.Spacer(
            Modifier.fillMaxWidth()
                .windowInsetsTopHeight(androidx.compose.foundation.layout.WindowInsets.statusBars)
                .background(MaterialTheme.colorScheme.background),
        )
      }
    }
}
