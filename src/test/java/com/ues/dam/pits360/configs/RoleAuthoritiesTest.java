package com.ues.dam.pits360.configs;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;

/**
 * Traducción del rol de la tabla {@code usuarios} a authorities de Spring
 * Security. Cualquier valor desconocido (o nulo) deja al usuario sin roles.
 */
class RoleAuthoritiesTest {

	private static List<String> nombres(String rol) {
		return RoleAuthorities.desde(rol).stream().map(GrantedAuthority::getAuthority).toList();
	}

	@Test
	void clienteProduceRoleCliente() {
		assertThat(nombres("cliente")).containsExactly("ROLE_CLIENTE");
	}

	@Test
	void tecnicoProduceRoleTecnico() {
		assertThat(nombres("tecnico")).containsExactly("ROLE_TECNICO");
	}

	@Test
	void adminProduceRoleAdmin() {
		assertThat(nombres("admin")).containsExactly("ROLE_ADMIN");
	}

	@Test
	void superAdminProduceRoleAdminYRoleSuperAdmin() {
		assertThat(nombres("super_admin")).containsExactly("ROLE_ADMIN", "ROLE_SUPER_ADMIN");
	}

	@Test
	void normalizaEspaciosYMayusculas() {
		assertThat(nombres(" ADMIN ")).containsExactly("ROLE_ADMIN");
	}

	@Test
	void sinRolConocidoDevuelveListaVacia() {
		assertThat(nombres(null)).isEmpty();
		assertThat(nombres("")).isEmpty();
		assertThat(nombres("otro")).isEmpty();
	}
}
