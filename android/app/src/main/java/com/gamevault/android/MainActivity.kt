package com.gamevault.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

private val Ink = Color(0xFF10191A)
private val Surface = Color(0xFF192526)
private val Mint = Color(0xFF97F2C4)
private val Muted = Color(0xFF9CB0AC)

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
    var tab by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<RawgGame>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<RawgGame?>(null) }
    var manuallyAdding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<GameEntity?>(null) }
    var librarySearch by remember { mutableStateOf("") }
    var librarySort by remember { mutableStateOf("recent") }

    LaunchedEffect(Unit) {
        if (BuildConfig.RAWG_API_KEY.isNotBlank()) {
            busy = true
            runCatching { app.rawg.trending() }.onSuccess { results = it }.onFailure { message = it.message }.also { busy = false }
        }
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

    MaterialTheme(colorScheme = darkColorScheme(
        background = Ink, surface = Surface, primary = Mint, onPrimary = Ink,
        onBackground = Color(0xFFF0F6F2), onSurface = Color(0xFFF0F6F2), secondary = Muted
    )) {
        Scaffold(containerColor = Ink, floatingActionButton = {
            if (tab == 1) FloatingActionButton(onClick = { manuallyAdding = true }, containerColor = Mint, contentColor = Ink) {
                Icon(Icons.Default.Add, "Add game")
            }
        }, bottomBar = {
            NavigationBar(containerColor = Surface) {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Icon(Icons.Default.Explore, null) }, label = { Text("Discover") })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Icon(Icons.Default.SportsEsports, null) }, label = { Text("My library") })
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("GAMEVAULT", style = MaterialTheme.typography.labelLarge, color = Mint, fontWeight = FontWeight.Bold)
                        Text(if (tab == 0) "Find your next game" else "Your collection", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    }
                    Box(Modifier.size(42.dp).clip(CircleShape).background(Surface), contentAlignment = Alignment.Center) {
                        Icon(if (tab == 0) Icons.Default.Search else Icons.Default.CollectionsBookmark, null, tint = Mint)
                    }
                }
                if (tab == 0) {
                    OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        placeholder = { Text("Search games on RAWG") }, leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { searchGames() }),
                        shape = RoundedCornerShape(16.dp), trailingIcon = {
                            if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            else if (query.isNotBlank()) IconButton(onClick = { searchGames() }) { Icon(Icons.Default.ArrowForward, "Search") }
                        })
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (query.isBlank()) "Popular right now" else "Search results", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        if (query.isBlank()) TextButton(onClick = {
                            if (BuildConfig.RAWG_API_KEY.isBlank()) {
                                message = "To discover games, add RAWG_API_KEY to android/local.properties. Your local library works without a key."
                                return@TextButton
                            }
                            busy = true
                            scope.launch { runCatching { app.rawg.trending() }.onSuccess { results = it }.onFailure { message = it.message }.also { busy = false } }
                        }) { Text("Refresh") }
                    }
                    if (results.isEmpty() && !busy) {
                        EmptyPanel("Discover games", "Search RAWG or tap Refresh to see what’s trending.", Icons.Default.Explore)
                    } else LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(results, key = { it.id }) { game -> DiscoverCard(game, onAdd = { selected = game }, alreadyAdded = games.any { it.rawgId == game.id }) }
                    }
                } else {
                    OutlinedTextField(value = librarySearch, onValueChange = { librarySearch = it }, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        placeholder = { Text("Filter your library") }, leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true, shape = RoundedCornerShape(16.dp))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${games.size} ${if (games.size == 1) "game" else "games"}", color = Muted, modifier = Modifier.weight(1f))
                        Text("Saved on this device", color = Mint, style = MaterialTheme.typography.labelMedium)
                    }
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Sort by", color = Muted, style = MaterialTheme.typography.labelMedium)
                        var sortMenuOpen by remember { mutableStateOf(false) }
                        Box {
                            TextButton(onClick = { sortMenuOpen = true }) {
                                Text(when (librarySort) { "name" -> "Name"; "rating" -> "Rating"; "progress" -> "Progress"; else -> "Recently added" })
                                Icon(Icons.Default.ArrowDropDown, null)
                            }
                            DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                                listOf("recent" to "Recently added", "name" to "Name", "rating" to "Rating", "progress" to "Progress").forEach { (key, label) ->
                                    DropdownMenuItem(text = { Text(label) }, onClick = { librarySort = key; sortMenuOpen = false })
                                }
                            }
                        }
                    }
                    val filtered = games.filter { it.name.contains(librarySearch, ignoreCase = true) }.let { list ->
                        when (librarySort) {
                            "name" -> list.sortedBy { it.name.lowercase() }
                            "rating" -> list.sortedByDescending { it.rating ?: -1 }
                            "progress" -> list.sortedByDescending { it.completionPercentage }
                            else -> list
                        }
                    }
                    if (filtered.isEmpty()) EmptyPanel("Your vault is ready", "Add games from Discover and they’ll be saved here on this device.", Icons.Default.SportsEsports)
                    else LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(filtered, key = { it.id }) { game -> LibraryCard(game, onEdit = { editing = game }, onDelete = { scope.launch { app.database.gameDao().delete(game.id) } }) }
                    }
                }
            }
        }
        if (selected != null) { AddGameDialog(selected!!, onDismiss = { selected = null }, onSave = { rating, progress, platform, date, notes ->
            val rawg = selected!!
            selected = null
            scope.launch {
                busy = true
                runCatching { app.rawg.details(rawg.id) }.onSuccess { detailed ->
                    runCatching { app.database.gameDao().insert(detailed.toEntity().copy(rating = rating, completionPercentage = progress, platform = platform, dateCompleted = date, notes = notes)) }
                        .onSuccess { message = "${detailed.name} added to your library" }.onFailure { message = "This game is already in your library" }
                }.onFailure { message = it.message }
                busy = false
            }
        }) }
        if (manuallyAdding) { ManualAddGameDialog(onDismiss = { manuallyAdding = false }, onSave = { name, rating, progress, platform, date, notes ->
            manuallyAdding = false
            val localId = -((System.currentTimeMillis() % 2_000_000_000L).toInt().coerceAtLeast(1))
            scope.launch {
                app.database.gameDao().insert(GameEntity(rawgId = localId, name = name, posterUrl = null, released = null,
                    metacritic = null, description = null, genres = "", rating = rating, completionPercentage = progress,
                    platform = platform, dateCompleted = date, notes = notes))
            }
        }) }
        if (editing != null) EditGameDialog(editing!!, onDismiss = { editing = null }, onSave = { updated ->
            editing = null
            scope.launch { app.database.gameDao().update(updated) }
        })
        message?.let { text -> AlertDialog(onDismissRequest = { message = null }, title = { Text("GameVault") }, text = { Text(text) }, confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } }) }
    }
}

