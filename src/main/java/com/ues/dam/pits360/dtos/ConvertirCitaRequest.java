package com.ues.dam.pits360.dtos;

import jakarta.validation.constraints.NotBlank;

import lombok.Data;

/**
 * Cuerpo de {@code POST /citas/{id}/convertir}: el técnico que toma la orden
 * que nace de la cita.
 */
@Data
public class ConvertirCitaRequest {

	@NotBlank(message = "tecnicoId es obligatorio")
	private String tecnicoId;
}
