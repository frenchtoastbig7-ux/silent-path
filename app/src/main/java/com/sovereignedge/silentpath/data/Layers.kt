package com.sovereignedge.silentpath.data

/** The depths of the game's internet, in the order the player goes down through them. */
object Layers {
    val ALL = listOf("Tutorial", "Level D", "Level C", "Level B", "Level A", "Endings")

    /** Short blurbs for headers. */
    fun blurb(layer: String) = when (layer) {
        "Tutorial" -> "The desktop and its tools"
        "Level D" -> "The open deep web, down to c.rdx"
        "Level C" -> "Five pieces of a code"
        "Level B" -> "The forum, the chain of puzzles"
        "Level A" -> "Safe mode and the last door"
        "Endings" -> "Four ways out"
        else -> ""
    }
}
