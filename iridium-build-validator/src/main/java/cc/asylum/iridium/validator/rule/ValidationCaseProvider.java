package cc.asylum.iridium.validator.rule;

import cc.asylum.iridium.validator.ValidationOptions;
import cc.asylum.iridium.validator.scan.ValidationContext;

/**
 * Builds a {@link ValidationCase} for a validation domain when enabled.
 */
public interface ValidationCaseProvider {

  /**
   * Returns whether this provider should run for {@code options}.
   *
   * @param options active validation options
   * @return {@code true} when enabled
   */
  boolean isEnabled(final ValidationOptions options);

  /**
   * Constructs the domain's {@link ValidationCase} from {@code context}.
   *
   * @param context scanned application context
   * @return validation case snapshot
   */
  ValidationCase create(final ValidationContext context);
}
