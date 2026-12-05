# Trepart API

## OpenRouter och Venice · serverfritt läge (0.8)

Appen öppnar en fristående textchatt som anropar vald leverantör direkt från telefonen. Ingen datorserver behövs. API-appen innehåller inget datorläge.

1. **⋯ → OpenRouter eller Venice → Lägg till API-nyckel**. Nyckeln krypteras med AES-GCM och en icke-exporterbar nyckel i Android Keystore. Android-backup är avstängd för appen. Nyckeln finns inte i APK:n eller samtalshistoriken.
2. Modellistan hämtas från OpenRouters autentiserade `GET /api/v1/models/user`. Returnerade textmodeller som stöder chat/completions visas, sökbara på namn och modell-ID, med listpris för input/output. Kontots leverantörsinställningar, integritetsinställningar och guardrails påverkar listan. Listan garanterar inte saldo eller tillgänglig kapacitet för ett visst anrop. Uppdatera den under **⋯**.
3. **＋** skapar ett samtal med 1–8 AI-deltagare (förvalt fyra). Välj varje deltagares modell, unika namn och korta roll. Samma modell får användas flera gånger med olika roller. Rollförslag finns för moderator, kritiker, idéspruta, faktagranskare och sammanfattare; texten kan ändras.
4. **Deltagare · roller · svarsordning** visar ordningen. **↑** flyttar deltagaren ett steg upp. Deltagare kan läggas till, ändras och tas bort under samtalet. Gamla svar behåller sitt dåvarande namn/modell.
5. **Alla i turordning** eller en utvald deltagare svarar en gång per omgång. Efter varje svar får nästa modell det uppdaterade samtalsutdraget. **Fortsätt** startar en ny omgång utan ett nytt användarmeddelande. Moderatorrollen fördelar inte turer automatiskt; den valda ordningen gäller.

**Stopp** avbryter anslutningen och hindrar följande deltagare från att anropas. Redan påbörjade anrop kan debiteras även om inget svar visas. Färdiga svar sparas efter varje deltagare. Vid fel stannar omgången utan automatiska återförsök; välj den misslyckade deltagaren och tryck Fortsätt. Svaren visas när respektive modell är klar, inte token för token. Anrop görs medan appens process lever; ingen bakgrundstjänst ingår.

**Förbrukning:** standard är 600 output-tokens per deltagare och högst 40 senaste meddelanden inom 16 000 tecken per anrop. Äldre meddelanden utelämnas från anropet men finns kvar lokalt. Modellen och statusraden informeras när historik utelämnas. Inga meddelanden kapas mitt i texten; ett enskilt för stort senaste meddelande avvisas före anropet. Rollinstruktioner tillkommer utanför teckengränsen. Gränsen är inte en exakt tokenräkning och modellens kontextgräns gäller också. Output-gränsen kan inkludera reasoning; höj den om en reasoningmodell inte lämnar något textsvar. Gränserna ändras under **⋯ → Tokenbudget och historik**. Rapporterade input/output-tokens och kostnad i USD visas under varje svar när API:t returnerar dem. Modellistans priser är baspriser, inte en garanterad total kostnad.

Samtal, deltagare och modellkatalog sparas i appens privata lagring. OpenRouter-historiken är separat från datorlägets serverhistorik. Text skickas till OpenRouter och den valda leverantören. Direktläget har **textchatt samt Markdown- och textbilagor**. PDF, Word, bilder och datorlägets särskilda domarfunktion ingår inte. En sammanfattare kan väljas som vanlig deltagare.

Bygg: `./build.sh`. APK: `out/Trepart-API.apk`. Samma paket-ID och signeringsnyckel används vid uppdatering. Ange `ANDROID_SDK_ROOT` (eller `ANDROID_JAR` och `BUILD_TOOLS_DIR`) för att peka på ett installerat Android SDK.

Verifiering: `tests/run.sh` kontrollerar talaridentitet, roller, kronologi, kontext för nästa deltagare, gränser och bevarande av sparad historik (13 kontroller). APK byggd, signaturverifierad och installerad på Pixel 10 Pro den 28 november 2026. Startvy, deltagarlista med fem AI-platser och inställningsmeny verifierade via Androids UI-hierarki. Riktigt OpenRouter-anrop kräver användarens nyckel och är ännu inte verifierat. Tidigare kombinerade APK:er finns i serverprojektets `android/backups/`.

API-referens: https://openrouter.ai/docs/api/api-reference/models/list-models-filtered-by-user-provider-preferences-privacy-settings-and-guardrails


