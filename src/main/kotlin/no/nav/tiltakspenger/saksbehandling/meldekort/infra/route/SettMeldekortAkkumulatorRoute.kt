package no.nav.tiltakspenger.saksbehandling.meldekort.infra.route

import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.auth.principal
import io.ktor.server.routing.Route
import io.ktor.server.routing.patch
import no.nav.tiltakspenger.libs.ktor.common.ErrorJson
import no.nav.tiltakspenger.libs.ktor.common.respond400BadRequest
import no.nav.tiltakspenger.libs.ktor.common.respond403Forbidden
import no.nav.tiltakspenger.libs.ktor.common.respondJson
import no.nav.tiltakspenger.libs.ktor.common.withBody
import no.nav.tiltakspenger.libs.ktor.common.withMeldekortId
import no.nav.tiltakspenger.libs.ktor.common.withSakId
import no.nav.tiltakspenger.libs.texas.TexasPrincipalInternal
import no.nav.tiltakspenger.libs.texas.saksbehandler
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditLogEvent
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditService
import no.nav.tiltakspenger.saksbehandling.auth.infra.autoriserteBrukerroller
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangskontrollService
import no.nav.tiltakspenger.saksbehandling.felles.krevSaksbehandlerEllerBeslutterRolle
import no.nav.tiltakspenger.saksbehandling.infra.route.correlationId
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.KanIkkeSetteMeldekortAkkumulator
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.SettMeldekortAkkumulatorKommando
import no.nav.tiltakspenger.saksbehandling.meldekort.service.SettMeldekortAkkumulatorService
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.toSakDTO
import java.time.Clock

private const val SETT_ER_AKKUMULATOR_PATH = "/sak/{sakId}/meldekort/{meldekortId}/akkumulator"

private data class SettMeldekortAkkumulatorBody(
    val erAkkumulator: Boolean,
)

fun Route.settMeldekortAkkumulatorRoute(
    auditService: AuditService,
    settMeldekortAkkumulatorService: SettMeldekortAkkumulatorService,
    tilgangskontrollService: TilgangskontrollService,
    clock: Clock,
) {
    val logger = KotlinLogging.logger {}
    patch(SETT_ER_AKKUMULATOR_PATH) {
        logger.debug { "Mottatt patch-request på '$SETT_ER_AKKUMULATOR_PATH' - endrer akkumulatorstatus på meldekortbehandling." }
        val token = call.principal<TexasPrincipalInternal>()?.token ?: return@patch
        val saksbehandler = call.saksbehandler(autoriserteBrukerroller()) ?: return@patch
        call.withSakId { sakId ->
            call.withMeldekortId { meldekortId ->
                call.withBody<SettMeldekortAkkumulatorBody> { body ->
                    val correlationId = call.correlationId()
                    krevSaksbehandlerEllerBeslutterRolle(saksbehandler)
                    tilgangskontrollService.harTilgangTilPersonForSakId(sakId, saksbehandler, token)
                    settMeldekortAkkumulatorService.settMeldekortAkkumulator(
                        SettMeldekortAkkumulatorKommando(
                            sakId = sakId,
                            meldekortId = meldekortId,
                            saksbehandler = saksbehandler,
                            erAkkumulator = body.erAkkumulator,
                            correlationId = correlationId,
                        ),
                    ).fold(
                        { call.respondSettMeldekortAkkumulatorError(it) },
                        { (sak, _) ->
                            auditService.logMedMeldekortId(
                                meldekortId = meldekortId,
                                navIdent = saksbehandler.navIdent,
                                action = AuditLogEvent.Action.UPDATE,
                                contextMessage = "Akkumulatorstatus på meldekortbehandling er satt til ${body.erAkkumulator}",
                                correlationId = correlationId,
                            )

                            call.respondJson(value = sak.toSakDTO(saksbehandler, clock))
                        },
                    )
                }
            }
        }
    }
}

private suspend fun ApplicationCall.respondSettMeldekortAkkumulatorError(feil: KanIkkeSetteMeldekortAkkumulator) {
    when (feil) {
        KanIkkeSetteMeldekortAkkumulator.FantIkkeBehandlingen -> respondJson(
            HttpStatusCode.NotFound to ErrorJson(
                "Fant ikke meldekortbehandlingen på saken.",
                "fant_ikke_meldekortbehandling",
            ),
        )

        is KanIkkeSetteMeldekortAkkumulator.UgyldigStatus -> respond400BadRequest(
            melding = "Kan ikke endre akkumulatorstatus på meldekortbehandling med status ${feil.status}.",
            kode = "ugyldig_status_for_endring_av_akkumulator",
        )

        KanIkkeSetteMeldekortAkkumulator.MåVæreSaksbehandlerForBehandlingen -> respond403Forbidden(
            melding = "Du må være saksbehandleren som er tildelt meldekortbehandlingen for å endre akkumulatorstatusen.",
            kode = "maa_vaere_saksbehandler_for_meldekortet",
        )

        is KanIkkeSetteMeldekortAkkumulator.SakenHarAnnenAkkumulator -> respondJson(
            HttpStatusCode.Conflict to ErrorJson(
                "Saken har allerede en akkumulator (${feil.akkumulatorId}) som er klar til behandling eller under behandling.",
                "saken_har_annen_akkumulator",
            ),
        )

        KanIkkeSetteMeldekortAkkumulator.BehandlingenErEndretSamtidig -> respondJson(
            HttpStatusCode.Conflict to ErrorJson(
                "Meldekortbehandlingen eller sakens akkumulator ble endret samtidig. Last siden på nytt og prøv igjen.",
                "behandlingen_er_endret_samtidig",
            ),
        )
    }
}
