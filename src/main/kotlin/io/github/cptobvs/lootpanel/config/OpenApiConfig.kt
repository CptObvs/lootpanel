package io.github.cptobvs.lootpanel.config

import io.swagger.v3.core.jackson.ModelResolver
import io.swagger.v3.core.util.Json
import io.swagger.v3.oas.annotations.OpenAPIDefinition
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType
import io.swagger.v3.oas.annotations.security.OAuthFlow
import io.swagger.v3.oas.annotations.security.OAuthFlows
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.security.SecurityScheme
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.info.Info
import io.swagger.v3.oas.models.media.Schema
import io.swagger.v3.oas.models.servers.Server
import org.springdoc.core.customizers.OpenApiCustomizer
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.info.BuildProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import tools.jackson.databind.PropertyNamingStrategies

private const val LOGIN = "login"

@Configuration
@OpenAPIDefinition(security = [SecurityRequirement(name = LOGIN)])
@SecurityScheme(
    name = LOGIN,
    type = SecuritySchemeType.OAUTH2,
    flows = OAuthFlows(password = OAuthFlow(tokenUrl = "auth/token")),
)
class OpenApiConfig {
    @Bean
    fun openApi(
        build: BuildProperties,
        @Value("\${server.servlet.context-path}") contextPath: String,
    ): OpenAPI =
        OpenAPI()
            .info(Info().title("LootPanel").version(build.version))
            .addServersItem(Server().url(contextPath))

    /** The specification has to use the same property names as the API. */
    @Bean
    fun modelResolver(): ModelResolver {
        ModelResolver.enumsAsRef = true
        return ModelResolver(Json.configure { it.propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE) })
    }

    /** Responses always contain all properties, some of them as null. By default, those would be optional instead. */
    @Bean
    fun nullableProperties() = OpenApiCustomizer { api ->
        api.components.schemas.filterKeys { name -> !name.endsWith(REQUEST_SUFFIX) }.values.forEach { schema ->
            val nullable = schema.properties.orEmpty() - schema.required.orEmpty().toSet()
            schema.properties?.putAll(nullable.mapValues { (_, type) -> Schema<Any>().anyOf(listOf(type, nullType())) })
            nullable.keys.forEach(schema::addRequiredItem)
        }
    }

    private fun nullType() = Schema<Any>().types(setOf("null"))

    private companion object {
        const val REQUEST_SUFFIX = "Request"
    }
}
