package no.nav.tiltakspenger.saksbehandling.dev

import io.ktor.server.routing.Route
import no.nav.tiltakspenger.saksbehandling.dev.behandling.infra.route.simulering.utviklingstilgangForSimulering
import no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.oppdragstilstand.hentOppdragstilstandRoute
import no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.saksoppslag.utviklingstilgangForSaksoppslag
import no.nav.tiltakspenger.saksbehandling.dev.utbetaling.infra.route.utbetaldataRoute
import no.nav.tiltakspenger.saksbehandling.dev.utbetaling.service.UtbetaldataService
import no.nav.tiltakspenger.saksbehandling.infra.setup.ApplicationContext
import no.nav.tiltakspenger.saksbehandling.startIMiljø

val registrerUtviklingsruter: Route.(ApplicationContext) -> Unit = { context ->
    hentOppdragstilstandRoute(
        sakService = context.sakContext.sakService,
        utbetalingRepo = context.utbetalingContext.utbetalingRepo,
        auditService = context.personContext.auditService,
        tilgangskontrollService = context.tilgangskontrollService,
        tillatMaskintoken = true,
    )
    utbetaldataRoute(
        service = UtbetaldataService(
            sakService = context.sakContext.sakService,
            auditService = context.personContext.auditService,
            personService = context.personContext.personService,
            utbetalingsoversiktklient = context.utbetalingContext.utbetalingsoversiktklient,
            tilgangskontrollService = context.tilgangskontrollService,
        ),
        clock = context.clock,
    )
}

/** Inngangspunkt for utviklingsimaget. */
fun main() {
    startDevApp(System.getenv("NAIS_CLUSTER_NAME")) {
        startIMiljø(
            opprettSaksoppslagstilgang = ::utviklingstilgangForSaksoppslag,
            opprettSimuleringstilgang = ::utviklingstilgangForSimulering,
            tilleggsruter = registrerUtviklingsruter,
        )
    }
}

/**
 * Utviklingsimaget starter bare i dev-gcp, så det avviser blant annet prod før noe bruker `Configuration`.
 * [startApp] er et eget argument slik at sperren kan testes uten å starte serveren.
 */
fun startDevApp(cluster: String?, startApp: () -> Unit) {
    check(cluster == DevConfigProvider.CLUSTER) {
        "Utviklingsimaget kan bare starte i ${DevConfigProvider.CLUSTER}, men NAIS_CLUSTER_NAME er $cluster."
    }
    startApp()
}
