# App Cloner

<img src="docs/logo.png" alt="Logo di App Cloner" width="128">

*powered by GIF Web Solutions*

App Android che fa girare **più copie della stessa app sullo stesso telefono**, senza root e senza pubblicità. Ogni copia ha i suoi dati e resta collegata al proprio account.

Serve per esempio a usare più profili di un servizio di messaggistica o social, a separare lavoro e privato o a provare un'app senza toccare quella principale.

## Come funziona

Scegli un'app già installata sul telefono (o un file APK) e la aggiungi a uno spazio. App Cloner la esegue in un ambiente separato, con dati propri: l'originale non viene modificata. Ripeti in altri spazi per avere altre copie.

## Cosa fa

**Cloni**
- più spazi, con più copie della stessa app
- lista di tutti i cloni: stato, ultimo avvio, spazio occupato e una nota breve per ciascuno
- ricerca per nome, spazio o nota; ordine per nome, spazio, ultimo avvio o dimensione
- chiusura automatica facoltativa dei cloni non usati da 15 minuti fino a 4 ore
- nome, colore, icona personalizzabili (anche una foto dalla galleria)
- collegamenti sulla schermata Home, "Ferma tutti"
- "Spegni", dal menu o dalla notifica: chiude i cloni e ferma anche il servizio in background
- cloni usa e getta, che ripartono vuoti a ogni apertura da App Cloner

**Riservatezza**
- blocco con impronta o PIN, per tutta l'app o per il singolo clone
- cloni nascosti dalle liste
- maschera: il clone appare come calcolatrice, note o meteo

**Altro**
- backup cifrato e ripristino, di un singolo spazio o di tutto
- notifiche col nome del clone, silenziabili una per una
- posizione fittizia per singola app
- interfaccia in italiano e inglese, tema chiaro e scuro

## Stato del progetto

È in sviluppo. **Provato** su Android 17 (Samsung): installazione, più copie della stessa app, login che restano.

**Compilato ma non ancora provato su telefono:** blocco con impronta, maschere, cloni nascosti e usa e getta, backup e ripristino con app vere, notifiche, icona personalizzata, posizione fittizia, lista dei cloni (note, ricerca, ordine, spazio occupato), chiusura automatica. I test automatici coprono solo cifratura e lettura dei file di backup.

L'app può essere installata da Android 5.0, ma le altre versioni non sono state provate.

## Limiti

- **Non tutte le app funzionano.** Banche, pagamenti e app con controlli antimanomissione possono rifiutarsi di partire.
- **Rischio sul tuo account:** alcuni servizi vietano la clonazione o le copie multiple e possono limitare o chiudere l'account. Controlla i loro termini.
- **Notifiche:** un clone notifica solo mentre è in esecuzione. Le notifiche push di Google possono non arrivare e mancano i pulsanti di risposta rapida.
- **Posizione fittizia:** vale per le app che usano il servizio di posizione di Android, non quello di Google Play.
- **Nascondere e mascherare** agiscono dentro App Cloner, sulle notifiche e sui collegamenti creati dopo. Nelle app recenti di Android si vede l'app vera.
- **Blocco:** non copre un clone già aperto e ripreso dalle app recenti.
- **Ultimo avvio:** conta le aperture da App Cloner e dai collegamenti, non dalle app recenti o dalle notifiche.
- **Chiusura automatica:** un clone chiuso non riceve notifiche; si chiude anche se sta riproducendo audio in sottofondo.
- **Usa e getta:** i dati restano sul telefono fino alla riapertura o a "Ferma".
- **Non è una protezione** contro app malevole: non clonare app di cui non ti fidi.

## Installazione

Non ci sono ancora APK pronti da scaricare: l'app va compilata.

Servono JDK 21, Android SDK 36 e NDK 29.0.13846066.

    git clone https://github.com/fucc74/app-cloner.git
    cd app-cloner
    ./gradlew :app:assembleDebug

L'APK si trova in `app/build/outputs/apk/debug/`. Copialo sul telefono e aprilo, autorizzando l'installazione da quella fonte.

Per aggiornare senza perdere i login firma sempre con la stessa chiave: imposta `APPCLONER_KEYSTORE` (file `.jks`, alias `appcloner`) e `APPCLONER_KEYSTORE_PASSWORD`. Con una chiave diversa bisogna disinstallare, e si cancella tutto.

Test: `./gradlew :app:testDebugUnitTest`

## Dati e backup

Niente pubblicità. L'invio automatico di log e dati del dispositivo presente nel motore originale è stato rimosso. La mappa della posizione fittizia scarica le immagini da OpenStreetMap; le app clonate usano la rete come farebbero normalmente.

Il backup è un file cifrato (AES-256-GCM, chiave ricavata dalla password con PBKDF2) salvato dove scegli tu. **Se perdi la password non si recupera.** Dopo una reinstallazione o su un altro telefono qualche app può chiedere di rifare il login; gli account Google aggiunti dentro uno spazio non sono inclusi.

Il backup automatico di Android è spento, attivabile dalle impostazioni.

## Motore e crediti

Basato su [NewBlackbox](https://github.com/ALEX5402/NewBlackbox) (commit 89b5983), a sua volta derivato da BlackBox, VirtualApp e VirtualAPK. Hook nativi: Dobby, xDL. Riflessione: BlackReflection, FreeReflection.

Principali modifiche rispetto al motore originale: rimosso l'invio di log a un server esterno; rimossi i permessi su SMS, registro chiamate e log di sistema, che facevano bloccare l'installazione da Play Protect; corretto il funzionamento su Android recenti.

## Licenza

AGPL-3.0 (vedi `LICENSE`). Il codice importato da NewBlackbox è distribuito sotto Apache-2.0 (vedi `LICENSE-APACHE`).
