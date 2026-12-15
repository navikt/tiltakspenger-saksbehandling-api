package no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.response

import io.micrometer.core.instrument.MeterRegistry

/**
 * Teller ytelser fra ung-sak med en kode som ikke står i [henteteYtelsestyperUngSak], per ytelsestype og uten sak.
 * Slike ytelser blir [no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelse.Ukjent] på behandlingen.
 * Varselet «Ukjent ytelsestype fra ung-sak» i .nais/alerts.yml fyrer på telleren.
 * Telleren brukes bare til å se om en ukjent kode har forekommet, ikke til eksakt antall, fordi samme person slås opp flere ganger og tellingen skjer før filtrering mot søkeperioden.
 */
fun MeterRegistry.ungSakTellUkjenteYtelsestyper(ytelsestyper: List<String>) {
    ytelsestyper.filter { it.ungSakErUkjentYtelsestype() }.groupingBy { it }.eachCount().forEach { (ytelsestype, antall) ->
        counter("tpts_saksbehandlingapi_ungsak_ukjente_ytelser", "ytelsestype", ytelsestype).increment(antall.toDouble())
    }
}

private fun String.ungSakErUkjentYtelsestype(): Boolean = ungSakTilYtelsetype() == null
