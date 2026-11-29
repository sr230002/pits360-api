package com.ues.dam.pits360.implementations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.ues.dam.pits360.configs.RoleAuthorities;
import com.ues.dam.pits360.entities.Cita;
import com.ues.dam.pits360.entities.HorarioTaller;
import com.ues.dam.pits360.entities.Orden;
import com.ues.dam.pits360.entities.Servicio;
import com.ues.dam.pits360.entities.Taller;
import com.ues.dam.pits360.entities.Usuario;
import com.ues.dam.pits360.entities.Vehiculo;
import com.ues.dam.pits360.exceptions.ApiException;
import com.ues.dam.pits360.repositories.CitaRepository;
import com.ues.dam.pits360.repositories.HorarioTallerRepository;
import com.ues.dam.pits360.repositories.OrdenRepository;
import com.ues.dam.pits360.repositories.ServicioRepository;
import com.ues.dam.pits360.repositories.TallerRepository;
import com.ues.dam.pits360.repositories.UsuarioRepository;
import com.ues.dam.pits360.repositories.VehiculoRepository;

/**
 * Alta de cita validada: dueño y estado del servidor, vehículo propio, taller y
 * servicio activos, horario real y sin dobles reservas. Mockito puro, fechas
 * futuras fijas.
 */
@ExtendWith(MockitoExtension.class)
class CitasServicesImplTest {

	private static final String EMAIL = "ana@b.com";
	private static final String USUARIO_ID = "u-1";
	private static final String VEHICULO_ID = "v-1";
	private static final String TALLER_ID = "t-1";
	private static final String SERVICIO_ID = "s-1";
	private static final String SERVICIO_180_ID = "s-180";
	/** Martes. */
	private static final String FECHA = "2026-12-01";
	private static final String HORA = "10:00";
	/** Domingo: el taller no abre. */
	private static final String DOMINGO = "2026-12-06";

	@Mock
	private CitaRepository citaRepository;
	@Mock
	private OrdenRepository ordenRepository;
	@Mock
	private UsuarioRepository usuarioRepository;
	@Mock
	private VehiculoRepository vehiculoRepository;
	@Mock
	private TallerRepository tallerRepository;
	@Mock
	private ServicioRepository servicioRepository;
	@Mock
	private HorarioTallerRepository horarioTallerRepository;

	@InjectMocks
	private CitasServicesImpl service;

	@AfterEach
	void limpiarContexto() {
		SecurityContextHolder.clearContext();
	}

	/** Simula el usuario que deja el JwtFilter en el contexto. */
	private void autenticarComo(String email, String rol) {
		SecurityContextHolder.getContext().setAuthentication(
				new UsernamePasswordAuthenticationToken(email, null, RoleAuthorities.desde(rol)));
	}

	@Test
	void creaCitaConDuenioEstadoEIdDelServidor() {
		stubHastaHorario(servicio(SERVICIO_ID, TALLER_ID, 60, true));
		when(citaRepository.findByTallerIdAndFecha(TALLER_ID, FECHA)).thenReturn(List.of());
		when(citaRepository.saveAndFlush(any(Cita.class))).thenAnswer(inv -> inv.getArgument(0));

		Cita saved = service.crear(cuerpo(HORA, FECHA), EMAIL, "cliente");

		assertThat(saved.getId()).isNotEqualTo("id-del-body");
		assertThat(UUID.fromString(saved.getId())).isNotNull();
		assertThat(saved.getUsuarioId()).isEqualTo(USUARIO_ID);
		assertThat(saved.getEstado()).isEqualTo("PROGRAMADA");
		assertThat(saved.getServicioId()).isEqualTo(SERVICIO_ID);
		assertThat(saved.getVehiculoId()).isEqualTo(VEHICULO_ID);
		assertThat(saved.getTallerId()).isEqualTo(TALLER_ID);
		assertThat(saved.getFecha()).isEqualTo(FECHA);
		assertThat(saved.getHora()).isEqualTo(HORA);
		verify(citaRepository).saveAndFlush(saved);
	}

