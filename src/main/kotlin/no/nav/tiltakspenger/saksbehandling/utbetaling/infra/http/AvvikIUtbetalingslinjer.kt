package no.nav.tiltakspenger.saksbehandling.utbetaling.infra.http

import no.nav.tiltakspenger.libs.common.personopplysning.Navkontor
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregning
import no.nav.tiltakspenger.saksbehandling.felles.erHelg
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.http.utsjekk.kontrakter.felles.StønadTypeTiltakspenger
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.http.utsjekk.kontrakter.iverksett.UtbetalingV2Dto
import java.time.LocalDate

/**
 * Utbetalingslinjene for en meldeperiode, ordinære eller barnetillegg, avviker fra kontrollberegningen på minst én dag.
 * Beløpene er summen for meldeperioden i requesten og i kontrollberegningen.
 */
data class AvvikIUtbetalingslinjer(
    val kjedeId: String,
    val barnetillegg: Boolean,
    val beløp: Long,
    val kontrollberegnetBeløp: Long,
)

/**
 * Sammenligner alle utbetalingslinjene i en request til Hel Ved, på versjon 2 eller 3, med linjene vi ville laget fra [kontrollberegnedeMeldeperioder].
 * Linjene som er kopiert fra tidligere utbetalinger, kontrolleres også.
 * Beløpet i en linje gjelder per ukedag, så linjene sammenlignes per ukedag med stønadstype.
 * Hvordan dagene er slått sammen til linjer og hvilket Nav-kontor som betaler, sammenlignes ikke.
 */
fun avvikIUtbetalingslinjer(
    requestJson: String,
    kontrollberegnedeMeldeperioder: List<MeldeperiodeBeregning>,
    brukersNavkontor: Navkontor,
): List<AvvikIUtbetalingslinjer> {
    val iRequesten = lesUtbetalingerFraRequest(requestJson).beløpPerUkedag()
    val kontrollberegnet = kontrollberegnedeMeldeperioder.tilUtbetalingslinjer(brukersNavkontor).beløpPerUkedag()
    return (iRequesten.keys + kontrollberegnet.keys)
        .filter { iRequesten[it] != kontrollberegnet[it] }
        .map { it.kjedeId to it.barnetillegg }
        .distinct()
        .map { (kjedeId, barnetillegg) ->
            AvvikIUtbetalingslinjer(
                kjedeId = kjedeId,
                barnetillegg = barnetillegg,
                beløp = iRequesten.sumFor(kjedeId, barnetillegg),
                kontrollberegnetBeløp = kontrollberegnet.sumFor(kjedeId, barnetillegg),
            )
        }
        .sortedWith(compareBy({ it.kjedeId }, { it.barnetillegg }))
}

private data class Utbetalingsdag(
    val kjedeId: String,
    val barnetillegg: Boolean,
    val stønadstype: StønadTypeTiltakspenger,
    val dato: LocalDate,
)

private fun List<UtbetalingV2Dto>.beløpPerUkedag(): Map<Utbetalingsdag, Long> {
    val dager = mutableMapOf<Utbetalingsdag, Long>()
    forEach { linje ->
        Periode(linje.fraOgMedDato, linje.tilOgMedDato).tilDager().filterNot { it.erHelg() }.forEach { dato ->
            val dag = Utbetalingsdag(
                kjedeId = linje.stønadsdata.meldekortId,
                barnetillegg = linje.stønadsdata.barnetillegg,
                stønadstype = linje.stønadsdata.stønadstype,
                dato = dato,
            )
            dager.merge(dag, linje.beløp.toLong(), Long::plus)
        }
    }
    return dager
}

private fun Map<Utbetalingsdag, Long>.sumFor(kjedeId: String, barnetillegg: Boolean): Long =
    filterKeys { it.kjedeId == kjedeId && it.barnetillegg == barnetillegg }.values.sum()
