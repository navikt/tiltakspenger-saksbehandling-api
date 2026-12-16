package no.nav.tiltakspenger.saksbehandling.meldekort.infra.repo

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.ktor.server.testing.ApplicationTestBuilder
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.common.fixedClockAt
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.dato.mai
import no.nav.tiltakspenger.saksbehandling.common.IsolatedDatabaseTest
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContext
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.felles.Forsøkshistorikk
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortBehandletAutomatiskStatus
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.mottaMeldekortRequest
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.tilUtfyltFraBruker
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * Aggregat-test for køen av brukers meldekort som skal behandles automatisk, jf. testtaksonomien i `AGENTS.md`.
 *
 * Spørringen velger ut på tvers av alle saker, så testen bygger flere saker og asserter hele køen, uten å filtrere på `sakId`.
 *
 * Den indre `order by` finnes for `distinct on (mk.sak_id)`, og velger det nyeste meldekortet i den eldste kjeden per sak.
 * Den ytre `order by` gir køen rekkefølge på tvers av saker, etter når det valgte meldekortet ble mottatt, slik at et meldekort som har ventet lenge ikke stadig må vike for nyere.
 */
class BrukersMeldekortAggregatTest {

    @Test
    @IsolatedDatabaseTest
    fun `køen tar ett meldekort per sak, venter på at forrige utbetaling er gjort opp, og rykker fram til neste kjede`() {
        withTestApplicationContextAndPostgres(
            clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0))),
            runIsolated = true,
        ) { tac ->
            val (aFørste, aAndre) = sakMedMeldekortPåToKjeder(tac)
            val (bFørste, bAndre) = sakMedMeldekortPåToKjeder(tac)

            val repo = tac.meldekortContext.brukersMeldekortRepo

            // `distinct on (sak_id)`: én rad per sak, og det er den eldste kjeden som står for tur.
            repo.hentMeldekortSomSkalBehandlesAutomatisk(nå = nå(tac.clock), limit = 10).map { it.id } shouldContainExactlyInAnyOrder
                listOf(aFørste, bFørste)

            // Limit batcher køen, så en jobbkjøring kan ta en håndfull saker av gangen.
            repo.hentMeldekortSomSkalBehandlesAutomatisk(nå = nå(tac.clock), limit = 1).size shouldBe 1

            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)

            // Behandlingen lager en utbetaling som ennå ikke er gjort opp, og da holdes hele saken utenfor køen.
            // Det er dette som hindrer at meldekort nummer to behandles før det første er utbetalt.
            repo.hentMeldekortSomSkalBehandlesAutomatisk(nå = nå(tac.clock), limit = 10).shouldBeEmpty()

            tac.utbetalingContext.sendUtbetalingerJobb.sendUtbetalingerTilHelved()
            tac.utbetalingContext.oppdaterUtbetalingsstatusJobb.oppdaterUtbetalingsstatus()

            // Med utbetalingen kvittert ut rykker køen fram til neste kjede på begge sakene.
            repo.hentMeldekortSomSkalBehandlesAutomatisk(nå = nå(tac.clock), limit = 10).map { it.id } shouldContainExactlyInAnyOrder
                listOf(aAndre, bAndre)
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `køen holder tilbake saken mens det første meldekortet venter på neste forsøk`() {
        withTestApplicationContextAndPostgres(
            clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0))),
            runIsolated = true,
        ) { tac ->
            val (aFørste) = sakMedMeldekortPåToKjeder(tac)
            val (bFørste) = sakMedMeldekortPåToKjeder(tac)

            val repo = tac.meldekortContext.brukersMeldekortRepo
            val forrigeForsøk = nå(tac.clock).truncatedTo(ChronoUnit.SECONDS)
            val nesteForsøk = forrigeForsøk.plusMinutes(1)
            repo.oppdaterAutomatiskBehandletStatus(
                meldekortId = aFørste,
                status = MeldekortBehandletAutomatiskStatus.UKJENT_FEIL,
                behandlesAutomatisk = true,
                metadata = Forsøkshistorikk(forrigeForsøk = forrigeForsøk, nesteForsøk = nesteForsøk, antallForsøk = 1),
                prioritering = null,
            )

            // Meldekortet på andre kjede skal ikke slippe forbi det som venter.
            repo.hentMeldekortSomSkalBehandlesAutomatisk(nå = nesteForsøk.minusSeconds(1), limit = 10).map { it.id } shouldContainExactlyInAnyOrder
                listOf(bFørste)

            repo.hentMeldekortSomSkalBehandlesAutomatisk(nå = nesteForsøk, limit = 10).map { it.id } shouldContainExactlyInAnyOrder
                listOf(aFørste, bFørste)
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `køen tar det nyeste meldekortet i den eldste kjeden når flere venter på samme kjede`() {
        withTestApplicationContextAndPostgres(
            clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0))),
            runIsolated = true,
        ) { tac ->
            val (sak) = iverksettSøknadsbehandling(tac = tac)
            val mottatt = listOf(0, 0, 1, 0).map { kjedeIndeks ->
                val meldeperiode = sak.meldeperiodeKjeder[kjedeIndeks].hentSisteMeldeperiode()
                mottaMeldekortRequest(
                    tac = tac,
                    meldeperiodeId = meldeperiode.id,
                    sakId = sak.id,
                    dager = meldeperiode.tilUtfyltFraBruker(kanSendeInnHelgForMeldekort = sak.kanSendeInnHelgForMeldekort),
                    journalpostId = UUID.randomUUID().toString(),
                ).second!!.id
            }

            // Det siste meldekortet på første kjede er mottatt etter meldekortet på andre kjede, men den eldste kjeden står fortsatt for tur.
            tac.meldekortContext.brukersMeldekortRepo.hentMeldekortSomSkalBehandlesAutomatisk(nå = nå(tac.clock), limit = 10)
                .map { it.id } shouldBe listOf(mottatt.last())
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `køen tar sakene i rekkefølgen det valgte meldekortet ble mottatt, uavhengig av når saken ble opprettet`() {
        withTestApplicationContextAndPostgres(
            clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0))),
            runIsolated = true,
        ) { tac ->
            val (sakA) = iverksettSøknadsbehandling(tac = tac)
            val (sakB) = iverksettSøknadsbehandling(tac = tac)
            val nå = nå(tac.clock)

            suspend fun mottaPåFørsteKjede(sak: Sak, mottatt: LocalDateTime): MeldekortId {
                val meldeperiode = sak.meldeperiodeKjeder[0].hentSisteMeldeperiode()
                return mottaMeldekortRequest(
                    tac = tac,
                    meldeperiodeId = meldeperiode.id,
                    sakId = sak.id,
                    dager = meldeperiode.tilUtfyltFraBruker(kanSendeInnHelgForMeldekort = sak.kanSendeInnHelgForMeldekort),
                    mottatt = mottatt,
                    journalpostId = UUID.randomUUID().toString(),
                ).second!!.id
            }

            mottaPåFørsteKjede(sakA, nå.minusHours(3))
            val bMeldekort = mottaPåFørsteKjede(sakB, nå.minusHours(2))
            val aSiste = mottaPåFørsteKjede(sakA, nå.minusHours(1))

            val repo = tac.meldekortContext.brukersMeldekortRepo

            // Sak A har det eldste meldekortet, men det er det nyeste meldekortet i kjeden som behandles, og det er mottatt etter meldekortet på sak B.
            repo.hentMeldekortSomSkalBehandlesAutomatisk(nå = nå(tac.clock), limit = 10).map { it.id } shouldBe
                listOf(bMeldekort, aSiste)

            repo.hentMeldekortSomSkalBehandlesAutomatisk(nå = nå(tac.clock), limit = 1).map { it.id } shouldBe
                listOf(bMeldekort)
        }
    }

    /**
     * Bygger en sak med brukers meldekort på de to første meldeperiodekjedene, gjennom route-laget.
     *
     * @return id-ene til meldekortet på første og andre kjede, i den rekkefølgen.
     */
    private suspend fun ApplicationTestBuilder.sakMedMeldekortPåToKjeder(
        tac: TestApplicationContext,
    ): Pair<MeldekortId, MeldekortId> {
        val (sak) = iverksettSøknadsbehandling(tac = tac)
        val meldekortIder = (0..1).map { kjedeIndeks ->
            val meldeperiode = sak.meldeperiodeKjeder[kjedeIndeks].hentSisteMeldeperiode()
            val (_, brukersMeldekort) = mottaMeldekortRequest(
                tac = tac,
                meldeperiodeId = meldeperiode.id,
                sakId = sak.id,
                dager = meldeperiode.tilUtfyltFraBruker(kanSendeInnHelgForMeldekort = sak.kanSendeInnHelgForMeldekort),
            )
            brukersMeldekort!!.id
        }
        return meldekortIder[0] to meldekortIder[1]
    }
}
