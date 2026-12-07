package io.github.cristianamad0.timeslots;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Decides how long a hold lasts: a payment window from the moment it is placed, cut short so the
 * range is released some time before it starts.
 *
 * <pre>{@code
 * HoldPolicy policy = HoldPolicy.of(Duration.ofMinutes(15))   // 15 minutes to pay
 *     .releasedBeforeStart(Duration.ofMinutes(30));            // free again 30 min before the start
 * Optional<Hold> hold = policy.place(request, Instant.now());
 * // empty: the start is too close to hold it; ask for the full payment instead
 * }</pre>
 */
public final class HoldPolicy {

  private final Duration paymentWindow;
  private final Duration releaseBeforeStart;

  private HoldPolicy(Duration paymentWindow, Duration releaseBeforeStart) {
    this.paymentWindow = paymentWindow;
    this.releaseBeforeStart = releaseBeforeStart;
  }

  /**
   * Creates a policy whose holds last a payment window, and never past the start of the range.
   *
   * @param paymentWindow how long the customer has to pay; positive
   * @return the policy
   */
  public static HoldPolicy of(Duration paymentWindow) {
    Objects.requireNonNull(paymentWindow, "paymentWindow");
    if (paymentWindow.isNegative() || paymentWindow.isZero()) {
      throw new IllegalArgumentException("paymentWindow must be positive: " + paymentWindow);
    }
    return new HoldPolicy(paymentWindow, Duration.ZERO);
  }

  /**
   * Returns a copy whose holds end at least this long before the range starts, so a slot that was
   * not paid can still be offered to someone else.
   *
   * @param margin time before the start; zero or positive
   * @return a new policy
   */
  public HoldPolicy releasedBeforeStart(Duration margin) {
    Objects.requireNonNull(margin, "margin");
    if (margin.isNegative()) {
      throw new IllegalArgumentException("margin must not be negative: " + margin);
    }
    return new HoldPolicy(paymentWindow, margin);
  }

  /**
   * Returns the payment window.
   *
   * @return the time to pay
   */
  public Duration paymentWindow() {
    return paymentWindow;
  }

  /**
   * Returns how long before the start holds are released.
   *
   * @return the margin, zero by default
   */
  public Duration releaseBeforeStart() {
    return releaseBeforeStart;
  }

  /**
   * Works out when a hold placed now would end: the earlier of now + payment window and the start
   * of the range minus the release margin.
   *
   * @param range the range to hold
   * @param now when the hold is placed
   * @return the expiry
   */
  public Instant expiresAt(TimeRange range, Instant now) {
    Objects.requireNonNull(range, "range");
    Objects.requireNonNull(now, "now");
    Instant byWindow = now.plus(paymentWindow);
    Instant byStart = range.start().minus(releaseBeforeStart);
    return byWindow.isBefore(byStart) ? byWindow : byStart;
  }

  /**
   * Places a hold on a range. Check the range with {@link SlotCalendar#check(TimeRange, Instant,
   * java.util.Collection, java.util.Collection)} first.
   *
   * @param range the range to hold
   * @param now when the hold is placed
   * @return the hold, or empty if it would already have ended (the start is too close)
   */
  public Optional<Hold> place(TimeRange range, Instant now) {
    Instant expiry = expiresAt(range, now);
    return expiry.isAfter(now) ? Optional.of(new Hold(range, expiry)) : Optional.empty();
  }
}
