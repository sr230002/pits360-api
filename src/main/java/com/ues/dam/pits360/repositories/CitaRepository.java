package com.ues.dam.pits360.repositories;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ues.dam.pits360.entities.Cita;

/**
 * Acceso a datos de citas de servicio.
 */
public interface CitaRepository extends JpaRepository<Cita, String> {

	List<Cita> findByEstado(String estado);

	/** Lista las citas del cliente. */
	List<Cita> findByUsuarioId(String usuarioId);

	/** Lista las citas del taller en una fecha {@code yyyy-MM-dd}. */
	List<Cita> findByTallerIdAndFecha(String tallerId, String fecha);

	/** Lista las citas del taller (scoping del admin de sucursal). */
	List<Cita> findByTallerId(String tallerId);
}
