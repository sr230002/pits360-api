package com.ues.dam.pits360.services;

import java.util.List;

import com.ues.dam.pits360.dtos.TecnicoRequest;
import com.ues.dam.pits360.dtos.TecnicoUpdateRequest;
import com.ues.dam.pits360.entities.Usuario;

/**
 * Contrato del recurso {@code /usuarios}: lectura de usuarios.
 *
 * <p>
 * ADR-10: sin capa DTO; la entidad {@link Usuario} entra y sale tal cual
 * (con {@code passwordHash} oculto por {@code @JsonIgnore}). Los fallos se
 * señalan con {@link com.ues.dam.pits360.exceptions.ApiException}.
 */
public interface UsuariosServices {

	/**
	 * Lista usuarios. Si {@code rol} no es null, filtra por rol
	 * (cliente|tecnico|admin); si además viene {@code tallerId}, filtra también
	 * por taller.
	 *
	 * @throws com.ues.dam.pits360.exceptions.ApiException 400 si el rol es inválido
	 */
	List<Usuario> getAll(String rol, String tallerId);

	/**
	 * Busca un usuario por su id.
	 *
	 * @throws com.ues.dam.pits360.exceptions.ApiException 404 si no existe
	 */
	Usuario getById(String id);

	/**
	 * Da de alta un técnico: rol fijo, email único y contraseña con la política
	 * vigente.
	 *
	 * @throws com.ues.dam.pits360.exceptions.ApiException 409 si el email ya
	 *         existe y 400 si el taller no existe o la contraseña no cumple
	 */
	Usuario crearTecnico(TecnicoRequest request);

	/**
	 * Actualiza un usuario. Solo aplica los campos informados; nunca cambia el
	 * email. {@code rol} permite promover o degradar (cliente|tecnico|admin).
	 *
	 * @throws com.ues.dam.pits360.exceptions.ApiException 404 si no existe,
	 *         400 si no es técnico y no se le cambia el rol, el rol es inválido,
	 *         el taller no existe o la contraseña no cumple
	 */
	Usuario actualizarTecnico(String id, TecnicoUpdateRequest request);
}
