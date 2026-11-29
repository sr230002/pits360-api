package com.ues.dam.pits360.implementations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.ues.dam.pits360.configs.RoleAuthorities;
import com.ues.dam.pits360.entities.Servicio;
import com.ues.dam.pits360.entities.Usuario;
import com.ues.dam.pits360.repositories.ServicioRepository;
import com.ues.dam.pits360.repositories.UsuarioRepository;
import com.ues.dam.pits360.utilities.CloudinaryService;

/**
 * Scoping del admin de sucursal sobre el catálogo de servicios: solo ve los de
 * su taller; cliente, técnico y admin global siguen viendo todo.
 */
@ExtendWith(MockitoExtension.class)
class ServiciosServicesImplTest {

	private static final String EMAIL = "admin@b.com";
	private static final String TALLER_ID = "t-1";

	@Mock
	private ServicioRepository servicioRepository;
	@Mock
	private UsuarioRepository usuarioRepository;
	@Mock
	private CloudinaryService cloudinaryService;

	@InjectMocks
	private ServiciosServicesImpl service;

	@AfterEach
	void limpiarContexto() {
		SecurityContextHolder.clearContext();
	}

	/** Deja en el contexto un admin con el taller indicado ({@code null} = global). */
	private void autenticarAdmin(String tallerId) {
		autenticar("admin");
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(Usuario.builder()
				.id("a-1").email(EMAIL).rol("admin").tallerId(tallerId).build()));
	}

	private void autenticar(String rol) {
		SecurityContextHolder.getContext().setAuthentication(
				new UsernamePasswordAuthenticationToken(EMAIL, null, RoleAuthorities.desde(rol)));
	}

	private Servicio servicio(String id, String tallerId) {
		return Servicio.builder().id(id).nombre("Servicio " + id).tallerId(tallerId).activo(true).build();
	}

	@Test
	void adminConTallerListaSoloSusServicios() {
		autenticarAdmin(TALLER_ID);
		List<Servicio> propios = List.of(servicio("s-1", TALLER_ID));
		when(servicioRepository.findByTallerId(TALLER_ID)).thenReturn(propios);

		assertThat(service.getAll()).containsExactlyElementsOf(propios);
		verify(servicioRepository, never()).findAll();
	}

	@Test
	void adminGlobalListaTodosLosServicios() {
		autenticarAdmin(null);
		List<Servicio> todos = List.of(servicio("s-1", TALLER_ID), servicio("s-2", "t-2"));
		when(servicioRepository.findAll()).thenReturn(todos);

		assertThat(service.getAll()).containsExactlyElementsOf(todos);
	}

	@Test
	void superAdminListaTodosLosServicios() {
		autenticar("super_admin");
		List<Servicio> todos = List.of(servicio("s-1", TALLER_ID), servicio("s-2", "t-2"));
		when(servicioRepository.findAll()).thenReturn(todos);

		assertThat(service.getAll()).containsExactlyElementsOf(todos);
	}

	@Test
	void clienteListaTodosLosServicios() {
		autenticar("cliente");
		List<Servicio> todos = List.of(servicio("s-1", TALLER_ID), servicio("s-2", "t-2"));
		when(servicioRepository.findAll()).thenReturn(todos);

		assertThat(service.getAll()).containsExactlyElementsOf(todos);
	}

	@Test
	void tecnicoListaTodosLosServicios() {
		autenticar("tecnico");
		List<Servicio> todos = List.of(servicio("s-1", TALLER_ID), servicio("s-2", "t-2"));
		when(servicioRepository.findAll()).thenReturn(todos);

		assertThat(service.getAll()).containsExactlyElementsOf(todos);
	}
}
