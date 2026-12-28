package com.gamevault.android

import android.os.Bundle
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import java.time.DateTimeException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class AppPalette(
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val border: Color,
    val header: Color,
    val light: Boolean
)

private val palettes = mapOf(
    "blue-dark" to AppPalette(Color(0xFF101014), Color(0xFF19191F), Color(0xFF24242C), Color(0xFFF5F5F5), Color(0xFF9999A5), Color(0xFF51ACD6), Color(0xFF292930), Color(0xFF151519), false),
    "blue-light" to AppPalette(Color(0xFFEDF6FB), Color(0xFFF9FCFE), Color(0xFFE3F0F7), Color(0xFF172D3B), Color(0xFF5F7482), Color(0xFF51ACD6), Color(0xFFC9DCE8), Color(0xFFF5FAFD), true),
    "purple-dark" to AppPalette(Color(0xFF110F17), Color(0xFF1C1923), Color(0xFF282331), Color(0xFFF5F1FA), Color(0xFFAAA2B2), Color(0xFFB99AF5), Color(0xFF37313F), Color(0xFF18151F), false),
    "purple-light" to AppPalette(Color(0xFFF4F0FA), Color(0xFFFCFAFF), Color(0xFFEEE7F8), Color(0xFF30243E), Color(0xFF756984), Color(0xFF805BB7), Color(0xFFD9CDE9), Color(0xFFF9F6FD), true),
    "green-dark" to AppPalette(Color(0xFF0F1513), Color(0xFF18211E), Color(0xFF22302A), Color(0xFFF0F6F2), Color(0xFFA0AFA6), Color(0xFF67C89B), Color(0xFF2D3D35), Color(0xFF141C18), false),
    "green-light" to AppPalette(Color(0xFFEEF7F1), Color(0xFFFBFEFC), Color(0xFFE5F2E9), Color(0xFF1D3829), Color(0xFF637B6B), Color(0xFF368A64), Color(0xFFC9DFD0), Color(0xFFF6FBF7), true)
)

private var activePalette by mutableStateOf(palettes.getValue("blue-dark"))
private val PageBackground get() = activePalette.background
private val CardSurface get() = activePalette.surface
private val HoverSurface get() = activePalette.surfaceVariant
private val MainText get() = activePalette.text
private val MutedText get() = activePalette.muted
private val Accent get() = activePalette.accent
private val Border get() = activePalette.border

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as GameVaultApplication
        setContent { GameVaultApp(app) }
    }
}

