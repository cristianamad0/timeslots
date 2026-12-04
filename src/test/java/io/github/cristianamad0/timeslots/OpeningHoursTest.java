package io.github.cristianamad0.timeslots;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;

class OpeningHoursTest {

  private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
  private static final LocalDate MONDAY = LocalDate.of(2026, 3, 2);

  /** Bogotá is UTC-5 all year, so 10:00 local is 15:00 UTC. */
  private static Instant local(LocalDate date, String hhmm) {
    return date.atTime(LocalTime.parse(hhmm)).atZone(BOGOTA).toInstant();
  }

  @Test
  void weeklyHoursWithTwoWindows() {
    OpeningHours hours =
        OpeningHours.builder(BOGOTA)
            .open(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(12, 0))
            .open(DayOfWeek.MONDAY, LocalTime.of(14, 0), LocalTime.of(18, 0))
            .build();
    assertEquals(
        List.of(
            new TimeRange(local(MONDAY, "09:00"), local(MONDAY, "12:00")),
            new TimeRange(local(MONDAY, "14:00"), local(MONDAY, "18:00"))),
        hours.on(MONDAY));
    assertTrue(hours.on(MONDAY.plusDays(1)).isEmpty());
    assertTrue(hours.isOpen(local(MONDAY, "11:59")));
    assertFalse(hours.isOpen(local(MONDAY, "12:00")));
  }

  @Test
  void windowEndingAfterMidnightBelongsToTheDayItOpens() {
    OpeningHours hours =
        OpeningHours.builder(BOGOTA)
            .open(DayOfWeek.FRIDAY, LocalTime.of(18, 0), LocalTime.of(2, 0))
            .build();
    LocalDate friday = LocalDate.of(2026, 3, 6);
    assertEquals(
        List.of(new TimeRange(local(friday, "18:00"), local(friday.plusDays(1), "02:00"))),
        hours.on(friday));
    assertTrue(hours.isOpen(local(friday.plusDays(1), "01:30")));
    assertFalse(hours.isOpen(local(friday.plusDays(1), "02:00")));
    assertTrue(
        hours.covers(new TimeRange(local(friday, "23:30"), local(friday.plusDays(1), "01:00"))));
  }

  @Test
  void midnightToMidnightIsTheWholeDay() {
    OpeningHours hours = OpeningHours.builder(BOGOTA).openEveryDay(LocalTime.MIDNIGHT, LocalTime.MIDNIGHT).build();
    assertEquals(
        List.of(new TimeRange(local(MONDAY, "00:00"), local(MONDAY.plusDays(1), "00:00"))),
        hours.on(MONDAY));
  }

  @Test
  void specificDatesAndRulesTakePriority() {
    LocalDate holiday = MONDAY.plusDays(7);
    LocalDate special = MONDAY.plusDays(14);
    OpeningHours hours =
        OpeningHours.builder(BOGOTA)
            .openEveryDay(LocalTime.of(10, 0), LocalTime.of(22, 0))
            .closedWhen(date -> date.equals(holiday) || date.equals(special))
            .openOn(special, LocalTime.of(12, 0), LocalTime.of(16, 0))
            .closedOn(MONDAY.plusDays(1))
            .build();
    assertTrue(hours.on(holiday).isEmpty());
    assertTrue(hours.on(MONDAY.plusDays(1)).isEmpty());
    assertEquals(
        List.of(new TimeRange(local(special, "12:00"), local(special, "16:00"))),
        hours.on(special));
    assertEquals(1, hours.on(MONDAY).size());
  }

  @Test
  void rejectsOverlappingWindows() {
    OpeningHours.Builder builder =
        OpeningHours.builder(BOGOTA).open(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(12, 0));
    assertThrows(
        IllegalArgumentException.class,
        () -> builder.open(DayOfWeek.MONDAY, LocalTime.of(11, 0), LocalTime.of(13, 0)));
  }

  @Test
  void daylightSavingDayStillProducesAValidWindow() {
    ZoneId madrid = ZoneId.of("Europe/Madrid");
    OpeningHours hours =
        OpeningHours.builder(madrid).openEveryDay(LocalTime.of(1, 0), LocalTime.of(5, 0)).build();
    // Clocks jump from 02:00 to 03:00 on 2026-03-29 in Madrid: the window lasts 3 hours.
    TimeRange window = hours.on(LocalDate.of(2026, 3, 29)).get(0);
    assertEquals(3, window.duration().toHours());
  }
}
