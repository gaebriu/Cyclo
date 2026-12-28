package com.gaebriu.cyclo.data

import com.gaebriu.cyclo.ui.routine.RepeatOption
import com.gaebriu.cyclo.ui.routine.RepeatOption.DuringWeek
import com.gaebriu.cyclo.ui.routine.RepeatOption.DuringWeekend
import com.gaebriu.cyclo.ui.routine.RepeatOption.Everyday
import com.gaebriu.cyclo.ui.routine.RepeatOption.JustOnce
import com.gaebriu.cyclo.ui.routine.RepeatOption.SelectedDays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Frases ditadas, em português e inglês. As marcadas com "transcrição real" saíram do reconhecedor do Android. */
class SpokenRoutineTest {
    // Segunda-feira, 28 de dezembro de 2026, 22:00.
    private val now = LocalDateTime.of(2026, 12, 28, 22, 0)
    private val today: LocalDate = now.toLocalDate()
    private val tomorrow = today.plusDays(1)
    private val friday = LocalDate.of(2027, 1, 1)

    private val sun = 1
    private val mon = 2
    private val tue = 4
    private val wed = 8
    private val thu = 16
    private val fri = 32
    private val sat = 64

    private val failures = ArrayList<String>()

    private fun ok(
        text: String,
        time: String,
        repeat: RepeatOption = JustOnce,
        days: Int = 0,
        name: String = "",
        date: LocalDate? = null,
        at: LocalDateTime = now,
    ) {
        val r = parseSpokenRoutine(text, at)
        val got = r?.let { "%d:%02d %s %d '%s' %s".format(it.hour, it.minute, it.repeat, if (it.repeat == SelectedDays) it.daysMask else 0, it.name, it.date) }
        val want = "$time $repeat $days '$name' $date"
        if (got != want) failures += "\"$text\"\n    esperado: $want\n    saiu:     $got"
    }

    private fun no(text: String, at: LocalDateTime = now) {
        parseSpokenRoutine(text, at)?.let { failures += "\"$text\"\n    devia falhar, saiu: $it" }
    }

    private fun check() = assertTrue("${failures.size} frases erradas:\n" + failures.joinToString("\n"), failures.isEmpty())

    @Test
    fun realTranscripts() {
        ok("acorda-me às 7:30 nos dias úteis para ir trabalhar", "7:30", DuringWeek, name = "Trabalho")
        ok("acorda-me às 7:00 às terças e quintas", "7:00", SelectedDays, tue or thu)
        ok("acorda-me às 7 as terças e Quintas", "7:00", SelectedDays, tue or thu)
        ok("amanhã tenho de acordar às 6:00 e um quarto para apanhar o comboio", "6:15", name = "Comboio", date = tomorrow)
        ok("todos os dias menos ao domingo às 8 menos um quarto chama no ginásio", "7:45", SelectedDays, 127 - sun, "Ginásio")
        ok("todos os dias menos ao domingo às 8 menos um quarto chama o ginásio", "7:45", SelectedDays, 127 - sun, "Ginásio")
        ok("I need to be up at 6:30 Tuesdays and Thursdays cuz I've got the gym before work", "6:30", SelectedDays, tue or thu, "Gym")
        ok("I need to be up at 6 30 Tuesdays and Thursdays cause I've got the gym before work", "6:30", SelectedDays, tue or thu, "Gym")
        ok("wake me up at 7:00 on weekdays", "7:00", DuringWeek)
        ok("Wake me up at 7 On weekdays", "7:00", DuringWeek)
        check()
    }

