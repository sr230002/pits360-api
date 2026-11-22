package com.ues.dam.pits360.repositories;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ues.dam.pits360.entities.OrdenEvento;

/**
 * Acceso a datos del historial de eventos de órdenes.
 */
public interface OrdenEventoRepository extends JpaRepository<OrdenEvento, String> {

	/** Lista los eventos de la orden en orden cronológico (línea de tiempo del tracking). */
	List<OrdenEvento> findByOrdenIdOrderByFechaAsc(String ordenId);
}
