package com.example.data

/**
 * Traductor local 100% gratuito en Kotlin (cero llamadas a la API o IA) para
 * convertir al español estados, downs, encabezados y narraciones jugada a jugada
 * de Fútbol Americano (NFL / NCAA) y Fútbol Soccer manteniendo intactos los nombres propios.
 */
internal object PlayByPlayTranslator {

    // -------------------------------------------------------------------------
    // FÚTBOL AMERICANO (NFL / NCAA)
    // -------------------------------------------------------------------------

    fun translateAmericanStatus(
        status: MatchStatus,
        period: Int,
        rawDetail: String,
        clockDisplay: String,
        localTime: String
    ): String {
        val lower = rawDetail.trim().lowercase()
        return when (status) {
            MatchStatus.PRE -> when {
                "postponed" in lower -> "Pospuesto"
                "canceled" in lower || "cancelled" in lower -> "Cancelado"
                "delayed" in lower -> "Retrasado"
                else -> "Programado $localTime"
            }
            MatchStatus.POST -> when {
                period > 4 || "ot" in lower || "overtime" in lower -> "Finalizado (TE)"
                else -> "Finalizado"
            }
            MatchStatus.LIVE -> when {
                "halftime" in lower || lower == "ht" -> "Medio Tiempo"
                "two-minute" in lower || "2-minute" in lower -> "Pausa de los 2 Min."
                "delayed" in lower -> "Retrasado"
                "end of 1st" in lower || ("end" in lower && period == 1) -> "Fin del 1.er cuarto"
                "end of 2nd" in lower || ("end" in lower && period == 2) -> "Fin del 2.º cuarto"
                "end of 3rd" in lower || ("end" in lower && period == 3) -> "Fin del 3.er cuarto"
                "end of 4th" in lower || ("end" in lower && period == 4) -> "Fin del 4.º cuarto"
                "end of" in lower -> "Fin Q$period"
                period > 4 -> "TE • $clockDisplay"
                else -> "Q$period • $clockDisplay"
            }
        }
    }

    fun formatSpanishDown(down: Int, distance: Int, yardsToEndzone: Int): String {
        val ord = when (down) {
            1 -> "1.ª"
            2 -> "2.ª"
            3 -> "3.ª"
            4 -> "4.ª"
            else -> "${down}.ª"
        }
        val distStr = if (distance >= yardsToEndzone && yardsToEndzone in 1..10) "Gol" else distance.toString()
        return "$ord y $distStr"
    }

    fun translateDownAndDistance(rawDownText: String): String {
        val trimmed = rawDownText.trim()
        if (trimmed.isBlank()) return ""

        // e.g. "1st & 10", "2nd & 7", "3rd & Goal", "4th & Inches", "1st and 10"
        val ampMatch = Regex(
            """^\s*(1st|2nd|3rd|4th|\d+th)\s*(?:&|and)\s*(Goal|Inches|Inch|\d+)\s*$""",
            RegexOption.IGNORE_CASE
        ).find(trimmed)
        if (ampMatch != null) {
            val ord = when (ampMatch.groupValues[1].lowercase()) {
                "1st" -> "1.ª"
                "2nd" -> "2.ª"
                "3rd" -> "3.ª"
                "4th" -> "4.ª"
                else -> ampMatch.groupValues[1].replace(Regex("(?i)th"), ".ª")
            }
            val rawDist = ampMatch.groupValues[2]
            val dist = when {
                rawDist.equals("goal", ignoreCase = true) -> "Gol"
                rawDist.startsWith("inch", ignoreCase = true) -> "Pulgadas"
                else -> rawDist
            }
            return "$ord y $dist"
        }

        // e.g. "1ST DOWN", "2ND DOWN", "3rd Down", "4th Down"
        val lower = trimmed.lowercase()
        return when {
            lower == "1st down" -> "1.ª y 10"
            lower == "2nd down" -> "2.ª oportunidad"
            lower == "3rd down" -> "3.ª oportunidad"
            lower == "4th down" -> "4.ª oportunidad"
            else -> trimmed
                .replace(Regex("\\b1st\\s*&\\s*Goal\\b", RegexOption.IGNORE_CASE), "1.ª y Gol")
                .replace(Regex("\\b2nd\\s*&\\s*Goal\\b", RegexOption.IGNORE_CASE), "2.ª y Gol")
                .replace(Regex("\\b3rd\\s*&\\s*Goal\\b", RegexOption.IGNORE_CASE), "3.ª y Gol")
                .replace(Regex("\\b4th\\s*&\\s*Goal\\b", RegexOption.IGNORE_CASE), "4.ª y Gol")
                .replace(Regex("\\b1st\\s*&\\s*Inches\\b", RegexOption.IGNORE_CASE), "1.ª y Pulgadas")
                .replace(Regex("\\b2nd\\s*&\\s*Inches\\b", RegexOption.IGNORE_CASE), "2.ª y Pulgadas")
                .replace(Regex("\\b3rd\\s*&\\s*Inches\\b", RegexOption.IGNORE_CASE), "3.ª y Pulgadas")
                .replace(Regex("\\b4th\\s*&\\s*Inches\\b", RegexOption.IGNORE_CASE), "4.ª y Pulgadas")
                .replace(Regex("\\b1st\\s*&\\s*(\\d+)\\b", RegexOption.IGNORE_CASE), "1.ª y $1")
                .replace(Regex("\\b2nd\\s*&\\s*(\\d+)\\b", RegexOption.IGNORE_CASE), "2.ª y $1")
                .replace(Regex("\\b3rd\\s*&\\s*(\\d+)\\b", RegexOption.IGNORE_CASE), "3.ª y $1")
                .replace(Regex("\\b4th\\s*&\\s*(\\d+)\\b", RegexOption.IGNORE_CASE), "4.ª y $1")
                .replace(Regex("\\b1st\\s+down\\b", RegexOption.IGNORE_CASE), "1.ª y 10")
                .replace(Regex("\\b2nd\\s+down\\b", RegexOption.IGNORE_CASE), "2.ª oportunidad")
                .replace(Regex("\\b3rd\\s+down\\b", RegexOption.IGNORE_CASE), "3.ª oportunidad")
                .replace(Regex("\\b4th\\s+down\\b", RegexOption.IGNORE_CASE), "4.ª oportunidad")
        }
    }

