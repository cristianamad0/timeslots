package io.github.cristianamad0.timeslots;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * A half-open interval of time {@code [start, end)}.
 *
 * <p>Half-open means that a range that ends at 16:00 does not overlap a range that starts at 16:00,
 * so back-to-back bookings are allowed.
 *
 * @param start first instant inside the range
 * @param end first instant after the range; must be after {@code start}
 */
public record TimeRange(Instant start, Instant end) implements Comparable<TimeRange> {

  /**
   * Creates a range and checks that it is not empty.
   *
   * @param start first instant inside the range
   * @param end first instant after the range
   * @throws NullPointerException if an argument is null
   * @throws IllegalArgumentException if {@code end} is not after {@code start}
   */
  public TimeRange {
    Objects.requireNonNull(start, "start");
    Objects.requireNonNull(end, "end");
    if (!end.isAfter(start)) {
      throw new IllegalArgumentException("end must be after start: " + start + " / " + end);
    }
  }

  /**
   * Creates a range from a start instant and a length.
   *
   * @param start first instant inside the range
   * @param length length of the range; must be positive
   * @return the range {@code [start, start + length)}
   */
  public static TimeRange of(Instant start, Duration length) {
    Objects.requireNonNull(length, "length");
    return new TimeRange(start, start.plus(length));
  }

  /**
   * Returns the length of the range.
   *
   * @return {@code end - start}
   */
  public Duration duration() {
    return Duration.between(start, end);
  }

  /**
   * Tells whether this range and another one share at least one instant.
   *
   * @param other the other range
   * @return true if they overlap; touching ranges ({@code a.end == b.start}) do not overlap
   */
  public boolean overlaps(TimeRange other) {
    return start.isBefore(other.end) && other.start.isBefore(end);
  }

  /**
   * Tells whether an instant falls inside this range.
   *
   * @param instant the instant to test
   * @return true if {@code start <= instant < end}
   */
  public boolean contains(Instant instant) {
    return !instant.isBefore(start) && instant.isBefore(end);
  }

  /**
   * Tells whether another range lies completely inside this one.
   *
   * @param other the other range
   * @return true if {@code other} starts at or after {@code start} and ends at or before {@code
   *     end}
   */
  public boolean encloses(TimeRange other) {
    return !other.start.isBefore(start) && !other.end.isAfter(end);
  }

  /** Orders ranges by start instant, then by end instant. */
  @Override
  public int compareTo(TimeRange other) {
    int byStart = start.compareTo(other.start);
    return byStart != 0 ? byStart : end.compareTo(other.end);
  }
}
