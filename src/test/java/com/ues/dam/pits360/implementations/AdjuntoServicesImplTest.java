package com.ues.dam.pits360.implementations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.ues.dam.pits360.entities.Adjunto;
import com.ues.dam.pits360.entities.Orden;
import com.ues.dam.pits360.entities.Usuario;
import com.ues.dam.pits360.entities.Vehiculo;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.AdjuntoRepository;
import com.ues.dam.pits360.repositories.OrdenAdjuntoRepository;
import com.ues.dam.pits360.repositories.OrdenRepository;
import com.ues.dam.pits360.repositories.UsuarioRepository;
import com.ues.dam.pits360.repositories.VehiculoRepository;
import com.ues.dam.pits360.utilities.CloudinaryService;

@ExtendWith(MockitoExtension.class)
class AdjuntoServicesImplTest {

	private static final String ID = "123e4567-e89b-12d3-a456-426614174000";
	private static final String OTRO_ID = "00000000-0000-0000-0000-000000000abc";

	@Mock
	private AdjuntoRepository adjuntoRepository;
	@Mock
	private OrdenAdjuntoRepository ordenAdjuntoRepository;
	@Mock
	private CloudinaryService cloudinaryService;
	@Mock
	private UsuarioRepository usuarioRepository;
	@Mock
	private VehiculoRepository vehiculoRepository;
	@Mock
	private OrdenRepository ordenRepository;

	@InjectMocks
	private AdjuntoServicesImpl service;

	@AfterEach
	void limpiarContexto() {
		SecurityContextHolder.clearContext();
	}

	private MockMultipartFile archivo(String contentType, int size) {
		byte[] data = new byte[size];
		return new MockMultipartFile("file", "test.bin", contentType, data);
	}

	private void autenticarComo(String email, String userId) {
		autenticarComo(email, userId, "cliente");
	}

	private void autenticarComo(String email, String userId, String rol) {
		SecurityContextHolder.getContext().setAuthentication(
				new UsernamePasswordAuthenticationToken(email, null, List.of()));
		when(usuarioRepository.findByEmail(email))
				.thenReturn(Optional.of(Usuario.builder().id(userId).email(email).nombre("U").rol(rol).passwordHash("h").build()));
	}

	private Vehiculo vehiculoDe(String duenioId) {
		return Vehiculo.builder().id(ID).usuarioId(duenioId).build();
	}

	private Orden ordenDe(String clienteId, String tecnicoId) {
		return Orden.builder().id(ID).usuarioId(clienteId).tecnicoId(tecnicoId).build();
	}

