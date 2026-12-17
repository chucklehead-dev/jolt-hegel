#!/usr/bin/env python3
"""Run isolated, pinned external packs and replay artifacts in fresh processes."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import time

ROOT = Path(__file__).resolve().parents[1]


def resolve_classpath(jolt, pack, env, log):
    """Resolve once per pack with bounded retry and persistent diagnostics."""
    for attempt in range(1, 4):
        process = subprocess.run([jolt, '-Spath'], cwd=pack, env=env,
                                 text=True, capture_output=True, check=False)
        if process.returncode == 0:
            return process.stdout.strip().split(os.pathsep)
        with log.open('a') as stream:
            stream.write(f'classpath attempt {attempt} failed in {pack}:\n')
            stream.write(process.stdout)
            stream.write(process.stderr)
        if attempt < 3:
            time.sleep(5 * attempt)
    raise SystemExit(f'cannot resolve dependencies for {pack}; see {log}')


def prepare_relatum_spec(jolt, env, preparation_log):
    """Mechanically migrate the pinned application-owned Writ specs in use."""
    pack = ROOT / 'external/packs/relatum'
    classpath = resolve_classpath(jolt, pack, env, preparation_log)
    relatum_src = next((Path(p) for p in classpath
                        if 'github.com_yogthos_relatum' in p and Path(p).name == 'src'), None)
    writ_src = next((Path(p) for p in classpath
                     if 'github.com_casselc_writ' in p and Path(p).name == 'src'), None)
    if not relatum_src or not writ_src:
        raise SystemExit('cannot locate pinned Relatum and Writ Git sources')
    migrator = writ_src.parent / 'bin/migrate_behaviour.clj'
    specs = [('type_spec.clj', 'PILOT_RELATUM_SPEC_SHA256'),
             ('query_spec.clj', 'PILOT_RELATUM_QUERY_SPEC_SHA256')]
    for filename, digest_variable in specs:
        source = relatum_src.parent / 'spec/relatum' / filename
        destination = pack / 'target/migrated-spec/relatum' / filename
        destination.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(source, destination)
        migration = subprocess.run([jolt, str(migrator), str(destination)], cwd=pack,
                                   env=env, text=True, capture_output=True, check=False)
        if migration.returncode or 'TODO' in migration.stdout or 'SKIPPED' in migration.stdout:
            raise SystemExit('Relatum spec migration failed for ' + filename + ':\n'
                             + migration.stdout + migration.stderr)
        env[digest_variable] = hashlib.sha256(source.read_bytes()).hexdigest()


def prepare_ensemble_spec(jolt, env, preparation_log):
    """Mechanically migrate the pinned application-owned Ensemble life spec."""
    pack = ROOT / 'external/packs/writ'
    classpath = resolve_classpath(jolt, pack, env, preparation_log)
    ensemble_src = next((Path(p) for p in classpath
                         if 'github.com_jlt-commons_ensemble' in p
                         and Path(p).name == 'src'), None)
    writ_src = next((Path(p) for p in classpath
                     if 'github.com_casselc_writ' in p
                     and Path(p).name == 'src'), None)
    if not ensemble_src or not writ_src:
        raise SystemExit('cannot locate pinned Ensemble and Writ Git sources')
    source = ensemble_src.parent / 'test/ensemble/life_spec.clj'
    migrator = writ_src.parent / 'bin/migrate_behaviour.clj'
    destination = pack / 'target/migrated-spec/ensemble/life_spec.clj'
    destination.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(source, destination)
    migration = subprocess.run([jolt, str(migrator), str(destination)], cwd=pack,
                               env=env, text=True, capture_output=True, check=False)
    if migration.returncode or 'TODO' in migration.stdout or 'SKIPPED' in migration.stdout:
        raise SystemExit('Ensemble spec migration failed:\n'
                         + migration.stdout + migration.stderr)
    env['PILOT_ENSEMBLE_SPEC_SHA256'] = hashlib.sha256(source.read_bytes()).hexdigest()


def prepare_newsroom_spec(jolt, env, preparation_log):
    """Project laws from the pinned multi-graph Newsroom Writ spec."""
    pack = ROOT / 'external/packs/newsroom'
    classpath = resolve_classpath(jolt, pack, env, preparation_log)
    newsroom_src = next((Path(p) for p in classpath
                         if 'github.com_yogthos_newsroom' in p
                         and Path(p).name == 'src'), None)
    if not newsroom_src:
        raise SystemExit('cannot locate pinned Newsroom Git source')
    source = newsroom_src.parent / 'test/newsroom/news_spec.clj'
    destination = pack / 'target/source-spec/newsroom/news_spec.clj'
    destination.parent.mkdir(parents=True, exist_ok=True)
    projector = ROOT / 'external/support/pilot/project_laws.clj'
    projection = subprocess.run([jolt, str(projector), str(source), str(destination)],
                                cwd=pack, env=env, text=True, capture_output=True,
                                check=False)
    if projection.returncode:
        raise SystemExit('Newsroom law projection failed:\n'
                         + projection.stdout + projection.stderr)
    env['PILOT_NEWSROOM_SPEC_SHA256'] = hashlib.sha256(source.read_bytes()).hexdigest()


def prepare_writ_ecosystem_specs(jolt, env, preparation_log):
    """Migrate pinned cognitive-hydraulics and writ-vs-tdd specs in use."""
    pack = ROOT / 'external/packs/writ-ecosystem'
    classpath = resolve_classpath(jolt, pack, env, preparation_log)
    cognitive_src = next((Path(p) for p in classpath
                          if 'github.com_yogthos_cognitive-hydraulics' in p
                          and Path(p).name == 'src'), None)
    benchmark_src = next((Path(p) for p in classpath
                          if 'github.com_yogthos_writ-vs-tdd' in p
                          and Path(p).name == 'src'), None)
    writ_src = next((Path(p) for p in classpath
                     if 'github.com_casselc_writ' in p and Path(p).name == 'src'), None)
    if not cognitive_src or not benchmark_src or not writ_src:
        raise SystemExit('cannot locate pinned Writ ecosystem Git sources')
    migrator = writ_src.parent / 'bin/migrate_behaviour.clj'
    specs = [
        (cognitive_src.parent / 'test/hyd/impasse_spec.clj',
         pack / 'target/migrated-spec/hyd/impasse_spec.clj',
         'PILOT_COGNITIVE_SPEC_SHA256'),
        (benchmark_src.parent / 'test/expr/core_spec.clj',
         pack / 'target/migrated-spec/expr/core_spec.clj',
         'PILOT_WRIT_VS_TDD_EXPR_SPEC_SHA256'),
        (benchmark_src.parent / 'test/stack/core_spec.clj',
         pack / 'target/migrated-spec/stack/core_spec.clj',
         'PILOT_WRIT_VS_TDD_STACK_SPEC_SHA256')]
    for source, destination, digest_variable in specs:
        destination.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(source, destination)
        migration = subprocess.run([jolt, str(migrator), str(destination)], cwd=pack,
                                   env=env, text=True, capture_output=True,
                                   check=False)
        if migration.returncode or 'TODO' in migration.stdout or 'SKIPPED' in migration.stdout:
            raise SystemExit('Writ ecosystem spec migration failed for '
                             + str(source) + ':\n'
                             + migration.stdout + migration.stderr)
        env[digest_variable] = hashlib.sha256(source.read_bytes()).hexdigest()


def prepare_regal_generator(jolt, env, preparation_log):
    """Run Regal's pinned generator source with only its backend require changed."""
    pack = ROOT / 'external/packs/regal'
    classpath = resolve_classpath(jolt, pack, env, preparation_log)
    regal_src = next((Path(p) for p in classpath
                      if 'github.com_lambdaisland_regal' in p
                      and Path(p).name == 'src'), None)
    if not regal_src:
        raise SystemExit('cannot locate pinned Regal Git source')
    source = regal_src / 'lambdaisland/regal/generator.cljc'
    destination = pack / 'target/patched-source/lambdaisland/regal/generator.cljc'
    original = source.read_text()
    old = '[clojure.test.check.generators :as gen]'
    new = '[hegel.check.generators :as gen]'
    if original.count(old) != 1:
        raise SystemExit('Regal generator backend require was not found exactly once')
    destination.parent.mkdir(parents=True, exist_ok=True)
    destination.write_text(original.replace(old, new))
    env['PILOT_REGAL_GENERATOR_SHA256'] = hashlib.sha256(source.read_bytes()).hexdigest()


