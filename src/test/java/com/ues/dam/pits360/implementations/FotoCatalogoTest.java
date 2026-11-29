package com.ues.dam.pits360.implementations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import com.ues.dam.pits360.entities.Servicio;
import com.ues.dam.pits360.entities.Taller;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.ServicioRepository;
import com.ues.dam.pits360.repositories.TallerRepository;
import com.ues.dam.pits360.utilities.CloudinaryService;

/**
 * Subida de la foto de taller/servicio: validaciones de archivo, carpeta de
 * Cloudinary y persistencia de {@code fotoUrl}.
 */
@ExtendWith(MockitoExtension.class)
class FotoCatalogoTest {

	private static final String ID = "123e4567-e89b-12d3-a456-426614174000";
	private static final String URL_FOTO = "https://res.cloudinary.com/demo/image/upload/f_auto,q_auto,w_1200,c_limit/foto.jpg";

	@Mock
	private TallerRepository tallerRepository;
	@Mock
	private ServicioRepository servicioRepository;
	@Mock
	private CloudinaryService cloudinaryService;

	@InjectMocks
	private TalleresServicesImpl talleresServices;
	@InjectMocks
	private ServiciosServicesImpl serviciosServices;

	private MockMultipartFile archivo(String contentType, int size) {
		return new MockMultipartFile("file", "foto.jpg", contentType, new byte[size]);
	}

	@Test
	void tallerConImagenValidaGuardaFotoUrl() {
		Taller taller = Taller.builder().id(ID).nombre("Taller").build();
		MockMultipartFile file = archivo("image/jpeg", 1024);
		when(tallerRepository.findById(ID)).thenReturn(Optional.of(taller));
		when(cloudinaryService.upload(any(MultipartFile.class), eq("pits360/talleres")))
				.thenReturn(Map.of("secure_url", URL_FOTO));
		when(tallerRepository.save(any(Taller.class))).thenAnswer(inv -> inv.getArgument(0));

		Taller resultado = talleresServices.subirFoto(ID, file);

		assertThat(resultado.getFotoUrl()).isEqualTo(URL_FOTO);
		assertThat(resultado.getFotoUrl()).contains("f_auto,q_auto,w_1200");
		assertThat(resultado.getFotoUrl()).startsWith("https://res.cloudinary.com/");
		verify(tallerRepository).save(taller);
		verify(cloudinaryService).upload(file, "pits360/talleres");
	}

	@Test
	void archivoMayorDeCincoMbDevuelve400() {
		MockMultipartFile file = archivo("image/jpeg", 5 * 1024 * 1024 + 1);

		assertThatThrownBy(() -> talleresServices.subirFoto(ID, file))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
		verify(cloudinaryService, never()).upload(any(), any());
	}

	@Test
	void contentTypePdfDevuelve400() {
		MockMultipartFile file = archivo("application/pdf", 1024);

		assertThatThrownBy(() -> talleresServices.subirFoto(ID, file))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
		verify(cloudinaryService, never()).upload(any(), any());
	}

	@Test
	void tallerInexistenteDevuelve404() {
		MockMultipartFile file = archivo("image/png", 1024);
		when(tallerRepository.findById(ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> talleresServices.subirFoto(ID, file))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
		verify(tallerRepository, never()).save(any());
	}

	@Test
	void servicioConImagenValidaGuardaFotoUrl() {
		Servicio servicio = Servicio.builder().id(ID).nombre("Cambio de aceite").build();
		MockMultipartFile file = archivo("image/webp", 1024);
		when(servicioRepository.findById(ID)).thenReturn(Optional.of(servicio));
		when(cloudinaryService.upload(any(MultipartFile.class), eq("pits360/servicios")))
				.thenReturn(Map.of("secure_url", URL_FOTO));
		when(servicioRepository.save(any(Servicio.class))).thenAnswer(inv -> inv.getArgument(0));

		Servicio resultado = serviciosServices.subirFoto(ID, file);

		assertThat(resultado.getFotoUrl()).isEqualTo(URL_FOTO);
		assertThat(resultado.getFotoUrl()).contains("f_auto,q_auto,w_1200");
		assertThat(resultado.getFotoUrl()).startsWith("https://res.cloudinary.com/");
		verify(servicioRepository).save(servicio);
	}

	@Test
	void servicioInexistenteDevuelve404() {
		MockMultipartFile file = archivo("image/jpeg", 1024);
		when(servicioRepository.findById(ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> serviciosServices.subirFoto(ID, file))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
		verify(servicioRepository, never()).save(any());
	}

	@Test
	void tallerAceptaHeic() {
		Taller taller = Taller.builder().id(ID).nombre("Taller").build();
		MockMultipartFile file = archivo("image/heic", 1024);
		when(tallerRepository.findById(ID)).thenReturn(Optional.of(taller));
		when(cloudinaryService.upload(any(MultipartFile.class), eq("pits360/talleres")))
				.thenReturn(Map.of("secure_url", URL_FOTO));
		when(tallerRepository.save(any(Taller.class))).thenAnswer(inv -> inv.getArgument(0));

		assertThat(talleresServices.subirFoto(ID, file).getFotoUrl()).isEqualTo(URL_FOTO);
	}

	@Test
	void servicioAceptaHeic() {
		Servicio servicio = Servicio.builder().id(ID).nombre("Cambio de aceite").build();
		MockMultipartFile file = archivo("image/heic", 1024);
		when(servicioRepository.findById(ID)).thenReturn(Optional.of(servicio));
		when(cloudinaryService.upload(any(MultipartFile.class), eq("pits360/servicios")))
				.thenReturn(Map.of("secure_url", URL_FOTO));
		when(servicioRepository.save(any(Servicio.class))).thenAnswer(inv -> inv.getArgument(0));

		assertThat(serviciosServices.subirFoto(ID, file).getFotoUrl()).isEqualTo(URL_FOTO);
	}

	@Test
	void servicioContentTypeGifDevuelve400() {
		MockMultipartFile file = archivo("image/gif", 1024);

		assertThatThrownBy(() -> serviciosServices.subirFoto(ID, file))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
		verify(cloudinaryService, never()).upload(any(), any());
	}
}
