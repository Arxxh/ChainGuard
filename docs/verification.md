# Evidencia del MVP

## Preparación de GitHub y reproducción de la ejecución — 30 de noviembre de 2026

- Repositorio preparado con README orientado a la sección 5 de la consigna, matriz de requisitos, guía de demostración y referencia técnica. Incluye distintivos SVG locales del stack, diagramas de MVC y organización feature-first, además de capturas reales del inspector, Jaeger y Prometheus.
- Se comprobó el arranque desde un clon local limpio del commit `5b74342`, con secretos nuevos y el proyecto Compose separado `chainguard-entrega-check`. Los cinco servicios quedaron saludables; frontend HTTP 200 y readiness UP.
- `scripts/demo.py` creó el bloque #1, comprobó firma y cadena, detectó una alteración simulada en #1 y confirmó que el bloque persistido quedó intacto. Tras detener y arrancar backend/PostgreSQL, los dos bloques conservaron todos sus campos y la cadena siguió válida.
- La cadena del laboratorio principal permaneció idéntica, con sus 301 bloques. El JSON reproducible de comprobaciones está en `docs/evidence/report/14-ejecucion-clon-limpio.json`. No se automatizaron clics del navegador.
- La revisión del conjunto publicable excluyó valores locales de token, contraseña y clave privada, archivos privados, dependencias, artefactos de build y archivos temporales de Office.

## Revisión de entrega y prueba de 300 registros — 30 de noviembre de 2026

- Consultadas las cuatro páginas de bloques: 301 registros consecutivos del 0 al 300. Los datos identifican tres lotes distintos con 100 creaciones cada uno.
- Operación persistida `fdf8bd84-841e-4e0a-8159-217c7eda6de4`, tipo VERIFY_CHAIN: 1805 eventos criptográficos, 301 comprobaciones de hash y 301 de firma, sin fallos. La captura del usuario muestra HTTP 200 y 3617 spans en Jaeger.
- Se archivan la captura del límite de ruta crítica de Jaeger y las dos capturas Prometheus. El punto señalado es 356.9972915649414 MiB a las 03:21:01 UTC del 1 de diciembre, equivalentes a las 21:21:01 locales del 30 de noviembre. No se atribuye causalidad a la carga de 300 registros.
- Artículo actualizado con comparación de 100 y 300 registros y las limitaciones observadas. Se conservan seis páginas, la portada original y las pruebas previas de alteración y persistencia.
- Los XML actuales de Surefire/Failsafe registran 19 pruebas unitarias y 20 de integración, cero fallos, errores u omisiones. No se repitieron tests de aplicación por cambios exclusivamente documentales y de empaquetado.

## Carga real de 100 registros y límite del inspector — 30 de noviembre de 2026

- El usuario ejecutó el lote `5a455871-392c-49f5-98b1-17939582d923`: PostgreSQL contiene 100 registros de ese lote y el génesis, con índices consecutivos 0–100. Las dos verificaciones persistidas originales contienen 101 comprobaciones SHA-256 y 101 de firma correctas, sin fallos en ninguna comprobación.
- La captura aportada muestra 2000 eventos y 143 omitidos. Se reprodujo el recorte con una nueva verificación en modo de observación: `valid=true`, HTTP 200, 101 hashes y 101 firmas correctos, 2000 eventos retenidos y 140 omitidos; faltaba el evento HTTP_END. Estos números corresponden a dos capturas distintas.
- Se corrigió el límite del inspector: 10000 eventos como máximo, números de secuencia independientes del tamaño retenido y conservación de pausas, desenlace transaccional y HTTP_END aun cuando se llena. Alcanzar el límite de detalle ya no cancela una etapa. El frontend distingue el aviso informativo de los errores de verificación.
- Se repitió la verificación por etapas en el stack actualizado: **101 bloques, 101 hashes y 101 firmas válidos, 2144 eventos, cero omitidos, cuatro etapas, COMMIT y HTTP 200**. Todos los campos de los 101 bloques son idénticos antes y después; no se crearon ni borraron bloques para esta revisión. TraceId: `b13062ece74e3425702168a7bbd1ecd9`.
- Pruebas aprobadas: **19 unitarias y 20 de integración Java**, más **7 del frontend**. La nueva integración crea 100 registros en PostgreSQL temporal y verifica 101 bloques por las cuatro pausas hasta el commit. Una prueba unitaria llena el búfer y comprueba que las pausas siguen funcionando con secuencias únicas y final HTTP conservado. Typecheck y build de ambos contenedores aprobados.
- Evidencia JSON y captura original en `docs/evidence/report/12-*`. Los tiempos de la revisión incluyen control automático de etapas y HTTP; no se presentan como rendimiento criptográfico ni como benchmark. No se automatizaron clics del navegador.

