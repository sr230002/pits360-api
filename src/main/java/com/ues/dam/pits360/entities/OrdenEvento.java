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
 * Evento del historial de una orden, mapea {@code orden_eventos}; alimenta el tracking del cliente.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "orden_eventos")
public class OrdenEvento {

	@Id
	@Column(length = 36)
	private String id;

	@Column(name = "orden_id", nullable = false, length = 36)
	private String ordenId;

	@Column(nullable = false, length = 30)
	private String estado;

	@Column(length = 500)
	private String nota;

	@Column(name = "usuario_id", length = 36)
	private String usuarioId;

	@Column(nullable = false)
	private LocalDateTime fecha;
}
