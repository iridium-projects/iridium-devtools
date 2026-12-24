package cc.asylum.iridium.validator;

import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.validator.component.ComponentCaseProvider;
import cc.asylum.iridium.validator.component.DuplicateSlotHandler;
import cc.asylum.iridium.validator.component.MissingSlotHandler;
import cc.asylum.iridium.validator.model.ValidationIssue;
import cc.asylum.iridium.validator.rule.ValidationCase;
import cc.asylum.iridium.validator.rule.ValidationCollector;
import cc.asylum.iridium.validator.rule.ValidationHandler;
import cc.asylum.iridium.validator.scan.ModuleDescriptorInfo;
import cc.asylum.iridium.validator.scan.ValidationContext;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

final class ComponentValidatorTest {

  private final ComponentCaseProvider provider = new ComponentCaseProvider();
  private final List<ValidationHandler> handlers = List.of(
      new MissingSlotHandler(),
      new DuplicateSlotHandler());

  @Test
  void passesWhenEveryRequiredSlotHasExactlyOneProvider() {
    final var ctx = context(
        List.of(
            new ModuleDescriptorInfo("module", "cc.asylum", "iridium-web", null, List.of("web-server"), "web.jar"),
            new ModuleDescriptorInfo("component", "cc.asylum", "my-server", "web-server", List.of(), "server.jar")),
        Set.of());

    final var collector = run(ctx);
    assertTrue(collector.issues().isEmpty(), () -> "Unexpected issues: " + collector.issues());
  }

  @Test
  void reportsMissingAndDuplicateSlotsAndHonorsDisabledSlots() {
    final var ctx = context(
        List.of(
            new ModuleDescriptorInfo("module", "cc.asylum", "iridium-custom", null, List.of("cache", "queue", "disabled-slot"), "mod.jar"),
            new ModuleDescriptorInfo("component", "cc.asylum", "cache-a", "cache", List.of(), "a.jar"),
            new ModuleDescriptorInfo("component", "cc.asylum", "cache-b", "cache", List.of(), "b.jar")),
        Set.of("disabled-slot"));

    final var collector = run(ctx);
    assertTrue(collector.issues().stream().anyMatch(i -> i.code() == ValidationIssue.Code.COMPONENT_MISSING_SLOT && i.location().equals("queue")));
    assertTrue(collector.issues().stream().anyMatch(i -> i.code() == ValidationIssue.Code.COMPONENT_DUPLICATE_SLOT && i.location().equals("cache")));
    assertTrue(collector.issues().stream().noneMatch(i -> i.location().equals("disabled-slot")));
  }

  private ValidationCollector run(final ValidationContext ctx) {
    final ValidationCase validationCase = provider.create(ctx);
    final ValidationCollector collector = new ValidationCollector(validationCase.baseCheckedCount());
    for (final ValidationHandler handler : handlers) {
      if (handler.supports(validationCase)) {
        handler.handle(validationCase, collector);
      }
    }
    return collector;
  }

  private static ValidationContext context(
      final List<ModuleDescriptorInfo> descriptors,
      final Set<String> disabledSlots
  ) {
    final ValidationOptions options = new ValidationOptions(
        List.of(),
        Map.of(),
        Set.of(),
        disabledSlots,
        false,
        true,
        true,
        true,
        true,
        false,
        null);
    return new ValidationContext("test", ComponentValidatorTest.class.getClassLoader(), BeanPool.create(), List.of(), descriptors, options);
  }
}
