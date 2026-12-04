package no.nav.tiltakspenger.saksbehandling.saksbehandler

import arrow.core.Either
import arrow.core.right
import no.nav.tiltakspenger.saksbehandling.infra.setup.AUTOMATISK_SAKSBEHANDLER_ID
import no.nav.tiltakspenger.saksbehandling.infra.setup.AUTOMATISK_SAKSBEHANDLER_NAVN
import java.util.concurrent.ConcurrentHashMap

/**
 * Slår opp navn per navIdent, slik Microsoft Graph gjør.
 * Den automatiske saksbehandleren får samme navn som i [no.nav.tiltakspenger.saksbehandling.saksbehandler.infra.MicrosoftGraphApiClient].
 * Graph gir feil for en ukjent navIdent, men her får den et navn med identen, slik at brevene kan genereres uten at alle identer er lagt inn på forhånd.
 */
class FakeNavIdentClient(
    navn: Map<String, String> = emptyMap(),
) : NavIdentClient {
    private val navn = ConcurrentHashMap(navn)

    fun leggTilNavn(navIdent: String, navn: String) {
        this.navn[navIdent] = navn
    }

    override suspend fun hentNavnForNavIdent(navIdent: String): Either<KanIkkeHenteNavnForNavIdent, String> {
        if (navIdent == AUTOMATISK_SAKSBEHANDLER_ID) {
            return AUTOMATISK_SAKSBEHANDLER_NAVN.right()
        }
        return (navn[navIdent] ?: "Saksbehandler $navIdent").right()
    }
}
