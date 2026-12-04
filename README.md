# timeslots

[![CI](https://github.com/cristianamad0/timeslots/actions/workflows/ci.yml/badge.svg)](https://github.com/cristianamad0/timeslots/actions/workflows/ci.yml) [![Maven Central](https://img.shields.io/maven-central/v/io.github.cristianamad0/timeslots)](https://central.sonatype.com/artifact/io.github.cristianamad0/timeslots)

Reservas por bloques de tiempo fijos (15, 30, 60 minutos…) sobre un horario de atención, para Java 17+ y **sin dependencias**.

Sirve para canchas, consolas, salas de estudio, consultorios, barberías o cualquier negocio que alquile algo por tiempo:

- **Horario de atención** por día de la semana, con varias franjas por día, horarios que pasan de medianoche (18:00–02:00), días especiales y reglas de cierre (por ejemplo, festivos).
- **Bloques del día** alineados a la hora local, y su **disponibilidad**: libre, reservado o ya pasó.
- **Validación** de una reserva con el motivo exacto del rechazo: no alineada, duración inválida, muy corta o muy larga, ya empezó, sin la anticipación mínima, demasiado adelante, fuera del horario o cruzada con otra.
- **Utilidades de rangos**: cruces, unión de rangos y espacios libres.

## Instalación

```xml
<dependency>
  <groupId>io.github.cristianamad0</groupId>
  <artifactId>timeslots</artifactId>
  <version>0.1.0</version>
</dependency>
```

Gradle: `implementation("io.github.cristianamad0:timeslots:0.1.0")`

## Uso

```java
ZoneId bogota = ZoneId.of("America/Bogota");

OpeningHours horario = OpeningHours.builder(bogota)
    .open(LocalTime.of(10, 0), LocalTime.of(22, 0),
          DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY)
    .open(LocalTime.of(14, 0), LocalTime.of(2, 0), DayOfWeek.FRIDAY, DayOfWeek.SATURDAY) // hasta las 2 a. m.
    .closedOn(LocalDate.of(2027, 12, 25))
    .build();

SlotCalendar calendario = SlotCalendar.of(horario, Duration.ofMinutes(30))
    .withMaxSlots(6)                          // máximo 3 horas
    .withMinimumNotice(Duration.ofMinutes(30)) // reservar con 30 min de anticipación
    .withBookingHorizon(Duration.ofDays(30));  // hasta 30 días adelante

// Bloques de hoy con su estado
List<TimeRange> ocupados = /* reservas activas de tu base de datos */;
for (Slot bloque : calendario.availabilityOn(LocalDate.now(bogota), ocupados, Instant.now())) {
  System.out.println(bloque.range().start() + " " + bloque.status()); // AVAILABLE, BOOKED o PAST
}

// Validar una reserva antes de guardarla
TimeRange pedido = TimeRange.of(inicio, Duration.ofHours(1));
Optional<Violation> problema = calendario.check(pedido, Instant.now(), ocupados);
problema.ifPresent(v -> { /* NOT_ALIGNED, CONFLICT, OUTSIDE_OPENING_HOURS… */ });
```

### Cerrar en festivos

`closedWhen` acepta cualquier regla. Con [festivos-colombia](https://github.com/cristianamad0/festivos-colombia):

```java
OpeningHours horario = OpeningHours.builder(bogota)
    .openEveryDay(LocalTime.of(10, 0), LocalTime.of(22, 0))
    .closedWhen(ColombianHolidays::isHoliday)
    .openOn(LocalDate.of(2027, 12, 8), LocalTime.of(12, 0), LocalTime.of(18, 0)) // excepción puntual
    .build();
```

### Prioridad de las reglas

Para una fecha se aplica, en este orden: el horario puesto para esa fecha (`openOn` / `closedOn`), luego las reglas de cierre (`closedWhen`) y por último el horario semanal.

### Evitar dobles reservas en la base de datos

Validar en Java no basta si llegan dos peticiones al mismo tiempo. En PostgreSQL puedes hacer que la base de datos rechace los cruces: mira [docs/postgresql.md](docs/postgresql.md).

## Detalles

- Los rangos son semiabiertos `[inicio, fin)`: 15:00–16:00 y 16:00–17:00 no se cruzan.
- Los bloques se alinean a la medianoche local. Si una franja abre a una hora no alineada (10:10), el primer bloque empieza en el siguiente límite (10:30).
- La duración del bloque debe dividir las 24 horas (5, 10, 15, 20, 30, 60, 120… minutos).
- Todo es inmutable y seguro entre hilos.

## Contribuir

Mira [CONTRIBUTING.md](CONTRIBUTING.md). Algunas ideas: bloques con precio por franja, capacidad por bloque (varios cupos), exportar disponibilidad a iCalendar.

## Licencia

[MIT](LICENSE)

---

## English

Fixed-length booking slots on top of opening hours for Java 17+, with no dependencies: weekly hours with several windows per day and overnight windows, date overrides and closing rules (for example public holidays), the slots of a day with their availability, validation of booking requests with a precise reason, and helpers for conflicts, merging and free gaps. See the examples above; the API is in English.
