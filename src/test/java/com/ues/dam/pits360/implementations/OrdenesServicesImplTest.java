package com.ues.dam.pits360.implementations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.ues.dam.pits360.entities.Orden;
import com.ues.dam.pits360.entities.Usuario;
import com.ues.dam.pits360.entities.Vehiculo;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.OrdenRepository;
import com.ues.dam.pits360.repositories.UsuarioRepository;
import com.ues.dam.pits360.repositories.VehiculoRepository;

/**
 * Scoping por rol de {@code GET /ordenes/vehiculo/{id}} y
 * {@code GET /ordenes/tecnico/{id}}: Mockito puro, sin Spring ni BD.
 */
@ExtendWith(MockitoExtension.class)
class OrdenesServicesImplTest {

	private static final String EMAIL = "ana@b.com";

	@Mock
	private OrdenRepository ordenRepository;

	@Mock
	private UsuarioRepository usuarioRepository;

	@Mock
	private VehiculoRepository vehiculoRepository;

	@InjectMocks
	private OrdenesServicesImpl service;

	private Usuario usuario(String id, String rol) {
		return Usuario.builder().id(id).email(EMAIL).rol(rol).build();
	}

	private Vehiculo vehiculo(String id, String usuarioId) {
		return Vehiculo.builder().id(id).placa("ABC-123").marca("Toyota").modelo("Yaris")
				.anio(2020).kilometraje(10).usuarioId(usuarioId).build();
	}

	private Orden orden(String id) {
		return Orden.builder().id(id).numero("ORD-1").estado("RECIBIDO").vehiculoId("v-1")
				.tallerId("t-1").total(0.0).build();
	}

	@Test
	void updateNoCambiaEstadoNiAvance() {
		Orden existente = Orden.builder().id("o-1").numero("ORD-1").estado("EN_PROCESO")
				.vehiculoId("v-1").tallerId("t-1").fecha("2026-11-02").total(100.0).avance(40).build();
		when(ordenRepository.findById("o-1")).thenReturn(Optional.of(existente));
		when(ordenRepository.save(any(Orden.class))).thenAnswer(inv -> inv.getArgument(0));

		Orden body = orden("o-1");
		body.setEstado("FINALIZADO");
		body.setAvance(100);
		body.setTotal(150.0);

		Orden saved = service.update("o-1", body);

		assertThat(saved.getEstado()).isEqualTo("EN_PROCESO");
		assertThat(saved.getAvance()).isEqualTo(40);
		assertThat(saved.getTotal()).isEqualTo(150.0);
	}

	@Test
	void clienteVeLasOrdenesDeSuVehiculo() {
		List<Orden> ordenes = List.of(orden("o-1"));
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario("u-1", "cliente")));
		when(vehiculoRepository.findById("v-1")).thenReturn(Optional.of(vehiculo("v-1", "u-1")));
		when(ordenRepository.findByVehiculoId("v-1")).thenReturn(ordenes);

		assertThat(service.getByVehiculo("v-1", EMAIL, "cliente")).containsExactlyElementsOf(ordenes);
	}

	@Test
	void clienteNoVeOrdenesDeVehiculoAjeno() {
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario("u-1", "cliente")));
		when(vehiculoRepository.findById("v-9")).thenReturn(Optional.of(vehiculo("v-9", "otro-u")));

		assertThatThrownBy(() -> service.getByVehiculo("v-9", EMAIL, "cliente"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void clienteNoVeOrdenesDeVehiculoInexistente() {
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario("u-1", "cliente")));
		when(vehiculoRepository.findById("v-0")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.getByVehiculo("v-0", EMAIL, "cliente"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
	}

	@Test
	void tecnicoVeSusPropiasOrdenes() {
		List<Orden> ordenes = List.of(orden("o-1"));
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario("t-1", "tecnico")));
		when(ordenRepository.findByTecnicoId("t-1")).thenReturn(ordenes);

		assertThat(service.getByTecnico("t-1", EMAIL, "tecnico")).containsExactlyElementsOf(ordenes);
	}

	@Test
	void tecnicoNoVeLasOrdenesDeOtroTecnico() {
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario("t-1", "tecnico")));

		assertThatThrownBy(() -> service.getByTecnico("t-2", EMAIL, "tecnico"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void adminVeOrdenesDeCualquierVehiculoYTecnico() {
		List<Orden> ordenes = List.of(orden("o-1"));
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario("a-1", "admin")));
		when(ordenRepository.findByVehiculoId("v-9")).thenReturn(ordenes);
		when(ordenRepository.findByTecnicoId("t-9")).thenReturn(ordenes);

		assertThat(service.getByVehiculo("v-9", EMAIL, "admin")).containsExactlyElementsOf(ordenes);
		assertThat(service.getByTecnico("t-9", EMAIL, "admin")).containsExactlyElementsOf(ordenes);
	}

	@Test
	void adminConTallerSoloListaOrdenesDeSuTaller() {
		List<Orden> propias = List.of(orden("o-1"));
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(adminDeTaller("t-1")));
		when(ordenRepository.findByTallerId("t-1")).thenReturn(propias);

		assertThat(service.getAll(EMAIL, "admin")).containsExactlyElementsOf(propias);
		verify(ordenRepository).findByTallerId("t-1");
		verify(ordenRepository, never()).findAll();
	}

	@Test
	void adminSinTallerSigueViendoTodasLasOrdenes() {
		List<Orden> todas = List.of(orden("o-1"));
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario("a-1", "admin")));
		when(ordenRepository.findAll()).thenReturn(todas);

		assertThat(service.getAll(EMAIL, "admin")).containsExactlyElementsOf(todas);
	}

	@Test
	void adminConTallerFiltraOrdenesDeVehiculoDeOtroTaller() {
		Orden propia = orden("o-1");
		Orden ajena = Orden.builder().id("o-2").numero("ORD-2").estado("RECIBIDA")
				.vehiculoId("v-1").tallerId("t-2").total(0.0).build();
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(adminDeTaller("t-1")));
		when(ordenRepository.findByVehiculoId("v-1")).thenReturn(List.of(propia, ajena));

		assertThat(service.getByVehiculo("v-1", EMAIL, "admin")).containsExactly(propia);
	}

	private static Usuario adminDeTaller(String tallerId) {
		return Usuario.builder().id("a-1").email(EMAIL).rol("admin").tallerId(tallerId).build();
	}
}
