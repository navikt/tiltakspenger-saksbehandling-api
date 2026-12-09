package no.nav.tiltakspenger.saksbehandling.behandling.infra.route

import io.ktor.server.routing.Route
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditService
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangskontrollService
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.brev.forhåndsvisVedtaksbrevRoute
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.iverksett.iverksettRammebehandlingRoute
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.underkjenn.underkjennRammebehandlingRoute
import no.nav.tiltakspenger.saksbehandling.behandling.service.OppdaterBeregningOgSimuleringRammebehandlingService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.AngreRammebehandlingService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.BehandleSøknadPåNyttService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.GjenopptaRammebehandlingService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.GjenåpneSøknadsbehandlingService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.HentTilbakeRammebehandlingService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.HentTiltaksdataService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.IverksettRammebehandlingService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.KonverterRevurderingService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.LeggTilbakeRammebehandlingService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.OppdaterRammebehandlingForBeslutterService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.OppdaterRammebehandlingService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.OppdaterSaksopplysningerService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.RammebehandlingService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.SendRammebehandlingTilBeslutningService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.SettRammebehandlingPåVentService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.StartRevurderingService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.TaRammebehandlingService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.brev.ForhåndsvisRammevedtaksbrevService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.overta.OvertaRammebehandlingService
import no.nav.tiltakspenger.saksbehandling.infra.route.RutetilgangService
import no.nav.tiltakspenger.saksbehandling.infra.setup.Configuration
import no.nav.tiltakspenger.saksbehandling.meldekort.service.OppdaterBeregningOgSimuleringMeldekortService
import java.time.Clock

fun Route.rammebehandlingRoutes(
    behandlingService: RammebehandlingService,
    auditService: AuditService,
    behandleSøknadPåNyttService: BehandleSøknadPåNyttService,
    oppdaterSaksopplysningerService: OppdaterSaksopplysningerService,
    hentTiltaksdataService: HentTiltaksdataService,
    iverksettRammebehandlingService: IverksettRammebehandlingService,
    sendBehandlingTilBeslutningService: SendRammebehandlingTilBeslutningService,
    forhåndsvisVedtaksbrevService: ForhåndsvisRammevedtaksbrevService,
    startRevurderingService: StartRevurderingService,
    konverterRevurderingService: KonverterRevurderingService,
    taRammebehandlingService: TaRammebehandlingService,
    angreRammebehandlingService: AngreRammebehandlingService,
    overtaBehandlingService: OvertaRammebehandlingService,
    leggTilbakeBehandlingService: LeggTilbakeRammebehandlingService,
    hentTilbakeRammebehandlingService: HentTilbakeRammebehandlingService,
    oppdaterBehandlingService: OppdaterRammebehandlingService,
    oppdaterRammebehandlingForBeslutterService: OppdaterRammebehandlingForBeslutterService,
    settBehandlingPåVentService: SettRammebehandlingPåVentService,
    gjenopptaBehandlingService: GjenopptaRammebehandlingService,
    gjenåpneSøknadsbehandlingService: GjenåpneSøknadsbehandlingService,
    oppdaterBeregningOgSimuleringRammebehandlingService: OppdaterBeregningOgSimuleringRammebehandlingService,
    oppdaterBeregningOgSimuleringMeldekortService: OppdaterBeregningOgSimuleringMeldekortService,
    tilgangskontrollService: TilgangskontrollService,
    rutetilgangService: RutetilgangService,
    clock: Clock,
    tillaterIdent: (Fnr) -> Boolean = Configuration::tillaterIdent,
) {
    behandleSøknadPåNyttRoute(behandleSøknadPåNyttService, auditService, tilgangskontrollService)
    oppdaterSaksopplysningerRoute(auditService, oppdaterSaksopplysningerService, tilgangskontrollService)
    hentTiltaksdataRoute(hentTiltaksdataService, auditService, tilgangskontrollService)
    iverksettRammebehandlingRoute(iverksettRammebehandlingService, auditService, tilgangskontrollService)
    sendRammebehandlingTilBeslutningRoute(sendBehandlingTilBeslutningService, auditService, tilgangskontrollService)
    forhåndsvisVedtaksbrevRoute(auditService, forhåndsvisVedtaksbrevService, tilgangskontrollService, tillaterIdent)
    startRevurderingRoute(startRevurderingService, auditService, tilgangskontrollService)
    konverterRevurderingRoute(konverterRevurderingService, auditService, tilgangskontrollService, clock)
    taRammebehandlingerRoute(auditService, taRammebehandlingService, tilgangskontrollService, clock)
    angreRammebehandlingRoute(auditService, angreRammebehandlingService, tilgangskontrollService, clock)
    underkjennRammebehandlingRoute(auditService, behandlingService, tilgangskontrollService)
    oppdaterRammebehandlingForBeslutterRoute(oppdaterRammebehandlingForBeslutterService, auditService, tilgangskontrollService)
    overtaRammebehandlingRoute(overtaBehandlingService, auditService, tilgangskontrollService, clock)
    leggTilbakeRammebehandlingRoute(auditService, leggTilbakeBehandlingService, tilgangskontrollService, clock)
    hentTilbakeRammebehandlingRoute(auditService, hentTilbakeRammebehandlingService, tilgangskontrollService, clock)
    oppdaterRammebehandlingRoute(oppdaterBehandlingService, auditService, tilgangskontrollService, tillaterIdent)
    settRammebehandlingPåVentRoute(auditService, settBehandlingPåVentService, tilgangskontrollService, clock)
    gjenopptaRammebehandling(auditService, gjenopptaBehandlingService, tilgangskontrollService, clock)
    gjenåpneSøknadsbehandlingRoute(gjenåpneSøknadsbehandlingService, auditService, tilgangskontrollService)
    oppdaterSimuleringRoute(
        oppdaterBeregningOgSimuleringRammebehandlingService,
        oppdaterBeregningOgSimuleringMeldekortService,
        auditService,
        rutetilgangService,
        clock,
    )
}
