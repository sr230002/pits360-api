package com.ues.dam.pits360.implementations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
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
import org.springframework.security.crypto.password.PasswordEncoder;

import com.ues.dam.pits360.configs.RoleAuthorities;
import com.ues.dam.pits360.dtos.TecnicoRequest;
import com.ues.dam.pits360.dtos.TecnicoUpdateRequest;
import com.ues.dam.pits360.entities.Usuario;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.TallerRepository;
import com.ues.dam.pits360.repositories.UsuarioRepository;

/**
 * CRUD de técnicos por el admin: rol fijo, email único, taller existente,
 * política de contraseña y edición selectiva.
 */
@ExtendWith(MockitoExtension.class)
class TecnicosServicesTest {

	private static final String ID = "123e4567-e89b-12d3-a456-426614174000";
	private static final String TALLER_ID = "taller-1";

	@Mock
	private UsuarioRepository usuarioRepository;
	@Mock
	private TallerRepository tallerRepository;
	@Mock
	private PasswordEncoder passwordEncoder;

	@InjectMocks
	private UsuariosServicesImpl service;

	private static final String ADMIN_EMAIL = "admin@x.com";

	@AfterEach
	void limpiarContexto() {
		SecurityContextHolder.clearContext();
	}

	/** Admin de sucursal autenticado: el JwtFilter deja el email en el contexto. */
	private void autenticarAdminDeTaller() {
		autenticar(ADMIN_EMAIL, "admin");
		when(usuarioRepository.findByEmail(ADMIN_EMAIL)).thenReturn(Optional.of(Usuario.builder()
				.id("admin-1").email(ADMIN_EMAIL).rol("admin").tallerId(TALLER_ID).build()));
	}

	/** Autentica sin stub del repositorio (el servicio no lo consulta en ese caso). */
	private void autenticar(String email, String rol) {
		SecurityContextHolder.getContext().setAuthentication(
				new UsernamePasswordAuthenticationToken(email, null, RoleAuthorities.desde(rol)));
	}

	private TecnicoRequest alta(String password) {
		TecnicoRequest request = new TecnicoRequest();
		request.setNombre(" Ana ");
		request.setEmail("TECNICO@X.COM ");
		request.setPassword(password);
		request.setTelefono(" 77712345 ");
		request.setTallerId(TALLER_ID);
		return request;
	}

	private Usuario tecnico(String rol) {
		return Usuario.builder()
				.id(ID)
				.nombre("Ana")
				.email("ana@x.com")
				.passwordHash("hash-viejo")
				.rol(rol)
				.tallerId(TALLER_ID)
				.build();
	}

	@Test
	void altaValidaCreaTecnicoConRolFijoYHashBcrypt() {
		when(usuarioRepository.existsByEmail("tecnico@x.com")).thenReturn(false);
		when(tallerRepository.existsById(TALLER_ID)).thenReturn(true);
		when(passwordEncoder.encode("secreta1")).thenReturn("hash-bcrypt");
		when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

		Usuario creado = service.crearTecnico(alta("secreta1"));

		assertThat(creado.getId()).isNotBlank();
		assertThat(creado.getNombre()).isEqualTo("Ana");
		assertThat(creado.getEmail()).isEqualTo("tecnico@x.com");
		assertThat(creado.getPasswordHash()).isEqualTo("hash-bcrypt");
		assertThat(creado.getRol()).isEqualTo("tecnico");
		assertThat(creado.getTelefono()).isEqualTo("77712345");
		assertThat(creado.getTallerId()).isEqualTo(TALLER_ID);
		verify(usuarioRepository).save(any(Usuario.class));
	}

