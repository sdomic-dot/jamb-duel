package hr.jamb.duel

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.Locale
import java.util.UUID

data class JambMatch(
    val id: String = UUID.randomUUID().toString(),
    val dateIso: String,
    val p1Score: Int,
    val p2Score: Int
)

enum class StatsPeriod(val label: String) {
    WEEK("Tjedan"),
    MONTH("Mjesec"),
    YEAR("Godina"),
    ALL("Ukupno")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val darkColors = darkColorScheme(
                primary = Color(0xFF4ADE80),
                onPrimary = Color(0xFF052E16),
                secondary = Color(0xFF38BDF8),
                background = Color(0xFF0F172A),
                surface = Color(0xFF1E293B),
                onBackground = Color(0xFFF8FAFC),
                onSurface = Color(0xFFF8FAFC)
            )
            MaterialTheme(colorScheme = darkColors) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    JambDuelScreen()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JambDuelScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("jamb_duel_prefs", Context.MODE_PRIVATE) }

    val p1Color = Color(0xFFF472B6) // Maja - roza
    val p2Color = Color(0xFF38BDF8) // Saša - plava

    var p1Name by remember { mutableStateOf(prefs.getString("p1_name", "Maja") ?: "Maja") }
    var p2Name by remember { mutableStateOf(prefs.getString("p2_name", "Saša") ?: "Saša") }
    var matches by remember { mutableStateOf(loadMatches(prefs.getString("matches_json", "[]") ?: "[]")) }

    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var p1Input by remember { mutableStateOf("") }
    var p2Input by remember { mutableStateOf("") }

    var selectedPeriod by remember { mutableStateOf(StatsPeriod.ALL) }
    var showEditNamesDialog by remember { mutableStateOf(false) }
    var matchToDelete by remember { mutableStateOf<JambMatch?>(null) }

    val displayFormatter = remember { DateTimeFormatter.ofPattern("dd.MM.yyyy.") }
    val shortFormatter = remember { DateTimeFormatter.ofPattern("dd.MM.yy.") }

    fun persistMatches(updated: List<JambMatch>) {
        val sorted = updated.sortedByDescending { it.dateIso }
        matches = sorted
        prefs.edit().putString("matches_json", saveMatches(sorted)).apply()
    }

    val filteredMatches = remember(matches, selectedPeriod) {
        val now = LocalDate.now()
        val weekFields = WeekFields.of(Locale("hr", "HR"))
        matches.filter { m ->
            val d = runCatching { LocalDate.parse(m.dateIso) }.getOrNull() ?: return@filter false
            when (selectedPeriod) {
                StatsPeriod.WEEK -> d.year == now.year && d.get(weekFields.weekOfWeekBasedYear()) == now.get(weekFields.weekOfWeekBasedYear())
                StatsPeriod.MONTH -> d.year == now.year && d.month == now.month
                StatsPeriod.YEAR -> d.year == now.year
                StatsPeriod.ALL -> true
            }
        }
    }

    val p1Wins = filteredMatches.count { it.p1Score > it.p2Score }
    val p2Wins = filteredMatches.count { it.p2Score > it.p1Score }
    val draws = filteredMatches.count { it.p1Score == it.p2Score }
    val p1Total = filteredMatches.sumOf { it.p1Score }
    val p2Total = filteredMatches.sumOf { it.p2Score }
    val p1Avg = if (filteredMatches.isNotEmpty()) p1Total / filteredMatches.size else 0
    val p2Avg = if (filteredMatches.isNotEmpty()) p2Total / filteredMatches.size else 0
    val p1Max = filteredMatches.maxOfOrNull { it.p1Score } ?: 0
    val p2Max = filteredMatches.maxOfOrNull { it.p2Score } ?: 0

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Jamb Duel", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF1E293B),
                    titleContentColor = Color.White
                ),
                actions = {
                    IconButton(onClick = {
                        val sb = StringBuilder()
                        sb.appendLine("Datum\t$p1Name\t$p2Name\tRazlika")
                        matches.forEach { m ->
                            val d = runCatching { LocalDate.parse(m.dateIso).format(displayFormatter) }.getOrDefault(m.dateIso)
                            val diff = m.p1Score - m.p2Score
                            sb.appendLine("$d\t${m.p1Score}\t${m.p2Score}\t$diff")
                        }
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Jamb Rezultati", sb.toString()))
                        Toast.makeText(context, "Tablica kopirana (spremno za Excel)", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Kopiraj za Excel", tint = Color(0xFF38BDF8))
                    }
                    IconButton(onClick = { showEditNamesDialog = true }) {
                        Icon(Icons.Default.Edit, contentDescription = "Promijeni imena", tint = Color(0xFF4ADE80))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // KARTICA STATISTIKE
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StatsPeriod.entries.forEach { period ->
                            FilterChip(
                                selected = selectedPeriod == period,
                                onClick = { selectedPeriod = period },
                                label = {
                                    Text(
                                        text = period.label,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Visible,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(p1Name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = p1Color)
                            Text("$p1Wins", fontWeight = FontWeight.ExtraBold, fontSize = 28.sp)
                            Text("pobjeda", fontSize = 11.sp, color = Color.Gray)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("PARTIJA: ${filteredMatches.size}", fontSize = 11.sp, color = Color.LightGray)
                            Text("VS", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFF4ADE80))
                            if (draws > 0) {
                                Text("Neriješeno: $draws", fontSize = 11.sp, color = Color.Gray)
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(p2Name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = p2Color)
                            Text("$p2Wins", fontWeight = FontWeight.ExtraBold, fontSize = 28.sp)
                            Text("pobjeda", fontSize = 11.sp, color = Color.Gray)
                        }
                    }

                    HorizontalDivider(color = Color(0xFF334155))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Ukupno bodova:", fontSize = 12.sp, color = Color.LightGray)
                        Text("$p1Total  :  $p2Total", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Prosjek po partiji:", fontSize = 12.sp, color = Color.LightGray)
                        Text("$p1Avg  :  $p2Avg", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Najbolji rezultat:", fontSize = 12.sp, color = Color.LightGray)
                        Text("$p1Max  :  $p2Max", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // BRZI UNOS NOVOG REDA
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDatePicker = true }
                            .background(Color(0xFF0F172A), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.DateRange, contentDescription = "Datum", tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                            Text(
                                text = "Datum: ${selectedDate.format(displayFormatter)}",
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Text(
                            text = "Promijeni",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF38BDF8),
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = p1Input,
                            onValueChange = { if (it.length <= 5) p1Input = it.filter { c -> c.isDigit() } },
                            label = { Text(p1Name, maxLines = 1, color = p1Color) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = p2Input,
                            onValueChange = { if (it.length <= 5) p2Input = it.filter { c -> c.isDigit() } },
                            label = { Text(p2Name, maxLines = 1, color = p2Color) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val s1 = p1Input.toIntOrNull()
                                val s2 = p2Input.toIntOrNull()
                                if (s1 != null && s2 != null) {
                                    val newMatch = JambMatch(
                                        dateIso = selectedDate.toString(),
                                        p1Score = s1,
                                        p2Score = s2
                                    )
                                    persistMatches(matches + newMatch)
                                    p1Input = ""
                                    p2Input = ""
                                } else {
                                    Toast.makeText(context, "Upiši oba rezultata", Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(56.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Dodaj")
                        }
                    }
                }
            }

            // ZAGLAVLJE TABLICE
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF334155), RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Datum", modifier = Modifier.weight(1.2f), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(p1Name, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center, color = p1Color)
                Text(p2Name, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center, color = p2Color)
                Text("Razlika", modifier = Modifier.weight(0.9f), fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.End)
                Spacer(modifier = Modifier.width(32.dp))
            }

            // REDOVI TABLICE
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(filteredMatches, key = { it.id }) { match ->
                    val dateText = runCatching { LocalDate.parse(match.dateIso).format(shortFormatter) }.getOrDefault(match.dateIso)
                    val p1Won = match.p1Score > match.p2Score
                    val p2Won = match.p2Score > match.p1Score
                    val diff = kotlin.math.abs(match.p1Score - match.p2Score)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1E293B), RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(dateText, modifier = Modifier.weight(1.2f), fontSize = 13.sp, color = Color.LightGray)
                        Text(
                            text = "${match.p1Score}",
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            fontWeight = if (p1Won) FontWeight.ExtraBold else FontWeight.Normal,
                            color = if (p1Won) p1Color else Color.White,
                            fontSize = 15.sp
                        )
                        Text(
                            text = "${match.p2Score}",
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            fontWeight = if (p2Won) FontWeight.ExtraBold else FontWeight.Normal,
                            color = if (p2Won) p2Color else Color.White,
                            fontSize = 15.sp
                        )
                        Text(
                            text = if (diff == 0) "0" else "+$diff",
                            modifier = Modifier.weight(0.9f),
                            textAlign = TextAlign.End,
                            fontSize = 13.sp,
                            color = when {
                                p1Won -> p1Color
                                p2Won -> p2Color
                                else -> Color.Gray
                            }
                        )
                        IconButton(
                            onClick = { matchToDelete = match },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Obriši", tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    // KALENDAR DIALOG
    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDate.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        selectedDate = Instant.ofEpochMilli(millis).atZone(ZoneId.of("UTC")).toLocalDate()
                    }
                    showDatePicker = false
                }) { Text("Odaberi") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Odustani") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // DIJALOG ZA PROMJENU IMENA STUPACA
    if (showEditNamesDialog) {
        var tempP1 by remember { mutableStateOf(p1Name) }
        var tempP2 by remember { mutableStateOf(p2Name) }
        AlertDialog(
            onDismissRequest = { showEditNamesDialog = false },
            title = { Text("Uredi imena stupaca") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = tempP1, onValueChange = { tempP1 = it }, label = { Text("Stupac 1") }, singleLine = true)
                    OutlinedTextField(value = tempP2, onValueChange = { tempP2 = it }, label = { Text("Stupac 2") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (tempP1.isNotBlank() && tempP2.isNotBlank()) {
                        p1Name = tempP1.trim()
                        p2Name = tempP2.trim()
                        prefs.edit().putString("p1_name", p1Name).putString("p2_name", p2Name).apply()
                    }
                    showEditNamesDialog = false
                }) { Text("Spremi") }
            },
            dismissButton = {
                TextButton(onClick = { showEditNamesDialog = false }) { Text("Odustani") }
            }
        )
    }

    // POTVRDA BRISANJA REDA
    matchToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { matchToDelete = null },
            title = { Text("Obrisati partiju?") },
            text = { Text("Jeste li sigurni da želite obrisati unos (${target.p1Score} : ${target.p2Score})?") },
            confirmButton = {
                TextButton(onClick = {
                    persistMatches(matches.filterNot { it.id == target.id })
                    matchToDelete = null
                }) { Text("Obriši", color = Color(0xFFEF4444)) }
            },
            dismissButton = {
                TextButton(onClick = { matchToDelete = null }) { Text("Odustani") }
            }
        )
    }
}

private fun saveMatches(list: List<JambMatch>): String {
    val arr = JSONArray()
    list.forEach { m ->
        val obj = JSONObject()
        obj.put("id", m.id)
        obj.put("dateIso", m.dateIso)
        obj.put("p1Score", m.p1Score)
        obj.put("p2Score", m.p2Score)
        arr.put(obj)
    }
    return arr.toString()
}

private fun loadMatches(json: String): List<JambMatch> {
    val result = mutableListOf<JambMatch>()
    runCatching {
        val arr = JSONArray(json)
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            result.add(
                JambMatch(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    dateIso = obj.getString("dateIso"),
                    p1Score = obj.getInt("p1Score"),
                    p2Score = obj.getInt("p2Score")
                )
            )
        }
    }
    return result.sortedByDescending { it.dateIso }
}
