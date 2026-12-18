package no.nav.tiltakspenger.saksbehandling.behandling.infra.setup

import no.nav.tiltakspenger.libs.persistering.domene.SessionFactory
import no.nav.tiltakspenger.libs.persistering.infra.PostgresSessionFactory
import no.nav.tiltakspenger.saksbehandling.arenavedtak.infra.TiltakspengerArenaClient
import no.nav.tiltakspenger.saksbehandling.behandling.domene.GenererVedtaksbrevForAvslagKlient
import no.nav.tiltakspenger.saksbehandling.behandling.domene.GenererVedtaksbrevForInnvilgelseKlient
import no.nav.tiltakspenger.saksbehandling.behandling.domene.GenererVedtaksbrevForOpphørKlient
import no.nav.tiltakspenger.saksbehandling.behandling.domene.GenererVedtaksbrevForStansKlient
import no.nav.tiltakspenger.saksbehandling.behandling.domene.JournalførRammevedtaksbrevKlient
import no.nav.tiltakspenger.saksbehandling.behandling.domene.OppgaveKlient
import no.nav.tiltakspenger.saksbehandling.behandling.domene.RammebehandlingRepo
import no.nav.tiltakspenger.saksbehandling.behandling.domene.RammevedtakRepo
import no.nav.tiltakspenger.saksbehandling.behandling.domene.SakRepo
import no.nav.tiltakspenger.saksbehandling.behandling.infra.jobb.DelautomatiskRevurderingJobb
import no.nav.tiltakspenger.saksbehandling.behandling.infra.jobb.DistribuerRammevedtaksbrevJobb
import no.nav.tiltakspenger.saksbehandling.behandling.infra.jobb.JournalførRammevedtaksbrevJobb
import no.nav.tiltakspenger.saksbehandling.behandling.infra.repo.RammebehandlingPostgresRepo
import no.nav.tiltakspenger.saksbehandling.behandling.service.OppdaterBeregningOgSimuleringRammebehandlingService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.AngreRammebehandlingService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.BehandleSøknadPåNyttService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.GjenopptaRammebehandlingService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.HentSaksopplysingerService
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
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.StartSøknadsbehandlingService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.TaRammebehandlingService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.brev.ForhåndsvisRammevedtaksbrevService
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.overta.OvertaRammebehandlingService
import no.nav.tiltakspenger.saksbehandling.behandling.service.delautomatiskbehandling.DelautomatiskBehandlingService
import no.nav.tiltakspenger.saksbehandling.behandling.service.delautomatiskbehandling.DelautomatiskForlengelseService
import no.nav.tiltakspenger.saksbehandling.behandling.service.delautomatiskbehandling.DelautomatiskOmgjøringService
import no.nav.tiltakspenger.saksbehandling.behandling.service.delautomatiskbehandling.DelautomatiskRevurderingSteg
import no.nav.tiltakspenger.saksbehandling.behandling.service.delautomatiskbehandling.DelautomatiskStansService
import no.nav.tiltakspenger.saksbehandling.behandling.service.person.PersonService
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.distribusjon.Dokumentdistribusjonsklient
import no.nav.tiltakspenger.saksbehandling.infra.setup.MdcKorrelasjon
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.BrukersMeldekortRepo
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortbehandlingRepo
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldeperiodeRepo
import no.nav.tiltakspenger.saksbehandling.oppfølgingsenhet.NavkontorService
import no.nav.tiltakspenger.saksbehandling.saksbehandler.NavIdentClient
import no.nav.tiltakspenger.saksbehandling.statistikk.StatistikkService
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerRepo
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.tiltakshistorikk.TiltakshistorikkRepo
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.TiltaksdeltakelseKlient
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.OppdatertTiltaksdeltakelseJobb
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.ØkonomisystemÅpningstider
import no.nav.tiltakspenger.saksbehandling.utbetaling.service.SimulerService
import no.nav.tiltakspenger.saksbehandling.vedtak.infra.repo.RammevedtakPostgresRepo
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.SokosUtbetaldataClient
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.UngSakKlient
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger.DagpengerKlient
import java.time.Clock

