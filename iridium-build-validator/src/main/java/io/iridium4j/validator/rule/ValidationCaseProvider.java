package io.iridium4j.validator.rule;

import io.iridium4j.validator.ValidationOptions;
import io.iridium4j.validator.scan.ValidationContext;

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
