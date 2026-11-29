package com.ues.dam.pits360.utilities;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.ues.dam.pits360.dtos.SlotResponse;
import com.ues.dam.pits360.entities.Cita;
import com.ues.dam.pits360.entities.HorarioTaller;

/**
 * Cálculo puro de disponibilidad: candidatos cada 30 min, citas que ocupan
 * rango (con la duración real de su servicio) y horas ya pasadas del día en
 * curso.
 */
class DisponibilidadCalculatorTest {

	/** Lunes. */
	private static final LocalDate LUNES = LocalDate.of(2026, 11, 2);
	private static final LocalDateTime ANTES_DE_ABRIR = LUNES.atStartOfDay();
	/** Sin duraciones conocidas: toda cita ocupa 60 min. */
	private static final Map<String, Integer> SIN_DURACIONES = Map.of();

	private HorarioTaller horario(int dia, String inicio, String fin, Boolean activo) {
		return HorarioTaller.builder()
				.id("h" + dia + inicio)
				.tallerId("t1")
				.diaSemana(dia)
				.horaInicio(LocalTime.parse(inicio))
				.horaFin(LocalTime.parse(fin))
				.activo(activo)
				.build();
	}

	private List<HorarioTaller> semanaLaboral() {
		List<HorarioTaller> horarios = new ArrayList<>();
		for (int dia = 1; dia <= 5; dia++) {
			horarios.add(horario(dia, "08:00", "17:00", true));
		}
		horarios.add(horario(6, "08:00", "12:00", true));
		return horarios;
	}

	private Cita cita(String hora, String estado) {
		return Cita.builder().id("c-" + hora).fecha(LUNES.toString()).hora(hora).estado(estado)
				.tallerId("t1").vehiculoId("v1").build();
	}

	private Cita cita(String hora, String estado, String servicioId) {
		return Cita.builder().id("c-" + hora).fecha(LUNES.toString()).hora(hora).estado(estado)
				.tallerId("t1").vehiculoId("v1").servicioId(servicioId).build();
	}

	private SlotResponse slot(List<SlotResponse> slots, String hora) {
		return slots.stream().filter(s -> s.hora().equals(hora)).findFirst().orElseThrow();
	}

	@Test
	void laborableDeOchoADiecisieteConServicioDe60Da17Slots() {
		List<SlotResponse> slots = DisponibilidadCalculator.calcular(semanaLaboral(), List.of(),
				SIN_DURACIONES, 60, LUNES, ANTES_DE_ABRIR);

		assertThat(slots).hasSize(17);
		assertThat(slots.get(0).hora()).isEqualTo("08:00");
		assertThat(slots.get(slots.size() - 1).hora()).isEqualTo("16:00");
		assertThat(slots).allMatch(SlotResponse::disponible);
	}

	@Test
	void citaDeNueveADiezOcupaLosDosSlotsQueSolapan() {
		List<SlotResponse> slots = DisponibilidadCalculator.calcular(semanaLaboral(),
				List.of(cita("09:00", "PROGRAMADA")), SIN_DURACIONES, 60, LUNES, ANTES_DE_ABRIR);

		assertThat(slot(slots, "09:00").disponible()).isFalse();
		assertThat(slot(slots, "09:30").disponible()).isFalse();
		// El slot de 08:30 dura hasta 09:30: también solapa con la cita.
		assertThat(slot(slots, "08:30").disponible()).isFalse();
		assertThat(slot(slots, "08:00").disponible()).isTrue();
		assertThat(slot(slots, "10:00").disponible()).isTrue();
	}

	@Test
	void citaConServicioDe180BloqueaTresHoras() {
		List<SlotResponse> slots = DisponibilidadCalculator.calcular(semanaLaboral(),
				List.of(cita("09:00", "PROGRAMADA", "s-180")), Map.of("s-180", 180), 60, LUNES,
				ANTES_DE_ABRIR);

		assertThat(slot(slots, "08:30").disponible()).isFalse();
		assertThat(slot(slots, "09:00").disponible()).isFalse();
		assertThat(slot(slots, "10:00").disponible()).isFalse();
		assertThat(slot(slots, "11:00").disponible()).isFalse();
		assertThat(slot(slots, "11:30").disponible()).isFalse();
		assertThat(slot(slots, "12:00").disponible()).isTrue();
	}

