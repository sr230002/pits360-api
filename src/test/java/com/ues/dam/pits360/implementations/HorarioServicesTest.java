package com.ues.dam.pits360.implementations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.when;

import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.ues.dam.pits360.dtos.HorarioRequest;
import com.ues.dam.pits360.entities.HorarioTaller;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.HorarioTallerRepository;
import com.ues.dam.pits360.repositories.TallerRepository;

/**
 * Reemplazo del horario del taller: validación de días, horas y solapes, ids
 * nuevos y activo por defecto.
 */
@ExtendWith(MockitoExtension.class)
class HorarioServicesTest {

	private static final String TALLER_ID = "taller-1";

	@Mock
	private HorarioTallerRepository horarioTallerRepository;
	@Mock
	private TallerRepository tallerRepository;

	@InjectMocks
	private HorarioServicesImpl service;

	private HorarioRequest fila(Integer dia, String inicio, String fin, Boolean activo) {
		return new HorarioRequest(dia, inicio, fin, activo);
	}

	private void tallerExiste() {
		when(tallerRepository.existsById(TALLER_ID)).thenReturn(true);
	}

	private void guardaTodo() {
		when(horarioTallerRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));
	}

	private void assertBadRequest(Throwable e) {
		assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
	}

	@Test
	void listarDevuelveLosHorariosDelTaller() {
		when(tallerRepository.existsById(TALLER_ID)).thenReturn(true);
		HorarioTaller guardado = HorarioTaller.builder().id("h1").tallerId(TALLER_ID).diaSemana(1)
				.horaInicio(LocalTime.of(8, 0)).horaFin(LocalTime.of(17, 0)).activo(true).build();
		when(horarioTallerRepository.findByTallerIdOrderByDiaSemanaAscHoraInicioAsc(TALLER_ID))
				.thenReturn(List.of(guardado));

		List<HorarioTaller> res = service.listar(TALLER_ID);

		assertThat(res).hasSize(1);
		assertThat(res.get(0).getDiaSemana()).isEqualTo(1);
	}

	@Test
	void listarTallerInexistenteDevuelve404() {
		when(tallerRepository.existsById(TALLER_ID)).thenReturn(false);

		assertThatThrownBy(() -> service.listar(TALLER_ID))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
	}

	@Test
	void reemplazaListaValidaConIdsNuevosYActivoPorDefecto() {
		tallerExiste();
		guardaTodo();

		List<HorarioTaller> res = service.reemplazar(TALLER_ID, List.of(
				fila(1, "08:00", "12:00", null),
				fila(1, "13:00", "17:00", false)));

		assertThat(res).hasSize(2);
		assertThat(res.get(0).getId()).isNotBlank();
		assertThatCode(() -> UUID.fromString(res.get(0).getId())).doesNotThrowAnyException();
		assertThat(res.get(0).getId()).isNotEqualTo(res.get(1).getId());
		assertThat(res.get(0).getActivo()).isTrue();
		assertThat(res.get(1).getActivo()).isFalse();
		assertThat(res.get(0).getTallerId()).isEqualTo(TALLER_ID);
		assertThat(res.get(0).getHoraInicio()).isEqualTo(LocalTime.of(8, 0));
		assertThat(res.get(0).getHoraFin()).isEqualTo(LocalTime.of(12, 0));
		verify(horarioTallerRepository).deleteByTallerId(TALLER_ID);
		verify(horarioTallerRepository).saveAll(anyList());
	}

	@Test
	void borraYHaceFlushAntesDeInsertar() {
		tallerExiste();
		guardaTodo();

		service.reemplazar(TALLER_ID, List.of(fila(1, "08:00", "12:00", true)));

		InOrder orden = inOrder(horarioTallerRepository);
		orden.verify(horarioTallerRepository).deleteByTallerId(TALLER_ID);
		orden.verify(horarioTallerRepository).flush();
		orden.verify(horarioTallerRepository).saveAll(anyList());
	}

	@Test
	void listaVaciaBorraElHorarioDelTaller() {
		tallerExiste();
		when(horarioTallerRepository.saveAll(anyList())).thenReturn(List.of());

		List<HorarioTaller> res = service.reemplazar(TALLER_ID, List.of());

		assertThat(res).isEmpty();
		verify(horarioTallerRepository).deleteByTallerId(TALLER_ID);
	}

	@Test
	void diaFueraDeRangoDevuelve400() {
		tallerExiste();

		assertThatThrownBy(() -> service.reemplazar(TALLER_ID, List.of(fila(0, "08:00", "12:00", true))))
				.isInstanceOf(ApiException.class)
				.satisfies(this::assertBadRequest);
		assertThatThrownBy(() -> service.reemplazar(TALLER_ID, List.of(fila(8, "08:00", "12:00", true))))
				.isInstanceOf(ApiException.class)
				.satisfies(this::assertBadRequest);
		verify(horarioTallerRepository, never()).deleteByTallerId(anyString());
	}

	@Test
	void diaNuloDevuelve400() {
		tallerExiste();

		assertThatThrownBy(() -> service.reemplazar(TALLER_ID, List.of(fila(null, "08:00", "12:00", true))))
				.isInstanceOf(ApiException.class)
				.satisfies(this::assertBadRequest);
	}

	@Test
	void horaFinNoPosteriorAlInicioDevuelve400() {
		tallerExiste();

		assertThatThrownBy(() -> service.reemplazar(TALLER_ID, List.of(fila(1, "12:00", "12:00", true))))
				.isInstanceOf(ApiException.class)
				.satisfies(this::assertBadRequest);
		assertThatThrownBy(() -> service.reemplazar(TALLER_ID, List.of(fila(1, "17:00", "08:00", true))))
				.isInstanceOf(ApiException.class)
				.satisfies(this::assertBadRequest);
	}

	@Test
	void formatoDeHoraInvalidoDevuelve400() {
		tallerExiste();

		assertThatThrownBy(() -> service.reemplazar(TALLER_ID, List.of(fila(1, "8:00", "12:00", true))))
				.isInstanceOf(ApiException.class)
				.satisfies(this::assertBadRequest);
		assertThatThrownBy(() -> service.reemplazar(TALLER_ID, List.of(fila(1, "08:00", "25:00", true))))
				.isInstanceOf(ApiException.class)
				.satisfies(this::assertBadRequest);
		assertThatThrownBy(() -> service.reemplazar(TALLER_ID, List.of(fila(1, null, "12:00", true))))
				.isInstanceOf(ApiException.class)
				.satisfies(this::assertBadRequest);
	}

	@Test
	void solapeDelMismoDiaDevuelve400() {
		tallerExiste();

		assertThatThrownBy(() -> service.reemplazar(TALLER_ID, List.of(
				fila(1, "08:00", "12:00", true),
				fila(1, "11:00", "15:00", true))))
				.isInstanceOf(ApiException.class)
				.satisfies(this::assertBadRequest);
		verify(horarioTallerRepository, never()).deleteByTallerId(anyString());
	}

	@Test
	void franjasContiguasDelMismoDiaSonValidas() {
		tallerExiste();
		guardaTodo();

		List<HorarioTaller> res = service.reemplazar(TALLER_ID, List.of(
				fila(1, "08:00", "12:00", true),
				fila(1, "12:00", "17:00", true)));

		assertThat(res).hasSize(2);
	}

	@Test
	void solapeEnDiasDistintosEsValido() {
		tallerExiste();
		guardaTodo();

		List<HorarioTaller> res = service.reemplazar(TALLER_ID, List.of(
				fila(1, "08:00", "12:00", true),
				fila(2, "08:00", "12:00", true)));

		assertThat(res).hasSize(2);
	}

	@Test
	void tallerInexistenteDevuelve404() {
		when(tallerRepository.existsById(TALLER_ID)).thenReturn(false);

		assertThatThrownBy(() -> service.reemplazar(TALLER_ID, List.of(fila(1, "08:00", "12:00", true))))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
		verify(horarioTallerRepository, never()).saveAll(any());
	}
}
