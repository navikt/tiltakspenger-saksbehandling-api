package no.nav.tiltakspenger.saksbehandling.benk.infra.routes.dto

import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.sladdet
import no.nav.tiltakspenger.saksbehandling.infra.route.SladdetVerdi
import no.nav.tiltakspenger.saksbehandling.infra.route.skalSladdeFor

/**
 * Sladding av [BenkResponsMedTilgangDTO].
 * Hver rad i benken bærer fødselsnummeret til personen saken gjelder, og ventestatusen bærer saksbehandlers begrunnelse.
 * Begrunnelsen for en prioritering er også fritekst og sladdes, men det at raden er prioritert beholdes.
 * sakId og saksnummer sladdes også, så raden ikke kan kobles til en sak.
 * Antallene, statusene, beløpene, periodene og identene i benken er ikke identifiserende og beholdes.
 *
 * Rader saksbehandleren ikke har persontilgang til, sladdes allerede i `BenkRad.toDTO`.
 * Sladdingen her kommer i tillegg, og gjelder rollene som ikke skal se personopplysninger i det hele tatt.
 * [BenkMineResponsMedTilgangDTO] sladdes likt, seksjon for seksjon.
 * [BenkResponsUtenTilgangDTO] har ingenting å sladde.
 */

fun BenkResponsMedTilgangDTO.sladdet(): BenkResponsMedTilgangDTO = this.copy(
    oversikt = oversikt.sladdet(),
)

fun BenkMineResponsMedTilgangDTO.sladdet(): BenkMineResponsMedTilgangDTO = this.copy(
    seksjoner = seksjoner.mapValues { (_, oversikt) -> oversikt.sladdet() },
)

private fun BenkOversiktDTO.sladdet(): BenkOversiktDTO = this.copy(
    behandlinger = behandlinger.map { it.sladdet() },
)

/** Sladding fjerner muterende kommandoer, men endrer ikke radens tilgangsvurdering. */
fun BenkBehandlingDTO.sladdet(): BenkBehandlingDTO = when (this) {
    is BenkSøknadsbehandlingDTO -> this.copy(
        sakId = SladdetVerdi,
        saksnummer = SladdetVerdi,
        fnr = SladdetVerdi,
        ventestatus = ventestatus.sladdet(),
        prioritering = prioritering?.sladdet(),
        gyldigeKommandoer = emptyList(),
    )

    is BenkRevurderingDTO -> this.copy(
        sakId = SladdetVerdi,
        saksnummer = SladdetVerdi,
        fnr = SladdetVerdi,
        ventestatus = ventestatus.sladdet(),
        prioritering = prioritering?.sladdet(),
        gyldigeKommandoer = emptyList(),
    )

    is BenkMeldekortDTO -> this.copy(
        sakId = SladdetVerdi,
        saksnummer = SladdetVerdi,
        fnr = SladdetVerdi,
        ventestatus = ventestatus.sladdet(),
        prioritering = prioritering?.sladdet(),
        gyldigeKommandoer = emptyList(),
    )

    is BenkKlagebehandlingDTO -> this.copy(
        sakId = SladdetVerdi,
        saksnummer = SladdetVerdi,
        fnr = SladdetVerdi,
        ventestatus = ventestatus.sladdet(),
    )

    is BenkTilbakekrevingDTO -> this.copy(
        sakId = SladdetVerdi,
        saksnummer = SladdetVerdi,
        fnr = SladdetVerdi,
        ventestatus = ventestatus.sladdet(),
        gyldigeKommandoer = emptyList(),
    )
}

private fun BenkVentestatusDTO.sladdet(): BenkVentestatusDTO = this.copy(
    begrunnelse = SladdetVerdi,
)

fun BenkResponsMedTilgangDTO.sladdetFor(saksbehandler: Saksbehandler): BenkResponsMedTilgangDTO =
    if (skalSladdeFor(saksbehandler)) sladdet() else this

fun BenkMineResponsMedTilgangDTO.sladdetFor(saksbehandler: Saksbehandler): BenkMineResponsMedTilgangDTO =
    if (skalSladdeFor(saksbehandler)) sladdet() else this