    fun translateAmericanActionHeader(rawType: String, kindHint: EventKind? = null): String {
        val clean = rawType.trim()
        val lower = clean.lowercase()
        if (clean.isBlank()) {
            return when (kindHint) {
                EventKind.GOAL -> "Touchdown (Anotación)"
                EventKind.SHOT -> "Gol de Campo"
                EventKind.PENALTY_GOAL -> "Safety (2 Pts)"
                EventKind.YELLOW_CARD -> "Castigo"
                EventKind.RED_CARD -> "Entrega de Balón"
                else -> "Jugada"
            }
        }
        return when {
            "pass incompletion" in lower || "incomplete pass" in lower -> "Pase Incompleto"
            "pass reception" in lower || "pass completion" in lower || "complete pass" in lower -> "Pase Completo"
            "passing touchdown" in lower -> "Touchdown por Pase"
            "rushing touchdown" in lower -> "Touchdown Terrestre"
            "interception" in lower -> "Intercepción"
            "fumble" in lower -> "Balón Suelto"
            lower == "sack" || "qb sack" in lower || "sacked" in lower -> "Captura al QB"
            lower == "rush" || lower == "rushing play" || "rush " in lower -> "Acarreo"
            lower == "pass" || lower == "passing play" -> "Jugada de Pase"
            "touchdown" in lower -> "Touchdown (Anotación)"
            "field goal good" in lower -> "Gol de Campo (Bueno)"
            "field goal missed" in lower -> "Gol de Campo Fallado"
            "field goal blocked" in lower -> "Gol de Campo Bloqueado"
            "field goal" in lower -> "Gol de Campo"
            "extra point good" in lower -> "Punto Extra (Bueno)"
            "extra point missed" in lower -> "Punto Extra Fallado"
            "extra point" in lower || "pat" == lower -> "Punto Extra"
            "two-point" in lower || "2pt" in lower || "two point" in lower -> "Conversión de 2 Puntos"
            "blocked punt" in lower -> "Despeje Bloqueado"
            lower == "punt" || "punt" in lower -> "Despeje"
            "kickoff" in lower -> "Saque Inicial (Kickoff)"
            "penalty" in lower -> "Castigo"
            "end period" in lower || "end of quarter" in lower -> "Fin de Cuarto"
            "end of half" in lower -> "Fin de la Mitad"
            "end of game" in lower -> "Fin del Partido"
            "two-minute warning" in lower || "2-minute warning" in lower -> "Pausa de los 2 Minutos"
            "official timeout" in lower -> "Tiempo Fuera Oficial"
            "timeout" in lower -> "Tiempo Fuera"
            "safety" in lower -> "Safety (2 Pts)"
            "kneel" in lower -> "Rodilla a Tierra"
            "spike" in lower -> "Balón Azotado (Spike)"
            "1st down" in lower -> "1.ª y 10"
            "2nd down" in lower -> "2.ª oportunidad"
            "3rd down" in lower -> "3.ª oportunidad"
            "4th down" in lower -> "4.ª oportunidad"
            else -> translateAmericanPlayText(clean)
        }
    }

