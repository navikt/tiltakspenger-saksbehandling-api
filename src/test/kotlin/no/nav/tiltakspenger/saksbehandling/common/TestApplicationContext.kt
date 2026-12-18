package no.nav.tiltakspenger.saksbehandling.common

import io.micrometer.prometheusmetrics.PrometheusConfig
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry
import no.nav.tiltakspenger.libs.common.Bruker
import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.dato.mars
import no.nav.tiltakspenger.libs.kafka.avro.infra.AvroKafkaConfig
import no.nav.tiltakspenger.libs.kafka.infra.KafkaConfig
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.libs.periodisering.Periodisering
import no.nav.tiltakspenger.saksbehandling.arenavedtak.domene.ArenaSisteDagMedRettEtter
import no.nav.tiltakspenger.saksbehandling.arenavedtak.domene.ArenaStatistikkForMåned
import no.nav.tiltakspenger.saksbehandling.arenavedtak.domene.ArenaTPVedtak
import no.nav.tiltakspenger.saksbehandling.arenavedtak.domene.ArenaUtbetalingerForMåned
import no.nav.tiltakspenger.saksbehandling.arenavedtak.infra.TiltakspengerArenaFakeClient
import no.nav.tiltakspenger.saksbehandling.auth.infra.TexasClientFake
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangskontrollService
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.Tilgangsvurdering
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.infra.TilgangsmaskinFakeTestClient
import no.nav.tiltakspenger.saksbehandling.barnetillegg.AntallBarn
import no.nav.tiltakspenger.saksbehandling.behandling.domene.OppgaveKlient
import no.nav.tiltakspenger.saksbehandling.behandling.domene.PersonRepo
import no.nav.tiltakspenger.saksbehandling.behandling.domene.RammebehandlingRepo
import no.nav.tiltakspenger.saksbehandling.behandling.domene.RammevedtakRepo
import no.nav.tiltakspenger.saksbehandling.behandling.domene.SakRepo
import no.nav.tiltakspenger.saksbehandling.behandling.domene.SøknadRepo
import no.nav.tiltakspenger.saksbehandling.behandling.infra.setup.BehandlingOgVedtakContext
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkRepo
import no.nav.tiltakspenger.saksbehandling.benk.infra.setup.BenkContext
import no.nav.tiltakspenger.saksbehandling.datadeling.DatadelingClient
import no.nav.tiltakspenger.saksbehandling.datadeling.infra.client.DatadelingFakeKlient
import no.nav.tiltakspenger.saksbehandling.datadeling.infra.setup.DatadelingContext
import no.nav.tiltakspenger.saksbehandling.distribusjon.infra.DokumentdistribusjonsFakeKlient
import no.nav.tiltakspenger.saksbehandling.dokument.infra.GenererFakeVedtaksbrevForMeldekortKlient
import no.nav.tiltakspenger.saksbehandling.dokument.infra.GenererFakeVedtaksbrevKlient
import no.nav.tiltakspenger.saksbehandling.dokument.infra.setup.DokumentContext
import no.nav.tiltakspenger.saksbehandling.infra.setup.ApplicationContext
import no.nav.tiltakspenger.saksbehandling.infra.setup.Configuration
import no.nav.tiltakspenger.saksbehandling.journalføring.JournalpostId
import no.nav.tiltakspenger.saksbehandling.journalføring.infra.http.JournalførFakeKlagevedtakKlient
import no.nav.tiltakspenger.saksbehandling.journalføring.infra.http.JournalførFakeMeldekortKlient
import no.nav.tiltakspenger.saksbehandling.journalføring.infra.http.JournalførFakeRammevedtaksbrevKlient
import no.nav.tiltakspenger.saksbehandling.journalnotat.infra.GenererFakeJournalnotatKlient
import no.nav.tiltakspenger.saksbehandling.journalnotat.infra.JournalførFakeJournalnotatKlient
import no.nav.tiltakspenger.saksbehandling.journalpost.infra.SafJournalpostFakeClient
import no.nav.tiltakspenger.saksbehandling.klage.domene.KlagebehandlingRepo
import no.nav.tiltakspenger.saksbehandling.klage.domene.KlagevedtakRepo
import no.nav.tiltakspenger.saksbehandling.klage.infra.http.KabalClientFake
import no.nav.tiltakspenger.saksbehandling.klage.infra.setup.KlagebehandlingContext
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.BrukersMeldekortRepo
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortbehandlingRepo
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldeperiodeRepo
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.http.MeldekortApiFakeKlient
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.setup.MeldekortContext
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.tiltaksdeltakelse
import no.nav.tiltakspenger.saksbehandling.oppfølgingsenhet.NavkontorService
import no.nav.tiltakspenger.saksbehandling.oppfølgingsenhet.OppfølgingskontorFakeKlient
import no.nav.tiltakspenger.saksbehandling.oppgave.OppgaveId
import no.nav.tiltakspenger.saksbehandling.oppgave.infra.OppgaveFakeKlient
import no.nav.tiltakspenger.saksbehandling.person.EnkelPerson
import no.nav.tiltakspenger.saksbehandling.person.identhendelser.infra.setup.IdenthendelseContext
import no.nav.tiltakspenger.saksbehandling.person.identhendelser.kafka.IdenthendelseFakeProducer
import no.nav.tiltakspenger.saksbehandling.person.identhendelser.kafka.IdenthendelseProducer
import no.nav.tiltakspenger.saksbehandling.person.infra.http.FellesFakeSkjermingsklient
import no.nav.tiltakspenger.saksbehandling.person.infra.http.PersonFakeKlient
import no.nav.tiltakspenger.saksbehandling.person.infra.setup.PersonContext
import no.nav.tiltakspenger.saksbehandling.sak.IdGenerators
import no.nav.tiltakspenger.saksbehandling.sak.delteSaksnummerGenerator
import no.nav.tiltakspenger.saksbehandling.sak.infra.setup.SakContext
import no.nav.tiltakspenger.saksbehandling.saksbehandler.EntraProxyClient
import no.nav.tiltakspenger.saksbehandling.saksbehandler.EntraProxyFakeClient
import no.nav.tiltakspenger.saksbehandling.saksbehandler.FakeNavIdentClient
import no.nav.tiltakspenger.saksbehandling.statistikk.StatistikkContext
import no.nav.tiltakspenger.saksbehandling.statistikk.StatistikkRepo
import no.nav.tiltakspenger.saksbehandling.søknad.domene.SøknadApiKlient
import no.nav.tiltakspenger.saksbehandling.søknad.infra.http.SøknadApiFakeKlient
import no.nav.tiltakspenger.saksbehandling.søknad.infra.setup.SøknadContext
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.domene.TilbakekrevingBehandlingRepo
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.domene.TilbakekrevingHendelseRepo
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.infra.TilbakekrevingshendelsePolicy
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.infra.kafka.TilbakekrevingConsumer
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.infra.kafka.TilbakekrevingFakeProducer
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.infra.kafka.TilbakekrevingProducer
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.infra.setup.TilbakekrevingContext
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakelseIntern
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerRepo
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.tiltakshistorikk.TiltakshistorikkRepo
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.http.TiltaksdeltakelseFakeTestKlient
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.setup.TiltaksdeltakelseContext
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.MeldekortvedtakRepo
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Oppdragsversjon
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.UtbetalingRepo
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.UtbetalingskvitteringRepo
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.utbetalingsoversikt.UtbetalingsoversiktRepo
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.http.UtbetalingFakeKlient
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.http.utbetalingsoversikt.UtbetalingsoversiktFakeKlient
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.kafka.UtbetalingFakeProducer
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.setup.UtbetalingContext
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelse
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger.Dagpengeperiode
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.dagpenger.Dagpengesøknad
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.DagpengerFakeKlient
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.SokosUtbetaldataFakeClient
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.UngSakFakeKlient
import java.time.LocalDateTime
import java.util.UUID
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelse as LibsTiltaksdeltakelse

