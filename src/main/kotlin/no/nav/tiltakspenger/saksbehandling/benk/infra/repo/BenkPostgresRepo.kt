package no.nav.tiltakspenger.saksbehandling.benk.infra.repo

import kotliquery.Row
import kotliquery.Session
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.json.deserialize
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.persistering.domene.SessionContext
import no.nav.tiltakspenger.libs.persistering.infra.PostgresSessionFactory
import no.nav.tiltakspenger.libs.persistering.infra.sqlQuery
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkAntallPerFane
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkBehandling
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkBehandlingsfelles
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkBehandlingsstatus
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkFane
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkFaneantall
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkKlageFiltrering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkKlageKolonne
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkKlagebehandling
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkKlagebehandlingResultat
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkKlagebehandlingStatus
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkMeldekort
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkMeldekortFiltrering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkMeldekortKolonne
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkMeldekortType
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkMeldekortTypefilter
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkOversikt
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkPrioritering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkRepo
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkRevurdering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkRevurderingResultat
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkRevurderingerFiltrering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkRevurderingerKolonne
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkSortering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkSorteringKolonne
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkSøknaderFiltrering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkSøknaderKolonne
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkSøknadsbehandling
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkSøknadsbehandlingResultat
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkSøknadstype
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkTilbakekreving
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkTilbakekrevingFiltrering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkTilbakekrevingKilde
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkTilbakekrevingKolonne
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkTilbakekrevingStatus
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkVentestatus
import no.nav.tiltakspenger.saksbehandling.benk.domene.HentBenkKommando
import no.nav.tiltakspenger.saksbehandling.benk.domene.HentMineKommando
import no.nav.tiltakspenger.saksbehandling.infra.repo.dto.periode
import no.nav.tiltakspenger.saksbehandling.infra.repo.dto.periodeOrNull
import no.nav.tiltakspenger.saksbehandling.klage.domene.KlagebehandlingId
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.domene.TilbakekrevingId
import org.intellij.lang.annotations.Language
import java.time.LocalDate

/**
 * Spørringene bak benk v2.
 *
 * Hver fane er én base-spørring med et fast sett fellesfelter pluss sine egne kolonner.
 * Filtrene er null-safe i sql (`:param is null or ...`), slik at kotlin-siden slipper å bygge sql-fragmenter betinget.
 * Sorteringen går gjennom [toDbString], slik at et kolonnenavn aldri kommer rått fra en request og inn i spørringen.
 *
 * Parameternavnene er rene ascii, selv der feltet de fyller heter noe med æøå.
 * Kotliquery kjenner igjen et navngitt parameter med `(?<!:):(?!:)[a-zA-Z]\w+`, og `\w` dekker ikke æøå — `:søknadstype` ville blitt stående uerstattet i sql-en.
 *
 * Hvert fanekall er to spørringer: én som gir begge totalene, og én som gir radene.
 * Alternativet — window-funksjoner i radspørringen — mister det ufiltrerte totalet når filteret ikke treffer noe, og krever en fallback.
 */
