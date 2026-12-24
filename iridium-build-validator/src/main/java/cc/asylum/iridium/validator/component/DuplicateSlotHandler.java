package cc.asylum.iridium.validator.component;

import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.validator.model.Severity;
import cc.asylum.iridium.validator.model.ValidationCategory;
import cc.asylum.iridium.validator.model.ValidationIssue;
import cc.asylum.iridium.validator.rule.TypedValidationHandler;
import cc.asylum.iridium.validator.rule.ValidationCollector;
import cc.asylum.iridium.validator.scan.ModuleDescriptorInfo;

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
