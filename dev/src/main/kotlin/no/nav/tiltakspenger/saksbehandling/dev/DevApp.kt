package no.nav.tiltakspenger.saksbehandling.dev

import io.ktor.server.routing.Route
import no.nav.tiltakspenger.libs.tid.zoneIdOslo
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditService
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangskontrollService
import no.nav.tiltakspenger.saksbehandling.behandling.service.person.PersonService
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.maskinoppslag.UtviklingstilgangService
import no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.oppdragstilstand.hentOppdragstilstandRoute
import no.nav.tiltakspenger.saksbehandling.dev.utbetaling.infra.route.utbetaldataRoute
import no.nav.tiltakspenger.saksbehandling.dev.utbetaling.service.UtbetaldataService
import no.nav.tiltakspenger.saksbehandling.forberedMiljø
import no.nav.tiltakspenger.saksbehandling.infra.route.Tilleggsruter
import no.nav.tiltakspenger.saksbehandling.miljøkontekst
import no.nav.tiltakspenger.saksbehandling.start
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.UtbetalingRepo
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.utbetalingsoversikt.Utbetalingsoversiktklient
import java.time.Clock

/** Inngangspunkt for utviklingsimaget. */
fun main() {
    startDevApp(System.getenv("NAIS_CLUSTER_NAME")) {
        val log = forberedMiljø()
        val clock = Clock.system(zoneIdOslo)
        val kontekst = miljøkontekst(clock)
        start(
            log = log,
            clock = clock,
            applicationContext = kontekst,
            rutetilgangService = UtviklingstilgangService(
                saksbehandlertilgang = kontekst.saksbehandlertilgangService,
                auditService = kontekst.personContext.auditService,
                clock = clock,
                entraProxyClient = kontekst.personContext.entraProxyClient,
                sakService = kontekst.sakContext.sakService,
            ),
            tilleggsruter = Utviklingsruter(
                sakService = kontekst.sakContext.sakService,
                utbetalingRepo = kontekst.utbetalingContext.utbetalingRepo,
                auditService = kontekst.personContext.auditService,
                tilgangskontrollService = kontekst.tilgangskontrollService,
                personService = kontekst.personContext.personService,
                utbetalingsoversiktklient = kontekst.utbetalingContext.utbetalingsoversiktklient,
                clock = clock,
            ),
        )
    }
}

/** Rutene som bare finnes i utviklingsimaget. */
class Utviklingsruter(
    private val sakService: SakService,
    private val utbetalingRepo: UtbetalingRepo,
    private val auditService: AuditService,
    private val tilgangskontrollService: TilgangskontrollService,
    private val personService: PersonService,
    private val utbetalingsoversiktklient: Utbetalingsoversiktklient,
    private val clock: Clock,
) : Tilleggsruter {
    override fun registrer(route: Route) {
        route.hentOppdragstilstandRoute(
            sakService = sakService,
            utbetalingRepo = utbetalingRepo,
            auditService = auditService,
            tilgangskontrollService = tilgangskontrollService,
            tillatMaskintoken = true,
        )
        route.utbetaldataRoute(
            service = UtbetaldataService(
                sakService = sakService,
                auditService = auditService,
                personService = personService,
                utbetalingsoversiktklient = utbetalingsoversiktklient,
                tilgangskontrollService = tilgangskontrollService,
            ),
            clock = clock,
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