## Inriktning

En användare och flera AI-deltagare, med egna API-nycklar till tjänster som erbjuder flera modeller. OpenRouter och Venice är implementerade. Deltagare kan använda olika leverantörer i samma samtal. Ingen lokal server krävs. Paket-ID `se.calz.trepart` behålls för att bevara befintlig OpenRouter-nyckel och samtal på telefonen; appnamnet är Trepart API. Endast HTTPS tillåts.

Batchmodeller filtreras och kontrolleras före anrop; JSON-null behandlas som tomt svar. 22 automatiska kontroller finns i `tests/run.sh`.

## Venice (0.4)

**⋯ → Venice → Hämta modellista** fungerar utan konto. Katalogen är då offentlig och garanterar inte att en framtida nyckel har tillgång till samtliga modeller. Efter att en nyckel sparats hämtas katalogen autentiserat. Välj sedan **Deltagare → deltagare → leverantör Venice → modell**. Ingen nyckel behövs för att förbereda deltagaren; förkontrollen kräver rätt leverantörs nyckel innan någon i omgången anropas. OpenRouter och Venice har separata krypterade nyckelposter och modellcache. Gamla deltagare utan leverantörsfält fortsätter använda OpenRouter.

Venice använder `https://api.venice.ai/api/v1/models?type=text` och `/chat/completions`. Namn, integritetsnivå, kontext och priser läses ur `model_spec`. Venice-priser per miljon tokens normaliseras till samma enhet som OpenRouter. Bildmodeller och offline-modeller filtreras bort. `venice_parameters.include_venice_system_prompt=false` gör att deltagarens egna rollinstruktioner används utan Venices extra systemprompt. Inga webbsökningar eller andra verktyg aktiveras.

Modellistan visar Venices märkning Private/Anonymiserad. **Trepart aktiverar inte E2EE eller verifierar TEE-attestering.** E2EE-kapabla modeller märks uttryckligen med att E2EE inte aktiveras. I blandade samtal får också övriga valda leverantörer samtalsutdraget. Menyn **Om integritet** förklarar detta.

`ChatProvider.java` normaliserar kataloger och bygger leverantörsspecifika anrop. `ProviderApi.java` skickar HTTP-anrop till fasta HTTPS-adresser med omdirigeringar avstängda; endast den valda tjänstens nyckel används. Venice-fel med strängformat och OpenRouter-fel med objektformat stöds.

Verifiering: 22 tidigare kontroller + 33 nya API-/leverantörskontroller passerar (`tests/run.sh`, `tests/providers.sh`). De nya testerna använder simulerade HTTP-svar samt två modellposter hämtade ur Venices offentliga katalog den 28 november 2026. Den riktiga offentliga katalogen kunde hämtas utan nyckel och innehöll 145 textmodeller. Testerna täcker värd/nyckelval, blandad sekvens, prisomräkning, gamla deltagare, null/batch-regressioner, fel och avbrott. Inget autentiserat Venice-chattanrop har verifierats eftersom konto saknas. APK 0.4 installerad på Pixel 10 Pro; telefonen var låst vid första UI-kontrollen.

Källor: https://docs.venice.ai/api-reference/endpoint/models/list och https://docs.venice.ai/api-reference/endpoint/chat/completions

## Markdown- och textfiler (0.5)

Tryck **＋ Bifoga .md / .txt**, välj en eller flera filer, skriv din fråga och välj **Alla i turordning**. Valda filer visas vid skrivfältet och tas bort med × innan sändning. Filen läses på telefonen och texten skickas till varje vald modell. Tom fråga med bifogad fil ger uppmaningen att analysera filerna utifrån deltagarens roll. **Fortsätt** skickar inte oskickade filer; använd Skicka först.

Filtexten sparas på användarmeddelandet i den lokala historiken. Ett tryck på filnamnet öppnar en läsbar förhandsvisning. Samtliga bifogade dokument skickas i sin helhet till varje deltagare och på senare följdfrågor, även när själva användarmeddelandet har fallit utanför chattens historikgräns. Frågan som följde med filerna inkluderas också. Senare modeller ser även tidigare modellers svar inom den vanliga historikgränsen. Dokumenten skickas som analysunderlag i ett användarmeddelande, inte som systeminstruktioner.

