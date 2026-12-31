package hr.jamb.duel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

data class RivalryStats(
    val currentStreakLabel: String,
    val p1Streak: Int,
    val p2Streak: Int,
    val last5Form: List<String>,
    val avgDiff: Int,
    val closeWinsA: Int = 0,
    val closeWinsB: Int = 0,
    val bigWinsA: Int = 0,
    val bigWinsB: Int = 0
)

fun calculateRivalryStats(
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

    var closeWinsA = 0
    var closeWinsB = 0
    var bigWinsA = 0
    var bigWinsB = 0

    for (m in ordered) {
        val diff = abs(m.p1Score - m.p2Score)
        when {
            m.p1Score > m.p2Score -> {
                if (diff <= 30) closeWinsA++
                if (diff >= 100) bigWinsA++
            }
            m.p2Score > m.p1Score -> {
                if (diff <= 30) closeWinsB++
                if (diff >= 100) bigWinsB++
            }
        }
    }

    return RivalryStats(
        currentStreakLabel = currentStreakLabel,
        p1Streak = p1Streak,
        p2Streak = p2Streak,
        last5Form = last5Form,
        avgDiff = avgDiff,
        closeWinsA = closeWinsA,
        closeWinsB = closeWinsB,
        bigWinsA = bigWinsA,
        bigWinsB = bigWinsB
    )
}

@Composable
fun RivalryCard(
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
                    Text(code, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = col)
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Tijesne pobjede (≤30):", fontSize = 11.sp, color = Color.LightGray)
            Text("${stats.closeWinsA} : ${stats.closeWinsB}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Uvjerljive (≥100):", fontSize = 11.sp, color = Color.LightGray)
            Text("${stats.bigWinsA} : ${stats.bigWinsB}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}
