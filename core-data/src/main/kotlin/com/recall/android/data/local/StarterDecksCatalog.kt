package com.recall.android.data.local

import com.recall.android.domain.importers.RecallDeckCodec
import com.recall.android.domain.model.NoteTypeIdentifier
import com.recall.android.domain.model.NoteTypeRegistry
import com.recall.android.domain.model.PublishedDeck
import com.recall.android.domain.model.SharedCardPayload
import com.recall.android.domain.model.SharedDeckPayload
import com.recall.android.domain.scheduling.SchedulerIdentifier

data class CatalogCategory(
    val id: String,
    val title: String,
    val symbol: String,
    val tintHex: Long,
)

/**
 * Bundled curated library decks ported 1:1 from iOS `CommunityCatalog.swift` +
 * bundled Serbian travel `.recalldeck` packs + Programming/CS & History packs.
 */
object StarterDecksCatalog {
    private data class SerbianDeckSpec(
        val id: String,
        val resourcePath: String,
        val expectedCount: Int? = null,
        val symbol: String,
        val tintHex: Long,
        val optionalResource: Boolean = false,
    )

    private val serbianSpecs = listOf(
        SerbianDeckSpec(
            id = "serbian-01-survival",
            resourcePath = "serbian_decks/Serbian-01-Survival.recalldeck",
            expectedCount = 90,
            symbol = "suitcase.rolling.fill",
            tintHex = 0x4A90E2L,
        ),
        SerbianDeckSpec(
            id = "serbian-02-social",
            resourcePath = "serbian_decks/Serbian-02-Social.recalldeck",
            expectedCount = 45,
            symbol = "person.2.fill",
            tintHex = 0x8E6CD1L,
        ),
        SerbianDeckSpec(
            id = "serbian-03-dating",
            resourcePath = "serbian_decks/Serbian-03-Dating.recalldeck",
            expectedCount = 30,
            symbol = "heart.fill",
            tintHex = 0xE8537AL,
        ),
        SerbianDeckSpec(
            id = "serbian-04-city-life",
            resourcePath = "serbian_decks/Serbian-04-CityLife.recalldeck",
            expectedCount = null,
            symbol = "building.2.fill",
            tintHex = 0x10B981L,
            optionalResource = true,
        ),
        SerbianDeckSpec(
            id = "serbian-05-slang-and-flow",
            resourcePath = "serbian_decks/Serbian-05-SlangAndFlow.recalldeck",
            expectedCount = null,
            symbol = "flame.fill",
            tintHex = 0xF59E0BL,
            optionalResource = true,
        ),
    )

    val categories: List<CatalogCategory> = listOf(
        CatalogCategory("Languages", "Languages", "character.bubble.fill", 0xE8537AL),
        CatalogCategory("Geography", "Geography", "globe.europe.africa.fill", 0x2ECC71L),
        CatalogCategory("Programming", "Programming & CS", "chevron.left.forwardslash.chevron.right", 0x0EA5E9L),
        CatalogCategory("Math", "Math", "function", 0xB14CE0L),
        CatalogCategory("Anatomy", "Anatomy", "lungs.fill", 0x3C7DFFL),
        CatalogCategory("Medicine", "Medicine", "cross.case.fill", 0x1FA2A6L),
        CatalogCategory("History", "History", "clock.arrow.circlepath", 0xD97706L),
        CatalogCategory("Law", "Law", "scalemass", 0x6C5CE7L),
    )

    private val loadedSerbianResult: Pair<List<PublishedDeck>, List<String>> by lazy {
        val loaded = mutableListOf<PublishedDeck>()
        val failures = mutableListOf<String>()
        val classLoader = StarterDecksCatalog::class.java.classLoader
        for (spec in serbianSpecs) {
            try {
                val stream = classLoader?.getResourceAsStream(spec.resourcePath)
                if (stream == null) {
                    if (!spec.optionalResource) {
                        failures += spec.id
                    }
                    continue
                }
                val rawJson = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val payload = RecallDeckCodec.decodeFromString(rawJson)
                validateSerbianPayload(payload, spec)
                loaded += PublishedDeck(
                    id = spec.id,
                    title = payload.name,
                    category = "Languages",
                    symbol = spec.symbol,
                    tintHex = spec.tintHex,
                    summary = payload.summary ?: "Curated offline Serbian travel deck.",
                    authorName = payload.authorName ?: "Recall team",
                    cardCount = payload.cards.size,
                    curated = true,
                    schedulerType = payload.schedulerType,
                    payload = payload,
                )
            } catch (_: Exception) {
                failures += spec.id
            }
        }
        loaded to failures
    }

