package io.iridium4j.validator.component;

import io.iridium4j.core.component.Component;
import io.iridium4j.validator.model.Severity;
import io.iridium4j.validator.model.ValidationCategory;
import io.iridium4j.validator.model.ValidationIssue;
import io.iridium4j.validator.rule.TypedValidationHandler;
import io.iridium4j.validator.rule.ValidationCollector;
import io.iridium4j.validator.scan.ModuleDescriptorInfo;

import java.util.List;

/**
 * Reports required component slots provided by more than one component.
 */
@Component
public final class DuplicateSlotHandler implements TypedValidationHandler<ComponentValidationCase> {

  @Override
  public Class<ComponentValidationCase> caseType() {
    return ComponentValidationCase.class;
  }

  @Override
  public void validate(final ComponentValidationCase validationCase, final ValidationCollector collector) {
    for (final String slot : validationCase.requiredReasons().keySet()) {
      final List<ModuleDescriptorInfo> providers = validationCase.providersBySlot().getOrDefault(slot, List.of());
      if (providers.size() <= 1) {
        continue;
      }
      final List<String> names = providers.stream().map(ModuleDescriptorInfo::coordinates).toList();
      final var message = String.format("Multiple components provide slot '%s': %s", slot, String.join(", ", names));
      final var hint = String.format("Keep only one component implementation for slot '%s'.", slot);

      collector.add(new ValidationIssue(
        Severity.ERROR,
        ValidationCategory.COMPONENT,
        ValidationIssue.Code.COMPONENT_DUPLICATE_SLOT,
        message,
        slot,
        hint
      ));
    }
  }
}
