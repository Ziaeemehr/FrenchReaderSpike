package com.ziaee.frenchreader

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import com.ziaee.frenchreader.backup.AutoBackup
import com.ziaee.frenchreader.content.DatasetSeeder
import com.ziaee.frenchreader.content.ImageTextExtractor
import com.ziaee.frenchreader.data.AppearancePrefs
import com.ziaee.frenchreader.data.LocalePrefs
import com.ziaee.frenchreader.data.applyAppLanguage
import com.ziaee.frenchreader.exams.ExamListScreen
import com.ziaee.frenchreader.exams.ExamQuestionScreen
import com.ziaee.frenchreader.exams.ExamScreen
import com.ziaee.frenchreader.grammar.GrammarListScreen
import com.ziaee.frenchreader.grammar.GrammarNoteScreen
import com.ziaee.frenchreader.grammar.GrammarPostersScreen
import com.ziaee.frenchreader.resources.ResourcesScreen
import com.ziaee.frenchreader.studylog.StudyLogChartsScreen
import com.ziaee.frenchreader.studylog.StudyLogEntryScreen
import com.ziaee.frenchreader.studylog.StudyLogScreen
import com.ziaee.frenchreader.studylog.StudySourcesScreen
import com.ziaee.frenchreader.ui.AboutScreen
import com.ziaee.frenchreader.ui.ZabankhanAnnouncementHost
import com.ziaee.frenchreader.ui.AutoUpdatePrompt
import com.ziaee.frenchreader.ui.DatasetScreen
import com.ziaee.frenchreader.ui.ReadingScreen
import com.ziaee.frenchreader.ui.SettingsScreen
import com.ziaee.frenchreader.ui.VOCAB_SCOPE_ALL
import com.ziaee.frenchreader.ui.VocabListScreen
import com.ziaee.frenchreader.ui.VocabReviewScreen
import com.ziaee.frenchreader.ui.home.HomeScreen
import com.ziaee.frenchreader.ui.library.LibraryScreen
import com.ziaee.frenchreader.ui.shared.queryDisplayName
import com.ziaee.frenchreader.ui.statistics.StatisticsScreen
import com.ziaee.frenchreader.ui.theme.AppearanceState
import com.ziaee.frenchreader.ui.theme.FrenchReaderTheme
import com.ziaee.frenchreader.util.IncomingShare
import com.ziaee.frenchreader.util.IncomingContentKind
import com.ziaee.frenchreader.util.MAX_TEXT_IMPORT_BYTES
import com.ziaee.frenchreader.util.PendingWatchHolder
import com.ziaee.frenchreader.watch.sharedYoutubeVideoId
import com.ziaee.frenchreader.util.SharedTextHolder
import com.ziaee.frenchreader.util.readBytesLimited
import com.ziaee.frenchreader.util.classifyIncomingContent

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        applyAppLanguage(LocalePrefs.get(this))

        if (!Python.isStarted()) {
            Python.start(AndroidPlatform(this))
        }

        // A recreated activity (rotation, process restore) already restored its screens; handling the
        // launch intent again would import the same share twice or push a second Watch screen.
        if (savedInstanceState == null) handleIncomingIntent(intent)
        DatasetSeeder.seedIfNeeded(applicationContext)

        // One-time load from persisted prefs into the live state object;
        // SettingsScreen keeps both in sync on every change after this.
        AppearanceState.themeMode = AppearancePrefs.getThemeMode(this)
        AppearanceState.readingBackground = AppearancePrefs.getReadingBackground(this)
        AppearanceState.fontScale = AppearancePrefs.getFontScale(this)
        AppearanceState.pageNavigation = AppearancePrefs.getPageNavigation(this)
        AppearanceState.highlightColor = AppearancePrefs.getHighlightColor(this)
        AppearanceState.highlightSavedWords = AppearancePrefs.getHighlightSavedWords(this)

        setContent {
            FrenchReaderTheme(themeMode = AppearanceState.themeMode) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost()
                    ZabankhanAnnouncementHost { AutoUpdatePrompt() }
                }
            }
        }
    }

    // launchMode="singleTask" (see AndroidManifest.xml) routes a share sent
    // while the app is already running here instead of spawning a second
    // instance.
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) AutoBackup.onAppBackgrounded(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    /**
     * Accepts shared text, EPUB, PDF, and image streams, plus supported files opened
     * directly with this app. Plain-text decoding is UTF-8 and best-effort: anything
     * that fails to decode is silently ignored rather than crashing the share flow.
     */
    private fun handleIncomingIntent(intent: Intent?) {
        intent ?: return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                val streamUri = getStreamExtra(intent)
                if (streamUri != null) {
                    val kind = incomingKind(intent, streamUri)
                    when (kind) {
                        IncomingContentKind.EPUB -> SharedTextHolder.post(IncomingShare("", "", epubUri = streamUri))
                        IncomingContentKind.PDF -> SharedTextHolder.post(IncomingShare("", "", pdfUri = streamUri))
                        IncomingContentKind.IMAGE -> SharedTextHolder.post(IncomingShare("", "", imageUris = listOf(streamUri)))
                        IncomingContentKind.TEXT -> Unit
                    }
                    if (kind != IncomingContentKind.TEXT) return
                }
                val body = sharedText ?: streamUri?.let(::readTextFromUri)
                if (!body.isNullOrBlank()) {
                    if (intent.type == "text/plain" && sharedText != null) {
                        sharedYoutubeVideoId(sharedText)?.let { id ->
                            PendingWatchHolder.post(id)
                            return
                        }
                    }
                    val title = streamUri?.let { queryDisplayName(this, it) } ?: getString(R.string.text_untitled)
                    SharedTextHolder.post(IncomingShare(title, body))
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val imageUris = getStreamExtras(intent).take(ImageTextExtractor.MAX_IMAGES)
                if (imageUris.isNotEmpty()) {
                    SharedTextHolder.post(IncomingShare("", "", imageUris = imageUris))
                }
            }
            Intent.ACTION_PROCESS_TEXT -> {
                val text = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
                if (!text.isNullOrBlank()) {
                    sharedYoutubeVideoId(text)?.let { id ->
                        PendingWatchHolder.post(id)
                        return
                    }
                    SharedTextHolder.post(IncomingShare(getString(R.string.text_untitled), text))
                }
            }
            Intent.ACTION_VIEW -> {
                intent.data?.let { uri ->
                    val kind = incomingKind(intent, uri)
                    when (kind) {
                        IncomingContentKind.EPUB -> SharedTextHolder.post(IncomingShare("", "", epubUri = uri))
                        IncomingContentKind.PDF -> SharedTextHolder.post(IncomingShare("", "", pdfUri = uri))
                        IncomingContentKind.IMAGE -> SharedTextHolder.post(IncomingShare("", "", imageUris = listOf(uri)))
                        IncomingContentKind.TEXT -> Unit
                    }
                    if (kind != IncomingContentKind.TEXT) return
                    val body = readTextFromUri(uri)
                    if (!body.isNullOrBlank()) {
                        val title = queryDisplayName(this, uri) ?: getString(R.string.text_untitled)
                        SharedTextHolder.post(IncomingShare(title, body))
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun getStreamExtra(intent: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else intent.getParcelableExtra(Intent.EXTRA_STREAM)

    @Suppress("DEPRECATION")
    private fun getStreamExtras(intent: Intent): List<Uri> =
        if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        } else {
            intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
        }

    private fun readTextFromUri(uri: Uri): String? = try {
        contentResolver.openInputStream(uri)?.use {
            it.readBytesLimited(MAX_TEXT_IMPORT_BYTES).toString(Charsets.UTF_8)
        }
    } catch (e: Exception) {
        null
    }

    private fun incomingKind(intent: Intent, uri: Uri): IncomingContentKind =
        classifyIncomingContent(
            mimeType = intent.type ?: contentResolver.getType(uri),
            displayName = queryDisplayName(this, uri, stripExtension = false)
        )
}

@Composable
private fun AppNavHost() {
    val navController = rememberNavController()
    val pendingWatch by PendingWatchHolder.pending.collectAsState()
    LaunchedEffect(pendingWatch) {
        pendingWatch?.let { id ->
            navController.navigate("watch?videoId=${Uri.encode(id)}")
            PendingWatchHolder.consume()
        }
    }
    var openAddTextOnHome by rememberSaveable { mutableStateOf(false) }

    // Home <-> Library is bottom-navigation, not a push/pop stack: reusing
    // the start destination's saved state avoids piling up duplicate Home
    // or Library entries on every tab switch (see the implementation
    // plan's Task 8, "Avoid duplicate Home/Library destinations").
    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun navigateToHomeAndAddText() {
        openAddTextOnHome = true
        navigateToTab("home")
    }

    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            HomeScreen(
                onOpenText = { id -> navController.navigate("reading/$id") },
                onOpenLibrary = { navigateToTab("library") },
                onOpenVocab = { navigateToTab("vocab") },
                onOpenProgress = { navController.navigate("progress") },
                onOpenNews = { navController.navigate("news") },
                onOpenHelp = { navController.navigate("help") },
                onOpenSettings = { navController.navigate("settings") },
                onOpenResources = { navigateToTab("resources") },
                onOpenAbout = { navController.navigate("about") },
                onOpenDataset = { navController.navigate("dataset") },
                onOpenVideos = { navController.navigate("videos") },
                onContinueWatching = { video ->
                    navController.navigate("watch?videoId=${video.videoId}&title=${Uri.encode(video.title)}&channel=${Uri.encode(video.channel)}")
                },
                onOpenGrammar = { navController.navigate("grammar") },
                onOpenExams = { route -> navController.navigate(route) },
                onStartReview = { navController.navigate("vocab_review/$VOCAB_SCOPE_ALL") },
                onAddStudyLog = { navController.navigate("study_log/entry?id=-1") },
                openAddTextSheet = openAddTextOnHome,
                onAddTextSheetOpened = { openAddTextOnHome = false }
            )
        }
        composable("library") {
            LibraryScreen(
                onOpenText = { id -> navController.navigate("reading/$id") },
                onOpenTextAt = { id, find -> navController.navigate("reading/$id?find=${Uri.encode(find)}") },
                onOpenHome = { navigateToTab("home") },
                onOpenResources = { navigateToTab("resources") },
                onWords = { navigateToTab("vocab") }
            )
        }
        composable("resources") {
            ResourcesScreen(
                onOpenHome = { navigateToTab("home") },
                onOpenLibrary = { navigateToTab("library") },
                onAddText = ::navigateToHomeAndAddText,
                onWords = { navigateToTab("vocab") },
                onOpenGrammar = { navController.navigate("grammar") },
                onOpenVideos = { navController.navigate("videos") }
            )
        }
        composable("videos") {
            com.ziaee.frenchreader.watch.VideoPickerScreen(
                onBack = { navController.popBackStack() },
                onWatch = { id, title, channel ->
                    navController.navigate("watch?videoId=$id&title=${Uri.encode(title)}&channel=${Uri.encode(channel)}")
                }
            )
        }
        composable("watch?videoId={videoId}&title={title}&channel={channel}", arguments = listOf(
            navArgument("videoId") { type = NavType.StringType },
            navArgument("title") { type = NavType.StringType; defaultValue = "" },
            navArgument("channel") { type = NavType.StringType; defaultValue = "" }
        )) { entry ->
            val videoId = entry.arguments?.getString("videoId").orEmpty()
            if (com.ziaee.frenchreader.watch.YoutubeUrl.videoId(videoId) == videoId) {
                com.ziaee.frenchreader.watch.WatchScreen(videoId, onBack = { navController.popBackStack() },
                    onOpenText = { id -> navController.navigate("reading/$id") },
                    onOpenGestureGuide = { navController.navigate("gestures?section=watch") })
            }
        }
        composable("grammar") {
            GrammarListScreen(
                onBack = { navController.popBackStack() },
                onOpenNote = { navController.navigate("grammar/note/$it") },
                onOpenPosters = { navController.navigate("grammar/posters") }
            )
        }
        composable("exams") {
            ExamListScreen(onBack = { navController.popBackStack() }, onOpenExam = { navController.navigate("exams/$it") })
        }
        composable("exams/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
            ExamScreen(id = entry.arguments?.getString("id").orEmpty(), onBack = { navController.popBackStack() },
                onOpenQuestion = { navController.navigate("exams/${entry.arguments?.getString("id")}/question/${Uri.encode(it)}") })
        }
        composable("exams/{examId}/question/{questionId}", arguments = listOf(
            navArgument("examId") { type = NavType.StringType }, navArgument("questionId") { type = NavType.StringType }
        )) { entry ->
            ExamQuestionScreen(entry.arguments?.getString("examId").orEmpty(), entry.arguments?.getString("questionId").orEmpty()) { navController.popBackStack() }
        }
        composable("grammar/posters") { GrammarPostersScreen { navController.popBackStack() } }
        composable("grammar/note/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
            GrammarNoteScreen(id = entry.arguments?.getString("id").orEmpty(), onBack = { navController.popBackStack() })
        }
        composable(
            "reading/{textId}?find={find}",
            arguments = listOf(
                navArgument("textId") { type = NavType.LongType },
                navArgument("find") { type = NavType.StringType; nullable = true; defaultValue = null }
            )
        ) { backStackEntry ->
            val textId = backStackEntry.arguments?.getLong("textId") ?: return@composable
            ReadingScreen(
                textId = textId,
                initialFind = backStackEntry.arguments?.getString("find"),
                onBack = { navController.popBackStack() },
                onOpenVocab = { navController.navigate("vocab_pushed") },
                onOpenGestureGuide = { navController.navigate("gestures?section=reading") }
            )
        }
        composable("vocab") {
            VocabListScreen(
                onBack = { navigateToTab("home") },
                onOpenReview = { scope -> navController.navigate("vocab_review/$scope") },
                onOpenDataset = { navController.navigate("dataset") },
                asTab = true,
                onHome = { navigateToTab("home") },
                onLibrary = { navigateToTab("library") },
                onAddText = ::navigateToHomeAndAddText,
                onResources = { navigateToTab("resources") }
            )
        }
        composable("vocab_pushed") {
            VocabListScreen(
                onBack = { navController.popBackStack() },
                onOpenReview = { scope -> navController.navigate("vocab_review/$scope") },
                onOpenDataset = { navController.navigate("dataset") }
            )
        }
        composable(
            "vocab_review/{scope}",
            arguments = listOf(navArgument("scope") { type = NavType.LongType })
        ) { backStackEntry ->
            val scope = backStackEntry.arguments?.getLong("scope") ?: VOCAB_SCOPE_ALL
            VocabReviewScreen(scope = scope, onBack = { navController.popBackStack() }, onOpenSettings = { navController.navigate("settings") })
        }
        composable("settings") {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenAbout = { navController.navigate("about") },
                onOpenDataset = { navController.navigate("dataset") },
                onOpenHelp = { navController.navigate("help") },
                onOpenVoiceGuide = { navController.navigate("help/voice") }
            )
        }
        composable("help") {
            com.ziaee.frenchreader.ui.HelpGuidesScreen(
                onOpenGestures = { navController.navigate("gestures") },
                onOpenLanguageModel = { navController.navigate("help/language-model") },
                onOpenVoice = { navController.navigate("help/voice") },
                onBack = { navController.popBackStack() }
            )
        }
        composable("help/language-model") {
            com.ziaee.frenchreader.ui.GuideSetupScreen(voice = false, onBack = { navController.popBackStack() })
        }
        composable("help/voice") {
            com.ziaee.frenchreader.ui.GuideSetupScreen(voice = true, onBack = { navController.popBackStack() })
        }
        composable("gestures?section={section}", arguments = listOf(
            navArgument("section") { type = NavType.StringType; defaultValue = "" }
        )) { entry ->
            com.ziaee.frenchreader.ui.GestureGuideScreen(
                section = entry.arguments?.getString("section").orEmpty(),
                onBack = { navController.popBackStack() }
            )
        }
        composable("dataset") { DatasetScreen { navController.popBackStack() } }
        composable("progress?tab={tab}", arguments = listOf(navArgument("tab") { type = NavType.IntType; defaultValue = 0 })) { entry ->
            com.ziaee.frenchreader.ui.home.ProgressScreen(
                onBack = { navController.popBackStack("home", false) },
                onAdd = { navController.navigate("study_log/entry?id=-1") },
                onEdit = { navController.navigate("study_log/entry?id=$it") },
                onSources = { navController.navigate("study_log/sources") },
                onCharts = { navController.navigate("study_log/charts") },
                initialTab = entry.arguments?.getInt("tab") ?: 0
            )
        }
        composable("news") {
            com.ziaee.frenchreader.ui.home.NewsScreen(
                onBack = { navController.popBackStack() },
                onOpenText = { navController.navigate("reading/$it") }
            )
        }
        composable("statistics") {
            StatisticsScreen(
                onBack = { navController.popBackStack() },
                onOpenStudyLog = { navController.navigate("study_log") }
            )
        }
        composable("study_log") {
            StudyLogScreen(
                onBack = { navController.popBackStack() },
                onAdd = { navController.navigate("study_log/entry?id=-1") },
                onEdit = { navController.navigate("study_log/entry?id=$it") },
                onSources = { navController.navigate("study_log/sources") },
                onCharts = { navController.navigate("study_log/charts") }
            )
        }
        composable(
            route = "study_log/entry?id={id}",
            arguments = listOf(
                navArgument("id") {
                    type = NavType.LongType
                    defaultValue = -1L
                }
            )
        ) { entry ->
            StudyLogEntryScreen(
                entryId = entry.arguments?.getLong("id")?.takeIf { it >= 0 },
                onBack = { navController.popBackStack() }
            )
        }
        composable("study_log/sources") {
            StudySourcesScreen(
                onBack = { navController.popBackStack() }
            )
        }
        composable("study_log/charts") {
            StudyLogChartsScreen(
                onBack = { navController.popBackStack() }
            )
        }
        composable("about") {
            AboutScreen(onBack = { navController.popBackStack() })
        }
    }
}
