package com.ues.dam.pits360.dtos;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * Respuesta de login y registro: token JWT emitido y datos del usuario, sin
 * exponer nunca la contraseña.
 *
 * <p>
 * Los cuatro últimos campos son aditivos (fase 3): el contrato previo
 * ({@code token,id,nombre,email,rol}) no cambia de orden ni de nombre.
 */
@Data
@AllArgsConstructor
public class AuthResponse {
	private String token;
	private String id;
	private String nombre;
	private String email;
	private String rol;
	private String telefono;
	private String ciudad;
	private String fotoUrl;
	private String tallerId;
}
