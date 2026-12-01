# Inspector local del backend

Inicia `docker compose up --build -d --wait` desde la raíz del proyecto y abre http://localhost:13000. Introduce el token local de `.secrets/write-token`. No compartas ese archivo ni su contenido.

1. **Leer bloques** captura una lectura real de PostgreSQL.
2. **Verificar cadena** ejecuta las comprobaciones reales y guarda sus trazas criptográficas.
3. **Crear bloque paso a paso** inicia una creación real y se detiene antes de actuar.
4. Pulsa **Siguiente** para ejecutar una etapa. La última pausa requiere **Confirmar y terminar**. **Continuar todo** termina sin más pausas; **Cancelar** interrumpe la solicitud y provoca rollback si existe una transacción activa.
5. Selecciona una etapa para leer su explicación y el método correspondiente del código Java. Abre **Detalle técnico** para ver las llamadas internas, sin un clic por llamada.
6. Consulta **SQL** para revisar las sentencias JDBC o selecciona un bloque del grafo para abrir su JSON.

La creación tiene siete puntos de control: coordinar la escritura, leer la cadena, validar los bloques anteriores, calcular hash y firma, insertar el bloque, guardar sus trazas y confirmar la transacción. Cada pausa ocurre **antes** de ejecutar esa etapa. El grafo muestra el bloque nuevo después del commit, cuando la API completa la solicitud.

El panel de controles es un sidebar sticky en escritorio, con scroll interno si supera la altura disponible. En el diseño de una columna vuelve al flujo normal.

La interfaz utiliza componentes oficiales de shadcn/ui: `Button`, `Card`, `Field`, `Input`, `Textarea`, `Tabs`, `Badge`, `Alert`, `Label` y `Separator`. El tema oscuro Neutral comparte sus variables de color con React Flow y el visor. No se usa un logotipo del proyecto. Las fuentes se muestran con sus espacios originales y resaltado de sintaxis Java.

## De dónde salen los eventos

- `ExecutionObservationFilter` inicia una captura por solicitud que incluya `X-Debug-Id` (UUID nuevo) y autorización Bearer.
- `ExecutionObservationAspect` observa la entrada, salida y errores de métodos públicos llamados a través de proxies Spring en controller, service y repository. Si un método devuelve un booleano, registra ese resultado sin sus argumentos.
- `ObservedDataSourceConfiguration` incorpora un listener de datasource-proxy al DataSource real. `SQL_EXECUTED` se emite después de ejecutar JDBC e indica éxito/error. Se muestran plantillas SQL sin parámetros ni filas devueltas. Su duración tiene resolución de milisegundos, expresada en nanosegundos para mantener el formato común.
- Los callbacks `TransactionSynchronization.afterCompletion` registran el resultado real COMMIT, ROLLBACK o UNKNOWN. `TRANSACTION_ACTIVE` indica cuándo se observó una transacción activa; no pretende indicar el instante exacto de BEGIN.
- `ExecutionObservationService` conserva capturas temporales en memoria y coordina pausas cooperativas con `wait`/`notifyAll`. El hilo HTTP real espera; otra petición autorizada lo libera. Las pausas están fuera de las comprobaciones criptográficas individuales, de modo que sus trazas siguen midiendo operaciones reales sin incluir la espera del usuario.
- `TransactionSynchronization.beforeCommit` contiene el último punto de control. Cancelar allí lanza una excepción que permite a Spring revertir tanto el bloque insertado como sus trazas; `afterCompletion` registra el resultado definitivo.
- `DebugController` sirve eventos y las fuentes Java empaquetadas junto con el build. Solo permite archivos de los tres paquetes indicados, sin acceso arbitrario al filesystem.

## API de inspección

| Ruta o cabecera | Función |
| --- | --- |
| `X-Debug-Id: <UUID nuevo>` | Activa la captura de una solicitud real `/api/**` |
| `X-Debug-Mode: step` | Activa pausas por etapas; sin esta cabecera se conserva la observación sin pausas |
| `GET /api/debug/executions/{id}` | Instantánea de eventos, estado HTTP y finalización |
| `POST /api/debug/executions/{id}/commands` | Envía `checkpointSequence` de la pausa actual y `command`: `NEXT`, `CONTINUE` o `CANCEL` |
| `GET /api/debug/sources/{className}` | Fuente Java del build, por ejemplo `dev.chainguard.service.BlockchainService` |

Todos los accesos de depuración requieren el mismo Bearer externo que la escritura. El frontend inicia las operaciones en modo `step` y consulta su estado mientras la solicitud HTTP original permanece abierta. La respuesta llega al terminar o cancelar. El servidor rechaza reutilizar el identificador de una pausa anterior, evitando que un doble clic salte otra etapa. La ejecución sin cabecera `step` sigue funcionando a velocidad normal para los clientes REST existentes.

## Límites de este MVP

