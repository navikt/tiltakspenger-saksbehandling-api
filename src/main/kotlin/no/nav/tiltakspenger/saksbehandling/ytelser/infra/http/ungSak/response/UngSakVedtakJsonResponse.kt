package no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.response

import no.nav.tiltakspenger.libs.common.personopplysning.Personopplysning
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periode.leggSammen
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelse
import java.time.LocalDate

class UngSakVedtakJsonResponse(
    val vedtak: List<UngSakVedtakJsonResponseBody>,
) : Personopplysning {
    class UngSakVedtakJsonResponseBody(
        val ytelse: String,
        val perioder: List<Rettighetsperiode>,
    )

    /**
     * Tilsvarer `YtelsePeriode` i ung-sak, kalt `Rettighetsperiode` her for å skille den fra utbetalte perioder og vedtaksperioder.
     * Perioden angir tidsrom der personen har rett på ytelsen, også fram i tid og ved 0 kroner utbetalt.
     * Ung-sak kan splitte sammenhengende perioder når dagsatsen endrer seg, og returnerer alle periodene i vedtaket uten å klippe dem mot oppslagsperioden.
     */
    class Rettighetsperiode(
        val fom: LocalDate,
        val tom: LocalDate,
    )

    override fun begrunnelse(): String =
        "Inneholder opplysninger om hvilke ytelser personen har vedtak om fra ung-sak (aktivitetspenger og ungdomsprogramytelsen) og periodene vedtakene gjelder."

    override fun toString(): String = "UngSakVedtakJsonResponse(vedtak=*****)"

    /**
     * Slår sammen tilstøtende og overlappende rettighetsperioder per ytelseskode før overlapp mot [periode] sjekkes, mens hull mellom perioder består.
     * Overlappende rettighetsperioder beholdes i sin helhet uten å klippes mot [periode], slik at saksbehandler for eksempel ser 1.–15. selv om oppslagsperioden er 5.–10.
     * Atskilt rettighetsperiode som ikke overlapper [periode] filtreres bort, og en ytelse uten overlappende perioder tas ikke med.
     */
    fun toDomain(periode: Periode): List<Ytelse> {
        return vedtak.groupBy { it.ytelse }.mapNotNull { (kode, vedtakMedKoden) ->
            val rettighetsperioder = vedtakMedKoden.flatMap { it.perioder }.map { rettighetsperiode ->
                Periode(
                    fraOgMed = rettighetsperiode.fom,
                    tilOgMed = rettighetsperiode.tom,
                )
            }

            val sammenslåttePerioder = rettighetsperioder.leggSammen().filter { it.overlapperMed(other = periode) }

            if (sammenslåttePerioder.isEmpty()) return@mapNotNull null

            val ytelsetype = kode.ungSakTilYtelsetype()

            if (ytelsetype != null) {
                Ytelse.Kjent(
                    ytelsetype = ytelsetype,
                    kildetekst = kode,
                    perioder = sammenslåttePerioder,
                )
            } else {
                Ytelse.Ukjent(
                    kildetekst = kode,
                    perioder = sammenslåttePerioder,
                )
            }
        }
    }
}
