package ro.maniaro.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.LocalMovies
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Night = Color(0xFF090A10)
private val Panel = Color(0xFF191B25)
private val Muted = Color(0xFF9A9CAA)
private val Red = Color(0xFFE52E45)
private val Cyan = Color(0xFF2DD4D7)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(9, 10, 16)
        window.navigationBarColor = android.graphics.Color.rgb(9, 10, 16)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Red,
                secondary = Cyan,
                background = Night,
                surface = Panel
            )) {
                ManiaRoHome()
            }
        }
    }
}

private data class TitleCard(
    val title: String,
    val subtitle: String,
    val rating: String,
    val badge: String,
    val colors: List<Color>
)

private val trending = listOf(
    TitleCard("Arcane", "Animație · Sci-fi", "9.1", "HOT", listOf(Color(0xFF253E61), Color(0xFFB36B42))),
    TitleCard("Casa Dragonului", "Fantasy · Serial", "9.5", "HOT", listOf(Color(0xFF451F21), Color(0xFFC17A3A))),
    TitleCard("The Last of Us", "Dramă · Serial", "8.8", "HOT", listOf(Color(0xFF254238), Color(0xFF9B704A)))
)
private val fresh = listOf(
    TitleCard("Demon Slayer", "Anime · Acțiune", "9.1", "NOU", listOf(Color(0xFF702C38), Color(0xFFE29A56))),
    TitleCard("Spider-Verse", "Animație · Aventură", "9.0", "NOU", listOf(Color(0xFFB34739), Color(0xFF563C83))),
    TitleCard("Blue Eye Samurai", "Acțiune · Dramă", "8.7", "NOU", listOf(Color(0xFF314B68), Color(0xFF9E3D36)))
)

@Composable
private fun ManiaRoHome() {
    val context = LocalContext.current
    var selectedType by remember { mutableStateOf("Filme") }
    var selectedPage by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var dialogTitle by remember { mutableStateOf<String?>(null) }
    var jellyfinDialog by remember { mutableStateOf(false) }
    var jellyfinUrl by remember { mutableStateOf("") }
    val watchlist = remember { mutableStateListOf<String>() }

    fun openUrl(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
    fun showSources(title: String) { dialogTitle = title }

    Surface(modifier = Modifier.fillMaxSize(), color = Night) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = WindowInsets.navigationBars.asPaddingValues().calculateTopPadding())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pulse", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Black)
                    Text("◢", color = Cyan, fontSize = 25.sp, fontWeight = FontWeight.Black)
                    Text(" Mania", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Black)
                    Text("Ro", color = Red, fontSize = 27.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.weight(1f))
                    HeaderAction(Icons.Filled.Download, "Surse") { showSources("Surse video") }
                    Spacer(Modifier.width(8.dp))
                    HeaderAction(Icons.Filled.MenuBook, "Bibliotecă") { selectedPage = 2 }
                    Spacer(Modifier.width(8.dp))
                    HeaderAction(Icons.Filled.MusicNote, "Muzică") { showSources("Muzică") }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).clip(CircleShape)
                        .background(Color(0xFF1B1D28)).padding(horizontal = 15.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Search, null, tint = Muted, modifier = Modifier.size(21.dp))
                    Spacer(Modifier.width(9.dp))
                    Box {
                        if (query.isBlank()) Text("Caută în filme, seriale, anime...", color = Muted, fontSize = 14.sp)
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)
                        .clip(CircleShape).background(Panel),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    listOf("Filme", "Seriale", "Anime").forEach { type ->
                        Box(
                            modifier = Modifier.weight(1f).clip(CircleShape)
                                .background(if (selectedType == type) Brush.horizontalGradient(listOf(Red, Color(0xFF6D283A))) else Brush.horizontalGradient(listOf(Panel, Panel)))
                                .clickable { selectedType = type }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) { Text(type, color = Color.White, fontWeight = FontWeight.Bold) }
                    }
                }

                Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    FeaturedCard(
                        title = if (selectedType == "Anime") "Cyberpunk: Edgerunners" else "Blade Runner 2049",
                        onPlay = { showSources("Unde vrei să vizionezi?") },
                        onDetails = { dialogTitle = "Blade Runner 2049" }
                    )
                    Spacer(Modifier.height(18.dp))
                    SectionTitle("Continuă vizionarea")
                    LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(listOf("It", "Street Fighter", "Loki")) { item ->
                            ContinueCard(item) { dialogTitle = item }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    val filteredTrending = (trending + fresh).filter { query.isBlank() || it.title.contains(query, ignoreCase = true) || it.subtitle.contains(query, ignoreCase = true) }
                    SectionTitle(if (query.isBlank()) "Trending acum" else "Rezultate")
                    if (filteredTrending.isEmpty()) {
                        Text("Nu am găsit titluri. Încearcă altă căutare.", color = Muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp))
                    } else {
                        LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(filteredTrending.take(3)) { card ->
                                PosterCard(card) { dialogTitle = card.title }
                            }
                        }
                    }
                    Spacer(Modifier.height(22.dp))
                    SectionTitle("Cele mai bine cotate")
                    LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(fresh) { card -> PosterCard(card) { dialogTitle = card.title } }
                    }
                    Spacer(Modifier.height(22.dp))
                    SectionTitle("Descoperă surse legale")
                    Text("Redă din biblioteca ta Jellyfin sau explorează filme din domeniul public.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp))
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { openUrl("https://archive.org/details/movies") }) { Text("Internet Archive") }
                        OutlinedButton(onClick = { jellyfinDialog = true }) { Text("Conectează Jellyfin") }
                    }
                    Spacer(Modifier.height(18.dp))
                }
            }

            NavigationBar(containerColor = Color(0xF21A1B24), contentColor = Color.White) {
                listOf("Cinema", "Listă de vizionare", "Bibliotecă").forEachIndexed { index, label ->
                    val icon = when (index) {
                        0 -> Icons.Filled.LocalMovies
                        1 -> Icons.Filled.BookmarkBorder
                        else -> Icons.Filled.LibraryBooks
                    }
                    NavigationBarItem(
                        selected = selectedPage == index,
                        onClick = { selectedPage = index; if (index == 1) dialogTitle = "Lista de vizionare (${watchlist.size})" },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label, fontSize = 10.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = Red, selectedTextColor = Red, indicatorColor = Color(0xFF34202A), unselectedIconColor = Muted, unselectedTextColor = Muted)
                    )
                }
            }
        }
    }

    if (dialogTitle != null) {
        val title = dialogTitle!!
        AlertDialog(
            onDismissRequest = { dialogTitle = null },
            containerColor = Panel,
            title = { Text(title, color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Alege o sursă oficială sau redă din biblioteca ta personală. ManiaRo nu descarcă și nu găzduiește conținut.", color = Muted)
                    TextButton(onClick = { openUrl("https://archive.org/details/movies"); dialogTitle = null }) { Text("Filme din domeniul public · Internet Archive") }
                    TextButton(onClick = { jellyfinDialog = true; dialogTitle = null }) { Text("Biblioteca mea · Jellyfin") }
                    TextButton(onClick = { openUrl("https://music.youtube.com/"); dialogTitle = null }) { Text("Muzică · YouTube Music") }
                    TextButton(onClick = {
                        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "audio/*" }
                        runCatching { context.startActivity(intent) }
                        dialogTitle = null
                    }) { Text("Alege un fișier audio local") }
                    if (title !in listOf("Muzică", "Surse video", "Unde vrei să vizionezi?")) {
                        TextButton(onClick = { if (!watchlist.contains(title)) watchlist.add(title); dialogTitle = null }) { Text("＋  Adaugă în lista de vizionare") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialogTitle = null }) { Text("Închide") } }
        )
    }

    if (jellyfinDialog) {
        AlertDialog(
            onDismissRequest = { jellyfinDialog = false },
            containerColor = Panel,
            title = { Text("Server Jellyfin", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Introdu adresa serverului tău Jellyfin. Se va deschide în browser; autentificarea rămâne la server.", color = Muted)
                    androidx.compose.material3.OutlinedTextField(
                        value = jellyfinUrl,
                        onValueChange = { jellyfinUrl = it },
                        label = { Text("https://serverul-meu:8096") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val url = jellyfinUrl.trim().trimEnd('/')
                    if (url.startsWith("https://") || url.startsWith("http://")) openUrl(url)
                    jellyfinDialog = false
                }) { Text("Deschide") }
            },
            dismissButton = { TextButton(onClick = { jellyfinDialog = false }) { Text("Anulează") } }
        )
    }
}

