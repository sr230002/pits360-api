package com.ues.dam.pits360.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.ues.dam.pits360.dtos.ApiResponse;
import com.ues.dam.pits360.dtos.ForgotPasswordRequest;
import com.ues.dam.pits360.services.AuthServices;

/**
 * Endpoint de reset: envelope {@code {data,message,method}} con mensaje
 * genérico y sin clave temporal (no permite enumerar correos).
 */
@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

	@Mock
	private AuthServices authServices;

	@InjectMocks
	private AuthController controller;

	@Test
	void forgotPasswordDevuelve200GenericoSinClaveTemporal() {
		ForgotPasswordRequest req = new ForgotPasswordRequest();
		req.setEmail("ana@b.com");

		ResponseEntity<ApiResponse<Map<String, Object>>> resp = controller.forgotPassword(req);

		assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(resp.getBody().getMessage()).contains("Si el correo existe");
		assertThat(resp.getBody().getData()).doesNotContainKey("passwordTemporal");
		verify(authServices).solicitarReset("ana@b.com");
	}

	@Test
	void forgotPasswordRespondeIgualExistaONoLaCuenta() {
		ForgotPasswordRequest existente = new ForgotPasswordRequest();
		existente.setEmail("ana@b.com");
		ForgotPasswordRequest inexistente = new ForgotPasswordRequest();
		inexistente.setEmail("nadie@b.com");

		var uno = controller.forgotPassword(existente);
		var otro = controller.forgotPassword(inexistente);

		assertThat(uno.getStatusCode()).isEqualTo(otro.getStatusCode());
		assertThat(uno.getBody()).isEqualTo(otro.getBody());
	}
}
