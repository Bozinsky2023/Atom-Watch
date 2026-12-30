package com.bozinsky.atomwatch

/** How hours are shown. [name] is what gets stored, so do not rename entries. */
enum class HourFormat(val label: Int) {
    SYSTEM(R.string.format_system),
    H24(R.string.format_24),
    H12(R.string.format_12),
    ;

    fun is24(system: Boolean): Boolean = when (this) {
        SYSTEM -> system
        H24 -> true
        H12 -> false
    }

    fun next(): HourFormat = entries[(ordinal + 1) % entries.size]

    companion object {
        fun of(name: String?): HourFormat = entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}