@Composable
private fun GameVaultApp(app: GameVaultApplication) {
    val scope = rememberCoroutineScope()
    val games by app.database.gameDao().observeAll().collectAsStateWithLifecycle(emptyList())
    val preferences = remember { app.getSharedPreferences("appearance", Context.MODE_PRIVATE) }
    val libraryPreferences = remember { app.getSharedPreferences("library", Context.MODE_PRIVATE) }
    var themeKey by remember { mutableStateOf(preferences.getString("theme", "blue-dark")?.takeIf { it in palettes } ?: "blue-dark") }
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<RawgGame>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<RawgGame?>(null) }
    var viewing by remember { mutableStateOf<GameEntity?>(null) }
    var editing by remember { mutableStateOf<GameEntity?>(null) }
    var manuallyAdding by remember { mutableStateOf(false) }
    var librarySearch by remember { mutableStateOf("") }
    var librarySort by remember {
        mutableStateOf(libraryPreferences.getString("sort", "recent")?.takeIf { it in setOf("recent", "name", "rating", "release", "completion") } ?: "recent")
    }
    var librarySortAscending by remember { mutableStateOf(libraryPreferences.getBoolean("sortAscending", false)) }
    var pendingExport by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val exportText = pendingExport
        if (uri != null && exportText != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        app.contentResolver.openOutputStream(uri)?.use { it.write(exportText.toByteArray(Charsets.UTF_8)) }
                            ?: error("Unable to open the selected file.")
                    }
                }.onSuccess { message = "Your game list was exported." }
                    .onFailure { message = it.message ?: "Unable to export your game list." }
                pendingExport = null
            }
        } else pendingExport = null
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val currentGames = games
            scope.launch {
                runCatching {
                    val imported = withContext(Dispatchers.IO) {
                        val contents = app.contentResolver.openInputStream(uri)?.use { stream ->
                            String(stream.readBoundedBytes(5_000_000), Charsets.UTF_8)
                        } ?: error("Unable to read the selected file.")
                        parseGameList(contents)
                    }
                    val seenIds = currentGames.mapTo(mutableSetOf()) { it.rawgId }
                    var added = 0
                    var skipped = 0
                    imported.forEach { game ->
                        if (!seenIds.add(game.rawgId)) skipped++
                        else if (app.database.gameDao().insertIfAbsent(game) == -1L) skipped++
                        else added++
                    }
                    "Imported $added game${if (added == 1) "" else "s"}. Skipped $skipped already in your library or duplicated in the file."
                }.onSuccess { message = it }
                    .onFailure { message = it.message ?: "Unable to import this game list." }
            }
        }
    }

    LaunchedEffect(themeKey) {
        activePalette = palettes.getValue(themeKey)
        preferences.edit().putString("theme", themeKey).apply()
    }

    fun searchGames() {
        val searchText = query.trim()
        if (searchText.length < 3 || busy) return
        busy = true
        scope.launch {
            runCatching { app.rawg.search(searchText) }
                .onSuccess { results = it }
                .onFailure { message = it.message }
                .also { busy = false }
        }
    }

    LaunchedEffect(tab) {
        if (tab == 1 && query.isBlank() && results.isEmpty() && !busy && BuildConfig.RAWG_API_KEY.isNotBlank()) {
            busy = true
            runCatching { app.rawg.trending() }
                .onSuccess { results = it }
                .onFailure { message = it.message }
                .also { busy = false }
        }
    }

    GameVaultTheme {
        Scaffold(
            containerColor = PageBackground,
            bottomBar = {
                NavigationBar(containerColor = activePalette.header) {
                    NavigationBarItem(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        icon = { Icon(Icons.Default.Home, null) },
                        label = { Text("Home") }
                    )
                    NavigationBarItem(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        icon = { Icon(Icons.Default.Explore, null) },
                        label = { Text("Discover") }
                    )
                    NavigationBarItem(
                        selected = tab == 2 || tab == 3,
                        onClick = { tab = 2 },
                        icon = { Icon(Icons.Default.SportsEsports, null) },
                        label = { Text("My Games") }
                    )
                }
            },
            floatingActionButton = {
                if (tab == 2) FloatingActionButton(
                    onClick = { manuallyAdding = true },
                    containerColor = Accent,
                    contentColor = Color(0xFF111114)
                ) { Icon(Icons.Default.Add, "Add game") }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                AppHeader(tab, onOpenSettings = { tab = 3 }, onBack = { tab = 2 })
                when (tab) {
                    0 -> DashboardScreen(
                        games = games,
                        onViewAll = { tab = 2 },
                        onDiscover = { tab = 1 },
                        onOpenGame = { viewing = it }
                    )
                    1 -> DiscoverScreen(
                        query = query,
                        onQueryChange = { query = it },
                        onSearch = { searchGames() },
                        results = results,
                        busy = busy,
                        games = games,
                        onRefresh = {
                            if (BuildConfig.RAWG_API_KEY.isBlank()) {
                                message = "Add RAWG_API_KEY to android/local.properties to discover games. Your library is available offline."
                            } else {
                                query = ""
                                busy = true
                                scope.launch {
                                    runCatching { app.rawg.trending() }
                                        .onSuccess { results = it }
                                        .onFailure { message = it.message }
                                        .also { busy = false }
                                }
                            }
                        },
                        onAdd = { selected = it }
                    )
                    2 -> LibraryScreen(
                        games = games,
                        search = librarySearch,
                        onSearchChange = { librarySearch = it },
                        sort = librarySort,
                        onSortChange = {
                            librarySort = it
                            libraryPreferences.edit().putString("sort", it).apply()
                        },
                        sortAscending = librarySortAscending,
                        onSortDirectionChange = {
                            librarySortAscending = !librarySortAscending
                            libraryPreferences.edit().putBoolean("sortAscending", librarySortAscending).apply()
                        },
                        onOpenGame = { viewing = it },
                        onDeleteGame = { game -> scope.launch { app.database.gameDao().delete(game.id) } }
                    )
                    else -> SettingsScreen(
                        themeKey = themeKey,
                        onThemeChange = { key ->
                            themeKey = key
                            activePalette = palettes.getValue(key)
                        },
                        onExport = {
                            pendingExport = exportGameList(games)
                            exportLauncher.launch("my-games.txt")
                        },
                        onImport = { importLauncher.launch(arrayOf("text/plain", "application/json")) }
                    )
                }
            }
        }
    selected?.let { game ->
        AddGameDialog(game, onDismiss = { selected = null }, onSave = { rating, progress, platform, date, notes ->
            selected = null
            scope.launch {
                busy = true
                runCatching { app.rawg.details(game.id) }.onSuccess { detailed ->
                    runCatching {
                        app.database.gameDao().insert(
                            detailed.toEntity().copy(
                                rating = rating,
                                completionPercentage = progress,
                                platform = platform,
                                dateCompleted = date,
                                notes = notes
                            )
                        )
                    }.onSuccess { message = "${detailed.name} added to My Games." }
                        .onFailure { message = "This game is already in My Games." }
                }.onFailure { message = it.message ?: "Unable to load game details." }
                busy = false
            }
        })
    }

    viewing?.let { game ->
        GameDetailsDialog(
            game = game,
            onDismiss = { viewing = null },
            onEdit = { editing = game; viewing = null },
            onRemove = {
                scope.launch { app.database.gameDao().delete(game.id) }
                viewing = null
            }
        )
    }

    editing?.let { game ->
        EditGameDialog(game, onDismiss = { editing = null }, onSave = { updated ->
            editing = null
            scope.launch { app.database.gameDao().update(updated) }
        })
    }

    if (manuallyAdding) {
        ManualAddGameDialog(onDismiss = { manuallyAdding = false }, onSave = { name, rating, progress, platform, date, notes ->
            manuallyAdding = false
            val localId = -((System.currentTimeMillis() % 2_000_000_000L).toInt().coerceAtLeast(1))
            scope.launch {
                app.database.gameDao().insert(
                    GameEntity(
                        rawgId = localId,
                        name = name,
                        posterUrl = null,
                        released = null,
                        metacritic = null,
                        description = null,
                        genres = "",
                        rating = rating,
                        completionPercentage = progress,
                        platform = platform,
                        dateCompleted = date,
                        notes = notes
                    )
                )
            }
        })
    }

    message?.let { text ->
        AlertDialog(
            onDismissRequest = { message = null },
            title = { Text("MyGameList") },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } }
        )
    }
    }
}

