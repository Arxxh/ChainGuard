package dev.chainguard.config;

import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.type.LogicalType;

import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RequestJsonConfiguration {
    @Bean
    Jackson2ObjectMapperBuilderCustomizer boundedJsonRequests() {
        return builder -> builder.postConfigurer(this::configureJson);
    }

    private void configureJson(ObjectMapper mapper) {
        StreamReadConstraints limits =
                StreamReadConstraints.builder()
                        .maxNestingDepth(8)
                        .maxStringLength(8192)
                        .maxNameLength(128)
                        .maxNumberLength(64)
                        .maxDocumentLength(65536)
                        .build();

        mapper.getFactory().setStreamReadConstraints(limits);

        // Los datos deben llegar como texto; no se convierten números ni booleanos a String.
        mapper.coercionConfigFor(LogicalType.Textual)
                .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail);
    }
}
