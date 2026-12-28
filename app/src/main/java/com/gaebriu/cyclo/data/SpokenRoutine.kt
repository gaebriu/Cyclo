package com.gaebriu.cyclo.data

import com.gaebriu.cyclo.ui.routine.RepeatOption
import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * Uma rotina descrita em voz alta (Cyclo 3.4.4), como [parseSpokenRoutine] a percebeu.
 *
 * @property name o nome dito ou o motivo; vazio quando não há nenhum (quem chama põe o predefinido).
 * @property date o dia pedido ("amanhã", "na sexta"), só numa "Only once"; null = a próxima vez.
 */
data class SpokenRoutine(
    val hour: Int,
    val minute: Int,
    val repeat: RepeatOption,
    val daysMask: Int,
    val name: String,
    val date: LocalDate?,
) {
    /** O [Routine.anchorMillis] que faz [Routine.onceWake] dar [date]: o último instante do dia anterior. */
    fun anchorMillis(nowMillis: Long, zone: ZoneId): Long =
        date?.atStartOfDay(zone)?.toInstant()?.toEpochMilli()?.minus(1L) ?: nowMillis
}

/** O tamanho máximo do nome de uma rotina. */
const val SpokenNameMaxLength = 39

/**
 * Percebe uma frase ditada, em português ou inglês, sem rede e sem Android. Devolve null quando não há
 * uma hora certa ou quando a app não sabe fazer o que foi pedido: mais vale um erro do que uma rotina
 * com a hora errada.
 *
 * A frase vira palavras ([foldText]) e cada passo marca as que gastou: datas, durações, horas, dias.
 * Com várias horas, vale a que está ligada a acordar; as que ficam à volta de "entro", "reunião" ou
 * "starts" são do que vem a seguir. O nome tira-se do que sobra.
 */
fun parseSpokenRoutine(text: String, now: LocalDateTime): SpokenRoutine? = SpokenParser(text, now).parse()

private class SpokenParser(text: String, private val now: LocalDateTime) {
    /** Uma palavra: como foi dita, normalizada, e se há pontuação ou hífen antes dela. */
    private class Word(val raw: String, val w: String, val breakBefore: Boolean, val hyphenBefore: Boolean)

    private enum class Used { Time, Period, Day, Date, Length, Name }

    private enum class Period { Am, Pm, Morning, Afternoon, Evening, Night, Dawn }

    private enum class Role { Wake, Event, None }

    private class Time(val from: Int, val to: Int, val hour: Int, val delta: Int, val fixed: Boolean, val weak: Boolean) {
        var period: Period? = null
        var role = Role.None
        val key get() = minutes()

        /** Os minutos do dia, ou null se a parte do dia não bate com a hora ("às 15 da manhã"). */
        fun minutes(): Int? {
            val h = when {
                fixed -> hour
                hour > 12 || hour == 0 -> {
                    if (hour in 13..23 && (period == Period.Am || period == Period.Morning || period == Period.Dawn)) return null
                    hour % 24
                }
                else -> when (period) {
                    null -> hour
                    Period.Am, Period.Morning, Period.Dawn -> hour % 12
                    Period.Pm, Period.Afternoon -> hour % 12 + 12
                    Period.Evening -> if (hour == 12) 0 else hour + 12
                    Period.Night -> if (hour == 12) 0 else if (hour <= 4) hour else hour + 12
                }
            }
            return Math.floorMod(h * 60 + delta, 24 * 60)
        }
    }

    private class Days(val from: Int, val to: Int, val mask: Int, val group: Boolean) {
        var except = false
        var next = false
    }

    private class Before(val from: Int, val to: Int, val minutes: Int)

    private val words: List<Word> = tokenize(text)
    private val english = words.count { it.w in EnglishWords } > words.count { it.w in PortugueseWords }
    private val used = arrayOfNulls<Used>(words.size)
    private val joined = words.joinToString(" ", " ", " ") { it.w }

    private var explicitName: String? = null
    private val dates = ArrayList<LocalDate>()
    private var tonight = false
    private var before: Before? = null
    private var fromNow: Int? = null
    private var invalid = false

    private fun w(i: Int): String = words.getOrNull(i)?.w ?: ""
    private fun raw(i: Int): String = words.getOrNull(i)?.raw?.lowercase() ?: ""
    private fun free(i: Int) = i in words.indices && used[i] == null
    private fun mark(from: Int, to: Int, kind: Used) { for (i in from until to) used[i] = kind }
    private fun has(i: Int, phrase: String): Int {
        val p = phrase.split(' ')
        return if (p.indices.all { w(i + it) == p[it] && free(i + it) }) p.size else 0
    }

    private fun firstOf(i: Int, phrases: List<String>): Int = phrases.maxOfOrNull { has(i, it) } ?: 0

    fun parse(): SpokenRoutine? {
        if (words.isEmpty() || Unsupported.containsMatchIn(joined)) return null
        if ((0..2).any { w(it) in Commands } || joined.startsWith(" turn off ")) return null
        findExplicitName()
        findDates()
        findLengths()
        val times = findTimes()
        val days = findDays()
        if (invalid) return null
        // O nome fica para o fim, mas precisa do que cada passo gastou.
        val length = fromNow
        if (length != null) {
            if (times.isNotEmpty() || days.isNotEmpty() || dates.isNotEmpty()) return null
            val wake = now.plusMinutes(length.toLong())
            return SpokenRoutine(wake.hour, wake.minute, RepeatOption.JustOnce, 0, name(), wake.toLocalDate())
        }
        val minutes = wakeMinutes(times) ?: return null
        val hour = minutes / 60
        val minute = minutes % 60
        return when (val r = resolveDays(days, hour, minute)) {
            null -> null
            else -> SpokenRoutine(hour, minute, r.first, r.second, name(), r.third)
        }
    }

    // ---- Números ----

    /** Um número a partir de [i]: o valor e quantas palavras gastou. */
    private fun number(i: Int): Pair<Int, Int>? {
        if (!free(i)) return null
        val t = w(i)
        t.toIntOrNull()?.let { return if (t.length <= 2) it to 1 else null }
        Units[t]?.let { return it to 1 }
        val ten = Tens[t] ?: return null
        val at = if (w(i + 1) == "e") i + 2 else i + 1
        val unit = Units[w(at)]
        // "vinte e uma", "twenty five"; "vinte e um quarto" são vinte horas e um quarto.
        return if (unit != null && unit in 1..9 && free(at) && w(at + 1) != "quarto") ten + unit to at + 1 - i else ten to 1
    }

    // ---- Datas ----

