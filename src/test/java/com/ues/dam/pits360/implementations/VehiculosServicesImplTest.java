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

import com.ues.dam.pits360.entities.Usuario;
import com.ues.dam.pits360.entities.Vehiculo;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.OrdenRepository;
import com.ues.dam.pits360.repositories.UsuarioRepository;
import com.ues.dam.pits360.repositories.VehiculoRepository;

/**
 * Tests unitarios del CRUD de vehículos con Mockito puro (sin Spring ni BD).
 * Cubren también el scoping de lecturas por dueño/rol.
 */
@ExtendWith(MockitoExtension.class)
class VehiculosServicesImplTest {

	private static final String EMAIL = "ana@b.com";

	@Mock
	private VehiculoRepository vehiculoRepository;

	@Mock
	private UsuarioRepository usuarioRepository;

	@Mock
	private OrdenRepository ordenRepository;

	@InjectMocks
	private VehiculosServicesImpl service;

	private Vehiculo vehiculo(String id) {
		return Vehiculo.builder().id(id).placa("ABC-123").marca("Toyota").modelo("Yaris").anio(2020).kilometraje(10).build();
	}

	private Usuario usuario(String id, String rol) {
		return Usuario.builder().id(id).email(EMAIL).rol(rol).build();
	}

	@Test
	void getByIdInexistenteLanza404() {
		when(vehiculoRepository.findById("no-existe")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.getById("no-existe", EMAIL, "admin"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
	}

	@Test
	void getByIdExistenteDevuelveLaEntidad() {
		Vehiculo guardado = vehiculo("id-1");
		when(vehiculoRepository.findById("id-1")).thenReturn(Optional.of(guardado));
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario("u-admin", "admin")));

		assertThat(service.getById("id-1", EMAIL, "admin")).isSameAs(guardado);
	}

