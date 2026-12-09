package no.nav.tiltakspenger.saksbehandling.sak.infra.routes

import io.ktor.server.routing.Route
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditService
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangskontrollService
import no.nav.tiltakspenger.saksbehandling.behandling.service.avslutt.AvbrytSøknadOgBehandlingService
import no.nav.tiltakspenger.saksbehandling.behandling.service.person.PersonService
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.infra.route.RutetilgangService
import no.nav.tiltakspenger.saksbehandling.infra.setup.Configuration
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.saksoppslag.hentSakForSaksnummerRoute
import no.nav.tiltakspenger.saksbehandling.utbetaling.service.MigrerTilOppdragsversjon3Service
import java.time.Clock

const val SAK_PATH = "/sak"

fun Route.sakRoutes(
    sakService: SakService,
    rutetilgangService: RutetilgangService,
    auditService: AuditService,
    avbrytSøknadOgBehandlingService: AvbrytSøknadOgBehandlingService,
    clock: Clock,
    tilgangskontrollService: TilgangskontrollService,
    personService: PersonService,
    erProd: Boolean,
    migrerTilOppdragsversjon3Service: MigrerTilOppdragsversjon3Service,
    tillaterIdent: (Fnr) -> Boolean = Configuration::tillaterIdent,
) {
    søkFnrSaksnummerOgSakIdRoute(sakService, auditService, clock, tilgangskontrollService)
    hentSakForSaksnummerRoute(sakService, rutetilgangService)
    hentEllerOpprettSakSystembrukerRoute(sakService)
    hentEllerOpprettSakRoute(sakService, auditService, tilgangskontrollService, personService, erProd, tillaterIdent)
    toggleKanSendeHelgForMeldekortSakRoute(sakService, auditService, clock, tilgangskontrollService)
    migrerTilOppdragsversjon3Route(migrerTilOppdragsversjon3Service, auditService, tilgangskontrollService)
    // TODO jah: Denne føles litt malplassert.
    avbrytSøknadOgBehandling(auditService, avbrytSøknadOgBehandlingService, clock, tilgangskontrollService)
}
