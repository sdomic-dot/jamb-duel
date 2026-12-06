package hr.jamb.duel

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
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

enum class ChartRange(val count: Int, val label: String) {
    LAST_10(10, "Zadnjih 10"),
    LAST_50(50, "Zadnjih 50"),
    LAST_100(100, "Zadnjih 100")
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

    var showChartScreen by remember { mutableStateOf(false) }
    var selectedChartRange by remember { mutableStateOf(ChartRange.LAST_10) }

    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var p1Input by remember { mutableStateOf("") }
    var p2Input by remember { mutableStateOf("") }

    var selectedPeriod by remember { mutableStateOf(StatsPeriod.ALL) }
    var showEditNamesDialog by remember { mutableStateOf(false) }
    var matchToDelete by remember { mutableStateOf<JambMatch?>(null) }

    val displayFormatter = remember { DateTimeFormatter.ofPattern("dd.MM.yyyy.") }
    val shortFormatter = remember { DateTimeFormatter.ofPattern("dd.MM.yy.") }

    if (showChartScreen) {
        BackHandler { showChartScreen = false }
        TrendChartScreen(
            matches = matches,
            p1Name = p1Name,
            p2Name = p2Name,
            p1Color = p1Color,
            p2Color = p2Color,
            selectedRange = selectedChartRange,
            onSelectRange = { selectedChartRange = it },
            onBack = { showChartScreen = false }
        )
        return
    }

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
                    IconButton(onClick = { showChartScreen = true }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ShowChart,
                            contentDescription = "Grafikon trenda",
                            tint = Color(0xFFFBBF24)
                        )
                    }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrendChartScreen(
    matches: List<JambMatch>,
    p1Name: String,
    p2Name: String,
    p1Color: Color,
    p2Color: Color,
    selectedRange: ChartRange,
    onSelectRange: (ChartRange) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val chartMatches = remember(matches, selectedRange) {
        matches.take(selectedRange.count).reversed()
    }
    val shortFormatter = remember { DateTimeFormatter.ofPattern("dd.MM.") }

    val p1Wins = chartMatches.count { it.p1Score > it.p2Score }
    val p2Wins = chartMatches.count { it.p2Score > it.p1Score }
    val p1Avg = if (chartMatches.isNotEmpty()) chartMatches.sumOf { it.p1Score } / chartMatches.size else 0
    val p2Avg = if (chartMatches.isNotEmpty()) chartMatches.sumOf { it.p2Score } / chartMatches.size else 0

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Grafikon trenda", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Natrag", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (chartMatches.size < 2) {
                                Toast.makeText(context, "Potrebne su barem 2 partije za izvoz grafikona", Toast.LENGTH_SHORT).show()
                            } else {
                                exportAndShareChart(
                                    context = context,
                                    chartMatches = chartMatches,
                                    p1Name = p1Name,
                                    p2Name = p2Name,
                                    p1ColorInt = p1Color.toArgb(),
                                    p2ColorInt = p2Color.toArgb(),
                                    rangeLabel = selectedRange.label
                                )
                            }
                        }
                    ) {
                        Icon(
                            Icons.Default.Share,
                            contentDescription = "Izvezi grafikon kao sliku",
                            tint = Color(0xFF4ADE80)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF1E293B),
                    titleContentColor = Color.White
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // IZBORNIK ZADNJIH 10 / 50 / 100
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ChartRange.entries.forEach { range ->
                    FilterChip(
                        selected = selectedRange == range,
                        onClick = { onSelectRange(range) },
                        label = {
                            Text(
                                text = range.label,
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // LEGENDA I SAŽETAK ODABRANOG RASPONA
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(modifier = Modifier.size(10.dp).background(p1Color, CircleShape))
                            Text(p1Name, fontWeight = FontWeight.Bold, color = p1Color, fontSize = 15.sp)
                        }
                        Text("Pobjede: $p1Wins", fontSize = 12.sp, color = Color.LightGray)
                        Text("Prosjek: $p1Avg", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Prikazano", fontSize = 11.sp, color = Color.Gray)
                        Text("${chartMatches.size}", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF4ADE80))
                        Text("partija", fontSize = 11.sp, color = Color.Gray)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(modifier = Modifier.size(10.dp).background(p2Color, CircleShape))
                            Text(p2Name, fontWeight = FontWeight.Bold, color = p2Color, fontSize = 15.sp)
                        }
                        Text("Pobjede: $p2Wins", fontSize = 12.sp, color = Color.LightGray)
                        Text("Prosjek: $p2Avg", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // PODRUČJE GRAFIKONA
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (chartMatches.size < 2) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Unesi barem 2 partije za prikaz linijskog grafikona.",
                            color = Color.LightGray,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                } else {
                    val allScores = chartMatches.flatMap { listOf(it.p1Score, it.p2Score) }
                    val rawMin = allScores.minOrNull() ?: 0
                    val rawMax = allScores.maxOrNull() ?: 1000
                    val minVal = ((rawMin - 50).coerceAtLeast(0) / 50) * 50
                    val maxVal = (((rawMax + 50) / 50) + 1) * 50
                    val rangeSpan = (maxVal - minVal).coerceAtLeast(100)
                    val midVal = minVal + rangeSpan / 2

                    val firstDate = runCatching { LocalDate.parse(chartMatches.first().dateIso).format(shortFormatter) }.getOrDefault("")
                    val lastDate = runCatching { LocalDate.parse(chartMatches.last().dateIso).format(shortFormatter) }.getOrDefault("")

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(modifier = Modifier.weight(1f)) {
                            // Y-OS OZNAKE BODOVA
                            Column(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .padding(end = 8.dp),
                                verticalArrangement = Arrangement.SpaceBetween,
                                horizontalAlignment = Alignment.End
                            ) {
                                Text("$maxVal", fontSize = 11.sp, color = Color.Gray)
                                Text("$midVal", fontSize = 11.sp, color = Color.Gray)
                                Text("$minVal", fontSize = 11.sp, color = Color.Gray)
                            }

                            // LINIJSKI GRAFIKON
                            Canvas(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            ) {
                                val w = size.width
                                val h = size.height
                                val gridColor = Color(0xFF334155)
                                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)

                                listOf(0f, 0.5f, 1f).forEach { ratio ->
                                    val y = h * ratio
                                    drawLine(
                                        color = gridColor,
                                        start = Offset(0f, y),
                                        end = Offset(w, y),
                                        strokeWidth = 1.dp.toPx(),
                                        pathEffect = dashEffect
                                    )
                                }

                                val stepX = w / (chartMatches.size - 1).coerceAtLeast(1)
                                val p1Path = Path()
                                val p2Path = Path()
                                val showDots = chartMatches.size <= 25
                                val strokeWidthPx = if (chartMatches.size <= 25) 3.dp.toPx() else 2.dp.toPx()

                                chartMatches.forEachIndexed { index, m ->
                                    val x = index * stepX
                                    val y1 = h - ((m.p1Score - minVal).toFloat() / rangeSpan) * h
                                    val y2 = h - ((m.p2Score - minVal).toFloat() / rangeSpan) * h

                                    if (index == 0) {
                                        p1Path.moveTo(x, y1)
                                        p2Path.moveTo(x, y2)
                                    } else {
                                        p1Path.lineTo(x, y1)
                                        p2Path.lineTo(x, y2)
                                    }
                                }

                                drawPath(
                                    path = p1Path,
                                    color = p1Color,
                                    style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                                drawPath(
                                    path = p2Path,
                                    color = p2Color,
                                    style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )

                                if (showDots) {
                                    chartMatches.forEachIndexed { index, m ->
                                        val x = index * stepX
                                        val y1 = h - ((m.p1Score - minVal).toFloat() / rangeSpan) * h
                                        val y2 = h - ((m.p2Score - minVal).toFloat() / rangeSpan) * h
                                        drawCircle(color = p1Color, radius = 4.dp.toPx(), center = Offset(x, y1))
                                        drawCircle(color = p2Color, radius = 4.dp.toPx(), center = Offset(x, y2))
                                    }
                                }
                            }
                        }

                        // X-OS DATUMI POČETKA I KRAJA
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 36.dp, top = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(firstDate, fontSize = 11.sp, color = Color.Gray)
                            Text("Kronološki slijed partija →", fontSize = 11.sp, color = Color.Gray)
                            Text(lastDate, fontSize = 11.sp, color = Color.Gray)
                        }
                    }
                }
            }
        }
    }
}

