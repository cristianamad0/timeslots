package io.github.cristianamad0.timeslots;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

/**
 * Pruebas de propiedades: horarios, largos de cupo y reservas generados al azar, con una semilla
 * fija para que cualquier falla se pueda repetir.
 */
class PropiedadesTest {

  private static final long SEMILLA = 20261218L;
  private static final int CASOS = 500;
  private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
  private static final int[] LARGOS = {5, 10, 15, 20, 30, 45, 60, 90, 120};

  private static SlotCalendar calendario(SplittableRandom azar) {
    OpeningHours.Builder horario = OpeningHours.builder(BOGOTA);
    for (DayOfWeek dia : DayOfWeek.values()) {
      if (azar.nextInt(5) == 0) {
        continue;
      }
      int abre = azar.nextInt(5 * 60, 12 * 60);
      int cierra = abre + azar.nextInt(60, 10 * 60);
      horario.open(dia, LocalTime.of(abre / 60, abre % 60), LocalTime.of(Math.min(cierra, 23 * 60 + 59) / 60, Math.min(cierra, 23 * 60 + 59) % 60));
    }
    return SlotCalendar.of(horario.build(), Duration.ofMinutes(LARGOS[azar.nextInt(LARGOS.length)]));
  }

  private static LocalDate dia(SplittableRandom azar) {
    return LocalDate.of(2026, 1, 1).plusDays(azar.nextInt(3 * 365));
  }

  @Test
  void losCuposEstanAlineadosOrdenadosYDentroDelHorario() {
    SplittableRandom azar = new SplittableRandom(SEMILLA);
    for (int i = 0; i < CASOS; i++) {
      SlotCalendar cal = calendario(azar);
      LocalDate fecha = dia(azar);
      List<TimeRange> cupos = cal.slotsOn(fecha);
      for (int c = 0; c < cupos.size(); c++) {
        TimeRange cupo = cupos.get(c);
        String caso = fecha + " " + cupo + " cada " + cal.slotLength();
        assertEquals(cal.slotLength(), cupo.duration(), caso);
        assertTrue(cal.isAligned(cupo.start()), caso);
        assertTrue(cal.openingHours().covers(cupo), caso);
        if (c > 0) {
          assertFalse(cupos.get(c - 1).overlaps(cupo), caso);
          assertTrue(cupos.get(c - 1).end().compareTo(cupo.start()) <= 0, caso);
        }
      }
    }
  }

  @Test
  void loQueSeMuestraLibreSeAceptaYLoOcupadoNo() {
    SplittableRandom azar = new SplittableRandom(SEMILLA + 1);
    for (int i = 0; i < CASOS; i++) {
      SlotCalendar cal = calendario(azar);
      LocalDate fecha = dia(azar);
      List<TimeRange> cupos = cal.slotsOn(fecha);
      List<TimeRange> ocupados = new ArrayList<>();
      for (TimeRange cupo : cupos) {
        if (azar.nextInt(3) == 0) {
          ocupados.add(cupo);
        }
      }
      Instant ahora = fecha.atStartOfDay(BOGOTA).toInstant().plusSeconds(azar.nextInt(-86_400, 86_400));
      for (Slot cupo : cal.availabilityOn(fecha, ocupados, ahora)) {
        Optional<Violation> resultado = cal.check(cupo.range(), ahora, ocupados);
        String caso = fecha + " " + cupo + " ahora " + ahora;
        switch (cupo.status()) {
          case AVAILABLE -> assertEquals(Optional.empty(), resultado, caso);
          case BOOKED -> assertTrue(resultado.isPresent(), caso);
          case PAST -> assertEquals(Optional.of(Violation.ALREADY_STARTED), resultado, caso);
          default -> throw new AssertionError("estado inesperado en " + caso);
        }
      }
    }
  }

  @Test
  void nuncaSeAceptanDosReservasQueSeCrucen() {
    SplittableRandom azar = new SplittableRandom(SEMILLA + 2);
    for (int i = 0; i < CASOS; i++) {
      SlotCalendar cal = calendario(azar);
      LocalDate fecha = dia(azar);
      Instant ahora = fecha.minusDays(1).atStartOfDay(BOGOTA).toInstant();
      Instant medianoche = fecha.atStartOfDay(BOGOTA).toInstant();
      List<TimeRange> aceptadas = new ArrayList<>();
      for (int intento = 0; intento < 60; intento++) {
        Instant inicio = medianoche.plus(Duration.ofMinutes(5L * azar.nextInt(0, 288)));
        TimeRange pedido = TimeRange.of(inicio, Duration.ofMinutes(5L * azar.nextInt(1, 48)));
        if (cal.check(pedido, ahora, aceptadas).isEmpty()) {
          aceptadas.add(pedido);
        }
      }
      for (int a = 0; a < aceptadas.size(); a++) {
        TimeRange una = aceptadas.get(a);
        assertTrue(cal.openingHours().covers(una), una::toString);
        assertTrue(cal.isAligned(una.start()), una::toString);
        for (int b = a + 1; b < aceptadas.size(); b++) {
          TimeRange otra = aceptadas.get(b);
          assertFalse(una.overlaps(otra), () -> una + " se cruza con " + otra);
        }
      }
    }
  }
}
