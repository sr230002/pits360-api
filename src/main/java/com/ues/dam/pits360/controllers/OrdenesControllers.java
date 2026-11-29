package com.ues.dam.pits360.controllers;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ues.dam.pits360.configs.RoleAuthorities;
import com.ues.dam.pits360.dtos.ApiResponse;
import com.ues.dam.pits360.dtos.AsignarTecnicoRequest;
import com.ues.dam.pits360.dtos.AvanceRequest;
import com.ues.dam.pits360.dtos.CancelarRequest;
import com.ues.dam.pits360.dtos.NotaRequest;
import com.ues.dam.pits360.dtos.PagoRequest;
import com.ues.dam.pits360.entities.Orden;
import com.ues.dam.pits360.entities.OrdenEvento;
import com.ues.dam.pits360.services.OrdenWorkflowServices;
import com.ues.dam.pits360.services.OrdenesServices;
import com.ues.dam.pits360.services.PagoServices;
import com.ues.dam.pits360.utilities.HandlerResponse;
import com.ues.dam.pits360.validations.OnCreate;
import com.ues.dam.pits360.validations.OnUpdate;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Recurso {@code /ordenes}: CRUD de órdenes de trabajo.
 *
 * <p>
 * Las lecturas (GET) devuelven la entidad pelada: la envuelve
 * {@code ResponseWrapperAdvice} en {@link ApiResponse} con 200. Las
 * operaciones con código o mensaje propios (201 de creación, borrado) usan
 * {@link HandlerResponse}; los errores los traduce
 * {@code GlobalExceptionHandler}. El {@code DELETE} devuelve 200 porque el
 * envelope necesita cuerpo, nunca 204.
 *
 * <p>
 * El cliente ve sus órdenes y el técnico las asignadas; crear, editar y borrar
 * es solo de admin.
 */
@RestController
@RequestMapping("/ordenes")
@RequiredArgsConstructor
public class OrdenesControllers {

	private final OrdenesServices ordenesServices;
	private final OrdenWorkflowServices ordenWorkflowServices;
	private final PagoServices pagoServices;

	/** 200 con las órdenes visibles para el usuario autenticado. */
	@GetMapping
	public List<Orden> getAll() {
		return ordenesServices.getAll(RoleAuthorities.emailAutenticado(), RoleAuthorities.rolAutenticado());
	}

	/** 200 con la orden · 404 si no existe · 403 si no es visible para el rol. */
	@GetMapping("/{id}")
	public Orden getById(@PathVariable String id) {
		return ordenesServices.getById(id, RoleAuthorities.emailAutenticado(),
				RoleAuthorities.rolAutenticado());
	}

	/** 201 con la orden creada · 400 si el body no valida. */
	@PostMapping
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<ApiResponse<Orden>> create(
			@Validated(OnCreate.class) @RequestBody Orden orden) {
		return HandlerResponse.created(ordenesServices.create(orden), "Orden creada exitosamente");
	}

	/** 200 con la orden actualizada · 404 si no existe · 400 si el body no valida. */
	@PutMapping("/{id}")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<ApiResponse<Orden>> update(@PathVariable String id,
			@Validated(OnUpdate.class) @RequestBody Orden orden) {
		return HandlerResponse.ok(ordenesServices.update(id, orden), "Orden actualizada exitosamente");
	}

	/** 200 con {@code data=true} · 404 si no existe. */
	@DeleteMapping("/{id}")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<ApiResponse<Boolean>> delete(@PathVariable String id) {
		ordenesServices.delete(id);
		return HandlerResponse.ok(true, "Orden eliminada exitosamente");
	}

	/** 200 con las órdenes del vehículo; 403 si el cliente no es el dueño (envuelta por el advice). */
	@GetMapping("/vehiculo/{vehiculoId}")
	public List<Orden> getByVehiculo(@PathVariable String vehiculoId) {
		return ordenesServices.getByVehiculo(vehiculoId, RoleAuthorities.emailAutenticado(),
				RoleAuthorities.rolAutenticado());
	}

