# Estado de la entrega IH063

La aplicación cubre el núcleo solicitado por la tarea. El informe académico de seis páginas y las capturas están disponibles, incluidas las pruebas de 100 y 300 registros. Queda la revisión del estudiante, la preparación de su explicación oral y subir los entregables al medio indicado por el profesor.

| Requisito del profesor | Implementación / evidencia | Estado |
| --- | --- | --- |
| ID, timestamp, datos, hash anterior y hash propio | `Block`, codificación canónica y PostgreSQL | Implementado |
| Agregar al final | `POST /api/blocks`, transacción y bloqueo de cadena | Implementado y probado |
| Mostrar registros ordenados y hashes | API paginada, grafo e inspector JSON | Implementado |
| Recalcular hashes y verificar enlaces | `ChainValidationService`, reporte por bloque | Implementado y probado |
| Reportar alteración y su posición | Copia aislada, reporte de causa y dependencias | Implementado y probado |
| Persistir al cerrar y volver a abrir | PostgreSQL/Flyway y volumen conservado | Implementado; evidencia de reinicios en `verification.md` |
| Instrucciones de ejecución | README, Compose y scripts | Disponible |
| Código fuente organizado | Backend MVC; frontend por funcionalidades | Disponible |
| Informe técnico PDF de 4–6 páginas | `output/report/ChainGuard_articulo_IH063_Diego_Silva.pdf`, con versión Word editable | Preparado; revisión del estudiante pendiente |
| Capturas: agregar, mostrar, verificar y detectar alteración | Capturas originales del usuario en `docs/evidence/report/`; seis figuras seleccionadas en el artículo | Disponibles |
| Limitaciones y mejoras | Secciones de discusión y conclusiones del artículo | Incluidas |
| Explicación oral y autoría | El estudiante debe poder explicar código y decisiones | Preparación pendiente |

Las firmas Ed25519, observación por etapas y OpenTelemetry/Jaeger/Prometheus son mejoras adicionales. No son requisitos mínimos del enunciado ni sustituyen sus entregables. La aplicación sigue siendo una base de datos centralizada encadenada por hashes, sin minería, P2P ni consenso distribuido.

## Revisión final del 30 de noviembre de 2026

- Los reportes Java registran 19 pruebas unitarias y 20 de integración aprobadas; las siete del frontend también pasaron. Las pruebas de integración usan PostgreSQL temporal.
- Prueba inicial de 100 registros: 101 bloques con el génesis, 101 hashes y 101 firmas correctos. Tras corregir el límite del inspector, la revisión por etapas capturó 2144 eventos sin omisiones y completó el commit.
- Prueba posterior de 300 registros: tres lotes de 100, 301 bloques consecutivos, 301 hashes y 301 firmas correctos, cero comprobaciones fallidas y HTTP 200.
- La advertencia de ruta crítica en Jaeger se documenta como limitación de su análisis visual con 3617 spans. Las comprobaciones criptográficas persistidas finalizaron correctamente; esa limitación adicional no impide demostrar los requisitos centrales.
- El punto de 357 MiB de Prometheus se describe como memoria JVM durante el intervalo, sin atribuir su causa a los bloques ni presentarlo como un benchmark.
- El informe conserva la portada solicitada y seis páginas. Las capturas originales y los resultados verificables están en `docs/evidence/report/`.

## Cierre recomendado

1. Revisar el artículo y comprobar que el estudiante puede explicar el encadenamiento, la firma y la detección del bloque 4.
2. Ensayar una demostración breve con creación, verificación y alteración de una copia.
3. Entregar el código con el README y el informe PDF según las indicaciones del profesor.

Los resultados ejecutados están en `verification.md`; el procedimiento de telemetría está en `telemetry.md`. La portada conserva la fecha solicitada del 29 de noviembre de 2026; el cuerpo identifica correctamente el 30 de noviembre como fecha de las pruebas manuales.