Stöd: `.md`, `.markdown`, `.txt` i UTF-8, inklusive UTF-8 BOM. Högst 256 kB per fil, tio filer och sammanlagt 60 000 tecken filtext per samtal. Felaktig kodning, binärdata, tomma filer och överskridna gränser avvisas utan trunkering. Om någon fil i ett urval misslyckas läggs inga av de nyvalda filerna till; redan valda filer och frågan behålls. Byte/skapande av samtal tömmer oskickade filer. Originalfilen på enheten ändras inte.

Filtexten ligger **utanför** den vanliga historikgränsen och räknas som input vid varje anrop. Modellens egen kontextgräns kan fortfarande överskridas. Ingen uppladdning sker förrän Skicka trycks. De lokala dokumentkopiorna finns kvar i historiken; börja nytt samtal om de inte längre ska skickas. Oskickade filval är tillfälliga och kan försvinna om Android avslutar appens process.

Verifiering: totalt 84 kontroller passerar (22 tidigare kärnkontroller, 33 leverantörs-/API-kontroller, 29 filkontroller). Filtesterna kör läsning → sparad/återläst JSON → fyra växelvisa OpenRouter/Venice-anrop genom riktig prompt- och HTTP-klientkod med simulerade HTTP-svar. De verifierar komplett oförändrad fil hos alla fyra, föregående svar, följdfrågor, historikklippning, kodning och storleksgränser. APK 0.5 byggd, signerad och installerad på Pixel 10 Pro. Telefonen var låst vid UI-kontrollen; filväljaren och ett verkligt betalt analysanrop är ännu inte verifierade på enheten.

## Material och delning (0.6)

Under chatten finns **Klistra in text** och **Välj fil**. Inklistring öppnar en separat dokumenteditor med valfritt namn. Texten behandlas precis som en textbilaga; frågan skrivs separat i chatten. Dokumentkort visar namn, teckenantal och UTF-8-storlek samt **Visa** och **Ta bort**. Sändknappen heter **Fråga alla** eller **Fråga AI** beroende på valt svarsläge.

Androids delningsmeny kan skicka text eller en/flera textfiler till Trepart API (`ACTION_SEND`/`ACTION_SEND_MULTIPLE`, `text/*`, `application/markdown`, `application/octet-stream`). Trepart ber användaren välja aktuellt eller nytt samtal. Nytt samtal återanvänder den aktuella deltagaruppsättningen om sådan finns. Materialet blir ett oskickat utkast; ingen modell anropas vid delning. Länkar som delas som text behandlas som text och hämtas inte automatiskt. Dokument-URI:er måste använda `content://` och källappen måste ge läsåtkomst. Format- och storlekskontrollen är densamma som för filväljaren.

Aktiviteten använder `singleTask` och hanterar nya delningar med `onNewIntent`. Delning som anländer under en pågående omgång väntar tills appen är ledig. Textfråga och dokumentutkast sparas per samtal när appen pausas och vid import; de återläses vid återöppning/samtalsbyte. Androids normala textmeny används för själva inklistringen; appen läser inte urklipp automatiskt.

Verifiering: 91 kontroller passerar, inklusive sju nya fall för inklistrad/delad text, namn, storleksgräns och kombinerade dokument. APK 0.6 byggd, signerad och installerad på Pixel 10 Pro. Knapparna Klistra in text, Välj fil, Fråga alla och separat frågefält verifierades på enheten. Ett ACTION_SEND med ofarlig testtext nådde mottagningsdialogen i den redan öppna aktiviteten. Telefonen låstes innan hela kort-/importflödet kunde verifieras. Inga betalda modellanrop användes.

Efter upplåsning verifierades dokumentkortet och korrekt förhandsvisning av ACTION_SEND-testtexten. Utkastet överlevde Home → force-stop → omstart av appen. Testkortet togs bort med Ta bort och inklistringsformulärets namn-/textfält samt importknapp verifierades. Inga frågor skickades till AI-modellerna under UI-testet.

## Första start och utseende (0.7)

En ny installation visar **Välkommen till Trepart** med nyckelfält för OpenRouter och Venice. En eller båda kan läggas till direkt. **Spara och fortsätt** sparar dem krypterat och hämtar respektive modellkatalog; fel för en tjänst hindrar inte att den andra katalogen hämtas. **Senare** går vidare utan nyckel. När katalogerna hämtats kan en helt ny användare välja antal deltagare. Befintliga installationer med sparad nyckel hoppar över guiden. Under **⋯ → Lägg till API-nycklar** kan samma formulär öppnas igen; tomma fält behåller redan sparade nycklar. Nyckelformuläret blockerar skärmbilder och sparar inte textfältens innehåll i Androids view-state/autofill.

