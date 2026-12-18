package com.modforge.app

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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

data class Project(val id: String, val title: String, val author: String, val description: String, val downloads: Long, val iconUrl: String = "", val source: String = "Modrinth")
data class ProjectVersion(val title: String, val number: String, val gameVersions: String, val fileName: String, val url: String)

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
    var selected by remember { mutableStateOf<Project?>(null) }
    var versions by remember { mutableStateOf<List<ProjectVersion>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var versionLoading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun loadProjects() {
        loading = true
        error = null
        try { projects = if (source == "Modrinth") Modrinth.search(query, kind, sort, gameVersion, loader) else CurseForge.search(query, kind, sort, gameVersion, loader, apiKey) }
        catch (e: Exception) { error = e.message ?: "Something went wrong" }
        loading = false
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Violet, background = Night, surface = Panel,
        onBackground = Color.White, onSurface = Color.White
    )) {
        Scaffold(
            containerColor = Night,
            bottomBar = {
                NavigationBar(containerColor = Panel) {
                    listOf("Home", "Discover", "Downloads", "Library", "Settings").forEach { item ->
                        val icon = when(item) {
                            "Home" -> Icons.Default.Home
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
                                selectedIconColor = Violet, selectedTextColor = Violet,
                                indicatorColor = Violet.copy(alpha = .16f),
                                unselectedIconColor = Subtle, unselectedTextColor = Subtle
                            )
                        )
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                Header()
                when (tab) {
                    "Home", "Discover" -> {
                        if (selected == null) {
                            Column(Modifier.padding(horizontal = 18.dp)) {
                                Spacer(Modifier.height(14.dp))
                                Text(if (tab == "Home") "Your next Minecraft favorite." else "Discover content",
                                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                Text("Explore community-made content.", color = Subtle)
                                Spacer(Modifier.height(16.dp))
                                OutlinedTextField(
                                    value = query, onValueChange = { query = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    placeholder = { Text("Search Minecraft content") },
                                    leadingIcon = { Icon(Icons.Default.Search, null) },
                                    singleLine = true, shape = RoundedCornerShape(16.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Violet, unfocusedBorderColor = Color(0xFF34384A),
                                        focusedContainerColor = Panel, unfocusedContainerColor = Panel
                                    )
                                )
                                Spacer(Modifier.height(10.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("SOURCE", color = Subtle, style = MaterialTheme.typography.labelSmall)
                                    FilterChip(selected = source == "Modrinth", onClick = { source = "Modrinth" }, label = { Text("Modrinth") })
                                    FilterChip(selected = source == "CurseForge", onClick = { source = "CurseForge" }, label = { Text("CurseForge") })
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("mod" to "Mods", "modpack" to "Modpacks", "resourcepack" to "Resource Packs", "shader" to "Shaders").forEach { (value,label) ->
                                        FilterChip(
                                            selected = kind == value, onClick = { kind = value },
                                            label = { Text(label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = Violet.copy(alpha=.22f),
                                                selectedLabelColor = Color.White
                                            )
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterDropdown("Minecraft version", gameVersion, listOf("All versions","1.21.1","1.20.1","1.19.2","1.18.2","1.16.5","1.12.2","1.8.9")) { gameVersion = it }
                                    FilterDropdown("Mod loader", loader, listOf("Any loader","Forge","Fabric","NeoForge","Quilt")) { loader = it }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Sort by", color = Subtle, style = MaterialTheme.typography.labelMedium)
                                    Spacer(Modifier.width(8.dp))
                                    listOf("relevance", "downloads", "newest", "updated").forEach { value ->
                                        if (sort == value) {
                                            AssistChip(onClick = {}, label = { Text(value.replaceFirstChar { it.uppercase() }) })
                                        } else {
                                            TextButton(onClick = { sort = value }) {
                                                Text(value.replaceFirstChar { it.uppercase() }, color = Subtle)
                                            }
                                        }
                                    }
                                }
                                Button(
                                    onClick = { scope.launch { loadProjects() } },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = Violet)
                                ) { Icon(Icons.Default.Search, null); Spacer(Modifier.width(8.dp)); Text("Search " + source) }
                                Spacer(Modifier.height(12.dp))
                                Text("Projects", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            LaunchedEffect(kind, sort, gameVersion, loader, source) { loadProjects() }
                            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Violet)
                            error?.let { Text(it, color = Color(0xFFFF8B8B), modifier = Modifier.padding(16.dp)) }
                            LazyColumn(
                                contentPadding = PaddingValues(start=18.dp,end=18.dp,top=10.dp,bottom=18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(projects, key = { it.id }) { project ->
                                    ProjectCard(project) {
                                        selected = project
                                        versionLoading = true
                                        scope.launch {
                                            versions = try { if (project.source == "Modrinth") Modrinth.versions(project.id, gameVersion, loader) else CurseForge.versions(project.id, gameVersion, loader, apiKey) } catch (e: Exception) { error = e.message; emptyList() }
                                            versionLoading = false
                                        }
                                    }
                                }
                            }
                        } else {
                            ProjectDetails(selected!!, versions, versionLoading) { version ->
                                enqueue(context, version)
                            }
                        }
                    }
                    "Downloads" -> InfoPage("Downloads", "Files are saved in Downloads/ModForge using Android's download manager.", Icons.Default.Download)
                    "Library" -> InfoPage("Your library", "Your saved projects will appear here in a future update.", Icons.Default.Bookmarks)
                    else -> InfoPage("Settings", "ModForge 0.1.0\nDark theme · English · Download only", Icons.Default.Settings)
                }
            }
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
private fun ProjectCard(project: Project, onClick: () -> Unit) {
    Card(
        modifier=Modifier.fillMaxWidth().clickable(onClick=onClick),
        shape=RoundedCornerShape(18.dp),
        colors=CardDefaults.cardColors(containerColor=Panel)
    ) {
        Column(Modifier.padding(15.dp)) {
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
            Spacer(Modifier.height(9.dp))
            Row(verticalAlignment=Alignment.CenterVertically) {
                Icon(Icons.Default.Download, null, tint=Violet, modifier=Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text("${project.downloads} downloads", color=Subtle, style=MaterialTheme.typography.labelSmall)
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
private fun InfoPage(title: String, body: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Column(Modifier.fillMaxSize().padding(26.dp), horizontalAlignment=Alignment.CenterHorizontally, verticalArrangement=Arrangement.Center) {
        Icon(icon, null, tint=Violet, modifier=Modifier.size(56.dp))
        Spacer(Modifier.height(14.dp))
        Text(title, style=MaterialTheme.typography.headlineSmall, fontWeight=FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(body, color=Subtle)
    }
}

private object Modrinth {
    suspend fun search(query: String, type: String, sort: String, gameVersion: String, loader: String): List<Project> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query, "UTF-8")
        val groups = JSONArray().apply {
            put(JSONArray().put("project_type:" + type))
            if (gameVersion != "All versions") put(JSONArray().put("versions:" + gameVersion))
            if (loader != "Any loader") put(JSONArray().put("categories:" + loader.lowercase()))
        }
        val facets = URLEncoder.encode(groups.toString(), "UTF-8")
        val json = request("https://api.modrinth.com/v2/search?query=$q&facets=$facets&index=$sort&limit=30")
        val hits = JSONObject(json).getJSONArray("hits")
        (0 until hits.length()).map { i ->
            val o = hits.getJSONObject(i)
            Project(o.getString("project_id"), o.optString("title"), o.optString("author"),
                o.optString("description"), o.optLong("downloads"), o.optString("icon_url"), "Modrinth")
        }
    }

    suspend fun versions(projectId: String, gameVersion: String, loader: String): List<ProjectVersion> = withContext(Dispatchers.IO) {
        val params = buildString { if (loader != "Any loader") append("?loaders=").append(URLEncoder.encode(JSONArray().put(loader.lowercase()).toString(), "UTF-8")); if (gameVersion != "All versions") append(if (contains("?")) "&" else "?").append("game_versions=").append(URLEncoder.encode(JSONArray().put(gameVersion).toString(), "UTF-8")) }
        val array = JSONArray(request("https://api.modrinth.com/v2/project/$projectId/version$params"))
        buildList {
            for (i in 0 until array.length()) {
                val v = array.getJSONObject(i)
                val fs = v.getJSONArray("files")
                if (fs.length() > 0) {
                    val f = fs.getJSONObject(0)
                    val games = v.optJSONArray("game_versions") ?: JSONArray()
                    val gameText = (0 until games.length()).joinToString(", ") { games.optString(it) }
                    add(ProjectVersion(v.optString("name", v.optString("version_number")),
                        v.optString("version_number"), gameText, f.optString("filename"), f.optString("url")))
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

    suspend fun search(query: String, type: String, sort: String, gameVersion: String, loader: String, key: String): List<Project> = withContext(Dispatchers.IO) {
        require(key.isNotBlank()) { "Add your CurseForge API key in Settings." }
        val params = buildString {
            append("gameId=432&classId=").append(classId(type))
            if (query.isNotBlank()) append("&searchFilter=").append(URLEncoder.encode(query, "UTF-8"))
            if (gameVersion != "All versions") append("&gameVersion=").append(URLEncoder.encode(gameVersion, "UTF-8"))
            if (loader != "Any loader" && gameVersion != "All versions") append("&modLoaderType=").append(loaderId(loader))
            append("&sortField=").append(if (sort == "newest" || sort == "updated") "3" else "6")
            append("&sortOrder=desc&index=0&pageSize=30")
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
        val params = buildString {
            if (gameVersion != "All versions") append("?gameVersion=").append(URLEncoder.encode(gameVersion, "UTF-8"))
            if (loader != "Any loader") append(if (contains("?")) "&" else "?").append("modLoaderType=").append(loaderId(loader))
            append(if (contains("?")) "&" else "?").append("pageSize=50")
        }
        val connection = URL("https://api.curseforge.com/v1/mods/" + id + "/files" + params).openConnection() as HttpURLConnection
        connection.setRequestProperty("x-api-key", key)
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", "MustafaMe10/ModForge/0.2.0")
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("CurseForge files error: HTTP " + code)
            val arr = JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).optJSONArray("data") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val f = arr.getJSONObject(i)
                    val gameArray = f.optJSONArray("gameVersions") ?: JSONArray()
                    val games = (0 until gameArray.length()).map { gameArray.optString(it) }
                    val loaderArray = f.optJSONArray("sortableGameVersions") ?: JSONArray()
                    val foundLoaders = (0 until loaderArray.length()).mapNotNull { j ->
                        when (loaderArray.getJSONObject(j).optInt("modLoader")) { 1 -> "Forge"; 4 -> "Fabric"; 5 -> "Quilt"; 6 -> "NeoForge"; else -> null }
                    }.distinct()
                    val url = f.optString("downloadUrl")
                    if (url.isNotBlank() && (gameVersion == "All versions" || gameVersion in games) && (loader == "Any loader" || loader in foundLoaders)) {
                        add(ProjectVersion(f.optString("displayName"), f.optInt("id").toString(), games.joinToString(", "), f.optString("fileName"), url))
                    }
                }
            }
        } finally { connection.disconnect() }
    }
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
}    suspend fun versions(projectId: String, gameVersion: String, loader: String): List<ProjectVersion> = withContext(Dispatchers.IO) {
        val params = buildString {
            if (loader != "Any loader") append("?loaders=").append(URLEncoder.encode(JSONArray().put(loader.lowercase()).toString(), "UTF-8"))
            if (gameVersion != "All versions") append(if (contains("?")) "&" else "?").append("game_versions=").append(URLEncoder.encode(JSONArray().put(gameVersion).toString(), "UTF-8"))
        }
        val array = JSONArray(request("https://api.modrinth.com/v2/project/$projectId/version$params"))
        buildList {
            for (i in 0 until array.length()) {
                val v = array.getJSONObject(i)
                val fs = v.getJSONArray("files")
                if (fs.length() > 0) {
                    val f = fs.getJSONObject(0)
                    val games = v.optJSONArray("game_versions") ?: JSONArray()
                    val loaders = v.optJSONArray("loaders") ?: JSONArray()
                    val gameList = (0 until games.length()).map { games.optString(it) }
                    val loaderList = (0 until loaders.length()).map { loaders.optString(it) }
                    if ((gameVersion == "All versions" || gameVersion in gameList) &&
                        (loader == "Any loader" || loader.lowercase() in loaderList)) {
                        val gameText = gameList.joinToString(", ")
                        add(ProjectVersion(v.optString("name", v.optString("version_number")),
                            v.optString("version_number"), gameText, f.optString("filename"), f.optString("url")))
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

    suspend fun search(query: String, type: String, sort: String, gameVersion: String, loader: String, key: String): List<Project> = withContext(Dispatchers.IO) {
        require(key.isNotBlank()) { "Add your CurseForge API key in Settings." }
        val params = buildString {
            append("gameId=432&classId=").append(classId(type))
            if (query.isNotBlank()) append("&searchFilter=").append(URLEncoder.encode(query, "UTF-8"))
            if (gameVersion != "All versions") append("&gameVersion=").append(URLEncoder.encode(gameVersion, "UTF-8"))
            if (loader != "Any loader" && gameVersion != "All versions") append("&modLoaderType=").append(loaderId(loader))
            append("&sortField=").append(if (sort == "newest" || sort == "updated") "3" else "6")
            append("&sortOrder=desc&index=0&pageSize=30")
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
        val params = buildString {
            if (gameVersion != "All versions") append("?gameVersion=").append(URLEncoder.encode(gameVersion, "UTF-8"))
            if (loader != "Any loader") append(if (contains("?")) "&" else "?").append("modLoaderType=").append(loaderId(loader))
            append(if (contains("?")) "&" else "?").append("pageSize=50")
        }
        val connection = URL("https://api.curseforge.com/v1/mods/" + id + "/files" + params).openConnection() as HttpURLConnection
        connection.setRequestProperty("x-api-key", key)
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", "MustafaMe10/ModForge/0.2.0")
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("CurseForge files error: HTTP " + code)
            val arr = JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).optJSONArray("data") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val f = arr.getJSONObject(i)
                    val gameArray = f.optJSONArray("gameVersions") ?: JSONArray()
                    val games = (0 until gameArray.length()).map { gameArray.optString(it) }
                    val loaderArray = f.optJSONArray("sortableGameVersions") ?: JSONArray()
                    val foundLoaders = (0 until loaderArray.length()).mapNotNull { j ->
                        when (loaderArray.getJSONObject(j).optInt("modLoader")) { 1 -> "Forge"; 4 -> "Fabric"; 5 -> "Quilt"; 6 -> "NeoForge"; else -> null }
                    }.distinct()
                    val url = f.optString("downloadUrl")
                    if (url.isNotBlank() && (gameVersion == "All versions" || gameVersion in games) && (loader == "Any loader" || loader in foundLoaders)) {
                        add(ProjectVersion(f.optString("displayName"), f.optInt("id").toString(), games.joinToString(", "), f.optString("fileName"), url))
                    }
                }
            }
        } finally { connection.disconnect() }
    }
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
