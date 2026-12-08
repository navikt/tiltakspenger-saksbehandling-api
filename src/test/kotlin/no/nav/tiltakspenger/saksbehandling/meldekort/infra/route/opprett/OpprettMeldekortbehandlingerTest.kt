package no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.opprett

import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.ktor.test.common.ForventetRespons
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContext
import no.nav.tiltakspenger.saksbehandling.infra.route.harKode
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortbehandlingStatus
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettMeldekortbehandlingForSakId
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettMeldekortbehandlinger
import org.junit.jupiter.api.Test

class OpprettMeldekortbehandlingerTest {
    @Test
    fun `oppretter én behandling per sak, med kjedene på samme sak i samme behandling`() {
        withTestApplicationContext { tac ->
            val saksbehandler = ObjectMother.saksbehandler()
            val (sakA) = iverksettSøknadsbehandling(tac, innvilgelsesperioder = innvilgelsesperioder(1 til 31.januar(2025)))
            val (sakB) = iverksettSøknadsbehandling(tac, innvilgelsesperioder = innvilgelsesperioder(1 til 31.januar(2025)))
            val (førsteKjedeA, andreKjedeA) = sakA.meldeperiodeKjeder.map { it.kjedeId }
            val førsteKjedeB = sakB.meldeperiodeKjeder.first().kjedeId

            val opprettede = opprettMeldekortbehandlinger(
                tac = tac,
                // Kjedene på sak A er spredt og i omvendt rekkefølge, for å verifisere grupperingen og sorteringen.
                kjeder = listOf(
                    sakA.id to andreKjedeA,
                    sakB.id to førsteKjedeB,
                    sakA.id to førsteKjedeA,
                ),
                saksbehandler = saksbehandler,
            )!!

            opprettede.map { (sak) -> sak.id } shouldBe listOf(sakA.id, sakB.id)
            val (oppdatertSakA, behandlingA) = opprettede[0]
            val (oppdatertSakB, behandlingB) = opprettede[1]
            behandlingA.meldeperioder!!.map { it.kjedeId } shouldBe listOf(førsteKjedeA, andreKjedeA)
            behandlingB.meldeperioder!!.map { it.kjedeId } shouldBe listOf(førsteKjedeB)
            listOf(behandlingA, behandlingB).forEach {
                it.status shouldBe MeldekortbehandlingStatus.UNDER_BEHANDLING
                it.saksbehandler shouldBe saksbehandler.navIdent
            }
            oppdatertSakA.meldekortbehandlinger.single() shouldBe behandlingA
            oppdatertSakB.meldekortbehandlinger.single() shouldBe behandlingB
        }
    }

    @Test
    fun `oppretter ingen behandlinger dersom én av sakene feiler`() {
        withTestApplicationContext { tac ->
            val (sakA) = iverksettSøknadsbehandling(tac, innvilgelsesperioder = innvilgelsesperioder(1 til 31.januar(2025)))
            val (sakB) = iverksettSøknadsbehandling(tac, innvilgelsesperioder = innvilgelsesperioder(1 til 31.januar(2025)))
            val kjedeB = sakB.meldeperiodeKjeder.first().kjedeId
            opprettMeldekortbehandlingForSakId(tac = tac, sakId = sakB.id, kjedeId = kjedeB)!!

            opprettMeldekortbehandlinger(
                tac = tac,
                kjeder = listOf(
                    sakA.id to sakA.meldeperiodeKjeder.first().kjedeId,
                    sakB.id to kjedeB,
                ),
                forventet = ForventetRespons(400, contentType = "application/json; charset=UTF-8"),
                medJsonBody = { it harKode "kjede_er_under_behandling" },
            )

            tac.sakContext.sakRepo.hentForSakId(sakA.id)!!.meldekortbehandlinger.size shouldBe 0
            tac.sakContext.sakRepo.hentForSakId(sakB.id)!!.meldekortbehandlinger.size shouldBe 1
        }
    }

    @Test
    fun `feiler dersom kjeder er tom`() {
        withTestApplicationContext { tac ->
            opprettMeldekortbehandlinger(
                tac = tac,
                kjeder = emptyList(),
                forventet = ForventetRespons(400, contentType = "application/json; charset=UTF-8"),
                medJsonBody = { it harKode "kjeder_mangler" },
            )
        }
    }
}
