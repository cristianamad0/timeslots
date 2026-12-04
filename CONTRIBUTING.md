# Cómo contribuir

¡Gracias por querer ayudar! Toda contribución sirve: reportar un error, mejorar la documentación o enviar código.

## Reportar un problema

Abre un [issue](https://github.com/cristianamad0/timeslots/issues) con:

- qué hiciste (idealmente un fragmento de código corto),
- qué esperabas que pasara,
- qué pasó en realidad, y la versión de la librería y de Java.

## Enviar cambios

1. Haz un fork y crea una rama: `git checkout -b mi-cambio`.
2. Asegúrate de que todo compile y pase: `mvn verify` (Java 17 o superior).
3. Agrega pruebas para lo que cambies.
4. Abre un pull request explicando qué cambia y por qué.

Reglas de la casa:

- Sin dependencias nuevas en tiempo de ejecución, salvo que se discuta antes en un issue.
- Todo lo público lleva Javadoc.
- Compatible con Java 17.

## Buenas primeras contribuciones

Busca los issues con la etiqueta `good first issue`.

---

# Contributing (English)

Issues and pull requests are welcome in English or Spanish. Run `mvn verify` before opening a pull request, add tests for your change, and keep the library free of runtime dependencies.