    @Test
    fun hoursInPortuguese() {
        ok("acorda-me às 6:30", "6:30")
        ok("acorda-me às 6h30", "6:30")
        ok("acorda-me às 6.30", "6:30")
        ok("acorda-me às 7", "7:00")
        ok("acorda-me às 7h", "7:00")
        ok("acorda-me às 7 horas", "7:00")
        ok("acorda-me às 7 horas e 20 minutos", "7:20")
        ok("acorda-me às 7 em ponto", "7:00")
        ok("acorda-me às 18h", "18:00")
        ok("quero acordar às seis e meia", "6:30")
        ok("quero acordar às sete e um quarto", "7:15")
        ok("quero acordar às 7 e um quarto", "7:15")
        ok("quero acordar às sete e três quartos", "7:45")
        ok("quero acordar às sete e vinte e cinco", "7:25")
        ok("quero acordar às 7 e 5", "7:05")
        ok("acorda-me às sete e trinta", "7:30")
        ok("acorda-me às vinte e duas e trinta", "22:30")
        ok("acorda-me às vinte e cinco", "20:05")
        ok("acorda-me a um quarto para as oito", "7:45")
        ok("acorda-me um quarto para as oito", "7:45")
        ok("acorda-me às dez para as oito", "7:50")
        ok("acorda-me às 5 para as 7", "6:55")
        ok("acorda-me às oito menos um quarto", "7:45")
        ok("acorda-me às oito menos dez", "7:50")
        ok("acorda-me ao meio-dia", "12:00")
        ok("acorda-me ao meio dia e meia", "12:30")
        ok("acorda-me à meia-noite", "0:00")
        ok("acorda-me às 12", "12:00")
        ok("acorda-me às 7 da manhã", "7:00")
        ok("acorda-me às 3 da tarde", "15:00")
        ok("acorda-me às 3 e meia da tarde", "15:30")
        ok("acorda-me às 9 da noite", "21:00")
        ok("acorda-me às 4 da madrugada", "4:00")
        ok("acorda-me à uma da tarde", "13:00")
        ok("acorda-me à uma e meia da tarde", "13:30")
        ok("acorda-me amanhã à tarde às 3", "15:00", date = tomorrow)
        ok("acorda-me às 3 de amanhã à tarde", "15:00", date = tomorrow)
        ok("acorda-me por volta das 7", "7:00")
        ok("acorda-me lá pelas 7 e meia", "7:30")
        ok("mete o despertador para as 7 e meia", "7:30")
        ok("põe um alarme para as 6 e 45", "6:45")
        ok("deixa-me dormir até às 9", "9:00")
        ok("tenho de estar a pé às 6", "6:00")
        ok("quero levantar-me às 8", "8:00")
        ok("às 7 acorda-me", "7:00")
        check()
    }

    @Test
    fun hoursInEnglish() {
        ok("wake me up at 7 am", "7:00")
        ok("wake me up at 7am", "7:00")
        ok("wake me up at 6:30 p.m.", "18:30")
        ok("wake me up at 6:30 a.m.", "6:30")
        ok("wake me up at seven p.m.", "19:00")
        ok("wake me up at half past six", "6:30")
        ok("wake me up at quarter to seven", "6:45")
        ok("wake me up at a quarter to seven", "6:45")
        ok("wake me up at quarter past seven", "7:15")
        ok("wake me up at ten to seven", "6:50")
        ok("wake me up at twenty past seven", "7:20")
        ok("wake me up at six thirty", "6:30")
        ok("wake me up at six forty five", "6:45")
        ok("wake me up at seven oh five", "7:05")
        ok("wake me up at 630", "6:30")
        ok("wake me up at 7 o'clock", "7:00")
        ok("wake me up at midnight", "0:00")
        ok("wake me up at noon", "12:00")
        ok("wake me up at 12 am", "0:00")
        ok("wake me up at 12 pm", "12:00")
        ok("wake me up at 5 in the afternoon", "17:00")
        ok("wake me up at 8 in the evening", "20:00")
        ok("wake me up at 3 tomorrow afternoon", "15:00", date = tomorrow)
        ok("wake me up at 11 at night", "23:00")
        ok("wake me up at 7 in the morning", "7:00")
        ok("I want to get up around 8", "8:00")
        ok("let me sleep until 9", "9:00")
        ok("set an alarm for 6:45", "6:45")
        ok("um wake me up at uh 7 please", "7:00")
        ok("wake me up at like 7", "7:00")
        check()
    }