class BenkPostgresRepo(
    private val sessionFactory: PostgresSessionFactory,
) : BenkRepo {

    override fun hentSøknader(
        command: HentBenkKommando<BenkSøknaderFiltrering, BenkSøknaderKolonne>,
        sessionContext: SessionContext?,
        limit: Int,
        offset: Int,
    ): BenkOversikt<BenkSøknadsbehandling> = sessionFactory.withSession(sessionContext) { session ->
        session.hentSøknader(command, SØKNADER, limit, offset)
    }

    override fun hentRevurderinger(
        command: HentBenkKommando<BenkRevurderingerFiltrering, BenkRevurderingerKolonne>,
        sessionContext: SessionContext?,
        limit: Int,
        offset: Int,
    ): BenkOversikt<BenkRevurdering> = sessionFactory.withSession(sessionContext) { session ->
        session.hentRevurderinger(command, REVURDERINGER, limit, offset)
    }

    override fun hentMeldekort(
        command: HentBenkKommando<BenkMeldekortFiltrering, BenkMeldekortKolonne>,
        sessionContext: SessionContext?,
        limit: Int,
        offset: Int,
    ): BenkOversikt<BenkMeldekort> = sessionFactory.withSession(sessionContext) { session ->
        session.hentMeldekort(command, MELDEKORT, limit, offset)
    }

    override fun hentKlager(
        command: HentBenkKommando<BenkKlageFiltrering, BenkKlageKolonne>,
        sessionContext: SessionContext?,
        limit: Int,
        offset: Int,
    ): BenkOversikt<BenkKlagebehandling> = sessionFactory.withSession(sessionContext) { session ->
        session.hentKlager(command, KLAGE, limit, offset)
    }

    override fun hentTilbakekrevinger(
        command: HentBenkKommando<BenkTilbakekrevingFiltrering, BenkTilbakekrevingKolonne>,
        sessionContext: SessionContext?,
        limit: Int,
        offset: Int,
    ): BenkOversikt<BenkTilbakekreving> = sessionFactory.withSession(sessionContext) { session ->
        session.hentTilbakekrevinger(command, TILBAKEKREVING, limit, offset)
    }

    /**
     * Hver seksjon er fanens egen spørring med basen avgrenset av [tildeltInnlogget].
     * Seksjonene pagineres ikke og har ingen øvre grense: listen er avgrenset til én saksbehandler, og saksbehandler skal se alt hen er tildelt uten å bla.
     *
     * Spørringene slås opp per fane i stedet for en `when`, fordi mine-fanen aldri er en seksjon — [HentMineKommando] avviser den.
     * En gren for den ville vært død kode.
     */
    override fun hentMine(
        kommando: HentMineKommando,
        sessionContext: SessionContext?,
    ): Map<BenkFane, BenkOversikt<BenkBehandling>> = sessionFactory.withSession(sessionContext) { session ->
        val seksjonsspørringer: Map<BenkFane, () -> BenkOversikt<BenkBehandling>> = mapOf(
            BenkFane.SØKNADER to { session.hentSøknader(kommando.søknader(), tildeltInnlogget(SØKNADER), limit = null, offset = 0) },
            BenkFane.REVURDERINGER to { session.hentRevurderinger(kommando.revurderinger(), tildeltInnlogget(REVURDERINGER), limit = null, offset = 0) },
            BenkFane.MELDEKORT to { session.hentMeldekort(kommando.meldekort(), tildeltInnlogget(MELDEKORTBEHANDLINGER), limit = null, offset = 0) },
            BenkFane.KLAGE to { session.hentKlager(kommando.klager(), tildeltInnlogget(KLAGE), limit = null, offset = 0) },
            BenkFane.TILBAKEKREVING to { session.hentTilbakekrevinger(kommando.tilbakekrevinger(), tildeltInnlogget(TILBAKEKREVING), limit = null, offset = 0) },
        )
        kommando.seksjoner.associateWith { fane -> seksjonsspørringer.getValue(fane)() }
    }

    /**
     * Hver base skannes én gang: samme aggregering gir fanens antall, de klare radene og antallet den innloggede er tildelt.
     * Mine-antallet og de klare radene koster derfor ingen ekstra skann av tabellene, bare filtre i aggregeringen.
     *
     * `!!` er trygt: spørringen er en kryssprodukt av rene aggregeringer, som hver gir nøyaktig én rad — også når alle fanene er tomme.
     */
    override fun hentAntallPerFane(navIdent: String, sessionContext: SessionContext?): BenkAntallPerFane =
        sessionFactory.withSession(sessionContext) { session ->
            session.run(
                sqlQuery(
                    """
                    select
                        s.antall                as soknader_antall,
                        s.klar_til_behandling   as soknader_klar_til_behandling,
                        s.klar_til_beslutning   as soknader_klar_til_beslutning,
                        r.antall                as revurderinger_antall,
                        r.klar_til_behandling   as revurderinger_klar_til_behandling,
                        r.klar_til_beslutning   as revurderinger_klar_til_beslutning,
                        m.antall                as meldekort_antall,
                        m.klar_til_behandling   as meldekort_klar_til_behandling,
                        m.klar_til_beslutning   as meldekort_klar_til_beslutning,
                        k.antall                as klage_antall,
                        k.klar_til_behandling   as klage_klar_til_behandling,
                        k.klar_til_beslutning   as klage_klar_til_beslutning,
                        t.antall                as tilbakekreving_antall,
                        t.klar_til_behandling   as tilbakekreving_klar_til_behandling,
                        t.klar_til_beslutning   as tilbakekreving_klar_til_beslutning,
                        ${sumAvFanene("mine")}                      as mine_antall,
                        ${sumAvFanene("mine_klar_til_behandling")}  as mine_klar_til_behandling,
                        ${sumAvFanene("mine_klar_til_beslutning")}  as mine_klar_til_beslutning
                    from ${telling(SØKNADER)} s
                        cross join ${telling(REVURDERINGER)} r
                        cross join ${telling(MELDEKORT)} m
                        cross join ${telling(KLAGE)} k
                        cross join ${telling(TILBAKEKREVING, klarTilBehandling = "TIL_BEHANDLING", klarTilBeslutning = "TIL_GODKJENNING")} t
                    """.trimIndent(),
                    "innlogget_saksbehandler" to navIdent,
                ).map {
                    BenkAntallPerFane(
                        søknader = it.tilFaneantall("soknader"),
                        revurderinger = it.tilFaneantall("revurderinger"),
                        meldekort = it.tilFaneantall("meldekort"),
                        klage = it.tilFaneantall("klage"),
                        tilbakekreving = it.tilFaneantall("tilbakekreving"),
                        mine = it.tilFaneantall("mine"),
                    )
                }.asSingle,
            )!!
        }

    // TODO: Stram typen, så mine-fanen ikke kan sendes inn og grenen som kaster forsvinner.
    override fun hentPersoner(fane: BenkFane, sessionContext: SessionContext?): List<Fnr> =
        sessionFactory.withSession(sessionContext) { session ->
            val base = when (fane) {
                BenkFane.SØKNADER -> SØKNADER
                BenkFane.REVURDERINGER -> REVURDERINGER
                BenkFane.MELDEKORT -> MELDEKORT
                BenkFane.KLAGE -> KLAGE
                BenkFane.TILBAKEKREVING -> TILBAKEKREVING
                BenkFane.MINE -> throw IllegalArgumentException("Mine-fanen har ingen egen spørring, så personene må hentes fra seksjonene")
            }
            session.run(
                sqlQuery("select distinct fnr from ($base) fane order by fnr")
                    .map { Fnr.fromString(it.string("fnr")) }.asList,
            )
        }

    private fun Session.hentSøknader(
        command: HentBenkKommando<BenkSøknaderFiltrering, BenkSøknaderKolonne>,
        base: String,
        limit: Int?,
        offset: Int,
    ): BenkOversikt<BenkSøknadsbehandling> = hentFane(
        base = base,
        filterSql = SØKNADER_FILTER,
        params = command.tilParams() + arrayOf(
            "status" to command.filtrering.status.tilParam(),
            "soknadstype" to command.filtrering.søknadstype.tilParam(),
            "resultat" to command.filtrering.resultat.tilParam(),
        ),
        sortering = "$PRIORITERTE_FØRST, ${command.sortering.tilOrderBy { it.toDbString() }}",
        limit = limit,
        offset = offset,
        map = { it.tilSøknadsbehandling() },
    )

    private fun Session.hentRevurderinger(
        command: HentBenkKommando<BenkRevurderingerFiltrering, BenkRevurderingerKolonne>,
        base: String,
        limit: Int?,
        offset: Int,
    ): BenkOversikt<BenkRevurdering> = hentFane(
        base = base,
        filterSql = REVURDERINGER_FILTER,
        params = command.tilParams() + arrayOf(
            "status" to command.filtrering.status.tilParam(),
            "resultat" to command.filtrering.resultat.tilParam(),
        ),
        sortering = "$PRIORITERTE_FØRST, ${command.sortering.tilOrderBy { it.toDbString() }}",
        limit = limit,
        offset = offset,
        map = { it.tilRevurdering() },
    )

    private fun Session.hentMeldekort(
        command: HentBenkKommando<BenkMeldekortFiltrering, BenkMeldekortKolonne>,
        base: String,
        limit: Int?,
        offset: Int,
    ): BenkOversikt<BenkMeldekort> = hentFane(
        base = base,
        filterSql = MELDEKORT_FILTER,
        params = command.tilParams() + arrayOf(
            "status" to command.filtrering.status.tilParam(),
            "til_etterkontroll" to when (val type = command.filtrering.type) {
                null -> null
                else -> type == BenkMeldekortTypefilter.MELDEKORT_TIL_ETTERKONTROLL
            },
            "med_forste_innsending" to (command.filtrering.type == BenkMeldekortTypefilter.FØRSTE_INNSENDING),
            "med_korrigering" to (command.filtrering.type == BenkMeldekortTypefilter.KORRIGERING),
        ),
        sortering = "$PRIORITERTE_FØRST, ${command.sortering.tilOrderBy { it.toDbString() }}",
        limit = limit,
        offset = offset,
        map = { it.tilMeldekort() },
    )

    private fun Session.hentKlager(
        command: HentBenkKommando<BenkKlageFiltrering, BenkKlageKolonne>,
        base: String,
        limit: Int?,
        offset: Int,
    ): BenkOversikt<BenkKlagebehandling> = hentFane(
        base = base,
        filterSql = KLAGE_FILTER,
        params = command.tilParams() + arrayOf(
            "status" to command.filtrering.status.tilParam(),
            "resultat" to command.filtrering.resultat.tilParam(),
        ),
        sortering = command.sortering.tilOrderBy { it.toDbString() },
        limit = limit,
        offset = offset,
        map = { it.tilKlagebehandling() },
    )

    private fun Session.hentTilbakekrevinger(
        command: HentBenkKommando<BenkTilbakekrevingFiltrering, BenkTilbakekrevingKolonne>,
        base: String,
        limit: Int?,
        offset: Int,
    ): BenkOversikt<BenkTilbakekreving> = hentFane(
        base = base,
        filterSql = TILBAKEKREVING_FILTER,
        params = command.tilParams() + arrayOf(
            "status" to command.filtrering.status.tilParam(),
            "kilde" to command.filtrering.kilde.tilParam(),
            "minstebelop" to command.filtrering.minstebeløp,
        ),
        sortering = command.sortering.tilOrderBy { it.toDbString() },
        limit = limit,
        offset = offset,
        map = { it.tilTilbakekreving() },
    )

    /**
     * Kjører de to spørringene én fane består av.
     *
     * Tellespørringen er én aggregering over basespørringen, og gir alltid nøyaktig én rad — også når fanen er tom.
     * Den gir begge totalene og identlistene i samme skann, slik at listene ikke koster et eget gjennomløp av basen.
     * Identene er ufiltrerte: nedtrekkslisten skal vise hvem som finnes i fanen, ikke bare hvem det allerede er filtrert på.
     *
     * [limit] `null` henter alle radene — Postgres tolker `limit null` som ingen grense.
     */
    private fun <T : BenkBehandling> Session.hentFane(
        @Language("PostgreSQL") base: String,
        filterSql: String,
        params: Array<Pair<String, Any?>>,
        sortering: String,
        limit: Int?,
        offset: Int,
        map: (Row) -> T,
    ): BenkOversikt<T> {
        val totaler = run(
            sqlQuery(
                """
                select
                    count(*)                                                 as total_ufiltrert,
                    count(*) filter (where $filterSql)                       as total_filtrert,
                    coalesce(to_jsonb(array_agg(distinct saksbehandler) filter (where saksbehandler is not null)), '[]'::jsonb) as saksbehandlere,
                    coalesce(to_jsonb(array_agg(distinct beslutter) filter (where beslutter is not null)), '[]'::jsonb)         as besluttere
                from ($base) fane
                """.trimIndent(),
                *params,
            ).map {
                Triple(
                    it.int("total_ufiltrert") to it.int("total_filtrert"),
                    deserialize<List<String>>(it.string("saksbehandlere")).sorted(),
                    deserialize<List<String>>(it.string("besluttere")).sorted(),
                )
            }.asSingle,
        )!!

        val behandlinger = run(
            sqlQuery(
                """
                select * from ($base) fane
                where $filterSql
                order by $sortering
                limit :limit
                offset :offset
                """.trimIndent(),
                *params,
                "limit" to limit,
                "offset" to offset,
            ).map(map).asList,
        )

        return BenkOversikt(
            behandlinger = behandlinger,
            totalAntall = totaler.first.second,
            totalAntallUfiltrert = totaler.first.first,
            saksbehandlere = totaler.second,
            besluttere = totaler.third,
        )
    }

    private companion object {

        /**
         * Tidspunktet en automatisk behandling venter til, før jobben tar den opp igjen.
         * Det vises adskilt fra fristen saksbehandler setter.
         * `venter_til` brukes bare når behandlingen er på vent, slik at et gammelt tidspunkt ikke henger igjen etter at den er gjenopptatt.
         */
        const val RAMMEBEHANDLING_VENTER_TIL = """
            case when (b.ventestatus->'ventestatusHendelser'->-1->>'erSattPåVent')::boolean then b.venter_til end
        """

        /**
         * Datoen rammebehandlingen venter til, som ventestatuskolonnen sorteres på.
         * Det er fristen saksbehandler satte, eller ellers datoen den automatiske behandlingen vekkes.
         */
        const val RAMMEBEHANDLING_VENTE_DATO = """
            coalesce(
                (b.ventestatus->'ventestatusHendelser'->-1->>'frist')::date,
                ($RAMMEBEHANDLING_VENTER_TIL)::date
            )
        """

        /**
         * Fellesfeltene hver fane må produsere, i tillegg til sine egne.
         * Aliasene er kontrakten mellom spørringene og [tilFelles].
         *
         * Søknadsfanen viser bare åpne søknadsbehandlinger.
         * Søknader som ingen har tatt tak i ennå, er ikke behandlinger og hører ikke hjemme på benken.
         *
         * Resultatet er null i basen fram til saksbehandler har valgt noe — benken kaller det IKKE_VALGT, slik at filter og visning har en reell verdi å forholde seg til.
         */
        @Language("PostgreSQL")
        const val SØKNADER = """
            select
                sa.id                       as sak_id,
                sa.fnr                      as fnr,
                sa.saksnummer               as saksnummer,
                b.opprettet                 as startet,
                b.sist_endret               as sist_endret,
                b.saksbehandler             as saksbehandler,
                b.beslutter                 as beslutter,
                coalesce(b.attesteringer->'attesteringer'->-1->>'status' = 'SENDT_TILBAKE', false) as er_underkjent,
                coalesce((b.ventestatus->'ventestatusHendelser'->-1->>'erSattPåVent')::boolean, false) as er_satt_på_vent,
                b.ventestatus->'ventestatusHendelser'->-1->>'begrunnelse'   as vente_begrunnelse,
                (b.ventestatus->'ventestatusHendelser'->-1->>'frist')::date as vente_frist,
                $RAMMEBEHANDLING_VENTER_TIL as venter_til,
                $RAMMEBEHANDLING_VENTE_DATO as vente_dato,
                b.status::text              as status,
                sø.soknadstype::text        as søknadstype,
                sø.mottatt                as kravtidspunkt,
                b.resultat                  as resultat,
                b.vedtaksperiode            as vedtaksperiode,
                b.prioritering_begrunnelse  as prioritering_begrunnelse,
                b.id                        as id
            from behandling b
                join søknad sø on sø.id = b.soknad_id
                join sak sa on b.sak_id = sa.id
            where b.avbrutt is null
              and b.behandlingstype = 'SØKNADSBEHANDLING'
              and b.status in ('UNDER_AUTOMATISK_BEHANDLING', 'KLAR_TIL_BEHANDLING', 'UNDER_BEHANDLING',
                               'KLAR_TIL_BESLUTNING', 'UNDER_BESLUTNING')
        """

        @Language("PostgreSQL")
        const val REVURDERINGER = """
            select
                sa.id                       as sak_id,
                sa.fnr                      as fnr,
                sa.saksnummer               as saksnummer,
                b.opprettet                 as startet,
                b.sist_endret               as sist_endret,
                b.saksbehandler             as saksbehandler,
                b.beslutter                 as beslutter,
                coalesce(b.attesteringer->'attesteringer'->-1->>'status' = 'SENDT_TILBAKE', false) as er_underkjent,
                coalesce((b.ventestatus->'ventestatusHendelser'->-1->>'erSattPåVent')::boolean, false) as er_satt_på_vent,
                b.ventestatus->'ventestatusHendelser'->-1->>'begrunnelse'   as vente_begrunnelse,
                (b.ventestatus->'ventestatusHendelser'->-1->>'frist')::date as vente_frist,
                $RAMMEBEHANDLING_VENTER_TIL as venter_til,
                $RAMMEBEHANDLING_VENTE_DATO as vente_dato,
                b.status::text              as status,
                b.resultat::text            as resultat,
                b.vedtaksperiode            as vedtaksperiode,
                b.prioritering_begrunnelse  as prioritering_begrunnelse,
                b.id                        as id
            from behandling b
                join sak sa on b.sak_id = sa.id
            where b.avbrutt is null
              and b.behandlingstype = 'REVURDERING'
              and b.status in ('UNDER_AUTOMATISK_BEHANDLING', 'KLAR_TIL_BEHANDLING', 'UNDER_BEHANDLING',
                               'KLAR_TIL_BESLUTNING', 'UNDER_BESLUTNING')
        """

        /**
         * Meldekortbehandlingene saksbehandler har startet.
         * Antallet første innsendinger og korrigeringer telles ut fra typen til hver meldeperiode i behandlingen.
         */
        @Language("PostgreSQL")
        const val MELDEKORTBEHANDLINGER = """
            select
                s.id                            as sak_id,
                s.fnr                           as fnr,
                s.saksnummer                    as saksnummer,
                m.opprettet                     as startet,
                m.sist_endret                   as sist_endret,
                m.saksbehandler                 as saksbehandler,
                m.beslutter                     as beslutter,
                coalesce(m.attesteringer->'attesteringer'->-1->>'status' = 'SENDT_TILBAKE', false) as er_underkjent,
                coalesce((m.ventestatus->'ventestatusHendelser'->-1->>'erSattPåVent')::boolean, false) as er_satt_på_vent,
                m.ventestatus->'ventestatusHendelser'->-1->>'begrunnelse'   as vente_begrunnelse,
                (m.ventestatus->'ventestatusHendelser'->-1->>'frist')::date as vente_frist,
                null::timestamptz               as venter_til,
                m.status::text                  as status,
                'MELDEKORTBEHANDLING'::text     as type,
                (
                    select count(*) from jsonb_array_elements(m.meldeperioder) el
                    where el ->> 'type' = 'FØRSTE_BEHANDLING'
                )::int                          as antall_første_innsendinger,
                (
                    select count(*) from jsonb_array_elements(m.meldeperioder) el
                    where el ->> 'type' = 'KORRIGERING'
                )::int                          as antall_korrigeringer,
                coalesce((
                    select jsonb_agg(el ->> 'kjedeId' order by el ->> 'kjedeId')
                    from jsonb_array_elements(m.meldeperioder) el
                ), '[]'::jsonb)                 as meldeperioder,
                m.prioritering_begrunnelse      as prioritering_begrunnelse,
                m.id                            as id
            from meldekortbehandling m
                join sak s on m.sak_id = s.id
            where m.avbrutt is null
              and m.status in ('KLAR_TIL_BEHANDLING', 'UNDER_BEHANDLING', 'KLAR_TIL_BESLUTNING', 'UNDER_BESLUTNING')
        """

        /**
         * Meldekortene fra bruker som ingen har tatt tak i (har aldri en tildelt saksbehandler eller beslutter).
         * Benken viser én rad per sak, med alle kjedene som venter, slik at en bruker ikke fyller benken med én rad per meldeperiode.
         * Hver kjede bidrar med siste ubehandlede innsending, og raden får id-en til den sist mottatte av dem.
         * Har minst én kjede et meldekort til etterkontroll, får raden den typen, og ellers `UBEHANDLET_MELDEKORT`.
         * Innsendingen er en korrigering når bruker har sendt inn et annet meldekort for samme kjede, og ellers en første innsending.
         */
        @Language("PostgreSQL")
        const val MELDEKORT_FRA_BRUKER = """
            select
                s.id,
                s.fnr,
                s.saksnummer,
                min(ventende.mottatt),
                max(ventende.mottatt),
                null::text,
                null::text,
                false,
                false,
                null::text,
                null::date,
                null::timestamptz,
                'KLAR_TIL_BEHANDLING'::text,
                /* TODO: Fjern MELDEKORT_TIL_ETTERKONTROLL og kolonnen til_etterkontroll når alle meldekortene V289 markerte, er kontrollert. */
                case when bool_or(ventende.til_etterkontroll) then 'MELDEKORT_TIL_ETTERKONTROLL'::text
                else 'UBEHANDLET_MELDEKORT'::text end,
                (count(*) filter (where not ventende.er_korrigering))::int,
                (count(*) filter (where ventende.er_korrigering))::int,
                jsonb_agg(mp.kjede_id order by mp.kjede_id),
                (array_agg(ventende.prioritering_begrunnelse order by ventende.mottatt desc)
                    filter (where ventende.prioritering_begrunnelse is not null))[1],
                (array_agg(ventende.id order by ventende.mottatt desc, ventende.id desc))[1]
            from (
                select
                    siste.id,
                    siste.sak_id,
                    siste.meldeperiode_id,
                    siste.mottatt,
                    siste.prioritering_begrunnelse,
                    siste.til_etterkontroll,
                    /* Et meldekort med FINNES_NYERE_MELDEKORT er erstattet av et nyere før noe på kjeden ble behandlet, så det nyeste er da en førstegangsinnsending. */
                    exists (
                        select 1 from meldekort_bruker tidligere
                        where tidligere.sak_id = siste.sak_id
                          and tidligere.meldeperiode_kjede_id = siste.meldeperiode_kjede_id
                          and tidligere.id != siste.id
                          and tidligere.behandlet_automatisk_status is distinct from 'FINNES_NYERE_MELDEKORT'
                    ) as er_korrigering
                from (
                    /*
                     * Siste ubehandlede innsending per kjede.
                     * Er en nyere innsending behandlet, fanges det av den første not exists-sjekken under.
                     * Filteret på behandling_id ligger her, og ikke etter distinct on, slik at idx_meldekort_bruker_ubehandlet_kjede_mottatt kan brukes.
                     * Den indeksen inneholder bare ubehandlede meldekort, og vokser derfor ikke med historikken.
                     */
                    select distinct on (sak_id, meldeperiode_kjede_id)
                        id, sak_id, meldeperiode_id, meldeperiode_kjede_id, mottatt, prioritering_begrunnelse, til_etterkontroll
                    from meldekort_bruker
                    where behandling_id is null and behandles_automatisk = false
                    order by sak_id, meldeperiode_kjede_id, mottatt desc
                ) siste
                /*
                 * Samme regel som venterPåBehandling i domenet.
                 * Meldekortet venter så lenge ingen iverksatt eller avbrutt behandling har behandlet det (behandling_id), ingen nyere innsending for kjeden er behandlet, og den åpne behandlingen av kjeden ikke er knyttet til det.
                 * Statusfilteret er logisk overflødig, siden et meldekort som er knyttet til en avsluttet behandling, har behandling_id.
                 * Det står likevel, fordi det lar planleggeren bruke idx_meldekortbehandling_benk_apen i stedet for å lese meldeperiodene til alle behandlingene i saken.
                 * sak_id-betingelsene er bærende: kjedeId er bare datointervallet, og er ikke unik på tvers av saker.
                 */
                where not exists (
                    select 1
                    from meldekort_bruker nyere
                    where nyere.sak_id = siste.sak_id
                      and nyere.meldeperiode_kjede_id = siste.meldeperiode_kjede_id
                      and nyere.mottatt > siste.mottatt
                      and nyere.behandling_id is not null
                )
                and not exists (
                    select 1
                    from meldekortbehandling mb
                    where mb.sak_id = siste.sak_id
                      and mb.avbrutt is null
                      and mb.status in ('KLAR_TIL_BEHANDLING', 'UNDER_BEHANDLING', 'KLAR_TIL_BESLUTNING', 'UNDER_BESLUTNING')
                      and mb.meldeperioder @> jsonb_build_array(
                          jsonb_build_object('kjedeId', siste.meldeperiode_kjede_id, 'brukersMeldekortIder', jsonb_build_array(siste.id))
                      )
                )
            ) ventende
                join sak s on s.id = ventende.sak_id
                join meldeperiode mp on mp.id = ventende.meldeperiode_id
            group by s.id
        """

        /** Meldekortfanen samler meldekortbehandlingene og meldekortene fra bruker. */
        const val MELDEKORT = """
            $MELDEKORTBEHANDLINGER
            union all
            $MELDEKORT_FRA_BRUKER
        """

        /**
         * Klagebehandling har ingen beslutter og ingen attesteringer, så de to fellesfeltene er konstante her.
         * Kravtidspunktet er innsendingsdatoen fra formkravene, som er en dato — den løftes til midnatt, slik at benken kan vise alle kravtidspunkt likt.
         */
        @Language("PostgreSQL")
        const val KLAGE = """
            select
                k.sak_id                    as sak_id,
                s.fnr                       as fnr,
                s.saksnummer                as saksnummer,
                k.opprettet                 as startet,
                k.sist_endret               as sist_endret,
                k.saksbehandler             as saksbehandler,
                null::text                  as beslutter,
                false                       as er_underkjent,
                coalesce((k.ventestatus->'ventestatusHendelser'->-1->>'erSattPåVent')::boolean, false) as er_satt_på_vent,
                k.ventestatus->'ventestatusHendelser'->-1->>'begrunnelse'   as vente_begrunnelse,
                (k.ventestatus->'ventestatusHendelser'->-1->>'frist')::date as vente_frist,
                null::timestamptz           as venter_til,
                case when k.status = 'MOTTATT_FRA_KLAGEINSTANS'
                    then 'KLAR_TIL_FERDIGSTILLING'::text
                    else k.status::text
                end                         as status,
                coalesce(
                    (k.formkrav->>'innsendingsdato')::date::timestamp with time zone,
                    k.opprettet
                )                           as kravtidspunkt,
                k.resultat->>'type'         as resultat,
                k.id                        as id
            from klagebehandling k
                join sak s on k.sak_id = s.id
            where k.status in ('KLAR_TIL_BEHANDLING', 'UNDER_BEHANDLING', 'MOTTATT_FRA_KLAGEINSTANS')
        """

        /**
         * Tilbakekreving har egen flyt og egen status.
         * Statusen som lagres sier hva behandlingen venter på; benken skiller i tillegg på om noen har tatt den, og utleder derfor `UNDER_*` her.
         *
         * `startet` er utbetalingens opprettelsestidspunkt, fordi tilbakekrevingsbehandlingene får nesten identiske tidspunkt av batchingen.
         */
        @Language("PostgreSQL")
        const val TILBAKEKREVING = """
            select
                tb.sak_id                       as sak_id,
                s.fnr                           as fnr,
                s.saksnummer                    as saksnummer,
                u.opprettet                     as startet,
                tb.sist_endret                  as sist_endret,
                tb.saksbehandler_ident          as saksbehandler,
                tb.beslutter_ident              as beslutter,
                false                           as er_underkjent,
                (tb.venter is not null)         as er_satt_på_vent,
                tb.venter->>'grunn'             as vente_begrunnelse,
                (tb.venter->>'gjenopptas')::date as vente_frist,
                null::timestamptz               as venter_til,
                case
                    when tb.status = 'OPPRETTET' then 'OPPRETTET'
                    when tb.status = 'TIL_FORHÅNDSVARSEL' and tb.saksbehandler_ident is not null then 'UNDER_FORHÅNDSVARSLING'
                    when tb.status = 'TIL_FORHÅNDSVARSEL' then 'TIL_FORHÅNDSVARSEL'
                    when tb.status = 'TIL_BEHANDLING' and tb.saksbehandler_ident is not null then 'UNDER_BEHANDLING'
                    when tb.status = 'TIL_BEHANDLING' then 'TIL_BEHANDLING'
                    when tb.beslutter_ident is not null then 'UNDER_GODKJENNING'
                    else 'TIL_GODKJENNING'
                end                             as status,
                tb.totalt_feilutbetalt_beløp    as beløp,
                case when u.rammevedtak_id is not null
                    then 'RAMMEVEDTAK'::text
                    else 'MELDEKORT'::text
                end                             as kilde,
                tb.kravgrunnlag_periode         as kravgrunnlag_periode,
                tb.id                           as id,
                tb.url                          as url
            from tilbakekreving_behandling tb
                join sak s on tb.sak_id = s.id
                join utbetaling u on tb.utbetaling_id = u.id
            where tb.status in ('OPPRETTET', 'TIL_FORHÅNDSVARSEL', 'TIL_BEHANDLING', 'TIL_GODKJENNING')
        """

        /**
         * Radene den innloggede er tildelt, som saksbehandler eller beslutter.
         * Mine-fanen avgrenser basene med dette, og fanetellingen teller det i samme skann som fanens eget antall.
         */
        const val TILDELT_INNLOGGET = "(saksbehandler = :innlogget_saksbehandler or beslutter = :innlogget_saksbehandler)"

        /**
         * Avgrenser en base til radene den innloggede er tildelt.
         * Avgrensningen ligger i basen og ikke i filteret, slik at `totalAntallUfiltrert` betyr «mine i seksjonen» og ikke «alle i fanen».
         * Postgres skyver predikatet ned i basen, så seksjonen leser de samme åpne radene som fanen, via de samme indeksene.
         * Meldekortseksjonen bruker bare [MELDEKORTBEHANDLINGER]: meldekortene fra bruker er aldri tildelt noen, og predikatet kan ikke skyves ned i `union all`-en i [MELDEKORT] fordi armene har ulike kolonnetyper (varchar mot text).
         */
        @Language("PostgreSQL")
        fun tildeltInnlogget(base: String): String = """
            select * from ($base) alle
            where $TILDELT_INNLOGGET
        """

        /**
         * Fanens antall, de klare radene og det samme for radene den innloggede er tildelt, i ett skann av basen.
         * Statusene for klar til behandling og klar til beslutning er parametre, fordi tilbakekreving har egne statuser for de to stegene.
         * Rader på vent telles ikke som klare, fordi en behandling som settes på vent får status klar mens den venter.
         * Statusene kommer fra koden, aldri fra en request.
         */
        @Language("PostgreSQL")
        fun telling(
            base: String,
            klarTilBehandling: String = "KLAR_TIL_BEHANDLING",
            klarTilBeslutning: String = "KLAR_TIL_BESLUTNING",
        ): String {
            val erKlarTilBehandling = "status = '$klarTilBehandling' and not er_satt_på_vent"
            val erKlarTilBeslutning = "status = '$klarTilBeslutning' and not er_satt_på_vent"
            return """
                (
                    select
                        count(*)                                                                    as antall,
                        count(*) filter (where $erKlarTilBehandling)                                as klar_til_behandling,
                        count(*) filter (where $erKlarTilBeslutning)                                as klar_til_beslutning,
                        count(*) filter (where $TILDELT_INNLOGGET)                                  as mine,
                        count(*) filter (where $TILDELT_INNLOGGET and $erKlarTilBehandling)         as mine_klar_til_behandling,
                        count(*) filter (where $TILDELT_INNLOGGET and $erKlarTilBeslutning)         as mine_klar_til_beslutning
                    from ($base) fane
                )
            """
        }

        /** Summen av en kolonne fra [telling] over alle fanene i [hentAntallPerFane]. */
        fun sumAvFanene(kolonne: String): String = listOf("s", "r", "m", "k", "t").joinToString(" + ") { "$it.$kolonne" }

        /**
         * Én nedtrekksliste på benken dekker både saksbehandler og beslutter, så filteret treffer begge.
         * `IKKE_TILDELT` betyr at minst én av rollene er ledig, altså at saksbehandler eller beslutter er tom.
         * `IKKE_TILDELT_SAKSBEHANDLER` treffer raden som ikke har saksbehandler.
         * `IKKE_TILDELT_BESLUTTER` treffer raden som har saksbehandler, men ikke beslutter.
         */
        const val SAKSBEHANDLER_FILTER = """
            (
                :saksbehandler::text is null
                or (:saksbehandler::text = 'IKKE_TILDELT' and (saksbehandler is null or beslutter is null))
                or (:saksbehandler::text = 'IKKE_TILDELT_SAKSBEHANDLER' and saksbehandler is null)
                or (:saksbehandler::text = 'IKKE_TILDELT_BESLUTTER' and saksbehandler is not null and beslutter is null)
                or (:saksbehandler::text not in ('IKKE_TILDELT', 'IKKE_TILDELT_SAKSBEHANDLER', 'IKKE_TILDELT_BESLUTTER')
                    and (saksbehandler = :saksbehandler::text or beslutter = :saksbehandler::text))
            )
        """

        /**
         * Prioriterte rammebehandlinger og meldekortbehandlinger skal alltid ligge øverst, uavhengig av hvilken kolonne og retning saksbehandler sorterer på.
         * Sorteringen saksbehandler har valgt gjelder innad blant de prioriterte og innad blant resten.
         */
        const val PRIORITERTE_FØRST = "(prioritering_begrunnelse is not null) desc"

        /**
         * Alle basespørringene produserer `er_satt_på_vent`, så filteret er felles.
         */
        const val PÅ_VENT_FILTER = "(not :skjul_pa_vent or not er_satt_på_vent)"

        /** Avgrenser fanen til fødselsnumrene i `:personer`, eller slipper alle gjennom når parameteren er null. */
        const val PERSON_FILTER = "(:personer::text[] is null or fnr = any(:personer::text[]))"

        /**
         * Saksbehandler kan ikke beslutte sin egen behandling, så radene hen allerede har sendt til beslutning er støy i køen hens.
         * `is distinct from` i stedet for `<>` fordi en rad uten tildelt saksbehandler aldri skal filtreres bort av dette filteret.
         */
        const val VENTER_PÅ_ANNEN_SAKSBEHANDLER_FILTER = """
            (
                not :skjul_venter_pa_annen_saksbehandler
                or (saksbehandler is distinct from :innlogget_saksbehandler
                and status in ('KLAR_TIL_BESLUTNING', 'UNDER_BESLUTNING'))
                or (beslutter is distinct from :innlogget_saksbehandler
                and status in ('KLAR_TIL_BEHANDLING', 'UNDER_BEHANDLING'))
            )
        """

        /**
         * Samme filter som [VENTER_PÅ_ANNEN_SAKSBEHANDLER_FILTER], men med tilbakekrevingens egne statuser for godkjenningssteget.
         */
        const val TILBAKEKREVING_VENTER_PÅ_ANNEN_SAKSBEHANDLER_FILTER = """
            (
                not :skjul_venter_pa_annen_saksbehandler
                or (saksbehandler is distinct from :innlogget_saksbehandler
                and status in ('TIL_GODKJENNING', 'UNDER_GODKJENNING'))
                or (beslutter is distinct from :innlogget_saksbehandler
                and status in ('TIL_BEHANDLING', 'UNDER_BEHANDLING'))
            )
        """

        const val SØKNADER_FILTER = """
            (:status::text is null or status = :status::text)
            and (:soknadstype::text is null or søknadstype = :soknadstype::text)
            and (:resultat::text is null or resultat = :resultat::text)
            and $SAKSBEHANDLER_FILTER
            and $PÅ_VENT_FILTER
            and $PERSON_FILTER
            and $VENTER_PÅ_ANNEN_SAKSBEHANDLER_FILTER
        """

        const val REVURDERINGER_FILTER = """
            (:status::text is null or status = :status::text)
            and (:resultat::text is null or resultat = :resultat::text)
            and $SAKSBEHANDLER_FILTER
            and $PÅ_VENT_FILTER
            and $PERSON_FILTER
            and $VENTER_PÅ_ANNEN_SAKSBEHANDLER_FILTER
        """

        /**
         * Første innsending og korrigering filtrerer på om raden har minst én meldeperiode av typen, så en rad med begge hører til begge.
         * Rader til etterkontroll hører bare til sin egen type, så de to andre typene utelater dem.
         * TODO: Fjern til_etterkontroll sammen med MELDEKORT_TIL_ETTERKONTROLL.
         */
        const val MELDEKORT_FILTER = """
            (:status::text is null or status = :status::text)
            and (:til_etterkontroll::boolean is null
                or (type = 'MELDEKORT_TIL_ETTERKONTROLL') = :til_etterkontroll::boolean)
            and (not :med_forste_innsending or antall_første_innsendinger > 0)
            and (not :med_korrigering or antall_korrigeringer > 0)
            and $SAKSBEHANDLER_FILTER
            and $PÅ_VENT_FILTER
            and $PERSON_FILTER
            and $VENTER_PÅ_ANNEN_SAKSBEHANDLER_FILTER
        """

        const val KLAGE_FILTER = """
            (:status::text is null or status = :status::text)
            and (:resultat::text is null or resultat = :resultat::text)
            and $SAKSBEHANDLER_FILTER
            and $PÅ_VENT_FILTER
            and $PERSON_FILTER
        """

        const val TILBAKEKREVING_FILTER = """
            (:status::text is null or status = :status::text)
            and (:kilde::text is null or kilde = :kilde::text)
            and beløp >= :minstebelop
            and $SAKSBEHANDLER_FILTER
            and $PÅ_VENT_FILTER
            and $PERSON_FILTER
            and $TILBAKEKREVING_VENTER_PÅ_ANNEN_SAKSBEHANDLER_FILTER
        """
    }
}

