package no.nav.tiltakspenger.saksbehandling.utbetaling.domene

import arrow.core.toNonEmptyListOrNull
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.libs.dato.desember
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periodisering.PeriodeMedVerdi
import no.nav.tiltakspenger.libs.periodisering.SammenhengendePeriodisering
import no.nav.tiltakspenger.saksbehandling.barnetillegg.AntallBarn
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import org.junit.jupiter.api.Test

class MaksbeløpForMeldeperiodeTest {

    @Test
    fun `maksbeløpet er full sats og barnetillegg for 20 barn alle 14 dagene`() {
        val beregning = ObjectMother.lagBeregning(startDato = 5.januar(2026))

        // 14 * (312 + 20 * 56)
        beregning.single().maksbeløp() shouldBe 20048
    }

    @Test
    fun `maksbeløpet bruker satsen for hver dag når meldeperioden krysser et årsskifte`() {
        val beregning = ObjectMother.lagBeregning(startDato = 29.desember(2025))

        // 3 * (298 + 20 * 55) + 11 * (312 + 20 * 56)
        beregning.single().maksbeløp() shouldBe 19946
    }

    @Test
    fun `dager før første sats teller som 0 i maksbeløpet`() {
        val startDato = 26.desember(2022)
        val beregning = ObjectMother.lagBeregning(
            startDato = startDato,
            beregningDager = (0L..13L)
                .map { MeldeperiodeBeregningDag.IkkeRettTilTiltakspenger(startDato.plusDays(it)) }
                .toNonEmptyListOrNull()!!,
        )

        // 8 * (268 + 20 * 52)
        beregning.single().maksbeløp() shouldBe 10464
    }

    @Test
    fun `finner meldeperioder over maksbeløpet`() {
        fun utbetaling(antallBarn: Int) = ObjectMother.utbetaling(
            beregning = ObjectMother.lagBeregning(
                startDato = 5.januar(2026),
                barnetilleggsPerioder = SammenhengendePeriodisering(
                    PeriodeMedVerdi(AntallBarn(antallBarn), Periode(5.januar(2026), 18.januar(2026))),
                ),
            ),
        )

        utbetaling(antallBarn = 20).meldeperioderOverMaksbeløp().shouldBeEmpty()
        val overMaks = utbetaling(antallBarn = 99)
        overMaks.meldeperioderOverMaksbeløp() shouldContainExactly overMaks.beregning.beregninger
    }
}
