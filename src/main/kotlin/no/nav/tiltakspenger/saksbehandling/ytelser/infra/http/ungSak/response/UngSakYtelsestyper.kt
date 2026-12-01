package no.nav.tiltakspenger.saksbehandling.ytelser.infra.http

import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelsetype

private val ytelsetypePerTekst: Map<String, Ytelsetype> = mapOf(
    "AKTIVITETSPENGER" to Ytelsetype.AKTIVITETSPENGER,
    "UNGDOMSPROGRAMYTELSE" to Ytelsetype.UNGDOMSPROGRAMYTELSE,
)

val hentYtelsestyperUngSak: Set<String> = ytelsetypePerTekst.keys

fun String.tilYtelsestype(): Ytelsetype? = ytelsetypePerTekst[this]
