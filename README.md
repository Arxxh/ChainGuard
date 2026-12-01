# ChainGuard

**Proyecto final IH063 – Criptografía: “Base de datos encadenada con hash (mini-blockchain)”**

Aplicación educativa para agregar registros, conservarlos en PostgreSQL y detectar alteraciones mediante SHA-256 y enlaces al hash anterior. Incluye firmas Ed25519 y un inspector web que permite observar la ejecución real del backend por etapas.

**Autor:** Diego Eduardo Silva Montes · **Código:** 223367947 · **Ciclo:** 2026B  
**Materia:** Criptografía IH063 · **Docente:** Prof. CESAR ALEJANDRO GARCIA GARCIA  
Centro Universitario de Tonalá · Universidad de Guadalajara

La solución representa una cadena centralizada de registros. No implementa consenso distribuido, minería ni comunicación P2P.

![Cadena de bloques y verificación desde el inspector](docs/evidence/report/04-validacion-cadena-7-bloques-2026-11-30.png)

## Entregables

- [Informe técnico PDF de seis páginas](output/report/ChainGuard_articulo_IH063_Diego_Silva.pdf).
- [Informe Word editable](output/report/ChainGuard_articulo_IH063_Diego_Silva.docx).
- Código completo: [backend](backend), [frontend](frontend), [Docker Compose](compose.yaml) y [scripts](scripts).
- [Guía de demostración y explicación oral](docs/demostracion.md).
- [Requisitos de la tarea y rúbrica](docs/requisitos-ih063.md).
- [Evidencias de ejecución y capturas originales](docs/evidence/report).

