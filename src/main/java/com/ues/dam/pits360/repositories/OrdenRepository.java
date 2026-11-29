package com.ues.dam.pits360.repositories;

import java.util.Collection;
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

	/** Órdenes nacidas de las citas indicadas (para el estado real en el DTO de cita). */
	List<Orden> findByCitaIdIn(Collection<String> citaIds);

	/**
	 * Serializa la numeracion de ordenes dentro de la transaccion actual: lock
	 * consultivo de Postgres (7360 = pits360) que se libera al hacer commit. El
	 * valor devuelto es 1 y se ignora; existe porque una funcion {@code void} no
	 * se puede leer como resultado.
	 *
	 * <p>
	 * shortcut: el lock es exclusivo de PostgreSQL y solo lo cubre el smoke test,
	 * porque los tests mockean el repo; cambiar si se migra de motor o al añadir
	 * un test de integración con la base real.
	 */
	@Query(value = "select 1 from (select pg_advisory_xact_lock(7360)) lock", nativeQuery = true)
	int bloquearNumeracion();

	/**
	 * Mayor sufijo numerico de los numeros con el prefijo dado
	 * ({@code ORD-2026-%}); 0 si no hay ninguno. Nativo porque JPQL no castea
	 * substring, con filtro de formato para que una fila rara no rompa el cast.
	 */
	@Query(value = "select coalesce(max(cast(substring(numero from 10) as integer)), 0) "
			+ "from ordenes where numero like :prefijo and numero ~ '^ORD-[0-9]{4}-[0-9]+$'",
			nativeQuery = true)
	int maxSecuencial(@Param("prefijo") String prefijo);
}
