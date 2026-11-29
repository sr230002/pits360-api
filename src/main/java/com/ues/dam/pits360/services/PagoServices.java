package com.ues.dam.pits360.services;

import com.ues.dam.pits360.dtos.PagoRequest;
import com.ues.dam.pits360.entities.Orden;

/**
 * Cobro y cierre de una orden de trabajo.
 */
public interface PagoServices {

	/**
	 * Registra el pago de una orden {@code TERMINADA} y la pasa a {@code PAGADA}.
	 *
	 * @throws com.ues.dam.pits360.exceptions.ApiException 404 si la orden no
	 *         existe, 409 si no está TERMINADA o ya tiene un pago PAGADO, 400 si
	 *         el método o el monto no valen o falta la referencia de la transferencia
	 */
	Orden registrarPago(String ordenId, PagoRequest request, String emailAdmin);

	/**
	 * Cierra una orden {@code PAGADA} con pago registrado y la pasa a {@code FINALIZADA}.
	 *
	 * @throws com.ues.dam.pits360.exceptions.ApiException 409 si no está PAGADA
	 *         o no existe un pago PAGADO
	 */
	Orden cerrar(String ordenId, String emailAdmin);
}
