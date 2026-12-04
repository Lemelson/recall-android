package com.recall.android.feature.community.library

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.ui.graphics.vector.ImageVector
import com.recall.android.domain.model.NoteTypeIdentifier
import com.recall.android.domain.model.PublishedDeck
import com.recall.android.domain.model.SharedCardPayload
import com.recall.android.domain.model.SharedDeckPayload
import com.recall.android.domain.scheduling.SchedulerIdentifier

/**
 * Category metadata for Library starter deck filter chips, matching iOS `BundledCatalog.categories` 1:1.
 */
data class LibraryCategory(
    val id: String,
    val title: String,
    val emoji: String,
    val tintHex: Long,
)

/**
 * Bundled 10 offline starter decks (1:1 parity with iOS `BundledCatalog`: 7 core decks + 3 Serbian travel decks),
 * plus helper mappers for emojis/flags, icons, and deterministic catalog merging.
 */
object StarterDecksCatalog {

    val categories: List<LibraryCategory> = listOf(
        LibraryCategory("Languages", "Languages", "🗣️", 0xE8537AL),
        LibraryCategory("Geography", "Geography", "🌍", 0x2ECC71L),
        LibraryCategory("Math", "Math", "📐", 0xB14CE0L),
        LibraryCategory("Anatomy", "Anatomy", "🫀", 0x3C7DFFL),
        LibraryCategory("Medicine", "Medicine", "🩺", 0x1FA2A6L),
        LibraryCategory("Law", "Law", "⚖️", 0x6C5CE7L),
    )

    val decks: List<PublishedDeck> by lazy {
        listOf(
            buildBasicDeck(
                id = "spanish-essentials",
                title = "Spanish Essentials",
                category = "Languages",
                symbol = "character.bubble.fill",
                tintHex = 0xE8537AL,
                summary = "The first words and phrases you need in Spanish: greetings, directions, food and everyday questions.",
                schedulerType = SchedulerIdentifier.LANGUAGE.rawValue,
                pairs = spanishEssentials,
            ),
            buildBasicDeck(
                id = "english-irregular-verbs",
                title = "English Irregular Verbs",
                category = "Languages",
                symbol = "character.book.closed.fill",
                tintHex = 0xE8537AL,
                summary = "The 40 most common irregular verbs with their past simple and past participle forms.",
                schedulerType = SchedulerIdentifier.LANGUAGE.rawValue,
                pairs = irregularVerbs,
            ),
            buildBasicDeck(
                id = "world-capitals",
                title = "World Capitals",
                category = "Geography",
                symbol = "globe.europe.africa.fill",
                tintHex = 0x2ECC71L,
                summary = "Capitals of 45 countries across every continent — a classic geography refresher.",
                schedulerType = SchedulerIdentifier.SM2.rawValue,
                pairs = worldCapitals,
            ),
            buildBasicDeck(
                id = "calculus-derivatives",
                title = "Calculus: Derivatives",
                category = "Math",
                symbol = "function",
                tintHex = 0xB14CE0L,
                summary = "Every standard derivative and differentiation rule from a first calculus course.",
                schedulerType = SchedulerIdentifier.MATH.rawValue,
                pairs = derivatives,
            ),
            buildBasicDeck(
                id = "anatomy-basics",
                title = "Human Anatomy Basics",
                category = "Anatomy",
                symbol = "lungs.fill",
                tintHex = 0x3C7DFFL,
                summary = "Bones, organs and systems of the human body — the facts every anatomy course starts with.",
                schedulerType = SchedulerIdentifier.SM2.rawValue,
                pairs = anatomyBasics,
            ),
            buildBasicDeck(
                id = "medical-terminology",
                title = "Medical Terminology",
                category = "Medicine",
                symbol = "cross.case.fill",
                tintHex = 0x1FA2A6L,
                summary = "Prefixes, suffixes and roots that unlock thousands of medical terms.",
                schedulerType = SchedulerIdentifier.MEDICAL.rawValue,
                pairs = medicalTerminology,
            ),
            buildBasicDeck(
                id = "legal-latin",
                title = "Legal Latin & Maxims",
                category = "Law",
                symbol = "scalemass",
                tintHex = 0x6C5CE7L,
                summary = "Latin terms and maxims every law student meets in the first year.",
                schedulerType = SchedulerIdentifier.SM2.rawValue,
                pairs = legalLatin,
            ),
            buildSerbianDeck(
                id = "serbian-01-survival",
                title = "Serbian 01: Survival",
                symbol = "suitcase.rolling.fill",
                tintHex = 0x4A90E2L,
                summary = "Essential travel & survival Serbian in Cyrillic and Latinica with stressed pronunciation hints.",
                cards = serbianSurvival,
            ),
            buildSerbianDeck(
                id = "serbian-02-social",
                title = "Serbian 02: Social & Cafés",
                symbol = "person.2.fill",
                tintHex = 0x8E6CD1L,
                summary = "Friendly everyday phrases for cafés, meeting locals, and making conversation in Belgrade and Novi Sad.",
                cards = serbianSocial,
            ),
            buildSerbianDeck(
                id = "serbian-03-dating",
                title = "Serbian 03: Dating & Warmth",
                symbol = "heart.fill",
                tintHex = 0xE8537AL,
                summary = "Compliments, invitations, and warm expressions for dates and close friendships in Serbian.",
                cards = serbianDating,
            ),
        )
    }

