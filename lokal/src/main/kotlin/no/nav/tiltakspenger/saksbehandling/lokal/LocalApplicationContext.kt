package no.nav.tiltakspenger.saksbehandling.lokal

import io.github.oshai.kotlinlogging.KotlinLogging
import io.micrometer.prometheusmetrics.PrometheusConfig
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry
import no.nav.tiltakspenger.libs.common.SøknadId
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.httpklient.infra.kall.AuthTokenProvider
import no.nav.tiltakspenger.libs.kafka.avro.infra.AvroKafkaConfig
import no.nav.tiltakspenger.libs.kafka.infra.KafkaConfig
import no.nav.tiltakspenger.libs.logging.Sikkerlogg
import no.nav.tiltakspenger.libs.persistering.infra.PostgresSessionFactory
import no.nav.tiltakspenger.libs.texas.IdentityProvider
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.TiltakstypeSomGirRett
import no.nav.tiltakspenger.saksbehandling.arenavedtak.infra.TiltakspengerArenaFakeClient
import no.nav.tiltakspenger.saksbehandling.auth.infra.TexasClientFake
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangskontrollService
import no.nav.tiltakspenger.saksbehandling.behandling.domene.GenererVedtaksbrevForAvslagKlient
import no.nav.tiltakspenger.saksbehandling.behandling.domene.GenererVedtaksbrevForInnvilgelseKlient
import no.nav.tiltakspenger.saksbehandling.behandling.domene.GenererVedtaksbrevForOpphørKlient
import no.nav.tiltakspenger.saksbehandling.behandling.domene.GenererVedtaksbrevForStansKlient
import no.nav.tiltakspenger.saksbehandling.behandling.domene.OppgaveKlient
import no.nav.tiltakspenger.saksbehandling.behandling.infra.setup.BehandlingOgVedtakContext
import no.nav.tiltakspenger.saksbehandling.common.LOKAL_KAFKA_BROKER
import no.nav.tiltakspenger.saksbehandling.common.LOKAL_SCHEMA_REGISTRY
import no.nav.tiltakspenger.saksbehandling.distribusjon.DistribusjonIdGenerator
import no.nav.tiltakspenger.saksbehandling.distribusjon.infra.DokumentdistribusjonsFakeKlient
import no.nav.tiltakspenger.saksbehandling.dokument.infra.GenererFakeVedtaksbrevForMeldekortKlient
import no.nav.tiltakspenger.saksbehandling.dokument.infra.GenererFakeVedtaksbrevKlient
import no.nav.tiltakspenger.saksbehandling.dokument.infra.PdfgenrsHttpClient
import no.nav.tiltakspenger.saksbehandling.dokument.infra.setup.DokumentContext
import no.nav.tiltakspenger.saksbehandling.infra.setup.ApplicationContext
import no.nav.tiltakspenger.saksbehandling.infra.setup.Configuration
import no.nav.tiltakspenger.saksbehandling.journalføring.infra.http.JournalførFakeKlagevedtakKlient
import no.nav.tiltakspenger.saksbehandling.journalføring.infra.http.JournalførFakeMeldekortKlient
import no.nav.tiltakspenger.saksbehandling.journalføring.infra.http.JournalførFakeRammevedtaksbrevKlient
import no.nav.tiltakspenger.saksbehandling.journalnotat.GenererJournalnotatKlient
import no.nav.tiltakspenger.saksbehandling.journalnotat.infra.GenererFakeJournalnotatKlient
import no.nav.tiltakspenger.saksbehandling.journalnotat.infra.JournalførFakeJournalnotatKlient
import no.nav.tiltakspenger.saksbehandling.journalpost.HentJournalpostDokumentService
import no.nav.tiltakspenger.saksbehandling.journalpost.ValiderJournalpostService
import no.nav.tiltakspenger.saksbehandling.journalpost.infra.SafJournalpostClient
import no.nav.tiltakspenger.saksbehandling.journalpost.infra.SafJournalpostFakeClient
import no.nav.tiltakspenger.saksbehandling.klage.domene.KabalClient
import no.nav.tiltakspenger.saksbehandling.klage.infra.http.KabalClientFake
import no.nav.tiltakspenger.saksbehandling.klage.infra.setup.KlagebehandlingContext
import no.nav.tiltakspenger.saksbehandling.lokal.auth.tilgangskontroll.infra.TilgangsmaskinFakeLokalClient
import no.nav.tiltakspenger.saksbehandling.lokal.dagpenger.infra.http.DagpengerFakeLokalKlient
import no.nav.tiltakspenger.saksbehandling.lokal.infra.repo.lokalFlywayMigrate
import no.nav.tiltakspenger.saksbehandling.lokal.journalføring.DokumentInfoIdGeneratorRandom
import no.nav.tiltakspenger.saksbehandling.lokal.journalføring.JournalpostIdGeneratorRandom
import no.nav.tiltakspenger.saksbehandling.lokal.klage.infra.kafka.LokalKabalHendelseService
import no.nav.tiltakspenger.saksbehandling.lokal.saksbehandler.infra.EntraProxyFakeLokalClient
import no.nav.tiltakspenger.saksbehandling.lokal.søknad.infra.repo.LokalSøknadOppslag
import no.nav.tiltakspenger.saksbehandling.lokal.søknad.service.LokalSøknadService
import no.nav.tiltakspenger.saksbehandling.lokal.tiltaksdeltakelse.LokalTiltaksdeltakelseService
import no.nav.tiltakspenger.saksbehandling.lokal.tiltaksdeltakelse.infra.http.TiltaksdeltakelseFakeLokalKlient
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.GenererVedtaksbrevForMeldekortKlient
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortApiKlient
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.http.MeldekortApiFakeKlient
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.http.MeldekortApiHttpClient
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.setup.MeldekortContext
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.saksbehandlerOgBeslutter
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.systembrukerAlleRoller
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.utvikler
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.veileder
import no.nav.tiltakspenger.saksbehandling.objectmothers.toSøknadstiltak
import no.nav.tiltakspenger.saksbehandling.oppfølgingsenhet.NavkontorService
import no.nav.tiltakspenger.saksbehandling.oppfølgingsenhet.OppfølgingskontorFakeKlient
import no.nav.tiltakspenger.saksbehandling.oppfølgingsenhet.OppfølgingskontorKlient
import no.nav.tiltakspenger.saksbehandling.oppgave.infra.OppgaveFakeKlient
import no.nav.tiltakspenger.saksbehandling.person.EnkelPerson
import no.nav.tiltakspenger.saksbehandling.person.infra.http.FellesFakeSkjermingsklient
import no.nav.tiltakspenger.saksbehandling.person.infra.http.PersonFakeKlient
import no.nav.tiltakspenger.saksbehandling.person.infra.setup.PersonContext
import no.nav.tiltakspenger.saksbehandling.sak.infra.setup.SakContext
import no.nav.tiltakspenger.saksbehandling.saksbehandler.FakeNavIdentClient
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.infra.TilbakekrevingshendelsePolicy
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.infra.kafka.TilbakekrevingFakeProducer
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.infra.kafka.TilbakekrevingProducer
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.infra.setup.TilbakekrevingContext
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakelseIntern
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.Tiltakskilde
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.setup.TiltaksdeltakelseContext
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Oppdragsversjon
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.http.UtbetalingFakeKlient
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.http.utbetalingsoversikt.UtbetalingsoversiktFakeKlient
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.kafka.UtbetalingFakeProducer
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.setup.UtbetalingContext
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.SokosUtbetaldataFakeClient
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.UngSakFakeKlient
import java.time.Clock