/**
 * Sorteringen er alltid `nulls last`: en rad uten verdi i kolonnen det sorteres på, hører nederst uansett retning.
 * Kolonnen sorteres sekundært på `sak_id`, slik at to rader med lik verdi kommer i samme rekkefølge hver gang — uten det ville pagineringen i praksis vært ustabil.
 */
private fun <K : BenkSorteringKolonne> BenkSortering<K>.tilOrderBy(kolonneTilDb: (K) -> String): String =
    "${kolonneTilDb(kolonne)} ${retning.toDbString()} nulls last, sak_id asc"

/**
 * Null-sjekken bor i én funksjon framfor på hvert kallsted, slik at den er ett sted å lese og ett sted å teste.
 */
private fun Enum<*>?.tilParam(): String? = this?.name

/**
 * Parameterne alle fanene deler.
 * `innlogget_saksbehandler` brukes av venter-på-annen-filteret og av [BenkPostgresRepo.tildeltInnlogget]; fanene som ikke bruker det, ignorerer det.
 */
private fun HentBenkKommando<*, *>.tilParams(): Array<Pair<String, Any?>> = arrayOf(
    "saksbehandler" to filtrering.saksbehandler,
    "skjul_pa_vent" to filtrering.skjulPåVent,
    "skjul_venter_pa_annen_saksbehandler" to filtrering.skjulVenterPåAnnenSaksbehandler,
    "innlogget_saksbehandler" to saksbehandler.navIdent,
    "personer" to personer?.map { it.verdi }?.toTypedArray(),
)

