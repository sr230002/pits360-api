package com.ues.dam.pits360.dtos;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * Cuerpo de la solicitud de reset: solo el email de la cuenta.
 */
@Data
public class ForgotPasswordRequest {

	@NotBlank(message = "El email es obligatorio")
	@Email(message = "El email debe tener un formato válido")
	private String email;
}
