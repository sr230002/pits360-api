package com.ues.dam.pits360.dtos;

import lombok.Data;

/**
 * Alta de staff por parte del admin: {@code tecnico} (por defecto) o
 * {@code admin}, este último solo si lo concede un super_admin. El id se genera
 * con UUID y se ignora si llega.
 */
@Data
public class TecnicoRequest {

	private String nombre;
	private String email;
	private String password;
	private String telefono;
	private String tallerId;
	/** {@code admin} o {@code tecnico}; nulo equivale a {@code tecnico}. */
	private String rol;
}
