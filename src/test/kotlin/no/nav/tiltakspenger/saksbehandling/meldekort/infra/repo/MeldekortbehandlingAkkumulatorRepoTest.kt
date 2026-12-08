package no.nav.tiltakspenger.saksbehandling.meldekort.infra.repo

import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.server.testing.ApplicationTestBuilder
import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.common.fixedClockAt
import no.nav.tiltakspenger.libs.dato.april
import no.nav.tiltakspenger.libs.dato.mai
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.saksbehandling.common.IsolatedDatabaseTest
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContext
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortBehandletAutomatiskStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortUnderBehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortbehandlingStatus
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgOppdaterMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.mottaMeldekortMedForMyeFravær
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.mottaMeldekortRequest
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettMeldekortbehandlingForSakId
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.sendMeldekortbehandlingTilBeslutning
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.settMeldekortAkkumulator
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.taMeldekortbehanding
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.tilUtfyltFraBruker
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.underkjennMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import org.junit.jupiter.api.Test

/**
 * [MeldekortbehandlingPostgresRepo.oppdaterAkkumulator] når jobben legger et meldekort fra bruker i en åpen akkumulator.
 * Akkumulatoren er sendt til beslutning og underkjent, slik at beregningen, simuleringen og utbetalingskontrollen er satt.
 * Ligger kjeden allerede i akkumulatoren, beholdes feltene, og prioriteringen øves både med og uten verdi.
 * Legges en ny kjede til, nulles feltene ut, siden de ikke omfatter den nye kjeden.
 * En tom akkumulator, opprettet manuelt uten meldeperioder, får kjeden som sin første meldeperiode.
 *
 * Isolert fordi jobben henter brukers meldekort på tvers av alle saker.
 * Klokka må stå på en hverdag innenfor økonomisystemets åpningstider, ellers hopper jobben over alle meldekort.
 */
class MeldekortbehandlingAkkumulatorRepoTest {

    @Test
    @IsolatedDatabaseTest
    fun `knytter meldekortet til akkumulatoren og beholder beregning, simulering, utbetalingskontroll og prioritering`() {
        knytterMeldekortetTilAkkumulatoren(prioriteringBegrunnelse = "Haster")
    }

    @Test
    @IsolatedDatabaseTest
    fun `knytter meldekortet til en akkumulator uten prioritering`() {
        knytterMeldekortetTilAkkumulatoren(prioriteringBegrunnelse = null)
    }

    @Test
    @IsolatedDatabaseTest
    fun `legger en ny kjede i akkumulatoren og nuller beregning, simulering og utbetalingskontroll`() {
        withTestApplicationContextAndPostgres(clock = klokke(), runIsolated = true) { tac ->
            val repo = tac.meldekortContext.meldekortbehandlingRepo
            val (sak, før) = underkjentAkkumulator(tac, prioriteringBegrunnelse = "Haster")
            val (førsteKjede, andreKjede) = sak.meldeperiodeKjeder.map { it.kjedeId }
            før.kjedeIder shouldBe listOf(førsteKjede)

            val (_, brukersMeldekort) = mottaMeldekortMedForMyeFravær(tac, sak, kjedeIndeks = 1)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)

            val lagretMeldekort = tac.meldekortContext.brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort.id)!!
            lagretMeldekort.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.FOR_MANGE_DAGER_GODKJENT_FRAVÆR
            lagretMeldekort.behandlesAutomatisk shouldBe false

