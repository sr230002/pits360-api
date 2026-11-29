# AGENTS.md — Pits360 API (DAM235)

API REST de Pits360. Spring Boot 4.1.1, Java 21, Maven Wrapper, PostgreSQL (Neon) con JPA/Hibernate, JWT y Cloudinary. Context-path `/api`, puerto 8080.

## Comandos

- **JDK 21 obligatorio.** El shell suele arrancar con JDK 17 y Maven falla (`class file version 65.0 ... up to 61.0`). Antes de Maven:
  ```powershell
  $env:JAVA_HOME = 'C:\Program Files\Java\jdk-21'
  ```
- Tests: `.\mvnw.cmd test` (unitarios con Mockito/AssertJ; no levantan Spring ni tocan Neon).
- Un solo test: `.\mvnw.cmd test -Dtest=DataSeederTest` o `-Dtest=AuthServicesImplTest#metodo`.
- Arrancar: `.\mvnw.cmd spring-boot:run`. Requiere `.env` en la raíz; sin él los placeholders `${SPRING_DATASOURCE_*}` no resuelven y el arranque falla.

## Configuración

- `.env` está en `.gitignore`. `application.yml` lo carga con `spring.config.import: optional:file:./.env[.properties]`.
- Claves que usa esta API: `SPRING_DATASOURCE_URL/USERNAME/PASSWORD`, `JWT_SECRET`, `CLOUDINARY_CLOUD_NAME/API_KEY/API_SECRET`.
- `.env` también contiene `FIREBASE_*` y `GOOGLE_MAPS_API_KEY`: los usa el repo Android, no esta API. No commitearlos.
- Neon: proyecto `bitter-scene-11232996`, branch `production`, base `pits360`.
- No hay Flyway ni migraciones. El esquema lo actualiza `ddl-auto: update`; los cambios manuales van por SQL idempotente (`ADD COLUMN IF NOT EXISTS`) y nunca destructivo.

## Arquitectura

- Flujo: `controllers` → `services` (interfaces) → `implementations` → `repositories` (Spring Data) → `entities`.
- Toda respuesta usa el envelope `ApiResponse {data, message, method}`. Los controladores lo construyen con `HandlerResponse`; `ResponseWrapperAdvice` solo envuelve cuerpos que ya no vienen envueltos y excluye `String`, `byte[]` y `Resource`.
- Errores: lanzar `ApiException(status, mensaje)`; `GlobalExceptionHandler` los convierte al mismo envelope. No agregar `try/catch` en controladores.
- Auth stateless con JWT. `JwtFilter` valida el Bearer y **relee el rol de la BD en cada petición** (el token no lleva rol). Roles `cliente|tecnico|admin` → `ROLE_*` vía `RoleAuthorities`; usar `@PreAuthorize`.
- Rutas públicas (relativas al context-path): `POST /auth/login`, `/auth/register`, `/auth/verify-token`, `/auth/logout`, `/auth/forgot-password`; `OPTIONS` todo. El resto exige token.
- IDs son `String` UUID generados en el servidor, no por la BD.
- `DataSeeder` corre al arrancar: solo siembra si `usuarios` está vacía y nunca reescribe usuarios existentes. Usuarios demo: `cliente@pits360.com`, `tecnico@pits360.com` y `admin@pits360.com`, contraseña `pits360`.

## Convenciones

- Identificadores, comentarios y mensajes en español.
- Java con tabs, Lombok (`@Data`, `@Builder`, `@RequiredArgsConstructor`) y grupos de validación `OnCreate`/`OnUpdate`.
- Spring Boot 4 usa Jackson 3: para databind importar `tools.jackson.databind.ObjectMapper`, no `com.fasterxml.jackson.databind`. Las anotaciones siguen en `com.fasterxml.jackson.annotation`.
- Tests en `src/test` con el mismo paquete/nombre que la clase bajo prueba, Mockito puro y sin contexto Spring.
- Hay mojibake preexistente en varios archivos; no reescribir encoding de forma masiva.

## Contexto

- Firestore fue eliminado; este repo es solo JPA/Neon. `p2.md` y `guin_video.md` son documentos del curso sobre la app Android, no especificaciones de la API.
- Cliente Android en el repo hermano `DAM235-PROYECTO` (Retrofit + Room).
- Indexado en codebase-memory como `DAM235-PROYECTO-API`; reindexar tras cambios grandes.
