package com.ues.dam.pits360.services;

import com.ues.dam.pits360.dtos.PerfilRequest;
import com.ues.dam.pits360.dtos.PerfilResultado;

/**
 * Caso de uso de actualización del perfil del usuario autenticado.
 */
public interface PerfilServices {

	/**
	 * Actualiza solo los campos informados del usuario con ese email.
	 *
	 * @param email correo autenticado, sale del token (nunca del cuerpo)
	 * @param request cambios a aplicar; todos los campos son opcionales
	 * @return el usuario guardado y el token nuevo si el correo cambió
	 */
	PerfilResultado actualizar(String email, PerfilRequest request);
}