    private val americanPlayReplacements: List<Pair<Regex, String>> by lazy {
        listOf(
            // Quarter / period / clock status markers
            Regex("\\bEnd of 1st quarter\\b", RegexOption.IGNORE_CASE) to "Fin del 1.er cuarto",
            Regex("\\bEnd of 2nd quarter\\b", RegexOption.IGNORE_CASE) to "Fin del 2.º cuarto",
            Regex("\\bEnd of 3rd quarter\\b", RegexOption.IGNORE_CASE) to "Fin del 3.er cuarto",
            Regex("\\bEnd of 4th quarter\\b", RegexOption.IGNORE_CASE) to "Fin del 4.º cuarto",
            Regex("\\bEnd of first quarter\\b", RegexOption.IGNORE_CASE) to "Fin del 1.er cuarto",
            Regex("\\bEnd of second quarter\\b", RegexOption.IGNORE_CASE) to "Fin del 2.º cuarto",
            Regex("\\bEnd of third quarter\\b", RegexOption.IGNORE_CASE) to "Fin del 3.er cuarto",
            Regex("\\bEnd of fourth quarter\\b", RegexOption.IGNORE_CASE) to "Fin del 4.º cuarto",
            Regex("\\bEnd of 1st half\\b", RegexOption.IGNORE_CASE) to "Fin de la 1.ª mitad",
            Regex("\\bEnd of half\\b", RegexOption.IGNORE_CASE) to "Fin de la mitad",
            Regex("\\bEnd of overtime\\b", RegexOption.IGNORE_CASE) to "Fin del tiempo extra",
            Regex("\\bEnd of game\\b", RegexOption.IGNORE_CASE) to "Fin del partido",
            Regex("\\bTwo-Minute Warning\\b", RegexOption.IGNORE_CASE) to "Pausa de los 2 Minutos",
            Regex("\\bOfficial Timeout\\b", RegexOption.IGNORE_CASE) to "Tiempo fuera oficial",
            Regex("\\bTimeout #(\\d+) by\\b", RegexOption.IGNORE_CASE) to "Tiempo fuera #$1 de",
            Regex("\\bTimeout by\\b", RegexOption.IGNORE_CASE) to "Tiempo fuera de",
            Regex("\\b1st quarter\\b", RegexOption.IGNORE_CASE) to "1.er cuarto",
            Regex("\\b2nd quarter\\b", RegexOption.IGNORE_CASE) to "2.º cuarto",
            Regex("\\b3rd quarter\\b", RegexOption.IGNORE_CASE) to "3.er cuarto",
            Regex("\\b4th quarter\\b", RegexOption.IGNORE_CASE) to "4.º cuarto",

            // Formations inside parentheses
            Regex("\\(No Huddle, Shotgun\\)", RegexOption.IGNORE_CASE) to "(Sin reunión, formación escopeta)",
            Regex("\\(No Huddle\\)", RegexOption.IGNORE_CASE) to "(Sin reunión)",
            Regex("\\(Shotgun\\)", RegexOption.IGNORE_CASE) to "(Escopeta)",
            Regex("\\(Punt formation\\)", RegexOption.IGNORE_CASE) to "(Formación de despeje)",
            Regex("\\(Field Goal formation\\)", RegexOption.IGNORE_CASE) to "(Formación de gol de campo)",

            // Passing plays (specific directional patterns FIRST)
            Regex("\\bpass complete short right to\\b", RegexOption.IGNORE_CASE) to "pase completo corto a la derecha para",
            Regex("\\bpass complete short left to\\b", RegexOption.IGNORE_CASE) to "pase completo corto a la izquierda para",
            Regex("\\bpass complete short middle to\\b", RegexOption.IGNORE_CASE) to "pase completo corto al centro para",
            Regex("\\bpass complete deep right to\\b", RegexOption.IGNORE_CASE) to "pase completo profundo a la derecha para",
            Regex("\\bpass complete deep left to\\b", RegexOption.IGNORE_CASE) to "pase completo profundo a la izquierda para",
            Regex("\\bpass complete deep middle to\\b", RegexOption.IGNORE_CASE) to "pase completo profundo al centro para",
            Regex("\\bpass incomplete short right to\\b", RegexOption.IGNORE_CASE) to "pase incompleto corto a la derecha hacia",
            Regex("\\bpass incomplete short left to\\b", RegexOption.IGNORE_CASE) to "pase incompleto corto a la izquierda hacia",
            Regex("\\bpass incomplete short middle to\\b", RegexOption.IGNORE_CASE) to "pase incompleto corto al centro hacia",
            Regex("\\bpass incomplete deep right to\\b", RegexOption.IGNORE_CASE) to "pase incompleto profundo a la derecha hacia",
            Regex("\\bpass incomplete deep left to\\b", RegexOption.IGNORE_CASE) to "pase incompleto profundo a la izquierda hacia",
            Regex("\\bpass incomplete deep middle to\\b", RegexOption.IGNORE_CASE) to "pase incompleto profundo al centro hacia",
            Regex("\\bpass incomplete short right\\b", RegexOption.IGNORE_CASE) to "pase incompleto corto a la derecha",
            Regex("\\bpass incomplete short left\\b", RegexOption.IGNORE_CASE) to "pase incompleto corto a la izquierda",
            Regex("\\bpass incomplete short middle\\b", RegexOption.IGNORE_CASE) to "pase incompleto corto al centro",
            Regex("\\bpass incomplete deep right\\b", RegexOption.IGNORE_CASE) to "pase incompleto profundo a la derecha",
            Regex("\\bpass incomplete deep left\\b", RegexOption.IGNORE_CASE) to "pase incompleto profundo a la izquierda",
            Regex("\\bpass incomplete deep middle\\b", RegexOption.IGNORE_CASE) to "pase incompleto profundo al centro",
            Regex("\\bpass short right to\\b", RegexOption.IGNORE_CASE) to "pase corto a la derecha para",
            Regex("\\bpass short left to\\b", RegexOption.IGNORE_CASE) to "pase corto a la izquierda para",
            Regex("\\bpass short middle to\\b", RegexOption.IGNORE_CASE) to "pase corto al centro para",
            Regex("\\bpass deep right to\\b", RegexOption.IGNORE_CASE) to "pase profundo a la derecha para",
            Regex("\\bpass deep left to\\b", RegexOption.IGNORE_CASE) to "pase profundo a la izquierda para",
            Regex("\\bpass deep middle to\\b", RegexOption.IGNORE_CASE) to "pase profundo al centro para",
            Regex("\\bpass complete to\\b", RegexOption.IGNORE_CASE) to "pase completo para",
            Regex("\\bpass incomplete to\\b", RegexOption.IGNORE_CASE) to "pase incompleto hacia",
            Regex("\\bpass incomplete\\b", RegexOption.IGNORE_CASE) to "pase incompleto",
            Regex("\\bpass to\\b", RegexOption.IGNORE_CASE) to "pase para",
            Regex("\\bintended for\\b", RegexOption.IGNORE_CASE) to "dirigido a",
            Regex("\\bis INTERCEPTED by\\b", RegexOption.IGNORE_CASE) to "es INTERCEPTADO por",
            Regex("\\bintercepted by\\b", RegexOption.IGNORE_CASE) to "interceptado por",
            Regex("\\bbroken up by\\b", RegexOption.IGNORE_CASE) to "desviado por",
            Regex("\\bdeflected by\\b", RegexOption.IGNORE_CASE) to "desviado por",
            Regex("\\bdropped by\\b", RegexOption.IGNORE_CASE) to "soltado por",
            Regex("\\bthrown away\\b", RegexOption.IGNORE_CASE) to "lanzado fuera intencionalmente",

            // Rushing & scrambles (requiring directional context so player names like "C. Rush" stay untouched)
            Regex("\\brush(?:ed|es)? (?:up the )?middle for (-?\\d+) yards? gain\\b", RegexOption.IGNORE_CASE) to "acarreo por el centro para ganancia de $1 yardas",
            Regex("\\brush(?:ed|es)? left (?:end|tackle|guard) for (-?\\d+) yards? gain\\b", RegexOption.IGNORE_CASE) to "acarreo por la izquierda para ganancia de $1 yardas",
            Regex("\\brush(?:ed|es)? right (?:end|tackle|guard) for (-?\\d+) yards? gain\\b", RegexOption.IGNORE_CASE) to "acarreo por la derecha para ganancia de $1 yardas",
            Regex("\\brush(?:ed|es)? (?:up the )?middle\\b", RegexOption.IGNORE_CASE) to "acarreo por el centro",
            Regex("\\brush(?:ed|es)? left end\\b", RegexOption.IGNORE_CASE) to "acarreo por el extremo izquierdo",
            Regex("\\brush(?:ed|es)? right end\\b", RegexOption.IGNORE_CASE) to "acarreo por el extremo derecho",
            Regex("\\brush(?:ed|es)? left tackle\\b", RegexOption.IGNORE_CASE) to "acarreo por el tackle izquierdo",
            Regex("\\brush(?:ed|es)? right tackle\\b", RegexOption.IGNORE_CASE) to "acarreo por el tackle derecho",
            Regex("\\brush(?:ed|es)? left guard\\b", RegexOption.IGNORE_CASE) to "acarreo por el guardia izquierdo",
            Regex("\\brush(?:ed|es)? right guard\\b", RegexOption.IGNORE_CASE) to "acarreo por el guardia derecho",
            Regex("\\bscrambles? (?:up the )?middle\\b", RegexOption.IGNORE_CASE) to "escapa por el centro",
            Regex("\\bscrambles? left end\\b", RegexOption.IGNORE_CASE) to "escapa por el extremo izquierdo",
            Regex("\\bscrambles? right end\\b", RegexOption.IGNORE_CASE) to "escapa por el extremo derecho",
            Regex("\\bscrambles?\\b", RegexOption.IGNORE_CASE) to "escapa con el balón",
            Regex("\\bup the middle\\b", RegexOption.IGNORE_CASE) to "por el centro",
            Regex("\\bleft end\\b", RegexOption.IGNORE_CASE) to "por el extremo izquierdo",
            Regex("\\bright end\\b", RegexOption.IGNORE_CASE) to "por el extremo derecho",
            Regex("\\bleft tackle\\b", RegexOption.IGNORE_CASE) to "por el tackle izquierdo",
            Regex("\\bright tackle\\b", RegexOption.IGNORE_CASE) to "por el tackle derecho",
            Regex("\\bleft guard\\b", RegexOption.IGNORE_CASE) to "por el guardia izquierdo",
            Regex("\\bright guard\\b", RegexOption.IGNORE_CASE) to "por el guardia derecho",
            Regex("\\bkneels? to\\b", RegexOption.IGNORE_CASE) to "pone rodilla en tierra en",
            Regex("\\bspiked the ball\\b", RegexOption.IGNORE_CASE) to "azota el balón",

            // Yardage, boundaries, tackles, sacks & fumbles
            Regex("\\bfor a gain of (\\d+) yards?\\b", RegexOption.IGNORE_CASE) to "para ganancia de $1 yardas",
            Regex("\\bfor (\\d+) yards? gain\\b", RegexOption.IGNORE_CASE) to "para ganancia de $1 yardas",
            Regex("\\bfor a loss of (\\d+) yards?\\b", RegexOption.IGNORE_CASE) to "para pérdida de $1 yardas",
            Regex("\\bfor (-?\\d+) yards?\\b", RegexOption.IGNORE_CASE) to "para $1 yardas",
            Regex("\\bfor no gain\\b", RegexOption.IGNORE_CASE) to "sin ganancia de yardas",
            Regex("\\bno gain\\b", RegexOption.IGNORE_CASE) to "sin ganancia",
            Regex("\\bran ob at\\b", RegexOption.IGNORE_CASE) to "sale fuera del campo en",
            Regex("\\bpushed ob at\\b", RegexOption.IGNORE_CASE) to "empujado fuera del campo en",
            Regex("\\bout of bounds\\b", RegexOption.IGNORE_CASE) to "fuera del campo",
            Regex("\\bsacked at ([A-Za-z0-9]+ \\d+) for (-?\\d+) yards?\\b", RegexOption.IGNORE_CASE) to "capturado en $1 para $2 yardas",
            Regex("\\bsacked for (-?\\d+) yards?\\b", RegexOption.IGNORE_CASE) to "capturado para $1 yardas",
            Regex("\\bsacked by\\b", RegexOption.IGNORE_CASE) to "capturado por",
            Regex("\\btackled by\\b", RegexOption.IGNORE_CASE) to "tacleado por",
            Regex("\\bfumbles? \\(forced by ([^)]+)\\)", RegexOption.IGNORE_CASE) to "suelta el balón (forzado por $1)",
            Regex("\\bfumbles?\\b", RegexOption.IGNORE_CASE) to "suelta el balón",
            Regex("\\bforced by\\b", RegexOption.IGNORE_CASE) to "forzado por",
            Regex("\\brecovered by\\b", RegexOption.IGNORE_CASE) to "recuperado por",
            Regex("\\band advances to\\b", RegexOption.IGNORE_CASE) to "y avanza hasta",
            Regex("\\bto the ([A-Za-z]{2,4} \\d+|50)\\b", RegexOption.IGNORE_CASE) to "hasta la yarda $1",
            Regex("\\bat the ([A-Za-z]{2,4} \\d+|50)\\b", RegexOption.IGNORE_CASE) to "en la yarda $1",

            // Kicks, punts, scoring & conversions
            Regex("\\bextra point is GOOD\\b", RegexOption.IGNORE_CASE) to "el punto extra es BUENO",
            Regex("\\bextra point is NO GOOD\\b", RegexOption.IGNORE_CASE) to "el punto extra es FALLADO",
            Regex("\\b(\\d+) yard field goal is GOOD\\b", RegexOption.IGNORE_CASE) to "gol de campo de $1 yardas es BUENO",
            Regex("\\b(\\d+) yard field goal is NO GOOD\\b", RegexOption.IGNORE_CASE) to "gol de campo de $1 yardas es FALLADO",
            Regex("\\b(\\d+) yard field goal\\b", RegexOption.IGNORE_CASE) to "gol de campo de $1 yardas",
            Regex("\\b(\\d+)-yard field goal\\b", RegexOption.IGNORE_CASE) to "gol de campo de $1 yardas",
            Regex("\\bkick is GOOD\\b", RegexOption.IGNORE_CASE) to "la patada es BUENA",
            Regex("\\bkick is NO GOOD\\b", RegexOption.IGNORE_CASE) to "la patada es FALLADA",
            Regex("\\bTwo-Point Conversion Attempt\\b", RegexOption.IGNORE_CASE) to "Intento de conversión de 2 puntos",
            Regex("\\bconversion is GOOD\\b", RegexOption.IGNORE_CASE) to "la conversión es BUENA",
            Regex("\\bconversion FAILS\\b", RegexOption.IGNORE_CASE) to "la conversión FALLA",
            Regex("\\bpunts? (\\d+) yards? to\\b", RegexOption.IGNORE_CASE) to "despeja $1 yardas hacia",
            Regex("\\bkicks? (\\d+) yards? from\\b", RegexOption.IGNORE_CASE) to "patea $1 yardas desde",
            Regex("\\bfair catch by\\b", RegexOption.IGNORE_CASE) to "recepción libre de",
            Regex("\\bTouchback\\b", RegexOption.IGNORE_CASE) to "Touchback",

            // Penalties & Downs inside narration
            Regex("\\bPENALTY on\\b", RegexOption.IGNORE_CASE) to "CASTIGO sobre",
            Regex("\\bOffensive Holding\\b", RegexOption.IGNORE_CASE) to "Sujeción ofensiva",
            Regex("\\bDefensive Holding\\b", RegexOption.IGNORE_CASE) to "Sujeción defensiva",
            Regex("\\bFalse Start\\b", RegexOption.IGNORE_CASE) to "Salida en falso",
            Regex("\\bDelay of Game\\b", RegexOption.IGNORE_CASE) to "Retraso de juego",
            Regex("\\bDefensive Pass Interference\\b", RegexOption.IGNORE_CASE) to "Interferencia defensiva de pase",
            Regex("\\bOffensive Pass Interference\\b", RegexOption.IGNORE_CASE) to "Interferencia ofensiva de pase",
            Regex("\\bRoughing the Passer\\b", RegexOption.IGNORE_CASE) to "Rudeza al pasador",
            Regex("\\bUnnecessary Roughness\\b", RegexOption.IGNORE_CASE) to "Rudeza innecesaria",
            Regex("\\bNeutral Zone Infraction\\b", RegexOption.IGNORE_CASE) to "Infracción en zona neutral",
            Regex("\\bIllegal Formation\\b", RegexOption.IGNORE_CASE) to "Formación ilegal",
            Regex("\\bIllegal Shift\\b", RegexOption.IGNORE_CASE) to "Movimiento ilegal",
            Regex("\\bIllegal Motion\\b", RegexOption.IGNORE_CASE) to "Moción ilegal",
            Regex("\\bIntentional Grounding\\b", RegexOption.IGNORE_CASE) to "Pase intencional al suelo",
            Regex("\\bUnsportsmanlike Conduct\\b", RegexOption.IGNORE_CASE) to "Conducta antideportiva",
            Regex("\\bFace Mask\\b", RegexOption.IGNORE_CASE) to "Sujeción de máscara",
            Regex("\\bOffside\\b", RegexOption.IGNORE_CASE) to "Fuera de lugar",
            Regex("\\bEncroachment\\b", RegexOption.IGNORE_CASE) to "Invasión de línea",
            Regex("\\bNo Play\\b", RegexOption.IGNORE_CASE) to "Jugada anulada",
            Regex("\\bdeclined\\b", RegexOption.IGNORE_CASE) to "declinado",
            Regex("\\benforced at\\b", RegexOption.IGNORE_CASE) to "aplicado en",
            Regex("\\b1ST DOWN\\b", RegexOption.IGNORE_CASE) to "1.ª y 10",
            Regex("\\b2ND DOWN\\b", RegexOption.IGNORE_CASE) to "2.ª oportunidad",
            Regex("\\b3RD DOWN\\b", RegexOption.IGNORE_CASE) to "3.ª oportunidad",
            Regex("\\b4TH DOWN\\b", RegexOption.IGNORE_CASE) to "4.ª oportunidad",
            Regex("\\bTOUCHDOWN\\b", RegexOption.IGNORE_CASE) to "¡TOUCHDOWN!",
            Regex("\\byards\\b", RegexOption.IGNORE_CASE) to "yardas",
            Regex("\\byard\\b", RegexOption.IGNORE_CASE) to "yarda"
        )
    }