    @Test
    fun severalHours() {
        ok("entro às 9, acorda-me às 7 e meia", "7:30")
        ok("entro às 9 acorda-me às 7 e meia", "7:30")
        ok("acorda-me às 7 e meia que entro às 9", "7:30")
        ok("acorda-me às 7 e às 9 entro no trabalho", "7:00", name = "Trabalho")
        ok("às 9 entro às 7 acorda-me", "7:00")
        ok("reunião às 9 acorda-me às 7", "7:00", name = "Reunião")
        ok("acorda-me às 7 tenho reunião às 9", "7:00", name = "Reunião")
        ok("trabalho das 9 às 5, acorda-me às 7", "7:00")
        ok("acorda-me uma hora antes do trabalho, que é às 9", "8:00", name = "Trabalho")
        ok("acorda-me uma hora antes do trabalho que é às 9", "8:00", name = "Trabalho")
        ok("entro no trabalho às 9, acorda-me uma hora e meia antes", "7:30", name = "Trabalho")
        ok("acorda-me meia hora antes das 9", "8:30")
        ok("acorda-me duas horas antes do voo das 10 e meia", "8:30", name = "Voo")
        ok("I start work at 9, wake me up at 7:30", "7:30", name = "Work")
        ok("wake me up at 7 for my flight at 10", "7:00", name = "Flight")
        ok("wake me up an hour before work which is at 9", "8:00", name = "Work")
        ok("wake me up 45 minutes before my 9 am meeting", "8:15", name = "Meeting")
        ok("wake me up an hour and a half before work, I start at 9", "7:30", name = "Work")
        ok("my class starts at 8:30 so wake me up at 7", "7:00", name = "Class")
        ok("acorda-me daqui a 8 horas", "6:00", date = tomorrow)
        ok("wake me up in 30 minutes", "22:30", date = today)
        check()
    }

    @Test
    fun corrections() {
        ok("acorda-me às 7, não, às 7 e meia", "7:30")
        ok("acorda-me às 7 não às 7 e meia", "7:30")
        ok("acorda-me às 7 não espera às 8", "8:00")
        ok("acorda-me às 7 quer dizer 7 e meia", "7:30")
        ok("acorda-me às 7 ou melhor às 8", "8:00")
        ok("acorda-me às 7 aliás às 7 e um quarto na sexta", "7:15", date = friday)
        ok("acorda-me às 8 e não às 7", "8:00")
        ok("acorda-me às 8 em vez das 7", "8:00")
        ok("acorda-me na segunda não na terça às 7", "7:00", date = tomorrow)
        ok("wake me up at 7 no 7:30", "7:30")
        ok("wake me up at 7 actually make it 8", "8:00")
        ok("wake me up at 7 I mean 7:30 on weekdays", "7:30", DuringWeek)
        ok("wake me up at 8 not 7", "8:00")
        ok("wake me up at 8 instead of 7", "8:00")
        ok("wake me up on Monday no wait Tuesday at 7", "7:00", date = tomorrow)
        check()
    }

    @Test
    fun repeatsInPortuguese() {
        ok("acorda-me todos os dias às 7", "7:00", Everyday)
        ok("às 7 todas as manhãs", "7:00", Everyday)
        ok("acorda-me às 7 à semana", "7:00", DuringWeek)
        ok("acorda-me às 7 durante a semana", "7:00", DuringWeek)
        ok("acorda-me às 7 todos os dias úteis", "7:00", DuringWeek)
        ok("acorda-me às 7 de segunda a sexta", "7:00", DuringWeek)
        ok("acorda-me às 7 de segunda-feira a quinta-feira", "7:00", SelectedDays, mon or tue or wed or thu)
        ok("acorda-me às 9 ao fim de semana", "9:00", DuringWeekend)
        ok("acorda-me às 9 aos fins-de-semana", "9:00", DuringWeekend)
        ok("acorda-me às 9 ao sábado e ao domingo", "9:00", DuringWeekend)
        ok("acorda-me às 7 às segundas, quartas e sextas", "7:00", SelectedDays, mon or wed or fri)
        ok("acorda-me às 7 na segunda e na quarta", "7:00", SelectedDays, mon or wed)
        ok("acorda-me às sextas às 7", "7:00", SelectedDays, fri)
        ok("acorda-me todas as sextas às 7", "7:00", SelectedDays, fri)
        ok("acorda-me ao domingo às 10", "10:00", SelectedDays, sun)
        ok("acorda-me às 7 todos os dias menos ao fim de semana", "7:00", DuringWeek)
        ok("acorda-me às 7 todos os dias exceto sábado e domingo", "7:00", DuringWeek)
        ok("acorda-me às 7 todos os dias mas não à quarta", "7:00", SelectedDays, 127 - wed)
        ok("acorda-me às 7 nos dias úteis menos à sexta", "7:00", SelectedDays, mon or tue or wed or thu)
        ok("acorda-me às 8 nos dias úteis e ao sábado", "8:00", SelectedDays, 127 - sun)
        ok("acorda-me às 7 na sexta", "7:00", date = friday)
        ok("acorda-me às 7 na sexta-feira", "7:00", date = friday)
        ok("acorda-me às 7 na próxima sexta", "7:00", date = friday)
        ok("acorda-me às 7 da manhã de quarta", "7:00", date = LocalDate.of(2026, 12, 30))
        ok("acorda-me só uma vez às 7", "7:00")
        ok("acorda-me às 7 na segunda", "7:00", date = LocalDate.of(2027, 1, 4))
        ok("acorda-me às 23 na segunda", "23:00", date = today)
        ok("acorda-me na sexta da próxima semana às 7", "7:00", date = LocalDate.of(2027, 1, 8))
        check()
    }

