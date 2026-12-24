package cc.asylum.iridium.validator.model;

import cc.asylum.iridium.serialization.Serializable;

/**
 * Aggregate metrics for a build-time validation run.
 *
 * @param errorCount total {@link Severity#ERROR} findings
 * @param warningCount total {@link Severity#WARNING} findings
 * @param checkedConfigKeys number of configuration keys checked
 * @param checkedSlots number of component slots checked
 * @param checkedBeans number of beans checked
 * @param passed {@code true} when {@code errorCount == 0}
 */
@Serializable(Serializable.Format.JSON)
public record ValidationSummary(
    int errorCount,
    int warningCount,
    int checkedConfigKeys,
    int checkedSlots,
    int checkedBeans,
    boolean passed
) {
}
