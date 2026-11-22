package com.ues.dam.pits360.services;

import java.util.List;

import com.ues.dam.pits360.entities.Vehiculo;

/**
 * Contrato del recurso {@code /vehiculos}: CRUD completo del catálogo.
 *
 * <p>
 * ADR-10: sin capa DTO; la entidad {@link Vehiculo} entra y sale tal cual.
 * Los fallos se señalan con {@link com.ues.dam.pits360.exceptions.ApiException}.
 */
public interface VehiculosServices {

	/**
	 * Lista los vehículos visibles para el usuario autenticado: el cliente ve los
	 * suyos, el técnico los de sus órdenes asignadas y el admin todos.
	 */
	List<Vehiculo> getAll(String email, String rol);

	/**
	 * Busca un vehículo por su id.
	 *
	 * @throws com.ues.dam.pits360.exceptions.ApiException 404 si no existe, 403 si no es visible para el rol
	 */
	Vehiculo getById(String id, String email, String rol);

	/**
	 * Crea un vehículo y devuelve la entidad guardada.
	 *
	 * <p>
	 * El {@code id} que venga en el body se ignora: lo genera el servidor
	 * con {@code UUID.randomUUID()} (ADR-8). El dueño ({@code usuarioId}) sale
	 * siempre del JWT, nunca del body.
	 */
	Vehiculo create(Vehiculo vehiculo, String email, String rol);

	/**
	 * Actualiza un vehículo existente.
	 *
	 * @param id id del path (manda siempre sobre el del body)
	 * @throws com.ues.dam.pits360.exceptions.ApiException 404 si no existe, 403 si el cliente no es el dueño
	 */
	Vehiculo update(String id, Vehiculo vehiculo, String email, String rol);

	/**
	 * Elimina un vehículo.
	 *
	 * @throws com.ues.dam.pits360.exceptions.ApiException 404 si no existe, 403 si el cliente no es el dueño
	 */
	void delete(String id, String email, String rol);
}