    @Test
    fun repeatsInEnglish() {
        ok("wake me up every day at 7", "7:00", Everyday)
        ok("wake me up at 7 daily", "7:00", Everyday)
        ok("wake me up every morning at 7", "7:00", Everyday)
        ok("wake me up at 7 Monday to Thursday", "7:00", SelectedDays, mon or tue or wed or thu)
        ok("wake me up at 7 Monday through Friday", "7:00", DuringWeek)
        ok("wake me up at 9 on the weekend", "9:00", DuringWeekend)
        ok("wake me up at 9 on weekends", "9:00", DuringWeekend)
        ok("wake me up at 7 every day except Sunday", "7:00", SelectedDays, 127 - sun)
        ok("wake me up at 7 every day but Sunday", "7:00", SelectedDays, 127 - sun)
        ok("wake me up at 7 every day but not on Saturday or Sunday", "7:00", DuringWeek)
        ok("wake me up at 7 every weekday except Friday", "7:00", SelectedDays, mon or tue or wed or thu)
        ok("wake me up at 7 on Monday, Wednesday and Friday", "7:00", SelectedDays, mon or wed or fri)
        ok("wake me up every Friday at 7", "7:00", SelectedDays, fri)
        ok("wake me up on Fridays at 7", "7:00", SelectedDays, fri)
        ok("wake me up on Friday at 7", "7:00", date = friday)
        ok("wake me up this Friday at 7", "7:00", date = friday)
        ok("wake me up on Friday mornings at 7", "7:00", SelectedDays, fri)
        ok("wake me up once a week on Friday at 7", "7:00", SelectedDays, fri)
        ok("wake me up tomorrow at 7", "7:00", date = tomorrow)
        ok("wake me up the day after tomorrow at 7", "7:00", date = tomorrow.plusDays(1))
        ok("wake me up at 7 just once", "7:00")
        check()
    }

    @Test
    fun certainDays() {
        val morning = today.atTime(8, 0)
        ok("acorda-me amanhã às 10", "10:00", date = tomorrow, at = morning)
        ok("acorda-me hoje às 10", "10:00", date = today, at = morning)
        ok("acorda-me às 10", "10:00", at = morning)
        ok("acorda-me depois de amanhã às 7", "7:00", date = tomorrow.plusDays(1))
        ok("acorda-me dia 15 às 7", "7:00", date = LocalDate.of(2027, 1, 15))
        ok("acorda-me no dia 5 de março às 6 e meia", "6:30", date = LocalDate.of(2027, 3, 5))
        ok("acorda-me na sexta dia 1 às 7", "7:00", date = friday)
        ok("wake me up on January 5th at 7", "7:00", date = LocalDate.of(2027, 1, 5))
        ok("wake me up on the 5th at 7", "7:00", date = LocalDate.of(2027, 1, 5))
        ok("acorda-me daqui a 3 dias às 7", "7:00", date = today.plusDays(3))
        ok("acorda-me hoje à noite às 11", "23:00", date = today)
        ok("acorda-me esta noite às 3", "3:00", date = tomorrow)
        // Depois da meia-noite, "amanhã" é a manhã que aí vem.
        ok("acorda-me amanhã às 7", "7:00", date = today, at = today.atTime(0, 30))
        // Só há dúvida com "next" quando o dia ainda vem nesta semana.
        ok("wake me up next Monday at 7", "7:00", date = LocalDate.of(2027, 1, 4))
        no("wake me up next Friday at 7")
        no("acorda-me hoje às 7", at = morning)
        no("wake me up today at 7", at = morning)
        no("acorda-me na sexta dia 15 de março às 7")
        no("acorda-me dia 31 de fevereiro às 7")
        check()
    }

