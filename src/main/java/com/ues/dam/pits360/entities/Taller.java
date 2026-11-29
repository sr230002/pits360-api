package com.ues.dam.pits360.entities;

import com.ues.dam.pits360.validations.OnCreate;
import com.ues.dam.pits360.validations.OnUpdate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Taller del catálogo, mapea la tabla {@code talleres} de PostgreSQL (Neon).
 * El id es un UUID generado por el servidor al crear (ADR-8), nunca por la app.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "talleres")
public class Taller {

	@Id
	@Column(length = 36)
	private String id;

	@Column(nullable = false)
	@NotBlank(groups = {OnCreate.class, OnUpdate.class})
	private String nombre;

	@Column(nullable = false)
	@NotBlank(groups = {OnCreate.class, OnUpdate.class})
	private String direccion;

	@Column(nullable = false)
	@NotBlank(groups = {OnCreate.class, OnUpdate.class})
	private String telefono;

	@Column(nullable = false)
	@NotNull(groups = {OnCreate.class, OnUpdate.class}, message = "El rating es obligatorio")
	@PositiveOrZero(groups = {OnCreate.class, OnUpdate.class})
	private Double rating;

	/** Coordenadas del taller, opcionales: se rellenan cuando el cliente las pasa. */
	@Column
	@DecimalMin(value = "-90.0", groups = {OnCreate.class, OnUpdate.class})
	@DecimalMax(value = "90.0", groups = {OnCreate.class, OnUpdate.class})
	private Double latitud;

	@Column
	@DecimalMin(value = "-180.0", groups = {OnCreate.class, OnUpdate.class})
	@DecimalMax(value = "180.0", groups = {OnCreate.class, OnUpdate.class})
	private Double longitud;

	/** URL de la foto del taller (Cloudinary); opcional. */
	@Column(name = "foto_url", length = 512)
	private String fotoUrl;

	/** Descripción larga del taller; opcional. */
	@Column(columnDefinition = "text")
	private String descripcion;

	/** Ciudad del taller; la usa el filtro del directorio. */
	@Column(length = 120)
	private String ciudad;

	/** Marca de visible en el catálogo; por defecto activo. */
	@Column(nullable = false)
	@Builder.Default
	private Boolean activo = Boolean.TRUE;

	/** Taller padre en la jerarquía de sucursales; {@code null} = taller raíz. */
	@Column(name = "parent_id", length = 255)
	private String parentId;
}
