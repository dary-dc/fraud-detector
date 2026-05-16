package com.fraud.detector.decision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class MetadataRulesTest {

    private val rules = MetadataRules(deviceRegion = "US")

    private fun ctx(raw: String?, contact: Boolean = false, inLog: Boolean = false) =
        CallContext(
            rawNumber = raw,
            e164Number = raw,
            regionCode = "US",
            isContact = contact,
            isInCallLog = inLog,
            direction = CallDirection.INCOMING,
            startedAt = Instant.now(),
        )

    private fun List<Signal>.kind(k: Signal.Kind) = firstOrNull { it.kind == k }

    @Test fun allowlist_short_circuits_and_drops_other_signals() {
        val out = rules.signals(ctx("+15551234567"), isBlocklisted = false, isAllowlisted = true)
        assertEquals(1, out.size)
        assertEquals(Signal.Kind.ON_ALLOWLIST, out.single().kind)
        assertEquals(-100, out.single().weight)
    }

    @Test fun blocklist_short_circuits() {
        val out = rules.signals(ctx("+15551234567"), isBlocklisted = true, isAllowlisted = false)
        assertEquals(1, out.size)
        assertEquals(Signal.Kind.ON_BLOCKLIST, out.single().kind)
        assertEquals(100, out.single().weight)
    }

    @Test fun allowlist_wins_over_blocklist() {
        val out = rules.signals(ctx("+15551234567"), isBlocklisted = true, isAllowlisted = true)
        assertEquals(Signal.Kind.ON_ALLOWLIST, out.single().kind)
    }

    @Test fun hidden_caller_id_is_treated_as_spoofed() {
        val out = rules.signals(ctx(raw = null), isBlocklisted = false, isAllowlisted = false)
        assertNotNull(out.kind(Signal.Kind.SPOOFED_FORMAT))
    }

    @Test fun blank_caller_id_is_treated_as_spoofed() {
        val out = rules.signals(ctx(raw = "   "), isBlocklisted = false, isAllowlisted = false)
        assertNotNull(out.kind(Signal.Kind.SPOOFED_FORMAT))
    }

    @Test fun unparseable_number_yields_spoofed_signal() {
        val out = rules.signals(ctx("not-a-number"), isBlocklisted = false, isAllowlisted = false)
        assertNotNull(out.kind(Signal.Kind.SPOOFED_FORMAT))
    }

    @Test fun foreign_number_emits_foreign_country_signal() {
        // +44 20 7946 0958 — libphonenumber's documented valid GB test number;
        // device region is US so it should trip the foreign-country rule.
        val out = rules.signals(ctx("+442079460958"), isBlocklisted = false, isAllowlisted = false)
        assertNotNull(out.kind(Signal.Kind.FOREIGN_COUNTRY))
    }

    @Test fun unknown_number_when_not_in_contacts_or_log() {
        val out = rules.signals(
            ctx("+12025550143", contact = false, inLog = false),
            isBlocklisted = false, isAllowlisted = false,
        )
        assertNotNull(out.kind(Signal.Kind.UNKNOWN_NUMBER))
    }

    @Test fun known_contact_does_not_emit_unknown_number() {
        val out = rules.signals(
            ctx("+12025550143", contact = true),
            isBlocklisted = false, isAllowlisted = false,
        )
        assertNull(out.kind(Signal.Kind.UNKNOWN_NUMBER))
    }

    @Test fun short_code_emits_short_code_signal() {
        val out = rules.signals(ctx("12345"), isBlocklisted = false, isAllowlisted = false)
        // Short code path is a precondition before parsing succeeds, so the
        // signal we care about is SHORT_CODE specifically.
        assertNotNull(out.kind(Signal.Kind.SHORT_CODE))
    }

    @Test fun user_reports_scale_with_count() {
        val one = rules.signals(ctx("+12025550143"), false, false, userReports = 1)
        val two = rules.signals(ctx("+12025550143"), false, false, userReports = 2)
        val many = rules.signals(ctx("+12025550143"), false, false, userReports = 7)

        val w1 = one.kind(Signal.Kind.USER_REPORTED)?.weight
        val w2 = two.kind(Signal.Kind.USER_REPORTED)?.weight
        val wn = many.kind(Signal.Kind.USER_REPORTED)?.weight

        assertNotNull(w1); assertNotNull(w2); assertNotNull(wn)
        assertTrue("weights should monotonically grow", w1!! < w2!! && w2 < wn!!)
    }

    @Test fun zero_user_reports_emits_no_signal() {
        val out = rules.signals(ctx("+12025550143"), false, false, userReports = 0)
        assertNull(out.kind(Signal.Kind.USER_REPORTED))
    }
}