Standardutseendet är **mörkt, svart och orange**. **⋯ → Utseende** erbjuder Mörkt, Ljust och Följ telefonens tema. Inställningen sparas; temaändring återskapar vyn med utkast och aktuellt svarsläge bevarat. Dialoger, dokumentkort, meddelanden, knappar och skrivfält har rundade former. Huvudknappen är orange med mörk text; sekundära kontroller har diskret kant och touch-feedback. Temafärger och dialogbakgrunder finns i `res/`; bygget kompilerar resurserna med aapt2 och genererar R.java.

Verifiering: de 91 befintliga kärn-/API-/filkontrollerna passerar. Mörkt tema, dokumentkort och bevarat dokumentutkast har granskats visuellt på Pixel 10 Pro. Första start med två nyckelfält verifierades i en separat tillfällig installation utan att ändra användarens nycklar eller data. Testappen togs bort efter kontrollen. Inga AI-anrop skickades av testet. Ljust läge och systemläge är byggda men ännu inte visuellt kontrollerade på enheten.

Den slutliga APK:n med korrigerad padding och minhöjd i skrivfältet installerades efter att användarens pågående omgång avslutats; appen öppnades igen.

## Panel (0.9)

Öppna svarsläget **Alla i turordning → Panel · oberoende svar + domare**. Välj minst två av samtalets deltagare och välj därefter domarens leverantör och modell. Lägg till eller ändra modeller under **Deltagare**. **Panelval** ändrar panel och domare. Välj ett chattläge i samma svarslägesmeny för att återgå till vanlig chatt. Panelvalet sparas per samtal.

**Fråga panel** skickar den nya frågan och bara dess nya bilagor till de valda modellerna. Äldre chatt, tidigare panelrundor, deltagarnamn och personliga roller ingår inte. Panelmodellerna får identiska formatinstruktioner och ser inte varandras svar. Anropen utförs i följd, men svaren är oberoende. Domaren får samma fråga och bilagor samt fullständiga svar märkta Svar A, Svar B osv. i slumpad ordning. Modell-/leverantörsmetadata följer inte med. Svarens egen text bevaras; modellerna instrueras att inte presentera sig. Stil eller självidentifikation i text kan fortfarande röja avsändaren, så anonymiseringen garanterar inte opartiskhet.

Domaren ska väga fakta och resonemang, markera oenighet och osäkerhet och får underkänna alla förslag. Originalsvaren sparas efter varje anrop och visas som utfällbara kort. Domarens slutsvar visas öppet. En runda gör ett anrop per vald deltagare plus ett domaranrop med samma inställda outputbudget per svar. Hela panelunderlaget har en gräns på 250 000 tecken inklusive instruktioner; inget klipps. Modellens egen kontextgräns kan nås tidigare. Stopp eller fel avbryter återstående anrop, och ingen dom görs på en ofullständig panel. En ny fråga startar en ny omgång med nya anrop; automatisk återupptagning ingår inte.

Verifierat 5 december 2026: befintliga kärn-, leverantörs-, dokument- och historiktester passerar tillsammans med 19 nya panelkontroller (isolerade identiska prompter, kompletta bilagor/svar, anonym märkning, slumpning, storleksgränser och routing till båda tjänsterna). APK 0.9 byggd, signaturverifierad och installerad på ansluten Pixel. Telefonen var låst vid UI-kontrollen. Visuell UI-kontroll och riktiga betalda panelanrop är inte verifierade.

### Rättning 0.9.1: sändknappen efter en skickad fråga

Ett tomt skrivfält gjorde tidigare att Fråga panel återvände utan återkoppling, även när en tidigare fråga syntes i historiken. Nu visas en förklaring med möjlighet att återanvända senaste frågan. Sparade användarmeddelanden har också knappen Återanvänd fråga, som kopierar fråga och eventuella bilagor till utkastet utan att skicka automatiskt.

Verifierat på telefon 5 december 2026: samma tomma klick reproducerades före ändringen (ingen dialog eller annan återkoppling), och gav efter ändringen förklaringsdialog med återanvändningsknapp. Alla automatiska tester passerade. Under verifieringen slutfördes även en riktig panelomgång via OpenRouter med fyra originalsvar och ett slutsvar från vald domarmodell. Det tidigare rapporterade anslutningsfelet kunde inte återskapas i denna omgång. Version 0.9.1 installerad; historik och kontoinställningar bevarade.
