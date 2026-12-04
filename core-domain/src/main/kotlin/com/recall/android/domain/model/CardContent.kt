package com.recall.android.domain.model

import kotlinx.serialization.Serializable

/**
 * Value of a single card field. Primarily text, with optional media references
 * reserved for images, audio, and drawings.
 */
@Serializable
data class CardContent(
    val text: String,
    val imageReference: String? = null,
    val audioReference: String? = null,
    val drawingReference: String? = null,
) {
    val isEmpty: Boolean
        get() = text.trim().isEmpty() &&
            imageReference == null &&
            audioReference == null &&
            drawingReference == null

    companion object {
        fun text(value: String): CardContent = CardContent(text = value)
    }
}

/** Values of a card's fields keyed by [FieldDefinition.key]. */
typealias CardFieldValues = Map<String, CardContent>

/** Combined text of a card face (non-blank fields joined by newline) for previews and lists. */
fun CardFieldValues.renderedText(face: CardFace): String =
    face.fieldKeys
        .mapNotNull { key -> this[key]?.text }
        .filter { it.trim().isNotEmpty() }
        .joinToString("\n")
