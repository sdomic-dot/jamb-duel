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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

data class JambMatch(
    val id: String = UUID.randomUUID().toString(),
    val dateIso: String,
    val p1Score: Int,
    val p2Score: Int
)

data class DeletionLogEntry(
    val id: String,
    val deletedBy: String,
    val deletedAtTimestamp: Long,
    val deletedAtFormatted: String,
    val matchDateIso: String,
    val p1Name: String,
    val p2Name: String,
    val p1Score: Int,
    val p2Score: Int
)

data class RivalryStats(
    val currentStreakLabel: String,
    val p1Streak: Int,
    val p2Streak: Int,
    val last5Form: List<String>,
    val avgDiff: Int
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

enum class SortColumn {
    DATE,
    P1,
    P2,
    DIFF
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val db = FirebaseFirestore.getInstance()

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
                    JambDuelScreen(db = db)
                }
            }
        }
    }
}

private fun calculateRivalryStats(
    matches: List<JambMatch>,
    nameA: String,
    nameB: String
): RivalryStats? {
    if (matches.isEmpty()) return null

    val ordered = matches.sortedByDescending { it.dateIso }

    var p1Streak = 0
    var p2Streak = 0
    var streakOwner: Int? = null

    for (m in ordered) {
        val winner = when {
            m.p1Score > m.p2Score -> 1
            m.p2Score > m.p1Score -> 2
            else -> 0
        }
        if (winner == 0) break
        if (streakOwner == null) streakOwner = winner
        if (winner == streakOwner) {
            if (winner == 1) p1Streak++ else p2Streak++
        } else {
            break
        }
    }

    val currentStreakLabel = when {
        p1Streak >= 2 -> "$nameA niz $p1Streak"
        p2Streak >= 2 -> "$nameB niz $p2Streak"
        p1Streak == 1 -> "Zadnja: $nameA"
        p2Streak == 1 -> "Zadnja: $nameB"
        else -> "Izjednačeno"
    }

    val last5Form = ordered.take(5).map { m ->
        when {
            m.p1Score > m.p2Score -> "1"
            m.p2Score > m.p1Score -> "2"
            else -> "N"
        }
    }

    val avgDiff = ordered.map { abs(it.p1Score - it.p2Score) }.average().toInt()

    return RivalryStats(
        currentStreakLabel = currentStreakLabel,
        p1Streak = p1Streak,
        p2Streak = p2Streak,
        last5Form = last5Form,
        avgDiff = avgDiff
    )
}

