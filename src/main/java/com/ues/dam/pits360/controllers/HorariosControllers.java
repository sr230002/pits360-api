package com.ues.dam.pits360.controllers;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ues.dam.pits360.dtos.ApiResponse;
import com.ues.dam.pits360.dtos.HorarioRequest;
import com.ues.dam.pits360.entities.HorarioTaller;
import com.ues.dam.pits360.services.HorarioServices;
import com.ues.dam.pits360.utilities.HandlerResponse;

import lombok.RequiredArgsConstructor;

/**
 * Recurso {@code /talleres/{id}/horarios}: horario de atención del taller.
 *
 * <p>
 * La lectura devuelve la entidad pelada (la envuelve
 * {@code ResponseWrapperAdvice}); el reemplazo usa {@link HandlerResponse} para
 * llevar mensaje propio. Los errores los traduce {@code GlobalExceptionHandler}.
 */
@RestController
@RequestMapping("/talleres/{tallerId}/horarios")
@RequiredArgsConstructor
public class HorariosControllers {

	private final HorarioServices horarioServices;

	/** 200 con la lista ordenada por día y hora; 404 si el taller no existe. */
	@GetMapping
	public List<HorarioTaller> listar(@PathVariable String tallerId) {
		return horarioServices.listar(tallerId);
	}

	/**
	 * 200 con el horario guardado; 400 si alguna fila no valida o 404 si el
	 * taller no existe. La lista vacía borra el horario del taller.
	 */
	@PutMapping
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<ApiResponse<List<HorarioTaller>>> reemplazar(@PathVariable String tallerId,
			@RequestBody List<HorarioRequest> horarios) {
		return HandlerResponse.ok(horarioServices.reemplazar(tallerId, horarios),
				"Horarios actualizados exitosamente");
	}
}