/**
 * Oppretter en tom ApplicationContext for bruk i tester.
 * Dette vil tilsvare en tom intern database og tomme fakes for eksterne tjenester.
 * Bruk service-funksjoner og hjelpemetoder for å legge til data.
 */
class LocalApplicationContext(
    usePdfgenrs: Boolean,
    clock: Clock,
) : ApplicationContext(
    gitHash = "fake-git-hash",
    clock = clock,
    // Eget register, ikke prod-registeret: ingenting under src/test bruker prod-oppsettet for metrikker.
    // Lokalt vises derfor ikke tellerne fra MetricRegister på /metrics.
    meterRegistry = PrometheusMeterRegistry(PrometheusConfig.DEFAULT),
    utbetalingerFølgesOppFra = null,
    tilbakekrevingshendelsePolicy = TilbakekrevingshendelsePolicy.BeholdAlle,
    erProd = false,
) {

    override fun kafkaConfig(autoOffsetReset: String) = KafkaConfig(kafkaBrokers = LOKAL_KAFKA_BROKER)

    override fun avroKafkaConfig(autoOffsetReset: String) = AvroKafkaConfig(
        kafkaConfig = KafkaConfig(kafkaBrokers = LOKAL_KAFKA_BROKER),
        schemaRegistryUrl = LOKAL_SCHEMA_REGISTRY,
    )

    @Suppress("MemberVisibilityCanBePrivate")
    val journalpostIdGenerator = JournalpostIdGeneratorRandom()
    val dokumentInfoIdGenerator = DokumentInfoIdGeneratorRandom()

    @Suppress("MemberVisibilityCanBePrivate")
    val distribusjonIdGenerator = DistribusjonIdGenerator()
    private val realPdfgenrs = if (usePdfgenrs) {
        PdfgenrsHttpClient(
            basePdfgenrsUrl = Configuration.pdfgenrsUrl,
            clock = clock,
        )
    } else {
        null
    }

    private val brukFakeMeldekortApi: Boolean =
        System.getenv("BRUK_FAKE_MELDEKORT_API")?.toBooleanStrictOrNull() ?: true

    override val texasClient = TexasClientFake(clock)

    private val personFakeKlient = PersonFakeKlient(clock)
    private val genererFakeVedtaksbrevForMeldekortKlient: GenererVedtaksbrevForMeldekortKlient =
        realPdfgenrs ?: GenererFakeVedtaksbrevForMeldekortKlient()

    private val genererFakeVedtaksbrevForInnvilgelseKlient: GenererVedtaksbrevForInnvilgelseKlient =
        realPdfgenrs ?: GenererFakeVedtaksbrevKlient()
    private val genererFakeVedtaksbrevForAvslagKlient: GenererVedtaksbrevForAvslagKlient =
        realPdfgenrs ?: GenererFakeVedtaksbrevKlient()
    private val genererFakeVedtaksbrevForStansKlient: GenererVedtaksbrevForStansKlient =
        realPdfgenrs ?: GenererFakeVedtaksbrevKlient()
    private val genererFakeVedtaksbrevForOpphørKlient: GenererVedtaksbrevForOpphørKlient =
        realPdfgenrs ?: GenererFakeVedtaksbrevKlient()
    private val journalførFakeMeldekortKlient = JournalførFakeMeldekortKlient(journalpostIdGenerator)
    private val journalførFakeRammevedtaksbrevKlient = JournalførFakeRammevedtaksbrevKlient(journalpostIdGenerator)
    private val journalførFakeKlagevedtaksbrevKlient =
        JournalførFakeKlagevedtakKlient(journalpostIdGenerator, dokumentInfoIdGenerator)
    private val dokumentdistribusjonsklientFakeKlient = DokumentdistribusjonsFakeKlient(distribusjonIdGenerator)
    private val fellesFakeSkjermingsklient = FellesFakeSkjermingsklient()
    private val tilgangsmaskinFakeClient = TilgangsmaskinFakeLokalClient(
        personFakeKlient = personFakeKlient,
        tokenerMedFullTilgang = setOf(
            TexasClientFake.LOKAL_FRONTEND_TOKEN_BRUKER_1,
            TexasClientFake.LOKAL_FRONTEND_TOKEN_BRUKER_2,
        ),
    )

    private val søknadId: SøknadId = SøknadId.fromString("soknad_01HSTRQBRM443VGB4WA822TE01")
    private val fnr: Fnr = Fnr.fromString("12845678911")
    private val tiltaksdeltakelse: TiltaksdeltakelseIntern = ObjectMother.tiltaksdeltakelse(
        // Siden Komet eier GRUPPE_AMO, vil dette være en UUID.
        // Hadde det vært Arena som var master ville det vært eksempelvis TA6509186.
        eksternTiltaksdeltakelseId = "fa287e7-ddbb-44a2-9bfa-4da4661f8b6d",
        eksternTiltaksgjennomføringsId = "5667273f-784e-4521-89c3-75b0be8ee250",
        tiltakstype = TiltakstypeSomGirRett.GRUPPE_AMO,
        typeNavn = "Arbeidsmarkedsoppfølging gruppe",
        fom = ObjectMother.vedtaksperiode().fraOgMed,
        tom = ObjectMother.vedtaksperiode().tilOgMed,
        kilde = Tiltakskilde.Komet,
    )
    private val søknadstiltak = tiltaksdeltakelse.toSøknadstiltak(tiltaksdeltakelse.internDeltakelseId)

    override val oppgaveKlient: OppgaveKlient by lazy { OppgaveFakeKlient() }

    override val oppfølgingskontorKlient: OppfølgingskontorKlient by lazy {
        OppfølgingskontorFakeKlient()
    }

    override val tilgangskontrollService: TilgangskontrollService by lazy {
        TilgangskontrollService(
            tilgangsmaskinClient = tilgangsmaskinFakeClient,
            sakService = sakContext.sakService,
            log = KotlinLogging.logger(TilgangskontrollService::class.java.name),
            sikkerlogg = Sikkerlogg,
        )
    }

    override val hentJournalpostDokumentService: HentJournalpostDokumentService by lazy {
        HentJournalpostDokumentService(safJournalpostClient)
    }

    override val navkontorService: NavkontorService by lazy { NavkontorService(oppfølgingskontorKlient) }

    // Navnene til de lokale brukerne legges inn sammen med brukerne, se init.
    private val fakeNavIdentClient = FakeNavIdentClient()

    override val personContext =
        object : PersonContext(sessionFactory, texasClient, clock) {
            override val brukHttpsMotGraph = false
            override val personKlient = personFakeKlient
            override val fellesSkjermingsklient = fellesFakeSkjermingsklient
            override val navIdentClient = if (usePdfgenrs) fakeNavIdentClient else super.navIdentClient
            override val entraProxyClient = EntraProxyFakeLokalClient()
        }

    override val dokumentContext by lazy {
        object : DokumentContext(texasClient, clock) {
            override val dokumentdistribusjonsklient = dokumentdistribusjonsklientFakeKlient
            override val journalførMeldekortKlient = journalførFakeMeldekortKlient
            override val journalførRammevedtaksbrevKlient = journalførFakeRammevedtaksbrevKlient
            override val journalførKlagevedtaksbrevKlient = journalførFakeKlagevedtaksbrevKlient
            override val genererVedtaksbrevForMeldekortKlient = genererFakeVedtaksbrevForMeldekortKlient
            override val genererVedtaksbrevForInnvilgelseKlient =
                this@LocalApplicationContext.genererFakeVedtaksbrevForInnvilgelseKlient
            override val genererJournalnotatKlient: GenererJournalnotatKlient =
                realPdfgenrs ?: GenererFakeJournalnotatKlient()
            override val journalførJournalnotatKlient = JournalførFakeJournalnotatKlient(journalpostIdGenerator)
        }
    }

    // Ikke som overstyring av dataSource: den leses før subklassens felter er initialisert.
    init {
        lokalFlywayMigrate(dataSource)
    }

    private val tiltaksdeltakelseFakeKlient by lazy {
        TiltaksdeltakelseFakeLokalKlient(sessionFactory as PostgresSessionFactory)
    }

    val lokalTiltaksdeltakelseService by lazy {
        LokalTiltaksdeltakelseService(
            tiltaksdeltakelseKlient = tiltaksdeltakelseFakeKlient,
            tiltaksdeltakerRepo = tiltakContext.tiltaksdeltakerRepo,
            sakRepo = sakContext.sakRepo,
            sessionFactory = sessionFactory as PostgresSessionFactory,
            clock = clock,
        )
    }

    override val tiltakContext by lazy {
        object : TiltaksdeltakelseContext(
            texasClient = texasClient,
            sakService = sakContext.sakService,
            personService = personContext.personService,
            sessionFactory = sessionFactory,
            clock = clock,
        ) {
            override val tiltaksdeltakelseKlient = tiltaksdeltakelseFakeKlient
        }
    }

    override val safJournalpostClient: SafJournalpostClient by lazy {
        SafJournalpostFakeClient(clock)
    }

    override val sokosUtbetaldataClient by lazy {
        SokosUtbetaldataFakeClient()
    }

    override val ungSakKlient by lazy {
        UngSakFakeKlient()
    }

    override val tiltakspengerArenaClient by lazy {
        TiltakspengerArenaFakeClient()
    }

    override val dagpengerKlient: DagpengerFakeLokalKlient by lazy {
        DagpengerFakeLokalKlient(sessionFactory as PostgresSessionFactory, clock)
    }

    override val sakContext by lazy {
        object : SakContext(
            sessionFactory = sessionFactory,
            personService = personContext.personService,
            fellesSkjermingsklient = personContext.fellesSkjermingsklient,
            saksnummerGenerator = LocalConfig.saksnummerGenerator,
            clock = clock,
            oppdragsversjonForNyeSaker = Oppdragsversjon.V2,
        ) {}
    }

    private val utbetalingsoversiktFakeKlient by lazy { UtbetalingsoversiktFakeKlient() }

    private val utbetalingFakeKlient by lazy {
        UtbetalingFakeKlient(
            sakRepo = sakContext.sakRepo,
            clock = clock,
            tilbakekrevingProducer = tilbakekrevingFakeProducer,
            skalStarteTilbakekrevinger = true,
        )
    }

    private val tilbakekrevingFakeProducer: TilbakekrevingFakeProducer by lazy {
        TilbakekrevingFakeProducer(
            tilbakekrevingHendelseRepo = tilbakekrevingContext.tilbakekrevingHendelseRepo,
            sakRepo = sakContext.sakRepo,
            clock = clock,
        )
    }

    override val tilbakekrevingContext by lazy {
        object : TilbakekrevingContext(
            sessionFactory = sessionFactory,
            sakRepo = sakContext.sakRepo,
            sakService = sakContext.sakService,
            clock = clock,
            hendelsePolicy = tilbakekrevingshendelsePolicy,
        ) {
            override val tilbakekrevingProducer: TilbakekrevingProducer get() = tilbakekrevingFakeProducer
        }
    }

    override val meldekortContext by lazy {
        object : MeldekortContext(
            sessionFactory = sessionFactory,
            sakService = sakContext.sakService,
            meldekortvedtakRepo = utbetalingContext.meldekortvedtakRepo,
            texasClient = texasClient,
            navkontorService = navkontorService,
            oppgaveKlient = oppgaveKlient,
            sakRepo = sakContext.sakRepo,
            clock = clock,
            simulerService = utbetalingContext.simulerService,
            økonomisystemÅpningstider = utbetalingContext.økonomisystemÅpningstider,
            statistikkService = statistikkContext.statistikkService,
            genererVedtaksbrevForMeldekortKlient = genererFakeVedtaksbrevForMeldekortKlient,
            navIdentClient = personContext.navIdentClient,
            personService = personContext.personService,
        ) {
            override val meldekortApiHttpClient: MeldekortApiKlient
                // Ved kjøring lokalt kan vi styre kjøring av fake eller ekte API med env-var BRUK_FAKE_MELDEKORT_API
                get() = if (brukFakeMeldekortApi) {
                    MeldekortApiFakeKlient()
                } else {
                    MeldekortApiHttpClient(
                        baseUrl = Configuration.meldekortApiUrl,
                        clock = clock,
                        authTokenProvider = object : AuthTokenProvider {
                            override suspend fun hentToken(skipCache: Boolean) =
                                texasClient.getSystemToken(
                                    Configuration.meldekortApiScope,
                                    IdentityProvider.AZUREAD,
                                )
                        },
                    )
                }
        }
    }
    override val behandlingContext by lazy {
        object : BehandlingOgVedtakContext(
            sessionFactory = sessionFactory,
            meldekortbehandlingRepo = meldekortContext.meldekortbehandlingRepo,
            brukersMeldekortRepo = meldekortContext.brukersMeldekortRepo,
            meldeperiodeRepo = meldekortContext.meldeperiodeRepo,
            statistikkService = statistikkContext.statistikkService,
            journalførRammevedtaksbrevKlient = journalførFakeRammevedtaksbrevKlient,
            genererVedtaksbrevForInnvilgelseKlient = genererFakeVedtaksbrevForInnvilgelseKlient,
            genererVedtaksbrevForAvslagKlient = genererFakeVedtaksbrevForAvslagKlient,
            genererVedtaksbrevForStansKlient = genererFakeVedtaksbrevForStansKlient,
            genererVedtaksbrevForOpphørKlient = genererFakeVedtaksbrevForOpphørKlient,
            personService = personContext.personService,
            dokumentdistribusjonsklient = dokumentdistribusjonsklientFakeKlient,
            navIdentClient = personContext.navIdentClient,
            sakService = sakContext.sakService,
            tiltaksdeltakelseKlient = tiltaksdeltakelseFakeKlient,
            clock = clock,
            sokosUtbetaldataClient = sokosUtbetaldataClient,
            ungSakKlient = ungSakKlient,
            erProd = erProd,
            navkontorService = navkontorService,
            simulerService = utbetalingContext.simulerService,
            økonomisystemÅpningstider = utbetalingContext.økonomisystemÅpningstider,
            oppgaveKlient = oppgaveKlient,
            tiltakspengerArenaClient = tiltakspengerArenaClient,
            dagpengerKlient = dagpengerKlient,
            tiltaksdeltakerRepo = tiltakContext.tiltaksdeltakerRepo,
            tiltakshistorikkRepo = tiltakContext.tiltakshistorikkRepo,
            sakRepo = sakContext.sakRepo,
        ) {}
    }
    override val utbetalingContext by lazy {
        object : UtbetalingContext(
            sessionFactory = sessionFactory,
            genererVedtaksbrevForMeldekortKlient = genererFakeVedtaksbrevForMeldekortKlient,
            journalførMeldekortKlient = journalførFakeMeldekortKlient,
            dokumentdistribusjonsklient = dokumentdistribusjonsklientFakeKlient,
            texasClient = texasClient,
            sakRepo = sakContext.sakRepo,
            navIdentClient = personContext.navIdentClient,
            personService = personContext.personService,
            clock = clock,
            navkontorService = navkontorService,
            statistikkService = statistikkContext.statistikkService,
            meterRegistry = meterRegistry,
            utbetalingerFølgesOppFra = utbetalingerFølgesOppFra,
            erProd = false,
        ) {
            override val utbetalingsklient = utbetalingFakeKlient
            override val v3Simuleringsklient = utbetalingFakeKlient
            override val utbetalingProducer = UtbetalingFakeProducer()
            override val utbetalingsoversiktklient = utbetalingsoversiktFakeKlient
        }
    }

    override val klagebehandlingContext by lazy {
        object : KlagebehandlingContext(
            sessionFactory = sessionFactory,
            sakService = sakContext.sakService,
            clock = clock,
            validerJournalpostService = ValiderJournalpostService(safJournalpostClient, personContext.personKlient),
            hentJournalpostDokumentService = hentJournalpostDokumentService,
            personService = personContext.personService,
            navIdentClient = personContext.navIdentClient,
            genererKlagebrevKlient = dokumentContext.genererKlagebrevKlient,
            journalførKlagevedtaksbrevKlient = dokumentContext.journalførKlagevedtaksbrevKlient,
            dokumentdistribusjonsklient = dokumentdistribusjonsklientFakeKlient,
            behandleSøknadPåNyttService = behandlingContext.behandleSøknadPåNyttService,
            startRevurderingService = behandlingContext.startRevurderingService,
            taRammebehandlingService = behandlingContext.taRammebehandlingService,
            overtaRammebehandlingService = behandlingContext.overtaRammebehandlingService,
            leggTilbakeRammebehandlingService = behandlingContext.leggTilbakeRammebehandlingService,
            settRammebehandlingPåVentService = behandlingContext.settRammebehandlingPåVentService,
            gjenopptaRammebehandlingService = behandlingContext.gjenopptaRammebehandlingService,
            taMeldekortbehandlingService = meldekortContext.taMeldekortbehandlingService,
            opprettMeldekortbehandlingService = meldekortContext.opprettMeldekortbehandlingService,
            meldekortbehandlingRepo = meldekortContext.meldekortbehandlingRepo,
            overtaMeldekortbehandlingService = meldekortContext.overtaMeldekortbehandlingService,
            leggTilbakeMeldekortbehandlingService = meldekortContext.leggTilbakeMeldekortbehandlingService,
            settMeldekortbehandlingPåVentService = meldekortContext.settMeldekortbehandlingPåVentService,
            gjenopptaMeldekortbehandlingService = meldekortContext.gjenopptaMeldekortbehandlingService,
            statistikkService = statistikkContext.statistikkService,
            rammevedtakRepo = behandlingContext.rammevedtakRepo,
            meldekortvedtakRepo = utbetalingContext.meldekortvedtakRepo,
            texasClient = texasClient,
        ) {
            override val kabalClient: KabalClient = KabalClientFake(clock)
        }
    }
    val lokalSøknadService by lazy {
        LokalSøknadService(
            sakService = sakContext.sakService,
            søknadService = søknadContext.søknadService,
            tiltaksdeltakerRepo = tiltakContext.tiltaksdeltakerRepo,
        )
    }
    val lokalKabalHendelseService = LokalKabalHendelseService(
        klagePostgresRepo = klagebehandlingContext.klagebehandlingRepo,
        klagehendelsePostgresRepo = klagebehandlingContext.klagehendelseRepo,
        clock = clock,
    )

    init {
        val sakRepo = sakContext.sakRepo
        val sak = sakRepo.hentForFnr(fnr) ?: ObjectMother.nySak(
            fnr = fnr,
            saksnummer = sakRepo.hentNesteSaksnummer(),
        ).also { sakRepo.opprettSak(it, sakContext.oppdragsversjonForNyeSaker) }
        LokalSøknadOppslag(sessionFactory as PostgresSessionFactory).hentSøknadForSøknadId(søknadId) ?: ObjectMother.nyInnvilgbarSøknad(
            fnr = fnr,
            id = søknadId,
            søknadstiltak = søknadstiltak,
            sakId = sak.id,
            saksnummer = sak.saksnummer,
        ).also {
            tiltakContext.tiltaksdeltakerRepo.lagre(
                id = it.tiltak.tiltaksdeltakerId,
                eksternId = søknadstiltak.id,
                tiltakskode = tiltaksdeltakelse.tiltakstype.name,
                sakId = sak.id,
            )
            søknadContext.søknadRepo.lagre(it)
        }
        leggTilPerson(
            fnr = fnr,
            person = ObjectMother.personopplysningKjedeligFyr(fnr = fnr),
        )
        listOf(
            TexasClientFake.LOKAL_FRONTEND_TOKEN_BRUKER_1 to saksbehandlerOgBeslutter(
                navIdent = "A123456",
                brukernavn = "Sak McBeslutterface",
            ),
            TexasClientFake.LOKAL_FRONTEND_TOKEN_BRUKER_2 to saksbehandlerOgBeslutter(
                navIdent = "B123456",
                brukernavn = "Beslutter McSakface",
            ),
            TexasClientFake.LOKAL_FRONTEND_TOKEN_VEILEDER to veileder(),
            TexasClientFake.LOKAL_FRONTEND_TOKEN_UTVIKLER to utvikler(),
        ).forEach { (token, bruker) ->
            texasClient.leggTilBruker(token, bruker)
            fakeNavIdentClient.leggTilNavn(bruker.navIdent, bruker.brukernavn)
        }
        texasClient.leggTilBruker(TexasClientFake.LOKAL_SYSTEMBRUKER_TOKEN, systembrukerAlleRoller())
    }

    @Suppress("MemberVisibilityCanBePrivate")
    fun leggTilPerson(
        fnr: Fnr,
        person: EnkelPerson,
    ) {
        fellesFakeSkjermingsklient.leggTil(fnr = fnr, skjermet = false)
        personFakeKlient.leggTilPersonopplysning(fnr = fnr, personopplysninger = person)
        tilgangsmaskinFakeClient.leggTil(fnr = fnr, harTilgang = true)
    }
}
