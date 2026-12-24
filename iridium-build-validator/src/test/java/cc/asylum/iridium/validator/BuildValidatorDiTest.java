package cc.asylum.iridium.validator;

import cc.asylum.iridium.core.bean.BeanPool;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

final class BuildValidatorDiTest {

  @Test
  void beanPoolWiresBuildValidatorWithAllProvidersAndHandlers() {
    BeanPool.initialize();
    final BuildValidator validator = BeanPool.instance().get(BuildValidator.class);
    assertNotNull(validator);
    assertEquals(3, validator.caseProviders().size());
    assertEquals(9, validator.handlers().size());
  }
}
