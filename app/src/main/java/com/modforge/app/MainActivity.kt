package com.modforge.app

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.text.Html
import android.os.Bundle
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private val Night = Color(0xFF0B0D14)
private val Panel = Color(0xFF171A27)
private val Violet = Color(0xFF9B78FF)
private val Subtle = Color(0xFF9CA3B8)

data class Project(val id: String, val title: String, val author: String, val description: String, val downloads: Long, val iconUrl: String = "", val source: String = "Modrinth", val fullDescription: String = "", val gallery: List<String> = emptyList())
data class ProjectVersion(val title: String, val number: String, val gameVersions: String, val loaders: String, val fileName: String, val url: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ModForge(this) }
    }
}

@Composable
private fun ModForge(context: Context) {
    var tab by remember { mutableStateOf("Discover") }
    var query by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("mod") }
    var gameVersion by remember { mutableStateOf("All versions") }
    var loader by remember { mutableStateOf("Any loader") }
    var source by remember { mutableStateOf("Modrinth") }
    var apiKey by remember { mutableStateOf(context.getSharedPreferences("modforge", Context.MODE_PRIVATE).getString("curseforge_key", "") ?: "") }
    var sort by remember { mutableStateOf("relevance") }
    var projects by remember { mutableStateOf<List<Project>>(emptyList()) }
    var page by remember { mutableIntStateOf(0) }
    var pageSize by remember { mutableIntStateOf(30) }
    var hasMore by remember { mutableStateOf(false) }
    var pendingDownload by remember { mutableStateOf<Project?>(null) }
    var chooseDownloadVersion by remember { mutableStateOf("All versions") }
    var chooseDownloadLoader by remember { mutableStateOf("Any loader") }
    var availableGameVersions by remember { mutableStateOf<List<String>>(emptyList()) }
    var selected by remember { mutableStateOf<Project?>(null) }
    var versions by remember { mutableStateOf<List<ProjectVersion>>(emptyList()) }
    var projectVersionCatalog by remember { mutableStateOf<List<ProjectVersion>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var versionLoading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun loadProjects() {
        loading = true
        error = null
        try {
            val result = if (source == "Modrinth") Modrinth.search(query, kind, sort, gameVersion, loader, page, pageSize)
            else CurseForge.search(query, kind, sort, gameVersion, loader, apiKey, page, pageSize)
            projects = result
            hasMore = result.size == pageSize
        } catch (e: Exception) { error = e.message ?: "Something went wrong" }
        loading = false
    }

    var versionsError by remember { mutableStateOf<String?>(null) }
    var downloadRows by remember { mutableStateOf<List<DownloadEntry>>(emptyList()) }
    var downloadRefresh by remember { mutableIntStateOf(0) }

    LaunchedEffect(source, apiKey) {
        availableGameVersions = emptyList()
        versionsError = null
        try {
            val fetched = if (source == "Modrinth") Modrinth.gameVersions() else if (apiKey.isNotBlank()) CurseForge.gameVersions(apiKey) else emptyList()
            availableGameVersions = fetched.distinct()
            if (fetched.isEmpty()) versionsError = if (source == "CurseForge" && apiKey.isBlank()) "Add your CurseForge API key in Settings to load its Minecraft versions." else "Could not load Minecraft versions. Check your connection and retry."
        } catch (e: Exception) { versionsError = e.message ?: "Could not load Minecraft versions." }
    }

    LaunchedEffect(tab, downloadRefresh) {
        if (tab == "Downloads") {
            while (true) {
                downloadRows = withContext(Dispatchers.IO) { readModForgeDownloads(context) }
                delay(1000)
            }
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Violet, background = Night, surface = Panel,
        onBackground = Color.White, onSurface = Color.White
    )) {
        Scaffold(
            containerColor = Night,
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF111522), tonalElevation = 0.dp) {
                    listOf("Discover", "Downloads", "Library", "Settings").forEach { item ->
                        val icon = when (item) {
                            "Discover" -> Icons.Default.Explore
                            "Downloads" -> Icons.Default.Download
                            "Library" -> Icons.Default.Bookmarks
                            else -> Icons.Default.Settings
                        }
                        NavigationBarItem(
                            selected = tab == item,
                            onClick = { tab = item; selected = null },
                            icon = { Icon(icon, contentDescription = item) },
                            label = { Text(item) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color.White, selectedTextColor = Violet,
                                indicatorColor = Violet.copy(alpha = .22f),
                                unselectedIconColor = Subtle, unselectedTextColor = Subtle
                            )
                        )
                    }
                }
            }
        ) { padding ->
            when (tab) {
                "Discover" -> {
                    LaunchedEffect(kind, sort, gameVersion, loader, source, page, pageSize) { loadProjects() }
                    if (selected == null) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().padding(padding),
                            contentPadding = PaddingValues(bottom = 26.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item { Header() }
                            item {
                                Column(Modifier.padding(horizontal = 18.dp)) {
                                    Spacer(Modifier.height(5.dp))
                                    Card(
                                        shape = RoundedCornerShape(24.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Box(Modifier.background(Brush.linearGradient(listOf(Color(0xFF38265F), Color(0xFF17263B), Color(0xFF101522)))).padding(20.dp)) {
                                            Column {
                                                Text("MODS. WORLDS. POSSIBILITIES.", color = Color(0xFFC9B8FF), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                                Spacer(Modifier.height(8.dp))
                                                Text("Find your next\nfavorite.", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, color = Color.White)
                                                Spacer(Modifier.height(6.dp))
                                                Text("A better place to explore Minecraft content.", color = Color(0xFFD0D3E2), style = MaterialTheme.typography.bodyMedium)
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                Column(Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(
                                        value = query, onValueChange = { query = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        placeholder = { Text("Search mods, packs, shaders…") },
                                        leadingIcon = { Icon(Icons.Default.Search, null, tint = Violet) },
                                        singleLine = true, shape = RoundedCornerShape(18.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = Violet, unfocusedBorderColor = Color(0xFF34384A),
                                            focusedContainerColor = Panel, unfocusedContainerColor = Panel
                                        )
                                    )
                                    Text("CONTENT TYPE", color = Subtle, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                        listOf("mod" to "Mods", "modpack" to "Packs", "resourcepack" to "Textures", "shader" to "Shaders").forEach { (value, label) ->
                                            FilterChip(
                                                selected = kind == value, onClick = { kind = value; page = 0 },
                                                label = { Text(label, maxLines = 1) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = Violet.copy(alpha = .28f),
                                                    selectedLabelColor = Color.White
                                                )
                                            )
                                        }
                                    }
                                    Text("SOURCE", color = Subtle, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChip(selected = source == "Modrinth", onClick = { source = "Modrinth"; page = 0 }, label = { Text("Modrinth") })
                                        FilterChip(selected = source == "CurseForge", onClick = { source = "CurseForge"; page = 0 }, label = { Text("CurseForge") })
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(Modifier.weight(1f)) {
                                            FilterDropdown("Minecraft version", gameVersion, listOf("All versions") + availableGameVersions) { gameVersion = it; page = 0 }
                                        }
                                        Box(Modifier.weight(1f)) {
                                            FilterDropdown("Mod loader", loader, listOf("Any loader","Forge","Fabric","NeoForge","Quilt")) { loader = it; page = 0 }
                                        }
                                    }
                                    if (versionsError != null) {
                                        Text(versionsError!!, color = Color(0xFFFFB36B), style = MaterialTheme.typography.labelSmall)
                                        TextButton(onClick = { scope.launch {
                                            versionsError = null
                                            try { availableGameVersions = (if (source == "Modrinth") Modrinth.gameVersions() else CurseForge.gameVersions(apiKey)).distinct(); if (availableGameVersions.isEmpty()) versionsError = "No Minecraft versions were returned." }
                                            catch (e: Exception) { versionsError = e.message ?: "Could not load versions." }
                                        } }) { Text("Retry loading versions") }
                                    }
                                    Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                                        Text("SORT", color = Subtle, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.width(8.dp))
                                        listOf("relevance", "downloads", "newest", "updated").forEach { value ->
                                            if (sort == value) AssistChip(onClick = {}, label = { Text(value.replaceFirstChar { it.uppercase() }) })
                                            else TextButton(onClick = { sort = value; page = 0 }, contentPadding = PaddingValues(horizontal = 5.dp)) {
                                                Text(value.replaceFirstChar { it.uppercase() }, color = Subtle, style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                    Button(
                                        onClick = { page = 0; scope.launch { loadProjects() } },
                                        modifier = Modifier.fillMaxWidth().height(50.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Violet)
                                    ) {
                                        Icon(Icons.Default.Search, null); Spacer(Modifier.width(8.dp)); Text("Explore $source", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            item {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Explore projects", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                                        Text(if (loading) "Finding great content…" else "Page ${page + 1} · ${projects.size} results", color = Subtle, style = MaterialTheme.typography.labelSmall)
                                    }
                                    if (loading) CircularProgressIndicator(Modifier.size(22.dp), color = Violet, strokeWidth = 2.dp)
                                }
                            }
                            if (error != null) item {
                                Text(error ?: "", color = Color(0xFFFF8B8B), modifier = Modifier.padding(horizontal = 18.dp))
                            }
                            if (!loading && projects.isEmpty() && error == null) item {
                                Text("No projects yet. Try another search or filter.", color = Subtle, modifier = Modifier.padding(horizontal = 18.dp))
                            }
                            item {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Results per page", color = Subtle, style = MaterialTheme.typography.labelSmall)
                                    FilterChip(selected = pageSize == 30, onClick = { pageSize = 30; page = 0 }, label = { Text("30") })
                                    FilterChip(selected = pageSize == 50, onClick = { pageSize = 50; page = 0 }, label = { Text("50") })
                                }
                            }
                            items(projects, key = { it.source + it.id }) { project ->
                                Box(Modifier.padding(horizontal = 18.dp)) {
                                    ProjectCard(project, onOpen = {
                                        selected = project
                                        versionLoading = true
                                        scope.launch {
                                            val details = try { if (project.source == "Modrinth") Modrinth.details(project.id) else CurseForge.details(project.id, apiKey) } catch (_: Exception) { project }
                                            selected = details.copy(author = project.author, downloads = project.downloads)
                                            projectVersionCatalog = try { if (project.source == "Modrinth") Modrinth.versions(project.id, "All versions", "Any loader") else CurseForge.versions(project.id, "All versions", "Any loader", apiKey) } catch (e: Exception) { error = e.message; emptyList() }
                                            versions = projectVersionCatalog
                                            gameVersion = "All versions"
                                            loader = "Any loader"
                                            versionLoading = false
                                        }
                                    }, onQuickDownload = {
                                        if (gameVersion == "All versions" && loader == "Any loader") {
                                            pendingDownload = project
                                            chooseDownloadVersion = "All versions"
                                            chooseDownloadLoader = "Any loader"
                                        } else {
                                            scope.launch {
                                                try {
                                                    val files = if (project.source == "Modrinth") Modrinth.versions(project.id, gameVersion, loader)
                                                        else CurseForge.versions(project.id, gameVersion, loader, apiKey)
                                                    val file = files.firstOrNull()
                                                    if (file != null) enqueue(context, file) else error = "No files match your current filters."
                                                } catch (e: Exception) { error = e.message ?: "Download lookup failed" }
                                            }
                                        }
                                    })
                                }
                            }
                            item {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedButton(onClick = { if (page > 0) page-- }, enabled = page > 0) { Text("Previous") }
                                    Text("Page ${page + 1}", color = Subtle)
                                    Button(onClick = { if (hasMore) page++ }, enabled = hasMore && !loading, colors = ButtonDefaults.buttonColors(containerColor = Violet)) { Text("Next page") }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().padding(padding),
                            contentPadding = PaddingValues(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                TextButton(onClick = { selected = null }) {
                                    Icon(Icons.Default.ArrowBack, null); Spacer(Modifier.width(6.dp)); Text("Back to discovery")
                                }
                            }
                            item {
                                Column {
                                    Text(selected!!.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                                    Text("by ${selected!!.author} · ${selected!!.source}", color = Subtle)
                                    Spacer(Modifier.height(10.dp))
                                    if (selected!!.iconUrl.isNotBlank()) AsyncImage(model = selected!!.iconUrl, contentDescription = selected!!.title, modifier = Modifier.size(96.dp).clip(RoundedCornerShape(18.dp)))
                                    Spacer(Modifier.height(10.dp))
                                    Text(selected!!.fullDescription.ifBlank { selected!!.description }, color = Subtle)
                                    if (selected!!.gallery.isNotEmpty()) {
                                        Spacer(Modifier.height(14.dp)); Text("Gallery", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        selected!!.gallery.forEach { imageUrl -> AsyncImage(model = imageUrl, contentDescription = "Project screenshot", modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).heightIn(max = 260.dp)) }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text("Available versions", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Text("Choose a file compatible with your Minecraft setup.", color = Subtle, style = MaterialTheme.typography.bodySmall)
                                    Spacer(Modifier.height(12.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(Modifier.weight(1f)) { FilterDropdown("Minecraft version", gameVersion, listOf("All versions") + projectVersionCatalog.flatMap { it.gameVersions.split(", ") }.filter { it.isNotBlank() }.distinct().sorted()) { gameVersion = it } }
                                        Box(Modifier.weight(1f)) { FilterDropdown("Mod loader", loader, listOf("Any loader") + projectVersionCatalog.flatMap { it.loaders.split(", ") }.filter { it.isNotBlank() && it != "Not specified" }.distinct().sorted()) { loader = it } }
                                    }
                                    Button(onClick = {
                                        val current = selected!!
                                        versionLoading = true
                                        scope.launch {
                                            versions = projectVersionCatalog.filter { version ->
                                                val supportsGame = gameVersion == "All versions" || gameVersion in version.gameVersions.split(", ")
                                                val supportsLoader = loader == "Any loader" || loader in version.loaders.split(", ")
                                                supportsGame && supportsLoader
                                            }
                                            versionLoading = false
                                        }
                                    }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Violet)) {
                                        Text("Apply filters")
                                    }
                                }
                            }
                            if (versionLoading) item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Violet) } }
                            else if (versions.isEmpty()) item { Text("No downloadable versions were found.", color = Subtle) }
                            else items(versions) { version ->
                                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
                                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(version.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${version.number} · ${version.gameVersions}", color = Subtle, style = MaterialTheme.typography.labelSmall)
                                            Text("Loaders: ${version.loaders}", color = Subtle, style = MaterialTheme.typography.labelSmall)
                                            Text(version.fileName, color = Subtle, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Button(onClick = { enqueue(context, version) }, colors = ButtonDefaults.buttonColors(containerColor = Violet)) {
                                            Icon(Icons.Default.Download, null); Spacer(Modifier.width(4.dp)); Text("Get")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                "Downloads" -> {
                    Column(Modifier.fillMaxSize().padding(padding)) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Downloads", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                Text("Files saved by ModForge · updates automatically", color = Subtle, style = MaterialTheme.typography.bodySmall)
                                Text("Pause is not available through Android Download Manager; you can cancel an active download.", color = Subtle, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 18.dp))
                            }
                            IconButton(onClick = { downloadRefresh++ }) { Icon(Icons.Default.Refresh, contentDescription = "Refresh downloads", tint = Violet) }
                        }
                        if (downloadRows.isEmpty()) {
                            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Icon(Icons.Default.Download, null, tint = Violet, modifier = Modifier.size(54.dp))
                                Spacer(Modifier.height(12.dp))
                                Text("No ModForge downloads yet", fontWeight = FontWeight.Bold)
                                Text("Downloaded files will appear here.", color = Subtle)
                                Text("Folder: Downloads/ModForge", color = Subtle, style = MaterialTheme.typography.labelSmall)
                            }
                        } else {
                            LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                items(downloadRows, key = { it.id }) { entry ->
                                    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(14.dp)) {
                                        Column(Modifier.fillMaxWidth().padding(13.dp)) {
                                            Text(entry.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            Spacer(Modifier.height(4.dp))
                                            Text(entry.status, color = if (entry.status == "Failed") Color(0xFFFF8B8B) else Subtle, style = MaterialTheme.typography.labelSmall)
                                            if (entry.total > 0) {
                                                LinearProgressIndicator(progress = { (entry.downloaded.toFloat() / entry.total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), color = Violet)
                                                Text("${formatBytes(entry.downloaded)} / ${formatBytes(entry.total)}", color = Subtle, style = MaterialTheme.typography.labelSmall)
                                            }
                                            Text(entry.path, color = Subtle, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            if (entry.status == "Waiting" || entry.status == "Downloading" || entry.status == "Paused") {
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                                    TextButton(onClick = {
                                                        (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).remove(entry.id)
                                                        downloadRefresh++
                                                    }) { Icon(Icons.Default.Cancel, null); Text("Cancel") }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                "Library" -> InfoPage("Your library", "Your saved projects will appear here in a future update.", Icons.Default.Bookmarks, Modifier.fillMaxSize().padding(padding))
                else -> {
                    LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(20.dp)) {
                        item { Header() }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                                Text("Manage your content sources.", color = Subtle)
                                Text("CURSEFORGE API KEY", color = Subtle, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                OutlinedTextField(
                                    value = apiKey, onValueChange = {
                                        apiKey = it
                                        context.getSharedPreferences("modforge", Context.MODE_PRIVATE).edit().putString("curseforge_key", it).apply()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    placeholder = { Text("Paste API key") },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Violet, unfocusedBorderColor = Color(0xFF34384A))
                                )
                                Text("Your key is stored locally on this device.", color = Subtle, style = MaterialTheme.typography.bodySmall)
                                Text("ModForge 0.2.0 · Dark theme · Download only", color = Subtle, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
        if (pendingDownload != null) {
            AlertDialog(
                onDismissRequest = { pendingDownload = null },
                title = { Text("Choose download filters") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Choose the Minecraft version and mod loader for this download.")
                        FilterDropdown("Minecraft version", chooseDownloadVersion, listOf("All versions") + availableGameVersions) { chooseDownloadVersion = it }
                        FilterDropdown("Mod loader", chooseDownloadLoader, listOf("Any loader", "Forge", "Fabric", "NeoForge", "Quilt")) { chooseDownloadLoader = it }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val project = pendingDownload ?: return@TextButton
                        pendingDownload = null
                        scope.launch {
                            versionLoading = true
                            try {
                                val files = if (project.source == "Modrinth") Modrinth.versions(project.id, chooseDownloadVersion, chooseDownloadLoader)
                                    else CurseForge.versions(project.id, chooseDownloadVersion, chooseDownloadLoader, apiKey)
                                val file = files.firstOrNull()
                                if (file != null) enqueue(context, file) else error = "No files match those filters."
                            } catch (e: Exception) { error = e.message ?: "Download lookup failed" }
                            versionLoading = false
                        }
                    }) { Text("Find and download") }
                },
                dismissButton = { TextButton(onClick = { pendingDownload = null }) { Text("Cancel") } }
            )
        }
    }
}

@Composable
private fun FilterDropdown(label: String, value: String, options: List<String>, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, shape = RoundedCornerShape(12.dp)) {
            Column { Text(label, style = MaterialTheme.typography.labelSmall, color = Subtle); Text(value, style = MaterialTheme.typography.labelMedium) }
            Icon(Icons.Default.ArrowDropDown, null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option -> DropdownMenuItem(text = { Text(option) }, onClick = { onSelect(option); expanded = false }) }
        }
    }
}

@Composable
private fun Header() {
    Row(
        Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(Color(0xFF292044), Color(0xFF111522))))
            .padding(horizontal=20.dp, vertical=17.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(43.dp).background(Violet, RoundedCornerShape(13.dp)), contentAlignment=Alignment.Center) {
            Icon(Icons.Default.Extension, null, tint=Color.White)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text("MODFORGE", fontWeight=FontWeight.Black, style=MaterialTheme.typography.titleLarge)
            Text("MINECRAFT CONTENT HUB", color=Subtle, style=MaterialTheme.typography.labelSmall)
        }
        Spacer(Modifier.weight(1f))
        Icon(Icons.Default.AutoAwesome, null, tint=Violet)
    }
}

@Composable
private fun ProjectCard(project: Project, onOpen: () -> Unit, onQuickDownload: () -> Unit) {
    Card(
        modifier=Modifier.fillMaxWidth(),
        shape=RoundedCornerShape(18.dp),
        colors=CardDefaults.cardColors(containerColor=Panel)
    ) {
        Column(Modifier.padding(15.dp)) {
            Column(Modifier.fillMaxWidth().clickable(onClick=onOpen)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                if (project.iconUrl.isNotBlank()) {
                    AsyncImage(model = project.iconUrl, contentDescription = project.title,
                        modifier = Modifier.size(58.dp).clip(RoundedCornerShape(13.dp)))
                } else {
                    Box(Modifier.size(58.dp).background(Color(0xFF29243B), RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Extension, null, tint = Violet)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(project.title, fontWeight=FontWeight.Bold, maxLines=1, overflow=TextOverflow.Ellipsis)
                    Text("by ${project.author}", color=Subtle, style=MaterialTheme.typography.labelSmall)
                }
                Icon(Icons.Default.ChevronRight, null, tint=Subtle)
            }
            Spacer(Modifier.height(9.dp))
            Text(project.description, color=Subtle, maxLines=2, overflow=TextOverflow.Ellipsis, style=MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(9.dp))
            Row(verticalAlignment=Alignment.CenterVertically) {
                Icon(Icons.Default.Download, null, tint=Violet, modifier=Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text("${project.downloads} downloads", color=Subtle, style=MaterialTheme.typography.labelSmall)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onQuickDownload) { Icon(Icons.Default.Download, null); Text("Download") }
            }
        }
    }
}

@Composable
private fun ProjectDetails(project: Project, versions: List<ProjectVersion>, loading: Boolean, onDownload: (ProjectVersion) -> Unit) {
    Column(Modifier.fillMaxSize().padding(18.dp)) {
        Text(project.title, style=MaterialTheme.typography.headlineSmall, fontWeight=FontWeight.Bold)
        Text("by ${project.author}", color=Subtle)
        Spacer(Modifier.height(12.dp))
        Text(project.description, color=Subtle)
        Spacer(Modifier.height(18.dp))
        Text("Available versions", style=MaterialTheme.typography.titleMedium, fontWeight=FontWeight.Bold)
        Text("Review Minecraft versions and loaders on the project page before downloading.",
            color=Subtle, style=MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(10.dp))
        if (loading) CircularProgressIndicator(color=Violet)
        else if (versions.isEmpty()) Text("No downloadable versions were found.", color=Subtle)
        else LazyColumn(verticalArrangement=Arrangement.spacedBy(9.dp)) {
            items(versions) { version ->
                Card(colors=CardDefaults.cardColors(containerColor=Panel), shape=RoundedCornerShape(14.dp)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(version.title, fontWeight=FontWeight.SemiBold, maxLines=1, overflow=TextOverflow.Ellipsis)
                            Text("${version.number} · ${version.gameVersions}", color=Subtle, style=MaterialTheme.typography.labelSmall)
                            Text("Loaders: ${version.loaders}", color=Subtle, style=MaterialTheme.typography.labelSmall)
                            Text(version.fileName, color=Subtle, style=MaterialTheme.typography.labelSmall)
                        }
                        Button(onClick={ onDownload(version) }, colors=ButtonDefaults.buttonColors(containerColor=Violet)) {
                            Icon(Icons.Default.Download, null); Spacer(Modifier.width(4.dp)); Text("Get")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoPage(title: String, body: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier.fillMaxSize()) {
    Column(modifier.padding(26.dp), horizontalAlignment=Alignment.CenterHorizontally, verticalArrangement=Arrangement.Center) {
        Icon(icon, null, tint=Violet, modifier=Modifier.size(56.dp))
        Spacer(Modifier.height(14.dp))
        Text(title, style=MaterialTheme.typography.headlineSmall, fontWeight=FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(body, color=Subtle)
    }
}

private object Modrinth {
    suspend fun gameVersions(): List<String> = withContext(Dispatchers.IO) { val a = JSONArray(request("https://api.modrinth.com/v2/tag/game_version")); (0 until a.length()).map { a.getJSONObject(it) }.filter { it.optString("version_type") == "release" }.map { it.optString("version") } }
    suspend fun details(id: String): Project = withContext(Dispatchers.IO) { val o = JSONObject(request("https://api.modrinth.com/v2/project/$id")); val gallery = o.optJSONArray("gallery") ?: JSONArray(); Project(id, o.optString("title"), o.optString("team"), o.optString("description"), o.optLong("downloads"), o.optString("icon_url"), "Modrinth", Html.fromHtml(o.optString("body"), Html.FROM_HTML_MODE_COMPACT).toString(), (0 until gallery.length()).mapNotNull { gallery.optJSONObject(it)?.optString("url")?.takeIf { u -> u.isNotBlank() } }) }
    suspend fun search(query: String, type: String, sort: String, gameVersion: String, loader: String, page: Int, pageSize: Int): List<Project> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query, "UTF-8")
        val groups = JSONArray().apply {
            put(JSONArray().put("project_type:" + type))
            if (gameVersion != "All versions") put(JSONArray().put("versions:" + gameVersion))
            if (loader != "Any loader") put(JSONArray().put("categories:" + loader.lowercase()))
        }
        val facets = URLEncoder.encode(groups.toString(), "UTF-8")
        val json = request("https://api.modrinth.com/v2/search?query=$q&facets=$facets&index=$sort&offset=${page * pageSize}&limit=$pageSize")
        val hits = JSONObject(json).getJSONArray("hits")
        (0 until hits.length()).map { i ->
            val o = hits.getJSONObject(i)
            Project(o.getString("project_id"), o.optString("title"), o.optString("author"),
                o.optString("description"), o.optLong("downloads"), o.optString("icon_url"), "Modrinth")
        }
    }

    suspend fun versions(projectId: String, gameVersion: String, loader: String): List<ProjectVersion> = withContext(Dispatchers.IO) {
        val params = ""
        val array = JSONArray(request("https://api.modrinth.com/v2/project/$projectId/version$params"))
        buildList {
            for (i in 0 until array.length()) {
                val v = array.getJSONObject(i)
                val fs = v.getJSONArray("files")
                if (fs.length() > 0) {
                    val f = fs.getJSONObject(0)
                    val games = v.optJSONArray("game_versions") ?: JSONArray()
                    val gameList = (0 until games.length()).map { games.optString(it) }
                    val supportedLoaders = v.optJSONArray("loaders") ?: JSONArray()
                    val loaderList = (0 until supportedLoaders.length()).map { supportedLoaders.optString(it).replaceFirstChar { c -> c.uppercase() } }
                    if ((gameVersion == "All versions" || gameVersion in gameList) && (loader == "Any loader" || loader.lowercase() in (0 until supportedLoaders.length()).map { supportedLoaders.optString(it).lowercase() })) {
                        add(ProjectVersion(v.optString("name", v.optString("version_number")),
                            v.optString("version_number"), gameList.joinToString(", "), loaderList.joinToString(", ").ifBlank { "Not specified" }, f.optString("filename"), f.optString("url")))
                    }
                }
            }
        }
    }

    private fun request(address: String): String {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 15000
        connection.readTimeout = 20000
        connection.setRequestProperty("User-Agent", "MustafaMe10/ModForge/0.1.0")
        return try {
            if (connection.responseCode !in 200..299) throw IllegalStateException("Modrinth returned HTTP ${connection.responseCode}")
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally { connection.disconnect() }
    }
}


private object CurseForge {
    private fun classId(type: String) = when (type) { "modpack" -> 4471; "resourcepack" -> 12; "shader" -> 6552; else -> 6 }
    private fun loaderId(loader: String) = when (loader) { "Forge" -> 1; "Fabric" -> 4; "Quilt" -> 5; "NeoForge" -> 6; else -> 0 }

    suspend fun gameVersions(key: String): List<String> = withContext(Dispatchers.IO) {
        fun fetchArray(address: String): JSONArray {
            val connection = URL(address).openConnection() as HttpURLConnection
            connection.setRequestProperty("x-api-key", key)
            connection.setRequestProperty("Accept", "application/json")
            return try {
                val code = connection.responseCode
                if (code !in 200..299) throw IllegalStateException("CurseForge versions error: HTTP $code")
                JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).optJSONArray("data") ?: JSONArray()
            } finally { connection.disconnect() }
        }
        val types = fetchArray("https://api.curseforge.com/v1/games/432/version-types")
        val releaseTypeIds = (0 until types.length()).mapNotNull { i ->
            val type = types.getJSONObject(i)
            if (type.optString("name").contains("release", ignoreCase = true)) type.optInt("id") else null
        }.toSet()
        val versions = fetchArray("https://api.curseforge.com/v1/minecraft/version")
        (0 until versions.length()).mapNotNull { i ->
            val version = versions.getJSONObject(i)
            val value = version.optString("versionString")
            if (value.isNotBlank() && version.optBoolean("approved", true) &&
                (releaseTypeIds.isEmpty() || version.optInt("gameVersionTypeId") in releaseTypeIds)) value else null
        }.distinct()
    }
    suspend fun details(id: String, key: String): Project = withContext(Dispatchers.IO) { val c = URL("https://api.curseforge.com/v1/mods/$id").openConnection() as HttpURLConnection; c.setRequestProperty("x-api-key", key); try { val o = JSONObject(c.inputStream.bufferedReader().use { it.readText() }).getJSONObject("data"); val a = o.optJSONArray("screenshots") ?: JSONArray(); val authors = o.optJSONArray("authors") ?: JSONArray(); Project(id, o.optString("name"), if (authors.length()>0) authors.getJSONObject(0).optString("name") else "Unknown", o.optString("summary"), o.optLong("downloadCount"), o.optJSONObject("logo")?.optString("url") ?: "", "CurseForge", Html.fromHtml(o.optString("description"), Html.FROM_HTML_MODE_COMPACT).toString(), (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optString("url")?.takeIf { u -> u.isNotBlank() } }) } finally { c.disconnect() } }
    suspend fun search(query: String, type: String, sort: String, gameVersion: String, loader: String, key: String, page: Int, pageSize: Int): List<Project> = withContext(Dispatchers.IO) {
        require(key.isNotBlank()) { "Add your CurseForge API key in Settings." }
        val params = buildString {
            append("gameId=432&classId=").append(classId(type))
            if (query.isNotBlank()) append("&searchFilter=").append(URLEncoder.encode(query, "UTF-8"))
            if (gameVersion != "All versions") append("&gameVersion=").append(URLEncoder.encode(gameVersion, "UTF-8"))
            if (loader != "Any loader") append("&modLoaderType=").append(loaderId(loader))
            append("&sortField=").append(if (sort == "newest" || sort == "updated") "3" else "6")
            append("&sortOrder=desc&index=").append(page * pageSize).append("&pageSize=").append(pageSize)
        }
        val connection = URL("https://api.curseforge.com/v1/mods/search?$params").openConnection() as HttpURLConnection
        connection.setRequestProperty("x-api-key", key)
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", "MustafaMe10/ModForge/0.2.0")
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("CurseForge API error: HTTP " + code)
            val arr = JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).optJSONArray("data") ?: JSONArray()
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val authors = o.optJSONArray("authors") ?: JSONArray()
                val author = if (authors.length() > 0) authors.getJSONObject(0).optString("name") else "Unknown"
                val icon = o.optJSONObject("logo")?.optString("url") ?: ""
                Project(o.optInt("id").toString(), o.optString("name"), author, o.optString("summary"), o.optLong("downloadCount"), icon, "CurseForge")
            }
        } finally { connection.disconnect() }
    }

    suspend fun versions(id: String, gameVersion: String, loader: String, key: String): List<ProjectVersion> = withContext(Dispatchers.IO) {
        require(key.isNotBlank()) { "Add your CurseForge API key in Settings." }
        val loaderTypes = listOf(1 to "Forge", 4 to "Fabric", 5 to "Quilt", 6 to "NeoForge")
        val requestedLoaders = if (loader == "Any loader") loaderTypes else loaderTypes.filter { it.second == loader }
        val filesById = linkedMapOf<String, Pair<JSONObject, MutableSet<String>>>()
        for ((loaderType, loaderName) in requestedLoaders) {
            val params = buildString {
                if (gameVersion != "All versions") append("?gameVersion=").append(URLEncoder.encode(gameVersion, "UTF-8"))
                append(if (contains("?")) "&" else "?").append("modLoaderType=").append(loaderType)
                append("&pageSize=50")
            }
            val connection = URL("https://api.curseforge.com/v1/mods/" + id + "/files" + params).openConnection() as HttpURLConnection
            connection.setRequestProperty("x-api-key", key)
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "MustafaMe10/ModForge/0.2.0")
            try {
                val code = connection.responseCode
                if (code !in 200..299) throw IllegalStateException("CurseForge files error: HTTP " + code)
                val arr = JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).optJSONArray("data") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val file = arr.getJSONObject(i)
                    val fileId = file.optInt("id").toString()
                    val entry = filesById.getOrPut(fileId) { file to linkedSetOf() }
                    entry.second.add(loaderName)
                }
            } finally { connection.disconnect() }
        }
        filesById.values.mapNotNull { (file, supportedLoaders) ->
            val gamesArray = file.optJSONArray("gameVersions") ?: JSONArray()
            val games = (0 until gamesArray.length()).map { gamesArray.optString(it) }
            val url = file.optString("downloadUrl")
            if (url.isBlank() || (gameVersion != "All versions" && gameVersion !in games)) null
            else ProjectVersion(file.optString("displayName"), file.optInt("id").toString(),
                games.joinToString(", "), supportedLoaders.joinToString(", "),
                file.optString("fileName"), url)
        }.sortedByDescending { it.number }
    }
}

private data class DownloadEntry(val id: Long, val title: String, val status: String, val downloaded: Long, val total: Long, val path: String)

private fun readModForgeDownloads(context: Context): List<DownloadEntry> {
    val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    val cursor = manager.query(DownloadManager.Query())
    val result = mutableListOf<DownloadEntry>()
    cursor.use {
        val idCol = it.getColumnIndex(DownloadManager.COLUMN_ID)
        val titleCol = it.getColumnIndex(DownloadManager.COLUMN_TITLE)
        val statusCol = it.getColumnIndex(DownloadManager.COLUMN_STATUS)
        val downloadedCol = it.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
        val totalCol = it.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
        val localCol = it.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
        while (it.moveToNext()) {
            val uri = if (localCol >= 0) it.getString(localCol).orEmpty() else ""
            val title = if (titleCol >= 0) it.getString(titleCol).orEmpty() else "Download"
            if (!uri.contains("ModForge", ignoreCase = true) && !title.contains("ModForge", ignoreCase = true) && !uri.contains("/Download/ModForge/", ignoreCase = true)) continue
            val status = when (if (statusCol >= 0) it.getInt(statusCol) else -1) {
                DownloadManager.STATUS_PENDING -> "Waiting"
                DownloadManager.STATUS_RUNNING -> "Downloading"
                DownloadManager.STATUS_PAUSED -> "Paused"
                DownloadManager.STATUS_SUCCESSFUL -> "Completed"
                DownloadManager.STATUS_FAILED -> "Failed"
                else -> "Unknown"
            }
            result.add(DownloadEntry(if (idCol >= 0) it.getLong(idCol) else result.size.toLong(), title, status,
                if (downloadedCol >= 0) it.getLong(downloadedCol) else 0L,
                if (totalCol >= 0) it.getLong(totalCol) else -1L, uri.ifBlank { "Downloads/ModForge" }))
        }
    }
    return result.sortedByDescending { it.id }
}

private fun formatBytes(value: Long): String {
    if (value < 0) return "Unknown size"
    if (value < 1024) return "$value B"
    if (value < 1024 * 1024) return "%.1f KB".format(value / 1024.0)
    return "%.1f MB".format(value / (1024.0 * 1024.0))
}

private fun enqueue(context: Context, version: ProjectVersion) {
    val request = DownloadManager.Request(Uri.parse(version.url))
        .setTitle(version.fileName)
        .setDescription("Downloading with ModForge")
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "ModForge/${version.fileName}")
        .setAllowedOverMetered(true)
        .setAllowedOverRoaming(false)
    (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
}