    @Test
    fun names() {
        ok("acorda-me às 7 nos dias úteis, chama-lhe Trabalho", "7:00", DuringWeek, name = "Trabalho")
        ok("cria uma rotina chamada Ginásio às 6 da manhã às terças", "6:00", SelectedDays, tue, "Ginásio")
        ok("chama-lhe treino da manhã e acorda-me às 7", "7:00", name = "Treino da manhã")
        ok("acorda-me às 7 e dá-lhe o nome de Escola", "7:00", name = "Escola")
        ok("wake me up at 7 and call it Gym", "7:00", name = "Gym")
        ok("wake me up at 7, call it Leg day, on Mondays", "7:00", SelectedDays, mon, "Leg day")
        ok("create a routine called morning run at 6 every day", "6:00", Everyday, name = "Morning run")
        ok("call it Sunday lunch and wake me up at 11", "11:00", name = "Sunday lunch")
        ok("call me at 7", "7:00")
        ok("chama-me às 7", "7:00")
        ok("acorda-me às 7 para ir ao ginásio", "7:00", name = "Ginásio")
        ok("acorda-me às 7 para o ginásio", "7:00", name = "Ginásio")
        ok("acorda-me às 7 porque tenho uma reunião", "7:00", name = "Reunião")
        ok("acorda-me às 7 que tenho um exame de matemática", "7:00", name = "Exame de matemática")
        ok("acorda-me às 7 para levar os miúdos à escola", "7:00", name = "Levar os miúdos à escola")
        ok("acorda-me às 7 para passear o cão", "7:00", name = "Passear o cão")
        ok("acorda-me às 7 para tomar o pequeno-almoço", "7:00", name = "Tomar o pequeno-almoço")
        ok("acorda-me às 6 porque vou correr", "6:00", name = "Corrida")
        ok("acorda-me às 7 por causa do dentista", "7:00", name = "Dentista")
        ok("ginásio às 7 todas as terças", "7:00", SelectedDays, tue, "Ginásio")
        ok("hum acorda-me tipo às 7 se faz favor", "7:00")
        ok("wake me up at 7 for work", "7:00", name = "Work")
        ok("wake me up at 7 for work on weekdays", "7:00", DuringWeek, name = "Work")
        ok("wake me up at 7 to go to the gym", "7:00", name = "Gym")
        ok("wake me up at 7 to walk the dog", "7:00", name = "Walk the dog")
        ok("wake me up at 7 so I can study", "7:00", name = "Study")
        ok("wake me up at 5 I have to catch a train", "5:00", name = "Train")
        ok("gym at 7 on Mondays", "7:00", SelectedDays, mon, "Gym")
        ok("acorda-me às 7 para não chegar atrasado", "7:00")
        ok("preciso de acordar às 7", "7:00")
        ok("acorda me acorda me às às 7", "7:00")
        parseSpokenRoutine("acorda-me às 7 e chama-lhe " + "muito ".repeat(20), now)!!.let {
            assertTrue(it.name.length <= 39)
        }
        check()
    }

