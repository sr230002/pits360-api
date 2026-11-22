package com.ues.dam.pits360.implementations;

import java.security.SecureRandom;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ues.dam.pits360.dtos.AuthResponse;
import com.ues.dam.pits360.dtos.LoginRequest;
import com.ues.dam.pits360.dtos.RegisterDTO;
import com.ues.dam.pits360.dtos.ResetPasswordResultado;
import com.ues.dam.pits360.entities.Usuario;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.UsuarioRepository;
import com.ues.dam.pits360.services.AuthServices;
import com.ues.dam.pits360.services.CustomUserDetailServices;
import com.ues.dam.pits360.utilities.JwtUtil;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Implementación de los casos de uso de autenticación.
 *
 * <p>
 * El login delega en el {@link AuthenticationManager} de Spring Security (así
 * la contraseña se compara con el hash almacenado, sin prefijo {@code {bcrypt}}
 * porque el {@link PasswordEncoder} es BCrypt puro). El registro codifica la
 * contraseña, genera el UUID en el servidor y asigna siempre el rol
 * "cliente"; nunca devuelve el password.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServicesImpl implements AuthServices {

	private static final String ROL_DEFAULT = "cliente";

	/** Alfabeto sin caracteres confundibles (I, O, 0, 1). */
	private static final String LETRAS_TEMPORAL = "ABCDEFGHJKLMNPQRSTUVWXYZ";
	private static final String DIGITOS_TEMPORAL = "23456789";
	private static final SecureRandom RANDOM = new SecureRandom();

	private final AuthenticationManager authenticationManager;
	private final CustomUserDetailServices customUserDetailServices;
	private final JwtUtil jwtUtil;
	private final UsuarioRepository usuarioRepository;
	private final PasswordEncoder passwordEncoder;

	@Override
	public AuthResponse login(LoginRequest request) {
		String email = normalizeEmail(request.getEmail());
		try {
			authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(email, request.getPassword()));
		} catch (AuthenticationException e) {
			log.debug("Login fallido ({}) para {}", e.getClass().getSimpleName(), email);
			throw new ApiException(HttpStatus.UNAUTHORIZED, "Credenciales inválidas");
		}

		Usuario entity = customUserDetailServices.findByEmail(email);
		log.info("Login correcto para {}", email);
		return respuesta(jwtUtil.generateToken(entity.getEmail()), entity);
	}

	@Override
	public AuthResponse register(RegisterDTO dto) {
		String email = normalizeEmail(dto.getEmail());
		if (usuarioRepository.existsByEmail(email)) {
			throw new ApiException(HttpStatus.CONFLICT, "El email ya está registrado: " + email);
		}

		Usuario entity = Usuario.builder()
				.id(UUID.randomUUID().toString())
				.nombre(dto.getNombre().trim())
				.email(email)
				.passwordHash(passwordEncoder.encode(dto.getPassword()))
				.rol(ROL_DEFAULT)
				.telefono(dto.getTelefono() == null || dto.getTelefono().isBlank() ? null : dto.getTelefono().trim())
				.build();

		Usuario saved = usuarioRepository.save(entity);
		log.info("Usuario registrado: {}", email);
		return respuesta(jwtUtil.generateToken(saved.getEmail()), saved);
	}

	@Override
	public AuthResponse me(String email) {
		String normalized = normalizeEmail(email);
		Usuario entity = usuarioRepository.findByEmail(normalized)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
						"Usuario no encontrado: " + normalized));
		log.debug("Perfil obtenido para {}", normalized);
		return respuesta(null, entity);
	}

	@Override
	public Map<String, Object> verifyToken(String email) {
		log.debug("Token verificado para {}", email);
		return Map.of("valid", true, "email", email);
	}

	/**
	 * {@inheritDoc}
	 *
	 * <p>
	 * Sin blacklist: la API es stateless, así que el token sigue siendo válido
	 * hasta que expira y es el cliente quien debe descartarlo.
	 */
	@Override
	public String logout(String token) {
		if (token == null || token.isBlank()) {
			throw new ApiException(HttpStatus.UNAUTHORIZED, "No se recibió el token de sesión.");
		}
		if (!jwtUtil.isValid(token)) {
			throw new ApiException(HttpStatus.UNAUTHORIZED, "Token inválido o expirado.");
		}
		log.debug("Logout para {}", jwtUtil.extractEmail(token));
		return "Sesión cerrada correctamente";
	}

	@Override
	public void solicitarReset(String email) {
		// Endpoint anónimo: sin mailer no hay entrega segura y rotar el hash
		// ajeno sería un DoS de bloqueo (además de coste BCrypt y enumeración
		// por timing). No se toca la cuenta; el reset real lo hace un admin.
		// El email no se loguea (PII).
		log.info("Solicitud de reset de contraseña recibida (sin cambios)");
	}

	@Override
	@Transactional
	public ResetPasswordResultado resetPasswordAdmin(String usuarioId) {
		Usuario entity = usuarioRepository.findById(usuarioId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
						"Usuario no encontrado: " + usuarioId));
		String temporal = passwordTemporal();
		entity.setPasswordHash(passwordEncoder.encode(temporal));
		usuarioRepository.save(entity);
		log.info("Reset manual de contraseña por admin: {}", entity.getEmail());
		return new ResetPasswordResultado(entity.getEmail(), temporal);
	}

	/** Clave de un solo uso: letras + dígitos, cumple la política (8+, letra y dígito). */
	private String passwordTemporal() {
		StringBuilder sb = new StringBuilder("Pits-");
		for (int i = 0; i < 4; i++) {
			sb.append(LETRAS_TEMPORAL.charAt(RANDOM.nextInt(LETRAS_TEMPORAL.length())));
		}
		for (int i = 0; i < 2; i++) {
			sb.append(DIGITOS_TEMPORAL.charAt(RANDOM.nextInt(DIGITOS_TEMPORAL.length())));
		}
		return sb.append('!').toString();
	}

	/** Trim + minúsculas: el email se guarda y se busca normalizado. */
	private String normalizeEmail(String email) {
		return email == null ? null : email.trim().toLowerCase();
	}

	/** AuthResponse con los datos públicos del usuario; {@code token} puede ir null. */
	private AuthResponse respuesta(String token, Usuario usuario) {
		return new AuthResponse(token, usuario.getId(), usuario.getNombre(), usuario.getEmail(),
				usuario.getRol(), usuario.getTelefono(), usuario.getCiudad(),
				usuario.getFotoUrl(), usuario.getTallerId());
	}
}
