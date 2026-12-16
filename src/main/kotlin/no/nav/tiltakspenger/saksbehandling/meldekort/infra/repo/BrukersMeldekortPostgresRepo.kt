package no.nav.tiltakspenger.saksbehandling.meldekort.infra.repo

import kotliquery.Row
import kotliquery.Session
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeId
import no.nav.tiltakspenger.libs.persistering.domene.SessionContext
import no.nav.tiltakspenger.libs.persistering.infra.PostgresSessionFactory
import no.nav.tiltakspenger.libs.persistering.infra.sqlQuery
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Prioritering
import no.nav.tiltakspenger.saksbehandling.felles.Forsøkshistorikk
import no.nav.tiltakspenger.saksbehandling.infra.repo.dto.toDbJson
import no.nav.tiltakspenger.saksbehandling.infra.repo.dto.toForsøkshistorikk
import no.nav.tiltakspenger.saksbehandling.journalføring.JournalpostId
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.BrukersMeldekortRepo
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.brukersmeldekort.BrukersMeldekort
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortBehandletAutomatiskStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.repo.dbjson.tilDb
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.repo.dbjson.tilMeldekortBehandletAutomatiskStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.repo.dbjson.toDbJson
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.repo.dbjson.toMeldekortDager
import java.time.LocalDateTime

