package no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.response

import io.micrometer.core.instrument.MeterRegistry
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.tilYtelsestype

fun MeterRegistry.tellUkjenteYtelsestyper(ytelsestyper: List<String?>) {
    ytelsestyper.filterNotNull().filter { it.erUkjentYtelsestype() }.groupingBy { it }.eachCount().forEach {(ytelsestype, antall) ->
        counter("tpts_saksbehandlingapi_ungsak_ukjente_ytelser", "ytelsestype", ytelsestype).increment(antall.toDouble())
    }
}

fun String.erUkjentYtelsestype(): Boolean = tilYtelsestype() == null
