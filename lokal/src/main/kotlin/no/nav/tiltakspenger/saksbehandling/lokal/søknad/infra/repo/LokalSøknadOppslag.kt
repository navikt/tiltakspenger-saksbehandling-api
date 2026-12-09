package no.nav.tiltakspenger.saksbehandling.lokal.søknad.infra.repo

import no.nav.tiltakspenger.libs.common.SøknadId
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.persistering.infra.PostgresSessionFactory
import no.nav.tiltakspenger.libs.persistering.infra.sqlQuery
import no.nav.tiltakspenger.saksbehandling.søknad.domene.Søknad
import no.nav.tiltakspenger.saksbehandling.søknad.infra.repo.SøknadDAO
import no.nav.tiltakspenger.saksbehandling.søknad.infra.repo.SøknadDAO.toSøknad

/**
 * Oppslag mot søknadstabellene som kun lokal kjøring trenger.
 * Prodkoden leser søknader gjennom sak-aggregatet; dette oppslaget finnes for lokal infrastruktur som slår opp på fnr uten en sak i hånda.
 * Session-telleren skrus av fordi søknadsoppslaget i [no.nav.tiltakspenger.saksbehandling.lokal.tiltaksdeltakelse.infra.http.TiltaksdeltakelseFakeLokalKlient] kalles med en åpen sesjon i lokal kjøring.
 *
 * Mappingen gjenbrukes fra [SøknadDAO] — den brukes av prodspørringene og skal ikke dupliseres her.
 */
class LokalSøknadOppslag(
    private val sessionFactory: PostgresSessionFactory,
) {
    fun hentSøknadForSøknadId(søknadId: SøknadId): Søknad? =
        sessionFactory.withSession(disableSessionCounter = true) { session ->
            SøknadDAO.hentForSøknadId(søknadId, session)
        }

    fun hentSøknaderForFnr(fnr: Fnr): List<Søknad> =
        sessionFactory.withSession(disableSessionCounter = true) { session ->
            session.run(
                sqlQuery(
                    """
                        select *
                        from søknad s
                        join sak on sak.id = s.sak_id where sak.fnr = :fnr
                    """.trimIndent(),
                    "fnr" to fnr.verdi,
                ).map { row -> row.toSøknad(session) }.asList,
            )
        }
}
