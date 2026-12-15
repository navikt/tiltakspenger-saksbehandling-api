package no.nav.tiltakspenger.saksbehandling.utbetaling.domene

import arrow.core.nonEmptyListOf
import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.dato.desember
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.dato.juni
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.barnetillegg.AntallBarn
import no.nav.tiltakspenger.saksbehandling.beregning.BeregningId
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.barnetillegg
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.leggTilMeldekortBehandletAutomatisk
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.nySakMedVedtak
import org.junit.jupiter.api.Test

class KontrollberegningTest {

    @Test
    fun `kontrollberegner meldekortutbetalingene med vedtakene slik de var da hvert vedtak ble opprettet`() {
        val clock = TikkendeKlokke()
        val vedtaksperiode = Periode(31.desember(2024), 30.juni(2025))
        val (sak) = nySakMedVedtak(
            clock = clock,
            vedtaksperiode = vedtaksperiode,
            barnetillegg = barnetillegg(periode = vedtaksperiode, antallBarn = AntallBarn(1)),
        ).first.genererMeldeperioder(clock)
        val førsteMeldeperiode = sak.meldeperiodeKjeder.first().periode

        val sakMedMeldekort = sak
            .leggTilMeldekortBehandletAutomatisk(clock = clock, periode = førsteMeldeperiode).first
            .leggTilMeldekortBehandletAutomatisk(clock = clock, periode = førsteMeldeperiode.plus14Dager()).first

        sakMedMeldekort.utbetalinger.size shouldBe 2
        sakMedMeldekort.utbetalinger.forEach { utbetaling ->
            val kontrollberegning = sakMedMeldekort.kontrollberegn(utbetaling)!!
            // Id-en til en meldeperiodeberegning genereres på nytt ved hver beregning.
            kontrollberegning.beregninger.map { it.copy(id = utbetaling.beregning.beregninger.first().id) } shouldBe
                utbetaling.beregning.beregninger.map { it.copy(id = utbetaling.beregning.beregninger.first().id) }
            kontrollberegning.totalBeløp shouldBe utbetaling.totalBeløp
            utbetaling.beregning.stemmerMed(kontrollberegning) shouldBe true
        }
    }

    @Test
    fun `beregningen stemmer ikke med en manglende kontrollberegning eller en kontrollberegning med andre meldeperioder`() {
        val beregning = ObjectMother.lagBeregning(startDato = 5.januar(2026))
        val annenMeldeperiode = ObjectMother.lagBeregning(startDato = 19.januar(2026), beregningKilde = beregning.beregningKilde).single()

        beregning.stemmerMed(null) shouldBe false
        beregning.stemmerMed(beregning.copy(beregninger = nonEmptyListOf(beregning.single(), annenMeldeperiode))) shouldBe false
        beregning.stemmerMed(beregning.copy(beregninger = nonEmptyListOf(annenMeldeperiode))) shouldBe false
        beregning.stemmerMed(beregning.copy(beregninger = beregning.beregninger.map { it.copy(id = BeregningId.random()) })) shouldBe true
    }
}
