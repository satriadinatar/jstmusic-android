package com.satriadinatar.jstmusic.core.model

import java.io.IOException

/**
 * Failures of the YouTube Music backend. An [IOException] so that network and playback code
 * can treat it like any other load error. Messages never contain URLs or credentials.
 */
sealed class MusicException(message: String, cause: Throwable? = null) : IOException(message, cause) {
    class Http(val code: Int, detail: String = "") :
        MusicException(if (detail.isBlank()) "HTTP error $code" else "HTTP $code: $detail")

    class Unplayable(val status: String, val reason: String) :
        MusicException(reason.ifBlank { "Track unplayable ($status)" })

    class NoPlayableStream : MusicException("No compatible audio stream found")

    class InvalidResponse(cause: Throwable? = null) :
        MusicException("Unexpected response from YouTube Music", cause)

    class AuthenticationRequired : MusicException("Sign in to use this feature")
}
