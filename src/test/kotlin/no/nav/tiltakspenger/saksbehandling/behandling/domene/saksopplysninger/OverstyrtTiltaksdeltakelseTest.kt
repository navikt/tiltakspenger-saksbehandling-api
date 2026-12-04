package no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger

import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.saksbehandling.felles.Begrunnelse
import no.nav.tiltakspenger.saksbehandling.felles.createOrThrow
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId
import org.junit.jupiter.api.Test

class OverstyrtTiltaksdeltakelseTest {

    @Test
    fun `kan opprettes med bare periode`() {
        val internDeltakelseId = TiltaksdeltakerId.random()
        val periode = 1.januar(2026) til 31.januar(2026)
        val begrunnelse = Begrunnelse.createOrThrow("Korrigert sluttdato etter tilbakemelding fra tiltaksarrangør")

        val overstyring = OverstyrtTiltaksdeltakelse(
            internDeltakelseId = internDeltakelseId,
            periode = periode,
            bekreftetDeltatt = false,
            begrunnelse = begrunnelse,
        )

        overstyring.internDeltakelseId shouldBe internDeltakelseId
        overstyring.periode shouldBe periode
        overstyring.bekreftetDeltatt shouldBe false
        overstyring.begrunnelse shouldBe begrunnelse
    }

    @Test
    fun `kan opprettes med bare bekreftet deltakelse`() {
        val internDeltakelseId = TiltaksdeltakerId.random()
        val begrunnelse = Begrunnelse.createOrThrow("Bruker har bekreftet oppmøte på tiltaket")

        val overstyring = OverstyrtTiltaksdeltakelse(
            internDeltakelseId = internDeltakelseId,
            periode = null,
            bekreftetDeltatt = true,
            begrunnelse = begrunnelse,
        )

        overstyring.internDeltakelseId shouldBe internDeltakelseId
        overstyring.periode shouldBe null
        overstyring.bekreftetDeltatt shouldBe true
        overstyring.begrunnelse shouldBe begrunnelse
    }

    @Test
    fun `kan opprettes med både periode og bekreftet deltakelse`() {
        val internDeltakelseId = TiltaksdeltakerId.random()
        val periode = 5.januar(2026) til 20.januar(2026)
        val begrunnelse = Begrunnelse.createOrThrow("Bekreftet oppmøte og oppdatert periode")

        val overstyring = OverstyrtTiltaksdeltakelse(
            internDeltakelseId = internDeltakelseId,
            periode = periode,
            bekreftetDeltatt = true,
            begrunnelse = begrunnelse,
        )

        overstyring.internDeltakelseId shouldBe internDeltakelseId
        overstyring.periode shouldBe periode
        overstyring.bekreftetDeltatt shouldBe true
        overstyring.begrunnelse shouldBe begrunnelse
    }

    @Test
    fun `endagsperiode er gyldig`() {
        val internDeltakelseId = TiltaksdeltakerId.random()
        val endagsperiode = 10.januar(2026) til 10.januar(2026)
        val begrunnelse = Begrunnelse.createOrThrow("Deltakelsen varte én dag")

        val overstyring = OverstyrtTiltaksdeltakelse(
            internDeltakelseId = internDeltakelseId,
            periode = endagsperiode,
            bekreftetDeltatt = false,
            begrunnelse = begrunnelse,
        )

        overstyring.periode shouldBe endagsperiode
    }

    @Test
    fun `avviser overstyring uten periode og uten bekreftet deltakelse`() {
        val internDeltakelseId = TiltaksdeltakerId.random()

        shouldThrowWithMessage<IllegalArgumentException>(
            "Overstyring av tiltaksdeltakelse $internDeltakelseId må enten overstyre periode eller bekrefte deltakelse",
        ) {
            OverstyrtTiltaksdeltakelse(
                internDeltakelseId = internDeltakelseId,
                periode = null,
                bekreftetDeltatt = false,
                begrunnelse = Begrunnelse.createOrThrow("Ingen faktisk overstyring"),
            )
        }
    }

    @Test
    fun `toString lekker ikke innholdet i begrunnelse`() {
        val sensitivTekst = "Sensitiv opplysning om brukeren"
        val overstyring = OverstyrtTiltaksdeltakelse(
            internDeltakelseId = TiltaksdeltakerId.random(),
            periode = 1.januar(2026) til 15.januar(2026),
            bekreftetDeltatt = true,
            begrunnelse = Begrunnelse.createOrThrow(sensitivTekst),
        )

        overstyring.toString() shouldNotContain sensitivTekst
        overstyring.toString() shouldContain "begrunnelse=*****"
    }
}
