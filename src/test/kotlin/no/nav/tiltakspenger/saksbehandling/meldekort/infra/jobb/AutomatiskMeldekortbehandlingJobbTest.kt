package no.nav.tiltakspenger.saksbehandling.meldekort.infra.jobb

import arrow.core.nonEmptyListOf
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.server.testing.ApplicationTestBuilder
import kotlinx.coroutines.test.runTest
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.NonBlankString.Companion.toNonBlankString
import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.common.fixedClockAt
import no.nav.tiltakspenger.libs.common.getOrFail
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.common.plus
import no.nav.tiltakspenger.libs.dato.april
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.dato.mai
import no.nav.tiltakspenger.libs.dato.mars
import no.nav.tiltakspenger.libs.meldekort.BrukerutfyltMeldekortDTO
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.behandling.domene.AntallDagerForMeldeperiode
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Omgjøringsresultat
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Revurderingsresultat
import no.nav.tiltakspenger.saksbehandling.common.IsolatedDatabaseTest
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContext
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContext
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.felles.Forsøkshistorikk
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.brukersmeldekort.BrukersMeldekort
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.brukersmeldekort.BrukersMeldekort.BrukersMeldekortDag
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.brukersmeldekort.BrukersMeldekort.Companion.MAKS_GODKJENT_FRAVÆR_DAGER
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.brukersmeldekort.InnmeldtStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortBehandletAutomatisk
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortBehandletAutomatiskStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortUnderBehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortbehandlingStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.avbryt.AvbrytMeldekortbehandlingKommando
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.skalHaAkkumulatorKlarTilBehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandlingIverksatt
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldeperiode.Meldeperiode
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.nyOpprettetMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.oppdatertMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.httpKlientUventetStatus
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.objectmothers.søknadsbehandlingIverksattMedMeldeperioder
import no.nav.tiltakspenger.saksbehandling.objectmothers.tilSendMeldekortTilBeslutterKommando
import no.nav.tiltakspenger.saksbehandling.oppgave.infra.OppgaveFakeKlient
import no.nav.tiltakspenger.saksbehandling.person.infra.http.FellesFakeSkjermingsklient
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettRevurderingInnvilgelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgBehandleMeldekortAutomatisk
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgStartRevurderingInnvilgelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgStartRevurderingOmgjøring
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgStartRevurderingStans
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.mottaMeldekortMedForMyeFravær
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.mottaMeldekortRequest
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.tilUtfyltFraBruker
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.statistikk.hentSaksstatistikk
import no.nav.tiltakspenger.saksbehandling.statistikk.saksstatistikk.StatistikkBehandlingType
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.KunneIkkeSimulere
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Simuleringsdag
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

class AutomatiskMeldekortbehandlingJobbTest {
    val clock = TikkendeKlokke(fixedClockAt(1.april(2025).atTime(12, 0)))
    val vedtaksperiode = Periode(6.januar(2025), 31.mars(2025))