    val availabilityNotice: String?
        get() {
            val failures = loadedSerbianResult.second
            if (failures.isEmpty()) return null
            return if (failures.size == 1) {
                "One curated Serbian deck is temporarily unavailable because its bundled data could not be loaded."
            } else {
                "${failures.size} curated Serbian decks are temporarily unavailable because their bundled data could not be loaded."
            }
        }

    val serbianDecks: List<PublishedDeck>
        get() = loadedSerbianResult.first

    val decks: List<PublishedDeck> by lazy {
        listOf(
            basicDeck(
                id = "spanish-essentials",
                title = "Spanish Essentials",
                category = "Languages",
                symbol = "character.bubble.fill",
                tintHex = 0xE8537AL,
                summary = "The first words and phrases you need in Spanish: greetings, directions, food and everyday questions.",
                schedulerType = SchedulerIdentifier.LANGUAGE.rawValue,
                cards = spanishEssentials,
            ),
            basicDeck(
                id = "english-irregular-verbs",
                title = "English Irregular Verbs",
                category = "Languages",
                symbol = "character.book.closed.fill",
                tintHex = 0xE8537AL,
                summary = "The 40 most common irregular verbs with their past simple and past participle forms.",
                schedulerType = SchedulerIdentifier.LANGUAGE.rawValue,
                cards = irregularVerbs,
            ),
            basicDeck(
                id = "world-capitals",
                title = "World Capitals",
                category = "Geography",
                symbol = "globe.europe.africa.fill",
                tintHex = 0x2ECC71L,
                summary = "Capitals of 45 countries across every continent — a classic geography refresher.",
                schedulerType = SchedulerIdentifier.SM2.rawValue,
                cards = worldCapitals,
            ),
            basicDeck(
                id = "cs-algorithms-complexity",
                title = "CS & Algorithms Essentials",
                category = "Programming",
                symbol = "chevron.left.forwardslash.chevron.right",
                tintHex = 0x0EA5E9L,
                summary = "Big-O complexities, core data structures, concurrency, and systems fundamentals.",
                schedulerType = SchedulerIdentifier.FSRS.rawValue,
                cards = csFundamentals,
            ),
            basicDeck(
                id = "calculus-derivatives",
                title = "Calculus: Derivatives",
                category = "Math",
                symbol = "function",
                tintHex = 0xB14CE0L,
                summary = "Every standard derivative and differentiation rule from a first calculus course.",
                schedulerType = SchedulerIdentifier.MATH.rawValue,
                cards = derivatives,
            ),
            basicDeck(
                id = "anatomy-basics",
                title = "Human Anatomy Basics",
                category = "Anatomy",
                symbol = "lungs.fill",
                tintHex = 0x3C7DFFL,
                summary = "Bones, organs and systems of the human body — the facts every anatomy course starts with.",
                schedulerType = SchedulerIdentifier.SM2.rawValue,
                cards = anatomyBasics,
            ),
            basicDeck(
                id = "medical-terminology",
                title = "Medical Terminology",
                category = "Medicine",
                symbol = "cross.case.fill",
                tintHex = 0x1FA2A6L,
                summary = "Prefixes, suffixes and roots that unlock thousands of medical terms.",
                schedulerType = SchedulerIdentifier.MEDICAL.rawValue,
                cards = medicalTerminology,
            ),
            basicDeck(
                id = "world-history-milestones",
                title = "World History Milestones",
                category = "History",
                symbol = "clock.arrow.circlepath",
                tintHex = 0xD97706L,
                summary = "Turning points, treaties, inventions, and eras from antiquity to the modern world.",
                schedulerType = SchedulerIdentifier.SM2.rawValue,
                cards = worldHistory,
            ),
            basicDeck(
                id = "legal-latin",
                title = "Legal Latin & Maxims",
                category = "Law",
                symbol = "scalemass",
                tintHex = 0x6C5CE7L,
                summary = "Latin terms and maxims every law student meets in the first year.",
                schedulerType = SchedulerIdentifier.SM2.rawValue,
                cards = legalLatin,
            ),
        ) + serbianDecks
    }

