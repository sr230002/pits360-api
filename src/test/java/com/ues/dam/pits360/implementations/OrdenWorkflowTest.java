package com.ues.dam.pits360.implementations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.ues.dam.pits360.entities.Orden;
import com.ues.dam.pits360.entities.OrdenEvento;
import com.ues.dam.pits360.entities.Usuario;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.OrdenEventoRepository;
import com.ues.dam.pits360.repositories.OrdenRepository;
import com.ues.dam.pits360.repositories.UsuarioRepository;

/**
 * Máquina de estados de la orden: asignación, avance, cancelación y scoping del
 * historial. Mockito puro, sin Spring ni BD.
 */
@ExtendWith(MockitoExtension.class)
class OrdenWorkflowTest {

	private static final String ADMIN_EMAIL = "admin@b.com";
	private static final String TEC_EMAIL = "tec@b.com";
	private static final String CLIENTE_EMAIL = "ana@b.com";

	@Mock
	private OrdenRepository ordenRepository;
	@Mock
	private OrdenEventoRepository ordenEventoRepository;
	@Mock
	private UsuarioRepository usuarioRepository;

	@InjectMocks
	private OrdenWorkflowServicesImpl service;

	private Usuario usuario(String id, String email, String rol, String tallerId) {
		return Usuario.builder().id(id).email(email).rol(rol).tallerId(tallerId).build();
	}

	private Orden orden(String estado, String tecnicoId, String usuarioId) {
		return Orden.builder().id("o-1").numero("ORD-2026-0001").estado(estado)
				.vehiculoId("v-1").tallerId("t-1").fecha("2026-11-02").total(100.0)
				.tecnicoId(tecnicoId).usuarioId(usuarioId).avance(0).build();
	}

	private void guardarDevuelveArgumento() {
		when(ordenRepository.save(any(Orden.class))).thenAnswer(i -> i.getArgument(0));
		when(ordenEventoRepository.save(any(OrdenEvento.class))).thenAnswer(i -> i.getArgument(0));
	}

