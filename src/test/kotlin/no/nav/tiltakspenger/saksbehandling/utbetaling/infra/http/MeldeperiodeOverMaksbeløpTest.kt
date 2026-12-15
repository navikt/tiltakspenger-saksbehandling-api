package no.nav.tiltakspenger.saksbehandling.utbetaling.infra.http

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import no.nav.tiltakspenger.libs.dato.februar
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeKjedeId
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periodisering.PeriodeMedVerdi
import no.nav.tiltakspenger.libs.periodisering.SammenhengendePeriodisering
import no.nav.tiltakspenger.saksbehandling.barnetillegg.AntallBarn
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.VedtattUtbetaling
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.maksbeløp
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.kafka.tilHelvedUtbetalingJson
import org.junit.jupiter.api.Test
import java.time.LocalDate

class MeldeperiodeOverMaksbeløpTest {

    private val førstePeriode = Periode(5.januar(2026), 18.januar(2026))
    private val førsteKjede = MeldeperiodeKjedeId.fraPeriode(førstePeriode)

    private fun utbetaling(antallBarn: Int, startDato: LocalDate = førstePeriode.fraOgMed): VedtattUtbetaling {
        val periode = Periode(startDato, startDato.plusDays(13))
        return ObjectMother.utbetaling(
            beregning = ObjectMother.lagBeregning(
                startDato = startDato,
                barnetilleggsPerioder = SammenhengendePeriodisering(PeriodeMedVerdi(AntallBarn(antallBarn), periode)),
            ),
        )
    }

    @Test
    fun `godtar en meldeperiode med barnetillegg for 20 barn i begge versjonene`() {
        val utbetaling = utbetaling(antallBarn = 20)

        meldeperioderOverMaksbeløp(utbetaling.toUtbetalingRequestDTO(null)).shouldBeEmpty()
        meldeperioderOverMaksbeløp(utbetaling.tilHelvedUtbetalingJson(null)).shouldBeEmpty()
    }

    @Test
    fun `finner en meldeperiode over maksbeløpet i begge versjonene`() {
        val utbetaling = utbetaling(antallBarn = 99)
        val forventet = MeldeperiodeOverMaksbeløp(
            kjedeId = førsteKjede,
            beløp = utbetaling.totalBeløp.toLong(),
            maksbeløp = førsteKjede.maksbeløp(),
            utenforMeldeperioden = false,
        )

        meldeperioderOverMaksbeløp(utbetaling.toUtbetalingRequestDTO(null)) shouldContainExactly listOf(forventet)
        meldeperioderOverMaksbeløp(utbetaling.tilHelvedUtbetalingJson(null)) shouldContainExactly listOf(forventet)
    }

    @Test
    fun `finner en endret meldeperiode som er kopiert fra forrige utbetaling`() {
        val endretForrigeJson = utbetaling(antallBarn = 0).toUtbetalingRequestDTO(null)
            .replaceFirst(Regex(""""beløp":\d+"""), """"beløp":99999""")

        val request = utbetaling(antallBarn = 0, startDato = 19.januar(2026)).toUtbetalingRequestDTO(endretForrigeJson)

        meldeperioderOverMaksbeløp(request).map { it.kjedeId } shouldContainExactly listOf(førsteKjede)
    }

    @Test
    fun `finner utbetalingsperioder utenfor meldeperioden selv om beløpet er under maks`() {
        val annenKjede = MeldeperiodeKjedeId.fraPeriode(Periode(19.januar(2026), 1.februar(2026)))
        val request = utbetaling(antallBarn = 0).toUtbetalingRequestDTO(null)
            .replace(førsteKjede.verdi, annenKjede.verdi)

        val treff = meldeperioderOverMaksbeløp(request)

        treff.map { it.kjedeId to it.utenforMeldeperioden } shouldContainExactly listOf(annenKjede to true)
    }
}
