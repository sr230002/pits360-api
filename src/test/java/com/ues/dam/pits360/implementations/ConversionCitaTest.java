package com.ues.dam.pits360.implementations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.ues.dam.pits360.entities.Cita;
import com.ues.dam.pits360.entities.Orden;
import com.ues.dam.pits360.entities.OrdenEvento;
import com.ues.dam.pits360.entities.Servicio;
import com.ues.dam.pits360.entities.Usuario;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.CitaRepository;
import com.ues.dam.pits360.repositories.HorarioTallerRepository;
import com.ues.dam.pits360.repositories.OrdenEventoRepository;
import com.ues.dam.pits360.repositories.OrdenRepository;
import com.ues.dam.pits360.repositories.ServicioRepository;
import com.ues.dam.pits360.repositories.TallerRepository;
import com.ues.dam.pits360.repositories.UsuarioRepository;
import com.ues.dam.pits360.repositories.VehiculoRepository;

/**
 * Conversión de cita en orden: total del servicio, número correlativo, estado
 * de la cita y evento de historial. Mockito puro, sin Spring ni BD.
 */
@ExtendWith(MockitoExtension.class)
class ConversionCitaTest {

	private static final String ADMIN_EMAIL = "admin@b.com";
	private static final String CITA_ID = "c-1";
	private static final String SERVICIO_ID = "s-1";

	@Mock
	private CitaRepository citaRepository;
	@Mock
	private OrdenRepository ordenRepository;
	@Mock
	private OrdenEventoRepository ordenEventoRepository;
	@Mock
	private UsuarioRepository usuarioRepository;
	@Mock
	private VehiculoRepository vehiculoRepository;
	@Mock
	private TallerRepository tallerRepository;
	@Mock
	private ServicioRepository servicioRepository;
	@Mock
	private HorarioTallerRepository horarioTallerRepository;

	@InjectMocks
	private CitasServicesImpl service;

	private Cita cita(String estado, String servicioId) {
		return Cita.builder().id(CITA_ID).fecha("2026-12-01").hora("10:00").estado(estado)
				.vehiculoId("v-1").tallerId("t-1").usuarioId("u-1").servicioId(servicioId).build();
	}

	private void adminAutenticado() {
		when(usuarioRepository.findByEmail(ADMIN_EMAIL))
				.thenReturn(Optional.of(Usuario.builder().id("a-1").email(ADMIN_EMAIL).rol("admin").build()));
	}

	@Test
	void convierteCitaConTotalDelServicioYNumeroCorrelativo() {
		when(citaRepository.findById(CITA_ID)).thenReturn(Optional.of(cita("PROGRAMADA", SERVICIO_ID)));
		when(servicioRepository.findById(SERVICIO_ID))
				.thenReturn(Optional.of(Servicio.builder().id(SERVICIO_ID).precio(120.0).build()));
		when(ordenRepository.count()).thenReturn(4L);
		adminAutenticado();
		when(ordenRepository.save(any(Orden.class))).thenAnswer(i -> i.getArgument(0));
		when(citaRepository.save(any(Cita.class))).thenAnswer(i -> i.getArgument(0));
		when(ordenEventoRepository.save(any(OrdenEvento.class))).thenAnswer(i -> i.getArgument(0));

		Orden orden = service.convertir(CITA_ID, ADMIN_EMAIL);

		assertThat(orden.getNumero())
				.isEqualTo(String.format("ORD-%d-%04d", LocalDate.now().getYear(), 5));
		assertThat(orden.getEstado()).isEqualTo("RECIBIDA");
		assertThat(orden.getTotal()).isEqualTo(120.0);
		assertThat(orden.getUsuarioId()).isEqualTo("u-1");
		assertThat(orden.getServicioId()).isEqualTo(SERVICIO_ID);
		assertThat(orden.getCitaId()).isEqualTo(CITA_ID);
		assertThat(orden.getFecha()).isEqualTo(LocalDate.now().toString());
		assertThat(orden.getAvance()).isZero();
		assertThat(orden.getTecnicoId()).isNull();
		ArgumentCaptor<OrdenEvento> evento = ArgumentCaptor.forClass(OrdenEvento.class);
		verify(ordenEventoRepository).save(evento.capture());
		assertThat(evento.getValue().getEstado()).isEqualTo("RECIBIDA");
		assertThat(evento.getValue().getNota()).isEqualTo("Orden creada desde cita");
		assertThat(evento.getValue().getUsuarioId()).isEqualTo("a-1");
	}

	@Test
	void convierteCitaSinServicioConTotalCero() {
		when(citaRepository.findById(CITA_ID)).thenReturn(Optional.of(cita("CONFIRMADA", null)));
		when(ordenRepository.count()).thenReturn(0L);
		adminAutenticado();
		when(ordenRepository.save(any(Orden.class))).thenAnswer(i -> i.getArgument(0));
		when(citaRepository.save(any(Cita.class))).thenAnswer(i -> i.getArgument(0));
		when(ordenEventoRepository.save(any(OrdenEvento.class))).thenAnswer(i -> i.getArgument(0));

		Orden orden = service.convertir(CITA_ID, ADMIN_EMAIL);

		assertThat(orden.getTotal()).isZero();
		assertThat(orden.getServicioId()).isNull();
		assertThat(orden.getNumero())
				.isEqualTo(String.format("ORD-%d-%04d", LocalDate.now().getYear(), 1));
	}

	@Test
	void convertirCitaYaConvertidaFalla409() {
		when(citaRepository.findById(CITA_ID)).thenReturn(Optional.of(cita("CONVERTIDA", SERVICIO_ID)));

		assertThatThrownBy(() -> service.convertir(CITA_ID, ADMIN_EMAIL))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.CONFLICT));
	}

	@Test
	void convertirCitaCanceladaFalla409() {
		when(citaRepository.findById(CITA_ID)).thenReturn(Optional.of(cita("CANCELADA", SERVICIO_ID)));

		assertThatThrownBy(() -> service.convertir(CITA_ID, ADMIN_EMAIL))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.CONFLICT));
	}

	@Test
	void clienteCancelaSuCitaProgramada() {
		when(citaRepository.findById(CITA_ID)).thenReturn(Optional.of(cita("PROGRAMADA", SERVICIO_ID)));
		when(usuarioRepository.findByEmail("ana@b.com"))
				.thenReturn(Optional.of(Usuario.builder().id("u-1").email("ana@b.com").rol("cliente").build()));
		when(citaRepository.save(any(Cita.class))).thenAnswer(i -> i.getArgument(0));

		Cita resultado = service.cancelar(CITA_ID, "ana@b.com", "cliente");

		assertThat(resultado.getEstado()).isEqualTo("CANCELADA");
	}

	@Test
	void clienteNoCancelaCitaAjena() {
		when(citaRepository.findById(CITA_ID)).thenReturn(Optional.of(cita("PROGRAMADA", SERVICIO_ID)));
		when(usuarioRepository.findByEmail("otro@b.com"))
				.thenReturn(Optional.of(Usuario.builder().id("u-2").email("otro@b.com").rol("cliente").build()));

		assertThatThrownBy(() -> service.cancelar(CITA_ID, "otro@b.com", "cliente"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}
}
