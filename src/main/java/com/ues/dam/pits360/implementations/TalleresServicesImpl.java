package com.ues.dam.pits360.implementations;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.ues.dam.pits360.configs.AdminScope;
import com.ues.dam.pits360.configs.RoleAuthorities;
import com.ues.dam.pits360.entities.Taller;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.TallerRepository;
import com.ues.dam.pits360.repositories.UsuarioRepository;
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
			Set.of("image/jpeg", "image/png", "image/webp", "image/heic", "image/heif");
	private static final String CARPETA_FOTOS = "pits360/talleres";

	private final TallerRepository tallerRepository;
	private final UsuarioRepository usuarioRepository;
	private final CloudinaryService cloudinaryService;

	@Override
	@Transactional(readOnly = true)
	public List<Taller> getAll() {
		// Admin de sucursal: solo su taller. Cliente/técnico y admin global: todo.
		return AdminScope.tallerDelAdminAutenticado(usuarioRepository)
				.map(tallerId -> tallerRepository.findAllById(List.of(tallerId)))
				.orElseGet(tallerRepository::findAll);
	}

	@Override
	@Transactional(readOnly = true)
	public Taller getById(String id) {
		Taller taller = findTaller(id);
		exigirTallerPropio(id);
		return taller;
	}

	@Override
	@Transactional
	public Taller create(Taller taller) {
		if (!RoleAuthorities.esSuperAdminAutenticado()) {
			throw new ApiException(HttpStatus.FORBIDDEN,
					"Solo un super_admin puede crear talleres");
		}
		taller.setId(UUID.randomUUID().toString());
		taller.setParentId(validarParent(taller.getParentId(), taller.getId()));
		Taller saved = tallerRepository.save(taller);
		log.debug("Taller creado: id={}", saved.getId());
		return saved;
	}

	@Override
	@Transactional
	public Taller update(String id, Taller taller) {
		Taller existing = findTaller(id);
		exigirTallerPropio(id);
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
		// Padre: null = no tocar; vacío = dejar como raíz.
		if (taller.getParentId() != null) {
			existing.setParentId(validarParent(taller.getParentId(), id));
		}
		return tallerRepository.save(existing);
	}

	@Override
	@Transactional
	public Taller subirFoto(String id, MultipartFile file) {
		validarImagen(file);
		Taller taller = findTaller(id);
		exigirTallerPropio(id);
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
		exigirTallerPropio(id);
		tallerRepository.delete(taller);
		log.debug("Taller eliminado: id={}", id);
	}

	/** 403 si el admin autenticado gestiona un taller distinto al suyo. */
	private void exigirTallerPropio(String tallerId) {
		if (!AdminScope.permite(AdminScope.tallerDelAdminAutenticado(usuarioRepository), tallerId)) {
			throw new ApiException(HttpStatus.FORBIDDEN, "No tienes permisos para este recurso");
		}
	}

	/** Busca la entidad o lanza 404. Usa la caché de la transacción en curso. */
	private Taller findTaller(String id) {
		return tallerRepository.findById(id)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
						"Taller no encontrado: " + id));
	}

	/**
	 * Normaliza el padre y lo valida: debe existir, no ser el propio taller y no
	 * formar ciclo directo (A→B→A). Devuelve {@code null} para un padre vacío.
	 */
	private String validarParent(String parentId, String tallerId) {
		if (parentId == null || parentId.isBlank()) {
			return null;
		}
		String padreId = parentId.trim();
		if (padreId.equals(tallerId)) {
			throw new ApiException(HttpStatus.BAD_REQUEST,
					"Un taller no puede ser su propio padre");
		}
		Taller padre = tallerRepository.findById(padreId)
				.orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST,
						"Taller padre no encontrado: " + padreId));
		// shortcut: solo detecta ciclo directo; cadenas más largas (A→B→C→A)
		// pasan. Subir a recorrido completo si la jerarquía crece.
		if (tallerId != null && tallerId.equals(padre.getParentId())) {
			throw new ApiException(HttpStatus.BAD_REQUEST,
					"Ciclo de talleres: " + padreId + " ya tiene como padre a " + tallerId);
		}
		return padreId;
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
