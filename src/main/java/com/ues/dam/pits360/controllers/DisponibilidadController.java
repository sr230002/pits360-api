package com.ues.dam.pits360.controllers;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ues.dam.pits360.dtos.SlotResponse;
import com.ues.dam.pits360.entities.Cita;
import com.ues.dam.pits360.entities.HorarioTaller;
import com.ues.dam.pits360.entities.Servicio;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.CitaRepository;
import com.ues.dam.pits360.repositories.HorarioTallerRepository;
import com.ues.dam.pits360.repositories.ServicioRepository;
import com.ues.dam.pits360.repositories.TallerRepository;
import com.ues.dam.pits360.utilities.DisponibilidadCalculator;

import lombok.RequiredArgsConstructor;

/**
 * Recurso {@code /talleres/{id}/disponibilidad}: slots reservables de un día.
 *
 * <p>
 * El cálculo vive en {@link DisponibilidadCalculator}; este controlador solo
 * valida la petición y carga horario, citas y duración del servicio.
 */
@RestController
@RequestMapping("/talleres")
@RequiredArgsConstructor
public class DisponibilidadController {

	private static final int DURACION_DEFECTO = 60;

	private final TallerRepository tallerRepository;
	private final ServicioRepository servicioRepository;
	private final CitaRepository citaRepository;
	private final HorarioTallerRepository horarioTallerRepository;

	/**
	 * 200 con los slots del día (ocupados y pasados incluidos, con
	 * {@code disponible = false}).
	 *
	 * @throws ApiException 400 si {@code fecha} no es {@code yyyy-MM-dd} o el
	 *         servicio no es de ese taller, 404 si el taller o el servicio no
	 *         existen
	 */
	@GetMapping("/{id}/disponibilidad")
	public List<SlotResponse> disponibilidad(@PathVariable String id,
			@RequestParam(required = false) String fecha,
			@RequestParam(required = false) String servicioId) {
		LocalDate dia = parsearFecha(fecha);
		if (!tallerRepository.existsById(id)) {
			throw new ApiException(HttpStatus.NOT_FOUND, "Taller no encontrado: " + id);
		}
		int duracion = duracion(id, servicioId);
		List<HorarioTaller> horarios =
				horarioTallerRepository.findByTallerIdAndActivoTrueOrderByDiaSemanaAscHoraInicioAsc(id);
		List<Cita> citas = citaRepository.findByTallerIdAndFecha(id, fecha);
		return DisponibilidadCalculator.calcular(horarios, citas, duraciones(citas), duracion, dia,
				LocalDateTime.now());
	}

	/** Duración real de cada servicio citado ese día, en una sola consulta. */
	private Map<String, Integer> duraciones(List<Cita> citas) {
		Set<String> ids = citas.stream()
				.map(Cita::getServicioId)
				.filter(Objects::nonNull)
				.collect(Collectors.toSet());
		if (ids.isEmpty()) {
			return Map.of();
		}
		return servicioRepository.findAllById(ids).stream()
				.collect(Collectors.toMap(Servicio::getId, s -> s.getDuracion() != null
						&& s.getDuracion() > 0 ? s.getDuracion() : DURACION_DEFECTO));
	}

	/** {@code yyyy-MM-dd} estricto; cualquier otra cosa es 400. */
	private LocalDate parsearFecha(String fecha) {
		if (fecha == null || fecha.isBlank()) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "El parámetro 'fecha' es obligatorio (yyyy-MM-dd).");
		}
		try {
			return LocalDate.parse(fecha);
		} catch (DateTimeParseException e) {
			throw new ApiException(HttpStatus.BAD_REQUEST,
					"El parámetro 'fecha' debe tener formato yyyy-MM-dd.");
		}
	}

	/** Duración del servicio pedido; 60 min si no viene o no es positiva. */
	private int duracion(String tallerId, String servicioId) {
		if (servicioId == null || servicioId.isBlank()) {
			return DURACION_DEFECTO;
		}
		Servicio servicio = servicioRepository.findById(servicioId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
						"Servicio no encontrado: " + servicioId));
		if (!tallerId.equals(servicio.getTallerId())) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "El servicio no pertenece al taller.");
		}
		return servicio.getDuracion() != null && servicio.getDuracion() > 0
				? servicio.getDuracion()
				: DURACION_DEFECTO;
	}
}
