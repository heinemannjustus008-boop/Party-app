package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import org.json.JSONObject

class AiRepository {
    private val TAG = "AiRepository"

    private val bingoSchema = Schema.obj(
        properties = mapOf(
            "prompts" to Schema.array(
                items = Schema.string(),
                description = "List of fun bingo event statements that can happen during the event or party."
            )
        )
    )

    private val betsSchema = Schema.obj(
        properties = mapOf(
            "bets" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "question" to Schema.string(description = "Entertaining prediction question for friends."),
                        "options" to Schema.array(
                            items = Schema.string(),
                            description = "2 to 4 short outcome options (e.g. Ja / Nein or custom outcomes)."
                        )
                    )
                ),
                description = "List of 3 entertaining prediction markets (Polymarket style) for friends."
            )
        )
    )

    private val bingoModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = bingoSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    private val betModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = betsSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    suspend fun generateBingoPrompts(topic: String, count: Int = 9): Result<List<String>> {
        return try {
            val safeCount = count.coerceIn(4, 25)
            val prompt = "Generiere genau $safeCount kurze, lustige Bingo-Ereignisse (maximal 5 Wörter pro Eintrag) für das Thema/Event: '$topic'. Antworte auf Deutsch als JSON."
            val response = bingoModel.generateContent(prompt)
            val jsonText = response.text
            if (jsonText.isNullOrBlank()) {
                return Result.failure(Exception("Leere Antwort von der KI"))
            }
            val json = JSONObject(jsonText)
            val jsonArray = json.getJSONArray("prompts")
            val list = (0 until jsonArray.length()).map { jsonArray.getString(it) }
            Result.success(list)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to generate bingo prompts", e)
            Result.failure(e)
        }
    }

    suspend fun generatePredictionBets(topic: String): Result<List<Pair<String, List<String>>>> {
        return try {
            val prompt = "Generiere 3 spannende Wettfragen (Polymarket-Stil) für Freunde zum Thema/Event: '$topic', jeweils mit 2 bis 3 kurzen Antwortoptionen (z.B. Ja/Nein oder konkrete Zeit/Personen-Optionen). Antworte auf Deutsch als JSON."
            val response = betModel.generateContent(prompt)
            val jsonText = response.text
            if (jsonText.isNullOrBlank()) {
                return Result.failure(Exception("Leere Antwort von der KI"))
            }
            val json = JSONObject(jsonText)
            val jsonArray = json.getJSONArray("bets")
            val result = (0 until jsonArray.length()).map { i ->
                val obj = jsonArray.getJSONObject(i)
                val q = obj.getString("question")
                val optsArr = obj.getJSONArray("options")
                val opts = (0 until optsArr.length()).map { j -> optsArr.getString(j) }
                q to (if (opts.size >= 2) opts else listOf("Ja", "Nein"))
            }
            Result.success(result)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to generate prediction bets", e)
            Result.failure(e)
        }
    }
}
