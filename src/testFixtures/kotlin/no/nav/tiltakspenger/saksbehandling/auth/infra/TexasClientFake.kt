package no.nav.tiltakspenger.saksbehandling.auth.infra

import no.nav.tiltakspenger.libs.common.Bruker
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.saksbehandling.felles.Systembruker
import no.nav.tiltakspenger.saksbehandling.felles.Systembrukerrolle
import java.time.Clock

/**
 * Felles Texas-fake fra libs, utvidet med oppslag på appens egne brukertyper.
 * Gjør saksbehandlerroller om til gruppe-ID-er og systembrukerroller om til rollenavnene appen forventer i tokenet.
 */
open class TexasClientFake(
    clock: Clock,
) : no.nav.tiltakspenger.libs.texas.client.TexasClientFake(clock) {

    /** Andre brukertyper enn saksbehandler og systembruker legges ikke til, så tokenet gir et inaktivt svar. */
    fun leggTilBruker(token: String, bruker: Bruker<*, *>) {
        when (bruker) {
            is Saksbehandler -> leggTilSaksbehandler(
                token = token,
                navIdent = bruker.navIdent,
                epost = bruker.epost,
                grupper = grupper(bruker),
                klientnavn = bruker.klientnavn,
                klientId = bruker.klientId,
            )

            is Systembruker -> leggTilSystembruker(
                token = token,
                roller = roller(bruker),
                klientnavn = bruker.klientnavn,
                klientId = bruker.klientId,
            )

            else -> Unit
        }
    }

    private fun grupper(saksbehandler: Saksbehandler): List<String> {
        val alleRoller = autoriserteBrukerroller()
        return saksbehandler.roller.mapNotNull { rolle ->
            alleRoller.firstOrNull { it.name == rolle }?.objectId
        }
    }

    private fun roller(systembruker: Systembruker): List<String> {
        return systembruker.roller.value.map { rolle ->
            when (rolle) {
                Systembrukerrolle.HENT_ELLER_OPPRETT_SAK -> "hent_eller_opprett_sak"
                Systembrukerrolle.LAGRE_MELDEKORT -> "lagre_meldekort"
                Systembrukerrolle.LAGRE_SOKNAD -> "lagre_soknad"
            }
        }
    }

    companion object {
        const val LOKAL_FRONTEND_TOKEN_BRUKER_1 = "TokenMcTokenface"
        const val LOKAL_FRONTEND_TOKEN_BRUKER_2 = "TokenMcTokenface2"
        const val LOKAL_FRONTEND_TOKEN_VEILEDER = "Veileder"
        const val LOKAL_FRONTEND_TOKEN_UTVIKLER = "Utvikler"
        const val LOKAL_SYSTEMBRUKER_TOKEN = "systemtoken-for-tiltakspenger-saksbehandling-api"
    }
}
