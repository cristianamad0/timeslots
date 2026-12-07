package io.github.cristianamad0.timeslots;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Splits opening hours into fixed-length slots and checks booking requests against them.
 *
 * <p>Slots are aligned to the local midnight of the place: with 30-minute slots, bookings can start
 * at 10:00 or 10:30 but not at 10:15. If a window opens at an unaligned time, its first slot starts
 * at the next boundary.
 *
 * <p>Instances are immutable; the {@code with...} methods return a copy with the new setting.
 *
 * <pre>{@code
 * OpeningHours hours = OpeningHours.builder(ZoneId.of("America/Bogota"))
 *     .open(LocalTime.of(10, 0), LocalTime.of(22, 0), MONDAY, TUESDAY, WEDNESDAY)
 *     .build();
 * SlotCalendar calendar = SlotCalendar.of(hours, Duration.ofMinutes(30)).withMaxSlots(6);
 * List<Slot> today = calendar.availabilityOn(LocalDate.now(), bookedRanges, Instant.now());
 * }</pre>
 */
public final class SlotCalendar {

  private static final long MINUTES_PER_DAY = 24 * 60;

  private final OpeningHours hours;
  private final Duration slotLength;
  private final int minSlots;
  private final int maxSlots;
  private final Duration minimumNotice;
  private final Duration horizon;

  private SlotCalendar(
      OpeningHours hours,
      Duration slotLength,
      int minSlots,
      int maxSlots,
      Duration minimumNotice,
      Duration horizon) {
    this.hours = hours;
    this.slotLength = slotLength;
    this.minSlots = minSlots;
    this.maxSlots = maxSlots;
    this.minimumNotice = minimumNotice;
    this.horizon = horizon;
  }

  /**
   * Creates a calendar with no limits on booking length, notice or horizon.
   *
   * @param hours when the place is open
   * @param slotLength length of each slot; a whole number of minutes that divides 24 hours (for
   *     example 15, 30 or 60 minutes)
   * @return the calendar
   * @throws IllegalArgumentException if the slot length is not valid
   */
  public static SlotCalendar of(OpeningHours hours, Duration slotLength) {
    Objects.requireNonNull(hours, "hours");
    Objects.requireNonNull(slotLength, "slotLength");
    if (slotLength.isNegative()
        || slotLength.isZero()
        || slotLength.toSecondsPart() != 0
        || slotLength.toNanosPart() != 0
        || MINUTES_PER_DAY % slotLength.toMinutes() != 0) {
      throw new IllegalArgumentException(
          "slotLength must be a whole number of minutes that divides 24 hours: " + slotLength);
    }
    return new SlotCalendar(hours, slotLength, 1, Integer.MAX_VALUE, Duration.ZERO, null);
  }

  /**
   * Returns a copy that requires bookings of at least a number of slots.
   *
   * @param slots minimum number of slots, at least 1
   * @return the new calendar
   */
  public SlotCalendar withMinSlots(int slots) {
    if (slots < 1 || slots > maxSlots) {
      throw new IllegalArgumentException("minSlots must be between 1 and maxSlots: " + slots);
    }
    return new SlotCalendar(hours, slotLength, slots, maxSlots, minimumNotice, horizon);
  }

  /**
   * Returns a copy that allows bookings of at most a number of slots.
   *
   * @param slots maximum number of slots, at least {@code minSlots}
   * @return the new calendar
   */
  public SlotCalendar withMaxSlots(int slots) {
    if (slots < minSlots) {
      throw new IllegalArgumentException("maxSlots must be at least minSlots: " + slots);
    }
    return new SlotCalendar(hours, slotLength, minSlots, slots, minimumNotice, horizon);
  }

  /**
   * Returns a copy that requires bookings to start at least this long after "now".
   *
   * @param notice minimum notice, zero or positive
   * @return the new calendar
   */
  public SlotCalendar withMinimumNotice(Duration notice) {
    Objects.requireNonNull(notice, "notice");
    if (notice.isNegative()) {
      throw new IllegalArgumentException("notice must not be negative: " + notice);
    }
    return new SlotCalendar(hours, slotLength, minSlots, maxSlots, notice, horizon);
  }

  /**
   * Returns a copy that rejects bookings that start further ahead than this from "now".
   *
   * @param horizon how far ahead bookings are accepted, positive
   * @return the new calendar
   */
  public SlotCalendar withBookingHorizon(Duration horizon) {
    Objects.requireNonNull(horizon, "horizon");
    if (horizon.isNegative() || horizon.isZero()) {
      throw new IllegalArgumentException("horizon must be positive: " + horizon);
    }
    return new SlotCalendar(hours, slotLength, minSlots, maxSlots, minimumNotice, horizon);
  }

  /**
   * Returns the opening hours the slots come from.
   *
   * @return the opening hours
   */
  public OpeningHours openingHours() {
    return hours;
  }

  /**
   * Returns the length of one slot.
   *
   * @return the slot length
   */
  public Duration slotLength() {
    return slotLength;
  }

