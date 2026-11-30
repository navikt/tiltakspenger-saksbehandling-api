# AGENTS.md — tiltakspenger-saksbehandling-api

Dette repoet følger monorepo-konvensjonene i AGENTS.md og Kotlin/JVM-backendkonvensjonene i AGENTS-backend.md — begge i metarepoet `tiltakspenger` (ligger som `..` når repoet er klonet inn i monorepoet, eller som `../tiltakspenger` når dette repoet er klonet for seg selv).
Les disse først.

## Kodestil

- **KDoc og kommentarer: én setning per linje.**
  Hver setning i KDoc (`/** ... */`) og vanlige kommentarer skal stå på sin egen linje, med linjeskift etter punktum, i stedet for flere setninger pakket sammen på én lang linje.
  Dette gir renere diffs og bedre lesbarhet.
  Gjelder også fler-setnings `//`-kommentarer.
  Se den utfyllende regelen i AGENTS-backend.md i metarepoet `tiltakspenger` (seksjonen «Språk og stil») — den gjentas her fordi agenter glipper på den gang på gang.

## Modulgrense

- **Rota er produksjonsappen, og `dev` er modulen for utviklingsimaget.**
  `dev` har bare `implementation(project(":"))` som prosjektavhengighet, og produksjonskoden i rota skal aldri avhenge av `dev`.
  Rota har bare en ikke-transitiv `testImplementation` på `dev`, slik at testene kan bruke dev-rutene.
  Dev-spesifikk kode hører hjemme i `dev`, aldri i rotas hovedkildekode.
  Hovedkildekoden har konfigurasjonen `ProdConfig`, og grensesnittet `EnvironmentConfigProvider` for alt annet.
  I `prod-gcp` brukes `ProdConfig` uten oppslag av providere.
  Alle andre clustere krever nøyaktig én provider for clusteret, lastet med `ServiceLoader`, ellers feiler oppstarten.
  Uten `NAIS_CLUSTER_NAME` brukes provideren for clusteret `lokal`.
  `LocalConfig`, provideren for `lokal` og `META-INF/services`-fila for den ligger bare i `lokal`, så verken prod- eller utviklingsimaget kan starte lokalt.
  `DevConfig`, provideren og `META-INF/services`-fila ligger bare i `dev`, så produksjonsimaget kan ikke starte i dev-gcp.
  `DevApp` avviser alle andre clustere enn dev-gcp, også prod.
  Ruteregistreringen for utviklingsimaget ligger i `DevApp.kt`.
  `GET /sak/{saksnummer}` registreres én gang under Azure AD og bruker samme saksbehandlertilgang i alle miljøer.
  Bare utviklingsimaget godtar også maskintoken på ruten, med krav om klient-ID og med usladdet svar.
  Maskinoppslag bruker `TEST-SAKSBEHANDLER` og rollen `SAKSBEHANDLER` som standard.
  Bruk `testident` én gang for å velge `TEST-SAKSBEHANDLER` eller `TEST-BESLUTTER`, og gjenta `rolle` for hver ønsket `Saksbehandlerrolle`.
  Parametrene kan overstyres uavhengig av hverandre.
  Tomme eller ugyldige verdier gir 400.
  Ved vellykket maskinoppslag skriver appen operasjonen, klient-ID, testident og roller på INFO-nivå i vanlig applogg, uten saks- eller personopplysninger.
  Saksoppslagets felles rute ligger i `sak/infra/routes/saksoppslag/`, og utviklingstilgangen ligger i `dev/sak/infra/route/saksoppslag/`.
  Ved oppstart henter `ktorSetup` `TilgangskontrollService`, `AuditService`, `Clock` og `PersonService` fra `ApplicationContext` og gir dem som eksplisitte avhengigheter til `opprettSaksoppslagstilgang`.
  Tilgangen den lager, gjelder både `GET /sak/{saksnummer}` og `POST /sak`, og produksjon og lokal kjøring bruker `standardtilgangForSaksoppslag`.
  Oppdragstilstandsruten ligger i `dev/sak/infra/route/oppdragstilstand/`.
  Oppdragstilstandsruten registreres i dev og lokalt, men bare `registrerUtviklingsruter` aktiverer maskintilgang.
  Saksbehandleroppslag krever Texas-rolle og persontilgang, mens maskinoppslag bruker verifisert systemidentitet og klient-ID uten å slå opp saksbehandlerens persontilgang.
  Begge rutene bruker klient-ID i auditloggen for maskinoppslag og deler maskintilgangen i `dev/sak/infra/route/maskinoppslag/`.
  I utviklingsimaget avviser `GET /sak/{saksnummer}`, `POST /sak` og oppdragstilstandsruten hele kallet med 403 når sakens fnr, fnr det ble søkt på eller en historisk ident fra PDL har under 32 i sifrene for måned, og med 500 når PDL feiler.
  Ved `POST /sak` på fnr avvises ikke-syntetisk fnr med samme 403 etter personinnsyn og før saken slås opp, uten databaseoppslag eller kall til PDL.
  For øvrige oppslag kjøres sperren etter persontilgang og audit og før svaret bygges, og sakens fnr kontrolleres før PDL kalles.
  Sperren ligger i `dev/person/` og deles med utbetaldataruten, slik at hvert oppslag henter identene fra PDL høyst én gang.
  Produksjon og lokal kjøring har ikke sperren, og lokal registrerer oppdragstilstandsruten uten den.
  I dev avviser også henting av saksopplysninger oppslag mot Utbetaldata med samme krav om syntetiske identer, kontrollert via `EnvironmentConfig.kontrollerIdentForUtbetaldata`.
  Utbetaldataruten `GET /sak/{saksnummer}/utbetaldata` ligger i `dev/utbetaling/infra/route/`, og bare `registrerUtviklingsruter` registrerer den.
  Maskintoken på utbetaldataruten krever klient-ID og applikasjonsrollen `hent_utbetaldata`, som bare `azure-token-generator` får i dev, og uten rollen avvises kallet i stedet for å falle tilbake på testident eller saksbehandlertilgang.
  Saksbehandler på utbetaldataruten krever en rolle i `ROLLER_MED_PERSONINNSYN` og persontilgang.
  Etter persontilgang og audit krever ruten at sakens fnr og alle historiske identer fra PDL har 32 eller høyere i sifrene for måned, og ellers avvises hele kallet med 403 uten kildekall og uten fnr i logg eller feilsvar.
  Oppslaget bruker forespurt periode som utbetalingsperiode, filtrerer på posteringsdato og avgrenser ytelsene til sakens behandlingsgrunnlagsperioder.
  Mangler saken behandlingsgrunnlag, svarer ruten med tomme utbetalinger uten kildekall.
  `:dev:verifiserDevDistribusjon` kjører i `check` og kontrollerer at utviklingsdistribusjonen inneholder de samme JAR-filene som produksjon pluss én egen JAR.
  Kontrollen feiler hvis produksjon inneholder dev-pakken eller hvis JAR-fila fra `dev` overlapper med klasser og ressurser fra produksjon.
  Den feiler også hvis en produksjons-JAR har `META-INF/services`-fila for `EnvironmentConfigProvider`, eller hvis JAR-fila fra `dev` ikke registrerer nøyaktig én provider fra dev-pakken.
  Distribusjonskontrollen feiler dessuten hvis en JAR i produksjons- eller utviklingsdistribusjonen har lokalpakken, `db/lokal` eller `logback.local.xml`, eller hvis en av distribusjonene har rotas testfixtures-JAR.

