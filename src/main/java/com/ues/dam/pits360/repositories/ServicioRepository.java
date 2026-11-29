package com.ues.dam.pits360.repositories;

import java.util.List;

import com.ues.dam.pits360.entities.Servicio;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Acceso a datos de {@code servicios}. La clave primaria es un {@code String}
 * UUID, por eso el tipo de id es {@code String}.
 */
public interface ServicioRepository extends JpaRepository<Servicio, String> {

	/** Lista los servicios vigentes del taller. */
	List<Servicio> findByTallerIdAndActivoTrue(String tallerId);

	/** Todos los servicios del taller, activos o no (vista del admin scoped). */
	List<Servicio> findByTallerId(String tallerId);
}
