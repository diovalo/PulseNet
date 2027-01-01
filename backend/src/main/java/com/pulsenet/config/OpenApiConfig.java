package com.pulsenet.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class OpenApiConfig {

  private static final String BEARER = "bearerAuth";

  @Bean
  OpenAPI pulseNetOpenApi() {
    return new OpenAPI()
        .info(
            new Info()
                .title("PulseNet API")
                .version("v1")
                .description(
                    """
                    REST API of the PulseNet social network.

                    **Authentication** - `POST /auth/login` returns a short-lived JWT access token \
                    in the body and sets a rotating refresh token as an HttpOnly cookie. Send the \
                    access token as `Authorization: Bearer <token>`. The cookie-authenticated \
                    endpoints (`/auth/refresh`, `/auth/logout`) also need the header \
                    `X-PulseNet-Client: web`.

                    **Pagination** - list endpoints return `{items, nextCursor}`. Pass `nextCursor` \
                    back as `cursor`; `null` means the end was reached. `limit` is 1-50, default 20.

                    **Errors** - RFC 9457 `application/problem+json` with a stable `code`, the \
                    `correlationId` of the request and, for validation failures, field `errors`.
                    """))
        .addSecurityItem(new SecurityRequirement().addList(BEARER))
        .components(
            new Components()
                .addSecuritySchemes(
                    BEARER,
                    new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")));
  }
}