@Composable
private fun DiscoverCard(game: RawgGame, alreadyAdded: Boolean, onAdd: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Surface).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Poster(game.image, Modifier.size(width = 82.dp, height = 100.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(game.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(game.released?.take(4), game.genres.takeIf(String::isNotBlank)).joinToString(" · "), color = Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp))
            game.metacritic?.let { Text("METASCORE  $it", color = Mint, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp)) }
        }
        FilledTonalIconButton(onClick = onAdd, enabled = !alreadyAdded) { Icon(if (alreadyAdded) Icons.Default.Check else Icons.Default.Add, if (alreadyAdded) "Added" else "Add to library") }
    }
}

@Composable
private fun LibraryCard(game: GameEntity, onEdit: () -> Unit, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Surface).clickable(onClick = onEdit).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Poster(game.posterUrl, Modifier.size(width = 82.dp, height = 100.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(game.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (game.platform.isBlank()) "Platform not set" else game.platform, color = Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 5.dp))
            LinearProgressIndicator(progress = { game.completionPercentage / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(5.dp).clip(CircleShape), color = Mint, trackColor = Color(0xFF344443))
            Text("${game.completionPercentage}% complete${game.rating?.let { "  ·  ★ $it" } ?: ""}", color = Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 5.dp))
        }
        IconButton(onClick = onDelete) { Icon(Icons.Default.DeleteOutline, "Remove", tint = Muted) }
    }
}

