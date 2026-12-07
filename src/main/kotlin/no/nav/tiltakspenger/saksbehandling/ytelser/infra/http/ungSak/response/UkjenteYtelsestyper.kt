package no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.response

import io.micrometer.core.instrument.MeterRegistry

fun MeterRegistry.tellUkjenteYtelsestyperFraUngSak(ytelsestyper: List<String?>) {
    ytelsestyper.filterNotNull().filter { it.erUkjentYtelsestype() }.groupingBy { it }.eachCount().forEach { (ytelsestype, antall) ->
        counter("tpts_saksbehandlingapi_ungsak_ukjente_ytelser", "ytelsestype", ytelsestype).increment(antall.toDouble())
    }
}

private fun String.erUkjentYtelsestype(): Boolean = tilYtelsetypeFraUngSak() == null
