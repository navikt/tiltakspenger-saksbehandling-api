package no.nav.tiltakspenger.saksbehandling.meldekort.infra.repo

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.server.testing.ApplicationTestBuilder
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.common.fixedClockAt
import no.nav.tiltakspenger.libs.dato.april
import no.nav.tiltakspenger.libs.dato.mai
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.saksbehandling.common.IsolatedDatabaseTest
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContext
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.brukersmeldekort.BrukersMeldekort
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortBehandletAutomatiskStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortUnderBehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortbehandlingStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.skalHaAkkumulatorKlarTilBehandling
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.mottaMeldekortMedForMyeFravær
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.mottaMeldekortRequest
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.taMeldekortbehanding
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.tilUtfyltFraBruker
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import org.junit.jupiter.api.Test

/**
 * Lagringen av akkumulatoren gjennom livsløpet: jobben oppretter den og legger meldekort i den, og saksbehandler tar den.
 * [MeldekortbehandlingPostgresRepo.oppdaterAkkumulator] øves både når kjeden allerede ligger i akkumulatoren og når en ny kjede legges til, med og uten prioritering.
 * Flagget skal fjernes i databasen når saksbehandler tar akkumulatoren.
 *
 * Isolert fordi jobben henter brukers meldekort på tvers av alle saker.
 * Klokka må stå på en hverdag innenfor økonomisystemets åpningstider, ellers hopper jobben over alle meldekort.
 */
class MeldekortbehandlingAkkumulatorRepoTest {

    @Test
    @IsolatedDatabaseTest
    fun `knytter meldekortet til akkumulatoren når kjeden allerede ligger i den`() {
        withTestApplicationContextAndPostgres(clock = klokke(), runIsolated = true) { tac ->
            val repo = tac.meldekortContext.meldekortbehandlingRepo
            val sak = iverksett(tac)
            val (_, første) = mottaMeldekortMedForMyeFravær(tac, sak, kjedeIndeks = 0)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)
            val før = repo.skalHaAkkumulatorKlarTilBehandling(sak.id, første.id)
            før.prioritering shouldBe null

            val (_, korrigering) = mottaMeldekortMedForMyeFravær(tac, sak, kjedeIndeks = 0)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)

            tac.meldekortContext.brukersMeldekortRepo.hentForMeldekortId(korrigering.id)!!.let {
                it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.FOR_MANGE_DAGER_GODKJENT_FRAVÆR
                it.behandlesAutomatisk shouldBe false
            }
            val etter = repo.skalHaAkkumulatorKlarTilBehandling(sak.id, første.id, korrigering.id)
            etter.id shouldBe før.id
            etter.kjedeIder shouldBe før.kjedeIder
            etter.prioritering shouldBe null
            (etter.sistEndret > før.sistEndret) shouldBe true

