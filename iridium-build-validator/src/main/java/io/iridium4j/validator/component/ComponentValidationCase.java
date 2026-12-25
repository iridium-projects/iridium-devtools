package io.iridium4j.validator.component;

import io.iridium4j.validator.model.ValidationCategory;
import io.iridium4j.validator.rule.ValidationCase;
import io.iridium4j.validator.scan.ModuleDescriptorInfo;

import java.util.List;
import java.util.Map;

/**
 * Validation case describing required slots and discovered component providers
 * from {@code META-INF/iridium/*.properties} descriptors.
 *
 * @param requiredReasons map of required slot name to reason
 * @param providersBySlot map of slot name to matching component descriptors
 */
public record ComponentValidationCase(
  Map<String, String> requiredReasons,
  Map<String, List<ModuleDescriptorInfo>> providersBySlot
) implements ValidationCase {

  /**
   * Normalizes map fields to immutable copies.
   */
  public ComponentValidationCase {
    requiredReasons = requiredReasons == null ? Map.of() : Map.copyOf(requiredReasons);
    providersBySlot = providersBySlot == null ? Map.of() : Map.copyOf(providersBySlot);
  }

  @Override
  public ValidationCategory category() {
    return ValidationCategory.COMPONENT;
  }

  @Override
  public int baseCheckedCount() {
    return requiredReasons.size();
  }
}
