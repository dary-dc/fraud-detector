package com.fraud.detector.devtools

import com.fraud.detector.decision.CallContext
import com.fraud.detector.decision.CallDirection
import com.fraud.detector.decision.DecisionEngine
import com.fraud.detector.decision.MetadataRules
import com.fraud.detector.decision.RiskBand
import com.fraud.detector.decision.Verdict
import com.fraud.detector.nlp.ScamPatternClassifier
import java.time.Instant

/**
 * Reproducible fraud scenarios used by both the in-app Simulator screen and
 * the JUnit pipeline harness. Each entry bundles the inputs (caller metadata
 * + transcript chunks) with the [RiskBand] the decision pipeline is expected
 * to land in, so regressions in feature combinations show up as concrete
 * test failures rather than vibes.
 *
 * To add a scenario: append to [SCENARIOS]. Names must be unique.
 */
data class Scenario(
    val name: String,
    val description: String,
    val rawNumber: String?,
    val regionCode: String = "US",
    val isContact: Boolean = false,
    val isInCallLog: Boolean = false,
    val isBlocklisted: Boolean = false,
    val isAllowlisted: Boolean = false,
    val userReports: Int = 0,
    val transcriptChunks: List<String> = emptyList(),
    val expectedBand: RiskBand,
)

data class ScenarioResult(
    val scenario: Scenario,
    val verdict: Verdict,
    val matchedExpected: Boolean,
)

/**
 * Drive the full pure-domain pipeline for a scenario:
 *   metadata rules + scam-phrase classifier (per chunk) + decision engine.
 *
 * Pure function — no I/O, no Android calls, safe for JVM unit tests and for
 * the Simulator screen to call from the UI thread.
 */
fun Scenario.run(
    metadataRules: MetadataRules,
    classifier: ScamPatternClassifier,
    engine: DecisionEngine,
): ScenarioResult {
    val ctx = CallContext(
        rawNumber = rawNumber,
        e164Number = rawNumber,
        regionCode = regionCode,
        isContact = isContact,
        isInCallLog = isInCallLog,
        direction = CallDirection.INCOMING,
        startedAt = Instant.now(),
    )
    val metaSignals = metadataRules.signals(
        ctx = ctx,
        isBlocklisted = isBlocklisted,
        isAllowlisted = isAllowlisted,
        userReports = userReports,
    )
    val nlpSignals = transcriptChunks.mapNotNull { classifier.classify(it) }
    val verdict = engine.decide(ctx, metaSignals + nlpSignals)
    return ScenarioResult(
        scenario = this,
        verdict = verdict,
        matchedExpected = verdict.band == expectedBand,
    )
}

// Curated catalog. Bands were computed by hand against the current weight
// table in MetadataRules + ScamPatternClassifier + DecisionEngine. If the
// pipeline weights change, expect ScenarioPipelineTest to flag the drift.
val SCENARIOS: List<Scenario> = listOf(
    Scenario(
        name = "Known contact (mom)",
        description = "US number, in contacts, no scam phrases — should pass through clean.",
        rawNumber = "+14155551234",
        isContact = true,
        isInCallLog = true,
        expectedBand = RiskBand.SAFE,
    ),
    Scenario(
        name = "Allowlisted number",
        description = "Allowlist short-circuits everything else.",
        rawNumber = "+14155559876",
        isAllowlisted = true,
        transcriptChunks = listOf("This is the IRS, send gift cards now"),
        expectedBand = RiskBand.SAFE,
    ),
    Scenario(
        name = "Blocklisted number",
        description = "Blocklist short-circuits to BLOCKED.",
        rawNumber = "+12025550199",
        isBlocklisted = true,
        expectedBand = RiskBand.BLOCKED,
    ),
    Scenario(
        name = "Hidden caller + 2 prior reports",
        description = "No caller ID and the user has reported the (raw) calls twice.",
        rawNumber = null,
        userReports = 2,
        expectedBand = RiskBand.ELEVATED,
    ),
    Scenario(
        name = "IRS warrant + payment + urgency (EN)",
        description = "Classic US tax-impersonation script. Multi-chunk cascade.",
        rawNumber = "+12025550100",
        transcriptChunks = listOf(
            "Sir, this is the IRS calling.",
            "There is a warrant for your arrest.",
            "Pay immediately with Google Play gift cards or face deportation.",
        ),
        expectedBand = RiskBand.BLOCKED,
    ),
    Scenario(
        name = "Lottery + wire transfer (EN)",
        description = "Prize scam — soft opener then payment ask.",
        rawNumber = "+12025550111",
        transcriptChunks = listOf(
            "Congratulations, you have won the lottery.",
            "Please send a wire transfer to claim your prize.",
            "Act now or you forfeit.",
        ),
        expectedBand = RiskBand.HIGH,
    ),
    Scenario(
        name = "Tech support (Microsoft technician)",
        description = "Fake support agent asking for credentials.",
        rawNumber = "+12025550122",
        transcriptChunks = listOf(
            "Hello, I'm calling from Microsoft technician support.",
            "Your account has been suspended.",
            "Please share your CVV to verify identity.",
        ),
        expectedBand = RiskBand.HIGH,
    ),
    Scenario(
        name = "Foreign caller + HMRC + crypto",
        description = "GB caller from a US device, impersonates UK tax, asks for bitcoin.",
        rawNumber = "+442079460958",
        transcriptChunks = listOf(
            "I am calling from HMRC about your tax.",
            "Please pay via bitcoin within the hour.",
        ),
        expectedBand = RiskBand.BLOCKED,
    ),
    Scenario(
        name = "SAT impersonation (ES)",
        description = "Spanish-language tax impersonation with urgency. The raw " +
            "number doesn't parse as a valid MX number — that itself is a " +
            "spoof signal, which combined with the impersonation script " +
            "pushes the verdict to BLOCKED.",
        rawNumber = "+5215555550100",
        transcriptChunks = listOf(
            "Soy del SAT, hay una orden de arresto a su nombre.",
            "Su cuenta será suspendida ahora mismo si no paga.",
        ),
        expectedBand = RiskBand.BLOCKED,
    ),
    Scenario(
        name = "Repeat offender (4 reports), no transcript",
        description = "Pure metadata: unknown US number you reported 4 times already.",
        rawNumber = "+12025550143",
        userReports = 4,
        expectedBand = RiskBand.ELEVATED,
    ),
)
