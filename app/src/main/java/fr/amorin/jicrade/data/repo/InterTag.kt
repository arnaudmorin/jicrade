package fr.amorin.jicrade.data.repo

const val MAX_TAG_LENGTH = 50
private val PREFIXES = setOf("inter:", "Inter:", "INTER:")

/** Intervention tag: `inter:[minutes]:[email]:[comment]`, every part after the prefix optional. */
data class InterTag(val minutes: Int?, val email: String, val comment: String) {
    val text: String get() = "inter:${minutes ?: ""}:$email" + if (comment.isNotEmpty()) ":$comment" else ""
    val valid: Boolean get() = text.length <= MAX_TAG_LENGTH
}

fun parseInterTag(tag: String): InterTag? {
    if (tag.take(6) !in PREFIXES) return null
    val parts = tag.drop(6).split(':', limit = 3)
    return InterTag(parts[0].toIntOrNull(), parts.getOrElse(1) { "" }, parts.getOrElse(2) { "" })
}

fun isMyInterTag(tag: String, email: String) = parseInterTag(tag)?.email?.equals(email, ignoreCase = true) == true

fun myInterTag(tags: List<String>, email: String): InterTag? = tags.firstOrNull { isMyInterTag(it, email) }?.let(::parseInterTag)
