package no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.response

import io.micrometer.core.instrument.MeterRegistry

/**
 * Teller ytelser fra ung-sak med en kode som ikke står i [henteteYtelsestyperUngSak], per ytelsestype og uten sak.
 * Klienten teller koden før den validerer periodene og filtrerer dem mot oppslagsperioden.
 * Varselet «Ukjent ytelsestype fra ung-sak» i `.nais/alerts.yml` kan derfor gå uten at vi lagrer [no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelse.Ukjent] på behandlingen.
 * Tallet sier bare om koden er sett, ikke hvor mange personer som har ytelsen, fordi samme person slås opp flere ganger.
 */
fun MeterRegistry.ungSakTellUkjenteYtelsestyper(ytelsestyper: List<String>) {
    ytelsestyper.filter { it.ungSakErUkjentYtelsestype() }.groupingBy { it }.eachCount().forEach { (ytelsestype, antall) ->
        counter("tpts_saksbehandlingapi_ungsak_ukjente_ytelser", "ytelsestype", ytelsestype).increment(antall.toDouble())
    }
}

private fun String.ungSakErUkjentYtelsestype(): Boolean = ungSakTilYtelsetype() == null
