package no.nav.tiltakspenger.saksbehandling.meldekort.infra.setup

import no.nav.tiltakspenger.libs.persistering.domene.SessionFactory
import no.nav.tiltakspenger.libs.persistering.infra.PostgresSessionFactory
import no.nav.tiltakspenger.libs.texas.client.TexasClient
import no.nav.tiltakspenger.libs.texas.client.TexasSystemTokenProvider
import no.nav.tiltakspenger.saksbehandling.behandling.domene.OppgaveKlient
import no.nav.tiltakspenger.saksbehandling.behandling.domene.SakRepo
import no.nav.tiltakspenger.saksbehandling.behandling.service.person.PersonService
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.infra.setup.Configuration
import no.nav.tiltakspenger.saksbehandling.infra.setup.MdcKorrelasjon
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.BrukersMeldekortRepo
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.GenererVedtaksbrevForMeldekortKlient
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortApiKlient
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortbehandlingRepo
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldeperiodeRepo
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.http.MeldekortApiHttpClient
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.jobb.AutomatiskMeldekortbehandlingJobb
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.jobb.SendTilMeldekortApiJobb
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.repo.BrukersMeldekortPostgresRepo
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.repo.MeldekortbehandlingPostgresRepo
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.repo.MeldeperiodePostgresRepo
import no.nav.tiltakspenger.saksbehandling.meldekort.service.AngreMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.AvbrytMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.ForhåndsvisBrevMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.GjenopptaMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.IverksettMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.LeggTilbakeMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.OppdaterBeregningOgSimuleringMeldekortService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.OppdaterMeldekortbehandlingForBeslutterService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.OppdaterMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.OpprettMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.OvertaMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.SendMeldekortbehandlingTilBeslutterService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.SettMeldekortAkkumulatorService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.SettMeldekortbehandlingPåVentService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.TaMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.meldekort.service.UnderkjennMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.oppfølgingsenhet.NavkontorService
import no.nav.tiltakspenger.saksbehandling.saksbehandler.NavIdentClient
import no.nav.tiltakspenger.saksbehandling.statistikk.StatistikkService
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.MeldekortvedtakRepo
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.UtbetalingRepo
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.repo.UtbetalingPostgresRepo
import no.nav.tiltakspenger.saksbehandling.utbetaling.service.SimulerService
import java.time.Clock

/**
 * Åpen så den kan overstyres i test
 */
