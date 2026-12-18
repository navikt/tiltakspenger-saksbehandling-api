package no.nav.tiltakspenger.saksbehandling.infra.setup

import io.github.oshai.kotlinlogging.KotlinLogging
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.kafka.avro.infra.AvroKafkaConfig
import no.nav.tiltakspenger.libs.kafka.infra.KafkaConfig
import no.nav.tiltakspenger.libs.logging.Sikkerlogg
import no.nav.tiltakspenger.libs.persistering.domene.SessionFactory
import no.nav.tiltakspenger.libs.persistering.infra.PostgresSessionFactory
import no.nav.tiltakspenger.libs.persistering.infra.SessionCounter
import no.nav.tiltakspenger.libs.texas.client.TexasClient
import no.nav.tiltakspenger.libs.texas.client.TexasHttpClient
import no.nav.tiltakspenger.libs.texas.client.TexasSystemTokenProvider
import no.nav.tiltakspenger.saksbehandling.arenavedtak.infra.ArenaStatistikkPostgresRepo
import no.nav.tiltakspenger.saksbehandling.arenavedtak.infra.TiltakspengerArenaClient
import no.nav.tiltakspenger.saksbehandling.arenavedtak.infra.TiltakspengerArenaHttpClient
import no.nav.tiltakspenger.saksbehandling.arenavedtak.infra.jobb.HentArenaStatistikkJobb
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangskontrollService
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangsmaskinClient
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.infra.TilgangsmaskinHttpClient
import no.nav.tiltakspenger.saksbehandling.behandling.domene.OppgaveKlient
import no.nav.tiltakspenger.saksbehandling.behandling.infra.setup.AvbrytSøknadOgBehandlingContext
import no.nav.tiltakspenger.saksbehandling.behandling.infra.setup.BehandlingOgVedtakContext
import no.nav.tiltakspenger.saksbehandling.behandling.infra.setup.GjenåpneSøknadsbehandlingContext
import no.nav.tiltakspenger.saksbehandling.benk.infra.setup.BenkContext
import no.nav.tiltakspenger.saksbehandling.datadeling.infra.setup.DatadelingContext
import no.nav.tiltakspenger.saksbehandling.dokument.infra.setup.DokumentContext
import no.nav.tiltakspenger.saksbehandling.infra.repo.DataSourceSetup
import no.nav.tiltakspenger.saksbehandling.infra.route.SaksbehandlertilgangService
import no.nav.tiltakspenger.saksbehandling.journalnotat.infra.setup.JournalnotatContext
import no.nav.tiltakspenger.saksbehandling.journalpost.HentJournalpostDokumentService
import no.nav.tiltakspenger.saksbehandling.journalpost.infra.SafJournalpostClient
import no.nav.tiltakspenger.saksbehandling.journalpost.infra.SafJournalpostHttpClient
import no.nav.tiltakspenger.saksbehandling.klage.infra.kafka.KlageinstansKlagehendelseConsumer
import no.nav.tiltakspenger.saksbehandling.klage.infra.setup.KlagebehandlingContext
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.setup.MeldekortContext
import no.nav.tiltakspenger.saksbehandling.meldekort.service.MottaBrukerutfyltMeldekortService
import no.nav.tiltakspenger.saksbehandling.oppfølgingsenhet.NavkontorService
import no.nav.tiltakspenger.saksbehandling.oppfølgingsenhet.OppfølgingskontorKlient
import no.nav.tiltakspenger.saksbehandling.oppfølgingsenhet.infra.http.OppfølgingskontorHttpklient
import no.nav.tiltakspenger.saksbehandling.oppgave.EksternOppgaveRepo
import no.nav.tiltakspenger.saksbehandling.oppgave.infra.OppgaveHttpClient
import no.nav.tiltakspenger.saksbehandling.oppgave.infra.repo.EksternOppgavePostgresRepo
import no.nav.tiltakspenger.saksbehandling.person.identhendelser.infra.setup.IdenthendelseContext
import no.nav.tiltakspenger.saksbehandling.person.identhendelser.kafka.AktorV2Consumer
import no.nav.tiltakspenger.saksbehandling.person.infra.setup.PersonContext
import no.nav.tiltakspenger.saksbehandling.person.personhendelser.infra.setup.PersonhendelseContext
import no.nav.tiltakspenger.saksbehandling.person.personhendelser.kafka.LeesahConsumer
import no.nav.tiltakspenger.saksbehandling.sak.infra.setup.SakContext
import no.nav.tiltakspenger.saksbehandling.statistikk.StatistikkContext
import no.nav.tiltakspenger.saksbehandling.søknad.infra.setup.SøknadContext
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.infra.TilbakekrevingshendelsePolicy
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.infra.kafka.TilbakekrevingConsumer
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.infra.setup.TilbakekrevingContext
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.hendelse.TiltaksdeltakerHendelseRepo
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.kafka.arena.TiltaksdeltakerArenaConsumer
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.kafka.komet.TiltaksdeltakerKometConsumer
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.kafka.teamtiltak.TiltaksdeltakerTeamTiltakConsumer
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.repo.TiltaksdeltakerHendelsePostgresRepo
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.setup.TiltaksdeltakelseContext
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.kafka.HelvedStatusConsumer
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.setup.UtbetalingContext
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.SokosUtbetaldataClient
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.UngSakKlient
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger.DagpengerKlient
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.dpDatadeling.DpDatadelingHttpClient
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.sokosUtbetaldata.SokosUtbetaldataHttpClient
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.UngSakHttpKlient
import java.time.Clock
import java.time.LocalDateTime