## Pakkestruktur

- **Databaserelaterte filer ligger under `<domene>/infra/repo/`.**
  Db-mapping hører til domenet den lagrer, ikke til en delt db-pakke.
  Portene (repo-grensesnittene) ligger sammen med domenekoden de tilhører — `<domene>/domene/` der vertikalen har en slik pakke, ellers `<domene>/` — og implementasjonen i `<domene>/infra/repo/`.
  Det finnes ingen `ports`-pakke; porten er domenekode, ikke et eget lag.
- **Repo som nås fra en service må ha et interface.**
  Grensesnittet heter `<Noe>Repo` og ligger i domenet, implementasjonen `<Noe>PostgresRepo` og ligger i `<domene>/infra/repo/`.
  Et `PostgresRepo` uten interface er lov, men da må det være et `object`, og alle funksjonene må ta inn en `Session` eller `TransactionalSession`.
  De to typene er infrastruktur, så et slikt repo kan i praksis bare kalles fra infralaget.
- **`felles` er domenekode, `infra` er infrastruktur.**
  De to pakkene ligger side om side rett under `no.nav.tiltakspenger.saksbehandling`, og `felles` skal verken ha en `infra`-underpakke eller importere infrastruktur.
  Mapping av en felles domenetype er infrastruktur selv om typen den mapper er felles, og hører derfor hjemme under `infra` — ikke ved siden av typen.
  Håndheves av `FellesErDomenepakkeKonsistTest`, som har en whitelist-ratchet for det som gjenstår.
