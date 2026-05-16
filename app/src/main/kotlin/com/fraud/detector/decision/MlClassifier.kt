package com.fraud.detector.decision

/**
 * On-device ML classifier interface. Implementations wrap TFLite interpreters.
 *
 * The decision engine treats each classifier as a [Signal]-emitter so the
 * pipeline stays composable: text classifier, voice anti-spoof, etc. all
 * implement the same shape.
 */
interface MlClassifier<I> {
    /** Stable identifier for logging / explainability. */
    val name: String

    /** Returns null if the classifier cannot run (model not loaded, etc.). */
    suspend fun classify(input: I): Signal?
}
