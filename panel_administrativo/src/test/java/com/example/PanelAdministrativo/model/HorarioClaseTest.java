package com.example.PanelAdministrativo.model;

import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas unitarias de detección de empalmes en {@link HorarioClase}.
 */
class HorarioClaseTest {

    @Test
    void detectaTraslapeParcialYContencionEnMismoDia() {
        HorarioClase bloqueBase = horario(Dia.LUNES, 10, 0, 12, 0);
        HorarioClase traslapeParcial = horario(Dia.LUNES, 11, 0, 13, 0);
        HorarioClase contenido = horario(Dia.LUNES, 10, 30, 11, 30);
        HorarioClase identico = horario(Dia.LUNES, 10, 0, 12, 0);

        assertTrue(bloqueBase.seEmpalmaCon(traslapeParcial));
        assertTrue(traslapeParcial.seEmpalmaCon(bloqueBase));
        assertTrue(bloqueBase.seEmpalmaCon(contenido));
        assertTrue(bloqueBase.seEmpalmaCon(identico));
    }

    @Test
    void permiteBloquesContiguosYDisjuntosEnMismoDia() {
        HorarioClase primero = horario(Dia.MIERCOLES, 10, 0, 12, 0);
        HorarioClase contiguo = horario(Dia.MIERCOLES, 12, 0, 14, 0);
        HorarioClase disjunto = horario(Dia.MIERCOLES, 14, 0, 16, 0);

        assertFalse(primero.seEmpalmaCon(contiguo));
        assertFalse(contiguo.seEmpalmaCon(primero));
        assertFalse(primero.seEmpalmaCon(disjunto));
    }

    @Test
    void permiteMismoHorarioEnDiasDiferentesYResisteNulos() {
        HorarioClase lunes = horario(Dia.LUNES, 10, 0, 12, 0);
        HorarioClase martes = horario(Dia.MARTES, 10, 0, 12, 0);
        HorarioClase sinDia = new HorarioClase(1L, LocalTime.of(10, 0), LocalTime.of(12, 0), null, "A1", null);

        assertFalse(lunes.seEmpalmaCon(martes));
        assertFalse(lunes.seEmpalmaCon(null));
        assertFalse(lunes.seEmpalmaCon(sinDia));
        assertFalse(sinDia.seEmpalmaCon(lunes));
    }

    private HorarioClase horario(Dia dia, int horaInicio, int minInicio, int horaFin, int minFin) {
        return new HorarioClase(
                null,
                LocalTime.of(horaInicio, minInicio),
                LocalTime.of(horaFin, minFin),
                dia,
                "Aula 101",
                null
        );
    }
}
