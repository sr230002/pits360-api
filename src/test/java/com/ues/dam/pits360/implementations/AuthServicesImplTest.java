package com.ues.dam.pits360.implementations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.ues.dam.pits360.dtos.AuthResponse;
import com.ues.dam.pits360.dtos.LoginRequest;
import com.ues.dam.pits360.dtos.RegisterDTO;
import com.ues.dam.pits360.dtos.ResetPasswordResultado;
import com.ues.dam.pits360.entities.Usuario;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.UsuarioRepository;
import com.ues.dam.pits360.services.CustomUserDetailServices;
import com.ues.dam.pits360.utilities.JwtUtil;

/**
 * Tests unitarios de AuthServicesImpl con Mockito puro (sin Spring).
 */
@ExtendWith(MockitoExtension.class)
class AuthServicesImplTest {

	private static final String TOKEN = "token-jwt-test";

	@Mock
	private AuthenticationManager authenticationManager;

	@Mock
	private CustomUserDetailServices customUserDetailServices;

	@Mock
	private JwtUtil jwtUtil;

	@Mock
	private UsuarioRepository usuarioRepository;

	@Mock
	private PasswordEncoder passwordEncoder;

	@InjectMocks
	private AuthServicesImpl service;

	@Test
	void registerOkDevuelveAuthResponseConToken() {
		when(usuarioRepository.existsByEmail("a@b.com")).thenReturn(false);
		when(passwordEncoder.encode("pass123")).thenReturn("hash");
		when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));
		when(jwtUtil.generateToken("a@b.com")).thenReturn(TOKEN);

		RegisterDTO dto = new RegisterDTO();
		dto.setNombre("Ana");
		dto.setEmail("a@b.com");
		dto.setPassword("pass123");

		AuthResponse resp = service.register(dto);

		assertThat(resp.getToken()).isEqualTo(TOKEN);
		assertThat(resp.getEmail()).isEqualTo("a@b.com");
		assertThat(resp.getRol()).isEqualTo("cliente");
	}

	@Test
	void registerConEmailExistenteLanza409() {
		when(usuarioRepository.existsByEmail("dup@b.com")).thenReturn(true);

		RegisterDTO dto = new RegisterDTO();
		dto.setNombre("Ana");
		dto.setEmail("dup@b.com");
		dto.setPassword("pass123");

		assertThatThrownBy(() -> service.register(dto))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.CONFLICT));
	}

	@Test
	void loginConBadCredentialsLanza401() {
		when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
				.thenThrow(new BadCredentialsException("mal"));

		LoginRequest req = new LoginRequest();
		req.setEmail("a@b.com");
		req.setPassword("mala");

		assertThatThrownBy(() -> service.login(req))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
	}

	@Test
	void loginOkDevuelveTokenYDatosDelUsuario() {
		when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
				.thenReturn(null);
		Usuario usuario = Usuario.builder()
				.id("id-1")
				.nombre("Ana")
				.email("login@b.com")
				.passwordHash("hash")
				.rol("cliente")
				.build();
		when(customUserDetailServices.findByEmail("login@b.com")).thenReturn(usuario);
		when(jwtUtil.generateToken("login@b.com")).thenReturn(TOKEN);

		LoginRequest req = new LoginRequest();
		req.setEmail("login@b.com");
		req.setPassword("buena");

		AuthResponse resp = service.login(req);

		assertThat(resp.getToken()).isEqualTo(TOKEN);
		assertThat(resp.getId()).isEqualTo("id-1");
	}

	@Test
	void logoutConTokenInvalidoLanza401() {
		when(jwtUtil.isValid(anyString())).thenReturn(false);

		assertThatThrownBy(() -> service.logout("token-malo"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
	}

	/** Servicio con BCrypt real: aquí importa que el hash guardado verifique. */
	private AuthServicesImpl serviceConBcryptReal(PasswordEncoder encoder) {
		return new AuthServicesImpl(authenticationManager, customUserDetailServices, jwtUtil,
				usuarioRepository, encoder);
	}

	@Test
	void forgotPasswordNoTocaLaCuentaNiEjecutaBcrypt() {
		service.solicitarReset("  Quien@Sea.com ");

		verify(usuarioRepository, never()).findByEmail(anyString());
		verify(usuarioRepository, never()).save(any(Usuario.class));
		verify(passwordEncoder, never()).encode(anyString());
	}

	@Test
	void resetAdminDevuelveLaClaveYGuardaSuHash() {
		Usuario usuario = Usuario.builder()
				.id("id-1")
				.nombre("Ana")
				.email("reset@b.com")
				.passwordHash("hash-viejo")
				.rol("cliente")
				.build();
		when(usuarioRepository.findById("id-1")).thenReturn(Optional.of(usuario));
		when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));
		PasswordEncoder encoder = new BCryptPasswordEncoder();

		ResetPasswordResultado res = serviceConBcryptReal(encoder).resetPasswordAdmin("id-1");

		assertThat(res.email()).isEqualTo("reset@b.com");
		assertThat(res.passwordTemporal()).hasSizeGreaterThanOrEqualTo(8);
		assertThat(res.passwordTemporal()).containsPattern("[A-Za-z]").containsPattern("[0-9]");
		assertThat(encoder.matches(res.passwordTemporal(), usuario.getPasswordHash())).isTrue();
	}

	@Test
	void resetAdminDeUsuarioInexistenteLanza404() {
		when(usuarioRepository.findById("nadie")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.resetPasswordAdmin("nadie"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
		verify(usuarioRepository, never()).save(any(Usuario.class));
	}
}
