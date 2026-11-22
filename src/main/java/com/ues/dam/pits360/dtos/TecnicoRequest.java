package com.ues.dam.pits360.dtos;

import lombok.Data;

/**
 * Alta de un técnico por parte del admin. El rol lo fija el servidor
 * ({@code tecnico}) y el id se genera con UUID; ambos se ignoran si llegan.
 */
@Data
public class TecnicoRequest {

	private String nombre;
	private String email;
	private String password;
	private String telefono;
	private String tallerId;
}
