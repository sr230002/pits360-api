package com.ues.dam.pits360.implementations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.ues.dam.pits360.dtos.PagoRequest;
import com.ues.dam.pits360.entities.Orden;
import com.ues.dam.pits360.entities.OrdenEvento;
import com.ues.dam.pits360.entities.Pago;
import com.ues.dam.pits360.entities.Usuario;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.OrdenEventoRepository;
import com.ues.dam.pits360.repositories.OrdenRepository;
import com.ues.dam.pits360.repositories.PagoRepository;
import com.ues.dam.pits360.repositories.UsuarioRepository;

/**
 * Cobro y cierre: validación del pago, no duplicados y exigencia de pago antes
 * de cerrar. Mockito puro, sin Spring ni BD.
 */
@ExtendWith(MockitoExtension.class)
class PagoServicesTest {

	private static final String ADMIN_EMAIL = "admin@b.com";
	private static final String ORDEN_ID = "o-1";

	@Mock
	private PagoRepository pagoRepository;
	@Mock
	private OrdenRepository ordenRepository;
	@Mock
	private OrdenEventoRepository ordenEventoRepository;
	@Mock
	private UsuarioRepository usuarioRepository;

	@InjectMocks
	private PagoServicesImpl service;

	private Orden orden(String estado) {
		return Orden.builder().id(ORDEN_ID).numero("ORD-2026-0001").estado(estado)
				.vehiculoId("v-1").tallerId("t-1").fecha("2026-11-02").total(100.0)
				.usuarioId("u-1").tecnicoId("t-1").avance(90).build();
	}

	private PagoRequest request(String metodo, Double monto, String referencia) {
		PagoRequest request = new PagoRequest();
		request.setMetodo(metodo);
		request.setMonto(monto);
		request.setReferencia(referencia);
		return request;
	}

	private Pago pagoPagado() {
		return Pago.builder().id("p-1").ordenId(ORDEN_ID).monto(100.0).metodo("EFECTIVO")
				.estado("PAGADO").fechaPago(LocalDateTime.now()).build();
	}

	private void adminAutenticado() {
		when(usuarioRepository.findByEmail(ADMIN_EMAIL))
				.thenReturn(Optional.of(Usuario.builder().id("a-1").email(ADMIN_EMAIL).rol("admin").build()));
	}