private fun <T : Enum<T>> Row.enumOrNull(column: String, entries: List<T>): T? {
    val verdi = stringOrNull(column) ?: return null
    return entries.associateBy { it.name }.getValue(verdi)
}

private fun <T : Enum<T>> Row.enum(column: String, entries: List<T>): T =
    entries.associateBy { it.name }.getValue(string(column))

private fun Row.tilFelles(): BenkBehandlingsfelles = BenkBehandlingsfelles(
    sakId = SakId.fromString(string("sak_id")),
    fnr = Fnr.fromString(string("fnr")),
    saksnummer = Saksnummer(string("saksnummer")),
    startet = localDateTime("startet"),
    sistEndret = localDateTime("sist_endret"),
    saksbehandler = stringOrNull("saksbehandler"),
    beslutter = stringOrNull("beslutter"),
    erUnderkjent = boolean("er_underkjent"),
    ventestatus = BenkVentestatus(
        erSattPåVent = boolean("er_satt_på_vent"),
        begrunnelse = stringOrNull("vente_begrunnelse"),
        frist = localDateOrNull("vente_frist"),
        venterTil = localDateTimeOrNull("venter_til"),
    ),
)

private fun Row.tilPrioritering(): BenkPrioritering? =
    stringOrNull("prioritering_begrunnelse")?.let { BenkPrioritering(it) }

