package no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.libs.dato.april
import no.nav.tiltakspenger.libs.dato.mai
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId
import org.junit.jupiter.api.Test

class ForlengetTiltaksdeltakelseDTOTest {
    private val tiltaksdeltakerId = TiltaksdeltakerId.random().toString()

    @Test
    fun `forlengelsen varer til og med den seneste til og med-datoen`() {
        listOf(
            ForlengetTiltaksdeltakelseDTO(tiltaksdeltakerId, 31.mai(2025)),
            ForlengetTiltaksdeltakelseDTO(TiltaksdeltakerId.random().toString(), 30.april(2025)),
        ).tilForlengedeTiltaksdeltakelser().tilOgMed shouldBe 31.mai(2025)
    }

    @Test
    fun `må forlenge minst én tiltaksdeltakelse, og hver tiltaksdeltakelse bare én gang`() {
        shouldThrow<IllegalArgumentException> { emptyList<ForlengetTiltaksdeltakelseDTO>().tilForlengedeTiltaksdeltakelser() }
        shouldThrow<IllegalArgumentException> {
            listOf(
                ForlengetTiltaksdeltakelseDTO(tiltaksdeltakerId, 30.april(2025)),
                ForlengetTiltaksdeltakelseDTO(tiltaksdeltakerId, 31.mai(2025)),
            ).tilForlengedeTiltaksdeltakelser()
        }
    }
}
