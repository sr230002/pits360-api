package com.ues.dam.pits360.implementations;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ues.dam.pits360.configs.AdminScope;
import com.ues.dam.pits360.configs.RoleAuthorities;
import com.ues.dam.pits360.entities.Orden;
import com.ues.dam.pits360.entities.OrdenEvento;
import com.ues.dam.pits360.entities.Usuario;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.OrdenEventoRepository;
import com.ues.dam.pits360.repositories.OrdenRepository;
import com.ues.dam.pits360.repositories.UsuarioRepository;
import com.ues.dam.pits360.services.OrdenWorkflowServices;

import lombok.RequiredArgsConstructor;

/**
 * Máquina de estados de la orden: valida transición y rol, guarda la orden y
 * escribe un evento con el usuario que ejecutó el cambio.
 */
@Service
@RequiredArgsConstructor
public class OrdenWorkflowServicesImpl implements OrdenWorkflowServices {

	private static final String RECIBIDA = "RECIBIDA";
	private static final String ASIGNADA = "ASIGNADA";
	private static final String EN_PROCESO = "EN_PROCESO";
	private static final String TERMINADA = "TERMINADA";
	private static final String PAGADA = "PAGADA";
	private static final String FINALIZADA = "FINALIZADA";
	private static final String CANCELADA = "CANCELADA";

	private static final Set<String> CANCELABLES = Set.of(RECIBIDA, ASIGNADA, EN_PROCESO, TERMINADA);

	/** Estados en los que todavía se puede asignar o reasignar el técnico. */
	private static final Set<String> ASIGNABLES = Set.of(RECIBIDA, ASIGNADA, EN_PROCESO);

	/** Estados en los que ya no se admiten notas nuevas. */
	private static final Set<String> SIN_NOTAS = Set.of(TERMINADA, PAGADA, FINALIZADA, CANCELADA);

	/** Limite de la columna {@code ordenes.nota}. */
	private static final int MAX_NOTA = 2000;

	private final OrdenRepository ordenRepository;
	private final OrdenEventoRepository ordenEventoRepository;
	private final UsuarioRepository usuarioRepository;

