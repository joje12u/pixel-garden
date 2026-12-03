<p align="center"><img src="docs/icon.png" width="64" alt="Pixel Garden icon"></p>

<h1 align="center">Pixel Garden</h1>

<p align="center"><b>A generative AI that paints pixel-art flowers and plants, fully offline, on a 2006 Sony Ericsson K800i.</b></p>

<p align="center"><img src="docs/painting.gif" alt="Pixel Garden painting five sprites pixel by pixel"></p>

Pixel Garden is a Java ME (MIDP 2.0 / CLDC 1.1) app with a tiny neural network inside the JAR. There is no server and no internet: the phone itself paints each 16×16 sprite one pixel at a time, and you watch it fill in.

## Samples

Raw, uncurated output of the integer-only phone engine (temperature 80%), ten per category:

<p align="center"><img src="docs/samples.png" alt="Generated sprites: flowers, trees, plants, mushrooms, anything"></p>

## Features

- **5 categories:** Flower, Tree, Plant, Mushroom, Anything
- **Remix:** keep the top rows (say, a flower's head) and let the AI repaint the rest
- **Temperature:** calmer or wilder colours
- **Garden mode:** paints 12 sprites in a grid
- **Save:** writes a 128×128 PNG to the phone's Pictures folder (JSR-75)
- Runs in about 500 KB of heap, with no floating point anywhere

## Install on the phone

1. Download `release/PixelGarden.jar` (the `.jad` is optional; use it only if your phone asks for one).
2. Copy it to the phone (for the K800i: the **Other** folder over USB or Bluetooth).
3. Open it in **File manager** and install.

Tested so far only on desktop JVMs against the Python reference. It should run on any MIDP 2.0 / CLDC 1.1 phone with about 1 MB of free heap. Reports of real phone speeds are very welcome.

## Controls

| Key | Action |
|---|---|
| `5` / centre | Paint a new sprite |
| `9` | Remix: keep the top rows, repaint the rest |
| `4` / `6` | Remix keeps fewer / more rows |
| `2` / `8` (up / down) | Change category |
| `1` / `3` | Calmer / wilder (40%–120%) |
| `0` | Garden mode (12 at once) |
| `*` | Save as PNG to Pictures |

## How it works

The painter is an **autoregressive GRU** that predicts each pixel's colour from everything painted so far, in raster order (left to right, top to bottom).

- **Input at each step:** an embedding of the previous pixel, an embedding of the pixel directly **above** (so vertical structure doesn't have to survive 16 steps of memory), and row and column embeddings. A category token starts the sequence and stands in for "above" on the first row.
- **Network:** one GRU layer with 256 hidden units and a 64-way softmax (63 colours plus transparent). About 340k parameters.
- **Palette:** the dataset's 4,096 colours are reduced to 63 with frequency-weighted k-means and sorted by brightness.
- **Phone engine (`PixAI.java`):** int8 weights with per-row scales; Q12 fixed-point activations; tanh and sigmoid from a 1,025-entry lookup table; exp for sampling from a 4,096-entry table. Every table is built with integer arithmetic at start-up, so the phone needs no float support.
- **Bit-exact:** `training/export_pix.py` contains a Python reference of the integer engine, and the Java output matches it pixel for pixel for the same seed.
- **Remix:** the GRU state is snapshotted when painting reaches the chosen row, so a remix restarts from there instead of from scratch.

Painting one sprite takes 256 GRU steps, about 55 million integer multiply-adds.

## Training data

[Pixel Art Atlas](https://huggingface.co/datasets/Angais/pixel-art-atlas-1.4m) (1.4M synthetic 16×16 sprites, **CC0**). Subjects were sorted by keyword into:

| Category | Sprites |
|---|---|
| Flower | 12,367 |
| Tree | 15,842 |
| Plant | 33,713 |
| Mushroom | 8,803 |
| Anything (random sample of the rest) | 80,000 |

Training samples flowers most often (35%), with random horizontal flips.

## Retrain it yourself

```bash
cd training
pip install -r requirements.txt
python download_data.py          # ~260 MB, into training/data/atlas
python cats.py                   # sort subjects into categories -> cat.npy
python prep.py                   # 63-colour palette, dataset -> pix_tok.npy, pix_cat.npy, pix_pal.npy
python train_pix.py pix 256 6000 # resumable: run the same command again to continue
python export_pix.py pix ../app/pix.bin
cd .. && ./build.sh              # or build.bat on Windows
```

The shipped model was trained for 6,000 steps (batch 48) on 2 CPU cores, about 85 minutes. Validation loss is about 1.05 nats per pixel.

Check that the Java engine matches the Python reference:

```bash
cd training
python export_pix.py pix pix.bin 0 1000 > ref.txt      # class 0, seed 1000
javac -d t ../app/src/PixAI.java PixTest.java
java -cp t PixTest pix.bin 1 80 | cut -d: -f2 > j.txt
cmp ref.txt j.txt && echo BITEXACT
```

## Build

Needs only a Java 8+ JDK. `build.sh` / `build.bat` download the [ecj](https://mvnrepository.com/artifact/org.eclipse.jdt/ecj) compiler and the MicroEmulator CLDC/MIDP/JSR-75 API stubs from Maven Central. ecj's `-target cldc1.1` emits preverified class files, so no WTK or separate `preverify` step is needed. To build the JAR on GitHub on every push, copy `docs/build.yml` to `.github/workflows/build.yml`.

## Project layout

```
app/
  src/PixAI.java       integer-only GRU painter
  src/PixCanvas.java   UI, remix, garden mode, saving
  src/PixMidlet.java   MIDlet entry point and help screen
  src/Png.java         tiny PNG encoder (stored deflate)
  pix.bin              trained weights (int8, ~470 KB)
  MANIFEST.MF
training/              dataset prep, training, export, desktop test harness
release/               prebuilt PixelGarden.jar and .jad
docs/                  images for this README
```

## License

Code: MIT (see `LICENSE`). Training data: Pixel Art Atlas, CC0. The bundled weights in `app/pix.bin` are released under MIT as well.

---

## فارسی

**Pixel Garden** یه هوش مصنوعی مولد کوچیکه که کامل آفلاین روی Sony Ericsson K800i (سال ۲۰۰۶) پیکسل‌آرت گل و گیاه می‌کشه. شبکه‌ی GRU با حدود ۳۴۰ هزار پارامتر داخل خود JAR هست و هر اسپرایت ۱۶×۱۶ رو پیکسل به پیکسل جلوی چشمت نقاشی می‌کنه.

**نصب:** فایل `release/PixelGarden.jar` رو بریز تو پوشه‌ی Other گوشی و از File manager نصبش کن.

**کلیدها:** ۵ نقاشی تازه · ۹ ریمیکس (ردیف‌های بالا می‌مونن) · ۴ و ۶ تعداد ردیف ریمیکس · ۲ و ۸ نوع (گل، درخت، گیاه، قارچ، آزاد) · ۱ و ۳ آروم‌تر یا وحشی‌تر · ۰ حالت باغ · * ذخیره به PNG

**آموزش:** روی ۷۰٬۷۲۵ اسپرایت گیاهی و ۸۰٬۰۰۰ اسپرایت دیگه از دیتاست CC0 به اسم Pixel Art Atlas. محاسبه‌ها روی گوشی فقط با عدد صحیح انجام می‌شه و خروجی جاوا با نسخه‌ی پایتون بیت به بیت یکیه.