private fun exportAndShareChart(
    context: Context,
    chartMatches: List<JambMatch>,
    p1Name: String,
    p2Name: String,
    p1ColorInt: Int,
    p2ColorInt: Int,
    rangeLabel: String
) {
    runCatching {
        val width = 1200
        val height = 800
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)

        // Pozadina
        canvas.drawColor(android.graphics.Color.parseColor("#0F172A"))

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#1E293B")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(40f, 40f, width - 40f, height - 40f, 28f, 28f, cardPaint)

        // Naslov
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 42f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("Jamb Duel — $rangeLabel (${chartMatches.size} partija)", 80f, 110f, titlePaint)

        // Sažetak rezultata i legenda
        val p1Wins = chartMatches.count { it.p1Score > it.p2Score }
        val p2Wins = chartMatches.count { it.p2Score > it.p1Score }
        val p1Avg = chartMatches.sumOf { it.p1Score } / chartMatches.size
        val p2Avg = chartMatches.sumOf { it.p2Score } / chartMatches.size

        val p1LegendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p1ColorInt
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val p2LegendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p2ColorInt
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawCircle(95f, 160f, 12f, p1LegendPaint)
        canvas.drawText("$p1Name: $p1Wins pobjeda (prosjek $p1Avg)", 120f, 170f, p1LegendPaint)

        canvas.drawCircle(630f, 160f, 12f, p2LegendPaint)
        canvas.drawText("$p2Name: $p2Wins pobjeda (prosjek $p2Avg)", 655f, 170f, p2LegendPaint)

        // Područje grafikona
        val chartLeft = 160f
        val chartTop = 230f
        val chartRight = width - 90f
        val chartBottom = height - 120f
        val chartW = chartRight - chartLeft
        val chartH = chartBottom - chartTop

        val allScores = chartMatches.flatMap { listOf(it.p1Score, it.p2Score) }
        val rawMin = allScores.minOrNull() ?: 0
        val rawMax = allScores.maxOrNull() ?: 1000
        val minVal = ((rawMin - 50).coerceAtLeast(0) / 50) * 50
        val maxVal = (((rawMax + 50) / 50) + 1) * 50
        val rangeSpan = (maxVal - minVal).coerceAtLeast(100)
        val midVal = minVal + rangeSpan / 2

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#334155")
            strokeWidth = 2f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(14f, 14f), 0f)
        }
        val axisTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#94A3B8")
            textSize = 24f
            textAlign = Paint.Align.RIGHT
        }

        val yLevels = listOf(0f to maxVal, 0.5f to midVal, 1f to minVal)
        yLevels.forEach { (ratio, labelVal) ->
            val y = chartTop + chartH * ratio
            canvas.drawLine(chartLeft, y, chartRight, y, gridPaint)
            canvas.drawText("$labelVal", chartLeft - 18f, y + 8f, axisTextPaint)
        }

        val stepX = chartW / (chartMatches.size - 1).coerceAtLeast(1)
        val p1LinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p1ColorInt
            strokeWidth = if (chartMatches.size <= 25) 6f else 4f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val p2LinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p2ColorInt
            strokeWidth = if (chartMatches.size <= 25) 6f else 4f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        val p1Path = android.graphics.Path()
        val p2Path = android.graphics.Path()
        chartMatches.forEachIndexed { idx, m ->
            val x = chartLeft + idx * stepX
            val y1 = chartBottom - ((m.p1Score - minVal).toFloat() / rangeSpan) * chartH
            val y2 = chartBottom - ((m.p2Score - minVal).toFloat() / rangeSpan) * chartH
            if (idx == 0) {
                p1Path.moveTo(x, y1)
                p2Path.moveTo(x, y2)
            } else {
                p1Path.lineTo(x, y1)
                p2Path.lineTo(x, y2)
            }
        }
        canvas.drawPath(p1Path, p1LinePaint)
        canvas.drawPath(p2Path, p2LinePaint)

        if (chartMatches.size <= 25) {
            val dot1Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p1ColorInt; style = Paint.Style.FILL }
            val dot2Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p2ColorInt; style = Paint.Style.FILL }
            chartMatches.forEachIndexed { idx, m ->
                val x = chartLeft + idx * stepX
                val y1 = chartBottom - ((m.p1Score - minVal).toFloat() / rangeSpan) * chartH
                val y2 = chartBottom - ((m.p2Score - minVal).toFloat() / rangeSpan) * chartH
                canvas.drawCircle(x, y1, 8f, dot1Paint)
                canvas.drawCircle(x, y2, 8f, dot2Paint)
            }
        }

        // Datumi na X-osi
        val shortFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy.")
        val firstDate = runCatching { LocalDate.parse(chartMatches.first().dateIso).format(shortFmt) }.getOrDefault("")
        val lastDate = runCatching { LocalDate.parse(chartMatches.last().dateIso).format(shortFmt) }.getOrDefault("")

        val xLeftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#94A3B8")
            textSize = 24f
            textAlign = Paint.Align.LEFT
        }
        val xRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#94A3B8")
            textSize = 24f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(firstDate, chartLeft, chartBottom + 45f, xLeftPaint)
        canvas.drawText(lastDate, chartRight, chartBottom + 45f, xRightPaint)

        // Spremanje u cache/charts i dijeljenje putem FileProvidera
        val exportDir = File(context.cacheDir, "charts").apply { mkdirs() }
        val file = File(exportDir, "jamb_duel_grafikon.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Jamb Duel - $rangeLabel")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Izvezi grafikon"))
    }.onFailure {
        Toast.makeText(context, "Greška pri izvozu slike grafikona", Toast.LENGTH_SHORT).show()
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