	@Test
	void vehiculoDeOtroUsuarioDevuelve403() {
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario()));
		when(vehiculoRepository.findById(VEHICULO_ID))
				.thenReturn(Optional.of(vehiculo("otro-u")));

		assertThatThrownBy(() -> service.crear(cuerpo(HORA, FECHA), EMAIL, "cliente"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertEstado(e, HttpStatus.FORBIDDEN));
		verify(citaRepository, never()).saveAndFlush(any(Cita.class));
	}

	@Test
	void vehiculoInexistenteDevuelve404() {
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario()));
		when(vehiculoRepository.findById(VEHICULO_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.crear(cuerpo(HORA, FECHA), EMAIL, "cliente"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertEstado(e, HttpStatus.NOT_FOUND));
		verify(citaRepository, never()).saveAndFlush(any(Cita.class));
	}

	@Test
	void tallerInactivoDevuelve400() {
		stubUsuarioVehiculo();
		when(tallerRepository.findById(TALLER_ID)).thenReturn(Optional.of(taller(false)));

		assertThatThrownBy(() -> service.crear(cuerpo(HORA, FECHA), EMAIL, "cliente"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertEstado(e, HttpStatus.BAD_REQUEST));
		verify(citaRepository, never()).saveAndFlush(any(Cita.class));
	}

	@Test
	void tallerInexistenteDevuelve404() {
		stubUsuarioVehiculo();
		when(tallerRepository.findById(TALLER_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.crear(cuerpo(HORA, FECHA), EMAIL, "cliente"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertEstado(e, HttpStatus.NOT_FOUND));
		verify(citaRepository, never()).saveAndFlush(any(Cita.class));
	}

	@Test
	void servicioDeOtroTallerDevuelve400() {
		stubUsuarioVehiculo();
		when(tallerRepository.findById(TALLER_ID)).thenReturn(Optional.of(taller(true)));
		when(servicioRepository.findById(SERVICIO_ID))
				.thenReturn(Optional.of(servicio(SERVICIO_ID, "otro-taller", 60, true)));

		assertThatThrownBy(() -> service.crear(cuerpo(HORA, FECHA), EMAIL, "cliente"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertEstado(e, HttpStatus.BAD_REQUEST));
		verify(citaRepository, never()).saveAndFlush(any(Cita.class));
	}

	@Test
	void fechaPasadaDevuelve400() {
		stubHastaServicio();

		assertThatThrownBy(() -> service.crear(cuerpo(HORA, "2020-01-01"), EMAIL, "cliente"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertEstado(e, HttpStatus.BAD_REQUEST));
		verify(citaRepository, never()).saveAndFlush(any(Cita.class));
	}

	@Test
	void horaQueNoEsMultiploDe30Devuelve400() {
		stubHastaServicio();

		assertThatThrownBy(() -> service.crear(cuerpo("09:15", FECHA), EMAIL, "cliente"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertEstado(e, HttpStatus.BAD_REQUEST));
		verify(citaRepository, never()).saveAndFlush(any(Cita.class));
	}

	@Test
	void domingoSinHorarioDevuelve400() {
		stubHastaServicio();
		when(horarioTallerRepository.findByTallerIdAndActivoTrueOrderByDiaSemanaAscHoraInicioAsc(TALLER_ID))
				.thenReturn(List.of(horario(2, "08:00", "17:00")));

		assertThatThrownBy(() -> service.crear(cuerpo(HORA, DOMINGO), EMAIL, "cliente"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertEstado(e, HttpStatus.BAD_REQUEST));
		verify(citaRepository, never()).saveAndFlush(any(Cita.class));
	}

	@Test
	void citaQueTerminaDespuesDelCierreDevuelve400() {
		stubHastaServicio();
		when(horarioTallerRepository.findByTallerIdAndActivoTrueOrderByDiaSemanaAscHoraInicioAsc(TALLER_ID))
				.thenReturn(List.of(horario(2, "08:00", "17:00")));

		assertThatThrownBy(() -> service.crear(cuerpo("17:00", FECHA), EMAIL, "cliente"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertEstado(e, HttpStatus.BAD_REQUEST));
		verify(citaRepository, never()).saveAndFlush(any(Cita.class));
	}

	@Test
	void solapeConCitaDe60Devuelve409() {
		stubHastaHorario(servicio(SERVICIO_ID, TALLER_ID, 60, true));
		when(citaRepository.findByTallerIdAndFecha(TALLER_ID, FECHA))
				.thenReturn(List.of(citaExistente("10:30", null)));

		assertThatThrownBy(() -> service.crear(cuerpo(HORA, FECHA), EMAIL, "cliente"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> {
					assertEstado(e, HttpStatus.CONFLICT);
					assertThat(e.getMessage()).isEqualTo("Ese horario ya está ocupado");
				});
		verify(citaRepository, never()).saveAndFlush(any(Cita.class));
	}

	@Test
	void citaDe180BloqueaTresHorasYDevuelve409() {
		stubHastaHorario(servicio(SERVICIO_ID, TALLER_ID, 60, true));
		when(citaRepository.findByTallerIdAndFecha(TALLER_ID, FECHA))
				.thenReturn(List.of(citaExistente("10:00", SERVICIO_180_ID)));
		when(servicioRepository.findAllById(anyIterable()))
				.thenReturn(List.of(servicio(SERVICIO_180_ID, TALLER_ID, 180, true)));

		assertThatThrownBy(() -> service.crear(cuerpo("11:00", FECHA), EMAIL, "cliente"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertEstado(e, HttpStatus.CONFLICT));
		verify(citaRepository, never()).saveAndFlush(any(Cita.class));
	}

	@Test
	void huecoPosteriorACitaDe180SePermite() {
		stubHastaHorario(servicio(SERVICIO_ID, TALLER_ID, 60, true));
		when(citaRepository.findByTallerIdAndFecha(TALLER_ID, FECHA))
				.thenReturn(List.of(citaExistente("10:00", SERVICIO_180_ID)));
		when(servicioRepository.findAllById(anyIterable()))
				.thenReturn(List.of(servicio(SERVICIO_180_ID, TALLER_ID, 180, true)));
		when(citaRepository.saveAndFlush(any(Cita.class))).thenAnswer(inv -> inv.getArgument(0));

		Cita saved = service.crear(cuerpo("13:00", FECHA), EMAIL, "cliente");

		assertThat(saved.getHora()).isEqualTo("13:00");
		assertThat(saved.getEstado()).isEqualTo("PROGRAMADA");
	}

	@Test
	void violacionDelIndiceUnicoDevuelve409() {
		stubHastaHorario(servicio(SERVICIO_ID, TALLER_ID, 60, true));
		when(citaRepository.findByTallerIdAndFecha(TALLER_ID, FECHA)).thenReturn(List.of());
		when(citaRepository.saveAndFlush(any(Cita.class)))
				.thenThrow(new DataIntegrityViolationException("ux_citas_slot_activo"));

		assertThatThrownBy(() -> service.crear(cuerpo(HORA, FECHA), EMAIL, "cliente"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> {
					assertEstado(e, HttpStatus.CONFLICT);
					assertThat(e.getMessage()).isEqualTo("Ese horario ya está ocupado");
				});
	}

	@Test
	void hoyConHoraYaPasadaDevuelve400() {
		stubHastaServicio();

		assertThatThrownBy(() -> service.crear(cuerpo("00:00", LocalDate.now().toString()), EMAIL,
				"cliente"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertEstado(e, HttpStatus.BAD_REQUEST));
		verify(citaRepository, never()).saveAndFlush(any(Cita.class));
	}

	@Test
	void updateNoCambiaElEstadoNiElServicio() {
		Cita existente = citaPersistida("CONFIRMADA");
		when(citaRepository.findById("c-1")).thenReturn(Optional.of(existente));
		when(citaRepository.save(any(Cita.class))).thenAnswer(inv -> inv.getArgument(0));

		Cita saved = service.update("c-1", cuerpo(HORA, FECHA));

		assertThat(saved.getEstado()).isEqualTo("CONFIRMADA");
		assertThat(saved.getServicioId()).isEqualTo(SERVICIO_ID);
		assertThat(saved.getFecha()).isEqualTo(FECHA);
		assertThat(saved.getHora()).isEqualTo(HORA);
	}

	@Test
	void updateConNuevaHoraSolapadaDevuelve409() {
		Cita existente = citaPersistida("PROGRAMADA");
		stubUpdateValidado(existente);
		when(citaRepository.findByTallerIdAndFecha(TALLER_ID, FECHA))
				.thenReturn(List.of(existente, citaExistente("11:00", null)));

		assertThatThrownBy(() -> service.update("c-1", cuerpo("11:00", FECHA)))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertEstado(e, HttpStatus.CONFLICT));
		verify(citaRepository, never()).save(any(Cita.class));
	}

	@Test
	void updateConHoraLibreGuardaElCambio() {
		Cita existente = citaPersistida("PROGRAMADA");
		stubUpdateValidado(existente);
		when(citaRepository.findByTallerIdAndFecha(TALLER_ID, FECHA)).thenReturn(List.of(existente));
		when(citaRepository.save(any(Cita.class))).thenAnswer(inv -> inv.getArgument(0));

		Cita saved = service.update("c-1", cuerpo("14:00", FECHA));

		assertThat(saved.getHora()).isEqualTo("14:00");
		assertThat(saved.getEstado()).isEqualTo("PROGRAMADA");
	}

	@Test
	void updateConFechaPasadaDevuelve400() {
		Cita existente = citaPersistida("PROGRAMADA");
		when(citaRepository.findById("c-1")).thenReturn(Optional.of(existente));

		assertThatThrownBy(() -> service.update("c-1", cuerpo("09:00", "2020-01-01")))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertEstado(e, HttpStatus.BAD_REQUEST));
		verify(citaRepository, never()).save(any(Cita.class));
	}

	@Test
	void adminConTallerSoloListaCitasDeSuTaller() {
		List<Cita> propias = List.of(citaPersistida("PROGRAMADA"));
		when(usuarioRepository.findByEmail(EMAIL))
				.thenReturn(Optional.of(Usuario.builder().id("a-1").email(EMAIL).rol("admin")
						.tallerId(TALLER_ID).build()));
		when(citaRepository.findByTallerId(TALLER_ID)).thenReturn(propias);

		assertThat(service.getAll(null, EMAIL, "admin")).containsExactlyElementsOf(propias);
		verify(citaRepository).findByTallerId(TALLER_ID);
		verify(citaRepository, never()).findAll();
	}

	@Test
	void adminSinTallerSigueViendoTodasLasCitas() {
		List<Cita> todas = List.of(citaPersistida("PROGRAMADA"));
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(
				Usuario.builder().id("a-1").email(EMAIL).rol("admin").build()));
		when(citaRepository.findAll()).thenReturn(todas);

		assertThat(service.getAll(null, EMAIL, "admin")).containsExactlyElementsOf(todas);
	}

	@Test
	void adminConTallerNoApruebaCitaDeOtroTaller() {
		autenticarComo(EMAIL, "admin");
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(
				Usuario.builder().id("a-1").email(EMAIL).rol("admin").tallerId(TALLER_ID).build()));
		when(citaRepository.findById("c-2")).thenReturn(Optional.of(Cita.builder().id("c-2")
				.tallerId("t-2").estado("PROGRAMADA").build()));

		assertThatThrownBy(() -> service.aprobar("c-2"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertEstado(e, HttpStatus.FORBIDDEN));
		verify(citaRepository, never()).save(any(Cita.class));
	}

	@Test
	void tecnicoSoloVeCitasDeSuTaller() {
		List<Cita> propias = List.of(citaPersistida("PROGRAMADA"));
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(Usuario.builder()
				.id("tec-1").email(EMAIL).rol("tecnico").tallerId(TALLER_ID).build()));
		when(citaRepository.findByTallerId(TALLER_ID)).thenReturn(propias);

		assertThat(service.getAll(null, EMAIL, "tecnico")).containsExactlyElementsOf(propias);
		verify(citaRepository).findByTallerId(TALLER_ID);
		verify(citaRepository, never()).findAll();
	}

	@Test
	void tecnicoNoLeeCitaDeOtroTaller() {
		autenticarComo(EMAIL, "tecnico");
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(Usuario.builder()
				.id("tec-1").email(EMAIL).rol("tecnico").tallerId(TALLER_ID).build()));
		when(citaRepository.findById("c-2")).thenReturn(Optional.of(Cita.builder().id("c-2")
				.tallerId("t-2").estado("PROGRAMADA").build()));

		assertThatThrownBy(() -> service.getById("c-2", EMAIL, "tecnico"))
				.isInstanceOf(ApiException.class)
				.satisfies(e -> assertEstado(e, HttpStatus.FORBIDDEN));
	}

	@Test
	void getByIdExponeEstadoOrdenAsignadaTrasConvertir() {
		Cita cita = citaPersistida("CONVERTIDA");
		when(usuarioRepository.findByEmail(EMAIL))
				.thenReturn(Optional.of(Usuario.builder().id("a-1").email(EMAIL).rol("admin").build()));
		when(citaRepository.findById("c-1")).thenReturn(Optional.of(cita));
		when(ordenRepository.findByCitaIdIn(any()))
				.thenReturn(List.of(Orden.builder().id("o-1").citaId("c-1").estado("ASIGNADA").build()));

		Cita resultado = service.getById("c-1", EMAIL, "admin");

		assertThat(resultado.getEstadoOrden()).isEqualTo("ASIGNADA");
		assertThat(resultado.getOrdenId()).isEqualTo("o-1");
	}

	@Test
	void getByIdExponeEstadoOrdenFinalizadaTrasCerrar() {
		Cita cita = citaPersistida("CONVERTIDA");
		when(usuarioRepository.findByEmail(EMAIL))
				.thenReturn(Optional.of(Usuario.builder().id("a-1").email(EMAIL).rol("admin").build()));
		when(citaRepository.findById("c-1")).thenReturn(Optional.of(cita));
		when(ordenRepository.findByCitaIdIn(any()))
				.thenReturn(List.of(Orden.builder().id("o-1").citaId("c-1").estado("FINALIZADA").build()));

		assertThat(service.getById("c-1", EMAIL, "admin").getEstadoOrden()).isEqualTo("FINALIZADA");
	}

	@Test
	void getByIdExponeLaFotoDelCliente() {
		Cita cita = citaPersistida("PROGRAMADA");
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(
				Optional.of(Usuario.builder().id("a-1").email(EMAIL).rol("admin").build()));
		when(citaRepository.findById("c-1")).thenReturn(Optional.of(cita));
		when(ordenRepository.findByCitaIdIn(any())).thenReturn(List.of());
		when(usuarioRepository.findAllById(any())).thenReturn(
				List.of(Usuario.builder().id(USUARIO_ID).fotoUrl("https://img/ana.jpg").build()));

		assertThat(service.getById("c-1", EMAIL, "admin").getClienteFotoUrl())
				.isEqualTo("https://img/ana.jpg");
		verify(usuarioRepository).findAllById(any());
	}

	@Test
	void getAllDejaClienteFotoUrlNuloSiElClienteNoTieneFoto() {
		Cita cita = citaPersistida("PROGRAMADA");
		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(
				Optional.of(Usuario.builder().id("a-1").email(EMAIL).rol("admin").build()));
		when(citaRepository.findAll()).thenReturn(List.of(cita));
		when(ordenRepository.findByCitaIdIn(any())).thenReturn(List.of());
		when(usuarioRepository.findAllById(any()))
				.thenReturn(List.of(Usuario.builder().id(USUARIO_ID).build()));

		assertThat(service.getAll(null, EMAIL, "admin").get(0).getClienteFotoUrl()).isNull();
	}

	private void stubUsuarioVehiculo() {		when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario()));
		when(vehiculoRepository.findById(VEHICULO_ID))
				.thenReturn(Optional.of(vehiculo(USUARIO_ID)));
	}

	/** Stubs hasta pasar la validación de servicio; no llega al horario. */
	private void stubHastaServicio() {
		stubUsuarioVehiculo();
		when(tallerRepository.findById(TALLER_ID)).thenReturn(Optional.of(taller(true)));
		when(servicioRepository.findById(SERVICIO_ID))
				.thenReturn(Optional.of(servicio(SERVICIO_ID, TALLER_ID, 60, true)));
	}

	/** Stubs hasta pasar la validación de horario; no llega a las citas del día. */
	private void stubHastaHorario(Servicio servicio) {
		stubUsuarioVehiculo();
		when(tallerRepository.findById(TALLER_ID)).thenReturn(Optional.of(taller(true)));
		when(servicioRepository.findById(SERVICIO_ID)).thenReturn(Optional.of(servicio));
		when(horarioTallerRepository.findByTallerIdAndActivoTrueOrderByDiaSemanaAscHoraInicioAsc(TALLER_ID))
				.thenReturn(List.of(horario(2, "08:00", "17:00")));
	}

	/** Taller activo, servicio de 60 y horario del día para revalidar un cambio de fecha/hora. */
	private void stubUpdateValidado(Cita existente) {
		when(citaRepository.findById(existente.getId())).thenReturn(Optional.of(existente));
		when(tallerRepository.findById(TALLER_ID)).thenReturn(Optional.of(taller(true)));
		when(servicioRepository.findById(SERVICIO_ID))
				.thenReturn(Optional.of(servicio(SERVICIO_ID, TALLER_ID, 60, true)));
		when(horarioTallerRepository.findByTallerIdAndActivoTrueOrderByDiaSemanaAscHoraInicioAsc(TALLER_ID))
				.thenReturn(List.of(horario(2, "08:00", "17:00")));
	}

	private static Cita citaPersistida(String estado) {
		return Cita.builder().id("c-1").tallerId(TALLER_ID).fecha(FECHA).hora(HORA)
				.servicioId(SERVICIO_ID).vehiculoId(VEHICULO_ID).usuarioId(USUARIO_ID)
				.estado(estado).build();
	}

	private static void assertEstado(Throwable e, HttpStatus estado) {
		assertThat(((ApiException) e).getStatus()).isEqualTo(estado);
	}

	private static Usuario usuario() {
		return Usuario.builder().id(USUARIO_ID).email(EMAIL).rol("cliente").build();
	}

	private static Vehiculo vehiculo(String duenioId) {
		return Vehiculo.builder().id(VEHICULO_ID).usuarioId(duenioId).build();
	}

	private static Taller taller(boolean activo) {
		return Taller.builder().id(TALLER_ID).activo(activo).build();
	}

	private static Servicio servicio(String id, String tallerId, int duracion, boolean activo) {
		return Servicio.builder().id(id).tallerId(tallerId).duracion(duracion).activo(activo).build();
	}

	private static HorarioTaller horario(int dia, String inicio, String fin) {
		return HorarioTaller.builder().id("h-" + dia).tallerId(TALLER_ID).diaSemana(dia)
				.horaInicio(LocalTime.parse(inicio)).horaFin(LocalTime.parse(fin)).activo(true).build();
	}

	private static Cita citaExistente(String hora, String servicioId) {
		return Cita.builder().id("c-existente").tallerId(TALLER_ID).fecha(FECHA).hora(hora)
				.servicioId(servicioId).estado("PROGRAMADA").build();
	}

	private static Cita cuerpo(String hora, String fecha) {
		return Cita.builder().id("id-del-body").usuarioId("otro-u").estado("CANCELADA")
				.vehiculoId(VEHICULO_ID).tallerId(TALLER_ID).servicioId(SERVICIO_ID)
				.fecha(fecha).hora(hora).build();
	}
}
