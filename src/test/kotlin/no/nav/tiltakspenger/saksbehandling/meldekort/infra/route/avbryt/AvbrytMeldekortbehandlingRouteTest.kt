package no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.avbryt

import io.kotest.matchers.shouldBe
import io.ktor.server.testing.ApplicationTestBuilder
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.ktor.test.common.ForventetRespons
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContext
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContext
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.fixedClockAt
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortUnderBehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortbehandlingStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.ubehandledeBrukersMeldekort
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.avbrytMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgAvbrytMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgBeslutterTarBehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgSendMeldekortbehandlingTilBeslutning
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.mottaMeldekortRequest
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettMeldekortbehandlingForSakId
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettOgAvbrytMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.tilUtfyltFraBruker
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import org.junit.jupiter.api.Test

class AvbrytMeldekortbehandlingRouteTest {

    @Test
    fun `saksbehandler kan avbryte meldekortbehandling`() {
        val clock = TikkendeKlokke(fixedClockAt(1.januar(2025)))
        withTestApplicationContext(clock = clock) { tac ->
            val (_, _, _, avbruttMeldekortbehandling) = this.iverksettSøknadsbehandlingOgAvbrytMeldekortbehandling(
                tac = tac,
            )!!

            avbruttMeldekortbehandling.status shouldBe MeldekortbehandlingStatus.AVBRUTT
        }
    }

    @Test
    fun `kan avbryte to meldekortbehandlinger på samme kjede`() {
        val clock = TikkendeKlokke(fixedClockAt(1.januar(2025)))
        withTestApplicationContext(clock = clock) { tac ->
            val (sakMedFørsteAvbrutteMeldekortbehandling, _, _, avbruttMeldekortbehandling, _) = this.iverksettSøknadsbehandlingOgAvbrytMeldekortbehandling(
                tac = tac,
            )!!
            val sakId = sakMedFørsteAvbrutteMeldekortbehandling.id
            val kjedeId = avbruttMeldekortbehandling.meldeperioder!!.first().meldeperiode.kjedeId
            val (oppdatertSak) = this.opprettOgAvbrytMeldekortbehandling(
                tac = tac,
                sakId = sakId,
                kjedeId = kjedeId,
            )!!
            oppdatertSak.meldekortbehandlinger.also { meldekortbehandlinger ->
                meldekortbehandlinger.size shouldBe 2
                meldekortbehandlinger.forEach { it.status shouldBe MeldekortbehandlingStatus.AVBRUTT }
            }
        }
    }