	@Test
	void asignarTecnicoDeOtroTallerFalla400() {
		when(ordenRepository.findById("o-1")).thenReturn(Optional.of(orden("RECIBIDA", null, "u-1")));
		when(usuarioRepository.findByEmail(ADMIN_EMAIL))
				.thenReturn(Optional.of(usuario("a-1", ADMIN_EMAIL, "admin", null)));
		when(usuarioRepository.findById("t-2"))
				.thenReturn(Optional.of(usuario("t-2", "t2@b.com", "tecnico", "t-2")));

		assertThatThrownBy(() -> service.asignarTecnico("o-1", "t-2", ADMIN_EMAIL))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void asignarTecnicoInexistenteFalla404() {
		when(ordenRepository.findById("o-1")).thenReturn(Optional.of(orden("RECIBIDA", null, "u-1")));
		when(usuarioRepository.findByEmail(ADMIN_EMAIL))
				.thenReturn(Optional.of(usuario("a-1", ADMIN_EMAIL, "admin", null)));
		when(usuarioRepository.findById("t-x")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.asignarTecnico("o-1", "t-x", ADMIN_EMAIL))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
	}

	@Test
	void asignarTecnicoValidoPasaAAsignadaYRegistraEvento() {
		when(ordenRepository.findById("o-1")).thenReturn(Optional.of(orden("RECIBIDA", null, "u-1")));
		when(usuarioRepository.findByEmail(ADMIN_EMAIL))
				.thenReturn(Optional.of(usuario("a-1", ADMIN_EMAIL, "admin", null)));
		when(usuarioRepository.findById("t-1"))
				.thenReturn(Optional.of(usuario("t-1", TEC_EMAIL, "tecnico", "t-1")));
		guardarDevuelveArgumento();

		Orden resultado = service.asignarTecnico("o-1", "t-1", ADMIN_EMAIL);

		assertThat(resultado.getEstado()).isEqualTo("ASIGNADA");
		assertThat(resultado.getTecnicoId()).isEqualTo("t-1");
		assertThat(resultado.getAvance()).isEqualTo(10);
		ArgumentCaptor<OrdenEvento> evento = ArgumentCaptor.forClass(OrdenEvento.class);
		verify(ordenEventoRepository).save(evento.capture());
		assertThat(evento.getValue().getEstado()).isEqualTo("ASIGNADA");
		assertThat(evento.getValue().getUsuarioId()).isEqualTo("a-1");
	}

	@Test
	void reasignarEnAsignadaCambiaTecnicoYMantieneEstadoYAvance() {
		Orden existente = orden("ASIGNADA", "t-1", "u-1");
		existente.setAvance(10);
		when(ordenRepository.findById("o-1")).thenReturn(Optional.of(existente));
		when(usuarioRepository.findByEmail(ADMIN_EMAIL))
				.thenReturn(Optional.of(usuario("a-1", ADMIN_EMAIL, "admin", null)));
		when(usuarioRepository.findById("t-2")).thenReturn(Optional.of(Usuario.builder().id("t-2")
				.nombre("Nuevo Tec").email("t2@b.com").rol("tecnico").tallerId("t-1").build()));
		guardarDevuelveArgumento();

		Orden resultado = service.asignarTecnico("o-1", "t-2", ADMIN_EMAIL);

		assertThat(resultado.getTecnicoId()).isEqualTo("t-2");
		assertThat(resultado.getEstado()).isEqualTo("ASIGNADA");
		assertThat(resultado.getAvance()).isEqualTo(10);
		ArgumentCaptor<OrdenEvento> evento = ArgumentCaptor.forClass(OrdenEvento.class);
		verify(ordenEventoRepository).save(evento.capture());
		assertThat(evento.getValue().getEstado()).isEqualTo("ASIGNADA");
		assertThat(evento.getValue().getNota()).contains("Técnico reasignado").contains("Nuevo Tec");
		assertThat(evento.getValue().getUsuarioId()).isEqualTo("a-1");
	}

	@Test
	void reasignarEnProcesoConservaAvanceYEstado() {
		Orden existente = orden("EN_PROCESO", "t-1", "u-1");
		existente.setAvance(50);
		when(ordenRepository.findById("o-1")).thenReturn(Optional.of(existente));
		when(usuarioRepository.findByEmail(ADMIN_EMAIL))
				.thenReturn(Optional.of(usuario("a-1", ADMIN_EMAIL, "admin", null)));
		when(usuarioRepository.findById("t-2"))
				.thenReturn(Optional.of(usuario("t-2", "t2@b.com", "tecnico", "t-1")));
		guardarDevuelveArgumento();

		Orden resultado = service.asignarTecnico("o-1", "t-2", ADMIN_EMAIL);

		assertThat(resultado.getTecnicoId()).isEqualTo("t-2");
		assertThat(resultado.getEstado()).isEqualTo("EN_PROCESO");
		assertThat(resultado.getAvance()).isEqualTo(50);
		ArgumentCaptor<OrdenEvento> evento = ArgumentCaptor.forClass(OrdenEvento.class);
		verify(ordenEventoRepository).save(evento.capture());
		assertThat(evento.getValue().getEstado()).isEqualTo("EN_PROCESO");
		assertThat(evento.getValue().getNota()).contains("Técnico reasignado").contains("t-2");
	}

	@Test
	void reasignarEnEstadoCerradoFalla409() {
		for (String estado : List.of("TERMINADA", "FINALIZADA", "PAGADA", "CANCELADA")) {
			when(ordenRepository.findById("o-1")).thenReturn(Optional.of(orden(estado, "t-1", "u-1")));
			when(usuarioRepository.findByEmail(ADMIN_EMAIL))
					.thenReturn(Optional.of(usuario("a-1", ADMIN_EMAIL, "admin", null)));

			assertThatThrownBy(() -> service.asignarTecnico("o-1", "t-2", ADMIN_EMAIL))
					.isInstanceOf(ApiException.class)
					.hasMessageContaining("La orden ya fue terminada")
					.satisfies(e -> assertThat(((ApiException) e).getStatus())
							.isEqualTo(HttpStatus.CONFLICT));
		}
	}

	@Test
	void reasignarATecnicoDeOtroTallerFalla400() {
		when(ordenRepository.findById("o-1")).thenReturn(Optional.of(orden("EN_PROCESO", "t-1", "u-1")));
		when(usuarioRepository.findByEmail(ADMIN_EMAIL))
				.thenReturn(Optional.of(usuario("a-1", ADMIN_EMAIL, "admin", null)));
		when(usuarioRepository.findById("t-2"))
				.thenReturn(Optional.of(usuario("t-2", "t2@b.com", "tecnico", "t-2")));

		assertThatThrownBy(() -> service.asignarTecnico("o-1", "t-2", ADMIN_EMAIL))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void tecnicoAjenoNoPuedeAvanzarLaOrden() {
		when(ordenRepository.findById("o-1")).thenReturn(Optional.of(orden("ASIGNADA", "t-b", "u-1")));
		when(usuarioRepository.findByEmail(TEC_EMAIL))
				.thenReturn(Optional.of(usuario("t-a", TEC_EMAIL, "tecnico", "t-1")));

		assertThatThrownBy(() -> service.avanzar("o-1", "EN_PROCESO", null, TEC_EMAIL, "tecnico"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void tecnicoAsignadoAvanzaYElEventoLlevaSuUsuario() {
		when(ordenRepository.findById("o-1")).thenReturn(Optional.of(orden("ASIGNADA", "t-1", "u-1")));
		when(usuarioRepository.findByEmail(TEC_EMAIL))
				.thenReturn(Optional.of(usuario("t-1", TEC_EMAIL, "tecnico", "t-1")));
		guardarDevuelveArgumento();

		Orden resultado = service.avanzar("o-1", "EN_PROCESO", "Arrancando", TEC_EMAIL, "tecnico");

		assertThat(resultado.getEstado()).isEqualTo("EN_PROCESO");
		assertThat(resultado.getAvance()).isEqualTo(50);
		ArgumentCaptor<OrdenEvento> evento = ArgumentCaptor.forClass(OrdenEvento.class);
		verify(ordenEventoRepository).save(evento.capture());
		assertThat(evento.getValue().getEstado()).isEqualTo("EN_PROCESO");
		assertThat(evento.getValue().getUsuarioId()).isEqualTo("t-1");
		assertThat(evento.getValue().getNota()).isEqualTo("Arrancando");
	}

	@Test
	void saltoDeEstadoInvalidoFalla409() {
		when(ordenRepository.findById("o-1")).thenReturn(Optional.of(orden("RECIBIDA", null, "u-1")));
		when(usuarioRepository.findByEmail(ADMIN_EMAIL))
				.thenReturn(Optional.of(usuario("a-1", ADMIN_EMAIL, "admin", null)));

		assertThatThrownBy(() -> service.avanzar("o-1", "FINALIZADA", null, ADMIN_EMAIL, "admin"))
				.isInstanceOf(ApiException.class)
				.hasMessageContaining("RECIBIDA → FINALIZADA")
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.CONFLICT));
	}

	@Test
	void cancelarOrdenPagadaFalla409() {
		when(ordenRepository.findById("o-1")).thenReturn(Optional.of(orden("PAGADA", "t-1", "u-1")));
		when(usuarioRepository.findByEmail(ADMIN_EMAIL))
				.thenReturn(Optional.of(usuario("a-1", ADMIN_EMAIL, "admin", null)));

		assertThatThrownBy(() -> service.cancelar("o-1", "ya pagada", ADMIN_EMAIL))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.CONFLICT));
	}

	@Test
	void cancelarOrdenEnProcesoPasaACanceladaConEvento() {
		when(ordenRepository.findById("o-1")).thenReturn(Optional.of(orden("EN_PROCESO", "t-1", "u-1")));
		when(usuarioRepository.findByEmail(ADMIN_EMAIL))
				.thenReturn(Optional.of(usuario("a-1", ADMIN_EMAIL, "admin", null)));
		guardarDevuelveArgumento();

		Orden resultado = service.cancelar("o-1", "Cliente desiste", ADMIN_EMAIL);

		assertThat(resultado.getEstado()).isEqualTo("CANCELADA");
		assertThat(resultado.getAvance()).isZero();
		ArgumentCaptor<OrdenEvento> evento = ArgumentCaptor.forClass(OrdenEvento.class);
		verify(ordenEventoRepository).save(evento.capture());
		assertThat(evento.getValue().getEstado()).isEqualTo("CANCELADA");
		assertThat(evento.getValue().getUsuarioId()).isEqualTo("a-1");
	}

	@Test
	void eventosDeOtroClienteFalla403() {
		when(ordenRepository.findById("o-1")).thenReturn(Optional.of(orden("EN_PROCESO", "t-1", "u-1")));
		when(usuarioRepository.findByEmail(CLIENTE_EMAIL))
				.thenReturn(Optional.of(usuario("u-2", CLIENTE_EMAIL, "cliente", null)));

		assertThatThrownBy(() -> service.eventos("o-1", CLIENTE_EMAIL, "cliente"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void adminConTallerNoGestionaOrdenDeOtroTaller() {
		when(ordenRepository.findById("o-1")).thenReturn(Optional.of(Orden.builder().id("o-1")
				.numero("ORD-2026-0001").estado("RECIBIDA").vehiculoId("v-1").tallerId("t-2")
				.fecha("2026-11-02").total(100.0).avance(0).build()));
		when(usuarioRepository.findByEmail(ADMIN_EMAIL))
				.thenReturn(Optional.of(usuario("a-1", ADMIN_EMAIL, "admin", "t-1")));

		assertThatThrownBy(() -> service.asignarTecnico("o-1", "t-1", ADMIN_EMAIL))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void notaEnProcesoSeGuardaYRegistraEvento() {
		when(ordenRepository.findById("o-1")).thenReturn(Optional.of(orden("EN_PROCESO", "t-1", "u-1")));
		when(usuarioRepository.findByEmail(TEC_EMAIL))
				.thenReturn(Optional.of(usuario("t-1", TEC_EMAIL, "tecnico", "t-1")));
		guardarDevuelveArgumento();

		Orden resultado = service.nota("o-1", " Pastillas nuevas ", TEC_EMAIL, "tecnico");

		assertThat(resultado.getNota()).isEqualTo("Pastillas nuevas");
		assertThat(resultado.getEstado()).isEqualTo("EN_PROCESO");
		ArgumentCaptor<OrdenEvento> evento = ArgumentCaptor.forClass(OrdenEvento.class);
		verify(ordenEventoRepository).save(evento.capture());
		assertThat(evento.getValue().getEstado()).isEqualTo("EN_PROCESO");
		assertThat(evento.getValue().getNota()).isEqualTo(" Pastillas nuevas ");
		assertThat(evento.getValue().getUsuarioId()).isEqualTo("t-1");
	}

	@Test
	void notaSeAcumulaConSaltoDeLinea() {
		Orden existente = orden("EN_PROCESO", "t-1", "u-1");
		existente.setNota("Cambio de aceite");
		when(ordenRepository.findById("o-1")).thenReturn(Optional.of(existente));
		when(usuarioRepository.findByEmail(TEC_EMAIL))
				.thenReturn(Optional.of(usuario("t-1", TEC_EMAIL, "tecnico", "t-1")));
		guardarDevuelveArgumento();

		Orden resultado = service.nota("o-1", "Filtro nuevo", TEC_EMAIL, "tecnico");

		assertThat(resultado.getNota()).isEqualTo("Cambio de aceite\nFiltro nuevo");
	}

	@Test
	void notaQuePasaDe2000RecortaLasMasAntiguas() {
		Orden existente = orden("EN_PROCESO", "t-1", "u-1");
		existente.setNota("x".repeat(1990));
		when(ordenRepository.findById("o-1")).thenReturn(Optional.of(existente));
		when(usuarioRepository.findByEmail(TEC_EMAIL))
				.thenReturn(Optional.of(usuario("t-1", TEC_EMAIL, "tecnico", "t-1")));
		guardarDevuelveArgumento();

		Orden resultado = service.nota("o-1", "y".repeat(50), TEC_EMAIL, "tecnico");

		assertThat(resultado.getNota()).hasSize(2000).endsWith("y".repeat(50));
	}

	@Test
	void notaEnTerminadaDevuelve409() {
		when(ordenRepository.findById("o-1")).thenReturn(Optional.of(orden("TERMINADA", "t-1", "u-1")));
		when(usuarioRepository.findByEmail(TEC_EMAIL))
				.thenReturn(Optional.of(usuario("t-1", TEC_EMAIL, "tecnico", "t-1")));

		assertThatThrownBy(() -> service.nota("o-1", "tarde", TEC_EMAIL, "tecnico"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.CONFLICT));
	}

	@Test
	void eventosDelTecnicoAsignadoSeDevuelvenEnOrden() {		List<OrdenEvento> eventos = List.of(
				OrdenEvento.builder().id("e-1").ordenId("o-1").estado("ASIGNADA").build(),
				OrdenEvento.builder().id("e-2").ordenId("o-1").estado("EN_PROCESO").build());
		when(ordenRepository.findById("o-1")).thenReturn(Optional.of(orden("EN_PROCESO", "t-1", "u-1")));
		when(usuarioRepository.findByEmail(TEC_EMAIL))
				.thenReturn(Optional.of(usuario("t-1", TEC_EMAIL, "tecnico", "t-1")));
		when(ordenEventoRepository.findByOrdenIdOrderByFechaAsc("o-1")).thenReturn(eventos);

		assertThat(service.eventos("o-1", TEC_EMAIL, "tecnico")).containsExactlyElementsOf(eventos);
	}
}
