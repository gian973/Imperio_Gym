from pathlib import Path
import re
import urllib.request

root = Path(__file__).resolve().parents[1]
assets = root / "src/main/resources/static"
hero = "https://images.unsplash.com/photo-1659331150328-e6c822ae77b2?crop=entropy&cs=tinysrgb&fit=max&fm=jpg&ixlib=rb-4.1.0&q=80&w=1600"
urllib.request.urlretrieve(hero, assets / "images/gym.jpg")
for family, name in [("Inter:wght@100..900", "inter"), ("Barlow+Condensed:wght@700", "barlow")]:
    request = urllib.request.Request(
        "https://fonts.googleapis.com/css2?family=" + family + "&display=swap",
        headers={
            "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36"
        },
    )
    css = urllib.request.urlopen(request).read().decode()
    urls = re.findall(r"url\((https://[^)]+)\)", css)
    urllib.request.urlretrieve(urls[-1], assets / ("fonts/" + name + ".woff2"))
    assert (assets / ("fonts/" + name + ".woff2")).read_bytes()[:4] == b"wOF2"
    license_dir = root / "docs/licenses"
    license_dir.mkdir(parents=True, exist_ok=True)
    folder = "inter" if name == "inter" else "barlowcondensed"
    urllib.request.urlretrieve(
        "https://raw.githubusercontent.com/google/fonts/main/ofl/" + folder + "/OFL.txt",
        license_dir / (name + "-OFL.txt"),
    )
print("Imagen y fuentes de referencia descargadas.")
