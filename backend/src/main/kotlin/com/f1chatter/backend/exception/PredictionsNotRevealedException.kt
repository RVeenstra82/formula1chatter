package com.f1chatter.backend.exception

/**
 * Thrown when someone asks for the full field of predictions for a race whose
 * prediction window is still open. Everyone's picks are only public once no one
 * can still submit or change theirs.
 */
class PredictionsNotRevealedException(message: String) : RuntimeException(message)
