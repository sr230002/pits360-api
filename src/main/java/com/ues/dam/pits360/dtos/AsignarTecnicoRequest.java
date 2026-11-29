package com.ues.dam.pits360.dtos;

import lombok.Data;

/**
 * Cuerpo de {@code POST /ordenes/{id}/asignar-tecnico}: el técnico que toma la orden.
 */
@Data
public class AsignarTecnicoRequest {
	private String tecnicoId;
}