    private fun findDates() {
        val today = now.toLocalDate()
        // Antes das 4 da manhã, "amanhã" é a manhã que aí vem (a noite do Feed também acaba às 4 e tal).
        val base = if (now.hour < 4) today.minusDays(1) else today
        var i = 0
        while (i < words.size) {
            if (!free(i)) { i++; continue }
            var length = 0
            var date: LocalDate? = null
            fun found(d: LocalDate?, n: Int) { if (length == 0) { date = d; length = n } }
            firstOf(i, listOf("depois de amanha", "the day after tomorrow", "day after tomorrow")).let { if (it > 0) found(base.plusDays(2), it) }
            firstOf(i, listOf("amanha", "tomorrow")).let { if (it > 0) found(base.plusDays(1), it) }
            if (w(i) == "hoje" || w(i) == "today") found(today, 1)
            if (w(i) == "tonight") { tonight = true; found(today, 1) }
            if (w(i) in setOf("esta", "this") && w(i + 1) in PeriodWords) {
                if (PeriodWords[w(i + 1)] == Period.Night) tonight = true
                found(today, 1)
            }
            if (w(i) == "hoje" && w(i + 2) == "noite") tonight = true
            val away = firstOf(i, listOf("daqui a", "dentro de", "in"))
            if (away > 0) number(i + away)?.let { (n, used) ->
                if (w(i + away + used) in setOf("dias", "dia", "days", "day")) found(today.plusDays(n.toLong()), away + used + 1)
            }
            dayAndMonth(i)?.let { (d, n) -> if (d == null) invalid = true; found(d, n) }
            if (length > 0) {
                mark(i, i + length, Used.Date)
                date?.let { dates += it }
                i += length
            } else i++
        }
    }

    /** "dia 15", "dia 5 de março", "5 de março", "January 5th", "5th of January", "the 5th". */
    private fun dayAndMonth(i: Int): Pair<LocalDate?, Int>? {
        fun day(at: Int): Pair<Int, Boolean>? {
            val m = OrdinalNumber.matchEntire(w(at)) ?: return null
            return m.groupValues[1].toInt() to m.groupValues[2].isNotEmpty()
        }
        Months[w(i)]?.let { month -> return day(i + 1)?.let { date(it.first, month) to 2 } }
        var at = i
        val named = w(at) == "dia" || (w(at) == "the" && day(at + 1)?.second == true)
        if (named) at++
        val (n, ordinal) = day(at) ?: return null
        val monthAt = if (w(at + 1) == "de" || w(at + 1) == "of") at + 2 else at + 1
        val month = Months[w(monthAt)]
        return when {
            month != null -> date(n, month) to monthAt + 1 - i
            named || ordinal -> date(n, null) to at + 1 - i
            else -> null
        }
    }

    /** O próximo dia [day] (do mês [month], ou do mês que ainda o tiver); null se não existir. */
    private fun date(day: Int, month: Int?): LocalDate? {
        val today = now.toLocalDate()
        if (day !in 1..31) return null
        val tries = if (month != null) (0..4L).map { today.withDayOfMonth(1).withMonth(month).plusYears(it) }
        else (0..2L).map { today.withDayOfMonth(1).plusMonths(it) }
        return tries.firstNotNullOfOrNull { first ->
            try { first.withDayOfMonth(day).takeIf { !it.isBefore(today) } } catch (_: DateTimeException) { null }
        }
    }

    // ---- Durações ("uma hora antes", "in 8 hours") ----

    private fun lengthAt(i: Int): Pair<Int, Int>? {
        firstOf(i, listOf("meia hora", "half an hour", "half a hour", "half hour")).let { if (it > 0) return 30 to it }
        firstOf(i, listOf("um quarto de hora", "quarto de hora", "a quarter of an hour", "quarter of an hour")).let { if (it > 0) return 15 to it }
        firstOf(i, listOf("tres quartos de hora")).let { if (it > 0) return 45 to it }
        Clock.matchEntire(w(i))?.let { m ->
            val h = m.groupValues[1].toInt()
            return if (h in 1..3 && w(i + 1) in setOf("antes", "before") && w(i - 1) !in TimePreps) h * 60 + m.groupValues[2].toInt() to 1 else null
        }
        val (n, count) = number(i) ?: (if (w(i) in setOf("um", "uma", "a", "an") && free(i)) 1 to 1 else return null)
        var at = i + count
        if (has(at, "and a half hours") > 0) return n * 60 + 30 to count + 4
        if (w(at) in MinuteWords) return n to count + 1
        if (w(at) !in setOf("hora", "horas", "h", "hour", "hours", "hr", "hrs")) return null
        at++
        firstOf(at, listOf("e meia", "and a half")).let { if (it > 0) return n * 60 + 30 to at + it - i }
        firstOf(at, listOf("e um quarto", "e quarto", "and a quarter")).let { if (it > 0) return n * 60 + 15 to at + it - i }
        val m = if (w(at) == "e" || w(at) == "and") at + 1 else at
        number(m)?.let { (value, c) -> if (w(m + c) in MinuteWords) return n * 60 + value to m + c + 1 - i }
        return n * 60 to at - i
    }

    private fun findLengths() {
        var i = 0
        while (i < words.size) {
            val (minutes, count) = lengthAt(i) ?: run { i++; null } ?: continue
            val end = i + count
            val after = w(end)
            val prep = w(i - 1) in TimePreps || raw(i - 1) == "à"
            val start = when {
                w(i - 1) == "a" && w(i - 2) == "daqui" -> i - 2
                w(i - 1) == "de" && w(i - 2) == "dentro" -> i - 2
                w(i - 1) == "in" -> i - 1
                else -> -1
            }
            if (start >= 0 || (after == "from" && w(end + 1) == "now")) {
                fromNow = minutes
                mark(if (start >= 0) start else i, if (start >= 0) end else end + 2, Used.Length)
            } else if (!prep && (after in setOf("antes", "before", "earlier") || (after == "mais" && w(end + 1) == "cedo"))) {
                if (before != null) invalid = true
                val to = if (after == "mais") end + 2 else end + 1
                before = Before(i, to, minutes)
                mark(i, to, Used.Length)
            } else if (!prep && periodAfter(end) == null) {
                // "dormir 8 horas", "for 20 minutes": não é uma hora.
                mark(i, end, Used.Length)
            }
            i = end
        }
    }

    // ---- Horas ----

    private fun findTimes(): List<Time> {
        val found = ArrayList<Time>()
        var i = 0
        while (i < words.size) {
            val t = timeAt(i)
            if (t == null) { i++; continue }
            found += t
            i = t.to
        }
        // As fracas (um número sozinho) só valem ao lado de alguma coisa que diga que é uma hora.
        val times = found.filter { t ->
            val p = t.from - 1
            !t.weak || w(p) in WakeNeighbours || isWake(p) || isCorrection(p) || used.getOrNull(p) == Used.Date ||
                w(p) in Connectors && found.any { it.to == p } || w(p) in PeriodWords || w(p) in DayNames || w(p) in EverydayEnds ||
                (w(p) in setOf("not", "it"))
        }
        // "entre as 7 e as 8": um intervalo, não uma hora.
        if (found.any { w(it.from - 1) in setOf("between", "entre") || w(it.from - 2) == "entre" }) invalid = true
        times.forEach { mark(it.from, it.to, Used.Time) }
        times.forEachIndexed { n, t ->
            t.period = findPeriod(t, times.getOrNull(n - 1)?.to ?: 0)
            if (t.minutes() == null) invalid = true
        }
        return applyCorrections(times)
    }

