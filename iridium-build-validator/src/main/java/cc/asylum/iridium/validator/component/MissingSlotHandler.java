package cc.asylum.iridium.validator.component;

import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.validator.model.Severity;
import cc.asylum.iridium.validator.model.ValidationCategory;
import cc.asylum.iridium.validator.model.ValidationIssue;
import cc.asylum.iridium.validator.rule.TypedValidationHandler;
import cc.asylum.iridium.validator.rule.ValidationCollector;
import cc.asylum.iridium.validator.scan.ModuleDescriptorInfo;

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
