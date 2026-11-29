# Migración Firestore → Neon/Postgres (rama p3)

Fecha: 2026-11-02
Repos: `DAM235-PROYECTO-API` (backend) y `DAM235-PROYECTO` (Android)
Rama de trabajo: `p3` en ambos repos. Sin commit ni push (los hace el usuario).

## Objetivo

Dejar la API corriendo sobre JPA/PostgreSQL (Neon) como único stack de
persistencia, eliminando el paquete Firestore introducido en el parcial 2,
conservando los features nuevos de p2: perfil editable (`PUT /perfil`),
teléfono en registro, ciudad/foto, y coordenadas de talleres para el mapa.

## Estado encontrado

- API: dos stacks paralelos. JPA apagado con `@Profile("jpa")` en 9
  implementaciones + `DataSeeder` + `CustomUserDetailServices`, y
  `spring.autoconfigure.exclude` en `application.yml`. Firestore es el default.
- API: `PerfilController` y sus DTO/servicios viven en
  `com.ues.dam.integration.firebase`, por lo que desaparecen al borrar el paquete.
- API: `RegisterDTO.telefono` existe pero `AuthServicesImpl.register` (JPA) no lo guarda.
- Neon `pits360`: 8 tablas con datos (8 usuarios, 2 talleres, 8 vehículos,
  8 citas, 4 órdenes, 4 servicios, 4 adjuntos). Faltaban columnas nuevas de p2.
- Android: sin referencias a Firebase/Firestore. Retrofit + Room local.

## Cambios de base de datos aplicados (Neon MCP)

Proyecto `bitter-scene-11232996`, branch `br-dark-rice-b455t3ju`, DB `pits360`.

```sql
ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS telefono varchar(40);
ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS ciudad varchar(120);
ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS foto_url varchar(512);
ALTER TABLE talleres ADD COLUMN IF NOT EXISTS latitud double precision;
ALTER TABLE talleres ADD COLUMN IF NOT EXISTS longitud double precision;
```

Datos: coordenadas asignadas a los 2 talleres del seed (Santa Ana 13.9942,
-89.5597; Metapán 14.3320, -89.4430) porque el móvil usa `double` primitivo y
sin coordenadas el marcador del mapa cae en (0,0).

## Tareas

| ID | Tarea | Agente | Archivos | Deps | Estado |
|----|-------|--------|----------|------|--------|
| T1 | Migrar API a JPA/Neon, borrar Firestore, portar Perfil | backend-coder | API: config, impls, pom, Perfil*, tests Firestore | — | hecho (ses_e62c7552fffe76cmk4QW09fptB) |
| T2 | Verificar build y tests del APK | validator | Android: sin cambios de código | — | hecho (ses_e62c7552effed15ZBuzKvLtxPF) |
| T3 | Test del servicio de perfil JPA | test-writer | API: `src/test/.../PerfilServicesImplTest.java` | T1 | hecho (ses_e62c4ab6effe0ZCXlAInR2dJPm) |
| T4 | Build + tests de la API | validator | API: ejecución | T1, T3 | hecho (ses_e62c38d35ffebPnyOGzJ0U4Jz4) |
| T5 | Revisión final de ambos diffs | reviewer | API + Android | T1, T2, T4 | hecho (ses_e62bfdd26ffemI0hDIojYu3AfS) — APROBADO |

## Criterios de aceptación

1. `rg -i "firebase|firestore" src pom.xml` en la API no devuelve nada.
2. `.\mvnw.cmd test` en la API termina en BUILD SUCCESS.
3. La API arranca por defecto contra Neon (sin perfil `jpa`) y
   `POST /api/auth/login` con `cliente@pits360.com` / `pits360` responde 200.
4. `PUT /api/perfil` mantiene el contrato de p2: `data` con
   id/nombre/email/rol/telefono/ciudad/fotoUrl y `token` en la raíz.
5. `POST /api/auth/register` guarda el teléfono.
6. `GET /api/talleres` devuelve latitud y longitud no nulas.
7. Android: `.\gradlew.bat assembleDebug test` termina en BUILD SUCCESS.

## Riesgos

- `ddl-auto: update` sobre una base con datos: solo añade columnas; no borra.
- El JWT lleva el email como subject: si el perfil cambia el correo debe
  devolverse token nuevo, o el cliente queda con un token inválido.
- Encoding: varios archivos tienen mojibake previo (`A3`, `A�`). No se corrige
  en esta migración para no ampliar el diff.
