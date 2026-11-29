package com.ues.dam.pits360.implementations;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.ues.dam.pits360.configs.AdminScope;
import com.ues.dam.pits360.entities.Servicio;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.ServicioRepository;
import com.ues.dam.pits360.repositories.UsuarioRepository;
import com.ues.dam.pits360.services.ServiciosServices;
import com.ues.dam.pits360.utilities.CloudinaryService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Implementación del CRUD de servicios.
 *
 * <p>
 * ADR-8: el id del body se sobreescribe siempre; solo el servidor genera UUIDs.
 * La entidad sale pelada (ADR-10, sin capa DTO).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ServiciosServicesImpl implements ServiciosServices {

	private static final long MAX_TAMANO_BYTES = 5L * 1024 * 1024;
	private static final Set<String> CONTENT_TYPES_PERMITIDOS =
			Set.of("image/jpeg", "image/png", "image/webp", "image/heic", "image/heif");
	private static final String CARPETA_FOTOS = "pits360/servicios";

	private final ServicioRepository servicioRepository;
	private final UsuarioRepository usuarioRepository;
	private final CloudinaryService cloudinaryService;

	@Override
	@Transactional(readOnly = true)
	public List<Servicio> getAll() {
		// Admin de sucursal: solo los servicios de su taller. El resto ve todo.
		return AdminScope.tallerDelAdminAutenticado(usuarioRepository)
				.map(servicioRepository::findByTallerId)
				.orElseGet(servicioRepository::findAll);
	}

	@Override
	@Transactional(readOnly = true)
	public Servicio getById(String id) {
		return findServicio(id);
	}

	@Override
	@Transactional
	public Servicio create(Servicio servicio) {
		servicio.setId(UUID.randomUUID().toString());
		Servicio saved = servicioRepository.save(servicio);
		log.debug("Servicio creado: id={}", saved.getId());
		return saved;
	}

	@Override
	@Transactional
	public Servicio update(String id, Servicio servicio) {
		Servicio existing = findServicio(id);
		existing.setNombre(servicio.getNombre());
		existing.setDescripcion(servicio.getDescripcion());
		existing.setPrecio(servicio.getPrecio());
		existing.setDuracion(servicio.getDuracion());
		// Categoría opcional: null/vacío = no tocar lo guardado.
		if (servicio.getCategoria() != null && !servicio.getCategoria().isBlank()) {
			existing.setCategoria(servicio.getCategoria());
		}
		// La baja lógica y el cambio de taller los manda la app; null = no tocar.
		if (servicio.getActivo() != null) {
			existing.setActivo(servicio.getActivo());
		}
		if (servicio.getTallerId() != null && !servicio.getTallerId().isBlank()) {
			existing.setTallerId(servicio.getTallerId());
		}
		return servicioRepository.save(existing);
	}

	@Override
	@Transactional
	public Servicio subirFoto(String id, MultipartFile file) {
		validarImagen(file);
		Servicio servicio = findServicio(id);
		Object url = cloudinaryService.upload(file, CARPETA_FOTOS).get("secure_url");
		if (url == null) {
			throw new ApiException(HttpStatus.BAD_GATEWAY, "La URL de Cloudinary no llegó.");
		}
		servicio.setFotoUrl(url.toString());
		Servicio saved = servicioRepository.save(servicio);
		log.debug("Foto de servicio actualizada: id={}", id);
		return saved;
	}

	@Override
	@Transactional
	public void delete(String id) {
		Servicio servicio = findServicio(id);
		servicioRepository.delete(servicio);
		log.debug("Servicio eliminado: id={}", id);
	}

	/** Busca la entidad o lanza 404. Usa la caché de la transacción en curso. */
	private Servicio findServicio(String id) {
		return servicioRepository.findById(id)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
						"Servicio no encontrado: " + id));
	}

	/** Archivo no vacío, ≤ 5 MB y content type de imagen permitido. */
	private void validarImagen(MultipartFile file) {
		if (file == null || file.isEmpty()) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "El archivo es obligatorio.");
		}
		if (file.getSize() > MAX_TAMANO_BYTES) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "El archivo supera el máximo de 5 MB.");
		}
		String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase();
		if (!CONTENT_TYPES_PERMITIDOS.contains(contentType)) {
			throw new ApiException(HttpStatus.BAD_REQUEST,
					"Tipo de archivo no permitido. Solo image/jpeg, image/png, image/webp, image/heic e image/heif.");
		}
	}
}
