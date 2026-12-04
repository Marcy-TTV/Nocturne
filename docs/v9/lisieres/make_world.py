"""Build a standalone Java test world from the verified arena project."""

import argparse
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile

from mcbuild.project import Project
from mcbuild.world import write_world

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("world", type=Path, help="new directory for the Java world")
parser.add_argument("--zip", type=Path, help="new ZIP including the world directory")
args = parser.parse_args()
if args.world.exists() or (args.zip and args.zip.exists()):
    parser.error("La sauvegarde et le ZIP doivent avoir des noms libres.")

project = Project(Path(__file__).resolve().parent)
write_world(
    args.world, project.site(), project.design(),
    name="Nocturne V9 - Les Lisieres de Cendre - Finale",
    spawn=(0, 69, 44), day_time=12350,
)
if args.zip:
    with ZipFile(args.zip, "x", compression=ZIP_DEFLATED) as package:
        for path in sorted(args.world.rglob("*")):
            if path.is_file():
                package.write(path, Path(args.world.name) / path.relative_to(args.world))
