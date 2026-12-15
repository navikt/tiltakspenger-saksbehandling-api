package no.nav.tiltakspenger.saksbehandling.utbetaling.domene

import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeKjedeId
import no.nav.tiltakspenger.libs.satser.Satser
import no.nav.tiltakspenger.saksbehandling.barnetillegg.BarnetilleggV2

/**
 * Høyeste beløp vi forventer å utbetale for meldeperioden.
 * Regnes som full sats pluss barnetillegg for [BarnetilleggV2.MAKS_ANTALL_BARN] barn, med satsene som gjelder for hver dag.
 * Alle de 14 dagene tas med, siden antall dager med tiltakspenger per meldeperiode kan være opptil 14.
 * Dager før første kjente sats kan ikke gi utbetaling og teller som 0.
 */
fun MeldeperiodeKjedeId.maksbeløp(): Int =
    periode.tilDager().sumOf { dato ->
        Satser.satser
            .find { dato >= it.fraOgMed && dato <= it.tilOgMed }
            ?.let { it.sats + BarnetilleggV2.MAKS_ANTALL_BARN * it.satsBarnetillegg }
            ?: 0
    }
