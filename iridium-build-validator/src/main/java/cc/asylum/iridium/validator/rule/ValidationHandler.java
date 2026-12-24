package cc.asylum.iridium.validator.rule;

/**
 * Single-responsibility validation rule discovered via Iridium DI
 * ({@code List<ValidationHandler>}).
 */
public interface ValidationHandler {

  /**
   * Returns whether this handler evaluates {@code validationCase}.
   *
   * @param validationCase candidate case
   * @return {@code true} when supported
   */
  boolean supports(final ValidationCase validationCase);

  /**
   * Evaluates {@code validationCase} and records findings into {@code collector}.
   *
   * @param validationCase case to validate
   * @param collector issue and count accumulator
   */
  void handle(final ValidationCase validationCase, final ValidationCollector collector);
}
