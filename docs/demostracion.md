# Demostración del proyecto IH063

La demostración recorre los requisitos del profesor: agregar registros, mostrarlos con sus hashes, verificar la cadena, detectar una alteración y conservar el historial entre reinicios.

## 1. Arrancar

Desde la raíz del proyecto, con Docker Desktop o Docker Engine iniciado:

```bash
bash scripts/init-local.sh
docker compose up --build -d --wait
docker compose ps
curl -fsS http://localhost:18080/actuator/health/readiness
```

Resultado de salud esperado: `{"status":"UP"}`. Abre <http://localhost:13000>. Consulta localmente `.secrets/write-token` y pega su contenido en **Token local de acceso**. Cada instalación genera su propio token y sus propias claves.

## 2. Agregar y mostrar

1. Escribe `Transferencia de $200` en los datos del nuevo bloque.
2. Pulsa **Crear bloque paso a paso**. El backend queda pausado; pulsa **Siguiente** en cada etapa o **Continuar todo** para terminar sin más pausas.
3. Selecciona el bloque en el grafo y abre su pestaña JSON. Identifica `index`, `timestamp`, `data`, `previousHash`, `hash` y `signature`.
4. Pulsa **Leer bloques**. Para cadenas largas, **Cargar siguientes bloques** permite recorrer todas las páginas.

En una instalación nueva existe el génesis #0 y el primer registro agregado tiene índice #1. `previousHash` del bloque #1 debe coincidir con `hash` del génesis.

## 3. Verificar

Pulsa **Verificar cadena** y continúa las etapas. Debe aparecer **La cadena completa es válida**. La API también permite consultar el reporte completo:

```bash
curl -fsS http://localhost:18080/api/chain/verify
```

El servidor recalcula SHA-256, compara el hash almacenado, comprueba el enlace con el anterior y verifica la firma Ed25519. Esta solicitud guarda trazas de la comprobación, aunque no agrega bloques.

## 4. Simular una alteración

1. Abre <http://localhost:18080/swagger-ui/index.html>.
2. En **Authorize**, introduce el token local, sin anteponer `Bearer`.
3. Ejecuta `POST /api/simulations/tamper` sobre un índice existente. En una instalación nueva con el registro anterior, usa:

```json
{
  "index": 1,
  "data": "Transferencia alterada: $9000"
}
```

Comprueba `originalVerification.valid=true`, `simulatedVerification.valid=false` y `firstInvalidIndex=1`. La simulación altera una copia en memoria y conserva el hash anterior para demostrar la discrepancia; el bloque persistido queda intacto. Si existen sucesores, el reporte identifica su dependencia del bloque alterado.

HTTP 200 indica que la simulación terminó, incluso cuando detecta una cadena inválida. El resultado criptográfico está dentro del JSON.

## 5. Comprobar persistencia

Guarda o anota los bloques y sus hashes. Detén y arranca el laboratorio conservando su volumen:

```bash
docker compose stop
docker compose up -d --wait
```

Recarga el inspector, introduce el mismo token y verifica de nuevo. Los registros y sus hashes deben seguir ahí. `docker compose down` también conserva los volúmenes; añadir `--volumes` los borra y no forma parte de esta comprobación.

## 6. Demostración automática equivalente

Con el stack iniciado y Python 3 instalado:

```bash
python3 scripts/demo.py
```

Crea un registro real, lo consulta, verifica la cadena y la firma, simula una alteración y comprueba que el registro persistido no cambió. El resumen esperado incluye:

```json
{
  "signatureValid": true,
  "chainValid": true,
  "simulatedChainValid": false,
  "storedBlockUnchanged": true
}
```

Los índices, hashes y UUID varían entre ejecuciones. Cada ejecución agrega un registro real.

## 7. Extensiones que puedes enseñar

- **Estrés:** lotes de 1 a 100 registros, hasta cuatro solicitudes simultáneas, verificación final de hashes y firmas. Tres lotes de 100 producen 301 bloques contando el génesis si se parte de una cadena nueva.
- **Reiniciar al génesis:** borra bloques y operaciones anteriores de PostgreSQL tras confirmar. Recrea #0 y permite comenzar desde #1. No lo uses durante la demostración de persistencia.
- **Jaeger:** abre la traza real desde el inspector. `crypto.verify_hash` y `crypto.verify_signature` muestran el bloque, algoritmo y resultado. Los spans son operaciones observadas, no bloques.
- **Prometheus:** consulta memoria JVM en MiB con `sum(jvm_memory_used_bytes{service_name="chainguard-backend",process_pid="1"}) / 1024 / 1024`. La curva no identifica por sí sola qué operación causó un pico.

Con 301 bloques se observó una advertencia de Jaeger al calcular la ruta crítica de 3617 spans. Las 301 comprobaciones de hash y firma terminaron correctamente. Es una limitación del análisis de esa traza, documentada en el informe.

## Para la explicación oral

Debes poder localizar y explicar estos puntos:

| Pregunta | Código o explicación |
| --- | --- |
| ¿Qué campos entran al hash? | `CanonicalBlockEncoder`: índice, fecha, datos, hash anterior e identidad de firma, con codificación binaria determinista. |
| ¿Cómo se encadenan? | El nuevo `previousHash` toma el `hash` del último bloque. |
| ¿Qué pasa al cambiar datos antiguos? | El hash recalculado cambia y la verificación localiza la discrepancia. |
| ¿Para qué sirve la firma? | Ed25519 verifica la autenticidad del hash respecto de una clave pública conocida; no cifra los datos. |
| ¿Cómo se guardan? | PostgreSQL, migraciones Flyway y un volumen de Docker persistente. |
| ¿Por qué no es una blockchain completa? | Una sola base central, sin consenso, minería ni P2P. |
| ¿Qué hace el reinicio? | Borrado administrativo explícito de laboratorio, con confirmación y transacción. |

El uso de asistencia de IA no sustituye la comprensión del código ni la autoría académica exigida por el profesor.