El paquete descargable de la entrega se publica en [Releases](https://github.com/Arxxh/ChainGuard/releases). Cada instalación inicia con sus propias claves y datos; los volúmenes y secretos del autor no se distribuyen.

## Ejecutar con Docker

Requisitos: Git, Docker Desktop o Docker Engine con Compose v2 y OpenSSL con soporte Ed25519. En macOS y Linux utiliza Bash; en Windows, WSL2 con Docker integrado. No necesitas Java, Maven o Node locales para ejecutar los contenedores. La primera construcción necesita Internet para descargar imágenes y dependencias.

```bash
git clone https://github.com/Arxxh/ChainGuard.git
cd ChainGuard
bash scripts/init-local.sh
docker compose up --build -d --wait
docker compose ps
curl -fsS http://localhost:18080/actuator/health/readiness
```

La salud debe devolver `{"status":"UP"}`. El arranque crea el esquema y el bloque génesis #0 automáticamente.

| Servicio | Dirección local |
| --- | --- |
| Aplicación e inspector | <http://localhost:13000> |
| API y salud | <http://localhost:18080/actuator/health/readiness> |
| Swagger UI | <http://localhost:18080/swagger-ui/index.html> |
| Jaeger | <http://localhost:16686> |
| Prometheus | <http://localhost:19090> |

### Acceso al inspector

`init-local.sh` genera `.env` y los archivos privados de `.secrets/`; conserva los existentes. Consulta **tu token local** desde la raíz del proyecto:

```bash
cat .secrets/write-token
```

Pega ese valor en **Token local de acceso** del inspector. Se mantiene en memoria durante la sesión. No compartas su valor ni lo incluyas en capturas de Swagger.

1. Escribe los datos y pulsa **Crear bloque paso a paso**.
2. Pulsa **Siguiente** en cada pausa o **Continuar todo** para completar la operación.
3. Selecciona el bloque del grafo para consultar sus datos, hashes y firma.
4. Pulsa **Verificar cadena** y continúa las etapas hasta terminar.
5. **Cargar siguientes bloques** permite recorrer todas las páginas de una cadena larga.

Crear un bloque tiene siete etapas. Sin avanzar, la solicitud permanece pausada hasta el vencimiento; puedes cancelarla antes del commit. La línea del visor identifica el método observado, no una instrucción JVM.

### Detener y volver a abrir

```bash
docker compose stop
docker compose up -d --wait
```

Los registros se conservan en el volumen de PostgreSQL. `docker compose down` también conserva los volúmenes. `docker compose down --volumes` los elimina. Conserva `.secrets/`: cambiar las claves con una cadena existente impide validar su identidad.

Si hay un puerto ocupado, cambia `BACKEND_PORT`, `FRONTEND_PORT`, `JAEGER_PORT` o `PROMETHEUS_PORT` en `.env` y ejecuta `docker compose up -d --wait`.

## Demostrar la alteración

La [guía de demostración](docs/demostracion.md) recorre agregar, mostrar, verificar, alterar una copia y comprobar persistencia.

Para una demostración automática, con Python 3 instalado y el stack iniciado:

```bash
python3 scripts/demo.py
```

Cada ejecución **crea un bloque real**, comprueba su firma y la cadena, simula una alteración y verifica que el original persistido siga intacto. El resumen debe incluir `signatureValid=true`, `chainValid=true`, `simulatedChainValid=false` y `storedBlockUnchanged=true`.

También puedes usar Swagger: **Authorize** con el token, crea un bloque y ejecuta `POST /api/simulations/tamper` sobre su índice con datos distintos:

```json
{
  "index": 1,
  "data": "Transferencia alterada: $9000"
}
```

En una instalación nueva, el índice 1 existe después de crear el primer registro. La simulación debe devolver `originalVerification.valid=true`, `simulatedVerification.valid=false` y `firstInvalidIndex=1`. El servidor modifica una copia temporal y conserva la cadena guardada. HTTP 200 indica que la simulación terminó; el resultado criptográfico aparece dentro del JSON.

## Qué cumple de la tarea

| Requisito | Implementación y evidencia |
| --- | --- |
| ID, fecha, datos, hash anterior y hash propio | Modelo `Block`; inspección JSON de cada registro. |
| Agregar al final | `POST /api/blocks`; transacción y bloqueo de cadena. |
| Mostrar registros ordenados y hashes | Grafo, inspector y `GET /api/blocks`, con paginación. |
| Recalcular hashes y revisar enlaces | `GET /api/chain/verify`; reporte por bloque. |
| Localizar alteraciones | `POST /api/simulations/tamper`; primer índice inválido y sucesores dependientes. |
| Persistir al cerrar y abrir | PostgreSQL, Flyway y volumen persistente de Docker. |
| Informe de 4–6 páginas | PDF de seis páginas con portada, capturas, resultados y limitaciones. |
| Compilación y ejecución documentadas | Este README, Dockerfiles y guía de demostración. |

## Modelo criptográfico

Cada bloque contiene `index`, `timestamp`, `data`, `previousHash`, `hash`, `signature` y `signerKeyId`.

```text
hash[i] = SHA-256(codificación_canónica(index, timestamp, data, previousHash, signerKeyId))
previousHash[i] = hash[i - 1]
signature[i] = Ed25519_firmar(clave_privada, bytes_del_hash[i])
```

La codificación incluye una versión, enteros binarios y longitudes de cadenas UTF-8 para evitar ambigüedades de concatenación. El hash incluye todos los campos exigidos por la tarea y vincula además la identidad de firma; excluye el hash propio y la firma. El génesis tiene índice 0 y `previousHash` de 64 ceros.

Si cambian los datos conservando el hash original, falla la comparación del hash recalculado. La firma del hash antiguo puede seguir siendo válida, pero eso no autentica los datos modificados: `contentAuthenticated` exige hash y firma correctos. La validación distingue `VALID`, `INVALID` y `DEPENDENT`.

La clave privada se carga desde un archivo externo y no se guarda en PostgreSQL. La especificación binaria, las clases y el contrato HTTP están en [la referencia técnica](docs/arquitectura.md).

## Arquitectura

```mermaid
flowchart LR
    Usuario --> Web[Inspector Next.js]
    Web --> API[API Spring Boot]
    API --> Cripto[SHA-256 y Ed25519]
    API --> DB[(PostgreSQL)]
    API --> Jaeger[Trazas en Jaeger]
    API --> Prometheus[Métricas en Prometheus]
```

| Parte | Tecnologías |
| --- | --- |
| Backend | Java 21, Spring Boot 3.5.16, Bouncy Castle 1.86, JDBC y Flyway. |
| Frontend | Next.js, React, TypeScript, shadcn/ui y React Flow. |
| Persistencia | PostgreSQL 16 y volumen Docker. |
| Observabilidad | OpenTelemetry, Jaeger y Prometheus. |

El backend separa `controller`, `model`, `service` y `repository`. El frontend se organiza por funcionalidades en `features/` y componentes reutilizables en `shared/`.

## Estrés, reinicio y observabilidad

**Estrés:** de 1 a 100 registros por lote, 20 por defecto, con hasta cuatro solicitudes simultáneas. Al finalizar verifica hashes y firmas de toda la cadena. Para llegar a 300 registros desde el génesis, ejecuta tres lotes de 100. Detener deja de programar escrituras, espera las activas y conserva las confirmadas; no reintenta solicitudes fallidas automáticamente.

**Reiniciar al génesis:** tras confirmar **Borrar y reiniciar**, elimina bloques y operaciones anteriores de PostgreSQL y recrea #0. El siguiente bloque empieza en #1. Conserva las claves y la telemetría externa. Es una excepción administrativa del laboratorio al comportamiento normal de solo anexado; se deshabilita con `LAB_RESET_ENABLED=false`.

**Jaeger:** muestra `crypto.verify_hash`, `crypto.verify_signature`, SQL y resultados. Los spans son operaciones, no bloques. En la prueba de 301 bloques se observaron 3617 spans y un aviso del cálculo de ruta crítica de Jaeger; las comprobaciones del backend terminaron correctamente.

**Prometheus:** muestra métricas del backend. Esta consulta expresa memoria JVM en MiB:

```promql
sum(jvm_memory_used_bytes{service_name="chainguard-backend",process_pid="1"}) / 1024 / 1024
```

La curva no identifica por sí sola la causa de un pico. Los tiempos HTTP del modo por etapas incluyen las pausas manuales y no son tiempos aislados de criptografía. Consulta [la guía de telemetría](docs/telemetry.md) y [los límites del inspector](docs/backend-inspector.md).

## Pruebas y resultados

Última evaluación del 30 de noviembre de 2026: **39 pruebas Java y 7 del frontend aprobadas**.

| Comprobación | Resultado |
| --- | --- |
| Java unitarias | 19 aprobadas. |
| Integración HTTP y PostgreSQL temporal | 20 aprobadas. |
| Coordinación del estrés en frontend, con API controlada | 7 aprobadas. |
| Prueba real de 100 registros | 101 bloques; 101 hashes y 101 firmas correctos. |
| Prueba real de 300 registros | 301 bloques; 301 hashes y 301 firmas correctos. |
| Alteración del bloque 4 | Detectada; sus sucesores se identificaron como dependientes. |
| Persistencia entre reinicios | Siete registros originales conservados con todos sus campos idénticos. |

Desde la raíz del proyecto, para Java local necesitas JDK 21 y Maven; para el frontend, Node.js 22.18 o posterior y npm:

```bash
# Unitarias del backend, sin PostgreSQL:
mvn -B -f backend/pom.xml test

# Unitarias e integración HTTP/PostgreSQL en un proyecto Docker temporal:
bash scripts/test-integration.sh

# Frontend:
cd frontend
npm ci
npm test
npm run typecheck
npm run build
cd ..
```

La integración crea y elimina su propio PostgreSQL temporal; no utiliza el volumen del laboratorio. Incluye concurrencia, rollback, reinicio y verificación de 101 bloques por etapas. Las pruebas del frontend no equivalen a automatizar clics en un navegador.

La construcción Docker ejecuta las pruebas unitarias Java y compila el frontend. La integración se ejecuta por separado. [Resultados y registro de comprobaciones](docs/verification.md).

## Limitaciones y mejoras

- Una sola base central y una identidad de firma; sin consenso, minería ni P2P.
- Datos en texto claro. La firma autentica un hash respecto de una clave conocida; no cifra datos ni identifica a cada usuario.
- Un administrador de PostgreSQL o quien controle la aplicación y las claves puede reconstruir el historial. Sin referencias externas no se garantiza detectar esa reconstrucción.
- Antes de anexar se valida toda la cadena. El trabajo por inserción es O(n) y el historial de trazas crece acumulativamente O(n²); es un laboratorio, no un diseño de alto rendimiento.
- El reinicio completo es deliberadamente destructivo. El acceso de escritura usa un token compartido y los servicios se exponen solo en loopback.

Mejoras posibles: checkpoints externos, separación de privilegios de base de datos, rotación de claves, inserción de trazas por lotes y mediciones repetibles de rendimiento. Un sistema distribuido exigiría diseñar consenso y administración de nodos.

## Lectura del código y autoría

Para entender una creación, sigue `BlockController` → `BlockchainService.create` → `BlockRepository`, y revisa `CanonicalBlockEncoder` y `BlockCryptography`. La verificación está en `ChainValidationService`; la simulación en `SimulationService`.

El estudiante debe poder explicar el código y las decisiones conforme a los lineamientos de IH063. La [guía de demostración](docs/demostracion.md#para-la-explicación-oral) incluye preguntas para preparar esa revisión. La asistencia de IA debe usarse como apoyo al aprendizaje.
