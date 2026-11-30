package no.nav.tiltakspenger.saksbehandling.meldekort.infra.repo

import kotliquery.Row
import kotliquery.Session
import kotliquery.queryOf
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.personopplysning.Navkontor
import no.nav.tiltakspenger.libs.persistering.domene.SessionContext
import no.nav.tiltakspenger.libs.persistering.domene.TransactionContext
import no.nav.tiltakspenger.libs.persistering.infra.PostgresSessionFactory
import no.nav.tiltakspenger.libs.persistering.infra.sqlQuery
import no.nav.tiltakspenger.saksbehandling.behandling.domene.FritekstTilVedtaksbrev
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Prioritering
import no.nav.tiltakspenger.saksbehandling.behandling.infra.repo.attesteringer.toAttesteringer
import no.nav.tiltakspenger.saksbehandling.behandling.infra.repo.attesteringer.toDbJson
import no.nav.tiltakspenger.saksbehandling.beregning.infra.repo.tilBeregningFraMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.beregning.infra.repo.tilBeregningerDbJsonString
import no.nav.tiltakspenger.saksbehandling.beregning.infra.repo.tilMeldekortbehandlingUtbetalingskontroll
import no.nav.tiltakspenger.saksbehandling.beregning.infra.repo.tilUtbetalingskontrollDbJson
import no.nav.tiltakspenger.saksbehandling.felles.Begrunnelse
import no.nav.tiltakspenger.saksbehandling.felles.toAttesteringer
import no.nav.tiltakspenger.saksbehandling.infra.repo.dto.toAvbrutt
import no.nav.tiltakspenger.saksbehandling.infra.repo.dto.toDbJson
import no.nav.tiltakspenger.saksbehandling.infra.repo.dto.ventestatus
import no.nav.tiltakspenger.saksbehandling.klage.domene.KlagebehandlingId
import no.nav.tiltakspenger.saksbehandling.klage.infra.repo.KlagebehandlingPostgresRepo
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortbehandlingRepo
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortBehandletAutomatisk
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortUnderBehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortbehandlingAvbrutt
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortbehandlingManuell
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortbehandlingStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldekortbehandlinger
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.repo.dbjson.tilDbJson
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.repo.dbjson.tilMeldeperiodebehandlinger
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.repo.dbjson.toDb
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.repo.dbjson.toMeldekortbehandlingStatus
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.SimuleringMedMetadata
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.repo.toDbJson
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.repo.toSimuleringFraDbJson
import java.time.LocalDateTime