    /**
     * Deterministic merge matching iOS `CommunityCatalogMerge`:
     * Repository/remote entries override bundled entries with matching `id`, and extra entries are appended once.
     */
    fun mergeWithCatalog(remoteOrRepoDecks: List<PublishedDeck>): List<PublishedDeck> {
        if (remoteOrRepoDecks.isEmpty()) return decks
        val latestRemoteById = LinkedHashMap<String, PublishedDeck>()
        for (deck in remoteOrRepoDecks) {
            latestRemoteById[deck.id] = deck
        }
        val seen = HashSet<String>()
        val result = ArrayList<PublishedDeck>(decks.size + remoteOrRepoDecks.size)
        for (bundled in decks) {
            if (seen.add(bundled.id)) {
                val remote = latestRemoteById[bundled.id]
                // Preserve bundled payload if the remote summary didn't attach cards
                val merged = if (remote != null && remote.payload == null && bundled.payload != null) {
                    remote.copy(payload = bundled.payload, cardCount = maxOf(remote.cardCount, bundled.cardCount))
                } else {
                    remote ?: bundled
                }
                result.add(merged)
            }
        }
        for (deck in latestRemoteById.values) {
            if (seen.add(deck.id)) {
                result.add(deck)
            }
        }
        return result
    }

    /**
     * Language flag or topic emoji for a catalog deck.
     */
    fun emojiForDeck(deck: PublishedDeck): String {
        val idLower = deck.id.lowercase()
        val titleLower = deck.title.lowercase()
        return when {
            "spanish" in idLower || "spanish" in titleLower -> "🇪🇸"
            "english" in idLower || "english" in titleLower -> "🇬🇧"
            "serbian" in idLower || "serbian" in titleLower -> "🇷🇸"
            "french" in idLower || "french" in titleLower -> "🇫🇷"
            "german" in idLower || "german" in titleLower -> "🇩🇪"
            "japanese" in idLower || "japanese" in titleLower -> "🇯🇵"
            "korean" in idLower || "korean" in titleLower -> "🇰🇷"
            "italian" in idLower || "italian" in titleLower -> "🇮🇹"
            "capital" in idLower || deck.category.equals("Geography", ignoreCase = true) -> "🌍"
            deck.category.equals("Math", ignoreCase = true) -> "📐"
            deck.category.equals("Anatomy", ignoreCase = true) -> "🫀"
            deck.category.equals("Medicine", ignoreCase = true) -> "🩺"
            deck.category.equals("Law", ignoreCase = true) -> "⚖️"
            deck.category.equals("Languages", ignoreCase = true) -> "🗣️"
            else -> "📚"
        }
    }

    fun iconForSymbol(symbol: String): ImageVector = when (symbol) {
        "character.bubble.fill" -> Icons.Rounded.Translate
        "character.book.closed.fill" -> Icons.Rounded.AutoStories
        "globe.europe.africa.fill" -> Icons.Rounded.Public
        "function" -> Icons.Rounded.Functions
        "lungs.fill" -> Icons.Rounded.MonitorHeart
        "cross.case.fill" -> Icons.Rounded.MedicalServices
        "scalemass" -> Icons.Rounded.Gavel
        "suitcase.rolling.fill" -> Icons.Rounded.Luggage
        "person.2.fill" -> Icons.Rounded.Groups
        "heart.fill" -> Icons.Rounded.Favorite
        else -> Icons.Rounded.Style
    }

