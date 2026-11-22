package com.ues.dam.pits360.dtos;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * Datos de un usuario visibles para cualquier usuario autenticado.
 *
 * <p>
 * Lo usan el cliente y el técnico para mostrar el nombre de la contraparte en
 * una orden. No incluye {@code email} ni {@code passwordHash}: esos campos solo
 * salen por los recursos de administración y por {@code GET /auth/me}.
 */
@Data
@AllArgsConstructor
public class UsuarioPublico {

	private String id;
	private String nombre;
	private String rol;
	private String telefono;
	private String fotoUrl;
	private String tallerId;
}
