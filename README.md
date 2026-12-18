# timeslots

[![CI](https://github.com/cristianamad0/timeslots/actions/workflows/ci.yml/badge.svg)](https://github.com/cristianamad0/timeslots/actions/workflows/ci.yml) [![Maven Central](https://img.shields.io/maven-central/v/io.github.cristianamad0/timeslots)](https://central.sonatype.com/artifact/io.github.cristianamad0/timeslots) [![Javadoc](https://www.javadoc.io/badge/io.github.cristianamad0/timeslots.svg)](https://www.javadoc.io/doc/io.github.cristianamad0/timeslots) [![OpenSSF Best Practices](https://www.bestpractices.dev/projects/18332/badge)](https://www.bestpractices.dev/projects/18332)

Reservas por bloques de tiempo fijos (15, 30, 60 minutos…) sobre un horario de atención, para Java 17+ y **sin dependencias**.

Sirve para canchas, consolas, salas de estudio, consultorios, barberías o cualquier negocio que alquile algo por tiempo:

- **Horario de atención** por día de la semana, con varias franjas por día, horarios que pasan de medianoche (18:00–02:00), días especiales y reglas de cierre (por ejemplo, festivos).
- **Bloques del día** alineados a la hora local, y su **disponibilidad**: libre, reservado o ya pasó.
- **Validación** de una reserva con el motivo exacto del rechazo: no alineada, duración inválida, muy corta o muy larga, ya empezó, sin la anticipación mínima, demasiado adelante, fuera del horario o cruzada con otra.
- **Bloques apartados mientras pagan** (anticipo): ocupan el bloque hasta que vencen, se liberan solos y deciden si un pago que llegó tarde todavía puede confirmar la reserva.
- **Utilidades de rangos**: cruces, unión de rangos y espacios libres.

## Instalación

```xml
<dependency>
  <groupId>io.github.cristianamad0</groupId>
  <artifactId>timeslots</artifactId>
  <version>0.2.0</version>
</dependency>
```

Gradle: `implementation("io.github.cristianamad0:timeslots:0.2.0")`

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

### Apartar un bloque mientras pagan el anticipo

Cuando alguien elige un bloque y va a pagar, apártalo con un `Hold`: nadie más lo puede tomar hasta que venza, y al vencer queda libre sin borrar nada.

```java
HoldPolicy politica = HoldPolicy.of(Duration.ofMinutes(15))   // 15 minutos para pagar
    .releasedBeforeStart(Duration.ofMinutes(30));              // y libre 30 min antes de empezar

Optional<Violation> problema = calendario.check(pedido, Instant.now(), reservas, apartados);
// ON_HOLD si otra persona lo tiene apartado; CONFLICT si ya está reservado

Optional<Hold> apartado = politica.place(pedido, Instant.now());
// vacío: empieza muy pronto para apartarlo; pide el pago completo
apartado.get().remainingAt(Instant.now()); // para el contador "te quedan 12 minutos"

// Disponibilidad con los bloques apartados en estado HELD
calendario.availabilityOn(hoy, reservas, apartados, Instant.now());

// Llegó el pago: ¿se puede confirmar?
calendario.checkConfirmation(apartado.get(), pagadoEn, reservas, apartados);
// vacío: confirma. Si llegó tarde y el bloque ya se ocupó o empezó: CONFLICT, ON_HOLD o
// ALREADY_STARTED, y toca devolver el dinero o mover la reserva.
```

Los apartados vencidos se pueden quedar en la lista: se ignoran. `Hold.expired(apartados, ahora)` te dice cuáles marcar como vencidos en la base de datos. En PostgreSQL, guarda los apartados en la misma tabla de reservas (estado pendiente y `expires_at`) para que la restricción contra cruces también los cubra, y márcalos como vencidos con una tarea programada.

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

## Promesas y cómo se comprueban

Solo aparece aquí lo que una prueba o el build revisa. Las pruebas de propiedades generan miles de casos al azar con una semilla fija, así que si una falla, el mensaje trae el caso y se repite igual.

| Promesa | Cómo se comprueba |
| --- | --- |
| Los cupos de un día están alineados, duran lo pedido, salen ordenados, no se cruzan y caen dentro del horario | `PropiedadesTest`, en 500 horarios al azar con cupos de 5 a 120 minutos, en fechas de 2026 a 2028. |
| Lo que `availabilityOn` muestra libre, `check` lo acepta; lo ocupado lo rechaza, y lo pasado da `ALREADY_STARTED` | `PropiedadesTest`, con reservas y horas actuales al azar. |
| Nunca se aceptan dos reservas que se crucen | `PropiedadesTest` hace 60 pedidos al azar por día y revisa todas las parejas aceptadas. |
| Funciona en Java 17 y 21 | CI compila y corre todas las pruebas en ambas versiones en cada cambio. |
| La cobertura no baja | JaCoCo mide líneas y ramas cubiertas; el build falla si quedan por debajo del piso fijado en `pom.xml`. La cifra de cada ejecución aparece en el resumen del job de CI. |
| Los casos conocidos dan el resultado esperado | 30 pruebas de ejemplo con valores escritos a mano. |

No cubren: las pruebas de propiedades usan la zona `America/Bogota`, que no tiene cambio de hora; el cambio de horario de verano solo se revisa en una prueba de ejemplo con `Europe/Madrid`.

## Seguridad

[![OpenSSF Scorecard](https://api.scorecard.dev/projects/github.com/cristianamad0/timeslots/badge)](https://scorecard.dev/viewer/?uri=github.com/cristianamad0/timeslots)

Cada semana y en cada cambio a `main`, [OpenSSF Scorecard](https://scorecard.dev) revisa las prácticas de seguridad del repositorio: permisos de los workflows, acciones fijadas, dependencias al día y política de seguridad, entre otras. El detalle queda en la pestaña *Security* de GitHub.

Además, [CodeQL](https://codeql.github.com) revisa el código y los workflows en cada pull request, las acciones están fijadas por SHA y [SECURITY.md](SECURITY.md) explica cómo reportar una vulnerabilidad.

## Contribuir

Mira [CONTRIBUTING.md](CONTRIBUTING.md). Algunas ideas: bloques con precio por franja, capacidad por bloque (varios cupos), exportar disponibilidad a iCalendar.

## Licencia

[MIT](LICENSE)

---

## English

Fixed-length booking slots on top of opening hours for Java 17+, with no dependencies: weekly hours with several windows per day and overnight windows, date overrides and closing rules (for example public holidays), the slots of a day with their availability, validation of booking requests with a precise reason, holds that block a slot while the customer pays and expire on their own, and helpers for conflicts, merging and free gaps. See the examples above; the API is in English.

What is tested: property-based tests over thousands of random inputs (fixed seed, so any failure can be replayed), plus example tests; CI on Java 17 and 21; a JaCoCo line and branch coverage floor that fails the build if coverage drops. Details in the Spanish table above.