    private fun timeAt(i: Int): Time? {
        if (!free(i)) return null
        if (Malformed.matches(w(i))) { invalid = true; return null }
        // "um quarto para as oito", "dez para as oito"
        run {
            var at = i
            val minutes = if (w(at) == "um" && w(at + 1) == "quarto") { at += 2; 15 } else if (w(at) == "quarto") { at++; 15 }
            else number(i)?.takeIf { it.first in FiveMinutes }?.let { at += it.second; if (w(at) in MinuteWords) at++; it.first } ?: return@run
            if (w(at) != "para") return@run
            at++
            if (w(at) in setOf("as", "a", "o", "ao")) at++ else return@run
            val h = hourAt(at) ?: return@run
            return Time(i, h.second, h.first, -minutes, h.third, false)
        }
        // "quarter to seven", "half past six", "ten to seven", "half seven"
        run {
            var at = i
            if (w(at) == "a" && w(at + 1) == "quarter") at++
            val minutes = when {
                w(at) == "quarter" -> { at++; 15 }
                w(at) == "half" -> { at++; 30 }
                else -> {
                    val n = number(at) ?: return@run
                    at += n.second
                    if (w(at) in MinuteWords) at++ else if (n.first !in FiveMinutes || w(i - 1) == "from") return@run
                    n.first
                }
            }
            if (minutes !in 1..59) return@run
            val sign = when (w(at)) {
                "past", "after" -> 1
                "to", "til", "till" -> -1
                "of", "before" -> if (minutes == 15) -1 else return@run
                else -> if (minutes == 30 && w(at - 1) == "half") 1.also { at-- } else return@run
            }
            if (minutes == 30 && w(at - 1) == "half" && sign < 0) return@run
            val h = hourAt(at + 1) ?: return@run
            return Time(i, h.second, h.first, sign * minutes, h.third, false)
        }
        return clockAt(i)
    }

    /** Só a hora (sem minutos) em [i]: o valor, onde acaba e se é fixa (meio-dia, meia-noite). */
    private fun hourAt(i: Int): Triple<Int, Int, Boolean>? {
        firstOf(i, listOf("meio dia", "noon", "midday")).let { if (it > 0) return Triple(12, i + it, true) }
        firstOf(i, listOf("meia noite", "midnight")).let { if (it > 0) return Triple(0, i + it, true) }
        if (w(i) == "uma" || w(i) == "one") return Triple(1, i + 1, false)
        var (n, count) = number(i) ?: return null
        // "vinte e cinco" não é uma hora: são as vinte e cinco minutos.
        if (n > 24 && count > 1) { n = Tens.getValue(w(i)); count = 1 }
        if (n > 24) return null
        var end = i + count
        if (w(end) in setOf("h", "hora", "horas", "oclock")) end++
        return Triple(n, end, false)
    }

    private fun clockAt(i: Int): Time? {
        val prep = w(i - 1) in TimePreps
        Clock.matchEntire(w(i))?.let { m ->
            val h = m.groupValues[1].toInt()
            val min = m.groupValues[2].toInt()
            if (h > 24 || min > 59) { invalid = true; return null }
            val (extra, end) = if (min == 0) minutesAfter(i + 1) else 0 to i + 1
            return Time(i, end, h, min + extra, false, false)
        }
        // "at 630"
        if (prep && english && Compact.matches(w(i))) {
            val n = w(i).toInt()
            return if (n / 100 <= 24 && n % 100 <= 59) Time(i, i + 1, n / 100, n % 100, false, false) else null
        }
        val one = w(i) == "uma" || w(i) == "one"
        val (hour, end, fixed) = hourAt(i) ?: run {
            // "às 27": uma hora que não existe.
            if (w(i - 1) in setOf("as", "at") && (number(i)?.first ?: 0) > 24 && w(i + 1) !in CountedThings) invalid = true
            return null
        }
        val (extra, to) = minutesAfter(end)
        val period = periodAfter(to) != null
        val suffix = end > i + 1 && w(end - 1) in setOf("h", "oclock") && w(i - 1) !in setOf("dormir", "durante", "sleep")
        if (w(i) == "uma" && !(raw(i - 1) in setOf("à", "pela", "da") || (w(i - 1) == "a" && (to > end || period)) || period)) return null
        if (one && w(i) == "one" && !prep && to == end && !period && !suffix) return null
        if (!fixed && to == end && w(end) in CountedThings && !(w(end) in MinuteWords)) return null
        if (!fixed && to == end && w(end) in MinuteWords + setOf("hours", "hour")) return null
        val strong = fixed || prep || to > end || suffix || period || one
        return Time(i, to, hour, extra, fixed, !strong)
    }

    /** Os minutos ditos a seguir à hora ("e meia", "menos dez", "thirty five"): o valor e onde acabam. */
    private fun minutesAfter(at: Int): Pair<Int, Int> {
        val none = 0 to at
        val sign = when (w(at)) { "e" -> 1; "menos" -> -1; else -> 0 }
        if (sign != 0 && raw(at) != "é") {
            val n = at + 1
            firstOf(n, listOf("um quarto", "quarto")).let { if (it > 0) return sign * 15 to n + it }
            if (sign > 0) {
                if (w(n) == "meia" && w(n + 1) != "hora" && free(n)) return 30 to n + 1
                if (has(n, "tres quartos") > 0) return 45 to n + 2
            }
            val (value, count) = number(n) ?: return none
            if (value > 59 || w(n + count) in CountedThings - MinuteWords) return none
            return sign * value to if (w(n + count) in MinuteWords) n + count + 1 else n + count
        }
        if (w(at) == "meia" && free(at) && w(at + 1) != "hora" && w(at + 1) != "noite") return 30 to at + 1
        if (w(at) in setOf("oh", "o") && english) number(at + 1)?.let { (n, c) -> if (n in 1..9) return n to at + 1 + c }
        if (w(at - 1) == "h" || w(at - 1).startsWith("hora")) return none
        val (value, count) = number(at) ?: return none
        val twoDigits = w(at).length == 2 && w(at)[0].isDigit()
        if (value !in 0..59 || !(twoDigits || (value >= 10 && !w(at)[0].isDigit()))) return none
        // "ten to seven" logo a seguir é outra hora; "20 minutes before" é uma duração.
        if (w(at + count) in CountedThings || w(at + count) in setOf("to", "past", "para")) return none
        return value to at + count
    }

    private fun periodOf(i: Int): Period? = PeriodWords[w(i)]?.takeIf { used.getOrNull(i) != Used.Name }

    /** A parte do dia logo depois da hora ("da tarde", "tomorrow afternoon", "de sexta à tarde"). */
    private fun periodAfter(from: Int): Int? {
        var i = from
        while (i < words.size) {
            if (periodOf(i) != null) return i
            if (w(i) !in PeriodLinks && used[i] != Used.Date && w(i) !in DayNames && w(i) != "feira") return null
            i++
        }
        return null
    }