    /**
     * Extracts front/back preview text from any [SharedCardPayload] (basic or rich note types like Serbian travel).
     */
    fun previewPair(card: SharedCardPayload): Pair<String, String> {
        val fields = card.fields
        val front = listOf("cueEN", "cueRU", "meaning", "front", "question", "term")
            .firstNotNullOfOrNull { key -> fields[key]?.trim()?.takeIf { it.isNotEmpty() } }
            ?: fields.values.firstOrNull { it.isNotBlank() }?.trim().orEmpty()

        val backParts = listOf("serbianLatin", "serbianCyrillic", "pronunciation", "scriptA", "scriptB", "back", "answer", "definition")
            .mapNotNull { key -> fields[key]?.trim()?.takeIf { it.isNotEmpty() } }
            .distinct()

        val back = if (backParts.isNotEmpty()) {
            backParts.joinToString(" · ")
        } else {
            fields.values.drop(1).firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        }
        return front to back
    }

    fun installPayloadFor(deck: PublishedDeck): SharedDeckPayload {
        deck.payload?.let { return it }
        return SharedDeckPayload(
            name = deck.title,
            summary = deck.summary,
            authorName = deck.authorName,
            schedulerType = deck.schedulerType,
            cards = emptyList(),
        )
    }

    private fun buildBasicDeck(
        id: String,
        title: String,
        category: String,
        symbol: String,
        tintHex: Long,
        summary: String,
        schedulerType: String,
        pairs: List<Pair<String, String>>,
    ): PublishedDeck {
        val cards = pairs.map { (front, back) -> SharedCardPayload.basic(front, back) }
        val payload = SharedDeckPayload(
            name = title,
            summary = summary,
            authorName = "Recall team",
            noteTypeId = NoteTypeIdentifier.BASIC.rawValue,
            schedulerType = schedulerType,
            cards = cards,
        )
        return PublishedDeck(
            id = id,
            title = title,
            category = category,
            symbol = symbol,
            tintHex = tintHex,
            summary = summary,
            authorName = "Recall team",
            cardCount = cards.size,
            curated = true,
            schedulerType = schedulerType,
            payload = payload,
        )
    }

    private data class SerbianPhrase(
        val cueEN: String,
        val cueRU: String,
        val cyrillic: String,
        val latin: String,
        val pronunciation: String,
        val usage: String,
    )

    private fun buildSerbianDeck(
        id: String,
        title: String,
        symbol: String,
        tintHex: Long,
        summary: String,
        cards: List<SerbianPhrase>,
    ): PublishedDeck {
        val sharedCards = cards.map { phrase ->
            SharedCardPayload(
                fields = mapOf(
                    "cueEN" to phrase.cueEN,
                    "cueRU" to phrase.cueRU,
                    "serbianCyrillic" to phrase.cyrillic,
                    "serbianLatin" to phrase.latin,
                    "pronunciation" to phrase.pronunciation,
                    "usage" to phrase.usage,
                ),
                reverse = true,
            )
        }
        val payload = SharedDeckPayload(
            name = title,
            summary = summary,
            authorName = "Recall team",
            noteTypeId = NoteTypeIdentifier.SERBIAN_TRAVEL.rawValue,
            schedulerType = SchedulerIdentifier.LANGUAGE.rawValue,
            cards = sharedCards,
        )
        return PublishedDeck(
            id = id,
            title = title,
            category = "Languages",
            symbol = symbol,
            tintHex = tintHex,
            summary = summary,
            authorName = "Recall team",
            cardCount = sharedCards.size,
            curated = true,
            schedulerType = SchedulerIdentifier.LANGUAGE.rawValue,
            payload = payload,
        )
    }