def prepare_eql_generator(jolt, env, preparation_log):
    """Adapt EQL's real generator source to explicit portable Hegel bounds."""
    pack = ROOT / 'external/packs/eql'
    classpath = resolve_classpath(jolt, pack, env, preparation_log)
    eql_src = next((Path(p) for p in classpath
                    if 'github.com_edn-query-language_eql' in p
                    and Path(p).name == 'src'), None)
    if not eql_src:
        raise SystemExit('cannot locate pinned EQL Git source')
    source = eql_src / 'edn_query_language/gen.cljc'
    destination = pack / 'target/patched-source/edn_query_language/gen.cljc'
    text = source.read_text()
    replacements = {
        '[clojure.test.check]\n    ': '',
        '[clojure.test.check.generators :as gen #?@(:cljs [:include-macros true])]':
        '[hegel.check.generators :as gen]',
        '[clojure.test.check.properties]\n    ': '',
        '[edn-query-language.core :as eql]))':
        '[edn-query-language.core :as eql]\n    [pilot.eql.portable :as portable]))',
        '(gen/frequency [[15 gen/simple-type-printable]':
        '(gen/frequency [[15 portable/simple-type-printable]',
        '(gen/map gen/any-printable gen/any-printable)': 'portable/params',
        '(gen/map (gen-union-key env) (gen-query env) {:min-elements 1})':
        '(gen/map (gen-union-key env) (gen-query env) {:min-elements 1 :max-elements 4})',
        '(gen/vector (gen-query-expr (update env ::gen-max-depth dec)))':
        '(gen/vector (gen-query-expr (update env ::gen-max-depth dec)) 0 5)',
        '(gen/vector-distinct (gen-property env))':
        '(gen/vector-distinct (gen-property env) {:max-elements 5})'}
    for old, new in replacements.items():
        if text.count(old) != 1:
            raise SystemExit(f'expected exactly one EQL generator seam: {old}')
        text = text.replace(old, new)
    destination.parent.mkdir(parents=True, exist_ok=True)
    destination.write_text(text)
    env['PILOT_EQL_GENERATOR_SHA256'] = hashlib.sha256(source.read_bytes()).hexdigest()