    fun decksInCategory(category: String): List<PublishedDeck> =
        decks.filter { it.category.equals(category, ignoreCase = true) }

    fun search(query: String): List<PublishedDeck> {
        val normalized = query.trim().lowercase()
        if (normalized.isEmpty()) return emptyList()
        return decks.filter { deck ->
            deck.id.lowercase().contains(normalized) ||
                deck.title.lowercase().contains(normalized) ||
                deck.category.lowercase().contains(normalized) ||
                (deck.summary?.lowercase()?.contains(normalized) == true) ||
                deck.authorName.lowercase().contains(normalized)
        }
    }

    fun deckById(id: String): PublishedDeck? = decks.firstOrNull { it.id == id }

    /**
     * Compact starter decks seeded on a brand-new empty database so the user can
     * immediately open a deck and try studying (including Serbian Travel + English Idioms).
     */
    fun initialSeedPayloads(): List<Pair<String, SharedDeckPayload>> {
        val result = mutableListOf<Pair<String, SharedDeckPayload>>()
        val survival = deckById("serbian-01-survival")?.payload
        if (survival != null) {
            result += "serbian-01-survival" to survival
        }
        result += "starter-english-idioms" to SharedDeckPayload(
            name = "English Idioms",
            summary = "Everyday idiomatic expressions for quick starter practice.",
            authorName = "Recall team",
            noteTypeId = NoteTypeIdentifier.BASIC.rawValue,
            schedulerType = SchedulerIdentifier.SM2.rawValue,
            newCardsPerDayLimit = 20,
            reviewsPerDayLimit = 0,
            cards = listOf(
                SharedCardPayload.basic("Break the ice", "Start a conversation in a friendly way to relieve tension", listOf("idioms")),
                SharedCardPayload.basic("Hit the books", "Begin studying seriously and with focus", listOf("idioms")),
                SharedCardPayload.basic("Bite the bullet", "Accept a difficult or unpleasant situation with courage", listOf("idioms")),
                SharedCardPayload.basic("Cut corners", "Do something poorly or cheaply to save time or effort", listOf("idioms")),
                SharedCardPayload.basic("Once in a blue moon", "Happening very rarely", listOf("idioms")),
            ),
        )
        return result
    }

    fun validateSerbianDeck(deck: PublishedDeck) {
        val payload = requireNotNull(deck.payload) { "Serbian deck ${deck.id} is missing payload" }
        val spec = serbianSpecs.firstOrNull { it.id == deck.id }
            ?: SerbianDeckSpec(deck.id, "", payload.cards.size, deck.symbol, deck.tintHex)
        validateSerbianPayload(payload, spec)
    }

    private fun validateSerbianPayload(payload: SharedDeckPayload, spec: SerbianDeckSpec) {
        require(payload.noteTypeId == NoteTypeIdentifier.SERBIAN_TRAVEL.rawValue) {
            "Unexpected template ${payload.noteTypeId}"
        }
        require(payload.schedulerType == SchedulerIdentifier.LANGUAGE.rawValue) {
            "Unexpected scheduler ${payload.schedulerType}"
        }
        val expectedCount = spec.expectedCount
        if (expectedCount != null) {
            require(payload.cards.size == expectedCount) {
                "Expected $expectedCount cards, found ${payload.cards.size}"
            }
        } else {
            require(payload.cards.isNotEmpty()) {
                "Expected non-empty deck for ${spec.id}"
            }
        }
        val blueprint = requireNotNull(NoteTypeRegistry.shared.blueprint(NoteTypeIdentifier.SERBIAN_TRAVEL))
        val requiredKeys = blueprint.fields.filter { it.isRequired }.map { it.key }
        payload.cards.forEachIndexed { index, card ->
            require(card.reverse == true) { "Card ${index + 1} is not bidirectional" }
            for (key in requiredKeys) {
                val value = card.fields[key]?.trim().orEmpty()
                require(value.isNotEmpty()) { "Card ${index + 1} is missing required field $key" }
            }
        }
    }

