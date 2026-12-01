# Referencia técnica de ChainGuard

Detalles del contrato HTTP, la codificación canónica, la validación y la persistencia. Para instalar y ejecutar, consulta el [README](../README.md).

## API y ejemplos HTTP

Documentación interactiva **Swagger UI**: [http://localhost:18080/swagger-ui/index.html](http://localhost:18080/swagger-ui/index.html).
Especificación OpenAPI JSON: [http://localhost:18080/v3/api-docs](http://localhost:18080/v3/api-docs).

Swagger muestra ejemplos, parámetros, esquemas y errores de todos los endpoints `/api/**`. Para probar `POST /api/blocks`, pulsa **Authorize** y pega solamente el token del archivo `.secrets/write-token` (sin `Bearer`). No se precarga el token ni se conserva la autorización al recargar la página. **Try it out → Execute** ejecuta solicitudes reales: crear un bloque lo guarda en PostgreSQL.

Se utiliza `springdoc-openapi-starter-webmvc-ui` **2.10.0**, compatible con Spring Boot 3.5 según la [matriz oficial](https://springdoc.org/v2/faq.html).

Las lecturas de bloques son públicas. Toda petición con un método distinto de GET/HEAD/OPTIONS, a `/api/debug/**` o con cabecera `X-Debug-Id` requiere `Authorization: Bearer <token>`. Para usar el token local sin escribir su valor literal en el historial del shell:

```bash
export CHAINGUARD_TOKEN="$(cat .secrets/write-token)"

curl -s -i http://localhost:18080/api/blocks \
  -H "Authorization: Bearer $CHAINGUARD_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"data":"Mi primer bloque firmado"}'

curl -s 'http://localhost:18080/api/blocks?from=0&limit=100'
curl -s http://localhost:18080/api/blocks/1
curl -s http://localhost:18080/api/chain/verify
curl -s http://localhost:18080/api/blocks/1/verification

# Sustituye el UUID por operationId de una creación o verificación:
curl -s http://localhost:18080/api/operations/UUID/trace

# Sustituye KEY_ID por signerKeyId del bloque:
curl -s http://localhost:18080/api/keys/KEY_ID
unset CHAINGUARD_TOKEN
```

`POST /api/blocks` responde **201**, cabecera `Location` y `{ "operationId": "...", "block": {...} }`. El cliente solamente envía `data`: índice, fecha, enlace, hash, firma e identidad los asigna el servidor. `data` es una **cadena**, no un objeto JSON: entre 1 y 8000 unidades UTF-16, sin contenido exclusivamente en blanco, NUL ni Unicode inválido. No hay normalización Unicode: dos representaciones Unicode diferentes conservan bytes y hashes diferentes. Se rechazan campos desconocidos y coerciones de números/booleanos a cadenas.

| Método y ruta | Resultado |
| --- | --- |
| `GET /api/blocks?from=0&limit=100` | Array ordenado desde ese índice; máximo 500 bloques por página |
| `GET /api/blocks/{index}` | Bloque crudo JSON |
| `POST /api/blocks` | Crea y firma un bloque transaccionalmente |
| `GET /api/chain/verify` | Reporte de la cadena completa y `operationId` |
| `GET /api/blocks/{index}/verification` | Verifica el prefijo hasta el bloque, incluidas sus dependencias |
| `GET /api/operations/{id}/trace` | Eventos persistidos de la operación |
| `GET /api/keys/{keyId}` | Clave pública verificadora, algoritmo y formato |
| `POST /api/simulations/tamper` | Compara la cadena original con una copia alterada; requiere token |
| `GET /actuator/health/readiness` | Estado de aplicación y PostgreSQL |

Errores en `application/problem+json`, con campos estándar `type`, `title`, `status`, `detail` y, según el caso, `instance` o un identificador seguro de error. Ejemplo sin token:

```json
{"type":"about:blank","title":"Unauthorized","status":401,"detail":"A valid bearer token is required for writes and backend inspection"}
```

Se usan 400 para entradas inválidas, 401 para escritura sin token válido, 404 para recursos inexistentes, 409 para conflictos de cadena y 500 para fallos inesperados sin detalles internos. Los cuerpos declarados mayores de 64 KiB reciben 413; el parser también limita longitud de documento/cadenas y profundidad, incluso cuando no hay `Content-Length`. Estos límites de parsing pueden responder 400.

## Demostrar una alteración desde Swagger

1. Crea al menos un bloque y consulta su `index`.
2. Pulsa **Authorize** e introduce el mismo token de escritura usado para crear bloques.
3. Abre `POST /api/simulations/tamper`, pulsa **Try it out** y envía datos diferentes a los originales:

```json
{
    "index": 1,
    "data": "Transferencia alterada: $900"
}
```

El endpoint responde 200 porque la simulación se ejecutó correctamente. `originalVerification.valid` debe ser `true`; `simulatedVerification.valid` debe ser `false`. `simulatedVerification.firstInvalidIndex` identifica el bloque alterado y los sucesores quedan marcados como dependientes. Se devuelven el bloque original y el alterado, además de los identificadores de ambas trazas.

La copia conserva el hash y la firma originales para que el cambio de datos sea detectable. No se actualizan, eliminan ni insertan bloques durante la simulación: solo se guardan sus trazas. Consulta de nuevo `GET /api/blocks/{index}` y `GET /api/chain/verify` para comprobar que los datos persistidos siguen intactos. Se rechazan índices inexistentes, datos iguales a los originales y entradas inválidas.

## Arquitectura y clases principales

Organización MVC tradicional bajo `dev.chainguard`, con paquetes planos y nombres directos. Se usa Spring MVC para una API REST: los controladores reciben solicitudes y devuelven JSON. Swagger documenta la API y Next.js proporciona el inspector local. Se usa JDBC directamente para persistir los modelos inmutables.

```text
dev/chainguard/
├── ChainGuardApplication.java
├── controller/   # Rutas REST y documentación de endpoints
├── model/        # Bloques, génesis, reportes y datos de trazabilidad
├── service/      # Creación, validación y operaciones criptográficas
├── repository/   # Acceso a PostgreSQL
├── config/       # Spring, Bouncy Castle, Swagger y arranque
├── security/     # Autorización de escritura
└── exception/    # Excepciones y respuestas de error
```

Para estudiar el flujo de creación, comienza por `controller/BlockController.java`, sigue con `service/BlockchainService.java` y termina en `repository/BlockRepository.java`. El modelo del bloque está en `model/Block.java`. Los servicios de criptografía también se encuentran en `service/`.

El código utiliza sangría de cuatro espacios, bloques con llaves, tipos e imports explícitos en la aplicación, y métodos separados por responsabilidad. `.editorconfig` conserva la sangría y los finales de línea. Los tests y el archivo Maven también están desplegados en varias líneas para facilitar su lectura.

| Paquete / clase | Responsabilidad |
| --- | --- |
| `model.Block` / `BlockPayload` / `Genesis` | Valores inmutables, campos firmables y definición del génesis |
| `service.BlockchainService` | Transacciones, creación, comprobación de cadena previa y coordinación |
| `repository.BlockRepository` | Consultas e inserciones PostgreSQL; bloqueo de la fila de coordinación |
| `service.CanonicalBlockEncoder` | Representación binaria determinista, versionada y sin ambigüedad por delimitadores |
| `Sha256Service` / `Ed25519Service` | Primitivas mediante APIs JCA con proveedor BC explícito; instancias por operación |
| `BlockCryptography` | Hash/firma/verificación de bloques con trazabilidad |
| `service.FileSigningIdentity` | Carga de claves externas, prueba de correspondencia e identificación de clave pública |
| `service.ChainValidationService` | Verificaciones por bloque, origen del fallo y propagación de dependencia |
| `controller.SimulationController` / `service.SimulationService` | Solicitud de alteración temporal y comparación de ambas verificaciones |
| `model.SimulationResult` | Bloques original/alterado y reportes de la demostración |
| `model.TraceContext` / `TraceEvent` | Medición monotónica en nanosegundos y eventos seguros |
| `repository.TraceRepository` | Persistencia de operaciones y consulta de sus eventos ordenados |
| `security.WriteAuthorizationFilter` | Token externo obligatorio para métodos de escritura y comparación constante |
| `exception.ApiExceptionHandler` | Errores HTTP consistentes y diagnósticos sin secretos |

Las dependencias están fijadas por Spring Boot **3.5.16**: Web, Validation, JDBC, Actuator (solo salud), Flyway Core y módulo PostgreSQL, driver PostgreSQL y Spring Boot Test/JUnit 5. La única versión criptográfica explícita es **bcprov-jdk18on 1.86**. Java **21**, Maven **3.9.11** en Docker y PostgreSQL **16**. Las imágenes usan etiquetas de versión, que pueden recibir parches; para una entrega reproducible de despliegue se deben fijar sus digests.

Fuentes primarias de compatibilidad/versiones: [Spring Boot 3.5](https://docs.spring.io/spring-boot/3.5/system-requirements.html), [Bouncy Castle](https://www.bouncycastle.org/download/bouncy-castle-java/), [metadata de Spring en Maven Central](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-starter-parent/maven-metadata.xml) y [metadata de BC](https://repo.maven.apache.org/maven2/org/bouncycastle/bcprov-jdk18on/maven-metadata.xml).

## Qué se hashea y firma

Especificación **ChainGuard:block:v1**:

1. Bytes ASCII `ChainGuard:block:v1` seguidos de `00`.
2. `index`: entero de 64 bits, big-endian.
3. `timestamp`: texto UTC `yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'`.
4. `data`: texto sin normalizar.
5. `previousHash`: hexadecimal minúsculo de 64 caracteres.
6. `signerKeyId`: hexadecimal minúsculo de 64 caracteres.

Cada cadena en los pasos 3–6 lleva un prefijo de longitud **en bytes UTF-8** de 32 bits big-endian. SHA-256 se aplica a esos bytes. Se excluyen `hash` y `signature`. El timestamp se crea con precisión de microsegundos, preservada por `timestamptz`, y el encoder rechaza más precisión para impedir diferencias después de guardar/leer.

Ed25519 firma los **32 bytes del digest SHA-256**, no el texto hexadecimal, sin prehash adicional de aplicación. La firma de 64 bytes se transporta en Base64. `signerKeyId` es SHA-256 de la clave pública X.509 DER montada externamente. La clave pública devuelta por la API permite comprobación independiente; para confiar en el origen debe fijarse su huella por un canal externo.

Génesis: índice `0`, fecha `2026-01-01T00:00:00Z`, datos `ChainGuard genesis v1`, `previousHash` de 64 ceros e identidad de firma externa. Con las mismas claves tiene los mismos bytes, hash y firma Ed25519. Otra identidad produce otra cadena; no se distribuye una clave privada universal. Al reiniciar se verifica el génesis con la identidad externa, sin recrearlo.

## Interpretación de la validación y las trazas

El reporte contiene `valid`, `firstInvalidIndex` y una entrada por bloque con hash recalculado, comprobaciones y:

- `VALID`: comprobaciones locales correctas y sin antecesor inválido.
- `INVALID`: al menos un fallo atribuido localmente a ese bloque.
- `DEPENDENT`: comprobaciones locales correctas, pero hay un antecesor inválido.
- `dependsOnInvalidBlock` y `rootProblemIndex`: permiten mostrar dependencia aun si un bloque posterior tiene además su propio fallo.
- `contentAuthenticated`: el hash recalculado coincide y la firma del hash almacenado verifica con la identidad conocida. No significa que toda la cadena sea válida.

Se verifican índices, génesis, hash propio, firma, enlace con el hash almacenado anterior y enlace con el hash recalculado anterior. Si el bloque previo ya tiene hash inválido, sus fallos de enlace se clasifican como dependencia. Esto localiza el primer problema **detectable**; no demuestra quién atacó ni permite reconstruir de forma única el historial de una manipulación compleja.

Ejemplo real cubierto por las pruebas: si cambian solo los datos del bloque 1, su hash falla aunque su firma del hash antiguo siga siendo válida. El bloque 1 queda `INVALID` y `contentAuthenticated=false`; el bloque 2 queda `DEPENDENT`, con fallo del enlace recalculado y referencia al problema en el bloque 1. La copia original conserva su validez.

Cada operación retorna un UUID. Su traza incluye UUID del evento, bloque, algoritmo, tipo (`CALCULATE_HASH`, `VERIFY_HASH`, `SIGN_HASH`, `VERIFY_SIGNATURE`, etc.), resultado, duración, fecha UTC y detalles seguros. `System.nanoTime()` mide trabajo real en nanosegundos; el hash incluye la codificación canónica y la firma/verificación incluye preparación JCA. No son benchmarks de hardware ni tiempos de red/base de datos. No hay esperas artificiales. Las trazas no guardan datos del bloque, claves privadas, tokens, contraseñas ni payloads canónicos.

Operaciones, eventos y bloque se guardan en la misma transacción: no hay bloques parcialmente creados. Una transacción abortada revierte también sus trazas; esto no es todavía un registro de auditoría de intentos rechazados. Las validaciones completadas, incluso inválidas, sí pueden persistir eventos fallidos. Aunque usan GET por el contrato solicitado, las rutas de verificación generan registros de observabilidad y envían `Cache-Control: no-store`.

## Concurrencia y persistencia

Flyway crea `blocks`, la fila de coordinación `chain_lock`, `operations` y `crypto_traces`. El índice es PK, el hash es único, existen checks de formato y triggers que rechazan UPDATE/DELETE/TRUNCATE en operaciones normales. La migración V2 añade la excepción transaccional de borrado para el reinicio explícito del laboratorio.

Cada creación toma `SELECT ... FOR UPDATE` sobre la misma fila de coordinación **antes** de leer el historial. Bajo READ COMMITTED, después de esperar el bloqueo la siguiente lectura ve lo confirmado por la transacción anterior. El bloqueo dura hasta el commit/rollback y también protege la creación inicial del génesis. Esto coordina conexiones/procesos que usan esta misma base y respetan el protocolo de inserción; no es consenso distribuido.

Antes de anexar se verifica el historial completo. Las verificaciones usan una instantánea de PostgreSQL REPEATABLE READ, por lo que una inserción concurrente no cambia el prefijo que se está analizando. Los records Java son inmutables. El único borrado expuesto es el reinicio completo y autorizado del laboratorio, habilitado por configuración.

## Pruebas

```bash
# Unitarias, sin base de datos:
cd backend
mvn -B test
cd ..

# Unitarias + integración real HTTP/PostgreSQL 16:
bash scripts/test-integration.sh
```

El script crea un proyecto Compose con nombre único, puerto aleatorio en loopback, contraseña temporal y almacenamiento PostgreSQL en tmpfs. Ejecuta `mvn -B -Pintegration verify` y retira los recursos temporales al salir. No utiliza el volumen del laboratorio. Las pruebas generan claves temporales y las eliminan al terminar. Ejecutar `mvn verify` sin el perfil `integration` **solo ejecuta las unitarias**; el perfil requiere `TEST_DB_URL`, `TEST_DB_USER` y `TEST_DB_PASSWORD` de una base desechable.

- `CryptographyTest`: vector conocido SHA-256, determinismo, cambio de datos, firma válida, comprobación independiente con SunEC, firma alterada/clave equivocada, bytes canónicos, génesis reproducible, Unicode/precisión inválidos y claves que no corresponden.
- `ChainValidationServiceTest`: cadena correcta, alteración de datos/firma, dependencia de sucesores, génesis no estándar aunque se vuelva a firmar, enlaces/índices incorrectos, cadena vacía y firmante desconocido.
- `BlockchainIT`: API y trazas reales, 24 escrituras HTTP concurrentes, autorización, validación de entradas/rollback, errores HTTP, restricciones de BD, simulación de alteración por HTTP sin cambiar el historial, reinicialización idempotente, salud y documentación Swagger sin referencias rotas.

Los reportes ejecutados quedan en `backend/target/surefire-reports/` y `backend/target/failsafe-reports/`. Consulta [verification.md](verification.md) para la evidencia de esta entrega.

