package fr.amorin.jicrade.data.repo

fun interTag(minutes: Int, email: String) = "inter:$minutes:$email"

fun myInterMinutes(tag: String, email: String): Int? {
    val parts = tag.split(':', limit = 3)
    if (parts.size != 3 || parts[0] != "inter" || !parts[2].equals(email, ignoreCase = true)) return null
    return parts[1].toIntOrNull()
}

fun isMyInterTag(tag: String, email: String) = myInterMinutes(tag, email) != null

fun myInterMinutes(tags: List<String>, email: String): Int? = tags.firstNotNullOfOrNull { myInterMinutes(it, email) }
