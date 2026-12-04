package com.recall.android.data.services

import android.content.Context
import android.speech.tts.TextToSpeech
import com.recall.android.domain.repository.SpeechService
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * On-device pronunciation via Android [TextToSpeech].
 * Selects voices by explicit BCP-47 tag and falls back from `sr-RS` -> `sr` -> `hr-HR`
 * (matching iOS `SpeechService.swift`) so Serbian Latin text is never mispronounced by an English/Russian voice.
 */
class AndroidSpeechService(
    context: Context,
) : SpeechService {
    private val appContext = context.applicationContext
    private val ready = AtomicBoolean(false)
    private val lock = Any()
    private val localeCache = ConcurrentHashMap<String, Locale>()
    private val unavailableCodes = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var tts: TextToSpeech? = null

    @Volatile
    private var pendingUtterance: Pair<String, String>? = null

    init {
        initEngine()
    }

    private fun initEngine() {
        runCatching {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ready.set(true)
                    localeCache.clear()
                    unavailableCodes.clear()
                    val queued = pendingUtterance
                    pendingUtterance = null
                    if (queued != null) {
                        speak(queued.first, queued.second)
                    }
                }
            }
        }
    }

    override fun isLanguageAvailable(languageCode: String): Boolean {
        val engine = tts ?: return false
        if (!ready.get()) return false
        return resolveLocale(engine, languageCode) != null
    }

    override fun speak(text: String, languageCode: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return

        synchronized(lock) {
            val engine = tts ?: return
            if (!ready.get()) {
                pendingUtterance = trimmed to languageCode
                return
            }
            val locale = resolveLocale(engine, languageCode) ?: return
            engine.language = locale
            engine.setSpeechRate(0.90f)
            engine.stop()
            engine.speak(trimmed, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
        }
    }

    override fun stop() {
        synchronized(lock) {
            pendingUtterance = null
            runCatching { tts?.stop() }
        }
    }

    fun shutdown() {
        synchronized(lock) {
            pendingUtterance = null
            ready.set(false)
            runCatching {
                tts?.stop()
                tts?.shutdown()
            }
            tts = null
        }
    }

    private fun resolveLocale(engine: TextToSpeech, languageCode: String): Locale? {
        localeCache[languageCode]?.let { return it }
        if (languageCode in unavailableCodes) return null

        val candidates = buildCandidateLocales(languageCode)
        val matched = candidates.firstOrNull { candidate ->
            val availability = runCatching { engine.isLanguageAvailable(candidate) }
                .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            availability == TextToSpeech.LANG_AVAILABLE ||
                availability == TextToSpeech.LANG_COUNTRY_AVAILABLE ||
                availability == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE
        }

        if (matched != null) {
            localeCache[languageCode] = matched
        } else {
            unavailableCodes.add(languageCode)
        }
        return matched
    }

    companion object {
        internal fun buildCandidateLocales(languageCode: String): List<Locale> {
            val cleaned = languageCode.trim()
            if (cleaned.isEmpty()) return emptyList()
            val exact = Locale.forLanguageTag(cleaned)
            val baseLang = cleaned.substringBefore('-').lowercase(Locale.US)
            return buildList {
                add(exact)
                if (cleaned.contains('-')) {
                    add(Locale.forLanguageTag(baseLang))
                }
                if (baseLang == "sr") {
                    add(Locale.forLanguageTag("sr-Latn-RS"))
                    add(Locale.forLanguageTag("hr-HR"))
                    add(Locale.forLanguageTag("hr"))
                }
            }.distinct()
        }
    }
}