    @Test
    fun phrasesThatMustFail() {
        listOf(
            "", "   ", "olá", "acorda-me", "acorda-me cedo", "acorda-me amanhã", "wake me up tomorrow", "todos os dias",
            "chama-lhe ginásio", "quero dormir 8 horas", "I slept 8 hours", "tenho 2 cães e 3 gatos", "acorda-me às 27",
            "acorda-me às 7:75", "acorda-me às 7 ou às 8", "wake me up at 7 or 8", "wake me up at 7 or 7:30 I have the gym",
            "acorda-me às 7 à semana e às 9 ao fim de semana", "wake me up at 7 on weekdays and at 9 on weekends",
            "acorda-me às 7 para o ginásio e às 9 para o trabalho",
            "acorda-me às 7 dia sim dia não", "wake me up at 7 every other day", "acorda-me às 7 de duas em duas semanas",
            "acorda-me às 7 de dois em dois dias", "wake me up every two weeks at 7", "wake me up at 7 every other Friday",
            "acorda-me às 7 na segunda ou na terça", "acorda-me às 7 todos os meses", "acorda-me às 7 no Natal",
            "acorda-me às 7 todos os dias menos nos feriados", "acorda-me às 7 a partir de segunda",
            "acorda-me às 7 durante duas semanas", "acorda-me às 7 duas vezes por semana", "acorda-me às 7 este fim de semana",
            "não me acordes às 7", "don't wake me up at 7", "apaga a rotina das 7", "delete my 7 am routine",
            "muda a rotina das 7 para as 8", "acorda-me às 7 esquece",
            "vou deitar-me às 11", "I go to bed at 11", "entro às 9", "tenho reunião às 9", "I have a meeting at 9",
            "wake me up for my flight at 10", "acorda-me antes das 8", "wake me up after 7", "trabalho das 9 às 5",
            "acorda-me uma hora antes do trabalho", "wake me up an hour before work", "acorda-me uma hora antes do trabalho que é às 2",
            "acorda-me às 8, não às 7", "acorda-me às 7 da manhã e às 7 da tarde", "acorda-me às 15 da manhã",
            "acorda-me às 7 sempre que tenho aulas", "acorda-me às 7 todos os dias e amanhã",
        ).forEach { no(it) }
        check()
    }

    /** Frases mais soltas, como se fala. */
    @Test
    fun looseSpeech() {
        ok("olha amanhã tenho de estar no aeroporto às 9 por isso acorda-me às 6 e meia", "6:30", name = "Aeroporto", date = tomorrow)
        ok("preciso que me acordes às 6 e 20 de segunda a quinta porque tenho aulas", "6:20", SelectedDays, mon or tue or wed or thu, "Aulas")
        ok("eu queria acordar às 7 e tal", "7:00")
        ok("às segundas e quartas tenho natação às 8 acorda-me às 7", "7:00", SelectedDays, mon or wed, "Natação")
        ok("quero ir correr ao sábado acorda-me às 8", "8:00", SelectedDays, sat, "Corrida")
        ok("mete aí um alarme às 7 menos 10 para a escola nos dias de semana", "6:50", DuringWeek, name = "Escola")
        ok("durante a semana levanto-me às 7 e 10", "7:10", DuringWeek)
        ok("nova rotina 7 da manhã todos os dias", "7:00", Everyday)
        ok("às 6 da manhã de terça tenho um voo", "6:00", name = "Voo", date = tomorrow)
        ok("acordar 7 e meia", "7:30")
        ok("acorda-me amanhã 8 horas da manhã", "8:00", date = tomorrow)
        ok("acorda-me às oito da manhã aos domingos para ir à missa", "8:00", SelectedDays, sun, "Missa")
        ok("I've got an exam tomorrow so wake me up at 6 45", "6:45", name = "Exam", date = tomorrow)
        ok("can you wake me up at 8 on Saturday please", "8:00", date = LocalDate.of(2027, 1, 2))
        ok("I'd like to get up at 6 on Tuesdays to go swimming", "6:00", SelectedDays, tue, "Swim")
        ok("I need to wake up by 7 tomorrow", "7:00", date = tomorrow)
        ok("I have work at 9 so I need to wake up at 7:15 every weekday", "7:15", DuringWeek, name = "Work")
        ok("new routine for school Monday to Friday 7 am", "7:00", DuringWeek, name = "School")
        ok("set a gym alarm for 5:30 am on Mondays and Fridays", "5:30", SelectedDays, mon or fri)
        ok("wake me up at 9 on Saturdays and Sundays", "9:00", DuringWeekend)
        ok("get me up at half seven", "7:30")
        ok("wake me at 7 to make breakfast for the kids", "7:00", name = "Make breakfast for the kids")
        ok("gym 6 am Monday Wednesday Friday", "6:00", SelectedDays, mon or wed or fri, "Gym")
        ok("wake me up weekdays 7", "7:00", DuringWeek)
        ok("yoga aos sábados às 9 e meia", "9:30", SelectedDays, sat, "Yoga")
        ok("acorda-me às 7 para a aula de inglês na quarta", "7:00", name = "Aula de inglês", date = LocalDate.of(2026, 12, 30))
        ok("acorda-me às 7 para trabalhar no café", "7:00", name = "Trabalhar no café")
        ok("acorda-me às 7 da manhã porque à noite trabalho até tarde", "7:00")
        ok("amanhã não me posso atrasar acorda-me às 7", "7:00", date = tomorrow)
        ok("acorda-me às 6 e 30 para apanhar o autocarro das 7 e meia", "6:30", name = "Autocarro")
        ok("acorda-me às 7 e um quarto não me deixes dormir mais", "7:15")
        ok("despertador 7h45 dias úteis", "7:45", DuringWeek)
        ok("de segunda a sexta às 7 e chama-lhe Escola", "7:00", DuringWeek, name = "Escola")
        ok("wake me up at 7 a.m. on Monday for a doctor's appointment", "7:00", name = "Doctor's appointment", date = LocalDate.of(2027, 1, 4))
        ok("wake me up at 6 tomorrow I have a flight at 9:30", "6:00", name = "Flight", date = tomorrow)
        ok("every Monday and Wednesday wake me up at 6:15 for swimming practice", "6:15", SelectedDays, mon or wed, "Swimming practice")
        ok("acorda-me às 7 e à minha irmã às 8", "7:00")
        no("quanto é 7 mais 8")
        no("tenho 7 rotinas")
        no("wake me up in the morning")
        no("acorda-me às 7 na sexta e amanhã")
        no("acorda-me daqui a pouco")
        no("quero dormir até tarde")
        no("acorda-me às 7 e meia ou assim às 8")
        no("the train leaves at 7")
        no("what time is it")
        no("são 7 e meia ou 8")
        no("acorda-me entre as 7 e as 8")
        no("wake me up between 7 and 8")
        no("acorda-me às 7 nas próximas duas semanas")
        no("acorda-me às 7 na primeira segunda do mês")
        no("acorda-me às 7 até sexta")
        no("wake me up at 7 until Friday")
        check()
    }

