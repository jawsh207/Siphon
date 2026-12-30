package app.tube.siphon

/**
 * Tells the picture-in-picture window being closed (dragged onto the X) apart from it being
 * expanded back to the full app. Android reports both the same way, as leaving
 * picture-in-picture; what differs is that closing also stops the activity, and that can come
 * before or after the report. [MainActivity] passes on what happens to it.
 */
class PictureInPictureWatch {
    private var inside = false
    private var left = false

    /**
     * Picture-in-picture was entered or left ([inPictureInPicture]) while the activity was on
     * screen or already stopped ([onScreen]). True if this means the window was closed.
     */
    fun changed(inPictureInPicture: Boolean, onScreen: Boolean): Boolean {
        val leaving = inside && !inPictureInPicture
        inside = inPictureInPicture
        left = leaving && onScreen
        return leaving && !onScreen
    }

    /** The activity is in front again, so the window was expanded rather than closed. */
    fun resumed() {
        left = false
    }

    /**
     * The activity stopped. True if this means the window was closed; stopping while still in
     * picture-in-picture is only the screen turning off.
     */
    fun stopped(): Boolean = left.also { left = false }
}
