package cc.asylum.iridium.validator.rule;

import cc.asylum.iridium.validator.model.ValidationIssue;

import java.util.ArrayList;
import java.util.List;

/**
 * Mutable accumulator passed to {@link ValidationHandler} implementations while
 * evaluating a single {@link ValidationCase}.
 */
public final class ValidationCollector {

  private final List<ValidationIssue> issues = new ArrayList<>();
  private int checkedCount;

  /**
   * Creates a collector initialized with {@code initialCheckedCount}.
   *
   * @param initialCheckedCount base checked count from the validation case
   */
  public ValidationCollector(final int initialCheckedCount) {
    this.checkedCount = initialCheckedCount;
  }

  /**
   * Creates a collector starting at zero checked items.
   */
  public ValidationCollector() {
    this(0);
  }

  /**
   * Records a validation issue.
   *
   * @param issue the issue to append
   */
  public void add(final ValidationIssue issue) {
    issues.add(issue);
  }

  /**
   * Increments the checked-item count by one.
   */
  public void incrementChecked() {
    checkedCount++;
  }

  /**
   * Returns all recorded issues in order.
   *
   * @return immutable list of issues
   */
  public List<ValidationIssue> issues() {
    return List.copyOf(issues);
  }

  /**
   * Returns the total checked-item count.
   *
   * @return checked count
   */
  public int checkedCount() {
    return checkedCount;
  }
}
