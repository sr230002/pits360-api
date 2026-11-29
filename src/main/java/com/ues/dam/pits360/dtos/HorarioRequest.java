package com.ues.dam.pits360.dtos;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Fila del body de {@code PUT /talleres/{id}/horarios}.
 *
 * <p>
 * Las horas llegan como texto {@code HH:mm} para que el cliente no dependa del
 * formato de fecha/hora de Java; el servicio las convierte y valida.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class HorarioRequest {

	/** 1=lunes … 7=domingo. */
	private Integer diaSemana;

	/** Hora de apertura, {@code HH:mm}. */
	private String horaInicio;

	/** Hora de cierre, {@code HH:mm}. */
	private String horaFin;

	/** Vigencia del horario; {@code null} = activo. */
	private Boolean activo;
}
