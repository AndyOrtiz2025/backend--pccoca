# PC Coca — Backend

API del sistema de PC Coca (cibercafé, librería, tecnología, trámites y servicios técnicos en San Pedro Necta, Huehuetenango).

El frontend (Next.js) vive en [`frontend_pccoca`](https://github.com/AndyOrtiz2025/frontend_pccoca) y habla con este backend como BFF: el navegador nunca llama a esta API directamente.

## Tecnologías

- Java 21 + Spring Boot 4 (Maven)
- PostgreSQL 16 + Liquibase
- JUnit 5 + Testcontainers

## Ramas

- `main`: solo con el proyecto terminado.
- `development`: integración. Cada cambio entra por PR desde una rama `feature/...`.

## Cómo arrancarlo en tu computadora

Necesitas JDK 21 y Docker Desktop abierto.

```bash
# 1. Base de datos (PostgreSQL 16 en el puerto 5434) y Mailpit (correos de prueba)
docker compose up -d

# 2. Backend con el perfil de desarrollo (http://localhost:8080)
./mvnw spring-boot:run        # en Windows: .\mvnw spring-boot:run
```

- Salud del servicio: http://localhost:8080/actuator/health
- Documentación de la API (solo en desarrollo): http://localhost:8080/swagger-ui.html
- Correos de prueba (recuperar contraseña): http://localhost:8026

En desarrollo se cargan los usuarios de prueba del front (`carlos`, `ana`, `paola`, `oscar` y `luis`
desactivado), todos con la contraseña `pccoca2026`. En producción no existen.

## Pruebas

```bash
./mvnw verify
```

Las pruebas levantan su propio PostgreSQL 16 con Testcontainers (necesitan Docker abierto).
El reporte de cobertura queda en `target/site/jacoco/index.html`.

## Perfiles

| Perfil | Para qué |
|---|---|
| `dev` | Tu computadora. Usa la base del `docker-compose.yml` y enciende Swagger |
| `test` | Pruebas automáticas (Testcontainers) |
| `prod` | El VPS. Todo sale de variables de entorno; sin ellas no arranca |

Las variables de entorno están explicadas en [`.env.example`](.env.example).
