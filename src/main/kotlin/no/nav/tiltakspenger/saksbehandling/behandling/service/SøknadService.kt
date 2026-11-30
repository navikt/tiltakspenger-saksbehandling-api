package no.nav.tiltakspenger.saksbehandling.behandling.service

import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.tiltakspenger.libs.persistering.domene.SessionFactory
import no.nav.tiltakspenger.libs.persistering.domene.TransactionContext
import no.nav.tiltakspenger.saksbehandling.behandling.domene.SøknadRepo
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Søknadsbehandling
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.søknad.domene.Søknad

class SøknadService(
    private val søknadRepo: SøknadRepo,
    private val sessionFactory: SessionFactory,
    private val sakService: SakService,
) {
    private val log = KotlinLogging.logger {}

    /**
     * Skal kun brukes til digitale søknader.
     */
    fun nySøknad(søknad: Søknad) {
        sessionFactory.withTransactionContext { tx ->
            søknadRepo.lagre(søknad, tx)
            sakService.markerSkalSendesTilMeldekortApi(
                sakId = søknad.sakId,
                sessionContext = tx,
            )
        }
        log.info { "Lagret søknad med id ${søknad.id}" }
    }

    /**
     * En søknad avbrytes alltid gjennom en søknadsbehandling, så funksjonen tar den avbrutte behandlingen og ikke en løs søknad.
     * Søknaden lagres i samme transaksjon som behandlingen.
     */
    fun lagreAvbruttSøknad(avbruttBehandling: Søknadsbehandling, tx: TransactionContext) {
        søknadRepo.lagreAvbruttSøknad(avbruttBehandling, tx)
    }

    fun lagreGjenåpnetSøknad(søknad: Søknad, tx: TransactionContext) {
        søknadRepo.lagreGjenåpnetSøknad(søknad, tx)
    }
}
