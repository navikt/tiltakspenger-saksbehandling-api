package no.nav.tiltakspenger.saksbehandling.utbetaling.infra.http

import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeKjedeId
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.felles.erHelg
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.maksbeløp

/**
 * En meldeperiode i requesten til Hel Ved som er over [maksbeløp], eller som har utbetalingsperioder utenfor meldeperioden.
 */
data class MeldeperiodeOverMaksbeløp(
    val kjedeId: MeldeperiodeKjedeId,
    val beløp: Long,
    val maksbeløp: Int,
    val utenforMeldeperioden: Boolean,
)

/**
 * Finner meldeperiodene i en request til Hel Ved, på versjon 2 eller 3, som er over maksbeløpet.
 * Alle meldeperiodene i requesten kontrolleres, også de som er kopiert fra forrige utbetaling.
 * Beløpet i en utbetalingsperiode gjelder per ukedag, så det ganges med antall ukedager i perioden.
 * En utbetalingsperiode som ikke ligger innenfor meldeperioden sin, gir alltid treff.
 */
fun meldeperioderOverMaksbeløp(requestJson: String): List<MeldeperiodeOverMaksbeløp> =
    lesUtbetalingerFraRequest(requestJson)
        .groupBy { MeldeperiodeKjedeId(it.stønadsdata.meldekortId) }
        .map { (kjedeId, utbetalingsperioder) ->
            val perioder = utbetalingsperioder.map { it to Periode(it.fraOgMedDato, it.tilOgMedDato) }
            MeldeperiodeOverMaksbeløp(
                kjedeId = kjedeId,
                beløp = perioder.sumOf { (utbetaling, periode) ->
                    utbetaling.beløp.toLong() * periode.tilDager().count { !it.erHelg() }
                },
                maksbeløp = kjedeId.maksbeløp(),
                utenforMeldeperioden = perioder.any { (_, periode) -> !kjedeId.periode.inneholderHele(periode) },
            )
        }
        .filter { it.utenforMeldeperioden || it.beløp > it.maksbeløp }
