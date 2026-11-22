package com.ues.dam.pits360.services;

import java.util.List;

import com.ues.dam.pits360.entities.Cita;
import com.ues.dam.pits360.entities.Orden;

/**
 * Contrato del recurso {@code /citas}: CRUD completo.
 *
 * <p>
 * Sin capa DTO (ADR-10): la entidad cruza las capas tal cual y sale en JSON
 * plano. Los fallos se señalan con
 * {@link com.ues.dam.pits360.exceptions.ApiException}.
 */
public interface CitasServices {

	/** Lista las citas visibles para el rol; {@code estado} filtra si no es nulo. */
	List<Cita> getAll(String estado, String email, String rol);

	/**
	 * Busca una cita por su id.
	 *
	 * @throws com.ues.dam.pits360.exceptions.ApiException 404 si no existe, 403 si no es del cliente
	 */
	Cita getById(String id, String email, String rol);

	/**
	 * Crea una cita validada y devuelve la entidad guardada.
	 *
	 * <p>
	 * El servidor decide el dueño (el usuario del token), el estado
	 * ({@code PROGRAMADA}) y el id UUID (ADR-8): lo que venga en el body para
	 * esos campos se ignora.
	 *
	 * @param email email del token; 401 si el usuario ya no existe
	 * @param rol   rol del token; el alta exige cliente (lo garantiza
	 *              {@code @PreAuthorize})
	 * @throws com.ues.dam.pits360.exceptions.ApiException 403 si el vehículo no
	 *         es del cliente, 404 si falta el vehículo o el taller, 400 si el
	 *         taller o el servicio no están activos, el servicio no es del
	 *         taller, la fecha u hora no valen o no cabe en el horario, 409 si
	 *         el slot está ocupado
	 */
	Cita crear(Cita cita, String email, String rol);

	/**
	 * Actualiza una cita existente. El estado se ignora: solo lo mueve el
	 * workflow. Si cambian fecha u hora se revalidan formato, horario y solape.
	 *
	 * @param id id del path (manda siempre sobre el del body)
	 * @throws com.ues.dam.pits360.exceptions.ApiException 404 si no existe, 400
	 *         si la fecha u hora nueva no vale, 409 si el slot está ocupado
	 */
	Cita update(String id, Cita cita);

	/**
	 * Elimina una cita.
	 *
	 * @throws com.ues.dam.pits360.exceptions.ApiException 404 si no existe
	 */
	void delete(String id);

	/**
	 * Aprueba una cita (PROGRAMADA → CONFIRMADA).
	 *
	 * @throws com.ues.dam.pits360.exceptions.ApiException 404 si no existe, 409 si no está PROGRAMADA
	 */
	Cita aprobar(String id);

	/**
	 * Rechaza una cita (PROGRAMADA → CANCELADA).
	 *
	 * @throws com.ues.dam.pits360.exceptions.ApiException 404 si no existe, 409 si no está PROGRAMADA
	 */
	Cita rechazar(String id);

	/**
	 * Convierte una cita en orden de trabajo {@code RECIBIDA}, con el total del
	 * servicio y un evento de historial.
	 *
	 * @param email email del admin que ejecuta la conversión
	 * @throws com.ues.dam.pits360.exceptions.ApiException 404 si no existe, 409 si está CONVERTIDA o CANCELADA
	 */
	Orden convertir(String citaId, String email);

	/**
	 * Cancela una cita {@code PROGRAMADA} o {@code CONFIRMADA}: solo su cliente o un admin.
	 *
	 * @throws com.ues.dam.pits360.exceptions.ApiException 404 si no existe, 403
	 *         si no es del cliente, 409 si ya no se puede cancelar
	 */
	Cita cancelar(String citaId, String email, String rol);
}
