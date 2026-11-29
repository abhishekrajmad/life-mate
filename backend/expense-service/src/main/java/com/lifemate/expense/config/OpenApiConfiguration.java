package com.lifemate.expense.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;

import java.lang.reflect.Method;
import java.util.List;

@Configuration
public class OpenApiConfiguration {
    @Bean
    public OpenAPI lifeMateOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Life Mate API")
                        .version("v1")
                        .description("Personal finance API. Call through the API gateway; do not expose the expense service directly."))
                .servers(List.of(new Server().url("/").description("API gateway")))
                .addSecurityItem(new SecurityRequirement().addList("firebaseBearer"))
                .schemaRequirement("firebaseBearer", new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("Firebase Authentication ID token."))
                .schemaRequirement("smsWebhookToken", new SecurityScheme()
                        .type(SecurityScheme.Type.APIKEY)
                        .in(SecurityScheme.In.HEADER)
                        .name("X-Webhook-Token")
                        .description("Dedicated credential for the SMS ingestion webhook."));
    }

    @Bean
    public OperationCustomizer documentGatewayAndErrorResponses() {
        return (operation, handlerMethod) -> {
            if (operation.getParameters() != null) {
                operation.getParameters().removeIf(parameter ->
                        RequestHeaders.AUTHENTICATED_USER.equalsIgnoreCase(parameter.getName()));
            }
            if (operation.getResponses() == null) {
                operation.setResponses(new ApiResponses());
            }
            operation.getResponses()
                    .addApiResponse("400", serviceError("Invalid request or validation failed."))
                    .addApiResponse("401", new ApiResponse().description("Authentication failed at the API gateway."))
                    .addApiResponse("429", new ApiResponse().description("The API gateway rate limit was exceeded."))
                    .addApiResponse("500", serviceError("An unexpected service error occurred."));
            if (List.of(handlerMethod.getMethodParameters()).stream()
                    .anyMatch(parameter -> parameter.hasParameterAnnotation(PathVariable.class))) {
                operation.getResponses().addApiResponse("404", serviceError("The requested resource was not found."));
            }
            if (isWriteOperation(handlerMethod.getMethod())) {
                operation.getResponses().addApiResponse("409", serviceError("The operation conflicts with existing data."));
            }
            return operation;
        };
    }

    private static boolean isWriteOperation(Method method) {
        return method.isAnnotationPresent(PostMapping.class)
                || method.isAnnotationPresent(PutMapping.class)
                || method.isAnnotationPresent(DeleteMapping.class);
    }

    private static ApiResponse serviceError(String description) {
        Schema<?> schema = new ObjectSchema()
                .addProperty("timestamp", new StringSchema().format("date-time"))
                .addProperty("status", new IntegerSchema())
                .addProperty("message", new StringSchema())
                .addProperty("details", new ObjectSchema().additionalProperties(new StringSchema()));
        return new ApiResponse()
                .description(description)
                .content(new Content().addMediaType("application/json", new MediaType().schema(schema)));
    }
}
