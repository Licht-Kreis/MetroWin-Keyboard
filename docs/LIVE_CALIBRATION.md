# Live calibration — design

Status: **phases 1 and 2 implemented** (labels S1, S2 and confirmations, global model with a prior, switch, reset; drift detection with fast learning, a guard that rolls back when the immediately deleted keys go up, a touch area for each key, spread of the touches; `calibration/LiveCalibrator.kt`). Phase 3 is still a design. Goal: the keyboard adapts by itself to the user's fingers while they type, without making them redo the test, using the mistakes they really make.

Notes on phase 2, measured only on a simulated thumb (not on a real phone): drift shows in the mean residual error (threshold 0.12 keys) and for every 100 touches the model moves in double steps; the guard compares periods of 600 keys and goes back only if the deletions rise by more than 30% (and by 3 points) after the model has moved, with no drift in the period, and then does not learn for 1500 touches; the key areas (shift at most 0.2 keys, width 0.9–1.15) do not change the drawing, only which key a touch at the border goes to; the spread of the touches as seen from the keys that were hit is smaller than the real one, so it can widen the calibration's sigma by up to a third but reduce it by at most 10%.

## 1. What already exists (and is reused)

| Piece | Where | What it gives the new feature |
|---|---|---|
| Touch correction `Bias` (a plane with 3 terms or a curve with 6 per axis, cap ±0.5 key) | `calibration/Calibrator.kt` | The model to update: the same shape, the same `Bias.correct` in `KeyboardView.keyAt`. |
| Robust fit (weighted least squares, Huber 0.3, shrinkage, 5 folds, thresholds `MIN_GAIN` 0.95 and `CURVE_GAIN` 0.97) | `Calibrator.fit/solve` | The mathematics: it is extracted to `Fit.kt` and used by both the test and the live version. |
| A touch is stored as the offset from the intended key, in pixels (not as a position) | `Calibrator.Sample` | The same format for live samples: it survives changes of size. |
| `sigma` of the touches and `touchLikelihood` (the probability that each nearby key was the intended one) | `Prefs.calibSigma`, `KeyboardView`, `Corrector` | The live version updates `sigma`: autocorrection trusts the finger as much as it should. |
| `advise(Metrics, Result)` (height, spacing, width of the keys) | `Calibrator.advise` | *Visible* suggestions, always to be approved. |
| `Stats`: letters deleted right after the key (`miss`), `deleteShare()` | `Stats.kt` | A zero-cost error signal and a control metric after every update. |
| Automatic corrections that were undone (`lastCorrection`, `UserModel.reject`) and accepted words | `MetroWinIME.finishWord`, `onBackspace` | Labels: what the user really meant to write. |
| Log of the touches per letter (`tapped`, `Touch`) | `MetroWinIME` | Extended with the raw coordinates. |

Only one thing is missing: today the calibration knows the intended key because it makes the user write fixed sentences. Live, the intended key has to be **inferred**.

## 2. How the intended key is understood (implicit labels)

Every letter touch is recorded as `(raw x, y, key hit, time)`. Then, when the user gives a signal, the touch gets a label with a weight:

| Signal | Label | Weight |
|---|---|---|
| **S1 manual correction**: a letter, a backspace within 1.5 s, another letter less than 1.5 keys away | intended key = the letter typed afterwards | 0.7 |
| **S2 accepted correction**: the app corrects the word and the user does not undo it (3 s), or taps the suggestion; letter-by-letter alignment (same length, at most 2 different letters) | intended key = the letter of the chosen word | 0.5 (0.8 if they tap the suggestion) |
| **S3 confirmation**: a valid word left as it is, with no edit | intended key = the key hit (only if the word is in the dictionary) | 0.5 |
| **N undone correction** (`lastCorrection` → backspace) | discards the S2 labels of that word | — |

Not collected: passwords, private fields and incognito (`privateNow()`), the symbols page, swipes, long presses and accents, the keyboard during calibration (`Calibrator.current != null`), touches farther than 1.5 keys from the intended one (like `MAX_AIM_ERROR`).

The S3 confirmations are most of the touches and they are needed: if the model learnt only from errors, the estimate would be biased (errors are always the touches farthest from the centre). With the successful touches in the count, the model stays where it is when the correction is right, and the labelled errors move it only where needed. It learns from the **raw** coordinates (before `Bias.correct`) relative to the intended key, and doubtful labels (a word corrected in more than 2 letters, an intended key more than 1.5 keys from the touch) are discarded.
Implemented in phase 1: in the corrected word the letters that are the same count as confirmations, the ones that changed as errors; accented letters count as the base letter.

## 3. Model: online update with memory

- For each geometry (orientation, split keyboard, one hand, height and width in %) a set of sums is kept: `A` (n×n), `bx`, `by`, the number of samples and an age. n = 3 or 6, like `Bias`.
- Every sample adds `weight · f fᵀ` and `weight · f · error`; first everything is multiplied by `0.998` (a memory of about 500 samples, i.e. a few days): the user changes grip, phone, blanket, and the model follows.
- The **prior** is the saved calibration (or zero if there is none): regularisation `λ·(c − c₀)`. With few samples the live model stays close to the test; with many it follows real use.
- Every 40 new samples it is solved (`gauss`, the same function) and `c_fit` is obtained.
- It is applied **gently**: `c ← c + 0.3·(c_fit − c)`, at most 0.03 keys of movement per update, and in any case within ±0.5 keys (the existing cap) and ±0.35 keys from the starting calibration.
- An update is accepted only if, on the **last 20% of the samples held back**, the mean distance from the intended key falls by at least 3% (the rule of `fit`, applied live). Otherwise it is discarded.
- `sigma` is updated with the standard deviation of the residuals (EWMA), limited to 15–90%.

