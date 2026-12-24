package cc.asylum.iridium.validator.rule;

/**
 * Convenience base interface for {@link ValidationHandler} implementations
 * bound to a specific {@link ValidationCase} subtype.
 *
 * @param <C> concrete validation case type
 */
public interface TypedValidationHandler<C extends ValidationCase> extends ValidationHandler {

  /**
   * Concrete case class handled by this rule.
   *
   * @return supported case type
   */
  Class<C> caseType();

  /**
   * Evaluates the typed validation case and records findings into {@code collector}.
   *
   * @param validationCase typed validation case
   * @param collector      issue and count accumulator
   */
  void validate(final C validationCase, final ValidationCollector collector);

  @Override
  default boolean supports(final ValidationCase validationCase) {
    return this.caseType().isInstance(validationCase);
  }

  @Override
  default void handle(final ValidationCase validationCase, final ValidationCollector collector) {
    final var caseType = this.caseType().cast(validationCase);
    this.validate(caseType, collector);
  }
}
