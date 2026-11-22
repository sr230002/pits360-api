package com.ues.dam.pits360.implementations;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ues.dam.pits360.dtos.TecnicoRequest;
import com.ues.dam.pits360.dtos.TecnicoUpdateRequest;
import com.ues.dam.pits360.entities.Usuario;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.TallerRepository;
import com.ues.dam.pits360.repositories.UsuarioRepository;
import com.ues.dam.pits360.services.UsuariosServices;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class UsuariosServicesImpl implements UsuariosServices {

	private static final Set<String> ROLES_VALIDOS = Set.of("cliente", "tecnico", "admin");
	private static final String ROL_TECNICO = "tecnico";
	private static final int MIN_PASSWORD_LENGTH = 8;

	private final UsuarioRepository usuarioRepository;
	private final TallerRepository tallerRepository;
	private final PasswordEncoder passwordEncoder;

	@Override
	@Transactional(readOnly = true)
	public List<Usuario> getAll(String rol, String tallerId) {
		if (rol == null || rol.isBlank()) {
			return usuarioRepository.findAll();
		}
		String normalizado = rol.trim().toLowerCase();
		if (!ROLES_VALIDOS.contains(normalizado)) {
			throw new ApiException(HttpStatus.BAD_REQUEST,
					"Rol inválido: usa cliente|tecnico|admin");
		}
		if (tallerId != null && !tallerId.isBlank()) {
			return usuarioRepository.findByRolAndTallerId(normalizado, tallerId.trim());
		}
		return usuarioRepository.findByRol(normalizado);
	}

	@Override
	@Transactional(readOnly = true)
	public Usuario getById(String id) {
		return usuarioRepository.findById(id)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
						"Usuario no encontrado: " + id));
	}

	@Override
	@Transactional
	public Usuario crearTecnico(TecnicoRequest request) {
		if (!informado(request.getNombre())) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "El nombre es obligatorio.");
		}
		if (!informado(request.getEmail())) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "El email es obligatorio.");
		}
		String email = request.getEmail().trim().toLowerCase();
		if (usuarioRepository.existsByEmail(email)) {
			throw new ApiException(HttpStatus.CONFLICT, "El email ya está registrado: " + email);
		}
		validarTaller(request.getTallerId());
		validarPassword(request.getPassword());

		Usuario tecnico = Usuario.builder()
				.id(UUID.randomUUID().toString())
				.nombre(request.getNombre().trim())
				.email(email)
				.passwordHash(passwordEncoder.encode(request.getPassword()))
				.rol(ROL_TECNICO)
				.telefono(informado(request.getTelefono()) ? request.getTelefono().trim() : null)
				.tallerId(request.getTallerId().trim())
				.build();

		Usuario saved = usuarioRepository.save(tecnico);
		log.info("Técnico creado: {}", email);
		return saved;
	}

	@Override
	@Transactional
	public Usuario actualizarTecnico(String id, TecnicoUpdateRequest request) {
		Usuario usuario = getById(id);
		String rolNuevo = normalizarRol(request.getRol());
		// Un usuario que no es técnico solo se puede editar si se le cambia el
		// rol (promover un cliente a admin, p. ej.).
		if (!ROL_TECNICO.equals(usuario.getRol()) && rolNuevo == null) {
			throw new ApiException(HttpStatus.BAD_REQUEST,
					"El usuario no es un técnico: " + id);
		}

		if (rolNuevo != null) {
			usuario.setRol(rolNuevo);
		}
		if (informado(request.getNombre())) {
			usuario.setNombre(request.getNombre().trim());
		}
		if (informado(request.getTelefono())) {
			usuario.setTelefono(request.getTelefono().trim());
		}
		if (informado(request.getTallerId())) {
			validarTaller(request.getTallerId());
			usuario.setTallerId(request.getTallerId().trim());
		}
		if (informado(request.getPassword())) {
			validarPassword(request.getPassword());
			usuario.setPasswordHash(passwordEncoder.encode(request.getPassword()));
		}

		Usuario saved = usuarioRepository.save(usuario);
		log.info("Técnico actualizado: {}", id);
		return saved;
	}

	/** Rol válido normalizado, o {@code null} si el campo no viene. */
	private String normalizarRol(String rol) {
		if (!informado(rol)) {
			return null;
		}
		String normalizado = rol.trim().toLowerCase();
		if (!ROLES_VALIDOS.contains(normalizado)) {
			throw new ApiException(HttpStatus.BAD_REQUEST,
					"Rol inválido: usa cliente|tecnico|admin");
		}
		return normalizado;
	}

	/** Política de contraseñas: 8+ caracteres, al menos una letra y un número. */
	private void validarPassword(String password) {
		if (password == null || password.length() < MIN_PASSWORD_LENGTH
				|| password.chars().noneMatch(Character::isLetter)
				|| password.chars().noneMatch(Character::isDigit)) {
			throw new ApiException(HttpStatus.BAD_REQUEST,
					"La contraseña debe tener al menos 8 caracteres, una letra y un número");
		}
	}

	/** El taller debe existir; un técnico siempre pertenece a uno. */
	private void validarTaller(String tallerId) {
		if (!informado(tallerId)) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "El taller es obligatorio.");
		}
		if (!tallerRepository.existsById(tallerId.trim())) {
			throw new ApiException(HttpStatus.BAD_REQUEST,
					"Taller no encontrado: " + tallerId);
		}
	}

	/** true si el campo viene informado (no nulo ni en blanco). */
	private boolean informado(String valor) {
		return valor != null && !valor.isBlank();
	}
}