  /**
   * Tells whether an instant is a slot boundary in the local time of the place.
   *
   * @param instant the instant to test
   * @return true if bookings may start at that instant
   */
  public boolean isAligned(Instant instant) {
    ZonedDateTime local = instant.atZone(hours.zone());
    if (local.getSecond() != 0 || local.getNano() != 0) {
      return false;
    }
    long minuteOfDay = local.getHour() * 60L + local.getMinute();
    return minuteOfDay % slotLength.toMinutes() == 0;
  }

  /**
   * Lists every slot of the opening windows that start on a date.
   *
   * @param date local date of the place
   * @return the slots in order; empty if the place is closed
   */
  public List<TimeRange> slotsOn(LocalDate date) {
    List<TimeRange> slots = new ArrayList<>();
    for (TimeRange window : hours.on(date)) {
      Instant start = firstBoundaryAtOrAfter(window.start());
      while (!start.plus(slotLength).isAfter(window.end())) {
        slots.add(TimeRange.of(start, slotLength));
        start = start.plus(slotLength);
      }
    }
    return List.copyOf(slots);
  }

  /**
   * Lists the slots of a date with their status.
   *
   * <p>A slot that overlaps a taken range is {@link Slot.Status#BOOKED}, even if it already started.
   * A free slot that already started is {@link Slot.Status#PAST}. The rest are {@link
   * Slot.Status#AVAILABLE}.
   *
   * @param date local date of the place
   * @param taken ranges that are already booked
   * @param now the current instant
   * @return the slots of the day in order
   */
  public List<Slot> availabilityOn(LocalDate date, Collection<TimeRange> taken, Instant now) {
    Objects.requireNonNull(taken, "taken");
    Objects.requireNonNull(now, "now");
    List<Slot> result = new ArrayList<>();
    for (TimeRange slot : slotsOn(date)) {
      Slot.Status status;
      if (!TimeRanges.conflicts(slot, taken).isEmpty()) {
        status = Slot.Status.BOOKED;
      } else if (!slot.start().isAfter(now)) {
        status = Slot.Status.PAST;
      } else {
        status = Slot.Status.AVAILABLE;
      }
      result.add(new Slot(slot, status));
    }
    return List.copyOf(result);
  }

  /**
   * Checks a booking request against the rules, without looking at other bookings.
   *
   * @param request the range to book
   * @param now the current instant
   * @return the first rule broken, or empty if the request is valid
   */
  public Optional<Violation> check(TimeRange request, Instant now) {
    return check(request, now, List.of());
  }

  /**
   * Checks a booking request against the rules and against the ranges already taken.
   *
   * <p>The checks run in this order: alignment, length, minimum and maximum slots, start in the
   * past, minimum notice, booking horizon, opening hours and conflicts.
   *
   * @param request the range to book
   * @param now the current instant
   * @param taken ranges that are already booked
   * @return the first rule broken, or empty if the request is valid
   */
  public Optional<Violation> check(TimeRange request, Instant now, Collection<TimeRange> taken) {
    Objects.requireNonNull(request, "request");
    Objects.requireNonNull(now, "now");
    Objects.requireNonNull(taken, "taken");
    if (!isAligned(request.start())) {
      return Optional.of(Violation.NOT_ALIGNED);
    }
    Duration length = request.duration();
    long slotNanos = slotLength.toNanos();
    if (length.toNanos() % slotNanos != 0) {
      return Optional.of(Violation.INVALID_LENGTH);
    }
    long slots = length.toNanos() / slotNanos;
    if (slots < minSlots) {
      return Optional.of(Violation.TOO_SHORT);
    }
    if (slots > maxSlots) {
      return Optional.of(Violation.TOO_LONG);
    }
    if (!request.start().isAfter(now)) {
      return Optional.of(Violation.ALREADY_STARTED);
    }
    if (request.start().isBefore(now.plus(minimumNotice))) {
      return Optional.of(Violation.TOO_SOON);
    }
    if (horizon != null && request.start().isAfter(now.plus(horizon))) {
      return Optional.of(Violation.TOO_FAR_AHEAD);
    }
    if (!hours.covers(request)) {
      return Optional.of(Violation.OUTSIDE_OPENING_HOURS);
    }
    if (!TimeRanges.conflicts(request, taken).isEmpty()) {
      return Optional.of(Violation.CONFLICT);
    }
    return Optional.empty();
  }

  /**
   * Like {@link #check(TimeRange, Instant, Collection)}, but throws if a rule is broken.
   *
   * @param request the range to book
   * @param now the current instant
   * @param taken ranges that are already booked
   * @throws BookingRuleException with the first rule broken
   */
  public void validate(TimeRange request, Instant now, Collection<TimeRange> taken) {
    Optional<Violation> violation = check(request, now, taken);
    if (violation.isPresent()) {
      throw new BookingRuleException(
          violation.get(), "Booking " + request + " rejected: " + violation.get());
    }
  }

  /**
   * Like {@link #check(TimeRange, Instant)}, but throws if a rule is broken.
   *
   * @param request the range to book
   * @param now the current instant
   * @throws BookingRuleException with the first rule broken
   */
  public void validate(TimeRange request, Instant now) {
    validate(request, now, List.of());
  }

