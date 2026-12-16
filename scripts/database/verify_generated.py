import json
from pathlib import Path
root = Path('docs/database/generated')
s = json.loads((root/'snapshot.json').read_text())
for name in ['tables','columns','constraints','indexes','views','enums','extensions']:
    assert name in s, name
assert s['tables'] and s['columns'] and s['constraints']
assert (root/'schema.md').is_file()
assert (root/'service-erd.svg').is_file()
print('Validated generated database document structure')
