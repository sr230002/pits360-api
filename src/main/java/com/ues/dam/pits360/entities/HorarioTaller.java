package com.ues.dam.pits360.entities;

import java.time.LocalTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Horario de atención de un taller, mapea {@code horarios_taller}; lo usa el flujo de reserva de citas.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "horarios_taller")
public class HorarioTaller {

	@Id
	@Column(length = 36)
	private String id;

	@Column(name = "taller_id", nullable = false, length = 36)
	private String tallerId;

	/** 1=lunes … 7=domingo. */
	@Column(name = "dia_semana", nullable = false)
	private Integer diaSemana;

	@Column(name = "hora_inicio", nullable = false)
	private LocalTime horaInicio;

	@Column(name = "hora_fin", nullable = false)
	private LocalTime horaFin;

	/** Marca de horario vigente; por defecto activo. */
	@Column(nullable = false)
	@Builder.Default
	private Boolean activo = Boolean.TRUE;
}
