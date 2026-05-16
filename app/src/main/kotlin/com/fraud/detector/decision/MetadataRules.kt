package com.fraud.detector.decision

import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil

/**
 * Pure rule set that converts a [CallContext] (+ block/allowlist membership)
 * into metadata-only [Signal]s. Network reputation is handled separately.
 */
class MetadataRules(
    private val deviceRegion: String,
    private val phoneUtil: PhoneNumberUtil = PhoneNumberUtil.getInstance(),
) {
    fun signals(
        ctx: CallContext,
        isBlocklisted: Boolean,
        isAllowlisted: Boolean,
        userReports: Int = 0,
    ): List<Signal> {
        val out = mutableListOf<Signal>()

        if (isAllowlisted) {
            out += Signal(Signal.Source.METADATA, Signal.Kind.ON_ALLOWLIST, weight = -100,
                message = "On allowlist")
            return out
        }
        if (isBlocklisted) {
            out += Signal(Signal.Source.METADATA, Signal.Kind.ON_BLOCKLIST, weight = 100,
                message = "On blocklist")
            return out
        }

        // Soft signal: the user previously reported this number. Scales with
        // the number of reports (capped) so a single tap doesn't outweigh real
        // metadata, but a repeat offender drives the score toward HIGH on its
        // own. Eventually a federated reputation provider should replace this
        // with cross-user counts; until then it acts as a personal soft block.
        if (userReports > 0) {
            val weight = when {
                userReports >= 3 -> 40
                userReports == 2 -> 25
                else -> 15
            }
            out += Signal(Signal.Source.USER, Signal.Kind.USER_REPORTED, weight = weight,
                message = "You reported this number $userReports time(s)")
        }

        val raw = ctx.rawNumber
        if (raw.isNullOrBlank()) {
            out += Signal(Signal.Source.METADATA, Signal.Kind.SPOOFED_FORMAT, weight = 30,
                message = "Hidden / unknown caller ID")
            return out
        }

        val parsed = try {
            phoneUtil.parse(raw, deviceRegion)
        } catch (_: NumberParseException) {
            out += Signal(Signal.Source.METADATA, Signal.Kind.SPOOFED_FORMAT, weight = 35,
                message = "Malformed phone number")
            return out
        }

        if (!phoneUtil.isValidNumber(parsed)) {
            out += Signal(Signal.Source.METADATA, Signal.Kind.SPOOFED_FORMAT, weight = 30,
                message = "Number fails validation")
        }

        val type = phoneUtil.getNumberType(parsed)
        if (type == PhoneNumberUtil.PhoneNumberType.VOIP) {
            out += Signal(Signal.Source.METADATA, Signal.Kind.VOIP_NUMBER, weight = 12,
                message = "VoIP number (commonly spoofed)")
        }
        if (type == PhoneNumberUtil.PhoneNumberType.PREMIUM_RATE) {
            out += Signal(Signal.Source.METADATA, Signal.Kind.SPOOFED_FORMAT, weight = 25,
                message = "Premium-rate number")
        }
        if (raw.length in 3..5 && raw.all { it.isDigit() }) {
            out += Signal(Signal.Source.METADATA, Signal.Kind.SHORT_CODE, weight = 8,
                message = "Short code")
        }

        val callerRegion = phoneUtil.getRegionCodeForNumber(parsed)
        if (callerRegion != null && callerRegion != deviceRegion) {
            out += Signal(Signal.Source.METADATA, Signal.Kind.FOREIGN_COUNTRY, weight = 10,
                message = "Foreign number ($callerRegion)")
        }

        if (!ctx.isContact && !ctx.isInCallLog) {
            out += Signal(Signal.Source.METADATA, Signal.Kind.UNKNOWN_NUMBER, weight = 8,
                message = "Number not in contacts or call log")
        }

        return out
    }
}
