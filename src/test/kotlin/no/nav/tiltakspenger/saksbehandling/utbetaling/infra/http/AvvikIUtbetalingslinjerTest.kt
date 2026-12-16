package no.nav.tiltakspenger.saksbehandling.utbetaling.infra.http

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldNotBe
import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.dato.desember
import no.nav.tiltakspenger.libs.dato.juni
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.barnetillegg.AntallBarn
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.barnetillegg
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.leggTilMeldekortBehandletAutomatisk
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.nySakMedVedtak
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.kontrollberegnGjeldendeMeldeperioder
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.kafka.tilHelvedUtbetalingJson
import org.junit.jupiter.api.Test

class AvvikIUtbetalingslinjerTest {

    private val clock = TikkendeKlokke()
    private val vedtaksperiode = Periode(31.desember(2024), 30.juni(2025))
    private val sak = nySakMedVedtak(
        clock = clock,
        vedtaksperiode = vedtaksperiode,
        barnetillegg = barnetillegg(periode = vedtaksperiode, antallBarn = AntallBarn(1)),
    ).first.genererMeldeperioder(clock).first.let { sak ->
        val førsteMeldeperiode = sak.meldeperiodeKjeder.first().periode
        sak
            .leggTilMeldekortBehandletAutomatisk(clock = clock, periode = førsteMeldeperiode).first
            .leggTilMeldekortBehandletAutomatisk(clock = clock, periode = førsteMeldeperiode.plus14Dager()).first
    }
    private val første = sak.utbetalinger.first()
    private val andre = sak.utbetalinger.last()
    private val førsteKjede = første.beregning.beregninger.single().kjedeId.verdi
    private val gjeldendeMeldeperioder = sak.kontrollberegnGjeldendeMeldeperioder(andre)!!

    private fun avvik(requestJson: String) = avvikIUtbetalingslinjer(requestJson, gjeldendeMeldeperioder, andre.brukerNavkontor)

    @Test
    fun `godtar requesten med linjene kopiert fra forrige utbetaling i begge versjonene`() {
        avvik(andre.toUtbetalingRequestDTO(første.toUtbetalingRequestDTO(null))).shouldBeEmpty()
        avvik(andre.tilHelvedUtbetalingJson(første.tilHelvedUtbetalingJson(null))).shouldBeEmpty()
    }

    @Test
    fun `finner et endret beløp i en linje kopiert fra forrige utbetaling`() {
        val forrigeJson = første.toUtbetalingRequestDTO(null)
        val beløp = Regex(""""beløp":(\d+)""").find(forrigeJson)!!
        val endretForrigeJson = forrigeJson.replaceRange(beløp.range, """"beløp":${beløp.groupValues[1].toInt() + 1}""")

        avvik(andre.toUtbetalingRequestDTO(endretForrigeJson)).map { it.kjedeId } shouldContainExactly listOf(førsteKjede)
    }

    @Test
    fun `godtar en annen stønadstype i en linje kopiert fra forrige utbetaling`() {
        val forrigeJson = første.toUtbetalingRequestDTO(null)
        val endretForrigeJson = forrigeJson.replace(Regex(""""stønadstype":"[A-Z_]+""""), """"stønadstype":"OPPFØLGING"""")
        endretForrigeJson shouldNotBe forrigeJson

        avvik(andre.toUtbetalingRequestDTO(endretForrigeJson)).shouldBeEmpty()
    }

    @Test
    fun `finner en meldeperiode som mangler i requesten`() {
        avvik(andre.toUtbetalingRequestDTO(null)) shouldContainExactly listOf(
            AvvikIUtbetalingslinjer(førsteKjede, barnetillegg = false, beløp = 0, kontrollberegnetBeløp = første.beregning.ordinærBeløp.toLong()),
            AvvikIUtbetalingslinjer(førsteKjede, barnetillegg = true, beløp = 0, kontrollberegnetBeløp = første.beregning.barnetilleggBeløp.toLong()),
        )
    }

    @Test
    fun `finner en meldeperiode i requesten som ikke er kontrollberegnet`() {
        val request = andre.toUtbetalingRequestDTO(første.toUtbetalingRequestDTO(null))

        avvikIUtbetalingslinjer(request, andre.beregning.beregninger, andre.brukerNavkontor) shouldContainExactly listOf(
            AvvikIUtbetalingslinjer(førsteKjede, barnetillegg = false, beløp = første.beregning.ordinærBeløp.toLong(), kontrollberegnetBeløp = 0),
            AvvikIUtbetalingslinjer(førsteKjede, barnetillegg = true, beløp = første.beregning.barnetilleggBeløp.toLong(), kontrollberegnetBeløp = 0),
        )
    }
}
