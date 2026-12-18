# Changelog

## Sin publicar

- Pruebas de propiedades con miles de casos al azar y semilla fija, piso de cobertura que hace fallar el build si baja, y una tabla de promesas y cómo se comprueban en el README. No cambia el código publicado.

## 0.2.0

- Bloques apartados mientras el cliente paga: `Hold` y `HoldPolicy` (ventana de pago y margen antes del inicio).
- `SlotCalendar.availabilityOn(fecha, reservas, apartados, ahora)` con el estado nuevo `HELD`.
- `SlotCalendar.check(...)` y `validate(...)` con apartados: devuelven `Violation.ON_HOLD`.
- `SlotCalendar.checkConfirmation(...)`: decide si un pago, a tiempo o tarde, puede confirmar el apartado.
- Los métodos de 0.1.0 no cambian. Ojo si usas `switch` sobre `Slot.Status` o `Violation` sin `default`: hay valores nuevos.

## 0.1.0

Primera versión.

- `OpeningHours`: horario semanal con varias franjas, franjas que pasan de medianoche, horarios por fecha y reglas de cierre.
- `SlotCalendar`: bloques del día, disponibilidad y validación de reservas (alineación, duración, mínimo y máximo de bloques, anticipación mínima, horizonte, horario y cruces).
- `TimeRanges`: cruces, unión y espacios libres.
- Guía de PostgreSQL con restricción `EXCLUDE` contra dobles reservas.
