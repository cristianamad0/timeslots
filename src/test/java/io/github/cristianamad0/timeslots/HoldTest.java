package io.github.cristianamad0.timeslots;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class HoldTest {

  private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
  private static final LocalDate DAY = LocalDate.of(2026, 3, 2);

  private static Instant local(String hhmm) {
    return DAY.atTime(LocalTime.parse(hhmm)).atZone(BOGOTA).toInstant();
  }

  private static TimeRange range(String from, String to) {
    return new TimeRange(local(from), local(to));
  }

  private static final SlotCalendar CALENDAR =
      SlotCalendar.of(
          OpeningHours.builder(BOGOTA).openEveryDay(LocalTime.of(10, 0), LocalTime.of(12, 0)).build(),
          Duration.ofMinutes(30));

  private static final HoldPolicy POLICY =
      HoldPolicy.of(Duration.ofMinutes(15)).releasedBeforeStart(Duration.ofMinutes(30));

  @Test
  void aHoldLastsThePaymentWindowButEndsBeforeTheStart() {
    Hold early = POLICY.place(range("11:00", "12:00"), local("08:00")).orElseThrow();
    assertEquals(local("08:15"), early.expiresAt());

    Hold late = POLICY.place(range("11:00", "12:00"), local("10:20")).orElseThrow();
    assertEquals(local("10:30"), late.expiresAt());
    assertEquals(Duration.ofMinutes(10), late.remainingAt(local("10:20")));
    assertEquals(Duration.ZERO, late.remainingAt(local("10:45")));

    // 10:35 is already inside the release margin of 11:00: no hold, ask for the full payment.
    assertEquals(Optional.empty(), POLICY.place(range("11:00", "12:00"), local("10:35")));
  }

  @Test
  void activeHoldsBlockSlotsAndExpiredOnesDoNot() {
    Hold hold = new Hold(range("10:30", "11:30"), local("09:15"));
    List<Slot> atNine = CALENDAR.availabilityOn(DAY, List.of(range("11:30", "12:00")), List.of(hold), local("09:00"));
    assertEquals(
        List.of(Slot.Status.AVAILABLE, Slot.Status.HELD, Slot.Status.HELD, Slot.Status.BOOKED),
        atNine.stream().map(Slot::status).toList());

    List<Slot> atTen = CALENDAR.availabilityOn(DAY, List.of(), List.of(hold), local("09:20"));
    assertTrue(atTen.stream().allMatch(Slot::isAvailable));

    assertEquals(List.of(hold), Hold.expired(List.of(hold), local("09:15")));
    assertEquals(List.of(), Hold.activeRanges(List.of(hold), local("09:15")));
  }

  @Test
  void checkReportsHoldsAfterEveryOtherRule() {
    Hold hold = new Hold(range("10:30", "11:00"), local("09:15"));
    assertEquals(
        Optional.of(Violation.ON_HOLD),
        CALENDAR.check(range("10:30", "11:30"), local("09:00"), List.of(), List.of(hold)));
    assertEquals(
        Optional.of(Violation.CONFLICT),
        CALENDAR.check(range("10:30", "11:30"), local("09:00"), List.of(range("11:00", "11:30")), List.of(hold)));
    assertEquals(
        Optional.of(Violation.NOT_ALIGNED),
        CALENDAR.check(range("10:15", "11:15"), local("09:00"), List.of(), List.of(hold)));
    assertEquals(
        Optional.empty(),
        CALENDAR.check(range("10:30", "11:30"), local("09:15"), List.of(), List.of(hold)));
    BookingRuleException e =
        assertThrows(
            BookingRuleException.class,
            () -> CALENDAR.validate(range("10:30", "11:00"), local("09:00"), List.of(), List.of(hold)));
    assertEquals(Violation.ON_HOLD, e.violation());
    // The old methods know nothing about holds.
    assertEquals(Optional.empty(), CALENDAR.check(range("10:30", "11:00"), local("09:00"), List.of()));
  }

  @Test
  void latePaymentsConfirmOnlyIfTheSlotIsStillFree() {
    Hold mine = new Hold(range("11:00", "12:00"), local("09:15"));
    assertTrue(mine.paidInTime(local("09:14")));
    assertFalse(mine.paidInTime(local("09:15")));

    // In time.
    assertEquals(Optional.empty(), CALENDAR.checkConfirmation(mine, local("09:10"), List.of(), List.of(mine)));
    // Late, but nobody took it.
    assertEquals(Optional.empty(), CALENDAR.checkConfirmation(mine, local("09:40"), List.of(), List.of(mine)));
    // Late, and someone else booked it or is holding it.
    assertEquals(
        Optional.of(Violation.CONFLICT),
        CALENDAR.checkConfirmation(mine, local("09:40"), List.of(range("11:30", "12:00")), List.of()));
    Hold theirs = new Hold(range("11:00", "11:30"), local("09:50"));
    assertEquals(
        Optional.of(Violation.ON_HOLD),
        CALENDAR.checkConfirmation(mine, local("09:40"), List.of(), List.of(mine, theirs)));
    assertEquals(Optional.empty(), CALENDAR.checkConfirmation(mine, local("09:55"), List.of(), List.of(mine, theirs)));
    // Late, and the slot already started.
    assertEquals(
        Optional.of(Violation.ALREADY_STARTED),
        CALENDAR.checkConfirmation(mine, local("11:00"), List.of(), List.of()));
  }

  @Test
  void rejectsInvalidPolicies() {
    assertThrows(IllegalArgumentException.class, () -> HoldPolicy.of(Duration.ZERO));
    assertThrows(IllegalArgumentException.class, () -> HoldPolicy.of(Duration.ofMinutes(-1)));
    assertThrows(IllegalArgumentException.class, () -> POLICY.releasedBeforeStart(Duration.ofMinutes(-1)));
    assertThrows(NullPointerException.class, () -> new Hold(null, local("09:00")));
  }
}