    private val spanishEssentials: List<Pair<String, String>> = listOf(
        "hello" to "hola",
        "goodbye" to "adiós",
        "please" to "por favor",
        "thank you" to "gracias",
        "yes / no" to "sí / no",
        "excuse me (to get attention)" to "perdón / disculpe",
        "I'm sorry" to "lo siento",
        "good morning" to "buenos días",
        "good afternoon" to "buenas tardes",
        "good night" to "buenas noches",
        "How are you?" to "¿Cómo estás?",
        "I'm fine, thanks" to "Estoy bien, gracias",
        "What's your name?" to "¿Cómo te llamas?",
        "My name is…" to "Me llamo…",
        "Nice to meet you" to "Mucho gusto",
        "Where is…?" to "¿Dónde está…?",
        "How much does it cost?" to "¿Cuánto cuesta?",
        "I don't understand" to "No entiendo",
        "Do you speak English?" to "¿Hablas inglés?",
        "Can you help me?" to "¿Puedes ayudarme?",
        "water" to "el agua",
        "food" to "la comida",
        "bread" to "el pan",
        "coffee" to "el café",
        "milk" to "la leche",
        "beer" to "la cerveza",
        "wine" to "el vino",
        "the bill, please" to "la cuenta, por favor",
        "house" to "la casa",
        "street" to "la calle",
        "city" to "la ciudad",
        "airport" to "el aeropuerto",
        "train station" to "la estación de tren",
        "hotel" to "el hotel",
        "room" to "la habitación",
        "bathroom" to "el baño",
        "left / right" to "izquierda / derecha",
        "straight ahead" to "todo recto",
        "today / tomorrow" to "hoy / mañana",
        "yesterday" to "ayer",
    )

    private val irregularVerbs: List<Pair<String, String>> = listOf(
        "be" to "was / were — been",
        "become" to "became — become",
        "begin" to "began — begun",
        "break" to "broke — broken",
        "bring" to "brought — brought",
        "build" to "built — built",
        "buy" to "bought — bought",
        "catch" to "caught — caught",
        "choose" to "chose — chosen",
        "come" to "came — come",
        "do" to "did — done",
        "drink" to "drank — drunk",
        "drive" to "drove — driven",
        "eat" to "ate — eaten",
        "fall" to "fell — fallen",
        "feel" to "felt — felt",
        "find" to "found — found",
        "fly" to "flew — flown",
        "forget" to "forgot — forgotten",
        "get" to "got — got / gotten",
        "give" to "gave — given",
        "go" to "went — gone",
        "grow" to "grew — grown",
        "have" to "had — had",
        "know" to "knew — known",
        "leave" to "left — left",
        "lose" to "lost — lost",
        "make" to "made — made",
        "meet" to "met — met",
        "pay" to "paid — paid",
        "read" to "read — read (pronounced “red”)",
        "run" to "ran — run",
        "say" to "said — said",
        "see" to "saw — seen",
        "sing" to "sang — sung",
        "speak" to "spoke — spoken",
        "take" to "took — taken",
        "teach" to "taught — taught",
        "think" to "thought — thought",
        "write" to "wrote — written",
    )

    private val worldCapitals: List<Pair<String, String>> = listOf(
        "France" to "Paris",
        "Germany" to "Berlin",
        "Italy" to "Rome",
        "Spain" to "Madrid",
        "Portugal" to "Lisbon",
        "United Kingdom" to "London",
        "Ireland" to "Dublin",
        "Netherlands" to "Amsterdam",
        "Belgium" to "Brussels",
        "Switzerland" to "Bern",
        "Austria" to "Vienna",
        "Poland" to "Warsaw",
        "Czechia" to "Prague",
        "Slovakia" to "Bratislava",
        "Hungary" to "Budapest",
        "Greece" to "Athens",
        "Türkiye" to "Ankara",
        "Russia" to "Moscow",
        "Ukraine" to "Kyiv",
        "Norway" to "Oslo",
        "Sweden" to "Stockholm",
        "Finland" to "Helsinki",
        "Denmark" to "Copenhagen",
        "Iceland" to "Reykjavík",
        "United States" to "Washington, D.C.",
        "Canada" to "Ottawa",
        "Mexico" to "Mexico City",
        "Brazil" to "Brasília",
        "Argentina" to "Buenos Aires",
        "Chile" to "Santiago",
        "Peru" to "Lima",
        "Colombia" to "Bogotá",
        "China" to "Beijing",
        "Japan" to "Tokyo",
        "South Korea" to "Seoul",
        "India" to "New Delhi",
        "Thailand" to "Bangkok",
        "Vietnam" to "Hanoi",
        "Indonesia" to "Jakarta",
        "Australia" to "Canberra",
        "New Zealand" to "Wellington",
        "Egypt" to "Cairo",
        "South Africa (executive capital)" to "Pretoria",
        "Kenya" to "Nairobi",
        "Morocco" to "Rabat",
    )