Level 2 (later): an offset per single key `δ[k] = n/(n+25) · mean residual of the key`, capped at 0.2 keys, to correct "I always hit the P too high".

## 4. States and controls

```
Observing (< 80 samples) → Learning → Stable → Drift → Fast learning → Stable
```

- **Stable**: flat error, updated at most every 200 samples.
- **Drift** (CUSUM on the mean residual, threshold 0.12 keys over 150 samples: a change of grip, one hand): `α` rises to 0.6 for 100 samples.
- **Rollback**: after every application `Stats.deleteShare()` over a window of 300 keys is compared with the one before; if it gets worse by 15% relative, it goes back to the previous snapshot and freezes for 24 hours.
- **Switch**: *Settings → Calibration → Keep calibrating while I type*. Proposal: on from the start if a calibration already exists, otherwise it starts with a zero prior and strong shrinkage (it changes little until it has 150 samples).
- **Reset**: one button returns to the saved calibration and clears the sums.
- The guided calibration (`CalibrationActivity`) stays, and freezes the live model while it runs; its result becomes the new prior.

## 5. What changes for the user

1. **Invisible and automatic**: the touch correction (section 3) and `sigma`.
2. **Invisible, level 2**: touch areas per key. The distance to key `k` is divided by a scale `s_k ∈ [0.9; 1.15]` (it grows for the keys that the user misses towards the outside): this is equivalent to enlarging the area without changing the appearance.
3. **Visible, never without permission**: height, spacing and width of the keys, with `advise()` and the live data (spread, vertical/horizontal errors). A card "Slightly taller keys?" appears with a preview, Accept/Not now; never twice in 14 days.
4. **Level 3, optional**: resolution of ambiguous touches with the dictionary. If two keys have a likelihood within a factor of 2, choose the one that continues a known word. Today only the correction engine does this at the end of a word; doing it at the touch is riskier (it changes what is seen), so it goes behind a switch and after the tests.

## 6. Data and privacy

- Numbers only: the sums `A, b`, counters, age, `sigma`. No text, no letter in the clear beyond the intended key added into the sums.
- Saved in the local preferences with the schema version (`CALIB_LIVE_STATE`, one entry per geometry, at most 6). No network. Included in the backup and in the profiles like the other calibrations; left out of the partial backup if the user chooses so.
- The log of recent samples (for the 20% checks) is in memory only, at most 400 points, and is lost on closing.

## 7. Where the code goes

| What | File |
|---|---|
| Shared mathematics (`gauss`, `solve`, errors) extracted | `calibration/Fit.kt` (from `Calibrator`) |
| `LiveCalibrator`: sums, update, the 20% check, states, `encode/decode`. Pure, no Android | `calibration/LiveCalibrator.kt` |
| Collecting the S1/S2/S3/N labels and passing the raw points | `ime/MetroWinIME.kt` (`Tapped` with `x, y, dxKey, dyKey`), `ui/KeyboardView.kt` (`onTouch` with the raw point) |
| Applying: `kb.setBias(live.bias())`, `kb.setTouchSigma(...)` after every update | `MetroWinIME` (where `setBias` is already done) |
| Keys and the switch | `Prefs.kt` (`CALIB_LIVE_ON`, `CALIB_LIVE_STATE`), `settings` (the Calibration screen) |
| Suggestion card and reset | `settings/CalibrationActivity.kt`, `Stats` in the Statistics screen |
| Texts | `res/values/strings.xml` |

## 8. Tests (as in `CorrectionBenchmarkTest`)

A simulated thumb with a known field of offsets (offset by position + noise σ 0.3 keys) types sentences; labels S1/S2/S3 are generated as in real use, with 20% of the labels wrong.

1. The mean error from the intended key falls by at least 25% within 300 touches.
2. With no real offset (a perfect finger) the model does not move beyond 0.05 keys in 2000 touches.
3. A change of grip halfway through: it is back under 110% of the minimum within 250 touches (drift).
4. An update that worsens the 20% held back is discarded.
5. The rollback fires with a `deleteShare` worse by 15%.
6. `encode/decode` and the prior: after a restart the model starts the same.
7. Nothing is collected in a password, private or incognito field, nor during the guided calibration.
8. Performance: updating a 6-term model takes under 1 ms, no work in `onTouchEvent`.

## 9. Phases

1. **MVP**: S1+S2+N, global model (plane/curve) with a prior, the 20% check, caps, switch, reset, tests 1–7. About 450 lines plus the texts.
2. Live `sigma`, drift, rollback on `deleteShare`, per-key offsets, touch areas per key.
3. Visible suggestions (`advise`), S3, resolution with the dictionary, the size of the touch (`MotionEvent.getSize`) to tell thumb from finger.

## 10. Risks and open decisions

- **Wrong labels** (a wrong autocorrection accepted by distraction): low weights, regularisation, the 20% check, rollback.
- **The "keyboard moving under the fingers" effect**: the correction changes only where the touch lands, gradually (≤ 0.03 keys per update), never the appearance of the keys.
- **Several users on the same phone, a changing hand**: the memory of ~500 samples and the "Drift" state are for this.
- **To be decided with you**: (a) on by default yes/no; (b) whether the visible suggestions should appear or only be shown in the screen; (c) whether to include level 3.
