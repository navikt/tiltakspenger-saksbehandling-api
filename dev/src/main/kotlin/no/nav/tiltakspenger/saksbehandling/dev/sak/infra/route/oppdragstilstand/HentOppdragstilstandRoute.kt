package no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.oppdragstilstand

import arrow.core.getOrElse
import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import no.nav.tiltakspenger.libs.ktor.common.respondJson
import no.nav.tiltakspenger.libs.texas.IdentityProvider
import no.nav.tiltakspenger.libs.texas.saksbehandlerEllerAvvisning
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditLogEvent
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditService
import no.nav.tiltakspenger.saksbehandling.auth.infra.autoriserteBrukerroller
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangskontrollService
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.maskinoppslag.erVerifisertMaskin
import no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.maskinoppslag.loggMaskinoppslag
import no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.maskinoppslag.maskinensKlientId
import no.nav.tiltakspenger.saksbehandling.felles.exceptions.IkkeFunnetException
import no.nav.tiltakspenger.saksbehandling.infra.route.correlationId
import no.nav.tiltakspenger.saksbehandling.infra.route.verifisertAzurePrincipal
import no.nav.tiltakspenger.saksbehandling.infra.route.withSaksnummer
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.SAK_PATH
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.UtbetalingRepo

private const val HENT_OPPDRAGSTILSTAND_PATH = "$SAK_PATH/{saksnummer}/oppdragstilstand"
private val logger = KotlinLogging.logger {}

private data class OppdragstilstandDTO(
    val sakId: String,
    val saksnummer: String,
    val oppdragsversjon: String,
    val oppdragsmigrering: String?,
    val sperrerUtbetalinger: Boolean,
    val migrertHosHelVedTidspunkt: String?,
)

/**
 * Henter oppdragstilstanden til en sak.
 */
fun Route.hentOppdragstilstandRoute(
    sakService: SakService,
    utbetalingRepo: UtbetalingRepo,
    auditService: AuditService,
    tilgangskontrollService: TilgangskontrollService,
    tillatMaskintoken: Boolean = false,
) {
    authenticate(IdentityProvider.AZUREAD.value) {
        get(HENT_OPPDRAGSTILSTAND_PATH) {
            logger.debug { "Mottatt get-request på $HENT_OPPDRAGSTILSTAND_PATH" }
            // Maskinkall har ingen saksbehandler, så klient-ID-en står i auditloggen.
            val (saksbehandler, auditident) = if (tillatMaskintoken && call.erVerifisertMaskin()) {
                null to call.maskinensKlientId().getOrElse {
                    call.respondJson(statusAndValue = it)
                    return@get
                }
            } else {
                val saksbehandler = call.saksbehandlerEllerAvvisning(autoriserteBrukerroller()).getOrElse {
                    call.respondJson(statusAndValue = it)
                    return@get
                }
                saksbehandler to saksbehandler.navIdent
            }

            call.withSaksnummer { saksnummer ->
                val sak = try {
                    sakService.hentForSaksnummer(saksnummer)
                } catch (_: IkkeFunnetException) {
                    logger.warn { "Fant ikke sak ved oppslag av oppdragstilstand" }
                    call.respond(HttpStatusCode.NotFound, "Fant ikke sak med saksnummer $saksnummer")
                    return@withSaksnummer
                }

                if (saksbehandler != null) {
                    tilgangskontrollService.harTilgangTilPerson(sak.fnr, call.verifisertAzurePrincipal().token, saksbehandler)
                }
                auditService.logMedSaksnummer(
                    saksnummer = saksnummer,
                    navIdent = auditident,
                    action = AuditLogEvent.Action.ACCESS,
                    contextMessage = "Henter oppdragstilstand for saken",
                    correlationId = call.correlationId(),
                )
                val oppdragstilstand = utbetalingRepo.hentOppdragstilstand(sak.id)
                call.respondJson(
                    value = OppdragstilstandDTO(
                        sakId = sak.id.toString(),
                        saksnummer = sak.saksnummer.verdi,
                        oppdragsversjon = oppdragstilstand.versjon.name,
                        oppdragsmigrering = oppdragstilstand.migrering?.name,
                        sperrerUtbetalinger = oppdragstilstand.sperrerUtbetalinger,
                        migrertHosHelVedTidspunkt = oppdragstilstand.migrertHosHelVedTidspunkt?.toString(),
                    ),
                )
                if (saksbehandler == null) {
                    loggMaskinoppslag(operasjon = "oppdragstilstand", klientId = auditident)
                }
            }
        }
    }
}
