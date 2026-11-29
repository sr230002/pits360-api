package com.ues.dam.pits360.dtos;

import lombok.Data;

/**
 * Cuerpo opcional de {@code POST /ordenes/{id}/cancelar}: motivo de la cancelación.
 */
@Data
public class CancelarRequest {
	private String nota;
}
