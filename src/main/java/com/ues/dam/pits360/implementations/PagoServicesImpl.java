package com.ues.dam.pits360.implementations;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ues.dam.pits360.configs.AdminScope;
import com.ues.dam.pits360.dtos.PagoRequest;
import com.ues.dam.pits360.entities.Orden;
import com.ues.dam.pits360.entities.OrdenEvento;
import com.ues.dam.pits360.entities.Pago;
import com.ues.dam.pits360.entities.Usuario;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.OrdenEventoRepository;
import com.ues.dam.pits360.repositories.OrdenRepository;
import com.ues.dam.pits360.repositories.PagoRepository;
import com.ues.dam.pits360.repositories.UsuarioRepository;
import com.ues.dam.pits360.services.PagoServices;

import lombok.RequiredArgsConstructor;

/**
 * Cobro en efectivo o transferencia y cierre de la orden, con evento por paso.
 */
@Service
@RequiredArgsConstructor
public class PagoServicesImpl implements PagoServices {

	private static final String TERMINADA = "TERMINADA";
	private static final String PAGADA = "PAGADA";
	private static final String FINALIZADA = "FINALIZADA";
	private static final String PAGADO = "PAGADO";

	private static final Set<String> METODOS = Set.of("EFECTIVO", "TRANSFERENCIA");

	private final PagoRepository pagoRepository;
	private final OrdenRepository ordenRepository;
	private final OrdenEventoRepository ordenEventoRepository;
	private final UsuarioRepository usuarioRepository;

	@Override
	@Transactional
	public Orden registrarPago(String ordenId, PagoRequest request, String emailAdmin) {
		if (request == null) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "El cuerpo del pago es obligatorio");
		}
		Orden orden = findOrdenParaCobro(ordenId);
		Usuario admin = usuarioAutenticado(emailAdmin);
		exigirTaller(admin, orden);
		if (!TERMINADA.equals(orden.getEstado())) {
			throw new ApiException(HttpStatus.CONFLICT,
					"La orden no está TERMINADA: " + orden.getEstado());
		}
		if (pagoRepository.findFirstByOrdenIdAndEstadoOrderByFechaPagoDesc(ordenId, PAGADO).isPresent()) {
			throw new ApiException(HttpStatus.CONFLICT, "La orden ya tiene un pago registrado");
		}
		String metodo = request.getMetodo() == null ? ""
				: request.getMetodo().trim().toUpperCase(Locale.ROOT);
		if (!METODOS.contains(metodo)) {
			throw new ApiException(HttpStatus.BAD_REQUEST,
					"metodo debe ser EFECTIVO o TRANSFERENCIA");
		}
		Double monto = request.getMonto();
		if (monto == null || monto <= 0) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "monto debe ser mayor que 0");
		}
		if ("TRANSFERENCIA".equals(metodo)
				&& (request.getReferencia() == null || request.getReferencia().isBlank())) {
			throw new ApiException(HttpStatus.BAD_REQUEST,
					"referencia es obligatoria para transferencia");
		}
		pagoRepository.save(Pago.builder()
				.id(UUID.randomUUID().toString())
				.ordenId(ordenId)
				.monto(monto)
				.metodo(metodo)
				.estado(PAGADO)
				.referencia(request.getReferencia())
				.registradoPor(admin.getId())
				.fechaPago(LocalDateTime.now())
				.build());
		orden.setEstado(PAGADA);
		orden.setMetodoPago(metodo);
		orden.setAvance(95);
		Orden saved = ordenRepository.save(orden);
		registrarEvento(saved.getId(), PAGADA,
				"Pago registrado: " + metodo + " " + monto, admin.getId());
		return saved;
	}

	@Override
	@Transactional
	public Orden cerrar(String ordenId, String emailAdmin) {
		Orden orden = findOrdenParaCobro(ordenId);
		Usuario admin = usuarioAutenticado(emailAdmin);
		exigirTaller(admin, orden);
		if (!PAGADA.equals(orden.getEstado())) {
			throw new ApiException(HttpStatus.CONFLICT,
					"La orden no está PAGADA: " + orden.getEstado());
		}
		if (pagoRepository.findFirstByOrdenIdAndEstadoOrderByFechaPagoDesc(ordenId, PAGADO).isEmpty()) {
			throw new ApiException(HttpStatus.CONFLICT, "La orden no tiene un pago PAGADO");
		}
		orden.setEstado(FINALIZADA);
		orden.setAvance(100);
		Orden saved = ordenRepository.save(orden);
		registrarEvento(saved.getId(), FINALIZADA, "Orden cerrada", admin.getId());
		return saved;
	}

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

	private Orden findOrdenParaCobro(String id) {
		return ordenRepository.findByIdForUpdate(id)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
						"Orden no encontrada: " + id));
	}

	/** 403 si el admin está scoped y la orden es de otro taller. */
	private void exigirTaller(Usuario admin, Orden orden) {
		if (!AdminScope.permite(AdminScope.tallerDelAdmin(admin), orden.getTallerId())) {
			throw new ApiException(HttpStatus.FORBIDDEN, "No tienes permisos para este recurso");
		}
	}

	private Usuario usuarioAutenticado(String email) {
		return usuarioRepository.findByEmail(email)
				.orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED,
						"No autenticado: envía un token Bearer válido"));
	}
}