            // Med en utdatert sistEndret har noen andre endret akkumulatoren i mellomtiden, så ingenting lagres.
            repo.oppdaterAkkumulator(før, forventetSistEndret = før.sistEndret) shouldBe false
            repo.hent(før.id) shouldBe etter
        }
    }

    /**
     * Første kjede er behandlet automatisk, og andre kjede ligger i en akkumulator uten prioritering.
     * En korrigering av første kjede som ikke kan behandles automatisk, legges som en ny kjede i akkumulatoren.
     * Korrigeringen er mottatt før fristen for prioritering, så akkumulatoren arver prioriteringen.
     */
    @Test
    @IsolatedDatabaseTest
    fun `legger en ny kjede i akkumulatoren og arver prioriteringen`() {
        withTestApplicationContextAndPostgres(clock = klokke(), runIsolated = true) { tac ->
            val repo = tac.meldekortContext.meldekortbehandlingRepo
            val sak = iverksett(tac)
            val (førsteKjede, andreKjede) = sak.meldeperiodeKjeder.map { it.kjedeId }
            val behandletAutomatisk = mottaGyldigMeldekort(tac, sak)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)
            tac.meldekortContext.brukersMeldekortRepo.hentForMeldekortId(behandletAutomatisk.id)!!
                .behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.BEHANDLET
            // Jobben venter til utbetalingen fra forrige meldekort er kvittert.
            tac.utbetalingContext.sendUtbetalingerJobb.sendUtbetalingerTilHelved()
            tac.utbetalingContext.oppdaterUtbetalingsstatusJobb.oppdaterUtbetalingsstatus()

            mottaMeldekortMedForMyeFravær(tac, sak, kjedeIndeks = 1)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)
            val før = repo.hentForSakId(sak.id)!!.single { it.erAkkumulator }.shouldBeInstanceOf<MeldekortUnderBehandling>()
            før.kjedeIder shouldBe listOf(andreKjede)
            før.prioritering shouldBe null

            val (_, korrigering) = mottaMeldekortMedForMyeFravær(tac, sak, kjedeIndeks = 0)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)

            val etter = repo.hent(før.id).shouldBeInstanceOf<MeldekortUnderBehandling>()
            etter.erAkkumulator shouldBe true
            etter.status shouldBe MeldekortbehandlingStatus.KLAR_TIL_BEHANDLING
            etter.meldeperioder!!.map { it.kjedeId } shouldBe listOf(førsteKjede, andreKjede)
            etter.meldeperioder!!.single { it.kjedeId == andreKjede } shouldBe før.meldeperioder!!.single()
            etter.meldeperioder!!.single { it.kjedeId == førsteKjede }.brukersMeldekort.single().id shouldBe korrigering.id
            etter.prioritering!!.begrunnelse.verdi shouldBe
                "Korrigert meldekort ble mottatt kort tid etter forrige meldekort for perioden, men kunne ikke behandles automatisk."
        }
    }

    /**
     * Når saksbehandler tar akkumulatoren, er den ikke lenger en akkumulator.
     * Et nytt meldekort på en annen kjede legges derfor ikke i den, og det opprettes heller ingen ny akkumulator, siden saken har en åpen behandling som ikke er sendt til beslutning.
     */
    @Test
    @IsolatedDatabaseTest
    fun `fjerner akkumulatorflagget når saksbehandler tar akkumulatoren`() {
        withTestApplicationContextAndPostgres(clock = klokke(), runIsolated = true) { tac ->
            val repo = tac.meldekortContext.meldekortbehandlingRepo
            val (sak, akkumulator) = akkumulatorKlarTilBehandling(tac)
            val saksbehandler = ObjectMother.saksbehandler()

            taMeldekortbehanding(tac, sak.id, akkumulator.id, saksbehandlerEllerBeslutter = saksbehandler)!!

            repo.hent(akkumulator.id).shouldBeInstanceOf<MeldekortUnderBehandling>().let {
                it.erAkkumulator shouldBe false
                it.status shouldBe MeldekortbehandlingStatus.UNDER_BEHANDLING
                it.saksbehandler shouldBe saksbehandler.navIdent
            }
            skalIkkeLeggeNyttMeldekortIEnAkkumulator(tac, sak, akkumulator.id)
        }
    }

    private fun klokke() = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0)))

    /** Vedtaksperioden går over flere kjeder, slik at jobben kan legge en ny kjede i akkumulatoren. */
    private suspend fun ApplicationTestBuilder.iverksett(tac: TestApplicationContext): Sak {
        val (sak) = iverksettSøknadsbehandling(
            tac = tac,
            innvilgelsesperioder = ObjectMother.innvilgelsesperioder(periode = 1.til(30.april(2025))),
        )
        return sak
    }

    private suspend fun ApplicationTestBuilder.akkumulatorKlarTilBehandling(
        tac: TestApplicationContext,
    ): Pair<Sak, MeldekortUnderBehandling> {
        val sak = iverksett(tac)
        val (_, brukersMeldekort) = mottaMeldekortMedForMyeFravær(tac, sak, kjedeIndeks = 0)
        tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)
        return sak to tac.meldekortContext.meldekortbehandlingRepo.skalHaAkkumulatorKlarTilBehandling(sak.id, brukersMeldekort.id)
    }

    private suspend fun ApplicationTestBuilder.mottaGyldigMeldekort(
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
        return brukersMeldekort!!
    }

    private suspend fun ApplicationTestBuilder.skalIkkeLeggeNyttMeldekortIEnAkkumulator(
        tac: TestApplicationContext,
        sak: Sak,
        behandlingId: MeldekortId,
    ) {
        val før = tac.meldekortContext.meldekortbehandlingRepo.hent(behandlingId)!!
        val (_, brukersMeldekort) = mottaMeldekortMedForMyeFravær(tac, sak, kjedeIndeks = 1)
        tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)

        tac.meldekortContext.brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!.let {
            it.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.FOR_MANGE_DAGER_GODKJENT_FRAVÆR
            it.behandlesAutomatisk shouldBe false
            it.behandlingId shouldBe null
        }
        tac.meldekortContext.meldekortbehandlingRepo.hentForSakId(sak.id)!!.let { behandlinger ->
            behandlinger.single() shouldBe før
            behandlinger.filter { it.erAkkumulator }.shouldBeEmpty()
        }
    }
}