    fun translateAmericanPlayText(rawText: String): String {
        var text = rawText.trim()
        if (text.isBlank()) return text
        for ((pattern, replacement) in americanPlayReplacements) {
            text = pattern.replace(text, replacement)
        }
        return text.replace(Regex("\\s{2,}"), " ").trim()
    }

    // -------------------------------------------------------------------------
    // FÚTBOL SOCCER
    // -------------------------------------------------------------------------

    fun translateSoccerStatusDetail(
        status: MatchStatus,
        rawDetail: String,
        clockDisplay: String,
        localTime: String
    ): String {
        val lower = rawDetail.trim().lowercase()
        return when (status) {
            MatchStatus.PRE -> when {
                "postponed" in lower -> "Pospuesto"
                "canceled" in lower || "cancelled" in lower -> "Cancelado"
                "delayed" in lower -> "Retrasado"
                localTime.isNotBlank() -> localTime
                else -> rawDetail
            }
            MatchStatus.POST -> when {
                rawDetail.contains("PEN", true) -> "Final (Pen.)"
                rawDetail.contains("AET", true) -> "Final (T.E.)"
                else -> "Finalizado"
            }
            MatchStatus.LIVE -> when {
                lower == "halftime" || lower == "ht" -> "Entretiempo"
                "1st half" in lower || "first half" in lower -> "1er Tiempo"
                "2nd half" in lower || "second half" in lower -> "2do Tiempo"
                "extra time" in lower || lower == "et" -> "Tiempo Extra"
                "penalt" in lower -> "Penales"
                clockDisplay.isNotBlank() -> clockDisplay
                rawDetail.isNotBlank() -> rawDetail
                else -> "En Juego"
            }
        }
    }

