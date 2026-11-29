package com.ues.dam.pits360.dtos;

import lombok.Data;

/**
 * Cuerpo de {@code POST /ordenes/{id}/avance}: estado destino y nota opcional.
 */
@Data
public class AvanceRequest {
	private String estado;
	private String nota;
}