    private fun findPeriod(t: Time, limit: Int): Period? {
        periodAfter(t.to)?.let { if (used[it] == null) used[it] = Used.Period; return periodOf(it) }
        var i = t.from - 1
        while (i >= limit) {
            periodOf(i)?.let { p -> if (used[i] == null) used[i] = Used.Period; if (used[i] != Used.Time) return p }
            if (w(i) !in PeriodLinks && w(i) !in TimePreps && used[i] != Used.Date && w(i) !in DayNames && w(i) != "feira") return null
            i--
        }
        return null
    }

    // ---- Correções ("às 7, não, às 7 e meia") ----

    private fun isCorrection(i: Int): Boolean = when (w(i)) {
        "nao" -> w(i - 1) !in Joins && !joined.contains(" porque nao ")
        "no" -> english
        in Corrections -> true
        "melhor" -> w(i - 1) == "ou"
        "dizer" -> w(i - 1) == "quer"
        "mean" -> w(i - 1) == "i"
        "it" -> w(i - 1) == "make"
        "rather" -> w(i - 1) == "or"
        else -> false
    }

    /** Só há palavras de ligação entre [from] e [to]. */
    private fun onlyLinks(from: Int, to: Int): Boolean =
        (from until to).all { w(it) in Links || used[it] == Used.Period || used[it] == Used.Date || isCorrection(it) || isWake(it) || w(it) in WakeNeighbours }

    /** Onde está a palavra que corrige o que veio antes de [at]; -1 se nenhuma. */
    private fun correctionBefore(at: Int, limit: Int): Int {
        for (i in at - 1 downTo limit) if (isCorrection(i)) {
            if (!onlyLinks(i + 1, at)) return -1
            // "às 8, não às 7": tanto pode corrigir como negar.
            if (w(i) == "nao" && words[i].breakBefore && !words[i + 1].breakBefore) invalid = true
            return i
        }
        return -1
    }

    /** O que vem depois de "e não", "not", "em vez de" não conta. */
    private fun denied(at: Int): Boolean {
        var i = at - 1
        while (i >= 0 && (w(i) in TimePreps || w(i) in setOf("de", "da", "do", "das", "of", "on", "na", "no", "a", "ao"))) i--
        return w(i) == "not" || (w(i) == "nao" && w(i - 1) in Joins) || (w(i) == "vez" && w(i - 1) == "em") ||
            w(i) == "instead" || (w(i) == "than" && w(i - 1) == "rather")
    }

    private fun applyCorrections(times: List<Time>): List<Time> {
        val kept = ArrayList<Time>()
        for (t in times) {
            if (denied(t.from)) continue
            if (kept.isNotEmpty() && correctionBefore(t.from, kept.last().to) >= 0) kept.removeAt(kept.lastIndex)
            kept += t
        }
        return kept
    }

    // ---- Qual das horas é a de acordar ----

    private fun isWake(i: Int): Boolean {
        val t = w(i)
        if (t.isEmpty()) return false
        return WakeStems.any { t.startsWith(it) } || t in setOf("awake", "ring", "rise", "toca", "tocar") ||
            (t == "pe" && w(i - 1) in setOf("a", "de")) || (t == "up" && w(i - 1) in UpVerbs) ||
            (t == "me" && w(i - 1) in setOf("chama", "call", "liga")) ||
            (t == "cama" && (w(i - 2) in setOf("sair", "saltar", "fora"))) || (t == "bed" && w(i - 2) == "out")
    }

    private fun isSleep(i: Int): Boolean =
        SleepStems.any { w(i).startsWith(it) } || w(i) in setOf("cama", "bed", "bedtime", "asleep")

    private fun isEvent(i: Int): Boolean = when (val t = w(i)) {
        "" -> false
        "tenho", "temos", "tem", "tens", "ter" -> w(i + 1) !in setOf("de", "que")
        "have", "got", "has" -> w(i + 1) != "to"
        "e" -> raw(i) == "é" && (w(i + 1) in TimePreps || used.getOrNull(i + 1) == Used.Time)
        "is", "its" -> w(i + 1) in TimePreps || used.getOrNull(i + 1) == Used.Time
        "trabalho" -> w(i - 1) !in Articles
        "work" -> w(i - 1) == "i" || w(i - 1) == "we"
        "be" -> w(i + 1) !in setOf("up", "awake", "woken")
        in EventWords -> true
        else -> false
    }

    private fun cue(i: Int): Role = when {
        used[i] != null && used[i] != Used.Name -> Role.None
        used[i] == Used.Name -> Role.None
        isWake(i) -> Role.Wake
        isSleep(i) -> Role.Event
        isEvent(i) -> Role.Event
        else -> Role.None
    }

    private fun wakeMinutes(times: List<Time>): Int? {
        if (times.isEmpty()) return null
        val rel = before
        val claimed = HashSet<Int>()
        var based = false
        for (k in times.indices.reversed()) {
            val t = times[k]
            val start = times.getOrNull(k - 1)?.to ?: 0
            val end = times.getOrNull(k + 1)?.from ?: words.size
            val back = (t.from - 1 downTo start).firstOrNull { cue(it) != Role.None }
            // A palavra logo a seguir à hora ("às 9 entro", "às 7 acorda-me").
            val ahead = (t.to until end).firstOrNull { used[it] == null && w(it) !in AheadLinks }
                ?.takeIf { it !in claimed && cue(it) != Role.None }
            val prevHasCue = k > 0 && (times[k - 1].from - 1 downTo (times.getOrNull(k - 2)?.to ?: 0)).any { cue(it) != Role.None }
            if (rel != null && rel.from >= start && rel.to <= t.from && (back == null || back < rel.from)) {
                t.role = Role.Event
                based = true
                continue
            }
            val useAhead = ahead != null && (back == null || (k > 0 && !prevHasCue && cue(ahead) != cue(back)))
            when {
                bound(t) -> t.role = Role.Event
                useAhead -> { t.role = cue(ahead!!); claimed += ahead }
                back != null -> {
                    claimed += back
                    t.role = if (isSleep(back) && w(t.from - 1) in UntilWords || isSleep(back) && w(t.from - 2) == "ate") Role.Wake else cue(back)
                }
            }
            if (!bound(t) && t.role == Role.Wake && !useAhead && ownedByNoun(t, start)) t.role = Role.Event
            if (!bound(t) && t.role == Role.None && ownedByNoun(t, start)) t.role = Role.Event
        }
        // "às 7 ou às 8", "às 7 à semana e às 9 ao fim de semana": a segunda é igual à primeira.
        for (k in 1 until times.size) {
            val t = times[k]
            val prev = times[k - 1]
            var p = t.from - 1
            while (p > prev.to && w(p) in TimePreps) p--
            val either = (prev.to until t.from).any { w(it) == "ou" || w(it) == "or" }
            if (either || (t.role == Role.None && (w(p) in Connectors || onlyLinks(prev.to, t.from)))) t.role = prev.role
        }
        val wakes = times.filter { it.role == Role.Wake }.map { it.key }.distinct()
        if (wakes.size > 1) return null
        if (wakes.size == 1) return wakes[0]
        if (rel != null) {
            val base = times.filter { !bound(it) || based }
            if (base.map { it.key }.distinct().size != 1) return null
            val t = base[0]
            // "trabalho às 2": da manhã ou da tarde?
            if (t.period == null && !t.fixed && t.hour in 1..5) return null
            return (t.minutes()!! - rel.minutes).takeIf { it >= 0 }
        }
        return times.filter { it.role == Role.None }.map { it.key }.distinct().singleOrNull()
    }

