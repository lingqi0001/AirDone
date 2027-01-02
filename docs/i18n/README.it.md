<p align="center">
  <img src="../images/chrono/reminders.png" width="128" height="128" alt="">
  <img src="../images/chrono/notes.png" width="128" height="128" alt="">
  <img src="../images/chrono/calendar.png" width="128" height="128" alt="">
  <img src="../images/chrono/photos.png" width="128" height="128" alt="">
</p>

<h1 align="center">AirDone</h1>

<p align="center">
  <strong>Modifica su Android con la stessa interfaccia di Promemoria di Apple e visualizza tutto all’istante sul tuo dispositivo Apple.</strong>
</p>

<p align="center"><a href="../../README.md">English</a> · <a href="README.zh-CN.md">简体中文</a> · <a href="README.zh-TW.md">繁體中文</a> · <a href="README.ja.md">日本語</a> · <a href="README.es.md">Español</a> · <a href="README.ko.md">한국어</a> · <strong>Italiano</strong> · <a href="README.fr.md">Français</a> · <a href="README.ar.md">العربية</a> · <a href="README.nl.md">Nederlands</a> · <a href="README.de.md">Deutsch</a></p>

<p align="center">
  <img src="https://img.shields.io/badge/built%20with-Kotlin%20%C2%B7%20Rust-2e9ef7?style=flat-square&logo=rust&logoColor=white&labelColor=1d1f21" alt="built with Kotlin · Rust">
  <a href="https://github.com/lingqi0001/AirDone/releases/latest"><img src="https://img.shields.io/github/v/release/lingqi0001/AirDone?style=flat-square&color=2e9ef7&labelColor=1d1f21&label=release" alt="release"></a>
  <img src="https://img.shields.io/badge/platforms-Android%20%C2%B7%20Wear%20OS-2e9ef7?style=flat-square&labelColor=1d1f21" alt="platforms Android · Wear OS">
  <a href="../../LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-2e9ef7?style=flat-square&labelColor=1d1f21" alt="license GPL-3.0"></a>
</p>

<p align="center">
  <a href="https://github.com/lingqi0001/AirDone/releases/download/v0.1.1/chrono-reminders-0.1.1-10010.apk"><img src="../images/chrono/download-android.svg" width="40%" alt="Scarica per Android (APK)"></a>
  <a href="https://github.com/lingqi0001/AirDone/releases/latest/download/Reminders-Wear-OS.apk"><img src="../images/chrono/download-wear-os.svg" width="40%" alt="Scarica per Wear OS (APK)"></a>
  <br>
  <sub>APK · Android 10+ &nbsp; · &nbsp; Wear OS 3+</sub>
</p>

<table align="center">
  <tr>
    <td align="center" width="33%"><img src="../images/chrono/demo-home-scroll.webp" width="220" alt="Home e tag"><br><sub>Home e tag</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-list-reorder.webp" width="220" alt="Riordina elenchi"><br><sub>Riordina elenchi</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-grid-reorder.webp" width="220" alt="Riordina griglia"><br><sub>Riordina griglia</sub></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="../images/chrono/demo-task-drag.webp" width="220" alt="Trascina tra sezioni"><br><sub>Tra sezioni</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-indent-swipe.webp" width="220" alt="Rientro e scorrimento"><br><sub>Rientro e swipe</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-context-menu.webp" width="220" alt="Menu contestuale"><br><sub>Menu contestuale</sub></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="../images/chrono/demo-inline-edit.webp" width="220" alt="Modifica rapida in linea"><br><sub>Modifica rapida</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-details-picker.webp" width="220" alt="Dettagli, calendario e ripetizione"><br><sub>Dettagli e selettori</sub></td>
    <td align="center" width="33%"><img src="../images/chrono/demo-smart-sort.webp" width="220" alt="Ordina smart"><br><sub>Ordina smart</sub></td>
  </tr>
</table>

## Cosa posso fare su Android?

### Aggiungere e gestire promemoria

