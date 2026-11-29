package com.ues.dam.pits360.implementations;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ues.dam.pits360.dtos.HorarioRequest;
import com.ues.dam.pits360.entities.HorarioTaller;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.HorarioTallerRepository;
import com.ues.dam.pits360.repositories.TallerRepository;
import com.ues.dam.pits360.services.HorarioServices;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Implementación del horario de atención por taller.
 *
 * <p>
 * El PUT es un reemplazo completo dentro de una sola transacción: si alguna
 * fila no valida, no se borra nada.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HorarioServicesImpl implements HorarioServices {

	private static final Pattern FORMATO_HORA = Pattern.compile("^\\d{2}:\\d{2}$");
	private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

	private final HorarioTallerRepository horarioTallerRepository;
	private final TallerRepository tallerRepository;

	@Override
	@Transactional(readOnly = true)
	public List<HorarioTaller> listar(String tallerId) {
		verificarTaller(tallerId);
		return horarioTallerRepository.findByTallerIdOrderByDiaSemanaAscHoraInicioAsc(tallerId);
	}

	@Override
	@Transactional
	public List<HorarioTaller> reemplazar(String tallerId, List<HorarioRequest> horarios) {
		verificarTaller(tallerId);
		List<HorarioTaller> nuevos = validarYConvertir(tallerId, horarios);
		horarioTallerRepository.deleteByTallerId(tallerId);
		// Flush antes del saveAll: si no, Hibernate puede insertar antes del DELETE
		// y choca con el índice único (taller_id, dia_semana, hora_inicio).
		horarioTallerRepository.flush();
		List<HorarioTaller> guardados = horarioTallerRepository.saveAll(nuevos);
		log.debug("Horarios del taller {} reemplazados: {} filas", tallerId, guardados.size());
		return guardados;
	}

	/** 404 si el taller no existe. */
	private void verificarTaller(String tallerId) {
		if (!tallerRepository.existsById(tallerId)) {
			throw new ApiException(HttpStatus.NOT_FOUND, "Taller no encontrado: " + tallerId);
		}
	}

	/**
	 * Valida todas las filas antes de tocar la base y las convierte en entidades
	 * con id nuevo.
	 */
	private List<HorarioTaller> validarYConvertir(String tallerId, List<HorarioRequest> horarios) {
		if (horarios == null) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "La lista de horarios es obligatoria.");
		}
		List<HorarioTaller> nuevos = new ArrayList<>(horarios.size());
		for (HorarioRequest request : horarios) {
			if (request == null) {
				throw new ApiException(HttpStatus.BAD_REQUEST, "Las filas de horario no pueden ser nulas.");
			}
			Integer dia = request.getDiaSemana();
			if (dia == null || dia < 1 || dia > 7) {
				throw new ApiException(HttpStatus.BAD_REQUEST, "diaSemana debe estar entre 1 y 7.");
			}
			LocalTime inicio = parsearHora(request.getHoraInicio(), "horaInicio");
			LocalTime fin = parsearHora(request.getHoraFin(), "horaFin");
			if (!fin.isAfter(inicio)) {
				throw new ApiException(HttpStatus.BAD_REQUEST,
						"horaFin debe ser posterior a horaInicio (día " + dia + ").");
			}
			nuevos.add(HorarioTaller.builder()
					.id(UUID.randomUUID().toString())
					.tallerId(tallerId)
					.diaSemana(dia)
					.horaInicio(inicio)
					.horaFin(fin)
					.activo(request.getActivo() == null || request.getActivo())
					.build());
		}
		validarSolapes(nuevos);
		return nuevos;
	}

	/** Dos franjas del mismo día no pueden pisarse; tocarse (fin = inicio) sí vale. */
	private void validarSolapes(List<HorarioTaller> horarios) {
		Map<Integer, List<HorarioTaller>> porDia = horarios.stream()
				.sorted(Comparator.comparing(HorarioTaller::getDiaSemana)
						.thenComparing(HorarioTaller::getHoraInicio))
				.collect(Collectors.groupingBy(HorarioTaller::getDiaSemana));
		for (List<HorarioTaller> delDia : porDia.values()) {
			for (int i = 1; i < delDia.size(); i++) {
				LocalTime finAnterior = delDia.get(i - 1).getHoraFin();
				if (delDia.get(i).getHoraInicio().isBefore(finAnterior)) {
					throw new ApiException(HttpStatus.BAD_REQUEST,
							"Los horarios del día " + delDia.get(i).getDiaSemana() + " se solapan.");
				}
			}
		}
	}

	/** Hora {@code HH:mm} válida; cualquier otra cosa es 400. */
	private LocalTime parsearHora(String valor, String campo) {
		if (valor == null || !FORMATO_HORA.matcher(valor).matches()) {
			throw new ApiException(HttpStatus.BAD_REQUEST, campo + " debe tener formato HH:mm.");
		}
		try {
			return LocalTime.parse(valor, HORA);
		} catch (DateTimeParseException e) {
			throw new ApiException(HttpStatus.BAD_REQUEST, campo + " debe tener formato HH:mm.");
		}
	}
}
