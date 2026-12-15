package no.nav.tiltakspenger.saksbehandling.utbetaling.infra.setup

import io.github.oshai.kotlinlogging.KotlinLogging
import io.micrometer.core.instrument.MeterRegistry
import no.nav.tiltakspenger.libs.kafka.infra.KafkaConfig
import no.nav.tiltakspenger.libs.kafka.infra.Producer
import no.nav.tiltakspenger.libs.logging.Sikkerlogg
import no.nav.tiltakspenger.libs.persistering.domene.SessionFactory
import no.nav.tiltakspenger.libs.persistering.infra.PostgresSessionFactory
import no.nav.tiltakspenger.libs.texas.client.TexasClient
import no.nav.tiltakspenger.libs.texas.client.TexasSystemTokenProvider
import no.nav.tiltakspenger.saksbehandling.behandling.domene.SakRepo
import no.nav.tiltakspenger.saksbehandling.behandling.service.person.PersonService
import no.nav.tiltakspenger.saksbehandling.distribusjon.Dokumentdistribusjonsklient
import no.nav.tiltakspenger.saksbehandling.infra.metrikker.Utbetalingsmålinger
import no.nav.tiltakspenger.saksbehandling.infra.setup.Configuration
import no.nav.tiltakspenger.saksbehandling.infra.setup.MdcKorrelasjon
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.GenererVedtaksbrevForMeldekortKlient
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.JournalførMeldekortKlient
import no.nav.tiltakspenger.saksbehandling.oppfølgingsenhet.NavkontorService
import no.nav.tiltakspenger.saksbehandling.saksbehandler.NavIdentClient
import no.nav.tiltakspenger.saksbehandling.statistikk.StatistikkService
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.MeldekortvedtakRepo
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.UtbetalingProducer
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.UtbetalingRepo
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Utbetalingsklient
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.UtbetalingskvitteringRepo
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.V3Simuleringsklient
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.utbetalingsoversikt.UtbetalingsoversiktRepo
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.utbetalingsoversikt.Utbetalingsoversiktklient
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.ØkonomisystemÅpningstider
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.http.SimuleringV3HttpKlient
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.http.UtbetalingHttpKlient
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.http.utbetalingsoversikt.UtbetalingsoversiktHttpKlient
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.jobb.BehandleUtbetalingskvitteringerJobb
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.jobb.DistribuerMeldekortvedtaksbrevJobb
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.jobb.JournalførMeldekortvedtakJobb
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.jobb.OppdaterUtbetalingsoversiktJobb
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.jobb.OppdaterUtbetalingsstatusJobb
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.jobb.OpphevUtbetalingssperrerJobb
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.jobb.SendUtbetalingerJobb
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.kafka.UtbetalingKafkaProducer
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.kafka.tilUtbetalingsstatus
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.repo.MeldekortvedtakPostgresRepo
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.repo.UtbetalingPostgresRepo
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.repo.UtbetalingskvitteringPostgresRepo
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.repo.utbetalingsoversikt.UtbetalingsoversiktPostgresRepo
import no.nav.tiltakspenger.saksbehandling.utbetaling.service.MigrerTilOppdragsversjon3Service
import no.nav.tiltakspenger.saksbehandling.utbetaling.service.SimulerService
import java.time.Clock
import java.time.LocalDateTime

