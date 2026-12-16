package no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.sokosUtbetaldata.response

import io.micrometer.core.instrument.MeterRegistry

/**
 * Teller ytelser fra sokos-utbetaldata med en type som verken står i [henteteYtelsestyperSokosUtbetaldata] eller i [utelatteYtelsestyper], per type og uten sak.
 * Både utbetalingsoversikten og saksopplysningene bruker telleren.
 * Bare ytelser som inngår i saksopplysningene, lagres som [no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelse.Ukjent] på behandlingen.
 * Varselet «Ukjent ytelsestype fra utbetaldata» i `.nais/alerts.yml` fyrer på telleren.
 * Tallet sier bare om typen er sett, ikke hvor mange personer som har den, fordi samme person slås opp flere ganger.
 */
fun MeterRegistry.sokosTellUkjenteYtelsestyper(ytelsestyper: List<String?>) {
    ytelsestyper.filterNotNull().filter { it.sokosErUkjentYtelsestype() }.groupingBy { it }.eachCount().forEach { (ytelsestype, antall) ->
        counter("tpts_saksbehandlingapi_utbetaldata_ukjente_ytelser", "ytelsestype", ytelsestype).increment(antall.toDouble())
    }
}

/** Sann når teksten verken er en type vi henter eller en vi har valgt å utelate. */
fun String.sokosErUkjentYtelsestype(): Boolean = sokosTilYtelsetype() == null && this !in utelatteYtelsestyper