    @Test
    fun `saksbehandler kan avbryte meldekortbehandling som er klar til beslutning`() {
        val saksbehandler = ObjectMother.saksbehandler()
        withTestApplicationContext { tac ->
            val (sak, _, _, meldekortbehandling) = this.iverksettSøknadsbehandlingOgSendMeldekortbehandlingTilBeslutning(
                tac = tac,
                saksbehandler = saksbehandler,
            )!!

            meldekortbehandling.status shouldBe MeldekortbehandlingStatus.KLAR_TIL_BESLUTNING

            val (_, avbruttMeldekortbehandling) = this.avbrytMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                meldekortId = meldekortbehandling.id,
                saksbehandler = saksbehandler,
            )!!

            avbruttMeldekortbehandling.status shouldBe MeldekortbehandlingStatus.AVBRUTT
        }
    }

    @Test
    fun `beslutter kan avbryte meldekortbehandling som er under beslutning`() {
        val saksbehandler = ObjectMother.saksbehandler(navIdent = "saksbehandler")
        val beslutter = ObjectMother.saksbehandlerOgBeslutter(navIdent = "beslutter")
        withTestApplicationContext { tac ->
            val (sak, _, _, meldekortbehandling) = this.iverksettSøknadsbehandlingOgBeslutterTarBehandling(
                tac = tac,
                saksbehandler = saksbehandler,
                beslutter = beslutter,
            )!!

            meldekortbehandling.status shouldBe MeldekortbehandlingStatus.UNDER_BESLUTNING

            val (_, avbruttMeldekortbehandling) = this.avbrytMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                meldekortId = meldekortbehandling.id,
                saksbehandler = beslutter,
            )!!

            avbruttMeldekortbehandling.status shouldBe MeldekortbehandlingStatus.AVBRUTT
        }
    }

    @Test
    fun `saksbehandler kan ikke avbryte meldekortbehandling som er under beslutning hos en annen beslutter`() {
        val saksbehandler = ObjectMother.saksbehandlerOgBeslutter(navIdent = "saksbehandler")
        val beslutter = ObjectMother.saksbehandlerOgBeslutter(navIdent = "beslutter")
        withTestApplicationContext { tac ->
            val (sak, _, _, meldekortbehandling) = this.iverksettSøknadsbehandlingOgBeslutterTarBehandling(
                tac = tac,
                saksbehandler = saksbehandler,
                beslutter = beslutter,
            )!!

            meldekortbehandling.status shouldBe MeldekortbehandlingStatus.UNDER_BESLUTNING

            this.avbrytMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                meldekortId = meldekortbehandling.id,
                saksbehandler = saksbehandler,
                forventet = ForventetRespons(400, contentType = "application/json; charset=UTF-8"),
            )
        }
    }

    @Test
    fun `avbryter uten å markere meldekortene som behandlet`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, brukersMeldekortId, behandling) = mottaMeldekortOgOpprettBehandling(tac)
            behandling.meldeperioder!!.brukersMeldekort.map { it.id } shouldBe listOf(brukersMeldekortId)

            val (sakEtterAvbryt, avbrutt) = this.avbrytMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                meldekortId = behandling.id,
                markerMeldekortSomBehandlet = false,
            )!!

            avbrutt.status shouldBe MeldekortbehandlingStatus.AVBRUTT
            avbrutt.meldeperioder!!.brukersMeldekort shouldBe emptyList()
            sakEtterAvbryt.brukersMeldekort.single().behandlingId shouldBe null
            sakEtterAvbryt.ubehandledeBrukersMeldekort(behandling.meldeperioder!!.single().kjedeId)
                .map { it.id } shouldBe listOf(brukersMeldekortId)
        }
    }

    @Test
    fun `markerer meldekortene som behandlet når flagget ikke er sendt med`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, brukersMeldekortId, behandling) = mottaMeldekortOgOpprettBehandling(tac)

            val (sakEtterAvbryt, avbrutt) = this.avbrytMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                meldekortId = behandling.id,
            )!!

            avbrutt.meldeperioder!!.brukersMeldekort.map { it.id } shouldBe listOf(brukersMeldekortId)
            sakEtterAvbryt.brukersMeldekort.single().behandlingId shouldBe behandling.id
            sakEtterAvbryt.ubehandledeBrukersMeldekort(behandling.meldeperioder!!.single().kjedeId) shouldBe emptyList()
        }
    }

    @Test
    fun `markerer meldekortene som behandlet når flagget er satt`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, _, behandling) = mottaMeldekortOgOpprettBehandling(tac)

            val (sakEtterAvbryt) = this.avbrytMeldekortbehandling(
                tac = tac,
                sakId = sak.id,
                meldekortId = behandling.id,
                markerMeldekortSomBehandlet = true,
            )!!

            sakEtterAvbryt.brukersMeldekort.single().behandlingId shouldBe behandling.id
        }
    }

    private suspend fun ApplicationTestBuilder.mottaMeldekortOgOpprettBehandling(
        tac: TestApplicationContext,
    ): Triple<Sak, MeldekortId, MeldekortUnderBehandling> {
        val (sak) = this.iverksettSøknadsbehandling(
            tac = tac,
            innvilgelsesperioder = innvilgelsesperioder(1 til 31.januar(2025)),
        )
        val kjede = sak.meldeperiodeKjeder.first()
        val meldeperiode = kjede.hentSisteMeldeperiode()
        mottaMeldekortRequest(
            tac = tac,
            meldeperiodeId = meldeperiode.id,
            sakId = sak.id,
            dager = meldeperiode.tilUtfyltFraBruker(),
        )
        val brukersMeldekortId = tac.sakContext.sakRepo.hentForSakId(sak.id)!!.brukersMeldekort.single().id
        val (sakMedBehandling, behandling) = opprettMeldekortbehandlingForSakId(
            tac = tac,
            sakId = sak.id,
            kjedeId = kjede.kjedeId,
        )!!
        return Triple(sakMedBehandling, brukersMeldekortId, behandling)
    }
}