## Prueba automática y reinicio explícito del laboratorio — 30 de noviembre de 2026

- Despliegue local final comprobado: los cinco servicios están saludables; el HTML sirve ambos botones y OpenAPI publica `/api/lab/reset` protegido con `WriteToken`. Los siete bloques de la base principal conservan todos sus campos tras actualizar los contenedores. No se ejecutó el borrado sobre esa base; las pruebas destructivas usaron PostgreSQL temporal.

- Añadido el botón de estrés en `frontend/features/stress-test/`: 20 bloques por defecto, entre 1 y 100, hasta cuatro solicitudes simultáneas y verificación final real. El resumen cuenta hashes y firmas por separado, informa errores y permite detener nuevas solicitudes sin abortar escrituras en curso ni reintentarlas automáticamente.
- `npm test`: siete pruebas de coordinación aprobadas con API controlada, incluidos límites, concurrencia, detención, errores y verificaciones incompletas. `npm run typecheck` y build Docker del frontend aprobados.
- Añadido `POST /api/lab/reset`, protegido por Bearer, confirmación literal y `LAB_RESET_ENABLED`. El botón del frontend pide confirmar el borrado. Elimina bloques y trazas anteriores de PostgreSQL y recrea el génesis firmado en una sola transacción, conservando claves y telemetría externa. El siguiente bloque comienza en 1.
- Migración V2: mantiene rechazados UPDATE/TRUNCATE y permite DELETE únicamente dentro de la transacción administrativa de reinicio. La migración no borra el historial al desplegarse. El reinicio coordina el bloqueo de cadena y bloqueos exclusivos de tablas.
- Suite completa repetida contra PostgreSQL temporal: **18 unitarias y 19 de integración aprobadas**, sin errores, fallos ni omisiones. Las tres comprobaciones nuevas cubren autorización/confirmación, borrado de operaciones anteriores y reinicio de índices, rollback y creación concurrente con un reinicio. Se reforzó la prueba de 24 creaciones concurrentes para exigir hashes y firmas correctos en cada bloque.
- El artículo Word/PDF incorpora la automatización y la excepción administrativa de reinicio; mantiene seis páginas y las capturas reales previas. No se presentan esas capturas como una ejecución manual del nuevo botón.
- La conexión de automatización al navegador sigue sin estar disponible. No se afirma haber comprobado visualmente los clics de los dos botones; se verifican código, tipos, tests, build y HTML servido.

## Evidencias del artículo IH063 — 30 de noviembre de 2026

- El usuario proporcionó capturas reales del estado inicial con seis bloques, de la creación del bloque 6 y de la validación satisfactoria de los siete registros. El texto del nuevo bloque es `Transferencia de 400$ prueba de integridad`.
- La alteración aislada del bloque 4 con `Transferencia alterada: $9000` devolvió cadena original válida, copia inválida, primer fallo en el índice 4 y bloques 5 y 6 dependientes. Los campos relevantes de la respuesta están guardados en `docs/evidence/report/06-resultado-alteracion-bloque-4-2026-11-30.json`.
- Capturas Jaeger de creación, verificación y alteración. La API de Jaeger confirmó en la traza `e7d42e496a29603ca7ecc1e01116c836` el span `0f73ae3e9b1b8247`: SHA-256, `VERIFY_HASH`, índice 4, `crypto.success=false`, estado ERROR. La captura del usuario muestra los mismos atributos. Se conservó el detalle seguro en JSON.
- Se detuvieron backend y PostgreSQL, y se arrancaron con `docker compose up -d --wait postgres backend`. Ambos quedaron saludables. Las respuestas completas de `GET /api/blocks` antes y después fueron idénticas, con siete bloques; el resumen está en `10-persistencia-reinicio-resultados.json`. El usuario recargó el frontend, verificó nuevamente y aportó una captura de la cadena válida tras el reinicio.
- El usuario aportó una gráfica Prometheus de memoria JVM en MiB durante una hora. El artículo distingue el eje UTC de la fecha local y no atribuye causalidad a las variaciones. Los tiempos HTTP de creación y verificación incluyen pausas manuales; la simulación sin pausas registró 53,0 ms. No son mediciones de un benchmark.
- Las capturas con el token visible en Swagger se excluyeron de las evidencias del repositorio y del artículo. Los PNG usados en las figuras se conservan sin modificación; el documento aplica encuadres nativos para legibilidad.
- Artículo preparado en `output/report/` con portada institucional, cinco páginas de cuerpo, seis figuras, metodología, resultados, limitaciones y referencias. Los reportes Java existentes se inspeccionaron: 18 pruebas unitarias y 16 de integración, sin fallos ni omisiones; no se volvió a ejecutar la suite por estos cambios documentales.

