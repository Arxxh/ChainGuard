# ChainGuard

**Proyecto final IH063 – Criptografía: “Base de datos encadenada con hash (mini-blockchain)”**

Aplicación educativa para agregar registros, conservarlos en PostgreSQL y detectar alteraciones mediante SHA-256 y enlaces al hash anterior. Incluye firmas Ed25519 y un inspector web que permite observar la ejecución real del backend por etapas.

**Autor:** Diego Eduardo Silva Montes · **Código:** 223367947 · **Ciclo:** 2026B  
**Materia:** Criptografía IH063 · **Docente:** Prof. CESAR ALEJANDRO GARCIA GARCIA  
Centro Universitario de Tonalá · Universidad de Guadalajara

La solución representa una cadena centralizada de registros. No implementa consenso distribuido, minería ni comunicación P2P.

[Ejecutar](#ejecutar-con-docker) · [Entregables](#entregables) · [MVC](#backend-mvc) · [Feature-first](#frontend-feature-first) · [Jaeger](#jaeger) · [Memoria JVM](#prometheus-y-memoria-jvm)

![Cadena de bloques y verificación desde el inspector](docs/evidence/report/04-validacion-cadena-7-bloques-2026-11-30.png)

*Captura real del inspector: cadena persistida, siete bloques y verificación satisfactoria. Las pruebas posteriores ampliaron la cadena a 101 y 301 bloques.*

## Stack tecnológico

**Backend y persistencia**

![Java 21](docs/assets/stack/java.svg) ![Spring Boot 3.5.16](docs/assets/stack/spring-boot.svg) ![Bouncy Castle 1.86](docs/assets/stack/bouncy-castle.svg) ![PostgreSQL 16](docs/assets/stack/postgresql.svg)

**Frontend**

![Next.js 16.4.6](docs/assets/stack/nextjs.svg) ![React 19.3.1](docs/assets/stack/react.svg) ![TypeScript 5.9](docs/assets/stack/typescript.svg) ![Tailwind CSS 4.3](docs/assets/stack/tailwind.svg) ![shadcn/ui](docs/assets/stack/shadcn.svg)

**Ejecución y observabilidad**

![Docker Compose](docs/assets/stack/docker.svg) ![OpenTelemetry](docs/assets/stack/opentelemetry.svg) ![Jaeger 2.23](docs/assets/stack/jaeger.svg) ![Prometheus 3.16](docs/assets/stack/prometheus.svg)

Los distintivos se guardan dentro del repositorio. Las versiones exactas de las dependencias están en `backend/pom.xml`, `frontend/package-lock.json` y los Dockerfiles.

## Entregables

- [Informe técnico PDF de seis páginas](output/report/ChainGuard_articulo_IH063_Diego_Silva.pdf).
- [Informe Word editable](output/report/ChainGuard_articulo_IH063_Diego_Silva.docx).
- Código completo: [backend](backend), [frontend](frontend), [Docker Compose](compose.yaml) y [scripts](scripts).
- [Guía de demostración y explicación oral](docs/demostracion.md).
- [Requisitos de la tarea y rúbrica](docs/requisitos-ih063.md).
- [Evidencias de ejecución y capturas originales](docs/evidence/report).

El paquete descargable de la entrega se publica en [Releases](https://github.com/Arxxh/ChainGuard/releases). Cada instalación inicia con sus propias claves y datos; los volúmenes y secretos del autor no se distribuyen.

| Sección 5 de la consigna | Archivo o recurso para entregar |
| --- | --- |
| 1. Código fuente completo e instrucciones | Este repositorio, los Dockerfiles y la ejecución documentada debajo. |
| 2. Informe técnico PDF de 4–6 páginas | [PDF de seis páginas](output/report/ChainGuard_articulo_IH063_Diego_Silva.pdf), con introducción, estructura, capturas, limitaciones y mejoras. |
| 3. Demostración breve opcional | [Guion de demostración](docs/demostracion.md) y `python3 scripts/demo.py`. |

El Word editable, las firmas, las trazas y las métricas son material adicional. El PDF contiene las capturas solicitadas de creación, listado, verificación y detección de alteración.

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

Estas instrucciones se comprobaron desde un clon local limpio, con claves nuevas y un stack separado: arranque de los cinco servicios, creación de un registro, firma válida, alteración detectada y persistencia de los dos bloques tras reiniciar backend/PostgreSQL. El frontend respondió HTTP 200. [Evidencia de reproducción](docs/evidence/report/14-ejecucion-clon-limpio.json).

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

<details>
<summary>Capturas reales de creación y detección de alteración</summary>

![Registro creado y sus campos criptográficos en el inspector](docs/evidence/report/02-creacion-bloque-6-2026-11-30.png)

*Creación del bloque 6 en la sesión manual: datos, fecha, hashes, firma e identidad pública.*

![La simulación detecta una alteración desde el bloque 4](docs/evidence/report/06-deteccion-alteracion-bloque-4-2026-11-30.png)

*La copia alterada devuelve `valid=false` y `firstInvalidIndex=4`. Los registros originales permanecen guardados.*

</details>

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

### Backend MVC

Spring MVC expone una API REST. Los controladores devuelven JSON y el frontend Next.js es la interfaz de usuario. La lógica del negocio y las transacciones viven en servicios; los repositorios realizan las consultas SQL.

```mermaid
flowchart TD
    Vista["Vista: inspector Next.js"] --> Controller["Controller: solicitudes HTTP y JSON"]
    Controller --> Service["Service: reglas, validación y transacciones"]
    Service --> Crypto["Criptografía: codificación, hash y firma"]
    Service --> Repository["Repository: JDBC y consultas SQL"]
    Repository --> PostgreSQL[(PostgreSQL)]
    Model["Model: Block, ValidationReport y TraceEvent"] -. "datos inmutables" .-> Service
    Model -. "datos de entrada y salida" .-> Controller
```

Ejemplo: `BlockController` recibe los datos; `BlockchainService.create` bloquea la cadena, comprueba los registros anteriores y coordina hash/firma; `BlockRepository` inserta el bloque. El commit confirma el bloque y sus trazas juntos.

| Directorio del backend | Responsabilidad |
| --- | --- |
| `controller/` | Endpoints de creación, lectura, verificación, simulación e inspección. |
| `model/` | Registros inmutables y resultados de verificación. |
| `service/` | Reglas de encadenamiento, SHA-256, Ed25519 y simulación. |
| `repository/` | Persistencia JDBC de bloques, operaciones y trazas. |
| `config/`, `security/`, `exception/` | Configuración, autorización y errores HTTP. |

### Frontend feature-first

La organización es **feature-first**: cada funcionalidad reúne su API, tipos, hooks y componentes. `app/` conecta las rutas; `shared/` contiene piezas reutilizadas. Los hooks coordinan el estado y las solicitudes HTTP; los componentes reciben datos y callbacks.

```text
frontend/
├── app/                          Rutas Next.js y proxy hacia el backend
├── features/
│   ├── blockchain/               Lectura, paginación y grafo de la cadena
│   ├── backend-debugger/         Captura, etapas, visor Java y SQL
│   ├── stress-test/              Creación por lotes y verificación final
│   └── lab-reset/                Confirmación y reinicio al génesis
└── shared/
    ├── api/                      Cliente HTTP común
    └── ui/                       Componentes shadcn/ui, paneles y visor
```

`BackendDebugger` compone las funcionalidades sin concentrar en la página los detalles de red. `Panel`, `Button`, `Tabs`, `CodeViewer` y las alertas se reutilizan en distintas vistas.

## Estrés, reinicio y observabilidad

**Estrés:** de 1 a 100 registros por lote, 20 por defecto, con hasta cuatro solicitudes simultáneas. Al finalizar verifica hashes y firmas de toda la cadena. Para llegar a 300 registros desde el génesis, ejecuta tres lotes de 100. Detener deja de programar escrituras, espera las activas y conserva las confirmadas; no reintenta solicitudes fallidas automáticamente.

**Reiniciar al génesis:** tras confirmar **Borrar y reiniciar**, elimina bloques y operaciones anteriores de PostgreSQL y recrea #0. El siguiente bloque empieza en #1. Conserva las claves y la telemetría externa. Es una excepción administrativa del laboratorio al comportamiento normal de solo anexado; se deshabilita con `LAB_RESET_ENABLED=false`.

**Jaeger:** muestra `crypto.verify_hash`, `crypto.verify_signature`, SQL y resultados. Los spans son operaciones, no bloques. En la prueba de 301 bloques se observaron 3617 spans y un aviso del cálculo de ruta crítica de Jaeger; las comprobaciones del backend terminaron correctamente.

**Prometheus:** muestra métricas del backend. Esta consulta expresa memoria JVM en MiB:

```promql
sum(jvm_memory_used_bytes{service_name="chainguard-backend",process_pid="1"}) / 1024 / 1024
```

La curva no identifica por sí sola la causa de un pico. Los tiempos HTTP del modo por etapas incluyen las pausas manuales y no son tiempos aislados de criptografía. Consulta [la guía de telemetría](docs/telemetry.md) y [los límites del inspector](docs/backend-inspector.md).

### Jaeger

Jaeger permite reconstruir qué ocurrió dentro de una solicitud: entrada HTTP, acceso JDBC a PostgreSQL y comprobaciones criptográficas. El botón del inspector abre la traza usando el `X-Trace-Id` real devuelto por el backend.

![Traza real de la simulación de alteración en Jaeger](docs/evidence/report/07-jaeger-alteracion-vista-general-2026-11-30.png)

*Simulación real: 173 spans y 53 ms en esa ejecución. Son observaciones de una solicitud, no un benchmark.*

Busca `crypto.verify_hash` o `crypto.verify_signature` y revisa los atributos `chainguard.block.index`, `crypto.algorithm` y `crypto.success`. Este detalle muestra la detección del bloque 4 modificado:

![SHA-256 detecta el hash inválido del bloque 4](docs/evidence/report/08-jaeger-hash-invalido-bloque-4-2026-11-30.png)

El JSON de la simulación y la traza coinciden: el bloque 4 tiene una discrepancia local de hash; los bloques posteriores pueden conservar datos y firmas válidos, pero depender de un antecesor alterado. El fallo esperado de una comprobación durante una simulación es evidencia de detección.

### Prometheus y memoria JVM

Prometheus conserva series temporales de métricas. Esta captura real utiliza la consulta anterior y muestra la memoria usada por los distintos espacios de la JVM del backend durante una hora:

![Uso de memoria JVM observado con Prometheus](docs/evidence/report/13-prometheus-memoria-jvm-2026-11-30.png)

- Eje horizontal: tiempo; la captura muestra UTC. Las 03:21 UTC del 1 de diciembre corresponden a las 21:21 locales del 30 de noviembre.
- Eje vertical: **MiB**, porque la consulta divide bytes entre 1024 dos veces. Un MiB equivale a 1 048 576 bytes.
- El punto señalado durante las pruebas es aproximadamente 357 MiB. La ventana completa también contiene otras ejecuciones y picos anteriores.
- La serie agrega memoria JVM heap y non-heap; no representa toda la memoria residente del contenedor ni identifica por sí sola qué operación provocó una subida o caída.

Para atribuir una variación a una operación se necesitan mediciones controladas y correlación con solicitudes, trazas y eventos del recolector de memoria. En este proyecto la gráfica se presenta como observabilidad del laboratorio.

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