class BrukersMeldekortPostgresRepo(
    private val sessionFactory: PostgresSessionFactory,
) : BrukersMeldekortRepo {

    /** Lagrer ikke [BrukersMeldekort.prioritering], siden et nytt meldekort aldri er prioritert. */
    override fun lagre(
        brukersMeldekort: BrukersMeldekort,
        sessionContext: SessionContext?,
    ) {
        sessionFactory.withSession(sessionContext) { session ->
            session.run(
                sqlQuery(
                    """
                    insert into meldekort_bruker (
                        id,
                        meldeperiode_id,
                        meldeperiode_kjede_id,
                        meldeperiode_versjon,
                        sak_id,
                        mottatt,
                        dager,
                        journalpost_id,
                        behandles_automatisk,
                        behandlet_automatisk_status,
                        behandlet_automatisk_metadata
                    ) values (
                        :id,
                        :meldeperiode_id,
                        (SELECT kjede_id FROM meldeperiode WHERE id = :meldeperiode_id),
                        (SELECT versjon FROM meldeperiode WHERE id = :meldeperiode_id),
                        :sak_id,
                        :mottatt,
                        :dager::jsonb,
                        :journalpost_id,
                        :behandles_automatisk,
                        :behandlet_automatisk_status,
                        :behandlet_automatisk_metadata::jsonb
                    )
                    """,
                    "id" to brukersMeldekort.id.toString(),
                    "meldeperiode_id" to brukersMeldekort.meldeperiodeId.toString(),
                    "sak_id" to brukersMeldekort.sakId.toString(),
                    "mottatt" to brukersMeldekort.mottatt,
                    "dager" to brukersMeldekort.dager.toDbJson(),
                    "journalpost_id" to brukersMeldekort.journalpostId.toString(),
                    "behandles_automatisk" to brukersMeldekort.behandlesAutomatisk,
                    "behandlet_automatisk_status" to brukersMeldekort.behandletAutomatiskStatus.tilDb(),
                    "behandlet_automatisk_metadata" to brukersMeldekort.behandletAutomatiskForsøkshistorikk.toDbJson(),
                ).asUpdate,
            )
        }
    }

    override fun hentForMeldekortId(meldekortId: MeldekortId, sessionContext: SessionContext?): BrukersMeldekort? {
        return sessionFactory.withSession(sessionContext) { session ->
            hentForMeldekortId(meldekortId, session)
        }
    }

    override fun hentMeldekortSomSkalBehandlesAutomatisk(
        nå: LocalDateTime,
        limit: Int,
        sessionContext: SessionContext?,
    ): List<BrukersMeldekort> {
        return sessionFactory.withSession(sessionContext) { session ->
            session.run(
                sqlQuery(
                    // Ventefilteret må ligge utenfor `distinct on`, ellers slipper en senere kjede forbi et meldekort som venter på neste forsøk.
                    // Den indre `order by` velger meldekortet per sak, mens den ytre gir køen rekkefølge på tvers av saker: eldst mottatt først.
                    """
                    select mk.*
                    from (
                        select distinct on (mk.sak_id)
                            mk.*
                        from meldekort_bruker mk
                        where mk.behandles_automatisk is true
                        and not exists (
                            select 1
                            from utbetaling u
                            where u.sak_id = mk.sak_id
                            and (u.status is null or u.status not in ('OK', 'OK_UTEN_UTBETALING'))
                        )
                        order by mk.sak_id, mk.meldeperiode_kjede_id, mk.mottatt desc
                    ) mk
                    where mk.behandlet_automatisk_metadata ->> 'forrigeForsøk' is null
                    or (mk.behandlet_automatisk_metadata ->> 'nesteForsøk')::timestamp <= :na
                    order by mk.mottatt, mk.sak_id
                    limit :limit;
                    """,
                    "na" to nå,
                    "limit" to limit,
                ).map { row -> fromRow(row, session) }.asList,
            )
        }
    }

    override fun oppdaterAutomatiskBehandletStatus(
        meldekortId: MeldekortId,
        status: MeldekortBehandletAutomatiskStatus,
        behandlesAutomatisk: Boolean,
        metadata: Forsøkshistorikk,
        prioritering: Prioritering?,
        sessionContext: SessionContext?,
    ) {
        sessionFactory.withSession(sessionContext) { session ->
            session.run(
                sqlQuery(
                    """
                    update meldekort_bruker set
                        behandlet_automatisk_status = :behandlet_automatisk_status,
                        behandles_automatisk = :behandles_automatisk,
                        behandlet_automatisk_metadata = :behandlet_automatisk_metadata::jsonb,
                        prioritering_begrunnelse = :prioritering_begrunnelse
                    where id = :id
                    """,
                    "id" to meldekortId.toString(),
                    "behandlet_automatisk_status" to status.tilDb(),
                    "behandles_automatisk" to behandlesAutomatisk,
                    "behandlet_automatisk_metadata" to metadata.toDbJson(),
                    "prioritering_begrunnelse" to prioritering?.begrunnelse?.verdi,
                ).asUpdate,
            )
        }
    }

    override fun markerSomAutomatiskBehandlet(
        meldekortId: MeldekortId,
        metadata: Forsøkshistorikk,
        sessionContext: SessionContext?,
    ) {
        sessionFactory.withSession(sessionContext) { session ->
            session.run(
                sqlQuery(
                    """
                    update meldekort_bruker set
                        behandlet_automatisk_status = 'BEHANDLET',
                        behandles_automatisk = false,
                        behandlet_automatisk_metadata = :behandlet_automatisk_metadata::jsonb
                    where id = :id
                    """,
                    "id" to meldekortId.toString(),
                    "behandlet_automatisk_metadata" to metadata.toDbJson(),
                ).asUpdate,
            )
        }
    }

    override fun markerSomBehandlet(
        meldekortbehandling: Meldekortbehandling,
        sessionContext: SessionContext?,
    ) {
        val meldekortIder = meldekortbehandling.meldeperioder?.brukersMeldekort.orEmpty().map { it.id.toString() }
        sessionFactory.withSession(sessionContext) { session ->
            val antallMarkert = session.run(
                sqlQuery(
                    """
                    update meldekort_bruker set
                        behandling_id = :behandling_id
                    where id = any(:ider) and behandling_id is null
                    """,
                    "behandling_id" to meldekortbehandling.id.toString(),
                    "ider" to meldekortIder.toTypedArray(),
                ).asUpdate,
            )
            check(antallMarkert == meldekortIder.size) {
                "Kunne ikke markere brukers meldekort som behandlet av ${meldekortbehandling.id}, siden bare $antallMarkert av ${meldekortIder.size} var ubehandlet. sakId: ${meldekortbehandling.sakId}, meldekort: $meldekortIder"
            }
        }
    }

    companion object {
        fun hentForSakId(
            sakId: SakId,
            session: Session,
        ): List<BrukersMeldekort> {
            return session.run(
                sqlQuery(
                    """
                    select m.*
                        from meldekort_bruker m 
                    where m.sak_id = :sak_id
                    """,
                    "sak_id" to sakId.toString(),
                ).map { row -> fromRow(row, session) }.asList,
            )
        }

        fun hentForMeldekortId(
            meldekortId: MeldekortId,
            session: Session,
        ): BrukersMeldekort? {
            return session.run(
                sqlQuery(
                    """
                    select m.*
                        from meldekort_bruker m 
                    where m.id = :id
                    """,
                    "id" to meldekortId.toString(),
                ).map { row -> fromRow(row, session) }.asSingle,
            )
        }

        private fun fromRow(
            row: Row,
            session: Session,
        ): BrukersMeldekort {
            return BrukersMeldekort(
                id = MeldekortId.fromString(row.string("id")),
                mottatt = row.localDateTime("mottatt"),
                meldeperiode = MeldeperiodePostgresRepo.hentForMeldeperiodeId(
                    MeldeperiodeId.fromString(row.string("meldeperiode_id")),
                    session,
                )!!,
                sakId = SakId.fromString(row.string("sak_id")),
                dager = row.string("dager").toMeldekortDager(),
                journalpostId = JournalpostId(row.string("journalpost_id")),
                behandlesAutomatisk = row.boolean("behandles_automatisk"),
                behandletAutomatiskStatus = row.string("behandlet_automatisk_status")
                    .tilMeldekortBehandletAutomatiskStatus(),
                behandletAutomatiskForsøkshistorikk = row.string("behandlet_automatisk_metadata")
                    .toForsøkshistorikk(),
                prioritering = row.stringOrNull("prioritering_begrunnelse")?.let { Prioritering.create(it) },
                behandlingId = row.stringOrNull("behandling_id")?.let { MeldekortId.fromString(it) },
            )
        }
    }
}