class MeldekortbehandlingPostgresRepo(
    private val sessionFactory: PostgresSessionFactory,
) : MeldekortbehandlingRepo {
    /**
     * En nyopprettet meldekortbehandling har hverken begrunnelse, avbrutt eller utbetalingskontroll.
     * `begrunnelse` og `avbrutt` eies av [oppdater], som oppdater- og avbryt-flytene går gjennom.
     * `utbetalingskontroll` settes først når behandlingen sendes til beslutter, og eies derfor også av [oppdater].
     * Kolonnene utelates derfor her.
     */
    override fun lagre(
        meldekortbehandling: Meldekortbehandling,
        simuleringMedMetadata: SimuleringMedMetadata?,
        transactionContext: TransactionContext?,
    ) {
        sessionFactory.withTransaction(transactionContext) { tx ->
            tx.run(
                sqlQuery(
                    """
                    insert into meldekortbehandling (
                        id,
                        sak_id,
                        opprettet,
                        meldeperioder,
                        beregninger,
                        simulering,
                        simulering_metadata,
                        saksbehandler,
                        beslutter,
                        status,
                        navkontor,
                        iverksatt_tidspunkt,
                        sendt_til_beslutning,
                        navkontor_navn,
                        attesteringer,
                        ventestatus,
                        sist_endret,
                        skal_journalfore_vedtaksbrev,
                        skal_distribuere_vedtaksbrev,
                        skal_journalfore_notat,
                        beslutter_endringer,
                        prioritering_begrunnelse,
                        klagebehandling_id,
                        er_akkumulator
                    ) values (
                        :id,
                        :sak_id,
                        :opprettet,
                        :meldeperioder::jsonb,
                        :beregninger::jsonb,
                        :simulering::jsonb,
                        :simulering_metadata,
                        :saksbehandler,
                        :beslutter,
                        :status,
                        :navkontor,
                        :iverksatt_tidspunkt,
                        :sendt_til_beslutning,
                        :navkontor_navn,
                        :attesteringer::jsonb,
                        :ventestatus::jsonb,
                        :sist_endret,
                        :skal_journalfore_vedtaksbrev,
                        :skal_distribuere_vedtaksbrev,
                        :skal_journalfore_notat,
                        :beslutter_endringer::jsonb,
                        :prioritering_begrunnelse,
                        :klagebehandling_id,
                        :er_akkumulator
                    )
                    """,
                    "id" to meldekortbehandling.id.toString(),
                    "sak_id" to meldekortbehandling.sakId.toString(),
                    "opprettet" to meldekortbehandling.opprettet,
                    "meldeperioder" to meldekortbehandling.meldeperioder.tilDbJson(),
                    "beregninger" to meldekortbehandling.beregning?.tilBeregningerDbJsonString(),
                    "simulering" to simuleringMedMetadata?.toDbJson(),
                    // den er ferdig serialisert
                    "simulering_metadata" to simuleringMedMetadata?.originalResponseBody,
                    "saksbehandler" to meldekortbehandling.saksbehandler,
                    "beslutter" to meldekortbehandling.beslutter,
                    "status" to meldekortbehandling.status.toDb(),
                    "navkontor" to meldekortbehandling.navkontor.kontornummer,
                    "iverksatt_tidspunkt" to meldekortbehandling.iverksattTidspunkt,
                    "sendt_til_beslutning" to meldekortbehandling.sendtTilBeslutning,
                    "navkontor_navn" to meldekortbehandling.navkontor.kontornavn,
                    "attesteringer" to meldekortbehandling.attesteringer.toDbJson(),
                    "ventestatus" to meldekortbehandling.ventestatus.toDbJson(),
                    "sist_endret" to meldekortbehandling.sistEndret,
                    "skal_journalfore_vedtaksbrev" to meldekortbehandling.skalJournalføreVedtaksbrev,
                    "skal_distribuere_vedtaksbrev" to meldekortbehandling.skalDistribuereVedtaksbrev,
                    "skal_journalfore_notat" to meldekortbehandling.skalJournalføreNotat,
                    "beslutter_endringer" to meldekortbehandling.beslutterEndringer.toDbJson(),
                    "prioritering_begrunnelse" to meldekortbehandling.prioritering?.begrunnelse?.verdi,
                    "klagebehandling_id" to meldekortbehandling.klagebehandling?.let { it.id.toString() },
                    "er_akkumulator" to meldekortbehandling.erAkkumulator,
                ).asUpdate,
            )
            meldekortbehandling.klagebehandling?.let {
                KlagebehandlingPostgresRepo.lagreKlagebehandling(it, tx)
            }
        }
    }

    override fun oppdater(
        meldekortbehandling: Meldekortbehandling,
        transactionContext: TransactionContext?,
    ) {
        sessionFactory.withTransaction(transactionContext) { tx ->
            tx.run(
                sqlQuery(
                    """
                    $OPPDATER_MELDEKORTBEHANDLING
                    where id = :id
                    """,
                    "id" to meldekortbehandling.id.toString(),
                    "meldeperioder" to meldekortbehandling.meldeperioder.tilDbJson(),
                    "beregninger" to meldekortbehandling.beregning?.tilBeregningerDbJsonString(),
                    "saksbehandler" to meldekortbehandling.saksbehandler,
                    "beslutter" to meldekortbehandling.beslutter,
                    "status" to meldekortbehandling.status.toDb(),
                    "navkontor" to meldekortbehandling.navkontor.kontornummer,
                    "iverksatt_tidspunkt" to meldekortbehandling.iverksattTidspunkt,
                    "sendt_til_beslutning" to meldekortbehandling.sendtTilBeslutning,
                    "begrunnelse" to meldekortbehandling.begrunnelse?.verdi,
                    "attesteringer" to meldekortbehandling.attesteringer.toDbJson(),
                    "avbrutt" to meldekortbehandling.avbrutt?.toDbJson(),
                    "ventestatus" to meldekortbehandling.ventestatus.toDbJson(),
                    "sist_endret" to meldekortbehandling.sistEndret,
                    "klagebehandling_id" to meldekortbehandling.klagebehandling?.let { it.id.toString() },
                    "utbetalingskontroll" to meldekortbehandling.utbetalingskontroll?.tilUtbetalingskontrollDbJson(),
                    "skal_journalfore_vedtaksbrev" to meldekortbehandling.skalJournalføreVedtaksbrev,
                    "skal_distribuere_vedtaksbrev" to meldekortbehandling.skalDistribuereVedtaksbrev,
                    "skal_journalfore_notat" to meldekortbehandling.skalJournalføreNotat,
                    "beslutter_endringer" to meldekortbehandling.beslutterEndringer.toDbJson(),
                ).asUpdate,
            )
            meldekortbehandling.klagebehandling?.let {
                KlagebehandlingPostgresRepo.lagreKlagebehandling(it, tx)
            }
        }
    }

    /**
     * Avbrutt-markeringen skrives ikke her — behandlingene i denne skrivestien er alltid åpne.
     * Avbrytelse lagres av oppdateringsvarianten uten simulering.
     */
    override fun oppdater(
        meldekortbehandling: Meldekortbehandling,
        simuleringMedMetadata: SimuleringMedMetadata?,
        transactionContext: TransactionContext?,
    ) {
        sessionFactory.withTransaction(transactionContext) { tx ->
            // let-formen er bevisst: kjeden `x?.f()?.g()` kompilerer til en ekstra null-sjekk som aldri kan slå til, og den ville stått som en permanent udekket gren i grendekningsgaten.
            @Suppress("SimpleRedundantLet")
            tx.run(
                sqlQuery(
                    """
                    update meldekortbehandling set
                        meldeperioder = :meldeperioder::jsonb,
                        beregninger = :beregninger::jsonb,
                        simulering = :simulering::jsonb,
                        simulering_metadata = :simulering_metadata,
                        saksbehandler = :saksbehandler,
                        beslutter = :beslutter,
                        status = :status,
                        navkontor = :navkontor,
                        iverksatt_tidspunkt = :iverksatt_tidspunkt,
                        sendt_til_beslutning = :sendt_til_beslutning,
                        begrunnelse = :begrunnelse,
                        attesteringer = :attesteringer::jsonb,
                        ventestatus = :ventestatus::jsonb,
                        sist_endret = :sist_endret,
                        utbetalingskontroll = :utbetalingskontroll::jsonb,
                        tekst_til_vedtaksbrev = :tekst_til_vedtaksbrev,
                        skal_journalfore_vedtaksbrev = :skal_journalfore_vedtaksbrev,
                        skal_distribuere_vedtaksbrev = :skal_distribuere_vedtaksbrev,
                        skal_journalfore_notat = :skal_journalfore_notat,
                        beslutter_endringer = :beslutter_endringer::jsonb,
                        prioritering_begrunnelse = :prioritering_begrunnelse,
                        klagebehandling_id = :klagebehandling_id
                    where id = :id
                    """,
                    "id" to meldekortbehandling.id.toString(),
                    "meldeperioder" to meldekortbehandling.meldeperioder.tilDbJson(),
                    "beregninger" to meldekortbehandling.beregning?.tilBeregningerDbJsonString(),
                    "simulering" to simuleringMedMetadata?.toDbJson(),
                    "simulering_metadata" to simuleringMedMetadata?.originalResponseBody,
                    "saksbehandler" to meldekortbehandling.saksbehandler,
                    "beslutter" to meldekortbehandling.beslutter,
                    "status" to meldekortbehandling.status.toDb(),
                    "navkontor" to meldekortbehandling.navkontor.kontornummer,
                    "iverksatt_tidspunkt" to meldekortbehandling.iverksattTidspunkt,
                    "sendt_til_beslutning" to meldekortbehandling.sendtTilBeslutning,
                    "begrunnelse" to meldekortbehandling.begrunnelse?.verdi,
                    "attesteringer" to meldekortbehandling.attesteringer.toDbJson(),
                    "ventestatus" to meldekortbehandling.ventestatus.toDbJson(),
                    "sist_endret" to meldekortbehandling.sistEndret,
                    "utbetalingskontroll" to meldekortbehandling.utbetalingskontroll?.tilUtbetalingskontrollDbJson(),
                    "tekst_til_vedtaksbrev" to meldekortbehandling.fritekstTilVedtaksbrev?.verdi,
                    "skal_journalfore_vedtaksbrev" to meldekortbehandling.skalJournalføreVedtaksbrev,
                    "skal_distribuere_vedtaksbrev" to meldekortbehandling.skalDistribuereVedtaksbrev,
                    "skal_journalfore_notat" to meldekortbehandling.skalJournalføreNotat,
                    "beslutter_endringer" to meldekortbehandling.beslutterEndringer.toDbJson(),
                    "prioritering_begrunnelse" to meldekortbehandling.prioritering?.begrunnelse?.verdi,
                    "klagebehandling_id" to meldekortbehandling.klagebehandling?.let { it.id.toString() },
                ).asUpdate,
            )
            meldekortbehandling.klagebehandling?.let {
                KlagebehandlingPostgresRepo.lagreKlagebehandling(it, tx)
            }
        }
    }

    override fun hentForSakId(
        sakId: SakId,
        sessionContext: SessionContext?,
    ): Meldekortbehandlinger? {
        return sessionFactory.withSession(sessionContext) { session ->
            hentForSakId(sakId, session)
        }
    }

    override fun hent(meldekortId: MeldekortId, sessionContext: SessionContext?): Meldekortbehandling? {
        return sessionFactory.withSession(sessionContext) { session ->
            hentForMeldekortId(meldekortId, session)
        }
    }

    override fun overtaSaksbehandler(
        meldekortbehandling: Meldekortbehandling,
        nåværendeSaksbehandler: String,
        transactionContext: TransactionContext?,
    ): Boolean {
        return sessionFactory.withTransaction(transactionContext) { tx ->
            meldekortbehandling.klagebehandling?.also {
                KlagebehandlingPostgresRepo.overtaBehandling(it, nåværendeSaksbehandler, tx)
            }
            tx.run(
                sqlQuery(
                    """
                    update meldekortbehandling set
                        saksbehandler = :nySaksbehandler,
                        beslutter = CASE WHEN beslutter = :nySaksbehandler THEN null ELSE beslutter END,
                        sist_endret = :sist_endret
                    where id = :id and saksbehandler = :lagretSaksbehandler
                    """,
                    "id" to meldekortbehandling.id.toString(),
                    "nySaksbehandler" to meldekortbehandling.saksbehandler,
                    "lagretSaksbehandler" to nåværendeSaksbehandler,
                    "sist_endret" to meldekortbehandling.sistEndret,
                ).asUpdate,
            ) > 0
        }
    }

    override fun overtaBeslutter(
        meldekortId: MeldekortId,
        nyBeslutter: Saksbehandler,
        nåværendeBeslutter: String,
        sistEndret: LocalDateTime,
        sessionContext: SessionContext?,
    ): Boolean {
        return sessionFactory.withSession(sessionContext) { sx ->
            sx.run(
                queryOf(
                    """update meldekortbehandling set beslutter = :nyBeslutter, sist_endret = :sist_endret where id = :id and beslutter = :lagretBeslutter""",
                    mapOf(
                        "id" to meldekortId.toString(),
                        "nyBeslutter" to nyBeslutter.navIdent,
                        "lagretBeslutter" to nåværendeBeslutter,
                        "sist_endret" to sistEndret,
                    ),
                ).asUpdate,
            ) > 0
        }
    }

    override fun taBehandlingSaksbehandler(
        meldekortbehandling: Meldekortbehandling,
        transactionContext: TransactionContext?,
    ): Boolean {
        return sessionFactory.withTransaction(transactionContext) { tx ->
            meldekortbehandling.klagebehandling?.also {
                KlagebehandlingPostgresRepo.taBehandling(it, tx)
            }
            tx.run(
                sqlQuery(
                    """
                    update meldekortbehandling set
                        saksbehandler = :saksbehandler,
                        status = :status,
                        beslutter = CASE WHEN beslutter = :saksbehandler THEN null ELSE beslutter END,
                        sist_endret = :sist_endret
                    where id = :id and saksbehandler is null
                    """,
                    "id" to meldekortbehandling.id.toString(),
                    "saksbehandler" to meldekortbehandling.saksbehandler,
                    "status" to meldekortbehandling.status.toDb(),
                    "sist_endret" to meldekortbehandling.sistEndret,
                ).asUpdate,
            ) > 0
        }
    }

    override fun taBehandlingBeslutter(
        meldekortId: MeldekortId,
        beslutter: Saksbehandler,
        meldekortbehandlingStatus: MeldekortbehandlingStatus,
        sistEndret: LocalDateTime,
        sessionContext: SessionContext?,
    ): Boolean {
        return sessionFactory.withSession(sessionContext) { sx ->
            sx.run(
                sqlQuery(
                    """
                    update meldekortbehandling set
                        beslutter = :beslutter,
                        status = :status,
                        sist_endret = :sist_endret
                    where id = :id and beslutter is null
                    """,
                    "id" to meldekortId.toString(),
                    "beslutter" to beslutter.navIdent,
                    "status" to meldekortbehandlingStatus.toDb(),
                    "sist_endret" to sistEndret,
                ).asUpdate,
            ) > 0
        }
    }

    override fun leggTilbakeBehandlingSaksbehandler(
        meldekortbehandling: Meldekortbehandling,
        nåværendeSaksbehandler: Saksbehandler,
        transactionContext: TransactionContext?,
    ): Boolean {
        return sessionFactory.withTransaction(transactionContext) { tx ->
            meldekortbehandling.klagebehandling?.also {
                KlagebehandlingPostgresRepo.lagreKlagebehandling(it, tx)
            }
            tx.run(
                queryOf(
                    """update meldekortbehandling set saksbehandler = null, status = :status, sist_endret = :sist_endret where id = :id and saksbehandler = :lagretSaksbehandler""",
                    mapOf(
                        "id" to meldekortbehandling.id.toString(),
                        "lagretSaksbehandler" to nåværendeSaksbehandler.navIdent,
                        "status" to meldekortbehandling.status.toDb(),
                        "sist_endret" to meldekortbehandling.sistEndret,
                    ),
                ).asUpdate,
            ) > 0
        }
    }

    override fun leggTilbakeBehandlingBeslutter(
        meldekortId: MeldekortId,
        nåværendeBeslutter: Saksbehandler,
        meldekortbehandlingStatus: MeldekortbehandlingStatus,
        sistEndret: LocalDateTime,
        sessionContext: SessionContext?,
    ): Boolean {
        return sessionFactory.withSession(sessionContext) { sx ->
            sx.run(
                queryOf(
                    """update meldekortbehandling set beslutter = null, status = :status, sist_endret = :sist_endret where id = :id and beslutter = :lagretBeslutter""",
                    mapOf(
                        "id" to meldekortId.toString(),
                        "lagretBeslutter" to nåværendeBeslutter.navIdent,
                        "status" to meldekortbehandlingStatus.toDb(),
                        "sist_endret" to sistEndret,
                    ),
                ).asUpdate,
            ) > 0
        }
    }

    /**
     * Angrer sendingen til beslutning, men bare hvis raden fortsatt er den innsendingen som ble lastet.
     * [forventetSendtTilBeslutning] er tidspunktet fra den lastede meldekortbehandlingen og fungerer som versjonsnøkkel.
     * Uten den kunne en utdatert angring treffe en ny innsending etter underkjenning, siden status og saksbehandler da er de samme.
     *
     * @return true dersom meldekortbehandlingen ble angret, false dersom den ikke lenger var den samme innsendingen.
     */
    override fun angreBehandling(
        meldekortbehandling: Meldekortbehandling,
        forventetSendtTilBeslutning: LocalDateTime?,
        transactionContext: TransactionContext?,
    ): Boolean {
        return sessionFactory.withTransaction(transactionContext) { tx ->
            tx.run(
                sqlQuery(
                    """
                        update meldekortbehandling set
                            status = :status,
                            sist_endret = :sist_endret,
                            sendt_til_beslutning = null
                        where (status = 'KLAR_TIL_BESLUTNING' or status = 'UNDER_BESLUTNING') and id = :id and saksbehandler = :saksbehandler
                            and sendt_til_beslutning = :forventet_sendt_til_beslutning
                            and (ventestatus->'ventestatusHendelser'->-1->>'erSattPåVent') is distinct from 'true'
                    """,
                    "id" to meldekortbehandling.id.toString(),
                    "status" to meldekortbehandling.status.toDb(),
                    "sist_endret" to meldekortbehandling.sistEndret,
                    "saksbehandler" to meldekortbehandling.saksbehandler,
                    "forventet_sendt_til_beslutning" to forventetSendtTilBeslutning,
                ).asUpdate,
            ) > 0
        }
    }

    /**
     * Oppdaterer hele meldekortbehandlingen, men bare hvis raden i databasen fortsatt er `UNDER_BESLUTNING` med [utøvendeBeslutter] som beslutter.
     * Vakten sjekker tilstanden som er lagret, ikke statusen på [meldekortbehandling], som kan være endret av handlingen som lagres.
     * `sendt_til_beslutning` fungerer som versjonsnøkkel, siden beslutterens handlinger aldri endrer det.
     * Slik treffer ikke en utdatert skriving en ny innsending etter angring, selv om den nye innsendingen går rett til `UNDER_BESLUTNING` hos den samme beslutteren.
     * Brukes av beslutterens skrivinger, slik at de ikke overskriver en angring som saksbehandleren har gjort etter at behandlingen ble lastet.
     * Oppdaterer ikke simuleringen eller [SimuleringMedMetadata], på samme måte som [oppdater].
     * Tilknyttet klagebehandling lagres bare når meldekortbehandlingen ble oppdatert.
     *
     * @return true dersom meldekortbehandlingen ble oppdatert, false dersom den ikke lenger var under beslutning hos [utøvendeBeslutter].
     */
    override fun oppdaterHvisFortsattUnderBeslutning(
        meldekortbehandling: Meldekortbehandling,
        utøvendeBeslutter: Saksbehandler,
        transactionContext: TransactionContext?,
    ): Boolean {
        return sessionFactory.withTransaction(transactionContext) { tx ->
            val oppdatert = tx.run(
                sqlQuery(
                    """
                    $OPPDATER_MELDEKORTBEHANDLING
                    where id = :id and beslutter = :forventet_beslutter and status = 'UNDER_BESLUTNING' and sendt_til_beslutning = :sendt_til_beslutning
                    """,
                    "id" to meldekortbehandling.id.toString(),
                    "meldeperioder" to meldekortbehandling.meldeperioder.tilDbJson(),
                    "beregninger" to meldekortbehandling.beregning?.tilBeregningerDbJsonString(),
                    "saksbehandler" to meldekortbehandling.saksbehandler,
                    "beslutter" to meldekortbehandling.beslutter,
                    "forventet_beslutter" to utøvendeBeslutter.navIdent,
                    "status" to meldekortbehandling.status.toDb(),
                    "navkontor" to meldekortbehandling.navkontor.kontornummer,
                    "iverksatt_tidspunkt" to meldekortbehandling.iverksattTidspunkt,
                    "sendt_til_beslutning" to meldekortbehandling.sendtTilBeslutning,
                    "begrunnelse" to meldekortbehandling.begrunnelse?.verdi,
                    "attesteringer" to meldekortbehandling.attesteringer.toDbJson(),
                    "avbrutt" to meldekortbehandling.avbrutt?.toDbJson(),
                    "ventestatus" to meldekortbehandling.ventestatus.toDbJson(),
                    "sist_endret" to meldekortbehandling.sistEndret,
                    "klagebehandling_id" to meldekortbehandling.klagebehandling?.let { it.id.toString() },
                    "utbetalingskontroll" to meldekortbehandling.utbetalingskontroll?.tilUtbetalingskontrollDbJson(),
                    "skal_journalfore_vedtaksbrev" to meldekortbehandling.skalJournalføreVedtaksbrev,
                    "skal_distribuere_vedtaksbrev" to meldekortbehandling.skalDistribuereVedtaksbrev,
                    "skal_journalfore_notat" to meldekortbehandling.skalJournalføreNotat,
                    "beslutter_endringer" to meldekortbehandling.beslutterEndringer.toDbJson(),
                ).asUpdate,
            ) > 0
            if (oppdatert) {
                meldekortbehandling.klagebehandling?.let {
                    KlagebehandlingPostgresRepo.lagreKlagebehandling(klagebehandling = it, session = tx)
                }
            }
            oppdatert
        }
    }

    override fun oppdaterErAkkumulator(
        meldekortbehandling: Meldekortbehandling,
        transactionContext: TransactionContext?,
    ): Boolean {
        return sessionFactory.withTransaction(transactionContext) { tx ->
            tx.run(
                sqlQuery(
                    """
                    update meldekortbehandling set
                        er_akkumulator = :er_akkumulator,
                        sist_endret = :sist_endret
                    where id = :id and status = 'UNDER_BEHANDLING' and saksbehandler = :saksbehandler
                    """,
                    "id" to meldekortbehandling.id.toString(),
                    "er_akkumulator" to meldekortbehandling.erAkkumulator,
                    "sist_endret" to meldekortbehandling.sistEndret,
                    "saksbehandler" to meldekortbehandling.saksbehandler,
                ).asUpdate,
            ) > 0
        }
    }

    override fun oppdaterAkkumulator(
        akkumulator: Meldekortbehandling,
        forventetSistEndret: LocalDateTime,
        transactionContext: TransactionContext?,
    ): Boolean {
        return sessionFactory.withTransaction(transactionContext) { tx ->
            tx.run(
                sqlQuery(
                    """
                    update meldekortbehandling set
                        meldeperioder = :meldeperioder::jsonb,
                        beregninger = :beregninger::jsonb,
                        simulering = case when :nullstill_simulering then null else simulering end,
                        simulering_metadata = case when :nullstill_simulering then null else simulering_metadata end,
                        utbetalingskontroll = :utbetalingskontroll::jsonb,
                        prioritering_begrunnelse = :prioritering_begrunnelse,
                        sist_endret = :sist_endret
                    where id = :id
                      and sist_endret = :forventet_sist_endret
                      and er_akkumulator
                      and status in ('KLAR_TIL_BEHANDLING', 'UNDER_BEHANDLING')
                    """,
                    "id" to akkumulator.id.toString(),
                    "meldeperioder" to akkumulator.meldeperioder.tilDbJson(),
                    "beregninger" to akkumulator.beregning?.tilBeregningerDbJsonString(),
                    "utbetalingskontroll" to akkumulator.utbetalingskontroll?.tilUtbetalingskontrollDbJson(),
                    "prioritering_begrunnelse" to akkumulator.prioritering?.begrunnelse?.verdi,
                    "nullstill_simulering" to (akkumulator.simulering == null),
                    "sist_endret" to akkumulator.sistEndret,
                    "forventet_sist_endret" to forventetSistEndret,
                ).asUpdate,
            ) > 0
        }
    }

    override fun hentBehandlingerTilDatadeling(limit: Int): List<Meldekortbehandling> {
        return sessionFactory.withSession { session ->
            session.run(
                sqlQuery(
                    """
                        select
                          m.*,
                          s.fnr,
                          s.saksnummer
                        from meldekortbehandling m
                        join sak s on s.id = m.sak_id
                        where (m.behandling_sendt_til_datadeling is null or m.behandling_sendt_til_datadeling < m.sist_endret) and s.sendt_til_datadeling is not null
                        order by m.opprettet
                        limit $limit
                    """.trimIndent(),
                ).map { fromRow(it, session) }.asList,
            )
        }
    }

    override fun markerBehandlingSendtTilDatadeling(meldekortId: MeldekortId, tidspunkt: LocalDateTime) {
        sessionFactory.withSession { session ->
            session.run(
                sqlQuery(
                    """
                    update meldekortbehandling
                    set behandling_sendt_til_datadeling = :tidspunkt
                    where id = :id
                    """.trimIndent(),
                    "id" to meldekortId.toString(),
                    "tidspunkt" to tidspunkt,
                ).asUpdate,
            )
        }
    }

    /** Transaksjonslåsen slippes automatisk ved commit eller rollback. */
    override fun låsKjedeendringer(
        sakId: SakId,
        transactionContext: TransactionContext,
    ) {
        sessionFactory.withTransaction(transactionContext) { tx ->
            tx.run(
                sqlQuery(
                    "select pg_advisory_xact_lock(hashtext('meldekortbehandling'), hashtext(:sak_id))",
                    "sak_id" to sakId.toString(),
                ).asExecute,
            )
        }
    }

    companion object {
        /**
         * Felles `set`-del for [oppdater] uten simulering og [oppdaterHvisFortsattUnderBeslutning], som legger til hver sin `where`.
         */
        private const val OPPDATER_MELDEKORTBEHANDLING = """
            update meldekortbehandling set
                meldeperioder = :meldeperioder::jsonb,
                beregninger = :beregninger::jsonb,
                saksbehandler = :saksbehandler,
                beslutter = :beslutter,
                status = :status,
                navkontor = :navkontor,
                iverksatt_tidspunkt = :iverksatt_tidspunkt,
                sendt_til_beslutning = :sendt_til_beslutning,
                begrunnelse = :begrunnelse,
                attesteringer = :attesteringer::jsonb,
                avbrutt = :avbrutt::jsonb,
                ventestatus = :ventestatus::jsonb,
                sist_endret = :sist_endret,
                utbetalingskontroll = :utbetalingskontroll::jsonb,
                klagebehandling_id = :klagebehandling_id,
                skal_journalfore_notat = :skal_journalfore_notat,
                skal_journalfore_vedtaksbrev = :skal_journalfore_vedtaksbrev,
                skal_distribuere_vedtaksbrev = :skal_distribuere_vedtaksbrev,
                beslutter_endringer = :beslutter_endringer::jsonb
        """

        fun hentForMeldekortId(
            meldekortId: MeldekortId,
            session: Session,
        ): Meldekortbehandling? {
            return session.run(
                sqlQuery(
                    """
                    select
                      m.*,
                      s.fnr,
                      s.saksnummer
                    from meldekortbehandling m
                    join sak s on s.id = m.sak_id
                    where m.id = :id
                    """,
                    "id" to meldekortId.toString(),
                ).map { fromRow(it, session) }.asSingle,
            )
        }

        fun hentForSakId(
            sakId: SakId,
            session: Session,
        ): Meldekortbehandlinger? {
            val behandlinger = session.run(
                sqlQuery(
                    """
                    select
                      m.*,
                      s.fnr,
                      s.saksnummer
                    from meldekortbehandling m
                    join sak s on s.id = m.sak_id
                    where s.id = :sakId
                    order by m.opprettet
                    """,
                    "sakId" to sakId.toString(),
                ).map { fromRow(it, session) }.asList,
            )
            return if (behandlinger.isEmpty()) null else Meldekortbehandlinger(behandlinger.sortedWith(Meldekortbehandlinger.behandlingsrekkefølge))
        }

        private fun fromRow(
            row: Row,
            session: Session,
        ): Meldekortbehandling {
            val id = MeldekortId.fromString(row.string("id"))
            val sakId = SakId.fromString(row.string("sak_id"))

            val saksnummer =
                Saksnummer(row.string("saksnummer"))
            val navkontorEnhetsnummer = row.string("navkontor")
            val navkontorNavn = row.stringOrNull("navkontor_navn")
            val fnr = Fnr.fromString(row.string("fnr"))
            val opprettet = row.localDateTime("opprettet")
            val begrunnelse = row.stringOrNull("begrunnelse")?.let { Begrunnelse.create(it) }
            val ventestatus = row.ventestatus()

            val navkontor = Navkontor(kontornummer = navkontorEnhetsnummer, kontornavn = navkontorNavn)
            val attesteringer = row.string("attesteringer").toAttesteringer().toAttesteringer()

            val saksbehandler = row.stringOrNull("saksbehandler")

            val meldeperiodekjeder by lazy { MeldeperiodePostgresRepo.hentMeldeperiodekjederForSakId(sakId, session) }

            val simulering = row.stringOrNull("simulering")
                ?.toSimuleringFraDbJson(meldeperiodekjeder)

            val utbetalingskontroll = row.stringOrNull("utbetalingskontroll")
                ?.tilMeldekortbehandlingUtbetalingskontroll(
                    id = id,
                    meldeperiodekjeder = meldeperiodekjeder,
                )

            val iverksattTidspunkt = row.localDateTimeOrNull("iverksatt_tidspunkt")
            val sistEndret = row.localDateTime("sist_endret")

            val beregning = row.stringOrNull("beregninger")
                ?.tilBeregningFraMeldekortbehandling(id)

            val meldeperioder = row.string("meldeperioder").tilMeldeperiodebehandlinger(
                beregning = beregning,
                hentMeldeperiode = { meldeperiodeId ->
                    meldeperiodekjeder.hentForMeldeperiodeId(meldeperiodeId)
                        ?: throw IllegalStateException("Fant ikke meldeperiode $meldeperiodeId for meldekortbehandling $id")
                },
                hentBrukersMeldekort = { meldekortId ->
                    BrukersMeldekortPostgresRepo.hentForMeldekortId(meldekortId, session)
                },
                meldekortbehandlingId = id,
            )

            val fritekstTilVedtaksbrev = row.stringOrNull("tekst_til_vedtaksbrev")?.let {
                FritekstTilVedtaksbrev.create(it)
            }

            val skalJournalføreVedtaksbrev = row.boolean("skal_journalfore_vedtaksbrev")
            val skalDistribuereVedtaksbrev = row.boolean("skal_distribuere_vedtaksbrev")
            val skalJournalføreNotat = row.boolean("skal_journalfore_notat")
            val beslutterEndringer = row.string("beslutter_endringer").toMeldekortbehandlingBeslutterEndringer()
            val prioritering = row.stringOrNull("prioritering_begrunnelse")?.let { Prioritering.create(it) }
            val erAkkumulator = row.boolean("er_akkumulator")
            val klagebehandling = row.stringOrNull("klagebehandling_id")?.let {
                // Foreign key-en meldekortbehandling_klagebehandling_id_fkey garanterer at klagebehandlingen finnes.
                // Tilstanden kan dermed ikke konstrueres, heller ikke ved å mutere databasen direkte, så en throw med melding ville blitt stående som udekket kode.
                KlagebehandlingPostgresRepo.hentOrNull(KlagebehandlingId.fromString(it), session)!!
            }

            return when (val status = row.string("status").toMeldekortbehandlingStatus()) {
                MeldekortbehandlingStatus.AUTOMATISK_BEHANDLET -> {
                    MeldekortBehandletAutomatisk(
                        id = id,
                        sakId = sakId,
                        saksnummer = saksnummer,
                        fnr = fnr,
                        opprettet = opprettet,
                        navkontor = navkontor,
                        simulering = simulering,
                        status = status,
                        sistEndret = sistEndret,
                        // En behandlet meldekortbehandling har alltid minst én meldeperiode.
                        meldeperioder = meldeperioder!!,
                    )
                }

                MeldekortbehandlingStatus.GODKJENT, MeldekortbehandlingStatus.KLAR_TIL_BESLUTNING, MeldekortbehandlingStatus.UNDER_BESLUTNING -> {
                    MeldekortbehandlingManuell(
                        id = id,
                        sakId = sakId,
                        saksnummer = saksnummer,
                        fnr = fnr,
                        opprettet = opprettet,
                        navkontor = navkontor,
                        saksbehandler = saksbehandler!!,
                        begrunnelse = begrunnelse,
                        attesteringer = attesteringer,
                        sendtTilBeslutning = row.localDateTimeOrNull("sendt_til_beslutning"),
                        beslutter = row.stringOrNull("beslutter"),
                        status = status,
                        iverksattTidspunkt = iverksattTidspunkt,
                        simulering = simulering,
                        utbetalingskontroll = utbetalingskontroll,
                        sistEndret = sistEndret,
                        fritekstTilVedtaksbrev = fritekstTilVedtaksbrev,
                        meldeperioder = meldeperioder!!,
                        skalJournalføreVedtaksbrev = skalJournalføreVedtaksbrev,
                        skalDistribuereVedtaksbrev = skalDistribuereVedtaksbrev,
                        skalJournalføreNotat = skalJournalføreNotat,
                        beslutterEndringer = beslutterEndringer,
                        prioritering = prioritering,
                        ventestatus = ventestatus,
                        klagebehandling = klagebehandling,
                        erAkkumulator = erAkkumulator,
                    )
                }

                MeldekortbehandlingStatus.UNDER_BEHANDLING, MeldekortbehandlingStatus.KLAR_TIL_BEHANDLING -> {
                    MeldekortUnderBehandling(
                        id = id,
                        sakId = sakId,
                        saksnummer = saksnummer,
                        fnr = fnr,
                        opprettet = opprettet,
                        navkontor = navkontor,
                        saksbehandler = saksbehandler,
                        beslutter = row.stringOrNull("beslutter"),
                        begrunnelse = begrunnelse,
                        attesteringer = attesteringer,
                        sendtTilBeslutning = row.localDateTimeOrNull("sendt_til_beslutning"),
                        simulering = simulering,
                        utbetalingskontroll = utbetalingskontroll,
                        status = status,
                        sistEndret = sistEndret,
                        fritekstTilVedtaksbrev = fritekstTilVedtaksbrev,
                        meldeperioder = meldeperioder,
                        skalJournalføreVedtaksbrev = skalJournalføreVedtaksbrev,
                        skalDistribuereVedtaksbrev = skalDistribuereVedtaksbrev,
                        skalJournalføreNotat = skalJournalføreNotat,
                        beslutterEndringer = beslutterEndringer,
                        prioritering = prioritering,
                        ventestatus = ventestatus,
                        klagebehandling = klagebehandling,
                        erAkkumulator = erAkkumulator,
                    )
                }

                MeldekortbehandlingStatus.AVBRUTT -> {
                    MeldekortbehandlingAvbrutt(
                        id = id,
                        sakId = sakId,
                        saksnummer = saksnummer,
                        fnr = fnr,
                        opprettet = opprettet,
                        navkontor = navkontor,
                        saksbehandler = saksbehandler,
                        begrunnelse = begrunnelse,
                        attesteringer = attesteringer,
                        simulering = simulering,
                        avbrutt = row.stringOrNull("avbrutt")?.toAvbrutt(),
                        sistEndret = sistEndret,
                        fritekstTilVedtaksbrev = fritekstTilVedtaksbrev,
                        meldeperioder = meldeperioder,
                        skalJournalføreVedtaksbrev = skalJournalføreVedtaksbrev,
                        skalDistribuereVedtaksbrev = skalDistribuereVedtaksbrev,
                        skalJournalføreNotat = skalJournalføreNotat,
                        beslutterEndringer = beslutterEndringer,
                        prioritering = prioritering,
                        ventestatus = ventestatus,
                        klagebehandling = klagebehandling,
                        erAkkumulator = erAkkumulator,
                    )
                }
            }
        }
    }
}
