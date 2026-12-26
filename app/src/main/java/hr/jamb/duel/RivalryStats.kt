package hr.jamb.duel
import kotlin.math.abs
import kotlin.math.roundToInt

data class RivalryStats(
    val totalMatches: Int,
    val winsA: Int,
    val winsB: Int,
    val draws: Int,
    val currentStreakLabel: String, // npr. "Maja 3 u nizu"
    val longestStreakA: Int,
    val longestStreakB: Int,
    val avgDiffWhenAWin: Int,
    val avgDiffWhenBWin: Int,
    val closeWinsA: Int,   // razlika < 50
    val closeWinsB: Int,
    val bigWinsA: Int,     // razlika >= 200
    val bigWinsB: Int,
    val highScoreA: Int,
    val highScoreB: Int,
    val lowScoreA: Int,
    val lowScoreB: Int,
    val biggestWinDiff: Int,
    val biggestWinOwner: String
)

fun calculateRivalryStats(
    matches: List<MatchRecord>, // prilagodi naziv svoje klase
    nameA: String = "Maja",
    nameB: String = "Saša"
): RivalryStats? {
    if (matches.isEmpty()) return null

    // Sortiraj kronološki (od najstarije prema najnovijoj) zbog nizova
    val sorted = matches.sortedBy { it.timestamp }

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
        val scoreA = m.scoreA // prilagodi polje
        val scoreB = m.scoreB // prilagodi polje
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