	@Test
	void subirArchivoNullLanza400() {
		assertThatThrownBy(() -> service.subir(null, "APP_LOGOS", null, null, null, null))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void subirArchivoVacioLanza400() {
		MockMultipartFile vacio = new MockMultipartFile("file", "vacio.txt", "image/jpeg", new byte[0]);
		assertThatThrownBy(() -> service.subir(vacio, "APP_LOGOS", null, null, null, null))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void subirArchivoMayorA5MBLanza400() {
		MockMultipartFile grande = archivo("image/jpeg", (int) (5L * 1024 * 1024) + 1);
		assertThatThrownBy(() -> service.subir(grande, "APP_LOGOS", null, null, null, null))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void subirTipoNoPermitidoLanza400() {
		MockMultipartFile txt = archivo("text/plain", 10);
		assertThatThrownBy(() -> service.subir(txt, "APP_LOGOS", null, null, null, null))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void subirHeicAceptado() {
		autenticarComo("a@test.com", "admin1", "admin");
		when(cloudinaryService.upload(any(), anyString())).thenReturn(Map.of(
				"secure_url", "https://res.cloudinary.com/x/image/upload/v1/a.heic",
				"public_id", "pits360/app/logos/a",
				"format", "heic", "bytes", 10L, "original_filename", "a.heic"));
		when(adjuntoRepository.save(any(Adjunto.class))).thenAnswer(inv -> inv.getArgument(0));
		MockMultipartFile file = archivo("image/heic", 10);
		Adjunto guardado = service.subir(file, "APP_LOGOS", null, null, null, null);
		assertThat(guardado.getTipoArchivo()).isEqualTo("imagen");
	}

	@Test
	void subirGifRechazadoLanza400() {
		MockMultipartFile gif = archivo("image/gif", 10);
		assertThatThrownBy(() -> service.subir(gif, "APP_LOGOS", null, null, null, null))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void categoriaInvalidaLanza400() {
		MockMultipartFile file = archivo("image/jpeg", 10);
		assertThatThrownBy(() -> service.subir(file, "NO_EXISTE", null, null, null, null))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void ambosDuenosALaVezLanza400() {
		autenticarComo("a@test.com", "admin1", "admin");
		MockMultipartFile file = archivo("image/jpeg", 10);
		assertThatThrownBy(() -> service.subir(file, "APP_LOGOS", null, ID, OTRO_ID, null))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void sinAutenticacionEnCategoriaConUsuarioLanza401() {
		MockMultipartFile file = archivo("image/jpeg", 10);
		assertThatThrownBy(() -> service.subir(file, "CLIENTE_PERFIL", null, null, null, null))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
	}

	@Test
	void usuarioIdDeOtroLanza403() {
		autenticarComo("u@test.com", "u1");
		MockMultipartFile file = archivo("image/jpeg", 10);
		assertThatThrownBy(() -> service.subir(file, "CLIENTE_PERFIL", "u2", null, null, null))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void limite20PorOrdenLanza400() {
		autenticarComo("u@test.com", "u1");
		when(ordenRepository.findById(ID)).thenReturn(Optional.of(ordenDe("u1", null)));
		when(ordenAdjuntoRepository.countByOrdenId(ID)).thenReturn(20L);
		MockMultipartFile file = archivo("image/jpeg", 10);
		assertThatThrownBy(() -> service.subir(file, "ORDEN_EVIDENCIA", null, null, ID, null))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void vehiculoInexistenteLanza404() {
		autenticarComo("u@test.com", "u1");
		when(vehiculoRepository.findById(ID)).thenReturn(Optional.empty());
		MockMultipartFile file = archivo("image/jpeg", 10);
		assertThatThrownBy(() -> service.subir(file, "CLIENTE_VEHICULO", "u1", ID, null, null))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
	}

	@Test
	void ordenInexistenteLanza404() {
		autenticarComo("u@test.com", "u1");
		when(ordenRepository.findById(ID)).thenReturn(Optional.empty());
		MockMultipartFile file = archivo("image/jpeg", 10);
		assertThatThrownBy(() -> service.subir(file, "ORDEN_EVIDENCIA", null, null, ID, null))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
	}

	@Test
	void cloudinaryFallaLanza502() {
		autenticarComo("u@test.com", "u1", "admin");
		when(cloudinaryService.upload(any(), anyString()))
				.thenThrow(new ApiException(HttpStatus.BAD_GATEWAY, "fallo cloud"));
		MockMultipartFile file = archivo("image/jpeg", 10);
		assertThatThrownBy(() -> service.subir(file, "APP_LOGOS", null, null, null, null))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));
	}

	@Test
	void subirOkDevuelveAdjunto() {
		autenticarComo("a@test.com", "admin1", "admin");
		when(cloudinaryService.upload(any(), anyString())).thenReturn(Map.of(
				"secure_url", "https://res.cloudinary.com/x/image/upload/v1/a.jpg",
				"public_id", "pits360/app/logos/a",
				"format", "jpg",
				"bytes", 10L,
				"original_filename", "a.jpg"));
		when(adjuntoRepository.save(any(Adjunto.class))).thenAnswer(inv -> inv.getArgument(0));
		MockMultipartFile file = archivo("image/jpeg", 10);
		Adjunto guardado = service.subir(file, "APP_LOGOS", null, null, null, null);
		assertThat(guardado).isNotNull();
		assertThat(guardado.getUrl()).contains("cloudinary");
		assertThat(guardado.getTipoArchivo()).isEqualTo("imagen");
	}

	// --- IDOR: dueño del recurso padre o admin ---

	@Test
	void clienteNoSubeEnVehiculoAjeno() {
		autenticarComo("u@test.com", "u1");
		when(vehiculoRepository.findById(ID)).thenReturn(Optional.of(vehiculoDe("u2")));
		MockMultipartFile file = archivo("image/jpeg", 10);
		assertThatThrownBy(() -> service.subir(file, "CLIENTE_VEHICULO", "u1", ID, null, null))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void clienteNoSubeEnOrdenAjena() {
		autenticarComo("u@test.com", "u1");
		when(ordenRepository.findById(ID)).thenReturn(Optional.of(ordenDe("u2", "u3")));
		MockMultipartFile file = archivo("image/jpeg", 10);
		assertThatThrownBy(() -> service.subir(file, "ORDEN_EVIDENCIA", null, null, ID, null))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void tecnicoAsignadoSiSubeEnSuOrden() {
		autenticarComo("t@test.com", "u1", "tecnico");
		when(ordenRepository.findById(ID)).thenReturn(Optional.of(ordenDe("u2", "u1")));
		when(cloudinaryService.upload(any(), anyString())).thenReturn(Map.of(
				"secure_url", "https://res.cloudinary.com/x/image/upload/v1/a.jpg",
				"public_id", "pits360/ordenes/" + ID + "/evidencias/a",
				"format", "jpg", "bytes", 10L, "original_filename", "a.jpg"));
		when(adjuntoRepository.save(any(Adjunto.class))).thenAnswer(inv -> inv.getArgument(0));
		MockMultipartFile file = archivo("image/jpeg", 10);
		assertThat(service.subir(file, "ORDEN_EVIDENCIA", null, null, ID, null)).isNotNull();
	}

	@Test
	void clienteNoSubeCategoriaAdmin() {
		autenticarComo("u@test.com", "u1");
		MockMultipartFile file = archivo("image/jpeg", 10);
		assertThatThrownBy(() -> service.subir(file, "ADMIN_CATALOGO", null, null, null, null))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void clienteNoSubeCategoriaApp() {
		autenticarComo("u@test.com", "u1");
		MockMultipartFile file = archivo("image/jpeg", 10);
		assertThatThrownBy(() -> service.subir(file, "APP_LOGOS", null, null, null, null))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void adminSiSubeCategoriaAdmin() {
		autenticarComo("a@test.com", "admin1", "admin");
		when(cloudinaryService.upload(any(), anyString())).thenReturn(Map.of(
				"secure_url", "https://res.cloudinary.com/x/image/upload/v1/a.jpg",
				"public_id", "pits360/admin/catalogo/a",
				"format", "jpg", "bytes", 10L, "original_filename", "a.jpg"));
		when(adjuntoRepository.save(any(Adjunto.class))).thenAnswer(inv -> inv.getArgument(0));
		MockMultipartFile file = archivo("image/jpeg", 10);
		assertThat(service.subir(file, "ADMIN_CATALOGO", null, null, null, null)).isNotNull();
	}

	@Test
	void clienteNoListaAdjuntosDeVehiculoAjeno() {
		autenticarComo("u@test.com", "u1");
		when(vehiculoRepository.findById(ID)).thenReturn(Optional.of(vehiculoDe("u2")));
		assertThatThrownBy(() -> service.listarPorVehiculo(ID))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void duenioListaAdjuntosDeSuVehiculo() {
		autenticarComo("u@test.com", "u1");
		when(vehiculoRepository.findById(ID)).thenReturn(Optional.of(vehiculoDe("u1")));
		when(adjuntoRepository.findByVehiculoId(ID)).thenReturn(List.of());
		assertThat(service.listarPorVehiculo(ID)).isEmpty();
	}

	@Test
	void listarVehiculoInexistenteLanza404() {
		when(vehiculoRepository.findById(ID)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> service.listarPorVehiculo(ID))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
	}

	@Test
	void tecnicoNoListaAdjuntosDeOrdenAjena() {
		autenticarComo("t@test.com", "u1", "tecnico");
		when(ordenRepository.findById(ID)).thenReturn(Optional.of(ordenDe("u2", "u3")));
		assertThatThrownBy(() -> service.listarPorOrden(ID))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void clienteNoBorraAdjuntoDeVehiculoAjeno() {
		autenticarComo("u@test.com", "u1");
		Adjunto adjunto = Adjunto.builder().adjuntoId(OTRO_ID).vehiculoId(ID)
				.publicId("p").tipoArchivo("imagen").build();
		when(adjuntoRepository.findById(OTRO_ID)).thenReturn(Optional.of(adjunto));
		when(vehiculoRepository.findById(ID)).thenReturn(Optional.of(vehiculoDe("u2")));
		assertThatThrownBy(() -> service.eliminar(OTRO_ID))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void clienteNoBorraAdjuntoSinPadre() {
		autenticarComo("u@test.com", "u1");
		Adjunto adjunto = Adjunto.builder().adjuntoId(OTRO_ID)
				.publicId("p").tipoArchivo("imagen").build();
		when(adjuntoRepository.findById(OTRO_ID)).thenReturn(Optional.of(adjunto));
		assertThatThrownBy(() -> service.eliminar(OTRO_ID))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void adminGlobalBorraAdjuntoSinPadre() {
		autenticarComo("a@test.com", "admin1", "admin");
		Adjunto adjunto = Adjunto.builder().adjuntoId(OTRO_ID)
				.publicId("p").tipoArchivo("imagen").build();
		when(adjuntoRepository.findById(OTRO_ID)).thenReturn(Optional.of(adjunto));
		assertThat(service.eliminar(OTRO_ID)).containsEntry("eliminado", true);
	}

	@Test
	void adjuntoEnOrdenTerminadaDevuelve409() {
		autenticarComo("u@test.com", "u1");
		when(ordenRepository.findById(ID)).thenReturn(Optional.of(Orden.builder()
				.id(ID).usuarioId("u1").estado("TERMINADA").build()));
		MockMultipartFile file = archivo("image/jpeg", 10);

		assertThatThrownBy(() -> service.subir(file, "ORDEN_EVIDENCIA", null, null, ID, null))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.CONFLICT));
	}

	@Test
	void tecnicoAsignadoNoBorraEvidenciaDeLaOrden() {		autenticarComo("t@test.com", "u1", "tecnico");
		Adjunto adjunto = Adjunto.builder().adjuntoId(OTRO_ID).ordenId(ID)
				.publicId("p").tipoArchivo("imagen").build();
		when(adjuntoRepository.findById(OTRO_ID)).thenReturn(Optional.of(adjunto));
		when(ordenRepository.findById(ID)).thenReturn(Optional.of(ordenDe("u2", "u1")));
		assertThatThrownBy(() -> service.eliminar(OTRO_ID))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void duenioDeLaOrdenSiBorraEvidencia() {
		autenticarComo("c@test.com", "u2");
		Adjunto adjunto = Adjunto.builder().adjuntoId(OTRO_ID).ordenId(ID)
				.publicId("p").tipoArchivo("imagen").build();
		when(adjuntoRepository.findById(OTRO_ID)).thenReturn(Optional.of(adjunto));
		when(ordenRepository.findById(ID)).thenReturn(Optional.of(ordenDe("u2", "u1")));
		assertThat(service.eliminar(OTRO_ID)).containsEntry("eliminado", true);
	}

	@Test
	void adminScopedNoBorraFotoDeVehiculoAjeno() {
		SecurityContextHolder.getContext().setAuthentication(
				new UsernamePasswordAuthenticationToken("suc@test.com", null, List.of()));
		when(usuarioRepository.findByEmail("suc@test.com")).thenReturn(Optional.of(Usuario.builder()
				.id("admin-2").email("suc@test.com").rol("admin").tallerId("t-1").build()));
		Adjunto adjunto = Adjunto.builder().adjuntoId(OTRO_ID).vehiculoId(ID)
				.publicId("p").tipoArchivo("imagen").build();
		when(adjuntoRepository.findById(OTRO_ID)).thenReturn(Optional.of(adjunto));
		when(vehiculoRepository.findById(ID)).thenReturn(Optional.of(vehiculoDe("u2")));

		assertThatThrownBy(() -> service.eliminar(OTRO_ID))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void adminBorraEvidenciaDeOrdenAjena() {
		autenticarComo("a@test.com", "admin1", "admin");
		Adjunto adjunto = Adjunto.builder().adjuntoId(OTRO_ID).ordenId(ID)
				.publicId("p").tipoArchivo("imagen").build();
		when(adjuntoRepository.findById(OTRO_ID)).thenReturn(Optional.of(adjunto));
		when(ordenRepository.findById(ID)).thenReturn(Optional.of(ordenDe("u2", "u1")));
		assertThat(service.eliminar(OTRO_ID)).containsEntry("eliminado", true);
	}
}