private fun exportGameList(games: List<GameEntity>): String {
    val items = JSONArray()
    games.sortedBy { it.name.lowercase() }.forEach { game ->
        val item = JSONObject()
            .put("RawgId", game.rawgId)
            .put("Name", game.name)
            .put("MetacriticScore", game.metacritic ?: JSONObject.NULL)
            .put("Genres", game.genres.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
            .put("Developer", game.developers.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
            .put("Publisher", game.publishers.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
            .put("MyRating", game.rating ?: JSONObject.NULL)
            .put("CompletionPercentage", game.completionPercentage)
            .put("Platform", game.platform.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
            .put("PersonalNotes", game.notes.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
            .put("DateAdded", Instant.ofEpochMilli(game.dateAdded).toString())
        item.put("PosterUrl", game.posterUrl ?: JSONObject.NULL)
        item.put("ReleaseDate", game.released?.take(10)?.let { "${it}T00:00:00" } ?: JSONObject.NULL)
        item.put("PublicRating", game.publicRating ?: JSONObject.NULL)
        item.put("DateCompleted", game.dateCompleted.takeIf { it.isNotBlank() }?.take(10)?.let { "${it}T00:00:00" } ?: JSONObject.NULL)
        items.put(item)
    }
    return "MYGAMELIST TEXT EXPORT\n" + JSONObject()
        .put("FormatVersion", 1)
        .put("ExportedAtUtc", Instant.now().toString())
        .put("Games", items)
        .toString(2)
}

private fun java.io.InputStream.readBoundedBytes(maxBytes: Int): ByteArray {
    val output = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    var total = 0
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        total += count
        require(total <= maxBytes) { "The text file is too large (5 MB maximum)." }
        output.write(buffer, 0, count)
    }
    return output.toByteArray()
}

private fun parseGameList(contents: String): List<GameEntity> {
    val header = "MYGAMELIST TEXT EXPORT\n"
    require(contents.startsWith(header)) { "This file is not a MyGameList text export." }
    val document = JSONObject(contents.substring(header.length))
    require(document.optInt("FormatVersion") == 1) { "This text export version is not supported." }
    val items = document.optJSONArray("Games") ?: error("This export does not contain a game list.")
    require(items.length() <= 10_000) { "This text file contains too many games." }

    fun JSONObject.optionalString(key: String): String? = if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() && it != "null" }
    fun JSONObject.optionalInt(key: String): Int? = if (isNull(key) || !has(key)) null else optInt(key)
    fun JSONObject.optionalDouble(key: String): Double? = if (isNull(key) || !has(key)) null else optDouble(key)
    fun JSONObject.localDate(key: String): String = optionalString(key)?.take(10).orEmpty()
    fun JSONObject.epochMillis(key: String): Long {
        val value = optionalString(key) ?: error("A game is missing its added date.")
        return runCatching { Instant.parse(value).toEpochMilli() }
            .getOrElse { LocalDate.parse(value.take(10)).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() }
    }

    return List(items.length()) { index ->
        val item = items.getJSONObject(index)
        val rawgId = item.optInt("RawgId")
        val name = item.optString("Name").trim()
        val rating = item.optionalInt("MyRating")
        val completion = item.optInt("CompletionPercentage", 0)
        require(rawgId != 0 && name.isNotBlank() && name.length <= 200 && (rating == null || rating in 0..100) && completion in 0..100) {
            "The export contains invalid game details. Nothing was imported."
        }
        GameEntity(
            rawgId = rawgId,
            name = name,
            posterUrl = item.optionalString("PosterUrl"),
            released = item.localDate("ReleaseDate").takeIf { it.isNotBlank() },
            metacritic = item.optionalInt("MetacriticScore"),
            publicRating = item.optionalDouble("PublicRating"),
            description = null,
            genres = item.optionalString("Genres").orEmpty(),
            developers = item.optionalString("Developer").orEmpty(),
            publishers = item.optionalString("Publisher").orEmpty(),
            rating = rating,
            completionPercentage = completion,
            platform = item.optionalString("Platform").orEmpty(),
            dateCompleted = item.localDate("DateCompleted"),
            notes = item.optionalString("PersonalNotes").orEmpty(),
            dateAdded = item.epochMillis("DateAdded")
        )
    }
}

@Composable
private fun GameVaultTheme(content: @Composable () -> Unit) {
    val palette = activePalette
    val scheme = if (palette.light) lightColorScheme(
        background = palette.background,
        surface = palette.surface,
        surfaceVariant = palette.surfaceVariant,
        primary = palette.accent,
        onPrimary = Color(0xFF111114),
        onBackground = palette.text,
        onSurface = palette.text,
        secondary = palette.muted,
        outline = palette.border
    ) else darkColorScheme(
        background = palette.background,
        surface = palette.surface,
        surfaceVariant = palette.surfaceVariant,
        primary = palette.accent,
        onPrimary = Color(0xFF111114),
        onBackground = palette.text,
        onSurface = palette.text,
        secondary = palette.muted,
        outline = palette.border
    )
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
private fun AppHeader(tab: Int, onOpenSettings: () -> Unit = {}, onBack: () -> Unit = {}) {
    val title = when (tab) {
        0 -> "Home"
        1 -> "Discover Games"
        2 -> "My Games"
        else -> "Settings"
    }
    Row(
        Modifier.fillMaxWidth()
            .background(activePalette.header)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (tab == 3) IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back to My Games", tint = Accent) }
        Column(Modifier.weight(1f)) {
            Text("MYGAMELIST", color = Accent, fontSize = 14.sp, letterSpacing = 2.sp, fontWeight = FontWeight.ExtraBold)
            Text(title, color = MainText, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        if (tab == 2) IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, "Settings", tint = Accent) }
    }
}

@Composable
private fun SettingsScreen(
    themeKey: String,
    onThemeChange: (String) -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit
) {
    val themeOptions = listOf(
        "blue-dark" to "Blue · Dark", "blue-light" to "Blue · Light",
        "purple-dark" to "Purple · Dark", "purple-light" to "Purple · Light",
        "green-dark" to "Green · Dark", "green-light" to "Green · Light"
    )
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Column {
            Text("Settings", color = MainText, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Choose how MyGameList looks and manage a backup of your library.", color = MutedText, style = MaterialTheme.typography.bodyMedium)
        }

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardSurface).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Appearance", color = MainText, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text("Pick an accent color and choose its dark or light version.", color = MutedText, style = MaterialTheme.typography.bodySmall)
            themeOptions.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { (key, label) ->
                        ThemeChoiceCard(key, label, selected = themeKey == key, onClick = { onThemeChange(key) }, modifier = Modifier.weight(1f))
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardSurface).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Library backup", color = MainText, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text("Export a TXT file with your game details, ratings, progress, notes, and dates. Descriptions are excluded.", color = MutedText, style = MaterialTheme.typography.bodySmall)
            Button(onClick = onExport, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color(0xFF111114))) {
                Icon(Icons.Default.FileDownload, null)
                Spacer(Modifier.width(8.dp))
                Text("Export TXT")
            }
            HorizontalDivider(color = Border)
            Text("Import a GameVault text file. Games already in your library are skipped and left unchanged.", color = MutedText, style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = onImport, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = Accent)) {
                Icon(Icons.Default.FileUpload, null)
                Spacer(Modifier.width(8.dp))
                Text("Import list")
            }
        }
    }
}

