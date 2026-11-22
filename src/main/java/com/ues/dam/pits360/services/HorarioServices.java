package com.ues.dam.pits360.services;

import java.util.List;

import com.ues.dam.pits360.dtos.HorarioRequest;
import com.ues.dam.pits360.entities.HorarioTaller;

/**
 * Contrato del horario de atención de un taller
 * ({@code /talleres/{id}/horarios}).
 *
 * <p>
 * Los fallos se señalan con {@link com.ues.dam.pits360.exceptions.ApiException}:
 * 404 si el taller no existe, 400 si alguna fila no es válida.
 */
public interface HorarioServices {

	/**
	 * Lista todos los horarios del taller, ordenados por día y hora de inicio
	 * (incluye los inactivos).
	 *
	 * @throws com.ues.dam.pits360.exceptions.ApiException 404 si el taller no existe
	 */
	List<HorarioTaller> listar(String tallerId);

	/**
	 * Reemplaza por completo el horario del taller: borra lo que había y guarda
	 * la lista recibida con ids nuevos.
	 *
	 * <p>
	 * Una lista vacía es válida y deja al taller sin horario (sin disponibilidad).
	 *
	 * @throws com.ues.dam.pits360.exceptions.ApiException 404 si el taller no
	 *         existe, 400 si una fila tiene día fuera de 1-7, horas mal formadas,
	 *         fin no posterior al inicio o solape en el mismo día
	 */
	List<HorarioTaller> reemplazar(String tallerId, List<HorarioRequest> horarios);
}
