"""Builders call record() with the downloaded input they build from, so the source check compares upstream with what the
data was actually built from, not with a fingerprint taken on some later day.

    sys.path.insert(0, str(Path(__file__).resolve().parents[1]))   # python3 -I does not add the script's folder
    import provenance
    provenance.record("isbn-range", src)

Only content-hash rows (data/sources.tsv) can be recorded; the fingerprint is the one data/check_sources.py would compute for
a download of the same bytes. Nothing is recorded when ARMYKNIFE_NO_RECORD is set (previews and tests set it) or when the file
is not the upstream file as downloaded, which only the person running the build can tell: for hand-made assets run
`python3 -I data/check_sources.py --record ID=FILE` instead.
"""
import importlib.util
import os
from pathlib import Path

_spec = importlib.util.spec_from_file_location("check_sources", Path(__file__).resolve().parent / "check_sources.py")
_cs = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_cs)


def record(source_id, path):
    if os.environ.get("ARMYKNIFE_NO_RECORD"):
        return None
    fingerprint = _cs.record_build_input(source_id, str(path))
    print(f"provenance: {source_id} baseline {fingerprint[:12]}… recorded from {path}")
    return fingerprint
