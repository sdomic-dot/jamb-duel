package hr.jamb.duel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

data class RivalryStats(
    val totalMatches: Int,
    val winsA: Int,
    val winsB: Int,
    val draws: Int,
    val currentStreakLabel: String,
    val longestStreakA: Int,
    val longestStreakB: Int,
    val avgDiffWhenAWin: Int,
    val avgDiffWhenBWin: Int,
    val closeWinsA: Int,
    val closeWinsB: Int,
    val bigWinsA: Int,
    val bigWinsB: Int,
    val highScoreA: Int,
    val highScoreB: Int,
    val lowScoreA: Int,
    val lowScoreB: Int,
    val biggestWinDiff: Int,
    val biggestWinOwner: String
)

fun calculateRivalryStats(
    matches: List<JambMatch>,
    nameA: String = "Maja",
    nameB: String = "Saša"
): RivalryStats? {
    if (matches.isEmpty()) return null

    // Sortiraj kronološki (isto-datumski zapisi zadržavaju stabilan redoslijed)
    val sorted = matches.sortedBy { it.dateIso }

    var winsA = 0
    var winsB = 0
    var draws = 0

    var curStreakOwner = ""
    var curStreak = 0
    var maxStreakA = 0
    var maxStreakB = 0

    val diffsA = mutableListOf<Int>()
    val diffsB = mutableListOf<Int>()

    var closeWinsA = 0
    var closeWinsB = 0
    var bigWinsA = 0
    var bigWinsB = 0

    var highA = Int.MIN_VALUE
    var highB = Int.MIN_VALUE
    var lowA = Int.MAX_VALUE
    var lowB = Int.MAX_VALUE

    var biggestDiff = 0
    var biggestDiffOwner = "-"

    for (m in sorted) {
        val scoreA = m.p1Score
        val scoreB = m.p2Score
        val diff = abs(scoreA - scoreB)

        if (scoreA > highA) highA = scoreA
        if (scoreB > highB) highB = scoreB
        if (scoreA < lowA) lowA = scoreA
        if (scoreB < lowB) lowB = scoreB

        when {
            scoreA > scoreB -> {
                winsA++
                diffsA.add(diff)
                if (diff < 50) closeWinsA++
                if (diff >= 200) bigWinsA++
                if (diff > biggestDiff) {
                    biggestDiff = diff
                    biggestDiffOwner = nameA
                }
                if (curStreakOwner == nameA) curStreak++ else {
                    curStreakOwner = nameA
                    curStreak = 1
                }
                if (curStreak > maxStreakA) maxStreakA = curStreak
            }
            scoreB > scoreA -> {
                winsB++
                diffsB.add(diff)
                if (diff < 50) closeWinsB++
                if (diff >= 200) bigWinsB++
                if (diff > biggestDiff) {
                    biggestDiff = diff
                    biggestDiffOwner = nameB
                }
                if (curStreakOwner == nameB) curStreak++ else {
                    curStreakOwner = nameB
                    curStreak = 1
                }
                if (curStreak > maxStreakB) maxStreakB = curStreak
            }
            else -> {
                draws++
                curStreakOwner = "Izjednačeno"
                curStreak = 0
            }
        }
    }

    val streakText = when {
        curStreakOwner == "Izjednačeno" -> "Zadnja neriješeno"
        curStreak > 0 -> "$curStreakOwner ($curStreak u nizu)"
        else -> "-"
    }

    return RivalryStats(
        totalMatches = sorted.size,
        winsA = winsA,
        winsB = winsB,
        draws = draws,
        currentStreakLabel = streakText,
        longestStreakA = maxStreakA,
        longestStreakB = maxStreakB,
        avgDiffWhenAWin = if (diffsA.isNotEmpty()) diffsA.average().roundToInt() else 0,
        avgDiffWhenBWin = if (diffsB.isNotEmpty()) diffsB.average().roundToInt() else 0,
        closeWinsA = closeWinsA,
        closeWinsB = closeWinsB,
        bigWinsA = bigWinsA,
        bigWinsB = bigWinsB,
        highScoreA = highA,
        highScoreB = highB,
        lowScoreA = lowA,
        lowScoreB = lowB,
        biggestWinDiff = biggestDiff,
        biggestWinOwner = biggestDiffOwner
    )
}

@Composable
fun RivalryCard(
    stats: RivalryStats,
    nameA: String,
    nameB: String,
    colorA: Color = Color(0xFFF472B6),
    colorB: Color = Color(0xFF38BDF8)
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Rivalstvo i forma (${stats.totalMatches} partija)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            Text(
                text = "Trenutačna forma: ${stats.currentStreakLabel}",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF4ADE80)
            )

            HorizontalDivider(color = Color(0xFF334155))

            StatCompareRow("Najdulji niz", "${stats.longestStreakA}", "${stats.longestStreakB}", colorA, colorB)
            StatCompareRow("Prosjek razlike (pobj.)", "+${stats.avgDiffWhenAWin}", "+${stats.avgDiffWhenBWin}", colorA, colorB)
            StatCompareRow("Tijesne (< 50)", "${stats.closeWinsA}", "${stats.closeWinsB}", colorA, colorB)
            StatCompareRow("Uvjerljive (200+)", "${stats.bigWinsA}", "${stats.bigWinsB}", colorA, colorB)
            StatCompareRow("Najmanji zbroj", "${stats.lowScoreA}", "${stats.lowScoreB}", colorA, colorB)

            HorizontalDivider(color = Color(0xFF334155))

            Text(
                text = "Najveća razlika u partiji: +${stats.biggestWinDiff} (${stats.biggestWinOwner})",
                fontSize = 12.sp,
                color = Color.LightGray
            )
        }
    }
}

@Composable
private fun StatCompareRow(
    label: String,
    valueA: String,
    valueB: String,
    colorA: Color,
    colorB: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = valueA,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = colorA,
            modifier = Modifier.weight(0.8f)
        )
        Text(
            text = label,
            fontSize = 12.sp,
            color = Color.LightGray,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1.4f)
        )
        Text(
            text = valueB,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = colorB,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.8f)
        )
    }
}
