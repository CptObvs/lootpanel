package io.github.cptobvs.lootpanel.ipguard

import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.body

data class Country(val country: String?, val countryCode: String?)

/** Asks ipwho.is where an address comes from. */
@Component
class CountryClient(builder: RestClient.Builder) {
    private val http = builder.baseUrl("https://ipwho.is").build()

    fun find(ipAddress: String): Country? = try {
        http.get().uri("/{ip}", ipAddress).retrieve().body<Country>()
    } catch (_: RestClientException) {
        null
    }
}
