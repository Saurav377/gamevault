package com.gamevault.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

private val PageBackground = Color(0xFF101014)
private val CardSurface = Color(0xFF19191F)
private val HoverSurface = Color(0xFF24242C)
private val MainText = Color(0xFFF5F5F5)
private val MutedText = Color(0xFF9999A5)
private val Accent = Color(0xFF51ACD6)
private val Border = Color(0xFF292930)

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
    var librarySort by remember { mutableStateOf("recent") }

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

    MaterialTheme(colorScheme = darkColorScheme(
        background = PageBackground,
        surface = CardSurface,
        surfaceVariant = HoverSurface,
        primary = Accent,
        onPrimary = Color(0xFF111114),
        onBackground = MainText,
        onSurface = MainText,
        secondary = MutedText,
        outline = Border
    )) {
        Scaffold(
            containerColor = PageBackground,
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF151519)) {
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
                        selected = tab == 2,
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
                AppHeader(tab)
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
                    else -> LibraryScreen(
                        games = games,
                        search = librarySearch,
                        onSearchChange = { librarySearch = it },
                        sort = librarySort,
                        onSortChange = { librarySort = it },
                        onOpenGame = { viewing = it },
                        onDeleteGame = { game -> scope.launch { app.database.gameDao().delete(game.id) } }
                    )
                }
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

@Composable
private fun AppHeader(tab: Int) {
    val title = when (tab) {
        0 -> "Home"
        1 -> "Discover Games"
        else -> "My Games"
    }
    Column(
        Modifier.fillMaxWidth()
            .background(Color(0xFF151519))
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Text("MYGAMELIST", color = Accent, fontSize = 14.sp, letterSpacing = 2.sp, fontWeight = FontWeight.ExtraBold)
        Text(title, color = MainText, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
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
            game.metacritic?.let { ScoreBadge("Metacritic", it, Modifier.padding(top = 8.dp)) }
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
    onOpenGame: (GameEntity) -> Unit,
    onDeleteGame: (GameEntity) -> Unit
) {
    var sortMenuOpen by remember { mutableStateOf(false) }
    val filtered = games.filter { it.name.contains(search, ignoreCase = true) }.let { list ->
        when (sort) {
            "name" -> list.sortedBy { it.name.lowercase() }
            "rating" -> list.sortedByDescending { it.rating ?: -1 }
            "release" -> list.sortedByDescending { it.released.orEmpty() }
            else -> list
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
            Box {
                TextButton(onClick = { sortMenuOpen = true }) {
                    Text("Sort: ${when (sort) { "name" -> "Name"; "rating" -> "Rating"; "release" -> "Release"; else -> "Recent" }}", color = Accent)
                    Icon(Icons.Default.ArrowDropDown, null, tint = Accent)
                }
                DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                    listOf("recent" to "Recently Added", "name" to "Name (A-Z)", "rating" to "Highest Rated", "release" to "Newest Releases").forEach { (key, label) ->
                        DropdownMenuItem(text = { Text(label) }, onClick = { onSortChange(key); sortMenuOpen = false })
                    }
                }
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
                    LibraryGameCard(game, onClick = { onOpenGame(game) }, onDelete = { onDeleteGame(game) })
                }
            }
        }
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
            Text(game.name, color = MainText, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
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
        ScoreBadge("You rated", game.rating, Modifier.weight(1f))
        ScoreBadge("Metacritic", game.metacritic, Modifier.weight(1f))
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
                    "Metacritic" to (game.metacritic?.toString() ?: "N/A")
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
                TextButton(onClick = onRemove) { Text("Remove", color = Color(0xFFDF5962)) }
                TextButton(onClick = onDismiss) { Text("Close", color = MutedText) }
            }
        },
        containerColor = Color(0xFF18181F),
        titleContentColor = MainText,
        textContentColor = MainText
    )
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
    var name by remember { mutableStateOf("") }
    var rating by remember { mutableStateOf("") }
    var progress by remember { mutableStateOf("0") }
    var platform by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to My Games") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FormField(name, { name = it }, "Game title")
                FormField(rating, { rating = it.filter(Char::isDigit).take(3) }, "My rating (0-100)")
                FormField(progress, { progress = it.filter(Char::isDigit).take(3) }, "Completion (0-100%)")
                FormField(platform, { platform = it }, "Platform")
                FormField(date, { date = it }, "Date completed (YYYY-MM-DD)")
                FormField(notes, { notes = it }, "Personal notes", singleLine = false)
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                onSave(name.trim(), rating.toIntOrNull()?.coerceIn(0, 100), progress.toIntOrNull()?.coerceIn(0, 100) ?: 0, platform.trim(), date.trim(), notes.trim())
            }) { Text("Add Game", color = Accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = MutedText) } },
        containerColor = Color(0xFF18181F)
    )
}

@Composable
private fun AddGameDialog(game: RawgGame, onDismiss: () -> Unit, onSave: (Int?, Int, String, String, String) -> Unit) {
    var rating by remember { mutableStateOf("") }
    var progress by remember { mutableStateOf("0") }
    var platform by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to My Games") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(game.name, color = Accent, fontWeight = FontWeight.SemiBold)
                FormField(rating, { rating = it.filter(Char::isDigit).take(3) }, "My rating (0-100)")
                FormField(progress, { progress = it.filter(Char::isDigit).take(3) }, "Completion (0-100%)")
                FormField(platform, { platform = it }, "Platform")
                FormField(date, { date = it }, "Date completed (YYYY-MM-DD)")
                FormField(notes, { notes = it }, "Personal notes", singleLine = false)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(rating.toIntOrNull()?.coerceIn(0, 100), progress.toIntOrNull()?.coerceIn(0, 100) ?: 0, platform.trim(), date.trim(), notes.trim()) }) {
                Text("Add Game", color = Accent)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = MutedText) } },
        containerColor = Color(0xFF18181F)
    )
}

@Composable
private fun EditGameDialog(game: GameEntity, onDismiss: () -> Unit, onSave: (GameEntity) -> Unit) {
    var rating by remember { mutableStateOf(game.rating?.toString() ?: "") }
    var progress by remember { mutableStateOf(game.completionPercentage.toString()) }
    var platform by remember { mutableStateOf(game.platform) }
    var date by remember { mutableStateOf(game.dateCompleted) }
    var notes by remember { mutableStateOf(game.notes) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Game") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(game.name, color = Accent, fontWeight = FontWeight.SemiBold)
                FormField(rating, { rating = it.filter(Char::isDigit).take(3) }, "My rating (0-100)")
                FormField(progress, { progress = it.filter(Char::isDigit).take(3) }, "Completion (0-100%)")
                FormField(platform, { platform = it }, "Platform")
                FormField(date, { date = it }, "Date completed (YYYY-MM-DD)")
                FormField(notes, { notes = it }, "Personal notes", singleLine = false)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(game.copy(rating = rating.toIntOrNull()?.coerceIn(0, 100), completionPercentage = progress.toIntOrNull()?.coerceIn(0, 100) ?: 0, platform = platform.trim(), dateCompleted = date.trim(), notes = notes.trim()))
            }) { Text("Save Changes", color = Accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = MutedText) } },
        containerColor = Color(0xFF18181F)
    )
}

@Composable
private fun FormField(value: String, onValueChange: (String) -> Unit, label: String, singleLine: Boolean = true) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 2,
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
