package io.github.cristianamad0.timeslots;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class TimeRangesTest {

  private static Instant at(String hhmm) {
    return Instant.parse("2026-03-02T" + hhmm + ":00Z");
  }

  private static TimeRange range(String from, String to) {
    return new TimeRange(at(from), at(to));
  }

  @Test
  void rejectsEmptyOrReversedRanges() {
    assertThrows(IllegalArgumentException.class, () -> range("10:00", "10:00"));
    assertThrows(IllegalArgumentException.class, () -> range("11:00", "10:00"));
  }

  @Test
  void touchingRangesDoNotOverlap() {
    assertFalse(range("10:00", "11:00").overlaps(range("11:00", "12:00")));
    assertTrue(range("10:00", "11:01").overlaps(range("11:00", "12:00")));
  }

  @Test
  void containsIsHalfOpen() {
    TimeRange r = range("10:00", "11:00");
    assertTrue(r.contains(at("10:00")));
    assertFalse(r.contains(at("11:00")));
  }

  @Test
  void ofBuildsFromLength() {
    assertEquals(range("10:00", "10:30"), TimeRange.of(at("10:00"), Duration.ofMinutes(30)));
    assertEquals(Duration.ofMinutes(90), range("10:00", "11:30").duration());
  }

  @Test
  void findsConflicts() {
    List<TimeRange> taken =
        List.of(range("12:00", "13:00"), range("09:00", "10:30"), range("10:30", "11:00"));
    assertEquals(
        List.of(range("09:00", "10:30"), range("10:30", "11:00")),
        TimeRanges.conflicts(range("10:00", "11:00"), taken));
    assertTrue(TimeRanges.conflicts(range("11:00", "12:00"), taken).isEmpty());
  }

  @Test
  void detectsOverlapsInsideACollection() {
    assertFalse(TimeRanges.hasOverlaps(List.of(range("10:00", "11:00"), range("11:00", "12:00"))));
    assertTrue(TimeRanges.hasOverlaps(List.of(range("11:30", "12:30"), range("10:00", "12:00"))));
  }

  @Test
  void mergesOverlappingAndTouchingRanges() {
    List<TimeRange> merged =
        TimeRanges.merge(
            List.of(
                range("12:00", "12:30"),
                range("10:00", "11:00"),
                range("10:30", "12:00"),
                range("14:00", "15:00"),
                range("14:15", "14:45")));
    assertEquals(List.of(range("10:00", "12:30"), range("14:00", "15:00")), merged);
  }

  @Test
  void findsGapsInsideAWindow() {
    TimeRange window = range("10:00", "14:00");
    List<TimeRange> busy =
        List.of(range("09:00", "10:30"), range("11:00", "12:00"), range("13:30", "15:00"));
    assertEquals(
        List.of(range("10:30", "11:00"), range("12:00", "13:30")), TimeRanges.gaps(window, busy));
    assertEquals(List.of(window), TimeRanges.gaps(window, List.of()));
    assertTrue(TimeRanges.gaps(window, List.of(range("08:00", "18:00"))).isEmpty());
  }
}
