package no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.response

import arrow.core.Either
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelse
import java.time.LocalDate

class UngSakVedtaksResponse(
    val vedtak: List<UngSakVedtaksResponseBody>,
) {
    class UngSakVedtaksResponseBody(
        val ytelse: String,
        val perioder: List<Vedtaksperiode>,
    )

    class Vedtaksperiode(
        val fom: String,
        val tom: String,
    )

    fun toDomain(periode: Periode): Either<Throwable, List<Ytelse>> {
        return Either.catch {
            vedtak.groupBy { it.ytelse }.mapNotNull { (kode, vedtakMedKoden) ->
                val vedtaksperioder = vedtakMedKoden.flatMap { it.perioder }.map { vedtaksperiode ->
                    Periode(
                        fraOgMed = LocalDate.parse(vedtaksperiode.fom),
                        tilOgMed = LocalDate.parse(vedtaksperiode.tom),
                    )
                }

                val overlappendePerioder = periode.overlappendePerioder(vedtaksperioder)

                if (overlappendePerioder.isEmpty()) return@mapNotNull null

                val ytelsetype = kode.tilYtelsetypeFraUngSak()

                if (ytelsetype != null) {
                    Ytelse.Kjent(
                        ytelsetype = ytelsetype,
                        kildetekst = kode,
                        perioder = overlappendePerioder,
                    )
                } else {
                    Ytelse.Ukjent(
                        kildetekst = kode,
                        perioder = overlappendePerioder,
                    )
                }
            }
        }
    }
}