@Composable
private fun ThemeChoiceCard(key: String, label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val previewPalette = palettes.getValue(key)
    Row(
        modifier.clip(RoundedCornerShape(9.dp))
            .background(if (selected) previewPalette.surfaceVariant else previewPalette.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(Modifier.width(28.dp).height(30.dp).clip(RoundedCornerShape(5.dp)).background(previewPalette.background).padding(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(2.dp)).background(previewPalette.surface))
            Box(Modifier.fillMaxWidth(.72f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(previewPalette.accent))
        }
        Column(Modifier.weight(1f)) {
            Text(label.substringBefore(" ·"), color = previewPalette.text, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            Text(label.substringAfter("· "), color = previewPalette.muted, style = MaterialTheme.typography.labelSmall)
        }
        if (selected) Icon(Icons.Default.Check, null, tint = previewPalette.accent, modifier = Modifier.size(17.dp))
    }
}

@Composable
private fun DashboardScreen(games: List<GameEntity>, onViewAll: () -> Unit, onDiscover: () -> Unit, onOpenGame: (GameEntity) -> Unit) {
    val rated = games.mapNotNull { it.rating }
    val completed = games.count { it.completionPercentage == 100 }
    val inProgress = games.count { it.completionPercentage in 1..99 }
    val average = if (rated.isEmpty()) 0 else kotlin.math.round(rated.average()).toInt()
    val highest = games.filter { it.rating != null }.maxByOrNull { it.rating!! }
    val lowest = games.filter { it.rating != null }.minByOrNull { it.rating!! }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Column {
                Text("Your gaming journey, all in one place.", color = MutedText, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCard("Total Games", games.size.toString(), Modifier.weight(1f))
                    StatCard("Completed", completed.toString(), Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCard("In Progress", inProgress.toString(), Modifier.weight(1f))
                    StatCard("Average Rating", average.toString(), Modifier.weight(1f))
                }
            }
        }
        item { SectionHeading("Recently Added", "View All", onViewAll) }
        if (games.isEmpty()) {
            item {
                EmptyPanel(
                    title = "Your collection is empty",
                    detail = "Start discovering games and add them to My Games.",
                    icon = Icons.Default.SportsEsports,
                    actionText = "Discover Games",
                    onAction = onDiscover
                )
            }
        } else {
            items(games.take(4).chunked(2), key = { row -> row.first().id }) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { game ->
                        DashboardGameCard(game, Modifier.weight(1f), onClick = { onOpenGame(game) })
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RatedGameCard("Highest Rated", highest, Modifier.weight(1f), onClick = { highest?.let(onOpenGame) })
                RatedGameCard("Lowest Rated", lowest, Modifier.weight(1f), onClick = { lowest?.let(onOpenGame) })
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(10.dp))
            .background(CardSurface)
            .padding(horizontal = 14.dp, vertical = 16.dp)
    ) {
        Text(label, color = MutedText, style = MaterialTheme.typography.bodySmall)
        Text(value, color = MainText, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun SectionHeading(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = MainText, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) {
            TextButton(onClick = onAction) { Text(action, color = Accent) }
        }
    }
}

@Composable
private fun DashboardGameCard(game: GameEntity, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(10.dp))
            .background(CardSurface)
            .clickable(onClick = onClick)
    ) {
        Poster(game.posterUrl, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        Column(Modifier.padding(11.dp)) {
            YearsLine(game)
            Text(game.name, color = MainText, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            ScoreRow(game, compact = true, modifier = Modifier.padding(top = 10.dp))
            CompletionLine(game.completionPercentage, Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun RatedGameCard(title: String, game: GameEntity?, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier) {
        Text(title, color = MainText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 8.dp))
        if (game == null) {
            Text("No rated games yet.", color = MutedText, style = MaterialTheme.typography.bodySmall)
        } else {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(CardSurface).clickable(onClick = onClick)
            ) {
                Poster(game.posterUrl, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                Column(Modifier.padding(10.dp)) {
                    Text(game.name, color = MainText, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    ScoreRow(game, compact = true, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun DiscoverScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    results: List<RawgGame>,
    busy: Boolean,
    games: List<GameEntity>,
    onRefresh: () -> Unit,
    onAdd: (RawgGame) -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Text("Search millions of games and add them to your collection.", color = MutedText, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
            placeholder = { Text("Search games...") },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = MutedText) },
            trailingIcon = {
                if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else IconButton(onClick = onSearch) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "Search", tint = Accent) }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            singleLine = true,
            shape = RoundedCornerShape(8.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = CardSurface,
                unfocusedContainerColor = CardSurface,
                focusedBorderColor = Accent,
                unfocusedBorderColor = Color(0xFF34343C),
                focusedTextColor = MainText,
                unfocusedTextColor = MainText,
                cursorColor = Accent
            )
        )
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (query.isBlank()) "🔥 Trending Games" else "Search results", color = MainText, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (query.isBlank()) TextButton(onClick = onRefresh) { Text("Refresh", color = Accent) }
        }
        if (results.isEmpty() && !busy) {
            EmptyPanel(
                title = if (BuildConfig.RAWG_API_KEY.isBlank()) "Search millions of games" else "Discover Games",
                detail = if (BuildConfig.RAWG_API_KEY.isBlank()) "Search the RAWG catalog and add games to your collection." else "Search games and add them to your collection.",
                icon = Icons.Default.Explore
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(results, key = { it.id }) { game ->
                    DiscoverGameCard(game, alreadyAdded = games.any { it.rawgId == game.id }, onAdd = { onAdd(game) })
                }
            }
        }
        Text("Game data and images provided by RAWG.", color = MutedText, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
    }
}

@Composable
private fun DiscoverGameCard(game: RawgGame, alreadyAdded: Boolean, onAdd: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(CardSurface).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Poster(game.image, Modifier.size(width = 82.dp, height = 82.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(game.name, color = MainText, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(game.released?.take(4), game.genres.takeIf(String::isNotBlank)).joinToString(" · "), color = MutedText, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp))
            game.publicRating?.takeIf { it > 0 }?.let { ScoreBadge("Rating", kotlin.math.round(it * 20).toInt().toString(), Modifier.padding(top = 8.dp)) }
        }
        FilledTonalIconButton(onClick = onAdd, enabled = !alreadyAdded) {
            Icon(if (alreadyAdded) Icons.Default.Check else Icons.Default.Add, if (alreadyAdded) "Added" else "Add to My Games", tint = if (alreadyAdded) MutedText else Accent)
        }
    }
}

@Composable
private fun LibraryScreen(
    games: List<GameEntity>,
    search: String,
    onSearchChange: (String) -> Unit,
    sort: String,
    onSortChange: (String) -> Unit,
    sortAscending: Boolean,
    onSortDirectionChange: () -> Unit,
    onOpenGame: (GameEntity) -> Unit,
    onDeleteGame: (GameEntity) -> Unit
) {
    var sortMenuOpen by remember { mutableStateOf(false) }
    var gameToRemove by remember { mutableStateOf<GameEntity?>(null) }
    val filtered = games.filter { it.name.contains(search, ignoreCase = true) }.let { list ->
        when (sort) {
            "name" -> if (sortAscending) list.sortedBy { it.name.lowercase() } else list.sortedByDescending { it.name.lowercase() }
            "rating" -> if (sortAscending) list.sortedBy { it.rating ?: -1 } else list.sortedByDescending { it.rating ?: -1 }
            "release" -> if (sortAscending) list.sortedBy { it.released.orEmpty() } else list.sortedByDescending { it.released.orEmpty() }
            "completion" -> if (sortAscending) list.sortedBy { it.dateCompleted.ifBlank { "9999" } } else list.sortedByDescending { it.dateCompleted }
            else -> if (sortAscending) list.sortedBy { it.dateAdded } else list.sortedByDescending { it.dateAdded }
        }
    }
    Column(Modifier.fillMaxSize()) {
        Text("Your personal library, progress, and ratings in one place.", color = MutedText, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp))
        OutlinedTextField(
            value = search,
            onValueChange = onSearchChange,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
            placeholder = { Text("Search your collection...") },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = MutedText) },
            singleLine = true,
            shape = RoundedCornerShape(8.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = CardSurface,
                unfocusedContainerColor = CardSurface,
                focusedBorderColor = Accent,
                unfocusedBorderColor = Color(0xFF34343C),
                focusedTextColor = MainText,
                unfocusedTextColor = MainText,
                cursorColor = Accent
            )
        )
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${filtered.size} ${if (filtered.size == 1) "game" else "games"}", color = MutedText, modifier = Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                TextButton(onClick = { sortMenuOpen = true }) {
                    Text("Sort: ${when (sort) { "name" -> "Name"; "rating" -> "Rating"; "release" -> "Release"; "completion" -> "Completion"; else -> "Recent" }}", color = Accent)
                    Icon(Icons.Default.ArrowDropDown, null, tint = Accent)
                }
                DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                    listOf("recent" to "Recently Added", "name" to "Name", "rating" to "Highest Rated", "release" to "Releases", "completion" to "Completion Order").forEach { (key, label) ->
                        DropdownMenuItem(text = { Text(label) }, onClick = { onSortChange(key); sortMenuOpen = false })
                    }
                }
            }
            TextButton(onClick = onSortDirectionChange) { Text(if (sortAscending) "↑" else "↓", color = Accent, style = MaterialTheme.typography.titleLarge) }
            }
        }
        if (filtered.isEmpty()) {
            EmptyPanel(
                title = if (search.isBlank()) "Your collection is empty" else "No games found",
                detail = if (search.isBlank()) "Start discovering games and add them to My Games." else "Try another game title.",
                icon = Icons.Default.SportsEsports
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 90.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filtered, key = { it.id }) { game ->
                    LibraryGameCard(game, onClick = { onOpenGame(game) }, onDelete = { gameToRemove = game })
                }
            }
        }
    }
    gameToRemove?.let { game ->
        AlertDialog(
            onDismissRequest = { gameToRemove = null },
            title = { Text("Remove game?", color = MainText) },
            text = { Text("Are you sure you want to remove ${game.name} from My Games?", color = MutedText) },
            confirmButton = {
                TextButton(onClick = { onDeleteGame(game); gameToRemove = null }) {
                    Text("Remove", color = Color(0xFFDF5962))
                }
            },
            dismissButton = { TextButton(onClick = { gameToRemove = null }) { Text("Cancel", color = MutedText) } },
            containerColor = CardSurface
        )
    }
}

