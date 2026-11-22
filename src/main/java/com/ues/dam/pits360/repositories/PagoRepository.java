package com.ues.dam.pits360.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ues.dam.pits360.entities.Pago;

/**
 * Acceso a datos de pagos de órdenes.
 */
public interface PagoRepository extends JpaRepository<Pago, String> {

	/** Último pago de la orden en ese estado (es el que se muestra en caja). */
	Optional<Pago> findFirstByOrdenIdAndEstadoOrderByFechaPagoDesc(String ordenId, String estado);

	/** Lista todos los pagos de la orden. */
	List<Pago> findByOrdenId(String ordenId);
}
