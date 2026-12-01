package dev.chainguard.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.SpecVersion;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;
import java.util.Set;

@Configuration
public class OpenApiConfiguration {
    @Bean
    OpenAPI chainGuardOpenApi() {
        Info information = new Info();
        information.setTitle("ChainGuard API");
        information.setVersion("0.1.0");
        information.setDescription(
                "Laboratorio educativo: bloques persistidos con SHA-256 y firmas Ed25519 reales. "
                        + "Las lecturas son públicas; crear bloques requiere el token externo de escritura. "
                        + "Las verificaciones generan trazas persistidas. "
                        + "Las simulaciones alteran copias temporales. "
                        + "El reinicio local habilitado por configuración borra el historial "
                        + "y recrea el génesis; requiere token y confirmación explícita.");

        SecurityScheme writeToken = new SecurityScheme();
        writeToken.setType(SecurityScheme.Type.HTTP);
        writeToken.setScheme("bearer");
        writeToken.setBearerFormat("Opaque token");
        writeToken.setDescription(
                "Pega solamente el token de escritura, sin el prefijo Bearer. "
                        + "Se obtiene del archivo externo write-token; nunca se incluye en esta documentación.");

        Components components = new Components();
        components.addSecuritySchemes("WriteToken", writeToken);

        OpenAPI api = new OpenAPI();
        api.setInfo(information);
        api.addServersItem(new Server().url("/"));
        api.setComponents(components);

        return api;
    }

    @Bean
    OpenApiCustomizer documentedErrors() {
        return this::documentErrors;
    }

    private void documentErrors(OpenAPI api) {
        // El esquema se registra junto con las referencias para que Swagger pueda resolverlas.
        api.getComponents().addSchemas("ApiProblem", problemSchema());

        for (Map.Entry<String, PathItem> pathEntry : api.getPaths().entrySet()) {
            String path = pathEntry.getKey();
            Map<PathItem.HttpMethod, Operation> operations =
                    pathEntry.getValue().readOperationsMap();

            for (Map.Entry<PathItem.HttpMethod, Operation> operationEntry : operations.entrySet()) {
                documentOperationErrors(path, operationEntry.getKey(), operationEntry.getValue());
            }
        }
    }

    private void documentOperationErrors(
            String path, PathItem.HttpMethod method, Operation operation) {
        ApiResponses responses = operation.getResponses();
        responses.addApiResponse("400", error("Parámetros o cuerpo inválidos"));
        responses.addApiResponse("500", error("Error interno; no se exponen detalles sensibles"));

        if (path.contains("{")) {
            responses.addApiResponse("404", error("Recurso inexistente"));
        }

        if (method == PathItem.HttpMethod.POST) {
            responses.addApiResponse("401", error("Token de escritura ausente o inválido"));
            responses.addApiResponse("409", error("Conflicto con el estado de la cadena"));
            responses.addApiResponse("413", error("Cuerpo de solicitud demasiado grande"));
        }
        if (path.startsWith("/api/debug/")) {
            responses.addApiResponse("401", error("Token requerido para inspeccionar el backend"));
        }
    }

    private Schema<?> problemSchema() {
        return typedSchema("object")
                .addProperty("type", typedSchema("string").example("about:blank"))
                .addProperty("title", typedSchema("string").example("Bad Request"))
                .addProperty("status", typedSchema("integer").example(400))
                .addProperty("detail", typedSchema("string"))
                .addProperty("instance", typedSchema("string"))
                .addProperty("errorId", typedSchema("string").format("uuid"));
    }

    private Schema<Object> typedSchema(String type) {
        Schema<Object> schema = new Schema<>(SpecVersion.V31);
        schema.setTypes(Set.of(type));
        return schema;
    }

    private ApiResponse error(String description) {
        Schema<Object> schemaReference = new Schema<>();
        schemaReference.set$ref("#/components/schemas/ApiProblem");

        MediaType responseType = new MediaType();
        responseType.setSchema(schemaReference);

        Content content = new Content();
        content.addMediaType("application/problem+json", responseType);

        ApiResponse response = new ApiResponse();
        response.setDescription(description);
        response.setContent(content);

        return response;
    }
}