- **Kode som kun brukes ved lokal kjøring ligger i `lokal`-pakka i modulen `lokal`.**
  Det gjelder `LokalMain`, `LokalComposeMain`, `LocalConfig`, `LocalApplicationContext`, lokale fakes og lokale dev-endepunkter.
  Under `lokal` speiles prodstrukturen (`lokal/<domene>/infra/route/` osv.), og hvert dev-endepunkt ligger i sin egen fil.
  `lokal` avhenger av rota, `dev` og rotas testfixtures, og verken rotas hovedkode eller `dev` skal avhenge av `lokal`.
  Fakes og testdata som deles mellom testene og `lokal`, ligger i `src/testFixtures`.
  Rota har `lokal` bare som ikke-transitiv `testRuntimeOnly`, slik at testene kan laste `LocalConfig` uten å kompilere mot modulen.
  Testene og testfixtures skal ikke referere til noe i `lokal`.
  Håndheves av `LokalKodeKonsistTest`.
  `./gradlew :lokal:run` starter `LokalMain` med fakes.
  Compose bygger imaget fra `lokal/Dockerfile` etter `./gradlew :lokal:installDist`, og imaget har eget inngangspunkt i `LokalComposeMain` med ekte klienter mot tjenestene i Compose.
  Endrer du modulens plassering, distribusjon eller oppstartskrav, må `docker-compose.yml` i metarepoet oppdateres sammen med API-et.

## Sladding av personopplysninger

Sladdelaget ligger i `infra/route/Sladding.kt` med tilhørende `<DTO>Sladding.kt` ved siden av hver DTO.
Personopplysninger og saksbehandlerfritekst sladdes for alle brukere uten minst én fagrolle i `ROLLER_MED_PERSONINNSYN`.
Maskinoppslaget i dev gir en usladdet respons.
Nye DTO-felter med personopplysninger eller fritekst må alltid legges inn i sladdelaget.
Endepunkter for brev i PDF-format støtter ikke sladding og avviser forespørsler uten fagrolle med 403.
Laget verifiseres med enhetstester av DTO-utvidelsene og route-tester som kontrollerer fravær av sensitive data i JSON-responsen.

## Whitelister i konsistregler

En whitelist er en arbeidsliste, ikke et smutthull, og den skal kunne leses fra begge kanter.

- **Fila som står i whitelisten har en TODO** som sier hvilken regel den er unntatt fra, at unntaket ikke er målet, og hva som skal til for å komme ut.
  Begrunnelsen bor i fila og ikke i regelen, slik at den som åpner fila ser den.
- **Oppføringen i whitelisten peker tilbake på den TODO-en** med én linje, i stedet for å gjenta begrunnelsen.
- **Er unntaket permanent, sier oppføringen det eksplisitt** og forklarer hvorfor, i stedet for å peke på en TODO som aldri skal tas.
  Slike skal det være svært få av; er du i tvil, er den ikke permanent.