@Composable
private fun HeaderAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, color = Panel, shape = CircleShape, modifier = Modifier.size(42.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(21.dp)) }
    }
}

@Composable
private fun FeaturedCard(title: String, onPlay: () -> Unit, onDetails: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(250.dp).clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF9E3A25), Color(0xFF232F48), Color(0xFF087C82))))
    ) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000)))))
        Column(modifier = Modifier.align(Alignment.BottomStart).padding(20.dp)) {
            Text("RECOMANDAREA ZILEI", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Spacer(Modifier.height(5.dp))
            Text(title, color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
            Text("Sci-Fi, Cyberpunk  ·  ★ 8.0", color = Color(0xFFD4D5DC), fontSize = 14.sp)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onPlay, colors = ButtonDefaults.buttonColors(containerColor = Red), shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Filled.PlayArrow, null); Text("  Redă")
                }
                OutlinedButton(onClick = onDetails, shape = RoundedCornerShape(14.dp)) { Text("Detalii", color = Color.White) }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 19.dp, end = 18.dp, bottom = 11.dp)) {
        Box(Modifier.width(4.dp).height(23.dp).clip(CircleShape).background(Red))
        Spacer(Modifier.width(9.dp))
        Text(title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ContinueCard(title: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.width(190.dp).height(94.dp).clip(RoundedCornerShape(17.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF33283D), Color(0xFF17515B), Color(0xFF161823))))
            .clickable(onClick = onClick)
    ) {
        Text(title, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.align(Alignment.CenterStart).padding(14.dp))
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(0.45f).height(4.dp).background(Red))
    }
}

@Composable
private fun PosterCard(card: TitleCard, onClick: () -> Unit) {
    Column(modifier = Modifier.width(145.dp).clickable(onClick = onClick)) {
        Box(
            modifier = Modifier.fillMaxWidth().height(205.dp).clip(RoundedCornerShape(17.dp))
                .background(Brush.linearGradient(card.colors))
        ) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x22000000), Color(0xAA000000)))))
            Surface(color = if (card.badge == "HOT") Red else Color(0xFF22242D), shape = CircleShape, modifier = Modifier.align(Alignment.TopStart).padding(9.dp)) {
                Text(card.badge, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
            }
            Row(Modifier.align(Alignment.TopEnd).padding(8.dp).clip(CircleShape).background(Color(0x99000000)).padding(horizontal = 7.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Star, null, tint = Color.White, modifier = Modifier.size(13.dp))
                Text(" ${card.rating}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).size(30.dp).clip(CircleShape).background(Color(0xAA000000)).padding(5.dp))
            Text(card.title.take(17).uppercase(), color = Color(0xEEFFFFFF), fontSize = 18.sp, fontWeight = FontWeight.Black, modifier = Modifier.align(Alignment.Center).padding(9.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(8.dp))
        Text(card.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(card.subtitle, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
