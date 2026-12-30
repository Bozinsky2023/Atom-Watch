# Atom-Watch

**Italiano** · [English](README.en.md)

Watchface for WearOS

<img src="docs/preview.png" width="300" alt="Atom Watch">

Quadrante digitale in stile LCD per **Wear OS 4 (API 33)**, scritto in Kotlin. Tutta la grafica è
vettoriale e si adatta alla risoluzione dell'orologio.

## Funzioni

| Elemento | Cosa mostra | Tocco |
|---|---|---|
| MOON PHASE | Fase lunare calcolata sull'orologio | – |
| 25° e icona | Temperatura attuale e condizioni (Open-Meteo) | Aggiorna il meteo |
| LO / HI | Minima e massima del giorno | – |
| Alba / tramonto | Calcolati dalla posizione, anche offline | – |
| Batteria | Carica dell'orologio | Impostazioni batteria |
| Ora, secondi | Formato di sistema, 24 ore o 12 ore | App orologio (modificabile) |
| Data | Giorno, giorno della settimana, mese | – |
| AM PM 24H | Indicatore acceso in base al formato attivo | – |
| Città, al centro | Città attuale, ricavata dal GPS | Aggiorna città e meteo |
| Campanella | Prossima sveglia dell'orologio | App sveglie |
| KCAL, KM, STEPS | Totali del giorno (Health Services) | STEPS: aggiorna i dati |
| BPM | Ultimo battito dell'ultima ora | Misura subito |
| PHONE / MUSIC | Telefono e musica | Apre l'app (modificabile) |
| Pulsanti con i puntini | Due scorciatoie a scelta | Apre l'app; la prima volta la fa scegliere |

### Colore dello sfondo

Apri **Atom Watch** sull'orologio (o tieni premuto il quadrante e tocca la modifica) e scegli **Colore sfondo**.
Ci sono 12 tinte tenui: LCD Verde (predefinita), Oliva, Menta, Grigio, Argento, Blu, Ghiaccio, Giallo, Ambra,
Sabbia, Rosa e Viola. Anche la modalità always-on usa la tinta scelta.

<img src="docs/colors.png" width="600" alt="Le 12 tinte LCD">

### Formato dell'ora

In **Atom Watch → Formato ora** ogni tocco passa da *Di sistema* a *24 ore* a *12 ore (AM/PM)*. Vale per ora, sveglia,
alba e tramonto.

### Tocco sull'ora

Apre l'app orologio. Su molti Wear OS non è un'app unica ma è divisa in Sveglia, Timer e Cronometro: in automatico
si apre la prima, e in **Atom Watch → Tocco sull'ora** puoi sceglierne un'altra.

### Città

La posizione si aggiorna ogni 30 minuti e a ogni tocco sul nome. Servono il permesso di posizione **precisa** e,
per l'aggiornamento automatico, "sempre". I nomi lunghi vanno su due righe, senza accenti.

I trattini (`--`) indicano un dato non ancora disponibile o non autorizzato. Le scale sulla ghiera
(E‑50‑F, L‑N‑H, S‑50‑F) sono decorative, come nel disegno originale. In modalità always-on i caratteri
sono colorati su nero, senza secondi e con un piccolo spostamento periodico contro il burn-in.

## Installazione

Attiva *Opzioni sviluppatore → Debug wireless* sull'orologio, poi dal computer:

```bash
adb pair IP_OROLOGIO:PORTA_ASSOCIAZIONE
```

```bash
adb connect IP_OROLOGIO:PORTA
```

```bash
adb install release/AtomWatch-1.3.apk
```

Sull'orologio apri **Atom Watch** dalla lista app, concedi i permessi, poi scegli il quadrante con una
pressione prolungata su quello attuale.

## Compilazione

Servono JDK 17+ e Android SDK 34.

```bash
./gradlew assembleRelease
```

Per firmare, crea `keystore.properties` nella radice (è escluso da git):

```properties
storeFile=atom-watch-release.jks
storePassword=...
keyAlias=atomwatch
keyPassword=...
```

I test disegnano il quadrante con il motore grafico di Android e salvano le immagini in `app/build/renders`:

```bash
./gradlew testDebugUnitTest
```

## Note

- Il quadrante usa la libreria Jetpack Watch Face, perché su Wear OS 4 il Watch Face Format non offre
  meteo, sveglia, calorie e distanza. Google Play accetta però solo quadranti Watch Face Format: questo APK
  va installato con adb.
- La posizione viene arrotondata a circa 1 km e inviata a Open-Meteo per il meteo. Il nome della città è chiesto
  al servizio di geocodifica di Android (Google), che riceve la posizione non arrotondata; se non risponde, a
  BigDataCloud, con la posizione arrotondata.

Dati meteo di [Open-Meteo.com](https://open-meteo.com/) (CC BY 4.0). Nomi delle città di riserva da [BigDataCloud](https://www.bigdatacloud.com/).
