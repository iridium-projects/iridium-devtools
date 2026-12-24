package cc.asylum.iridium.validator.rule;

import cc.asylum.iridium.validator.model.ValidationCategory;

/**
 * Typed snapshot produced by a {@link ValidationCaseProvider} and evaluated by
 * matching {@link ValidationHandler} beans.
 */
public interface ValidationCase {

  /**
   * Validation category this case belongs to.
   *
   * @return the category
   */
  ValidationCategory category();

  /**
   * Initial checked-item count derived directly from the case snapshot.
   *
   * @return base count (defaults to {@code 0})
   */
  default int baseCheckedCount() {
    return 0;
  }
}
