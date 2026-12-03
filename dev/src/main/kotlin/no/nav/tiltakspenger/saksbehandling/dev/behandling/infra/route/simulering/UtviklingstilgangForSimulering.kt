package no.nav.tiltakspenger.saksbehandling.dev.behandling.infra.route.simulering

import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangskontrollService
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.Simuleringsaktør
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.Simuleringstilgang
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.saksbehandlertilgangForSimulering
import no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.maskinoppslag.erVerifisertMaskin
import no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.maskinoppslag.testaktør

fun utviklingstilgangForSimulering(
    tilgangskontrollService: TilgangskontrollService,
): Simuleringstilgang {
    val saksbehandlertilgang = saksbehandlertilgangForSimulering(
        tilgangskontrollService = tilgangskontrollService,
    )
    return tilgang@{
        if (!erVerifisertMaskin()) {
            return@tilgang saksbehandlertilgang()
        }
        val testaktør = testaktør() ?: return@tilgang null
        Simuleringsaktør(saksbehandler = testaktør, auditident = testaktør.klientId, krevPersontilgang = {})
    }
}
