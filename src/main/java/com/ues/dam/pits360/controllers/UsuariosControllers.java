package com.ues.dam.pits360.controllers;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ues.dam.pits360.dtos.ApiResponse;
import com.ues.dam.pits360.dtos.ResetPasswordResultado;
import com.ues.dam.pits360.dtos.TecnicoRequest;
import com.ues.dam.pits360.dtos.TecnicoUpdateRequest;
import com.ues.dam.pits360.dtos.UsuarioPublico;
import com.ues.dam.pits360.entities.Usuario;
import com.ues.dam.pits360.services.AuthServices;
import com.ues.dam.pits360.services.UsuariosServices;
import com.ues.dam.pits360.utilities.HandlerResponse;

import lombok.RequiredArgsConstructor;

/**
 * Recurso {@code /usuarios}: gestión de usuarios del sistema (solo admin).
 *
 * <p>
 * El técnico y el cliente leen sus propios datos desde {@code GET /auth/me}.
 */
@RestController
@RequestMapping("/usuarios")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class UsuariosControllers {

	private final UsuariosServices usuariosServices;
	private final AuthServices authServices;

	@GetMapping
	public ResponseEntity<ApiResponse<List<Usuario>>> getAll(
			@RequestParam(required = false) String rol,
			@RequestParam(required = false) String tallerId) {
		return HandlerResponse.ok(usuariosServices.getAll(rol, tallerId), "OK");
	}

	@GetMapping("/{id}")
	public Usuario getById(@PathVariable String id) {
		return usuariosServices.getById(id);
	}

	/** 200 con el perfil público; 404 si el usuario no existe. */
	@GetMapping("/{id}/publico")
	@PreAuthorize("isAuthenticated()")
	public ResponseEntity<ApiResponse<UsuarioPublico>> getPublico(@PathVariable String id) {
		Usuario usuario = usuariosServices.getById(id);
		return HandlerResponse.ok(new UsuarioPublico(usuario.getId(), usuario.getNombre(),
				usuario.getRol(), usuario.getTelefono(), usuario.getFotoUrl(), usuario.getTallerId()), "OK");
	}

	/** 201 con el usuario creado, 409 si el email existe, 400 si algo no valida, 403 si el rol exige super_admin. */
	@PostMapping("/tecnicos")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<ApiResponse<Usuario>> crearTecnico(@RequestBody TecnicoRequest request) {
		Usuario creado = usuariosServices.crearTecnico(request);
		return HandlerResponse.created(creado, "Usuario creado exitosamente: " + creado.getRol());
	}

	/** 200 con el usuario actualizado (incluye cambio de rol), 404 si no existe, 400 si algo no valida. */
	@PutMapping("/{id}")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<ApiResponse<Usuario>> actualizarTecnico(@PathVariable String id,
			@RequestBody TecnicoUpdateRequest request) {
		return HandlerResponse.ok(usuariosServices.actualizarTecnico(id, request),
				"Técnico actualizado exitosamente");
	}

	/**
	 * Reemplazo dev del mailer: la clave temporal se entrega al admin (200) para
	 * que la comunique; {@code /auth/forgot-password} nunca la devuelve.
	 */
	@PostMapping("/{id}/reset-password")
	public ResponseEntity<ApiResponse<ResetPasswordResultado>> resetPassword(@PathVariable String id) {
		return HandlerResponse.ok(authServices.resetPasswordAdmin(id), "Contraseña temporal generada");
	}
}