## OpenTelemetry, Jaeger y métricas — 30 de noviembre de 2026

- Agente OpenTelemetry Java 2.34.0 en el proceso principal; instrumentación automática HTTP/JDBC y spans criptográficos reales añadidos en `TraceContext` mediante OpenTelemetry API. Jaeger 2.23.0 y Prometheus 3.16.0 desplegados con persistencia y health checks. Los cinco servicios quedaron saludables.
- El agente se adjunta en el entrypoint del backend para evitar instrumentar el programa auxiliar de salud. Las consultas de métricas filtran `process_pid="1"`. No se capturan parámetros JDBC, cabeceras de autorización ni datos de bloques en los spans propios.
- Suite completa aprobada: **18 pruebas unitarias y 16 de integración**, sin fallos ni omisiones. TypeScript y builds de producción Docker aprobados. La suite Java sin agente conserva el funcionamiento normal; el script externo verifica la instrumentación del contenedor real.
- `python3 scripts/test-telemetry.py` aprobado contra el stack desplegado. Se conservaron los seis bloques existentes y no se creó ninguno. Se verificó una cadena válida y una alteración aislada detectada en el índice 5. Jaeger contiene HTTP, JDBC PostgreSQL y operaciones SHA-256/Ed25519; Prometheus contiene memoria, CPU y solicitudes.
- La última ejecución exportó la traza válida `be4570d9af81a44ab3380787bf69d7c5` y la traza de alteración `0ac2f9fb149dbc5253628229eb756304`. El JSON está en `docs/evidence/telemetry/`. El conteo SHA-256 incluye comparaciones y enlaces, además de cálculos de hash.
- Comprobación del depurador a través del proxy Next.js: una solicitud quedó realmente pausada y su `capture.traceId` coincidió con `X-Trace-Id` de la respuesta. La interfaz sirve enlaces a Jaeger y Prometheus. Los visores devolvieron HTTP 200 y sus APIs entregaron datos reales.
- **Revisión visual y capturas pendientes**: no hay conexión al host de navegación. No se afirma haber verificado visualmente las gráficas o sus controles. La telemetría es respaldo adicional; todavía falta el informe académico PDF de 4–6 páginas y su conjunto de capturas.

Guía y límites de medición: [telemetry.md](telemetry.md). Estado de requisitos: [estado-entrega.md](estado-entrega.md).

Los apartados siguientes documentan entregas anteriores.

## Pausas reales por etapas y sidebar — 29 de noviembre de 2026

- El frontend inicia solicitudes con `X-Debug-Mode: step`. El hilo real del backend espera antes de cada etapa; `NEXT` libera una, `CONTINUE` ejecuta lo restante y `CANCEL` interrumpe antes de confirmar. Una creación completa tiene siete pausas; la vista inicial agrupa los eventos técnicos, que siguen disponibles mediante un botón desplegable.
- El último punto de control se ejecuta en `beforeCommit`. Los comandos requieren autorización y el identificador de la pausa vigente; reutilizar un clic anterior responde 409. Las pausas tienen vencimiento y solo se permite una sesión paso a paso simultánea.
- Suite aprobada: **18 pruebas unitarias y 16 de integración**. Se comprobó que las siete etapas esperan, que otra conexión no ve el bloque antes del commit, que cancelar al final revierte bloque y trazas, que un clic repetido no salta una etapa, que continuar libera la solicitud y que una pausa abandonada vence.
- TypeScript y builds Docker de backend/frontend aprobados. Comprobación real a través del proxy Next.js: una lectura quedó detenida antes del SELECT; tras NEXT quedó detenida antes del commit; tras el segundo NEXT terminó con 200. Se conservaron los cinco bloques del usuario, sin añadir registros en esta comprobación.
- Sidebar con `position: sticky`, altura máxima basada en el viewport y scroll interno; controles de avance en su parte superior. El layout compacto conserva el flujo normal. La comprobación visual del scroll sigue pendiente por falta de conexión al navegador; no se afirma haber probado desplazamiento con un navegador automatizado.

Los apartados siguientes conservan evidencia del estado anterior.

## Migración a shadcn/ui — 29 de noviembre de 2026

