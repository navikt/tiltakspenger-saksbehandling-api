package no.nav.tiltakspenger.saksbehandling.meldekort.infra.route

import io.ktor.server.routing.Route
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditService
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangskontrollService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.AngreMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.AvbrytMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.ForhåndsvisBrevMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.GjenopptaMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.IverksettMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.LeggTilbakeMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.MottaBrukerutfyltMeldekortService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.OppdaterMeldekortbehandlingForBeslutterService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.OppdaterMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.OpprettMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.OvertaMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.SendMeldekortbehandlingTilBeslutterService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.SettMeldekortAkkumulatorService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.SettMeldekortbehandlingPåVentService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.TaMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.UnderkjennMeldekortbehandlingService
import java.time.Clock

fun Route.meldekortRoutes(
    opprettMeldekortbehandlingService: OpprettMeldekortbehandlingService,
    iverksettMeldekortbehandlingService: IverksettMeldekortbehandlingService,
    oppdaterMeldekortbehandlingService: OppdaterMeldekortbehandlingService,
    auditService: AuditService,
    mottaBrukerutfyltMeldekortService: MottaBrukerutfyltMeldekortService,
    underkjennMeldekortbehandlingService: UnderkjennMeldekortbehandlingService,
    overtaMeldekortbehandlingService: OvertaMeldekortbehandlingService,
    taMeldekortbehandlingService: TaMeldekortbehandlingService,
    leggTilbakeMeldekortbehandlingService: LeggTilbakeMeldekortbehandlingService,
    sendMeldekortbehandlingTilBeslutterService: SendMeldekortbehandlingTilBeslutterService,
    avbrytMeldekortbehandlingService: AvbrytMeldekortbehandlingService,
    settMeldekortbehandlingPåVentService: SettMeldekortbehandlingPåVentService,
    settMeldekortAkkumulatorService: SettMeldekortAkkumulatorService,
    gjenopptaMeldekortbehandlingService: GjenopptaMeldekortbehandlingService,
    angreMeldekortbehandlingService: AngreMeldekortbehandlingService,
    clock: Clock,
    tilgangskontrollService: TilgangskontrollService,
    forhåndsvisBrevMeldekortbehandlingService: ForhåndsvisBrevMeldekortbehandlingService,
    oppdaterMeldekortbehandlingForBeslutterService: OppdaterMeldekortbehandlingForBeslutterService,
) {
    iverksettMeldekortRoute(iverksettMeldekortbehandlingService, auditService, clock, tilgangskontrollService)
    sendMeldekortTilBeslutningRoute(
        sendMeldekortbehandlingTilBeslutterService,
        auditService,
        clock,
        tilgangskontrollService,
    )
    oppdaterMeldekortbehandlingRoute(oppdaterMeldekortbehandlingService, auditService, clock, tilgangskontrollService)
    opprettMeldekortbehandlingRoute(opprettMeldekortbehandlingService, auditService, tilgangskontrollService)
    opprettMeldekortbehandlingerRoute(opprettMeldekortbehandlingService, auditService, tilgangskontrollService)
    overtaMeldekortbehandlingRoute(overtaMeldekortbehandlingService, auditService, tilgangskontrollService, clock)
    mottaMeldekortRoute(mottaBrukerutfyltMeldekortService)
    taMeldekortbehandlingRoute(auditService, taMeldekortbehandlingService, tilgangskontrollService, clock)
    taMeldekortbehandlingerRoute(auditService, taMeldekortbehandlingService, tilgangskontrollService)
    underkjennMeldekortbehandlingRoute(
        underkjennMeldekortbehandlingService,
        auditService,
        tilgangskontrollService,
        clock,
    )
    oppdaterMeldekortbehandlingForBeslutterRoute(
        oppdaterMeldekortbehandlingForBeslutterService,
        auditService,
        tilgangskontrollService,
        clock,
    )
    leggTilbakeMeldekortbehandlingRoute(
        auditService,
        leggTilbakeMeldekortbehandlingService,
        tilgangskontrollService,
        clock,
    )
    avbrytMeldekortbehandlingRoute(auditService, avbrytMeldekortbehandlingService, tilgangskontrollService, clock)
    settMeldekortbehandlingPåVentRoute(
        auditService,
        settMeldekortbehandlingPåVentService,
        tilgangskontrollService,
        clock,
    )
    settMeldekortAkkumulatorRoute(auditService, settMeldekortAkkumulatorService, tilgangskontrollService, clock)
    gjenopptaMeldekortbehandlingRoute(auditService, gjenopptaMeldekortbehandlingService, tilgangskontrollService, clock)
    angreMeldekortbehandlingRoute(auditService, angreMeldekortbehandlingService, tilgangskontrollService, clock)
    forhåndsvisBrevMeldekortbehandlingRoute(
        forhåndsvisBrevMeldekortbehandlingService,
        auditService,
        tilgangskontrollService,
    )
}
