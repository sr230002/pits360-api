package com.ues.dam.pits360.implementations;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ues.dam.pits360.configs.AdminScope;
import com.ues.dam.pits360.configs.RoleAuthorities;
import com.ues.dam.pits360.entities.Cita;
import com.ues.dam.pits360.entities.Orden;
import com.ues.dam.pits360.entities.OrdenEvento;
import com.ues.dam.pits360.entities.Servicio;
import com.ues.dam.pits360.entities.Taller;
import com.ues.dam.pits360.entities.Usuario;
import com.ues.dam.pits360.entities.Vehiculo;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.CitaRepository;
import com.ues.dam.pits360.repositories.HorarioTallerRepository;
import com.ues.dam.pits360.repositories.OrdenEventoRepository;
import com.ues.dam.pits360.repositories.OrdenRepository;
import com.ues.dam.pits360.repositories.ServicioRepository;
import com.ues.dam.pits360.repositories.TallerRepository;
import com.ues.dam.pits360.repositories.UsuarioRepository;
import com.ues.dam.pits360.repositories.VehiculoRepository;
import com.ues.dam.pits360.services.CitasServices;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Implementación del CRUD de citas.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CitasServicesImpl implements CitasServices {

	private final CitaRepository citaRepository;
	private final OrdenRepository ordenRepository;
	private final OrdenEventoRepository ordenEventoRepository;
	private final UsuarioRepository usuarioRepository;
	private final VehiculoRepository vehiculoRepository;
	private final TallerRepository tallerRepository;
	private final ServicioRepository servicioRepository;
	private final HorarioTallerRepository horarioTallerRepository;

	private static final java.util.Set<String> ESTADOS_CITA =
			java.util.Set.of("PROGRAMADA", "CONFIRMADA", "CANCELADA", "CONVERTIDA");

	/** Estados que ocupan slot en el taller, igual que {@code DisponibilidadCalculator}. */
	private static final Set<String> ESTADOS_QUE_OCUPAN = Set.of("PROGRAMADA", "CONFIRMADA");

	private static final int DURACION_DEFECTO = 60;
	private static final int PASO_MINUTOS = 30;
	private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
	private static final String SLOT_OCUPADO = "Ese horario ya está ocupado";

	@Override
	@Transactional(readOnly = true)
	public List<Cita> getAll(String estado, String email, String rol) {
		Usuario usuario = usuarioAutenticado(email);
		String filtro = estadoValido(estado);
		List<Cita> citas = switch (RoleAuthorities.normalizar(rol)) {
			case "cliente" -> citaRepository.findByUsuarioId(usuario.getId()).stream()
					.filter(c -> filtro == null || filtro.equals(c.getEstado()))
					.toList();
			// El tAccnico solo ve las citas de su taller: llevan datos de cliente y vehA-culo.
			case "tecnico" -> citasDelTaller(usuario.getTallerId(), filtro);
			case "admin" -> citasDelAdmin(usuario, filtro);
			default -> throw sinPermiso();
		};
		return conEstadoOrden(citas);
	}

	/** Admin con taller solo ve las citas de su taller; admin global ve todas. */
	private List<Cita> citasDelAdmin(Usuario admin, String filtro) {
		return AdminScope.tallerDelAdmin(admin)
				.map(taller -> citasDelTaller(taller, filtro))
				.orElseGet(() -> filtro == null ? citaRepository.findAll()
						: citaRepository.findByEstado(filtro));
	}

	/** Citas del taller, opcionalmente por estado. Sin taller no hay nada que ver. */
	private List<Cita> citasDelTaller(String tallerId, String filtro) {
		if (tallerId == null || tallerId.isBlank()) {
			return List.of();
		}
		List<Cita> base = citaRepository.findByTallerId(tallerId);
		return filtro == null ? base
				: base.stream().filter(c -> filtro.equals(c.getEstado())).toList();
	}

	@Override
	@Transactional(readOnly = true)
	public Cita getById(String id, String email, String rol) {
		Cita cita = findCita(id);
		Usuario usuario = usuarioAutenticado(email);
		switch (RoleAuthorities.normalizar(rol)) {
			case "cliente" -> {
				if (!usuario.getId().equals(cita.getUsuarioId())) {
					throw sinPermiso();
				}
			}
			case "tecnico" -> exigirTallerDeTecnico(usuario, cita.getTallerId());
			case "admin" -> exigirTaller(AdminScope.tallerDelAdmin(usuario), cita.getTallerId());
			default -> throw sinPermiso();
		}
		return conEstadoOrden(cita);
	}

	/**
	 * {@inheritDoc}
	 *
	 * <p>
	 * Valida dueño del vehículo, taller y servicio activos, formato de fecha y
	 * hora, encaje en el horario del taller y solape con las citas vigentes. El
	 * id, el dueño y el estado los pone el servidor: lo del body se ignora.
	 */
	@Override
	@Transactional
	public Cita crear(Cita cita, String email, String rol) {
		if (cita == null) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "El cuerpo de la cita es obligatorio");
		}
		Usuario usuario = usuarioAutenticado(email);
		vehiculoPropio(cita.getVehiculoId(), usuario);
		Taller taller = tallerActivo(cita.getTallerId());
		Servicio servicio = servicioDelTaller(cita.getServicioId(), taller.getId());
		LocalDate fecha = fechaValida(cita.getFecha());
		LocalTime inicio = horaValida(cita.getHora());
		noPasada(fecha, inicio);
		int duracion = duracion(servicio);
		dentroDeHorario(taller.getId(), fecha, inicio, duracion);
		sinSolape(taller.getId(), fecha, inicio, duracion, null);
		cita.setId(UUID.randomUUID().toString());
		cita.setUsuarioId(usuario.getId());
		cita.setEstado("PROGRAMADA");
		try {
			// flush explícito: el índice único ux_citas_slot_activo salta aquí, no en el commit
			// shortcut: el índice solo bloquea mismo inicio; dos inicios distintos que solapan
			// aún pueden colarse en carrera. Migrar a lock por taller si eso importa.
			return citaRepository.saveAndFlush(cita);
		} catch (DataIntegrityViolationException e) {
			log.debug("Slot ocupado por concurrencia: taller={} fecha={} hora={}", taller.getId(), fecha,
					cita.getHora());
			throw new ApiException(HttpStatus.CONFLICT, SLOT_OCUPADO);
		}
	}

	/** Vehículo del body; 404 si no existe, 403 si es de otro usuario. */
	private void vehiculoPropio(String vehiculoId, Usuario usuario) {
		if (vehiculoId == null || vehiculoId.isBlank()) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "vehiculoId es obligatorio");
		}
		Vehiculo vehiculo = vehiculoRepository.findById(vehiculoId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
						"Vehículo no encontrado: " + vehiculoId));
		if (!usuario.getId().equals(vehiculo.getUsuarioId())) {
			throw sinPermiso();
		}
	}

	/** Taller activo; 404 si no existe, 400 si está inactivo. */
	private Taller tallerActivo(String tallerId) {
		if (tallerId == null || tallerId.isBlank()) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "tallerId es obligatorio");
		}
		Taller taller = tallerRepository.findById(tallerId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
						"Taller no encontrado: " + tallerId));
		if (!Boolean.TRUE.equals(taller.getActivo())) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "El taller no está activo");
		}
		return taller;
	}

	/** Servicio activo y del taller de la cita; 400 en cualquier otro caso. */
	private Servicio servicioDelTaller(String servicioId, String tallerId) {
		if (servicioId == null || servicioId.isBlank()) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "servicioId es obligatorio");
		}
		Servicio servicio = servicioRepository.findById(servicioId)
				.orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST,
						"Servicio no encontrado: " + servicioId));
		if (!Boolean.TRUE.equals(servicio.getActivo())) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "El servicio no está activo");
		}
		if (!tallerId.equals(servicio.getTallerId())) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "El servicio no pertenece al taller");
		}
		return servicio;
	}

	/** {@code yyyy-MM-dd} real y no anterior a hoy; 400 si no. */
	private static LocalDate fechaValida(String fecha) {
		if (fecha == null || fecha.isBlank()) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "fecha es obligatoria");
		}
		LocalDate valor;
		try {
			valor = LocalDate.parse(fecha);
		} catch (DateTimeParseException e) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "fecha debe tener formato yyyy-MM-dd");
		}
		if (valor.isBefore(LocalDate.now())) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "fecha no puede ser anterior a hoy");
		}
		return valor;
	}

	/** {@code HH:mm} y múltiplo del paso de 30 min; 400 si no. */
	private static LocalTime horaValida(String hora) {
		if (hora == null || hora.isBlank()) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "hora es obligatoria");
		}
		LocalTime valor;
		try {
			valor = LocalTime.parse(hora, HORA);
		} catch (DateTimeParseException e) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "hora debe tener formato HH:mm");
		}
		if (valor.getMinute() % PASO_MINUTOS != 0) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "hora debe ser un múltiplo de 30 minutos");
		}
		return valor;
	}

	/** Si es hoy, la hora ya no puede haber pasado: 400. */
	private static void noPasada(LocalDate fecha, LocalTime inicio) {
		if (fecha.equals(LocalDate.now()) && !inicio.isAfter(LocalTime.now())) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "hora ya pasó para la fecha de hoy");
		}
	}

	/** El rango {@code [inicio, inicio+duracion)} debe caber en un horario activo del día. */
	private void dentroDeHorario(String tallerId, LocalDate fecha, LocalTime inicio, int duracion) {
		int inicioMin = minutos(inicio);
		int finMin = inicioMin + duracion;
		int dia = fecha.getDayOfWeek().getValue();
		boolean cabe = horarioTallerRepository
				.findByTallerIdAndActivoTrueOrderByDiaSemanaAscHoraInicioAsc(tallerId).stream()
				.filter(h -> Integer.valueOf(dia).equals(h.getDiaSemana()))
				.filter(h -> h.getHoraInicio() != null && h.getHoraFin() != null)
				.anyMatch(h -> inicioMin >= minutos(h.getHoraInicio()) && finMin <= minutos(h.getHoraFin()));
		if (!cabe) {
			throw new ApiException(HttpStatus.BAD_REQUEST,
					"La cita está fuera del horario de atención del taller");
		}
	}

	/**
	 * Ninguna cita {@code PROGRAMADA}/{@code CONFIRMADA} del taller y fecha puede
	 * solaparse con el rango. Cada cita ocupa la duración de su servicio (60 si
	 * no tiene o no se encuentra), igual que el resto del cálculo de slots.
	 */
	private void sinSolape(String tallerId, LocalDate fecha, LocalTime inicio, int duracion,
			String excluirCitaId) {
		List<Cita> existentes = citaRepository.findByTallerIdAndFecha(tallerId, fecha.toString());
		Map<String, Integer> duraciones = duracionesPorServicio(existentes);
		int inicioMin = minutos(inicio);
		int finMin = inicioMin + duracion;
		boolean solapa = existentes.stream().anyMatch(c -> {
			if (c.getHora() == null || !ocupa(c)
					|| (excluirCitaId != null && excluirCitaId.equals(c.getId()))) {
				return false;
			}
			try {
				int otroInicio = minutos(LocalTime.parse(c.getHora(), HORA));
				int otroFin = otroInicio + (c.getServicioId() == null ? DURACION_DEFECTO
						: duraciones.getOrDefault(c.getServicioId(), DURACION_DEFECTO));
				return inicioMin < otroFin && otroInicio < finMin;
			} catch (DateTimeParseException e) {
				return false;
			}
		});
		if (solapa) {
			throw new ApiException(HttpStatus.CONFLICT, SLOT_OCUPADO);
		}
	}

	/** Duraciones de los servicios referidos por las citas, en una sola consulta. */
	private Map<String, Integer> duracionesPorServicio(List<Cita> citas) {
		Set<String> ids = citas.stream()
				.filter(c -> c.getServicioId() != null)
				.map(Cita::getServicioId)
				.collect(Collectors.toSet());
		if (ids.isEmpty()) {
			return Map.of();
		}
		return servicioRepository.findAllById(ids).stream()
				.collect(Collectors.toMap(Servicio::getId, CitasServicesImpl::duracion, (a, b) -> a));
	}

	private static boolean ocupa(Cita cita) {
		String estado = cita.getEstado() == null ? "" : cita.getEstado().toUpperCase(Locale.ROOT);
		return ESTADOS_QUE_OCUPAN.contains(estado);
	}

	private static int duracion(Servicio servicio) {
		Integer duracion = servicio.getDuracion();
		return duracion != null && duracion > 0 ? duracion : DURACION_DEFECTO;
	}

	private static int minutos(LocalTime hora) {
		return hora.getHour() * 60 + hora.getMinute();
	}

	/**
	 * {@inheritDoc}
	 *
	 * <p>
	 * El estado nunca se toca por aquí: solo cambia con el workflow (aprobar,
	 * rechazar, cancelar, convertir). Si cambian fecha u hora se revalidan
	 * formato, horario del taller y solape, excluyendo la propia cita.
	 */
	@Override
	@Transactional
	public Cita update(String id, Cita cita) {
		if (cita == null) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "El cuerpo de la cita es obligatorio");
		}
		Cita existente = findCita(id);
		Optional<String> tallerAdmin = AdminScope.tallerDelAdminAutenticado(usuarioRepository);
		exigirTaller(tallerAdmin, existente.getTallerId());
		String nuevoTaller = informado(cita.getTallerId()) ? cita.getTallerId() : existente.getTallerId();
		String nuevaFecha = informado(cita.getFecha()) ? cita.getFecha() : existente.getFecha();
		String nuevaHora = informado(cita.getHora()) ? cita.getHora() : existente.getHora();
		exigirTaller(tallerAdmin, nuevoTaller);
		if (!Objects.equals(nuevaFecha, existente.getFecha())
				|| !Objects.equals(nuevaHora, existente.getHora())) {
			LocalDate fecha = fechaValida(nuevaFecha);
			LocalTime inicio = horaValida(nuevaHora);
			noPasada(fecha, inicio);
			Taller taller = tallerActivo(nuevoTaller);
			int duracion = existente.getServicioId() == null ? DURACION_DEFECTO
					: servicioRepository.findById(existente.getServicioId())
							.map(CitasServicesImpl::duracion).orElse(DURACION_DEFECTO);
			dentroDeHorario(taller.getId(), fecha, inicio, duracion);
			sinSolape(taller.getId(), fecha, inicio, duracion, id);
		}
		existente.setFecha(nuevaFecha);
		existente.setHora(nuevaHora);
		existente.setTallerId(nuevoTaller);
		if (informado(cita.getVehiculoId())) {
			existente.setVehiculoId(cita.getVehiculoId());
		}
		return citaRepository.save(existente);
	}

	/** true si el campo viene informado (no nulo ni en blanco). */
	private static boolean informado(String valor) {
		return valor != null && !valor.isBlank();
	}

	/**
	 * {@inheritDoc}
	 *
	 * <p>
	 * Se carga la entidad gestionada y se borra con {@code delete}: dentro de la
	 * transacción es un único {@code DELETE} (frente a {@code existsById} +
	 * {@code deleteById}, que serían dos consultas).
	 */
	@Override
	@Transactional
	public void delete(String id) {
		Cita cita = findCita(id);
		exigirTaller(AdminScope.tallerDelAdminAutenticado(usuarioRepository), cita.getTallerId());
		citaRepository.delete(cita);
		log.debug("Cita eliminada: id={}", id);
	}

	@Override
	@Transactional
	public Cita aprobar(String id) {
		Cita cita = findCita(id);
		exigirTaller(AdminScope.tallerDelAdminAutenticado(usuarioRepository), cita.getTallerId());
		if (!"PROGRAMADA".equals(cita.getEstado())) {
			throw new ApiException(HttpStatus.CONFLICT, "La cita no está en estado PROGRAMADA");
		}
		cita.setEstado("CONFIRMADA");
		return citaRepository.save(cita);
	}

	@Override
	@Transactional
	public Cita rechazar(String id) {
		Cita cita = findCita(id);
		exigirTaller(AdminScope.tallerDelAdminAutenticado(usuarioRepository), cita.getTallerId());
		if (!"PROGRAMADA".equals(cita.getEstado())) {
			throw new ApiException(HttpStatus.CONFLICT, "La cita no está en estado PROGRAMADA");
		}
		cita.setEstado("CANCELADA");
		return citaRepository.save(cita);
	}

	@Override
	@Transactional
	public Orden convertir(String citaId, String tecnicoId, String email) {
		Cita cita = findCita(citaId);
		Usuario admin = usuarioRepository.findByEmail(email).orElse(null);
		exigirTaller(AdminScope.tallerDelAdmin(admin), cita.getTallerId());
		if (!"PROGRAMADA".equals(cita.getEstado()) && !"CONFIRMADA".equals(cita.getEstado())) {
			throw new ApiException(HttpStatus.CONFLICT, "La cita ya está " + cita.getEstado());
		}
		Usuario tecnico = tecnicoAsignable(tecnicoId, cita.getTallerId());
		Double precio = cita.getServicioId() == null ? null
				: servicioRepository.findById(cita.getServicioId())
						.map(Servicio::getPrecio)
						.orElse(null);
		Orden orden = new Orden();
		orden.setId(UUID.randomUUID().toString());
		orden.setNumero(siguienteNumero());
		// Nace asignada: el técnico llega en el body de la conversión.
		orden.setEstado("ASIGNADA");
		orden.setVehiculoId(cita.getVehiculoId());
		orden.setTallerId(cita.getTallerId());
		orden.setFecha(LocalDate.now().toString());
		orden.setTotal(precio != null ? precio : 0.0);
		orden.setCitaId(citaId);
		orden.setUsuarioId(cita.getUsuarioId());
		orden.setServicioId(cita.getServicioId());
		orden.setTecnicoId(tecnico.getId());
		orden.setAvance(OrdenWorkflowServicesImpl.avancePara("ASIGNADA"));
		Orden saved = ordenRepository.save(orden);
		cita.setEstado("CONVERTIDA");
		citaRepository.save(cita);
		registrarEvento(saved.getId(), "RECIBIDA", "Orden creada desde cita", admin);
		registrarEvento(saved.getId(), "ASIGNADA", "Técnico asignado", admin);
		return saved;
	}

	/**
	 * Siguiente correlativo del anio: {@code max(sufijo numerico) + 1}. El lock
	 * consultivo serializa la lectura entre instancias; sin el, dos conversiones
	 * simultaneas leen el mismo maximo y repiten numero.
	 *
	 * <p>
	 * shortcut: sin reintento ante DataIntegrityViolationException porque un flush
	 * fallido deja la transaccion en rollback-only; el lock elimina la carrera y el
	 * indice unico ux_ordenes_numero es la red de seguridad. Pasar a una secuencia
	 * de Postgres si esto se vuelve cuello de botella.
	 */
	private String siguienteNumero() {
		ordenRepository.bloquearNumeracion();
		int anio = LocalDate.now().getYear();
		int secuencial = ordenRepository.maxSecuencial("ORD-" + anio + "-%") + 1;
		return String.format("ORD-%d-%04d", anio, secuencial);
	}

	/** TAccnico existente, con rol tecnico y del mismo taller que la cita. */
	private Usuario tecnicoAsignable(String tecnicoId, String tallerId) {
		if (tecnicoId == null || tecnicoId.isBlank()) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "tecnicoId es obligatorio");
		}
		Usuario tecnico = usuarioRepository.findById(tecnicoId.trim())
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
						"Técnico no encontrado: " + tecnicoId));
		if (!"tecnico".equals(RoleAuthorities.normalizar(tecnico.getRol()))) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "El usuario no tiene rol tecnico");
		}
		if (!Objects.equals(tallerId, tecnico.getTallerId())) {
			throw new ApiException(HttpStatus.CONFLICT,
					"El técnico no pertenece al taller de la cita");
		}
		return tecnico;
	}

	/** Un evento del historial de la orden, con el usuario que ejecutó la acción. */
	private void registrarEvento(String ordenId, String estado, String nota, Usuario usuario) {
		ordenEventoRepository.save(OrdenEvento.builder()
				.id(UUID.randomUUID().toString())
				.ordenId(ordenId)
				.estado(estado)
				.nota(nota)
				.usuarioId(usuario != null ? usuario.getId() : null)
				.fecha(LocalDateTime.now())
				.build());
	}

	/**
	 * Rellena {@code ordenId}/{@code estadoOrden} y {@code clienteFotoUrl} de las
	 * citas con una consulta a {@code ordenes} y otra a {@code usuarios} (sin N+1).
	 */
	private List<Cita> conEstadoOrden(List<Cita> citas) {
		conFotoCliente(citas);
		Set<String> ids = citas.stream().map(Cita::getId).filter(Objects::nonNull)
				.collect(Collectors.toSet());
		if (ids.isEmpty()) {
			return citas;
		}
		Map<String, Orden> porCita = new HashMap<>();
		ordenRepository.findByCitaIdIn(ids).forEach(o -> {
			if (o.getCitaId() != null) {
				porCita.putIfAbsent(o.getCitaId(), o);
			}
		});
		citas.forEach(c -> {
			Orden orden = porCita.get(c.getId());
			if (orden != null) {
				c.setOrdenId(orden.getId());
				c.setEstadoOrden(orden.getEstado());
			}
		});
		return citas;
	}

	/** Misma lectura para una sola cita. */
	private Cita conEstadoOrden(Cita cita) {
		return conEstadoOrden(java.util.List.of(cita)).get(0);
	}

	/** Rellena {@code clienteFotoUrl} de todas las citas con una sola consulta a usuarios. */
	private void conFotoCliente(List<Cita> citas) {
		Set<String> usuarioIds = citas.stream().map(Cita::getUsuarioId).filter(Objects::nonNull)
				.collect(Collectors.toSet());
		if (usuarioIds.isEmpty()) {
			return;
		}
		Map<String, String> fotos = usuarioRepository.findAllById(usuarioIds).stream()
				.filter(u -> u.getFotoUrl() != null)
				.collect(Collectors.toMap(Usuario::getId, Usuario::getFotoUrl, (a, b) -> a));
		citas.stream().filter(c -> c.getUsuarioId() != null)
				.forEach(c -> c.setClienteFotoUrl(fotos.get(c.getUsuarioId())));
	}

	@Override
	@Transactional
	public Cita cancelar(String citaId, String email, String rol) {
		Cita cita = findCita(citaId);
		Usuario usuario = usuarioAutenticado(email);
		String rolNormalizado = RoleAuthorities.normalizar(rol);
		if ("cliente".equals(rolNormalizado)) {
			if (!usuario.getId().equals(cita.getUsuarioId())) {
				throw sinPermiso();
			}
		} else if (!"admin".equals(rolNormalizado)) {
			throw sinPermiso();
		} else {
			exigirTaller(AdminScope.tallerDelAdmin(usuario), cita.getTallerId());
		}
		if (!"PROGRAMADA".equals(cita.getEstado()) && !"CONFIRMADA".equals(cita.getEstado())) {
			throw new ApiException(HttpStatus.CONFLICT,
					"La cita no se puede cancelar en estado " + cita.getEstado());
		}
		cita.setEstado("CANCELADA");
		return citaRepository.save(cita);
	}

	/** Busca la entidad o lanza 404. Usa la caché de la transacción en curso. */
	private Cita findCita(String id) {
		return citaRepository.findById(id)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
						"Cita no encontrada: " + id));
	}

	/** {@code null} si no hay filtro; 400 si el estado no está en {@link #ESTADOS_CITA}. */
	private static String estadoValido(String estado) {
		if (estado == null || estado.isBlank()) {
			return null;
		}
		if (!ESTADOS_CITA.contains(estado)) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "Estado inválido: " + estado);
		}
		return estado;
	}

	/** Usuario del token; 401 si el email ya no existe en la base. */
	private Usuario usuarioAutenticado(String email) {
		return usuarioRepository.findByEmail(email)
				.orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED,
						"No autenticado: envía un token Bearer válido"));
	}

	private static ApiException sinPermiso() {
		return new ApiException(HttpStatus.FORBIDDEN, "No tienes permisos para este recurso");
	}

	/** 403 si el admin autenticado está scoped y el recurso es de otro taller. */
	private static void exigirTaller(Optional<String> tallerAdmin, String tallerId) {
		if (!AdminScope.permite(tallerAdmin, tallerId)) {
			throw sinPermiso();
		}
	}

	/** 403 si el tAccnico no pertenece al taller del recurso. */
	private static void exigirTallerDeTecnico(Usuario tecnico, String tallerId) {
		if (tallerId == null || !tallerId.equals(tecnico.getTallerId())) {
			throw sinPermiso();
		}
	}
}