    private val derivatives: List<Pair<String, String>> = listOf(
        "d/dx xⁿ" to "n·xⁿ⁻¹",
        "d/dx c (constant)" to "0",
        "d/dx sin x" to "cos x",
        "d/dx cos x" to "−sin x",
        "d/dx tan x" to "sec² x",
        "d/dx cot x" to "−csc² x",
        "d/dx sec x" to "sec x · tan x",
        "d/dx csc x" to "−csc x · cot x",
        "d/dx eˣ" to "eˣ",
        "d/dx aˣ" to "aˣ · ln a",
        "d/dx ln x" to "1/x",
        "d/dx log_a x" to "1 / (x · ln a)",
        "d/dx √x" to "1 / (2√x)",
        "d/dx 1/x" to "−1/x²",
        "Product rule: (f·g)′" to "f′·g + f·g′",
        "Quotient rule: (f/g)′" to "(f′·g − f·g′) / g²",
        "Chain rule: (f(g(x)))′" to "f′(g(x)) · g′(x)",
        "d/dx arcsin x" to "1 / √(1 − x²)",
        "d/dx arccos x" to "−1 / √(1 − x²)",
        "d/dx arctan x" to "1 / (1 + x²)",
        "d/dx sinh x" to "cosh x",
        "d/dx cosh x" to "sinh x",
        "Definition of the derivative" to "f′(x) = lim(h→0) [f(x+h) − f(x)] / h",
        "d/dx x·ln x" to "ln x + 1",
        "d/dx f(x)·c (constant multiple)" to "c · f′(x)",
    )

    private val anatomyBasics: List<Pair<String, String>> = listOf(
        "How many bones are in the adult human body?" to "206",
        "What is the largest organ of the human body?" to "The skin",
        "What is the largest bone?" to "The femur (thigh bone)",
        "What is the smallest bone?" to "The stapes, in the middle ear",
        "How many chambers does the heart have?" to "Four: two atria and two ventricles",
        "What do red blood cells carry, and with what protein?" to "Oxygen, bound to hemoglobin",
        "Where is insulin produced?" to "In the beta cells of the pancreatic islets",
        "Which organ produces bile?" to "The liver",
        "Where is bile stored?" to "In the gallbladder",
        "What is the largest artery?" to "The aorta",
        "What is the medical name for the windpipe?" to "The trachea",
        "Which muscle separates the chest from the abdomen?" to "The diaphragm",
        "Which gland is called the “master gland”?" to "The pituitary gland",
        "Which organs filter blood and produce urine?" to "The kidneys",
        "What connects muscle to bone?" to "A tendon",
        "What connects bone to bone?" to "A ligament",
        "What is the hardest substance in the body?" to "Tooth enamel",
        "How many ribs does a human have?" to "24 (12 pairs)",
        "What is the largest part of the brain?" to "The cerebrum",
        "Which part of the brain controls balance and coordination?" to "The cerebellum",
        "What is the heart muscle called?" to "The myocardium",
        "What is the medical name for the voice box?" to "The larynx",
        "What are the smallest blood vessels called?" to "Capillaries",
        "How many teeth does an adult normally have?" to "32",
        "What is the anatomical name of the kneecap?" to "The patella",
        "What is the anatomical name of the collarbone?" to "The clavicle",
        "What is the anatomical name of the shoulder blade?" to "The scapula",
        "Which bone is in the upper arm?" to "The humerus",
        "Which muscle group is at the front of the thigh?" to "The quadriceps",
        "What is the longest nerve in the body?" to "The sciatic nerve",
    )

    private val medicalTerminology: List<Pair<String, String>> = listOf(
        "brady-" to "slow (bradycardia — slow heart rate)",
        "tachy-" to "fast (tachycardia — fast heart rate)",
        "-itis" to "inflammation (gastritis, arthritis)",
        "-ectomy" to "surgical removal (appendectomy)",
        "-otomy" to "surgical incision (craniotomy)",
        "-ostomy" to "creating a surgical opening (colostomy)",
        "hyper-" to "above normal, excessive (hypertension)",
        "hypo-" to "below normal (hypoglycemia)",
        "-emia" to "blood condition (anemia)",
        "hemo- / hemato-" to "blood (hemorrhage, hematology)",
        "cardio-" to "heart (cardiology)",
        "nephro- / ren-" to "kidney (nephrology, renal)",
        "hepato-" to "liver (hepatitis)",
        "gastro-" to "stomach (gastroenterology)",
        "neuro-" to "nerve, nervous system (neurology)",
        "osteo-" to "bone (osteoporosis)",
        "myo-" to "muscle (myocardium)",
        "derm- / cutane-" to "skin (dermatology, subcutaneous)",
        "-algia" to "pain (neuralgia, myalgia)",
        "-pathy" to "disease (neuropathy)",
        "-plasty" to "surgical repair (rhinoplasty)",
        "-scopy" to "visual examination (endoscopy)",
        "-megaly" to "enlargement (hepatomegaly)",
        "dys-" to "difficult, painful, abnormal (dyspnea)",
        "a- / an-" to "absence of (apnea, anemia)",
        "poly-" to "many, much (polyuria)",
        "oligo-" to "few, scanty (oliguria)",
        "-uria" to "urine condition (hematuria)",
        "leuko-" to "white (leukocyte)",
        "erythro-" to "red (erythrocyte)",
    )