/**
 * Felles basisklasse for [TestApplicationContextMedInMemoryDb] og [TestApplicationContextMedPostgres].
 *
 * Erstatter alle eksterne klienter med fakes.
 * Subklassene velger kun hvilken type repo som brukes:
 * - Postgres-versjonen arver alle default Postgres-repoer fra [ApplicationContext]/de respektive Context-klassene.
 * - InMemory-versjonen overstyrer `*RepoOverride`-hookene med fake-repoer.
 *
 * ## Bruk i tester
 * Foretrukket inngang er via [withTestApplicationContext] / [withTestApplicationContextAndPostgres] i `TestApplicationContextEx.kt`, som setter opp Ktor-test-server og rydder opp etter seg.
 *
 * Typiske operasjoner på `tac` (= TestApplicationContext) i en test:
 * - `tac.leggTilPerson(fnr, person, tiltaksdeltakelse)` — registrer en person i alle relevante fakes
 * - `tac.leggTilBruker(token, bruker)` — knytt et token til en saksbehandler/systembruker
 * - `tac.leggTilJournalpost(jpId, fnr)` — registrer en journalpost
 * - `tac.tiltaksdeltakelse()` — generer en unik tiltaksdeltakelse
 * - `tac.lagToken()` — lag et unikt token for HTTP-kall
 *
 * ## Hvordan legge til et nytt repo som InMemory må kunne overstyre
 * 1. Lag `FooFakeRepo` (implementerer `FooRepo`).
 * 2. Legg til hook i base: `protected open val fooRepoOverride: FooRepo? = null`.
 * 3. Legg til override i riktig context-blokk i base:
 *    `override val fooRepo: FooRepo get() = fooRepoOverride ?: super.fooRepo`.
 * 4. I `TestApplicationContextMedInMemoryDb`: instansier fake-repoet og sett hooken:
 *    `private val fooFakeRepo = FooFakeRepo()` og `override val fooRepoOverride = fooFakeRepo`.
 *
 * `MedPostgres` trenger ingen endring — den arver Postgres-defaulten fra Context-klassen.
 */