- Retirados Headless UI, sus imports y sus dependencias del lockfile. Añadidos diez componentes oficiales de shadcn/ui con el CLI 4.23.1 en `frontend/shared/ui`.
- Formularios, tarjetas, pestañas controladas, botones, etiquetas, alertas, separadores y controles de zoom migrados. `Panel` reutiliza `Card`; `ErrorAlert` reutiliza `Alert`. Se mantiene la arquitectura por funcionalidades y la sangría de cuatro espacios.
- Sustituido el tema violeta anterior por el tema oscuro Neutral de shadcn/ui. React Flow y el visor utilizan las variables semánticas del mismo tema. No se añadió logotipo.
- `npm run typecheck` y la compilación de producción dentro de Docker aprobados; contenedor frontend reconstruido y saludable. Sin modificaciones en el backend ni en su esquema de datos; no se repitió la suite Java para esta migración visual.
- Comprobación HTTP de la versión desplegada: página 200, tema oscuro y nueve tipos de elementos `data-slot` de shadcn presentes. A través del proxy se recuperaron los cuatro bloques existentes y una captura con SELECT y COMMIT reales. La depuración sin autorización devuelve 401. No se crearon bloques en esta comprobación.
- Revisión visual e interacción de pestañas/teclado pendientes: el host de acceso al navegador continúa sin conexión. La comprobación del HTML servido no sustituye una prueba de interacción en navegador.

Los siguientes apartados describen el estado histórico previo a esta migración.

## Inspector de ejecución real — 29 de noviembre de 2026

- Añadida captura autorizada por solicitud de entradas/salidas/errores de métodos públicos Spring, resultados booleanos, SQL realmente ejecutado por JDBC y confirmación COMMIT/ROLLBACK mediante callbacks transaccionales. Las capturas no guardan argumentos, valores SQL ni material secreto.
- Añadido frontend Next.js con Headless UI, Tailwind y React Flow. Organización feature first: `features/blockchain`, `features/backend-debugger` y componentes compartidos `Panel` y `CodeViewer`; rutas de Next.js pequeñas. El visor usa las fuentes del mismo build Java y muestra una explicación breve del evento seleccionado.
- Suite Java: **17 unitarias y 13 de integración aprobadas**. Las nuevas pruebas verifican SQL real, COMMIT después de INSERT, ROLLBACK, fuentes disponibles, autorización, exclusión de valores sensibles, límites de memoria y limpieza del contexto por solicitud. Se conserva la comprobación de referencias OpenAPI.
- Compilación de producción y TypeScript completados dentro de Docker, con los tres servicios saludables. La compilación host con Turbopack encontró una restricción del entorno al abrir un puerto interno; esto no ocurrió dentro del build Docker.
- Comprobación HTTP a través del proxy Next.js: página 200, cuatro bloques existentes recuperados, captura de lectura con 11 eventos, consulta SELECT y COMMIT reales, fuente de `BlockchainService` recuperada, acceso sin token rechazado con 401. No se añadieron bloques al historial del laboratorio en esta comprobación.
- Gramática Java de Prism cargada explícitamente y comprobada con tokenización de palabras clave; no viene incluida en el conjunto predeterminado de prism-react-renderer.
- **Inspección visual y navegación interactiva pendientes**: el host de acceso al navegador no está disponible. Las comprobaciones HTTP, de tipos y de compilación no prueban el diseño renderizado ni todas las interacciones del navegador.

Esta entrega observa solicitudes reales; no incluye breakpoints, pausas ni avance por instrucciones JVM. Detalles: [backend-inspector.md](backend-inspector.md).

Los apartados siguientes conservan evidencia histórica de entregas anteriores.

Comprobación local del 6 de noviembre de 2026.

- Corregidos los destinos de los secretos Compose: `signing-private.der` y `signing-public.der`, coincidentes con las rutas configuradas en Spring.
- `docker compose up -d --wait`: backend y PostgreSQL saludables.
- `python3 scripts/demo.py`: bloque 1 creado y recuperado; `signatureValid=true`, `chainValid=true`, 7 eventos de trazabilidad. El script crea un bloque real por ejecución.
- Reinicio del backend y nueva consulta: bloque 1 conservado con el mismo hash; verificación completa válida, con génesis y bloque 1 en estado `VALID`.
- `.env`, claves, contraseña y token comprobados como excluidos por Git.

Suite Java de la ejecución anterior, con los mismos fuentes Java actuales: **15 pruebas unitarias y 8 de integración, sin fallos, errores ni omisiones**, incluida la creación de 24 bloques por HTTP concurrentemente y la detección de alteraciones sobre copias aisladas. No se repitió la suite completa para el cambio de rutas en Compose; se verificó el despliegue real y su flujo HTTP.

