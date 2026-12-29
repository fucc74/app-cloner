# app-cloner

Più istanze della stessa app Android, senza root e senza pubblicità. Ogni istanza ha i propri dati e mantiene login e sessione.

## Stato

In sviluppo. Provato con successo su Android 17 (Samsung) con più istanze della stessa app.

Interfaccia in italiano e inglese, con tema chiaro e scuro.

## Funzioni

- più spazi, con più istanze della stessa app
- nome, colore dell'icona e maschera (calcolatrice, note, meteo) per ogni clone
- cloni nascosti e cloni usa e getta, che ripartono vuoti a ogni apertura da App Cloner
- blocco facoltativo con impronta o PIN
- "Ferma tutti", collegamenti sulla Home, griglia con tutti i cloni
- backup cifrato e ripristino, di un singolo spazio o di tutto
- blocco con impronta sul singolo clone e icona presa dalla galleria
- notifiche col nome del clone, un canale per clone; contenuto nascosto per cloni bloccati, mascherati o nascosti
- posizione fittizia per le app che usano il servizio di posizione di Android (non quello di Google Play)
- backup automatico di Android disattivato, attivabile dalle impostazioni

## Backup

File cifrato con AES-256-GCM, chiave ricavata dalla password con PBKDF2. Non viene inviato nulla. Le chiavi custodite dalle app nel Keystore di Android non sono esportabili: dopo una reinstallazione o su un altro telefono può servire rifare il login. Gli account Google aggiunti dentro uno spazio non sono inclusi.

Test: `./gradlew :app:testDebugUnitTest`

## Compilazione

Servono JDK 21, Android SDK 36 e NDK 29.0.13846066.

    ./gradlew :app:assembleDebug

L'app punta ad Android 16 (API 36).

Per firmare sempre con la stessa chiave imposta `APPCLONER_KEYSTORE` (file `.jks`, alias `appcloner`) e `APPCLONER_KEYSTORE_PASSWORD`. Aggiornare l'app con una chiave diversa richiede la disinstallazione, che cancella tutti i login.

## Motore e crediti

Basato su [NewBlackbox](https://github.com/ALEX5402/NewBlackbox) (commit 89b5983), a sua volta derivato da BlackBox, VirtualApp e VirtualAPK. Hook nativi: Dobby, xDL. Riflessione: BlackReflection, FreeReflection.

Modifiche rispetto all'originale:

- rimosso l'invio automatico di logcat e dati del dispositivo a un server esterno
- rimossi i permessi su SMS, registro chiamate e log di sistema, che facevano bloccare l'installazione da Play Protect
- rimossi i link al gruppo Telegram e al repository originale

## Licenza

AGPL-3.0 (vedi `LICENSE`). Il codice importato da NewBlackbox è distribuito sotto Apache-2.0 (vedi `LICENSE-APACHE`).
