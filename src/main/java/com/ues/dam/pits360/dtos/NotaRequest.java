package com.ues.dam.pits360.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import lombok.Data;

/**
 * Cuerpo de {@code POST /ordenes/{id}/nota}: una nota de seguimiento que no
 * cambia el estado de la orden.
 */
@Data
public class NotaRequest {

	@NotBlank(message = "texto es obligatorio")
	@Size(max = 500, message = "texto no puede superar 500 caracteres")
	private String texto;
}