    private val legalLatin: List<Pair<String, String>> = listOf(
        "habeas corpus" to "“Produce the body” — protection against unlawful detention",
        "mens rea" to "Guilty mind — the mental element of a crime",
        "actus reus" to "Guilty act — the physical element of a crime",
        "pro bono" to "Legal work done free of charge, for the public good",
        "de facto" to "In fact, in practice (regardless of what the law says)",
        "de jure" to "By law, in principle",
        "prima facie" to "At first sight; sufficient to establish a case unless rebutted",
        "sub judice" to "Under judicial consideration; not to be discussed publicly",
        "ultra vires" to "Beyond one's legal power or authority",
        "inter alia" to "Among other things",
        "bona fide" to "In good faith; genuine",
        "caveat emptor" to "Let the buyer beware",
        "res judicata" to "A matter already judged — cannot be re-litigated",
        "in camera" to "In private; hearing held in a closed courtroom",
        "amicus curiae" to "“Friend of the court” — a non-party who assists with expertise",
        "ipso facto" to "By the fact itself",
        "obiter dictum" to "A remark made in passing — persuasive but not binding",
        "ratio decidendi" to "The rationale for the decision — the binding part of a judgment",
        "stare decisis" to "“To stand by things decided” — the doctrine of precedent",
        "ex parte" to "On behalf of one side only, without the other party present",
    )

    private val serbianSurvival: List<SerbianPhrase> = listOf(
        SerbianPhrase("Hello (informal)", "Привет", "Ћао", "Ćao", "ча́о", "Самое частое приветствие и прощание среди друзей."),
        SerbianPhrase("Good day / Hello", "Добрый день", "Добар дан", "Dobar dan", "до́бар да́н", "Вежливое приветствие в магазине, банке или кафе."),
        SerbianPhrase("Thank you", "Спасибо", "Хвала", "Hvala", "хва́ла", "Универсальная благодарность в любой ситуации."),
        SerbianPhrase("Please / You're welcome", "Пожалуйста", "Молим", "Molim", "мо́лим", "Ответ на «хвала» или вежливая просьба."),
        SerbianPhrase("Excuse me / Sorry", "Извините", "Извините", "Izvinite", "изви́ните", "Вежливое обращение на «вы» в транспорте и на улице."),
        SerbianPhrase("How much does it cost?", "Сколько стоит?", "Колико кошта?", "Koliko košta?", "ко́лико ко́шта", "На рынке, в магазине или такси."),
        SerbianPhrase("The bill, please", "Счёт, пожалуйста", "Рачун, молим", "Račun, molim", "ра́чун, мо́лим", "В кафе или ресторане, чтобы попросить счёт."),
        SerbianPhrase("Can I pay by card?", "Можно оплатить картой?", "Може картицом?", "Može karticom?", "мо́же ка́ртицом", "Короткий естественный вопрос на кассе."),
        SerbianPhrase("Where is the pharmacy?", "Где аптека?", "Где је апотека?", "Gde je apoteka?", "где́ је апоте́ка", "Спросить дорогу до ближайшей аптеки."),
        SerbianPhrase("I don't understand", "Я не понимаю", "Не разумем", "Ne razumem", "не разу́мем", "Помогает попросить собеседника сказать проще."),
        SerbianPhrase("Speak more slowly, please", "Говорите медленнее, пожалуйста", "Говорите спорије, молим", "Govorite sporije, molim", "гово́рите спо́рије, мо́лим", "Когда сербы говорят слишком быстро."),
        SerbianPhrase("Water without gas", "Вода без газа", "Негазирана вода", "Negazirana voda", "негази́рана во́да", "В кафе: иначе часто принесут газированную."),
        SerbianPhrase("Straight ahead", "Прямо", "Право", "Pravo", "пра́во", "Осторожно, ложный друг: «право» значит «прямо», а не направо!"),
        SerbianPhrase("Left / Right", "Налево / Направо", "Лево / Десно", "Levo / Desno", "ле́во / де́сно", "Навигация пешком и в такси."),
        SerbianPhrase("No problem / All good", "Без проблем", "Нема проблема", "Nema problema", "не́ма пробле́ма", "Тёплый повседневный ответ."),
    )

