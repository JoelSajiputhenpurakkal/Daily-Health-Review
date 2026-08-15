package com.joel.dayreview

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.joel.dayreview.data.DaySummary
import com.joel.dayreview.data.HealthRepository
import com.joel.dayreview.data.SummaryComposer
import com.joel.dayreview.data.humanize
import com.joel.dayreview.work.NightlySummaryWorker
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NightlySummaryWorker.schedule(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF4ADE80))) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    DayReviewScreen()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Usage-access and Health Connect grants happen outside the app, so re-read on return.
        reloadOnResume?.invoke()
    }

    companion object {
        var reloadOnResume: (() -> Unit)? = null
    }
}

@Composable
private fun DayReviewScreen(viewModel: DayViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current

    val healthLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { viewModel.refresh() }

    val calendarLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { viewModel.refresh() }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        MainActivity.reloadOnResume = { viewModel.refresh() }
        viewModel.refresh()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            DateHeader(state.date, onShift = viewModel::shiftDay)

            if (state.loading) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) { CircularProgressIndicator() }
                return@Column
            }

            SummaryCard(state.headline, state.paragraph)

            state.day?.let { MetricsCard(it) }

            PermissionsCard(
                state = state,
                onHealth = {
                    if (state.healthConnectInstalled) {
                        healthLauncher.launch(viewModel.healthPermissions)
                    } else {
                        context.startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("market://details?id=${HealthRepository.HEALTH_CONNECT_PACKAGE}"),
                            )
                        )
                    }
                },
                onCalendar = { calendarLauncher.launch(Manifest.permission.READ_CALENDAR) },
                onUsage = { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) },
            )

            OutlinedButton(
                onClick = {
                    state.day?.let {
                        NightlySummaryWorker.notify(
                            context,
                            SummaryComposer.headline(it),
                            SummaryComposer.compose(it),
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Preview tonight's notification") }

            Text(
                "Summary is delivered automatically at ${NightlySummaryWorker.SUMMARY_TIME}. " +
                    "Nothing leaves the phone.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun DateHeader(date: LocalDate, onShift: (Long) -> Unit) {
    val formatter = DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.getDefault())
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = { onShift(-1) }) { Text("‹ Prev") }
        Text(
            if (date == LocalDate.now()) "Today" else date.format(formatter),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        TextButton(
            onClick = { onShift(1) },
            enabled = date.isBefore(LocalDate.now()),
        ) { Text("Next ›") }
    }
}

@Composable
private fun SummaryCard(headline: String, paragraph: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(headline, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(paragraph, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun MetricsCard(day: DaySummary) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Numbers", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Metric("Steps", day.health.steps?.let { "%,d".format(Locale.getDefault(), it) })
            Metric("Distance", day.health.distanceMeters?.let { "%.2f km".format(Locale.getDefault(), it / 1000) })
            Metric("Sleep", day.health.sleep?.humanize())
            Metric("Avg heart rate", day.health.averageHeartRate?.let { "$it bpm" })
            Metric("Calories", day.health.activeCalories?.let { "%.0f kcal".format(Locale.getDefault(), it) })
            Metric("Screen time", day.usage.screenTime.takeIf { !it.isZero }?.humanize())
            Metric("Unlocks", day.usage.unlocks.takeIf { it > 0 }?.toString())
            Metric("Meetings", day.calendar.meetingTime.takeIf { !it.isZero }?.humanize())

            day.usage.topApps.take(3).forEach { app ->
                Metric(app.label, app.duration.humanize())
            }
        }
    }
}

@Composable
private fun Metric(label: String, value: String?) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value ?: "—", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun PermissionsCard(
    state: UiState,
    onHealth: () -> Unit,
    onCalendar: () -> Unit,
    onUsage: () -> Unit,
) {
    val missing = !state.healthGranted || !state.calendarGranted || !state.usageGranted
    if (!missing) return

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Connect your data", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

            if (!state.healthGranted) {
                Text(
                    if (state.healthConnectInstalled) {
                        "Steps, sleep and heart rate come from Health Connect. Mirror your Huawei band into it with Health Sync."
                    } else {
                        "Health Connect isn't installed — install it, then mirror your Huawei band into it with Health Sync."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(onClick = onHealth, modifier = Modifier.fillMaxWidth()) {
                    Text(if (state.healthConnectInstalled) "Allow health data" else "Install Health Connect")
                }
            }
            if (!state.calendarGranted) {
                Button(onClick = onCalendar, modifier = Modifier.fillMaxWidth()) { Text("Allow calendar") }
            }
            if (!state.usageGranted) {
                Button(onClick = onUsage, modifier = Modifier.fillMaxWidth()) {
                    Text("Allow usage access (screen time)")
                }
            }
        }
    }
}
