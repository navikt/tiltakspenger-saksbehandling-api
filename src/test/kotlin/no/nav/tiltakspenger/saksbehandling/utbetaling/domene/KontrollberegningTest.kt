package no.nav.tiltakspenger.saksbehandling.utbetaling.domene

import arrow.core.nonEmptyListOf
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.dato.desember
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.dato.juni
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.TiltakstypeSomGirRett
import no.nav.tiltakspenger.saksbehandling.barnetillegg.AntallBarn
import no.nav.tiltakspenger.saksbehandling.beregning.BeregningId
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregningDag.IkkeRettTilTiltakspenger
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
    fun `gjeldende meldeperioder er den siste kontrollberegningen av hver meldeperiode i kjeden fram til utbetalingen`() {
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
        val (første, andre) = sakMedMeldekort.utbetalinger.verdi
        val id = første.beregning.beregninger.first().id

        sakMedMeldekort.kontrollberegnGjeldendeMeldeperioder(første)!!.map { it.copy(id = id) } shouldBe
            første.beregning.beregninger.map { it.copy(id = id) }
        sakMedMeldekort.kontrollberegnGjeldendeMeldeperioder(andre)!!.map { it.copy(id = id) } shouldBe
            (første.beregning.beregninger + andre.beregning.beregninger).map { it.copy(id = id) }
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

    @Test
    fun `beregningen stemmer med en kontrollberegning med andre tiltakstyper, men ikke med et endret beløp på en dag`() {
        val beregning = ObjectMother.lagBeregning(startDato = 5.januar(2026), tiltakstype = TiltakstypeSomGirRett.GRUPPE_AMO)
        val medAnnenTiltakstype = ObjectMother.lagBeregning(
            startDato = 5.januar(2026),
            tiltakstype = TiltakstypeSomGirRett.ENKELTPLASS_AMO,
            beregningKilde = beregning.beregningKilde,
        )
        val meldeperiode = beregning.single()
        val utenBeløpFørsteDag = beregning.copy(
            beregninger = nonEmptyListOf(
                meldeperiode.copy(dager = meldeperiode.dager.mapIndexed { i, dag -> if (i == 0) IkkeRettTilTiltakspenger(dag.dato) else dag }),
            ),
        )
        meldeperiode.dager.first().totalBeløp shouldBeGreaterThan 0

        beregning.stemmerMed(medAnnenTiltakstype) shouldBe true
        beregning.stemmerMed(utenBeløpFørsteDag) shouldBe false
    }
}