@Composable
private fun LibraryGameCard(game: GameEntity, onClick: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(CardSurface).clickable(onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Poster(game.posterUrl, Modifier.size(width = 82.dp, height = 92.dp))
        Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
            YearsLine(game)
            Text(game.name, color = MainText, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            ScoreRow(game, compact = true, modifier = Modifier.padding(top = 7.dp))
            CompletionLine(game.completionPercentage, Modifier.padding(top = 5.dp))
        }
        IconButton(onClick = onDelete) { Icon(Icons.Default.DeleteOutline, "Remove from My Games", tint = MutedText) }
    }
}

@Composable
private fun YearsLine(game: GameEntity) {
    Text(
        "Released ${game.released?.take(4) ?: "Unknown"} · Completed ${game.dateCompleted.take(4).ifBlank { "—" }}",
        color = MutedText,
        fontSize = 10.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun ScoreRow(game: GameEntity, compact: Boolean, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 12.dp)) {
        ScoreBadge("YOU RATED", game.rating, Modifier.weight(1f))
        ScoreBadge("PUBLIC RATING", game.publicRating?.takeIf { it > 0 }?.let { kotlin.math.round(it * 20).toInt().toString() }, Modifier.weight(1f))
    }
}

@Composable
private fun ScoreBadge(label: String, score: String?, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = MutedText, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(score ?: "—", color = MainText, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 3.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFF3A3942)).padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

