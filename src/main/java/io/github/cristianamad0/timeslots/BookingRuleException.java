package io.github.cristianamad0.timeslots;

import java.util.Objects;

/** Thrown by {@link SlotCalendar#validate} when a requested booking breaks a rule. */
public class BookingRuleException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /** The rule that was broken. */
  private final Violation violation;

  /**
   * Creates the exception.
   *
   * @param violation the rule that was broken
   * @param message a description of the problem
   */
  public BookingRuleException(Violation violation, String message) {
    super(message);
    this.violation = Objects.requireNonNull(violation, "violation");
  }

  /**
   * Returns the rule that was broken, so callers can show their own message.
   *
   * @return the violation
   */
  public Violation violation() {
    return violation;
  }
}
