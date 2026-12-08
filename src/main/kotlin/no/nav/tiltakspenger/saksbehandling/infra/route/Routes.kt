package no.nav.tiltakspenger.saksbehandling.infra.route

import io.ktor.server.auth.authenticate
import io.ktor.server.http.content.staticResources
import io.ktor.server.routing.Route
import no.nav.tiltakspenger.libs.ktor.common.oppstart.Readiness
import no.nav.tiltakspenger.libs.ktor.common.oppstart.healthRoutes
import no.nav.tiltakspenger.libs.texas.IdentityProvider
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.barnetillegg.hentBarnFraFolkeregisterRoute
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.rammebehandlingRoutes
import no.nav.tiltakspenger.saksbehandling.benk.infra.routes.hentBenkRoute
import no.nav.tiltakspenger.saksbehandling.infra.setup.ApplicationContext
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.klagebehandlingRoutes
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.meldekortRoutes
import no.nav.tiltakspenger.saksbehandling.person.infra.route.hentPersonRoute
import no.nav.tiltakspenger.saksbehandling.person.infra.route.hentPersonopplysningerBarnRoute
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.sakRoutes
import no.nav.tiltakspenger.saksbehandling.saksbehandler.route.meRoute
import no.nav.tiltakspenger.saksbehandling.søknad.infra.route.søknadRoutes
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.infra.route.tilbakekrevingRoutes
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.route.hentTiltakdeltakelserRoute