@Composable
private fun ScoreBadge(label: String, score: Int?, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = MutedText, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val color = when {
            score == null -> Color(0xFF3A3942)
            score >= 70 -> Color(0xFF47BD78)
            score >= 40 -> Color(0xFFE7A43C)
            else -> Color(0xFFDF5962)
        }
        Text(
            score?.toString() ?: "—",
            color = if (score == null) MainText else Color(0xFF101014),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 3.dp).clip(RoundedCornerShape(5.dp)).background(color).padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun CompletionLine(value: Int, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Completion", color = MutedText, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
            Text("$value%", color = MainText, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
        }
        LinearProgressIndicator(
            progress = { value.coerceIn(0, 100) / 100f },
            modifier = Modifier.fillMaxWidth().padding(top = 5.dp).height(4.dp).clip(RoundedCornerShape(3.dp)),
            color = Accent,
            trackColor = HoverSurface
        )
    }
}

@Composable
private fun Poster(url: String?, modifier: Modifier = Modifier) {
    AsyncImage(
        model = url,
        contentDescription = null,
        modifier = modifier.clip(RoundedCornerShape(6.dp)).background(HoverSurface),
        contentScale = ContentScale.Crop
    )
}

@Composable
private fun EmptyPanel(title: String, detail: String, icon: androidx.compose.ui.graphics.vector.ImageVector, actionText: String? = null, onAction: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, null, tint = Accent, modifier = Modifier.size(36.dp))
        Text(title, color = MainText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp))
        Text(detail, color = MutedText, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
        if (actionText != null && onAction != null) {
            Button(onClick = onAction, colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color(0xFF111114)), modifier = Modifier.padding(top = 16.dp)) {
                Text(actionText, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun GameDetailsDialog(game: GameEntity, onDismiss: () -> Unit, onEdit: () -> Unit, onRemove: () -> Unit) {
    var confirmRemove by remember(game.id) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(game.name, color = MainText, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!game.posterUrl.isNullOrBlank()) Poster(game.posterUrl, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                DetailSection("Game Information", listOf(
                    "Release date" to (game.released ?: "Unknown"),
                    "Genres" to game.genres.ifBlank { "Unknown" },
                    "Developer" to game.developers.ifBlank { "Unknown" },
                    "Publisher" to game.publishers.ifBlank { "Unknown" },
                    "PUBLIC RATING" to (game.publicRating?.takeIf { it > 0 }?.let { kotlin.math.round(it * 20).toInt().toString() } ?: "N/A")
                ))
                DetailSection("My Experience", listOf(
                    "My Rating" to (game.rating?.toString() ?: "Not rated"),
                    "Completion" to "${game.completionPercentage}%",
                    "Platform" to game.platform.ifBlank { "Not specified" },
                    "Date Completed" to game.dateCompleted.ifBlank { "Not specified" }
                ))
                if (game.notes.isNotBlank()) DetailSection("My Notes", listOf("" to game.notes))
                if (!game.description.isNullOrBlank()) DetailSection("About the Game", listOf("" to game.description))
            }
        },
        confirmButton = {
            TextButton(onClick = onEdit) { Text("Edit Game", color = Accent) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { confirmRemove = true }) { Text("Remove", color = Color(0xFFDF5962)) }
                TextButton(onClick = onDismiss) { Text("Close", color = MutedText) }
            }
        },
        containerColor = CardSurface,
        titleContentColor = MainText,
        textContentColor = MainText
    )
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Remove game?", color = MainText) },
            text = { Text("Are you sure you want to remove ${game.name} from My Games?", color = MutedText) },
            confirmButton = {
                TextButton(onClick = onRemove) { Text("Remove", color = Color(0xFFDF5962)) }
            },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel", color = MutedText) } },
            containerColor = CardSurface
        )
    }
}

