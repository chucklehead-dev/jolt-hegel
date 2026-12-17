#!/usr/bin/env python3
"""Prepare and run the pinned persistent-sorted-set façade qualification."""
import hashlib
import os
from pathlib import Path
import shutil
import subprocess

ROOT = Path(__file__).resolve().parents[1]
PACK = ROOT / 'external/packs/persistent-sorted-set'


def run(command, **kwargs):
    process = subprocess.run(command, cwd=PACK, text=True, capture_output=True,
                             check=False, **kwargs)
    if process.returncode:
        raise SystemExit(process.stdout + process.stderr)
    return process.stdout


def main():
    clojure = shutil.which('clojure')
    if not clojure:
        raise SystemExit('clojure CLI is required')
    run([clojure, '-X:deps', 'prep'])
    classpath = run([clojure, '-Spath']).strip().split(os.pathsep)
    source_root = next((Path(entry).parent for entry in classpath
                        if 'persistent-sorted-set' in entry
                        and Path(entry).name == 'src-clojure'), None)
    if not source_root:
        raise SystemExit('cannot locate pinned persistent-sorted-set Git source')
    source = (source_root / 'test-clojure/org/replikativ/persistent_sorted_set/'
              'test/invariants.cljc')
    destination = (PACK / 'target/patched-source/org/replikativ/'
                   'persistent_sorted_set/test/invariants.cljc')
    text = source.read_text()
    replacements = {
        '[clojure.test.check.generators :as gen]':
        '[hegel.check.generators :as gen]',
        '[clojure.test.check.properties :as prop #?@(:cljs [:include-macros true])]':
        '[hegel.check.properties :as prop #?@(:cljs [:include-macros true])]',
        '[clojure.test.check.clojure-test :refer [defspec] #?@(:cljs [:include-macros true])]':
        '[hegel.check.clojure-test :refer [defspec] #?@(:cljs [:include-macros true])]'}
    for old, new in replacements.items():
        if text.count(old) != 1:
            raise SystemExit(f'expected exactly one upstream require: {old}')
        text = text.replace(old, new)
    destination.parent.mkdir(parents=True, exist_ok=True)
    destination.write_text(text)
    env = dict(os.environ)
    env['PILOT_PSS_SOURCE_SHA256'] = hashlib.sha256(source.read_bytes()).hexdigest()
    output = ROOT / 'target/external-pilot/persistent-sorted-set.edn'
    output.parent.mkdir(parents=True, exist_ok=True)
    result = run([clojure, '-J--enable-native-access=ALL-UNNAMED',
                  '-J-ea', '-J-Dpss.diffBufSize=256',
                  '-M', '-m', 'pilot.persistent-sorted-set', str(output)], env=env)
    print(result, end='')


if __name__ == '__main__':
    main()
