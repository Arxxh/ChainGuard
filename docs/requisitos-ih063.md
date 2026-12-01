# Requisitos del proyecto final IH063

Resumen de la consigna y rúbrica proporcionadas por el estudiante. El título solicitado es **Proyecto final IH063 – Criptografía: “Base de datos encadenada con hash (mini-blockchain)”**.

## Objetivo

Implementar una aplicación de registros que calcule hashes criptográficos, enlace cada registro con el anterior y detecte modificaciones de datos pasados. No se solicita consenso distribuido, minería ni P2P.

## Requisitos mínimos

1. Cada registro contiene ID, timestamp, datos, hash anterior y hash propio. El cálculo incluye ID, fecha, datos y hash anterior.
2. Agregar un registro al final de la cadena.
3. Mostrar todos los registros en orden, incluidos sus hashes.
4. Verificar toda la cadena: recalcular y comparar cada hash, revisar los enlaces y reportar si hay alteraciones.
5. Conservar los registros al cerrar y volver a abrir la aplicación.
6. Incluir un mecanismo de alteración de un registro pasado, en archivo o dentro de la aplicación, y demostrar que la verificación lo detecta.

La elección de lenguaje y almacenamiento es libre. ChainGuard utiliza Java y PostgreSQL; la prueba de alteración modifica una copia temporal dentro de la aplicación.

## Entregables solicitados

- Código fuente organizado o repositorio con instrucciones de compilación y ejecución.
- Informe técnico PDF de 4–6 páginas: introducción, hash y encadenamiento, estructura de datos, capturas de creación/listado/verificación/alteración, limitaciones y mejoras.
- Demostración breve opcional si hay espacio en clase: ejecutar, agregar, verificar y mostrar el comportamiento ante una alteración.

## Rúbrica

| Criterio | Puntos | Nivel superior descrito por la consigna |
| --- | ---: | --- |
| Diseño y estructura de datos | 20 | Estructura clara, coherente y documentada. |
| Hash y encadenamiento | 25 | Hash y enlaces correctos, consistentes y robustos. |
| Verificación y alteraciones | 25 | Revisión completa e identificación clara de registros corruptos. |
| Persistencia y usabilidad | 10 | Persistencia clara, mensajes adecuados y uso comprensible. |
| Informe técnico | 15 | Documento claro, organizado, con ejemplos y limitaciones. |
| Buenas prácticas y comentarios | 5 | Código limpio, comentado y legible. |
| **Total** | **100** | La evaluación corresponde al profesor. |

## Uso de IA y autoría

La consigna permite IA como apoyo para consultas, ideas y ejemplos parciales. No permite copiar proyectos completos sin comprenderlos ni entregar código que el estudiante no pueda explicar en una revisión oral. La falta de explicación se considera falta de autoría.

La matriz de cumplimiento y enlaces a las implementaciones están en el [README](../README.md#qué-cumple-de-la-tarea). La preparación de la explicación se apoya en la [guía de demostración](demostracion.md#para-la-explicación-oral).
