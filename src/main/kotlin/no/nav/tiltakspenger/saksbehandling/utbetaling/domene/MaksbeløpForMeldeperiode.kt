package no.nav.tiltakspenger.saksbehandling.utbetaling.domene

import no.nav.tiltakspenger.libs.satser.Satser
import no.nav.tiltakspenger.saksbehandling.barnetillegg.BarnetilleggV2
import no.nav.tiltakspenger.saksbehandling.beregning.MeldeperiodeBeregning

/**
 * Høyeste beløp vi forventer å utbetale for én meldeperiode.
 * Regnes som full sats pluss barnetillegg for [BarnetilleggV2.MAKS_ANTALL_BARN] barn, med satsene som gjelder for hver dag.
 * Alle de 14 dagene tas med, siden antall dager med tiltakspenger per meldeperiode kan være opptil 14.
 * Dager før første kjente sats kan ikke gi utbetaling og teller som 0.
 */
fun MeldeperiodeBeregning.maksbeløp(): Int =
    dager.sumOf { dag ->
        Satser.satser
            .find { dag.dato >= it.fraOgMed && dag.dato <= it.tilOgMed }
            ?.let { it.sats + BarnetilleggV2.MAKS_ANTALL_BARN * it.satsBarnetillegg }
            ?: 0
    }

/**
 * Meldeperiodene i utbetalingen som har et høyere totalbeløp enn [maksbeløp].
 * Beløpet i en meldeperiodeberegning er hele beløpet for perioden, ikke differansen mot en tidligere utbetaling.
 */
fun VedtattUtbetaling.meldeperioderOverMaksbeløp(): List<MeldeperiodeBeregning> =
    beregning.beregninger.filter { it.totalBeløp > it.maksbeløp() }
