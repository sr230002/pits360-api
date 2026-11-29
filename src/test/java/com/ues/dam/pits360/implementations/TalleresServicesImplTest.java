package com.ues.dam.pits360.implementations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.ues.dam.pits360.configs.RoleAuthorities;
import com.ues.dam.pits360.entities.Taller;
import com.ues.dam.pits360.entities.Usuario;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.TallerRepository;
import com.ues.dam.pits360.repositories.UsuarioRepository;
import com.ues.dam.pits360.utilities.CloudinaryService;

/**
 * Scoping del admin de sucursal sobre el catálogo de talleres: solo gestiona el
 * suyo; el listado sigue abierto para los clientes.
 */
@ExtendWith(MockitoExtension.class)
class TalleresServicesImplTest {

	private static final String EMAIL = "admin@b.com";
	private static final String TALLER_ID = "t-1";

	@Mock
	private TallerRepository tallerRepository;
	@Mock
	private UsuarioRepository usuarioRepository;
	@Mock
	private CloudinaryService cloudinaryService;

	@InjectMocks
	private TalleresServicesImpl service;

	@AfterEach
	void limpiarContexto() {
		SecurityContextHolder.clearContext();
	}

	/** Deja en el contexto un admin con el taller indicado ({@code null} = global). */
	private void autenticarAdmin(String tallerId) {
		SecurityContextHolder.getContext().setAuthentication(
				new UsernamePasswordAuthenticationToken(EMAIL, null, RoleAuthorities.desde("admin")));
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(Usuario.builder()
				.id("a-1").email(EMAIL).rol("admin").tallerId(tallerId).build()));
	}

	private Taller taller(String id) {
		return Taller.builder().id(id).nombre("Taller " + id).activo(true).build();
	}

	@Test
	void adminConTallerVeSuPropioTaller() {
		autenticarAdmin(TALLER_ID);
		when(tallerRepository.findById(TALLER_ID)).thenReturn(Optional.of(taller(TALLER_ID)));

		assertThat(service.getById(TALLER_ID).getId()).isEqualTo(TALLER_ID);
	}

	@Test
	void adminConTallerNoVeTallerAjeno() {
		autenticarAdmin(TALLER_ID);
		when(tallerRepository.findById("t-2")).thenReturn(Optional.of(taller("t-2")));

		assertThatThrownBy(() -> service.getById("t-2"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void adminConTallerNoActualizaTallerAjeno() {
		autenticarAdmin(TALLER_ID);
		when(tallerRepository.findById("t-2")).thenReturn(Optional.of(taller("t-2")));

		assertThatThrownBy(() -> service.update("t-2", taller("t-2")))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
		verify(tallerRepository, never()).save(any(Taller.class));
	}

	@Test
	void adminSinTallerSigueViendoCualquierTaller() {
		autenticarAdmin(null);
		when(tallerRepository.findById("t-2")).thenReturn(Optional.of(taller("t-2")));

		assertThat(service.getById("t-2").getId()).isEqualTo("t-2");
	}

	@Test
	void listadoSigueAbiertoParaClientes() {
		List<Taller> todos = List.of(taller(TALLER_ID), taller("t-2"));
		when(tallerRepository.findAll()).thenReturn(todos);

		assertThat(service.getAll()).containsExactlyElementsOf(todos);
	}

	@Test
	void adminConTallerListaSoloSuTaller() {
		autenticarAdmin(TALLER_ID);
		when(tallerRepository.findAllById(List.of(TALLER_ID))).thenReturn(List.of(taller(TALLER_ID)));

		assertThat(service.getAll()).extracting(Taller::getId).containsExactly(TALLER_ID);
		verify(tallerRepository, never()).findAll();
	}

	@Test
	void superAdminListaTodosLosTalleres() {
		autenticarSuperAdmin();
		List<Taller> todos = List.of(taller(TALLER_ID), taller("t-2"));
		when(tallerRepository.findAll()).thenReturn(todos);

		assertThat(service.getAll()).containsExactlyElementsOf(todos);
	}

	@Test
	void tecnicoListaTodosLosTalleres() {
		SecurityContextHolder.getContext().setAuthentication(
				new UsernamePasswordAuthenticationToken(EMAIL, null, RoleAuthorities.desde("tecnico")));
		List<Taller> todos = List.of(taller(TALLER_ID), taller("t-2"));
		when(tallerRepository.findAll()).thenReturn(todos);

		assertThat(service.getAll()).containsExactlyElementsOf(todos);
	}

	/** El JwtFilter deja el email y las authorities del super_admin en el contexto. */
	private void autenticarSuperAdmin() {
		SecurityContextHolder.getContext().setAuthentication(
				new UsernamePasswordAuthenticationToken(EMAIL, null, RoleAuthorities.desde("super_admin")));
	}

	@Test
	void superAdminCreaTaller() {
		autenticarSuperAdmin();
		when(tallerRepository.save(any(Taller.class))).thenAnswer(inv -> inv.getArgument(0));

		Taller creado = service.create(taller(null));

		assertThat(creado.getId()).isNotBlank();
		assertThat(creado.getNombre()).isEqualTo("Taller null");
		verify(tallerRepository).save(creado);
	}

	@Test
	void adminScopedNoCreaTaller403() {
		SecurityContextHolder.getContext().setAuthentication(
				new UsernamePasswordAuthenticationToken(EMAIL, null, RoleAuthorities.desde("admin")));

		assertThatThrownBy(() -> service.create(taller(null)))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
		verify(tallerRepository, never()).save(any(Taller.class));
	}

	@Test
	void createConParentInexistenteDevuelve400() {
		autenticarSuperAdmin();
		Taller nuevo = taller(null);
		nuevo.setParentId("t-padre");
		when(tallerRepository.findById("t-padre")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.create(nuevo))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
		verify(tallerRepository, never()).save(any(Taller.class));
	}

	@Test
	void updateConCicloDirectoDevuelve400() {
		autenticarAdmin(TALLER_ID);
		Taller propio = taller(TALLER_ID);
		Taller otro = taller("t-2");
		otro.setParentId(TALLER_ID);
		when(tallerRepository.findById(TALLER_ID)).thenReturn(Optional.of(propio));
		when(tallerRepository.findById("t-2")).thenReturn(Optional.of(otro));

		Taller cambio = taller(TALLER_ID);
		cambio.setParentId("t-2");

		assertThatThrownBy(() -> service.update(TALLER_ID, cambio))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
		verify(tallerRepository, never()).save(any(Taller.class));
	}
}
