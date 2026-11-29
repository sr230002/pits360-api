package com.ues.dam.pits360.dtos;

import lombok.Data;

/**
 * Edición de usuario por un admin: solo cambia los campos informados. El email
 * nunca se toca; la contraseña solo se reemplaza cuando llega y {@code rol}
 * permite promover/degradar entre cliente, tecnico y admin.
 */
@Data
public class TecnicoUpdateRequest {

	private String nombre;
	private String telefono;
	private String tallerId;
	private String password;
	private String rol;
}
