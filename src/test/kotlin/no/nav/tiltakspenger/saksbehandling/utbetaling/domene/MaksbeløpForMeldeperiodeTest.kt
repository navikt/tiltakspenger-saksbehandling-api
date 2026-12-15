package no.nav.tiltakspenger.saksbehandling.utbetaling.domene

import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.libs.dato.desember
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeKjedeId
import no.nav.tiltakspenger.libs.periode.Periode
import org.junit.jupiter.api.Test
import java.time.LocalDate

class MaksbeløpForMeldeperiodeTest {

    private fun kjedeId(fraOgMed: LocalDate) = MeldeperiodeKjedeId.fraPeriode(Periode(fraOgMed, fraOgMed.plusDays(13)))

    @Test
    fun `maksbeløpet er full sats og barnetillegg for 20 barn alle 14 dagene`() {
        // 14 * (312 + 20 * 56)
        kjedeId(5.januar(2026)).maksbeløp() shouldBe 20048
    }

    @Test
    fun `maksbeløpet bruker satsen for hver dag når meldeperioden krysser et årsskifte`() {
        // 3 * (298 + 20 * 55) + 11 * (312 + 20 * 56)
        kjedeId(29.desember(2025)).maksbeløp() shouldBe 19946
    }

    @Test
    fun `dager før første sats teller som 0 i maksbeløpet`() {
        // 8 * (268 + 20 * 52)
        kjedeId(26.desember(2022)).maksbeløp() shouldBe 10464
    }
}
