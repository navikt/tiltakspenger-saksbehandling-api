package no.nav.tiltakspenger.saksbehandling.søknad.infra.repo

import kotliquery.Session
import kotliquery.TransactionalSession
import kotliquery.queryOf
import no.nav.tiltakspenger.libs.common.SøknadId
import no.nav.tiltakspenger.libs.persistering.infra.sqlQuery
import no.nav.tiltakspenger.saksbehandling.søknad.domene.Søknad
import no.nav.tiltakspenger.saksbehandling.søknad.domene.Søknadstype

/**
 * Engangsrepo for [no.nav.tiltakspenger.saksbehandling.søknad.infra.jobb.ReverserAvbruttSøknadUtenBehandlingJobb].
 * En søknad avbrytes alltid gjennom en søknadsbehandling, men tidlig i prod ble en søknad avbrutt uten behandling.
 * TODO: Slett sammen med jobben når søknadene er reversert og avbrutt på nytt gjennom en behandling.
 */
object AvbruttSøknadUtenBehandlingPostgresRepo {

    /** Digitale søknader som er avbrutt, men som ikke har noen behandling. */
    fun hentAvbrutteSøknaderUtenBehandling(session: Session): List<Søknad> =
        session.run(
            sqlQuery(
                """
                    select s.id
                    from søknad s
                    where s.avbrutt <> '[]'::jsonb
                      and s.soknadstype = :digital
                      and not exists (select 1 from behandling b where b.soknad_id = s.id)
                    order by s.opprettet
                """.trimIndent(),
                "digital" to Søknadstype.DIGITAL.toDbValue(),
            ).map { row -> SøknadId.fromString(row.string("id")) }.asList,
        ).map { SøknadDAO.hentForSøknadId(it, session)!! }

    /**
     * Lagrer en kopi av søknaden uten avbruddet.
     * Telleren for hendelser sendt til søknad-api nullstilles, slik at et nytt avbrudd sendes på nytt.
     * Oppdateringen gjelder bare søknader som fortsatt ikke har en behandling.
     */
    fun lagreSøknadUtenAvbrudd(søknad: Søknad, txSession: TransactionalSession) {
        require(søknad.avbrutt.isEmpty()) { "Søknaden ${søknad.id} har fortsatt avbrudd" }
        val oppdaterteRader = txSession.run(
            queryOf(
                """
                    update søknad
                    set avbrutt = :avbrutt::jsonb,
                        hendelser_sendt_til_soknad_api = 0
                    where id = :id
                      and not exists (select 1 from behandling b where b.soknad_id = søknad.id)
                """.trimIndent(),
                mapOf(
                    "avbrutt" to søknad.avbrutt.toDbJson(),
                    "id" to søknad.id.toString(),
                ),
            ).asUpdate,
        )
        check(oppdaterteRader == 1) { "Kunne ikke fjerne avbruddet fra søknaden ${søknad.id}" }
    }
}
