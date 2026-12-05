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
