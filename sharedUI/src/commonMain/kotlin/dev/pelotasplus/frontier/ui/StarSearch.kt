package dev.pelotasplus.frontier.ui

import dev.pelotasplus.frontier.galaxy.Galaxy
import dev.pelotasplus.frontier.galaxy.SOL_SQUARE
import dev.pelotasplus.frontier.galaxy.Square
import dev.pelotasplus.frontier.galaxy.StarNumber

/** Two or three whole numbers with commas between, else null. */
fun readPlace(text: String): List<Int>? {
    val parts = text.split(',').map { it.trim().toIntOrNull() ?: return null }
    return parts.takeIf { it.size in 2..3 }
}

/** Finds stars by what a person types. */
class StarSearch(private val galaxy: Galaxy) {
    sealed interface Result {
        class One(val number: StarNumber) : Result
        class Many(val numbers: List<StarNumber>) : Result
        class Nothing(val message: String) : Result
    }

    fun find(text: String): Result {
        val place = readPlace(text) ?: return byName(text.trim())
        // As the original's map counts: Sol's square is 0, 0.
        val x = place[0].toLong() + SOL_SQUARE.x
        val y = place[1].toLong() + SOL_SQUARE.y
        if (x !in 0..<GALAXY || y !in 0..<GALAXY) return Result.Nothing("That is outside the galaxy.")
        val square = Square(x.toInt(), y.toInt())
        val many = galaxy.count(square)
        if (place.size == 2) {
            return if (many == 0) Result.Nothing("There are no stars at ${place[0]}, ${place[1]}.") else Result.Many(List(many) { StarNumber(square, it) })
        }
        if (place[2] !in 0..<many) return Result.Nothing("There is no such star: ${place[0]}, ${place[1]} has $many, counted from 0.")
        return Result.One(StarNumber(square, place[2]))
    }

    private fun byName(name: String): Result = when {
        name.isEmpty() -> Result.Nothing("Type the name of a star near Sol, or a place: x, y or x, y, n.")
        ',' in name -> Result.Nothing("A place is two or three whole numbers: x, y or x, y, n.")
        else -> galaxy.find(name)?.let { Result.One(it) } ?: Result.Nothing("No star near Sol is called $name. Others are found by their place: x, y or x, y, n.")
    }

    private companion object {
        const val GALAXY = 8192
    }
}