    private fun basicDeck(
        id: String,
        title: String,
        category: String,
        symbol: String,
        tintHex: Long,
        summary: String,
        schedulerType: String,
        cards: List<Pair<String, String>>,
    ): PublishedDeck {
        val payload = SharedDeckPayload(
            name = title,
            summary = summary,
            authorName = "Recall team",
            noteTypeId = NoteTypeIdentifier.BASIC.rawValue,
            schedulerType = schedulerType,
            newCardsPerDayLimit = 20,
            reviewsPerDayLimit = 0,
            cards = cards.map { (front, back) -> SharedCardPayload.basic(front, back) },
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

    private val csFundamentals: List<Pair<String, String>> = listOf(
        "Binary search time complexity" to "O(log n) time, O(1) iterative space",
        "Merge sort time & space complexity" to "O(n log n) worst-case time, O(n) auxiliary space, stable",
        "Quicksort average vs worst-case time" to "O(n log n) average, O(n²) worst-case, O(log n) stack space",
        "Hash table average lookup / insert / delete" to "O(1) amortized average; O(n) worst-case under heavy collisions",
        "Balanced BST (AVL / Red-Black) lookup & insert" to "O(log n) worst-case time",
        "Min-heap peek / push / pop" to "Peek O(1); push and pop O(log n); heapify O(n)",
        "Breadth-First Search (BFS) complexity" to "O(V + E) time, O(V) space; finds shortest path in unweighted graphs",
        "Dijkstra's algorithm with binary heap" to "O((V + E) log V); requires non-negative edge weights",
        "A* search optimality condition" to "Heuristic h(n) must be admissible (never overestimates true cost)",
        "Topological sort precondition" to "Graph must be a Directed Acyclic Graph (DAG)",
        "Dynamic programming two core properties" to "Optimal substructure and overlapping subproblems",
        "CAP theorem" to "Under a network partition (P), a distributed system trades off Consistency (C) vs Availability (A)",
        "ACID properties in databases" to "Atomicity, Consistency, Isolation, Durability",
        "Process vs Thread" to "Processes have isolated address spaces; threads share memory within a process",
        "Deadlock 4 Coffman conditions" to "Mutual exclusion, hold and wait, no preemption, circular wait",
        "TCP vs UDP" to "TCP is connection-oriented, ordered, and reliable; UDP is connectionless with minimal overhead",
        "HTTP idempotent methods" to "GET, HEAD, PUT, DELETE, OPTIONS, TRACE (POST is not idempotent)",
        "B-Tree advantage for disk databases" to "High branching factor minimizes tree height and disk page reads",
        "Bloom filter guarantee" to "Zero false negatives; tunable false-positive probability",
        "Tail call optimization (TCO)" to "Reuses the current stack frame when the recursive call is the function's final action",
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

    private val worldHistory: List<Pair<String, String>> = listOf(
        "1215 — Magna Carta" to "Charter signed by King John of England limiting royal authority under the rule of law",
        "1440s — Gutenberg printing press" to "Movable-type press in Mainz that accelerated literacy, science, and the Reformation",
        "1453 — Fall of Constantinople" to "Ottoman capture of the Byzantine capital, ending the Eastern Roman Empire",
        "1648 — Peace of Westphalia" to "Treaties ending the Thirty Years' War and shaping modern state sovereignty",
        "1776 — U.S. Declaration of Independence" to "Formal separation of the Thirteen Colonies from Great Britain",
        "1789 — Storming of the Bastille" to "Flashpoint of the French Revolution in Paris",
        "1815 — Congress of Vienna" to "Post-Napoleonic settlement establishing a century-long European balance of power",
        "1868 — Meiji Restoration" to "Rapid political and industrial modernization of Japan",
        "1914–1918 — World War I" to "Global conflict triggered after the assassination of Archduke Franz Ferdinand in Sarajevo",
        "1928 — Discovery of penicillin" to "Alexander Fleming observed antibacterial properties of Penicillium mold",
        "1945 — Founding of the United Nations" to "International organization formed after WWII to maintain global peace and cooperation",
        "1947 — Partition of India" to "End of British Raj creating independent India and Pakistan",
        "1957 — Launch of Sputnik 1" to "First artificial Earth satellite, opening the Space Age",
        "1969 — Apollo 11 Moon landing" to "First crewed landing on the Moon (Neil Armstrong and Buzz Aldrin)",
        "1989 — Fall of the Berlin Wall" to "Symbolic end of Cold War division in Europe",
        "1991 — World Wide Web goes public" to "Tim Berners-Lee published the first web site at CERN",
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
}
