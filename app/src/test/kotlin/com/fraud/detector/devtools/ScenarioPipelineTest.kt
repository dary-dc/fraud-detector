package com.fraud.detector.devtools

import com.fraud.detector.decision.DecisionEngine
import com.fraud.detector.decision.MetadataRules
import com.fraud.detector.nlp.ScamPatternClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Replays every entry in [SCENARIOS] through the full pure-domain pipeline
 * and asserts the verdict band matches expectation. Acts as a regression
 * net: tweak a single weight and the diff shows up here as a specific
 * scenario flipping bands.
 *
 * If a fixture goes red, either (a) fix the pipeline, or (b) intentionally
 * update the scenario's `expectedBand` and document why in the catalog.
 */
class ScenarioPipelineTest {

    private val metadataRules = MetadataRules(deviceRegion = "US")
    private val classifier = ScamPatternClassifier()
    private val engine = DecisionEngine()

    @Test fun catalog_has_unique_names() {
        val names = SCENARIOS.map { it.name }
        assertEquals(
            "Scenario names must be unique",
            names.size,
            names.toSet().size,
        )
    }

    @Test fun all_scenarios_land_in_expected_band() {
        val failures = SCENARIOS
            .map { it.run(metadataRules, classifier, engine) }
            .filterNot { it.matchedExpected }

        if (failures.isNotEmpty()) {
            val report = failures.joinToString("\n") { r ->
                "  - ${r.scenario.name}: expected ${r.scenario.expectedBand}, " +
                    "got ${r.verdict.band} (score=${r.verdict.score}). " +
                    "Signals: ${r.verdict.signals.joinToString { "${it.kind}=${it.weight}" }}"
            }
            error("${failures.size} scenario(s) drifted:\n$report")
        }
        assertTrue("checked ${SCENARIOS.size} scenarios", SCENARIOS.isNotEmpty())
    }
}
