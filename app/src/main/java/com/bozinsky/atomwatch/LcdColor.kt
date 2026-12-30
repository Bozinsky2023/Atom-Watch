package com.bozinsky.atomwatch

/** Muted panel tints of classic digital watches. [name] is what gets stored, so do not rename entries. */
enum class LcdColor(val argb: Int, val label: Int) {
    GREEN(0xFF8B9D8B.toInt(), R.string.lcd_green),
    OLIVE(0xFFA0A67E.toInt(), R.string.lcd_olive),
    MINT(0xFF9DBFA8.toInt(), R.string.lcd_mint),
    GREY(0xFFA2A8A3.toInt(), R.string.lcd_grey),
    SILVER(0xFFC1C6C2.toInt(), R.string.lcd_silver),
    BLUE(0xFF8FA6B8.toInt(), R.string.lcd_blue),
    ICE(0xFFA3BFC4.toInt(), R.string.lcd_ice),
    YELLOW(0xFFC4BF85.toInt(), R.string.lcd_yellow),
    AMBER(0xFFCBA56C.toInt(), R.string.lcd_amber),
    SAND(0xFFC2B59B.toInt(), R.string.lcd_sand),
    ROSE(0xFFC4A3A1.toInt(), R.string.lcd_rose),
    VIOLET(0xFFA9A1BC.toInt(), R.string.lcd_violet),
    ;

    companion object {
        fun of(name: String?): LcdColor = entries.firstOrNull { it.name == name } ?: GREEN
    }
}
