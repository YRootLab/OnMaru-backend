"""Run in a fresh checkout. Only configuration cache starts cold; dependency cache stays warm."""
import hashlib
import json
from pathlib import Path
import subprocess
import tempfile
import time
import xml.etree.ElementTree as ET

COMMAND = ['./gradlew', '--offline', '--max-workers=2', '--configuration-cache', '--no-build-cache',
           ':modules:catalog:test', '--rerun']
EVENTS = Path('build/ci-performance/gradle-task-events.json')
RESULTS = Path('modules/catalog/build/test-results/test')


def size(root):
    return sum(p.stat().st_size for p in root.rglob('*') if p.is_file())


def measure(run, enabled, temp):
    for attempt in (1, 2):
        EVENTS.unlink(missing_ok=True)
        start = time.monotonic()
        proc = subprocess.run(COMMAND + ['--project-cache-dir', temp,
                                         '-Ponmaru.ci.performance.enabled=' + str(enabled).lower()],
                              stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
        seconds = round(time.monotonic() - start, 3)
        cases = sorted((test.get('classname'), test.get('name'), test.find('skipped') is not None)
                       for path in RESULTS.glob('TEST-*.xml') for test in ET.parse(path).iter('testcase'))
        state = [line for line in proc.stdout.splitlines() if 'Configuration cache entry' in line]
        print(json.dumps(dict(run=run, attempt=attempt, collector=enabled, seconds=seconds,
                              exit=proc.returncode, configuration=state, artifactBytes=size(EVENTS.parent),
                              cacheBytes=size(Path(temp) / 'configuration-cache'), tests=len(cases),
                              skipped=sum(row[2] for row in cases), events=EVENTS.exists(),
                              digest=hashlib.sha256(json.dumps(cases).encode()).hexdigest())), flush=True)
        if proc.returncode:
            raise RuntimeError(proc.stdout[-1500:])


if __name__ == '__main__':
    subprocess.run(['./gradlew', '--offline', '--max-workers=2', ':modules:catalog:testClasses'],
                   stdout=subprocess.DEVNULL, check=True)
    for run, enabled in enumerate([False, True, True, False, False, True], 1):
        with tempfile.TemporaryDirectory() as temp:
            measure(run, enabled, temp)