open class UtbetalingContext(
    sessionFactory: SessionFactory,
    genererVedtaksbrevForMeldekortKlient: GenererVedtaksbrevForMeldekortKlient,
    journalførMeldekortKlient: JournalførMeldekortKlient,
    dokumentdistribusjonsklient: Dokumentdistribusjonsklient,
    navIdentClient: NavIdentClient,
    personService: PersonService,
    texasClient: TexasClient,
    sakRepo: SakRepo,
    clock: Clock,
    navkontorService: NavkontorService,
    statistikkService: StatistikkService,
    meterRegistry: MeterRegistry,
    utbetalingerFølgesOppFra: LocalDateTime?,
    erProd: Boolean,
) {
    open val utbetalingsklient: Utbetalingsklient by lazy {
        UtbetalingHttpKlient(
            baseUrl = Configuration.utbetalingUrl,
            authTokenProvider = TexasSystemTokenProvider(
                texasClient = texasClient,
                audienceTarget = Configuration.utbetalingScope,
            ),
            clock = clock,
        )
    }
    open val v3Simuleringsklient: V3Simuleringsklient by lazy {
        SimuleringV3HttpKlient(
            baseUrl = Configuration.helvedSimuleringUrl,
            authTokenProvider = TexasSystemTokenProvider(
                texasClient = texasClient,
                audienceTarget = Configuration.helvedSimuleringScope,
            ),
            clock = clock,
        )
    }
    open val utbetalingProducer: UtbetalingProducer by lazy {
        UtbetalingKafkaProducer(
            topic = Configuration.utbetalingTopic,
            kafkaProducer = Producer(producerConfig = KafkaConfig.fraNaisEnv().producerConfig(), kanLoggeKey = true),
        )
    }

    open val utbetalingsoversiktklient: Utbetalingsoversiktklient by lazy {
        UtbetalingsoversiktHttpKlient(
            baseUrl = Configuration.sokosUtbetaldataUrl,
            clock = clock,
            authTokenProvider = TexasSystemTokenProvider(
                texasClient = texasClient,
                audienceTarget = Configuration.sokosUtbetaldataScope,
            ),
            meterRegistry = meterRegistry,
        )
    }
    open val meldekortvedtakRepo: MeldekortvedtakRepo by lazy {
        MeldekortvedtakPostgresRepo(
            sessionFactory as PostgresSessionFactory,
        )
    }
    open val utbetalingRepo: UtbetalingRepo by lazy {
        UtbetalingPostgresRepo(
            sessionFactory as PostgresSessionFactory,
        )
    }
    open val utbetalingskvitteringRepo: UtbetalingskvitteringRepo by lazy {
        UtbetalingskvitteringPostgresRepo(
            sessionFactory as PostgresSessionFactory,
        )
    }
    open val utbetalingsoversiktRepo: UtbetalingsoversiktRepo by lazy {
        UtbetalingsoversiktPostgresRepo(
            sessionFactory as PostgresSessionFactory,
            oppfølgesFra = utbetalingerFølgesOppFra,
        )
    }

    /** Deles av jobbene som simulerer, slik at de har felles pause når økonomisystemet er stengt. */
    val økonomisystemÅpningstider by lazy { ØkonomisystemÅpningstider() }

    open val simulerService: SimulerService by lazy {
        SimulerService(
            utbetalingRepo = utbetalingRepo,
            navkontorService = navkontorService,
            utbetalingsklient = utbetalingsklient,
            v3Simuleringsklient = v3Simuleringsklient,
        )
    }
    val sendUtbetalingerJobb: SendUtbetalingerJobb by lazy {
        SendUtbetalingerJobb(
            utbetalingRepo = utbetalingRepo,
            sakRepo = sakRepo,
            meldekortvedtakRepo = meldekortvedtakRepo,
            utbetalingsklient = utbetalingsklient,
            utbetalingProducer = utbetalingProducer,
            statistikkService = statistikkService,
            sessionFactory = sessionFactory,
            clock = clock,
            korrelasjon = MdcKorrelasjon(),
            målinger = utbetalingsmålinger,
        )
    }
    val migrerTilOppdragsversjon3Service by lazy {
        MigrerTilOppdragsversjon3Service(
            sakRepo = sakRepo,
            utbetalingRepo = utbetalingRepo,
            utbetalingsklient = utbetalingsklient,
            v3Simuleringsklient = v3Simuleringsklient,
            clock = clock,
            sessionFactory = sessionFactory,
            erProd = erProd,
        )
    }
    val opphevUtbetalingssperrerJobb by lazy {
        OpphevUtbetalingssperrerJobb(
            utbetalingRepo = utbetalingRepo,
            migrerTilOppdragsversjon3Service = migrerTilOppdragsversjon3Service,
        )
    }
    val journalførMeldekortvedtakJobb by lazy {
        JournalførMeldekortvedtakJobb(
            meldekortvedtakRepo = meldekortvedtakRepo,
            journalførMeldekortKlient = journalførMeldekortKlient,
            genererVedtaksbrevForMeldekortKlient = genererVedtaksbrevForMeldekortKlient,
            navIdentClient = navIdentClient,
            personService = personService,
            sakRepo = sakRepo,
            clock = clock,
            korrelasjon = MdcKorrelasjon(),
        )
    }

    val distribuerMeldekortvedtaksbrevJobb by lazy {
        DistribuerMeldekortvedtaksbrevJobb(
            dokumentdistribusjonsklient = dokumentdistribusjonsklient,
            meldekortvedtakRepo = meldekortvedtakRepo,
            clock = clock,
            korrelasjon = MdcKorrelasjon(),
        )
    }

    private val utbetalingsmålinger by lazy { Utbetalingsmålinger(meterRegistry) }

    val oppdaterUtbetalingsstatusJobb by lazy {
        OppdaterUtbetalingsstatusJobb(
            utbetalingRepo = utbetalingRepo,
            utbetalingsklient = utbetalingsklient,
            clock = clock,
            målinger = utbetalingsmålinger,
        )
    }

    val behandleUtbetalingskvitteringerJobb by lazy {
        BehandleUtbetalingskvitteringerJobb(
            utbetalingskvitteringRepo = utbetalingskvitteringRepo,
            utbetalingRepo = utbetalingRepo,
            tilUtbetalingsstatus = ::tilUtbetalingsstatus,
            clock = clock,
            sessionFactory = sessionFactory,
            målinger = utbetalingsmålinger,
            log = KotlinLogging.logger(BehandleUtbetalingskvitteringerJobb::class.java.name),
            sikkerlogg = Sikkerlogg,
        )
    }

    val oppdaterUtbetalingsoversiktJobb by lazy {
        OppdaterUtbetalingsoversiktJobb(
            sakRepo = sakRepo,
            utbetalingsoversiktRepo = utbetalingsoversiktRepo,
            utbetalingsoversiktklient = utbetalingsoversiktklient,
            hentNåværendeOgHistoriskeFnr = personService::hentNåværendeOgHistoriskeFnr,
            clock = clock,
            meterRegistry = meterRegistry,
            // Ett oppslag per kjøring, slik at pausen mellom kjøringene i Jobber.kt kommer etter hvert kall.
            limit = 1,
            logger = KotlinLogging.logger(OppdaterUtbetalingsoversiktJobb::class.java.name),
            sikkerlogg = Sikkerlogg,
            korrelasjon = MdcKorrelasjon(),
        )
    }
}