- **Ratchet-testen tvinger en ryddet fil ut av whitelisten**, så en oppføring kan ikke bli stående og stilltiende dekke over et nytt brudd.

## Testtaksonomi

Taksonomien — prodstier, aggregat-disiplin og filter-krykka som motbilde — står i AGENTS-backend.md i metarepoet `tiltakspenger` (seksjonen «Testtaksonomi: prodstier og aggregat-disiplin»).
Slik ser den ut i dette repoet:

- **Prodstien er `withTestApplicationContextAndPostgres`** i `common/TestApplicationContextEx.kt`, sammen med route-byggerne.
  All testtilstand bygges gjennom den; `TestDataHelper`-universet er revet, og testsuiten har én databasecontainer.
  Rene db-typer uten prodsti bruker `withMigratedDb`-hjelperen i samme fil (`PeriodeDbTest` er eneste bruker).
- **Aggregat-tester** merkes med `@IsolatedDatabaseTest` og `runIsolated = true`.
  Konvensjonen om at de to alltid følges ad, håndheves av `IsolatedDatabaseTestKonvensjonTest`.
  `MeldekortvedtakAggregatTest` er mønsterfila.
- **`AggregatspørringKonsistTest` håndhever punkt 3 i taksonomien:** `hent*(limit)`-metodene på repo-portene kalles kun fra `*AggregatTest`-filer og fake-repoer, og `Int.MAX_VALUE` skal aldri sendes som limit.
  Metodenavnene utledes fra `*Repo`-grensesnittene, så en ny jobbspørring dekkes automatisk.
  Whitelisten i fila er arbeidslista for det som gjenstår, og en fil som er ryddet må ut av den — testen feiler ellers.
- **Jobber som følger en iverksettelse slås av og på med `JobberEtterIverksettelse`** i route-byggerne.
  Skal en test observere en kø, må jobben som tømmer køen slås av — ellers er køen alltid tom når testen ser på den.
- **Negative databasetester** ligger i `*NegativTest`-filer; `MeldekortvedtakPostgresRepoNegativTest` er mønsteret.
- **Rene db-typer uten domeneflyt** er den andre unntakskategorien; `PeriodeDbTest` er eksempelet her.
- **Dekningsgaten krever 100 % både linje- og grendekning (`CoverageUnit.LINE` og `CoverageUnit.BRANCH`) på hele databaselaget** — se `databaselagMedDekningskrav` i `build.gradle.kts`.
  Hver gren i et vilkår må altså være truffet begge veier av testene — nullable felter begge veier, `rowsAffected > 0` både med og uten treff, og hver `when`-arm.
  De to gatene står side om side fordi de fanger ulike hull: full grendekning sier ingenting om en linje uten grener, og full linjedekning sier ingenting om hvilken vei et vilkår ble tatt.
  De samme gatene krever full dekning for de utvalgte HTTP-klientene og alle klassene i pakkene oppført i `rutepakkerMedDekningskrav` i `build.gradle.kts`.
  Databaselaget dekkes av to mønstre: alt som ligger under en `infra/repo`-pakke uansett dybde (inkludert `*DbJson`-filene), og alt som heter `*Repo` uansett hvor det ligger.
  Kover matcher på fullt klassenavn, og `*` dekker også punktum — det finnes ingen `**`, og det trengs ikke.
  Ny kode i databaselaget er altså dekket som standard, og skal ikke legges til for hånd.
  Eneste unntak er `DataSourceSetup` og `FlywayMigrate`, som er bootstrap og ikke databaselag; de står i `bootstrapUtenforDekningskravet` med begrunnelse.
  `check` genererer XML-rapporten og kontrollerer at hver rutepakke har minst én klasse i den.
  Kjør `./gradlew koverHtmlReport` for å generere HTML-rapporten.
