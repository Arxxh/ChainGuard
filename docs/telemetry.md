# Telemetría real de ChainGuard

La aplicación envía observaciones de su proceso Java a herramientas independientes del frontend. OpenTelemetry instrumenta HTTP y JDBC automáticamente; `TraceContext` añade spans alrededor de las operaciones criptográficas que realmente ejecuta el backend.

| Componente | Versión | Función |
| --- | --- | --- |
| OpenTelemetry Java agent | 2.34.0 | Instrumenta la JVM al arrancar |
| OpenTelemetry API | 1.49.0, gestionada por Spring Boot 3.5 | Declara spans propios para las operaciones criptográficas |
| Jaeger | 2.23.0 | Guarda y visualiza trazas y sus operaciones |
| Prometheus | 3.16.0 | Recibe métricas OTLP y permite consultar y graficar CPU, memoria y solicitudes |

## Ejecución

```bash
docker compose up --build -d --wait
```

- Inspector: http://localhost:13000
- Jaeger: http://localhost:16686
- Prometheus: http://localhost:19090

Los puertos se pueden cambiar mediante `FRONTEND_PORT`, `JAEGER_PORT` y `PROMETHEUS_PORT` en `.env`. Los receptores de telemetría permanecen dentro de la red Compose. Los visores solo se publican en loopback, para este laboratorio local.

Jaeger guarda trazas en `jaeger-data`, con retención de siete días. Prometheus usa `prometheus-data` y retención de siete días. `docker compose down` conserva esos volúmenes y el historial PostgreSQL. No uses `down --volumes` para reiniciar el laboratorio si quieres conservar la evidencia.

## Qué ver en Jaeger

Selecciona el servicio **chainguard-backend**, ejecuta una verificación o una creación desde la aplicación y busca sus trazas. Una solicitud produce un árbol de operaciones HTTP, JDBC y criptográficas con tiempos medidos. La respuesta de Spring devuelve `X-Trace-Id`; el proxy Next.js conserva esa cabecera. La captura del depurador incluye el mismo `traceId` de la solicitud original.

El inspector ofrece **Ver esta traza en Jaeger** al terminar una ejecución. Hay un pequeño retraso de exportación; recarga Jaeger si una traza todavía no aparece. Las trazas completas se reciben al finalizar sus spans, no al comenzar una pausa manual.

Los spans propios se llaman, por ejemplo, `crypto.calculate_hash`, `crypto.sign_hash` y `crypto.verify_signature`. Incluyen algoritmo, tipo de comprobación, posición del bloque, identificador de operación y resultado. También aparecen comparaciones de hashes y enlaces: el número de spans SHA-256 no equivale al número de llamadas al algoritmo de hash.

Para relacionar fuentes de evidencia:

1. En Network del navegador, identifica la solicitud real y su `X-Trace-Id`.
2. Abre esa traza en Jaeger, donde debe aparecer `chainguard-backend`.
3. Revisa sus spans JDBC y criptográficos.
4. Busca `chainguard.operation.id` para relacionarlo con `/api/operations/{id}/trace` y el reporte de verificación.

Una alteración de datos puede fallar en el hash y conservar una firma válida sobre el hash almacenado. Eso no es una contradicción: la autenticidad del contenido exige que el hash recalculado coincida y que su firma sea válida. La simulación mantiene el historial persistido intacto.

## Gráficas de uso en Prometheus

Abre **Métricas · Prometheus** en el inspector. El enlace prepara la consulta de memoria. En Prometheus puedes introducir otras expresiones y elegir la vista de gráfica.

Las expresiones filtran el proceso principal, PID 1 dentro del contenedor. El agente se adjunta en el entrypoint de esa JVM; el programa auxiliar del health check se ejecuta sin agente.

Memoria JVM usada, heap más non-heap, en MiB:

```promql
sum(jvm_memory_used_bytes{service_name="chainguard-backend",process_pid="1"}) / 1024 / 1024
```

