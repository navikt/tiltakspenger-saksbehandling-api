package no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.maskinoppslag

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.ktor.common.ErrorJson
import no.nav.tiltakspenger.libs.texas.isSystembruker
import no.nav.tiltakspenger.saksbehandling.infra.route.verifisertAzurePrincipal

private val logger = KotlinLogging.logger {}

fun ApplicationCall.erVerifisertMaskin(): Boolean = isSystembruker(verifisertAzurePrincipal().claims)

/** Klient-ID-en til maskinen som kaller, eller 403 når tokenet mangler den. */
fun ApplicationCall.maskinensKlientId(): Either<Pair<HttpStatusCode, ErrorJson>, String> {
    val klientId = verifisertAzurePrincipal().claims["azp"] as? String
    if (klientId.isNullOrBlank()) {
        return (HttpStatusCode.Forbidden to ErrorJson(melding = "Oppslag krever maskintoken med klient-ID.", kode = "ingen_tilgang")).left()
    }
    return klientId.right()
}

fun loggMaskinoppslag(operasjon: String, klientId: String, testaktør: Saksbehandler? = null) {
    val testaktørtekst = testaktør?.let { ", testident=${it.navIdent}, roller=${it.roller.map { rolle -> rolle.name }}" }.orEmpty()
    logger.info { "Vellykket maskinoppslag: operasjon=$operasjon, klientId=$klientId$testaktørtekst" }
}