private fun Row.tilFaneantall(fane: String): BenkFaneantall = BenkFaneantall(
    totalt = int("${fane}_antall"),
    klarTilBehandling = int("${fane}_klar_til_behandling"),
    klarTilBeslutning = int("${fane}_klar_til_beslutning"),
)

private fun Row.tilBehandlingsstatus(): BenkBehandlingsstatus =
    enum("status", BenkBehandlingsstatus.entries)

private fun Row.tilSøknadsbehandling(): BenkSøknadsbehandling = BenkSøknadsbehandling(
    felles = tilFelles(),
    id = RammebehandlingId.fromString(string("id")),
    status = tilBehandlingsstatus(),
    søknadstype = enum("søknadstype", BenkSøknadstype.entries),
    kravtidspunkt = localDateTime("kravtidspunkt"),
    resultat = enum("resultat", BenkSøknadsbehandlingResultat.entries),
    vedtaksperiode = periodeOrNull("vedtaksperiode"),
    prioritering = tilPrioritering(),
)

private fun Row.tilRevurdering(): BenkRevurdering = BenkRevurdering(
    felles = tilFelles(),
    id = RammebehandlingId.fromString(string("id")),
    status = tilBehandlingsstatus(),
    resultat = enumOrNull("resultat", BenkRevurderingResultat.entries),
    vedtaksperiode = periodeOrNull("vedtaksperiode"),
    prioritering = tilPrioritering(),
)

