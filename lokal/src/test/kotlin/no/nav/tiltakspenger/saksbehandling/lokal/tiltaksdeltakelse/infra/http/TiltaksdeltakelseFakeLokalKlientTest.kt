package no.nav.tiltakspenger.saksbehandling.lokal.tiltaksdeltakelse.infra.http

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.random
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.TiltaksdeltakelserDetErSøktTiltakspengerFor
import no.nav.tiltakspenger.saksbehandling.lokal.tiltaksdeltakelse.LokalTiltaksdeltakelse
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakelseIntern
import org.junit.jupiter.api.Test

class TiltaksdeltakelseFakeLokalKlientTest {

    @Test
    fun `standardtiltakets id er stabil og konsistent før søknad er lagret`() = runBlocking {
        val fnr = Fnr.random()
        val klient = klient()
        val standard = klient.standardTiltaksdeltakelse(fnr)
        val correlationId = CorrelationId.generate()

        klient.hentTiltaksdeltakelserMedArrangørnavn(
            fnr = fnr,
            harAdressebeskyttelse = false,
            correlationId = correlationId,
        ).getOrNull()?.single()?.eksternDeltakelseId shouldBe standard.eksternDeltakelseId

        klient.hentTiltaksdeltakelser(
            fnr = fnr,
            tiltaksdeltakelserDetErSøktTiltakspengerFor = TiltaksdeltakelserDetErSøktTiltakspengerFor(emptyList()),
            correlationId = correlationId,
        ).getOrNull()?.deltakelser?.single()?.id shouldBe standard.tilLibsDeltakelse().id

        klient.hentTiltaksdeltakelse(
            fnr = fnr,
            eksternDeltakerId = standard.eksternDeltakelseId,
            correlationId = correlationId,
        ).getOrNull()?.id shouldBe standard.tilLibsDeltakelse().id
    }

    @Test
    fun `ulike fnr gir ulike standard-id-er`() {
        val klient = klient()
        val førsteId = klient.standardTiltaksdeltakelse(Fnr.random()).eksternDeltakelseId
        val andreId = klient.standardTiltaksdeltakelse(Fnr.random()).eksternDeltakelseId

        (førsteId == andreId) shouldBe false
    }

    @Test
    fun `søknader med standardtiltakets id gir ingen duplikater`() {
        val fnr = Fnr.random()
        val standardId = klient().standardTiltaksdeltakelse(fnr).eksternDeltakelseId
        val klient = klient(
            søknader = {
                listOf(
                    ObjectMother.tiltaksdeltakelse(eksternTiltaksdeltakelseId = standardId),
                    ObjectMother.tiltaksdeltakelse(eksternTiltaksdeltakelseId = standardId),
                )
            },
        )

        klient.hentLokaleTiltaksdeltakelser(fnr)
            .count { it.eksternDeltakelseId == standardId } shouldBe 1
    }

    @Test
    fun `satte deltakelser overstyrer standardtiltaket og legges til`() {
        val fnr = Fnr.random()
        val standardId = klient().standardTiltaksdeltakelse(fnr).eksternDeltakelseId
        val overstyrtStandard = LokalTiltaksdeltakelse.GirRett(
            deltakelse = ObjectMother.tiltaksdeltakelse(
                eksternTiltaksdeltakelseId = standardId,
                typeNavn = "Overstyrt standard",
            ),
            tittel = "Overstyrt standardtittel",
            gjennomføringsnavn = "Overstyrt gjennomføring",
        )
        val ekstra = LokalTiltaksdeltakelse.GirRett(
            deltakelse = ObjectMother.tiltaksdeltakelse(),
            tittel = "Ekstra",
            gjennomføringsnavn = "Ekstra gjennomføring",
        )
        val fratarRett = LokalTiltaksdeltakelse.FratarRett(
            deltakelse = ObjectMother.tiltaksdeltakelseSomFratarRett(),
            tittel = "Fratar rett",
            gjennomføringsnavn = "Fratar rett gjennomføring",
        )
        val klient = klient(
            satte = { listOf(overstyrtStandard, ekstra, fratarRett) },
            søknader = {
                listOf(ObjectMother.tiltaksdeltakelse(eksternTiltaksdeltakelseId = standardId))
            },
        )

        val deltakelser = klient.hentLokaleTiltaksdeltakelser(fnr)

        deltakelser.map { it.eksternDeltakelseId } shouldBe listOf(
            standardId,
            ekstra.eksternDeltakelseId,
            fratarRett.eksternDeltakelseId,
        )
        deltakelser.first().tilTiltaksdeltakelseMedArrangørnavn().visningsnavn shouldBe "Overstyrt standardtittel"
        deltakelser.last() shouldBe fratarRett
    }

    private fun klient(
        satte: (Fnr) -> List<LokalTiltaksdeltakelse> = { emptyList() },
        søknader: (Fnr) -> List<TiltaksdeltakelseIntern> = { emptyList() },
    ) = TiltaksdeltakelseFakeLokalKlient(
        hentSatteTiltaksdeltakelser = satte,
        hentTiltaksdeltakelserFraSøknader = søknader,
    )
}