  /**
   * Returns the slots of a date with their status, taking holds into account: a slot that overlaps
   * a booking is {@code BOOKED}; one that already started is {@code PAST}; a future one that
   * overlaps a hold still active at {@code now} is {@code HELD}; the rest are {@code AVAILABLE}.
   *
   * @param date the local date
   * @param booked confirmed bookings
   * @param holds holds while someone pays; expired ones are ignored
   * @param now the current instant
   * @return the slots in order
   */
  public List<Slot> availabilityOn(
      LocalDate date, Collection<TimeRange> booked, Collection<Hold> holds, Instant now) {
    Objects.requireNonNull(holds, "holds");
    List<TimeRange> held = Hold.activeRanges(holds, now);
    List<Slot> result = new ArrayList<>();
    for (Slot slot : availabilityOn(date, booked, now)) {
      if (slot.status() == Slot.Status.AVAILABLE
          && !TimeRanges.conflicts(slot.range(), held).isEmpty()) {
        result.add(new Slot(slot.range(), Slot.Status.HELD));
      } else {
        result.add(slot);
      }
    }
    return List.copyOf(result);
  }

  /**
   * Checks a booking request against the rules, the confirmed bookings and the active holds.
   *
   * @param request the requested range
   * @param now the current instant
   * @param booked confirmed bookings
   * @param holds holds of other people; leave out the requester's own hold, and expired ones are
   *     ignored anyway
   * @return the first rule broken, {@link Violation#ON_HOLD} if only a hold is in the way, or empty
   */
  public Optional<Violation> check(
      TimeRange request, Instant now, Collection<TimeRange> booked, Collection<Hold> holds) {
    Objects.requireNonNull(holds, "holds");
    Optional<Violation> violation = check(request, now, booked);
    if (violation.isPresent()) {
      return violation;
    }
    if (!TimeRanges.conflicts(request, Hold.activeRanges(holds, now)).isEmpty()) {
      return Optional.of(Violation.ON_HOLD);
    }
    return Optional.empty();
  }

  /**
   * Decides whether a hold can become a booking when its payment arrives.
   *
   * <p>A payment in time always confirms it (unless the range was booked anyway, which means the
   * data is inconsistent). A payment that arrives after the hold expired still confirms it if the
   * range has not started and nobody booked or held it meanwhile; otherwise the payment should be
   * refunded or the booking moved.
   *
   * @param hold the hold being paid
   * @param paidAt when the payment was approved
   * @param booked confirmed bookings
   * @param otherHolds holds of other people; {@code hold} itself is ignored if present
   * @return empty if it can be confirmed, or {@link Violation#ALREADY_STARTED}, {@link
   *     Violation#CONFLICT} or {@link Violation#ON_HOLD}
   */
  public Optional<Violation> checkConfirmation(
      Hold hold, Instant paidAt, Collection<TimeRange> booked, Collection<Hold> otherHolds) {
    Objects.requireNonNull(hold, "hold");
    Objects.requireNonNull(paidAt, "paidAt");
    Objects.requireNonNull(booked, "booked");
    Objects.requireNonNull(otherHolds, "otherHolds");
    if (!TimeRanges.conflicts(hold.range(), booked).isEmpty()) {
      return Optional.of(Violation.CONFLICT);
    }
    if (hold.paidInTime(paidAt)) {
      return Optional.empty();
    }
    if (!hold.range().start().isAfter(paidAt)) {
      return Optional.of(Violation.ALREADY_STARTED);
    }
    List<Hold> others = new ArrayList<>();
    for (Hold other : otherHolds) {
      if (!other.equals(hold)) {
        others.add(other);
      }
    }
    if (!TimeRanges.conflicts(hold.range(), Hold.activeRanges(others, paidAt)).isEmpty()) {
      return Optional.of(Violation.ON_HOLD);
    }
    return Optional.empty();
  }

  /**
   * Like {@link #check(TimeRange, Instant, Collection, Collection)}, but throws.
   *
   * @param request the requested range
   * @param now the current instant
   * @param booked confirmed bookings
   * @param holds holds of other people
   * @throws BookingRuleException with the {@link Violation}
   */
  public void validate(
      TimeRange request, Instant now, Collection<TimeRange> booked, Collection<Hold> holds) {
    Optional<Violation> violation = check(request, now, booked, holds);
    if (violation.isPresent()) {
      throw new BookingRuleException(
          violation.get(), "Booking " + request + " rejected: " + violation.get());
    }
  }

  private Instant firstBoundaryAtOrAfter(Instant instant) {
    ZonedDateTime local = instant.atZone(hours.zone());
    ZonedDateTime midnight = local.toLocalDate().atStartOfDay(hours.zone());
    long minutes = slotLength.toMinutes();
    long elapsed = Duration.between(midnight.toLocalDateTime(), local.toLocalDateTime()).toMinutes();
    long rounded = ((elapsed + minutes - 1) / minutes) * minutes;
    ZonedDateTime candidate = midnight.toLocalDateTime().plusMinutes(rounded).atZone(hours.zone());
    if (candidate.toInstant().isBefore(instant)) {
      candidate = candidate.plusMinutes(minutes);
    }
    return candidate.toInstant();
  }
}
