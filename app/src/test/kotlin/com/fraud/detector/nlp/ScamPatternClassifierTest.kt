package com.fraud.detector.nlp

import com.fraud.detector.decision.Signal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ScamPatternClassifierTest {

    private val classifier = ScamPatternClassifier()

    @Test fun blank_returns_null() {
        assertNull(classifier.classify(""))
        assertNull(classifier.classify("   "))
    }

    @Test fun benign_speech_does_not_trigger() {
        assertNull(classifier.classify("hi mom how are you doing today"))
    }

    @Test fun irs_phrase_flags_impersonation() {
        val s = classifier.classify("hello this is the IRS calling about your taxes")
        assertNotNull(s)
        assertEquals(Signal.Kind.IMPERSONATION_PATTERN, s!!.kind)
    }

    @Test fun warrant_phrase_flags_impersonation() {
        val s = classifier.classify("there is a warrant for your arrest")
        assertNotNull(s)
        assertEquals(Signal.Kind.IMPERSONATION_PATTERN, s!!.kind)
    }

    @Test fun gift_card_phrase_flags_payment_request() {
        val s = classifier.classify("please pay with a Google Play card today")
        assertNotNull(s)
        assertEquals(Signal.Kind.PAYMENT_REQUEST, s!!.kind)
    }

    @Test fun urgency_phrase_flags_urgency() {
        val s = classifier.classify("you must act now or your account will be suspended")
        assertNotNull(s)
        // "suspended" hits URGENCY; "act now" also hits URGENCY. Both are
        // urgency-kind, so we just assert kind not weight.
        assertEquals(Signal.Kind.URGENCY_LANGUAGE, s!!.kind)
    }

    @Test fun tech_support_scam_phrase_flags_scam() {
        val s = classifier.classify("I am calling from Microsoft technical support")
        assertNotNull(s)
        assertEquals(Signal.Kind.SCAM_PHRASE, s!!.kind)
    }

    @Test fun lottery_phrase_flags_scam() {
        val s = classifier.classify("congratulations, you have won a prize in our lottery")
        assertNotNull(s)
        assertEquals(Signal.Kind.SCAM_PHRASE, s!!.kind)
    }

    @Test fun multiple_matches_returns_highest_weight() {
        // "warrant for your arrest" is IMPERSONATION (35) vs "act now" URGENCY (18).
        val s = classifier.classify("act now, there is a warrant for your arrest")
        assertEquals(Signal.Kind.IMPERSONATION_PATTERN, s!!.kind)
        assertEquals(35, s.weight)
    }

    // --- Spanish ---

    @Test fun spanish_sat_phrase_flags_impersonation() {
        val s = classifier.classify("hola, le hablamos del SAT por un asunto urgente")
        assertNotNull(s)
        assertEquals(Signal.Kind.IMPERSONATION_PATTERN, s!!.kind)
    }

    @Test fun spanish_orden_de_arresto_flags_impersonation() {
        val s = classifier.classify("hay una orden de arresto a su nombre")
        assertNotNull(s)
        assertEquals(Signal.Kind.IMPERSONATION_PATTERN, s!!.kind)
    }

    @Test fun spanish_tarjeta_de_regalo_flags_payment() {
        val s = classifier.classify("necesita pagar con una tarjeta de regalo")
        assertNotNull(s)
        assertEquals(Signal.Kind.PAYMENT_REQUEST, s!!.kind)
    }

    @Test fun spanish_loteria_flags_scam() {
        val s = classifier.classify("ha ganado un premio en nuestra loteria")
        assertNotNull(s)
        assertEquals(Signal.Kind.SCAM_PHRASE, s!!.kind)
    }
}
