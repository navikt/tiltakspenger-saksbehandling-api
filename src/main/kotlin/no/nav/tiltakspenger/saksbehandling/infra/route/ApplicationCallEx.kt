package no.nav.tiltakspenger.saksbehandling.infra.route

import arrow.core.Either
import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.auth.principal
import io.ktor.server.plugins.callid.callId
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.libs.ktor.common.ErrorJson
import no.nav.tiltakspenger.libs.ktor.common.withValidParam
import no.nav.tiltakspenger.libs.texas.InternalPrincipalMappingfeil
import no.nav.tiltakspenger.libs.texas.TexasPrincipalInternal
import no.nav.tiltakspenger.saksbehandling.auth.infra.autoriserteBrukerroller
import no.nav.tiltakspenger.saksbehandling.journalpost.DokumentInfoId
import no.nav.tiltakspenger.saksbehandling.klage.domene.KlagebehandlingId
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.domene.TilbakekrevingId

fun ApplicationCall.verifisertAzurePrincipal(): TexasPrincipalInternal =
    checkNotNull(principal<TexasPrincipalInternal>()) { "Ruten krever fullført Azure AD-autentisering." }

private val logger = KotlinLogging.logger {}

/**
 * Saksbehandleren bak kallet, eller statusen og feilmeldingen kallet skal avvises med.
 * Gjør det samme som `saksbehandler` i `tiltakspenger-libs`, men lar ruten svare.
 */
fun ApplicationCall.saksbehandlerEllerAvvisning(): Either<Pair<HttpStatusCode, ErrorJson>, Saksbehandler> =
    verifisertAzurePrincipal().toSaksbehandler(autoriserteBrukerroller()).mapLeft { it.tilStatusOgErrorJson() }

private fun InternalPrincipalMappingfeil.tilStatusOgErrorJson(): Pair<HttpStatusCode, ErrorJson> = when (this) {
    InternalPrincipalMappingfeil.IkkeSaksbehandler -> HttpStatusCode.Forbidden to ErrorJson(
        melding = "Brukeren er ikke en saksbehandler",
        kode = "ikke_saksbehandler",
    )

    InternalPrincipalMappingfeil.IngenRoller -> HttpStatusCode.Forbidden to ErrorJson(
        melding = "Saksbehandler må ha minst en autorisert rolle for å aksessere denne ressursen",
        kode = "mangler_rolle",
    )

    is InternalPrincipalMappingfeil.ManglerClaim -> {
        logger.warn { "Tokenet mangler claim: $claim" }
        HttpStatusCode.Forbidden to ErrorJson(melding = "Tokenet mangler claim: $claim", kode = "ugyldig_token")
    }

    InternalPrincipalMappingfeil.IkkeSystembruker -> {
        logger.warn { "Noe gikk galt ved mapping til saksbehandler" }
        HttpStatusCode.InternalServerError to ErrorJson(melding = "Noe gikk galt ved mapping til saksbehandler", kode = "ukjent_feil")
    }
}

fun ApplicationCall.correlationId(): CorrelationId {
    return this.callId?.let { CorrelationId(it) } ?: CorrelationId.generate()
}

suspend inline fun ApplicationCall.withSaksnummer(
    crossinline onRight: suspend (Saksnummer) -> Unit,
) {
    withValidParam(
        paramName = "saksnummer",
        parse = ::Saksnummer,
        errorMessage = "Ugyldig saksnummer",
        errorCode = "ugyldig_saksnummer",
        onSuccess = onRight,
    )
}

suspend inline fun ApplicationCall.withKlagebehandlingId(
    crossinline onRight: suspend (KlagebehandlingId) -> Unit,
) {
    withValidParam(
        paramName = "klagebehandlingId",
        parse = KlagebehandlingId::fromString,
        errorMessage = "Ugyldig klagebehandlingbehandling id",
        errorCode = "ugyldig_klagebehandling_id",
        onSuccess = onRight,
    )
}

suspend inline fun ApplicationCall.withTilbakekrevingId(
    crossinline onRight: suspend (TilbakekrevingId) -> Unit,
) {
    withValidParam(
        paramName = "tilbakekrevingId",
        parse = TilbakekrevingId::fromString,
        errorMessage = "Ugyldig tilbakekreving id",
        errorCode = "ugyldig_tilbakekreving_id",
        onSuccess = onRight,
    )
}

suspend inline fun ApplicationCall.withDokumentInfoId(
    crossinline onRight: suspend (DokumentInfoId) -> Unit,
) {
    withValidParam(
        paramName = "dokumentInfoId",
        parse = { id -> DokumentInfoId(id) },
        errorMessage = "Ugyldig dokumentInfoId id",
        errorCode = "ugyldig_dokumentInfoId_id",
        onSuccess = onRight,
    )
}