    fun classifySoccerEventText(text: String): EventKind {
        val lower = text.lowercase()
        val isGoalFrameOrPostCorner =
            "bottom left corner" in lower ||
            "bottom right corner" in lower ||
            "top left corner" in lower ||
            "top right corner" in lower ||
            "bottom corner" in lower ||
            "top corner" in lower ||
            "near corner" in lower ||
            "far corner" in lower ||
            "left corner" in lower ||
            "right corner" in lower ||
            "following a corner" in lower ||
            "from a corner" in lower ||
            "after a corner" in lower
        return when {
            "own goal" in lower || "autogol" in lower -> EventKind.OWN_GOAL
            "penalty" in lower && ("goal" in lower || "scored" in lower || "converts" in lower) -> EventKind.PENALTY_GOAL
            "goal!" in lower || ("goal" in lower && "goal kick" !in lower && "no goal" !in lower && "of the goal" !in lower) || "gol" in lower -> EventKind.GOAL
            "red card" in lower || "expulsi" in lower -> EventKind.RED_CARD
            "yellow card" in lower || "amarilla" in lower -> EventKind.YELLOW_CARD
            "attempt" in lower || "shot" in lower || "remate" in lower || "saved" in lower || "missed" in lower || "hits the" in lower -> EventKind.SHOT
            !isGoalFrameOrPostCorner && ("corner" in lower || "esquina" in lower) -> EventKind.CORNER
            "substitution" in lower || "cambio" in lower || "replaces" in lower -> EventKind.SUBSTITUTION
            "offside" in lower || "fuera de juego" in lower -> EventKind.OFFSIDE
            "foul" in lower || "falta" in lower || "hand ball" in lower -> EventKind.FOUL
            "var" in lower -> EventKind.VAR
            "kickoff" in lower || "kick-off" in lower || "halftime" in lower || "full time" in lower ||
                "half ends" in lower || "half begins" in lower || "extra time ends" in lower ||
                "extra time begins" in lower || "end of extra time" in lower || "penalty shootout" in lower ||
                "match ends" in lower || "match begins" in lower || "delay" in lower -> EventKind.KICKOFF_OR_STATUS
            else -> EventKind.OTHER
        }
    }

    fun translateSoccerEventType(kind: EventKind, rawType: String): String {
        val lower = rawType.trim().lowercase()
        return when (kind) {
            EventKind.GOAL -> "Gol"
            EventKind.PENALTY_GOAL -> "Gol de Penal"
            EventKind.OWN_GOAL -> "Autogol"
            EventKind.YELLOW_CARD -> "Tarjeta Amarilla"
            EventKind.RED_CARD -> "Tarjeta Roja"
            EventKind.CORNER -> "Tiro de Esquina"
            EventKind.SHOT -> "Remate a Portería"
            EventKind.SUBSTITUTION -> "Sustitución"
            EventKind.OFFSIDE -> "Fuera de Juego"
            EventKind.FOUL -> "Falta"
            EventKind.VAR -> "Revisión VAR"
            EventKind.KICKOFF_OR_STATUS -> when {
                "halftime" in lower || lower == "ht" -> "Entretiempo"
                "kickoff" in lower -> "Inicio del Partido"
                "first half" in lower || "1st half" in lower -> "Primer Tiempo"
                "second half" in lower || "2nd half" in lower -> "Segundo Tiempo"
                "full time" in lower || "match ends" in lower -> "Final del Partido"
                "end" in lower -> "Fin del Tiempo"
                "extra time" in lower -> "Tiempo Extra"
                else -> "Estado del Partido"
            }
            else -> translateSoccerSentence(rawType).ifBlank { "Acción del Partido" }
        }
    }

    fun translateSoccerEventDescription(
        kind: EventKind,
        typeText: String,
        rawText: String,
        teamName: String
    ): String {
        val base = translateSoccerEventType(kind, typeText)
        val translatedDetail = translateSoccerSentence(rawText)
        return when {
            kind == EventKind.KICKOFF_OR_STATUS -> {
                if (translatedDetail.isNotBlank() && translatedDetail != rawText) translatedDetail else base
            }
            teamName.isNotBlank() && translatedDetail.isNotBlank() && translatedDetail != rawText ->
                "$base • $translatedDetail"
            teamName.isNotBlank() -> "$base • $teamName"
            translatedDetail.isNotBlank() -> translatedDetail
            else -> base
        }
    }

