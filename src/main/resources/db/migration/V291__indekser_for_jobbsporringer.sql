-- Indekser for jobbspørringene som dominerte kjøretiden i databasen i prod 29.–30.11.2026, ifølge Query Insights.
-- Jobbene spør hvert 10. sekund, og uten en selektiv indeks gikk hver kjøring gjennom hele meldekortbehandling eller behandling.

-- hentMeldekortvedtakSomSkalDistribueres og hentMeldekortvedtakIderMedNotatSomSkalJournalføres.
-- Filteret på meldekortvedtak treffer nesten alle vedtak, siden eldre vedtak aldri ble distribuert og aldri fikk journalført notat.
-- Det er flagget på meldekortbehandling som er selektivt, for det er bare satt når saksbehandler har valgt det.
-- De partielle indeksene inneholder bare behandlingene med flagget satt, og vedtakene slås opp via meldekort_id.
CREATE INDEX IF NOT EXISTS idx_meldekortbehandling_skal_distribuere_vedtaksbrev
    ON meldekortbehandling (id)
    WHERE skal_distribuere_vedtaksbrev;

CREATE INDEX IF NOT EXISTS idx_meldekortbehandling_skal_journalfore_notat
    ON meldekortbehandling (id)
    WHERE skal_journalfore_notat;

CREATE INDEX IF NOT EXISTS idx_meldekortvedtak_meldekort_id
    ON meldekortvedtak (meldekort_id);

-- hentRammevedtakIderMedNotatSomSkalJournalføres, med samme mønster.
-- Predikatet må være likt uttrykket i spørringen for at planleggeren skal kunne bruke indeksen.
-- Vedtakene slås opp via den unike indeksen rammevedtak_behandling_id_unique.
CREATE INDEX IF NOT EXISTS idx_behandling_skal_journalfore_notat
    ON behandling (id)
    WHERE (skal_journalfore_notat ->> 'vilkårsvurdering')::boolean
       OR (skal_journalfore_notat ->> 'barnetillegg')::boolean;

-- hentBehandlingerTilDatadeling i MeldekortbehandlingPostgresRepo.
-- En behandling er bare med i indeksen fram til den er sendt til datadeling, så indeksen holder seg liten.
-- Predikatet må være likt uttrykket i spørringen for at planleggeren skal kunne bruke indeksen.
CREATE INDEX IF NOT EXISTS idx_meldekortbehandling_ikke_sendt_til_datadeling
    ON meldekortbehandling (opprettet)
    WHERE behandling_sendt_til_datadeling IS NULL
       OR behandling_sendt_til_datadeling < sist_endret;

-- hentSakerKlareForOppslag i UtbetalingsoversiktPostgresRepo, som kjøres én gang per sak som slås opp.
-- Spørringen grupperer alle OK-utbetalinger per sak, og indeksen inneholder alle kolonnene den trenger.
-- Da leses grupperingen fra indeksen i stedet for fra hele utbetalingstabellen.
CREATE INDEX IF NOT EXISTS idx_utbetaling_ok_sak_sendt
    ON utbetaling (sak_id, sendt_til_utbetaling_tidspunkt)
    WHERE status = 'OK';