    /** "antes das 8", "after 7", "a partir das 7": um limite, não uma hora. */
    private fun bound(t: Time): Boolean {
        val p = t.from - 1
        if (used.getOrNull(p) == Used.Length) return false
        return w(p) in setOf("before", "after", "since") || (w(p) in setOf("as", "das", "do", "da") && w(p - 1) in setOf("antes", "depois", "partir", "desde") && used[p - 1] == null)
    }

    /** "o voo das 10", "my 9 am meeting", "flight at 10", "das 9 às 5": a hora é de outra coisa. */
    private fun ownedByNoun(t: Time, start: Int): Boolean {
        var p = t.from - 1
        if (p < start) return false
        if (w(p) in setOf("my", "the", "our", "minha", "meu")) return true
        if (w(p) == "das" || w(p) == "da" || w(p) == "do") return w(p - 1) !in setOf("volta", "perto", "cerca", "partir", "antes", "depois")
        if (w(p) == "from") return true
        // A outra ponta de "das 9 às 5".
        if (w(p) in setOf("as", "to") && p == start && start > 0 && used[start - 1] == Used.Time) {
            var f = start - 1
            while (f >= 0 && used[f] == Used.Time) f--
            if (w(f) in setOf("das", "from")) return true
        }
        while (p >= start && (w(p) in TimePreps || used[p] == Used.Date || w(p) in DayNames || w(p) in setOf("on", "na", "no", "feira"))) p--
        return p >= start && w(p) in ScheduledThings
    }

    // ---- Dias ----

    private fun findDays(): List<Days> {
        val found = ArrayList<Days>()
        var i = 0
        while (i < words.size) {
            val d = if (free(i)) daysAt(i) else null
            if (d == null) { i++; continue }
            found += d
            mark(d.from, d.to, Used.Day)
            i = d.to
        }
        val kept = ArrayList<Days>()
        for (d in found) {
            val previous = kept.lastOrNull()
            val links = previous != null && (previous.to until d.from).all { w(it) in DayLinks }
            d.except = exceptBefore(d, previous) || (links && previous!!.except)
            if (d.except) { kept += d; continue }
            if (denied(d.from)) continue
            if (previous != null) {
                if (correctionBefore(d.from, previous.to) >= 0) kept.removeAt(kept.lastIndex)
                else {
                    // Dias soltos em sítios diferentes da frase: não se sabe qual vale.
                    val near = (previous.to until d.from).all { w(it) in DayLinks || used[it] == Used.Time || used[it] == Used.Period || w(it) in TimePreps }
                    if (!near || (previous.to until d.from).any { w(it) == "ou" || w(it) == "or" }) invalid = true
                }
            }
            kept += d
        }
        // "amanhã, não, na sexta"
        return kept
    }

    private fun exceptBefore(d: Days, previous: Days?): Boolean {
        var i = d.from - 1
        while (i >= 0 && w(i) in setOf("ao", "aos", "a", "as", "no", "na", "nos", "nas", "on", "the", "de", "do", "da", "os", "em", "for", "from") && !(w(i) == "no" && english)) i--
        return when (w(i)) {
            "menos", "exceto", "excepto", "salvo", "tirando", "fora", "except", "excepting", "excluding", "without", "sem", "besides", "nem", "nor" -> used[i] == null
            "ser" -> w(i - 1) == "sem"
            "than" -> w(i - 1) == "other"
            "apart" -> true
            "but" -> true
            "not" -> previous != null
            "nao" -> previous != null && (w(i - 1) in Joins || Integer.bitCount(previous.mask) > 1)
            else -> false
        }
    }

    private fun daysAt(i: Int): Days? {
        for ((phrase, mask) in DayPhrases) {
            // A parte do dia pode já estar gasta pela hora ("every morning at 7").
            val p = phrase.split(' ')
            val n = if (p.indices.all { w(i + it) == p[it] && (free(i + it) || used[i + it] == Used.Period) }) p.size else 0
            if (n > 0) {
                // "à semana" é de segunda a sexta; "a semana" sozinha não quer dizer nada.
                if (phrase == "a semana" && raw(i) != "à") continue
                if (mask == Routine.WeekendMask && w(i - 1) in setOf("este", "this", "proximo", "next")) invalid = true
                return Days(i, i + n, mask, true)
            }
        }
        val bit = DayNames[w(i)] ?: return null
        if (w(i) == "segunda" && w(i + 1) == "vez") return null
        fun end(at: Int) = if (w(at + 1) in setOf("feira", "feiras")) at + 2 else at + 1
        val to = end(i)
        // "de segunda a sexta", "Monday through Friday", "entre segunda e quinta"
        var j = to
        val between = w(i - 1) in setOf("entre", "between")
        if (w(j) in setOf("a", "ate", "to", "through", "thru", "till", "until", "ao") || (between && w(j) in setOf("e", "and"))) {
            j++
            if (w(j) in setOf("a", "as", "ao")) j++
            DayNames[w(j)]?.let { last ->
                var mask = 0
                var d = bit
                while (true) { mask = mask or (1 shl d); if (d == last && mask != 0) break; d = (d + 1) % 7 }
                if (last == bit) mask = Routine.AllDaysMask
                return Days(i, end(j), mask, true)
            }
        }
        val plural = w(i).endsWith("s") || w(to - 1) == "feiras" || w(to) in setOf("mornings", "afternoons", "evenings", "nights")
        val p = w(i - 1)
        val every = p in setOf("every", "each", "cada", "todas", "todos", "sempre") || (p in setOf("as", "os", "a", "o") && w(i - 2) in setOf("todas", "todos", "toda", "todo")) ||
            Weekly.containsMatchIn(joined)
        // "ao domingo", "à sexta": em português de Portugal é um hábito, não um dia.
        val habit = !english && (raw(i - 1) == "ao" || raw(i - 1) == "à") && w(i - 2) !in setOf("ate", "menos")
        if (p in setOf("ate", "until", "till", "by", "since", "desde", "last") || (p == "a" && w(i - 2) == "ate") || w(to) == "passada" || w(to) == "passado") invalid = true
        return Days(i, to, 1 shl bit, plural || every || habit).apply {
            next = p == "next" || w(i - 2) == "next"
        }
    }

