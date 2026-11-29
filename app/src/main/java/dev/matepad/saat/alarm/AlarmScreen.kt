package dev.matepad.saat.alarm

import android.app.TimePickerDialog
import android.widget.Toast
import androidx.compose.foundation.layout.*
import android.content.SharedPreferences
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.ZonedDateTime

@Composable
fun AlarmScreen() {
    val context = LocalContext.current
    val device = remember { AlarmDevice(context) }
    var alarms by remember { mutableStateOf(device.store.all()) }
    var editing by remember { mutableStateOf<AlarmEntry?>(null) }
    var editMode by remember { mutableStateOf(false) }
    fun refresh() { alarms = device.store.all().sortedWith(compareBy({ it.hour }, { it.minute })) }
    DisposableEffect(device) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key -> if (key == "entries") refresh() }
        device.store.prefs.registerOnSharedPreferenceChangeListener(listener)
        refresh()
        onDispose { device.store.prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    fun saveAlarm(a: AlarmEntry) {
        val old = device.store.get(a.id)
        if (old != null) device.cancel(old)
        val clean = a.copy(target = 0, ringing = 0, snoozeAt = 0, oneShotDate = "")
        val ok = if (clean.enabled) device.schedule(clean, clean.next(ZonedDateTime.now())) else device.store.put(clean)
        if (!ok) {
            device.store.put(clean.copy(enabled = false, target = 0))
            Toast.makeText(context, "Alarm kurulamadı. Kesin alarm, bildirim ve tam ekran izinlerini kontrol edin.", Toast.LENGTH_LONG).show()
        }
        device.dismiss(clean.id)
        refresh()
    }
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { editMode = !editMode }) { Text(if (editMode) "Bitti" else "Düzenle") }
            Text("Alarmlar", style = MaterialTheme.typography.headlineMedium)
            TextButton(onClick = { editing = AlarmEntry() }) { Text("+", style = MaterialTheme.typography.headlineMedium) }
        }
        if (!device.ready()) TextButton(onClick = { try { context.startActivity(device.settings()) } catch (_: Exception) { Toast.makeText(context, "İzin ayarları açılamadı", Toast.LENGTH_SHORT).show() } }) { Text("Alarm izinlerini aç") }
        LazyVerticalGrid(columns = GridCells.Adaptive(280.dp), modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(alarms, key = { it.id }) { alarm ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text("%02d:%02d".format(alarm.hour, alarm.minute), style = MaterialTheme.typography.headlineMedium)
                            Text(alarm.label + " · " + if (alarm.days.isEmpty()) "Bir kez" else alarm.days.sortedBy { it.value }.joinToString(" ") { dayName(it) })
                            if (alarm.ringing > 0L) Text("Çalıyor", color = MaterialTheme.colorScheme.primary)
                            else if (alarm.snoozeAt > 0L) Text("Ertelendi", color = MaterialTheme.colorScheme.primary)
                        }
                        if (editMode) {
                            TextButton(onClick = { editing = alarm }) { Text("Düzenle") }
                            TextButton(onClick = { device.cancel(alarm); device.store.save(device.store.all().filterNot { it.id == alarm.id }); device.dismiss(alarm.id); refresh() }) { Text("Sil") }
                        }
                        Switch(checked = alarm.enabled || alarm.ringing > 0L,
                            onCheckedChange = { saveAlarm(alarm.copy(enabled = it)) })
                    }
                }
            }
        }
    }
    editing?.let { original ->
        var hour by remember(original.id) { mutableIntStateOf(original.hour) }
        var minute by remember(original.id) { mutableIntStateOf(original.minute) }
        var label by remember(original.id) { mutableStateOf(original.label) }
        var days by remember(original.id) { mutableStateOf(original.days) }
        AlertDialog(onDismissRequest = { editing = null }, title = { Text("Alarmı düzenle") }, text = {
            Column {
                TextButton(onClick = { TimePickerDialog(context, { _, h, m -> hour = h; minute = m }, hour, minute, true).show() }) { Text("%02d:%02d — Saat seç".format(hour, minute)) }
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Etiket") }, singleLine = true)
                Text("Tekrar (seçilmezse bir kez)")
                Row { DayOfWeek.entries.forEach { day -> TextButton(onClick = { days = if (day in days) days - day else days + day }, contentPadding = PaddingValues(3.dp), modifier = Modifier.weight(1f)) { Text(if (day in days) "[${dayName(day)}]" else dayName(day)) } } }
            }
        }, confirmButton = { TextButton(onClick = { saveAlarm(original.copy(hour = hour, minute = minute, label = label.ifBlank { "Alarm" }, days = days, enabled = true)); editing = null }) { Text("Kaydet") } }, dismissButton = { TextButton(onClick = { editing = null }) { Text("İptal") } })
    }
}

private fun dayName(day: DayOfWeek) = when (day) {
    DayOfWeek.MONDAY -> "Pt"; DayOfWeek.TUESDAY -> "Sa"; DayOfWeek.WEDNESDAY -> "Ça"; DayOfWeek.THURSDAY -> "Pe"; DayOfWeek.FRIDAY -> "Cu"; DayOfWeek.SATURDAY -> "Ct"; DayOfWeek.SUNDAY -> "Pz"
}