@Composable
private fun Poster(url: String?, modifier: Modifier = Modifier) {
    AsyncImage(model = url, contentDescription = null, modifier = modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFF283738)), contentScale = ContentScale.Crop)
}

@Composable
private fun EmptyPanel(title: String, detail: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 30.dp, vertical = 54.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = Mint, modifier = Modifier.size(38.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp))
        Text(detail, color = Muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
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
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Add a game") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Game title") }, singleLine = true)
            OutlinedTextField(rating, { rating = it.filter(Char::isDigit).take(3) }, label = { Text("Your rating (0-100)") }, singleLine = true)
            OutlinedTextField(progress, { progress = it.filter(Char::isDigit).take(3) }, label = { Text("Completion (0-100%)") }, singleLine = true)
            OutlinedTextField(platform, { platform = it }, label = { Text("Platform") }, singleLine = true)
            OutlinedTextField(date, { date = it }, label = { Text("Date completed (YYYY-MM-DD)") }, singleLine = true)
            OutlinedTextField(notes, { notes = it }, label = { Text("Personal notes") }, minLines = 2)
        }
    }, confirmButton = {
        TextButton(enabled = name.isNotBlank(), onClick = {
            onSave(name.trim(), rating.toIntOrNull()?.coerceIn(0, 100), progress.toIntOrNull()?.coerceIn(0, 100) ?: 0,
                platform.trim(), date.trim(), notes.trim())
        }) { Text("Save on device") }
    }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun AddGameDialog(game: RawgGame, onDismiss: () -> Unit, onSave: (Int?, Int, String, String, String) -> Unit) {
    var rating by remember { mutableStateOf("") }
    var progress by remember { mutableStateOf("0") }
    var platform by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Add to your library") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(game.name, color = Mint, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(rating, { rating = it.filter(Char::isDigit).take(3) }, label = { Text("Your rating (0–100)") }, singleLine = true)
            OutlinedTextField(progress, { progress = it.filter(Char::isDigit).take(3) }, label = { Text("Completion (0–100%)") }, singleLine = true)
            OutlinedTextField(platform, { platform = it }, label = { Text("Platform") }, singleLine = true)
            OutlinedTextField(date, { date = it }, label = { Text("Date completed (YYYY-MM-DD)") }, singleLine = true)
            OutlinedTextField(notes, { notes = it }, label = { Text("Personal notes") }, minLines = 2)
        }
    }, confirmButton = { TextButton(onClick = { onSave(rating.toIntOrNull()?.coerceIn(0, 100), progress.toIntOrNull()?.coerceIn(0, 100) ?: 0, platform.trim(), date.trim(), notes.trim()) }) { Text("Save locally") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun EditGameDialog(game: GameEntity, onDismiss: () -> Unit, onSave: (GameEntity) -> Unit) {
    var rating by remember { mutableStateOf(game.rating?.toString() ?: "") }
    var progress by remember { mutableStateOf(game.completionPercentage.toString()) }
    var platform by remember { mutableStateOf(game.platform) }
    var date by remember { mutableStateOf(game.dateCompleted) }
    var notes by remember { mutableStateOf(game.notes) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Update game") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(game.name, color = Mint, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(rating, { rating = it.filter(Char::isDigit).take(3) }, label = { Text("Your rating (0–100)") }, singleLine = true)
            OutlinedTextField(progress, { progress = it.filter(Char::isDigit).take(3) }, label = { Text("Completion (0–100%)") }, singleLine = true)
            OutlinedTextField(platform, { platform = it }, label = { Text("Platform") }, singleLine = true)
            OutlinedTextField(date, { date = it }, label = { Text("Date completed (YYYY-MM-DD)") }, singleLine = true)
            OutlinedTextField(notes, { notes = it }, label = { Text("Personal notes") }, minLines = 2)
        }
    }, confirmButton = { TextButton(onClick = { onSave(game.copy(rating = rating.toIntOrNull()?.coerceIn(0, 100), completionPercentage = progress.toIntOrNull()?.coerceIn(0, 100) ?: 0, platform = platform.trim(), dateCompleted = date.trim(), notes = notes.trim())) }) { Text("Save") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