    private fun resolveDays(days: List<Days>, hour: Int, minute: Int): Triple<RepeatOption, Int, LocalDate?>? {
        val once = Once.containsMatchIn(joined) && !Weekly.containsMatchIn(joined)
        val nextWeek = NextWeek.containsMatchIn(joined)
        if (ThisWeek.containsMatchIn(joined) && days.any { it.group }) return null
        val positive = days.filter { !it.except }
        val except = days.filter { it.except }.fold(0) { m, d -> m or d.mask }
        if (except != 0 && dates.isNotEmpty()) return null
        fun passed(d: LocalDate) = !d.atTime(hour, minute).isAfter(now)

        val single = positive.singleOrNull()?.takeIf { !it.group && except == 0 }
        val certain = dates.distinct()
        if (certain.isNotEmpty()) {
            if (certain.size > 1 || nextWeek) return null
            var date = certain[0]
            if (positive.isNotEmpty() && (single == null || 1 shl date.dayOfWeek.toWeekday().ordinal != single.mask)) return null
            // "esta noite às 3" e "hoje à meia-noite" são já depois da meia-noite.
            if (passed(date) && hour < 5 && date == now.toLocalDate() && now.hour >= 12 && (tonight || hour == 0)) date = date.plusDays(1)
            return if (passed(date)) null else Triple(RepeatOption.JustOnce, 0, date)
        }
        if (single != null) {
            if (Weekly.containsMatchIn(joined)) return repeatOf(single.mask)
            val today = now.toLocalDate()
            val monday = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
            fun dayFrom(first: LocalDate) = (0..7L).map { first.plusDays(it) }.first { it.weekdayBit() == single.mask && !passed(it) }
            val date = if (nextWeek) dayFrom(monday) else dayFrom(today)
            // "next Friday" numa segunda: esta ou a da semana que vem?
            if (single.next && date.isBefore(monday)) return null
            return Triple(RepeatOption.JustOnce, 0, date)
        }
        if (nextWeek) return null
        if (days.isEmpty()) return if (Weekly.containsMatchIn(joined)) null else Triple(RepeatOption.JustOnce, 0, null)
        if (once || positive.any { it.next }) return null
        val base = if (positive.isEmpty()) Routine.AllDaysMask else positive.fold(0) { m, d -> m or d.mask }
        return repeatOf(base and except.inv())
    }

    private fun repeatOf(mask: Int): Triple<RepeatOption, Int, LocalDate?>? = when (mask) {
        0 -> null
        Routine.AllDaysMask -> Triple(RepeatOption.Everyday, 0, null)
        Routine.WeekDaysMask -> Triple(RepeatOption.DuringWeek, 0, null)
        Routine.WeekendMask -> Triple(RepeatOption.DuringWeekend, 0, null)
        else -> Triple(RepeatOption.SelectedDays, mask, null)
    }

    // ---- Nome ----

    /** "chama-lhe Ginásio", "call it Gym", "uma rotina chamada ...": gasta as palavras do nome. */
    private fun findExplicitName() {
        for (i in words.indices) {
            val n = firstOf(i, NameTriggers)
            if (n == 0) continue
            var from = i + n
            while (w(from) in setOf("o", "a", "os", "as", "de", "do", "da", "no", "na", "the", "e", "is") && from < words.size - 1) from++
            var to = from
            // Um nome pode começar por um dia ("Sunday lunch"); depois disso, um dia ou uma hora acabam-no.
            while (to < words.size && (to == from || !words[to].breakBefore) && !isWake(to) && !isCorrection(to)) {
                if (to > from && (w(to) in DayNames && w(to) !in setOf("segunda") || w(to) in NameStops || timeStarts(to) || Dates.contains(w(to)))) break
                if (to > from && DayPhrases.any { has(to, it.first) > 0 }) break
                if (w(to) in Joins && (isWake(to + 1) || timeStarts(to + 1) || w(to + 1) in setOf("wake", "set", "quero", "i", "poe", "mete") || to + 1 >= words.size)) break
                to++
            }
            if (to == from && w(from).isNotEmpty() && !isWake(from)) continue
            while (to > from + 1 && w(to - 1) in TrailingWords) to--
            if (to <= from) continue
            explicitName = clean(from, to)
            mark(i, to, Used.Name)
            return
        }
    }

    private fun timeStarts(i: Int): Boolean =
        w(i) in TimePreps && (number(i + 1) != null || Clock.matches(w(i + 1)) || w(i + 1) in setOf("meio", "meia", "uma", "half", "quarter", "noon", "midnight")) ||
            Clock.matches(w(i)) || (number(i) != null && (PeriodWords[w(i + 1)] != null || w(i + 1) in setOf("h", "oclock")))

    private fun name(): String {
        explicitName?.let { return it }
        // Primeiro o motivo que vem mais cedo; "antes do trabalho" só se não houver outro.
        for (i in words.indices) {
            if (!free(i)) continue
            val from = motiveAt(i) ?: continue
            phrase(from).let { if (it.isNotEmpty()) return it }
        }
        for (i in words.indices) {
            if (w(i) == "antes" || w(i) == "before") phrase(i + 1).let { if (it.isNotEmpty()) return it }
        }
        // "ginásio às 7", "gym at 7 on Mondays", "reunião às 9 acorda-me às 7"
        return phrase(0, plain = true)
    }

    /** Onde começa o motivo, se [i] o anuncia ("para o ginásio", "I've got the gym", "porque vou correr"). */
    private fun motiveAt(i: Int): Int? {
        val next = i + 1
        return when (w(i)) {
            "para", "pro", "pra" -> next
            "for" -> next
            "to" -> next.takeIf { english && w(i - 1) !in setOf("need", "want", "like", "id", "able", "used", "going", "quarter", "past", "wish") }
            "tenho", "temos", "ter" -> if (w(next) == "de" || w(next) == "que") next + 1 else next
            "have", "got", "ive" -> next
            "vou", "vamos", "going" -> next
            "por" -> (i + 2).takeIf { w(next) == "causa" }
            "because" -> if (w(next) == "of") i + 2 else null
            "can" -> next.takeIf { w(i - 1) == "i" }
            "entro", "comeco" -> next.takeIf { w(next) in setOf("no", "na", "ao", "a") }
            "rotina", "alarme", "despertador" -> next.takeIf { w(next) in setOf("de", "do", "da") }
            else -> null
        }
    }

    /** A frase curta que começa em [start], limpa para servir de nome; vazia se não servir. */
    private fun phrase(start: Int, plain: Boolean = false): String {
        var from = start
        while (true) {
            // "my 9 am meeting": a hora está entre o "my" e o nome.
            val clock = from > start && w(from - 1) !in TimePreps && (used.getOrNull(from) == Used.Time || used.getOrNull(from) == Used.Period)
            val link = free(from) && w(from) in LeadingWords && !(w(from) == "get" && w(from + 1) == "ready") && !isWake(from)
            if (clock || link) from++ else break
        }
        if (!free(from) || isWake(from) || isSleep(from) || w(from) in NotNames || (plain && isEvent(from) && w(from) !in ScheduledThings)) return ""
        var to = from
        while (free(to) && (to == from || !words[to].breakBefore) && !isWake(to) && w(to) !in PhraseStops && (to == from || !isCorrection(to))) {
            if (to > from && !words[to].hyphenBefore && (isEvent(to) && w(to) !in ScheduledThings || w(to) in PeriodWords && w(to - 1) in TimePreps)) break
            if (w(to) == "para" && Infinitive.containsMatchIn(w(to + 1))) break
            to++
        }
        while (to > from && w(to - 1) in TrailingWords) to--
        if (to <= from || to - from > 5) return ""
        if (plain && (to - from > 3 || w(to) == "me" || (from until to).any { isSleep(it) || w(it) == "me" })) return ""
        if (to - from == 1) Nouns[w(from)]?.let { return it }
        return clean(from, to)
    }

