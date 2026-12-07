package io.github.cristianamad0.timeslots;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * A range set aside for someone while they pay, for example the deposit of a booking. While it is
 * active nobody else can book it; when it expires it is free again without anyone deleting it.
 *
 * <p>Create holds with a {@link HoldPolicy}, store them with your bookings, and pass the ones that
 * are still pending to {@link SlotCalendar#availabilityOn(java.time.LocalDate, Collection,
 * Collection, Instant)} and {@link SlotCalendar#check(TimeRange, Instant, Collection, Collection)}.
 * Expired holds can stay in the list: they are ignored.
 *
 * @param range the range set aside
 * @param expiresAt the instant the hold ends; from then on the range is free again
 */
public record Hold(TimeRange range, Instant expiresAt) {

  /**
   * Creates a hold.
   *
   * @param range the range set aside
   * @param expiresAt the instant the hold ends
   */
  public Hold {
    Objects.requireNonNull(range, "range");
    Objects.requireNonNull(expiresAt, "expiresAt");
  }

  /**
   * Tells whether the hold still blocks its range at an instant.
   *
   * @param instant the instant to check
   * @return true before {@link #expiresAt()}
   */
  public boolean isActiveAt(Instant instant) {
    Objects.requireNonNull(instant, "instant");
    return instant.isBefore(expiresAt);
  }

  /**
   * Tells whether a payment made at an instant arrived in time.
   *
   * @param paidAt when the payment was approved
   * @return true if the hold was still active then
   */
  public boolean paidInTime(Instant paidAt) {
    return isActiveAt(paidAt);
  }

  /**
   * Returns how long the hold still lasts, for a countdown.
   *
   * @param instant the current instant
   * @return the time left, or zero if it has expired
   */
  public Duration remainingAt(Instant instant) {
    Objects.requireNonNull(instant, "instant");
    return instant.isBefore(expiresAt) ? Duration.between(instant, expiresAt) : Duration.ZERO;
  }

  /**
   * Returns the ranges of the holds that are active at an instant.
   *
   * @param holds holds, active or not
   * @param instant the instant to check
   * @return the ranges still blocked, in the order given
   */
  public static List<TimeRange> activeRanges(Collection<Hold> holds, Instant instant) {
    Objects.requireNonNull(holds, "holds");
    List<TimeRange> active = new ArrayList<>();
    for (Hold hold : holds) {
      if (hold.isActiveAt(instant)) {
        active.add(hold.range());
      }
    }
    return List.copyOf(active);
  }

  /**
   * Returns the holds that have expired at an instant, for example to mark them as expired in the
   * database and tell their owners.
   *
   * @param holds holds, active or not
   * @param instant the instant to check
   * @return the expired holds, in the order given
   */
  public static List<Hold> expired(Collection<Hold> holds, Instant instant) {
    Objects.requireNonNull(holds, "holds");
    Objects.requireNonNull(instant, "instant");
    List<Hold> expired = new ArrayList<>();
    for (Hold hold : holds) {
      if (!hold.isActiveAt(instant)) {
        expired.add(hold);
      }
    }
    return List.copyOf(expired);
  }
}
