package com.pantech.stonemanager.audio

/**
 * Mute bookkeeping for the STONE speaker.
 *
 * The speaker has no mute command of its own: muting is `SET_VOLUME(0)`. To give the user's own
 * level back on unmute, the last audible level is remembered, and a mute with no usable history
 * (the panel started at 0, or the level was dragged to 0) unmutes to [DEFAULT_UNMUTE_VOLUME]
 * instead of leaving the speaker silent at 0.
 *
 * Kept free of Android types so the toggle rules can be unit tested on the JVM.
 */
object VolumeMute {

    const val MIN_VOLUME = 0
    const val MAX_VOLUME = 30

    /** Level restored when there is no audible level to go back to. */
    const val DEFAULT_UNMUTE_VOLUME = 8

    data class Result(
        val volume: Int,
        val isMuted: Boolean,
        val lastAudibleVolume: Int
    )

    /** What the speaker shows after a drag/tap on the volume gauge. */
    fun afterVolumeChange(level: Int, lastAudibleVolume: Int): Result {
        val clamped = level.coerceIn(MIN_VOLUME, MAX_VOLUME)
        return Result(
            volume = clamped,
            isMuted = clamped == MIN_VOLUME,
            lastAudibleVolume = if (clamped > MIN_VOLUME) clamped else audibleFloor(lastAudibleVolume)
        )
    }

    /** One tap on the round mute button: silent now, the user's level back on the next tap. */
    fun toggle(volume: Int, lastAudibleVolume: Int): Result =
        if (volume == MIN_VOLUME) unmute(lastAudibleVolume) else mute(volume, lastAudibleVolume)

    fun mute(volume: Int, lastAudibleVolume: Int): Result {
        val clamped = volume.coerceIn(MIN_VOLUME, MAX_VOLUME)
        return Result(
            volume = MIN_VOLUME,
            isMuted = true,
            lastAudibleVolume = if (clamped > MIN_VOLUME) clamped else audibleFloor(lastAudibleVolume)
        )
    }

    fun unmute(lastAudibleVolume: Int): Result {
        val restored = if (lastAudibleVolume in 1..MAX_VOLUME) {
            lastAudibleVolume
        } else {
            DEFAULT_UNMUTE_VOLUME
        }
        return Result(volume = restored, isMuted = false, lastAudibleVolume = restored)
    }

    /** Rebuilds the mute flag from a level read back from the speaker or the saved settings. */
    fun fromVolume(volume: Int, lastAudibleVolume: Int): Result {
        val clamped = volume.coerceIn(MIN_VOLUME, MAX_VOLUME)
        return Result(
            volume = clamped,
            isMuted = clamped == MIN_VOLUME,
            lastAudibleVolume = if (clamped > MIN_VOLUME) clamped else audibleFloor(lastAudibleVolume)
        )
    }

    /** A level that can be restored: never 0, never out of range. */
    fun audibleFloor(lastAudibleVolume: Int): Int =
        if (lastAudibleVolume in 1..MAX_VOLUME) lastAudibleVolume else DEFAULT_UNMUTE_VOLUME
}