@Composable
private fun RivalryCard(
    stats: RivalryStats,
    nameA: String,
    nameB: String,
    colorA: Color,
    colorB: Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "Rivalstvo i forma",
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = Color(0xFF4ADE80)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Trenutni niz:", fontSize = 11.sp, color = Color.LightGray)
            Text(
                text = stats.currentStreakLabel,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = when {
                    stats.p1Streak > 0 -> colorA
                    stats.p2Streak > 0 -> colorB
                    else -> Color.LightGray
                }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Zadnjih 5 ($nameA=1, $nameB=2):", fontSize = 11.sp, color = Color.LightGray)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                stats.last5Form.forEach { code ->
                    val col = when (code) {
                        "1" -> colorA
                        "2" -> colorB
                        else -> Color.Gray
                    }
                    Text(
                        text = code,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = col
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Prosječna razlika:", fontSize = 11.sp, color = Color.LightGray)
            Text("${stats.avgDiff}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JambDuelScreen(db: FirebaseFirestore) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("jamb_duel_prefs", Context.MODE_PRIVATE) }

    val p1Color = Color(0xFFF472B6)
    val p2Color = Color(0xFF38BDF8)

    var roomCode by remember {
        mutableStateOf(prefs.getString("room_code", "maja-sasa-jamb") ?: "maja-sasa-jamb")
    }
    var deletePin by remember {
        mutableStateOf(prefs.getString("delete_pin", "1234") ?: "1234")
    }
    var p1Name by remember { mutableStateOf(prefs.getString("p1_name", "Maja") ?: "Maja") }
    var p2Name by remember { mutableStateOf(prefs.getString("p2_name", "Saša") ?: "Saša") }
    var matches by remember { mutableStateOf(loadMatches(prefs.getString("matches_json", "[]") ?: "[]")) }
    var deletionLogs by remember { mutableStateOf<List<DeletionLogEntry>>(emptyList()) }

    var showChartScreen by remember { mutableStateOf(false) }
    var selectedChartRange by remember { mutableStateOf(ChartRange.LAST_10) }
    var showLogsDialog by remember { mutableStateOf(false) }
    var showRivalryCard by remember { mutableStateOf(false) }
    var showResultsCard by remember { mutableStateOf(true) }

    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var p1Input by remember { mutableStateOf("") }
    var p2Input by remember { mutableStateOf("") }

    var selectedPeriod by remember { mutableStateOf(StatsPeriod.ALL) }
    var sortColumn by remember { mutableStateOf(SortColumn.DATE) }
    var sortAscending by remember { mutableStateOf(false) }

    var showEditNamesDialog by remember { mutableStateOf(false) }
    var showRoomDialog by remember { mutableStateOf(false) }
    var matchToDelete by remember { mutableStateOf<JambMatch?>(null) }

    val displayFormatter = remember { DateTimeFormatter.ofPattern("dd.MM.yyyy.") }
    val shortFormatter = remember { DateTimeFormatter.ofPattern("dd.MM.yy.") }
    val logTimestampFormatter = remember { DateTimeFormatter.ofPattern("dd.MM.yyyy. HH:mm") }

    fun toggleSort(column: SortColumn) {
        if (sortColumn == column) {
            sortAscending = !sortAscending
        } else {
            sortColumn = column
            sortAscending = false
        }
    }

    fun sortArrow(column: SortColumn): String {
        if (sortColumn != column) return ""
        return if (sortAscending) " ↑" else " ↓"
    }

    fun matchesCollection(code: String) =
        db.collection("rooms").document(code).collection("matches")

    fun deletionLogsCollection(code: String) =
        db.collection("rooms").document(code).collection("deletion_logs")

    fun roomDoc(code: String) =
        db.collection("rooms").document(code)

    LaunchedEffect(roomCode) {
        val migratedKey = "migrated_$roomCode"
        val localSnapshot = loadMatches(prefs.getString("matches_json", "[]") ?: "[]")
        if (!prefs.getBoolean(migratedKey, false) && localSnapshot.isNotEmpty()) {
            localSnapshot.forEach { m ->
                matchesCollection(roomCode).document(m.id).set(
                    mapOf(
                        "id" to m.id,
                        "dateIso" to m.dateIso,
                        "p1Score" to m.p1Score,
                        "p2Score" to m.p2Score
                    ),
                    SetOptions.merge()
                )
            }
            prefs.edit().putBoolean(migratedKey, true).apply()
        }
    }

    DisposableEffect(roomCode) {
        val roomListener = roomDoc(roomCode).addSnapshotListener { snap, _ ->
            if (snap != null && snap.exists()) {
                val remoteP1 = snap.getString("p1Name")
                val remoteP2 = snap.getString("p2Name")
                val remotePin = snap.getString("deletePin")
                if (!remoteP1.isNullOrBlank()) {
                    p1Name = remoteP1
                    prefs.edit().putString("p1_name", remoteP1).apply()
                }
                if (!remoteP2.isNullOrBlank()) {
                    p2Name = remoteP2
                    prefs.edit().putString("p2_name", remoteP2).apply()
                }
                if (!remotePin.isNullOrBlank()) {
                    deletePin = remotePin
                    prefs.edit().putString("delete_pin", remotePin).apply()
                }
            }
        }

        val matchesListener = matchesCollection(roomCode).addSnapshotListener { snap, _ ->
            if (snap != null) {
                val remoteList = snap.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    val dateIso = doc.getString("dateIso") ?: return@mapNotNull null
                    val s1 = (doc.getLong("p1Score") ?: return@mapNotNull null).toInt()
                    val s2 = (doc.getLong("p2Score") ?: return@mapNotNull null).toInt()
                    JambMatch(id = id, dateIso = dateIso, p1Score = s1, p2Score = s2)
                }.sortedByDescending { it.dateIso }

                if (remoteList.isNotEmpty() || prefs.getBoolean("migrated_$roomCode", false)) {
                    matches = remoteList
                    prefs.edit().putString("matches_json", saveMatches(remoteList)).apply()
                }
            }
        }

        val logsListener = deletionLogsCollection(roomCode).addSnapshotListener { snap, _ ->
            if (snap != null) {
                deletionLogs = snap.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    val deletedBy = doc.getString("deletedBy") ?: return@mapNotNull null
                    val ts = doc.getLong("deletedAtTimestamp") ?: 0L
                    val formatted = doc.getString("deletedAtFormatted") ?: ""
                    val matchDateIso = doc.getString("matchDateIso") ?: ""
                    val logP1Name = doc.getString("p1Name") ?: p1Name
                    val logP2Name = doc.getString("p2Name") ?: p2Name
                    val s1 = (doc.getLong("p1Score") ?: 0L).toInt()
                    val s2 = (doc.getLong("p2Score") ?: 0L).toInt()
                    DeletionLogEntry(
                        id = id,
                        deletedBy = deletedBy,
                        deletedAtTimestamp = ts,
                        deletedAtFormatted = formatted,
                        matchDateIso = matchDateIso,
                        p1Name = logP1Name,
                        p2Name = logP2Name,
                        p1Score = s1,
                        p2Score = s2
                    )
                }.sortedByDescending { it.deletedAtTimestamp }
            }
        }

        onDispose {
            roomListener.remove()
            matchesListener.remove()
            logsListener.remove()
        }
    }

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

    fun addMatchToCloud(newMatch: JambMatch) {
        val updated = (matches + newMatch).sortedByDescending { it.dateIso }
        matches = updated
        prefs.edit().putString("matches_json", saveMatches(updated)).apply()

        matchesCollection(roomCode).document(newMatch.id).set(
            mapOf(
                "id" to newMatch.id,
                "dateIso" to newMatch.dateIso,
                "p1Score" to newMatch.p1Score,
                "p2Score" to newMatch.p2Score
            )
        ).addOnFailureListener {
            Toast.makeText(context, "Spremljeno lokalno — sinkronizirat će se s vezom", Toast.LENGTH_SHORT).show()
        }
    }

    fun deleteMatchWithLog(target: JambMatch, deletedByWho: String) {
        val updated = matches.filterNot { it.id == target.id }
        matches = updated
        prefs.edit().putString("matches_json", saveMatches(updated)).apply()

        val nowMillis = System.currentTimeMillis()
        val nowFormatted = LocalDateTime.now().format(logTimestampFormatter)
        val logId = UUID.randomUUID().toString()

        deletionLogsCollection(roomCode).document(logId).set(
            mapOf(
                "id" to logId,
                "deletedBy" to deletedByWho,
                "deletedAtTimestamp" to nowMillis,
                "deletedAtFormatted" to nowFormatted,
                "matchDateIso" to target.dateIso,
                "p1Name" to p1Name,
                "p2Name" to p2Name,
                "p1Score" to target.p1Score,
                "p2Score" to target.p2Score
            )
        )

        matchesCollection(roomCode).document(target.id).delete()
    }

    val filteredMatches = remember(matches, selectedPeriod) {
        val now = LocalDate.now()
        matches.filter { m ->
            val d = runCatching { LocalDate.parse(m.dateIso) }.getOrNull() ?: return@filter false
            when (selectedPeriod) {
                StatsPeriod.WEEK -> ChronoUnit.DAYS.between(d, now) in 0..6
                StatsPeriod.MONTH -> d.year == now.year && d.month == now.month
                StatsPeriod.YEAR -> d.year == now.year
                StatsPeriod.ALL -> true
            }
        }
    }

    val sortedMatches = remember(filteredMatches, sortColumn, sortAscending) {
        val comparator: Comparator<JambMatch> = when (sortColumn) {
            SortColumn.DATE -> compareBy<JambMatch> { it.dateIso }.thenBy { it.id }
            SortColumn.P1 -> compareBy<JambMatch> { it.p1Score }.thenByDescending { it.dateIso }
            SortColumn.P2 -> compareBy<JambMatch> { it.p2Score }.thenByDescending { it.dateIso }
            SortColumn.DIFF -> compareBy<JambMatch> { abs(it.p1Score - it.p2Score) }.thenByDescending { it.dateIso }
        }
        if (sortAscending) filteredMatches.sortedWith(comparator) else filteredMatches.sortedWith(comparator.reversed())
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
    val p1Min = filteredMatches.minOfOrNull { it.p1Score } ?: 0
    val p2Min = filteredMatches.minOfOrNull { it.p2Score } ?: 0

    val bestCombinedMatch = remember(filteredMatches) {
        filteredMatches.maxByOrNull { it.p1Score + it.p2Score }
    }
    val maxCombinedScore = bestCombinedMatch?.let { it.p1Score + it.p2Score } ?: 0
    val maxCombinedColor = when {
        bestCombinedMatch == null -> Color(0xFFFBBF24)
        bestCombinedMatch.p1Score > bestCombinedMatch.p2Score -> p1Color
        bestCombinedMatch.p2Score > bestCombinedMatch.p1Score -> p2Color
        else -> Color.LightGray
    }
    val maxCombinedDetails = bestCombinedMatch?.let { m ->
        val d = runCatching { LocalDate.parse(m.dateIso).format(shortFormatter) }.getOrDefault(m.dateIso)
        val who = when {
            m.p1Score > m.p2Score -> p1Name
            m.p2Score > m.p1Score -> p2Name
            else -> "Neriješeno"
        }
        "$maxCombinedScore ($who, ${m.p1Score}:${m.p2Score}, $d)"
    } ?: "-"

    val lowestCombinedMatch = remember(filteredMatches) {
        filteredMatches.minByOrNull { it.p1Score + it.p2Score }
    }
    val minCombinedScore = lowestCombinedMatch?.let { it.p1Score + it.p2Score } ?: 0
    val minCombinedColor = when {
        lowestCombinedMatch == null -> Color(0xFF38BDF8)
        lowestCombinedMatch.p1Score > lowestCombinedMatch.p2Score -> p1Color
        lowestCombinedMatch.p2Score > lowestCombinedMatch.p1Score -> p2Color
        else -> Color.LightGray
    }
    val minCombinedDetails = lowestCombinedMatch?.let { m ->
        val d = runCatching { LocalDate.parse(m.dateIso).format(shortFormatter) }.getOrDefault(m.dateIso)
        val who = when {
            m.p1Score > m.p2Score -> p1Name
            m.p2Score > m.p1Score -> p2Name
            else -> "Neriješeno"
        }
        "$minCombinedScore ($who, ${m.p1Score}:${m.p2Score}, $d)"
    } ?: "-"

    val maxDiffMatch = remember(filteredMatches) {
        filteredMatches.maxByOrNull { abs(it.p1Score - it.p2Score) }
    }
    val maxDiffColor = when {
        maxDiffMatch == null -> Color.LightGray
        maxDiffMatch.p1Score > maxDiffMatch.p2Score -> p1Color
        maxDiffMatch.p2Score > maxDiffMatch.p1Score -> p2Color
        else -> Color.LightGray
    }
    val maxDiffDetails = maxDiffMatch?.let { m ->
        val d = runCatching { LocalDate.parse(m.dateIso).format(shortFormatter) }.getOrDefault(m.dateIso)
        val diff = abs(m.p1Score - m.p2Score)
        val who = when {
            m.p1Score > m.p2Score -> p1Name
            m.p2Score > m.p1Score -> p2Name
            else -> "Neriješeno"
        }
        "+$diff ($who, ${m.p1Score}:${m.p2Score}, $d)"
    } ?: "-"

    val minDiffMatch = remember(filteredMatches) {
        filteredMatches.minByOrNull { abs(it.p1Score - it.p2Score) }
    }
    val minDiffColor = when {
        minDiffMatch == null -> Color.LightGray
        minDiffMatch.p1Score > minDiffMatch.p2Score -> p1Color
        minDiffMatch.p2Score > minDiffMatch.p1Score -> p2Color
        else -> Color.LightGray
    }
    val minDiffValue = minDiffMatch?.let { abs(it.p1Score - it.p2Score) } ?: 0
    val minDiffDetails = minDiffMatch?.let { m ->
        val d = runCatching { LocalDate.parse(m.dateIso).format(shortFormatter) }.getOrDefault(m.dateIso)
        val diff = abs(m.p1Score - m.p2Score)
        val who = when {
            m.p1Score > m.p2Score -> p1Name
            m.p2Score > m.p1Score -> p2Name
            else -> "Neriješeno"
        }
        "$diff ($who, ${m.p1Score}:${m.p2Score}, $d)"
    } ?: "-"

    val rivalryStats = remember(filteredMatches, p1Name, p2Name) {
        calculateRivalryStats(filteredMatches, nameA = p1Name, nameB = p2Name)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Jamb Duel", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF1E293B),
                    titleContentColor = Color.White
                ),
                actions = {
                    IconButton(onClick = { showLogsDialog = true }) {
                        Icon(Icons.Default.History, contentDescription = "Log", tint = Color(0xFFF87171))
                    }
                    IconButton(onClick = { showRoomDialog = true }) {
                        Icon(Icons.Default.CloudSync, contentDescription = "Sinkronizacija", tint = Color(0xFF4ADE80))
                    }
                    IconButton(onClick = { showChartScreen = true }) {
                        Icon(Icons.AutoMirrored.Filled.ShowChart, contentDescription = "Grafikon", tint = Color(0xFFFBBF24))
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
                        Toast.makeText(context, "Tablica kopirana", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Kopiraj", tint = Color(0xFF38BDF8))
                    }
                    IconButton(onClick = { showEditNamesDialog = true }) {
                        Icon(Icons.Default.Edit, contentDescription = "Imena", tint = Color(0xFF4ADE80))
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .background(Color(0xFF0F172A))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Spacer(modifier = Modifier.height(44.dp))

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
                    }
                }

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
                                        addMatchToCloud(
                                            JambMatch(
                                                dateIso = selectedDate.toString(),
                                                p1Score = s1,
                                                p2Score = s2
                                            )
                                        )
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

                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(if (showResultsCard) 1f else 0f, fill = false)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF334155))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Datum${sortArrow(SortColumn.DATE)}",
                                modifier = Modifier
                                    .weight(1.2f)
                                    .clickable { toggleSort(SortColumn.DATE) },
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = if (sortColumn == SortColumn.DATE) Color(0xFF4ADE80) else Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = "$p1Name${sortArrow(SortColumn.P1)}",
                                modifier = Modifier
                                    .weight(0.9f)
                                    .clickable { toggleSort(SortColumn.P1) },
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                color = p1Color,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = "$p2Name${sortArrow(SortColumn.P2)}",
                                modifier = Modifier
                                    .weight(0.9f)
                                    .clickable { toggleSort(SortColumn.P2) },
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                color = p2Color,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = "Razlika${sortArrow(SortColumn.DIFF)}",
                                modifier = Modifier
                                    .weight(1.1f)
                                    .clickable { toggleSort(SortColumn.DIFF) },
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                textAlign = TextAlign.End,
                                color = if (sortColumn == SortColumn.DIFF) Color(0xFF4ADE80) else Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                            Box(
                                modifier = Modifier
                                    .width(32.dp)
                                    .clickable { showResultsCard = !showResultsCard },
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Text(
                                    text = if (showResultsCard) "▲" else "▼",
                                    fontSize = 12.sp,
                                    color = Color(0xFF38BDF8)
                                )
                            }
                        }

                        if (showResultsCard) {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentPadding = PaddingValues(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(sortedMatches, key = { it.id }) { match ->
                                    val dateText = runCatching { LocalDate.parse(match.dateIso).format(shortFormatter) }.getOrDefault(match.dateIso)
                                    val p1Won = match.p1Score > match.p2Score
                                    val p2Won = match.p2Score > match.p1Score
                                    val diff = abs(match.p1Score - match.p2Score)

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0xFF0F172A), RoundedCornerShape(6.dp))
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(dateText, modifier = Modifier.weight(1.2f), fontSize = 13.sp, color = Color.LightGray)
                                        Text(
                                            text = "${match.p1Score}",
                                            modifier = Modifier.weight(0.9f),
                                            textAlign = TextAlign.Center,
                                            fontWeight = if (p1Won) FontWeight.ExtraBold else FontWeight.Normal,
                                            color = if (p1Won) p1Color else Color.White,
                                            fontSize = 15.sp
                                        )
                                        Text(
                                            text = "${match.p2Score}",
                                            modifier = Modifier.weight(0.9f),
                                            textAlign = TextAlign.Center,
                                            fontWeight = if (p2Won) FontWeight.ExtraBold else FontWeight.Normal,
                                            color = if (p2Won) p2Color else Color.White,
                                            fontSize = 15.sp
                                        )
                                        Text(
                                            text = if (diff == 0) "0" else "+$diff",
                                            modifier = Modifier.weight(1.1f),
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
                }
            }

            if (showRivalryCard) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xCC0F172A))
                        .clickable { showRivalryCard = false }
                )
            }

            rivalryStats?.let { stats ->
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = Color(0xFF1E293B),
                        shape = RoundedCornerShape(10.dp),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showRivalryCard = !showRivalryCard }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Rivalstvo i forma · ${stats.currentStreakLabel} · Zbroj: $minCombinedScore–$maxCombinedScore · Min razlika: $minDiffValue",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF4ADE80),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (showRivalryCard) "▲" else "▼",
                                fontSize = 12.sp,
                                color = Color(0xFF38BDF8)
                            )
                        }
                    }

                    if (showRivalryCard) {
                        BackHandler { showRivalryCard = false }
                        val rivalryScrollState = rememberScrollState()
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(12.dp),
                            shadowElevation = 12.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 600.dp)
                                .clickable(enabled = false) {}
                        ) {
                            Column(
                                modifier = Modifier
                                    .verticalScroll(rivalryScrollState)
                                    .padding(bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                RivalryCard(
                                    stats = stats,
                                    nameA = p1Name,
                                    nameB = p2Name,
                                    colorA = p1Color,
                                    colorB = p2Color
                                )
                                HorizontalDivider(
                                    color = Color(0xFF334155),
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Ukupno bodova:", fontSize = 11.sp, color = Color.LightGray, maxLines = 1, softWrap = false)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("$p1Total", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p1Color)
                                        Text(":", fontSize = 11.sp, color = Color.Gray)
                                        Text("$p2Total", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p2Color)
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Prosjek po partiji:", fontSize = 11.sp, color = Color.LightGray, maxLines = 1, softWrap = false)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("$p1Avg", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p1Color)
                                        Text(":", fontSize = 11.sp, color = Color.Gray)
                                        Text("$p2Avg", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p2Color)
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Najveći rezultat:", fontSize = 11.sp, color = Color.LightGray, maxLines = 1, softWrap = false)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("$p1Max", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p1Color)
                                        Text(":", fontSize = 11.sp, color = Color.Gray)
                                        Text("$p2Max", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p2Color)
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Najmanji rezultat:", fontSize = 11.sp, color = Color.LightGray, maxLines = 1, softWrap = false)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("$p1Min", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p1Color)
                                        Text(":", fontSize = 11.sp, color = Color.Gray)
                                        Text("$p2Min", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p2Color)
                                    }
                                }
                                HorizontalDivider(
                                    color = Color(0xFF334155),
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Najmanji zbroj:",
                                        fontSize = 11.sp,
                                        color = Color.LightGray,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(end = 8.dp)
                                    )
                                    Text(
                                        text = minCombinedDetails,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = minCombinedColor,
                                        textAlign = TextAlign.End,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Najveći zbroj:",
                                        fontSize = 11.sp,
                                        color = Color.LightGray,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(end = 8.dp)
                                    )
                                    Text(
                                        text = maxCombinedDetails,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = maxCombinedColor,
                                        textAlign = TextAlign.End,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Max razlika:",
                                        fontSize = 11.sp,
                                        color = Color.LightGray,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(end = 6.dp)
                                    )
                                    Text(
                                        text = maxDiffDetails,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = maxDiffColor,
                                        textAlign = TextAlign.End,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Min razlika:",
                                        fontSize = 11.sp,
                                        color = Color.LightGray,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(end = 6.dp)
                                    )
                                    Text(
                                        text = minDiffDetails,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = minDiffColor,
                                        textAlign = TextAlign.End,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLogsDialog) {
        AlertDialog(
            onDismissRequest = { showLogsDialog = false },
            title = { Text("Zapisnik brisanja (${deletionLogs.size})") },
            text = {
                if (deletionLogs.isEmpty()) {
                    Text("Nema obrisanih partija u zapisniku.", color = Color.LightGray, fontSize = 14.sp)
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(deletionLogs, key = { it.id }) { entry ->
                            val mDate = runCatching { LocalDate.parse(entry.matchDateIso).format(displayFormatter) }.getOrDefault(entry.matchDateIso)
                            Column(
                                modifier = Modifier.fillMaxWidth().background(Color(0xFF0F172A), RoundedCornerShape(8.dp)).padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text("Obrisao: ${entry.deletedBy}", fontWeight = FontWeight.Bold, color = Color(0xFFF87171), fontSize = 13.sp)
                                Text("Kada: ${entry.deletedAtFormatted}", color = Color.LightGray, fontSize = 12.sp)
                                Text("Partija ($mDate): ${entry.p1Name} ${entry.p1Score} : ${entry.p2Score} ${entry.p2Name}", color = Color.White, fontSize = 13.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLogsDialog = false }) { Text("Zatvori") } }
        )
    }

    if (showRoomDialog) {
        var tempCode by remember { mutableStateOf(roomCode) }
        var tempPin by remember { mutableStateOf(deletePin) }
        AlertDialog(
            onDismissRequest = { showRoomDialog = false },
            title = { Text("Sinkronizacija i šifra") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = tempCode, onValueChange = { tempCode = it.lowercase(Locale.ROOT).replace(" ", "-") }, label = { Text("Kod sobe") }, singleLine = true)
                    OutlinedTextField(value = tempPin, onValueChange = { if (it.length <= 12) tempPin = it.trim() }, label = { Text("Šifra za brisanje") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cleanedCode = tempCode.trim()
                    val cleanedPin = tempPin.trim()
                    if (cleanedCode.isNotBlank() && cleanedPin.length >= 3) {
                        roomCode = cleanedCode
                        deletePin = cleanedPin
                        prefs.edit().putString("room_code", cleanedCode).putString("delete_pin", cleanedPin).apply()
                        roomDoc(cleanedCode).set(mapOf("deletePin" to cleanedPin), SetOptions.merge())
                        showRoomDialog = false
                    }
                }) { Text("Spremi") }
            },
            dismissButton = { TextButton(onClick = { showRoomDialog = false }) { Text("Odustani") } }
        )
    }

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
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Odustani") } }
        ) { DatePicker(state = datePickerState) }
    }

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
                        roomDoc(roomCode).set(mapOf("p1Name" to p1Name, "p2Name" to p2Name), SetOptions.merge())
                    }
                    showEditNamesDialog = false
                }) { Text("Spremi") }
            },
            dismissButton = { TextButton(onClick = { showEditNamesDialog = false }) { Text("Odustani") } }
        )
    }

    matchToDelete?.let { target ->
        var selectedDeleter by remember { mutableStateOf(p2Name) }
        var pinAttempt by remember { mutableStateOf("") }
        var pinError by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { matchToDelete = null },
            title = { Text("Brisanje partije (${target.p1Score} : ${target.p2Score})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = selectedDeleter == p1Name, onClick = { selectedDeleter = p1Name }, label = { Text(p1Name, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }, modifier = Modifier.weight(1f))
                        FilterChip(selected = selectedDeleter == p2Name, onClick = { selectedDeleter = p2Name }, label = { Text(p2Name, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(
                        value = pinAttempt,
                        onValueChange = { pinAttempt = it; pinError = false },
                        label = { Text("Šifra") },
                        visualTransformation = PasswordVisualTransformation(),
                        isError = pinError,
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (pinAttempt.trim() == deletePin) {
                        deleteMatchWithLog(target, selectedDeleter)
                        matchToDelete = null
                    } else {
                        pinError = true
                    }
                }) { Text("Obriši", color = Color(0xFFEF4444)) }
            },
            dismissButton = { TextButton(onClick = { matchToDelete = null }) { Text("Odustani") } }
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
    val chartMatches = remember(matches, selectedRange) { matches.take(selectedRange.count).reversed() }
    val shortFormatter = remember { DateTimeFormatter.ofPattern("dd.MM.") }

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
                    IconButton(onClick = {
                        if (chartMatches.size >= 2) {
                            exportAndShareChart(context, chartMatches, p1Name, p2Name, p1Color, p2Color, selectedRange.label)
                        }
                    }) {
                        Icon(Icons.Default.Share, contentDescription = "Izvezi", tint = Color(0xFF4ADE80))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF1E293B), titleContentColor = Color.White)
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ChartRange.entries.forEach { range ->
                    FilterChip(
                        selected = selectedRange == range,
                        onClick = { onSelectRange(range) },
                        label = { Text(range.label, fontSize = 12.sp, maxLines = 1, softWrap = false, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().weight(1f)) {
                if (chartMatches.size < 2) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Unesi barem 2 partije.", color = Color.LightGray) }
                } else {
                    val allScores = chartMatches.flatMap { listOf(it.p1Score, it.p2Score) }
                    val minVal = (((allScores.minOrNull() ?: 0) - 50).coerceAtLeast(0) / 50) * 50
                    val maxVal = ((((allScores.maxOrNull() ?: 1000) + 50) / 50) + 1) * 50
                    val rangeSpan = (maxVal - minVal).coerceAtLeast(100)
                    val firstDate = runCatching { LocalDate.parse(chartMatches.first().dateIso).format(shortFormatter) }.getOrDefault("")
                    val lastDate = runCatching { LocalDate.parse(chartMatches.last().dateIso).format(shortFormatter) }.getOrDefault("")

                    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
                        Canvas(modifier = Modifier.fillMaxWidth().weight(1f)) {
                            val w = size.width
                            val h = size.height
                            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                            listOf(0f, 0.5f, 1f).forEach { r ->
                                drawLine(Color(0xFF334155), Offset(0f, h * r), Offset(w, h * r), strokeWidth = 1.dp.toPx(), pathEffect = dash)
                            }
                            val stepX = w / (chartMatches.size - 1).coerceAtLeast(1)
                            val p1Path = Path()
                            val p2Path = Path()
                            chartMatches.forEachIndexed { idx, m ->
                                val x = idx * stepX
                                val y1 = h - ((m.p1Score - minVal).toFloat() / rangeSpan) * h
                                val y2 = h - ((m.p2Score - minVal).toFloat() / rangeSpan) * h
                                if (idx == 0) { p1Path.moveTo(x, y1); p2Path.moveTo(x, y2) } else { p1Path.lineTo(x, y1); p2Path.lineTo(x, y2) }
                            }
                            drawPath(p1Path, p1Color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                            drawPath(p2Path, p2Color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                        Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(firstDate, fontSize = 11.sp, color = Color.Gray)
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
    p1Color: Color,
    p2Color: Color,
    rangeLabel: String
) {
    runCatching {
        val width = 1200
        val height = 800
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        canvas.drawColor(android.graphics.Color.parseColor("#0F172A"))

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 40f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("Jamb Duel — $rangeLabel ($p1Name vs $p2Name)", 70f, 100f, titlePaint)

        val allScores = chartMatches.flatMap { listOf(it.p1Score, it.p2Score) }
        val minVal = (((allScores.minOrNull() ?: 0) - 50).coerceAtLeast(0) / 50) * 50
        val maxVal = ((((allScores.maxOrNull() ?: 1000) + 50) / 50) + 1) * 50
        val rangeSpan = (maxVal - minVal).coerceAtLeast(100)

        val chartLeft = 140f
        val chartTop = 180f
        val chartRight = width - 80f
        val chartBottom = height - 100f
        val chartW = chartRight - chartLeft
        val chartH = chartBottom - chartTop
        val stepX = chartW / (chartMatches.size - 1).coerceAtLeast(1)

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#334155")
            strokeWidth = 2f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(14f, 14f), 0f)
        }
        listOf(0f, 0.5f, 1f).forEach { r ->
            val y = chartTop + chartH * r
            canvas.drawLine(chartLeft, y, chartRight, y, gridPaint)
        }

        val p1Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p1Color.toArgb(); strokeWidth = 6f; style = Paint.Style.STROKE }
        val p2Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p2Color.toArgb(); strokeWidth = 6f; style = Paint.Style.STROKE }
        val p1Path = android.graphics.Path()
        val p2Path = android.graphics.Path()
        chartMatches.forEachIndexed { idx, m ->
            val x = chartLeft + idx * stepX
            val y1 = chartBottom - ((m.p1Score - minVal).toFloat() / rangeSpan) * chartH
            val y2 = chartBottom - ((m.p2Score - minVal).toFloat() / rangeSpan) * chartH
            if (idx == 0) { p1Path.moveTo(x, y1); p2Path.moveTo(x, y2) } else { p1Path.lineTo(x, y1); p2Path.lineTo(x, y2) }
        }
        canvas.drawPath(p1Path, p1Paint)
        canvas.drawPath(p2Path, p2Paint)

        val dir = File(context.cacheDir, "charts").apply { mkdirs() }
        val file = File(dir, "jamb_duel_grafikon.png")
        FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Izvezi grafikon"))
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
