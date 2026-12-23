#!/usr/bin/env python3
"""Import only the user-supplied Jieli converter into a personal build."""
import sys, zipfile, pathlib
root=pathlib.Path(__file__).resolve().parents[1]
with zipfile.ZipFile(sys.argv[1]) as archive:
    for abi in ("arm64-v8a","armeabi-v7a"):
        name="libjl_bmp_convert.so"
        target=root/"app/src/main/jniLibs"/abi/name
        data=archive.read("resources/lib/"+abi+"/"+name)
        if data[:4]!=b"\x7fELF": raise ValueError("Invalid ELF")
        target.parent.mkdir(parents=True,exist_ok=True)
        target.write_bytes(data)
        print("Imported",target.relative_to(root))
