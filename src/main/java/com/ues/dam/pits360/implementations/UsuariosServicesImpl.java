package com.ues.dam.pits360.implementations;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ues.dam.pits360.configs.AdminScope;
import com.ues.dam.pits360.configs.RoleAuthorities;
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

	private static final Set<String> ROLES_VALIDOS = Set.of("cliente", "tecnico", "admin", "super_admin");
	/** Roles que solo un super_admin puede conceder. */
	private static final Set<String> ROLES_PRIVILEGIADOS = Set.of("admin", "super_admin");
	private static final String ROL_TECNICO = "tecnico";
	/** Roles que se pueden conceder al dar de alta staff. */
	private static final Set<String> ROLES_CREACION = Set.of(ROL_TECNICO, "admin");
	private static final int MIN_PASSWORD_LENGTH = 8;

	private final UsuarioRepository usuarioRepository;
	private final TallerRepository tallerRepository;
	private final PasswordEncoder passwordEncoder;

	@Override
	@Transactional(readOnly = true)
	public List<Usuario> getAll(String rol, String tallerId) {
		Optional<String> tallerAdmin = AdminScope.tallerDelAdminAutenticado(usuarioRepository);
		if (rol == null || rol.isBlank()) {
			return tallerAdmin.map(t -> usuarioRepository.findByTallerId(t).stream()
					.filter(u -> !"cliente".equals(RoleAuthorities.normalizar(u.getRol())))
					.toList()).orElseGet(usuarioRepository::findAll);
		}
		String normalizado = rol.trim().toLowerCase();
		if (!ROLES_VALIDOS.contains(normalizado)) {
			throw new ApiException(HttpStatus.BAD_REQUEST,
					"Rol inválido: usa cliente|tecnico|admin|super_admin");
		}
		if (tallerAdmin.isPresent()) {
			String propio = tallerAdmin.get();
			if (tallerId != null && !tallerId.isBlank() && !propio.equals(tallerId.trim())) {
				throw new ApiException(HttpStatus.FORBIDDEN,
						"No tienes permisos para recursos de otro taller");
			}
			// Los clientes no pertenecen a un taller: el admin scoped no los lista.
			if ("cliente".equals(normalizado)) {
				return List.of();
			}
			return usuarioRepository.findByRolAndTallerId(normalizado, propio);
		}
		if (tallerId != null && !tallerId.isBlank()) {
			return usuarioRepository.findByRolAndTallerId(normalizado, tallerId.trim());
		}
		return usuarioRepository.findByRol(normalizado);
	}

	@Override
	@Transactional(readOnly = true)
	public Usuario getById(String id) {
		Usuario usuario = usuarioRepository.findById(id)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
						"Usuario no encontrado: " + id));
		// Un admin de sucursal no lee usuarios de otro taller. Un cliente no tiene
		// taller: su nombre es dato público y el admin scoped sí puede leerlo.
		if (informado(usuario.getTallerId())
				&& !AdminScope.permite(AdminScope.tallerDelAdminAutenticado(usuarioRepository),
						usuario.getTallerId())) {
			throw new ApiException(HttpStatus.FORBIDDEN,
					"No puedes gestionar usuarios de otro taller: " + id);
		}
		return usuario;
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
		String rol = normalizarRolCreacion(request.getRol());
		// Solo un super_admin concede roles privilegiados.
		if (ROLES_PRIVILEGIADOS.contains(rol) && !RoleAuthorities.esSuperAdminAutenticado()) {
			throw new ApiException(HttpStatus.FORBIDDEN,
					"Solo un super_admin puede crear el rol " + rol);
		}
		String email = request.getEmail().trim().toLowerCase();
		if (usuarioRepository.existsByEmail(email)) {
			throw new ApiException(HttpStatus.CONFLICT, "El email ya está registrado: " + email);
		}
		// Un admin de sucursal solo crea staff en su propio taller.
		Optional<String> tallerAdmin = AdminScope.tallerDelAdminAutenticado(usuarioRepository);
		String tallerId = request.getTallerId();
		if (tallerAdmin.isPresent()) {
			if (informado(tallerId) && !tallerAdmin.get().equals(tallerId.trim())) {
				throw new ApiException(HttpStatus.FORBIDDEN,
						"No puedes crear técnicos en otro taller: " + tallerId);
			}
			tallerId = tallerAdmin.get();
		}
		validarTaller(tallerId);
		validarPassword(request.getPassword());

		Usuario tecnico = Usuario.builder()
				.id(UUID.randomUUID().toString())
				.nombre(request.getNombre().trim())
				.email(email)
				.passwordHash(passwordEncoder.encode(request.getPassword()))
				.rol(rol)
				.telefono(informado(request.getTelefono()) ? request.getTelefono().trim() : null)
				.tallerId(tallerId.trim())
				.build();

		Usuario saved = usuarioRepository.save(tecnico);
		log.info("Staff creado: {} ({})", email, rol);
		return saved;
	}

	@Override
	@Transactional
	public Usuario actualizarTecnico(String id, TecnicoUpdateRequest request) {
		Usuario usuario = getById(id);
		Optional<String> tallerAdmin = AdminScope.tallerDelAdminAutenticado(usuarioRepository);
		String rolNuevo = normalizarRol(request.getRol());
		// Solo un super_admin concede roles privilegiados.
		if (rolNuevo != null && ROLES_PRIVILEGIADOS.contains(rolNuevo)
				&& !RoleAuthorities.esSuperAdminAutenticado()) {
			throw new ApiException(HttpStatus.FORBIDDEN,
					"Solo un super_admin puede asignar el rol " + rolNuevo);
		}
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
		// Un cliente no tiene taller: el destino solo se valida cuando lo hay.
		String tallerDestino = informado(request.getTallerId()) ? request.getTallerId().trim()
				: usuario.getTallerId();
		if (tallerAdmin.isPresent() && informado(tallerDestino)
				&& !tallerAdmin.get().equals(tallerDestino)) {
			throw new ApiException(HttpStatus.FORBIDDEN,
					"No puedes mover usuarios a otro taller: " + request.getTallerId());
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
					"Rol inválido: usa cliente|tecnico|admin|super_admin");
		}
		return normalizado;
	}

	/** Rol de alta normalizado: {@code tecnico} si no viene; 400 si no es admin|tecnico. */
	private String normalizarRolCreacion(String rol) {
		String normalizado = normalizarRol(rol);
		if (normalizado == null) {
			return ROL_TECNICO;
		}
		if (!ROLES_CREACION.contains(normalizado)) {
			throw new ApiException(HttpStatus.BAD_REQUEST,
					"Rol inválido para alta: usa admin|tecnico");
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
