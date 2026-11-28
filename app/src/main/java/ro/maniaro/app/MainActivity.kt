package ro.maniaro.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LocalMovies
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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
            MaterialTheme {
                var selectedTab by remember { mutableIntStateOf(0) }
                Column(Modifier.fillMaxSize().padding(top = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Pulse", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Black)
                                Text("◢", color = Cyan, fontSize = 23.sp, fontWeight = FontWeight.Black)
                                Text(" Mania", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Black)
                                Text("Ro", color = Red, fontSize = 25.sp, fontWeight = FontWeight.Black)
                            }
                            Text("MEDIA HUB", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
                        }
                        Spacer(Modifier.weight(1f))
                        HeaderButton(Icons.Filled.Download, "Muzică") { openMusic() }
                        Spacer(Modifier.width(10.dp))
                        HeaderButton(Icons.Filled.LibraryMusic, "Bibliotecă") { selectedTab = 2 }
                        Spacer(Modifier.width(10.dp))
                        HeaderButton(Icons.Filled.MusicNote, "Muzică") { openMusic() }
                    }
                    Column(
                        Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        when (selectedTab) {
                            0 -> EmptySection(Icons.Filled.LocalMovies, "Cinema")
                            1 -> EmptySection(Icons.Filled.BookmarkBorder, "Lista de vizionare")
                            else -> EmptySection(Icons.Filled.LibraryMusic, "Bibliotecă")
                        }
                    }
                    NavigationBar(containerColor = Panel) {
                        val tabs = listOf("Cinema", "Listă de vizionare", "Bibliotecă")
                        val icons = listOf(Icons.Filled.LocalMovies, Icons.Filled.BookmarkBorder, Icons.Filled.LibraryMusic)
                        tabs.forEachIndexed { index, label ->
                            NavigationBarItem(
                                selected = selectedTab == index,
                                onClick = { selectedTab = index },
                                icon = { Icon(icons[index], contentDescription = label) },
                                label = { Text(label, fontSize = 10.sp) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Red,
                                    selectedTextColor = Red,
                                    indicatorColor = Color(0xFF34202A),
                                    unselectedIconColor = Muted,
                                    unselectedTextColor = Muted
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    private fun openMusic() {
        startActivity(Intent(this, YtDlpMusicActivity::class.java))
    }
}

@androidx.compose.runtime.Composable
private fun HeaderButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, color = Panel, shape = CircleShape, modifier = Modifier.size(44.dp)) {
        androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}

@androidx.compose.runtime.Composable
private fun EmptySection(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, contentDescription = null, tint = Muted, modifier = Modifier.size(42.dp))
        Text(label, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Text("Pregătim această secțiune", color = Muted, fontSize = 14.sp)
    }
}
