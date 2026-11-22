package com.ues.dam.pits360.implementations;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.ues.dam.pits360.entities.Taller;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.TallerRepository;
import com.ues.dam.pits360.services.TalleresServices;
import com.ues.dam.pits360.utilities.CloudinaryService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Implementación del CRUD de talleres.
 *
 * <p>
 * ADR-8: el id del body se sobreescribe siempre; solo el servidor genera UUIDs.
 * La entidad sale pelada (ADR-10, sin capa DTO).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TalleresServicesImpl implements TalleresServices {

	private static final long MAX_TAMANO_BYTES = 5L * 1024 * 1024;
	private static final Set<String> CONTENT_TYPES_PERMITIDOS =
			Set.of("image/jpeg", "image/png", "image/webp");
	private static final String CARPETA_FOTOS = "pits360/talleres";

	private final TallerRepository tallerRepository;
	private final CloudinaryService cloudinaryService;

	@Override
	@Transactional(readOnly = true)
	public List<Taller> getAll() {
		return tallerRepository.findAll();
	}

	@Override
	@Transactional(readOnly = true)
	public Taller getById(String id) {
		return findTaller(id);
	}

	@Override
	@Transactional
	public Taller create(Taller taller) {
		taller.setId(UUID.randomUUID().toString());
		Taller saved = tallerRepository.save(taller);
		log.debug("Taller creado: id={}", saved.getId());
		return saved;
	}

	@Override
	@Transactional
	public Taller update(String id, Taller taller) {
		Taller existing = findTaller(id);
		existing.setNombre(taller.getNombre());
		existing.setDireccion(taller.getDireccion());
		existing.setTelefono(taller.getTelefono());
		existing.setRating(taller.getRating());
		existing.setDescripcion(taller.getDescripcion());
		existing.setLatitud(taller.getLatitud());
		existing.setLongitud(taller.getLongitud());
		// Ciudad opcional: null/vacío = no tocar lo guardado.
		if (taller.getCiudad() != null && !taller.getCiudad().isBlank()) {
			existing.setCiudad(taller.getCiudad());
		}
		// La baja lógica la manda la app; null = no tocar.
		if (taller.getActivo() != null) {
			existing.setActivo(taller.getActivo());
		}
		return tallerRepository.save(existing);
	}

	@Override
	@Transactional
	public Taller subirFoto(String id, MultipartFile file) {
		validarImagen(file);
		Taller taller = findTaller(id);
		Object url = cloudinaryService.upload(file, CARPETA_FOTOS).get("secure_url");
		if (url == null) {
			throw new ApiException(HttpStatus.BAD_GATEWAY, "La URL de Cloudinary no llegó.");
		}
		taller.setFotoUrl(url.toString());
		Taller saved = tallerRepository.save(taller);
		log.debug("Foto de taller actualizada: id={}", id);
		return saved;
	}

	@Override
	@Transactional
	public void delete(String id) {
		Taller taller = findTaller(id);
		tallerRepository.delete(taller);
		log.debug("Taller eliminado: id={}", id);
	}

	/** Busca la entidad o lanza 404. Usa la caché de la transacción en curso. */
	private Taller findTaller(String id) {
		return tallerRepository.findById(id)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
						"Taller no encontrado: " + id));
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
					"Tipo de archivo no permitido. Solo image/jpeg, image/png e image/webp.");
		}
	}
}