            val etter = repo.hent(før.id).shouldBeInstanceOf<MeldekortUnderBehandling>()
            etter.meldeperioder!!.map { it.kjedeId } shouldBe listOf(førsteKjede, andreKjede)
            etter.meldeperioder!!.single { it.kjedeId == førsteKjede } shouldBe før.meldeperioder!!.single()
            etter.meldeperioder!!.single { it.kjedeId == andreKjede }.brukersMeldekort.single().id shouldBe brukersMeldekort.id
            etter.erAkkumulator shouldBe true
            etter.status shouldBe før.status
            etter.saksbehandler shouldBe før.saksbehandler
            etter.beregning shouldBe null
            etter.simulering shouldBe null
            etter.utbetalingskontroll shouldBe null
            etter.prioritering?.begrunnelse shouldBe før.prioritering?.begrunnelse
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `legger kjeden i en tom akkumulator som er opprettet uten meldeperioder`() {
        withTestApplicationContextAndPostgres(clock = klokke(), runIsolated = true) { tac ->
            val repo = tac.meldekortContext.meldekortbehandlingRepo
            val saksbehandler = ObjectMother.saksbehandler()
            val (sak) = iverksettSøknadsbehandling(tac = tac, saksbehandler = saksbehandler)
            val (_, tom) = opprettMeldekortbehandlingForSakId(tac, sak.id, kjedeIder = emptyList(), saksbehandler = saksbehandler)!!
            tom.meldeperioder shouldBe null
            settMeldekortAkkumulator(tac, sak.id, tom.id, erAkkumulator = true, saksbehandler = saksbehandler)!!

            val (_, brukersMeldekort) = mottaMeldekortMedForMyeFravær(tac, sak, kjedeIndeks = 0)
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)

            val etter = repo.hent(tom.id).shouldBeInstanceOf<MeldekortUnderBehandling>()
            etter.erAkkumulator shouldBe true
            etter.status shouldBe MeldekortbehandlingStatus.UNDER_BEHANDLING
            etter.saksbehandler shouldBe saksbehandler.navIdent
            etter.meldeperioder!!.single().let {
                it.kjedeId shouldBe sak.meldeperiodeKjeder.first().kjedeId
                it.brukersMeldekort.single().id shouldBe brukersMeldekort.id
            }
            etter.beregning shouldBe null
        }
    }

    private fun klokke() = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0)))

    /**
     * Oppretter en akkumulator på første kjede, som er sendt til beslutning og underkjent.
     * Vedtaksperioden går over flere kjeder, slik at jobben kan legge en ny kjede i akkumulatoren.
     */
    private suspend fun ApplicationTestBuilder.underkjentAkkumulator(
        tac: TestApplicationContext,
        prioriteringBegrunnelse: String?,
    ): Pair<Sak, MeldekortUnderBehandling> {
        val (sak, _, _, opprettet) = iverksettSøknadsbehandlingOgOppdaterMeldekortbehandling(
            tac = tac,
            prioriteringBegrunnelse = prioriteringBegrunnelse,
            vedtaksperiode = 1.til(30.april(2025)),
        )!!
        sendMeldekortbehandlingTilBeslutning(tac, sak.id, opprettet.id)!!
        val beslutter = ObjectMother.beslutter("beslutter")
        taMeldekortbehanding(tac, sak.id, opprettet.id, saksbehandlerEllerBeslutter = beslutter)!!
        underkjennMeldekortbehandling(tac, sak.id, opprettet.id, beslutter = beslutter)!!
        settMeldekortAkkumulator(tac, sak.id, opprettet.id, erAkkumulator = true)!!
        val akkumulator = tac.meldekortContext.meldekortbehandlingRepo.hent(opprettet.id).shouldBeInstanceOf<MeldekortUnderBehandling>()
        akkumulator.beregning.shouldNotBeNull()
        akkumulator.simulering.shouldNotBeNull()
        akkumulator.utbetalingskontroll.shouldNotBeNull()
        akkumulator.prioritering?.begrunnelse?.verdi shouldBe prioriteringBegrunnelse
        return sak to akkumulator
    }

    private fun knytterMeldekortetTilAkkumulatoren(prioriteringBegrunnelse: String?) {
        withTestApplicationContextAndPostgres(clock = klokke(), runIsolated = true) { tac ->
            val repo = tac.meldekortContext.meldekortbehandlingRepo
            val (sak, før) = underkjentAkkumulator(tac, prioriteringBegrunnelse)

            val meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode()
            val (_, brukersMeldekort) = mottaMeldekortRequest(
                tac = tac,
                meldeperiodeId = meldeperiode.id,
                sakId = sak.id,
                dager = meldeperiode.tilUtfyltFraBruker(kanSendeInnHelgForMeldekort = sak.kanSendeInnHelgForMeldekort),
            )
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)

            val lagretMeldekort = tac.meldekortContext.brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort!!.id)!!
            lagretMeldekort.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.HAR_ÅPEN_BEHANDLING
            lagretMeldekort.behandlesAutomatisk shouldBe false

            val etter = repo.hent(før.id).shouldBeInstanceOf<MeldekortUnderBehandling>()
            etter.meldeperioder!!.single().brukersMeldekort.single().id shouldBe brukersMeldekort.id
            etter.erAkkumulator shouldBe true
            etter.status shouldBe før.status
            etter.saksbehandler shouldBe før.saksbehandler
            etter.beregning shouldBe før.beregning
            etter.simulering shouldBe før.simulering
            etter.utbetalingskontroll shouldBe før.utbetalingskontroll
            etter.prioritering?.begrunnelse shouldBe før.prioritering?.begrunnelse
            (etter.sistEndret > før.sistEndret) shouldBe true

            // Med en utdatert sistEndret har noen andre endret akkumulatoren i mellomtiden, så ingenting lagres.
            repo.oppdaterAkkumulator(før, forventetSistEndret = før.sistEndret) shouldBe false
            repo.hent(før.id) shouldBe etter
        }
    }
}
