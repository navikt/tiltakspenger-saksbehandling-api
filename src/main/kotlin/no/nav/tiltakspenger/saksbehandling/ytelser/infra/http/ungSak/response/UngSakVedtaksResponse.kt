package no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.response

class UngSakVedtaksResponse(
    val vedtak: List<UngSakVedtaksResponseBody>
){
    class UngSakVedtaksResponseBody(
        val ytelse: String,
        val perioder: List<Vedtaksperiode>
    )

    class Vedtaksperiode(
        val fom: String,
        val tom: String
    )

    fun toDomain(): UngSakVedtaksResponseDTO = UngSakVedtaksResponseDTO( //TODO - finn ut hvor UngSakVedtaksResponseDTO bør leve

    )
}
