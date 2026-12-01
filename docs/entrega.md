# Archivos para entregar el proyecto IH063

La entrega se organiza conforme a la sección 5 de la consigna.

| Entregable | Recurso |
| --- | --- |
| Código completo e instrucciones | [Repositorio ChainGuard](https://github.com/Arxxh/ChainGuard) y [README](../README.md). |
| Informe técnico PDF de 4–6 páginas | [PDF final de seis páginas](../output/report/ChainGuard_articulo_IH063_Diego_Silva.pdf). |
| Demostración breve opcional | [Guion de demostración](demostracion.md) y `python3 scripts/demo.py`. |
| Paquete descargable, Word y evidencias | [Release de la entrega](https://github.com/Arxxh/ChainGuard/releases). |

Para la plataforma de la materia, entrega el PDF y el enlace al repositorio, o adjunta el ZIP si se solicita código como archivo. Si el repositorio es privado, el profesor necesita acceso antes de poder revisarlo.

El ZIP contiene código, configuración de ejemplo, capturas, documentación, PDF y Word. No incluye `.env`, `.secrets/`, claves privadas, contraseñas, tokens, dependencias descargadas ni volúmenes de base de datos. Al ejecutar `bash scripts/init-local.sh`, cada instalación genera sus propios archivos privados.

El informe incorpora creación, listado, verificación, detección de alteración, persistencia y pruebas reales de 100 y 300 registros. La advertencia del cálculo de ruta crítica en Jaeger y la interpretación prudente de memoria JVM se documentan como límites de observabilidad.

Antes de exponer, repasa los campos del bloque, la codificación canónica, SHA-256, el enlace con el anterior, la firma Ed25519 y la diferencia entre alterar una copia y borrar el laboratorio. La preparación de esa explicación corresponde al estudiante.
