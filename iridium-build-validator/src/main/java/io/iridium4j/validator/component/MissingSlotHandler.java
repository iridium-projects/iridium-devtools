package io.iridium4j.validator.component;

import io.iridium4j.core.component.Component;
import io.iridium4j.validator.model.Severity;
import io.iridium4j.validator.model.ValidationCategory;
import io.iridium4j.validator.model.ValidationIssue;
import io.iridium4j.validator.rule.TypedValidationHandler;
import io.iridium4j.validator.rule.ValidationCollector;
import io.iridium4j.validator.scan.ModuleDescriptorInfo;

import java.util.List;
import java.util.Map;

/**
 * Reports required component slots that have no provider on the classpath.
 */
@Component
public final class MissingSlotHandler implements TypedValidationHandler<ComponentValidationCase> {

  @Override
  public Class<ComponentValidationCase> caseType() {
    return ComponentValidationCase.class;
  }

  @Override
  public void validate(final ComponentValidationCase validationCase, final ValidationCollector collector) {
    for (final Map.Entry<String, String> entry : validationCase.requiredReasons().entrySet()) {
      final String slot = entry.getKey();
      final List<ModuleDescriptorInfo> providers = validationCase.providersBySlot().getOrDefault(slot, List.of());
      if (!providers.isEmpty()) {
        continue;
      }
      final var message = String.format("No component on classpath provides required slot '%s' (%s)", slot, entry.getValue());
      final var hint = String.format("Add a component declaring provides=%s or disable the slot explicitly.", slot);

      collector.add(new ValidationIssue(
        Severity.ERROR,
        ValidationCategory.COMPONENT,
        ValidationIssue.Code.COMPONENT_MISSING_SLOT,
        message,
        slot,
        hint
      ));
    }
  }
}
