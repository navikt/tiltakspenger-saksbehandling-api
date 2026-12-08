package no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.akkumulator

import arrow.core.left
import io.kotest.matchers.shouldBe
import io.ktor.server.testing.ApplicationTestBuilder
import io.mockk.every
import io.mockk.mockk
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.ktor.test.common.ForventetBody
import no.nav.tiltakspenger.libs.ktor.test.common.ForventetRespons
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContext
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.infra.route.SakDTOJson
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.KanIkkeSetteMeldekortAkkumulator
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortbehandlingStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.SettMeldekortAkkumulatorKommando
import no.nav.tiltakspenger.saksbehandling.meldekort.service.SettMeldekortAkkumulatorService
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgOpprettMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgSendMeldekortbehandlingTilBeslutning
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOpprettMeldekortbehandlingOgLeggTilbake
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.leggTilbakeMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettMeldekortbehandlingForSakId
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.settMeldekortAkkumulator
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import org.junit.jupiter.api.Test

class SettMeldekortAkkumulatorRouteTest {

    private val saksbehandler = ObjectMother.saksbehandler()

    @Test
    fun `saksbehandler kan slå akkumulatorstatusen på og av for en manuelt opprettet behandling`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, _, _, behandling) = iverksettSøknadsbehandlingOgOpprettMeldekortbehandling(tac, saksbehandler = saksbehandler)!!
            behandling.erAkkumulator shouldBe false

            val (_, påslått, påslåttJson) = settMeldekortAkkumulator(tac, sak.id, behandling.id, erAkkumulator = true, saksbehandler = saksbehandler)!!
            påslått.erAkkumulator shouldBe true
            påslått.status shouldBe MeldekortbehandlingStatus.UNDER_BEHANDLING
            påslåttJson.erAkkumulator(behandling.id) shouldBe true

            val (_, uendret, uendretJson) = settMeldekortAkkumulator(tac, sak.id, behandling.id, erAkkumulator = true, saksbehandler = saksbehandler)!!
            uendret shouldBe påslått
            uendretJson.erAkkumulator(behandling.id) shouldBe true

            val (_, avslått, avslåttJson) = settMeldekortAkkumulator(tac, sak.id, behandling.id, erAkkumulator = false, saksbehandler = saksbehandler)!!
            avslått.erAkkumulator shouldBe false
            avslåttJson.erAkkumulator(behandling.id) shouldBe false
        }
    }

    @Test
    fun `gir 404 når meldekortbehandlingen ikke finnes på saken`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak) = iverksettSøknadsbehandlingOgOpprettMeldekortbehandling(tac, saksbehandler = saksbehandler)!!

            settMeldekortAkkumulator(
                tac = tac,
                sakId = sak.id,
                meldekortId = MeldekortId.random(),
                erAkkumulator = true,
                saksbehandler = saksbehandler,
                forventet = feilsvar(404, "Fant ikke meldekortbehandlingen på saken.", "fant_ikke_meldekortbehandling"),
            ) shouldBe null
        }
    }

    @Test
    fun `gir 400 når behandlingen ikke er under behandling`() {
        withTestApplicationContextAndPostgres { tac ->
            val (lagtTilbakeSak, _, _, lagtTilbake) = iverksettSøknadsbehandlingOpprettMeldekortbehandlingOgLeggTilbake(tac, saksbehandler = saksbehandler)!!
            lagtTilbake.status shouldBe MeldekortbehandlingStatus.KLAR_TIL_BEHANDLING
            settMeldekortAkkumulator(
                tac = tac,
                sakId = lagtTilbakeSak.id,
                meldekortId = lagtTilbake.id,
                erAkkumulator = true,
                saksbehandler = saksbehandler,
                forventet = ugyldigStatus(MeldekortbehandlingStatus.KLAR_TIL_BEHANDLING),
            ) shouldBe null

            val (tilBeslutningSak, _, _, tilBeslutning) = iverksettSøknadsbehandlingOgSendMeldekortbehandlingTilBeslutning(tac, saksbehandler = saksbehandler)!!
            settMeldekortAkkumulator(
                tac = tac,
                sakId = tilBeslutningSak.id,
                meldekortId = tilBeslutning.id,
                erAkkumulator = true,
                saksbehandler = saksbehandler,
                forventet = ugyldigStatus(MeldekortbehandlingStatus.KLAR_TIL_BESLUTNING),
            ) shouldBe null

            tac.meldekortContext.meldekortbehandlingRepo.hent(lagtTilbake.id)!!.erAkkumulator shouldBe false
            tac.meldekortContext.meldekortbehandlingRepo.hent(tilBeslutning.id)!!.erAkkumulator shouldBe false
        }
    }

    @Test
    fun `gir 403 når en annen saksbehandler enn den tildelte prøver å endre statusen`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, _, _, behandling) = iverksettSøknadsbehandlingOgOpprettMeldekortbehandling(tac, saksbehandler = saksbehandler)!!

            settMeldekortAkkumulator(
                tac = tac,
                sakId = sak.id,
                meldekortId = behandling.id,
                erAkkumulator = true,
                saksbehandler = ObjectMother.saksbehandler(navIdent = "Z99999"),
                forventet = feilsvar(
                    403,
                    "Du må være saksbehandleren som er tildelt meldekortbehandlingen for å endre akkumulatorstatusen.",
                    "maa_vaere_saksbehandler_for_meldekortet",
                ),
            ) shouldBe null

            tac.meldekortContext.meldekortbehandlingRepo.hent(behandling.id)!!.erAkkumulator shouldBe false
        }
    }

    @Test
    fun `gir 403 når en beslutter uten saksbehandlerrolle prøver å endre statusen`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, _, _, behandling) = iverksettSøknadsbehandlingOgOpprettMeldekortbehandling(tac, saksbehandler = saksbehandler)!!

            settMeldekortAkkumulator(
                tac = tac,
                sakId = sak.id,
                meldekortId = behandling.id,
                erAkkumulator = true,
                saksbehandler = ObjectMother.beslutter(),
                forventet = ForventetRespons(status = 403, contentType = "application/json; charset=UTF-8"),
            ) shouldBe null

            tac.meldekortContext.meldekortbehandlingRepo.hent(behandling.id)!!.erAkkumulator shouldBe false
        }
    }

    @Test
    fun `gir 409 når saken allerede har en annen åpen akkumulator`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, første, andre) = toÅpneBehandlinger(tac)
            settMeldekortAkkumulator(tac, sak.id, første, erAkkumulator = true, saksbehandler = saksbehandler)!!

            settMeldekortAkkumulator(
                tac = tac,
                sakId = sak.id,
                meldekortId = andre,
                erAkkumulator = true,
                saksbehandler = saksbehandler,
                forventet = feilsvar(
                    409,
                    "Saken har allerede en akkumulator ($første) som er klar til behandling eller under behandling.",
                    "saken_har_annen_akkumulator",
                ),
            ) shouldBe null

            tac.meldekortContext.meldekortbehandlingRepo.hent(andre)!!.erAkkumulator shouldBe false
        }
    }

    @Test
    fun `påslåing avvises når en annen akkumulator ble slått på etter at saken ble hentet`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, første, andre) = toÅpneBehandlinger(tac)
            settMeldekortAkkumulator(tac, sak.id, første, erAkkumulator = true, saksbehandler = saksbehandler)!!

            service(tac, utdatertSak = sak).settMeldekortAkkumulator(kommando(sak, andre)) shouldBe
                KanIkkeSetteMeldekortAkkumulator.BehandlingenErEndretSamtidig.left()

            tac.meldekortContext.meldekortbehandlingRepo.hent(andre)!!.erAkkumulator shouldBe false
        }
    }

    @Test
    fun `endringen avvises når behandlingen ble lagt tilbake etter at saken ble hentet`() {
        withTestApplicationContextAndPostgres { tac ->
            val (sak, _, _, behandling) = iverksettSøknadsbehandlingOgOpprettMeldekortbehandling(tac, saksbehandler = saksbehandler)!!
            leggTilbakeMeldekortbehandling(tac, sak.id, behandling.id, saksbehandlerEllerBeslutter = saksbehandler)!!

            service(tac, utdatertSak = sak).settMeldekortAkkumulator(kommando(sak, behandling.id)) shouldBe
                KanIkkeSetteMeldekortAkkumulator.BehandlingenErEndretSamtidig.left()

            val lagret = tac.meldekortContext.meldekortbehandlingRepo.hent(behandling.id)!!
            lagret.erAkkumulator shouldBe false
            lagret.status shouldBe MeldekortbehandlingStatus.KLAR_TIL_BEHANDLING
        }
    }

    /** Oppretter to behandlinger under behandling hos [saksbehandler] på hver sin kjede i samme sak. */
    private suspend fun ApplicationTestBuilder.toÅpneBehandlinger(
        tac: TestApplicationContext,
    ): Triple<Sak, MeldekortId, MeldekortId> {
        val (sak) = iverksettSøknadsbehandling(
            tac = tac,
            saksbehandler = saksbehandler,
            innvilgelsesperioder = innvilgelsesperioder(1 til 31.januar(2025)),
        )
        val (førsteKjede, andreKjede) = sak.meldeperiodeKjeder.map { it.kjedeId }
        val (_, første) = opprettMeldekortbehandlingForSakId(tac, sak.id, førsteKjede, saksbehandler = saksbehandler)!!
        val (sakMedBegge, andre) = opprettMeldekortbehandlingForSakId(tac, sak.id, andreKjede, saksbehandler = saksbehandler)!!
        return Triple(sakMedBegge, første.id, andre.id)
    }

    private fun service(tac: TestApplicationContext, utdatertSak: Sak): SettMeldekortAkkumulatorService {
        val sakService = mockk<SakService>()
        every { sakService.hentForSakId(utdatertSak.id) } returns utdatertSak
        return SettMeldekortAkkumulatorService(
            meldekortbehandlingRepo = tac.meldekortContext.meldekortbehandlingRepo,
            sakService = sakService,
            sessionFactory = tac.sessionFactory,
            clock = tac.clock,
        )
    }

    private fun kommando(sak: Sak, meldekortId: MeldekortId) = SettMeldekortAkkumulatorKommando(
        sakId = sak.id,
        meldekortId = meldekortId,
        saksbehandler = saksbehandler,
        erAkkumulator = true,
        correlationId = CorrelationId.generate(),
    )

    private fun SakDTOJson.erAkkumulator(meldekortId: MeldekortId): Boolean =
        get("meldekortbehandlinger").get(meldekortId.toString()).get("erAkkumulator").booleanValue()

    private fun ugyldigStatus(status: MeldekortbehandlingStatus) = feilsvar(
        400,
        "Kan ikke endre akkumulatorstatus på meldekortbehandling med status $status.",
        "ugyldig_status_for_endring_av_akkumulator",
    )

    private fun feilsvar(status: Int, melding: String, kode: String) = ForventetRespons(
        status = status,
        contentType = "application/json; charset=UTF-8",
        body = ForventetBody.Json("""{"melding":"$melding","kode":"$kode"}"""),
    )
}
