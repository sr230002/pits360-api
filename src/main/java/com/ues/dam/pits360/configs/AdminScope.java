package com.ues.dam.pits360.configs;

import java.util.Objects;
import java.util.Optional;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import com.ues.dam.pits360.entities.Usuario;
import com.ues.dam.pits360.repositories.UsuarioRepository;

/**
 * Alcance del rol {@code admin}: un admin con {@code tallerId} solo ve y
 * gestiona datos de ese taller; un admin sin taller es global (el seed demo).
 * {@code super_admin} es siempre global, tenga o no taller asignado.
 *
 * <p>
 * Solo aplica al rol admin: cliente y técnico conservan sus reglas propias.
 * Sin autenticación en el contexto la lectura devuelve vacío, nunca 401: los
 * controladores ya exigen token antes de llegar aquí.
 */
public final class AdminScope {

	private AdminScope() {
	}

	/** Taller del admin, o vacío si no es admin o no tiene taller (admin global). */
	public static Optional<String> tallerDelAdmin(Usuario usuario) {
		if (usuario == null || !RoleAuthorities.esAdmin(usuario.getRol())) {
			return Optional.empty();
		}
		// super_admin nunca queda scoped, aunque tenga taller asignado.
		if ("super_admin".equals(RoleAuthorities.normalizar(usuario.getRol()))) {
			return Optional.empty();
		}
		String tallerId = usuario.getTallerId();
		return tallerId == null || tallerId.isBlank() ? Optional.empty()
				: Optional.of(tallerId.trim());
	}

	/** Igual, leyendo el usuario del token; sin autenticación devuelve vacío. */
	public static Optional<String> tallerDelAdminAutenticado(UsuarioRepository usuarioRepository) {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth == null || !auth.isAuthenticated() || auth.getName() == null
				|| auth.getName().isBlank()) {
			return Optional.empty();
		}
		return usuarioRepository.findByEmail(auth.getName()).flatMap(AdminScope::tallerDelAdmin);
	}

	/** {@code true} si no hay scoping (admin global) o el admin es del mismo taller. */
	public static boolean permite(Optional<String> tallerAdmin, String tallerId) {
		return tallerAdmin.isEmpty() || Objects.equals(tallerAdmin.get(), tallerId);
	}
}
