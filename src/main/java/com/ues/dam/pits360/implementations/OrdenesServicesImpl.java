package com.ues.dam.pits360.implementations;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ues.dam.pits360.configs.AdminScope;
import com.ues.dam.pits360.configs.RoleAuthorities;
import com.ues.dam.pits360.entities.Orden;
import com.ues.dam.pits360.entities.Usuario;
import com.ues.dam.pits360.entities.Vehiculo;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.OrdenRepository;
import com.ues.dam.pits360.repositories.UsuarioRepository;
import com.ues.dam.pits360.repositories.VehiculoRepository;
import com.ues.dam.pits360.services.OrdenesServices;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Implementación del CRUD de órdenes.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrdenesServicesImpl implements OrdenesServices {

	private final OrdenRepository ordenRepository;
	private final UsuarioRepository usuarioRepository;
	private final VehiculoRepository vehiculoRepository;

	/** {@inheritDoc} */
	@Override
	@Transactional(readOnly = true)
	public List<Orden> getAll(String email, String rol) {
		Usuario usuario = usuarioAutenticado(email);
		return switch (RoleAuthorities.normalizar(rol)) {
			case "cliente" -> ordenRepository.findByUsuarioId(usuario.getId());
			case "tecnico" -> ordenRepository.findByTecnicoId(usuario.getId());
			case "admin" -> AdminScope.tallerDelAdmin(usuario)
					.map(ordenRepository::findByTallerId)
					.orElseGet(ordenRepository::findAll);
			default -> throw sinPermiso();
		};
	}

	@Override
	@Transactional(readOnly = true)
	public Orden getById(String id, String email, String rol) {
		Orden orden = findOrden(id);
		Usuario usuario = usuarioAutenticado(email);
		switch (RoleAuthorities.normalizar(rol)) {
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
		return orden;
	}

	/**
	 * {@inheritDoc}
	 *
	 * <p>
	 * El id lo genera siempre el servidor (ADR-8): el que venga en el body se
	 * sobreescribe con un UUID.
	 */
	@Override
	@Transactional
	public Orden create(Orden orden) {
		exigirTaller(AdminScope.tallerDelAdminAutenticado(usuarioRepository), orden.getTallerId());
		orden.setId(UUID.randomUUID().toString());
		return ordenRepository.save(orden);
	}

	/**
	 * {@inheritDoc}
	 *
	 * <p>
	 * {@code estado} y {@code avance} se ignoran: solo los mueve el workflow
	 * ({@code /ordenes/{id}/avance}, pago y cierre).
	 */
	@Override
	@Transactional
	public Orden update(String id, Orden orden) {
		Orden existente = findOrden(id);
		Optional<String> tallerAdmin = AdminScope.tallerDelAdminAutenticado(usuarioRepository);
		exigirTaller(tallerAdmin, existente.getTallerId());
		exigirTaller(tallerAdmin, orden.getTallerId());
		existente.setNumero(orden.getNumero());
		existente.setVehiculoId(orden.getVehiculoId());
		existente.setTallerId(orden.getTallerId());
		existente.setFecha(orden.getFecha());
		existente.setTotal(orden.getTotal());
		existente.setTecnicoId(orden.getTecnicoId());
		existente.setCitaId(orden.getCitaId());
		existente.setNota(orden.getNota());
		existente.setTrabajos(orden.getTrabajos());
		existente.setMetodoPago(orden.getMetodoPago());
		return ordenRepository.save(existente);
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
		Orden orden = findOrden(id);
		exigirTaller(AdminScope.tallerDelAdminAutenticado(usuarioRepository), orden.getTallerId());
		ordenRepository.delete(orden);
		log.debug("Orden eliminada: id={}", id);
	}

	@Override
	@Transactional(readOnly = true)
	public List<Orden> getByVehiculo(String vehiculoId, String email, String rol) {
		Usuario usuario = usuarioAutenticado(email);
		String normalizado = RoleAuthorities.normalizar(rol);
		switch (normalizado) {
			case "cliente" -> {
				Vehiculo vehiculo = vehiculoRepository.findById(vehiculoId)
						.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
								"Vehiculo no encontrado: " + vehiculoId));
				if (!usuario.getId().equals(vehiculo.getUsuarioId())) {
					throw sinPermiso();
				}
			}
			case "tecnico" -> {
				boolean asignado = ordenRepository.findByTecnicoId(usuario.getId()).stream()
						.anyMatch(o -> vehiculoId.equals(o.getVehiculoId()));
				if (!asignado) {
					throw sinPermiso();
				}
			}
			case "admin" -> {
				// el filtro por taller se aplica al resultado
			}
			default -> throw sinPermiso();
		}
		return filtrarPorAlcance(ordenRepository.findByVehiculoId(vehiculoId), usuario, normalizado);
	}

	@Override
	@Transactional(readOnly = true)
	public List<Orden> getByTecnico(String tecnicoId, String email, String rol) {
		Usuario usuario = usuarioAutenticado(email);
		String normalizado = RoleAuthorities.normalizar(rol);
		switch (normalizado) {
			case "tecnico" -> {
				if (!usuario.getId().equals(tecnicoId)) {
					throw sinPermiso();
				}
			}
			case "admin" -> {
				// el filtro por taller se aplica al resultado
			}
			default -> throw sinPermiso();
		}
		return filtrarPorAlcance(ordenRepository.findByTecnicoId(tecnicoId), usuario, normalizado);
	}

	/** Listado completo del admin con taller: solo las órdenes de su taller. */
	private static List<Orden> filtrarPorAlcance(List<Orden> ordenes, Usuario usuario, String rol) {
		if (!"admin".equals(rol)) {
			return ordenes;
		}
		Optional<String> tallerAdmin = AdminScope.tallerDelAdmin(usuario);
		return ordenes.stream().filter(o -> AdminScope.permite(tallerAdmin, o.getTallerId())).toList();
	}

	/** 403 si el admin está scoped y la orden es de otro taller. */
	private static void exigirTaller(Optional<String> tallerAdmin, String tallerId) {
		if (!AdminScope.permite(tallerAdmin, tallerId)) {
			throw sinPermiso();
		}
	}

	/** Busca la entidad o lanza 404. Usa la caché de la transacción en curso. */
	private Orden findOrden(String id) {
		return ordenRepository.findById(id)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
						"Orden no encontrada: " + id));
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
}
