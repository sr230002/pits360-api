package com.ues.dam.pits360.implementations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.ues.dam.pits360.configs.RoleAuthorities;
import com.ues.dam.pits360.entities.Servicio;
import com.ues.dam.pits360.entities.Taller;
import com.ues.dam.pits360.repositories.ServicioRepository;
import com.ues.dam.pits360.repositories.TallerRepository;
import com.ues.dam.pits360.utilities.CloudinaryService;

/**
 * Edición de taller y servicio: los campos que manda la app se aplican, y los
 * que llegan nulos no borran lo guardado.
 */
@ExtendWith(MockitoExtension.class)
class CatalogoUpdateTest {

	private static final String ID = "123e4567-e89b-12d3-a456-426614174000";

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

	@AfterEach
	void limpiarContexto() {
		SecurityContextHolder.clearContext();
	}

	private Taller tallerExistente() {
		return Taller.builder().id(ID).nombre("Viejo").direccion("Dir vieja").telefono("1111-1111")
				.rating(4.0).descripcion("Desc vieja").latitud(13.0).longitud(-89.0)
				.activo(true).build();
	}

	private Servicio servicioExistente() {
		return Servicio.builder().id(ID).nombre("Viejo").descripcion("Desc vieja").precio(10.0)
				.duracion(60).tallerId("t-1").activo(true).build();
	}

	@Test
	void tallerUpdateAplicaDescripcionUbicacionYActivo() {
		when(tallerRepository.findById(ID)).thenReturn(Optional.of(tallerExistente()));
		when(tallerRepository.save(any(Taller.class))).thenAnswer(inv -> inv.getArgument(0));

		Taller body = Taller.builder().nombre("Nuevo").direccion("Dir nueva").telefono("2222-2222")
				.rating(4.9).descripcion("Desc nueva").latitud(14.1).longitud(-89.2)
				.activo(false).build();

		Taller saved = talleresServices.update(ID, body);

		assertThat(saved.getNombre()).isEqualTo("Nuevo");
		assertThat(saved.getDescripcion()).isEqualTo("Desc nueva");
		assertThat(saved.getLatitud()).isEqualTo(14.1);
		assertThat(saved.getLongitud()).isEqualTo(-89.2);
		assertThat(saved.getActivo()).isFalse();
	}

	@Test
	void tallerUpdateSinActivoConservaElActual() {
		when(tallerRepository.findById(ID)).thenReturn(Optional.of(tallerExistente()));
		when(tallerRepository.save(any(Taller.class))).thenAnswer(inv -> inv.getArgument(0));

		Taller body = Taller.builder().nombre("Nuevo").direccion("Dir nueva").telefono("2222-2222")
				.rating(4.9).build();

		Taller saved = talleresServices.update(ID, body);

		assertThat(saved.getActivo()).isTrue();
		assertThat(saved.getDescripcion()).isNull();
	}

	@Test
	void servicioUpdateAplicaTallerYActivo() {
		when(servicioRepository.findById(ID)).thenReturn(Optional.of(servicioExistente()));
		when(servicioRepository.save(any(Servicio.class))).thenAnswer(inv -> inv.getArgument(0));

		Servicio body = Servicio.builder().nombre("Nuevo").descripcion("Desc nueva").precio(20.0)
				.duracion(90).tallerId("t-2").activo(false).build();

		Servicio saved = serviciosServices.update(ID, body);

		assertThat(saved.getNombre()).isEqualTo("Nuevo");
		assertThat(saved.getDuracion()).isEqualTo(90);
		assertThat(saved.getTallerId()).isEqualTo("t-2");
		assertThat(saved.getActivo()).isFalse();
	}

	@Test
	void servicioUpdateSinTallerNiActivoConservaLosActuales() {
		when(servicioRepository.findById(ID)).thenReturn(Optional.of(servicioExistente()));
		when(servicioRepository.save(any(Servicio.class))).thenAnswer(inv -> inv.getArgument(0));

		Servicio body = Servicio.builder().nombre("Nuevo").descripcion("Desc nueva").precio(20.0)
				.duracion(90).build();

		Servicio saved = serviciosServices.update(ID, body);

		assertThat(saved.getTallerId()).isEqualTo("t-1");
		assertThat(saved.getActivo()).isTrue();
	}

	@Test
	void tallerCreateGuardaCiudad() {
		SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
				"root@b.com", null, RoleAuthorities.desde("super_admin")));
		when(tallerRepository.save(any(Taller.class))).thenAnswer(inv -> inv.getArgument(0));

		Taller saved = talleresServices.create(Taller.builder().nombre("Nuevo").direccion("Dir")
				.telefono("2222-2222").rating(4.0).ciudad("San Salvador").build());

		assertThat(saved.getCiudad()).isEqualTo("San Salvador");
	}

	@Test
	void tallerUpdateAplicaCiudad() {
		when(tallerRepository.findById(ID)).thenReturn(Optional.of(tallerExistente()));
		when(tallerRepository.save(any(Taller.class))).thenAnswer(inv -> inv.getArgument(0));

		Taller body = Taller.builder().nombre("Nuevo").direccion("Dir nueva").telefono("2222-2222")
				.rating(4.9).ciudad("Santa Ana").build();

		assertThat(talleresServices.update(ID, body).getCiudad()).isEqualTo("Santa Ana");
	}

	@Test
	void servicioCreateGuardaCategoria() {
		when(servicioRepository.save(any(Servicio.class))).thenAnswer(inv -> inv.getArgument(0));

		Servicio saved = serviciosServices.create(Servicio.builder().nombre("Nuevo").descripcion("Desc")
				.precio(20.0).duracion(60).categoria("Frenos").build());

		assertThat(saved.getCategoria()).isEqualTo("Frenos");
	}

	@Test
	void servicioUpdateAplicaCategoria() {
		when(servicioRepository.findById(ID)).thenReturn(Optional.of(servicioExistente()));
		when(servicioRepository.save(any(Servicio.class))).thenAnswer(inv -> inv.getArgument(0));

		Servicio body = Servicio.builder().nombre("Nuevo").descripcion("Desc nueva").precio(20.0)
				.duracion(90).categoria("Motor").build();

		assertThat(serviciosServices.update(ID, body).getCategoria()).isEqualTo("Motor");
	}
}
