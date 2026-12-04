package io.github.cristianamad0.timeslots;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * When a place is open, in its own time zone.
 *
 * <p>Hours are set per day of the week, and a day can have several windows (for example 9:00-12:00
 * and 14:00-18:00). A window whose closing time is not after its opening time ends on the next day,
 * so 18:00-02:00 means "from 6 p.m. until 2 a.m. of the following day" and 00:00-00:00 means the
 * whole day.
 *
 * <p>Rules for specific dates take priority, in this order:
 *
 * <ol>
 *   <li>Hours set for that exact date with {@link Builder#openOn} or {@link Builder#closedOn}.
 *   <li>Closing rules added with {@link Builder#closedWhen}, for example public holidays.
 *   <li>The weekly hours.
 * </ol>
 *
 * <p>Instances are immutable and safe to share between threads.
 */
public final class OpeningHours {

  private final ZoneId zone;
  private final Map<DayOfWeek, List<Window>> weekly;
  private final Map<LocalDate, List<Window>> byDate;
  private final List<Predicate<LocalDate>> closingRules;

  private OpeningHours(Builder builder) {
    this.zone = builder.zone;
    Map<DayOfWeek, List<Window>> weeklyCopy = new EnumMap<>(DayOfWeek.class);
    builder.weekly.forEach((day, windows) -> weeklyCopy.put(day, List.copyOf(windows)));
    this.weekly = Map.copyOf(weeklyCopy);
    Map<LocalDate, List<Window>> byDateCopy = new HashMap<>();
    builder.byDate.forEach((date, windows) -> byDateCopy.put(date, List.copyOf(windows)));
    this.byDate = Map.copyOf(byDateCopy);
    this.closingRules = List.copyOf(builder.closingRules);
  }

  /**
   * Starts building opening hours for a time zone.
   *
   * @param zone time zone of the place, for example {@code ZoneId.of("America/Bogota")}
   * @return a new builder with every day closed
   */
  public static Builder builder(ZoneId zone) {
    return new Builder(zone);
  }

  /**
   * Returns the time zone of the place.
   *
   * @return the time zone used to read the local hours
   */
  public ZoneId zone() {
    return zone;
  }

  /**
   * Returns the opening windows that start on a date, as instants.
   *
   * @param date local date of the place
   * @return the windows in order; empty if the place is closed that day
   */
  public List<TimeRange> on(LocalDate date) {
    Objects.requireNonNull(date, "date");
    List<TimeRange> result = new ArrayList<>();
    for (Window window : windowsOn(date)) {
      TimeRange range = window.on(date, zone);
      if (range != null) {
        result.add(range);
      }
    }
    return List.copyOf(result);
  }

  /**
   * Tells whether the place is open at an instant.
   *
   * @param instant the instant to test
   * @return true if the instant falls inside an opening window
   */
  public boolean isOpen(Instant instant) {
    Objects.requireNonNull(instant, "instant");
    LocalDate date = instant.atZone(zone).toLocalDate();
    for (LocalDate day : List.of(date.minusDays(1), date)) {
      for (TimeRange window : on(day)) {
        if (window.contains(instant)) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * Tells whether a whole range falls inside a single opening window.
   *
   * @param range the range to test
   * @return true if one opening window encloses the range
   */
  public boolean covers(TimeRange range) {
    Objects.requireNonNull(range, "range");
    LocalDate date = range.start().atZone(zone).toLocalDate();
    for (LocalDate day : List.of(date.minusDays(1), date)) {
      for (TimeRange window : on(day)) {
        if (window.encloses(range)) {
          return true;
        }
      }
    }
    return false;
  }

  private List<Window> windowsOn(LocalDate date) {
    List<Window> exact = byDate.get(date);
    if (exact != null) {
      return exact;
    }
    for (Predicate<LocalDate> rule : closingRules) {
      if (rule.test(date)) {
        return List.of();
      }
    }
    return weekly.getOrDefault(date.getDayOfWeek(), List.of());
  }

  /** Builder for {@link OpeningHours}. Every day starts closed. */
  public static final class Builder {

    private final ZoneId zone;
    private final Map<DayOfWeek, List<Window>> weekly = new EnumMap<>(DayOfWeek.class);
    private final Map<LocalDate, List<Window>> byDate = new HashMap<>();
    private final List<Predicate<LocalDate>> closingRules = new ArrayList<>();

    private Builder(ZoneId zone) {
      this.zone = Objects.requireNonNull(zone, "zone");
    }

    /**
     * Adds an opening window to one day of the week.
     *
     * @param day day of the week
     * @param opens local opening time
     * @param closes local closing time; if it is not after {@code opens}, it is on the next day
     * @return this builder
     * @throws IllegalArgumentException if the window overlaps another window of the same day
     */
    public Builder open(DayOfWeek day, LocalTime opens, LocalTime closes) {
      Objects.requireNonNull(day, "day");
      add(weekly.computeIfAbsent(day, d -> new ArrayList<>()), new Window(opens, closes));
      return this;
    }

    /**
     * Adds the same opening window to several days of the week.
     *
     * @param opens local opening time
     * @param closes local closing time; if it is not after {@code opens}, it is on the next day
     * @param days the days that get the window
     * @return this builder
     */
    public Builder open(LocalTime opens, LocalTime closes, DayOfWeek... days) {
      for (DayOfWeek day : days) {
        open(day, opens, closes);
      }
      return this;
    }

    /**
     * Adds the same opening window to every day of the week.
     *
     * @param opens local opening time
     * @param closes local closing time; if it is not after {@code opens}, it is on the next day
     * @return this builder
     */
    public Builder openEveryDay(LocalTime opens, LocalTime closes) {
      return open(opens, closes, DayOfWeek.values());
    }

    /**
     * Sets special hours for one date. They replace the weekly hours and the closing rules for that
     * date. Calling it again for the same date adds another window.
     *
     * @param date local date
     * @param opens local opening time
     * @param closes local closing time; if it is not after {@code opens}, it is on the next day
     * @return this builder
     */
    public Builder openOn(LocalDate date, LocalTime opens, LocalTime closes) {
      Objects.requireNonNull(date, "date");
      add(byDate.computeIfAbsent(date, d -> new ArrayList<>()), new Window(opens, closes));
      return this;
    }

    /**
     * Marks one date as closed, whatever its weekly hours are.
     *
     * @param date local date
     * @return this builder
     */
    public Builder closedOn(LocalDate date) {
      Objects.requireNonNull(date, "date");
      byDate.put(date, new ArrayList<>());
      return this;
    }

    /**
     * Adds a rule that closes every date it matches, for example public holidays.
     *
     * @param rule returns true for the dates that are closed
     * @return this builder
     */
    public Builder closedWhen(Predicate<LocalDate> rule) {
      closingRules.add(Objects.requireNonNull(rule, "rule"));
      return this;
    }

    /**
     * Creates the opening hours.
     *
     * @return an immutable {@link OpeningHours}
     */
    public OpeningHours build() {
      return new OpeningHours(this);
    }

    private static void add(List<Window> windows, Window window) {
      for (Window existing : windows) {
        if (existing.overlaps(window)) {
          throw new IllegalArgumentException(
              "Opening windows overlap: " + existing + " and " + window);
        }
      }
      windows.add(window);
      windows.sort((a, b) -> a.opens().compareTo(b.opens()));
    }
  }

  /** A local opening window; it ends on the next day when {@code closes <= opens}. */
  private record Window(LocalTime opens, LocalTime closes) {

    private static final int MINUTES_PER_DAY = 24 * 60;

    Window {
      Objects.requireNonNull(opens, "opens");
      Objects.requireNonNull(closes, "closes");
    }

    boolean overnight() {
      return !closes.isAfter(opens);
    }

    /** Returns the window on a date, or null if a daylight-saving jump leaves it empty. */
    TimeRange on(LocalDate date, ZoneId zone) {
      Instant start = ZonedDateTime.of(date, opens, zone).toInstant();
      LocalDate endDate = overnight() ? date.plusDays(1) : date;
      Instant end = ZonedDateTime.of(endDate, closes, zone).toInstant();
      return end.isAfter(start) ? new TimeRange(start, end) : null;
    }

    boolean overlaps(Window other) {
      return startMinute() < other.endMinute() && other.startMinute() < endMinute();
    }

    private int startMinute() {
      return opens.toSecondOfDay() / 60;
    }

    private int endMinute() {
      int end = closes.toSecondOfDay() / 60;
      return overnight() ? end + MINUTES_PER_DAY : end;
    }

    @Override
    public String toString() {
      return opens + "-" + closes;
    }
  }
}
