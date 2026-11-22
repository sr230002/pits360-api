package com.ues.dam.pits360.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.ues.dam.pits360.entities.Orden;

import jakarta.persistence.LockModeType;

/**
 * Acceso a datos de órdenes de trabajo.
 */
public interface OrdenRepository extends JpaRepository<Orden, String> {

	List<Orden> findByVehiculoId(String vehiculoId);

	List<Orden> findByTecnicoId(String tecnicoId);

	/** Lista las órdenes del cliente. */
	List<Orden> findByUsuarioId(String usuarioId);

	/** Lista las órdenes del taller. */
	List<Orden> findByTallerId(String tallerId);

	/** Carga la orden con bloqueo de fila: serializa el cobro y evita pagos duplicados. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select o from Orden o where o.id = :id")
	Optional<Orden> findByIdForUpdate(@Param("id") String id);
}
