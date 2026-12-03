package app.tube.siphon.extract

/** An image YouTube offers in several sizes: its address and size in pixels (-1 when unknown). */
data class ImageOption(val url: String, val width: Int, val height: Int)

/**
 * Picks which of an image's sizes to load for a slot [targetWidth] pixels wide: the smallest
 * that's at least that wide, so it stays sharp without downloading more than needed. If none is
 * wide enough, the widest. Sizes YouTube didn't state count as smaller than any known size, so
 * they're only picked when nothing else is offered.
 */
fun pickImage(options: List<ImageOption>, targetWidth: Int): String? {
    if (options.isEmpty()) return null
    val known = options.filter { it.width > 0 }
    if (known.isEmpty()) return options.first().url
    return (known.filter { it.width >= targetWidth }.minByOrNull { it.width } ?: known.maxBy { it.width }).url
}
