"""Download isolated PostgreSQL test binaries; never touches an installed database."""

from pathlib import Path
import urllib.request
import zipfile
import tarfile
import io

target = Path(".tools/postgres-bin").resolve()
target.mkdir(parents=True, exist_ok=True)
url = "https://repo.maven.apache.org/maven2/io/zonky/test/postgres/embedded-postgres-binaries-windows-amd64/17.6.0/embedded-postgres-binaries-windows-amd64-17.6.0.jar"
archive = Path(".tools/postgres.jar")
urllib.request.urlretrieve(url, archive)
with zipfile.ZipFile(archive) as jar:
    name = next(x for x in jar.namelist() if x.endswith(".txz"))
    with tarfile.open(fileobj=io.BytesIO(jar.read(name)), mode="r:xz") as tar:
        tar.extractall(target, filter="data")
print("PostgreSQL de QA descargado en .tools/postgres-bin")