	@Test
	void pagoConOrdenEnProcesoFalla409() {
		when(ordenRepository.findByIdForUpdate(ORDEN_ID)).thenReturn(Optional.of(orden("EN_PROCESO")));
		adminAutenticado();

		assertThatThrownBy(() -> service.registrarPago(ORDEN_ID,
				request("EFECTIVO", 100.0, null), ADMIN_EMAIL))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.CONFLICT));
	}

	@Test
	void pagoConMontoCeroFalla400() {
		when(ordenRepository.findByIdForUpdate(ORDEN_ID)).thenReturn(Optional.of(orden("TERMINADA")));
		adminAutenticado();
		when(pagoRepository.findFirstByOrdenIdAndEstadoOrderByFechaPagoDesc(ORDEN_ID, "PAGADO"))
				.thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.registrarPago(ORDEN_ID,
				request("EFECTIVO", 0.0, null), ADMIN_EMAIL))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void transferenciaSinReferenciaFalla400() {
		when(ordenRepository.findByIdForUpdate(ORDEN_ID)).thenReturn(Optional.of(orden("TERMINADA")));
		adminAutenticado();
		when(pagoRepository.findFirstByOrdenIdAndEstadoOrderByFechaPagoDesc(ORDEN_ID, "PAGADO"))
				.thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.registrarPago(ORDEN_ID,
				request("TRANSFERENCIA", 100.0, " "), ADMIN_EMAIL))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void pagoValidoPasaLaOrdenAPagadaYRegistraEvento() {
		when(ordenRepository.findByIdForUpdate(ORDEN_ID)).thenReturn(Optional.of(orden("TERMINADA")));
		adminAutenticado();
		when(pagoRepository.findFirstByOrdenIdAndEstadoOrderByFechaPagoDesc(ORDEN_ID, "PAGADO"))
				.thenReturn(Optional.empty());
		when(pagoRepository.save(any(Pago.class))).thenAnswer(i -> i.getArgument(0));
		when(ordenRepository.save(any(Orden.class))).thenAnswer(i -> i.getArgument(0));
		when(ordenEventoRepository.save(any(OrdenEvento.class))).thenAnswer(i -> i.getArgument(0));

		Orden resultado = service.registrarPago(ORDEN_ID,
				request("EFECTIVO", 100.0, null), ADMIN_EMAIL);

		assertThat(resultado.getEstado()).isEqualTo("PAGADA");
		assertThat(resultado.getAvance()).isEqualTo(95);
		assertThat(resultado.getMetodoPago()).isEqualTo("EFECTIVO");
		ArgumentCaptor<Pago> pago = ArgumentCaptor.forClass(Pago.class);
		verify(pagoRepository).save(pago.capture());
		assertThat(pago.getValue().getEstado()).isEqualTo("PAGADO");
		assertThat(pago.getValue().getMonto()).isEqualTo(100.0);
		assertThat(pago.getValue().getRegistradoPor()).isEqualTo("a-1");
		assertThat(pago.getValue().getFechaPago()).isNotNull();
		ArgumentCaptor<OrdenEvento> evento = ArgumentCaptor.forClass(OrdenEvento.class);
		verify(ordenEventoRepository).save(evento.capture());
		assertThat(evento.getValue().getEstado()).isEqualTo("PAGADA");
		assertThat(evento.getValue().getUsuarioId()).isEqualTo("a-1");
	}

	@Test
	void pagoDuplicadoFalla409() {
		when(ordenRepository.findByIdForUpdate(ORDEN_ID)).thenReturn(Optional.of(orden("TERMINADA")));
		adminAutenticado();
		when(pagoRepository.findFirstByOrdenIdAndEstadoOrderByFechaPagoDesc(ORDEN_ID, "PAGADO"))
				.thenReturn(Optional.of(pagoPagado()));

		assertThatThrownBy(() -> service.registrarPago(ORDEN_ID,
				request("EFECTIVO", 100.0, null), ADMIN_EMAIL))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.CONFLICT));
	}

	@Test
	void cerrarSinPagoFalla409() {
		when(ordenRepository.findByIdForUpdate(ORDEN_ID)).thenReturn(Optional.of(orden("PAGADA")));
		adminAutenticado();
		when(pagoRepository.findFirstByOrdenIdAndEstadoOrderByFechaPagoDesc(ORDEN_ID, "PAGADO"))
				.thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.cerrar(ORDEN_ID, ADMIN_EMAIL))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.CONFLICT));
	}

	@Test
	void cerrarConPagoPasaLaOrdenAFinalizada() {
		when(ordenRepository.findByIdForUpdate(ORDEN_ID)).thenReturn(Optional.of(orden("PAGADA")));
		adminAutenticado();
		when(pagoRepository.findFirstByOrdenIdAndEstadoOrderByFechaPagoDesc(ORDEN_ID, "PAGADO"))
				.thenReturn(Optional.of(pagoPagado()));
		when(ordenRepository.save(any(Orden.class))).thenAnswer(i -> i.getArgument(0));
		when(ordenEventoRepository.save(any(OrdenEvento.class))).thenAnswer(i -> i.getArgument(0));

		Orden resultado = service.cerrar(ORDEN_ID, ADMIN_EMAIL);

		assertThat(resultado.getEstado()).isEqualTo("FINALIZADA");
		assertThat(resultado.getAvance()).isEqualTo(100);
		ArgumentCaptor<OrdenEvento> evento = ArgumentCaptor.forClass(OrdenEvento.class);
		verify(ordenEventoRepository).save(evento.capture());
		assertThat(evento.getValue().getEstado()).isEqualTo("FINALIZADA");
		assertThat(evento.getValue().getUsuarioId()).isEqualTo("a-1");
	}
}
