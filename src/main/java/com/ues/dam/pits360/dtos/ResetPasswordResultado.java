package com.ues.dam.pits360.dtos;

/**
 * Resultado del reset manual por admin: el email normalizado y la clave
 * temporal en claro. Solo se entrega al admin; en la base queda su hash.
 */
public record ResetPasswordResultado(String email, String passwordTemporal) {
}
