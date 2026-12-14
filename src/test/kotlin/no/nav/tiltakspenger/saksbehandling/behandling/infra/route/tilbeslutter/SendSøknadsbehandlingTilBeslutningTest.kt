package no.nav.tiltakspenger.saksbehandling.behandling.infra.route.tilbeslutter

import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.test.runTest
import no.nav.tiltakspenger.libs.common.NonBlankString.Companion.toNonBlankString
import no.nav.tiltakspenger.libs.json.objectMapper
import no.nav.tiltakspenger.libs.ktor.test.common.ForventetRespons
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandlingsstatus
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Søknadsbehandling
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Søknadsbehandlingsresultat
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContext
import no.nav.tiltakspenger.saksbehandling.felles.Attestering
import no.nav.tiltakspenger.saksbehandling.infra.route.Standardfeil
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.saksbehandler
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.oppdaterSøknadsbehandlingIkkeValgt
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadsbehandlingUnderBehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.sendSøknadsbehandlingTilBeslutningForBehandlingId
import no.nav.tiltakspenger.saksbehandling.søknad.domene.InnvilgbarSøknad
import org.json.JSONObject
import org.junit.jupiter.api.Test

class SendSøknadsbehandlingTilBeslutningTest {
    @Test
    fun `send til beslutter med melding til beslutter`() = runTest {
        withTestApplicationContext { tac ->
            val saksbehandler = saksbehandler()
            val (sak, _, behandling) = opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(
                tac,
                saksbehandler = saksbehandler,
            )

            val json = JSONObject(
                sendSøknadsbehandlingTilBeslutningForBehandlingId(
                    tac,
                    sak.id,
                    behandling.id,
                    saksbehandler,
                    meldingTilBeslutter = "Usikker på barnetillegget",
                )!!,
            )

            tac.behandlingContext.rammebehandlingRepo.hent(behandling.id).attesteringer.single()
                .shouldBeInstanceOf<Attestering.SendtTilBeslutning>().let {
                    it.utførtAv shouldBe saksbehandler.navIdent
                    it.meldingTilBeslutter shouldBe "Usikker på barnetillegget".toNonBlankString()
                }
            json.getJSONArray("attesteringer").also { it.length() shouldBe 1 }.getJSONObject(0).let {
                it.getString("status") shouldBe "SENDT_TIL_BESLUTNING"
                it.getString("utførtAv") shouldBe saksbehandler.navIdent
                it.getJSONObject("tekst").getString("verdi") shouldBe "Usikker på barnetillegget"
            }
        }
    }

    @Test
    fun `send til beslutter uten melding gir sending uten melding`() = runTest {
        withTestApplicationContext { tac ->
            val saksbehandler = saksbehandler()
            val (sak, _, behandling) = opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(
                tac,
                saksbehandler = saksbehandler,
            )

            sendSøknadsbehandlingTilBeslutningForBehandlingId(tac, sak.id, behandling.id, saksbehandler)

            tac.behandlingContext.rammebehandlingRepo.hent(behandling.id).attesteringer.single()
                .shouldBeInstanceOf<Attestering.SendtTilBeslutning>().meldingTilBeslutter shouldBe null
        }
    }

    @Test
    fun `send til beslutter endrer status på behandlingen`() = runTest {
        withTestApplicationContext { tac ->
            val saksbehandler = saksbehandler()
            val (sak, søknad, behandling) = opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(
                tac,
                saksbehandler = saksbehandler,
            )
            val behandlingId = behandling.id

            tac.behandlingContext.rammebehandlingRepo.hent(behandlingId).also {
                it.status shouldBe Rammebehandlingsstatus.UNDER_BEHANDLING
                it.saksbehandler shouldBe saksbehandler.navIdent
                it.beslutter shouldBe null
            }

            sendSøknadsbehandlingTilBeslutningForBehandlingId(
                tac,
                sak.id,
                behandlingId,
                saksbehandler,
            )

            tac.behandlingContext.rammebehandlingRepo.hent(behandlingId).also {
                it.shouldBeInstanceOf<Søknadsbehandling>()
                it.status shouldBe Rammebehandlingsstatus.KLAR_TIL_BESLUTNING
                it.saksbehandler shouldBe saksbehandler.navIdent
                it.beslutter shouldBe null
                it.valgteTiltaksdeltakelser?.perioderMedVerdi?.size shouldBe 1
                søknad.shouldBeInstanceOf<InnvilgbarSøknad>()
                it.valgteTiltaksdeltakelser?.perioderMedVerdi?.firstOrNull()?.verdi?.single()?.internDeltakelseId shouldBe søknad.tiltak.tiltaksdeltakerId
                it.valgteTiltaksdeltakelser?.totalPeriode shouldBe søknad.tiltaksdeltakelseperiodeDetErSøktOm()
            }
        }
    }

    @Test
    fun `send til beslutter - feiler hvis behandlingen eies av en annen saksbehandler`() = runTest {
        withTestApplicationContext { tac ->
            val saksbehandler = saksbehandler()
            val (sak, _, behandling) = this.opprettSøknadsbehandlingUnderBehandling(
                tac,
                saksbehandler = saksbehandler,
            )
            val behandlingId = behandling.id
            tac.behandlingContext.rammebehandlingRepo.hent(behandlingId).also {
                it.status shouldBe Rammebehandlingsstatus.UNDER_BEHANDLING
                it.saksbehandler shouldBe saksbehandler.navIdent
                it.beslutter shouldBe null
            }

            sendSøknadsbehandlingTilBeslutningForBehandlingId(
                tac,
                sak.id,
                behandlingId,
                saksbehandler(navIdent = "Z999999"),
                forventet = ForventetRespons.json(
                    400,
                    objectMapper.writeValueAsString(
                        Standardfeil.behandlingenEiesAvAnnenSaksbehandler(saksbehandler.navIdent),
                    ),
                    "application/json; charset=UTF-8",
                ),
            ) shouldBe null
        }
    }

    @Test
    fun `kan ikke sende til beslutter hvis resultat er oppdatert til ikke valgt`() {
        withTestApplicationContext { tac ->
            val saksbehandler = saksbehandler()
            val (sak, _, behandling) = opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(
                tac,
                saksbehandler = saksbehandler,
            )

            val behandlingId = behandling.id

            oppdaterSøknadsbehandlingIkkeValgt(
                tac = tac,
                sakId = sak.id,
                behandlingId = behandlingId,
                fritekstTilVedtaksbrev = "ny brevtekst",
                begrunnelseVilkårsvurdering = "ny begrunnelse",
            )

            tac.behandlingContext.rammebehandlingRepo.hent(behandlingId).also {
                it.resultat shouldBe Søknadsbehandlingsresultat.IkkeValgt
            }

            sendSøknadsbehandlingTilBeslutningForBehandlingId(
                tac,
                sak.id,
                behandlingId,
                saksbehandler,
                forventet = ForventetRespons.json(
                    status = 400,
                    json = """{"melding":"Behandlingen må ha et ferdig utfylt resultat med vedtaksperiode for å kunne sendes til beslutning","kode":"behandlingen_er_ikke_ferdigutfylt"}""",
                    contentType = "application/json; charset=UTF-8",
                ),
            ) shouldBe null

            tac.behandlingContext.rammebehandlingRepo.hent(behandlingId).also {
                it.status shouldBe Rammebehandlingsstatus.UNDER_BEHANDLING
            }
        }
    }
}
