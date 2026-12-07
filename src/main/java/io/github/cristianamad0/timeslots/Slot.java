package io.github.cristianamad0.timeslots;

import java.util.Objects;

/**
 * One slot of a day together with its status.
 *
 * @param range when the slot starts and ends
 * @param status whether it can be booked
 */
public record Slot(TimeRange range, Status status) {

  /**
   * Creates a slot.
   *
   * @param range when the slot starts and ends
   * @param status whether it can be booked
   */
  public Slot {
    Objects.requireNonNull(range, "range");
    Objects.requireNonNull(status, "status");
  }

  /**
   * Tells whether the slot can be booked.
   *
   * @return true if the status is {@link Status#AVAILABLE}
   */
  public boolean isAvailable() {
    return status == Status.AVAILABLE;
  }

  /** The status of a slot. */
  public enum Status {

    /** Free and in the future. */
    AVAILABLE,

    /** Overlaps a range that is already taken. */
    BOOKED,

    /** Free, but it has already started. */
    PAST,

    /**
     * Set aside by an active {@link Hold} while someone pays. Only returned by the availability
     * methods that take holds.
     */
    HELD
  }
}