open class BehandlingOgVedtakContext(
    sessionFactory: SessionFactory,
    meldekortbehandlingRepo: MeldekortbehandlingRepo,
    brukersMeldekortRepo: BrukersMeldekortRepo,
    meldeperiodeRepo: MeldeperiodeRepo,
    statistikkService: StatistikkService,
    journalførRammevedtaksbrevKlient: JournalførRammevedtaksbrevKlient,
    genererVedtaksbrevForInnvilgelseKlient: GenererVedtaksbrevForInnvilgelseKlient,
    genererVedtaksbrevForAvslagKlient: GenererVedtaksbrevForAvslagKlient,
    genererVedtaksbrevForStansKlient: GenererVedtaksbrevForStansKlient,
    genererVedtaksbrevForOpphørKlient: GenererVedtaksbrevForOpphørKlient,
    personService: PersonService,
    dokumentdistribusjonsklient: Dokumentdistribusjonsklient,
    navIdentClient: NavIdentClient,
    sakService: SakService,
    tiltaksdeltakelseKlient: TiltaksdeltakelseKlient,
    clock: Clock,
    sokosUtbetaldataClient: SokosUtbetaldataClient,
    ungSakKlient: UngSakKlient,
    erProd: Boolean,
    navkontorService: NavkontorService,
    simulerService: SimulerService,
    økonomisystemÅpningstider: ØkonomisystemÅpningstider,
    oppgaveKlient: OppgaveKlient,
    tiltakspengerArenaClient: TiltakspengerArenaClient,
    dagpengerKlient: DagpengerKlient,
    tiltaksdeltakerRepo: TiltaksdeltakerRepo,
    tiltakshistorikkRepo: TiltakshistorikkRepo,
    sakRepo: SakRepo,
) {
    open val rammevedtakRepo: RammevedtakRepo by lazy { RammevedtakPostgresRepo(sessionFactory as PostgresSessionFactory) }
    open val rammebehandlingRepo: RammebehandlingRepo by lazy {
        RammebehandlingPostgresRepo(
            sessionFactory = sessionFactory as PostgresSessionFactory,
            clock = clock,
        )
    }
    val rammebehandlingService: RammebehandlingService by lazy {
        RammebehandlingService(
            rammebehandlingRepo = rammebehandlingRepo,
            sessionFactory = sessionFactory,
            clock = clock,
            sakService = sakService,
            statistikkService = statistikkService,
        )
    }
    val startSøknadsbehandlingService: StartSøknadsbehandlingService by lazy {
        StartSøknadsbehandlingService(
            sakService = sakService,
            sessionFactory = sessionFactory,
            rammebehandlingRepo = rammebehandlingRepo,
            statistikkService = statistikkService,
            hentSaksopplysingerService = hentSaksopplysingerService,
            clock = clock,
            oppgaveKlient = oppgaveKlient,
        )
    }
    val delautomatiskBehandlingService: DelautomatiskBehandlingService by lazy {
        DelautomatiskBehandlingService(
            rammebehandlingRepo = rammebehandlingRepo,
            statistikkService = statistikkService,
            sessionFactory = sessionFactory,
            sakService = sakService,
            navkontorService = navkontorService,
            simulerService = simulerService,
            clock = clock,
        )
    }
    private val delautomatiskRevurderingSteg: DelautomatiskRevurderingSteg by lazy {
        DelautomatiskRevurderingSteg(
            hentSaksopplysingerService = hentSaksopplysingerService,
            navkontorService = navkontorService,
            simulerService = simulerService,
            rammebehandlingRepo = rammebehandlingRepo,
            statistikkService = statistikkService,
            sessionFactory = sessionFactory,
            clock = clock,
        )
    }
    val delautomatiskStansService: DelautomatiskStansService by lazy {
        DelautomatiskStansService(
            sakService = sakService,
            steg = delautomatiskRevurderingSteg,
            clock = clock,
        )
    }
    val delautomatiskForlengelseService: DelautomatiskForlengelseService by lazy {
        DelautomatiskForlengelseService(
            sakService = sakService,
            steg = delautomatiskRevurderingSteg,
            clock = clock,
        )
    }
    val delautomatiskOmgjøringService: DelautomatiskOmgjøringService by lazy {
        DelautomatiskOmgjøringService(
            sakService = sakService,
            steg = delautomatiskRevurderingSteg,
            clock = clock,
        )
    }
    val behandleSøknadPåNyttService: BehandleSøknadPåNyttService by lazy {
        BehandleSøknadPåNyttService(
            sakService = sakService,
            sessionFactory = sessionFactory,
            clock = clock,
            rammebehandlingRepo = rammebehandlingRepo,
            hentSaksopplysingerService = hentSaksopplysingerService,
            statistikkService = statistikkService,
        )
    }
    val hentSaksopplysingerService: HentSaksopplysingerService by lazy {
        HentSaksopplysingerService(
            hentPersonopplysninger = personService::hentPersonopplysninger,
            hentNåværendeOgHistoriskeFnr = personService::hentNåværendeOgHistoriskeFnr,
            tiltaksdeltakelseKlient = tiltaksdeltakelseKlient,
            sokosUtbetaldataClient = sokosUtbetaldataClient,
            ungSakKlient = ungSakKlient,
            ungSakErPåslått = !erProd,
            clock = clock,
            tiltakspengerArenaClient = tiltakspengerArenaClient,
            dagpengerKlient = dagpengerKlient,
            dagpengerErPåslått = !erProd,
            tiltaksdeltakerRepo = tiltaksdeltakerRepo,
        )
    }
    val hentTiltaksdataService: HentTiltaksdataService by lazy {
        HentTiltaksdataService(
            rammebehandlingRepo = rammebehandlingRepo,
            personService = personService,
            tiltaksdeltakelseKlient = tiltaksdeltakelseKlient,
        )
    }
    val oppdaterSaksopplysningerService: OppdaterSaksopplysningerService by lazy {
        OppdaterSaksopplysningerService(
            sakService = sakService,
            rammebehandlingRepo = rammebehandlingRepo,
            hentSaksopplysingerService = hentSaksopplysingerService,
            clock = clock,
        )
    }
    val iverksettRammebehandlingService by lazy {
        IverksettRammebehandlingService(
            rammebehandlingRepo = rammebehandlingRepo,
            rammevedtakRepo = rammevedtakRepo,
            meldekortbehandlingRepo = meldekortbehandlingRepo,
            brukersMeldekortRepo = brukersMeldekortRepo,
            meldeperiodeRepo = meldeperiodeRepo,
            sessionFactory = sessionFactory,
            sakService = sakService,
            clock = clock,
            statistikkService = statistikkService,
            oppdaterBeregningOgSimuleringRammebehandlingService = oppdaterBeregningOgSimuleringRammebehandlingService,
        )
    }

    val sendRammebehandlingTilBeslutningService by lazy {
        SendRammebehandlingTilBeslutningService(
            sakService = sakService,
            rammebehandlingRepo = rammebehandlingRepo,
            oppdaterBeregningOgSimuleringRammebehandlingService = oppdaterBeregningOgSimuleringRammebehandlingService,
            clock = clock,
            sessionFactory = sessionFactory,
            statistikkService = statistikkService,
        )
    }
    val startRevurderingService: StartRevurderingService by lazy {
        StartRevurderingService(
            sakService = sakService,
            rammebehandlingRepo = rammebehandlingRepo,
            hentSaksopplysingerService = hentSaksopplysingerService,
            clock = clock,
            statistikkService = statistikkService,
            sessionFactory = sessionFactory,
        )
    }

    val journalførRammevedtaksbrevJobb by lazy {
        JournalførRammevedtaksbrevJobb(
            journalførRammevedtaksbrevKlient = journalførRammevedtaksbrevKlient,
            rammevedtakRepo = rammevedtakRepo,
            sakService = sakService,
            genererVedtaksbrevForInnvilgelseKlient = genererVedtaksbrevForInnvilgelseKlient,
            genererVedtaksbrevForAvslagKlient = genererVedtaksbrevForAvslagKlient,
            genererVedtaksbrevForStansKlient = genererVedtaksbrevForStansKlient,
            genererVedtaksbrevForOpphørKlient = genererVedtaksbrevForOpphørKlient,
            personService = personService,
            navIdentClient = navIdentClient,
            clock = clock,
            korrelasjon = MdcKorrelasjon(),
        )
    }

    val distribuerRammevedtaksbrevJobb by lazy {
        DistribuerRammevedtaksbrevJobb(
            dokumentdistribusjonsklient = dokumentdistribusjonsklient,
            rammevedtakRepo = rammevedtakRepo,
            clock = clock,
            korrelasjon = MdcKorrelasjon(),
        )
    }

    val forhåndsvisRammevedtaksbrevService by lazy {
        ForhåndsvisRammevedtaksbrevService(
            sakService = sakService,
            genererInnvilgelsesbrevClient = genererVedtaksbrevForInnvilgelseKlient,
            genererVedtaksbrevForAvslagKlient = genererVedtaksbrevForAvslagKlient,
            genererStansbrevClient = genererVedtaksbrevForStansKlient,
            genererOpphørbrevKlient = genererVedtaksbrevForOpphørKlient,
            personService = personService,
            navIdentClient = navIdentClient,
            clock = clock,
        )
    }

    val taRammebehandlingService by lazy {
        TaRammebehandlingService(
            behandlingService = rammebehandlingService,
            rammebehandlingRepo = rammebehandlingRepo,
            statistikkService = statistikkService,
            sessionFactory = sessionFactory,
            clock = clock,
        )
    }

    val angreRammebehandlingService by lazy {
        AngreRammebehandlingService(
            behandlingService = rammebehandlingService,
            rammebehandlingRepo = rammebehandlingRepo,
            sessionFactory = sessionFactory,
            statistikkService = statistikkService,
            clock = clock,
        )
    }

    val overtaRammebehandlingService by lazy {
        OvertaRammebehandlingService(
            rammebehandlingService = rammebehandlingService,
            rammebehandlingRepo = rammebehandlingRepo,
            clock = clock,
            statistikkService = statistikkService,
            sessionFactory = sessionFactory,
        )
    }

    val leggTilbakeRammebehandlingService by lazy {
        LeggTilbakeRammebehandlingService(
            behandlingService = rammebehandlingService,
            rammebehandlingRepo = rammebehandlingRepo,
            statistikkService = statistikkService,
            sessionFactory = sessionFactory,
            clock = clock,
        )
    }

    val hentTilbakeRammebehandlingService by lazy {
        HentTilbakeRammebehandlingService(
            rammebehandlingService = rammebehandlingService,
            rammebehandlingRepo = rammebehandlingRepo,
            sessionFactory = sessionFactory,
            statistikkService = statistikkService,
            clock = clock,
        )
    }

    val konverterRevurderingService by lazy {
        KonverterRevurderingService(
            sakService = sakService,
            rammebehandlingRepo = rammebehandlingRepo,
            sessionFactory = sessionFactory,
            statistikkService = statistikkService,
            clock = clock,
        )
    }

    val oppdaterRammebehandlingService by lazy {
        OppdaterRammebehandlingService(
            sakService = sakService,
            rammebehandlingRepo = rammebehandlingRepo,
            navkontorService = navkontorService,
            clock = clock,
            simulerService = simulerService,
            sessionFactory = sessionFactory,
        )
    }

    val settRammebehandlingPåVentService by lazy {
        SettRammebehandlingPåVentService(
            behandlingService = rammebehandlingService,
            clock = clock,
        )
    }

    val oppdaterRammebehandlingForBeslutterService by lazy {
        OppdaterRammebehandlingForBeslutterService(
            behandlingService = rammebehandlingService,
            rammebehandlingRepo = rammebehandlingRepo,
            clock = clock,
        )
    }

    val gjenopptaRammebehandlingService by lazy {
        GjenopptaRammebehandlingService(
            behandlingService = rammebehandlingService,
            hentSaksopplysingerService = hentSaksopplysingerService,
            clock = clock,
        )
    }

    val oppdaterBeregningOgSimuleringRammebehandlingService by lazy {
        OppdaterBeregningOgSimuleringRammebehandlingService(
            sakService = sakService,
            rammebehandlingRepo = rammebehandlingRepo,
            simulerService = simulerService,
            sessionFactory = sessionFactory,
            clock = clock,
        )
    }

    val delautomatiskRevurderingJobb by lazy {
        DelautomatiskRevurderingJobb(
            rammebehandlingRepo = rammebehandlingRepo,
            delautomatiskStansService = delautomatiskStansService,
            delautomatiskForlengelseService = delautomatiskForlengelseService,
            delautomatiskOmgjøringService = delautomatiskOmgjøringService,
            korrelasjon = MdcKorrelasjon(),
            økonomisystemÅpningstider = økonomisystemÅpningstider,
            clock = clock,
        )
    }

    val oppdatertTiltaksdeltakelseJobb by lazy {
        OppdatertTiltaksdeltakelseJobb(
            tiltaksdeltakerRepo = tiltaksdeltakerRepo,
            sakRepo = sakRepo,
            rammebehandlingRepo = rammebehandlingRepo,
            tiltaksdeltakelseKlient = tiltaksdeltakelseKlient,
            startRevurderingService = startRevurderingService,
            delautomatiskStansService = delautomatiskStansService,
            delautomatiskForlengelseService = delautomatiskForlengelseService,
            delautomatiskOmgjøringService = delautomatiskOmgjøringService,
            tiltakshistorikkRepo = tiltakshistorikkRepo,
            hentSaksopplysingerService = hentSaksopplysingerService,
            sessionFactory = sessionFactory,
            clock = clock,
            korrelasjon = MdcKorrelasjon(),
        )
    }
}