@Composable
private fun DetailSection(title: String, values: List<Pair<String, String>>) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(CardSurface).padding(12.dp)) {
        Text(title, color = MainText, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
        values.forEach { (label, value) ->
            if (label.isBlank()) Text(value, color = MutedText, style = MaterialTheme.typography.bodySmall)
            else Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(label, color = MutedText, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Text(value, color = MainText, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun ManualAddGameDialog(onDismiss: () -> Unit, onSave: (String, Int?, Int, String, String, String) -> Unit) {
    GameFormDialog(
        title = "Add to MyGames",
        gameName = "",
        allowTitleEdit = true,
        initialCompletion = 100,
        submitLabel = "Add to MyGames",
        onDismiss = onDismiss,
        onSave = onSave
    )
}

@Composable
private fun AddGameDialog(game: RawgGame, onDismiss: () -> Unit, onSave: (Int?, Int, String, String, String) -> Unit) {
    GameFormDialog(
        title = "Add ${game.name} to MyGames",
        gameName = game.name,
        allowTitleEdit = false,
        initialCompletion = 100,
        submitLabel = "Add to MyGames",
        onDismiss = onDismiss,
        onSave = { _, rating, progress, platform, date, notes -> onSave(rating, progress, platform, date, notes) }
    )
}

@Composable
private fun EditGameDialog(game: GameEntity, onDismiss: () -> Unit, onSave: (GameEntity) -> Unit) {
    GameFormDialog(
        title = "Edit Game",
        gameName = game.name,
        allowTitleEdit = false,
        initialRating = game.rating,
        initialCompletion = game.completionPercentage,
        initialPlatform = game.platform,
        initialDate = game.dateCompleted,
        initialNotes = game.notes,
        submitLabel = "Save Changes",
        onDismiss = onDismiss,
        onSave = { _, rating, completion, platform, date, notes ->
            onSave(game.copy(rating = rating, completionPercentage = completion, platform = platform, dateCompleted = date, notes = notes))
        }
    )
}

@Composable
private fun GameFormDialog(
    title: String,
    gameName: String,
    allowTitleEdit: Boolean,
    initialRating: Int? = null,
    initialCompletion: Int = 100,
    initialPlatform: String = "",
    initialDate: String = "",
    initialNotes: String = "",
    submitLabel: String,
    onDismiss: () -> Unit,
    onSave: (String, Int?, Int, String, String, String) -> Unit
) {
    val parsedInitialDate = remember(initialDate) {
        runCatching { initialDate.take(10).takeIf(String::isNotBlank)?.let(LocalDate::parse) }.getOrNull()
    }
    val initialPrecision = when {
        parsedInitialDate == null -> ""
        parsedInitialDate.dayOfMonth != 1 -> "day"
        parsedInitialDate.monthValue != 1 -> "month"
        else -> "year"
    }
    var name by remember(gameName) { mutableStateOf(gameName) }
    var rating by remember(initialRating) { mutableIntStateOf(initialRating ?: 0) }
    var ratingSet by remember(initialRating) { mutableStateOf(initialRating != null) }
    var completion by remember(initialCompletion) { mutableIntStateOf(initialCompletion.coerceIn(0, 100)) }
    var platform by remember(initialPlatform) { mutableStateOf(initialPlatform) }
    var platformOpen by remember { mutableStateOf(false) }
    var datePrecision by remember(initialDate) { mutableStateOf(initialPrecision) }
    var precisionMenuOpen by remember { mutableStateOf(false) }
    var year by remember(initialDate) { mutableStateOf(parsedInitialDate?.year?.toString().orEmpty()) }
    var month by remember(initialDate) { mutableIntStateOf(parsedInitialDate?.monthValue ?: 0) }
    var monthMenuOpen by remember { mutableStateOf(false) }
    var day by remember(initialDate) { mutableStateOf(parsedInitialDate?.dayOfMonth?.toString().orEmpty()) }
    var notes by remember(initialNotes) { mutableStateOf(initialNotes) }
    var dateError by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, color = MainText, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (allowTitleEdit) {
                    GameTextField(name, { name = it }, "Game title")
                } else {
                    Text(gameName, color = Accent, fontWeight = FontWeight.SemiBold)
                }

                Column {
                    Text("My Rating: ${if (ratingSet) "$rating / 100" else if (initialRating == null) "0 / 100" else "Not rated"}", color = MainText, style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = rating.toFloat(),
                        onValueChange = { rating = it.toInt(); ratingSet = true },
                        valueRange = 0f..100f,
                        steps = 99,
                        colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent, inactiveTrackColor = HoverSurface)
                    )
                }

                Column {
                    Text("Completion: $completion%", color = MainText, style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = completion.toFloat(),
                        onValueChange = { completion = it.toInt() },
                        valueRange = 0f..100f,
                        steps = 99,
                        colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent, inactiveTrackColor = HoverSurface)
                    )
                }

                Column {
                    Text("Platform", color = MainText, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 5.dp))
                    Box {
                        OutlinedButton(onClick = { platformOpen = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(7.dp)) {
                            Text(platform.ifBlank { "Select platform" }, color = if (platform.isBlank()) MutedText else MainText, modifier = Modifier.weight(1f))
                            Icon(Icons.Default.ArrowDropDown, null, tint = MutedText)
                        }
                        val platformOptions = listOf("", "PC", "PC (Emulator)", "PS5", "Xbox", "Nintendo", "Other") +
                            listOf(platform).filter { it.isNotBlank() && it !in listOf("PC", "PC (Emulator)", "PS5", "Xbox", "Nintendo", "Other") }
                        DropdownMenu(expanded = platformOpen, onDismissRequest = { platformOpen = false }) {
                            platformOptions.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.ifBlank { "Select platform" }) },
                                    onClick = { platform = option; platformOpen = false }
                                )
                            }
                        }
                    }
                }

                Column {
                    Text("Date Completed", color = MainText, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 5.dp))
                    Box {
                        OutlinedButton(onClick = { dateError = ""; precisionMenuOpen = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(7.dp)) {
                            Text(datePrecisionLabel(datePrecision), color = MainText, modifier = Modifier.weight(1f))
                            Icon(Icons.Default.ArrowDropDown, null, tint = MutedText)
                        }
                        DropdownMenu(expanded = precisionMenuOpen, onDismissRequest = { precisionMenuOpen = false }) {
                            listOf("" to "I don't remember", "year" to "Year only", "month" to "Month and year", "day" to "Exact date").forEach { (value, label) ->
                                DropdownMenuItem(text = { Text(label) }, onClick = {
                                    datePrecision = value
                                    precisionMenuOpen = false
                                    year = ""
                                    month = 0
                                    day = ""
                                    dateError = ""
                                })
                            }
                        }
                    }
                    if (datePrecision == "year" || datePrecision == "month" || datePrecision == "day") {
                        Spacer(Modifier.height(8.dp))
                        GameTextField(year, { year = it.filter(Char::isDigit).take(4) }, "Year (e.g. 2022)", keyboardType = KeyboardType.Number)
                    }
                    if (datePrecision == "month" || datePrecision == "day") {
                        Spacer(Modifier.height(8.dp))
                        Box {
                            OutlinedButton(onClick = { monthMenuOpen = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(7.dp)) {
                                Text(if (month > 0) monthName(month) else "Select month", color = if (month > 0) MainText else MutedText, modifier = Modifier.weight(1f))
                                Icon(Icons.Default.ArrowDropDown, null, tint = MutedText)
                            }
                            DropdownMenu(expanded = monthMenuOpen, onDismissRequest = { monthMenuOpen = false }) {
                                (1..12).forEach { monthNumber ->
                                    DropdownMenuItem(text = { Text(monthName(monthNumber)) }, onClick = { month = monthNumber; monthMenuOpen = false })
                                }
                            }
                        }
                    }
                    if (datePrecision == "day") {
                        Spacer(Modifier.height(8.dp))
                        GameTextField(day, { day = it.filter(Char::isDigit).take(2) }, "Day (1-31)", keyboardType = KeyboardType.Number)
                    }
                    if (dateError.isNotBlank()) Text(dateError, color = Color(0xFFDF5962), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 5.dp))
                }

                GameTextField(notes, { notes = it }, "Personal Notes", singleLine = false)
                Text("All fields are optional.", color = MutedText, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val completedDate = try {
                    if (datePrecision.isBlank()) "" else {
                        val parsedYear = year.toIntOrNull()
                        require(parsedYear != null && parsedYear in 1950..2100)
                        val parsedMonth = if (datePrecision == "year") 1 else month
                        val parsedDay = if (datePrecision == "day") day.toIntOrNull() ?: 0 else 1
                        LocalDate.of(parsedYear, parsedMonth, parsedDay).format(DateTimeFormatter.ISO_LOCAL_DATE)
                    }
                } catch (_: DateTimeException) {
                    null
                } catch (_: IllegalArgumentException) {
                    null
                }
                if (completedDate == null) {
                    dateError = "Enter a valid date between 1950 and 2100."
                } else if (allowTitleEdit && name.isBlank()) {
                    dateError = "Enter a game title."
                } else {
                    onSave(name.trim().ifBlank { gameName }, rating.takeIf { ratingSet }, completion, platform, completedDate, notes.trim())
                }
            }) { Text(submitLabel, color = Accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = MutedText) } },
        containerColor = CardSurface
    )
}