Reportes originales: `backend/target/surefire-reports/` y `backend/target/failsafe-reports/`.

Al cerrar esta entrega, ambos servicios quedan encendidos y saludables; API en `http://localhost:18080`. Sin frontend ni endpoint de simulación. La demostración interactiva de alteraciones queda para una entrega posterior.

## Documentación Swagger

Integrado springdoc 2.10.0 con Swagger UI en `/swagger-ui/index.html` y OpenAPI en `/v3/api-docs`. Se documentan las siete operaciones de la API, errores Problem Details, ejemplo de creación y autorización Bearer solo para escritura, sin incorporar el token a la especificación.

Suite repetida tras integrar Swagger: **15 pruebas unitarias y 9 de integración aprobadas**. La prueba nueva comprueba rutas, esquemas de autenticación, respuesta 201, errores, HTML de Swagger y configuración de la UI.

Imagen Docker reconstruida y backend saludable. Comprobadas en el contenedor actualizado: Swagger UI devuelve HTTP 200, su configuración apunta a `/v3/api-docs` y no conserva la autorización; OpenAPI devuelve las siete operaciones y el esquema Bearer.

## Reorganización MVC

Clases reorganizadas en `controller`, `model`, `service`, `repository`, `config`, `security` y `exception`, sin modificar lógica, endpoints, JSON, migraciones ni formato criptográfico. Eliminadas las carpetas anteriores `domain`, `application`, `infrastructure` y el marcador vacío para simulaciones futuras. Swagger sigue siendo documentación; el backend MVC REST devuelve JSON y aún no incluye una vista HTML del producto.

Compilación limpia y suite completa: **15 pruebas unitarias y 9 de integración aprobadas**. Imagen reconstruida y ambos contenedores saludables. El bloque 1 previamente persistido conserva su hash y la cadena sigue siendo válida; Swagger devuelve HTTP 200.

## Corrección de referencias OpenAPI

Corregido el esquema faltante `ApiProblem`: se registra en el mismo customizer que agrega las referencias de las respuestas de error, con tipos compatibles con OpenAPI 3.1. La prueba de Swagger ahora recorre cada `$ref` interno y exige que su destino exista.

Suite completa aprobada nuevamente: 15 unitarias y 9 de integración. Despliegue Docker actualizado y saludable; comprobadas las **34 referencias internas**, todas resueltas, incluido `ApiProblem` y sus tipos. La inspección visual automatizada no estuvo disponible por falta de conexión con el navegador; esta verificación se realizó sobre el documento OpenAPI servido por el contenedor.

## Cierre del backend y legibilidad del código

Comprobación del 29 de noviembre de 2026.

- Añadido `POST /api/simulations/tamper`, protegido por el token de escritura. Verifica una instantánea original y una copia con datos alterados, usando el mismo motor criptográfico. Devuelve ambos reportes y los bloques antes/después. Solo se guardan trazas; el bloque alterado nunca se persiste.
- Dos pruebas HTTP nuevas comprueban detección de datos alterados, dependencia de sucesores, conservación exacta del historial, trazas sin contenido sensible, autorización y rollback ante entradas inválidas.
- Código Java, pruebas, comprobador de salud y Maven desplegados en varias líneas. Se utiliza sangría de cuatro espacios; los métodos y condiciones de la aplicación tienen bloques con llaves. Se reemplazaron tipos inferidos e imports globales en la aplicación, ternarios anidados y lambdas muy anidadas. Se añadió `.editorconfig`.
- Scripts de arranque, prueba y demostración revisados para conservar la legibilidad. El script de demostración ahora incluye la prueba de alteración y comprueba posteriormente la integridad del historial guardado.
- Suite final: **15 pruebas unitarias y 11 de integración aprobadas**, sin fallos ni omisiones. Docker reconstruido y ambos servicios saludables.
- Demostración contra el backend Docker: bloque 3 creado; firma válida; cadena guardada válida; copia alterada inválida; problema detectado en el índice 3; bloque persistido sin cambios.
- Swagger: **8 operaciones y 46 referencias internas, ninguna rota**. Las migraciones y el formato de hashes y firmas se mantienen compatibles con los bloques existentes.

El backend cubre las funciones de la tarea: agregar, consultar, verificar, persistir y demostrar alteraciones. Los siguientes pasos acordados son estudiar sus clases y flujos, después desarrollar el frontend y finalmente preparar las evidencias y el informe académico. No se han implementado las funciones avanzadas de las fases 4–5.