| Tipo | Funzione | Supportata |
| --- | --- | :---: |
| Promemoria | Creare, modificare, completare, riaprire ed eliminare promemoria | ✅ |
| Dettagli | Modificare titolo e note, e aggiungere un URL | ✅ |
| Contrassegni e priorità | Contrassegnare o rimuovere il contrassegno e impostare priorità alta, media o bassa | ✅ |
| Foto | Scattare una foto, allegare foto dalla galleria e rimuoverle | ✅ |
| Documenti | Scansionare un documento direttamente in un promemoria | ❌ |
| Sottoattività | Aggiungere, modificare, espandere e comprimere sottoattività | ✅ |
| Sottoattività | Trascinare per riordinare, rientrare sotto un’attività principale o riportare al livello superiore | ✅ |
| Modifica in blocco | Impostare date, orari, tag, contrassegni e priorità per più promemoria | ✅ |
| Azioni in blocco | Spostare i promemoria selezionati in un altro elenco o sezione, segnarli come completati o eliminarli | ✅ |
| Completati | Mostrare, nascondere e cancellare i promemoria completati | ✅ |
| Eliminati di recente | Rivedere gli elementi eliminati negli ultimi 30 giorni e ripristinarli o eliminarli definitivamente singolarmente o in blocco | ✅ |
| Widget schermata Home | Scegliere un elenco, visualizzare i promemoria e spuntarli dalla schermata Home | ✅ |
| Stampa | Stampare un elenco e i relativi promemoria | ✅ |

### Data, ripetizioni e posizione

| Tipo | Funzione | Supportata |
| --- | --- | :---: |
| Data e ora | Impostare una data di scadenza, un orario specifico o un promemoria per tutto il giorno | ✅ |
| Fuso orario | Scegliere un fuso orario quando si imposta un promemoria | ✅ |
| Promemoria anticipati | Ricevere una notifica minuti, ore o giorni prima della scadenza | ✅ |
| Promemoria urgenti | Far suonare una sveglia alla scadenza, poi posticipare, completare o ignorare | ✅ |
| Ripetizioni | Ripetere ogni ora, giorno, settimana, mese, anno, nei giorni feriali o nei fine settimana | ✅ |
| Ripetizioni personalizzate | Impostare un intervallo, selezionare i giorni della settimana e scegliere una data di fine | ✅ |
| Ripetizioni personalizzate | Scegliere giorni del mese, mesi dell’anno o regole come l’ultimo giorno feriale di ogni mese | ✅ |
| Posizione | Cercare un luogo e impostare condizioni all’arrivo, alla partenza, salendo o scendendo dall’auto | ✅ |
| Posizione | Attivare una notifica su Android all’arrivo, alla partenza o salendo/scendendo dall’auto | ❌ |
| Quando invii un messaggio | Scegliere un contatto e ricevere una notifica quando gli invii un messaggio | ❌ |

Gli avvisi urgenti richiedono le autorizzazioni di sveglia e notifica di Android. Reminders può inviare le condizioni di posizione a iCloud. Se ti affidi agli avvisi di arrivo o partenza, controlla l’accesso alla posizione e le impostazioni di Promemoria sul tuo dispositivo Apple.

### Elenchi, sezioni e modelli

| Tipo | Funzione | Supportata |
| --- | --- | :---: |
| Le mie liste | Creare, rinominare ed eliminare elenchi e scegliere colori e simboli | ✅ |
| Aspetto | Scegliere un’emoji rapida o inserire qualsiasi emoji dalla tastiera come icona dell’elenco | ✅ |
| Le mie liste | Trascinare per riordinare gli elenchi, fissarli e rimuoverli dai fissati | ✅ |
| Gruppi | Creare, rinominare ed eliminare gruppi, oppure trascinare un elenco su un altro per raggrupparli | ✅ |
| Sezioni | Creare, rinominare, riordinare, eliminare, espandere e comprimere sezioni | ✅ |
| Viste | Passare tra vista elenco e vista colonne | ✅ |
| Ordinamento | Trascinare per riordinare o ordinare per data di scadenza, data di creazione, priorità o titolo in entrambi i sensi | ✅ |
| Spesa | Creare una lista della spesa o convertire un elenco standard in lista della spesa | ✅ |
| Categorie spesa | Categorizzare automaticamente gli articoli e ricordare le correzioni manuali | ✅ |
| Modelli | Salvare un elenco come modello con o senza gli elementi completati | ✅ |
| Modelli | Creare un elenco da un modello, modificare ed eliminare modelli | ✅ |

### Ricerca, tag e Liste smart