Utilización reciente de CPU del proceso Java, en porcentaje:

```promql
100 * jvm_cpu_recent_utilization_ratio{service_name="chainguard-backend",process_pid="1"}
```

Solicitudes por segundo:

```promql
sum(rate(http_server_request_duration_seconds_count{service_name="chainguard-backend",process_pid="1"}[2m]))
```

Duración media observada de las verificaciones de cadena, en milisegundos:

```promql
1000 * sum(rate(http_server_request_duration_seconds_sum{service_name="chainguard-backend",process_pid="1",http_route="/api/chain/verify"}[2m]))
/ sum(rate(http_server_request_duration_seconds_count{service_name="chainguard-backend",process_pid="1",http_route="/api/chain/verify"}[2m]))
```

Las métricas se exportan cada diez segundos. `rate` necesita al menos dos muestras y tráfico reciente; una serie vacía o un resultado NaN con poco tráfico no demuestra que el servidor haya fallado. El porcentaje CPU usa la definición de la métrica JVM y no representa el uso total del Mac ni de PostgreSQL.

## Verificación reproducible y evidencia

```bash
python3 scripts/test-telemetry.py
```

El script, que usa solo la biblioteca estándar de Python:

- Lee la cadena real, la valida tres veces sin pausas y ejecuta una alteración aislada.
- Comprueba que los spans HTTP, PostgreSQL y SHA-256/Ed25519 llegaron a Jaeger.
- Exige que la alteración genere una comprobación criptográfica fallida.
- Comprueba métricas reales de memoria, CPU y solicitudes en Prometheus.
- Revisa que el token y los datos de prueba no estén en las trazas exportadas.
- Conserva todos los bloques y guarda evidencia JSON en `docs/evidence/telemetry/`.

No crea bloques, pero las verificaciones y la simulación guardan sus trazas criptográficas normales en PostgreSQL. Para otro puerto utiliza `--backend`, `--jaeger` y `--prometheus`. Para un token externo utiliza `CHAINGUARD_TOKEN_FILE`. La prueba solo admite destinos locales.

Los archivos exportados son `summary.json`, `metrics.json`, `valid-chain-trace.json` y `tampering-trace.json`. Registra la fecha de ejecución al citarlos. Las trazas de ejemplo del visor pueden caducar con la retención; el JSON permite conservar el respaldo local.

## Uso en el informe académico

Incluye una captura de Jaeger con la petición y los spans JDBC/criptográficos, una gráfica de memoria o CPU con su intervalo y una traza de la comprobación fallida. Acompáñalas con el `traceId`, la fecha, el escenario, el número de bloques, la consulta PromQL y el resultado esperado/observado.

La telemetría es evidencia técnica de una ejecución instrumentada. No sustituye la explicación del algoritmo, la verificación de integridad, las pruebas automatizadas ni la capacidad de explicar el código. Un administrador puede modificar la instrumentación; las gráficas no son una prueba absoluta de autoría o de inmutabilidad.

Para evaluar tiempos, utiliza solicitudes sin `X-Debug-Mode: step`. Las pausas humanas están dentro del tiempo HTTP registrado por el agente. Las operaciones criptográficas agrupan mediciones reales, pero la instrumentación, JIT, cachés y carga de la máquina afectan sus tiempos. Las medias y percentiles exportados son observaciones locales, no un benchmark controlado ni una garantía de rendimiento.

La revisión visual automatizada de los visores queda pendiente si no existe conexión al navegador. Una comprobación HTTP de 200 y una API con datos no equivalen a verificar todas las interacciones de la UI.

Referencias: [OpenTelemetry Java agent](https://opentelemetry.io/docs/zero-code/java/agent/), [Jaeger 2.23](https://www.jaegertracing.io/docs/2.23/), [receptor OTLP de Prometheus](https://prometheus.io/docs/guides/opentelemetry/).