	@Override
	@Transactional
	public Orden asignarTecnico(String ordenId, String tecnicoId, String emailAdmin) {
		Orden orden = findOrden(ordenId);
		Usuario admin = usuarioAutenticado(emailAdmin);
		exigirTaller(AdminScope.tallerDelAdmin(admin), orden.getTallerId());
		String estadoActual = normalizarEstado(orden.getEstado());
		if (!ASIGNABLES.contains(estadoActual)) {
			throw new ApiException(HttpStatus.CONFLICT,
					"La orden ya fue terminada; no se puede cambiar el técnico");
		}
		if (tecnicoId == null || tecnicoId.isBlank()) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "tecnicoId es obligatorio");
		}
		Usuario tecnico = usuarioRepository.findById(tecnicoId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
						"Técnico no encontrado: " + tecnicoId));
		if (!"tecnico".equals(RoleAuthorities.normalizar(tecnico.getRol()))) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "El usuario no tiene rol tecnico");
		}
		if (orden.getTallerId() != null && !orden.getTallerId().equals(tecnico.getTallerId())) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "El técnico no pertenece al taller de la orden");
		}
		orden.setTecnicoId(tecnico.getId());
		// Reasignar conserva estado y avance; solo la primera asignación mueve a ASIGNADA.
		boolean primeraAsignacion = RECIBIDA.equals(estadoActual);
		if (primeraAsignacion) {
			orden.setEstado(ASIGNADA);
			orden.setAvance(avanceDe(ASIGNADA));
		}
		Orden saved = ordenRepository.save(orden);
		if (primeraAsignacion) {
			registrarEvento(saved.getId(), ASIGNADA, "Técnico asignado", admin.getId());
		} else {
			registrarEvento(saved.getId(), estadoActual,
					"Técnico reasignado: "
							+ (tecnico.getNombre() == null ? tecnico.getId() : tecnico.getNombre()),
					admin.getId());
		}
		return saved;
	}

	@Override
	@Transactional
	public Orden avanzar(String ordenId, String estadoNuevo, String nota, String email, String rol) {
		Orden orden = findOrden(ordenId);
		Usuario ejecutor = usuarioAutenticado(email);
		String rolNormalizado = RoleAuthorities.normalizar(rol);
		boolean admin = "admin".equals(rolNormalizado);
		boolean tecnicoAsignado = "tecnico".equals(rolNormalizado)
				&& ejecutor.getId().equals(orden.getTecnicoId());
		if (!admin && !tecnicoAsignado) {
			throw sinPermiso();
		}
		if (admin) {
			exigirTaller(AdminScope.tallerDelAdmin(ejecutor), orden.getTallerId());
		}
		String actual = orden.getEstado();
		String nuevo = normalizarEstado(estadoNuevo);
		boolean permitida = (ASIGNADA.equals(actual) && EN_PROCESO.equals(nuevo))
				|| (EN_PROCESO.equals(actual) && TERMINADA.equals(nuevo));
		if (!permitida) {
			throw new ApiException(HttpStatus.CONFLICT,
					"Transición no permitida: " + actual + " → " + nuevo);
		}
		orden.setEstado(nuevo);
		orden.setAvance(avanceDe(nuevo));
		Orden saved = ordenRepository.save(orden);
		registrarEvento(saved.getId(), nuevo, nota, ejecutor.getId());
		return saved;
	}

	@Override
	@Transactional
	public Orden cancelar(String ordenId, String nota, String emailAdmin) {
		Orden orden = findOrden(ordenId);
		Usuario admin = usuarioAutenticado(emailAdmin);
		exigirTaller(AdminScope.tallerDelAdmin(admin), orden.getTallerId());
		if (!CANCELABLES.contains(orden.getEstado())) {
			throw new ApiException(HttpStatus.CONFLICT,
					"No se puede cancelar una orden en estado " + orden.getEstado());
		}
		orden.setEstado(CANCELADA);
		orden.setAvance(avanceDe(CANCELADA));
		Orden saved = ordenRepository.save(orden);
		registrarEvento(saved.getId(), CANCELADA, nota, admin.getId());
		return saved;
	}

	@Override
	@Transactional
	public Orden nota(String ordenId, String texto, String email, String rol) {
		Orden orden = findOrden(ordenId);
		Usuario ejecutor = usuarioAutenticado(email);
		String rolNormalizado = RoleAuthorities.normalizar(rol);
		boolean admin = "admin".equals(rolNormalizado);
		boolean tecnicoAsignado = "tecnico".equals(rolNormalizado)
				&& ejecutor.getId().equals(orden.getTecnicoId());
		if (!admin && !tecnicoAsignado) {
			throw sinPermiso();
		}
		if (admin) {
			exigirTaller(AdminScope.tallerDelAdmin(ejecutor), orden.getTallerId());
		}
		String actual = orden.getEstado() == null ? "" : orden.getEstado();
		boolean permitido = ASIGNADA.equals(actual) || EN_PROCESO.equals(actual)
				|| (RECIBIDA.equals(actual) && admin);
		if (!permitido) {
			throw new ApiException(HttpStatus.CONFLICT,
					"No se pueden añadir notas en estado " + actual);
		}
		orden.setNota(acumularNota(orden.getNota(), texto));
		Orden saved = ordenRepository.save(orden);
		registrarEvento(saved.getId(), actual, texto, ejecutor.getId());
		return saved;
	}

	@Override
	@Transactional(readOnly = true)
	public List<OrdenEvento> eventos(String ordenId, String email, String rol) {
		Orden orden = findOrden(ordenId);
		Usuario usuario = usuarioAutenticado(email);
		String rolNormalizado = RoleAuthorities.normalizar(rol);
		switch (rolNormalizado) {
			case "cliente" -> {
				if (!usuario.getId().equals(orden.getUsuarioId())) {
					throw sinPermiso();
				}
			}
			case "tecnico" -> {
				if (!usuario.getId().equals(orden.getTecnicoId())) {
					throw sinPermiso();
				}
			}
			case "admin" -> exigirTaller(AdminScope.tallerDelAdmin(usuario), orden.getTallerId());
			default -> throw sinPermiso();
		}
		return ordenEventoRepository.findByOrdenIdOrderByFechaAsc(ordenId);
	}

	@Override
	public int avanceDe(String estado) {
		return avancePara(estado);
	}

	/** Avance del estado; reutilizado por la conversión de cita. */
	public static int avancePara(String estado) {
		return switch (normalizarEstado(estado)) {
			case RECIBIDA, CANCELADA -> 0;
			case ASIGNADA -> 10;
			case EN_PROCESO -> 50;
			case TERMINADA -> 90;
			case PAGADA -> 95;
			case FINALIZADA -> 100;
			default -> 0;
		};
	}

	/** Escribe un evento del historial; el id y la fecha los pone el servidor. */
	private void registrarEvento(String ordenId, String estado, String nota, String usuarioId) {
		ordenEventoRepository.save(OrdenEvento.builder()
				.id(UUID.randomUUID().toString())
				.ordenId(ordenId)
				.estado(estado)
				.nota(nota)
				.usuarioId(usuarioId)
				.fecha(LocalDateTime.now())
				.build());
	}

	/**
	 * Anexa la nota nueva a la anterior separada por salto de linea; la columna
	 * admite 2000 caracteres.
	 *
	 * <p>
	 * shortcut: si el acumulado pasa de 2000 se descartan las notas mas antiguas
	 * (se recorta el inicio) sin avisar. Pasar a una tabla de notas si el
	 * historial largo importa.
	 */
	private static String acumularNota(String previa, String nueva) {
		String limpia = nueva == null ? null : nueva.trim();
		if (limpia == null || limpia.isEmpty()) {
			return previa;
		}
		String acumulada = previa == null || previa.isBlank() ? limpia : previa + "\n" + limpia;
		return acumulada.length() <= MAX_NOTA ? acumulada
				: acumulada.substring(acumulada.length() - MAX_NOTA);
	}

	private Orden findOrden(String id) {
		return ordenRepository.findById(id)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
						"Orden no encontrada: " + id));
	}

	private Usuario usuarioAutenticado(String email) {
		return usuarioRepository.findByEmail(email)
				.orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED,
						"No autenticado: envía un token Bearer válido"));
	}

	private static String normalizarEstado(String estado) {
		return estado == null ? "" : estado.trim().toUpperCase(Locale.ROOT);
	}

	private static ApiException sinPermiso() {
		return new ApiException(HttpStatus.FORBIDDEN, "No tienes permisos para este recurso");
	}

	/** 403 si el admin está scoped y la orden es de otro taller. */
	private static void exigirTaller(Optional<String> tallerAdmin, String tallerId) {
		if (!AdminScope.permite(tallerAdmin, tallerId)) {
			throw sinPermiso();
		}
	}
}