private fun Row.tilMeldekort(): BenkMeldekort = BenkMeldekort(
    felles = tilFelles(),
    id = MeldekortId.fromString(string("id")),
    status = tilBehandlingsstatus(),
    type = enum("type", BenkMeldekortType.entries),
    antallFørsteInnsendinger = int("antall_første_innsendinger"),
    antallKorrigeringer = int("antall_korrigeringer"),
    meldeperioder = tilMeldeperioder(),
    prioritering = tilPrioritering(),
)

/**
 * Kjede-id-ene er periode-strenger på formatet «fraOgMed/tilOgMed», og parses direkte framfor å gå via MeldeperiodeKjedeId.
 * Init-blokken der krever fjorten dager fra mandag til søndag, og benken skal ikke feile på en fremtidig kjede som ikke følger det.
 */
private fun Row.tilMeldeperioder(): List<Periode> =
    deserialize<List<String>>(string("meldeperioder")).map { kjedeId ->
        val (fraOgMed, tilOgMed) = kjedeId.split("/")
        Periode(LocalDate.parse(fraOgMed), LocalDate.parse(tilOgMed))
    }

private fun Row.tilKlagebehandling(): BenkKlagebehandling = BenkKlagebehandling(
    felles = tilFelles(),
    id = KlagebehandlingId.fromString(string("id")),
    status = enum("status", BenkKlagebehandlingStatus.entries),
    kravtidspunkt = localDateTime("kravtidspunkt"),
    resultat = enumOrNull("resultat", BenkKlagebehandlingResultat.entries),
)

private fun Row.tilTilbakekreving(): BenkTilbakekreving = BenkTilbakekreving(
    felles = tilFelles(),
    id = TilbakekrevingId.fromString(string("id")),
    status = enum("status", BenkTilbakekrevingStatus.entries),
    beløp = bigDecimal("beløp"),
    kilde = enum("kilde", BenkTilbakekrevingKilde.entries),
    kravgrunnlagPeriode = periode("kravgrunnlag_periode"),
    url = string("url"),
)
