# Oppfølging av utbetalinger

## Kilder og kontakt

| Område | Dokumentasjon | Kontrakt og kildekode |
| --- | --- | --- |
| V3-utbetaling på Kafka | [Opprett utbetaling](https://helved-docs.intern.dev.nav.no/kom_i_gang/opprett_utbetaling) | [AsyncAPI](https://github.com/navikt/helved-docs/blob/main/public/asyncapi-spec.yml), [betalingsmodell for tiltakspenger](https://github.com/navikt/helved-utbetaling/blob/main/models/main/models/TpDto.kt), [Kafka-mottaker](https://github.com/navikt/helved-utbetaling/blob/main/apps/abetal/main/abetal/Kafka.kt) |
| Status på Kafka | [Sjekk status på utbetaling](https://helved-docs.intern.dev.nav.no/kom_i_gang/sjekk_status_pa_utbetaling) | [Statusmodell](https://github.com/navikt/helved-utbetaling/blob/main/models/main/models/Status.kt), [statusproduksjon fra Oppdrag](https://github.com/navikt/helved-utbetaling/blob/main/apps/urskog/main/urskog/Kafka.kt) |
| Synkron V3-simulering | [Simuler en utbetaling](https://helved-docs.intern.dev.nav.no/kom_i_gang/simuler_en_utbetaling) | [HTTP-endepunktet](https://github.com/navikt/helved-utbetaling/blob/main/apps/simulering/main/simulering/DryrunRoutes.kt), [responsmodellene](https://github.com/navikt/helved-utbetaling/blob/main/models/main/models/Simulering.kt) |
| V2 over REST | [Iverksetting](https://helved-docs.intern.dev.nav.no/v2/doc/), [status](https://helved-docs.intern.dev.nav.no/v2/doc/status), [simulering](https://helved-docs.intern.dev.nav.no/v2/doc/simulering) | [Utsjekk](https://github.com/navikt/helved-utbetaling/tree/main/apps/utsjekk) |

Eierteamet nås i [#team-hel-ved](https://nav-it.slack.com/archives/C06SJTR2X3L) og finnes i [Teamkatalogen](https://teamkatalogen.nav.no/team/93e78ae9-babc-452c-965d-e7dc67af8612).
Se også vår [Kafka-producer](../src/main/kotlin/no/nav/tiltakspenger/saksbehandling/utbetaling/infra/kafka/UtbetalingKafkaProducer.kt), [statusconsumer](../src/main/kotlin/no/nav/tiltakspenger/saksbehandling/utbetaling/infra/kafka/HelvedStatusConsumer.kt) og [alarmregler](../.nais/alerts.yml).

AsyncAPI beskriver topic-navnet `tiltakspenger.utbetaling.v1` og UUID som meldingsnøkkel.
Integrasjonen vår bruker `tpts.utbetaling-v1` med `utbetaling_<ULID>` som nøkkel; topic-navnet samsvarer med [mottakeren til Hel Ved](https://github.com/navikt/helved-utbetaling/blob/main/apps/abetal/main/abetal/Kafka.kt).
Dokumentasjonen og den kjørende kontrakten må derfor ikke antas å være identiske på disse punktene.

## Oversikt

Versjon 2 sender utbetalinger og henter status over REST.
Versjon 3 sender utbetalinger på Kafka og lagrer relevante statusmeldinger rått i `utbetalingskvittering` før offset bekreftes.
Kafka-metadata hindrer at samme melding lagres flere ganger og bestemmer kørekkefølgen.
Kvitterings-ID-en er en ULID-identitet; Kafka-offset, ikke ULID eller mottakstidspunkt, avgjør rekkefølgen.
Versjon 3 bruker `utbetaling_<ULID>` som Kafka-nøkkel, slik at kvitteringen kan kobles direkte til utbetalingen.
For versjon 2 er Kafka-nøkkelen intern i Utsjekk; koblingen bruker i stedet `detaljer.linjer[].behandlingId`, som inneholder henvisningene vi sender.
Henvisningen er de siste 15 ULID-tegnene fra utbetalings-id-en.
Oppslaget vurderer alle referansene og krever en entydig kobling til utbetaling og sak; nøkkelens UUID-format brukes ikke til å avgjøre om kvitteringen gjelder V2.
En koblet V2-kvittering lagres uten å endre utbetalingsstatus.
V2 REST-sending, simulering og statuspolling er uendret.

## Sending på versjon 3

Versjon 3 lagrer den ferdige JSON-meldingen i en egen transaksjon før første Kafka-forsøk.
Første lagring vinner; senere forsøk gjenbruker den lagrede teksten og samme utbetalingsnøkkel.
Dersom sendingen lykkes og database-commit feiler, sendes nøyaktig samme melding ved neste forsøk, også om sakens ident er endret.
Dette garanterer likt meldingsinnhold, ikke at Kafka leverer meldingen bare én gang.
Feil ved lagring før sending hindrer Kafka-forsøket.
Versjon 2 er uendret.

## Kontrollberegning før sending

Før sending beregner jobben utbetalingen på nytt fra behandlingen som er beregningskilden.
Formålet er å fange opp utilsiktede eller ondsinnede endringer av den lagrede beregningen i databasen.
Kontrollberegningen bruker sakens vedtak slik de var før vedtaket for utbetalingen ble opprettet.
For meldekort beregnes dagene i meldekortbehandlingen, og for rammebehandlinger beregnes resultatet av behandlingen.
Det ordinære beløpet og barnetillegget sammenlignes for hver dag i hver meldeperiode, ikke bare totalbeløpet, så også endringer som går i null fanges.
Kontrollen gjelder bare beløpene, så tiltakstype, dagstatus, id-er og beregningstidspunkt sammenlignes ikke.
En beregningsdag med negativt beløp eller barnetillegg kan heller ikke leses fra databasen.
Endres satsene eller beregningsreglene mens en utbetaling venter på sending, kan kontrollen slå ut uten at noe er galt.
Kontrollen dekker ikke endringer i grunnlaget for beregningen, som meldekortdagene eller innvilgelsesperiodene.
Inntil vi har sett i prod at kontrollen ikke gir falske positiver, logges avvik og feil bare som feil, og utbetalingen sendes likevel.

## Maksbeløp per meldeperiode

Etter kontrollberegningen kontrollerer jobben hele requesten til Hel Ved, også meldeperiodene som er kopiert fra forrige utbetaling.
For versjon 3 er det den lagrede requesten som kontrolleres, siden det er den som sendes.
Ingen meldeperiode kan ha et høyere totalbeløp enn full sats pluss barnetillegg for 20 barn for alle 14 dagene, med satsene som gjelder for hver dag.
En utbetalingsperiode som ligger utenfor meldeperioden sin, gir også treff.

## Kontroll av alle utbetalingslinjene

Requesten til Hel Ved inneholder også linjene for meldeperiodene som ikke er beregnet på nytt, kopiert fra den lagrede requesten til forrige utbetaling.
For å fange endringer i de lagrede requestene kontrollberegner jobben alle utbetalingene i kjeden på saken fram til og med utbetalingen som sendes.
Den siste kontrollberegningen av hver meldeperiode gjøres om til utbetalingslinjer, og beløpene i disse sammenlignes med alle linjene i requesten per ukedag og barnetillegg.
Stønadstypen sammenlignes ikke.
For versjon 3 er det den lagrede requesten som kontrolleres.
Eldre utbetalinger kontrollberegnes med dagens satser og regler, så kontrollen kan slå ut uten at noe er galt.
Avvik og feil i denne kontrollen logges også bare som feil, og utbetalingen sendes likevel.
Begge kontrollberegningene utløser i tillegg alarmen **Kontrollberegning av utbetaling har feilet!**.

## Når en kontroll slår ut

Kontrollberegningene stopper ikke sendingen.
Avvik og feil i dem logges som feil og varsles straks med alarmen **Kontrollberegning av utbetaling har feilet!**, men utbetalingen er da allerede sendt, så avviket må undersøkes og eventuelt rettes i etterkant.
Er requesten over maksbeløpet, sendes ikke utbetalingen, og det logges en feil ved hver kjøring til årsaken er undersøkt og rettet manuelt.
Utbetalingen blir liggende først i køen og kan dermed forsinke andre utbetalinger, men vi forventer at kontrollen svært sjelden eller aldri slår ut.
En stoppet utbetaling på versjon 3 fanges av alarmen for utbetalinger som ikke har gått ok etter 3 dager.
For versjon 2 er feilloggen eneste varsel, siden den alarmen bare følger opp utbetalinger som er sendt.

## Synkron simulering

Sakens lagrede oppdragsversjon avgjør hvilken simuleringsklient som brukes, også før første utbetaling.
Versjon 3 bruker simuleringstjenestens `POST /api/simulering` med hele sakstilstanden og `dryrun = true`.
Tjenesten bruker Kafka internt, men returnerer resultatet i HTTP-svaret.
Hel Ved velger responsformatet `v1` for tiltakspenger; `info` med `OK_UTEN_ENDRING` betyr ingen endring.
Klienten har 130 sekunders timeout for å gi rom for tjenestens ventetid på inntil 120 sekunder.
Ukjente svar og feil blir ikke tolket som ingen endring, og det finnes ingen automatisk overgang til V2 ved feil.
Versjon 2 beholder eksisterende endepunkt og flyt.

## Migrering fra versjon 2 til versjon 3

`POST /sak/{sakId}/migrer-til-oppdragsversjon-3` flytter en sak fra versjon 2 til versjon 3.
Rutene er åpne for alle saksbehandlerroller, men `MigrerTilOppdragsversjon3Service` avviser kallene i prod.
Alle utbetalingene i saken må være sendt og kvittert OK; ellers svarer ruten 409 og saken er uendret.
Kolonnen `sak.oppdragsmigrering` viser hvor langt migreringen har kommet:

| Tilstand | Oppdragsversjon | Betydning |
| --- | --- | --- |
| tom | 2 eller 3 | Ingen migrering; ny sak på versjon 3 har også tom tilstand. |
| `SPERRET` | 2 | Utbetalingene er sperret, og Hel Ved har ikke svart OK på migreringen. |
| `MIGRERT_HOS_HEL_VED` | 3 | Hel Ved har svart OK, men kontrollsimuleringen har ikke vist at kjedene er tatt opp. |
| `FERDIG` | 3 | Sperren er opphevet. |

`SPERRET` og `MIGRERT_HOS_HEL_VED` gjør at `SendUtbetalingerJobb` hopper over saken og at simuleringen svarer 409 med koden `saken_migreres`.
Sendingen leser tilstanden på nytt under lås på sakraden, så en utbetaling hentet før sperren eller byttet sendes ikke på feil versjon.
Ruten setter først `SPERRET`.
Deretter kaller den Hel Veds `POST /api/iverksetting/v2/migrate` og bytter saken til versjon 3.
Feiler Hel Ved, står saken sperret på versjon 2: 423 gir 409, og andre feil gir 502.
En sak uten utbetalinger byttes bare hos oss, siden Hel Ved ikke har noen kjeder å videreføre.
Hel Ved svarer OK også når saken allerede er migrert hos dem, så migreringen kan kjøres på nytt etter en feil.

Jobben `saksbehandling-jobb-opphev-utbetalingssperrer` opphever sperren.
Hel Ved sender de migrerte kjedene videre asynkront og sier ikke fra når de er tatt opp, så jobben simulerer den siste sendte utbetalingen på nytt på versjon 3 med sakstilstanden vi sendte den med.
Har Hel Ved tatt opp kjedene, svarer abetal `OK_UTEN_ENDRING`; mangler de, simuleres utbetalingen som nye kjeder, og svaret viser en ny utbetaling.
Bare ingen endring opphever sperren; ved endring eller feil i simuleringen står sperren til neste kjøring.
Har saken ventet lengre enn `Oppdragstilstand.FORVENTET_TID_HOS_HEL_VED` (én time) siden Hel Ved svarte OK, logges det som feil.
En sak uten sendte utbetalinger simuleres ikke.
Gir Hel Ved oss en status for migreringen, kan jobben bruke den i stedet for simuleringen.
I dev kan du kalle migreringsruten med `?opphevSperrenStraks=true` for å sette tilstanden `FERDIG` rett etter OK fra Hel Ved, uten kontrollsimulering.
Migreringen er fortsatt avslått i prod, også når parameteren er satt.

## Kvitteringer og nye forsøk

`RåUtbetalingskvittering` representerer innboksmeldingen, med rå nøkkel og innhold, behandlingstilstand og eventuelle koblinger.
Mapperen i infra skiller mellom status og simulering, og bevarer referansene som trengs for oppslaget.
Etter kobling brukes den typede domenemodellen `Utbetalingskvittering`, uten rå Kafka-nøkkel eller JSON i statusbehandlingen.
Det er fortsatt én jobb; modellskillet gir separate steg for tolkning, kobling og behandling, ikke separate køer.

`BehandleUtbetalingskvitteringerJobb` behandler kvitteringer i numerisk offset-rekkefølge innen topic og partisjon.
En ubehandlet kvittering blokkerer høyere offset for samme nøkkel i samme topic og partisjon, også mens den venter på neste forsøk.
Ulike nøkler og null-nøkler blokkerer ikke hverandre.
Dette forutsetter at samme utbetalingsnøkkel konsekvent havner i samme Kafka-partisjon.
Kafka gir ingen rekkefølge på tvers av partisjoner; sorteringen mellom partisjoner i køen er deterministisk, ikke en global meldingsrekkefølge.
Statusen og ferdigmarkeringen lagres i samme transaksjon.
En sen `MOTTATT` eller `HOS_OPPDRAG` skal ikke overskrive en terminal utbetalingsstatus.
Simuleringer og kvitteringer for kjente utbetalinger på versjon 2 markeres som behandlet uten å endre utbetalingen.
Når Kafka-nøkkelen peker på en kjent utbetaling, kobles kvitteringen til saken før innholdet tolkes.
Koblingen til sak og utbetaling lagres også ved ugyldig innhold eller når den senere statusbehandlingen rulles tilbake og prøves på nytt.
Rå lagring fra konsumenten krever ingen sakskobling.

For kvitteringer uten V3-nøkkel eller lagret utbetalings-ID leser jobben gyldige linjereferanser før den validerer hele kvitteringen.
Når ingen referanser treffer en lokal utbetaling, markerer jobben kvitteringen som behandlet uten kobling eller statusendring.
Dette gjelder også når referanser mangler eller linjene har feil format.
Jobben beholder rådata og forsøkshistorikk og fjerner aktive feilmarkeringer.
Tomt innhold og uleselig JSON gir fortsatt feil.
Utbetalingen lagres før sending i begge versjoner, så oppslaget kan gjøres før utbetalingen er markert som sendt.
Når minst én referanse treffer, krever jobben at innholdet er gyldig og at alle referansene peker på samme utbetaling og sak.
Blandinger av egne og fremmede eller ugyldige referanser gir feil og beholdes for nye forsøk og varsling.
Jobben kontrollerer en lagret kobling mot utbetalingen og saken og gir feil ved avvik.
En kjent sak kan bevares selv om utbetalingskoblingen ikke er entydig.
Jobben slår opp V3-nøkler med prefikset `utbetaling_` direkte og gir feil ved ugyldig nøkkel eller ukjent utbetaling.

Ved feil beholdes kvitteringen som ubehandlet med feiltype, klassifisering og `Forsøkshistorikk`.
Ventetidene er 1, 5, 15 og 30 minutter, deretter 1, 2, 4, 8, 12 og 24 timer.
Videre forsøk venter ett døgn hver gang.
Ventetiden overlever omstart.
Kvitteringer med feil blokkerer høyere offset for samme nøkkel i samme topic og partisjon, men ikke andre nøkler eller partisjoner.

Ugyldig nøkkel, manglende innhold og ugyldig meldingsformat krever at kode eller data rettes.
Manglende utbetaling og uventede tekniske feil behandles som forbigående feil.
Også permanente feil prøves på nytt etter backoff, slik at rettede data eller kode tas i bruk uten at meldingen må publiseres på nytt.
Et nytt behandlingsforsøk sender aldri utbetalingen på nytt til Hel Ved.

`FEILET` er en behandlet feilkvittering, ikke en teknisk feil i kvitteringsjobben.
Utbetalingen får `FeiletMotOppdrag` og krever manuell oppfølging.
En senere kvittering kan oppdatere statusen.
HTTP-feilkoden i meldingen brukes ikke som løfte om at Hel Ved prøver utbetalingen på nytt.

## Eksisterende alarmer

- **Utbetaling har feilet!** omfatter feilede utbetalinger og permanente feil i ubehandlede kvitteringer.
- **Utbetaling har ikke gått ok etter 3 dager!** omfatter utbetalinger uten OK tre dager etter opprettelse, også usendte utbetalinger og utbetalinger uten kvittering, samt forbigående kvitteringsfeil tre dager etter mottak.
- **Kontrollberegning av utbetaling har feilet!** (critical) omfatter avvik og feil i kontrollberegningen av utbetalingen og av hele kjeden før sending.
  Kontrollene stopper ikke utbetalingen, så et avvik telles normalt bare én gang, og alarmen går over når vinduet på ti minutter er utløpt.

For versjon 3 leses avvikene fra databasen ved hver jobbkjøring, også når køen er tom eller kvitteringene venter på neste forsøk.
De eksisterende alarmtellerne økes så lenge avvikene finnes; de teller observasjoner, ikke unike utbetalinger.
Dermed fortsetter varslingen etter omstart og under lang backoff, og stopper når avvikene er rettet og alarmens ti minutters vindu er utløpt.
Varslingen for versjon 2 er uendret.

Bruk `kvitteringId`, `utbetalingId`, `sakId` og `saksnummer` i loggene for å finne avviket.
Vanlig logg viser kvitterings-ID, topic, partisjon og offset, slik at meldingen kan finnes i Peisen også når koblingen til utbetalingen feiler.
Rå meldinger og feil som kan inneholde personopplysninger finnes bare i databasen og sikkerloggen.
Ved manglende kvittering må Hel Ved bekrefte utfallet før eventuell ny sending.
Rett årsaken før kvitteringen behandles på nytt; ikke merk en feil som ferdig bare for å dempe alarmen.
