package cc.asylum.iridium.validator.component;

import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.validator.ValidationOptions;
import cc.asylum.iridium.validator.rule.ValidationCase;
import cc.asylum.iridium.validator.rule.ValidationCaseProvider;
import cc.asylum.iridium.validator.scan.ModuleDescriptorInfo;
import cc.asylum.iridium.validator.scan.ValidationContext;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Builds a {@link ComponentValidationCase} purely from discovered
 * {@code META-INF/iridium/*.properties} descriptors.
 */
@Component
public final class ComponentCaseProvider implements ValidationCaseProvider {

  private static final String COMPONENT = "component";

  @Override
  public boolean isEnabled(final ValidationOptions options) {
    return options.checkComponents();
  }

  @Override
  public ValidationCase create(final ValidationContext context) {
    final Set<String> disabled = context.options().disabledSlots();
    final Map<String, String> requiredReasons = new LinkedHashMap<>();
    final Map<String, List<ModuleDescriptorInfo>> providersBySlot = new LinkedHashMap<>();

    for (final ModuleDescriptorInfo descriptor : context.descriptors()) {
      this.recordRequirements(descriptor, disabled, requiredReasons);
      this.recordProvider(descriptor, providersBySlot);
    }

    return new ComponentValidationCase(requiredReasons, providersBySlot);
  }

  private void recordRequirements(
    final ModuleDescriptorInfo descriptor,
    final Set<String> disabled,
    final Map<String, String> requiredReasons
  ) {
    for (final String slot : descriptor.requires()) {
      if (disabled.contains(slot)) {
        continue;
      }
      requiredReasons.putIfAbsent(slot, String.format("required by %s", descriptor.coordinates()));
    }
  }

  private void recordProvider(
    final ModuleDescriptorInfo descriptor,
    final Map<String, List<ModuleDescriptorInfo>> providersBySlot
  ) {
    if (!COMPONENT.equals(descriptor.kind()) || descriptor.provides() == null) {
      return;
    }
    providersBySlot
      .computeIfAbsent(descriptor.provides(), ignored -> new ArrayList<>())
      .add(descriptor);
  }
}
