package no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.request

import java.time.LocalDate

class UngSakHentVedtaksinformasjonRequest(
    val ident: String,
    val fom: LocalDate?,
    val tom: LocalDate?,
)
