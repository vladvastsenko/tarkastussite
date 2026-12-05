package fi.vladi.tarkastussite

import java.time.LocalDate

internal object DiaryValidation {
    fun valid(date: String, workers: String, content: List<String>): Boolean {
        if (!date.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")) || runCatching { LocalDate.parse(date) }.isFailure) return false
        if (workers.isNotEmpty() && workers.toIntOrNull()?.let { it in 0..100000 } != true) return false
        return content.any { it.isNotBlank() } || workers.isNotEmpty()
    }
}
