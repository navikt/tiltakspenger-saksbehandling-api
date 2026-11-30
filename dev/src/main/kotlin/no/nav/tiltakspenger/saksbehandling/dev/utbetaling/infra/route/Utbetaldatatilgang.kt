package no.nav.tiltakspenger.saksbehandling.dev.utbetaling.infra.route

import io.ktor.server.routing.RoutingCall
import no.nav.tiltakspenger.libs.ktor.common.respond403Forbidden
import no.nav.tiltakspenger.libs.texas.saksbehandler
import no.nav.tiltakspenger.saksbehandling.auth.infra.autoriserteBrukerroller
import no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.maskinoppslag.erVerifisertMaskin
import no.nav.tiltakspenger.saksbehandling.dev.utbetaling.service.UtbetaldataService
import no.nav.tiltakspenger.saksbehandling.infra.route.harPersoninnsyn
import no.nav.tiltakspenger.saksbehandling.infra.route.verifisertAzurePrincipal

/** Applikasjonsrollen i dev som gir et maskintoken lov til å hente utbetaldata. */
private const val HENT_UTBETALDATA = "hent_utbetaldata"

/**
 * Finner den som gjør oppslaget av utbetaldata, eller svarer med feil og returnerer null.
 * Et maskintoken må ha klient-ID og rollen [HENT_UTBETALDATA] blant de verifiserte claimene.
 * Et maskintoken uten rollen avvises, og faller aldri tilbake på testident eller saksbehandlertilgang.
 * En saksbehandler må ha en rolle med personinnsyn, og persontilgangen kontrolleres når saken er funnet.
 */
suspend fun RoutingCall.utbetaldataaktør(): UtbetaldataService.Aktør? {
    if (erVerifisertMaskin()) {
        val principal = verifisertAzurePrincipal()
        val klientId = principal.claims["azp"] as? String
        if (klientId.isNullOrBlank()) {
            respond403Forbidden(
                melding = "Applikasjonstokenet må ha en utfylt klient-ID som tekst i feltet azp. " +
                    "Hent et nytt Azure-applikasjonstoken for saksbehandlings-API-et.",
                kode = "ingen_tilgang",
            )
            return null
        }
        if (HENT_UTBETALDATA !in principal.tilganger) {
            respond403Forbidden(
                melding = "Applikasjonstokenet mangler rollen $HENT_UTBETALDATA.",
                kode = "mangler_rolle",
            )
            return null
        }
        return UtbetaldataService.Aktør.Applikasjon(klientId)
    }
    val saksbehandler = saksbehandler(autoriserteBrukerroller()) ?: return null
    if (!harPersoninnsyn(saksbehandler)) {
        respond403Forbidden(melding = "Oppslaget krever en rolle med personinnsyn.", kode = "mangler_personinnsyn")
        return null
    }
    return UtbetaldataService.Aktør.Saksbehandleraktør(saksbehandler, verifisertAzurePrincipal().token)
}