- **Testhjelpere som ikke hører i prodkoden ligger i `*TestEx.kt` ved siden av typen de gjelder.**
  `BegrunnelseTestEx.kt` og `BarnetilleggTestEx.kt` er bekvemmelighetskonstruktører som companion-extensions, `StatistikkTestEx.kt` og `TiltaksdeltakerHendelseTestEx.kt` er databaseoppslag kun tester trenger.
  Repoet har null `@TestOnly` i `src/main`, og det skal det fortsette å ha.
- **Rene mappinger testes som enhetstester som låser fast den lagrede strengen eller json-en**, ikke bare rundturen — se «Row hører i databasetesten, ren mapping i enhetstesten» i AGENTS-backend.md i metarepoet `tiltakspenger`.
  `HjemmelForOpphørDbTest` og `TiltakDeltakerstatusDbTest` er mønsterfilene.

## Utbetalingskvitteringer

Kvitteringer på Kafka lagres rått og behandles per id med vedvarende backoff.
Den rå innboksmodellen og den typede domenekvitteringen holdes atskilt.
Infrastrukturen tolker meldingsformatet, mens én jobb orkestrerer kobling og behandling.
V2-kvitteringer kobles gjennom linjereferansene til sak og utbetaling uten å endre utbetalingsstatus.
UUID-formatet brukes ikke som versjonssjekk.
V3-nøkler med prefikset `utbetaling_` beholder direkte kobling før innholdet tolkes, og ugyldig nøkkel eller ukjent utbetaling gir fortsatt feil.
For andre kvitteringer uten lagret utbetalings-ID leser jobben gyldige linjereferanser før den validerer hele kvitteringen.
Når ingen referanser treffer en lokal utbetaling, markerer jobben kvitteringen som behandlet uten kobling eller statusendring.
Jobben beholder rådata og forsøkshistorikk, og gir fortsatt feil ved tomt innhold eller uleselig JSON.
Når minst én referanse treffer, krever jobben at innholdet er gyldig og at alle referansene peker på samme utbetaling.
En lagret kobling kontrolleres mot utbetalingen og saken, også når referansene mangler.
Oppslaget krever at utbetalingen er lagret, uavhengig av om den er markert som sendt.
Status og ferdigmarkering lagres i samme transaksjon, og en feilende kvittering blokkerer høyere offset for samme nøkkel i samme topic og partisjon.
Samme utbetalingsnøkkel forutsettes stabilt partisjonert.
Eksisterende utbetalingsalarmer dekker også permanente kvitteringsfeil, langvarige forbigående feil og manglende kvitteringer.
Se [oppfølging av utbetalinger](docs/utbetaling.md) for feilhåndtering og varsling.

## Simulering av utbetalinger

Simulering velger klient ut fra sakens lagrede `Oppdragsversjon`, ikke miljø eller om saken har en tidligere utbetaling.
V2 fortsetter å bruke Utsjekk sin eksisterende simulering og statusflyt.
V3 bruker Hel Veds direkte `POST /api/simulering` med hele sakstilstanden og `dryrun = true`.
V3-simulering har 130 sekunders timeout, og ukjente svar eller feilstatus skal aldri behandles som ingen endring eller utløse automatisk V2-fallback.

## Statistikk til datavarehuset

Les [`docs/statistikk/README.md`](docs/statistikk/README.md) før du endrer statistikktabellene, DTO-ene under `statistikk/` eller hendelsene som skrives.
Bare Team Sak og Team Spenn leser tabellene, så en feil synes ikke hos oss; avklar derfor nye verdier og kolonner med dem først.

## Lokal testdata

- Hvordan du oppretter en meldekortbehandling og en klagebehandling lokalt (scripts, curl og GUI fra A til Å, både digital og papir søknad) er dokumentert i frontend-repoet: [`../tiltakspenger-saksbehandling/docs/opprette-behandlinger-lokalt.md`](../tiltakspenger-saksbehandling/docs/opprette-behandlinger-lokalt.md).
- Kjørbare script ligger i [`../tiltakspenger-saksbehandling/scripts/testdata/`](../tiltakspenger-saksbehandling/scripts/testdata/) og kjører mot `LokalMain` på `http://localhost:8080`.