def prepare_writ_facade(jolt, env, preparation_log):
    """Run pinned Writ rewrite checks with only their test.check requires changed."""
    pack = ROOT / 'external/packs/writ-facade'
    classpath = resolve_classpath(jolt, pack, env, preparation_log)
    writ_src = next((Path(p) for p in classpath
                     if 'github.com_casselc_writ' in p and Path(p).name == 'src'), None)
    if not writ_src:
        raise SystemExit('cannot locate pinned Writ Git source for façade pilot')
    files = ['writ/prove/rewrite/rules.clj', 'writ/prove/rewrite.clj']
    replacements = {
        '[clojure.test.check :as tc]': '[hegel.check :as tc]',
        '[clojure.test.check.generators :as gen]':
        '[hegel.check.generators :as gen]',
        '[clojure.test.check.properties :as prop]':
        '[hegel.check.properties :as prop]'}
    digests = []
    for relative in files:
        source = writ_src / relative
        text = source.read_text()
        for old, new in replacements.items():
            if text.count(old) != 1:
                raise SystemExit(f'expected exactly one Writ require in {relative}: {old}')
            text = text.replace(old, new)
        if relative == 'writ/prove/rewrite/rules.clj':
            result_replacements = {
                '[hegel.check.properties :as prop]':
                '[hegel.check.properties :as prop]\n            [pilot.writ-facade.result :as facade-result]',
                '(and r (t/same (second l) (second r)))':
                '(facade-result/rule-result nm l r)',
                '{:rule nm :ok false :counterexample (get-in res [:shrunk :smallest])}':
                '{:rule nm :ok false\n       :original (:fail res)\n       :counterexample (get-in res [:shrunk :smallest])\n       :result-data (:result-data res)\n       :smallest-result-data (get-in res [:shrunk :result-data])}'}
            for old, new in result_replacements.items():
                if text.count(old) != 1:
                    raise SystemExit(f'expected exactly one Writ result seam: {old}')
                text = text.replace(old, new)
        destination = pack / 'target/patched-source' / relative
        destination.parent.mkdir(parents=True, exist_ok=True)
        destination.write_text(text)
        digests.append(hashlib.sha256(source.read_bytes()).hexdigest())
    env['PILOT_WRIT_FACADE_SOURCE_SHA256'] = ':'.join(digests)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--pack', choices=['all', 'eql', 'regal', 'instaparse', 'yyjson', 'relatum', 'writ', 'writ-facade', 'writ-ecosystem', 'newsroom'], default='all')
    parser.add_argument('--output', type=Path, default=ROOT / 'target/external-pilot')
    parser.add_argument('--timeout', type=int, default=240)
    args = parser.parse_args()
    jolt = shutil.which('jolt')
    if not jolt:
        parser.error('Jolt 0.8.34 must be on PATH')
    if subprocess.check_output([jolt, '--version'], text=True).strip() != 'jolt v0.8.34':
        parser.error('This pilot is pinned to Jolt 0.8.34')
    sha = subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip()
    dirty = subprocess.check_output(['git', 'status', '--porcelain', '--', 'src', 'resources', 'deps.edn'], cwd=ROOT, text=True)
    if dirty:
        parser.error('Commit Hegel source changes before claiming replay provenance')
    sources = sorted([ROOT / 'external/targets.edn', ROOT / 'script/check-external-pilots.py',
                      *ROOT.glob('external/packs/**/deps.edn'),
                      *ROOT.glob('external/packs/**/src/**/*.clj'), *ROOT.glob('external/support/**/*.clj')])
    digest = hashlib.sha256()
    for source in sources:
        digest.update(str(source.relative_to(ROOT)).encode())
        digest.update(b'\0')
        digest.update(source.read_bytes())
        digest.update(b'\0')
    revision = digest.hexdigest()
    output = args.output.resolve()
    output.mkdir(parents=True, exist_ok=True)
    preparation_log = output / 'preparation.log'
    env = dict(os.environ, PILOT_HEGEL_SHA=sha, PILOT_REVISION=revision)
    # Avoid accidentally qualifying a caller's alternative native build.
    env.pop('HEGEL_LIBHEGEL_LIBRARY', None)
    env.pop('HEGEL_CACHE_DIR', None)
    env.pop('HEGEL_PROJECT_ROOT', None)
    records = []
    packs = ['eql', 'regal', 'instaparse', 'yyjson', 'relatum', 'writ', 'writ-facade', 'writ-ecosystem', 'newsroom'] if args.pack == 'all' else [args.pack]
    if 'eql' in packs:
        prepare_eql_generator(jolt, env, preparation_log)
    if 'regal' in packs:
        prepare_regal_generator(jolt, env, preparation_log)
    if 'relatum' in packs:
        prepare_relatum_spec(jolt, env, preparation_log)
    if 'writ' in packs:
        prepare_ensemble_spec(jolt, env, preparation_log)
    if 'writ-facade' in packs:
        prepare_writ_facade(jolt, env, preparation_log)
    if 'writ-ecosystem' in packs:
        prepare_writ_ecosystem_specs(jolt, env, preparation_log)
    if 'newsroom' in packs:
        prepare_newsroom_spec(jolt, env, preparation_log)
    try:
        for pack in packs:
            destination = output / pack
            destination.mkdir(exist_ok=True)
            for mode in ['run', 'replay']:
                command = [jolt, '-m', f'pilot.{pack}', mode, str(destination)]
                log = destination / f'{mode}.log'
                started = time.monotonic()
                status = 'timeout'
                try:
                    with log.open('w') as stream:
                        process = subprocess.run(command, cwd=ROOT / 'external/packs' / pack,
                                                 env=env, stdout=stream, stderr=subprocess.STDOUT,
                                                 timeout=args.timeout, check=False)
                    status = process.returncode
                finally:
                    records.append({'pack': pack, 'mode': mode, 'exit': status,
                                    'seconds_including_startup': round(time.monotonic() - started, 3),
                                    'log': str(log)})
                print(log.read_text()[-12000:], end='', flush=True)
                if status != 0:
                    raise SystemExit(f'{pack}/{mode} failed; see {log}')
    finally:
        (output / 'execution.json').write_text(json.dumps(
            {'hegel_sha': sha, 'source_revision': revision, 'processes': records}, indent=2) + '\n')
    print(f'PASS external pilots; evidence: {output}')


if __name__ == '__main__':
    main()