    private fun clean(from: Int, to: Int): String {
        val text = StringBuilder()
        for (i in from until to) {
            if (i > from) text.append(if (words[i].hyphenBefore) '-' else ' ')
            text.append(words[i].raw)
        }
        return text.toString().replaceFirstChar { it.uppercase() }.take(SpokenNameMaxLength).trim()
    }

    private companion object {
        fun tokenize(text: String): List<Word> {
            var s = text.replace('’', '\'').replace("½", " e meia ").replace("¼", " e um quarto ")
            s = s.replace(Regex("""\b1/4\b"""), "um quarto").replace(Regex("""\b1/2\b"""), "meia").replace(Regex("""\b3/4\b"""), "tres quartos")
            s = s.replace(Regex("""(?i)(\d)\s*([ap])\.?\s?m\b\.?"""), "$1 $2m").replace(Regex("""(?i)\b([ap])\.\s?m\b\.?"""), "$1m")
            s = s.replace(Regex("""(?i)\b(\d{1,2})\s?h\s?(\d{2})\b(\s?m(in)?\b)?"""), "$1:$2").replace(Regex("""(?i)\b(\d{1,2})h\b"""), "$1 h")
            s = s.replace(Regex("""\b(\d{1,2})\.(\d{2})\b"""), "$1:$2").replace(Regex("""(\d)[ºª]"""), "$1")
            val out = ArrayList<Word>()
            var end = 0
            for (m in Tokens.findAll(s)) {
                val gap = s.substring(end, m.range.first)
                end = m.range.last + 1
                val raw = m.value
                val w = if (raw[0].isDigit()) raw.lowercase() else foldText(raw).replace(" ", "")
                if (w.isEmpty()) continue
                out += Word(raw, w, gap.any { it in ",.;!?…:" }, gap == "-")
            }
            return dropFillers(out)
        }

        /** Tira o enchimento ("hum", "se faz favor") e as palavras repetidas de seguida. */
        fun dropFillers(all: List<Word>): List<Word> {
            val english = all.count { it.w in EnglishWords } > all.count { it.w in PortugueseWords }
            val out = ArrayList<Word>()
            var i = 0
            var pendingBreak = false
            while (i < all.size) {
                val n = Fillers.maxOf { f -> if (f.indices.all { all.getOrNull(i + it)?.w == f[it] }) f.size else 0 }
                val skip = when {
                    n > 0 -> n
                    english && all[i].w == "um" && all.getOrNull(i + 1)?.w != "quarto" -> 1
                    all[i].w == "like" && all.getOrNull(i - 1)?.w in setOf("at", "up", "around", "for") -> 1
                    // "acorda-me acorda-me", "às às 7"
                    out.isNotEmpty() && out.last().w == all[i].w && !all[i].w[0].isDigit() -> 1
                    out.size >= 2 && out[out.size - 2].w == all[i].w && out.last().w == all.getOrNull(i + 1)?.w && !all[i].w[0].isDigit() && all[i].w !in setOf("dia", "de") -> 2
                    else -> 0
                }
                if (skip > 0) {
                    pendingBreak = pendingBreak || all[i].breakBefore
                    i += skip
                    continue
                }
                val word = all[i++]
                out += if (pendingBreak) Word(word.raw, word.w, true, false) else word
                pendingBreak = false
            }
            return out
        }

        fun set(words: String) = words.split(' ').toSet()
        fun list(phrases: String) = phrases.split('|')

        val Tokens = Regex("""\d{1,2}:\d{2}|\d+(?:st|nd|rd|th)\b|\d+|\p{L}+(?:'\p{L}+)*""")
        val Clock = Regex("""(\d{1,2}):(\d{2})""")
        val Malformed = Regex("""\d{5,}""")
        val Compact = Regex("""\d{3,4}""")
        val OrdinalNumber = Regex("""(\d{1,2})(st|nd|rd|th)?""")
        val Infinitive = Regex("""[aei]r$""")

        val EnglishWords = set("at wake me up i the and to for on am pm every need want have my get alarm set it is morning work so because")
        val PortugueseWords = set("as acorda acordar me de da do das para e o os na no nos nas que uma um tenho quero preciso todos todas dias ao aos meia rotina despertador alarme")

        val Fillers = list(
            "se faz favor|faz favor|por favor|se puderes|se nao te importas|if you can|if you could|thank you|thanks|you know|" +
                "mais ou menos|pelo menos|at least|bom dia|boa tarde|boa noite|good morning|good evening|good night|good afternoon|" +
                "hum|humm|hmm|hm|ah|ahn|ahm|eh|uh|uhm|umm|er|erm|tipo|please|obrigado|obrigada|ok|okay|olha|pronto|portanto|entao|ola|hello|hey|hi|cyclo",
        ).map { it.split(' ') }

        val Units = mapOf(
            "zero" to 0, "duas" to 2, "dois" to 2, "tres" to 3, "quatro" to 4, "cinco" to 5, "seis" to 6, "sete" to 7, "oito" to 8, "nove" to 9,
            "dez" to 10, "onze" to 11, "doze" to 12, "treze" to 13, "catorze" to 14, "quatorze" to 14, "quinze" to 15, "dezasseis" to 16,
            "dezesseis" to 16, "dezassete" to 17, "dezessete" to 17, "dezoito" to 18, "dezanove" to 19, "dezenove" to 19,
            "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10,
            "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14, "fifteen" to 15, "sixteen" to 16, "seventeen" to 17,
            "eighteen" to 18, "nineteen" to 19,
        )
        val Tens = mapOf(
            "vinte" to 20, "trinta" to 30, "quarenta" to 40, "cinquenta" to 50, "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50,
        )
        val FiveMinutes = setOf(5, 10, 15, 20, 25)
        val MinuteWords = set("minuto minutos min mins minute minutes")
        val CountedThings = MinuteWords + set("hours hour dias dia days day pessoas people vezes times semanas weeks anos years meses months km quilometros euros caes gatos criancas kids")

        /** O que vem antes de uma hora. */
        val TimePreps = set("as pelas das ao at by around about for until till til before after from to since ate")
        val UntilWords = set("until till til ate")
        val WakeNeighbours = set("me up")
        val EverydayEnds = set("day days daily weekdays weekday weekends dias semana uteis everyday")
        val Joins = set("e mas and but")
        val Connectors = set("e and ou or")
        val Articles = set("o a do da ao no na meu minha pelo ir de para")
        val UpVerbs = set("wake waking woken get getting be me im got up")
        val WakeStems = list("acord|despert|levant|wake|woke|waking|alarm|rotina|routine")
        val SleepStems = list("deit|dorm|sleep|adormec")
        val EventWords = set(
            "entro entra entrar entramos entram comeco comeca comecar comecam inicio inicia saio sai sair parto parte abre fecha chega chegar chego " +
                "estar apanhar apanho marcado marcada vou jantar almocar almoco " +
                "start starts starting begin begins leave leaves leaving opens arrive arrives catch due booked scheduled dinner lunch im go going",
        )
        val ScheduledThings = set(
            "voo comboio autocarro barco reuniao aula aulas exame consulta entrevista teste turno flight train bus meeting class exam appointment interview shift",
        )

        /** O que pode estar entre a hora e a palavra que lhe diz respeito ("às 7 quero acordar"). */
        val AheadLinks = set("eu i e and o que quero preciso de tenho want need to por favor , ja then")
        val Links = set("as a o at e de da do das no na on in the para for by me ou or que i to wait espera nao and pelas ao it make lhe")
        val Corrections = set("alias afinal digo desculpa minto enganei espera actually sorry wait scratch")

        val PeriodWords = mapOf(
            "am" to Period.Am, "pm" to Period.Pm, "manha" to Period.Morning, "manhas" to Period.Morning, "morning" to Period.Morning,
            "mornings" to Period.Morning, "tarde" to Period.Afternoon, "tardes" to Period.Afternoon, "afternoon" to Period.Afternoon,
            "afternoons" to Period.Afternoon, "evening" to Period.Evening, "evenings" to Period.Evening, "noite" to Period.Night,
            "noites" to Period.Night, "night" to Period.Night, "nights" to Period.Night, "tonight" to Period.Night, "madrugada" to Period.Dawn,
        )
        val PeriodLinks = set("de da do a as na no em in the at on of desta esta this")
        val Dates = set("hoje amanha today tomorrow tonight")

        val DayNames: Map<String, Int> = buildMap {
            listOf(
                "domingo domingos sunday sundays", "segunda segundas monday mondays", "terca tercas tuesday tuesdays", "quarta quartas wednesday wednesdays",
                "quinta quintas thursday thursdays", "sexta sextas friday fridays", "sabado sabados saturday saturdays",
            ).forEachIndexed { bit, names -> names.split(' ').forEach { put(it, bit) } }
        }

        /** Da mais comprida à mais curta, para "todos os dias úteis" não ficar em "todos os dias". */
        val DayPhrases: List<Pair<String, Int>> = (
            list(
                "todos os dias|todo o dia|todos dias|cada dia|diariamente|every day|everyday|every single day|each day|all days|daily|" +
                    "todas as manhas|todas as noites|todas as tardes|every morning|every night|every evening|every afternoon|" +
                    "a semana toda|a semana inteira|toda a semana|all week|the whole week|sete dias por semana|7 dias por semana|seven days a week|7 days a week",
            ).map { it to Routine.AllDaysMask } +
                list(
                    "todos os dias uteis|dias uteis|dia util|todos os dias de semana|dias de semana|dia de semana|durante a semana|a semana|" +
                        "dias de trabalho|every weekday|weekdays|weekday|during the week|work days|workdays|working days",
                ).map { it to Routine.WeekDaysMask } +
                list("todos os fins de semana|fim de semana|fins de semana|fds|every weekend|weekends|weekend").map { it to Routine.WeekendMask }
            ).sortedByDescending { it.first.count { c -> c == ' ' } }

        val DayLinks = set("e and nem nor or ou a as o os ao aos na no nas nos de da do on the em mais plus also tambem")

        val Months: Map<String, Int> = buildMap {
            listOf(
                "janeiro january", "fevereiro february", "marco march", "abril april", "maio may", "junho june", "julho july", "agosto august",
                "setembro september", "outubro october", "novembro november", "dezembro december",
            ).forEachIndexed { n, names -> names.split(' ').forEach { put(it, n + 1) } }
        }

        /** O que a app não sabe fazer, ou o que não é um pedido para criar uma rotina. */
        val Unsupported = Regex(
            " (dia sim|semana sim|every other|every second|every few|every couple|biweekly|fortnight\\w*|alternat\\w*|alternad\\w*|quinzen\\w*|" +
                "mensal\\w*|monthly|mes|meses|months?|semanas|weeks|uma semana|in a week|a week from|de (dois|duas|tres|quatro|cinco|\\d+) em|" +
                "every (two|three|four|five|six|[2-6]) |a partir|starting (from |on |at )?(today|tomorrow|next|sunday|monday|tuesday|wednesday|thursday|friday|saturday)|" +
                "holidays?|feriados?|natal|christmas|pascoa|easter|ano novo|new year\\w*|sempre que|whenever|dias em que|days (when|that|i)|" +
                "(nao|nunca) (me )?(acord|despert)\\w*|dont wake|do not wake|never wake|esquece|nevermind|never mind|forget it|cancel that|deixa estar|" +
                "on the (first|second|third|fourth|fifth|\\w+teenth|\\w+tieth|tenth|sixth|seventh|eighth|ninth|eleventh|twelfth)) ",
        )
        val Commands = set("apaga apagar cancela cancelar elimina remove desliga desativa muda altera delete cancel disable change edit skip")
        val Once = Regex(" (uma vez|once|one time) ")
        val Weekly = Regex(" (vezes por semana|vez por semana|times a week|once a week|twice a week|weekly|semanalmente|every week|todas as semanas) ")
        val NextWeek = Regex(" (proxima semana|semana que vem|para a semana|semana seguinte|next week) ")
        val ThisWeek = Regex(" (esta semana|desta semana|nesta semana|this week) ")

        val NameTriggers = list(
            "chama lhe|chama a rotina|chama|chamada|chamado|que se chama|que se chame|chame se|com o nome de|com o nome|da lhe o nome de|da lhe o nome|" +
                "poe lhe o nome de|poe lhe o nome|de nome|o nome e|nome|intitulada|" +
                "call it|call this|call the routine|called|named|name it|with the name|the name is|label it|titled",
        )
        val NameStops = set("every todos todas nos aos as at para for on das pelas and,")
        val TrailingWords = set(
            "de da do das dos o a os as no na nos nas em para com por ao aos e the at on for to of with in by my and every todas todos so mesmo cedo early " +
                "que porque i eu me it is sempre each cada tambem please ja quero preciso ou or from ate until up depois",
        )
        val LeadingWords = set(
            "estar o a os as um uma ao aos no na nos nas do da de meu minha meus minhas eu me ir vou ter fazer poder conseguir dar apanhar la que tenho temos preciso quero queria gostava gostaria " +
                "the an my our i ive im have got to go going get for do catch can be at attend some start need want in would like id cria create nova new entro on",
        )
        val NotNames = set("nao not mim me you it them him her us cedo early tarde late que porque e and set mete poe marca antes depois before after and")
        val PhraseStops = set("porque pois que mas antes depois quando e and before after because cause cuz cos coz which that when but then so if se please ou or by")

        /** Um verbo sozinho como motivo vira o nome da coisa. */
        val Nouns = mapOf(
            "trabalhar" to "Trabalho", "treinar" to "Treino", "correr" to "Corrida", "estudar" to "Estudo", "nadar" to "Natação",
            "caminhar" to "Caminhada", "meditar" to "Meditação", "viajar" to "Viagem", "running" to "Run", "swimming" to "Swim",
        )
    }
}