    /** A âncora faz a "Only once" acordar no dia pedido (Routine.onceWake), também com a hora a mudar. */
    @Test
    fun anchorKeepsTheDay() {
        val zone = ZoneId.of("Europe/Lisbon")
        val at = LocalDateTime.of(2027, 3, 26, 8, 0)
        for (text in listOf("acorda-me amanhã às 10", "acorda-me no domingo às 10", "acorda-me dia 1 às 10", "acorda-me hoje às 10")) {
            val r = parseSpokenRoutine(text, at)!!
            val anchor = r.anchorMillis(at.atZone(zone).toInstant().toEpochMilli(), zone)
            val routine = Routine(1, "", r.hour, r.minute, r.repeat, r.daysMask, active = true, anchorMillis = anchor)
            assertEquals(text, r.date!!.atTime(10, 0), routine.nextWake(at, zone))
        }
    }

    /** Editar ou voltar a ligar uma "Only once" marcada para sexta não a traz para hoje. */
    @Test
    fun renewingKeepsAFutureDay() {
        val zone = ZoneId.of("Europe/Lisbon")
        val nowMillis = now.atZone(zone).toInstant().toEpochMilli()
        val spoken = parseSpokenRoutine("acorda-me na sexta às 7", now)!!
        val routine = Routine(1, "", 7, 0, JustOnce, 0, active = true, anchorMillis = spoken.anchorMillis(nowMillis, zone))
        assertEquals(friday, routine.copy(anchorMillis = routine.renewedAnchor(nowMillis)).onceWake(zone).toLocalDate())
        // Já passada, volta a valer para a próxima hora; com repetição, a âncora é sempre a de agora.
        assertEquals(nowMillis, routine.copy(anchorMillis = 5).renewedAnchor(nowMillis))
        assertEquals(nowMillis, routine.copy(repeat = Everyday).renewedAnchor(nowMillis))
    }
}
