package com.ues.dam.pits360.utilities;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * Inyección de la transformación de entrega en la URL de Cloudinary, con y sin
 * versión: es la URL que acaba en {@code fotoUrl}.
 */
class CloudinaryUrlTest {

	private static final String TRANSFORMACION = "f_auto,q_auto,w_1200,c_limit";

	@Test
	void urlSinVersionRecibeLaTransformacion() {
		String url = "https://res.cloudinary.com/djqtf9mwo/image/upload/pits360/talleres/foto.png";

		assertThat(CloudinaryService.conTransformacion(url))
				.isEqualTo("https://res.cloudinary.com/djqtf9mwo/image/upload/"
						+ TRANSFORMACION + "/pits360/talleres/foto.png");
	}

	@Test
	void urlConVersionRecibeLaTransformacionAntesDeLaVersion() {
		String url = "https://res.cloudinary.com/djqtf9mwo/image/upload/v1793643035/pits360/talleres/foto.png";

		assertThat(CloudinaryService.conTransformacion(url))
				.isEqualTo("https://res.cloudinary.com/djqtf9mwo/image/upload/"
						+ TRANSFORMACION + "/v1793643035/pits360/talleres/foto.png");
	}

	@Test
	void urlQueYaLaLlevaNoSeToca() {
		String url = "https://res.cloudinary.com/demo/image/upload/" + TRANSFORMACION + "/foto.jpg";

		assertThat(CloudinaryService.conTransformacion(url)).isEqualTo(url);
	}

	@Test
	void urlAjenaSeDevuelveIntacta() {
		assertThat(CloudinaryService.conTransformacion("https://x.test/foto.png"))
				.isEqualTo("https://x.test/foto.png");
		assertThat(CloudinaryService.conTransformacion(null)).isNull();
	}
}