- Son pausas cooperativas por etapas de aplicación, sin avance por instrucciones JVM, inspección de variables ni breakpoints arbitrarios. La declaración marcada identifica el método donde se espera; no es el contador de instrucciones actual de la JVM.
- Una sola solicitud paso a paso simultánea. Cada pausa vence tras dos minutos; se revisa también un máximo de cuatro minutos desde el inicio en cada nuevo punto de control. Vencer o cancelar provoca una excepción y rollback de la transacción activa. Cerrar la pestaña no confirma el bloque: la siguiente pausa vence si no recibe instrucciones.
- Durante la pausa puede haber una transacción y un bloqueo de escritura abiertos. El panel lo indica. Cancelar solo se acepta mientras el backend está detenido; después de confirmar no se ofrece deshacer el historial.
- Spring AOP no observa llamadas internas de un objeto a sí mismo, métodos privados, constructores ni instrucciones internas del proveedor Bouncy Castle. El visor no afirma cubrir cada línea de Java.
- Los eventos pertenecen a la solicitud iniciada desde el inspector. No se registran todas las solicitudes ajenas, el arranque, Flyway ni trabajos asíncronos en otros hilos.
- Máximo 20 capturas y 10000 eventos por captura. Las capturas terminadas expiran a los 10 minutos y pueden ser desalojadas antes por el límite. Al llenarse una captura se omite detalle técnico, conservando las pausas, el desenlace transaccional y la respuesta HTTP; no se cancela la operación por ese motivo. El frontend presenta un aviso informativo distinto de los errores de verificación. Reiniciar el backend elimina estas capturas temporales.
- La instrumentación añade trabajo y memoria; los tiempos no son un benchmark puro. Las duraciones de métodos excluyen las pausas manuales. El total HTTP incluye el tiempo que esperaste y `pausedNanos` informa la espera acumulada.
- No se capturan argumentos, resultados no booleanos, parámetros SQL, claves, tokens ni contenido de los bloques. El JSON del bloque se solicita por separado desde la API existente.
- El perfil normal tiene la función apagada (`BACKEND_DEBUG_ENABLED=false` por defecto en Spring). Compose local la enciende; se puede desactivar en `.env`. Los puertos de backend y frontend se publican solo en loopback.
- El grafo carga páginas de 100 bloques y ofrece cargar las siguientes. La validación sigue recorriendo la cadena completa.

## Desarrollo del frontend

La estructura es feature first. `app` se limita a rutas, layout y el proxy; cada funcionalidad posee su API, tipos, hooks y componentes. `backend-debugger` consume la API pública de `blockchain`; `blockchain` no depende del depurador. `shared` contiene únicamente el cliente HTTP y elementos reutilizados como `Panel` y `CodeViewer`.

```text
frontend/
├── app/                           # Rutas Next.js y proxy del backend
├── features/
│   ├── blockchain/
│   │   ├── api.ts, types.ts, index.ts
│   │   ├── hooks/useBlockchain.ts
│   │   └── components/ChainGraph.tsx
│   └── backend-debugger/
│       ├── api.ts, types.ts, index.ts
│       ├── hooks/                 # Captura de ejecución y lectura de fuentes
│       └── components/            # Controles, eventos, inspector y composición
└── shared/
    ├── api/http.ts
    └── ui/                        # Panel y visor reutilizado para Java y JSON
```

La composición de pantalla está en `BackendDebugger`; `OperationControls`, `EventTimeline`, `ExecutionInspector` y `ChainGraph` reciben datos y callbacks mediante props. El estado de acceso a red vive en hooks, sin concentrarlo en la página. Los componentes de shadcn/ui residen en `shared/ui`, con sangría de cuatro espacios y código editable dentro del repositorio. `Panel` compone las tarjetas comunes y `ErrorAlert` unifica las alertas de distintas funcionalidades.

`components.json` configura el estilo `new-york`, el color base Neutral y el destino `@/shared/ui` para nuevos componentes. Se añadieron mediante el CLI oficial `shadcn@4.23.1`. El tema usa variables semánticas (`background`, `foreground`, `primary`, `border`, etc.); los estilos de funcionalidades se ocupan de la distribución y del grafo, sin reemplazar las variantes de los controles.

Con el backend iniciado:

```bash
cd frontend
npm ci
npm run dev
```

El proxy usa `http://127.0.0.1:18080` por defecto. `BACKEND_URL` permite cambiarlo sin incluir secretos en el bundle del navegador. Para validar: `npm run build`. Para conservar el formato de cuatro espacios: `npm run format`.

Referencias de implementación: [shadcn/ui](https://ui.shadcn.com/docs/components/tabs), [tema y variables de shadcn/ui](https://ui.shadcn.com/docs/theming), [datasource-proxy](https://jdbc-observations.github.io/datasource-proxy/docs/current/user-guide/), [sincronización transaccional de Spring](https://docs.spring.io/spring-framework/docs/6.2.6/javadoc-api/org/springframework/transaction/support/TransactionSynchronization.html).
