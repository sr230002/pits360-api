package com.ues.dam.pits360.utilities;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.ues.dam.pits360.dtos.SlotResponse;
import com.ues.dam.pits360.entities.Cita;
import com.ues.dam.pits360.entities.HorarioTaller;

/**
 * Cálculo puro de disponibilidad de un taller para una fecha.
 *
 * <p>
 * Sin estado y sin Spring: la entrada es el horario del taller, las citas de
 * ese día y la duración pedida; la salida son los inicios candidatos cada
 * 30 min con su flag {@code disponible}. Los slots ocupados o ya pasados se
 * devuelven igual, con {@code disponible = false}, para que el cliente pinte
 * la parrilla completa.
 */
public final class DisponibilidadCalculator {

	private static final int PASO_MINUTOS = 30;
	private static final int MINUTOS_POR_DIA = 24 * 60;
	private static final int DURACION_CITA_DEFECTO = 60;
	private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
	private static final Set<String> ESTADOS_QUE_OCUPAN = Set.of("PROGRAMADA", "CONFIRMADA");

	private DisponibilidadCalculator() {
	}

	/**
	 * @param horarios        horario del taller (se ignoran los inactivos)
	 * @param citasDelDia     citas del taller en {@code fecha}
	 * @param duracionPorServicio duración real de cada servicio citado; default 60
	 * @param duracionMinutos duración del servicio pedido; si no es positiva, 60
	 * @param fecha           día consultado
	 * @param ahora           instante de referencia para descartar horas pasadas
	 */
	public static List<SlotResponse> calcular(List<HorarioTaller> horarios, List<Cita> citasDelDia,
			Map<String, Integer> duracionPorServicio, int duracionMinutos, LocalDate fecha,
			LocalDateTime ahora) {
		if (horarios == null || fecha == null) {
			return List.of();
		}
		int duracion = duracionMinutos > 0 ? duracionMinutos : DURACION_CITA_DEFECTO;
		int dia = fecha.getDayOfWeek().getValue();

		List<HorarioTaller> delDia = horarios.stream()
				.filter(Objects::nonNull)
				.filter(h -> !Boolean.FALSE.equals(h.getActivo()))
				.filter(h -> Integer.valueOf(dia).equals(h.getDiaSemana()))
				.filter(h -> h.getHoraInicio() != null && h.getHoraFin() != null)
				.sorted(Comparator.comparing(HorarioTaller::getHoraInicio))
				.toList();
		if (delDia.isEmpty()) {
			return List.of();
		}

		List<Franja> ocupadas = franjasOcupadas(citasDelDia, duracionPorServicio);
		LocalTime horaAhora = ahora != null && fecha.equals(ahora.toLocalDate()) ? ahora.toLocalTime() : null;

		List<SlotResponse> slots = new ArrayList<>();
		for (HorarioTaller horario : delDia) {
			// Se trabaja en minutos del día para no dar la vuelta a medianoche.
			int inicioDia = horario.getHoraInicio().getHour() * 60 + horario.getHoraInicio().getMinute();
			int finDia = horario.getHoraFin().getHour() * 60 + horario.getHoraFin().getMinute();
			for (int minuto = inicioDia; minuto + duracion <= finDia; minuto += PASO_MINUTOS) {
				LocalTime inicio = minutos(minuto);
				LocalTime fin = minutos(minuto + duracion);
				boolean ocupado = ocupadas.stream()
						.anyMatch(f -> inicio.isBefore(f.fin()) && f.inicio().isBefore(fin));
				boolean pasado = horaAhora != null && inicio.isBefore(horaAhora);
				slots.add(new SlotResponse(inicio.format(HORA), !ocupado && !pasado));
			}
		}
		return slots;
	}

	/**
	 * Franjas ya reservadas por citas vigentes. Cada cita ocupa la duración de su
	 * servicio; 60 min si no lo tiene o no se conoce.
	 */
	private static List<Franja> franjasOcupadas(List<Cita> citas, Map<String, Integer> duracionPorServicio) {
		if (citas == null) {
			return List.of();
		}
		List<Franja> franjas = new ArrayList<>();
		for (Cita cita : citas) {
			if (cita == null || cita.getHora() == null) {
				continue;
			}
			String estado = cita.getEstado() == null ? "" : cita.getEstado().toUpperCase(Locale.ROOT);
			if (!ESTADOS_QUE_OCUPAN.contains(estado)) {
				continue;
			}
			try {
				LocalTime inicio = LocalTime.parse(cita.getHora(), HORA);
				franjas.add(new Franja(inicio, inicio.plusMinutes(duracion(cita, duracionPorServicio))));
			} catch (DateTimeParseException e) {
				// Hora legacy ilegible: no bloquea ningún slot.
			}
		}
		return franjas;
	}

	/** Duración del servicio de la cita; 60 si la cita no lo tiene o no se conoce. */
	private static int duracion(Cita cita, Map<String, Integer> duracionPorServicio) {
		if (duracionPorServicio == null || cita.getServicioId() == null) {
			return DURACION_CITA_DEFECTO;
		}
		Integer duracion = duracionPorServicio.get(cita.getServicioId());
		return duracion != null && duracion > 0 ? duracion : DURACION_CITA_DEFECTO;
	}

	/** Minutos desde medianoche a {@link LocalTime} dentro del mismo día. */
	private static LocalTime minutos(int minutoDelDia) {
		int normalizado = Math.floorMod(minutoDelDia, MINUTOS_POR_DIA);
		return LocalTime.of(normalizado / 60, normalizado % 60);
	}

	/** Rango medio abierto {@code [inicio, fin)} de una cita. */
	private record Franja(LocalTime inicio, LocalTime fin) {
	}
}
