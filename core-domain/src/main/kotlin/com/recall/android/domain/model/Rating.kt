package com.recall.android.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Recall rating chosen by the learner after revealing the answer.
 * Enum order matches the left-to-right order of rating buttons in a study session.
 */
@Serializable
enum class Rating(
    val rawValue: String,
    val title: String,
) {
    @SerialName("again")
    AGAIN("again", "Again"),

    @SerialName("hard")
    HARD("hard", "Hard"),

    @SerialName("good")
    GOOD("good", "Good"),

    @SerialName("easy")
    EASY("easy", "Easy");

    /** Whether the rating counts as a successful recall (for stats and scheduler branching). */
    val isSuccess: Boolean
        get() = this != AGAIN

    companion object {
        fun fromRaw(raw: String): Rating? = entries.firstOrNull { it.rawValue == raw }
    }
}
