# Calibra in tempo reale — progetto

Stato: **fasi 1 e 2 implementate** (etichette S1, S2 e conferme, modello globale con prior, interruttore, ripristino; rilevazione della deriva con apprendimento veloce, guardia con ritorno indietro quando i tasti cancellati subito salgono, area di tocco per ogni tasto, dispersione dei tocchi; `calibration/LiveCalibrator.kt`). La fase 3 e' ancora progetto. Obiettivo: la tastiera si adatta da sola alle dita dell'utente mentre scrive, senza fargli rifare il test, usando gli errori che fa davvero.

Note sulla fase 2, misurate solo su un pollice simulato (non su un telefono vero): la deriva si vede dall'errore residuo medio (soglia 0,12 tasti) e per 100 tocchi il modello si muove a passi doppi; la guardia confronta periodi di 600 tasti e torna indietro solo se le cancellazioni salgono di piu' del 30% (e di 3 punti) dopo che il modello si e' mosso, senza deriva nel periodo, e poi non impara per 1500 tocchi; le aree dei tasti (spostamento al massimo 0,2 tasti, larghezza 0,9-1,15) non cambiano il disegno, solo a quale tasto va un tocco al confine; la dispersione dei tocchi vista dai tasti colpiti e' piu' piccola di quella reale, quindi puo' allargare la sigma della calibrazione fino a un terzo ma ridurla al massimo del 10%.

## 1. Cosa c'è già (e viene riusato)

| Pezzo | Dove | Cosa dà alla funzione nuova |
|---|---|---|
| Correzione del tocco `Bias` (piano a 3 termini o curva a 6 per asse, tetto ±0,5 tasto) | `calibration/Calibrator.kt` | Il modello da aggiornare: stessa forma, stesso `Bias.correct` nella `KeyboardView.keyAt`. |
| Adattamento robusto (minimi quadrati pesati, Huber 0,3, restringimento, 5 fold, soglie `MIN_GAIN` 0,95 e `CURVE_GAIN` 0,97) | `Calibrator.fit/solve` | La matematica: si estrae in `Fit.kt` e la usano sia il test sia il live. |
| Un tocco è salvato come scarto dal tasto voluto, in pixel (non come posizione) | `Calibrator.Sample` | Stesso formato per i campioni live: sopravvive a cambi di dimensione. |
| `sigma` dei tocchi e `touchLikelihood` (probabilità che ogni tasto vicino fosse quello voluto) | `Prefs.calibSigma`, `KeyboardView`, `Corrector` | Il live aggiorna `sigma`: l'autocorrezione si fida del dito quanto serve. |
| `advise(Metrics, Result)` (altezza, spazio, larghezza dei tasti) | `Calibrator.advise` | Suggerimenti *visibili*, sempre da approvare. |
| `Stats`: lettere cancellate subito dopo il tasto (`miss`), `deleteShare()` | `Stats.kt` | Segnale di errore a costo zero e metrica di controllo dopo ogni aggiornamento. |
| Correzioni automatiche annullate (`lastCorrection`, `UserModel.reject`) e parole accettate | `MetroWinIME.finishWord`, `onBackspace` | Etichette: cosa voleva davvero scrivere l'utente. |
| Registro dei tocchi per lettera (`tapped`, `Touch`) | `MetroWinIME` | Si estende con le coordinate grezze. |

Manca solo una cosa: oggi la calibrazione sa il tasto voluto perché fa scrivere frasi fisse. Dal vivo il tasto voluto va **dedotto**.

## 2. Come si capisce il tasto voluto (etichette implicite)

Ogni tocco di lettera viene registrato come `(x, y grezzi, tasto colpito, tempo)`. Poi, quando l'utente dà un segnale, il tocco prende un'etichetta con un peso:

| Segnale | Etichetta | Peso |
|---|---|---|
| **S1 autocorrezione manuale**: lettera, backspace entro 1,5 s, un'altra lettera a meno di 1,5 tasti | tasto voluto = la lettera battuta dopo | 0,7 |
| **S2 correzione accettata**: l'app corregge la parola e l'utente non la annulla (3 s), o tocca il suggerimento; allineamento lettera per lettera (stessa lunghezza, al più 2 lettere diverse) | tasto voluto = lettera della parola scelta | 0,5 (0,8 se tocca il suggerimento) |
| **S3 conferma**: parola valida lasciata com'è, nessuna modifica | tasto voluto = tasto colpito (solo se la parola è nel dizionario) | 0,5 |
| **N correzione annullata** (`lastCorrection` → backspace) | scarta le etichette S2 di quella parola | — |