	@Test
	void clienteSoloVeSusVehiculos() {
		Vehiculo mio = vehiculo("v-1");
		mio.setUsuarioId("u-1");
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario("u-1", "cliente")));
		when(vehiculoRepository.findByUsuarioId("u-1")).thenReturn(List.of(mio));

		List<Vehiculo> resultado = service.getAll(EMAIL, "cliente");

		assertThat(resultado).containsExactly(mio);
		verify(vehiculoRepository, never()).findAll();
	}

	@Test
	void adminVeTodosLosVehiculos() {
		List<Vehiculo> todos = List.of(vehiculo("v-1"), vehiculo("v-2"));
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario("u-admin", "admin")));
		when(vehiculoRepository.findAll()).thenReturn(todos);

		assertThat(service.getAll(EMAIL, "admin")).containsExactlyElementsOf(todos);
	}

	@Test
	void clienteNoPuedeLeerVehiculoAjeno() {
		Vehiculo ajeno = vehiculo("v-2");
		ajeno.setUsuarioId("otro-u");
		when(vehiculoRepository.findById("v-2")).thenReturn(Optional.of(ajeno));
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario("u-1", "cliente")));

		assertThatThrownBy(() -> service.getById("v-2", EMAIL, "cliente"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void emailQueYaNoExisteLanza401() {
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.getAll(EMAIL, "cliente"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
	}

	@Test
	void createAsignaUuidDistintoDelEnviadoYElDuenioSaleDelJwt() {
		Vehiculo nuevo = vehiculo("id-enviado-por-cliente");
		nuevo.setUsuarioId("otro-u");
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario("u-1", "cliente")));
		when(vehiculoRepository.save(any(Vehiculo.class))).thenAnswer(inv -> inv.getArgument(0));

		Vehiculo saved = service.create(nuevo, EMAIL, "cliente");

		assertThat(saved.getId()).isNotEqualTo("id-enviado-por-cliente");
		assertThat(saved.getId()).isNotBlank();
		assertThat(saved.getUsuarioId()).isEqualTo("u-1");
	}

	@Test
	void clienteEditaSuVehiculo() {
		Vehiculo mio = vehiculo("v-1");
		mio.setUsuarioId("u-1");
		when(vehiculoRepository.findById("v-1")).thenReturn(Optional.of(mio));
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario("u-1", "cliente")));
		when(vehiculoRepository.save(any(Vehiculo.class))).thenAnswer(inv -> inv.getArgument(0));

		Vehiculo editado = vehiculo("v-1");
		editado.setKilometraje(999);

		assertThat(service.update("v-1", editado, EMAIL, "cliente").getKilometraje()).isEqualTo(999);
	}

	@Test
	void clienteNoPuedeEditarVehiculoAjeno() {
		Vehiculo ajeno = vehiculo("v-2");
		ajeno.setUsuarioId("otro-u");
		when(vehiculoRepository.findById("v-2")).thenReturn(Optional.of(ajeno));
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario("u-1", "cliente")));

		assertThatThrownBy(() -> service.update("v-2", vehiculo("v-2"), EMAIL, "cliente"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> {
					assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
					assertThat(e.getMessage()).isEqualTo("No puedes modificar un vehículo que no es tuyo");
				});
	}

	@Test
	void clienteNoPuedeBorrarVehiculoAjeno() {
		Vehiculo ajeno = vehiculo("v-2");
		ajeno.setUsuarioId("otro-u");
		when(vehiculoRepository.findById("v-2")).thenReturn(Optional.of(ajeno));
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario("u-1", "cliente")));

		assertThatThrownBy(() -> service.delete("v-2", EMAIL, "cliente"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
		verify(vehiculoRepository, never()).delete(any());
	}

	@Test
	void adminEditaVehiculoAjenoSinCambiarDeDuenio() {
		Vehiculo ajeno = vehiculo("v-2");
		ajeno.setUsuarioId("u-1");
		when(vehiculoRepository.findById("v-2")).thenReturn(Optional.of(ajeno));
		when(vehiculoRepository.save(any(Vehiculo.class))).thenAnswer(inv -> inv.getArgument(0));

		Vehiculo editado = vehiculo("v-2");
		editado.setUsuarioId("otro-u");

		Vehiculo resultado = service.update("v-2", editado, EMAIL, "admin");

		assertThat(resultado.getUsuarioId()).isEqualTo("u-1");
	}

	@Test
	void deleteInexistenteLanza404() {
		when(vehiculoRepository.findById("ghost")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.delete("ghost", EMAIL, "admin"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
		verify(vehiculoRepository).findById("ghost");
	}

	@Test
	void createNormalizaCombustibleYVinAMayusculas() {
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario("u-1", "cliente")));
		when(vehiculoRepository.save(any(Vehiculo.class))).thenAnswer(inv -> inv.getArgument(0));

		Vehiculo nuevo = vehiculo(null);
		nuevo.setCombustible(" hibrido ");
		nuevo.setVin("1hgcm82633a004352");

		Vehiculo saved = service.create(nuevo, EMAIL, "cliente");

		assertThat(saved.getCombustible()).isEqualTo("HIBRIDO");
		assertThat(saved.getVin()).isEqualTo("1HGCM82633A004352");
	}

	@Test
	void updateGuardaCombustibleYVin() {
		Vehiculo mio = vehiculo("v-1");
		mio.setUsuarioId("u-1");
		when(vehiculoRepository.findById("v-1")).thenReturn(Optional.of(mio));
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario("u-1", "cliente")));
		when(vehiculoRepository.save(any(Vehiculo.class))).thenAnswer(inv -> inv.getArgument(0));

		Vehiculo editado = vehiculo("v-1");
		editado.setCombustible("electrico");
		editado.setVin("1HGCM82633A004352");

		Vehiculo resultado = service.update("v-1", editado, EMAIL, "cliente");

		assertThat(resultado.getCombustible()).isEqualTo("ELECTRICO");
		assertThat(resultado.getVin()).isEqualTo("1HGCM82633A004352");
	}

	@Test
	void createConVinInvalidoLanza400() {
		Vehiculo nuevo = vehiculo(null);
		nuevo.setVin("1HGCM82633A00435"); // 16 caracteres

		assertThatThrownBy(() -> service.create(nuevo, EMAIL, "cliente"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> {
					assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
					assertThat(e.getMessage()).isEqualTo(
							"El VIN debe tener 17 caracteres alfanumericos (sin I, O, Q)");
				});
		verify(vehiculoRepository, never()).save(any());
	}

	@Test
	void createConCombustibleInvalidoLanza400() {
		Vehiculo nuevo = vehiculo(null);
		nuevo.setCombustible("GAS");

		assertThatThrownBy(() -> service.create(nuevo, EMAIL, "cliente"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> {
					assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
					assertThat(e.getMessage())
							.isEqualTo("El combustible debe ser GASOLINA, DIESEL, ELECTRICO o HIBRIDO");
				});
		verify(vehiculoRepository, never()).save(any());
	}

	@Test
	void createSinCombustibleNiVinEsValido() {
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario("u-1", "cliente")));
		when(vehiculoRepository.save(any(Vehiculo.class))).thenAnswer(inv -> inv.getArgument(0));

		Vehiculo nuevo = vehiculo(null);
		nuevo.setCombustible("  ");
		nuevo.setVin(null);

		Vehiculo saved = service.create(nuevo, EMAIL, "cliente");

		assertThat(saved.getCombustible()).isNull();
		assertThat(saved.getVin()).isNull();
	}
}