	/** 200 con las órdenes del técnico; 403 si un técnico pide otro id (envuelta por el advice). */
	@GetMapping("/tecnico/{tecnicoId}")
	public List<Orden> getByTecnico(@PathVariable String tecnicoId) {
		return ordenesServices.getByTecnico(tecnicoId, RoleAuthorities.emailAutenticado(),
				RoleAuthorities.rolAutenticado());
	}

	/** 200 con la orden asignada · 404/400/409. */
	@PostMapping("/{id}/asignar-tecnico")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<ApiResponse<Orden>> asignarTecnico(@PathVariable String id,
			@RequestBody(required = false) AsignarTecnicoRequest request) {
		String tecnicoId = request == null ? null : request.getTecnicoId();
		return HandlerResponse.ok(ordenWorkflowServices.asignarTecnico(id, tecnicoId,
				RoleAuthorities.emailAutenticado()), "Técnico asignado");
	}

	/** 200 con la orden avanzada · 403 si no es el técnico asignado · 409 transición inválida. */
	@PostMapping("/{id}/avance")
	@PreAuthorize("hasAnyRole('TECNICO', 'ADMIN')")
	public ResponseEntity<ApiResponse<Orden>> avanzar(@PathVariable String id,
			@RequestBody(required = false) AvanceRequest request) {
		String estado = request == null ? null : request.getEstado();
		String nota = request == null ? null : request.getNota();
		return HandlerResponse.ok(ordenWorkflowServices.avanzar(id, estado, nota,
				RoleAuthorities.emailAutenticado(), RoleAuthorities.rolAutenticado()),
				"Orden actualizada");
	}

	/** 200 con la orden y la nota guardada · 403/409 si el estado no la admite. */
	@PostMapping("/{id}/nota")
	@PreAuthorize("hasAnyRole('TECNICO', 'ADMIN')")
	public ResponseEntity<ApiResponse<Orden>> nota(@PathVariable String id,
			@Valid @RequestBody NotaRequest request) {
		return HandlerResponse.ok(ordenWorkflowServices.nota(id, request.getTexto(),
				RoleAuthorities.emailAutenticado(), RoleAuthorities.rolAutenticado()),
				"Nota registrada");
	}

	/** 200 con la orden pagada · 400 pago inválido · 409 estado o pago duplicado. */
	@PostMapping("/{id}/pago")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<ApiResponse<Orden>> registrarPago(@PathVariable String id,
			@RequestBody(required = false) PagoRequest request) {
		return HandlerResponse.ok(
				pagoServices.registrarPago(id, request, RoleAuthorities.emailAutenticado()),
				"Pago registrado");
	}

	/** 200 con la orden cerrada (FINALIZADA) · 409 si no está PAGADA o no hay pago. */
	@PostMapping("/{id}/cerrar")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<ApiResponse<Orden>> cerrar(@PathVariable String id) {
		return HandlerResponse.ok(pagoServices.cerrar(id, RoleAuthorities.emailAutenticado()),
				"Orden cerrada");
	}

	/** 200 con la orden cancelada · 409 si ya está PAGADA, FINALIZADA o CANCELADA. */
	@PostMapping("/{id}/cancelar")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<ApiResponse<Orden>> cancelar(@PathVariable String id,
			@RequestBody(required = false) CancelarRequest request) {
		String nota = request == null ? null : request.getNota();
		return HandlerResponse.ok(ordenWorkflowServices.cancelar(id, nota,
				RoleAuthorities.emailAutenticado()), "Orden cancelada");
	}

	/** 200 con el historial visible para cliente dueño, técnico asignado o admin. */
	@GetMapping("/{id}/eventos")
	@PreAuthorize("hasAnyRole('CLIENTE', 'TECNICO', 'ADMIN')")
	public List<OrdenEvento> eventos(@PathVariable String id) {
		return ordenWorkflowServices.eventos(id, RoleAuthorities.emailAutenticado(),
				RoleAuthorities.rolAutenticado());
	}
}