@Composable
private fun GameTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 2,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(7.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = PageBackground,
            unfocusedContainerColor = PageBackground,
            focusedBorderColor = Accent,
            unfocusedBorderColor = Border,
            focusedTextColor = MainText,
            unfocusedTextColor = MainText,
            focusedLabelColor = Accent,
            unfocusedLabelColor = MutedText,
            cursorColor = Accent
        )
    )
}

private fun datePrecisionLabel(precision: String): String = when (precision) {
    "year" -> "Year only"
    "month" -> "Month and year"
    "day" -> "Exact date"
    else -> "I don't remember"
}

private fun monthName(month: Int): String = LocalDate.of(2000, month.coerceIn(1, 12), 1).month.getDisplayName(TextStyle.FULL, Locale.getDefault())

private val previewGames = listOf(
    GameEntity(
        id = 1,
        rawgId = 3498,
        name = "Grand Theft Auto V",
        posterUrl = null,
        released = "2013-09-17",
        metacritic = 92,
        description = "An open-world action adventure.",
        genres = "Action, Adventure",
        developers = "Rockstar North",
        publishers = "Rockstar Games",
        rating = 88,
        completionPercentage = 72,
        platform = "PC",
        dateCompleted = "2025-04-12",
        notes = "One more side mission."
    ),
    GameEntity(
        id = 2,
        rawgId = 3328,
        name = "The Witcher 3: Wild Hunt",
        posterUrl = null,
        released = "2015-05-18",
        metacritic = 93,
        description = "A story-driven open-world RPG.",
        genres = "RPG",
        developers = "CD PROJEKT RED",
        publishers = "CD PROJEKT RED",
        rating = 96,
        completionPercentage = 100,
        platform = "PS5",
        dateCompleted = "2024-01-01"
    ),
    GameEntity(
        id = 3,
        rawgId = -3,
        name = "Hollow Knight",
        posterUrl = null,
        released = "2017-02-24",
        metacritic = 87,
        description = null,
        genres = "Platformer",
        rating = 84,
        completionPercentage = 38,
        platform = "Nintendo"
    )
)

@Composable
private fun PreviewShell(tab: Int, content: @Composable () -> Unit) {
    GameVaultTheme {
        Scaffold(
            containerColor = PageBackground,
            bottomBar = {
                NavigationBar(containerColor = activePalette.header) {
                    NavigationBarItem(selected = tab == 0, onClick = {}, icon = { Icon(Icons.Default.Home, null) }, label = { Text("Home") })
                    NavigationBarItem(selected = tab == 1, onClick = {}, icon = { Icon(Icons.Default.Explore, null) }, label = { Text("Discover") })
                    NavigationBarItem(selected = tab == 2, onClick = {}, icon = { Icon(Icons.Default.SportsEsports, null) }, label = { Text("My Games") })
                }
            },
            floatingActionButton = {
                if (tab == 2) FloatingActionButton(onClick = {}, containerColor = Accent, contentColor = Color(0xFF111114)) {
                    Icon(Icons.Default.Add, "Add game")
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                AppHeader(tab)
                Box(Modifier.weight(1f)) { content() }
            }
        }
    }
}

@Preview(name = "Home · phone", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun HomePhonePreview() {
    PreviewShell(tab = 0) {
        DashboardScreen(previewGames, onViewAll = {}, onDiscover = {}, onOpenGame = {})
    }
}

@Preview(name = "Discover · phone", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun DiscoverPhonePreview() {
    val trending = listOf(
        RawgGame(3498, "Grand Theft Auto V", null, "2013-09-17", 92, 4.5, null, "Action, Adventure", "Rockstar North", "Rockstar Games"),
        RawgGame(3328, "The Witcher 3: Wild Hunt", null, "2015-05-18", 93, 4.7, null, "RPG", "CD PROJEKT RED", "CD PROJEKT RED")
    )
    PreviewShell(tab = 1) {
        DiscoverScreen(query = "", onQueryChange = {}, onSearch = {}, results = trending, busy = false, games = previewGames, onRefresh = {}, onAdd = {})
    }
}

@Preview(name = "My Games · phone", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun LibraryPhonePreview() {
    PreviewShell(tab = 2) {
        LibraryScreen(previewGames, search = "", onSearchChange = {}, sort = "recent", onSortChange = {}, sortAscending = false, onSortDirectionChange = {}, onOpenGame = {}, onDeleteGame = {})
    }
}

@Preview(name = "Add game form · phone", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun AddGameFormPreview() {
    GameVaultTheme {
        GameFormDialog(
            title = "Add Grand Theft Auto V to MyGames",
            gameName = "Grand Theft Auto V",
            allowTitleEdit = false,
            initialCompletion = 100,
            submitLabel = "Add to MyGames",
            onDismiss = {},
            onSave = { _, _, _, _, _, _ -> }
        )
    }
}
