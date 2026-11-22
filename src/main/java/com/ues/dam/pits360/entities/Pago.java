package com.ues.dam.pits360.entities;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Pago registrado sobre una orden, mapea {@code pagos}; lo usa el flujo de cobro del taller.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "pagos")
public class Pago {

	@Id
	@Column(length = 36)
	private String id;

	@Column(name = "orden_id", nullable = false, length = 36)
	private String ordenId;

	@Column(nullable = false)
	private Double monto;

	/** {@code EFECTIVO | TRANSFERENCIA}. */
	@Column(nullable = false, length = 20)
	private String metodo;

	/** {@code PAGADO}; futuro {@code PENDIENTE}, {@code FALLIDO}. */
	@Column(nullable = false, length = 20)
	private String estado;

	@Column(length = 120)
	private String referencia;

	@Column(length = 40)
	private String proveedor;

	@Column(name = "registrado_por", length = 36)
	private String registradoPor;

	@Column(name = "fecha_pago", nullable = false)
	private LocalDateTime fechaPago;
}
