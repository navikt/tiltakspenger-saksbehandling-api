package no.nav.tiltakspenger.saksbehandling.dev.utbetaling.infra.route

import arrow.core.Either
import arrow.core.raise.either
import arrow.core.raise.ensure
import io.ktor.http.HttpStatusCode
import io.ktor.server.routing.RoutingCall
import no.nav.tiltakspenger.libs.ktor.common.ErrorJson
import no.nav.tiltakspenger.libs.texas.saksbehandlerEllerAvvisning
import no.nav.tiltakspenger.saksbehandling.auth.infra.autoriserteBrukerroller
import no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.maskinoppslag.erVerifisertMaskin
import no.nav.tiltakspenger.saksbehandling.dev.utbetaling.service.UtbetaldataService
import no.nav.tiltakspenger.saksbehandling.infra.route.harPersoninnsyn
import no.nav.tiltakspenger.saksbehandling.infra.route.verifisertAzurePrincipal

/** Applikasjonsrollen i dev som gir et maskintoken lov til å hente utbetaldata. */
private const val HENT_UTBETALDATA = "hent_utbetaldata"

/**
 * Den som slår opp utbetaldata, eller statusen og feilmeldingen oppslaget skal avvises med.
 * Et maskintoken må ha klient-ID og rollen [HENT_UTBETALDATA] blant de verifiserte claimene.
 * Et maskintoken uten rollen avvises, og faller aldri tilbake på testident eller saksbehandlertilgang.
 * En saksbehandler må ha en rolle med personinnsyn, og persontilgangen kontrolleres når saken er funnet.
 */
fun RoutingCall.utbetaldataaktør(): Either<Pair<HttpStatusCode, ErrorJson>, UtbetaldataService.Aktør> = either {
    if (erVerifisertMaskin()) {
        val principal = verifisertAzurePrincipal()
        val klientId = principal.claims["azp"] as? String
        ensure(!klientId.isNullOrBlank()) {
            HttpStatusCode.Forbidden to ErrorJson(
                melding = "Applikasjonstokenet må ha en utfylt klient-ID som tekst i feltet azp. " +
                    "Hent et nytt Azure-applikasjonstoken for saksbehandlings-API-et.",
                kode = "ingen_tilgang",
            )
        }
        ensure(HENT_UTBETALDATA in principal.tilganger) {
            HttpStatusCode.Forbidden to ErrorJson(
                melding = "Applikasjonstokenet mangler rollen $HENT_UTBETALDATA.",
                kode = "mangler_rolle",
            )
        }
        return@either UtbetaldataService.Aktør.Applikasjon(klientId)
    }
    val saksbehandler = saksbehandlerEllerAvvisning(autoriserteBrukerroller()).bind()
    ensure(harPersoninnsyn(saksbehandler)) {
        HttpStatusCode.Forbidden to ErrorJson(melding = "Oppslaget krever en rolle med personinnsyn.", kode = "mangler_personinnsyn")
    }
    UtbetaldataService.Aktør.Saksbehandleraktør(saksbehandler, verifisertAzurePrincipal().token)
}