/**
 * Inneholder alle klienter, repoer og servicer.
 * Tanken er at man kan erstatte klienter og repoer med Fakes for testing.
 */
@Suppress("unused")
open class ApplicationContext(
    val gitHash: String,
    open val clock: Clock,
    /**
     * Registeret jobbene, Kafka-consumerne og Ktor fører målingene sine i, og som `/metrics` skraper.
     * Injiseres fra komposisjonsroten slik at appen har nøyaktig ett register, og slik at målingene havner i det samme registeret som blir skrapet.
     * Testkontekstene sender inn sitt eget register, siden et prosessnavn bare kan registreres én gang per register.
     */
    val meterRegistry: PrometheusMeterRegistry,
    /**
     * Injiseres fra komposisjonsroten i stedet for å slås opp i [Configuration] her.
     * Konteksten deles med tester og lokal kjøring, og et statisk oppslag ville gjort oppførselen avhengig av prosessglobal tilstand.
     */
    val utbetalingerFølgesOppFra: LocalDateTime?,
    /** Injiseres fra komposisjonsroten av samme grunn som [utbetalingerFølgesOppFra]. */
    val tilbakekrevingshendelsePolicy: TilbakekrevingshendelsePolicy,
    /**
     * Injiseres fra komposisjonsroten av samme grunn som [utbetalingerFølgesOppFra].
     * Brukes til å sperre funksjonalitet som ikke er klar for prod.
     */
    val erProd: Boolean,
    /** Injiseres fra komposisjonsroten av samme grunn som [utbetalingerFølgesOppFra]. */
    val tillaterIdent: (Fnr) -> Boolean = Configuration::tillaterIdent,
) {
    private val log = KotlinLogging.logger {}

    /**
     * Kafka-oppsettet bygges her, i komposisjonsroten, i stedet for som defaultparameter på hver enkelt consumer.
     * Consumerne tar [KafkaConfig]/[AvroKafkaConfig] som et obligatorisk argument, slik at ingen av dem leser miljøet selv.
     *
     * Denne klassen er NAIS-oppsettet.
     * Lokal kjøring og tester har egne kontekstklasser som overstyrer disse - vi bruker ikke miljø-if-er her.
     */
    protected open fun kafkaConfig(autoOffsetReset: String): KafkaConfig =
        KafkaConfig.fraNaisEnv(autoOffsetReset = autoOffsetReset)

    protected open fun avroKafkaConfig(autoOffsetReset: String): AvroKafkaConfig =
        AvroKafkaConfig.fraNaisEnv(autoOffsetReset = autoOffsetReset)

    open val jdbcUrl by lazy { Configuration.database().url }
    open val dataSource by lazy { DataSourceSetup.createDatasource(jdbcUrl) }
    open val sessionCounter by lazy { SessionCounter(log) }
    open val sessionFactory: SessionFactory by lazy { PostgresSessionFactory(dataSource, sessionCounter) }

    open val texasClient: TexasClient by lazy {
        TexasHttpClient(
            introspectionUrl = Configuration.tokenIntrospectionEndpoint,
            tokenUrl = Configuration.tokenEndpoint,
            tokenExchangeUrl = Configuration.tokenExchangeEndpoint,
            clock = clock,
        )
    }

    open val tilgangsmaskinClient: TilgangsmaskinClient by lazy {
        TilgangsmaskinHttpClient(
            baseUrl = Configuration.tilgangsmaskinenUrl,
            scope = Configuration.tilgangsmaskinenScope,
            texasClient = texasClient,
            clock = clock,
        )
    }

    open val tilgangskontrollService: TilgangskontrollService by lazy {
        TilgangskontrollService(
            tilgangsmaskinClient = tilgangsmaskinClient,
            sakService = sakContext.sakService,
            log = KotlinLogging.logger(TilgangskontrollService::class.java.name),
            sikkerlogg = Sikkerlogg,
        )
    }

    open val saksbehandlertilgangService: SaksbehandlertilgangService by lazy {
        SaksbehandlertilgangService(tilgangskontrollService, personContext.auditService, clock)
    }

    open val oppfølgingskontorKlient: OppfølgingskontorKlient by lazy {
        OppfølgingskontorHttpklient(
            baseUrl = Configuration.aoKontorUrl,
            authTokenProvider = TexasSystemTokenProvider(
                texasClient = texasClient,
                audienceTarget = Configuration.aoKontorScope,
            ),
            clock = clock,
        )
    }
    open val navkontorService: NavkontorService by lazy { NavkontorService(oppfølgingskontorKlient) }
    open val eksternOppgaveRepo: EksternOppgaveRepo by lazy {
        EksternOppgavePostgresRepo(sessionFactory as PostgresSessionFactory)
    }
    open val oppgaveKlient: OppgaveKlient by lazy {
        OppgaveHttpClient(
            baseUrl = Configuration.oppgaveUrl,
            authTokenProvider = TexasSystemTokenProvider(
                texasClient = texasClient,
                audienceTarget = Configuration.oppgaveScope,
            ),
            clock = clock,
        )
    }

    open val sokosUtbetaldataClient: SokosUtbetaldataClient by lazy {
        SokosUtbetaldataHttpClient(
            baseUrl = Configuration.sokosUtbetaldataUrl,
            authTokenProvider = TexasSystemTokenProvider(
                texasClient = texasClient,
                audienceTarget = Configuration.sokosUtbetaldataScope,
            ),
            clock = clock,
            meterRegistry = meterRegistry,
        )
    }

    open val ungSakKlient: UngSakKlient by lazy {
        UngSakHttpKlient(
            baseUrl = Configuration.ungSakUrl,
            authTokenProvider = TexasSystemTokenProvider(
                texasClient = texasClient,
                audienceTarget = Configuration.ungSakScope,
            ),
            meterRegistry = meterRegistry,
            clock = clock,
        )
    }

    open val tiltakspengerArenaClient: TiltakspengerArenaClient by lazy {
        TiltakspengerArenaHttpClient(
            baseUrl = Configuration.tiltakspengerArenaUrl,
            authTokenProvider = TexasSystemTokenProvider(
                texasClient = texasClient,
                audienceTarget = Configuration.tiltakspengerArenaScope,
            ),
            clock = clock,
        )
    }

    open val dagpengerKlient: DagpengerKlient by lazy {
        DpDatadelingHttpClient(
            baseUrl = Configuration.dpDatadelingUrl,
            authTokenProvider = TexasSystemTokenProvider(
                texasClient = texasClient,
                audienceTarget = Configuration.dpDatadelingScope,
            ),
            clock = clock,
        )
    }

    val hentArenaStatistikkJobb: HentArenaStatistikkJobb by lazy {
        HentArenaStatistikkJobb(
            tiltakspengerArenaClient = tiltakspengerArenaClient,
            arenaStatistikkRepo = ArenaStatistikkPostgresRepo(sessionFactory as PostgresSessionFactory),
            clock = clock,
        )
    }

    open val safJournalpostClient: SafJournalpostClient by lazy {
        SafJournalpostHttpClient(
            baseUrl = Configuration.safUrl,
            safScope = Configuration.safScope,
            texasClient = texasClient,
            authTokenProvider = TexasSystemTokenProvider(
                texasClient = texasClient,
                audienceTarget = Configuration.safScope,
            ),
            clock = clock,
        )
    }

    open val hentJournalpostDokumentService: HentJournalpostDokumentService by lazy {
        HentJournalpostDokumentService(
            journalpostClient = safJournalpostClient,
        )
    }

    open val tiltaksdeltakerHendelseRepo: TiltaksdeltakerHendelseRepo by lazy {
        TiltaksdeltakerHendelsePostgresRepo(
            sessionFactory = sessionFactory as PostgresSessionFactory,
            clock = clock,
        )
    }

    open val tiltaksdeltakerArenaConsumer by lazy {
        TiltaksdeltakerArenaConsumer(
            tiltaksdeltakerRepo = tiltakContext.tiltaksdeltakerRepo,
            søknadRepo = søknadContext.søknadRepo,
            tiltaksdeltakerHendelseRepo = tiltaksdeltakerHendelseRepo,
            sessionFactory = sessionFactory,
            clock = clock,
            topic = Configuration.arenaTiltaksdeltakerTopic,
            kafkaConfig = kafkaConfig(autoOffsetReset = "none"),
            meterRegistry = meterRegistry,
        )
    }
    open val tiltaksdeltakerKometConsumer by lazy {
        TiltaksdeltakerKometConsumer(
            tiltaksdeltakerRepo = tiltakContext.tiltaksdeltakerRepo,
            søknadRepo = søknadContext.søknadRepo,
            tiltaksdeltakerHendelseRepo = tiltaksdeltakerHendelseRepo,
            sessionFactory = sessionFactory,
            topic = Configuration.kometTiltaksdeltakerTopic,
            kafkaConfig = kafkaConfig(autoOffsetReset = "none"),
            clock = clock,
            meterRegistry = meterRegistry,
        )
    }
    open val tiltaksdeltakerTeamTiltakConsumer by lazy {
        TiltaksdeltakerTeamTiltakConsumer(
            tiltaksdeltakerRepo = tiltakContext.tiltaksdeltakerRepo,
            søknadRepo = søknadContext.søknadRepo,
            sakRepo = sakContext.sakRepo,
            tiltaksdeltakerHendelseRepo = tiltaksdeltakerHendelseRepo,
            sessionFactory = sessionFactory,
            topic = Configuration.teamTiltakTiltaksdeltakerTopic,
            kafkaConfig = kafkaConfig(autoOffsetReset = "none"),
            clock = clock,
            meterRegistry = meterRegistry,
        )
    }

    open val leesahConsumer by lazy {
        LeesahConsumer(
            topic = Configuration.leesahTopic,
            personhendelseService = personhendelseContext.personhendelseService,
            avroKafkaConfig = avroKafkaConfig(autoOffsetReset = "none"),
            clock = clock,
            meterRegistry = meterRegistry,
        )
    }

    open val aktorV2Consumer by lazy {
        AktorV2Consumer(
            topic = Configuration.aktorV2Topic,
            identhendelseService = identhendelseContext.identhendelseService,
            avroKafkaConfig = avroKafkaConfig(autoOffsetReset = "none"),
            clock = clock,
            meterRegistry = meterRegistry,
        )
    }

    open val kabalKlagehendelseConsumer by lazy {
        KlageinstansKlagehendelseConsumer(
            klagehendelseRepo = klagebehandlingContext.klagehendelseRepo,
            clock = clock,
            kafkaConfig = kafkaConfig(autoOffsetReset = "none"),
            meterRegistry = meterRegistry,
        )
    }

    open val helvedStatusConsumer by lazy {
        HelvedStatusConsumer(
            utbetalingskvitteringRepo = utbetalingContext.utbetalingskvitteringRepo,
            topic = Configuration.helvedStatusTopic,
            kafkaConfig = kafkaConfig(autoOffsetReset = "none"),
            clock = clock,
            meterRegistry = meterRegistry,
        )
    }

    open val personContext by lazy { PersonContext(sessionFactory, texasClient, clock) }
    open val dokumentContext by lazy { DokumentContext(texasClient, clock) }
    open val statistikkContext by lazy {
        StatistikkContext(
            sessionFactory,
            personContext.personKlient,
            personContext.rolleForStrengtFortroligAdresseService,
            gitHash,
            clock,
        )
    }

    open val tiltakContext: TiltaksdeltakelseContext by lazy {
        TiltaksdeltakelseContext(
            texasClient = texasClient,
            personService = personContext.personService,
            sakService = sakContext.sakService,
            sessionFactory = sessionFactory,
            clock = clock,
        )
    }
    open val sakContext by lazy {
        SakContext(
            sessionFactory = sessionFactory,
            fellesSkjermingsklient = personContext.fellesSkjermingsklient,
            personService = personContext.personService,
            saksnummerGenerator = Configuration.saksnummerGenerator,
            clock = clock,
            oppdragsversjonForNyeSaker = Configuration.oppdragsversjonForNyeSaker,
            tillaterIdent = tillaterIdent,
        )
    }
    open val utbetalingContext by lazy {
        UtbetalingContext(
            sessionFactory = sessionFactory,
            genererVedtaksbrevForMeldekortKlient = dokumentContext.genererVedtaksbrevForMeldekortKlient,
            journalførMeldekortKlient = dokumentContext.journalførMeldekortKlient,
            dokumentdistribusjonsklient = dokumentContext.dokumentdistribusjonsklient,
            texasClient = texasClient,
            navIdentClient = personContext.navIdentClient,
            personService = personContext.personService,
            sakRepo = sakContext.sakRepo,
            clock = clock,
            navkontorService = navkontorService,
            statistikkService = statistikkContext.statistikkService,
            meterRegistry = meterRegistry,
            utbetalingerFølgesOppFra = utbetalingerFølgesOppFra,
            erProd = erProd,
        )
    }
    open val meldekortContext by lazy {
        MeldekortContext(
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
            genererVedtaksbrevForMeldekortKlient = dokumentContext.genererVedtaksbrevForMeldekortKlient,
            navIdentClient = personContext.navIdentClient,
            personService = personContext.personService,
        )
    }
    open val behandlingContext by lazy {
        BehandlingOgVedtakContext(
            sessionFactory = sessionFactory,
            meldekortbehandlingRepo = meldekortContext.meldekortbehandlingRepo,
            brukersMeldekortRepo = meldekortContext.brukersMeldekortRepo,
            meldeperiodeRepo = meldekortContext.meldeperiodeRepo,
            statistikkService = statistikkContext.statistikkService,
            journalførRammevedtaksbrevKlient = dokumentContext.journalførRammevedtaksbrevKlient,
            genererVedtaksbrevForInnvilgelseKlient = dokumentContext.genererVedtaksbrevForInnvilgelseKlient,
            genererVedtaksbrevForAvslagKlient = dokumentContext.genererVedtaksbrevForAvslagKlient,
            genererVedtaksbrevForStansKlient = dokumentContext.genererVedtaksbrevForStansKlient,
            genererVedtaksbrevForOpphørKlient = dokumentContext.genererVedtaksbrevForOpphørKlient,
            dokumentdistribusjonsklient = dokumentContext.dokumentdistribusjonsklient,
            personService = personContext.personService,
            navIdentClient = personContext.navIdentClient,
            sakService = sakContext.sakService,
            tiltaksdeltakelseKlient = tiltakContext.tiltaksdeltakelseKlient,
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
        )
    }

    open val klagebehandlingContext by lazy {
        KlagebehandlingContext(
            sessionFactory = sessionFactory,
            sakService = sakContext.sakService,
            clock = clock,
            validerJournalpostService = søknadContext.validerJournalpostService,
            hentJournalpostDokumentService = hentJournalpostDokumentService,
            personService = personContext.personService,
            navIdentClient = personContext.navIdentClient,
            genererKlagebrevKlient = dokumentContext.genererKlagebrevKlient,
            journalførKlagevedtaksbrevKlient = dokumentContext.journalførKlagevedtaksbrevKlient,
            dokumentdistribusjonsklient = dokumentContext.dokumentdistribusjonsklient,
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
            texasClient = texasClient,
            rammevedtakRepo = behandlingContext.rammevedtakRepo,
            meldekortvedtakRepo = utbetalingContext.meldekortvedtakRepo,
            statistikkService = statistikkContext.statistikkService,
        )
    }

    open val søknadContext by lazy {
        SøknadContext(
            sessionFactory = sessionFactory,
            rammebehandlingRepo = behandlingContext.rammebehandlingRepo,
            hentSaksopplysingerService = behandlingContext.hentSaksopplysingerService,
            sakService = sakContext.sakService,
            personService = personContext.personService,
            statistikkService = statistikkContext.statistikkService,
            clock = clock,
            safJournalpostClient = safJournalpostClient,
            personKlient = personContext.personKlient,
            texasClient = texasClient,
            rammevedtakRepo = behandlingContext.rammevedtakRepo,
            startSøknadsbehandlingService = behandlingContext.startSøknadsbehandlingService,
            delautomatiskBehandlingService = behandlingContext.delautomatiskBehandlingService,
            oppdaterSaksopplysningerService = behandlingContext.oppdaterSaksopplysningerService,
        )
    }

    open val datadelingContext by lazy {
        DatadelingContext(
            texasClient = texasClient,
            rammevedtakRepo = behandlingContext.rammevedtakRepo,
            rammebehandlingRepo = behandlingContext.rammebehandlingRepo,
            sakRepo = sakContext.sakRepo,
            meldekortbehandlingRepo = meldekortContext.meldekortbehandlingRepo,
            meldekortvedtakRepo = utbetalingContext.meldekortvedtakRepo,
            clock = clock,
        )
    }

    open val journalnotatContext by lazy {
        JournalnotatContext(
            rammevedtakRepo = behandlingContext.rammevedtakRepo,
            meldekortvedtakRepo = utbetalingContext.meldekortvedtakRepo,
            genererJournalnotatKlient = dokumentContext.genererJournalnotatKlient,
            journalførJournalnotatKlient = dokumentContext.journalførJournalnotatKlient,
            personService = personContext.personService,
            navIdentClient = personContext.navIdentClient,
            clock = clock,
        )
    }

    open val tilbakekrevingContext by lazy {
        TilbakekrevingContext(
            sessionFactory = sessionFactory,
            sakRepo = sakContext.sakRepo,
            sakService = sakContext.sakService,
            clock = clock,
            hendelsePolicy = tilbakekrevingshendelsePolicy,
        )
    }

    open val personhendelseContext by lazy {
        PersonhendelseContext(
            sessionFactory = sessionFactory,
            sakRepo = sakContext.sakRepo,
            personKlient = personContext.personKlient,
            statistikkService = statistikkContext.statistikkService,
            oppgaveKlient = oppgaveKlient,
            clock = clock,
        )
    }

    open val identhendelseContext by lazy {
        IdenthendelseContext(
            sessionFactory = sessionFactory,
            sakRepo = sakContext.sakRepo,
            søknadRepo = søknadContext.søknadRepo,
            statistikkService = statistikkContext.statistikkService,
            clock = clock,
            tillaterIdent = tillaterIdent,
        )
    }

    open val benkContext by lazy {
        BenkContext(
            sessionFactory = sessionFactory,
            tilgangskontrollService = tilgangskontrollService,
            adressebeskyttelseOgSkjermingService = personContext.adressebeskyttelseOgSkjermingService,
        )
    }

    val mottaBrukerutfyltMeldekortService by lazy {
        MottaBrukerutfyltMeldekortService(
            brukersMeldekortRepo = meldekortContext.brukersMeldekortRepo,
            meldeperiodeRepo = meldekortContext.meldeperiodeRepo,
            clock = clock,
        )
    }

    val gjenåpneSøknadsbehandlingContext by lazy {
        GjenåpneSøknadsbehandlingContext(
            sakService = sakContext.sakService,
            søknadService = søknadContext.søknadService,
            rammebehandlingRepo = behandlingContext.rammebehandlingRepo,
            hentSaksopplysingerService = behandlingContext.hentSaksopplysingerService,
            statistikkService = statistikkContext.statistikkService,
            sessionFactory = sessionFactory,
            clock = clock,
        )
    }

    val avbrytSøknadOgBehandlingContext by lazy {
        AvbrytSøknadOgBehandlingContext(
            sakService = sakContext.sakService,
            søknadService = søknadContext.søknadService,
            statistikkService = statistikkContext.statistikkService,
            sessionFactory = sessionFactory,
            clock = clock,
            rammebehandlingRepo = behandlingContext.rammebehandlingRepo,
        )
    }

    open val tilbakekrevingConsumer by lazy {
        TilbakekrevingConsumer(
            topic = Configuration.tilbakekrevingTopic,
            tilbakekrevingHendelseRepo = tilbakekrevingContext.tilbakekrevingHendelseRepo,
            clock = clock,
            loggDeserialiseringsfeilSomError = tilbakekrevingshendelsePolicy.loggDeserialiseringsfeilSomError,
            kafkaConfig = kafkaConfig(autoOffsetReset = "none"),
            meterRegistry = meterRegistry,
        )
    }
}