fun Route.routes(
    applicationContext: ApplicationContext,
    readiness: Readiness,
    rutetilgangService: RutetilgangService,
    tilleggsruter: Tilleggsruter? = null,
) {
    tilleggsruter?.registrer(this)
    healthRoutes { readiness.erKlar() }
    authenticate(IdentityProvider.AZUREAD.value) {
        meRoute()
        rammebehandlingRoutes(
            behandlingService = applicationContext.behandlingContext.rammebehandlingService,
            auditService = applicationContext.personContext.auditService,
            behandleSøknadPåNyttService = applicationContext.behandlingContext.behandleSøknadPåNyttService,
            oppdaterSaksopplysningerService = applicationContext.behandlingContext.oppdaterSaksopplysningerService,
            hentTiltaksdataService = applicationContext.behandlingContext.hentTiltaksdataService,
            iverksettRammebehandlingService = applicationContext.behandlingContext.iverksettRammebehandlingService,
            sendBehandlingTilBeslutningService = applicationContext.behandlingContext.sendRammebehandlingTilBeslutningService,
            forhåndsvisVedtaksbrevService = applicationContext.behandlingContext.forhåndsvisRammevedtaksbrevService,
            startRevurderingService = applicationContext.behandlingContext.startRevurderingService,
            konverterRevurderingService = applicationContext.behandlingContext.konverterRevurderingService,
            taRammebehandlingService = applicationContext.behandlingContext.taRammebehandlingService,
            angreRammebehandlingService = applicationContext.behandlingContext.angreRammebehandlingService,
            overtaBehandlingService = applicationContext.behandlingContext.overtaRammebehandlingService,
            leggTilbakeBehandlingService = applicationContext.behandlingContext.leggTilbakeRammebehandlingService,
            hentTilbakeRammebehandlingService = applicationContext.behandlingContext.hentTilbakeRammebehandlingService,
            oppdaterBehandlingService = applicationContext.behandlingContext.oppdaterRammebehandlingService,
            oppdaterRammebehandlingForBeslutterService = applicationContext.behandlingContext.oppdaterRammebehandlingForBeslutterService,
            settBehandlingPåVentService = applicationContext.behandlingContext.settRammebehandlingPåVentService,
            gjenopptaBehandlingService = applicationContext.behandlingContext.gjenopptaRammebehandlingService,
            gjenåpneSøknadsbehandlingService = applicationContext.gjenåpneSøknadsbehandlingContext.gjenåpneSøknadsbehandlingService,
            oppdaterBeregningOgSimuleringRammebehandlingService = applicationContext.behandlingContext.oppdaterBeregningOgSimuleringRammebehandlingService,
            oppdaterBeregningOgSimuleringMeldekortService = applicationContext.meldekortContext.oppdaterBeregningOgSimuleringMeldekortService,
            tilgangskontrollService = applicationContext.tilgangskontrollService,
            rutetilgangService = rutetilgangService,
            clock = applicationContext.clock,
            tillaterIdent = applicationContext.tillaterIdent,
        )
        klagebehandlingRoutes(
            opprettKlagebehandlingService = applicationContext.klagebehandlingContext.opprettKlagebehandlingService,
            oppdaterKlagebehandlingFormkravService = applicationContext.klagebehandlingContext.oppdaterKlagebehandlingFormkravService,
            avbrytKlagebehandlingService = applicationContext.klagebehandlingContext.avbrytKlagebehandlingService,
            forhåndsvisBrevKlagebehandlingService = applicationContext.klagebehandlingContext.forhåndsvisBrevKlagebehandlingService,
            oppdaterKlagebehandlingTekstTilBrevService = applicationContext.klagebehandlingContext.oppdaterKlagebehandlingTekstTilBrevService,
            auditService = applicationContext.personContext.auditService,
            tilgangskontrollService = applicationContext.tilgangskontrollService,
            iverksettAvvistKlagebehandlingService = applicationContext.klagebehandlingContext.iverksettAvvistKlagebehandlingService,
            vurderKlagebehandlingService = applicationContext.klagebehandlingContext.vurderKlagebehandlingService,
            opprettBehandlingForKlageService = applicationContext.klagebehandlingContext.opprettBehandlingForKlageService,
            overtaKlagebehandlingService = applicationContext.klagebehandlingContext.overtaKlagebehandlingService,
            taKlagebehandlingService = applicationContext.klagebehandlingContext.taKlagebehandlingService,
            leggTilbakeKlagebehandlingService = applicationContext.klagebehandlingContext.leggTilbakeKlagebehandlingService,
            settKlagebehandlingPåVentService = applicationContext.klagebehandlingContext.settKlagebehandlingPåVentService,
            gjenopptaKlagebehandlingService = applicationContext.klagebehandlingContext.gjenopptaKlagebehandlingService,
            opprettholdKlagebehandlingService = applicationContext.klagebehandlingContext.opprettholdKlagebehandlingService,
            ferdigstillKlagebehandlingService = applicationContext.klagebehandlingContext.ferdigstillKlagebehandlingService,
            visInnstillingsbrevKlagebehandlingService = applicationContext.klagebehandlingContext.visInnstillingsbrevKlagebehandlingService,
            sendForvaltningsmeldingKlagebehandlingService = applicationContext.klagebehandlingContext.sendForvaltningsmeldingKlagebehandlingService,
            forhåndsvisForvaltningsmeldingKlagebehandlingService = applicationContext.klagebehandlingContext.forhåndsvisForvaltningsmeldingKlagebehandlingService,
            clock = applicationContext.clock,
        )
        hentBenkRoute(
            benkService = applicationContext.benkContext.benkService,
        )
        hentPersonRoute(
            applicationContext.sakContext.sakService,
            applicationContext.personContext.auditService,
        )
        hentPersonopplysningerBarnRoute(
            applicationContext.sakContext.sakService,
            applicationContext.personContext.auditService,
        )
        hentBarnFraFolkeregisterRoute(
            sakService = applicationContext.sakContext.sakService,
            auditService = applicationContext.personContext.auditService,
            tilgangskontrollService = applicationContext.tilgangskontrollService,
        )
        sakRoutes(
            sakService = applicationContext.sakContext.sakService,
            rutetilgangService = rutetilgangService,
            auditService = applicationContext.personContext.auditService,
            avbrytSøknadOgBehandlingService = applicationContext.avbrytSøknadOgBehandlingContext.avsluttSøknadOgBehandlingService,
            clock = applicationContext.clock,
            tilgangskontrollService = applicationContext.tilgangskontrollService,
            personService = applicationContext.personContext.personService,
            erProd = applicationContext.erProd,
            migrerTilOppdragsversjon3Service = applicationContext.utbetalingContext.migrerTilOppdragsversjon3Service,
            tillaterIdent = applicationContext.tillaterIdent,
        )
        meldekortRoutes(
            iverksettMeldekortbehandlingService = applicationContext.meldekortContext.iverksettMeldekortbehandlingService,
            oppdaterMeldekortbehandlingService = applicationContext.meldekortContext.oppdaterMeldekortbehandlingService,
            opprettMeldekortbehandlingService = applicationContext.meldekortContext.opprettMeldekortbehandlingService,
            auditService = applicationContext.personContext.auditService,
            mottaBrukerutfyltMeldekortService = applicationContext.mottaBrukerutfyltMeldekortService,
            underkjennMeldekortbehandlingService = applicationContext.meldekortContext.underkjennMeldekortbehandlingService,
            overtaMeldekortbehandlingService = applicationContext.meldekortContext.overtaMeldekortbehandlingService,
            taMeldekortbehandlingService = applicationContext.meldekortContext.taMeldekortbehandlingService,
            leggTilbakeMeldekortbehandlingService = applicationContext.meldekortContext.leggTilbakeMeldekortbehandlingService,
            sendMeldekortbehandlingTilBeslutterService = applicationContext.meldekortContext.sendMeldekortbehandlingTilBeslutterService,
            avbrytMeldekortbehandlingService = applicationContext.meldekortContext.avbrytMeldekortbehandlingService,
            settMeldekortbehandlingPåVentService = applicationContext.meldekortContext.settMeldekortbehandlingPåVentService,
            settMeldekortAkkumulatorService = applicationContext.meldekortContext.settMeldekortAkkumulatorService,
            gjenopptaMeldekortbehandlingService = applicationContext.meldekortContext.gjenopptaMeldekortbehandlingService,
            angreMeldekortbehandlingService = applicationContext.meldekortContext.angreMeldekortbehandlingService,
            clock = applicationContext.clock,
            tilgangskontrollService = applicationContext.tilgangskontrollService,
            forhåndsvisBrevMeldekortbehandlingService = applicationContext.meldekortContext.forhåndsvisBrevMeldekortbehandlingService,
            oppdaterMeldekortbehandlingForBeslutterService = applicationContext.meldekortContext.oppdaterMeldekortbehandlingForBeslutterService,
        )
        søknadRoutes(
            auditService = applicationContext.personContext.auditService,
            tilgangskontrollService = applicationContext.tilgangskontrollService,
            startBehandlingAvManueltRegistrertSøknadService = applicationContext.søknadContext.startBehandlingAvManueltRegistrertSøknadService,
            søknadService = applicationContext.søknadContext.søknadService,
            sakService = applicationContext.sakContext.sakService,
            validerJournalpostService = applicationContext.søknadContext.validerJournalpostService,
            tiltaksdeltakerRepo = applicationContext.tiltakContext.tiltaksdeltakerRepo,
            clock = applicationContext.clock,
            tillaterIdent = applicationContext.tillaterIdent,
        )

        tilbakekrevingRoutes(
            auditService = applicationContext.personContext.auditService,
            tilbakekrevingBehandlingTildelingService = applicationContext.tilbakekrevingContext.tilbakekrevingBehandlingTildelingService,
            tilgangskontrollService = applicationContext.tilgangskontrollService,
            clock = applicationContext.clock,
        )

        hentTiltakdeltakelserRoute(
            tiltaksdeltakelseService = applicationContext.tiltakContext.tiltaksdeltakelseService,
            auditService = applicationContext.personContext.auditService,
        )
    }
    staticResources(
        remotePath = "/",
        basePackage = "static",
        index = "index.html",
        block = {
            default("index.html")
        },
    )
}
