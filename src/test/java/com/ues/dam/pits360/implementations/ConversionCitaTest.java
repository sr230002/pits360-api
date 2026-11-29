package com.ues.dam.pits360.implementations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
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
	private static final String TECNICO_ID = "t-1";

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

	/** Técnico del mismo taller de la cita ({@code t-1}). */
	private void tecnicoDelTaller() {
		when(usuarioRepository.findById(TECNICO_ID)).thenReturn(Optional.of(Usuario.builder()
				.id(TECNICO_ID).email("tec@b.com").rol("tecnico").tallerId("t-1").build()));
	}

	@Test
	void convierteCitaConTecnicoTotalDelServicioYNumeroCorrelativo() {
		when(citaRepository.findById(CITA_ID)).thenReturn(Optional.of(cita("PROGRAMADA", SERVICIO_ID)));
		when(servicioRepository.findById(SERVICIO_ID))
				.thenReturn(Optional.of(Servicio.builder().id(SERVICIO_ID).precio(120.0).build()));
		when(ordenRepository.maxSecuencial(anyString())).thenReturn(4);
		adminAutenticado();
		tecnicoDelTaller();
		when(ordenRepository.save(any(Orden.class))).thenAnswer(i -> i.getArgument(0));
		when(citaRepository.save(any(Cita.class))).thenAnswer(i -> i.getArgument(0));
		when(ordenEventoRepository.save(any(OrdenEvento.class))).thenAnswer(i -> i.getArgument(0));

		Orden orden = service.convertir(CITA_ID, TECNICO_ID, ADMIN_EMAIL);

		assertThat(orden.getNumero())
				.isEqualTo(String.format("ORD-%d-%04d", LocalDate.now().getYear(), 5));
		assertThat(orden.getEstado()).isEqualTo("ASIGNADA");
		assertThat(orden.getTotal()).isEqualTo(120.0);
		assertThat(orden.getUsuarioId()).isEqualTo("u-1");
		assertThat(orden.getServicioId()).isEqualTo(SERVICIO_ID);
		assertThat(orden.getCitaId()).isEqualTo(CITA_ID);
		assertThat(orden.getFecha()).isEqualTo(LocalDate.now().toString());
		assertThat(orden.getAvance()).isEqualTo(10);
		assertThat(orden.getTecnicoId()).isEqualTo(TECNICO_ID);
		ArgumentCaptor<OrdenEvento> eventos = ArgumentCaptor.forClass(OrdenEvento.class);
		verify(ordenEventoRepository, times(2)).save(eventos.capture());
		assertThat(eventos.getAllValues().get(0).getEstado()).isEqualTo("RECIBIDA");
		assertThat(eventos.getAllValues().get(0).getNota()).isEqualTo("Orden creada desde cita");
		assertThat(eventos.getAllValues().get(1).getEstado()).isEqualTo("ASIGNADA");
		assertThat(eventos.getAllValues().get(1).getNota()).isEqualTo("Técnico asignado");
		assertThat(eventos.getAllValues().get(1).getUsuarioId()).isEqualTo("a-1");
	}

	@Test
	void convertirSinTecnicoDevuelve400() {
		when(citaRepository.findById(CITA_ID)).thenReturn(Optional.of(cita("PROGRAMADA", SERVICIO_ID)));
		adminAutenticado();

		assertThatThrownBy(() -> service.convertir(CITA_ID, " ", ADMIN_EMAIL))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void convertirConTecnicoDeOtroTallerDevuelve409() {
		when(citaRepository.findById(CITA_ID)).thenReturn(Optional.of(cita("PROGRAMADA", SERVICIO_ID)));
		adminAutenticado();
		when(usuarioRepository.findById(TECNICO_ID)).thenReturn(Optional.of(Usuario.builder()
				.id(TECNICO_ID).nombre("Otro").email("otro@b.com").rol("tecnico")
				.tallerId("t-2").build()));

		assertThatThrownBy(() -> service.convertir(CITA_ID, TECNICO_ID, ADMIN_EMAIL))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.CONFLICT));
	}

	@Test
	void convertirCitaSinServicioConTotalCero() {
		when(citaRepository.findById(CITA_ID)).thenReturn(Optional.of(cita("CONFIRMADA", null)));
		when(ordenRepository.maxSecuencial(anyString())).thenReturn(0);
		adminAutenticado();
		tecnicoDelTaller();
		when(ordenRepository.save(any(Orden.class))).thenAnswer(i -> i.getArgument(0));
		when(citaRepository.save(any(Cita.class))).thenAnswer(i -> i.getArgument(0));
		when(ordenEventoRepository.save(any(OrdenEvento.class))).thenAnswer(i -> i.getArgument(0));

		Orden orden = service.convertir(CITA_ID, TECNICO_ID, ADMIN_EMAIL);

		assertThat(orden.getTotal()).isZero();
		assertThat(orden.getServicioId()).isNull();
		assertThat(orden.getNumero())
				.isEqualTo(String.format("ORD-%d-%04d", LocalDate.now().getYear(), 1));
	}

	@Test
	void conversionSeguidasNoRepitenNumero() {
		when(citaRepository.findById(CITA_ID)).thenReturn(Optional.of(cita("PROGRAMADA", SERVICIO_ID)));
		when(citaRepository.findById("c-2")).thenReturn(Optional.of(Cita.builder().id("c-2")
				.fecha("2026-12-01").hora("11:00").estado("CONFIRMADA").vehiculoId("v-1")
				.tallerId("t-1").usuarioId("u-1").servicioId(SERVICIO_ID).build()));
		when(servicioRepository.findById(SERVICIO_ID))
				.thenReturn(Optional.of(Servicio.builder().id(SERVICIO_ID).precio(10.0).build()));
		// El maximo avanza con cada conversion, como en la BD real.
		when(ordenRepository.maxSecuencial(anyString())).thenReturn(10, 11);
		adminAutenticado();
		tecnicoDelTaller();
		when(ordenRepository.save(any(Orden.class))).thenAnswer(i -> i.getArgument(0));
		when(citaRepository.save(any(Cita.class))).thenAnswer(i -> i.getArgument(0));
		when(ordenEventoRepository.save(any(OrdenEvento.class))).thenAnswer(i -> i.getArgument(0));

		int anio = LocalDate.now().getYear();
		Orden primera = service.convertir(CITA_ID, TECNICO_ID, ADMIN_EMAIL);
		Orden segunda = service.convertir("c-2", TECNICO_ID, ADMIN_EMAIL);

		assertThat(primera.getNumero()).isEqualTo(String.format("ORD-%d-%04d", anio, 11));
		assertThat(segunda.getNumero()).isEqualTo(String.format("ORD-%d-%04d", anio, 12));
		assertThat(primera.getNumero()).isNotEqualTo(segunda.getNumero());
		verify(ordenRepository, times(2)).bloquearNumeracion();
	}

	@Test
	void convertirCitaYaConvertidaFalla409() {
		when(citaRepository.findById(CITA_ID)).thenReturn(Optional.of(cita("CONVERTIDA", SERVICIO_ID)));

		assertThatThrownBy(() -> service.convertir(CITA_ID, TECNICO_ID, ADMIN_EMAIL))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.CONFLICT));
	}

	@Test
	void convertirCitaCanceladaFalla409() {
		when(citaRepository.findById(CITA_ID)).thenReturn(Optional.of(cita("CANCELADA", SERVICIO_ID)));

		assertThatThrownBy(() -> service.convertir(CITA_ID, TECNICO_ID, ADMIN_EMAIL))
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
