# Evitar dobles reservas en PostgreSQL

`SlotCalendar` valida una reserva antes de guardarla, pero si dos personas reservan el mismo bloque al mismo tiempo, las dos validaciones pueden pasar. La forma segura es que la base de datos tenga la última palabra.

Con una restricción de exclusión (`EXCLUDE`) PostgreSQL rechaza cualquier reserva activa que se cruce con otra del mismo recurso, aunque lleguen en paralelo:

```sql
-- Necesaria para combinar "=" sobre un id con "&&" sobre rangos en el mismo índice.
create extension if not exists btree_gist;

create table reservas (
  id          bigint generated always as identity primary key,
  recurso_id  bigint      not null,          -- la cancha, consola, sala…
  inicio      timestamptz not null,
  fin         timestamptz not null,
  estado      text        not null default 'PENDIENTE'
              check (estado in ('PENDIENTE', 'CONFIRMADA', 'COMPLETADA', 'CANCELADA', 'EXPIRADA')),

  constraint reservas_fin_despues_de_inicio check (fin > inicio),

  -- Bloques de 30 minutos: el inicio cae en :00 o :30 y la duración es múltiplo de 30 min.
  -- Ajusta la zona horaria a la del negocio.
  constraint reservas_bloques_30_min check (
    extract(minute from (inicio at time zone 'America/Bogota')) in (0, 30)
    and extract(second from (inicio at time zone 'America/Bogota')) = 0
    and extract(epoch from (fin - inicio))::integer % 1800 = 0
  ),

  -- Dos reservas activas del mismo recurso no pueden cruzarse.
  -- '[)' es semiabierto: 15:00-16:00 y 16:00-17:00 sí pueden coexistir.
  constraint reservas_sin_cruces exclude using gist (
    recurso_id with =,
    tstzrange(inicio, fin, '[)') with &&
  ) where (estado in ('PENDIENTE', 'CONFIRMADA', 'COMPLETADA'))
);
```

Las reservas canceladas o expiradas quedan fuera del `where`, así que liberan el bloque sin borrarlas.

## Cómo encaja con la librería

1. Valida con `SlotCalendar.check(...)` para responder con un mensaje claro (`NOT_ALIGNED`, `OUTSIDE_OPENING_HOURS`…).
2. Inserta. Si otra petición ganó la carrera, PostgreSQL lanza el error `23P01` (`exclusion_violation`) con el nombre `reservas_sin_cruces`: tradúcelo a `Violation.CONFLICT`.

```java
try {
  repositorio.guardar(reserva);
} catch (DataIntegrityViolationException e) {          // Spring; con JDBC puro, revisa SQLState "23P01"
  if (e.getMessage() != null && e.getMessage().contains("reservas_sin_cruces")) {
    throw new BookingRuleException(Violation.CONFLICT, "Ese bloque acaba de ser reservado");
  }
  throw e;
}
```

## Consultar lo ocupado de un día

```sql
select inicio, fin
from reservas
where recurso_id = :recurso
  and estado in ('PENDIENTE', 'CONFIRMADA', 'COMPLETADA')
  and tstzrange(inicio, fin, '[)') && tstzrange(:desde, :hasta, '[)');
```

Pasa esos rangos como `List<TimeRange>` a `availabilityOn(...)`.