sealed class TestApplicationContext(
    override val clock: TikkendeKlokke = TikkendeKlokke(),
    protected open val idGenerators: IdGenerators,
    open val tilgangsmaskinFakeClient: TilgangsmaskinFakeTestClient = TilgangsmaskinFakeTestClient(),
    /**
     * Eget register per testkontekst.
     * Et prosessnavn kan bare registreres én gang per register, så to kontekster som delte register ville kollidert på første jobb eller consumer med samme navn.
     * Prod-registeret i [no.nav.tiltakspenger.saksbehandling.prometheusMeterRegistry] er bundet til det globale Prometheus-registeret og skal aldri brukes her.
     */
    meterRegistry: PrometheusMeterRegistry = PrometheusMeterRegistry(PrometheusConfig.DEFAULT),
    private val oppdragsversjonForNyeSaker: Oppdragsversjon = Oppdragsversjon.V2,
    tillaterIdent: (Fnr) -> Boolean = Configuration::tillaterIdent,
    erProd: Boolean = false,
) : ApplicationContext(
    gitHash = "fake-git-hash",
    clock = clock,
    meterRegistry = meterRegistry,
    utbetalingerFølgesOppFra = null,
    tilbakekrevingshendelsePolicy = TilbakekrevingshendelsePolicy.BeholdAlle,
    erProd = erProd,
    tillaterIdent = tillaterIdent,
) {
    override fun kafkaConfig(autoOffsetReset: String) = KafkaConfig(kafkaBrokers = LOKAL_KAFKA_BROKER)

    override fun avroKafkaConfig(autoOffsetReset: String) = AvroKafkaConfig(
        kafkaConfig = KafkaConfig(kafkaBrokers = LOKAL_KAFKA_BROKER),
        schemaRegistryUrl = LOKAL_SCHEMA_REGISTRY,
    )

    protected open val journalpostIdGenerator by lazy { idGenerators.journalpostIdGenerator }
    protected open val dokumentInfoIdGeneratorGenerator by lazy { idGenerators.dokumentInfoIdGeneratorSerial }
    protected open val distribusjonIdGenerator by lazy { idGenerators.distribusjonIdGenerator }

    // ====== Fake-klienter for eksterne tjenester ======
    protected open val personFakeKlient by lazy { PersonFakeKlient(clock) }
    protected open val sokosUtbetaldataFakeClient by lazy { SokosUtbetaldataFakeClient() }
    protected open val ungSakFakeKlient by lazy { UngSakFakeKlient() }
    protected open val tiltakspengerArenaFakeClient by lazy { TiltakspengerArenaFakeClient() }
    protected open val dagpengerFakeKlient by lazy { DagpengerFakeKlient() }
    open val genererFakeVedtaksbrevForMeldekortKlient by lazy { GenererFakeVedtaksbrevForMeldekortKlient() }
    protected open val genererFakeVedtaksbrevKlient by lazy { GenererFakeVedtaksbrevKlient() }
    protected open val journalførFakeMeldekortKlient by lazy { JournalførFakeMeldekortKlient(journalpostIdGenerator) }
    protected open val journalførFakeRammevedtaksbrevKlient by lazy {
        JournalførFakeRammevedtaksbrevKlient(journalpostIdGenerator)
    }
    protected open val genererFakeJournalnotatKlient by lazy { GenererFakeJournalnotatKlient() }
    protected open val journalførFakeJournalnotatKlient by lazy { JournalførFakeJournalnotatKlient(journalpostIdGenerator) }
    protected open val journalførFakeKlagevedtaksbrevKlient by lazy {
        JournalførFakeKlagevedtakKlient(journalpostIdGenerator, dokumentInfoIdGeneratorGenerator)
    }
    protected open val dokumentdistribusjonsFakeKlient by lazy {
        DokumentdistribusjonsFakeKlient(distribusjonIdGenerator)
    }
    protected open val meldekortApiFakeKlient by lazy { MeldekortApiFakeKlient() }
    protected open val fellesFakeSkjermingsklient by lazy { FellesFakeSkjermingsklient() }
    protected open val fakeNavIdentClient by lazy { FakeNavIdentClient() }
    open val entraProxyFakeClient by lazy { EntraProxyFakeClient() }
    protected open val tiltaksdeltakelseFakeKlient: TiltaksdeltakelseFakeTestKlient by lazy {
        TiltaksdeltakelseFakeTestKlient()
    }
    protected open val safJournalpostFakeClient by lazy { SafJournalpostFakeClient(clock) }
    open val datadelingFakeKlient by lazy { DatadelingFakeKlient() }
    open val søknadApiFakeKlient by lazy { SøknadApiFakeKlient() }
    override val safJournalpostClient by lazy { safJournalpostFakeClient }
    override val sokosUtbetaldataClient by lazy { sokosUtbetaldataFakeClient }
    override val ungSakKlient by lazy { ungSakFakeKlient }
    override val tiltakspengerArenaClient by lazy { tiltakspengerArenaFakeClient }
    override val dagpengerKlient by lazy { dagpengerFakeKlient }

    /**
     * Lager et unikt token som knyttes til en bruker med [leggTilBruker].
     * [TexasClientFake] slår bare opp tokenet som en nøkkel og leser aldri innholdet, så tokenet trenger ikke være en signert JWT.
     * Å generere RSA-nøkler og signere JWT-er sto for over halvparten av CPU-tiden i testsuiten.
     * UUID sikrer at tokener aldri kolliderer på tvers av kontekster uten global muterbar tilstand.
     */
    fun lagToken(): String = "testtoken-${UUID.randomUUID()}"

    override val oppfølgingskontorKlient by lazy { OppfølgingskontorFakeKlient() }
    override val navkontorService: NavkontorService by lazy { NavkontorService(oppfølgingskontorKlient) }
    override val oppgaveKlient: OppgaveKlient by lazy {
        OppgaveFakeKlient(
            genererOppgaveId = { OppgaveId(idGenerators.oppgaveIdGenerator.getAndIncrement().toString()) },
        )
    }

    protected open val kabalClientFake by lazy { KabalClientFake(clock) }

    open val utbetalingsoversiktFakeKlient by lazy { UtbetalingsoversiktFakeKlient() }

    open val utbetalingFakeKlient by lazy {
        UtbetalingFakeKlient(
            sakRepo = sakContext.sakRepo,
            clock = clock,
            tilbakekrevingProducer = tilbakekrevingFakeProducer,
            skalStarteTilbakekrevinger = false,
        )
    }

    open val tilbakekrevingFakeProducer: TilbakekrevingFakeProducer by lazy {
        TilbakekrevingFakeProducer(
            tilbakekrevingHendelseRepo = tilbakekrevingContext.tilbakekrevingHendelseRepo,
            sakRepo = sakContext.sakRepo,
            clock = clock,
        )
    }

    open val identhendelseFakeProducer: IdenthendelseFakeProducer by lazy { IdenthendelseFakeProducer() }

    /**
     * Egne fangere per testkontekst, slik at tester kan asserte på linjene fra [TilgangskontrollService] uten å dele tilstand med andre tester.
     * Bare denne servicens sikkerlogg fanges; den delte [no.nav.tiltakspenger.libs.logging.Sikkerlogg] står urørt for resten av appen under testkjøring.
     */
    val tilgangskontrollLoggfanger = Loggfanger(TilgangskontrollService::class.java.name)

    val tilgangskontrollSikkerloggfanger = Sikkerloggfanger()

    override val tilgangskontrollService by lazy {
        TilgangskontrollService(
            tilgangsmaskinClient = tilgangsmaskinFakeClient,
            sakService = sakContext.sakService,
            log = tilgangskontrollLoggfanger,
            sikkerlogg = tilgangskontrollSikkerloggfanger,
        )
    }

    override val dokumentContext by lazy {
        object : DokumentContext(texasClient, clock) {
            override val dokumentdistribusjonsklient = dokumentdistribusjonsFakeKlient
            override val journalførMeldekortKlient = journalførFakeMeldekortKlient
            override val journalførRammevedtaksbrevKlient = journalførFakeRammevedtaksbrevKlient
            override val journalførKlagevedtaksbrevKlient = journalførFakeKlagevedtaksbrevKlient
            override val genererVedtaksbrevForMeldekortKlient = genererFakeVedtaksbrevForMeldekortKlient
            override val genererVedtaksbrevForInnvilgelseKlient = genererFakeVedtaksbrevKlient
            override val genererVedtaksbrevForAvslagKlient = genererFakeVedtaksbrevKlient
            override val genererVedtaksbrevForStansKlient = genererFakeVedtaksbrevKlient
            override val genererVedtaksbrevForOpphørKlient = genererFakeVedtaksbrevKlient
            override val genererKlagebrevKlient = genererFakeVedtaksbrevKlient
            override val genererJournalnotatKlient = genererFakeJournalnotatKlient
            override val journalførJournalnotatKlient = journalførFakeJournalnotatKlient
        }
    }

    // ====== Repo-override-hooks ======
    // Default null = bruk repoet til den respektive Context (Postgres-bakt).
    // InMemory-subklassen overstyrer med fake-repoer.
    protected open val personRepoOverride: PersonRepo? = null
    protected open val sakRepoOverride: SakRepo? = null
    protected open val benkRepoOverride: BenkRepo? = null
    protected open val tiltaksdeltakerRepoOverride: TiltaksdeltakerRepo? = null
    protected open val tiltakshistorikkRepoOverride: TiltakshistorikkRepo? = null
    protected open val statistikkRepoOverride: StatistikkRepo? = null
    protected open val søknadRepoOverride: SøknadRepo? = null
    protected open val meldekortbehandlingRepoOverride: MeldekortbehandlingRepo? = null
    protected open val meldeperiodeRepoOverride: MeldeperiodeRepo? = null
    protected open val brukersMeldekortRepoOverride: BrukersMeldekortRepo? = null
    protected open val rammevedtakRepoOverride: RammevedtakRepo? = null
    protected open val rammebehandlingRepoOverride: RammebehandlingRepo? = null
    protected open val klagebehandlingRepoOverride: KlagebehandlingRepo? = null
    protected open val klagevedtakRepoOverride: KlagevedtakRepo? = null
    protected open val meldekortvedtakRepoOverride: MeldekortvedtakRepo? = null
    protected open val utbetalingRepoOverride: UtbetalingRepo? = null
    protected open val utbetalingskvitteringRepoOverride: UtbetalingskvitteringRepo? = null
    protected open val utbetalingsoversiktRepoOverride: UtbetalingsoversiktRepo? = null
    protected open val tilbakekrevingHendelseRepoOverride: TilbakekrevingHendelseRepo? = null
    protected open val tilbakekrevingBehandlingRepoOverride: TilbakekrevingBehandlingRepo? = null

    // ====== Context-overstyringer ======
    // Eksterne klienter overstyres med fakes.
    // Repos kommer fra repo-override-hookene over, og faller tilbake til Context-ens default (Postgres-bakt) hvis hooken er null.

    override val personContext by lazy {
        object : PersonContext(sessionFactory, texasClient, clock) {
            override val personKlient = personFakeKlient
            override val fellesSkjermingsklient = fellesFakeSkjermingsklient
            override val navIdentClient = fakeNavIdentClient
            override val entraProxyClient: EntraProxyClient = entraProxyFakeClient
            override val personRepo: PersonRepo get() = personRepoOverride ?: super.personRepo
        }
    }

    override val statistikkContext by lazy {

        object : StatistikkContext(
            sessionFactory,
            personFakeKlient,
            personContext.rolleForStrengtFortroligAdresseService,
            gitHash,
            clock,
        ) {
            override val statistikkRepo: StatistikkRepo
                get() = statistikkRepoOverride ?: super.statistikkRepo
        }
    }

    override val søknadContext by lazy {

        object : SøknadContext(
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
        ) {
            override val søknadRepo: SøknadRepo get() = søknadRepoOverride ?: super.søknadRepo
            override val søknadApiKlient: SøknadApiKlient = søknadApiFakeKlient
        }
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
            override val tiltaksdeltakerRepo: TiltaksdeltakerRepo
                get() = tiltaksdeltakerRepoOverride ?: super.tiltaksdeltakerRepo
            override val tiltakshistorikkRepo: TiltakshistorikkRepo
                get() = tiltakshistorikkRepoOverride ?: super.tiltakshistorikkRepo
        }
    }

    override val sakContext by lazy {

        object : SakContext(
            sessionFactory = sessionFactory,
            personService = personContext.personService,
            fellesSkjermingsklient = personContext.fellesSkjermingsklient,
            // Dato-baserte saksnummer (LocalConfig.saksnummerGenerator) kolliderer under parallellkjøring, siden alle tester med samme klokkedato får samme startnummer og hentNesteSaksnummer gjør select-max-pluss-én uten lås.
            // Den delte, atomiske generatoren gir globalt unike saksnummer, og dato-prefiks-spørringen i hentNesteSaksnummer treffer da aldri.
            saksnummerGenerator = delteSaksnummerGenerator,
            clock = clock,
            oppdragsversjonForNyeSaker = oppdragsversjonForNyeSaker,
            tillaterIdent = tillaterIdent,
        ) {
            override val sakRepo: SakRepo get() = sakRepoOverride ?: super.sakRepo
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
            genererVedtaksbrevForMeldekortKlient = genererFakeVedtaksbrevForMeldekortKlient,
            navIdentClient = personContext.navIdentClient,
            personService = personContext.personService,
            statistikkService = statistikkContext.statistikkService,
        ) {
            override val meldekortApiHttpClient = meldekortApiFakeKlient
            override val meldekortbehandlingRepo: MeldekortbehandlingRepo
                get() = meldekortbehandlingRepoOverride ?: super.meldekortbehandlingRepo
            override val meldeperiodeRepo: MeldeperiodeRepo
                get() = meldeperiodeRepoOverride ?: super.meldeperiodeRepo
            override val brukersMeldekortRepo: BrukersMeldekortRepo
                get() = brukersMeldekortRepoOverride ?: super.brukersMeldekortRepo
            override val utbetalingRepo: UtbetalingRepo
                get() = utbetalingRepoOverride ?: super.utbetalingRepo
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
            genererVedtaksbrevForInnvilgelseKlient = genererFakeVedtaksbrevKlient,
            genererVedtaksbrevForAvslagKlient = genererFakeVedtaksbrevKlient,
            genererVedtaksbrevForStansKlient = genererFakeVedtaksbrevKlient,
            genererVedtaksbrevForOpphørKlient = genererFakeVedtaksbrevKlient,
            personService = personContext.personService,
            dokumentdistribusjonsklient = dokumentdistribusjonsFakeKlient,
            navIdentClient = personContext.navIdentClient,
            sakService = sakContext.sakService,
            tiltaksdeltakelseKlient = tiltaksdeltakelseFakeKlient,
            clock = clock,
            sokosUtbetaldataClient = sokosUtbetaldataFakeClient,
            ungSakKlient = ungSakFakeKlient,
            erProd = erProd,
            navkontorService = navkontorService,
            simulerService = utbetalingContext.simulerService,
            økonomisystemÅpningstider = utbetalingContext.økonomisystemÅpningstider,
            oppgaveKlient = oppgaveKlient,
            tiltakspengerArenaClient = tiltakspengerArenaFakeClient,
            dagpengerKlient = dagpengerFakeKlient,
            tiltaksdeltakerRepo = tiltakContext.tiltaksdeltakerRepo,
            tiltakshistorikkRepo = tiltakContext.tiltakshistorikkRepo,
            sakRepo = sakContext.sakRepo,
        ) {
            override val rammevedtakRepo: RammevedtakRepo
                get() = rammevedtakRepoOverride ?: super.rammevedtakRepo
            override val rammebehandlingRepo: RammebehandlingRepo
                get() = rammebehandlingRepoOverride ?: super.rammebehandlingRepo
        }
    }

    override val klagebehandlingContext by lazy {

        object : KlagebehandlingContext(
            sessionFactory = sessionFactory,
            sakService = sakContext.sakService,
            clock = clock,
            validerJournalpostService = søknadContext.validerJournalpostService,
            hentJournalpostDokumentService = hentJournalpostDokumentService,
            personService = personContext.personService,
            navIdentClient = personContext.navIdentClient,
            genererKlagebrevKlient = genererFakeVedtaksbrevKlient,
            journalførKlagevedtaksbrevKlient = journalførFakeKlagevedtaksbrevKlient,
            dokumentdistribusjonsklient = dokumentdistribusjonsFakeKlient,
            behandleSøknadPåNyttService = behandlingContext.behandleSøknadPåNyttService,
            startRevurderingService = behandlingContext.startRevurderingService,
            taRammebehandlingService = behandlingContext.taRammebehandlingService,
            overtaRammebehandlingService = behandlingContext.overtaRammebehandlingService,
            leggTilbakeRammebehandlingService = behandlingContext.leggTilbakeRammebehandlingService,
            settRammebehandlingPåVentService = behandlingContext.settRammebehandlingPåVentService,
            gjenopptaRammebehandlingService = behandlingContext.gjenopptaRammebehandlingService,
            statistikkService = statistikkContext.statistikkService,
            rammevedtakRepo = behandlingContext.rammevedtakRepo,
            taMeldekortbehandlingService = meldekortContext.taMeldekortbehandlingService,
            opprettMeldekortbehandlingService = meldekortContext.opprettMeldekortbehandlingService,
            meldekortbehandlingRepo = meldekortContext.meldekortbehandlingRepo,
            overtaMeldekortbehandlingService = meldekortContext.overtaMeldekortbehandlingService,
            leggTilbakeMeldekortbehandlingService = meldekortContext.leggTilbakeMeldekortbehandlingService,
            settMeldekortbehandlingPåVentService = meldekortContext.settMeldekortbehandlingPåVentService,
            gjenopptaMeldekortbehandlingService = meldekortContext.gjenopptaMeldekortbehandlingService,
            texasClient = texasClient,
            meldekortvedtakRepo = utbetalingContext.meldekortvedtakRepo,
        ) {
            override val kabalClient = kabalClientFake
            override val klagebehandlingRepo: KlagebehandlingRepo
                get() = klagebehandlingRepoOverride ?: super.klagebehandlingRepo
            override val klagevedtakRepo: KlagevedtakRepo
                get() = klagevedtakRepoOverride ?: super.klagevedtakRepo
        }
    }

    override val benkContext by lazy {
        object : BenkContext(
            sessionFactory = sessionFactory,
            tilgangskontrollService = tilgangskontrollService,
            adressebeskyttelseOgSkjermingService = personContext.adressebeskyttelseOgSkjermingService,
        ) {
            override val benkRepo: BenkRepo get() = benkRepoOverride ?: super.benkRepo
        }
    }

    val utbetalingFakeProducer by lazy { UtbetalingFakeProducer() }

    override val utbetalingContext by lazy {

        object : UtbetalingContext(
            sessionFactory = sessionFactory,
            genererVedtaksbrevForMeldekortKlient = genererFakeVedtaksbrevForMeldekortKlient,
            journalførMeldekortKlient = journalførFakeMeldekortKlient,
            dokumentdistribusjonsklient = dokumentdistribusjonsFakeKlient,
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
        ) {
            override val utbetalingsklient = utbetalingFakeKlient
            override val v3Simuleringsklient = utbetalingFakeKlient
            override val utbetalingProducer = utbetalingFakeProducer
            override val utbetalingsoversiktklient = utbetalingsoversiktFakeKlient
            override val meldekortvedtakRepo: MeldekortvedtakRepo
                get() = meldekortvedtakRepoOverride ?: super.meldekortvedtakRepo
            override val utbetalingRepo: UtbetalingRepo
                get() = utbetalingRepoOverride ?: super.utbetalingRepo
            override val utbetalingskvitteringRepo: UtbetalingskvitteringRepo
                get() = utbetalingskvitteringRepoOverride ?: super.utbetalingskvitteringRepo
            override val utbetalingsoversiktRepo: UtbetalingsoversiktRepo
                get() = utbetalingsoversiktRepoOverride ?: super.utbetalingsoversiktRepo
        }
    }

    override val datadelingContext by lazy {
        object : DatadelingContext(
            texasClient = texasClient,
            rammevedtakRepo = behandlingContext.rammevedtakRepo,
            rammebehandlingRepo = behandlingContext.rammebehandlingRepo,
            sakRepo = sakContext.sakRepo,
            meldekortbehandlingRepo = meldekortContext.meldekortbehandlingRepo,
            meldekortvedtakRepo = utbetalingContext.meldekortvedtakRepo,
            clock = clock,
        ) {
            override val datadelingKlient: DatadelingClient = datadelingFakeKlient
        }
    }

    override val tilbakekrevingContext by lazy {
        object : TilbakekrevingContext(
            sessionFactory = sessionFactory,
            sakRepo = sakContext.sakRepo,
            sakService = sakContext.sakService,
            clock = clock,
            hendelsePolicy = tilbakekrevingshendelsePolicy,
        ) {
            override val tilbakekrevingHendelseRepo: TilbakekrevingHendelseRepo
                get() = tilbakekrevingHendelseRepoOverride ?: super.tilbakekrevingHendelseRepo
            override val tilbakekrevingBehandlingRepo: TilbakekrevingBehandlingRepo
                get() = tilbakekrevingBehandlingRepoOverride ?: super.tilbakekrevingBehandlingRepo
            override val tilbakekrevingProducer: TilbakekrevingProducer get() = tilbakekrevingFakeProducer
        }
    }

    override val identhendelseContext by lazy {
        object : IdenthendelseContext(
            sessionFactory = sessionFactory,
            sakRepo = sakContext.sakRepo,
            søknadRepo = søknadContext.søknadRepo,
            statistikkService = statistikkContext.statistikkService,
            clock = clock,
            tillaterIdent = tillaterIdent,
        ) {
            override val identhendelseProducer: IdenthendelseProducer = identhendelseFakeProducer
        }
    }

    override val tilbakekrevingConsumer by lazy {
        TilbakekrevingConsumer(
            topic = Configuration.tilbakekrevingTopic,
            tilbakekrevingHendelseRepo = tilbakekrevingContext.tilbakekrevingHendelseRepo,
            clock = clock,
            loggDeserialiseringsfeilSomError = true,
            kafkaConfig = kafkaConfig(autoOffsetReset = "earliest"),
            meterRegistry = meterRegistry,
            log = null,
        )
    }

    // ====== Hjelpemetoder for tester ======

    /**
     * Genererer en ny [TiltaksdeltakelseIntern] med unik intern- og ekstern-id basert på [idGenerators].
     * Defaultene er en deltakelse som allerede har startet; send inn [periode] og [status] for en deltakelse som ikke har det.
     */
    fun tiltaksdeltakelse(
        periode: Periode = 1.januar(2023) til 31.mars(2023),
        status: TiltakDeltakerstatus = TiltakDeltakerstatus.Deltar,
    ): TiltaksdeltakelseIntern = idGenerators.søknadstiltakIdGenerator.tiltaksdeltakelse(
        periode = periode,
        status = status,
    )

    /** Søkers barn i folkeregisteret, se [PersonFakeKlient.barnAv]. */
    fun barnAv(fnr: Fnr): List<Fnr> = personFakeKlient.barnAv(fnr)

    /** Se [PersonFakeKlient.leggTilHistoriskFnr]. */
    fun leggTilHistoriskFnr(historisk: Fnr, gjeldende: Fnr) = personFakeKlient.leggTilHistoriskFnr(historisk, gjeldende)

    /** Overskriver personopplysningene i [PersonFakeKlient], f.eks. for å gi et barn kjent navn og fødselsdato. */
    fun leggTilPersonopplysning(person: EnkelPerson) {
        personFakeKlient.leggTilPersonopplysning(fnr = person.fnr, personopplysninger = person)
    }

    /**
     * Registrerer en person i alle nødvendige fake-klienter for at en test skal kunne behandle vedkommende:
     * - Personopplysninger ([PersonFakeKlient])
     * - Tiltaksdeltakelse ([TiltaksdeltakelseFakeTestKlient])
     * - Tilgangsvurdering (godkjent) ([TilgangsmaskinFakeTestClient])
     * - Tiltaksdeltaker-repo (idempotent — gjør ingenting hvis allerede registrert)
     */
    fun leggTilPerson(
        fnr: Fnr,
        person: EnkelPerson,
        tiltaksdeltakelse: TiltaksdeltakelseIntern,
    ) {
        personFakeKlient.leggTilPersonopplysning(fnr = fnr, personopplysninger = person)
        tiltaksdeltakelseFakeKlient.lagre(fnr = fnr, tiltaksdeltakelse = tiltaksdeltakelse)
        tilgangsmaskinFakeClient.leggTil(fnr, Tilgangsvurdering.Godkjent)
        if (tiltakContext.tiltaksdeltakerRepo.hentInternId(tiltaksdeltakelse.eksternDeltakelseId) == null) {
            tiltakContext.tiltaksdeltakerRepo.lagre(
                id = tiltaksdeltakelse.internDeltakelseId,
                eksternId = tiltaksdeltakelse.eksternDeltakelseId,
                tiltakskode = tiltaksdeltakelse.tiltakstype.name,
                // Alle kallsteder oppretter saken før personen legges til.
                sakId = sakContext.sakRepo.hentForFnr(fnr)!!.id,
            )
        }
    }

    /**
     * Knytter et token til en gitt [Bruker] i [TexasClientFake], slik at autentiserte HTTP-kall fra testen blir gjenkjent som brukeren.
     */
    fun leggTilBruker(token: String, bruker: Bruker<*, *>) {
        (texasClient as TexasClientFake).leggTilBruker(token, bruker)
    }

    /** Oppdaterer (eller fjerner med `null`) tiltaksdeltakelsen registrert i [TiltaksdeltakelseFakeTestKlient]. */
    fun oppdaterTiltaksdeltakelse(
        fnr: Fnr,
        tiltaksdeltakelse: TiltaksdeltakelseIntern?,
        tittel: String? = null,
        gjennomføringsnavn: String? = null,
    ) {
        tiltaksdeltakelseFakeKlient.lagre(
            fnr = fnr,
            tiltaksdeltakelse = tiltaksdeltakelse,
            tittel = tittel,
            gjennomføringsnavn = gjennomføringsnavn,
        )
    }

    /** Registrerer en deltakelse som fratar rett i [TiltaksdeltakelseFakeTestKlient], i tillegg til tiltaksdeltakelsene som gir rett. */
    fun leggTilTiltaksdeltakelseSomFratarRett(fnr: Fnr, deltakelse: LibsTiltaksdeltakelse.FratarRett) {
        tiltaksdeltakelseFakeKlient.lagreTiltaksdeltakelseSomFratarRett(fnr = fnr, deltakelse = deltakelse)
    }

    /**
     * Registrerer en journalpost i [SafJournalpostFakeClient] knyttet til gitt [fnr].
     * [datoOpprettet] `null` gir klokkas nå-tidspunkt ved oppslag.
     */
    fun leggTilJournalpost(journalpostId: JournalpostId, fnr: Fnr, datoOpprettet: LocalDateTime? = null) {
        safJournalpostFakeClient.addJournalpost(journalpostId, fnr, datoOpprettet)
    }

    /** Registrerer vedtakene [TiltakspengerArenaFakeClient] skal svare med for [fnr]. */
    fun leggTilTiltakspengevedtakFraArena(fnr: Fnr, vedtak: List<ArenaTPVedtak>) {
        tiltakspengerArenaFakeClient.leggTilVedtak(fnr = fnr, vedtak = vedtak)
    }

    /** Registrerer statistikken [TiltakspengerArenaFakeClient] skal svare med for [år]. */
    fun leggTilStatistikkFraArena(år: Int, statistikk: List<ArenaStatistikkForMåned>) {
        tiltakspengerArenaFakeClient.leggTilStatistikk(år = år, statistikk = statistikk)
    }

    /** Setter fordelingen på siste dag med rett [TiltakspengerArenaFakeClient] skal svare med. */
    fun settSisteDagMedRettFraArena(fordeling: ArenaSisteDagMedRettEtter) {
        tiltakspengerArenaFakeClient.settSisteDagMedRett(fordeling)
    }

    /** Registrerer utbetalingene [TiltakspengerArenaFakeClient] skal svare med for [år]. */
    fun leggTilUtbetalingerFraArena(år: Int, utbetalinger: List<ArenaUtbetalingerForMåned>) {
        tiltakspengerArenaFakeClient.leggTilUtbetalinger(år = år, utbetalinger = utbetalinger)
    }

    /** Registrerer dagpengeperiodene [DagpengerFakeKlient] skal svare med for [fnr]. */
    fun leggTilDagpengeperioder(fnr: Fnr, perioder: List<Dagpengeperiode>) {
        dagpengerFakeKlient.leggTilDagpengeperioder(fnr = fnr, perioder = perioder)
    }

    /** Registrerer dagpengesøknadene [DagpengerFakeKlient] skal svare med for [fnr]. */
    fun leggTilDagpengesøknader(fnr: Fnr, søknader: List<Dagpengesøknad>) {
        dagpengerFakeKlient.leggTilDagpengesøknader(fnr = fnr, søknader = søknader)
    }

    /** Registrerer ytelsene [SokosUtbetaldataFakeClient] skal svare med for [fnr]. */
    fun leggTilYtelserFraUtbetaldata(fnr: Fnr, ytelser: List<Ytelse>) {
        sokosUtbetaldataFakeClient.leggTilYtelser(fnr = fnr, ytelser = ytelser)
    }

    /**
     * Oppslagene mot [SokosUtbetaldataFakeClient], i mottatt rekkefølge.
     *
     * Når ung-sak er påslått, er `oppslagsperiode` i saksopplysningen den sammenslåtte perioden fra kildene som ble spurt, og ved framtidige perioder blir utbetaldata aldri spurt.
     * Opptaket viser derfor både om utbetaldata ble kalt og hvilken periode som ble sendt.
     */
    val utbetaldataOppslag: List<SokosUtbetaldataFakeClient.Oppslag> get() = sokosUtbetaldataFakeClient.oppslag

    /** Registrerer ytelsene [UngSakFakeKlient] skal svare med for [fnr]. */
    fun leggTilYtelserFraUngSak(fnr: Fnr, ytelser: List<Ytelse>) {
        ungSakFakeKlient.leggTilYtelser(fnr = fnr, ytelser = ytelser)
    }

    /** Oppslagene mot [UngSakFakeKlient], i mottatt rekkefølge. */
    val ungSakOppslag: List<UngSakFakeKlient.Oppslag> get() = ungSakFakeKlient.oppslag

    /** Forlengelsesbrevene [GenererFakeVedtaksbrevKlient] har generert, både forhåndsvisninger og journalførte brev. */
    val forlengelsesbrev: List<GenererFakeVedtaksbrevKlient.Forlengelsesbrev> get() = genererFakeVedtaksbrevKlient.forlengelsesbrev

    /** Avslagsbrevene [GenererFakeVedtaksbrevKlient] har generert, både forhåndsvisninger og journalførte brev. */
    val avslagsbrev: List<GenererFakeVedtaksbrevKlient.Avslagsbrev> get() = genererFakeVedtaksbrevKlient.avslagsbrev

    /** Barnetillegget i søknads- og revurderingsbrevene [GenererFakeVedtaksbrevKlient] har forhåndsvist. */
    val forhåndsvistBarnetillegg: List<Periodisering<AntallBarn>?> get() = genererFakeVedtaksbrevKlient.forhåndsvistBarnetillegg
}