    fun isSoccerDangerousAttack(text: String): Boolean {
        val lower = text.lowercase()
        return listOf(
            "peligr", "dangerous", "centro", "cross", "área", "area", "box",
            "filtrado", "through ball", "contragolpe", "fast break",
            "tiro libre", "free kick", "poste", "travesaño", "post", "bar",
            "esquina", "corner", "rechazad", "blocked", "atajad", "saved",
            "cerca", "close", "penal", "penalty", "remate", "shot", "attempt",
            "cabeza", "header"
        ).any { it in lower }
    }

    fun isSoccerShotOnTarget(text: String): Boolean {
        val lower = text.lowercase()
        return listOf(
            "atajad", "saved", "arco", "portería", "palo", "poste",
            "travesaño", "ángulo", "post", "bar", "on target"
        ).any { it in lower }
    }

    fun translateSoccerCommentaryText(kind: EventKind, rawText: String): String {
        val translated = translateSoccerSentence(rawText)
        val lower = translated.lowercase()
        return when (kind) {
            EventKind.GOAL -> if ("¡gol" in lower) "⚽ $translated" else "⚽ ¡GOL! $translated"
            EventKind.PENALTY_GOAL -> if ("penal" in lower) "⚽ $translated" else "⚽ ¡Gol de Penal! $translated"
            EventKind.OWN_GOAL -> if ("autogol" in lower) "⚽ $translated" else "⚽ Autogol: $translated"
            EventKind.VAR -> if ("var" in lower) "📺 $translated" else "📺 Revisión VAR: $translated"
            EventKind.CORNER -> if ("tiro de esquina" in lower) "🚩 $translated" else "🚩 Tiro de esquina: $translated"
            EventKind.SHOT -> when {
                "atajad" in lower -> "🧤 $translated"
                lower.startsWith("remate") || lower.startsWith("intento") -> "🎯 $translated"
                else -> "🎯 Remate: $translated"
            }
            EventKind.YELLOW_CARD -> if ("amarilla" in lower) "🟨 $translated" else "🟨 Amonestación: $translated"
            EventKind.RED_CARD -> if ("roja" in lower) "🟥 $translated" else "🟥 Expulsión: $translated"
            EventKind.OFFSIDE -> if ("fuera de juego" in lower) "⚑ $translated" else "⚑ Fuera de juego: $translated"
            EventKind.SUBSTITUTION -> if ("sustitución" in lower) "🔄 $translated" else "🔄 Cambio: $translated"
            EventKind.FOUL -> if ("falta" in lower || "mano" in lower) "⚠️ $translated" else "⚠️ Falta: $translated"
            else -> if (isSoccerDangerousAttack(translated)) "⚡ Ataque peligroso: $translated" else translated
        }
    }

