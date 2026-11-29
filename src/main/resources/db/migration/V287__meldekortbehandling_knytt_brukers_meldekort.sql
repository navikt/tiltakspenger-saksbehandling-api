-- Knytter manuelle meldekortbehandlinger fra før koblingene ble innført til meldekortene fra bruker som de behandlet.
-- En manuell behandling behandlet meldekortene på kjedene sine som var mottatt før den sist ble sendt til beslutning, og som ikke er knyttet til en tidligere behandling.
-- En åpen behandling knyttes til de ukoblede meldekortene på kjedene sine som var mottatt før den sist ble endret.
-- Appen knytter de ukoblede meldekortene når behandlingen lagres, og saksbehandler kan ikke ha sett meldekort som kom etterpå.
-- Meldekort mottatt senere blir stående ukoblet, slik at de vises i benken og knyttes til behandlingen neste gang den lagres.
-- sist_endret endres også når behandlingen blant annet tildeles, overtas eller legges tilbake, så grensen kan bli noe senere enn siste lagring.
--
-- Avbrutte behandlinger behandler også meldekortene de er knyttet til, slik at de ikke tas med i neste behandling.
-- En avbrutt behandling knyttes til meldekortene på kjedene sine som var mottatt før den ble sendt til beslutning, eller før den ble avbrutt om tidspunktet for sendingen mangler.
-- Appen nuller sendt_til_beslutning ved avbrytelse, så i praksis gjelder avbrytelsestidspunktet.
-- Behandlinger som ble avbrutt av en rammeiverksettelse, ble lagret uten avbrytelsen.
-- For dem brukes sist_endret, som ble satt til avbrytelsestidspunktet og ikke endres etterpå.
--
-- Et ukoblet meldekort knyttes til den første manuelle eller avbrutte behandlingen av kjeden, sortert på frist, som det var mottatt før.
-- En kjede kan bare ha én åpen behandling om gangen, så fristene følger rekkefølgen behandlingene av kjeden ble avsluttet i, med en åpen behandling sist.
-- Den åpne behandlingen er sist også med sist_endret som frist, siden den ble opprettet eller utvidet med kjeden etter at forrige behandling av kjeden var avsluttet.
-- Opprettet følger ikke den rekkefølgen, siden en eldre åpen behandling kan utvides med en kjede som en nyere behandling allerede har behandlet.
-- Automatiske behandlinger er allerede knyttet til meldekortet de behandlet, og knyttes ikke til flere.
-- Et meldekort er erstattet når en nyere innsending for kjeden er behandlet automatisk, og knyttes ikke til behandlinger med frist etter den automatiske iverksettelsen.
-- Det er samme regel som appen bruker når den knytter ubehandlede meldekort til en behandling.
-- Et erstattet meldekort blir stående ukoblet, men vises ikke i benken.
--
-- avbruttTidspunkt er en LocalDateTime uten tidssone, som appen skriver i JVM-ens tidssone.
-- Castes den til timestamptz i sesjonen Flyway kjører i, tolkes den i samme tidssone som appen lagrer de andre tidspunktene med.
-- En sesjon med annen tidssone gir feil frist, så migreringen skal ikke kjøres for hånd.
--
-- Eksisterende koblinger beholdes, og meldekort som allerede er knyttet til en behandling, knyttes ikke på nytt.
-- Migreringen kan dermed kjøres flere ganger uten å endre resultatet.
WITH behandling_av_kjede AS (
    SELECT m.id,
           m.sak_id,
           m.opprettet,
           m.status,
           meldeperiode ->> 'kjedeId' AS kjede_id,
           meldeperiode -> 'brukersMeldekortIder' AS brukers_meldekort_ider,
           CASE
               WHEN m.status IN ('KLAR_TIL_BEHANDLING', 'UNDER_BEHANDLING') THEN m.sist_endret
               WHEN m.status = 'AVBRUTT' THEN coalesce(m.sendt_til_beslutning, (m.avbrutt ->> 'avbruttTidspunkt')::timestamptz, m.sist_endret)
               ELSE m.sendt_til_beslutning
           END AS frist
    FROM meldekortbehandling m
    CROSS JOIN jsonb_array_elements(m.meldeperioder) AS meldeperiode
),
koblet AS (
    SELECT brukers_meldekort_id
    FROM behandling_av_kjede b
    CROSS JOIN jsonb_array_elements_text(b.brukers_meldekort_ider) AS brukers_meldekort_id
),
automatisk_behandlet AS (
    SELECT mb.sak_id,
           mb.meldeperiode_kjede_id,
           mb.mottatt,
           m.iverksatt_tidspunkt
    FROM meldekortbehandling m
    CROSS JOIN jsonb_array_elements(m.meldeperioder) AS meldeperiode
    CROSS JOIN jsonb_array_elements_text(meldeperiode -> 'brukersMeldekortIder') AS k(brukers_meldekort_id)
    JOIN meldekort_bruker mb ON mb.id = k.brukers_meldekort_id
    WHERE m.status = 'AUTOMATISK_BEHANDLET'
),
ny_kobling AS (
    SELECT DISTINCT ON (mb.id) mb.id AS brukers_meldekort_id,
                               b.id AS meldekortbehandling_id,
                               b.kjede_id
    FROM meldekort_bruker mb
    JOIN behandling_av_kjede b
        ON b.sak_id = mb.sak_id
        AND b.kjede_id = mb.meldeperiode_kjede_id
        AND mb.mottatt < b.frist
    WHERE b.status <> 'AUTOMATISK_BEHANDLET'
      AND NOT EXISTS (SELECT 1 FROM koblet WHERE koblet.brukers_meldekort_id = mb.id)
      AND NOT EXISTS (
          SELECT 1
          FROM automatisk_behandlet nyere
          WHERE nyere.sak_id = mb.sak_id
            AND nyere.meldeperiode_kjede_id = mb.meldeperiode_kjede_id
            AND nyere.mottatt > mb.mottatt
            AND nyere.iverksatt_tidspunkt < b.frist
      )
    ORDER BY mb.id, b.frist, b.opprettet, b.id
),
-- Bygger de nye listene med joins framfor korrelerte underspørringer per meldeperiode.
-- Med `OR` mellom to korrelerte `IN` skannet Postgres hele meldekort_bruker for hver meldeperiode, og migreringen tok 7,5 minutter mot 35k manuelle behandlinger.
-- Listene for meldeperiodene uten nye koblinger bygges på samme måte, slik at alle meldeperiodene i en oppdatert behandling sorteres likt.
kobling AS (
    SELECT b.id AS meldekortbehandling_id,
           b.kjede_id,
           k.brukers_meldekort_id
    FROM behandling_av_kjede b
    CROSS JOIN jsonb_array_elements_text(b.brukers_meldekort_ider) AS k(brukers_meldekort_id)
    WHERE b.id IN (SELECT meldekortbehandling_id FROM ny_kobling)
    UNION
    SELECT meldekortbehandling_id, kjede_id, brukers_meldekort_id
    FROM ny_kobling
),
ny_liste AS (
    SELECT k.meldekortbehandling_id,
           k.kjede_id,
           jsonb_agg(mb.id ORDER BY mb.mottatt, mb.id) AS brukers_meldekort_ider
    FROM kobling k
    JOIN meldekort_bruker mb ON mb.id = k.brukers_meldekort_id
    GROUP BY k.meldekortbehandling_id, k.kjede_id
),
nye_meldeperioder AS (
    SELECT m.id,
           jsonb_agg(
               jsonb_set(t.meldeperiode, '{brukersMeldekortIder}', coalesce(n.brukers_meldekort_ider, '[]'::jsonb))
               ORDER BY t.ordinalitet
           ) AS meldeperioder
    FROM meldekortbehandling m
    CROSS JOIN jsonb_array_elements(m.meldeperioder) WITH ORDINALITY AS t(meldeperiode, ordinalitet)
    LEFT JOIN ny_liste n
        ON n.meldekortbehandling_id = m.id
        AND n.kjede_id = t.meldeperiode ->> 'kjedeId'
    WHERE m.id IN (SELECT meldekortbehandling_id FROM ny_kobling)
    GROUP BY m.id
)
UPDATE meldekortbehandling m
SET meldeperioder = n.meldeperioder
FROM nye_meldeperioder n
WHERE m.id = n.id;