open class MeldekortContext(
    sessionFactory: SessionFactory,
    sakService: SakService,
    meldekortvedtakRepo: MeldekortvedtakRepo,
    texasClient: TexasClient,
    navkontorService: NavkontorService,
    oppgaveKlient: OppgaveKlient,
    sakRepo: SakRepo,
    clock: Clock,
    simulerService: SimulerService,
    statistikkService: StatistikkService,
    genererVedtaksbrevForMeldekortKlient: GenererVedtaksbrevForMeldekortKlient,
    navIdentClient: NavIdentClient,
    personService: PersonService,
) {
    open val meldekortbehandlingRepo: MeldekortbehandlingRepo by lazy {
        MeldekortbehandlingPostgresRepo(
            sessionFactory = sessionFactory as PostgresSessionFactory,
        )
    }
    open val meldeperiodeRepo: MeldeperiodeRepo by lazy {
        MeldeperiodePostgresRepo(
            sessionFactory = sessionFactory as PostgresSessionFactory,
        )
    }
    open val brukersMeldekortRepo: BrukersMeldekortRepo by lazy {
        BrukersMeldekortPostgresRepo(
            sessionFactory = sessionFactory as PostgresSessionFactory,
        )
    }
    open val utbetalingRepo: UtbetalingRepo by lazy {
        UtbetalingPostgresRepo(
            sessionFactory = sessionFactory as PostgresSessionFactory,
        )
    }

    val oppdaterBeregningOgSimuleringMeldekortService by lazy {
        OppdaterBeregningOgSimuleringMeldekortService(
            sakService = sakService,
            meldekortbehandlingRepo = meldekortbehandlingRepo,
            simulerService = simulerService,
            sessionFactory = sessionFactory,
            clock = clock,
        )
    }

    val iverksettMeldekortbehandlingService by lazy {
        IverksettMeldekortbehandlingService(
            oppdaterBeregningOgSimuleringMeldekortService = oppdaterBeregningOgSimuleringMeldekortService,
            meldekortbehandlingRepo = meldekortbehandlingRepo,
            brukersMeldekortRepo = brukersMeldekortRepo,
            meldeperiodeRepo = meldeperiodeRepo,
            sessionFactory = sessionFactory,
            sakService = sakService,
            meldekortvedtakRepo = meldekortvedtakRepo,
            utbetalingRepo = utbetalingRepo,
            clock = clock,
            statistikkService = statistikkService,
        )
    }
    val oppdaterMeldekortbehandlingService by lazy {
        OppdaterMeldekortbehandlingService(
            meldekortbehandlingRepo = meldekortbehandlingRepo,
            sakService = sakService,
            simulerService = simulerService,
            sessionFactory = sessionFactory,
        )
    }
    val opprettMeldekortbehandlingService by lazy {
        OpprettMeldekortbehandlingService(
            meldekortbehandlingRepo = meldekortbehandlingRepo,
            sakService = sakService,
            navkontorService = navkontorService,
            sessionFactory = sessionFactory,
            clock = clock,
            statistikkService = statistikkService,
        )
    }
    val automatiskMeldekortbehandlingJobb by lazy {
        AutomatiskMeldekortbehandlingJobb(
            brukersMeldekortRepo = brukersMeldekortRepo,
            meldekortbehandlingRepo = meldekortbehandlingRepo,
            sakRepo = sakRepo,
            meldekortvedtakRepo = meldekortvedtakRepo,
            navkontorService = navkontorService,
            sessionFactory = sessionFactory,
            simulerService = simulerService,
            sakService = sakService,
            oppgaveKlient = oppgaveKlient,
            statistikkService = statistikkService,
            korrelasjon = MdcKorrelasjon(),
            clock = clock,
        )
    }

    open val meldekortApiHttpClient: MeldekortApiKlient by lazy {
        MeldekortApiHttpClient(
            baseUrl = Configuration.meldekortApiUrl,
            clock = clock,
            authTokenProvider = TexasSystemTokenProvider(
                texasClient = texasClient,
                audienceTarget = Configuration.meldekortApiScope,
            ),
        )
    }
    val sendTilMeldekortApiJobb by lazy {
        SendTilMeldekortApiJobb(
            sakRepo = sakRepo,
            meldekortApiHttpClient = meldekortApiHttpClient,
        )
    }

    val underkjennMeldekortbehandlingService by lazy {
        UnderkjennMeldekortbehandlingService(
            meldekortbehandlingRepo = meldekortbehandlingRepo,
            clock = clock,
            sakService = sakService,
            sessionFactory = sessionFactory,
            statistikkService = statistikkService,
        )
    }

    val oppdaterMeldekortbehandlingForBeslutterService by lazy {
        OppdaterMeldekortbehandlingForBeslutterService(
            meldekortbehandlingRepo = meldekortbehandlingRepo,
            clock = clock,
            sakService = sakService,
        )
    }

    val overtaMeldekortbehandlingService by lazy {
        OvertaMeldekortbehandlingService(
            meldekortbehandlingRepo = meldekortbehandlingRepo,
            sakService = sakService,
            clock = clock,
            sessionFactory = sessionFactory,
            statistikkService = statistikkService,
        )
    }

    val taMeldekortbehandlingService by lazy {
        TaMeldekortbehandlingService(
            meldekortbehandlingRepo = meldekortbehandlingRepo,
            sakService = sakService,
            clock = clock,
            sessionFactory = sessionFactory,
            statistikkService = statistikkService,
        )
    }

    val leggTilbakeMeldekortbehandlingService by lazy {
        LeggTilbakeMeldekortbehandlingService(
            meldekortbehandlingRepo = meldekortbehandlingRepo,
            sakService = sakService,
            clock = clock,
            sessionFactory = sessionFactory,
            statistikkService = statistikkService,
        )
    }

    val sendMeldekortbehandlingTilBeslutterService by lazy {
        SendMeldekortbehandlingTilBeslutterService(
            meldekortbehandlingRepo = meldekortbehandlingRepo,
            sakService = sakService,
            oppdaterBeregningOgSimuleringMeldekortService = oppdaterBeregningOgSimuleringMeldekortService,
            erProd = Configuration.isProd(),
            sessionFactory = sessionFactory,
            statistikkService = statistikkService,
        )
    }

    val avbrytMeldekortbehandlingService by lazy {
        AvbrytMeldekortbehandlingService(
            meldekortbehandlingRepo = meldekortbehandlingRepo,
            brukersMeldekortRepo = brukersMeldekortRepo,
            sakService = sakService,
            clock = clock,
            sessionFactory = sessionFactory,
            statistikkService = statistikkService,
        )
    }

    val settMeldekortAkkumulatorService by lazy {
        SettMeldekortAkkumulatorService(
            meldekortbehandlingRepo = meldekortbehandlingRepo,
            sakService = sakService,
            sessionFactory = sessionFactory,
            clock = clock,
        )
    }

    val settMeldekortbehandlingPåVentService by lazy {
        SettMeldekortbehandlingPåVentService(
            meldekortbehandlingRepo = meldekortbehandlingRepo,
            sakService = sakService,
            clock = clock,
            sessionFactory = sessionFactory,
            statistikkService = statistikkService,
        )
    }

    val gjenopptaMeldekortbehandlingService by lazy {
        GjenopptaMeldekortbehandlingService(
            meldekortbehandlingRepo = meldekortbehandlingRepo,
            sakService = sakService,
            clock = clock,
            sessionFactory = sessionFactory,
            statistikkService = statistikkService,
        )
    }

    val angreMeldekortbehandlingService by lazy {
        AngreMeldekortbehandlingService(
            sakService = sakService,
            clock = clock,
            meldekortbehandlingRepo = meldekortbehandlingRepo,
            sessionFactory = sessionFactory,
            statistikkService = statistikkService,
        )
    }

    val forhåndsvisBrevMeldekortbehandlingService by lazy {
        ForhåndsvisBrevMeldekortbehandlingService(
            genererBrevClient = genererVedtaksbrevForMeldekortKlient,
            sakService = sakService,
            meldekortbehandlingRepo = meldekortbehandlingRepo,
            navIdentClient = navIdentClient,
            personService = personService,
            clock = clock,
        )
    }
}
