package com.ues.dam.pits360.implementations;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ues.dam.pits360.configs.RoleAuthorities;
import com.ues.dam.pits360.entities.Orden;
import com.ues.dam.pits360.entities.Usuario;
import com.ues.dam.pits360.entities.Vehiculo;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.OrdenRepository;
import com.ues.dam.pits360.repositories.UsuarioRepository;
import com.ues.dam.pits360.repositories.VehiculoRepository;
import com.ues.dam.pits360.services.VehiculosServices;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Implementación del CRUD de vehículos.
 *
 * <p>
 * ADR-8: el id del body se sobreescribe siempre; solo el servidor genera UUIDs.
 * La entidad sale pelada (ADR-10, sin capa DTO).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VehiculosServicesImpl implements VehiculosServices {

	/** Combustibles aceptados; se guardan en mayúsculas. */
	private static final Set<String> COMBUSTIBLES = Set.of("GASOLINA", "DIESEL", "ELECTRICO", "HIBRIDO");

	/** ISO 3779: 17 alfanuméricos sin I, O ni Q. */
	private static final Pattern VIN = Pattern.compile("^[A-HJ-NPR-Z0-9]{17}$");

	private final VehiculoRepository vehiculoRepository;
	private final UsuarioRepository usuarioRepository;
	private final OrdenRepository ordenRepository;

	@Override
	@Transactional(readOnly = true)
	public List<Vehiculo> getAll(String email, String rol) {
		Usuario usuario = usuarioAutenticado(email);
		return switch (RoleAuthorities.normalizar(rol)) {
			case "cliente" -> vehiculoRepository.findByUsuarioId(usuario.getId());
			case "tecnico" -> deOrdenesAsignadas(usuario.getId());
			case "admin" -> vehiculoRepository.findAll();
			default -> throw sinPermiso();
		};
	}

	@Override
	@Transactional(readOnly = true)
	public Vehiculo getById(String id, String email, String rol) {
		Vehiculo vehiculo = findVehiculo(id);
		Usuario usuario = usuarioAutenticado(email);
		switch (RoleAuthorities.normalizar(rol)) {
			case "cliente" -> {
				if (!usuario.getId().equals(vehiculo.getUsuarioId())) {
					throw sinPermiso();
				}
			}
			case "tecnico" -> {
				boolean asignado = ordenRepository.findByTecnicoId(usuario.getId()).stream()
						.anyMatch(o -> id.equals(o.getVehiculoId()));
				if (!asignado) {
					throw sinPermiso();
				}
			}
			case "admin" -> {
				// acceso total
			}
			default -> throw sinPermiso();
		}
		return vehiculo;
	}

	@Override
	@Transactional
	public Vehiculo create(Vehiculo vehiculo, String email, String rol) {
		normalizarCombustibleYVin(vehiculo);
		vehiculo.setId(UUID.randomUUID().toString());
		vehiculo.setUsuarioId(usuarioAutenticado(email).getId());
		Vehiculo saved = vehiculoRepository.save(vehiculo);
		log.debug("Vehiculo creado: id={}", saved.getId());
		return saved;
	}

	@Override
	@Transactional
	public Vehiculo update(String id, Vehiculo vehiculo, String email, String rol) {
		Vehiculo existing = findVehiculo(id);
		exigirDuenioOSerAdmin(existing, email, rol, "No puedes modificar un vehículo que no es tuyo");
		normalizarCombustibleYVin(vehiculo);
		existing.setPlaca(vehiculo.getPlaca());
		existing.setMarca(vehiculo.getMarca());
		existing.setModelo(vehiculo.getModelo());
		existing.setAnio(vehiculo.getAnio());
		existing.setKilometraje(vehiculo.getKilometraje());
		existing.setCombustible(vehiculo.getCombustible());
		existing.setVin(vehiculo.getVin());
		return vehiculoRepository.save(existing);
	}

	@Override
	@Transactional
	public void delete(String id, String email, String rol) {
		Vehiculo vehiculo = findVehiculo(id);
		exigirDuenioOSerAdmin(vehiculo, email, rol, "No puedes eliminar un vehículo que no es tuyo");
		vehiculoRepository.delete(vehiculo);
		log.debug("Vehiculo eliminado: id={}", id);
	}

	/** Busca la entidad o lanza 404. Usa la caché de la transacción en curso. */
	private Vehiculo findVehiculo(String id) {
		return vehiculoRepository.findById(id)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
						"Vehiculo no encontrado: " + id));
	}

	/**
	 * Normaliza {@code combustible} y {@code vin} a mayúsculas y sin espacios;
	 * blank pasa a {@code null} (filas legacy). Lanza 400 si el valor no es
	 * válido.
	 */
	private static void normalizarCombustibleYVin(Vehiculo vehiculo) {
		String combustible = normalizar(vehiculo.getCombustible());
		if (combustible != null && !COMBUSTIBLES.contains(combustible)) {
			throw new ApiException(HttpStatus.BAD_REQUEST,
					"El combustible debe ser GASOLINA, DIESEL, ELECTRICO o HIBRIDO");
		}
		vehiculo.setCombustible(combustible);

		String vin = normalizar(vehiculo.getVin());
		if (vin != null && !VIN.matcher(vin).matches()) {
			throw new ApiException(HttpStatus.BAD_REQUEST,
					"El VIN debe tener 17 caracteres alfanumericos (sin I, O, Q)");
		}
		vehiculo.setVin(vin);
	}

	/** Texto recortado en mayúsculas; blank o null quedan en {@code null}. */
	private static String normalizar(String valor) {
		if (valor == null || valor.isBlank()) {
			return null;
		}
		return valor.trim().toUpperCase(Locale.ROOT);
	}

	/** Vehículos de las órdenes asignadas al técnico, sin ids repetidos. */
	private List<Vehiculo> deOrdenesAsignadas(String tecnicoId) {
		List<String> ids = ordenRepository.findByTecnicoId(tecnicoId).stream()
				.map(Orden::getVehiculoId)
				.filter(Objects::nonNull)
				.distinct()
				.toList();
		return ids.isEmpty() ? List.of() : vehiculoRepository.findAllById(ids);
	}

	/** Usuario del token; 401 si el email ya no existe en la base. */
	private Usuario usuarioAutenticado(String email) {
		return usuarioRepository.findByEmail(email)
				.orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED,
						"No autenticado: envía un token Bearer válido"));
	}

	/** 403 si el rol no es admin y el vehículo no es del usuario del token. */
	private void exigirDuenioOSerAdmin(Vehiculo vehiculo, String email, String rol, String mensaje) {
		if ("admin".equals(RoleAuthorities.normalizar(rol))) {
			return;
		}
		if (!usuarioAutenticado(email).getId().equals(vehiculo.getUsuarioId())) {
			throw new ApiException(HttpStatus.FORBIDDEN, mensaje);
		}
	}

	private static ApiException sinPermiso() {
		return new ApiException(HttpStatus.FORBIDDEN, "No tienes permisos para este recurso");
	}
}
