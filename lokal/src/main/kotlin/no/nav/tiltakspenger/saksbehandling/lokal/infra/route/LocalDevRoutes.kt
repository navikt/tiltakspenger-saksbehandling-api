package no.nav.tiltakspenger.saksbehandling.lokal.infra.route

import io.ktor.server.routing.Route
import no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.oppdragstilstand.hentOppdragstilstandRoute
import no.nav.tiltakspenger.saksbehandling.infra.route.Tilleggsruter
import no.nav.tiltakspenger.saksbehandling.lokal.LocalApplicationContext
import no.nav.tiltakspenger.saksbehandling.lokal.behandling.infra.route.nyUbestemtRevurderingDevRoute
import no.nav.tiltakspenger.saksbehandling.lokal.dagpenger.infra.route.settDagpengeperioderDevRoute
import no.nav.tiltakspenger.saksbehandling.lokal.klage.infra.route.nyKlagehendelseDevRoute
import no.nav.tiltakspenger.saksbehandling.lokal.søknad.infra.route.nySøknadDevRoute
import no.nav.tiltakspenger.saksbehandling.lokal.tiltaksdeltakelse.infra.route.oppdaterTiltaksdeltakelseDevRoute

const val DEV_ROUTE = "/dev"

/** Rutene som bare finnes når appen kjører lokalt. */
class LokaleRuter(private val applicationContext: LocalApplicationContext) : Tilleggsruter {
    override fun registrer(route: Route) {
        route.hentOppdragstilstandRoute(
            sakService = applicationContext.sakContext.sakService,
            utbetalingRepo = applicationContext.utbetalingContext.utbetalingRepo,
            auditService = applicationContext.personContext.auditService,
            tilgangskontrollService = applicationContext.tilgangskontrollService,
        )
        route.nySøknadDevRoute(lokalSøknadService = applicationContext.lokalSøknadService)
        route.nyKlagehendelseDevRoute(lokalKabalHendelseService = applicationContext.lokalKabalHendelseService)
        route.oppdaterTiltaksdeltakelseDevRoute(lokalTiltaksdeltakelseService = applicationContext.lokalTiltaksdeltakelseService)
        route.nyUbestemtRevurderingDevRoute(
            sakService = applicationContext.sakContext.sakService,
            startRevurderingService = applicationContext.behandlingContext.startRevurderingService,
            clock = applicationContext.clock,
        )
        route.settDagpengeperioderDevRoute(
            sakRepo = applicationContext.sakContext.sakRepo,
            dagpengerFakeKlient = applicationContext.dagpengerKlient,
        )
    }
}
