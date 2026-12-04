/**
 * Fixed-length booking slots on top of opening hours.
 *
 * <ul>
 *   <li>{@link io.github.cristianamad0.timeslots.OpeningHours}: when a place is open, per weekday
 *       and per date, including windows that end after midnight.
 *   <li>{@link io.github.cristianamad0.timeslots.SlotCalendar}: the slots of a day, their
 *       availability and the validation of booking requests.
 *   <li>{@link io.github.cristianamad0.timeslots.TimeRanges}: conflicts, merging and free gaps.
 * </ul>
 */
package io.github.cristianamad0.timeslots;
