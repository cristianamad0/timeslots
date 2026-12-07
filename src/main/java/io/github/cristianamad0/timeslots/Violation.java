package io.github.cristianamad0.timeslots;

/** The reasons a requested booking can be rejected by a {@link SlotCalendar}. */
public enum Violation {

  /** The booking does not start on a slot boundary (for example 10:15 with 30-minute slots). */
  NOT_ALIGNED,

  /** The length of the booking is not a whole number of slots. */
  INVALID_LENGTH,

  /** The booking is shorter than the minimum number of slots. */
  TOO_SHORT,

  /** The booking is longer than the maximum number of slots. */
  TOO_LONG,

  /** The booking starts now or in the past. */
  ALREADY_STARTED,

  /** The booking starts sooner than the minimum notice allows. */
  TOO_SOON,

  /** The booking starts further ahead than the booking horizon allows. */
  TOO_FAR_AHEAD,

  /** The booking is not completely inside one opening window. */
  OUTSIDE_OPENING_HOURS,

  /** The booking overlaps a range that is already taken. */
  CONFLICT,

  /**
   * The booking overlaps a range someone else is holding while they pay. It may be free again when
   * the {@link Hold} expires. Only returned by the checks that take holds.
   */
  ON_HOLD
}
