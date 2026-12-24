package cc.asylum.iridium.validator.component;

import cc.asylum.iridium.validator.model.ValidationCategory;
import cc.asylum.iridium.validator.rule.ValidationCase;
import cc.asylum.iridium.validator.scan.ModuleDescriptorInfo;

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