    /**
     * Grunnsettet for [no.nav.tiltakspenger.saksbehandling.meldekort.infra.repo.MeldekortbehandlingPostgresRepo] sin mapping av [MeldekortBehandletAutomatisk] og brukers meldekort.
     * Derfor kjører den mot postgres, mens resten av fila kjører in-memory.
     * Hele tilstanden bygges gjennom prodstiene med [iverksettSøknadsbehandlingOgBehandleMeldekortAutomatisk].
     *
     * Isolert fordi jobben henter brukers meldekort på tvers av alle saker.
     * Mot det delte skjemaet ville den behandlet meldekort andre tester har lagt inn.
     *
     * Klokka må stå på en hverdag innenfor økonomisystemets åpningstider, ellers hopper jobben over alle meldekort.
     * Standardklokka (1. mai) er både helligdag og utenfor åpningstidene.
     */
    @Test
    @IsolatedDatabaseTest
    fun `skal behandle brukers meldekort automatisk ved behandlesAutomatisk=true`() {
        withTestApplicationContextAndPostgres(
            clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0))),
            runIsolated = true,
        ) { tac ->
            val (sak, brukersMeldekort) = iverksettSøknadsbehandlingOgBehandleMeldekortAutomatisk(tac = tac)

            val meldekortbehandlinger = tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id)!!
            val sisteMeldekortbehandling = meldekortbehandlinger.sisteGodkjenteMeldekort!!

            sisteMeldekortbehandling.shouldBeInstanceOf<MeldekortBehandletAutomatisk>()
            sisteMeldekortbehandling.brukersMeldekort.id shouldBe brukersMeldekort.id
            sisteMeldekortbehandling.brukersMeldekort.behandlingId shouldBe sisteMeldekortbehandling.id
            // Team Sak vil bare ha de manuelle meldekortbehandlingene i saksstatistikken.
            tac.sessionFactory.hentSaksstatistikk(sak.id).none { it.behandlingType == StatistikkBehandlingType.MELDEKORT } shouldBe true

            // En annen sak der bruker melder tre dager med godkjent fravær.
            // Jobben avviser meldekortet og skriver statusen tilbake på raden — grunnsettet for `oppdaterAutomatiskBehandletStatus`.
            val (sakMedForMyeFravær) = iverksettSøknadsbehandling(tac = tac)
            val (_, meldekortMedForMyeFravær) = mottaMeldekortMedForMyeFravær(tac, sakMedForMyeFravær)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)

            val lagret = tac.meldekortContext.brukersMeldekortRepo.hentForMeldekortId(meldekortMedForMyeFravær.id)!!
            lagret.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.FOR_MANGE_DAGER_GODKJENT_FRAVÆR
            // Markert som ikke-automatisk, slik at jobben ikke plukker den opp igjen.
            lagret.behandlesAutomatisk shouldBe false
            // Første innsending i kjeden er ikke en korrigering, og prioriteres ikke.
            lagret.prioritering shouldBe null
            tac.meldekortContext.meldekortbehandlingRepo.skalHaAkkumulatorKlarTilBehandling(sakMedForMyeFravær.id, meldekortMedForMyeFravær.id)
        }
    }

    @Test
    fun `skal ikke behandle automatisk ved behandlesAutomatisk=false`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val automatiskMeldekortbehandlingJobb = tac.meldekortContext.automatiskMeldekortbehandlingJobb

                val sak =
                    tac.søknadsbehandlingIverksattMedMeldeperioder(
                        periode = vedtaksperiode,
                        clock = clock,
                    )

                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = false,
                    sakId = sak.id,
                    meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode(),
                )

                brukersMeldekortRepo.lagre(brukersMeldekort)

                automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock)

                val meldekortbehandlinger = meldekortbehandlingRepo.hentForSakId(sak.id)

                meldekortbehandlinger shouldBe null
            }
        }
    }

    @Test
    fun `skal ikke behandle automatisk med for mange dager registrert`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->

                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val automatiskMeldekortbehandlingJobb =
                    tac.meldekortContext.automatiskMeldekortbehandlingJobb
                val sak =
                    tac.søknadsbehandlingIverksattMedMeldeperioder(
                        periode = vedtaksperiode,
                        clock = clock,
                    )

                val meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode()
                val førsteDag = meldeperiode.periode.fraOgMed

                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = meldeperiode,
                    dager = List(14) {
                        BrukersMeldekort.BrukersMeldekortDag(
                            dato = førsteDag.plusDays(it.toLong()),
                            status = if (it < 11) InnmeldtStatus.DELTATT_UTEN_LØNN_I_TILTAKET else InnmeldtStatus.IKKE_BESVART,
                        )
                    },
                )

                brukersMeldekortRepo.lagre(brukersMeldekort)
                automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock)

                meldekortbehandlingRepo.skalHaAkkumulatorKlarTilBehandling(sak.id, brukersMeldekort.id)
            }
        }
    }

    @Test
    fun `skal kun behandle det neste meldekortet på en sak for hvert kall`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val automatiskMeldekortbehandlingJobb = tac.meldekortContext.automatiskMeldekortbehandlingJobb
                val sak =
                    tac.søknadsbehandlingIverksattMedMeldeperioder(
                        periode = vedtaksperiode,
                        clock = clock,
                    )

                val brukersMeldekort1 = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode(),
                )

                val brukersMeldekort2 = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = sak.meldeperiodeKjeder[1].hentSisteMeldeperiode(),
                )

                brukersMeldekortRepo.lagre(brukersMeldekort1)
                brukersMeldekortRepo.lagre(brukersMeldekort2)

                automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock)

                val meldekortbehandlinger = meldekortbehandlingRepo.hentForSakId(sak.id)!!

                meldekortbehandlinger.godkjenteMeldekort.size shouldBe 1
                meldekortbehandlinger.sisteGodkjenteMeldekort.shouldBeInstanceOf<MeldekortBehandletAutomatisk>()
                (meldekortbehandlinger.sisteGodkjenteMeldekort as MeldekortBehandletAutomatisk).brukersMeldekort.id shouldBe brukersMeldekort1.id

                automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(
                    clock.plus(
                        1,
                        ChronoUnit.MINUTES,
                    ),
                )

                val meldekortbehandlingerNeste = meldekortbehandlingRepo.hentForSakId(sak.id)!!

                meldekortbehandlingerNeste.godkjenteMeldekort.size shouldBe 2
                meldekortbehandlingerNeste.sisteGodkjenteMeldekort.shouldBeInstanceOf<MeldekortBehandletAutomatisk>()
                (meldekortbehandlingerNeste.sisteGodkjenteMeldekort as MeldekortBehandletAutomatisk).brukersMeldekort.id shouldBe brukersMeldekort2.id
            }
        }
    }

    @Test
    fun `skal ikke behandle korrigering automatisk etter stengetid neste virkedag etter at første meldekort ble behandlet`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val automatiskMeldekortbehandlingJobb =
                    tac.meldekortContext.automatiskMeldekortbehandlingJobb
                val sak =
                    tac.søknadsbehandlingIverksattMedMeldeperioder(
                        periode = vedtaksperiode,
                        clock = clock,
                    )

                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode(),
                    mottatt = nå(clock),
                )

                brukersMeldekortRepo.lagre(brukersMeldekort)
                automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock)

                // Første meldekort ble behandlet tirsdag 1. april, så fristen for automatisk korrigering er onsdag 2. april kl 20:50.
                // Det er behandlingstidspunktet som teller, så korrigeringen avvises selv om den ble mottatt før fristen.
                val brukersMeldekortDuplikat = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode(),
                    mottatt = 2.april(2025).atTime(16, 0),
                )

                brukersMeldekortRepo.lagre(brukersMeldekortDuplikat)

                automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(fixedClockAt(3.april(2025).atTime(8, 0)))

                val meldekortbehandlinger = meldekortbehandlingRepo.hentForSakId(sak.id)

                meldekortbehandlinger!!.godkjenteMeldekort.size shouldBe 1

                brukersMeldekortRepo
                    .hentForMeldekortId(brukersMeldekort.id)!!
                    .behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.BEHANDLET
                brukersMeldekortRepo
                    .hentForMeldekortId(brukersMeldekortDuplikat.id)!!
                    .behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.FOR_SENT_Å_KORRIGERE
            }
        }
    }

    @Test
    fun `skal ikke behandle brukers meldekort automatisk utenfor økonomisystemets åpningstider`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val automatiskMeldekortbehandlingJobb =
                    tac.meldekortContext.automatiskMeldekortbehandlingJobb
                val nå = LocalDate.now(clock)
                val mandag = nå.with(DayOfWeek.MONDAY)

                val sak =
                    tac.søknadsbehandlingIverksattMedMeldeperioder(
                        periode = vedtaksperiode,
                        clock = clock,
                    )

                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode(),
                )

                brukersMeldekortRepo.lagre(brukersMeldekort)

                for (dagOffset in DayOfWeek.MONDAY.ordinal..DayOfWeek.FRIDAY.ordinal) {
                    val dag = mandag.plusDays(dagOffset.toLong())
                    val klokken0559 = fixedClockAt(dag.atTime(5, 59))
                    val klokken2100 = fixedClockAt(dag.atTime(21, 0))
                    val klokken2101 = fixedClockAt(dag.atTime(21, 1))

                    automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock = klokken0559)
                    automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock = klokken2100)
                    automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock = klokken2101)
                }

                // Lørdag kan økonomisystemet være åpent 07:10-17:50, så vi tester bare tidspunktene utenfor.
                val lørdag = mandag.with(DayOfWeek.SATURDAY)
                automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock = fixedClockAt(lørdag.atTime(7, 9)))
                automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock = fixedClockAt(lørdag.atTime(17, 50)))

                val søndag = mandag.with(DayOfWeek.SUNDAY)
                automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock = fixedClockAt(søndag.atTime(12, 0)))

                meldekortbehandlingRepo.hentForSakId(sak.id) shouldBe null
            }
        }
    }

    @Test
    fun `skal behandle meldekort automatisk når økonomisystemet muligens er åpent og simuleringen går gjennom`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )
                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode(),
                    mottatt = nå(clock),
                )
                tac.meldekortContext.brukersMeldekortRepo.lagre(brukersMeldekort)

                tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(
                    clock = muligÅpentKlokke(),
                )

                tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id)!!.sisteGodkjenteMeldekort!!
                    .shouldBeInstanceOf<MeldekortBehandletAutomatisk>()
                    .simulering shouldNotBe null
                tac.meldekortContext.brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!
                    .behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.BEHANDLET
            }
        }
    }

    /** Lørdag 5. april 2025 er økonomisystemet muligens åpent 07:10-17:50, så det er plass til hele pauserekka. */
    @Test
    fun `skal sette jobben på stadig lengre pause uten å lagre forsøket når økonomisystemet muligens er åpent og simuleringen svarer stengt`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val jobb = tac.meldekortContext.automatiskMeldekortbehandlingJobb
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )
                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode(),
                    mottatt = nå(clock),
                )
                brukersMeldekortRepo.lagre(brukersMeldekort)

                var sisteKjøring = 5.april(2025).atTime(7, 10)
                tac.utbetalingFakeKlient.simulerFeil = stengt
                jobb.behandleBrukersMeldekort(clock = fixedClockAt(sisteKjøring))

                meldekortbehandlingRepo.hentForSakId(sak.id) shouldBe null
                // Forsøket lagres ikke, slik at det ikke teller mot maksgrensen for nye forsøk.
                brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!.let {
                    it.behandlesAutomatisk shouldBe true
                    it.behandletAutomatiskStatus shouldBe brukersMeldekort.behandletAutomatiskStatus
                    it.behandletAutomatiskForsøkshistorikk shouldBe brukersMeldekort.behandletAutomatiskForsøkshistorikk
                }

                // Simuleringen virker like før hver pause er over, men jobben står på pause; når pausen er over, svarer den stengt igjen.
                // Etter fem pauser på rad varer hver pause like lenge som den femte.
                val pauser = listOf(5L, 15L, 30L, 45L, 60L, 60L)
                pauser.forEachIndexed { index, minutter ->
                    val pauseSlutt = sisteKjøring.plusMinutes(minutter)
                    tac.utbetalingFakeKlient.simulerFeil = null
                    jobb.behandleBrukersMeldekort(clock = fixedClockAt(pauseSlutt.minusSeconds(1)))
                    meldekortbehandlingRepo.hentForSakId(sak.id) shouldBe null

                    tac.utbetalingFakeKlient.simulerFeil = if (index == pauser.lastIndex) null else stengt
                    jobb.behandleBrukersMeldekort(clock = fixedClockAt(pauseSlutt))
                    sisteKjøring = pauseSlutt
                }

                meldekortbehandlingRepo.hentForSakId(sak.id)!!.sisteGodkjenteMeldekort!!
                    .shouldBeInstanceOf<MeldekortBehandletAutomatisk>()
                    .brukersMeldekort.id shouldBe brukersMeldekort.id
            }
        }
    }

    @Test
    fun `skal starte pauserekka på nytt når simuleringen ikke lenger svarer stengt`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val jobb = tac.meldekortContext.automatiskMeldekortbehandlingJobb
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo

                suspend fun lagreMeldekort(): Sak {
                    val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                        periode = vedtaksperiode,
                        clock = clock,
                    )
                    tac.meldekortContext.brukersMeldekortRepo.lagre(
                        ObjectMother.brukersMeldekort(
                            behandlesAutomatisk = true,
                            sakId = sak.id,
                            meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode(),
                            mottatt = nå(clock),
                        ),
                    )
                    return sak
                }

                // To stengt-svar på rad gir en pause på 15 minutter, til 18:20.
                val førsteSak = lagreMeldekort()
                tac.utbetalingFakeKlient.simulerFeil = stengt
                jobb.behandleBrukersMeldekort(clock = fixedClockAt(1.april(2025).atTime(18, 0)))
                jobb.behandleBrukersMeldekort(clock = fixedClockAt(1.april(2025).atTime(18, 5)))
                tac.utbetalingFakeKlient.simulerFeil = null
                jobb.behandleBrukersMeldekort(clock = fixedClockAt(1.april(2025).atTime(18, 20)))
                meldekortbehandlingRepo.hentForSakId(førsteSak.id) shouldNotBe null

                // Etter at simuleringen gikk gjennom, gir neste stengt-svar igjen en pause på 5 minutter.
                val andreSak = lagreMeldekort()
                tac.utbetalingFakeKlient.simulerFeil = stengt
                jobb.behandleBrukersMeldekort(clock = fixedClockAt(1.april(2025).atTime(18, 21)))
                tac.utbetalingFakeKlient.simulerFeil = null
                jobb.behandleBrukersMeldekort(clock = fixedClockAt(1.april(2025).atTime(18, 25, 59)))
                meldekortbehandlingRepo.hentForSakId(andreSak.id) shouldBe null
                jobb.behandleBrukersMeldekort(clock = fixedClockAt(1.april(2025).atTime(18, 26)))
                meldekortbehandlingRepo.hentForSakId(andreSak.id) shouldNotBe null
            }
        }
    }

    @Test
    fun `skal vente uten å lagre forsøket mens saken migreres til oppdragsversjon 3`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )
                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode(),
                    mottatt = nå(clock),
                )
                brukersMeldekortRepo.lagre(brukersMeldekort)

                tac.utbetalingFakeKlient.simulerFeil = KunneIkkeSimulere.SakenMigreres
                tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock = clock)

                tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id) shouldBe null
                brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!.behandletAutomatiskForsøkshistorikk shouldBe
                    brukersMeldekort.behandletAutomatiskForsøkshistorikk

                tac.utbetalingFakeKlient.simulerFeil = null
                tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock = clock)
                tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id)!!.sisteGodkjenteMeldekort!!
                    .shouldBeInstanceOf<MeldekortBehandletAutomatisk>()
                    .brukersMeldekort.id shouldBe brukersMeldekort.id
            }
        }
    }

    @Test
    fun `skal kreve simulering for førstegangsbehandling både når økonomisystemet muligens og antatt er åpent`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )
                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode(),
                    mottatt = nå(clock),
                )
                brukersMeldekortRepo.lagre(brukersMeldekort)

                tac.utbetalingFakeKlient.simulerFeil = KunneIkkeSimulere.UkjentFeil(
                    httpKlientUventetStatus(statusCode = 500, body = "simulering feilet"),
                )
                tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(
                    clock = muligÅpentKlokke(),
                )

                tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id) shouldBe null
                brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!.let {
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.SIMULERING_FEILET
                    it.behandlesAutomatisk shouldBe true
                }

                tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(
                    clock = fixedClockAt(2.april(2025).atTime(8, 0)),
                )

                tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id) shouldBe null
                brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!.let {
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.SIMULERING_FEILET
                    it.behandlesAutomatisk shouldBe true
                }

                tac.utbetalingFakeKlient.simulerFeil = null
                tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(
                    clock = fixedClockAt(2.april(2025).atTime(9, 0)),
                )

                tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id)!!.sisteGodkjenteMeldekort!!
                    .shouldBeInstanceOf<MeldekortBehandletAutomatisk>()
                    .simulering shouldNotBe null
            }
        }
    }

    /** Tirsdag kl 18, etter antatt stengetid, men før økonomisystemet senest stenger. */
    private fun muligÅpentKlokke() = fixedClockAt(1.april(2025).atTime(18, 0))

    private val stengt = KunneIkkeSimulere.Stengt(httpKlientUventetStatus(statusCode = 502, body = "simulering stengt"))

    @Test
    fun `skal prøve på nytt etter 1 minutt etter første feilede forsøk`() {
        skalVenteTilNesteForsøk(tidligereForsøk = 0, forventetVentetid = Duration.ofMinutes(1))
    }

    @Test
    fun `skal prøve på nytt etter 5 minutter etter sjette feilede forsøk`() {
        skalVenteTilNesteForsøk(tidligereForsøk = 5, forventetVentetid = Duration.ofMinutes(5))
    }

    @Test
    fun `skal prøve på nytt etter 15 minutter (max delay) etter sjuende feilede forsøk og senere`() {
        skalVenteTilNesteForsøk(tidligereForsøk = 6, forventetVentetid = Duration.ofMinutes(15))
        skalVenteTilNesteForsøk(tidligereForsøk = 9, forventetVentetid = Duration.ofMinutes(15))
    }

    /**
     * Lar jobben feile ett forsøk og kontrollerer at neste forsøk lagres med forventet ventetid.
     * Jobben skal ikke hente meldekortet før neste forsøk, men skal prøve på nytt akkurat da.
     */
    private fun skalVenteTilNesteForsøk(tidligereForsøk: Long, forventetVentetid: Duration) {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val jobb = tac.meldekortContext.automatiskMeldekortbehandlingJobb

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )

                val forsøk = nå(clock)
                // Andre kjede feiler med MÅ_BEHANDLE_FØRSTE_KJEDE, som prøves på nytt.
                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    sakId = sak.id,
                    meldeperiode = sak.meldeperiodeKjeder[1].hentSisteMeldeperiode(),
                    behandlesAutomatisk = true,
                    mottatt = forsøk,
                    behandletAutomatiskForsøkshistorikk = Forsøkshistorikk(
                        forrigeForsøk = if (tidligereForsøk == 0L) null else forsøk.minusMinutes(15),
                        nesteForsøk = forsøk,
                        antallForsøk = tidligereForsøk,
                    ),
                )
                brukersMeldekortRepo.lagre(brukersMeldekort)

                fun historikk() = brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!.behandletAutomatiskForsøkshistorikk

                jobb.behandleBrukersMeldekort(clock = fixedClockAt(forsøk))
                val etterFeiletForsøk = historikk()
                etterFeiletForsøk shouldBe Forsøkshistorikk(
                    forrigeForsøk = forsøk,
                    nesteForsøk = forsøk.plus(forventetVentetid),
                    antallForsøk = tidligereForsøk + 1,
                )

                jobb.behandleBrukersMeldekort(clock = fixedClockAt(etterFeiletForsøk.nesteForsøk.minusSeconds(1)))
                historikk() shouldBe etterFeiletForsøk

                jobb.behandleBrukersMeldekort(clock = fixedClockAt(etterFeiletForsøk.nesteForsøk))
                historikk().antallForsøk shouldBe tidligereForsøk + 2
            }
        }
    }

    @Test
    fun `skal ikke prøve på nytt ved status som ikke skal retries (feks FOR_SENT_Å_KORRIGERE)`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )

                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    sakId = sak.id,
                    meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode(),
                    behandlesAutomatisk = true,
                    mottatt = nå(clock),
                )
                brukersMeldekortRepo.lagre(brukersMeldekort)
                service.behandleBrukersMeldekort(clock)

                // Duplikat for samme meldeperiode etter at korrigeringsvinduet er omme -> vil feile med FOR_SENT_Å_KORRIGERE
                val duplikat = ObjectMother.brukersMeldekort(
                    sakId = sak.id,
                    meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode(),
                    behandlesAutomatisk = true,
                    mottatt = 3.april(2025).atTime(12, 0),
                )
                brukersMeldekortRepo.lagre(duplikat)
                val etterKorrigeringsvinduet = fixedClockAt(duplikat.mottatt)
                service.behandleBrukersMeldekort(etterKorrigeringsvinduet)

                val lagretDuplikat = brukersMeldekortRepo.hentForMeldekortId(duplikat.id)!!
                lagretDuplikat.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.FOR_SENT_Å_KORRIGERE
                // Skal være markert som ikke-automatisk, slik at den ikke plukkes opp igjen
                lagretDuplikat.behandlesAutomatisk shouldBe false

                // Selv langt frem i tid (godt over maxDelay) skal den ikke retries
                service.behandleBrukersMeldekort(clock = fixedClockAt(nå(etterKorrigeringsvinduet).plusHours(1)))
                meldekortbehandlingRepo.hentForSakId(sak.id)!!.godkjenteMeldekort.size shouldBe 1
            }
        }
    }

    @Test
    fun `skal ikke behandle brukers meldekort som venter på neste forsøk`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val automatiskMeldekortbehandlingJobb =
                    tac.meldekortContext.automatiskMeldekortbehandlingJobb
                val nå = nå(clock)

                val sak =
                    tac.søknadsbehandlingIverksattMedMeldeperioder(
                        periode = vedtaksperiode,
                        clock = clock,
                    )

                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    sakId = sak.id,
                    meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode(),
                    behandlesAutomatisk = true,
                    behandletAutomatiskStatus = MeldekortBehandletAutomatiskStatus.UKJENT_FEIL,
                    behandletAutomatiskForsøkshistorikk = Forsøkshistorikk.opprett(clock = clock)
                        .inkrementer(clock = clock),
                )

                brukersMeldekortRepo.lagre(brukersMeldekort)

                val nesteDag = fixedClockAt(nå.plusSeconds(30))
                automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock = nesteDag)

                meldekortbehandlingRepo.hentForSakId(sak.id) shouldBe null
            }
        }
    }

    /**
     * Meldekortet mottas fredag 4. april 2025 kl 12, og helgen telles ikke med.
     * Fristen for nye forsøk går derfor ut tirsdag 8. april kl 12.
     */
    @Test
    fun `skal slutte å prøve på nytt etter MAKS_DELAY_FOR_AUTOMATISK_BEHANDLING uten å telle med helgen`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )

                // Bruker andre kjede slik at behandlingen faller tilbake på en retry-bar status (MÅ_BEHANDLE_FØRSTE_KJEDE)
                val mottatt = 4.april(2025).atTime(12, 0)
                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    sakId = sak.id,
                    meldeperiode = sak.meldeperiodeKjeder[1].hentSisteMeldeperiode(),
                    behandlesAutomatisk = true,
                    mottatt = mottatt,
                )
                brukersMeldekortRepo.lagre(brukersMeldekort)

                // Innenfor MAKS_DELAY (2 virkedager etter mottatt) -> skal forbli markert for automatisk retry
                service.behandleBrukersMeldekort(clock = fixedClockAt(8.april(2025).atTime(11, 0)))

                brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!.let {
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.MÅ_BEHANDLE_FØRSTE_KJEDE
                    it.behandlesAutomatisk shouldBe true
                }

                // Etter MAKS_DELAY (mer enn 2 virkedager siden mottatt) -> skal ikke prøves automatisk på nytt
                service.behandleBrukersMeldekort(clock = fixedClockAt(8.april(2025).atTime(12, 0, 1)))

                brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!.let {
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.MÅ_BEHANDLE_FØRSTE_KJEDE
                    it.behandlesAutomatisk shouldBe false
                }
            }
        }
    }

    @Test
    fun `skal ikke behandle automatisk ved registrert helg når saken ikke tillater helg`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val meldeperiodeRepo = tac.meldekortContext.meldeperiodeRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )

                // Saken har kanSendeInnHelgForMeldekort = false som default
                val eksisterendeMeldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode()

                // Erstatt meldeperioden med en som gir rett i helg (men saken tillater ikke helg)
                val meldeperiodeMedHelg = eksisterendeMeldeperiode.copy(
                    id = eksisterendeMeldeperiode.id,
                    girRett = eksisterendeMeldeperiode.periode.tilDager().associateWith { true },
                    maksAntallDagerForMeldeperiode = 14,
                )
                meldeperiodeRepo.lagre(meldeperiodeMedHelg)

                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = meldeperiodeMedHelg,
                    dager = meldeperiodeMedHelg.girRett.entries.mapIndexed { index, entry ->
                        BrukersMeldekort.BrukersMeldekortDag(
                            // Registrer dager inkludert helg
                            status = if (index < 7) InnmeldtStatus.DELTATT_UTEN_LØNN_I_TILTAKET else InnmeldtStatus.IKKE_BESVART,
                            dato = entry.key,
                        )
                    },
                )

                brukersMeldekortRepo.lagre(brukersMeldekort)
                service.behandleBrukersMeldekort(clock)

                meldekortbehandlingRepo.skalHaAkkumulatorKlarTilBehandling(sak.id, brukersMeldekort.id)

                val lagretMeldekort = brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!
                lagretMeldekort.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.KAN_IKKE_MELDE_HELG
                lagretMeldekort.behandlesAutomatisk shouldBe false
            }
        }
    }

    @Test
    fun `skal behandle automatisk ved registrert helg når saken tillater helg`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val meldeperiodeRepo = tac.meldekortContext.meldeperiodeRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb
                val sakRepo = tac.sakContext.sakRepo

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )

                // Aktiver helg for saken
                sakRepo.oppdaterKanSendeInnHelgForMeldekort(sak.id, true)

                val eksisterendeMeldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode()

                // Erstatt meldeperioden med en som gir rett i helg
                val meldeperiodeMedHelg = eksisterendeMeldeperiode.copy(
                    id = eksisterendeMeldeperiode.id,
                    girRett = eksisterendeMeldeperiode.periode.tilDager().associateWith { true },
                    maksAntallDagerForMeldeperiode = 14,
                )
                meldeperiodeRepo.lagre(meldeperiodeMedHelg)

                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = meldeperiodeMedHelg,
                    dager = meldeperiodeMedHelg.girRett.entries.mapIndexed { index, entry ->
                        BrukersMeldekort.BrukersMeldekortDag(
                            status = if (index < 7) InnmeldtStatus.DELTATT_UTEN_LØNN_I_TILTAKET else InnmeldtStatus.IKKE_BESVART,
                            dato = entry.key,
                        )
                    },
                )

                brukersMeldekortRepo.lagre(brukersMeldekort)
                service.behandleBrukersMeldekort(clock)

                val meldekortbehandlinger = meldekortbehandlingRepo.hentForSakId(sak.id)!!
                meldekortbehandlinger.sisteGodkjenteMeldekort.shouldBeInstanceOf<MeldekortBehandletAutomatisk>()
            }
        }
    }

    @Test
    fun `skal ikke behandle automatisk ved for mange dager godkjent fravær, selv om de ikke er sammenhengende`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val meldeperiodeRepo = tac.meldekortContext.meldeperiodeRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb
                val sakRepo = tac.sakContext.sakRepo

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )

                // Aktiver helg slik at alle dager gir rett - da kan vi teste fravær uten å utløse helg-sjekken
                sakRepo.oppdaterKanSendeInnHelgForMeldekort(sak.id, true)

                val eksisterendeMeldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode()
                val meldeperiodeMedHelg = eksisterendeMeldeperiode.copy(
                    id = eksisterendeMeldeperiode.id,
                    girRett = eksisterendeMeldeperiode.periode.tilDager().associateWith { true },
                    maksAntallDagerForMeldeperiode = 14,
                )
                meldeperiodeRepo.lagre(meldeperiodeMedHelg)

                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = meldeperiodeMedHelg,
                    dager = meldeperiodeMedHelg.dagerMedFraværAnnenhverDag(antallFraværsdager = MAKS_GODKJENT_FRAVÆR_DAGER + 1),
                )

                brukersMeldekortRepo.lagre(brukersMeldekort)
                service.behandleBrukersMeldekort(clock)

                meldekortbehandlingRepo.skalHaAkkumulatorKlarTilBehandling(sak.id, brukersMeldekort.id)

                val lagretMeldekort = brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!
                lagretMeldekort.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.FOR_MANGE_DAGER_GODKJENT_FRAVÆR
                lagretMeldekort.behandlesAutomatisk shouldBe false
            }
        }
    }

    @Test
    fun `skal behandle automatisk ved akseptabelt antall dager godkjent fravær`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val meldeperiodeRepo = tac.meldekortContext.meldeperiodeRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb
                val sakRepo = tac.sakContext.sakRepo

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )

                // Aktiver helg slik at alle dager gir rett
                sakRepo.oppdaterKanSendeInnHelgForMeldekort(sak.id, true)

                val eksisterendeMeldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode()
                val meldeperiodeMedHelg = eksisterendeMeldeperiode.copy(
                    id = eksisterendeMeldeperiode.id,
                    girRett = eksisterendeMeldeperiode.periode.tilDager().associateWith { true },
                    maksAntallDagerForMeldeperiode = 14,
                )
                meldeperiodeRepo.lagre(meldeperiodeMedHelg)

                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = meldeperiodeMedHelg,
                    dager = meldeperiodeMedHelg.dagerMedFraværAnnenhverDag(antallFraværsdager = MAKS_GODKJENT_FRAVÆR_DAGER),
                )

                brukersMeldekortRepo.lagre(brukersMeldekort)
                service.behandleBrukersMeldekort(clock)

                val meldekortbehandlinger = meldekortbehandlingRepo.hentForSakId(sak.id)!!
                meldekortbehandlinger.sisteGodkjenteMeldekort.shouldBeInstanceOf<MeldekortBehandletAutomatisk>()
            }
        }
    }

    /**
     * Første meldekort behandles fredag 4. april 2025.
     * Lørdagen regnes ikke som virkedag, selv om økonomisystemet muligens er åpent da, så fristen er mandag 7. april kl 20:50.
     */
    @Test
    fun `skal hoppe over helgen når fristen for automatisk korrigering beregnes`() {
        korrigerMeldekortAutomatisk(
            førsteBehandlingstidspunkt = 4.april(2025).atTime(12, 0),
            korrigeringMottatt = 7.april(2025).atTime(10, 0),
            Kjøring(7.april(2025).atTime(20, 49, 59)),
        ) shouldBe listOf(MeldekortBehandletAutomatiskStatus.BEHANDLET)
        korrigerMeldekortAutomatisk(
            førsteBehandlingstidspunkt = 4.april(2025).atTime(12, 0),
            korrigeringMottatt = 7.april(2025).atTime(10, 0),
            Kjøring(7.april(2025).atTime(20, 50)),
            Kjøring(8.april(2025).atTime(8, 0)),
        ) shouldBe listOf(
            MeldekortBehandletAutomatiskStatus.VENTER_BEHANDLING,
            MeldekortBehandletAutomatiskStatus.FOR_SENT_Å_KORRIGERE,
        )
    }

    /**
     * Første meldekort behandles onsdag 16. april 2025.
     * Skjærtorsdag, langfredag, påskeaftens lørdag, 1. og 2. påskedag hoppes over, så fristen er tirsdag 22. april kl 20:50.
     */
    @Test
    fun `skal hoppe over helligdager når fristen for automatisk korrigering beregnes`() {
        korrigerMeldekortAutomatisk(
            førsteBehandlingstidspunkt = 16.april(2025).atTime(12, 0),
            korrigeringMottatt = 19.april(2025).atTime(10, 0),
            Kjøring(22.april(2025).atTime(20, 49, 59)),
        ) shouldBe listOf(MeldekortBehandletAutomatiskStatus.BEHANDLET)
        korrigerMeldekortAutomatisk(
            førsteBehandlingstidspunkt = 16.april(2025).atTime(12, 0),
            korrigeringMottatt = 19.april(2025).atTime(10, 0),
            Kjøring(22.april(2025).atTime(20, 50)),
            Kjøring(23.april(2025).atTime(8, 0)),
        ) shouldBe listOf(
            MeldekortBehandletAutomatiskStatus.VENTER_BEHANDLING,
            MeldekortBehandletAutomatiskStatus.FOR_SENT_Å_KORRIGERE,
        )
    }

    /** Første meldekort behandles fredag 4. april 2025, og korrigeringen behandles lørdag 5. april mens økonomisystemet muligens er åpent, før fristen mandag. */
    @Test
    fun `skal behandle korrigering automatisk på lørdagen etter at første meldekort ble behandlet en fredag`() {
        korrigerMeldekortAutomatisk(
            førsteBehandlingstidspunkt = 4.april(2025).atTime(12, 0),
            korrigeringMottatt = 5.april(2025).atTime(10, 0),
            Kjøring(5.april(2025).atTime(10, 0)),
        ) shouldBe listOf(MeldekortBehandletAutomatiskStatus.BEHANDLET)
    }

    /** Første meldekort behandles lørdag 5. april 2025 mens økonomisystemet muligens er åpent, så fristen er mandag 7. april kl 20:50. */
    @Test
    fun `skal regne fristen for automatisk korrigering fra neste åpne dag når første meldekort ble behandlet en lørdag`() {
        korrigerMeldekortAutomatisk(
            førsteBehandlingstidspunkt = 5.april(2025).atTime(10, 0),
            korrigeringMottatt = 7.april(2025).atTime(10, 0),
            Kjøring(7.april(2025).atTime(20, 49, 59)),
        ) shouldBe listOf(MeldekortBehandletAutomatiskStatus.BEHANDLET)
        korrigerMeldekortAutomatisk(
            førsteBehandlingstidspunkt = 5.april(2025).atTime(10, 0),
            korrigeringMottatt = 7.april(2025).atTime(10, 0),
            Kjøring(7.april(2025).atTime(20, 50)),
            Kjøring(8.april(2025).atTime(8, 0)),
        ) shouldBe listOf(
            MeldekortBehandletAutomatiskStatus.VENTER_BEHANDLING,
            MeldekortBehandletAutomatiskStatus.FOR_SENT_Å_KORRIGERE,
        )
    }

    /**
     * Tirsdag 1. april 2025 kl 14 er økonomisystemet antatt åpent, så et stengt-svar fra simuleringen setter ikke jobben på pause.
     * Korrigeringen prøves i stedet på nytt etter vanlig ventetid, før den første pausen på 5 minutter ville vært over.
     */
    @Test
    fun `skal prøve korrigering på nytt uten pause når simuleringen svarer stengt mens økonomisystemet er antatt åpent`() {
        korrigerMeldekortAutomatisk(
            førsteBehandlingstidspunkt = 1.april(2025).atTime(12, 0),
            korrigeringMottatt = 1.april(2025).atTime(13, 55),
            Kjøring(
                tidspunkt = 1.april(2025).atTime(14, 0),
                simulerFeil = KunneIkkeSimulere.Stengt(httpKlientUventetStatus(statusCode = 503, body = "simulering stengt")),
            ),
            Kjøring(1.april(2025).atTime(14, 4)),
        ) shouldBe listOf(
            MeldekortBehandletAutomatiskStatus.SIMULERING_FEILET,
            MeldekortBehandletAutomatiskStatus.BEHANDLET,
        )
    }

    /** Korrigeringen mottas søndag 6. april 2025, og jobben kjører ikke før økonomisystemet åpner mandag, før fristen mandag kl 20:50. */
    @Test
    fun `skal behandle korrigering mottatt mens økonomisystemet er stengt når det åpner før fristen`() {
        korrigerMeldekortAutomatisk(
            førsteBehandlingstidspunkt = 4.april(2025).atTime(12, 0),
            korrigeringMottatt = 6.april(2025).atTime(10, 0),
            Kjøring(6.april(2025).atTime(10, 0)),
            Kjøring(7.april(2025).atTime(8, 0)),
        ) shouldBe listOf(
            MeldekortBehandletAutomatiskStatus.VENTER_BEHANDLING,
            MeldekortBehandletAutomatiskStatus.BEHANDLET,
        )
    }

    /**
     * Fristen er mandag 7. april 2025 kl 20:50, og pausen på 5 minutter etter at simuleringen svarte stengt kl 20:46 varer til 20:51.
     * Da er økonomisystemet stengt, og når det åpner tirsdag, har fristen gått ut.
     */
    @Test
    fun `skal ikke behandle korrigering automatisk når pausen etter stengt simulering varer forbi fristen`() {
        korrigerMeldekortAutomatisk(
            førsteBehandlingstidspunkt = 4.april(2025).atTime(12, 0),
            korrigeringMottatt = 7.april(2025).atTime(20, 46),
            Kjøring(
                tidspunkt = 7.april(2025).atTime(20, 46),
                simulerFeil = KunneIkkeSimulere.Stengt(httpKlientUventetStatus(statusCode = 503, body = "simulering stengt")),
            ),
            Kjøring(7.april(2025).atTime(20, 49, 59)),
            Kjøring(8.april(2025).atTime(8, 0)),
        ) shouldBe listOf(
            MeldekortBehandletAutomatiskStatus.VENTER_BEHANDLING,
            MeldekortBehandletAutomatiskStatus.VENTER_BEHANDLING,
            MeldekortBehandletAutomatiskStatus.FOR_SENT_Å_KORRIGERE,
        )
    }

    /** Tirsdag 1. april 2025 kl 18 er økonomisystemet muligens åpent, og fristen er onsdag 2. april kl 20:50. */
    @Test
    fun `skal prøve korrigering på nytt når simuleringen feiler mens økonomisystemet muligens er åpent`() {
        korrigerMeldekortAutomatisk(
            førsteBehandlingstidspunkt = 1.april(2025).atTime(12, 0),
            korrigeringMottatt = 1.april(2025).atTime(17, 55),
            Kjøring(
                tidspunkt = 1.april(2025).atTime(18, 0),
                simulerFeil = KunneIkkeSimulere.UkjentFeil(httpKlientUventetStatus(statusCode = 500, body = "simulering feilet")),
            ),
            Kjøring(2.april(2025).atTime(8, 0)),
        ) shouldBe listOf(
            MeldekortBehandletAutomatiskStatus.SIMULERING_FEILET,
            MeldekortBehandletAutomatiskStatus.BEHANDLET,
        )
    }

    /**
     * Første meldekort behandles fredag 4. april 2025, og fristen for automatisk korrigering går ut mandag 7. april kl 20:50.
     * Prioriteringen bruker samme frist, men regnet fra når korrigeringen ble mottatt, siden jobben her først gir den opp tirsdag.
     */
    @Test
    fun `skal prioritere korrigering som ikke kan behandles automatisk når den er mottatt før fristen for automatisk korrigering`() {
        korrigerMeldekort(
            førsteBehandlingstidspunkt = 4.april(2025).atTime(12, 0),
            korrigeringMottatt = 7.april(2025).atTime(20, 49, 59),
            Kjøring(8.april(2025).atTime(8, 0)),
        ).single().let {
            it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.FOR_SENT_Å_KORRIGERE
            it.behandlesAutomatisk shouldBe false
            it.prioritering!!.begrunnelse.verdi shouldBe
                "Korrigert meldekort ble mottatt kort tid etter forrige meldekort for perioden, men kunne ikke behandles automatisk."
        }
        korrigerMeldekort(
            førsteBehandlingstidspunkt = 4.april(2025).atTime(12, 0),
            korrigeringMottatt = 7.april(2025).atTime(20, 50),
            Kjøring(8.april(2025).atTime(8, 0)),
        ).single().prioritering shouldBe null
    }

    /** Første meldekort behandles onsdag 16. april 2025, så påsken hoppes over og fristen for prioritering er tirsdag 22. april kl 20:50. */
    @Test
    fun `skal hoppe over helligdager når fristen for prioritering av korrigering beregnes`() {
        korrigerMeldekort(
            førsteBehandlingstidspunkt = 16.april(2025).atTime(12, 0),
            korrigeringMottatt = 22.april(2025).atTime(20, 49, 59),
            Kjøring(23.april(2025).atTime(8, 0)),
        ).single().prioritering shouldNotBe null
        korrigerMeldekort(
            førsteBehandlingstidspunkt = 16.april(2025).atTime(12, 0),
            korrigeringMottatt = 22.april(2025).atTime(20, 50),
            Kjøring(23.april(2025).atTime(8, 0)),
        ).single().prioritering shouldBe null
    }

    /** Statusen kan prøves på nytt, så korrigeringen prioriteres ikke før jobben gir den opp ved fristen for automatisk korrigering. */
    @Test
    fun `skal prioritere korrigering mottatt før fristen også når jobben gir den opp etter fristen`() {
        korrigerMeldekort(
            førsteBehandlingstidspunkt = 1.april(2025).atTime(12, 0),
            korrigeringMottatt = 2.april(2025).atTime(10, 0),
            Kjøring(
                tidspunkt = 2.april(2025).atTime(10, 0),
                simulerFeil = KunneIkkeSimulere.UkjentFeil(httpKlientUventetStatus(statusCode = 500, body = "simulering feilet")),
            ),
            Kjøring(3.april(2025).atTime(10, 0)),
        ).map { it.behandletAutomatiskStatus to (it.prioritering != null) } shouldBe listOf(
            MeldekortBehandletAutomatiskStatus.SIMULERING_FEILET to false,
            MeldekortBehandletAutomatiskStatus.FOR_SENT_Å_KORRIGERE to true,
        )
    }

    private data class Kjøring(val tidspunkt: LocalDateTime, val simulerFeil: KunneIkkeSimulere? = null)

    /**
     * Behandler første meldekort automatisk og mottar så en korrigering av det.
     * Kjører jobben for hver av [kjøringer] og gir statusen til korrigeringen etter hver kjøring.
     */
    private fun korrigerMeldekortAutomatisk(
        førsteBehandlingstidspunkt: LocalDateTime,
        korrigeringMottatt: LocalDateTime,
        vararg kjøringer: Kjøring,
    ): List<MeldekortBehandletAutomatiskStatus> =
        korrigerMeldekort(førsteBehandlingstidspunkt, korrigeringMottatt, *kjøringer).map { it.behandletAutomatiskStatus }

    /** Som [korrigerMeldekortAutomatisk], men gir korrigeringen slik den er lagret etter hver kjøring. */
    private fun korrigerMeldekort(
        førsteBehandlingstidspunkt: LocalDateTime,
        korrigeringMottatt: LocalDateTime,
        vararg kjøringer: Kjøring,
    ): List<BrukersMeldekort> {
        val lagret = mutableListOf<BrukersMeldekort>()
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )
                val meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode()

                val korrigertMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = meldeperiode,
                    mottatt = korrigeringMottatt,
                )
                val førsteMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = meldeperiode,
                    mottatt = førsteBehandlingstidspunkt.minusHours(1),
                    dager = korrigertMeldekort.dager.let { dager ->
                        val glemtDag = dager.first { it.status == InnmeldtStatus.DELTATT_UTEN_LØNN_I_TILTAKET }
                        dager.map { if (it == glemtDag) it.copy(status = InnmeldtStatus.IKKE_TILTAKSDAG) else it }
                    },
                )
                brukersMeldekortRepo.lagre(førsteMeldekort)
                service.behandleBrukersMeldekort(fixedClockAt(førsteBehandlingstidspunkt))
                brukersMeldekortRepo.hentForMeldekortId(førsteMeldekort.id)!!
                    .behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.BEHANDLET

                brukersMeldekortRepo.lagre(korrigertMeldekort)
                kjøringer.forEach { (tidspunkt, simulerFeil) ->
                    tac.utbetalingFakeKlient.simulerFeil = simulerFeil
                    service.behandleBrukersMeldekort(fixedClockAt(tidspunkt))
                    lagret.add(brukersMeldekortRepo.hentForMeldekortId(korrigertMeldekort.id)!!)
                }
            }
        }
        return lagret
    }

    @Test
    fun `skal behandle korrigert meldekort automatisk før stengetid neste virkedag etter at første meldekort ble behandlet`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )

                val meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode()

                val korrigertMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = meldeperiode,
                    mottatt = 3.april(2025).atTime(10, 0),
                )

                // Bruker glemte å melde en dag i førstegangsinnsendingen, og korrigerer den til deltatt.
                val førsteMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = meldeperiode,
                    mottatt = nå(clock),
                    dager = korrigertMeldekort.dager.let { dager ->
                        val glemtDag = dager.first { it.status == InnmeldtStatus.DELTATT_UTEN_LØNN_I_TILTAKET }
                        dager.map { if (it == glemtDag) it.copy(status = InnmeldtStatus.IKKE_TILTAKSDAG) else it }
                    },
                )
                brukersMeldekortRepo.lagre(førsteMeldekort)
                // Første meldekort mottas 1. april, men behandles først 2. april, så fristen er 3. april kl 20:50.
                service.behandleBrukersMeldekort(fixedClockAt(2.april(2025).atTime(10, 0)))

                brukersMeldekortRepo.lagre(korrigertMeldekort)
                service.behandleBrukersMeldekort(fixedClockAt(3.april(2025).atTime(20, 49, 59)))

                val behandlinger = meldekortbehandlingRepo.hentForSakId(sak.id)!!.godkjenteMeldekort
                behandlinger.size shouldBe 2

                val korrigering = behandlinger.last().shouldBeInstanceOf<MeldekortBehandletAutomatisk>()
                korrigering.brukersMeldekort.id shouldBe korrigertMeldekort.id
                korrigering.harKorrigering shouldBe true

                brukersMeldekortRepo.hentForMeldekortId(korrigertMeldekort.id)!!
                    .behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.BEHANDLET
            }
        }
    }

    @Test
    fun `skal behandle flere korrigeringer av samme kjede automatisk så lenge utbetalingen ikke er utbetalt`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )

                val meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode()

                val alleDagerDeltatt = ObjectMother.brukersMeldekort(
                    sakId = sak.id,
                    meldeperiode = meldeperiode,
                ).dager
                val (førsteGlemteDag, andreGlemteDag) = alleDagerDeltatt.filter { it.status == InnmeldtStatus.DELTATT_UTEN_LØNN_I_TILTAKET }

                fun dagerMedGlemt(vararg glemteDager: BrukersMeldekortDag) =
                    alleDagerDeltatt.map { if (it in glemteDager) it.copy(status = InnmeldtStatus.IKKE_TILTAKSDAG) else it }

                // Bruker glemte å melde to dager i førstegangsinnsendingen, og korrigerer dem til deltatt én om gangen.
                listOf(
                    dagerMedGlemt(førsteGlemteDag, andreGlemteDag),
                    dagerMedGlemt(andreGlemteDag),
                    alleDagerDeltatt,
                ).forEach { dager ->
                    val brukersMeldekort = ObjectMother.brukersMeldekort(
                        behandlesAutomatisk = true,
                        sakId = sak.id,
                        meldeperiode = meldeperiode,
                        mottatt = nå(clock),
                        dager = dager,
                    )
                    brukersMeldekortRepo.lagre(brukersMeldekort)
                    service.behandleBrukersMeldekort(clock)

                    brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!
                        .behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.BEHANDLET
                }

                meldekortbehandlingRepo.hentForSakId(sak.id)!!.godkjenteMeldekort.size shouldBe 3
            }
        }
    }

    /**
     * Første meldekort behandles tirsdag 1. april 2025, så fristen for automatisk korrigering er onsdag 2. april kl 20:50.
     * Den første korrigeringen behandles onsdag, men flytter ikke fristen, så den andre korrigeringen torsdag er for sen.
     * Fristen for prioritering er den samme, så den andre korrigeringen prioriteres heller ikke.
     */
    @Test
    fun `skal regne fristen for automatisk korrigering og prioritering fra første behandling av kjeden`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )
                val meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode()

                val alleDagerDeltatt = ObjectMother.brukersMeldekort(
                    sakId = sak.id,
                    meldeperiode = meldeperiode,
                ).dager
                val (førsteGlemteDag, andreGlemteDag) = alleDagerDeltatt.filter { it.status == InnmeldtStatus.DELTATT_UTEN_LØNN_I_TILTAKET }

                fun dagerMedGlemt(vararg glemteDager: BrukersMeldekortDag) =
                    alleDagerDeltatt.map { if (it in glemteDager) it.copy(status = InnmeldtStatus.IKKE_TILTAKSDAG) else it }

                val (første, førsteKorrigering, andreKorrigering) = listOf(
                    dagerMedGlemt(førsteGlemteDag, andreGlemteDag) to 1.april(2025).atTime(12, 0),
                    dagerMedGlemt(andreGlemteDag) to 2.april(2025).atTime(10, 0),
                    alleDagerDeltatt to 3.april(2025).atTime(10, 0),
                ).map { (dager, tidspunkt) ->
                    val brukersMeldekort = ObjectMother.brukersMeldekort(
                        behandlesAutomatisk = true,
                        sakId = sak.id,
                        meldeperiode = meldeperiode,
                        mottatt = tidspunkt.minusHours(1),
                        dager = dager,
                    )
                    brukersMeldekortRepo.lagre(brukersMeldekort)
                    service.behandleBrukersMeldekort(fixedClockAt(tidspunkt))
                    brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!
                }

                første.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.BEHANDLET
                førsteKorrigering.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.BEHANDLET
                andreKorrigering.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.FOR_SENT_Å_KORRIGERE
                andreKorrigering.prioritering shouldBe null
            }
        }
    }

    @Test
    fun `skal ikke behandle korrigering automatisk når simuleringen viser at meldeperioden er utbetalt`() {
        korrigerDagSomErMedIFørsteUtbetaling(utbetaltAvOppdrag = true).let {
            it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.HAR_TIDLIGERE_UTBETALING
            it.behandlesAutomatisk shouldBe false
            // Utbetalingen har allerede gått gjennom, så det er ingenting å rekke.
            it.prioritering shouldBe null
        }
    }

    @Test
    fun `skal behandle korrigering automatisk når simuleringen viser at meldeperioden ikke er utbetalt ennå`() {
        korrigerDagSomErMedIFørsteUtbetaling(utbetaltAvOppdrag = false)
            .behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.BEHANDLET
    }

    /**
     * Behandler første meldekort automatisk og mottar så en korrigering som fjerner en dag fra utbetalingen.
     * Simuleringsfaken viser dagen som tidligere utbetalt, med mindre den simulerer mot saken slik den var før første meldekort.
     */
    private fun korrigerDagSomErMedIFørsteUtbetaling(utbetaltAvOppdrag: Boolean): BrukersMeldekort {
        var lagret: BrukersMeldekort? = null
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )
                val meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode()

                val førsteMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = meldeperiode,
                    mottatt = nå(clock),
                )
                brukersMeldekortRepo.lagre(førsteMeldekort)
                service.behandleBrukersMeldekort(clock)
                if (!utbetaltAvOppdrag) {
                    tac.utbetalingFakeKlient.sakUtbetaltAvOppdrag = sak
                }

                // Bruker meldte en dag som deltatt ved en feil, og korrigerer den.
                val korrigertMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = meldeperiode,
                    mottatt = nå(clock),
                    dager = førsteMeldekort.dager.let { dager ->
                        val feilmeldtDag = dager.first { it.status == InnmeldtStatus.DELTATT_UTEN_LØNN_I_TILTAKET }
                        dager.map { if (it == feilmeldtDag) it.copy(status = InnmeldtStatus.IKKE_TILTAKSDAG) else it }
                    },
                )
                brukersMeldekortRepo.lagre(korrigertMeldekort)
                service.behandleBrukersMeldekort(clock)
                lagret = brukersMeldekortRepo.hentForMeldekortId(korrigertMeldekort.id)!!
            }
        }
        return lagret!!
    }

    /** Bare korrigeringer stoppes av en tidligere utbetaling, siden det er korrigeringen som kan endre en utbetaling oppdragssystemet allerede har utbetalt. */
    @Test
    fun `skal behandle førstegangsinnsending automatisk selv om simuleringen viser tidligere utbetaling`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )
                val meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode()

                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = meldeperiode,
                    mottatt = nå(clock),
                )
                brukersMeldekortRepo.lagre(brukersMeldekort)

                val simulering = ObjectMother.simulering(
                    periode = meldeperiode.periode,
                    meldeperiode = meldeperiode,
                    simuleringsdager = nonEmptyListOf(
                        Simuleringsdag(
                            dato = meldeperiode.periode.fraOgMed,
                            tidligereUtbetalt = 298,
                            nyUtbetaling = 298,
                            totalEtterbetaling = 0,
                            totalFeilutbetaling = 0,
                            totalTrekk = 0,
                            totalJustering = 0,
                            totalMotpostering = 0,
                            harJustering = false,
                        ),
                    ),
                )
                simulering.harTidligereUtbetaling shouldBe true
                tac.utbetalingFakeKlient.simulering = ObjectMother.simuleringMedMetadata(simulering)

                tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock)

                brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!
                    .behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.BEHANDLET
            }
        }
    }

    @Test
    fun `skal ikke behandle korrigert meldekort automatisk uten simulering`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )

                val meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode()

                val førsteMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = meldeperiode,
                    mottatt = nå(clock),
                )
                brukersMeldekortRepo.lagre(førsteMeldekort)
                service.behandleBrukersMeldekort(clock)

                val korrigertMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = meldeperiode,
                    mottatt = nå(clock),
                )
                brukersMeldekortRepo.lagre(korrigertMeldekort)

                tac.utbetalingFakeKlient.simulerFeil = KunneIkkeSimulere.UkjentFeil(
                    httpKlientUventetStatus(statusCode = 500, body = "simulering feilet"),
                )
                service.behandleBrukersMeldekort(clock)

                meldekortbehandlingRepo.hentForSakId(sak.id)!!.godkjenteMeldekort.size shouldBe 1

                brukersMeldekortRepo.hentForMeldekortId(korrigertMeldekort.id)!!.let {
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.SIMULERING_FEILET
                    // Statusen kan prøves på nytt, så korrigeringen behandles når simuleringen virker igjen.
                    it.behandlesAutomatisk shouldBe true
                }
            }
        }
    }

    @Test
    fun `skal ikke behandle korrigert meldekort automatisk når første behandling var manuell`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )

                val kjede = sak.meldeperiodeKjeder.first()
                tac.meldekortbehandlingIverksatt(
                    sakId = sak.id,
                    kjedeId = kjede.kjedeId,
                )

                val korrigertMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = kjede.hentSisteMeldeperiode(),
                    mottatt = nå(clock),
                )
                brukersMeldekortRepo.lagre(korrigertMeldekort)
                service.behandleBrukersMeldekort(clock)

                meldekortbehandlingRepo.hentForSakId(sak.id)!!.godkjenteMeldekort.size shouldBe 1

                brukersMeldekortRepo.hentForMeldekortId(korrigertMeldekort.id)!!.let {
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.TIDLIGERE_BEHANDLET_MANUELT
                    it.behandlesAutomatisk shouldBe false
                }

                // Fristen regnes også fra en manuell behandling, og sjekkes før om tidligere behandlinger var manuelle.
                val forSenKorrigering = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = kjede.hentSisteMeldeperiode(),
                    mottatt = 3.april(2025).atTime(9, 0),
                )
                brukersMeldekortRepo.lagre(forSenKorrigering)
                service.behandleBrukersMeldekort(fixedClockAt(3.april(2025).atTime(10, 0)))

                brukersMeldekortRepo.hentForMeldekortId(forSenKorrigering.id)!!
                    .behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.FOR_SENT_Å_KORRIGERE
            }
        }
    }

    @Test
    fun `skal ikke behandle korrigert meldekort automatisk når en senere behandling av kjeden var manuell`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )
                val kjede = sak.meldeperiodeKjeder.first()

                val førsteMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = kjede.hentSisteMeldeperiode(),
                    mottatt = nå(clock),
                )
                brukersMeldekortRepo.lagre(førsteMeldekort)
                service.behandleBrukersMeldekort(clock)
                brukersMeldekortRepo.hentForMeldekortId(førsteMeldekort.id)!!
                    .behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.BEHANDLET

                // Saksbehandler korrigerer meldeperioden manuelt etter den automatiske behandlingen.
                tac.meldekortbehandlingIverksatt(
                    sakId = sak.id,
                    kjedeId = kjede.kjedeId,
                )

                val korrigertMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = kjede.hentSisteMeldeperiode(),
                    mottatt = nå(clock),
                )
                brukersMeldekortRepo.lagre(korrigertMeldekort)
                service.behandleBrukersMeldekort(clock)

                brukersMeldekortRepo.hentForMeldekortId(korrigertMeldekort.id)!!
                    .behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.TIDLIGERE_BEHANDLET_MANUELT

                // Nyere innsending sjekkes før om tidligere behandlinger var manuelle.
                // Den eldre korrigeringen lagres først nå, ellers ville den blitt erstattet av den nyere.
                val eldreKorrigering = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = kjede.hentSisteMeldeperiode(),
                    mottatt = førsteMeldekort.mottatt.minusMinutes(1),
                )
                brukersMeldekortRepo.lagre(eldreKorrigering)
                service.behandleBrukersMeldekort(clock)

                brukersMeldekortRepo.hentForMeldekortId(eldreKorrigering.id)!!
                    .behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.NYERE_INNSENDING_ER_BEHANDLET
            }
        }
    }

    @Test
    fun `skal bare behandle det nyeste meldekortet når flere venter på samme kjede, og behandle en korrigering som førstegangsinnsending`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )
                val meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode()

                // Førstegangsinnsendingen og to korrigeringer er mottatt før jobben har kjørt.
                // Lagres i en annen rekkefølge enn de er mottatt, så det er mottatt-tidspunktet som avgjør hvilken som er nyest.
                val førstegangsinnsending = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = meldeperiode,
                    mottatt = 1.april(2025).atTime(9, 0),
                )
                val sisteKorrigering = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = meldeperiode,
                    mottatt = 1.april(2025).atTime(11, 0),
                )
                val førsteKorrigering = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = meldeperiode,
                    mottatt = 1.april(2025).atTime(10, 0),
                )
                brukersMeldekortRepo.lagre(førstegangsinnsending)
                brukersMeldekortRepo.lagre(sisteKorrigering)
                brukersMeldekortRepo.lagre(førsteKorrigering)

                service.behandleBrukersMeldekort(clock)

                val behandling = meldekortbehandlingRepo.hentForSakId(sak.id)!!.godkjenteMeldekort.single()
                    .shouldBeInstanceOf<MeldekortBehandletAutomatisk>()
                behandling.brukersMeldekort.id shouldBe sisteKorrigering.id
                behandling.brukersMeldekort.dager shouldBe sisteKorrigering.dager
                // Behandlingen knyttes til alle de ubehandlede meldekortene, eldst først, slik at alle regnes som behandlet.
                behandling.meldeperioder.single().brukersMeldekort.map { it.id } shouldBe
                    listOf(førstegangsinnsending.id, førsteKorrigering.id, sisteKorrigering.id)
                // Ingen tidligere innsending i kjeden er behandlet, så den siste korrigeringen er første behandling av kjeden.
                behandling.harKorrigering shouldBe false
                listOf(førstegangsinnsending, førsteKorrigering, sisteKorrigering).forEach {
                    brukersMeldekortRepo.hentForMeldekortId(it.id)!!.behandlingId shouldBe behandling.id
                }

                brukersMeldekortRepo.hentForMeldekortId(sisteKorrigering.id)!!
                    .behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.BEHANDLET
                listOf(førstegangsinnsending, førsteKorrigering).forEach {
                    brukersMeldekortRepo.hentForMeldekortId(it.id)!!.let { lagret ->
                        lagret.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.FINNES_NYERE_MELDEKORT
                        lagret.behandlesAutomatisk shouldBe false
                        // Markeringen er ikke et forsøk på å behandle meldekortet.
                        lagret.behandletAutomatiskForsøkshistorikk shouldBe it.behandletAutomatiskForsøkshistorikk
                    }
                }

                // Køen er tom, så de erstattede meldekortene behandles ikke ved neste kjøring heller.
                service.behandleBrukersMeldekort(clock.plus(1, ChronoUnit.MINUTES))
                meldekortbehandlingRepo.hentForSakId(sak.id)!!.godkjenteMeldekort.size shouldBe 1
            }
        }
    }

    @Test
    fun `skal ikke behandle eldre meldekort på kjeden når det nyeste går til manuell behandling`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )
                val meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode()

                val førstegangsinnsending = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = meldeperiode,
                    mottatt = 1.april(2025).atTime(9, 0),
                )
                val korrigeringMedForMyeFravær = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = meldeperiode,
                    mottatt = 1.april(2025).atTime(10, 0),
                    dager = førstegangsinnsending.dager.map {
                        if (it.status == InnmeldtStatus.DELTATT_UTEN_LØNN_I_TILTAKET) it.copy(status = InnmeldtStatus.FRAVÆR_GODKJENT_AV_NAV) else it
                    },
                )
                brukersMeldekortRepo.lagre(førstegangsinnsending)
                brukersMeldekortRepo.lagre(korrigeringMedForMyeFravær)

                service.behandleBrukersMeldekort(clock)
                service.behandleBrukersMeldekort(clock.plus(1, ChronoUnit.MINUTES))

                brukersMeldekortRepo.hentForMeldekortId(korrigeringMedForMyeFravær.id)!!
                    .behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.FOR_MANGE_DAGER_GODKJENT_FRAVÆR
                brukersMeldekortRepo.hentForMeldekortId(førstegangsinnsending.id)!!.let {
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.FINNES_NYERE_MELDEKORT
                    it.behandlesAutomatisk shouldBe false
                    // Meldekortet behandles først når saksbehandler behandler det nyeste.
                    it.behandlingId shouldBe null
                }

                // Det nyeste meldekortet er lagt i akkumulatoren, og det eldre er knyttet til samme meldeperiodebehandling.
                val akkumulator = tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id)!!.single()
                akkumulator.erAkkumulator shouldBe true
                akkumulator.meldeperioder!!.brukersMeldekort.map { it.id } shouldBe
                    listOf(førstegangsinnsending.id, korrigeringMedForMyeFravær.id)
            }
        }
    }

    /** Brukeren er skjermet, så meldekortet hadde fått en Gosys-oppgave om det hadde gått til manuell behandling for seg selv. */
    @Test
    fun `skal ikke behandle automatisk et eldre meldekort når et nyere på kjeden venter på manuell behandling`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb
                val oppgaveKlient = tac.oppgaveKlient as OppgaveFakeKlient

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )
                val meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode()
                (tac.personContext.fellesSkjermingsklient as FellesFakeSkjermingsklient).leggTil(sak.fnr, true)

                // Det nyere meldekortet er lagret først og har allerede gått til manuell behandling.
                val nyere = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = false,
                    sakId = sak.id,
                    meldeperiode = meldeperiode,
                    mottatt = 1.april(2025).atTime(10, 0),
                )
                val eldre = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = meldeperiode,
                    mottatt = 1.april(2025).atTime(9, 0),
                )
                brukersMeldekortRepo.lagre(nyere)
                brukersMeldekortRepo.lagre(eldre)
                val oppgaverFørJobben = oppgaveKlient.opprettedeOppgaveIder

                service.behandleBrukersMeldekort(clock)

                tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id) shouldBe null
                brukersMeldekortRepo.hentForMeldekortId(eldre.id)!!.let {
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.FINNES_NYERE_MELDEKORT
                    it.behandlesAutomatisk shouldBe false
                    it.behandlingId shouldBe null
                }
                oppgaveKlient.opprettedeOppgaveIder shouldBe oppgaverFørJobben
            }
        }
    }

    @Test
    fun `skal ikke markere eldre meldekort som erstattet mens det nyeste venter på å prøves på nytt`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )
                val kjede = sak.meldeperiodeKjeder.first()

                // En åpen behandling av kjeden gjør at det nyeste meldekortet må prøves på nytt.
                tac.nyOpprettetMeldekortbehandling(
                    sakId = sak.id,
                    kjedeId = kjede.kjedeId,
                )
                val eldre = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = kjede.hentSisteMeldeperiode(),
                    mottatt = 1.april(2025).atTime(9, 0),
                )
                val nyeste = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = kjede.hentSisteMeldeperiode(),
                    mottatt = 1.april(2025).atTime(10, 0),
                )
                brukersMeldekortRepo.lagre(eldre)
                brukersMeldekortRepo.lagre(nyeste)

                service.behandleBrukersMeldekort(clock)

                brukersMeldekortRepo.hentForMeldekortId(nyeste.id)!!.let {
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.HAR_ÅPEN_BEHANDLING
                    it.behandlesAutomatisk shouldBe true
                }
                brukersMeldekortRepo.hentForMeldekortId(eldre.id)!!.let {
                    it.behandletAutomatiskStatus shouldBe eldre.behandletAutomatiskStatus
                    it.behandlesAutomatisk shouldBe true
                }
            }
        }
    }

    /**
     * Korrigeringen er mottatt før førstegangsinnsendingen som allerede er behandlet, så den ville overskrevet en nyere innsending.
     * Er de mottatt samtidig, vet vi ikke hvilken som er nyest, og korrigeringen behandles heller ikke automatisk.
     */
    @Test
    fun `skal ikke behandle korrigering automatisk når en nyere innsending er behandlet`() {
        korrigerMeldekortAutomatisk(
            førsteBehandlingstidspunkt = 1.april(2025).atTime(12, 0),
            korrigeringMottatt = 1.april(2025).atTime(10, 0),
            Kjøring(1.april(2025).atTime(12, 5)),
        ) shouldBe listOf(MeldekortBehandletAutomatiskStatus.NYERE_INNSENDING_ER_BEHANDLET)
        // Førstegangsinnsendingen mottas 1 time før den behandles.
        korrigerMeldekortAutomatisk(
            førsteBehandlingstidspunkt = 1.april(2025).atTime(12, 0),
            korrigeringMottatt = 1.april(2025).atTime(11, 0),
            Kjøring(1.april(2025).atTime(12, 5)),
        ) shouldBe listOf(MeldekortBehandletAutomatiskStatus.NYERE_INNSENDING_ER_BEHANDLET)
        // Fristen sjekkes før om en nyere innsending er behandlet.
        korrigerMeldekortAutomatisk(
            førsteBehandlingstidspunkt = 1.april(2025).atTime(12, 0),
            korrigeringMottatt = 1.april(2025).atTime(10, 0),
            Kjøring(3.april(2025).atTime(10, 0)),
        ) shouldBe listOf(MeldekortBehandletAutomatiskStatus.FOR_SENT_Å_KORRIGERE)
    }

    /** Revurderingen gir meldeperioden en ny versjon etter at førstegangsinnsendingen er behandlet, og korrigeringen sendes inn på den nye versjonen. */
    @Test
    fun `skal behandle korrigering automatisk selv om meldeperioden har fått ny versjon etter forrige behandling`() {
        // Hverdag innenfor økonomisystemets åpningstider, ellers hopper jobben over alle meldekort.
        withTestApplicationContext(clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0)))) { tac ->
            val (sak, andreVersjon, alleDagerDeltatt) = behandleFørsteMeldekortOgRevurderTilFlereDager(tac)

            val (_, korrigertMeldekort) = mottaMeldekortRequest(
                tac = tac,
                meldeperiodeId = andreVersjon.id,
                sakId = sak.id,
                dager = alleDagerDeltatt,
            )
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)

            tac.meldekortContext.brukersMeldekortRepo.hentForMeldekortId(korrigertMeldekort!!.id)!!
                .behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.BEHANDLET
            tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id)!!.godkjenteMeldekort.let {
                it.size shouldBe 2
                it.last().shouldBeInstanceOf<MeldekortBehandletAutomatisk>().brukersMeldekort.meldeperiode shouldBe andreVersjon
            }
        }
    }

    /**
     * Første meldekort behandles fredag 2. mai 2025, så fristen for automatisk korrigering er mandag 5. mai kl 20:50.
     * Revurderingen gir meldeperioden flere dager, så den første korrigeringen på den nye versjonen behandles automatisk onsdag 7. mai, etter fristen og selv om meldeperioden er utbetalt.
     * Fristen for de neste korrigeringene av den nye versjonen regnes fra den behandlingen, og er torsdag 8. mai kl 20:50.
     * Korrigeringen torsdag behandles derfor automatisk, også den selv om meldeperioden er utbetalt, mens korrigeringen fredag er for sen og ikke prioriteres.
     */
    @Test
    fun `skal regne fristen for korrigering etter revurdering til flere dager fra første behandling av den nye versjonen`() {
        withTestApplicationContext(clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0)))) { tac ->
            val (sak, andreVersjon, alleDagerDeltatt) = behandleFørsteMeldekortOgRevurderTilFlereDager(tac)
            tac.utbetalingFakeKlient.simulering = ObjectMother.simuleringMedMetadata(
                ObjectMother.simulering(
                    periode = andreVersjon.periode,
                    meldeperiode = andreVersjon,
                    simuleringsdager = nonEmptyListOf(
                        Simuleringsdag(
                            dato = andreVersjon.periode.fraOgMed,
                            tidligereUtbetalt = 298,
                            nyUtbetaling = 298,
                            totalEtterbetaling = 0,
                            totalFeilutbetaling = 0,
                            totalTrekk = 0,
                            totalJustering = 0,
                            totalMotpostering = 0,
                            harJustering = false,
                        ),
                    ),
                ),
            )

            val (førsteKorrigering, andreKorrigering, tredjeKorrigering) = listOf(
                7.mai(2025).atTime(12, 0),
                8.mai(2025).atTime(12, 0),
                9.mai(2025).atTime(12, 0),
            ).map { tidspunkt ->
                val (_, korrigering) = mottaMeldekortRequest(
                    tac = tac,
                    meldeperiodeId = andreVersjon.id,
                    sakId = sak.id,
                    dager = alleDagerDeltatt,
                    mottatt = tidspunkt.minusHours(1),
                )
                tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(fixedClockAt(tidspunkt))
                tac.meldekortContext.brukersMeldekortRepo.hentForMeldekortId(korrigering!!.id)!!
            }

            førsteKorrigering.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.BEHANDLET
            andreKorrigering.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.BEHANDLET
            tredjeKorrigering.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.FOR_SENT_Å_KORRIGERE
            tredjeKorrigering.prioritering shouldBe null
            tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id)!!.godkjenteMeldekort.size shouldBe 3
        }
    }

    /**
     * Korrigeringen fjerner en dag som er utbetalt, så simuleringen viser feilutbetaling selv om korrigeringen ellers kunne vært behandlet etter endret rett.
     * Simuleringen viser også at meldeperioden er utbetalt, så korrigeringen prioriteres ikke, selv om den er mottatt innen fristen regnet fra første behandling av kjeden.
     */
    @Test
    fun `skal ikke behandle korrigering etter revurdering til flere dager automatisk når simuleringen viser feilutbetaling`() {
        withTestApplicationContext(clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0)))) { tac ->
            val (sak, andreVersjon, alleDagerDeltatt) = behandleFørsteMeldekortOgRevurderTilFlereDager(tac)
            val dagerDeltatt = alleDagerDeltatt.filterValues { it == BrukerutfyltMeldekortDTO.Status.DELTATT_UTEN_LØNN_I_TILTAKET }.keys
            val glemtDag = dagerDeltatt.first()
            val utbetaltDag = dagerDeltatt.last()

            val (_, korrigertMeldekort) = mottaMeldekortRequest(
                tac = tac,
                meldeperiodeId = andreVersjon.id,
                sakId = sak.id,
                dager = alleDagerDeltatt + listOf(glemtDag, utbetaltDag).associateWith { BrukerutfyltMeldekortDTO.Status.IKKE_TILTAKSDAG },
            )
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)

            tac.meldekortContext.brukersMeldekortRepo.hentForMeldekortId(korrigertMeldekort!!.id)!!.let {
                it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.HAR_FEILUTBETALING
                it.behandlesAutomatisk shouldBe false
                it.prioritering shouldBe null
            }
            tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id)!!.godkjenteMeldekort.size shouldBe 1
        }
    }

    /**
     * Behandler en førstegangsinnsending der bruker glemte å melde en dag, og iverksetter så en revurdering som gir meldeperioden 11 dager i stedet for 10.
     * Klokka må stå på en hverdag innenfor økonomisystemets åpningstider, ellers hopper jobben over alle meldekort.
     *
     * @return saken, den nye versjonen av meldeperioden og dagene utfylt med deltatt på alle dager med rett.
     */
    private suspend fun ApplicationTestBuilder.behandleFørsteMeldekortOgRevurderTilFlereDager(
        tac: TestApplicationContext,
    ): Triple<Sak, Meldeperiode, Map<LocalDate, BrukerutfyltMeldekortDTO.Status>> {
        val deltakelse = tac.tiltaksdeltakelse(vedtaksperiode)
        val (sak) = iverksettSøknadsbehandling(
            tac = tac,
            tiltaksdeltakelse = deltakelse,
            innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode, deltakelse),
        )
        val førsteVersjon = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode()
        val alleDagerDeltatt = førsteVersjon.tilUtfyltFraBruker(kanSendeInnHelgForMeldekort = sak.kanSendeInnHelgForMeldekort)
        val glemtDag = alleDagerDeltatt.entries.first { it.value == BrukerutfyltMeldekortDTO.Status.DELTATT_UTEN_LØNN_I_TILTAKET }.key

        val (_, førsteMeldekort) = mottaMeldekortRequest(
            tac = tac,
            meldeperiodeId = førsteVersjon.id,
            sakId = sak.id,
            dager = alleDagerDeltatt + (glemtDag to BrukerutfyltMeldekortDTO.Status.IKKE_TILTAKSDAG),
        )
        tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)
        tac.meldekortContext.brukersMeldekortRepo.hentForMeldekortId(førsteMeldekort!!.id)!!
            .behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.BEHANDLET

        val (sakEtterRevurdering) = iverksettRevurderingInnvilgelse(
            tac = tac,
            sakId = sak.id,
            innvilgelsesperioder = innvilgelsesperioder(vedtaksperiode, deltakelse, AntallDagerForMeldeperiode(11)),
        )
        val andreVersjon = sakEtterRevurdering.meldeperiodeKjeder.first().hentSisteMeldeperiode()
        andreVersjon.versjon shouldBe førsteVersjon.versjon.inc()

        return Triple(sakEtterRevurdering, andreVersjon, alleDagerDeltatt)
    }

    @Test
    fun `skal ikke behandle automatisk på andre kjede dersom første kjede med rett ikke er behandlet`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )

                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = sak.meldeperiodeKjeder[1].hentSisteMeldeperiode(),
                    mottatt = nå(clock),
                )
                brukersMeldekortRepo.lagre(brukersMeldekort)

                service.behandleBrukersMeldekort(clock)

                meldekortbehandlingRepo.hentForSakId(sak.id) shouldBe null

                brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!.let {
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.MÅ_BEHANDLE_FØRSTE_KJEDE
                    it.behandlesAutomatisk shouldBe true
                }
            }
        }
    }

    @Test
    fun `skal ikke behandle automatisk på tredje kjede dersom bare første kjede er behandlet`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )

                val førsteMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode(),
                )
                brukersMeldekortRepo.lagre(førsteMeldekort)

                service.behandleBrukersMeldekort(clock)

                meldekortbehandlingRepo.hentForSakId(sak.id)!!.godkjenteMeldekort.size shouldBe 1

                val tredjeMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = sak.meldeperiodeKjeder[2].hentSisteMeldeperiode(),
                    mottatt = nå(clock),
                )
                brukersMeldekortRepo.lagre(tredjeMeldekort)

                service.behandleBrukersMeldekort(clock)

                meldekortbehandlingRepo.hentForSakId(sak.id)!!.godkjenteMeldekort.size shouldBe 1

                brukersMeldekortRepo.hentForMeldekortId(tredjeMeldekort.id)!!.let {
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.MÅ_BEHANDLE_NESTE_KJEDE
                    it.behandlesAutomatisk shouldBe true
                }
            }
        }
    }

    @Test
    fun `skal behandle automatisk selv om saken har en åpen behandling på en annen kjede`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )

                // Saksbehandler har en åpen behandling på andre kjede.
                val (_, åpenBehandling) = tac.nyOpprettetMeldekortbehandling(
                    sakId = sak.id,
                    kjedeId = sak.meldeperiodeKjeder[1].kjedeId,
                )

                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode(),
                    mottatt = nå(clock),
                )
                brukersMeldekortRepo.lagre(brukersMeldekort)

                service.behandleBrukersMeldekort(clock)

                val meldekortbehandlinger = meldekortbehandlingRepo.hentForSakId(sak.id)!!
                meldekortbehandlinger.godkjenteMeldekort.size shouldBe 1
                val automatiskBehandling = meldekortbehandlinger.sisteGodkjenteMeldekort
                automatiskBehandling.shouldBeInstanceOf<MeldekortBehandletAutomatisk>()
                automatiskBehandling.brukersMeldekort.id shouldBe brukersMeldekort.id

                // Den åpne behandlingen på andre kjede er urørt.
                meldekortbehandlinger.hentÅpenBehandlingForKjede(sak.meldeperiodeKjeder[1].kjedeId)!!.id shouldBe åpenBehandling.id

                brukersMeldekortRepo
                    .hentForMeldekortId(brukersMeldekort.id)!!
                    .behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.BEHANDLET
            }
        }
    }

    @Test
    fun `skal ikke behandle automatisk når saken har en åpen behandling på samme kjede`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )

                val kjede = sak.meldeperiodeKjeder.first()

                // Saksbehandler har allerede tatt kjeden meldekortet gjelder.
                tac.nyOpprettetMeldekortbehandling(
                    sakId = sak.id,
                    kjedeId = kjede.kjedeId,
                )

                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = kjede.hentSisteMeldeperiode(),
                    mottatt = nå(clock),
                )
                brukersMeldekortRepo.lagre(brukersMeldekort)

                service.behandleBrukersMeldekort(clock)

                meldekortbehandlingRepo.hentForSakId(sak.id)!!.godkjenteMeldekort.shouldBeEmpty()

                brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!.let {
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.HAR_ÅPEN_BEHANDLING
                    // Statusen kan prøves på nytt, så meldekortet plukkes opp igjen når saksbehandler er ferdig.
                    it.behandlesAutomatisk shouldBe true
                }
            }
        }
    }

    /**
     * Saksbehandler har en åpen korrigering av første kjede som ikke er sendt til beslutning.
     * Meldekortet på andre kjede kan da tas med i den behandlingen, så det opprettes ingen akkumulator.
     * Meldekortet gis opp og må behandles manuelt fra benken.
     */
    @Test
    fun `skal ikke opprette akkumulator når saken har en åpen behandling som ikke er sendt til beslutning`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val sak = tac.sakMedFørsteKjedeBehandletAutomatisk()

                val (_, åpenBehandling) = tac.nyOpprettetMeldekortbehandling(
                    sakId = sak.id,
                    kjedeId = sak.meldeperiodeKjeder.first().kjedeId,
                )
                val brukersMeldekort = tac.lagreMeldekortMedHelg(sak, kjedeIndeks = 1)
                tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock)

                brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!.let {
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.KAN_IKKE_MELDE_HELG
                    it.behandlesAutomatisk shouldBe false
                    it.behandlingId shouldBe null
                }
                meldekortbehandlingRepo.hentForSakId(sak.id)!!.let { behandlinger ->
                    behandlinger.filter { it.erAkkumulator }.shouldBeEmpty()
                    behandlinger.single { it.id == åpenBehandling.id } shouldBe åpenBehandling
                }
            }
        }
    }

    /**
     * En korrigering av første kjede er sendt til beslutning, så saksbehandler kan ikke lenger ta med meldekortet der.
     * Meldekortet på andre kjede legges derfor i en ny akkumulator.
     */
    @Test
    fun `skal opprette akkumulator når saken bare har en åpen behandling som er sendt til beslutning`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val sak = tac.sakMedFørsteKjedeBehandletAutomatisk()
                val saksbehandler = ObjectMother.saksbehandler()

                val (_, korrigering) = tac.oppdatertMeldekortbehandling(
                    sakId = sak.id,
                    kjedeId = sak.meldeperiodeKjeder.first().kjedeId,
                    saksbehandler = saksbehandler,
                )
                tac.meldekortContext.sendMeldekortbehandlingTilBeslutterService.sendMeldekortTilBeslutter(
                    korrigering.tilSendMeldekortTilBeslutterKommando(saksbehandler),
                    clock,
                ).getOrFail()
                val brukersMeldekort = tac.lagreMeldekortMedHelg(sak, kjedeIndeks = 1)
                tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock)

                tac.meldekortContext.brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!.let {
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.KAN_IKKE_MELDE_HELG
                    it.behandlesAutomatisk shouldBe false
                }
                val akkumulator = meldekortbehandlingRepo.hentForSakId(sak.id)!!.single { it.erAkkumulator }
                    .shouldBeInstanceOf<MeldekortUnderBehandling>()
                akkumulator.status shouldBe MeldekortbehandlingStatus.KLAR_TIL_BEHANDLING
                akkumulator.kjedeIder shouldBe listOf(sak.meldeperiodeKjeder[1].kjedeId)
                akkumulator.meldeperioder!!.brukersMeldekort.map { it.id } shouldBe listOf(brukersMeldekort.id)
                meldekortbehandlingRepo.hent(korrigering.id)!!.status shouldBe MeldekortbehandlingStatus.KLAR_TIL_BESLUTNING
            }
        }
    }

    /**
     * En behandling som er sendt til beslutning, kan ikke ta imot flere meldekort.
     * Kjeden regnes som behandlet manuelt, så meldekortet gis opp og må behandles manuelt fra benken.
     * Det opprettes heller ingen akkumulator, siden kjeden fortsatt ligger i behandlingen hos beslutter.
     */
    @Test
    fun `skal ikke opprette akkumulator for en kjede som ligger i en behandling som er sendt til beslutning`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val saksbehandler = ObjectMother.saksbehandler()

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )
                val kjede = sak.meldeperiodeKjeder.first()

                val (_, behandling) = tac.oppdatertMeldekortbehandling(
                    sakId = sak.id,
                    kjedeId = kjede.kjedeId,
                    saksbehandler = saksbehandler,
                )
                tac.meldekortContext.sendMeldekortbehandlingTilBeslutterService.sendMeldekortTilBeslutter(
                    behandling.tilSendMeldekortTilBeslutterKommando(saksbehandler),
                    clock,
                ).getOrFail()

                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = kjede.hentSisteMeldeperiode(),
                    mottatt = nå(clock),
                )
                brukersMeldekortRepo.lagre(brukersMeldekort)
                tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock)

                brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!.let {
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.TIDLIGERE_BEHANDLET_MANUELT
                    it.behandlesAutomatisk shouldBe false
                    it.behandlingId shouldBe null
                }
                meldekortbehandlingRepo.hentForSakId(sak.id)!!.single().let {
                    it.id shouldBe behandling.id
                    it.erAkkumulator shouldBe false
                    it.status shouldBe MeldekortbehandlingStatus.KLAR_TIL_BESLUTNING
                    it.meldeperioder!!.brukersMeldekort.map { bm -> bm.id } shouldNotContain brukersMeldekort.id
                }
            }
        }
    }

    /**
     * Mens navkontoret ikke kan hentes, kan akkumulatoren ikke opprettes, og meldekortet prøves på nytt.
     * Etter [AutomatiskMeldekortbehandlingJobb.MAKS_DELAY_FOR_AKKUMULATOR] gis det opp, og meldekortet må behandles manuelt fra benken.
     */
    @Test
    fun `skal prøve å legge meldekortet i akkumulatoren på nytt til fristen når navkontoret ikke kan hentes`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )
                val meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode()
                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = meldeperiode,
                    mottatt = nå(clock),
                    // Første helg er registrert som deltatt, som saken ikke tillater.
                    dager = List(14) {
                        BrukersMeldekortDag(
                            dato = meldeperiode.periode.fraOgMed.plusDays(it.toLong()),
                            status = if (it < 7) InnmeldtStatus.DELTATT_UTEN_LØNN_I_TILTAKET else InnmeldtStatus.IKKE_BESVART,
                        )
                    },
                )
                brukersMeldekortRepo.lagre(brukersMeldekort)
                tac.navkontorFeiler()

                service.behandleBrukersMeldekort(clock)

                brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!.let {
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.KAN_IKKE_MELDE_HELG
                    it.behandlesAutomatisk shouldBe true
                }
                meldekortbehandlingRepo.hentForSakId(sak.id).orEmpty().shouldBeEmpty()

                // Tirsdagen uka etter er mer enn tre virkedager etter at meldekortet ble mottatt.
                service.behandleBrukersMeldekort(fixedClockAt(8.april(2025).atTime(12, 0)))

                brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!.let {
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.KAN_IKKE_MELDE_HELG
                    it.behandlesAutomatisk shouldBe false
                }
                meldekortbehandlingRepo.hentForSakId(sak.id).orEmpty().shouldBeEmpty()
            }
        }
    }

    /**
     * Bruker korrigerer et meldekort som allerede ligger i en akkumulator som ingen har tatt.
     * Korrigeringen kan ikke behandles automatisk så lenge kjeden ligger i akkumulatoren, så den legges til ved siden av det forrige meldekortet der.
     */
    @Test
    fun `skal legge et nytt meldekort på en kjede som ligger i akkumulatoren inn i akkumulatoren`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb
                val sak = tac.sakMedFørsteKjedeBehandletAutomatisk()

                val førsteMeldekort = tac.lagreMeldekortMedHelg(sak, kjedeIndeks = 1)
                service.behandleBrukersMeldekort(clock)
                val akkumulator = meldekortbehandlingRepo.hentForSakId(sak.id)!!.single { it.erAkkumulator }

                val korrigertMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = sak.meldeperiodeKjeder[1].hentSisteMeldeperiode(),
                    mottatt = nå(clock),
                )
                brukersMeldekortRepo.lagre(korrigertMeldekort)
                service.behandleBrukersMeldekort(clock)

                brukersMeldekortRepo.hentForMeldekortId(korrigertMeldekort.id)!!.let {
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.HAR_ÅPEN_BEHANDLING
                    it.behandlesAutomatisk shouldBe false
                    it.behandlingId shouldBe null
                }
                meldekortbehandlingRepo.hentForSakId(sak.id)!!.single { it.erAkkumulator }
                    .shouldBeInstanceOf<MeldekortUnderBehandling>()
                    .let {
                        it.id shouldBe akkumulator.id
                        it.status shouldBe MeldekortbehandlingStatus.KLAR_TIL_BEHANDLING
                        it.kjedeIder shouldBe listOf(sak.meldeperiodeKjeder[1].kjedeId)
                        it.meldeperioder!!.brukersMeldekort.map { bm -> bm.id } shouldBe listOf(førsteMeldekort.id, korrigertMeldekort.id)
                    }
            }
        }
    }

    /**
     * Saksbehandler oppretter en behandling mens jobben henter navkontoret til akkumulatoren.
     * Akkumulatoren lagres da ikke, siden meldekortet kan tas med i den nye behandlingen, og meldekortet prøves på nytt.
     */
    @Test
    fun `skal ikke opprette akkumulator når saksbehandler oppretter en behandling mens akkumulatoren opprettes`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val sak = tac.sakMedFørsteKjedeBehandletAutomatisk()

                val brukersMeldekort = tac.lagreMeldekortMedHelg(sak, kjedeIndeks = 1)
                var manuellBehandling: Meldekortbehandling? = null
                tac.oppfølgingskontorKlient.underOppslag = {
                    manuellBehandling = tac.nyOpprettetMeldekortbehandling(
                        sakId = sak.id,
                        kjedeId = sak.meldeperiodeKjeder.first().kjedeId,
                    ).second
                }
                tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock)

                brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!.let {
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.KAN_IKKE_MELDE_HELG
                    it.behandlesAutomatisk shouldBe true
                }
                meldekortbehandlingRepo.hentForSakId(sak.id)!!.let { behandlinger ->
                    behandlinger.filter { it.erAkkumulator }.shouldBeEmpty()
                    behandlinger.single { it.id == manuellBehandling!!.id } shouldBe manuellBehandling
                }
            }
        }
    }

    /**
     * En meldeperiode der ingen dager gir rett, kan ikke behandles automatisk.
     * Meldekortet legges likevel i en akkumulator, slik at saksbehandler kan avslutte det.
     */
    @Test
    fun `skal legge meldekortet i akkumulator når ingen dager gir rett`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )
                val eksisterendeMeldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode()
                val meldeperiodeUtenRett = eksisterendeMeldeperiode.copy(
                    girRett = eksisterendeMeldeperiode.periode.tilDager().associateWith { false },
                    maksAntallDagerForMeldeperiode = 0,
                )
                tac.meldekortContext.meldeperiodeRepo.lagre(meldeperiodeUtenRett)

                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = meldeperiodeUtenRett,
                    mottatt = nå(clock),
                )
                brukersMeldekortRepo.lagre(brukersMeldekort)
                tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock)

                brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!.let {
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.INGEN_DAGER_GIR_RETT
                    it.behandlesAutomatisk shouldBe false
                }
                val akkumulator = tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id)!!.single()
                    .shouldBeInstanceOf<MeldekortUnderBehandling>()
                akkumulator.erAkkumulator shouldBe true
                akkumulator.status shouldBe MeldekortbehandlingStatus.KLAR_TIL_BEHANDLING
                akkumulator.ingenDagerGirRett shouldBe true
                akkumulator.meldeperioder!!.brukersMeldekort.map { it.id } shouldBe listOf(brukersMeldekort.id)
            }
        }
    }

    /** Iverksatt sak der første kjede er behandlet automatisk, slik at et meldekort på andre kjede kan valideres. */
    private suspend fun TestApplicationContext.sakMedFørsteKjedeBehandletAutomatisk(): Sak {
        val sak = søknadsbehandlingIverksattMedMeldeperioder(
            periode = vedtaksperiode,
            clock = clock,
        )
        val brukersMeldekort = ObjectMother.brukersMeldekort(
            behandlesAutomatisk = true,
            sakId = sak.id,
            meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode(),
            mottatt = nå(clock),
        )
        meldekortContext.brukersMeldekortRepo.lagre(brukersMeldekort)
        meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock)
        meldekortContext.brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!
            .behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.BEHANDLET
        return sak
    }

    /** Lagrer et meldekort med registrert helg, som saken ikke tillater, slik at det ikke kan behandles automatisk eller prøves på nytt. */
    private fun TestApplicationContext.lagreMeldekortMedHelg(
        sak: Sak,
        kjedeIndeks: Int,
    ): BrukersMeldekort {
        val meldeperiode = sak.meldeperiodeKjeder[kjedeIndeks].hentSisteMeldeperiode()
        val brukersMeldekort = ObjectMother.brukersMeldekort(
            behandlesAutomatisk = true,
            sakId = sak.id,
            meldeperiode = meldeperiode,
            mottatt = nå(clock),
            dager = List(14) {
                BrukersMeldekort.BrukersMeldekortDag(
                    dato = meldeperiode.periode.fraOgMed.plusDays(it.toLong()),
                    status = if (it < 7) InnmeldtStatus.DELTATT_UTEN_LØNN_I_TILTAKET else InnmeldtStatus.IKKE_BESVART,
                )
            },
        )
        meldekortContext.brukersMeldekortRepo.lagre(brukersMeldekort)
        return brukersMeldekort
    }

    /** Lar alle senere oppslag av navkontor feile. */
    private fun TestApplicationContext.navkontorFeiler() {
        oppfølgingskontorKlient.underOppslag = {
            navkontorFeiler()
            throw IllegalStateException("Oppslaget av navkontor feilet")
        }
    }

    @Test
    fun `skal ikke behandle automatisk når saksbehandler tar kjeden mens jobben simulerer`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )
                val kjede = sak.meldeperiodeKjeder.first()

                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = kjede.hentSisteMeldeperiode(),
                    mottatt = nå(clock),
                )
                brukersMeldekortRepo.lagre(brukersMeldekort)

                // Jobben har hentet saken og venter på simuleringen når saksbehandler oppretter en behandling av samme kjede.
                tac.utbetalingFakeKlient.underSimulering = {
                    tac.nyOpprettetMeldekortbehandling(sakId = sak.id, kjedeId = kjede.kjedeId)
                }

                tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock)

                // Saksbehandlers behandling er den eneste, og eier fortsatt brukers meldekort.
                val manuell = meldekortbehandlingRepo.hentForSakId(sak.id)!!.single()
                manuell.shouldBeInstanceOf<MeldekortUnderBehandling>()
                manuell.meldeperioder!!.brukersMeldekort.map { it.id } shouldBe listOf(brukersMeldekort.id)

                brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!.let {
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.HAR_ÅPEN_BEHANDLING
                    it.behandlesAutomatisk shouldBe true
                    it.behandlingId shouldBe null
                }
            }
        }
    }

    /** Brukeren er skjermet, så meldekortet hadde fått en Gosys-oppgave om det ikke allerede var behandlet. */
    @Test
    fun `skal ikke behandle automatisk et meldekort som var knyttet til en avbrutt behandling`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb
                val oppgaveKlient = tac.oppgaveKlient as OppgaveFakeKlient

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )
                val kjede = sak.meldeperiodeKjeder.first()
                (tac.personContext.fellesSkjermingsklient as FellesFakeSkjermingsklient).leggTil(sak.fnr, true)

                val brukersMeldekort = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = kjede.hentSisteMeldeperiode(),
                    mottatt = nå(clock),
                )
                brukersMeldekortRepo.lagre(brukersMeldekort)

                // Saksbehandler tar kjeden før jobben har kjørt, og behandlingen knyttes til meldekortet.
                val (_, behandling) = tac.nyOpprettetMeldekortbehandling(
                    sakId = sak.id,
                    kjedeId = kjede.kjedeId,
                )
                service.behandleBrukersMeldekort(clock)
                brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!
                    .behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.HAR_ÅPEN_BEHANDLING

                tac.meldekortContext.avbrytMeldekortbehandlingService.avbryt(
                    AvbrytMeldekortbehandlingKommando(
                        sakId = sak.id,
                        meldekortId = behandling.id,
                        begrunnelse = "Behandles ikke".toNonBlankString(),
                        markerMeldekortSomBehandlet = true,
                        saksbehandler = ObjectMother.saksbehandler(),
                        correlationId = CorrelationId.generate(),
                    ),
                ).getOrFail()
                val oppgaverFørJobben = oppgaveKlient.opprettedeOppgaveIder

                service.behandleBrukersMeldekort(clock = fixedClockAt(nå(clock).plusMinutes(2)))

                tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id)!!.godkjenteMeldekort.shouldBeEmpty()
                brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!.let {
                    it.behandlingId shouldBe behandling.id
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.BEHANDLET_I_AVBRUTT_BEHANDLING
                    it.behandlesAutomatisk shouldBe false
                }
                oppgaveKlient.opprettedeOppgaveIder shouldBe oppgaverFørJobben
            }
        }
    }

    /**
     * Den eldre innsendingen er lagret etter at den nyere ble behandlet i en avbrutt behandling, og er derfor erstattet av den.
     * Den avbrutte behandlingen er ikke blant de behandlede meldekortene for kjeden, så det er ikke dem som stopper den eldre innsendingen.
     */
    @Test
    fun `skal ikke behandle automatisk et eldre meldekort når en nyere innsending er behandlet i en avbrutt behandling`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo
                val service = tac.meldekortContext.automatiskMeldekortbehandlingJobb

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )
                val kjede = sak.meldeperiodeKjeder.first()

                val nyere = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = false,
                    sakId = sak.id,
                    meldeperiode = kjede.hentSisteMeldeperiode(),
                    mottatt = 1.april(2025).atTime(10, 0),
                )
                brukersMeldekortRepo.lagre(nyere)
                val (_, behandling) = tac.nyOpprettetMeldekortbehandling(
                    sakId = sak.id,
                    kjedeId = kjede.kjedeId,
                )
                tac.meldekortContext.avbrytMeldekortbehandlingService.avbryt(
                    AvbrytMeldekortbehandlingKommando(
                        sakId = sak.id,
                        meldekortId = behandling.id,
                        begrunnelse = "Behandles ikke".toNonBlankString(),
                        markerMeldekortSomBehandlet = true,
                        saksbehandler = ObjectMother.saksbehandler(),
                        correlationId = CorrelationId.generate(),
                    ),
                ).getOrFail()

                val eldre = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = kjede.hentSisteMeldeperiode(),
                    mottatt = 1.april(2025).atTime(9, 0),
                )
                brukersMeldekortRepo.lagre(eldre)

                service.behandleBrukersMeldekort(clock)

                tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id)!!.godkjenteMeldekort.shouldBeEmpty()
                brukersMeldekortRepo.hentForMeldekortId(eldre.id)!!.let {
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.NYERE_INNSENDING_ER_BEHANDLET
                    it.behandlesAutomatisk shouldBe false
                    it.behandlingId shouldBe null
                }
            }
        }
    }

    /**
     * Den nyere innsendingen er behandlet automatisk og har erstattet den eldre, som ble lagret etter behandlingen og ikke kunne behandles automatisk.
     * En manuell behandling av kjeden tar derfor ikke med den eldre innsendingen.
     */
    @Test
    fun `manuell behandling knytter ikke et meldekort som er erstattet av en nyere, automatisk behandlet innsending`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )
                val kjede = sak.meldeperiodeKjeder.first()

                val erstattet = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = false,
                    sakId = sak.id,
                    meldeperiode = kjede.hentSisteMeldeperiode(),
                    mottatt = nå(clock).minusHours(1),
                )
                val nyere = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = kjede.hentSisteMeldeperiode(),
                    mottatt = nå(clock),
                )
                brukersMeldekortRepo.lagre(nyere)
                tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock)
                brukersMeldekortRepo.hentForMeldekortId(nyere.id)!!.behandlingId shouldNotBe null
                brukersMeldekortRepo.lagre(erstattet)

                val (_, manuell) = tac.nyOpprettetMeldekortbehandling(
                    sakId = sak.id,
                    kjedeId = kjede.kjedeId,
                )

                manuell.meldeperioder!!.brukersMeldekort.shouldBeEmpty()
                brukersMeldekortRepo.hentForMeldekortId(erstattet.id)!!.behandlingId shouldBe null
            }
        }
    }

    @Test
    fun `automatisk behandling knytter også et eldre meldekort som venter på manuell behandling`() {
        runTest {
            withTestApplicationContext(clock = clock) { tac ->
                val brukersMeldekortRepo = tac.meldekortContext.brukersMeldekortRepo

                val sak = tac.søknadsbehandlingIverksattMedMeldeperioder(
                    periode = vedtaksperiode,
                    clock = clock,
                )
                val kjede = sak.meldeperiodeKjeder.first()

                val tilManuell = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = false,
                    sakId = sak.id,
                    meldeperiode = kjede.hentSisteMeldeperiode(),
                    mottatt = nå(clock).minusHours(1),
                    behandletAutomatiskStatus = MeldekortBehandletAutomatiskStatus.FOR_MANGE_DAGER_GODKJENT_FRAVÆR,
                )
                val nyere = ObjectMother.brukersMeldekort(
                    behandlesAutomatisk = true,
                    sakId = sak.id,
                    meldeperiode = kjede.hentSisteMeldeperiode(),
                    mottatt = nå(clock),
                )
                brukersMeldekortRepo.lagre(tilManuell)
                brukersMeldekortRepo.lagre(nyere)
                tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(clock)

                val behandling = tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id)!!.godkjenteMeldekort.single()
                    .shouldBeInstanceOf<MeldekortBehandletAutomatisk>()
                behandling.brukersMeldekort.id shouldBe nyere.id
                brukersMeldekortRepo.hentForMeldekortId(tilManuell.id)!!.let {
                    it.behandlingId shouldBe behandling.id
                    // Statusen forteller hvorfor meldekortet ikke ble behandlet automatisk, og endres ikke.
                    it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.FOR_MANGE_DAGER_GODKJENT_FRAVÆR
                }
            }
        }
    }

    @Test
    fun `skal behandle automatisk når saken har en åpen revurdering til forlengelse`() {
        // Hverdag innenfor økonomisystemets åpningstider, ellers hopper jobben over alle meldekort.
        withTestApplicationContext(clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0)))) { tac ->
            val (sak, _, _, revurdering) = iverksettSøknadsbehandlingOgStartRevurderingInnvilgelse(tac = tac)

            revurdering.resultat.shouldBeInstanceOf<Revurderingsresultat.Innvilgelse>()
            revurdering.erAvsluttet shouldBe false

            val brukersMeldekort = mottaMeldekortOgKjørJobb(tac, sak)

            val sisteMeldekortbehandling = tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id)!!.sisteGodkjenteMeldekort
            sisteMeldekortbehandling.shouldBeInstanceOf<MeldekortBehandletAutomatisk>()
            sisteMeldekortbehandling.brukersMeldekort.id shouldBe brukersMeldekort.id

            tac.meldekortContext.brukersMeldekortRepo
                .hentForMeldekortId(brukersMeldekort.id)!!
                .behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.BEHANDLET
        }
    }

    @Test
    fun `skal ikke behandle automatisk når saken har en åpen revurdering til stans`() {
        withTestApplicationContext(clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0)))) { tac ->
            val (sak, _, _, revurdering) = iverksettSøknadsbehandlingOgStartRevurderingStans(tac = tac)

            revurdering.resultat.shouldBeInstanceOf<Revurderingsresultat.Stans>()

            val brukersMeldekort = mottaMeldekortOgKjørJobb(tac, sak)

            tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id) shouldBe null
            tac.meldekortContext.brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!.let {
                it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.ER_UNDER_REVURDERING
                it.behandlesAutomatisk shouldBe true
            }
        }
    }

    @Test
    fun `skal ikke behandle automatisk når saken har en åpen omgjøring`() {
        withTestApplicationContext(clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0)))) { tac ->
            val (sak, _, _, revurdering) = iverksettSøknadsbehandlingOgStartRevurderingOmgjøring(tac = tac)!!

            // En omgjøring kan ende med opphør, selv om den starter som innvilgelse.
            revurdering.resultat.shouldBeInstanceOf<Omgjøringsresultat>()

            val brukersMeldekort = mottaMeldekortOgKjørJobb(tac, sak)

            tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id) shouldBe null
            tac.meldekortContext.brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!.let {
                it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.ER_UNDER_REVURDERING
                it.behandlesAutomatisk shouldBe true
            }
        }
    }

    private suspend fun ApplicationTestBuilder.mottaMeldekortOgKjørJobb(
        tac: TestApplicationContext,
        sak: Sak,
    ): BrukersMeldekort {
        val meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode()
        val (_, brukersMeldekort) = mottaMeldekortRequest(
            tac = tac,
            meldeperiodeId = meldeperiode.id,
            sakId = sak.id,
            dager = meldeperiode.tilUtfyltFraBruker(kanSendeInnHelgForMeldekort = sak.kanSendeInnHelgForMeldekort),
        )
        tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)
        return brukersMeldekort!!
    }

    /** Fravær med sterke velferdsgrunner annenhver dag fra starten av perioden, slik at ingen fraværsdager er sammenhengende. */
    private fun Meldeperiode.dagerMedFraværAnnenhverDag(antallFraværsdager: Int): List<BrukersMeldekort.BrukersMeldekortDag> {
        val fraværsdager = periode.tilDager().filterIndexed { index, _ -> index % 2 == 0 }.take(antallFraværsdager)
        require(fraværsdager.size == antallFraværsdager)
        return periode.tilDager().map { dato ->
            BrukersMeldekort.BrukersMeldekortDag(
                status = if (dato in fraværsdager) InnmeldtStatus.FRAVÆR_STERKE_VELFERDSGRUNNER_ELLER_JOBBINTERVJU else InnmeldtStatus.IKKE_BESVART,
                dato = dato,
            )
        }
    }
}
