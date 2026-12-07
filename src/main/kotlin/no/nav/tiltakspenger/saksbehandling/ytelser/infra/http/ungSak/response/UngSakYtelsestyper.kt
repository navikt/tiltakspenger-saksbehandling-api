package no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.response

import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelsetype

private val ytelsetypePerKode: Map<String, Ytelsetype> = mapOf(
    "AKTIVITETSPENGER" to Ytelsetype.AKTIVITETSPENGER,
    "UNGDOMSPROGRAMYTELSE" to Ytelsetype.UNGDOMSPROGRAMYTELSE,
)

val henteteYtelsestyperUngSak: Set<String> = ytelsetypePerKode.keys

fun String.tilYtelsetypeFraUngSak(): Ytelsetype? = ytelsetypePerKode[this]