| Tipo | Funzione | Supportata |
| --- | --- | :---: |
| Ricerca | Cercare titoli, note, tag e URL in tutti gli elenchi o in un singolo elenco | ✅ |
| Ricerca | Includere o nascondere i promemoria completati nei risultati | ✅ |
| Tag | Aggiungere più tag, rinominarli, rimuoverli da un elemento o eliminarli | ✅ |
| Browser tag | Esplorare tutti i promemoria con tag o filtrare per tag selezionati | ✅ |
| Liste smart integrate | Oggi, Prossimi, Tutti, Contrassegnato, Urgente e Completati | ✅ |
| Liste smart integrate | Vedere gli articoli di tutte le liste della spesa in un’unica Lista smart Spesa | ❌ |
| Oggi e Prossimi | Vedere gli elementi in scadenza e scaduti in Oggi ed esplorare i promemoria programmati per data in Prossimi | ✅ |
| Home | Mostrare, nascondere e riordinare Liste smart integrate ed elenchi fissati in una griglia uniforme a 2 colonne | ✅ |
| Liste smart personalizzate | Filtrare per tag, data, fascia oraria, posizione, contrassegno, priorità ed elenco | ✅ |
| Filtri combinati | Soddisfare una o tutte le condizioni, includendo o escludendo tag ed elenchi specifici | ✅ |
| Filtri data | Scegliere una data, un intervallo, un periodo relativo o promemoria senza data | ✅ |
| Conversione elenco | Convertire un elenco non predefinito e non condiviso in Lista smart, spostando i promemoria e applicando i tag automaticamente | ✅ |

## Quali modifiche raggiungono iCloud?

Questa tabella riguarda **Android → iCloud**. Ad esempio, puoi passare alla vista colonne o salvare modelli sul telefono, ma queste impostazioni restano in locale e non vengono trasferite sul Mac. ✅ indica che il caricamento è implementato. ❌ indica che manca o non è affidabile. Le voci riflettono il codice e alcune richiedono ancora verifiche con un account iCloud reale.

| Tipo | Funzione | Supportata |
| --- | --- | :---: |
| Promemoria | Creare, modificare, completare, riaprire, eliminare e spostare promemoria tra elenchi iCloud | ✅ |
| Dettagli | Titolo, note, tag, contrassegni, priorità e stato Urgente | ✅ |
| Allegati | Aggiungere, modificare o rimuovere un URL e aggiungere o rimuovere immagini | ✅ |
| Date e ripetizioni | Data di scadenza, ora, stato tutto il giorno, regole di ripetizione e data di fine | ✅ |
| Fuso orario | Impostare, cambiare o rimuovere il fuso orario di un promemoria con orario e sincronizzarlo su iCloud | ✅ |
| Promemoria anticipati | Impostare o rimuovere avvisi anticipati dopo che Reminders ha letto l’identificatore account da un avviso esistente | ✅ |
| Posizione | Salvare una posizione con condizione di arrivo, partenza o trigger auto | ✅ |
| Sottoattività | Creare e modificare sottoattività, cambiare attività principale o spostare una sottoattività al livello superiore | ✅ |
| Elenchi | Creare, rinominare, eliminare, fissare, rimuovere dai fissati e riordinare gli elenchi fissati, e passare tra elenco standard e Spesa | ✅ |
| Aspetto | Colori predefiniti, simboli supportati e icone emoji (le icone locali non mappate mantengono il simbolo cloud) | ✅ |
| Gruppi | Creare, rinominare ed eliminare gruppi e spostare elenchi standard tra gruppi | ✅ |
| Sezioni | Creare, rinominare, eliminare e riordinare sezioni e spostare elementi tra sezioni | ✅ |
| Liste smart | Creare, modificare ed eliminare Liste smart personalizzate, convertire elenchi standard o Spesa in Liste smart e aggiornare filtri e ordinamento | ✅ |
| Ordinamento | Riordinare elenchi esistenti, cambiare modalità di ordinamento e sincronizzare l’ordine manuale di promemoria aperti, sottoattività e nuovi elementi | ✅ |
| Ordinamento | Conservare la posizione esatta nella barra laterale degli elenchi appena creati | ❌ |
| Eliminati di recente | Ripristinare ed eliminare definitivamente i promemoria | ✅ |
| Modelli | Sincronizzare e condividere modelli tramite iCloud | ❌ |
| Collaborazione | Mostra i badge degli elenchi condivisi da iCloud, ma non consente di invitare collaboratori, assegnare promemoria o vedere Assegnati a me | ❌ |

La vista colonne, le sezioni compresse e la visibilità delle Liste smart integrate restano sul telefono, mentre gli elenchi fissati e il loro ordine si sincronizzano con iCloud. Un elenco creato da un modello può sincronizzarsi con iCloud, ma il modello stesso no.

## Come collego iCloud?

