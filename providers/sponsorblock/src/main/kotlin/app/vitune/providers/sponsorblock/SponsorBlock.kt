package app.vitune.providers.sponsorblock

import app.vitune.providers.utils.ProviderHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.accept
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

object SponsorBlock {
    internal val httpClient by lazy {
        ProviderHttp.ktorClient {
            install(ContentNegotiation) {
                json(
                    Json {
                        ignoreUnknownKeys = true
                    }
                )
            }

            defaultRequest {
                url("https://sponsor.ajay.app")

                accept(ContentType.Application.Json)
                contentType(ContentType.Application.Json)
            }

            expectSuccess = true
        }
    }
}
