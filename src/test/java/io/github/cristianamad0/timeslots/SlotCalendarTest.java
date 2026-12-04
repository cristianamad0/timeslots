package io.github.cristianamad0.timeslots;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SlotCalendarTest {

  private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
  private static final LocalDate DAY = LocalDate.of(2026, 3, 2);
  private static final Duration HALF_HOUR = Duration.ofMinutes(30);

  private static Instant local(String hhmm) {
    return DAY.atTime(LocalTime.parse(hhmm)).atZone(BOGOTA).toInstant();
  }

  private static TimeRange range(String from, String to) {
    return new TimeRange(local(from), local(to));
  }

  private static SlotCalendar calendar(LocalTime opens, LocalTime closes) {
    OpeningHours hours = OpeningHours.builder(BOGOTA).openEveryDay(opens, closes).build();
    return SlotCalendar.of(hours, HALF_HOUR);
  }

  private static final Instant EARLY = local("06:00");

  @Test
  void rejectsSlotLengthsThatDoNotDivideTheDay() {
    OpeningHours hours = OpeningHours.builder(BOGOTA).build();
    assertThrows(IllegalArgumentException.class, () -> SlotCalendar.of(hours, Duration.ofMinutes(7)));
    assertThrows(IllegalArgumentException.class, () -> SlotCalendar.of(hours, Duration.ofSeconds(90)));
    assertThrows(IllegalArgumentException.class, () -> SlotCalendar.of(hours, Duration.ZERO));
  }

  @Test
  void splitsTheDayIntoSlots() {
    List<TimeRange> slots = calendar(LocalTime.of(10, 0), LocalTime.of(12, 0)).slotsOn(DAY);
    assertEquals(
        List.of(
            range("10:00", "10:30"),
            range("10:30", "11:00"),
            range("11:00", "11:30"),
            range("11:30", "12:00")),
        slots);
  }

  @Test
  void unalignedOpeningStartsAtTheNextBoundaryAndDropsPartialSlots() {
    List<TimeRange> slots = calendar(LocalTime.of(10, 10), LocalTime.of(11, 45)).slotsOn(DAY);
    assertEquals(List.of(range("10:30", "11:00"), range("11:00", "11:30")), slots);
  }

  @Test
  void closedDayHasNoSlots() {
    OpeningHours hours =
        OpeningHours.builder(BOGOTA)
            .open(DayOfWeek.TUESDAY, LocalTime.of(10, 0), LocalTime.of(12, 0))
            .build();
    assertTrue(SlotCalendar.of(hours, HALF_HOUR).slotsOn(DAY).isEmpty());
  }

  @Test
  void availabilityMarksBookedAndPastSlots() {
    SlotCalendar calendar = calendar(LocalTime.of(10, 0), LocalTime.of(12, 0));
    List<Slot> slots =
        calendar.availabilityOn(DAY, List.of(range("11:00", "12:00")), local("10:15"));
    assertEquals(Slot.Status.PAST, slots.get(0).status());
    assertEquals(Slot.Status.AVAILABLE, slots.get(1).status());
    assertEquals(Slot.Status.BOOKED, slots.get(2).status());
    assertEquals(Slot.Status.BOOKED, slots.get(3).status());
    assertTrue(slots.get(1).isAvailable());
  }

  @Test
  void acceptsAValidRequest() {
    SlotCalendar calendar = calendar(LocalTime.of(10, 0), LocalTime.of(22, 0));
    assertEquals(Optional.empty(), calendar.check(range("15:00", "16:30"), EARLY));
    calendar.validate(range("15:00", "16:30"), EARLY);
  }

  @Test
  void reportsEachRule() {
    SlotCalendar calendar =
        calendar(LocalTime.of(10, 0), LocalTime.of(22, 0)).withMinSlots(2).withMaxSlots(4);
    assertEquals(
        Optional.of(Violation.NOT_ALIGNED), calendar.check(range("15:15", "16:15"), EARLY));
    assertEquals(
        Optional.of(Violation.INVALID_LENGTH), calendar.check(range("15:00", "15:45"), EARLY));
    assertEquals(
        Optional.of(Violation.TOO_SHORT), calendar.check(range("15:00", "15:30"), EARLY));
    assertEquals(Optional.of(Violation.TOO_LONG), calendar.check(range("15:00", "17:30"), EARLY));
    assertEquals(
        Optional.of(Violation.ALREADY_STARTED),
        calendar.check(range("15:00", "16:00"), local("15:00")));
    assertEquals(
        Optional.of(Violation.OUTSIDE_OPENING_HOURS),
        calendar.check(range("21:30", "22:30"), EARLY));
    assertEquals(
        Optional.of(Violation.CONFLICT),
        calendar.check(range("15:00", "16:00"), EARLY, List.of(range("15:30", "17:00"))));
    assertEquals(
        Optional.empty(),
        calendar.check(range("15:00", "16:00"), EARLY, List.of(range("16:00", "17:00"))));
  }

  @Test
  void noticeAndHorizon() {
    SlotCalendar calendar =
        calendar(LocalTime.of(10, 0), LocalTime.of(22, 0))
            .withMinimumNotice(Duration.ofHours(2))
            .withBookingHorizon(Duration.ofDays(7));
    Instant now = local("12:10");
    assertEquals(Optional.of(Violation.TOO_SOON), calendar.check(range("14:00", "14:30"), now));
    assertEquals(Optional.empty(), calendar.check(range("14:30", "15:00"), now));
    TimeRange nextMonth = TimeRange.of(local("15:00").plus(Duration.ofDays(30)), HALF_HOUR);
    assertEquals(Optional.of(Violation.TOO_FAR_AHEAD), calendar.check(nextMonth, now));
  }

  @Test
  void validateThrowsWithTheViolation() {
    SlotCalendar calendar = calendar(LocalTime.of(10, 0), LocalTime.of(22, 0));
    BookingRuleException error =
        assertThrows(
            BookingRuleException.class,
            () -> calendar.validate(range("10:00", "11:00"), EARLY, List.of(range("10:30", "11:30"))));
    assertEquals(Violation.CONFLICT, error.violation());
  }

  @Test
  void bookingsMayCrossMidnightInsideAnOvernightWindow() {
    SlotCalendar calendar = calendar(LocalTime.of(18, 0), LocalTime.of(2, 0));
    TimeRange lateNight =
        new TimeRange(local("23:30"), local("23:30").plus(Duration.ofMinutes(90)));
    assertEquals(Optional.empty(), calendar.check(lateNight, EARLY));
    assertEquals(16, calendar.slotsOn(DAY).size());
  }

  @Test
  void alignmentUsesLocalTime() {
    SlotCalendar calendar = calendar(LocalTime.of(10, 0), LocalTime.of(22, 0));
    assertTrue(calendar.isAligned(local("10:30")));
    assertFalse(calendar.isAligned(local("10:31")));
    assertFalse(calendar.isAligned(local("10:30").plusSeconds(1)));
  }
}
