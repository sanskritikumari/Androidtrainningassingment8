package com.example.configlab

import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

val Tabs = listOf("Build", "Device", "Permissions", "Features", "Sensors", "Manifest")

class MainActivity : ComponentActivity() {

    private var selectedTab by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedTab = tabFrom(intent)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF1565C0), secondary = Color(0xFF2E7D32))) {
                Surface(Modifier.fillMaxSize()) {
                    ConfigLabScreen(selectedTab) { selectedTab = it }
                }
            }
        }
    }

    // launchMode="singleTop": a deep link while we are on top arrives HERE instead of a new activity
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        selectedTab = tabFrom(intent)
    }

    private fun tabFrom(intent: Intent?): Int {
        val segment = intent?.data?.lastPathSegment ?: return selectedTab
        return Tabs.indexOfFirst { it.equals(segment, ignoreCase = true) }.takeIf { it >= 0 } ?: 0
    }
}

@Composable
fun ConfigLabScreen(selected: Int, onSelect: (Int) -> Unit) {
    val context = LocalContext.current
    val inspector = remember { ConfigInspector(context) }

    // Re-read everything when we come back (e.g. from app settings) or after a permission answer
    var refresh by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) refresh++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(context.getString(R.string.app_name), style = MaterialTheme.typography.titleLarge, modifier = Modifier.testTag("title"))
            Text("${BuildConfig.FLAVOR}${BuildConfig.BUILD_TYPE.replaceFirstChar { it.uppercase() }} · v${BuildConfig.VERSION_NAME} · " +
                "minSdk 24 · target 34", style = MaterialTheme.typography.bodySmall)
        }
        ScrollableTabRow(selectedTabIndex = selected, edgePadding = 8.dp) {
            Tabs.forEachIndexed { i, t ->
                Tab(selected = i == selected, onClick = { onSelect(i) }, text = { Text(t) }, modifier = Modifier.testTag("tab_$t"))
            }
        }
        val r = refresh   // read so the lists below recompute when refresh changes
        LazyColumn(Modifier.fillMaxSize().testTag("content_${Tabs[selected]}"), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            when (selected) {
                0 -> { section("Build variant & BuildConfig"); infoRows(inspector.build()); section("SDK levels"); infoRows(inspector.sdk()) }
                1 -> { section("This device vs. target devices"); infoRows(inspector.device()) }
                2 -> permissionsTab(inspector.permissions(), r,
                    onRequest = { launcher.launch(it.toTypedArray()) },
                    onRefresh = { refresh++ },
                    onSettings = {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    })
                3 -> featuresTab(inspector.features())
                4 -> sensorsTab(inspector.sensors())
                5 -> { section("Manifest values read back from PackageManager"); infoRows(inspector.manifest()) }
            }
        }
    }
}

private fun LazyListScope.section(title: String) = item {
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp))
}

private fun LazyListScope.infoRows(rows: List<Info>) = items(rows, key = { it.key }) { row ->
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(row.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.45f))
        Text(row.value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(0.55f).testTag("value_${row.key}"))
    }
    HorizontalDivider()
}

private fun LazyListScope.permissionsTab(
    perms: List<PermissionState>, refreshCount: Int,
    onRequest: (List<String>) -> Unit, onRefresh: () -> Unit, onSettings: () -> Unit
) {
    item {
        val requestable = perms.filter { it.canRequest }.map { it.name }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Normal permissions are granted at install. Dangerous ones must be allowed by the user at run time. " +
                "Grey rows do not exist on, or are not requested for, this Android version.", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onRequest(requestable) }, enabled = requestable.isNotEmpty(), modifier = Modifier.testTag("request_all")) {
                    Text("Request all (${requestable.size})")
                }
                OutlinedButton(onClick = onRefresh, modifier = Modifier.testTag("refresh")) { Text("Refresh") }
                OutlinedButton(onClick = onSettings) { Text("Settings") }
            }
            Text("Granted ${perms.count { it.granted }} of ${perms.size} · refreshed $refreshCount×",
                style = MaterialTheme.typography.labelSmall, modifier = Modifier.testTag("perm_summary"))
        }
    }
    items(perms, key = { it.name }) { p ->
        val faded = !p.appliesHere
        Card(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp).testTag("perm_${ConfigRules.shortName(p.name)}"),
            colors = CardDefaults.cardColors(containerColor = if (faded) Color(0xFFEEEEEE) else MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(ConfigRules.shortName(p.name), fontWeight = FontWeight.SemiBold,
                        color = if (faded) Color.Gray else Color.Unspecified)
                    Text("${p.protection} · ${p.sdkRange}", style = MaterialTheme.typography.labelSmall)
                }
                val status = when {
                    !p.appliesHere -> "n/a"
                    p.granted -> "GRANTED"
                    else -> "DENIED"
                }
                if (p.canRequest) {
                    OutlinedButton(onClick = { onRequest(listOf(p.name)) }, modifier = Modifier.testTag("request_${ConfigRules.shortName(p.name)}")) {
                        Text("Ask")
                    }
                }
                AssistChip(onClick = {}, label = { Text(status, modifier = Modifier.testTag("status_${ConfigRules.shortName(p.name)}")) },
                    modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

private fun LazyListScope.featuresTab(features: List<FeatureState>) {
    section("<uses-feature> in the manifest vs. this device")
    items(features, key = { it.name }) { f ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).testTag("feature_${f.name}")) {
            Text(f.name.removePrefix("android.hardware."), modifier = Modifier.weight(0.5f))
            Text(if (f.required) "required" else "optional", modifier = Modifier.weight(0.25f),
                color = if (f.required) MaterialTheme.colorScheme.primary else Color.Gray)
            Text(if (f.available) "✓ present" else "✗ missing", modifier = Modifier.weight(0.25f),
                color = if (f.available) MaterialTheme.colorScheme.secondary else Color(0xFFC62828))
        }
        HorizontalDivider()
    }
}

private fun LazyListScope.sensorsTab(sensors: List<SensorState>) {
    item { LiveAccelerometer() }
    section("${sensors.size} sensors on this device")
    items(sensors.withIndex().toList(), key = { it.index }) { (_, s) ->
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)) {
            Text(s.name, style = MaterialTheme.typography.bodyMedium)
            Text("${s.type} · ${s.vendor}", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
        }
        HorizontalDivider()
    }
}

/** Registers a SensorEventListener only while visible (DisposableEffect unregisters it). */
@Composable
private fun LiveAccelerometer() {
    val context = LocalContext.current
    var reading by remember { mutableStateOf("waiting…") }
    DisposableEffect(Unit) {
        val sm = context.getSystemService(SensorManager::class.java)
        val accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                reading = "x=%.2f  y=%.2f  z=%.2f m/s²".format(e.values[0], e.values[1], e.values[2])
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (accel != null) sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI) else reading = "no accelerometer"
        onDispose { sm.unregisterListener(listener) }
    }
    Card(Modifier.fillMaxWidth().padding(12.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text("Live accelerometer (required feature)", style = MaterialTheme.typography.titleSmall)
            Text(reading, modifier = Modifier.testTag("accel_reading"))
        }
    }
}
