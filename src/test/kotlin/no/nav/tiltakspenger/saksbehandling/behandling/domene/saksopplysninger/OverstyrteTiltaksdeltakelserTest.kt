package no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger

import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.libs.dato.februar
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.saksbehandling.felles.Begrunnelse
import no.nav.tiltakspenger.saksbehandling.felles.createOrThrow
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId
import org.junit.jupiter.api.Test

class OverstyrteTiltaksdeltakelserTest {

    @Test
    fun `empty gir tom samling`() {
        val overstyringer = OverstyrteTiltaksdeltakelser.empty()

        overstyringer.size shouldBe 0
        overstyringer.isEmpty() shouldBe true
        overstyringer.value shouldBe emptyList()
    }

    @Test
    fun `konstruktøren for én overstyring gir samling med ett element`() {
        val overstyring = overstyring()

        val overstyringer = OverstyrteTiltaksdeltakelser(overstyring)

        overstyringer.size shouldBe 1
        overstyringer.single() shouldBe overstyring
    }

    @Test
    fun `flere overstyringer med ulike internDeltakelseId er gyldige og bevarer rekkefølgen`() {
        val første = overstyring(
            periode = 1.januar(2026) til 15.januar(2026),
            bekreftetDeltatt = false,
            begrunnelse = "Første overstyring",
        )
        val andre = overstyring(
            periode = null,
            bekreftetDeltatt = true,
            begrunnelse = "Andre overstyring",
        )
        val tredje = overstyring(
            periode = 1.februar(2026) til 28.februar(2026),
            bekreftetDeltatt = true,
            begrunnelse = "Tredje overstyring",
        )

        val overstyringer = OverstyrteTiltaksdeltakelser(listOf(første, andre, tredje))

        overstyringer.toList() shouldBe listOf(første, andre, tredje)
    }

    @Test
    fun `avviser to identiske overstyringer med samme internDeltakelseId`() {
        val duplikatId = TiltaksdeltakerId.random()
        val overstyring = overstyring(internDeltakelseId = duplikatId)

        shouldThrowWithMessage<IllegalArgumentException>(
            "internDeltakelseId kan ikke ha duplikater, men hadde: ${listOf(duplikatId, duplikatId)}",
        ) {
            OverstyrteTiltaksdeltakelser(listOf(overstyring, overstyring))
        }
    }

    @Test
    fun `avviser to ulike overstyringer med samme internDeltakelseId`() {
        val duplikatId = TiltaksdeltakerId.random()
        val første = overstyring(
            internDeltakelseId = duplikatId,
            periode = 1.januar(2026) til 15.januar(2026),
            bekreftetDeltatt = false,
            begrunnelse = "Overstyrer periode",
        )
        val andre = overstyring(
            internDeltakelseId = duplikatId,
            periode = null,
            bekreftetDeltatt = true,
            begrunnelse = "Bekrefter deltakelse",
        )

        shouldThrowWithMessage<IllegalArgumentException>(
            "internDeltakelseId kan ikke ha duplikater, men hadde: ${listOf(duplikatId, duplikatId)}",
        ) {
            OverstyrteTiltaksdeltakelser(listOf(første, andre))
        }
    }

    @Test
    fun `hent returnerer riktig overstyring for kjent internDeltakelseId`() {
        val første = overstyring(begrunnelse = "Første")
        val andre = overstyring(begrunnelse = "Andre")
        val overstyringer = OverstyrteTiltaksdeltakelser(listOf(første, andre))

        overstyringer.hent(første.internDeltakelseId) shouldBe første
        overstyringer.hent(andre.internDeltakelseId) shouldBe andre
    }

    @Test
    fun `hent returnerer null for ukjent internDeltakelseId og i tom samling`() {
        val overstyring = overstyring()
        val overstyringer = OverstyrteTiltaksdeltakelser(overstyring)
        val ukjentId = TiltaksdeltakerId.random()

        overstyringer.hent(ukjentId) shouldBe null
        OverstyrteTiltaksdeltakelser.empty().hent(ukjentId) shouldBe null
    }

    @Test
    fun `delegerer listeoperasjoner til underliggende liste`() {
        val første = overstyring(begrunnelse = "Første")
        val andre = overstyring(begrunnelse = "Andre")
        val overstyringer = OverstyrteTiltaksdeltakelser(listOf(første, andre))

        overstyringer.size shouldBe 2
        overstyringer.isEmpty() shouldBe false
        overstyringer.first() shouldBe første
        overstyringer.map { it.internDeltakelseId } shouldBe listOf(første.internDeltakelseId, andre.internDeltakelseId)
    }

    private fun overstyring(
        internDeltakelseId: TiltaksdeltakerId = TiltaksdeltakerId.random(),
        periode: Periode? = 1.januar(2026) til 31.januar(2026),
        bekreftetDeltatt: Boolean = false,
        begrunnelse: String = "Standard begrunnelse",
    ): OverstyrtTiltaksdeltakelse = OverstyrtTiltaksdeltakelse(
        internDeltakelseId = internDeltakelseId,
        periode = periode,
        bekreftetDeltatt = bekreftetDeltatt,
        begrunnelse = Begrunnelse.createOrThrow(begrunnelse),
    )
}
