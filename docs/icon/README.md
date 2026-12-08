# ActionAssist icon

## The icon

`docs/icon/icon.png` is the current icon. Its SHA-256 is `a90ea8507f40777f62de16396ac98b7e9323eac150012fefea7ff1b789a82615`.

## Making the icon

The icon is a headless Blender Cycles render. Its regeneration reads only actionassist-3x.py, recreate.py, derive-field.py, base-actionassist-2.blend, base-field.json, pebbles-3x.json, source-provenance.json and the PNGs in assets/. The committed output scene or metadata is kept when the render writes one. Files for rejected candidates, earlier icons, capture harnesses, verification runs and duplicate round-3 copies were removed because this render does not read them.

## Regenerating

```sh
cd docs/icon/provenance && python3 derive-field.py && nix shell nixpkgs#blender --command blender --background -noaudio --threads 2 --python-exit-code 1 --python actionassist-3x.py
```

Compare the regenerated pixels with the committed icon. Blender renders in this repository were run headless on CPU.
