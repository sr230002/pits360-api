package com.ues.dam.pits360.dtos;

import lombok.Data;

/**
 * Cuerpo de {@code POST /ordenes/{id}/pago}: método, monto y referencia de la transferencia.
 */
@Data
public class PagoRequest {
	private String metodo;
	private Double monto;
	private String referencia;
}