1. Segui le istruzioni di configurazione alla prima apertura dell’app.
2. Puoi configurarlo anche in seguito in **Impostazioni → Promemoria iCloud** accedendo con il tuo Apple Account. L’accesso si collega direttamente ai server Apple tramite SRP (la password non viene mai inviata in chiaro) e le credenziali di sessione restano crittografate sul dispositivo senza passare da alcun server di terze parti. Dopo la verifica, i tuoi elenchi e promemoria iCloud appariranno in breve tempo.
3. Scegli **Bidirezionale**, **Solo download** o **Solo caricamento**.

Se prima di accedere hai già elenchi locali importanti, esporta un backup in **Impostazioni → Sincronizzazione tra dispositivi → Backup e ripristino** e scegli **Unisci con i promemoria locali** (gli elenchi locali preesistenti non vengono caricati automaticamente; puoi migrarli in qualsiasi momento dalla pagina di sincronizzazione).

Le modifiche effettuate offline vengono conservate sul dispositivo e ritentate al ripristino della connessione. Anche le modifiche e i nuovi elenchi creati con la sincronizzazione disattivata o in modalità **Solo download** vengono messi in coda localmente per il tuo account e caricati automaticamente appena riattivi la sincronizzazione o torni su **Bidirezionale** o **Solo caricamento**. Controlla **Modifiche in sospeso e non riuscite** per gli elementi in attesa o falliti.

**Nota:** Spostare un promemoria iCloud in un elenco solo locale può eliminare l’originale da iCloud. Per mantenere una copia locale, lascia l’originale dov’è e crea un nuovo promemoria nell’elenco locale.

[Problemi di sincronizzazione noti e piano di correzione (中文)](../icloud-reminders-upload-plan.zh-CN.md)

<details>
<summary>Guide ufficiali di Apple</summary>

- [Dettagli promemoria](https://support.apple.com/it-it/guide/iphone/iphec7a1de82/ios) · [Date e ripetizioni](https://support.apple.com/it-it/guide/reminders/remnd4b206fb/mac) · [Avvisi di posizione e auto](https://support.apple.com/it-it/guide/reminders/remndc729e28/mac) · [Completamento e widget](https://support.apple.com/it-it/guide/iphone/iph3fb74d597/ios) · [Eliminati di recente](https://support.apple.com/it-it/guide/iphone/iph51b488c05/ios)
- [Elenchi e gruppi](https://support.apple.com/it-it/guide/iphone/iph2c6cf708e/ios) · [Modifiche in blocco, sezioni e ordinamento](https://support.apple.com/it-it/guide/iphone/iph82596cb20/ios) · [Liste della spesa](https://support.apple.com/it-it/guide/iphone/iph80ba26e1f/ios) · [Modelli](https://support.apple.com/it-it/guide/iphone/iph3735c6147/ios) · [Stampa](https://support.apple.com/it-it/guide/iphone/iph46445b490/ios)
- [Ricerca](https://support.apple.com/it-it/guide/iphone/iphd82e33605/ios) · [Tag e icone](https://support.apple.com/it-it/119953) · [Liste smart](https://support.apple.com/it-it/guide/iphone/iphe882772ed/ios) · [Condivisione e assegnazioni](https://support.apple.com/it-it/guide/iphone/iph2a8f9121e/ios)

</details>

## Compilazione dal codice sorgente

Reminders funziona su Android 10 o versioni successive su dispositivi ARM64 e x86_64. Installa JDK 21, Android SDK 37, NDK 27.1.12297006, CMake 3.22.1 e Rust stabile. Imposta `ANDROID_HOME` ed esegui questi comandi dalla radice del repository.

```sh
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.1.12297006"
rustup target add aarch64-linux-android x86_64-linux-android
cargo install cargo-ndk --locked
./gradlew :todo:assembleDebug :wear:assembleDebug
```

- [Android](../../todo/) · `todo/build/outputs/apk/debug/todo-debug.apk`
- [Wear OS](../../wear/) · `wear/build/outputs/apk/debug/wear-debug.apk`

## Crediti

L’[app Android](../../todo/) utilizza Kotlin, Jetpack Compose e [Glasmio](../glasmio.md). Il [motore di sincronizzazione iCloud](../../rust/crates/quince-mobile/README.md) è basato su [Skykeep](https://github.com/YashwanthKamireddi/Skykeep). Reminders è un’app indipendente di terze parti che si connette a iCloud tramite gli [endpoint web privati di Apple](../../rust/crates/quince-icloud/README.md). Eventuali modifiche a tali endpoint possono influire sulla sincronizzazione.

[Licenza del repository (GPL-3.0)](../../LICENSE) · [Licenza Glasmio (Apache-2.0)](../../licenses/Apache-2.0.txt) · [Note di terze parti](../../THIRD_PARTY_NOTICES.md)
