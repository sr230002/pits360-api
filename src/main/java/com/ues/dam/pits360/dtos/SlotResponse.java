package com.ues.dam.pits360.dtos;

/**
 * Franja candidata de reserva, tal como la devuelve
 * {@code GET /talleres/{id}/disponibilidad}.
 *
 * @param hora       inicio del slot en {@code HH:mm}
 * @param disponible {@code false} si ya está ocupado o ya pasó
 */
public record SlotResponse(String hora, boolean disponible) {
}
