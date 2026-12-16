import importlib.util
from pathlib import Path
import pytest

spec = importlib.util.spec_from_file_location('db_compare', Path(__file__).parents[1]/'database/compare.py')
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)

def test_generated_drift_catches_stale_missing_and_extra(tmp_path):
    a,b=tmp_path/'a',tmp_path/'b'
    a.mkdir();b.mkdir()
    (a/'snapshot.json').write_text('current')
    (b/'snapshot.json').write_text('current')
    module.compare(a,b)
    (b/'snapshot.json').write_text('stale')
    with pytest.raises(ValueError,match='Run: scripts/generate-database-docs'): module.compare(a,b)
    (b/'snapshot.json').unlink()
    with pytest.raises(ValueError): module.compare(a,b)
    (b/'extra.svg').write_text('extra')
    with pytest.raises(ValueError,match='extra.svg'): module.compare(a,b)
