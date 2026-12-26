package dev.lantern.apk

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flyfishxu.kadb.Kadb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val LightFallback = lightColorScheme(
    primary = Color(0xFF65418D), onPrimary = Color.White,
    secondary = Color(0xFF8B4B64), onSecondary = Color.White,
    background = Color(0xFFFBF8FF), onBackground = Color(0xFF1D1A21),
    surface = Color(0xFFFBF8FF), onSurface = Color(0xFF1D1A21),
    surfaceVariant = Color(0xFFEDE5F2), onSurfaceVariant = Color(0xFF4C4554),
    primaryContainer = Color(0xFFEBDDFF), onPrimaryContainer = Color(0xFF240F3D),
    secondaryContainer = Color(0xFFFFD9E4), onSecondaryContainer = Color(0xFF32111E),
    tertiary = Color(0xFF526343), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD4E8BF), onTertiaryContainer = Color(0xFF111F08),
    outlineVariant = Color(0xFFD0C5D8)
)
private val DarkFallback = darkColorScheme(
    primary = Color(0xFFD5B8FF), onPrimary = Color(0xFF382052),
    secondary = Color(0xFFFFB1C8), onSecondary = Color(0xFF4A1D2C),
    background = Color(0xFF15121A), onBackground = Color(0xFFEAE1EF),
    surface = Color(0xFF15121A), onSurface = Color(0xFFEAE1EF),
    surfaceVariant = Color(0xFF302A36), onSurfaceVariant = Color(0xFFD0C4D7),
    primaryContainer = Color(0xFF50376C), onPrimaryContainer = Color(0xFFF0DFFF),
    secondaryContainer = Color(0xFF623345), onSecondaryContainer = Color(0xFFFFD9E4),
    tertiary = Color(0xFFB8D09F), onTertiary = Color(0xFF26351A),
    tertiaryContainer = Color(0xFF3A4B2B), onTertiaryContainer = Color(0xFFD4E8BF),
    outlineVariant = Color(0xFF4A4350)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val darkMode = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !darkMode
            isAppearanceLightNavigationBars = !darkMode
        }
        setContent { LanternApp() }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun LanternApp() {
    val context = LocalContext.current
    var page by remember { mutableIntStateOf(0) }
    var menuExpanded by remember { mutableStateOf(false) }
    BackHandler(enabled = menuExpanded || page != 0) {
        if (menuExpanded) menuExpanded = false else page = 0
    }
    val prefs = remember { context.getSharedPreferences(PairingDiscovery.PREFS, 0) }
    var connectHost by remember { mutableStateOf(prefs.getString(PairingDiscovery.KEY_CONNECT_HOST, "127.0.0.1") ?: "127.0.0.1") }
    var connectPort by remember { mutableStateOf(prefs.getInt(PairingDiscovery.KEY_CONNECT_PORT, 0).takeIf { it > 0 }?.toString().orEmpty()) }
    var pairingServiceFound by remember { mutableStateOf(prefs.getInt(PairingDiscovery.KEY_PAIR_PORT, 0) > 0) }
    var pairingStarted by remember { mutableStateOf(false) }
    var paired by remember { mutableStateOf(prefs.getBoolean(PairingDiscovery.KEY_PAIRED, false)) }
    var apkUri by remember { mutableStateOf<Uri?>(null) }
    var apkName by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Choose an APK to get started.") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val discovery = remember { PairingDiscovery(context) }
    val openDeveloperOptions: () -> Unit = {
        runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
            .onFailure { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            pairingStarted = true
            discovery.start()
            openDeveloperOptions()
        }
    }
    val startPairing: () -> Unit = {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            pairingStarted = true
            discovery.start()
            openDeveloperOptions()
        }
    }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { KadbIdentity.ensure(context) }
        discovery.startConnectionDiscovery()
        while (true) {
            paired = prefs.getBoolean(PairingDiscovery.KEY_PAIRED, false)
            pairingServiceFound = prefs.getInt(PairingDiscovery.KEY_PAIR_PORT, 0) > 0
            connectHost = prefs.getString(PairingDiscovery.KEY_CONNECT_HOST, "127.0.0.1") ?: "127.0.0.1"
            connectPort = prefs.getInt(PairingDiscovery.KEY_CONNECT_PORT, 0).takeIf { it > 0 }?.toString().orEmpty()
            delay(900)
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            apkUri = uri
            apkName = uri.lastPathSegment?.substringAfterLast('/') ?: "Selected APK"
            status = "APK selected. Pair this phone, then install it."
        }
    }

    val darkMode = isSystemInDarkTheme()
    val scheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (darkMode) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (darkMode) DarkFallback else LightFallback
    MaterialTheme(colorScheme = scheme) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(painterResource(R.drawable.ic_lantern), "Lantern", Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)))
                            Spacer(Modifier.width(8.dp))
                            Text("Lantern", style = MaterialTheme.typography.titleMedium)
                        }
                    },
                    navigationIcon = {
                        if (page != 0) {
                        IconButton(onClick = { page = if (page == 0) 4 else 0 }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to home")
                        }
                        }
                    },
                    actions = {
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Icons.Rounded.Menu, contentDescription = "Open menu")
                            }
                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                DropdownMenuItem(
                                    text = { Text("Help") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.HelpOutline, null) },
                                    onClick = { menuExpanded = false; page = 4 }
                                )
                                DropdownMenuItem(
                                    text = { Text("About Lantern") },
                                    leadingIcon = { Icon(Icons.Rounded.Info, null) },
                                    onClick = { menuExpanded = false; page = 2 }
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                )
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                when (page) {
                    0 -> HomeScreen(paired = paired, onPair = { page = 1 }, onInstall = { page = 3 })
                    1 -> PairScreen(
                        paired = paired, pairingStarted = pairingStarted, pairingServiceFound = pairingServiceFound,
                        connectPort = connectPort, onStartPairing = startPairing
                    )
                    2 -> AboutScreen()
                    3 -> InstallScreen(
                        paired = paired, apkUri = apkUri, apkName = apkName, status = status, busy = busy,
                        connectPort = connectPort,
                        onPair = { page = 1 },
                        onChoose = { picker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) },
                        onInstall = {
                            val uri = apkUri ?: return@InstallScreen
                            busy = true
                            status = "Installing APK…"
                            scope.launch {
                                status = try {
                                    val file = withContext(Dispatchers.IO) {
                                        val out = File(context.cacheDir, "lantern-install.apk")
                                        context.contentResolver.openInputStream(uri)!!.use { input -> out.outputStream().use { output -> input.copyTo(output) } }
                                        out
                                    }
                                    withContext(Dispatchers.IO) { Kadb.create(connectHost.trim(), connectPort.toInt()).use { it.install(file) } }
                                    "Installed. Check Android for any final confirmation."
                                } catch (e: Exception) {
                                    val detail = e.message.orEmpty()
                                    if (detail.contains("CERTIFICATE_UNKNOWN", ignoreCase = true) || detail.contains("unknown certificate", ignoreCase = true)) {
                                        "Pairing needs refreshing. Open Pair device, then pair Lantern again in Wireless debugging."
                                    } else {
                                        "Couldn’t install: ${e.message ?: "check your connection and APK"}"
                                    }
                                }
                                busy = false
                            }
                        }
                    )
                    else -> HelpScreen(onPair = { page = 1 }, onInstall = { page = 3 })
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun HomeScreen(paired: Boolean, onPair: () -> Unit, onInstall: () -> Unit) {
    Spacer(Modifier.height(14.dp))
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (paired) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (paired) Icons.Rounded.Check else Icons.Rounded.Info,
                contentDescription = null,
                tint = if (paired) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    if (paired) "Connected" else "Not connected",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (paired) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    if (paired) "Wireless debugging is ready" else "Pair your phone to continue",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (paired) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    Spacer(Modifier.height(24.dp))
    Text("Get started", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(4.dp))
    Text("Connect once, then choose an APK to install.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(16.dp))
    HomeFeatureCard("Pair your phone", "Set up Wireless debugging", Icons.Rounded.Wifi, onPair)
    Spacer(Modifier.height(10.dp))
    HomeFeatureCard("Install an APK", "Choose a file from this phone", Icons.Rounded.Android, onInstall)
}

@Composable
private fun HomeFeatureCard(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            HomeIconBadge(icon)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HomeIconBadge(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.size(44.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun InstallScreen(
    paired: Boolean,
    apkUri: Uri?,
    apkName: String,
    status: String,
    busy: Boolean,
    connectPort: String,
    onPair: () -> Unit,
    onChoose: () -> Unit,
    onInstall: () -> Unit
) {
    Spacer(Modifier.height(12.dp))
    Text("Install an APK", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(6.dp))
    Text("Pick a file. Lantern takes care of the ADB install.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
    Spacer(Modifier.height(20.dp))

    if (!paired || connectPort.isBlank()) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), shape = RoundedCornerShape(20.dp)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).background(MaterialTheme.colorScheme.surface, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Wifi, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (paired) "One last step" else "Pair this phone first", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(3.dp))
                    Text(if (paired) "Add the current Wireless debugging port." else "It takes a minute. We’ll guide you through it.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 18.sp)
                }
                IconButton(onClick = onPair) { Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Open pairing") }
            }
        }
        Spacer(Modifier.height(18.dp))
    }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Your APK", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text("Choose an APK file stored on this phone.", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (apkUri != null) {
                Spacer(Modifier.height(14.dp))
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Android, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text(apkName, Modifier.weight(1f), fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick = onChoose, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text(if (apkUri == null) "Choose APK" else "Choose another APK", fontSize = 15.sp)
            }
            Spacer(Modifier.height(10.dp))
            Button(enabled = !busy && apkUri != null && paired && connectPort.toIntOrNull() != null, onClick = onInstall,
                modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text(if (busy) "Installing…" else "Install APK", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp)); Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(18.dp))
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    val installed = status.startsWith("Installed")
    Surface(color = if (installed) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Text(status, Modifier.padding(horizontal = 16.dp, vertical = 13.dp), color = if (installed) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, lineHeight = 18.sp)
    }
    if (!paired) {
        Spacer(Modifier.height(20.dp))
        Text("Works with Android 11 and newer", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PairScreen(
    paired: Boolean,
    pairingStarted: Boolean,
    pairingServiceFound: Boolean,
    connectPort: String,
    onStartPairing: () -> Unit
) {
    Spacer(Modifier.height(12.dp))
    Text("Pair your phone", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(6.dp))
    Text("Connect over Wi-Fi with Android Wireless debugging.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 20.sp)
    Spacer(Modifier.height(18.dp))

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("1", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Spacer(Modifier.height(4.dp))
            Text("Start pairing", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(6.dp))
            Text("Open Pair device with pairing code in Developer options. Enter Android’s code in the Lantern notification.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 20.sp)
            Spacer(Modifier.height(13.dp))
            Button(onClick = onStartPairing, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Icon(Icons.Rounded.Settings, null, Modifier.size(18.dp)); Spacer(Modifier.width(9.dp))
                Text(if (pairingStarted) "Open Developer options again" else "Start pairing")
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            PairStep("2", "Turn on Wireless debugging", "In Developer options, switch on Wireless debugging. Tap the words “Wireless debugging” to open its page, then choose “Pair device with pairing code.”")
            HorizontalDivider(Modifier.padding(vertical = 13.dp), color = MaterialTheme.colorScheme.primaryContainer)
            PairStep("3", "Enter the code from the notification", "Android shows a 6-digit code. Pull down notifications and enter it in Lantern’s “Pairing service found” notification.")
            HorizontalDivider(Modifier.padding(vertical = 13.dp), color = MaterialTheme.colorScheme.primaryContainer)
            PairStep("4", "You’re connected", if (paired) "Lantern is paired. ${if (connectPort.isNotBlank()) "Wireless debugging is ready." else "Finding the install connection…"}" else "After pairing, Lantern finds the install connection automatically.")
        }
    }
    Spacer(Modifier.height(12.dp))
    val message = when {
        paired && connectPort.isNotBlank() -> "Connected · Wireless debugging port found"
        pairingServiceFound -> "Pairing service found · Open the notification and enter Android’s code"
        pairingStarted -> "Searching for pairing service · Open Pair device with pairing code in Android settings"
        else -> "Lantern will show a notification when Android is ready for the code"
    }
    val connected = paired && connectPort.isNotBlank()
    Surface(color = if (connected) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Text(message, Modifier.padding(horizontal = 16.dp, vertical = 13.dp), fontSize = 13.sp, lineHeight = 18.sp, color = if (connected) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface)
    }
    if (!pairingStarted) {
        Spacer(Modifier.height(12.dp))
        Text("If Developer options aren’t on yet: Settings → About phone → tap Build number seven times.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 19.sp)
    }
}

@Composable
private fun PairStep(number: String, title: String, body: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.size(30.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
            Text(number, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(body, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun HelpScreen(onPair: () -> Unit, onInstall: () -> Unit) {
    Spacer(Modifier.height(16.dp))
    Text("Help", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
    Text("Install an APK with Lantern", style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(20.dp))
    HelpStep("1", "Pair your phone", "Turn on Developer options and Wireless debugging. In Wireless debugging, choose Pair device with pairing code. Lantern opens the settings page and gives you a notification to enter the code.")
    HorizontalDivider(Modifier.padding(vertical = 16.dp))
    HelpStep("2", "Choose the APK", "Return to Lantern and tap Install an APK. Select the APK file you want to install.")
    HorizontalDivider(Modifier.padding(vertical = 16.dp))
    HelpStep("3", "Install", "Keep both devices on the same Wi-Fi network, then tap Install APK. Android may show its own confirmation prompt.")
    Spacer(Modifier.height(24.dp))
    Button(onClick = onPair, modifier = Modifier.fillMaxWidth()) { Text("Pair a device") }
    Spacer(Modifier.height(8.dp))
    OutlinedButton(onClick = onInstall, modifier = Modifier.fillMaxWidth()) { Text("Choose an APK") }
}

@Composable
private fun HelpStep(number: String, title: String, description: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(number, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 21.sp)
        }
    }
}

@Composable
private fun AboutScreen() {
    val context = LocalContext.current
    Spacer(Modifier.height(12.dp))
    Text("About Lantern", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(6.dp))
    Text("An easier way to install apps you choose.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(18.dp))
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text("Why Lantern", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(8.dp))
            Text("Lantern makes it easier to install APKs over Android Wireless debugging. It was created by @Lazartech_ to support the freedom to choose what you install.", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium, lineHeight = 20.sp)
            Spacer(Modifier.height(16.dp))
            Text("Created by", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("@Lazartech_", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        }
    }
    Spacer(Modifier.height(12.dp))
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text("Keep Android Open", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(7.dp))
            Text("Read more about the campaign’s concerns around Android app verification and installing apps outside Google Play.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, lineHeight = 20.sp)
            Spacer(Modifier.height(14.dp))
            OutlinedButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://keepandroidopen.org/"))) },
                modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(18.dp)) {
                Text("Visit Keep Android Open"); Spacer(Modifier.width(8.dp)); Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(18.dp))
            }
        }
    }
}

