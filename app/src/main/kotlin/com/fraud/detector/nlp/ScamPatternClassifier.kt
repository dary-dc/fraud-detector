package com.fraud.detector.nlp

import com.fraud.detector.decision.Signal
import java.util.Locale

/**
 * Detects scam-call language patterns. Strategy:
 *
 *  1. Always run the keyword/regex layer — fast, interpretable, no model needed.
 *  2. If a TFLite text classifier is installed (assets/scam_classifier.tflite),
 *     also run it and combine. Stub kept on the side; loading is a TODO when a
 *     trained model is available.
 *
 * Returns at most one [Signal] per utterance — the highest-weight match.
 */
class ScamPatternClassifier {

    private data class Pattern(
        val kind: Signal.Kind,
        val weight: Int,
        val message: String,
        val regex: Regex,
    )

    // Patterns chosen for high-precision scam tells. Matches are case-insensitive.
    // Each language is its own block so adding a new locale is grep-and-extend.
    private val patterns = englishPatterns + spanishPatterns

    private companion object {
        private val englishPatterns = listOf(
            Pattern(Signal.Kind.IMPERSONATION_PATTERN, 35,
                "Claims to be from IRS / tax authority",
                Regex("\\b(irs|internal revenue|hmrc|tax (office|authority))\\b", RegexOption.IGNORE_CASE)),
            Pattern(Signal.Kind.IMPERSONATION_PATTERN, 35,
                "Claims to be law enforcement",
                Regex("\\b(police|sheriff|fbi|interpol|warrant for your arrest)\\b", RegexOption.IGNORE_CASE)),
            Pattern(Signal.Kind.IMPERSONATION_PATTERN, 30,
                "Claims to be your bank's fraud team",
                Regex("\\b(bank.{0,15}(security|fraud)|verify your account)\\b", RegexOption.IGNORE_CASE)),
            Pattern(Signal.Kind.PAYMENT_REQUEST, 35,
                "Asks for gift cards / wire transfer / crypto",
                Regex("\\b(gift card|google play card|itunes card|wire transfer|bitcoin|crypto|western union|moneygram)\\b",
                    RegexOption.IGNORE_CASE)),
            Pattern(Signal.Kind.PAYMENT_REQUEST, 25,
                "Asks for card / SSN / OTP",
                Regex("\\b(social security|ssn|cvv|one[- ]time (code|password)|otp|pin code)\\b",
                    RegexOption.IGNORE_CASE)),
            Pattern(Signal.Kind.URGENCY_LANGUAGE, 18,
                "Urgency / threats",
                Regex("\\b(act now|immediately|right now|legal action|frozen|suspended|deportation|arrest)\\b",
                    RegexOption.IGNORE_CASE)),
            Pattern(Signal.Kind.SCAM_PHRASE, 22,
                "Tech-support scam phrasing",
                Regex("\\b(microsoft|apple|amazon).{0,15}(support|security|technician)\\b",
                    RegexOption.IGNORE_CASE)),
            Pattern(Signal.Kind.SCAM_PHRASE, 22,
                "Lottery / inheritance scam",
                Regex("\\b(you('?ve| have) won|lottery|prize|inheritance|unclaimed funds)\\b",
                    RegexOption.IGNORE_CASE)),
        )

        private val spanishPatterns = listOf(
            Pattern(Signal.Kind.IMPERSONATION_PATTERN, 35,
                "Se hace pasar por el SAT / Hacienda",
                Regex("\\b(sat|hacienda|servicio de administración tributaria|agencia tributaria)\\b",
                    RegexOption.IGNORE_CASE)),
            Pattern(Signal.Kind.IMPERSONATION_PATTERN, 35,
                "Se hace pasar por la policía",
                Regex("\\b(policía|polic[íi]a federal|guardia civil|fiscal[íi]a|orden de arresto)\\b",
                    RegexOption.IGNORE_CASE)),
            Pattern(Signal.Kind.IMPERSONATION_PATTERN, 30,
                "Se hace pasar por su banco",
                Regex("\\b(departamento de fraude|seguridad del banco|verifique su cuenta)\\b",
                    RegexOption.IGNORE_CASE)),
            Pattern(Signal.Kind.PAYMENT_REQUEST, 35,
                "Pide tarjetas de regalo / transferencia / cripto",
                Regex("\\b(tarjeta de regalo|transferencia bancaria|bitcoin|criptomoneda|western union|moneygram)\\b",
                    RegexOption.IGNORE_CASE)),
            Pattern(Signal.Kind.PAYMENT_REQUEST, 25,
                "Pide datos sensibles (CURP, CVV, OTP)",
                Regex("\\b(curp|n[úu]mero de seguro social|cvv|código de un solo uso|c[oó]digo de verificaci[oó]n|nip)\\b",
                    RegexOption.IGNORE_CASE)),
            Pattern(Signal.Kind.URGENCY_LANGUAGE, 18,
                "Urgencia / amenazas",
                Regex("\\b(ahora mismo|de inmediato|cuenta congelada|cuenta suspendida|deportaci[oó]n|orden judicial)\\b",
                    RegexOption.IGNORE_CASE)),
            Pattern(Signal.Kind.SCAM_PHRASE, 22,
                "Soporte técnico falso",
                Regex("\\b(microsoft|apple|amazon).{0,20}(soporte|seguridad|t[eé]cnico)\\b",
                    RegexOption.IGNORE_CASE)),
            Pattern(Signal.Kind.SCAM_PHRASE, 22,
                "Estafa de lotería / herencia",
                Regex("\\b(ha ganado|sorteo|premio|loter[íi]a|herencia|fondos no reclamados)\\b",
                    RegexOption.IGNORE_CASE)),
        )
    }

    fun classify(utterance: String): Signal? {
        if (utterance.isBlank()) return null
        val text = utterance.lowercase(Locale.ROOT)
        val match = patterns
            .filter { it.regex.containsMatchIn(text) }
            .maxByOrNull { it.weight }
            ?: return null
        return Signal(
            source = Signal.Source.NLP,
            kind = match.kind,
            weight = match.weight,
            message = match.message,
        )
    }
}
