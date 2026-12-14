package no.nav.tiltakspenger.saksbehandling.behandling.infra.jobb

import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.server.testing.ApplicationTestBuilder
import no.nav.tiltakspenger.libs.common.fixedClockAt
import no.nav.tiltakspenger.libs.common.getOrFail
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.dato.mai
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandlingsstatus
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Revurdering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Revurderingsresultat
import no.nav.tiltakspenger.saksbehandling.common.IsolatedDatabaseTest
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContextMedPostgres
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.httpKlientUventetStatus
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettOgIverksettMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.TiltaksdeltakelseEndringBehandlet.RevurderingOpprettet
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.medPeriode
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.KunneIkkeSimulere
import org.junit.jupiter.api.Test

/**
 * Tester at jobben følger økonomisystemets åpningstid på samme måte som automatisk behandling av meldekort.
 * Revurderingen er en stans med utbetaling etter sluttdatoen, så den må simuleres.
 * Fredag 2. mai 2025 er økonomisystemet antatt åpent kl. 12 og muligens åpent kl. 18, og søndag 4. mai er det stengt.
 * Jobben tømmer hele køen, så testene kjører isolert.
 */
class DelautomatiskRevurderingJobbTest {

    @Test
    @IsolatedDatabaseTest
    fun `hopper over revurderingene når økonomisystemet er stengt`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val revurdering = opprettAutomatiskStansSomMåSimuleres(tac)
            val jobb = tac.behandlingContext.delautomatiskRevurderingJobb

            jobb.automatiskBehandleRevurderinger(clock = fixedClockAt(4.mai(2025).atTime(12, 0)))
            tac.hentStatus(revurdering) shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING

            jobb.automatiskBehandleRevurderinger(clock = fixedClockAt(2.mai(2025).atTime(12, 0)))
            tac.hentStatus(revurdering) shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `setter jobben på pause når økonomisystemet muligens er åpent og simuleringen svarer stengt`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val revurdering = opprettAutomatiskStansSomMåSimuleres(tac)
            val jobb = tac.behandlingContext.delautomatiskRevurderingJobb

            tac.utbetalingFakeKlient.simulerFeil = stengt
            jobb.automatiskBehandleRevurderinger(clock = fixedClockAt(2.mai(2025).atTime(18, 0)))
            tac.hentStatus(revurdering) shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING

            // Simuleringen virker igjen, men jobben står på pause i fem minutter etter første stengt-svar.
            tac.utbetalingFakeKlient.simulerFeil = null
            jobb.automatiskBehandleRevurderinger(clock = fixedClockAt(2.mai(2025).atTime(18, 4, 59)))
            tac.hentStatus(revurdering) shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING

            jobb.automatiskBehandleRevurderinger(clock = fixedClockAt(2.mai(2025).atTime(18, 5)))
            tac.hentStatus(revurdering) shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
        }
    }

    @Test
    @IsolatedDatabaseTest
    fun `setter ikke jobben på pause når simuleringen svarer stengt i antatt åpningstid`() {
        withTestApplicationContextAndPostgres(runIsolated = true) { tac ->
            val revurdering = opprettAutomatiskStansSomMåSimuleres(tac)
            val jobb = tac.behandlingContext.delautomatiskRevurderingJobb

            tac.utbetalingFakeKlient.simulerFeil = stengt
            jobb.automatiskBehandleRevurderinger(clock = fixedClockAt(2.mai(2025).atTime(12, 0)))
            tac.hentStatus(revurdering) shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING

            tac.utbetalingFakeKlient.simulerFeil = null
            jobb.automatiskBehandleRevurderinger(clock = fixedClockAt(2.mai(2025).atTime(12, 0, 1)))
            tac.hentStatus(revurdering) shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
        }
    }

    private val stengt = KunneIkkeSimulere.Stengt(httpKlientUventetStatus(statusCode = 502, body = "simulering stengt"))

    /**
     * Innvilger deltakelsen, utbetaler første meldeperiode, 6.–17. januar 2025, og lar jobben for endringer i tiltaksdeltakelse opprette en automatisk stans fra 11. januar.
     */
    private suspend fun ApplicationTestBuilder.opprettAutomatiskStansSomMåSimuleres(tac: TestApplicationContextMedPostgres): Revurdering {
        val deltakelse = tac.tiltaksdeltakelse(6.januar(2025) til 5.mai(2025))
        val (sak) = iverksettSøknadsbehandling(
            tac = tac,
            tiltaksdeltakelse = deltakelse,
            innvilgelsesperioder = innvilgelsesperioder(deltakelse.lukketPeriode!!, deltakelse),
        )
        opprettOgIverksettMeldekortbehandling(
            tac = tac,
            sakId = sak.id,
            kjedeId = sak.meldeperiodeKjeder.first().kjedeId,
        ).shouldNotBeNull()

        tac.oppdaterTiltaksdeltakelse(
            sak.fnr,
            deltakelse.medPeriode(tilOgMed = 10.januar(2025)).copy(deltakelseStatus = TiltakDeltakerstatus.Avbrutt),
        )
        tac.tiltakContext.tiltaksdeltakerRepo.registrerUbehandletEndring(
            id = deltakelse.internDeltakelseId,
            sakId = sak.id,
            tidspunkt = nå(tac.clock).minusMinutes(20),
        )
        val deltaker = tac.tiltakContext.tiltaksdeltakerRepo.hentTiltaksdeltaker(deltakelse.eksternDeltakelseId).shouldNotBeNull()
        tac.behandlingContext.oppdatertTiltaksdeltakelseJobb.behandleDeltaker(deltaker).getOrFail().shouldBeInstanceOf<RevurderingOpprettet>()

        return tac.sakContext.sakRepo.hentForSakId(sak.id)!!.rammebehandlinger.last().shouldBeInstanceOf<Revurdering>().also {
            it.resultat.shouldBeInstanceOf<Revurderingsresultat.Stans>()
            it.status shouldBe Rammebehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING
        }
    }

    private fun TestApplicationContextMedPostgres.hentStatus(revurdering: Revurdering): Rammebehandlingsstatus =
        behandlingContext.rammebehandlingRepo.hent(revurdering.id).status
}
