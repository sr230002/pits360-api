package com.ues.dam.pits360.configs;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import com.ues.dam.pits360.exceptions.ApiException;

/**
 * Traducción entre el rol de la tabla {@code usuarios} ({@code cliente},
 * {@code tecnico}, {@code admin}) y las authorities de Spring Security.
 *
 * <p>
 * El JWT no lleva el rol como claim: el {@code JwtFilter} lo relee de la base
 * en cada petición, así que un cambio de rol surte efecto sin volver a emitir
 * el token. Un rol nulo o desconocido deja al usuario autenticado sin
 * authorities y, por tanto, sin acceso a los endpoints con {@code @PreAuthorize}.
 */
public final class RoleAuthorities {

	private static final Map<String, String> ROLES = Map.of(
			"cliente", "ROLE_CLIENTE",
			"tecnico", "ROLE_TECNICO",
			"admin", "ROLE_ADMIN");

	private RoleAuthorities() {
	}

	/** Authorities del rol; lista vacía si el rol es nulo, blank o desconocido. */
	public static List<GrantedAuthority> desde(String rol) {
		String authority = ROLES.get(normalizar(rol));
		return authority == null ? List.of() : List.of(new SimpleGrantedAuthority(authority));
	}

	/** {@code " ADMIN "} y {@code "ROLE_ADMIN"} → {@code "admin"}; desconocido → {@code ""}. */
	public static String normalizar(String rol) {
		if (rol == null) {
			return "";
		}
		String limpio = rol.trim().toLowerCase(Locale.ROOT);
		return limpio.startsWith("role_") ? limpio.substring(5) : limpio;
	}

	/** Email que el {@code JwtFilter} dejó en el contexto; 401 si no hay usuario. */
	public static String emailAutenticado() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth == null || !auth.isAuthenticated() || auth.getName() == null || auth.getName().isBlank()) {
			throw new ApiException(HttpStatus.UNAUTHORIZED, "No autenticado: envía un token Bearer válido");
		}
		return auth.getName();
	}

	/** Rol ({@code cliente|tecnico|admin}) del usuario autenticado; {@code ""} si no tiene. */
	public static String rolAutenticado() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth == null || auth.getAuthorities() == null) {
			return "";
		}
		return auth.getAuthorities().stream()
				.map(GrantedAuthority::getAuthority)
				.filter(a -> a != null && a.startsWith("ROLE_"))
				.map(RoleAuthorities::normalizar)
				.findFirst()
				.orElse("");
	}
}