	@Test
	void emailDuplicadoDevuelve409() {
		when(usuarioRepository.existsByEmail("tecnico@x.com")).thenReturn(true);

		assertThatThrownBy(() -> service.crearTecnico(alta("secreta1")))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.CONFLICT));
		verify(usuarioRepository, never()).save(any());
	}

	@Test
	void tallerInexistenteDevuelve400() {
		when(tallerRepository.existsById(TALLER_ID)).thenReturn(false);

		assertThatThrownBy(() -> service.crearTecnico(alta("secreta1")))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
		verify(usuarioRepository, never()).save(any());
	}

	@Test
	void passwordDebilDevuelve400() {
		when(tallerRepository.existsById(TALLER_ID)).thenReturn(true);

		assertThatThrownBy(() -> service.crearTecnico(alta("corta")))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
		verify(passwordEncoder, never()).encode(anyString());
		verify(usuarioRepository, never()).save(any());
	}

	@Test
	void updateSinPasswordConservaElHash() {
		Usuario existente = tecnico("tecnico");
		when(usuarioRepository.findById(ID)).thenReturn(Optional.of(existente));
		when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

		TecnicoUpdateRequest request = new TecnicoUpdateRequest();
		request.setNombre(" Ana María ");
		request.setTelefono(" 999 ");

		Usuario actualizado = service.actualizarTecnico(ID, request);

		assertThat(actualizado.getPasswordHash()).isEqualTo("hash-viejo");
		assertThat(actualizado.getNombre()).isEqualTo("Ana María");
		assertThat(actualizado.getTelefono()).isEqualTo("999");
		assertThat(actualizado.getEmail()).isEqualTo("ana@x.com");
		assertThat(actualizado.getRol()).isEqualTo("tecnico");
		verify(passwordEncoder, never()).encode(anyString());
	}

	@Test
	void updateConPasswordLoCambia() {
		Usuario existente = tecnico("tecnico");
		when(usuarioRepository.findById(ID)).thenReturn(Optional.of(existente));
		when(passwordEncoder.encode("nueva123")).thenReturn("hash-nuevo");
		when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

		TecnicoUpdateRequest request = new TecnicoUpdateRequest();
		request.setPassword("nueva123");

		Usuario actualizado = service.actualizarTecnico(ID, request);

		assertThat(actualizado.getPasswordHash()).isEqualTo("hash-nuevo");
	}

	@Test
	void updateDeUnAdminDevuelve400() {
		when(usuarioRepository.findById(ID)).thenReturn(Optional.of(tecnico("admin")));

		TecnicoUpdateRequest request = new TecnicoUpdateRequest();
		request.setNombre("Otro");

		assertThatThrownBy(() -> service.actualizarTecnico(ID, request))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
		verify(usuarioRepository, never()).save(any());
	}

	@Test
	void updateConRolPromueveAAdminYPermiteRevertir() {
		SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
				"root@x.com", null, RoleAuthorities.desde("super_admin")));
		when(usuarioRepository.findByEmail("root@x.com")).thenReturn(Optional.of(Usuario.builder()
				.id("root-1").email("root@x.com").rol("super_admin").build()));
		Usuario cliente = Usuario.builder()
				.id(ID)
				.nombre("Ana")
				.email("ana@x.com")
				.passwordHash("hash-viejo")
				.rol("cliente")
				.build();
		when(usuarioRepository.findById(ID)).thenReturn(Optional.of(cliente));
		when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

		TecnicoUpdateRequest promover = new TecnicoUpdateRequest();
		promover.setRol(" Admin ");
		assertThat(service.actualizarTecnico(ID, promover).getRol()).isEqualTo("admin");
		assertThat(cliente.getPasswordHash()).isEqualTo("hash-viejo");

		TecnicoUpdateRequest revertir = new TecnicoUpdateRequest();
		revertir.setRol("cliente");
		assertThat(service.actualizarTecnico(ID, revertir).getRol()).isEqualTo("cliente");
	}

	@Test
	void adminDeTallerNoPromueveAAdmin403() {
		autenticarAdminDeTaller();
		when(usuarioRepository.findById(ID)).thenReturn(Optional.of(tecnico("tecnico")));

		TecnicoUpdateRequest promover = new TecnicoUpdateRequest();
		promover.setRol("admin");

		assertThatThrownBy(() -> service.actualizarTecnico(ID, promover))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
		verify(usuarioRepository, never()).save(any());
	}

	@Test
	void updateConRolInvalidoLanza400() {		when(usuarioRepository.findById(ID)).thenReturn(Optional.of(tecnico("tecnico")));

		TecnicoUpdateRequest request = new TecnicoUpdateRequest();
		request.setRol("superadmin");

		assertThatThrownBy(() -> service.actualizarTecnico(ID, request))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
		verify(usuarioRepository, never()).save(any());
	}

	@Test
	void getAllConRolYTallerFiltraPorAmbos() {
		List<Usuario> tecnicos = List.of(tecnico("tecnico"));
		when(usuarioRepository.findByRolAndTallerId("tecnico", TALLER_ID)).thenReturn(tecnicos);

		assertThat(service.getAll(" tecnico ", TALLER_ID)).containsExactlyElementsOf(tecnicos);
	}

	@Test
	void getAllSinTallerSeQuedaEnElRol() {
		List<Usuario> todos = List.of(tecnico("tecnico"));
		when(usuarioRepository.findByRol("tecnico")).thenReturn(todos);

		assertThat(service.getAll("tecnico", null)).containsExactlyElementsOf(todos);
	}

	@Test
	void adminConTallerSoloListaTecnicosDeSuTaller() {
		autenticarAdminDeTaller();
		List<Usuario> tecnicos = List.of(tecnico("tecnico"));
		when(usuarioRepository.findByRolAndTallerId("tecnico", TALLER_ID)).thenReturn(tecnicos);

		assertThat(service.getAll("tecnico", null)).containsExactlyElementsOf(tecnicos);
	}

	@Test
	void adminConTallerNoListaClientes() {
		autenticarAdminDeTaller();

		assertThat(service.getAll("cliente", null)).isEmpty();
	}

	@Test
	void adminConTallerNoListaUsuariosDeOtroTaller() {
		autenticarAdminDeTaller();

		assertThatThrownBy(() -> service.getAll("tecnico", "taller-2"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void adminConTallerCreaTecnicoSoloEnSuTaller() {
		autenticarAdminDeTaller();
		when(usuarioRepository.existsByEmail("tecnico@x.com")).thenReturn(false);

		TecnicoRequest request = alta("secreta1");
		request.setTallerId("taller-2");

		assertThatThrownBy(() -> service.crearTecnico(request))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
		verify(usuarioRepository, never()).save(any());
	}

	@Test
	void adminConTallerFuerzaSuTallerAlCrearTecnico() {
		autenticarAdminDeTaller();
		when(usuarioRepository.existsByEmail("tecnico@x.com")).thenReturn(false);
		when(tallerRepository.existsById(TALLER_ID)).thenReturn(true);
		when(passwordEncoder.encode("secreta1")).thenReturn("hash-bcrypt");
		when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

		TecnicoRequest request = alta("secreta1");
		request.setTallerId(" ");

		assertThat(service.crearTecnico(request).getTallerId()).isEqualTo(TALLER_ID);
	}

	@Test
	void adminConTallerNoLeeUsuarioDeOtroTaller() {
		autenticarAdminDeTaller();
		when(usuarioRepository.findById(ID)).thenReturn(Optional.of(Usuario.builder()
				.id(ID).email("otro@x.com").rol("tecnico").tallerId("taller-2").build()));

		assertThatThrownBy(() -> service.getById(ID))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void adminConTallerLeeUsuarioDeSuTaller() {
		autenticarAdminDeTaller();
		when(usuarioRepository.findById(ID)).thenReturn(Optional.of(tecnico("tecnico")));

		assertThat(service.getById(ID).getTallerId()).isEqualTo(TALLER_ID);
	}

	@Test
	void adminConTallerLeeClienteSinTaller() {
		autenticar(ADMIN_EMAIL, "admin");
		when(usuarioRepository.findById(ID)).thenReturn(Optional.of(Usuario.builder()
				.id(ID).nombre("Cliente").email("cliente@x.com").rol("cliente").build()));

		assertThat(service.getById(ID).getNombre()).isEqualTo("Cliente");
	}

	@Test
	void adminConTallerEditaClienteSinTaller() {
		autenticarAdminDeTaller();
		Usuario cliente = Usuario.builder()
				.id(ID)
				.nombre("Cliente")
				.email("cliente@x.com")
				.passwordHash("hash-viejo")
				.rol("cliente")
				.build();
		when(usuarioRepository.findById(ID)).thenReturn(Optional.of(cliente));
		when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

		TecnicoUpdateRequest request = new TecnicoUpdateRequest();
		request.setNombre(" Cliente Dos ");
		request.setRol("cliente");

		Usuario actualizado = service.actualizarTecnico(ID, request);

		assertThat(actualizado.getNombre()).isEqualTo("Cliente Dos");
		assertThat(actualizado.getTallerId()).isNull();
		assertThat(actualizado.getRol()).isEqualTo("cliente");
	}

	@Test
	void superAdminCreaAdminLigadoATaller() {
		autenticar("root@x.com", "super_admin");
		when(usuarioRepository.findByEmail("root@x.com")).thenReturn(Optional.of(Usuario.builder()
				.id("root-1").email("root@x.com").rol("super_admin").build()));
		when(usuarioRepository.existsByEmail("tecnico@x.com")).thenReturn(false);
		when(tallerRepository.existsById(TALLER_ID)).thenReturn(true);
		when(passwordEncoder.encode("secreta1")).thenReturn("hash-bcrypt");
		when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

		TecnicoRequest request = alta("secreta1");
		request.setRol(" Admin ");

		Usuario creado = service.crearTecnico(request);

		assertThat(creado.getRol()).isEqualTo("admin");
		assertThat(creado.getTallerId()).isEqualTo(TALLER_ID);
		verify(usuarioRepository).save(any(Usuario.class));
	}

	@Test
	void adminDeTallerNoCreaAdmin403() {
		autenticar(ADMIN_EMAIL, "admin");

		TecnicoRequest request = alta("secreta1");
		request.setRol("admin");

		assertThatThrownBy(() -> service.crearTecnico(request))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
		verify(usuarioRepository, never()).save(any());
	}

	@Test
	void altaSinRolSigueSiendoTecnico() {
		when(usuarioRepository.existsByEmail("tecnico@x.com")).thenReturn(false);
		when(tallerRepository.existsById(TALLER_ID)).thenReturn(true);
		when(passwordEncoder.encode("secreta1")).thenReturn("hash-bcrypt");
		when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

		TecnicoRequest request = alta("secreta1");
		request.setRol(null);

		assertThat(service.crearTecnico(request).getRol()).isEqualTo("tecnico");
	}

	@Test
	void altaConRolInvalidoDevuelve400() {
		TecnicoRequest request = alta("secreta1");
		request.setRol("super_admin");

		assertThatThrownBy(() -> service.crearTecnico(request))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
		verify(usuarioRepository, never()).save(any());
	}

	@Test
	void altaDeAdminConTallerInexistenteDevuelve400() {
		autenticar("root@x.com", "super_admin");
		when(usuarioRepository.findByEmail("root@x.com")).thenReturn(Optional.of(Usuario.builder()
				.id("root-1").email("root@x.com").rol("super_admin").build()));
		when(usuarioRepository.existsByEmail("tecnico@x.com")).thenReturn(false);
		when(tallerRepository.existsById(TALLER_ID)).thenReturn(false);

		TecnicoRequest request = alta("secreta1");
		request.setRol("admin");

		assertThatThrownBy(() -> service.crearTecnico(request))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
		verify(usuarioRepository, never()).save(any());
	}
}
