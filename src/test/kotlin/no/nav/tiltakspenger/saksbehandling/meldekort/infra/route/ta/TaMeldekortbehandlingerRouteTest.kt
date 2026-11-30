package no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.ta

import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.libs.ktor.test.common.ForventetRespons
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContext
import no.nav.tiltakspenger.saksbehandling.infra.route.harKode
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortbehandlingStatus
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgOpprettMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgSendMeldekortbehandlingTilBeslutning
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOpprettMeldekortbehandlingOgLeggTilbake
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.taMeldekortbehandlinger
import org.junit.jupiter.api.Test

class TaMeldekortbehandlingerRouteTest {
    @Test
    fun `saksbehandler kan ta flere meldekortbehandlinger på ulike saker`() {
        withTestApplicationContext { tac ->
            val saksbehandler = ObjectMother.saksbehandler("saksbehandlerSomTar")
            val (sakA, _, _, behandlingA) = iverksettSøknadsbehandlingOpprettMeldekortbehandlingOgLeggTilbake(tac)!!
            val (sakB, _, _, behandlingB) = iverksettSøknadsbehandlingOpprettMeldekortbehandlingOgLeggTilbake(tac)!!

            val tatte = taMeldekortbehandlinger(
                tac = tac,
                behandlinger = listOf(sakA.id to behandlingA.id, sakB.id to behandlingB.id),
                saksbehandlerEllerBeslutter = saksbehandler,
            )!!

            tatte.map { (sak, behandling) -> sak.id to behandling.id } shouldBe listOf(sakA.id to behandlingA.id, sakB.id to behandlingB.id)
            tatte.forEach { (_, behandling) ->
                behandling.status shouldBe MeldekortbehandlingStatus.UNDER_BEHANDLING
                behandling.saksbehandler shouldBe saksbehandler.navIdent
            }
        }
    }

    @Test
    fun `beslutter kan ta flere meldekortbehandlinger`() {
        withTestApplicationContext { tac ->
            val beslutter = ObjectMother.beslutter("beslutterSomTar")
            val (sakA, _, _, behandlingA) = iverksettSøknadsbehandlingOgSendMeldekortbehandlingTilBeslutning(tac)!!
            val (sakB, _, _, behandlingB) = iverksettSøknadsbehandlingOgSendMeldekortbehandlingTilBeslutning(tac)!!

            val tatte = taMeldekortbehandlinger(
                tac = tac,
                behandlinger = listOf(sakA.id to behandlingA.id, sakB.id to behandlingB.id),
                saksbehandlerEllerBeslutter = beslutter,
            )!!

            tatte.forEach { (_, behandling) ->
                behandling.status shouldBe MeldekortbehandlingStatus.UNDER_BESLUTNING
                behandling.beslutter shouldBe beslutter.navIdent
            }
        }
    }

    @Test
    fun `tar ingen av behandlingene dersom én av dem ikke kan tas`() {
        withTestApplicationContext { tac ->
            val (ledigSak, _, _, ledigBehandling) = iverksettSøknadsbehandlingOpprettMeldekortbehandlingOgLeggTilbake(tac)!!
            val (opptattSak, _, _, opptattBehandling) = iverksettSøknadsbehandlingOgOpprettMeldekortbehandling(tac)!!

            taMeldekortbehandlinger(
                tac = tac,
                behandlinger = listOf(ledigSak.id to ledigBehandling.id, opptattSak.id to opptattBehandling.id),
                saksbehandlerEllerBeslutter = ObjectMother.saksbehandler("saksbehandlerSomTar"),
                forventet = ForventetRespons(400, contentType = "application/json; charset=UTF-8"),
                medJsonBody = { it harKode "ugyldig_status_for_ta" },
            )

            val ikkeTatt = tac.sakContext.sakRepo.hentForSakId(ledigSak.id)!!.hentMeldekortbehandling(ledigBehandling.id)!!
            ikkeTatt.status shouldBe MeldekortbehandlingStatus.KLAR_TIL_BEHANDLING
            ikkeTatt.saksbehandler shouldBe null
        }
    }

    @Test
    fun `feiler dersom samme behandling er sendt inn flere ganger`() {
        withTestApplicationContext { tac ->
            val (sak, _, _, behandling) = iverksettSøknadsbehandlingOpprettMeldekortbehandlingOgLeggTilbake(tac)!!

            taMeldekortbehandlinger(
                tac = tac,
                behandlinger = listOf(sak.id to behandling.id, sak.id to behandling.id),
                forventet = ForventetRespons(400, contentType = "application/json; charset=UTF-8"),
                medJsonBody = { it harKode "duplikate_behandlinger" },
            )

            val ikkeTatt = tac.sakContext.sakRepo.hentForSakId(sak.id)!!.hentMeldekortbehandling(behandling.id)!!
            ikkeTatt.status shouldBe MeldekortbehandlingStatus.KLAR_TIL_BEHANDLING
            ikkeTatt.saksbehandler shouldBe null
        }
    }

    @Test
    fun `feiler dersom behandlinger er tom`() {
        withTestApplicationContext { tac ->
            taMeldekortbehandlinger(
                tac = tac,
                behandlinger = emptyList(),
                forventet = ForventetRespons(400, contentType = "application/json; charset=UTF-8"),
                medJsonBody = { it harKode "må_ha_minst_en_behandling" },
            )
        }
    }
}
