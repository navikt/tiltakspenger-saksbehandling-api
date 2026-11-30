package no.nav.tiltakspenger.saksbehandling.dev.utbetaling.infra.route

import arrow.core.getOrElse
import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.server.auth.authenticate
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingCall
import io.ktor.server.routing.get
import no.nav.tiltakspenger.libs.ktor.common.respond400BadRequest
import no.nav.tiltakspenger.libs.ktor.common.respond403Forbidden
import no.nav.tiltakspenger.libs.ktor.common.respond404NotFound
import no.nav.tiltakspenger.libs.ktor.common.respond500InternalServerError
import no.nav.tiltakspenger.libs.ktor.common.respondJson
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.texas.IdentityProvider
import no.nav.tiltakspenger.saksbehandling.dev.utbetaling.service.UtbetaldataService
import no.nav.tiltakspenger.saksbehandling.infra.route.Standardfeil
import no.nav.tiltakspenger.saksbehandling.infra.route.correlationId
import no.nav.tiltakspenger.saksbehandling.infra.route.withSaksnummer
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.SAK_PATH
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.utbetalingsoversikt.Oppslagsperiodetype
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDate
import java.time.format.DateTimeParseException

private val logger = KotlinLogging.logger {}

/**
 * Henter utbetaldata for en sak i dev.
 * Tilgangen avgjøres av [utbetaldataaktør], og tjenesten avviser saker der en av identene ikke er syntetisk.
 * Oppslag auditeres med saksbehandlerens NAV-ident eller applikasjonens klient-ID.
 */
fun Route.utbetaldataRoute(service: UtbetaldataService, clock: Clock) {
    authenticate(IdentityProvider.AZUREAD.value) {
        get("$SAK_PATH/{saksnummer}/utbetaldata") {
            val aktør = call.utbetaldataaktør() ?: return@get
            call.withSaksnummer { saksnummer ->
                val correlationId = call.correlationId()
                val fraOgMed = call.dato("fraOgMed")
                val tilOgMed = call.dato("tilOgMed")
                if (fraOgMed == null || tilOgMed == null || tilOgMed < fraOgMed || tilOgMed > LocalDate.now(clock)) {
                    call.respond400BadRequest(
                        melding = "Oppgi fraOgMed og tilOgMed som datoer på formen ÅÅÅÅ-MM-DD. Sluttdatoen kan ikke være før startdatoen eller etter dagens dato.",
                        kode = "ugyldig_periode",
                    )
                    return@withSaksnummer
                }
                val periode = Periode(fraOgMed, tilOgMed)
                val resultat = service.hent(saksnummer, aktør, periode, correlationId).getOrElse { feil ->
                    when (feil) {
                        UtbetaldataService.Feil.SakIkkeFunnet -> {
                            logger.warn { "Fant ikke sak ved oppslag av utbetaldata, correlationId=$correlationId" }
                            call.respond404NotFound(Standardfeil.ikkeFunnet())
                        }

                        UtbetaldataService.Feil.IkkeSyntetiskIdent -> {
                            logger.warn { "Avviste oppslag av utbetaldata fordi minst én ident ikke er syntetisk, correlationId=$correlationId" }
                            call.respond403Forbidden(
                                melding = "Oppslaget krever at sakens fødselsnummer og alle historiske identer er syntetiske.",
                                kode = "ikke_syntetisk_ident",
                            )
                        }

                        is UtbetaldataService.Feil.KunneIkkeHenteIdenter -> {
                            call.respond500InternalServerError(melding = "Feil ved kall mot PDL", kode = "feil_ved_kall_mot_pdl")
                        }

                        is UtbetaldataService.Feil.KunneIkkeHenteUtbetaldata -> {
                            call.respond500InternalServerError(
                                melding = "Feil ved henting av Utbetaldata",
                                kode = "feil_ved_kall_mot_utbetaldata",
                            )
                        }
                    }
                    return@withSaksnummer
                }
                call.respondJson(
                    value = UtbetaldataSvar(
                        hentetTidspunkt = clock.instant().toString(),
                        oppslagsperiode = periode.tilSvar(),
                        periodetype = resultat.periodetype,
                        filtrererPå = "posteringsdato",
                        utbetalinger = resultat.utbetalinger.map { utbetaling ->
                            UtbetalingSvar(
                                posteringsdato = utbetaling.posteringsdato,
                                utbetalingsdato = utbetaling.utbetalingsdato,
                                utbetalingsstatus = utbetaling.utbetalingsstatus,
                                nettobeløp = utbetaling.nettobeløp,
                                ytelser = utbetaling.ytelser.map {
                                    YtelseSvar(
                                        ytelsestype = it.ytelsetype.name,
                                        ytelsesperiode = it.periode.tilSvar(),
                                        nettobeløp = it.nettobeløp,
                                    )
                                },
                            )
                        },
                    ),
                )
                if (aktør is UtbetaldataService.Aktør.Applikasjon) {
                    logger.info { "Vellykket maskinoppslag: operasjon=utbetaldata, klientId=${aktør.klientId}" }
                }
            }
        }
    }
}

private fun RoutingCall.dato(navn: String): LocalDate? {
    val verdi = request.queryParameters.getAll(navn)?.singleOrNull() ?: return null
    if (verdi.length != 10) return null
    return try {
        LocalDate.parse(verdi)
    } catch (_: DateTimeParseException) {
        null
    }
}

private fun Periode.tilSvar() = PeriodeSvar(fraOgMed, tilOgMed)

private data class UtbetaldataSvar(
    val hentetTidspunkt: String,
    val oppslagsperiode: PeriodeSvar,
    val periodetype: Oppslagsperiodetype,
    val filtrererPå: String,
    val utbetalinger: List<UtbetalingSvar>,
)

private data class UtbetalingSvar(
    val posteringsdato: LocalDate,
    val utbetalingsdato: LocalDate?,
    val utbetalingsstatus: String,
    val nettobeløp: BigDecimal?,
    val ytelser: List<YtelseSvar>,
)

private data class YtelseSvar(
    val ytelsestype: String,
    val ytelsesperiode: PeriodeSvar,
    val nettobeløp: BigDecimal,
)

private data class PeriodeSvar(val fraOgMed: LocalDate, val tilOgMed: LocalDate)
