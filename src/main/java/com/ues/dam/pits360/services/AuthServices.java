package com.ues.dam.pits360.services;

import java.util.Map;

import com.ues.dam.pits360.dtos.AuthResponse;
import com.ues.dam.pits360.dtos.LoginRequest;
import com.ues.dam.pits360.dtos.RegisterDTO;
import com.ues.dam.pits360.dtos.ResetPasswordResultado;

/**
 * Casos de uso de autenticación: login, registro, logout y verificación de
 * token. Los fallos se señalan siempre con
 * {@link com.ues.dam.pits360.exceptions.ApiException} para que
 * {@code GlobalExceptionHandler} los convierta en el envelope
 * {@code {data,message,method}}.
 */
public interface AuthServices {

	/** Autentica por email y contraseña y devuelve el token con los datos del usuario. */
	AuthResponse login(LoginRequest request);

	/** Registra un usuario nuevo (contraseña ya codificada) y devuelve token + datos. */
	AuthResponse register(RegisterDTO dto);

	/** Comprueba el token ya validado por el JwtFilter: {@code {valid,email}}. */
	Map<String, Object> verifyToken(String email);

	/** Cierra la sesión: valida el token y devuelve el mensaje de confirmación. */
	String logout(String token);

	/** Devuelve el perfil del usuario autenticado; el token va null en la respuesta. */
	AuthResponse me(String email);

	/**
	 * Endpoint anónimo: responde igual exista o no la cuenta y NO modifica
	 * estado (ni clave temporal ni hash ni BCrypt). El reset real es el manual
	 * del admin.
	 */
	void solicitarReset(String email);

	/**
	 * Reset manual invocado por un admin (canal legítimo mientras no hay
	 * mailer): genera la clave temporal, la guarda hasheada y la devuelve en
	 * claro para entregarla al usuario.
	 *
	 * @throws com.ues.dam.pits360.exceptions.ApiException 404 si el usuario no existe
	 */
	ResetPasswordResultado resetPasswordAdmin(String usuarioId);
}
