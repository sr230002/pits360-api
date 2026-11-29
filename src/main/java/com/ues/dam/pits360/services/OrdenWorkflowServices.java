package com.ues.dam.pits360.services;

import java.util.List;

import com.ues.dam.pits360.entities.Orden;
import com.ues.dam.pits360.entities.OrdenEvento;

/**
 * Workflow de una orden de trabajo: asignación de técnico, avance de estados,
 * cancelación y consulta del historial.
 *
 * <p>
 * Cada transición escribe un {@link OrdenEvento} con el usuario que la ejecutó.
 * Los fallos se señalan con {@link com.ues.dam.pits360.exceptions.ApiException}.
 */
public interface OrdenWorkflowServices {

	/**
	 * Asigna un técnico a una orden {@code RECIBIDA} del mismo taller.
	 *
	 * @throws com.ues.dam.pits360.exceptions.ApiException 404 si la orden o el
	 *         técnico no existen, 400 si el usuario no es técnico o es de otro
	 *         taller, 409 si la orden no está RECIBIDA
	 */
	Orden asignarTecnico(String ordenId, String tecnicoId, String emailAdmin);

	/**
	 * Avanza la orden: {@code ASIGNADA → EN_PROCESO} o
	 * {@code EN_PROCESO → TERMINADA}. Solo el técnico asignado o un admin.
	 *
	 * @throws com.ues.dam.pits360.exceptions.ApiException 403 si no es el
	 *         técnico asignado, 409 si la transición no está permitida
	 */
	Orden avanzar(String ordenId, String estadoNuevo, String nota, String email, String rol);

	/**
	 * Cancela una orden antes del cobro (RECIBIDA, ASIGNADA, EN_PROCESO o TERMINADA).
	 *
	 * @throws com.ues.dam.pits360.exceptions.ApiException 409 si ya está PAGADA,
	 *         FINALIZADA o CANCELADA
	 */
	Orden cancelar(String ordenId, String nota, String emailAdmin);

	/**
	 * Añade una nota a la orden sin cambiar de estado. Permitido en
	 * {@code ASIGNADA} y {@code EN_PROCESO} (y {@code RECIBIDA} solo para un
	 * admin). Solo el técnico asignado o un admin.
	 *
	 * @throws com.ues.dam.pits360.exceptions.ApiException 403 si no es el
	 *         técnico asignado ni un admin, 409 si el estado ya no admite notas
	 */
	Orden nota(String ordenId, String texto, String email, String rol);

	/**
	 * Historial cronológico de la orden, visible para su cliente, su técnico o un admin.
	 *
	 * @throws com.ues.dam.pits360.exceptions.ApiException 404 si no existe, 403 si no es visible
	 */
	List<OrdenEvento> eventos(String ordenId, String email, String rol);

	/** Porcentaje de avance asociado al estado; {@code 0} si no lo tiene. */
	int avanceDe(String estado);
}
