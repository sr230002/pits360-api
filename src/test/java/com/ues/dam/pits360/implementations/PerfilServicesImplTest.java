package com.ues.dam.pits360.implementations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.ues.dam.pits360.dtos.PerfilRequest;
import com.ues.dam.pits360.dtos.PerfilResultado;
import com.ues.dam.pits360.entities.Usuario;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.UsuarioRepository;
import com.ues.dam.pits360.utilities.JwtUtil;

/**
 * Tests unitarios de PerfilServicesImpl con Mockito puro (sin Spring).
 * El PasswordEncoder es real (BCrypt) para no fingir el hashing ni la verificación.
 */
@ExtendWith(MockitoExtension.class)
class PerfilServicesImplTest {

	private static final String EMAIL = "ana@b.com";
	private static final String PASSWORD_ACTUAL = "claveActual1";
	private static final String TOKEN = "token-jwt-test";

	@Mock
	private UsuarioRepository usuarioRepository;

	@Mock
	private JwtUtil jwtUtil;

	private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

	private PerfilServicesImpl service;

	@BeforeEach
	void setUp() {
		service = new PerfilServicesImpl(usuarioRepository, passwordEncoder, jwtUtil);
	}

	private Usuario usuario() {
		return Usuario.builder()
				.id("id-1")
				.nombre("Ana")
				.email(EMAIL)
				.passwordHash(passwordEncoder.encode(PASSWORD_ACTUAL))
				.rol("cliente")
				.telefono("70000000")
				.ciudad("San Salvador")
				.fotoUrl("https://foto/vieja.png")
				.build();
	}

	private PerfilRequest request() {
		return new PerfilRequest();
	}

	@Test
	void actualizarDatosBasicosConservaEmailYNoEmiteToken() {
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario()));
		when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

		PerfilRequest req = request();
		req.setNombre("  Ana María  ");
		req.setTelefono("  71111111 ");
		req.setCiudad("  Santa Ana ");
		req.setFotoUrl("  https://foto/nueva.png  ");
		req.setEmail("  ANA@B.COM ");

		PerfilResultado resultado = service.actualizar("  Ana@B.com  ", req);

		assertThat(resultado.token()).isNull();
		assertThat(resultado.usuario().getEmail()).isEqualTo(EMAIL);
		assertThat(resultado.usuario().getNombre()).isEqualTo("Ana María");
		assertThat(resultado.usuario().getTelefono()).isEqualTo("71111111");
		assertThat(resultado.usuario().getCiudad()).isEqualTo("Santa Ana");
		assertThat(resultado.usuario().getFotoUrl()).isEqualTo("https://foto/nueva.png");
		verify(usuarioRepository).findByEmail(EMAIL);
		verify(usuarioRepository, never()).existsByEmail(anyString());
	}

	@Test
	void fotoEnBlancoBorraLaFoto() {
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario()));
		when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

		PerfilRequest req = request();
		req.setFotoUrl("   ");

		PerfilResultado resultado = service.actualizar(EMAIL, req);

		assertThat(resultado.usuario().getFotoUrl()).isNull();
	}

	@Test
	void fotoNulaConservaLaFotoAnterior() {
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario()));
		when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

		PerfilRequest req = request();
		req.setFotoUrl(null);

		PerfilResultado resultado = service.actualizar(EMAIL, req);

		assertThat(resultado.usuario().getFotoUrl()).isEqualTo("https://foto/vieja.png");
	}

	@Test
	void emailOcupadoLanza409YNoGuarda() {
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario()));
		when(usuarioRepository.existsByEmail("ocupado@b.com")).thenReturn(true);

		PerfilRequest req = request();
		req.setEmail("Ocupado@B.com");

		assertThatThrownBy(() -> service.actualizar(EMAIL, req))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.CONFLICT));
		verify(usuarioRepository, never()).save(any(Usuario.class));
	}

	@Test
	void emailNuevoLibreActualizaYEmiteToken() {
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario()));
		when(usuarioRepository.existsByEmail("nuevo@b.com")).thenReturn(false);
		when(jwtUtil.generateToken("nuevo@b.com")).thenReturn(TOKEN);
		when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

		PerfilRequest req = request();
		req.setEmail(" Nuevo@B.com ");

		PerfilResultado resultado = service.actualizar(EMAIL, req);

		assertThat(resultado.usuario().getEmail()).isEqualTo("nuevo@b.com");
		assertThat(resultado.token()).isEqualTo(TOKEN);
		verify(jwtUtil).generateToken("nuevo@b.com");
	}

	@Test
	void passwordActualIncorrectaLanza401YNoGuarda() {
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario()));

		PerfilRequest req = request();
		req.setPasswordActual("noEsLaClave1");
		req.setPasswordNueva("nuevaClave1");

		assertThatThrownBy(() -> service.actualizar(EMAIL, req))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
		verify(usuarioRepository, never()).save(any(Usuario.class));
	}

	@ParameterizedTest(name = "passwordNueva = {0}")
	@CsvSource({
			"corta",
			"sinDigitos",
			"12345678"
	})
	void passwordNuevaDebilLanza400(String passwordNueva) {
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario()));

		PerfilRequest req = request();
		req.setPasswordActual(PASSWORD_ACTUAL);
		req.setPasswordNueva(passwordNueva);

		assertThatThrownBy(() -> service.actualizar(EMAIL, req))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
		verify(usuarioRepository, never()).save(any(Usuario.class));
	}

	@Test
	void passwordNuevaValidaGuardaHashVerificable() {
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario()));
		when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

		PerfilRequest req = request();
		req.setPasswordActual(PASSWORD_ACTUAL);
		req.setPasswordNueva("nuevaClave9");

		PerfilResultado resultado = service.actualizar(EMAIL, req);

		String hash = resultado.usuario().getPasswordHash();
		assertThat(hash).startsWith("$2");
		assertThat(passwordEncoder.matches("nuevaClave9", hash)).isTrue();
		assertThat(passwordEncoder.matches(PASSWORD_ACTUAL, hash)).isFalse();
	}

	@Test
	void usuarioInexistenteLanza404() {
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.actualizar(EMAIL, request()))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
		verify(usuarioRepository, never()).save(any(Usuario.class));
	}
}
