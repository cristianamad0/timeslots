package io.github.cristianamad0.timeslots;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/** Helpers for working with groups of {@link TimeRange}s. */
public final class TimeRanges {

  private TimeRanges() {}

  /**
   * Returns the ranges of {@code existing} that overlap {@code candidate}, sorted.
   *
   * @param candidate the range you want to book
   * @param existing ranges already taken
   * @return the overlapping ranges; empty if there is no conflict
   */
  public static List<TimeRange> conflicts(TimeRange candidate, Collection<TimeRange> existing) {
    Objects.requireNonNull(candidate, "candidate");
    List<TimeRange> result = new ArrayList<>();
    for (TimeRange range : existing) {
      if (range.overlaps(candidate)) {
        result.add(range);
      }
    }
    result.sort(null);
    return List.copyOf(result);
  }

  /**
   * Tells whether any two ranges of a collection overlap.
   *
   * @param ranges the ranges to check
   * @return true if at least two of them overlap
   */
  public static boolean hasOverlaps(Collection<TimeRange> ranges) {
    List<TimeRange> sorted = sorted(ranges);
    for (int i = 1; i < sorted.size(); i++) {
      if (sorted.get(i - 1).overlaps(sorted.get(i))) {
        return true;
      }
    }
    return false;
  }

  /**
   * Joins overlapping and touching ranges.
   *
   * <p>For example, 10:00-11:00, 10:30-12:00 and 12:00-12:30 become 10:00-12:30.
   *
   * @param ranges the ranges to join
   * @return sorted ranges, none of which overlap or touch each other
   */
  public static List<TimeRange> merge(Collection<TimeRange> ranges) {
    List<TimeRange> sorted = sorted(ranges);
    List<TimeRange> merged = new ArrayList<>();
    for (TimeRange range : sorted) {
      if (merged.isEmpty()) {
        merged.add(range);
        continue;
      }
      TimeRange last = merged.get(merged.size() - 1);
      if (!range.start().isAfter(last.end())) {
        if (range.end().isAfter(last.end())) {
          merged.set(merged.size() - 1, new TimeRange(last.start(), range.end()));
        }
      } else {
        merged.add(range);
      }
    }
    return List.copyOf(merged);
  }

  /**
   * Returns the free parts of a window once the busy ranges are removed.
   *
   * <p>For example, a window 10:00-14:00 with 11:00-12:00 busy has two gaps: 10:00-11:00 and
   * 12:00-14:00.
   *
   * @param window the period to look at
   * @param busy ranges that are taken; they may extend beyond the window
   * @return the free ranges inside the window, sorted
   */
  public static List<TimeRange> gaps(TimeRange window, Collection<TimeRange> busy) {
    Objects.requireNonNull(window, "window");
    List<TimeRange> result = new ArrayList<>();
    var cursor = window.start();
    for (TimeRange taken : merge(busy)) {
      if (!taken.end().isAfter(cursor) || !taken.start().isBefore(window.end())) {
        continue;
      }
      if (taken.start().isAfter(cursor)) {
        result.add(new TimeRange(cursor, taken.start()));
      }
      if (taken.end().isAfter(cursor)) {
        cursor = taken.end();
      }
      if (!cursor.isBefore(window.end())) {
        break;
      }
    }
    if (cursor.isBefore(window.end())) {
      result.add(new TimeRange(cursor, window.end()));
    }
    return List.copyOf(result);
  }

  private static List<TimeRange> sorted(Collection<TimeRange> ranges) {
    Objects.requireNonNull(ranges, "ranges");
    List<TimeRange> sorted = new ArrayList<>(ranges);
    for (TimeRange range : sorted) {
      Objects.requireNonNull(range, "ranges must not contain null");
    }
    sorted.sort(null);
    return sorted;
  }
}
