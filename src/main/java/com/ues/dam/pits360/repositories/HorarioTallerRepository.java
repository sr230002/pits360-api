package com.ues.dam.pits360.repositories;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ues.dam.pits360.entities.HorarioTaller;

/**
 * Acceso a datos de horarios de atención de talleres.
 */
public interface HorarioTallerRepository extends JpaRepository<HorarioTaller, String> {

	/** Lista todos los horarios del taller, ordenados por día y hora de inicio. */
	List<HorarioTaller> findByTallerIdOrderByDiaSemanaAscHoraInicioAsc(String tallerId);

	/** Lista los horarios vigentes del taller, ordenados por día y hora de inicio. */
	List<HorarioTaller> findByTallerIdAndActivoTrueOrderByDiaSemanaAscHoraInicioAsc(String tallerId);

	/** Borra los horarios del taller (se reemplazan al editar el horario). */
	void deleteByTallerId(String tallerId);
}
