package com.ues.dam.pits360.services;

import java.util.List;

import com.ues.dam.pits360.entities.Orden;

/**
 * Contrato del recurso {@code /ordenes}: CRUD completo.
 *
 * <p>
 * Sin capa DTO (ADR-10): la entidad cruza las capas tal cual y sale en JSON
 * plano. Los fallos se señalan con
 * {@link com.ues.dam.pits360.exceptions.ApiException}.
 */
public interface OrdenesServices {

	/** Lista las órdenes visibles para el usuario autenticado según su rol. */
	List<Orden> getAll(String email, String rol);

	/**
	 * Busca una orden por su id.
	 *
	 * @throws com.ues.dam.pits360.exceptions.ApiException 404 si no existe, 403 si no es visible para el rol
	 */
	Orden getById(String id, String email, String rol);

	/**
	 * Crea una orden y devuelve la entidad con el id UUID generado por el
	 * servidor (ADR-8): el {@code id} que venga en el body se ignora.
	 */
	Orden create(Orden orden);

	/**
	 * Actualiza una orden existente. {@code estado} y {@code avance} se ignoran:
	 * solo los mueve el workflow (avance, pago y cierre).
	 *
	 * @param id id del path (manda siempre sobre el del body)
	 * @throws com.ues.dam.pits360.exceptions.ApiException 404 si no existe
	 */
	Orden update(String id, Orden orden);

	/**
	 * Elimina una orden.
	 *
	 * @throws com.ues.dam.pits360.exceptions.ApiException 404 si no existe
	 */
	void delete(String id);

	/** Lista las órdenes de un vehículo: el cliente solo si el vehículo es suyo. */
	List<Orden> getByVehiculo(String vehiculoId, String email, String rol);

	/** Lista las órdenes asignadas a un técnico: el técnico solo las suyas. */
	List<Orden> getByTecnico(String tecnicoId, String email, String rol);
}
