package no.nav.tiltakspenger.saksbehandling.søknad.infra.route

import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.ktor.common.withBody
import no.nav.tiltakspenger.libs.soknad.SøknadDTO
import no.nav.tiltakspenger.libs.texas.systembruker
import no.nav.tiltakspenger.saksbehandling.auth.infra.getSystemBrukerMapper
import no.nav.tiltakspenger.saksbehandling.behandling.service.SøknadService
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.felles.Systembruker
import no.nav.tiltakspenger.saksbehandling.felles.krevHentEllerOpprettSakRollen
import no.nav.tiltakspenger.saksbehandling.felles.krevLagreSoknadRollen
import no.nav.tiltakspenger.saksbehandling.infra.setup.Configuration
import no.nav.tiltakspenger.saksbehandling.infra.setup.krevTillatteBarn
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerRepo
import java.time.Clock

private val logger = KotlinLogging.logger {}

const val SØKNAD_PATH = "/soknad"

fun Route.mottaSøknadRoute(
    søknadService: SøknadService,
    sakService: SakService,
    tiltaksdeltakerRepo: TiltaksdeltakerRepo,
    clock: Clock,
    tillaterIdent: (Fnr) -> Boolean = Configuration::tillaterIdent,
) {
    post(SØKNAD_PATH) {
        logger.debug { "Mottatt ny søknad på '$SØKNAD_PATH' -  Prøver deserialisere og lagre." }
        val systembruker = call.systembruker(getSystemBrukerMapper()) as? Systembruker ?: return@post
        call.withBody<SøknadDTO> { søknadDTO ->
            logger.debug { "Deserialisert søknad OK med id ${søknadDTO.søknadId}" }
            krevHentEllerOpprettSakRollen(systembruker)
            krevLagreSoknadRollen(systembruker)
            krevTillatteBarn((søknadDTO.barnetilleggPdl + søknadDTO.barnetilleggManuelle).map { it.fnr }, tillaterIdent)
            val sak = sakService.hentForSaksnummer(
                Saksnummer(
                    søknadDTO.saksnummer,
                ),
            )
            val internTiltaksdeltakelsesId = tiltaksdeltakerRepo.hentEllerLagre(
                eksternId = søknadDTO.tiltak.id,
                tiltakskode = søknadDTO.tiltak.typeKode,
                sakId = sak.id,
            )

            // Oppretter søknad og lagrer den med kobling til angitt sak
            søknadService.nySøknad(
                søknad = SøknadDTOMapper.mapDigitalsøknad(
                    dto = søknadDTO,
                    sak = sak,
                    internTiltaksdeltakelsesId = internTiltaksdeltakelsesId,
                    clock = clock,
                ),
            )
            call.respondText(text = "OK", status = HttpStatusCode.OK)
        }
    }
}
