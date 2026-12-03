"""Download and unpack the Pixel Art Atlas (CC0, 1.4M 16x16 sprites, ~260 MB) into training/data/atlas/."""
import os, urllib.request, zipfile
URL = "https://huggingface.co/datasets/Angais/pixel-art-atlas-1.4m/resolve/main/pixel-art-16x16-1.4m.zip"
os.makedirs("data", exist_ok=True)
z = "data/atlas.zip"
if not os.path.exists(z):
    print("downloading", URL)
    urllib.request.urlretrieve(URL, z)
zipfile.ZipFile(z).extractall("data/atlas")
print("ok:", sorted(os.listdir("data/atlas")))