Non si raccoglie: password, campi privati e incognito (`privateNow()`), pagina simboli, swipe, pressioni lunghe e accenti, tastiera in calibrazione (`Calibrator.current != null`), tocchi più lontani di 1,5 tasti dal voluto (come `MAX_AIM_ERROR`).

Le conferme S3 sono la maggior parte dei tocchi e servono: se si imparasse solo dagli errori, la stima sarebbe distorta (gli errori sono sempre i tocchi più lontani dal centro). Con i tocchi riusciti nel conto il modello resta dov'è quando la correzione è giusta, e gli errori etichettati lo spostano solo dove serve. Si impara dalle coordinate **grezze** (prima di `Bias.correct`) rispetto al tasto voluto, e le etichette dubbie (parola corretta in più di 2 lettere, tasto voluto a più di 1,5 tasti dal tocco) si scartano.
Implementato in fase 1: nella parola corretta le lettere uguali valgono come conferme, quelle cambiate come errori; le lettere con accento contano come la lettera base.

## 3. Modello: aggiornamento in linea con memoria

- Per ogni geometria (orientamento, tastiera divisa, una mano, altezza e larghezza in %) si tiene un insieme di somme: `A` (n×n), `bx`, `by`, il numero di campioni e un'età. n = 3 o 6, come `Bias`.
- Ogni campione aggiunge `peso · f fᵀ` e `peso · f · errore`; prima si moltiplica tutto per `0,998` (memoria di circa 500 campioni, cioè qualche giorno): l'utente cambia presa, telefono, coperta, e il modello segue.
- Il **prior** è la calibrazione salvata (o zero se non c'è): regolarizzazione `λ·(c − c₀)`. Con pochi campioni il live resta vicino al test; con tanti segue l'uso reale.
- Ogni 40 campioni nuovi si risolve (`gauss`, stessa funzione) e si ottiene `c_fit`.
- Si applica **piano**: `c ← c + 0,3·(c_fit − c)`, al più 0,03 tasti di spostamento per aggiornamento, e comunque dentro ±0,5 tasti (tetto esistente) e ±0,35 tasti dalla calibrazione di partenza.
- Un aggiornamento si accetta solo se, sugli **ultimi 20 % dei campioni tenuti da parte**, la distanza media dal tasto voluto scende almeno del 3 % (la regola di `fit`, applicata dal vivo). Altrimenti si scarta.
- `sigma` si aggiorna con la deviazione standard dei residui (EWMA), limitata a 15–90 %.

Livello 2 (dopo): scarto per singolo tasto `δ[k] = n/(n+25) · media residui del tasto`, tetto 0,2 tasti, per correggere "la P la prendo sempre troppo in alto".

## 4. Stati e controlli

```
Osservo (< 80 campioni) → Imparo → Stabile → Deriva → Imparo veloce → Stabile
```

- **Stabile**: errore piatto, si aggiorna al massimo ogni 200 campioni.
- **Deriva** (CUSUM sul residuo medio, soglia 0,12 tasti su 150 campioni: cambio di presa, una mano): `α` sale a 0,6 per 100 campioni.
- **Rollback**: dopo ogni applicazione si confronta `Stats.deleteShare()` su una finestra di 300 tasti con quella prima; se peggiora del 15 % relativo, si torna all'istantanea precedente e si congela per 24 ore.
- **Interruttore**: *Impostazioni → Calibrazione → Continua a calibrarsi mentre scrivo*. Proposta: attivo da subito se esiste già una calibrazione, altrimenti parte con prior zero e restringimento forte (cambia poco finché non ha 150 campioni).
- **Ripristina**: un tasto torna alla calibrazione salvata e cancella le somme.
- La calibrazione guidata (`CalibrationActivity`) resta, e congela il live mentre gira; il suo risultato diventa il nuovo prior.

## 5. Cosa si modifica per l'utente

1. **Invisibile e automatico**: la correzione del tocco (sezione 3) e `sigma`.
2. **Invisibile, livello 2**: aree di tocco per tasto. La distanza al tasto `k` si divide per una scala `s_k ∈ [0,9; 1,15]` (cresce per i tasti che l'utente manca verso l'esterno): equivale a ingrandire l'area senza cambiare l'aspetto.
3. **Visibile, mai senza permesso**: altezza, spazio e larghezza dei tasti, con `advise()` e i dati live (spread, errori verticali/orizzontali). Compare una scheda "Tasti un po' più alti?" con anteprima, Accetta/Non ora; mai due volte in 14 giorni.
4. **Livello 3, opzionale**: risoluzione dei tocchi ambigui col dizionario. Se due tasti hanno verosimiglianza entro un fattore 2, scegliere quello che continua una parola nota. Oggi lo fa solo il motore di correzione a fine parola; farlo al tocco è più rischioso (cambia ciò che si vede), quindi dietro un interruttore e dopo i test.

## 6. Dati e privacy

- Solo numeri: somme `A, b`, contatori, età, `sigma`. Nessun testo, nessuna lettera in chiaro oltre al tasto voluto sommato nelle somme.
- Salvati nelle preferenze locali con la versione dello schema (`CALIB_LIVE_STATE`, una voce per geometria, al massimo 6). Niente rete. Incluso nel backup e nei profili come le altre calibrazioni; escluso dal backup parziale se l'utente lo sceglie.
- Il registro dei campioni recenti (per i controlli sul 20 %) è solo in memoria, massimo 400 punti, e si perde alla chiusura.

## 7. Dove si mette il codice

| Cosa | File |
|---|---|
| Matematica condivisa (`gauss`, `solve`, errori) estratta | `calibration/Fit.kt` (da `Calibrator`) |
| `LiveCalibrator`: somme, aggiornamento, controllo sul 20 %, stati, `encode/decode`. Puro, senza Android | `calibration/LiveCalibrator.kt` |
| Raccolta delle etichette S1/S2/S3/N e passaggio dei punti grezzi | `ime/MetroWinIME.kt` (`Tapped` con `x, y, dxKey, dyKey`), `ui/KeyboardView.kt` (`onTouch` con il punto grezzo) |
| Applicazione: `kb.setBias(live.bias())`, `kb.setTouchSigma(...)` dopo ogni aggiornamento | `MetroWinIME` (dove si fa già `setBias`) |
| Chiavi e interruttore | `Prefs.kt` (`CALIB_LIVE_ON`, `CALIB_LIVE_STATE`), `settings` (schermata Calibrazione) |
| Scheda suggerimenti e ripristino | `settings/CalibrationActivity.kt`, `Stats` nella schermata Statistiche |
| Testi in tutte le lingue | `res/values*/strings.xml` |

## 8. Prove (come in `CorrectionBenchmarkTest`)

Un pollice simulato con un campo di scarti noto (offset per posizione + rumore σ 0,3 tasti) scrive frasi; etichette S1/S2/S3 generate come nell'uso reale, con il 20 % di etichette sbagliate.

1. L'errore medio dal tasto voluto scende di almeno il 25 % entro 300 tocchi.
2. Senza scarto reale (dito perfetto) il modello non si sposta oltre 0,05 tasti in 2000 tocchi.
3. Cambio di presa a metà prova: torna sotto il 110 % del minimo entro 250 tocchi (deriva).
4. Un aggiornamento che peggiora il 20 % tenuto da parte viene scartato.
5. Il rollback scatta con un `deleteShare` peggiore del 15 %.
6. `encode/decode` e prior: dopo il riavvio il modello riparte uguale.
7. Nulla viene raccolto in campo password, privato o incognito, né durante la calibrazione guidata.
8. Prestazioni: aggiornamento di un modello a 6 termini sotto 1 ms, nessun lavoro nel `onTouchEvent`.

## 9. Fasi

1. **MVP**: S1+S2+N, modello globale (piano/curva) con prior, controllo sul 20 %, tetti, interruttore, ripristino, prove 1–7. Circa 450 righe più i testi.
2. `sigma` live, deriva, rollback su `deleteShare`, scarti per tasto, aree di tocco per tasto.
3. Suggerimenti visibili (`advise`), S3, risoluzione col dizionario, dimensione del tocco (`MotionEvent.getSize`) per riconoscere pollice e dito.

## 10. Rischi e decisioni aperte

- **Etichette sbagliate** (un'autocorrezione errata accettata per distrazione): pesi bassi, regolarizzazione, controllo sul 20 %, rollback.
- **Effetto "tastiera che si muove sotto le dita"**: la correzione cambia solo dove atterra il tocco, in modo graduale (≤ 0,03 tasti per aggiornamento), mai l'aspetto dei tasti.
- **Più utenti sullo stesso telefono, mano che cambia**: la memoria di ~500 campioni e lo stato "Deriva" servono a questo.
- **Da decidere con te**: (a) attivo di default sì/no; (b) se far apparire i suggerimenti visibili o solo mostrarli nella schermata; (c) se includere il livello 3.
