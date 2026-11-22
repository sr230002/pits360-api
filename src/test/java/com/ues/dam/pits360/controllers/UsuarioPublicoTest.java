package com.ues.dam.pits360.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;

import com.ues.dam.pits360.dtos.ApiResponse;
import com.ues.dam.pits360.dtos.UsuarioPublico;
import com.ues.dam.pits360.entities.Usuario;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.services.UsuariosServices;

/**
 * {@code GET /usuarios/{id}/publico}: cualquier usuario autenticado (no solo
 * admin) lee los datos públicos de la contraparte, nunca el email ni el hash.
 */
@ExtendWith(MockitoExtension.class)
class UsuarioPublicoTest {

	private static final String ID = "u1";

	@Mock
	private UsuariosServices usuariosServices;

	@InjectMocks
	private UsuariosControllers usuariosControllers;

	private Usuario usuario() {
		return Usuario.builder().id(ID).nombre("Ana técnica").email("ana@x.com")
				.passwordHash("$2a$10$hash").rol("tecnico").telefono("7777-0000")
				.ciudad("San Salvador").fotoUrl("https://cdn/foto.jpg").tallerId("t1").build();
	}

	@Test
	void devuelveLosSeisCamposPublicos() {
		when(usuariosServices.getById(ID)).thenReturn(usuario());

		ResponseEntity<ApiResponse<UsuarioPublico>> resp = usuariosControllers.getPublico(ID);

		assertThat(resp.getStatusCode().value()).isEqualTo(200);
		assertThat(resp.getBody()).isNotNull();
		assertThat(resp.getBody().getMessage()).isEqualTo("OK");
		UsuarioPublico data = resp.getBody().getData();
		assertThat(data.getId()).isEqualTo(ID);
		assertThat(data.getNombre()).isEqualTo("Ana técnica");
		assertThat(data.getRol()).isEqualTo("tecnico");
		assertThat(data.getTelefono()).isEqualTo("7777-0000");
		assertThat(data.getFotoUrl()).isEqualTo("https://cdn/foto.jpg");
		assertThat(data.getTallerId()).isEqualTo("t1");
	}

	@Test
	void noExponeEmailNiPasswordHash() {
		List<String> campos = Arrays.stream(UsuarioPublico.class.getDeclaredFields())
				.map(Field::getName).toList();

		assertThat(campos).containsExactlyInAnyOrder("id", "nombre", "rol", "telefono", "fotoUrl",
				"tallerId");
	}

	@Test
	void inexistenteDevuelve404() {
		when(usuariosServices.getById("ghost"))
				.thenThrow(new ApiException(HttpStatus.NOT_FOUND, "Usuario no encontrado: ghost"));

		assertThatThrownBy(() -> usuariosControllers.getPublico("ghost"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
	}

	/** Sin esta anotación heredaría {@code hasRole('ADMIN')} de la clase. */
	@Test
	void metodoAnulaElAdminDeLaClase() throws NoSuchMethodException {
		PreAuthorize anotacion = UsuariosControllers.class.getMethod("getPublico", String.class)
				.getAnnotation(PreAuthorize.class);

		assertThat(anotacion).isNotNull();
		assertThat(anotacion.value()).isEqualTo("isAuthenticated()");
	}
}
