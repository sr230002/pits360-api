package com.ues.dam.pits360.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.ues.dam.pits360.dtos.SlotResponse;
import com.ues.dam.pits360.entities.Cita;
import com.ues.dam.pits360.entities.HorarioTaller;
import com.ues.dam.pits360.entities.Servicio;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.CitaRepository;
import com.ues.dam.pits360.repositories.HorarioTallerRepository;
import com.ues.dam.pits360.repositories.ServicioRepository;
import com.ues.dam.pits360.repositories.TallerRepository;

/**
 * Endpoint de disponibilidad: validación de fecha, taller y servicio, y uso de
 * la duración del servicio pedido.
 */
@ExtendWith(MockitoExtension.class)
class DisponibilidadControllerTest {

	private static final String TALLER_ID = "taller-1";
	/** Fecha futura fija: ningún slot cae en el pasado. */
	private static final String FECHA = "2030-01-08";

	@Mock
	private TallerRepository tallerRepository;
	@Mock
	private ServicioRepository servicioRepository;
	@Mock
	private CitaRepository citaRepository;
	@Mock
	private HorarioTallerRepository horarioTallerRepository;

	@InjectMocks
	private DisponibilidadController controller;

	private Servicio servicio(String tallerId, Integer duracion) {
		return Servicio.builder().id("s1").nombre("Cambio de aceite").descripcion("d").precio(30.0)
				.duracion(duracion).tallerId(tallerId).activo(true).build();
	}

	private Servicio servicio(String id, String tallerId, Integer duracion) {
		return Servicio.builder().id(id).nombre("Frenos").descripcion("d").precio(120.0)
				.duracion(duracion).tallerId(tallerId).activo(true).build();
	}

	private Cita cita(String hora, String servicioId) {
		return Cita.builder().id("c-" + hora).fecha(FECHA).hora(hora).estado("PROGRAMADA")
				.tallerId(TALLER_ID).servicioId(servicioId).build();
	}

	private SlotResponse slot(List<SlotResponse> slots, String hora) {
		return slots.stream().filter(s -> s.hora().equals(hora)).findFirst().orElseThrow();
	}

	private void horarioDelDia() {
		int dia = LocalDate.parse(FECHA).getDayOfWeek().getValue();
		HorarioTaller horario = HorarioTaller.builder().id("h1").tallerId(TALLER_ID).diaSemana(dia)
				.horaInicio(LocalTime.of(8, 0)).horaFin(LocalTime.of(17, 0)).activo(true).build();
		when(horarioTallerRepository.findByTallerIdAndActivoTrueOrderByDiaSemanaAscHoraInicioAsc(TALLER_ID))
				.thenReturn(List.of(horario));
		when(citaRepository.findByTallerIdAndFecha(TALLER_ID, FECHA)).thenReturn(List.of());
	}

	@Test
	void fechaInvalidaDevuelve400() {
		assertThatThrownBy(() -> controller.disponibilidad(TALLER_ID, "2026/11/02", null))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void fechaAusenteDevuelve400() {
		assertThatThrownBy(() -> controller.disponibilidad(TALLER_ID, null, null))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void tallerInexistenteDevuelve404() {
		when(tallerRepository.existsById(TALLER_ID)).thenReturn(false);

		assertThatThrownBy(() -> controller.disponibilidad(TALLER_ID, FECHA, null))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
	}

	@Test
	void servicioInexistenteDevuelve404() {
		when(tallerRepository.existsById(TALLER_ID)).thenReturn(true);
		when(servicioRepository.findById("s1")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> controller.disponibilidad(TALLER_ID, FECHA, "s1"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
	}

	@Test
	void servicioDeOtroTallerDevuelve400() {
		when(tallerRepository.existsById(TALLER_ID)).thenReturn(true);
		when(servicioRepository.findById("s1")).thenReturn(Optional.of(servicio("otro-taller", 60)));

		assertThatThrownBy(() -> controller.disponibilidad(TALLER_ID, FECHA, "s1"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void sinServicioUsaDuracionDe60() {
		when(tallerRepository.existsById(TALLER_ID)).thenReturn(true);
		horarioDelDia();

		List<SlotResponse> slots = controller.disponibilidad(TALLER_ID, FECHA, null);

		assertThat(slots).hasSize(17);
		assertThat(slots.get(slots.size() - 1).hora()).isEqualTo("16:00");
	}

	@Test
	void conServicioUsaSuDuracion() {
		when(tallerRepository.existsById(TALLER_ID)).thenReturn(true);
		when(servicioRepository.findById("s1")).thenReturn(Optional.of(servicio(TALLER_ID, 120)));
		horarioDelDia();

		List<SlotResponse> slots = controller.disponibilidad(TALLER_ID, FECHA, "s1");

		assertThat(slots).hasSize(15);
		assertThat(slots.get(slots.size() - 1).hora()).isEqualTo("15:00");
	}

	@Test
	void citaDe180OcupaTresHoras() {
		when(tallerRepository.existsById(TALLER_ID)).thenReturn(true);
		horarioDelDia();
		when(citaRepository.findByTallerIdAndFecha(TALLER_ID, FECHA))
				.thenReturn(List.of(cita("09:00", "s-180")));
		when(servicioRepository.findAllById(anyIterable()))
				.thenReturn(List.of(servicio("s-180", TALLER_ID, 180)));

		List<SlotResponse> slots = controller.disponibilidad(TALLER_ID, FECHA, null);

		assertThat(slot(slots, "09:00").disponible()).isFalse();
		assertThat(slot(slots, "10:00").disponible()).isFalse();
		assertThat(slot(slots, "11:30").disponible()).isFalse();
		assertThat(slot(slots, "12:00").disponible()).isTrue();
	}

	@Test
	void servicioSinDuracionUsa60() {
		when(tallerRepository.existsById(TALLER_ID)).thenReturn(true);
		when(servicioRepository.findById("s1")).thenReturn(Optional.of(servicio(TALLER_ID, null)));
		when(horarioTallerRepository.findByTallerIdAndActivoTrueOrderByDiaSemanaAscHoraInicioAsc(TALLER_ID))
				.thenReturn(List.of());
		when(citaRepository.findByTallerIdAndFecha(TALLER_ID, FECHA)).thenReturn(List.of());

		assertThat(controller.disponibilidad(TALLER_ID, FECHA, "s1")).isEmpty();
	}
}
