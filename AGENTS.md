# AGENTS.md

Dette er Arnes verksted for egne apper. Ikke en plattform, men en felles rigg der det går fort å bygge og dele, og der en agent bygger, drifter og overvåker.

Følg `arnes-stil` for kode, git og tekst. Følg designsystemet i [arneeme/design](https://github.com/arneeme/design), tema `waddle`, for alt som vises.

## Prinsipper

- Riggen skal overleve verktøyet. Kunnskapen ligger her som tekst, med denne filen som hovedfil. Agenten kan byttes ut.
- Arne eier retningen, repoet eier kunnskapen, agenten gjør jobben.
- Bruk administrerte tjenester som er åpen kildekode og helst europeiske, så alt kan flyttes hjem senere.
- Ingen sporing, analyse, reklame eller nettverkskall som ikke trengs for å gjøre jobben.
- Dataene er kjernen, ikke nettsiden. Bygg likevel ikke en felles kjerne før en ny klient trenger den. Det som bare bor på telefonen, blir på telefonen.

## Oppsett

- `android/`: ett Gradle-prosjekt med én modul per app. Kotlin med vanlige Views, ingen Compose og ingen biblioteker.
  - `felles/`: designet (`me.arnee.design`, `res/` med `waddle_*`, `ic_*`, fontene og pingvinen), temaet `Waddle` og `me.arnee.felles.Deler` med tittel, glider, felt og klikkbar rad.
  - `verktoy/` (`me.arnee.verktoy`, heter Nattmodus): lysstyrke, temperatur og rødt filter, tidsplan og hurtigknapp. Pakkenavnet er beholdt så installasjon og adb-tilganger lever videre. adb-tilgangen og tidsplanen forklares bak info-ikonet.
  - `sovn/`: søvntimer. Stopper media og låser skjermen, 40 minutter som standard. Hurtigknapp. Hurtigknappen bruker siste tid som er valgt i appen, 40 minutter til noe annet er valgt.
  - `notater/`: notater og oppgaver som ren tekst i appens filer. Kan synke begge veier med en valgt mappe, for eksempel en Syncthing-mappe. Nyeste fil vinner, og slettinger følger med. Titler leses fra første linje og huskes til filen endres.
  - `avganger/`: neste avganger fra egne stopp, fra Entur sitt åpne API. Siste avganger lagres i `avganger.json` og vises med en gang ved oppstart, uten dem som alt har gått, mens nye hentes. Forsiden viser de tre neste fra hvert stopp. Trykk på et stopp for `StoppActivity` med de 20 neste, klokkeslett, plattform, forsinkelse, innstilte, avvik og bysykler innen 600 meter, der valget huskes per stopp. Lista kan også ha bysykkelstasjoner fra Oslo, Bergen, Trondheim og Kolumbus, med `sykkel:` foran ID-en. Blyanten nederst flytter og fjerner. `Data.kt` eier avgangene og henter dem hvert 30. sekund mens appen vises. `Bysykkel.kt` leser dem fra Entur sitt mobilitets-API og tar bare med fysiske stasjoner med sykler, så Voi, Ryde og bildeling faller ut. Appen bruker ikke posisjonen til telefonen.
  - `utklipp/`: tekst og utklipp mellom telefon og PC. Se Utklipp under. Nøkkelen og meldingene huskes i minnet, og historikken leses i bakgrunnen. PC-oppsettet forklares bak info-ikonet, og appen spør før den bytter kobling.
  - `sms/` (heter Meldinger): SMS- og MMS-app som kan være standard. `Pdu.kt` leser og bygger MMS-pakkene og har tester i `src/test`. `Mms.kt` henter, lagrer og sender gjennom Androids MMS-tjeneste, som selv kjenner operatørens oppsett. Lista lagres i `samtaler.json` med navn, så den vises med en gang ved oppstart, og de tre øverste samtalene hentes på forhånd. En samtale leser bare de 300 nyeste meldingene og laster bare bildene som vises.
  - `vaer/`: været for egne steder fra MET Norge, med stedssøk fra Kartverket. Siste varsel lagres i `varsler.json` og vises med en gang ved oppstart, uten timer som har gått. Været øverst kommer fra MET sitt nåvarsel (nowcast), med vanlig varsel som reserve utenfor Norden.
  - `stille/`: Ikke forstyrr med tidsplan per ukedag og unntak for favoritter eller kontakter. Hurtigknapp.
  - `tall/` (heter Tallspill): tallrunden fra Countdown. Trekker tall og mål med 30 sekunder på klokka, og viser opptil ti løsninger, de korteste først. `Losning.kt` prøver alle veier og har tester i `src/test`. Løseren lager teksten for et regnestykke bare når det er blant de beste.
  - `pass/`: les pass over NFC (PACE med BAC som reserve), sjekk signaturen, lag testpass, og ta imot ZKPassport-forespørsler fra nettsider over broen. Se ZKP under. Passene leses og sjekkes i bakgrunnen, og forespørselen åpner lommeboken én gang i stedet for ved hver oppdatering. Hjelp bak info-ikonet sier hva appen gjør, hva som blir på telefonen og hvordan passet skannes.
  - `digipost/`: send brev i Digipost eller på papir, med vedlegg, faktura, lenke eller avtale. Samtaler med svar fra innboksen, historikk med status og hendelser. Se Digipost under. Statusoppdatering, sending til flere og Digipost-sjekk av kunder går fire om gangen, og Samtaler og Kunder leser filene én gang per visning. Innstillinger har Kom i gang med hva som trengs, og Sjekk skiller feil fil eller passord fra feil hos Digipost.
  - `attester/`: mobilen som admin for attester.no. Se Attester under. Malene til innsendingene hentes samtidig.
  - `tur/`: løp og turer med kart og GPS, uten konto og uten opplasting. Se Tur under. Turer og ruter leses og tolkes i bakgrunnen, og Varmekart husker de forenklede sporene i `varmekart.json`, så bare nye eller endrede GPX-filer leses på nytt.
  - `flo/`: været på Rykkinn og i Haraldseidvågen fra MET, tidevann i vågen fra Kartverket (`vannstand.kartverket.no`, høyde fra sjøkartnull), og sol opp og ned regnet ut på telefonen. Stedene slås opp i Kartverkets stedsnavn første gang og huskes. Har en widget med begge stedene. Stedene og tidevannet hentes samtidig, og siste data fra `oversikt.json` vises med en gang ved oppstart. Været øverst kommer fra MET sitt nåvarsel.
  - `telefon/`: telefonapp som kan være standard. Tastatur, anropslogg og kontakter i `MainActivity`. `Tjeneste` er en `InCallService` som holder samtalene i `Samtaler`, spiller ringetonen og viser varsel med fullskjerm for innkommende. `SamtaleActivity` svarer, legger på, demper, slår på høyttaler, setter på vent og sender tastetoner. Emulatoren ringer inn med `ring <nummer>`. Anropsloggen vises før kontaktene er lest, og navn til ukjente numre slås opp i bakgrunnen. Loggen oppdateres mens den vises, og «Uten kontakt» viser hvert ulagret nummer én gang. Numre lagres med `INSERT` eller `INSERT_OR_EDIT` til Kontakter. `Nummertekst` finner nummeret i tekst som limes inn, og utklippet leses bare når man trykker.
  - `chat/`: chat med en språkmodell i Ollama på en PC i hjemmenettet, over adresse og port. Hver samtale er en vanlig AI-chat; med «Notater» på i samtalen fører appen notater, status og info i tillegg. Samtalene er JSON-filer i appens filer, og import og eksport gir nøyaktig samme fil som kom inn: `Json.kt` leser og skriver uten å endre rekkefølge, tall eller tegn. Samtalen er én side: utgangspunkt, hele historien som et felt du kan redigere, Prøv igjen og Slett siste, skrivefelt og Send (tomt felt fortsetter), neste viktige hendelse, lengdeknapp, og info-trackeren som modellen holder oppdatert og kan lage mal for. Handlinger vises i aksentfarge og replikker i kursiv med egen farge. `Motor.kt` fører tidslinje, personer, steder og åpne tråder i fanene i `notebook`, i biter fra hele historien etter import og hver sjette tur etterpå. Fanen Sammendrag får et kort sammendrag for hver bit på 8000 tegn, og de eldste slås sammen når fanen blir lang. Sammendragene for det som er utenfor historikken, sendes først i samtalen. Gamle avsnitt indekseres med `nomic-embed-text` i Ollama (på CPU, lagret i `.minner`-filer), og de fire som ligner mest på siste tur, sendes med. Brukerens egne faner sendes med til modellen. En fast instruks i Innstillinger gjelder alle samtaler. Lagring skjer i bakgrunnen, og lista leser små `.kort.json`-filer i stedet for hele samtalene. Låses med en firesifret kode. Testene i `src/test` bruker en egen eksempelfil. Innstillinger henter modellene når adressen er lagret, og feil fra Ollama forklares på norsk.
  - `pc/` (heter PC): slår av PC-en hjemme, og slår skjermene av og på. Viser om den svarer, og sender en signatur av passordet og klokkeslettet til `pc/av.py`. Appen lagrer bare en nøkkel laget av passordet. Til den er satt opp, viser appen hva som må installeres på PC-en, og feil forklares på norsk.
  - `logg/` (heter Logg): ta opp tale og få den skrevet ned med dato. `Tjeneste` tar opp som forgrunnstjeneste med mikrofon, så opptaket fortsetter med skjermen av. `Opptak` deler lyden i WAV-biter i `venter/` ved første pause etter 30 sekunder, og senest etter 60. Hver bit sendes med en gang til `pc/logg.py` med en signatur av passordet, klokkeslettet og SHA-256 av lyden, og slettes når teksten er lagret. Bitene fra samme opptak blir ett innslag. Teksten legges i én fil per dag i `logg/`, med klokkeslett per innslag. Opptak som ikke kom fram, blir liggende til du trykker Prøv igjen. Du kan også skrive et innslag selv, og Rediger åpner hele dagen som tekst i `DagActivity`. Etter hvert nytt eller endret innslag sendes hele dagen til `/felter` på PC-en, og svaret lagres i `<dag>.json` og vises under datoen. Feltene står i `Lager.felter`, i dag Tittel på dagen og Høydepunkt. Låses med en firesifret kode som Chat.
  - `kamera/` (heter Kamera): se og styr et Reolink TrackMix over det lokale nettet, og spill av opptak fra minnekortet. Se Kamera under.
  - `waddle/`: Waddle-appen for telefonen: meldinger, kart og SOS med Waddle-gruppen. Kotlin-skjermene ligger her, men nettverkskoden i C++ ligger i ArneeMe/waddleos (`phone/cpp`), fordi den deles med T5-enhetene. CI sjekker ut waddleos ved siden av og bygger den med NDK. Lokalt peker `WADDLEOS` på en waddleos-mappe. Versjonen teller commits både her og i waddleos sin nettverkskode. Etter en endring i waddleos bygges appen på nytt med «Run workflow» eller neste push her. Bygget stopper hvis navnene på funksjonene i `Mesh.kt` ikke passer med C++-koden.
  - `propper/` (heter Ørepropper): styrer ørepropper uten produsentens app: støydemping, gjennomlytting eller normal, batteri og hva trykkene gjør. Hvert merke er en `Driver` (`Enhet.kt`) med egen fil: `Bw.kt` (Bowers & Wilkins, RPC over BLE), `Sennheiser.kt` (GAIA v3 over RFCOMM, Momentum True Wireless 3/4 og Momentum 4) og `Jabra.kt` (GNP over RFCOMM, Elite-serien som 75t). `Propper.kt` eier forbindelsen og køen, og `MainActivity.kt` tegner bare `Tilstand`, så skjermen kan endres uten å røre protokollene. Driverne sender bare kommandoer de kjenner, og farlige kommandoer (fastvare, tilbakestilling, avparing) er sperret. Notater om protokollene ligger i `protokoller/`. Andre parede enheter kan undersøkes uten å skrive noe til dem, som start på nye drivere (B&O har ingen kjent protokoll ennå).
  - `hoyttalere/` (heter Høyttalere): styrer høyttalere fra Bluesound og Sonos på hjemmenettet. Se Høyttalere under.
  - `koder/` (heter Koder): engangskoder (TOTP) for innlogging i to trinn, uten nett. Se Koder under.
  - `kalkulator/` (heter Kalkulator): enkel og avansert modus. `Motor.kt` leser og regner ut stykket med `BigDecimal` og 34 siffer, og viser 12. Funksjoner som sinus går gjennom `Double` med 15. Prosent etter pluss og minus gjelder tallet foran, så 200+10% er 220. Trykk på svaret for brøk, heksadesimalt og binært. Historikken er de 100 siste.
  - `galleri/` (heter Galleri): bilder og video fra `MediaStore`. Se Galleri under.
  - `pdf/` (heter PDF): leser PDF-er med Androids `PdfRenderer`, uten tillatelser. `Sider.kt` tegner sidene i skjermbredde og det synlige utsnittet på nytt når du har zoomet. `Oppsett.kt` regner ut hvor sidene ligger. Mørke sider snur lysheten og beholder fargetonen. `Nylige.kt` husker 30 filer og plassen i dem, men bare når Android gir varig tilgang til fila. Ikke laget: søk, merking av tekst, lenker, skjema og filer med passord.
  - `kontakter/`: kontaktene på telefonen, med redigering, duplikater og vCard. Se Kontakter under.
  - `hjem/` (heter Pingvinhjem): hjemskjerm der pingvinen bor. Se Pingvinhjem under.
  - `nett/` (heter Nett): wifi-signalet, nettene rundt og enhetene på nettet. Se Nett under.
  - `butikk/`: installerer og oppdaterer appene fra releasen `siste`. Lista lagres i `apper.json` og vises med en gang ved oppstart mens ny hentes. Hjelp bak info-ikonet, Åpne-knapp for installerte apper, og apper som ikke er installert kan skjules (lagres på telefonen).
  - `apper.json`: listen over apper. CI bygger bare det som står her, og legger den på releasen med versjon og APK-navn, så Butikk vet hva som finnes. `ikon` er et ikon fra designsystemet og `farge` en ANSI-farge fra temaet. En app som bygges i et annet repo har `kilde` i stedet for `modul`: Butikk henter `<kilde>.apk` og leser versjonen fra `<kilde>.json`. CI legger slike apper i `andre.json` på releasen, ikke i `apper.json`, fordi eldre Butikk krever `versjon` på alle apper i `apper.json`. Waddle (mobilappen i ArneeMe/waddleos) ligger her slik.
  - `ikoner.py`: lager app-ikonet til hver modul fra `apper.json`. Plate i appens farge, symbol og strek, og pingvinen som titter opp fra kanten. Kjør `python3 android/ikoner.py ~/Code/design` og commit det som endrer seg.
- `pc/utklipp.py`: PC-siden av Utklipp.
- `pc/av.py` og `pc/av.service`: PC-siden av PC-appen. Lytter på port 7777, sjekker HMAC-SHA256 av `av:<tid>` med en nøkkel fra passordet (PBKDF2, 200 000 runder), godtar bare signaturer under ett minutt gamle og hver bare én gang, og kjører `systemctl poweroff`. `/skjerm/av` og `/skjerm/pa` slår skjermene av og på med `omarchy-brightness-display`, kjørt som brukeren i Hyprland-økta (funnet i `/run/user/*/hypr`). Nøkkelen ligger i `/etc/pc-av/nokkel`. Kjøres som systemtjeneste, fordi en brukertjeneste ikke får slå av maskinen.
- `pc/logg.py` og `pc/logg.service`: PC-siden av Logg. Lytter på port 7778 og sjekker HMAC-SHA256 av `logg:<tid>:<sha256 av lyden>` på samme måte som `av.py`. Skriver ned med `voxtype transcribe` og Voxtype sitt oppsett. Én nedskriving om gangen. `/felter` tar dagens tekst og feltene og fyller dem ut med Ollama på samme PC (`LOGG_OLLAMA`, standard `http://127.0.0.1:11434`), med JSON-skjema som format. Modellen er `LOGG_MODELL`, ellers den første som ikke er en embed-modell. Signaturen er over `<logg|felter>:<tid>:<sha256 av kroppen>`, og hver signatur godtas bare én gang. Nøkkelen ligger i `~/.config/logg/nokkel`. Kjøres som brukertjeneste, fordi Voxtype og GPU-en hører til brukeren: legg `logg.py` i `~/.local/bin`, kjør `logg.py oppsett`, og `systemctl --user enable --now logg`.
- `.github/workflows/android.yml`: bygger alle apper på hver push. På standard-branchen legger den APK-ene og `apper.json` på releasen `siste`.

## Regler

- Sletting skal kunne angres, eller spørre først. Numre, adresser, koder og tekst skal kunne kopieres, og lister som vokser skal ha søk. Det brukeren har skrevet, skal ikke gå tapt når man går ut.
- Farger, avstand og fonter kommer fra `WaddleTokens` og `WaddleUi`. Ingen hex eller rå tall i UI. Unntaket er Attester, som bruker `AttestTokens` og `Attest`.
- Oppdater designet med `~/Code/design/scripts/sync-app.sh android/felles`, og commit det som endrer seg.
- Siden skal ikke hoppe når noe trykkes. `WaddleUi.screen` bytter innholdet på plass og beholder rullingen. Har skjermen flere sider eller faner, send med `page`, så starter en ny side øverst. Dra ned for å oppdatere er `WaddleUi.refreshable`. Dette er ikke lagt inn i arneeme/design ennå, så `sync-app.sh` vil overskrive det.
- Aldri tegn pingvinen selv. Én per skjerm. Skaler med hele tall uten utjevning.
- UI-tekst er norsk, kort og tørr. Knapper er verb.
- Én app per ting. En ny app er en ny modul: kopier `build.gradle.kts` fra en annen app, bytt navn, legg den i `settings.gradle.kts` og `apper.json` med `ikon` og `farge`, og kjør `ikoner.py`.
- Spør Arne før en app får nye tillatelser.

## Emulator

`emulator/` kjører appene på Android 14 i GitHub Actions og legger skjermbilder og `logg.txt` i utgivelsen `emulator`. Den starter ved push når noe i `emulator/` er endret, også på en gren. Er bare ett annet manus enn `manus.txt` endret, kjøres det. Første linje kan være `# bygg: <moduler>`, og da bygges de fra grenen. Bruk dette før en app som endrer data på telefonen slippes: `kontakter.txt` fant to feil som ingen annen test så.

## Versjoner

`versionCode` er 100 pluss antall commits som rører appens mappe eller `felles`. En app som ikke er endret, får samme versjon, så Butikk melder bare om ekte oppdateringer.

## Installere

Første gang: installer Butikk fra PC-en. Etter det installeres og oppdateres alt fra Butikk.

```bash
curl -L -o butikk.apk https://github.com/arneeme/apps/releases/download/siste/butikk.apk && adb install -r butikk.apk
```

Noen apper trenger tilganger som bare kan gis med adb. Butikk viser kommandoene under hver app. I dag:

```bash
adb shell pm grant me.arnee.verktoy android.permission.WRITE_SECURE_SETTINGS
adb shell appops set me.arnee.verktoy SYSTEM_ALERT_WINDOW allow
```

Søvntimer ber selv om å bli enhetsadministrator, så den kan låse skjermen.

Alle apper signeres med samme nøkkel. Den ligger bare i GitHub-secrets: `NOKKEL_BASE64`, `NOKKEL_ALIAS` og `NOKKEL_PASSORD`. Mister du den, må alle appene avinstalleres før neste versjon kan installeres.

## Utklipp

- Appen lager en kobling første gang: `https://ntfy.sh/<emne>#<nøkkel>`. Den står under Oppsett.
- Teksten krypteres med AES-GCM. Nøkkelen er PBKDF2-SHA256 av alt etter `#`, med emnet som salt. Den delen sendes aldri til serveren.
- ntfy er bare en postkasse og holder meldinger i 12 timer. Hver enhet lagrer sin egen historikk.
- ntfy er åpen kildekode. For å flytte hjem, kjør egen ntfy-server og bytt adressen i koblingen.
- PC: `pip install cryptography`, så `pc/utklipp.py koble '<kobling>'`. Deretter `send <tekst>`, `utklipp`, `les` og `kopier`.

## Digipost

- Appen snakker direkte med REST-API-et til Digipost, uten klientbiblioteket. Formatet er hentet fra `digipost-api-client-java` 18.4.2 og `api_v8.xsd`.
- Hvert kall signeres med virksomhetssertifikatet (.p12): SHA256withRSA over metode, sti, `date`, `x-content-sha256` og `x-digipost-userid`.
- Oppsett i appen: avsender-ID, sertifikat og passord. Produksjon og testmiljø har hvert sitt oppsett, siden testmiljøet bruker egen avsender-ID og eget sertifikat.
- Testmiljøet er `https://api.test.digipost.no`, og appen viser tydelig når det er på.
- Sertifikatet og passordet ligger bare i appens private lager.
- `Digipost.kt` er API-et, `Lager.kt` innstillinger, favoritter og historikk, `Ui.kt` felles tekster og rader.
- Mottaker: navn eller adresse søkes, 11 siffer er fødselsnummer, 9 siffer er org.nr., og tekst med `#` er en Digipost-adresse.
- Filer: PDF, HTML og bilder. Første fil er hoveddokument, resten vedlegg. Appen tar imot filer delt fra andre apper.
- Status for sendte brev hentes fra `/documents/<avsender>/<uuid>/status`.
- Papir: bare papir, papir som reserve, papir hvis ikke åpnet, og be om registrering med papir som reserve. Krever returadresse i innstillingene.
- Ekstra i Digipost er datatypene `invoice`, `externalLink` og `appointment` fra `digipost-data-types`.
- Samtaler slår sammen sendte brev og innboksen (`get_inbox` på `/<avsender>`) etter navn. Innboksen hentes når Samtaler åpnes.
- Papir som reserve er på som standard. Mottakere uten Digipost slår det på av seg selv, og appen stopper sending uten postadresse.
- Flere mottakere: samme brev sendes som én melding per mottaker.
- Dokumentdeling: `share-documents-request` som datatype, status fra `get_share_documents_request_state` på `/<avsender>`, stopp med `additional-data` til `stop_sharing`.
- Varsler: `Varsel.kt` planlegger en jobb med `JobScheduler` som henter innboksen og hendelser, og varsler om nye svar og om brev som åpnes, postlegges eller feiler. Arne sa ja til `POST_NOTIFICATIONS`. Jobben er lagret med `setPersisted`, og Arne sa ja til `RECEIVE_BOOT_COMPLETED` så den overlever omstart. Fra Android 14 krever nettkravet `ACCESS_NETWORK_STATE`, ellers krasjer appen.
- Kunder: `Kunder.kt` lagrer kundelisten i `kunder.json` på telefonen, med Digipost-status, postadresse, gruppe og flettefelt. CSV-import kjenner vanlige kolonnenavn, og ukjente kolonner blir flettefelt.
- `digipost/kunder-eksempel.csv` er en syntetisk kundeliste for testing. Fødselsnumrene er syntetiske (måned + 80) og org.nr. har gyldig kontrollsiffer, men ingen er ekte.
- Sikkerhetskopi: `Kopi.kt` skriver `digipost-kunder.json` og `digipost-kunder.csv` til en valgt mappe hver gang kundelisten endres, og kan hente kundene tilbake. Sertifikat og passord er ikke med.
- Flettebrev: brevtekst skrevet i appen blir PDF per mottaker (`Pdf.kt`, `PdfDocument`). `{felt}` fylles inn i emne, brevtekst, e-postvarsel og faktura. Beløp, KID, konto og forfall hentes fra kunden når feltene i appen er tomme.
- Ikke laget: åpningskvittering, arkiv og batch.
- Sjekk uten Android SDK: kompiler `felles` og `digipost` med Kotlin mot `org.robolectric:android-all` fra Maven Central, og valider meldings-XML mot `api_v8.xsd` og `datatypes.xsd`.

## Attester

Målet er å styre [attester.no](https://github.com/arneeme/attester.no) fra mobilen, og på sikt gjøre det til en egen app.

- Arne sa ja til at appen ikke følger `waddle`. Den følger attester.no: papirhvit bakgrunn, mørk tekst, grønn aksent og serif i overskrifter. Fargene er hentet fra `src/app/style/tokens.ts` i attester.no og ligger i `AttestTokens` i `Attest.kt`. Bare lys modus, som nettsiden. Pingvinen er bare på app-ikonet.
- Innlogging: e-post og passord rett mot Nhost Auth (`/signin/email-password`). Tokenet fornyes med `/token`. Begge ligger i appens private lager.
- `Api.kt` kaller API-et på attester.no med `Bearer`-token, som nettsiden gjør: `/api/me/organizations`, `/api/org/<slug>/submissions` og sletting av én innsending. Feltnavn hentes fra den åpne `/api/org/<slug>/templates/<id>`, siden `/templates` tar med hele PDF-en.
- Utstedelse skjer på nettsiden. PDF-en lages med pdfme i nettleseren, og hashen må være lik den nettsiden lager.
- Ikke laget: varsel om nye innsendinger, og utstedelse i appen med pdfme i en WebView.

## ZKP

Målet er at Pass-appen skal kunne erstatte ZKPassport-appen mot arnee.me/zkp, som bruker `@zkpassport/sdk` 0.22.1 i fast mode.

- `docs/zkp/bro.md`: protokollen mellom SDK og app: lenkeformat, broen, kryptering, meldinger, bevisformat og hva SDK-et sjekker.
- `docs/zkp/kretser.md`: kretsene, input, versjoner, bevismotor og testpass.

Ferdig:
1. Lese pass: PACE (ECDH-GM, P-256 og Brainpool P256) og BAC, DG1 og SOD, sjekk av hash og DSC-signatur. Testet mot ICAO 9303-eksempelet.
2. Testpass fra ZKR, signert med ZKPassport sin publiserte RSA-2048-testnøkkel, slik `createMockPassport` gjør.
3. Broen: secp256k1, AES-GCM, zlib og egen WebSocket-klient. Testet mot vektoren i ZKPassport sin Rust-klient. Appen viser forespørselen og kan avslå.
4. arnee.me (merget i PR [ArneeMe/arneeme#47](https://github.com/ArneeMe/arneeme/pull/47)): knappen «Åpne i Pass» med `zkpassport:///r?`, velg alder, nasjonalitet og navn, testmodus som bryter, og sjekk av at hvert krav har et bevis.

   Pass skanner QR-koden fra siden med kameraet (`SkannActivity`). `Qr.kt` leser QR uten biblioteker og har tester i `src/test` med syntetiske bilder av skjeve, uskarpe og inverterte koder.
5. Bevis: `zkp/` lager bevisene med ZKPassport sin egen kode, `@zkpassport/utils` 0.41.1 for input, `@aztec-foundation/bb.js` 6.0.0 for bevis og kretser 0.23.0, de samme versjonene som SDK 0.22.1 bruker. ZKPassport la om sertifikatregisteret i november 2026, og da sluttet de gamle kretsene å virke. Scope regnes med `getScopeHash` fra `scope` i forespørselen. Arne sa ja til ett unntak fra «ingen biblioteker» for bevis, og det er denne bunten.
   - `zkp/src/bevis.mjs`: `lagBevis` tar DG1 og SOD, bygger input, laster kretser og lager DSC, ID-data, integritet, `compare_age` og `disclose_bytes`.
   - `zkp/web/`: Vite pakker det som en side for WebView. CI bygger den inn i `android/pass/src/main/assets/zkp/`.
   - `BevisMotor.kt`: skjult WebView. Appen serverer siden med COOP og COEP, så bb.js får tråder, og henter kretser, sertifikater og SRS selv med mellomlagring på disk.
   - Testene i `zkp/test/` kjører i CI (`.github/workflows/zkp.yml`): de lager bevis for et ZKR-testpass i Node og i Chrome, og verifiserer dem med SDK 0.14.2 i testmodus. Begge gir `verified: true`.
6. Flyt i appen: lenke fra arnee.me → velg pass → bevisene lages med en gang i bakgrunnen → Del sender `accept`, hvert `proof` og `done`.

Gjenstår:
- Prøve hele flyten på telefonen mot arnee.me i testmodus, og så med ekte pass.
- Ekte pass krever at landets CSCA ligger i ZKPassport sitt register på Ethereum mainnet.
- Fart: grunnbevisene (DSC, ID-data, integritet) avhenger ikke av forespørselen og kan lages når passet leses inn.

## Tur

- Én app for både løp og tur. Løp tar GPS hvert sekund, tur hvert 5. sekund for å spare batteri.
- Kartet er tegnet selv i `Kart.kt`, uten bibliotek: kartbiter fra Kartverket (topo, `cache.kartverket.no`) eller OpenStreetMap, i minnet og i `cacheDir/fliser`.
- GPS leses rett fra `LocationManager`, siden /e/OS ikke har Google-tjenester. `Opptak.kt` er en forgrunnstjeneste med varsel, så opptaket går med skjermen av.
- Arne sa ja til `ACCESS_FINE_LOCATION`, `FOREGROUND_SERVICE_LOCATION`, `POST_NOTIFICATIONS` og `INTERNET`.
- Opptaket skrives fortløpende til `pagaende.txt`, så det overlever at appen blir drept. Da står opptaket på pause med en melding, og Fortsett gir et nytt segment. Android lar ikke en tjeneste hente posisjon om den startes igjen fra bakgrunnen uten bakgrunnstilgang, så den starter ikke av seg selv.
- GPX: lagrede turer har starttid i `<metadata><time>` og opptakstid i `<tur:varighet>`. Har en fil både spor og rute, brukes sporet.
- Lagrede turer er GPX-filer i `turer/`. `turer.json` er en oversikt med sum per tur, så historikken åpner fort. Den bygges på nytt fra GPX-filene om den mangler.
- Kartet tegner sporet som én `Path` i egne koordinater og flytter den med lerretet, så det går jevnt å dra og kaste kartet. Kartbiter dekodes som RGB_565, disk og nett har hver sin kø, og biter som ikke lenger vises, hoppes over.
- Innstillinger sjekker telefonen: presis posisjon, GPS, batterisparing og varsler, med snarvei til hver innstilling.
- GPX åpnes fra filvelgeren, fra «Åpne med» eller fra deling, og blir den aktive ruta. Ruta vises på kartet med hvor mye som er igjen.
- Planlegg (`PlanActivity.kt`, `Ruting.kt`, `Graf.kt`, `Hoyde.kt`): rundtur av valgt lengde, eller rute gjennom punkter du trykker på kartet, med valgfri start og valgfritt tilbake til start. Planlegg spør aldri nettet: ruta regnes ut på telefonen fra nedlastede veier og stier, og høyden fra nedlastede høydeblokker. Mangler området, tilbyr den «Last ned området her», som laster ned én gang. A* finner veien med vekter per veitype, ulikt for løp og tur. Rundtur legger tre punkter i en bue rundt start, straffer veier som er brukt, og justerer radius til lengden treffer innen 10 %. Området kan være opptil 30 km på hver led.
- Ruter (`Ruter.kt`, `RuterActivity.kt`, `RuteActivity.kt`): et bibliotek av ruter med navn og mappe. Rutene er GPX-filer i `ruter/`, og navn, mappe, lengde og stigning står i `ruter.json`. Lagres fra Planlegg, fra en tur, eller rett etter at en GPX-fil er åpnet.
- Last ned område (`OmradeActivity.kt`, `Nedlasting.kt`): henter blokker på 0,5 × 1 grad med veier og stier (`veier_<by>_<bx>.bin`) og høyde (`hoyde_<by>_<bx>.bin`) fra `arnee.me/api/tur/`, og kartbilder z8–15 fra Kartverket, i en forgrunnstjeneste (`dataSync`, Arne sa ja). Alt lagres i `filesDir`. Blokkene bygges en gang i måneden av `turdata.yml` i arneeme-repoet, fra OpenStreetMap (Norge fra Geofabrik) og Kartverkets terrengmodell. Formatet er gzip med varint-deltaer: veitype-kombinasjoner, noder sortert på id, og veier med nodereferanser. Graf.kt leser bare nodene innenfor området som trengs. Tur bruker verken Overpass eller Amazon.
- Del (`Deling.kt`): sender en lenke og GPX-filen. Lenken er `https://arnee.me/tur#v=1&n=<navn>&p=<punkter>`, der punktene er forenklet til 8 m, lagret som forskjeller i 1e-5 grader, zigzag-varint og base64url. Siden er `public/tur.html` i arneeme-repoet. GPX-filen deles gjennom `DelFil`, en liten ContentProvider uten bibliotek. Tur åpner lenker til `arnee.me/tur` og `me.arnee.tur://rute`.
- Send GPX til klokka (`Deling.tilKlokka`): deler bare GPX-filen, uten tekst, så klokkeapper som Gadgetbridge og Garmin Connect tar den imot som fil. Finnes i Planlegg og på en rute.
- Varmekart (`VarmekartActivity.kt`): alle lagrede turer tegnet oppå hverandre i brunoransje med lav dekning og lys kant, forenklet til 5 m. Der du har vært ofte, blir fargen sterkere. Åpnes fra Turer.
- Etter en lagret tur spør Tur om den skal lagres som rute.
- ut.no har ikke noe åpent API. Planlegg åpner ut.no i nettleseren, og GPX-en derfra åpnes med Tur.
- Ikke laget: kart for bruk uten nett, høydeprofil, mellomtider og auto-pause.

## Kamera

- Appen snakker bare med adressen i oppsettet, og bare hvis den er på et privat nett (også Tailscale, 100.64.0.0/10). Utenfra trengs VPN utenfor appen. Kameraets porter skal aldri åpnes mot internett.
- Arne sa ja til `INTERNET` og ukryptert HTTP og RTSP. Begge må være slått på i kameraet. Ikke logg passord, token eller adresser med token.
- `Api.kt` er `/cgi-bin/api.cgi`, med `reolink_aio` som referanse. `Evner.kt` leser `GetAbility`, og appen viser bare det kameraet støtter. Den logger ut når den går i bakgrunnen, siden kameraet har få plasser.
- Tele-linsen vises når `supportAutoTrackStream` er på. Direktebildet er `Preview_01_autotrack` eller kanal 2, og opptakene søkes med `iLogicChannel`. `Kobling.kt` prøver strømmene i tur og orden og husker den som virket.
- `Rtsp.kt` er RTSP over TCP med Digest, `Pakker.kt` setter sammen H.264 og H.265, og `Dekoder.kt` viser bildet med `MediaCodec`. Ingen lyd.
- `Styring.kt` sender `Stop` når knappen slippes eller appen forlates, og prøver tre ganger. Alle kall til kameraet går i én kø i `Okt`, så `Stop` aldri går før starten.
- `Innstilling.kt` er listen over innstillinger i kameraet: lys, bilde, tekst i bildet og lyd. Oppsett viser bare dem kameraet svarer på, og valgene kommer fra `range` i svaret. En ny innstilling er en ny linje der. Hele objektet leses og sendes tilbake med én endring, så resten beholdes.
- `Folsomhet.kt` er følsomheten for bevegelse (1–50), person, kjøretøy og dyr (0–100). Kameraet lagrer bevegelse omvendt, som 51 minus tallet nettsiden viser.
- Oppbygd som en videospiller med bildet øverst i full bredde og kontroller oppå, men med farger, font, ikoner og pingvin fra `waddle`. Kontrollene oppå bildet er alltid mørke (`Video.mork`). Ikonene `v_*` mangler i designsystemet: to er fra pixelarticons (MIT), resten er tegnet på samme rutenett.
- Bildet zoomes med fingrene i `Skjerm`, på telefonen. Kameraets egen zoom brukes ikke. Telefonen på siden gir fullskjerm, også når rotasjonslåsen er på.
- Oversikt og Nærbilde er de to linsene (vid og tele). Opptak bruker linsen du så på, og den andre eller annen oppløsning hvis den er tom.
- `Grense` leser `GetPtzCurPos` mens knappen holdes, og sier fra når kameraet ikke flytter seg mer.
- Historikk: `Tidslinje` viser døgnet med klippene, og `Spiller` har spoling, 10 sekunder fram og tilbake, fart, forrige og neste, og fullskjerm. Neste klipp starter av seg selv.
- Opptak hentes over port 9000 med Reolinks egen protokoll (`Baichuan.kt`), rett til kameraet. Arnes TrackMix svarer på `Search` over HTTP, men ikke på `Playback` og `Download`. De er reserver i `Henting.kt`. Protokollen er skrevet etter `reolink_aio` (MIT), og testserveren `FalskBaichuan` er prøvd mot den.
- `Mediestrom.kt` deler strømmen i bilder og lyd, og `Mp4Skriver.kt` pakker dem i en mp4 uten å kode om. `Mp4.kt` sjekker at filen er hel før den spilles. Svikter det, viser Historikk hvert steg under «Detaljer om feilen», uten passord og token.
- `Mine.kt` er opptakene på telefonen. Last ned og Stjerne lagrer en kopi i `Movies/Kamera` med `MediaStore`, så den også vises i Filer og galleriet, og overlever at minnekortet skrives over. Registeret er `mine.json`. Før Android 10 ligger filene i appens egen mappe, så appen slipper lagringstillatelse.
- Testene i `src/test` bruker `FalsktKamera`, et simulert kamera med HTTP og RTSP. Testvideoene er laget med ffmpeg.
- Ikke prøvd på et ekte kamera ennå: strømadressene, tele-linsen, lagring av posisjoner og nedlasting av klipp.
- Ikke laget: varsler, toveislyd, autosporing, HTTPS og innebygd VPN.

## Høyttalere

- `Merke` er grensesnittet mot et merke, med `Bluos` og `Sonos`. Porten i adressen avgjør hvilket: 1400 er Sonos.
- `Bluos.kt` er BluOS-API-et: HTTP og XML på port 11000, uten innlogging, med `pyblu` som referanse. Bare private adresser godtas.
- `Sonos.kt` er UPnP (SOAP) på port 1400, med `SoCo` som referanse. Én høyttaler kjenner alle i samme anlegg (`GetZoneGroupState`), så resten følger med. Høyttalere som er skjult i et par eller en hjemmekino, vises ikke. Favoritter som ikke er radio, legges bakerst i køen og spilles derfra, så køen ikke tømmes. Sonos har en innstilling som kan slå av UPnP, og da svarer ikke høyttaleren.
- `Finn.kt` finner høyttalerne med mDNS (`_musc._tcp` og `_sonos._tcp`). Svarer ingen på 4 sekunder, prøver den alle adressene i nettet. Adressen kan også skrives inn.
- `Okt.kt` følger hver høyttaler så lenge appen vises, BluOS med lang forespørsel og Sonos hvert andre sekund, og husker adressene per MAC eller UUID. Volumet sendes ett kall om gangen, og bare siste verdi.
- `Side.kt` er felles for skjermene. Den tegner bare på nytt når noe er endret, og aldri mens fingeren er på skjermen. Boksen øverst i `SpillerActivity` har fast høyde, så ingenting flytter seg når kilden byttes.
- Plateomslag hentes bare fra høyttaleren. Omslag som ligger på internett, vises ikke.
- Grupper går bare mellom høyttalere av samme merke.
- `BluosTest` og `SonosTest` bruker falske høyttalere. Ikke prøvd på ekte ennå.
- Ikke laget: søk i musikk, køen, og flere BluOS-spillere i samme boks (`_musp._tcp`).

## Koder

- Tillatelser: bare `CAMERA`, for å skanne. Appen har ikke `INTERNET`.
- `Kode.kt` regner ut kodene etter RFC 6238 og er testet mot eksemplene der. `Lenke.kt` leser `otpauth://`, flytting fra Google Authenticator og filer med slike lenker, som eksport fra Proton Authenticator. HOTP og Steam støttes ikke.
- `Lager.kt` lagrer kodene i `koder.bin`, kryptert med en nøkkel i Android Keystore. Nøkkelen er ikke bundet til skjermlåsen, for da ville kodene gå tapt når låsen byttes.
- `Laast.kt` ber om skjermlåsen når appen åpnes, og igjen etter 30 sekunder borte. Skjermbilder er sperret.
- `Kopi.kt` er sikkerhetskopien: JSON med `salt`, `iv` og `data` i base64. Nøkkelen er PBKDF2-SHA256 av passordet med antallet `runder`, og `data` er AES-256-GCM. Kopien skrives på nytt ved hver endring, og leses tilbake for å sjekke at den kan åpnes.
- `Qr.kt` og `SkannActivity.kt` er kopiert fra `pass`. Rettes en feil i den ene, må den rettes i den andre.

## Nett

- Arne sa ja til posisjon. Android krever `ACCESS_FINE_LOCATION`, og at posisjon er slått på, for å vise navn på nett. Appen leser aldri posisjonen.
- `Wifi.kt` er kanaler, bånd og råd om rolig kanal: støyen er summen av signalet fra andre nett som overlapper, uten egne nett med samme navn. `Graf.kt` tegner dem, ditt nett i aksentfarge og resten i grått. Lista under viser det samme.
- `Enheter.kt` prøver hver adresse i nettet (/24) med ping og seks porter. Navnene kommer fra mDNS, UPnP og navneoppslag hos ruteren. UPnP-beskrivelser hentes bare fra enheten som svarte. Portene i `Porter` sjekkes først når du åpner en enhet.
- Android skjuler MAC-adresser for apper, så produsenten kan ikke slås opp, og enhetene kan ikke kjennes igjen når de bytter adresse.
- Ikke prøvd på telefon ennå. Ikke laget: hastighetstest og varsel om nye enheter.

## Galleri

- Arne sa ja til å lese bilder og video. Appen har ikke `INTERNET`.
- `Media.kt` leser alt fra `MediaStore` og deler det i måneder. `Smaa.kt` henter små bilder, de siste først.
- Slett flytter til Androids papirkurv (`createTrashRequest`), og Android spør brukeren hver gang. Papirkurven ligger under Mapper.
- `VisActivity` er alltid mørk. `Bla.kt` blar mellom bildene og holder bare naboene i minnet. `Foto.kt` dekoder ned til 3200 punkter, og `Film.kt` er bygd opp som spilleren i Kamera: bildet i full bredde, kontroller oppå, 10 sekunder fram og tilbake, spoling og fart.
- Krever Android 11. Ikke prøvd på telefon ennå. Ikke laget: redigering, favoritter og søk.

## Kontakter

- Bruker Androids egen kontaktliste, så Telefon, Meldinger og andre apper ser det samme. Ingen egen lagring og ikke nett. Arne sa ja til `READ_CONTACTS` og `WRITE_CONTACTS`.
- Redigering endrer bare radene som er endret (`endringer` i `Person.kt`). Samme nummer fra flere kilder vises én gang, og alle radene følger med. Kilder som ikke tar imot endringer, som kontakter fra Signal, er låst.
- Duplikater kobles sammen med `AggregationExceptions`. Ingenting slettes, og koblingen kan løses opp fra kontakten.
- `Vcard.kt` skriver 3.0 og leser 2.1, 3.0 og 4.0. Eksporten leses tilbake og telles før appen sier at den er i orden. Import hopper over dem som finnes med samme navn og numre. Grupper følger med som `CATEGORIES`.
- Arkivet er en vanlig kontaktgruppe som heter Arkiv, så det overlever ny installasjon og følger med i eksporten. Arkiverte vises bare i søk, også i Telefon og Meldinger, som leser gruppen selv. Navnet vises fortsatt når de ringer.
- Automatisk opplasting med Proton Drive CLI er utsatt. Den finnes bare for PC.
- Svarer på `INSERT`, `EDIT`, `VIEW`, `PICK` og `INSERT_OR_EDIT`, så andre apper kan bruke den.

## Pingvinhjem

- Skissen Arne godkjente ligger på claude.ai/artifact/YVCkk6HNp2GNQYMJkD4LYH. Klær og vær følger MET, og kan ikke velges.
- Tillatelser: bare `INTERNET`, til været. Stedet velges under Innred. Appen bruker ikke posisjon, og har ikke varseltilgang.
- `Scene.kt` tegner alt i et lite bilde, ett punkt per 3 dp, og `SceneFlate` skalerer det opp uten utjevning, 20 bilder i sekundet mens skjermen vises. Med strømsparing eller uten animasjoner står scenen stille.
- Dykket er en funksjon av framdriften (`stupet` og `settDyp`), og `Scene.kamera` gjør den om til hvor langt ned bildet er. Fingeren styrer bare satsen. Etter 88 dp går resten av seg selv på ett sekund, så hoppet alltid synes. Ingen visning må gå mellom `GONE` og synlig underveis, for da legges hele skjermen ut på nytt og det hakker. Verden, havet og figurene ligger i ferdige bilder, og en egen tråd varmer opp tegningen ved oppstart. Bare tikket hvert 50. ms flytter vær og bølger.
- Figuren er `res/raw/fugl.txt`, en kopi av `penguin.txt` i designet. Arne sa ja til klær: de tegnes som lag oppå, og figuren under endres aldri. `Garderobe` velger klær etter vær, tid og dato.
- Nyttårsaften har festhatt til klokka 02, og 17. mai flosshatt og flagg, begge uansett vær. `FLAGGROD` og `FLAGGBLAA` er flaggets egne farger.
- Fargene i `Farger` er fra `tokens.json` i designet, men flere enn `WaddleTokens` har. Scenen er unntatt regelen om hex.
- Fire måter å finne apper på, alle aktive samtidig og delt i soner: skriv bokstaver over isflaket, sveip opp under det for å dykke, hold på pingvinen for ringen, og dra langs høyre kant for bokstavene. `TegneFlate` eier sonen over isflaket, `Rot` sveipet under.
- Verkstedet ligger til venstre: sveip under isflaket. Det viser alle synlige apper med pakke `me.arnee.`, mest brukte først, og Butikk nederst. `verksted` i `Scene` tegner det, `settSide` flytter lagene, og de følger fingeren som dykket.
- `Vekker` viser neste alarm under været fra klokka 19 til 10, hvis den ringer innen 16 timer. Den leses med `nextAlarmClock`, som ikke krever tillatelse.
- `Tapet` er samme scene som levende bakgrunn. Android viser systembakgrunnen bak appene når man sveiper sakte opp, og uten denne ser man et gammelt bilde der. Brukeren velger den under Innred.
- Ingenting bygges på nytt når man kommer hjem, med mindre `merkeSnor` eller `merkeApper` er endret. Sett tekst med `sett`, som lar være når den er lik, ellers regnes hele skjermen ut hvert sekund.
- Skriving: brukeren skriver hele ordet på én gang, ved siden av eller oppå hverandre. `Bokstav` er et lite nevralt nett (`res/raw/bokstaver.bin`, 23 kB) som gir hver bokstav en sannsynlighet. `les` prøver alle måter å dele strekene i bokstaver på, og veier form, luft og pauser mot navnet på hver app. Tre bokstaver åpner etter et halvt sekund, færre etter et helt. Valglista kommer bare når to apper passer nesten like godt.
- Nettet trenes med `python3 hjem/bokstaver/tren.py` (numpy og scikit-learn) på malene i `former.txt` med tilfeldige variasjoner. Trekkene i `feat` der og `trekk` i `Bokstav.kt` må være like. Test mot ekte håndskrift, ikke egne eksempler: første versjon så bra ut på egne og leste bare halvparten av ekte. MathWriting fra Google har enkeltbokstaver, men lisensen er CC BY-NC-SA, så den brukes til å måle og ikke til å trene.
- Bare ett lag er åpent om gangen. Alt som åpner et nytt lag, kaller `rydd()` først. Den lukker de andre og kaster bokstaver som ennå ikke er tolket.
- Ringen er appene brukeren har valgt under Innred eller dratt til pingvinen. Er ingen valgt, velger `Bruk`.
- Alle lister over apper går gjennom `synlige()` eller `synlig()`, så skjulte apper bare finnes under Skjul apper i søket.
- `Apper.kt` henter appene fra `LauncherApps`, også jobbprofil. Ikonene kommer fra `assets/ikoner.json`, som `hjem/ikoner.py` lager fra ikonpakken i designet og `apper.json`. Kjør den når en app kommer til. Apper uten eget ikon får sitt vanlige på en mørk plate.
- `Bruk` teller hva som åpnes herfra per time på døgnet, og det blir på telefonen. Det styrer Mest brukt og Ring.
- Widgeter er vanlige Android-widgeter, to i bredden. `WaddleWidget` går gjennom visningene i dem og styler hver for seg: mørk bakgrunn, vår skrift, lyse ikoner. Bilder med mange farger, som cover og logoer, røres ikke. Ikke legg et fargefilter over hele widgeten, det ødelegger bildene. Brukeren kan slå det av per widget.
- Alt på snora kan flyttes med hold og dra. `Lager.snor` er rekkefølgen, med nøklene `stopp:<navn>`, `vaer` og widget-ID. `Rekke` holder på plassen til kort som er borte for en stund.
- Spotify viser bare cover og logo i halv bredde, så `medSpiller` legger egne knapper over logoen. `Spiller` snakker med Spotify gjennom `MediaBrowserService`, og ellers med en medieknapp sendt rett til appen, så den ikke starter en annen app. Svarer ikke Spotify innen fire sekunder, åpnes appen.
- Lyd: et kort på snora med volum og lydmeny, og tre fliser i hurtigmenyen (`LydNed`, `LydOpp`, `LydMeny`), siden volumknappene på telefonen til Arne er ødelagt. Ingen tillatelser.
- Avganger og Været framover er egne kort. `HjemProvider` i `avganger` gir de to første stoppene, og svarer bare apper signert med samme nøkkel.
- Krasjer den to ganger på et minutt, viser den en enkel liste over appene i stedet, så telefonen alltid kan brukes.
- Ikke prøvd på telefon ennå. Ikke laget: tall for varsler, ekte tidevann fra Flo, musikk på snora.

## Ikke laget ennå

- Lommebok for kort med strekkoder.

## Sjekk

- CI må være grønn. Lokalt trengs Android SDK: `cd android && ./gradlew assembleRelease`.
- Se på hver app i mørk og lys modus, og med nattmodus på.
- `node ~/Code/design/scripts/check-ai-look.mjs android`.
