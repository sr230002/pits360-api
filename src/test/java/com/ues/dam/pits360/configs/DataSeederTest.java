package com.ues.dam.pits360.configs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.ues.dam.pits360.entities.Cita;
import com.ues.dam.pits360.entities.HorarioTaller;
import com.ues.dam.pits360.entities.Orden;
import com.ues.dam.pits360.entities.Usuario;
import com.ues.dam.pits360.entities.Vehiculo;
import com.ues.dam.pits360.repositories.CitaRepository;
import com.ues.dam.pits360.repositories.HorarioTallerRepository;
import com.ues.dam.pits360.repositories.OrdenRepository;
import com.ues.dam.pits360.repositories.ServicioRepository;
import com.ues.dam.pits360.repositories.TallerRepository;
import com.ues.dam.pits360.repositories.UsuarioRepository;
import com.ues.dam.pits360.repositories.VehiculoRepository;

/**
 * Tests unitarios de DataSeeder con Mockito puro (sin contexto Spring):
 * idempotencia del seed, sin reescritura de usuarios, taller del tecnico y
 * horarios base.
 */
@ExtendWith(MockitoExtension.class)
class DataSeederTest {

	private static final String EMAIL_TECNICO = "tecnico@pits360.com";
	private static final String TALLER_1 = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa1";
	private static final String TALLER_2 = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa2";
	private static final String U_CLIENTE = "11111111-1111-1111-1111-111111111111";
	private static final String SERV_1 = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbb01";

	@Mock
	private UsuarioRepository usuarioRepository;
	@Mock
	private TallerRepository tallerRepository;
	@Mock
	private ServicioRepository servicioRepository;
	@Mock
	private VehiculoRepository vehiculoRepository;
	@Mock
	private OrdenRepository ordenRepository;
	@Mock
	private CitaRepository citaRepository;
	@Mock
	private HorarioTallerRepository horarioTallerRepository;
	@Mock
	private PasswordEncoder passwordEncoder;

	@InjectMocks
	private DataSeeder seeder;

	@Captor
	private ArgumentCaptor<List<HorarioTaller>> horariosCaptor;
	@Captor
	private ArgumentCaptor<List<Vehiculo>> vehiculosCaptor;
	@Captor
	private ArgumentCaptor<List<Orden>> ordenesCaptor;
	@Captor
	private ArgumentCaptor<List<Cita>> citasCaptor;

	@Test
	void creaDatosDemoConDuenioClienteYServicio() {
		when(usuarioRepository.count()).thenReturn(0L);
		when(passwordEncoder.encode(anyString())).thenReturn("hash");

		seeder.run(null);

		verify(vehiculoRepository).saveAll(vehiculosCaptor.capture());
		assertThat(vehiculosCaptor.getValue()).hasSize(2)
				.allMatch(v -> U_CLIENTE.equals(v.getUsuarioId()));

		verify(ordenRepository).saveAll(ordenesCaptor.capture());
		assertThat(ordenesCaptor.getValue()).hasSize(2)
				.allMatch(o -> U_CLIENTE.equals(o.getUsuarioId()) && SERV_1.equals(o.getServicioId()));

		verify(citaRepository).saveAll(citasCaptor.capture());
		assertThat(citasCaptor.getValue()).hasSize(2)
				.allMatch(c -> U_CLIENTE.equals(c.getUsuarioId()) && SERV_1.equals(c.getServicioId()));
	}

	@Test
	void noReescribeElPasswordDeUsuariosExistentes() {
		when(usuarioRepository.count()).thenReturn(3L);

		seeder.run(null);

		verify(usuarioRepository, never()).save(any(Usuario.class));
		verify(passwordEncoder, never()).encode(anyString());
	}

	@Test
	void asignaTallerAlTecnico() {
		var tecnico = usuario(EMAIL_TECNICO, "vigente");
		when(usuarioRepository.count()).thenReturn(8L);
		when(usuarioRepository.findByEmail(EMAIL_TECNICO)).thenReturn(Optional.of(tecnico));

		seeder.run(null);

		assertThat(tecnico.getTallerId()).isEqualTo(TALLER_1);
		verify(usuarioRepository).save(tecnico);
	}

	@Test
	void creaHorariosSiElTallerNoTiene() {
		when(usuarioRepository.count()).thenReturn(8L);
		when(tallerRepository.existsById(anyString())).thenReturn(true);

		seeder.run(null);

		verify(horarioTallerRepository, times(2)).saveAll(horariosCaptor.capture());
		var horarios = horariosCaptor.getAllValues().stream().flatMap(List::stream).toList();
		assertThat(horarios).hasSize(12);
		assertThat(horarios).allMatch(h -> Boolean.TRUE.equals(h.getActivo()));

		var taller1 = horarios.stream().filter(h -> TALLER_1.equals(h.getTallerId())).toList();
		assertThat(taller1).hasSize(6);

		var lunes = porDia(taller1, 1);
		assertThat(lunes.getHoraInicio()).isEqualTo(LocalTime.of(8, 0));
		assertThat(lunes.getHoraFin()).isEqualTo(LocalTime.of(17, 0));
		var sabado = porDia(taller1, 6);
		assertThat(sabado.getHoraInicio()).isEqualTo(LocalTime.of(8, 0));
		assertThat(sabado.getHoraFin()).isEqualTo(LocalTime.of(12, 0));
		assertThat(taller1).noneMatch(h -> h.getDiaSemana() == 7);
	}

	@Test
	void noSiembraHorariosSiElTallerNoExiste() {
		when(usuarioRepository.count()).thenReturn(8L);
		when(tallerRepository.existsById(anyString())).thenReturn(false);

		seeder.run(null);

		verify(horarioTallerRepository, never()).saveAll(anyList());
	}

	@Test
	void noDuplicaHorarios() {
		when(usuarioRepository.count()).thenReturn(8L);
		when(tallerRepository.existsById(anyString())).thenReturn(true);
		var existente = new HorarioTaller();
		when(horarioTallerRepository.findByTallerIdOrderByDiaSemanaAscHoraInicioAsc(anyString()))
				.thenReturn(List.of(existente));

		seeder.run(null);

		verify(horarioTallerRepository, never()).saveAll(anyList());
	}

	@Test
	void noCreaUsuariosSiYaExisten() {
		when(usuarioRepository.count()).thenReturn(8L);

		seeder.run(null);

		verify(usuarioRepository, never()).saveAll(anyList());
	}

	private static Usuario usuario(String email, String hash) {
		return Usuario.builder().email(email).passwordHash(hash).build();
	}

	private static HorarioTaller porDia(List<HorarioTaller> horarios, int dia) {
		return horarios.stream().filter(h -> h.getDiaSemana() == dia).findFirst().orElseThrow();
	}
}