	@Test
	void citaConServicioDesconocidoOcupa60() {
		List<SlotResponse> slots = DisponibilidadCalculator.calcular(semanaLaboral(),
				List.of(cita("09:00", "PROGRAMADA", "s-otro")), Map.of("s-180", 180), 60, LUNES,
				ANTES_DE_ABRIR);

		assertThat(slot(slots, "09:00").disponible()).isFalse();
		assertThat(slot(slots, "10:00").disponible()).isTrue();
	}

	@Test
	void citaConfirmadaTambienOcupa() {
		List<SlotResponse> slots = DisponibilidadCalculator.calcular(semanaLaboral(),
				List.of(cita("14:00", "CONFIRMADA")), SIN_DURACIONES, 60, LUNES, ANTES_DE_ABRIR);

		assertThat(slot(slots, "14:00").disponible()).isFalse();
		assertThat(slot(slots, "14:30").disponible()).isFalse();
	}

	@Test
	void citaCanceladaNoOcupa() {
		List<SlotResponse> slots = DisponibilidadCalculator.calcular(semanaLaboral(),
				List.of(cita("09:00", "CANCELADA")), SIN_DURACIONES, 60, LUNES, ANTES_DE_ABRIR);

		assertThat(slots).allMatch(SlotResponse::disponible);
	}

	@Test
	void sabadoDeOchoADoceCon60DaSieteSlots() {
		LocalDate sabado = LUNES.plusDays(5);

		List<SlotResponse> slots = DisponibilidadCalculator.calcular(semanaLaboral(), List.of(),
				SIN_DURACIONES, 60, sabado, sabado.atStartOfDay());

		assertThat(slots).hasSize(7);
		assertThat(slots.get(0).hora()).isEqualTo("08:00");
		assertThat(slots.get(slots.size() - 1).hora()).isEqualTo("11:00");
	}

	@Test
	void domingoSinHorarioDaListaVacia() {
		LocalDate domingo = LUNES.plusDays(6);

		List<SlotResponse> slots = DisponibilidadCalculator.calcular(semanaLaboral(), List.of(),
				SIN_DURACIONES, 60, domingo, domingo.atStartOfDay());

		assertThat(slots).isEmpty();
	}

	@Test
	void horarioInactivoSeIgnora() {
		List<HorarioTaller> horarios = List.of(horario(1, "08:00", "17:00", false));

		List<SlotResponse> slots = DisponibilidadCalculator.calcular(horarios, List.of(), SIN_DURACIONES,
				60, LUNES, ANTES_DE_ABRIR);

		assertThat(slots).isEmpty();
	}

	@Test
	void duracionDe180TerminaEnLasCatorce() {
		List<SlotResponse> slots = DisponibilidadCalculator.calcular(semanaLaboral(), List.of(),
				SIN_DURACIONES, 180, LUNES, ANTES_DE_ABRIR);

		assertThat(slots).hasSize(13);
		assertThat(slots.get(slots.size() - 1).hora()).isEqualTo("14:00");
	}

	@Test
	void hoyConHoraPasadaMarcaNoDisponible() {
		List<SlotResponse> slots = DisponibilidadCalculator.calcular(semanaLaboral(), List.of(),
				SIN_DURACIONES, 60, LUNES, LUNES.atTime(10, 15));

		assertThat(slot(slots, "08:00").disponible()).isFalse();
		assertThat(slot(slots, "10:00").disponible()).isFalse();
		assertThat(slot(slots, "10:30").disponible()).isTrue();
		assertThat(slot(slots, "11:00").disponible()).isTrue();
	}

	@Test
	void otroDiaNoFiltraPorHoraActual() {
		LocalDate martes = LUNES.plusDays(1);

		List<SlotResponse> slots = DisponibilidadCalculator.calcular(semanaLaboral(), List.of(),
				SIN_DURACIONES, 60, martes, LUNES.atTime(23, 0));

		assertThat(slots).hasSize(17);
		assertThat(slots).allMatch(SlotResponse::disponible);
	}

	@Test
	void sinHorariosNiFechaDevuelveListaVacia() {
		assertThat(DisponibilidadCalculator.calcular(null, List.of(), SIN_DURACIONES, 60, LUNES,
				ANTES_DE_ABRIR)).isEmpty();
		assertThat(DisponibilidadCalculator.calcular(semanaLaboral(), List.of(), SIN_DURACIONES, 60, null,
				ANTES_DE_ABRIR)).isEmpty();
	}
}
