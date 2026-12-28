#!/usr/bin/env python3
"""Populate the sibling dependency folder with pinned, verified Epic Fight releases."""
import hashlib
from pathlib import Path
import urllib.request

DIRECTORY = Path(__file__).resolve().parents[2] / '.aif-libs'
FILES = [
    ('10509/594', 'epic-fight-20.15.5-mc1.20.1-forge.jar',
     '5d57c01ca676bcede98421e2c5cdd11027d4924e5fe9b5b5fcba23ce6084ef9e'),
    ('10567/689', 'epic-fight-21.18.0-mc1.21.1-neoforge.jar',
     'b6437157657c6f2b1152acd5ea002b2324960156f6e55e157ff6aa53fe2578dd')
]

if __name__ == '__main__':
    DIRECTORY.mkdir(exist_ok=True)
    for folder, name, digest in FILES:
        path = DIRECTORY / name
        if path.exists():
            data = path.read_bytes()
        else:
            with urllib.request.urlopen('https://mediafilez.forgecdn.net/files/'+folder+'/'+name, timeout=90) as response:
                data = response.read()
        if hashlib.sha256(data).hexdigest() != digest:
            raise ValueError(f'Unexpected digest for {name}. Nothing was overwritten.')
        if not path.exists():
            with path.open('xb') as output: output.write(data)
        print('Verified',name)