    private val soccerReplacements: List<Pair<Regex, String>> by lazy {
        listOf(
            // Match, half, extra time & penalty shootout status messages
            Regex("\\bExtra Time First Half ends,?\\s*", RegexOption.IGNORE_CASE) to "Fin del 1.er tiempo extra: ",
            Regex("\\bExtra Time Second Half ends,?\\s*", RegexOption.IGNORE_CASE) to "Fin del 2.º tiempo extra: ",
            Regex("\\bExtra Time ends,?\\s*", RegexOption.IGNORE_CASE) to "Fin del tiempo extra: ",
            Regex("\\bEnd of Extra Time,?\\s*", RegexOption.IGNORE_CASE) to "Fin del tiempo extra: ",
            Regex("\\bExtra Time First Half begins\\.?\\s*", RegexOption.IGNORE_CASE) to "Comienza el 1.er tiempo extra. ",
            Regex("\\bExtra Time Second Half begins\\.?\\s*", RegexOption.IGNORE_CASE) to "Comienza el 2.º tiempo extra. ",
            Regex("\\bExtra Time begins\\.?\\s*", RegexOption.IGNORE_CASE) to "Comienza el tiempo extra. ",
            Regex("\\bPenalty Shootout begins\\.?\\s*", RegexOption.IGNORE_CASE) to "Comienza la tanda de penales. ",
            Regex("\\bPenalty Shootout ends,?\\s*", RegexOption.IGNORE_CASE) to "Fin de la tanda de penales: ",
            Regex("\\bPenalty Shootout\\b", RegexOption.IGNORE_CASE) to "Tanda de penales",
            Regex("\\bExtra Time\\b", RegexOption.IGNORE_CASE) to "Tiempo extra",
            Regex("\\bFirst Half ends,?\\s*", RegexOption.IGNORE_CASE) to "Fin del 1.er tiempo: ",
            Regex("\\bSecond Half ends,?\\s*", RegexOption.IGNORE_CASE) to "Fin del 2.º tiempo: ",
            Regex("\\bMatch ends,?\\s*", RegexOption.IGNORE_CASE) to "Fin del partido: ",
            Regex("\\bMatch begins\\.?\\s*", RegexOption.IGNORE_CASE) to "Inicio del partido. ",
            Regex("\\bFirst Half begins\\.?\\s*", RegexOption.IGNORE_CASE) to "Comienza el 1.er tiempo. ",
            Regex("\\bSecond Half begins\\.?\\s*", RegexOption.IGNORE_CASE) to "Comienza el 2.º tiempo. ",
            Regex("\\bDelay over\\.\\s*They are ready to continue\\.?", RegexOption.IGNORE_CASE) to "Se reanuda el partido.",
            Regex("\\bDelay in match because of an injury", RegexOption.IGNORE_CASE) to "Juego detenido por lesión",
            Regex("\\bDelay in match", RegexOption.IGNORE_CASE) to "Juego detenido",
            Regex("\\bHalftime\\b", RegexOption.IGNORE_CASE) to "Medio Tiempo",
            Regex("\\bKickoff\\b", RegexOption.IGNORE_CASE) to "Inicio del partido",
            Regex("\\bKick-off\\b", RegexOption.IGNORE_CASE) to "Inicio del partido",
            Regex("\\bFull Time\\b", RegexOption.IGNORE_CASE) to "Final del partido",
            Regex("\\bVAR Decision:", RegexOption.IGNORE_CASE) to "Decisión del VAR:",

            // Major play headers
            Regex("\\bAttempt missed\\.", RegexOption.IGNORE_CASE) to "Remate desviado.",
            Regex("\\bAttempt saved\\.", RegexOption.IGNORE_CASE) to "Remate atajado.",
            Regex("\\bAttempt blocked\\.", RegexOption.IGNORE_CASE) to "Remate rechazado.",
            Regex("\\bOwn Goal by\\b", RegexOption.IGNORE_CASE) to "Autogol de",
            Regex("\\bGoal!", RegexOption.IGNORE_CASE) to "¡Gol!",
            Regex("\\bPenalty saved!", RegexOption.IGNORE_CASE) to "¡Penal atajado!",
            Regex("\\bPenalty missed!", RegexOption.IGNORE_CASE) to "¡Penal fallado!",
            Regex("\\bCorner,\\s*", RegexOption.IGNORE_CASE) to "Tiro de esquina para ",
            Regex("\\bThrow in\\b", RegexOption.IGNORE_CASE) to "Saque de banda",
            Regex("\\bGoal kick\\b", RegexOption.IGNORE_CASE) to "Saque de meta",
            Regex("\\bConceded by\\b", RegexOption.IGNORE_CASE) to "Concedido por",
            Regex("\\bFoul by\\b", RegexOption.IGNORE_CASE) to "Falta de",
            Regex("\\bHand ball by\\b", RegexOption.IGNORE_CASE) to "Mano de",
            Regex("\\bOffside,\\s*", RegexOption.IGNORE_CASE) to "Fuera de juego de ",
            Regex("\\bSubstitution,\\s*", RegexOption.IGNORE_CASE) to "Sustitución en ",

            // Actions & shot types
            Regex("\\bleft footed shot\\b", RegexOption.IGNORE_CASE) to "remate con la izquierda",
            Regex("\\bright footed shot\\b", RegexOption.IGNORE_CASE) to "remate con la derecha",
            Regex("\\bleft footed free kick\\b", RegexOption.IGNORE_CASE) to "tiro libre con la izquierda",
            Regex("\\bright footed free kick\\b", RegexOption.IGNORE_CASE) to "tiro libre con la derecha",
            Regex("\\bconverts the penalty with a right footed shot\\b", RegexOption.IGNORE_CASE) to "convierte el penal con la derecha",
            Regex("\\bconverts the penalty with a left footed shot\\b", RegexOption.IGNORE_CASE) to "convierte el penal con la izquierda",
            Regex("\\bheader\\b", RegexOption.IGNORE_CASE) to "remate de cabeza",

            // Locations
            Regex("\\bfrom outside the box\\b", RegexOption.IGNORE_CASE) to "desde fuera del área",
            Regex("\\bfrom the centre of the box\\b", RegexOption.IGNORE_CASE) to "desde el centro del área",
            Regex("\\bfrom the left side of the box\\b", RegexOption.IGNORE_CASE) to "por el lado izquierdo del área",
            Regex("\\bfrom the right side of the box\\b", RegexOption.IGNORE_CASE) to "por el lado derecho del área",
            Regex("\\bfrom the left side of the six yard box\\b", RegexOption.IGNORE_CASE) to "desde el área chica izquierda",
            Regex("\\bfrom the right side of the six yard box\\b", RegexOption.IGNORE_CASE) to "desde el área chica derecha",
            Regex("\\bfrom very close range\\b", RegexOption.IGNORE_CASE) to "desde muy cerca",
            Regex("\\bfrom a difficult angle on the left\\b", RegexOption.IGNORE_CASE) to "desde ángulo cerrado por la izquierda",
            Regex("\\bfrom a difficult angle on the right\\b", RegexOption.IGNORE_CASE) to "desde ángulo cerrado por la derecha",
            Regex("\\bfrom more than 35 yards\\b", RegexOption.IGNORE_CASE) to "desde larga distancia",
            Regex("\\bin the defensive half\\b", RegexOption.IGNORE_CASE) to "en campo propio",
            Regex("\\bin the attacking half\\b", RegexOption.IGNORE_CASE) to "en campo rival",
            Regex("\\bon the left wing\\b", RegexOption.IGNORE_CASE) to "por la banda izquierda",
            Regex("\\bon the right wing\\b", RegexOption.IGNORE_CASE) to "por la banda derecha",

            // Outcomes
            Regex("\\bis close, but misses to the left\\b", RegexOption.IGNORE_CASE) to "pasa cerca, desviado a la izquierda",
            Regex("\\bis close, but misses to the right\\b", RegexOption.IGNORE_CASE) to "pasa cerca, desviado a la derecha",
            Regex("\\bis close, but misses the top left corner\\b", RegexOption.IGNORE_CASE) to "pasa cerca del ángulo superior izquierdo",
            Regex("\\bis close, but misses the top right corner\\b", RegexOption.IGNORE_CASE) to "pasa cerca del ángulo superior derecho",
            Regex("\\bis high and wide to the left\\b", RegexOption.IGNORE_CASE) to "se va alto y desviado a la izquierda",
            Regex("\\bis high and wide to the right\\b", RegexOption.IGNORE_CASE) to "se va alto y desviado a la derecha",
            Regex("\\bhigh and wide to the left\\b", RegexOption.IGNORE_CASE) to "alto y desviado a la izquierda",
            Regex("\\bhigh and wide to the right\\b", RegexOption.IGNORE_CASE) to "alto y desviado a la derecha",
            Regex("\\bmisses to the left\\b", RegexOption.IGNORE_CASE) to "se va desviado a la izquierda",
            Regex("\\bmisses to the right\\b", RegexOption.IGNORE_CASE) to "se va desviado a la derecha",
            Regex("\\bis too high\\b", RegexOption.IGNORE_CASE) to "se va por encima del arco",
            Regex("\\bhits the bar\\b", RegexOption.IGNORE_CASE) to "pega en el travesaño",
            Regex("\\bhits the left post\\b", RegexOption.IGNORE_CASE) to "pega en el poste izquierdo",
            Regex("\\bhits the right post\\b", RegexOption.IGNORE_CASE) to "pega en el poste derecho",
            Regex("\\bis saved in the bottom left corner\\b", RegexOption.IGNORE_CASE) to "es atajado junto al palo izquierdo",
            Regex("\\bis saved in the bottom right corner\\b", RegexOption.IGNORE_CASE) to "es atajado junto al palo derecho",
            Regex("\\bis saved in the top left corner\\b", RegexOption.IGNORE_CASE) to "es atajado en el ángulo superior izquierdo",
            Regex("\\bis saved in the top right corner\\b", RegexOption.IGNORE_CASE) to "es atajado en el ángulo superior derecho",
            Regex("\\bis saved in the top centre of the goal\\b", RegexOption.IGNORE_CASE) to "es atajado arriba al centro",
            Regex("\\bis saved in the centre of the goal\\b", RegexOption.IGNORE_CASE) to "es atajado al centro del arco",
            Regex("\\bis blocked\\b", RegexOption.IGNORE_CASE) to "es rechazado por la defensa",
            Regex("\\bto the bottom left corner\\b", RegexOption.IGNORE_CASE) to "junto al palo izquierdo",
            Regex("\\bto the bottom right corner\\b", RegexOption.IGNORE_CASE) to "junto al palo derecho",
            Regex("\\bto the top left corner\\b", RegexOption.IGNORE_CASE) to "al ángulo superior izquierdo",
            Regex("\\bto the top right corner\\b", RegexOption.IGNORE_CASE) to "al ángulo superior derecho",
            Regex("\\bto the high centre of the goal\\b", RegexOption.IGNORE_CASE) to "al centro alto del arco",
            Regex("\\bto the centre of the goal\\b", RegexOption.IGNORE_CASE) to "al centro del arco",

            // Assists, cards, fouls & misc
            Regex("\\bAssisted by\\b", RegexOption.IGNORE_CASE) to "Asistencia de",
            Regex("\\bwith a through ball\\b", RegexOption.IGNORE_CASE) to "con pase filtrado",
            Regex("\\bwith a cross\\b", RegexOption.IGNORE_CASE) to "con un centro",
            Regex("\\bwith a headed pass\\b", RegexOption.IGNORE_CASE) to "con pase de cabeza",
            Regex("\\bfollowing a corner\\b", RegexOption.IGNORE_CASE) to "tras un tiro de esquina",
            Regex("\\bfollowing a set piece situation\\b", RegexOption.IGNORE_CASE) to "tras jugada de balón detenido",
            Regex("\\bfollowing a fast break\\b", RegexOption.IGNORE_CASE) to "en contragolpe",
            Regex("\\bfrom a direct free kick\\b", RegexOption.IGNORE_CASE) to "de tiro libre directo",
            Regex("\\bwins a free kick\\b", RegexOption.IGNORE_CASE) to "recibe falta",
            Regex("\\bVAR Decision:\\s*No Goal\\b", RegexOption.IGNORE_CASE) to "Decisión VAR: Gol anulado",
            Regex("\\bVAR Decision:\\s*Goal\\b", RegexOption.IGNORE_CASE) to "Decisión VAR: Gol validado",
            Regex("\\bVAR Decision:\\s*Penalty\\b", RegexOption.IGNORE_CASE) to "Decisión VAR: Penal señalado",
            Regex("\\bVAR Decision:\\s*No Penalty\\b", RegexOption.IGNORE_CASE) to "Decisión VAR: No hay penal",
            Regex("\\bVAR Decision:\\s*Card Upgraded\\b", RegexOption.IGNORE_CASE) to "Decisión VAR: Tarjeta roja tras revisión",
            Regex("\\bVAR Decision:\\s*Red Card\\b", RegexOption.IGNORE_CASE) to "Decisión VAR: Tarjeta roja",
            Regex("\\bVAR Decision:", RegexOption.IGNORE_CASE) to "Decisión VAR:",
            Regex("\\bVAR Review\\b", RegexOption.IGNORE_CASE) to "Revisión VAR",
            Regex("\\bGoal overturned\\b", RegexOption.IGNORE_CASE) to "Gol anulado por el VAR",
            Regex("\\bGoal stands\\b", RegexOption.IGNORE_CASE) to "El gol es válido",
            Regex("\\bGoal cancelled\\b", RegexOption.IGNORE_CASE) to "Gol anulado",
            Regex("\\bPenalty awarded\\b", RegexOption.IGNORE_CASE) to "Penal señalado",
            Regex("\\bPenalty conceded by\\b", RegexOption.IGNORE_CASE) to "Penal cometido por",
            Regex("\\bPenalty drawn by\\b", RegexOption.IGNORE_CASE) to "Penal provocado por",
            Regex("\\bPenalty overturned\\b", RegexOption.IGNORE_CASE) to "Penal anulado por el VAR",
            Regex("\\bFourth official has announced (\\d+) minutes of added time\\.?\\b", RegexOption.IGNORE_CASE) to "Se añaden $1 minutos de compensación.",
            Regex("\\b(\\d+) minutes of added time\\b", RegexOption.IGNORE_CASE) to "$1 minutos añadidos",
            Regex("\\bAdded time\\b", RegexOption.IGNORE_CASE) to "Tiempo añadido",
            Regex("\\bStoppage time\\b", RegexOption.IGNORE_CASE) to "Tiempo de compensación",
            Regex("\\bfor a bad foul\\b", RegexOption.IGNORE_CASE) to "por falta fuerte",
            Regex("\\bfor unsporting behaviour\\b", RegexOption.IGNORE_CASE) to "por conducta antideportiva",
            Regex("\\bfor time wasting\\b", RegexOption.IGNORE_CASE) to "por hacer tiempo",
            Regex("\\bfor dissent\\b", RegexOption.IGNORE_CASE) to "por reclamar al árbitro",
            Regex("\\bfor serious foul play\\b", RegexOption.IGNORE_CASE) to "por juego brusco grave",
            Regex("\\bfor violent conduct\\b", RegexOption.IGNORE_CASE) to "por conducta violenta",
            Regex("\\bfor hand ball\\b", RegexOption.IGNORE_CASE) to "por mano",
            Regex("\\bfor diving\\b", RegexOption.IGNORE_CASE) to "por simulación",
            Regex("\\bdangerous play\\b", RegexOption.IGNORE_CASE) to "jugada peligrosa",
            Regex("\\bsave by\\b", RegexOption.IGNORE_CASE) to "atajada de",
            Regex("\\bGreat save\\b", RegexOption.IGNORE_CASE) to "Gran atajada",
            Regex("\\bblocked by\\b", RegexOption.IGNORE_CASE) to "bloqueado por",
            Regex("\\bcleared by\\b", RegexOption.IGNORE_CASE) to "despejado por",
            Regex("\\bShot blocked\\b", RegexOption.IGNORE_CASE) to "Remate bloqueado",
            Regex("\\bFree kick\\b", RegexOption.IGNORE_CASE) to "Tiro libre",
            Regex("\\bis shown the yellow card\\b", RegexOption.IGNORE_CASE) to "recibe tarjeta amarilla",
            Regex("\\bis shown the red card\\b", RegexOption.IGNORE_CASE) to "recibe tarjeta roja",
            Regex("\\bsecond yellow card\\b", RegexOption.IGNORE_CASE) to "segunda tarjeta amarilla",
            Regex("\\breplaces\\b", RegexOption.IGNORE_CASE) to "entra por",
            Regex("\\bbecause of an injury\\b", RegexOption.IGNORE_CASE) to "por lesión",
            Regex("\\btries a through ball, but\\b", RegexOption.IGNORE_CASE) to "intenta pase filtrado, pero",
            Regex("\\bis caught offside\\b", RegexOption.IGNORE_CASE) to "queda en fuera de juego",
            Regex("\\bfirst half\\b", RegexOption.IGNORE_CASE) to "primer tiempo",
            Regex("\\bsecond half\\b", RegexOption.IGNORE_CASE) to "segundo tiempo"
        )
    }

    fun translateSoccerSentence(rawText: String): String {
        var text = rawText.trim()
        if (text.isBlank()) return text
        for ((pattern, replacement) in soccerReplacements) {
            text = pattern.replace(text, replacement)
        }
        return text.trim().trimEnd(':').let { cleaned ->
            if (cleaned.startsWith("Comienza el 2do tiempo:") && cleaned.endsWith(":")) {
                cleaned.removeSuffix(":") + "."
            } else cleaned
        }
    }
}