    private val serbianSocial: List<SerbianPhrase> = listOf(
        SerbianPhrase("How are you?", "Как дела?", "Како си?", "Kako si?", "ка́ко си", "Неформальный вопрос другу или сверстнику."),
        SerbianPhrase("Great, and you?", "Отлично, а ты?", "Одлично, а ти?", "Odlično, a ti?", "о́длично, а ти́", "Естественный ответ на «како си?»."),
        SerbianPhrase("One espresso, please", "Один эспрессо, пожалуйста", "Један еспресо, молим", "Jedan espreso, molim", "је́дан еспре́со, мо́лим", "Заказ в любой белградской кофейне."),
        SerbianPhrase("Nice to meet you", "Приятно познакомиться", "Драго ми је", "Drago mi je", "дра́го ми је", "Говорят при первом знакомстве."),
        SerbianPhrase("What's your name?", "Как тебя зовут?", "Како се зовеш?", "Kako se zoveš?", "ка́ко се зо́веш", "Знакомство в неформальной обстановке."),
        SerbianPhrase("Where are you from?", "Откуда ты?", "Одакле си?", "Odakle si?", "ода́кле си", "Частый вопрос при знакомстве."),
        SerbianPhrase("Cheers!", "На здоровье! (тост)", "Живели!", "Živeli!", "жи́вели", "Традиционный сербский тост."),
        SerbianPhrase("Let's grab a coffee", "Пойдём выпьем кофе", "Идемо на кафу", "Idemo na kafu", "и́демо на ка́фу", "Главное сербское приглашение пообщаться."),
        SerbianPhrase("See you tomorrow", "Увидимся завтра", "Видимо се сутра", "Vidimo se sutra", "ви́димо се су́тра", "Тёплое прощание."),
        SerbianPhrase("Take it easy / Slowly", "Не спеши / Потихоньку", "Полако", "Polako", "пола́ко", "Культурный код Сербии: спокойно, без суеты."),
    )

    private val serbianDating: List<SerbianPhrase> = listOf(
        SerbianPhrase("You look great", "Ты отлично выглядишь", "Одлично изгледаш", "Odlično izgledaš", "о́длично и́згледаш", "Искренний и естественный комплимент на встрече."),
        SerbianPhrase("I really like spending time with you", "Мне очень хорошо с тобой", "Много ми је лепо с тобом", "Mnogo mi je lepo s tobom", "мно́го ми је ле́по с то́бом", "Тёплая фраза во время или после свидания."),
        SerbianPhrase("Would you like to go for a walk?", "Хочешь прогуляться?", "Хоћеш да прошетамо?", "Hoćeš da prošetamo?", "хо́ћеш да проше́тамо", "Лёгкое приглашение пройтись по набережной."),
        SerbianPhrase("You have a beautiful smile", "У тебя красивая улыбка", "Имаш прелеп осмех", "Imaš prelep osmeh", "и́маш пре́леп о́смех", "Классический мягкий комплимент."),
        SerbianPhrase("I miss you", "Я скучаю по тебе", "Недостајеш ми", "Nedostaješ mi", "недоста́јеш ми", "Личная и тёплая фраза."),
        SerbianPhrase("Let's meet this evening", "Давай увидимся вечером", "Видимо се вечерас", "Vidimo se večeras", "ви́димо се вече́рас", "Договориться о встрече на вечер."),
        SerbianPhrase("Text me when you get home", "Напиши, как доберёшься домой", "Јави се кад стигнеш кући", "Javi se kad stigneš kući", "ја́ви се кад сти́гнеш ку́ћи", "Заботливое прощание после свидания."),
        SerbianPhrase("Good night, sleep well", "Спокойной ночи, сладких снов", "Лаку ноћ, лепо спавај", "Laku noć, lepo spavaj", "ла́ку но́ћ, ле́по спа́вај", "Тёплое пожелание перед сном."),
    )
}
